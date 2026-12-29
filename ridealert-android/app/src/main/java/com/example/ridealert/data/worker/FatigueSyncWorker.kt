package com.example.ridealert.data.worker

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.ridealert.BuildConfig
import com.example.ridealert.data.ApiClient
import com.example.ridealert.data.BatchFatigueEventRequest
import com.example.ridealert.data.EndTripRequest
import com.example.ridealert.data.FatigueEventRequest
import com.example.ridealert.data.TripCreateRequest
import com.example.ridealert.data.local.AppDatabase
import com.example.ridealert.data.local.SessionManager
import retrofit2.HttpException
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

/**
 * Offline-first sync pipeline scoped to the active authenticated driver:
 * 1) Push pending trip starts (atomic SQL preserves PENDING_END if stopped mid-flight)
 * 2) Batch-upload pending fatigue events per trip (idempotent via clientEventId)
 * 3) Push pending trip ends only after all events for that trip are synced
 */
class FatigueSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        if (runAttemptCount >= MAX_RETRY_ATTEMPTS) {
            return Result.failure()
        }

        val sessionManager = SessionManager(applicationContext)
        val driverId = sessionManager.getDriverId()
        if (sessionManager.getAuthToken().isNullOrBlank() || driverId.isNullOrBlank()) {
            return Result.failure()
        }

        val api = ApiClient.get(applicationContext)
        val db = AppDatabase.getDatabase(applicationContext)
        val tripDao = db.tripDao()
        val eventDao = db.fatigueEventDao()
        val deviceId = sessionManager.getOrCreateDeviceIdentifier()
        var hadRetryableFailure = false

        // 1. Sync pending trip creates for current driver
        for (trip in tripDao.getPendingCreatesForDriver(driverId)) {
            try {
                val created = api.startTrip(
                    request = TripCreateRequest(
                        clientTripId = trip.clientTripId,
                        vehicleId = trip.vehicleId,
                        deviceIdentifier = trip.deviceIdentifier,
                        startTimestamp = trip.startTimestampIso
                    )
                )
                tripDao.markCreatedAtomic(trip.clientTripId, created.id)
            } catch (e: Exception) {
                if (isRetryableError(e)) hadRetryableFailure = true
                if (BuildConfig.DEBUG) Log.w("FatigueSyncWorker", "Trip create sync failed", e)
            }
        }

        // 2. Batch-sync pending fatigue events grouped by trip for current driver
        val pendingByTrip = eventDao.getPendingEventsForDriver(driverId).groupBy { it.clientTripId }
        for ((clientTripId, events) in pendingByTrip) {
            val serverTripId = tripDao.findById(clientTripId)?.serverTripId
            if (serverTripId == null) {
                hadRetryableFailure = true
                continue
            }
            for (chunk in events.chunked(200)) {
                try {
                    val req = BatchFatigueEventRequest(
                        deviceIdentifier = deviceId,
                        events = chunk.map {
                            FatigueEventRequest(
                                clientEventId = it.clientEventId,
                                eventTimestamp = it.eventTimestampIso,
                                fatigueLevel = it.fatigueLevel,
                                primarySignal = it.primarySignal,
                                lightCondition = it.lightCondition,
                                eyeClosureScore = it.eyeClosureScore,
                                driftScore = it.driftScore,
                                latitude = it.latitude,
                                longitude = it.longitude
                            )
                        }
                    )
                    api.reportFatigueEventsBatch(serverTripId, request = req)
                    eventDao.markSynced(chunk.map { it.clientEventId })
                } catch (e: Exception) {
                    if (isRetryableError(e)) hadRetryableFailure = true
                    if (BuildConfig.DEBUG) Log.w("FatigueSyncWorker", "Batch event sync failed", e)
                }
            }
        }

        // 3. Sync pending trip ends only once all events for that trip have synced
        for (trip in tripDao.getPendingEndsForDriver(driverId)) {
            val serverTripId = trip.serverTripId ?: continue
            val endIso = trip.endTimestampIso ?: continue
            if (eventDao.countPendingForTrip(trip.clientTripId) > 0) {
                hadRetryableFailure = true
                continue
            }
            try {
                api.endTrip(serverTripId, request = EndTripRequest(endIso))
                tripDao.markSynced(trip.clientTripId)
            } catch (e: Exception) {
                if (isRetryableError(e)) hadRetryableFailure = true
                if (BuildConfig.DEBUG) Log.w("FatigueSyncWorker", "Trip end sync failed", e)
            }
        }

        // 4. Prune synced local events and completed trips older than 30 days
        val cutoffCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            add(Calendar.DAY_OF_YEAR, -30)
        }
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val cutoffIso = sdf.format(cutoffCal.time)
        eventDao.deleteSyncedOlderThan(cutoffIso)
        tripDao.deleteSyncedOlderThan(cutoffIso)

        return if (hadRetryableFailure) Result.retry() else Result.success()
    }

    private fun isRetryableError(error: Exception): Boolean {
        if (error is HttpException) {
            val code = error.code()
            return code == 408 || code == 429 || code >= 500
        }
        return true
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "ridealert-offline-sync"
        private const val MAX_RETRY_ATTEMPTS = 5

        fun enqueue(context: Context) {
            val request = buildRequest()
            // KEEP coalesces rapid offline event bursts without chaining unbounded workers.
            WorkManager.getInstance(context).enqueueUniqueWork(
                UNIQUE_WORK_NAME,
                ExistingWorkPolicy.KEEP,
                request
            )
        }

        fun syncNow(context: Context) {
            val request = buildRequest()
            // REPLACE clears any long-backed-off offline retry so fresh trips or manual taps sync immediately.
            WorkManager.getInstance(context).enqueueUniqueWork(
                UNIQUE_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }

        private fun buildRequest() = OneTimeWorkRequestBuilder<FatigueSyncWorker>()
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            // Linear 30s backoff prevents retries from stalling for hours (5 attempts max).
            .setBackoffCriteria(BackoffPolicy.LINEAR, 30, TimeUnit.SECONDS)
            .build()

        fun cancelAll(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_WORK_NAME)
        }
    }
}

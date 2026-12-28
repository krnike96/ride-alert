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
import com.example.ridealert.data.local.TripEntity
import java.util.concurrent.TimeUnit

/**
 * Offline-first sync pipeline:
 * 1) Push pending trip starts (idempotent via clientTripId)
 * 2) Batch-upload pending fatigue events per trip (idempotent via clientEventId, writes server SyncLog)
 * 3) Push pending trip ends
 */
class FatigueSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val sessionManager = SessionManager(applicationContext)
        val token = sessionManager.getAuthToken() ?: return Result.retry()
        val bearer = "Bearer $token"
        val api = ApiClient.get(applicationContext)
        val db = AppDatabase.getDatabase(applicationContext)
        val tripDao = db.tripDao()
        val eventDao = db.fatigueEventDao()
        val deviceId = sessionManager.getOrCreateDeviceIdentifier()
        var hadFailure = false

        // 1. Sync pending trip creates
        for (trip in tripDao.getPendingCreates()) {
            try {
                val created = api.startTrip(
                    bearer,
                    TripCreateRequest(
                        clientTripId = trip.clientTripId,
                        deviceIdentifier = trip.deviceIdentifier,
                        startTimestamp = trip.startTimestampIso
                    )
                )
                val nextStatus = if (trip.status == TripEntity.STATUS_COMPLETED) {
                    TripEntity.SYNC_PENDING_END
                } else {
                    TripEntity.SYNC_SYNCED
                }
                tripDao.markCreated(trip.clientTripId, created.id, nextStatus)
            } catch (e: Exception) {
                hadFailure = true
                if (BuildConfig.DEBUG) Log.w("FatigueSyncWorker", "Trip create sync failed", e)
            }
        }

        // 2. Batch-sync pending fatigue events grouped by trip
        val pendingByTrip = eventDao.getPendingEvents().groupBy { it.clientTripId }
        for ((clientTripId, events) in pendingByTrip) {
            val serverTripId = tripDao.findById(clientTripId)?.serverTripId
            if (serverTripId == null) {
                hadFailure = true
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
                    api.reportFatigueEventsBatch(serverTripId, bearer, req)
                    eventDao.markSynced(chunk.map { it.clientEventId })
                } catch (e: Exception) {
                    hadFailure = true
                    if (BuildConfig.DEBUG) Log.w("FatigueSyncWorker", "Batch event sync failed", e)
                }
            }
        }

        // 3. Sync pending trip ends
        for (trip in tripDao.getPendingEnds()) {
            val serverTripId = trip.serverTripId ?: continue
            val endIso = trip.endTimestampIso ?: continue
            try {
                api.endTrip(serverTripId, bearer, EndTripRequest(endIso))
                tripDao.markSynced(trip.clientTripId)
            } catch (e: Exception) {
                hadFailure = true
                if (BuildConfig.DEBUG) Log.w("FatigueSyncWorker", "Trip end sync failed", e)
            }
        }

        // 4. Prune synced local events older than 30 days to keep DB lean
        val cutoffCal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
            add(java.util.Calendar.DAY_OF_YEAR, -30)
        }
        val sdf = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", java.util.Locale.US).apply {
            timeZone = java.util.TimeZone.getTimeZone("UTC")
        }
        eventDao.deleteSyncedOlderThan(sdf.format(cutoffCal.time))

        return if (hadFailure) Result.retry() else Result.success()
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "ridealert-offline-sync"

        fun enqueue(context: Context) {
            val request = OneTimeWorkRequestBuilder<FatigueSyncWorker>()
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
                .build()

            // APPEND_OR_REPLACE avoids canceling an in-flight batch upload on flaky networks
            WorkManager.getInstance(context).enqueueUniqueWork(
                UNIQUE_WORK_NAME,
                ExistingWorkPolicy.APPEND_OR_REPLACE,
                request
            )
        }
    }
}

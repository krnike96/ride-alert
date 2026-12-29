package com.example.ridealert.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.annotation.OptIn
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import com.example.ridealert.BuildConfig
import com.example.ridealert.MainActivity
import com.example.ridealert.R
import com.example.ridealert.data.local.AppDatabase
import com.example.ridealert.data.local.FatigueEventEntity
import com.example.ridealert.data.local.SessionManager
import com.example.ridealert.data.local.TripEntity
import com.example.ridealert.data.worker.FatigueSyncWorker
import com.example.ridealert.domain.detection.Clock
import com.example.ridealert.domain.detection.DetectionConfig
import com.example.ridealert.domain.detection.DetectionSignal
import com.example.ridealert.domain.detection.DriftAnalyzer
import com.example.ridealert.domain.detection.EyeClosureAnalyzer
import com.example.ridealert.domain.detection.FaceSample
import com.example.ridealert.domain.detection.FatigueFusionEngine
import com.example.ridealert.domain.detection.FatigueLevel
import com.example.ridealert.domain.detection.LightCondition
import com.example.ridealert.domain.detection.LightConditionClassifier
import com.example.ridealert.platform.alerting.AlertController
import com.example.ridealert.platform.location.LocationTracker
import com.example.ridealert.platform.sensors.MotionAndLightSensorSource
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetector
import com.google.mlkit.vision.face.FaceDetectorOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

data class MonitoringState(
    val isMonitoring: Boolean = false,
    val clientTripId: String? = null,
    val lastCompletedTripId: String? = null,
    val fatigueLevel: FatigueLevel = FatigueLevel.NORMAL,
    val lightCondition: LightCondition = LightCondition.NORMAL,
    val alarmRequiresManualAck: Boolean = false,
    val lastReason: String? = null,
    val pendingSyncCount: Int = 0
)

/**
 * Owns the monitoring pipeline: CameraX + ML Kit, IMU/light sensors, GPS,
 * fusion state machine, alerting, and offline Room persistence.
 */
class FatigueMonitoringService : LifecycleService() {

    private val dbExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private val serviceScope = CoroutineScope(SupervisorJob() + dbExecutor.asCoroutineDispatcher())
    private val monotonicClock = Clock { SystemClock.elapsedRealtime() }
    private val config = DetectionConfig()
    private val eyeAnalyzer = EyeClosureAnalyzer(config, monotonicClock)
    private val driftAnalyzer = DriftAnalyzer(config, monotonicClock)
    private val lightClassifier = LightConditionClassifier(config)
    private val fusionEngine = FatigueFusionEngine(config, monotonicClock)
    private val sessionGeneration = AtomicLong(0L)

    private lateinit var alertController: AlertController
    private lateinit var locationTracker: LocationTracker
    private lateinit var sensorSource: MotionAndLightSensorSource
    private lateinit var sessionManager: SessionManager
    private lateinit var db: AppDatabase
    private lateinit var analyzerExecutor: ExecutorService
    private lateinit var faceDetector: FaceDetector

    private var cameraProvider: ProcessCameraProvider? = null
    private var previewUseCase: Preview? = null
    private var analysisUseCase: ImageAnalysis? = null
    private var pendingSurfaceProvider: Preview.SurfaceProvider? = null
    private var currentDriverId: String? = null
    private var lastLumaCheckMs = 0L

    override fun onCreate() {
        super.onCreate()
        alertController = AlertController(this)
        locationTracker = LocationTracker(this)
        sessionManager = SessionManager(this)
        db = AppDatabase.getDatabase(this)
        analyzerExecutor = Executors.newSingleThreadExecutor()
        faceDetector = FaceDetection.getClient(
            FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
                .build()
        )
        sensorSource = MotionAndLightSensorSource(
            context = this,
            lightClassifier = lightClassifier,
            onImuSample = { sample ->
                if (_state.value.isMonitoring) {
                    driftAnalyzer.analyze(sample)?.let { handleSignal(it) }
                }
            },
            onLightChanged = { condition ->
                fusionEngine.onLightConditionChanged(condition)
                _state.update { it.copy(lightCondition = condition) }
            }
        )
        createNotificationChannels()
        refreshPendingCountAsync()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_START -> startMonitoring()
            ACTION_STOP -> stopMonitoring()
            ACTION_ACK_ALARM -> acknowledgeAlarm()
            null -> {
                if (!_state.value.isMonitoring) {
                    stopSelf()
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        stopCamera()
        alertController.stopAlarm()
        sensorSource.stop()
        locationTracker.stop()
        analyzerExecutor.shutdown()
        try {
            faceDetector.close()
        } catch (_: Exception) {
        }
        activeInstance = null
        serviceScope.cancel()
        dbExecutor.shutdown()
        super.onDestroy()
    }

    private fun startMonitoring() {
        if (_state.value.isMonitoring) return
        val driverId = sessionManager.getDriverId()
        if (driverId.isNullOrBlank()) {
            // Post notification briefly before stopping so startForegroundService() never throws.
            safeStartForeground()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }

        if (!safeStartForeground()) {
            stopSelf()
            return
        }

        val gen = sessionGeneration.incrementAndGet()
        activeInstance = this
        currentDriverId = driverId
        eyeAnalyzer.reset()
        driftAnalyzer.reset()

        val clientTripId = UUID.randomUUID().toString()
        val nowIso = utcIsoNow()
        val deviceId = sessionManager.getOrCreateDeviceIdentifier()

        _state.update {
            MonitoringState(
                isMonitoring = true,
                clientTripId = clientTripId,
                lastCompletedTripId = null,
                fatigueLevel = FatigueLevel.NORMAL,
                lightCondition = lightClassifier.current,
                pendingSyncCount = it.pendingSyncCount
            )
        }

        sensorSource.start()
        locationTracker.start()
        startCameraIfPermitted()

        // Serialized single-thread executor preserves strict start -> event -> end ordering.
        val assignedVehicleId = sessionManager.getCachedProfile()?.assignedVehicleId
        serviceScope.launch {
            db.tripDao().upsert(
                TripEntity(
                    clientTripId = clientTripId,
                    driverId = driverId,
                    deviceIdentifier = deviceId,
                    vehicleId = assignedVehicleId,
                    startTimestampIso = nowIso,
                    status = TripEntity.STATUS_ACTIVE,
                    syncStatus = TripEntity.SYNC_PENDING_CREATE
                )
            )
            if (sessionGeneration.get() == gen) {
                refreshPendingCount(driverId)
            }
            FatigueSyncWorker.syncNow(applicationContext)
        }
    }

    private fun safeStartForeground(): Boolean {
        val notification = buildMonitoringNotification()
        val hasCamera = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        val hasLocation = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            var type = 0
            if (hasCamera) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
            if (hasLocation) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            type
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && hasLocation) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
        } else {
            0
        }

        return try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
            true
        } catch (e: SecurityException) {
            if (BuildConfig.DEBUG) Log.e("MonitoringService", "Foreground service permission denied", e)
            false
        }
    }

    private fun startCameraIfPermitted() {
        val hasCamera = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (!hasCamera) return

        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            if (!_state.value.isMonitoring) return@addListener
            val provider = try {
                future.get()
            } catch (e: Exception) {
                if (BuildConfig.DEBUG) Log.e("MonitoringService", "Camera provider init failed", e)
                return@addListener
            }
            cameraProvider = provider

            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(pendingSurfaceProvider)
            }
            previewUseCase = preview

            val analysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
            analysis.setAnalyzer(analyzerExecutor) { imageProxy ->
                if (!_state.value.isMonitoring) {
                    imageProxy.close()
                    return@setAnalyzer
                }
                @OptIn(ExperimentalGetImage::class)
                val mediaImage = imageProxy.image
                if (mediaImage == null) {
                    imageProxy.close()
                    return@setAnalyzer
                }
                try {
                    if (!sensorSource.hasLightSensor) {
                        val nowMs = SystemClock.elapsedRealtime()
                        if (nowMs - lastLumaCheckMs >= 1_000L) {
                            lastLumaCheckMs = nowMs
                            val yPlane = imageProxy.planes.firstOrNull()
                            if (yPlane != null) {
                                val buffer = yPlane.buffer.duplicate()
                                val limit = buffer.remaining()
                                if (limit > 0) {
                                    var sum = 0L
                                    var count = 0
                                    var idx = 0
                                    while (idx < limit) {
                                        sum += buffer.get(idx).toInt() and 0xFF
                                        count++
                                        idx += 16
                                    }
                                    if (count > 0) {
                                        val avgLuma = sum.toFloat() / count
                                        val prev = lightClassifier.current
                                        val next = lightClassifier.onFrameLuminance(avgLuma)
                                        if (next != prev) {
                                            fusionEngine.onLightConditionChanged(next)
                                            _state.update { it.copy(lightCondition = next) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    val inputImage = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
                    faceDetector.process(inputImage)
                        .addOnSuccessListener { faces ->
                            val sample = if (faces.isEmpty()) {
                                FaceSample.NoFaceDetected
                            } else {
                                val face = faces.first()
                                FaceSample.FaceMetrics(
                                    leftEyeOpenProb = face.leftEyeOpenProbability,
                                    rightEyeOpenProb = face.rightEyeOpenProbability,
                                    headEulerAngleX = face.headEulerAngleX
                                )
                            }
                            onFaceSample(sample)
                        }
                        .addOnFailureListener { e ->
                            if (BuildConfig.DEBUG) Log.w("MonitoringService", "Face detection failed", e)
                        }
                        .addOnCompleteListener {
                            imageProxy.close()
                        }
                } catch (e: Exception) {
                    imageProxy.close()
                    if (BuildConfig.DEBUG) Log.w("MonitoringService", "Frame analysis failed", e)
                }
            }
            analysisUseCase = analysis

            try {
                provider.unbindAll()
                provider.bindToLifecycle(this, CameraSelector.DEFAULT_FRONT_CAMERA, preview, analysis)
            } catch (e: Exception) {
                if (BuildConfig.DEBUG) Log.e("MonitoringService", "Camera bind failed", e)
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun stopCamera() {
        try {
            analysisUseCase?.clearAnalyzer()
        } catch (_: Exception) {
        }
        try {
            cameraProvider?.unbindAll()
        } catch (_: Exception) {
        }
        previewUseCase = null
        analysisUseCase = null
        pendingSurfaceProvider = null
    }

    private fun setPreviewSurface(surfaceProvider: Preview.SurfaceProvider?) {
        pendingSurfaceProvider = surfaceProvider
        ContextCompat.getMainExecutor(this).execute {
            previewUseCase?.setSurfaceProvider(surfaceProvider)
        }
    }

    private fun clearPreviewSurfaceIfCurrent(surfaceProvider: Preview.SurfaceProvider?) {
        if (surfaceProvider == null || pendingSurfaceProvider === surfaceProvider) {
            pendingSurfaceProvider = null
            ContextCompat.getMainExecutor(this).execute {
                previewUseCase?.setSurfaceProvider(null)
            }
        }
    }

    private fun onFaceSample(sample: FaceSample) {
        if (!_state.value.isMonitoring) return
        val signal = eyeAnalyzer.analyze(sample)
        if (signal != null) {
            handleSignal(signal)
        } else if (eyeAnalyzer.hasSustainedOpen && _state.value.fatigueLevel == FatigueLevel.WARNING) {
            val next = fusionEngine.onSustainedEyesOpen()
            _state.update {
                it.copy(
                    fatigueLevel = next.level,
                    lastReason = next.lastReason
                )
            }
        }
    }

    private fun stopMonitoring() {
        val currentTripId = _state.value.clientTripId
        val stopGen = sessionGeneration.incrementAndGet()
        val driverId = currentDriverId ?: sessionManager.getDriverId()

        stopCamera()
        alertController.stopAlarm()
        cancelCriticalNotification()
        sensorSource.stop()
        locationTracker.stop()
        fusionEngine.acknowledgeCriticalAlarm()

        // Preserve pendingSyncCount so Readiness badge stays accurate immediately after stopping.
        _state.update {
            MonitoringState(
                isMonitoring = false,
                pendingSyncCount = it.pendingSyncCount
            )
        }

        if (currentTripId != null) {
            val endIso = utcIsoNow()
            serviceScope.launch {
                val existing = db.tripDao().findById(currentTripId)
                val nextSync = if (existing?.serverTripId == null) {
                    TripEntity.SYNC_PENDING_CREATE
                } else {
                    TripEntity.SYNC_PENDING_END
                }
                db.tripDao().markEnded(currentTripId, endIso, nextSync)
                if (driverId != null) {
                    refreshPendingCount(driverId)
                }
                // Signal UI only after endTimestamp is persisted in Room.
                if (sessionGeneration.get() == stopGen) {
                    _state.update { it.copy(lastCompletedTripId = currentTripId) }
                }
                FatigueSyncWorker.syncNow(applicationContext)
                if (sessionGeneration.get() == stopGen && !_state.value.isMonitoring) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }
        } else {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun acknowledgeAlarm() {
        alertController.stopAlarm()
        cancelCriticalNotification()
        val next = fusionEngine.acknowledgeCriticalAlarm()
        _state.update {
            it.copy(
                fatigueLevel = next.level,
                alarmRequiresManualAck = false,
                lastReason = null
            )
        }
    }

    private fun handleSignal(signal: DetectionSignal) {
        val current = _state.value
        if (!current.isMonitoring) return
        val tripId = current.clientTripId ?: return
        val driverId = currentDriverId ?: return

        val next = fusionEngine.ingest(signal)
        _state.update {
            it.copy(
                fatigueLevel = next.level,
                lightCondition = next.lightCondition,
                alarmRequiresManualAck = next.alarmRequiresManualAck,
                lastReason = next.lastReason
            )
        }

        if (next.level == FatigueLevel.CRITICAL) {
            alertController.startCriticalAlarm()
            postCriticalNotification(next.lastReason ?: "Fatigue detected")
        }

        val loc = locationTracker.location.value
        val eventEntity = FatigueEventEntity(
            clientEventId = UUID.randomUUID().toString(),
            clientTripId = tripId,
            eventTimestampIso = utcIsoNow(),
            // Persist escalated fusion level so a 3rd WARNING escalated to CRITICAL syncs as CRITICAL.
            fatigueLevel = next.level.name,
            primarySignal = next.primarySignal.name,
            lightCondition = next.lightCondition.name,
            eyeClosureScore = if (signal.source.name == "FACIAL") signal.score else null,
            driftScore = if (signal.source.name == "MOTION") signal.score else null,
            latitude = loc?.latitude,
            longitude = loc?.longitude,
            synced = false
        )
        serviceScope.launch {
            db.fatigueEventDao().insertEvent(eventEntity)
            refreshPendingCount(driverId)
            FatigueSyncWorker.enqueue(applicationContext)
        }
    }

    private fun refreshPendingCountAsync() {
        val driverId = sessionManager.getDriverId() ?: return
        serviceScope.launch {
            refreshPendingCount(driverId)
        }
    }

    private suspend fun refreshPendingCount(driverId: String) {
        val count = db.fatigueEventDao().countPendingForDriver(driverId)
        _state.update { it.copy(pendingSyncCount = count) }
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "RideAlert Active Monitoring",
                    NotificationManager.IMPORTANCE_LOW
                )
            )
            manager.createNotificationChannel(
                NotificationChannel(
                    CRITICAL_CHANNEL_ID,
                    "RideAlert Critical Fatigue Alerts",
                    NotificationManager.IMPORTANCE_HIGH
                )
            )
        }
    }

    private fun buildMonitoringNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this, 1,
            Intent(this, FatigueMonitoringService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("RideAlert Monitoring Active")
            .setContentText("Eye-closure and motion detection running.")
            .setSmallIcon(R.drawable.ic_stat_ridealert)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .addAction(0, "Stop Driving", stopIntent)
            .build()
    }

    private fun postCriticalNotification(reason: String) {
        val openIntent = PendingIntent.getActivity(
            this, 2, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = NotificationCompat.Builder(this, CRITICAL_CHANNEL_ID)
            .setContentTitle("CRITICAL FATIGUE ALERT")
            .setContentText("$reason. Pull over safely.")
            .setSmallIcon(R.drawable.ic_stat_ridealert)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .build()
        try {
            getSystemService(NotificationManager::class.java).notify(CRITICAL_NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
        }
    }

    private fun cancelCriticalNotification() {
        try {
            getSystemService(NotificationManager::class.java).cancel(CRITICAL_NOTIFICATION_ID)
        } catch (_: Exception) {
        }
    }

    private fun utcIsoNow(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date())
    }

    companion object {
        const val CHANNEL_ID = "ridealert_monitoring"
        const val CRITICAL_CHANNEL_ID = "ridealert_critical_alerts"
        const val NOTIFICATION_ID = 1001
        const val CRITICAL_NOTIFICATION_ID = 1002
        const val ACTION_START = "com.example.ridealert.action.START"
        const val ACTION_STOP = "com.example.ridealert.action.STOP"
        const val ACTION_ACK_ALARM = "com.example.ridealert.action.ACK_ALARM"

        private val _state = MutableStateFlow(MonitoringState())
        val state: StateFlow<MonitoringState> = _state.asStateFlow()

        @Volatile
        private var activeInstance: FatigueMonitoringService? = null

        fun attachPreview(surfaceProvider: Preview.SurfaceProvider) {
            activeInstance?.setPreviewSurface(surfaceProvider)
        }

        fun detachPreview(surfaceProvider: Preview.SurfaceProvider? = null) {
            activeInstance?.clearPreviewSurfaceIfCurrent(surfaceProvider)
        }

        fun clearLastCompletedTrip() {
            _state.update { it.copy(lastCompletedTripId = null) }
        }

        fun start(context: Context) {
            val intent = Intent(context, FatigueMonitoringService::class.java).apply { action = ACTION_START }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.startService(Intent(context, FatigueMonitoringService::class.java).apply { action = ACTION_STOP })
        }

        fun acknowledgeAlarm(context: Context) {
            context.startService(Intent(context, FatigueMonitoringService::class.java).apply { action = ACTION_ACK_ALARM })
        }
    }
}

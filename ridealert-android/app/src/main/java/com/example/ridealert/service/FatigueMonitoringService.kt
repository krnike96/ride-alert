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
import android.util.Log
import androidx.annotation.OptIn
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import com.example.ridealert.BuildConfig
import com.example.ridealert.MainActivity
import com.example.ridealert.data.local.AppDatabase
import com.example.ridealert.data.local.FatigueEventEntity
import com.example.ridealert.data.local.SessionManager
import com.example.ridealert.data.local.TripEntity
import com.example.ridealert.data.worker.FatigueSyncWorker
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

data class MonitoringState(
    val isMonitoring: Boolean = false,
    val clientTripId: String? = null,
    val fatigueLevel: FatigueLevel = FatigueLevel.NORMAL,
    val lightCondition: LightCondition = LightCondition.NORMAL,
    val alarmRequiresManualAck: Boolean = false,
    val lastReason: String? = null,
    val pendingSyncCount: Int = 0
)

/**
 * Owns the ENTIRE monitoring pipeline: CameraX + ML Kit, IMU/light sensors, GPS,
 * fusion state machine, alerting, and offline Room persistence.
 * Extends LifecycleService so eye-closure monitoring keeps running across tab switches and backgrounding.
 */
class FatigueMonitoringService : LifecycleService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val config = DetectionConfig()
    private val eyeAnalyzer = EyeClosureAnalyzer(config)
    private val driftAnalyzer = DriftAnalyzer(config)
    private val lightClassifier = LightConditionClassifier(config)
    private val fusionEngine = FatigueFusionEngine(config)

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
                driftAnalyzer.analyze(sample)?.let { handleSignal(it) }
            },
            onLightChanged = { condition ->
                fusionEngine.onLightConditionChanged(condition)
                _state.value = _state.value.copy(lightCondition = condition)
            }
        )
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_START -> startMonitoring()
            ACTION_STOP -> stopMonitoring()
            ACTION_ACK_ALARM -> acknowledgeAlarm()
        }
        return START_STICKY
    }

    override fun onDestroy() {
        stopCamera()
        alertController.stopAlarm()
        sensorSource.stop()
        locationTracker.stop()
        analyzerExecutor.shutdown()
        faceDetector.close()
        activeInstance = null
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun startMonitoring() {
        if (_state.value.isMonitoring) return
        val driverId = sessionManager.getDriverId() ?: run {
            stopSelf()
            return
        }

        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        activeInstance = this
        eyeAnalyzer.reset()
        driftAnalyzer.reset()

        val clientTripId = UUID.randomUUID().toString()
        val nowIso = utcIsoNow()
        val deviceId = sessionManager.getOrCreateDeviceIdentifier()

        _state.value = MonitoringState(
            isMonitoring = true,
            clientTripId = clientTripId,
            fatigueLevel = FatigueLevel.NORMAL,
            lightCondition = lightClassifier.current
        )

        sensorSource.start()
        locationTracker.start()
        startCameraIfPermitted()

        serviceScope.launch {
            db.tripDao().upsert(
                TripEntity(
                    clientTripId = clientTripId,
                    driverId = driverId,
                    deviceIdentifier = deviceId,
                    startTimestampIso = nowIso,
                    status = TripEntity.STATUS_ACTIVE,
                    syncStatus = TripEntity.SYNC_PENDING_CREATE
                )
            )
            refreshPendingCount()
            FatigueSyncWorker.enqueue(applicationContext)
        }
    }

    private fun startCameraIfPermitted() {
        val hasCamera = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (!hasCamera) return

        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            if (!_state.value.isMonitoring) return@addListener
            val provider = future.get()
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
                    .addOnCompleteListener {
                        imageProxy.close()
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
        } else if (eyeAnalyzer.hasSustainedOpen) {
            val next = fusionEngine.onSustainedEyesOpen()
            _state.value = _state.value.copy(
                fatigueLevel = next.level,
                lastReason = next.lastReason
            )
        }
    }

    private fun stopMonitoring() {
        val currentTripId = _state.value.clientTripId
        stopCamera()
        alertController.stopAlarm()
        sensorSource.stop()
        locationTracker.stop()
        fusionEngine.acknowledgeCriticalAlarm()

        _state.value = MonitoringState(isMonitoring = false)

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
                FatigueSyncWorker.enqueue(applicationContext)
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        } else {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun acknowledgeAlarm() {
        alertController.stopAlarm()
        val next = fusionEngine.acknowledgeCriticalAlarm()
        _state.value = _state.value.copy(
            fatigueLevel = next.level,
            alarmRequiresManualAck = false,
            lastReason = null
        )
    }

    private fun handleSignal(signal: DetectionSignal) {
        val next = fusionEngine.ingest(signal)
        _state.value = _state.value.copy(
            fatigueLevel = next.level,
            lightCondition = next.lightCondition,
            alarmRequiresManualAck = next.alarmRequiresManualAck,
            lastReason = next.lastReason
        )

        if (next.level == FatigueLevel.CRITICAL) {
            alertController.startCriticalAlarm()
        }

        val tripId = _state.value.clientTripId ?: return
        val loc = locationTracker.location.value
        val eventEntity = FatigueEventEntity(
            clientEventId = UUID.randomUUID().toString(),
            clientTripId = tripId,
            eventTimestampIso = utcIsoNow(),
            fatigueLevel = signal.severity.name,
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
            refreshPendingCount()
            FatigueSyncWorker.enqueue(applicationContext)
        }
    }

    private suspend fun refreshPendingCount() {
        val count = db.fatigueEventDao().countPending()
        _state.value = _state.value.copy(pendingSyncCount = count)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "RideAlert Active Monitoring",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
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
            .setContentText("Eye-closure & motion detection running.")
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .addAction(0, "Stop Driving", stopIntent)
            .build()
    }

    private fun utcIsoNow(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date())
    }

    companion object {
        const val CHANNEL_ID = "ridealert_monitoring"
        const val NOTIFICATION_ID = 1001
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

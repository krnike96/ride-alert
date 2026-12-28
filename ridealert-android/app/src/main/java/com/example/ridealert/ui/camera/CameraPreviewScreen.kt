package com.example.ridealert.ui.camera

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Nightlight
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Sensors
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.example.ridealert.data.local.AppDatabase
import com.example.ridealert.data.local.TripEntity
import com.example.ridealert.domain.detection.FatigueLevel
import com.example.ridealert.domain.detection.LightCondition
import com.example.ridealert.service.FatigueMonitoringService
import com.example.ridealert.theme.AlertRed
import com.example.ridealert.theme.DeepSlate
import com.example.ridealert.theme.PureWhite
import com.example.ridealert.theme.RideAlertMonoStyle
import com.example.ridealert.theme.RideAlertSpacing
import com.example.ridealert.ui.components.ReadinessRow
import com.example.ridealert.ui.components.RideAlertDangerButton
import com.example.ridealert.ui.components.RideAlertPrimaryButton
import com.example.ridealert.ui.components.RideAlertSecondaryButton
import com.example.ridealert.ui.components.SectionCard
import com.example.ridealert.ui.components.StatusBanner
import com.example.ridealert.ui.components.StatusPill
import com.example.ridealert.ui.components.StatusTone
import com.example.ridealert.ui.components.SyncBadge
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

private data class PostTripSummary(
    val clientTripId: String,
    val durationLabel: String,
    val warningCount: Int,
    val criticalCount: Int,
    val tripSynced: Boolean,
    val unsyncedEventCount: Int
)

private fun isNetworkConnected(context: Context): Boolean {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
    val network = cm.activeNetwork ?: return false
    val caps = cm.getNetworkCapabilities(network) ?: return false
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}

private fun parseIsoMillisSafe(iso: String?): Long? {
    if (iso.isNullOrBlank()) return null
    val patterns = listOf(
        "yyyy-MM-dd'T'HH:mm:ss.SSSX",
        "yyyy-MM-dd'T'HH:mm:ssX",
        "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
        "yyyy-MM-dd'T'HH:mm:ss'Z'"
    )
    for (pattern in patterns) {
        try {
            val parser = SimpleDateFormat(pattern, Locale.US)
            parser.timeZone = TimeZone.getTimeZone("UTC")
            val parsed = parser.parse(iso)
            if (parsed != null) return parsed.time
        } catch (_: Exception) {
            // Try next pattern
        }
    }
    return null
}

private fun formatDurationLabel(startIso: String?, endIso: String?): String {
    val startMs = parseIsoMillisSafe(startIso) ?: return "Unavailable"
    val endMs = parseIsoMillisSafe(endIso) ?: return "Unavailable"
    val totalSeconds = ((endMs - startMs) / 1000L).coerceAtLeast(0L)
    val mins = totalSeconds / 60L
    val secs = totalSeconds % 60L
    return when {
        mins >= 60L -> "${mins / 60L}h ${mins % 60L}m"
        mins > 0L -> "${mins}m ${secs}s"
        else -> "${secs}s"
    }
}

/**
 * Pure presentation layer: only attaches/detaches the optional camera preview surface.
 * Eye-closure + motion + light + GPS detection all run inside FatigueMonitoringService.
 */
@Composable
fun CameraPreviewScreen(@Suppress("UNUSED_PARAMETER") driverId: String) {
    val context = LocalContext.current
    val state by FatigueMonitoringService.state.collectAsState()

    val requiredPermissions = remember {
        buildList {
            add(Manifest.permission.CAMERA)
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()
    }

    fun checkCamera() = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    fun checkLocation() = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    fun checkNotifications() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    } else {
        true
    }

    var hasCamera by remember { mutableStateOf(checkCamera()) }
    var hasLocation by remember { mutableStateOf(checkLocation()) }
    var hasNotifications by remember { mutableStateOf(checkNotifications()) }
    var permissionRequestedOnce by remember { mutableStateOf(false) }

    val sensorManager = remember { context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager }
    val hasMotionSensor = remember { sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null }
    val hasLightSensor = remember { sensorManager?.getDefaultSensor(Sensor.TYPE_LIGHT) != null }
    val isOnline = remember(state.isMonitoring, state.pendingSyncCount) { isNetworkConnected(context) }

    var wasMonitoring by remember { mutableStateOf(state.isMonitoring) }
    var lastTripId by remember { mutableStateOf(state.clientTripId) }
    var postTripSummary by remember { mutableStateOf<PostTripSummary?>(null) }

    LaunchedEffect(state.isMonitoring, state.clientTripId) {
        if (state.isMonitoring && !state.clientTripId.isNullOrBlank()) {
            lastTripId = state.clientTripId
            wasMonitoring = true
        } else if (wasMonitoring && !state.isMonitoring) {
            wasMonitoring = false
            val completedTripId = lastTripId
            if (!completedTripId.isNullOrBlank()) {
                val db = AppDatabase.getDatabase(context)
                val trip = db.tripDao().findById(completedTripId)
                val events = db.fatigueEventDao().getRecentEvents()
                    .filter { it.clientTripId == completedTripId }
                val warningCount = events.count { it.fatigueLevel == "WARNING" }
                val criticalCount = events.count { it.fatigueLevel == "CRITICAL" }
                val unsyncedEvents = events.count { !it.synced }
                postTripSummary = PostTripSummary(
                    clientTripId = completedTripId,
                    durationLabel = formatDurationLabel(trip?.startTimestampIso, trip?.endTimestampIso),
                    warningCount = warningCount,
                    criticalCount = criticalCount,
                    tripSynced = trip?.syncStatus == TripEntity.SYNC_SYNCED,
                    unsyncedEventCount = unsyncedEvents
                )
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        hasCamera = grants[Manifest.permission.CAMERA] == true || checkCamera()
        hasLocation = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true || checkLocation()
        hasNotifications = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            grants[Manifest.permission.POST_NOTIFICATIONS] == true || checkNotifications()
        } else {
            true
        }
        permissionRequestedOnce = true
    }

    fun openAppSettings() {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
        }
        context.startActivity(intent)
    }

    var attachedSurfaceProvider by remember { mutableStateOf<androidx.camera.core.Preview.SurfaceProvider?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            // Detach only this view's surface provider so service keeps running CameraX ImageAnalysis.
            FatigueMonitoringService.detachPreview(attachedSurfaceProvider)
            attachedSurfaceProvider = null
        }
    }

    val hasRequiredPermissions = hasCamera && hasLocation

    // 1. Active Monitoring Mode (dark low-distraction surface + static critical alert)
    if (state.isMonitoring) {
        Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    PreviewView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        // COMPATIBLE (TextureView) avoids black SurfaceView z-order issues inside Compose overlays.
                        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                        attachedSurfaceProvider = surfaceProvider
                        FatigueMonitoringService.attachPreview(surfaceProvider)
                    }
                }
            )

            // Top solid-scrim status strip (no blur or infinite animation)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(DeepSlate.copy(alpha = 0.88f))
                    .padding(horizontal = RideAlertSpacing.lg, vertical = RideAlertSpacing.md),
                verticalArrangement = Arrangement.spacedBy(RideAlertSpacing.sm)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val pillTone = when (state.fatigueLevel) {
                        FatigueLevel.NORMAL -> StatusTone.AMBER
                        FatigueLevel.WARNING -> StatusTone.AMBER
                        FatigueLevel.CRITICAL -> StatusTone.CRITICAL
                    }
                    val pillLabel = when (state.fatigueLevel) {
                        FatigueLevel.NORMAL -> "Monitoring Active"
                        FatigueLevel.WARNING -> "Warning Active"
                        FatigueLevel.CRITICAL -> "Critical Alert"
                    }
                    StatusPill(text = pillLabel, tone = pillTone)
                    SyncBadge(pendingCount = state.pendingSyncCount)
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(RideAlertSpacing.sm)
                ) {
                    val isLowLight = state.lightCondition == LightCondition.LOW
                    StatusPill(
                        text = if (isLowLight) "Low-light fallback (motion primary)" else "Daylight dual signal",
                        tone = StatusTone.NEUTRAL,
                        icon = if (isLowLight) Icons.Outlined.Nightlight else Icons.Outlined.LightMode
                    )
                }
            }

            // Bottom solid-scrim control bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(DeepSlate.copy(alpha = 0.92f))
                    .padding(RideAlertSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(RideAlertSpacing.md)
            ) {
                if (state.fatigueLevel == FatigueLevel.WARNING) {
                    StatusBanner(
                        text = state.lastReason ?: "Drowsiness warning detected. Stay alert or take a break.",
                        tone = StatusTone.AMBER,
                        icon = Icons.Outlined.WarningAmber
                    )
                }

                RideAlertDangerButton(
                    text = "Stop Driving",
                    minHeight = RideAlertSpacing.drivingTouchTarget,
                    onClick = { FatigueMonitoringService.stop(context) }
                )
            }

            // Static high-contrast critical alert (no flashing, manual acknowledgement required)
            if (state.alarmRequiresManualAck) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(AlertRed)
                        .padding(RideAlertSpacing.xxl),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Spacer(modifier = Modifier.height(RideAlertSpacing.xl))

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(RideAlertSpacing.lg)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ErrorOutline,
                            contentDescription = null,
                            tint = PureWhite,
                            modifier = Modifier.size(64.dp)
                        )
                        Text(
                            text = "CRITICAL ALERT",
                            style = MaterialTheme.typography.displaySmall,
                            color = PureWhite,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = state.lastReason ?: "Fatigue detected",
                            style = MaterialTheme.typography.headlineMedium,
                            color = PureWhite,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "Pull over safely when possible before acknowledging this alert.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = PureWhite,
                            textAlign = TextAlign.Center
                        )
                    }

                    Button(
                        onClick = { FatigueMonitoringService.acknowledgeAlarm(context) },
                        shape = MaterialTheme.shapes.small,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PureWhite,
                            contentColor = DeepSlate
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 64.dp)
                    ) {
                        Text(
                            text = "Acknowledge alarm",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }
        }
        return
    }

    // 2. Contextual Permission & Privacy Explainer (before raw OS dialogs)
    if (!hasRequiredPermissions) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .verticalScroll(rememberScrollState())
                .padding(RideAlertSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(RideAlertSpacing.lg)
        ) {
            Column {
                Text(
                    text = "Permissions required",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Grant access so RideAlert can monitor fatigue safely while you drive.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            SectionCard {
                ReadinessRow(
                    title = "Camera",
                    subtitle = "Analyzes eye closure locally in memory. No video is stored or uploaded.",
                    statusLabel = if (hasCamera) "Granted" else "Required",
                    tone = if (hasCamera) StatusTone.HEALTHY else StatusTone.AMBER,
                    icon = Icons.Outlined.CameraAlt
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                ReadinessRow(
                    title = "Location",
                    subtitle = "Attaches GPS coordinates to warning and critical fatigue events only.",
                    statusLabel = if (hasLocation) "Granted" else "Required",
                    tone = if (hasLocation) StatusTone.HEALTHY else StatusTone.AMBER,
                    icon = Icons.Outlined.LocationOn
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                ReadinessRow(
                    title = "Notifications",
                    subtitle = "Keeps active trip status visible when switching apps or locking screen.",
                    statusLabel = if (hasNotifications) "Granted" else "Recommended",
                    tone = if (hasNotifications) StatusTone.HEALTHY else StatusTone.NEUTRAL,
                    icon = Icons.Outlined.Notifications
                )
            }

            StatusBanner(
                text = "Privacy guarantee: face analysis runs on this device only. Only event timestamps, severity, and event coordinates are synced.",
                tone = StatusTone.NEUTRAL,
                icon = Icons.Outlined.Shield
            )

            RideAlertPrimaryButton(
                text = "Continue and grant permissions",
                minHeight = 52.dp,
                onClick = { permissionLauncher.launch(requiredPermissions) }
            )

            if (permissionRequestedOnce) {
                RideAlertSecondaryButton(
                    text = "Open app settings",
                    onClick = { openAppSettings() }
                )
            }
        }
        return
    }

    // 3. Pre-Drive Readiness Screen (calm stationary light theme)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(RideAlertSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(RideAlertSpacing.lg)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Ready to drive",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Verify device readiness before starting your trip.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        SyncBadge(pendingCount = state.pendingSyncCount)

        if (!isOnline) {
            StatusBanner(
                text = "You are offline. Monitoring works normally and events queue locally until you reconnect.",
                tone = StatusTone.AMBER,
                icon = Icons.Outlined.CloudOff
            )
        }

        SectionCard {
            Text(
                text = "Device readiness",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(RideAlertSpacing.sm))

            ReadinessRow(
                title = "Camera permission",
                subtitle = "Binds when monitoring starts",
                statusLabel = "Ready",
                tone = StatusTone.HEALTHY,
                icon = Icons.Outlined.CameraAlt
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            ReadinessRow(
                title = "Location permission",
                subtitle = "Records event coordinates on alerts",
                statusLabel = "Ready",
                tone = StatusTone.HEALTHY,
                icon = Icons.Outlined.LocationOn
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            ReadinessRow(
                title = "Notifications",
                subtitle = "Foreground trip indicator and alarm",
                statusLabel = if (hasNotifications) "Ready" else "Off",
                tone = if (hasNotifications) StatusTone.HEALTHY else StatusTone.AMBER,
                icon = Icons.Outlined.Notifications,
                actionLabel = if (hasNotifications) null else "Settings",
                onAction = if (hasNotifications) null else { { openAppSettings() } }
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            ReadinessRow(
                title = "Motion and light sensors",
                subtitle = when {
                    hasMotionSensor && hasLightSensor -> "Accelerometer and ambient light detected"
                    hasMotionSensor -> "Accelerometer detected (no light sensor)"
                    else -> "Accelerometer unavailable on device"
                },
                statusLabel = if (hasMotionSensor) "Ready" else "Limited",
                tone = if (hasMotionSensor) StatusTone.HEALTHY else StatusTone.AMBER,
                icon = Icons.Outlined.Sensors
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            ReadinessRow(
                title = "Network sync",
                subtitle = if (isOnline) "Connected to upload trips and alerts" else "Offline queue active",
                statusLabel = if (isOnline) "Online" else "Offline",
                tone = if (isOnline) StatusTone.HEALTHY else StatusTone.AMBER,
                icon = if (isOnline) Icons.Outlined.CloudDone else Icons.Outlined.CloudQueue
            )
        }

        StatusBanner(
            text = "Mount your phone facing your face before starting. Monitoring continues if you switch apps or lock the screen.",
            tone = StatusTone.NEUTRAL,
            icon = Icons.Outlined.CheckCircle
        )

        Spacer(modifier = Modifier.weight(1f))

        RideAlertPrimaryButton(
            text = "Start Monitoring",
            minHeight = RideAlertSpacing.drivingTouchTarget,
            onClick = { FatigueMonitoringService.start(context) }
        )
    }

    // 4. Post-Trip Summary Dialog (from real local Room data)
    postTripSummary?.let { summary ->
        val hasPendingSync = !summary.tripSynced || summary.unsyncedEventCount > 0
        AlertDialog(
            onDismissRequest = { postTripSummary = null },
            title = { Text("Trip completed") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(RideAlertSpacing.sm)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Duration", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(summary.durationLabel, style = RideAlertMonoStyle, fontWeight = FontWeight.SemiBold)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Warning events", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(summary.warningCount.toString(), style = RideAlertMonoStyle, fontWeight = FontWeight.SemiBold)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Critical events", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(summary.criticalCount.toString(), style = RideAlertMonoStyle, fontWeight = FontWeight.SemiBold)
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    StatusPill(
                        text = if (hasPendingSync) {
                            "Sync pending (${summary.unsyncedEventCount} events queued)"
                        } else {
                            "Synced to fleet dashboard"
                        },
                        tone = if (hasPendingSync) StatusTone.AMBER else StatusTone.HEALTHY,
                        icon = if (hasPendingSync) Icons.Outlined.CloudQueue else Icons.Outlined.CloudDone
                    )
                    Text(
                        text = "Counts reflect events recorded locally on this device for this trip.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { postTripSummary = null }) {
                    Text("Done", fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }
}

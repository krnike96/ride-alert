package com.example.ridealert.ui.camera

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import com.example.ridealert.domain.detection.FatigueLevel
import com.example.ridealert.domain.detection.LightCondition
import com.example.ridealert.service.FatigueMonitoringService
import com.example.ridealert.theme.GlassSurfaceDark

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

    var hasPermissions by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        hasPermissions = grants[Manifest.permission.CAMERA] == true &&
            grants[Manifest.permission.ACCESS_FINE_LOCATION] == true
    }

    LaunchedEffect(Unit) {
        if (!hasPermissions) {
            permissionLauncher.launch(requiredPermissions)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            // Detach visual preview ONLY — service keeps running CameraX ImageAnalysis.
            FatigueMonitoringService.detachPreview()
        }
    }

    if (!hasPermissions) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                "Camera and Location permissions are required for driver fatigue monitoring.",
                textAlign = TextAlign.Center,
                color = Color.White
            )
            Spacer(modifier = Modifier.height(16.dp))
            Button(onClick = { permissionLauncher.launch(requiredPermissions) }) {
                Text("Grant Permissions")
            }
        }
        return
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (state.isMonitoring) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    PreviewView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                        FatigueMonitoringService.attachPreview(surfaceProvider)
                    }
                },
                update = { previewView ->
                    FatigueMonitoringService.attachPreview(previewView.surfaceProvider)
                }
            )
        } else {
            Box(modifier = Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
                Text(
                    "Camera paused.\nTap 'Start Driving' to begin monitoring.",
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
            }
        }

        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            if (state.isMonitoring) {
                val modeLabel = if (state.lightCondition == LightCondition.LOW) {
                    "Low-Light Mode (Motion Primary)"
                } else {
                    "Daylight Mode (Dual Signal)"
                }
                Text(
                    text = "$modeLabel • Queued: ${state.pendingSyncCount}",
                    color = Color.White,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier
                        .background(GlassSurfaceDark, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }

            Spacer(modifier = Modifier.weight(1f))

            if (state.isMonitoring) {
                val statusText = when (state.fatigueLevel) {
                    FatigueLevel.NORMAL -> "Monitoring Active"
                    FatigueLevel.WARNING -> "WARNING: ${state.lastReason ?: "Drowsiness"}"
                    FatigueLevel.CRITICAL -> "CRITICAL: ${state.lastReason ?: "WAKE UP!"}"
                }
                val color = when (state.fatigueLevel) {
                    FatigueLevel.NORMAL -> MaterialTheme.colorScheme.primary
                    FatigueLevel.WARNING -> Color(0xFFFFA500)
                    FatigueLevel.CRITICAL -> MaterialTheme.colorScheme.error
                }
                Text(
                    text = statusText,
                    color = color,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.padding(bottom = 12.dp)
                )
                Button(
                    onClick = { FatigueMonitoringService.stop(context) },
                    modifier = Modifier.fillMaxWidth().height(60.dp),
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Stop Driving", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                }
            } else {
                Button(
                    onClick = { FatigueMonitoringService.start(context) },
                    modifier = Modifier.fillMaxWidth().height(60.dp),
                    shape = RoundedCornerShape(50)
                ) {
                    Text("Start Driving", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                }
            }
        }

        AnimatedVisibility(
            visible = state.alarmRequiresManualAck,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Box(
                modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.7f)),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .padding(24.dp)
                        .background(GlassSurfaceDark, RoundedCornerShape(24.dp))
                        .border(2.dp, MaterialTheme.colorScheme.error, RoundedCornerShape(24.dp))
                        .padding(32.dp)
                ) {
                    Text(
                        text = "CRITICAL ALERT!\n${state.lastReason ?: "FATIGUE DETECTED"}",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    Button(
                        onClick = { FatigueMonitoringService.acknowledgeAlarm(context) },
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.height(56.dp)
                    ) {
                        Text("ACKNOWLEDGE ALARM", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

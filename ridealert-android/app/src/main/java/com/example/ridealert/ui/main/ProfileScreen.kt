package com.example.ridealert.ui.main

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.ridealert.BuildConfig
import com.example.ridealert.data.ApiClient
import com.example.ridealert.data.local.SessionManager
import com.example.ridealert.service.FatigueMonitoringService
import com.example.ridealert.theme.DeepSlate
import com.example.ridealert.theme.Mist
import com.example.ridealert.theme.RideAlertMonoStyle
import com.example.ridealert.theme.RideAlertSpacing
import com.example.ridealert.ui.components.EmptyStateView
import com.example.ridealert.ui.components.ReadinessRow
import com.example.ridealert.ui.components.RideAlertDangerButton
import com.example.ridealert.ui.components.SectionCard
import com.example.ridealert.ui.components.StatusBanner
import com.example.ridealert.ui.components.StatusPill
import com.example.ridealert.ui.components.StatusTone
import kotlinx.coroutines.launch

@Composable
fun ProfileScreen(onLogout: () -> Unit = {}) {
    val context = LocalContext.current
    val sessionManager = remember { SessionManager(context) }
    val coroutineScope = rememberCoroutineScope()
    val monitoringState by FatigueMonitoringService.state.collectAsState()

    var profile by remember { mutableStateOf(sessionManager.getCachedProfile()) }
    var isOffline by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(profile == null) }
    var confirmLogout by remember { mutableStateOf(false) }

    val hasCamera = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    val hasLocation = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    val hasNotifications = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    } else {
        true
    }

    fun openAppSettings() {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
        }
        context.startActivity(intent)
    }

    fun refreshProfile() {
        val token = sessionManager.getAuthToken() ?: run {
            isLoading = false
            isOffline = true
            return
        }
        coroutineScope.launch {
            try {
                val fresh = ApiClient.get(context).getDriverProfile("Bearer $token")
                sessionManager.saveCachedProfile(fresh)
                profile = fresh
                isOffline = false
            } catch (_: Exception) {
                // Keep raw server details and exceptions hidden from the driver.
                isOffline = true
            } finally {
                isLoading = false
            }
        }
    }

    LaunchedEffect(Unit) {
        refreshProfile()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = RideAlertSpacing.lg, vertical = RideAlertSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(RideAlertSpacing.lg)
    ) {
        Column {
            Text(
                text = "Profile",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "Driver identity, device permissions, and privacy",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (isOffline && profile != null) {
            StatusBanner(
                text = "Offline mode: showing your saved driver profile.",
                tone = StatusTone.AMBER,
                icon = Icons.Outlined.CloudOff,
                actionLabel = "Retry",
                onAction = { refreshProfile() }
            )
        }

        when {
            isLoading -> {
                SectionCard {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = RideAlertSpacing.xxl),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            profile != null -> {
                val p = profile!!
                val initials = p.name
                    .trim()
                    .split(" ")
                    .filter { it.isNotBlank() }
                    .take(2)
                    .joinToString("") { it.first().uppercaseChar().toString() }
                    .ifBlank { "DR" }

                SectionCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(RideAlertSpacing.md)
                    ) {
                        Box(
                            modifier = Modifier.size(48.dp).background(DeepSlate, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = initials,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = Mist
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = p.name,
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = p.employeeCode,
                                style = RideAlertMonoStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusPill(
                            text = if (p.hasLicence) "Licensed" else "Check licence",
                            tone = if (p.hasLicence) StatusTone.HEALTHY else StatusTone.AMBER
                        )
                    }

                    Spacer(modifier = Modifier.height(RideAlertSpacing.lg))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(modifier = Modifier.height(RideAlertSpacing.md))

                    ProfileRow("Vehicle type", p.defaultVehicleType.replace('_', ' '))
                    ProfileRow("Personal contact", p.personalContact ?: "Not set")
                    ProfileRow("Emergency contact", p.emergencyContact ?: "Not set")
                    ProfileRow("Address", p.address ?: "Not set")
                }
            }

            else -> {
                SectionCard {
                    EmptyStateView(
                        title = "Profile unavailable offline",
                        message = "Connect to the internet once to download and cache your driver profile on this device.",
                        icon = Icons.Outlined.CloudOff,
                        actionLabel = "Retry",
                        onAction = {
                            isLoading = true
                            refreshProfile()
                        }
                    )
                }
            }
        }

        SectionCard {
            Text(
                text = "Permissions",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Required for continuous fatigue monitoring and alert delivery.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(RideAlertSpacing.sm))

            ReadinessRow(
                title = "Camera",
                subtitle = "On-device eye closure analysis",
                statusLabel = if (hasCamera) "Granted" else "Needed",
                tone = if (hasCamera) StatusTone.HEALTHY else StatusTone.AMBER,
                icon = Icons.Outlined.CameraAlt,
                actionLabel = if (hasCamera) null else "Settings",
                onAction = if (hasCamera) null else { { openAppSettings() } }
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            ReadinessRow(
                title = "Location",
                subtitle = "Coordinates recorded with fatigue events",
                statusLabel = if (hasLocation) "Granted" else "Needed",
                tone = if (hasLocation) StatusTone.HEALTHY else StatusTone.AMBER,
                icon = Icons.Outlined.LocationOn,
                actionLabel = if (hasLocation) null else "Settings",
                onAction = if (hasLocation) null else { { openAppSettings() } }
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            ReadinessRow(
                title = "Notifications",
                subtitle = "Active trip status and fatigue alerts",
                statusLabel = if (hasNotifications) "Granted" else "Needed",
                tone = if (hasNotifications) StatusTone.HEALTHY else StatusTone.AMBER,
                icon = Icons.Outlined.Notifications,
                actionLabel = if (hasNotifications) null else "Settings",
                onAction = if (hasNotifications) null else { { openAppSettings() } }
            )
        }

        SectionCard {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(RideAlertSpacing.sm)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Shield,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Privacy and data handling",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(modifier = Modifier.height(RideAlertSpacing.sm))
            Text(
                text = "Camera frames are processed in memory on this device only. RideAlert does not record or upload video or photos. Only trip timestamps, fatigue event metadata, and event coordinates are synced to your fleet dashboard.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        SectionCard {
            Text(
                text = "App information",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(RideAlertSpacing.sm))
            ProfileRow("Version", BuildConfig.VERSION_NAME)
            ProfileRow("Storage", "Offline queue enabled (auto-sync when online)")
        }

        RideAlertDangerButton(
            text = "Sign out",
            onClick = { confirmLogout = true }
        )

        Spacer(modifier = Modifier.height(RideAlertSpacing.sm))
    }

    if (confirmLogout) {
        AlertDialog(
            onDismissRequest = { confirmLogout = false },
            title = { Text("Sign out of RideAlert?") },
            text = {
                Text(
                    if (monitoringState.isMonitoring) {
                        "Monitoring is currently active. Signing out will stop the active trip and clear your session on this device."
                    } else {
                        "You will need your employee code and PIN to sign in again."
                    }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmLogout = false
                    onLogout()
                }) {
                    Text("Sign out", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmLogout = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun ProfileRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(start = RideAlertSpacing.lg)
        )
    }
}

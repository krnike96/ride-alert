package com.example.ridealert.ui.main

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.ridealert.service.FatigueMonitoringService
import com.example.ridealert.theme.DeepSlate
import com.example.ridealert.theme.RideAlertTheme
import com.example.ridealert.theme.SignalAmber
import com.example.ridealert.ui.camera.CameraPreviewScreen

@Composable
fun MainScreen(
    driverId: String,
    onLogout: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val monitoringState by FatigueMonitoringService.state.collectAsState()
    val isDriving = monitoringState.isMonitoring

    RideAlertTheme(darkTheme = isDriving) {
        Scaffold(
            modifier = modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                if (!isDriving) {
                    Column {
                        HorizontalDivider(
                            thickness = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 0.dp
                        ) {
                            val navColors = NavigationBarItemDefaults.colors(
                                selectedIconColor = DeepSlate,
                                selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                indicatorColor = SignalAmber.copy(alpha = 0.25f),
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            NavigationBarItem(
                                selected = selectedTab == 0,
                                onClick = { selectedTab = 0 },
                                label = { Text("Drive") },
                                icon = {
                                    Icon(
                                        imageVector = if (selectedTab == 0) Icons.Filled.DirectionsCar else Icons.Outlined.DirectionsCar,
                                        contentDescription = "Drive"
                                    )
                                },
                                colors = navColors
                            )
                            NavigationBarItem(
                                selected = selectedTab == 1,
                                onClick = { selectedTab = 1 },
                                label = { Text("Activity") },
                                icon = {
                                    Icon(
                                        imageVector = if (selectedTab == 1) Icons.Filled.History else Icons.Outlined.History,
                                        contentDescription = "Activity"
                                    )
                                },
                                colors = navColors
                            )
                            NavigationBarItem(
                                selected = selectedTab == 2,
                                onClick = { selectedTab = 2 },
                                label = { Text("Profile") },
                                icon = {
                                    Icon(
                                        imageVector = if (selectedTab == 2) Icons.Filled.Person else Icons.Outlined.Person,
                                        contentDescription = "Profile"
                                    )
                                },
                                colors = navColors
                            )
                        }
                    }
                }
            }
        ) { paddingValues ->
            Box(modifier = Modifier.fillMaxSize().padding(paddingValues)) {
                if (isDriving || selectedTab == 0) {
                    CameraPreviewScreen(driverId = driverId)
                } else {
                    when (selectedTab) {
                        1 -> ActivityScreen(driverId = driverId)
                        2 -> ProfileScreen(driverId = driverId, onLogout = onLogout)
                    }
                }
            }
        }
    }
}

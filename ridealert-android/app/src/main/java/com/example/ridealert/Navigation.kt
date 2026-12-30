package com.example.ridealert

import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.example.ridealert.data.ApiClient
import com.example.ridealert.data.local.SessionManager
import com.example.ridealert.data.worker.FatigueSyncWorker
import com.example.ridealert.service.FatigueMonitoringService
import com.example.ridealert.ui.camera.LoginScreen
import com.example.ridealert.ui.main.MainScreen

@Composable
fun MainNavigation() {
    val context = LocalContext.current
    val sessionManager = remember { SessionManager(context) }
    val monitoringState by FatigueMonitoringService.state.collectAsState()
    var pendingSessionExpiry by remember { mutableStateOf(false) }

    val startDestination = remember {
        if (sessionManager.hasActiveSession()) {
            Main(sessionManager.getDriverId() ?: "")
        } else {
            Login
        }
    }
    val backStack = rememberNavBackStack(startDestination)

    LaunchedEffect(Unit) {
        ApiClient.sessionExpired.collect {
            FatigueSyncWorker.cancelAll(context)
            // Never stop active fatigue monitoring or redirect to Login mid-trip.
            if (FatigueMonitoringService.state.value.isMonitoring) {
                pendingSessionExpiry = true
            } else {
                FatigueMonitoringService.stop(context)
                backStack.clear()
                backStack.add(Login)
            }
        }
    }

    LaunchedEffect(pendingSessionExpiry, monitoringState.isMonitoring) {
        if (pendingSessionExpiry && !monitoringState.isMonitoring) {
            pendingSessionExpiry = false
            backStack.clear()
            backStack.add(Login)
        }
    }

    NavDisplay(
        backStack = backStack,
        onBack = { backStack.removeLastOrNull() },
        entryProvider = entryProvider {
            entry<Login> {
                LoginScreen(onLoginSuccess = { driverId ->
                    backStack.clear()
                    backStack.add(Main(driverId))
                })
            }
            entry<Main> { entry ->
                MainScreen(
                    driverId = entry.driverId,
                    onLogout = {
                        FatigueMonitoringService.stop(context)
                        FatigueSyncWorker.cancelAll(context)
                        sessionManager.clearSession()
                        backStack.clear()
                        backStack.add(Login)
                    },
                    modifier = Modifier.safeDrawingPadding()
                )
            }
        }
    )
}

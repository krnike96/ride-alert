package com.example.ridealert

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.example.ridealert.data.local.SessionManager
import com.example.ridealert.service.FatigueMonitoringService
import com.example.ridealert.ui.camera.LoginScreen
import com.example.ridealert.ui.main.MainScreen

@Composable
fun MainNavigation() {
    val context = LocalContext.current
    val sessionManager = remember { SessionManager(context) }
    val startDestination = remember {
        if (sessionManager.hasActiveSession()) {
            Main(sessionManager.getDriverId() ?: "")
        } else {
            Login
        }
    }
    val backStack = rememberNavBackStack(startDestination)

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
                        sessionManager.clearSession()
                        backStack.clear()
                        backStack.add(Login)
                    },
                    modifier = Modifier.safeDrawingPadding().padding(16.dp)
                )
            }
        }
    )
}

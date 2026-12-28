package com.example.ridealert.ui.main

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.DriveEta
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.example.ridealert.theme.GlassSurfaceDark
import com.example.ridealert.ui.camera.CameraPreviewScreen

@Composable
fun MainScreen(
    driverId: String,
    onLogout: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableStateOf(1) }

    Box(modifier = modifier.fillMaxSize()) {
        AnimatedMeshBackground()

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            bottomBar = {
                NavigationBar(containerColor = GlassSurfaceDark, contentColor = Color.White) {
                    val colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = Color.White,
                        unselectedIconColor = Color.LightGray,
                        indicatorColor = Color(0x33FFFFFF)
                    )
                    NavigationBarItem(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        label = { Text("Profile", color = Color.White) },
                        icon = { Icon(Icons.Default.Person, contentDescription = "Profile", tint = Color.White) },
                        colors = colors
                    )
                    NavigationBarItem(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        label = { Text("Drive", color = Color.White) },
                        icon = { Icon(Icons.Default.DriveEta, contentDescription = "Drive", tint = Color.White) },
                        colors = colors
                    )
                    NavigationBarItem(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        label = { Text("Activity", color = Color.White) },
                        icon = { Icon(Icons.Default.Assessment, contentDescription = "Activity", tint = Color.White) },
                        colors = colors
                    )
                }
            }
        ) { paddingValues ->
            Box(modifier = Modifier.padding(paddingValues)) {
                when (selectedTab) {
                    0 -> ProfileScreen(onLogout = onLogout)
                    1 -> CameraPreviewScreen(driverId = driverId)
                    2 -> ActivityScreen()
                }
            }
        }
    }
}

package com.example.ridealert.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ridealert.data.ApiClient
import com.example.ridealert.data.DriverProfile
import com.example.ridealert.data.local.SessionManager
import com.example.ridealert.theme.GlassBorder
import com.example.ridealert.theme.GlassSurfaceDark
import kotlinx.coroutines.launch

@Composable
fun ProfileScreen(onLogout: () -> Unit = {}) {
    val context = LocalContext.current
    val sessionManager = remember { SessionManager(context) }
    val coroutineScope = rememberCoroutineScope()

    var profile by remember { mutableStateOf(sessionManager.getCachedProfile()) }
    var isOffline by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(profile == null) }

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
                // Never expose raw server host/port or exception text to the driver.
                isOffline = true
            } finally {
                isLoading = false
            }
        }
    }

    LaunchedEffect(Unit) {
        refreshProfile()
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text(
            text = "Driver Profile",
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
            modifier = Modifier.padding(bottom = 12.dp, top = 8.dp),
            color = MaterialTheme.colorScheme.onBackground
        )

        if (isOffline && profile != null) {
            Text(
                text = "Offline mode — showing saved profile",
                style = MaterialTheme.typography.labelMedium,
                color = Color(0xFFFFA500),
                modifier = Modifier
                    .padding(bottom = 12.dp)
                    .background(GlassSurfaceDark, RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }

        when {
            isLoading -> Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }

            profile != null -> {
                val p = profile!!
                Card(
                    modifier = Modifier.fillMaxWidth().border(1.dp, GlassBorder, RoundedCornerShape(16.dp)),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = GlassSurfaceDark)
                ) {
                    Column(modifier = Modifier.padding(24.dp)) {
                        ProfileItem("Employee Code", p.employeeCode)
                        ProfileItem("Name", p.name)
                        ProfileItem("Vehicle Type", p.defaultVehicleType)
                        ProfileItem("Personal Contact", p.personalContact ?: "Not set")
                        ProfileItem("Emergency Contact", p.emergencyContact ?: "Not set")
                        ProfileItem("Address", p.address ?: "Not set")
                        ProfileItem("Licence Status", if (p.hasLicence) "Valid" else "Invalid / Missing")
                    }
                }
            }

            else -> {
                Card(
                    modifier = Modifier.fillMaxWidth().border(1.dp, GlassBorder, RoundedCornerShape(16.dp)),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = GlassSurfaceDark)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "You're currently offline. Connect to the internet to load your profile.",
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(onClick = { isLoading = true; refreshProfile() }) {
                            Text("Retry")
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        Button(
            onClick = onLogout,
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(50),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
        ) {
            Text("Logout", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun ProfileItem(label: String, value: String) {
    Column(modifier = Modifier.padding(bottom = 14.dp)) {
        Text(text = label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
        Text(text = value, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Medium)
    }
}

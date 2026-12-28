package com.example.ridealert.ui.camera

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ridealert.data.ApiClient
import com.example.ridealert.data.DriverLoginRequest
import com.example.ridealert.data.local.SessionManager
import com.example.ridealert.theme.GlassBorder
import com.example.ridealert.theme.GlassSurfaceDark
import com.example.ridealert.theme.GlassSurfaceLight
import com.example.ridealert.ui.main.AnimatedMeshBackground
import kotlinx.coroutines.launch
import retrofit2.HttpException
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

@Composable
fun LoginScreen(onLoginSuccess: (String) -> Unit) {
    var employeeCode by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var companyId by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = Color.White,
        unfocusedBorderColor = GlassBorder,
        focusedLabelColor = Color.White,
        unfocusedContainerColor = GlassSurfaceDark,
        focusedContainerColor = GlassSurfaceDark,
        focusedTextColor = Color.White,
        unfocusedTextColor = Color.White
    )

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedMeshBackground()

        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Default.DirectionsCar,
                contentDescription = "RideAlert",
                modifier = Modifier.size(72.dp).padding(bottom = 16.dp),
                tint = Color.White
            )

            Text(
                text = "RideAlert Fleet",
                style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
                modifier = Modifier.padding(bottom = 28.dp)
            )

            OutlinedTextField(
                value = employeeCode,
                onValueChange = { employeeCode = it; errorMessage = null },
                label = { Text("Employee Code", color = Color.LightGray) },
                shape = RoundedCornerShape(16.dp),
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                singleLine = true
            )

            OutlinedTextField(
                value = pin,
                onValueChange = { pin = it; errorMessage = null },
                label = { Text("Driver PIN", color = Color.LightGray) },
                visualTransformation = PasswordVisualTransformation(),
                shape = RoundedCornerShape(16.dp),
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                singleLine = true
            )

            OutlinedTextField(
                value = companyId,
                onValueChange = { companyId = it; errorMessage = null },
                label = { Text("Company ID (optional)", color = Color.LightGray) },
                shape = RoundedCornerShape(16.dp),
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                singleLine = true
            )

            if (errorMessage != null) {
                Text(
                    text = errorMessage!!,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(bottom = 16.dp)
                )
            }

            Button(
                onClick = {
                    isLoading = true
                    errorMessage = null
                    coroutineScope.launch {
                        try {
                            val sessionManager = SessionManager(context)
                            val response = ApiClient.get(context).loginDriver(
                                DriverLoginRequest(
                                    companyId = companyId.trim().ifBlank { null },
                                    employeeCode = employeeCode.trim(),
                                    pin = pin.trim(),
                                    deviceIdentifier = sessionManager.getOrCreateDeviceIdentifier()
                                )
                            )
                            sessionManager.saveAuthToken(response.accessToken)
                            sessionManager.saveRefreshToken(response.refreshToken)
                            sessionManager.saveDriverId(response.driver.id)
                            sessionManager.saveEmployeeCode(response.driver.employeeCode)
                            // Seed encrypted offline profile immediately after login
                            try {
                                val profile = ApiClient.get(context).getDriverProfile("Bearer ${response.accessToken}")
                                sessionManager.saveCachedProfile(profile)
                            } catch (_: Exception) {
                                sessionManager.saveCachedProfile(
                                    com.example.ridealert.data.DriverProfile(
                                        id = response.driver.id,
                                        employeeCode = response.driver.employeeCode,
                                        name = response.driver.name,
                                        address = null,
                                        personalContact = null,
                                        emergencyContact = null,
                                        hasLicence = true,
                                        defaultVehicleType = "TWO_WHEELER"
                                    )
                                )
                            }
                            isLoading = false
                            onLoginSuccess(response.driver.id)
                        } catch (e: Exception) {
                            isLoading = false
                            errorMessage = when (e) {
                                is HttpException -> when (e.code()) {
                                    401 -> "Invalid employee code or PIN."
                                    429 -> "Too many attempts. Please wait a minute."
                                    else -> "Server error (${e.code()}). Please try again."
                                }
                                is SocketTimeoutException -> "Connection timed out. Please try again."
                                is UnknownHostException -> "No internet connection."
                                is IOException -> "Unable to reach server."
                                else -> "Login failed. Please try again."
                            }
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().height(56.dp).border(1.dp, GlassBorder, RoundedCornerShape(50)),
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(containerColor = GlassSurfaceLight, contentColor = Color.Black),
                enabled = !isLoading && employeeCode.isNotBlank() && pin.length >= 4
            ) {
                if (isLoading) {
                    CircularProgressIndicator(color = Color.Black, modifier = Modifier.size(28.dp))
                } else {
                    Text("Login", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold, fontSize = 18.sp))
                }
            }
        }
    }
}

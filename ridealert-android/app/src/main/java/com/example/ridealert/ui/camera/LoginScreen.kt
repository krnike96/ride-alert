package com.example.ridealert.ui.camera

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.ridealert.data.ApiClient
import com.example.ridealert.data.DriverLoginRequest
import com.example.ridealert.data.DriverProfile
import com.example.ridealert.data.local.SessionManager
import com.example.ridealert.theme.DeepSlate
import com.example.ridealert.theme.Mist
import com.example.ridealert.theme.RideAlertSpacing
import com.example.ridealert.theme.SignalAmber
import com.example.ridealert.ui.components.RideAlertPrimaryButton
import com.example.ridealert.ui.components.SectionCard
import com.example.ridealert.ui.components.StatusBanner
import com.example.ridealert.ui.components.StatusTone
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import retrofit2.HttpException
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

@Composable
fun LoginScreen(onLoginSuccess: (String) -> Unit) {
    var employeeCode by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var pinVisible by remember { mutableStateOf(false) }
    var companyId by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = MaterialTheme.colorScheme.primary,
        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
        focusedLabelColor = MaterialTheme.colorScheme.primary,
        unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
        focusedContainerColor = MaterialTheme.colorScheme.surface,
        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
        focusedTextColor = MaterialTheme.colorScheme.onSurface,
        unfocusedTextColor = MaterialTheme.colorScheme.onSurface
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = RideAlertSpacing.xxl, vertical = RideAlertSpacing.xxxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(RideAlertSpacing.md)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .background(DeepSlate, MaterialTheme.shapes.medium),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.DirectionsCar,
                    contentDescription = "RideAlert",
                    tint = SignalAmber,
                    modifier = Modifier.size(26.dp)
                )
            }
            Column {
                Text(
                    text = "RideAlert",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Driver fatigue monitoring",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.height(RideAlertSpacing.xxl))

        SectionCard {
            Text(
                text = "Driver sign in",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(RideAlertSpacing.xs))
            Text(
                text = "Use the employee code and PIN assigned by your fleet administrator.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(RideAlertSpacing.xl))

            if (errorMessage != null) {
                StatusBanner(
                    text = errorMessage!!,
                    tone = StatusTone.CRITICAL,
                    icon = Icons.Outlined.ErrorOutline
                )
                Spacer(modifier = Modifier.height(RideAlertSpacing.md))
            }

            OutlinedTextField(
                value = employeeCode,
                onValueChange = { employeeCode = it; errorMessage = null },
                label = { Text("Employee Code") },
                placeholder = { Text("DRV-001") },
                keyboardOptions = KeyboardOptions(
                    autoCorrectEnabled = false,
                    imeAction = ImeAction.Next
                ),
                shape = MaterialTheme.shapes.small,
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            Spacer(modifier = Modifier.height(RideAlertSpacing.md))

            OutlinedTextField(
                value = pin,
                onValueChange = { pin = it; errorMessage = null },
                label = { Text("Driver PIN") },
                visualTransformation = if (pinVisible) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.NumberPassword,
                    autoCorrectEnabled = false,
                    imeAction = ImeAction.Next
                ),
                trailingIcon = {
                    IconButton(onClick = { pinVisible = !pinVisible }) {
                        Icon(
                            imageVector = if (pinVisible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                            contentDescription = if (pinVisible) "Hide PIN" else "Show PIN",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                shape = MaterialTheme.shapes.small,
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            Spacer(modifier = Modifier.height(RideAlertSpacing.md))

            OutlinedTextField(
                value = companyId,
                onValueChange = { companyId = it; errorMessage = null },
                label = { Text("Company ID (optional)") },
                supportingText = { Text("Only needed if your fleet admin gave you a company code.") },
                keyboardOptions = KeyboardOptions(
                    autoCorrectEnabled = false,
                    imeAction = ImeAction.Done
                ),
                shape = MaterialTheme.shapes.small,
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            Spacer(modifier = Modifier.height(RideAlertSpacing.xl))

            RideAlertPrimaryButton(
                text = if (isLoading) "Signing in..." else "Sign In",
                loading = isLoading,
                enabled = employeeCode.isNotBlank() && pin.length >= 4,
                minHeight = 52.dp,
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
                            try {
                                val profile = ApiClient.get(context).getDriverProfile("Bearer ${response.accessToken}")
                                sessionManager.saveCachedProfile(profile)
                            } catch (_: Exception) {
                                sessionManager.saveCachedProfile(
                                    DriverProfile(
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
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            isLoading = false
                            errorMessage = when (e) {
                                is HttpException -> when (e.code()) {
                                    401 -> "Invalid employee code or PIN."
                                    409 -> parseConflictDetail(e)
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
                }
            )
        }

        Spacer(modifier = Modifier.height(RideAlertSpacing.lg))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(DeepSlate, MaterialTheme.shapes.small)
                .padding(RideAlertSpacing.md)
        ) {
            Text(
                text = "Camera frames are processed on-device only. No video is uploaded. Safety events queue locally when you are offline.",
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Normal),
                color = Mist
            )
        }
    }
}

private fun parseConflictDetail(error: HttpException): String {
    return try {
        val body = error.response()?.errorBody()?.string()
        val detail = body?.let {
            Regex("\"detail\"\\s*:\\s*\"([^\"]+)\"").find(it)?.groupValues?.get(1)
        }
        detail?.takeIf { it.isNotBlank() }
            ?: "This driver is already signed in on another device. Sign out there or ask your fleet admin to release the session."
    } catch (_: Exception) {
        "This driver is already signed in on another device. Sign out there or ask your fleet admin to release the session."
    }
}

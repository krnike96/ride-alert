package com.example.ridealert.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf

val LocalRideAlertIsDark = staticCompositionLocalOf { false }

private val LightColorScheme = lightColorScheme(
    primary = DeepSlate,
    onPrimary = Mist,
    primaryContainer = LightSurfaceSubtle,
    onPrimaryContainer = DeepSlate,
    secondary = SignalAmber,
    onSecondary = DeepSlate,
    secondaryContainer = AmberBgLight,
    onSecondaryContainer = AmberTextLight,
    tertiary = AlertRed,
    onTertiary = PureWhite,
    background = LightBackground,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceSubtle,
    onSurfaceVariant = LightTextSecondary,
    outline = LightBorderStrong,
    outlineVariant = LightBorder,
    error = AlertRed,
    onError = PureWhite,
    errorContainer = CriticalBgLight,
    onErrorContainer = CriticalTextLight
)

private val DarkColorScheme = darkColorScheme(
    primary = SignalAmber,
    onPrimary = DeepSlate,
    primaryContainer = DarkSurfaceSubtle,
    onPrimaryContainer = DarkTextPrimary,
    secondary = Mist,
    onSecondary = DeepSlate,
    secondaryContainer = AmberBgDark,
    onSecondaryContainer = AmberTextDark,
    tertiary = AlertRed,
    onTertiary = PureWhite,
    background = DarkBackground,
    onBackground = DarkTextPrimary,
    surface = DarkSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkSurfaceSubtle,
    onSurfaceVariant = DarkTextSecondary,
    outline = DarkBorderStrong,
    outlineVariant = DarkBorder,
    error = AlertRed,
    onError = PureWhite,
    errorContainer = CriticalBgDark,
    onErrorContainer = CriticalTextDark
)

@Composable
fun RideAlertTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    CompositionLocalProvider(LocalRideAlertIsDark provides darkTheme) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = RideAlertShapes,
            content = content
        )
    }
}

@Composable
fun RideAlertDrivingTheme(content: @Composable () -> Unit) {
    RideAlertTheme(darkTheme = true, content = content)
}

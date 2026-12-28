package com.example.ridealert.theme

import androidx.compose.ui.graphics.Color

// Core RideAlert Brand Palette (4-color identity)
val DeepSlate = Color(0xFF17252D)
val Mist = Color(0xFFF3F5F2)
val SignalAmber = Color(0xFFF2A900)
val AlertRed = Color(0xFFD94841)

// Neutral Ramp
val PureWhite = Color(0xFFFFFFFF)
val Neutral100 = Color(0xFFF3F5F2)
val Neutral200 = Color(0xFFE5EAE6)
val Neutral300 = Color(0xFFD1D9D4)
val Neutral400 = Color(0xFFA6B0AC)
val Neutral500 = Color(0xFF808D88)
val Neutral600 = Color(0xFF65716D)
val Slate700 = Color(0xFF3D4D53)
val Slate800 = Color(0xFF26343A)
val Slate900 = Color(0xFF17252D)
val Slate950 = Color(0xFF101A20)

// Light Theme Surfaces & Borders
val LightBackground = Mist
val LightSurface = PureWhite
val LightSurfaceSubtle = Color(0xFFEAEEEA)
val LightBorder = Color(0xFFDFE5E0)
val LightBorderStrong = Color(0xFFC2CBC5)
val LightTextPrimary = DeepSlate
val LightTextSecondary = Color(0xFF52605C)
val LightTextMuted = Neutral600

// Dark Theme Surfaces & Borders (Active Driving / Low Light)
val DarkBackground = Slate950
val DarkSurface = DeepSlate
val DarkSurfaceSubtle = Color(0xFF1D2E38)
val DarkBorder = Color(0xFF263842)
val DarkBorderStrong = Color(0xFF374E5A)
val DarkTextPrimary = Mist
val DarkTextSecondary = Color(0xFFBCC6C2)
val DarkTextMuted = Color(0xFF98A6A2)

// Semantic Status Tokens (always paired with text + icon)
val AmberBgLight = Color(0xFFFFF6DB)
val AmberBorderLight = Color(0xFFF0CF70)
val AmberTextLight = Color(0xFF7A5200)
val AmberBgDark = Color(0xFF3A2F12)
val AmberBorderDark = Color(0xFF8A6712)
val AmberTextDark = Color(0xFFFFCF5C)

val CriticalBgLight = Color(0xFFFDECEC)
val CriticalBorderLight = Color(0xFFF0B5B2)
val CriticalTextLight = Color(0xFF9F2923)
val CriticalBgDark = Color(0xFF3E1C1B)
val CriticalBorderDark = Color(0xFF8E3631)
val CriticalTextDark = Color(0xFFFF9C97)

val HealthySolid = Color(0xFF2F7A4F)
val HealthyBgLight = Color(0xFFEBF4EE)
val HealthyBorderLight = Color(0xFFBDD6C5)
val HealthyTextLight = Color(0xFF225438)
val HealthyBgDark = Color(0xFF163223)
val HealthyBorderDark = Color(0xFF367A53)
val HealthyTextDark = Color(0xFF94DCB1)

val NeutralBgLight = Color(0xFFECEFED)
val NeutralBorderLight = Neutral300
val NeutralTextLight = Color(0xFF45534F)
val NeutralBgDark = Color(0xFF22313A)
val NeutralBorderDark = Color(0xFF3A4D57)
val NeutralTextDark = Color(0xFFC7D1CD)

// Temporary compatibility aliases mapped to new tokens (removed in Stage A2)
@Deprecated("Use SignalAmber or DeepSlate tokens instead.")
val BrandCyan = Slate700
@Deprecated("Use AlertRed instead.")
val BrandMagenta = AlertRed
@Deprecated("Use SignalAmber instead.")
val BrandGold = SignalAmber
@Deprecated("Use LightSurface or DarkSurface instead.")
val GlassSurfaceLight = PureWhite
@Deprecated("Use DarkSurface instead.")
val GlassSurfaceDark = DeepSlate
@Deprecated("Use LightBorder or DarkBorder instead.")
val GlassBorder = DarkBorder

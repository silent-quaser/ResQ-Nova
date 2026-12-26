package com.novaminds.resqnova.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Exact design tokens from UI reference screenshots
val NavyPrimary = Color(0xFF081B3D)
val NavyDark = Color(0xFF06152F)
val NavyContainer = Color(0xFFE7ECF4)

val EmergencyOrange = Color(0xFFFF7300)
val OrangeSoftBg = Color(0xFFFFF0E5)
val OrangeTrack = Color(0xFFFDE5D2)

val EmergencyRed = Color(0xFFDC1019)
val EmergencyRedDark = Color(0xFFB50B13)
val EmergencyRedBg = Color(0xFFFEEBEC)

val SuccessTeal = Color(0xFF009D83)
val TealSoftBg = Color(0xFFEAF7F5)

val BgWhite = Color(0xFFFFFFFF)
val BgSecondary = Color(0xFFF5F7FA)
val BorderLight = Color(0xFFE2E8F0)
val DividerGray = Color(0xFFE5EAF0)

val TextPrimary = Color(0xFF0B1835)
val TextSecondary = Color(0xFF475569)
val TextMuted = Color(0xFF64748B)
val DisabledGray = Color(0xFFCBD5E1)

// Backward-compatible aliases for existing references
val OrangeHighlight = EmergencyOrange
val OrangeBg = OrangeSoftBg
val SafeGreen = SuccessTeal
val SafeGreenBg = TealSoftBg
val NeutralBg = BgSecondary
val SurfaceWhite = BgWhite
val BorderGray = BorderLight

private val LightColors = lightColorScheme(
    primary = NavyPrimary,
    onPrimary = Color.White,
    primaryContainer = NavyContainer,
    onPrimaryContainer = NavyPrimary,
    secondary = EmergencyOrange,
    onSecondary = Color.White,
    secondaryContainer = OrangeSoftBg,
    onSecondaryContainer = EmergencyOrange,
    tertiary = SuccessTeal,
    onTertiary = Color.White,
    error = EmergencyRed,
    onError = Color.White,
    background = BgWhite,
    onBackground = TextPrimary,
    surface = BgWhite,
    onSurface = TextPrimary,
    surfaceVariant = BgSecondary,
    onSurfaceVariant = TextSecondary,
    outline = BorderLight
)

private val ResQTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.5).sp,
        color = TextPrimary
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.4).sp,
        color = TextPrimary
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        color = TextPrimary
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        color = TextPrimary
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 21.sp,
        color = TextPrimary
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        color = TextSecondary
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        color = TextPrimary
    )
)

@Composable
fun ResQNovaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightColors,
        typography = ResQTypography,
        content = content
    )
}

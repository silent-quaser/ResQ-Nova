package com.novaminds.resqnova.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val NavyPrimary = Color(0xFF0F1F3D)
val NavyDark = Color(0xFF0A162B)
val NavyContainer = Color(0xFFE6ECF5)
val OrangeHighlight = Color(0xFFEA580C)
val OrangeBg = Color(0xFFFFF1E6)
val EmergencyRed = Color(0xFFDC2626)
val EmergencyRedBg = Color(0xFFFEE2E2)
val SafeGreen = Color(0xFF16A34A)
val SafeGreenBg = Color(0xFFDCFCE7)
val NeutralBg = Color(0xFFF4F6F9)
val SurfaceWhite = Color(0xFFFFFFFF)
val BorderGray = Color(0xFFD5DCE6)
val TextPrimary = Color(0xFF0F172A)
val TextSecondary = Color(0xFF475569)
val TextMuted = Color(0xFF64748B)

private val LightColors = lightColorScheme(
    primary = NavyPrimary,
    onPrimary = Color.White,
    primaryContainer = NavyContainer,
    onPrimaryContainer = NavyPrimary,
    secondary = OrangeHighlight,
    onSecondary = Color.White,
    secondaryContainer = OrangeBg,
    onSecondaryContainer = OrangeHighlight,
    error = EmergencyRed,
    onError = Color.White,
    background = NeutralBg,
    onBackground = TextPrimary,
    surface = SurfaceWhite,
    onSurface = TextPrimary,
    surfaceVariant = Color(0xFFE9EEF5),
    onSurfaceVariant = TextSecondary,
    outline = BorderGray
)

@Composable
fun ResQNovaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightColors,
        content = content
    )
}

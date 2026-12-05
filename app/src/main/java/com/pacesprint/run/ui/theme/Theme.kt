package com.pacesprint.run.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val BgDark = Color(0xFF0E141B)
val SurfaceDark = Color(0xFF17202A)
val SurfaceCard = Color(0xFF1E2A37)
val AccentGreen = Color(0xFF22C55E)
val AccentAmber = Color(0xFFF59E0B)
val AccentOrange = Color(0xFFFB923C)
val AccentBlue = Color(0xFF38BDF8)
val AccentRed = Color(0xFFEF4444)
val TextPrimary = Color(0xFFF1F5F9)
val TextSecondary = Color(0xFF94A3B8)

private val PaceDarkScheme = darkColorScheme(
    primary = AccentGreen,
    onPrimary = Color(0xFF052E16),
    secondary = AccentBlue,
    onSecondary = Color(0xFF082F49),
    tertiary = AccentAmber,
    background = BgDark,
    onBackground = TextPrimary,
    surface = SurfaceDark,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceCard,
    onSurfaceVariant = TextSecondary,
    error = AccentRed
)

@Composable
fun PaceSprintTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = PaceDarkScheme,
        content = content
    )
}

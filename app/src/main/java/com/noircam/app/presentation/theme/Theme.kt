package com.noircam.app.presentation.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object NoirPalette {
    val Background = Color(0xFF08080A)
    val Surface = Color(0xFF111115)
    val SurfaceElevated = Color(0xFF1A1A20)
    val SurfacePill = Color(0xCC141419)
    val BorderHairline = Color(0xFF282830)
    val BorderSubtle = Color(0xFF1F1F26)

    val TextPrimary = Color(0xFFF5F5F7)
    val TextSecondary = Color(0xFF8E8E98)
    val TextMuted = Color(0xFF565660)

    val LockedSurface = Color(0xFF131317)
    val LockedText = Color(0xFF52525C)
    val LockedBorder = Color(0xFF222229)

    val UnlockedDot = Color(0xFF34D399)
    val LockedDot = Color(0xFF71717A)
    val RecordRed = Color(0xFFE53935)
    val LevelAligned = Color(0xFFF5F5F7)
}

private val NoirColorScheme = darkColorScheme(
    primary = NoirPalette.TextPrimary,
    onPrimary = NoirPalette.Background,
    secondary = NoirPalette.TextSecondary,
    onSecondary = NoirPalette.Background,
    background = NoirPalette.Background,
    onBackground = NoirPalette.TextPrimary,
    surface = NoirPalette.Surface,
    onSurface = NoirPalette.TextPrimary,
    surfaceVariant = NoirPalette.SurfaceElevated,
    onSurfaceVariant = NoirPalette.TextSecondary,
    outline = NoirPalette.BorderHairline,
    error = NoirPalette.RecordRed
)

val MonoTechnicalStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontWeight = FontWeight.Medium,
    fontSize = 11.sp,
    letterSpacing = 0.6.sp
)

private val NoirTypography = Typography(
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        letterSpacing = 0.2.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        letterSpacing = 0.8.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        letterSpacing = 0.6.sp
    )
)

@Composable
fun NoirCamTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = NoirColorScheme,
        typography = NoirTypography,
        content = content
    )
}

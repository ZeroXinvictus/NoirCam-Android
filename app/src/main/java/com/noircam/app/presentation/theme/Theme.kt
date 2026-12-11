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
    val Background = Color(0xFF000000)
    val DeckBackground = Color(0xEB0A0A0C)
    val TopBarBackground = Color(0x99000000)
    val Surface = Color(0xFF141417)
    val SurfaceCard = Color(0xFF1E1E23)
    val SurfacePill = Color(0xB316161B)
    val BorderHairline = Color(0xFF2B2B33)

    val TextPrimary = Color(0xFFFFFFFF)
    val TextSecondary = Color(0xFF9D9DA8)
    val TextMuted = Color(0xFF6B6B75)

    val CameraAccent = Color(0xFFFFD60A)
    val CameraAccentSoft = Color(0x29FFD60A)

    val LockedSurface = Color(0xFF17171B)
    val LockedText = Color(0xFF5A5A64)

    val UnlockedGreen = Color(0xFF34D399)
    val RecordRed = Color(0xFFFF3B30)
}

private val NoirColorScheme = darkColorScheme(
    primary = NoirPalette.CameraAccent,
    onPrimary = NoirPalette.Background,
    secondary = NoirPalette.TextSecondary,
    onSecondary = NoirPalette.Background,
    background = NoirPalette.Background,
    onBackground = NoirPalette.TextPrimary,
    surface = NoirPalette.Surface,
    onSurface = NoirPalette.TextPrimary,
    surfaceVariant = NoirPalette.SurfaceCard,
    onSurfaceVariant = NoirPalette.TextSecondary,
    outline = NoirPalette.BorderHairline,
    error = NoirPalette.RecordRed
)

private val NoirTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Light,
        fontSize = 72.sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        letterSpacing = 0.1.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        letterSpacing = 0.15.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        letterSpacing = 0.1.sp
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

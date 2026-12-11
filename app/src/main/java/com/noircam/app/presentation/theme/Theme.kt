package com.noircam.app.presentation.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object NoirPalette {
    val Background = Color(0xFF050507)
    val DeckBackground = Color(0xE60B0B0E)
    val TopBarBackground = Color(0x66000000)
    val Surface = Color(0xFF111114)
    val SurfaceCard = Color(0xFF1A1A1F)
    val SurfaceRaised = Color(0xFF232329)
    val SurfacePill = Color(0xB3141418)
    val BorderHairline = Color(0xFF2A2A31)

    val GlassFill = Color(0x8C101014)
    val GlassStroke = Color(0x1FFFFFFF)

    val LiquidFill = Brush.linearGradient(
        colors = listOf(Color(0x40FFFFFF), Color(0x14FFFFFF), Color(0x26FFFFFF)),
        start = androidx.compose.ui.geometry.Offset(0f, 0f),
        end = androidx.compose.ui.geometry.Offset(260f, 260f)
    )
    val LiquidTint = Color(0x66121216)
    val LiquidEdge = Brush.linearGradient(
        colors = listOf(Color(0xB3FFFFFF), Color(0x1AFFFFFF), Color(0x00FFFFFF), Color(0x66FFFFFF)),
        start = androidx.compose.ui.geometry.Offset(0f, 0f),
        end = androidx.compose.ui.geometry.Offset(220f, 220f)
    )

    val TextPrimary = Color(0xFFFFFFFF)
    val TextSecondary = Color(0xFFA2A2AE)
    val TextMuted = Color(0xFF6B6B76)

    val CameraAccent = Color(0xFFFFC83D)
    val CameraAccentSoft = Color(0x2EFFC83D)
    val CameraAccentGlow = Color(0x66FFC83D)

    val LockedSurface = Color(0xFF151518)
    val LockedText = Color(0xFF5A5A64)

    val UnlockedGreen = Color(0xFF3DDC97)
    val RecordRed = Color(0xFFFF453A)

    val ScrimTop = Brush.verticalGradient(
        colors = listOf(Color(0xB3000000), Color(0x66000000), Color(0x00000000))
    )
    val ScrimBottom = Brush.verticalGradient(
        colors = listOf(Color(0x00000000), Color(0x99000000), Color(0xF2050507))
    )
}

object NoirType {
    val MonoLabel = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        letterSpacing = 0.4.sp
    )
    val MonoSmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        letterSpacing = 0.6.sp
    )
    val MonoLarge = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        letterSpacing = 0.3.sp
    )
}

object NoirMotion {
    const val Quick = 140
    const val Standard = 240
    const val Emphasized = 420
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

private val NoirShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

private val NoirTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.ExtraLight,
        fontSize = 96.sp,
        letterSpacing = (-2).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.6).sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        letterSpacing = (-0.3).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        letterSpacing = (-0.1).sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 21.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        letterSpacing = 0.2.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        letterSpacing = 0.2.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        letterSpacing = 0.3.sp
    )
)

@Composable
fun NoirCamTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = NoirColorScheme,
        typography = NoirTypography,
        shapes = NoirShapes,
        content = content
    )
}

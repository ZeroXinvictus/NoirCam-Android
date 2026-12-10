package com.noircam.app.presentation.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.noircam.app.domain.model.FocusPointUi
import com.noircam.app.presentation.theme.MonoTechnicalStyle
import com.noircam.app.presentation.theme.NoirPalette
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun RuleOfThirdsGridOverlay(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val stroke = 0.8.dp.toPx()
        val lineColor = Color.White.copy(alpha = 0.16f)

        val thirdW = size.width / 3f
        val thirdH = size.height / 3f

        drawLine(lineColor, Offset(thirdW, 0f), Offset(thirdW, size.height), stroke)
        drawLine(lineColor, Offset(thirdW * 2f, 0f), Offset(thirdW * 2f, size.height), stroke)
        drawLine(lineColor, Offset(0f, thirdH), Offset(size.width, thirdH), stroke)
        drawLine(lineColor, Offset(0f, thirdH * 2f), Offset(size.width, thirdH * 2f), stroke)
    }
}

@Composable
fun HorizonStabilizerOverlay(
    rollDegrees: Float,
    isAligned: Boolean,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val centerX = size.width / 2f
        val centerY = size.height / 2f
        val guideColor = if (isAligned) {
            NoirPalette.LevelAligned.copy(alpha = 0.9f)
        } else {
            NoirPalette.TextSecondary.copy(alpha = 0.45f)
        }

        // Fixed outer reference ticks
        val tickStart = 58.dp.toPx()
        val tickEnd = 74.dp.toPx()
        val stroke = if (isAligned) 1.6.dp.toPx() else 1.1.dp.toPx()

        drawLine(guideColor, Offset(centerX - tickEnd, centerY), Offset(centerX - tickStart, centerY), stroke)
        drawLine(guideColor, Offset(centerX + tickStart, centerY), Offset(centerX + tickEnd, centerY), stroke)

        // Rotating inner horizon bar
        rotate(degrees = -rollDegrees, pivot = Offset(centerX, centerY)) {
            val halfSpan = 42.dp.toPx()
            drawLine(guideColor, Offset(centerX - halfSpan, centerY), Offset(centerX + halfSpan, centerY), stroke)
            drawCircle(guideColor, radius = 2.dp.toPx(), center = Offset(centerX, centerY))
        }
    }
}

@Composable
fun FocusReticleOverlay(focusPoint: FocusPointUi?) {
    if (focusPoint == null) return
    val sizePx = 64
    Box(
        modifier = Modifier
            .offset {
                IntOffset(
                    x = (focusPoint.x - sizePx * 1.5f).roundToInt(),
                    y = (focusPoint.y - sizePx * 1.5f).roundToInt()
                )
            }
            .size(64.dp)
            .border(1.2.dp, NoirPalette.TextPrimary.copy(alpha = 0.85f), RoundedCornerShape(4.dp))
    )
}

@Composable
fun RecordingTimerBadge(
    durationSec: Long,
    modifier: Modifier = Modifier
) {
    val mins = durationSec / 60
    val secs = durationSec % 60
    val formatted = String.format(Locale.US, "%02d:%02d", mins, secs)

    Row(
        modifier = modifier
            .background(NoirPalette.SurfacePill, RoundedCornerShape(999.dp))
            .border(1.dp, NoirPalette.BorderHairline, RoundedCornerShape(999.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .background(NoirPalette.RecordRed, CircleShape)
        )
        Text(
            text = "REC $formatted",
            style = MonoTechnicalStyle,
            color = NoirPalette.TextPrimary
        )
    }
}

@Composable
fun StatusBannerOverlay(
    message: String?,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = message != null,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .background(NoirPalette.Surface.copy(alpha = 0.94f), RoundedCornerShape(8.dp))
                .border(1.dp, NoirPalette.BorderHairline, RoundedCornerShape(8.dp))
                .padding(horizontal = 14.dp, vertical = 9.dp)
        ) {
            Text(
                text = message.orEmpty(),
                style = MonoTechnicalStyle,
                color = NoirPalette.TextPrimary
            )
        }
    }
}

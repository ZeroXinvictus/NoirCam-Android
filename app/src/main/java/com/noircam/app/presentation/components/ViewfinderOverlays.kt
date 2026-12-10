package com.noircam.app.presentation.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.noircam.app.domain.model.FocusPointUi
import com.noircam.app.presentation.theme.NoirPalette
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun ShutterFlashOverlay(flashTick: Long) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(flashTick) {
        if (flashTick > 0L) {
            visible = true
            delay(90)
            visible = false
        }
    }
    val alpha by animateFloatAsState(
        targetValue = if (visible) 0.45f else 0f,
        animationSpec = tween(durationMillis = 120),
        label = "shutterFlashAlpha"
    )
    if (alpha > 0.01f) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = alpha))
        )
    }
}

@Composable
fun RuleOfThirdsGridOverlay(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val stroke = 0.75.dp.toPx()
        val lineColor = Color.White.copy(alpha = 0.22f)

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
            NoirPalette.CameraAccent.copy(alpha = 0.92f)
        } else {
            Color.White.copy(alpha = 0.42f)
        }

        val tickStart = 52.dp.toPx()
        val tickEnd = 68.dp.toPx()
        val stroke = if (isAligned) 1.8.dp.toPx() else 1.2.dp.toPx()

        drawLine(guideColor, Offset(centerX - tickEnd, centerY), Offset(centerX - tickStart, centerY), stroke)
        drawLine(guideColor, Offset(centerX + tickStart, centerY), Offset(centerX + tickEnd, centerY), stroke)

        rotate(degrees = -rollDegrees, pivot = Offset(centerX, centerY)) {
            val halfSpan = 36.dp.toPx()
            drawLine(guideColor, Offset(centerX - halfSpan, centerY), Offset(centerX + halfSpan, centerY), stroke)
        }
    }
}

@Composable
fun FocusReticleOverlay(focusPoint: FocusPointUi?) {
    if (focusPoint == null) return
    Box(
        modifier = Modifier
            .offset {
                IntOffset(
                    x = (focusPoint.x - 95f).roundToInt(),
                    y = (focusPoint.y - 95f).roundToInt()
                )
            }
            .size(68.dp)
            .border(1.5.dp, NoirPalette.CameraAccent, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .background(NoirPalette.CameraAccent, CircleShape)
        )
    }
}

@Composable
fun LiveCaptureIndicatorBadge(
    visible: Boolean,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .background(NoirPalette.CameraAccent, RoundedCornerShape(999.dp))
                .padding(horizontal = 14.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .background(NoirPalette.Background, CircleShape)
            )
            Text(
                text = "LIVE",
                style = MaterialTheme.typography.labelMedium,
                color = NoirPalette.Background
            )
        }
    }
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
            .background(NoirPalette.RecordRed, RoundedCornerShape(999.dp))
            .padding(horizontal = 14.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .background(Color.White, CircleShape)
        )
        Text(
            text = formatted,
            style = MaterialTheme.typography.labelLarge,
            color = Color.White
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
                .background(NoirPalette.DeckBackground, RoundedCornerShape(999.dp))
                .border(0.8.dp, NoirPalette.BorderHairline, RoundedCornerShape(999.dp))
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Text(
                text = message.orEmpty(),
                style = MaterialTheme.typography.labelMedium,
                color = NoirPalette.TextPrimary
            )
        }
    }
}

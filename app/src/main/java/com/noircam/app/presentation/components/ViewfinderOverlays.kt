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
import com.noircam.app.domain.model.CameraFilter
import com.noircam.app.domain.model.FocusPointUi
import com.noircam.app.presentation.theme.NoirPalette
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun LiveFilterPreviewWash(filter: CameraFilter) {
    if (filter.previewTint != Color.Transparent) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(filter.previewTint)
        )
    }
}

@Composable
fun ShutterFlashOverlay(flashTick: Long) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(flashTick) {
        if (flashTick > 0L) {
            visible = true
            delay(85)
            visible = false
        }
    }
    val alpha by animateFloatAsState(
        targetValue = if (visible) 0.48f else 0f,
        animationSpec = tween(durationMillis = 110),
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
            Color.White.copy(alpha = 0.40f)
        }

        val tickStart = 50.dp.toPx()
        val tickEnd = 66.dp.toPx()
        val stroke = if (isAligned) 1.8.dp.toPx() else 1.2.dp.toPx()

        drawLine(guideColor, Offset(centerX - tickEnd, centerY), Offset(centerX - tickStart, centerY), stroke)
        drawLine(guideColor, Offset(centerX + tickStart, centerY), Offset(centerX + tickEnd, centerY), stroke)

        rotate(degrees = -rollDegrees, pivot = Offset(centerX, centerY)) {
            val halfSpan = 34.dp.toPx()
            drawLine(guideColor, Offset(centerX - halfSpan, centerY), Offset(centerX + halfSpan, centerY), stroke)
        }
    }
}

@Composable
fun FocusReticleOverlay(focusPoint: FocusPointUi?) {
    if (focusPoint == null) return
    val ringSize = if (focusPoint.isLocked) 74.dp else 66.dp
    Box(
        modifier = Modifier
            .offset {
                IntOffset(
                    x = (focusPoint.x - 95f).roundToInt(),
                    y = (focusPoint.y - 95f).roundToInt()
                )
            }
            .size(ringSize)
            .border(
                width = if (focusPoint.isLocked) 2.dp else 1.5.dp,
                color = NoirPalette.CameraAccent,
                shape = CircleShape
            ),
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
fun TimerCountdownOverlay(seconds: Int) {
    if (seconds <= 0) return
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = seconds.toString(),
            style = MaterialTheme.typography.displayLarge,
            color = NoirPalette.TextPrimary
        )
    }
}

@Composable
fun AeAfLockBadge(
    visible: Boolean,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .background(NoirPalette.CameraAccent, RoundedCornerShape(999.dp))
                .padding(horizontal = 12.dp, vertical = 4.dp)
        ) {
            Text(
                text = "AE/AF LOCK",
                style = MaterialTheme.typography.labelSmall,
                color = NoirPalette.Background
            )
        }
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
    isPaused: Boolean,
    modifier: Modifier = Modifier
) {
    val mins = durationSec / 60
    val secs = durationSec % 60
    val formatted = String.format(Locale.US, "%02d:%02d", mins, secs)

    Row(
        modifier = modifier
            .background(
                if (isPaused) NoirPalette.SurfacePill else NoirPalette.RecordRed,
                RoundedCornerShape(999.dp)
            )
            .padding(horizontal = 14.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .background(if (isPaused) NoirPalette.CameraAccent else Color.White, CircleShape)
        )
        Text(
            text = if (isPaused) "JEDA $formatted" else formatted,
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

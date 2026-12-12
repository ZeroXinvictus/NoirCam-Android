package com.noircam.app.presentation.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.noircam.app.domain.model.CameraFilter
import com.noircam.app.domain.model.FocusPointUi
import com.noircam.app.presentation.theme.NoirPalette
import com.noircam.app.presentation.theme.NoirType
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
            delay(55)
            visible = false
        }
    }
    val alpha by animateFloatAsState(
        targetValue = if (visible) 0.28f else 0f,
        animationSpec = tween(durationMillis = if (visible) 40 else 160),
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
        val stroke = 0.7.dp.toPx()
        val lineColor = Color.White.copy(alpha = 0.26f)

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
    Box(modifier = modifier.fillMaxSize()) {
        HorizonGuides(rollDegrees = rollDegrees, isAligned = isAligned)
        if (!isAligned) {
            Text(
                text = String.format(Locale.US, "%+.1f°", -rollDegrees),
                style = NoirType.MonoSmall,
                color = Color.White.copy(alpha = 0.7f),
                modifier = Modifier
                    .align(Alignment.Center)
                    .offset(y = 22.dp)
            )
        }
    }
}

@Composable
private fun HorizonGuides(
    rollDegrees: Float,
    isAligned: Boolean
) {
    val animatedRoll by animateFloatAsState(
        targetValue = rollDegrees,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "horizonRoll"
    )
    Canvas(modifier = Modifier.fillMaxSize()) {
        val centerX = size.width / 2f
        val centerY = size.height / 2f
        val guideColor = if (isAligned) {
            NoirPalette.CameraAccent.copy(alpha = 0.95f)
        } else {
            Color.White.copy(alpha = 0.45f)
        }

        val tickStart = 54.dp.toPx()
        val tickEnd = 72.dp.toPx()
        val stroke = if (isAligned) 2.dp.toPx() else 1.3.dp.toPx()

        drawLine(guideColor, Offset(centerX - tickEnd, centerY), Offset(centerX - tickStart, centerY), stroke)
        drawLine(guideColor, Offset(centerX + tickStart, centerY), Offset(centerX + tickEnd, centerY), stroke)

        rotate(degrees = -animatedRoll, pivot = Offset(centerX, centerY)) {
            val halfSpan = 36.dp.toPx()
            drawLine(guideColor, Offset(centerX - halfSpan, centerY), Offset(centerX + halfSpan, centerY), stroke)
        }
    }
}

@Composable
fun FocusReticleOverlay(focusPoint: FocusPointUi?) {
    if (focusPoint == null) return
    val ringSize = if (focusPoint.isLocked) 78.dp else 68.dp
    val halfPx = with(LocalDensity.current) { (ringSize / 2).toPx() }
    var appeared by remember(focusPoint.timestamp) { mutableStateOf(false) }
    LaunchedEffect(focusPoint.timestamp) { appeared = true }
    val scale by animateFloatAsState(
        targetValue = if (appeared) 1f else 1.45f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "reticleScale"
    )

    Box(
        modifier = Modifier
            .offset {
                IntOffset(
                    x = (focusPoint.x - halfPx).roundToInt(),
                    y = (focusPoint.y - halfPx).roundToInt()
                )
            }
            .size(ringSize)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .border(
                width = if (focusPoint.isLocked) 2.2.dp else 1.6.dp,
                color = NoirPalette.CameraAccent,
                shape = CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(5.dp)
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
        AnimatedContent(
            targetState = seconds,
            transitionSpec = {
                (fadeIn(tween(220)) + scaleIn(initialScale = 1.5f, animationSpec = tween(260)))
                    .togetherWith(fadeOut(tween(160)) + scaleOut(targetScale = 0.7f, animationSpec = tween(200)))
            },
            label = "timerCountdown"
        ) { value ->
            Text(
                text = value.toString(),
                style = MaterialTheme.typography.displayLarge,
                color = NoirPalette.TextPrimary
            )
        }
    }
}

@Composable
fun AeAfLockBadge(
    visible: Boolean,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + scaleIn(initialScale = 0.85f),
        exit = fadeOut() + scaleOut(targetScale = 0.85f),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .background(NoirPalette.CameraAccent, PillShape)
                .padding(horizontal = 14.dp, vertical = 6.dp)
        ) {
            Text(
                text = "AE/AF LOCK",
                style = NoirType.MonoSmall,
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
        enter = fadeIn() + scaleIn(initialScale = 0.85f),
        exit = fadeOut() + scaleOut(targetScale = 0.85f),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .background(NoirPalette.CameraAccent, PillShape)
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .background(NoirPalette.Background, CircleShape)
            )
            Text(
                text = "LIVE",
                style = NoirType.MonoLabel,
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
                if (isPaused) NoirPalette.SurfaceRaised else NoirPalette.RecordRed,
                PillShape
            )
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .background(if (isPaused) NoirPalette.CameraAccent else Color.White, CircleShape)
        )
        Text(
            text = if (isPaused) "JEDA $formatted" else formatted,
            style = NoirType.MonoLarge,
            color = Color.White
        )
    }
}

@Composable
fun StatusBannerOverlay(
    message: String?,
    modifier: Modifier = Modifier
) {
    var lastMessage by remember { mutableStateOf("") }
    if (message != null) lastMessage = message

    AnimatedVisibility(
        visible = message != null,
        enter = fadeIn(tween(180)) + slideInVertically(tween(260)) { -it / 2 },
        exit = fadeOut(tween(160)) + slideOutVertically(tween(200)) { -it / 2 },
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .glass(PillShape)
                .padding(horizontal = 18.dp, vertical = 10.dp)
        ) {
            Text(
                text = lastMessage,
                style = MaterialTheme.typography.labelMedium,
                color = NoirPalette.TextPrimary
            )
        }
    }
}

@Composable
fun ProHudStrip(
    items: List<String>,
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) return
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEach { label ->
            Box(
                modifier = Modifier
                    .background(Color(0x66000000), PillShape)
                    .padding(horizontal = 9.dp, vertical = 4.dp)
            ) {
                Text(
                    text = label,
                    style = NoirType.MonoSmall,
                    color = Color.White.copy(alpha = 0.82f)
                )
            }
        }
    }
}

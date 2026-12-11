package com.noircam.app.presentation.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.noircam.app.presentation.theme.NoirPalette

@Composable
fun Modifier.pressable(
    onClick: () -> Unit,
    enabled: Boolean = true,
    scaleDown: Float = 0.92f,
    haptic: Boolean = true
): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) scaleDown else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "pressScale"
    )
    val haptics = LocalHapticFeedback.current
    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = source,
            indication = null,
            enabled = enabled
        ) {
            if (haptic) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        }
}

fun Modifier.glass(shape: Shape): Modifier = this
    .clip(shape)
    .background(NoirPalette.LiquidTint, shape)
    .background(NoirPalette.LiquidFill, shape)
    .border(1.dp, NoirPalette.LiquidEdge, shape)

@Composable
fun GlassIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isHighlighted: Boolean = false,
    isLocked: Boolean = false,
    enabled: Boolean = true,
    buttonSize: Dp = 44.dp,
    iconSize: Dp = 22.dp,
    filled: Boolean = true
) {
    val tint = when {
        isLocked || !enabled -> NoirPalette.LockedText
        isHighlighted -> NoirPalette.CameraAccent
        else -> NoirPalette.TextPrimary
    }
    val pressed = modifier
        .size(buttonSize)
        .pressable(onClick = onClick, enabled = enabled)
    val shaped = if (filled) pressed.glass(CircleShape) else pressed.clip(CircleShape)
    Box(
        modifier = shaped.background(
            if (isHighlighted && !isLocked) NoirPalette.CameraAccentSoft else Color.Transparent,
            CircleShape
        ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(iconSize)
        )
    }
}

val PillShape = RoundedCornerShape(999.dp)

package com.noircam.app.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.FlashAuto
import androidx.compose.material.icons.outlined.FlashOff
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MotionPhotosOff
import androidx.compose.material.icons.outlined.MotionPhotosOn
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.VideoStable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.noircam.app.domain.model.CameraFilter
import com.noircam.app.domain.model.CameraUiState
import com.noircam.app.domain.model.CaptureMode
import com.noircam.app.domain.model.FeatureKey
import com.noircam.app.domain.model.FlashOption
import com.noircam.app.domain.model.TimerOption
import com.noircam.app.presentation.theme.NoirPalette

@Composable
fun TopControlBar(
    state: CameraUiState,
    onCycleFlash: () -> Unit,
    onToggleLivePhoto: () -> Unit,
    onToggleStabilization: () -> Unit,
    onCycleTimer: () -> Unit,
    onToggleFilterStrip: () -> Unit,
    onOpenFeatureSheet: () -> Unit,
    modifier: Modifier = Modifier
) {
    val report = state.capabilityReport
    val flashUnlocked = report.isUnlocked(FeatureKey.FLASH_UNIT)
    val liveUnlocked = report.isUnlocked(FeatureKey.LIVE_PHOTO)
    val stabUnlocked = report.isUnlocked(FeatureKey.VIDEO_STABILIZATION) ||
        report.isUnlocked(FeatureKey.OPTICAL_STABILIZATION) ||
        report.isUnlocked(FeatureKey.PREVIEW_STABILIZATION)

    val flashIcon = when (state.flashOption) {
        FlashOption.OFF -> Icons.Outlined.FlashOff
        FlashOption.AUTO -> Icons.Outlined.FlashAuto
        FlashOption.ON -> Icons.Outlined.FlashOn
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(NoirPalette.TopBarBackground)
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        TopIconButton(
            icon = if (flashUnlocked) flashIcon else Icons.Outlined.Lock,
            contentDescription = "Flash",
            isHighlighted = state.flashOption != FlashOption.OFF && flashUnlocked,
            isLocked = !flashUnlocked,
            onClick = onCycleFlash
        )

        if (state.captureMode == CaptureMode.VIDEO) {
            TopIconButton(
                icon = if (stabUnlocked) Icons.Outlined.VideoStable else Icons.Outlined.Lock,
                contentDescription = "Stabilisasi Video",
                isHighlighted = state.stabilizationEnabled && stabUnlocked,
                isLocked = !stabUnlocked,
                onClick = onToggleStabilization
            )
        } else {
            TopIconButton(
                icon = when {
                    !liveUnlocked -> Icons.Outlined.Lock
                    state.livePhotoEnabled -> Icons.Outlined.MotionPhotosOn
                    else -> Icons.Outlined.MotionPhotosOff
                },
                contentDescription = "Live Photo",
                isHighlighted = state.livePhotoEnabled && liveUnlocked,
                isLocked = !liveUnlocked,
                onClick = onToggleLivePhoto
            )
        }

        if (state.captureMode == CaptureMode.VIDEO) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(NoirPalette.SurfacePill)
                    .clickable(onClick = onOpenFeatureSheet)
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "${state.selectedResolution.label} · ${state.selectedFrameRate.fps}",
                    style = MaterialTheme.typography.labelMedium,
                    color = NoirPalette.TextPrimary
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(
                        if (state.timerOption != TimerOption.OFF) NoirPalette.CameraAccentSoft else Color.Transparent
                    )
                    .clickable(onClick = onCycleTimer)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                if (state.timerOption == TimerOption.OFF) {
                    Icon(
                        imageVector = Icons.Outlined.Timer,
                        contentDescription = "Timer",
                        tint = NoirPalette.TextPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                } else {
                    Text(
                        text = state.timerOption.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = NoirPalette.CameraAccent
                    )
                }
            }
        }

        TopIconButton(
            icon = Icons.Outlined.AutoAwesome,
            contentDescription = "Filter Warna",
            isHighlighted = state.showFilterStrip || state.selectedFilter != CameraFilter.ORIGINAL,
            isLocked = state.captureMode == CaptureMode.VIDEO,
            onClick = onToggleFilterStrip
        )

        TopIconButton(
            icon = Icons.Outlined.Settings,
            contentDescription = "Pengaturan",
            isHighlighted = false,
            isLocked = false,
            onClick = onOpenFeatureSheet
        )
    }
}

@Composable
private fun TopIconButton(
    icon: ImageVector,
    contentDescription: String,
    isHighlighted: Boolean,
    isLocked: Boolean,
    onClick: () -> Unit
) {
    val tint = when {
        isLocked -> NoirPalette.LockedText
        isHighlighted -> NoirPalette.CameraAccent
        else -> NoirPalette.TextPrimary
    }
    val bg = if (isHighlighted && !isLocked) NoirPalette.CameraAccentSoft else Color.Transparent

    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(bg)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
    }
}

package com.noircam.app.presentation.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.FlashAuto
import androidx.compose.material.icons.outlined.FlashOff
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material.icons.outlined.MotionPhotosOff
import androidx.compose.material.icons.outlined.MotionPhotosOn
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.VideoStable
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.noircam.app.domain.model.CameraFilter
import com.noircam.app.domain.model.CameraUiState
import com.noircam.app.domain.model.CaptureMode
import com.noircam.app.domain.model.FeatureKey
import com.noircam.app.domain.model.FlashOption
import com.noircam.app.domain.model.TimerOption
import com.noircam.app.domain.model.isVideoUiMode
import com.noircam.app.presentation.theme.NoirPalette
import com.noircam.app.presentation.theme.NoirType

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
    val isVideo = state.captureMode.isVideoUiMode
    val busy = state.isRecording || state.isCapturingLivePhoto

    val flashIcon = when (state.flashOption) {
        FlashOption.OFF -> Icons.Outlined.FlashOff
        FlashOption.AUTO -> Icons.Outlined.FlashAuto
        FlashOption.ON -> Icons.Outlined.FlashOn
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(NoirPalette.Background)
            .statusBarsPadding()
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
        contentAlignment = Alignment.Center
    ) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .glass(PillShape)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        if (flashUnlocked) {
            GlassIconButton(
                filled = false,
                icon = flashIcon,
                contentDescription = "Flash",
                isHighlighted = state.flashOption != FlashOption.OFF,
                onClick = onCycleFlash
            )
        }

        if (isVideo && stabUnlocked) {
            GlassIconButton(
                filled = false,
                icon = Icons.Outlined.VideoStable,
                contentDescription = "Stabilisasi Video",
                isHighlighted = state.stabilizationEnabled,
                onClick = onToggleStabilization
            )
        } else if (!isVideo && liveUnlocked) {
            GlassIconButton(
                filled = false,
                icon = if (state.livePhotoEnabled) Icons.Outlined.MotionPhotosOn else Icons.Outlined.MotionPhotosOff,
                contentDescription = "Live Photo",
                isHighlighted = state.livePhotoEnabled,
                onClick = onToggleLivePhoto
            )
        }

        if (isVideo) {
            Box(
                modifier = Modifier
                    .pressable(onClick = onOpenFeatureSheet, scaleDown = 0.95f)
                    .padding(horizontal = 16.dp, vertical = 11.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "${state.selectedResolution.label} · ${state.selectedFrameRate.fps}",
                    style = NoirType.MonoLabel,
                    color = NoirPalette.TextPrimary
                )
            }
        } else {
            val timerOn = state.timerOption != TimerOption.OFF
            val timerBg by animateColorAsState(
                targetValue = if (timerOn) NoirPalette.CameraAccentSoft else NoirPalette.GlassFill,
                label = "timerBg"
            )
            Box(
                modifier = Modifier
                    .size(width = if (timerOn) 58.dp else 44.dp, height = 44.dp)
                    .pressable(onClick = onCycleTimer, enabled = !busy)
                    .clip(PillShape)
                    .background(timerBg, PillShape),
                contentAlignment = Alignment.Center
            ) {
                if (timerOn) {
                    Text(
                        text = state.timerOption.label,
                        style = NoirType.MonoLarge,
                        color = NoirPalette.CameraAccent
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.Timer,
                        contentDescription = "Timer",
                        tint = NoirPalette.TextPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        GlassIconButton(
            filled = false,
            icon = Icons.Outlined.AutoAwesome,
            contentDescription = "Filter Warna",
            isHighlighted = state.showFilterStrip || state.selectedFilter != CameraFilter.ORIGINAL,
            isLocked = isVideo,
            onClick = onToggleFilterStrip
        )

        GlassIconButton(
            filled = false,
            icon = Icons.Outlined.Settings,
            contentDescription = "Pengaturan",
            onClick = onOpenFeatureSheet
        )
    }
    }
}

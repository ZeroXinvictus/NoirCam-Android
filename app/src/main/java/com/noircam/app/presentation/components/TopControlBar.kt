package com.noircam.app.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FlashAuto
import androidx.compose.material.icons.outlined.FlashOff
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.MotionPhotosOn
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VideoStable
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.noircam.app.domain.model.CameraUiState
import com.noircam.app.domain.model.CaptureMode
import com.noircam.app.domain.model.FeatureKey
import com.noircam.app.domain.model.FlashOption
import com.noircam.app.presentation.theme.MonoTechnicalStyle
import com.noircam.app.presentation.theme.NoirPalette

@Composable
fun TopControlBar(
    state: CameraUiState,
    onCycleFlash: () -> Unit,
    onToggleLivePhoto: () -> Unit,
    onToggleStabilization: () -> Unit,
    onToggleGrid: () -> Unit,
    onOpenFeatureSheet: () -> Unit,
    onOpenInspectorSheet: () -> Unit,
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

    val qualityLabel = if (state.captureMode == CaptureMode.VIDEO) {
        "${state.selectedResolution.label} ${state.selectedFrameRate.fps}"
    } else {
        if (state.highQualityPhoto) "HD ${state.aspectRatio.label}" else "FAST ${state.aspectRatio.label}"
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Left: Quality / Resolution / Lock-Unlock Controls Trigger
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(NoirPalette.SurfacePill)
                .border(1.dp, NoirPalette.BorderHairline, RoundedCornerShape(8.dp))
                .clickable(onClick = onOpenFeatureSheet)
                .padding(horizontal = 9.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.Tune,
                contentDescription = "Feature Controls",
                tint = NoirPalette.TextPrimary,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = qualityLabel,
                style = MonoTechnicalStyle,
                color = NoirPalette.TextPrimary
            )
        }

        // Right: Live Photo (in Photo mode), Stabilization, Flash, Grid, Hardware Inspector
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (state.captureMode == CaptureMode.PHOTO) {
                MinimalPillToggle(
                    icon = if (liveUnlocked) Icons.Outlined.MotionPhotosOn else Icons.Outlined.Lock,
                    label = "LIVE",
                    isActive = state.livePhotoEnabled && liveUnlocked,
                    isLocked = !liveUnlocked,
                    onClick = onToggleLivePhoto
                )
            }

            MinimalPillToggle(
                icon = if (stabUnlocked) Icons.Outlined.VideoStable else Icons.Outlined.Lock,
                label = "STAB",
                isActive = state.stabilizationEnabled && stabUnlocked,
                isLocked = !stabUnlocked,
                onClick = onToggleStabilization
            )

            MinimalIconPill(
                icon = if (flashUnlocked) flashIcon else Icons.Outlined.Lock,
                contentDescription = "Flash",
                isActive = state.flashOption != FlashOption.OFF && flashUnlocked,
                isLocked = !flashUnlocked,
                onClick = onCycleFlash
            )

            MinimalIconPill(
                icon = Icons.Outlined.GridOn,
                contentDescription = "Grid",
                isActive = state.gridEnabled,
                isLocked = false,
                onClick = onToggleGrid
            )

            MinimalIconPill(
                icon = Icons.Outlined.Memory,
                contentDescription = "Hardware Inspector",
                isActive = false,
                isLocked = false,
                onClick = onOpenInspectorSheet
            )
        }
    }
}

@Composable
private fun MinimalPillToggle(
    icon: ImageVector,
    label: String,
    isActive: Boolean,
    isLocked: Boolean,
    onClick: () -> Unit
) {
    val bg = when {
        isLocked -> NoirPalette.LockedSurface
        isActive -> NoirPalette.TextPrimary
        else -> NoirPalette.SurfacePill
    }
    val fg = when {
        isLocked -> NoirPalette.LockedText
        isActive -> NoirPalette.Background
        else -> NoirPalette.TextSecondary
    }
    val border = if (isLocked) NoirPalette.LockedBorder else NoirPalette.BorderHairline

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = fg,
            modifier = Modifier.size(13.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            style = MonoTechnicalStyle,
            color = fg
        )
    }
}

@Composable
private fun MinimalIconPill(
    icon: ImageVector,
    contentDescription: String,
    isActive: Boolean,
    isLocked: Boolean,
    onClick: () -> Unit
) {
    val bg = when {
        isLocked -> NoirPalette.LockedSurface
        isActive -> NoirPalette.TextPrimary
        else -> NoirPalette.SurfacePill
    }
    val fg = when {
        isLocked -> NoirPalette.LockedText
        isActive -> NoirPalette.Background
        else -> NoirPalette.TextPrimary
    }
    val border = if (isLocked) NoirPalette.LockedBorder else NoirPalette.BorderHairline

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = fg,
            modifier = Modifier.size(15.dp)
        )
    }
}

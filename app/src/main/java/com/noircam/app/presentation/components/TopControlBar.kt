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
import androidx.compose.material.icons.outlined.FlashAuto
import androidx.compose.material.icons.outlined.FlashOff
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MotionPhotosOff
import androidx.compose.material.icons.outlined.MotionPhotosOn
import androidx.compose.material.icons.outlined.Settings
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
import com.noircam.app.domain.model.CameraUiState
import com.noircam.app.domain.model.CaptureMode
import com.noircam.app.domain.model.FeatureKey
import com.noircam.app.domain.model.FlashOption
import com.noircam.app.presentation.theme.NoirPalette

@Composable
fun TopControlBar(
    state: CameraUiState,
    onCycleFlash: () -> Unit,
    onToggleLivePhoto: () -> Unit,
    onToggleStabilization: () -> Unit,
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

    val qualityText = if (state.captureMode == CaptureMode.VIDEO) {
        "${state.selectedResolution.label} · ${state.selectedFrameRate.fps}"
    } else {
        if (state.highQualityPhoto) "HD · ${state.aspectRatio.label}" else state.aspectRatio.label
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(Color.Black.copy(alpha = 0.42f))
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // 1. Flash
        CameraTopCircleButton(
            icon = if (flashUnlocked) flashIcon else Icons.Outlined.Lock,
            contentDescription = "Flash",
            isHighlighted = state.flashOption != FlashOption.OFF && flashUnlocked,
            isLocked = !flashUnlocked,
            onClick = onCycleFlash
        )

        // 2. Live Photo (iPhone-style concentric circle icon in Photo mode) or Stabilization
        if (state.captureMode == CaptureMode.PHOTO) {
            CameraTopCircleButton(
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
        } else {
            CameraTopCircleButton(
                icon = if (stabUnlocked) Icons.Outlined.VideoStable else Icons.Outlined.Lock,
                contentDescription = "Stabilisasi",
                isHighlighted = state.stabilizationEnabled && stabUnlocked,
                isLocked = !stabUnlocked,
                onClick = onToggleStabilization
            )
        }

        // 3. Center Quality / Aspect Ratio Pill (Opens Settings Sheet)
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(NoirPalette.SurfacePill)
                .clickable(onClick = onOpenFeatureSheet)
                .padding(horizontal = 14.dp, vertical = 7.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = qualityText,
                style = MaterialTheme.typography.labelMedium,
                color = NoirPalette.TextPrimary
            )
        }

        // 4. Stabilization (in Photo mode) or Hardware Inspector
        if (state.captureMode == CaptureMode.PHOTO) {
            CameraTopCircleButton(
                icon = if (stabUnlocked) Icons.Outlined.VideoStable else Icons.Outlined.Lock,
                contentDescription = "Stabilisasi",
                isHighlighted = state.stabilizationEnabled && stabUnlocked,
                isLocked = !stabUnlocked,
                onClick = onToggleStabilization
            )
        } else {
            CameraTopCircleButton(
                icon = Icons.Outlined.Info,
                contentDescription = "Status Hardware",
                isHighlighted = false,
                isLocked = false,
                onClick = onOpenInspectorSheet
            )
        }

        // 5. Settings Gear / Hardware Audit
        CameraTopCircleButton(
            icon = Icons.Outlined.Settings,
            contentDescription = "Pengaturan Kamera",
            isHighlighted = false,
            isLocked = false,
            onClick = onOpenFeatureSheet
        )
    }
}

@Composable
private fun CameraTopCircleButton(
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
    val bg = if (isHighlighted) NoirPalette.CameraAccentSoft else Color.Transparent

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

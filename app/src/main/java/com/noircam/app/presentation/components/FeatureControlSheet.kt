package com.noircam.app.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.noircam.app.domain.model.CameraUiState
import com.noircam.app.domain.model.FeatureKey
import com.noircam.app.domain.model.FrameRateOption
import com.noircam.app.domain.model.VideoResolution
import com.noircam.app.presentation.theme.MonoTechnicalStyle
import com.noircam.app.presentation.theme.NoirPalette

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeatureControlSheet(
    state: CameraUiState,
    onDismiss: () -> Unit,
    onSelectResolution: (VideoResolution) -> Unit,
    onSelectFrameRate: (FrameRateOption) -> Unit,
    onToggleLivePhoto: () -> Unit,
    onToggleStabilization: () -> Unit,
    onToggleHdr: () -> Unit,
    onToggleNightMode: () -> Unit,
    onToggleHighQualityPhoto: () -> Unit,
    onToggleAspectRatio: () -> Unit,
    onToggleHorizonLevel: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val report = state.capabilityReport

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = NoirPalette.Surface,
        contentColor = NoirPalette.TextPrimary,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 22.dp)
        ) {
            Text(
                text = "CAMERA SYSTEM CONTROLS",
                style = MonoTechnicalStyle,
                color = NoirPalette.TextSecondary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Fitur otomatis terbuka (UNLOCKED) atau terkunci (LOCKED) sesuai dukungan hardware perangkat.",
                style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                color = NoirPalette.TextMuted
            )

            Spacer(modifier = Modifier.height(18.dp))

            // 1. Video Resolution Selector (720P / 1080P / 4K)
            SectionLabel("VIDEO RESOLUTION")
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VideoResolution.entries.forEach { res ->
                    val unlocked = report.isUnlocked(res.featureKey)
                    val selected = state.selectedResolution == res && unlocked
                    CapabilityOptionTile(
                        label = res.label,
                        isSelected = selected,
                        isUnlocked = unlocked,
                        onClick = { onSelectResolution(res) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // 2. Frame Rate Selector (30FPS / 60FPS)
            SectionLabel("TARGET FRAME RATE")
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FrameRateOption.entries.forEach { fps ->
                    val unlocked = fps == FrameRateOption.FPS_30 || report.isUnlocked(FeatureKey.FPS_60)
                    val selected = state.selectedFrameRate == fps && unlocked
                    CapabilityOptionTile(
                        label = fps.label,
                        isSelected = selected,
                        isUnlocked = unlocked,
                        onClick = { onSelectFrameRate(fps) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // 3. Live Photo, Stabilization & Optics
            SectionLabel("STABILIZATION, LIVE PHOTO & PROCESSING")
            Spacer(modifier = Modifier.height(8.dp))

            CapabilityToggleRow(
                title = "Live Photo (Motion Photo)",
                subtitle = if (report.isUnlocked(FeatureKey.LIVE_PHOTO)) {
                    "Simpan foto HD + klip gerak 2.2 detik (Google Motion Photo)"
                } else {
                    "Hardware tidak mendukung stream simultan untuk Live Photo"
                },
                isEnabled = state.livePhotoEnabled,
                isUnlocked = report.isUnlocked(FeatureKey.LIVE_PHOTO),
                onClick = onToggleLivePhoto
            )

            Spacer(modifier = Modifier.height(8.dp))

            val anyStabUnlocked = report.isUnlocked(FeatureKey.VIDEO_STABILIZATION) ||
                report.isUnlocked(FeatureKey.OPTICAL_STABILIZATION) ||
                report.isUnlocked(FeatureKey.PREVIEW_STABILIZATION)

            CapabilityToggleRow(
                title = "Hardware Stabilization (EIS / OIS)",
                subtitle = buildString {
                    val modes = buildList {
                        if (report.isUnlocked(FeatureKey.OPTICAL_STABILIZATION)) add("OIS")
                        if (report.isUnlocked(FeatureKey.VIDEO_STABILIZATION)) add("EIS")
                        if (report.isUnlocked(FeatureKey.PREVIEW_STABILIZATION)) add("PREVIEW")
                    }
                    if (modes.isEmpty()) {
                        append("Tidak didukung hardware sensor aktif")
                    } else {
                        append("Aktif: ${modes.joinToString(" + ")}")
                    }
                },
                isEnabled = state.stabilizationEnabled && anyStabUnlocked,
                isUnlocked = anyStabUnlocked,
                onClick = onToggleStabilization
            )

            Spacer(modifier = Modifier.height(8.dp))

            CapabilityToggleRow(
                title = "Hardware HDR Photo",
                subtitle = if (report.isUnlocked(FeatureKey.HDR_PHOTO)) {
                    "Rentang dinamis tinggi via CameraX Vendor Extension"
                } else {
                    "Ekstensi HDR tidak dibuka oleh perangkat"
                },
                isEnabled = state.hdrEnabled,
                isUnlocked = report.isUnlocked(FeatureKey.HDR_PHOTO),
                onClick = onToggleHdr
            )

            Spacer(modifier = Modifier.height(8.dp))

            CapabilityToggleRow(
                title = "Hardware Night Engine",
                subtitle = if (report.isUnlocked(FeatureKey.NIGHT_MODE)) {
                    "Pemrosesan multi-frame minim cahaya"
                } else {
                    "Ekstensi Night Mode tidak tersedia di lensa ini"
                },
                isEnabled = state.nightModeEnabled,
                isUnlocked = report.isUnlocked(FeatureKey.NIGHT_MODE),
                onClick = onToggleNightMode
            )

            Spacer(modifier = Modifier.height(8.dp))

            CapabilityToggleRow(
                title = "Gyroscope Horizon Leveler",
                subtitle = if (report.isUnlocked(FeatureKey.GYRO_HORIZON)) {
                    "Garis bantu presisi kemiringan viewfinder"
                } else {
                    "Sensor akselerometer tidak tersedia"
                },
                isEnabled = state.horizonLevelEnabled,
                isUnlocked = report.isUnlocked(FeatureKey.GYRO_HORIZON),
                onClick = onToggleHorizonLevel
            )

            Spacer(modifier = Modifier.height(16.dp))

            // 4. Photo Pipeline Settings
            SectionLabel("PHOTO PIPELINE")
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CapabilityOptionTile(
                    label = if (state.highQualityPhoto) "HD QUALITY" else "FAST SHUTTER",
                    isSelected = state.highQualityPhoto,
                    isUnlocked = true,
                    onClick = onToggleHighQualityPhoto,
                    modifier = Modifier.weight(1f)
                )
                CapabilityOptionTile(
                    label = "RATIO ${state.aspectRatio.label}",
                    isSelected = true,
                    isUnlocked = true,
                    onClick = onToggleAspectRatio,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(18.dp))
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MonoTechnicalStyle,
        color = NoirPalette.TextSecondary
    )
}

@Composable
private fun CapabilityOptionTile(
    label: String,
    isSelected: Boolean,
    isUnlocked: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg = when {
        !isUnlocked -> NoirPalette.LockedSurface
        isSelected -> NoirPalette.TextPrimary
        else -> NoirPalette.SurfaceElevated
    }
    val fg = when {
        !isUnlocked -> NoirPalette.LockedText
        isSelected -> NoirPalette.Background
        else -> NoirPalette.TextPrimary
    }
    val border = if (!isUnlocked) NoirPalette.LockedBorder else NoirPalette.BorderHairline

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (isUnlocked) Icons.Outlined.LockOpen else Icons.Outlined.Lock,
            contentDescription = if (isUnlocked) "Unlocked" else "Locked",
            tint = fg,
            modifier = Modifier.size(13.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MonoTechnicalStyle,
            color = fg
        )
    }
}

@Composable
private fun CapabilityToggleRow(
    title: String,
    subtitle: String,
    isEnabled: Boolean,
    isUnlocked: Boolean,
    onClick: () -> Unit
) {
    val bg = if (isUnlocked) NoirPalette.SurfaceElevated else NoirPalette.LockedSurface
    val border = if (isEnabled && isUnlocked) NoirPalette.TextPrimary else NoirPalette.BorderHairline

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                color = if (isUnlocked) NoirPalette.TextPrimary else NoirPalette.LockedText
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
                color = NoirPalette.TextMuted
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = if (isUnlocked) Icons.Outlined.LockOpen else Icons.Outlined.Lock,
                contentDescription = if (isUnlocked) "Unlocked" else "Locked",
                tint = when {
                    !isUnlocked -> NoirPalette.LockedText
                    isEnabled -> NoirPalette.UnlockedDot
                    else -> NoirPalette.TextSecondary
                },
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = when {
                    !isUnlocked -> "LOCKED"
                    isEnabled -> "ON"
                    else -> "OFF"
                },
                style = MonoTechnicalStyle,
                color = when {
                    !isUnlocked -> NoirPalette.LockedText
                    isEnabled -> NoirPalette.TextPrimary
                    else -> NoirPalette.TextSecondary
                }
            )
        }
    }
}

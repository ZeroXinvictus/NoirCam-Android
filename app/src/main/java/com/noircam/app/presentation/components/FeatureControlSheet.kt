package com.noircam.app.presentation.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.noircam.app.domain.model.CameraUiState
import com.noircam.app.domain.model.FeatureKey
import com.noircam.app.domain.model.FrameRateOption
import com.noircam.app.domain.model.VideoBitrate
import com.noircam.app.domain.model.VideoResolution
import com.noircam.app.presentation.theme.NoirPalette

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeatureControlSheet(
    state: CameraUiState,
    onDismiss: () -> Unit,
    onSelectResolution: (VideoResolution) -> Unit,
    onSelectFrameRate: (FrameRateOption) -> Unit,
    onSelectVideoBitrate: (VideoBitrate) -> Unit,
    onToggleRecordAudio: () -> Unit,
    onToggleLivePhoto: () -> Unit,
    onToggleStabilization: () -> Unit,
    onToggleHdr: () -> Unit,
    onToggleHighQualityPhoto: () -> Unit,
    onToggleMirrorFront: () -> Unit,
    onToggleAspectRatio: () -> Unit,
    onToggleGrid: () -> Unit,
    onToggleHorizonLevel: () -> Unit,
    onToggleShutterSound: () -> Unit,
    onStartScreenRecord: (Boolean) -> Unit,
    onOpenInspector: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val report = state.capabilityReport

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = NoirPalette.Surface,
        contentColor = NoirPalette.TextPrimary,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = { BottomSheetDefaults.DragHandle(color = NoirPalette.BorderHairline) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Pengaturan Kamera",
                    style = MaterialTheme.typography.titleLarge,
                    color = NoirPalette.TextPrimary
                )
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(NoirPalette.SurfaceCard)
                        .clickable {
                            onDismiss()
                            onOpenInspector()
                        }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Memory,
                        contentDescription = "Info Hardware",
                        tint = NoirPalette.CameraAccent,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "${report.unlockedCount}/${report.totalCount} Aktif",
                        style = MaterialTheme.typography.labelMedium,
                        color = NoirPalette.TextPrimary
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Status fitur menyesuaikan dukungan perangkat secara otomatis.",
                style = MaterialTheme.typography.bodySmall,
                color = NoirPalette.TextSecondary
            )

            Spacer(modifier = Modifier.height(18.dp))

            SectionHeader("Resolusi Video")
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                VideoResolution.entries.filter { report.isUnlocked(it.featureKey) }.forEach { res ->
                    val unlocked = report.isUnlocked(res.featureKey)
                    val selected = state.selectedResolution == res && unlocked
                    OptionCard(
                        label = res.label,
                        isSelected = selected,
                        isUnlocked = unlocked,
                        onClick = { onSelectResolution(res) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            SectionHeader("Frame Rate Video")
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FrameRateOption.entries.filter { it.fps < 60 || report.isUnlocked(FeatureKey.FPS_60) }.forEach { fps ->
                    val unlocked = fps.fps < 60 || report.isUnlocked(FeatureKey.FPS_60)
                    val selected = state.selectedFrameRate == fps && unlocked
                    OptionCard(
                        label = fps.label,
                        isSelected = selected,
                        isUnlocked = unlocked,
                        onClick = { onSelectFrameRate(fps) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            SectionHeader("Bitrate & Audio Video")
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                VideoBitrate.entries.forEach { option ->
                    OptionCard(
                        label = option.label,
                        isSelected = state.videoBitrate == option,
                        isUnlocked = true,
                        onClick = { onSelectVideoBitrate(option) },
                        modifier = Modifier.weight(1f)
                    )
                }
                OptionCard(
                    label = if (state.recordAudio) "Mic On" else "Mic Off",
                    isSelected = state.recordAudio,
                    isUnlocked = true,
                    onClick = onToggleRecordAudio,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            SectionHeader("Kualitas Foto & Rasio")
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OptionCard(
                    label = if (state.highQualityPhoto) "Foto HD Penuh" else "Shutter Cepat",
                    isSelected = state.highQualityPhoto,
                    isUnlocked = true,
                    onClick = onToggleHighQualityPhoto,
                    modifier = Modifier.weight(1f)
                )
                OptionCard(
                    label = "Rasio ${state.aspectRatio.label}",
                    isSelected = true,
                    isUnlocked = true,
                    onClick = onToggleAspectRatio,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            SectionHeader("Fitur Kamera")
            Spacer(modifier = Modifier.height(10.dp))

            if (report.isUnlocked(FeatureKey.LIVE_PHOTO)) {
                FeatureSwitchCard(
                    title = "Live Photo (3 Detik)",
                    subtitle = "Foto HD dengan klip gerak 3 detik ala iPhone",
                    isEnabled = state.livePhotoEnabled,
                    isUnlocked = report.isUnlocked(FeatureKey.LIVE_PHOTO),
                    onClick = onToggleLivePhoto
                )

                Spacer(modifier = Modifier.height(8.dp))
            }

            val anyStabUnlocked = report.isUnlocked(FeatureKey.VIDEO_STABILIZATION) ||
                report.isUnlocked(FeatureKey.OPTICAL_STABILIZATION) ||
                report.isUnlocked(FeatureKey.PREVIEW_STABILIZATION)

            if (anyStabUnlocked) {
                FeatureSwitchCard(
                    title = "Stabilisasi Video (OIS / EIS)",
                    subtitle = buildString {
                        val modes = buildList {
                            if (report.isUnlocked(FeatureKey.OPTICAL_STABILIZATION)) add("OIS")
                            if (report.isUnlocked(FeatureKey.VIDEO_STABILIZATION)) add("EIS")
                            if (report.isUnlocked(FeatureKey.PREVIEW_STABILIZATION)) add("Preview")
                        }
                        append(if (modes.isEmpty()) "Tidak didukung sensor aktif" else "Aktif: ${modes.joinToString(", ")}")
                    },
                    isEnabled = state.stabilizationEnabled && anyStabUnlocked,
                    isUnlocked = anyStabUnlocked,
                    onClick = onToggleStabilization
                )

                Spacer(modifier = Modifier.height(8.dp))
            }

            if (report.isUnlocked(FeatureKey.HDR_PHOTO)) {
                FeatureSwitchCard(
                    title = "HDR Foto",
                    subtitle = if (report.spec.hasHardwareHdrExtension) {
                        "Rentang dinamis tinggi via Hardware HDR"
                    } else {
                        "Rentang dinamis adaptif untuk detail lebih tajam"
                    },
                    isEnabled = state.hdrEnabled,
                    isUnlocked = true,
                    onClick = onToggleHdr
                )

                Spacer(modifier = Modifier.height(8.dp))
            }

            FeatureSwitchCard(
                title = "Grid Komposisi (3x3)",
                subtitle = "Garis bantu framing untuk komposisi rapi",
                isEnabled = state.gridEnabled,
                isUnlocked = true,
                onClick = onToggleGrid
            )

            Spacer(modifier = Modifier.height(8.dp))

            if (report.isUnlocked(FeatureKey.GYRO_HORIZON)) {
                FeatureSwitchCard(
                    title = "Garis Horizon",
                    subtitle = "Penunjuk kemiringan presisi di tengah layar",
                    isEnabled = state.horizonLevelEnabled,
                    isUnlocked = report.isUnlocked(FeatureKey.GYRO_HORIZON),
                    onClick = onToggleHorizonLevel
                )

                Spacer(modifier = Modifier.height(8.dp))
            }

            FeatureSwitchCard(
                title = "Suara & Getar Shutter",
                subtitle = "Bunyi klik dan getar halus saat mengambil foto",
                isEnabled = state.shutterSoundEnabled,
                isUnlocked = true,
                onClick = onToggleShutterSound
            )

            Spacer(modifier = Modifier.height(8.dp))

            var screenMic by remember { mutableStateOf(true) }
            FeatureSwitchCard(
                title = "Suara Sekitar (Mic)",
                subtitle = "Rekam suara lingkungan saat rekam layar",
                isEnabled = screenMic,
                isUnlocked = true,
                onClick = { screenMic = !screenMic }
            )

            Spacer(modifier = Modifier.height(8.dp))

            OptionCard(
                label = "Mulai Rekam Layar (dengan bubble)",
                isSelected = false,
                isUnlocked = true,
                onClick = { onStartScreenRecord(screenMic) },
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(8.dp))

            FeatureSwitchCard(
                title = "Mirror Kamera Depan",
                subtitle = "Simpan foto selfie sesuai tampilan preview",
                isEnabled = state.mirrorFrontPhoto,
                isUnlocked = true,
                onClick = onToggleMirrorFront
            )

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = NoirPalette.TextPrimary
    )
}

@Composable
private fun OptionCard(
    label: String,
    isSelected: Boolean,
    isUnlocked: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg = when {
        !isUnlocked -> NoirPalette.LockedSurface
        isSelected -> NoirPalette.CameraAccent
        else -> NoirPalette.SurfaceCard
    }
    val fg = when {
        !isUnlocked -> NoirPalette.LockedText
        isSelected -> NoirPalette.Background
        else -> NoirPalette.TextPrimary
    }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 13.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (!isUnlocked) {
            Icon(
                imageVector = Icons.Outlined.Lock,
                contentDescription = "Terkunci",
                tint = fg,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = fg
        )
    }
}

@Composable
private fun FeatureSwitchCard(
    title: String,
    subtitle: String,
    isEnabled: Boolean,
    isUnlocked: Boolean,
    onClick: () -> Unit
) {
    val bg = if (isUnlocked) NoirPalette.SurfaceCard else NoirPalette.LockedSurface
    val borderColor = if (isEnabled && isUnlocked) NoirPalette.CameraAccent else NoirPalette.BorderHairline

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .border(1.dp, borderColor, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = if (isUnlocked) NoirPalette.TextPrimary else NoirPalette.LockedText
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = NoirPalette.TextSecondary
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        NoirToggle(isEnabled = isEnabled, isUnlocked = isUnlocked)
    }
}

@Composable
private fun NoirToggle(
    isEnabled: Boolean,
    isUnlocked: Boolean
) {
    val thumbOffset by animateDpAsState(
        targetValue = if (isEnabled && isUnlocked) 20.dp else 0.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "toggleThumb"
    )
    val trackColor by animateColorAsState(
        targetValue = when {
            !isUnlocked -> NoirPalette.LockedSurface
            isEnabled -> NoirPalette.CameraAccent
            else -> NoirPalette.SurfaceRaised
        },
        label = "toggleTrack"
    )

    Box(
        modifier = Modifier
            .size(width = 48.dp, height = 28.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(trackColor)
            .padding(3.dp)
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(22.dp)
                .clip(CircleShape)
                .background(if (isEnabled && isUnlocked) NoirPalette.Background else NoirPalette.TextSecondary),
            contentAlignment = Alignment.Center
        ) {
            if (!isUnlocked) {
                Icon(
                    imageVector = Icons.Outlined.Lock,
                    contentDescription = "Terkunci",
                    tint = NoirPalette.LockedText,
                    modifier = Modifier.size(12.dp)
                )
            }
        }
    }
}

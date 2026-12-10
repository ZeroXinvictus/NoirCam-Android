package com.noircam.app.presentation.components

import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cameraswitch
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.noircam.app.domain.model.CameraUiState
import com.noircam.app.domain.model.CaptureMode
import com.noircam.app.domain.model.FeatureKey
import com.noircam.app.presentation.theme.NoirPalette
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun BottomControlDeck(
    state: CameraUiState,
    onSelectMode: (CaptureMode) -> Unit,
    onSelectUltraWide05x: () -> Unit,
    onSelectZoom: (Float) -> Unit,
    onExposureChanged: (Int) -> Unit,
    onShutterPressed: () -> Unit,
    onSwitchCamera: () -> Unit,
    onOpenGallery: () -> Unit,
    modifier: Modifier = Modifier
) {
    val report = state.capabilityReport
    val spec = report.spec
    val proUnlocked = report.isUnlocked(FeatureKey.PRO_MANUAL_CONTROL)
    val nightUnlocked = report.isUnlocked(FeatureKey.NIGHT_MODE)
    val ultraWideUnlocked = report.isUnlocked(FeatureKey.ULTRAWIDE_0_5X)

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Floating Lens / Zoom Pill (0.5x | 1x | 2x | 5x) right above the dark deck
        if (!state.isFrontCamera) {
            FlagshipZoomBar(
                isUltraWideActive = state.isUltraWideActive,
                ultraWideUnlocked = ultraWideUnlocked,
                currentZoom = state.zoomRatio,
                maxZoom = spec.maxZoomRatio,
                onSelectUltraWide = onSelectUltraWide05x,
                onSelectZoom = onSelectZoom
            )
            Spacer(modifier = Modifier.height(14.dp))
        }

        // Main Dark Camera Deck
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(NoirPalette.DeckBackground)
                .navigationBarsPadding()
                .padding(top = 14.dp, bottom = 22.dp, start = 24.dp, end = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Pro Exposure Bar (visible in PRO mode when supported)
            if (state.captureMode == CaptureMode.PRO && spec.exposureRange.first != spec.exposureRange.last) {
                val evValue = state.exposureIndex * spec.exposureStep
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.WbSunny,
                        contentDescription = "Exposure",
                        tint = NoirPalette.CameraAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = String.format(Locale.US, "%+.1f", evValue),
                        style = MaterialTheme.typography.labelMedium,
                        color = NoirPalette.CameraAccent,
                        modifier = Modifier.width(38.dp)
                    )
                    Slider(
                        value = state.exposureIndex.toFloat(),
                        onValueChange = { onExposureChanged(it.roundToInt()) },
                        valueRange = spec.exposureRange.first.toFloat()..spec.exposureRange.last.toFloat(),
                        colors = SliderDefaults.colors(
                            thumbColor = NoirPalette.CameraAccent,
                            activeTrackColor = NoirPalette.CameraAccent,
                            inactiveTrackColor = NoirPalette.BorderHairline
                        ),
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Classic Horizontal Camera Mode Selector (Malam | Video | Foto | Pro)
            Row(
                horizontalArrangement = Arrangement.spacedBy(22.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CaptureMode.entries.forEach { mode ->
                    val isSelected = state.captureMode == mode
                    val isLocked = (mode == CaptureMode.PRO && !proUnlocked) ||
                        (mode == CaptureMode.NIGHT && !nightUnlocked)

                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = !state.isRecording && !state.isCapturingLivePhoto) {
                                onSelectMode(mode)
                            }
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (isLocked) {
                                Icon(
                                    imageVector = Icons.Outlined.Lock,
                                    contentDescription = "Terkunci",
                                    tint = NoirPalette.LockedText,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                            }
                            Text(
                                text = mode.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = when {
                                    isLocked -> NoirPalette.LockedText
                                    isSelected -> NoirPalette.CameraAccent
                                    else -> NoirPalette.TextSecondary
                                }
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .size(4.dp)
                                .background(
                                    if (isSelected) NoirPalette.CameraAccent else Color.Transparent,
                                    CircleShape
                                )
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Primary Shutter Row: Gallery | Precision Shutter | Flip Camera
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Gallery Button
                Box(
                    modifier = Modifier
                        .size(50.dp)
                        .clip(CircleShape)
                        .background(NoirPalette.SurfaceCard)
                        .border(1.dp, NoirPalette.BorderHairline, CircleShape)
                        .clickable(onClick = onOpenGallery),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PhotoLibrary,
                        contentDescription = "Galeri",
                        tint = NoirPalette.TextPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }

                // Precision Flagship Shutter Button
                FlagshipShutterButton(
                    isVideoMode = state.captureMode == CaptureMode.VIDEO,
                    isRecording = state.isRecording,
                    isLiveCapturing = state.isCapturingLivePhoto,
                    isBusy = state.isCapturingPhoto,
                    onClick = onShutterPressed
                )

                // Switch Front / Back Lens
                Box(
                    modifier = Modifier
                        .size(50.dp)
                        .clip(CircleShape)
                        .background(NoirPalette.SurfaceCard)
                        .border(1.dp, NoirPalette.BorderHairline, CircleShape)
                        .clickable(
                            enabled = !state.isRecording && !state.isCapturingLivePhoto,
                            onClick = onSwitchCamera
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Cameraswitch,
                        contentDescription = "Ganti Kamera",
                        tint = if (state.isRecording || state.isCapturingLivePhoto) {
                            NoirPalette.LockedText
                        } else {
                            NoirPalette.TextPrimary
                        },
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun FlagshipZoomBar(
    isUltraWideActive: Boolean,
    ultraWideUnlocked: Boolean,
    currentZoom: Float,
    maxZoom: Float,
    onSelectUltraWide: () -> Unit,
    onSelectZoom: (Float) -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(NoirPalette.SurfacePill)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 0.5x Ultra-Wide Button (Unlocked or Locked with clear Lock badge)
        ZoomCircleChip(
            label = "0.5",
            isSelected = isUltraWideActive && ultraWideUnlocked,
            isLocked = !ultraWideUnlocked,
            onClick = onSelectUltraWide
        )

        // 1x Main Lens
        ZoomCircleChip(
            label = if (!isUltraWideActive && abs(currentZoom - 1.0f) < 0.25f) "1x" else "1",
            isSelected = !isUltraWideActive && abs(currentZoom - 1.0f) < 0.25f,
            isLocked = false,
            onClick = { onSelectZoom(1.0f) }
        )

        // 2x Zoom
        if (maxZoom >= 2.0f) {
            ZoomCircleChip(
                label = if (!isUltraWideActive && abs(currentZoom - 2.0f) < 0.35f) "2x" else "2",
                isSelected = !isUltraWideActive && abs(currentZoom - 2.0f) < 0.35f,
                isLocked = false,
                onClick = { onSelectZoom(2.0f) }
            )
        }

        // 5x Zoom (if supported)
        if (maxZoom >= 5.0f) {
            ZoomCircleChip(
                label = if (!isUltraWideActive && currentZoom >= 4.5f) "5x" else "5",
                isSelected = !isUltraWideActive && currentZoom >= 4.5f,
                isLocked = false,
                onClick = { onSelectZoom(5.0f) }
            )
        }
    }
}

@Composable
private fun ZoomCircleChip(
    label: String,
    isSelected: Boolean,
    isLocked: Boolean,
    onClick: () -> Unit
) {
    val size = if (isSelected) 38.dp else 34.dp
    val bg = when {
        isSelected -> NoirPalette.SurfaceCard
        else -> Color.Transparent
    }
    val textColor = when {
        isLocked -> NoirPalette.LockedText
        isSelected -> NoirPalette.CameraAccent
        else -> NoirPalette.TextPrimary
    }

    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(bg)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (isLocked) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Lock,
                    contentDescription = "0.5x Terkunci",
                    tint = NoirPalette.LockedText,
                    modifier = Modifier.size(10.dp)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = NoirPalette.LockedText
                )
            }
        } else {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = textColor
            )
        }
    }
}

@Composable
private fun FlagshipShutterButton(
    isVideoMode: Boolean,
    isRecording: Boolean,
    isLiveCapturing: Boolean,
    isBusy: Boolean,
    onClick: () -> Unit
) {
    val innerSize by animateDpAsState(
        targetValue = when {
            isRecording -> 28.dp
            isLiveCapturing -> 56.dp
            isBusy -> 54.dp
            else -> 62.dp
        },
        label = "shutterInnerSize"
    )
    val innerRadius by animateDpAsState(
        targetValue = if (isRecording) 8.dp else 32.dp,
        label = "shutterInnerRadius"
    )

    val ringColor = if (isLiveCapturing) NoirPalette.CameraAccent else NoirPalette.TextPrimary
    val innerColor = when {
        isVideoMode -> NoirPalette.RecordRed
        isLiveCapturing -> NoirPalette.CameraAccent
        else -> NoirPalette.TextPrimary
    }

    Box(
        modifier = Modifier
            .size(78.dp)
            .clip(CircleShape)
            .border(3.5.dp, ringColor, CircleShape)
            .clickable(enabled = !isBusy && !isLiveCapturing, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(innerSize)
                .clip(RoundedCornerShape(innerRadius))
                .background(innerColor)
        )
    }
}

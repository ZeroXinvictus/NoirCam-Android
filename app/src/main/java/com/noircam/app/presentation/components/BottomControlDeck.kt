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
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.noircam.app.domain.model.CameraUiState
import com.noircam.app.domain.model.CaptureMode
import com.noircam.app.domain.model.FeatureKey
import com.noircam.app.presentation.theme.MonoTechnicalStyle
import com.noircam.app.presentation.theme.NoirPalette
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun BottomControlDeck(
    state: CameraUiState,
    onSelectMode: (CaptureMode) -> Unit,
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

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(NoirPalette.Background.copy(alpha = 0.88f))
            .border(1.dp, NoirPalette.BorderSubtle)
            .navigationBarsPadding()
            .padding(top = 12.dp, bottom = 18.dp, start = 20.dp, end = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Pro Mode EV Exposure Control (only visible in PRO mode when hardware supports it)
        if (state.captureMode == CaptureMode.PRO && spec.exposureRange.first != spec.exposureRange.last) {
            val evValue = state.exposureIndex * spec.exposureStep
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = String.format(Locale.US, "EV %+.1f", evValue),
                    style = MonoTechnicalStyle,
                    color = NoirPalette.TextPrimary,
                    modifier = Modifier.width(64.dp)
                )
                Slider(
                    value = state.exposureIndex.toFloat(),
                    onValueChange = { onExposureChanged(it.roundToInt()) },
                    valueRange = spec.exposureRange.first.toFloat()..spec.exposureRange.last.toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = NoirPalette.TextPrimary,
                        activeTrackColor = NoirPalette.TextPrimary,
                        inactiveTrackColor = NoirPalette.BorderHairline
                    ),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Dynamic Zoom Presets based on actual device min/max zoom
        ZoomPresetRow(
            currentZoom = state.zoomRatio,
            minZoom = spec.minZoomRatio,
            maxZoom = spec.maxZoomRatio,
            onSelectZoom = onSelectZoom
        )

        Spacer(modifier = Modifier.height(14.dp))

        // Capture Mode Selector (PHOTO / VIDEO / PRO with Lock indicator if unsupported)
        Row(
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CaptureMode.entries.forEach { mode ->
                val isSelected = state.captureMode == mode
                val isLocked = mode == CaptureMode.PRO && !proUnlocked
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(enabled = !state.isRecording) { onSelectMode(mode) }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isLocked) {
                        Icon(
                            imageVector = Icons.Outlined.Lock,
                            contentDescription = "Locked",
                            tint = NoirPalette.LockedText,
                            modifier = Modifier.size(11.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                    }
                    Text(
                        text = mode.label,
                        style = MonoTechnicalStyle,
                        color = when {
                            isLocked -> NoirPalette.LockedText
                            isSelected -> NoirPalette.TextPrimary
                            else -> NoirPalette.TextSecondary
                        }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Main Action Row: Gallery | Minimalist Shutter | Flip Lens
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Gallery Trigger
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(NoirPalette.SurfaceElevated)
                    .border(1.dp, NoirPalette.BorderHairline, CircleShape)
                    .clickable(onClick = onOpenGallery),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.PhotoLibrary,
                    contentDescription = "Gallery",
                    tint = NoirPalette.TextPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }

            // Minimalist Shutter / Record Button
            MinimalShutterButton(
                isVideoMode = state.captureMode == CaptureMode.VIDEO,
                isRecording = state.isRecording,
                isBusy = state.isCapturingPhoto,
                onClick = onShutterPressed
            )

            // Flip Camera Lens
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(NoirPalette.SurfaceElevated)
                    .border(1.dp, NoirPalette.BorderHairline, CircleShape)
                    .clickable(enabled = !state.isRecording, onClick = onSwitchCamera),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Cameraswitch,
                    contentDescription = "Switch Camera",
                    tint = if (state.isRecording) NoirPalette.LockedText else NoirPalette.TextPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun ZoomPresetRow(
    currentZoom: Float,
    minZoom: Float,
    maxZoom: Float,
    onSelectZoom: (Float) -> Unit
) {
    val presets = buildList {
        if (minZoom < 0.8f) add(minZoom)
        add(1.0f)
        if (maxZoom >= 2.0f) add(2.0f)
        if (maxZoom >= 5.0f) add(5.0f)
    }

    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        presets.forEach { preset ->
            val selected = kotlin.math.abs(currentZoom - preset) < 0.25f
            val label = if (preset < 1f) {
                String.format(Locale.US, ".%dx", (preset * 10).roundToInt())
            } else {
                String.format(Locale.US, "%.0fx", preset)
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (selected) NoirPalette.TextPrimary else NoirPalette.SurfaceElevated)
                    .border(1.dp, NoirPalette.BorderHairline, RoundedCornerShape(999.dp))
                    .clickable { onSelectZoom(preset) }
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = label,
                    style = MonoTechnicalStyle,
                    color = if (selected) NoirPalette.Background else NoirPalette.TextSecondary
                )
            }
        }
    }
}

@Composable
private fun MinimalShutterButton(
    isVideoMode: Boolean,
    isRecording: Boolean,
    isBusy: Boolean,
    onClick: () -> Unit
) {
    val innerSize by animateDpAsState(
        targetValue = when {
            isRecording -> 26.dp
            isBusy -> 50.dp
            else -> 58.dp
        },
        label = "shutterInnerSize"
    )
    val innerRadius by animateDpAsState(
        targetValue = if (isRecording) 6.dp else 30.dp,
        label = "shutterInnerRadius"
    )

    val innerColor = when {
        isVideoMode -> NoirPalette.RecordRed
        else -> NoirPalette.TextPrimary
    }

    Box(
        modifier = Modifier
            .size(74.dp)
            .clip(CircleShape)
            .border(2.5.dp, NoirPalette.TextPrimary, CircleShape)
            .clickable(enabled = !isBusy, onClick = onClick),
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

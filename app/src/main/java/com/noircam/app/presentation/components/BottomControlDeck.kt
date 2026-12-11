package com.noircam.app.presentation.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.util.Size
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cameraswitch
import androidx.compose.material.icons.outlined.CenterFocusWeak
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.noircam.app.domain.model.CameraFilter
import com.noircam.app.domain.model.CameraUiState
import com.noircam.app.domain.model.CaptureMode
import com.noircam.app.domain.model.FeatureKey
import com.noircam.app.domain.model.WhiteBalancePreset
import com.noircam.app.presentation.theme.NoirPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun BottomControlDeck(
    state: CameraUiState,
    onSelectMode: (CaptureMode) -> Unit,
    onSelectUltraWide05x: () -> Unit,
    onSelectZoom: (Float) -> Unit,
    onSelectFilter: (CameraFilter) -> Unit,
    onExposureChanged: (Int) -> Unit,
    onSelectWhiteBalance: (WhiteBalancePreset) -> Unit,
    onManualFocusChanged: (Float) -> Unit,
    onFocusBlurChanged: (Float) -> Unit,
    onShutterPressed: () -> Unit,
    onTogglePauseRecording: () -> Unit,
    onSwitchCamera: () -> Unit,
    onOpenGallery: () -> Unit,
    modifier: Modifier = Modifier
) {
    val report = state.capabilityReport
    val spec = report.spec
    val proUnlocked = report.isUnlocked(FeatureKey.PRO_MANUAL_CONTROL)
    val ultraWideUnlocked = report.isUnlocked(FeatureKey.ULTRAWIDE_0_5X)

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (!state.isFrontCamera) {
            FlagshipZoomBar(
                isUltraWideActive = state.isUltraWideActive,
                ultraWideUnlocked = ultraWideUnlocked,
                currentZoom = state.zoomRatio,
                maxZoom = spec.maxZoomRatio,
                onSelectUltraWide = onSelectUltraWide05x,
                onSelectZoom = onSelectZoom
            )
            Spacer(modifier = Modifier.height(12.dp))
        }

        if (state.showFilterStrip && state.captureMode != CaptureMode.VIDEO) {
            FilterStripBar(
                selectedFilter = state.selectedFilter,
                onSelectFilter = onSelectFilter
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(NoirPalette.DeckBackground)
                .navigationBarsPadding()
                .padding(top = 12.dp, bottom = 20.dp, start = 20.dp, end = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (state.captureMode == CaptureMode.FOCUS) {
                FocusModeControlBar(
                    hasHardwareManualFocus = spec.hasHardwareManualFocus,
                    manualFocusRatio = state.manualFocusRatio,
                    focusBlurIntensity = state.focusBlurIntensity,
                    onManualFocusChanged = onManualFocusChanged,
                    onFocusBlurChanged = onFocusBlurChanged
                )
            }

            if (state.captureMode == CaptureMode.PRO) {
                ProModeControlBar(
                    exposureIndex = state.exposureIndex,
                    exposureRange = spec.exposureRange,
                    exposureStep = spec.exposureStep,
                    selectedWhiteBalance = state.whiteBalance,
                    onExposureChanged = onExposureChanged,
                    onSelectWhiteBalance = onSelectWhiteBalance
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CaptureMode.entries.forEach { mode ->
                    val isSelected = state.captureMode == mode
                    val isLocked = mode == CaptureMode.PRO && !proUnlocked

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

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (state.isRecording) {
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .clip(CircleShape)
                            .background(NoirPalette.SurfaceCard)
                            .border(1.dp, NoirPalette.BorderHairline, CircleShape)
                            .clickable(onClick = onTogglePauseRecording),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (state.isRecordingPaused) Icons.Outlined.PlayArrow else Icons.Outlined.Pause,
                            contentDescription = if (state.isRecordingPaused) "Lanjutkan" else "Jeda",
                            tint = NoirPalette.TextPrimary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                } else {
                    GalleryThumbnailButton(
                        lastCapturedUri = state.lastCapturedUri,
                        onClick = onOpenGallery
                    )
                }

                FlagshipShutterButton(
                    isVideoMode = state.captureMode == CaptureMode.VIDEO,
                    isRecording = state.isRecording,
                    isLiveCapturing = state.isCapturingLivePhoto,
                    isBusy = state.isCapturingPhoto,
                    onClick = onShutterPressed
                )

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
private fun GalleryThumbnailButton(
    lastCapturedUri: Uri?,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    var thumbBitmap by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(lastCapturedUri) {
        if (lastCapturedUri == null) {
            thumbBitmap = null
            return@LaunchedEffect
        }
        thumbBitmap = withContext(Dispatchers.IO) {
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    context.contentResolver.loadThumbnail(lastCapturedUri, Size(128, 128), null)
                } else {
                    context.contentResolver.openInputStream(lastCapturedUri)?.use { stream ->
                        val opts = BitmapFactory.Options().apply { inSampleSize = 8 }
                        BitmapFactory.decodeStream(stream, null, opts)
                    }
                }
            }.getOrNull()
        }
    }

    Box(
        modifier = Modifier
            .size(50.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(NoirPalette.SurfaceCard)
            .border(1.dp, NoirPalette.BorderHairline, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        val bmp = thumbBitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "Foto Terakhir",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = Icons.Outlined.PhotoLibrary,
                contentDescription = "Galeri",
                tint = NoirPalette.TextPrimary,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun FocusModeControlBar(
    hasHardwareManualFocus: Boolean,
    manualFocusRatio: Float,
    focusBlurIntensity: Float,
    onManualFocusChanged: (Float) -> Unit,
    onFocusBlurChanged: (Float) -> Unit
) {
    val value = if (hasHardwareManualFocus) manualFocusRatio else focusBlurIntensity
    val label = if (hasHardwareManualFocus) {
        if (manualFocusRatio <= 0.02f) "Auto" else String.format(Locale.US, "%.0f%%", manualFocusRatio * 100f)
    } else {
        String.format(Locale.US, "Fokus %.0f%%", focusBlurIntensity * 100f)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Outlined.CenterFocusWeak,
            contentDescription = "Fokus",
            tint = NoirPalette.CameraAccent,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = NoirPalette.CameraAccent,
            modifier = Modifier.width(66.dp)
        )
        Slider(
            value = value,
            onValueChange = {
                if (hasHardwareManualFocus) onManualFocusChanged(it) else onFocusBlurChanged(it)
            },
            valueRange = 0f..1f,
            colors = SliderDefaults.colors(
                thumbColor = NoirPalette.CameraAccent,
                activeTrackColor = NoirPalette.CameraAccent,
                inactiveTrackColor = NoirPalette.BorderHairline
            ),
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun ProModeControlBar(
    exposureIndex: Int,
    exposureRange: IntRange,
    exposureStep: Float,
    selectedWhiteBalance: WhiteBalancePreset,
    onExposureChanged: (Int) -> Unit,
    onSelectWhiteBalance: (WhiteBalancePreset) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
    ) {
        if (exposureRange.first != exposureRange.last) {
            val evValue = exposureIndex * exposureStep
            Row(
                modifier = Modifier.fillMaxWidth(),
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
                    value = exposureIndex.toFloat(),
                    onValueChange = { onExposureChanged(it.roundToInt()) },
                    valueRange = exposureRange.first.toFloat()..exposureRange.last.toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = NoirPalette.CameraAccent,
                        activeTrackColor = NoirPalette.CameraAccent,
                        inactiveTrackColor = NoirPalette.BorderHairline
                    ),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            WhiteBalancePreset.entries.forEach { wb ->
                val selected = wb == selectedWhiteBalance
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (selected) NoirPalette.CameraAccent else NoirPalette.SurfaceCard)
                        .clickable { onSelectWhiteBalance(wb) }
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = wb.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) NoirPalette.Background else NoirPalette.TextSecondary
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
        ZoomCircleChip(
            label = "0.5",
            isSelected = isUltraWideActive && ultraWideUnlocked,
            isLocked = !ultraWideUnlocked,
            onClick = onSelectUltraWide
        )

        ZoomCircleChip(
            label = "1.0",
            isSelected = !isUltraWideActive && abs(currentZoom - 1.0f) < 0.35f,
            isLocked = false,
            onClick = { onSelectZoom(1.0f) }
        )

        val supports2x = maxZoom >= 1.9f
        ZoomCircleChip(
            label = "2.0",
            isSelected = !isUltraWideActive && abs(currentZoom - 2.0f) < 0.5f && supports2x,
            isLocked = !supports2x,
            onClick = { onSelectZoom(2.0f) }
        )

        if (maxZoom >= 5.0f) {
            ZoomCircleChip(
                label = "5.0",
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
    val size = if (isSelected) 40.dp else 36.dp
    val bg = if (isSelected) NoirPalette.SurfaceCard else Color.Transparent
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
                    contentDescription = "Terkunci",
                    tint = NoirPalette.LockedText,
                    modifier = Modifier.size(9.dp)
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

package com.noircam.app.presentation.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.util.Size
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.noircam.app.domain.model.CameraFilter
import com.noircam.app.domain.model.CameraUiState
import com.noircam.app.domain.model.CaptureMode
import com.noircam.app.domain.model.TIME_LAPSE_SPEEDS
import com.noircam.app.domain.model.isVideoUiMode
import com.noircam.app.domain.model.DeviceCapabilityReport
import com.noircam.app.domain.model.FeatureKey
import com.noircam.app.domain.model.WhiteBalancePreset
import com.noircam.app.domain.model.supportsMode
import com.noircam.app.presentation.theme.NoirPalette
import com.noircam.app.presentation.theme.NoirType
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
    onSelectTimeLapseSpeed: (Int) -> Unit,
    onSelectSlowMoFps: (Int) -> Unit,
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
    val ultraWideUnlocked = report.isUnlocked(FeatureKey.ULTRAWIDE_0_5X)
    val controlsLocked = state.isRecording || state.isCapturingLivePhoto

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(NoirPalette.ScrimBottom)
            .navigationBarsPadding()
            .padding(top = 28.dp, bottom = 16.dp),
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
            Spacer(modifier = Modifier.height(14.dp))
        }

        androidx.compose.animation.AnimatedVisibility(
            visible = state.captureMode == CaptureMode.TIMELAPSE && !state.isRecording,
            enter = androidx.compose.animation.fadeIn(tween(220)) + androidx.compose.animation.expandVertically(tween(260)),
            exit = androidx.compose.animation.fadeOut(tween(160)) + androidx.compose.animation.shrinkVertically(tween(200))
        ) {
            Column {
            ModeOptionChips(
                options = TIME_LAPSE_SPEEDS,
                selected = state.timeLapseSpeed,
                label = { "${it}x" },
                onSelect = onSelectTimeLapseSpeed
            )
            Spacer(modifier = Modifier.height(10.dp))
            }
        }

        androidx.compose.animation.AnimatedVisibility(
            visible = state.captureMode == CaptureMode.SLOMO && !state.isRecording,
            enter = androidx.compose.animation.fadeIn(tween(220)) + androidx.compose.animation.expandVertically(tween(260)),
            exit = androidx.compose.animation.fadeOut(tween(160)) + androidx.compose.animation.shrinkVertically(tween(200))
        ) {
            Column {
            ModeOptionChips(
                options = spec.slowMoFpsOptions,
                selected = state.slowMoFps,
                label = { "$it fps" },
                onSelect = onSelectSlowMoFps
            )
            Spacer(modifier = Modifier.height(10.dp))
            }
        }

        androidx.compose.animation.AnimatedVisibility(
            visible = state.showFilterStrip && !state.captureMode.isVideoUiMode,
            enter = androidx.compose.animation.fadeIn(tween(220)) + androidx.compose.animation.expandVertically(tween(260)),
            exit = androidx.compose.animation.fadeOut(tween(160)) + androidx.compose.animation.shrinkVertically(tween(200))
        ) {
            Column {
                FilterStripBar(
                    selectedFilter = state.selectedFilter,
                    onSelectFilter = onSelectFilter
                )
                Spacer(modifier = Modifier.height(10.dp))
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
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
        }

        ModeCarousel(
            selected = state.captureMode,
            report = report,
            enabled = !controlsLocked,
            onSelectMode = onSelectMode
        )

        Spacer(modifier = Modifier.height(18.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 28.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            if (state.isRecording) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .pressable(onClick = onTogglePauseRecording)
                        .glass(CircleShape),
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
                isVideoMode = state.captureMode.isVideoUiMode,
                isRecording = state.isRecording,
                isLiveCapturing = state.isCapturingLivePhoto,
                isBusy = state.isCapturingPhoto,
                onClick = onShutterPressed
            )

            SwitchCameraButton(
                enabled = !controlsLocked,
                onClick = onSwitchCamera
            )
        }
    }
}

@Composable
private fun ModeCarousel(
    selected: CaptureMode,
    report: DeviceCapabilityReport,
    enabled: Boolean,
    onSelectMode: (CaptureMode) -> Unit
) {
    val modes = CaptureMode.entries.filter { report.supportsMode(it) }
    val listState = rememberLazyListState()

    LaunchedEffect(selected, modes.size) {
        val index = modes.indexOf(selected).coerceAtLeast(0)
        val info = listState.layoutInfo
        val viewport = info.viewportEndOffset - info.viewportStartOffset
        val item = info.visibleItemsInfo.firstOrNull { it.index == index }
        val itemSize = item?.size ?: 150
        listState.animateScrollToItem(index, -(viewport / 2 - itemSize / 2))
    }

    LazyRow(
        state = listState,
        modifier = Modifier.fillMaxWidth(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 140.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items(modes) { mode ->
            val isSelected = selected == mode
            val isLocked = false
            val bg by animateColorAsState(
                targetValue = if (isSelected) NoirPalette.CameraAccentSoft else Color.Transparent,
                animationSpec = tween(200),
                label = "modeBg"
            )
            val fg by animateColorAsState(
                targetValue = when {
                    isLocked -> NoirPalette.LockedText
                    isSelected -> NoirPalette.CameraAccent
                    else -> NoirPalette.TextSecondary
                },
                animationSpec = tween(200),
                label = "modeFg"
            )

            Row(
                modifier = Modifier
                    .pressable(onClick = { onSelectMode(mode) }, enabled = enabled, scaleDown = 0.94f)
                    .clip(PillShape)
                    .background(bg, PillShape)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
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
                    text = mode.label.uppercase(Locale.getDefault()),
                    style = NoirType.MonoLabel,
                    color = fg
                )
            }
        }
    }
}

@Composable
private fun SwitchCameraButton(
    enabled: Boolean,
    onClick: () -> Unit
) {
    var turns by remember { mutableFloatStateOf(0f) }
    val rotation by animateFloatAsState(
        targetValue = turns,
        animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessLow),
        label = "switchRotation"
    )

    Box(
        modifier = Modifier
            .size(52.dp)
            .pressable(
                onClick = {
                    turns += 180f
                    onClick()
                },
                enabled = enabled
            )
            .glass(CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Outlined.Cameraswitch,
            contentDescription = "Ganti Kamera",
            tint = if (enabled) NoirPalette.TextPrimary else NoirPalette.LockedText,
            modifier = Modifier
                .size(24.dp)
                .rotate(rotation)
        )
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
                    context.contentResolver.loadThumbnail(lastCapturedUri, Size(160, 160), null)
                } else {
                    context.contentResolver.openInputStream(lastCapturedUri)?.use { stream ->
                        val opts = BitmapFactory.Options().apply { inSampleSize = 8 }
                        BitmapFactory.decodeStream(stream, null, opts)
                    }
                }
            }.getOrNull()
        }
    }

    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = Modifier
            .size(52.dp)
            .pressable(onClick = onClick)
            .clip(shape)
            .background(NoirPalette.SurfaceCard)
            .border(1.2.dp, NoirPalette.LiquidEdge, shape),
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
        if (manualFocusRatio <= 0.02f) "AUTO" else String.format(Locale.US, "%.0f%%", manualFocusRatio * 100f)
    } else {
        String.format(Locale.US, "%.0f%%", focusBlurIntensity * 100f)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp)
            .glass(PillShape)
            .padding(start = 14.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Outlined.CenterFocusWeak,
            contentDescription = "Fokus",
            tint = NoirPalette.CameraAccent,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = label,
            style = NoirType.MonoLabel,
            color = NoirPalette.CameraAccent,
            modifier = Modifier.width(48.dp)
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
            .padding(bottom = 10.dp)
    ) {
        if (exposureRange.first != exposureRange.last) {
            val evValue = exposureIndex * exposureStep
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .glass(PillShape)
                    .padding(start = 14.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.WbSunny,
                    contentDescription = "Exposure",
                    tint = NoirPalette.CameraAccent,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = String.format(Locale.US, "%+.1f EV", evValue),
                    style = NoirType.MonoLabel,
                    color = NoirPalette.CameraAccent,
                    modifier = Modifier.width(64.dp)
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
            Spacer(modifier = Modifier.height(8.dp))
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
                        .pressable(onClick = { onSelectWhiteBalance(wb) }, scaleDown = 0.94f)
                        .clip(PillShape)
                        .background(if (selected) NoirPalette.CameraAccent else NoirPalette.LiquidTint, PillShape)
                        .background(if (selected) Brush.linearGradient(listOf(Color.Transparent, Color.Transparent)) else NoirPalette.LiquidFill, PillShape)
                        .border(1.dp, if (selected) Brush.linearGradient(listOf(Color.Transparent, Color.Transparent)) else NoirPalette.LiquidEdge, PillShape)
                        .padding(horizontal = 14.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = wb.label,
                        style = MaterialTheme.typography.labelMedium,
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
    val supports2x = maxZoom >= 1.9f
    val ultraSelected = isUltraWideActive && ultraWideUnlocked
    val oneSelected = !isUltraWideActive && abs(currentZoom - 1.0f) < 0.35f
    val twoSelected = !isUltraWideActive && abs(currentZoom - 2.0f) < 0.5f && supports2x
    val fiveSelected = maxZoom >= 5.0f && !isUltraWideActive && currentZoom >= 4.5f
    val anySelected = ultraSelected || oneSelected || twoSelected || fiveSelected

    Row(
        modifier = Modifier
            .glass(PillShape)
            .padding(horizontal = 6.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (ultraWideUnlocked) {
            ZoomCircleChip(
                label = "0.5",
                isSelected = ultraSelected,
                isLocked = false,
                onClick = onSelectUltraWide
            )
        }

        ZoomCircleChip(
            label = "1",
            isSelected = oneSelected,
            isLocked = false,
            onClick = { onSelectZoom(1.0f) }
        )

        if (supports2x) {
            ZoomCircleChip(
                label = "2",
                isSelected = twoSelected,
                isLocked = false,
                onClick = { onSelectZoom(2.0f) }
            )
        }

        if (maxZoom >= 5.0f) {
            ZoomCircleChip(
                label = "5",
                isSelected = fiveSelected,
                isLocked = false,
                onClick = { onSelectZoom(5.0f) }
            )
        }

        if (!anySelected) {
            Box(
                modifier = Modifier
                    .height(38.dp)
                    .clip(PillShape)
                    .background(NoirPalette.SurfaceRaised, PillShape)
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = String.format(Locale.US, "%.1fx", currentZoom),
                    style = NoirType.MonoLabel,
                    color = NoirPalette.CameraAccent
                )
            }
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
    val size by animateDpAsState(
        targetValue = if (isSelected) 42.dp else 36.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "zoomChipSize"
    )
    val bg by animateColorAsState(
        targetValue = if (isSelected) NoirPalette.SurfaceRaised else Color.Transparent,
        label = "zoomChipBg"
    )
    val textColor = when {
        isLocked -> NoirPalette.LockedText
        isSelected -> NoirPalette.CameraAccent
        else -> NoirPalette.TextPrimary
    }

    Box(
        modifier = Modifier
            .size(size)
            .pressable(onClick = onClick, scaleDown = 0.9f)
            .clip(CircleShape)
            .background(bg, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (isLocked) {
            Icon(
                imageVector = Icons.Outlined.Lock,
                contentDescription = "Terkunci",
                tint = NoirPalette.LockedText,
                modifier = Modifier.size(13.dp)
            )
        } else {
            Text(
                text = if (isSelected) "${label}x" else label,
                style = NoirType.MonoLabel,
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
            isRecording -> 30.dp
            isLiveCapturing -> 56.dp
            isBusy -> 54.dp
            else -> 64.dp
        },
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "shutterInnerSize"
    )
    val innerRadius by animateDpAsState(
        targetValue = if (isRecording) 9.dp else 32.dp,
        label = "shutterInnerRadius"
    )

    val pulse = rememberInfiniteTransition(label = "shutterPulse")
    val glowAlpha by pulse.animateFloat(
        initialValue = 0.15f,
        targetValue = 0.55f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "shutterGlow"
    )

    val ringColor = when {
        isRecording -> NoirPalette.RecordRed
        isLiveCapturing -> NoirPalette.CameraAccent
        else -> NoirPalette.TextPrimary
    }
    val innerColor = when {
        isVideoMode -> NoirPalette.RecordRed
        isLiveCapturing -> NoirPalette.CameraAccent
        else -> NoirPalette.TextPrimary
    }
    val glow = if (isRecording || isLiveCapturing) glowAlpha else 0f

    Box(
        modifier = Modifier
            .size(86.dp)
            .semantics {
                role = Role.Button
                contentDescription = when {
                    isRecording -> "Hentikan rekaman"
                    isVideoMode -> "Mulai rekam video"
                    else -> "Ambil foto"
                }
            }
            .pressable(onClick = onClick, enabled = !isBusy && !isLiveCapturing, scaleDown = 0.9f),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(86.dp)
                .clip(CircleShape)
                .background(ringColor.copy(alpha = glow), CircleShape)
        )
        Box(
            modifier = Modifier
                .size(78.dp)
                .border(3.dp, ringColor, CircleShape)
        )
        Box(
            modifier = Modifier
                .size(innerSize)
                .clip(RoundedCornerShape(innerRadius))
                .background(innerColor)
        )
    }
}


@Composable
private fun ModeOptionChips(
    options: List<Int>,
    selected: Int,
    label: (Int) -> String,
    onSelect: (Int) -> Unit
) {
    Row(
        modifier = Modifier.padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEach { option ->
            val active = option == selected
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (active) NoirPalette.CameraAccent else NoirPalette.LiquidTint)
                    .background(if (active) Brush.linearGradient(listOf(Color.Transparent, Color.Transparent)) else NoirPalette.LiquidFill)
                    .border(1.dp, if (active) Brush.linearGradient(listOf(Color.Transparent, Color.Transparent)) else NoirPalette.LiquidEdge, RoundedCornerShape(50))
                    .clickable { onSelect(option) }
                    .padding(horizontal = 14.dp, vertical = 7.dp)
            ) {
                Text(
                    text = label(option),
                    color = if (active) NoirPalette.Background else NoirPalette.TextPrimary,
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

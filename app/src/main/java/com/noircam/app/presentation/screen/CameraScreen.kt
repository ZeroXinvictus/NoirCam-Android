package com.noircam.app.presentation.screen

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.OrientationEventListener
import android.view.Surface
import android.provider.MediaStore
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.noircam.app.data.camera.CameraController
import com.noircam.app.data.capability.HardwareCapabilityEngine
import com.noircam.app.data.sensor.HorizonSensorMonitor
import com.noircam.app.domain.model.AspectRatioOption
import com.noircam.app.domain.model.CaptureMode
import com.noircam.app.domain.model.FeatureKey
import com.noircam.app.domain.model.UltraWideSupportType
import com.noircam.app.domain.model.isVideoUiMode
import com.noircam.app.presentation.components.AeAfLockBadge
import com.noircam.app.presentation.components.BottomControlDeck
import com.noircam.app.presentation.components.FeatureControlSheet
import com.noircam.app.presentation.components.FocusReticleOverlay
import com.noircam.app.presentation.components.HardwareInspectorSheet
import com.noircam.app.presentation.components.HorizonStabilizerOverlay
import com.noircam.app.presentation.components.LiveCaptureIndicatorBadge
import com.noircam.app.presentation.components.LiveFilterPreviewWash
import com.noircam.app.presentation.components.ProHudStrip
import com.noircam.app.presentation.components.RecordingTimerBadge
import com.noircam.app.presentation.components.RuleOfThirdsGridOverlay
import com.noircam.app.presentation.components.ShutterFlashOverlay
import com.noircam.app.presentation.components.StatusBannerOverlay
import com.noircam.app.presentation.components.TimerCountdownOverlay
import com.noircam.app.presentation.components.TopControlBar
import com.noircam.app.presentation.theme.NoirPalette
import com.noircam.app.presentation.viewmodel.CameraViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.withContext

@Composable
fun CameraScreen(
    volumeShutterEvents: SharedFlow<Unit>,
    viewModel: CameraViewModel = viewModel()
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FIT_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    val controller = remember {
        CameraController(
            context = context,
            capabilityEngine = HardwareCapabilityEngine(context)
        )
    }

    var cameraReady by remember { mutableStateOf(false) }

    var freeStorageText by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        while (true) {
            freeStorageText = withContext(Dispatchers.IO) {
                runCatching {
                    val stat = android.os.StatFs(android.os.Environment.getExternalStorageDirectory().path)
                    String.format(java.util.Locale.US, "%.1f GB", stat.availableBytes / 1_073_741_824.0)
                }.getOrDefault("")
            }
            kotlinx.coroutines.delay(10_000)
        }
    }

    val hudSpec = uiState.capabilityReport.spec
    val hudItems = buildList {
        if (uiState.captureMode.isVideoUiMode) {
            add("${uiState.selectedResolution.label} ${uiState.selectedFrameRate.fps}")
        } else {
            hudSpec.megapixels.substringBefore(" (").takeIf { it != "N/A" }?.let { add(it) }
            add(uiState.aspectRatio.label)
        }
        hudSpec.aperture.takeIf { it != "N/A" }?.let { add(it) }
        hudSpec.focalLength.takeIf { it != "N/A" }?.let { add(it) }
        if (freeStorageText.isNotEmpty()) add(freeStorageText)
    }

    BackHandler(enabled = uiState.showFilterStrip && !uiState.showFeatureSheet && !uiState.showInspectorSheet) {
        viewModel.toggleFilterStrip()
    }

    DisposableEffect(previewView) {
        previewView.keepScreenOn = true
        onDispose { previewView.keepScreenOn = false }
    }

    LaunchedEffect(Unit) {
        val latest = withContext(Dispatchers.IO) { queryLatestGalleryImageUri(context) }
        if (latest != null && viewModel.uiState.value.lastCapturedUri == null) {
            viewModel.onMediaSaved(latest, isVideo = false)
        }
    }

    var pendingScreenMic by remember { mutableStateOf(true) }
    val projectionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == android.app.Activity.RESULT_OK && data != null) {
            com.noircam.app.data.screenrec.ScreenRecordService.start(
                context,
                result.resultCode,
                data,
                pendingScreenMic
            )
            (context as? android.app.Activity)?.moveTaskToBack(true)
        } else {
            viewModel.showBanner("Izin rekam layar ditolak.")
        }
    }

    fun startScreenRecord(mic: Boolean) {
        viewModel.setFeatureSheetVisible(false)
        if (com.noircam.app.data.screenrec.ScreenRecordService.running) {
            com.noircam.app.data.screenrec.ScreenRecordService.stop(context)
            return
        }
        if (!android.provider.Settings.canDrawOverlays(context)) {
            viewModel.showBanner("Izinkan 'Tampil di atas aplikasi lain' lalu coba lagi.")
            runCatching {
                context.startActivity(
                    android.content.Intent(
                        android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        android.net.Uri.parse("package:${context.packageName}")
                    )
                )
            }
            return
        }
        pendingScreenMic = mic
        val manager = context.getSystemService(android.content.Context.MEDIA_PROJECTION_SERVICE)
            as android.media.projection.MediaProjectionManager
        runCatching { projectionLauncher.launch(manager.createScreenCaptureIntent()) }
            .onFailure { viewModel.showBanner("Perangkat tidak mendukung rekam layar.") }
    }

    val fillLight = uiState.isFrontCamera &&
        !uiState.capabilityReport.isUnlocked(FeatureKey.FLASH_UNIT) &&
        uiState.flashOption == com.noircam.app.domain.model.FlashOption.ON &&
        !uiState.captureMode.isVideoUiMode

    val flashScope = rememberCoroutineScope()
    DisposableEffect(fillLight) {
        val window = (context as? android.app.Activity)?.window
        if (window != null && fillLight) {
            val lp = window.attributes
            lp.screenBrightness = 1f
            window.attributes = lp
        }
        onDispose {
            if (window != null) {
                val lp = window.attributes
                lp.screenBrightness = android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                window.attributes = lp
            }
        }
    }
    var screenFlashOn by remember { mutableStateOf(false) }

    fun setScreenBrightness(full: Boolean) {
        val window = (context as? android.app.Activity)?.window ?: return
        val lp = window.attributes
        lp.screenBrightness = if (full) 1f else android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        window.attributes = lp
    }

    fun previewIsDark(): Boolean {
        val bmp = runCatching { previewView.bitmap }.getOrNull() ?: return true
        var sum = 0L
        var count = 0
        val stepX = maxOf(1, bmp.width / 24)
        val stepY = maxOf(1, bmp.height / 24)
        var y = 0
        while (y < bmp.height) {
            var x = 0
            while (x < bmp.width) {
                val c = bmp.getPixel(x, y)
                sum += (77 * ((c shr 16) and 0xFF) + 150 * ((c shr 8) and 0xFF) + 29 * (c and 0xFF)) shr 8
                count++
                x += stepX
            }
            y += stepY
        }
        bmp.recycle()
        return count == 0 || sum / count < 70
    }

    fun shootWithScreenFlash(shoot: () -> Unit) {
        val current = viewModel.uiState.value
        val frontNoHardwareFlash = current.isFrontCamera &&
            !current.capabilityReport.isUnlocked(FeatureKey.FLASH_UNIT)
        val wantsFlash = when (current.flashOption) {
            com.noircam.app.domain.model.FlashOption.ON -> true
            com.noircam.app.domain.model.FlashOption.AUTO -> previewIsDark()
            else -> false
        }
        if (!frontNoHardwareFlash || !wantsFlash || current.captureMode.isVideoUiMode || fillLight) {
            shoot()
            return
        }
        screenFlashOn = true
        setScreenBrightness(true)
        flashScope.launch {
            delay(380)
            shoot()
            delay(450)
            screenFlashOn = false
            setScreenBrightness(false)
        }
    }

    fun executeCaptureAction() {
        val current = viewModel.uiState.value
        if (current.shutterSoundEnabled) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        when {
            current.captureMode == CaptureMode.TIMELAPSE -> {
                controller.toggleTimelapse(
                    previewView = previewView,
                    speed = current.timeLapseSpeed,
                    onStarted = viewModel::onRecordingStarted,
                    onTick = viewModel::onRecordingTick,
                    onFinalized = { uri, err ->
                        if (err != null) {
                            viewModel.onRecordingStoppedWithError(err)
                        } else {
                            viewModel.onMediaSaved(uri, isVideo = true)
                        }
                    }
                )
            }

            current.captureMode.isVideoUiMode -> {
                controller.toggleVideoRecording(
                    onRecordingStarted = viewModel::onRecordingStarted,
                    onDurationTick = viewModel::onRecordingTick,
                    onRecordingFinalized = { uri, err ->
                        if (err != null) {
                            viewModel.onRecordingStoppedWithError(err)
                        } else {
                            viewModel.onMediaSaved(uri, isVideo = true)
                        }
                    }
                )
            }

            (current.captureMode == CaptureMode.PHOTO || current.captureMode == CaptureMode.AI_PHOTO) &&
                current.livePhotoEnabled &&
                current.capabilityReport.isUnlocked(FeatureKey.LIVE_PHOTO) -> {
                if (current.isCapturingLivePhoto) return
                viewModel.setCapturingLivePhoto(true)
                controller.captureLivePhoto(
                    state = current,
                    onStillCapturedFlash = { },
                    onSaved = { uri -> viewModel.onMediaSaved(uri, isVideo = false, isLivePhoto = true) },
                    onError = { err ->
                        viewModel.setCapturingLivePhoto(false)
                        viewModel.showBanner(err)
                    }
                )
            }

            else -> {
                if (current.isCapturingPhoto) return
                viewModel.setCapturingPhoto(true)
                viewModel.triggerShutterFlash()
                controller.capturePhoto(
                    state = current,
                    onShutterReleased = { viewModel.setCapturingPhoto(false) },
                    onSaved = { uri -> viewModel.onMediaSaved(uri, isVideo = false) },
                    onError = { err ->
                        viewModel.setCapturingPhoto(false)
                        viewModel.showBanner(err)
                    }
                )
            }
        }
    }

    fun triggerShutterWithTimer() {
        if (uiState.timerCountdownSec > 0) {
            viewModel.cancelTimerCountdown()
            return
        }
        if (uiState.captureMode.isVideoUiMode) {
            executeCaptureAction()
        } else {
            viewModel.startTimerCountdown { shootWithScreenFlash { executeCaptureAction() } }
        }
    }

    LaunchedEffect(volumeShutterEvents) {
        volumeShutterEvents.collect {
            triggerShutterWithTimer()
        }
    }

    DisposableEffect(Unit) {
        controller.initialize(
            onReady = { cameraReady = true },
            onError = { err -> viewModel.showBanner(err) }
        )
        onDispose {
            controller.release()
        }
    }

    DisposableEffect(context) {
        val listener = object : OrientationEventListener(context) {
            override fun onOrientationChanged(orientation: Int) {
                if (orientation == ORIENTATION_UNKNOWN) return
                val rotation = when {
                    orientation >= 315 || orientation < 45 -> Surface.ROTATION_0
                    orientation < 135 -> Surface.ROTATION_270
                    orientation < 225 -> Surface.ROTATION_180
                    else -> Surface.ROTATION_90
                }
                controller.setCaptureRotation(rotation)
            }
        }
        listener.enable()
        onDispose { listener.disable() }
    }

    DisposableEffect(uiState.horizonLevelEnabled) {
        val monitor = HorizonSensorMonitor(context) { roll, aligned ->
            viewModel.onHorizonUpdated(roll, aligned)
        }
        if (uiState.horizonLevelEnabled) {
            monitor.start()
        }
        onDispose {
            monitor.stop()
        }
    }

    val useDedicatedUltraWideKey = uiState.isUltraWideActive &&
        uiState.capabilityReport.spec.ultraWideSupportType == UltraWideSupportType.DEDICATED_CAMERA_ID

    LaunchedEffect(
        cameraReady,
        uiState.isFrontCamera,
        useDedicatedUltraWideKey,
        uiState.captureMode,
        uiState.selectedResolution,
        uiState.selectedFrameRate,
        uiState.aspectRatio,
        uiState.stabilizationEnabled,
        uiState.livePhotoEnabled,
        uiState.hdrEnabled,
        uiState.highQualityPhoto,
        uiState.slowMoFps,
        uiState.videoBitrate,
        uiState.recordAudio
    ) {
        if (!cameraReady) return@LaunchedEffect
        controller.bindCamera(
            lifecycleOwner = lifecycleOwner,
            previewView = previewView,
            state = uiState,
            onCapabilitiesProbed = { report -> viewModel.onCapabilitiesProbed(report) },
            onError = { err -> viewModel.showBanner(err) }
        )
        controller.updateFlashMode(
            option = uiState.flashOption,
            flashUnlocked = uiState.capabilityReport.isUnlocked(FeatureKey.FLASH_UNIT),
            isVideoMode = uiState.captureMode.isVideoUiMode
        )
    }

    LaunchedEffect(uiState.shutterSoundEnabled) {
        controller.soundEnabled = uiState.shutterSoundEnabled
    }

    LaunchedEffect(uiState.flashOption) {
        controller.updateFlashMode(
            option = uiState.flashOption,
            flashUnlocked = uiState.capabilityReport.isUnlocked(FeatureKey.FLASH_UNIT),
            isVideoMode = uiState.captureMode.isVideoUiMode
        )
    }

    LaunchedEffect(uiState.zoomRatio) {
        if (!useDedicatedUltraWideKey) {
            controller.applyZoom(uiState.zoomRatio)
        }
    }

    LaunchedEffect(uiState.exposureIndex) {
        controller.applyExposure(uiState.exposureIndex)
    }

    LaunchedEffect(uiState.whiteBalance) {
        controller.applyWhiteBalance(uiState.whiteBalance)
    }

    LaunchedEffect(uiState.manualFocusRatio, uiState.captureMode) {
        val spec = uiState.capabilityReport.spec
        if (uiState.captureMode == CaptureMode.FOCUS && spec.hasHardwareManualFocus) {
            controller.applyManualFocus(uiState.manualFocusRatio, spec.minFocusDistance)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NoirPalette.Background)
    ) {
        val previewAspect = if (
            !uiState.captureMode.isVideoUiMode && uiState.aspectRatio == AspectRatioOption.RATIO_4_3
        ) {
            3f / 4f
        } else {
            9f / 16f
        }

        val fillSpec = androidx.compose.animation.core.spring<androidx.compose.ui.unit.Dp>(
            dampingRatio = 0.82f,
            stiffness = 260f
        )
        val fillPadH by androidx.compose.animation.core.animateDpAsState(
            targetValue = if (fillLight) 56.dp else 0.dp,
            animationSpec = fillSpec,
            label = "fillPadH"
        )
        val fillPadV by androidx.compose.animation.core.animateDpAsState(
            targetValue = if (fillLight) 24.dp else 0.dp,
            animationSpec = fillSpec,
            label = "fillPadV"
        )
        val fillRadius by androidx.compose.animation.core.animateDpAsState(
            targetValue = if (fillLight) 110.dp else 0.dp,
            animationSpec = fillSpec,
            label = "fillRadius"
        )
        val fillAlpha by androidx.compose.animation.core.animateFloatAsState(
            targetValue = if (fillLight) 1f else 0f,
            animationSpec = androidx.compose.animation.core.tween(380),
            label = "fillAlpha"
        )
        if (fillAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 60.dp)
                    .fillMaxWidth()
                    .aspectRatio(previewAspect)
                    .background(Color(0xFFFFF4E0).copy(alpha = fillAlpha))
            )
        }

        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 60.dp)
                .fillMaxWidth()
                .aspectRatio(previewAspect)
                .padding(horizontal = fillPadH, vertical = fillPadV)
                .clip(RoundedCornerShape(fillRadius))
        ) {
            AndroidView(
                factory = { previewView },
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTransformGestures { _, _, zoomChange, _ ->
                            if (zoomChange != 1f) {
                                viewModel.updateZoomPinch(uiState.zoomRatio * zoomChange)
                            }
                        }
                    }
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = { offset ->
                                if (uiState.isAeAfLocked) {
                                    controller.unlockFocusAndMetering()
                                    viewModel.clearFocusLock()
                                }
                                controller.tapToFocus(previewView, offset.x, offset.y, lockFocus = false)
                                viewModel.onFocusTapped(offset.x, offset.y, lock = false)
                            },
                            onLongPress = { offset ->
                                controller.tapToFocus(previewView, offset.x, offset.y, lockFocus = true)
                                viewModel.onFocusTapped(offset.x, offset.y, lock = true)
                            }
                        )
                    }
            )

            if (!uiState.captureMode.isVideoUiMode) {
                LiveFilterPreviewWash(filter = uiState.selectedFilter)
            }

            if (uiState.gridEnabled) {
                RuleOfThirdsGridOverlay()
            }

            if (uiState.horizonLevelEnabled && uiState.capabilityReport.isUnlocked(FeatureKey.GYRO_HORIZON)) {
                HorizonStabilizerOverlay(
                    rollDegrees = uiState.rollDegrees,
                    isAligned = uiState.isLevelAligned
                )
            }

            FocusReticleOverlay(focusPoint = uiState.focusPoint)
        }

        TimerCountdownOverlay(seconds = uiState.timerCountdownSec)

        ShutterFlashOverlay(flashTick = uiState.shutterFlashTick)

        if (screenFlashOn) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFFFFF4E0))
            )
        }

        TopControlBar(
            state = uiState,
            onCycleFlash = viewModel::cycleFlash,
            onToggleLivePhoto = viewModel::toggleLivePhoto,
            onToggleStabilization = viewModel::toggleStabilization,
            onCycleTimer = viewModel::cycleTimer,
            onToggleFilterStrip = viewModel::toggleFilterStrip,
            onOpenFeatureSheet = { viewModel.setFeatureSheetVisible(true) },
            modifier = Modifier.align(Alignment.TopCenter)
        )

        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 72.dp, start = 20.dp, end = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ProHudStrip(items = hudItems)

            AeAfLockBadge(
                visible = uiState.isAeAfLocked && !uiState.isRecording && !uiState.isCapturingLivePhoto
            )

            LiveCaptureIndicatorBadge(visible = uiState.isCapturingLivePhoto)

            if (uiState.isRecording) {
                RecordingTimerBadge(
                    durationSec = uiState.recordingDurationSec,
                    isPaused = uiState.isRecordingPaused
                )
            }

            StatusBannerOverlay(message = uiState.statusBannerMessage)
        }

        BottomControlDeck(
            state = uiState,
            onSelectMode = viewModel::selectCaptureMode,
            onSelectUltraWide05x = viewModel::selectUltraWide05x,
            onSelectZoom = viewModel::selectStandardZoom,
            onSelectFilter = viewModel::selectFilter,
            onSelectTimeLapseSpeed = viewModel::selectTimeLapseSpeed,
            onSelectSlowMoFps = viewModel::selectSlowMoFps,
            onExposureChanged = viewModel::updateExposure,
            onSelectWhiteBalance = viewModel::selectWhiteBalance,
            onManualFocusChanged = viewModel::updateManualFocus,
            onFocusBlurChanged = viewModel::updateFocusBlurIntensity,
            onShutterPressed = { triggerShutterWithTimer() },
            onTogglePauseRecording = {
                val paused = viewModel.toggleRecordingPaused()
                controller.setVideoRecordingPaused(paused)
            },
            onSwitchCamera = viewModel::switchCamera,
            onOpenGallery = {
                openNativeGallery(context, uiState.lastCapturedUri) {
                    viewModel.showBanner("Aplikasi galeri tidak ditemukan.")
                }
            },
            modifier = Modifier.align(Alignment.BottomCenter)
        )

        if (uiState.showFeatureSheet) {
            FeatureControlSheet(
                state = uiState,
                onDismiss = { viewModel.setFeatureSheetVisible(false) },
                onSelectResolution = viewModel::selectResolution,
                onSelectFrameRate = viewModel::selectFrameRate,
                onSelectVideoBitrate = viewModel::selectVideoBitrate,
                onToggleRecordAudio = viewModel::toggleRecordAudio,
                onToggleLivePhoto = viewModel::toggleLivePhoto,
                onToggleStabilization = viewModel::toggleStabilization,
                onToggleHdr = viewModel::toggleHdr,
                onToggleHighQualityPhoto = viewModel::toggleHighQualityPhoto,
                onToggleMirrorFront = viewModel::toggleMirrorFrontPhoto,
                onToggleAspectRatio = viewModel::toggleAspectRatio,
                onToggleGrid = viewModel::toggleGrid,
                onToggleHorizonLevel = viewModel::toggleHorizonLevel,
                onToggleShutterSound = viewModel::toggleShutterSound,
                onStartScreenRecord = { startScreenRecord(it) },
                onOpenInspector = { viewModel.setInspectorSheetVisible(true) }
            )
        }

        if (uiState.showInspectorSheet) {
            HardwareInspectorSheet(
                report = uiState.capabilityReport,
                onDismiss = { viewModel.setInspectorSheetVisible(false) }
            )
        }
    }
}

private fun openNativeGallery(context: Context, uri: Uri?, onFailed: () -> Unit) {
    val target = uri ?: queryLatestGalleryImageUri(context)
    if (target == null) {
        onFailed()
        return
    }

    val mime = context.contentResolver.getType(target) ?: "image/*"

    fun viewIntent(pkg: String?) = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(target, mime)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        if (pkg != null) setPackage(pkg)
    }

    val pm = context.packageManager
    val galleryPkg = Intent.makeMainSelectorActivity(
        Intent.ACTION_MAIN,
        Intent.CATEGORY_APP_GALLERY
    ).let { pm.resolveActivity(it, 0)?.activityInfo?.packageName }

    val candidates = listOfNotNull(galleryPkg, "com.google.android.apps.photos", null)
    for (pkg in candidates) {
        val started = runCatching {
            context.startActivity(viewIntent(pkg))
            true
        }.getOrDefault(false)
        if (started) return
    }
    onFailed()
}

private fun queryLatestGalleryImageUri(context: Context): Uri? {
    val projection = arrayOf(MediaStore.Images.Media._ID)
    val sortOrder = "${MediaStore.Images.Media.DATE_ADDED} DESC"
    return runCatching {
        context.contentResolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            projection,
            null,
            null,
            sortOrder
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val id = cursor.getLong(0)
                ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
            } else {
                null
            }
        }
    }.getOrNull()
}

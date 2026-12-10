package com.noircam.app.presentation.screen

import android.content.Intent
import android.provider.MediaStore
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.noircam.app.data.camera.CameraController
import com.noircam.app.data.capability.HardwareCapabilityEngine
import com.noircam.app.data.sensor.HorizonSensorMonitor
import com.noircam.app.domain.model.CaptureMode
import com.noircam.app.domain.model.FeatureKey
import com.noircam.app.domain.model.FlashOption
import com.noircam.app.domain.model.UltraWideSupportType
import com.noircam.app.presentation.components.BottomControlDeck
import com.noircam.app.presentation.components.FeatureControlSheet
import com.noircam.app.presentation.components.FocusReticleOverlay
import com.noircam.app.presentation.components.HardwareInspectorSheet
import com.noircam.app.presentation.components.HorizonStabilizerOverlay
import com.noircam.app.presentation.components.LiveCaptureIndicatorBadge
import com.noircam.app.presentation.components.RecordingTimerBadge
import com.noircam.app.presentation.components.RuleOfThirdsGridOverlay
import com.noircam.app.presentation.components.ShutterFlashOverlay
import com.noircam.app.presentation.components.StatusBannerOverlay
import com.noircam.app.presentation.components.TopControlBar
import com.noircam.app.presentation.theme.NoirPalette
import com.noircam.app.presentation.viewmodel.CameraViewModel

@Composable
fun CameraScreen(
    viewModel: CameraViewModel = viewModel()
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.PERFORMANCE
        }
    }

    val controller = remember {
        CameraController(
            context = context,
            capabilityEngine = HardwareCapabilityEngine(context)
        )
    }

    var cameraReady by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        controller.initialize(
            onReady = { cameraReady = true },
            onError = { err -> viewModel.showBanner(err) }
        )
        onDispose {
            controller.release()
        }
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

    // Rebind when structural camera configuration or dedicated 0.5x physical lens changes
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
        uiState.flashOption
    ) {
        if (!cameraReady) return@LaunchedEffect
        controller.bindCamera(
            lifecycleOwner = lifecycleOwner,
            previewView = previewView,
            state = uiState,
            onCapabilitiesProbed = { report -> viewModel.onCapabilitiesProbed(report) },
            onLivePhotoFallback = { viewModel.onLivePhotoFallback() },
            onError = { err -> viewModel.showBanner(err) }
        )
        if (uiState.captureMode == CaptureMode.VIDEO) {
            controller.setTorchForVideo(uiState.flashOption == FlashOption.ON)
        }
    }

    LaunchedEffect(uiState.zoomRatio) {
        if (!useDedicatedUltraWideKey) {
            controller.applyZoom(uiState.zoomRatio)
        }
    }

    LaunchedEffect(uiState.exposureIndex) {
        controller.applyExposure(uiState.exposureIndex)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NoirPalette.Background)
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
                    detectTapGestures { offset ->
                        controller.tapToFocus(previewView, offset.x, offset.y)
                        viewModel.onFocusTapped(offset.x, offset.y)
                    }
                }
        )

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

        ShutterFlashOverlay(flashTick = uiState.shutterFlashTick)

        TopControlBar(
            state = uiState,
            onCycleFlash = viewModel::cycleFlash,
            onToggleLivePhoto = viewModel::toggleLivePhoto,
            onToggleStabilization = viewModel::toggleStabilization,
            onOpenFeatureSheet = { viewModel.setFeatureSheetVisible(true) },
            onOpenInspectorSheet = { viewModel.setInspectorSheetVisible(true) },
            modifier = Modifier.align(Alignment.TopCenter)
        )

        // iPhone-style LIVE badge while recording 3s Live Photo
        LiveCaptureIndicatorBadge(
            visible = uiState.isCapturingLivePhoto,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 98.dp)
        )

        if (uiState.isRecording) {
            RecordingTimerBadge(
                durationSec = uiState.recordingDurationSec,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 98.dp)
            )
        }

        StatusBannerOverlay(
            message = uiState.statusBannerMessage,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(
                    top = if (uiState.isRecording || uiState.isCapturingLivePhoto) 138.dp else 98.dp,
                    start = 20.dp,
                    end = 20.dp
                )
        )

        BottomControlDeck(
            state = uiState,
            onSelectMode = viewModel::selectCaptureMode,
            onSelectUltraWide05x = viewModel::selectUltraWide05x,
            onSelectZoom = viewModel::selectStandardZoom,
            onExposureChanged = viewModel::updateExposure,
            onShutterPressed = {
                when {
                    uiState.captureMode == CaptureMode.VIDEO -> {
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

                    uiState.captureMode == CaptureMode.PHOTO &&
                        uiState.livePhotoEnabled &&
                        uiState.capabilityReport.isUnlocked(FeatureKey.LIVE_PHOTO) -> {
                        if (uiState.isCapturingLivePhoto) return@BottomControlDeck
                        viewModel.setCapturingLivePhoto(true)
                        controller.captureLivePhoto(
                            onStillCapturedFlash = { viewModel.triggerShutterFlash() },
                            onSaved = { uri -> viewModel.onMediaSaved(uri, isVideo = false, isLivePhoto = true) },
                            onError = { err ->
                                viewModel.setCapturingLivePhoto(false)
                                viewModel.showBanner(err)
                            }
                        )
                    }

                    else -> {
                        viewModel.setCapturingPhoto(true)
                        viewModel.triggerShutterFlash()
                        controller.capturePhoto(
                            onSaved = { uri -> viewModel.onMediaSaved(uri, isVideo = false) },
                            onError = { err ->
                                viewModel.setCapturingPhoto(false)
                                viewModel.showBanner(err)
                            }
                        )
                    }
                }
            },
            onSwitchCamera = viewModel::switchCamera,
            onOpenGallery = {
                val galleryIntent = Intent(Intent.ACTION_VIEW).apply {
                    data = uiState.lastCapturedUri ?: MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                runCatching { context.startActivity(galleryIntent) }
                    .onFailure { viewModel.showBanner("Tidak dapat membuka aplikasi galeri.") }
            },
            modifier = Modifier.align(Alignment.BottomCenter)
        )

        if (uiState.showFeatureSheet) {
            FeatureControlSheet(
                state = uiState,
                onDismiss = { viewModel.setFeatureSheetVisible(false) },
                onSelectResolution = viewModel::selectResolution,
                onSelectFrameRate = viewModel::selectFrameRate,
                onToggleLivePhoto = viewModel::toggleLivePhoto,
                onToggleStabilization = viewModel::toggleStabilization,
                onToggleHdr = viewModel::toggleHdr,
                onToggleHighQualityPhoto = viewModel::toggleHighQualityPhoto,
                onToggleAspectRatio = viewModel::toggleAspectRatio,
                onToggleGrid = viewModel::toggleGrid,
                onToggleHorizonLevel = viewModel::toggleHorizonLevel,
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

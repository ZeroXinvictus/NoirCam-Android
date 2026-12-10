package com.noircam.app.domain.model

import android.net.Uri

data class FocusPointUi(
    val x: Float,
    val y: Float,
    val timestamp: Long = System.currentTimeMillis()
)

data class CameraUiState(
    val isFrontCamera: Boolean = false,
    val isUltraWideActive: Boolean = false,
    val captureMode: CaptureMode = CaptureMode.PHOTO,
    val selectedResolution: VideoResolution = VideoResolution.FHD,
    val selectedFrameRate: FrameRateOption = FrameRateOption.FPS_30,
    val aspectRatio: AspectRatioOption = AspectRatioOption.RATIO_4_3,
    val flashOption: FlashOption = FlashOption.OFF,
    val stabilizationEnabled: Boolean = true,
    val livePhotoEnabled: Boolean = false,
    val hdrEnabled: Boolean = false,
    val highQualityPhoto: Boolean = true,
    val gridEnabled: Boolean = false,
    val horizonLevelEnabled: Boolean = true,
    val zoomRatio: Float = 1.0f,
    val exposureIndex: Int = 0,
    val isRecording: Boolean = false,
    val recordingDurationSec: Long = 0L,
    val isCapturingPhoto: Boolean = false,
    val isCapturingLivePhoto: Boolean = false,
    val shutterFlashTick: Long = 0L,
    val lastCapturedUri: Uri? = null,
    val focusPoint: FocusPointUi? = null,
    val rollDegrees: Float = 0f,
    val isLevelAligned: Boolean = false,
    val capabilityReport: DeviceCapabilityReport = DeviceCapabilityReport(),
    val statusBannerMessage: String? = null,
    val showFeatureSheet: Boolean = false,
    val showInspectorSheet: Boolean = false
)

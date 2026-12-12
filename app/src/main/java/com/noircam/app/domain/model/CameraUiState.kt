package com.noircam.app.domain.model

import android.net.Uri

data class FocusPointUi(
    val x: Float,
    val y: Float,
    val isLocked: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)

data class CameraUiState(
    val isFrontCamera: Boolean = false,
    val isUltraWideActive: Boolean = false,
    val captureMode: CaptureMode = CaptureMode.AI_PHOTO,
    val selectedResolution: VideoResolution = VideoResolution.FHD,
    val selectedFrameRate: FrameRateOption = FrameRateOption.FPS_30,
    val aspectRatio: AspectRatioOption = AspectRatioOption.RATIO_4_3,
    val flashOption: FlashOption = FlashOption.OFF,
    val timerOption: TimerOption = TimerOption.OFF,
    val timerCountdownSec: Int = 0,
    val selectedFilter: CameraFilter = CameraFilter.ORIGINAL,
    val showFilterStrip: Boolean = false,
    val whiteBalance: WhiteBalancePreset = WhiteBalancePreset.AUTO,
    val manualFocusRatio: Float = 0.0f,
    val focusBlurIntensity: Float = 0.45f,
    val stabilizationEnabled: Boolean = true,
    val livePhotoEnabled: Boolean = false,
    val hdrEnabled: Boolean = false,
    val highQualityPhoto: Boolean = true,
    val mirrorFrontPhoto: Boolean = false,
    val gridEnabled: Boolean = false,
    val horizonLevelEnabled: Boolean = true,
    val shutterSoundEnabled: Boolean = true,
    val slowMoFps: Int = 120,
    val videoBitrate: com.noircam.app.domain.model.VideoBitrate = com.noircam.app.domain.model.VideoBitrate.AUTO,
    val recordAudio: Boolean = true,
    val timeLapseSpeed: Int = 10,
    val zoomRatio: Float = 1.0f,
    val exposureIndex: Int = 0,
    val isAeAfLocked: Boolean = false,
    val isRecording: Boolean = false,
    val isRecordingPaused: Boolean = false,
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

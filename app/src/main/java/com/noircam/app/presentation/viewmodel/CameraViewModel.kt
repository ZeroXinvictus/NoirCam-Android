package com.noircam.app.presentation.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.noircam.app.domain.model.AspectRatioOption
import com.noircam.app.domain.model.CameraUiState
import com.noircam.app.domain.model.CapabilityState
import com.noircam.app.domain.model.CaptureMode
import com.noircam.app.domain.model.DeviceCapabilityReport
import com.noircam.app.domain.model.FeatureKey
import com.noircam.app.domain.model.FlashOption
import com.noircam.app.domain.model.FocusPointUi
import com.noircam.app.domain.model.FrameRateOption
import com.noircam.app.domain.model.VideoResolution
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class CameraViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(CameraUiState())
    val uiState: StateFlow<CameraUiState> = _uiState.asStateFlow()

    private var bannerJob: Job? = null
    private var focusJob: Job? = null

    fun onCapabilitiesProbed(report: DeviceCapabilityReport) {
        _uiState.update { current ->
            val validResolution = when {
                report.isUnlocked(current.selectedResolution.featureKey) -> current.selectedResolution
                report.isUnlocked(FeatureKey.FHD_1080P) -> VideoResolution.FHD
                else -> VideoResolution.HD
            }

            val validFps = if (current.selectedFrameRate == FrameRateOption.FPS_60 &&
                !report.isUnlocked(FeatureKey.FPS_60)
            ) {
                FrameRateOption.FPS_30
            } else {
                current.selectedFrameRate
            }

            val anyStabUnlocked = report.isUnlocked(FeatureKey.VIDEO_STABILIZATION) ||
                report.isUnlocked(FeatureKey.OPTICAL_STABILIZATION) ||
                report.isUnlocked(FeatureKey.PREVIEW_STABILIZATION)

            val validStab = current.stabilizationEnabled && anyStabUnlocked
            val validLive = current.livePhotoEnabled && report.isUnlocked(FeatureKey.LIVE_PHOTO)
            val validHdr = current.hdrEnabled && report.isUnlocked(FeatureKey.HDR_PHOTO)
            val validNight = current.nightModeEnabled && report.isUnlocked(FeatureKey.NIGHT_MODE)
            val validFlash = if (report.isUnlocked(FeatureKey.FLASH_UNIT)) current.flashOption else FlashOption.OFF
            val validHorizon = current.horizonLevelEnabled && report.isUnlocked(FeatureKey.GYRO_HORIZON)

            val clampedZoom = current.zoomRatio.coerceIn(
                report.spec.minZoomRatio,
                report.spec.maxZoomRatio
            )

            current.copy(
                capabilityReport = report,
                selectedResolution = validResolution,
                selectedFrameRate = validFps,
                stabilizationEnabled = validStab,
                livePhotoEnabled = validLive,
                hdrEnabled = validHdr,
                nightModeEnabled = validNight,
                flashOption = validFlash,
                horizonLevelEnabled = validHorizon,
                zoomRatio = clampedZoom
            )
        }
    }

    fun showLockedNotice(key: FeatureKey) {
        val state = _uiState.value.capabilityReport.stateOf(key)
        val reason = when (state) {
            is CapabilityState.Locked -> state.reason
            is CapabilityState.Unlocked -> state.detail
        }
        showBanner("LOCKED - ${key.shortLabel}: $reason")
    }

    fun showBanner(message: String) {
        bannerJob?.cancel()
        _uiState.update { it.copy(statusBannerMessage = message) }
        bannerJob = viewModelScope.launch {
            delay(3200)
            _uiState.update { it.copy(statusBannerMessage = null) }
        }
    }

    fun selectCaptureMode(mode: CaptureMode) {
        if (_uiState.value.isRecording || _uiState.value.isCapturingLivePhoto) return
        if (mode == CaptureMode.PRO && !_uiState.value.capabilityReport.isUnlocked(FeatureKey.PRO_MANUAL_CONTROL)) {
            showLockedNotice(FeatureKey.PRO_MANUAL_CONTROL)
            return
        }
        _uiState.update { it.copy(captureMode = mode) }
    }

    fun selectResolution(resolution: VideoResolution) {
        if (_uiState.value.isRecording) return
        val report = _uiState.value.capabilityReport
        if (!report.isUnlocked(resolution.featureKey)) {
            showLockedNotice(resolution.featureKey)
            return
        }
        _uiState.update { it.copy(selectedResolution = resolution) }
        showBanner("Resolusi video diatur ke ${resolution.label}")
    }

    fun selectFrameRate(option: FrameRateOption) {
        if (_uiState.value.isRecording) return
        if (option == FrameRateOption.FPS_60 && !_uiState.value.capabilityReport.isUnlocked(FeatureKey.FPS_60)) {
            showLockedNotice(FeatureKey.FPS_60)
            return
        }
        _uiState.update { it.copy(selectedFrameRate = option) }
        showBanner("Frame rate diatur ke ${option.label}")
    }

    fun toggleLivePhoto() {
        if (_uiState.value.isRecording || _uiState.value.isCapturingLivePhoto) return
        if (!_uiState.value.capabilityReport.isUnlocked(FeatureKey.LIVE_PHOTO)) {
            showLockedNotice(FeatureKey.LIVE_PHOTO)
            return
        }
        val next = !_uiState.value.livePhotoEnabled
        _uiState.update {
            it.copy(
                livePhotoEnabled = next,
                hdrEnabled = if (next) false else it.hdrEnabled,
                nightModeEnabled = if (next) false else it.nightModeEnabled
            )
        }
        showBanner(if (next) "Live Photo (Motion Photo) aktif" else "Live Photo nonaktif")
    }

    fun onLivePhotoFallback() {
        _uiState.update { it.copy(livePhotoEnabled = false) }
        showBanner("Driver kamera menolak 3 stream simultan; Live Photo dinonaktifkan.")
    }

    fun toggleStabilization() {
        if (_uiState.value.isRecording) return
        val report = _uiState.value.capabilityReport
        val anyStabUnlocked = report.isUnlocked(FeatureKey.VIDEO_STABILIZATION) ||
            report.isUnlocked(FeatureKey.OPTICAL_STABILIZATION) ||
            report.isUnlocked(FeatureKey.PREVIEW_STABILIZATION)

        if (!anyStabUnlocked) {
            showLockedNotice(FeatureKey.VIDEO_STABILIZATION)
            return
        }
        val next = !_uiState.value.stabilizationEnabled
        _uiState.update { it.copy(stabilizationEnabled = next) }
        showBanner(if (next) "Stabilisasi aktif" else "Stabilisasi nonaktif")
    }

    fun toggleHdr() {
        if (_uiState.value.isRecording) return
        if (!_uiState.value.capabilityReport.isUnlocked(FeatureKey.HDR_PHOTO)) {
            showLockedNotice(FeatureKey.HDR_PHOTO)
            return
        }
        val next = !_uiState.value.hdrEnabled
        _uiState.update {
            it.copy(
                hdrEnabled = next,
                nightModeEnabled = if (next) false else it.nightModeEnabled,
                livePhotoEnabled = if (next) false else it.livePhotoEnabled
            )
        }
        showBanner(if (next) "HDR Hardware aktif" else "HDR Hardware nonaktif")
    }

    fun toggleNightMode() {
        if (_uiState.value.isRecording) return
        if (!_uiState.value.capabilityReport.isUnlocked(FeatureKey.NIGHT_MODE)) {
            showLockedNotice(FeatureKey.NIGHT_MODE)
            return
        }
        val next = !_uiState.value.nightModeEnabled
        _uiState.update {
            it.copy(
                nightModeEnabled = next,
                hdrEnabled = if (next) false else it.hdrEnabled,
                livePhotoEnabled = if (next) false else it.livePhotoEnabled
            )
        }
        showBanner(if (next) "Night Engine aktif" else "Night Engine nonaktif")
    }

    fun cycleFlash() {
        if (!_uiState.value.capabilityReport.isUnlocked(FeatureKey.FLASH_UNIT)) {
            showLockedNotice(FeatureKey.FLASH_UNIT)
            return
        }
        val next = when (_uiState.value.flashOption) {
            FlashOption.OFF -> FlashOption.AUTO
            FlashOption.AUTO -> FlashOption.ON
            FlashOption.ON -> FlashOption.OFF
        }
        _uiState.update { it.copy(flashOption = next) }
    }

    fun toggleHighQualityPhoto() {
        val next = !_uiState.value.highQualityPhoto
        _uiState.update { it.copy(highQualityPhoto = next) }
        showBanner(if (next) "Mode Foto: HD Kualitas Maksimum" else "Mode Foto: Kecepatan Shutter")
    }

    fun toggleAspectRatio() {
        if (_uiState.value.isRecording) return
        val next = if (_uiState.value.aspectRatio == AspectRatioOption.RATIO_4_3) {
            AspectRatioOption.RATIO_16_9
        } else {
            AspectRatioOption.RATIO_4_3
        }
        _uiState.update { it.copy(aspectRatio = next) }
    }

    fun toggleGrid() {
        _uiState.update { it.copy(gridEnabled = !it.gridEnabled) }
    }

    fun toggleHorizonLevel() {
        if (!_uiState.value.capabilityReport.isUnlocked(FeatureKey.GYRO_HORIZON)) {
            showLockedNotice(FeatureKey.GYRO_HORIZON)
            return
        }
        _uiState.update { it.copy(horizonLevelEnabled = !it.horizonLevelEnabled) }
    }

    fun switchCamera() {
        if (_uiState.value.isRecording || _uiState.value.isCapturingLivePhoto) return
        _uiState.update {
            it.copy(
                isFrontCamera = !it.isFrontCamera,
                zoomRatio = 1.0f,
                exposureIndex = 0
            )
        }
    }

    fun updateZoom(ratio: Float) {
        val spec = _uiState.value.capabilityReport.spec
        val clamped = ratio.coerceIn(spec.minZoomRatio, spec.maxZoomRatio)
        _uiState.update { it.copy(zoomRatio = clamped) }
    }

    fun updateExposure(index: Int) {
        val range = _uiState.value.capabilityReport.spec.exposureRange
        if (range.first == 0 && range.last == 0) return
        _uiState.update { it.copy(exposureIndex = index.coerceIn(range.first, range.last)) }
    }

    fun onFocusTapped(x: Float, y: Float) {
        focusJob?.cancel()
        _uiState.update { it.copy(focusPoint = FocusPointUi(x, y)) }
        focusJob = viewModelScope.launch {
            delay(1400)
            _uiState.update { it.copy(focusPoint = null) }
        }
    }

    fun onHorizonUpdated(rollDegrees: Float, isLevel: Boolean) {
        _uiState.update { it.copy(rollDegrees = rollDegrees, isLevelAligned = isLevel) }
    }

    fun setCapturingPhoto(capturing: Boolean) {
        _uiState.update { it.copy(isCapturingPhoto = capturing) }
    }

    fun setCapturingLivePhoto(capturing: Boolean) {
        _uiState.update { it.copy(isCapturingLivePhoto = capturing) }
        if (capturing) {
            showBanner("Merekam Live Photo...")
        }
    }

    fun onMediaSaved(uri: Uri?, isVideo: Boolean, isLivePhoto: Boolean = false) {
        _uiState.update {
            it.copy(
                isCapturingPhoto = false,
                isCapturingLivePhoto = false,
                isRecording = false,
                recordingDurationSec = 0L,
                lastCapturedUri = uri ?: it.lastCapturedUri
            )
        }
        val msg = when {
            isLivePhoto -> "Live Photo (Motion Photo) tersimpan ke DCIM/NoirCam"
            isVideo -> "Video tersimpan ke Galeri (DCIM/NoirCam)"
            else -> "Foto HD tersimpan ke Galeri"
        }
        showBanner(msg)
    }

    fun onRecordingStarted() {
        _uiState.update { it.copy(isRecording = true, recordingDurationSec = 0L) }
    }

    fun onRecordingTick(seconds: Long) {
        _uiState.update { it.copy(recordingDurationSec = seconds) }
    }

    fun onRecordingStoppedWithError(error: String) {
        _uiState.update {
            it.copy(
                isRecording = false,
                isCapturingLivePhoto = false,
                recordingDurationSec = 0L
            )
        }
        showBanner(error)
    }

    fun setFeatureSheetVisible(visible: Boolean) {
        _uiState.update { it.copy(showFeatureSheet = visible) }
    }

    fun setInspectorSheetVisible(visible: Boolean) {
        _uiState.update { it.copy(showInspectorSheet = visible) }
    }
}

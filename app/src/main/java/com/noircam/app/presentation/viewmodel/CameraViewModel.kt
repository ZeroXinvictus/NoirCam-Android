package com.noircam.app.presentation.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.noircam.app.data.settings.SettingsStore
import com.noircam.app.domain.model.AspectRatioOption
import com.noircam.app.domain.model.CameraFilter
import com.noircam.app.domain.model.CameraUiState
import com.noircam.app.domain.model.CapabilityState
import com.noircam.app.domain.model.CaptureMode
import com.noircam.app.domain.model.DeviceCapabilityReport
import com.noircam.app.domain.model.FeatureKey
import com.noircam.app.domain.model.FlashOption
import com.noircam.app.domain.model.FocusPointUi
import com.noircam.app.domain.model.FrameRateOption
import com.noircam.app.domain.model.TimerOption
import com.noircam.app.domain.model.UltraWideSupportType
import com.noircam.app.domain.model.VideoBitrate
import com.noircam.app.domain.model.VideoResolution
import com.noircam.app.domain.model.WhiteBalancePreset
import com.noircam.app.domain.model.supportsMode
import com.noircam.app.domain.model.isVideoUiMode
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private inline fun <reified T : Enum<T>> enumOr(name: String?, fallback: T): T =
    name?.let { raw -> enumValues<T>().firstOrNull { it.name == raw } } ?: fallback

class CameraViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(CameraUiState())
    val uiState: StateFlow<CameraUiState> = _uiState.asStateFlow()

    init {
        restoreAndObserveSettings()
    }

    @OptIn(FlowPreview::class)
    private fun restoreAndObserveSettings() {
        val appContext = getApplication<Application>().applicationContext
        viewModelScope.launch {
            val saved = SettingsStore.load(appContext)
            if (saved.isNotEmpty()) {
                _uiState.update { s ->
                    s.copy(
                        captureMode = enumOr(saved["capture_mode"], s.captureMode),
                        selectedResolution = enumOr(saved["resolution"], s.selectedResolution),
                        selectedFrameRate = enumOr(saved["frame_rate"], s.selectedFrameRate),
                        aspectRatio = enumOr(saved["aspect_ratio"], s.aspectRatio),
                        flashOption = enumOr(saved["flash"], s.flashOption),
                        timerOption = enumOr(saved["timer"], s.timerOption),
                        selectedFilter = enumOr(saved["filter"], s.selectedFilter),
                        stabilizationEnabled = saved["stabilization"]?.toBooleanStrictOrNull() ?: s.stabilizationEnabled,
                        livePhotoEnabled = saved["live_photo"]?.toBooleanStrictOrNull() ?: s.livePhotoEnabled,
                        hdrEnabled = saved["hdr"]?.toBooleanStrictOrNull() ?: s.hdrEnabled,
                        highQualityPhoto = saved["high_quality"]?.toBooleanStrictOrNull() ?: s.highQualityPhoto,
                        mirrorFrontPhoto = saved["mirror_front"]?.toBooleanStrictOrNull() ?: s.mirrorFrontPhoto,
                        gridEnabled = saved["grid"]?.toBooleanStrictOrNull() ?: s.gridEnabled,
                        horizonLevelEnabled = saved["horizon"]?.toBooleanStrictOrNull() ?: s.horizonLevelEnabled,
                        shutterSoundEnabled = saved["shutter_sound"]?.toBooleanStrictOrNull() ?: s.shutterSoundEnabled
                    )
                }
                val report = _uiState.value.capabilityReport
                if (!report.isProbing) onCapabilitiesProbed(report)
            }
            _uiState
                .map { SettingsStore.snapshot(it) }
                .distinctUntilChanged()
                .debounce(400)
                .collect { SettingsStore.save(appContext, it) }
        }
    }

    private var bannerJob: Job? = null
    private var focusJob: Job? = null
    private var timerJob: Job? = null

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
            val validFlash = if (report.isUnlocked(FeatureKey.FLASH_UNIT)) current.flashOption else FlashOption.OFF
            val validHorizon = current.horizonLevelEnabled && report.isUnlocked(FeatureKey.GYRO_HORIZON)
            val validUltraWide = current.isUltraWideActive && report.isUnlocked(FeatureKey.ULTRAWIDE_0_5X)
            val validMode = if (report.supportsMode(current.captureMode)) {
                current.captureMode
            } else {
                CaptureMode.PHOTO
            }
            val validHdr = current.hdrEnabled && report.isUnlocked(FeatureKey.HDR_PHOTO)

            val clampedZoom = current.zoomRatio.coerceIn(
                report.spec.minZoomRatio,
                report.spec.maxZoomRatio
            )

            current.copy(
                capabilityReport = report,
                captureMode = validMode,
                hdrEnabled = validHdr,
                isUltraWideActive = validUltraWide,
                selectedResolution = validResolution,
                selectedFrameRate = validFps,
                stabilizationEnabled = validStab,
                livePhotoEnabled = validLive,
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
        showBanner("${key.shortLabel} terkunci: $reason")
    }

    fun showBanner(message: String) {
        bannerJob?.cancel()
        _uiState.update { it.copy(statusBannerMessage = message) }
        bannerJob = viewModelScope.launch {
            delay(2600)
            _uiState.update { it.copy(statusBannerMessage = null) }
        }
    }

    fun selectCaptureMode(mode: CaptureMode) {
        if (_uiState.value.isRecording || _uiState.value.isCapturingLivePhoto) return
        val report = _uiState.value.capabilityReport
        if (!report.supportsMode(mode) && mode != CaptureMode.PRO) {
            showBanner("Mode ${mode.label} tidak didukung perangkat ini.")
            return
        }
        if (mode == CaptureMode.PRO && !report.isUnlocked(FeatureKey.PRO_MANUAL_CONTROL)) {
            showLockedNotice(FeatureKey.PRO_MANUAL_CONTROL)
            return
        }
        _uiState.update {
            it.copy(
                captureMode = mode,
                showFilterStrip = if (mode.isVideoUiMode) false else it.showFilterStrip
            )
        }
    }

    fun selectUltraWide05x() {
        if (_uiState.value.isRecording || _uiState.value.isCapturingLivePhoto) return
        val report = _uiState.value.capabilityReport
        if (!report.isUnlocked(FeatureKey.ULTRAWIDE_0_5X)) {
            showLockedNotice(FeatureKey.ULTRAWIDE_0_5X)
            return
        }
        when (report.spec.ultraWideSupportType) {
            UltraWideSupportType.LOGICAL_ZOOM -> {
                _uiState.update {
                    it.copy(
                        isUltraWideActive = true,
                        zoomRatio = report.spec.minZoomRatio
                    )
                }
            }
            UltraWideSupportType.DEDICATED_CAMERA_ID -> {
                _uiState.update {
                    it.copy(
                        isUltraWideActive = true,
                        zoomRatio = 1.0f
                    )
                }
            }
            UltraWideSupportType.NONE -> showLockedNotice(FeatureKey.ULTRAWIDE_0_5X)
        }
    }

    fun selectStandardZoom(ratio: Float) {
        val spec = _uiState.value.capabilityReport.spec
        val clamped = ratio.coerceIn(spec.minZoomRatio, spec.maxZoomRatio)
        _uiState.update {
            it.copy(
                isUltraWideActive = clamped < 0.85f,
                zoomRatio = clamped
            )
        }
    }

    fun updateZoomPinch(ratio: Float) {
        val spec = _uiState.value.capabilityReport.spec
        val clamped = ratio.coerceIn(spec.minZoomRatio, spec.maxZoomRatio)
        _uiState.update {
            it.copy(
                isUltraWideActive = if (spec.ultraWideSupportType == UltraWideSupportType.LOGICAL_ZOOM) {
                    clamped < 0.85f
                } else {
                    it.isUltraWideActive
                },
                zoomRatio = clamped
            )
        }
    }

    fun selectResolution(resolution: VideoResolution) {
        if (_uiState.value.isRecording) return
        val report = _uiState.value.capabilityReport
        if (!report.isUnlocked(resolution.featureKey)) {
            showLockedNotice(resolution.featureKey)
            return
        }
        _uiState.update { it.copy(selectedResolution = resolution) }
        showBanner("Resolusi video ${resolution.label}")
    }

    fun selectVideoBitrate(option: VideoBitrate) {
        if (_uiState.value.isRecording) return
        _uiState.update { it.copy(videoBitrate = option) }
        showBanner("Bitrate video ${option.label}")
    }

    fun toggleRecordAudio() {
        if (_uiState.value.isRecording) return
        val next = !_uiState.value.recordAudio
        _uiState.update { it.copy(recordAudio = next) }
        showBanner(if (next) "Audio video aktif" else "Audio video mati")
    }

    fun selectFrameRate(option: FrameRateOption) {
        if (_uiState.value.isRecording) return
        if (option == FrameRateOption.FPS_60 && !_uiState.value.capabilityReport.isUnlocked(FeatureKey.FPS_60)) {
            showLockedNotice(FeatureKey.FPS_60)
            return
        }
        _uiState.update { it.copy(selectedFrameRate = option) }
        showBanner("Frame rate ${option.label}")
    }

    fun selectTimeLapseSpeed(speed: Int) {
        if (_uiState.value.isRecording) return
        _uiState.update { it.copy(timeLapseSpeed = speed) }
    }

    fun selectSlowMoFps(fps: Int) {
        val state = _uiState.value
        if (state.isRecording || fps !in state.capabilityReport.spec.slowMoFpsOptions) return
        _uiState.update { it.copy(slowMoFps = fps) }
    }

    fun selectFilter(filter: CameraFilter) {
        _uiState.update { it.copy(selectedFilter = filter) }
    }

    fun toggleFilterStrip() {
        if (_uiState.value.captureMode.isVideoUiMode) {
            showBanner("Filter warna tersedia di mode Foto, Malam, Siang, Fokus, dan Pro")
            return
        }
        _uiState.update { it.copy(showFilterStrip = !it.showFilterStrip) }
    }

    fun cycleTimer() {
        if (_uiState.value.isRecording) return
        val next = when (_uiState.value.timerOption) {
            TimerOption.OFF -> TimerOption.SEC_3
            TimerOption.SEC_3 -> TimerOption.SEC_10
            TimerOption.SEC_10 -> TimerOption.OFF
        }
        _uiState.update { it.copy(timerOption = next) }
        showBanner(if (next == TimerOption.OFF) "Timer mati" else "Timer ${next.seconds} detik")
    }

    fun startTimerCountdown(onFinished: () -> Unit) {
        val seconds = _uiState.value.timerOption.seconds
        if (seconds <= 0) {
            onFinished()
            return
        }
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            for (sec in seconds downTo 1) {
                _uiState.update { it.copy(timerCountdownSec = sec) }
                delay(1000L)
            }
            _uiState.update { it.copy(timerCountdownSec = 0) }
            onFinished()
        }
    }

    fun cancelTimerCountdown() {
        timerJob?.cancel()
        _uiState.update { it.copy(timerCountdownSec = 0) }
    }

    fun toggleLivePhoto() {
        if (_uiState.value.isRecording || _uiState.value.isCapturingLivePhoto) return
        if (!_uiState.value.capabilityReport.isUnlocked(FeatureKey.LIVE_PHOTO)) {
            showLockedNotice(FeatureKey.LIVE_PHOTO)
            return
        }
        val next = !_uiState.value.livePhotoEnabled
        _uiState.update { it.copy(livePhotoEnabled = next) }
        showBanner(if (next) "Live Photo aktif" else "Live Photo nonaktif")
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
        showBanner(if (next) "Stabilisasi video aktif" else "Stabilisasi video mati")
    }

    fun toggleHdr() {
        if (_uiState.value.isRecording) return
        val next = !_uiState.value.hdrEnabled
        _uiState.update { it.copy(hdrEnabled = next) }
        showBanner(if (next) "HDR aktif" else "HDR mati")
    }

    fun cycleFlash() {
        if (!_uiState.value.capabilityReport.isUnlocked(FeatureKey.FLASH_UNIT) && !_uiState.value.isFrontCamera) {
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
        showBanner(if (next) "Kualitas Foto: HD Penuh" else "Kualitas Foto: Cepat")
    }

    fun toggleMirrorFrontPhoto() {
        val next = !_uiState.value.mirrorFrontPhoto
        _uiState.update { it.copy(mirrorFrontPhoto = next) }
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

    fun toggleShutterSound() {
        _uiState.update { it.copy(shutterSoundEnabled = !it.shutterSoundEnabled) }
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

    fun selectWhiteBalance(preset: WhiteBalancePreset) {
        _uiState.update { it.copy(whiteBalance = preset) }
    }

    fun updateManualFocus(ratio: Float) {
        _uiState.update { it.copy(manualFocusRatio = ratio.coerceIn(0f, 1f)) }
    }

    fun updateFocusBlurIntensity(value: Float) {
        _uiState.update { it.copy(focusBlurIntensity = value.coerceIn(0f, 1f)) }
    }

    fun switchCamera() {
        if (_uiState.value.isRecording || _uiState.value.isCapturingLivePhoto) return
        _uiState.update {
            it.copy(
                isFrontCamera = !it.isFrontCamera,
                isUltraWideActive = false,
                zoomRatio = 1.0f,
                exposureIndex = 0,
                isAeAfLocked = false,
                focusPoint = null
            )
        }
    }

    fun updateExposure(index: Int) {
        val range = _uiState.value.capabilityReport.spec.exposureRange
        if (range.first == 0 && range.last == 0) return
        _uiState.update { it.copy(exposureIndex = index.coerceIn(range.first, range.last)) }
    }

    fun onFocusTapped(x: Float, y: Float, lock: Boolean) {
        focusJob?.cancel()
        _uiState.update {
            it.copy(
                focusPoint = FocusPointUi(x, y, isLocked = lock),
                isAeAfLocked = lock
            )
        }
        if (!lock) {
            focusJob = viewModelScope.launch {
                delay(1800)
                _uiState.update { it.copy(focusPoint = null) }
            }
        }
    }

    fun clearFocusLock() {
        focusJob?.cancel()
        _uiState.update { it.copy(isAeAfLocked = false, focusPoint = null) }
    }

    fun onHorizonUpdated(rollDegrees: Float, isLevel: Boolean) {
        _uiState.update { it.copy(rollDegrees = rollDegrees, isLevelAligned = isLevel) }
    }

    fun triggerShutterFlash() {
        _uiState.update { it.copy(shutterFlashTick = System.currentTimeMillis()) }
    }

    fun setCapturingPhoto(capturing: Boolean) {
        _uiState.update { it.copy(isCapturingPhoto = capturing) }
    }

    fun setCapturingLivePhoto(capturing: Boolean) {
        _uiState.update { it.copy(isCapturingLivePhoto = capturing) }
    }

    fun onMediaSaved(uri: Uri?, isVideo: Boolean, isLivePhoto: Boolean = false) {
        _uiState.update {
            it.copy(
                isCapturingPhoto = false,
                isCapturingLivePhoto = false,
                isRecording = false,
                isRecordingPaused = false,
                recordingDurationSec = 0L,
                lastCapturedUri = uri ?: it.lastCapturedUri
            )
        }
        val msg = when {
            isLivePhoto -> "Live Photo tersimpan"
            isVideo -> "Video tersimpan"
            else -> "Foto HD tersimpan"
        }
        showBanner(msg)
    }

    fun onRecordingStarted() {
        _uiState.update {
            it.copy(
                isRecording = true,
                isRecordingPaused = false,
                recordingDurationSec = 0L
            )
        }
    }

    fun toggleRecordingPaused(): Boolean {
        val next = !_uiState.value.isRecordingPaused
        _uiState.update { it.copy(isRecordingPaused = next) }
        return next
    }

    fun onRecordingTick(seconds: Long) {
        _uiState.update { it.copy(recordingDurationSec = seconds) }
    }

    fun onRecordingStoppedWithError(error: String) {
        _uiState.update {
            it.copy(
                isRecording = false,
                isRecordingPaused = false,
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

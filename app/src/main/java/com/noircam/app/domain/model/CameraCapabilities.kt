package com.noircam.app.domain.model

import androidx.camera.video.Quality

enum class FeatureKey(val title: String, val shortLabel: String) {
    ULTRAWIDE_0_5X("Ultra-Wide 0.5x Lens", "0.5x"),
    HD_720P("HD 720p Video", "720p"),
    FHD_1080P("Full HD 1080p Video", "1080p"),
    UHD_4K("Ultra HD 4K Video", "4K"),
    FPS_60("60 FPS Video", "60 fps"),
    LIVE_PHOTO("Live Photo (3s Motion)", "Live"),
    VIDEO_STABILIZATION("Video Stabilization (EIS)", "EIS"),
    OPTICAL_STABILIZATION("Optical Stabilization (OIS)", "OIS"),
    PREVIEW_STABILIZATION("Preview Stabilization", "Preview"),
    HDR_PHOTO("Hardware HDR", "HDR"),
    NIGHT_MODE("Night Mode", "Night"),
    PRO_MANUAL_CONTROL("Pro Exposure Control", "Pro"),
    RAW_CAPTURE("RAW DNG Output", "RAW"),
    FLASH_UNIT("LED Flash", "Flash"),
    OPTICAL_ZOOM("Extended Zoom", "Zoom"),
    GYRO_HORIZON("Horizon Level", "Level")
}

sealed interface CapabilityState {
    data class Unlocked(val detail: String) : CapabilityState
    data class Locked(val reason: String) : CapabilityState

    val isUnlocked: Boolean
        get() = this is Unlocked
}

enum class VideoResolution(
    val label: String,
    val featureKey: FeatureKey,
    val cameraXQuality: Quality
) {
    HD("720p", FeatureKey.HD_720P, Quality.HD),
    FHD("1080p", FeatureKey.FHD_1080P, Quality.FHD),
    UHD_4K("4K", FeatureKey.UHD_4K, Quality.UHD)
}

enum class FrameRateOption(val fps: Int, val label: String) {
    FPS_30(30, "30 fps"),
    FPS_60(60, "60 fps")
}

enum class CaptureMode(val label: String) {
    NIGHT("Malam"),
    VIDEO("Video"),
    PHOTO("Foto"),
    PRO("Pro")
}

enum class FlashOption(val label: String) {
    OFF("Off"),
    AUTO("Auto"),
    ON("On")
}

enum class AspectRatioOption(val label: String) {
    RATIO_4_3("4:3"),
    RATIO_16_9("16:9")
}

enum class UltraWideSupportType {
    NONE,
    LOGICAL_ZOOM,
    DEDICATED_CAMERA_ID
}

data class SensorHardwareSpec(
    val cameraId: String = "N/A",
    val lensFacingLabel: String = "Belakang",
    val hardwareLevel: String = "UNKNOWN",
    val megapixels: String = "N/A",
    val aperture: String = "N/A",
    val focalLength: String = "N/A",
    val maxZoomRatio: Float = 1.0f,
    val minZoomRatio: Float = 1.0f,
    val exposureRange: IntRange = 0..0,
    val exposureStep: Float = 0f,
    val ultraWideSupportType: UltraWideSupportType = UltraWideSupportType.NONE,
    val ultraWideCameraId: String? = null
)

data class DeviceCapabilityReport(
    val spec: SensorHardwareSpec = SensorHardwareSpec(),
    val capabilities: Map<FeatureKey, CapabilityState> = emptyMap(),
    val isProbing: Boolean = true
) {
    fun stateOf(key: FeatureKey): CapabilityState {
        return capabilities[key] ?: CapabilityState.Locked("Menunggu deteksi hardware kamera.")
    }

    fun isUnlocked(key: FeatureKey): Boolean = stateOf(key).isUnlocked

    val unlockedCount: Int
        get() = capabilities.values.count { it.isUnlocked }

    val totalCount: Int
        get() = capabilities.size
}

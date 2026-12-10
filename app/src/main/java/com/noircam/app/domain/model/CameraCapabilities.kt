package com.noircam.app.domain.model

import androidx.camera.video.Quality

enum class FeatureKey(val title: String, val shortLabel: String) {
    HD_720P("HD 720p Video", "720P"),
    FHD_1080P("Full HD 1080p Video", "1080P"),
    UHD_4K("Ultra HD 4K Video", "4K"),
    FPS_60("60 FPS High Frame Rate", "60FPS"),
    LIVE_PHOTO("Live Photo (Motion Photo)", "LIVE"),
    VIDEO_STABILIZATION("Electronic Stabilization (EIS)", "EIS"),
    OPTICAL_STABILIZATION("Optical Stabilization (OIS)", "OIS"),
    PREVIEW_STABILIZATION("Live Preview Stabilization", "PREV-STAB"),
    HDR_PHOTO("Hardware HDR Processing", "HDR"),
    NIGHT_MODE("Hardware Night Engine", "NIGHT"),
    PRO_MANUAL_CONTROL("Pro Exposure & Sensor Control", "PRO"),
    RAW_CAPTURE("RAW DNG Sensor Output", "RAW"),
    FLASH_UNIT("LED Flash Module", "FLASH"),
    OPTICAL_ZOOM("Extended Zoom Range", "ZOOM"),
    GYRO_HORIZON("Gyroscope Horizon Leveler", "LEVEL")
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
    HD("720P", FeatureKey.HD_720P, Quality.HD),
    FHD("1080P", FeatureKey.FHD_1080P, Quality.FHD),
    UHD_4K("4K", FeatureKey.UHD_4K, Quality.UHD)
}

enum class FrameRateOption(val fps: Int, val label: String) {
    FPS_30(30, "30FPS"),
    FPS_60(60, "60FPS")
}

enum class CaptureMode(val label: String) {
    PHOTO("PHOTO"),
    VIDEO("VIDEO"),
    PRO("PRO")
}

enum class FlashOption(val label: String) {
    OFF("OFF"),
    AUTO("AUTO"),
    ON("ON")
}

enum class AspectRatioOption(val label: String) {
    RATIO_4_3("4:3"),
    RATIO_16_9("16:9")
}

data class SensorHardwareSpec(
    val cameraId: String = "N/A",
    val lensFacingLabel: String = "BACK",
    val hardwareLevel: String = "UNKNOWN",
    val megapixels: String = "N/A",
    val aperture: String = "N/A",
    val focalLength: String = "N/A",
    val maxZoomRatio: Float = 1.0f,
    val minZoomRatio: Float = 1.0f,
    val exposureRange: IntRange = 0..0,
    val exposureStep: Float = 0f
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

package com.noircam.app.domain.model

import androidx.camera.video.Quality
import androidx.compose.ui.graphics.Color

enum class FeatureKey(val title: String, val shortLabel: String) {
    ULTRAWIDE_0_5X("Ultra-Wide 0.5x", "0.5"),
    HD_720P("HD 720p Video", "720p"),
    FHD_1080P("Full HD 1080p Video", "1080p"),
    UHD_4K("Ultra HD 4K Video", "4K"),
    FPS_60("60 FPS Video", "60 fps"),
    LIVE_PHOTO("Live Photo (3 Detik)", "Live"),
    AI_PHOTO_ENGINE("AI Foto Enhancement", "AI"),
    VIDEO_STABILIZATION("Video Stabilization (EIS)", "EIS"),
    OPTICAL_STABILIZATION("Optical Stabilization (OIS)", "OIS"),
    PREVIEW_STABILIZATION("Preview Stabilization", "Preview"),
    HDR_PHOTO("Mode Siang & HDR", "HDR"),
    NIGHT_MODE("Mode Malam", "Malam"),
    MANUAL_FOCUS("Manual Focus Lensa", "Fokus"),
    PRO_MANUAL_CONTROL("Kontrol Eksposur Pro", "Pro"),
    RAW_CAPTURE("RAW DNG Output", "RAW"),
    FLASH_UNIT("LED Flash", "Flash"),
    OPTICAL_ZOOM("Zoom Lensa", "Zoom"),
    GYRO_HORIZON("Horizon Level", "Level"),
    SLOW_MOTION("Slo-Mo 120/240 FPS", "Slo-Mo"),
    TIME_LAPSE("Time-Lapse 2x - 60x", "Lapse")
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
    FPS_24(24, "24 fps"),
    FPS_30(30, "30 fps"),
    FPS_60(60, "60 fps")
}

enum class CaptureMode(val label: String) {
    NIGHT("Malam"),
    DAYLIGHT("Siang"),
    AI_PHOTO("AI Foto"),
    ULTRA("Ultra"),
    PHOTO("Foto"),
    VIDEO("Video"),
    SLOMO("Slo-Mo"),
    TIMELAPSE("Time-Lapse"),
    FOCUS("Fokus"),
    PRO("Pro")
}

enum class VideoBitrate(val label: String, val multiplier: Float) {
    AUTO("Auto", 0f),
    HIGH("Tinggi", 1f),
    MAX("Maksimum", 1.6f)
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

enum class TimerOption(val seconds: Int, val label: String) {
    OFF(0, "Off"),
    SEC_3(3, "3d"),
    SEC_10(10, "10d")
}

enum class WhiteBalancePreset(val label: String) {
    AUTO("Auto"),
    DAYLIGHT("Siang"),
    CLOUDY("Berawan"),
    TUNGSTEN("Lampu"),
    FLUORESCENT("Neon")
}

enum class CameraFilter(
    val label: String,
    val swatchColor: Color,
    val previewTint: Color,
    val matrix: FloatArray
) {
    ORIGINAL(
        label = "Asli",
        swatchColor = Color(0xFF9E9EA8),
        previewTint = Color.Transparent,
        matrix = floatArrayOf(
            1f, 0f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f, 0f,
            0f, 0f, 1f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
    ),
    CINEMATIC(
        label = "Sinematik",
        swatchColor = Color(0xFF2B6F7E),
        previewTint = Color(0x181B4D5C),
        matrix = floatArrayOf(
            1.08f, 0.02f, -0.04f, 0f, -6f,
            0.01f, 1.02f, 0.02f, 0f, -4f,
            -0.03f, 0.05f, 1.12f, 0f, 4f,
            0f, 0f, 0f, 1f, 0f
        )
    ),
    VIVID(
        label = "Vivid",
        swatchColor = Color(0xFFE86A33),
        previewTint = Color(0x14E86A33),
        matrix = floatArrayOf(
            1.24f, -0.09f, -0.07f, 0f, -4f,
            -0.08f, 1.24f, -0.07f, 0f, -4f,
            -0.08f, -0.09f, 1.26f, 0f, -4f,
            0f, 0f, 0f, 1f, 0f
        )
    ),
    DRAMATIC(
        label = "Dramatis",
        swatchColor = Color(0xFF4A4E69),
        previewTint = Color(0x1F1A1D2B),
        matrix = floatArrayOf(
            1.16f, 0f, 0f, 0f, -18f,
            0f, 1.12f, 0f, 0f, -16f,
            0f, 0f, 1.14f, 0f, -12f,
            0f, 0f, 0f, 1f, 0f
        )
    ),
    WARM(
        label = "Hangat",
        swatchColor = Color(0xFFD99B52),
        previewTint = Color(0x1AD99B52),
        matrix = floatArrayOf(
            1.12f, 0.04f, 0f, 0f, 6f,
            0.02f, 1.03f, 0f, 0f, 2f,
            0f, 0f, 0.88f, 0f, -4f,
            0f, 0f, 0f, 1f, 0f
        )
    ),
    COOL(
        label = "Dingin",
        swatchColor = Color(0xFF568EA6),
        previewTint = Color(0x1A568EA6),
        matrix = floatArrayOf(
            0.92f, 0f, 0.02f, 0f, -2f,
            0f, 1.01f, 0.03f, 0f, 0f,
            0.02f, 0.05f, 1.14f, 0f, 6f,
            0f, 0f, 0f, 1f, 0f
        )
    ),
    FILM(
        label = "Film",
        swatchColor = Color(0xFF7F9172),
        previewTint = Color(0x146A7D5E),
        matrix = floatArrayOf(
            1.04f, 0.04f, -0.02f, 0f, 8f,
            0.01f, 1.03f, 0.01f, 0f, 6f,
            -0.02f, 0.03f, 0.94f, 0f, 10f,
            0f, 0f, 0f, 1f, 0f
        )
    ),
    MONO(
        label = "Monokrom",
        swatchColor = Color(0xFF7A7A82),
        previewTint = Color(0x1E000000),
        matrix = floatArrayOf(
            0.33f, 0.59f, 0.08f, 0f, 0f,
            0.33f, 0.59f, 0.08f, 0f, 0f,
            0.33f, 0.59f, 0.08f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
    ),
    NOIR(
        label = "Noir",
        swatchColor = Color(0xFF28282E),
        previewTint = Color(0x2E000000),
        matrix = floatArrayOf(
            0.40f, 0.72f, 0.10f, 0f, -26f,
            0.40f, 0.72f, 0.10f, 0f, -26f,
            0.40f, 0.72f, 0.10f, 0f, -26f,
            0f, 0f, 0f, 1f, 0f
        )
    )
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
    val minFocusDistance: Float = 0f,
    val hasHardwareAutoExtension: Boolean = false,
    val hasHardwareNightExtension: Boolean = false,
    val hasHardwareHdrExtension: Boolean = false,
    val hasHardwareManualFocus: Boolean = false,
    val ultraWideSupportType: UltraWideSupportType = UltraWideSupportType.NONE,
    val ultraWideCameraId: String? = null,
    val slowMoFpsOptions: List<Int> = emptyList()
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

fun CaptureMode.requiredFeature(): FeatureKey? = when (this) {
    CaptureMode.NIGHT -> FeatureKey.NIGHT_MODE
    CaptureMode.DAYLIGHT -> FeatureKey.HDR_PHOTO
    CaptureMode.SLOMO -> FeatureKey.SLOW_MOTION
    CaptureMode.TIMELAPSE -> FeatureKey.TIME_LAPSE
    CaptureMode.FOCUS -> FeatureKey.MANUAL_FOCUS
    CaptureMode.PRO -> FeatureKey.PRO_MANUAL_CONTROL
    else -> null
}

fun DeviceCapabilityReport.supportsMode(mode: CaptureMode): Boolean =
    mode.requiredFeature()?.let { isUnlocked(it) } ?: true

val TIME_LAPSE_SPEEDS: List<Int> = listOf(2, 5, 10, 15, 30, 60)

val CaptureMode.isVideoUiMode: Boolean
    get() = this == CaptureMode.VIDEO || this == CaptureMode.SLOMO || this == CaptureMode.TIMELAPSE

val CaptureMode.usesVideoPipeline: Boolean
    get() = this == CaptureMode.VIDEO || this == CaptureMode.SLOMO

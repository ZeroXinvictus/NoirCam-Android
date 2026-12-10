package com.noircam.app.data.capability

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.os.Build
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraSelector
import androidx.camera.core.DynamicRange
import androidx.camera.core.Preview
import androidx.camera.extensions.ExtensionMode
import androidx.camera.extensions.ExtensionsManager
import androidx.camera.video.Quality
import androidx.camera.video.Recorder
import com.noircam.app.domain.model.CapabilityState
import com.noircam.app.domain.model.DeviceCapabilityReport
import com.noircam.app.domain.model.FeatureKey
import com.noircam.app.domain.model.SensorHardwareSpec
import java.util.Locale

class HardwareCapabilityEngine(private val context: Context) {

    @OptIn(ExperimentalCamera2Interop::class)
    fun probeCamera(
        cameraInfo: CameraInfo,
        cameraSelector: CameraSelector,
        extensionsManager: ExtensionsManager?,
        isFrontCamera: Boolean
    ): DeviceCapabilityReport {
        val c2Info = Camera2CameraInfo.from(cameraInfo)
        val capabilities = linkedMapOf<FeatureKey, CapabilityState>()

        val hwLevelInt = c2Info.getCameraCharacteristic(
            CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL
        ) ?: CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_LEGACY

        val hwLevelName = when (hwLevelInt) {
            CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_LEVEL_3 -> "LEVEL_3"
            CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_FULL -> "FULL"
            CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_LIMITED -> "LIMITED"
            CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_EXTERNAL -> "EXTERNAL"
            else -> "LEGACY"
        }

        // 1. Video Resolutions via CameraX Recorder VideoCapabilities
        val videoCaps = Recorder.getVideoCapabilities(cameraInfo)
        val supportedQualities = runCatching {
            videoCaps.getSupportedQualities(DynamicRange.SDR)
        }.getOrDefault(emptyList())

        capabilities[FeatureKey.HD_720P] = if (supportedQualities.contains(Quality.HD)) {
            CapabilityState.Unlocked("Profil perekaman 1280x720 didukung sensor.")
        } else {
            CapabilityState.Locked("Sensor tidak melaporkan profil video 720p.")
        }

        capabilities[FeatureKey.FHD_1080P] = if (supportedQualities.contains(Quality.FHD)) {
            CapabilityState.Unlocked("Profil perekaman 1920x1080 Full HD tersedia.")
        } else {
            CapabilityState.Locked("Perangkat tidak mendukung perekaman Full HD 1080p pada lensa ini.")
        }

        capabilities[FeatureKey.UHD_4K] = if (supportedQualities.contains(Quality.UHD)) {
            CapabilityState.Unlocked("Encoder dan sensor mendukung perekaman 3840x2160 (4K UHD).")
        } else {
            CapabilityState.Locked("Sensor atau encoder perangkat tidak mendukung perekaman 4K UHD pada lensa ini.")
        }

        // 2. 60 FPS High Frame Rate via Camera2 AE Target FPS Ranges
        val fpsRanges = c2Info.getCameraCharacteristic(
            CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES
        )
        val supports60Fps = fpsRanges?.any { it.upper >= 60 } == true
        capabilities[FeatureKey.FPS_60] = if (supports60Fps) {
            CapabilityState.Unlocked("Rentang frame rate hingga 60 FPS didukung hardware.")
        } else {
            val maxFps = fpsRanges?.maxOfOrNull { it.upper } ?: 30
            CapabilityState.Locked("Maksimum frame rate sensor pada lensa ini adalah $maxFps FPS.")
        }

        // 3. Live Photo (Motion Photo) - Requires concurrent Preview + ImageCapture + VideoCapture
        val supportsConcurrentStreams = (
            hwLevelInt == CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_FULL ||
                hwLevelInt == CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_LEVEL_3 ||
                hwLevelInt == CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_LIMITED
            ) && supportedQualities.isNotEmpty()

        capabilities[FeatureKey.LIVE_PHOTO] = if (supportsConcurrentStreams) {
            CapabilityState.Unlocked("Mendukung stream simultan Foto + Motion Video (Camera2 $hwLevelName).")
        } else {
            CapabilityState.Locked("Perangkat $hwLevelName tidak mendukung stream simultan untuk Live Photo.")
        }

        // 4. Video Stabilization (EIS) & Optical Stabilization (OIS)
        val videoStabModes = c2Info.getCameraCharacteristic(
            CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES
        ) ?: intArrayOf()
        val hasEis = videoCaps.isStabilizationSupported ||
            videoStabModes.contains(CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_ON)

        capabilities[FeatureKey.VIDEO_STABILIZATION] = if (hasEis) {
            CapabilityState.Unlocked("Electronic Image Stabilization (EIS) aktif pada pipeline video.")
        } else {
            CapabilityState.Locked("Driver kamera tidak menyediakan mode Video Stabilization (EIS).")
        }

        val oisModes = c2Info.getCameraCharacteristic(
            CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION
        ) ?: intArrayOf()
        val hasOis = oisModes.contains(CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_ON)
        capabilities[FeatureKey.OPTICAL_STABILIZATION] = if (hasOis) {
            CapabilityState.Unlocked("Stabilisasi optik fisik (OIS) terdeteksi pada modul lensa.")
        } else {
            CapabilityState.Locked("Modul lensa tidak memiliki aktuator Optical Image Stabilization (OIS).")
        }

        // 5. Preview Stabilization (CameraX 1.4+)
        val previewCaps = Preview.getPreviewCapabilities(cameraInfo)
        val hasPreviewStab = previewCaps.isStabilizationSupported ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                videoStabModes.contains(CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_PREVIEW_STABILIZATION))
        capabilities[FeatureKey.PREVIEW_STABILIZATION] = if (hasPreviewStab) {
            CapabilityState.Unlocked("Stabilisasi live viewfinder didukung langsung oleh hardware.")
        } else {
            CapabilityState.Locked("Perangkat tidak mendukung Preview Stabilization (butuh dukungan HAL/Android 13+).")
        }

        // 6. CameraX Vendor Extensions (HDR & Night Mode)
        val hdrAvailable = extensionsManager?.isExtensionAvailable(cameraSelector, ExtensionMode.HDR) == true
        capabilities[FeatureKey.HDR_PHOTO] = if (hdrAvailable) {
            CapabilityState.Unlocked("Vendor Extension HDR tersedia untuk foto rentang dinamis tinggi.")
        } else {
            CapabilityState.Locked("Pabrikan perangkat tidak membuka ekstensi HDR CameraX pada lensa ini.")
        }

        val nightAvailable = extensionsManager?.isExtensionAvailable(cameraSelector, ExtensionMode.NIGHT) == true
        capabilities[FeatureKey.NIGHT_MODE] = if (nightAvailable) {
            CapabilityState.Unlocked("Vendor Extension Night Engine tersedia untuk pemotretan minim cahaya.")
        } else {
            CapabilityState.Locked("Ekstensi Night Mode bawaan vendor tidak tersedia pada lensa ini.")
        }

        // 7. Pro Manual Control & RAW
        val reqCaps = c2Info.getCameraCharacteristic(
            CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES
        ) ?: intArrayOf()
        val hasManualSensor = reqCaps.contains(CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR)
        val hasRaw = reqCaps.contains(CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_RAW)

        val exposureState = cameraInfo.exposureState
        val supportsPro = hwLevelInt == CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_FULL ||
            hwLevelInt == CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_LEVEL_3 ||
            hasManualSensor ||
            exposureState.isExposureCompensationSupported

        capabilities[FeatureKey.PRO_MANUAL_CONTROL] = if (supportsPro) {
            CapabilityState.Unlocked("Kontrol eksposur dan parameter sensor tersedia (Camera2 $hwLevelName).")
        } else {
            CapabilityState.Locked("Hardware level $hwLevelName tidak mendukung kontrol manual kamera.")
        }

        capabilities[FeatureKey.RAW_CAPTURE] = if (hasRaw) {
            CapabilityState.Unlocked("Sensor mendukung pipeline output RAW DNG tanpa kompresi.")
        } else {
            CapabilityState.Locked("Perangkat tidak mengekspos kapabilitas RAW_SENSOR pada Camera2.")
        }

        // 8. Flash Unit
        capabilities[FeatureKey.FLASH_UNIT] = if (cameraInfo.hasFlashUnit()) {
            CapabilityState.Unlocked("Modul LED Flash terdeteksi dan siap digunakan.")
        } else {
            CapabilityState.Locked("Lensa aktif tidak dilengkapi unit LED Flash.")
        }

        // 9. Zoom Range
        val zoomState = cameraInfo.zoomState.value
        val maxZoom = zoomState?.maxZoomRatio ?: 1.0f
        val minZoom = zoomState?.minZoomRatio ?: 1.0f
        capabilities[FeatureKey.OPTICAL_ZOOM] = if (maxZoom > 1.2f) {
            CapabilityState.Unlocked(String.format(Locale.US, "Rentang zoom %.1fx hingga %.1fx tersedia.", minZoom, maxZoom))
        } else {
            CapabilityState.Locked("Lensa ini tidak mendukung pembesaran zoom dinamis.")
        }

        // 10. Gyroscope / Rotation Sensor for Horizon Leveler
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val hasRotationSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) != null ||
            sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null
        capabilities[FeatureKey.GYRO_HORIZON] = if (hasRotationSensor) {
            CapabilityState.Unlocked("Sensor orientasi aktif untuk garis bantu horizon stabil.")
        } else {
            CapabilityState.Locked("Perangkat tidak memiliki sensor akselerometer atau giroskop.")
        }

        // Sensor Technical Specs
        val pixelArray = c2Info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE)
        val mpText = if (pixelArray != null) {
            val mp = (pixelArray.width.toLong() * pixelArray.height.toLong()) / 1_000_000.0
            String.format(Locale.US, "%.1f MP (%dx%d)", mp, pixelArray.width, pixelArray.height)
        } else {
            "N/A"
        }

        val apertures = c2Info.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_APERTURES)
        val apertureText = apertures?.firstOrNull()?.let { String.format(Locale.US, "f/%.1f", it) } ?: "N/A"

        val focals = c2Info.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
        val focalText = focals?.firstOrNull()?.let { String.format(Locale.US, "%.2f mm", it) } ?: "N/A"

        val expRange = if (exposureState.isExposureCompensationSupported) {
            exposureState.exposureCompensationRange.lower..exposureState.exposureCompensationRange.upper
        } else {
            0..0
        }

        val spec = SensorHardwareSpec(
            cameraId = c2Info.cameraId,
            lensFacingLabel = if (isFrontCamera) "FRONT" else "BACK",
            hardwareLevel = hwLevelName,
            megapixels = mpText,
            aperture = apertureText,
            focalLength = focalText,
            maxZoomRatio = maxZoom,
            minZoomRatio = minZoom,
            exposureRange = expRange,
            exposureStep = exposureState.exposureCompensationStep.toFloat()
        )

        return DeviceCapabilityReport(
            spec = spec,
            capabilities = capabilities,
            isProbing = false
        )
    }
}

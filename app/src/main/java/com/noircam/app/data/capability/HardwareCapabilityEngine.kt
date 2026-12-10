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
import com.noircam.app.domain.model.UltraWideSupportType
import java.util.Locale

class HardwareCapabilityEngine(private val context: Context) {

    @OptIn(ExperimentalCamera2Interop::class)
    fun probeCamera(
        cameraInfo: CameraInfo,
        allCameraInfos: List<CameraInfo>,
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
            CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_3 -> "LEVEL_3"
            CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_FULL -> "FULL"
            CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_LIMITED -> "LIMITED"
            CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_EXTERNAL -> "EXTERNAL"
            else -> "LEGACY"
        }

        // 0. Ultra-Wide 0.5x Detection (Logical Zoom < 0.85x OR Separate Physical Back Lens)
        val zoomState = cameraInfo.zoomState.value
        val maxZoom = zoomState?.maxZoomRatio ?: 1.0f
        val minZoom = zoomState?.minZoomRatio ?: 1.0f

        var ultraWideType = UltraWideSupportType.NONE
        var ultraWideCameraId: String? = null

        if (!isFrontCamera) {
            if (minZoom < 0.85f) {
                ultraWideType = UltraWideSupportType.LOGICAL_ZOOM
            } else {
                // Scan all back cameras to find a dedicated Ultra-Wide sensor with shorter focal length
                val mainFocal = c2Info.getCameraCharacteristic(
                    CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS
                )?.firstOrNull() ?: 4.5f

                var shortestFocal = mainFocal
                for (info in allCameraInfos) {
                    val infoC2 = Camera2CameraInfo.from(info)
                    val facing = infoC2.getCameraCharacteristic(CameraCharacteristics.LENS_FACING)
                    if (facing != CameraCharacteristics.LENS_FACING_BACK) continue
                    if (infoC2.cameraId == c2Info.cameraId) continue

                    val focal = infoC2.getCameraCharacteristic(
                        CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS
                    )?.firstOrNull() ?: continue

                    if (focal < shortestFocal && focal <= mainFocal * 0.78f) {
                        shortestFocal = focal
                        ultraWideCameraId = infoC2.cameraId
                    }
                }
                if (ultraWideCameraId != null) {
                    ultraWideType = UltraWideSupportType.DEDICATED_CAMERA_ID
                }
            }
        }

        capabilities[FeatureKey.ULTRAWIDE_0_5X] = when (ultraWideType) {
            UltraWideSupportType.LOGICAL_ZOOM -> CapabilityState.Unlocked(
                String.format(Locale.US, "Lensa Ultra-Wide %.1fx tersedia via sistem multi-kamera.", minZoom)
            )
            UltraWideSupportType.DEDICATED_CAMERA_ID -> CapabilityState.Unlocked(
                "Lensa Ultra-Wide 0.5x terdeteksi (Kamera ID $ultraWideCameraId)."
            )
            UltraWideSupportType.NONE -> CapabilityState.Locked(
                if (isFrontCamera) {
                    "Mode Ultra-Wide 0.5x hanya tersedia pada kamera belakang."
                } else {
                    "Perangkat tidak mengekspos lensa Ultra-Wide 0.5x ke Camera2 API."
                }
            )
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
            CapabilityState.Locked("Sensor atau encoder tidak mendukung 4K UHD pada lensa ini.")
        }

        // 2. 60 FPS High Frame Rate
        val fpsRanges = c2Info.getCameraCharacteristic(
            CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES
        )
        val supports60Fps = fpsRanges?.any { it.upper >= 60 } == true
        capabilities[FeatureKey.FPS_60] = if (supports60Fps) {
            CapabilityState.Unlocked("Frame rate hingga 60 fps didukung hardware.")
        } else {
            val maxFps = fpsRanges?.maxOfOrNull { it.upper } ?: 30
            CapabilityState.Locked("Maksimum frame rate pada lensa ini adalah $maxFps fps.")
        }

        // 3. Live Photo (3-second Motion Photo)
        val supportsConcurrentStreams = (
            hwLevelInt == CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_FULL ||
                hwLevelInt == CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_3 ||
                hwLevelInt == CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_LIMITED
            ) && supportedQualities.isNotEmpty()

        capabilities[FeatureKey.LIVE_PHOTO] = if (supportsConcurrentStreams) {
            CapabilityState.Unlocked("Live Photo 3 detik (Motion Photo) didukung penuh.")
        } else {
            CapabilityState.Locked("Perangkat $hwLevelName tidak mendukung stream simultan Live Photo.")
        }

        // 4. Stabilization (EIS / OIS / Preview)
        val videoStabModes = c2Info.getCameraCharacteristic(
            CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES
        ) ?: intArrayOf()
        val hasEis = videoCaps.isStabilizationSupported ||
            videoStabModes.contains(CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_ON)

        capabilities[FeatureKey.VIDEO_STABILIZATION] = if (hasEis) {
            CapabilityState.Unlocked("Electronic Image Stabilization (EIS) tersedia.")
        } else {
            CapabilityState.Locked("Driver kamera tidak menyediakan Video Stabilization (EIS).")
        }

        val oisModes = c2Info.getCameraCharacteristic(
            CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION
        ) ?: intArrayOf()
        val hasOis = oisModes.contains(CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_ON)
        capabilities[FeatureKey.OPTICAL_STABILIZATION] = if (hasOis) {
            CapabilityState.Unlocked("Stabilisasi optik fisik (OIS) terdeteksi.")
        } else {
            CapabilityState.Locked("Modul lensa tidak memiliki aktuator OIS.")
        }

        val previewCaps = Preview.getPreviewCapabilities(cameraInfo)
        val hasPreviewStab = previewCaps.isStabilizationSupported ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                videoStabModes.contains(CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_PREVIEW_STABILIZATION))
        capabilities[FeatureKey.PREVIEW_STABILIZATION] = if (hasPreviewStab) {
            CapabilityState.Unlocked("Stabilisasi viewfinder langsung tersedia.")
        } else {
            CapabilityState.Locked("Preview Stabilization tidak didukung pada perangkat ini.")
        }

        // 5. Vendor Extensions (HDR & Night Mode)
        val hdrAvailable = extensionsManager?.isExtensionAvailable(cameraSelector, ExtensionMode.HDR) == true
        capabilities[FeatureKey.HDR_PHOTO] = if (hdrAvailable) {
            CapabilityState.Unlocked("Vendor Extension HDR tersedia untuk foto jernih.")
        } else {
            CapabilityState.Locked("Pabrikan perangkat tidak membuka ekstensi HDR CameraX.")
        }

        val nightAvailable = extensionsManager?.isExtensionAvailable(cameraSelector, ExtensionMode.NIGHT) == true
        capabilities[FeatureKey.NIGHT_MODE] = if (nightAvailable) {
            CapabilityState.Unlocked("Vendor Extension Mode Malam tersedia.")
        } else {
            CapabilityState.Locked("Ekstensi Mode Malam bawaan vendor tidak tersedia pada lensa ini.")
        }

        // 6. Pro Manual Control & RAW
        val reqCaps = c2Info.getCameraCharacteristic(
            CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES
        ) ?: intArrayOf()
        val hasManualSensor = reqCaps.contains(CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR)
        val hasRaw = reqCaps.contains(CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_RAW)

        val exposureState = cameraInfo.exposureState
        val supportsPro = hwLevelInt == CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_FULL ||
            hwLevelInt == CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_3 ||
            hasManualSensor ||
            exposureState.isExposureCompensationSupported

        capabilities[FeatureKey.PRO_MANUAL_CONTROL] = if (supportsPro) {
            CapabilityState.Unlocked("Kontrol eksposur dan parameter Pro tersedia ($hwLevelName).")
        } else {
            CapabilityState.Locked("Hardware level $hwLevelName tidak mendukung kontrol Pro.")
        }

        capabilities[FeatureKey.RAW_CAPTURE] = if (hasRaw) {
            CapabilityState.Unlocked("Sensor mendukung output RAW DNG.")
        } else {
            CapabilityState.Locked("Perangkat tidak mengekspos RAW_SENSOR pada Camera2.")
        }

        // 7. Flash Unit
        capabilities[FeatureKey.FLASH_UNIT] = if (cameraInfo.hasFlashUnit()) {
            CapabilityState.Unlocked("LED Flash tersedia.")
        } else {
            CapabilityState.Locked("Lensa aktif tidak dilengkapi LED Flash.")
        }

        // 8. Zoom Range
        capabilities[FeatureKey.OPTICAL_ZOOM] = if (maxZoom > 1.2f) {
            CapabilityState.Unlocked(String.format(Locale.US, "Rentang zoom %.1fx hingga %.1fx.", minZoom, maxZoom))
        } else {
            CapabilityState.Locked("Lensa tidak mendukung pembesaran zoom.")
        }

        // 9. Horizon Sensor
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val hasRotationSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) != null ||
            sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null
        capabilities[FeatureKey.GYRO_HORIZON] = if (hasRotationSensor) {
            CapabilityState.Unlocked("Sensor orientasi aktif untuk garis bantu horizon.")
        } else {
            CapabilityState.Locked("Sensor akselerometer tidak tersedia.")
        }

        // Sensor Specs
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
            lensFacingLabel = if (isFrontCamera) "Depan" else "Belakang",
            hardwareLevel = hwLevelName,
            megapixels = mpText,
            aperture = apertureText,
            focalLength = focalText,
            maxZoomRatio = maxZoom,
            minZoomRatio = minZoom,
            exposureRange = expRange,
            exposureStep = exposureState.exposureCompensationStep.toFloat(),
            ultraWideSupportType = ultraWideType,
            ultraWideCameraId = ultraWideCameraId
        )

        return DeviceCapabilityReport(
            spec = spec,
            capabilities = capabilities,
            isProbing = false
        )
    }
}

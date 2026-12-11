package com.noircam.app.data.capability

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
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

        val zoomState = cameraInfo.zoomState.value
        val maxZoom = zoomState?.maxZoomRatio ?: 1.0f
        val minZoom = zoomState?.minZoomRatio ?: 1.0f

        var ultraWideType = UltraWideSupportType.NONE
        var ultraWideCameraId: String? = null

        if (!isFrontCamera) {
            if (minZoom < 0.85f) {
                ultraWideType = UltraWideSupportType.LOGICAL_ZOOM
            } else {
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

                    if (focal < shortestFocal && focal <= mainFocal * 0.80f) {
                        shortestFocal = focal
                        ultraWideCameraId = infoC2.cameraId
                    }
                }

                if (ultraWideCameraId == null) {
                    val camManager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
                    val ids = runCatching { camManager?.cameraIdList }.getOrNull().orEmpty()
                    val selectableIds = allCameraInfos.map { Camera2CameraInfo.from(it).cameraId }.toSet()
                    for (id in ids) {
                        if (id == c2Info.cameraId || id !in selectableIds) continue
                        val chars = runCatching { camManager?.getCameraCharacteristics(id) }.getOrNull() ?: continue
                        val facing = chars.get(CameraCharacteristics.LENS_FACING)
                        if (facing != CameraCharacteristics.LENS_FACING_BACK) continue
                        val focal = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
                            ?.firstOrNull() ?: continue
                        if (focal < shortestFocal && focal <= mainFocal * 0.80f) {
                            shortestFocal = focal
                            ultraWideCameraId = id
                        }
                    }
                }

                if (ultraWideCameraId != null) {
                    ultraWideType = UltraWideSupportType.DEDICATED_CAMERA_ID
                }
            }
        }

        capabilities[FeatureKey.ULTRAWIDE_0_5X] = when (ultraWideType) {
            UltraWideSupportType.LOGICAL_ZOOM -> CapabilityState.Unlocked(
                String.format(Locale.US, "Lensa Ultra-Wide %.1fx aktif via multi-kamera.", minZoom)
            )
            UltraWideSupportType.DEDICATED_CAMERA_ID -> CapabilityState.Unlocked(
                "Lensa Ultra-Wide 0.5x terdeteksi pada Kamera ID $ultraWideCameraId."
            )
            UltraWideSupportType.NONE -> CapabilityState.Locked(
                if (isFrontCamera) {
                    "Mode 0.5x hanya tersedia pada kamera belakang."
                } else {
                    "Perangkat tidak mengekspos lensa Ultra-Wide 0.5x ke Camera2 API."
                }
            )
        }

        val videoCaps = Recorder.getVideoCapabilities(cameraInfo)
        val supportedQualities = runCatching {
            videoCaps.getSupportedQualities(DynamicRange.SDR)
        }.getOrDefault(emptyList())

        capabilities[FeatureKey.HD_720P] = if (supportedQualities.contains(Quality.HD)) {
            CapabilityState.Unlocked("Perekaman video HD 720p didukung sensor.")
        } else {
            CapabilityState.Locked("Sensor tidak melaporkan profil 720p.")
        }

        capabilities[FeatureKey.FHD_1080P] = if (supportedQualities.contains(Quality.FHD)) {
            CapabilityState.Unlocked("Perekaman Full HD 1080p tersedia.")
        } else {
            CapabilityState.Locked("Lensa ini tidak mendukung Full HD 1080p.")
        }

        capabilities[FeatureKey.UHD_4K] = if (supportedQualities.contains(Quality.UHD)) {
            CapabilityState.Unlocked("Perekaman 4K UHD (3840x2160) didukung hardware.")
        } else {
            CapabilityState.Locked("Sensor atau encoder tidak mendukung 4K UHD pada lensa ini.")
        }

        val fpsRanges = c2Info.getCameraCharacteristic(
            CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES
        )
        val supports60Fps = fpsRanges?.any { it.upper >= 60 } == true
        capabilities[FeatureKey.FPS_60] = if (supports60Fps) {
            CapabilityState.Unlocked("Rekaman halus 60 fps didukung hardware.")
        } else {
            val maxFps = fpsRanges?.maxOfOrNull { it.upper } ?: 30
            CapabilityState.Locked("Maksimum frame rate lensa ini adalah $maxFps fps.")
        }

        val slowMoOptions = listOf(120, 240).filter { target ->
            fpsRanges?.any { it.upper >= target } == true
        }
        capabilities[FeatureKey.SLOW_MOTION] = if (slowMoOptions.isNotEmpty() && supportedQualities.isNotEmpty()) {
            CapabilityState.Unlocked("Slo-Mo ${slowMoOptions.joinToString("/")} fps didukung hardware.")
        } else {
            CapabilityState.Locked("Lensa ini tidak mendukung rekaman 120/240 fps.")
        }

        capabilities[FeatureKey.TIME_LAPSE] = CapabilityState.Unlocked("Time-Lapse didukung semua perangkat.")

        capabilities[FeatureKey.LIVE_PHOTO] = if (supportedQualities.isNotEmpty()) {
            CapabilityState.Unlocked("Live Photo 3 detik ala iPhone aktif (Motion Photo).")
        } else {
            CapabilityState.Locked("Encoder video tidak tersedia untuk Live Photo.")
        }

        val autoExtAvailable = extensionsManager?.isExtensionAvailable(cameraSelector, ExtensionMode.AUTO) == true
        capabilities[FeatureKey.AI_PHOTO_ENGINE] = CapabilityState.Unlocked(
            if (autoExtAvailable) {
                "AI Foto aktif (Hardware Auto Extension + Computational Sharpness & Tone)."
            } else {
                "AI Foto aktif (On-Device Auto-Tone, Vibrance & Unsharp Mask HD)."
            }
        )

        val videoStabModes = c2Info.getCameraCharacteristic(
            CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES
        ) ?: intArrayOf()
        val hasEis = videoCaps.isStabilizationSupported ||
            videoStabModes.contains(CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_ON)

        capabilities[FeatureKey.VIDEO_STABILIZATION] = if (hasEis) {
            CapabilityState.Unlocked("Stabilisasi video elektronik (EIS) aktif.")
        } else {
            CapabilityState.Locked("Driver kamera tidak menyediakan EIS.")
        }

        val oisModes = c2Info.getCameraCharacteristic(
            CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION
        ) ?: intArrayOf()
        val hasOis = oisModes.contains(CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_ON)
        capabilities[FeatureKey.OPTICAL_STABILIZATION] = if (hasOis) {
            CapabilityState.Unlocked("Stabilisasi optik fisik (OIS) aktif pada lensa.")
        } else {
            CapabilityState.Locked("Modul lensa tidak memiliki aktuator OIS.")
        }

        val previewCaps = Preview.getPreviewCapabilities(cameraInfo)
        val hasPreviewStab = previewCaps.isStabilizationSupported ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                videoStabModes.contains(CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_PREVIEW_STABILIZATION))
        capabilities[FeatureKey.PREVIEW_STABILIZATION] = if (hasPreviewStab) {
            CapabilityState.Unlocked("Stabilisasi live viewfinder didukung hardware.")
        } else {
            CapabilityState.Locked("Preview Stabilization tidak didukung perangkat ini.")
        }

        val hdrAvailable = extensionsManager?.isExtensionAvailable(cameraSelector, ExtensionMode.HDR) == true
        capabilities[FeatureKey.HDR_PHOTO] = if (hdrAvailable) {
            CapabilityState.Unlocked("Mode Siang aktif dengan Hardware HDR Extension.")
        } else {
            CapabilityState.Locked("Perangkat tidak menyediakan Hardware HDR Extension.")
        }

        val nightAvailable = extensionsManager?.isExtensionAvailable(cameraSelector, ExtensionMode.NIGHT) == true
        capabilities[FeatureKey.NIGHT_MODE] = if (nightAvailable) {
            CapabilityState.Unlocked("Mode Malam aktif dengan Hardware Night Extension.")
        } else {
            CapabilityState.Locked("Perangkat tidak menyediakan Hardware Night Extension.")
        }

        val minFocusDist = c2Info.getCameraCharacteristic(
            CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE
        ) ?: 0f
        val reqCaps = c2Info.getCameraCharacteristic(
            CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES
        ) ?: intArrayOf()
        val hasManualSensor = reqCaps.contains(CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR)
        val hasRaw = reqCaps.contains(CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_RAW)
        val hasHardwareManualFocus = minFocusDist > 0f &&
            (hwLevelInt == CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_FULL ||
                hwLevelInt == CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_3 ||
                hasManualSensor)

        capabilities[FeatureKey.MANUAL_FOCUS] = if (hasHardwareManualFocus) {
            CapabilityState.Unlocked("Mode Fokus mendukung jarak lensa manual hardware & AE/AF Lock.")
        } else {
            CapabilityState.Locked("Lensa tidak mendukung pengaturan jarak fokus manual.")
        }

        val exposureState = cameraInfo.exposureState
        val supportsPro = hwLevelInt == CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_FULL ||
            hwLevelInt == CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_3 ||
            hasManualSensor ||
            exposureState.isExposureCompensationSupported

        capabilities[FeatureKey.PRO_MANUAL_CONTROL] = if (supportsPro) {
            CapabilityState.Unlocked("Kontrol Pro (EV & White Balance) tersedia ($hwLevelName).")
        } else {
            CapabilityState.Locked("Hardware level $hwLevelName tidak mendukung kontrol Pro.")
        }

        capabilities[FeatureKey.RAW_CAPTURE] = if (hasRaw) {
            CapabilityState.Unlocked("Sensor mendukung kapabilitas RAW DNG.")
        } else {
            CapabilityState.Locked("Perangkat tidak mengekspos RAW_SENSOR pada Camera2.")
        }

        capabilities[FeatureKey.FLASH_UNIT] = if (cameraInfo.hasFlashUnit()) {
            CapabilityState.Unlocked("LED Flash siap digunakan.")
        } else {
            CapabilityState.Locked("Lensa aktif tidak dilengkapi LED Flash.")
        }

        capabilities[FeatureKey.OPTICAL_ZOOM] = if (maxZoom > 1.2f) {
            CapabilityState.Unlocked(String.format(Locale.US, "Rentang zoom %.1fx hingga %.1fx.", minZoom, maxZoom))
        } else {
            CapabilityState.Locked("Lensa tidak mendukung pembesaran zoom.")
        }

        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val hasRotationSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) != null ||
            sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null
        capabilities[FeatureKey.GYRO_HORIZON] = if (hasRotationSensor) {
            CapabilityState.Unlocked("Sensor orientasi aktif untuk garis horizon.")
        } else {
            CapabilityState.Locked("Sensor akselerometer tidak tersedia.")
        }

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
            minFocusDistance = minFocusDist,
            hasHardwareAutoExtension = autoExtAvailable,
            hasHardwareNightExtension = nightAvailable,
            hasHardwareHdrExtension = hdrAvailable,
            hasHardwareManualFocus = hasHardwareManualFocus,
            ultraWideSupportType = ultraWideType,
            ultraWideCameraId = ultraWideCameraId,
            slowMoFpsOptions = slowMoOptions
        )

        return DeviceCapabilityReport(
            spec = spec,
            capabilities = capabilities,
            isProbing = false
        )
    }
}

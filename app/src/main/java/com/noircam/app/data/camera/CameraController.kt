package com.noircam.app.data.camera

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.camera2.CaptureRequest
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Range
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.extensions.ExtensionMode
import androidx.camera.extensions.ExtensionsManager
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.noircam.app.data.capability.HardwareCapabilityEngine
import com.noircam.app.domain.model.AspectRatioOption
import com.noircam.app.domain.model.CameraUiState
import com.noircam.app.domain.model.CaptureMode
import com.noircam.app.domain.model.DeviceCapabilityReport
import com.noircam.app.domain.model.FeatureKey
import com.noircam.app.domain.model.FlashOption
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.TimeUnit

class CameraController(
    private val context: Context,
    private val capabilityEngine: HardwareCapabilityEngine
) {
    private var cameraProvider: ProcessCameraProvider? = null
    private var extensionsManager: ExtensionsManager? = null
    private var activeCamera: Camera? = null
    private var imageCapture: ImageCapture? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var activeRecording: Recording? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    fun initialize(onReady: () -> Unit, onError: (String) -> Unit) {
        val providerFuture = ProcessCameraProvider.getInstance(context)
        val mainExecutor = ContextCompat.getMainExecutor(context)

        providerFuture.addListener({
            try {
                val provider = providerFuture.get()
                cameraProvider = provider
                val extFuture = ExtensionsManager.getInstanceAsync(context, provider)
                extFuture.addListener({
                    extensionsManager = runCatching { extFuture.get() }.getOrNull()
                    onReady()
                }, mainExecutor)
            } catch (e: Exception) {
                onError("Gagal menginisialisasi sistem kamera: ${e.localizedMessage}")
            }
        }, mainExecutor)
    }

    @OptIn(ExperimentalCamera2Interop::class)
    fun bindCamera(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        state: CameraUiState,
        onCapabilitiesProbed: (DeviceCapabilityReport) -> Unit,
        onLivePhotoFallback: () -> Unit,
        onError: (String) -> Unit
    ) {
        val provider = cameraProvider ?: return

        val baseSelector = if (state.isFrontCamera) {
            CameraSelector.DEFAULT_FRONT_CAMERA
        } else {
            CameraSelector.DEFAULT_BACK_CAMERA
        }

        if (!provider.hasCamera(baseSelector)) {
            onError("Kamera yang dipilih tidak tersedia di perangkat ini.")
            return
        }

        try {
            provider.unbindAll()

            // Probe hardware on base camera first for accurate Lock/Unlock states
            val probePreview = Preview.Builder().build()
            val probeCamera = provider.bindToLifecycle(lifecycleOwner, baseSelector, probePreview)
            val report = capabilityEngine.probeCamera(
                cameraInfo = probeCamera.cameraInfo,
                cameraSelector = baseSelector,
                extensionsManager = extensionsManager,
                isFrontCamera = state.isFrontCamera
            )
            onCapabilitiesProbed(report)
            provider.unbindAll()

            val effectiveSelector = resolveCameraSelector(baseSelector, state, report)

            val aspectRatioStrategy = when (state.aspectRatio) {
                AspectRatioOption.RATIO_4_3 -> AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY
                AspectRatioOption.RATIO_16_9 -> AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY
            }
            val resolutionSelector = ResolutionSelector.Builder()
                .setAspectRatioStrategy(aspectRatioStrategy)
                .build()

            val oisUnlocked = report.isUnlocked(FeatureKey.OPTICAL_STABILIZATION)
            val eisUnlocked = report.isUnlocked(FeatureKey.VIDEO_STABILIZATION)
            val prevStabUnlocked = report.isUnlocked(FeatureKey.PREVIEW_STABILIZATION)
            val fps60Unlocked = report.isUnlocked(FeatureKey.FPS_60)

            val previewBuilder = Preview.Builder()
                .setResolutionSelector(resolutionSelector)

            if (state.stabilizationEnabled && prevStabUnlocked) {
                previewBuilder.setPreviewStabilizationEnabled(true)
            }

            val previewInterop = Camera2Interop.Extender(previewBuilder)
            if (state.stabilizationEnabled && oisUnlocked) {
                previewInterop.setCaptureRequestOption(
                    CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE,
                    CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_ON
                )
            }
            if (state.captureMode == CaptureMode.VIDEO && state.selectedFrameRate.fps == 60 && fps60Unlocked) {
                previewInterop.setCaptureRequestOption(
                    CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE,
                    Range(60, 60)
                )
            }

            val preview = previewBuilder.build().also {
                it.surfaceProvider = previewView.surfaceProvider
            }

            val imageCaptureBuilder = ImageCapture.Builder()
                .setResolutionSelector(resolutionSelector)
                .setCaptureMode(
                    if (state.highQualityPhoto) {
                        ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY
                    } else {
                        ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY
                    }
                )
                .setFlashMode(mapFlashMode(state.flashOption, report.isUnlocked(FeatureKey.FLASH_UNIT)))

            if (state.stabilizationEnabled && oisUnlocked) {
                Camera2Interop.Extender(imageCaptureBuilder).setCaptureRequestOption(
                    CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE,
                    CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_ON
                )
            }
            val imgCapture = imageCaptureBuilder.build()
            imageCapture = imgCapture

            val wantLivePhotoStream = state.captureMode == CaptureMode.PHOTO &&
                state.livePhotoEnabled &&
                report.isUnlocked(FeatureKey.LIVE_PHOTO) &&
                !state.hdrEnabled &&
                !state.nightModeEnabled

            when {
                state.captureMode == CaptureMode.VIDEO -> {
                    val targetQuality = if (report.isUnlocked(state.selectedResolution.featureKey)) {
                        state.selectedResolution.cameraXQuality
                    } else if (report.isUnlocked(FeatureKey.FHD_1080P)) {
                        Quality.FHD
                    } else {
                        Quality.HD
                    }

                    val qualitySelector = QualitySelector.from(
                        targetQuality,
                        FallbackStrategy.lowerQualityOrHigherThan(Quality.HD)
                    )

                    val recorder = Recorder.Builder()
                        .setQualitySelector(qualitySelector)
                        .build()

                    val videoBuilder = VideoCapture.Builder(recorder)
                    if (state.stabilizationEnabled && eisUnlocked) {
                        videoBuilder.setVideoStabilizationEnabled(true)
                    }
                    if (state.selectedFrameRate.fps == 60 && fps60Unlocked) {
                        videoBuilder.setTargetFrameRate(Range(60, 60))
                    } else {
                        videoBuilder.setTargetFrameRate(Range(30, 30))
                    }

                    val vidCapture = videoBuilder.build()
                    videoCapture = vidCapture

                    activeCamera = provider.bindToLifecycle(
                        lifecycleOwner,
                        effectiveSelector,
                        preview,
                        vidCapture
                    )
                }

                wantLivePhotoStream -> {
                    // Concurrent 3-stream binding: Preview + ImageCapture + HD VideoCapture for Motion Photo
                    val liveRecorder = Recorder.Builder()
                        .setQualitySelector(
                            QualitySelector.from(
                                Quality.HD,
                                FallbackStrategy.lowerQualityOrHigherThan(Quality.SD)
                            )
                        )
                        .build()

                    val liveVideoBuilder = VideoCapture.Builder(liveRecorder)
                    if (state.stabilizationEnabled && eisUnlocked) {
                        liveVideoBuilder.setVideoStabilizationEnabled(true)
                    }
                    val liveVidCapture = liveVideoBuilder.build()

                    try {
                        activeCamera = provider.bindToLifecycle(
                            lifecycleOwner,
                            baseSelector,
                            preview,
                            imgCapture,
                            liveVidCapture
                        )
                        videoCapture = liveVidCapture
                    } catch (_: Exception) {
                        // Graceful fallback if OEM HAL rejects 3 concurrent surfaces
                        provider.unbindAll()
                        videoCapture = null
                        activeCamera = provider.bindToLifecycle(
                            lifecycleOwner,
                            effectiveSelector,
                            preview,
                            imgCapture
                        )
                        onLivePhotoFallback()
                    }
                }

                else -> {
                    videoCapture = null
                    activeCamera = provider.bindToLifecycle(
                        lifecycleOwner,
                        effectiveSelector,
                        preview,
                        imgCapture
                    )
                }
            }

            applyZoom(state.zoomRatio)
            applyExposure(state.exposureIndex)
        } catch (e: Exception) {
            onError("Gagal menghubungkan kamera: ${e.localizedMessage}")
        }
    }

    private fun resolveCameraSelector(
        baseSelector: CameraSelector,
        state: CameraUiState,
        report: DeviceCapabilityReport
    ): CameraSelector {
        if (state.captureMode == CaptureMode.VIDEO || state.livePhotoEnabled) return baseSelector
        val ext = extensionsManager ?: return baseSelector

        return when {
            state.nightModeEnabled && report.isUnlocked(FeatureKey.NIGHT_MODE) -> {
                ext.getExtensionEnabledCameraSelector(baseSelector, ExtensionMode.NIGHT)
            }
            state.hdrEnabled && report.isUnlocked(FeatureKey.HDR_PHOTO) -> {
                ext.getExtensionEnabledCameraSelector(baseSelector, ExtensionMode.HDR)
            }
            else -> baseSelector
        }
    }

    private fun mapFlashMode(option: FlashOption, flashUnlocked: Boolean): Int {
        if (!flashUnlocked) return ImageCapture.FLASH_MODE_OFF
        return when (option) {
            FlashOption.OFF -> ImageCapture.FLASH_MODE_OFF
            FlashOption.AUTO -> ImageCapture.FLASH_MODE_AUTO
            FlashOption.ON -> ImageCapture.FLASH_MODE_ON
        }
    }

    fun capturePhoto(
        onSaved: (Uri?) -> Unit,
        onError: (String) -> Unit
    ) {
        val capture = imageCapture ?: run {
            onError("Modul foto belum siap.")
            return
        }

        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(System.currentTimeMillis())
        val contentValues = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "NOIRCAM_$timestamp")
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "DCIM/NoirCam")
            }
        }

        val outputOptions = ImageCapture.OutputFileOptions.Builder(
            context.contentResolver,
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            contentValues
        ).build()

        capture.takePicture(
            outputOptions,
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    onSaved(outputFileResults.savedUri)
                }

                override fun onError(exception: ImageCaptureException) {
                    onError("Gagal menyimpan foto: ${exception.localizedMessage}")
                }
            }
        )
    }

    /**
     * Captures a high-resolution JPEG alongside a 2.2-second stabilized motion clip,
     * then muxes them into a single Google Motion Photo (Live Photo) JPEG in DCIM/NoirCam.
     */
    fun captureLivePhoto(
        onSaved: (Uri?) -> Unit,
        onError: (String) -> Unit
    ) {
        val capture = imageCapture
        val vidCapture = videoCapture
        if (capture == null || vidCapture == null) {
            capturePhoto(onSaved, onError)
            return
        }

        val tempJpeg = File(context.cacheDir, "live_still_${System.currentTimeMillis()}.jpg")
        val tempMp4 = File(context.cacheDir, "live_clip_${System.currentTimeMillis()}.mp4")
        val mainExecutor = ContextCompat.getMainExecutor(context)

        var stillDone = false
        var videoDone = false
        var failed = false

        fun tryFinalize() {
            if (failed || !stillDone || !videoDone) return
            try {
                val uri = MotionPhotoMuxer.saveMotionPhoto(context, tempJpeg, tempMp4)
                tempJpeg.delete()
                tempMp4.delete()
                if (uri != null) {
                    onSaved(uri)
                } else {
                    onError("Gagal menyatukan Live Photo.")
                }
            } catch (e: Exception) {
                tempJpeg.delete()
                tempMp4.delete()
                onError("Gagal menyimpan Live Photo: ${e.localizedMessage}")
            }
        }

        val hasAudioPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        val fileOutput = FileOutputOptions.Builder(tempMp4).build()
        val pendingRec = vidCapture.output.prepareRecording(context, fileOutput).apply {
            if (hasAudioPermission) {
                withAudioEnabled()
            }
        }

        var liveRecording: Recording? = null
        liveRecording = pendingRec.start(mainExecutor) { event ->
            when (event) {
                is VideoRecordEvent.Start -> {
                    // Capture the high-res still frame shortly after motion clip begins
                    mainHandler.postDelayed({
                        val jpegOut = ImageCapture.OutputFileOptions.Builder(tempJpeg).build()
                        capture.takePicture(
                            jpegOut,
                            mainExecutor,
                            object : ImageCapture.OnImageSavedCallback {
                                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                    stillDone = true
                                    tryFinalize()
                                }

                                override fun onError(exception: ImageCaptureException) {
                                    failed = true
                                    liveRecording?.stop()
                                    tempJpeg.delete()
                                    tempMp4.delete()
                                    onError("Gagal mengambil frame foto Live: ${exception.localizedMessage}")
                                }
                            }
                        )
                    }, 350L)

                    // Stop motion clip after 2.2 seconds total
                    mainHandler.postDelayed({
                        liveRecording?.stop()
                    }, 2200L)
                }

                is VideoRecordEvent.Finalize -> {
                    if (event.hasError() && !failed) {
                        failed = true
                        tempJpeg.delete()
                        tempMp4.delete()
                        onError("Gagal merekam klip Live Photo (kode ${event.error}).")
                    } else {
                        videoDone = true
                        tryFinalize()
                    }
                }
            }
        }
    }

    fun toggleVideoRecording(
        onRecordingStarted: () -> Unit,
        onDurationTick: (Long) -> Unit,
        onRecordingFinalized: (Uri?, String?) -> Unit
    ) {
        val existing = activeRecording
        if (existing != null) {
            existing.stop()
            activeRecording = null
            return
        }

        val vidCapture = videoCapture ?: run {
            onRecordingFinalized(null, "Modul video belum siap.")
            return
        }

        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(System.currentTimeMillis())
        val contentValues = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "NOIRCAM_VID_$timestamp")
            put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, "DCIM/NoirCam")
            }
        }

        val mediaStoreOutput = MediaStoreOutputOptions.Builder(
            context.contentResolver,
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        ).setContentValues(contentValues).build()

        val hasAudioPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        val pending = vidCapture.output.prepareRecording(context, mediaStoreOutput).apply {
            if (hasAudioPermission) {
                withAudioEnabled()
            }
        }

        activeRecording = pending.start(ContextCompat.getMainExecutor(context)) { event ->
            when (event) {
                is VideoRecordEvent.Start -> onRecordingStarted()
                is VideoRecordEvent.Status -> {
                    val seconds = TimeUnit.NANOSECONDS.toSeconds(event.recordingStats.recordedDurationNanos)
                    onDurationTick(seconds)
                }
                is VideoRecordEvent.Finalize -> {
                    activeRecording = null
                    if (event.hasError()) {
                        onRecordingFinalized(null, "Rekaman berakhir dengan kode error ${event.error}.")
                    } else {
                        onRecordingFinalized(event.outputResults.outputUri, null)
                    }
                }
            }
        }
    }

    fun applyZoom(ratio: Float) {
        val camera = activeCamera ?: return
        val zoomState = camera.cameraInfo.zoomState.value ?: return
        val clamped = ratio.coerceIn(zoomState.minZoomRatio, zoomState.maxZoomRatio)
        camera.cameraControl.setZoomRatio(clamped)
    }

    fun applyExposure(index: Int) {
        val camera = activeCamera ?: return
        val expState = camera.cameraInfo.exposureState
        if (!expState.isExposureCompensationSupported) return
        val clamped = index.coerceIn(
            expState.exposureCompensationRange.lower,
            expState.exposureCompensationRange.upper
        )
        camera.cameraControl.setExposureCompensationIndex(clamped)
    }

    fun tapToFocus(previewView: PreviewView, x: Float, y: Float) {
        val camera = activeCamera ?: return
        val factory = previewView.meteringPointFactory
        val point = factory.createPoint(x, y)
        val action = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE)
            .setAutoCancelDuration(3, TimeUnit.SECONDS)
            .build()
        camera.cameraControl.startFocusAndMetering(action)
    }

    fun setTorchForVideo(enabled: Boolean) {
        val camera = activeCamera ?: return
        if (camera.cameraInfo.hasFlashUnit()) {
            camera.cameraControl.enableTorch(enabled)
        }
    }

    fun release() {
        mainHandler.removeCallbacksAndMessages(null)
        activeRecording?.stop()
        activeRecording = null
        cameraProvider?.unbindAll()
    }
}

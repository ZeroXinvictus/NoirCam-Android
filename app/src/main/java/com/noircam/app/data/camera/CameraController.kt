package com.noircam.app.data.camera

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.camera2.CaptureRequest
import android.net.Uri
import android.media.MediaActionSound
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Range
import android.util.Size
import android.view.Surface
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.CaptureRequestOptions
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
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
import com.noircam.app.domain.model.CameraFilter
import com.noircam.app.domain.model.CameraUiState
import com.noircam.app.domain.model.CaptureMode
import com.noircam.app.domain.model.DeviceCapabilityReport
import com.noircam.app.domain.model.FeatureKey
import com.noircam.app.domain.model.FlashOption
import com.noircam.app.domain.model.UltraWideSupportType
import com.noircam.app.domain.model.WhiteBalancePreset
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.Executors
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
    private val cachedReports = mutableMapOf<Boolean, DeviceCapabilityReport>()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val postProcessExecutor = Executors.newFixedThreadPool(2)
    private var captureRotation = Surface.ROTATION_0
    private val sound = MediaActionSound().apply {
        load(MediaActionSound.SHUTTER_CLICK)
        load(MediaActionSound.START_VIDEO_RECORDING)
        load(MediaActionSound.STOP_VIDEO_RECORDING)
    }

    fun setCaptureRotation(rotation: Int) {
        captureRotation = rotation
        imageCapture?.targetRotation = rotation
        videoCapture?.targetRotation = rotation
    }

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
                onError("Gagal menginisialisasi kamera: ${e.localizedMessage}")
            }
        }, mainExecutor)
    }

    @OptIn(ExperimentalCamera2Interop::class)
    fun bindCamera(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        state: CameraUiState,
        onCapabilitiesProbed: (DeviceCapabilityReport) -> Unit,
        onError: (String) -> Unit
    ) {
        val provider = cameraProvider ?: return

        val mainBaseSelector = if (state.isFrontCamera) {
            CameraSelector.DEFAULT_FRONT_CAMERA
        } else {
            CameraSelector.DEFAULT_BACK_CAMERA
        }

        if (!provider.hasCamera(mainBaseSelector)) {
            onError("Kamera yang dipilih tidak tersedia di perangkat ini.")
            return
        }

        try {
            val report = cachedReports[state.isFrontCamera] ?: run {
                provider.unbindAll()
                val probePreview = Preview.Builder().build()
                val probeCamera = provider.bindToLifecycle(lifecycleOwner, mainBaseSelector, probePreview)
                val probed = capabilityEngine.probeCamera(
                    cameraInfo = probeCamera.cameraInfo,
                    allCameraInfos = provider.availableCameraInfos,
                    cameraSelector = mainBaseSelector,
                    extensionsManager = extensionsManager,
                    isFrontCamera = state.isFrontCamera
                )
                cachedReports[state.isFrontCamera] = probed
                probed
            }
            onCapabilitiesProbed(report)

            provider.unbindAll()

            val useDedicatedUltraWide = !state.isFrontCamera &&
                state.isUltraWideActive &&
                report.spec.ultraWideSupportType == UltraWideSupportType.DEDICATED_CAMERA_ID &&
                report.spec.ultraWideCameraId != null

            val physicalSelector = if (useDedicatedUltraWide) {
                val targetId = report.spec.ultraWideCameraId!!
                CameraSelector.Builder()
                    .addCameraFilter { infos ->
                        val matched = infos.filter { Camera2CameraInfo.from(it).cameraId == targetId }
                        matched.ifEmpty { infos }
                    }
                    .build()
            } else {
                mainBaseSelector
            }

            val effectiveSelector = if (useDedicatedUltraWide) {
                physicalSelector
            } else {
                resolveCameraSelector(physicalSelector, state, report)
            }

            val useWideFrame = state.captureMode == CaptureMode.VIDEO ||
                state.aspectRatio == AspectRatioOption.RATIO_16_9

            val aspectRatioStrategy = if (useWideFrame) {
                AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY
            } else {
                AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY
            }

            val previewTargetSize = if (useWideFrame) Size(2560, 1440) else Size(2560, 1920)

            val previewResolutionSelector = ResolutionSelector.Builder()
                .setAspectRatioStrategy(aspectRatioStrategy)
                .setResolutionStrategy(
                    ResolutionStrategy(
                        previewTargetSize,
                        ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                    )
                )
                .build()

            val photoResolutionSelector = ResolutionSelector.Builder()
                .setAspectRatioStrategy(aspectRatioStrategy)
                .setResolutionStrategy(ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY)
                .build()

            val oisUnlocked = report.isUnlocked(FeatureKey.OPTICAL_STABILIZATION)
            val eisUnlocked = report.isUnlocked(FeatureKey.VIDEO_STABILIZATION)
            val prevStabUnlocked = report.isUnlocked(FeatureKey.PREVIEW_STABILIZATION)
            val fps60Unlocked = report.isUnlocked(FeatureKey.FPS_60)

            val previewBuilder = Preview.Builder()
                .setResolutionSelector(previewResolutionSelector)

            if (state.captureMode == CaptureMode.VIDEO && state.stabilizationEnabled && prevStabUnlocked) {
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
                .setResolutionSelector(photoResolutionSelector)
                .setJpegQuality(if (state.highQualityPhoto) 100 else 92)
                .setCaptureMode(
                    if (state.highQualityPhoto) {
                        ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY
                    } else {
                        ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY
                    }
                )
                .setFlashMode(mapFlashMode(state.flashOption, report.isUnlocked(FeatureKey.FLASH_UNIT)))

            val photoInterop = Camera2Interop.Extender(imageCaptureBuilder)
            photoInterop.setCaptureRequestOption(
                CaptureRequest.EDGE_MODE,
                CaptureRequest.EDGE_MODE_HIGH_QUALITY
            )
            photoInterop.setCaptureRequestOption(
                CaptureRequest.NOISE_REDUCTION_MODE,
                CaptureRequest.NOISE_REDUCTION_MODE_HIGH_QUALITY
            )
            photoInterop.setCaptureRequestOption(
                CaptureRequest.COLOR_CORRECTION_ABERRATION_MODE,
                CaptureRequest.COLOR_CORRECTION_ABERRATION_MODE_HIGH_QUALITY
            )
            photoInterop.setCaptureRequestOption(
                CaptureRequest.SHADING_MODE,
                CaptureRequest.SHADING_MODE_HIGH_QUALITY
            )
            photoInterop.setCaptureRequestOption(
                CaptureRequest.HOT_PIXEL_MODE,
                CaptureRequest.HOT_PIXEL_MODE_HIGH_QUALITY
            )
            photoInterop.setCaptureRequestOption(
                CaptureRequest.TONEMAP_MODE,
                CaptureRequest.TONEMAP_MODE_HIGH_QUALITY
            )
            if (state.captureMode != CaptureMode.VIDEO) {
                previewInterop.setCaptureRequestOption(
                    CaptureRequest.EDGE_MODE,
                    CaptureRequest.EDGE_MODE_HIGH_QUALITY
                )
                previewInterop.setCaptureRequestOption(
                    CaptureRequest.NOISE_REDUCTION_MODE,
                    CaptureRequest.NOISE_REDUCTION_MODE_HIGH_QUALITY
                )
            }
            val afMode = if (state.captureMode == CaptureMode.VIDEO) {
                CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO
            } else {
                CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE
            }
            previewInterop.setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE, afMode)
            photoInterop.setCaptureRequestOption(
                CaptureRequest.CONTROL_AF_MODE,
                CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE
            )
            if (state.stabilizationEnabled && oisUnlocked) {
                photoInterop.setCaptureRequestOption(
                    CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE,
                    CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_ON
                )
            }

            val imgCapture = imageCaptureBuilder.build()
            imageCapture = imgCapture

            val wantLivePhotoStream = (state.captureMode == CaptureMode.PHOTO || state.captureMode == CaptureMode.AI_PHOTO) &&
                state.livePhotoEnabled &&
                report.isUnlocked(FeatureKey.LIVE_PHOTO)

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
                    val liveRecorder = Recorder.Builder()
                        .setQualitySelector(
                            QualitySelector.from(
                                Quality.FHD,
                                FallbackStrategy.lowerQualityOrHigherThan(Quality.HD)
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
                            physicalSelector,
                            preview,
                            imgCapture,
                            liveVidCapture
                        )
                        videoCapture = liveVidCapture
                    } catch (_: Exception) {
                        provider.unbindAll()
                        videoCapture = null
                        activeCamera = provider.bindToLifecycle(
                            lifecycleOwner,
                            effectiveSelector,
                            preview,
                            imgCapture
                        )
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

            if (useDedicatedUltraWide) {
                applyZoom(1.0f)
            } else {
                applyZoom(state.zoomRatio)
            }
            imageCapture?.targetRotation = captureRotation
            videoCapture?.targetRotation = captureRotation
            applyExposure(state.exposureIndex)
            applyWhiteBalance(state.whiteBalance)
            if (state.captureMode == CaptureMode.FOCUS && report.spec.hasHardwareManualFocus && state.manualFocusRatio > 0f) {
                applyManualFocus(state.manualFocusRatio, report.spec.minFocusDistance)
            } else {
                previewView.post { focusCenter(previewView) }
            }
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
            state.captureMode == CaptureMode.NIGHT && report.spec.hasHardwareNightExtension -> {
                ext.getExtensionEnabledCameraSelector(baseSelector, ExtensionMode.NIGHT)
            }
            state.captureMode == CaptureMode.AI_PHOTO && report.spec.hasHardwareAutoExtension -> {
                ext.getExtensionEnabledCameraSelector(baseSelector, ExtensionMode.AUTO)
            }
            (state.captureMode == CaptureMode.DAYLIGHT || state.hdrEnabled) && report.spec.hasHardwareHdrExtension -> {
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

    fun updateFlashMode(option: FlashOption, flashUnlocked: Boolean, isVideoMode: Boolean) {
        if (isVideoMode) {
            setTorchForVideo(flashUnlocked && option == FlashOption.ON)
        } else {
            imageCapture?.flashMode = mapFlashMode(option, flashUnlocked)
        }
    }

    fun capturePhoto(
        state: CameraUiState,
        onShutterReleased: () -> Unit,
        onSaved: (Uri?) -> Unit,
        onError: (String) -> Unit
    ) {
        val capture = imageCapture ?: run {
            onError("Modul foto belum siap.")
            return
        }

        sound.play(MediaActionSound.SHUTTER_CLICK)
        val spec = state.capabilityReport.spec
        val useAi = state.captureMode == CaptureMode.AI_PHOTO || state.highQualityPhoto
        val needsPostProcess = useAi ||
            state.selectedFilter != CameraFilter.ORIGINAL ||
            state.captureMode == CaptureMode.NIGHT ||
            state.captureMode == CaptureMode.DAYLIGHT ||
            (state.captureMode == CaptureMode.FOCUS && !spec.hasHardwareManualFocus) ||
            (state.isFrontCamera && state.mirrorFrontPhoto)

        val mainExecutor = ContextCompat.getMainExecutor(context)

        if (!needsPostProcess) {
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
                mainExecutor,
                object : ImageCapture.OnImageSavedCallback {
                    override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                        onShutterReleased()
                        onSaved(outputFileResults.savedUri)
                    }

                    override fun onError(exception: ImageCaptureException) {
                        onShutterReleased()
                        onError("Gagal menyimpan foto: ${exception.localizedMessage}")
                    }
                }
            )
            return
        }

        val tempFile = File(context.cacheDir, "raw_capture_${System.currentTimeMillis()}.jpg")
        val fileOptions = ImageCapture.OutputFileOptions.Builder(tempFile).build()

        capture.takePicture(
            fileOptions,
            mainExecutor,
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    onShutterReleased()
                    postProcessExecutor.execute {
                        val savedUri = runCatching {
                            PhotoPostProcessor.processAndSaveToGallery(
                                context = context,
                                sourceFile = tempFile,
                                filter = state.selectedFilter,
                                captureMode = state.captureMode,
                                useAiEnhancer = useAi,
                                useSoftwareNightBoost = !spec.hasHardwareNightExtension,
                                useSoftwareDaylightBoost = !spec.hasHardwareHdrExtension,
                                useFocusDepthAccent = !spec.hasHardwareManualFocus,
                                focusDepthStrength = state.focusBlurIntensity,
                                mirrorHorizontal = state.isFrontCamera && state.mirrorFrontPhoto
                            )
                        }.getOrNull()
                        tempFile.delete()
                        mainHandler.post {
                            if (savedUri != null) {
                                onSaved(savedUri)
                            } else {
                                onError("Gagal memproses hasil foto HD.")
                            }
                        }
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    tempFile.delete()
                    onShutterReleased()
                    onError("Gagal mengambil foto: ${exception.localizedMessage}")
                }
            }
        )
    }

    fun captureLivePhoto(
        state: CameraUiState,
        onStillCapturedFlash: () -> Unit,
        onSaved: (Uri?) -> Unit,
        onError: (String) -> Unit
    ) {
        val capture = imageCapture
        val vidCapture = videoCapture
        if (capture == null || vidCapture == null) {
            capturePhoto(state, {}, onSaved, onError)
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
            postProcessExecutor.execute {
                val uri = runCatching {
                    PhotoPostProcessor.processInPlace(
                        sourceFile = tempJpeg,
                        filter = state.selectedFilter,
                        captureMode = state.captureMode,
                        useAiEnhancer = state.captureMode == CaptureMode.AI_PHOTO || state.highQualityPhoto,
                        useSoftwareNightBoost = false,
                        useSoftwareDaylightBoost = false,
                        useFocusDepthAccent = false,
                        focusDepthStrength = 0f,
                        mirrorHorizontal = state.isFrontCamera && state.mirrorFrontPhoto
                    )
                    MotionPhotoMuxer.saveMotionPhoto(
                        context = context,
                        jpegFile = tempJpeg,
                        videoFile = tempMp4,
                        presentationTimestampUs = 1_500_000L
                    )
                }.getOrNull()
                tempJpeg.delete()
                tempMp4.delete()
                mainHandler.post {
                    if (uri != null) {
                        onSaved(uri)
                    } else {
                        onError("Gagal menyimpan Live Photo.")
                    }
                }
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
                    mainHandler.postDelayed({
                        onStillCapturedFlash()
                        sound.play(MediaActionSound.SHUTTER_CLICK)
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
                                    onError("Gagal mengambil frame Live Photo: ${exception.localizedMessage}")
                                }
                            }
                        )
                    }, 1500L)

                    mainHandler.postDelayed({
                        liveRecording?.stop()
                    }, 3400L)
                }

                is VideoRecordEvent.Finalize -> {
                    if (event.hasError() && !failed) {
                        failed = true
                        tempJpeg.delete()
                        tempMp4.delete()
                        onError("Gagal merekam Live Photo (kode ${event.error}).")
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
            sound.play(MediaActionSound.STOP_VIDEO_RECORDING)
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
                is VideoRecordEvent.Start -> {
                    sound.play(MediaActionSound.START_VIDEO_RECORDING)
                    onRecordingStarted()
                }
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

    fun setVideoRecordingPaused(paused: Boolean) {
        val rec = activeRecording ?: return
        if (paused) rec.pause() else rec.resume()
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

    @OptIn(ExperimentalCamera2Interop::class)
    fun applyWhiteBalance(preset: WhiteBalancePreset) {
        val camera = activeCamera ?: return
        val mode = when (preset) {
            WhiteBalancePreset.AUTO -> CaptureRequest.CONTROL_AWB_MODE_AUTO
            WhiteBalancePreset.DAYLIGHT -> CaptureRequest.CONTROL_AWB_MODE_DAYLIGHT
            WhiteBalancePreset.CLOUDY -> CaptureRequest.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT
            WhiteBalancePreset.TUNGSTEN -> CaptureRequest.CONTROL_AWB_MODE_INCANDESCENT
            WhiteBalancePreset.FLUORESCENT -> CaptureRequest.CONTROL_AWB_MODE_FLUORESCENT
        }
        val options = CaptureRequestOptions.Builder()
            .setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE, mode)
            .build()
        runCatching { Camera2CameraControl.from(camera.cameraControl).addCaptureRequestOptions(options) }
    }

    @OptIn(ExperimentalCamera2Interop::class)
    fun applyManualFocus(ratio: Float, minFocusDistance: Float) {
        val camera = activeCamera ?: return
        val c2Control = Camera2CameraControl.from(camera.cameraControl)
        val options = if (ratio <= 0.01f || minFocusDistance <= 0f) {
            CaptureRequestOptions.Builder()
                .setCaptureRequestOption(
                    CaptureRequest.CONTROL_AF_MODE,
                    CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE
                )
                .build()
        } else {
            val diopters = (ratio.coerceIn(0f, 1f) * minFocusDistance)
            CaptureRequestOptions.Builder()
                .setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
                .setCaptureRequestOption(CaptureRequest.LENS_FOCUS_DISTANCE, diopters)
                .build()
        }
        runCatching { c2Control.addCaptureRequestOptions(options) }
    }

    fun tapToFocus(previewView: PreviewView, x: Float, y: Float, lockFocus: Boolean) {
        val camera = activeCamera ?: return
        val factory = previewView.meteringPointFactory
        val point = factory.createPoint(x, y)
        val builder = FocusMeteringAction.Builder(
            point,
            FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE
        )
        if (lockFocus) {
            builder.disableAutoCancel()
        } else {
            builder.setAutoCancelDuration(3, TimeUnit.SECONDS)
        }
        camera.cameraControl.startFocusAndMetering(builder.build())
    }

    private fun focusCenter(previewView: PreviewView) {
        val camera = activeCamera ?: return
        if (previewView.width <= 0 || previewView.height <= 0) return
        runCatching {
            val point = previewView.meteringPointFactory.createPoint(
                previewView.width / 2f,
                previewView.height / 2f
            )
            val action = FocusMeteringAction.Builder(
                point,
                FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE
            ).setAutoCancelDuration(2, TimeUnit.SECONDS).build()
            camera.cameraControl.startFocusAndMetering(action)
        }
    }

    fun unlockFocusAndMetering() {
        activeCamera?.cameraControl?.cancelFocusAndMetering()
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
        postProcessExecutor.shutdown()
        sound.release()
    }
}

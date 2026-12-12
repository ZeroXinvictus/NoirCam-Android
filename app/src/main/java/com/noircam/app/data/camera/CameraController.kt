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
import com.noircam.app.domain.model.VideoBitrate
import com.noircam.app.domain.model.WhiteBalancePreset
import com.noircam.app.domain.model.usesVideoPipeline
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
    private var slowMotionMode = false
    private var recordAudioEnabled = true
    private var timelapse: TimelapseRecorder? = null
    private val cachedReports = mutableMapOf<Boolean, DeviceCapabilityReport>()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val postProcessExecutor = Executors.newFixedThreadPool(2)
    private var captureRotation = Surface.ROTATION_0
    var soundEnabled = true

    private fun playSound(type: Int) {
        if (soundEnabled) sound.play(type)
    }
    private var liveActive = false
    private var liveCapturing = false
    private var rollingRecording: Recording? = null
    private var rollingFile: File? = null
    private var rollingStartNs = 0L
    private var previousSegment: File? = null
    private var previousSegmentDurationUs = 0L
    private var captureFinalized: ((Boolean) -> Unit)? = null
    private val rollRunnable = Runnable { rollingRecording?.stop() }

    private companion object {
        const val SEGMENT_MS = 2000L
        const val POST_ROLL_MS = 1500L
        const val RETRY_MS = 1000L
    }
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
        onError: (String) -> Unit,
        safeMode: Boolean = false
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

        if (liveCapturing) return
        stopRolling()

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

            val slowMoTarget = if (
                state.captureMode == CaptureMode.SLOMO &&
                !safeMode &&
                report.isUnlocked(FeatureKey.SLOW_MOTION) &&
                state.slowMoFps in report.spec.slowMoFpsOptions
            ) state.slowMoFps else 0
            slowMotionMode = state.captureMode == CaptureMode.SLOMO

            val useWideFrame = state.captureMode.usesVideoPipeline ||
                state.captureMode == CaptureMode.TIMELAPSE ||
                state.aspectRatio == AspectRatioOption.RATIO_16_9

            val aspectRatioStrategy = if (useWideFrame) {
                AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY
            } else {
                AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY
            }

            val previewTargetSize = if (useWideFrame) Size(2560, 1440) else Size(2560, 1920)

            val previewResolutionSelector = ResolutionSelector.Builder()
                .setAspectRatioStrategy(aspectRatioStrategy)
                .apply {
                    if (!safeMode) {
                        setResolutionStrategy(
                            ResolutionStrategy(
                                previewTargetSize,
                                ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                            )
                        )
                    }
                }
                .build()

            val photoResolutionSelector = ResolutionSelector.Builder()
                .setAspectRatioStrategy(aspectRatioStrategy)
                .apply {
                    if (!safeMode) setResolutionStrategy(ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY)
                }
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
            if (slowMoTarget > 0) {
                previewInterop.setCaptureRequestOption(
                    CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE,
                    Range(slowMoTarget, slowMoTarget)
                )
            } else if (state.captureMode == CaptureMode.VIDEO && (state.selectedFrameRate.fps == 60 && fps60Unlocked)) {
                previewInterop.setCaptureRequestOption(
                    CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE,
                    Range(60, 60)
                )
            }

            val preview = previewBuilder.build().also {
                it.surfaceProvider = previewView.surfaceProvider
            }

            val liveStillMode = (state.captureMode == CaptureMode.PHOTO || state.captureMode == CaptureMode.AI_PHOTO) &&
                state.livePhotoEnabled &&
                report.isUnlocked(FeatureKey.LIVE_PHOTO)

            val imageCaptureBuilder = ImageCapture.Builder()
                .setResolutionSelector(photoResolutionSelector)
                .setJpegQuality(if (liveStillMode || state.highQualityPhoto || state.captureMode == CaptureMode.ULTRA) 100 else 92)
                .setCaptureMode(
                    if (!liveStillMode && (state.highQualityPhoto || state.captureMode == CaptureMode.ULTRA)) {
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
            if (!state.captureMode.usesVideoPipeline) {
                previewInterop.setCaptureRequestOption(
                    CaptureRequest.EDGE_MODE,
                    CaptureRequest.EDGE_MODE_HIGH_QUALITY
                )
                previewInterop.setCaptureRequestOption(
                    CaptureRequest.NOISE_REDUCTION_MODE,
                    CaptureRequest.NOISE_REDUCTION_MODE_HIGH_QUALITY
                )
            }
            val afMode = if (state.captureMode.usesVideoPipeline) {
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
                state.captureMode.usesVideoPipeline -> {
                    val targetQuality = if (state.captureMode == CaptureMode.SLOMO) {
                        if (report.isUnlocked(FeatureKey.FHD_1080P)) Quality.FHD else Quality.HD
                    } else if (report.isUnlocked(state.selectedResolution.featureKey)) {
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

                    val recorderBuilder = Recorder.Builder()
                        .setQualitySelector(qualitySelector)
                    if (state.captureMode == CaptureMode.VIDEO && state.videoBitrate != VideoBitrate.AUTO) {
                        val base = when (targetQuality) {
                            Quality.UHD -> 40_000_000
                            Quality.FHD -> 16_000_000
                            else -> 8_000_000
                        }
                        val fpsScale = if (state.selectedFrameRate.fps >= 60) 1.5f else 1f
                        recorderBuilder.setTargetVideoEncodingBitRate(
                            (base * fpsScale * state.videoBitrate.multiplier).toInt()
                        )
                    }
                    recordAudioEnabled = state.recordAudio
                    val recorder = recorderBuilder.build()

                    val videoBuilder = VideoCapture.Builder(recorder)
                    if (state.stabilizationEnabled && eisUnlocked) {
                        videoBuilder.setVideoStabilizationEnabled(true)
                    }
                    if (slowMoTarget > 0) {
                        videoBuilder.setTargetFrameRate(Range(slowMoTarget, slowMoTarget))
                    } else if (state.selectedFrameRate.fps == 60 && fps60Unlocked) {
                        videoBuilder.setTargetFrameRate(Range(60, 60))
                    } else {
                        val chosen = state.selectedFrameRate.fps.coerceAtMost(30)
                        videoBuilder.setTargetFrameRate(Range(chosen, chosen))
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
                    if (!safeMode && fps60Unlocked) {
                        liveVideoBuilder.setTargetFrameRate(Range(30, 60))
                    }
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
                        startRolling()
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
            if (!safeMode) {
                bindCamera(lifecycleOwner, previewView, state, onCapabilitiesProbed, onError, true)
            } else {
                onError("Gagal menghubungkan kamera: ${e.localizedMessage}")
            }
        }
    }

    private fun resolveCameraSelector(
        baseSelector: CameraSelector,
        state: CameraUiState,
        report: DeviceCapabilityReport
    ): CameraSelector {
        if (state.captureMode.usesVideoPipeline || state.livePhotoEnabled) return baseSelector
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

        playSound(MediaActionSound.SHUTTER_CLICK)
        val spec = state.capabilityReport.spec
        val useAi = state.captureMode == CaptureMode.AI_PHOTO || state.captureMode == CaptureMode.ULTRA || state.highQualityPhoto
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

    private fun startRolling() {
        liveActive = true
        liveCapturing = false
        startSegment()
    }

    private fun stopRolling() {
        liveActive = false
        mainHandler.removeCallbacks(rollRunnable)
        rollingRecording?.stop()
        rollingRecording = null
        rollingFile = null
        rollingStartNs = 0L
        previousSegment?.delete()
        previousSegment = null
        previousSegmentDurationUs = 0L
    }

    private fun startSegment() {
        val vid = videoCapture ?: return
        if (!liveActive || liveCapturing) return
        val file = File(context.cacheDir, "live_seg_${System.nanoTime()}.mp4")
        val pending = vid.output.prepareRecording(context, FileOutputOptions.Builder(file).build())
        rollingFile = file
        rollingStartNs = 0L
        rollingRecording = pending.start(ContextCompat.getMainExecutor(context)) { event ->
            when (event) {
                is VideoRecordEvent.Start -> {
                    rollingStartNs = System.nanoTime()
                    if (!liveCapturing) mainHandler.postDelayed(rollRunnable, SEGMENT_MS)
                }
                is VideoRecordEvent.Finalize -> onSegmentFinalized(file, event)
                else -> Unit
            }
        }
    }

    private fun onSegmentFinalized(file: File, event: VideoRecordEvent.Finalize) {
        if (liveCapturing && file == rollingFile) {
            captureFinalized?.invoke(!event.hasError())
            return
        }
        if (!liveActive) {
            file.delete()
            return
        }
        mainHandler.removeCallbacks(rollRunnable)
        rollingRecording = null
        previousSegment?.delete()
        if (event.hasError()) {
            file.delete()
            previousSegment = null
            previousSegmentDurationUs = 0L
            mainHandler.postDelayed({
                if (liveActive && !liveCapturing && rollingRecording == null) startSegment()
            }, RETRY_MS)
        } else {
            previousSegment = file
            previousSegmentDurationUs = event.recordingStats.recordedDurationNanos / 1000L
            startSegment()
        }
    }

    fun captureLivePhoto(
        state: CameraUiState,
        onStillCapturedFlash: () -> Unit,
        onSaved: (Uri?) -> Unit,
        onError: (String) -> Unit
    ) {
        if (liveCapturing) return
        val capture = imageCapture
        val currentRecording = rollingRecording
        val currentFile = rollingFile
        if (capture == null || videoCapture == null || currentRecording == null || currentFile == null) {
            capturePhoto(state, {}, onSaved, onError)
            return
        }

        liveCapturing = true
        mainHandler.removeCallbacks(rollRunnable)

        val pressOffsetUs = if (rollingStartNs == 0L) {
            0L
        } else {
            ((System.nanoTime() - rollingStartNs) / 1000L).coerceAtLeast(0L)
        }
        val prevFile = previousSegment
        val prevDurationUs = previousSegmentDurationUs
        previousSegment = null
        previousSegmentDurationUs = 0L

        val tempJpeg = File(context.cacheDir, "live_still_${System.currentTimeMillis()}.jpg")
        val mainExecutor = ContextCompat.getMainExecutor(context)

        var stillDone = false
        var videoDone = false
        var failed = false
        var errorMessage: String? = null

        fun cleanupAndResume(message: String?) {
            tempJpeg.delete()
            prevFile?.delete()
            currentFile.delete()
            liveCapturing = false
            captureFinalized = null
            rollingRecording = null
            rollingFile = null
            if (liveActive) startSegment()
            if (message != null) onError(message)
        }

        fun abort(message: String) {
            if (failed) return
            failed = true
            errorMessage = message
            if (videoDone) cleanupAndResume(message) else currentRecording.stop()
        }

        fun tryFinalize() {
            if (failed || !stillDone || !videoDone) return
            postProcessExecutor.execute {
                val clip = File(context.cacheDir, "live_clip_${System.currentTimeMillis()}.mp4")
                val uri = runCatching {
                    PhotoPostProcessor.processInPlace(
                        sourceFile = tempJpeg,
                        filter = state.selectedFilter,
                        captureMode = state.captureMode,
                        useAiEnhancer = true,
                        useSoftwareNightBoost = false,
                        useSoftwareDaylightBoost = false,
                        useFocusDepthAccent = false,
                        focusDepthStrength = 0f,
                        mirrorHorizontal = state.isFrontCamera && state.mirrorFrontPhoto
                    )
                    val built = LiveClipBuilder.build(prevFile, prevDurationUs, currentFile, pressOffsetUs, clip)
                    built?.let {
                        MotionPhotoMuxer.saveMotionPhoto(
                            context = context,
                            jpegFile = tempJpeg,
                            videoFile = it.file,
                            presentationTimestampUs = it.presentationUs
                        )
                    }
                }.getOrNull()
                clip.delete()
                mainHandler.post {
                    cleanupAndResume(null)
                    if (uri != null) {
                        onSaved(uri)
                    } else {
                        onError("Gagal menyimpan Live Photo.")
                    }
                }
            }
        }

        captureFinalized = { ok ->
            videoDone = true
            when {
                failed -> cleanupAndResume(errorMessage)
                !ok -> {
                    failed = true
                    cleanupAndResume("Gagal merekam Live Photo.")
                }
                else -> tryFinalize()
            }
        }

        onStillCapturedFlash()
        playSound(MediaActionSound.SHUTTER_CLICK)
        capture.takePicture(
            ImageCapture.OutputFileOptions.Builder(tempJpeg).build(),
            mainExecutor,
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    stillDone = true
                    tryFinalize()
                }

                override fun onError(exception: ImageCaptureException) {
                    abort("Gagal mengambil frame Live Photo: ${exception.localizedMessage}")
                }
            }
        )

        mainHandler.postDelayed({ currentRecording.stop() }, POST_ROLL_MS)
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
            playSound(MediaActionSound.STOP_VIDEO_RECORDING)
            return
        }

        val vidCapture = videoCapture ?: run {
            onRecordingFinalized(null, "Modul video belum siap.")
            return
        }

        if (slowMotionMode) {
            startSlowMotion(vidCapture, onRecordingStarted, onDurationTick, onRecordingFinalized)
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
            if (hasAudioPermission && recordAudioEnabled) {
                withAudioEnabled()
            }
        }

        activeRecording = pending.start(ContextCompat.getMainExecutor(context)) { event ->
            when (event) {
                is VideoRecordEvent.Start -> {
                    playSound(MediaActionSound.START_VIDEO_RECORDING)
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
                else -> Unit
            }
        }
    }

    private fun startSlowMotion(
        vidCapture: VideoCapture<Recorder>,
        onRecordingStarted: () -> Unit,
        onDurationTick: (Long) -> Unit,
        onRecordingFinalized: (Uri?, String?) -> Unit
    ) {
        val raw = File(context.cacheDir, "slomo_raw_${System.currentTimeMillis()}.mp4")
        val started = runCatching {
            vidCapture.output
                .prepareRecording(context, FileOutputOptions.Builder(raw).build())
                .start(ContextCompat.getMainExecutor(context)) { event ->
                    when (event) {
                        is VideoRecordEvent.Start -> {
                            playSound(MediaActionSound.START_VIDEO_RECORDING)
                            onRecordingStarted()
                        }
                        is VideoRecordEvent.Status -> {
                            onDurationTick(TimeUnit.NANOSECONDS.toSeconds(event.recordingStats.recordedDurationNanos))
                        }
                        is VideoRecordEvent.Finalize -> {
                            activeRecording = null
                            if (event.hasError()) {
                                raw.delete()
                                onRecordingFinalized(null, "Rekaman Slo-Mo gagal (kode ${event.error}).")
                            } else {
                                postProcessExecutor.execute {
                                    val uri = SlowMotionProcessor.saveSlowMotion(context, raw)
                                    raw.delete()
                                    mainHandler.post {
                                        if (uri != null) onRecordingFinalized(uri, null)
                                        else onRecordingFinalized(null, "Gagal memproses video Slo-Mo.")
                                    }
                                }
                            }
                        }
                        else -> Unit
                    }
                }
        }
        activeRecording = started.getOrNull()
        if (started.isFailure) {
            raw.delete()
            onRecordingFinalized(null, "Perangkat gagal memulai Slo-Mo.")
        }
    }

    fun toggleTimelapse(
        previewView: PreviewView,
        speed: Int,
        onStarted: () -> Unit,
        onTick: (Long) -> Unit,
        onFinalized: (Uri?, String?) -> Unit
    ) {
        val running = timelapse
        if (running != null) {
            running.stop()
            timelapse = null
            playSound(MediaActionSound.STOP_VIDEO_RECORDING)
            return
        }
        val recorder = TimelapseRecorder(
            context = context,
            previewView = previewView,
            speed = speed,
            mainHandler = mainHandler,
            onTick = onTick,
            onFinalized = { uri, error ->
                timelapse = null
                onFinalized(uri, error)
            }
        )
        timelapse = recorder
        playSound(MediaActionSound.START_VIDEO_RECORDING)
        recorder.start()
        onStarted()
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
        timelapse?.abort()
        timelapse = null
        stopRolling()
        cameraProvider?.unbindAll()
        postProcessExecutor.shutdown()
        sound.release()
    }
}

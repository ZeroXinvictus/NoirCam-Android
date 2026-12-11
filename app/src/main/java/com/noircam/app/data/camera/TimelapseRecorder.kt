package com.noircam.app.data.camera

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.provider.MediaStore
import androidx.camera.view.PreviewView
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

class TimelapseRecorder(
    private val context: Context,
    private val previewView: PreviewView,
    private val speed: Int,
    private val mainHandler: Handler,
    private val onTick: (Long) -> Unit,
    private val onFinalized: (Uri?, String?) -> Unit
) {
    private val worker: ExecutorService = Executors.newSingleThreadExecutor()
    private val running = AtomicBoolean(false)
    private val busy = AtomicBoolean(false)
    private val aborted = AtomicBoolean(false)
    private val intervalMs = (speed * 1000L / OUTPUT_FPS).coerceAtLeast(33L)
    private val outputFile = File(context.cacheDir, "timelapse_${System.currentTimeMillis()}.mp4")

    private var codec: MediaCodec? = null
    private var muxer: MediaMuxer? = null
    private var inputSurface: android.view.Surface? = null
    private var trackIndex = -1
    private var muxerStarted = false
    private var frameIndex = 0L
    private var startMs = 0L
    private var width = 0
    private var height = 0
    private var failed: String? = null

    private val tickRunnable = object : Runnable {
        override fun run() {
            if (!running.get()) return
            grabFrame()
            val elapsed = (System.currentTimeMillis() - startMs) / 1000
            onTick(elapsed)
            mainHandler.postDelayed(this, intervalMs)
        }
    }

    fun start() {
        running.set(true)
        startMs = System.currentTimeMillis()
        mainHandler.post(tickRunnable)
    }

    fun stop() {
        if (!running.getAndSet(false)) return
        mainHandler.removeCallbacks(tickRunnable)
        worker.execute { finish() }
    }

    fun abort() {
        aborted.set(true)
        running.set(false)
        mainHandler.removeCallbacks(tickRunnable)
        worker.execute { releaseAll(); outputFile.delete() }
    }

    private fun grabFrame() {
        if (!busy.compareAndSet(false, true)) return
        val bitmap = runCatching { previewView.bitmap }.getOrNull()
        if (bitmap == null) {
            busy.set(false)
            return
        }
        worker.execute {
            try {
                if (failed == null && !aborted.get()) encode(bitmap)
            } catch (t: Throwable) {
                failed = "Time-Lapse gagal: ${t.message ?: "encoder tidak mendukung"}"
            } finally {
                bitmap.recycle()
                busy.set(false)
            }
        }
    }

    private fun setup(source: Bitmap) {
        val scale = minOf(1f, MAX_DIMENSION.toFloat() / maxOf(source.width, source.height))
        width = ((source.width * scale).toInt() / 2) * 2
        height = ((source.height * scale).toInt() / 2) * 2
        val bitrate = (width * height * 5).coerceIn(4_000_000, 20_000_000)
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
            setInteger(MediaFormat.KEY_FRAME_RATE, OUTPUT_FPS)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }
        val c = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        codec = c
        c.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        inputSurface = c.createInputSurface()
        c.start()
        muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    }

    private fun encode(source: Bitmap) {
        if (codec == null) setup(source)
        val surface = inputSurface ?: return
        val canvas: Canvas = surface.lockCanvas(null)
        try {
            canvas.drawBitmap(source, Rect(0, 0, source.width, source.height), Rect(0, 0, width, height), null)
        } finally {
            surface.unlockCanvasAndPost(canvas)
        }
        frameIndex++
        drain(false)
    }

    private fun drain(endOfStream: Boolean) {
        val c = codec ?: return
        if (endOfStream) c.signalEndOfInputStream()
        val info = MediaCodec.BufferInfo()
        while (true) {
            val index = c.dequeueOutputBuffer(info, 10_000)
            when {
                index == MediaCodec.INFO_TRY_AGAIN_LATER -> if (!endOfStream) return
                index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    val m = muxer ?: return
                    trackIndex = m.addTrack(c.outputFormat)
                    m.start()
                    muxerStarted = true
                }
                index >= 0 -> {
                    val buf = c.getOutputBuffer(index)
                    if (buf != null && info.size > 0 && muxerStarted &&
                        info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0
                    ) {
                        buf.position(info.offset)
                        buf.limit(info.offset + info.size)
                        info.presentationTimeUs = writtenFrames * FRAME_US
                        muxer?.writeSampleData(trackIndex, buf, info)
                        writtenFrames++
                    }
                    c.releaseOutputBuffer(index, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                }
            }
        }
    }

    private var writtenFrames = 0L

    private fun finish() {
        if (aborted.get()) return
        val err = failed
        try {
            if (frameIndex < 2 && err == null) {
                releaseAll()
                outputFile.delete()
                post(null, "Time-Lapse terlalu singkat, rekam lebih lama.")
                return
            }
            if (err == null) drain(true)
        } catch (t: Throwable) {
            failed = "Time-Lapse gagal disimpan."
        }
        releaseAll()
        val finalError = failed
        if (finalError != null || !outputFile.exists() || outputFile.length() == 0L) {
            outputFile.delete()
            post(null, finalError ?: "Time-Lapse gagal disimpan.")
            return
        }
        val uri = saveToMediaStore()
        outputFile.delete()
        if (uri != null) post(uri, null) else post(null, "Gagal menyimpan Time-Lapse.")
    }

    private fun releaseAll() {
        runCatching { if (muxerStarted) muxer?.stop() }
        runCatching { muxer?.release() }
        runCatching { codec?.stop() }
        runCatching { codec?.release() }
        runCatching { inputSurface?.release() }
        muxer = null
        codec = null
        inputSurface = null
        muxerStarted = false
        worker.shutdown()
    }

    private fun saveToMediaStore(): Uri? {
        val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(System.currentTimeMillis())
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "NOIRCAM_TL_$ts")
            put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, "DCIM/NoirCam")
            }
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        return try {
            resolver.openOutputStream(uri)?.use { out -> outputFile.inputStream().use { it.copyTo(out) } }
            uri
        } catch (_: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            null
        }
    }

    private fun post(uri: Uri?, error: String?) {
        mainHandler.post { onFinalized(uri, error) }
    }

    private companion object {
        const val OUTPUT_FPS = 30
        const val FRAME_US = 1_000_000L / OUTPUT_FPS
        const val MAX_DIMENSION = 1920
    }
}

package com.noircam.app.data.camera

import android.content.ContentValues
import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import java.io.File
import java.nio.ByteBuffer
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.roundToInt

object SlowMotionProcessor {

    private const val PLAYBACK_FPS = 30f
    private const val MAX_FACTOR = 8f

    fun saveSlowMotion(context: Context, raw: File): Uri? {
        return runCatching {
            val slowed = File(context.cacheDir, "slomo_out_${System.currentTimeMillis()}.mp4")
            val ok = runCatching { remux(raw, slowed) }.getOrDefault(false)
            val source = if (ok && slowed.length() > 0) slowed else raw
            val uri = insertIntoMediaStore(context, source)
            slowed.delete()
            uri
        }.getOrNull()
    }

    private fun remux(input: File, output: File): Boolean {
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        try {
            extractor.setDataSource(input.absolutePath)
            var videoTrack = -1
            for (i in 0 until extractor.trackCount) {
                val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("video/")) {
                    videoTrack = i
                    break
                }
            }
            if (videoTrack < 0) return false
            extractor.selectTrack(videoTrack)

            var count = 0
            var firstUs = -1L
            var lastUs = 0L
            while (true) {
                val t = extractor.sampleTime
                if (t < 0) break
                if (firstUs < 0) firstUs = t
                lastUs = t
                count++
                if (!extractor.advance()) break
            }
            if (count < 2 || lastUs <= firstUs) return false

            val measuredFps = (count - 1) * 1_000_000f / (lastUs - firstUs)
            if (measuredFps <= PLAYBACK_FPS + 5f) return false
            val factor = (measuredFps / PLAYBACK_FPS).coerceIn(1f, MAX_FACTOR)

            extractor.seekTo(0, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            val format = extractor.getTrackFormat(videoTrack)
            val localMuxer = MediaMuxer(output.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            muxer = localMuxer
            runCatching {
                val retriever = MediaMetadataRetriever()
                retriever.setDataSource(input.absolutePath)
                val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                    ?.toIntOrNull() ?: 0
                retriever.release()
                localMuxer.setOrientationHint(rotation)
            }
            val outTrack = localMuxer.addTrack(format)
            localMuxer.start()

            val maxSize = if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE).coerceAtLeast(1 shl 20)
            } else {
                4 shl 20
            }
            val buffer = ByteBuffer.allocate(maxSize)
            val info = android.media.MediaCodec.BufferInfo()
            while (true) {
                buffer.clear()
                val size = extractor.readSampleData(buffer, 0)
                if (size < 0) break
                info.offset = 0
                info.size = size
                info.presentationTimeUs = ((extractor.sampleTime - firstUs) * factor).roundToInt().toLong()
                info.flags = if (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) {
                    android.media.MediaCodec.BUFFER_FLAG_KEY_FRAME
                } else {
                    0
                }
                localMuxer.writeSampleData(outTrack, buffer, info)
                if (!extractor.advance()) break
            }
            localMuxer.stop()
            return true
        } catch (_: Throwable) {
            return false
        } finally {
            runCatching { muxer?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun insertIntoMediaStore(context: Context, file: File): Uri? {
        val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(System.currentTimeMillis())
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "NOIRCAM_SLO_$ts")
            put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, "DCIM/NoirCam")
            }
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        return try {
            resolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } }
            uri
        } catch (_: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            null
        }
    }
}

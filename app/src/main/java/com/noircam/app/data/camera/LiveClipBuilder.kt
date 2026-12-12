package com.noircam.app.data.camera

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import java.io.File
import java.nio.ByteBuffer

object LiveClipBuilder {

    data class Result(val file: File, val presentationUs: Long)

    private const val PRE_ROLL_US = 1_500_000L
    private const val FRAME_GAP_US = 33_333L
    private const val SLOW_FACTOR_30 = 1.6
    private const val SLOW_FACTOR_60 = 2.0
    private const val BUFFER_SIZE = 4 * 1024 * 1024

    fun build(
        previous: File?,
        previousDurationUs: Long,
        current: File,
        pressOffsetUs: Long,
        output: File
    ): Result? {
        val needFromPrevious = (PRE_ROLL_US - pressOffsetUs).coerceAtLeast(0L)
        val usePrevious = previous != null && previous.exists() &&
            previousDurationUs > 0L && needFromPrevious > 0L

        val cur = openVideo(current) ?: return null
        val slowFactor = if (measureFps(current) >= 50f) SLOW_FACTOR_60 else SLOW_FACTOR_30
        val prev = if (usePrevious) openVideo(previous!!) else null

        var muxer: MediaMuxer? = null
        var started = false
        return try {
            muxer = MediaMuxer(output.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            muxer.setOrientationHint(readRotation(current))
            val track = muxer.addTrack(cur.second)
            muxer.start()
            started = true

            val buffer = ByteBuffer.allocate(BUFFER_SIZE)
            val info = MediaCodec.BufferInfo()
            var offsetUs = 0L

            if (prev != null) {
                val startUs = (previousDurationUs - needFromPrevious).coerceAtLeast(0L)
                prev.first.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                offsetUs = copySamples(prev.first, muxer, track, buffer, info, 0L, slowFactor) + FRAME_GAP_US
            }

            copySamples(cur.first, muxer, track, buffer, info, offsetUs, slowFactor)
            muxer.stop()
            started = false
            Result(output, ((offsetUs + pressOffsetUs) * slowFactor).toLong())
        } catch (_: Exception) {
            null
        } finally {
            if (started) runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
            cur.first.release()
            prev?.first?.release()
        }
    }

    private fun copySamples(
        extractor: MediaExtractor,
        muxer: MediaMuxer,
        track: Int,
        buffer: ByteBuffer,
        info: MediaCodec.BufferInfo,
        offsetUs: Long,
        slowFactor: Double
    ): Long {
        val firstPts = extractor.sampleTime
        if (firstPts < 0) return 0L
        var last = 0L
        while (true) {
            val pts = extractor.sampleTime
            if (pts < 0) break
            buffer.clear()
            val size = extractor.readSampleData(buffer, 0)
            if (size < 0) break
            val rel = pts - firstPts
            val flags = if (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) {
                MediaCodec.BUFFER_FLAG_KEY_FRAME
            } else {
                0
            }
            info.set(0, size, ((offsetUs + rel) * slowFactor).toLong(), flags)
            muxer.writeSampleData(track, buffer, info)
            last = rel
            extractor.advance()
        }
        return last
    }

    private fun measureFps(file: File): Float {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(file.absolutePath)
            var track = -1
            for (i in 0 until extractor.trackCount) {
                if (extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME).orEmpty().startsWith("video/")) {
                    track = i
                    break
                }
            }
            if (track < 0) return 0f
            extractor.selectTrack(track)
            var count = 0
            var first = -1L
            var last = 0L
            while (true) {
                val t = extractor.sampleTime
                if (t < 0) break
                if (first < 0) first = t
                last = t
                count++
                if (!extractor.advance()) break
            }
            if (count < 4 || last <= first) 0f else (count - 1) * 1_000_000f / (last - first)
        } catch (_: Exception) {
            0f
        } finally {
            runCatching { extractor.release() }
        }
    }

    private fun openVideo(file: File): Pair<MediaExtractor, MediaFormat>? {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(file.absolutePath)
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("video/")) {
                    extractor.selectTrack(i)
                    return extractor to format
                }
            }
        } catch (_: Exception) {
        }
        extractor.release()
        return null
    }

    private fun readRotation(file: File): Int {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
        } catch (_: Exception) {
            0
        } finally {
            runCatching { retriever.release() }
        }
    }
}

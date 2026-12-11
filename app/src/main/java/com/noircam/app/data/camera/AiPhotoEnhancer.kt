package com.noircam.app.data.camera

import android.graphics.Bitmap
import kotlin.math.abs
import kotlin.math.pow

object AiPhotoEnhancer {

    fun enhance(
        source: Bitmap,
        strength: Float = 1.0f,
        nightLift: Boolean = false,
        daylightClarity: Boolean = false
    ): Bitmap {
        val width = source.width
        val height = source.height
        val total = width * height
        if (total <= 0) return source

        val pixels = IntArray(total)
        source.getPixels(pixels, 0, width, 0, 0, width, height)

        val hist = IntArray(256)
        val sampleStep = (total / 40000).coerceAtLeast(1)
        var sampledCount = 0
        var lumSum = 0L
        var rSum = 0L
        var gSum = 0L
        var bSum = 0L

        var idx = 0
        while (idx < total) {
            val c = pixels[idx]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            val lum = (77 * r + 150 * g + 29 * b) shr 8
            hist[lum]++
            lumSum += lum
            rSum += r
            gSum += g
            bSum += b
            sampledCount++
            idx += sampleStep
        }

        val meanLum = if (sampledCount > 0) lumSum.toFloat() / sampledCount else 128f
        val meanR = (rSum.toFloat() / sampledCount.coerceAtLeast(1)).coerceAtLeast(1f)
        val meanG = (gSum.toFloat() / sampledCount.coerceAtLeast(1)).coerceAtLeast(1f)
        val meanB = (bSum.toFloat() / sampledCount.coerceAtLeast(1)).coerceAtLeast(1f)
        val grayAvg = (meanR + meanG + meanB) / 3f

        val wbBlend = 0.24f * strength
        val wbGainR = (1f + ((grayAvg / meanR).coerceIn(0.88f, 1.12f) - 1f) * wbBlend)
        val wbGainG = (1f + ((grayAvg / meanG).coerceIn(0.92f, 1.08f) - 1f) * wbBlend)
        val wbGainB = (1f + ((grayAvg / meanB).coerceIn(0.88f, 1.12f) - 1f) * wbBlend)

        val lowTarget = (sampledCount * 0.012f).toInt()
        val highTarget = (sampledCount * 0.988f).toInt()

        var acc = 0
        var pLow = 0
        var pHigh = 255
        for (i in 0..255) {
            acc += hist[i]
            if (acc >= lowTarget) {
                pLow = i
                break
            }
        }
        acc = 0
        for (i in 0..255) {
            acc += hist[i]
            if (acc >= highTarget) {
                pHigh = i
                break
            }
        }

        val blackPoint = (pLow * 0.55f).coerceIn(0f, 36f)
        val whitePoint = (255f - (255f - pHigh) * 0.55f).coerceIn(215f, 255f)
        val invRange = 255f / (whitePoint - blackPoint).coerceAtLeast(64f)

        val adaptiveGamma = when {
            nightLift -> 0.78f
            meanLum < 75f -> 0.82f
            meanLum < 105f -> 0.90f
            daylightClarity && meanLum > 160f -> 1.06f
            else -> 0.96f
        }

        val contrastBoost = when {
            nightLift -> 0.14f
            daylightClarity -> 0.22f
            else -> 0.18f * strength
        }

        val toneLut = IntArray(256)
        for (i in 0..255) {
            val stretched = ((i - blackPoint) * invRange).coerceIn(0f, 255f) / 255f
            val gammaVal = stretched.toDouble().pow(adaptiveGamma.toDouble()).toFloat()
            val sCurve = gammaVal * gammaVal * (3f - 2f * gammaVal)
            val blended = gammaVal * (1f - contrastBoost) + sCurve * contrastBoost
            toneLut[i] = (blended * 255f + 0.5f).toInt().coerceIn(0, 255)
        }

        val vibranceGain = when {
            nightLift -> 0.14f
            daylightClarity -> 0.24f
            else -> 0.20f * strength
        }

        for (i in 0 until total) {
            val c = pixels[i]
            val a = c and -0x1000000
            val rawR = (((c shr 16) and 0xFF) * wbGainR).toInt().coerceIn(0, 255)
            val rawG = (((c shr 8) and 0xFF) * wbGainG).toInt().coerceIn(0, 255)
            val rawB = ((c and 0xFF) * wbGainB).toInt().coerceIn(0, 255)

            var r = toneLut[rawR]
            var g = toneLut[rawG]
            var b = toneLut[rawB]

            val maxC = maxOf(r, maxOf(g, b))
            val minC = minOf(r, minOf(g, b))
            val sat = if (maxC > 0) (maxC - minC).toFloat() / maxC else 0f
            val avg = (r + g + b) / 3f
            val isSkinTone = r > g && g > b && (r - b) > 18 && (r - g) < 85
            val localVib = if (isSkinTone) vibranceGain * 0.35f else vibranceGain * (1f - sat * 0.65f)

            r = (avg + (r - avg) * (1f + localVib)).toInt().coerceIn(0, 255)
            g = (avg + (g - avg) * (1f + localVib)).toInt().coerceIn(0, 255)
            b = (avg + (b - avg) * (1f + localVib)).toInt().coerceIn(0, 255)

            pixels[i] = a or (r shl 16) or (g shl 8) or b
        }

        val sharpenAmount = when {
            nightLift -> 0.45f
            daylightClarity -> 0.85f
            else -> 0.75f * strength
        }
        val noiseFloor = if (nightLift) 6 else 3
        val haloLimit = if (nightLift) 18 else 30

        val luma = ShortArray(total)
        for (i in 0 until total) {
            val c = pixels[i]
            luma[i] = ((77 * ((c shr 16) and 0xFF) + 150 * ((c shr 8) and 0xFF) + 29 * (c and 0xFF)) shr 8).toShort()
        }

        val horizontal = ShortArray(total)
        for (y in 0 until height) {
            val row = y * width
            for (x in 0 until width) {
                val l = luma[row + if (x > 0) x - 1 else x].toInt()
                val m = luma[row + x].toInt()
                val r = luma[row + if (x < width - 1) x + 1 else x].toInt()
                horizontal[row + x] = ((l + 2 * m + r + 2) shr 2).toShort()
            }
        }

        for (y in 0 until height) {
            val row = y * width
            val upRow = (if (y > 0) y - 1 else y) * width
            val downRow = (if (y < height - 1) y + 1 else y) * width
            for (x in 0 until width) {
                val i = row + x
                val blurY = (horizontal[upRow + x] + 2 * horizontal[i] + horizontal[downRow + x] + 2) shr 2
                val d = luma[i] - blurY
                if (abs(d) <= noiseFloor) continue
                val soft = if (d > 0) d - noiseFloor else d + noiseFloor
                val delta = (soft * sharpenAmount).toInt().coerceIn(-haloLimit, haloLimit)
                val c = pixels[i]
                val nr = (((c shr 16) and 0xFF) + delta).coerceIn(0, 255)
                val ng = (((c shr 8) and 0xFF) + delta).coerceIn(0, 255)
                val nb = ((c and 0xFF) + delta).coerceIn(0, 255)
                pixels[i] = (c and -0x1000000) or (nr shl 16) or (ng shl 8) or nb
            }
        }

        val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        out.setPixels(pixels, 0, width, 0, 0, width, height)
        return out
    }
}

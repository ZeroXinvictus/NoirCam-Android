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
            nightLift -> 0.32f
            daylightClarity -> 0.62f
            else -> 0.54f * strength
        }
        val noiseThreshold = if (nightLift) 10 else 5

        val sharpened = IntArray(total)
        System.arraycopy(pixels, 0, sharpened, 0, total)

        for (y in 1 until height - 1) {
            val rowOffset = y * width
            val prevRow = rowOffset - width
            val nextRow = rowOffset + width
            for (x in 1 until width - 1) {
                val i = rowOffset + x
                val center = pixels[i]
                val cr = (center shr 16) and 0xFF
                val cg = (center shr 8) and 0xFF
                val cb = center and 0xFF

                val up = pixels[prevRow + x]
                val down = pixels[nextRow + x]
                val left = pixels[i - 1]
                val right = pixels[i + 1]

                val blurR = (((up shr 16) and 0xFF) + ((down shr 16) and 0xFF) + ((left shr 16) and 0xFF) + ((right shr 16) and 0xFF)) shr 2
                val blurG = (((up shr 8) and 0xFF) + ((down shr 8) and 0xFF) + ((left shr 8) and 0xFF) + ((right shr 8) and 0xFF)) shr 2
                val blurB = ((up and 0xFF) + (down and 0xFF) + (left and 0xFF) + (right and 0xFF)) shr 2

                val diffR = cr - blurR
                val diffG = cg - blurG
                val diffB = cb - blurB
                val edgeMag = abs(diffR) + abs(diffG) + abs(diffB)

                if (edgeMag > noiseThreshold * 3) {
                    val nr = (cr + diffR * sharpenAmount).toInt().coerceIn(0, 255)
                    val ng = (cg + diffG * sharpenAmount).toInt().coerceIn(0, 255)
                    val nb = (cb + diffB * sharpenAmount).toInt().coerceIn(0, 255)
                    sharpened[i] = (center and -0x1000000) or (nr shl 16) or (ng shl 8) or nb
                }
            }
        }

        val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        out.setPixels(sharpened, 0, width, 0, 0, width, height)
        return out
    }
}

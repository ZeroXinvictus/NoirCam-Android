package com.noircam.app.data.camera

import android.graphics.Bitmap
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt

object AiPhotoEnhancer {

    private class SceneProfile(
        val meanLum: Float,
        val pLow: Int,
        val pHigh: Int,
        val shadowFrac: Float,
        val highlightFrac: Float,
        val edgeStrength: Float,
        val edgeFrac: Float,
        val flatNoise: Float,
        val skinFrac: Float,
        val meanSat: Float,
        val meanR: Float,
        val meanG: Float,
        val meanB: Float
    )

    private fun analyze(pixels: IntArray, width: Int, height: Int): SceneProfile {
        val total = width * height
        val stride = max(1, sqrt(total / 200000f).toInt())
        val hist = IntArray(256)
        var n = 0
        var lumSum = 0L
        var rSum = 0L
        var gSum = 0L
        var bSum = 0L
        var shadowCount = 0
        var highlightCount = 0
        var skinCount = 0
        var satSum = 0f
        var edgeSum = 0L
        var edgeN = 0
        var flatSum = 0L
        var flatN = 0

        var y = 1
        while (y < height - 1) {
            var x = 1
            while (x < width - 1) {
                val i = y * width + x
                val c = pixels[i]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                val lum = (77 * r + 150 * g + 29 * b) shr 8
                hist[lum]++
                lumSum += lum
                rSum += r
                gSum += g
                bSum += b
                if (lum < 35) shadowCount++
                if (lum > 245) highlightCount++
                if (r > g && g > b && (r - b) > 18 && (r - g) < 85 && lum in 60..230) skinCount++
                val maxC = maxOf(r, maxOf(g, b))
                val minC = minOf(r, minOf(g, b))
                if (maxC > 0) satSum += (maxC - minC).toFloat() / maxC

                val lap = abs(
                    4 * lum - lumAt(pixels, i - 1) - lumAt(pixels, i + 1) -
                        lumAt(pixels, i - width) - lumAt(pixels, i + width)
                )
                if (lap >= 24) {
                    edgeSum += lap
                    edgeN++
                } else if (lap <= 10) {
                    flatSum += lap
                    flatN++
                }
                n++
                x += stride
            }
            y += stride
        }

        val count = n.coerceAtLeast(1)
        val lowTarget = (count * 0.012f).toInt()
        val highTarget = (count * 0.988f).toInt()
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

        return SceneProfile(
            meanLum = lumSum.toFloat() / count,
            pLow = pLow,
            pHigh = pHigh,
            shadowFrac = shadowCount.toFloat() / count,
            highlightFrac = highlightCount.toFloat() / count,
            edgeStrength = if (edgeN > 0) edgeSum.toFloat() / edgeN else 0f,
            edgeFrac = edgeN.toFloat() / count,
            flatNoise = if (flatN > 0) flatSum.toFloat() / flatN else 0f,
            skinFrac = skinCount.toFloat() / count,
            meanSat = satSum / count,
            meanR = (rSum.toFloat() / count).coerceAtLeast(1f),
            meanG = (gSum.toFloat() / count).coerceAtLeast(1f),
            meanB = (bSum.toFloat() / count).coerceAtLeast(1f)
        )
    }

    private fun lumAt(pixels: IntArray, i: Int): Int {
        val c = pixels[i]
        return (77 * ((c shr 16) and 0xFF) + 150 * ((c shr 8) and 0xFF) + 29 * (c and 0xFF)) shr 8
    }

    fun enhance(
        source: Bitmap,
        strength: Float = 1.0f,
        nightLift: Boolean = false,
        daylightClarity: Boolean = false
    ): Bitmap {
        val width = source.width
        val height = source.height
        val total = width * height
        if (total <= 0 || width < 3 || height < 3) return source

        val pixels = IntArray(total)
        source.getPixels(pixels, 0, width, 0, 0, width, height)

        val p = analyze(pixels, width, height)

        val dark = p.meanLum < 60f
        val noisy = nightLift || dark || p.flatNoise > 2.6f
        val soft = p.edgeFrac < 0.02f || p.edgeStrength < 34f
        val crisp = p.edgeStrength > 70f && p.edgeFrac > 0.06f
        val highContrast = (p.pHigh - p.pLow) > 225

        val grayAvg = (p.meanR + p.meanG + p.meanB) / 3f
        val wbBlend = 0.24f * strength
        val wbGainR = 1f + ((grayAvg / p.meanR).coerceIn(0.88f, 1.12f) - 1f) * wbBlend
        val wbGainG = 1f + ((grayAvg / p.meanG).coerceIn(0.92f, 1.08f) - 1f) * wbBlend
        val wbGainB = 1f + ((grayAvg / p.meanB).coerceIn(0.88f, 1.12f) - 1f) * wbBlend

        val blackPoint = (p.pLow * 0.55f).coerceIn(0f, 36f)
        val whitePoint = (255f - (255f - p.pHigh) * 0.55f).coerceIn(215f, 255f)
        val invRange = 255f / (whitePoint - blackPoint).coerceAtLeast(64f)

        val adaptiveGamma = when {
            nightLift -> 0.86f
            p.meanLum < 75f -> 0.88f
            p.meanLum < 105f -> 0.93f
            daylightClarity && p.meanLum > 160f -> 1.06f
            else -> 0.96f
        }

        val contrastBoost = when {
            nightLift -> 0.14f
            daylightClarity -> 0.22f
            highContrast -> 0.10f * strength
            else -> 0.18f * strength
        }

        val shadowLift = ((p.shadowFrac - 0.18f) * 0.5f).coerceIn(0f, 0.14f) * strength
        val highlightRoll = ((p.highlightFrac - 0.02f) * 3f).coerceIn(0f, 0.35f)

        val toneLut = IntArray(256)
        for (i in 0..255) {
            val stretched = ((i - blackPoint) * invRange).coerceIn(0f, 255f) / 255f
            val gammaVal = stretched.toDouble().pow(adaptiveGamma.toDouble()).toFloat()
            val sCurve = gammaVal * gammaVal * (3f - 2f * gammaVal)
            var v = gammaVal * (1f - contrastBoost) + sCurve * contrastBoost
            if (shadowLift > 0f) v += shadowLift * (1f - v) * (1f - v)
            if (highlightRoll > 0f && v > 0.72f) v = 0.72f + (v - 0.72f) * (1f - highlightRoll)
            toneLut[i] = (v.coerceIn(0f, 1f) * 255f + 0.5f).toInt().coerceIn(0, 255)
        }

        val vividFactor = if (p.meanSat > 0.45f) 0.6f else 1f
        val vibranceGain = when {
            nightLift -> 0.14f
            daylightClarity -> 0.24f * vividFactor
            else -> 0.20f * strength * vividFactor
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

        if (noisy) {
            val lumaThreshold = when {
                dark || nightLift -> 34
                p.flatNoise > 4f -> 30
                else -> 22
            }
            denoiseLuma(pixels, width, height, lumaThreshold)
            if (dark || nightLift) denoiseLuma(pixels, width, height, lumaThreshold)
        }

        if (noisy) {
            val chromaStrength = (0.55f + (p.flatNoise - 2.6f) * 0.15f).coerceIn(0.5f, 0.85f)
            smoothChroma(pixels, width, height, chromaStrength)
        }

        var sharpenAmount = when {
            nightLift -> 0.45f
            daylightClarity -> 0.85f
            else -> 0.75f * strength
        }
        if (soft) sharpenAmount *= 1.3f
        if (crisp) sharpenAmount *= 0.8f
        if (noisy) sharpenAmount *= if (dark || nightLift) 0.35f else 0.55f
        if (p.skinFrac > 0.12f) sharpenAmount *= 0.75f
        sharpenAmount = sharpenAmount.coerceAtMost(1.1f)

        val noiseFloor = when {
            dark -> 16
            noisy -> 11
            else -> 3
        }
        val haloLimit = if (noisy) 18 else 30

        sharpenLuminance(pixels, width, height, sharpenAmount, noiseFloor, haloLimit)

        val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        out.setPixels(pixels, 0, width, 0, 0, width, height)
        return out
    }

    private fun sharpenLuminance(
        pixels: IntArray,
        width: Int,
        height: Int,
        amount: Float,
        noiseFloor: Int,
        haloLimit: Int
    ) {
        val total = width * height
        val luma = ShortArray(total)
        for (i in 0 until total) {
            luma[i] = lumAt(pixels, i).toShort()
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
                val delta = (soft * amount).toInt().coerceIn(-haloLimit, haloLimit)
                val c = pixels[i]
                val nr = (((c shr 16) and 0xFF) + delta).coerceIn(0, 255)
                val ng = (((c shr 8) and 0xFF) + delta).coerceIn(0, 255)
                val nb = ((c and 0xFF) + delta).coerceIn(0, 255)
                pixels[i] = (c and -0x1000000) or (nr shl 16) or (ng shl 8) or nb
            }
        }
    }

    private fun horizontalChroma(pixels: IntArray, y: Int, width: Int, out: IntArray) {
        val base = y * width
        for (x in 0 until width) {
            val xl = if (x > 0) x - 1 else x
            val xr = if (x < width - 1) x + 1 else x
            var sr = 0
            var sg = 0
            var sb = 0
            for (k in 0..2) {
                val xi = when (k) {
                    0 -> xl
                    1 -> x
                    else -> xr
                }
                val weight = if (k == 1) 2 else 1
                val c = pixels[base + xi]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                val yv = (77 * r + 150 * g + 29 * b) shr 8
                sr += weight * (r - yv)
                sg += weight * (g - yv)
                sb += weight * (b - yv)
            }
            out[x * 3] = sr
            out[x * 3 + 1] = sg
            out[x * 3 + 2] = sb
        }
    }

    private fun denoiseLuma(pixels: IntArray, width: Int, height: Int, threshold: Int) {
        val src = pixels.copyOf()
        val thr = threshold.toFloat()
        for (y in 1 until height - 1) {
            val row = y * width
            for (x in 1 until width - 1) {
                val ci = row + x
                val c = src[ci]
                val cr = (c shr 16) and 0xFF
                val cg = (c shr 8) and 0xFF
                val cb = c and 0xFF
                val cl = (77 * cr + 150 * cg + 29 * cb) shr 8
                var sumR = cr * 4f
                var sumG = cg * 4f
                var sumB = cb * 4f
                var wSum = 4f
                for (dy in -1..1) {
                    val nRow = ci + dy * width
                    for (dx in -1..1) {
                        if (dx == 0 && dy == 0) continue
                        val n = src[nRow + dx]
                        val nr = (n shr 16) and 0xFF
                        val ng = (n shr 8) and 0xFF
                        val nb = n and 0xFF
                        val nl = (77 * nr + 150 * ng + 29 * nb) shr 8
                        val d = abs(nl - cl)
                        if (d >= thr) continue
                        val w = 1f - d / thr
                        sumR += nr * w
                        sumG += ng * w
                        sumB += nb * w
                        wSum += w
                    }
                }
                val r = (sumR / wSum).toInt().coerceIn(0, 255)
                val g = (sumG / wSum).toInt().coerceIn(0, 255)
                val b = (sumB / wSum).toInt().coerceIn(0, 255)
                pixels[ci] = (c and -0x1000000) or (r shl 16) or (g shl 8) or b
            }
        }
    }

    private fun smoothChroma(pixels: IntArray, width: Int, height: Int, strength: Float) {
        var prev = IntArray(width * 3)
        var cur = IntArray(width * 3)
        var next = IntArray(width * 3)
        horizontalChroma(pixels, 0, width, cur)
        System.arraycopy(cur, 0, prev, 0, cur.size)
        horizontalChroma(pixels, if (height > 1) 1 else 0, width, next)

        for (y in 0 until height) {
            val base = y * width
            for (x in 0 until width) {
                val c = pixels[base + x]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                val yv = (77 * r + 150 * g + 29 * b) shr 8
                val k = x * 3
                val sr = (prev[k] + 2 * cur[k] + next[k]) / 16f
                val sg = (prev[k + 1] + 2 * cur[k + 1] + next[k + 1]) / 16f
                val sb = (prev[k + 2] + 2 * cur[k + 2] + next[k + 2]) / 16f
                val nr = (yv + (r - yv) + (sr - (r - yv)) * strength).toInt().coerceIn(0, 255)
                val ng = (yv + (g - yv) + (sg - (g - yv)) * strength).toInt().coerceIn(0, 255)
                val nb = (yv + (b - yv) + (sb - (b - yv)) * strength).toInt().coerceIn(0, 255)
                pixels[base + x] = (c and -0x1000000) or (nr shl 16) or (ng shl 8) or nb
            }
            val recycled = prev
            prev = cur
            cur = next
            next = recycled
            horizontalChroma(pixels, minOf(y + 2, height - 1), width, next)
        }
    }
}

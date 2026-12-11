package com.noircam.app.data.camera

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import com.noircam.app.domain.model.CameraFilter
import com.noircam.app.domain.model.CaptureMode
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Locale

object PhotoPostProcessor {

    fun processAndSaveToGallery(
        context: Context,
        sourceFile: File,
        filter: CameraFilter,
        captureMode: CaptureMode,
        useAiEnhancer: Boolean,
        useSoftwareNightBoost: Boolean,
        useSoftwareDaylightBoost: Boolean,
        useFocusDepthAccent: Boolean,
        focusDepthStrength: Float,
        mirrorHorizontal: Boolean
    ): Uri? {
        val processed = decodeAndTransform(
            sourceFile = sourceFile,
            filter = filter,
            captureMode = captureMode,
            useAiEnhancer = useAiEnhancer,
            useSoftwareNightBoost = useSoftwareNightBoost,
            useSoftwareDaylightBoost = useSoftwareDaylightBoost,
            useFocusDepthAccent = useFocusDepthAccent,
            focusDepthStrength = focusDepthStrength,
            mirrorHorizontal = mirrorHorizontal
        ) ?: return null

        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(System.currentTimeMillis())
        val contentValues = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "NOIRCAM_$timestamp.jpg")
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "DCIM/NoirCam")
            }
        }

        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues)
            ?: run {
                processed.recycle()
                return null
            }

        resolver.openOutputStream(uri)?.use { out ->
            processed.compress(Bitmap.CompressFormat.JPEG, 100, out)
            out.flush()
        }
        processed.recycle()
        return uri
    }

    fun processInPlace(
        sourceFile: File,
        filter: CameraFilter,
        captureMode: CaptureMode,
        useAiEnhancer: Boolean,
        useSoftwareNightBoost: Boolean,
        useSoftwareDaylightBoost: Boolean,
        useFocusDepthAccent: Boolean,
        focusDepthStrength: Float,
        mirrorHorizontal: Boolean
    ): Boolean {
        val processed = decodeAndTransform(
            sourceFile = sourceFile,
            filter = filter,
            captureMode = captureMode,
            useAiEnhancer = useAiEnhancer,
            useSoftwareNightBoost = useSoftwareNightBoost,
            useSoftwareDaylightBoost = useSoftwareDaylightBoost,
            useFocusDepthAccent = useFocusDepthAccent,
            focusDepthStrength = focusDepthStrength,
            mirrorHorizontal = mirrorHorizontal
        ) ?: return false

        FileOutputStream(sourceFile).use { out ->
            processed.compress(Bitmap.CompressFormat.JPEG, 100, out)
            out.flush()
        }
        processed.recycle()
        return true
    }

    private fun decodeAndTransform(
        sourceFile: File,
        filter: CameraFilter,
        captureMode: CaptureMode,
        useAiEnhancer: Boolean,
        useSoftwareNightBoost: Boolean,
        useSoftwareDaylightBoost: Boolean,
        useFocusDepthAccent: Boolean,
        focusDepthStrength: Float,
        mirrorHorizontal: Boolean
    ): Bitmap? {
        val options = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val raw = BitmapFactory.decodeFile(sourceFile.absolutePath, options) ?: return null
        val oriented = applyExifOrientation(raw, sourceFile, mirrorHorizontal)
        if (oriented !== raw) {
            raw.recycle()
        }

        val enhanced = if (useAiEnhancer || captureMode == CaptureMode.AI_PHOTO || captureMode == CaptureMode.NIGHT || captureMode == CaptureMode.DAYLIGHT) {
            val result = AiPhotoEnhancer.enhance(
                source = oriented,
                strength = if (captureMode == CaptureMode.AI_PHOTO) 1.0f else 0.72f,
                nightLift = captureMode == CaptureMode.NIGHT && useSoftwareNightBoost,
                daylightClarity = captureMode == CaptureMode.DAYLIGHT && useSoftwareDaylightBoost
            )
            if (result !== oriented) {
                oriented.recycle()
            }
            result
        } else {
            oriented
        }

        val needsCanvasPass = filter != CameraFilter.ORIGINAL ||
            (captureMode == CaptureMode.FOCUS && useFocusDepthAccent && focusDepthStrength > 0.05f)

        if (!needsCanvasPass) {
            return enhanced
        }

        val output = Bitmap.createBitmap(enhanced.width, enhanced.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            if (filter != CameraFilter.ORIGINAL) {
                colorFilter = ColorMatrixColorFilter(ColorMatrix(filter.matrix))
            }
        }
        canvas.drawBitmap(enhanced, 0f, 0f, paint)
        enhanced.recycle()

        if (captureMode == CaptureMode.FOCUS && useFocusDepthAccent && focusDepthStrength > 0.05f) {
            val radius = (maxOf(output.width, output.height) * 0.62f).coerceAtLeast(1f)
            val edgeAlpha = (focusDepthStrength.coerceIn(0f, 1f) * 95f).toInt()
            val vignettePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    output.width / 2f,
                    output.height / 2f,
                    radius,
                    intArrayOf(0x00000000, 0x00000000, (edgeAlpha shl 24)),
                    floatArrayOf(0f, 0.56f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, output.width.toFloat(), output.height.toFloat(), vignettePaint)
        }

        return output
    }

    private fun applyExifOrientation(bitmap: Bitmap, file: File, mirrorHorizontal: Boolean): Bitmap {
        val exif = runCatching { ExifInterface(file.absolutePath) }.getOrNull()
        val orientation = exif?.getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL
        ) ?: ExifInterface.ORIENTATION_NORMAL

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
        }
        if (mirrorHorizontal) {
            matrix.postScale(-1f, 1f)
        }
        if (matrix.isIdentity) return bitmap
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }
}

package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.media.ExifInterface
import android.net.Uri
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix as ComposeColorMatrix
import com.example.model.FilterParams
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max

object FilterEngine {

    /**
     * Builds an Android 4x5 [ColorMatrix] encoding exposure, contrast, saturation,
     * warmth, tint, and matte fade. Used identically for Compose live preview,
     * CameraX RenderEffect (API 31+), and JPEG export/sharing.
     */
    fun buildColorMatrix(params: FilterParams): ColorMatrix {
        val result = ColorMatrix()

        // 1. Saturation
        val sat = (1f + params.saturation).coerceIn(0f, 2f)
        val satMatrix = ColorMatrix().apply { setSaturation(sat) }
        result.postConcat(satMatrix)

        // 2. Contrast around mid-grey (128)
        val contrast = (1f + params.contrast * 0.85f).coerceIn(0.3f, 2.2f)
        val translateContrast = (-0.5f * contrast + 0.5f) * 255f
        val contrastMatrix = ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, translateContrast,
                0f, contrast, 0f, 0f, translateContrast,
                0f, 0f, contrast, 0f, translateContrast,
                0f, 0f, 0f, 1f, 0f,
            )
        )
        result.postConcat(contrastMatrix)

        // 3. Exposure (brightness shift + gentle gain)
        val expShift = params.exposure * 78f
        val expGain = (1f + params.exposure * 0.12f).coerceIn(0.75f, 1.3f)
        val expMatrix = ColorMatrix(
            floatArrayOf(
                expGain, 0f, 0f, 0f, expShift,
                0f, expGain, 0f, 0f, expShift,
                0f, 0f, expGain, 0f, expShift,
                0f, 0f, 0f, 1f, 0f,
            )
        )
        result.postConcat(expMatrix)

        // 4. Warmth (amber vs cool blue) & Tint (magenta vs green)
        val warm = params.warmth * 30f
        val tint = params.tint * 24f
        val wbMatrix = ColorMatrix(
            floatArrayOf(
                1f, 0f, 0f, 0f, warm + tint * 0.4f,
                0f, 1f, 0f, 0f, -tint * 0.5f,
                0f, 0f, 1f, 0f, -warm + tint * 0.5f,
                0f, 0f, 0f, 1f, 0f,
            )
        )
        result.postConcat(wbMatrix)

        // 5. Matte fade (lift blacks gently, compress contrast slightly)
        val fade = params.fade.coerceIn(0f, 1f)
        if (fade > 0.001f) {
            val scale = 1f - fade * 0.18f
            val lift = fade * 34f
            val fadeMatrix = ColorMatrix(
                floatArrayOf(
                    scale, 0f, 0f, 0f, lift,
                    0f, scale, 0f, 0f, lift,
                    0f, 0f, scale, 0f, lift + fade * 3f,
                    0f, 0f, 0f, 1f, 0f,
                )
            )
            result.postConcat(fadeMatrix)
        }

        return result
    }

    fun toComposeColorFilter(params: FilterParams): ColorFilter? {
        if (params.isIdentity) return null
        val arr = buildColorMatrix(params).array
        return ColorFilter.colorMatrix(ComposeColorMatrix(arr))
    }

    /**
     * Renders a new Bitmap with the full filter stack (ColorMatrix + radial vignette).
     */
    fun bakeFilteredBitmap(source: Bitmap, params: FilterParams): Bitmap {
        val output = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        if (!params.isIdentity) {
            paint.colorFilter = ColorMatrixColorFilter(buildColorMatrix(params))
        }
        canvas.drawBitmap(source, 0f, 0f, paint)

        val vig = params.vignette.coerceIn(0f, 1f)
        if (vig > 0.01f) {
            val cx = output.width / 2f
            val cy = output.height / 2f
            val radius = max(output.width, output.height) * 0.72f
            val edgeAlpha = (vig * 190f).toInt().coerceIn(0, 210)
            val vigPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    cx,
                    cy,
                    radius,
                    intArrayOf(Color.TRANSPARENT, Color.argb(edgeAlpha / 5, 0, 0, 0), Color.argb(edgeAlpha, 0, 0, 0)),
                    floatArrayOf(0.35f, 0.72f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRect(0f, 0f, output.width.toFloat(), output.height.toFloat(), vigPaint)
        }

        return output
    }

    /**
     * Safely decodes an image file downsampled to [maxDimension] and rotated upright using EXIF.
     */
    fun decodeOrientedBitmap(file: File, maxDimension: Int = 2048): Bitmap? {
        if (!file.exists()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var inSampleSize = 1
        val largest = max(bounds.outWidth, bounds.outHeight)
        while (largest / inSampleSize > maxDimension) {
            inSampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            this.inSampleSize = inSampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val raw = BitmapFactory.decodeFile(file.absolutePath, decodeOpts) ?: return null
        return applyExifOrientation(raw, readExifOrientation(file))
    }

    /**
     * Decodes either a local offline file path OR a live content:// MediaStore URI
     * safely downsampled and EXIF-rotated upright.
     */
    fun decodeOrientedBitmapFromPathOrUri(
        context: Context,
        pathOrUri: String,
        maxDimension: Int = 2048,
    ): Bitmap? {
        if (pathOrUri.startsWith("content://") || pathOrUri.startsWith("file://")) {
            val uri = Uri.parse(pathOrUri)
            return try {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, bounds)
                }
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

                var inSampleSize = 1
                val largest = max(bounds.outWidth, bounds.outHeight)
                while (largest / inSampleSize > maxDimension) {
                    inSampleSize *= 2
                }

                val opts = BitmapFactory.Options().apply {
                    this.inSampleSize = inSampleSize
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                val raw = context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, opts)
                } ?: return null

                val orientation = context.contentResolver.openInputStream(uri)?.use { stream ->
                    try {
                        ExifInterface(stream).getAttributeInt(
                            ExifInterface.TAG_ORIENTATION,
                            ExifInterface.ORIENTATION_NORMAL,
                        )
                    } catch (_: Exception) {
                        ExifInterface.ORIENTATION_NORMAL
                    }
                } ?: ExifInterface.ORIENTATION_NORMAL

                applyExifOrientation(raw, orientation)
            } catch (_: Exception) {
                null
            }
        }
        return decodeOrientedBitmap(File(pathOrUri), maxDimension)
    }

    fun readExifOrientation(file: File): Int {
        return try {
            val exif = ExifInterface(file.absolutePath)
            exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }
    }

    fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            else -> return bitmap
        }
        return try {
            val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            if (rotated != bitmap) bitmap.recycle()
            rotated
        } catch (_: Exception) {
            bitmap
        }
    }

    fun saveJpeg(bitmap: Bitmap, dest: File, quality: Int = 92): Long {
        dest.parentFile?.mkdirs()
        FileOutputStream(dest).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
            out.flush()
        }
        return dest.length()
    }
}

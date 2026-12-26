package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Manages disk-backed thumbnail generation, fast content fingerprinting for duplicate
 * prevention, and cache hygiene/repair for offline imported media.
 */
object LocalThumbnailCache {
    private const val THUMB_DIR = "thumbs"
    private const val THUMB_MAX_DIM = 480
    private const val THUMB_QUALITY = 84

    fun thumbsDir(context: Context): File = File(context.filesDir, THUMB_DIR).apply { mkdirs() }

    /**
     * Generates and persists a crisp orientation-corrected JPEG thumbnail for fast
     * offline grid/swatch rendering without decoding full-resolution images.
     */
    fun generateThumbnail(context: Context, photoId: String, sourceFile: File): File? {
        if (!sourceFile.exists() || sourceFile.length() == 0L) return null
        val destFile = File(thumbsDir(context), "$photoId.jpg")
        return try {
            val decoded = FilterEngine.decodeOrientedBitmap(sourceFile, maxDimension = THUMB_MAX_DIM)
                ?: return null
            val scaled = if (max(decoded.width, decoded.height) > THUMB_MAX_DIM) {
                val ratio = THUMB_MAX_DIM.toFloat() / max(decoded.width, decoded.height).toFloat()
                val w = (decoded.width * ratio).roundToInt().coerceAtLeast(1)
                val h = (decoded.height * ratio).roundToInt().coerceAtLeast(1)
                val resized = Bitmap.createScaledBitmap(decoded, w, h, true)
                if (resized != decoded) decoded.recycle()
                resized
            } else {
                decoded
            }
            FileOutputStream(destFile).use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, THUMB_QUALITY, out)
                out.flush()
            }
            scaled.recycle()
            destFile
        } catch (_: Exception) {
            destFile.delete()
            null
        }
    }

    fun deleteThumbnail(thumbPath: String?) {
        if (!thumbPath.isNullOrBlank()) {
            File(thumbPath).delete()
        }
    }

    fun getTotalThumbBytes(context: Context): Long {
        return thumbsDir(context).listFiles()?.sumOf { it.length() } ?: 0L
    }

    /**
     * Computes a fast SHA-256 content fingerprint (header + tail + size) for reliable
     * duplicate detection during album imports and folder re-syncs without reading
     * huge 50MB RAW/HEIC images fully into memory.
     */
    fun computeFastFingerprint(file: File): String {
        return try {
            val digest = MessageDigest.getInstance("SHA-256")
            val size = file.length()
            digest.update(size.toString().toByteArray())
            val buf = ByteArray(64 * 1024)
            FileInputStream(file).use { input ->
                val headRead = input.read(buf)
                if (headRead > 0) digest.update(buf, 0, headRead)
                if (size > buf.size * 2L) {
                    val toSkip = size - buf.size * 2L
                    input.skip(toSkip)
                    val tailRead = input.read(buf)
                    if (tailRead > 0) digest.update(buf, 0, tailRead)
                }
            }
            digest.digest().joinToString("") { "%02x".format(it) }.take(32)
        } catch (_: Exception) {
            "${file.name}_${file.length()}"
        }
    }

    /**
     * Reads true upright image dimensions safely with BitmapFactory bounds-only decode.
     */
    fun readOrientedDimensions(file: File): Pair<Int, Int> {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        val orientation = FilterEngine.readExifOrientation(file)
        val swap = orientation == android.media.ExifInterface.ORIENTATION_ROTATE_90 ||
            orientation == android.media.ExifInterface.ORIENTATION_ROTATE_270
        val w = if (swap) bounds.outHeight else bounds.outWidth
        val h = if (swap) bounds.outWidth else bounds.outHeight
        return w.coerceAtLeast(1) to h.coerceAtLeast(1)
    }
}

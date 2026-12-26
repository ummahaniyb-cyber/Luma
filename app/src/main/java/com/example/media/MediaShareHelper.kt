package com.example.media

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.data.local.PhotoEntity
import com.example.model.FilterParams
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object MediaShareHelper {

    private fun shareCacheDir(context: Context): File {
        return File(context.cacheDir, "shared").apply { mkdirs() }
    }

    /**
     * Renders the photo with its active filter into cacheDir/shared/ and returns an Intent
     * ready for Intent.createChooser() to share directly to social media apps.
     */
    suspend fun prepareShareIntent(
        context: Context,
        photo: PhotoEntity,
        overrideParams: FilterParams? = null,
        chooserTitle: String = "Share to social media",
    ): Intent? = withContext(Dispatchers.IO) {
        val params = overrideParams ?: photo.toFilterParams().scaled(photo.filterIntensity)
        val shareFile = File(shareCacheDir(context), "luma_${System.currentTimeMillis()}.jpg")

        val decoded = FilterEngine.decodeOrientedBitmapFromPathOrUri(context, photo.localPath, maxDimension = 2048)
            ?: return@withContext null
        val filtered = try {
            if (params.isIdentity) decoded else FilterEngine.bakeFilteredBitmap(decoded, params)
        } finally {
            // recycled below if a distinct bitmap was created
        }
        try {
            FilterEngine.saveJpeg(filtered, shareFile, quality = 92)
        } finally {
            if (filtered != decoded) filtered.recycle()
            decoded.recycle()
        }

        val authority = "${context.packageName}.fileprovider"
        val contentUri = FileProvider.getUriForFile(context, authority, shareFile)

        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/jpeg"
            putExtra(Intent.EXTRA_STREAM, contentUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = android.content.ClipData.newUri(context.contentResolver, "Luma Photo", contentUri)
        }
        Intent.createChooser(sendIntent, chooserTitle).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    /**
     * Zero-permission export to Pictures/Luma via MediaStore (API 29+).
     * On API 24-28 returns false without declaring WRITE_EXTERNAL_STORAGE.
     */
    suspend fun exportToDeviceGallery(
        context: Context,
        photo: PhotoEntity,
        overrideParams: FilterParams? = null,
    ): Boolean = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return@withContext false
        val params = overrideParams ?: photo.toFilterParams().scaled(photo.filterIntensity)
        val decoded = FilterEngine.decodeOrientedBitmapFromPathOrUri(context, photo.localPath, maxDimension = 2560)
            ?: return@withContext false
        val filtered = if (params.isIdentity) decoded else FilterEngine.bakeFilteredBitmap(decoded, params)

        val fileName = "LUMA_${System.currentTimeMillis()}.jpg"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Luma")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }

        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        if (uri == null) {
            if (filtered != decoded) filtered.recycle()
            decoded.recycle()
            return@withContext false
        }

        return@withContext try {
            resolver.openOutputStream(uri)?.use { out ->
                filtered.compress(android.graphics.Bitmap.CompressFormat.JPEG, 94, out)
                out.flush()
            } ?: return@withContext false
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            true
        } catch (_: Exception) {
            resolver.delete(uri, null, null)
            false
        } finally {
            if (filtered != decoded) filtered.recycle()
            decoded.recycle()
        }
    }

    fun clearShareCache(context: Context): Long {
        val dir = shareCacheDir(context)
        val bytes = dir.listFiles()?.sumOf { it.length() } ?: 0L
        dir.listFiles()?.forEach { it.delete() }
        return bytes
    }

    fun getShareCacheBytes(context: Context): Long {
        return shareCacheDir(context).listFiles()?.sumOf { it.length() } ?: 0L
    }
}

package com.example.media

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.ContextCompat

data class ScannedDevicePhoto(
    val uri: Uri,
    val displayName: String,
    val mimeType: String,
    val fileSizeBytes: Long,
    val width: Int,
    val height: Int,
    val dateTakenMillis: Long,
    val bucketId: String,
    val bucketName: String,
)

data class ScannedDeviceAlbum(
    val bucketId: String,
    val name: String,
    val photos: List<ScannedDevicePhoto>,
)

enum class MediaAccessState {
    NONE,
    PARTIAL,
    FULL,
}

object MediaStoreScanner {

    fun requiredPermissions(): Array<String> {
        return when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
            )
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
            )
            else -> arrayOf(
                Manifest.permission.READ_EXTERNAL_STORAGE,
            )
        }
    }

    fun getMediaAccessState(context: Context): MediaAccessState {
        return when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> {
                val full = ContextCompat.checkSelfPermission(
                    context, Manifest.permission.READ_MEDIA_IMAGES
                ) == PackageManager.PERMISSION_GRANTED
                val selected = ContextCompat.checkSelfPermission(
                    context, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
                ) == PackageManager.PERMISSION_GRANTED
                when {
                    full -> MediaAccessState.FULL
                    selected -> MediaAccessState.PARTIAL
                    else -> MediaAccessState.NONE
                }
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                val full = ContextCompat.checkSelfPermission(
                    context, Manifest.permission.READ_MEDIA_IMAGES
                ) == PackageManager.PERMISSION_GRANTED
                if (full) MediaAccessState.FULL else MediaAccessState.NONE
            }
            else -> {
                val full = ContextCompat.checkSelfPermission(
                    context, Manifest.permission.READ_EXTERNAL_STORAGE
                ) == PackageManager.PERMISSION_GRANTED
                if (full) MediaAccessState.FULL else MediaAccessState.NONE
            }
        }
    }

    /**
     * Reads all image albums directly from MediaStore, preserving exact phone bucket names
     * and photo ordering (newest first). Works across API 24–37+.
     */
    fun scanAllDeviceAlbums(context: Context): List<ScannedDeviceAlbum> {
        val primaryCollection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }

        val fullProjection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.MIME_TYPE,
            MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.WIDTH,
            MediaStore.Images.Media.HEIGHT,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.DATE_MODIFIED,
            MediaStore.Images.Media.BUCKET_ID,
            MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
        )

        val minimalProjection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.MIME_TYPE,
            MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.DATE_MODIFIED,
        )

        val primaryResult = runMediaQuery(
            context = context,
            collection = primaryCollection,
            projection = fullProjection,
            sortOrder = "${MediaStore.Images.Media.DATE_ADDED} DESC",
        )
        if (primaryResult != null) return primaryResult

        return runMediaQuery(
            context = context,
            collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            projection = minimalProjection,
            sortOrder = null,
        ) ?: emptyList()
    }

    private fun runMediaQuery(
        context: Context,
        collection: Uri,
        projection: Array<String>,
        sortOrder: String?,
    ): List<ScannedDeviceAlbum>? {
        val albumMap = LinkedHashMap<String, MutableList<ScannedDevicePhoto>>()
        val bucketNames = HashMap<String, String>()

        return try {
            val cursor = context.contentResolver.query(
                collection,
                projection,
                null,
                null,
                sortOrder,
            ) ?: return null

            cursor.use { c ->
                val idIdx = c.getColumnIndex(MediaStore.Images.Media._ID)
                if (idIdx < 0) return null
                val nameIdx = c.getColumnIndex(MediaStore.Images.Media.DISPLAY_NAME)
                val mimeIdx = c.getColumnIndex(MediaStore.Images.Media.MIME_TYPE)
                val sizeIdx = c.getColumnIndex(MediaStore.Images.Media.SIZE)
                val widthIdx = c.getColumnIndex(MediaStore.Images.Media.WIDTH)
                val heightIdx = c.getColumnIndex(MediaStore.Images.Media.HEIGHT)
                val addedIdx = c.getColumnIndex(MediaStore.Images.Media.DATE_ADDED)
                val modIdx = c.getColumnIndex(MediaStore.Images.Media.DATE_MODIFIED)
                val bucketIdIdx = c.getColumnIndex(MediaStore.Images.Media.BUCKET_ID)
                val bucketNameIdx = c.getColumnIndex(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)

                while (c.moveToNext()) {
                    if (c.isNull(idIdx)) continue
                    val id = c.getLong(idIdx)
                    val uri = ContentUris.withAppendedId(collection, id)
                    val displayName = (if (nameIdx >= 0 && !c.isNull(nameIdx)) c.getString(nameIdx) else null)
                        ?: "IMG_$id.jpg"
                    val mime = (if (mimeIdx >= 0 && !c.isNull(mimeIdx)) c.getString(mimeIdx) else null)
                        ?: "image/jpeg"
                    val size = if (sizeIdx >= 0 && !c.isNull(sizeIdx)) c.getLong(sizeIdx) else 0L
                    val width = if (widthIdx >= 0 && !c.isNull(widthIdx)) c.getInt(widthIdx) else 1
                    val height = if (heightIdx >= 0 && !c.isNull(heightIdx)) c.getInt(heightIdx) else 1

                    val dateAddedSec = if (addedIdx >= 0 && !c.isNull(addedIdx)) c.getLong(addedIdx) else 0L
                    val dateModSec = if (modIdx >= 0 && !c.isNull(modIdx)) c.getLong(modIdx) else 0L
                    val timestamp = when {
                        dateModSec > 0L -> dateModSec * 1000L
                        dateAddedSec > 0L -> dateAddedSec * 1000L
                        else -> System.currentTimeMillis()
                    }

                    val bucketId = (if (bucketIdIdx >= 0 && !c.isNull(bucketIdIdx)) c.getString(bucketIdIdx) else null)
                        ?: "default"
                    val bucketName = (if (bucketNameIdx >= 0 && !c.isNull(bucketNameIdx)) c.getString(bucketNameIdx) else null)
                        ?.takeIf { it.isNotBlank() }
                        ?: "Gallery"

                    val photo = ScannedDevicePhoto(
                        uri = uri,
                        displayName = displayName,
                        mimeType = mime,
                        fileSizeBytes = size.coerceAtLeast(0L),
                        width = width.coerceAtLeast(1),
                        height = height.coerceAtLeast(1),
                        dateTakenMillis = timestamp,
                        bucketId = bucketId,
                        bucketName = bucketName,
                    )
                    bucketNames.putIfAbsent(bucketId, bucketName)
                    albumMap.getOrPut(bucketId) { mutableListOf() }.add(photo)
                }
            }

            albumMap.entries.map { (bucketId, photos) ->
                ScannedDeviceAlbum(
                    bucketId = bucketId,
                    name = bucketNames[bucketId] ?: "Gallery",
                    photos = photos,
                )
            }
        } catch (_: Exception) {
            null
        }
    }
}

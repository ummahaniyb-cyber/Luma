package com.example.data.repository

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import com.example.data.local.AlbumEntity
import com.example.data.local.AlbumWithStats
import com.example.data.local.FilterPresetEntity
import com.example.data.local.LumaDao
import com.example.data.local.PhotoEntity
import com.example.media.FilterEngine
import com.example.media.LocalThumbnailCache
import com.example.media.MediaStoreScanner
import com.example.model.BuiltInFilters
import com.example.model.FilterParams
import com.example.model.FilterPreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID

data class ImportResult(
    val importedCount: Int,
    val skippedDuplicates: Int,
    val albumName: String,
    val albumId: String,
    val discoveredCount: Int = 0,
    val failedCount: Int = 0,
)

data class ImportProgress(
    val current: Int,
    val total: Int,
    val albumName: String,
    val currentFileName: String,
    val isSync: Boolean = false,
) {
    val fraction: Float
        get() = if (total > 0) (current.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
}

data class CacheRepairReport(
    val rebuiltThumbs: Int,
    val removedOrphans: Int,
    val missingEntries: Int,
    val freedBytes: Long,
)

private data class ScannedDoc(
    val uri: Uri,
    val displayName: String,
    val mimeType: String,
    val dateModified: Long,
)

class LumaRepository(
    private val context: Context,
    private val dao: LumaDao,
) {
    private val albumsRootDir: File
        get() = File(context.filesDir, "albums").apply { mkdirs() }

    val albumsWithStats: Flow<List<AlbumWithStats>> = dao.observeAlbumsWithStats()
    val allPhotos: Flow<List<PhotoEntity>> = dao.observeAllPhotos()
    val totalOfflineBytes: Flow<Long> = dao.observeTotalOfflineBytes()
    val filterPresets: Flow<List<FilterPreset>> = dao.observeFilterPresets().map { list ->
        list.map { it.toModel() }
    }

    fun observePhotosInAlbum(albumId: String): Flow<List<PhotoEntity>> = dao.observePhotosInAlbum(albumId)

    fun getThumbnailCacheBytes(): Long = LocalThumbnailCache.getTotalThumbBytes(context)

    suspend fun ensureBuiltInPresets() = withContext(Dispatchers.IO) {
        dao.insertPresetsIgnore(BuiltInFilters.ALL.map(FilterPresetEntity::fromModel))
    }

    suspend fun createAlbum(name: String, sourceLabel: String = "Custom Album"): AlbumEntity =
        withContext(Dispatchers.IO) {
            val cleanName = name.trim().ifEmpty { "Untitled Album" }
            val album = AlbumEntity(
                id = UUID.randomUUID().toString(),
                name = cleanName,
                sourceLabel = sourceLabel,
            )
            dao.insertAlbum(album)
            File(albumsRootDir, album.id).mkdirs()
            album
        }

    suspend fun renameAlbum(albumId: String, newName: String) = withContext(Dispatchers.IO) {
        val clean = newName.trim()
        if (clean.isNotEmpty()) {
            dao.renameAlbum(albumId, clean)
        }
    }

    suspend fun deleteAlbum(albumId: String) = withContext(Dispatchers.IO) {
        val photos = dao.getPhotosInAlbumOnce(albumId)
        photos.forEach { photo ->
            if (!photo.localPath.startsWith("content://")) {
                File(photo.localPath).delete()
            }
            LocalThumbnailCache.deleteThumbnail(photo.thumbnailPath)
        }
        File(albumsRootDir, albumId).deleteRecursively()
        dao.deleteAlbumById(albumId)
    }

    suspend fun deletePhoto(photo: PhotoEntity) = withContext(Dispatchers.IO) {
        if (!photo.localPath.startsWith("content://")) {
            File(photo.localPath).delete()
        }
        LocalThumbnailCache.deleteThumbnail(photo.thumbnailPath)
        dao.deletePhotoById(photo.id)
    }

    suspend fun toggleFavorite(photo: PhotoEntity) = withContext(Dispatchers.IO) {
        dao.setFavorite(photo.id, !photo.isFavorite)
    }

    suspend fun setFavorite(photoId: String, favorite: Boolean) = withContext(Dispatchers.IO) {
        dao.setFavorite(photoId, favorite)
    }

    suspend fun applyFilterToPhoto(
        photoId: String,
        presetId: String,
        intensity: Float,
        params: FilterParams,
    ) = withContext(Dispatchers.IO) {
        dao.updatePhotoFilter(
            photoId = photoId,
            presetId = presetId,
            intensity = intensity.coerceIn(0f, 1f),
            exposure = params.exposure,
            contrast = params.contrast,
            saturation = params.saturation,
            warmth = params.warmth,
            tint = params.tint,
            fade = params.fade,
            vignette = params.vignette,
        )
    }

    suspend fun saveCustomFilterPreset(name: String, params: FilterParams, existingId: String? = null): FilterPreset =
        withContext(Dispatchers.IO) {
            val preset = FilterPreset(
                id = existingId ?: "custom_${UUID.randomUUID()}",
                name = name.trim().ifEmpty { "Custom Look" },
                isBuiltIn = false,
                params = params,
                sortOrder = 200,
            )
            dao.upsertPreset(FilterPresetEntity.fromModel(preset))
            preset
        }

    suspend fun deleteCustomFilterPreset(presetId: String) = withContext(Dispatchers.IO) {
        dao.deleteCustomPreset(presetId)
    }

    /**
     * Imports an entire folder chosen via zero-permission Android SAF (OpenDocumentTree).
     * Persists read URI permission for future incremental re-syncs and preserves direct
     * subfolders as separate albums just like on the device.
     */
    suspend fun importFolderTree(
        treeUri: Uri,
        onProgress: (ImportProgress) -> Unit = {},
    ): ImportResult = withContext(Dispatchers.IO) {
        try {
            context.contentResolver.takePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        } catch (_: Exception) {
            // Some document providers omit persistable flags; offline copy still succeeds.
        }

        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val rootName = queryDocumentDisplayName(treeUri, rootDocId)
            ?.takeIf { it.isNotBlank() }
            ?: rootDocId.substringAfterLast(':').substringAfterLast('/').ifBlank { "Imported Folder" }

        val foldersToImport = mutableListOf<Triple<String, String, List<ScannedDoc>>>()
        val rootImages = mutableListOf<ScannedDoc>()

        scanDocumentFolder(
            treeUri = treeUri,
            folderDocId = rootDocId,
            depth = 0,
            rootImages = rootImages,
            subFolders = foldersToImport,
        )

        if (rootImages.isNotEmpty()) {
            foldersToImport.add(0, Triple(rootName, treeUri.toString(), rootImages))
        }

        // Fallback: on Android 11+, SAF can hide images inside restricted/media folders.
        // If READ_MEDIA_IMAGES is granted and SAF returned 0 images, match via MediaStore!
        if (foldersToImport.isEmpty() &&
            MediaStoreScanner.getMediaAccessState(context) != com.example.media.MediaAccessState.NONE
        ) {
            val targetLower = rootName.trim().lowercase(Locale.US)
            val matchedBuckets = MediaStoreScanner.scanAllDeviceAlbums(context).filter { bucket ->
                val bLower = bucket.name.trim().lowercase(Locale.US)
                bLower == targetLower || targetLower in setOf(
                    "dcim", "pictures", "internal storage", "storage",
                    "primary", "download", "downloads", "photos", "images",
                )
            }
            if (matchedBuckets.isNotEmpty()) {
                val res = syncDeviceMediaStore(onProgress = onProgress)
                return@withContext res
            }
        }

        val totalFiles = foldersToImport.sumOf { it.third.size }
        var processedSoFar = 0
        var totalImported = 0
        var totalDuplicates = 0
        var primaryAlbumId = ""
        var primaryAlbumName = rootName

        for ((index, entry) in foldersToImport.withIndex()) {
            val (folderName, sourceKey, images) = entry
            val existing = dao.getAlbumByTreeUri(sourceKey)
            val album = existing ?: AlbumEntity(
                id = UUID.randomUUID().toString(),
                name = folderName,
                sourceLabel = "Device Folder",
                sourceTreeUri = sourceKey,
            ).also { dao.insertAlbum(it) }

            if (index == 0) {
                primaryAlbumId = album.id
                primaryAlbumName = album.name
            }

            val existingHashes = dao.getContentHashesInAlbum(album.id).toMutableSet()
            val existingUris = dao.getSourceUrisInAlbum(album.id).toMutableSet()

            val (importedEntities, skipped) = copyDocsToOfflineAlbum(
                albumId = album.id,
                albumName = album.name,
                docs = images,
                existingHashes = existingHashes,
                existingUris = existingUris,
                isSync = existing != null,
                progressOffset = processedSoFar,
                grandTotal = totalFiles,
                onProgress = onProgress,
            )
            processedSoFar += images.size
            totalDuplicates += skipped

            if (importedEntities.isNotEmpty()) {
                dao.insertPhotos(importedEntities)
                dao.updateAlbumCover(
                    albumId = album.id,
                    coverPath = importedEntities.first().preferredThumbPath,
                )
            }
            dao.markAlbumSynced(album.id)
            totalImported += importedEntities.size
        }

        ImportResult(
            importedCount = totalImported,
            skippedDuplicates = totalDuplicates,
            albumName = if (foldersToImport.size > 1) "${foldersToImport.size} albums" else primaryAlbumName,
            albumId = primaryAlbumId,
            discoveredCount = totalFiles,
            failedCount = (totalFiles - totalImported - totalDuplicates).coerceAtLeast(0),
        )
    }

    /**
     * Incrementally re-scans a single linked device folder album, importing only newly added
     * photos while leaving existing offline copies, favorites, and custom filters untouched.
     */
    suspend fun syncLinkedAlbum(
        albumId: String,
        onProgress: (ImportProgress) -> Unit = {},
    ): ImportResult = withContext(Dispatchers.IO) {
        val album = dao.getAlbumById(albumId)
            ?: return@withContext ImportResult(0, 0, "", albumId)
        val rawKey = album.sourceTreeUri
            ?: return@withContext ImportResult(0, 0, album.name, album.id)

        if (rawKey.startsWith("mediastore:")) {
            return@withContext syncDeviceMediaStore(onProgress = onProgress)
        }

        val treeUri = Uri.parse(rawKey.substringBefore('#'))
        val docId = if (rawKey.contains('#')) {
            rawKey.substringAfter('#')
        } else {
            DocumentsContract.getTreeDocumentId(treeUri)
        }

        val images = scanSingleFolderDirect(treeUri, docId)
        val existingHashes = dao.getContentHashesInAlbum(album.id).toMutableSet()
        val existingUris = dao.getSourceUrisInAlbum(album.id).toMutableSet()

        val (importedEntities, skipped) = copyDocsToOfflineAlbum(
            albumId = album.id,
            albumName = album.name,
            docs = images,
            existingHashes = existingHashes,
            existingUris = existingUris,
            isSync = true,
            progressOffset = 0,
            grandTotal = images.size,
            onProgress = onProgress,
        )

        if (importedEntities.isNotEmpty()) {
            dao.insertPhotos(importedEntities)
            if (album.coverPath.isNullOrBlank()) {
                dao.updateAlbumCover(album.id, importedEntities.first().preferredThumbPath)
            }
        }
        dao.markAlbumSynced(album.id)

        ImportResult(
            importedCount = importedEntities.size,
            skippedDuplicates = skipped,
            albumName = album.name,
            albumId = album.id,
        )
    }

    suspend fun syncAllLinkedAlbums(
        onProgress: (ImportProgress) -> Unit = {},
    ): ImportResult = withContext(Dispatchers.IO) {
        val linked = dao.getLinkedFolderAlbums().filter { it.sourceTreeUri?.startsWith("mediastore:") == false }
        var totalAdded = 0
        var totalSkipped = 0
        if (MediaStoreScanner.getMediaAccessState(context) != com.example.media.MediaAccessState.NONE) {
            val res = syncDeviceMediaStore(onProgress)
            totalAdded += res.importedCount
            totalSkipped += res.skippedDuplicates
        }
        for (album in linked) {
            try {
                val res = syncLinkedAlbum(album.id, onProgress)
                totalAdded += res.importedCount
                totalSkipped += res.skippedDuplicates
            } catch (_: Exception) {
                // Skip revoked folder gracefully and continue syncing remaining linked albums
            }
        }
        ImportResult(
            importedCount = totalAdded,
            skippedDuplicates = totalSkipped,
            albumName = "your albums",
            albumId = linked.firstOrNull()?.id ?: "",
        )
    }

    /**
     * Scans the phone's MediaStore directly (requires READ_MEDIA_IMAGES / READ_EXTERNAL_STORAGE)
     * and indexes every existing phone album & photo into Room instantaneously using live
     * content:// URIs — preserving all existing favorites, filters, and offline copies.
     */
    suspend fun syncDeviceMediaStore(
        onProgress: (ImportProgress) -> Unit = {},
    ): ImportResult = withContext(Dispatchers.IO) {
        val deviceAlbums = MediaStoreScanner.scanAllDeviceAlbums(context)
        if (deviceAlbums.isEmpty()) {
            return@withContext ImportResult(0, 0, "Phone Gallery", "")
        }

        val totalFound = deviceAlbums.sumOf { it.photos.size }
        var addedCount = 0
        var skippedCount = 0
        var primaryAlbumId = ""
        var processed = 0

        for ((idx, bucket) in deviceAlbums.withIndex()) {
            val sourceKey = "mediastore:${bucket.bucketId}"
            val existingAlbum = dao.getAlbumByTreeUri(sourceKey)
            val album = existingAlbum ?: AlbumEntity(
                id = UUID.randomUUID().toString(),
                name = bucket.name,
                sourceLabel = "Phone Gallery",
                sourceTreeUri = sourceKey,
                coverPath = bucket.photos.firstOrNull()?.uri?.toString(),
            ).also { dao.insertAlbum(it) }

            if (idx == 0) primaryAlbumId = album.id

            val existingUris = dao.getSourceUrisInAlbum(album.id).toHashSet()
            val toInsert = mutableListOf<PhotoEntity>()

            for (photo in bucket.photos) {
                processed++
                val uriStr = photo.uri.toString()
                if (uriStr in existingUris) {
                    skippedCount++
                    continue
                }
                toInsert.add(
                    PhotoEntity(
                        id = UUID.randomUUID().toString(),
                        albumId = album.id,
                        displayName = photo.displayName,
                        localPath = uriStr,
                        thumbnailPath = null,
                        sourceDocUri = uriStr,
                        contentHash = "",
                        mimeType = photo.mimeType,
                        fileSizeBytes = photo.fileSizeBytes,
                        width = photo.width,
                        height = photo.height,
                        capturedAt = photo.dateTakenMillis,
                    )
                )
            }

            if (toInsert.isNotEmpty()) {
                dao.insertPhotos(toInsert)
                addedCount += toInsert.size
            }
            if (existingAlbum == null || existingAlbum.coverPath.isNullOrBlank()) {
                bucket.photos.firstOrNull()?.uri?.toString()?.let { cover ->
                    dao.updateAlbumCover(album.id, cover)
                }
            }
            dao.markAlbumSynced(album.id)

            onProgress(
                ImportProgress(
                    current = processed,
                    total = totalFound,
                    albumName = bucket.name,
                    currentFileName = "${bucket.photos.size} photos",
                    isSync = true,
                )
            )
        }

        ImportResult(
            importedCount = addedCount,
            skippedDuplicates = skippedCount,
            albumName = if (deviceAlbums.size == 1) deviceAlbums.first().name else "${deviceAlbums.size} albums",
            albumId = primaryAlbumId,
        )
    }

    /**
     * Copies any live content:// photos inside an album into private offline storage
     * with generated 480px thumbnails and SHA-256 fingerprints, preserving all
     * favorites and custom filters.
     */
    suspend fun cacheAlbumOffline(
        albumId: String,
        onProgress: (ImportProgress) -> Unit = {},
    ): ImportResult = withContext(Dispatchers.IO) {
        val album = dao.getAlbumById(albumId)
            ?: return@withContext ImportResult(0, 0, "", albumId)
        val livePhotos = dao.getPhotosInAlbumOnce(albumId)
            .filter { it.localPath.startsWith("content://") }
        if (livePhotos.isEmpty()) {
            return@withContext ImportResult(0, 0, album.name, album.id)
        }

        val albumDir = File(albumsRootDir, album.id).apply { mkdirs() }
        var cachedCount = 0

        livePhotos.forEachIndexed { index, photo ->
            onProgress(
                ImportProgress(
                    current = index + 1,
                    total = livePhotos.size,
                    albumName = album.name,
                    currentFileName = photo.displayName,
                    isSync = false,
                )
            )
            val uri = Uri.parse(photo.localPath)
            val safeExt = photo.displayName.substringAfterLast('.', "jpg")
                .lowercase(Locale.US)
                .takeIf {
                    it in setOf(
                        "jpg", "jpeg", "jfif", "png", "webp", "heic", "heif",
                        "gif", "bmp", "avif", "tif", "tiff", "dng",
                    )
                }
                ?: "jpg"
            val destFile = File(albumDir, "${photo.id}.$safeExt")

            val copied = try {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(destFile).use { output -> input.copyTo(output) }
                } != null
            } catch (_: Exception) {
                destFile.delete()
                false
            }

            if (copied && destFile.exists() && destFile.length() > 0L) {
                val contentHash = LocalThumbnailCache.computeFastFingerprint(destFile)
                val (w, h) = LocalThumbnailCache.readOrientedDimensions(destFile)
                val thumbFile = LocalThumbnailCache.generateThumbnail(context, photo.id, destFile)
                dao.updatePhoto(
                    photo.copy(
                        localPath = destFile.absolutePath,
                        thumbnailPath = thumbFile?.absolutePath,
                        contentHash = contentHash,
                        fileSizeBytes = destFile.length(),
                        width = w,
                        height = h,
                    )
                )
                if (cachedCount == 0) {
                    dao.updateAlbumCover(album.id, thumbFile?.absolutePath ?: destFile.absolutePath)
                }
                cachedCount++
            } else {
                destFile.delete()
            }
        }
        dao.markAlbumSynced(album.id)

        ImportResult(
            importedCount = cachedCount,
            skippedDuplicates = livePhotos.size - cachedCount,
            albumName = album.name,
            albumId = album.id,
        )
    }

    /**
     * Scans a folder URI recursively up to 4 levels deep so nested device folders
     * become clean separate albums offline. Resilient against restricted subfolders
     * (like .thumbnails or Android/data) and non-standard MIME types.
     */
    private fun scanDocumentFolder(
        treeUri: Uri,
        folderDocId: String,
        depth: Int,
        rootImages: MutableList<ScannedDoc>,
        subFolders: MutableList<Triple<String, String, List<ScannedDoc>>>,
    ) {
        if (depth > 4) return
        val childrenUri = try {
            DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, folderDocId)
        } catch (_: Exception) {
            return
        }
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
        )
        val localImages = mutableListOf<ScannedDoc>()

        val cursor = try {
            context.contentResolver.query(childrenUri, projection, null, null, null)
                ?: context.contentResolver.query(childrenUri, null, null, null, null)
        } catch (_: Exception) {
            null
        }

        cursor?.use { c ->
            val idIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
            val modIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

            while (c.moveToNext()) {
                val docId = (if (idIdx >= 0 && !c.isNull(idIdx)) c.getString(idIdx) else null) ?: continue
                val displayName = (if (nameIdx >= 0 && !c.isNull(nameIdx)) c.getString(nameIdx) else null) ?: "image.jpg"
                val mime = (if (mimeIdx >= 0 && !c.isNull(mimeIdx)) c.getString(mimeIdx) else null) ?: ""
                val modified = if (modIdx >= 0 && !c.isNull(modIdx)) c.getLong(modIdx) else 0L

                if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                    // Skip hidden cache/trash folders
                    if (displayName.startsWith(".")) continue
                    val subImages = mutableListOf<ScannedDoc>()
                    scanDocumentFolder(
                        treeUri = treeUri,
                        folderDocId = docId,
                        depth = depth + 1,
                        rootImages = subImages,
                        subFolders = subFolders,
                    )
                    if (subImages.isNotEmpty()) {
                        subFolders.add(Triple(displayName, "$treeUri#$docId", subImages))
                    }
                } else if (isSupportedImage(mime, displayName)) {
                    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                    localImages.add(
                        ScannedDoc(
                            uri = docUri,
                            displayName = displayName,
                            mimeType = inferMimeType(mime, displayName),
                            dateModified = modified.takeIf { it > 0L } ?: System.currentTimeMillis(),
                        )
                    )
                }
            }
        }

        if (depth == 0 || localImages.isNotEmpty()) {
            rootImages.addAll(localImages)
        }
    }

    private fun scanSingleFolderDirect(treeUri: Uri, folderDocId: String): List<ScannedDoc> {
        val list = mutableListOf<ScannedDoc>()
        val childrenUri = try {
            DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, folderDocId)
        } catch (_: Exception) {
            return list
        }
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
        )
        val cursor = try {
            context.contentResolver.query(childrenUri, projection, null, null, null)
                ?: context.contentResolver.query(childrenUri, null, null, null, null)
        } catch (_: Exception) {
            null
        }
        cursor?.use { c ->
            val idIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
            val modIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

            while (c.moveToNext()) {
                val docId = (if (idIdx >= 0 && !c.isNull(idIdx)) c.getString(idIdx) else null) ?: continue
                val displayName = (if (nameIdx >= 0 && !c.isNull(nameIdx)) c.getString(nameIdx) else null) ?: "image.jpg"
                val mime = (if (mimeIdx >= 0 && !c.isNull(mimeIdx)) c.getString(mimeIdx) else null) ?: ""
                val modified = if (modIdx >= 0 && !c.isNull(modIdx)) c.getLong(modIdx) else 0L
                if (mime != DocumentsContract.Document.MIME_TYPE_DIR && isSupportedImage(mime, displayName)) {
                    list.add(
                        ScannedDoc(
                            uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId),
                            displayName = displayName,
                            mimeType = inferMimeType(mime, displayName),
                            dateModified = modified.takeIf { it > 0L } ?: System.currentTimeMillis(),
                        )
                    )
                }
            }
        }
        return list.sortedByDescending { it.dateModified }
    }

    private fun queryDocumentDisplayName(treeUri: Uri, docId: String): String? {
        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
        return try {
            context.contentResolver.query(
                docUri,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Imports photos selected via zero-permission Android Photo Picker into a chosen or new album
     * with full offline copies, disk-backed thumbnails, and SHA-256 deduplication.
     */
    suspend fun importPhotoUris(
        uris: List<Uri>,
        targetAlbumId: String?,
        newAlbumName: String? = null,
        onProgress: (ImportProgress) -> Unit = {},
    ): ImportResult = withContext(Dispatchers.IO) {
        if (uris.isEmpty()) return@withContext ImportResult(0, 0, "", "")

        val album = when {
            !targetAlbumId.isNullOrBlank() -> dao.getAlbumById(targetAlbumId)
                ?: createAlbum(newAlbumName ?: "Gallery Import", sourceLabel = "Gallery Pick")
            else -> createAlbum(
                name = newAlbumName?.takeIf { it.isNotBlank() } ?: "Gallery Import",
                sourceLabel = "Gallery Pick",
            )
        }

        val now = System.currentTimeMillis()
        val docs = uris.mapIndexed { idx, uri ->
            val name = queryOpenableName(uri) ?: "IMG_${now}_$idx.jpg"
            val mime = context.contentResolver.getType(uri) ?: inferMimeType("", name)
            ScannedDoc(uri = uri, displayName = name, mimeType = mime, dateModified = now - idx * 10L)
        }

        val existingHashes = dao.getContentHashesInAlbum(album.id).toMutableSet()
        val existingUris = dao.getSourceUrisInAlbum(album.id).toMutableSet()

        val (importedEntities, skipped) = copyDocsToOfflineAlbum(
            albumId = album.id,
            albumName = album.name,
            docs = docs,
            existingHashes = existingHashes,
            existingUris = existingUris,
            isSync = false,
            progressOffset = 0,
            grandTotal = docs.size,
            onProgress = onProgress,
        )

        if (importedEntities.isNotEmpty()) {
            dao.insertPhotos(importedEntities)
            if (album.coverPath.isNullOrBlank()) {
                dao.updateAlbumCover(album.id, importedEntities.first().preferredThumbPath)
            }
        }
        dao.markAlbumSynced(album.id)

        ImportResult(
            importedCount = importedEntities.size,
            skippedDuplicates = skipped,
            albumName = album.name,
            albumId = album.id,
        )
    }

    private fun copyDocsToOfflineAlbum(
        albumId: String,
        albumName: String,
        docs: List<ScannedDoc>,
        existingHashes: MutableSet<String>,
        existingUris: MutableSet<String>,
        isSync: Boolean,
        progressOffset: Int,
        grandTotal: Int,
        onProgress: (ImportProgress) -> Unit,
    ): Pair<List<PhotoEntity>, Int> {
        val albumDir = File(albumsRootDir, albumId).apply { mkdirs() }
        val entities = mutableListOf<PhotoEntity>()
        var skipped = 0

        docs.forEachIndexed { index, doc ->
            onProgress(
                ImportProgress(
                    current = progressOffset + index + 1,
                    total = grandTotal,
                    albumName = albumName,
                    currentFileName = doc.displayName,
                    isSync = isSync,
                )
            )

            val uriStr = doc.uri.toString()
            if (uriStr in existingUris) {
                skipped++
                return@forEachIndexed
            }

            val safeExt = doc.displayName.substringAfterLast('.', "jpg")
                .lowercase(Locale.US)
                .takeIf {
                    it in setOf(
                        "jpg", "jpeg", "jfif", "png", "webp", "heic", "heif",
                        "gif", "bmp", "avif", "tif", "tiff", "dng",
                    )
                }
                ?: "jpg"
            val photoId = UUID.randomUUID().toString()
            val destFile = File(albumDir, "$photoId.$safeExt")

            val copied = try {
                context.contentResolver.openInputStream(doc.uri)?.use { input ->
                    FileOutputStream(destFile).use { output ->
                        input.copyTo(output)
                    }
                } != null
            } catch (_: Exception) {
                destFile.delete()
                false
            }

            if (!copied || !destFile.exists() || destFile.length() == 0L) {
                destFile.delete()
                return@forEachIndexed
            }

            val contentHash = LocalThumbnailCache.computeFastFingerprint(destFile)
            if (contentHash in existingHashes) {
                destFile.delete()
                skipped++
                return@forEachIndexed
            }

            val (w, h) = LocalThumbnailCache.readOrientedDimensions(destFile)
            val thumbFile = LocalThumbnailCache.generateThumbnail(context, photoId, destFile)

            entities.add(
                PhotoEntity(
                    id = photoId,
                    albumId = albumId,
                    displayName = doc.displayName,
                    localPath = destFile.absolutePath,
                    thumbnailPath = thumbFile?.absolutePath,
                    sourceDocUri = uriStr,
                    contentHash = contentHash,
                    mimeType = doc.mimeType,
                    fileSizeBytes = destFile.length(),
                    width = w,
                    height = h,
                    capturedAt = doc.dateModified,
                )
            )
            existingHashes.add(contentHash)
            existingUris.add(uriStr)
        }

        return entities to skipped
    }

    /**
     * Checks all Room photo entries against offline storage, rebuilds missing thumbnails,
     * removes missing DB rows, and deletes orphaned files not tracked by Room.
     */
    suspend fun verifyAndRepairCache(): CacheRepairReport = withContext(Dispatchers.IO) {
        val all = dao.getAllPhotosOnce()
        val trackedFullPaths = mutableSetOf<String>()
        val trackedThumbPaths = mutableSetOf<String>()

        var rebuiltThumbs = 0
        var missingEntries = 0

        for (photo in all) {
            // Skip live MediaStore content:// references so they aren't removed as missing files
            if (photo.localPath.startsWith("content://")) continue
            val fullFile = File(photo.localPath)
            if (!fullFile.exists() || fullFile.length() == 0L) {
                LocalThumbnailCache.deleteThumbnail(photo.thumbnailPath)
                dao.deletePhotoById(photo.id)
                missingEntries++
                continue
            }
            trackedFullPaths.add(fullFile.absolutePath)

            val thumbFile = photo.thumbnailPath?.let { File(it) }
            if (thumbFile == null || !thumbFile.exists() || thumbFile.length() == 0L) {
                val rebuilt = LocalThumbnailCache.generateThumbnail(context, photo.id, fullFile)
                if (rebuilt != null) {
                    dao.updateThumbnailPath(photo.id, rebuilt.absolutePath)
                    trackedThumbPaths.add(rebuilt.absolutePath)
                    rebuiltThumbs++
                }
            } else {
                trackedThumbPaths.add(thumbFile.absolutePath)
            }
        }

        var removedOrphans = 0
        var freedBytes = 0L

        // Sweep orphan full-res files in filesDir/albums/
        albumsRootDir.walkTopDown().filter { it.isFile }.forEach { file ->
            if (file.absolutePath !in trackedFullPaths) {
                freedBytes += file.length()
                if (file.delete()) removedOrphans++
            }
        }

        // Sweep orphan thumbnails in filesDir/thumbs/
        LocalThumbnailCache.thumbsDir(context).listFiles()?.forEach { file ->
            if (file.isFile && file.absolutePath !in trackedThumbPaths) {
                freedBytes += file.length()
                if (file.delete()) removedOrphans++
            }
        }

        CacheRepairReport(
            rebuiltThumbs = rebuiltThumbs,
            removedOrphans = removedOrphans,
            missingEntries = missingEntries,
            freedBytes = freedBytes,
        )
    }

    private fun queryOpenableName(uri: Uri): String? {
        return try {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Saves a camera capture directly to offline storage with the chosen live filter baked in
     * plus a pre-generated fast thumbnail.
     */
    suspend fun saveCameraCapture(
        bitmap: Bitmap,
        filterPreset: FilterPreset,
        targetAlbumId: String?,
    ): PhotoEntity = withContext(Dispatchers.IO) {
        val album = when {
            !targetAlbumId.isNullOrBlank() -> dao.getAlbumById(targetAlbumId)
            else -> dao.getAllAlbumsOnce().firstOrNull { it.name == "Camera Roll" && it.sourceLabel == "Camera" }
        } ?: createAlbum(name = "Camera Roll", sourceLabel = "Camera")

        val albumDir = File(albumsRootDir, album.id).apply { mkdirs() }
        val photoId = UUID.randomUUID().toString()
        val destFile = File(albumDir, "$photoId.jpg")
        val filtered = if (filterPreset.params.isIdentity) {
            bitmap
        } else {
            FilterEngine.bakeFilteredBitmap(bitmap, filterPreset.params)
        }

        val sizeBytes = try {
            FilterEngine.saveJpeg(filtered, destFile, quality = 93)
        } finally {
            if (filtered != bitmap) filtered.recycle()
        }

        val thumbFile = LocalThumbnailCache.generateThumbnail(context, photoId, destFile)
        val contentHash = LocalThumbnailCache.computeFastFingerprint(destFile)

        val entity = PhotoEntity(
            id = photoId,
            albumId = album.id,
            displayName = "LUMA_${System.currentTimeMillis()}.jpg",
            localPath = destFile.absolutePath,
            thumbnailPath = thumbFile?.absolutePath,
            sourceDocUri = null,
            contentHash = contentHash,
            mimeType = "image/jpeg",
            fileSizeBytes = sizeBytes,
            width = bitmap.width,
            height = bitmap.height,
            capturedAt = System.currentTimeMillis(),
            filterPresetId = "builtin_original",
            filterIntensity = 1f,
        )
        dao.insertPhoto(entity)
        dao.updateAlbumCover(album.id, entity.preferredThumbPath)
        entity
    }

    private fun isSupportedImage(mime: String, name: String): Boolean {
        val lowerMime = mime.lowercase(Locale.US)
        if (lowerMime.startsWith("image/")) return true
        val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
        return ext in setOf(
            "jpg", "jpeg", "jfif", "png", "webp", "heic", "heif",
            "gif", "bmp", "avif", "tif", "tiff", "dng",
        )
    }

    private fun inferMimeType(mime: String, name: String): String {
        val lowerMime = mime.lowercase(Locale.US)
        if (lowerMime.startsWith("image/")) return lowerMime
        return when (name.substringAfterLast('.', "").lowercase(Locale.US)) {
            "png" -> "image/png"
            "webp" -> "image/webp"
            "heic", "heif" -> "image/heic"
            "gif" -> "image/gif"
            "bmp" -> "image/bmp"
            "avif" -> "image/avif"
            "tif", "tiff" -> "image/tiff"
            "dng" -> "image/x-adobe-dng"
            else -> "image/jpeg"
        }
    }

    companion object {
        fun formatBytes(bytes: Long): String {
            return when {
                bytes < 1024L -> "$bytes B"
                bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024f)
                bytes < 1024L * 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024f * 1024f))
                else -> String.format(Locale.US, "%.2f GB", bytes / (1024f * 1024f * 1024f))
            }
        }
    }
}

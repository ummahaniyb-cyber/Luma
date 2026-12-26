package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface LumaDao {
    @Query(
        """
        SELECT a.id, a.name, a.sourceLabel, a.sourceTreeUri,
               COALESCE(
                   a.coverPath,
                   (SELECT COALESCE(p2.thumbnailPath, p2.localPath) FROM photos p2 WHERE p2.albumId = a.id ORDER BY p2.capturedAt DESC LIMIT 1)
               ) AS coverPath,
               a.lastSyncedAt,
               a.updatedAt,
               COUNT(p.id) AS photoCount,
               COALESCE(SUM(p.fileSizeBytes), 0) AS totalBytes
        FROM albums a
        LEFT JOIN photos p ON a.id = p.albumId
        GROUP BY a.id
        ORDER BY a.updatedAt DESC
        """
    )
    fun observeAlbumsWithStats(): Flow<List<AlbumWithStats>>

    @Query("SELECT * FROM albums ORDER BY updatedAt DESC")
    suspend fun getAllAlbumsOnce(): List<AlbumEntity>

    @Query("SELECT * FROM albums WHERE sourceTreeUri IS NOT NULL AND sourceTreeUri != ''")
    suspend fun getLinkedFolderAlbums(): List<AlbumEntity>

    @Query("SELECT * FROM albums WHERE id = :albumId LIMIT 1")
    suspend fun getAlbumById(albumId: String): AlbumEntity?

    @Query("SELECT * FROM albums WHERE sourceTreeUri = :treeUri LIMIT 1")
    suspend fun getAlbumByTreeUri(treeUri: String): AlbumEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAlbum(album: AlbumEntity)

    @Query("UPDATE albums SET name = :name, updatedAt = :updatedAt WHERE id = :albumId")
    suspend fun renameAlbum(albumId: String, name: String, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE albums SET coverPath = :coverPath, updatedAt = :updatedAt WHERE id = :albumId")
    suspend fun updateAlbumCover(albumId: String, coverPath: String?, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE albums SET lastSyncedAt = :syncedAt, updatedAt = :syncedAt WHERE id = :albumId")
    suspend fun markAlbumSynced(albumId: String, syncedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM albums WHERE id = :albumId")
    suspend fun deleteAlbumById(albumId: String)

    @Query("SELECT * FROM photos ORDER BY capturedAt DESC")
    fun observeAllPhotos(): Flow<List<PhotoEntity>>

    @Query("SELECT * FROM photos ORDER BY capturedAt DESC")
    suspend fun getAllPhotosOnce(): List<PhotoEntity>

    @Query("SELECT * FROM photos WHERE albumId = :albumId ORDER BY capturedAt DESC")
    fun observePhotosInAlbum(albumId: String): Flow<List<PhotoEntity>>

    @Query("SELECT * FROM photos WHERE albumId = :albumId")
    suspend fun getPhotosInAlbumOnce(albumId: String): List<PhotoEntity>

    @Query("SELECT contentHash FROM photos WHERE albumId = :albumId AND contentHash != ''")
    suspend fun getContentHashesInAlbum(albumId: String): List<String>

    @Query("SELECT sourceDocUri FROM photos WHERE albumId = :albumId AND sourceDocUri IS NOT NULL")
    suspend fun getSourceUrisInAlbum(albumId: String): List<String>

    @Query("SELECT * FROM photos WHERE id = :photoId LIMIT 1")
    suspend fun getPhotoById(photoId: String): PhotoEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPhotos(photos: List<PhotoEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPhoto(photo: PhotoEntity)

    @Update
    suspend fun updatePhoto(photo: PhotoEntity)

    @Query("UPDATE photos SET thumbnailPath = :thumbPath WHERE id = :photoId")
    suspend fun updateThumbnailPath(photoId: String, thumbPath: String)

    @Query("UPDATE photos SET isFavorite = :favorite WHERE id = :photoId")
    suspend fun setFavorite(photoId: String, favorite: Boolean)

    @Query(
        """
        UPDATE photos SET
            filterPresetId = :presetId,
            filterIntensity = :intensity,
            exposure = :exposure,
            contrast = :contrast,
            saturation = :saturation,
            warmth = :warmth,
            tint = :tint,
            fade = :fade,
            vignette = :vignette
        WHERE id = :photoId
        """
    )
    suspend fun updatePhotoFilter(
        photoId: String,
        presetId: String,
        intensity: Float,
        exposure: Float,
        contrast: Float,
        saturation: Float,
        warmth: Float,
        tint: Float,
        fade: Float,
        vignette: Float,
    )

    @Query("DELETE FROM photos WHERE id = :photoId")
    suspend fun deletePhotoById(photoId: String)

    @Query("SELECT * FROM filter_presets ORDER BY isBuiltIn DESC, sortOrder ASC, createdAt DESC")
    fun observeFilterPresets(): Flow<List<FilterPresetEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertPresetsIgnore(presets: List<FilterPresetEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPreset(preset: FilterPresetEntity)

    @Query("DELETE FROM filter_presets WHERE id = :presetId AND isBuiltIn = 0")
    suspend fun deleteCustomPreset(presetId: String)

    @Query("SELECT COALESCE(SUM(fileSizeBytes), 0) FROM photos")
    fun observeTotalOfflineBytes(): Flow<Long>
}

package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.model.FilterParams
import com.example.model.FilterPreset

@Entity(tableName = "albums")
data class AlbumEntity(
    @PrimaryKey val id: String,
    val name: String,
    val sourceLabel: String,             // "Device Folder", "Gallery Pick", "Camera", "Custom Album"
    val sourceTreeUri: String? = null,   // Persisted SAF tree URI (enables incremental folder re-sync)
    val coverPath: String? = null,
    val lastSyncedAt: Long = System.currentTimeMillis(),
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "photos",
    foreignKeys = [
        ForeignKey(
            entity = AlbumEntity::class,
            parentColumns = ["id"],
            childColumns = ["albumId"],
            onDelete = ForeignKey.CASCADE,
        )
    ],
    indices = [
        Index("albumId"),
        Index("capturedAt"),
        Index("contentHash"),
        Index("sourceDocUri"),
    ],
)
data class PhotoEntity(
    @PrimaryKey val id: String,
    val albumId: String,
    val displayName: String,
    val localPath: String,               // Full-res offline copy in filesDir/albums/<albumId>/
    val thumbnailPath: String? = null,   // Fast 480px cached JPEG in filesDir/thumbs/
    val sourceDocUri: String? = null,    // Original SAF / Photo Picker URI for incremental sync
    val contentHash: String = "",        // Lightweight fingerprint to prevent duplicate offline copies
    val mimeType: String = "image/jpeg",
    val fileSizeBytes: Long,
    val width: Int,
    val height: Int,
    val capturedAt: Long,
    val isFavorite: Boolean = false,
    val filterPresetId: String = "builtin_original",
    val filterIntensity: Float = 1f,
    val exposure: Float = 0f,
    val contrast: Float = 0f,
    val saturation: Float = 0f,
    val warmth: Float = 0f,
    val tint: Float = 0f,
    val fade: Float = 0f,
    val vignette: Float = 0f,
) {
    fun toFilterParams(): FilterParams = FilterParams(
        exposure = exposure,
        contrast = contrast,
        saturation = saturation,
        warmth = warmth,
        tint = tint,
        fade = fade,
        vignette = vignette,
    )

    /** Best local file path for small grid/swatch thumbnails (falls back to full copy). */
    val preferredThumbPath: String
        get() = thumbnailPath?.takeIf { it.isNotBlank() } ?: localPath
}

@Entity(tableName = "filter_presets")
data class FilterPresetEntity(
    @PrimaryKey val id: String,
    val name: String,
    val isBuiltIn: Boolean,
    val exposure: Float,
    val contrast: Float,
    val saturation: Float,
    val warmth: Float,
    val tint: Float,
    val fade: Float,
    val vignette: Float,
    val sortOrder: Int = 100,
    val createdAt: Long = System.currentTimeMillis(),
) {
    fun toModel(): FilterPreset = FilterPreset(
        id = id,
        name = name,
        isBuiltIn = isBuiltIn,
        params = FilterParams(
            exposure = exposure,
            contrast = contrast,
            saturation = saturation,
            warmth = warmth,
            tint = tint,
            fade = fade,
            vignette = vignette,
        ),
        sortOrder = sortOrder,
    )

    companion object {
        fun fromModel(preset: FilterPreset): FilterPresetEntity = FilterPresetEntity(
            id = preset.id,
            name = preset.name,
            isBuiltIn = preset.isBuiltIn,
            exposure = preset.params.exposure,
            contrast = preset.params.contrast,
            saturation = preset.params.saturation,
            warmth = preset.params.warmth,
            tint = preset.params.tint,
            fade = preset.params.fade,
            vignette = preset.params.vignette,
            sortOrder = preset.sortOrder,
        )
    }
}

data class AlbumWithStats(
    val id: String,
    val name: String,
    val sourceLabel: String,
    val sourceTreeUri: String?,
    val coverPath: String?,
    val lastSyncedAt: Long,
    val updatedAt: Long,
    val photoCount: Int,
    val totalBytes: Long,
)

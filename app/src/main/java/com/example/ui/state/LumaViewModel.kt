package com.example.ui.state

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.AlbumWithStats
import com.example.data.local.PhotoEntity
import com.example.data.local.PreferencesStore
import com.example.data.repository.ImportProgress
import com.example.data.repository.LumaRepository
import com.example.media.MediaShareHelper
import com.example.model.BuiltInFilters
import com.example.model.FilterParams
import com.example.model.FilterPreset
import com.example.model.ThemeMode
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiEvent {
    data class ShowMessage(val text: String) : UiEvent
    data class LaunchShare(val intent: Intent) : UiEvent
}

sealed interface FeedScope {
    data object All : FeedScope
    data object Favorites : FeedScope
    data class Album(val albumId: String, val albumName: String) : FeedScope
}

enum class AlbumSortOrder(val label: String) {
    RECENT("Recent"),
    NAME("Name"),
    MOST_PHOTOS("Count"),
    LARGEST("Size"),
}

class LumaViewModel(
    private val repository: LumaRepository,
    private val preferences: PreferencesStore,
) : ViewModel() {

    val albums: StateFlow<List<AlbumWithStats>> = repository.albumsWithStats
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val allPhotos: StateFlow<List<PhotoEntity>> = repository.allPhotos
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val filterPresets: StateFlow<List<FilterPreset>> = repository.filterPresets
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BuiltInFilters.ALL)

    val totalOfflineBytes: StateFlow<Long> = repository.totalOfflineBytes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)

    val themeMode: StateFlow<ThemeMode> = preferences.themeMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ThemeMode.SYSTEM)

    val showGestureHint: StateFlow<Boolean> = preferences.showGestureHint
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    val lastCameraFilterId: StateFlow<String> = preferences.lastCameraFilterId
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BuiltInFilters.ORIGINAL.id)

    val lastCameraAlbumId: StateFlow<String?> = preferences.lastCameraAlbumId
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _feedScope = MutableStateFlow<FeedScope>(FeedScope.All)
    val feedScope: StateFlow<FeedScope> = _feedScope.asStateFlow()

    private val _feedStartPhotoId = MutableStateFlow<String?>(null)
    val feedStartPhotoId: StateFlow<String?> = _feedStartPhotoId.asStateFlow()

    private val _isImporting = MutableStateFlow(false)
    val isImporting: StateFlow<Boolean> = _isImporting.asStateFlow()

    private val _importProgress = MutableStateFlow<ImportProgress?>(null)
    val importProgress: StateFlow<ImportProgress?> = _importProgress.asStateFlow()

    private val _isPreparingShare = MutableStateFlow(false)
    val isPreparingShare: StateFlow<Boolean> = _isPreparingShare.asStateFlow()

    private val _isRepairingCache = MutableStateFlow(false)
    val isRepairingCache: StateFlow<Boolean> = _isRepairingCache.asStateFlow()

    private val _shareCacheBytes = MutableStateFlow(0L)
    val shareCacheBytes: StateFlow<Long> = _shareCacheBytes.asStateFlow()

    private val _thumbCacheBytes = MutableStateFlow(0L)
    val thumbCacheBytes: StateFlow<Long> = _thumbCacheBytes.asStateFlow()

    private val _events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<UiEvent> = _events.asSharedFlow()

    init {
        viewModelScope.launch {
            repository.ensureBuiltInPresets()
            _thumbCacheBytes.value = repository.getThumbnailCacheBytes()
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferences.setThemeMode(mode) }
    }

    fun dismissGestureHint() {
        viewModelScope.launch { preferences.dismissGestureHint() }
    }

    fun setFeedScope(scope: FeedScope, startPhotoId: String? = null) {
        _feedScope.value = scope
        _feedStartPhotoId.value = startPhotoId
    }

    fun consumeStartPhotoId() {
        _feedStartPhotoId.value = null
    }

    fun setLastCameraFilter(filterId: String) {
        viewModelScope.launch { preferences.setLastCameraFilterId(filterId) }
    }

    fun setLastCameraAlbum(albumId: String) {
        viewModelScope.launch { preferences.setLastCameraAlbumId(albumId) }
    }

    fun refreshCacheMetrics(context: Context) {
        viewModelScope.launch {
            _shareCacheBytes.value = MediaShareHelper.getShareCacheBytes(context)
            _thumbCacheBytes.value = repository.getThumbnailCacheBytes()
        }
    }

    fun clearShareCache(context: Context, clearedMessage: String) {
        viewModelScope.launch {
            MediaShareHelper.clearShareCache(context)
            _shareCacheBytes.value = 0L
            _events.emit(UiEvent.ShowMessage(clearedMessage))
        }
    }

    fun verifyAndRepairCache(context: Context) {
        if (_isRepairingCache.value) return
        viewModelScope.launch {
            _isRepairingCache.value = true
            try {
                val report = repository.verifyAndRepairCache()
                _thumbCacheBytes.value = repository.getThumbnailCacheBytes()
                _shareCacheBytes.value = MediaShareHelper.getShareCacheBytes(context)
                val summary = if (
                    report.rebuiltThumbs == 0 &&
                    report.removedOrphans == 0 &&
                    report.missingEntries == 0
                ) {
                    "Offline cache is healthy — all files verified"
                } else {
                    "Rebuilt ${report.rebuiltThumbs} thumbnails · cleaned ${report.removedOrphans} orphans (${LumaRepository.formatBytes(report.freedBytes)})"
                }
                _events.emit(UiEvent.ShowMessage(summary))
            } finally {
                _isRepairingCache.value = false
            }
        }
    }

    fun importFolderTree(treeUri: Uri) {
        viewModelScope.launch {
            _isImporting.value = true
            _importProgress.value = null
            try {
                val result = repository.importFolderTree(treeUri) { progress ->
                    _importProgress.value = progress
                }
                _thumbCacheBytes.value = repository.getThumbnailCacheBytes()
                val msg = when {
                    result.importedCount > 0 && result.skippedDuplicates > 0 ->
                        "Imported ${result.importedCount} photos into \"${result.albumName}\" (${result.skippedDuplicates} duplicates skipped)"
                    result.importedCount > 0 ->
                        "Imported ${result.importedCount} photos into \"${result.albumName}\""
                    result.skippedDuplicates > 0 ->
                        "All ${result.skippedDuplicates} photos are already cached offline"
                    result.failedCount > 0 ->
                        "Found ${result.failedCount} images but couldn't read them. Try Allow access to phone albums or Pick from Gallery."
                    else ->
                        "No supported images found in that folder. Try Allow access to phone albums or Pick from Gallery."
                }
                _events.emit(UiEvent.ShowMessage(msg))
            } catch (_: Exception) {
                _events.emit(UiEvent.ShowMessage("Could not import folder. Try selecting another folder."))
            } finally {
                _isImporting.value = false
                _importProgress.value = null
            }
        }
    }

    fun syncLinkedAlbum(albumId: String) {
        if (_isImporting.value) return
        viewModelScope.launch {
            _isImporting.value = true
            _importProgress.value = null
            try {
                val result = repository.syncLinkedAlbum(albumId) { progress ->
                    _importProgress.value = progress
                }
                _thumbCacheBytes.value = repository.getThumbnailCacheBytes()
                val msg = if (result.importedCount > 0) {
                    "Synced ${result.importedCount} new photos into \"${result.albumName}\""
                } else {
                    "\"${result.albumName}\" is up to date offline"
                }
                _events.emit(UiEvent.ShowMessage(msg))
            } catch (_: Exception) {
                _events.emit(UiEvent.ShowMessage("Folder permission expired. Re-import the folder to re-link."))
            } finally {
                _isImporting.value = false
                _importProgress.value = null
            }
        }
    }

    fun syncAllLinkedAlbums() {
        if (_isImporting.value) return
        viewModelScope.launch {
            _isImporting.value = true
            _importProgress.value = null
            try {
                val result = repository.syncAllLinkedAlbums { progress ->
                    _importProgress.value = progress
                }
                _thumbCacheBytes.value = repository.getThumbnailCacheBytes()
                val msg = if (result.importedCount > 0) {
                    "Synced ${result.importedCount} new photos across ${result.albumName}"
                } else {
                    "All linked folders are up to date offline"
                }
                _events.emit(UiEvent.ShowMessage(msg))
            } finally {
                _isImporting.value = false
                _importProgress.value = null
            }
        }
    }

    fun syncDeviceGallery(silentIfNoNew: Boolean = false) {
        if (_isImporting.value) return
        viewModelScope.launch {
            _isImporting.value = true
            _importProgress.value = null
            try {
                val result = repository.syncDeviceMediaStore { progress ->
                    _importProgress.value = progress
                }
                _thumbCacheBytes.value = repository.getThumbnailCacheBytes()
                if (result.importedCount > 0) {
                    _events.emit(
                        UiEvent.ShowMessage("Loaded ${result.importedCount} photos from ${result.albumName}")
                    )
                } else if (!silentIfNoNew) {
                    val emptyMsg = if (result.skippedDuplicates > 0) {
                        "All phone photos are already synced"
                    } else {
                        "No photos found on this device yet. Add photos or take one with Camera."
                    }
                    _events.emit(UiEvent.ShowMessage(emptyMsg))
                }
            } catch (_: Exception) {
                if (!silentIfNoNew) {
                    _events.emit(UiEvent.ShowMessage("Could not read phone gallery"))
                }
            } finally {
                _isImporting.value = false
                _importProgress.value = null
            }
        }
    }

    fun cacheAlbumOffline(albumId: String) {
        if (_isImporting.value) return
        viewModelScope.launch {
            _isImporting.value = true
            _importProgress.value = null
            try {
                val result = repository.cacheAlbumOffline(albumId) { progress ->
                    _importProgress.value = progress
                }
                _thumbCacheBytes.value = repository.getThumbnailCacheBytes()
                val msg = if (result.importedCount > 0) {
                    "Saved ${result.importedCount} photos offline in \"${result.albumName}\""
                } else {
                    "\"${result.albumName}\" is already saved offline"
                }
                _events.emit(UiEvent.ShowMessage(msg))
            } finally {
                _isImporting.value = false
                _importProgress.value = null
            }
        }
    }

    fun importPhotoUris(uris: List<Uri>, targetAlbumId: String?, newAlbumName: String? = null) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _isImporting.value = true
            _importProgress.value = null
            try {
                val result = repository.importPhotoUris(uris, targetAlbumId, newAlbumName) { progress ->
                    _importProgress.value = progress
                }
                _thumbCacheBytes.value = repository.getThumbnailCacheBytes()
                val msg = when {
                    result.importedCount > 0 && result.skippedDuplicates > 0 ->
                        "Imported ${result.importedCount} photos into \"${result.albumName}\" (${result.skippedDuplicates} duplicates skipped)"
                    result.importedCount > 0 ->
                        "Imported ${result.importedCount} photos into \"${result.albumName}\""
                    result.skippedDuplicates > 0 ->
                        "Selected photos are already in \"${result.albumName}\""
                    else -> "No photos could be imported"
                }
                _events.emit(UiEvent.ShowMessage(msg))
            } catch (_: Exception) {
                _events.emit(UiEvent.ShowMessage("Import interrupted. Please try again."))
            } finally {
                _isImporting.value = false
                _importProgress.value = null
            }
        }
    }

    fun createAlbum(name: String, onCreated: ((String) -> Unit)? = null) {
        viewModelScope.launch {
            val album = repository.createAlbum(name)
            _events.emit(UiEvent.ShowMessage("Created album \"${album.name}\""))
            onCreated?.invoke(album.id)
        }
    }

    fun renameAlbum(albumId: String, newName: String) {
        viewModelScope.launch {
            repository.renameAlbum(albumId, newName)
            _events.emit(UiEvent.ShowMessage("Album renamed"))
        }
    }

    fun deleteAlbum(albumId: String) {
        viewModelScope.launch {
            repository.deleteAlbum(albumId)
            _thumbCacheBytes.value = repository.getThumbnailCacheBytes()
            val currentScope = _feedScope.value
            if (currentScope is FeedScope.Album && currentScope.albumId == albumId) {
                _feedScope.value = FeedScope.All
            }
            _events.emit(UiEvent.ShowMessage("Offline album removed"))
        }
    }

    fun deletePhoto(photo: PhotoEntity) {
        viewModelScope.launch {
            repository.deletePhoto(photo)
            _thumbCacheBytes.value = repository.getThumbnailCacheBytes()
            _events.emit(UiEvent.ShowMessage("Photo removed from Luma"))
        }
    }

    fun toggleFavorite(photo: PhotoEntity) {
        viewModelScope.launch { repository.toggleFavorite(photo) }
    }

    fun applyFilterPresetToPhoto(photo: PhotoEntity, preset: FilterPreset, intensity: Float = 1f) {
        viewModelScope.launch {
            repository.applyFilterToPhoto(
                photoId = photo.id,
                presetId = preset.id,
                intensity = intensity,
                params = preset.params,
            )
        }
    }

    fun updatePhotoCustomParams(photoId: String, presetId: String, intensity: Float, params: FilterParams) {
        viewModelScope.launch {
            repository.applyFilterToPhoto(
                photoId = photoId,
                presetId = presetId,
                intensity = intensity,
                params = params,
            )
        }
    }

    fun saveCustomPreset(name: String, params: FilterParams, existingId: String? = null) {
        viewModelScope.launch {
            val saved = repository.saveCustomFilterPreset(name, params, existingId)
            _events.emit(UiEvent.ShowMessage("Saved filter \"${saved.name}\""))
        }
    }

    fun deleteCustomPreset(presetId: String) {
        viewModelScope.launch {
            repository.deleteCustomFilterPreset(presetId)
            _events.emit(UiEvent.ShowMessage("Filter removed"))
        }
    }

    fun saveCameraCapture(bitmap: Bitmap, preset: FilterPreset, targetAlbumId: String?) {
        viewModelScope.launch {
            try {
                val saved = repository.saveCameraCapture(bitmap, preset, targetAlbumId)
                _thumbCacheBytes.value = repository.getThumbnailCacheBytes()
                val albumName = albums.value.firstOrNull { it.id == saved.albumId }?.name ?: "Camera Roll"
                _events.emit(UiEvent.ShowMessage("Saved to \"$albumName\""))
            } catch (_: Exception) {
                _events.emit(UiEvent.ShowMessage("Could not save capture"))
            } finally {
                bitmap.recycle()
            }
        }
    }

    fun sharePhoto(context: Context, photo: PhotoEntity, overrideParams: FilterParams? = null) {
        viewModelScope.launch {
            _isPreparingShare.value = true
            try {
                val intent = MediaShareHelper.prepareShareIntent(context, photo, overrideParams)
                if (intent != null) {
                    _events.emit(UiEvent.LaunchShare(intent))
                } else {
                    _events.emit(UiEvent.ShowMessage("Could not prepare photo for sharing"))
                }
            } finally {
                _isPreparingShare.value = false
            }
        }
    }

    fun exportPhotoToGallery(context: Context, photo: PhotoEntity, overrideParams: FilterParams? = null) {
        viewModelScope.launch {
            _isPreparingShare.value = true
            try {
                val ok = MediaShareHelper.exportToDeviceGallery(context, photo, overrideParams)
                if (ok) {
                    _events.emit(UiEvent.ShowMessage("Saved filtered copy to Pictures/Luma"))
                } else {
                    _events.emit(UiEvent.ShowMessage("Could not save copy (requires Android 10+)"))
                }
            } finally {
                _isPreparingShare.value = false
            }
        }
    }

    class Factory(
        private val repository: LumaRepository,
        private val preferences: PreferencesStore,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return LumaViewModel(repository, preferences) as T
        }
    }
}

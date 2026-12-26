package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "luma_preferences")

class PreferencesStore(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val LAST_FILTER_ID = stringPreferencesKey("last_camera_filter_id")
        val SHOW_GESTURE_HINT = booleanPreferencesKey("show_gesture_hint")
        val LAST_CAMERA_ALBUM_ID = stringPreferencesKey("last_camera_album_id")
    }

    val themeMode: Flow<ThemeMode> = context.dataStore.data.map { prefs ->
        ThemeMode.fromKey(prefs[Keys.THEME_MODE])
    }

    val showGestureHint: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.SHOW_GESTURE_HINT] ?: true
    }

    val lastCameraFilterId: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[Keys.LAST_FILTER_ID] ?: "builtin_original"
    }

    val lastCameraAlbumId: Flow<String?> = context.dataStore.data.map { prefs ->
        prefs[Keys.LAST_CAMERA_ALBUM_ID]
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.key }
    }

    suspend fun dismissGestureHint() {
        context.dataStore.edit { it[Keys.SHOW_GESTURE_HINT] = false }
    }

    suspend fun setLastCameraFilterId(filterId: String) {
        context.dataStore.edit { it[Keys.LAST_FILTER_ID] = filterId }
    }

    suspend fun setLastCameraAlbumId(albumId: String) {
        context.dataStore.edit { it[Keys.LAST_CAMERA_ALBUM_ID] = albumId }
    }
}

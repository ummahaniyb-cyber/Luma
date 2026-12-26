package com.example

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.data.local.LumaDatabase
import com.example.data.local.PreferencesStore
import com.example.data.repository.LumaRepository
import java.io.File

class AppContainer(application: Application) {
    private val database: LumaDatabase = LumaDatabase.getInstance(application)
    val repository: LumaRepository = LumaRepository(application, database.lumaDao())
    val preferences: PreferencesStore = PreferencesStore(application)
}

class LumaApplication : Application(), ImageLoaderFactory {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(cacheDir, "luma_image_cache"))
                    .maxSizeBytes(120L * 1024L * 1024L)
                    .build()
            }
            .respectCacheHeaders(false)
            .crossfade(160)
            .build()
    }
}

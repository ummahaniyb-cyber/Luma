package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.model.BuiltInFilters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [AlbumEntity::class, PhotoEntity::class, FilterPresetEntity::class],
    version = 2,
    exportSchema = false,
)
abstract class LumaDatabase : RoomDatabase() {
    abstract fun lumaDao(): LumaDao

    companion object {
        @Volatile
        private var INSTANCE: LumaDatabase? = null

        fun getInstance(context: Context): LumaDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context.applicationContext).also { INSTANCE = it }
            }
        }

        private fun buildDatabase(context: Context): LumaDatabase {
            return Room.databaseBuilder(context, LumaDatabase::class.java, "luma_offline.db")
                .addCallback(
                    object : Callback() {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            super.onCreate(db)
                            CoroutineScope(Dispatchers.IO).launch {
                                val dao = getInstance(context).lumaDao()
                                dao.insertPresetsIgnore(
                                    BuiltInFilters.ALL.map(FilterPresetEntity::fromModel)
                                )
                            }
                        }
                    }
                )
                .fallbackToDestructiveMigration(true)
                .build()
        }
    }
}

package com.kimo.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ProjectEntity::class,
        ModelRegistryEntity::class,
        AiCacheEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class KimoDatabase : RoomDatabase() {
    abstract fun projectDao(): ProjectDao
    abstract fun modelRegistryDao(): ModelRegistryDao
    abstract fun aiCacheDao(): AiCacheDao

    companion object {
        @Volatile
        private var INSTANCE: KimoDatabase? = null

        fun getInstance(context: Context): KimoDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    KimoDatabase::class.java,
                    "kimo_editor.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

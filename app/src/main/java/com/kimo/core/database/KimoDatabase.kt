package com.kimo.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ProjectEntity::class,
        ModelRegistryEntity::class,
        AiCacheEntity::class,
        ClipSessionEntity::class,
        MediaAssetEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class KimoDatabase : RoomDatabase() {
    abstract fun projectDao(): ProjectDao
    abstract fun modelRegistryDao(): ModelRegistryDao
    abstract fun aiCacheDao(): AiCacheDao
    abstract fun clipSessionDao(): ClipSessionDao
    abstract fun mediaAssetDao(): MediaAssetDao

    companion object {
        @Volatile
        private var INSTANCE: KimoDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `clip_sessions` (
                        `id` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `assetIdsJson` TEXT NOT NULL,
                        `stage` TEXT NOT NULL,
                        `progress` REAL NOT NULL,
                        `isRunning` INTEGER NOT NULL,
                        `completedAssetIdsJson` TEXT NOT NULL,
                        `errorMessage` TEXT,
                        `createdAtMs` INTEGER NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `media_assets` (
                        `id` TEXT NOT NULL,
                        `sessionId` TEXT NOT NULL,
                        `uri` TEXT NOT NULL,
                        `displayName` TEXT NOT NULL,
                        `mimeType` TEXT NOT NULL,
                        `mediaKind` TEXT NOT NULL,
                        `fileSize` INTEGER NOT NULL,
                        `durationMs` INTEGER NOT NULL,
                        `width` INTEGER NOT NULL,
                        `height` INTEGER NOT NULL,
                        `frameRate` REAL NOT NULL,
                        `videoCodec` TEXT,
                        `audioCodec` TEXT,
                        `audioAvailable` INTEGER NOT NULL,
                        `importTimestamp` INTEGER NOT NULL,
                        `analysisStatus` TEXT NOT NULL,
                        `thumbnailReference` TEXT,
                        `checksum` TEXT NOT NULL,
                        `rotationDegrees` INTEGER NOT NULL,
                        `bitrateBps` INTEGER NOT NULL,
                        `isVariableFrameRate` INTEGER NOT NULL,
                        `orderIndex` INTEGER NOT NULL,
                        `failureReason` TEXT,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_media_assets_sessionId` ON `media_assets` (`sessionId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_media_assets_checksum` ON `media_assets` (`checksum`)")
            }
        }

        fun getInstance(context: Context): KimoDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    KimoDatabase::class.java,
                    "kimo_editor.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

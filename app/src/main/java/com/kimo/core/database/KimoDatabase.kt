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
        MediaAssetEntity::class,
        AnalysisBundleEntity::class,
        ClipCandidateEntity::class,
        EditPlanEntity::class,
        ExportHistoryEntity::class,
        AnalysisCheckpointEntity::class,
        TeleprompterScriptEntity::class,
        CameraRecordingEntity::class,
        StoryboardSceneEntity::class,
        CreatorIdeaEntity::class
    ],
    version = 7,
    exportSchema = false
)
abstract class KimoDatabase : RoomDatabase() {
    abstract fun projectDao(): ProjectDao
    abstract fun modelRegistryDao(): ModelRegistryDao
    abstract fun aiCacheDao(): AiCacheDao
    abstract fun clipSessionDao(): ClipSessionDao
    abstract fun mediaAssetDao(): MediaAssetDao
    abstract fun analysisBundleDao(): AnalysisBundleDao
    abstract fun clipCandidateDao(): ClipCandidateDao
    abstract fun editPlanDao(): EditPlanDao
    abstract fun exportHistoryDao(): ExportHistoryDao
    abstract fun analysisCheckpointDao(): AnalysisCheckpointDao
    abstract fun teleprompterScriptDao(): TeleprompterScriptDao
    abstract fun cameraRecordingDao(): CameraRecordingDao
    abstract fun storyboardSceneDao(): StoryboardSceneDao
    abstract fun creatorIdeaDao(): CreatorIdeaDao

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

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `analysis_bundles` (
                        `assetId` TEXT NOT NULL,
                        `sessionId` TEXT NOT NULL,
                        `bundleJson` TEXT NOT NULL,
                        `detailedModeUsed` INTEGER NOT NULL,
                        `analyzedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`assetId`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_analysis_bundles_sessionId` ON `analysis_bundles` (`sessionId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `clip_candidates` (
                        `id` TEXT NOT NULL,
                        `sessionId` TEXT NOT NULL,
                        `sourceAssetId` TEXT NOT NULL,
                        `startTimeMs` INTEGER NOT NULL,
                        `endTimeMs` INTEGER NOT NULL,
                        `overallScore` REAL NOT NULL,
                        `candidateJson` TEXT NOT NULL,
                        `scoreJson` TEXT NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_clip_candidates_sessionId` ON `clip_candidates` (`sessionId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_clip_candidates_sourceAssetId` ON `clip_candidates` (`sourceAssetId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `edit_plans` (
                        `id` TEXT NOT NULL,
                        `sessionId` TEXT NOT NULL,
                        `planJson` TEXT NOT NULL,
                        `createdAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_edit_plans_sessionId` ON `edit_plans` (`sessionId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `export_history` (
                        `id` TEXT NOT NULL,
                        `projectId` TEXT NOT NULL,
                        `projectName` TEXT NOT NULL,
                        `outputUri` TEXT,
                        `resolutionLabel` TEXT NOT NULL,
                        `durationMs` INTEGER NOT NULL,
                        `succeeded` INTEGER NOT NULL,
                        `errorMessage` TEXT,
                        `exportedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `analysis_checkpoints` (
                        `sessionId` TEXT NOT NULL,
                        `assetId` TEXT NOT NULL,
                        `lastCompletedStage` TEXT NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`sessionId`, `assetId`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE projects ADD COLUMN exportThumbnailPath TEXT")
                db.execSQL("ALTER TABLE projects ADD COLUMN isFavorite INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE projects ADD COLUMN status TEXT NOT NULL DEFAULT 'DRAFT'")
                db.execSQL("ALTER TABLE projects ADD COLUMN frameRate INTEGER NOT NULL DEFAULT 30")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `teleprompter_scripts` (
                        `id` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `body` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `isFavorite` INTEGER NOT NULL,
                        `lastScrollOffsetPx` REAL NOT NULL,
                        `wordCount` Int NOT NULL,
                        `createdAtMs` INTEGER NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent().replace("Int NOT NULL", "INTEGER NOT NULL")
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `camera_recordings` (
                        `id` TEXT NOT NULL,
                        `projectId` TEXT,
                        `filePath` TEXT NOT NULL,
                        `rawAudioPath` TEXT,
                        `thumbnailPath` TEXT,
                        `durationMs` INTEGER NOT NULL,
                        `width` INTEGER NOT NULL,
                        `height` INTEGER NOT NULL,
                        `fps` INTEGER NOT NULL,
                        `speedMultiplier` REAL NOT NULL,
                        `filterId` TEXT,
                        `hasGreenScreen` INTEGER NOT NULL,
                        `musicTitle` TEXT,
                        `musicPath` TEXT,
                        `fileSizeBytes` INTEGER NOT NULL,
                        `lensFacing` TEXT NOT NULL,
                        `createdAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_camera_recordings_projectId` ON `camera_recordings` (`projectId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_camera_recordings_createdAtMs` ON `camera_recordings` (`createdAtMs`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `storyboard_scenes` (
                        `id` TEXT NOT NULL,
                        `projectId` TEXT,
                        `orderIndex` INTEGER NOT NULL,
                        `title` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `scriptText` TEXT NOT NULL,
                        `recordingInstructions` TEXT NOT NULL,
                        `targetDurationSec` INTEGER NOT NULL,
                        `isCompleted` INTEGER NOT NULL,
                        `recordedClipId` TEXT,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_storyboard_scenes_projectId` ON `storyboard_scenes` (`projectId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_storyboard_scenes_orderIndex` ON `storyboard_scenes` (`orderIndex`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `creator_ideas` (
                        `id` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `body` TEXT NOT NULL,
                        `kind` TEXT NOT NULL,
                        `isFavorite` INTEGER NOT NULL,
                        `linkedAssetPath` TEXT,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE creator_ideas ADD COLUMN stickyColorHex INTEGER NOT NULL DEFAULT ${0xFFC5B9FFL}")
                db.execSQL("ALTER TABLE creator_ideas ADD COLUMN collectionName TEXT NOT NULL DEFAULT 'General'")
                db.execSQL("ALTER TABLE creator_ideas ADD COLUMN stickyOverlayNote TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE creator_ideas ADD COLUMN isPinned INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE projects ADD COLUMN folderName TEXT NOT NULL DEFAULT ''")
            }
        }

        fun getInstance(context: Context): KimoDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    KimoDatabase::class.java,
                    "kimo_editor.db"
                )
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                        MIGRATION_6_7
                    )
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

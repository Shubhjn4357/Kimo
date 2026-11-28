package com.kimo.application

import android.content.Context
import com.kimo.core.ai.FirebaseGeminiMediaAnalyzer
import com.kimo.core.ai.HybridMediaAnalyzer
import com.kimo.core.ai.LocalMediaAnalyzer
import com.kimo.core.ai.ModelDownloadManager
import com.kimo.core.asr.FirebaseGeminiSubtitleTranscriber
import com.kimo.core.asr.HybridAsrEngine
import com.kimo.core.asr.LocalShrutiAsrEngine
import com.kimo.core.audio.OfflineTtsVoiceoverEngine
import com.kimo.core.database.KimoDatabase
import com.kimo.core.database.SettingsRepository
import com.kimo.core.export.BasicMediaExporter
import com.kimo.core.media.MediaImportEngine
import com.kimo.core.storage.BrandKitRepository
import com.kimo.core.storage.ModelRegistryRepository
import com.kimo.core.storage.ProjectRepository
import com.kimo.core.translation.FirebaseGeminiSubtitleTranslator
import com.kimo.core.translation.HybridSubtitleTranslationEngine
import com.kimo.core.translation.LocalOfflineSubtitleTranslator

class KimoContainer(context: Context) {
    private val appContext = context.applicationContext
    val database: KimoDatabase by lazy { KimoDatabase.getInstance(appContext) }
    val settingsRepository: SettingsRepository by lazy { SettingsRepository(appContext) }
    val projectRepository: ProjectRepository by lazy {
        ProjectRepository(appContext, database.projectDao())
    }
    val modelRegistryRepository: ModelRegistryRepository by lazy {
        ModelRegistryRepository(database.modelRegistryDao())
    }
    val brandKitRepository: BrandKitRepository by lazy {
        BrandKitRepository(appContext)
    }
    val mediaImportEngine: MediaImportEngine by lazy {
        MediaImportEngine(appContext)
    }
    val basicMediaExporter: BasicMediaExporter by lazy {
        BasicMediaExporter(appContext)
    }
    val modelDownloadManager: ModelDownloadManager by lazy {
        ModelDownloadManager(appContext, database.modelRegistryDao())
    }
    val localMediaAnalyzer: LocalMediaAnalyzer by lazy {
        LocalMediaAnalyzer(appContext, database.aiCacheDao())
    }
    val firebaseGeminiMediaAnalyzer: FirebaseGeminiMediaAnalyzer by lazy {
        FirebaseGeminiMediaAnalyzer(appContext)
    }
    val hybridMediaAnalyzer: HybridMediaAnalyzer by lazy {
        HybridMediaAnalyzer(
            localMediaAnalyzer = localMediaAnalyzer,
            cloudGeminiAnalyzer = firebaseGeminiMediaAnalyzer
        )
    }
    val localShrutiAsrEngine: LocalShrutiAsrEngine by lazy {
        LocalShrutiAsrEngine(appContext, database.aiCacheDao())
    }
    val firebaseGeminiSubtitleTranscriber: FirebaseGeminiSubtitleTranscriber by lazy {
        FirebaseGeminiSubtitleTranscriber(appContext)
    }
    val hybridAsrEngine: HybridAsrEngine by lazy {
        HybridAsrEngine(
            context = appContext,
            localAsrEngine = localShrutiAsrEngine,
            cloudTranscriber = firebaseGeminiSubtitleTranscriber
        )
    }
    val localOfflineSubtitleTranslator: LocalOfflineSubtitleTranslator by lazy {
        LocalOfflineSubtitleTranslator(database.aiCacheDao())
    }
    val firebaseGeminiSubtitleTranslator: FirebaseGeminiSubtitleTranslator by lazy {
        FirebaseGeminiSubtitleTranslator(appContext)
    }
    val hybridSubtitleTranslationEngine: HybridSubtitleTranslationEngine by lazy {
        HybridSubtitleTranslationEngine(
            localTranslator = localOfflineSubtitleTranslator,
            cloudTranslator = firebaseGeminiSubtitleTranslator
        )
    }
    val offlineTtsVoiceoverEngine: OfflineTtsVoiceoverEngine by lazy {
        OfflineTtsVoiceoverEngine(appContext)
    }
}

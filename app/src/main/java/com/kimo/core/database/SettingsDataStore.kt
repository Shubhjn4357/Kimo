package com.kimo.core.database

import android.content.Context
import android.os.Build
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.kimo.core.model.AspectRatioPreset
import com.kimo.core.model.ExportResolution
import com.kimo.core.model.NoiseCleanPreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "kimo_settings",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

enum class ThemeMode(val label: String) {
    DARK("Dark"),
    LIGHT("Light"),
    SYSTEM("Auto")
}

enum class AccentPalette(val label: String) {
    ICE_MINT("Ice Cyan"),
    LAVENDER_SKY("Lavender"),
    PRO_AMBER("Studio Amber")
}

private val defaultDynamicColorSupported: Boolean
    get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

data class AppSettings(
    val onboardingCompleted: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColorEnabled: Boolean = defaultDynamicColorSupported,
    val accentPalette: AccentPalette = AccentPalette.ICE_MINT,
    val customAccentArgb: Long? = null,
    val defaultAspectRatio: AspectRatioPreset = AspectRatioPreset.PORTRAIT_9_16,
    val defaultResolution: ExportResolution = ExportResolution.FHD_1080P,
    val defaultFps: Int = 30,
    val defaultNoiseCleanEnabled: Boolean = true,
    val defaultNoiseCleanPreset: NoiseCleanPreset = NoiseCleanPreset.STUDIO_SPEECH,
    val timelineSnapEnabled: Boolean = true,
    val timelineHeightFraction: Float = 0.46f,
    val hapticsEnabled: Boolean = true,
    val reducedMotion: Boolean = false,
    val wifiOnlyDownloads: Boolean = true,
    val inferenceThreads: Int = 2,
    val cacheLimitMb: Int = 512,
    val cameraSoundsEnabled: Boolean = true,
    val cameraZoomSoundEnabled: Boolean = true,
    val cameraShutterSoundEnabled: Boolean = true,
    val cameraRecordSoundEnabled: Boolean = true,
    val cameraCountdownSoundEnabled: Boolean = true,
    val optimizeForFasterEditing: Boolean = true,
    val autoSaveExportsToGallery: Boolean = false,
    val showTimelineWaveforms: Boolean = true,
    val previewFrameRateCap: Int = 60,
    // Strictly null by default: nothing auto-defaults to Whisper or any single Vision model.
    val selectedAsrModelId: String? = null,
    val selectedVisionModelId: String? = null,
    val simpleStudioMode: Boolean = false,
    val studioCoachmarkCompleted: Boolean = false
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val ACCENT_PALETTE = stringPreferencesKey("accent_palette")
        val CUSTOM_ACCENT_ARGB = longPreferencesKey("custom_accent_argb")
        val DEFAULT_ASPECT = stringPreferencesKey("default_aspect")
        val DEFAULT_RESOLUTION = stringPreferencesKey("default_resolution")
        val DEFAULT_FPS = intPreferencesKey("default_fps")
        val NOISE_CLEAN_DEFAULT = booleanPreferencesKey("noise_clean_default")
        val NOISE_CLEAN_PRESET = stringPreferencesKey("noise_clean_preset")
        val TIMELINE_SNAP = booleanPreferencesKey("timeline_snap")
        val TIMELINE_HEIGHT_FRACTION = floatPreferencesKey("timeline_height_fraction")
        val HAPTICS = booleanPreferencesKey("haptics")
        val REDUCED_MOTION = booleanPreferencesKey("reduced_motion")
        val WIFI_ONLY = booleanPreferencesKey("wifi_only")
        val INFERENCE_THREADS = intPreferencesKey("inference_threads")
        val CACHE_LIMIT_MB = intPreferencesKey("cache_limit_mb")
        val CAMERA_SOUNDS_ENABLED = booleanPreferencesKey("camera_sounds_enabled")
        val CAMERA_ZOOM_SOUND_ENABLED = booleanPreferencesKey("camera_zoom_sound_enabled")
        val CAMERA_SHUTTER_SOUND_ENABLED = booleanPreferencesKey("camera_shutter_sound_enabled")
        val CAMERA_RECORD_SOUND_ENABLED = booleanPreferencesKey("camera_record_sound_enabled")
        val CAMERA_COUNTDOWN_SOUND_ENABLED = booleanPreferencesKey("camera_countdown_sound_enabled")
        val OPTIMIZE_FOR_FASTER_EDITING = booleanPreferencesKey("optimize_for_faster_editing")
        val AUTO_SAVE_EXPORTS_TO_GALLERY = booleanPreferencesKey("auto_save_exports_to_gallery")
        val SHOW_TIMELINE_WAVEFORMS = booleanPreferencesKey("show_timeline_waveforms")
        val PREVIEW_FRAME_RATE_CAP = intPreferencesKey("preview_frame_rate_cap")
        val SELECTED_ASR_MODEL_ID = stringPreferencesKey("selected_asr_model_id")
        val SELECTED_VISION_MODEL_ID = stringPreferencesKey("selected_vision_model_id")
        val SIMPLE_STUDIO_MODE = booleanPreferencesKey("simple_studio_mode")
        val STUDIO_COACHMARK_COMPLETED = booleanPreferencesKey("studio_coachmark_completed")
    }

    val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data
        .catch { emit(emptyPreferences()) }
        .map { prefs ->
        AppSettings(
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM,
            dynamicColorEnabled = prefs[Keys.DYNAMIC_COLOR] ?: defaultDynamicColorSupported,
            accentPalette = prefs[Keys.ACCENT_PALETTE]?.let { runCatching { AccentPalette.valueOf(it) }.getOrNull() } ?: AccentPalette.ICE_MINT,
            customAccentArgb = prefs[Keys.CUSTOM_ACCENT_ARGB],
            defaultAspectRatio = prefs[Keys.DEFAULT_ASPECT]?.let { runCatching { AspectRatioPreset.valueOf(it) }.getOrNull() } ?: AspectRatioPreset.PORTRAIT_9_16,
            defaultResolution = prefs[Keys.DEFAULT_RESOLUTION]?.let { runCatching { ExportResolution.valueOf(it) }.getOrNull() } ?: ExportResolution.FHD_1080P,
            defaultFps = prefs[Keys.DEFAULT_FPS] ?: 30,
            defaultNoiseCleanEnabled = prefs[Keys.NOISE_CLEAN_DEFAULT] ?: true,
            defaultNoiseCleanPreset = prefs[Keys.NOISE_CLEAN_PRESET]?.let { runCatching { NoiseCleanPreset.valueOf(it) }.getOrNull() } ?: NoiseCleanPreset.STUDIO_SPEECH,
            timelineSnapEnabled = prefs[Keys.TIMELINE_SNAP] ?: true,
            timelineHeightFraction = (prefs[Keys.TIMELINE_HEIGHT_FRACTION] ?: 0.46f).coerceIn(0f, 0.70f),
            hapticsEnabled = prefs[Keys.HAPTICS] ?: true,
            reducedMotion = prefs[Keys.REDUCED_MOTION] ?: false,
            wifiOnlyDownloads = prefs[Keys.WIFI_ONLY] ?: true,
            inferenceThreads = (prefs[Keys.INFERENCE_THREADS] ?: 2).coerceIn(1, 4),
            cacheLimitMb = (prefs[Keys.CACHE_LIMIT_MB] ?: 512).coerceIn(128, 4096),
            cameraSoundsEnabled = prefs[Keys.CAMERA_SOUNDS_ENABLED] ?: true,
            cameraZoomSoundEnabled = prefs[Keys.CAMERA_ZOOM_SOUND_ENABLED] ?: true,
            cameraShutterSoundEnabled = prefs[Keys.CAMERA_SHUTTER_SOUND_ENABLED] ?: true,
            cameraRecordSoundEnabled = prefs[Keys.CAMERA_RECORD_SOUND_ENABLED] ?: true,
            cameraCountdownSoundEnabled = prefs[Keys.CAMERA_COUNTDOWN_SOUND_ENABLED] ?: true,
            optimizeForFasterEditing = prefs[Keys.OPTIMIZE_FOR_FASTER_EDITING] ?: true,
            autoSaveExportsToGallery = prefs[Keys.AUTO_SAVE_EXPORTS_TO_GALLERY] ?: false,
            showTimelineWaveforms = prefs[Keys.SHOW_TIMELINE_WAVEFORMS] ?: true,
            previewFrameRateCap = (prefs[Keys.PREVIEW_FRAME_RATE_CAP] ?: 60).let { if (it <= 30) 30 else 60 },
            selectedAsrModelId = prefs[Keys.SELECTED_ASR_MODEL_ID]?.takeIf { it.isNotBlank() },
            selectedVisionModelId = prefs[Keys.SELECTED_VISION_MODEL_ID]?.takeIf { it.isNotBlank() },
            simpleStudioMode = prefs[Keys.SIMPLE_STUDIO_MODE] ?: false,
            studioCoachmarkCompleted = prefs[Keys.STUDIO_COACHMARK_COMPLETED] ?: false
        )
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.settingsDataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.settingsDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDynamicColorEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun setAccentPalette(palette: AccentPalette) {
        context.settingsDataStore.edit {
            it[Keys.ACCENT_PALETTE] = palette.name
            it.remove(Keys.CUSTOM_ACCENT_ARGB)
        }
    }

    suspend fun setCustomAccentArgb(argb: Long?) {
        context.settingsDataStore.edit {
            if (argb == null) {
                it.remove(Keys.CUSTOM_ACCENT_ARGB)
            } else {
                it[Keys.CUSTOM_ACCENT_ARGB] = argb
            }
        }
    }

    suspend fun setDefaultAspectRatio(aspect: AspectRatioPreset) {
        context.settingsDataStore.edit { it[Keys.DEFAULT_ASPECT] = aspect.name }
    }

    suspend fun setDefaultResolution(resolution: ExportResolution) {
        context.settingsDataStore.edit { it[Keys.DEFAULT_RESOLUTION] = resolution.name }
    }

    suspend fun setDefaultFps(fps: Int) {
        context.settingsDataStore.edit { it[Keys.DEFAULT_FPS] = fps }
    }

    suspend fun setDefaultNoiseCleanEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.NOISE_CLEAN_DEFAULT] = enabled }
    }

    suspend fun setDefaultNoiseCleanPreset(preset: NoiseCleanPreset) {
        context.settingsDataStore.edit { it[Keys.NOISE_CLEAN_PRESET] = preset.name }
    }

    suspend fun setTimelineSnapEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.TIMELINE_SNAP] = enabled }
    }

    suspend fun setTimelineHeightFraction(fraction: Float) {
        context.settingsDataStore.edit {
            it[Keys.TIMELINE_HEIGHT_FRACTION] = fraction.coerceIn(0f, 0.70f)
        }
    }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.HAPTICS] = enabled }
    }

    suspend fun setReducedMotion(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.REDUCED_MOTION] = enabled }
    }

    suspend fun setWifiOnlyDownloads(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.WIFI_ONLY] = enabled }
    }

    suspend fun setInferenceThreads(threads: Int) {
        context.settingsDataStore.edit { it[Keys.INFERENCE_THREADS] = threads.coerceIn(1, 4) }
    }

    suspend fun setCacheLimitMb(limitMb: Int) {
        context.settingsDataStore.edit { it[Keys.CACHE_LIMIT_MB] = limitMb.coerceIn(128, 4096) }
    }

    suspend fun setCameraSoundsEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.CAMERA_SOUNDS_ENABLED] = enabled }
    }

    suspend fun setCameraZoomSoundEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.CAMERA_ZOOM_SOUND_ENABLED] = enabled }
    }

    suspend fun setCameraShutterSoundEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.CAMERA_SHUTTER_SOUND_ENABLED] = enabled }
    }

    suspend fun setCameraRecordSoundEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.CAMERA_RECORD_SOUND_ENABLED] = enabled }
    }

    suspend fun setCameraCountdownSoundEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.CAMERA_COUNTDOWN_SOUND_ENABLED] = enabled }
    }

    suspend fun setOptimizeForFasterEditing(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.OPTIMIZE_FOR_FASTER_EDITING] = enabled }
    }

    suspend fun setAutoSaveExportsToGallery(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.AUTO_SAVE_EXPORTS_TO_GALLERY] = enabled }
    }

    suspend fun setShowTimelineWaveforms(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.SHOW_TIMELINE_WAVEFORMS] = enabled }
    }

    suspend fun setPreviewFrameRateCap(fps: Int) {
        context.settingsDataStore.edit { it[Keys.PREVIEW_FRAME_RATE_CAP] = if (fps <= 30) 30 else 60 }
    }

    suspend fun setSelectedAsrModelId(modelId: String?) {
        context.settingsDataStore.edit {
            if (modelId.isNullOrBlank()) {
                it.remove(Keys.SELECTED_ASR_MODEL_ID)
            } else {
                it[Keys.SELECTED_ASR_MODEL_ID] = modelId
            }
        }
    }

    suspend fun setSelectedVisionModelId(modelId: String?) {
        context.settingsDataStore.edit {
            if (modelId.isNullOrBlank()) {
                it.remove(Keys.SELECTED_VISION_MODEL_ID)
            } else {
                it[Keys.SELECTED_VISION_MODEL_ID] = modelId
            }
        }
    }

    suspend fun setSimpleStudioMode(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.SIMPLE_STUDIO_MODE] = enabled }
    }

    suspend fun setStudioCoachmarkCompleted(completed: Boolean) {
        context.settingsDataStore.edit { it[Keys.STUDIO_COACHMARK_COMPLETED] = completed }
    }
}

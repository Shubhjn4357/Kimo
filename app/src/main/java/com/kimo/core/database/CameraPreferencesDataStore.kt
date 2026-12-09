package com.kimo.core.database

import android.content.Context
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
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.kimo.core.model.AspectRatioPreset
import com.kimo.feature.camera.domain.model.AnamorphicDeSqueeze
import com.kimo.feature.camera.domain.model.CameraColorMode
import com.kimo.feature.camera.domain.model.CameraMicSource
import com.kimo.feature.camera.domain.model.CameraQualityConfig
import com.kimo.feature.camera.domain.model.CameraResolution
import com.kimo.feature.camera.domain.model.CinemaFrameGuide
import com.kimo.feature.camera.domain.model.ProPresetSlot
import com.kimo.feature.camera.domain.model.SavedFramePreset
import com.kimo.feature.camera.domain.model.SavedProPreset
import com.kimo.feature.camera.domain.model.TeleprompterConfig
import com.kimo.feature.camera.domain.model.TeleprompterScrollDirection
import com.kimo.feature.camera.domain.model.TeleprompterTextAlign
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.cameraPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "kimo_camera_studio_prefs",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

data class PersistedCameraStudioPrefs(
    val quality: CameraQualityConfig = CameraQualityConfig(),
    val teleprompter: TeleprompterConfig = TeleprompterConfig(),
    val favoriteFilterIds: Set<String> = emptySet(),
    val favoriteTemplateIds: Set<String> = emptySet(),
    val lastActiveScriptId: String? = null,
    val savedProPresets: Map<ProPresetSlot, SavedProPreset> = emptyMap(),
    val savedFramePresets: List<SavedFramePreset> = emptyList()
)

class CameraPreferencesDataStore(context: Context) {
    private val dataStore = context.applicationContext.cameraPrefsDataStore

    private object Keys {
        val RESOLUTION = stringPreferencesKey("cam_resolution")
        val FPS = intPreferencesKey("cam_fps")
        val COLOR_MODE = stringPreferencesKey("cam_color_mode")
        val STABILIZATION = booleanPreferencesKey("cam_stabilization")
        val HORIZONTAL_LOCK = booleanPreferencesKey("cam_horizontal_lock")
        val GRID = booleanPreferencesKey("cam_grid")
        val LEVEL = booleanPreferencesKey("cam_level")
        val RECORD_AUDIO = booleanPreferencesKey("cam_record_audio")
        val MIC_SOURCE = stringPreferencesKey("cam_mic_source")
        val ASPECT_RATIO = stringPreferencesKey("cam_aspect_ratio")
        val MAX_DURATION_SEC = intPreferencesKey("cam_max_duration_sec")
        val SAVE_GALLERY_COPY = booleanPreferencesKey("cam_save_gallery_copy")
        val ULTRA_HDR_ENABLED = booleanPreferencesKey("cam_ultra_hdr_enabled")
        val RAW_CAPTURE_ENABLED = booleanPreferencesKey("cam_raw_capture_enabled")
        val BURST_LOW_LIGHT_STACK = booleanPreferencesKey("cam_burst_low_light_stack")
        val ANAMORPHIC_DESQUEEZE = stringPreferencesKey("cam_anamorphic_desqueeze")
        val CINEMA_FRAME_GUIDE = stringPreferencesKey("cam_cinema_frame_guide")
        val AUDIO_METER_ENABLED = booleanPreferencesKey("cam_audio_meter_enabled")
        val VOICE_ISOLATION_ENABLED = booleanPreferencesKey("cam_voice_isolation_enabled")

        val TP_SPEED = floatPreferencesKey("tp_speed")
        val TP_FONT_SP = floatPreferencesKey("tp_font_sp")
        val TP_ALIGN = stringPreferencesKey("tp_align")
        val TP_COLOR = longPreferencesKey("tp_text_color")
        val TP_BG_OPACITY = floatPreferencesKey("tp_bg_opacity")
        val TP_POS_Y = floatPreferencesKey("tp_pos_y")
        val TP_OFFSET_X = floatPreferencesKey("tp_offset_x")
        val TP_LINE_SPACE = floatPreferencesKey("tp_line_spacing")
        val TP_WIDTH = floatPreferencesKey("tp_width")
        val TP_HEIGHT_DP = floatPreferencesKey("tp_height_dp")
        val TP_DIRECTION = stringPreferencesKey("tp_direction")
        val TP_MIRROR = booleanPreferencesKey("tp_mirror")
        val TP_COUNTDOWN = intPreferencesKey("tp_countdown")
        val TP_AUTO_SCROLL = booleanPreferencesKey("tp_auto_scroll")
        val TP_VOICE_FOLLOW = booleanPreferencesKey("tp_voice_follow")
        val TP_HIGHLIGHT = booleanPreferencesKey("tp_highlight")

        val FAV_FILTERS = stringSetPreferencesKey("fav_filter_ids")
        val FAV_TEMPLATES = stringSetPreferencesKey("fav_template_ids")
        val LAST_SCRIPT_ID = stringPreferencesKey("last_script_id")
        val PRO_PRESETS_JSON = stringPreferencesKey("pro_presets_json")
        val FRAME_PRESETS_JSON = stringPreferencesKey("frame_presets_json")
    }

    private val proPresetJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    val prefsFlow: Flow<PersistedCameraStudioPrefs> = dataStore.data
        .catch { emit(emptyPreferences()) }
        .map { p ->
        val resolution = p[Keys.RESOLUTION]?.let { raw ->
            CameraResolution.entries.firstOrNull { it.name == raw }
        } ?: CameraResolution.FHD_1080P
        val colorMode = p[Keys.COLOR_MODE]?.let { raw ->
            CameraColorMode.entries.firstOrNull { it.name == raw }
        } ?: CameraColorMode.SDR
        val micSource = p[Keys.MIC_SOURCE]?.let { raw ->
            CameraMicSource.entries.firstOrNull { it.name == raw }
        } ?: CameraMicSource.UNPROCESSED
        val aspect = p[Keys.ASPECT_RATIO]?.let { raw ->
            AspectRatioPreset.entries.firstOrNull { it.name == raw }
        } ?: AspectRatioPreset.PORTRAIT_9_16
        val align = p[Keys.TP_ALIGN]?.let { raw ->
            TeleprompterTextAlign.entries.firstOrNull { it.name == raw }
        } ?: TeleprompterTextAlign.LEFT
        val direction = p[Keys.TP_DIRECTION]?.let { raw ->
            TeleprompterScrollDirection.entries.firstOrNull { it.name == raw }
        } ?: TeleprompterScrollDirection.UP

        val anamorphic = p[Keys.ANAMORPHIC_DESQUEEZE]?.let { raw ->
            AnamorphicDeSqueeze.entries.firstOrNull { it.name == raw }
        } ?: AnamorphicDeSqueeze.OFF
        val frameGuide = p[Keys.CINEMA_FRAME_GUIDE]?.let { raw ->
            CinemaFrameGuide.entries.firstOrNull { it.name == raw }
        } ?: CinemaFrameGuide.OFF

        PersistedCameraStudioPrefs(
            quality = CameraQualityConfig(
                resolution = resolution,
                fps = p[Keys.FPS] ?: 30,
                colorMode = colorMode,
                videoStabilizationEnabled = p[Keys.STABILIZATION] ?: true,
                horizontalLockEnabled = p[Keys.HORIZONTAL_LOCK] ?: false,
                showGrid = p[Keys.GRID] ?: true,
                showLevelIndicator = p[Keys.LEVEL] ?: false,
                recordAudio = p[Keys.RECORD_AUDIO] ?: true,
                micSource = micSource,
                aspectRatio = aspect,
                maxDurationSeconds = p[Keys.MAX_DURATION_SEC] ?: 0,
                saveToGalleryCopy = p[Keys.SAVE_GALLERY_COPY] ?: true,
                ultraHdrEnabled = p[Keys.ULTRA_HDR_ENABLED] ?: false,
                rawCaptureEnabled = p[Keys.RAW_CAPTURE_ENABLED] ?: false,
                burstLowLightStackEnabled = p[Keys.BURST_LOW_LIGHT_STACK] ?: true,
                anamorphicDeSqueeze = anamorphic,
                cinemaFrameGuide = frameGuide,
                audioMeterEnabled = p[Keys.AUDIO_METER_ENABLED] ?: true,
                voiceIsolationEnabled = p[Keys.VOICE_ISOLATION_ENABLED] ?: false
            ),
            teleprompter = TeleprompterConfig(
                scrollSpeedPxPerSec = p[Keys.TP_SPEED] ?: 42f,
                fontSizeSp = p[Keys.TP_FONT_SP] ?: 26f,
                alignment = align,
                textColorHex = p[Keys.TP_COLOR] ?: 0xFFFFFFFF,
                backgroundOpacity = p[Keys.TP_BG_OPACITY] ?: 0.72f,
                verticalPositionFraction = p[Keys.TP_POS_Y] ?: 0.04f,
                horizontalOffsetFraction = (p[Keys.TP_OFFSET_X] ?: 0f).coerceIn(-0.25f, 0.25f),
                lineSpacingMultiplier = p[Keys.TP_LINE_SPACE] ?: 1.35f,
                widthFraction = (p[Keys.TP_WIDTH] ?: 0.92f).coerceIn(0.52f, 1.0f),
                heightDp = (p[Keys.TP_HEIGHT_DP] ?: 176f).coerceIn(110f, 340f),
                scrollDirection = direction,
                mirrorMode = p[Keys.TP_MIRROR] ?: false,
                countdownBeforeScrollSec = p[Keys.TP_COUNTDOWN] ?: 0,
                autoScrollDuringRecording = p[Keys.TP_AUTO_SCROLL] ?: true,
                voiceFollowingEnabled = p[Keys.TP_VOICE_FOLLOW] ?: false,
                highlightReadingLine = p[Keys.TP_HIGHLIGHT] ?: true
            ),
            favoriteFilterIds = p[Keys.FAV_FILTERS] ?: emptySet(),
            favoriteTemplateIds = p[Keys.FAV_TEMPLATES] ?: emptySet(),
            lastActiveScriptId = p[Keys.LAST_SCRIPT_ID],
            savedProPresets = p[Keys.PRO_PRESETS_JSON]?.let { raw ->
                runCatching {
                    proPresetJson.decodeFromString<List<SavedProPreset>>(raw).associateBy { it.slot }
                }.getOrDefault(emptyMap())
            } ?: emptyMap(),
            savedFramePresets = p[Keys.FRAME_PRESETS_JSON]?.let { raw ->
                runCatching {
                    proPresetJson.decodeFromString<List<SavedFramePreset>>(raw)
                }.getOrDefault(emptyList())
            } ?: emptyList()
        )
    }

    suspend fun saveQuality(config: CameraQualityConfig) {
        dataStore.edit { p ->
            p[Keys.RESOLUTION] = config.resolution.name
            p[Keys.FPS] = config.fps
            p[Keys.COLOR_MODE] = config.colorMode.name
            p[Keys.STABILIZATION] = config.videoStabilizationEnabled
            p[Keys.HORIZONTAL_LOCK] = config.horizontalLockEnabled
            p[Keys.GRID] = config.showGrid
            p[Keys.LEVEL] = config.showLevelIndicator
            p[Keys.RECORD_AUDIO] = config.recordAudio
            p[Keys.MIC_SOURCE] = config.micSource.name
            p[Keys.ASPECT_RATIO] = config.aspectRatio.name
            p[Keys.MAX_DURATION_SEC] = config.maxDurationSeconds
            p[Keys.SAVE_GALLERY_COPY] = config.saveToGalleryCopy
            p[Keys.ULTRA_HDR_ENABLED] = config.ultraHdrEnabled
            p[Keys.RAW_CAPTURE_ENABLED] = config.rawCaptureEnabled
            p[Keys.BURST_LOW_LIGHT_STACK] = config.burstLowLightStackEnabled
            p[Keys.ANAMORPHIC_DESQUEEZE] = config.anamorphicDeSqueeze.name
            p[Keys.CINEMA_FRAME_GUIDE] = config.cinemaFrameGuide.name
            p[Keys.AUDIO_METER_ENABLED] = config.audioMeterEnabled
            p[Keys.VOICE_ISOLATION_ENABLED] = config.voiceIsolationEnabled
        }
    }

    suspend fun saveTeleprompter(config: TeleprompterConfig) {
        dataStore.edit { p ->
            p[Keys.TP_SPEED] = config.scrollSpeedPxPerSec
            p[Keys.TP_FONT_SP] = config.fontSizeSp
            p[Keys.TP_ALIGN] = config.alignment.name
            p[Keys.TP_COLOR] = config.textColorHex
            p[Keys.TP_BG_OPACITY] = config.backgroundOpacity
            p[Keys.TP_POS_Y] = config.verticalPositionFraction
            p[Keys.TP_OFFSET_X] = config.horizontalOffsetFraction
            p[Keys.TP_LINE_SPACE] = config.lineSpacingMultiplier
            p[Keys.TP_WIDTH] = config.widthFraction
            p[Keys.TP_HEIGHT_DP] = config.heightDp
            p[Keys.TP_DIRECTION] = config.scrollDirection.name
            p[Keys.TP_MIRROR] = config.mirrorMode
            p[Keys.TP_COUNTDOWN] = config.countdownBeforeScrollSec
            p[Keys.TP_AUTO_SCROLL] = config.autoScrollDuringRecording
            p[Keys.TP_VOICE_FOLLOW] = config.voiceFollowingEnabled
            p[Keys.TP_HIGHLIGHT] = config.highlightReadingLine
        }
    }

    suspend fun saveFavoriteFilters(ids: Set<String>) {
        dataStore.edit { it[Keys.FAV_FILTERS] = ids }
    }

    suspend fun saveFavoriteTemplates(ids: Set<String>) {
        dataStore.edit { it[Keys.FAV_TEMPLATES] = ids }
    }

    suspend fun saveLastActiveScriptId(scriptId: String?) {
        dataStore.edit { p ->
            if (scriptId == null) p.remove(Keys.LAST_SCRIPT_ID) else p[Keys.LAST_SCRIPT_ID] = scriptId
        }
    }

    suspend fun saveProPresets(presets: Map<ProPresetSlot, SavedProPreset>) {
        val encoded = runCatching {
            proPresetJson.encodeToString(presets.values.sortedBy { it.slot.ordinal })
        }.getOrNull() ?: return
        dataStore.edit { p ->
            p[Keys.PRO_PRESETS_JSON] = encoded
        }
    }

    suspend fun saveFramePresets(presets: List<SavedFramePreset>) {
        val encoded = runCatching {
            proPresetJson.encodeToString(presets.take(24))
        }.getOrNull() ?: return
        dataStore.edit { p ->
            p[Keys.FRAME_PRESETS_JSON] = encoded
        }
    }
}

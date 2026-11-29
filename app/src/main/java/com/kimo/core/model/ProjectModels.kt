package com.kimo.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class CreationMode {
    IMAGE_MOTION,
    VIDEO_EDIT,
    MULTI_CLIP,
    BRAND_TEMPLATE
}

@Serializable
enum class AspectRatioPreset(
    val label: String,
    val width: Int,
    val height: Int
) {
    PORTRAIT_9_16("9:16", 1080, 1920),
    PORTRAIT_3_4("3:4", 1080, 1440),
    SQUARE_1_1("1:1", 1080, 1080),
    LANDSCAPE_4_3("4:3", 1440, 1080),
    LANDSCAPE_16_9("16:9", 1920, 1080),
    SOCIAL_4_5("4:5", 1080, 1350),
    CUSTOM("Custom", 1080, 1920)
}

@Serializable
enum class ExportResolution(val label: String, val shortEdgePx: Int) {
    HD_720P("720p", 720),
    FHD_1080P("1080p", 1080),
    UHD_4K("4K", 2160)
}

@Serializable
enum class TrackType {
    VIDEO,
    IMAGE,
    OVERLAY,
    TEXT,
    SUBTITLE,
    AUDIO,
    VOICEOVER,
    EFFECT
}

@Serializable
enum class MediaType {
    VIDEO,
    IMAGE,
    AUDIO
}

@Serializable
enum class NoiseCleanPreset(val label: String, val suppressionStrength: Float, val voiceIsolation: Float) {
    LIGHT("Light Room Clean", 0.35f, 0.30f),
    STUDIO_SPEECH("Studio Speech", 0.72f, 0.68f),
    MAX_CROWD_CUT("Max Crowd & Chatter Cut", 0.92f, 0.88f)
}

@Serializable
enum class EasingType {
    LINEAR,
    EASE_IN,
    EASE_OUT,
    EASE_IN_OUT,
    CUBIC_BEZIER,
    SPRING
}

@Serializable
enum class KeyframeProperty {
    TRANSLATE_X,
    TRANSLATE_Y,
    SCALE,
    ROTATION,
    OPACITY,
    BLUR,
    VOLUME
}

@Serializable
data class EasingSpec(
    val type: EasingType = EasingType.EASE_OUT,
    val p1x: Float = 0.25f,
    val p1y: Float = 0.1f,
    val p2x: Float = 0.25f,
    val p2y: Float = 1.0f,
    val stiffness: Float = 180f,
    val damping: Float = 22f,
    val mass: Float = 1f
)

@Serializable
data class Keyframe(
    val id: String,
    val timeOffsetUs: Long,
    val property: KeyframeProperty,
    val value: Float,
    val easing: EasingSpec = EasingSpec()
)

@Serializable
data class TransformSpec(
    val translateX: Float = 0f,
    val translateY: Float = 0f,
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
    val rotationDegrees: Float = 0f,
    val opacity: Float = 1f,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false
)

@Serializable
data class EffectSpec(
    val id: String,
    val effectType: String,
    val intensity: Float = 0.5f,
    val parameters: Map<String, Float> = emptyMap(),
    val enabled: Boolean = true
)

@Serializable
enum class VoiceCharacterPreset(
    val label: String,
    val pitchBias: Float,
    val lowShelfDb: Float,
    val midPresenceDb: Float,
    val highAirDb: Float
) {
    NATURAL("Natural", 1.00f, 0f, 0f, 0f),
    WARM_PODCAST("Warm Podcast", 0.96f, 3.5f, 2.0f, -0.5f),
    CRISP_BROADCAST("Crisp Broadcast", 1.02f, -1.5f, 4.0f, 2.5f),
    DEEP_CINEMA("Deep Voice", 0.86f, 4.5f, 1.5f, -1.5f),
    BRIGHT_CREATOR("Bright Creator", 1.08f, -2.0f, 3.0f, 3.5f)
}

@Serializable
data class AudioEnhancementSpec(
    val noiseCleanEnabled: Boolean = true,
    val preset: NoiseCleanPreset = NoiseCleanPreset.STUDIO_SPEECH,
    val suppressionStrength: Float = 0.72f,
    val voiceIsolationLevel: Float = 0.68f,
    val voiceClarityBoost: Float = 0.55f,
    val loudnessTargetLufs: Float = -16f,
    val volume: Float = 1.0f,
    val fadeInUs: Long = 0L,
    val fadeOutUs: Long = 0L,
    val muted: Boolean = false,
    val pitchFactor: Float = 1.0f,
    val voiceProfile: VoiceCharacterPreset = VoiceCharacterPreset.NATURAL
)

@Serializable
enum class SubtitleAnimationStyle(val label: String) {
    NONE("Static"),
    FADE_POP("Pop"),
    KARAOKE_WORD("Karaoke"),
    SLIDE_UP("Slide")
}

@Serializable
data class SubtitleStyleSpec(
    val templateId: String = "default",
    val fontKey: String = "noto_devanagari",
    val fontSizeSp: Float = 16f,
    val textColorHex: Long = 0xFFF4F7FB,
    val accentColorHex: Long = 0xFFA8F0D8,
    val backgroundColorHex: Long = 0xFF000000,
    val backgroundAlpha: Float = 0.0f,
    val strokeEnabled: Boolean = true,
    val verticalPosition: Float = 0.86f,
    val animationStyle: SubtitleAnimationStyle = SubtitleAnimationStyle.KARAOKE_WORD,
    val burnInOnExport: Boolean = true,
    val uppercase: Boolean = false,
    val strokeColorHex: Long = 0xFF000000,
    val wordHighlightBoxColorHex: Long? = null,
    val glowEnabled: Boolean = false,
    val glowColorHex: Long = 0xFF002A6B
)

@Serializable
data class SubtitleCue(
    val id: String,
    val startUs: Long,
    val endUs: Long,
    val originalText: String,
    val translatedText: String? = null,
    val sourceLanguage: String = "hi",
    val targetLanguage: String? = null,
    val templateId: String = "minimal_studio",
    val transform: TransformSpec = TransformSpec(translateY = 0.35f)
)

@Serializable
data class BrandKitSpec(
    val id: String = "default_brand",
    val brandName: String = "Kimo Creator",
    val primaryColorHex: Long = 0xFFBCE3FA,
    val secondaryColorHex: Long = 0xFFA8F0D8,
    val fontKey: String = "space_grotesk",
    val logoAssetId: String? = null,
    val watermarkOpacity: Float = 0.85f
)

@Serializable
data class MediaAsset(
    val id: String,
    val uri: String,
    val localPath: String? = null,
    val displayName: String = "",
    val mediaType: MediaType,
    val durationUs: Long? = null,
    val width: Int? = null,
    val height: Int? = null,
    val rotation: Int = 0
)

@Serializable
data class EditorClip(
    val id: String,
    val assetId: String,
    val label: String = "",
    val timelineStartUs: Long,
    val sourceStartUs: Long,
    val sourceEndUs: Long,
    val speed: Float = 1.0f,
    val transform: TransformSpec = TransformSpec(),
    val effects: List<EffectSpec> = emptyList(),
    val keyframes: List<Keyframe> = emptyList(),
    val audioEnhancement: AudioEnhancementSpec = AudioEnhancementSpec()
)

@Serializable
data class EditorTrack(
    val id: String,
    val name: String,
    val type: TrackType,
    val clips: List<EditorClip> = emptyList(),
    val visible: Boolean = true,
    val locked: Boolean = false,
    val muted: Boolean = false
)

@Serializable
data class EditorProject(
    val id: String,
    val name: String,
    val notes: String = "",
    val version: Int = CURRENT_SCHEMA_VERSION,
    val creationMode: CreationMode = CreationMode.VIDEO_EDIT,
    val aspectRatio: AspectRatioPreset = AspectRatioPreset.PORTRAIT_9_16,
    val targetResolution: ExportResolution = ExportResolution.FHD_1080P,
    val width: Int = aspectRatio.width,
    val height: Int = aspectRatio.height,
    val frameRateNumerator: Int = 30,
    val frameRateDenominator: Int = 1,
    val tracks: List<EditorTrack> = defaultTracks(),
    val assets: List<MediaAsset> = emptyList(),
    val subtitles: List<SubtitleCue> = emptyList(),
    val subtitleStyle: SubtitleStyleSpec = SubtitleStyleSpec(),
    val brandKit: BrandKitSpec = BrandKitSpec(),
    val appliedPresetId: String? = null,
    val durationUs: Long = 0L,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1

        fun defaultTracks(): List<EditorTrack> = listOf(
            EditorTrack(id = "track_video", name = "Video", type = TrackType.VIDEO),
            EditorTrack(id = "track_overlay", name = "Overlay", type = TrackType.OVERLAY),
            EditorTrack(id = "track_text", name = "Text", type = TrackType.TEXT),
            EditorTrack(id = "track_subtitle", name = "Subtitles", type = TrackType.SUBTITLE),
            EditorTrack(id = "track_audio", name = "Audio", type = TrackType.AUDIO),
            EditorTrack(id = "track_voiceover", name = "Voiceover", type = TrackType.VOICEOVER)
        )
    }
}

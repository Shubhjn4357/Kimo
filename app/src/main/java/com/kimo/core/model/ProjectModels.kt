package com.kimo.core.model

import com.kimo.feature.camera.domain.model.CameraFrameCustomization
import com.kimo.feature.camera.domain.model.MultiPanelState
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
    QHD_2K("2K", 1440),
    UHD_4K("4K", 2160),
    UHD_8K("8K", 4320)
}

@Serializable
enum class TrackType {
    VIDEO,
    IMAGE,
    OVERLAY,
    STICKER,
    GRAPHIC,
    TEXT,
    SUBTITLE,
    AUDIO,
    MUSIC,
    VOICEOVER,
    SFX,
    ADJUSTMENT,
    EFFECT;

    val isAudioTrack: Boolean
        get() = this == AUDIO || this == MUSIC || this == VOICEOVER || this == SFX

    val isOverlayVisualTrack: Boolean
        get() = this == IMAGE || this == OVERLAY || this == STICKER || this == GRAPHIC

    val isVisualTrack: Boolean
        get() = this == VIDEO || isOverlayVisualTrack

    val isEffectOrAdjustmentTrack: Boolean
        get() = this == EFFECT || this == ADJUSTMENT

    val displayLabel: String
        get() = when (this) {
            VIDEO -> "Video"
            IMAGE -> "Image"
            OVERLAY -> "Overlay"
            STICKER -> "Sticker"
            GRAPHIC -> "Graphic"
            TEXT -> "Text"
            SUBTITLE -> "Subtitle"
            AUDIO -> "Audio"
            MUSIC -> "Music"
            VOICEOVER -> "Voiceover"
            SFX -> "SFX"
            ADJUSTMENT -> "Adjustment"
            EFFECT -> "Effect"
        }
}

@Serializable
enum class MediaType {
    VIDEO,
    IMAGE,
    AUDIO
}

@Serializable
enum class NoiseCleanPreset(
    val label: String,
    val suppressionStrength: Float,
    val voiceIsolation: Float,
    val deReverbStrength: Float = 0.65f
) {
    LIGHT("Light Clean", 0.45f, 0.42f, 0.35f),
    STUDIO_SPEECH("Studio Speech", 0.84f, 0.82f, 0.65f),
    MAX_CROWD_CUT("Max Isolate", 0.96f, 0.94f, 0.88f)
}

@Serializable
enum class EasingType {
    LINEAR,
    EASE_IN,
    EASE_OUT,
    EASE_IN_OUT,
    CUBIC_BEZIER,
    HOLD,
    SPRING
}

@Serializable
enum class KeyframeProperty {
    TRANSLATE_X,
    TRANSLATE_Y,
    SCALE,
    SCALE_X,
    SCALE_Y,
    ROTATION,
    OPACITY,
    BLUR,
    VOLUME,
    CROP_LEFT,
    CROP_TOP,
    CROP_RIGHT,
    CROP_BOTTOM,
    ANCHOR_X,
    ANCHOR_Y,
    BRIGHTNESS,
    CONTRAST,
    SATURATION,
    TEXT_TRACKING,
    TEXT_PROGRESS,
    MASK_CENTER_X,
    MASK_CENTER_Y,
    MASK_WIDTH,
    MASK_HEIGHT,
    MASK_ROTATION,
    MASK_FEATHER
}

enum class KeyframeButtonState {
    NO_KEYFRAME,
    KEYFRAME_AT_CURRENT_TIME,
    KEYFRAME_EXISTS_ELSEWHERE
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
    val easing: EasingSpec = EasingSpec(),
    val layerId: String = "",
    val enabled: Boolean = true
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
    val flipVertical: Boolean = false,
    val cropLeft: Float = 0f,
    val cropTop: Float = 0f,
    val cropRight: Float = 0f,
    val cropBottom: Float = 0f,
    val anchorX: Float = 0.5f,
    val anchorY: Float = 0.5f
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
enum class AudioChannelMode(val label: String) {
    STEREO("Stereo"),
    MONO("Mono Mix"),
    LEFT_ONLY("Left"),
    RIGHT_ONLY("Right")
}

@Serializable
data class AudioEnhancementSpec(
    val noiseCleanEnabled: Boolean = true,
    val preset: NoiseCleanPreset = NoiseCleanPreset.STUDIO_SPEECH,
    val suppressionStrength: Float = 0.84f,
    val voiceIsolationLevel: Float = 0.82f,
    val voiceClarityBoost: Float = 0.60f,
    val loudnessTargetLufs: Float = -16f,
    val volume: Float = 1.0f,
    val fadeInUs: Long = 0L,
    val fadeOutUs: Long = 0L,
    val muted: Boolean = false,
    val pitchFactor: Float = 1.0f,
    val voiceProfile: VoiceCharacterPreset = VoiceCharacterPreset.NATURAL,
    // Phase 10 Denoise Studio parameters
    val denoiseModeAuto: Boolean = true,
    val humReduction: Float = 0.35f,
    val hissReduction: Float = 0.35f,
    val windReduction: Float = 0.28f,
    val deReverbStrength: Float = 0.65f,
    val deClickSmoothEnabled: Boolean = true,
    val capturedNoiseFloorRms: Float? = null,
    // Phase 9 & 16 Audio FX & Routing parameters
    val eqLowDb: Float = 0f,
    val eqMidDb: Float = 0f,
    val eqHighDb: Float = 0f,
    val compressionAmount: Float = 0.35f,
    val reverbWetMix: Float = 0f,
    val normalizeEnabled: Boolean = true,
    val pan: Float = 0f,
    val channelMode: AudioChannelMode = AudioChannelMode.STEREO,
    val loopEnabled: Boolean = false,
    val autoDuckEnabled: Boolean = true,
    val autoDuckDepthDb: Float = -12f,
    val deepFilterEnabled: Boolean = true,
    val forceLiveNeuralPreview: Boolean = false,
    // J-Cut (sound starts early before video) & L-Cut (sound carries over after video) overlap in ms
    val jCutLeadMs: Long = 0L,
    val lCutTrailMs: Long = 0L,
    // Direct On-Device Audio Stem Separation (Vocals / Music / Drums)
    val stemSeparationEnabled: Boolean = false,
    val stemVocalGain: Float = 1.0f,
    val stemMusicGain: Float = 1.0f,
    val stemDrumsGain: Float = 1.0f
)

@Serializable
data class ColorWheelOffset(
    val hueDegrees: Float = 0f,
    val amount: Float = 0f
)

@Serializable
data class CurveControlPoint(
    val x: Float,
    val y: Float
)

@Serializable
data class ColorGradeSpec(
    val enabled: Boolean = false,
    val presetId: String? = null,
    val intensity: Float = 1.0f,
    // Basic Controls (14)
    val exposure: Float = 0f,       // -2f..2f EV
    val brightness: Float = 0f,     // -0.5f..0.5f
    val contrast: Float = 0f,       // -0.5f..0.8f
    val saturation: Float = 0f,     // -1f..1f
    val temperature: Float = 0f,    // -1f..1f (Cool..Warm)
    val tint: Float = 0f,           // -1f..1f (Green..Magenta)
    val highlights: Float = 0f,     // -1f..1f
    val shadows: Float = 0f,        // -1f..1f
    val whites: Float = 0f,         // -1f..1f
    val blacks: Float = 0f,         // -1f..1f
    val vibrance: Float = 0f,       // -1f..1f
    val sharpness: Float = 0f,      // 0f..1f
    val vignette: Float = 0f,       // 0f..1f
    val fade: Float = 0f,           // 0f..1f
    // Advanced RGB & Luma
    val redGain: Float = 1f,        // 0.5f..1.6f
    val greenGain: Float = 1f,      // 0.5f..1.6f
    val blueGain: Float = 1f,       // 0.5f..1.6f
    val rgbCurveGamma: Float = 1f,  // 0.6f..1.6f
    val lumaLift: Float = 0f,       // -0.25f..0.25f
    val lumaGain: Float = 1f,       // 0.6f..1.5f
    // Phase 8 Multi-Point Spline Tone Curves (empty = identity linear curve)
    val masterCurvePoints: List<CurveControlPoint> = emptyList(),
    val redCurvePoints: List<CurveControlPoint> = emptyList(),
    val greenCurvePoints: List<CurveControlPoint> = emptyList(),
    val blueCurvePoints: List<CurveControlPoint> = emptyList(),
    // Advanced HSL
    val hslHueShift: Float = 0f,    // -180f..180f
    val hslSaturation: Float = 0f,  // -1f..1f
    val hslLuminance: Float = 0f,   // -0.5f..0.5f
    // Phase 3: 8-Channel Selective Secondary HSL Mixer
    val hslBands: Map<HslColorBand, HslBandAdjustment> = emptyMap(),
    // Color Wheels
    val shadowsWheel: ColorWheelOffset = ColorWheelOffset(),
    val midtonesWheel: ColorWheelOffset = ColorWheelOffset(),
    val highlightsWheel: ColorWheelOffset = ColorWheelOffset(),
    // Custom LUT (.cube)
    val lutPath: String? = null,
    val lutName: String? = null,
    val lutIntensity: Float = 1.0f,
    val lutRedGain: Float = 1f,
    val lutGreenGain: Float = 1f,
    val lutBlueGain: Float = 1f,
    // Lens & Optical Cleanup
    val lensDistortion: Float = 0f,     // -1f..1f (negative corrects barrel/wide warp, positive pincushion)
    val deflickerStrength: Float = 0f,  // 0f..1f (indoor LED/fluorescent flicker smoothing)
    // Cinematic Film Finishing
    val filmGrain: Float = 0f,          // 0f..1f (organic luminance-weighted analog grain)
    val halation: Float = 0f            // 0f..1f (warm crimson-amber highlight bloom)
)

@Serializable
enum class HslColorBand(
    val label: String,
    val centerHueDeg: Float,
    val swatchHex: Long
) {
    RED("Red", 0f, 0xFFEF4444L),
    ORANGE("Orange", 30f, 0xFFF97316L),
    YELLOW("Yellow", 60f, 0xFFEAB308L),
    GREEN("Green", 120f, 0xFF22C55EL),
    AQUA("Aqua", 180f, 0xFF06B6D4L),
    BLUE("Blue", 240f, 0xFF3B82F6L),
    PURPLE("Purple", 280f, 0xFFA855F7L),
    MAGENTA("Magenta", 325f, 0xFFEC4899L)
}

@Serializable
data class HslBandAdjustment(
    val hueShiftDeg: Float = 0f,      // -60f..+60f
    val saturationDelta: Float = 0f,  // -1f..+1f
    val luminanceDelta: Float = 0f    // -1f..+1f
) {
    val isNeutral: Boolean
        get() = kotlin.math.abs(hueShiftDeg) < 0.25f &&
            kotlin.math.abs(saturationDelta) < 0.005f &&
            kotlin.math.abs(luminanceDelta) < 0.005f
}

@Serializable
enum class CanvasBackgroundMode(val label: String) {
    BLACK("Black"),
    BLUR_LIGHT("Blur Low"),
    BLUR_MEDIUM("Blur Mid"),
    BLUR_STRONG("Blur High"),
    SOLID("Solid"),
    GRADIENT("Gradient")
}

@Serializable
data class CanvasBackgroundSpec(
    val mode: CanvasBackgroundMode = CanvasBackgroundMode.BLACK,
    val primaryColorHex: Long = 0xFF0E131FL,
    val secondaryColorHex: Long = 0xFF1F2A44L,
    val gradientAngleDeg: Float = 135f
)

@Serializable
enum class ScreenDemoWallpaperPreset(val label: String) {
    NONE("None"),
    AURORA_MIST("Aurora"),
    SUNSET_MESH("Sunset"),
    MIDNIGHT_CARBON("Obsidian"),
    OCEAN_GLASS("Ocean"),
    EMERALD_STUDIO("Emerald"),
    WARM_SAND("Editorial"),
    NEON_CYBER("Cyber"),
    CUSTOM_GRADIENT("Custom")
}

@Serializable
enum class CursorHighlightStyle(val label: String) {
    RIPPLE_RING("Ripple"),
    SPOTLIGHT_GLOW("Spotlight"),
    DOT_CURSOR("Cursor"),
    RING_AND_CURSOR("Cursor + Ripple")
}

@Serializable
data class ScreenDemoZoomRegion(
    val id: String,
    val startUs: Long,
    val endUs: Long,
    val scale: Float = 1.85f,
    val focusX: Float = 0.5f,
    val focusY: Float = 0.5f,
    val easeInMs: Long = 380L,
    val easeOutMs: Long = 420L,
    val label: String = "Auto Zoom"
)

@Serializable
data class ScreenDemoTapEvent(
    val id: String,
    val timeUs: Long,
    val x: Float = 0.5f,
    val y: Float = 0.5f,
    val durationMs: Long = 540L,
    val style: CursorHighlightStyle = CursorHighlightStyle.RING_AND_CURSOR
)

@Serializable
data class ScreenDemoSpec(
    val enabled: Boolean = false,
    val wallpaperPreset: ScreenDemoWallpaperPreset = ScreenDemoWallpaperPreset.AURORA_MIST,
    val customPrimaryHex: Long = 0xFF121C36L,
    val customSecondaryHex: Long = 0xFF284B7AL,
    val customAccentHex: Long = 0xFF5CE1E6L,
    val gradientAngleDeg: Float = 135f,
    val paddingFraction: Float = 0.085f,
    val cornerRadiusDp: Float = 22f,
    val shadowElevation: Float = 0.65f,
    val showDeviceBezel: Boolean = true,
    val motionBlurStrength: Float = 0.55f,
    val cursorEnabled: Boolean = true,
    val cursorStyle: CursorHighlightStyle = CursorHighlightStyle.RING_AND_CURSOR,
    val cursorSizeDp: Float = 26f,
    val cursorColorHex: Long = 0xFF38BDF8L,
    val zoomRegions: List<ScreenDemoZoomRegion> = emptyList(),
    val tapEvents: List<ScreenDemoTapEvent> = emptyList()
)

@Serializable
enum class ClipAttributeCategory(val label: String) {
    COLOR("Color & LUT"),
    HSL("8-Band HSL"),
    AUDIO("Audio FX"),
    MOTION("Motion & Transform"),
    MASK("Video Mask"),
    BLEND("Blend Mode"),
    CHROMA("Chroma Key")
}

@Serializable
data class ClipAttributeClipboard(
    val sourceClipId: String,
    val sourceClipLabel: String,
    val colorGrade: ColorGradeSpec = ColorGradeSpec(),
    val audioEnhancement: AudioEnhancementSpec = AudioEnhancementSpec(),
    val transform: TransformSpec = TransformSpec(),
    val keyframes: List<Keyframe> = emptyList(),
    val videoMask: VideoMaskSpec = VideoMaskSpec(),
    val blendMode: ClipBlendMode = ClipBlendMode.NORMAL,
    val chromaKey: ChromaKeySpec = ChromaKeySpec(),
    val effects: List<EffectSpec> = emptyList(),
    val restylePresetId: String? = null,
    val restyleIntensity: Float = 0.85f
)

@Serializable
data class CustomColorPreset(
    val id: String,
    val name: String,
    val category: String = "Custom",
    val description: String = "Saved custom grade",
    val grade: ColorGradeSpec
)

@Serializable
enum class SubtitleAnimationStyle(val label: String) {
    NONE("Static"),
    FADE_POP("Pop"),
    KARAOKE_WORD("Karaoke"),
    SLIDE_UP("Slide"),
    WORD_BOUNCE("Bounce"),
    TYPEWRITER("Typewriter"),
    SCALE_SNAP("Snap")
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
    val horizontalPosition: Float = 0.50f,
    val rotationDegrees: Float = 0f,
    val animationStyle: SubtitleAnimationStyle = SubtitleAnimationStyle.KARAOKE_WORD,
    val burnInOnExport: Boolean = true,
    val uppercase: Boolean = false,
    val strokeColorHex: Long = 0xFF000000,
    val wordHighlightBoxColorHex: Long? = null,
    val glowEnabled: Boolean = false,
    val glowColorHex: Long = 0xFF002A6B,
    val karaokeWordPopEnabled: Boolean = true,
    val autoEmojiEnabled: Boolean = false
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
enum class BrandWatermarkPosition(val label: String) {
    TOP_LEFT("Top Left"),
    TOP_RIGHT("Top Right"),
    BOTTOM_LEFT("Bottom Left"),
    BOTTOM_RIGHT("Bottom Right")
}

@Serializable
data class BrandKitSpec(
    val id: String = "default_brand",
    val brandName: String = "Kimo Creator",
    val tagline: String = "",
    val primaryColorHex: Long = 0xFFBCE3FA,
    val secondaryColorHex: Long = 0xFFA8F0D8,
    val fontKey: String = "space_grotesk",
    val logoAssetId: String? = null,
    val watermarkOpacity: Float = 0.85f,
    val watermarkPosition: BrandWatermarkPosition = BrandWatermarkPosition.TOP_RIGHT,
    val watermarkScale: Float = 1.0f,
    val watermarkEnabled: Boolean = true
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
    val rotation: Int = 0,
    val proxyPath: String? = null
)

@Serializable
enum class ImageMaskShape(val label: String) {
    NONE("Full"),
    CIRCLE("Circle"),
    ROUNDED_RECT("Rounded"),
    PILL("Pill")
}

@Serializable
enum class KenBurnsPreset(val label: String) {
    NONE("Static"),
    ZOOM_IN_SLOW("Zoom In"),
    ZOOM_OUT_SLOW("Zoom Out"),
    PAN_LEFT_TO_RIGHT("Pan L→R"),
    PAN_RIGHT_TO_LEFT("Pan R→L")
}

@Serializable
enum class TextOverlayMotion(val label: String) {
    NONE("Static"),
    POP_IN("Pop"),
    SLIDE_UP("Slide Up"),
    SLIDE_LEFT("Slide In"),
    TYPEWRITER("Type"),
    FADE_GLOW("Glow"),
    BOUNCE("Bounce"),
    WAVE("Wave"),
    ZOOM_BURST("Zoom"),
    TRACKING_EXPAND("Expand")
}

@Serializable
data class TextOverlayStyleSpec(
    val fontKey: String = "plus_jakarta",
    val fontSizeSp: Float = 26f,
    val bold: Boolean = true,
    val italic: Boolean = false,
    val uppercase: Boolean = false,
    val textColorHex: Long = 0xFFFFFFFF,
    val accentColorHex: Long = 0xFF00E5FF,
    val activeColorHex: Long = 0xFFFFD54F,
    val backgroundColorHex: Long = 0xFF0B0E14,
    val backgroundAlpha: Float = 0.0f,
    val outlineEnabled: Boolean = false,
    val outlineColorHex: Long = 0xFF000000,
    val outlineWidthDp: Float = 1.5f,
    val shadowEnabled: Boolean = true,
    val shadowColorHex: Long = 0xB8000000,
    val shadowBlurRadius: Float = 10f,
    val letterSpacingSp: Float = 0.35f,
    val cornerRadiusDp: Float = 12f,
    val alignment: String = "center",
    val motion: TextOverlayMotion = TextOverlayMotion.SLIDE_UP,
    val motionSpeed: Float = 1.0f,
    val motionIntensity: Float = 1.0f,
    val loopMotion: Boolean = false
)

@Serializable
data class ClipTransitionSpec(
    val type: String = "none",
    val durationMs: Long = 450L
)

@Serializable
data class DoodlePoint(
    val x: Float,
    val y: Float
)

@Serializable
enum class DoodleBrushStyle(
    val label: String,
    val category: String = "Classic"
) {
    SIMPLE_ROUND("Simple round", "Classic"),
    NATURAL_ROUND("Natural round", "Classic"),
    MARKER("Marker", "Analog"),
    NEON("Neon", "FX"),
    HIGHLIGHTER("Highlighter", "Digital"),
    DOTTED("Dotted", "Digital"),
    CALLIGRAPHY("Ink", "Analog")
}

@Serializable
enum class DoodleMotionCategory(val label: String) {
    CLASSIC("Classic & Ink"),
    ENERGY("Energy & Fire"),
    CYBER("Cyber & Tech"),
    PRISM("Prism & Glow"),
    KINETIC("Kinetic & FX")
}

@Serializable
enum class DoodleAnimationType(
    val label: String,
    val badge: String,
    val category: DoodleMotionCategory = DoodleMotionCategory.CLASSIC
) {
    // Classic & Ink (6)
    DRAW_ON("Draw On", "Reveal", DoodleMotionCategory.CLASSIC),
    WIGGLE_BOIL("Wiggle Boil", "Indie", DoodleMotionCategory.CLASSIC),
    NEON_PULSE("Neon Pulse", "Glow", DoodleMotionCategory.CLASSIC),
    DASH_FLOW("Dash Flow", "Flow", DoodleMotionCategory.CLASSIC),
    DRAW_AND_ERASE("Draw & Erase", "Loop", DoodleMotionCategory.CLASSIC),
    STATIC("Static", "Still", DoodleMotionCategory.CLASSIC),

    // Energy & Fire (10)
    LIGHTNING("Lightning", "Bolt", DoodleMotionCategory.ENERGY),
    XFIRE("XFire", "Flame", DoodleMotionCategory.ENERGY),
    PLASMA_WAVE("Plasma Wave", "Arc", DoodleMotionCategory.ENERGY),
    ELECTRIC_ARC("Electric Arc", "Volt", DoodleMotionCategory.ENERGY),
    LASER_SCAN("Laser Scan", "Beam", DoodleMotionCategory.ENERGY),
    SHOCKWAVE("Shockwave", "Ring", DoodleMotionCategory.ENERGY),
    MAGMA_CORE("Magma Core", "Lava", DoodleMotionCategory.ENERGY),
    SOLAR_FLARE("Solar Flare", "Sun", DoodleMotionCategory.ENERGY),
    BLUE_FLAME("Blue Flame", "Hot", DoodleMotionCategory.ENERGY),
    SPARK_SHOWER("Spark Shower", "Ember", DoodleMotionCategory.ENERGY),

    // Cyber & Tech (10)
    MATRIX("Matrix", "Code", DoodleMotionCategory.CYBER),
    CYBER_GLITCH("Glitch Shader", "Shader", DoodleMotionCategory.CYBER),
    CRT_SCANLINES("CRT Scan", "Retro", DoodleMotionCategory.CYBER),
    PIXEL_DISINTEGRATE("Pixel Burst", "8-Bit", DoodleMotionCategory.CYBER),
    BINARY_STREAM("Binary Bits", "0101", DoodleMotionCategory.CYBER),
    RADAR_SWEEP("Radar Sweep", "Scan", DoodleMotionCategory.CYBER),
    VAPORWAVE_GRID("Vapor Neon", "Synth", DoodleMotionCategory.CYBER),
    VHS_TRACKING("VHS Tracking", "Tape", DoodleMotionCategory.CYBER),
    HEX_PULSE("Hex Grid", "Tech", DoodleMotionCategory.CYBER),
    SONAR_PING("Sonar Ping", "Wave", DoodleMotionCategory.CYBER),

    // Prism & Glow (9)
    RAINBOW_SHIFT("Rainbow", "Prism", DoodleMotionCategory.PRISM),
    HOLO_PLASMA("Holo Shader", "Shader", DoodleMotionCategory.PRISM),
    CHROME_LIQUID("Chrome Liquid", "Metal", DoodleMotionCategory.PRISM),
    PRISM_SHATTER("Prism Split", "RGB", DoodleMotionCategory.PRISM),
    UV_BLACKLIGHT("UV Glow", "Neon", DoodleMotionCategory.PRISM),
    AURORA_BOREALIS("Aurora Wave", "Polar", DoodleMotionCategory.PRISM),
    FROST_SHATTER("Frost Ice", "Chill", DoodleMotionCategory.PRISM),
    STARBURST_TWINKLE("Starlight", "Star", DoodleMotionCategory.PRISM),
    GLITTER_DUST("Glitter Dust", "Dust", DoodleMotionCategory.PRISM),

    // Kinetic & FX (9)
    SPARKLE_TRAIL("Sparkle Tip", "Spark", DoodleMotionCategory.KINETIC),
    BOUNCE_POP("Bounce Pop", "Pop", DoodleMotionCategory.KINETIC),
    DOUBLE_ECHO("Double Echo", "Trail", DoodleMotionCategory.KINETIC),
    ORBIT_HALO("Orbit Halo", "Orbit", DoodleMotionCategory.KINETIC),
    HEARTBEAT_THUMP("Pulse Beat", "Beat", DoodleMotionCategory.KINETIC),
    SHAKE_IMPACT("Kinetic Shake", "Jolt", DoodleMotionCategory.KINETIC),
    ELASTIC_TWANG("Elastic Boing", "Snap", DoodleMotionCategory.KINETIC),
    COMET_TRAIL("Comet Tail", "Streak", DoodleMotionCategory.KINETIC),
    SMOKE_DISSIPATE("Smoke Fade", "Mist", DoodleMotionCategory.KINETIC)
}

@Serializable
data class DoodleStrokeSpec(
    val id: String,
    val points: List<DoodlePoint>,
    val colorHex: Long = 0xFFFFFFFFL,
    val strokeWidthNorm: Float = 0.016f,
    val brushStyle: DoodleBrushStyle = DoodleBrushStyle.MARKER,
    val opacity: Float = 1.0f
)

@Serializable
data class DoodleLayerSpec(
    val strokes: List<DoodleStrokeSpec> = emptyList(),
    val animation: DoodleAnimationType = DoodleAnimationType.DRAW_ON,
    val animationSpeed: Float = 1.0f,
    val loopAnimation: Boolean = true
)

@Serializable
enum class ProjectLinkType(val label: String) {
    AUDIO_LINK("Audio"),
    REEL_COLLAB("Collab"),
    URL("Web Link"),
    SHOP("Shop")
}

@Serializable
data class ProjectLinkSpec(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val url: String = "",
    val type: ProjectLinkType = ProjectLinkType.URL,
    val showOnCanvas: Boolean = true,
    val accentHex: Long = 0xFF38BDF8L
)

@Serializable
enum class CutoutMode(val label: String) {
    NONE("Off"),
    AUTO_SUBJECT("Auto"),
    MANUAL_BRUSH("Manual"),
    CHROMA_GREEN("Green Key"),
    CHROMA_BLUE("Blue Key"),
    LUMA_DARK("Dark Key")
}

@Serializable
data class CutoutBrushPoint(
    val x: Float,
    val y: Float
)

@Serializable
data class CutoutBrushStroke(
    val id: String = "",
    val isAdd: Boolean = true,
    val radiusNorm: Float = 0.065f,
    val points: List<CutoutBrushPoint> = emptyList(),
    val timestampUs: Long = 0L
)

@Serializable
data class ClipCutoutSpec(
    val enabled: Boolean = false,
    val mode: CutoutMode = CutoutMode.NONE,
    val sensitivity: Float = 0.45f,
    val feather: Float = 0.22f,
    val backgroundColorHex: Long? = null,
    val manualStrokes: List<CutoutBrushStroke> = emptyList(),
    val trackSubjectMotion: Boolean = true,
    val baseOnAutoMask: Boolean = true
)

@Serializable
enum class DepthRevealAnimation(val label: String) {
    RISE_BEHIND("Rise Behind"),
    SPLIT_HORIZON("Split Horizon"),
    KINETIC_ZOOM("Kinetic Zoom"),
    MASKED_SLIDE("Masked Slide")
}

@Serializable
enum class DepthPlacement(val label: String) {
    BEHIND_SUBJECT("Behind Subject"),
    IN_FRONT("In Front"),
    SPLIT_SANDWICH("Split Sandwich"),
    BACKGROUND("Background")
}

@Serializable
enum class DepthEffectType(val label: String) {
    BASIC("Basic"),
    EXTRUDED_3D("3D Extruded"),
    CHROME("Chrome"),
    GLASS("Liquid Glass"),
    BUBBLE("Bubble"),
    BEVELED_GOLD("Beveled Gold"),
    NEON("Neon"),
    CYBERPUNK("Cyberpunk"),
    VOLUMETRIC("Volumetric"),
    ELECTRIC_PULSE("Electric Pulse"),
    PERSPECTIVE_FLOOR("Floor 3D"),
    PERSPECTIVE_WALL("Wall 3D"),
    ATMOSPHERIC("Atmospheric"),
    PARALLAX("Parallax"),
    KINETIC_STRETCH("Kinetic Stretch"),
    MOTION_ECHO("Motion Echo"),
    GLITCH("Glitch"),
    LIQUID_MELT("Liquid Melt"),
    HOLOGRAPHIC("Holographic")
}

@Serializable
enum class MaskMode(val label: String) {
    NONE("None"),
    SUBJECT("Subject"),
    SUBJECT_SHADOW("Subject Shadow"),
    SUBJECT_EDGE("Subject Rim")
}

@Serializable
data class DepthTypographySpec(
    val id: String = "depth_default",
    val enabled: Boolean = false,
    val headline: String = "",
    val kicker: String = "",
    val fontId: String = "anton",
    val revealAnimation: DepthRevealAnimation = DepthRevealAnimation.RISE_BEHIND,
    val verticalBias: Float = 0.28f,
    val horizontalBias: Float = 0.5f,
    val scaleFactor: Float = 1.0f,
    val rotationDegrees: Float = 0f,
    val letterSpacingEm: Float = 0.04f,
    val primaryColorHex: Long = 0xFFFFFFFFL,
    val accentColorHex: Long = 0xFF60A5FAL,
    val gradientStyleId: String = "editorial",
    val glowEnabled: Boolean = false,
    val glowIntensity: Float = 0.45f,
    val cutoutOcclusionEnabled: Boolean = true,
    val confidenceThreshold: Float = 0.52f,
    val edgeFeather: Float = 0.18f,
    val startUs: Long = 0L,
    val endUs: Long = 4_500_000L,
    val revealSpeed: Float = 1.0f,
    val uppercase: Boolean = true,
    // Parameter-driven 25-template engine fields (all defaulted for full backwards compatibility)
    val templateId: String = "01_behind_classic",
    val placement: DepthPlacement = DepthPlacement.BEHIND_SUBJECT,
    val effectType: DepthEffectType = DepthEffectType.BASIC,
    val maskMode: MaskMode = MaskMode.SUBJECT,
    val extrusionDepth: Float = 0f,
    val extrusionColorHex: Long = 0xFF1F2937L,
    val bevelSize: Float = 0f,
    val blurRadius: Float = 0f,
    val shadowOpacity: Float = 0f,
    val perspectiveX: Float = 0f,
    val perspectiveY: Float = 0f,
    val perspectiveZ: Float = 0f,
    val parallaxStrength: Float = 0f,
    val distortionAmount: Float = 0f,
    val echoCount: Int = 0
)

@Serializable
enum class ClipBlendMode(val label: String) {
    NORMAL("Normal"),
    SCREEN("Screen"),
    MULTIPLY("Multiply"),
    OVERLAY("Overlay"),
    ADD("Add"),
    SOFT_LIGHT("Soft Light"),
    DARKEN("Darken"),
    LIGHTEN("Lighten")
}

@Serializable
enum class VideoMaskShape(val label: String) {
    NONE("None"),
    LINEAR("Split"),
    MIRROR("Mirror"),
    CIRCLE("Circle"),
    RECTANGLE("Rect"),
    HEART("Heart"),
    STAR("Star")
}

@Serializable
data class VideoMaskSpec(
    val shape: VideoMaskShape = VideoMaskShape.NONE,
    val centerX: Float = 0.5f,
    val centerY: Float = 0.5f,
    val width: Float = 0.62f,
    val height: Float = 0.62f,
    val cornerRadius: Float = 0.14f,
    val rotationDegrees: Float = 0f,
    val feather: Float = 0.06f,
    val inverted: Boolean = false
) {
    val isActive: Boolean get() = shape != VideoMaskShape.NONE
}

@Serializable
data class ChromaKeySpec(
    val enabled: Boolean = false,
    val keyColorHex: Long = 0xFF00D464L,
    val strength: Float = 0.34f,
    val feather: Float = 0.14f,
    val spillSuppression: Float = 0.45f,
    val showAlphaMatte: Boolean = false
)

@Serializable
enum class TrackingMode(val label: String) {
    FACE_LOCK("Auto Face"),
    PATCH_2D("Object Patch")
}

@Serializable
enum class TrackingTargetType(val label: String) {
    FACE("Face"),
    SUBJECT("Subject")
}

@Serializable
enum class TrackingSelectionMode(val label: String) {
    AUTO("Auto"),
    MANUAL("Manual")
}

@Serializable
enum class AutoReframePacing(
    val label: String,
    val smoothingAlpha: Float,
    val deadZoneFraction: Float
) {
    LOCKED("Locked", smoothingAlpha = 0.09f, deadZoneFraction = 0.085f),
    SMOOTH_CINEMA("Smooth Cinema", smoothingAlpha = 0.20f, deadZoneFraction = 0.040f),
    DYNAMIC_ACTION("Dynamic Action", smoothingAlpha = 0.48f, deadZoneFraction = 0.015f)
}

@Serializable
data class MotionTrackBinding(
    val sourceVideoClipId: String,
    val mode: TrackingMode = TrackingMode.PATCH_2D,
    val targetBoxLeft: Float = 0.38f,
    val targetBoxTop: Float = 0.38f,
    val targetBoxRight: Float = 0.62f,
    val targetBoxBottom: Float = 0.62f,
    val smoothness: Float = 0.55f,
    val pinPosition: Boolean = true,
    val pinScale: Boolean = true,
    val targetType: TrackingTargetType = TrackingTargetType.FACE,
    val selectionMode: TrackingSelectionMode = TrackingSelectionMode.MANUAL
)

@Serializable
enum class PrivacyBlurShape(val label: String) {
    RECTANGLE("Rect"),
    ELLIPSE("Ellipse")
}

@Serializable
enum class PrivacyBlurStyle(val label: String) {
    MOSAIC("Mosaic"),
    GAUSSIAN("Gaussian")
}

@Serializable
data class PrivacyBlurKeyframe(
    val timeOffsetUs: Long,
    val centerX: Float,
    val centerY: Float,
    val width: Float,
    val height: Float
)

@Serializable
data class PrivacyBlurRegion(
    val id: String,
    val label: String = "Blur 1",
    val shape: PrivacyBlurShape = PrivacyBlurShape.ELLIPSE,
    val style: PrivacyBlurStyle = PrivacyBlurStyle.MOSAIC,
    val intensity: Float = 0.72f,
    val feather: Float = 0.18f,
    val centerX: Float = 0.5f,
    val centerY: Float = 0.5f,
    val width: Float = 0.24f,
    val height: Float = 0.24f,
    val enabled: Boolean = true,
    val keyframes: List<PrivacyBlurKeyframe> = emptyList()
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
    val audioEnhancement: AudioEnhancementSpec = AudioEnhancementSpec(),
    val colorGrade: ColorGradeSpec = ColorGradeSpec(),
    val sourceVideoClipId: String? = null,
    val linkedAudioClipId: String? = null,
    val audioDetached: Boolean = false,
    val offsetMs: Long = 0L,
    val waveformCacheKey: String? = null,
    // Phase 17 Image & Graphic Studio properties
    val imageMaskShape: ImageMaskShape = ImageMaskShape.NONE,
    val borderWidthDp: Float = 0f,
    val borderColorHex: Long = 0xFFFFFFFF,
    val backgroundColorHex: Long? = null,
    val blendTintHex: Long? = null,
    val kenBurnsPreset: KenBurnsPreset = KenBurnsPreset.NONE,
    // Rich Text Overlay styling & Multi-Track Transitions
    val textStyle: TextOverlayStyleSpec = TextOverlayStyleSpec(),
    val inTransition: ClipTransitionSpec = ClipTransitionSpec(),
    val outTransition: ClipTransitionSpec = ClipTransitionSpec(),
    // Phase 14 Animated Doodle Overlay
    val doodleSpec: DoodleLayerSpec? = null,
    // Meta Edits parity: Cutout, Restyle, Beat Sync markers, 60 Motion Recipes
    val cutout: ClipCutoutSpec = ClipCutoutSpec(),
    val restylePresetId: String? = null,
    val restyleIntensity: Float = 0.85f,
    val beatMarkersUs: List<Long> = emptyList(),
    val motionRecipeId: String? = null,
    val motionRecipeIntensity: Float = 0.85f,
    val motionRecipeSpeed: Float = 1.0f,
    // Multi-point Speed Ramping Curve with optional smooth frame blending
    val speedRampPresetName: String? = null,
    val speedRampPoints: List<SpeedRampPoint> = emptyList(),
    val speedRampOpticalBlend: Boolean = true,
    // Phase 1 Pro Compositing: Blend Modes, Parametric Video Masking, Chroma Key
    val blendMode: ClipBlendMode = ClipBlendMode.NORMAL,
    val videoMask: VideoMaskSpec = VideoMaskSpec(),
    val chromaKey: ChromaKeySpec = ChromaKeySpec(),
    // Phase 2 Essential Clip Tools: Reverse & Freeze metadata
    val isReversed: Boolean = false,
    val reversedAssetPath: String? = null,
    val isFreezeFrame: Boolean = false,
    // Phase 4 Motion Tracking & Tracked Privacy Blur / Mosaic
    val motionTrackBinding: MotionTrackBinding? = null,
    val privacyBlurRegions: List<PrivacyBlurRegion> = emptyList(),
    // Phase 5 Compound / Nested Clips
    val compoundSpecId: String? = null
)

@Serializable
enum class TimelineTrimMode(val label: String) {
    NORMAL("Normal"),
    SLIP("Slip"),
    SLIDE("Slide")
}

@Serializable
data class CompoundClipSpec(
    val id: String,
    val name: String,
    val innerTracks: List<EditorTrack>,
    val durationUs: Long,
    val accentColorHex: Long = 0xFF14B8A6L
)

@Serializable
enum class TimelineMarkerType(val label: String) {
    CHAPTER("Chapter"),
    BEAT("Beat"),
    NOTE("Note")
}

@Serializable
data class TimelineMarker(
    val id: String,
    val timeUs: Long,
    val label: String = "",
    val colorHex: Long = 0xFFF5C451L,
    val type: TimelineMarkerType = TimelineMarkerType.CHAPTER
)

@Serializable
data class SpeedRampPoint(
    val positionFraction: Float,
    val speedMultiplier: Float
)

@Serializable
data class EditorTrack(
    val id: String,
    val name: String,
    val type: TrackType,
    val clips: List<EditorClip> = emptyList(),
    val visible: Boolean = true,
    val locked: Boolean = false,
    val muted: Boolean = false,
    val zOrder: Int? = null
)

@Serializable
data class ProjectExportSettings(
    val codecName: String = "H264",
    val resolution: ExportResolution = ExportResolution.FHD_1080P,
    val fps: Int = 30,
    val bitrateTierName: String = "HIGH",
    val customVideoBitrateMbps: Float? = null,
    val audioBitrateKbps: Int = 192,
    val hdrEnabled: Boolean = false,
    val burnInSubtitles: Boolean = true,
    val includeCleanedAudio: Boolean = true,
    val autoSaveToGallery: Boolean = true
)

@Serializable
data class EditorProject(
    val id: String,
    val name: String,
    val notes: String = "",
    val folderName: String = "",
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
    val customColorPresets: List<CustomColorPreset> = emptyList(),
    val appliedPresetId: String? = null,
    val isFavorite: Boolean = false,
    val status: ProjectStatus = ProjectStatus.DRAFT,
    val projectThumbnailPath: String? = null,
    val exportThumbnailPath: String? = null,
    val coverTitle: String = "",
    val coverStyleId: String = "minimal",
    val coverAccentColorHex: Long = 0xFFFFFFFFL,
    val coverFrameUs: Long = 0L,
    val exportSettings: ProjectExportSettings = ProjectExportSettings(),
    val links: List<ProjectLinkSpec> = emptyList(),
    val activeFrame: CameraFrameCustomization? = null,
    val splitCollage: MultiPanelState? = null,
    val canvasBackground: CanvasBackgroundSpec = CanvasBackgroundSpec(),
    val screenDemo: ScreenDemoSpec = ScreenDemoSpec(),
    val depthTypography: DepthTypographySpec = DepthTypographySpec(),
    val depthTypographyItems: List<DepthTypographySpec> = emptyList(),
    val visualElements: List<com.kimo.core.visualelements.VisualElement> = emptyList(),
    val barsolShaderCues: List<com.kimo.core.rendering.BarsolShaderCueSpec> = emptyList(),
    val barsolCurvedCaptions: List<com.kimo.core.rendering.CurvedCaptionCueSpec> = emptyList(),
    val barsolCardDecks: List<com.kimo.core.rendering.BarsolCardDeckSpec> = emptyList(),
    val barsolSilhouetteCards: List<com.kimo.core.rendering.BarsolSilhouetteCardSpec> = emptyList(),
    val barsolKineticCards: List<com.kimo.core.rendering.BarsolKineticTextCardSpec> = emptyList(),
    val subjectSafeZone: com.kimo.ai.inspector.SubjectSafeZone? = null,
    val markers: List<TimelineMarker> = emptyList(),
    val compoundClips: List<CompoundClipSpec> = emptyList(),
    val durationUs: Long = 0L,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    /**
     * Resolves all Depth Text layers in this project, staying backward compatible with
     * legacy single-spec projects that only populated [depthTypography].
     */
    fun effectiveDepthTypographyItems(): List<DepthTypographySpec> {
        if (depthTypographyItems.isNotEmpty()) return depthTypographyItems
        return if (depthTypography.enabled || depthTypography.headline.isNotBlank()) {
            listOf(depthTypography)
        } else {
            emptyList()
        }
    }

    /**
     * Updates a specific Depth Text layer by [DepthTypographySpec.id] (or appends it if new),
     * keeping [depthTypography] mirrored to the first enabled item for legacy callers.
     */
    fun withUpdatedDepthTypographyItem(spec: DepthTypographySpec): EditorProject {
        val current = effectiveDepthTypographyItems()
        val next = if (current.any { it.id == spec.id }) {
            current.map { if (it.id == spec.id) spec else it }
        } else {
            current + spec
        }
        val primary = next.firstOrNull { it.enabled } ?: next.firstOrNull() ?: spec
        return copy(
            depthTypography = primary,
            depthTypographyItems = next
        )
    }

    /**
     * Adds a new Depth Text layer with a guaranteed unique [DepthTypographySpec.id].
     */
    fun withAddedDepthTypographyItem(spec: DepthTypographySpec): EditorProject {
        val current = effectiveDepthTypographyItems()
        val existingIds = current.map { it.id }.toSet()
        val uniqueId = if (spec.id.isBlank() || spec.id in existingIds) {
            "depth_${System.currentTimeMillis()}_${current.size + 1}"
        } else {
            spec.id
        }
        val normalized = spec.copy(id = uniqueId, enabled = true)
        val next = current + normalized
        val primary = next.firstOrNull { it.enabled } ?: normalized
        return copy(
            depthTypography = primary,
            depthTypographyItems = next
        )
    }

    /**
     * Removes the Depth Text layer matching [id], clearing [depthTypography] when empty.
     */
    fun withRemovedDepthTypographyItem(id: String): EditorProject {
        val next = effectiveDepthTypographyItems().filterNot { it.id == id }
        val primary = next.firstOrNull { it.enabled } ?: next.firstOrNull() ?: DepthTypographySpec()
        return copy(
            depthTypography = primary,
            depthTypographyItems = next
        )
    }

    companion object {
        const val CURRENT_SCHEMA_VERSION = 3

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

@Serializable
enum class ProjectStatus(val label: String) {
    DRAFT("Draft"),
    IN_PROGRESS("Editing"),
    EXPORTED("Exported")
}

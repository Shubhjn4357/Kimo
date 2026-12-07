package com.kimo.feature.camera.domain.model

import androidx.compose.ui.graphics.Color
import com.kimo.core.audio.MusicMoodFilter
import com.kimo.core.audio.MusicSourceFilter
import com.kimo.core.audio.StudioMusicTrack
import com.kimo.core.model.AspectRatioPreset
import com.kimo.feature.camera.data.audio.CameraSoundConfig
import kotlinx.serialization.Serializable

enum class CameraLensFacing { FRONT, BACK }

enum class CameraCaptureMode(val label: String) {
    ACTION("Action"),
    SLOW_MO("Slow-Mo"),
    VIDEO("Video"),
    PHOTO("Photo"),
    PORTRAIT("Portrait");

    val isPortraitOrStudio: Boolean
        get() = this == PORTRAIT

    val isStillCaptureMode: Boolean
        get() = this == PHOTO || this == PORTRAIT
}

@Serializable
enum class StudioPortraitMode(
    val label: String,
    val shortTag: String,
    val description: String,
    val monochrome: Boolean = false,
    val highKey: Boolean = false,
    val warmth: Float = 0f,
    val contrastBoost: Float = 0f,
    val spotlightFalloff: Float = 0f,
    val stageBlackBackdrop: Boolean = false,
    val cutoutBackdrop: Boolean = false,
    val colorPopSubject: Boolean = false,
    val cinematicBokehDiscs: Boolean = false,
    val rimGlowHalo: Boolean = false
) {
    NATURAL("Natural", "NAT", "Natural optical depth bokeh"),
    STUDIO_LIGHT("Studio", "STU", "Balanced bright studio key fill", contrastBoost = 0.08f, spotlightFalloff = 0.22f),
    CONTOUR_LIGHT("Contour", "CON", "Sculpted directional highlights & jaw shadow", contrastBoost = 0.16f, spotlightFalloff = 0.44f),
    STAGE_LIGHT("Stage", "STAGE", "Full-color subject spotlight on pure black stage", contrastBoost = 0.14f, spotlightFalloff = 0.88f, stageBlackBackdrop = true),
    STAGE_MONO("Stage Mono", "MONO", "Classic B&W subject on pure black stage", monochrome = true, contrastBoost = 0.24f, spotlightFalloff = 0.90f, stageBlackBackdrop = true),
    HIGH_KEY_MONO("High-Key", "HI-KEY", "Editorial monochrome on luminous white backdrop", monochrome = true, highKey = true, contrastBoost = 0.14f, spotlightFalloff = 0.20f),
    STUDIO_CUTOUT("Cutout", "CUT", "Clean isolated subject over studio color backdrop", contrastBoost = 0.06f, cutoutBackdrop = true),
    COLOR_POP("Color Pop", "POP", "Full-color subject over monochrome cinema backdrop", contrastBoost = 0.10f, colorPopSubject = true),
    CINEMATIC_BOKEH("Bokeh", "BOKEH", "Creamy anamorphic bokeh with specular highlight discs", warmth = 0.06f, contrastBoost = 0.06f, cinematicBokehDiscs = true),
    DARKROOM_FOCUS("Rim Glow", "RIM", "Warm editorial rim glow & darkroom depth focus", warmth = 0.12f, contrastBoost = 0.16f, spotlightFalloff = 0.56f, rimGlowHalo = true)
}

enum class CameraFlashMode(val label: String) {
    OFF("Off"),
    ON("On"),
    AUTO("Auto"),
    TORCH("Torch")
}

enum class CameraTool(val label: String) {
    MUSIC("Music"),
    GREEN_SCREEN("Green Screen"),
    TIMER("Timer"),
    SPEED("Speed"),
    TELEPROMPTER("Teleprompter"),
    FILTERS("Filters"),
    RETOUCH("Retouch"),
    EFFECTS("Effects")
}

@Serializable
enum class CameraResolution(val label: String, val shortHeight: Int, val estimatedMbps: Float) {
    HD_720P("720p", 720, 8f),
    FHD_1080P("1080p", 1080, 16f),
    QHD_1440P("2K", 1440, 28f),
    UHD_4K("4K", 2160, 48f),
    UHD_8K("8K", 4320, 96f)
}

@Serializable
enum class CameraColorMode(val label: String) {
    SDR("SDR"),
    HDR("HDR10")
}

@Serializable
enum class CameraMicSource(val label: String) {
    DEFAULT("Auto Mic"),
    UNPROCESSED("Raw / Studio"),
    VOICE_RECOGNITION("Voice Focus"),
    CAMCORDER("Camcorder")
}

@Serializable
enum class CameraSpeedMode(
    val multiplier: Float,
    val label: String,
    val captureNote: String
) {
    SLOW_0_25X(0.25f, "0.25x", "Ultra slow-motion playback (4x slower)"),
    SLOW_0_5X(0.5f, "0.5x", "Smooth slow-motion (2x slower)"),
    NORMAL_1X(1.0f, "1x", "Standard real-time speed"),
    FAST_2X(2.0f, "2x", "Accelerated recording (2x faster)"),
    FAST_3X(3.0f, "3x", "Hyperlapse speed (3x faster)")
}

@Serializable
enum class TimerCountdownMode(val seconds: Int, val label: String) {
    OFF(0, "Off"),
    SEC_3(3, "3s"),
    SEC_5(5, "5s"),
    SEC_10(10, "10s"),
    CUSTOM(7, "Custom")
}

@Serializable
enum class CameraAudioMixMode(val label: String) {
    MIC_ONLY("Mic Only"),
    MIC_AND_MUSIC("Mic + Music"),
    MUSIC_ONLY("Music Only")
}

@Serializable
data class CameraQualityConfig(
    val resolution: CameraResolution = CameraResolution.FHD_1080P,
    val fps: Int = 30,
    val colorMode: CameraColorMode = CameraColorMode.SDR,
    val videoStabilizationEnabled: Boolean = true,
    val horizontalLockEnabled: Boolean = false,
    val showGrid: Boolean = true,
    val showLevelIndicator: Boolean = false,
    val recordAudio: Boolean = true,
    val micSource: CameraMicSource = CameraMicSource.UNPROCESSED,
    val aspectRatio: AspectRatioPreset = AspectRatioPreset.PORTRAIT_9_16,
    val maxDurationSeconds: Int = 0, // 0 = Unlimited
    val saveToGalleryCopy: Boolean = true,
    val saveLocationLabel: String = "Gallery & Studio"
) {
    /**
     * Estimates megabytes required for a recording of [durationSeconds] (defaults to 60s when unlimited).
     */
    fun estimateMegabytes(durationSeconds: Int = maxDurationSeconds): Long {
        val sampleSeconds = if (durationSeconds <= 0) 60 else durationSeconds
        val fpsScale = when {
            fps >= 120 -> 2.15f
            fps >= 60 -> 1.45f
            fps <= 24 -> 0.85f
            else -> 1.0f
        }
        val hdrScale = if (colorMode == CameraColorMode.HDR) 1.25f else 1.0f
        val effectiveMbps = resolution.estimatedMbps * fpsScale * hdrScale
        val megabytes = (effectiveMbps / 8f) * sampleSeconds.coerceAtLeast(1)
        return megabytes.toLong().coerceAtLeast(2L)
    }
}

data class CameraZoomStop(
    val label: String,
    val ratio: Float,
    val isOpticalEquivalent: Boolean
)

data class CameraCapabilities(
    val hasBackCamera: Boolean = true,
    val hasFrontCamera: Boolean = true,
    val hasUltraWideLens: Boolean = false,
    val hasFlashUnit: Boolean = false,
    val supportsScreenFlash: Boolean = true,
    val minZoomRatio: Float = 1.0f,
    val maxZoomRatio: Float = 4.0f,
    val zoomStops: List<CameraZoomStop> = listOf(
        CameraZoomStop("1x", 1.0f, true),
        CameraZoomStop("2x", 2.0f, false)
    ),
    val supportedResolutions: List<CameraResolution> = listOf(
        CameraResolution.HD_720P,
        CameraResolution.FHD_1080P
    ),
    val supportedFps: List<Int> = listOf(30),
    val highSpeedFpsOptions: List<Int> = emptyList(),
    val supportsHdr: Boolean = false,
    val supportsVideoStabilization: Boolean = false,
    val exposureRangeMin: Int = -6,
    val exposureRangeMax: Int = 6,
    val exposureStepEv: Float = 0.33f
) {
    val maxSlowMoFps: Int
        get() = (highSpeedFpsOptions + supportedFps.filter { it >= 60 }).maxOrNull() ?: 30

    /**
     * Ordered selectable FPS stops shown in Slow-Mo mode (always at least 2 options so
     * users can toggle Slow-Mo pacing reliably on every device, including 60fps-only and 30fps devices).
     */
    val slowMoFpsOptions: List<Int>
        get() {
            val hwHigh = (highSpeedFpsOptions + supportedFps.filter { it >= 60 }).distinct().sorted()
            return when {
                hwHigh.size >= 2 -> hwHigh
                hwHigh.size == 1 -> (listOf(30) + hwHigh).distinct().sorted()
                else -> listOf(30, 60)
            }
        }

    val supportsHardwareSlowMo: Boolean
        get() = maxSlowMoFps >= 60

    fun slowMoPlaybackMultiplier(captureFps: Int = maxSlowMoFps): Float {
        return when {
            captureFps >= 240 -> 0.25f
            captureFps >= 120 -> 0.25f
            captureFps >= 60 -> 0.5f
            else -> 0.5f
        }
    }

    companion object {
        fun buildZoomStops(
            minZoom: Float,
            maxZoom: Float,
            physicalOpticalRatios: List<Float> = emptyList(),
            forceIncludeUltraWideStop: Boolean = false
        ): List<CameraZoomStop> {
            val effectiveMin = if (forceIncludeUltraWideStop) minOf(minZoom, 0.5f) else minZoom
            val safeMin = effectiveMin.coerceAtLeast(0.1f)
            val safeMax = maxZoom.coerceAtLeast(safeMin)
            val wideLabel = when {
                safeMin <= 0.55f -> "0.5x"
                safeMin < 0.88f -> String.format(java.util.Locale.US, "%.1fx", safeMin)
                else -> "0.5x"
            }
            val wideRatio = if (safeMin <= 0.55f) 0.5f.coerceAtLeast(safeMin) else if (safeMin < 0.88f) safeMin else 0.5f

            val candidates = listOf(
                Triple(wideLabel, wideRatio, safeMin < 0.92f || forceIncludeUltraWideStop),
                Triple("1x", 1.0f, true),
                Triple("2x", 2.0f, safeMax >= 4.0f),
                Triple("3x", 3.0f, safeMax >= 6.0f),
                Triple("5x", 5.0f, safeMax >= 10.0f)
            )
            val stops = mutableListOf<CameraZoomStop>()
            for ((label, ratio, fallbackOptical) in candidates) {
                if (ratio >= safeMin - 0.05f && ratio <= safeMax + 0.05f) {
                    val clamped = ratio.coerceIn(safeMin, safeMax)
                    if (stops.none { kotlin.math.abs(it.ratio - clamped) < 0.15f }) {
                        val isHardwareOptical = if (physicalOpticalRatios.isNotEmpty()) {
                            physicalOpticalRatios.any { optical ->
                                kotlin.math.abs(optical - clamped) <= (clamped * 0.12f).coerceAtLeast(0.08f)
                            } || kotlin.math.abs(clamped - 1.0f) < 0.05f || (forceIncludeUltraWideStop && clamped < 0.8f)
                        } else {
                            fallbackOptical
                        }
                        stops.add(CameraZoomStop(label, clamped, isHardwareOptical))
                    }
                }
            }
            if (stops.isEmpty()) {
                stops.add(CameraZoomStop("1x", 1.0f.coerceIn(safeMin, safeMax), true))
            }
            return stops
        }
    }
}

enum class CameraFilterCategory(val label: String) {
    NATURAL("Natural"),
    CINEMATIC("Cinematic"),
    WARM("Warm"),
    COOL("Cool"),
    VINTAGE("Vintage"),
    PORTRAIT("Portrait"),
    BLACK_AND_WHITE("B&W"),
    TRAVEL("Travel"),
    NIGHT("Night"),
    PROFESSIONAL("Pro")
}

data class CameraFilterPreset(
    val id: String,
    val name: String,
    val category: CameraFilterCategory,
    val exposure: Float = 0f,
    val contrast: Float = 1f,
    val saturation: Float = 1f,
    val warmth: Float = 0f, // -1 cool .. +1 warm
    val tint: Float = 0f,
    val vignette: Float = 0f,
    val previewSwatchHex: Long = 0xFF3A3F4B
)

object CameraFilterCatalog {
    val NONE = CameraFilterPreset("none", "Original", CameraFilterCategory.NATURAL, previewSwatchHex = 0xFF2B2F38)

    val presets: List<CameraFilterPreset> = listOf(
        NONE,
        CameraFilterPreset("nat_crisp", "Crisp Day", CameraFilterCategory.NATURAL, contrast = 1.06f, saturation = 1.05f, previewSwatchHex = 0xFF4C6E63),
        CameraFilterPreset("nat_soft", "Soft Daylight", CameraFilterCategory.NATURAL, exposure = 0.06f, contrast = 0.96f, warmth = 0.08f, previewSwatchHex = 0xFF7B8E85),
        CameraFilterPreset("cin_teal", "Teal & Amber", CameraFilterCategory.CINEMATIC, contrast = 1.16f, saturation = 1.12f, warmth = -0.10f, vignette = 0.25f, previewSwatchHex = 0xFF1D5B6B),
        CameraFilterPreset("cin_anamorphic", "Blockbuster", CameraFilterCategory.CINEMATIC, exposure = -0.05f, contrast = 1.20f, saturation = 0.92f, warmth = 0.06f, vignette = 0.30f, previewSwatchHex = 0xFF2C3E50),
        CameraFilterPreset("warm_golden", "Golden Hour", CameraFilterCategory.WARM, exposure = 0.08f, saturation = 1.14f, warmth = 0.32f, previewSwatchHex = 0xFFB8743B),
        CameraFilterPreset("warm_honey", "Amber Glow", CameraFilterCategory.WARM, contrast = 1.06f, saturation = 1.08f, warmth = 0.24f, vignette = 0.14f, previewSwatchHex = 0xFF9E5A28),
        CameraFilterPreset("cool_nordic", "Nordic Mist", CameraFilterCategory.COOL, contrast = 1.04f, saturation = 0.88f, warmth = -0.26f, previewSwatchHex = 0xFF3E6482),
        CameraFilterPreset("cool_arctic", "Cobalt Clean", CameraFilterCategory.COOL, exposure = 0.04f, contrast = 1.10f, warmth = -0.20f, previewSwatchHex = 0xFF29567A),
        CameraFilterPreset("vint_kodak", "Film 400", CameraFilterCategory.VINTAGE, exposure = 0.03f, contrast = 1.08f, saturation = 0.86f, warmth = 0.18f, vignette = 0.28f, previewSwatchHex = 0xFF8C6B49),
        CameraFilterPreset("vint_retro", "70s Warmth", CameraFilterCategory.VINTAGE, contrast = 0.94f, saturation = 0.78f, warmth = 0.28f, tint = 0.08f, vignette = 0.32f, previewSwatchHex = 0xFF7D5D46),
        CameraFilterPreset("port_glow", "Studio Skin", CameraFilterCategory.PORTRAIT, exposure = 0.07f, contrast = 1.03f, saturation = 1.04f, warmth = 0.10f, previewSwatchHex = 0xFF9F7062),
        CameraFilterPreset("port_editorial", "Editorial", CameraFilterCategory.PORTRAIT, contrast = 1.12f, saturation = 0.90f, vignette = 0.18f, previewSwatchHex = 0xFF6B5350),
        CameraFilterPreset("bw_noir", "Noir Mono", CameraFilterCategory.BLACK_AND_WHITE, contrast = 1.28f, saturation = 0f, vignette = 0.30f, previewSwatchHex = 0xFF242424),
        CameraFilterPreset("bw_silver", "Silver Halide", CameraFilterCategory.BLACK_AND_WHITE, exposure = 0.04f, contrast = 1.12f, saturation = 0f, previewSwatchHex = 0xFF525252),
        CameraFilterPreset("trav_coast", "Coastal Pop", CameraFilterCategory.TRAVEL, contrast = 1.10f, saturation = 1.22f, warmth = 0.06f, previewSwatchHex = 0xFF237A8B),
        CameraFilterPreset("trav_desert", "Canyon Sun", CameraFilterCategory.TRAVEL, contrast = 1.08f, saturation = 1.14f, warmth = 0.22f, previewSwatchHex = 0xFFA66037),
        CameraFilterPreset("night_neon", "Midnight Neon", CameraFilterCategory.NIGHT, exposure = 0.12f, contrast = 1.18f, saturation = 1.18f, warmth = -0.14f, previewSwatchHex = 0xFF392B6E),
        CameraFilterPreset("night_lowlight", "Low-Light Lift", CameraFilterCategory.NIGHT, exposure = 0.18f, contrast = 1.05f, saturation = 0.96f, previewSwatchHex = 0xFF25324B),
        CameraFilterPreset("pro_rec709", "Rec.709 Neutral", CameraFilterCategory.PROFESSIONAL, contrast = 1.05f, saturation = 1.0f, previewSwatchHex = 0xFF3D4856),
        CameraFilterPreset("pro_log", "Flat Log Prep", CameraFilterCategory.PROFESSIONAL, contrast = 0.88f, saturation = 0.85f, previewSwatchHex = 0xFF5A616C),
        CameraFilterPreset("cin_disco", "Disco", CameraFilterCategory.NIGHT, exposure = 0.04f, contrast = 1.15f, saturation = 1.16f, warmth = -0.10f, tint = 0.22f, vignette = 0.16f, previewSwatchHex = 0xFF8B738F),
        CameraFilterPreset("pro_leica", "Leica", CameraFilterCategory.PROFESSIONAL, exposure = 0.02f, contrast = 1.18f, saturation = 0.90f, warmth = -0.06f, vignette = 0.22f, previewSwatchHex = 0xFF7C92AE),
        CameraFilterPreset("vint_dvcam", "DV Cam", CameraFilterCategory.VINTAGE, contrast = 1.08f, saturation = 0.84f, warmth = 0.14f, vignette = 0.24f, previewSwatchHex = 0xFF544842),
        CameraFilterPreset("cin_studio_teal", "Studio Teal", CameraFilterCategory.CINEMATIC, contrast = 1.14f, saturation = 1.06f, warmth = -0.22f, tint = -0.06f, vignette = 0.18f, previewSwatchHex = 0xFF14647B),
        CameraFilterPreset("night_tokyo", "Tokyo Neon", CameraFilterCategory.NIGHT, exposure = 0.08f, contrast = 1.22f, saturation = 1.24f, warmth = -0.16f, tint = 0.18f, vignette = 0.20f, previewSwatchHex = 0xFF4A2C7A),
        CameraFilterPreset("port_velvet_peach", "Velvet Peach", CameraFilterCategory.PORTRAIT, exposure = 0.06f, contrast = 0.98f, saturation = 1.08f, warmth = 0.18f, tint = 0.06f, previewSwatchHex = 0xFFC07F6B),
        CameraFilterPreset("trav_emerald_dusk", "Emerald Dusk", CameraFilterCategory.TRAVEL, exposure = -0.03f, contrast = 1.12f, saturation = 1.04f, warmth = -0.12f, tint = -0.10f, vignette = 0.20f, previewSwatchHex = 0xFF1E5E4F),
        CameraFilterPreset("vint_warm_matte", "Warm Matte", CameraFilterCategory.WARM, exposure = 0.04f, contrast = 0.92f, saturation = 0.90f, warmth = 0.22f, previewSwatchHex = 0xFFA27653),
        CameraFilterPreset("bw_high_key", "High Key", CameraFilterCategory.BLACK_AND_WHITE, exposure = 0.14f, contrast = 1.16f, saturation = 0f, previewSwatchHex = 0xFF8C9099)
    )

    fun byId(id: String?): CameraFilterPreset = presets.firstOrNull { it.id == id } ?: NONE
}

@Serializable
data class RetouchConfig(
    val enabled: Boolean = false,
    val skinSmoothing: Float = 0.25f,  // 0..1
    val brightness: Float = 0f,        // -0.35..0.35
    val exposure: Float = 0f,          // -0.35..0.35
    val contrast: Float = 0f,          // -0.30..0.30
    val colorBalance: Float = 0f       // -0.40..0.40
) {
    val isDefault: Boolean
        get() = !enabled || (
            skinSmoothing < 0.01f &&
                kotlin.math.abs(brightness) < 0.01f &&
                kotlin.math.abs(exposure) < 0.01f &&
                kotlin.math.abs(contrast) < 0.01f &&
                kotlin.math.abs(colorBalance) < 0.01f
            )
}

enum class CameraEffectKind(val label: String, val requiresOptionalModel: Boolean = false) {
    NONE("None"),
    SOFT_VIGNETTE("Cinema Vignette"),
    BG_BLUR("Background Blur"),
    GLOW_HALATION("Film Halation"),
    SUBTLE_GRAIN("35mm Grain"),
    SPLIT_TONE("Split Tone"),
    STUDIO_FRAME("Creator Frame")
}

@Serializable
data class CameraEffectSpec(
    val id: String = "none",
    val kind: CameraEffectKind = CameraEffectKind.NONE,
    val enabled: Boolean = false,
    val intensity: Float = 0.55f
)

enum class GreenScreenKeyColor(val label: String, val r: Float, val g: Float, val b: Float, val swatchHex: Long) {
    CHROMA_GREEN("Chroma Green", 0.0f, 0.82f, 0.22f, 0xFF00D138),
    STUDIO_BLUE("Studio Blue", 0.05f, 0.28f, 0.88f, 0xFF0D47E0),
    DARK_GREEN("Deep Green", 0.04f, 0.52f, 0.16f, 0xFF0A8529),
    CYAN_SCREEN("Cyan Screen", 0.05f, 0.72f, 0.78f, 0xFF0DB8C7)
}

@Serializable
data class GreenScreenConfig(
    val enabled: Boolean = false,
    val keyColor: GreenScreenKeyColor = GreenScreenKeyColor.CHROMA_GREEN,
    val threshold: Float = 0.36f,       // 0.05..0.85
    val edgeSoftness: Float = 0.14f,    // 0.01..0.45
    val spillSuppression: Float = 0.45f,// 0..1
    val useOfflinePersonSegmentation: Boolean = true,
    val backdropPresetId: String = "chroma_green",
    val backgroundUri: String? = null,
    val backgroundLocalPath: String? = null,
    val backgroundIsVideo: Boolean = false,
    val backgroundLabel: String = "Green Screen",
    val backgroundScale: Float = 1.0f,  // 0.5..2.5
    val backgroundOffsetX: Float = 0f,  // -0.5..0.5
    val backgroundOffsetY: Float = 0f,  // -0.5..0.5
    val subjectScale: Float = 1.0f,     // 0.5..2.2
    val subjectOffsetX: Float = 0f,     // -0.45..0.45
    val subjectOffsetY: Float = 0f,     // -0.45..0.45
    val customKeyColorHex: Long? = null,
    val customBackdropColorHex: Long? = null,
    val bgPlateLocked: Boolean = false
) {
    fun effectiveKeySwatchHex(): Long = customKeyColorHex ?: keyColor.swatchHex

    fun effectiveKeyRgb(): Triple<Float, Float, Float> {
        val custom = customKeyColorHex ?: return Triple(keyColor.r, keyColor.g, keyColor.b)
        val r = ((custom shr 16) and 0xFFL).toFloat() / 255f
        val g = ((custom shr 8) and 0xFFL).toFloat() / 255f
        val b = (custom and 0xFFL).toFloat() / 255f
        return Triple(r, g, b)
    }
}

data class GreenScreenBackdropPreset(
    val id: String,
    val label: String,
    val topHex: Long,
    val bottomHex: Long
)

object BuiltInGreenScreenBackdrops {
    val presets = listOf(
        GreenScreenBackdropPreset("chroma_green", "Green Screen", 0xFF00B140, 0xFF009A36),
        GreenScreenBackdropPreset("studio_neon", "Neon Studio", 0xFF1D2448, 0xFF0E111E),
        GreenScreenBackdropPreset("sunset_glow", "Sunset Glow", 0xFF832A51, 0xFF28162D),
        GreenScreenBackdropPreset("mint_desk", "Mint Studio", 0xFF124E4B, 0xFF0A1D24),
        GreenScreenBackdropPreset("arctic_sky", "Arctic Cyan", 0xFF154E7D, 0xFF0B1C2F),
        GreenScreenBackdropPreset("clean_white", "Soft White", 0xFFF1F5F9, 0xFFCBD5E1)
    )
    fun byId(id: String?): GreenScreenBackdropPreset = presets.firstOrNull { it.id == id } ?: presets.first()
}

@Serializable
data class CameraMusicConfig(
    val enabled: Boolean = false,
    val trackId: String? = null,
    val title: String = "",
    val localPath: String? = null,
    val sourceUri: String? = null,
    val durationMs: Long = 0L,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = 0L,
    val volume: Float = 0.65f,
    val fadeInMs: Long = 400L,
    val fadeOutMs: Long = 600L,
    val loop: Boolean = true,
    val offsetMs: Long = 0L,
    val mixMode: CameraAudioMixMode = CameraAudioMixMode.MIC_AND_MUSIC,
    val preserveSeparateAudioTrack: Boolean = true
)

@Serializable
enum class TeleprompterTextAlign(val label: String) {
    LEFT("Left"),
    CENTER("Center"),
    RIGHT("Right")
}

@Serializable
enum class TeleprompterScrollDirection(val label: String) {
    UP("Up"),
    DOWN("Down")
}

@Serializable
data class TeleprompterConfig(
    val visible: Boolean = false,
    val isExpanded: Boolean = true,
    val isEditing: Boolean = false,
    val scrollSpeedPxPerSec: Float = 42f,   // 12..140 px/s
    val fontSizeSp: Float = 24f,            // 14..46 sp
    val alignment: TeleprompterTextAlign = TeleprompterTextAlign.LEFT,
    val textColorHex: Long = 0xFFFFFFFF,
    val backgroundOpacity: Float = 0.72f,   // 0.15..0.95
    val verticalPositionFraction: Float = 0.04f, // 0.0 .. 0.55
    val horizontalOffsetFraction: Float = 0f,    // -0.25 .. 0.25
    val lineSpacingMultiplier: Float = 1.35f,    // 1.05..2.0
    val widthFraction: Float = 0.92f,       // 0.52..1.0
    val heightDp: Float = 176f,             // 110..340 dp
    val scrollDirection: TeleprompterScrollDirection = TeleprompterScrollDirection.UP,
    val mirrorMode: Boolean = false,
    val countdownBeforeScrollSec: Int = 0,
    val autoScrollDuringRecording: Boolean = true,
    val voiceFollowingEnabled: Boolean = false,
    val highlightReadingLine: Boolean = true
)

data class TeleprompterScript(
    val id: String,
    val title: String,
    val body: String,
    val category: String = "Talking Head",
    val isFavorite: Boolean = false,
    val lastScrollOffsetPx: Float = 0f,
    val updatedAtMs: Long = System.currentTimeMillis()
)

data class RecordedTake(
    val id: String,
    val filePath: String,
    val rawAudioPath: String? = null,
    val thumbnailPath: String? = null,
    val durationMs: Long = 0L,
    val width: Int = 1080,
    val height: Int = 1920,
    val fps: Int = 30,
    val speedMultiplier: Float = 1.0f,
    val filterId: String? = null,
    val hasGreenScreen: Boolean = false,
    val musicTitle: String? = null,
    val musicPath: String? = null,
    val musicVolume: Float = 0.65f,
    val preserveSeparateAudioTrack: Boolean = true,
    val fileSizeBytes: Long = 0L,
    val lensFacing: CameraLensFacing = CameraLensFacing.FRONT,
    val isProcessing: Boolean = false,
    val createdAtMs: Long = System.currentTimeMillis(),
    val trimStartMs: Long = 0L,
    val trimEndMs: Long? = null,
    val galleryUri: String? = null
) {
    val effectiveDurationMs: Long
        get() {
            val end = (trimEndMs ?: durationMs).coerceIn(0L, durationMs.coerceAtLeast(0L))
            val start = trimStartMs.coerceIn(0L, end)
            return (end - start).coerceAtLeast(if (durationMs > 0L) 250L else 0L)
        }
}

data class StoryboardScene(
    val id: String,
    val projectId: String? = null,
    val orderIndex: Int = 0,
    val title: String,
    val notes: String = "",
    val scriptText: String = "",
    val recordingInstructions: String = "",
    val targetDurationSec: Int = 10,
    val isCompleted: Boolean = false,
    val recordedClipId: String? = null,
    val updatedAtMs: Long = System.currentTimeMillis()
)

data class TitleCardSpec(
    val id: String,
    val title: String,
    val subtitle: String,
    val backgroundHex: Long,
    val accentHex: Long,
    val animationLabel: String,
    val durationSec: Int = 3,
    val textColorHex: Long = 0xFFFFFFFFL,
    val scale: Float = 1.0f
)

object BuiltInTitleCards {
    val cards = listOf(
        TitleCardSpec("tc_minimal", "Minimal Opener", "Clean bold headline", 0xFF10131A, 0xFF3B82F6, "Slide Up"),
        TitleCardSpec("tc_chapter", "Chapter Slate", "01 • Step-by-Step", 0xFF171321, 0xFFA855F7, "Fade Scale"),
        TitleCardSpec("tc_hook", "Creator Hook", "Watch till the end", 0xFF1F1215, 0xFFEF4444, "Pop In"),
        TitleCardSpec("tc_outro", "Call To Action", "Save & Follow", 0xFF0E1B1A, 0xFF10B981, "Kinetic Reveal")
    )
}

data class CreatorIdea(
    val id: String,
    val title: String,
    val body: String,
    val kind: String = "IDEA",
    val isFavorite: Boolean = false,
    val linkedAssetPath: String? = null,
    val stickyColorHex: Long = 0xFFC5B9FFL,
    val collectionName: String = "General",
    val stickyOverlayNote: String = "",
    val isPinned: Boolean = false,
    val updatedAtMs: Long = System.currentTimeMillis()
)

enum class RecordingPhase {
    IDLE,
    COUNTDOWN,
    RECORDING,
    PAUSED,
    PROCESSING
}

data class FocusTapIndicator(
    val xFraction: Float,
    val yFraction: Float,
    val timestampMs: Long,
    val isAeAfLocked: Boolean = false
)

/**
 * iPhone-inspired 2D Photographic Style control pad state:
 * - [tone]: Y-axis (-1f deep moody shadows .. +1f airy bright midtones)
 * - [color]: X-axis (-1f muted editorial .. +1f rich vibrant undertone)
 * - [skinProtection]: attenuates saturation/undertone shifts on YCbCr-detected skin pixels (0..1)
 */
@androidx.compose.runtime.Immutable
data class PhotographicStylePadConfig(
    val tone: Float = 0f,
    val color: Float = 0f,
    val skinProtection: Float = 0.72f
) {
    val isActive: Boolean
        get() = kotlin.math.abs(tone) > 0.02f || kotlin.math.abs(color) > 0.02f
}

/**
 * Lock-free face landmark state mapped to OpenGL bottom-up UV coordinates (`0..1`)
 * for single-pass Snapchat-style facial warp, skin smoothing, and AR overlays.
 */
@androidx.compose.runtime.Immutable
data class SnapFaceState(
    val hasFace: Boolean = false,
    val leftEyeX: Float = 0.42f,
    val leftEyeY: Float = 0.62f,
    val rightEyeX: Float = 0.58f,
    val rightEyeY: Float = 0.62f,
    val noseX: Float = 0.50f,
    val noseY: Float = 0.56f,
    val mouthX: Float = 0.50f,
    val mouthY: Float = 0.48f,
    val chinY: Float = 0.40f,
    val eyeDistance: Float = 0.16f,
    val headRollRad: Float = 0f,
    val smileProb: Float = 0f
) {
    companion object {
        val NONE = SnapFaceState()
    }
}

enum class CameraArLensPreset(
    val id: String,
    val label: String,
    val badge: String,
    val accentHex: Long,
    val eyeScale: Float,
    val jawSlim: Float,
    val smoothSkin: Float,
    val overlayKind: Float // 0=none, 1=neon shades, 2=rose blush, 3=golden sparkle, 4=cyber visor
) {
    NONE("ar_none", "Normal", "OFF", 0xFFFFFFFFL, 0f, 0f, 0f, 0f),
    SILK_SKIN("ar_silk", "Glow Skin", "GLOW", 0xFFFFD8A8L, 0.14f, 0.12f, 0.78f, 0f),
    BIG_EYES("ar_anime", "Big Eyes", "EYES", 0xFF7DD3FCL, 0.36f, 0.20f, 0.45f, 0f),
    SLIM_SCULPT("ar_sculpt", "Sculpt", "SLIM", 0xFFF9A8D4L, 0.18f, 0.38f, 0.55f, 0f),
    NEON_SHADES("ar_shades", "Neon Shades", "SHADES", 0xFF38BDF8L, 0.08f, 0.12f, 0.35f, 1f),
    ROSE_BLUSH("ar_blush", "Rose Blush", "BLUSH", 0xFFFB7185L, 0.22f, 0.18f, 0.62f, 2f),
    GOLDEN_SPARKLE("ar_sparkle", "Gold Spark", "SPARK", 0xFFFBBF24L, 0.18f, 0.14f, 0.52f, 3f),
    CYBER_VISOR("ar_cyber", "Cyber Visor", "CYBER", 0xFFA78BFAL, 0.10f, 0.20f, 0.25f, 4f);

    val requiresFaceTracking: Boolean
        get() = this != NONE
}

data class CameraUiState(
    val cameraPermissionGranted: Boolean = false,
    val cameraPermissionPermanentlyDenied: Boolean = false,
    val audioPermissionGranted: Boolean = false,
    val cameraAvailable: Boolean = true,
    val micAvailable: Boolean = true,
    val isCameraReady: Boolean = false,
    val lensFacing: CameraLensFacing = CameraLensFacing.FRONT,
    val flashMode: CameraFlashMode = CameraFlashMode.OFF,
    val screenFlashActive: Boolean = false,
    val nightBoostEnabled: Boolean = false,
    val zoomRatio: Float = 1.0f,
    val exposureIndex: Int = 0,
    val focusIndicator: FocusTapIndicator? = null,
    val deviceTiltDegrees: Float = 0f,
    val capabilities: CameraCapabilities = CameraCapabilities(),
    val quality: CameraQualityConfig = CameraQualityConfig(),
    val activeTool: CameraTool? = null,
    val showSettingsSheet: Boolean = false,
    val showStoryboardSheet: Boolean = false,
    val showClipReviewSheet: Boolean = false,
    val recordingPhase: RecordingPhase = RecordingPhase.IDLE,
    val isHandsFreeLocked: Boolean = false,
    val countdownRemainingSec: Int = 0,
    val recordingDurationMs: Long = 0L,
    val timerMode: TimerCountdownMode = TimerCountdownMode.OFF,
    val customTimerSeconds: Int = 7,
    val timerAudioTickEnabled: Boolean = true,
    val timerHapticTickEnabled: Boolean = true,
    val speedMode: CameraSpeedMode = CameraSpeedMode.NORMAL_1X,
    val activeFilterId: String = CameraFilterCatalog.NONE.id,
    val filterIntensity: Float = 0.85f,
    val photographicStyle: PhotographicStylePadConfig = PhotographicStylePadConfig(),
    val favoriteFilterIds: Set<String> = emptySet(),
    val retouch: RetouchConfig = RetouchConfig(),
    val activeEffect: CameraEffectSpec = CameraEffectSpec(),
    val activeArLens: CameraArLensPreset = CameraArLensPreset.NONE,
    val activeOpenerId: String? = null,
    val customOpenerTitle: String = "",
    val customOpenerSubtitle: String = "",
    val customOpenerDurationSec: Int? = null,
    val customOpenerTextColorHex: Long? = null,
    val customOpenerAccentHex: Long? = null,
    val customOpenerScale: Float = 1.0f,
    val showOpenerEditDrawer: Boolean = false,
    val openerEditFocusSubtitle: Boolean = false,
    val greenScreen: GreenScreenConfig = GreenScreenConfig(),
    val music: CameraMusicConfig = CameraMusicConfig(),
    val isMusicPreviewPlaying: Boolean = false,
    val teleprompter: TeleprompterConfig = TeleprompterConfig(),
    val teleprompterScrolling: Boolean = false,
    val teleprompterScrollResetNonce: Int = 0,
    val activeScriptId: String? = null,
    val scripts: List<TeleprompterScript> = emptyList(),
    val storyboardScenes: List<StoryboardScene> = emptyList(),
    val sessionTakes: List<RecordedTake> = emptyList(),
    val lastSavedGalleryUri: String? = null,
    val lastSavedGalleryIsVideo: Boolean = false,
    val lastSavedThumbnailPath: String? = null,
    val availableStorageMb: Long = 2048L,
    val isLowStorage: Boolean = false,
    val thermalWarningBanner: String? = null,
    val selectedVisionModelId: String? = null,
    val selectedVisionModelLabel: String? = null,
    val segmentationModelInstalled: Boolean = false,
    val voiceFollowingAvailableOffline: Boolean = false,
    val voiceFollowingListening: Boolean = false,
    val statusBanner: String? = null,
    val errorBanner: String? = null,
    val captureMode: CameraCaptureMode = CameraCaptureMode.VIDEO,
    val slowMoTargetFps: Int = 60,
    val studioPortraitMode: StudioPortraitMode = StudioPortraitMode.NATURAL,
    val studioBlurIntensity: Float = 0.62f,
    val studioCutoutBackdropHex: Long = 0xFF1A2436L,
    val studioStageWhiteBackdrop: Boolean = false,
    val preActionQualitySnapshot: CameraQualityConfig? = null,
    val preActionZoomSnapshot: Float? = null,
    val soundConfig: CameraSoundConfig = CameraSoundConfig(),
    val musicCatalogTracks: List<StudioMusicTrack> = emptyList(),
    val musicSearchQuery: String = "",
    val musicMood: MusicMoodFilter = MusicMoodFilter.FEATURED,
    val musicSource: MusicSourceFilter = MusicSourceFilter.ALL,
    val isLoadingMusicCatalog: Boolean = false,
    val downloadingMusicTrackId: String? = null,
    val shutterFlashNonce: Int = 0
) {
    val activeOpener: TitleCardSpec?
        get() {
            val base = BuiltInTitleCards.cards.firstOrNull { it.id == activeOpenerId } ?: return null
            return base.copy(
                title = customOpenerTitle.ifBlank { base.title },
                subtitle = customOpenerSubtitle.ifBlank { base.subtitle },
                durationSec = (customOpenerDurationSec ?: base.durationSec).coerceIn(2, 6),
                accentHex = customOpenerAccentHex ?: base.accentHex,
                textColorHex = customOpenerTextColorHex ?: base.textColorHex,
                scale = customOpenerScale.coerceIn(0.75f, 1.45f)
            )
        }

    val activeFilter: CameraFilterPreset
        get() = CameraFilterCatalog.byId(activeFilterId)

    val activeScript: TeleprompterScript?
        get() = scripts.firstOrNull { it.id == activeScriptId } ?: scripts.firstOrNull()

    val effectiveTimerSeconds: Int
        get() = when (timerMode) {
            TimerCountdownMode.CUSTOM -> customTimerSeconds.coerceIn(1, 30)
            else -> timerMode.seconds
        }

    val estimatedRecordingMb: Long
        get() = quality.estimateMegabytes(quality.maxDurationSeconds)
}

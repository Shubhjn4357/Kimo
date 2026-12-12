package com.kimo.core.subtitles

import androidx.compose.ui.text.font.FontFamily
import com.kimo.R
import com.kimo.core.model.BrandKitSpec
import com.kimo.core.model.SubtitleAnimationStyle
import com.kimo.core.model.SubtitleCue
import com.kimo.core.model.SubtitleStyleSpec
import com.kimo.core.translation.SubtitleDisplayMode
import com.kimo.design.tokens.JetBrainsMonoFontFamily
import com.kimo.design.tokens.NotoDevanagariFontFamily
import com.kimo.design.tokens.PlusJakartaFontFamily
import com.kimo.design.tokens.SpaceGroteskFontFamily
import kotlin.math.PI
import kotlin.math.sin

enum class CaptionStyleCategory(val label: String) {
    ALL("All"),
    VIRAL("Viral"),
    MINIMAL("Minimal"),
    NEON("Neon"),
    EDITORIAL("Editorial"),
    GRAPHIC("Graphic")
}

enum class SubtitleTemplatePreset(
    val id: String,
    val label: String,
    val category: CaptionStyleCategory = CaptionStyleCategory.VIRAL,
    val stageTintHex: Long = 0xFF151924L
) {
    // Original 9 core presets (preserved IDs & enum names for full backward compatibility)
    DEFAULT("default", "Default", CaptionStyleCategory.MINIMAL, 0xFF151924L),
    HORMOZI("hormozi", "Hormozi", CaptionStyleCategory.VIRAL, 0xFF12211AL),
    MRBEAST("mrbeast", "MrBeast", CaptionStyleCategory.VIRAL, 0xFF211C10L),
    MINIMAL("minimal", "Minimal", CaptionStyleCategory.MINIMAL, 0xFF161920L),
    TIKTOK("tiktok", "TikTok", CaptionStyleCategory.VIRAL, 0xFF101D22L),
    NEON("neon", "Neon", CaptionStyleCategory.NEON, 0xFF091938L),
    PODCAST("podcast", "Podcast", CaptionStyleCategory.EDITORIAL, 0xFF1B1E26L),
    DEVANAGARI_CLEAN("devanagari_clean", "Devanagari", CaptionStyleCategory.EDITORIAL, 0xFF1F1912L),
    BRAND_KIT("brand_kit", "Brand Kit", CaptionStyleCategory.GRAPHIC, 0xFF151B24L),

    // Phase 15 Instagram Edits & Viral Creator Expansion (19 new styles -> 28 total)
    EDITS_CLEAN("edits_clean", "Edits Clean", CaptionStyleCategory.MINIMAL, 0xFF14161CL),
    KARAOKE_POP("karaoke_pop", "Karaoke Pop", CaptionStyleCategory.VIRAL, 0xFF23111CL),
    HIGHLIGHTER_YELLOW("highlighter_yellow", "Highlighter", CaptionStyleCategory.GRAPHIC, 0xFF211E0EL),
    CYBER_MAGENTA("cyber_magenta", "Cyber Pink", CaptionStyleCategory.NEON, 0xFF260C22L),
    COMIC_BURST("comic_burst", "Comic Burst", CaptionStyleCategory.GRAPHIC, 0xFF27170EL),
    EDITORIAL_SERIF("editorial_serif", "Editorial", CaptionStyleCategory.EDITORIAL, 0xFF1A1918L),
    GLASS_PILL("glass_pill", "Glass Pill", CaptionStyleCategory.MINIMAL, 0xFF171C26L),
    NEWSPAPER_CUTOUT("newspaper_cutout", "Cutout", CaptionStyleCategory.GRAPHIC, 0xFF1E1E1CL),
    RETRO_VHS("retro_vhs", "Retro VHS", CaptionStyleCategory.GRAPHIC, 0xFF141022L),
    GLITCH_CYAN("glitch_cyan", "Glitch Cyan", CaptionStyleCategory.NEON, 0xFF081F26L),
    SUNSET_GLOW("sunset_glow", "Sunset Glow", CaptionStyleCategory.NEON, 0xFF281214L),
    OUTLINE_BOLD("outline_bold", "Outline Bold", CaptionStyleCategory.VIRAL, 0xFF171920L),
    MINIMAL_MONO("minimal_mono", "Code Mono", CaptionStyleCategory.MINIMAL, 0xFF101418L),
    CINEMA_SUB("cinema_sub", "Cinema Sub", CaptionStyleCategory.EDITORIAL, 0xFF121214L),
    CRIMSON_HOOK("crimson_hook", "Crimson Hook", CaptionStyleCategory.VIRAL, 0xFF280D12L),
    MINT_FRESH("mint_fresh", "Mint Pop", CaptionStyleCategory.VIRAL, 0xFF0D211CL),
    GOLD_LUXE("gold_luxe", "Gold Luxe", CaptionStyleCategory.EDITORIAL, 0xFF211B0FL),
    LAVENDER_SOFT("lavender_soft", "Lavender", CaptionStyleCategory.MINIMAL, 0xFF1C1628L),
    ELECTRIC_LIME("electric_lime", "Acid Lime", CaptionStyleCategory.NEON, 0xFF14240CL),

    // Expanded Vertical Creator Caption Library (+12 distinct styles -> 40 total)
    KINETIC_POP("kinetic_pop", "Kinetic Pop", CaptionStyleCategory.VIRAL, 0xFF241320L),
    BOX_INVERT("box_invert", "Box Invert", CaptionStyleCategory.GRAPHIC, 0xFF1A1B20L),
    HYPER_YELLOW("hyper_yellow", "Hyper Gold", CaptionStyleCategory.VIRAL, 0xFF261E09L),
    VAPOR_WAVE("vapor_wave", "Vaporwave", CaptionStyleCategory.NEON, 0xFF1D1030L),
    DOKU_LOWER("doku_lower", "Docu Lower", CaptionStyleCategory.EDITORIAL, 0xFF13161AL),
    SOFT_CREAM("soft_cream", "Soft Cream", CaptionStyleCategory.MINIMAL, 0xFF24211BL),
    BOLD_OUTLINE_RED("bold_outline_red", "Red Outline", CaptionStyleCategory.VIRAL, 0xFF260D12L),
    NEON_MINT("neon_mint", "Neon Mint", CaptionStyleCategory.NEON, 0xFF0A241CL),
    MONOCHROME_INK("monochrome_ink", "Mono Ink", CaptionStyleCategory.MINIMAL, 0xFF151618L),
    PEACH_PILL("peach_pill", "Peach Pill", CaptionStyleCategory.GRAPHIC, 0xFF281714L),
    CHROME_BLUE("chrome_blue", "Chrome Blue", CaptionStyleCategory.NEON, 0xFF0B1C30L),
    WARM_SCRIPT("warm_script", "Warm Story", CaptionStyleCategory.EDITORIAL, 0xFF211A14L)
}

enum class SubtitleVerticalPlacement(val label: String, val normalizedY: Float) {
    TOP("Top", 0.16f),
    MIDDLE("Center", 0.50f),
    BOTTOM("Bottom", 0.86f)
}

data class SubtitleRenderFrame(
    val primaryLine: String,
    val primaryWords: List<String>,
    val activeWordIndex: Int,
    val secondaryLine: String?,
    val alpha: Float,
    val scale: Float,
    val translateYFraction: Float
)

data class SubtitleSafeZone(
    val minY: Float,
    val maxY: Float,
    val horizontalInsetFraction: Float
)

/**
 * Shared pure-Kotlin subtitle preset, typography, and microsecond-accurate animation evaluator
 * used identically by both Compose live preview and Media3 Transformer MP4 burn-in export.
 */
object SubtitleStyleEngine {

    fun safeZoneFor(aspectRatio: com.kimo.core.model.AspectRatioPreset): SubtitleSafeZone {
        return when (aspectRatio) {
            com.kimo.core.model.AspectRatioPreset.PORTRAIT_9_16 ->
                SubtitleSafeZone(minY = 0.14f, maxY = 0.82f, horizontalInsetFraction = 0.08f)
            com.kimo.core.model.AspectRatioPreset.SOCIAL_4_5,
            com.kimo.core.model.AspectRatioPreset.PORTRAIT_3_4 ->
                SubtitleSafeZone(minY = 0.12f, maxY = 0.86f, horizontalInsetFraction = 0.07f)
            com.kimo.core.model.AspectRatioPreset.SQUARE_1_1 ->
                SubtitleSafeZone(minY = 0.10f, maxY = 0.88f, horizontalInsetFraction = 0.06f)
            com.kimo.core.model.AspectRatioPreset.LANDSCAPE_16_9,
            com.kimo.core.model.AspectRatioPreset.LANDSCAPE_4_3,
            com.kimo.core.model.AspectRatioPreset.CUSTOM ->
                SubtitleSafeZone(minY = 0.10f, maxY = 0.90f, horizontalInsetFraction = 0.08f)
        }
    }

    fun clampToSafeZone(
        verticalPosition: Float,
        aspectRatio: com.kimo.core.model.AspectRatioPreset
    ): Float {
        val zone = safeZoneFor(aspectRatio)
        return verticalPosition.coerceIn(zone.minY, zone.maxY)
    }

    fun presetsForCategory(category: CaptionStyleCategory): List<SubtitleTemplatePreset> {
        if (category == CaptionStyleCategory.ALL) return SubtitleTemplatePreset.entries
        return SubtitleTemplatePreset.entries.filter { it.category == category }
    }

    fun presetSpec(
        preset: SubtitleTemplatePreset,
        brandKit: BrandKitSpec,
        preserveBurnIn: Boolean = true
    ): SubtitleStyleSpec {
        return when (preset) {
            SubtitleTemplatePreset.DEFAULT -> SubtitleStyleSpec(
                templateId = preset.id,
                fontKey = "plus_jakarta",
                fontSizeSp = 17f,
                textColorHex = 0xFFFFFFFF,
                accentColorHex = 0xFFFFFFFF,
                backgroundColorHex = 0xFF000000,
                backgroundAlpha = 0.0f,
                strokeEnabled = true,
                strokeColorHex = 0xFF000000,
                uppercase = false,
                wordHighlightBoxColorHex = null,
                glowEnabled = false,
                verticalPosition = SubtitleVerticalPlacement.BOTTOM.normalizedY,
                animationStyle = SubtitleAnimationStyle.FADE_POP,
                burnInOnExport = preserveBurnIn
            )
            SubtitleTemplatePreset.HORMOZI -> SubtitleStyleSpec(
                templateId = preset.id,
                fontKey = "space_grotesk",
                fontSizeSp = 21f,
                textColorHex = 0xFFFFFFFF,
                accentColorHex = 0xFFFFFFFF,
                backgroundColorHex = 0xFF000000,
                backgroundAlpha = 0.0f,
                strokeEnabled = true,
                strokeColorHex = 0xFF000000,
                uppercase = true,
                wordHighlightBoxColorHex = 0xFF00BF49,
                glowEnabled = false,
                verticalPosition = 0.78f,
                animationStyle = SubtitleAnimationStyle.WORD_BOUNCE,
                burnInOnExport = preserveBurnIn
            )
            SubtitleTemplatePreset.MRBEAST -> SubtitleStyleSpec(
                templateId = preset.id,
                fontKey = "space_grotesk",
                fontSizeSp = 22f,
                textColorHex = 0xFFFFFFFF,
                accentColorHex = 0xFFFFCA28,
                backgroundColorHex = 0xFF000000,
                backgroundAlpha = 0.0f,
                strokeEnabled = true,
                strokeColorHex = 0xFF000000,
                uppercase = true,
                wordHighlightBoxColorHex = null,
                glowEnabled = false,
                verticalPosition = 0.76f,
                animationStyle = SubtitleAnimationStyle.SCALE_SNAP,
                burnInOnExport = preserveBurnIn
            )
            SubtitleTemplatePreset.MINIMAL -> SubtitleStyleSpec(
                templateId = preset.id,
                fontKey = "plus_jakarta",
                fontSizeSp = 16f,
                textColorHex = 0xFFF4F7FB,
                accentColorHex = 0xFFA8F0D8,
                backgroundColorHex = 0xFF000000,
                backgroundAlpha = 0.50f,
                strokeEnabled = false,
                strokeColorHex = 0xFF000000,
                uppercase = false,
                wordHighlightBoxColorHex = null,
                glowEnabled = false,
                verticalPosition = SubtitleVerticalPlacement.BOTTOM.normalizedY,
                animationStyle = SubtitleAnimationStyle.FADE_POP,
                burnInOnExport = preserveBurnIn
            )
            SubtitleTemplatePreset.TIKTOK -> SubtitleStyleSpec(
                templateId = preset.id,
                fontKey = "space_grotesk",
                fontSizeSp = 19f,
                textColorHex = 0xFFFFFFFF,
                accentColorHex = 0xFF25F4EE,
                backgroundColorHex = 0xFF000000,
                backgroundAlpha = 0.0f,
                strokeEnabled = true,
                strokeColorHex = 0xFF000000,
                uppercase = false,
                wordHighlightBoxColorHex = null,
                glowEnabled = false,
                verticalPosition = 0.78f,
                animationStyle = SubtitleAnimationStyle.KARAOKE_WORD,
                burnInOnExport = preserveBurnIn
            )
            SubtitleTemplatePreset.NEON -> SubtitleStyleSpec(
                templateId = preset.id,
                fontKey = "space_grotesk",
                fontSizeSp = 19f,
                textColorHex = 0xFFEAF7FF,
                accentColorHex = 0xFF7CE8FF,
                backgroundColorHex = 0xFF002A6B,
                backgroundAlpha = 0.16f,
                strokeEnabled = true,
                strokeColorHex = 0xFF002A6B,
                uppercase = false,
                wordHighlightBoxColorHex = null,
                glowEnabled = true,
                glowColorHex = 0xFF38BDF8,
                verticalPosition = SubtitleVerticalPlacement.BOTTOM.normalizedY,
                animationStyle = SubtitleAnimationStyle.KARAOKE_WORD,
                burnInOnExport = preserveBurnIn
            )
            SubtitleTemplatePreset.PODCAST -> SubtitleStyleSpec(
                templateId = preset.id,
                fontKey = "plus_jakarta",
                fontSizeSp = 16.5f,
                textColorHex = 0xFFF8FAFC,
                accentColorHex = 0xFF93C5FD,
                backgroundColorHex = 0xFF1A1A1A,
                backgroundAlpha = 0.80f,
                strokeEnabled = true,
                strokeColorHex = 0xFF1A1A1A,
                uppercase = false,
                wordHighlightBoxColorHex = null,
                glowEnabled = false,
                verticalPosition = SubtitleVerticalPlacement.BOTTOM.normalizedY,
                animationStyle = SubtitleAnimationStyle.SLIDE_UP,
                burnInOnExport = preserveBurnIn
            )
            SubtitleTemplatePreset.DEVANAGARI_CLEAN -> SubtitleStyleSpec(
                templateId = preset.id,
                fontKey = "noto_devanagari",
                fontSizeSp = 18f,
                textColorHex = 0xFFF4F7FB,
                accentColorHex = 0xFFFFCA6A,
                backgroundColorHex = 0xFF0B0D12,
                backgroundAlpha = 0.78f,
                strokeEnabled = false,
                strokeColorHex = 0xFF000000,
                uppercase = false,
                wordHighlightBoxColorHex = null,
                glowEnabled = false,
                verticalPosition = SubtitleVerticalPlacement.BOTTOM.normalizedY,
                animationStyle = SubtitleAnimationStyle.KARAOKE_WORD,
                burnInOnExport = preserveBurnIn
            )
            SubtitleTemplatePreset.BRAND_KIT -> SubtitleStyleSpec(
                templateId = preset.id,
                fontKey = brandKit.fontKey,
                fontSizeSp = 18f,
                textColorHex = 0xFFF4F7FB,
                accentColorHex = brandKit.primaryColorHex,
                backgroundColorHex = 0xFF0B0D12,
                backgroundAlpha = 0.82f,
                strokeEnabled = false,
                strokeColorHex = 0xFF000000,
                uppercase = false,
                wordHighlightBoxColorHex = null,
                glowEnabled = false,
                verticalPosition = SubtitleVerticalPlacement.BOTTOM.normalizedY,
                animationStyle = SubtitleAnimationStyle.KARAOKE_WORD,
                burnInOnExport = preserveBurnIn
            )
            SubtitleTemplatePreset.EDITS_CLEAN -> SubtitleStyleSpec(
                templateId = preset.id,
                fontKey = "plus_jakarta",
                fontSizeSp = 18f,
                textColorHex = 0xFFFFFFFF,
                accentColorHex = 0xFFEF232C,
                backgroundColorHex = 0xFF0A0B0E,
                backgroundAlpha = 0.62f,
                strokeEnabled = false,
                strokeColorHex = 0xFF000000,
                uppercase = false,
                wordHighlightBoxColorHex = null,
                glowEnabled = false,
                verticalPosition = 0.80f,
                animationStyle = SubtitleAnimationStyle.WORD_BOUNCE,
                burnInOnExport = preserveBurnIn
            )
            SubtitleTemplatePreset.KARAOKE_POP -> SubtitleStyleSpec(
                templateId = preset.id,
                fontKey = "space_grotesk",
                fontSizeSp = 21f,
                textColorHex = 0xFFFFFFFF,
                accentColorHex = 0xFFFFFFFF,
                backgroundColorHex = 0xFF000000,
                backgroundAlpha = 0.0f,
                strokeEnabled = true,
                strokeColorHex = 0xFF140812,
                uppercase = true,
                wordHighlightBoxColorHex = 0xFFFF2D6F,
                glowEnabled = false,
                verticalPosition = 0.77f,
                animationStyle = SubtitleAnimationStyle.WORD_BOUNCE,
                burnInOnExport = preserveBurnIn
            )
            SubtitleTemplatePreset.HIGHLIGHTER_YELLOW -> SubtitleStyleSpec(
                templateId = preset.id,
                fontKey = "space_grotesk",
                fontSizeSp = 19.5f,
                textColorHex = 0xFF0B0D12,
                accentColorHex = 0xFF0B0D12,
                backgroundColorHex = 0xFFFFE135,
                backgroundAlpha = 0.94f,
                strokeEnabled = false,
                strokeColorHex = 0xFF000000,
                uppercase = true,
                wordHighlightBoxColorHex = 0xFFFFFFFF,
                glowEnabled = false,
                verticalPosition = 0.78f,
                animationStyle = SubtitleAnimationStyle.SCALE_SNAP,
                burnInOnExport = preserveBurnIn
            )
            SubtitleTemplatePreset.CYBER_MAGENTA -> SubtitleStyleSpec(
                templateId = preset.id,
                fontKey = "space_grotesk",
                fontSizeSp = 20f,
                textColorHex = 0xFFFFEEF8,
                accentColorHex = 0xFFFF4FD8,
                backgroundColorHex = 0xFF1E081F,
                backgroundAlpha = 0.25f,
                strokeEnabled = true,
                strokeColorHex = 0xFF2B0628,
                uppercase = true,
                wordHighlightBoxColorHex = null,
                glowEnabled = true,
                glowColorHex = 0xFFFF2CC3,
                verticalPosition = 0.79f,
                animationStyle = SubtitleAnimationStyle.WORD_BOUNCE,
                burnInOnExport = preserveBurnIn
            )
            SubtitleTemplatePreset.COMIC_BURST -> SubtitleStyleSpec(
                templateId = preset.id,
                fontKey = "space_grotesk",
                fontSizeSp = 22f,
                textColorHex = 0xFFFFEA00,
                accentColorHex = 0xFFFFFFFF,
                backgroundColorHex = 0xFFEF232C,
                backgroundAlpha = 0.92f,
                strokeEnabled = true,
                strokeColorHex = 0xFF0A0B0E,
                uppercase = true,
                wordHighlightBoxColorHex = 0xFF0A0B0E,
                glowEnabled = false,
                verticalPosition = 0.76f,
                animationStyle = SubtitleAnimationStyle.SCALE_SNAP,
                burnInOnExport = preserveBurnIn
            )
            SubtitleTemplatePreset.EDITORIAL_SERIF -> SubtitleStyleSpec(
                templateId = preset.id,
                fontKey = "plus_jakarta",
                fontSizeSp = 17.5f,
                textColorHex = 0xFFF9F6EF,
                accentColorHex = 0xFFE6C888,
                backgroundColorHex = 0xFF141210,
                backgroundAlpha = 0.54f,
                strokeEnabled = false,
                strokeColorHex = 0xFF000000,
                uppercase = false,
                wordHighlightBoxColorHex = null,
                glowEnabled = false,
                verticalPosition = 0.84f,
                animationStyle = SubtitleAnimationStyle.SLIDE_UP,
                burnInOnExport = preserveBurnIn
            )
            SubtitleTemplatePreset.GLASS_PILL -> SubtitleStyleSpec(
                templateId = preset.id,
                fontKey = "plus_jakarta",
                fontSizeSp = 17f,
                textColorHex = 0xFFFFFFFF,
                accentColorHex = 0xFF38BDF8,
                backgroundColorHex = 0xFF1D2432,
                backgroundAlpha = 0.56f,
                strokeEnabled = false,
                strokeColorHex = 0xFF000000,
                uppercase = false,
                wordHighlightBoxColorHex = null,
                glowEnabled = false,
                verticalPosition = 0.82f,
                animationStyle = SubtitleAnimationStyle.FADE_POP,
                burnInOnExport = preserveBurnIn
            )
            SubtitleTemplatePreset.NEWSPAPER_CUTOUT -> SubtitleStyleSpec(
                templateId = preset.id,
                fontKey = "space_grotesk",
                fontSizeSp = 18.5f,
                textColorHex = 0xFF111318,
                accentColorHex = 0xFFEF232C,
                backgroundColorHex = 0xFFF5F3EE,
                backgroundAlpha = 0.96f,
                strokeEnabled = false,
                strokeColorHex = 0xFF111318,
                uppercase = true,
                wordHighlightBoxColorHex = 0xFF111318,
                glowEnabled = false,
                verticalPosition = 0.79f,
                animationStyle = SubtitleAnimationStyle.SCALE_SNAP,
                burnInOnExport = preserveBurnIn
            )
            SubtitleTemplatePreset.RETRO_VHS -> SubtitleStyleSpec(
                templateId = preset.id,
                fontKey = "jetbrains_mono",
                fontSizeSp = 17f,
                textColorHex = 0xFFF7F7DC,
                accentColorHex = 0xFFFF9F1C,
                backgroundColorHex = 0xFF0D0B18,
                backgroundAlpha = 0.72f,
                strokeEnabled = true,
                strokeColorHex = 0xFF000000,
                uppercase = true,
                wordHighlightBoxColorHex = null,
                glowEnabled = true,
                glowColorHex = 0xFFFF9F1C,
                verticalPosition = 0.83f,
                animationStyle = SubtitleAnimationStyle.TYPEWRITER,
                burnInOnExport = preserveBurnIn
            )
            SubtitleTemplatePreset.GLITCH_CYAN -> SubtitleStyleSpec(
                templateId = preset.id,
                fontKey = "jetbrains_mono",
                fontSizeSp = 18.5f,
                textColorHex = 0xFFE6FFFF,
                accentColorHex = 0xFF00F5D4,
                backgroundColorHex = 0xFF06161C,
                backgroundAlpha = 0.45f,
                strokeEnabled = true,
                strokeColorHex = 0xFFFF006E,
                uppercase = true,
                wordHighlightBoxColorHex = null,
                glowEnabled = true,
                glowColorHex = 0xFF00F5D4,
                verticalPosition = 0.78f,
                animationStyle = SubtitleAnimationStyle.SCALE_SNAP,
                burnInOnExport = preserveBurnIn
            )
            SubtitleTemplatePreset.SUNSET_GLOW -> SubtitleStyleSpec(
                templateId = preset.id,
                fontKey = "space_grotesk",
                fontSizeSp = 19.5f,
                textColorHex = 0xFFFFF5EB,
                accentColorHex = 0xFFFF7A3D,
                backgroundColorHex = 0xFF220E0D,
                backgroundAlpha = 0.22f,
                strokeEnabled = true,
                strokeColorHex = 0xFF2A0C12,
                uppercase = false,
                wordHighlightBoxColorHex = null,
                glowEnabled = true,
                glowColorHex = 0xFFFF5E3A,
                verticalPosition = 0.80f,
                animationStyle = SubtitleAnimationStyle.KARAOKE_WORD,
                burnInOnExport = preserveBurnIn
            )
            SubtitleTemplatePreset.OUTLINE_BOLD -> SubtitleStyleSpec(
                templateId = preset.id,
                fontKey = "space_grotesk",
                fontSizeSp = 23f,
                textColorHex = 0xFFFFFFFF,
                accentColorHex = 0xFF38BDF8,
                backgroundColorHex = 0xFF000000,
                backgroundAlpha = 0.0f,
                strokeEnabled = true,
                strokeColorHex = 0xFF050608,
                uppercase = true,
                wordHighlightBoxColorHex = null,
                glowEnabled = false,
                verticalPosition = 0.76f,
                animationStyle = SubtitleAnimationStyle.WORD_BOUNCE,
                burnInOnExport = preserveBurnIn
            )
            SubtitleTemplatePreset.MINIMAL_MONO -> SubtitleStyleSpec(
                templateId = preset.id,
                fontKey = "jetbrains_mono",
                fontSizeSp = 15.5f,
                textColorHex = 0xFFE8EDF5,
                accentColorHex = 0xFF34D399,
                backgroundColorHex = 0xFF0C1016,
                backgroundAlpha = 0.74f,
                strokeEnabled = false,
                strokeColorHex = 0xFF000000,
                uppercase = false,
                wordHighlightBoxColorHex = null,
                glowEnabled = false,
                verticalPosition = 0.84f,
                animationStyle = SubtitleAnimationStyle.TYPEWRITER,
                burnInOnExport = preserveBurnIn
            )
            SubtitleTemplatePreset.CINEMA_SUB -> SubtitleStyleSpec(
                templateId = preset.id,
                fontKey = "plus_jakarta",
                fontSizeSp = 16f,
                textColorHex = 0xFFFFF3C4,
                accentColorHex = 0xFFFFFFFF,
                backgroundColorHex = 0xFF000000,
                backgroundAlpha = 0.0f,
                strokeEnabled = true,
                strokeColorHex = 0xFF000000,
                uppercase = false,
                wordHighlightBoxColorHex = null,
                glowEnabled = false,
                verticalPosition = 0.88f,
                animationStyle = SubtitleAnimationStyle.FADE_POP,
                burnInOnExport = preserveBurnIn
            )
            SubtitleTemplatePreset.CRIMSON_HOOK -> SubtitleStyleSpec(
                templateId = preset.id,
                fontKey = "space_grotesk",
                fontSizeSp = 21f,
                textColorHex = 0xFFFFFFFF,
                accentColorHex = 0xFFFFFFFF,
                backgroundColorHex = 0xFF000000,
                backgroundAlpha = 0.0f,
                strokeEnabled = true,
                strokeColorHex = 0xFF0B0B0D,
                uppercase = true,
                wordHighlightBoxColorHex = 0xFFEF232C,
                glowEnabled = false,
                verticalPosition = 0.76f,
                animationStyle = SubtitleAnimationStyle.WORD_BOUNCE,
                burnInOnExport = preserveBurnIn
            )
            SubtitleTemplatePreset.MINT_FRESH -> SubtitleStyleSpec(
                templateId = preset.id,
                fontKey = "space_grotesk",
                fontSizeSp = 19.5f,
                textColorHex = 0xFFFFFFFF,
                accentColorHex = 0xFF2EE6A6,
                backgroundColorHex = 0xFF091B17,
                backgroundAlpha = 0.42f,
                strokeEnabled = true,
                strokeColorHex = 0xFF061310,
                uppercase = false,
                wordHighlightBoxColorHex = 0xFF10B981,
                glowEnabled = false,
                verticalPosition = 0.79f,
                animationStyle = SubtitleAnimationStyle.KARAOKE_WORD,
                burnInOnExport = preserveBurnIn
            )
            SubtitleTemplatePreset.GOLD_LUXE -> SubtitleStyleSpec(
                templateId = preset.id,
                fontKey = "plus_jakarta",
                fontSizeSp = 18.5f,
                textColorHex = 0xFFFFF7E2,
                accentColorHex = 0xFFFFD166,
                backgroundColorHex = 0xFF18140C,
                backgroundAlpha = 0.68f,
                strokeEnabled = false,
                strokeColorHex = 0xFF000000,
                uppercase = true,
                wordHighlightBoxColorHex = null,
                glowEnabled = true,
                glowColorHex = 0xFFD99B26,
                verticalPosition = 0.82f,
                animationStyle = SubtitleAnimationStyle.SLIDE_UP,
                burnInOnExport = preserveBurnIn
            )
            SubtitleTemplatePreset.LAVENDER_SOFT -> SubtitleStyleSpec(
                templateId = preset.id,
                fontKey = "plus_jakarta",
                fontSizeSp = 17.5f,
                textColorHex = 0xFFF5F3FF,
                accentColorHex = 0xFFC4B5FD,
                backgroundColorHex = 0xFF211A34,
                backgroundAlpha = 0.64f,
                strokeEnabled = false,
                strokeColorHex = 0xFF000000,
                uppercase = false,
                wordHighlightBoxColorHex = null,
                glowEnabled = false,
                verticalPosition = 0.81f,
                animationStyle = SubtitleAnimationStyle.FADE_POP,
                burnInOnExport = preserveBurnIn
            )
            SubtitleTemplatePreset.ELECTRIC_LIME -> SubtitleStyleSpec(
                templateId = preset.id,
                fontKey = "space_grotesk",
                fontSizeSp = 21f,
                textColorHex = 0xFFECFFB8,
                accentColorHex = 0xFFB8FF00,
                backgroundColorHex = 0xFF0C1406,
                backgroundAlpha = 0.34f,
                strokeEnabled = true,
                strokeColorHex = 0xFF080D04,
                uppercase = true,
                wordHighlightBoxColorHex = null,
                glowEnabled = true,
                glowColorHex = 0xFFB8FF00,
                verticalPosition = 0.77f,
                animationStyle = SubtitleAnimationStyle.SCALE_SNAP,
                burnInOnExport = preserveBurnIn
            )
            SubtitleTemplatePreset.KINETIC_POP -> SubtitleStyleSpec(
                templateId = preset.id,
                fontKey = "space_grotesk",
                fontSizeSp = 22f,
                textColorHex = 0xFFFFFFFF,
                accentColorHex = 0xFFFFE600,
                backgroundColorHex = 0xFF000000,
                backgroundAlpha = 0.0f,
                strokeEnabled = true,
                strokeColorHex = 0xFF180A18,
                uppercase = true,
                wordHighlightBoxColorHex = 0xFF8B5CF6,
                glowEnabled = false,
                verticalPosition = 0.76f,
                animationStyle = SubtitleAnimationStyle.WORD_BOUNCE,
                burnInOnExport = preserveBurnIn
            )
            SubtitleTemplatePreset.BOX_INVERT -> SubtitleStyleSpec(
                templateId = preset.id,
                fontKey = "space_grotesk",
                fontSizeSp = 18.5f,
                textColorHex = 0xFF0B0D12,
                accentColorHex = 0xFFFFFFFF,
                backgroundColorHex = 0xFFFFFFFF,
                backgroundAlpha = 0.94f,
                strokeEnabled = false,
                strokeColorHex = 0xFF000000,
                uppercase = true,
                wordHighlightBoxColorHex = 0xFF0B0D12,
                glowEnabled = false,
                verticalPosition = 0.80f,
                animationStyle = SubtitleAnimationStyle.SCALE_SNAP,
                burnInOnExport = preserveBurnIn
            )
            SubtitleTemplatePreset.HYPER_YELLOW -> SubtitleStyleSpec(
                templateId = preset.id,
                fontKey = "space_grotesk",
                fontSizeSp = 21.5f,
                textColorHex = 0xFFFFEA00,
                accentColorHex = 0xFFFFFFFF,
                backgroundColorHex = 0xFF000000,
                backgroundAlpha = 0.0f,
                strokeEnabled = true,
                strokeColorHex = 0xFF000000,
                uppercase = true,
                wordHighlightBoxColorHex = 0xFFEF232C,
                glowEnabled = false,
                verticalPosition = 0.77f,
                animationStyle = SubtitleAnimationStyle.WORD_BOUNCE,
                burnInOnExport = preserveBurnIn
            )
            SubtitleTemplatePreset.VAPOR_WAVE -> SubtitleStyleSpec(
                templateId = preset.id,
                fontKey = "space_grotesk",
                fontSizeSp = 19.5f,
                textColorHex = 0xFFFFD6FF,
                accentColorHex = 0xFF5CE1E6,
                backgroundColorHex = 0xFF1E1038,
                backgroundAlpha = 0.58f,
                strokeEnabled = true,
                strokeColorHex = 0xFF2B0E4E,
                uppercase = true,
                wordHighlightBoxColorHex = null,
                glowEnabled = true,
                glowColorHex = 0xFFFF5EC4,
                verticalPosition = 0.80f,
                animationStyle = SubtitleAnimationStyle.FADE_POP,
                burnInOnExport = preserveBurnIn
            )
            SubtitleTemplatePreset.DOKU_LOWER -> SubtitleStyleSpec(
                templateId = preset.id,
                fontKey = "plus_jakarta",
                fontSizeSp = 16.5f,
                textColorHex = 0xFFF3F5F8,
                accentColorHex = 0xFF93C5FD,
                backgroundColorHex = 0xFF0B0F17,
                backgroundAlpha = 0.78f,
                strokeEnabled = false,
                strokeColorHex = 0xFF000000,
                uppercase = false,
                wordHighlightBoxColorHex = null,
                glowEnabled = false,
                verticalPosition = 0.86f,
                animationStyle = SubtitleAnimationStyle.SLIDE_UP,
                burnInOnExport = preserveBurnIn
            )
            SubtitleTemplatePreset.SOFT_CREAM -> SubtitleStyleSpec(
                templateId = preset.id,
                fontKey = "plus_jakarta",
                fontSizeSp = 17.5f,
                textColorHex = 0xFF2B241D,
                accentColorHex = 0xFFD97706,
                backgroundColorHex = 0xFFF9F2E7,
                backgroundAlpha = 0.90f,
                strokeEnabled = false,
                strokeColorHex = 0xFF000000,
                uppercase = false,
                wordHighlightBoxColorHex = null,
                glowEnabled = false,
                verticalPosition = 0.82f,
                animationStyle = SubtitleAnimationStyle.FADE_POP,
                burnInOnExport = preserveBurnIn
            )
            SubtitleTemplatePreset.BOLD_OUTLINE_RED -> SubtitleStyleSpec(
                templateId = preset.id,
                fontKey = "space_grotesk",
                fontSizeSp = 22f,
                textColorHex = 0xFFFFFFFF,
                accentColorHex = 0xFFFF3B4E,
                backgroundColorHex = 0xFF000000,
                backgroundAlpha = 0.0f,
                strokeEnabled = true,
                strokeColorHex = 0xFFB80F24,
                uppercase = true,
                wordHighlightBoxColorHex = null,
                glowEnabled = false,
                verticalPosition = 0.76f,
                animationStyle = SubtitleAnimationStyle.SCALE_SNAP,
                burnInOnExport = preserveBurnIn
            )
            SubtitleTemplatePreset.NEON_MINT -> SubtitleStyleSpec(
                templateId = preset.id,
                fontKey = "space_grotesk",
                fontSizeSp = 20f,
                textColorHex = 0xFFE6FFF7,
                accentColorHex = 0xFF2EE59D,
                backgroundColorHex = 0xFF071B15,
                backgroundAlpha = 0.36f,
                strokeEnabled = true,
                strokeColorHex = 0xFF04140F,
                uppercase = true,
                wordHighlightBoxColorHex = null,
                glowEnabled = true,
                glowColorHex = 0xFF2EE59D,
                verticalPosition = 0.78f,
                animationStyle = SubtitleAnimationStyle.KARAOKE_WORD,
                burnInOnExport = preserveBurnIn
            )
            SubtitleTemplatePreset.MONOCHROME_INK -> SubtitleStyleSpec(
                templateId = preset.id,
                fontKey = "jetbrains_mono",
                fontSizeSp = 16.5f,
                textColorHex = 0xFFEDEDED,
                accentColorHex = 0xFFFFFFFF,
                backgroundColorHex = 0xFF101114,
                backgroundAlpha = 0.84f,
                strokeEnabled = false,
                strokeColorHex = 0xFF000000,
                uppercase = true,
                wordHighlightBoxColorHex = 0xFF2E323C,
                glowEnabled = false,
                verticalPosition = 0.84f,
                animationStyle = SubtitleAnimationStyle.KARAOKE_WORD,
                burnInOnExport = preserveBurnIn
            )
            SubtitleTemplatePreset.PEACH_PILL -> SubtitleStyleSpec(
                templateId = preset.id,
                fontKey = "plus_jakarta",
                fontSizeSp = 18.5f,
                textColorHex = 0xFF2A1410,
                accentColorHex = 0xFFFFFFFF,
                backgroundColorHex = 0xFFFFB59E,
                backgroundAlpha = 0.94f,
                strokeEnabled = false,
                strokeColorHex = 0xFF000000,
                uppercase = false,
                wordHighlightBoxColorHex = 0xFFFF5E5B,
                glowEnabled = false,
                verticalPosition = 0.80f,
                animationStyle = SubtitleAnimationStyle.WORD_BOUNCE,
                burnInOnExport = preserveBurnIn
            )
            SubtitleTemplatePreset.CHROME_BLUE -> SubtitleStyleSpec(
                templateId = preset.id,
                fontKey = "space_grotesk",
                fontSizeSp = 20f,
                textColorHex = 0xFFEAF4FF,
                accentColorHex = 0xFF38BDF8,
                backgroundColorHex = 0xFF0A192F,
                backgroundAlpha = 0.50f,
                strokeEnabled = true,
                strokeColorHex = 0xFF071222,
                uppercase = true,
                wordHighlightBoxColorHex = null,
                glowEnabled = true,
                glowColorHex = 0xFF38BDF8,
                verticalPosition = 0.79f,
                animationStyle = SubtitleAnimationStyle.WORD_BOUNCE,
                burnInOnExport = preserveBurnIn
            )
            SubtitleTemplatePreset.WARM_SCRIPT -> SubtitleStyleSpec(
                templateId = preset.id,
                fontKey = "plus_jakarta",
                fontSizeSp = 18f,
                textColorHex = 0xFFFFF8EE,
                accentColorHex = 0xFFF59E0B,
                backgroundColorHex = 0xFF1F160E,
                backgroundAlpha = 0.62f,
                strokeEnabled = false,
                strokeColorHex = 0xFF000000,
                uppercase = false,
                wordHighlightBoxColorHex = null,
                glowEnabled = false,
                verticalPosition = 0.83f,
                animationStyle = SubtitleAnimationStyle.SLIDE_UP,
                burnInOnExport = preserveBurnIn
            )
        }
    }

    fun resolveTemplatePreset(templateId: String): SubtitleTemplatePreset {
        return when (templateId) {
            "minimal_studio" -> SubtitleTemplatePreset.MINIMAL
            "karaoke_reel" -> SubtitleTemplatePreset.TIKTOK
            "neon_glow" -> SubtitleTemplatePreset.NEON
            "editorial_lower" -> SubtitleTemplatePreset.DEFAULT
            else -> SubtitleTemplatePreset.entries.firstOrNull { it.id == templateId }
                ?: SubtitleTemplatePreset.DEFAULT
        }
    }

    fun resolvePlacement(verticalPosition: Float): SubtitleVerticalPlacement {
        return when {
            verticalPosition <= 0.33f -> SubtitleVerticalPlacement.TOP
            verticalPosition <= 0.66f -> SubtitleVerticalPlacement.MIDDLE
            else -> SubtitleVerticalPlacement.BOTTOM
        }
    }

    fun resolveActiveCue(subtitles: List<SubtitleCue>, playheadUs: Long): SubtitleCue? {
        return subtitles.firstOrNull { cue ->
            playheadUs in cue.startUs until cue.endUs.coerceAtLeast(cue.startUs + 200_000L)
        }
    }

    fun evaluateRenderFrame(
        cue: SubtitleCue,
        playheadUs: Long,
        style: SubtitleStyleSpec,
        displayMode: SubtitleDisplayMode
    ): SubtitleRenderFrame {
        val original = cue.originalText.trim()
        val translated = cue.translatedText?.trim().orEmpty()

        val rawPrimary = when (displayMode) {
            SubtitleDisplayMode.ORIGINAL -> original
            SubtitleDisplayMode.TRANSLATED -> translated.ifEmpty { original }
            SubtitleDisplayMode.BILINGUAL -> original
        }
        val primaryLine = if (style.uppercase) rawPrimary.uppercase() else rawPrimary
        val secondaryLine = if (
            displayMode == SubtitleDisplayMode.BILINGUAL &&
            translated.isNotEmpty() &&
            !translated.equals(original, ignoreCase = true)
        ) {
            if (style.uppercase) translated.uppercase() else translated
        } else {
            null
        }

        val words = primaryLine.split(Regex("\\s+")).filter { it.isNotBlank() }
        val durationUs = (cue.endUs - cue.startUs).coerceAtLeast(250_000L)
        val elapsedUs = (playheadUs - cue.startUs).coerceIn(0L, durationUs)
        val progress = (elapsedUs.toFloat() / durationUs.toFloat()).coerceIn(0f, 1f)

        val introUs = minOf(220_000L, durationUs / 3L).coerceAtLeast(1L)
        val outroUs = minOf(180_000L, durationUs / 4L).coerceAtLeast(1L)
        val introT = (elapsedUs.toFloat() / introUs.toFloat()).coerceIn(0f, 1f)
        val remainingUs = (durationUs - elapsedUs).coerceAtLeast(0L)
        val outroT = (remainingUs.toFloat() / outroUs.toFloat()).coerceIn(0f, 1f)

        return when (style.animationStyle) {
            SubtitleAnimationStyle.NONE -> SubtitleRenderFrame(
                primaryLine = primaryLine,
                primaryWords = words,
                activeWordIndex = -1,
                secondaryLine = secondaryLine,
                alpha = 1f,
                scale = 1f,
                translateYFraction = 0f
            )
            SubtitleAnimationStyle.FADE_POP -> {
                val easeOut = 1f - (1f - introT) * (1f - introT)
                SubtitleRenderFrame(
                    primaryLine = primaryLine,
                    primaryWords = words,
                    activeWordIndex = -1,
                    secondaryLine = secondaryLine,
                    alpha = minOf(easeOut, outroT).coerceIn(0.05f, 1f),
                    scale = 0.88f + (0.12f * easeOut),
                    translateYFraction = 0f
                )
            }
            SubtitleAnimationStyle.SLIDE_UP -> {
                val easeOut = 1f - (1f - introT) * (1f - introT) * (1f - introT)
                SubtitleRenderFrame(
                    primaryLine = primaryLine,
                    primaryWords = words,
                    activeWordIndex = -1,
                    secondaryLine = secondaryLine,
                    alpha = minOf(easeOut, outroT).coerceIn(0.05f, 1f),
                    scale = 1f,
                    translateYFraction = (1f - easeOut) * 0.045f
                )
            }
            SubtitleAnimationStyle.KARAOKE_WORD -> {
                val activeIdx = if (words.isEmpty()) {
                    -1
                } else {
                    (progress * words.size).toInt().coerceIn(0, words.lastIndex)
                }
                val easeOut = 1f - (1f - introT) * (1f - introT)
                val wordPhase = if (words.isEmpty()) 0f else ((progress * words.size) % 1f)
                val popPulse = if (style.karaokeWordPopEnabled) {
                    sin(wordPhase * PI).toFloat().coerceAtLeast(0f)
                } else {
                    0f
                }
                SubtitleRenderFrame(
                    primaryLine = primaryLine,
                    primaryWords = words,
                    activeWordIndex = activeIdx,
                    secondaryLine = secondaryLine,
                    alpha = minOf(easeOut, outroT).coerceIn(0.15f, 1f),
                    scale = (0.96f + (0.04f * easeOut)) + (0.075f * popPulse),
                    translateYFraction = -0.008f * popPulse
                )
            }
            SubtitleAnimationStyle.WORD_BOUNCE -> {
                val activeIdx = if (words.isEmpty()) {
                    -1
                } else {
                    (progress * words.size).toInt().coerceIn(0, words.lastIndex)
                }
                // Per-word energetic spring pulse synced to the word boundary
                val wordPhase = if (words.isEmpty()) 0f else ((progress * words.size) % 1f)
                val bounce = sin(wordPhase * PI).toFloat().coerceAtLeast(0f)
                val popBoost = if (style.karaokeWordPopEnabled) 1.35f else 0.85f
                val easeOut = 1f - (1f - introT) * (1f - introT)
                SubtitleRenderFrame(
                    primaryLine = primaryLine,
                    primaryWords = words,
                    activeWordIndex = activeIdx,
                    secondaryLine = secondaryLine,
                    alpha = minOf(easeOut, outroT).coerceIn(0.2f, 1f),
                    scale = 0.98f + (0.065f * popBoost) * bounce,
                    translateYFraction = (-0.012f * popBoost) * bounce
                )
            }
            SubtitleAnimationStyle.TYPEWRITER -> {
                val revealFrac = (progress / 0.78f).coerceIn(0.08f, 1f)
                val charCount = (primaryLine.length * revealFrac).toInt().coerceIn(1, primaryLine.length.coerceAtLeast(1))
                val visibleLine = if (primaryLine.isEmpty()) "" else primaryLine.take(charCount)
                val visibleWords = visibleLine.split(Regex("\\s+")).filter { it.isNotBlank() }
                SubtitleRenderFrame(
                    primaryLine = visibleLine,
                    primaryWords = visibleWords,
                    activeWordIndex = visibleWords.lastIndex,
                    secondaryLine = secondaryLine,
                    alpha = outroT.coerceIn(0.2f, 1f),
                    scale = 1f,
                    translateYFraction = 0f
                )
            }
            SubtitleAnimationStyle.SCALE_SNAP -> {
                val activeIdx = if (words.isEmpty()) {
                    -1
                } else {
                    (progress * words.size).toInt().coerceIn(0, words.lastIndex)
                }
                // Punchy overshoot settle (1.16 -> 1.0)
                val overshootScale = if (introT < 0.65f) {
                    val t = introT / 0.65f
                    0.76f + 0.40f * (1f - (1f - t) * (1f - t))
                } else {
                    val t = (introT - 0.65f) / 0.35f
                    1.16f - 0.16f * t
                }
                SubtitleRenderFrame(
                    primaryLine = primaryLine,
                    primaryWords = words,
                    activeWordIndex = activeIdx,
                    secondaryLine = secondaryLine,
                    alpha = minOf((introT * 2.2f).coerceIn(0f, 1f), outroT).coerceIn(0.2f, 1f),
                    scale = overshootScale.coerceIn(0.75f, 1.18f),
                    translateYFraction = 0f
                )
            }
        }
    }

    fun resolveComposeFontFamily(
        fontKey: String,
        context: android.content.Context? = null
    ): FontFamily {
        return com.kimo.core.fonts.FontCatalogRepository.resolveComposeFontFamily(context, fontKey)
    }

    fun resolveFontResId(fontKey: String): Int {
        return com.kimo.core.fonts.FontCatalogRepository.resolveFallbackResId(fontKey)
    }
}

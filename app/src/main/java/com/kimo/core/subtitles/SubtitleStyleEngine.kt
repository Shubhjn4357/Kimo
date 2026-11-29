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

enum class SubtitleTemplatePreset(val id: String, val label: String) {
    DEFAULT("default", "Default"),
    HORMOZI("hormozi", "Hormozi"),
    MRBEAST("mrbeast", "MrBeast"),
    MINIMAL("minimal", "Minimal"),
    TIKTOK("tiktok", "TikTok"),
    NEON("neon", "Neon"),
    PODCAST("podcast", "Podcast"),
    DEVANAGARI_CLEAN("devanagari_clean", "Devanagari"),
    BRAND_KIT("brand_kit", "Brand Kit")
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
                animationStyle = SubtitleAnimationStyle.KARAOKE_WORD,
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
                animationStyle = SubtitleAnimationStyle.KARAOKE_WORD,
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
                SubtitleRenderFrame(
                    primaryLine = primaryLine,
                    primaryWords = words,
                    activeWordIndex = activeIdx,
                    secondaryLine = secondaryLine,
                    alpha = minOf(easeOut, outroT).coerceIn(0.15f, 1f),
                    scale = 0.96f + (0.04f * easeOut),
                    translateYFraction = 0f
                )
            }
        }
    }

    fun resolveComposeFontFamily(fontKey: String): FontFamily {
        return when (fontKey) {
            "space_grotesk" -> SpaceGroteskFontFamily
            "plus_jakarta" -> PlusJakartaFontFamily
            "jetbrains_mono" -> JetBrainsMonoFontFamily
            "noto_devanagari" -> NotoDevanagariFontFamily
            else -> PlusJakartaFontFamily
        }
    }

    fun resolveFontResId(fontKey: String): Int {
        return when (fontKey) {
            "space_grotesk" -> R.font.space_grotesk
            "plus_jakarta" -> R.font.plus_jakarta_sans
            "jetbrains_mono" -> R.font.jetbrains_mono
            "noto_devanagari" -> R.font.noto_sans_devanagari
            else -> R.font.plus_jakarta_sans
        }
    }
}

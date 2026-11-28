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
    MINIMAL_STUDIO("minimal_studio", "Studio Pill"),
    KARAOKE_REEL("karaoke_reel", "Karaoke Pop"),
    NEON_GLOW("neon_glow", "Neon Cinema"),
    DEVANAGARI_CLEAN("devanagari_clean", "Devanagari"),
    EDITORIAL_LOWER("editorial_lower", "Editorial"),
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

/**
 * Shared pure-Kotlin subtitle preset, typography, and microsecond-accurate animation evaluator
 * used identically by both Compose live preview and Media3 Transformer MP4 burn-in export.
 */
object SubtitleStyleEngine {

    fun presetSpec(
        preset: SubtitleTemplatePreset,
        brandKit: BrandKitSpec,
        preserveBurnIn: Boolean = true
    ): SubtitleStyleSpec {
        return when (preset) {
            SubtitleTemplatePreset.MINIMAL_STUDIO -> SubtitleStyleSpec(
                templateId = preset.id,
                fontKey = "plus_jakarta",
                fontSizeSp = 16f,
                textColorHex = 0xFFF4F7FB,
                accentColorHex = 0xFFA8F0D8,
                backgroundColorHex = 0xFF0B0D12,
                backgroundAlpha = 0.80f,
                strokeEnabled = false,
                verticalPosition = SubtitleVerticalPlacement.BOTTOM.normalizedY,
                animationStyle = SubtitleAnimationStyle.FADE_POP,
                burnInOnExport = preserveBurnIn
            )
            SubtitleTemplatePreset.KARAOKE_REEL -> SubtitleStyleSpec(
                templateId = preset.id,
                fontKey = "space_grotesk",
                fontSizeSp = 20f,
                textColorHex = 0xFFF4F7FB,
                accentColorHex = 0xFFBCE3FA,
                backgroundColorHex = 0xFF0B0D12,
                backgroundAlpha = 0.72f,
                strokeEnabled = true,
                verticalPosition = 0.78f,
                animationStyle = SubtitleAnimationStyle.KARAOKE_WORD,
                burnInOnExport = preserveBurnIn
            )
            SubtitleTemplatePreset.NEON_GLOW -> SubtitleStyleSpec(
                templateId = preset.id,
                fontKey = "space_grotesk",
                fontSizeSp = 18f,
                textColorHex = 0xFFBCE3FA,
                accentColorHex = 0xFFA8F0D8,
                backgroundColorHex = 0xFF101520,
                backgroundAlpha = 0.86f,
                strokeEnabled = true,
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
                backgroundAlpha = 0.84f,
                strokeEnabled = false,
                verticalPosition = SubtitleVerticalPlacement.BOTTOM.normalizedY,
                animationStyle = SubtitleAnimationStyle.KARAOKE_WORD,
                burnInOnExport = preserveBurnIn
            )
            SubtitleTemplatePreset.EDITORIAL_LOWER -> SubtitleStyleSpec(
                templateId = preset.id,
                fontKey = "jetbrains_mono",
                fontSizeSp = 15f,
                textColorHex = 0xFFF4F7FB,
                accentColorHex = 0xFFFFCA6A,
                backgroundColorHex = 0xFF0B0D12,
                backgroundAlpha = 0.25f,
                strokeEnabled = true,
                verticalPosition = SubtitleVerticalPlacement.BOTTOM.normalizedY,
                animationStyle = SubtitleAnimationStyle.NONE,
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
                verticalPosition = SubtitleVerticalPlacement.BOTTOM.normalizedY,
                animationStyle = SubtitleAnimationStyle.KARAOKE_WORD,
                burnInOnExport = preserveBurnIn
            )
        }
    }

    fun resolveTemplatePreset(templateId: String): SubtitleTemplatePreset {
        return SubtitleTemplatePreset.entries.firstOrNull { it.id == templateId }
            ?: SubtitleTemplatePreset.MINIMAL_STUDIO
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

        val primaryLine = when (displayMode) {
            SubtitleDisplayMode.ORIGINAL -> original
            SubtitleDisplayMode.TRANSLATED -> translated.ifEmpty { original }
            SubtitleDisplayMode.BILINGUAL -> original
        }
        val secondaryLine = if (
            displayMode == SubtitleDisplayMode.BILINGUAL &&
            translated.isNotEmpty() &&
            !translated.equals(original, ignoreCase = true)
        ) {
            translated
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

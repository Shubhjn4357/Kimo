package com.kimo

import com.kimo.core.model.BrandKitSpec
import com.kimo.core.model.EditorProject
import com.kimo.core.model.SubtitleAnimationStyle
import com.kimo.core.model.SubtitleCue
import com.kimo.core.model.SubtitleStyleSpec
import com.kimo.core.subtitles.SubtitleStyleEngine
import com.kimo.core.subtitles.SubtitleTemplatePreset
import com.kimo.core.subtitles.SubtitleVerticalPlacement
import com.kimo.core.translation.SubtitleDisplayMode
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class M8SubtitleStudioUnitTest {

    @Test
    fun subtitlePresetsProduceDistinctSpecsAndBrandKitAdoptsProjectBranding() {
        val brand = BrandKitSpec(
            brandName = "Studio Nova",
            primaryColorHex = 0xFFFFCA6A,
            secondaryColorHex = 0xFFBCE3FA,
            fontKey = "jetbrains_mono"
        )

        val brandStyle = SubtitleStyleEngine.presetSpec(
            preset = SubtitleTemplatePreset.BRAND_KIT,
            brandKit = brand,
            preserveBurnIn = false
        )
        assertEquals("brand_kit", brandStyle.templateId)
        assertEquals("jetbrains_mono", brandStyle.fontKey)
        assertEquals(0xFFFFCA6A, brandStyle.accentColorHex)
        assertEquals(false, brandStyle.burnInOnExport)

        val devanagari = SubtitleStyleEngine.presetSpec(
            preset = SubtitleTemplatePreset.DEVANAGARI_CLEAN,
            brandKit = brand,
            preserveBurnIn = true
        )
        assertEquals("noto_devanagari", devanagari.fontKey)
        assertEquals(SubtitleAnimationStyle.KARAOKE_WORD, devanagari.animationStyle)
        assertTrue(devanagari.burnInOnExport)
    }

    @Test
    fun karaokeAnimationProgressesActiveWordIndexAcrossCueDuration() {
        val cue = SubtitleCue(
            id = "cue_k",
            startUs = 1_000_000L,
            endUs = 5_000_000L,
            originalText = "Create your story offline",
            translatedText = "ऑफ़लाइन अपनी कहानी बनाएं"
        )
        val style = SubtitleStyleSpec(animationStyle = SubtitleAnimationStyle.KARAOKE_WORD)

        val startFrame = SubtitleStyleEngine.evaluateRenderFrame(cue, 1_100_000L, style, SubtitleDisplayMode.BILINGUAL)
        val midFrame = SubtitleStyleEngine.evaluateRenderFrame(cue, 3_100_000L, style, SubtitleDisplayMode.BILINGUAL)
        val endFrame = SubtitleStyleEngine.evaluateRenderFrame(cue, 4_850_000L, style, SubtitleDisplayMode.BILINGUAL)

        assertEquals(4, startFrame.primaryWords.size)
        assertEquals(0, startFrame.activeWordIndex)
        assertEquals(2, midFrame.activeWordIndex)
        assertEquals(3, endFrame.activeWordIndex)
        assertEquals("ऑफ़लाइन अपनी कहानी बनाएं", midFrame.secondaryLine)
    }

    @Test
    fun fadePopSlideUpAndStaticAnimationsEvaluateValidBounds() {
        val cue = SubtitleCue(
            id = "cue_a",
            startUs = 0L,
            endUs = 2_000_000L,
            originalText = "Hello Studio",
            translatedText = "नमस्ते स्टूडियो"
        )

        val popIntro = SubtitleStyleEngine.evaluateRenderFrame(
            cue = cue,
            playheadUs = 50_000L,
            style = SubtitleStyleSpec(animationStyle = SubtitleAnimationStyle.FADE_POP),
            displayMode = SubtitleDisplayMode.ORIGINAL
        )
        assertTrue(popIntro.scale in 0.88f..1.0f)
        assertNull(popIntro.secondaryLine)

        val slideIntro = SubtitleStyleEngine.evaluateRenderFrame(
            cue = cue,
            playheadUs = 40_000L,
            style = SubtitleStyleSpec(animationStyle = SubtitleAnimationStyle.SLIDE_UP),
            displayMode = SubtitleDisplayMode.TRANSLATED
        )
        assertTrue("Slide up intro should start slightly below anchor", slideIntro.translateYFraction > 0f)
        assertEquals("नमस्ते स्टूडियो", slideIntro.primaryLine)

        val slideSettled = SubtitleStyleEngine.evaluateRenderFrame(
            cue = cue,
            playheadUs = 1_000_000L,
            style = SubtitleStyleSpec(animationStyle = SubtitleAnimationStyle.SLIDE_UP),
            displayMode = SubtitleDisplayMode.TRANSLATED
        )
        assertEquals(0f, slideSettled.translateYFraction, 0.0001f)
    }

    @Test
    fun placementAndActiveCueResolutionAndProjectJsonRoundTripWorkCleanly() {
        assertEquals(SubtitleVerticalPlacement.TOP, SubtitleStyleEngine.resolvePlacement(0.16f))
        assertEquals(SubtitleVerticalPlacement.MIDDLE, SubtitleStyleEngine.resolvePlacement(0.50f))
        assertEquals(SubtitleVerticalPlacement.BOTTOM, SubtitleStyleEngine.resolvePlacement(0.86f))

        val cues = listOf(
            SubtitleCue(id = "c1", startUs = 0L, endUs = 1_500_000L, originalText = "First"),
            SubtitleCue(id = "c2", startUs = 2_000_000L, endUs = 3_500_000L, originalText = "Second")
        )
        assertEquals("c1", SubtitleStyleEngine.resolveActiveCue(cues, 500_000L)?.id)
        assertNull(SubtitleStyleEngine.resolveActiveCue(cues, 1_750_000L))
        assertEquals("c2", SubtitleStyleEngine.resolveActiveCue(cues, 2_250_000L)?.id)

        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val project = EditorProject(
            id = "proj_m8",
            name = "Styled Reel",
            subtitleStyle = SubtitleStyleSpec(
                templateId = "neon_glow",
                fontKey = "space_grotesk",
                fontSizeSp = 21f,
                strokeEnabled = true,
                burnInOnExport = true
            )
        )
        val encoded = json.encodeToString(project)
        val decoded = json.decodeFromString<EditorProject>(encoded)
        assertNotNull(decoded.subtitleStyle)
        assertEquals("neon_glow", decoded.subtitleStyle.templateId)
        assertEquals(21f, decoded.subtitleStyle.fontSizeSp, 0.01f)
        assertTrue(decoded.subtitleStyle.strokeEnabled)
    }
}

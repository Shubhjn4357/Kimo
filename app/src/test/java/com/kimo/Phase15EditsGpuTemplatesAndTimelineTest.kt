package com.kimo

import com.kimo.core.color.ColorGradingEngine
import com.kimo.core.model.AspectRatioPreset
import com.kimo.core.model.BrandKitSpec
import com.kimo.core.model.CreationMode
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.EditorTrack
import com.kimo.core.model.ExportResolution
import com.kimo.core.model.SubtitleAnimationStyle
import com.kimo.core.model.SubtitleCue
import com.kimo.core.model.TrackType
import com.kimo.core.motion.MotionPresetEngine
import com.kimo.core.motion.MotionPresetId
import com.kimo.core.motion.MotionTemplateCatalog
import com.kimo.core.subtitles.CaptionStyleCategory
import com.kimo.core.subtitles.SubtitleStyleEngine
import com.kimo.core.subtitles.SubtitleTemplatePreset
import com.kimo.core.translation.SubtitleDisplayMode
import com.kimo.design.components.buildFilterMonogram
import com.kimo.features.studio.DoodleQuickStamp
import com.kimo.features.studio.StudioDoodleEngine
import com.kimo.features.studio.computeVerticalCenterPadDp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase15EditsGpuTemplatesAndTimelineTest {

    @Test
    fun motionTemplateCatalogHasOver220UniqueExecutableTemplatesAcross14Categories() {
        val all = MotionTemplateCatalog.allTemplates
        assertTrue("Expected at least 220 motion templates, found ${all.size}", all.size >= 220)

        val uniqueIds = all.map { it.id }.toSet()
        assertEquals("All template IDs must be unique", all.size, uniqueIds.size)

        val categories = all.map { it.category }.toSet()
        assertTrue("Expected at least 14 distinct categories, found ${categories.size}", categories.size >= 14)

        // Legacy 6 IDs must remain preserved
        val legacyIds = listOf(
            "preset_brand_reveal",
            "preset_ken_burns_story",
            "preset_product_hero",
            "preset_bilingual_reel",
            "preset_kinetic_type",
            "preset_doc_interview"
        )
        legacyIds.forEach { legacy ->
            assertTrue("Legacy template $legacy must exist", legacy in uniqueIds)
        }

        // Every template recipe must reference a real color preset, motion preset, and subtitle style
        val validColorIds = ColorGradingEngine.builtInPresets.map { it.id }.toSet()
        val validMotionIds = MotionPresetId.entries.map { it.name }.toSet()
        val validSubtitleIds = SubtitleTemplatePreset.entries.map { it.id }.toSet()

        all.forEach { tpl ->
            assertTrue("Template ${tpl.id} has unknown colorPresetId ${tpl.colorPresetId}", tpl.colorPresetId in validColorIds)
            assertTrue("Template ${tpl.id} has unknown motionPresetId ${tpl.motionPresetId}", tpl.motionPresetId in validMotionIds)
            assertTrue("Template ${tpl.id} has unknown subtitleTemplateId ${tpl.subtitleTemplateId}", tpl.subtitleTemplateId in validSubtitleIds)
            assertTrue("Template ${tpl.id} headlineSample must not be blank", tpl.headlineSample.isNotBlank())
        }

        // Search & category filtering works cleanly
        val reelsHooks = MotionTemplateCatalog.filterTemplates(category = "Reels Hooks", query = "")
        assertTrue("Reels Hooks category should have 16 templates", reelsHooks.size == 16)
        val searchMatch = MotionTemplateCatalog.filterTemplates(category = "All", query = "hormozi")
        assertTrue("Searching 'hormozi' should return at least 1 template", searchMatch.isNotEmpty())
    }

    @Test
    fun hydrateTemplateProjectAppliesColorMotionSubtitlesAndTransition() {
        val sampleTemplate = MotionTemplateCatalog.allTemplates.first { it.category == "Reels Hooks" }
        val baseProject = EditorProject(
            id = "proj_tpl_test",
            name = "Test",
            notes = "",
            creationMode = CreationMode.BRAND_TEMPLATE,
            aspectRatio = AspectRatioPreset.PORTRAIT_9_16,
            targetResolution = ExportResolution.FHD_1080P,
            width = 1080,
            height = 1920,
            durationUs = 10_000_000L,
            tracks = listOf(
                EditorTrack(
                    id = "track_v1",
                    name = "Video",
                    type = TrackType.VIDEO,
                    clips = listOf(
                        EditorClip(
                            id = "c1",
                            assetId = "a1",
                            label = "Clip 1",
                            timelineStartUs = 0L,
                            sourceStartUs = 0L,
                            sourceEndUs = 5_000_000L
                        ),
                        EditorClip(
                            id = "c2",
                            assetId = "a2",
                            label = "Clip 2",
                            timelineStartUs = 5_000_000L,
                            sourceStartUs = 0L,
                            sourceEndUs = 5_000_000L
                        )
                    )
                ),
                EditorTrack(
                    id = "track_t1",
                    name = "Text",
                    type = TrackType.TEXT,
                    clips = emptyList()
                )
            )
        )

        val hydrated = MotionPresetEngine.hydrateTemplateProject(baseProject, sampleTemplate)
        assertEquals(sampleTemplate.id, hydrated.appliedPresetId)
        assertEquals(sampleTemplate.subtitleTemplateId, hydrated.subtitleStyle.templateId)

        val videoClips = hydrated.tracks.first { it.type == TrackType.VIDEO }.clips
        assertEquals(sampleTemplate.colorPresetId, videoClips[0].colorGrade.presetId)
        assertTrue("Video clips should receive motion keyframes", videoClips[0].keyframes.isNotEmpty())
        assertEquals(sampleTemplate.transitionType, videoClips[1].inTransition.type)

        val textClips = hydrated.tracks.first { it.type == TrackType.TEXT }.clips
        assertEquals(sampleTemplate.headlineSample, textClips.first().label)
    }

    @Test
    fun subtitleCatalogHas28PlusStylesAndAllAnimationModesEvaluateCleanly() {
        val presets = SubtitleTemplatePreset.entries
        assertTrue("Expected >= 28 caption styles, found ${presets.size}", presets.size >= 28)

        val uniqueIds = presets.map { it.id }.toSet()
        assertEquals(presets.size, uniqueIds.size)

        // All categories except ALL have at least 3 presets
        CaptionStyleCategory.entries.filter { it != CaptionStyleCategory.ALL }.forEach { cat ->
            val items = SubtitleStyleEngine.presetsForCategory(cat)
            assertTrue("Category ${cat.label} should have >= 3 styles", items.size >= 3)
        }

        val cue = SubtitleCue(
            id = "cue_1",
            startUs = 0L,
            endUs = 2_000_000L,
            originalText = "Smooth creator captions pop fast"
        )
        val brand = BrandKitSpec()

        SubtitleAnimationStyle.entries.forEach { animStyle ->
            val spec = SubtitleStyleEngine.presetSpec(SubtitleTemplatePreset.HORMOZI, brand)
                .copy(animationStyle = animStyle)
            val early = SubtitleStyleEngine.evaluateRenderFrame(cue, 250_000L, spec, SubtitleDisplayMode.ORIGINAL)
            val mid = SubtitleStyleEngine.evaluateRenderFrame(cue, 1_000_000L, spec, SubtitleDisplayMode.ORIGINAL)
            assertTrue("Alpha must be valid for $animStyle", mid.alpha in 0.05f..1.0f)
            assertTrue("Scale must be positive for $animStyle", mid.scale > 0.5f)
            if (animStyle == SubtitleAnimationStyle.TYPEWRITER) {
                assertTrue(
                    "Typewriter should reveal progressively (${early.primaryLine.length} <= ${mid.primaryLine.length})",
                    early.primaryLine.length <= mid.primaryLine.length
                )
            }
        }
    }

    @Test
    fun doodleQuickStampsGenerateNormalizedPolylines() {
        assertTrue("Expected >= 16 doodle quick stamps, got ${DoodleQuickStamp.entries.size}", DoodleQuickStamp.entries.size >= 16)
        DoodleQuickStamp.entries.forEach { stamp ->
            val pts = StudioDoodleEngine.generateStampPoints(stamp)
            assertTrue("Stamp ${stamp.label} should generate >= 5 points", pts.size >= 5)
            pts.forEach { pt ->
                assertTrue("x out of bounds for ${stamp.label}: ${pt.x}", pt.x in 0f..1f)
                assertTrue("y out of bounds for ${stamp.label}: ${pt.y}", pt.y in 0f..1f)
            }
        }
    }

    @Test
    fun timelineVerticalCenteringPadsShortStacksAndClampsOverflow() {
        // Short 2-track stack (112dp) in a 260dp timeline viewport -> centered at 74dp top/bottom pad
        val padShort = computeVerticalCenterPadDp(viewportHeightDp = 260f, contentHeightDp = 112f)
        assertEquals(74f, padShort, 0.01f)

        // Overflowing 8-track stack (440dp) in a 260dp viewport -> 0dp padding so scrolling starts at top
        val padOverflow = computeVerticalCenterPadDp(viewportHeightDp = 260f, contentHeightDp = 440f)
        assertEquals(0f, padOverflow, 0.01f)
    }

    @Test
    fun proFilterMonogramProducesCrispTwoCharacterCodes() {
        assertEquals("DI", buildFilterMonogram("Disco"))
        assertEquals("TA", buildFilterMonogram("Teal & Amber"))
        assertEquals("K2", buildFilterMonogram("Kodak 2383"))
        assertEquals("BW", buildFilterMonogram("B&W Noir"))
    }
}

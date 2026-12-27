package com.kimo

import com.kimo.core.depth.DepthDistortionMode
import com.kimo.core.depth.DepthKineticMode
import com.kimo.core.depth.DepthLightingMode
import com.kimo.core.depth.DepthMaterialMode
import com.kimo.core.depth.DepthTextCategory
import com.kimo.core.depth.DepthTextFilter
import com.kimo.core.depth.DepthTextTemplateEngine
import com.kimo.core.depth.DepthTypographyTextureCache
import com.kimo.core.model.DepthEffectType
import com.kimo.core.model.DepthPlacement
import com.kimo.core.model.DepthTypographySpec
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.EditorTrack
import com.kimo.core.model.MaskMode
import com.kimo.core.model.TrackType
import com.kimo.core.timeline.TimelineEngine
import com.kimo.features.studio.packDepthTextLanes
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DepthTextTemplateEngineTest {

    @Test
    fun builtInLibrary_has25UniqueTemplatesAcrossAllSixCategories() {
        val templates = DepthTextTemplateEngine.builtInTemplates
        assertEquals(25, templates.size)
        assertEquals(25, templates.map { it.id }.toSet().size)
        assertEquals((1..25).toList(), templates.map { it.number }.sorted())

        val counts = templates.groupingBy { it.category }.eachCount()
        assertEquals(6, counts[DepthTextCategory.SUBJECT])
        assertEquals(6, counts[DepthTextCategory.THREE_D])
        assertEquals(4, counts[DepthTextCategory.NEON])
        assertEquals(3, counts[DepthTextCategory.CINEMATIC])
        assertEquals(3, counts[DepthTextCategory.MOTION])
        assertEquals(3, counts[DepthTextCategory.CREATIVE])
    }

    @Test
    fun applyTemplate_preservesUserCopyAndTimingWhileApplyingStyle() {
        val existing = DepthTypographySpec(
            enabled = false,
            headline = "MY HERO TITLE",
            kicker = "PART TWO",
            startUs = 1_200_000L,
            endUs = 6_800_000L
        )
        val chrome = DepthTextTemplateEngine.findById("08_chrome_metallic")!!
        val applied = DepthTextTemplateEngine.applyTemplate(existing, chrome)

        assertTrue(applied.enabled)
        assertEquals("MY HERO TITLE", applied.headline)
        assertEquals("PART TWO", applied.kicker)
        assertEquals(1_200_000L, applied.startUs)
        assertEquals(6_800_000L, applied.endUs)
        assertEquals("08_chrome_metallic", applied.templateId)
        assertEquals(DepthEffectType.CHROME, applied.effectType)
        assertEquals(DepthPlacement.BEHIND_SUBJECT, applied.placement)
        assertTrue(applied.cutoutOcclusionEnabled)
        assertTrue(applied.extrusionDepth > 0f)
    }

    @Test
    fun applyTemplate_foregroundTemplateDisablesCutoutOcclusion() {
        val front = DepthTextTemplateEngine.findById("04_foreground_float")!!
        val applied = DepthTextTemplateEngine.applyTemplate(DepthTypographySpec(), front)
        assertEquals(DepthPlacement.IN_FRONT, applied.placement)
        assertEquals(MaskMode.NONE, applied.maskMode)
        assertFalse(applied.cutoutOcclusionEnabled)
    }

    @Test
    fun resolveModulePlan_activatesExactReusableModulesPerTemplate() {
        val sandwich = DepthTextTemplateEngine.applyTemplate(
            DepthTypographySpec(),
            DepthTextTemplateEngine.findById("05_split_sandwich")!!
        )
        val sandwichPlan = DepthTextTemplateEngine.resolveModulePlan(sandwich)
        assertTrue(sandwichPlan.splitSandwich)
        assertTrue(sandwichPlan.requiresForegroundCutout)

        val shadow = DepthTextTemplateEngine.applyTemplate(
            DepthTypographySpec(),
            DepthTextTemplateEngine.findById("06_subject_shadow")!!
        )
        val shadowPlan = DepthTextTemplateEngine.resolveModulePlan(shadow)
        assertTrue(shadowPlan.subjectShadowEnabled)
        assertTrue(shadowPlan.shadowEdgeActive)

        val block3d = DepthTextTemplateEngine.applyTemplate(
            DepthTypographySpec(),
            DepthTextTemplateEngine.findById("07_extruded_block")!!
        )
        val blockPlan = DepthTextTemplateEngine.resolveModulePlan(block3d)
        assertTrue(blockPlan.extrusionActive)
        assertTrue(blockPlan.extrusionLayerCount >= 6)
        assertTrue(blockPlan.perspectiveActive)

        val chrome = DepthTextTemplateEngine.applyTemplate(
            DepthTypographySpec(),
            DepthTextTemplateEngine.findById("08_chrome_metallic")!!
        )
        assertEquals(DepthMaterialMode.CHROME, DepthTextTemplateEngine.resolveModulePlan(chrome).materialMode)

        val cyber = DepthTextTemplateEngine.applyTemplate(
            DepthTypographySpec(),
            DepthTextTemplateEngine.findById("14_cyberpunk_glow")!!
        )
        val cyberPlan = DepthTextTemplateEngine.resolveModulePlan(cyber)
        assertEquals(DepthLightingMode.CYBERPUNK, cyberPlan.lightingMode)
        assertTrue(cyberPlan.subjectEdgeRimEnabled)

        val vol = DepthTextTemplateEngine.applyTemplate(
            DepthTypographySpec(),
            DepthTextTemplateEngine.findById("15_volumetric_light")!!
        )
        assertEquals(DepthLightingMode.VOLUMETRIC, DepthTextTemplateEngine.resolveModulePlan(vol).lightingMode)

        val mist = DepthTextTemplateEngine.applyTemplate(
            DepthTypographySpec(),
            DepthTextTemplateEngine.findById("19_atmospheric_float")!!
        )
        val mistPlan = DepthTextTemplateEngine.resolveModulePlan(mist)
        assertTrue(mistPlan.depthBlurActive)
        assertTrue(mistPlan.giantBackground)

        val echo = DepthTextTemplateEngine.applyTemplate(
            DepthTypographySpec(),
            DepthTextTemplateEngine.findById("22_motion_echo")!!
        )
        val echoPlan = DepthTextTemplateEngine.resolveModulePlan(echo)
        assertEquals(DepthKineticMode.ECHO, echoPlan.kineticMode)
        assertEquals(4, echoPlan.echoLayerCount)

        val glitch = DepthTextTemplateEngine.applyTemplate(
            DepthTypographySpec(),
            DepthTextTemplateEngine.findById("23_digital_glitch")!!
        )
        assertEquals(DepthDistortionMode.GLITCH, DepthTextTemplateEngine.resolveModulePlan(glitch).distortionMode)

        val holo = DepthTextTemplateEngine.applyTemplate(
            DepthTypographySpec(),
            DepthTextTemplateEngine.findById("25_holographic_depth")!!
        )
        assertEquals(DepthMaterialMode.HOLOGRAPHIC, DepthTextTemplateEngine.resolveModulePlan(holo).materialMode)
    }

    @Test
    fun filterTemplates_supportsCategoriesFavoritesRecentsCustomAndQuery() {
        val custom = DepthTextTemplateEngine.createCustomTemplate(
            id = "custom_1",
            name = "My Podcast Gold",
            spec = DepthTypographySpec(enabled = true, headline = "PODCAST")
        )
        val all = DepthTextTemplateEngine.builtInTemplates + custom

        assertEquals(6, DepthTextTemplateEngine.filterTemplates(all, DepthTextFilter.THREE_D, emptySet(), emptyList()).size)
        assertEquals(
            listOf("01_behind_classic", "13_neon_depth_rim"),
            DepthTextTemplateEngine.filterTemplates(
                all,
                DepthTextFilter.FAVORITES,
                setOf("01_behind_classic", "13_neon_depth_rim"),
                emptyList()
            ).map { it.id }
        )
        assertEquals(
            listOf("23_digital_glitch", "08_chrome_metallic"),
            DepthTextTemplateEngine.filterTemplates(
                all,
                DepthTextFilter.RECENT,
                emptySet(),
                listOf("23_digital_glitch", "08_chrome_metallic")
            ).map { it.id }
        )
        assertEquals(
            listOf("custom_1"),
            DepthTextTemplateEngine.filterTemplates(all, DepthTextFilter.CUSTOM, emptySet(), emptyList()).map { it.id }
        )
        assertTrue(
            DepthTextTemplateEngine.filterTemplates(all, DepthTextFilter.ALL, emptySet(), emptyList(), "glitch")
                .any { it.id == "23_digital_glitch" }
        )
    }

    @Test
    fun textureCache_evictsLeastRecentlyUsedEntries() {
        val evicted = mutableListOf<String>()
        val cache = DepthTypographyTextureCache<String, Int>(maxEntries = 2) { k, _ ->
            evicted.add(k)
        }
        cache.put("a", 1)
        cache.put("b", 2)
        // Touch "a" so "b" becomes least recently used
        assertEquals(1, cache.get("a"))
        cache.put("c", 3)

        assertEquals(2, cache.size())
        assertEquals(listOf("b"), evicted)
        assertNull(cache.get("b"))
        assertEquals(1, cache.get("a"))
        assertEquals(3, cache.get("c"))
    }

    @Test
    fun specRenderSignature_changesWhenNewTemplateParametersChange() {
        val base = DepthTypographySpec(enabled = true, headline = "DEPTH")
        val sigA = DepthTextTemplateEngine.specRenderSignature(base, 10, 500L)
        val sigB = DepthTextTemplateEngine.specRenderSignature(base.copy(extrusionDepth = 0.6f), 10, 500L)
        val sigC = DepthTextTemplateEngine.specRenderSignature(base.copy(perspectiveX = 20f), 10, 500L)
        assertNotEquals(sigA, sigB)
        assertNotEquals(sigA, sigC)
    }

    @Test
    fun legacyJsonWithoutNewFields_deserializesCleanlyWithDefaults() {
        val json = Json { ignoreUnknownKeys = true }
        val legacyJson = """{"enabled":true,"headline":"LEGACY","fontId":"anton"}"""
        val decoded = json.decodeFromString<DepthTypographySpec>(legacyJson)

        assertTrue(decoded.enabled)
        assertEquals("LEGACY", decoded.headline)
        assertEquals("01_behind_classic", decoded.templateId)
        assertEquals(DepthPlacement.BEHIND_SUBJECT, decoded.placement)
        assertEquals(DepthEffectType.BASIC, decoded.effectType)
        assertEquals(MaskMode.SUBJECT, decoded.maskMode)
        assertEquals(0f, decoded.extrusionDepth, 0.001f)
        assertEquals(0, decoded.echoCount)
    }

    @Test
    fun editorProject_managesMultipleDepthTypographyItemsAndLegacySync() {
        val initial = EditorProject(
            id = "proj_multi",
            name = "Multi Depth",
            depthTypography = DepthTypographySpec(id = "depth_1", enabled = true, headline = "FIRST", startUs = 0L, endUs = 2_000_000L)
        )
        assertEquals(1, initial.effectiveDepthTypographyItems().size)
        assertEquals("FIRST", initial.effectiveDepthTypographyItems().first().headline)

        val addedSpec = DepthTypographySpec(
            id = "depth_2",
            enabled = true,
            headline = "SECOND",
            startUs = 1_000_000L,
            endUs = 4_000_000L
        )
        val withTwo = initial.withAddedDepthTypographyItem(addedSpec)
        assertEquals(2, withTwo.effectiveDepthTypographyItems().size)

        val updated = withTwo.withUpdatedDepthTypographyItem(addedSpec.copy(headline = "SECOND EDITED"))
        assertEquals("SECOND EDITED", updated.effectiveDepthTypographyItems().first { it.id == "depth_2" }.headline)

        val removed = updated.withRemovedDepthTypographyItem("depth_1")
        assertEquals(1, removed.effectiveDepthTypographyItems().size)
        assertEquals("depth_2", removed.depthTypography.id)
        assertEquals("SECOND EDITED", removed.depthTypography.headline)
    }

    @Test
    fun packDepthTextLanes_separatesOverlappingItemsAndReusesNonOverlappingSlots() {
        val a = DepthTypographySpec(id = "a", enabled = true, headline = "ONE", startUs = 0L, endUs = 3_000_000L)
        val b = DepthTypographySpec(id = "b", enabled = true, headline = "TWO", startUs = 1_500_000L, endUs = 4_000_000L)
        val c = DepthTypographySpec(id = "c", enabled = true, headline = "THREE", startUs = 3_100_000L, endUs = 5_000_000L)

        val lanes = packDepthTextLanes(listOf(a, b, c))
        assertEquals(2, lanes.size)
        assertEquals(listOf("a", "c"), lanes[0].map { it.id })
        assertEquals(listOf("b"), lanes[1].map { it.id })
    }

    @Test
    fun reorderTrackLayer_swapsAdjacentTracksAndPersistsZOrder() {
        val textTrack = EditorTrack(
            id = "t_text",
            name = "Text",
            type = TrackType.TEXT,
            clips = listOf(EditorClip(id = "c_text", assetId = "", label = "Title", timelineStartUs = 0L, sourceStartUs = 0L, sourceEndUs = 2_000_000L))
        )
        val overlayTrack = EditorTrack(
            id = "t_overlay",
            name = "Overlay",
            type = TrackType.OVERLAY,
            clips = listOf(EditorClip(id = "c_ov", assetId = "", label = "Ov", timelineStartUs = 0L, sourceStartUs = 0L, sourceEndUs = 2_000_000L))
        )
        val videoTrack = EditorTrack(
            id = "t_video",
            name = "Video",
            type = TrackType.VIDEO,
            clips = listOf(EditorClip(id = "c_vid", assetId = "", label = "Main", timelineStartUs = 0L, sourceStartUs = 0L, sourceEndUs = 3_000_000L))
        )
        val project = EditorProject(id = "p_order", name = "Order", tracks = listOf(textTrack, overlayTrack, videoTrack))
        assertEquals(listOf("t_text", "t_overlay", "t_video"), TimelineEngine.sortTracksForTimelineHierarchy(project.tracks).map { it.id })

        val movedUp = TimelineEngine.reorderTrackLayer(project, "t_overlay", moveUp = true)
        assertEquals(listOf("t_overlay", "t_text", "t_video"), TimelineEngine.sortTracksForTimelineHierarchy(movedUp.tracks).map { it.id })
    }
}

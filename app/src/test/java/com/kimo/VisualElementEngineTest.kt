package com.kimo

import com.kimo.core.model.EditorProject
import com.kimo.core.visualelements.ElementLayer
import com.kimo.core.visualelements.VisualAnimationPreset
import com.kimo.core.visualelements.VisualCategory
import com.kimo.core.visualelements.VisualElement
import com.kimo.core.visualelements.VisualElementAnimationEngine
import com.kimo.core.visualelements.VisualElementType
import com.kimo.core.visualelements.VisualFilter
import com.kimo.core.visualelements.VisualKeyframe
import com.kimo.core.visualelements.VisualOutAnimationPreset
import com.kimo.core.visualelements.VisualTemplateLibrary
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VisualElementEngineTest {

    @Test
    fun builtInTemplates_has30UniqueTemplatesAcrossAll7Categories() {
        val templates = VisualTemplateLibrary.builtInTemplates
        assertEquals(30, templates.size)
        assertEquals(30, templates.map { it.id }.toSet().size)
        assertEquals((1..30).toList(), templates.map { it.number }.sorted())

        val counts = templates.groupingBy { it.category }.eachCount()
        assertEquals(4, counts[VisualCategory.CARDS])
        assertEquals(6, counts[VisualCategory.LABELS])
        assertEquals(4, counts[VisualCategory.CALLOUTS])
        assertEquals(4, counts[VisualCategory.PRODUCTS])
        assertEquals(4, counts[VisualCategory.CHARTS])
        assertEquals(3, counts[VisualCategory.SOCIAL])
        assertEquals(5, counts[VisualCategory.CINEMATIC])
    }

    @Test
    fun instantiateTemplate_usesNormalizedCoordsIncrementsZAndAvoidsOverlap() {
        val card = VisualTemplateLibrary.findById("01_glass_info_card")!!
        val first = VisualTemplateLibrary.instantiateTemplate(
            template = card,
            startTimeMs = 1_000L,
            textOverride = "First Card",
            existingElements = emptyList(),
            useSmartPlacement = true
        )
        assertTrue(first.x in 0f..1f && first.y in 0f..1f)
        assertEquals(1, first.zIndex)
        assertEquals("First Card", first.text)
        assertEquals(1_000L, first.startTimeMs)

        val second = VisualTemplateLibrary.instantiateTemplate(
            template = card,
            startTimeMs = 1_000L,
            textOverride = "Second Card",
            existingElements = listOf(first),
            useSmartPlacement = true
        )
        assertEquals(2, second.zIndex)
        assertTrue(second.x in 0f..1f && second.y in 0f..1f)
        assertNotEquals(first.y, second.y)
    }

    @Test
    fun smartCreateFromInput_routesEachInputTypeToExpectedTemplate() {
        val stat = VisualTemplateLibrary.smartCreateFromInput("+42% growth", 0L, emptyList())
        assertEquals("19_stats_counter", stat.templateId)
        assertEquals(42f, stat.counterTarget, 0.001f)
        assertEquals("+", stat.counterPrefix)
        assertEquals("%", stat.counterSuffix)

        val price = VisualTemplateLibrary.smartCreateFromInput("$49", 0L, emptyList())
        assertEquals("06_price_tag", price.templateId)

        val location = VisualTemplateLibrary.smartCreateFromInput("Tokyo, Japan", 0L, emptyList())
        assertEquals("08_location_tag", location.templateId)

        val mention = VisualTemplateLibrary.smartCreateFromInput("@creator", 0L, emptyList())
        assertEquals("10_mention_tag", mention.templateId)

        val quote = VisualTemplateLibrary.smartCreateFromInput("\"Design is how it works.\"", 0L, emptyList())
        assertEquals("03_editorial_panel", quote.templateId)

        val chart = VisualTemplateLibrary.smartCreateFromInput("bar chart Q4", 0L, emptyList())
        assertEquals("21_bar_chart", chart.templateId)

        val product = VisualTemplateLibrary.smartCreateFromInput(
            rawInput = "New Headphones",
            startTimeMs = 0L,
            existingElements = emptyList(),
            assetUri = "content://media/picker/123"
        )
        assertEquals("15_floating_product", product.templateId)
        assertEquals("content://media/picker/123", product.assetUri)
    }

    @Test
    fun activeElementsAt_filtersByVisibilityAndTimeAndOrdersByLayerThenZ() {
        val uiLow = VisualElement(
            id = "ui",
            templateId = "05_pill_label",
            type = VisualElementType.LABEL,
            layer = ElementLayer.UI_OVERLAY,
            startTimeMs = 0L,
            durationMs = 3_000L,
            zIndex = 1
        )
        val bgHigh = VisualElement(
            id = "bg",
            templateId = "28_gradient_shapes",
            type = VisualElementType.SHAPE,
            layer = ElementLayer.BACKGROUND,
            startTimeMs = 0L,
            durationMs = 3_000L,
            zIndex = 99
        )
        val fgHidden = uiLow.copy(id = "hid", layer = ElementLayer.FOREGROUND, visible = false)
        val fgLater = uiLow.copy(id = "later", layer = ElementLayer.FOREGROUND, startTimeMs = 2_000L)
        val fgActive = uiLow.copy(id = "fg", layer = ElementLayer.FOREGROUND, zIndex = 5)

        val active = VisualElementAnimationEngine.activeElementsAt(
            listOf(uiLow, bgHigh, fgHidden, fgLater, fgActive),
            playheadMs = 1_000L
        )
        assertEquals(listOf("bg", "fg", "ui"), active.map { it.id })
    }

    @Test
    fun evaluateAt_computesEntranceExitCounterAndKeyframeInterpolation() {
        val element = VisualElement(
            id = "ve_anim",
            templateId = "19_stats_counter",
            type = VisualElementType.COUNTER,
            startTimeMs = 1_000L,
            durationMs = 3_000L,
            opacity = 1f,
            scale = 1f,
            animationIn = VisualAnimationPreset.FADE_UP.id,
            animationOut = VisualOutAnimationPreset.FADE_OUT.id
        )

        val atStart = VisualElementAnimationEngine.evaluateAt(element, 1_000L)
        assertEquals(0f, atStart.alpha, 0.001f)
        assertTrue(atStart.translationYNorm > 0f)
        assertEquals(0f, atStart.counterProgress, 0.001f)

        val atMid = VisualElementAnimationEngine.evaluateAt(element, 2_500L)
        assertEquals(1f, atMid.alpha, 0.01f)
        assertEquals(0f, atMid.translationYNorm, 0.01f)
        assertTrue(atMid.counterProgress > 0.9f)

        val atEnd = VisualElementAnimationEngine.evaluateAt(element, 4_000L)
        assertEquals(0f, atEnd.alpha, 0.01f)

        val keyframed = element.copy(
            x = 0.2f,
            y = 0.5f,
            animationIn = VisualAnimationPreset.NONE.id,
            animationOut = VisualOutAnimationPreset.NONE.id,
            keyframes = listOf(
                VisualKeyframe(id = "kf_1", offsetMs = 0L, x = 0.2f, scale = 1.0f, rotation = 0f, opacity = 1f),
                VisualKeyframe(id = "kf_2", offsetMs = 1_000L, x = 0.6f, scale = 2.0f, rotation = 20f, opacity = 0.5f)
            )
        )
        val kfMid = VisualElementAnimationEngine.evaluateAt(keyframed, 1_500L)
        assertTrue(kfMid.translationXNorm > 0f)
        assertTrue(kfMid.scale > 1.5f)
        assertTrue(kfMid.rotationDeg > 10f)
        assertTrue(kfMid.alpha < 0.75f)
    }

    @Test
    fun timelineOperations_splitDuplicateTrimZOrderStyleAndGroupWork() {
        val base = VisualElement(
            id = "ve_1",
            templateId = "01_glass_info_card",
            type = VisualElementType.CARD,
            startTimeMs = 0L,
            durationMs = 4_000L,
            x = 0.5f,
            y = 0.5f,
            backgroundColor = 0xFF112233L,
            accentColor = 0xFF445566L,
            cornerRadius = 18f,
            zIndex = 1
        )

        // Split
        val split = VisualElementAnimationEngine.splitAtTimeMs(listOf(base), "ve_1", 1_500L)
        assertEquals(2, split.size)
        assertEquals(1_500L, split[0].durationMs)
        assertEquals(1_500L, split[1].startTimeMs)
        assertEquals(2_500L, split[1].durationMs)

        // Duplicate
        val (dupedList, cloneId) = VisualElementAnimationEngine.duplicateElement(listOf(base), "ve_1")
        assertNotNull(cloneId)
        assertEquals(2, dupedList.size)
        assertTrue(dupedList[1].zIndex > base.zIndex)

        // Trim clamps minimum duration
        val trimmed = VisualElementAnimationEngine.trimElement(listOf(base), "ve_1", -500L, 50L)
        assertEquals(0L, trimmed.first().startTimeMs)
        assertEquals(300L, trimmed.first().durationMs)

        // Z-order move
        val movedBack = VisualElementAnimationEngine.moveZOrder(dupedList, cloneId!!, bringForward = false)
        assertTrue(movedBack.first { it.id == cloneId }.zIndex < base.zIndex)

        // Copy / paste style
        val style = VisualElementAnimationEngine.extractStyle(base)
        val other = VisualElement(
            id = "ve_2",
            templateId = "05_pill_label",
            type = VisualElementType.LABEL,
            backgroundColor = 0xFF000000L,
            accentColor = 0xFFFFFFFFL,
            cornerRadius = 4f
        )
        val pasted = VisualElementAnimationEngine.pasteStyle(other, style)
        assertEquals(0xFF112233L, pasted.backgroundColor)
        assertEquals(0xFF445566L, pasted.accentColor)
        assertEquals(18f, pasted.cornerRadius, 0.001f)

        // Group / ungroup
        val grouped = VisualElementAnimationEngine.groupElements(listOf(base, other), setOf("ve_1", "ve_2"))
        val grpId = grouped.first().groupId
        assertNotNull(grpId)
        assertEquals(grpId, grouped[1].groupId)
        val ungrouped = VisualElementAnimationEngine.ungroupElements(grouped, grpId!!)
        assertNull(ungrouped[0].groupId)
        assertNull(ungrouped[1].groupId)
    }

    @Test
    fun frameSignature_changesOnStateOrTimeChanges() {
        val el = VisualElement(id = "ve_sig", templateId = "05_pill_label", type = VisualElementType.LABEL, text = "HI")
        assertEquals("EMPTY", VisualElementAnimationEngine.frameSignature(emptyList(), 0L))
        val sigA = VisualElementAnimationEngine.frameSignature(listOf(el), 100L)
        val sigB = VisualElementAnimationEngine.frameSignature(listOf(el.copy(text = "BYE")), 100L)
        val sigC = VisualElementAnimationEngine.frameSignature(listOf(el), 500L)
        assertNotEquals(sigA, sigB)
        assertNotEquals(sigA, sigC)
    }

    @Test
    fun filterTemplates_supportsCategoriesFavoritesRecentsCustomAndQuery() {
        val sampleEl = VisualElement(id = "ve_c", templateId = "01_glass_info_card", type = VisualElementType.CARD, text = "Brand Card")
        val custom = VisualTemplateLibrary.createCustomTemplate("custom_ve_1", "Brand Card", sampleEl)
        val all = VisualTemplateLibrary.builtInTemplates + custom

        assertEquals(4, VisualTemplateLibrary.filterTemplates(all, VisualFilter.CARDS, emptySet(), emptyList()).size)
        assertEquals(
            listOf("06_price_tag", "21_bar_chart"),
            VisualTemplateLibrary.filterTemplates(
                all,
                VisualFilter.FAVORITES,
                setOf("06_price_tag", "21_bar_chart"),
                emptyList()
            ).map { it.id }
        )
        assertEquals(
            listOf("30_cinematic_frame", "08_location_tag"),
            VisualTemplateLibrary.filterTemplates(
                all,
                VisualFilter.RECENT,
                emptySet(),
                listOf("30_cinematic_frame", "08_location_tag")
            ).map { it.id }
        )
        assertEquals(
            listOf("custom_ve_1"),
            VisualTemplateLibrary.filterTemplates(all, VisualFilter.CUSTOM, emptySet(), emptyList()).map { it.id }
        )
        assertTrue(
            VisualTemplateLibrary.filterTemplates(all, VisualFilter.ALL, emptySet(), emptyList(), "pedestal")
                .any { it.id == "16_product_pedestal" }
        )
    }

    @Test
    fun legacyEditorProjectJsonWithoutVisualElements_deserializesCleanly() {
        val json = Json { ignoreUnknownKeys = true }
        val legacyJson = """{"id":"proj_1","name":"Legacy Edit"}"""
        val decoded = json.decodeFromString<EditorProject>(legacyJson)
        assertEquals("proj_1", decoded.id)
        assertEquals("Legacy Edit", decoded.name)
        assertTrue(decoded.visualElements.isEmpty())
    }
}

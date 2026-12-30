package com.kimo

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.kimo.core.audio.SoundCategory
import com.kimo.core.audio.SoundLibraryCatalog
import com.kimo.core.color.ColorGradingEngine
import com.kimo.core.media.LocalStickerGraphicPack
import com.kimo.core.media.StockBrollItem
import com.kimo.core.motion.MotionPresetId
import com.kimo.core.motion.MotionTemplateCatalog
import com.kimo.core.motion.TimelineTransitionType
import com.kimo.core.storage.ModelRegistryRepository
import com.kimo.core.subtitles.SubtitleTemplatePreset
import com.kimo.features.studio.StockBrollDurationFilter
import com.kimo.features.studio.StockBrollPrefs
import com.kimo.features.studio.StockBrollPrefsStore
import com.kimo.features.studio.aspectRatioBadgeLabel
import com.kimo.features.studio.filterAndSortStockBroll
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Audit95IntegrityVerificationTest {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @Test
    fun all36BundledSoundsAnd6MusicBedsExistWithMetadata() {
        val sounds = SoundLibraryCatalog.builtInSounds
        assertEquals("Expected 36 built-in sounds", 36, sounds.size)
        assertEquals("All sound IDs must be unique", sounds.size, sounds.map { it.id }.toSet().size)

        val musicBeds = sounds.filter { it.category == SoundCategory.MUSIC }
        assertEquals("Expected 6 stereo 32s music beds", 6, musicBeds.size)

        musicBeds.forEach { bed ->
            assertEquals("Music bed ${bed.id} should be 32s", 32000L, bed.durationMs)
            val meta = SoundLibraryCatalog.metadataFor(bed.id)
            assertNotNull("Missing BPM/key metadata for ${bed.id}", meta)
            assertNotNull("Missing BPM for ${bed.id}", meta?.bpm)
            assertNotNull("Missing musical key for ${bed.id}", meta?.musicalKey)

            val rawResId = context.resources.getIdentifier("kimo_${bed.synthPresetKey}", "raw", context.packageName)
            assertTrue("Missing raw resource kimo_${bed.synthPresetKey}", rawResId != 0)
            val byteCount = context.resources.openRawResource(rawResId).use { it.readBytes().size }
            assertTrue("Music bed ${bed.id} should be > 50 KB (got $byteCount bytes)", byteCount > 50_000)
        }

        sounds.forEach { sound ->
            val rawResId = context.resources.getIdentifier("kimo_${sound.synthPresetKey}", "raw", context.packageName)
            assertTrue("Missing bundled raw asset kimo_${sound.synthPresetKey}", rawResId != 0)
            assertNotNull("Missing audio metadata for ${sound.id}", SoundLibraryCatalog.metadataFor(sound.id))
        }
    }

    @Test
    fun all40EditorialStickersHaveUniqueIdsAndRenderNonEmptyPngs() {
        val specs = LocalStickerGraphicPack.builtInGraphics
        assertEquals("Expected 40 editorial stickers/graphics", 40, specs.size)
        assertEquals("All sticker IDs must be unique", specs.size, specs.map { it.id }.toSet().size)

        specs.forEach { spec ->
            val (resolved, file) = LocalStickerGraphicPack.ensureGraphicPngFile(context, spec.id)
            assertEquals(spec.id, resolved.id)
            assertTrue("Sticker PNG missing for ${spec.id}", file.exists())
            assertTrue("Sticker PNG too small for ${spec.id}: ${file.length()} bytes", file.length() > 256L)
        }
    }

    @Test
    fun modelRegistryCatalogPassesIntegrityAndSizeChecks() {
        val errors = ModelRegistryRepository.validateCatalogIntegrity()
        assertTrue("Catalog integrity errors: $errors", errors.isEmpty())

        val starters = ModelRegistryRepository.recommendedStarterSpecs()
        assertTrue("Must have at least 2 direct-downloadable starters", starters.size >= 2)
        starters.forEach { starter ->
            assertTrue("Starter ${starter.id} must be direct downloadable", ModelRegistryRepository.isDirectDownloadable(starter))
        }

        val whisperTiny = ModelRegistryRepository.BUILT_IN_CATALOG.first { it.id == "whisper_tiny_multi_onnx" }
        val totalMb = ModelRegistryRepository.totalInstallSizeMb(whisperTiny)
        assertTrue("Expected Whisper Tiny total install size > 70 MB (got $totalMb)", totalMb > 70.0)

        val opusRef = ModelRegistryRepository.BUILT_IN_CATALOG.first { it.id == "opus_mt_en_hi" }
        assertFalse("Archive HTML repo URL must not be treated as direct binary", ModelRegistryRepository.isDirectDownloadable(opusRef))
    }

    @Test
    fun allMotionTemplatesResolveToValidColorMotionSubtitleAndCanonicalTransitions() {
        val validColors = ColorGradingEngine.builtInPresets.map { it.id }.toSet()
        val validMotions = MotionPresetId.entries.map { it.name }.toSet()
        val validSubs = SubtitleTemplatePreset.entries.map { it.id }.toSet()
        val validTransitions = TimelineTransitionType.entries.map { it.id }.toSet()

        val templates = MotionTemplateCatalog.allTemplates
        assertTrue("Expected 250+ templates (got ${templates.size})", templates.size >= 250)
        assertEquals("Template IDs must be unique", templates.size, templates.map { it.id }.toSet().size)

        templates.forEach { tpl ->
            assertTrue("${tpl.id}: invalid colorPresetId=${tpl.colorPresetId}", tpl.colorPresetId in validColors)
            assertTrue("${tpl.id}: invalid motionPresetId=${tpl.motionPresetId}", tpl.motionPresetId in validMotions)
            assertTrue("${tpl.id}: invalid subtitleTemplateId=${tpl.subtitleTemplateId}", tpl.subtitleTemplateId in validSubs)
            assertTrue("${tpl.id}: non-canonical transitionType=${tpl.transitionType}", tpl.transitionType in validTransitions)
            assertNotEquals("${tpl.id}: transition should not resolve to NONE", TimelineTransitionType.NONE, TimelineTransitionType.fromId(tpl.transitionType))
            val summary = MotionTemplateCatalog.describeTemplate(tpl)
            assertTrue("${tpl.id}: summary should contain duration & aspect", summary.contains("${tpl.defaultDurationSec}s") && summary.contains(tpl.defaultAspect.label))
        }
    }

    @Test
    fun legacyTransitionAliasesResolveWithoutFallingBackToNone() {
        assertEquals(TimelineTransitionType.CROSS_DISSOLVE, TimelineTransitionType.fromId("dissolve"))
        assertEquals(TimelineTransitionType.DIP_TO_BLACK, TimelineTransitionType.fromId("fade_black"))
        assertEquals(TimelineTransitionType.GLITCH_FLASH, TimelineTransitionType.fromId("flash_white"))
        assertEquals(TimelineTransitionType.RGB_GLITCH, TimelineTransitionType.fromId("glitch"))
        assertEquals(TimelineTransitionType.WHIP_PAN, TimelineTransitionType.fromId("whip_left"))
    }

    @Test
    fun stockBrollFiltersFavoritesAndAspectBadgesWorkCleanly() {
        val portraitShort = StockBrollItem(
            id = "p_short", title = "Vertical Neon", sourceLabel = "Internet Archive",
            licenseLabel = "Public Domain", videoUrl = "https://example.com/a.mp4",
            thumbnailUrl = null, width = 720, height = 1280, durationSec = 7, fileSizeBytes = 1_500_000L
        )
        val landscapeMed = StockBrollItem(
            id = "l_med", title = "Wide Forest", sourceLabel = "Wikimedia Commons",
            licenseLabel = "CC-BY", videoUrl = "https://example.com/b.webm",
            thumbnailUrl = null, width = 1920, height = 1080, durationSec = 18, fileSizeBytes = 4_200_000L
        )
        val landscapeLong = StockBrollItem(
            id = "l_long", title = "Long Skyline", sourceLabel = "Internet Archive",
            licenseLabel = "Public Domain", videoUrl = "https://example.com/c.mp4",
            thumbnailUrl = null, width = 1280, height = 720, durationSec = 45, fileSizeBytes = 12_000_000L
        )
        val pool = listOf(landscapeLong, landscapeMed, portraitShort)

        assertEquals("9:16", aspectRatioBadgeLabel(720, 1280))
        assertEquals("16:9", aspectRatioBadgeLabel(1920, 1080))
        assertEquals("1:1", aspectRatioBadgeLabel(1080, 1080))

        // Duration filters
        assertEquals(listOf("p_short"), filterAndSortStockBroll(pool, StockBrollDurationFilter.SHORT, false, false, false, emptySet(), emptySet()).map { it.id })
        assertEquals(listOf("l_med"), filterAndSortStockBroll(pool, StockBrollDurationFilter.MEDIUM, false, false, false, emptySet(), emptySet()).map { it.id })
        assertEquals(listOf("l_long"), filterAndSortStockBroll(pool, StockBrollDurationFilter.LONG, false, false, false, emptySet(), emptySet()).map { it.id })

        // Vertical first sorting
        assertEquals("p_short", filterAndSortStockBroll(pool, StockBrollDurationFilter.ALL, true, false, false, emptySet(), emptySet()).first().id)

        // Favorites & recent searches persistence
        val prefs1 = StockBrollPrefsStore.toggleFavorite(StockBrollPrefs(), portraitShort)
        val prefs2 = StockBrollPrefsStore.recordRecentSearch(prefs1, "sunset drone")
        StockBrollPrefsStore.save(context, prefs2)
        val loaded = StockBrollPrefsStore.load(context)
        assertTrue("p_short" in loaded.favoriteIds)
        assertEquals(listOf("sunset drone"), loaded.recentSearches)

        assertEquals(
            listOf("p_short"),
            filterAndSortStockBroll(pool, StockBrollDurationFilter.ALL, false, true, false, loaded.favoriteIds, emptySet()).map { it.id }
        )
        assertEquals(
            listOf("l_med"),
            filterAndSortStockBroll(pool, StockBrollDurationFilter.ALL, false, false, true, emptySet(), setOf("l_med")).map { it.id }
        )

        // Cleanup test prefs file
        File(context.filesDir, "stock_broll_prefs.json").delete()
    }
}

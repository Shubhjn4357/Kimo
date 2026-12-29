package com.kimo.ai.tools

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.kimo.ai.inspector.MediaManifest
import com.kimo.ai.inspector.SilenceGapMs
import com.kimo.ai.inspector.SubjectSafeZone
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.EditorTrack
import com.kimo.core.model.KeyframeProperty
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import com.kimo.core.model.SubtitleCue
import com.kimo.core.model.TrackType
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.longOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class EditorialToolPhase3Test {

    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun sampleProject(): EditorProject = EditorProject(
        id = "p_tools",
        name = "Copilot Phase 3",
        assets = listOf(
            MediaAsset(id = "av", uri = "file:///tmp/v.mp4", displayName = "v.mp4", mediaType = MediaType.VIDEO, durationUs = 8_000_000L, width = 1080, height = 1920),
            MediaAsset(id = "am", uri = "file:///tmp/m.mp3", displayName = "m.mp3", mediaType = MediaType.AUDIO, durationUs = 8_000_000L)
        ),
        tracks = listOf(
            EditorTrack(
                id = "tv",
                name = "Video",
                type = TrackType.VIDEO,
                clips = listOf(EditorClip("cv1", "av", "Main", 0L, 0L, 8_000_000L))
            ),
            EditorTrack(
                id = "tm",
                name = "Music",
                type = TrackType.MUSIC,
                clips = listOf(EditorClip("cm1", "am", "BGM", 0L, 0L, 8_000_000L))
            )
        ),
        subtitles = listOf(
            SubtitleCue("s1", 300_000L, 1_900_000L, "Half this app copied our edits"),
            SubtitleCue("s2", 3_000_000L, 5_000_000L, "We are Barsol Media")
        ),
        durationUs = 8_000_000L
    )

    private fun sampleManifest(): MediaManifest = MediaManifest(
        projectId = "p_tools",
        durationMs = 8000L,
        silenceIntervals = listOf(SilenceGapMs(2100L, 2750L, -46f)),
        beatPeaksMs = listOf(1200L, 3200L),
        subjectBounds = SubjectSafeZone(0.26f, 0.16f, 0.74f, 0.68f, 0.90f)
    )

    @Test
    fun registryDeclaresExactly18AtomicTools() {
        val declarations = EditorialToolRegistry.allDeclarations
        assertEquals(18, declarations.size)
        assertEquals(18, EditorialToolRegistry.TOOL_NAMES.size)
        assertTrue(EditorialToolRegistry.TOOL_NAMES.contains("apply_transition"))
        assertTrue(EditorialToolRegistry.TOOL_NAMES.contains("add_curved_path_caption"))
        assertTrue(EditorialToolRegistry.TOOL_NAMES.contains("rollback_to_snapshot"))
        assertTrue(EditorialToolRegistry.TOOL_NAMES.contains("save_style_preference"))
    }

    @Test
    fun styleMemoryStorePersistsAcrossInstancesAndCapturesNaturalCorrections() {
        val storeA = StyleMemoryStore(context)
        storeA.clear()
        storeA.captureFromUserPrompt("less red flash")
        storeA.captureFromUserPrompt("always keep cream captions")

        val storeB = StyleMemoryStore(context)
        val loaded = storeB.load()
        assertTrue(loaded.bannedChoices.any { it.contains("less red flash", ignoreCase = true) })
        assertTrue(loaded.preferences.any { it.contains("cream captions", ignoreCase = true) })
        val section = storeB.buildPromptSection()
        assertTrue(section.contains("Avoid / banned choices"))
        assertTrue(section.contains("Preferred choices"))
        storeB.clear()
    }

    @Test
    fun timelineToolExecutorExecutesAllEditorialMutationsAndRollbacks() {
        runBlocking {
            val snapshotMgr = TimelineSnapshotManager()
            val memoryStore = StyleMemoryStore(context).apply { clear() }
            val executor = TimelineToolExecutor(snapshotMgr, memoryStore)

            var project = sampleProject()
            val manifest = sampleManifest()

            // 1. Snapshot
            val snapRes = executor.execute(
                "create_timeline_snapshot",
                mapOf("label" to JsonPrimitive("Initial")),
                project,
                manifest
            )
            val snapId = snapRes.responseJson["snapshotId"]!!.toString().trim('"')
            assertTrue(snapshotMgr.canRollback())

            // 2. Remove dead air
            val trimRes = executor.execute(
                "remove_dead_air",
                mapOf("minSilenceMs" to JsonPrimitive(280)),
                project,
                manifest
            )
            assertTrue(trimRes.didMutate)
            project = trimRes.updatedProject

            // 3. Punch-in zoom
            val punchRes = executor.execute(
                "split_and_punch_in",
                mapOf("timestampMs" to JsonPrimitive(1200), "scale" to JsonPrimitive(1.22)),
                project,
                manifest
            )
            project = punchRes.updatedProject
            assertEquals(1_200_000L, punchRes.pill.seekTimeUs)

            // 4. Behind-subject text, curved caption, kinetic card, silhouette card, card fan, shader, color, sfx, ducking
            project = executor.execute(
                "add_behind_subject_text",
                mapOf("headline" to JsonPrimitive("VIRAL"), "startMs" to JsonPrimitive(400), "color" to JsonPrimitive("CRIMSON")),
                project,
                manifest
            ).updatedProject
            project = executor.execute(
                "add_curved_path_caption",
                mapOf("text" to JsonPrimitive("copied our transitions"), "emphasizedWord" to JsonPrimitive("transitions"), "startMs" to JsonPrimitive(500)),
                project,
                manifest
            ).updatedProject
            project = executor.execute(
                "insert_kinetic_text_card",
                mapOf("topWord" to JsonPrimitive("IT"), "middleWord" to JsonPrimitive("WON'T"), "bottomWord" to JsonPrimitive("WORK."), "startMs" to JsonPrimitive(1800)),
                project,
                manifest
            ).updatedProject
            project = executor.execute(
                "insert_silhouette_card",
                mapOf("headline" to JsonPrimitive("ONE THING"), "startMs" to JsonPrimitive(3200)),
                project,
                manifest
            ).updatedProject
            project = executor.execute(
                "add_floating_3d_card_fan",
                mapOf(
                    "cardTitles" to buildJsonArray { add(JsonPrimitive("HOOK")); add(JsonPrimitive("PACE")); add(JsonPrimitive("SCORE")) },
                    "startMs" to JsonPrimitive(3500)
                ),
                project,
                manifest
            ).updatedProject
            project = executor.execute(
                "apply_transition",
                mapOf("shaderType" to JsonPrimitive("barsol_whip_pillar"), "startMs" to JsonPrimitive(1200), "durationMs" to JsonPrimitive(260)),
                project,
                manifest
            ).updatedProject
            project = executor.execute(
                "apply_color_grade",
                mapOf("contrast" to JsonPrimitive(0.28)),
                project,
                manifest
            ).updatedProject
            project = executor.execute(
                "add_sfx_cue",
                mapOf("sfxPreset" to JsonPrimitive("whoosh_whip"), "timestampMs" to JsonPrimitive(1200)),
                project,
                manifest
            ).updatedProject
            project = executor.execute(
                "mix_bgm_with_ducking",
                mapOf("duckDb" to JsonPrimitive(-10.0)),
                project,
                manifest
            ).updatedProject

            assertTrue(project.depthTypographyItems.isNotEmpty())
            assertTrue(project.barsolCurvedCaptions.isNotEmpty())
            assertTrue(project.barsolKineticCards.isNotEmpty())
            assertTrue(project.barsolSilhouetteCards.isNotEmpty())
            assertTrue(project.barsolCardDecks.isNotEmpty())
            assertTrue(project.barsolShaderCues.isNotEmpty())
            assertTrue(project.tracks.any { it.type == TrackType.SFX && it.clips.isNotEmpty() })
            assertTrue(
                project.tracks.first { it.type == TrackType.MUSIC }.clips.first().keyframes.any {
                    it.property == KeyframeProperty.VOLUME && it.value < 0.7f
                }
            )

            // 5. Inspect state reflects all additions
            val inspectRes = executor.execute("inspect_project_state", emptyMap(), project, manifest)
            assertEquals(1L, inspectRes.responseJson["shaderCueCount"]?.let { (it as JsonPrimitive).longOrNull })

            // 6. Save preference tool
            executor.execute(
                "save_style_preference",
                mapOf("preference" to JsonPrimitive("no flash white cuts"), "isAvoidance" to JsonPrimitive(true)),
                project,
                manifest
            )
            assertFalse(memoryStore.load().bannedChoices.isEmpty())

            // 7. Rollback restores clean original state
            val rollbackRes = executor.execute(
                "rollback_to_snapshot",
                mapOf("snapshotId" to JsonPrimitive(snapId)),
                project,
                manifest
            )
            assertTrue(rollbackRes.didMutate)
            assertTrue(rollbackRes.updatedProject.barsolShaderCues.isEmpty())
            assertTrue(rollbackRes.updatedProject.barsolCurvedCaptions.isEmpty())
            memoryStore.clear()
        }
    }
}

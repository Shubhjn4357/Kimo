package com.kimo.ai.critic

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.kimo.ai.barsol.BarsolEditorialV1
import com.kimo.ai.inspector.MediaManifest
import com.kimo.ai.inspector.SubjectSafeZone
import com.kimo.ai.tools.StyleMemoryStore
import com.kimo.ai.tools.TimelineSnapshotManager
import com.kimo.ai.tools.TimelineToolExecutor
import com.kimo.core.ai.GeminiGatewayOutcome
import com.kimo.core.ai.KimoGeminiGateway
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.EditorTrack
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import com.kimo.core.model.TrackType
import com.kimo.core.rendering.BarsolShaderType
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SelfGradingLoopPhase4Test {

    private fun buildBaseProject(): EditorProject {
        return EditorProject(
            id = "proj_phase4",
            name = "Phase 4 Test",
            tracks = listOf(
                EditorTrack(
                    id = "trk_video",
                    name = "Video",
                    type = TrackType.VIDEO,
                    clips = listOf(
                        EditorClip("clip_1", "asset_1", "Clip 1", 0L, 0L, 5_000_000L)
                    )
                ),
                EditorTrack(id = "trk_audio", name = "Audio", type = TrackType.AUDIO, clips = emptyList())
            ),
            assets = listOf(
                MediaAsset(
                    id = "asset_1",
                    uri = "file:///tmp/test.mp4",
                    displayName = "Clip 1",
                    mediaType = MediaType.VIDEO,
                    durationUs = 5_000_000L
                )
            ),
            subjectSafeZone = SubjectSafeZone(left = 0.25f, top = 0.14f, right = 0.75f, bottom = 0.72f),
            durationUs = 5_000_000L
        )
    }

    @Test
    fun loopRefinesScoreBelowThresholdAndStopsWhenTargetMet(): Unit {
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val snapshotManager = TimelineSnapshotManager()
            val memoryStore = StyleMemoryStore(context).apply { clear() }
            val executor = TimelineToolExecutor(snapshotManager, memoryStore)
            val controller = SelfGradingLoopController(
                context = context,
                geminiGateway = KimoGeminiGateway(context),
                toolExecutor = executor,
                snapshotManager = snapshotManager,
                styleMemoryStore = memoryStore
            )

            val mockEvaluator = SelfGradeEvaluator { _, _, reviewBitmap, iteration, _ ->
                assertTrue("Expected composite visual review bitmap", reviewBitmap != null && reviewBitmap.width == 960)
                if (iteration == 1) {
                    GeminiGatewayOutcome.Success(
                        data = SelfGradeReport(
                            scores = SelfGradeRubricScores(
                                maskIntegrityScore = 12,
                                captionSafeZoneScore = 11,
                                pacingRhythmScore = 10,
                                typographyPaletteScore = 12,
                                transitionShaderScore = 11,
                                audioVisualSyncScore = 12
                            ), // Total = 68
                            criticalDefects = listOf("Missing curved caption", "No pillar wipe transition"),
                            summary = "Needs stronger Barsol hook & transition punctuation.",
                            suggestedPatches = listOf(
                                SelfGradePatchAction(
                                    toolName = "add_curved_path_caption",
                                    argsJson = mapOf(
                                        "text" to "Steal our edits",
                                        "emphasizedWord" to "edits",
                                        "pathMode" to "ARC_BELOW_SHOULDERS",
                                        "startMs" to "0",
                                        "durationMs" to "1500"
                                    )
                                ),
                                SelfGradePatchAction(
                                    toolName = "apply_transition",
                                    argsJson = mapOf(
                                        "shaderType" to BarsolShaderType.WHIP_PAN_PILLAR_WIPE.id,
                                        "startMs" to "1200",
                                        "durationMs" to "280"
                                    )
                                )
                            ),
                            iterationIndex = 1
                        ),
                        modelUsed = "test-critic"
                    )
                } else {
                    GeminiGatewayOutcome.Success(
                        data = SelfGradeReport(
                            scores = SelfGradeRubricScores(
                                maskIntegrityScore = 18,
                                captionSafeZoneScore = 19,
                                pacingRhythmScore = 14,
                                typographyPaletteScore = 14,
                                transitionShaderScore = 13,
                                audioVisualSyncScore = 13
                            ), // Total = 91
                            criticalDefects = emptyList(),
                            summary = "Editorial pacing, safe-zone captions, and shader wipe all sharp.",
                            suggestedPatches = emptyList(),
                            iterationIndex = 2
                        ),
                        modelUsed = "test-critic"
                    )
                }
            }

            val result = controller.runClosedLoopOptimization(
                initialProject = buildBaseProject(),
                maxIterations = 3,
                evaluator = mockEvaluator
            )

            assertEquals(listOf(68, 91), result.iterationScores)
            assertFalse(result.rolledBackDueToRegression)
            assertEquals(91, result.finalReport.scores.totalScore)
            assertTrue(result.finalProject.barsolCurvedCaptions.isNotEmpty())
            assertTrue(result.finalProject.barsolShaderCues.isNotEmpty())
            assertEquals(2, result.appliedPatches.size)
        }
    }

    @Test
    fun loopRollsBackAutomaticallyOnScoreRegression(): Unit {
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val snapshotManager = TimelineSnapshotManager()
            val memoryStore = StyleMemoryStore(context).apply { clear() }
            val executor = TimelineToolExecutor(snapshotManager, memoryStore)
            val controller = SelfGradingLoopController(
                context = context,
                geminiGateway = KimoGeminiGateway(context),
                toolExecutor = executor,
                snapshotManager = snapshotManager,
                styleMemoryStore = memoryStore
            )

            val regressingEvaluator = SelfGradeEvaluator { _, _, _, iteration, _ ->
                if (iteration == 1) {
                    GeminiGatewayOutcome.Success(
                        data = SelfGradeReport(
                            scores = SelfGradeRubricScores(
                                maskIntegrityScore = 16,
                                captionSafeZoneScore = 16,
                                pacingRhythmScore = 13,
                                typographyPaletteScore = 13,
                                transitionShaderScore = 12,
                                audioVisualSyncScore = 12
                            ), // 82
                            criticalDefects = listOf("Slightly tight intro hook"),
                            suggestedPatches = listOf(
                                SelfGradePatchAction(
                                    toolName = "insert_kinetic_text_card",
                                    argsJson = mapOf(
                                        "topWord" to "DON'T",
                                        "middleWord" to "BLINK",
                                        "bottomWord" to "NOW",
                                        "startMs" to "1500",
                                        "durationMs" to "900"
                                    )
                                )
                            )
                        ),
                        modelUsed = "test-critic"
                    )
                } else {
                    GeminiGatewayOutcome.Success(
                        data = SelfGradeReport(
                            scores = SelfGradeRubricScores(
                                maskIntegrityScore = 14,
                                captionSafeZoneScore = 14,
                                pacingRhythmScore = 12,
                                typographyPaletteScore = 12,
                                transitionShaderScore = 11,
                                audioVisualSyncScore = 11
                            ), // 74 < 82 -> regression!
                            criticalDefects = listOf("Kinetic card broke flow"),
                            suggestedPatches = emptyList()
                        ),
                        modelUsed = "test-critic"
                    )
                }
            }

            val result = controller.runClosedLoopOptimization(
                initialProject = buildBaseProject(),
                maxIterations = 3,
                evaluator = regressingEvaluator
            )

            assertTrue(result.rolledBackDueToRegression)
            assertEquals(listOf(82, 74), result.iterationScores)
            assertEquals(82, result.finalReport.scores.totalScore)
            // Rolled back kinetic card mutation from regressed iteration
            assertTrue(result.finalProject.barsolKineticCards.isEmpty())
        }
    }

    @Test
    fun deterministicFallbackGraderImprovesRawProjectAcrossIterations(): Unit {
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val snapshotManager = TimelineSnapshotManager()
            val memoryStore = StyleMemoryStore(context).apply { clear() }
            val executor = TimelineToolExecutor(snapshotManager, memoryStore)
            val controller = SelfGradingLoopController(
                context = context,
                geminiGateway = KimoGeminiGateway(context),
                toolExecutor = executor,
                snapshotManager = snapshotManager,
                styleMemoryStore = memoryStore
            )

            val manifest = MediaManifest(
                projectId = "proj_phase4",
                primarySourceUri = "file:///tmp/test.mp4",
                durationMs = 5_000L,
                subjectBounds = SubjectSafeZone(0.25f, 0.14f, 0.75f, 0.72f)
            )
            val result = controller.runClosedLoopOptimization(
                initialProject = buildBaseProject(),
                initialManifest = manifest,
                maxIterations = 3
            )

            assertTrue("Expected score progression, got ${result.iterationScores}", result.iterationScores.last() > result.iterationScores.first())
            assertTrue("Expected final score >= 85, got ${result.finalReport.scores.totalScore}", result.finalReport.scores.totalScore >= 85)
            assertFalse(result.rolledBackDueToRegression)
        }
    }
}

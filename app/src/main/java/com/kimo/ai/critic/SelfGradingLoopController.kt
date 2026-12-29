package com.kimo.ai.critic

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.util.Log
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.kimo.ai.barsol.BarsolEditorialV1
import com.kimo.ai.inspector.MediaManifest
import com.kimo.ai.inspector.VideoInspectorEngine
import com.kimo.ai.tools.StyleMemoryStore
import com.kimo.ai.tools.TimelineSnapshotManager
import com.kimo.ai.tools.TimelineToolExecutor
import com.kimo.ai.tools.ToolExecutionPill
import com.kimo.core.ai.GeminiGatewayOutcome
import com.kimo.core.ai.KimoGeminiGateway
import com.kimo.core.model.EditorProject
import com.kimo.core.model.KeyframeProperty
import com.kimo.core.model.TrackType
import com.kimo.core.rendering.BarsolFontRole
import com.kimo.core.rendering.BarsolShaderType
import com.kimo.core.rendering.CurvedPathCaptionRenderer
import com.kimo.core.rendering.ProceduralGraphicCardsRenderer
import com.kimo.core.timeline.TimelineEngine
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.File

private const val TAG = "SelfGradingLoopController"

fun interface SelfGradeEvaluator {
    suspend fun evaluate(
        project: EditorProject,
        manifest: MediaManifest?,
        reviewBitmap: Bitmap?,
        iteration: Int,
        styleMemorySection: String
    ): GeminiGatewayOutcome<SelfGradeReport>
}

@Serializable
private data class GeminiRawPatchDto(
    val toolName: String = "",
    val argsJsonString: String = "{}",
    val reason: String = ""
)

@Serializable
private data class GeminiRawGradeReportDto(
    val maskIntegrityScore: Int = 15,
    val captionSafeZoneScore: Int = 15,
    val pacingRhythmScore: Int = 11,
    val typographyPaletteScore: Int = 11,
    val transitionShaderScore: Int = 11,
    val audioVisualSyncScore: Int = 11,
    val criticalDefects: List<String> = emptyList(),
    val summary: String = "",
    val suggestedPatches: List<GeminiRawPatchDto> = emptyList()
)

/**
 * Closed-loop autonomous critic & refinement controller.
 *
 * Loops up to [maxIterations] passes (default 3):
 * 1. Renders a composite visual review grid of keyframes + active overlays + safe-zone bounding box.
 * 2. Grades on 6 editorial axes (0-100) via multimodal Gemini (with deterministic offline fallback).
 * 3. Stops when totalScore >= 85 and criticalDefects is empty.
 * 4. Applies up to 4 targeted timeline tool patches per pass.
 * 5. Protects against regressions using [TimelineSnapshotManager]: if a pass drops below the best score,
 *    it automatically rolls back to the best snapshot and exits cleanly.
 */
class SelfGradingLoopController(
    private val context: Context,
    private val geminiGateway: KimoGeminiGateway,
    private val toolExecutor: TimelineToolExecutor,
    private val snapshotManager: TimelineSnapshotManager,
    private val styleMemoryStore: StyleMemoryStore,
    private val videoInspectorEngine: VideoInspectorEngine? = null
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val criticSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "maskIntegrityScore" to Schema.integer("0 to 20: clean behind-subject occlusion edges without halos"),
                "captionSafeZoneScore" to Schema.integer("0 to 20: captions avoid covering face/subject eyes and don't clip bottom"),
                "pacingRhythmScore" to Schema.integer("0 to 15: tight 1.5-2.5s visual shifts, dead air removed, punch-ins on emphasis"),
                "typographyPaletteScore" to Schema.integer("0 to 15: Barsol 4-color DNA (#FFFFFF, #C81912, #0A0A0A, #EDE8DF) and 4-font roles"),
                "transitionShaderScore" to Schema.integer("0 to 15: GLSL shader wipes/leaks/slits and graphic cards placed on scene cuts"),
                "audioVisualSyncScore" to Schema.integer("0 to 15: SFX cues + music ducking aligned with cuts and speech"),
                "criticalDefects" to Schema.array(
                    items = Schema.string("Actionable defect if score < 85"),
                    description = "Empty list only when no blocking defects remain"
                ),
                "summary" to Schema.string("Concise 1-2 sentence editorial critique"),
                "suggestedPatches" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "toolName" to Schema.string("Exact tool name from EditorialToolRegistry"),
                            "argsJsonString" to Schema.string("Compact JSON object string of arguments for toolName"),
                            "reason" to Schema.string("Short reason for applying this patch")
                        )
                    ),
                    description = "Up to 4 highest-impact fixes when score < 85 or defects exist"
                )
            )
        )
    }

    val defaultEvaluator: SelfGradeEvaluator = SelfGradeEvaluator { project, manifest, reviewBitmap, iteration, styleMemorySection ->
        if (!geminiGateway.hasNetworkConnectivity()) {
            return@SelfGradeEvaluator GeminiGatewayOutcome.Success(
                data = evaluateDeterministically(project, manifest, iteration),
                modelUsed = "local-deterministic-critic"
            )
        }
        val prompt = buildCriticPrompt(project, manifest, iteration, styleMemorySection)
        val req = content {
            text(prompt)
            if (reviewBitmap != null && !reviewBitmap.isRecycled) {
                image(reviewBitmap)
            }
        }
        when (val outcome = geminiGateway.streamStructuredJson(
            schema = criticSchema,
            requestContent = req,
            maxOutputTokens = 3072
        )) {
            is GeminiGatewayOutcome.Success -> {
                val parsed = runCatching {
                    val raw = json.decodeFromString<GeminiRawGradeReportDto>(outcome.data)
                    SelfGradeReport(
                        scores = SelfGradeRubricScores(
                            maskIntegrityScore = raw.maskIntegrityScore,
                            captionSafeZoneScore = raw.captionSafeZoneScore,
                            pacingRhythmScore = raw.pacingRhythmScore,
                            typographyPaletteScore = raw.typographyPaletteScore,
                            transitionShaderScore = raw.transitionShaderScore,
                            audioVisualSyncScore = raw.audioVisualSyncScore
                        ),
                        criticalDefects = raw.criticalDefects.filter { it.isNotBlank() },
                        summary = raw.summary.ifBlank { "Evaluated editorial pass #$iteration." },
                        suggestedPatches = raw.suggestedPatches.mapNotNull { p ->
                            if (p.toolName.isBlank()) null
                            else SelfGradePatchAction(
                                toolName = p.toolName.trim(),
                                argsJson = parseStringMap(p.argsJsonString),
                                reason = p.reason
                            )
                        },
                        iterationIndex = iteration
                    )
                }.getOrElse { err ->
                    Log.w(TAG, "Critic JSON parse failed, using deterministic fallback", err)
                    evaluateDeterministically(project, manifest, iteration)
                }
                GeminiGatewayOutcome.Success(parsed, outcome.modelUsed)
            }

            is GeminiGatewayOutcome.Unavailable -> {
                GeminiGatewayOutcome.Success(
                    data = evaluateDeterministically(project, manifest, iteration),
                    modelUsed = "local-deterministic-critic"
                )
            }
        }
    }

    suspend fun runClosedLoopOptimization(
        initialProject: EditorProject,
        initialManifest: MediaManifest? = null,
        waveformsByKey: Map<String, List<Float>> = emptyMap(),
        maxIterations: Int = 3,
        evaluator: SelfGradeEvaluator = defaultEvaluator,
        onProgress: ((SelfGradingUiState) -> Unit)? = null
    ): SelfGradingLoopResult {
        val safeMaxIter = maxIterations.coerceIn(1, 5)
        var workingProject = initialProject
        var workingManifest = initialManifest ?: runCatching {
            videoInspectorEngine?.inspectProject(initialProject, waveformsByKey)
        }.getOrNull()

        val initialSnap = snapshotManager.createSnapshot(initialProject, "Before Self-Grade Loop")
        var bestSnapshotId: String? = initialSnap.id
        var bestScore = Int.MIN_VALUE
        var bestProject = initialProject
        var bestManifest = workingManifest
        var bestReport: SelfGradeReport? = null

        val reports = mutableListOf<SelfGradeReport>()
        val scoresHistory = mutableListOf<Int>()
        val appliedPatches = mutableListOf<ToolExecutionPill>()
        var rolledBack = false
        val memorySection = styleMemoryStore.buildPromptSection()

        onProgress?.invoke(
            SelfGradingUiState(
                isRunning = true,
                currentIteration = 1,
                maxIterations = safeMaxIter,
                statusLabel = "Rendering visual composite for critique…"
            )
        )

        for (iteration in 1..safeMaxIter) {
            onProgress?.invoke(
                SelfGradingUiState(
                    isRunning = true,
                    currentIteration = iteration,
                    maxIterations = safeMaxIter,
                    iterationScores = scoresHistory.toList(),
                    latestReport = bestReport,
                    appliedPatches = appliedPatches.toList(),
                    statusLabel = "Grading pass $iteration/$safeMaxIter…"
                )
            )

            val reviewBitmap = runCatching {
                buildCompositeReviewBitmap(workingProject, workingManifest)
            }.getOrNull()

            val outcome = runCatching {
                evaluator.evaluate(workingProject, workingManifest, reviewBitmap, iteration, memorySection)
            }.getOrElse {
                GeminiGatewayOutcome.Unavailable(it.localizedMessage ?: "Critic error")
            }

            if (reviewBitmap != null && !reviewBitmap.isRecycled) {
                reviewBitmap.recycle()
            }

            val report = when (outcome) {
                is GeminiGatewayOutcome.Success -> outcome.data.copy(iterationIndex = iteration)
                is GeminiGatewayOutcome.Unavailable -> evaluateDeterministically(workingProject, workingManifest, iteration)
            }

            val score = report.scores.totalScore
            reports += report
            scoresHistory += score

            // Regression guard: roll back immediately if score decreased relative to best pass
            if (bestReport != null && score < bestScore) {
                val restored = snapshotManager.restoreSnapshot(bestSnapshotId)
                workingProject = restored?.project ?: bestProject
                workingManifest = bestManifest
                rolledBack = true
                onProgress?.invoke(
                    SelfGradingUiState(
                        isRunning = false,
                        currentIteration = iteration,
                        maxIterations = safeMaxIter,
                        iterationScores = scoresHistory.toList(),
                        latestReport = bestReport,
                        appliedPatches = appliedPatches.toList(),
                        rolledBackDueToRegression = true,
                        statusLabel = "Score dipped ($score < $bestScore) — rolled back to best pass ($bestScore/100)"
                    )
                )
                return SelfGradingLoopResult(
                    finalProject = workingProject,
                    finalManifest = workingManifest,
                    finalReport = bestReport,
                    reports = reports.toList(),
                    iterationScores = scoresHistory.toList(),
                    appliedPatches = appliedPatches.toList(),
                    rolledBackDueToRegression = true,
                    bestSnapshotId = bestSnapshotId
                )
            }

            bestScore = score
            bestReport = report
            bestProject = workingProject
            bestManifest = workingManifest
            bestSnapshotId = snapshotManager.createSnapshot(workingProject, "Self-Grade Pass $iteration ($score/100)").id

            onProgress?.invoke(
                SelfGradingUiState(
                    isRunning = iteration < safeMaxIter && !report.meetsTargetQuality,
                    currentIteration = iteration,
                    maxIterations = safeMaxIter,
                    iterationScores = scoresHistory.toList(),
                    latestReport = report,
                    appliedPatches = appliedPatches.toList(),
                    statusLabel = if (report.meetsTargetQuality) {
                        "Passed editorial target ($score/100)"
                    } else {
                        "Pass $iteration scored $score/100 — applying ${report.suggestedPatches.size} fixes…"
                    }
                )
            )

            if (report.meetsTargetQuality || iteration == safeMaxIter || report.suggestedPatches.isEmpty()) {
                break
            }

            // Apply patches sequentially via TimelineToolExecutor
            for (patch in report.suggestedPatches.take(4)) {
                val typedArgs = convertArgsMap(patch.argsJson)
                val execResult = toolExecutor.execute(
                    toolName = patch.toolName,
                    args = typedArgs,
                    currentProject = workingProject,
                    currentManifest = workingManifest,
                    waveformsByKey = waveformsByKey
                )
                workingProject = execResult.updatedProject
                workingManifest = execResult.updatedManifest ?: workingManifest
                appliedPatches += execResult.pill
            }
        }

        val finalRep = bestReport ?: evaluateDeterministically(workingProject, workingManifest, 1)
        onProgress?.invoke(
            SelfGradingUiState(
                isRunning = false,
                currentIteration = reports.size,
                maxIterations = safeMaxIter,
                iterationScores = scoresHistory.toList(),
                latestReport = finalRep,
                appliedPatches = appliedPatches.toList(),
                rolledBackDueToRegression = rolledBack,
                statusLabel = "Ready (${finalRep.scores.totalScore}/100)"
            )
        )

        return SelfGradingLoopResult(
            finalProject = workingProject,
            finalManifest = workingManifest,
            finalReport = finalRep,
            reports = reports.toList(),
            iterationScores = scoresHistory.toList(),
            appliedPatches = appliedPatches.toList(),
            rolledBackDueToRegression = rolledBack,
            bestSnapshotId = bestSnapshotId
        )
    }

    /**
     * Generates a compact 960x540 visual composite bitmap showing sampled frames + live Barsol
     * curved captions, procedural cards, depth headlines, and subject safe-zone guide rectangle.
     */
    fun buildCompositeReviewBitmap(
        project: EditorProject,
        manifest: MediaManifest?
    ): Bitmap {
        val width = 960
        val height = 540
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.parseColor("#0A0A0A"))

        val cols = 3
        val rows = 2
        val cellW = width / cols.toFloat()
        val cellH = height / rows.toFloat()
        val frames = manifest?.sampledFrames.orEmpty()
        val durationUs = TimelineEngine.computeProjectDurationUs(project).coerceAtLeast(1_500_000L)
        val safeZone = manifest?.subjectBounds ?: project.subjectSafeZone
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.parseColor("#2A2A2A")
            strokeWidth = 2f
        }
        val safeZonePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.argb(170, 200, 25, 18)
            strokeWidth = 2f
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#EDE8DF")
            textSize = 18f
        }

        val depthTypeface = CurvedPathCaptionRenderer.resolveTypeface(
            context,
            BarsolFontRole.CONDENSED_DISPLAY,
            mutableMapOf()
        )
        val depthPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = depthTypeface
            textAlign = Paint.Align.CENTER
            textSize = cellH * 0.24f
        }

        val sheetBitmap = manifest?.contactSheetPath
            ?.takeIf { it.isNotBlank() }
            ?.let { File(it) }
            ?.takeIf { it.exists() }
            ?.let { runCatching { BitmapFactory.decodeFile(it.absolutePath) }.getOrNull() }

        for (i in 0 until (cols * rows)) {
            val col = i % cols
            val row = i / cols
            val left = col * cellW
            val top = row * cellH
            val sampleUs = if (i < frames.size) {
                frames[i].timestampMs * 1_000L
            } else {
                (durationUs * (i + 0.5) / (cols * rows).toDouble()).toLong()
            }

            canvas.save()
            canvas.clipRect(left, top, left + cellW, top + cellH)
            canvas.translate(left, top)

            // Draw matching tile from contact-sheet bitmap if available on disk
            if (sheetBitmap != null && !sheetBitmap.isRecycled) {
                val srcTileW = (sheetBitmap.width / cols).coerceAtLeast(1)
                val srcTileH = (sheetBitmap.height / rows).coerceAtLeast(1)
                val sx = (col * srcTileW).coerceIn(0, sheetBitmap.width - 1)
                val sy = (row * srcTileH).coerceIn(0, sheetBitmap.height - 1)
                canvas.drawBitmap(
                    sheetBitmap,
                    Rect(sx, sy, (sx + srcTileW).coerceAtMost(sheetBitmap.width), (sy + srcTileH).coerceAtMost(sheetBitmap.height)),
                    RectF(0f, 0f, cellW, cellH),
                    null
                )
            } else {
                val bg = Paint().apply {
                    color = if (i % 2 == 0) Color.parseColor("#161616") else Color.parseColor("#1F1111")
                }
                canvas.drawRect(0f, 0f, cellW, cellH, bg)
            }

            // Render active behind-subject headlines
            project.depthTypographyItems
                .filter { it.enabled && sampleUs in it.startUs..it.endUs }
                .forEach { d ->
                    depthPaint.color = d.primaryColorHex.toInt()
                    canvas.drawText(d.headline.take(16), cellW * d.horizontalBias, cellH * d.verticalBias, depthPaint)
                }

            // Render active Barsol graphic cards & curved captions at 1:1 cell coordinates
            ProceduralGraphicCardsRenderer.drawAllAt(
                context = context,
                canvas = canvas,
                widthPx = cellW,
                heightPx = cellH,
                decks = project.barsolCardDecks,
                silhouetteCards = project.barsolSilhouetteCards,
                kineticCards = project.barsolKineticCards,
                silhouetteCutout = null,
                presentationTimeUs = sampleUs
            )

            CurvedPathCaptionRenderer.drawCurvedCaptionsAt(
                context = context,
                canvas = canvas,
                widthPx = cellW,
                heightPx = cellH,
                cues = project.barsolCurvedCaptions,
                safeZone = safeZone,
                presentationTimeUs = sampleUs
            )

            // Draw subject safe-zone guide rectangle for the critic
            if (safeZone != null) {
                canvas.drawRect(
                    safeZone.left * cellW,
                    safeZone.top * cellH,
                    safeZone.right * cellW,
                    safeZone.bottom * cellH,
                    safeZonePaint
                )
            }

            canvas.drawText(String.format("%.1fs", sampleUs / 1_000_000.0), 10f, 22f, labelPaint)
            canvas.drawRect(0f, 0f, cellW, cellH, borderPaint)
            canvas.restore()
        }
        if (sheetBitmap != null && !sheetBitmap.isRecycled) {
            sheetBitmap.recycle()
        }

        return bitmap
    }

    /**
     * Deterministic offline rubric grader ensuring closed-loop refinement works reliably
     * even when cloud AI is offline or mocked in tests.
     */
    fun evaluateDeterministically(
        project: EditorProject,
        manifest: MediaManifest?,
        iteration: Int
    ): SelfGradeReport {
        val defects = mutableListOf<String>()
        val patches = mutableListOf<SelfGradePatchAction>()
        val totalUs = TimelineEngine.computeProjectDurationUs(project).coerceAtLeast(1_000_000L)

        // 1. Mask Integrity (0-20)
        val hasDepthOcclusion = project.depthTypographyItems.any { it.enabled && it.cutoutOcclusionEnabled }
        val hasSafeZone = (manifest?.subjectBounds ?: project.subjectSafeZone) != null
        val maskScore = when {
            hasDepthOcclusion && hasSafeZone -> 18
            hasDepthOcclusion -> 15
            project.depthTypographyItems.isNotEmpty() -> 12
            else -> 11
        }
        if (!hasDepthOcclusion) {
            defects += "Missing behind-subject occluded depth typography hook"
            patches += SelfGradePatchAction(
                toolName = "add_behind_subject_text",
                argsJson = mapOf("headline" to "WATCH", "startMs" to "0", "durationMs" to "1400", "color" to "WHITE"),
                reason = "Add occluded opening headline behind subject"
            )
        }

        // 2. Caption Safe-Zone (0-20)
        val safeZone = manifest?.subjectBounds ?: project.subjectSafeZone
        val hasCurvedSafe = project.barsolCurvedCaptions.isNotEmpty()
        val overlapsFace = if (safeZone != null) {
            project.barsolCurvedCaptions.any { cue ->
                val resolvedY = CurvedPathCaptionRenderer.resolveSafeCenterY(cue, safeZone)
                resolvedY in (safeZone.top + 0.04f)..(safeZone.bottom - 0.04f)
            }
        } else false
        val captionScore = when {
            hasCurvedSafe && !overlapsFace -> 18
            project.subtitles.isNotEmpty() && !overlapsFace -> 14
            overlapsFace -> 9
            else -> 10
        }
        if (!hasCurvedSafe) {
            defects += "Missing curved path editorial captions in safe zone"
            patches += SelfGradePatchAction(
                toolName = "add_curved_path_caption",
                argsJson = mapOf(
                    "text" to "Steal our edits",
                    "emphasizedWord" to "edits",
                    "pathMode" to "ARC_BELOW_SHOULDERS",
                    "startMs" to "200",
                    "durationMs" to "1600"
                ),
                reason = "Place curved caption cleanly below subject shoulders"
            )
        }

        // 3. Pacing & Rhythm (0-15)
        val videoClips = project.tracks.filter { it.type == TrackType.VIDEO }.flatMap { it.clips }
        val hasPunchIn = videoClips.any { clip -> clip.keyframes.any { it.property == KeyframeProperty.SCALE_X && it.value > 1.05f } }
        val hasUnremovedDeadAir = (manifest?.silenceIntervals?.size ?: 0) > 0 && videoClips.size <= 1 && !hasPunchIn
        val pacingScore = when {
            hasPunchIn && !hasUnremovedDeadAir -> 14
            hasPunchIn || videoClips.size > 1 -> 11
            else -> 8
        }
        if (!hasPunchIn) {
            defects += "Lacks dynamic 1.18x beat punch-in zoom"
            val punchMs = ((totalUs / 3L) / 1_000L).coerceAtLeast(600L)
            patches += SelfGradePatchAction(
                toolName = "split_and_punch_in",
                argsJson = mapOf("timestampMs" to punchMs.toString(), "scale" to "1.18"),
                reason = "Add editorial zoom punch-in on emphasis beat"
            )
        }

        // 4. Typography & 4-Color Palette (0-15)
        val barsolRoles = BarsolFontRole.entries.map { it.fontId }.toSet()
        val usesBarsolFonts = project.depthTypographyItems.any { it.fontId in barsolRoles } || project.barsolCurvedCaptions.isNotEmpty()
        val usesEditorialGrade = videoClips.any { it.colorGrade.enabled }
        val typoScore = when {
            usesBarsolFonts && usesEditorialGrade -> 14
            usesBarsolFonts || usesEditorialGrade -> 11
            else -> 7
        }
        if (!usesEditorialGrade) {
            patches += SelfGradePatchAction(
                toolName = "apply_color_grade",
                argsJson = mapOf("contrast" to "0.24", "saturation" to "-0.10", "exposure" to "0.04", "vignette" to "0.18"),
                reason = "Apply crisp Barsol obsidian/crimson studio contrast"
            )
        }

        // 5. Transitions & Shaders (0-15)
        val hasShaders = project.barsolShaderCues.isNotEmpty()
        val hasCards = project.barsolKineticCards.isNotEmpty() || project.barsolSilhouetteCards.isNotEmpty() || project.barsolCardDecks.isNotEmpty()
        val shaderScore = when {
            hasShaders && hasCards -> 14
            hasShaders || hasCards -> 11
            else -> 6
        }
        if (!hasShaders) {
            defects += "No Barsol GLSL shader transition cue present"
            val cueMs = ((totalUs / 2L) / 1_000L).coerceAtLeast(900L)
            patches += SelfGradePatchAction(
                toolName = "apply_transition",
                argsJson = mapOf("shaderType" to BarsolShaderType.WHIP_PAN_PILLAR_WIPE.id, "startMs" to cueMs.toString(), "durationMs" to "280", "intensity" to "1.0"),
                reason = "Insert whip-pan vertical pillar wipe"
            )
        }

        // 6. Audio-Visual Sync (0-15)
        val sfxOrVoiceClips = project.tracks.filter {
            it.type == TrackType.SFX || it.type == TrackType.AUDIO || it.type == TrackType.VOICEOVER
        }.flatMap { it.clips }
        val musicDucked = project.tracks.filter { it.type == TrackType.MUSIC }.flatMap { it.clips }
            .any { c -> c.keyframes.any { it.property == KeyframeProperty.VOLUME } }
        val audioScore = when {
            sfxOrVoiceClips.isNotEmpty() && musicDucked -> 14
            sfxOrVoiceClips.isNotEmpty() -> 12
            else -> 7
        }
        if (sfxOrVoiceClips.isEmpty()) {
            defects += "No transition SFX punctuation synced to shader cuts"
            val sfxMs = ((totalUs / 2L) / 1_000L).coerceAtLeast(900L)
            patches += SelfGradePatchAction(
                toolName = "add_sfx_cue",
                argsJson = mapOf("sfxPreset" to "whoosh_whip", "timestampMs" to sfxMs.toString()),
                reason = "Punctuate primary transition with whoosh SFX"
            )
        }

        val scores = SelfGradeRubricScores(
            maskIntegrityScore = maskScore,
            captionSafeZoneScore = captionScore,
            pacingRhythmScore = pacingScore,
            typographyPaletteScore = typoScore,
            transitionShaderScore = shaderScore,
            audioVisualSyncScore = audioScore
        )

        return SelfGradeReport(
            scores = scores,
            criticalDefects = if (scores.totalScore >= 85 && defects.isEmpty()) emptyList() else defects.take(3),
            summary = if (scores.totalScore >= 85) {
                "Barsol editorial polish passed at ${scores.totalScore}/100."
            } else {
                "Pass $iteration scored ${scores.totalScore}/100; fixing ${patches.size} highest-impact timeline gaps."
            },
            suggestedPatches = patches.take(4),
            iterationIndex = iteration
        )
    }

    private fun buildCriticPrompt(
        project: EditorProject,
        manifest: MediaManifest?,
        iteration: Int,
        styleMemorySection: String
    ): String {
        val totalSec = TimelineEngine.computeProjectDurationUs(project) / 1_000_000.0
        val clipCount = project.tracks.filter { it.type == TrackType.VIDEO }.sumOf { it.clips.size }
        val sfxCount = project.tracks.filter {
            it.type == TrackType.SFX || it.type == TrackType.AUDIO || it.type == TrackType.VOICEOVER
        }.sumOf { it.clips.size }
        return buildString {
            appendLine("You are Kimo Editor's strict Barsol Media Editorial Critic (Pass $iteration).")
            appendLine("Review the attached 3x2 composite preview grid (red box = speaker safe zone) and timeline telemetry below.")
            appendLine("Grade strictly on the 6 rubric axes totaling 0-100. Only pass >=85 with zero criticalDefects when cutout readability, safe-zone captions, 1.5-2.5s pacing, 4-color typography, shader transitions, and SFX sync all meet studio standards.")
            appendLine("Timeline Telemetry:")
            appendLine("- Duration: ${String.format("%.1fs", totalSec)}, Video clips: $clipCount, Subtitles: ${project.subtitles.size}")
            appendLine("- Behind-subject depth headlines: ${project.depthTypographyItems.size}, Curved captions: ${project.barsolCurvedCaptions.size}")
            appendLine("- Shader cues: ${project.barsolShaderCues.size}, Card decks: ${project.barsolCardDecks.size}, Silhouette cards: ${project.barsolSilhouetteCards.size}, Kinetic cards: ${project.barsolKineticCards.size}")
            appendLine("- Audio/SFX clips: $sfxCount, Detected silence gaps: ${manifest?.silenceIntervals?.size ?: 0}, Beats: ${manifest?.beatPeaksMs?.size ?: 0}")
            appendLine(styleMemorySection)
            appendLine("For suggestedPatches, output exact tool names: remove_dead_air, split_and_punch_in, insert_kinetic_text_card, insert_silhouette_card, add_behind_subject_text, add_curved_path_caption, add_floating_3d_card_fan, apply_transition, apply_color_grade, add_sfx_cue, mix_bgm_with_ducking.")
        }
    }

    private fun parseStringMap(rawJson: String): Map<String, String> {
        val el = runCatching { json.parseToJsonElement(rawJson) }.getOrNull() as? JsonObject ?: return emptyMap()
        return el.mapValues { (_, v) ->
            when (v) {
                is JsonPrimitive -> v.content
                else -> v.toString()
            }
        }
    }

    private fun convertArgsMap(raw: Map<String, String>): Map<String, JsonElement> {
        return raw.mapValues { (_, str) ->
            val trimmed = str.trim()
            when {
                trimmed.startsWith("[") -> runCatching { json.parseToJsonElement(trimmed) as? JsonArray }.getOrNull() ?: JsonPrimitive(str)
                trimmed.equals("true", ignoreCase = true) -> JsonPrimitive(true)
                trimmed.equals("false", ignoreCase = true) -> JsonPrimitive(false)
                trimmed.toLongOrNull() != null -> JsonPrimitive(trimmed.toLong())
                trimmed.toDoubleOrNull() != null -> JsonPrimitive(trimmed.toDouble())
                else -> JsonPrimitive(str)
            }
        }
    }
}

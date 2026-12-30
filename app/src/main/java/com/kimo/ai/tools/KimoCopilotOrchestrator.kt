package com.kimo.ai.tools

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.FunctionResponsePart
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import com.kimo.ai.barsol.BarsolEditorialConfig
import com.kimo.ai.barsol.BarsolEditorialV1
import com.kimo.ai.inspector.MediaManifest
import com.kimo.ai.inspector.VideoInspectorEngine
import com.kimo.core.ai.FALLBACK_GEMINI_MODEL
import com.kimo.core.ai.KimoGeminiGateway
import com.kimo.core.ai.PRIMARY_GEMINI_MODEL
import com.kimo.core.model.EditorProject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import java.io.File

data class CopilotTurnOutcome(
    val assistantMessage: String,
    val updatedProject: EditorProject,
    val updatedManifest: MediaManifest?,
    val executedPills: List<ToolExecutionPill>,
    val modelUsed: String,
    val errorMessage: String? = null
)

/**
 * Multi-turn Gemini `Chat` tool-calling orchestrator backing Kimo Copilot.
 * Uses `gemini-4-hydrogen` (`ThinkingLevel.LOW`) with split failover to `gemini-3.5-flash-lite`
 * (`ThinkingLevel.MINIMAL`) and executes every `FunctionCallPart` deterministically against
 * [TimelineToolExecutor] while logging user style feedback to [StyleMemoryStore].
 */
class KimoCopilotOrchestrator(
    private val geminiGateway: KimoGeminiGateway,
    private val toolExecutor: TimelineToolExecutor,
    private val styleMemoryStore: StyleMemoryStore,
    private val snapshotManager: TimelineSnapshotManager,
    private val videoInspectorEngine: VideoInspectorEngine? = null
) {
    companion object {
        private const val TAG = "KimoCopilot"
        private const val MAX_TOOL_ROUNDS = 4
        private const val TURN_TIMEOUT_MS = 20_000L
        private const val INSPECT_TIMEOUT_MS = 6_000L
    }

    suspend fun runCopilotTurn(
        userMessage: String,
        project: EditorProject,
        manifest: MediaManifest?,
        waveformsByKey: Map<String, List<Float>> = emptyMap(),
        onStatus: ((String) -> Unit)? = null,
        onToolPillEmitted: ((ToolExecutionPill) -> Unit)? = null
    ): CopilotTurnOutcome {
        styleMemoryStore.captureFromUserPrompt(userMessage)
        val initialSnapshot = snapshotManager.createSnapshot(project, "Before Copilot: ${userMessage.take(24)}")
        var workingProject = project
        var workingManifest = manifest
        val pills = mutableListOf<ToolExecutionPill>()

        // Always inspect raw footage once with a strict timeout so Step 1 never hangs
        val inspector = videoInspectorEngine
        if (workingManifest == null && inspector != null) {
            onStatus?.invoke("Inspecting frames & beats locally…")
            workingManifest = kotlinx.coroutines.withTimeoutOrNull(INSPECT_TIMEOUT_MS) {
                runCatching {
                    inspector.inspectProject(workingProject, waveformsByKey)
                }.getOrNull()
            }
        }

        val lower = userMessage.lowercase()
        val isBarsolPresetShortcut = ("barsol" in lower && ("apply" in lower || "template" in lower || "style" in lower || "edit" in lower))
        if (!geminiGateway.hasNetworkConnectivity()) {
            return executeLocalSmartIntent(
                userMessage = userMessage,
                project = workingProject,
                manifest = workingManifest,
                waveformsByKey = waveformsByKey,
                isBarsolPresetShortcut = isBarsolPresetShortcut,
                onToolPillEmitted = onToolPillEmitted,
                reason = "Offline mode"
            )
        }

        // Ultra-compact digest keeps token usage minimal while preserving exact timestamps & bounds
        val manifestSummary = workingManifest?.let { m ->
            buildString {
                append("dur=${m.durationMs}ms ${m.width}x${m.height} ")
                append("gaps=${m.silenceIntervals.take(6).joinToString(",") { "${it.startMs}-${it.endMs}" }} ")
                append("beats=${m.beatPeaksMs.take(8).joinToString(",")} ")
                append("safe=[${"%.2f".format(m.subjectBounds.left)},${"%.2f".format(m.subjectBounds.top)},${"%.2f".format(m.subjectBounds.right)},${"%.2f".format(m.subjectBounds.bottom)}]")
                if (m.transcriptText.isNotBlank()) {
                    append("\nSpeech: ${m.transcriptText.take(240)}")
                }
            }
        } ?: "dur=${workingProject.durationUs / 1000L}ms"

        val systemInstruction = EditorialToolRegistry.buildBarsolSystemInstruction(
            styleMemoryPromptSection = styleMemoryStore.buildPromptSection(),
            projectSummaryDigest = manifestSummary
        )

        val contactSheetBitmap: Bitmap? = workingManifest?.contactSheetPath
            ?.let { File(it) }
            ?.takeIf { it.exists() && it.length() > 128L }
            ?.let { file ->
                runCatching {
                    val decoded = BitmapFactory.decodeFile(file.absolutePath) ?: return@runCatching null
                    if (decoded.width > 640 || decoded.height > 640) {
                        val scale = 640f / maxOf(decoded.width, decoded.height)
                        Bitmap.createScaledBitmap(
                            decoded,
                            (decoded.width * scale).toInt().coerceAtLeast(64),
                            (decoded.height * scale).toInt().coerceAtLeast(64),
                            true
                        ).also { if (it !== decoded && !decoded.isRecycled) decoded.recycle() }
                    } else decoded
                }.getOrNull()
            }

        val firstTurnContent: Content = content {
            if (contactSheetBitmap != null) {
                image(contactSheetBitmap)
            }
            text(userMessage)
        }

        var usedFallback = false
        return try {
            onStatus?.invoke("Gemini Copilot planning edits…")
            val result = try {
                executeToolLoop(
                    modelName = PRIMARY_GEMINI_MODEL,
                    thinkingLevel = ThinkingLevel.LOW,
                    systemInstruction = systemInstruction,
                    firstTurnContent = firstTurnContent,
                    startProject = workingProject,
                    startManifest = workingManifest,
                    waveformsByKey = waveformsByKey,
                    onStatus = onStatus,
                    onToolPillEmitted = onToolPillEmitted,
                    pillsOut = pills
                )
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                usedFallback = true
                onStatus?.invoke("Switching to fast Gemini model…")
                executeToolLoop(
                    modelName = FALLBACK_GEMINI_MODEL,
                    thinkingLevel = ThinkingLevel.MINIMAL,
                    systemInstruction = systemInstruction,
                    firstTurnContent = firstTurnContent,
                    startProject = workingProject,
                    startManifest = workingManifest,
                    waveformsByKey = waveformsByKey,
                    onStatus = onStatus,
                    onToolPillEmitted = onToolPillEmitted,
                    pillsOut = pills
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (KimoGeminiGateway.isTransientAiFailure(e)) {
                    currentCoroutineContext().ensureActive()
                    usedFallback = true
                    onStatus?.invoke("Switching to fast Gemini model…")
                    executeToolLoop(
                        modelName = FALLBACK_GEMINI_MODEL,
                        thinkingLevel = ThinkingLevel.MINIMAL,
                        systemInstruction = systemInstruction,
                        firstTurnContent = firstTurnContent,
                        startProject = workingProject,
                        startManifest = workingManifest,
                        waveformsByKey = waveformsByKey,
                        onStatus = onStatus,
                        onToolPillEmitted = onToolPillEmitted,
                        pillsOut = pills
                    )
                } else throw e
            }
            if (contactSheetBitmap != null && !contactSheetBitmap.isRecycled) {
                contactSheetBitmap.recycle()
            }
            result.copy(modelUsed = if (usedFallback) FALLBACK_GEMINI_MODEL else PRIMARY_GEMINI_MODEL)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w(TAG, "Cloud Copilot unavailable, falling back to local tools: ${e.localizedMessage}")
            if (contactSheetBitmap != null && !contactSheetBitmap.isRecycled) {
                contactSheetBitmap.recycle()
            }
            if (pills.isNotEmpty()) {
                CopilotTurnOutcome(
                    assistantMessage = "Applied ${pills.size} local edit tool${if (pills.size == 1) "" else "s"} before cloud connection dropped.",
                    updatedProject = workingProject,
                    updatedManifest = workingManifest,
                    executedPills = pills,
                    modelUsed = "local_tools"
                )
            } else {
                executeLocalSmartIntent(
                    userMessage = userMessage,
                    project = workingProject,
                    manifest = workingManifest,
                    waveformsByKey = waveformsByKey,
                    isBarsolPresetShortcut = isBarsolPresetShortcut,
                    onToolPillEmitted = onToolPillEmitted,
                    reason = "Cloud AI unavailable — ran locally"
                )
            }
        }
    }

    private suspend fun executeLocalSmartIntent(
        userMessage: String,
        project: EditorProject,
        manifest: MediaManifest?,
        waveformsByKey: Map<String, List<Float>>,
        isBarsolPresetShortcut: Boolean,
        onToolPillEmitted: ((ToolExecutionPill) -> Unit)?,
        reason: String
    ): CopilotTurnOutcome {
        val lower = userMessage.lowercase()
        var currentProj = project
        var currentManifest = manifest
        val emitted = mutableListOf<ToolExecutionPill>()

        if (isBarsolPresetShortcut) {
            val styled = BarsolEditorialV1.applyEditorialPass(
                project = currentProj,
                manifest = currentManifest,
                config = BarsolEditorialConfig()
            )
            val pill = ToolExecutionPill(
                id = "pill_barsol_local",
                toolName = "barsol_editorial_v1",
                label = "Barsol Editorial Pass",
                seekTimeUs = 0L,
                didMutate = true
            )
            emitted += pill
            onToolPillEmitted?.invoke(pill)
            return CopilotTurnOutcome(
                assistantMessage = "Applied Barsol Media Editorial locally ($reason): dead-air cuts, behind-subject headlines, curved captions, 3D fanned cards, and shader transitions.",
                updatedProject = styled,
                updatedManifest = currentManifest,
                executedPills = emitted,
                modelUsed = "local_preset"
            )
        }

        val plannedCalls = mutableListOf<Pair<String, Map<String, kotlinx.serialization.json.JsonElement>>>()
        if (listOf("pause", "silence", "dead air", "trim", "cut", "tight").any { it in lower }) {
            plannedCalls += "remove_dead_air" to mapOf(
                "minSilenceMs" to kotlinx.serialization.json.JsonPrimitive(320),
                "thresholdDbfs" to kotlinx.serialization.json.JsonPrimitive(-38.0)
            )
        }
        if (listOf("hook", "headline", "title", "behind", "depth").any { it in lower }) {
            val word = userMessage.split(Regex("\\s+"))
                .firstOrNull { it.length in 3..10 && it.all(Char::isLetter) && it.lowercase() !in setOf("add", "make", "with", "behind", "subject", "title", "hook", "this", "that") }
                ?.uppercase() ?: "WATCH THIS"
            plannedCalls += "add_behind_subject_text" to mapOf(
                "headline" to kotlinx.serialization.json.JsonPrimitive(word),
                "startMs" to kotlinx.serialization.json.JsonPrimitive(250),
                "durationMs" to kotlinx.serialization.json.JsonPrimitive(2200),
                "color" to kotlinx.serialization.json.JsonPrimitive("WHITE")
            )
        }
        if (listOf("caption", "subtitle", "curved", "arc").any { it in lower }) {
            val phrase = currentProj.subtitles.firstOrNull()?.originalText?.take(36) ?: "Don't skip this"
            plannedCalls += "add_curved_path_caption" to mapOf(
                "text" to kotlinx.serialization.json.JsonPrimitive(phrase),
                "pathMode" to kotlinx.serialization.json.JsonPrimitive("ARC_BELOW_SHOULDERS"),
                "startMs" to kotlinx.serialization.json.JsonPrimitive(400),
                "durationMs" to kotlinx.serialization.json.JsonPrimitive(2400)
            )
        }
        if (listOf("zoom", "punch", "dynamic", "beat").any { it in lower }) {
            val beatMs = currentManifest?.beatPeaksMs?.firstOrNull() ?: 1200L
            plannedCalls += "split_and_punch_in" to mapOf(
                "timestampMs" to kotlinx.serialization.json.JsonPrimitive(beatMs),
                "scale" to kotlinx.serialization.json.JsonPrimitive(1.15)
            )
        }
        if (listOf("color", "grade", "cinema", "contrast", "dark", "mood").any { it in lower }) {
            plannedCalls += "apply_color_grade" to mapOf(
                "contrast" to kotlinx.serialization.json.JsonPrimitive(0.14),
                "saturation" to kotlinx.serialization.json.JsonPrimitive(0.06),
                "vignette" to kotlinx.serialization.json.JsonPrimitive(0.18)
            )
        }
        if (listOf("sfx", "sound", "whoosh", "hit", "slam").any { it in lower }) {
            plannedCalls += "add_sfx_cue" to mapOf(
                "sfxPreset" to kotlinx.serialization.json.JsonPrimitive("whoosh_whip"),
                "timestampMs" to kotlinx.serialization.json.JsonPrimitive(250)
            )
        }
        if (listOf("music", "bgm", "duck", "audio").any { it in lower }) {
            plannedCalls += "mix_bgm_with_ducking" to mapOf(
                "duckDb" to kotlinx.serialization.json.JsonPrimitive(-10.0)
            )
        }
        if (plannedCalls.isEmpty()) {
            // Default balanced local polish pass
            plannedCalls += "remove_dead_air" to mapOf(
                "minSilenceMs" to kotlinx.serialization.json.JsonPrimitive(380),
                "thresholdDbfs" to kotlinx.serialization.json.JsonPrimitive(-38.0)
            )
            plannedCalls += "apply_color_grade" to mapOf(
                "contrast" to kotlinx.serialization.json.JsonPrimitive(0.12),
                "saturation" to kotlinx.serialization.json.JsonPrimitive(0.05),
                "vignette" to kotlinx.serialization.json.JsonPrimitive(0.15)
            )
            plannedCalls += "add_behind_subject_text" to mapOf(
                "headline" to kotlinx.serialization.json.JsonPrimitive("FOCUS"),
                "startMs" to kotlinx.serialization.json.JsonPrimitive(200),
                "durationMs" to kotlinx.serialization.json.JsonPrimitive(2000),
                "color" to kotlinx.serialization.json.JsonPrimitive("WHITE")
            )
        }

        for ((toolName, args) in plannedCalls) {
            val res = toolExecutor.execute(
                toolName = toolName,
                args = args,
                currentProject = currentProj,
                currentManifest = currentManifest,
                waveformsByKey = waveformsByKey
            )
            currentProj = res.updatedProject
            currentManifest = res.updatedManifest ?: currentManifest
            emitted += res.pill
            onToolPillEmitted?.invoke(res.pill)
        }

        return CopilotTurnOutcome(
            assistantMessage = "Executed ${emitted.size} local editor tool${if (emitted.size == 1) "" else "s"} automatically ($reason). Use Undo anytime to revert.",
            updatedProject = currentProj,
            updatedManifest = currentManifest,
            executedPills = emitted,
            modelUsed = "local_tools"
        )
    }

    private suspend fun executeToolLoop(
        modelName: String,
        thinkingLevel: ThinkingLevel,
        systemInstruction: String,
        firstTurnContent: Content,
        startProject: EditorProject,
        startManifest: MediaManifest?,
        waveformsByKey: Map<String, List<Float>>,
        onStatus: ((String) -> Unit)?,
        onToolPillEmitted: ((ToolExecutionPill) -> Unit)?,
        pillsOut: MutableList<ToolExecutionPill>
    ): CopilotTurnOutcome {
        val model = Firebase.ai.generativeModel(
            modelName = modelName,
            tools = listOf(Tool.functionDeclarations(EditorialToolRegistry.allDeclarations)),
            systemInstruction = content { text(systemInstruction) },
            generationConfig = generationConfig {
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig {
                    this.thinkingLevel = thinkingLevel
                }
            }
        )
        val chat = model.startChat()
        var workingProject = startProject
        var workingManifest = startManifest
        var nextInput: Content = firstTurnContent
        var finalMessage = ""

        for (round in 0 until MAX_TOOL_ROUNDS) {
            val response = withTimeout(TURN_TIMEOUT_MS) {
                chat.sendMessage(nextInput)
            }
            val calls = response.functionCalls
            if (calls.isEmpty()) {
                finalMessage = response.text.orEmpty().trim()
                break
            }
            val responseParts = calls.map { call ->
                onStatus?.invoke("Running ${call.name}…")
                val execResult = toolExecutor.execute(
                    toolName = call.name,
                    args = call.args,
                    currentProject = workingProject,
                    currentManifest = workingManifest,
                    waveformsByKey = waveformsByKey
                )
                workingProject = execResult.updatedProject
                if (execResult.updatedManifest != null) {
                    workingManifest = execResult.updatedManifest
                }
                pillsOut += execResult.pill
                onToolPillEmitted?.invoke(execResult.pill)
                FunctionResponsePart(
                    name = call.name,
                    response = execResult.responseJson,
                    id = call.id
                )
            }
            nextInput = Content(role = "function", parts = responseParts)
        }

        if (finalMessage.isBlank()) {
            finalMessage = if (pillsOut.isNotEmpty()) {
                "Applied ${pillsOut.size} editorial action(s): ${pillsOut.joinToString(", ") { it.label }}."
            } else {
                "Finished inspecting timeline — tell me what cut, caption, or card effect to adjust."
            }
        }
        return CopilotTurnOutcome(
            assistantMessage = finalMessage,
            updatedProject = workingProject,
            updatedManifest = workingManifest,
            executedPills = pillsOut.toList(),
            modelUsed = modelName
        )
    }
}

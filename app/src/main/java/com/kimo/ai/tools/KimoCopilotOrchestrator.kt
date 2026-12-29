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
        private const val MAX_TOOL_ROUNDS = 8
        private const val TURN_TIMEOUT_MS = 35_000L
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

        // Always inspect raw footage once if missing so the AI never edits blind
        val inspector = videoInspectorEngine
        if (workingManifest == null && inspector != null) {
            onStatus?.invoke("Inspecting video frames & speech timing…")
            workingManifest = runCatching {
                inspector.inspectProject(workingProject, waveformsByKey)
            }.getOrNull()
        }

        val lower = userMessage.lowercase()
        val isBarsolPresetShortcut = ("barsol" in lower && ("apply" in lower || "template" in lower || "style" in lower || "edit" in lower))
        if (!geminiGateway.hasNetworkConnectivity()) {
            return if (isBarsolPresetShortcut) {
                val styled = BarsolEditorialV1.applyEditorialPass(
                    project = workingProject,
                    manifest = workingManifest,
                    config = BarsolEditorialConfig()
                )
                val pill = ToolExecutionPill(
                    id = "pill_barsol_offline",
                    toolName = "barsol_editorial_v1",
                    label = "Applied Barsol Editorial Template",
                    seekTimeUs = 0L,
                    didMutate = true
                )
                onToolPillEmitted?.invoke(pill)
                CopilotTurnOutcome(
                    assistantMessage = "Applied the Barsol Media Editorial template locally with dead-air cuts, behind-subject headlines, curved captions, 3D fanned cards, and shader transitions.",
                    updatedProject = styled,
                    updatedManifest = workingManifest,
                    executedPills = listOf(pill),
                    modelUsed = "local_preset"
                )
            } else {
                snapshotManager.restoreSnapshot(initialSnapshot.id)
                CopilotTurnOutcome(
                    assistantMessage = "Device is offline — connect to the internet for live Gemini Copilot reasoning, or tap 'Apply Barsol Editorial Template' to run locally.",
                    updatedProject = project,
                    updatedManifest = workingManifest,
                    executedPills = emptyList(),
                    modelUsed = "offline",
                    errorMessage = "Device is offline"
                )
            }
        }

        val manifestSummary = workingManifest?.let { m ->
            buildString {
                appendLine("Duration: ${m.durationMs}ms | ${m.width}x${m.height}")
                appendLine("Transcript: ${m.transcriptText.take(400)}")
                appendLine("Silence gaps (>280ms): ${m.silenceIntervals.joinToString { "${it.startMs}-${it.endMs}ms" }}")
                appendLine("Beat peaks ms: ${m.beatPeaksMs.take(12).joinToString()}")
                appendLine("Subject bounds: left=${m.subjectBounds.left}, top=${m.subjectBounds.top}, right=${m.subjectBounds.right}, bottom=${m.subjectBounds.bottom}")
            }
        } ?: "Project duration: ${workingProject.durationUs / 1000L}ms"

        val systemInstruction = EditorialToolRegistry.buildBarsolSystemInstruction(
            styleMemoryPromptSection = styleMemoryStore.buildPromptSection(),
            projectSummaryDigest = manifestSummary
        )

        val contactSheetBitmap: Bitmap? = workingManifest?.contactSheetPath
            ?.let { File(it) }
            ?.takeIf { it.exists() && it.length() > 128L }
            ?.let { file -> runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull() }

        val firstTurnContent: Content = content {
            if (contactSheetBitmap != null) {
                image(contactSheetBitmap)
            }
            text(userMessage)
        }

        var usedFallback = false
        return try {
            onStatus?.invoke("Gemini Copilot is planning edits…")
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
            Log.e(TAG, "Copilot turn failed", e)
            if (contactSheetBitmap != null && !contactSheetBitmap.isRecycled) {
                contactSheetBitmap.recycle()
            }
            CopilotTurnOutcome(
                assistantMessage = "Could not complete cloud Copilot edit: ${e.localizedMessage ?: "unknown error"}.",
                updatedProject = workingProject,
                updatedManifest = workingManifest,
                executedPills = pills,
                modelUsed = "error",
                errorMessage = e.localizedMessage
            )
        }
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
                maxOutputTokens = 4096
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

package com.kimo.engine.promptedit

import com.kimo.core.asr.SubtitleFormatter
import com.kimo.core.model.AspectRatioPreset
import com.kimo.core.model.AudioEnhancementSpec
import com.kimo.core.model.CreationMode
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.EffectSpec
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import com.kimo.core.model.NoiseCleanPreset
import com.kimo.core.model.SubtitleCue
import com.kimo.core.model.TrackType
import com.kimo.core.motion.MotionPresetEngine
import com.kimo.core.motion.MotionPresetId
import com.kimo.core.subtitles.SubtitleStyleEngine
import com.kimo.core.timeline.TimelineEngine
import com.kimo.domain.analysis.AssetIntelligenceBundle
import com.kimo.domain.clipping.ClipScore
import com.kimo.domain.clipping.EditPlan
import com.kimo.domain.clipping.EditPlanAudioConfig
import com.kimo.domain.clipping.EditPlanClipInstruction
import com.kimo.domain.clipping.EditPlanSubtitleConfig
import com.kimo.domain.common.DomainError
import com.kimo.domain.common.DomainErrorCode
import com.kimo.domain.common.OperationResult
import com.kimo.domain.media.StudioMediaAsset
import com.kimo.engine.PromptEditPlannerPort
import com.kimo.engine.autoreframe.AutoReframeEngine
import com.kimo.engine.autoreframe.ReframeMode
import com.kimo.engine.autoreframe.ReframeOptions
import java.util.Locale
import java.util.UUID

data class EditPlanValidationResult(
    val isValid: Boolean,
    val errors: List<String> = emptyList()
)

/**
 * Validates declarative [EditPlan] schemas so no invalid asset references, negative durations,
 * unsupported presets, or arbitrary executable strings can ever reach the timeline builder.
 */
object EditPlanValidator {

    private val allowedAspectLabels = setOf("9:16", "16:9", "1:1", "4:5", "3:4", "4:3")
    private val allowedTransitions = setOf("NONE", "CROSS_DISSOLVE", "FADE_BLACK", "SMOOTH_CUT")
    private val allowedReframeTargets = setOf(
        "FACE_CENTERED",
        "PERSON_CENTERED",
        "ACTIVE_SPEAKER",
        "TWO_PERSON_STACKED",
        "PICTURE_IN_PICTURE",
        "CENTER"
    )
    private val allowedMotionPresets = MotionPresetId.entries.map { it.name }.toSet()

    fun validate(
        plan: EditPlan,
        bundlesByAssetId: Map<String, AssetIntelligenceBundle>
    ): EditPlanValidationResult {
        val errors = mutableListOf<String>()
        if (plan.targetDurationSec !in 5..600) {
            errors.add("Target duration must be between 5 and 600 seconds.")
        }
        if (plan.aspectRatioLabel !in allowedAspectLabels) {
            errors.add("Unsupported aspect ratio '${plan.aspectRatioLabel}'.")
        }
        if (plan.clips.isEmpty()) {
            errors.add("Edit plan must include at least one clip segment.")
        }
        plan.clips.forEachIndexed { idx, clip ->
            val bundle = bundlesByAssetId[clip.sourceAssetId]
            if (bundle == null) {
                errors.add("Clip #$idx references unknown asset '${clip.sourceAssetId}'.")
            } else {
                val maxMs = bundle.probe.durationMs.coerceAtLeast(1_000L)
                if (clip.startTimeMs < 0L || clip.endTimeMs <= clip.startTimeMs) {
                    errors.add("Clip #$idx has invalid time range [${clip.startTimeMs}, ${clip.endTimeMs}].")
                } else if (clip.endTimeMs > maxMs + 500L) {
                    errors.add("Clip #$idx exceeds source video duration ($maxMs ms).")
                }
            }
            if (clip.motionPresetId !in allowedMotionPresets) {
                errors.add("Clip #$idx uses unsupported motion preset '${clip.motionPresetId}'.")
            }
            if (clip.transitionType !in allowedTransitions) {
                errors.add("Clip #$idx uses unsupported transition '${clip.transitionType}'.")
            }
            if (clip.reframeTarget !in allowedReframeTargets) {
                errors.add("Clip #$idx uses unsupported reframe target '${clip.reframeTarget}'.")
            }
        }
        return EditPlanValidationResult(isValid = errors.isEmpty(), errors = errors)
    }
}

/**
 * Phase 13 Deterministic Offline Prompt-to-Edit Planner.
 * Converts natural language editing requests (e.g., "Make a 30s vertical highlight reel with bold
 * captions and clean speech") into a strictly validated, human-inspectable [EditPlan] without
 * requiring any cloud connection.
 */
class PromptToEditPlanner(
    private val geminiGateway: com.kimo.core.ai.KimoGeminiGateway? = null
) : PromptEditPlannerPort {

    override suspend fun generateEditPlan(
        prompt: String,
        bundles: List<AssetIntelligenceBundle>,
        rankedScores: List<ClipScore>,
        allowCloudAssist: Boolean
    ): OperationResult<EditPlan> {
        if (bundles.isEmpty()) {
            return OperationResult.Failure(
                DomainError(
                    code = DomainErrorCode.VALIDATION_FAILED,
                    message = "Add at least one analyzed video before generating an edit plan."
                )
            )
        }
        val bundlesById = bundles.associateBy { it.assetId }
        val normalized = prompt.trim().lowercase(Locale.US)

        if (allowCloudAssist && geminiGateway != null && geminiGateway.hasNetworkConnectivity()) {
            val aiPlan = tryBuildGeminiEditPlan(
                prompt = prompt.trim().ifBlank { "Create a 30s vertical highlight reel with bold captions" },
                bundles = bundles,
                bundlesById = bundlesById,
                rankedScores = rankedScores,
                normalizedPrompt = normalized
            )
            if (aiPlan != null) {
                return OperationResult.Success(aiPlan)
            }
        }

        val targetDurationSec = parseDurationSeconds(normalized)
        val aspectRatio = parseAspectRatio(normalized)
        val motionPreset = parseMotionPreset(normalized)
        val transitionType = parseTransitionType(normalized)
        val reframeTarget = parseReframeTarget(normalized)
        val subtitleTemplate = parseSubtitleTemplate(normalized)
        val subtitlesEnabled = !normalized.contains("no caption") &&
            !normalized.contains("no subtitle") &&
            !normalized.contains("without subtitle")
        val targetTranslation = parseTranslationCode(normalized)
        val noiseClean = !normalized.contains("raw audio") && !normalized.contains("keep background noise")
        val audioPreset = when {
            normalized.contains("crowd") || normalized.contains("noisy") -> "MAX_CROWD_CUT"
            normalized.contains("light") || normalized.contains("natural") -> "LIGHT"
            else -> "STUDIO_SPEECH"
        }

        val orderedPool = prioritizeByPromptIntent(normalized, rankedScores)
        val targetMs = targetDurationSec * 1_000L
        val selectedInstructions = mutableListOf<EditPlanClipInstruction>()
        var accumulatedMs = 0L

        if (orderedPool.isNotEmpty()) {
            for (score in orderedPool) {
                val bundle = bundlesById[score.sourceAssetId] ?: continue
                val maxDur = bundle.probe.durationMs.coerceAtLeast(1_000L)
                val start = score.startTimeMs.coerceIn(0L, (maxDur - 500L).coerceAtLeast(0L))
                val end = score.endTimeMs.coerceIn(start + 500L, maxDur)
                val segDur = end - start

                // Avoid overlapping same-source segments
                val overlaps = selectedInstructions.any { existing ->
                    existing.sourceAssetId == score.sourceAssetId &&
                        minOf(existing.endTimeMs, end) - maxOf(existing.startTimeMs, start) > 500L
                }
                if (overlaps) continue

                val trimmedEnd = if (selectedInstructions.isNotEmpty() && accumulatedMs + segDur > targetMs + 4_000L) {
                    val remaining = (targetMs - accumulatedMs).coerceAtLeast(3_000L)
                    minOf(end, start + remaining)
                } else {
                    end
                }

                selectedInstructions.add(
                    EditPlanClipInstruction(
                        sourceAssetId = score.sourceAssetId,
                        startTimeMs = start,
                        endTimeMs = trimmedEnd,
                        timelineOrder = selectedInstructions.size,
                        motionPresetId = motionPreset.name,
                        transitionType = transitionType,
                        transitionDurationMs = if (transitionType == "NONE") 0L else 350L,
                        reframeTarget = reframeTarget,
                        reason = score.explanation.ifBlank { "Top ranked moment (${score.overallScore.toInt()}%)" }
                    )
                )
                accumulatedMs += (trimmedEnd - start)
                if (accumulatedMs >= targetMs || selectedInstructions.size >= 8) break
            }
        }

        // Deterministic fallback if no ranked candidates existed yet (e.g. direct quick edit)
        if (selectedInstructions.isEmpty()) {
            val perAssetMs = (targetMs / bundles.size.coerceAtLeast(1)).coerceIn(3_000L, 15_000L)
            bundles.forEachIndexed { idx, bundle ->
                val maxDur = bundle.probe.durationMs.coerceAtLeast(2_000L)
                val clipEnd = minOf(maxDur, perAssetMs)
                selectedInstructions.add(
                    EditPlanClipInstruction(
                        sourceAssetId = bundle.assetId,
                        startTimeMs = 0L,
                        endTimeMs = clipEnd,
                        timelineOrder = idx,
                        motionPresetId = motionPreset.name,
                        transitionType = transitionType,
                        transitionDurationMs = if (transitionType == "NONE") 0L else 350L,
                        reframeTarget = reframeTarget,
                        reason = "Opening highlight from video ${idx + 1}"
                    )
                )
            }
        }

        val plan = EditPlan(
            id = "plan_${UUID.randomUUID().toString().take(8)}",
            prompt = prompt.trim().ifBlank { "Highlight montage" },
            targetDurationSec = targetDurationSec,
            aspectRatioLabel = aspectRatio,
            clips = selectedInstructions,
            subtitles = EditPlanSubtitleConfig(
                enabled = subtitlesEnabled,
                languageCode = bundles.firstNotNullOfOrNull { it.transcript?.detectedLanguage } ?: "en",
                targetTranslationCode = targetTranslation,
                templateId = subtitleTemplate,
                burnInOnExport = true
            ),
            audio = EditPlanAudioConfig(
                noiseCleanEnabled = noiseClean,
                presetName = audioPreset,
                musicPlacementVolume = if (normalized.contains("music") || normalized.contains("beat")) 0.45f else 0.25f,
                fadeInMs = 350L,
                fadeOutMs = 600L
            ),
            plannerSource = "Offline Smart Planner",
            summary = buildHumanSummary(
                clipCount = selectedInstructions.size,
                totalSec = (selectedInstructions.sumOf { it.endTimeMs - it.startTimeMs } / 1000L).toInt(),
                aspectRatio = aspectRatio,
                subtitleTemplate = if (subtitlesEnabled) subtitleTemplate else "off"
            )
        )

        val validation = EditPlanValidator.validate(plan, bundlesById)
        return if (validation.isValid) {
            OperationResult.Success(plan)
        } else {
            OperationResult.Failure(
                DomainError(
                    code = DomainErrorCode.VALIDATION_FAILED,
                    message = validation.errors.joinToString(" ")
                )
            )
        }
    }

    private fun parseDurationSeconds(text: String): Int {
        val secRegex = Regex("""(\d{1,3})\s*(?:s|sec|secs|second|seconds)\b""")
        secRegex.find(text)?.groupValues?.get(1)?.toIntOrNull()?.let {
            return it.coerceIn(10, 180)
        }
        val minRegex = Regex("""(\d)\s*(?:m|min|mins|minute|minutes)\b""")
        minRegex.find(text)?.groupValues?.get(1)?.toIntOrNull()?.let {
            return (it * 60).coerceIn(15, 180)
        }
        return when {
            text.contains("quick") || text.contains("short") || text.contains("teaser") -> 20
            text.contains("recap") || text.contains("story") -> 45
            text.contains("long") || text.contains("full") -> 60
            else -> 30
        }
    }

    private fun parseAspectRatio(text: String): String = when {
        text.contains("16:9") || text.contains("landscape") || text.contains("youtube") || text.contains("wide") -> "16:9"
        text.contains("1:1") || text.contains("square") -> "1:1"
        text.contains("4:5") || text.contains("feed") -> "4:5"
        text.contains("3:4") -> "3:4"
        else -> "9:16"
    }

    private fun parseMotionPreset(text: String): MotionPresetId = when {
        text.contains("punch") || text.contains("zoom") || text.contains("energetic") || text.contains("gaming") -> MotionPresetId.ZOOM_IN_FOCUS
        text.contains("pop") || text.contains("bounce") || text.contains("fun") -> MotionPresetId.SPRING_POP
        text.contains("slide") || text.contains("pan") -> MotionPresetId.PAN_LEFT
        text.contains("reveal") || text.contains("pull") -> MotionPresetId.ZOOM_OUT_REVEAL
        text.contains("static") || text.contains("calm") || text.contains("still") -> MotionPresetId.NONE
        else -> MotionPresetId.KEN_BURNS
    }

    private fun parseTransitionType(text: String): String = when {
        text.contains("hard cut") || text.contains("fast cut") || text.contains("no transition") -> "NONE"
        text.contains("fade black") || text.contains("cinematic") -> "FADE_BLACK"
        else -> "CROSS_DISSOLVE"
    }

    private fun parseReframeTarget(text: String): String = when {
        text.contains("split") || text.contains("two person") || text.contains("interview") -> "TWO_PERSON_STACKED"
        text.contains("pip") || text.contains("picture in picture") -> "PICTURE_IN_PICTURE"
        text.contains("person") || text.contains("full body") -> "PERSON_CENTERED"
        text.contains("speaker") || text.contains("podcast") -> "ACTIVE_SPEAKER"
        else -> "FACE_CENTERED"
    }

    private fun parseSubtitleTemplate(text: String): String = when {
        text.contains("hormozi") || text.contains("bold") -> "hormozi"
        text.contains("mrbeast") || text.contains("beast") -> "mrbeast"
        text.contains("minimal") || text.contains("clean") -> "minimal"
        text.contains("neon") || text.contains("glow") -> "neon"
        text.contains("podcast") -> "podcast"
        text.contains("tiktok") || text.contains("reel") -> "tiktok"
        text.contains("hindi") || text.contains("devanagari") -> "devanagari_clean"
        else -> "hormozi"
    }

    private fun parseTranslationCode(text: String): String? = when {
        text.contains("to hindi") || text.contains("in hindi") -> "hi"
        text.contains("to english") || text.contains("in english") -> "en"
        text.contains("to spanish") || text.contains("in spanish") -> "es"
        text.contains("to hinglish") || text.contains("in hinglish") -> "hi-Latn"
        else -> null
    }

    private fun prioritizeByPromptIntent(
        text: String,
        scores: List<ClipScore>
    ): List<ClipScore> = when {
        text.contains("speech") || text.contains("podcast") || text.contains("talk") || text.contains("quote") ->
            scores.sortedByDescending { it.individualScores["speechImportance"] ?: it.overallScore }
        text.contains("visual") || text.contains("scenic") || text.contains("travel") || text.contains("cinematic") ->
            scores.sortedByDescending { it.individualScores["visualQuality"] ?: it.overallScore }
        text.contains("action") || text.contains("gaming") || text.contains("energy") || text.contains("funny") ->
            scores.sortedByDescending {
                (it.individualScores["audioDynamics"] ?: 0f) * 0.5f +
                    (it.individualScores["sceneActivity"] ?: 0f) * 0.5f
            }
        else -> scores.sortedByDescending { it.overallScore }
    }

    private fun buildHumanSummary(
        clipCount: Int,
        totalSec: Int,
        aspectRatio: String,
        subtitleTemplate: String
    ): String {
        val captionDesc = if (subtitleTemplate == "off") "captions off" else "$subtitleTemplate captions"
        return "$clipCount highlights (~${totalSec}s) in $aspectRatio with $captionDesc."
    }

    private suspend fun tryBuildGeminiEditPlan(
        prompt: String,
        bundles: List<AssetIntelligenceBundle>,
        bundlesById: Map<String, AssetIntelligenceBundle>,
        rankedScores: List<ClipScore>,
        normalizedPrompt: String
    ): EditPlan? {
        val gateway = geminiGateway ?: return null
        val summaryLines = buildString {
            bundles.forEach { b ->
                val durSec = b.probe.durationMs / 1000.0
                append("ASSET id=${b.assetId} duration=${String.format(Locale.US, "%.1f", durSec)}s ")
                append("sharpness=${String.format(Locale.US, "%.2f", b.visualQuality.sharpness)} ")
                val transcriptPreview = b.transcript?.segments?.take(6)?.joinToString(" ") { it.text }.orEmpty()
                if (transcriptPreview.isNotBlank()) {
                    append("transcript=\"${transcriptPreview.take(160)}\"")
                }
                append('\n')
            }
            rankedScores.sortedByDescending { it.overallScore }.take(14).forEach { s ->
                append(
                    "CANDIDATE assetId=${s.sourceAssetId} start=${String.format(Locale.US, "%.1f", s.startTimeMs / 1000.0)}s " +
                        "end=${String.format(Locale.US, "%.1f", s.endTimeMs / 1000.0)}s score=${s.overallScore.toInt()} " +
                        "note=\"${s.explanation.take(80)}\"\n"
                )
            }
        }

        val outcome = gateway.planSmartClipHighlights(
            prompt = prompt,
            candidateSummaryLines = summaryLines
        )
        val payload = (outcome as? com.kimo.core.ai.GeminiGatewayOutcome.Success) ?: return null
        val aiData = payload.data
        if (aiData.clips.isEmpty()) return null

        val validatedClips = mutableListOf<EditPlanClipInstruction>()
        aiData.clips.take(6).forEach { item ->
            val bundle = bundlesById[item.assetId] ?: bundles.firstOrNull() ?: return@forEach
            val maxDur = bundle.probe.durationMs.coerceAtLeast(1_500L)
            val startMs = (item.startSec * 1000.0).toLong().coerceIn(0L, (maxDur - 1_000L).coerceAtLeast(0L))
            val endMs = (item.endSec * 1000.0).toLong().coerceIn(startMs + 1_000L, maxDur)
            val motion = MotionPresetId.entries.firstOrNull { it.name == item.motionPreset }?.name
                ?: MotionPresetId.KEN_BURNS.name
            val transition = item.transitionType.takeIf {
                it in setOf("NONE", "CROSS_DISSOLVE", "FADE_BLACK", "SMOOTH_CUT")
            } ?: "CROSS_DISSOLVE"
            val reframe = item.reframeTarget.takeIf {
                it in setOf("FACE_CENTERED", "PERSON_CENTERED", "ACTIVE_SPEAKER", "CENTER")
            } ?: "ACTIVE_SPEAKER"

            validatedClips.add(
                EditPlanClipInstruction(
                    sourceAssetId = bundle.assetId,
                    startTimeMs = startMs,
                    endTimeMs = endMs,
                    timelineOrder = validatedClips.size,
                    motionPresetId = motion,
                    transitionType = transition,
                    transitionDurationMs = if (transition == "NONE") 0L else 350L,
                    reframeTarget = reframe,
                    reason = buildString {
                        if (item.hookTitle.isNotBlank()) append("${item.hookTitle}: ")
                        append(item.rationale.ifBlank { "Selected by Gemini AI" })
                    }
                )
            )
        }
        if (validatedClips.isEmpty()) return null

        val totalSec = (validatedClips.sumOf { it.endTimeMs - it.startTimeMs } / 1000L)
            .toInt()
            .coerceIn(5, 600)
        val aspect = aiData.aspectRatioLabel.takeIf { it in setOf("9:16", "16:9", "1:1", "4:5") }
            ?: parseAspectRatio(normalizedPrompt)
        val subtitlesEnabled = !normalizedPrompt.contains("no caption") &&
            !normalizedPrompt.contains("no subtitle")

        val plan = EditPlan(
            id = "ai_plan_${UUID.randomUUID().toString().take(8)}",
            prompt = prompt,
            targetDurationSec = totalSec,
            aspectRatioLabel = aspect,
            clips = validatedClips,
            subtitles = EditPlanSubtitleConfig(
                enabled = subtitlesEnabled,
                languageCode = bundles.firstNotNullOfOrNull { it.transcript?.detectedLanguage } ?: "en",
                targetTranslationCode = parseTranslationCode(normalizedPrompt),
                templateId = aiData.subtitleTemplateId.ifBlank { "hormozi" },
                burnInOnExport = true
            ),
            audio = EditPlanAudioConfig(
                noiseCleanEnabled = !normalizedPrompt.contains("raw audio"),
                presetName = "STUDIO_SPEECH",
                musicPlacementVolume = 0.25f,
                fadeInMs = 350L,
                fadeOutMs = 600L
            ),
            plannerSource = "Gemini AI (${payload.modelUsed})",
            summary = aiData.summary.ifBlank {
                buildHumanSummary(validatedClips.size, totalSec, aspect, aiData.subtitleTemplateId)
            }
        )

        return if (EditPlanValidator.validate(plan, bundlesById).isValid) plan else null
    }
}

/**
 * Converts a validated, user-approved [EditPlan] into a non-destructive [EditorProject]
 * ready to open directly inside Kimo's existing Studio timeline editor.
 */
object EditPlanToProjectBuilder {

    fun buildProject(
        plan: EditPlan,
        assetsById: Map<String, StudioMediaAsset>,
        bundlesByAssetId: Map<String, AssetIntelligenceBundle>,
        projectName: String = "Smart Montage",
        autoReframeEngine: AutoReframeEngine = AutoReframeEngine()
    ): EditorProject {
        val aspectPreset = AspectRatioPreset.entries.firstOrNull { it.label == plan.aspectRatioLabel }
            ?: AspectRatioPreset.PORTRAIT_9_16

        val usedAssets = plan.clips.map { it.sourceAssetId }.distinct().mapNotNull { id ->
            val src = assetsById[id] ?: return@mapNotNull null
            MediaAsset(
                id = src.id,
                uri = src.uri,
                localPath = null,
                displayName = src.displayName,
                mediaType = MediaType.VIDEO,
                durationUs = src.durationMs * 1_000L,
                width = src.width.takeIf { it > 0 },
                height = src.height.takeIf { it > 0 },
                rotation = src.rotationDegrees
            )
        }

        val noisePreset = NoiseCleanPreset.entries.firstOrNull { it.name == plan.audio.presetName }
            ?: NoiseCleanPreset.STUDIO_SPEECH

        val videoClips = mutableListOf<EditorClip>()
        val collectedSubtitles = mutableListOf<SubtitleCue>()
        var cursorUs = 0L

        plan.clips.sortedBy { it.timelineOrder }.forEachIndexed { idx, inst ->
            val sourceStartUs = inst.startTimeMs.coerceAtLeast(0L) * 1_000L
            val sourceEndUs = inst.endTimeMs.coerceAtLeast(inst.startTimeMs + 500L) * 1_000L
            val clipDurUs = (sourceEndUs - sourceStartUs).coerceAtLeast(TimelineEngine.MIN_CLIP_DURATION_US)

            val bundle = bundlesByAssetId[inst.sourceAssetId]
            val reframeMode = ReframeMode.entries.firstOrNull { it.name == inst.reframeTarget }
                ?: ReframeMode.ACTIVE_SPEAKER
            val cropKeyframes = if (bundle != null) {
                autoReframeEngine.computeDetailedCropPath(
                    bundle = bundle,
                    startMs = inst.startTimeMs,
                    endMs = inst.endTimeMs,
                    options = ReframeOptions(
                        targetAspectWidth = aspectPreset.width,
                        targetAspectHeight = aspectPreset.height,
                        mode = reframeMode
                    )
                )
            } else {
                emptyList()
            }

            val baseTransform = cropKeyframes.firstOrNull()?.let {
                autoReframeEngine.cropToTransformSpec(it.cropBox)
            } ?: com.kimo.core.model.TransformSpec()

            val motionPreset = MotionPresetId.entries.firstOrNull { it.name == inst.motionPresetId }
                ?: MotionPresetId.KEN_BURNS
            val keyframes = MotionPresetEngine.generateKeyframesForPreset(motionPreset, clipDurUs)

            val transitionEffects = buildList {
                if (inst.transitionType != "NONE" && inst.transitionDurationMs > 0L) {
                    val durSec = (inst.transitionDurationMs / 1000f).coerceIn(0.15f, 1.5f)
                    add(
                        EffectSpec(
                            id = "fx_trans_$idx",
                            effectType = when (inst.transitionType) {
                                "FADE_BLACK" -> "transition_fade_black"
                                else -> "transition_dissolve"
                            },
                            intensity = 1f,
                            parameters = mapOf("durationSec" to durSec),
                            enabled = true
                        )
                    )
                }
            }

            videoClips.add(
                EditorClip(
                    id = "montage_clip_${idx}_${UUID.randomUUID().toString().take(6)}",
                    assetId = inst.sourceAssetId,
                    label = assetsById[inst.sourceAssetId]?.displayName ?: "Clip ${idx + 1}",
                    timelineStartUs = cursorUs,
                    sourceStartUs = sourceStartUs,
                    sourceEndUs = sourceEndUs,
                    transform = baseTransform,
                    effects = transitionEffects,
                    keyframes = keyframes,
                    audioEnhancement = AudioEnhancementSpec(
                        noiseCleanEnabled = plan.audio.noiseCleanEnabled,
                        preset = noisePreset,
                        suppressionStrength = noisePreset.suppressionStrength,
                        voiceIsolationLevel = noisePreset.voiceIsolation,
                        fadeInUs = if (idx == 0) plan.audio.fadeInMs * 1_000L else 0L,
                        fadeOutUs = if (idx == plan.clips.lastIndex) plan.audio.fadeOutMs * 1_000L else 0L
                    )
                )
            )

            // Slice and align local transcript cues to montage timeline
            if (plan.subtitles.enabled && bundle?.transcript != null) {
                bundle.transcript.segments.forEach { seg ->
                    val overlapStart = maxOf(seg.startMs, inst.startTimeMs)
                    val overlapEnd = minOf(seg.endMs, inst.endTimeMs)
                    if (overlapEnd - overlapStart >= 250L && seg.text.isNotBlank()) {
                        val relStartUs = cursorUs + (overlapStart - inst.startTimeMs) * 1_000L
                        val relEndUs = cursorUs + (overlapEnd - inst.startTimeMs) * 1_000L
                        collectedSubtitles.add(
                            SubtitleCue(
                                id = "m_cue_${idx}_${collectedSubtitles.size}",
                                startUs = relStartUs,
                                endUs = relEndUs,
                                originalText = seg.text.trim(),
                                sourceLanguage = bundle.transcript.detectedLanguage,
                                templateId = plan.subtitles.templateId
                            )
                        )
                    }
                }
            }

            cursorUs += clipDurUs
        }

        val defaultBrand = com.kimo.core.model.BrandKitSpec()
        val preset = SubtitleStyleEngine.resolveTemplatePreset(plan.subtitles.templateId)
        val subtitleStyle = SubtitleStyleEngine.presetSpec(
            preset = preset,
            brandKit = defaultBrand,
            preserveBurnIn = plan.subtitles.burnInOnExport
        )

        val tracks = EditorProject.defaultTracks().map { track ->
            if (track.type == TrackType.VIDEO) track.copy(clips = videoClips) else track
        }

        val baseProject = EditorProject(
            id = "proj_${UUID.randomUUID().toString().take(8)}",
            name = projectName.ifBlank { "Smart Montage" },
            notes = plan.summary,
            creationMode = CreationMode.MULTI_CLIP,
            aspectRatio = aspectPreset,
            width = aspectPreset.width,
            height = aspectPreset.height,
            tracks = tracks,
            assets = usedAssets,
            subtitleStyle = subtitleStyle,
            durationUs = cursorUs.coerceAtLeast(TimelineEngine.MIN_CLIP_DURATION_US)
        )

        return if (collectedSubtitles.isNotEmpty()) {
            SubtitleFormatter.syncSubtitlesToProject(baseProject, collectedSubtitles)
        } else {
            baseProject
        }
    }
}

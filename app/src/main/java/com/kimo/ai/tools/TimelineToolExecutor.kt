package com.kimo.ai.tools

import com.kimo.ai.barsol.BarsolEditorialV1
import com.kimo.ai.inspector.MediaManifest
import com.kimo.ai.inspector.SubjectSafeZone
import com.kimo.ai.inspector.VideoInspectorEngine
import com.kimo.core.audio.AudioDuckingEnvelopeEngine
import com.kimo.core.audio.SoundLibraryCatalog
import com.kimo.core.audio.StudioSilenceTrimEngine
import com.kimo.core.model.ColorGradeSpec
import com.kimo.core.model.DepthTypographySpec
import com.kimo.core.model.EasingSpec
import com.kimo.core.model.EasingType
import com.kimo.core.model.EditorProject
import com.kimo.core.model.Keyframe
import com.kimo.core.model.KeyframeProperty
import com.kimo.core.model.TrackType
import com.kimo.core.rendering.BarsolCardDeckSpec
import com.kimo.core.rendering.BarsolCardItemSpec
import com.kimo.core.rendering.BarsolFontRole
import com.kimo.core.rendering.BarsolKineticTextCardSpec
import com.kimo.core.rendering.BarsolShaderCueSpec
import com.kimo.core.rendering.BarsolShaderType
import com.kimo.core.rendering.BarsolSilhouetteCardSpec
import com.kimo.core.rendering.BarsolSilhouetteTheme
import com.kimo.core.rendering.CurvedCaptionCueSpec
import com.kimo.core.rendering.CurvedCaptionPathMode
import com.kimo.core.rendering.CurvedPathCaptionRenderer
import com.kimo.core.timeline.TimelineEngine
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.util.UUID

data class ToolExecutionPill(
    val id: String,
    val toolName: String,
    val label: String,
    val seekTimeUs: Long? = null,
    val didMutate: Boolean = true
)

data class ToolExecutionResult(
    val updatedProject: EditorProject,
    val responseJson: JsonObject,
    val pill: ToolExecutionPill,
    val didMutate: Boolean,
    val updatedManifest: MediaManifest? = null
)

/**
 * Executes Gemini FunctionCallPart tool invocations deterministically against Kimo's
 * non-destructive [EditorProject] state, timeline engines, SFX catalog, and snapshot/memory stores.
 */
class TimelineToolExecutor(
    private val snapshotManager: TimelineSnapshotManager,
    private val styleMemoryStore: StyleMemoryStore,
    private val videoInspectorEngine: VideoInspectorEngine? = null
) {

    suspend fun execute(
        toolName: String,
        args: Map<String, JsonElement>,
        currentProject: EditorProject,
        currentManifest: MediaManifest?,
        waveformsByKey: Map<String, List<Float>> = emptyMap()
    ): ToolExecutionResult {
        val totalUs = TimelineEngine.computeProjectDurationUs(currentProject).coerceAtLeast(1_000_000L)
        return when (toolName) {
            "inspect_project_state" -> {
                val videoClips = currentProject.tracks.filter { it.type == TrackType.VIDEO }.flatMap { it.clips }
                val json = buildJsonObject {
                    put("projectId", currentProject.id)
                    put("projectName", currentProject.name)
                    put("durationMs", totalUs / 1_000L)
                    put("videoClipCount", videoClips.size)
                    put("subtitleCount", currentProject.subtitles.size)
                    put("depthTitleCount", currentProject.depthTypographyItems.size)
                    put("curvedCaptionCount", currentProject.barsolCurvedCaptions.size)
                    put("shaderCueCount", currentProject.barsolShaderCues.size)
                    put("cardDeckCount", currentProject.barsolCardDecks.size)
                    put("silhouetteCardCount", currentProject.barsolSilhouetteCards.size)
                    put("kineticCardCount", currentProject.barsolKineticCards.size)
                    put("snapshotCount", snapshotManager.snapshotCount())
                }
                ToolExecutionResult(
                    updatedProject = currentProject,
                    responseJson = json,
                    pill = ToolExecutionPill(
                        id = nextPillId(),
                        toolName = toolName,
                        label = "Inspected timeline (${totalUs / 1_000_000L}s)",
                        didMutate = false
                    ),
                    didMutate = false,
                    updatedManifest = currentManifest
                )
            }

            "analyze_raw_footage" -> {
                val manifest = if (currentManifest != null) {
                    currentManifest
                } else {
                    videoInspectorEngine?.inspectProject(currentProject, waveformsByKey)
                }
                val nextProject = if (manifest != null) {
                    currentProject.copy(subjectSafeZone = manifest.subjectBounds)
                } else {
                    currentProject
                }
                val json = buildJsonObject {
                    put("ok", manifest != null)
                    put("durationMs", manifest?.durationMs ?: (totalUs / 1_000L))
                    put("wordCount", manifest?.wordTimestamps?.size ?: currentProject.subtitles.size)
                    put("silenceGapCount", manifest?.silenceIntervals?.size ?: 0)
                    put("beatPeakCount", manifest?.beatPeaksMs?.size ?: 0)
                    put("safeCaptionY", (manifest?.subjectBounds ?: currentProject.subjectSafeZone)?.recommendedCaptionY()?.toDouble() ?: 0.80)
                }
                ToolExecutionResult(
                    updatedProject = nextProject,
                    responseJson = json,
                    pill = ToolExecutionPill(
                        id = nextPillId(),
                        toolName = toolName,
                        label = "Analyzed footage (${manifest?.wordTimestamps?.size ?: 0} words)",
                        didMutate = manifest != null
                    ),
                    didMutate = manifest != null,
                    updatedManifest = manifest
                )
            }

            "extract_preview_frames" -> {
                val startMs = args.longArg("startMs", 0L).coerceAtLeast(0L)
                val endMs = args.longArg("endMs", totalUs / 1_000L).coerceAtLeast(startMs + 250L)
                val frameCount = args.longArg("frameCount", 6L).toInt().coerceIn(1, 12)
                val framesSummary = currentManifest?.sampledFrames?.filter {
                    it.timestampMs in startMs..endMs
                }?.take(frameCount).orEmpty()
                val json = buildJsonObject {
                    put("startMs", startMs)
                    put("endMs", endMs)
                    put("availableFrames", framesSummary.size)
                    put(
                        "timestampsMs",
                        buildJsonArray {
                            framesSummary.forEach { add(JsonPrimitive(it.timestampMs)) }
                        }
                    )
                }
                ToolExecutionResult(
                    updatedProject = currentProject,
                    responseJson = json,
                    pill = ToolExecutionPill(
                        id = nextPillId(),
                        toolName = toolName,
                        label = "Reviewed ${framesSummary.size.coerceAtLeast(1)} frames @ ${formatSec(startMs * 1_000L)}",
                        seekTimeUs = startMs * 1_000L,
                        didMutate = false
                    ),
                    didMutate = false
                )
            }

            "remove_dead_air" -> {
                val minSilenceMs = args.longArg("minSilenceMs", 280L).coerceIn(200L, 1_500L)
                val thresholdNorm = args.doubleArg("thresholdDbfs", -38.0).let { dbfs ->
                    if (dbfs <= -50.0) 0.08f else if (dbfs >= -25.0) 0.22f else 0.14f
                }
                val manifestGaps = currentManifest?.silenceIntervals
                    ?.filter { it.durationMs >= minSilenceMs }
                    ?.map { com.kimo.core.audio.SilenceGapInterval(it.startMs * 1_000L, it.endMs * 1_000L) }
                    .orEmpty()
                val detectedGaps = if (manifestGaps.isNotEmpty()) {
                    manifestGaps
                } else {
                    StudioSilenceTrimEngine.detectSilenceGaps(
                        project = currentProject,
                        waveformsByKey = waveformsByKey,
                        thresholdNorm = thresholdNorm,
                        minSilenceMs = minSilenceMs
                    ).gaps
                }
                val trimmed = if (detectedGaps.isNotEmpty()) {
                    StudioSilenceTrimEngine.removeIntervalsRipple(currentProject, detectedGaps)
                } else currentProject
                val savedMs = detectedGaps.sumOf { it.durationUs } / 1_000L
                ToolExecutionResult(
                    updatedProject = trimmed,
                    responseJson = buildJsonObject {
                        put("removedIntervals", detectedGaps.size)
                        put("savedMs", savedMs)
                    },
                    pill = ToolExecutionPill(
                        id = nextPillId(),
                        toolName = toolName,
                        label = if (detectedGaps.isEmpty()) "No dead-air gaps > ${minSilenceMs}ms" else "Cut ${detectedGaps.size} pauses (-${savedMs}ms)",
                        seekTimeUs = detectedGaps.firstOrNull()?.startUs,
                        didMutate = detectedGaps.isNotEmpty()
                    ),
                    didMutate = detectedGaps.isNotEmpty()
                )
            }

            "split_and_punch_in" -> {
                val timestampUs = (args.longArg("timestampMs", 1_000L) * 1_000L).coerceIn(0L, totalUs)
                val targetScale = args.doubleArg("scale", 1.18).toFloat().coerceIn(1.06f, 1.38f)
                val nextTracks = currentProject.tracks.map { track ->
                    if (track.type != TrackType.VIDEO) return@map track
                    track.copy(
                        clips = track.clips.map { clip ->
                            val clipEnd = clip.timelineStartUs + TimelineEngine.clipDurationUs(clip)
                            if (timestampUs in clip.timelineStartUs..clipEnd) {
                                val localUs = (timestampUs - clip.timelineStartUs).coerceAtLeast(0L)
                                val easing = EasingSpec(type = EasingType.EASE_OUT)
                                val kfId = UUID.randomUUID().toString().take(6)
                                clip.copy(
                                    keyframes = clip.keyframes + listOf(
                                        Keyframe("pi_sx_$kfId", localUs, KeyframeProperty.SCALE_X, targetScale, easing),
                                        Keyframe("pi_sy_$kfId", localUs, KeyframeProperty.SCALE_Y, targetScale, easing)
                                    )
                                )
                            } else clip
                        }
                    )
                }
                val updated = currentProject.copy(tracks = nextTracks)
                ToolExecutionResult(
                    updatedProject = updated,
                    responseJson = buildJsonObject {
                        put("appliedAtMs", timestampUs / 1_000L)
                        put("scale", targetScale.toDouble())
                    },
                    pill = ToolExecutionPill(
                        id = nextPillId(),
                        toolName = toolName,
                        label = "Punch-in ${String.format("%.2fx", targetScale)} @ ${formatSec(timestampUs)}",
                        seekTimeUs = timestampUs
                    ),
                    didMutate = true
                )
            }

            "insert_kinetic_text_card" -> {
                val top = args.stringArg("topWord", "IT").ifBlank { "IT" }
                val middle = args.stringArg("middleWord", "WON'T").ifBlank { "WON'T" }
                val bottom = args.stringArg("bottomWord", "WORK.").ifBlank { "WORK." }
                val startUs = (args.longArg("startMs", 1_800L) * 1_000L).coerceIn(0L, totalUs)
                val durUs = (args.longArg("durationMs", 950L) * 1_000L).coerceIn(400_000L, 2_500_000L)
                val card = BarsolKineticTextCardSpec(
                    id = "kin_${UUID.randomUUID().toString().take(6)}",
                    topWord = top,
                    middleWord = middle,
                    bottomWord = bottom,
                    startUs = startUs,
                    endUs = (startUs + durUs).coerceAtMost(totalUs)
                )
                val updated = currentProject.copy(barsolKineticCards = currentProject.barsolKineticCards + card)
                ToolExecutionResult(
                    updatedProject = updated,
                    responseJson = buildJsonObject {
                        put("cardId", card.id)
                        put("startMs", startUs / 1_000L)
                    },
                    pill = ToolExecutionPill(
                        id = nextPillId(),
                        toolName = toolName,
                        label = "Kinetic card '$middle' @ ${formatSec(startUs)}",
                        seekTimeUs = startUs
                    ),
                    didMutate = true
                )
            }

            "insert_silhouette_card" -> {
                val headline = args.stringArg("headline", "EVERY HOOK").ifBlank { "EVERY HOOK" }
                val accent = args.stringArg("accentWord", "MATTERS")
                val themeStr = args.stringArg("theme", "CRIMSON_BG_BLACK_SUBJECT")
                val theme = BarsolSilhouetteTheme.entries.firstOrNull {
                    it.name.equals(themeStr, ignoreCase = true)
                } ?: BarsolSilhouetteTheme.CRIMSON_BG_BLACK_SUBJECT
                val startUs = (args.longArg("startMs", 2_500L) * 1_000L).coerceIn(0L, totalUs)
                val durUs = (args.longArg("durationMs", 1_000L) * 1_000L).coerceIn(400_000L, 2_600_000L)
                val card = BarsolSilhouetteCardSpec(
                    id = "sil_${UUID.randomUUID().toString().take(6)}",
                    headline = headline,
                    accentWord = accent,
                    theme = theme,
                    startUs = startUs,
                    endUs = (startUs + durUs).coerceAtMost(totalUs),
                    useCutoutSilhouette = true
                )
                val updated = currentProject.copy(barsolSilhouetteCards = currentProject.barsolSilhouetteCards + card)
                ToolExecutionResult(
                    updatedProject = updated,
                    responseJson = buildJsonObject {
                        put("cardId", card.id)
                        put("theme", theme.name)
                    },
                    pill = ToolExecutionPill(
                        id = nextPillId(),
                        toolName = toolName,
                        label = "Silhouette '$headline' @ ${formatSec(startUs)}",
                        seekTimeUs = startUs
                    ),
                    didMutate = true
                )
            }

            "insert_broll_or_card_deck" -> {
                val title = args.stringArg("title", "RETENTION").ifBlank { "RETENTION" }
                val metric = args.stringArg("metric", "+88%")
                val startUs = (args.longArg("startMs", 1_500L) * 1_000L).coerceIn(0L, totalUs)
                val durUs = (args.longArg("durationMs", 1_600L) * 1_000L).coerceIn(600_000L, 3_500_000L)
                val side = args.stringArg("anchorSide", "RIGHT")
                val anchorX = if (side.equals("LEFT", ignoreCase = true)) 0.24f else 0.78f
                val deck = BarsolCardDeckSpec(
                    id = "broll_deck_${UUID.randomUUID().toString().take(6)}",
                    cards = listOf(
                        BarsolCardItemSpec(title = title, metric = metric, tag = "BEAT"),
                        BarsolCardItemSpec(title = "PACING", metric = "1.8s", tag = "BARSOL"),
                        BarsolCardItemSpec(title = "WATCH", metric = "3.4x", tag = "HOOK")
                    ),
                    startUs = startUs,
                    endUs = (startUs + durUs).coerceAtMost(totalUs),
                    anchorX = anchorX,
                    anchorY = 0.36f
                )
                val updated = currentProject.copy(barsolCardDecks = currentProject.barsolCardDecks + deck)
                ToolExecutionResult(
                    updatedProject = updated,
                    responseJson = buildJsonObject {
                        put("deckId", deck.id)
                        put("anchorX", anchorX.toDouble())
                    },
                    pill = ToolExecutionPill(
                        id = nextPillId(),
                        toolName = toolName,
                        label = "Added card deck '$title' @ ${formatSec(startUs)}",
                        seekTimeUs = startUs
                    ),
                    didMutate = true
                )
            }

            "add_behind_subject_text" -> {
                val headline = args.stringArg("headline", "STEAL").ifBlank { "STEAL" }
                val startUs = (args.longArg("startMs", 0L) * 1_000L).coerceIn(0L, totalUs)
                val durUs = (args.longArg("durationMs", 1_400L) * 1_000L).coerceIn(600_000L, 4_000_000L)
                val colorStr = args.stringArg("color", "WHITE")
                val hex = if (colorStr.equals("CRIMSON", ignoreCase = true)) BarsolEditorialV1.COLOR_CRIMSON else BarsolEditorialV1.COLOR_WHITE
                val verticalBias = args.doubleArg("verticalBias", 0.28).toFloat().coerceIn(0.16f, 0.56f)
                val spec = DepthTypographySpec(
                    id = "depth_${UUID.randomUUID().toString().take(6)}",
                    enabled = true,
                    headline = headline.uppercase(),
                    startUs = startUs,
                    endUs = (startUs + durUs).coerceAtMost(totalUs),
                    fontId = BarsolFontRole.CONDENSED_DISPLAY.fontId,
                    primaryColorHex = hex,
                    accentColorHex = BarsolEditorialV1.COLOR_OBSIDIAN,
                    verticalBias = verticalBias,
                    horizontalBias = 0.5f,
                    scaleFactor = 1.24f,
                    cutoutOcclusionEnabled = true
                )
                val nextItems = currentProject.depthTypographyItems + spec
                val updated = currentProject.copy(
                    depthTypographyItems = nextItems,
                    depthTypography = nextItems.first()
                )
                ToolExecutionResult(
                    updatedProject = updated,
                    responseJson = buildJsonObject {
                        put("depthId", spec.id)
                        put("headline", spec.headline)
                    },
                    pill = ToolExecutionPill(
                        id = nextPillId(),
                        toolName = toolName,
                        label = "Behind-subject '${spec.headline}' @ ${formatSec(startUs)}",
                        seekTimeUs = startUs
                    ),
                    didMutate = true
                )
            }

            "add_curved_path_caption" -> {
                val text = args.stringArg("text", "Steal our edits").ifBlank { "Steal our edits" }
                val emp = args.stringArg("emphasizedWord", text.split(" ").lastOrNull().orEmpty())
                val modeStr = args.stringArg("pathMode", "ARC_BELOW_SHOULDERS")
                val mode = CurvedCaptionPathMode.entries.firstOrNull {
                    it.name.equals(modeStr, ignoreCase = true)
                } ?: CurvedCaptionPathMode.ARC_BELOW_SHOULDERS
                val startUs = (args.longArg("startMs", 0L) * 1_000L).coerceIn(0L, totalUs)
                val durUs = (args.longArg("durationMs", 1_600L) * 1_000L).coerceIn(600_000L, 4_000_000L)
                val safeZone = currentManifest?.subjectBounds ?: currentProject.subjectSafeZone
                val draft = CurvedCaptionCueSpec(
                    id = "curved_${UUID.randomUUID().toString().take(6)}",
                    text = text,
                    emphasizedWord = emp,
                    startUs = startUs,
                    endUs = (startUs + durUs).coerceAtMost(totalUs),
                    pathMode = mode
                )
                val safeY = CurvedPathCaptionRenderer.resolveSafeCenterY(draft, safeZone)
                val cue = draft.copy(centerY = safeY)
                val updated = currentProject.copy(barsolCurvedCaptions = currentProject.barsolCurvedCaptions + cue)
                ToolExecutionResult(
                    updatedProject = updated,
                    responseJson = buildJsonObject {
                        put("cueId", cue.id)
                        put("resolvedSafeY", safeY.toDouble())
                    },
                    pill = ToolExecutionPill(
                        id = nextPillId(),
                        toolName = toolName,
                        label = "Curved '${text.take(18)}' @ ${formatSec(startUs)}",
                        seekTimeUs = startUs
                    ),
                    didMutate = true
                )
            }

            "add_floating_3d_card_fan" -> {
                val titles = (args["cardTitles"] as? JsonArray)
                    ?.mapNotNull { it.jsonPrimitive.contentOrNull?.takeIf { s -> s.isNotBlank() } }
                    .orEmpty()
                    .ifEmpty { listOf("HOOK #1", "CUT 1.8s", "RETENTION", "MORE VIEWS") }
                val startUs = (args.longArg("startMs", 2_000L) * 1_000L).coerceIn(0L, totalUs)
                val durUs = (args.longArg("durationMs", 1_800L) * 1_000L).coerceIn(700_000L, 4_000_000L)
                val side = args.stringArg("anchorSide", "RIGHT")
                val anchorX = if (side.equals("LEFT", ignoreCase = true)) 0.24f else 0.76f
                val deck = BarsolCardDeckSpec(
                    id = "fan_${UUID.randomUUID().toString().take(6)}",
                    cards = titles.take(10).mapIndexed { i, title ->
                        BarsolCardItemSpec(title = title.uppercase(), metric = "#${i + 1}", tag = "BARSOL")
                    },
                    startUs = startUs,
                    endUs = (startUs + durUs).coerceAtMost(totalUs),
                    anchorX = anchorX,
                    anchorY = 0.38f,
                    fanSpreadDeg = if (titles.size >= 6) 46f else 32f
                )
                val updated = currentProject.copy(barsolCardDecks = currentProject.barsolCardDecks + deck)
                ToolExecutionResult(
                    updatedProject = updated,
                    responseJson = buildJsonObject {
                        put("deckId", deck.id)
                        put("cardCount", deck.cards.size)
                    },
                    pill = ToolExecutionPill(
                        id = nextPillId(),
                        toolName = toolName,
                        label = "${deck.cards.size}-card 3D fan @ ${formatSec(startUs)}",
                        seekTimeUs = startUs
                    ),
                    didMutate = true
                )
            }

            "apply_transition" -> {
                val shaderId = args.stringArg("shaderType", "barsol_whip_pillar")
                val shader = BarsolShaderType.fromId(shaderId) ?: BarsolShaderType.WHIP_PAN_PILLAR_WIPE
                val startUs = (args.longArg("startMs", 1_200L) * 1_000L).coerceIn(0L, totalUs)
                val durUs = (args.longArg("durationMs", 280L) * 1_000L).coerceIn(140_000L, 850_000L)
                val intensity = args.doubleArg("intensity", 1.0).toFloat().coerceIn(0.3f, 1.4f)
                val cue = BarsolShaderCueSpec(
                    id = "sh_${UUID.randomUUID().toString().take(6)}",
                    shaderType = shader,
                    startUs = startUs,
                    endUs = (startUs + durUs).coerceAtMost(totalUs + durUs),
                    intensity = intensity
                )
                val updated = currentProject.copy(barsolShaderCues = currentProject.barsolShaderCues + cue)
                ToolExecutionResult(
                    updatedProject = updated,
                    responseJson = buildJsonObject {
                        put("cueId", cue.id)
                        put("shader", shader.id)
                        put("startMs", startUs / 1_000L)
                    },
                    pill = ToolExecutionPill(
                        id = nextPillId(),
                        toolName = toolName,
                        label = "Applied ${shader.label} @ ${formatSec(startUs)}",
                        seekTimeUs = startUs
                    ),
                    didMutate = true
                )
            }

            "apply_color_grade" -> {
                val contrast = args.doubleArg("contrast", 0.24).toFloat().coerceIn(-0.4f, 0.7f)
                val sat = args.doubleArg("saturation", -0.10).toFloat().coerceIn(-0.8f, 0.8f)
                val exp = args.doubleArg("exposure", 0.04).toFloat().coerceIn(-0.5f, 0.5f)
                val vig = args.doubleArg("vignette", 0.18).toFloat().coerceIn(0f, 0.8f)
                val nextTracks = currentProject.tracks.map { track ->
                    if (track.type != TrackType.VIDEO) return@map track
                    track.copy(
                        clips = track.clips.map { clip ->
                            clip.copy(
                                colorGrade = ColorGradeSpec(
                                    enabled = true,
                                    contrast = contrast,
                                    saturation = sat,
                                    exposure = exp,
                                    vignette = vig,
                                    sharpness = 0.2f
                                )
                            )
                        }
                    )
                }
                val updated = currentProject.copy(tracks = nextTracks)
                ToolExecutionResult(
                    updatedProject = updated,
                    responseJson = buildJsonObject {
                        put("contrast", contrast.toDouble())
                        put("saturation", sat.toDouble())
                    },
                    pill = ToolExecutionPill(
                        id = nextPillId(),
                        toolName = toolName,
                        label = "Applied editorial grade"
                    ),
                    didMutate = true
                )
            }

            "add_sfx_cue" -> {
                val preset = args.stringArg("sfxPreset", "whoosh_whip").lowercase()
                val timestampUs = (args.longArg("timestampMs", 1_200L) * 1_000L).coerceIn(0L, totalUs)
                val catalogId = when {
                    "whoosh" in preset -> "snd_barsol_whoosh_whip"
                    "slam" in preset -> "snd_barsol_sub_slam"
                    "burn" in preset || "leak" in preset -> "snd_barsol_film_burn"
                    "fan" in preset || "card" in preset -> "snd_barsol_card_fan"
                    "fire" in preset -> "snd_barsol_fire_crackle"
                    else -> "snd_barsol_glitch_snap"
                }
                val item = SoundLibraryCatalog.builtInSounds.firstOrNull { it.id == catalogId }
                    ?: SoundLibraryCatalog.builtInSounds.first()
                val updated = SoundLibraryCatalog.attachSoundToProject(
                    project = currentProject,
                    item = item,
                    startUs = timestampUs
                )
                ToolExecutionResult(
                    updatedProject = updated,
                    responseJson = buildJsonObject {
                        put("sfxId", item.id)
                        put("timestampMs", timestampUs / 1_000L)
                    },
                    pill = ToolExecutionPill(
                        id = nextPillId(),
                        toolName = toolName,
                        label = "SFX '${item.name}' @ ${formatSec(timestampUs)}",
                        seekTimeUs = timestampUs
                    ),
                    didMutate = true
                )
            }

            "mix_bgm_with_ducking" -> {
                val duckDb = args.doubleArg("duckDb", -10.0).toFloat().coerceIn(-24f, -3f)
                var duckedClips = 0
                val nextTracks = currentProject.tracks.map { track ->
                    if (track.type != TrackType.MUSIC) return@map track
                    track.copy(
                        clips = track.clips.map { clip ->
                            val spans = AudioDuckingEnvelopeEngine.detectSpeechIntervalsUs(
                                project = currentProject,
                                targetClipId = clip.id,
                                waveformsByKey = waveformsByKey
                            )
                            val kfs = AudioDuckingEnvelopeEngine.generateDuckingVolumeKeyframes(
                                targetClip = clip,
                                speechIntervals = spans,
                                duckDepthDb = duckDb
                            )
                            if (kfs.isNotEmpty()) {
                                duckedClips++
                                clip.copy(keyframes = clip.keyframes.filterNot { it.property == KeyframeProperty.VOLUME } + kfs)
                            } else clip
                        }
                    )
                }
                val updated = currentProject.copy(tracks = nextTracks)
                ToolExecutionResult(
                    updatedProject = updated,
                    responseJson = buildJsonObject {
                        put("duckDb", duckDb.toDouble())
                        put("duckedMusicClips", duckedClips)
                    },
                    pill = ToolExecutionPill(
                        id = nextPillId(),
                        toolName = toolName,
                        label = "Ducked BGM ${duckDb.toInt()}dB ($duckedClips clips)",
                        didMutate = duckedClips > 0
                    ),
                    didMutate = duckedClips > 0
                )
            }

            "create_timeline_snapshot" -> {
                val label = args.stringArg("label", "AI Checkpoint")
                val rec = snapshotManager.createSnapshot(currentProject, label)
                ToolExecutionResult(
                    updatedProject = currentProject,
                    responseJson = buildJsonObject {
                        put("snapshotId", rec.id)
                        put("label", rec.label)
                    },
                    pill = ToolExecutionPill(
                        id = nextPillId(),
                        toolName = toolName,
                        label = "Saved checkpoint '${rec.label}'",
                        didMutate = false
                    ),
                    didMutate = false
                )
            }

            "rollback_to_snapshot" -> {
                val snapId = args.stringArg("snapshotId", "")
                val restored = snapshotManager.restoreSnapshot(snapId.ifBlank { null })
                val nextProject = restored?.project ?: currentProject
                ToolExecutionResult(
                    updatedProject = nextProject,
                    responseJson = buildJsonObject {
                        put("restored", restored != null)
                        put("snapshotId", restored?.id.orEmpty())
                    },
                    pill = ToolExecutionPill(
                        id = nextPillId(),
                        toolName = toolName,
                        label = if (restored != null) "Reverted to '${restored.label}'" else "No checkpoint to revert",
                        didMutate = restored != null
                    ),
                    didMutate = restored != null
                )
            }

            "save_style_preference" -> {
                val pref = args.stringArg("preference", "")
                val isAvoid = args.booleanArg("isAvoidance", false)
                val updatedMem = styleMemoryStore.recordPreference(pref, isAvoid)
                ToolExecutionResult(
                    updatedProject = currentProject,
                    responseJson = buildJsonObject {
                        put("saved", pref.isNotBlank())
                        put("totalPreferences", updatedMem.preferences.size)
                        put("totalBanned", updatedMem.bannedChoices.size)
                    },
                    pill = ToolExecutionPill(
                        id = nextPillId(),
                        toolName = toolName,
                        label = if (isAvoid) "Avoidance saved" else "Style preference saved",
                        didMutate = false
                    ),
                    didMutate = false
                )
            }

            else -> {
                ToolExecutionResult(
                    updatedProject = currentProject,
                    responseJson = buildJsonObject { put("error", "Unknown tool: $toolName") },
                    pill = ToolExecutionPill(
                        id = nextPillId(),
                        toolName = toolName,
                        label = "Unknown tool $toolName",
                        didMutate = false
                    ),
                    didMutate = false
                )
            }
        }
    }

    private fun Map<String, JsonElement>.stringArg(key: String, default: String): String =
        this[key]?.let { el -> (el as? JsonPrimitive)?.contentOrNull } ?: default

    private fun Map<String, JsonElement>.longArg(key: String, default: Long): Long =
        this[key]?.let { el -> (el as? JsonPrimitive)?.longOrNull ?: (el as? JsonPrimitive)?.doubleOrNull?.toLong() } ?: default

    private fun Map<String, JsonElement>.doubleArg(key: String, default: Double): Double =
        this[key]?.let { el -> (el as? JsonPrimitive)?.doubleOrNull } ?: default

    private fun Map<String, JsonElement>.booleanArg(key: String, default: Boolean): Boolean =
        this[key]?.let { el -> (el as? JsonPrimitive)?.booleanOrNull } ?: default

    private fun formatSec(timeUs: Long): String {
        val sec = timeUs.coerceAtLeast(0L) / 1_000_000.0
        return String.format("%.1fs", sec)
    }

    private fun nextPillId(): String = "pill_${UUID.randomUUID().toString().take(8)}"
}

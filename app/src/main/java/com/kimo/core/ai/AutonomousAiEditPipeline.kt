package com.kimo.core.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Log
import com.kimo.core.assets.AssetLibraryRepository
import com.kimo.core.assets.AssetStyleCustomization
import com.kimo.core.assets.BuiltInAssetsCatalog
import com.kimo.core.assets.GiphyMediaClient
import com.kimo.core.assets.OpenSourceAnimatedStickerClient
import com.kimo.core.assets.StudioAssetItem
import com.kimo.core.audio.AudioDuckingEnvelopeEngine
import com.kimo.core.audio.AudioExtractionManager
import com.kimo.core.audio.MusicMoodFilter
import com.kimo.core.audio.OpenSourceMusicRepository
import com.kimo.core.audio.OpenSourceSfxClient
import com.kimo.core.audio.SoundCategory
import com.kimo.core.audio.SoundLibraryCatalog
import com.kimo.core.audio.SoundLibraryItem
import com.kimo.core.audio.StudioSilenceTrimEngine
import com.kimo.core.color.ColorGradingEngine
import com.kimo.core.media.OpenSourceStockVideoClient
import com.kimo.core.model.AudioEnhancementSpec
import com.kimo.core.model.ClipTransitionSpec
import com.kimo.core.model.DepthRevealAnimation
import com.kimo.core.model.DepthTypographySpec
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.EditorTrack
import com.kimo.core.model.EffectSpec
import com.kimo.core.model.Keyframe
import com.kimo.core.model.KeyframeProperty
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import com.kimo.core.model.NoiseCleanPreset
import com.kimo.core.model.SpeedRampPoint
import com.kimo.core.subtitles.SubtitleTemplatePreset
import com.kimo.core.model.TextOverlayMotion
import com.kimo.core.model.TextOverlayStyleSpec
import com.kimo.core.model.TrackType
import com.kimo.core.model.TransformSpec
import com.kimo.core.motion.MotionPresetEngine
import com.kimo.core.motion.MotionPresetId
import com.kimo.core.motion.VisualEffectPresetId
import com.kimo.core.subtitles.SubtitleStyleEngine
import com.kimo.core.timeline.TimelineEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.UUID
import kotlin.math.abs

private const val PIPELINE_TAG = "AutonomousAiPipeline"

data class ResolvedMusicAsset(
    val title: String,
    val localFile: File,
    val durationMs: Long,
    val volume: Float
)

data class ResolvedSfxAsset(
    val cue: AiSfxCue,
    val item: SoundLibraryItem
)

data class ResolvedBrollAsset(
    val cue: AiBrollCue,
    val asset: MediaAsset
)

data class ResolvedGifStickerAsset(
    val cue: AiGifStickerCue,
    val item: StudioAssetItem,
    val fromGiphy: Boolean
)

data class ResolvedAutonomousAssets(
    val music: ResolvedMusicAsset? = null,
    val sfx: List<ResolvedSfxAsset> = emptyList(),
    val broll: List<ResolvedBrollAsset> = emptyList(),
    val gifStickers: List<ResolvedGifStickerAsset> = emptyList()
)

sealed interface AutonomousAiPipelineOutcome {
    data class Success(
        val updatedProject: EditorProject,
        val report: AutonomousAiEditReport
    ) : AutonomousAiPipelineOutcome

    data class Failure(
        val message: String,
        val isOffline: Boolean = false
    ) : AutonomousAiPipelineOutcome
}

/**
 * End-to-end Autonomous AI Video Editor Orchestrator.
 *
 * Stages:
 * 1. Context, Motion, Silence & Speech Analysis (on-device frames, optical motion delta, face-safe anchors, beats)
 * 2. Gemini Multimodal Blueprint Generation (`KimoGeminiGateway.planAutonomousVideoEdit`)
 * 3. Parallel Free + Optional GIPHY Asset Resolution (Music, SFX, Stock B-Roll, GIPHY / Noto / Wikimedia GIFs)
 * 4. Atomic Non-Destructive Timeline Assembly (Auto-Cut, Unified Color + Camera GPU FX, Motion, Punch-Ins,
 *    Behind-Subject Cutout Typography, Callouts, B-Roll, Stickers, SFX, Music + Speech Auto-Ducking, Captions)
 */
class AutonomousAiEditPipeline(
    private val context: Context,
    private val geminiGateway: KimoGeminiGateway,
    private val localMediaAnalyzer: LocalMediaAnalyzer,
    private val musicRepository: OpenSourceMusicRepository,
    private val videoInspectorEngine: com.kimo.ai.inspector.VideoInspectorEngine? = null
) {

    suspend fun executeFullPipeline(
        project: EditorProject,
        options: AiAutoEditOptions,
        waveformsByKey: Map<String, List<Float>>,
        onEnsureCaptions: (suspend (EditorProject) -> EditorProject)? = null,
        onStageUpdate: (String) -> Unit = {}
    ): AutonomousAiPipelineOutcome = withContext(Dispatchers.Default) {
        val visualTrack = project.tracks.firstOrNull { it.type.isVisualTrack && it.clips.isNotEmpty() }
            ?: return@withContext AutonomousAiPipelineOutcome.Failure(
                "Add at least one video or photo clip before running AI Auto-Edit."
            )

        var workingProject = project
        var generatedCaptionsCount = 0

        // Stage 1A: Optional Auto-Captions (bounded to <= 12s so ASR never stalls Step 1)
        if (options.autoCaptions && workingProject.subtitles.isEmpty() && onEnsureCaptions != null) {
            onStageUpdate("1/4 Transcribing speech locally…")
            val captioned = withTimeoutOrNull(12_000L) {
                runCatching { onEnsureCaptions(workingProject) }.getOrNull()
            }
            if (captioned != null && captioned.subtitles.isNotEmpty()) {
                generatedCaptionsCount = captioned.subtitles.size
                workingProject = captioned
            }
        }

        // Stage 1B: Fast Local Video, Motion, Silence & Beat Analysis (bounded to <= 6.5s)
        onStageUpdate("1/4 Analyzing frames & beats locally…")
        val manifest = videoInspectorEngine?.let { inspector ->
            withTimeoutOrNull(6_500L) {
                runCatching {
                    inspector.inspectProject(
                        project = workingProject,
                        waveformsByKey = waveformsByKey
                    )
                }.getOrNull()
            }
        }
        // Reuse contact sheet thumbnail when available instead of decoding the entire video a second time
        val contactSheetBmp: Bitmap? = withContext(Dispatchers.IO) {
            manifest?.contactSheetPath
                ?.let { File(it) }
                ?.takeIf { it.exists() && it.length() > 128L }
                ?.let { file -> runCatching { android.graphics.BitmapFactory.decodeFile(file.absolutePath) }.getOrNull() }
        }
        val sampledFrames: List<Pair<Long, Bitmap>> = if (contactSheetBmp != null) {
            listOf(0L to contactSheetBmp)
        } else {
            withTimeoutOrNull(4_000L) {
                withContext(Dispatchers.IO) {
                    extractContextKeyframes(workingProject, maxFrames = 3)
                }
            }.orEmpty()
        }
        val digest = try {
            if (manifest != null) {
                videoInspectorEngine.toVideoContextDigest(workingProject, manifest)
            } else {
                buildVideoContextDigest(
                    project = workingProject,
                    visualTrack = visualTrack,
                    sampledFrames = sampledFrames,
                    waveformsByKey = waveformsByKey
                )
            }
        } catch (e: Exception) {
            Log.w(PIPELINE_TAG, "Context analysis fallback used: ${e.localizedMessage}")
            VideoContextDigest(
                durationSec = (workingProject.durationUs.coerceAtLeast(3_000_000L)) / 1_000_000.0,
                clipCount = visualTrack.clips.size,
                avgMotionIntensity = 0.25f,
                avgLuminance = 0.5f,
                safeOverlayAnchorX = 0.78f,
                safeOverlayAnchorY = 0.22f,
                silenceGapCount = 0,
                silenceDurationSec = 0.0,
                beatTimesSec = emptyList(),
                motionSegments = emptyList(),
                transcriptExcerpt = workingProject.subtitles.take(10).joinToString(" ") { it.originalText }
            )
        }

        // Stage 2: Compact Low-Token AI Planning (Cloud Gemini with seamless local-first fallback)
        onStageUpdate("2/4 Planning edit (low-token summary)…")
        val availablePresetIds = ColorGradingEngine.builtInPresets.map { it.id }
        val gatewayOutcome = try {
            geminiGateway.planAutonomousVideoEdit(
                projectName = workingProject.name,
                options = options,
                digest = digest,
                previewFrames = sampledFrames.take(2).map { it.second },
                availableColorPresetIds = availablePresetIds,
                onStatusUpdate = { status -> onStageUpdate("2/4 $status") }
            )
        } finally {
            sampledFrames.forEach { (_, bmp) -> if (!bmp.isRecycled) bmp.recycle() }
        }

        val (blueprint, modelUsed) = when (gatewayOutcome) {
            is GeminiGatewayOutcome.Success -> gatewayOutcome.data to gatewayOutcome.modelUsed
            is GeminiGatewayOutcome.Unavailable -> {
                Log.i(PIPELINE_TAG, "Using local-first AI director (${gatewayOutcome.reason})")
                onStageUpdate("2/4 Using fast on-device edit planner…")
                buildLocalAutonomousBlueprint(
                    project = workingProject,
                    options = options,
                    digest = digest,
                    availablePresetIds = availablePresetIds
                ) to "local_on_device"
            }
        }

        // Stage 3: Parallel Free + Optional GIPHY Asset Resolution
        onStageUpdate("3/4 Adding music, SFX, B-roll & accents…")
        val resolvedAssets = resolveAssetsForBlueprint(
            project = workingProject,
            blueprint = blueprint,
            options = options
        )

        // Stage 4: Atomic Non-Destructive Timeline Assembly
        onStageUpdate("4/4 Applying cuts, grade & motion locally…")
        val (assembledProject, report) = applyBlueprintToProject(
            context = context,
            project = workingProject,
            blueprint = blueprint,
            options = options,
            digest = digest,
            resolvedAssets = resolvedAssets,
            waveformsByKey = waveformsByKey,
            modelUsed = modelUsed,
            captionsGeneratedCount = generatedCaptionsCount
        )

        AutonomousAiPipelineOutcome.Success(
            updatedProject = assembledProject,
            report = report
        )
    }

    internal fun buildLocalAutonomousBlueprint(
        project: EditorProject,
        options: AiAutoEditOptions,
        digest: VideoContextDigest,
        availablePresetIds: List<String>
    ): AutonomousAiEditBlueprint {
        val dur = digest.durationSec.coerceAtLeast(3.0)
        val firstBeat = digest.beatTimesSec.firstOrNull { it in 0.4..(dur - 0.8) } ?: (dur * 0.25).coerceIn(0.6, 2.5)
        val secondBeat = digest.beatTimesSec.firstOrNull { it > firstBeat + 1.2 && it < dur - 0.8 }
            ?: (dur * 0.62).coerceIn(firstBeat + 1.0, (dur - 0.8).coerceAtLeast(firstBeat + 1.0))

        val (colorId, fx, motion, transition, ramp, musicMood, captionId) = when (options.vibe) {
            AiAutoEditVibe.VIRAL_REEL -> LocalVibeRecipe("cinema_teal_orange", "NONE", MotionPresetId.KEN_BURNS.name, "WHIP_PAN", "PULSE_DROP", "UPBEAT", "hormozi")
            AiAutoEditVibe.CINEMATIC_VLOG -> LocalVibeRecipe("film_fuji_pastel", VisualEffectPresetId.FILM_HALATION.name, MotionPresetId.KEN_BURNS.name, "CROSS_DISSOLVE", "SMOOTH_SURGE", "LOFI", "minimal_cinema")
            AiAutoEditVibe.CLEAN_EXPLAINER -> LocalVibeRecipe("clean_natural", "NONE", MotionPresetId.NONE.name, "CROSS_DISSOLVE", "NONE", "ACOUSTIC", "clean_box")
            AiAutoEditVibe.HIGH_ENERGY_MONTAGE -> LocalVibeRecipe("moody_contrast", "NONE", MotionPresetId.KEN_BURNS.name, "ZOOM_BURST", "PULSE_DROP", "UPBEAT", "neon_pop")
            AiAutoEditVibe.PODCAST_CLIP -> LocalVibeRecipe("warm_studio", "NONE", MotionPresetId.NONE.name, "CROSS_DISSOLVE", "NONE", "AMBIENT", "clean_box")
            AiAutoEditVibe.RETRO_FILM -> LocalVibeRecipe("film_kodak_gold", VisualEffectPresetId.FILM_HALATION.name, MotionPresetId.KEN_BURNS.name, "FLASH_CUT", "HERO_SLOWMO", "LOFI", "editorial_serif")
        }
        val resolvedColor = availablePresetIds.firstOrNull { it.equals(colorId, ignoreCase = true) }
            ?: availablePresetIds.firstOrNull()
            ?: "natural"
        val hookWord = project.subtitles.firstOrNull()?.originalText
            ?.split(Regex("\\s+"))
            ?.firstOrNull { it.length in 3..10 }
            ?.uppercase()
            ?: project.name.split(Regex("\\s+")).firstOrNull()?.take(10)?.uppercase()?.ifBlank { "WATCH THIS" }
            ?: "WATCH THIS"

        val punchIns = if (options.autoMotionAndCuts && dur >= 3.2) {
            listOfNotNull(
                AiPunchInCue(timeSec = firstBeat, durationSec = 1.5, zoomScale = 1.14),
                if (secondBeat < dur - 1.2) AiPunchInCue(timeSec = secondBeat, durationSec = 1.4, zoomScale = 1.12) else null
            )
        } else emptyList()

        val sfxCues = if (options.autoSfx) {
            listOf(
                AiSfxCue(timeSec = 0.25, soundQuery = "whoosh", category = "WHOOSHES", volume = 0.65),
                AiSfxCue(timeSec = firstBeat, soundQuery = "hit", category = "IMPACTS", volume = 0.55)
            )
        } else emptyList()

        return AutonomousAiEditBlueprint(
            summary = "Smart on-device ${options.vibe.label} edit applied locally using detected motion, safe zones, and beats.",
            detectedTopic = project.name.take(24).ifBlank { "Creator Reel" },
            detectedMood = options.vibe.label,
            colorPresetId = resolvedColor,
            colorIntensity = 0.72,
            cameraGpuFx = fx,
            cameraGpuFxIntensity = 0.42,
            motionPreset = if (digest.avgMotionIntensity > 0.55f) MotionPresetId.NONE.name else motion,
            transitionType = transition,
            speedRampStyle = ramp,
            enableVoiceDenoise = true,
            captionStyleId = captionId,
            musicMood = musicMood,
            musicSearchQuery = musicMood.lowercase(),
            musicVolume = 0.26,
            applyDepthTypography = options.autoTitles,
            depthTypography = DepthTypographySuggestion(
                headline = hookWord,
                kicker = options.vibe.label.uppercase(),
                fontId = "anton",
                revealStyle = "RISE_BEHIND"
            ),
            punchIns = punchIns,
            brollCues = emptyList(),
            gifStickerCues = if (options.autoGifsAndStickers && dur >= 4.0) {
                listOf(
                    AiGifStickerCue(
                        timeSec = firstBeat,
                        durationSec = 1.6,
                        searchQuery = "sparkles",
                        preferSticker = true,
                        anchorX = digest.safeOverlayAnchorX.toDouble(),
                        anchorY = digest.safeOverlayAnchorY.toDouble()
                    )
                )
            } else emptyList(),
            sfxCues = sfxCues,
            textCallouts = if (options.autoTitles && dur >= 5.0) {
                listOf(AiTextCalloutCue(timeSec = secondBeat, durationSec = 1.6, text = "KEY TAKEAWAY"))
            } else emptyList()
        )
    }

    private data class LocalVibeRecipe(
        val colorPresetId: String,
        val fx: String,
        val motion: String,
        val transition: String,
        val ramp: String,
        val musicMood: String,
        val captionId: String
    )

    internal suspend fun buildVideoContextDigest(
        project: EditorProject,
        visualTrack: EditorTrack,
        sampledFrames: List<Pair<Long, Bitmap>>,
        waveformsByKey: Map<String, List<Float>>
    ): VideoContextDigest {
        val totalDurUs = project.durationUs.coerceAtLeast(3_000_000L)
        val totalDurSec = totalDurUs / 1_000_000.0
        val assetMap = project.assets.associateBy { it.id }

        // Subject & face saliency via LocalMediaAnalyzer (uses cached Room result if already analyzed)
        val primaryAsset = visualTrack.clips.firstOrNull()?.let { assetMap[it.assetId] }
        val localAnalysis = primaryAsset?.let { asset ->
            runCatching { localMediaAnalyzer.analyzeAsset(asset, mirageInstalled = false, forceRefresh = false) }.getOrNull()
        }
        val subjectCenterX = localAnalysis?.subjectBox?.centerX ?: 0.5f
        val subjectCenterY = localAnalysis?.subjectBox?.centerY ?: 0.45f

        // Compute motion intensity and luminance from consecutive sampled frames
        val motionSegments = mutableListOf<VideoMotionContextSegment>()
        var prevLumaGrid: FloatArray? = null
        var prevTimeSec = 0.0
        sampledFrames.forEachIndexed { idx, (tsUs, bmp) ->
            val lumaGrid = computeTinyLumaGrid(bmp)
            val avgLuma = lumaGrid.average().toFloat().coerceIn(0f, 1f)
            val motionDelta = if (prevLumaGrid != null) {
                var sum = 0f
                for (i in lumaGrid.indices) {
                    sum += abs(lumaGrid[i] - prevLumaGrid!![i])
                }
                (sum / lumaGrid.size * 2.4f).coerceIn(0f, 1f)
            } else {
                0.22f
            }
            val curSec = (tsUs / 1_000_000.0).coerceIn(0.0, totalDurSec)
            val endSec = if (idx < sampledFrames.lastIndex) {
                (sampledFrames[idx + 1].first / 1_000_000.0).coerceIn(curSec + 0.2, totalDurSec)
            } else {
                totalDurSec
            }
            motionSegments += VideoMotionContextSegment(
                startSec = if (idx == 0) 0.0 else prevTimeSec,
                endSec = endSec,
                motionIntensity = motionDelta,
                avgLuminance = avgLuma,
                subjectCenterX = subjectCenterX,
                subjectCenterY = subjectCenterY,
                isSceneCut = idx > 0 && motionDelta > 0.36f
            )
            prevLumaGrid = lumaGrid
            prevTimeSec = curSec
        }

        val avgMotion = if (motionSegments.isNotEmpty()) {
            motionSegments.map { it.motionIntensity }.average().toFloat()
        } else 0.25f
        val avgLuma = if (motionSegments.isNotEmpty()) {
            motionSegments.map { it.avgLuminance }.average().toFloat()
        } else 0.5f

        // Place overlays opposite the speaker's horizontal position so faces stay clean
        val safeX = if (subjectCenterX <= 0.52f) 0.78f else 0.22f
        val safeY = if (subjectCenterY >= 0.48f) 0.22f else 0.74f

        val silenceResult = StudioSilenceTrimEngine.detectSilenceGaps(
            project = project,
            waveformsByKey = waveformsByKey
        )

        val audioClip = project.tracks
            .filter { it.type == TrackType.MUSIC || it.type == TrackType.AUDIO || it.type == TrackType.VIDEO }
            .flatMap { it.clips }
            .firstOrNull { !it.audioEnhancement.muted }
        val peaks = audioClip?.let {
            waveformsByKey[it.waveformCacheKey] ?: waveformsByKey["wf_${it.assetId}"]
        }.orEmpty()
        val beatsUs = if (peaks.isNotEmpty()) {
            AudioExtractionManager.detectBeatMarkersUs(peaks, totalDurUs, sensitivity = 0.54f)
        } else {
            emptyList()
        }

        val transcript = buildString {
            if (project.subtitles.isNotEmpty()) {
                project.subtitles.take(24).forEach { cue ->
                    append(String.format("%.1fs: %s\n", cue.startUs / 1_000_000.0, cue.originalText))
                }
            }
            if (project.notes.isNotBlank()) {
                append("Notes: ${project.notes.take(240)}")
            }
        }

        return VideoContextDigest(
            durationSec = totalDurSec,
            clipCount = visualTrack.clips.size,
            avgMotionIntensity = avgMotion,
            avgLuminance = avgLuma,
            safeOverlayAnchorX = safeX,
            safeOverlayAnchorY = safeY,
            silenceGapCount = silenceResult.gapCount,
            silenceDurationSec = silenceResult.totalSavedUs / 1_000_000.0,
            beatTimesSec = beatsUs.map { it / 1_000_000.0 },
            motionSegments = motionSegments,
            transcriptExcerpt = transcript.trim()
        )
    }

    private suspend fun resolveAssetsForBlueprint(
        project: EditorProject,
        blueprint: AutonomousAiEditBlueprint,
        options: AiAutoEditOptions
    ): ResolvedAutonomousAssets = coroutineScope {
        val musicDeferred = async(Dispatchers.IO) {
            if (!options.autoMusic) return@async null
            withTimeoutOrNull(12_000L) {
                resolveMusicTrack(blueprint)
            }
        }

        val sfxDeferred = async(Dispatchers.IO) {
            if (!options.autoSfx || blueprint.sfxCues.isEmpty()) return@async emptyList()
            blueprint.sfxCues.take(5).map { cue ->
                async {
                    withTimeoutOrNull(7_000L) { resolveSfxItem(cue) }
                }
            }.awaitAll().filterNotNull()
        }

        val brollDeferred = async(Dispatchers.IO) {
            if (!options.autoBroll || blueprint.brollCues.isEmpty()) return@async emptyList()
            val usedAssetIds = project.tracks.flatMap { it.clips }.map { it.assetId }.toSet()
            val unusedLocalBroll = project.assets.filter {
                it.mediaType != MediaType.AUDIO && it.id !in usedAssetIds
            }.toMutableList()

            blueprint.brollCues.take(2).map { cue ->
                async {
                    val localMatch = unusedLocalBroll.firstOrNull()
                    if (localMatch != null) {
                        unusedLocalBroll.remove(localMatch)
                        return@async ResolvedBrollAsset(cue = cue, asset = localMatch)
                    }
                    withTimeoutOrNull(14_000L) { resolveStockBroll(cue) }
                }
            }.awaitAll().filterNotNull()
        }

        val gifDeferred = async(Dispatchers.IO) {
            if (!options.autoGifsAndStickers || blueprint.gifStickerCues.isEmpty()) return@async emptyList()
            blueprint.gifStickerCues.take(3).map { cue ->
                async {
                    withTimeoutOrNull(10_000L) { resolveGifOrSticker(cue) }
                }
            }.awaitAll().filterNotNull()
        }

        ResolvedAutonomousAssets(
            music = musicDeferred.await(),
            sfx = sfxDeferred.await(),
            broll = brollDeferred.await(),
            gifStickers = gifDeferred.await()
        )
    }

    private suspend fun resolveMusicTrack(blueprint: AutonomousAiEditBlueprint): ResolvedMusicAsset? {
        val mood = runCatching { MusicMoodFilter.valueOf(blueprint.musicMood.uppercase()) }
            .getOrDefault(MusicMoodFilter.FEATURED)
        val tracks = runCatching {
            musicRepository.searchCatalog(query = blueprint.musicSearchQuery, mood = mood)
        }.getOrDefault(emptyList())

        for (candidate in tracks.take(4)) {
            val file = musicRepository.ensureLocalFile(candidate)
            if (file != null && file.exists() && file.length() > 1024L) {
                return ResolvedMusicAsset(
                    title = candidate.title,
                    localFile = file,
                    durationMs = candidate.durationMs.coerceAtLeast(6_000L),
                    volume = blueprint.musicVolume.toFloat().coerceIn(0.16f, 0.48f)
                )
            }
        }

        // Guaranteed offline procedural music fallback
        val fallbackItem = SoundLibraryCatalog.builtInSounds.firstOrNull {
            it.category == SoundCategory.MUSIC || it.category == SoundCategory.AMBIENT
        } ?: SoundLibraryCatalog.builtInSounds.firstOrNull() ?: return null
        val ready = SoundLibraryCatalog.ensureSoundFileReady(context, fallbackItem)
        val file = ready.localPath?.let { File(it) }?.takeIf { it.exists() } ?: return null
        return ResolvedMusicAsset(
            title = ready.name,
            localFile = file,
            durationMs = ready.durationMs.coerceAtLeast(4_000L),
            volume = blueprint.musicVolume.toFloat().coerceIn(0.16f, 0.45f)
        )
    }

    private suspend fun resolveSfxItem(cue: AiSfxCue): ResolvedSfxAsset? {
        val category = runCatching { SoundCategory.valueOf(cue.category.uppercase()) }
            .getOrDefault(SoundCategory.WHOOSHES)
        val queryWords = cue.soundQuery.lowercase().split(Regex("\\s+")).filter { it.length >= 3 }

        // Prefer instant local CC0 synthesized foley for zero-stall reliability
        val builtInMatch = SoundLibraryCatalog.builtInSounds
            .filter { it.category == category || it.targetTrackType == TrackType.SFX }
            .maxByOrNull { item ->
                var score = if (item.category == category) 4 else 0
                val lower = item.name.lowercase()
                queryWords.forEach { w -> if (lower.contains(w)) score += 3 }
                score
            }

        val remoteMatch = if (builtInMatch == null) {
            runCatching {
                OpenSourceSfxClient.searchFreeFoley(context, cue.soundQuery, category).firstOrNull()
            }.getOrNull()
        } else null

        val chosen = builtInMatch ?: remoteMatch ?: SoundLibraryCatalog.builtInSounds.firstOrNull() ?: return null
        val ready = SoundLibraryCatalog.ensureSoundFileReady(context, chosen)
        return ResolvedSfxAsset(cue = cue, item = ready)
    }

    private suspend fun resolveStockBroll(cue: AiBrollCue): ResolvedBrollAsset? {
        val matches = runCatching {
            OpenSourceStockVideoClient.searchStockVideos(context, cue.searchQuery)
        }.getOrDefault(emptyList())
        val top = matches.firstOrNull() ?: return null
        val downloaded = OpenSourceStockVideoClient.downloadStockVideo(context, top) ?: return null
        val durationUs = (top.durationSec.coerceIn(3, 30) * 1_000_000L)
        val asset = MediaAsset(
            id = "ai_broll_${UUID.randomUUID().toString().take(8)}",
            uri = Uri.fromFile(downloaded).toString(),
            localPath = downloaded.absolutePath,
            displayName = top.title.ifBlank { cue.searchQuery },
            mediaType = MediaType.VIDEO,
            durationUs = durationUs,
            width = top.width,
            height = top.height
        )
        return ResolvedBrollAsset(cue = cue, asset = asset)
    }

    private suspend fun resolveGifOrSticker(cue: AiGifStickerCue): ResolvedGifStickerAsset? {
        if (GiphyMediaClient.isConfigured()) {
            val giphyResults = if (cue.preferSticker) {
                GiphyMediaClient.searchStickers(context, cue.searchQuery, limit = 4)
            } else {
                GiphyMediaClient.searchGifs(context, cue.searchQuery, limit = 4)
            }
            val picked = giphyResults.firstOrNull()
            if (picked != null) {
                val cached = OpenSourceAnimatedStickerClient.ensureLocalAnimatedFile(context, picked)
                if (cached != null && cached.exists()) {
                    return ResolvedGifStickerAsset(cue = cue, item = picked, fromGiphy = true)
                }
            }
        }

        // 100% Free Open-Source Fallback: Noto Animated Emoji + Wikimedia GIFs + Built-In Vector Pack
        val notoMatch = OpenSourceAnimatedStickerClient.searchAnimatedStickers(
            context = context,
            query = cue.searchQuery,
            limit = 6
        ).firstOrNull()
        if (notoMatch != null) {
            return ResolvedGifStickerAsset(cue = cue, item = notoMatch, fromGiphy = false)
        }

        val wikiMatch = if (!cue.preferSticker) {
            OpenSourceAnimatedStickerClient.searchWikimediaGifs(context, cue.searchQuery, limit = 4).firstOrNull()
        } else null
        if (wikiMatch != null) {
            return ResolvedGifStickerAsset(cue = cue, item = wikiMatch, fromGiphy = false)
        }

        val fallback = OpenSourceAnimatedStickerClient.curatedSeedAnimatedItems().firstOrNull()
            ?: BuiltInAssetsCatalog.items.firstOrNull()
            ?: return null
        return ResolvedGifStickerAsset(cue = cue, item = fallback, fromGiphy = false)
    }

    private fun extractContextKeyframes(
        project: EditorProject,
        maxFrames: Int
    ): List<Pair<Long, Bitmap>> {
        val visualTrack = project.tracks.firstOrNull { it.type.isVisualTrack && it.clips.isNotEmpty() }
            ?: return emptyList()
        val assetMap = project.assets.associateBy { it.id }
        val results = mutableListOf<Pair<Long, Bitmap>>()
        val totalDurUs = project.durationUs.coerceAtLeast(1_000_000L)
        val count = maxFrames.coerceIn(1, 4)

        for (i in 0 until count) {
            val targetTimelineUs = ((i + 0.5) / count * totalDurUs).toLong()
            val clip = visualTrack.clips.firstOrNull { c ->
                val end = c.timelineStartUs + TimelineEngine.clipDurationUs(c)
                targetTimelineUs in c.timelineStartUs..end
            } ?: visualTrack.clips.firstOrNull() ?: continue
            val asset = assetMap[clip.assetId] ?: continue
            val sourceUs = clip.sourceStartUs + ((targetTimelineUs - clip.timelineStartUs).coerceAtLeast(0L) * clip.speed).toLong()
            val bmp = decodeScaledFrame(asset, sourceUs) ?: continue
            results += targetTimelineUs to bmp
        }
        return results
    }

    private fun decodeScaledFrame(asset: MediaAsset, timeUs: Long): Bitmap? {
        if (asset.mediaType == MediaType.IMAGE) {
            val path = asset.localPath ?: return null
            val raw = runCatching { android.graphics.BitmapFactory.decodeFile(path) }.getOrNull() ?: return null
            return scaleDown(raw, maxEdge = 384)
        }
        val retriever = MediaMetadataRetriever()
        return try {
            val path = asset.localPath
            if (!path.isNullOrBlank() && File(path).exists()) {
                retriever.setDataSource(path)
            } else {
                retriever.setDataSource(context, Uri.parse(asset.uri))
            }
            val frame = retriever.getFrameAtTime(timeUs.coerceAtLeast(0L), MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: return null
            scaleDown(frame, maxEdge = 384)
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun scaleDown(src: Bitmap, maxEdge: Int): Bitmap {
        val w = src.width.coerceAtLeast(1)
        val h = src.height.coerceAtLeast(1)
        if (w <= maxEdge && h <= maxEdge) return src
        val ratio = maxEdge.toFloat() / maxOf(w, h).toFloat()
        val dstW = (w * ratio).toInt().coerceAtLeast(32)
        val dstH = (h * ratio).toInt().coerceAtLeast(32)
        val scaled = Bitmap.createScaledBitmap(src, dstW, dstH, true)
        if (scaled != src && !src.isRecycled) src.recycle()
        return scaled
    }

    private fun computeTinyLumaGrid(bmp: Bitmap): FloatArray {
        val gridSize = 8
        val out = FloatArray(gridSize * gridSize)
        val w = bmp.width.coerceAtLeast(1)
        val h = bmp.height.coerceAtLeast(1)
        var idx = 0
        for (gy in 0 until gridSize) {
            val y = ((gy + 0.5f) / gridSize * h).toInt().coerceIn(0, h - 1)
            for (gx in 0 until gridSize) {
                val x = ((gx + 0.5f) / gridSize * w).toInt().coerceIn(0, w - 1)
                val px = bmp.getPixel(x, y)
                val luma = (0.299f * Color.red(px) + 0.587f * Color.green(px) + 0.114f * Color.blue(px)) / 255f
                out[idx++] = luma
            }
        }
        return out
    }

    companion object {

        /**
         * Pure atomic timeline assembler: transforms [project] using [blueprint] and [resolvedAssets]
         * in a single non-destructive snapshot so one Undo reverts every AI edit cleanly.
         */
        suspend fun applyBlueprintToProject(
            context: Context,
            project: EditorProject,
            blueprint: AutonomousAiEditBlueprint,
            options: AiAutoEditOptions,
            digest: VideoContextDigest,
            resolvedAssets: ResolvedAutonomousAssets,
            waveformsByKey: Map<String, List<Float>> = emptyMap(),
            modelUsed: String = PRIMARY_GEMINI_MODEL,
            captionsGeneratedCount: Int = 0
        ): Pair<EditorProject, AutonomousAiEditReport> {
            var updated = project
            var silenceCutsTrimmed = 0

            // 1. Auto-Cut Silence & Dead Air
            if (options.autoCutSilence) {
                val silenceResult = StudioSilenceTrimEngine.detectSilenceGaps(
                    project = updated,
                    waveformsByKey = waveformsByKey,
                    thresholdNorm = 0.13f,
                    minSilenceMs = 520L
                )
                if (silenceResult.gaps.isNotEmpty() && silenceResult.totalSavedUs < updated.durationUs / 2L) {
                    updated = StudioSilenceTrimEngine.removeIntervalsRipple(updated, silenceResult.gaps)
                    silenceCutsTrimmed = silenceResult.gapCount
                }
            }

            val totalDurUs = updated.durationUs.coerceAtLeast(3_000_000L)
            val primaryVisualTrack = updated.tracks.firstOrNull { it.type.isVisualTrack && it.clips.isNotEmpty() }

            // 2. Unified Color Grading (Camera + Editor catalog) & Shared Camera GPU FX
            var appliedColorName: String? = null
            var appliedCameraFxName: String? = null
            if (options.autoColorAndFx && primaryVisualTrack != null) {
                val chosenPreset = ColorGradingEngine.builtInPresets.firstOrNull {
                    it.id.equals(blueprint.colorPresetId, ignoreCase = true)
                } ?: ColorGradingEngine.builtInPresets.firstOrNull()

                val intensity = blueprint.colorIntensity.toFloat().coerceIn(0.45f, 0.95f)
                val scaledGrade = chosenPreset?.let {
                    appliedColorName = it.name
                    ColorGradingEngine.interpolateWithIntensity(it.grade, intensity)
                        .copy(enabled = true, presetId = it.id, intensity = intensity)
                }

                val gpuFxPreset = runCatching {
                    if (blueprint.cameraGpuFx.equals("NONE", ignoreCase = true)) null
                    else VisualEffectPresetId.valueOf(blueprint.cameraGpuFx.uppercase())
                }.getOrNull()
                if (gpuFxPreset != null) {
                    appliedCameraFxName = gpuFxPreset.label
                }
                val fxIntensity = blueprint.cameraGpuFxIntensity.toFloat().coerceIn(0.25f, 0.80f)

                updated = updated.copy(
                    tracks = updated.tracks.map { track ->
                        if (track.id != primaryVisualTrack.id) track
                        else track.copy(
                            clips = track.clips.map { clip ->
                                val nextEffects = if (gpuFxPreset != null) {
                                    val filtered = clip.effects.filterNot { it.effectType == gpuFxPreset.effectType }
                                    filtered + EffectSpec(
                                        id = "ai_fx_${UUID.randomUUID().toString().take(6)}",
                                        effectType = gpuFxPreset.effectType,
                                        intensity = fxIntensity,
                                        enabled = true
                                    )
                                } else clip.effects
                                clip.copy(
                                    colorGrade = scaledGrade ?: clip.colorGrade,
                                    effects = nextEffects
                                )
                            }
                        )
                    }
                )
            }

            // 3. Motion Presets, Beat-Synced Transitions, Speed Ramps & Zoom Punch-Ins
            var punchInsAdded = 0
            if (options.autoMotionAndCuts && primaryVisualTrack != null) {
                val motionId = runCatching {
                    MotionPresetId.valueOf(blueprint.motionPreset.uppercase())
                }.getOrDefault(MotionPresetId.KEN_BURNS)

                val rampPoints = when (blueprint.speedRampStyle.uppercase()) {
                    "PULSE_DROP" -> listOf(
                        SpeedRampPoint(0f, 1.0f),
                        SpeedRampPoint(0.28f, 1.42f),
                        SpeedRampPoint(0.48f, 0.74f),
                        SpeedRampPoint(0.76f, 1.24f),
                        SpeedRampPoint(1f, 1.0f)
                    )
                    "SMOOTH_SURGE" -> listOf(
                        SpeedRampPoint(0f, 0.92f),
                        SpeedRampPoint(0.5f, 1.32f),
                        SpeedRampPoint(1f, 1.0f)
                    )
                    "HERO_SLOWMO" -> listOf(
                        SpeedRampPoint(0f, 1.12f),
                        SpeedRampPoint(0.35f, 0.65f),
                        SpeedRampPoint(0.72f, 0.68f),
                        SpeedRampPoint(1f, 1.08f)
                    )
                    else -> emptyList()
                }
                val transitionKey = blueprint.transitionType.lowercase()
                val beatUsList = digest.beatTimesSec.map { (it * 1_000_000.0).toLong() }

                val currentClips = updated.tracks.firstOrNull { it.id == primaryVisualTrack.id }?.clips.orEmpty()
                currentClips.firstOrNull()?.let { firstClip ->
                    updated = MotionPresetEngine.applyMotionPresetToClip(
                        project = updated,
                        trackId = primaryVisualTrack.id,
                        clipId = firstClip.id,
                        presetId = motionId
                    )
                }

                updated = updated.copy(
                    tracks = updated.tracks.map { track ->
                        if (track.id != primaryVisualTrack.id) track
                        else track.copy(
                            clips = track.clips.mapIndexed { idx, clip ->
                                clip.copy(
                                    inTransition = if (idx > 0) {
                                        ClipTransitionSpec(type = transitionKey, durationMs = 280L)
                                    } else clip.inTransition,
                                    beatMarkersUs = if (beatUsList.isNotEmpty()) beatUsList.take(16) else clip.beatMarkersUs,
                                    speedRampPresetName = if (idx == 0 && rampPoints.isNotEmpty()) blueprint.speedRampStyle else clip.speedRampPresetName,
                                    speedRampPoints = if (idx == 0 && rampPoints.isNotEmpty()) rampPoints else clip.speedRampPoints
                                )
                            }
                        )
                    }
                )

                // Inject subtle zoom punch-ins
                blueprint.punchIns.take(4).forEach { punch ->
                    val startUs = (punch.timeSec.coerceAtLeast(0.25) * 1_000_000.0).toLong()
                        .coerceAtMost((totalDurUs - 700_000L).coerceAtLeast(0L))
                    val durUs = (punch.durationSec.coerceIn(0.9, 2.6) * 1_000_000.0).toLong()
                    val trackNow = updated.tracks.firstOrNull { it.id == primaryVisualTrack.id }
                    val targetClip = trackNow?.clips?.firstOrNull { c ->
                        val end = c.timelineStartUs + TimelineEngine.clipDurationUs(c)
                        startUs in c.timelineStartUs..end
                    } ?: trackNow?.clips?.firstOrNull()

                    if (targetClip != null) {
                        val localStart = (startUs - targetClip.timelineStartUs).coerceAtLeast(0L)
                        val clipDur = TimelineEngine.clipDurationUs(targetClip)
                        val rampIn = (localStart + 200_000L).coerceAtMost(clipDur)
                        val rampOut = (localStart + durUs).coerceAtMost(clipDur)
                        val zoom = punch.zoomScale.toFloat().coerceIn(1.08f, 1.24f)
                        val prefix = "ai_auto_punch_${UUID.randomUUID().toString().take(6)}"
                        val kfs = listOf(
                            Keyframe("${prefix}_sx0", localStart, KeyframeProperty.SCALE_X, 1.0f),
                            Keyframe("${prefix}_sy0", localStart, KeyframeProperty.SCALE_Y, 1.0f),
                            Keyframe("${prefix}_sx1", rampIn, KeyframeProperty.SCALE_X, zoom),
                            Keyframe("${prefix}_sy1", rampIn, KeyframeProperty.SCALE_Y, zoom),
                            Keyframe("${prefix}_sx2", rampOut, KeyframeProperty.SCALE_X, 1.0f),
                            Keyframe("${prefix}_sy2", rampOut, KeyframeProperty.SCALE_Y, 1.0f)
                        )
                        updated = updated.copy(
                            tracks = updated.tracks.map { t ->
                                if (t.id != primaryVisualTrack.id) t
                                else t.copy(
                                    clips = t.clips.map { c ->
                                        if (c.id != targetClip.id) c
                                        else c.copy(keyframes = (c.keyframes + kfs).sortedBy { it.timeOffsetUs })
                                    }
                                )
                            }
                        )
                        punchInsAdded++
                    }
                }
            }

            // 4. Voice Denoise + Styled Captions
            if (blueprint.enableVoiceDenoise) {
                updated = updated.copy(
                    tracks = updated.tracks.map { track ->
                        if (track.type == TrackType.VIDEO || track.type == TrackType.AUDIO || track.type == TrackType.VOICEOVER) {
                            track.copy(
                                clips = track.clips.map { clip ->
                                    clip.copy(
                                        audioEnhancement = clip.audioEnhancement.copy(
                                            noiseCleanEnabled = true,
                                            preset = NoiseCleanPreset.STUDIO_SPEECH
                                        )
                                    )
                                }
                            )
                        } else track
                    }
                )
            }
            if (options.autoCaptions) {
                val subPreset = SubtitleTemplatePreset.entries.firstOrNull {
                    it.id.equals(blueprint.captionStyleId, ignoreCase = true)
                } ?: SubtitleTemplatePreset.HORMOZI
                updated = updated.copy(
                    subtitleStyle = SubtitleStyleEngine.presetSpec(subPreset, updated.brandKit)
                )
            }

            // 5. Behind-Subject Cutout Headline + Editorial Text Callouts
            var depthTitleApplied = false
            var calloutsAdded = 0
            if (options.autoTitles) {
                val depthSuggestion = blueprint.depthTypography
                if (blueprint.applyDepthTypography && depthSuggestion != null) {
                    val anim = runCatching {
                        DepthRevealAnimation.valueOf(depthSuggestion.revealStyle)
                    }.getOrDefault(DepthRevealAnimation.RISE_BEHIND)
                    updated = updated.copy(
                        depthTypography = DepthTypographySpec(
                            enabled = true,
                            headline = depthSuggestion.headline.trim().ifBlank { blueprint.detectedTopic }.uppercase(),
                            kicker = depthSuggestion.kicker.trim().uppercase(),
                            fontId = depthSuggestion.fontId.trim().lowercase().ifBlank { "anton" },
                            revealAnimation = anim,
                            primaryColorHex = parseHexColor(depthSuggestion.primaryColorHex, 0xFFFFFFFFL),
                            accentColorHex = parseHexColor(depthSuggestion.accentColorHex, 0xFF60A5FAL),
                            verticalBias = depthSuggestion.verticalBias.toFloat().coerceIn(0.14f, 0.72f),
                            scaleFactor = depthSuggestion.scaleFactor.toFloat().coerceIn(0.75f, 1.45f),
                            letterSpacingEm = depthSuggestion.letterSpacingEm.toFloat().coerceIn(-0.04f, 0.16f),
                            startUs = 150_000L,
                            endUs = 3_600_000L.coerceAtMost(totalDurUs)
                        )
                    )
                    depthTitleApplied = true
                }

                blueprint.textCallouts.take(3).forEach { callout ->
                    val text = callout.text.trim().take(28)
                    if (text.isNotBlank()) {
                        val startUs = (callout.timeSec.coerceAtLeast(0.3) * 1_000_000.0).toLong()
                            .coerceAtMost((totalDurUs - 800_000L).coerceAtLeast(0L))
                        val durUs = (callout.durationSec.coerceIn(1.2, 2.8) * 1_000_000.0).toLong()
                        val style = TextOverlayStyleSpec(
                            fontSizeSp = 25f,
                            textColorHex = 0xFFFFFFFFL,
                            accentColorHex = 0xFF38BDF8L,
                            backgroundColorHex = 0xCC0F172AL,
                            backgroundAlpha = 0.85f,
                            cornerRadiusDp = 12f,
                            motion = TextOverlayMotion.POP_IN
                        )
                        val (withCallout, _) = TimelineEngine.addTextOverlayClip(
                            project = updated,
                            text = text.uppercase(),
                            startUs = startUs,
                            durationUs = durUs,
                            style = style
                        )
                        updated = withCallout
                        calloutsAdded++
                    }
                }
            }

            // 6. B-Roll Video Cutaways / PiP Overlays
            var brollAdded = 0
            if (options.autoBroll) {
                resolvedAssets.broll.forEach { resolved ->
                    val startUs = (resolved.cue.timeSec.coerceAtLeast(0.4) * 1_000_000.0).toLong()
                        .coerceAtMost((totalDurUs - 1_000_000L).coerceAtLeast(0L))
                    val durUs = (resolved.cue.durationSec.coerceIn(1.4, 3.2) * 1_000_000.0).toLong()
                        .coerceAtMost(resolved.asset.durationUs ?: 3_000_000L)
                    val isPip = resolved.cue.styleMode.equals("PIP_CORNER", ignoreCase = true)
                    val brollTransform = if (isPip) {
                        TransformSpec(
                            scaleX = 0.42f,
                            scaleY = 0.42f,
                            translateX = (digest.safeOverlayAnchorX - 0.5f).coerceIn(-0.34f, 0.34f),
                            translateY = (digest.safeOverlayAnchorY - 0.5f).coerceIn(-0.34f, 0.34f)
                        )
                    } else {
                        TransformSpec(scaleX = 1.0f, scaleY = 1.0f)
                    }
                    val clip = EditorClip(
                        id = "ai_broll_clip_${UUID.randomUUID().toString().take(8)}",
                        assetId = resolved.asset.id,
                        label = "B-Roll: ${resolved.asset.displayName.take(20)}",
                        timelineStartUs = startUs,
                        sourceStartUs = 0L,
                        sourceEndUs = durUs,
                        transform = brollTransform,
                        inTransition = ClipTransitionSpec(type = "cross_dissolve", durationMs = 240L),
                        audioEnhancement = AudioEnhancementSpec(muted = true, volume = 0f)
                    )
                    val hasAsset = updated.assets.any { it.id == resolved.asset.id }
                    val nextAssets = if (hasAsset) updated.assets else updated.assets + resolved.asset
                    val existingOverlay = updated.tracks.firstOrNull { it.type == TrackType.OVERLAY && !it.locked }
                    val nextTracks = if (existingOverlay != null) {
                        updated.tracks.map { t ->
                            if (t.id == existingOverlay.id) {
                                t.copy(clips = (t.clips + clip).sortedBy { it.timelineStartUs })
                            } else t
                        }
                    } else {
                        updated.tracks + EditorTrack(
                            id = "track_ai_broll_${UUID.randomUUID().toString().take(6)}",
                            name = "AI B-Roll",
                            type = TrackType.OVERLAY,
                            clips = listOf(clip),
                            visible = true
                        )
                    }
                    updated = updated.copy(assets = nextAssets, tracks = nextTracks)
                    brollAdded++
                }
            }

            // 7. Animated GIFs & Stickers (GIPHY or Free Open-Source)
            var gifsAdded = 0
            var anyFromGiphy = false
            if (options.autoGifsAndStickers) {
                resolvedAssets.gifStickers.forEach { resolved ->
                    val startUs = (resolved.cue.timeSec.coerceAtLeast(0.3) * 1_000_000.0).toLong()
                        .coerceAtMost((totalDurUs - 900_000L).coerceAtLeast(0L))
                    val durUs = (resolved.cue.durationSec.coerceIn(1.1, 2.5) * 1_000_000.0).toLong()
                    val (withSticker, pair) = AssetLibraryRepository.attachAssetToProject(
                        context = context,
                        project = updated,
                        item = resolved.item,
                        customization = AssetStyleCustomization(opacity = 1f),
                        insertAtUs = startUs
                    )
                    val (stickerTrackId, stickerClipId) = pair
                    val tx = (resolved.cue.anchorX.toFloat().coerceIn(0.16f, 0.84f) - 0.5f)
                    val ty = (resolved.cue.anchorY.toFloat().coerceIn(0.16f, 0.80f) - 0.5f)
                    updated = withSticker.copy(
                        tracks = withSticker.tracks.map { t ->
                            if (t.id != stickerTrackId) t
                            else t.copy(
                                clips = t.clips.map { c ->
                                    if (c.id != stickerClipId) c
                                    else c.copy(
                                        sourceEndUs = c.sourceStartUs + durUs,
                                        transform = c.transform.copy(
                                            scaleX = 0.34f,
                                            scaleY = 0.34f,
                                            translateX = tx,
                                            translateY = ty
                                        )
                                    )
                                }
                            )
                        }
                    )
                    gifsAdded++
                    if (resolved.fromGiphy) anyFromGiphy = true
                }
            }

            // 8. Sound FX (SFX)
            var sfxAdded = 0
            if (options.autoSfx) {
                resolvedAssets.sfx.forEach { resolved ->
                    val startUs = (resolved.cue.timeSec.coerceAtLeast(0.1) * 1_000_000.0).toLong()
                        .coerceAtMost((totalDurUs - 400_000L).coerceAtLeast(0L))
                    val beforeClipIds = updated.tracks.flatMap { it.clips }.map { it.id }.toSet()
                    val withSfx = SoundLibraryCatalog.attachSoundToProject(
                        project = updated,
                        item = resolved.item,
                        startUs = startUs
                    )
                    val sfxVol = resolved.cue.volume.toFloat().coerceIn(0.3f, 0.85f)
                    updated = withSfx.copy(
                        tracks = withSfx.tracks.map { t ->
                            if (t.type != TrackType.SFX) t
                            else t.copy(
                                clips = t.clips.map { c ->
                                    if (c.id in beforeClipIds) c
                                    else c.copy(audioEnhancement = c.audioEnhancement.copy(volume = sfxVol))
                                }
                            )
                        }
                    )
                    sfxAdded++
                }
            }

            // 9. Background Music + Automatic Speech-Aware Audio Ducking
            var musicTrackTitle: String? = null
            var musicDucked = false
            if (options.autoMusic && resolvedAssets.music != null) {
                val music = resolvedAssets.music
                val musicDurUs = (music.durationMs * 1000L).coerceAtLeast(2_000_000L)
                    .coerceAtMost(totalDurUs)
                val musicAssetId = "ai_music_${UUID.randomUUID().toString().take(8)}"
                val musicAsset = MediaAsset(
                    id = musicAssetId,
                    uri = Uri.fromFile(music.localFile).toString(),
                    localPath = music.localFile.absolutePath,
                    displayName = music.title,
                    mediaType = MediaType.AUDIO,
                    durationUs = music.durationMs * 1000L
                )
                val baseMusicClip = EditorClip(
                    id = "ai_music_clip_${UUID.randomUUID().toString().take(8)}",
                    assetId = musicAssetId,
                    label = music.title,
                    timelineStartUs = 0L,
                    sourceStartUs = 0L,
                    sourceEndUs = musicDurUs,
                    audioEnhancement = AudioEnhancementSpec(
                        volume = music.volume,
                        fadeInUs = 450_000L,
                        fadeOutUs = 850_000L
                    )
                )
                val speechSpans = AudioDuckingEnvelopeEngine.detectSpeechIntervalsUs(
                    project = updated,
                    targetClipId = baseMusicClip.id,
                    waveformsByKey = waveformsByKey
                )
                val duckKeyframes = if (speechSpans.isNotEmpty()) {
                    musicDucked = true
                    AudioDuckingEnvelopeEngine.generateDuckingVolumeKeyframes(
                        targetClip = baseMusicClip,
                        speechIntervals = speechSpans,
                        duckDepthDb = -13f
                    )
                } else emptyList()

                val finalMusicClip = baseMusicClip.copy(keyframes = duckKeyframes)
                val existingMusicTrack = updated.tracks.firstOrNull { it.type == TrackType.MUSIC && !it.locked }
                val nextTracks = if (existingMusicTrack != null) {
                    updated.tracks.map { t ->
                        if (t.id == existingMusicTrack.id) {
                            t.copy(clips = (t.clips + finalMusicClip).sortedBy { it.timelineStartUs })
                        } else t
                    }
                } else {
                    updated.tracks + EditorTrack(
                        id = "track_ai_music_${UUID.randomUUID().toString().take(6)}",
                        name = "AI Music",
                        type = TrackType.MUSIC,
                        clips = listOf(finalMusicClip),
                        visible = true
                    )
                }
                updated = updated.copy(
                    assets = updated.assets + musicAsset,
                    tracks = nextTracks
                )
                musicTrackTitle = music.title
            }

            updated = updated.copy(updatedAt = System.currentTimeMillis())

            val report = AutonomousAiEditReport(
                summary = blueprint.summary,
                detectedTopic = blueprint.detectedTopic,
                detectedMood = blueprint.detectedMood,
                modelUsed = modelUsed,
                silenceCutsTrimmed = silenceCutsTrimmed,
                captionsGeneratedCount = captionsGeneratedCount,
                appliedColorPresetName = appliedColorName,
                appliedCameraFxName = appliedCameraFxName,
                musicTrackTitle = musicTrackTitle,
                musicDuckedUnderSpeech = musicDucked,
                sfxAddedCount = sfxAdded,
                brollAddedCount = brollAdded,
                gifStickersAddedCount = gifsAdded,
                gifSourceLabel = if (anyFromGiphy) "GIPHY" else "Open GIFs",
                punchInsAddedCount = punchInsAdded,
                textCalloutsAddedCount = calloutsAdded,
                depthTitleApplied = depthTitleApplied
            )
            return updated to report
        }

        private fun parseHexColor(hex: String, fallback: Long): Long {
            val clean = hex.trim().removePrefix("#")
            return runCatching {
                when (clean.length) {
                    6 -> (0xFF000000L or clean.toLong(16))
                    8 -> clean.toLong(16)
                    else -> fallback
                }
            }.getOrDefault(fallback)
        }
    }
}

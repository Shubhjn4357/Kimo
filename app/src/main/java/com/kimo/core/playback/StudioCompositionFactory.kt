package com.kimo.core.playback

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import com.kimo.core.audio.DeepFilterAudioProcessor
import com.kimo.core.audio.KimoSpeechAudioProcessor
import com.kimo.core.audio.StudioAudioCleanupChainFactory
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import com.kimo.core.model.TrackType
import com.kimo.core.rendering.StudioEffectBuilder
import com.kimo.core.rendering.TimedShaderEffect
import com.kimo.core.timeline.TimelineEngine
import java.io.File
import java.util.concurrent.ConcurrentHashMap

data class TimelinePlaybackSnapshot(
    val totalDurationUs: Long,
    val orderedVisualClips: List<EditorClip>,
    val activeClipIndex: Int,
    val activeClip: EditorClip?,
    val activeAsset: MediaAsset?
)

@OptIn(UnstableApi::class)
data class CompositionPreviewSpec(
    val composition: Composition,
    val usesMultipleVideoSequences: Boolean,
    val isImageOnlyVisual: Boolean = false,
    val hasAudioSequence: Boolean = false
)

object StudioCompositionFactory {
    private const val TAG = "KimoCompositionFactory"
    private val audioPresenceCache = ConcurrentHashMap<String, Boolean>()

    @OptIn(UnstableApi::class)
    fun buildBarsolShaderEffects(project: EditorProject): List<androidx.media3.common.Effect> {
        return project.barsolShaderCues
            .filter { it.enabled && it.endUs > it.startUs && it.intensity > 0.01f }
            .sortedBy { it.startUs }
            .map { cue ->
                TimedShaderEffect(
                    shaderType = cue.shaderType,
                    startUs = cue.startUs,
                    endUs = cue.endUs,
                    intensity = cue.intensity
                )
            }
    }

    fun resolveTimelineSnapshot(
        project: EditorProject,
        playheadUs: Long
    ): TimelinePlaybackSnapshot {
        val effectiveProject = TimelineEngine.flattenCompoundClipsForPlaybackAndExport(project)
        val assetMap = effectiveProject.assets.associateBy { it.id }
        val visualClips = effectiveProject.tracks
            .filter { it.type.isVisualTrack && it.visible }
            .flatMap { it.clips }
            .sortedBy { it.timelineStartUs }

        val totalDurationUs = effectiveProject.tracks
            .flatMap { it.clips }
            .maxOfOrNull { it.timelineStartUs + clipDurationUs(it) }
            ?: effectiveProject.durationUs

        val clampedPlayhead = playheadUs.coerceIn(0L, totalDurationUs.coerceAtLeast(0L))
        val activeIdx = visualClips.indexOfFirst { clip ->
            val end = clip.timelineStartUs + clipDurationUs(clip)
            clampedPlayhead in clip.timelineStartUs until end
        }.let { idx ->
            if (idx >= 0) idx else visualClips.lastIndex
        }

        val activeClip = visualClips.getOrNull(activeIdx)
        val activeAsset = activeClip?.let { assetMap[it.assetId] }

        return TimelinePlaybackSnapshot(
            totalDurationUs = totalDurationUs,
            orderedVisualClips = visualClips,
            activeClipIndex = activeIdx,
            activeClip = activeClip,
            activeAsset = activeAsset
        )
    }

    fun clipDurationUs(clip: EditorClip): Long = TimelineEngine.clipDurationUs(clip)

    @OptIn(UnstableApi::class)
    fun buildPreviewComposition(
        project: EditorProject,
        missingAssetIds: Set<String>
    ): Composition? = buildPreviewCompositionSpec(project, missingAssetIds)?.composition

    @OptIn(UnstableApi::class)
    fun buildPreviewCompositionSpec(
        project: EditorProject,
        missingAssetIds: Set<String>,
        bypassNoiseClean: Boolean = false,
        context: Context? = null
    ): CompositionPreviewSpec? {
        return buildSynchronizedComposition(
            project = project,
            missingAssetIds = missingAssetIds,
            targetWidth = null,
            targetHeight = null,
            bypassNoiseClean = bypassNoiseClean,
            context = context
        )
    }

    /**
     * Builds a synchronized multi-track Media3 Composition supporting:
     * - Primary VIDEO / IMAGE sequence (only requesting TRACK_TYPE_AUDIO when video files actually contain audio)
     * - Parallel OVERLAY / IMAGE visual sequence composited via VideoCompositorSettings
     * - Parallel AUDIO and VOICEOVER sequences (with gap alignment, ducking & DSP)
     */
    private val hdrVideoCache = ConcurrentHashMap<String, Boolean>()

    @OptIn(UnstableApi::class)
    fun buildSynchronizedComposition(
        project: EditorProject,
        missingAssetIds: Set<String>,
        targetWidth: Int?,
        targetHeight: Int?,
        compositionEffects: Effects? = null,
        bypassNoiseClean: Boolean = false,
        context: Context? = null,
        applyClipPresentation: Boolean = true,
        toneMapHdrToSdr: Boolean = true,
        skipVideoEffects: Boolean = false
    ): CompositionPreviewSpec? = runCatching {
        val effectiveProject = TimelineEngine.flattenCompoundClipsForPlaybackAndExport(project)
        val assetMap = effectiveProject.assets.associateBy { it.id }
        val fps = effectiveProject.frameRateNumerator.coerceIn(24, 60)

        val sequences = mutableListOf<EditedMediaItemSequence>()
        val visualClipSequences = mutableListOf<List<EditorClip>>()
        var hasAnyVideoClip = false
        var hasAnyImageClip = false
        var hasAnyAudioSequence = false
        var hasAnyHdrVideo = false

        val voiceoverClips = effectiveProject.tracks
            .filter { it.type == TrackType.VOICEOVER && !it.muted }
            .flatMap { it.clips }
            .filter { clip -> assetMap[clip.assetId]?.let { it.id !in missingAssetIds } == true }
            .sortedBy { it.timelineStartUs }
        val hasActiveVoiceover = voiceoverClips.isNotEmpty()

        val baseVideoTracks = effectiveProject.tracks.filter { it.type == TrackType.VIDEO && it.visible }
        val stackedOverlayTracks = com.kimo.core.timeline.TimelineEngine.sortTracksForTimelineHierarchy(
            effectiveProject.tracks.filter { it.type.isOverlayVisualTrack && it.visible }
        ).reversed()
        val allAdjustmentClips = effectiveProject.tracks
            .filter { it.type == TrackType.ADJUSTMENT && it.visible }
            .flatMap { it.clips }
            .sortedBy { it.timelineStartUs }
        val audioTracks = effectiveProject.tracks.filter {
            (it.type == TrackType.AUDIO || it.type == TrackType.MUSIC || it.type == TrackType.SFX) && !it.muted
        }
        val unmutedAudioClipsById = audioTracks
            .flatMap { it.clips }
            .associateBy { it.id }
        val inlinedLinkedAudioIds = mutableSetOf<String>()
        val linkedAudioOverrideByVideoClipId = mutableMapOf<String, EditorClip>()

        val clipPresentationW = if (applyClipPresentation && !skipVideoEffects) targetWidth else null
        val clipPresentationH = if (applyClipPresentation && !skipVideoEffects) targetHeight else null

        baseVideoTracks.forEach { track ->
            val clips = track.clips
                .filter { clip -> assetMap[clip.assetId]?.let { it.id !in missingAssetIds } == true }
                .sortedBy { it.timelineStartUs }
            if (clips.isNotEmpty()) {
                val trackHasVideo = clips.any { assetMap[it.assetId]?.mediaType == MediaType.VIDEO }
                val trackHasImage = clips.any { assetMap[it.assetId]?.mediaType == MediaType.IMAGE }
                if (trackHasVideo) hasAnyVideoClip = true
                if (trackHasImage) hasAnyImageClip = true

                // Inline synced linked audio back into the parent VIDEO EditedMediaItem whenever timing matches.
                // This avoids splitting one MP4 into two competing sequences in Media3 Transformer (which can deadlock/stall).
                clips.forEach { clip ->
                    val asset = assetMap[clip.assetId] ?: return@forEach
                    if (asset.mediaType == MediaType.VIDEO && !hasAnyHdrVideo && assetIsHdrVideo(context, asset)) {
                        hasAnyHdrVideo = true
                    }
                    val linkedId = clip.linkedAudioClipId
                    if (!track.muted && !clip.audioDetached && linkedId != null && asset.mediaType == MediaType.VIDEO) {
                        val linkedAudioClip = unmutedAudioClipsById[linkedId]
                        if (linkedAudioClip != null &&
                            linkedAudioClip.assetId == clip.assetId &&
                            kotlin.math.abs(linkedAudioClip.timelineStartUs - clip.timelineStartUs) < 50_000L &&
                            kotlin.math.abs(linkedAudioClip.sourceStartUs - clip.sourceStartUs) < 50_000L &&
                            kotlin.math.abs(linkedAudioClip.sourceEndUs - clip.sourceEndUs) < 50_000L &&
                            kotlin.math.abs(linkedAudioClip.speed - clip.speed) < 0.01f &&
                            !linkedAudioClip.audioEnhancement.muted
                        ) {
                            inlinedLinkedAudioIds.add(linkedId)
                            linkedAudioOverrideByVideoClipId[clip.id] = linkedAudioClip
                        }
                    }
                }

                val trackHasRealAudio = !track.muted && clips.any { clip ->
                    val asset = assetMap[clip.assetId] ?: return@any false
                    val isInlined = clip.id in linkedAudioOverrideByVideoClipId
                    val hasSeparateLinkedAudio = !isInlined && !clip.audioDetached && clip.linkedAudioClipId != null
                    !hasSeparateLinkedAudio && asset.mediaType == MediaType.VIDEO && assetHasAudioStream(context, asset)
                }

                val trackTypes = if (trackHasRealAudio) {
                    hasAnyAudioSequence = true
                    setOf(C.TRACK_TYPE_VIDEO, C.TRACK_TYPE_AUDIO)
                } else {
                    setOf(C.TRACK_TYPE_VIDEO)
                }
                sequences.add(
                    buildGapAlignedSequence(
                        clips = clips,
                        assetMap = assetMap,
                        trackTypes = trackTypes,
                        targetWidth = clipPresentationW,
                        targetHeight = clipPresentationH,
                        fps = fps,
                        duckingGain = if (hasActiveVoiceover) 0.55f else 1.0f,
                        bypassNoiseClean = bypassNoiseClean,
                        context = context,
                        skipVideoEffects = skipVideoEffects,
                        linkedAudioOverrideByVideoClipId = linkedAudioOverrideByVideoClipId,
                        allAdjustmentClips = allAdjustmentClips,
                        canvasBackground = project.canvasBackground
                    )
                )
                visualClipSequences.add(clips)
            }
        }

        stackedOverlayTracks.forEach { track ->
            val clips = track.clips
                .filter { clip ->
                    val asset = assetMap[clip.assetId]
                    asset != null &&
                        asset.id !in missingAssetIds &&
                        asset.mediaType != MediaType.AUDIO &&
                        (skipVideoEffects || !com.kimo.core.rendering.AnimatedOverlayRenderer.isAnimatedStickerAsset(asset))
                }
                .sortedBy { it.timelineStartUs }
            if (clips.isNotEmpty()) {
                if (clips.any { assetMap[it.assetId]?.mediaType == MediaType.VIDEO }) hasAnyVideoClip = true
                if (clips.any { assetMap[it.assetId]?.mediaType == MediaType.IMAGE }) hasAnyImageClip = true
                sequences.add(
                    buildGapAlignedSequence(
                        clips = clips,
                        assetMap = assetMap,
                        trackTypes = setOf(C.TRACK_TYPE_VIDEO),
                        targetWidth = clipPresentationW,
                        targetHeight = clipPresentationH,
                        fps = fps,
                        duckingGain = 1.0f,
                        bypassNoiseClean = bypassNoiseClean,
                        context = context,
                        skipVideoEffects = skipVideoEffects,
                        allAdjustmentClips = allAdjustmentClips
                    )
                )
                visualClipSequences.add(clips)
            }
        }

        audioTracks.forEach { track ->
            val clips = track.clips
                .filter { clip ->
                    if (clip.id in inlinedLinkedAudioIds) return@filter false
                    val asset = assetMap[clip.assetId]
                    asset != null && asset.id !in missingAssetIds && assetHasAudioStream(context, asset)
                }
                .sortedBy { it.timelineStartUs }
            if (clips.isNotEmpty()) {
                hasAnyAudioSequence = true
                sequences.add(
                    buildGapAlignedSequence(
                        clips = clips,
                        assetMap = assetMap,
                        trackTypes = setOf(C.TRACK_TYPE_AUDIO),
                        targetWidth = null,
                        targetHeight = null,
                        fps = fps,
                        duckingGain = if (hasActiveVoiceover) 0.55f else 1.0f,
                        bypassNoiseClean = bypassNoiseClean,
                        context = context,
                        skipVideoEffects = skipVideoEffects
                    )
                )
            }
        }

        if (voiceoverClips.isNotEmpty()) {
            hasAnyAudioSequence = true
            sequences.add(
                buildGapAlignedSequence(
                    clips = voiceoverClips,
                    assetMap = assetMap,
                    trackTypes = setOf(C.TRACK_TYPE_AUDIO),
                    targetWidth = null,
                    targetHeight = null,
                    fps = fps,
                    duckingGain = 1.0f,
                    bypassNoiseClean = bypassNoiseClean,
                    context = context,
                    skipVideoEffects = skipVideoEffects
                )
            )
        }

        if (sequences.isEmpty()) return@runCatching null

        val compositionBuilder = Composition.Builder(sequences)
        // Only enable OpenGL HDR->SDR tone-mapping when source media is genuinely 10-bit HDR (PQ/HLG).
        // Enabling it blindly on standard 8-bit SDR videos causes black frames or hangs on many GPUs/emulators.
        if (toneMapHdrToSdr && hasAnyHdrVideo) {
            compositionBuilder.setHdrMode(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL)
        }
        if (!skipVideoEffects) {
            val resolvedCompEffects = when {
                compositionEffects != null -> compositionEffects
                else -> {
                    val shaderEffects = buildBarsolShaderEffects(effectiveProject)
                    if (shaderEffects.isNotEmpty()) Effects(emptyList(), shaderEffects) else null
                }
            }
            if (resolvedCompEffects != null) {
                compositionBuilder.setEffects(resolvedCompEffects)
            }
        }
        val usesMultipleVideo = visualClipSequences.size > 1
        if (usesMultipleVideo) {
            compositionBuilder.setVideoCompositorSettings(
                StudioEffectBuilder.buildVideoCompositorSettings(
                    sequenceClipsByInputId = visualClipSequences,
                    targetWidth = targetWidth,
                    targetHeight = targetHeight
                )
            )
        }
        CompositionPreviewSpec(
            composition = compositionBuilder.build(),
            usesMultipleVideoSequences = usesMultipleVideo,
            isImageOnlyVisual = hasAnyImageClip && !hasAnyVideoClip,
            hasAudioSequence = hasAnyAudioSequence
        )
    }.onFailure { err ->
        Log.w(TAG, "Media3 Composition fallback: ${err.message}")
    }.getOrNull()

    private fun assetIsHdrVideo(context: Context?, asset: MediaAsset): Boolean {
        if (asset.mediaType != MediaType.VIDEO || context == null) return false
        val cacheKey = asset.localPath ?: asset.uri
        hdrVideoCache[cacheKey]?.let { return it }
        val isHdr = runCatching {
            val extractor = MediaExtractor()
            try {
                val localFile = asset.localPath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
                if (localFile != null) {
                    extractor.setDataSource(localFile.absolutePath)
                } else {
                    val parsed = asset.uri.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
                        ?: return@runCatching false
                    extractor.setDataSource(context, parsed, null)
                }
                var hdr = false
                for (i in 0 until extractor.trackCount) {
                    val format = extractor.getTrackFormat(i)
                    val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                    if (mime.startsWith("video/") && format.containsKey(MediaFormat.KEY_COLOR_TRANSFER)) {
                        val transfer = format.getInteger(MediaFormat.KEY_COLOR_TRANSFER)
                        if (transfer == MediaFormat.COLOR_TRANSFER_ST2084 || transfer == MediaFormat.COLOR_TRANSFER_HLG) {
                            hdr = true
                            break
                        }
                    }
                }
                hdr
            } finally {
                runCatching { extractor.release() }
            }
        }.getOrDefault(false)
        hdrVideoCache[cacheKey] = isHdr
        return isHdr
    }

    private fun assetHasAudioStream(context: Context?, asset: MediaAsset): Boolean {
        if (asset.mediaType == MediaType.IMAGE) return false
        if (asset.mediaType == MediaType.AUDIO) return true
        if (context == null) return true
        val cacheKey = asset.localPath ?: asset.uri
        audioPresenceCache[cacheKey]?.let { return it }

        val detected = runCatching {
            val extractor = MediaExtractor()
            try {
                val localFile = asset.localPath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
                if (localFile != null) {
                    extractor.setDataSource(localFile.absolutePath)
                } else {
                    val parsed = asset.uri.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
                        ?: return@runCatching true
                    extractor.setDataSource(context, parsed, null)
                }
                var hasAudio = false
                for (i in 0 until extractor.trackCount) {
                    val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME).orEmpty()
                    if (mime.startsWith("audio/")) {
                        hasAudio = true
                        break
                    }
                }
                hasAudio
            } finally {
                runCatching { extractor.release() }
            }
        }.getOrDefault(true)
        audioPresenceCache[cacheKey] = detected
        return detected
    }

    @OptIn(UnstableApi::class)
    private fun buildGapAlignedSequence(
        clips: List<EditorClip>,
        assetMap: Map<String, MediaAsset>,
        trackTypes: Set<Int>,
        targetWidth: Int?,
        targetHeight: Int?,
        fps: Int,
        duckingGain: Float,
        bypassNoiseClean: Boolean,
        context: Context?,
        skipVideoEffects: Boolean = false,
        linkedAudioOverrideByVideoClipId: Map<String, EditorClip> = emptyMap(),
        allAdjustmentClips: List<EditorClip> = emptyList(),
        canvasBackground: com.kimo.core.model.CanvasBackgroundSpec = com.kimo.core.model.CanvasBackgroundSpec()
    ): EditedMediaItemSequence {
        val builder = EditedMediaItemSequence.Builder(trackTypes)
        var cursorUs = 0L
        clips.forEach { clip ->
            val asset = assetMap[clip.assetId] ?: return@forEach
            val gapUs = clip.timelineStartUs - cursorUs
            if (gapUs > 15_000L) {
                builder.addGap(gapUs)
            }
            val inlinedAudioClip = linkedAudioOverrideByVideoClipId[clip.id]
            val hasSeparateLinkedAudio = inlinedAudioClip == null &&
                !clip.audioDetached &&
                clip.linkedAudioClipId != null &&
                (C.TRACK_TYPE_VIDEO in trackTypes)
            val audioSpecClip = inlinedAudioClip ?: clip
            val clipEnd = clip.timelineStartUs + clipDurationUs(clip)
            val overlappingAdjustments = allAdjustmentClips.filter { adj ->
                val adjEnd = adj.timelineStartUs + clipDurationUs(adj)
                adj.timelineStartUs < clipEnd && adjEnd > clip.timelineStartUs
            }
            val item = buildEditedMediaItem(
                clip = clip,
                audioSpecClip = audioSpecClip,
                asset = asset,
                targetWidth = targetWidth,
                targetHeight = targetHeight,
                fps = fps,
                includeAudioDsp = !hasSeparateLinkedAudio && C.TRACK_TYPE_AUDIO in trackTypes && assetHasAudioStream(context, asset),
                duckingGain = duckingGain,
                bypassNoiseClean = bypassNoiseClean,
                context = context,
                skipVideoEffects = skipVideoEffects,
                adjustmentClips = overlappingAdjustments,
                canvasBackground = canvasBackground
            )
            builder.addItem(item)
            cursorUs = maxOf(cursorUs, clip.timelineStartUs) + clipDurationUs(clip)
        }
        return builder.build()
    }

    @OptIn(UnstableApi::class)
    private fun buildEditedMediaItem(
        clip: EditorClip,
        audioSpecClip: EditorClip,
        asset: MediaAsset,
        targetWidth: Int?,
        targetHeight: Int?,
        fps: Int,
        includeAudioDsp: Boolean,
        duckingGain: Float,
        bypassNoiseClean: Boolean,
        context: Context?,
        skipVideoEffects: Boolean = false,
        adjustmentClips: List<EditorClip> = emptyList(),
        canvasBackground: com.kimo.core.model.CanvasBackgroundSpec = com.kimo.core.model.CanvasBackgroundSpec()
    ): EditedMediaItem {
        val reversedFile = if (clip.isReversed) {
            clip.reversedAssetPath?.let { File(it) }?.takeIf { it.exists() && it.length() > 1024L }
        } else null
        val localFile = reversedFile ?: asset.localPath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
        val uri = localFile?.let { Uri.fromFile(it) }
            ?: runCatching { Uri.parse(asset.uri) }.getOrNull()
            ?: Uri.EMPTY
        val clipDurationUs = clipDurationUs(clip).coerceAtLeast(250_000L)
        val clipDurationMs = (clipDurationUs / 1000L).coerceAtLeast(250L)
        val videoEffects = if (!skipVideoEffects && asset.mediaType != MediaType.AUDIO) {
            StudioEffectBuilder.buildClipVideoEffects(
                clip = clip,
                targetWidth = targetWidth,
                targetHeight = targetHeight,
                adjustmentClips = adjustmentClips,
                canvasBackground = canvasBackground
            )
        } else {
            emptyList()
        }
        val effectiveAudioEnhancement = audioSpecClip.audioEnhancement
        val audioProcessors = if (includeAudioDsp && asset.mediaType != MediaType.IMAGE) {
            val effectivePitch = effectiveAudioEnhancement.pitchFactor.coerceIn(0.5f, 2.0f)
            val effectiveSpeed = clip.speed.coerceIn(0.5f, 2.0f)
            val effectiveDucking = if (duckingGain < 0.99f && effectiveAudioEnhancement.autoDuckEnabled) duckingGain else 1.0f
            val speechProcessor = KimoSpeechAudioProcessor(
                spec = effectiveAudioEnhancement,
                duckingGain = effectiveDucking,
                bypassNoiseClean = bypassNoiseClean,
                clipDurationUs = clipDurationUs,
                clipKeyframes = audioSpecClip.keyframes
            )
            val useDeepFilter = context != null &&
                effectiveAudioEnhancement.noiseCleanEnabled &&
                effectiveAudioEnhancement.deepFilterEnabled &&
                !bypassNoiseClean
            if (useDeepFilter) {
                val dfProc = DeepFilterAudioProcessor(
                    context = context,
                    initialAttenuationLimitDb = DeepFilterAudioProcessor.attenuationDbFromSpec(effectiveAudioEnhancement),
                    initialEnabled = true,
                    initialDeReverbStrength = effectiveAudioEnhancement.deReverbStrength,
                    initialDeClickSmoothEnabled = effectiveAudioEnhancement.deClickSmoothEnabled
                )
                StudioAudioCleanupChainFactory.buildAudioCleanupChain(
                    deepFilterProcessor = dfProc,
                    downstreamProcessors = listOf(speechProcessor),
                    speed = effectiveSpeed,
                    pitch = effectivePitch
                )
            } else {
                val processors = mutableListOf<androidx.media3.common.audio.AudioProcessor>()
                if (kotlin.math.abs(effectivePitch - 1.0f) > 0.01f || kotlin.math.abs(effectiveSpeed - 1.0f) > 0.01f) {
                    processors += androidx.media3.common.audio.SonicAudioProcessor().apply {
                        setPitch(effectivePitch)
                        setSpeed(effectiveSpeed)
                    }
                }
                processors += speechProcessor
                processors
            }
        } else {
            emptyList()
        }

        return when (asset.mediaType) {
            MediaType.IMAGE -> {
                val imageMime = resolveImageMimeType(asset, localFile)
                val mediaItem = MediaItem.Builder()
                    .setUri(uri)
                    .setMimeType(imageMime)
                    .setImageDurationMs(clipDurationMs)
                    .build()
                EditedMediaItem.Builder(mediaItem)
                    .setDurationUs(clipDurationUs)
                    .setFrameRate(fps)
                    .setRemoveAudio(true)
                    .setEffects(Effects(emptyList(), videoEffects))
                    .build()
            }
            MediaType.VIDEO -> {
                val startMs = (clip.sourceStartUs / 1000L).coerceAtLeast(0L)
                val endMs = (clip.sourceEndUs / 1000L).coerceAtLeast(startMs + 250L)
                val assetDurationMs = ((asset.durationUs ?: 0L) / 1000L).coerceAtLeast(0L)
                val needsClipping = reversedFile == null &&
                    (startMs > 40L || (assetDurationMs > 0L && endMs < assetDurationMs - 80L))
                val mediaItemBuilder = MediaItem.Builder().setUri(uri)
                if (needsClipping) {
                    mediaItemBuilder.setClippingConfiguration(
                        MediaItem.ClippingConfiguration.Builder()
                            .setStartPositionMs(startMs)
                            .setEndPositionMs(endMs)
                            .build()
                    )
                }
                EditedMediaItem.Builder(mediaItemBuilder.build())
                    .setRemoveAudio(!includeAudioDsp)
                    .setEffects(Effects(audioProcessors, videoEffects))
                    .build()
            }
            MediaType.AUDIO -> {
                val startMs = (clip.sourceStartUs / 1000L).coerceAtLeast(0L)
                val endMs = (clip.sourceEndUs / 1000L).coerceAtLeast(startMs + 250L)
                val assetDurationMs = ((asset.durationUs ?: 0L) / 1000L).coerceAtLeast(0L)
                val needsClipping = reversedFile == null &&
                    (startMs > 40L || (assetDurationMs > 0L && endMs < assetDurationMs - 80L))
                val mediaItemBuilder = MediaItem.Builder().setUri(uri)
                if (needsClipping) {
                    mediaItemBuilder.setClippingConfiguration(
                        MediaItem.ClippingConfiguration.Builder()
                            .setStartPositionMs(startMs)
                            .setEndPositionMs(endMs)
                            .build()
                    )
                }
                EditedMediaItem.Builder(mediaItemBuilder.build())
                    .setRemoveVideo(true)
                    .setEffects(Effects(audioProcessors, emptyList()))
                    .build()
            }
        }
    }

    private fun resolveImageMimeType(asset: MediaAsset, localFile: File?): String {
        val candidate = (localFile?.name ?: asset.displayName).lowercase()
        return when {
            candidate.endsWith(".png") -> MimeTypes.IMAGE_PNG
            candidate.endsWith(".webp") -> MimeTypes.IMAGE_WEBP
            candidate.endsWith(".gif") -> MimeTypes.IMAGE_PNG
            candidate.endsWith(".bmp") -> MimeTypes.IMAGE_BMP
            candidate.endsWith(".heic") || candidate.endsWith(".heif") -> MimeTypes.IMAGE_HEIF
            else -> MimeTypes.IMAGE_JPEG
        }
    }
}

package com.kimo.features.studio

import android.content.Context
import android.net.Uri
import android.util.Log
import android.view.View
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.ScrubbingModeParameters
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import com.kimo.core.audio.DeepFilterAudioProcessor
import com.kimo.core.audio.DeviceAudioTierDetector
import com.kimo.core.audio.KimoSpeechAudioProcessor
import com.kimo.core.audio.StudioAudioCleanupChainFactory
import com.kimo.core.audio.VoiceoverRecordStatus
import com.kimo.core.audio.VoiceoverRecordingSnapshot
import com.kimo.core.model.AudioEnhancementSpec
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.EditorTrack
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import com.kimo.core.model.NoiseCleanPreset
import com.kimo.core.model.SubtitleCue
import com.kimo.core.model.TrackType
import com.kimo.core.motion.MotionCurveEvaluator
import com.kimo.core.playback.StudioCompositionFactory
import com.kimo.core.playback.TimelinePlaybackSnapshot
import com.kimo.core.rendering.rememberStudioLivePreviewBitmap
import com.kimo.core.timeline.TimelineEngine
import com.kimo.design.tokens.KimoHaptics
import kotlinx.coroutines.delay
import java.io.File
import kotlin.math.abs

internal data class PreviewPlaybackSlice(
    val clipId: String,
    val assetId: String,
    val mediaType: MediaType,
    val timelineStartUs: Long,
    val durationUs: Long,
    val mediaItem: MediaItem
)

@Stable
internal class StudioPlaybackController(
    val player: ExoPlayer?,
    val hardwarePlayerActive: Boolean,
    val playheadUs: Long,
    val isPlaying: Boolean,
    val isScrubbing: Boolean,
    val notesDraft: String,
    val noiseCleanEnabled: Boolean,
    val noisePreset: NoiseCleanPreset,
    val activeAudioSpec: AudioEnhancementSpec,
    val assetMap: Map<String, MediaAsset>,
    val timelineSnapshot: TimelinePlaybackSnapshot,
    val selectedTrack: EditorTrack?,
    val selectedClip: EditorClip?,
    val selectedTrackType: TrackType?,
    val effectiveVisualClip: EditorClip?,
    val activeSubtitleCue: SubtitleCue?,
    val isLiveVoiceRecording: Boolean,
    val leadPreviewModel: Any?,
    val selectedClipPreviewModel: Any?,
    val coverPreviewModel: Any?,
    val onNotesDraftChange: (String) -> Unit,
    val onNoiseCleanStateChange: (Boolean, NoiseCleanPreset) -> Unit,
    val onUpdateNoiseFromAudioSpec: (AudioEnhancementSpec) -> Unit,
    val onPausePlayback: () -> Unit,
    val onPausePlaybackForScrub: () -> Unit,
    val onScrubStart: () -> Unit,
    val onScrubToUs: (Long) -> Unit,
    val onScrubEnd: (Long) -> Unit,
    val onSeekToUs: (Long, Boolean) -> Unit,
    val onTogglePlayPause: () -> Unit,
    val onStartPreviewClipPlayback: (Long) -> Unit,
    val onPrepareForExportOrSearch: () -> Unit
)

@OptIn(UnstableApi::class)
@Composable
internal fun rememberStudioPlaybackController(
    project: EditorProject,
    context: Context,
    view: View,
    thumbnailsByAssetId: Map<String, List<String>>,
    missingAssetIds: Set<String>,
    selectedTrackId: String?,
    selectedClipId: String?,
    timelineZoom: Float,
    snapEnabled: Boolean,
    canUndo: Boolean,
    canRedo: Boolean,
    optimizeForFasterEditing: Boolean,
    previewFrameRateCap: Int,
    defaultNoiseCleanEnabled: Boolean,
    defaultNoiseCleanPreset: NoiseCleanPreset,
    voiceoverRecordingState: VoiceoverRecordingSnapshot,
    monitorVideoWhileRecording: Boolean,
    activeTool: StudioToolOption?,
    timelineViewModel: MultiTrackTimelineViewModel,
    audioCompareBypass: Boolean,
    hapticsEnabled: Boolean,
    onPlayheadChanged: (Long) -> Unit,
    onFlushPendingSave: () -> Unit
): StudioPlaybackController {
    val lifecycleOwner = LocalLifecycleOwner.current

    var notesDraft by remember(project.id) { mutableStateOf(project.notes) }
    val selectedOrFirstClip = remember(project.tracks, selectedTrackId, selectedClipId) {
        val byTrack = if (selectedClipId != null && selectedTrackId != null) {
            project.tracks.firstOrNull { it.id == selectedTrackId }?.clips?.firstOrNull { it.id == selectedClipId }
        } else null
        val byId = if (byTrack == null && selectedClipId != null) {
            project.tracks.flatMap { it.clips }.firstOrNull { it.id == selectedClipId }
        } else null
        byTrack ?: byId ?: project.tracks.flatMap { it.clips }.firstOrNull()
    }
    val selectedClipEnhancement = selectedOrFirstClip?.audioEnhancement
    var noiseCleanEnabled by remember(project.id) {
        mutableStateOf(selectedClipEnhancement?.noiseCleanEnabled ?: defaultNoiseCleanEnabled)
    }
    var noisePreset by remember(project.id) {
        mutableStateOf(selectedClipEnhancement?.preset ?: defaultNoiseCleanPreset)
    }
    LaunchedEffect(
        project.id,
        selectedOrFirstClip?.id,
        selectedClipEnhancement?.noiseCleanEnabled,
        selectedClipEnhancement?.preset
    ) {
        if (selectedClipEnhancement != null) {
            noiseCleanEnabled = selectedClipEnhancement.noiseCleanEnabled
            noisePreset = selectedClipEnhancement.preset
        }
    }
    val activeAudioSpec = remember(selectedClipEnhancement, noiseCleanEnabled, noisePreset) {
        selectedClipEnhancement ?: AudioEnhancementSpec(
            noiseCleanEnabled = noiseCleanEnabled,
            preset = noisePreset,
            suppressionStrength = noisePreset.suppressionStrength,
            voiceIsolationLevel = noisePreset.voiceIsolation
        )
    }
    val deviceAudioTier = remember(context) {
        DeviceAudioTierDetector.detectTier(context)
    }
    val liveNeuralPreviewRequested = activeAudioSpec.noiseCleanEnabled &&
        activeAudioSpec.deepFilterEnabled &&
        activeAudioSpec.forceLiveNeuralPreview
    val deepFilterAudioProcessor = remember(project.id, liveNeuralPreviewRequested) {
        if (!liveNeuralPreviewRequested) null
        else DeepFilterAudioProcessor(
            context = context,
            initialAttenuationLimitDb = DeepFilterAudioProcessor.attenuationDbFromSpec(activeAudioSpec),
            initialEnabled = true
        )
    }

    var playheadUs by remember(project.id) { mutableLongStateOf(0L) }
    var isPlaying by remember(project.id) { mutableStateOf(false) }
    var isScrubbing by remember(project.id) { mutableStateOf(false) }
    val scrubbingEngine = remember(project.id) { StudioScrubbingEngine() }

    DisposableEffect(project.id) {
        onDispose {
            onFlushPendingSave()
        }
    }

    LaunchedEffect(
        project,
        thumbnailsByAssetId,
        missingAssetIds,
        selectedTrackId,
        selectedClipId,
        timelineZoom,
        snapEnabled,
        canUndo,
        canRedo
    ) {
        timelineViewModel.syncProjectState(
            project = project,
            thumbnailsByAssetId = thumbnailsByAssetId,
            missingAssetIds = missingAssetIds,
            selectedTrackId = selectedTrackId,
            selectedClipId = selectedClipId,
            zoomLevel = timelineZoom,
            snapEnabled = snapEnabled,
            canUndo = canUndo,
            canRedo = canRedo
        )
    }

    LaunchedEffect(isPlaying) {
        timelineViewModel.setPlaying(isPlaying)
    }
    LaunchedEffect(project.id, project.subtitles) {
        var lastSyncAtMs = 0L
        snapshotFlow { playheadUs }.collect { currentUs ->
            val now = System.currentTimeMillis()
            if (isScrubbing) {
                // During active scrubbing, only update lightweight timeline UI state on a throttled cadence;
                // NEVER call onPlayheadChanged mid-scrub so MainViewModel won't spawn MediaMetadataRetriever
                // thumbnail jobs that contend with ExoPlayer's hardware MediaCodec decoder!
                if ((now - lastSyncAtMs) >= 120L) {
                    lastSyncAtMs = now
                    timelineViewModel.updatePlaybackPosition(currentUs, project.subtitles)
                }
            } else if (!isPlaying || (now - lastSyncAtMs) >= 90L) {
                lastSyncAtMs = now
                onPlayheadChanged(currentUs)
                timelineViewModel.updatePlaybackPosition(currentUs, project.subtitles)
            }
        }
    }

    val playbackProject = remember(project) {
        TimelineEngine.flattenCompoundClipsForPlaybackAndExport(project)
    }
    val assetMap = remember(playbackProject.assets) { playbackProject.assets.associateBy { it.id } }

    val previewPlaylistSignature = remember(playbackProject.tracks, assetMap, missingAssetIds, optimizeForFasterEditing) {
        val baseVideoClips = playbackProject.tracks
            .filter { it.type == TrackType.VIDEO && it.visible }
            .flatMap { it.clips }
            .filter { clip ->
                val asset = assetMap[clip.assetId]
                asset != null && asset.id !in missingAssetIds && asset.mediaType == MediaType.VIDEO
            }
            .sortedBy { it.timelineStartUs }

        val sourceClips = if (baseVideoClips.isNotEmpty()) {
            baseVideoClips
        } else {
            playbackProject.tracks
                .filter { (it.type == TrackType.AUDIO || it.type == TrackType.VOICEOVER) && !it.muted }
                .flatMap { it.clips }
                .filter { clip ->
                    val asset = assetMap[clip.assetId]
                    asset != null && asset.id !in missingAssetIds &&
                        (asset.mediaType == MediaType.AUDIO || asset.mediaType == MediaType.VIDEO)
                }
                .sortedBy { it.timelineStartUs }
        }

        sourceClips.mapNotNull { clip ->
            val asset = assetMap[clip.assetId] ?: return@mapNotNull null
            val reversedFile = if (clip.isReversed) {
                clip.reversedAssetPath?.let(::File)?.takeIf { it.exists() && it.length() > 1024L }
            } else null
            val proxyFile = if (reversedFile == null && optimizeForFasterEditing && asset.mediaType == MediaType.VIDEO) {
                asset.proxyPath?.let(::File)?.takeIf { it.exists() && it.length() > 0L }
            } else null
            val localFile = reversedFile ?: proxyFile ?: asset.localPath?.let(::File)?.takeIf { it.exists() && it.length() > 0L }
            val uriStr = localFile?.let { Uri.fromFile(it).toString() } ?: asset.uri
            if (uriStr.isBlank()) return@mapNotNull null
            listOf(
                clip.id,
                asset.id,
                uriStr,
                clip.sourceStartUs.toString(),
                clip.sourceEndUs.toString(),
                clip.timelineStartUs.toString(),
                clip.speed.toString(),
                clip.isReversed.toString(),
                asset.mediaType.name
            ).joinToString("|")
        }
    }

    val previewSlices = remember(previewPlaylistSignature) {
        val baseVideoClips = playbackProject.tracks
            .filter { it.type == TrackType.VIDEO && it.visible }
            .flatMap { it.clips }
            .filter { clip ->
                val asset = assetMap[clip.assetId]
                asset != null && asset.id !in missingAssetIds && asset.mediaType == MediaType.VIDEO
            }
            .sortedBy { it.timelineStartUs }

        val sourceClips = if (baseVideoClips.isNotEmpty()) {
            baseVideoClips
        } else {
            playbackProject.tracks
                .filter { (it.type == TrackType.AUDIO || it.type == TrackType.VOICEOVER) && !it.muted }
                .flatMap { it.clips }
                .filter { clip ->
                    val asset = assetMap[clip.assetId]
                    asset != null && asset.id !in missingAssetIds &&
                        (asset.mediaType == MediaType.AUDIO || asset.mediaType == MediaType.VIDEO)
                }
                .sortedBy { it.timelineStartUs }
        }

        sourceClips.mapNotNull { clip ->
            val asset = assetMap[clip.assetId] ?: return@mapNotNull null
            val reversedFile = if (clip.isReversed) {
                clip.reversedAssetPath?.let(::File)?.takeIf { it.exists() && it.length() > 1024L }
            } else null
            val proxyFile = if (reversedFile == null && optimizeForFasterEditing && asset.mediaType == MediaType.VIDEO) {
                asset.proxyPath?.let(::File)?.takeIf { it.exists() && it.length() > 0L }
            } else null
            val localFile = reversedFile ?: proxyFile ?: asset.localPath?.let(::File)?.takeIf { it.exists() && it.length() > 0L }
            val uri = localFile?.let(Uri::fromFile) ?: runCatching { Uri.parse(asset.uri) }.getOrNull()
                ?: return@mapNotNull null
            val startMs = (clip.sourceStartUs / 1000L).coerceAtLeast(0L)
            val endMs = (clip.sourceEndUs / 1000L).coerceAtLeast(startMs + 250L)
            val assetDurationMs = ((asset.durationUs ?: 0L) / 1000L).coerceAtLeast(0L)
            val needsClipping = reversedFile == null &&
                (startMs > 16L || (assetDurationMs > 0L && endMs < assetDurationMs - 16L))
            val mediaItemBuilder = MediaItem.Builder().setUri(uri)
            if (needsClipping) {
                mediaItemBuilder.setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(startMs)
                        .setEndPositionMs(endMs)
                        .build()
                )
            }
            PreviewPlaybackSlice(
                clipId = clip.id,
                assetId = asset.id,
                mediaType = asset.mediaType,
                timelineStartUs = clip.timelineStartUs,
                durationUs = StudioCompositionFactory.clipDurationUs(clip).coerceAtLeast(250_000L),
                mediaItem = mediaItemBuilder.build()
            )
        }
    }

    val hasVideoSlices = remember(previewSlices) {
        previewSlices.any { it.mediaType == MediaType.VIDEO }
    }
    val isVisualTimelinePureVideo = remember(previewPlaylistSignature, hasVideoSlices) {
        hasVideoSlices && playbackProject.tracks
            .filter { it.type == TrackType.VIDEO && it.visible }
            .flatMap { it.clips }
            .none { assetMap[it.assetId]?.mediaType == MediaType.IMAGE }
    }
    val baseVideoMuted = remember(playbackProject.tracks, hasVideoSlices) {
        if (hasVideoSlices) {
            playbackProject.tracks.filter { it.type == TrackType.VIDEO && it.visible }.all { it.muted }
        } else {
            playbackProject.tracks.filter { it.type.isAudioTrack }.all { it.muted }
        }
    }

    val timelineSnapshot = remember(playbackProject, playheadUs) {
        StudioCompositionFactory.resolveTimelineSnapshot(playbackProject, playheadUs)
    }
    val latestTotalDurationUs by rememberUpdatedState(timelineSnapshot.totalDurationUs)
    LaunchedEffect(timelineSnapshot.totalDurationUs) {
        val maxUs = timelineSnapshot.totalDurationUs.coerceAtLeast(0L)
        if (playheadUs > maxUs) {
            playheadUs = maxUs
            if (isPlaying) isPlaying = false
        }
    }
    val selectedTrack = remember(project.tracks, selectedTrackId) {
        project.tracks.firstOrNull { it.id == selectedTrackId }
    }
    val selectedClip = remember(selectedTrack, selectedClipId) {
        selectedTrack?.clips?.firstOrNull { it.id == selectedClipId }
    }
    val selectedTrackType = if (selectedClip != null) selectedTrack?.type else null

    val subtitlesVisible = remember(project.tracks) {
        project.tracks.firstOrNull { it.type == TrackType.SUBTITLE }?.visible ?: true
    }
    val activeSubtitleCue = remember(project.subtitles, playheadUs, subtitlesVisible) {
        if (!subtitlesVisible) null
        else project.subtitles.firstOrNull { cue -> playheadUs in cue.startUs..cue.endUs }
    }

    var playerErrorOccurred by remember(project.id, previewPlaylistSignature) { mutableStateOf(false) }
    var useStockPlayerFallback by remember(project.id, previewPlaylistSignature) { mutableStateOf(false) }

    val primarySpeechProcessor = remember(
        project.id,
        previewSlices.isNotEmpty(),
        deviceAudioTier,
        useStockPlayerFallback,
        liveNeuralPreviewRequested
    ) {
        KimoSpeechAudioProcessor(
            spec = activeAudioSpec,
            duckingGain = 1.0f,
            bypassNoiseClean = false,
            alwaysActivateFormat = true
        )
    }
    val player = remember(
        project.id,
        previewSlices.isNotEmpty(),
        deviceAudioTier,
        useStockPlayerFallback,
        liveNeuralPreviewRequested
    ) {
        if (previewSlices.isEmpty()) return@remember null
        runCatching {
            val renderersFactory = if (useStockPlayerFallback) {
                DefaultRenderersFactory(context).setEnableDecoderFallback(true)
            } else {
                val liveAudioChain = if (deepFilterAudioProcessor != null) {
                    StudioAudioCleanupChainFactory.buildAudioCleanupChain(
                        deepFilterProcessor = deepFilterAudioProcessor,
                        downstreamProcessors = listOf(primarySpeechProcessor)
                    ).toTypedArray()
                } else {
                    arrayOf<AudioProcessor>(primarySpeechProcessor)
                }
                object : DefaultRenderersFactory(context) {
                    override fun buildAudioSink(
                        context: Context,
                        enableFloatOutput: Boolean,
                        enableAudioTrackPlaybackParams: Boolean
                    ): AudioSink {
                        return DefaultAudioSink.Builder(context)
                            .setAudioProcessors(liveAudioChain)
                            .build()
                    }
                }.setEnableDecoderFallback(true)
            }
            ExoPlayer.Builder(context, renderersFactory)
                .setLoadControl(DeviceAudioTierDetector.recommendedVideoPreviewLoadControl(deviceAudioTier))
                .setSeekParameters(SeekParameters.EXACT)
                .setScrubbingModeParameters(StudioScrubbingEngine.buildScrubbingModeParameters(null))
                .build()
                .apply {
                    videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT
                }
        }.onFailure { err ->
            Log.e("KimoStudioPlayer", "Failed to build ExoPlayer", err)
        }.getOrNull()
    }

    val latestIsPureVideo by rememberUpdatedState(isVisualTimelinePureVideo)
    val latestPreviewSlices by rememberUpdatedState(previewSlices)

    DisposableEffect(player) {
        onDispose {
            runCatching {
                player?.isScrubbingModeEnabled = false
                player?.release()
            }
        }
    }

    DisposableEffect(player, lifecycleOwner) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED && latestIsPureVideo) {
                    val slices = latestPreviewSlices
                    val atLastSlice = player == null ||
                        slices.isEmpty() ||
                        player.currentMediaItemIndex >= slices.lastIndex
                    if (atLastSlice) {
                        isPlaying = false
                        player?.pause()
                        playheadUs = latestTotalDurationUs.coerceAtLeast(0L)
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                if (!useStockPlayerFallback) {
                    Log.d("KimoStudioPlayer", "Retrying playback with stock audio decoder: ${error.errorCodeName}")
                    useStockPlayerFallback = true
                } else {
                    Log.d("KimoStudioPlayer", "Using canvas preview fallback: ${error.errorCodeName}")
                    playerErrorOccurred = true
                    if (latestIsPureVideo) {
                        isPlaying = false
                    }
                }
            }
        }
        player?.addListener(listener)

        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                isPlaying = false
                isScrubbing = false
                runCatching {
                    player?.isScrubbingModeEnabled = false
                    player?.pause()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            player?.removeListener(listener)
        }
    }

    val hardwarePlayerActive = hasVideoSlices && player != null && !playerErrorOccurred

    LaunchedEffect(player, previewPlaylistSignature, playerErrorOccurred) {
        if (player != null && previewSlices.isNotEmpty() && !playerErrorOccurred) {
            runCatching {
                val activeIdx = previewSlices.indexOfFirst { s ->
                    playheadUs >= s.timelineStartUs && playheadUs < s.timelineStartUs + s.durationUs
                }.let { if (it >= 0) it else 0 }
                val activeSlice = previewSlices[activeIdx]
                val offsetMs = ((playheadUs - activeSlice.timelineStartUs) / 1000L)
                    .coerceIn(0L, (activeSlice.durationUs / 1000L).coerceAtLeast(0L))
                player.setMediaItems(previewSlices.map { it.mediaItem }, activeIdx, offsetMs)
                player.prepare()
                if (isPlaying) {
                    player.play()
                }
            }.onFailure { err ->
                Log.e("KimoStudioPlayer", "Failed to prepare ExoPlayer", err)
                playerErrorOccurred = true
            }
        }
    }

    val activePlayheadClip = remember(timelineSnapshot) {
        timelineSnapshot.orderedVisualClips.getOrNull(timelineSnapshot.activeClipIndex)
    }

    val secondaryAudioSignature = remember(playbackProject.tracks, assetMap, missingAssetIds, hasVideoSlices) {
        if (!hasVideoSlices) emptyList()
        else playbackProject.tracks
            .filter { (it.type == TrackType.AUDIO || it.type == TrackType.MUSIC || it.type == TrackType.SFX) && !it.muted }
            .flatMap { it.clips }
            .filter { clip ->
                val asset = assetMap[clip.assetId]
                asset != null && asset.id !in missingAssetIds &&
                    (asset.mediaType == MediaType.AUDIO || asset.mediaType == MediaType.VIDEO)
            }
            .sortedBy { it.timelineStartUs }
            .map { c ->
                "${c.id}|${c.assetId}|${c.timelineStartUs}|${c.sourceStartUs}|${c.sourceEndUs}|${c.speed}"
            }
    }
    val secondaryAudioSlices = remember(secondaryAudioSignature) {
        if (!hasVideoSlices) emptyList()
        else playbackProject.tracks
            .filter { (it.type == TrackType.AUDIO || it.type == TrackType.MUSIC || it.type == TrackType.SFX) && !it.muted }
            .flatMap { it.clips }
            .filter { clip ->
                val asset = assetMap[clip.assetId]
                asset != null && asset.id !in missingAssetIds &&
                    (asset.mediaType == MediaType.AUDIO || asset.mediaType == MediaType.VIDEO)
            }
            .sortedBy { it.timelineStartUs }
            .mapNotNull { clip ->
                val asset = assetMap[clip.assetId] ?: return@mapNotNull null
                val localFile = asset.localPath?.let(::File)?.takeIf { it.exists() && it.length() > 0L }
                val uri = localFile?.let(Uri::fromFile) ?: runCatching { Uri.parse(asset.uri) }.getOrNull()
                    ?: return@mapNotNull null
                val startMs = (clip.sourceStartUs / 1000L).coerceAtLeast(0L)
                val endMs = (clip.sourceEndUs / 1000L).coerceAtLeast(startMs + 250L)
                val assetDurationMs = ((asset.durationUs ?: 0L) / 1000L).coerceAtLeast(0L)
                val needsClipping = startMs > 40L || (assetDurationMs > 0L && endMs < assetDurationMs - 80L)
                val mediaItemBuilder = MediaItem.Builder().setUri(uri)
                if (needsClipping) {
                    mediaItemBuilder.setClippingConfiguration(
                        MediaItem.ClippingConfiguration.Builder()
                            .setStartPositionMs(startMs)
                            .setEndPositionMs(endMs)
                            .build()
                    )
                }
                PreviewPlaybackSlice(
                    clipId = clip.id,
                    assetId = asset.id,
                    mediaType = MediaType.AUDIO,
                    timelineStartUs = clip.timelineStartUs,
                    durationUs = StudioCompositionFactory.clipDurationUs(clip).coerceAtLeast(250_000L),
                    mediaItem = mediaItemBuilder.build()
                )
            }
    }

    val secondaryVoiceoverSignature = remember(playbackProject.tracks, assetMap, missingAssetIds, hasVideoSlices) {
        if (!hasVideoSlices) emptyList()
        else playbackProject.tracks
            .filter { it.type == TrackType.VOICEOVER && !it.muted }
            .flatMap { it.clips }
            .filter { clip ->
                val asset = assetMap[clip.assetId]
                asset != null && asset.id !in missingAssetIds && asset.mediaType == MediaType.AUDIO
            }
            .sortedBy { it.timelineStartUs }
            .map { c ->
                "${c.id}|${c.assetId}|${c.timelineStartUs}|${c.sourceStartUs}|${c.sourceEndUs}|${c.speed}"
            }
    }
    val secondaryVoiceoverSlices = remember(secondaryVoiceoverSignature) {
        if (!hasVideoSlices) emptyList()
        else playbackProject.tracks
            .filter { it.type == TrackType.VOICEOVER && !it.muted }
            .flatMap { it.clips }
            .filter { clip ->
                val asset = assetMap[clip.assetId]
                asset != null && asset.id !in missingAssetIds && asset.mediaType == MediaType.AUDIO
            }
            .sortedBy { it.timelineStartUs }
            .mapNotNull { clip ->
                val asset = assetMap[clip.assetId] ?: return@mapNotNull null
                val localFile = asset.localPath?.let(::File)?.takeIf { it.exists() && it.length() > 0L }
                val uri = localFile?.let(Uri::fromFile) ?: runCatching { Uri.parse(asset.uri) }.getOrNull()
                    ?: return@mapNotNull null
                val startMs = (clip.sourceStartUs / 1000L).coerceAtLeast(0L)
                val endMs = (clip.sourceEndUs / 1000L).coerceAtLeast(startMs + 250L)
                val assetDurationMs = ((asset.durationUs ?: 0L) / 1000L).coerceAtLeast(0L)
                val needsClipping = startMs > 40L || (assetDurationMs > 0L && endMs < assetDurationMs - 80L)
                val mediaItemBuilder = MediaItem.Builder().setUri(uri)
                if (needsClipping) {
                    mediaItemBuilder.setClippingConfiguration(
                        MediaItem.ClippingConfiguration.Builder()
                            .setStartPositionMs(startMs)
                            .setEndPositionMs(endMs)
                            .build()
                    )
                }
                PreviewPlaybackSlice(
                    clipId = clip.id,
                    assetId = asset.id,
                    mediaType = MediaType.AUDIO,
                    timelineStartUs = clip.timelineStartUs,
                    durationUs = StudioCompositionFactory.clipDurationUs(clip).coerceAtLeast(250_000L),
                    mediaItem = mediaItemBuilder.build()
                )
            }
    }

    var secondaryAudioUseStockFallback by remember(project.id, secondaryAudioSignature) { mutableStateOf(false) }
    val secondarySpeechProcessor = remember(
        project.id,
        secondaryAudioSlices.isNotEmpty(),
        deviceAudioTier,
        secondaryAudioUseStockFallback
    ) {
        KimoSpeechAudioProcessor(
            spec = activeAudioSpec,
            duckingGain = 1.0f,
            bypassNoiseClean = false,
            alwaysActivateFormat = true
        )
    }
    val secondaryAudioPlayer = remember(
        project.id,
        secondaryAudioSlices.isNotEmpty(),
        deviceAudioTier,
        secondaryAudioUseStockFallback
    ) {
        if (secondaryAudioSlices.isEmpty()) return@remember null
        runCatching {
            val rf = if (secondaryAudioUseStockFallback) {
                DefaultRenderersFactory(context).setEnableDecoderFallback(true)
            } else {
                object : DefaultRenderersFactory(context) {
                    override fun buildAudioSink(
                        context: Context,
                        enableFloatOutput: Boolean,
                        enableAudioTrackPlaybackParams: Boolean
                    ): AudioSink = DefaultAudioSink.Builder(context)
                        .setAudioProcessors(arrayOf(secondarySpeechProcessor))
                        .build()
                }.setEnableDecoderFallback(true)
            }
            ExoPlayer.Builder(context, rf)
                .setLoadControl(DeviceAudioTierDetector.recommendedLoadControl(deviceAudioTier))
                .build()
        }.getOrNull()
    }
    var voiceoverAudioUseStockFallback by remember(project.id, secondaryVoiceoverSignature) { mutableStateOf(false) }
    val voiceoverSpeechProcessor = remember(
        project.id,
        secondaryVoiceoverSlices.isNotEmpty(),
        deviceAudioTier,
        voiceoverAudioUseStockFallback
    ) {
        KimoSpeechAudioProcessor(
            spec = activeAudioSpec,
            duckingGain = 1.0f,
            bypassNoiseClean = false,
            alwaysActivateFormat = true
        )
    }
    val voiceoverAudioPlayer = remember(
        project.id,
        secondaryVoiceoverSlices.isNotEmpty(),
        deviceAudioTier,
        voiceoverAudioUseStockFallback
    ) {
        if (secondaryVoiceoverSlices.isEmpty()) return@remember null
        runCatching {
            val rf = if (voiceoverAudioUseStockFallback) {
                DefaultRenderersFactory(context).setEnableDecoderFallback(true)
            } else {
                object : DefaultRenderersFactory(context) {
                    override fun buildAudioSink(
                        context: Context,
                        enableFloatOutput: Boolean,
                        enableAudioTrackPlaybackParams: Boolean
                    ): AudioSink = DefaultAudioSink.Builder(context)
                        .setAudioProcessors(arrayOf(voiceoverSpeechProcessor))
                        .build()
                }.setEnableDecoderFallback(true)
            }
            ExoPlayer.Builder(context, rf)
                .setLoadControl(DeviceAudioTierDetector.recommendedLoadControl(deviceAudioTier))
                .build()
        }.getOrNull()
    }

    val linkedAudioSlicePlayable = remember(activePlayheadClip?.linkedAudioClipId, secondaryAudioSlices, secondaryAudioPlayer) {
        val linkedId = activePlayheadClip?.linkedAudioClipId
        linkedId != null && secondaryAudioPlayer != null && secondaryAudioSlices.any { it.clipId == linkedId }
    }
    val activeVideoMutedForLinkedAudio = hasVideoSlices &&
        activePlayheadClip != null &&
        !activePlayheadClip.audioDetached &&
        linkedAudioSlicePlayable
    val activeVideoClipMuted = activePlayheadClip?.audioEnhancement?.muted == true

    val isLiveVoiceRecording = voiceoverRecordingState.status == VoiceoverRecordStatus.RECORDING
    val nonScrubPlayheadUs = if (isScrubbing) -1L else playheadUs
    LaunchedEffect(
        player,
        useStockPlayerFallback,
        baseVideoMuted,
        activeVideoMutedForLinkedAudio,
        activeVideoClipMuted,
        activePlayheadClip?.id,
        nonScrubPlayheadUs,
        audioCompareBypass,
        isLiveVoiceRecording,
        isScrubbing
    ) {
        if (isScrubbing) return@LaunchedEffect
        val targetVolume = when {
            baseVideoMuted || activeVideoMutedForLinkedAudio || activeVideoClipMuted || isLiveVoiceRecording -> 0f
            // When primarySpeechProcessor is attached, DSP handles exact volume (up to 150%), fades & keyframes without double attenuation.
            !useStockPlayerFallback -> 1f
            activePlayheadClip != null -> {
                val durUs = StudioCompositionFactory.clipDurationUs(activePlayheadClip)
                val localUs = (playheadUs - activePlayheadClip.timelineStartUs).coerceIn(0L, durUs)
                MotionCurveEvaluator.evaluateAudioEnvelopeVolumeAt(activePlayheadClip, localUs, durUs)
                    .coerceIn(0f, 1f)
            }
            else -> 1f
        }
        runCatching { player?.volume = targetVolume }
    }
    LaunchedEffect(isLiveVoiceRecording, monitorVideoWhileRecording) {
        if (isLiveVoiceRecording && monitorVideoWhileRecording) {
            runCatching {
                player?.volume = 0f
                player?.play()
            }
        } else if (!isLiveVoiceRecording && voiceoverRecordingState.status == VoiceoverRecordStatus.STOPPED_READY) {
            runCatching { player?.pause() }
        }
    }

    DisposableEffect(secondaryAudioPlayer, voiceoverAudioPlayer, lifecycleOwner) {
        val secondaryListener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                if (!secondaryAudioUseStockFallback) {
                    Log.d("KimoStudioPlayer", "Switching secondary audio to stock decoder: ${error.errorCodeName}")
                    secondaryAudioUseStockFallback = true
                }
            }
        }
        val voiceoverListener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                if (!voiceoverAudioUseStockFallback) {
                    Log.d("KimoStudioPlayer", "Switching voiceover audio to stock decoder: ${error.errorCodeName}")
                    voiceoverAudioUseStockFallback = true
                }
            }
        }
        secondaryAudioPlayer?.addListener(secondaryListener)
        voiceoverAudioPlayer?.addListener(voiceoverListener)
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                runCatching { secondaryAudioPlayer?.pause() }
                runCatching { voiceoverAudioPlayer?.pause() }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            secondaryAudioPlayer?.removeListener(secondaryListener)
            voiceoverAudioPlayer?.removeListener(voiceoverListener)
            runCatching { secondaryAudioPlayer?.release() }
            runCatching { voiceoverAudioPlayer?.release() }
        }
    }

    LaunchedEffect(secondaryAudioPlayer, secondaryAudioSignature) {
        if (secondaryAudioPlayer != null && secondaryAudioSlices.isNotEmpty()) {
            runCatching {
                val activeIdx = secondaryAudioSlices.indexOfFirst { s ->
                    playheadUs >= s.timelineStartUs && playheadUs < s.timelineStartUs + s.durationUs
                }
                if (activeIdx >= 0) {
                    val slice = secondaryAudioSlices[activeIdx]
                    val offsetMs = ((playheadUs - slice.timelineStartUs) / 1000L)
                        .coerceIn(0L, (slice.durationUs / 1000L).coerceAtLeast(0L))
                    secondaryAudioPlayer.setMediaItems(secondaryAudioSlices.map { it.mediaItem }, activeIdx, offsetMs)
                } else {
                    secondaryAudioPlayer.setMediaItems(secondaryAudioSlices.map { it.mediaItem })
                }
                secondaryAudioPlayer.prepare()
                if (isPlaying && activeIdx >= 0) {
                    secondaryAudioPlayer.play()
                }
            }
        }
    }
    LaunchedEffect(voiceoverAudioPlayer, secondaryVoiceoverSignature) {
        if (voiceoverAudioPlayer != null && secondaryVoiceoverSlices.isNotEmpty()) {
            runCatching {
                val activeIdx = secondaryVoiceoverSlices.indexOfFirst { s ->
                    playheadUs >= s.timelineStartUs && playheadUs < s.timelineStartUs + s.durationUs
                }
                if (activeIdx >= 0) {
                    val slice = secondaryVoiceoverSlices[activeIdx]
                    val offsetMs = ((playheadUs - slice.timelineStartUs) / 1000L)
                        .coerceIn(0L, (slice.durationUs / 1000L).coerceAtLeast(0L))
                    voiceoverAudioPlayer.setMediaItems(secondaryVoiceoverSlices.map { it.mediaItem }, activeIdx, offsetMs)
                } else {
                    voiceoverAudioPlayer.setMediaItems(secondaryVoiceoverSlices.map { it.mediaItem })
                }
                voiceoverAudioPlayer.prepare()
                if (isPlaying && activeIdx >= 0) {
                    voiceoverAudioPlayer.play()
                }
            }
        }
    }

    val liveClipSpeed = run {
        val clip = activePlayheadClip ?: selectedClip
        val pts = clip?.speedRampPoints.orEmpty()
        if (clip != null && pts.size >= 2) {
            val dur = TimelineEngine.clipDurationUs(clip).coerceAtLeast(1L)
            val frac = ((playheadUs - clip.timelineStartUs).toFloat() / dur.toFloat()).coerceIn(0f, 1f)
            val sorted = pts.sortedBy { it.positionFraction }
            val idx = sorted.indexOfLast { it.positionFraction <= frac }.coerceIn(0, sorted.lastIndex - 1)
            val p0 = sorted[idx]
            val p1 = sorted[idx + 1]
            val span = (p1.positionFraction - p0.positionFraction).coerceAtLeast(0.001f)
            val t = ((frac - p0.positionFraction) / span).coerceIn(0f, 1f)
            val smoothT = t * t * (3f - 2f * t)
            (p0.speedMultiplier + (p1.speedMultiplier - p0.speedMultiplier) * smoothT).coerceIn(0.25f, 4.0f)
        } else {
            (clip?.speed ?: 1.0f).coerceIn(0.25f, 4.0f)
        }
    }
    val activeSecondaryAudioClip = remember(playbackProject.tracks, nonScrubPlayheadUs) {
        if (nonScrubPlayheadUs < 0L) null
        else playbackProject.tracks
            .filter { (it.type == TrackType.AUDIO || it.type == TrackType.MUSIC || it.type == TrackType.SFX) && !it.muted }
            .flatMap { it.clips }
            .firstOrNull { c ->
                val endUs = c.timelineStartUs + StudioCompositionFactory.clipDurationUs(c)
                nonScrubPlayheadUs in c.timelineStartUs..endUs
            }
    }
    val activeVoiceoverClip = remember(playbackProject.tracks, nonScrubPlayheadUs) {
        if (nonScrubPlayheadUs < 0L) null
        else playbackProject.tracks
            .filter { it.type == TrackType.VOICEOVER && !it.muted }
            .flatMap { it.clips }
            .firstOrNull { c ->
                val endUs = c.timelineStartUs + StudioCompositionFactory.clipDurationUs(c)
                nonScrubPlayheadUs in c.timelineStartUs..endUs
            }
    }
    val voiceoverActiveNow = remember(secondaryVoiceoverSlices, nonScrubPlayheadUs) {
        nonScrubPlayheadUs >= 0L && secondaryVoiceoverSlices.any { s ->
            nonScrubPlayheadUs >= s.timelineStartUs && nonScrubPlayheadUs < s.timelineStartUs + s.durationUs
        }
    }
    val shouldDuckSecondaryNow = voiceoverActiveNow && (activeSecondaryAudioClip?.audioEnhancement?.autoDuckEnabled ?: true)
    val primaryLiveSpec = activePlayheadClip?.audioEnhancement ?: activeAudioSpec
    val secondaryLiveSpec = activeSecondaryAudioClip?.audioEnhancement ?: activeAudioSpec
    val voiceoverLiveSpec = activeVoiceoverClip?.audioEnhancement ?: activeAudioSpec
    val liveVoicePitch = primaryLiveSpec.pitchFactor.coerceIn(0.65f, 1.45f)
    val secondaryVoicePitch = secondaryLiveSpec.pitchFactor.coerceIn(0.65f, 1.45f)
    val voiceoverVoicePitch = voiceoverLiveSpec.pitchFactor.coerceIn(0.65f, 1.45f)

    LaunchedEffect(
        isScrubbing,
        primarySpeechProcessor,
        secondarySpeechProcessor,
        voiceoverSpeechProcessor,
        deepFilterAudioProcessor,
        primaryLiveSpec,
        secondaryLiveSpec,
        voiceoverLiveSpec,
        activePlayheadClip?.id,
        activePlayheadClip?.keyframes,
        activeSecondaryAudioClip?.id,
        activeSecondaryAudioClip?.keyframes,
        activeVoiceoverClip?.id,
        activeVoiceoverClip?.keyframes,
        shouldDuckSecondaryNow,
        audioCompareBypass
    ) {
        if (isScrubbing) return@LaunchedEffect
        primarySpeechProcessor.updateConfig(
            spec = primaryLiveSpec,
            duckingGain = 1.0f,
            bypassNoiseClean = audioCompareBypass,
            clipDurationUs = activePlayheadClip?.let(StudioCompositionFactory::clipDurationUs) ?: 0L,
            clipKeyframes = activePlayheadClip?.keyframes.orEmpty()
        )
        secondarySpeechProcessor.updateConfig(
            spec = secondaryLiveSpec,
            duckingGain = if (shouldDuckSecondaryNow) 0.55f else 1.0f,
            bypassNoiseClean = audioCompareBypass,
            clipDurationUs = activeSecondaryAudioClip?.let(StudioCompositionFactory::clipDurationUs) ?: 0L,
            clipKeyframes = activeSecondaryAudioClip?.keyframes.orEmpty()
        )
        voiceoverSpeechProcessor.updateConfig(
            spec = voiceoverLiveSpec,
            duckingGain = 1.0f,
            bypassNoiseClean = audioCompareBypass,
            clipDurationUs = activeVoiceoverClip?.let(StudioCompositionFactory::clipDurationUs) ?: 0L,
            clipKeyframes = activeVoiceoverClip?.keyframes.orEmpty()
        )
        deepFilterAudioProcessor?.let { df ->
            val enableNeuralLive = primaryLiveSpec.noiseCleanEnabled &&
                primaryLiveSpec.deepFilterEnabled &&
                primaryLiveSpec.forceLiveNeuralPreview &&
                !audioCompareBypass
            df.isEnabled = enableNeuralLive
            df.setStrength(
                DeepFilterAudioProcessor.attenuationDbFromSpec(primaryLiveSpec)
            )
        }
    }

    LaunchedEffect(
        isScrubbing,
        player,
        secondaryAudioPlayer,
        voiceoverAudioPlayer,
        liveClipSpeed,
        liveVoicePitch,
        activeSecondaryAudioClip?.speed,
        secondaryVoicePitch,
        activeVoiceoverClip?.speed,
        voiceoverVoicePitch
    ) {
        if (isScrubbing) return@LaunchedEffect
        runCatching {
            player?.playbackParameters = PlaybackParameters(liveClipSpeed, liveVoicePitch)
            secondaryAudioPlayer?.playbackParameters = PlaybackParameters(
                (activeSecondaryAudioClip?.speed ?: 1f).coerceIn(0.25f, 4f),
                secondaryVoicePitch
            )
            voiceoverAudioPlayer?.playbackParameters = PlaybackParameters(
                (activeVoiceoverClip?.speed ?: 1f).coerceIn(0.25f, 4f),
                voiceoverVoicePitch
            )
        }
    }

    LaunchedEffect(
        secondaryAudioPlayer,
        secondaryAudioUseStockFallback,
        voiceoverAudioPlayer,
        voiceoverAudioUseStockFallback,
        playbackProject.tracks,
        activeSecondaryAudioClip?.id,
        activeVoiceoverClip?.id,
        shouldDuckSecondaryNow,
        nonScrubPlayheadUs,
        isPlaying,
        isScrubbing
    ) {
        if (isScrubbing) return@LaunchedEffect
        val hasUnmutedAudioTrack = playbackProject.tracks.any {
            (it.type == TrackType.AUDIO || it.type == TrackType.MUSIC || it.type == TrackType.SFX) && !it.muted
        }
        val secondaryPlayerVol = when {
            !hasUnmutedAudioTrack || activeSecondaryAudioClip?.audioEnhancement?.muted == true -> 0f
            !secondaryAudioUseStockFallback -> 1f
            activeSecondaryAudioClip != null -> {
                val durUs = StudioCompositionFactory.clipDurationUs(activeSecondaryAudioClip)
                val localUs = (playheadUs - activeSecondaryAudioClip.timelineStartUs).coerceIn(0L, durUs)
                (MotionCurveEvaluator.evaluateAudioEnvelopeVolumeAt(activeSecondaryAudioClip, localUs, durUs) *
                    if (shouldDuckSecondaryNow) 0.55f else 1f).coerceIn(0f, 1f)
            }
            else -> if (shouldDuckSecondaryNow) 0.55f else 1f
        }
        runCatching { secondaryAudioPlayer?.volume = secondaryPlayerVol }

        val hasUnmutedVoTrack = playbackProject.tracks.any { it.type == TrackType.VOICEOVER && !it.muted }
        val voPlayerVol = when {
            !hasUnmutedVoTrack || activeVoiceoverClip?.audioEnhancement?.muted == true -> 0f
            !voiceoverAudioUseStockFallback -> 1f
            activeVoiceoverClip != null -> {
                val durUs = StudioCompositionFactory.clipDurationUs(activeVoiceoverClip)
                val localUs = (playheadUs - activeVoiceoverClip.timelineStartUs).coerceIn(0L, durUs)
                MotionCurveEvaluator.evaluateAudioEnvelopeVolumeAt(activeVoiceoverClip, localUs, durUs)
                    .coerceIn(0f, 1f)
            }
            else -> 1f
        }
        runCatching { voiceoverAudioPlayer?.volume = voPlayerVol }
    }

    LaunchedEffect(
        player,
        secondaryAudioPlayer,
        secondaryAudioSignature,
        voiceoverAudioPlayer,
        secondaryVoiceoverSignature,
        isPlaying,
        isVisualTimelinePureVideo,
        previewPlaylistSignature,
        playerErrorOccurred,
        timelineSnapshot.totalDurationUs
    ) {
        if (!isPlaying) {
            if (player?.playWhenReady == true || player?.isPlaying == true) {
                runCatching { player.pause() }
            }
            runCatching { secondaryAudioPlayer?.pause() }
            runCatching { voiceoverAudioPlayer?.pause() }
            return@LaunchedEffect
        }
        val totalUs = timelineSnapshot.totalDurationUs
        if (totalUs <= 0L) {
            isPlaying = false
            runCatching { player?.pause() }
            runCatching { secondaryAudioPlayer?.pause() }
            runCatching { voiceoverAudioPlayer?.pause() }
            return@LaunchedEffect
        }
        if (isVisualTimelinePureVideo && player != null && !playerErrorOccurred && previewSlices.isNotEmpty()) {
            if (player.isScrubbingModeEnabled) {
                runCatching { player.isScrubbingModeEnabled = false }
            }
            if (player.playbackState == Player.STATE_ENDED || playheadUs >= totalUs - 20_000L) {
                runCatching { player.seekTo(0, 0L) }
                playheadUs = 0L
            }
            if (!player.playWhenReady) {
                runCatching { player.play() }
            }
            val minFrameIntervalNs = if (previewFrameRateCap <= 30) 32_000_000L else 0L
            var lastEmitFrameNs = 0L
            while (isPlaying && !playerErrorOccurred) {
                val frameNs = withFrameNanos { it }
                if (minFrameIntervalNs > 0L && (frameNs - lastEmitFrameNs) < minFrameIntervalNs) {
                    continue
                }
                lastEmitFrameNs = frameNs
                val slicesNow = previewSlices
                if (slicesNow.isEmpty()) break
                val idx = runCatching { player.currentMediaItemIndex }.getOrDefault(0).coerceIn(0, slicesNow.lastIndex)
                val slice = slicesNow[idx]
                val posUs = (runCatching { player.currentPosition }.getOrDefault(0L).coerceAtLeast(0L)) * 1000L
                val currentPlayhead = (slice.timelineStartUs + posUs.coerceIn(0L, slice.durationUs))
                    .coerceIn(0L, totalUs)
                val reachedEnd = player.playbackState == Player.STATE_ENDED ||
                    (idx >= slicesNow.lastIndex && posUs >= slice.durationUs - 16_000L && currentPlayhead >= totalUs - 16_000L)
                if (reachedEnd) {
                    playheadUs = totalUs
                    isPlaying = false
                    runCatching { player.pause() }
                    runCatching { secondaryAudioPlayer?.pause() }
                    runCatching { voiceoverAudioPlayer?.pause() }
                    break
                }
                playheadUs = currentPlayhead
                syncAuxiliaryPlayerToPlayhead(secondaryAudioPlayer, secondaryAudioSlices, currentPlayhead, true)
                syncAuxiliaryPlayerToPlayhead(voiceoverAudioPlayer, secondaryVoiceoverSlices, currentPlayhead, true)
            }
        } else {
            if (player?.isScrubbingModeEnabled == true) {
                runCatching { player.isScrubbingModeEnabled = false }
            }
            var lastFrameNs = 0L
            var lastSyncedSliceIdx = -1
            while (isPlaying) {
                if (player != null && !playerErrorOccurred && previewSlices.isNotEmpty()) {
                    val sliceIdx = previewSlices.indexOfFirst { s ->
                        playheadUs >= s.timelineStartUs && playheadUs < s.timelineStartUs + s.durationUs
                    }
                    if (sliceIdx >= 0) {
                        val slice = previewSlices[sliceIdx]
                        val targetOffsetMs = ((playheadUs - slice.timelineStartUs) / 1000L).coerceAtLeast(0L)
                        val driftMs = abs(player.currentPosition - targetOffsetMs)
                        if (player.currentMediaItemIndex != sliceIdx || lastSyncedSliceIdx != sliceIdx) {
                            lastSyncedSliceIdx = sliceIdx
                            runCatching { player.seekTo(sliceIdx, targetOffsetMs) }
                        } else if (player.playbackState == Player.STATE_READY && driftMs > 650L) {
                            runCatching { player.seekTo(sliceIdx, targetOffsetMs) }
                        }
                        if (!player.playWhenReady) {
                            runCatching { player.play() }
                        }
                    } else {
                        lastSyncedSliceIdx = -1
                        if (player.playWhenReady || player.isPlaying) {
                            runCatching { player.pause() }
                        }
                    }
                }
                syncAuxiliaryPlayerToPlayhead(secondaryAudioPlayer, secondaryAudioSlices, playheadUs, true)
                syncAuxiliaryPlayerToPlayhead(voiceoverAudioPlayer, secondaryVoiceoverSlices, playheadUs, true)
                val nowNs = withFrameNanos { it }
                if (lastFrameNs == 0L) {
                    lastFrameNs = nowNs
                    continue
                }
                val deltaUs = ((nowNs - lastFrameNs) / 1000L).coerceIn(1_000L, 120_000L)
                lastFrameNs = nowNs
                val nextUs = playheadUs + deltaUs
                if (nextUs >= totalUs) {
                    playheadUs = totalUs
                    isPlaying = false
                    runCatching { player?.pause() }
                    runCatching { secondaryAudioPlayer?.pause() }
                    runCatching { voiceoverAudioPlayer?.pause() }
                } else {
                    playheadUs = nextUs
                }
            }
        }
    }

    fun pausePlaybackForScrub() {
        if (isPlaying) {
            isPlaying = false
        }
        runCatching {
            if (player != null) {
                player.playWhenReady = false
                player.pause()
            }
        }
        runCatching {
            if (secondaryAudioPlayer != null) {
                secondaryAudioPlayer.playWhenReady = false
                secondaryAudioPlayer.pause()
            }
        }
        runCatching {
            if (voiceoverAudioPlayer != null) {
                voiceoverAudioPlayer.playWhenReady = false
                voiceoverAudioPlayer.pause()
            }
        }
    }

    // While the user holds their finger still mid-scrub, sharpen any coalesced frame to exact precision.
    LaunchedEffect(isScrubbing, player, playerErrorOccurred) {
        if (!isScrubbing || player == null || playerErrorOccurred) return@LaunchedEffect
        while (isScrubbing) {
            delay(36L)
            val flushDecision = scrubbingEngine.flushPendingIfIdle() ?: continue
            runCatching {
                if (flushDecision.tierChanged) {
                    player.scrubbingModeParameters = StudioScrubbingEngine.buildScrubbingModeParameters(
                        flushDecision.fractionalTolerance
                    )
                }
                if (!player.isScrubbingModeEnabled) {
                    player.isScrubbingModeEnabled = true
                }
                player.seekTo(flushDecision.targetSliceIdx, flushDecision.targetOffsetMs)
            }
        }
    }

    /**
     * Activates Media3 native Scrubbing Mode with audio/text/metadata tracks disabled,
     * boosted codec operating rate, GOP skip optimizations, and velocity-adaptive tolerance.
     */
    fun beginScrubbing() {
        pausePlaybackForScrub()
        isScrubbing = true
        scrubbingEngine.begin(playheadUs)
        if (player != null && !playerErrorOccurred) {
            runCatching {
                player.scrubbingModeParameters = StudioScrubbingEngine.buildScrubbingModeParameters(null)
                if (!player.isScrubbingModeEnabled) {
                    player.isScrubbingModeEnabled = true
                }
            }
        }
    }

    /**
     * Live frame-paced, velocity- and direction-adaptive scrub seek while the user drags
     * the timeline, playhead, or trim edge. Keeps slow forward drags frame-exact while giving
     * backward drags and fast flings tight sync-point tolerance so MediaCodec never stalls or freezes.
     */
    fun scrubToUs(targetUs: Long) {
        if (!isScrubbing) {
            beginScrubbing()
        }
        val totalUs = timelineSnapshot.totalDurationUs.coerceAtLeast(0L)
        val clamped = targetUs.coerceIn(0L, totalUs)
        playheadUs = clamped
        if (player == null || playerErrorOccurred || previewSlices.isEmpty()) return

        val activeIdx = previewSlices.indexOfFirst { s ->
            clamped >= s.timelineStartUs && clamped < s.timelineStartUs + s.durationUs
        }
        val targetIdx = if (activeIdx >= 0) {
            activeIdx
        } else if (isVisualTimelinePureVideo) {
            previewSlices.indexOfLast { it.timelineStartUs <= clamped }.coerceAtLeast(0)
        } else {
            -1
        }
        if (targetIdx < 0) return

        val slice = previewSlices[targetIdx]
        val offsetMs = ((clamped - slice.timelineStartUs) / 1000L)
            .coerceIn(0L, (slice.durationUs / 1000L).coerceAtLeast(0L))

        val decision = scrubbingEngine.evaluateScrub(
            targetUs = clamped,
            sliceIdx = targetIdx,
            offsetMs = offsetMs,
            sliceDurationUs = slice.durationUs
        )
        if (!decision.shouldDispatch) return

        runCatching {
            if (decision.tierChanged) {
                player.scrubbingModeParameters = StudioScrubbingEngine.buildScrubbingModeParameters(
                    decision.fractionalTolerance
                )
            }
            if (!player.isScrubbingModeEnabled) {
                player.isScrubbingModeEnabled = true
            }
            player.seekTo(decision.targetSliceIdx, decision.targetOffsetMs)
        }
    }

    /**
     * Exits Scrubbing Mode and performs ONE exact settle seek only when needed,
     * eliminating finger-lift frame jumps while guaranteeing a frame-accurate resting preview.
     */
    fun endScrubbing(finalUs: Long) {
        val clamped = finalUs.coerceIn(0L, timelineSnapshot.totalDurationUs.coerceAtLeast(0L))
        playheadUs = clamped
        val targetIdx = if (previewSlices.isNotEmpty()) {
            val activeIdx = previewSlices.indexOfFirst { s ->
                clamped >= s.timelineStartUs && clamped < s.timelineStartUs + s.durationUs
            }
            if (activeIdx >= 0) {
                activeIdx
            } else if (isVisualTimelinePureVideo) {
                previewSlices.indexOfLast { it.timelineStartUs <= clamped }.coerceAtLeast(0)
            } else {
                -1
            }
        } else {
            -1
        }
        val offsetMs = if (targetIdx >= 0) {
            val slice = previewSlices[targetIdx]
            ((clamped - slice.timelineStartUs) / 1000L)
                .coerceIn(0L, (slice.durationUs / 1000L).coerceAtLeast(0L))
        } else {
            -1L
        }
        val needsFinalExactSeek = scrubbingEngine.endAndNeedsFinalExactSeek(targetIdx, offsetMs)
        if (player != null && !playerErrorOccurred) {
            runCatching {
                player.scrubbingModeParameters = StudioScrubbingEngine.buildScrubbingModeParameters(null)
                if (player.isScrubbingModeEnabled) {
                    player.isScrubbingModeEnabled = false
                }
                player.playWhenReady = false
                player.pause()
            }
            if (needsFinalExactSeek && targetIdx >= 0 && offsetMs >= 0L) {
                runCatching { player.seekTo(targetIdx, offsetMs) }
            }
        }
        isScrubbing = false
        syncAuxiliaryPlayerToPlayhead(secondaryAudioPlayer, secondaryAudioSlices, clamped, false)
        syncAuxiliaryPlayerToPlayhead(voiceoverAudioPlayer, secondaryVoiceoverSlices, clamped, false)
        onPlayheadChanged(clamped)
        timelineViewModel.updatePlaybackPosition(clamped, project.subtitles)
    }

    fun seekToUs(targetUs: Long, pausePlayback: Boolean = true) {
        if (pausePlayback) {
            pausePlaybackForScrub()
        }
        if (isScrubbing) {
            isScrubbing = false
            scrubbingEngine.reset()
            runCatching {
                player?.scrubbingModeParameters = StudioScrubbingEngine.buildScrubbingModeParameters(null)
                player?.isScrubbingModeEnabled = false
            }
        }
        val clamped = targetUs.coerceIn(0L, timelineSnapshot.totalDurationUs.coerceAtLeast(0L))
        playheadUs = clamped
        val shouldKeepPlaying = !pausePlayback && isPlaying
        if (player != null && !playerErrorOccurred && previewSlices.isNotEmpty()) {
            val activeIdx = previewSlices.indexOfFirst { s ->
                clamped >= s.timelineStartUs && clamped < s.timelineStartUs + s.durationUs
            }
            val targetIdx = if (activeIdx >= 0) {
                activeIdx
            } else if (isVisualTimelinePureVideo) {
                previewSlices.indexOfLast { it.timelineStartUs <= clamped }.coerceAtLeast(0)
            } else {
                -1
            }
            if (targetIdx >= 0) {
                val slice = previewSlices[targetIdx]
                val offsetMs = ((clamped - slice.timelineStartUs) / 1000L)
                    .coerceIn(0L, (slice.durationUs / 1000L).coerceAtLeast(0L))
                runCatching {
                    if (!shouldKeepPlaying) {
                        player.playWhenReady = false
                        player.pause()
                    }
                    player.seekTo(targetIdx, offsetMs)
                }
            } else if (player.playWhenReady || player.isPlaying) {
                runCatching { player.pause() }
            }
        }
        syncAuxiliaryPlayerToPlayhead(secondaryAudioPlayer, secondaryAudioSlices, clamped, shouldKeepPlaying)
        syncAuxiliaryPlayerToPlayhead(voiceoverAudioPlayer, secondaryVoiceoverSlices, clamped, shouldKeepPlaying)
    }

    fun togglePlayPause() {
        KimoHaptics.performPrimaryAction(view, hapticsEnabled)
        if (isScrubbing) {
            isScrubbing = false
            scrubbingEngine.reset()
            runCatching {
                player?.scrubbingModeParameters = StudioScrubbingEngine.buildScrubbingModeParameters(null)
                player?.isScrubbingModeEnabled = false
            }
        }
        if (isPlaying) {
            isPlaying = false
            runCatching { player?.pause() }
            runCatching { secondaryAudioPlayer?.pause() }
            runCatching { voiceoverAudioPlayer?.pause() }
        } else {
            val totalUs = timelineSnapshot.totalDurationUs
            if (totalUs <= 0L) return
            if (playheadUs >= totalUs - 60_000L ||
                player?.playbackState == Player.STATE_ENDED
            ) {
                seekToUs(0L, true)
            }
            isPlaying = true
            if (isVisualTimelinePureVideo && hardwarePlayerActive) {
                runCatching {
                    player.isScrubbingModeEnabled = false
                    player.play()
                }
            }
            syncAuxiliaryPlayerToPlayhead(secondaryAudioPlayer, secondaryAudioSlices, playheadUs, true)
            syncAuxiliaryPlayerToPlayhead(voiceoverAudioPlayer, secondaryVoiceoverSlices, playheadUs, true)
        }
    }

    val effectiveVisualClip = remember(selectedClip, selectedTrackType, activePlayheadClip, project.tracks) {
        if (selectedClip != null && selectedTrackType != null && (selectedTrackType.isVisualTrack || selectedTrackType == TrackType.TEXT)) {
            selectedClip
        } else {
            activePlayheadClip
                ?: project.tracks.firstOrNull { (it.type.isVisualTrack || it.type == TrackType.TEXT) && it.clips.isNotEmpty() }?.clips?.firstOrNull()
        }
    }

    val leadVisualAsset = remember(project.assets) {
        project.assets.firstOrNull { it.mediaType != MediaType.AUDIO }
    }
    val activePreviewAsset = remember(effectiveVisualClip?.assetId, project.assets, leadVisualAsset) {
        project.assets.firstOrNull { it.id == effectiveVisualClip?.assetId }
            ?.takeIf { it.mediaType != MediaType.AUDIO }
            ?: leadVisualAsset
    }
    val activeThumbPath = remember(activePreviewAsset?.id, thumbnailsByAssetId) {
        activePreviewAsset?.let { thumbnailsByAssetId[it.id]?.firstOrNull() }
    }
    val activeSourceTimeUs = remember(effectiveVisualClip, playheadUs) {
        val clip = effectiveVisualClip
        if (clip != null) {
            val localUs = (playheadUs - clip.timelineStartUs).coerceAtLeast(0L)
            (clip.sourceStartUs + localUs).coerceAtLeast(0L)
        } else {
            playheadUs.coerceAtLeast(0L)
        }
    }
    val needsLiveBitmapPreview = !isPlaying && !isScrubbing && activeTool in setOf(
        StudioToolOption.MOTION,
        StudioToolOption.LOOKS,
        StudioToolOption.COLOR,
        StudioToolOption.TRANSFORM
    )
    val liveClipPreviewBitmap = rememberStudioLivePreviewBitmap(
        asset = activePreviewAsset,
        sourceTimeUs = activeSourceTimeUs,
        fallbackThumbPath = activeThumbPath,
        enabled = needsLiveBitmapPreview
    )

    val leadPreviewModel: Any? = remember(leadVisualAsset, thumbnailsByAssetId, liveClipPreviewBitmap) {
        val thumb = leadVisualAsset?.let { thumbnailsByAssetId[it.id]?.firstOrNull() }
            ?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
        if (leadVisualAsset?.mediaType == MediaType.IMAGE) {
            leadVisualAsset.localPath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
                ?: thumb
                ?: leadVisualAsset.uri.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
        } else {
            thumb ?: liveClipPreviewBitmap
        }
    }

    val selectedClipPreviewModel: Any? = remember(
        activePreviewAsset,
        activeThumbPath,
        liveClipPreviewBitmap,
        leadPreviewModel
    ) {
        val thumbFile = activeThumbPath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
        when {
            liveClipPreviewBitmap != null -> liveClipPreviewBitmap
            activePreviewAsset?.mediaType == MediaType.IMAGE -> {
                activePreviewAsset.localPath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
                    ?: thumbFile
                    ?: activePreviewAsset.uri.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
            }
            thumbFile != null -> thumbFile
            else -> leadPreviewModel
        }
    }

    val coverPreviewModel: Any? = remember(
        project.projectThumbnailPath,
        project.exportThumbnailPath,
        leadPreviewModel
    ) {
        val projectThumb = project.projectThumbnailPath
            ?.let { File(it) }
            ?.takeIf { it.exists() && it.length() > 0L }
        val exportThumb = project.exportThumbnailPath
            ?.let { File(it) }
            ?.takeIf { it.exists() && it.length() > 0L }
        projectThumb ?: exportThumb ?: leadPreviewModel
    }

    return StudioPlaybackController(
        player = player,
        hardwarePlayerActive = hardwarePlayerActive,
        playheadUs = playheadUs,
        isPlaying = isPlaying,
        isScrubbing = isScrubbing,
        notesDraft = notesDraft,
        noiseCleanEnabled = noiseCleanEnabled,
        noisePreset = noisePreset,
        activeAudioSpec = activeAudioSpec,
        assetMap = assetMap,
        timelineSnapshot = timelineSnapshot,
        selectedTrack = selectedTrack,
        selectedClip = selectedClip,
        selectedTrackType = selectedTrackType,
        effectiveVisualClip = effectiveVisualClip,
        activeSubtitleCue = activeSubtitleCue,
        isLiveVoiceRecording = isLiveVoiceRecording,
        leadPreviewModel = leadPreviewModel,
        selectedClipPreviewModel = selectedClipPreviewModel,
        coverPreviewModel = coverPreviewModel,
        onNotesDraftChange = { notesDraft = it },
        onNoiseCleanStateChange = { enabled, preset ->
            noiseCleanEnabled = enabled
            noisePreset = preset
        },
        onUpdateNoiseFromAudioSpec = { spec ->
            noiseCleanEnabled = spec.noiseCleanEnabled
            noisePreset = spec.preset
        },
        onPausePlayback = { player?.pause() },
        onPausePlaybackForScrub = ::pausePlaybackForScrub,
        onScrubStart = ::beginScrubbing,
        onScrubToUs = ::scrubToUs,
        onScrubEnd = ::endScrubbing,
        onSeekToUs = ::seekToUs,
        onTogglePlayPause = ::togglePlayPause,
        onStartPreviewClipPlayback = { clipStartUs ->
            seekToUs(clipStartUs, true)
            if (!isPlaying) {
                isPlaying = true
                if (isVisualTimelinePureVideo && hardwarePlayerActive) {
                    runCatching {
                        player.isScrubbingModeEnabled = false
                        player.play()
                    }
                }
            }
        },
        onPrepareForExportOrSearch = {
            isScrubbing = false
            runCatching {
                player?.isScrubbingModeEnabled = false
                player?.pause()
            }
            isPlaying = false
        }
    )
}

private fun syncAuxiliaryPlayerToPlayhead(
    auxPlayer: ExoPlayer?,
    slices: List<PreviewPlaybackSlice>,
    targetUs: Long,
    shouldPlay: Boolean
) {
    if (auxPlayer == null || slices.isEmpty()) return
    val sliceIdx = slices.indexOfFirst { s ->
        targetUs >= s.timelineStartUs && targetUs < s.timelineStartUs + s.durationUs
    }
    if (sliceIdx >= 0) {
        val slice = slices[sliceIdx]
        val offsetMs = ((targetUs - slice.timelineStartUs) / 1000L)
            .coerceIn(0L, (slice.durationUs / 1000L).coerceAtLeast(0L))
        val state = auxPlayer.playbackState
        val isChangingItem = auxPlayer.currentMediaItemIndex != sliceIdx
        val driftMs = abs(auxPlayer.currentPosition - offsetMs)
        if (state == Player.STATE_IDLE) {
            runCatching {
                auxPlayer.seekTo(sliceIdx, offsetMs)
                auxPlayer.prepare()
            }
        } else if (isChangingItem || state == Player.STATE_ENDED) {
            runCatching { auxPlayer.seekTo(sliceIdx, offsetMs) }
        } else if (state == Player.STATE_READY) {
            val thresholdMs = if (shouldPlay) 420L else 180L
            if (driftMs > thresholdMs) {
                runCatching { auxPlayer.seekTo(sliceIdx, offsetMs) }
            }
        }
        if (shouldPlay && !auxPlayer.playWhenReady) {
            runCatching { auxPlayer.play() }
        } else if (!shouldPlay && (auxPlayer.playWhenReady || auxPlayer.isPlaying)) {
            runCatching { auxPlayer.pause() }
        }
    } else if (auxPlayer.playWhenReady || auxPlayer.isPlaying) {
        runCatching { auxPlayer.pause() }
    }
}

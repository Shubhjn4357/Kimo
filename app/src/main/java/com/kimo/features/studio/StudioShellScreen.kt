package com.kimo.features.studio

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import com.kimo.core.model.MediaType
import java.io.File
import com.kimo.R
import com.kimo.core.ai.AiAnalysisMode
import com.kimo.core.ai.AiAnalysisUiState
import com.kimo.core.ai.MediaAnalysisResult
import com.kimo.core.ai.SmartClipSuggestion
import com.kimo.core.asr.AsrEngineMode
import com.kimo.core.asr.AsrLanguage
import com.kimo.core.asr.AsrUiState
import com.kimo.core.audio.KimoSpeechAudioProcessor
import com.kimo.core.audio.VoiceoverLanguage
import com.kimo.core.audio.VoiceoverUiState
import com.kimo.core.export.DeviceCodecProfile
import com.kimo.core.export.ExportRenderProfile
import com.kimo.core.export.ExportState
import com.kimo.core.model.AspectRatioPreset
import com.kimo.core.model.AudioEnhancementSpec
import com.kimo.core.model.BrandKitSpec
import com.kimo.core.model.EasingSpec
import com.kimo.core.model.KeyframeProperty
import com.kimo.core.model.NoiseCleanPreset
import com.kimo.core.model.SubtitleStyleSpec
import com.kimo.core.model.TrackType
import com.kimo.core.model.TransformSpec
import com.kimo.core.model.VoiceCharacterPreset
import com.kimo.core.motion.MotionPresetId
import com.kimo.core.motion.VisualEffectPresetId
import com.kimo.core.playback.StudioCompositionFactory
import com.kimo.core.storage.BrandKitRepository
import com.kimo.core.subtitles.SubtitleTemplatePreset
import com.kimo.core.translation.SubtitleDisplayMode
import com.kimo.core.translation.TranslationEngineMode
import com.kimo.core.translation.TranslationLanguage
import com.kimo.core.translation.TranslationUiState
import com.kimo.design.components.StudioAlertDialog
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.components.StudioExpressiveButtonGroup
import com.kimo.design.components.StudioIconButton
import com.kimo.design.components.StudioNotificationBanner
import com.kimo.design.components.StudioPrimaryPillButton
import com.kimo.design.components.StudioSecondaryButton
import com.kimo.design.components.StudioSelectableChip
import com.kimo.design.components.StudioSettingSwitchRow
import com.kimo.design.components.StudioSurfaceCard
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoPalette
import com.kimo.design.tokens.KimoSpacing
import com.kimo.features.ProjectLoadState
import com.kimo.features.StudioNotificationMessage
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

@OptIn(UnstableApi::class)
@Composable
fun StudioShellScreen(
    projectId: String,
    projectState: ProjectLoadState,
    thumbnailsByAssetId: Map<String, List<String>>,
    missingAssetIds: Set<String>,
    selectedTrackId: String?,
    selectedClipId: String?,
    canUndo: Boolean,
    canRedo: Boolean,
    timelineZoom: Float,
    notification: StudioNotificationMessage?,
    exportState: ExportState,
    deviceCodecProfile: DeviceCodecProfile,
    aiAnalysisMode: AiAnalysisMode,
    aiAnalysisState: AiAnalysisUiState,
    asrMode: AsrEngineMode,
    asrLanguage: AsrLanguage,
    asrState: AsrUiState,
    translationMode: TranslationEngineMode,
    targetTranslationLanguage: TranslationLanguage,
    subtitleDisplayMode: SubtitleDisplayMode,
    translationState: TranslationUiState,
    voiceoverState: VoiceoverUiState,
    defaultNoiseCleanEnabled: Boolean,
    defaultNoiseCleanPreset: NoiseCleanPreset,
    defaultBrandKit: BrandKitSpec,
    hapticsEnabled: Boolean,
    onLoadProject: (String) -> Unit,
    onBack: () -> Unit,
    onOpenBulkUploadInline: (trackId: String?) -> Unit,
    onOpenBulkUploadStack: (insertAtUs: Long) -> Unit,
    onRelinkAsset: (String, Uri) -> Unit,
    onRenameProject: (String, String) -> Unit,
    onUpdateAspect: (AspectRatioPreset) -> Unit,
    onUpdateCustomAspect: (Int, Int) -> Unit,
    onUpdateNotes: (String) -> Unit,
    onUpdateNoiseClean: (Boolean, NoiseCleanPreset) -> Unit,
    onUpdateAudioEnhancement: (AudioEnhancementSpec) -> Unit,
    onUpdateTrackVolume: (String, Float) -> Unit,
    onGenerateVoiceover: (String, VoiceoverLanguage, Float, Float, Long, Boolean, VoiceCharacterPreset) -> Unit,
    onSelectClip: (String?, String?) -> Unit,
    onTimelineZoomChange: (Float) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onMoveClip: (String, String, Long, Long) -> Boolean,
    onMoveClipAcrossTracks: (String, String, String, Long, Boolean, Long) -> Boolean,
    onReorderClipInTrack: (String, Int, Int) -> Unit,
    onTrimClipStart: (String, String, Long, Long) -> Unit,
    onTrimClipEnd: (String, String, Long, Long) -> Unit,
    onSplitAtPlayhead: (Long) -> Boolean,
    onDuplicateSelectedClip: () -> Unit,
    onDeleteSelectedClip: () -> Unit,
    onDeleteClipById: (String, String) -> Unit,
    onUpdateSelectedClipLabel: (String) -> Unit,
    onUpdateSelectedClipSpeed: (Float) -> Unit,
    onAddTextOverlay: (String, Long) -> Unit,
    onBeginTransformEdit: () -> Unit,
    onUpdateSelectedTransform: (TransformSpec, Boolean) -> Unit,
    onResetSelectedTransform: () -> Unit,
    onToggleTrackVisibility: (String) -> Unit,
    onToggleTrackMute: (String) -> Unit,
    onToggleTrackLock: (String) -> Unit,
    onApplyMotionPreset: (MotionPresetId) -> Unit,
    onAddKeyframeAtPlayhead: (Long, KeyframeProperty, Float, EasingSpec) -> Unit,
    onRemoveKeyframesNearPlayhead: (Long) -> Unit,
    onUpdateSelectedClipEasing: (EasingSpec, String) -> Unit,
    onToggleVisualEffect: (VisualEffectPresetId) -> Unit,
    onUpdateVisualEffectIntensity: (String, Float) -> Unit,
    onApplyBrandKit: (BrandKitSpec, Boolean, Boolean, Long) -> Unit,
    onImportBrandLogo: (Uri, BrandKitSpec, (BrandKitSpec) -> Unit) -> Unit,
    onSetAiAnalysisMode: (AiAnalysisMode) -> Unit,
    onRunAiAnalysis: (Boolean) -> Unit,
    onApplyAiSmartFraming: (MediaAnalysisResult) -> Unit,
    onApplyAiSmartCut: (SmartClipSuggestion, (Long) -> Unit) -> Unit,
    onSetAsrMode: (AsrEngineMode) -> Unit,
    onSetAsrLanguage: (AsrLanguage) -> Unit,
    onGenerateSubtitles: (Boolean) -> Unit,
    onAddManualSubtitleCue: (Long, Long, String) -> Unit,
    onImportSubtitleCues: (List<com.kimo.core.model.SubtitleCue>) -> Unit = {},
    onUpdateSubtitleCue: (String, String, Long, Long) -> Unit,
    onDeleteSubtitleCue: (String) -> Unit,
    onSetTranslationMode: (TranslationEngineMode) -> Unit,
    onSetTargetTranslationLanguage: (TranslationLanguage) -> Unit,
    onSetSubtitleDisplayMode: (SubtitleDisplayMode) -> Unit,
    onTranslateSubtitles: (Boolean) -> Unit,
    onUpdateSubtitleCueTranslation: (String, String?) -> Unit,
    onClearSubtitleTranslations: () -> Unit,
    onUpdateSubtitleStyle: (SubtitleStyleSpec) -> Unit,
    onApplySubtitlePreset: (SubtitleTemplatePreset) -> Unit,
    onShowStudioNotification: (String, com.kimo.design.components.StudioNotificationType) -> Unit,
    onStartMp4Export: (ExportRenderProfile) -> Unit,
    onCancelMp4Export: () -> Unit,
    onResetExportState: () -> Unit,
    onSaveExportToGallery: (String) -> Unit,
    onBuildShareIntent: (String) -> Intent?,
    shrutiModelInstalled: Boolean = false,
    translationModelInstalled: Boolean = false,
    onOpenAsrModelDownload: () -> Unit = {},
    onOpenTranslationModelDownload: () -> Unit = {},
    onPlayheadChanged: (Long) -> Unit = {},
    onDismissNotification: () -> Unit
) {
    val view = LocalView.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var isFullscreenPreview by rememberSaveable { mutableStateOf(false) }
    BackHandler {
        if (isFullscreenPreview) {
            isFullscreenPreview = false
        } else {
            onBack()
        }
    }

    LaunchedEffect(projectId) {
        onLoadProject(projectId)
    }

    LaunchedEffect(notification) {
        if (notification != null) {
            delay(3000L)
            onDismissNotification()
        }
    }

    var showRenameDialog by remember { mutableStateOf(false) }
    var renameInput by rememberSaveable { mutableStateOf("") }
    var showAddTextDialog by remember { mutableStateOf(false) }
    var addTextInput by rememberSaveable { mutableStateOf("") }
    var showCustomAspectDialog by remember { mutableStateOf(false) }
    var customWidthInput by rememberSaveable { mutableStateOf("1080") }
    var customHeightInput by rememberSaveable { mutableStateOf("1920") }
    var showDeleteClipConfirm by remember { mutableStateOf(false) }
    var showExportDrawer by remember { mutableStateOf(false) }
    var showBrandKitDrawer by remember { mutableStateOf(false) }
    var showAiAnalyzeDrawer by remember { mutableStateOf(false) }
    var showSubtitlesDrawer by remember { mutableStateOf(false) }
    var showAudioVoiceoverDrawer by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }

    val timelineViewModel: MultiTrackTimelineViewModel = viewModel()
    val timelineUiState by timelineViewModel.uiState.collectAsStateWithLifecycle()
    var relinkTargetAssetId by remember { mutableStateOf<String?>(null) }

    // Floating tool overlay state + asset-context toggle
    var activeTool by rememberSaveable { mutableStateOf<StudioToolOption?>(null) }
    var forceGlobalTools by rememberSaveable { mutableStateOf(false) }

    // Whenever user selects a new clip, default back to that asset's contextual toolset
    LaunchedEffect(selectedClipId) {
        if (selectedClipId != null) {
            forceGlobalTools = false
        }
    }

    val relinkLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val targetId = relinkTargetAssetId
        relinkTargetAssetId = null
        if (uri != null && targetId != null) {
            onRelinkAsset(targetId, uri)
        }
    }

    val relinkFallbackLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        val targetId = relinkTargetAssetId
        relinkTargetAssetId = null
        if (uri != null && targetId != null) {
            onRelinkAsset(targetId, uri)
        }
    }

    // Zero contentWindowInsets so Scaffold never adds a double top whitespace gap above header
    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        when (projectState) {
            ProjectLoadState.Idle, ProjectLoadState.Loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .statusBarsPadding(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }

            is ProjectLoadState.Error -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .statusBarsPadding()
                        .padding(KimoSpacing.lg),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = projectState.message,
                        style = MaterialTheme.typography.titleMedium,
                        color = KimoPalette.ErrorCoral
                    )
                    Spacer(modifier = Modifier.height(KimoSpacing.md))
                    StudioSelectableChip(
                        label = "Back to Create Hub",
                        selected = true,
                        onClick = onBack,
                        testTag = "studio_error_back"
                    )
                }
            }

            is ProjectLoadState.Ready -> {
                val project = projectState.project
                val hasAnyMediaOrClip = remember(project.assets, project.tracks) {
                    project.assets.isNotEmpty() || project.tracks.any { it.clips.isNotEmpty() }
                }

                // Strictly prevent loading the timeline editor without any uploaded file
                if (!hasAnyMediaOrClip) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                            .padding(innerPadding)
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .padding(KimoSpacing.lg),
                        contentAlignment = Alignment.Center
                    ) {
                        StudioSurfaceCard(
                            modifier = Modifier
                                .widthIn(max = 460.dp)
                                .fillMaxWidth()
                                .testTag("studio_media_required_gate")
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(KimoSpacing.sm),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = KimoSpacing.sm)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AddPhotoAlternate,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(44.dp)
                                )
                                Text(
                                    text = "Upload Media to Open Editor",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = "Add at least one video, photo, or audio file before entering the multi-track timeline editor.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                StudioPrimaryPillButton(
                                    text = "Upload Media Files",
                                    leadingIcon = Icons.Default.AddPhotoAlternate,
                                    onClick = { onOpenBulkUploadInline(null) },
                                    hapticsEnabled = hapticsEnabled,
                                    modifier = Modifier.fillMaxWidth(),
                                    testTag = "studio_gate_upload_button"
                                )
                                StudioSecondaryButton(
                                    text = "Back to Create Hub",
                                    leadingIcon = Icons.AutoMirrored.Filled.ArrowBack,
                                    onClick = onBack,
                                    hapticsEnabled = hapticsEnabled,
                                    modifier = Modifier.fillMaxWidth(),
                                    testTag = "studio_gate_back_button"
                                )
                            }
                        }
                    }
                    return@Scaffold
                }

                var notesDraft by remember(project.id) { mutableStateOf(project.notes) }
                val firstClipEnhancement = project.tracks
                    .flatMap { it.clips }
                    .firstOrNull()
                    ?.audioEnhancement
                var noiseCleanEnabled by remember(project.id) {
                    mutableStateOf(firstClipEnhancement?.noiseCleanEnabled ?: defaultNoiseCleanEnabled)
                }
                var noisePreset by remember(project.id) {
                    mutableStateOf(firstClipEnhancement?.preset ?: defaultNoiseCleanPreset)
                }
                val activeAudioSpec = remember(firstClipEnhancement, noiseCleanEnabled, noisePreset) {
                    firstClipEnhancement ?: AudioEnhancementSpec(
                        noiseCleanEnabled = noiseCleanEnabled,
                        preset = noisePreset,
                        suppressionStrength = noisePreset.suppressionStrength,
                        voiceIsolationLevel = noisePreset.voiceIsolation
                    )
                }
                val speechAudioProcessor = remember(project.id) {
                    KimoSpeechAudioProcessor(
                        spec = activeAudioSpec,
                        duckingGain = 1.0f,
                        bypassNoiseClean = false,
                        alwaysActivateFormat = true
                    )
                }

                var playheadUs by remember(project.id) { mutableLongStateOf(0L) }
                var isPlaying by remember(project.id) { mutableStateOf(false) }

                LaunchedEffect(
                    project,
                    thumbnailsByAssetId,
                    missingAssetIds,
                    selectedTrackId,
                    selectedClipId,
                    timelineZoom,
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
                        snapEnabled = true,
                        canUndo = canUndo,
                        canRedo = canRedo
                    )
                }

                LaunchedEffect(playheadUs, isPlaying, project.subtitles) {
                    onPlayheadChanged(playheadUs)
                    timelineViewModel.updatePlaybackPosition(playheadUs, project.subtitles)
                    timelineViewModel.setPlaying(isPlaying)
                }

                val assetMap = remember(project.assets) { project.assets.associateBy { it.id } }

                // Structural playlist signature: ignores non-structural edits (text drag, filters,
                // keyframes, subtitles) so ExoPlayer NEVER resets/re-buffers during editing.
                val previewPlaylistSignature = remember(project.tracks, assetMap, missingAssetIds) {
                    val baseVideoClips = project.tracks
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
                        project.tracks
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
                        val localFile = asset.localPath?.let(::File)?.takeIf { it.exists() && it.length() > 0L }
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
                            asset.mediaType.name
                        ).joinToString("|")
                    }
                }

                val previewSlices = remember(previewPlaylistSignature) {
                    val baseVideoClips = project.tracks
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
                        project.tracks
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
                        val localFile = asset.localPath?.let(::File)?.takeIf { it.exists() && it.length() > 0L }
                        val uri = localFile?.let(Uri::fromFile) ?: runCatching { Uri.parse(asset.uri) }.getOrNull()
                            ?: return@mapNotNull null
                        val startMs = (clip.sourceStartUs / 1000L).coerceAtLeast(0L)
                        val endMs = (clip.sourceEndUs / 1000L).coerceAtLeast(startMs + 250L)
                        val mediaItem = MediaItem.Builder()
                            .setUri(uri)
                            .setClippingConfiguration(
                                MediaItem.ClippingConfiguration.Builder()
                                    .setStartPositionMs(startMs)
                                    .setEndPositionMs(endMs)
                                    .build()
                            )
                            .build()
                        PreviewPlaybackSlice(
                            clipId = clip.id,
                            assetId = asset.id,
                            mediaType = asset.mediaType,
                            timelineStartUs = clip.timelineStartUs,
                            durationUs = StudioCompositionFactory.clipDurationUs(clip).coerceAtLeast(250_000L),
                            mediaItem = mediaItem
                        )
                    }
                }
                val hasVideoSlices = remember(previewSlices) {
                    previewSlices.any { it.mediaType == MediaType.VIDEO }
                }
                val isVisualTimelinePureVideo = remember(previewPlaylistSignature, hasVideoSlices) {
                    hasVideoSlices && project.tracks
                        .filter { it.type == TrackType.VIDEO && it.visible }
                        .flatMap { it.clips }
                        .none { assetMap[it.assetId]?.mediaType == MediaType.IMAGE }
                }
                val baseVideoMuted = remember(project.tracks, hasVideoSlices) {
                    if (hasVideoSlices) {
                        project.tracks.filter { it.type == TrackType.VIDEO && it.visible }.all { it.muted }
                    } else {
                        project.tracks.filter { it.type == TrackType.AUDIO || it.type == TrackType.VOICEOVER }.all { it.muted }
                    }
                }

                val timelineSnapshot = remember(project.tracks, project.assets, playheadUs) {
                    StudioCompositionFactory.resolveTimelineSnapshot(project, playheadUs)
                }
                val selectedTrack = remember(project.tracks, selectedTrackId) {
                    project.tracks.firstOrNull { it.id == selectedTrackId }
                }
                val selectedClip = remember(selectedTrack, selectedClipId) {
                    selectedTrack?.clips?.firstOrNull { it.id == selectedClipId }
                }
                val selectedTrackType = if (selectedClip != null) selectedTrack?.type else null

                val contextualTools = remember(selectedTrackType, forceGlobalTools) {
                    StudioContextualTools.resolveTools(selectedTrackType, forceGlobalTools)
                }

                // Dismiss floating tool if current tool is no longer in the active contextual tab bar
                LaunchedEffect(contextualTools) {
                    if (activeTool != null && activeTool !in contextualTools) {
                        activeTool = null
                    }
                }

                val subtitlesVisible = remember(project.tracks) {
                    project.tracks.firstOrNull { it.type == TrackType.SUBTITLE }?.visible ?: true
                }
                val activeSubtitleCue = remember(project.subtitles, playheadUs, subtitlesVisible) {
                    if (!subtitlesVisible) null
                    else project.subtitles.firstOrNull { cue -> playheadUs in cue.startUs..cue.endUs }
                }

                var playerErrorOccurred by remember(project.id, previewPlaylistSignature) { mutableStateOf(false) }

                val player = remember(project.id, previewSlices.isNotEmpty()) {
                    if (previewSlices.isEmpty()) return@remember null
                    runCatching {
                        val renderersFactory = object : DefaultRenderersFactory(context) {
                            override fun buildAudioSink(
                                context: Context,
                                enableFloatOutput: Boolean,
                                enableAudioTrackPlaybackParams: Boolean
                            ): AudioSink {
                                return DefaultAudioSink.Builder(context)
                                    .setAudioProcessors(arrayOf(speechAudioProcessor))
                                    .build()
                            }
                        }
                        ExoPlayer.Builder(context, renderersFactory).build()
                    }.onFailure { err ->
                        Log.e("KimoStudioPlayer", "Failed to build ExoPlayer", err)
                    }.getOrNull()
                }

                DisposableEffect(player, lifecycleOwner, isVisualTimelinePureVideo, previewSlices.size) {
                    val listener = object : Player.Listener {
                        override fun onPlaybackStateChanged(playbackState: Int) {
                            if (playbackState == Player.STATE_ENDED && isVisualTimelinePureVideo) {
                                val atLastSlice = player == null ||
                                    previewSlices.isEmpty() ||
                                    player.currentMediaItemIndex >= previewSlices.lastIndex
                                if (atLastSlice) {
                                    isPlaying = false
                                    player?.pause()
                                    playheadUs = timelineSnapshot.totalDurationUs.coerceAtLeast(playheadUs)
                                }
                            }
                        }

                        override fun onPlayerError(error: PlaybackException) {
                            Log.e("KimoStudioPlayer", "ExoPlayer playback error; falling back to canvas preview", error)
                            playerErrorOccurred = true
                            if (isVisualTimelinePureVideo) {
                                isPlaying = false
                            }
                        }
                    }
                    player?.addListener(listener)

                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                            isPlaying = false
                            player?.pause()
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)

                    onDispose {
                        lifecycleOwner.lifecycle.removeObserver(observer)
                        player?.removeListener(listener)
                        runCatching { player?.release() }
                    }
                }

                val hardwarePlayerActive = hasVideoSlices && player != null && !playerErrorOccurred

                // Only re-set media items when structural playlist signature actually changes,
                // preserving the current playhead & play intent seamlessly.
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

                LaunchedEffect(player, baseVideoMuted, timelineUiState.audioCompareBypass) {
                    player?.volume = if (baseVideoMuted) 0f else 1f
                }

                val activePlayheadClip = remember(timelineSnapshot) {
                    timelineSnapshot.orderedVisualClips.getOrNull(timelineSnapshot.activeClipIndex)
                }
                val liveClipSpeed = (activePlayheadClip?.speed ?: selectedClip?.speed ?: 1.0f)
                    .coerceIn(0.25f, 4.0f)
                val liveVoicePitch = activeAudioSpec.pitchFactor.coerceIn(0.65f, 1.45f)

                LaunchedEffect(speechAudioProcessor, activeAudioSpec, timelineUiState.audioCompareBypass) {
                    speechAudioProcessor.updateConfig(
                        spec = activeAudioSpec,
                        duckingGain = 1.0f,
                        bypassNoiseClean = timelineUiState.audioCompareBypass
                    )
                }

                LaunchedEffect(player, liveClipSpeed, liveVoicePitch) {
                    runCatching {
                        player?.playbackParameters = PlaybackParameters(liveClipSpeed, liveVoicePitch)
                    }
                }

                // Dual playback clock: syncs cleanly with ExoPlayer for pure video timelines (surviving
                // brief buffering without getting stuck), or runs smooth 60fps clock for mixed/image timelines.
                LaunchedEffect(player, isPlaying, isVisualTimelinePureVideo, previewPlaylistSignature, playerErrorOccurred, timelineSnapshot.totalDurationUs) {
                    if (!isPlaying) {
                        if (player?.playWhenReady == true || player?.isPlaying == true) {
                            runCatching { player.pause() }
                        }
                        return@LaunchedEffect
                    }
                    val totalUs = timelineSnapshot.totalDurationUs.coerceAtLeast(1_000_000L)
                    if (isVisualTimelinePureVideo && player != null && !playerErrorOccurred && previewSlices.isNotEmpty()) {
                        if (player.playbackState == Player.STATE_ENDED) {
                            runCatching { player.seekTo(0, 0L) }
                        }
                        if (!player.playWhenReady) {
                            runCatching { player.play() }
                        }
                        while (isPlaying && !playerErrorOccurred) {
                            val idx = player.currentMediaItemIndex.coerceIn(0, previewSlices.lastIndex)
                            val slice = previewSlices[idx]
                            val posUs = (player.currentPosition.coerceAtLeast(0L)) * 1000L
                            playheadUs = (slice.timelineStartUs + posUs.coerceIn(0L, slice.durationUs))
                                .coerceIn(0L, totalUs)
                            delay(33L)
                        }
                    } else {
                        var lastTickMs = System.currentTimeMillis()
                        var lastSyncedSliceIdx = -1
                        while (isPlaying) {
                            if (player != null && !playerErrorOccurred && previewSlices.isNotEmpty()) {
                                val sliceIdx = previewSlices.indexOfFirst { s ->
                                    playheadUs >= s.timelineStartUs && playheadUs < s.timelineStartUs + s.durationUs
                                }
                                if (sliceIdx >= 0) {
                                    val slice = previewSlices[sliceIdx]
                                    val targetOffsetMs = ((playheadUs - slice.timelineStartUs) / 1000L).coerceAtLeast(0L)
                                    val driftMs = kotlin.math.abs(player.currentPosition - targetOffsetMs)
                                    if (player.currentMediaItemIndex != sliceIdx || lastSyncedSliceIdx != sliceIdx) {
                                        lastSyncedSliceIdx = sliceIdx
                                        runCatching { player.seekTo(sliceIdx, targetOffsetMs) }
                                    } else if (player.playbackState != Player.STATE_BUFFERING && driftMs > 650L) {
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
                            delay(24L)
                            val nowMs = System.currentTimeMillis()
                            val deltaUs = ((nowMs - lastTickMs).coerceIn(1L, 120L)) * 1000L
                            lastTickMs = nowMs
                            val nextUs = playheadUs + deltaUs
                            if (nextUs >= totalUs) {
                                playheadUs = totalUs
                                isPlaying = false
                                runCatching { player?.pause() }
                            } else {
                                playheadUs = nextUs
                            }
                        }
                    }
                }

                fun seekToUs(targetUs: Long) {
                    val clamped = targetUs.coerceIn(0L, timelineSnapshot.totalDurationUs.coerceAtLeast(0L))
                    playheadUs = clamped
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
                            runCatching { player.seekTo(targetIdx, offsetMs) }
                        } else if (player.playWhenReady || player.isPlaying) {
                            runCatching { player.pause() }
                        }
                    }
                }

                fun togglePlayPause() {
                    KimoHaptics.performPrimaryAction(view, hapticsEnabled)
                    if (isPlaying) {
                        isPlaying = false
                        runCatching { player?.pause() }
                    } else {
                        val totalUs = timelineSnapshot.totalDurationUs
                        if ((totalUs > 0L && playheadUs >= totalUs - 60_000L) ||
                            player?.playbackState == Player.STATE_ENDED
                        ) {
                            seekToUs(0L)
                        }
                        isPlaying = true
                        if (isVisualTimelinePureVideo && hardwarePlayerActive && player != null) {
                            runCatching { player.play() }
                        }
                    }
                }

                val effectiveVisualClip = remember(selectedClip, selectedTrackType, activePlayheadClip, project.tracks) {
                    val visualTypes = setOf(TrackType.VIDEO, TrackType.IMAGE, TrackType.OVERLAY, TrackType.TEXT)
                    if (selectedClip != null && selectedTrackType in visualTypes) {
                        selectedClip
                    } else {
                        activePlayheadClip
                            ?: project.tracks.firstOrNull { it.type in visualTypes && it.clips.isNotEmpty() }?.clips?.firstOrNull()
                    }
                }

                val workspaceBottomClearance by animateDpAsState(
                    targetValue = if (activeTool != null) 186.dp else 70.dp,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    label = "workspace_bottom_clearance"
                )

                val leadPreviewModel: Any? = remember(project.assets, thumbnailsByAssetId) {
                    val visualAsset = project.assets.firstOrNull { it.mediaType != com.kimo.core.model.MediaType.AUDIO }
                    val local = visualAsset?.localPath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
                    val thumb = visualAsset?.let { thumbnailsByAssetId[it.id]?.firstOrNull() }
                        ?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
                    local ?: thumb ?: visualAsset?.uri?.let { Uri.parse(it) }
                }

                val selectedClipPreviewModel: Any? = remember(selectedClip?.assetId, project.assets, thumbnailsByAssetId, leadPreviewModel) {
                    val asset = project.assets.firstOrNull { it.id == selectedClip?.assetId }
                        ?.takeIf { it.mediaType != com.kimo.core.model.MediaType.AUDIO }
                    val local = asset?.localPath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
                    val thumb = asset?.let { thumbnailsByAssetId[it.id]?.firstOrNull() }
                        ?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
                    local ?: thumb ?: asset?.uri?.let { Uri.parse(it) } ?: leadPreviewModel
                }

                // Full-bleed dark studio root with SINGLE statusBarsPadding (no white space gap!)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .padding(innerPadding)
                        .statusBarsPadding()
                ) {
                    // Main Editor Workspace (Header + Interactive Canvas + Transport + Dynamic Layer Timeline)
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .navigationBarsPadding()
                            .padding(bottom = workspaceBottomClearance),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Column(
                            modifier = Modifier
                                .widthIn(max = 820.dp)
                                .fillMaxSize()
                                .padding(horizontal = KimoSpacing.sm, vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            // 1. Flush Compact Studio Header (zero top whitespace gap)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                StudioIconButton(
                                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = stringResource(R.string.cd_back),
                                    onClick = onBack,
                                    hapticsEnabled = hapticsEnabled,
                                    testTag = "studio_back_button"
                                )

                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = 6.dp)
                                        .clip(MaterialTheme.shapes.small)
                                        .clickable {
                                            renameInput = project.name
                                            showRenameDialog = true
                                        }
                                        .padding(vertical = 2.dp)
                                        .testTag("studio_rename_title_trigger")
                                ) {
                                    Text(
                                        text = project.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onBackground,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${project.width}×${project.height} • ${project.frameRateNumerator}fps",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }

                                StudioPrimaryPillButton(
                                    text = stringResource(R.string.studio_export),
                                    onClick = {
                                        player?.pause()
                                        onResetExportState()
                                        showExportDrawer = true
                                    },
                                    hapticsEnabled = hapticsEnabled,
                                    modifier = Modifier.defaultMinSize(minHeight = 42.dp),
                                    testTag = "studio_export_button"
                                )
                            }

                            // In-App Notification Banner
                            StudioNotificationBanner(
                                visible = notification != null,
                                message = notification?.message.orEmpty(),
                                type = notification?.type ?: com.kimo.design.components.StudioNotificationType.INFO,
                                onDismiss = onDismissNotification
                            )

                            // Missing Media Recovery Strip
                            if (missingAssetIds.isNotEmpty()) {
                                val missingAssets = project.assets.filter { it.id in missingAssetIds }
                                StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.WarningAmber,
                                            contentDescription = null,
                                            tint = KimoPalette.WarningAmber,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = "${missingAssets.size} file(s) need relinking",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = KimoPalette.WarningAmber,
                                            modifier = Modifier.weight(1f)
                                        )
                                        missingAssets.firstOrNull()?.let { asset ->
                                            StudioBorderlessButton(
                                                text = stringResource(R.string.studio_relink),
                                                onClick = {
                                                    relinkTargetAssetId = asset.id
                                                    runCatching {
                                                        relinkLauncher.launch(arrayOf("video/*", "image/*", "audio/*"))
                                                    }.onFailure {
                                                        runCatching { relinkFallbackLauncher.launch("*/*") }
                                                    }
                                                },
                                                testTag = "relink_asset_${asset.id}"
                                            )
                                        }
                                    }
                                }
                            }

                            // 2. Interactive Hero Video Canvas (Tap Select, Pan/Drag, Pinch Zoom, Corner Expand/Shrink, Delete)
                            StudioInteractiveCanvas(
                                project = project,
                                player = player,
                                hasPlayableComposition = hardwarePlayerActive,
                                playheadUs = playheadUs,
                                activeAsset = timelineSnapshot.activeAsset,
                                selectedTrackId = selectedTrackId,
                                selectedClipId = selectedClipId,
                                activeSubtitleCue = activeSubtitleCue,
                                subtitleDisplayMode = subtitleDisplayMode,
                                thumbnailsByAssetId = thumbnailsByAssetId,
                                hapticsEnabled = hapticsEnabled,
                                onSelectClip = { trackId, clipId ->
                                    onSelectClip(trackId, clipId)
                                },
                                onBeginTransformEdit = onBeginTransformEdit,
                                onUpdateTransform = onUpdateSelectedTransform,
                                onResetTransform = onResetSelectedTransform,
                                onDeleteAsset = { trackId, clipId ->
                                    activeTool = null
                                    onDeleteClipById(trackId, clipId)
                                },
                                isFullscreen = isFullscreenPreview,
                                onToggleFullscreen = { isFullscreenPreview = !isFullscreenPreview },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 148.dp)
                            )

                            // 3. Compact Transport Bar: (Undo ↶) (Redo ↷) | (|◀) (▶/⏸) (▶|) | (•••)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    StudioIconButton(
                                        icon = Icons.AutoMirrored.Filled.Undo,
                                        contentDescription = stringResource(R.string.studio_undo),
                                        enabled = canUndo,
                                        onClick = onUndo,
                                        containerColor = Color.Transparent,
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "studio_undo_button"
                                    )
                                    StudioIconButton(
                                        icon = Icons.AutoMirrored.Filled.Redo,
                                        contentDescription = "Redo",
                                        enabled = canRedo,
                                        onClick = onRedo,
                                        containerColor = Color.Transparent,
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "studio_redo_button"
                                    )
                                }

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    StudioIconButton(
                                        icon = Icons.Default.SkipPrevious,
                                        contentDescription = "Previous clip",
                                        onClick = {
                                            val clips = timelineSnapshot.orderedVisualClips
                                            val prevIdx = (timelineSnapshot.activeClipIndex - 1).coerceAtLeast(0)
                                            seekToUs(clips.getOrNull(prevIdx)?.timelineStartUs ?: 0L)
                                        },
                                        containerColor = Color.Transparent,
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "studio_prev_clip_button"
                                    )
                                    Surface(
                                        onClick = { togglePlayPause() },
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("studio_play_pause_button")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                                contentDescription = if (isPlaying) "Pause" else "Play",
                                                tint = MaterialTheme.colorScheme.onPrimary,
                                                modifier = Modifier.size(26.dp)
                                            )
                                        }
                                    }
                                    StudioIconButton(
                                        icon = Icons.Default.SkipNext,
                                        contentDescription = "Next clip",
                                        onClick = {
                                            val clips = timelineSnapshot.orderedVisualClips
                                            val nextIdx = (timelineSnapshot.activeClipIndex + 1)
                                                .coerceAtMost(clips.lastIndex.coerceAtLeast(0))
                                            seekToUs(clips.getOrNull(nextIdx)?.timelineStartUs ?: 0L)
                                        },
                                        containerColor = Color.Transparent,
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "studio_next_clip_button"
                                    )
                                }

                                Box {
                                    StudioIconButton(
                                        icon = Icons.Default.MoreHoriz,
                                        contentDescription = "More studio actions",
                                        onClick = { showMoreMenu = true },
                                        containerColor = Color.Transparent,
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "studio_more_menu_button"
                                    )
                                    DropdownMenu(
                                        expanded = showMoreMenu,
                                        onDismissRequest = { showMoreMenu = false }
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("Add Media Inline") },
                                            leadingIcon = { Icon(Icons.Default.AddPhotoAlternate, contentDescription = null) },
                                            onClick = {
                                                showMoreMenu = false
                                                onOpenBulkUploadInline(selectedTrackId)
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Stack Media Layer on Top") },
                                            leadingIcon = { Icon(Icons.Default.Layers, contentDescription = null) },
                                            onClick = {
                                                showMoreMenu = false
                                                onOpenBulkUploadStack(playheadUs)
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.studio_ai_analyze_title)) },
                                            leadingIcon = { Icon(Icons.Default.AutoAwesome, contentDescription = null) },
                                            onClick = {
                                                showMoreMenu = false
                                                player?.pause()
                                                showAiAnalyzeDrawer = true
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.studio_subtitles_title)) },
                                            leadingIcon = { Icon(Icons.Default.Subtitles, contentDescription = null) },
                                            onClick = {
                                                showMoreMenu = false
                                                player?.pause()
                                                showSubtitlesDrawer = true
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.studio_brand_kit)) },
                                            leadingIcon = { Icon(Icons.Default.Palette, contentDescription = null) },
                                            onClick = {
                                                showMoreMenu = false
                                                showBrandKitDrawer = true
                                            }
                                        )
                                    }
                                }
                            }

                            // 4. Dynamic Layer-by-Layer Multi-Track Timeline (Inline + Stack + Touch-and-Hold Drag)
                            StudioTimelineSection(
                                project = project,
                                playheadUs = playheadUs,
                                totalDurationUs = timelineSnapshot.totalDurationUs,
                                selectedTrackId = selectedTrackId,
                                selectedClipId = selectedClipId,
                                timelineZoom = timelineZoom,
                                thumbnailsByAssetId = thumbnailsByAssetId,
                                hapticsEnabled = hapticsEnabled,
                                onZoomChange = onTimelineZoomChange,
                                onSeekToUs = { targetUs ->
                                    player?.pause()
                                    seekToUs(targetUs)
                                },
                                onSelectClip = { trackId, clipId, seekTargetUs ->
                                    onSelectClip(trackId, clipId)
                                    if (seekTargetUs != null) {
                                        player?.pause()
                                        seekToUs(seekTargetUs)
                                    }
                                },
                                onMoveClipAcrossTracks = { srcTrackId, clipId, dstTrackId, newStartUs, createStack ->
                                    onMoveClipAcrossTracks(srcTrackId, clipId, dstTrackId, newStartUs, createStack, playheadUs)
                                },
                                onReorderClipInTrack = onReorderClipInTrack,
                                onTrimClipStart = { trackId, clipId, deltaUs ->
                                    onTrimClipStart(trackId, clipId, deltaUs, playheadUs)
                                },
                                onTrimClipEnd = { trackId, clipId, deltaUs ->
                                    onTrimClipEnd(trackId, clipId, deltaUs, playheadUs)
                                },
                                onAddKeyframeAtPlayhead = { prop, value, easing ->
                                    onAddKeyframeAtPlayhead(playheadUs, prop, value, easing)
                                },
                                onRemoveKeyframesNearPlayhead = {
                                    onRemoveKeyframesNearPlayhead(playheadUs)
                                },
                                onToggleTrackVisibility = onToggleTrackVisibility,
                                onToggleTrackMute = onToggleTrackMute,
                                onToggleTrackLock = onToggleTrackLock,
                                onAddInlineMediaToTrack = { trackId ->
                                    player?.pause()
                                    onOpenBulkUploadInline(trackId)
                                },
                                onStackMediaOnNewLayer = {
                                    player?.pause()
                                    onOpenBulkUploadStack(playheadUs)
                                },
                                onAddTextClick = {
                                    addTextInput = ""
                                    showAddTextDialog = true
                                },
                                onOpenAudioDrawer = {
                                    player?.pause()
                                    showAudioVoiceoverDrawer = true
                                },
                                modifier = Modifier.heightIn(max = 260.dp)
                            )
                        }
                    }

                    // 5. Floating Tool Panel Anchored Directly ON TOP of the Bottom Bar (never integrated at page end!)
                    val activeFloatingTool = activeTool
                    StudioFloatingToolOverlay(
                        visible = activeFloatingTool != null,
                        title = activeFloatingTool?.label.orEmpty(),
                        subtitle = selectedClip?.let {
                            "${StudioContextualTools.contextBadgeLabel(selectedTrackType)} • ${it.label.take(24)}"
                        } ?: "Project Settings",
                        icon = activeFloatingTool?.icon ?: Icons.Default.Layers,
                        hapticsEnabled = hapticsEnabled,
                        onDismiss = { activeTool = null },
                        testTag = "studio_floating_panel_${activeFloatingTool?.name?.lowercase() ?: "none"}",
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(bottom = 74.dp)
                    ) {
                        when (activeFloatingTool) {
                            StudioToolOption.TRANSFORM -> {
                                val clip = selectedClip
                                if (clip == null) {
                                    Text(
                                        text = "Tap any video, layer, or text asset on the canvas to transform it.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    val t = clip.transform
                                    Text(
                                        text = "Expand / Shrink Size (${(t.scaleX * 100).roundToInt()}%)",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Slider(
                                        value = t.scaleX.coerceIn(0.25f, 3.0f),
                                        onValueChange = { s ->
                                            onUpdateSelectedTransform(t.copy(scaleX = s, scaleY = s), false)
                                        },
                                        onValueChangeFinished = {
                                            onUpdateSelectedTransform(clip.transform, true)
                                        },
                                        valueRange = 0.25f..3.0f,
                                        colors = SliderDefaults.colors(
                                            thumbColor = MaterialTheme.colorScheme.primary,
                                            activeTrackColor = MaterialTheme.colorScheme.primary
                                        ),
                                        modifier = Modifier.testTag("transform_scale_slider")
                                    )

                                    Text(
                                        text = "Rotation (${t.rotationDegrees.roundToInt()}°)",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Slider(
                                        value = t.rotationDegrees.coerceIn(-180f, 180f),
                                        onValueChange = { deg ->
                                            onUpdateSelectedTransform(t.copy(rotationDegrees = deg), false)
                                        },
                                        onValueChangeFinished = {
                                            onUpdateSelectedTransform(clip.transform, true)
                                        },
                                        valueRange = -180f..180f,
                                        colors = SliderDefaults.colors(
                                            thumbColor = MaterialTheme.colorScheme.secondary,
                                            activeTrackColor = MaterialTheme.colorScheme.secondary
                                        ),
                                        modifier = Modifier.testTag("transform_rotation_slider")
                                    )

                                    Text(
                                        text = "Opacity (${(t.opacity * 100).roundToInt()}%)",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Slider(
                                        value = t.opacity.coerceIn(0.1f, 1f),
                                        onValueChange = { op ->
                                            onUpdateSelectedTransform(t.copy(opacity = op), false)
                                        },
                                        onValueChangeFinished = {
                                            onUpdateSelectedTransform(clip.transform, true)
                                        },
                                        valueRange = 0.1f..1.0f,
                                        modifier = Modifier.testTag("transform_opacity_slider")
                                    )

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        StudioBorderlessButton(
                                            text = "Flip H",
                                            leadingIcon = Icons.Default.Flip,
                                            selected = t.flipHorizontal,
                                            onClick = {
                                                onBeginTransformEdit()
                                                onUpdateSelectedTransform(t.copy(flipHorizontal = !t.flipHorizontal), true)
                                            },
                                            hapticsEnabled = hapticsEnabled,
                                            testTag = "transform_flip_h"
                                        )
                                        StudioBorderlessButton(
                                            text = "Center Fit",
                                            leadingIcon = Icons.Default.CenterFocusStrong,
                                            onClick = onResetSelectedTransform,
                                            hapticsEnabled = hapticsEnabled,
                                            testTag = "studio_action_reset_transform"
                                        )
                                        StudioBorderlessButton(
                                            text = stringResource(R.string.studio_delete),
                                            leadingIcon = Icons.Default.DeleteOutline,
                                            tint = KimoPalette.ErrorCoral,
                                            onClick = { showDeleteClipConfirm = true },
                                            hapticsEnabled = hapticsEnabled,
                                            testTag = "transform_delete_clip"
                                        )
                                    }
                                }
                            }

                            StudioToolOption.EDIT_TEXT -> {
                                val isTextSelected = selectedTrackType == TrackType.TEXT && selectedClip != null
                                if (isTextSelected && selectedClip != null) {
                                    var textEditDraft by remember(selectedClip.id, selectedClip.label) {
                                        mutableStateOf(selectedClip.label)
                                    }
                                    OutlinedTextField(
                                        value = textEditDraft,
                                        onValueChange = { textEditDraft = it },
                                        label = { Text("Edit Text Overlay") },
                                        singleLine = true,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("floating_text_edit_input")
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        StudioPrimaryPillButton(
                                            text = "Update Text",
                                            onClick = { onUpdateSelectedClipLabel(textEditDraft) },
                                            hapticsEnabled = hapticsEnabled,
                                            modifier = Modifier.weight(1f),
                                            testTag = "floating_text_save_button"
                                        )
                                        StudioBorderlessButton(
                                            text = "+ New Text",
                                            leadingIcon = Icons.Default.TextFields,
                                            onClick = {
                                                addTextInput = ""
                                                showAddTextDialog = true
                                            },
                                            hapticsEnabled = hapticsEnabled,
                                            testTag = "floating_text_add_new"
                                        )
                                    }
                                } else {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        StudioPrimaryPillButton(
                                            text = stringResource(R.string.studio_add_text),
                                            leadingIcon = Icons.Default.TextFields,
                                            onClick = {
                                                addTextInput = ""
                                                showAddTextDialog = true
                                            },
                                            hapticsEnabled = hapticsEnabled,
                                            modifier = Modifier.weight(1f),
                                            testTag = "studio_action_add_text"
                                        )
                                    }
                                }
                            }

                            StudioToolOption.MOTION -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    StudioBorderlessButton(
                                        text = stringResource(R.string.studio_ai_analyze_title),
                                        leadingIcon = Icons.Default.AutoAwesome,
                                        selected = true,
                                        onClick = {
                                            player?.pause()
                                            activeTool = null
                                            showAiAnalyzeDrawer = true
                                        },
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "motion_open_ai_analyze_button"
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                StudioMotionPanel(
                                    selectedClip = effectiveVisualClip,
                                    playheadUs = playheadUs,
                                    hapticsEnabled = hapticsEnabled,
                                    onApplyMotionPreset = onApplyMotionPreset,
                                    onAddKeyframeAtPlayhead = { prop, value, easing ->
                                        onAddKeyframeAtPlayhead(playheadUs, prop, value, easing)
                                    },
                                    onRemoveKeyframesNearPlayhead = {
                                        onRemoveKeyframesNearPlayhead(playheadUs)
                                    },
                                    onSelectEasingCurve = onUpdateSelectedClipEasing,
                                    onToggleEffect = onToggleVisualEffect,
                                    onUpdateEffectIntensity = onUpdateVisualEffectIntensity,
                                    previewModel = selectedClipPreviewModel,
                                    showMotionSection = true,
                                    showEffectsSection = false,
                                    onPreviewMotionClip = { clipStartUs ->
                                        seekToUs(clipStartUs)
                                        if (!isPlaying) {
                                            isPlaying = true
                                            if (isVisualTimelinePureVideo && hardwarePlayerActive) {
                                                runCatching { player?.play() }
                                            }
                                        }
                                    }
                                )
                            }

                            StudioToolOption.CUT -> {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    StudioBorderlessButton(
                                        text = stringResource(R.string.studio_split),
                                        leadingIcon = Icons.Default.ContentCut,
                                        selected = true,
                                        enabled = timelineSnapshot.totalDurationUs > 0L,
                                        onClick = {
                                            player?.pause()
                                            onSplitAtPlayhead(playheadUs)
                                        },
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "studio_action_split"
                                    )
                                    StudioBorderlessButton(
                                        text = stringResource(R.string.studio_duplicate),
                                        leadingIcon = Icons.Default.ContentCopy,
                                        enabled = selectedClip != null,
                                        onClick = onDuplicateSelectedClip,
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "studio_action_duplicate"
                                    )
                                    StudioBorderlessButton(
                                        text = "Smart Cuts",
                                        leadingIcon = Icons.Default.AutoAwesome,
                                        onClick = {
                                            player?.pause()
                                            activeTool = null
                                            showAiAnalyzeDrawer = true
                                        },
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "cut_open_ai_analyze_button"
                                    )
                                    StudioBorderlessButton(
                                        text = "-1 Frame",
                                        leadingIcon = Icons.Default.ChevronLeft,
                                        onClick = {
                                            player?.pause()
                                            seekToUs(timelineViewModel.stepFrames(-1))
                                        },
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "studio_step_back_button"
                                    )
                                    StudioBorderlessButton(
                                        text = "+1 Frame",
                                        leadingIcon = Icons.Default.ChevronRight,
                                        onClick = {
                                            player?.pause()
                                            seekToUs(timelineViewModel.stepFrames(1))
                                        },
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "studio_step_forward_button"
                                    )
                                    StudioBorderlessButton(
                                        text = "Nudge -0.5s",
                                        leadingIcon = Icons.Default.FastRewind,
                                        enabled = selectedClip != null && selectedTrackId != null,
                                        onClick = {
                                            val clip = selectedClip ?: return@StudioBorderlessButton
                                            val trackId = selectedTrackId ?: return@StudioBorderlessButton
                                            onMoveClip(trackId, clip.id, (clip.timelineStartUs - 500_000L).coerceAtLeast(0L), playheadUs)
                                        },
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "studio_action_nudge_back"
                                    )
                                    StudioBorderlessButton(
                                        text = "Nudge +0.5s",
                                        leadingIcon = Icons.Default.FastForward,
                                        enabled = selectedClip != null && selectedTrackId != null,
                                        onClick = {
                                            val clip = selectedClip ?: return@StudioBorderlessButton
                                            val trackId = selectedTrackId ?: return@StudioBorderlessButton
                                            onMoveClip(trackId, clip.id, clip.timelineStartUs + 500_000L, playheadUs)
                                        },
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "studio_action_nudge_forward"
                                    )
                                }
                                if (selectedClip != null) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    val speedOptions = listOf(0.5f, 1.0f, 1.5f, 2.0f)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Speed",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        StudioExpressiveButtonGroup(
                                            items = speedOptions,
                                            selectedItem = speedOptions.minByOrNull { kotlin.math.abs(it - selectedClip.speed) } ?: 1.0f,
                                            labelFor = { "${it}x" },
                                            onSelect = { onUpdateSelectedClipSpeed(it) },
                                            hapticsEnabled = hapticsEnabled,
                                            testTagPrefix = "studio_clip_speed"
                                        )
                                    }
                                }
                            }

                            StudioToolOption.LOOKS -> {
                                StudioMotionPanel(
                                    selectedClip = effectiveVisualClip,
                                    playheadUs = playheadUs,
                                    hapticsEnabled = hapticsEnabled,
                                    onApplyMotionPreset = onApplyMotionPreset,
                                    onAddKeyframeAtPlayhead = { prop, value, easing ->
                                        onAddKeyframeAtPlayhead(playheadUs, prop, value, easing)
                                    },
                                    onRemoveKeyframesNearPlayhead = {
                                        onRemoveKeyframesNearPlayhead(playheadUs)
                                    },
                                    onSelectEasingCurve = onUpdateSelectedClipEasing,
                                    onToggleEffect = onToggleVisualEffect,
                                    onUpdateEffectIntensity = onUpdateVisualEffectIntensity,
                                    previewModel = selectedClipPreviewModel,
                                    showMotionSection = false,
                                    showEffectsSection = true
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(16.dp)
                                                .clip(CircleShape)
                                                .background(Color(project.brandKit.primaryColorHex))
                                        )
                                        Box(
                                            modifier = Modifier
                                                .size(16.dp)
                                                .clip(CircleShape)
                                                .background(Color(project.brandKit.secondaryColorHex))
                                        )
                                        val fontLabel = BrandKitRepository.fontOptions
                                            .firstOrNull { it.first == project.brandKit.fontKey }
                                            ?.second ?: project.brandKit.fontKey
                                        Text(
                                            text = "${project.brandKit.brandName} • $fontLabel",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    StudioBorderlessButton(
                                        text = stringResource(R.string.studio_brand_kit),
                                        selected = true,
                                        onClick = {
                                            activeTool = null
                                            showBrandKitDrawer = true
                                        },
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "brand_kit_open_drawer_button"
                                    )
                                }
                            }

                            StudioToolOption.AUDIO -> {
                                StudioSettingSwitchRow(
                                    title = "Auto Noise Clean & Speech Boost",
                                    leadingIcon = Icons.Default.GraphicEq,
                                    leadingIconTint = KimoPalette.MintGlow,
                                    checked = noiseCleanEnabled,
                                    onCheckedChange = { checked ->
                                        noiseCleanEnabled = checked
                                        onUpdateNoiseClean(checked, noisePreset)
                                    },
                                    hapticsEnabled = hapticsEnabled,
                                    testTag = "studio_noise_clean_switch"
                                )
                                if (noiseCleanEnabled) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    StudioExpressiveButtonGroup(
                                        items = NoiseCleanPreset.entries,
                                        selectedItem = noisePreset,
                                        labelFor = { it.label },
                                        onSelect = { preset ->
                                            noisePreset = preset
                                            onUpdateNoiseClean(true, preset)
                                        },
                                        hapticsEnabled = hapticsEnabled,
                                        testTagPrefix = "studio_noise_preset"
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    StudioBorderlessButton(
                                        text = "Mixer & Voiceover",
                                        leadingIcon = Icons.Default.RecordVoiceOver,
                                        selected = true,
                                        onClick = {
                                            player?.pause()
                                            activeTool = null
                                            showAudioVoiceoverDrawer = true
                                        },
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "audio_open_mixer_voiceover_button"
                                    )
                                    StudioBorderlessButton(
                                        text = if (project.subtitles.isEmpty()) {
                                            stringResource(R.string.studio_subtitles_generate)
                                        } else {
                                            "Subtitles (${project.subtitles.size})"
                                        },
                                        leadingIcon = Icons.Default.Subtitles,
                                        selected = project.subtitles.isNotEmpty(),
                                        onClick = {
                                            player?.pause()
                                            activeTool = null
                                            showSubtitlesDrawer = true
                                        },
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "audio_open_subtitles_button"
                                    )
                                }
                            }

                            StudioToolOption.LAYERS -> {
                                // Live visual preview strip of every active layer/asset in the project for instant identification
                                val layerCards = remember(project.tracks, project.assets) {
                                    val assetLookup = project.assets.associateBy { it.id }
                                    project.tracks.flatMap { t ->
                                        t.clips.map { c -> Triple(t, c, assetLookup[c.assetId]) }
                                    }
                                }
                                if (layerCards.isNotEmpty()) {
                                    Text(
                                        text = "Active Assets & Layers (${layerCards.size})",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        layerCards.forEach { (track, clip, asset) ->
                                            val isSelectedLayer = clip.id == selectedClipId
                                            val previewObj: Any? = if (asset != null && asset.mediaType != com.kimo.core.model.MediaType.AUDIO) {
                                                asset.localPath?.let { File(it) }?.takeIf { it.exists() }
                                                    ?: thumbnailsByAssetId[asset.id]?.firstOrNull()?.let { File(it) }?.takeIf { it.exists() }
                                                    ?: Uri.parse(asset.uri)
                                            } else null
                                            Surface(
                                                onClick = {
                                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                                    onSelectClip(track.id, clip.id)
                                                    seekToUs(clip.timelineStartUs)
                                                },
                                                shape = RoundedCornerShape(12.dp),
                                                color = KimoPalette.StudioVoid,
                                                border = BorderStroke(
                                                    width = if (isSelectedLayer) 2.dp else 1.dp,
                                                    color = if (isSelectedLayer) KimoPalette.IceCyan else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                                                ),
                                                modifier = Modifier
                                                    .width(88.dp)
                                                    .testTag("layer_preview_card_${clip.id}")
                                            ) {
                                                Column {
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .height(52.dp)
                                                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        if (previewObj != null) {
                                                            AsyncImage(
                                                                model = previewObj,
                                                                contentDescription = clip.label,
                                                                contentScale = ContentScale.Crop,
                                                                modifier = Modifier.fillMaxSize()
                                                            )
                                                        } else {
                                                            Icon(
                                                                imageVector = when (track.type) {
                                                                    TrackType.TEXT -> Icons.Default.TextFields
                                                                    TrackType.SUBTITLE -> Icons.Default.Subtitles
                                                                    TrackType.AUDIO, TrackType.VOICEOVER -> Icons.Default.GraphicEq
                                                                    else -> if (asset?.mediaType == com.kimo.core.model.MediaType.IMAGE) {
                                                                        Icons.Default.Image
                                                                    } else {
                                                                        Icons.Default.Videocam
                                                                    }
                                                                },
                                                                contentDescription = clip.label,
                                                                tint = if (isSelectedLayer) KimoPalette.IceCyan else MaterialTheme.colorScheme.primary,
                                                                modifier = Modifier.size(22.dp)
                                                            )
                                                        }
                                                    }
                                                    Column(modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)) {
                                                        Text(
                                                            text = clip.label.ifBlank { track.name },
                                                            style = MaterialTheme.typography.labelSmall,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = if (isSelectedLayer) KimoPalette.IceCyan else KimoPalette.TextPrimary,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Text(
                                                            text = track.name,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = KimoPalette.TextSecondary.copy(alpha = 0.78f),
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    StudioBorderlessButton(
                                        text = "+ Stack Media on Top",
                                        leadingIcon = Icons.Default.Layers,
                                        selected = true,
                                        onClick = {
                                            activeTool = null
                                            onOpenBulkUploadStack(playheadUs)
                                        },
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "layers_stack_media_button"
                                    )
                                    StudioBorderlessButton(
                                        text = "+ Inline on Row",
                                        leadingIcon = Icons.Default.AddPhotoAlternate,
                                        onClick = {
                                            activeTool = null
                                            onOpenBulkUploadInline(selectedTrackId)
                                        },
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "layers_import_media_button"
                                    )
                                    StudioBorderlessButton(
                                        text = stringResource(R.string.studio_add_text),
                                        leadingIcon = Icons.Default.TextFields,
                                        onClick = {
                                            activeTool = null
                                            addTextInput = ""
                                            showAddTextDialog = true
                                        },
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "layers_add_text_button"
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Tip: Touch & hold any timeline clip to drag it inline or drag upward to stack it onto a new layer.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            StudioToolOption.FORMAT -> {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    AspectRatioPreset.entries.forEach { preset ->
                                        val selected = project.aspectRatio == preset
                                        val (boxW, boxH) = when (preset) {
                                            AspectRatioPreset.PORTRAIT_9_16 -> 18.dp to 32.dp
                                            AspectRatioPreset.PORTRAIT_3_4 -> 22.dp to 30.dp
                                            AspectRatioPreset.SOCIAL_4_5 -> 24.dp to 30.dp
                                            AspectRatioPreset.SQUARE_1_1 -> 26.dp to 26.dp
                                            AspectRatioPreset.LANDSCAPE_4_3 -> 30.dp to 22.dp
                                            AspectRatioPreset.LANDSCAPE_16_9 -> 34.dp to 19.dp
                                            AspectRatioPreset.CUSTOM -> 28.dp to 24.dp
                                        }
                                        Surface(
                                            onClick = {
                                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                                if (preset == AspectRatioPreset.CUSTOM) {
                                                    customWidthInput = project.width.toString()
                                                    customHeightInput = project.height.toString()
                                                    showCustomAspectDialog = true
                                                } else {
                                                    onUpdateAspect(preset)
                                                }
                                            },
                                            shape = RoundedCornerShape(12.dp),
                                            color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else KimoPalette.StudioVoid,
                                            border = BorderStroke(
                                                width = if (selected) 1.8.dp else 1.dp,
                                                color = if (selected) KimoPalette.IceCyan else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                                            ),
                                            modifier = Modifier
                                                .width(66.dp)
                                                .testTag("studio_aspect_${preset.label}")
                                        ) {
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(5.dp),
                                                modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier.height(34.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(width = boxW, height = boxH)
                                                            .clip(RoundedCornerShape(4.dp))
                                                            .background(
                                                                if (selected) KimoPalette.IceCyan.copy(alpha = 0.28f)
                                                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                                                            )
                                                    )
                                                }
                                                Text(
                                                    text = preset.label,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                                    color = if (selected) KimoPalette.IceCyan else KimoPalette.TextPrimary,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                OutlinedTextField(
                                    value = notesDraft,
                                    onValueChange = {
                                        notesDraft = it
                                        onUpdateNotes(it)
                                    },
                                    label = { Text("Script & Voiceover Notes") },
                                    minLines = 2,
                                    maxLines = 3,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("studio_notes_input")
                                )
                            }

                            StudioToolOption.SUBTITLES -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Live Subtitle Style",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        if (!shrutiModelInstalled) {
                                            StudioBorderlessButton(
                                                text = "Get Shruti",
                                                leadingIcon = Icons.Default.Download,
                                                selected = true,
                                                onClick = onOpenAsrModelDownload,
                                                hapticsEnabled = hapticsEnabled,
                                                testTag = "quick_subtitles_download_model"
                                            )
                                        }
                                        StudioBorderlessButton(
                                            text = "Edit & Captions",
                                            leadingIcon = Icons.Default.Subtitles,
                                            onClick = {
                                                player?.pause()
                                                activeTool = null
                                                showSubtitlesDrawer = true
                                            },
                                            hapticsEnabled = hapticsEnabled,
                                            testTag = "quick_subtitles_open_drawer"
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                AnimatedSubtitleTemplateCarousel(
                                    selectedTemplateId = project.subtitleStyle.templateId,
                                    brandKit = project.brandKit,
                                    sampleText = activeSubtitleCue?.originalText
                                        ?: project.subtitles.firstOrNull()?.originalText
                                        ?: "Clean cuts flow fast",
                                    onSelectPreset = onApplySubtitlePreset,
                                    onEditPresetClick = { preset ->
                                        onApplySubtitlePreset(preset)
                                        player?.pause()
                                        activeTool = null
                                        showSubtitlesDrawer = true
                                    }
                                )
                            }

                            else -> Unit
                        }
                    }

                    // 6. Pinned Context-Aware Bottom Tab Bar (adapts dynamically to selected asset!)
                    StudioContextualBottomBar(
                        tools = contextualTools,
                        activeTool = activeTool,
                        selectedTrackType = selectedTrackType,
                        forceGlobalTools = forceGlobalTools,
                        hapticsEnabled = hapticsEnabled,
                        onToggleGlobalTools = {
                            forceGlobalTools = !forceGlobalTools
                            activeTool = null
                        },
                        onSelectTool = { tool ->
                            when (tool) {
                                StudioToolOption.ADD_MEDIA -> {
                                    player?.pause()
                                    activeTool = null
                                    onOpenBulkUploadInline(selectedTrackId)
                                }
                                StudioToolOption.VOICEOVER -> {
                                    player?.pause()
                                    activeTool = null
                                    showAudioVoiceoverDrawer = true
                                }
                                StudioToolOption.DELETE -> {
                                    activeTool = null
                                    if (selectedClip != null) {
                                        showDeleteClipConfirm = true
                                    }
                                }
                                else -> {
                                    activeTool = if (activeTool == tool) null else tool
                                }
                            }
                        },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .widthIn(max = 820.dp)
                    )

                    // Fullscreen Cinema Preview Overlay with clean transport controls + direct Render MP4 action
                    AnimatedVisibility(
                        visible = isFullscreenPreview,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        StudioFullscreenPreviewOverlay(
                            project = project,
                            player = player,
                            hasPlayableComposition = hardwarePlayerActive,
                            playheadUs = playheadUs,
                            totalDurationUs = timelineSnapshot.totalDurationUs.coerceAtLeast(1_000_000L),
                            isPlaying = isPlaying,
                            activeAsset = timelineSnapshot.activeAsset,
                            activeSubtitleCue = activeSubtitleCue,
                            subtitleDisplayMode = subtitleDisplayMode,
                            thumbnailsByAssetId = thumbnailsByAssetId,
                            hapticsEnabled = hapticsEnabled,
                            onTogglePlayPause = { togglePlayPause() },
                            onPrevClip = {
                                val clips = timelineSnapshot.orderedVisualClips
                                val prevIdx = (timelineSnapshot.activeClipIndex - 1).coerceAtLeast(0)
                                seekToUs(clips.getOrNull(prevIdx)?.timelineStartUs ?: 0L)
                            },
                            onNextClip = {
                                val clips = timelineSnapshot.orderedVisualClips
                                val nextIdx = (timelineSnapshot.activeClipIndex + 1)
                                    .coerceAtMost(clips.lastIndex.coerceAtLeast(0))
                                seekToUs(clips.getOrNull(nextIdx)?.timelineStartUs ?: 0L)
                            },
                            onSeekToUs = { targetUs ->
                                player?.pause()
                                seekToUs(targetUs)
                            },
                            onOpenRenderExport = {
                                player?.pause()
                                isPlaying = false
                                onResetExportState()
                                showExportDrawer = true
                            },
                            onExitFullscreen = { isFullscreenPreview = false }
                        )
                    }
                }

                // Dialogs & Bottom Drawers
                if (showRenameDialog) {
                    StudioAlertDialog(
                        title = stringResource(R.string.projects_action_rename),
                        body = "",
                        confirmLabel = stringResource(R.string.action_save),
                        dismissLabel = stringResource(R.string.action_cancel),
                        onConfirm = {
                            onRenameProject(project.id, renameInput)
                            showRenameDialog = false
                        },
                        onDismiss = { showRenameDialog = false },
                        hapticsEnabled = hapticsEnabled
                    ) {
                        OutlinedTextField(
                            value = renameInput,
                            onValueChange = { renameInput = it },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("studio_rename_input")
                        )
                    }
                }

                if (showAddTextDialog) {
                    StudioAlertDialog(
                        title = stringResource(R.string.studio_add_text),
                        body = "Add a title or brand callout at the current playhead.",
                        confirmLabel = "Add to Canvas",
                        dismissLabel = stringResource(R.string.action_cancel),
                        onConfirm = {
                            onAddTextOverlay(addTextInput, playheadUs)
                            showAddTextDialog = false
                        },
                        onDismiss = { showAddTextDialog = false },
                        hapticsEnabled = hapticsEnabled
                    ) {
                        OutlinedTextField(
                            value = addTextInput,
                            onValueChange = { addTextInput = it },
                            placeholder = { Text("Brand Launch • 2026") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("studio_add_text_input")
                        )
                    }
                }

                if (showCustomAspectDialog) {
                    StudioAlertDialog(
                        title = "Custom Canvas Dimensions",
                        body = "Set custom width and height in pixels (even values 320–3840).",
                        confirmLabel = stringResource(R.string.action_save),
                        dismissLabel = stringResource(R.string.action_cancel),
                        onConfirm = {
                            val w = customWidthInput.toIntOrNull() ?: 1080
                            val h = customHeightInput.toIntOrNull() ?: 1920
                            onUpdateCustomAspect(w, h)
                            showCustomAspectDialog = false
                        },
                        onDismiss = { showCustomAspectDialog = false },
                        hapticsEnabled = hapticsEnabled
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = customWidthInput,
                                onValueChange = { customWidthInput = it.filter(Char::isDigit) },
                                label = { Text("Width") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("custom_width_input")
                            )
                            OutlinedTextField(
                                value = customHeightInput,
                                onValueChange = { customHeightInput = it.filter(Char::isDigit) },
                                label = { Text("Height") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("custom_height_input")
                            )
                        }
                    }
                }

                if (showDeleteClipConfirm) {
                    StudioAlertDialog(
                        title = "Remove selected asset?",
                        body = "Removes the selected asset from the timeline and canvas. You can undo anytime.",
                        confirmLabel = stringResource(R.string.studio_delete),
                        dismissLabel = stringResource(R.string.action_cancel),
                        isDestructive = true,
                        onConfirm = {
                            onDeleteSelectedClip()
                            showDeleteClipConfirm = false
                        },
                        onDismiss = { showDeleteClipConfirm = false },
                        hapticsEnabled = hapticsEnabled
                    )
                }

                if (showExportDrawer) {
                    StudioExportDrawer(
                        project = project,
                        exportState = exportState,
                        deviceCapabilities = deviceCodecProfile,
                        subtitleDisplayMode = subtitleDisplayMode,
                        leadPreviewModel = leadPreviewModel,
                        hapticsEnabled = hapticsEnabled,
                        onToggleSubtitleBurnIn = { enabled ->
                            onUpdateSubtitleStyle(project.subtitleStyle.copy(burnInOnExport = enabled))
                        },
                        onStartExport = onStartMp4Export,
                        onCancelExport = onCancelMp4Export,
                        onSaveToGallery = onSaveExportToGallery,
                        onShareExport = { path ->
                            val intent = onBuildShareIntent(path)
                            if (intent != null) {
                                context.startActivity(Intent.createChooser(intent, "Share MP4"))
                            }
                        },
                        onShowNotification = onShowStudioNotification,
                        onDismiss = { showExportDrawer = false }
                    )
                }

                if (showBrandKitDrawer) {
                    val activeKit = if (project.brandKit == BrandKitSpec()) defaultBrandKit else project.brandKit
                    StudioBrandKitDrawer(
                        initialBrandKit = activeKit,
                        hapticsEnabled = hapticsEnabled,
                        onImportBrandLogo = onImportBrandLogo,
                        onApplyBrandKit = { kit, saveAsDefault, stampCallout ->
                            onApplyBrandKit(kit, saveAsDefault, stampCallout, playheadUs)
                        },
                        onDismiss = { showBrandKitDrawer = false }
                    )
                }

                if (showAiAnalyzeDrawer) {
                    StudioAiAnalyzeDrawer(
                        mode = aiAnalysisMode,
                        state = aiAnalysisState,
                        hapticsEnabled = hapticsEnabled,
                        onModeChange = onSetAiAnalysisMode,
                        onRunAnalysis = onRunAiAnalysis,
                        onApplySmartFramingAndMotion = { result ->
                            onApplyAiSmartFraming(result)
                            showAiAnalyzeDrawer = false
                        },
                        onApplySmartCut = { _, cut ->
                            onApplyAiSmartCut(cut) { seekUs ->
                                player?.pause()
                                seekToUs(seekUs)
                            }
                            showAiAnalyzeDrawer = false
                        },
                        onDismiss = { showAiAnalyzeDrawer = false }
                    )
                }

                if (showSubtitlesDrawer) {
                    StudioAutoSubtitlesDrawer(
                        projectName = project.name,
                        subtitles = project.subtitles,
                        subtitleStyle = project.subtitleStyle,
                        brandKit = project.brandKit,
                        playheadUs = playheadUs,
                        asrMode = asrMode,
                        asrLanguage = asrLanguage,
                        asrState = asrState,
                        translationMode = translationMode,
                        targetTranslationLanguage = targetTranslationLanguage,
                        subtitleDisplayMode = subtitleDisplayMode,
                        translationState = translationState,
                        hapticsEnabled = hapticsEnabled,
                        onModeChange = onSetAsrMode,
                        onLanguageChange = onSetAsrLanguage,
                        onGenerateSubtitles = onGenerateSubtitles,
                        onAddManualCue = onAddManualSubtitleCue,
                        onUpdateCue = onUpdateSubtitleCue,
                        onDeleteCue = onDeleteSubtitleCue,
                        onTranslationModeChange = onSetTranslationMode,
                        onTargetTranslationLanguageChange = onSetTargetTranslationLanguage,
                        onSubtitleDisplayModeChange = onSetSubtitleDisplayMode,
                        onTranslateSubtitles = onTranslateSubtitles,
                        onUpdateCueTranslation = onUpdateSubtitleCueTranslation,
                        onClearTranslations = onClearSubtitleTranslations,
                        onUpdateSubtitleStyle = onUpdateSubtitleStyle,
                        onApplySubtitlePreset = onApplySubtitlePreset,
                        onSeekToUs = { targetUs ->
                            player?.pause()
                            seekToUs(targetUs)
                        },
                        onExportFeedback = onShowStudioNotification,
                        shrutiModelInstalled = shrutiModelInstalled,
                        translationModelInstalled = translationModelInstalled,
                        onOpenAsrModelDownload = {
                            showSubtitlesDrawer = false
                            onOpenAsrModelDownload()
                        },
                        onOpenTranslationModelDownload = {
                            showSubtitlesDrawer = false
                            onOpenTranslationModelDownload()
                        },
                        onImportSubtitles = onImportSubtitleCues,
                        onDismiss = { showSubtitlesDrawer = false }
                    )
                }

                if (showAudioVoiceoverDrawer) {
                    val subtitleSummary = remember(project.subtitles) {
                        project.subtitles.sortedBy { it.startUs }.joinToString(" ") { it.originalText }
                    }
                    StudioAudioVoiceoverDrawer(
                        audioSpec = activeAudioSpec,
                        timelineState = timelineUiState,
                        projectNotes = project.notes,
                        subtitleScriptSummary = subtitleSummary,
                        voiceoverState = voiceoverState,
                        hapticsEnabled = hapticsEnabled,
                        onUpdateAudioSpec = { spec ->
                            noiseCleanEnabled = spec.noiseCleanEnabled
                            noisePreset = spec.preset
                            onUpdateAudioEnhancement(spec)
                        },
                        onToggleAbCompareBypass = { bypass ->
                            timelineViewModel.setAudioCompareBypass(bypass)
                        },
                        onToggleTrackMute = onToggleTrackMute,
                        onUpdateTrackVolume = onUpdateTrackVolume,
                        onGenerateVoiceover = { script, lang, rate, pitch, autoDuck, voiceProfile ->
                            onGenerateVoiceover(script, lang, rate, pitch, playheadUs, autoDuck, voiceProfile)
                        },
                        onDismiss = { showAudioVoiceoverDrawer = false }
                    )
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun StudioFullscreenPreviewOverlay(
    project: com.kimo.core.model.EditorProject,
    player: Player?,
    hasPlayableComposition: Boolean,
    playheadUs: Long,
    totalDurationUs: Long,
    isPlaying: Boolean,
    activeAsset: com.kimo.core.model.MediaAsset?,
    activeSubtitleCue: com.kimo.core.model.SubtitleCue?,
    subtitleDisplayMode: SubtitleDisplayMode,
    thumbnailsByAssetId: Map<String, List<String>>,
    hapticsEnabled: Boolean,
    onTogglePlayPause: () -> Unit,
    onPrevClip: () -> Unit,
    onNextClip: () -> Unit,
    onSeekToUs: (Long) -> Unit,
    onOpenRenderExport: () -> Unit,
    onExitFullscreen: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("studio_fullscreen_overlay")
    ) {
        StudioInteractiveCanvas(
            project = project,
            player = player,
            hasPlayableComposition = hasPlayableComposition,
            playheadUs = playheadUs,
            activeAsset = activeAsset,
            selectedTrackId = null,
            selectedClipId = null,
            activeSubtitleCue = activeSubtitleCue,
            subtitleDisplayMode = subtitleDisplayMode,
            thumbnailsByAssetId = thumbnailsByAssetId,
            hapticsEnabled = hapticsEnabled,
            onSelectClip = { _, _ -> },
            onBeginTransformEdit = {},
            onUpdateTransform = { _, _ -> },
            onResetTransform = {},
            onDeleteAsset = { _, _ -> },
            isFullscreen = true,
            onToggleFullscreen = onExitFullscreen,
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 66.dp, bottom = 128.dp, start = 8.dp, end = 8.dp)
        )

        // Top frosted floating bar: Exit Fullscreen + Resolution + Render MP4
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                onClick = onExitFullscreen,
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.56f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                modifier = Modifier.testTag("fullscreen_exit_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.FullscreenExit,
                        contentDescription = "Exit fullscreen",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Exit",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White
                    )
                }
            }

            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
            ) {
                Text(
                    text = "${project.width}×${project.height} • ${project.frameRateNumerator}fps",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.88f),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }

            StudioPrimaryPillButton(
                text = "Render MP4",
                leadingIcon = Icons.Default.Movie,
                onClick = onOpenRenderExport,
                hapticsEnabled = hapticsEnabled,
                modifier = Modifier.defaultMinSize(minHeight = 40.dp),
                testTag = "fullscreen_render_mp4_button"
            )
        }

        // Bottom frosted transport & scrub bar
        Surface(
            color = Color.Black.copy(alpha = 0.62f),
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = formatTimecodeUs(playheadUs),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White
                    )
                    Text(
                        text = formatTimecodeUs(totalDurationUs),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.72f)
                    )
                }
                Slider(
                    value = playheadUs.toFloat().coerceIn(0f, totalDurationUs.toFloat()),
                    onValueChange = { pos -> onSeekToUs(pos.toLong()) },
                    valueRange = 0f..totalDurationUs.toFloat().coerceAtLeast(1f),
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.primary,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                        inactiveTrackColor = Color.White.copy(alpha = 0.24f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("fullscreen_scrub_slider")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StudioIconButton(
                        icon = Icons.Default.SkipPrevious,
                        contentDescription = "Previous clip",
                        onClick = onPrevClip,
                        containerColor = Color.Transparent,
                        tint = Color.White,
                        hapticsEnabled = hapticsEnabled,
                        testTag = "fullscreen_prev_clip"
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Surface(
                        onClick = onTogglePlayPause,
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("fullscreen_play_pause")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (isPlaying) "Pause" else "Play",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    StudioIconButton(
                        icon = Icons.Default.SkipNext,
                        contentDescription = "Next clip",
                        onClick = onNextClip,
                        containerColor = Color.Transparent,
                        tint = Color.White,
                        hapticsEnabled = hapticsEnabled,
                        testTag = "fullscreen_next_clip"
                    )
                }
            }
        }
    }
}

private fun formatTimecodeUs(us: Long): String {
    val totalSec = (us / 1_000_000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return String.format(Locale.US, "%02d:%02d", mins, secs)
}

private data class PreviewPlaybackSlice(
    val clipId: String,
    val assetId: String,
    val mediaType: MediaType,
    val timelineStartUs: Long,
    val durationUs: Long,
    val mediaItem: MediaItem
)

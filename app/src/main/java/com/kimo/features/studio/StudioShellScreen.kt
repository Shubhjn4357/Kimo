package com.kimo.features.studio

import androidx.activity.compose.BackHandler
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.util.UnstableApi
import com.kimo.core.color.ColorGradingEngine
import com.kimo.core.model.DoodlePoint
import com.kimo.core.model.DoodleStrokeSpec
import com.kimo.core.model.EditorProject
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.design.components.StudioLoadingSpinner
import com.kimo.design.components.StudioSelectableChip
import com.kimo.design.tokens.KimoDesign
import com.kimo.design.tokens.KimoSpacing
import com.kimo.features.ProjectLoadState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun StudioShellScreen(
    state: StudioShellState,
    timelineActions: StudioTimelineActions,
    projectActions: StudioProjectActions
) {
    LaunchedEffect(state.projectId) {
        projectActions.onLoadProject(state.projectId)
    }

    LaunchedEffect(state.notification) {
        if (state.notification != null) {
            delay(3000L)
            projectActions.onDismissNotification()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        when (val projectState = state.projectState) {
            ProjectLoadState.Idle, ProjectLoadState.Loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding(),
                    contentAlignment = Alignment.Center
                ) {
                    StudioLoadingSpinner(
                        color = MaterialTheme.colorScheme.primary,
                        size = 32.dp,
                        strokeWidth = 3.dp
                    )
                }
            }

            is ProjectLoadState.Error -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .padding(KimoSpacing.lg),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = projectState.message,
                        style = MaterialTheme.typography.titleMedium,
                        color = KimoDesign.colors.destructive
                    )
                    Spacer(modifier = Modifier.height(KimoSpacing.md))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(KimoSpacing.sm),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StudioSelectableChip(
                            label = "Retry",
                            selected = true,
                            onClick = { projectActions.onLoadProject(state.projectId) },
                            testTag = "studio_error_retry"
                        )
                        StudioSelectableChip(
                            label = "Back to Create Hub",
                            selected = false,
                            onClick = projectActions.onBack,
                            testTag = "studio_error_back"
                        )
                    }
                }
            }

            is ProjectLoadState.Ready -> {
                val project = projectState.project
                val hasAnyMediaOrClip = remember(project.assets, project.tracks) {
                    project.assets.isNotEmpty() || project.tracks.any { it.clips.isNotEmpty() }
                }
                if (!hasAnyMediaOrClip) {
                    StudioMediaRequiredGate(
                        hapticsEnabled = state.hapticsEnabled,
                        onUploadMediaClick = { projectActions.onOpenBulkUploadInline(null) },
                        onBack = projectActions.onBack
                    )
                } else {
                    StudioShellReadyBody(
                        state = state,
                        timelineActions = timelineActions,
                        projectActions = projectActions,
                        project = project
                    )
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun StudioShellReadyBody(
    state: StudioShellState,
    timelineActions: StudioTimelineActions,
    projectActions: StudioProjectActions,
    project: EditorProject
) {
    val view = LocalView.current
    val context = LocalContext.current
    val ui = rememberStudioShellUiState(state.projectId)

    var timelineHeightFraction by rememberSaveable {
        mutableFloatStateOf(
            if (state.initialTimelineHeightFraction <= 0.01f) TIMELINE_COLLAPSED_FRACTION
            else state.initialTimelineHeightFraction.coerceIn(TIMELINE_MIN_OPEN_FRACTION, TIMELINE_MAX_FRACTION)
        )
    }
    var hasUserResizedTimeline by remember { mutableStateOf(false) }
    LaunchedEffect(state.initialTimelineHeightFraction) {
        if (!hasUserResizedTimeline) {
            timelineHeightFraction = if (state.initialTimelineHeightFraction <= 0.01f) {
                TIMELINE_COLLAPSED_FRACTION
            } else {
                state.initialTimelineHeightFraction.coerceIn(TIMELINE_MIN_OPEN_FRACTION, TIMELINE_MAX_FRACTION)
            }
        }
    }

    BackHandler {
        when {
            ui.isFullscreenPreview -> ui.isFullscreenPreview = false
            ui.showEditorTeleprompter -> ui.showEditorTeleprompter = false
            ui.showVoiceoverRecordBar -> ui.showVoiceoverRecordBar = false
            state.compoundEditPath.isNotEmpty() -> timelineActions.onPopCompoundScope()
            else -> projectActions.onBack()
        }
    }

    val scopedProject = remember(project, state.compoundEditPath) {
        com.kimo.core.timeline.TimelineEngine.resolveScopedProjectForCompound(
            rootProject = project,
            compoundPath = state.compoundEditPath
        )
    }
    val compoundBreadcrumbLabels = remember(project.compoundClips, state.compoundEditPath) {
        state.compoundEditPath.map { specId ->
            val label = project.compoundClips.firstOrNull { it.id == specId }?.name ?: "Compound"
            specId to label
        }
    }

    LaunchedEffect(state.selectedClipId) {
        if (state.selectedClipId != null) {
            ui.forceGlobalTools = false
            ui.activeGlobalHub = null
        }
        ui.isChromaEyedropperActive = false
        ui.isHslCanvasTouchActive = false
    }
    LaunchedEffect(ui.activeTool, ui.compositeTab) {
        if (ui.activeTool != StudioToolOption.COMPOSITE || ui.compositeTab != StudioCompositeTab.CHROMA) {
            ui.isChromaEyedropperActive = false
        }
        if (ui.activeTool != StudioToolOption.COLOR) {
            ui.isHslCanvasTouchActive = false
        }
    }

    val coverPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            projectActions.onImportGalleryCover(uri)
        }
    }

    val relinkLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val targetId = ui.relinkTargetAssetId
        ui.relinkTargetAssetId = null
        if (uri != null && targetId != null) {
            projectActions.onRelinkAsset(targetId, uri)
        }
    }

    val relinkFallbackLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        val targetId = ui.relinkTargetAssetId
        ui.relinkTargetAssetId = null
        if (uri != null && targetId != null) {
            projectActions.onRelinkAsset(targetId, uri)
        }
    }

    val studioScope = rememberCoroutineScope()
    var isAnalyzingCopycat by remember { mutableStateOf(false) }

    val handleCopycatUri: (android.net.Uri) -> Unit = { uri ->
        isAnalyzingCopycat = true
        studioScope.launch {
            val extracted = runCatching {
                ColorGradingEngine.extractColorGradeFromImageUri(context, uri)
            }.getOrNull()
            isAnalyzingCopycat = false
            if (extracted != null) {
                val (grade, sourceLabel) = extracted
                timelineActions.onApplyCopycatColorGrade(grade, "Copycat · $sourceLabel")
            }
        }
    }

    val copycatImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            handleCopycatUri(uri)
        }
    }

    val copycatFallbackLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            handleCopycatUri(uri)
        }
    }

    val lutPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            timelineActions.onImportCubeLut(uri)
        }
    }

    val lutFallbackLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            timelineActions.onImportCubeLut(uri)
        }
    }

    val timelineViewModel: MultiTrackTimelineViewModel = viewModel()
    val timelineUiState by timelineViewModel.uiState.collectAsStateWithLifecycle()

    val playback = rememberStudioPlaybackController(
        project = scopedProject,
        context = context,
        view = view,
        thumbnailsByAssetId = state.thumbnailsByAssetId,
        missingAssetIds = state.missingAssetIds,
        selectedTrackId = state.selectedTrackId,
        selectedClipId = state.selectedClipId,
        timelineZoom = state.timelineZoom,
        snapEnabled = state.snapEnabled,
        canUndo = state.canUndo,
        canRedo = state.canRedo,
        optimizeForFasterEditing = state.optimizeForFasterEditing,
        previewFrameRateCap = state.previewFrameRateCap,
        defaultNoiseCleanEnabled = state.defaultNoiseCleanEnabled,
        defaultNoiseCleanPreset = state.defaultNoiseCleanPreset,
        voiceoverRecordingState = state.voiceoverRecordingState,
        monitorVideoWhileRecording = ui.monitorVideoWhileRecording,
        activeTool = ui.activeTool,
        timelineViewModel = timelineViewModel,
        audioCompareBypass = timelineUiState.audioCompareBypass,
        hapticsEnabled = state.hapticsEnabled,
        onPlayheadChanged = timelineActions.onPlayheadChanged,
        onFlushPendingSave = projectActions.onFlushPendingSave
    )

    val contextualTools = remember(playback.selectedTrackType, ui.forceGlobalTools, state.simpleStudioMode) {
        StudioContextualTools.resolveTools(
            selectedTrackType = playback.selectedTrackType,
            forceGlobalTools = ui.forceGlobalTools,
            simpleMode = state.simpleStudioMode
        )
    }

    var pendingOpenTool by remember(project.id) { mutableStateOf<StudioToolOption?>(null) }
    LaunchedEffect(contextualTools, pendingOpenTool) {
        val pending = pendingOpenTool
        if (pending != null) {
            if (pending in contextualTools) {
                ui.activeTool = pending
                pendingOpenTool = null
            }
        } else if (ui.activeTool != null && ui.activeTool !in contextualTools) {
            ui.activeTool = null
        }
    }

    LaunchedEffect(
        ui.activeTool,
        ui.trackingReticleDraft.selectionMode,
        ui.trackingReticleDraft.targetType,
        playback.effectiveVisualClip?.id
    ) {
        if (ui.activeTool == StudioToolOption.TRACKING) {
            playback.onPausePlayback()
            ui.isMotionTrackMode = true
            if (ui.trackingReticleDraft.selectionMode == com.kimo.core.model.TrackingSelectionMode.AUTO) {
                timelineActions.onAutoDetectTrackingBox(
                    ui.trackingReticleDraft.targetType,
                    playback.playheadUs
                ) { rect ->
                    ui.trackingReticleDraft = ui.trackingReticleDraft.copy(
                        left = rect.left,
                        top = rect.top,
                        right = rect.right,
                        bottom = rect.bottom
                    )
                }
            }
        } else if (ui.activeTool != StudioToolOption.MOTION) {
            ui.isMotionTrackMode = false
        }
    }


    val workspaceBottomClearance = 66.dp
    var isTimelineClipDragging by remember(project.id) { mutableStateOf(false) }
    var isCanvasAssetDragging by remember(project.id) { mutableStateOf(false) }
    val isDistractionFreeDrag = isTimelineClipDragging || isCanvasAssetDragging

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0B0E))
            .statusBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .padding(bottom = if (isDistractionFreeDrag) 0.dp else workspaceBottomClearance),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 820.dp)
                    .fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (!isDistractionFreeDrag) {
                    StudioTopHeaderRow(
                        project = project,
                        deviceCodecProfile = state.deviceCodecProfile,
                        optimizeForFasterEditing = state.optimizeForFasterEditing,
                        onToggleOptimizeForFasterEditing = timelineActions.onToggleOptimizeForFasterEditing,
                        notification = state.notification,
                        missingAssetIds = state.missingAssetIds,
                        showProjectDropdown = ui.showProjectDropdown,
                        showFormatPopover = ui.showFormatPopover,
                        hapticsEnabled = state.hapticsEnabled,
                        onBack = projectActions.onBack,
                        onShowProjectDropdownChange = { ui.showProjectDropdown = it },
                        onShowFormatPopoverChange = { ui.showFormatPopover = it },
                        onOpenRenameDialog = {
                            ui.renameInput = project.name
                            ui.showRenameDialog = true
                        },
                        onOpenBrandKitDrawer = { ui.showBrandKitDrawer = true },
                        onOpenEditHistoryDialog = { ui.showEditHistoryDialog = true },
                        onOpenCoverOptionsSheet = { ui.showCoverOptionsSheet = true },
                        onOpenSearchSheet = {
                            playback.onPausePlayback()
                            ui.showProjectSearchSheet = true
                        },
                        onUpdateProjectVideoFormat = timelineActions.onUpdateProjectVideoFormat,
                        onUpdateAspect = timelineActions.onUpdateAspect,
                        onOpenExportDrawer = {
                            playback.onPausePlayback()
                            projectActions.onResetExportState()
                            ui.showExportDrawer = true
                        },
                        onDismissNotification = projectActions.onDismissNotification,
                        onRelinkAssetClick = { assetId ->
                            ui.relinkTargetAssetId = assetId
                            runCatching {
                                relinkLauncher.launch(arrayOf("video/*", "image/*", "audio/*"))
                            }.onFailure {
                                runCatching { relinkFallbackLauncher.launch("*/*") }
                            }
                        },
                        simpleStudioMode = state.simpleStudioMode,
                        onToggleSimpleStudioMode = projectActions.onToggleSimpleStudioMode,
                        onOpenQuickGuide = { ui.showStudioCoachmarkOverride = true }
                    )
                }

                StudioMainWorkspacePane(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    project = scopedProject,
                    player = playback.player,
                    hardwarePlayerActive = playback.hardwarePlayerActive,
                    playheadUs = playback.playheadUs,
                    timelineSnapshot = playback.timelineSnapshot,
                    selectedTrack = playback.selectedTrack,
                    selectedTrackId = state.selectedTrackId,
                    selectedClipId = state.selectedClipId,
                    selectedClip = playback.selectedClip,
                    selectedTrackType = playback.selectedTrackType,
                    activeSubtitleCue = playback.activeSubtitleCue,
                    subtitleDisplayMode = state.subtitleDisplayMode,
                    thumbnailsByAssetId = state.thumbnailsByAssetId,
                    waveformsByKey = state.waveformsByKey,
                    showTimelineWaveforms = state.showTimelineWaveforms,
                    coverPreviewModel = playback.coverPreviewModel,
                    timelineZoom = state.timelineZoom,
                    timelineHeightFraction = timelineHeightFraction,
                    isPlaying = playback.isPlaying,
                    isScrubbing = playback.isScrubbing,
                    canUndo = state.canUndo,
                    canRedo = state.canRedo,
                    isFullscreenPreview = ui.isFullscreenPreview,
                    showMoreMenu = ui.showMoreMenu,
                    showSafeZoneOverlay = ui.showSafeZoneOverlay,
                    snapEnabled = state.snapEnabled,
                    rippleEnabled = state.rippleEnabled,
                    colorCompareBefore = ui.colorCompareBefore,
                    activeTool = ui.activeTool,
                    doodleDraftStrokes = ui.doodleDraftStrokes,
                    doodleActivePoints = ui.doodleActivePoints,
                    doodleColorHex = ui.doodleColorHex,
                    doodleStrokeWidthNorm = ui.doodleStrokeWidthNorm,
                    doodleBrushStyle = ui.doodleBrushStyle,
                    doodleOpacity = ui.doodleOpacity,
                    doodleAnimation = ui.doodleAnimation,
                    doodleAnimationSpeed = ui.doodleAnimationSpeed,
                    doodleLoopAnimation = ui.doodleLoopAnimation,
                    doodleReplayEpoch = ui.doodleReplayEpoch,
                    splitPulseNonce = ui.splitPulseNonce,
                    lastSplitCutUs = ui.lastSplitCutUs,
                    isTimelineClipDragging = isTimelineClipDragging,
                    isCanvasAssetDragging = isCanvasAssetDragging,
                    isDistractionFreeDrag = isDistractionFreeDrag,
                    hapticsEnabled = state.hapticsEnabled,
                    onTimelineHeightFractionChange = { next ->
                        hasUserResizedTimeline = true
                        timelineHeightFraction = next
                    },
                    onCommitTimelineHeightFraction = { committed ->
                        hasUserResizedTimeline = true
                        timelineHeightFraction = committed
                        timelineActions.onTimelineHeightFractionChange(committed)
                    },
                    onPausePlayback = playback.onPausePlayback,
                    onPauseForScrub = playback.onPausePlaybackForScrub,
                    onScrubStart = playback.onScrubStart,
                    onScrubToUs = playback.onScrubToUs,
                    onScrubEnd = playback.onScrubEnd,
                    onSeekToUs = playback.onSeekToUs,
                    onTogglePlayPause = playback.onTogglePlayPause,
                    onTimelineZoomChange = timelineActions.onTimelineZoomChange,
                    onSelectClip = timelineActions.onSelectClip,
                    onBeginTransformEdit = timelineActions.onBeginTransformEdit,
                    onUpdateSelectedTransform = timelineActions.onUpdateSelectedTransform,
                    onResetSelectedTransform = timelineActions.onResetSelectedTransform,
                    onDeleteClipById = timelineActions.onDeleteClipById,
                    onDuplicateSelectedClip = timelineActions.onDuplicateSelectedClip,
                    onToggleTrackLock = timelineActions.onToggleTrackLock,
                    onToggleTrackVisibility = timelineActions.onToggleTrackVisibility,
                    onToggleTrackMute = timelineActions.onToggleTrackMute,
                    onShiftClipLayerOrder = timelineActions.onShiftClipLayerOrder,
                    onUndo = timelineActions.onUndo,
                    onRedo = timelineActions.onRedo,
                    onToggleFullscreen = { ui.isFullscreenPreview = !ui.isFullscreenPreview },
                    onSetShowMoreMenu = { ui.showMoreMenu = it },
                    onToggleSafeZoneOverlay = { ui.showSafeZoneOverlay = !ui.showSafeZoneOverlay },
                    onActiveToolChange = { ui.activeTool = it },
                    onDoodleDragStart = { nx, ny ->
                        playback.onPausePlayback()
                        ui.doodleActivePoints = listOf(DoodlePoint(nx, ny))
                    },
                    onDoodleDragMove = { nx, ny ->
                        ui.doodleActivePoints = ui.doodleActivePoints + DoodlePoint(nx, ny)
                    },
                    onDoodleDragEnd = {
                        val simplified = StudioDoodleEngine.simplifyStroke(ui.doodleActivePoints)
                        if (simplified.size >= 2) {
                            ui.doodleDraftStrokes = ui.doodleDraftStrokes + DoodleStrokeSpec(
                                id = "st_${System.nanoTime()}",
                                points = simplified,
                                colorHex = ui.doodleColorHex,
                                strokeWidthNorm = ui.doodleStrokeWidthNorm,
                                brushStyle = ui.doodleBrushStyle,
                                opacity = ui.doodleOpacity
                            )
                        }
                        ui.doodleActivePoints = emptyList()
                    },
                    onCanvasAssetDragActiveChanged = { dragging ->
                        isCanvasAssetDragging = dragging
                        if (dragging) playback.onPausePlaybackForScrub()
                    },
                    onTimelineClipDragActiveChanged = { dragging ->
                        isTimelineClipDragging = dragging
                        if (dragging) playback.onPausePlaybackForScrub()
                    },
                    onMoveClipAcrossTracks = timelineActions.onMoveClipAcrossTracks,
                    onMoveClipAcrossTracksPreSnapped = timelineActions.onMoveClipAcrossTracksPreSnapped,
                    onReorderClipInTrack = timelineActions.onReorderClipInTrack,
                    onTrimClipStart = timelineActions.onTrimClipStart,
                    onTrimClipStartPreSnapped = timelineActions.onTrimClipStartPreSnapped,
                    onTrimClipEnd = timelineActions.onTrimClipEnd,
                    onTrimClipEndPreSnapped = timelineActions.onTrimClipEndPreSnapped,
                    onAddKeyframeAtPlayhead = timelineActions.onAddKeyframeAtPlayhead,
                    onRemoveKeyframesNearPlayhead = timelineActions.onRemoveKeyframesNearPlayhead,
                    onToggleKeyframeAtPlayhead = timelineActions.onToggleKeyframeAtPlayhead,
                    onToggleSnap = timelineActions.onToggleSnap,
                    onToggleRipple = timelineActions.onToggleRipple,
                    onOpenBulkUploadInline = projectActions.onOpenBulkUploadInline,
                    onOpenBulkUploadStack = projectActions.onOpenBulkUploadStack,
                    onOpenAiAnalyzeDrawer = { ui.showAiAnalyzeDrawer = true },
                    onOpenCopilotDrawer = { ui.showCopilotDrawer = true },
                    onOpenSubtitlesDrawer = { ui.showSubtitlesDrawer = true },
                    onOpenFillerRemovalDrawer = { ui.showFillerRemovalDrawer = true },
                    onOpenSoundLibraryDrawer = { replaceId ->
                        ui.soundReplaceTargetClipId = replaceId
                        ui.showSoundLibraryDrawer = true
                    },
                    onOpenBrandKitDrawer = { ui.showBrandKitDrawer = true },
                    onOpenThumbnailStudio = projectActions.onOpenThumbnailStudio,
                    onOpenEditHistoryDialog = { ui.showEditHistoryDialog = true },
                    onOpenCoverOptionsSheet = { ui.showCoverOptionsSheet = true },
                    onOpenTransitionsDrawer = { _, _ -> ui.showTransitionsDrawer = true },
                    onOpenMediaLibraryDrawer = { ui.showMediaLibraryDrawer = true },
                    onOpenAudioDrawer = { tab ->
                        ui.audioDrawerInitialTab = tab
                        ui.showAudioVoiceoverDrawer = true
                    },
                    onRequestDeleteClipConfirm = { ui.showDeleteClipConfirm = true },
                    onOpenAddTextDialog = {
                        ui.addTextInput = ""
                        ui.showAddTextDialog = true
                    },
                    isMaskEditMode = ui.activeTool == StudioToolOption.COMPOSITE &&
                        ui.compositeTab == StudioCompositeTab.MASK,
                    isChromaEyedropperActive = ui.activeTool == StudioToolOption.COMPOSITE &&
                        ui.compositeTab == StudioCompositeTab.CHROMA &&
                        ui.isChromaEyedropperActive,
                    onUpdateVideoMask = { mask, recordUndo ->
                        timelineActions.onUpdateClipVideoMask(mask, playback.playheadUs, recordUndo)
                    },
                    onToggleMaskKeyframe = {
                        timelineActions.onToggleClipMaskKeyframe(playback.playheadUs)
                    },
                    onSampleChromaColor = { sampledHex, commit ->
                        val base = playback.effectiveVisualClip?.chromaKey ?: com.kimo.core.model.ChromaKeySpec()
                        timelineActions.onUpdateClipChromaKey(
                            base.copy(enabled = true, keyColorHex = sampledHex),
                            commit
                        )
                    },
                    onDismissChromaEyedropper = { ui.isChromaEyedropperActive = false },
                    isAudioEnvelopeEditMode = ui.isAudioEnvelopeEditMode,
                    reversingProgressByClipId = state.reversingProgressByClipId,
                    onToggleAudioEnvelopeEditMode = { ui.isAudioEnvelopeEditMode = it },
                    onAddMarkerAtUs = timelineActions.onAddTimelineMarker,
                    onUpdateMarker = timelineActions.onUpdateTimelineMarker,
                    onDeleteMarker = timelineActions.onDeleteTimelineMarker,
                    onUpsertVolumeEnvelopePoint = timelineActions.onUpsertVolumeEnvelopePoint,
                    onDeleteVolumeEnvelopePoint = timelineActions.onDeleteVolumeEnvelopePoint,
                    showFloatingScopes = ui.showFloatingScopes,
                    floatingScopeMode = ui.floatingScopeMode,
                    onCycleFloatingScopeMode = { nextMode -> ui.floatingScopeMode = nextMode },
                    onDismissFloatingScopes = { ui.showFloatingScopes = false },
                    isHslCanvasTouchActive = ui.activeTool == StudioToolOption.COLOR && ui.isHslCanvasTouchActive,
                    selectedHslBand = ui.selectedHslBand,
                    onSelectHslBand = { band -> ui.selectedHslBand = band },
                    onUpdateHslBandFromCanvas = { band, adj, commit ->
                        val baseGrade = playback.effectiveVisualClip?.colorGrade
                            ?: com.kimo.core.model.ColorGradeSpec()
                        val nextBands = baseGrade.hslBands.toMutableMap()
                        if (adj.isNeutral) nextBands.remove(band) else nextBands[band] = adj
                        if (commit) timelineActions.onBeginTransformEdit()
                        timelineActions.onUpdateColorGrade(
                            baseGrade.copy(enabled = true, hslBands = nextBands)
                        )
                    },
                    onDismissHslCanvasTouch = { ui.isHslCanvasTouchActive = false },
                    isMotionTrackMode = ui.isMotionTrackMode,
                    trackingReticleDraft = ui.trackingReticleDraft,
                    trackingProgress = playback.effectiveVisualClip?.let { state.trackingProgressByClipId[it.id] },
                    onTrackingReticleChange = { next -> ui.trackingReticleDraft = next },
                    onStartMotionTrack = { draft ->
                        playback.onPausePlayback()
                        if (ui.activeTool == StudioToolOption.TRACKING ||
                            playback.selectedTrackType == null ||
                            playback.selectedTrackType == com.kimo.core.model.TrackType.VIDEO
                        ) {
                            timelineActions.onTrackTargetFromTool(draft, playback.playheadUs)
                        } else {
                            timelineActions.onTrackOverlayTarget(draft)
                        }
                    },
                    onDismissMotionTrack = { ui.isMotionTrackMode = false },
                    isPrivacyBlurEditMode = ui.activeTool == StudioToolOption.COMPOSITE &&
                        ui.compositeTab == StudioCompositeTab.PRIVACY &&
                        ui.isPrivacyBlurEditMode,
                    selectedPrivacyBlurRegionId = ui.selectedPrivacyBlurRegionId,
                    onSelectPrivacyBlurRegion = { id -> ui.selectedPrivacyBlurRegionId = id },
                    onUpdatePrivacyBlurRegion = timelineActions.onUpdatePrivacyBlurRegion,
                    onTrackPrivacyBlurRegion = { reg ->
                        playback.onPausePlayback()
                        timelineActions.onTrackPrivacyBlurRegion(reg)
                    },
                    onDismissPrivacyBlurEdit = { ui.isPrivacyBlurEditMode = false },
                    autoReframeProgress = state.autoReframeProgress,
                    onQuickAutoReframe = {
                        playback.onPausePlayback()
                        timelineActions.onRunAutoReframeOnClip(ui.autoReframePacing)
                    },
                    trimMode = state.timelineTrimMode,
                    onTrimModeChange = timelineActions.onSetTimelineTrimMode,
                    isCompoundMultiSelectMode = state.isCompoundMultiSelectMode,
                    multiSelectedClipIds = state.multiSelectedClipIds,
                    onToggleCompoundMultiSelectMode = timelineActions.onSetCompoundMultiSelectMode,
                    onToggleMultiSelectClipId = timelineActions.onToggleMultiSelectClipId,
                    onCreateCompoundFromMultiSelect = timelineActions.onCreateCompoundFromMultiSelect,
                    onEnterCompoundClip = timelineActions.onEnterCompoundClip,
                    onUngroupCompoundClip = timelineActions.onUngroupCompoundClip,
                    compoundBreadcrumbLabels = compoundBreadcrumbLabels,
                    onJumpToCompoundBreadcrumb = timelineActions.onJumpToCompoundLevel,
                    onExitCompoundScope = timelineActions.onPopCompoundScope,
                    onUngroupActiveCompoundScope = timelineActions.onUngroupActiveCompoundScope,
                    slipPreview = state.slipPreviewState,
                    slidePreview = state.slidePreviewState,
                    onSlipDragPreview = timelineActions.onPreviewSlipClipWindow,
                    onSlipDragCommit = timelineActions.onCommitSlipClipWindow,
                    onSlipDragCancel = timelineActions.onClearSlipPreview,
                    onSlideDragPreview = timelineActions.onPreviewSlideClipBetweenNeighbors,
                    onSlideDragCommit = timelineActions.onCommitSlideClipBetweenNeighbors,
                    onSlideDragCancel = timelineActions.onClearSlidePreview,
                    onResetChromaKey = {
                        timelineActions.onUpdateClipChromaKey(
                            com.kimo.core.model.ChromaKeySpec(),
                            true
                        )
                    },
                    onResetMotionTrack = {
                        ui.trackingReticleDraft = TrackingReticleDraft()
                        timelineActions.onClearClipMotionTrack()
                    },
                    onResetPrivacyBlur = {
                        val targetClip = playback.effectiveVisualClip
                        val regions = targetClip?.privacyBlurRegions.orEmpty()
                        val activeReg = regions.firstOrNull { it.id == ui.selectedPrivacyBlurRegionId }
                            ?: regions.firstOrNull()
                        if (activeReg != null) {
                            timelineActions.onUpdatePrivacyBlurRegion(
                                activeReg.copy(
                                    centerX = 0.5f,
                                    centerY = 0.5f,
                                    width = 0.28f,
                                    height = 0.28f
                                ),
                                true
                            )
                        }
                    },
                    onResetDoodleDraw = {
                        ui.doodleDraftStrokes = emptyList()
                        ui.doodleActivePoints = emptyList()
                    },
                    onDismissDoodleDraw = {
                        ui.activeTool = null
                        ui.doodleDraftStrokes = emptyList()
                        ui.doodleActivePoints = emptyList()
                        ui.doodleEditClipId = null
                    },
                    onResetAudioEnvelope = timelineActions.onClearVolumeEnvelope,
                    onResetCompoundMultiSelect = {
                        timelineActions.onSetCompoundMultiSelectMode(false)
                        timelineActions.onSetCompoundMultiSelectMode(true)
                    },
                    aiOverlayState = state.canvasAiOverlayState,
                    onCancelAiOverlay = projectActions.onCancelCanvasAiJob,
                    onUpdateProjectDepthTypography = timelineActions.onUpdateProjectDepthTypography,
                    onDisableProjectDepthTypographyItems = timelineActions.onDisableProjectDepthTypographyItems,
                    onAddProjectDepthTypography = timelineActions.onAddProjectDepthTypography,
                    onRemoveProjectDepthTypography = timelineActions.onRemoveProjectDepthTypography,
                    selectedDepthTextId = ui.selectedDepthTextId,
                    onSelectDepthText = { id -> ui.selectedDepthTextId = id },
                    onReorderTrackLayer = timelineActions.onReorderTrackLayer,
                    selectedVisualElementId = ui.selectedVisualElementId,
                    onSelectVisualElement = { id -> ui.selectedVisualElementId = id },
                    onUpdateProjectVisualElements = timelineActions.onUpdateProjectVisualElements,
                    onUpdateSubtitleStyle = projectActions.onUpdateSubtitleStyle,
                    beatSnapEnabled = state.beatSnapEnabled,
                    onToggleBeatSnap = timelineActions.onToggleBeatSnap,
                    onToggleBeatMarkerAtPlayhead = timelineActions.onToggleBeatMarkerAtPlayhead,
                    onMoveBeatMarker = timelineActions.onMoveBeatMarker,
                    simpleStudioMode = state.simpleStudioMode,
                    isScreenDemoFocusPickMode = ui.isScreenDemoFocusPickMode,
                    onScreenDemoCanvasTap = { nx, ny ->
                        playback.onPausePlayback()
                        timelineActions.onPickScreenDemoFocusAtPlayhead(playback.playheadUs, nx, ny)
                        ui.isScreenDemoFocusPickMode = false
                    },
                    isManualCutoutBrushMode = ui.activeTool == StudioToolOption.CUTOUTS &&
                        playback.effectiveVisualClip?.cutout?.enabled == true &&
                        playback.effectiveVisualClip?.cutout?.mode == com.kimo.core.model.CutoutMode.MANUAL_BRUSH,
                    cutoutBrushIsAdd = ui.cutoutBrushIsAdd,
                    cutoutBrushRadiusNorm = ui.cutoutBrushRadiusNorm,
                    onCommitManualCutoutStroke = { stroke ->
                        val currentCutout = playback.effectiveVisualClip?.cutout
                            ?: com.kimo.core.model.ClipCutoutSpec(
                                enabled = true,
                                mode = com.kimo.core.model.CutoutMode.MANUAL_BRUSH
                            )
                        timelineActions.onUpdateClipCutout(
                            currentCutout.copy(
                                enabled = true,
                                mode = com.kimo.core.model.CutoutMode.MANUAL_BRUSH,
                                manualStrokes = currentCutout.manualStrokes + stroke
                            )
                        )
                    },
                    onCutoutBrushIsAddChange = { isAdd -> ui.cutoutBrushIsAdd = isAdd }
                )
            }
        }

        StudioFirstEditCoachmarkOverlay(
            visible = (!state.studioCoachmarkCompleted || ui.showStudioCoachmarkOverride) &&
                !isDistractionFreeDrag &&
                !ui.isFullscreenPreview &&
                ui.activeTool == null,
            simpleStudioMode = state.simpleStudioMode,
            hapticsEnabled = state.hapticsEnabled,
            onSelectSimpleMode = projectActions.onToggleSimpleStudioMode,
            onDismissComplete = {
                ui.showStudioCoachmarkOverride = false
                projectActions.onCompleteStudioCoachmark()
            },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .zIndex(55f)
                .navigationBarsPadding()
                .padding(bottom = 78.dp)
        )

        StudioFloatingToolHost(
            state = state,
            timelineActions = timelineActions,
            projectActions = projectActions,
            project = scopedProject,
            ui = ui,
            playback = playback,
            timelineViewModel = timelineViewModel,
            isDistractionFreeDrag = isDistractionFreeDrag,
            isAnalyzingCopycat = isAnalyzingCopycat,
            onRequestCopycatImagePicker = {
                val primaryLaunched = runCatching {
                    copycatImageLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                }.isSuccess
                if (!primaryLaunched) {
                    runCatching { copycatFallbackLauncher.launch("image/*") }
                }
            },
            onRequestImportCubeLutPicker = {
                val primaryLaunched = runCatching {
                    lutPickerLauncher.launch(arrayOf("*/*"))
                }.isSuccess
                if (!primaryLaunched) {
                    runCatching { lutFallbackLauncher.launch("*/*") }
                }
            }
        )

        StudioBottomDockWrapper(
            state = state,
            timelineActions = timelineActions,
            projectActions = projectActions,
            project = scopedProject,
            ui = ui,
            playback = playback,
            contextualTools = contextualTools,
            isDistractionFreeDrag = isDistractionFreeDrag
        )
    }

    StudioDialogsHostWrapper(
        state = state,
        timelineActions = timelineActions,
        projectActions = projectActions,
        project = scopedProject,
        ui = ui,
        playback = playback,
        timelineViewModel = timelineViewModel,
        timelineUiState = timelineUiState,
        coverPickerLauncher = coverPickerLauncher,
        onPendingOpenToolChange = { pendingOpenTool = it }
    )

    val activeClipboard = state.clipAttributeClipboard
    if (ui.showPasteAttributesDialog && activeClipboard != null) {
        StudioPasteAttributesDialog(
            clipboard = activeClipboard,
            targetClipLabel = (playback.selectedClip ?: playback.effectiveVisualClip)?.label,
            hapticsEnabled = state.hapticsEnabled,
            onPasteToSelected = { categories ->
                timelineActions.onPasteClipAttributes(categories, false)
                ui.showPasteAttributesDialog = false
            },
            onPasteToAllClips = { categories ->
                timelineActions.onPasteClipAttributes(categories, true)
                ui.showPasteAttributesDialog = false
            },
            onDismiss = { ui.showPasteAttributesDialog = false }
        )
    }

    if (ui.showScreenRecorderDialog) {
        com.kimo.features.screendemo.ScreenRecorderDialog(
            hapticsEnabled = state.hapticsEnabled,
            onDismiss = { ui.showScreenRecorderDialog = false }
        )
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun BoxScope.StudioFloatingToolHost(
    state: StudioShellState,
    timelineActions: StudioTimelineActions,
    projectActions: StudioProjectActions,
    project: EditorProject,
    ui: StudioShellUiState,
    playback: StudioPlaybackController,
    timelineViewModel: MultiTrackTimelineViewModel,
    isDistractionFreeDrag: Boolean,
    isAnalyzingCopycat: Boolean = false,
    onRequestCopycatImagePicker: (() -> Unit)? = null,
    onRequestImportCubeLutPicker: (() -> Unit)? = null
) {
    val activeFloatingTool = ui.activeTool
    val isHubSubStripVisible = (playback.selectedTrackType == null || ui.forceGlobalTools) &&
        ui.activeGlobalHub != null
    StudioFloatingToolOverlay(
        visible = activeFloatingTool != null && !isDistractionFreeDrag,
        title = activeFloatingTool?.label.orEmpty(),
        subtitle = playback.selectedClip?.let {
            "${StudioContextualTools.contextBadgeLabel(playback.selectedTrackType)} • ${it.label.take(24)}"
        } ?: "Project Settings",
        icon = activeFloatingTool?.icon ?: EditorIcons.Layers,
        hapticsEnabled = state.hapticsEnabled,
        onDismiss = { ui.activeTool = null },
        testTag = "studio_floating_panel_${activeFloatingTool?.name?.lowercase() ?: "none"}",
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .zIndex(60f)
            .navigationBarsPadding()
            .padding(bottom = if (isHubSubStripVisible) 114.dp else 66.dp)
    ) {
        StudioFloatingToolPanelBody(
            activeFloatingTool = activeFloatingTool,
            project = project,
            selectedTrackId = state.selectedTrackId,
            selectedClipId = state.selectedClipId,
            selectedClip = playback.selectedClip,
            effectiveVisualClip = playback.effectiveVisualClip,
            selectedTrackType = playback.selectedTrackType,
            assetMap = playback.assetMap,
            thumbnailsByAssetId = state.thumbnailsByAssetId,
            waveformsByKey = state.waveformsByKey,
            selectedClipPreviewModel = playback.selectedClipPreviewModel,
            playheadUs = playback.playheadUs,
            totalDurationUs = playback.timelineSnapshot.totalDurationUs,
            isPlaying = playback.isPlaying,
            activeSubtitleCue = playback.activeSubtitleCue,
            activeAudioSpec = playback.activeAudioSpec,
            noiseCleanEnabled = playback.noiseCleanEnabled,
            noisePreset = playback.noisePreset,
            colorCompareBefore = ui.colorCompareBefore,
            notesDraft = playback.notesDraft,
            shrutiModelInstalled = state.shrutiModelInstalled,
            copiedKeyframesCount = state.copiedKeyframesCount,
            hapticsEnabled = state.hapticsEnabled,
            simpleStudioMode = state.simpleStudioMode,
            savedCameraLooks = state.savedCameraLooks,
            doodleDraftStrokes = ui.doodleDraftStrokes,
            doodleColorHex = ui.doodleColorHex,
            doodleStrokeWidthNorm = ui.doodleStrokeWidthNorm,
            doodleBrushStyle = ui.doodleBrushStyle,
            doodleOpacity = ui.doodleOpacity,
            doodleAnimation = ui.doodleAnimation,
            doodleAnimationSpeed = ui.doodleAnimationSpeed,
            doodleLoopAnimation = ui.doodleLoopAnimation,
            doodleEditClipId = ui.doodleEditClipId,
            cutoutBrushIsAdd = ui.cutoutBrushIsAdd,
            cutoutBrushRadiusNorm = ui.cutoutBrushRadiusNorm,
            onCutoutBrushIsAddChange = { ui.cutoutBrushIsAdd = it },
            onCutoutBrushRadiusChange = { ui.cutoutBrushRadiusNorm = it },
            onPausePlayback = playback.onPausePlayback,
            onSeekToUs = { targetUs -> playback.onSeekToUs(targetUs, true) },
            onStartPreviewClipPlayback = playback.onStartPreviewClipPlayback,
            onDismissTool = { ui.activeTool = null },
            onSelectClip = timelineActions.onSelectClip,
            onBeginTransformEdit = timelineActions.onBeginTransformEdit,
            onUpdateSelectedTransform = timelineActions.onUpdateSelectedTransform,
            onResetSelectedTransform = timelineActions.onResetSelectedTransform,
            onResetTransformProperty = timelineActions.onResetTransformProperty,
            onResetClipEffects = timelineActions.onResetClipEffects,
            onRequestDeleteClip = { ui.showDeleteClipConfirm = true },
            onUpdateSelectedImageDurationUs = timelineActions.onUpdateSelectedImageDurationUs,
            onUpdateSelectedImageStyle = timelineActions.onUpdateSelectedImageStyle,
            onApplyKenBurnsPreset = timelineActions.onApplyKenBurnsPreset,
            onAddStickerGraphic = timelineActions.onAddStickerGraphic,
            onOpenAssetsPicker = { ui.showAssetsPickerDrawer = true },
            onUpdateSelectedClipLabel = timelineActions.onUpdateSelectedClipLabel,
            onUpdateSelectedClipTextStyle = timelineActions.onUpdateSelectedClipTextStyle,
            onOpenAddTextDialog = {
                ui.addTextInput = ""
                ui.showAddTextDialog = true
            },
            onOpenAiAnalyzeDrawer = { ui.showAiAnalyzeDrawer = true },
            onApplyMotionPreset = timelineActions.onApplyMotionPreset,
            onApplyMotionRecipe = timelineActions.onApplyMotionRecipe,
            onUpdateMotionRecipeParams = timelineActions.onUpdateMotionRecipeParams,
            onPreviewMotionRecipeParams = timelineActions.onPreviewMotionRecipeParams,
            onAddKeyframeAtPlayhead = timelineActions.onAddKeyframeAtPlayhead,
            onRemoveKeyframesNearPlayhead = timelineActions.onRemoveKeyframesNearPlayhead,
            onUpdateSelectedClipEasing = timelineActions.onUpdateSelectedClipEasing,
            onToggleVisualEffect = timelineActions.onToggleVisualEffect,
            onUpdateVisualEffectIntensity = timelineActions.onUpdateVisualEffectIntensity,
            onPreviewVisualEffectIntensity = timelineActions.onPreviewVisualEffectIntensity,
            onToggleKeyframeAtPlayhead = timelineActions.onToggleKeyframeAtPlayhead,
            onCopyKeyframesAtPlayhead = timelineActions.onCopyKeyframesAtPlayhead,
            onPasteKeyframesAtPlayhead = timelineActions.onPasteKeyframesAtPlayhead,
            onDeleteKeyframeById = timelineActions.onDeleteKeyframeById,
            onResetKeyframeProperty = timelineActions.onResetKeyframeProperty,
            onUpdateSelectedClipTransitions = timelineActions.onUpdateSelectedClipTransitions,
            onSplitAtPlayhead = { posUs ->
                val didSplit = timelineActions.onSplitAtPlayhead(posUs)
                if (didSplit) {
                    ui.lastSplitCutUs = posUs
                    ui.splitPulseNonce++
                }
                didSplit
            },
            onDuplicateSelectedClip = timelineActions.onDuplicateSelectedClip,
            onInsertFreezeFrameAtPlayhead = timelineActions.onInsertFreezeFrameAtPlayhead,
            onExtractAudioFromVideo = timelineActions.onExtractAudioFromVideo,
            onStepFrames = { delta -> timelineViewModel.stepFrames(delta) },
            onMoveClip = timelineActions.onMoveClip,
            onSlipSelectedClipSourceWindow = timelineActions.onSlipSelectedClipSourceWindow,
            onToggleSelectedClipMirror = timelineActions.onToggleSelectedClipMirror,
            onDetectBeatsForSelectedClip = timelineActions.onDetectBeatsForSelectedClip,
            onSplitClipAtNextBeat = timelineActions.onSplitClipAtNextBeat,
            onUpdateSelectedClipSpeed = timelineActions.onUpdateSelectedClipSpeed,
            onUpdateSelectedClipSpeedRamp = timelineActions.onUpdateSelectedClipSpeedRamp,
            onAutoCutSilenceGaps = timelineActions.onAutoCutSilenceGaps,
            onApplySmartProjectEdit = timelineActions.onApplySmartProjectEdit,
            onReplaceClipWithUri = timelineActions.onReplaceClipWithUri,
            onUpdateColorGrade = timelineActions.onUpdateColorGrade,
            onApplyColorGradeToAllClips = timelineActions.onApplyColorGradeToAllClips,
            onApplyCopycatColorGrade = timelineActions.onApplyCopycatColorGrade,
            isAnalyzingCopycat = isAnalyzingCopycat,
            onRequestCopycatImagePicker = onRequestCopycatImagePicker,
            onRequestImportCubeLutPicker = onRequestImportCubeLutPicker,
            onResetColorGrade = timelineActions.onResetColorGrade,
            onSaveCustomColorPreset = timelineActions.onSaveCustomColorPreset,
            onImportCubeLut = timelineActions.onImportCubeLut,
            onColorCompareBeforeChange = { ui.colorCompareBefore = it },
            onOpenBrandKitDrawer = { ui.showBrandKitDrawer = true },
            onNoiseCleanChange = { checked, preset ->
                playback.onNoiseCleanStateChange(checked, preset)
                timelineActions.onUpdateNoiseClean(checked, preset)
            },
            onOpenAudioDrawer = { tab ->
                ui.audioDrawerInitialTab = tab
                ui.showAudioVoiceoverDrawer = true
            },
            onOpenVoiceoverRecordBar = { ui.showVoiceoverRecordBar = true },
            onOpenSubtitlesDrawer = { ui.showSubtitlesDrawer = true },
            onOpenFillerRemovalDrawer = { ui.showFillerRemovalDrawer = true },
            onOpenSoundLibrary = { replaceId ->
                ui.soundReplaceTargetClipId = replaceId
                ui.showSoundLibraryDrawer = true
            },
            onRelinkOrDetachAudio = timelineActions.onRelinkOrDetachAudio,
            onUpdateAudioEnhancement = timelineActions.onUpdateAudioEnhancement,
            onTrimClipStart = timelineActions.onTrimClipStart,
            onTrimClipEnd = timelineActions.onTrimClipEnd,
            onOpenBulkUploadStack = projectActions.onOpenBulkUploadStack,
            onOpenBulkUploadInline = projectActions.onOpenBulkUploadInline,
            onOpenCustomAspectDialog = {
                ui.customWidthInput = project.width.toString()
                ui.customHeightInput = project.height.toString()
                ui.showCustomAspectDialog = true
            },
            onUpdateAspect = timelineActions.onUpdateAspect,
            onNotesDraftChange = {
                playback.onNotesDraftChange(it)
                timelineActions.onUpdateNotes(it)
            },
            onOpenAsrModelDownload = projectActions.onOpenAsrModelDownload,
            onApplySubtitlePreset = projectActions.onApplySubtitlePreset,
            onUpdateSubtitleStyle = projectActions.onUpdateSubtitleStyle,
            onDoodleDraftStrokesChange = { ui.doodleDraftStrokes = it },
            onDoodleActivePointsClear = { ui.doodleActivePoints = emptyList() },
            onDoodleColorHexChange = { ui.doodleColorHex = it },
            onDoodleStrokeWidthNormChange = { ui.doodleStrokeWidthNorm = it },
            onDoodleBrushStyleChange = { ui.doodleBrushStyle = it },
            onDoodleOpacityChange = { ui.doodleOpacity = it },
            onDoodleAnimationChange = { ui.doodleAnimation = it },
            onDoodleAnimationSpeedChange = { ui.doodleAnimationSpeed = it },
            onDoodleLoopChange = { ui.doodleLoopAnimation = it },
            onDoodleReplayBump = { ui.doodleReplayEpoch++ },
            onDoodleEditClipIdClear = { ui.doodleEditClipId = null },
            onSaveDoodleClip = timelineActions.onSaveDoodleClip,
            onSaveProjectLink = projectActions.onSaveProjectLink,
            onToggleProjectLinkPin = projectActions.onToggleProjectLinkPin,
            onRemoveProjectLink = projectActions.onRemoveProjectLink,
            onUpdateClipCutout = timelineActions.onUpdateClipCutout,
            onUpdateClipRestyle = timelineActions.onUpdateClipRestyle,
            onUpdateProjectFrame = timelineActions.onUpdateProjectFrame,
            onUpdateProjectSplitCollage = timelineActions.onUpdateProjectSplitCollage,
            activeCompositeTab = ui.compositeTab,
            isChromaEyedropperActive = ui.isChromaEyedropperActive,
            onCompositeTabChange = { ui.compositeTab = it },
            onToggleChromaEyedropper = { enabled ->
                if (enabled) playback.onPausePlayback()
                ui.isChromaEyedropperActive = enabled
            },
            onUpdateClipBlendMode = timelineActions.onUpdateClipBlendMode,
            onUpdateClipVideoMask = { mask, recordUndo ->
                timelineActions.onUpdateClipVideoMask(mask, playback.playheadUs, recordUndo)
            },
            onToggleClipMaskKeyframe = {
                timelineActions.onToggleClipMaskKeyframe(playback.playheadUs)
            },
            onUpdateClipChromaKey = timelineActions.onUpdateClipChromaKey,
            onAddAdjustmentLayer = {
                ui.isChromaEyedropperActive = false
                timelineActions.onAddAdjustmentLayer(playback.playheadUs)
                ui.activeTool = StudioToolOption.COLOR
            },
            reversingProgressByClipId = state.reversingProgressByClipId,
            isAudioEnvelopeEditMode = ui.isAudioEnvelopeEditMode,
            onToggleAudioEnvelopeEditMode = { ui.isAudioEnvelopeEditMode = it },
            onToggleReverseSelectedClip = timelineActions.onToggleReverseSelectedClip,
            onApplyAutoDuckingEnvelope = timelineActions.onApplyAutoDuckingEnvelope,
            onClearVolumeEnvelope = timelineActions.onClearVolumeEnvelope,
            showFloatingScopes = ui.showFloatingScopes,
            onToggleFloatingScopes = { enabled -> ui.showFloatingScopes = enabled },
            selectedHslBand = ui.selectedHslBand,
            onSelectHslBand = { band -> ui.selectedHslBand = band },
            isHslCanvasTouchActive = ui.isHslCanvasTouchActive,
            onToggleHslCanvasTouch = { enabled ->
                if (enabled) playback.onPausePlayback()
                ui.isHslCanvasTouchActive = enabled
            },
            hasCopiedAttributes = state.clipAttributeClipboard != null,
            onCopyClipAttributes = timelineActions.onCopySelectedClipAttributes,
            onOpenPasteAttributes = { ui.showPasteAttributesDialog = true },
            onUpdateCanvasBackground = timelineActions.onUpdateCanvasBackground,
            onMatchCanvasBackgroundToFrame = {
                timelineActions.onMatchCanvasBackgroundToFrame(playback.playheadUs)
            },
            isMotionTrackMode = ui.isMotionTrackMode,
            trackingReticleDraft = ui.trackingReticleDraft,
            trackingProgressByClipId = state.trackingProgressByClipId,
            onTrackingReticleDraftChange = { ui.trackingReticleDraft = it },
            onToggleMotionTrackReticle = { enabled ->
                if (enabled) playback.onPausePlayback()
                ui.isMotionTrackMode = enabled
            },
            onAutoDetectTrackingBox = {
                playback.onPausePlayback()
                timelineActions.onAutoDetectTrackingBox(
                    ui.trackingReticleDraft.targetType,
                    playback.playheadUs
                ) { rect ->
                    ui.trackingReticleDraft = ui.trackingReticleDraft.copy(
                        left = rect.left,
                        top = rect.top,
                        right = rect.right,
                        bottom = rect.bottom
                    )
                }
            },
            onStartTrackingTool = { draft ->
                playback.onPausePlayback()
                timelineActions.onTrackTargetFromTool(draft, playback.playheadUs)
            },
            onUpdateMotionTrackSmoothness = timelineActions.onUpdateMotionTrackSmoothness,
            onClearClipMotionTrack = timelineActions.onClearClipMotionTrack,
            autoReframePacing = ui.autoReframePacing,
            autoReframeProgress = state.autoReframeProgress,
            onSelectAutoReframePacing = { pacing -> ui.autoReframePacing = pacing },
            onRunAutoReframe = {
                playback.onPausePlayback()
                timelineActions.onRunAutoReframeOnClip(ui.autoReframePacing)
            },
            selectedPrivacyRegionId = ui.selectedPrivacyBlurRegionId,
            isPrivacyEditMode = ui.isPrivacyBlurEditMode,
            onTogglePrivacyEditMode = { enabled ->
                if (enabled) playback.onPausePlayback()
                ui.isPrivacyBlurEditMode = enabled
            },
            onSelectPrivacyRegion = { id -> ui.selectedPrivacyBlurRegionId = id },
            onAddPrivacyBlurBox = {
                playback.onPausePlayback()
                val newId = timelineActions.onAddPrivacyBlurBox()
                if (newId != null) {
                    ui.selectedPrivacyBlurRegionId = newId
                    ui.isPrivacyBlurEditMode = true
                }
            },
            onAutoDetectPrivacyFaces = {
                playback.onPausePlayback()
                timelineActions.onAutoDetectPrivacyFaces()
            },
            onTrackPrivacyRegion = { reg ->
                playback.onPausePlayback()
                timelineActions.onTrackPrivacyBlurRegion(reg)
            },
            onUpdatePrivacyRegion = timelineActions.onUpdatePrivacyBlurRegion,
            onRemovePrivacyRegion = { id ->
                timelineActions.onRemovePrivacyBlurRegion(id)
                if (ui.selectedPrivacyBlurRegionId == id) {
                    ui.selectedPrivacyBlurRegionId = null
                }
            },
            onUpdateProjectDepthTypography = timelineActions.onUpdateProjectDepthTypography,
            onAddProjectDepthTypography = timelineActions.onAddProjectDepthTypography,
            onRemoveProjectDepthTypography = timelineActions.onRemoveProjectDepthTypography,
            selectedDepthTextId = ui.selectedDepthTextId,
            onSelectDepthText = { id -> ui.selectedDepthTextId = id },
            selectedVisualElementId = ui.selectedVisualElementId,
            onSelectVisualElement = { id -> ui.selectedVisualElementId = id },
            onUpdateProjectVisualElements = timelineActions.onUpdateProjectVisualElements,
            onAiStyleDepthTypography = projectActions.onAiStyleDepthTypography,
            onSaveAsCustomTemplate = projectActions.onSaveAsCustomTemplate,
            isScreenDemoFocusPickMode = ui.isScreenDemoFocusPickMode,
            onToggleScreenDemoFocusPickMode = { enabled ->
                if (enabled) playback.onPausePlayback()
                ui.isScreenDemoFocusPickMode = enabled
            },
            onUpdateScreenDemo = timelineActions.onUpdateScreenDemo,
            onAutoGenerateScreenDemoZooms = timelineActions.onAutoGenerateScreenDemoZooms,
            onAddScreenDemoZoomAtPlayhead = {
                playback.onPausePlayback()
                timelineActions.onAddScreenDemoZoomAtPlayhead(playback.playheadUs, 0.5f, 0.5f)
            },
            onAddScreenDemoTapAtPlayhead = {
                playback.onPausePlayback()
                timelineActions.onAddScreenDemoTapAtPlayhead(playback.playheadUs, 0.5f, 0.5f)
            },
            onResetClipMotion = timelineActions.onResetSelectedClipMotion,
            onUpdateSubtitleCue = projectActions.onUpdateSubtitleCue,
            onOpenScreenRecorder = {
                playback.onPausePlayback()
                ui.showScreenRecorderDialog = true
            },
            onSwitchTool = { nextTool -> ui.activeTool = nextTool }
        )
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun BoxScope.StudioBottomDockWrapper(
    state: StudioShellState,
    timelineActions: StudioTimelineActions,
    projectActions: StudioProjectActions,
    project: EditorProject,
    ui: StudioShellUiState,
    playback: StudioPlaybackController,
    contextualTools: List<StudioToolOption>,
    isDistractionFreeDrag: Boolean
) {
    StudioBottomDockAndOverlays(
        project = project,
        player = playback.player,
        hardwarePlayerActive = playback.hardwarePlayerActive,
        playheadUs = playback.playheadUs,
        timelineSnapshot = playback.timelineSnapshot,
        selectedClip = playback.selectedClip,
        effectiveVisualClip = playback.effectiveVisualClip,
        selectedTrackType = playback.selectedTrackType,
        contextualTools = contextualTools,
        activeTool = ui.activeTool,
        forceGlobalTools = ui.forceGlobalTools,
        activeGlobalHub = ui.activeGlobalHub,
        isSelectedTrackLocked = playback.selectedTrack?.locked == true,
        activeAudioSpec = playback.activeAudioSpec,
        subtitleDisplayMode = state.subtitleDisplayMode,
        thumbnailsByAssetId = state.thumbnailsByAssetId,
        activeSubtitleCue = playback.activeSubtitleCue,
        voiceoverRecordingState = state.voiceoverRecordingState,
        isPlaying = playback.isPlaying,
        isLiveVoiceRecording = playback.isLiveVoiceRecording,
        isFullscreenPreview = ui.isFullscreenPreview,
        isDistractionFreeDrag = isDistractionFreeDrag,
        showVoiceoverRecordBar = ui.showVoiceoverRecordBar,
        showEditorTeleprompter = ui.showEditorTeleprompter,
        monitorVideoWhileRecording = ui.monitorVideoWhileRecording,
        hapticsEnabled = state.hapticsEnabled,
        onPausePlayback = playback.onPausePlayback,
        onTogglePlayPause = playback.onTogglePlayPause,
        onSeekToUs = { targetUs -> playback.onSeekToUs(targetUs, true) },
        onScrubToUs = playback.onScrubToUs,
        onScrubEnd = playback.onScrubEnd,
        onActiveGlobalHubChange = { nextHub ->
            ui.activeGlobalHub = nextHub
            val currentTool = ui.activeTool
            if (nextHub != null && currentTool != null && currentTool !in nextHub.tools) {
                ui.activeTool = null
            }
        },
        onToggleGlobalTools = {
            ui.forceGlobalTools = !ui.forceGlobalTools
            ui.activeTool = null
            ui.activeGlobalHub = null
        },
        onOpenAddTextDialog = {
            playback.onPausePlayback()
            ui.addTextInput = ""
            ui.showAddTextDialog = true
        },
        onOpenBrandKitDrawer = {
            playback.onPausePlayback()
            ui.showBrandKitDrawer = true
        },
        onReplaceSelectedClip = {
            val clip = playback.selectedClip ?: return@StudioBottomDockAndOverlays
            val trackType = playback.selectedTrackType ?: return@StudioBottomDockAndOverlays
            playback.onPausePlayback()
            if (trackType.isAudioTrack) {
                ui.soundReplaceTargetClipId = clip.id
                ui.showSoundLibraryDrawer = true
            } else {
                ui.showMediaLibraryDrawer = true
            }
        },
        onDuplicateSelectedClip = timelineActions.onDuplicateSelectedClip,
        onToggleSelectedTrackLock = {
            playback.selectedTrack?.id?.let { trackId ->
                timelineActions.onToggleTrackLock(trackId)
            }
        },
        onShiftClipLayerOrder = { bringForward ->
            timelineActions.onShiftClipLayerOrder(bringForward)
        },
        onQuickSplitAtPlayhead = {
            playback.onPausePlayback()
            val didSplit = timelineActions.onSplitAtPlayhead(playback.playheadUs)
            if (didSplit) {
                ui.lastSplitCutUs = playback.playheadUs
            }
        },
        onSelectTool = { tool ->
            when (tool) {
                StudioToolOption.ADD_MEDIA -> {
                    playback.onPausePlayback()
                    ui.activeTool = null
                    ui.showMediaLibraryDrawer = true
                }
                StudioToolOption.MUSIC -> {
                    playback.onPausePlayback()
                    ui.activeTool = null
                    ui.showMusicLibraryDrawer = true
                }
                StudioToolOption.SFX -> {
                    playback.onPausePlayback()
                    ui.activeTool = null
                    ui.soundReplaceTargetClipId = null
                    ui.showSoundLibraryDrawer = true
                }
                StudioToolOption.STICKERS -> {
                    playback.onPausePlayback()
                    ui.activeTool = null
                    ui.showAssetsPickerDrawer = true
                }
                StudioToolOption.TRANSITIONS -> {
                    playback.onPausePlayback()
                    ui.activeTool = null
                    ui.showTransitionsDrawer = true
                }
                StudioToolOption.EXTRACT_AUDIO -> {
                    playback.onPausePlayback()
                    ui.activeTool = null
                    timelineActions.onExtractAudioFromVideo()
                }
                StudioToolOption.VOICEOVER -> {
                    playback.onPausePlayback()
                    ui.activeTool = null
                    ui.showVoiceoverRecordBar = true
                }
                StudioToolOption.DELETE -> {
                    ui.activeTool = null
                    if (playback.selectedClip != null) {
                        ui.showDeleteClipConfirm = true
                    }
                }
                StudioToolOption.DOODLES -> {
                    playback.onPausePlayback()
                    if (ui.activeTool == StudioToolOption.DOODLES) {
                        ui.activeTool = null
                        ui.doodleDraftStrokes = emptyList()
                        ui.doodleActivePoints = emptyList()
                        ui.doodleEditClipId = null
                    } else {
                        val existingDoodle = playback.selectedClip?.doodleSpec
                        if (existingDoodle != null && existingDoodle.strokes.isNotEmpty()) {
                            ui.doodleEditClipId = playback.selectedClip.id
                            ui.doodleDraftStrokes = existingDoodle.strokes
                            ui.doodleAnimation = existingDoodle.animation
                            ui.doodleAnimationSpeed = existingDoodle.animationSpeed
                            ui.doodleLoopAnimation = existingDoodle.loopAnimation
                        } else {
                            ui.doodleEditClipId = null
                            ui.doodleDraftStrokes = emptyList()
                        }
                        ui.doodleActivePoints = emptyList()
                        ui.activeTool = StudioToolOption.DOODLES
                    }
                }
                else -> {
                    ui.activeTool = if (ui.activeTool == tool) null else tool
                }
            }
        },
        onToggleTeleprompter = { ui.showEditorTeleprompter = !ui.showEditorTeleprompter },
        onToggleMonitorVideo = { ui.monitorVideoWhileRecording = !ui.monitorVideoWhileRecording },
        onStartRecording = timelineActions.onStartVoiceoverRecord,
        onPauseRecording = timelineActions.onPauseVoiceoverRecord,
        onResumeRecording = timelineActions.onResumeVoiceoverRecord,
        onStopRecording = timelineActions.onStopVoiceoverRecord,
        onToggleRecordPreview = timelineActions.onToggleVoiceoverRecordPreview,
        onDiscardRecording = timelineActions.onDiscardVoiceoverRecord,
        onSaveRecordingToTimeline = { autoDuck, spec ->
            timelineActions.onSaveVoiceoverRecordingToTimeline(playback.playheadUs, autoDuck, spec)
            ui.showVoiceoverRecordBar = false
            ui.showEditorTeleprompter = false
        },
        onOpenFullAudioMixer = {
            ui.showVoiceoverRecordBar = false
            ui.audioDrawerInitialTab = AudioStudioTab.DENOISE
            ui.showAudioVoiceoverDrawer = true
        },
        onDismissVoiceoverRecordBar = {
            ui.showVoiceoverRecordBar = false
            ui.showEditorTeleprompter = false
        },
        onDismissTeleprompter = { ui.showEditorTeleprompter = false },
        onOpenRenderExport = {
            playback.onPrepareForExportOrSearch()
            projectActions.onResetExportState()
            ui.showExportDrawer = true
        },
        onExitFullscreen = { ui.isFullscreenPreview = false },
        aiOverlayState = state.canvasAiOverlayState,
        onCancelAiOverlay = projectActions.onCancelCanvasAiJob,
        simpleStudioMode = state.simpleStudioMode
    )
}

@Composable
private fun StudioDialogsHostWrapper(
    state: StudioShellState,
    timelineActions: StudioTimelineActions,
    projectActions: StudioProjectActions,
    project: EditorProject,
    ui: StudioShellUiState,
    playback: StudioPlaybackController,
    timelineViewModel: MultiTrackTimelineViewModel,
    timelineUiState: MultiTrackTimelineUiState,
    coverPickerLauncher: ManagedActivityResultLauncher<PickVisualMediaRequest, android.net.Uri?>,
    onPendingOpenToolChange: (StudioToolOption?) -> Unit
) {
    StudioDialogsAndDrawersHost(
        project = project,
        assetMap = playback.assetMap,
        thumbnailsByAssetId = state.thumbnailsByAssetId,
        missingAssetIds = state.missingAssetIds,
        selectedClip = playback.selectedClip,
        playheadUs = playback.playheadUs,
        timelineSnapshot = playback.timelineSnapshot,
        timelineUiState = timelineUiState,
        leadPreviewModel = playback.leadPreviewModel,
        coverPreviewModel = playback.coverPreviewModel,
        activeAudioSpec = playback.activeAudioSpec,
        defaultBrandKit = state.defaultBrandKit,
        brandProfiles = state.brandProfiles,
        exportState = state.exportState,
        batchExportState = state.batchExportState,
        deviceCodecProfile = state.deviceCodecProfile,
        aiAnalysisMode = state.aiAnalysisMode,
        aiAnalysisState = state.aiAnalysisState,
        asrMode = state.asrMode,
        asrLanguage = state.asrLanguage,
        asrState = state.asrState,
        translationMode = state.translationMode,
        targetTranslationLanguage = state.targetTranslationLanguage,
        subtitleDisplayMode = state.subtitleDisplayMode,
        translationState = state.translationState,
        captionConfig = state.captionConfig,
        voiceoverState = state.voiceoverState,
        voiceoverRecordingState = state.voiceoverRecordingState,
        fillerRemovalUiState = state.fillerRemovalUiState,
        mediaLibraryState = state.mediaLibraryState,
        selectedMediaState = state.selectedMediaState,
        previewSelectionState = state.previewSelectionState,
        editHistoryEntries = state.editHistoryEntries,
        projectCheckpoints = state.projectCheckpoints,
        pendingRecoveryDraft = state.pendingRecoveryDraft,
        shrutiModelInstalled = state.shrutiModelInstalled,
        selectedAsrModelName = state.selectedAsrModelName,
        translationModelInstalled = state.translationModelInstalled,
        hapticsEnabled = state.hapticsEnabled,
        simpleStudioMode = state.simpleStudioMode,
        showRenameDialog = ui.showRenameDialog,
        renameInput = ui.renameInput,
        showAddTextDialog = ui.showAddTextDialog,
        addTextInput = ui.addTextInput,
        showCustomAspectDialog = ui.showCustomAspectDialog,
        customWidthInput = ui.customWidthInput,
        customHeightInput = ui.customHeightInput,
        showDeleteClipConfirm = ui.showDeleteClipConfirm,
        showEditHistoryDialog = ui.showEditHistoryDialog,
        showExportDrawer = ui.showExportDrawer,
        showBrandKitDrawer = ui.showBrandKitDrawer,
        showAiAnalyzeDrawer = ui.showAiAnalyzeDrawer,
        showCopilotDrawer = ui.showCopilotDrawer,
        copilotState = state.copilotState,
        showCoverOptionsSheet = ui.showCoverOptionsSheet,
        showSubtitlesDrawer = ui.showSubtitlesDrawer,
        showFillerRemovalDrawer = ui.showFillerRemovalDrawer,
        showSoundLibraryDrawer = ui.showSoundLibraryDrawer,
        soundReplaceTargetClipId = ui.soundReplaceTargetClipId,
        showMusicLibraryDrawer = ui.showMusicLibraryDrawer,
        showTransitionsDrawer = ui.showTransitionsDrawer,
        showAudioVoiceoverDrawer = ui.showAudioVoiceoverDrawer,
        audioDrawerInitialTab = ui.audioDrawerInitialTab,
        monitorVideoWhileRecording = ui.monitorVideoWhileRecording,
        showMediaLibraryDrawer = ui.showMediaLibraryDrawer,
        showAssetsPickerDrawer = ui.showAssetsPickerDrawer,
        showProjectSearchSheet = ui.showProjectSearchSheet,
        onRenameInputChange = { ui.renameInput = it },
        onRenameConfirm = {
            projectActions.onRenameProject(project.id, ui.renameInput)
            ui.showRenameDialog = false
        },
        onDismissRenameDialog = { ui.showRenameDialog = false },
        onAddTextInputChange = { ui.addTextInput = it },
        onAddTextConfirm = {
            ui.forceGlobalTools = false
            onPendingOpenToolChange(StudioToolOption.EDIT_TEXT)
            timelineActions.onAddTextOverlay(ui.addTextInput, playback.playheadUs)
            ui.showAddTextDialog = false
            ui.activeTool = StudioToolOption.EDIT_TEXT
        },
        onDismissAddTextDialog = { ui.showAddTextDialog = false },
        onCustomWidthChange = { ui.customWidthInput = it.filter(Char::isDigit) },
        onCustomHeightChange = { ui.customHeightInput = it.filter(Char::isDigit) },
        onCustomAspectConfirm = {
            val w = ui.customWidthInput.toIntOrNull() ?: 1080
            val h = ui.customHeightInput.toIntOrNull() ?: 1920
            timelineActions.onUpdateCustomAspect(w, h)
            ui.showCustomAspectDialog = false
        },
        onDismissCustomAspectDialog = { ui.showCustomAspectDialog = false },
        onDeleteClipConfirm = {
            timelineActions.onDeleteSelectedClip()
            ui.showDeleteClipConfirm = false
        },
        onDismissDeleteClipConfirm = { ui.showDeleteClipConfirm = false },
        onRestoreHistoryEntry = projectActions.onRestoreHistoryEntry,
        onSaveProjectCheckpoint = projectActions.onSaveProjectCheckpoint,
        onRestoreProjectCheckpoint = projectActions.onRestoreProjectCheckpoint,
        onForkProjectCheckpoint = projectActions.onForkProjectCheckpoint,
        onDeleteProjectCheckpoint = projectActions.onDeleteProjectCheckpoint,
        onDismissEditHistoryDialog = { ui.showEditHistoryDialog = false },
        onRestoreRecoveryDraft = projectActions.onRestoreRecoveryDraft,
        onDiscardRecoveryDraft = projectActions.onDiscardRecoveryDraft,
        onPersistExportSettings = projectActions.onPersistExportSettings,
        onSaveExportCopyToUri = projectActions.onSaveExportCopyToUri,
        onStartMp4Export = projectActions.onStartMp4Export,
        onCancelMp4Export = projectActions.onCancelMp4Export,
        onStartBatchMp4Export = projectActions.onStartBatchMp4Export,
        onCancelBatchMp4Export = projectActions.onCancelBatchMp4Export,
        onSaveExportToGallery = projectActions.onSaveExportToGallery,
        onBuildShareIntent = projectActions.onBuildShareIntent,
        onShowStudioNotification = projectActions.onShowStudioNotification,
        onDismissExportDrawer = { ui.showExportDrawer = false },
        onImportBrandLogo = projectActions.onImportBrandLogo,
        onSaveBrandProfile = projectActions.onSaveBrandProfile,
        onDeleteBrandProfile = projectActions.onDeleteBrandProfile,
        onApplyBrandKit = projectActions.onApplyBrandKit,
        onDismissBrandKitDrawer = { ui.showBrandKitDrawer = false },
        onSetAiAnalysisMode = projectActions.onSetAiAnalysisMode,
        onRunAiAnalysis = projectActions.onRunAiAnalysis,
        onRunCanvasAiEditDirector = projectActions.onRunCanvasAiEditDirector,
        onRunAutonomousAiEdit = projectActions.onRunAutonomousAiEdit,
        lastAutonomousAiReport = state.lastAutonomousAiReport,
        onUndoAutonomousAiEdit = if (state.canUndo) timelineActions.onUndo else null,
        onAiStyleDepthTypography = projectActions.onAiStyleDepthTypography,
        onAiPolishCaptions = projectActions.onAiPolishCaptions,
        onRunAiBeatSync = projectActions.onRunAiBeatSync,
        onRunAiBrollPunchIn = projectActions.onRunAiBrollPunchIn,
        onApplyAiSmartFraming = projectActions.onApplyAiSmartFraming,
        onApplyAiSmartCut = projectActions.onApplyAiSmartCut,
        onOpenVisionModelDownload = projectActions.onOpenVisionModelDownload,
        onDismissAiAnalyzeDrawer = { ui.showAiAnalyzeDrawer = false },
        onOpenCopilotDrawer = { ui.showCopilotDrawer = true },
        onDismissCopilotDrawer = { ui.showCopilotDrawer = false },
        onSendCopilotPrompt = projectActions.onSendCopilotPrompt,
        onApplyBarsolEditorialTemplate = projectActions.onApplyBarsolEditorialTemplate,
        onRunCopilotSelfGradeLoop = projectActions.onRunCopilotSelfGradeLoop,
        onRevertCopilotSnapshot = projectActions.onRevertCopilotSnapshot,
        onCaptureCoverAtPlayhead = projectActions.onCaptureCoverAtPlayhead,
        onGenerateAiCutoutCover = projectActions.onGenerateAiCutoutCover,
        onLaunchGalleryCoverPicker = {
            runCatching {
                coverPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            }
        },
        onOpenThumbnailStudio = projectActions.onOpenThumbnailStudio,
        onSaveCoverMeta = projectActions.onSaveCoverMeta,
        onBakeAndSaveStyledCover = projectActions.onBakeAndSaveStyledCover,
        onDismissCoverOptionsSheet = { ui.showCoverOptionsSheet = false },
        onSetAsrMode = projectActions.onSetAsrMode,
        onSetAsrLanguage = projectActions.onSetAsrLanguage,
        onGenerateSubtitles = projectActions.onGenerateSubtitles,
        onAddManualSubtitleCue = projectActions.onAddManualSubtitleCue,
        onUpdateSubtitleCue = projectActions.onUpdateSubtitleCue,
        onDeleteSubtitleCue = projectActions.onDeleteSubtitleCue,
        onSetTranslationMode = projectActions.onSetTranslationMode,
        onSetTargetTranslationLanguage = projectActions.onSetTargetTranslationLanguage,
        onSetSubtitleDisplayMode = projectActions.onSetSubtitleDisplayMode,
        onTranslateSubtitles = projectActions.onTranslateSubtitles,
        onUpdateSubtitleCueTranslation = projectActions.onUpdateSubtitleCueTranslation,
        onClearSubtitleTranslations = projectActions.onClearSubtitleTranslations,
        onUpdateSubtitleStyle = projectActions.onUpdateSubtitleStyle,
        onApplySubtitlePreset = projectActions.onApplySubtitlePreset,
        onAutoEmojiSubtitles = projectActions.onAutoEmojiSubtitles,
        onCutVideoBySubtitleCue = projectActions.onCutVideoBySubtitleCue,
        onReorderVideoBySubtitleCue = projectActions.onReorderVideoBySubtitleCue,
        onOpenAsrModelDownload = projectActions.onOpenAsrModelDownload,
        onOpenTranslationModelDownload = projectActions.onOpenTranslationModelDownload,
        onImportSubtitleCues = projectActions.onImportSubtitleCues,
        onCaptionConfigChange = projectActions.onCaptionConfigChange,
        onDismissSubtitlesDrawer = { ui.showSubtitlesDrawer = false },
        onAnalyzeFillers = projectActions.onAnalyzeFillers,
        onToggleFillerCandidateAccepted = projectActions.onToggleFillerCandidateAccepted,
        onSetAllFillerCandidatesAccepted = projectActions.onSetAllFillerCandidatesAccepted,
        onTogglePreserveMusicAndVoiceoverForFillers = projectActions.onTogglePreserveMusicAndVoiceoverForFillers,
        onApplyAcceptedFillerCuts = projectActions.onApplyAcceptedFillerCuts,
        onUndoAllFillerCuts = projectActions.onUndoAllFillerCuts,
        onDismissFillerRemovalDrawer = { ui.showFillerRemovalDrawer = false },
        onAddSoundLibraryItem = timelineActions.onAddSoundLibraryItem,
        onDismissSoundLibraryDrawer = {
            ui.soundReplaceTargetClipId = null
            ui.showSoundLibraryDrawer = false
        },
        onDismissMusicLibraryDrawer = { ui.showMusicLibraryDrawer = false },
        onUpdateSelectedClipTransitions = timelineActions.onUpdateSelectedClipTransitions,
        onApplyTransitionToAllCuts = timelineActions.onApplyTransitionToAllCuts,
        onDismissTransitionsDrawer = { ui.showTransitionsDrawer = false },
        onMonitorVideoWhileRecordingChange = { ui.monitorVideoWhileRecording = it },
        onUpdateAudioSpecAndPreset = { spec ->
            playback.onUpdateNoiseFromAudioSpec(spec)
            timelineActions.onUpdateAudioEnhancement(spec)
        },
        onCaptureNoiseProfile = timelineActions.onCaptureNoiseProfile,
        onResetAudioDenoise = timelineActions.onResetAudioDenoise,
        onOpenAiModels = projectActions.onOpenAiModels,
        onToggleAbCompareBypass = { bypass -> timelineViewModel.setAudioCompareBypass(bypass) },
        onToggleTrackMute = timelineActions.onToggleTrackMute,
        onUpdateTrackVolume = timelineActions.onUpdateTrackVolume,
        onStartVoiceoverRecord = timelineActions.onStartVoiceoverRecord,
        onPauseVoiceoverRecord = timelineActions.onPauseVoiceoverRecord,
        onResumeVoiceoverRecord = timelineActions.onResumeVoiceoverRecord,
        onStopVoiceoverRecord = timelineActions.onStopVoiceoverRecord,
        onToggleVoiceoverRecordPreview = timelineActions.onToggleVoiceoverRecordPreview,
        onDiscardVoiceoverRecord = timelineActions.onDiscardVoiceoverRecord,
        onSaveVoiceoverRecordingToTimeline = timelineActions.onSaveVoiceoverRecordingToTimeline,
        onGenerateVoiceover = timelineActions.onGenerateVoiceover,
        onDismissAudioVoiceoverDrawer = { ui.showAudioVoiceoverDrawer = false },
        onImportUrisToLibrary = projectActions.onImportUrisToLibrary,
        onAddDownloadedBrollToTimeline = projectActions.onAddDownloadedBrollToTimeline,
        onToggleMediaAssetSelection = projectActions.onToggleMediaAssetSelection,
        onSelectAllMediaAssets = projectActions.onSelectAllMediaAssets,
        onClearMediaAssetSelection = projectActions.onClearMediaAssetSelection,
        onPreviewLibraryAsset = projectActions.onPreviewLibraryAsset,
        onAddSelectedLibraryAssetsToTimeline = projectActions.onAddSelectedLibraryAssetsToTimeline,
        onReplaceSelectedClipWithLibraryAsset = projectActions.onReplaceSelectedClipWithLibraryAsset,
        onRemoveLibraryAssets = projectActions.onRemoveLibraryAssets,
        onAddStickerGraphic = timelineActions.onAddStickerGraphic,
        onOpenAssetsPickerFromLibrary = { ui.showAssetsPickerDrawer = true },
        onOpenDoodleStudioFromLibrary = {
            ui.doodleEditClipId = null
            ui.doodleDraftStrokes = emptyList()
            ui.doodleActivePoints = emptyList()
            ui.activeTool = StudioToolOption.DOODLES
        },
        onDismissMediaLibraryDrawer = { ui.showMediaLibraryDrawer = false },
        onAddStudioAsset = timelineActions.onAddStudioAsset,
        onDismissAssetsPickerDrawer = { ui.showAssetsPickerDrawer = false },
        onJumpToMatch = { _, trackId, clipId ->
            if (trackId != null && clipId != null) {
                timelineActions.onSelectClip(trackId, clipId)
            }
        },
        onDismissProjectSearchSheet = { ui.showProjectSearchSheet = false },
        onPausePlayback = playback.onPausePlayback,
        onSeekToUs = { targetUs -> playback.onSeekToUs(targetUs, true) }
    )
}

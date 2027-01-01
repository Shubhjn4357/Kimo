package com.kimo.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.kimo.core.database.AppSettings
import com.kimo.features.MainViewModel
import com.kimo.features.studio.StudioProjectActions
import com.kimo.features.studio.StudioShellScreen
import com.kimo.features.studio.StudioShellState
import com.kimo.features.studio.StudioTimelineActions

@Composable
internal fun StudioRouteHost(
    projectId: String,
    viewModel: MainViewModel,
    settings: AppSettings,
    navController: NavHostController,
    onOpenUploadContext: (UploadTargetContext) -> Unit
) {
    val activeProjectState by viewModel.activeProjectState.collectAsStateWithLifecycle()
    val thumbnailsByAssetId by viewModel.thumbnailsByAssetId.collectAsStateWithLifecycle()
    val waveformsByKey by viewModel.waveformsByKey.collectAsStateWithLifecycle()
    val fillerRemovalUiState by viewModel.fillerRemovalUiState.collectAsStateWithLifecycle()
    val copiedKeyframes by viewModel.copiedKeyframes.collectAsStateWithLifecycle()
    val missingAssetIds by viewModel.missingAssetIds.collectAsStateWithLifecycle()
    val selectedTrackId by viewModel.selectedTrackId.collectAsStateWithLifecycle()
    val selectedClipId by viewModel.selectedClipId.collectAsStateWithLifecycle()
    val mediaLibraryState by viewModel.mediaLibraryState.collectAsStateWithLifecycle()
    val selectedMediaState by viewModel.selectedMediaState.collectAsStateWithLifecycle()
    val previewSelectionState by viewModel.previewSelectionState.collectAsStateWithLifecycle()
    val canUndo by viewModel.canUndo.collectAsStateWithLifecycle()
    val canRedo by viewModel.canRedo.collectAsStateWithLifecycle()
    val editHistoryEntries by viewModel.editHistoryEntries.collectAsStateWithLifecycle()
    val projectCheckpoints by viewModel.projectCheckpoints.collectAsStateWithLifecycle()
    val pendingRecoveryDraft by viewModel.pendingRecoveryDraft.collectAsStateWithLifecycle()
    val timelineZoom by viewModel.timelineZoom.collectAsStateWithLifecycle()
    val studioNotification by viewModel.studioNotification.collectAsStateWithLifecycle()
    val exportState by viewModel.exportState.collectAsStateWithLifecycle()
    val batchExportState by viewModel.batchExportState.collectAsStateWithLifecycle()
    val defaultBrandKit by viewModel.defaultBrandKit.collectAsStateWithLifecycle()
    val brandProfiles by viewModel.brandProfiles.collectAsStateWithLifecycle()
    val aiAnalysisMode by viewModel.aiAnalysisMode.collectAsStateWithLifecycle()
    val aiAnalysisState by viewModel.aiAnalysisState.collectAsStateWithLifecycle()
    val asrMode by viewModel.asrMode.collectAsStateWithLifecycle()
    val asrLanguage by viewModel.asrLanguage.collectAsStateWithLifecycle()
    val captionConfig by viewModel.captionConfig.collectAsStateWithLifecycle()
    val asrState by viewModel.asrUiState.collectAsStateWithLifecycle()
    val translationMode by viewModel.translationMode.collectAsStateWithLifecycle()
    val targetTranslationLanguage by viewModel.targetTranslationLanguage.collectAsStateWithLifecycle()
    val subtitleDisplayMode by viewModel.subtitleDisplayMode.collectAsStateWithLifecycle()
    val translationState by viewModel.translationUiState.collectAsStateWithLifecycle()
    val voiceoverState by viewModel.voiceoverUiState.collectAsStateWithLifecycle()
    val voiceoverRecordingState by viewModel.voiceoverRecordingState.collectAsStateWithLifecycle()
    val timelineRippleEnabled by viewModel.timelineRippleEnabled.collectAsStateWithLifecycle()
    val reversingProgressByClipId by viewModel.reversingProgressByClipId.collectAsStateWithLifecycle()
    val clipAttributeClipboard by viewModel.clipAttributeClipboard.collectAsStateWithLifecycle()
    val trackingProgressByClipId by viewModel.trackingProgressByClipId.collectAsStateWithLifecycle()
    val autoReframeProgress by viewModel.autoReframeProgress.collectAsStateWithLifecycle()
    val timelineTrimMode by viewModel.timelineTrimMode.collectAsStateWithLifecycle()
    val isCompoundMultiSelectMode by viewModel.isCompoundMultiSelectMode.collectAsStateWithLifecycle()
    val multiSelectedClipIds by viewModel.multiSelectedClipIds.collectAsStateWithLifecycle()
    val compoundEditPath by viewModel.compoundEditPath.collectAsStateWithLifecycle()
    val slipPreviewState by viewModel.slipPreviewState.collectAsStateWithLifecycle()
    val slidePreviewState by viewModel.slidePreviewState.collectAsStateWithLifecycle()
    val canvasAiOverlayState by viewModel.canvasAiOverlayState.collectAsStateWithLifecycle()
    val beatSnapEnabled by viewModel.beatSnapEnabled.collectAsStateWithLifecycle()
    val savedCameraLooks by viewModel.savedCameraLooks.collectAsStateWithLifecycle()
    val lastAutonomousAiReport by viewModel.lastAutonomousAiReport.collectAsStateWithLifecycle()
    val copilotState by viewModel.copilotState.collectAsStateWithLifecycle()

    val timelineActions = remember(viewModel) { buildStudioTimelineActions(viewModel) }
    val projectActions = remember(viewModel, projectId, navController, onOpenUploadContext) {
        buildStudioProjectActions(
            projectId = projectId,
            viewModel = viewModel,
            navController = navController,
            onOpenUploadContext = onOpenUploadContext
        )
    }

    StudioShellScreen(
        state = StudioShellState(
            projectId = projectId,
            projectState = activeProjectState,
            thumbnailsByAssetId = thumbnailsByAssetId,
            waveformsByKey = waveformsByKey,
            missingAssetIds = missingAssetIds,
            selectedTrackId = selectedTrackId,
            selectedClipId = selectedClipId,
            canUndo = canUndo,
            canRedo = canRedo,
            timelineZoom = timelineZoom,
            initialTimelineHeightFraction = settings.timelineHeightFraction,
            optimizeForFasterEditing = settings.optimizeForFasterEditing,
            previewFrameRateCap = settings.previewFrameRateCap,
            showTimelineWaveforms = settings.showTimelineWaveforms,
            notification = studioNotification,
            exportState = exportState,
            batchExportState = batchExportState,
            deviceCodecProfile = viewModel.deviceCodecProfile,
            aiAnalysisMode = aiAnalysisMode,
            aiAnalysisState = aiAnalysisState,
            lastAutonomousAiReport = lastAutonomousAiReport,
            asrMode = asrMode,
            asrLanguage = asrLanguage,
            asrState = asrState,
            translationMode = translationMode,
            targetTranslationLanguage = targetTranslationLanguage,
            subtitleDisplayMode = subtitleDisplayMode,
            translationState = translationState,
            voiceoverState = voiceoverState,
            voiceoverRecordingState = voiceoverRecordingState,
            defaultNoiseCleanEnabled = settings.defaultNoiseCleanEnabled,
            defaultNoiseCleanPreset = settings.defaultNoiseCleanPreset,
            defaultBrandKit = defaultBrandKit,
            brandProfiles = brandProfiles,
            hapticsEnabled = settings.hapticsEnabled,
            fillerRemovalUiState = fillerRemovalUiState,
            copiedKeyframesCount = copiedKeyframes.size,
            snapEnabled = settings.timelineSnapEnabled,
            rippleEnabled = timelineRippleEnabled,
            captionConfig = captionConfig,
            shrutiModelInstalled = viewModel.isSelectedAsrModelInstalled(),
            selectedAsrModelName = viewModel.selectedAsrModelSpec()?.name,
            translationModelInstalled = viewModel.hasTranslationModelInstalled(),
            mediaLibraryState = mediaLibraryState,
            selectedMediaState = selectedMediaState,
            previewSelectionState = previewSelectionState,
            editHistoryEntries = editHistoryEntries,
            projectCheckpoints = projectCheckpoints,
            pendingRecoveryDraft = pendingRecoveryDraft,
            reversingProgressByClipId = reversingProgressByClipId,
            clipAttributeClipboard = clipAttributeClipboard,
            trackingProgressByClipId = trackingProgressByClipId,
            autoReframeProgress = autoReframeProgress,
            timelineTrimMode = timelineTrimMode,
            isCompoundMultiSelectMode = isCompoundMultiSelectMode,
            multiSelectedClipIds = multiSelectedClipIds,
            compoundEditPath = compoundEditPath,
            slipPreviewState = slipPreviewState,
            slidePreviewState = slidePreviewState,
            canvasAiOverlayState = canvasAiOverlayState,
            beatSnapEnabled = beatSnapEnabled,
            simpleStudioMode = settings.simpleStudioMode,
            studioCoachmarkCompleted = settings.studioCoachmarkCompleted,
            savedCameraLooks = savedCameraLooks,
            copilotState = copilotState
        ),
        timelineActions = timelineActions,
        projectActions = projectActions
    )
}

private fun buildStudioTimelineActions(viewModel: MainViewModel): StudioTimelineActions =
    StudioTimelineActions(
        onTimelineHeightFractionChange = viewModel::setTimelineHeightFraction,
        onToggleOptimizeForFasterEditing = viewModel::setOptimizeForFasterEditing,
        onUpdateAspect = viewModel::updateActiveProjectAspect,
        onUpdateCustomAspect = viewModel::updateActiveProjectCustomAspect,
        onUpdateNotes = viewModel::updateActiveProjectNotes,
        onUpdateNoiseClean = viewModel::updateActiveProjectNoiseClean,
        onUpdateAudioEnhancement = viewModel::updateActiveProjectAudioEnhancement,
        onCaptureNoiseProfile = viewModel::captureNoiseProfileForActiveAudio,
        onResetAudioDenoise = viewModel::resetAudioDenoiseSpec,
        onStartVoiceoverRecord = viewModel::startLiveVoiceoverRecording,
        onPauseVoiceoverRecord = viewModel::pauseLiveVoiceoverRecording,
        onResumeVoiceoverRecord = viewModel::resumeLiveVoiceoverRecording,
        onStopVoiceoverRecord = viewModel::stopLiveVoiceoverRecording,
        onToggleVoiceoverRecordPreview = viewModel::toggleLiveVoiceoverPreview,
        onDiscardVoiceoverRecord = viewModel::discardLiveVoiceoverRecording,
        onSaveVoiceoverRecordingToTimeline = viewModel::saveRecordedVoiceoverToTimeline,
        onAddSoundLibraryItem = viewModel::addSoundLibraryItemToTimeline,
        onUpdateTrackVolume = viewModel::updateTrackVolume,
        onGenerateVoiceover = viewModel::generateOfflineVoiceover,
        onSelectClip = viewModel::selectClip,
        onTimelineZoomChange = viewModel::setTimelineZoom,
        onUndo = viewModel::undo,
        onRedo = viewModel::redo,
        onMoveClip = { trackId, clipId, newStartUs, playheadUs ->
            viewModel.moveClip(trackId, clipId, newStartUs, playheadUs)
        },
        onMoveClipAcrossTracks = viewModel::moveClipAcrossTracks,
        onMoveClipAcrossTracksPreSnapped = viewModel::moveClipAcrossTracksPreSnapped,
        onShiftClipLayerOrder = viewModel::shiftSelectedClipLayerOrder,
        onReorderClipInTrack = viewModel::reorderClipInTrack,
        onTrimClipStart = viewModel::trimClipStart,
        onTrimClipStartPreSnapped = viewModel::trimClipStartPreSnapped,
        onTrimClipEnd = viewModel::trimClipEnd,
        onTrimClipEndPreSnapped = viewModel::trimClipEndPreSnapped,
        onSplitAtPlayhead = viewModel::splitSelectedOrActiveClipAtPlayhead,
        onDuplicateSelectedClip = viewModel::duplicateSelectedClip,
        onDeleteSelectedClip = viewModel::deleteSelectedClip,
        onDeleteClipById = viewModel::deleteClipById,
        onUpdateSelectedClipLabel = viewModel::updateSelectedClipLabel,
        onUpdateSelectedClipSpeed = viewModel::updateSelectedClipSpeed,
        onUpdateSelectedClipSpeedRamp = viewModel::updateSelectedClipSpeedRamp,
        onAutoCutSilenceGaps = viewModel::autoCutSilenceGaps,
        onApplySmartProjectEdit = viewModel::applySmartProjectEdit,
        onReplaceClipWithUri = viewModel::replaceClipWithPickedUri,
        onAddTextOverlay = viewModel::addTextOverlay,
        onUpdateSelectedClipTextStyle = viewModel::updateSelectedClipTextStyle,
        onUpdateSelectedClipTransitions = viewModel::updateSelectedClipTransitions,
        onPreviewSelectedClipTransitions = viewModel::previewSelectedClipTransitions,
        onApplyTransitionToAllCuts = viewModel::applyTransitionToAllCuts,
        onUpdateProjectVideoFormat = viewModel::updateProjectVideoFormat,
        onUpdateProjectFrame = viewModel::updateActiveProjectFrame,
        onUpdateProjectSplitCollage = viewModel::updateActiveProjectSplitCollage,
        onExtractAudioFromVideo = viewModel::extractAudioFromSelectedVideoClip,
        onBeginTransformEdit = viewModel::pushTransformUndoSnapshot,
        onUpdateSelectedTransform = viewModel::updateSelectedClipTransform,
        onResetSelectedTransform = viewModel::resetSelectedClipTransform,
        onResetTransformProperty = viewModel::resetSelectedClipTransformProperty,
        onUpdateSelectedImageDurationUs = viewModel::updateSelectedClipImageDurationUs,
        onUpdateSelectedImageStyle = viewModel::updateSelectedClipImageStyle,
        onApplyKenBurnsPreset = viewModel::applyKenBurnsPresetToSelectedClip,
        onAddStickerGraphic = viewModel::addStickerGraphicToTimeline,
        onAddStudioAsset = viewModel::addStudioAssetToTimeline,
        onResetClipEffects = viewModel::resetSelectedClipEffects,
        onUpdateColorGrade = viewModel::updateSelectedClipColorGrade,
        onApplyColorGradeToAllClips = viewModel::applyColorGradeToAllClips,
        onApplyCopycatColorGrade = viewModel::applyCopycatColorGradeAsAdjustmentLayer,
        onResetColorGrade = viewModel::resetSelectedClipColorGrade,
        onSaveCustomColorPreset = viewModel::saveCustomColorPreset,
        onImportCubeLut = viewModel::importCubeLutToSelectedClip,
        onToggleTrackVisibility = viewModel::toggleTrackVisibility,
        onToggleTrackMute = viewModel::toggleTrackMute,
        onToggleTrackLock = viewModel::toggleTrackLock,
        onApplyMotionPreset = viewModel::applyMotionPresetToSelectedClip,
        onApplyMotionRecipe = viewModel::applyMotionRecipeToSelectedClip,
        onUpdateMotionRecipeParams = viewModel::updateSelectedClipMotionRecipeParams,
        onPreviewMotionRecipeParams = viewModel::previewSelectedClipMotionRecipeParams,
        onToggleKeyframeAtPlayhead = viewModel::toggleKeyframeAtPlayhead,
        onAddKeyframeAtPlayhead = viewModel::addKeyframeAtPlayhead,
        onRemoveKeyframesNearPlayhead = viewModel::removeKeyframesNearPlayhead,
        onCopyKeyframesAtPlayhead = viewModel::copyKeyframesAtPlayhead,
        onPasteKeyframesAtPlayhead = viewModel::pasteKeyframesAtPlayhead,
        onDeleteKeyframeById = viewModel::deleteKeyframeById,
        onResetKeyframeProperty = viewModel::resetKeyframeProperty,
        onUpdateSelectedClipEasing = viewModel::updateSelectedClipEasingCurve,
        onToggleVisualEffect = viewModel::toggleVisualEffectOnSelectedClip,
        onUpdateVisualEffectIntensity = viewModel::updateVisualEffectIntensity,
        onPreviewVisualEffectIntensity = viewModel::previewVisualEffectIntensity,
        onToggleSnap = viewModel::setTimelineSnapEnabled,
        onToggleRipple = viewModel::setTimelineRippleEnabled,
        onSaveDoodleClip = viewModel::addOrUpdateDoodleClip,
        onInsertFreezeFrameAtPlayhead = { playheadUs ->
            viewModel.insertFreezeFrameAtPlayhead(playheadUs)
        },
        onRelinkOrDetachAudio = { viewModel.relinkOrDetachSelectedClipAudio() },
        onPlayheadChanged = viewModel::updateStudioPlayheadUs,
        onUpdateClipCutout = viewModel::updateSelectedClipCutout,
        onUpdateProjectDepthTypography = viewModel::updateProjectDepthTypography,
        onDisableProjectDepthTypographyItems = viewModel::disableProjectDepthTypographyItems,
        onAddProjectDepthTypography = viewModel::addProjectDepthTypography,
        onRemoveProjectDepthTypography = viewModel::removeProjectDepthTypography,
        onReorderTrackLayer = viewModel::reorderTrackLayer,
        onUpdateProjectVisualElements = viewModel::updateProjectVisualElements,
        onUpdateClipRestyle = viewModel::updateSelectedClipRestyle,
        onSlipSelectedClipSourceWindow = viewModel::slipSelectedClipSourceWindow,
        onToggleSelectedClipMirror = viewModel::toggleSelectedClipMirror,
        onDetectBeatsForSelectedClip = viewModel::detectBeatsForSelectedClip,
        onSplitClipAtNextBeat = viewModel::splitClipAtNextBeat,
        onToggleBeatSnap = viewModel::setBeatSnapEnabled,
        onToggleBeatMarkerAtPlayhead = viewModel::toggleBeatMarkerAtPlayhead,
        onMoveBeatMarker = viewModel::moveBeatMarker,
        onUpdateClipBlendMode = viewModel::updateSelectedClipBlendMode,
        onUpdateClipVideoMask = viewModel::updateSelectedClipVideoMask,
        onToggleClipMaskKeyframe = viewModel::toggleSelectedClipMaskKeyframe,
        onUpdateClipChromaKey = viewModel::updateSelectedClipChromaKey,
        onAddAdjustmentLayer = viewModel::addAdjustmentLayerAtPlayhead,
        onToggleReverseSelectedClip = viewModel::toggleReverseSelectedClip,
        onAddTimelineMarker = viewModel::addTimelineMarkerAt,
        onUpdateTimelineMarker = viewModel::updateTimelineMarker,
        onDeleteTimelineMarker = viewModel::deleteTimelineMarker,
        onUpsertVolumeEnvelopePoint = viewModel::upsertClipVolumeEnvelopePoint,
        onDeleteVolumeEnvelopePoint = viewModel::deleteClipVolumeEnvelopePoint,
        onApplyAutoDuckingEnvelope = viewModel::applyAutoDuckingEnvelopeToSelectedClip,
        onClearVolumeEnvelope = viewModel::clearSelectedClipVolumeEnvelope,
        onUpdateCanvasBackground = viewModel::updateProjectCanvasBackground,
        onMatchCanvasBackgroundToFrame = viewModel::matchCanvasBackgroundToDominantFrameColor,
        onCopySelectedClipAttributes = viewModel::copySelectedClipAttributes,
        onPasteClipAttributes = viewModel::pasteClipAttributes,
        onTrackOverlayTarget = viewModel::trackOverlayToVideoTarget,
        onAutoDetectTrackingBox = viewModel::autoDetectTrackingTargetBox,
        onTrackTargetFromTool = viewModel::trackTargetFromTrackingTool,
        onUpdateMotionTrackSmoothness = viewModel::updateMotionTrackSmoothness,
        onClearClipMotionTrack = viewModel::clearClipMotionTrack,
        onRunAutoReframeOnClip = viewModel::runAutoReframeOnSelectedClip,
        onAddPrivacyBlurBox = viewModel::addPrivacyBlurBox,
        onAutoDetectPrivacyFaces = viewModel::autoDetectAndBlurFaces,
        onTrackPrivacyBlurRegion = viewModel::trackPrivacyBlurRegion,
        onUpdatePrivacyBlurRegion = viewModel::updatePrivacyBlurRegion,
        onRemovePrivacyBlurRegion = viewModel::removePrivacyBlurRegion,
        onSetTimelineTrimMode = viewModel::setTimelineTrimMode,
        onSetCompoundMultiSelectMode = viewModel::setCompoundMultiSelectMode,
        onToggleMultiSelectClipId = viewModel::toggleMultiSelectClipId,
        onCreateCompoundFromMultiSelect = { viewModel.createCompoundFromMultiSelection() },
        onEnterCompoundClip = viewModel::enterCompoundClip,
        onPopCompoundScope = viewModel::popCompoundEditPath,
        onJumpToCompoundLevel = viewModel::jumpToCompoundLevel,
        onUngroupCompoundClip = viewModel::ungroupCompoundClip,
        onUngroupActiveCompoundScope = viewModel::ungroupActiveCompoundScope,
        onPreviewSlipClipWindow = viewModel::previewSlipClipWindow,
        onCommitSlipClipWindow = viewModel::commitSlipClipWindow,
        onClearSlipPreview = viewModel::clearSlipPreview,
        onPreviewSlideClipBetweenNeighbors = viewModel::previewSlideClipBetweenNeighbors,
        onCommitSlideClipBetweenNeighbors = viewModel::commitSlideClipBetweenNeighbors,
        onClearSlidePreview = viewModel::clearSlidePreview,
        onResetSelectedClipMotion = viewModel::resetSelectedClipMotion,
        onUpdateScreenDemo = viewModel::updateProjectScreenDemo,
        onAutoGenerateScreenDemoZooms = viewModel::autoGenerateScreenDemoZooms,
        onAddScreenDemoZoomAtPlayhead = viewModel::addScreenDemoZoomAtPlayhead,
        onAddScreenDemoTapAtPlayhead = viewModel::addScreenDemoTapAtPlayhead,
        onPickScreenDemoFocusAtPlayhead = viewModel::pickScreenDemoFocusAtPlayhead
    )

private fun buildStudioProjectActions(
    projectId: String,
    viewModel: MainViewModel,
    navController: NavHostController,
    onOpenUploadContext: (UploadTargetContext) -> Unit
): StudioProjectActions =
    StudioProjectActions(
        onLoadProject = viewModel::loadProject,
        onBack = { navController.popBackStack() },
        onOpenBulkUploadInline = { trackId ->
            onOpenUploadContext(UploadTargetContext.StudioInlineRow(trackId))
        },
        onOpenBulkUploadStack = { insertAtUs ->
            onOpenUploadContext(UploadTargetContext.StudioStackLayer(insertAtUs))
        },
        onRelinkAsset = viewModel::relinkMissingAsset,
        onRenameProject = viewModel::renameProject,
        onFlushPendingSave = viewModel::flushPendingProjectSave,
        onAnalyzeFillers = viewModel::analyzeFillersForProject,
        onToggleFillerCandidateAccepted = viewModel::toggleFillerCandidateAccepted,
        onSetAllFillerCandidatesAccepted = viewModel::setAllFillerCandidatesAccepted,
        onTogglePreserveMusicAndVoiceoverForFillers = viewModel::setPreserveMusicAndVoiceoverForFillers,
        onApplyAcceptedFillerCuts = viewModel::applyAcceptedFillerCuts,
        onUndoAllFillerCuts = viewModel::undoAllFillerCuts,
        onApplyBrandKit = viewModel::applyBrandKit,
        onImportBrandLogo = viewModel::importBrandLogo,
        onSaveBrandProfile = viewModel::saveBrandProfile,
        onDeleteBrandProfile = viewModel::deleteBrandProfile,
        onSetAiAnalysisMode = viewModel::setAiAnalysisMode,
        onRunAiAnalysis = viewModel::analyzeSelectedOrFirstAsset,
        onRunCanvasAiEditDirector = viewModel::runCanvasAiEditDirector,
        onRunAutonomousAiEdit = viewModel::runAutonomousAiEditPipeline,
        onAiStyleDepthTypography = viewModel::aiStyleDepthTypography,
        onAiPolishCaptions = viewModel::aiPolishCaptions,
        onRunAiBeatSync = viewModel::runAiBeatSyncAutoPace,
        onRunAiBrollPunchIn = viewModel::runAiBrollAndPunchInDirector,
        onSendCopilotPrompt = viewModel::sendCopilotPrompt,
        onApplyBarsolEditorialTemplate = viewModel::applyBarsolEditorialTemplate,
        onRunCopilotSelfGradeLoop = viewModel::runCopilotSelfGradeLoop,
        onRevertCopilotSnapshot = viewModel::revertLastCopilotSnapshot,
        onSaveAsCustomTemplate = viewModel::saveActiveProjectAsCustomTemplate,
        onCancelCanvasAiJob = viewModel::cancelCanvasAiJob,
        onApplyAiSmartFraming = viewModel::applyAiSmartFramingAndMotion,
        onApplyAiSmartCut = viewModel::applyAiSmartCut,
        onSetAsrMode = viewModel::setAsrMode,
        onSetAsrLanguage = viewModel::setAsrLanguage,
        onCaptionConfigChange = viewModel::updateCaptionConfig,
        onGenerateSubtitles = viewModel::generateAutoSubtitles,
        onAddManualSubtitleCue = viewModel::addManualSubtitleCue,
        onImportSubtitleCues = viewModel::importSubtitleCues,
        onUpdateSubtitleCue = viewModel::updateSubtitleCue,
        onDeleteSubtitleCue = viewModel::deleteSubtitleCue,
        onSetTranslationMode = viewModel::setTranslationMode,
        onSetTargetTranslationLanguage = viewModel::setTargetTranslationLanguage,
        onSetSubtitleDisplayMode = viewModel::setSubtitleDisplayMode,
        onTranslateSubtitles = viewModel::translateProjectSubtitles,
        onUpdateSubtitleCueTranslation = viewModel::updateSubtitleCueTranslation,
        onClearSubtitleTranslations = viewModel::clearSubtitleTranslations,
        onUpdateSubtitleStyle = viewModel::updateSubtitleStyle,
        onApplySubtitlePreset = viewModel::applySubtitlePreset,
        onAutoEmojiSubtitles = viewModel::applyAutoEmojiToSubtitles,
        onCutVideoBySubtitleCue = viewModel::cutVideoSegmentBySubtitleCue,
        onReorderVideoBySubtitleCue = viewModel::reorderVideoSegmentBySubtitleCue,
        onShowStudioNotification = viewModel::showStudioNotification,
        onStartMp4Export = viewModel::startMp4Export,
        onCancelMp4Export = viewModel::cancelMp4Export,
        onStartBatchMp4Export = viewModel::startBatchMp4Export,
        onCancelBatchMp4Export = viewModel::cancelBatchMp4Export,
        onResetExportState = viewModel::resetExportState,
        onSaveExportToGallery = viewModel::saveLastExportToGallery,
        onBuildShareIntent = viewModel::buildShareExportIntent,
        onOpenAsrModelDownload = viewModel::openOnDemandModelPromptForAsr,
        onOpenTranslationModelDownload = viewModel::openOnDemandModelPromptForTranslation,
        onOpenAiModels = {
            navController.navigate(ModelsRoute) {
                launchSingleTop = true
            }
        },
        onOpenVisionModelDownload = viewModel::openOnDemandModelPromptForVision,
        onOpenThumbnailStudio = { playheadUs ->
            navController.navigate(ThumbnailStudioRoute(projectId = projectId, playheadUs = playheadUs))
        },
        onCaptureCoverAtPlayhead = viewModel::captureAndSetProjectCover,
        onGenerateAiCutoutCover = viewModel::generateAiCutoutCover,
        onImportGalleryCover = viewModel::importGalleryImageAsProjectCover,
        onSaveCoverMeta = viewModel::updateProjectCoverMetadata,
        onBakeAndSaveStyledCover = viewModel::bakeAndSaveStyledCover,
        onImportUrisToLibrary = viewModel::importPickedUrisToProjectLibrary,
        onAddDownloadedBrollToTimeline = viewModel::importLocalFileToProjectAndTimeline,
        onToggleMediaAssetSelection = viewModel::toggleMediaAssetSelection,
        onSelectAllMediaAssets = viewModel::selectAllMediaAssets,
        onClearMediaAssetSelection = viewModel::clearMediaAssetSelection,
        onPreviewLibraryAsset = viewModel::previewLibraryAsset,
        onAddSelectedLibraryAssetsToTimeline = { stack ->
            viewModel.addSelectedLibraryAssetsToTimeline(stackAsNewLayer = stack)
        },
        onReplaceSelectedClipWithLibraryAsset = { assetId ->
            viewModel.replaceSelectedTimelineClipWithLibraryAsset(assetId)
        },
        onRemoveLibraryAssets = { ids, removeClips ->
            viewModel.removeLibraryAssets(ids, removeClips)
        },
        onRestoreHistoryEntry = viewModel::restoreHistoryEntry,
        onSaveProjectCheckpoint = viewModel::saveProjectCheckpoint,
        onRestoreProjectCheckpoint = viewModel::restoreProjectCheckpoint,
        onForkProjectCheckpoint = { checkpointId ->
            viewModel.forkProjectFromCheckpoint(checkpointId) { forkedId ->
                navController.navigate(StudioRoute(forkedId))
            }
        },
        onDeleteProjectCheckpoint = viewModel::deleteProjectCheckpoint,
        onPersistExportSettings = viewModel::updateProjectExportSettings,
        onSaveExportCopyToUri = viewModel::saveExportCopyToSafUri,
        onRestoreRecoveryDraft = viewModel::restoreRecoveryDraft,
        onDiscardRecoveryDraft = viewModel::discardRecoveryDraft,
        onSaveProjectLink = viewModel::addOrUpdateProjectLink,
        onRemoveProjectLink = viewModel::removeProjectLink,
        onToggleProjectLinkPin = viewModel::toggleProjectLinkCanvasPin,
        onToggleSimpleStudioMode = viewModel::setSimpleStudioMode,
        onCompleteStudioCoachmark = { viewModel.setStudioCoachmarkCompleted(true) },
        onDismissNotification = viewModel::dismissStudioNotification
    )

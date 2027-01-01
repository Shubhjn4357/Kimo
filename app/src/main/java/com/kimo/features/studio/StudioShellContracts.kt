package com.kimo.features.studio

import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.kimo.core.ai.AiAnalysisMode
import com.kimo.core.ai.AiAnalysisUiState
import com.kimo.core.ai.MediaAnalysisResult
import com.kimo.core.ai.SmartClipSuggestion
import com.kimo.core.asr.AsrEngineMode
import com.kimo.core.asr.AsrLanguage
import com.kimo.core.asr.AsrUiState
import com.kimo.core.asr.CaptionGenerationConfig
import com.kimo.core.asr.CaptionSourceTarget
import com.kimo.core.asr.FillerRemovalMode
import com.kimo.core.assets.AssetStyleCustomization
import com.kimo.core.assets.StudioAssetItem
import com.kimo.core.audio.SoundLibraryItem
import com.kimo.core.audio.VoiceoverLanguage
import com.kimo.core.audio.VoiceoverRecordingSnapshot
import com.kimo.core.audio.VoiceoverUiState
import com.kimo.core.export.DeviceCodecProfile
import com.kimo.core.export.ExportRenderProfile
import com.kimo.core.export.ExportState
import com.kimo.core.model.AspectRatioPreset
import com.kimo.core.model.AudioEnhancementSpec
import com.kimo.core.model.BrandKitSpec
import com.kimo.core.color.FloatingScopeMode
import com.kimo.core.model.CanvasBackgroundSpec
import com.kimo.core.model.ChromaKeySpec
import com.kimo.core.model.ClipAttributeCategory
import com.kimo.core.model.ClipAttributeClipboard
import com.kimo.core.model.ClipBlendMode
import com.kimo.core.model.ClipCutoutSpec
import com.kimo.core.model.ClipTransitionSpec
import com.kimo.core.model.ColorGradeSpec
import com.kimo.core.model.HslColorBand
import com.kimo.core.model.VideoMaskSpec
import com.kimo.core.model.DoodleAnimationType
import com.kimo.core.model.DoodleBrushStyle
import com.kimo.core.model.DoodleLayerSpec
import com.kimo.core.model.DoodlePoint
import com.kimo.core.model.DoodleStrokeSpec
import com.kimo.core.model.EasingSpec
import com.kimo.core.model.ExportResolution
import com.kimo.core.model.ImageMaskShape
import com.kimo.core.model.KenBurnsPreset
import com.kimo.core.model.KeyframeProperty
import com.kimo.core.model.NoiseCleanPreset
import com.kimo.core.model.ProjectLinkSpec
import com.kimo.core.model.ScreenDemoSpec
import com.kimo.core.model.SpeedRampPoint
import com.kimo.core.model.SubtitleCue
import com.kimo.core.model.SubtitleStyleSpec
import com.kimo.core.model.TextOverlayStyleSpec
import com.kimo.core.model.TimelineMarkerType
import com.kimo.core.model.TransformSpec
import com.kimo.core.model.VoiceCharacterPreset
import com.kimo.core.motion.MotionPresetId
import com.kimo.core.motion.VisualEffectPresetId
import com.kimo.core.storage.ProjectCheckpoint
import com.kimo.core.storage.ProjectRecoveryDraft
import com.kimo.core.subtitles.SubtitleTemplatePreset
import com.kimo.core.timeline.EditHistoryEntry
import com.kimo.core.translation.SubtitleDisplayMode
import com.kimo.core.translation.TranslationEngineMode
import com.kimo.core.translation.TranslationLanguage
import com.kimo.core.translation.TranslationUiState
import com.kimo.design.components.StudioNotificationType
import com.kimo.feature.camera.domain.model.CameraFrameCustomization
import com.kimo.feature.camera.domain.model.MultiPanelState
import com.kimo.features.MediaLibraryState
import com.kimo.features.PreviewSelectionState
import com.kimo.features.ProjectLoadState
import com.kimo.features.SelectedMediaState
import com.kimo.features.StudioNotificationMessage

@Stable
data class StudioShellState(
    val projectId: String,
    val projectState: ProjectLoadState,
    val thumbnailsByAssetId: Map<String, List<String>>,
    val missingAssetIds: Set<String>,
    val selectedTrackId: String?,
    val selectedClipId: String?,
    val canUndo: Boolean,
    val canRedo: Boolean,
    val timelineZoom: Float,
    val initialTimelineHeightFraction: Float = 0.46f,
    val optimizeForFasterEditing: Boolean = true,
    val previewFrameRateCap: Int = 60,
    val showTimelineWaveforms: Boolean = true,
    val notification: StudioNotificationMessage?,
    val exportState: ExportState,
    val batchExportState: com.kimo.core.export.BatchExportState = com.kimo.core.export.BatchExportState.Idle,
    val deviceCodecProfile: DeviceCodecProfile,
    val aiAnalysisMode: AiAnalysisMode,
    val aiAnalysisState: AiAnalysisUiState,
    val lastAutonomousAiReport: com.kimo.core.ai.AutonomousAiEditReport? = null,
    val asrMode: AsrEngineMode,
    val asrLanguage: AsrLanguage,
    val asrState: AsrUiState,
    val translationMode: TranslationEngineMode,
    val targetTranslationLanguage: TranslationLanguage,
    val subtitleDisplayMode: SubtitleDisplayMode,
    val translationState: TranslationUiState,
    val voiceoverState: VoiceoverUiState,
    val voiceoverRecordingState: VoiceoverRecordingSnapshot = VoiceoverRecordingSnapshot(),
    val defaultNoiseCleanEnabled: Boolean,
    val defaultNoiseCleanPreset: NoiseCleanPreset,
    val defaultBrandKit: BrandKitSpec,
    val brandProfiles: List<BrandKitSpec> = emptyList(),
    val hapticsEnabled: Boolean,
    val fillerRemovalUiState: FillerRemovalUiState = FillerRemovalUiState(),
    val copiedKeyframesCount: Int = 0,
    val snapEnabled: Boolean = true,
    val rippleEnabled: Boolean = false,
    val captionConfig: CaptionGenerationConfig = CaptionGenerationConfig(),
    val shrutiModelInstalled: Boolean = false,
    val selectedAsrModelName: String? = null,
    val translationModelInstalled: Boolean = false,
    val waveformsByKey: Map<String, List<Float>> = emptyMap(),
    val mediaLibraryState: MediaLibraryState = MediaLibraryState(),
    val selectedMediaState: SelectedMediaState = SelectedMediaState(),
    val previewSelectionState: PreviewSelectionState = PreviewSelectionState(),
    val editHistoryEntries: List<EditHistoryEntry> = emptyList(),
    val projectCheckpoints: List<ProjectCheckpoint> = emptyList(),
    val pendingRecoveryDraft: ProjectRecoveryDraft? = null,
    val reversingProgressByClipId: Map<String, Float> = emptyMap(),
    val clipAttributeClipboard: ClipAttributeClipboard? = null,
    val trackingProgressByClipId: Map<String, Float> = emptyMap(),
    val autoReframeProgress: Float? = null,
    val timelineTrimMode: com.kimo.core.model.TimelineTrimMode = com.kimo.core.model.TimelineTrimMode.NORMAL,
    val isCompoundMultiSelectMode: Boolean = false,
    val multiSelectedClipIds: Set<String> = emptySet(),
    val compoundEditPath: List<String> = emptyList(),
    val slipPreviewState: com.kimo.core.timeline.TimelineEngine.SlipPreviewState? = null,
    val slidePreviewState: com.kimo.core.timeline.TimelineEngine.SlidePreviewState? = null,
    val canvasAiOverlayState: CanvasAiOverlayState = CanvasAiOverlayState(),
    val beatSnapEnabled: Boolean = true,
    val simpleStudioMode: Boolean = false,
    val studioCoachmarkCompleted: Boolean = true,
    val savedCameraLooks: List<com.kimo.core.model.CustomColorPreset> = emptyList(),
    val copilotState: StudioCopilotUiState = StudioCopilotUiState()
)

@Stable
data class StudioTimelineActions(
    val onTimelineHeightFractionChange: (Float) -> Unit = {},
    val onToggleOptimizeForFasterEditing: ((Boolean) -> Unit)? = null,
    val onUpdateAspect: (AspectRatioPreset) -> Unit,
    val onUpdateCustomAspect: (Int, Int) -> Unit,
    val onUpdateNotes: (String) -> Unit,
    val onUpdateNoiseClean: (Boolean, NoiseCleanPreset) -> Unit,
    val onUpdateAudioEnhancement: (AudioEnhancementSpec) -> Unit,
    val onCaptureNoiseProfile: () -> Unit = {},
    val onResetAudioDenoise: () -> Unit = {},
    val onStartVoiceoverRecord: () -> Unit = {},
    val onPauseVoiceoverRecord: () -> Unit = {},
    val onResumeVoiceoverRecord: () -> Unit = {},
    val onStopVoiceoverRecord: () -> Unit = {},
    val onToggleVoiceoverRecordPreview: () -> Unit = {},
    val onDiscardVoiceoverRecord: () -> Unit = {},
    val onSaveVoiceoverRecordingToTimeline: (Long, Boolean, AudioEnhancementSpec) -> Unit = { _, _, _ -> },
    val onAddSoundLibraryItem: (SoundLibraryItem, Long, String?) -> Unit = { _, _, _ -> },
    val onUpdateTrackVolume: (String, Float) -> Unit,
    val onGenerateVoiceover: (String, VoiceoverLanguage, Float, Float, Long, Boolean, VoiceCharacterPreset) -> Unit,
    val onSelectClip: (String?, String?) -> Unit,
    val onTimelineZoomChange: (Float) -> Unit,
    val onUndo: () -> Unit,
    val onRedo: () -> Unit,
    val onMoveClip: (String, String, Long, Long) -> Boolean,
    val onMoveClipAcrossTracks: (String, String, String, Long, Boolean, Long) -> Boolean,
    val onMoveClipAcrossTracksPreSnapped: ((String, String, String, Long, Boolean, Long) -> Boolean)? = null,
    val onShiftClipLayerOrder: (Boolean) -> Unit = {},
    val onReorderClipInTrack: (String, Int, Int) -> Unit,
    val onTrimClipStart: (String, String, Long, Long) -> Unit,
    val onTrimClipStartPreSnapped: ((String, String, Long, Long) -> Unit)? = null,
    val onTrimClipEnd: (String, String, Long, Long) -> Unit,
    val onTrimClipEndPreSnapped: ((String, String, Long, Long) -> Unit)? = null,
    val onSplitAtPlayhead: (Long) -> Boolean,
    val onDuplicateSelectedClip: () -> Unit,
    val onDeleteSelectedClip: () -> Unit,
    val onDeleteClipById: (String, String) -> Unit,
    val onUpdateSelectedClipLabel: (String) -> Unit,
    val onUpdateSelectedClipSpeed: (Float) -> Unit,
    val onUpdateSelectedClipSpeedRamp: (String?, List<SpeedRampPoint>, Boolean) -> Unit = { _, _, _ -> },
    val onAutoCutSilenceGaps: (List<com.kimo.core.audio.SilenceGapInterval>) -> Unit = {},
    val onApplySmartProjectEdit: (com.kimo.core.model.EditorProject, String) -> Unit = { _, _ -> },
    val onReplaceClipWithUri: (String?, String, android.net.Uri) -> Unit = { _, _, _ -> },
    val onAddTextOverlay: (String, Long) -> Unit,
    val onUpdateSelectedClipTextStyle: (TextOverlayStyleSpec) -> Unit = {},
    val onUpdateSelectedClipTransitions: (ClipTransitionSpec, ClipTransitionSpec) -> Unit = { _, _ -> },
    val onPreviewSelectedClipTransitions: (ClipTransitionSpec, ClipTransitionSpec) -> Unit = { _, _ -> },
    val onApplyTransitionToAllCuts: (String, Long) -> Unit = { _, _ -> },
    val onUpdateProjectVideoFormat: (ExportResolution?, Int?) -> Unit = { _, _ -> },
    val onUpdateProjectFrame: (CameraFrameCustomization?) -> Unit = {},
    val onUpdateProjectSplitCollage: (MultiPanelState?) -> Unit = {},
    val onExtractAudioFromVideo: () -> Unit = {},
    val onBeginTransformEdit: () -> Unit,
    val onUpdateSelectedTransform: (TransformSpec, Boolean) -> Unit,
    val onResetSelectedTransform: () -> Unit,
    val onResetTransformProperty: (String) -> Unit = {},
    val onUpdateSelectedImageDurationUs: (Long) -> Unit = {},
    val onUpdateSelectedImageStyle: (ImageMaskShape, Float, Long, Long?, Long?) -> Unit = { _, _, _, _, _ -> },
    val onApplyKenBurnsPreset: (KenBurnsPreset) -> Unit = {},
    val onAddStickerGraphic: (String, Long) -> Unit = { _, _ -> },
    val onAddStudioAsset: (StudioAssetItem, AssetStyleCustomization, Long) -> Unit = { _, _, _ -> },
    val onResetClipEffects: () -> Unit = {},
    val onUpdateColorGrade: (ColorGradeSpec) -> Unit = {},
    val onApplyColorGradeToAllClips: (ColorGradeSpec) -> Unit = {},
    val onApplyCopycatColorGrade: (ColorGradeSpec, String) -> Unit = { _, _ -> },
    val onResetColorGrade: () -> Unit = {},
    val onSaveCustomColorPreset: (String, ColorGradeSpec) -> Unit = { _, _ -> },
    val onImportCubeLut: (Uri) -> Unit = {},
    val onToggleTrackVisibility: (String) -> Unit,
    val onToggleTrackMute: (String) -> Unit,
    val onToggleTrackLock: (String) -> Unit,
    val onApplyMotionPreset: (MotionPresetId) -> Unit,
    val onApplyMotionRecipe: (String?) -> Unit = {},
    val onUpdateMotionRecipeParams: (Float, Float) -> Unit = { _, _ -> },
    val onPreviewMotionRecipeParams: (Float, Float) -> Unit = { _, _ -> },
    val onToggleKeyframeAtPlayhead: (Long) -> Unit = {},
    val onAddKeyframeAtPlayhead: (Long, KeyframeProperty, Float, EasingSpec) -> Unit,
    val onRemoveKeyframesNearPlayhead: (Long) -> Unit,
    val onCopyKeyframesAtPlayhead: (Long) -> Unit = {},
    val onPasteKeyframesAtPlayhead: (Long) -> Unit = {},
    val onDeleteKeyframeById: (String) -> Unit = {},
    val onResetKeyframeProperty: (KeyframeProperty) -> Unit = {},
    val onUpdateSelectedClipEasing: (EasingSpec, String) -> Unit,
    val onToggleVisualEffect: (VisualEffectPresetId) -> Unit,
    val onUpdateVisualEffectIntensity: (String, Float) -> Unit,
    val onPreviewVisualEffectIntensity: (String, Float) -> Unit = { _, _ -> },
    val onToggleSnap: (Boolean) -> Unit = {},
    val onToggleRipple: (Boolean) -> Unit = {},
    val onSaveDoodleClip: (DoodleLayerSpec, Long, String?) -> Unit = { _, _, _ -> },
    val onInsertFreezeFrameAtPlayhead: (Long) -> Unit = {},
    val onRelinkOrDetachAudio: () -> Unit = {},
    val onPlayheadChanged: (Long) -> Unit = {},
    val onUpdateClipCutout: (ClipCutoutSpec) -> Unit = {},
    val onUpdateProjectDepthTypography: (com.kimo.core.model.DepthTypographySpec) -> Unit = {},
    val onDisableProjectDepthTypographyItems: (Set<String>) -> Unit = {},
    val onAddProjectDepthTypography: (com.kimo.core.model.DepthTypographySpec) -> String? = { null },
    val onRemoveProjectDepthTypography: (String) -> Unit = {},
    val onReorderTrackLayer: (String, Boolean) -> Unit = { _, _ -> },
    val onUpdateProjectVisualElements: (List<com.kimo.core.visualelements.VisualElement>, String) -> Unit = { _, _ -> },
    val onUpdateClipRestyle: (String?, Float) -> Unit = { _, _ -> },
    val onSlipSelectedClipSourceWindow: (Long) -> Unit = {},
    val onToggleSelectedClipMirror: (Boolean) -> Unit = {},
    val onDetectBeatsForSelectedClip: (Float) -> Unit = {},
    val onSplitClipAtNextBeat: (Long) -> Unit = {},
    val onToggleBeatSnap: (Boolean) -> Unit = {},
    val onToggleBeatMarkerAtPlayhead: (Long) -> Unit = {},
    val onMoveBeatMarker: (String, String, Int, Long) -> Unit = { _, _, _, _ -> },
    val onUpdateClipBlendMode: (ClipBlendMode, Float?) -> Unit = { _, _ -> },
    val onUpdateClipVideoMask: (VideoMaskSpec, Long?, Boolean) -> Unit = { _, _, _ -> },
    val onToggleClipMaskKeyframe: (Long) -> Unit = {},
    val onUpdateClipChromaKey: (ChromaKeySpec, Boolean) -> Unit = { _, _ -> },
    val onAddAdjustmentLayer: (Long) -> Unit = {},
    val onToggleReverseSelectedClip: () -> Unit = {},
    val onAddTimelineMarker: (Long) -> Unit = {},
    val onUpdateTimelineMarker: (String, String, Long, TimelineMarkerType) -> Unit = { _, _, _, _ -> },
    val onDeleteTimelineMarker: (String) -> Unit = {},
    val onUpsertVolumeEnvelopePoint: (String, String, String?, Long, Float, Boolean) -> Unit = { _, _, _, _, _, _ -> },
    val onDeleteVolumeEnvelopePoint: (String, String, String) -> Unit = { _, _, _ -> },
    val onApplyAutoDuckingEnvelope: (Float) -> Unit = {},
    val onClearVolumeEnvelope: () -> Unit = {},
    val onUpdateCanvasBackground: (CanvasBackgroundSpec) -> Unit = {},
    val onMatchCanvasBackgroundToFrame: (Long) -> Unit = {},
    val onCopySelectedClipAttributes: () -> Unit = {},
    val onPasteClipAttributes: (Set<ClipAttributeCategory>, Boolean) -> Unit = { _, _ -> },
    val onTrackOverlayTarget: (TrackingReticleDraft) -> Unit = {},
    val onAutoDetectTrackingBox: (com.kimo.core.model.TrackingTargetType, Long, (com.kimo.domain.analysis.NormalizedRect) -> Unit) -> Unit = { _, _, _ -> },
    val onTrackTargetFromTool: (TrackingReticleDraft, Long) -> Unit = { _, _ -> },
    val onUpdateMotionTrackSmoothness: (Float) -> Unit = {},
    val onClearClipMotionTrack: () -> Unit = {},
    val onRunAutoReframeOnClip: (com.kimo.core.model.AutoReframePacing) -> Unit = {},
    val onAddPrivacyBlurBox: () -> String? = { null },
    val onAutoDetectPrivacyFaces: () -> Unit = {},
    val onTrackPrivacyBlurRegion: (com.kimo.core.model.PrivacyBlurRegion) -> Unit = {},
    val onUpdatePrivacyBlurRegion: (com.kimo.core.model.PrivacyBlurRegion, Boolean) -> Unit = { _, _ -> },
    val onRemovePrivacyBlurRegion: (String) -> Unit = {},
    val onSetTimelineTrimMode: (com.kimo.core.model.TimelineTrimMode) -> Unit = {},
    val onSetCompoundMultiSelectMode: (Boolean) -> Unit = {},
    val onToggleMultiSelectClipId: (String) -> Unit = {},
    val onCreateCompoundFromMultiSelect: () -> Unit = {},
    val onEnterCompoundClip: (String, String) -> Unit = { _, _ -> },
    val onPopCompoundScope: () -> Unit = {},
    val onJumpToCompoundLevel: (Int) -> Unit = {},
    val onUngroupCompoundClip: (String, String) -> Unit = { _, _ -> },
    val onUngroupActiveCompoundScope: () -> Unit = {},
    val onPreviewSlipClipWindow: (String, String, Long) -> Unit = { _, _, _ -> },
    val onCommitSlipClipWindow: (String, String, Long) -> Unit = { _, _, _ -> },
    val onClearSlipPreview: () -> Unit = {},
    val onPreviewSlideClipBetweenNeighbors: (String, String, Long) -> Unit = { _, _, _ -> },
    val onCommitSlideClipBetweenNeighbors: (String, String, Long) -> Unit = { _, _, _ -> },
    val onClearSlidePreview: () -> Unit = {},
    val onResetSelectedClipMotion: () -> Unit = {},
    val onUpdateScreenDemo: (ScreenDemoSpec, Boolean) -> Unit = { _, _ -> },
    val onAutoGenerateScreenDemoZooms: () -> Unit = {},
    val onAddScreenDemoZoomAtPlayhead: (Long, Float, Float) -> Unit = { _, _, _ -> },
    val onAddScreenDemoTapAtPlayhead: (Long, Float, Float) -> Unit = { _, _, _ -> },
    val onPickScreenDemoFocusAtPlayhead: (Long, Float, Float) -> Unit = { _, _, _ -> }
)

@Stable
data class StudioProjectActions(
    val onLoadProject: (String) -> Unit,
    val onBack: () -> Unit,
    val onOpenBulkUploadInline: (trackId: String?) -> Unit,
    val onOpenBulkUploadStack: (insertAtUs: Long) -> Unit,
    val onRelinkAsset: (String, Uri) -> Unit,
    val onRenameProject: (String, String) -> Unit,
    val onFlushPendingSave: () -> Unit = {},
    val onAnalyzeFillers: (CaptionSourceTarget, FillerRemovalMode, String, Long) -> Unit = { _, _, _, _ -> },
    val onToggleFillerCandidateAccepted: (String) -> Unit = {},
    val onSetAllFillerCandidatesAccepted: (Boolean) -> Unit = {},
    val onTogglePreserveMusicAndVoiceoverForFillers: (Boolean) -> Unit = {},
    val onApplyAcceptedFillerCuts: () -> Unit = {},
    val onUndoAllFillerCuts: () -> Unit = {},
    val onApplyBrandKit: (BrandKitSpec, Boolean, Boolean, Long, Boolean) -> Unit,
    val onImportBrandLogo: (Uri, BrandKitSpec, (BrandKitSpec) -> Unit) -> Unit,
    val onSaveBrandProfile: (BrandKitSpec, Boolean) -> Unit = { _, _ -> },
    val onDeleteBrandProfile: (String) -> Unit = {},
    val onSetAiAnalysisMode: (AiAnalysisMode) -> Unit,
    val onRunAiAnalysis: (Boolean) -> Unit,
    val onRunCanvasAiEditDirector: (String) -> Unit = {},
    val onRunAutonomousAiEdit: (com.kimo.core.ai.AiAutoEditOptions) -> Unit = {},
    val onAiStyleDepthTypography: () -> Unit = {},
    val onAiPolishCaptions: () -> Unit = {},
    val onRunAiBeatSync: () -> Unit = {},
    val onRunAiBrollPunchIn: () -> Unit = {},
    val onSendCopilotPrompt: (String) -> Unit = {},
    val onApplyBarsolEditorialTemplate: () -> Unit = {},
    val onRunCopilotSelfGradeLoop: () -> Unit = {},
    val onRevertCopilotSnapshot: () -> Unit = {},
    val onSaveAsCustomTemplate: (String) -> Unit = {},
    val onCancelCanvasAiJob: () -> Unit = {},
    val onApplyAiSmartFraming: (MediaAnalysisResult) -> Unit,
    val onApplyAiSmartCut: (SmartClipSuggestion, (Long) -> Unit) -> Unit,
    val onSetAsrMode: (AsrEngineMode) -> Unit,
    val onSetAsrLanguage: (AsrLanguage) -> Unit,
    val onCaptionConfigChange: (CaptionGenerationConfig) -> Unit = {},
    val onGenerateSubtitles: (Boolean) -> Unit,
    val onAddManualSubtitleCue: (Long, Long, String) -> Unit,
    val onImportSubtitleCues: (List<SubtitleCue>) -> Unit = {},
    val onUpdateSubtitleCue: (String, String, Long, Long) -> Unit,
    val onDeleteSubtitleCue: (String) -> Unit,
    val onSetTranslationMode: (TranslationEngineMode) -> Unit,
    val onSetTargetTranslationLanguage: (TranslationLanguage) -> Unit,
    val onSetSubtitleDisplayMode: (SubtitleDisplayMode) -> Unit,
    val onTranslateSubtitles: (Boolean) -> Unit,
    val onUpdateSubtitleCueTranslation: (String, String?) -> Unit,
    val onClearSubtitleTranslations: () -> Unit,
    val onUpdateSubtitleStyle: (SubtitleStyleSpec) -> Unit,
    val onApplySubtitlePreset: (SubtitleTemplatePreset) -> Unit,
    val onAutoEmojiSubtitles: (Boolean) -> Unit = {},
    val onCutVideoBySubtitleCue: (String) -> Unit = {},
    val onReorderVideoBySubtitleCue: (String, Boolean) -> Unit = { _, _ -> },
    val onShowStudioNotification: (String, StudioNotificationType) -> Unit,
    val onStartMp4Export: (ExportRenderProfile) -> Unit,
    val onCancelMp4Export: () -> Unit,
    val onStartBatchMp4Export: (List<AspectRatioPreset>, ExportRenderProfile) -> Unit = { _, _ -> },
    val onCancelBatchMp4Export: () -> Unit = {},
    val onResetExportState: () -> Unit,
    val onSaveExportToGallery: (String) -> Unit,
    val onBuildShareIntent: (String) -> Intent?,
    val onOpenAsrModelDownload: () -> Unit = {},
    val onOpenTranslationModelDownload: () -> Unit = {},
    val onOpenAiModels: () -> Unit = {},
    val onOpenVisionModelDownload: () -> Unit = {},
    val onOpenThumbnailStudio: (Long) -> Unit = {},
    val onCaptureCoverAtPlayhead: (Long) -> Unit = {},
    val onGenerateAiCutoutCover: (String?, Boolean) -> Unit = { _, _ -> },
    val onImportGalleryCover: (Uri) -> Unit = {},
    val onSaveCoverMeta: (String, String, Long, Long) -> Unit = { _, _, _, _ -> },
    val onBakeAndSaveStyledCover: (String, String, Long, Long, Boolean, Boolean, Boolean) -> Unit = { _, _, _, _, _, _, _ -> },
    val onImportUrisToLibrary: (List<Uri>) -> Unit = {},
    val onAddDownloadedBrollToTimeline: (java.io.File, String, Boolean, Long) -> Unit = { _, _, _, _ -> },
    val onToggleMediaAssetSelection: (String) -> Unit = {},
    val onSelectAllMediaAssets: () -> Unit = {},
    val onClearMediaAssetSelection: () -> Unit = {},
    val onPreviewLibraryAsset: (String?) -> Unit = {},
    val onAddSelectedLibraryAssetsToTimeline: (Boolean) -> Unit = {},
    val onReplaceSelectedClipWithLibraryAsset: (String) -> Unit = {},
    val onRemoveLibraryAssets: (Set<String>, Boolean) -> Unit = { _, _ -> },
    val onRestoreHistoryEntry: (Int) -> Unit = {},
    val onSaveProjectCheckpoint: (String) -> Unit = {},
    val onRestoreProjectCheckpoint: (String) -> Unit = {},
    val onForkProjectCheckpoint: (String) -> Unit = {},
    val onDeleteProjectCheckpoint: (String) -> Unit = {},
    val onPersistExportSettings: (ExportRenderProfile) -> Unit = {},
    val onSaveExportCopyToUri: (String, Uri) -> Unit = { _, _ -> },
    val onRestoreRecoveryDraft: () -> Unit = {},
    val onDiscardRecoveryDraft: () -> Unit = {},
    val onSaveProjectLink: (ProjectLinkSpec) -> Unit = {},
    val onRemoveProjectLink: (String) -> Unit = {},
    val onToggleProjectLinkPin: (String) -> Unit = {},
    val onToggleSimpleStudioMode: (Boolean) -> Unit = {},
    val onCompleteStudioCoachmark: () -> Unit = {},
    val onDismissNotification: () -> Unit
)

@Stable
internal class StudioShellUiState {
    var isFullscreenPreview by mutableStateOf(false)
    var showVoiceoverRecordBar by mutableStateOf(false)
    var showEditorTeleprompter by mutableStateOf(false)
    var showRenameDialog by mutableStateOf(false)
    var renameInput by mutableStateOf("")
    var showAddTextDialog by mutableStateOf(false)
    var addTextInput by mutableStateOf("")
    var showCustomAspectDialog by mutableStateOf(false)
    var customWidthInput by mutableStateOf("1080")
    var customHeightInput by mutableStateOf("1920")
    var showDeleteClipConfirm by mutableStateOf(false)
    var showExportDrawer by mutableStateOf(false)
    var showBrandKitDrawer by mutableStateOf(false)
    var showAiAnalyzeDrawer by mutableStateOf(false)
    var showCopilotDrawer by mutableStateOf(false)
    var showSubtitlesDrawer by mutableStateOf(false)
    var showFillerRemovalDrawer by mutableStateOf(false)
    var showSoundLibraryDrawer by mutableStateOf(false)
    var showMusicLibraryDrawer by mutableStateOf(false)
    var showTransitionsDrawer by mutableStateOf(false)
    var showProjectDropdown by mutableStateOf(false)
    var showFormatPopover by mutableStateOf(false)
    var soundReplaceTargetClipId by mutableStateOf<String?>(null)
    var showAudioVoiceoverDrawer by mutableStateOf(false)
    var audioDrawerInitialTab by mutableStateOf(AudioStudioTab.DENOISE)
    var monitorVideoWhileRecording by mutableStateOf(true)
    var showMediaLibraryDrawer by mutableStateOf(false)
    var showAssetsPickerDrawer by mutableStateOf(false)
    var showMoreMenu by mutableStateOf(false)
    var showEditHistoryDialog by mutableStateOf(false)
    var showCoverOptionsSheet by mutableStateOf(false)
    var colorCompareBefore by mutableStateOf(false)
    var splitPulseNonce by mutableIntStateOf(0)
    var lastSplitCutUs by mutableLongStateOf(-1L)
    var showProjectSearchSheet by mutableStateOf(false)
    var relinkTargetAssetId by mutableStateOf<String?>(null)
    var activeTool by mutableStateOf<StudioToolOption?>(null)
    var forceGlobalTools by mutableStateOf(false)
    var activeGlobalHub by mutableStateOf<StudioGlobalHub?>(null)
    var doodleDraftStrokes by mutableStateOf<List<DoodleStrokeSpec>>(emptyList())
    var doodleActivePoints by mutableStateOf<List<DoodlePoint>>(emptyList())
    var doodleColorHex by mutableLongStateOf(0xFFFFFFFFL)
    var doodleStrokeWidthNorm by mutableStateOf(0.016f)
    var doodleBrushStyle by mutableStateOf(DoodleBrushStyle.MARKER)
    var doodleOpacity by mutableStateOf(1.0f)
    var doodleAnimation by mutableStateOf(DoodleAnimationType.DRAW_ON)
    var doodleAnimationSpeed by mutableStateOf(1.0f)
    var doodleLoopAnimation by mutableStateOf(true)
    var doodleEditClipId by mutableStateOf<String?>(null)
    var doodleReplayEpoch by mutableIntStateOf(0)
    var showSafeZoneOverlay by mutableStateOf(false)
    var compositeTab by mutableStateOf(StudioCompositeTab.BLEND)
    var isChromaEyedropperActive by mutableStateOf(false)
    var isAudioEnvelopeEditMode by mutableStateOf(false)
    var showFloatingScopes by mutableStateOf(false)
    var floatingScopeMode by mutableStateOf(FloatingScopeMode.WAVEFORM)
    var selectedHslBand by mutableStateOf(HslColorBand.RED)
    var isHslCanvasTouchActive by mutableStateOf(false)
    var showPasteAttributesDialog by mutableStateOf(false)
    var isMotionTrackMode by mutableStateOf(false)
    var trackingReticleDraft by mutableStateOf(TrackingReticleDraft())
    var autoReframePacing by mutableStateOf(com.kimo.core.model.AutoReframePacing.SMOOTH_CINEMA)
    var isPrivacyBlurEditMode by mutableStateOf(false)
    var selectedPrivacyBlurRegionId by mutableStateOf<String?>(null)
    var selectedVisualElementId by mutableStateOf<String?>(null)
    var selectedDepthTextId by mutableStateOf<String?>(null)
    var showStudioCoachmarkOverride by mutableStateOf(false)
    var isScreenDemoFocusPickMode by mutableStateOf(false)
    var showScreenRecorderDialog by mutableStateOf(false)
    var cutoutBrushIsAdd by mutableStateOf(true)
    var cutoutBrushRadiusNorm by mutableStateOf(0.065f)
}

@Composable
internal fun rememberStudioShellUiState(projectId: String): StudioShellUiState {
    return remember(projectId) { StudioShellUiState() }
}

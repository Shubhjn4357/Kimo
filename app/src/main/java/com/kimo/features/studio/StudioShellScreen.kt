package com.kimo.features.studio
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.AudioIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.core.ui.icons.MediaIcons

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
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
import kotlin.math.roundToInt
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
import com.kimo.core.audio.AudioDeviceTier
import com.kimo.core.audio.DeepFilterAudioProcessor
import com.kimo.core.audio.DeviceAudioTierDetector
import com.kimo.core.audio.KimoSpeechAudioProcessor
import com.kimo.core.audio.StudioAudioCleanupChainFactory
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
import com.kimo.core.motion.MotionCurveEvaluator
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
import com.kimo.design.components.StudioSlider
import com.kimo.design.components.StudioSurfaceCard
import com.kimo.design.components.StudioTactileRotaryDial
import com.kimo.design.tokens.KimoDesign
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoSpacing
import com.kimo.features.ProjectLoadState
import com.kimo.features.StudioNotificationMessage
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
    initialTimelineHeightFraction: Float = 0.46f,
    onTimelineHeightFractionChange: (Float) -> Unit = {},
    optimizeForFasterEditing: Boolean = true,
    onToggleOptimizeForFasterEditing: ((Boolean) -> Unit)? = null,
    previewFrameRateCap: Int = 60,
    showTimelineWaveforms: Boolean = true,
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
    voiceoverRecordingState: com.kimo.core.audio.VoiceoverRecordingSnapshot = com.kimo.core.audio.VoiceoverRecordingSnapshot(),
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
    onCaptureNoiseProfile: () -> Unit = {},
    onResetAudioDenoise: () -> Unit = {},
    onStartVoiceoverRecord: () -> Unit = {},
    onPauseVoiceoverRecord: () -> Unit = {},
    onResumeVoiceoverRecord: () -> Unit = {},
    onStopVoiceoverRecord: () -> Unit = {},
    onToggleVoiceoverRecordPreview: () -> Unit = {},
    onDiscardVoiceoverRecord: () -> Unit = {},
    onSaveVoiceoverRecordingToTimeline: (Long, Boolean, AudioEnhancementSpec) -> Unit = { _, _, _ -> },
    fillerRemovalUiState: FillerRemovalUiState = FillerRemovalUiState(),
    onAnalyzeFillers: (com.kimo.core.asr.CaptionSourceTarget, com.kimo.core.asr.FillerRemovalMode, String, Long) -> Unit = { _, _, _, _ -> },
    onToggleFillerCandidateAccepted: (String) -> Unit = {},
    onSetAllFillerCandidatesAccepted: (Boolean) -> Unit = {},
    onTogglePreserveMusicAndVoiceoverForFillers: (Boolean) -> Unit = {},
    onApplyAcceptedFillerCuts: () -> Unit = {},
    onUndoAllFillerCuts: () -> Unit = {},
    onAddSoundLibraryItem: (com.kimo.core.audio.SoundLibraryItem, Long, String?) -> Unit = { _, _, _ -> },
    onUpdateTrackVolume: (String, Float) -> Unit,
    onGenerateVoiceover: (String, VoiceoverLanguage, Float, Float, Long, Boolean, VoiceCharacterPreset) -> Unit,
    onSelectClip: (String?, String?) -> Unit,
    onTimelineZoomChange: (Float) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onMoveClip: (String, String, Long, Long) -> Boolean,
    onMoveClipAcrossTracks: (String, String, String, Long, Boolean, Long) -> Boolean,
    onShiftClipLayerOrder: (Boolean) -> Unit = {},
    onReorderClipInTrack: (String, Int, Int) -> Unit,
    onTrimClipStart: (String, String, Long, Long) -> Unit,
    onTrimClipEnd: (String, String, Long, Long) -> Unit,
    onSplitAtPlayhead: (Long) -> Boolean,
    onDuplicateSelectedClip: () -> Unit,
    onDeleteSelectedClip: () -> Unit,
    onDeleteClipById: (String, String) -> Unit,
    onUpdateSelectedClipLabel: (String) -> Unit,
    onUpdateSelectedClipSpeed: (Float) -> Unit,
    onUpdateSelectedClipSpeedRamp: (String?, List<com.kimo.core.model.SpeedRampPoint>, Boolean) -> Unit = { _, _, _ -> },
    onAddTextOverlay: (String, Long) -> Unit,
    onUpdateSelectedClipTextStyle: (com.kimo.core.model.TextOverlayStyleSpec) -> Unit = {},
    onUpdateSelectedClipTransitions: (com.kimo.core.model.ClipTransitionSpec, com.kimo.core.model.ClipTransitionSpec) -> Unit = { _, _ -> },
    onApplyTransitionToAllCuts: (String, Long) -> Unit = { _, _ -> },
    onUpdateProjectVideoFormat: (com.kimo.core.model.ExportResolution?, Int?) -> Unit = { _, _ -> },
    onUpdateProjectFrame: (com.kimo.feature.camera.domain.model.CameraFrameCustomization?) -> Unit = {},
    onUpdateProjectSplitCollage: (com.kimo.feature.camera.domain.model.MultiPanelState?) -> Unit = {},
    onExtractAudioFromVideo: () -> Unit = {},
    onBeginTransformEdit: () -> Unit,
    onUpdateSelectedTransform: (TransformSpec, Boolean) -> Unit,
    onResetSelectedTransform: () -> Unit,
    onResetTransformProperty: (String) -> Unit = {},
    onUpdateSelectedImageDurationUs: (Long) -> Unit = {},
    onUpdateSelectedImageStyle: (
        com.kimo.core.model.ImageMaskShape,
        Float,
        Long,
        Long?,
        Long?
    ) -> Unit = { _, _, _, _, _ -> },
    onApplyKenBurnsPreset: (com.kimo.core.model.KenBurnsPreset) -> Unit = {},
    onAddStickerGraphic: (String, Long) -> Unit = { _, _ -> },
    onAddStudioAsset: (com.kimo.core.assets.StudioAssetItem, com.kimo.core.assets.AssetStyleCustomization, Long) -> Unit = { _, _, _ -> },
    onResetClipEffects: () -> Unit = {},
    onUpdateColorGrade: (com.kimo.core.model.ColorGradeSpec) -> Unit = {},
    onApplyColorGradeToAllClips: (com.kimo.core.model.ColorGradeSpec) -> Unit = {},
    onResetColorGrade: () -> Unit = {},
    onSaveCustomColorPreset: (String, com.kimo.core.model.ColorGradeSpec) -> Unit = { _, _ -> },
    onImportCubeLut: (Uri) -> Unit = {},
    onFlushPendingSave: () -> Unit = {},
    onToggleTrackVisibility: (String) -> Unit,
    onToggleTrackMute: (String) -> Unit,
    onToggleTrackLock: (String) -> Unit,
    onApplyMotionPreset: (MotionPresetId) -> Unit,
    onApplyMotionRecipe: (String?) -> Unit = {},
    onUpdateMotionRecipeParams: (Float, Float) -> Unit = { _, _ -> },
    onToggleKeyframeAtPlayhead: (Long) -> Unit = {},
    onAddKeyframeAtPlayhead: (Long, KeyframeProperty, Float, EasingSpec) -> Unit,
    onRemoveKeyframesNearPlayhead: (Long) -> Unit,
    onCopyKeyframesAtPlayhead: (Long) -> Unit = {},
    onPasteKeyframesAtPlayhead: (Long) -> Unit = {},
    onDeleteKeyframeById: (String) -> Unit = {},
    onResetKeyframeProperty: (KeyframeProperty) -> Unit = {},
    copiedKeyframesCount: Int = 0,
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
    captionConfig: com.kimo.core.asr.CaptionGenerationConfig = com.kimo.core.asr.CaptionGenerationConfig(),
    onCaptionConfigChange: (com.kimo.core.asr.CaptionGenerationConfig) -> Unit = {},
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
    selectedAsrModelName: String? = null,
    translationModelInstalled: Boolean = false,
    onOpenAsrModelDownload: () -> Unit = {},
    onOpenTranslationModelDownload: () -> Unit = {},
    onOpenAiModels: () -> Unit = {},
    onOpenVisionModelDownload: () -> Unit = {},
    onOpenThumbnailStudio: (Long) -> Unit = {},
    onCaptureCoverAtPlayhead: (Long) -> Unit = {},
    onImportGalleryCover: (Uri) -> Unit = {},
    onSaveCoverMeta: (title: String, styleId: String, accentColorHex: Long, frameUs: Long) -> Unit = { _, _, _, _ -> },
    onSaveDoodleClip: (com.kimo.core.model.DoodleLayerSpec, Long, String?) -> Unit = { _, _, _ -> },
    onInsertFreezeFrameAtPlayhead: (Long) -> Unit = {},
    waveformsByKey: Map<String, List<Float>> = emptyMap(),
    onRelinkOrDetachAudio: () -> Unit = {},
    onPlayheadChanged: (Long) -> Unit = {},
    mediaLibraryState: com.kimo.features.MediaLibraryState = com.kimo.features.MediaLibraryState(),
    selectedMediaState: com.kimo.features.SelectedMediaState = com.kimo.features.SelectedMediaState(),
    previewSelectionState: com.kimo.features.PreviewSelectionState = com.kimo.features.PreviewSelectionState(),
    onImportUrisToLibrary: (List<Uri>) -> Unit = {},
    onToggleMediaAssetSelection: (String) -> Unit = {},
    onSelectAllMediaAssets: () -> Unit = {},
    onClearMediaAssetSelection: () -> Unit = {},
    onPreviewLibraryAsset: (String?) -> Unit = {},
    onAddSelectedLibraryAssetsToTimeline: (Boolean) -> Unit = {},
    onReplaceSelectedClipWithLibraryAsset: (String) -> Unit = {},
    onRemoveLibraryAssets: (Set<String>, Boolean) -> Unit = { _, _ -> },
    editHistoryEntries: List<com.kimo.core.timeline.EditHistoryEntry> = emptyList(),
    onRestoreHistoryEntry: (Int) -> Unit = {},
    projectCheckpoints: List<com.kimo.core.storage.ProjectCheckpoint> = emptyList(),
    onSaveProjectCheckpoint: (String) -> Unit = {},
    onRestoreProjectCheckpoint: (String) -> Unit = {},
    onForkProjectCheckpoint: (String) -> Unit = {},
    onDeleteProjectCheckpoint: (String) -> Unit = {},
    onPersistExportSettings: (ExportRenderProfile) -> Unit = {},
    onSaveExportCopyToUri: (String, Uri) -> Unit = { _, _ -> },
    pendingRecoveryDraft: com.kimo.core.storage.ProjectRecoveryDraft? = null,
    onRestoreRecoveryDraft: () -> Unit = {},
    onDiscardRecoveryDraft: () -> Unit = {},
    onSaveProjectLink: (com.kimo.core.model.ProjectLinkSpec) -> Unit = {},
    onRemoveProjectLink: (String) -> Unit = {},
    onToggleProjectLinkPin: (String) -> Unit = {},
    onUpdateClipCutout: (com.kimo.core.model.ClipCutoutSpec) -> Unit = {},
    onUpdateClipRestyle: (String?, Float) -> Unit = { _, _ -> },
    onSlipSelectedClipSourceWindow: (Long) -> Unit = {},
    onToggleSelectedClipMirror: (Boolean) -> Unit = {},
    onDetectBeatsForSelectedClip: (Float) -> Unit = {},
    onSplitClipAtNextBeat: (Long) -> Unit = {},
    onDismissNotification: () -> Unit
) {
    val view = LocalView.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var isFullscreenPreview by rememberSaveable { mutableStateOf(false) }
    var timelineHeightFraction by rememberSaveable {
        mutableFloatStateOf(
            if (initialTimelineHeightFraction <= 0.01f) TIMELINE_COLLAPSED_FRACTION
            else initialTimelineHeightFraction.coerceIn(TIMELINE_MIN_OPEN_FRACTION, TIMELINE_MAX_FRACTION)
        )
    }
    var hasUserResizedTimeline by remember { mutableStateOf(false) }
    LaunchedEffect(initialTimelineHeightFraction) {
        if (!hasUserResizedTimeline) {
            timelineHeightFraction = if (initialTimelineHeightFraction <= 0.01f) {
                TIMELINE_COLLAPSED_FRACTION
            } else {
                initialTimelineHeightFraction.coerceIn(TIMELINE_MIN_OPEN_FRACTION, TIMELINE_MAX_FRACTION)
            }
        }
    }
    var showVoiceoverRecordBar by rememberSaveable { mutableStateOf(false) }
    var showEditorTeleprompter by rememberSaveable { mutableStateOf(false) }
    BackHandler {
        when {
            isFullscreenPreview -> isFullscreenPreview = false
            showEditorTeleprompter -> showEditorTeleprompter = false
            showVoiceoverRecordBar -> showVoiceoverRecordBar = false
            else -> onBack()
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
    var showFillerRemovalDrawer by remember { mutableStateOf(false) }
    var showSoundLibraryDrawer by remember { mutableStateOf(false) }
    var showMusicLibraryDrawer by remember { mutableStateOf(false) }
    var showTransitionsDrawer by remember { mutableStateOf(false) }
    var showProjectDropdown by remember { mutableStateOf(false) }
    var showFormatPopover by remember { mutableStateOf(false) }
    var soundReplaceTargetClipId by remember { mutableStateOf<String?>(null) }
    var showAudioVoiceoverDrawer by remember { mutableStateOf(false) }
    var audioDrawerInitialTab by rememberSaveable { mutableStateOf(AudioStudioTab.DENOISE) }
    var monitorVideoWhileRecording by rememberSaveable { mutableStateOf(true) }
    var showMediaLibraryDrawer by remember { mutableStateOf(false) }
    var showAssetsPickerDrawer by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showEditHistoryDialog by remember { mutableStateOf(false) }
    var showCoverOptionsSheet by remember { mutableStateOf(false) }
    var colorCompareBefore by rememberSaveable { mutableStateOf(false) }
    var splitPulseNonce by remember { mutableIntStateOf(0) }
    var lastSplitCutUs by remember { mutableLongStateOf(-1L) }
    var showProjectSearchSheet by remember { mutableStateOf(false) }

    val coverPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onImportGalleryCover(uri)
        }
    }

    val timelineViewModel: MultiTrackTimelineViewModel = viewModel()
    val timelineUiState by timelineViewModel.uiState.collectAsStateWithLifecycle()
    var relinkTargetAssetId by remember { mutableStateOf<String?>(null) }

    // Floating tool overlay state + asset-context toggle
    var activeTool by rememberSaveable { mutableStateOf<StudioToolOption?>(null) }
    var forceGlobalTools by rememberSaveable { mutableStateOf(false) }

    // Live Animated Doodle Studio draft state
    var doodleDraftStrokes by remember { mutableStateOf<List<com.kimo.core.model.DoodleStrokeSpec>>(emptyList()) }
    var doodleActivePoints by remember { mutableStateOf<List<com.kimo.core.model.DoodlePoint>>(emptyList()) }
    var doodleColorHex by rememberSaveable { mutableStateOf(0xFFFFFFFFL) }
    var doodleStrokeWidthNorm by rememberSaveable { mutableStateOf(0.016f) }
    var doodleBrushStyle by rememberSaveable { mutableStateOf(com.kimo.core.model.DoodleBrushStyle.MARKER) }
    var doodleOpacity by rememberSaveable { mutableStateOf(1.0f) }
    var doodleAnimation by rememberSaveable { mutableStateOf(com.kimo.core.model.DoodleAnimationType.DRAW_ON) }
    var doodleAnimationSpeed by rememberSaveable { mutableStateOf(1.0f) }
    var doodleLoopAnimation by rememberSaveable { mutableStateOf(true) }
    var doodleEditClipId by remember { mutableStateOf<String?>(null) }
    var doodleReplayEpoch by remember { mutableStateOf(0) }
    var showSafeZoneOverlay by rememberSaveable { mutableStateOf(false) }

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
                    com.kimo.design.components.StudioLoadingSpinner(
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
                        .padding(innerPadding)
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
                                    imageVector = MediaIcons.Gallery,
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
                                    leadingIcon = MediaIcons.Gallery,
                                    onClick = { onOpenBulkUploadInline(null) },
                                    hapticsEnabled = hapticsEnabled,
                                    modifier = Modifier.fillMaxWidth(),
                                    testTag = "studio_gate_upload_button"
                                )
                                StudioSecondaryButton(
                                    text = "Back to Create Hub",
                                    leadingIcon = AppIcons.Back,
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
                val deviceAudioTier = remember(context) {
                    DeviceAudioTierDetector.detectTier(context)
                }
                // Live preview defaults to pure-Kotlin DSP (zero native JNI risk on import/reopen);
                // DeepFilterNet native JNI is only enabled in live preview when explicitly requested via forceLiveNeuralPreview.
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

                LaunchedEffect(isPlaying) {
                    timelineViewModel.setPlaying(isPlaying)
                }
                LaunchedEffect(project.id, project.subtitles) {
                    var lastSyncAtMs = 0L
                    androidx.compose.runtime.snapshotFlow { playheadUs }.collect { currentUs ->
                        val now = System.currentTimeMillis()
                        if (!isPlaying || (now - lastSyncAtMs) >= 80L) {
                            lastSyncAtMs = now
                            onPlayheadChanged(currentUs)
                            timelineViewModel.updatePlaybackPosition(currentUs, project.subtitles)
                        }
                    }
                }

                val assetMap = remember(project.assets) { project.assets.associateBy { it.id } }

                // Structural playlist signature: ignores non-structural edits (text drag, filters,
                // keyframes, subtitles) so ExoPlayer NEVER resets/re-buffers during editing.
                val previewPlaylistSignature = remember(project.tracks, assetMap, missingAssetIds, optimizeForFasterEditing) {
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
                        val proxyFile = if (optimizeForFasterEditing && asset.mediaType == MediaType.VIDEO) {
                            asset.proxyPath?.let(::File)?.takeIf { it.exists() && it.length() > 0L }
                        } else null
                        val localFile = proxyFile ?: asset.localPath?.let(::File)?.takeIf { it.exists() && it.length() > 0L }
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
                        val proxyFile = if (optimizeForFasterEditing && asset.mediaType == MediaType.VIDEO) {
                            asset.proxyPath?.let(::File)?.takeIf { it.exists() && it.length() > 0L }
                        } else null
                        val localFile = proxyFile ?: asset.localPath?.let(::File)?.takeIf { it.exists() && it.length() > 0L }
                        val uri = localFile?.let(Uri::fromFile) ?: runCatching { Uri.parse(asset.uri) }.getOrNull()
                            ?: return@mapNotNull null
                        val startMs = (clip.sourceStartUs / 1000L).coerceAtLeast(0L)
                        val endMs = (clip.sourceEndUs / 1000L).coerceAtLeast(startMs + 250L)
                        val assetDurationMs = ((asset.durationUs ?: 0L) / 1000L).coerceAtLeast(0L)
                        val needsClipping = startMs > 16L || (assetDurationMs > 0L && endMs < assetDurationMs - 16L)
                        val mediaItemBuilder = MediaItem.Builder().setUri(uri)
                        if (needsClipping) {
                            mediaItemBuilder.setClippingConfiguration(
                                MediaItem.ClippingConfiguration.Builder()
                                    .setStartPositionMs(startMs)
                                    .setEndPositionMs(endMs)
                                    .build()
                            )
                        }
                        val mediaItem = mediaItemBuilder.build()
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
                        project.tracks.filter { it.type.isAudioTrack }.all { it.muted }
                    }
                }

                val timelineSnapshot = remember(project.tracks, project.assets, playheadUs) {
                    StudioCompositionFactory.resolveTimelineSnapshot(project, playheadUs)
                }
                val latestTotalDurationUs by androidx.compose.runtime.rememberUpdatedState(timelineSnapshot.totalDurationUs)
                // Keep playhead strictly within actual content duration if user trims or deletes clips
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

                val contextualTools = remember(selectedTrackType, forceGlobalTools) {
                    StudioContextualTools.resolveTools(selectedTrackType, forceGlobalTools)
                }

                var pendingOpenTool by remember(project.id) { mutableStateOf<StudioToolOption?>(null) }

                // Apply deferred tool opening once contextualTools reflects the newly selected track,
                // and dismiss floating tool only if current tool is genuinely invalid for this track.
                LaunchedEffect(contextualTools, pendingOpenTool) {
                    val pending = pendingOpenTool
                    if (pending != null) {
                        if (pending in contextualTools) {
                            activeTool = pending
                            pendingOpenTool = null
                        }
                    } else if (activeTool != null && activeTool !in contextualTools) {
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
                var useStockPlayerFallback by remember(project.id, previewPlaylistSignature) { mutableStateOf(false) }

                // Dedicated speech processor per primary ExoPlayer instance — NEVER shared with secondaryAudioPlayer or across rebuilds!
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
                                arrayOf<androidx.media3.common.audio.AudioProcessor>(primarySpeechProcessor)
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
                            .setLoadControl(DeviceAudioTierDetector.recommendedLoadControl(deviceAudioTier))
                            .build()
                            .apply {
                                videoScalingMode = androidx.media3.common.C.VIDEO_SCALING_MODE_SCALE_TO_FIT
                            }
                    }.onFailure { err ->
                        Log.e("KimoStudioPlayer", "Failed to build ExoPlayer", err)
                    }.getOrNull()
                }

                val latestIsPureVideo by androidx.compose.runtime.rememberUpdatedState(isVisualTimelinePureVideo)
                val latestPreviewSlices by androidx.compose.runtime.rememberUpdatedState(previewSlices)

                DisposableEffect(player) {
                    onDispose {
                        runCatching { player?.release() }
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
                            player?.pause()
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)

                    onDispose {
                        lifecycleOwner.lifecycle.removeObserver(observer)
                        player?.removeListener(listener)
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

                val activePlayheadClip = remember(timelineSnapshot) {
                    timelineSnapshot.orderedVisualClips.getOrNull(timelineSnapshot.activeClipIndex)
                }

                // Synchronized secondary audio & voiceover slices so multi-track audio plays live with video
                val secondaryAudioSignature = remember(project.tracks, assetMap, missingAssetIds, hasVideoSlices) {
                    if (!hasVideoSlices) emptyList()
                    else project.tracks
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
                    else project.tracks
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
                val secondaryVoiceoverSignature = remember(project.tracks, assetMap, missingAssetIds, hasVideoSlices) {
                    if (!hasVideoSlices) emptyList()
                    else project.tracks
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
                    else project.tracks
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
                // Dedicated speech processor strictly owned by secondaryAudioPlayer to prevent multi-thread ExoPlayer DSP corruption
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
                val voiceoverAudioPlayer = remember(project.id, secondaryVoiceoverSlices.isNotEmpty(), deviceAudioTier) {
                    if (secondaryVoiceoverSlices.isEmpty()) return@remember null
                    runCatching {
                        ExoPlayer.Builder(context)
                            .setLoadControl(DeviceAudioTierDetector.recommendedLoadControl(deviceAudioTier))
                            .build()
                    }.getOrNull()
                }

                // Mute video's embedded audio only when the clip itself is muted OR a playable linked audio slice exists
                val linkedAudioSlicePlayable = remember(activePlayheadClip?.linkedAudioClipId, secondaryAudioSlices, secondaryAudioPlayer) {
                    val linkedId = activePlayheadClip?.linkedAudioClipId
                    linkedId != null && secondaryAudioPlayer != null && secondaryAudioSlices.any { it.clipId == linkedId }
                }
                val activeVideoMutedForLinkedAudio = hasVideoSlices &&
                    activePlayheadClip != null &&
                    !activePlayheadClip.audioDetached &&
                    linkedAudioSlicePlayable
                val activeVideoClipMuted = activePlayheadClip?.audioEnhancement?.muted == true

                val isLiveVoiceRecording =
                    voiceoverRecordingState.status == com.kimo.core.audio.VoiceoverRecordStatus.RECORDING
                LaunchedEffect(
                    player,
                    baseVideoMuted,
                    activeVideoMutedForLinkedAudio,
                    activeVideoClipMuted,
                    activePlayheadClip,
                    playheadUs,
                    timelineUiState.audioCompareBypass,
                    isLiveVoiceRecording
                ) {
                    val targetVolume = when {
                        baseVideoMuted || activeVideoMutedForLinkedAudio || activeVideoClipMuted || isLiveVoiceRecording -> 0f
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
                    } else if (!isLiveVoiceRecording && voiceoverRecordingState.status == com.kimo.core.audio.VoiceoverRecordStatus.STOPPED_READY) {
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
                    secondaryAudioPlayer?.addListener(secondaryListener)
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

                fun syncAuxiliaryPlayerToPlayhead(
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
                        val driftMs = kotlin.math.abs(auxPlayer.currentPosition - offsetMs)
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

                val liveClipSpeed = run {
                    val clip = activePlayheadClip ?: selectedClip
                    val pts = clip?.speedRampPoints.orEmpty()
                    if (clip != null && pts.size >= 2) {
                        val dur = com.kimo.core.timeline.TimelineEngine.clipDurationUs(clip).coerceAtLeast(1L)
                        val frac = ((playheadUs - clip.timelineStartUs).toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                        val sorted = pts.sortedBy { it.positionFraction }
                        val idx = sorted.indexOfLast { it.positionFraction <= frac }.coerceIn(0, sorted.lastIndex - 1)
                        val p0 = sorted[idx]
                        val p1 = sorted[idx + 1]
                        val span = (p1.positionFraction - p0.positionFraction).coerceAtLeast(0.001f)
                        val t = ((frac - p0.positionFraction) / span).coerceIn(0f, 1f)
                        // Smoothstep easing between speed ramp nodes
                        val smoothT = t * t * (3f - 2f * t)
                        (p0.speedMultiplier + (p1.speedMultiplier - p0.speedMultiplier) * smoothT).coerceIn(0.25f, 4.0f)
                    } else {
                        (clip?.speed ?: 1.0f).coerceIn(0.25f, 4.0f)
                    }
                }
                val liveVoicePitch = activeAudioSpec.pitchFactor.coerceIn(0.65f, 1.45f)

                LaunchedEffect(
                    primarySpeechProcessor,
                    secondarySpeechProcessor,
                    deepFilterAudioProcessor,
                    activeAudioSpec,
                    timelineUiState.audioCompareBypass
                ) {
                    primarySpeechProcessor.updateConfig(
                        spec = activeAudioSpec,
                        duckingGain = 1.0f,
                        bypassNoiseClean = timelineUiState.audioCompareBypass
                    )
                    secondarySpeechProcessor.updateConfig(
                        spec = activeAudioSpec,
                        duckingGain = 1.0f,
                        bypassNoiseClean = timelineUiState.audioCompareBypass
                    )
                    deepFilterAudioProcessor?.let { df ->
                        val enableNeuralLive = activeAudioSpec.noiseCleanEnabled &&
                            activeAudioSpec.deepFilterEnabled &&
                            activeAudioSpec.forceLiveNeuralPreview &&
                            !timelineUiState.audioCompareBypass
                        df.isEnabled = enableNeuralLive
                        df.setStrength(
                            DeepFilterAudioProcessor.attenuationDbFromSpec(activeAudioSpec)
                        )
                    }
                }

                LaunchedEffect(player, secondaryAudioPlayer, voiceoverAudioPlayer, liveClipSpeed, liveVoicePitch) {
                    runCatching {
                        val params = PlaybackParameters(liveClipSpeed, liveVoicePitch)
                        player?.playbackParameters = params
                        secondaryAudioPlayer?.playbackParameters = params
                    }
                }

                LaunchedEffect(secondaryAudioPlayer, voiceoverAudioPlayer, project.tracks, playheadUs, isPlaying) {
                    val activeAudioClip = project.tracks
                        .filter { (it.type == TrackType.AUDIO || it.type == TrackType.MUSIC || it.type == TrackType.SFX) && !it.muted }
                        .flatMap { it.clips }
                        .firstOrNull { c ->
                            val endUs = c.timelineStartUs + StudioCompositionFactory.clipDurationUs(c)
                            playheadUs in c.timelineStartUs..endUs
                        }
                    val audioTrackVolume = when {
                        activeAudioClip?.audioEnhancement?.muted == true -> 0f
                        activeAudioClip != null -> {
                            val durUs = StudioCompositionFactory.clipDurationUs(activeAudioClip)
                            val localUs = (playheadUs - activeAudioClip.timelineStartUs).coerceIn(0L, durUs)
                            MotionCurveEvaluator.evaluateAudioEnvelopeVolumeAt(activeAudioClip, localUs, durUs)
                        }
                        project.tracks.any { (it.type == TrackType.AUDIO || it.type == TrackType.MUSIC || it.type == TrackType.SFX) && !it.muted } -> 1f
                        else -> 0f
                    }
                    val voiceoverActiveNow = secondaryVoiceoverSlices.any { s ->
                        playheadUs >= s.timelineStartUs && playheadUs < s.timelineStartUs + s.durationUs
                    }
                    val shouldDuckNow = voiceoverActiveNow && (activeAudioClip?.audioEnhancement?.autoDuckEnabled ?: true)
                    runCatching {
                        secondaryAudioPlayer?.volume = (audioTrackVolume * if (shouldDuckNow) 0.55f else 1f).coerceIn(0f, 1f)
                    }
                    val activeVoClip = project.tracks
                        .filter { it.type == TrackType.VOICEOVER && !it.muted }
                        .flatMap { it.clips }
                        .firstOrNull { c ->
                            val endUs = c.timelineStartUs + StudioCompositionFactory.clipDurationUs(c)
                            playheadUs in c.timelineStartUs..endUs
                        }
                    val voVol = when {
                        activeVoClip?.audioEnhancement?.muted == true -> 0f
                        activeVoClip != null -> {
                            val durUs = StudioCompositionFactory.clipDurationUs(activeVoClip)
                            val localUs = (playheadUs - activeVoClip.timelineStartUs).coerceIn(0L, durUs)
                            MotionCurveEvaluator.evaluateAudioEnvelopeVolumeAt(activeVoClip, localUs, durUs)
                        }
                        project.tracks.any { it.type == TrackType.VOICEOVER && !it.muted } -> 1f
                        else -> 0f
                    }
                    runCatching { voiceoverAudioPlayer?.volume = voVol.coerceIn(0f, 1f) }
                }

                // Dual playback clock: syncs cleanly with ExoPlayer for pure video timelines (surviving
                // brief buffering without getting stuck), or runs smooth 60fps clock for mixed/image timelines.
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
                        if (player.playbackState == Player.STATE_ENDED || playheadUs >= totalUs - 20_000L) {
                            runCatching { player.seekTo(0, 0L) }
                            playheadUs = 0L
                        }
                        if (!player.playWhenReady) {
                            runCatching { player.play() }
                        }
                        while (isPlaying && !playerErrorOccurred) {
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
                            delay(if (previewFrameRateCap <= 30) 33L else 18L)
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
                            delay(if (previewFrameRateCap <= 30) 33L else 18L)
                            val nowMs = System.currentTimeMillis()
                            val deltaUs = ((nowMs - lastTickMs).coerceIn(1L, 120L)) * 1000L
                            lastTickMs = nowMs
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

                fun seekToUs(targetUs: Long, pausePlayback: Boolean = true) {
                    if (pausePlayback) {
                        pausePlaybackForScrub()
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
                            seekToUs(0L)
                        }
                        isPlaying = true
                        if (isVisualTimelinePureVideo && hardwarePlayerActive) {
                            runCatching { player.play() }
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

                // Fixed bottom clearance strictly for the bottom dock — floating tool overlays hover absolutely on top without squishing preview/timeline
                val workspaceBottomClearance = 66.dp

                // Resolve safe non-video File/Uri fallback (NEVER pass .mp4 to Coil AsyncImage -> black card!)
                val leadVisualAsset = remember(project.assets) {
                    project.assets.firstOrNull { it.mediaType != com.kimo.core.model.MediaType.AUDIO }
                }
                val activePreviewAsset = remember(effectiveVisualClip?.assetId, project.assets, leadVisualAsset) {
                    project.assets.firstOrNull { it.id == effectiveVisualClip?.assetId }
                        ?.takeIf { it.mediaType != com.kimo.core.model.MediaType.AUDIO }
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
                val needsLiveBitmapPreview = !isPlaying && activeTool in setOf(
                    StudioToolOption.MOTION,
                    StudioToolOption.LOOKS,
                    StudioToolOption.COLOR,
                    StudioToolOption.TRANSFORM
                )
                val liveClipPreviewBitmap = com.kimo.core.rendering.rememberStudioLivePreviewBitmap(
                    asset = activePreviewAsset,
                    sourceTimeUs = activeSourceTimeUs,
                    fallbackThumbPath = activeThumbPath,
                    enabled = needsLiveBitmapPreview
                )

                val leadPreviewModel: Any? = remember(leadVisualAsset, thumbnailsByAssetId, liveClipPreviewBitmap) {
                    val thumb = leadVisualAsset?.let { thumbnailsByAssetId[it.id]?.firstOrNull() }
                        ?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
                    if (leadVisualAsset?.mediaType == com.kimo.core.model.MediaType.IMAGE) {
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
                        activePreviewAsset?.mediaType == com.kimo.core.model.MediaType.IMAGE -> {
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

                // Distraction-free drag state: hides all surrounding chrome while moving timeline clips or canvas cutouts
                var isTimelineClipDragging by remember(project.id) { mutableStateOf(false) }
                var isCanvasAssetDragging by remember(project.id) { mutableStateOf(false) }
                val isDistractionFreeDrag = isTimelineClipDragging || isCanvasAssetDragging

                // Full-bleed obsidian dark studio root (exact reference matte canvas, zero nested card frames)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF0A0B0E))
                        .padding(innerPadding)
                        .statusBarsPadding()
                ) {
                    // Main Editor Workspace (Minimal Header + Preview Canvas + Flat Transport + Edge-to-Edge Timeline)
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
                            // 1. Minimalist Instagram Edits-style Top Header (auto-hides during distraction-free drag)
                            if (!isDistractionFreeDrag) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(46.dp)
                                    .padding(horizontal = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    StudioIconButton(
                                        icon = AppIcons.Close,
                                        contentDescription = stringResource(R.string.cd_back),
                                        onClick = onBack,
                                        containerColor = Color.Transparent,
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "studio_back_button"
                                    )
                                    Box(modifier = Modifier.weight(1f, fill = false)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable { showProjectDropdown = true }
                                                .padding(horizontal = 6.dp, vertical = 6.dp)
                                                .testTag("studio_rename_title_trigger")
                                        ) {
                                            Text(
                                                text = project.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onBackground,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            Icon(
                                                imageVector = AppIcons.ExpandMore,
                                                contentDescription = "Project menu",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                        androidx.compose.material3.DropdownMenu(
                                            expanded = showProjectDropdown,
                                            onDismissRequest = { showProjectDropdown = false },
                                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            shape = RoundedCornerShape(16.dp)
                                        ) {
                                            androidx.compose.material3.DropdownMenuItem(
                                                text = { Text("Rename project") },
                                                leadingIcon = { Icon(AppIcons.Edit, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                                onClick = {
                                                    showProjectDropdown = false
                                                    renameInput = project.name
                                                    showRenameDialog = true
                                                }
                                            )
                                            androidx.compose.material3.DropdownMenuItem(
                                                text = { Text("Brand Kit") },
                                                leadingIcon = { Icon(EditorIcons.ColorPalette, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                                onClick = {
                                                    showProjectDropdown = false
                                                    showBrandKitDrawer = true
                                                }
                                            )
                                            androidx.compose.material3.DropdownMenuItem(
                                                text = { Text("Edit history") },
                                                leadingIcon = { Icon(AppIcons.History, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                                onClick = {
                                                    showProjectDropdown = false
                                                    showEditHistoryDialog = true
                                                }
                                            )
                                            androidx.compose.material3.DropdownMenuItem(
                                                text = { Text("Cover frame") },
                                                leadingIcon = { Icon(MediaIcons.Gallery, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                                onClick = {
                                                    showProjectDropdown = false
                                                    showCoverOptionsSheet = true
                                                }
                                            )
                                        }
                                    }
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    StudioIconButton(
                                        icon = AppIcons.Search,
                                        contentDescription = "Search timeline",
                                        onClick = {
                                            player?.pause()
                                            showProjectSearchSheet = true
                                        },
                                        containerColor = Color.Transparent,
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "studio_search_button"
                                    )
                                    // Resolution / FPS / Aspect Ratio Popover Trigger (FHD badge)
                                    Box {
                                        val resShortLabel = when (project.targetResolution) {
                                            com.kimo.core.model.ExportResolution.HD_720P -> "HD"
                                            com.kimo.core.model.ExportResolution.FHD_1080P -> "FHD"
                                            com.kimo.core.model.ExportResolution.QHD_2K -> "2K"
                                            com.kimo.core.model.ExportResolution.UHD_4K -> "4K"
                                            com.kimo.core.model.ExportResolution.UHD_8K -> "8K"
                                        }
                                        Surface(
                                            onClick = { showFormatPopover = true },
                                            shape = RoundedCornerShape(8.dp),
                                            color = Color.Transparent,
                                            modifier = Modifier.testTag("studio_format_popover_trigger")
                                        ) {
                                            Text(
                                                text = resShortLabel,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = Color.White,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                                maxLines = 1
                                            )
                                        }

                                        androidx.compose.material3.DropdownMenu(
                                            expanded = showFormatPopover,
                                            onDismissRequest = { showFormatPopover = false },
                                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            shape = RoundedCornerShape(18.dp),
                                            modifier = Modifier.width(284.dp)
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                                verticalArrangement = Arrangement.spacedBy(12.dp)
                                            ) {
                                                // Resolution row
                                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    Text(
                                                        text = "Resolution",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                                    ) {
                                                        listOf(
                                                            com.kimo.core.model.ExportResolution.HD_720P to "HD",
                                                            com.kimo.core.model.ExportResolution.FHD_1080P to "FHD",
                                                            com.kimo.core.model.ExportResolution.QHD_2K to "2K",
                                                            com.kimo.core.model.ExportResolution.UHD_4K to "4K",
                                                            com.kimo.core.model.ExportResolution.UHD_8K to "8K"
                                                        ).filter { (res, _) ->
                                                            res == com.kimo.core.model.ExportResolution.HD_720P ||
                                                                res == com.kimo.core.model.ExportResolution.FHD_1080P ||
                                                                res == project.targetResolution ||
                                                                deviceCodecProfile.supportsResolutionAnyCodec(res)
                                                        }.forEach { (res, badge) ->
                                                            val sel = project.targetResolution == res
                                                            Surface(
                                                                onClick = { onUpdateProjectVideoFormat(res, null) },
                                                                shape = RoundedCornerShape(10.dp),
                                                                color = if (sel) Color.White else MaterialTheme.colorScheme.surfaceVariant,
                                                                modifier = Modifier.weight(1f)
                                                            ) {
                                                                Box(
                                                                    contentAlignment = Alignment.Center,
                                                                    modifier = Modifier.padding(vertical = 8.dp)
                                                                ) {
                                                                    Text(
                                                                        text = badge,
                                                                        style = MaterialTheme.typography.labelMedium,
                                                                        fontWeight = FontWeight.Bold,
                                                                        color = if (sel) Color(0xFF101318) else MaterialTheme.colorScheme.onSurface
                                                                    )
                                                                }
                                                            }
                                                        }
                                                    }
                                                }

                                                // Frame rate row
                                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    Text(
                                                        text = "Frame rate",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        val popoverFps = buildList {
                                                            add(24)
                                                            add(30)
                                                            add(60)
                                                            if (deviceCodecProfile.supports120fps || project.frameRateNumerator >= 120) {
                                                                add(120)
                                                            }
                                                        }
                                                        popoverFps.forEach { fps ->
                                                            val sel = project.frameRateNumerator == fps
                                                            Surface(
                                                                onClick = { onUpdateProjectVideoFormat(null, fps) },
                                                                shape = RoundedCornerShape(10.dp),
                                                                color = if (sel) Color.White else MaterialTheme.colorScheme.surfaceVariant,
                                                                modifier = Modifier.weight(1f)
                                                            ) {
                                                                Box(
                                                                    contentAlignment = Alignment.Center,
                                                                    modifier = Modifier.padding(vertical = 8.dp)
                                                                ) {
                                                                    Text(
                                                                        text = "$fps",
                                                                        style = MaterialTheme.typography.labelMedium,
                                                                        fontWeight = FontWeight.Bold,
                                                                        color = if (sel) Color(0xFF101318) else MaterialTheme.colorScheme.onSurface
                                                                    )
                                                                }
                                                            }
                                                        }
                                                    }
                                                }

                                                // Aspect ratio visual cards
                                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    Text(
                                                        text = "Aspect ratio",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        listOf(
                                                            AspectRatioPreset.PORTRAIT_9_16,
                                                            AspectRatioPreset.PORTRAIT_3_4,
                                                            AspectRatioPreset.SQUARE_1_1,
                                                            AspectRatioPreset.LANDSCAPE_16_9
                                                        ).forEach { ratio ->
                                                            val sel = project.aspectRatio == ratio
                                                            com.kimo.design.components.EditsPreviewTileCard(
                                                                selected = sel,
                                                                onClick = { onUpdateAspect(ratio) },
                                                                cornerRadius = 10.dp,
                                                                hapticsEnabled = hapticsEnabled,
                                                                testTag = "popover_aspect_${ratio.name.lowercase()}",
                                                                modifier = Modifier
                                                                    .weight(1f)
                                                                    .height(50.dp)
                                                            ) {
                                                                Text(
                                                                    text = ratio.label,
                                                                    style = MaterialTheme.typography.labelSmall,
                                                                    fontWeight = FontWeight.SemiBold,
                                                                    color = MaterialTheme.colorScheme.onSurface
                                                                )
                                                            }
                                                        }
                                                    }
                                                    if (onToggleOptimizeForFasterEditing != null) {
                                                        Spacer(modifier = Modifier.height(6.dp))
                                                        StudioSelectableChip(
                                                            label = if (optimizeForFasterEditing) "Proxy Editing (Fast Scrub): ON" else "Proxy Editing (Fast Scrub): OFF",
                                                            selected = optimizeForFasterEditing,
                                                            onClick = { onToggleOptimizeForFasterEditing(!optimizeForFasterEditing) },
                                                            hapticsEnabled = hapticsEnabled,
                                                            testTag = "studio_proxy_scrub_toggle"
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    // Crisp white Next / Export pill matching Instagram Edits
                                    Surface(
                                        onClick = {
                                            player?.pause()
                                            onResetExportState()
                                            showExportDrawer = true
                                        },
                                        shape = CircleShape,
                                        color = Color.White,
                                        modifier = Modifier
                                            .defaultMinSize(minHeight = 36.dp)
                                            .testTag("studio_export_button")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = stringResource(R.string.studio_export),
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF101318),
                                                maxLines = 1
                                            )
                                            Icon(
                                                imageVector = AppIcons.ChevronRight,
                                                contentDescription = null,
                                                tint = Color(0xFF101318),
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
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
                                            imageVector = AppIcons.Warning,
                                            contentDescription = null,
                                            tint = KimoDesign.colors.warning,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = "${missingAssets.size} file(s) need relinking",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = KimoDesign.colors.warning,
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

                            val isTimelineHidden = timelineHeightFraction <= 0.01f
                            val timelineWeight = timelineHeightFraction.coerceIn(0.14f, TIMELINE_MAX_FRACTION)
                            val previewWeight = (1f - timelineWeight).coerceIn(1f - TIMELINE_MAX_FRACTION, 0.86f)

                            // Adaptive Studio Workspace: Side-by-side on wide screens/tablets, weighted vertical split on phones
                            BoxWithConstraints(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                            ) {
                                val isWideWorkspace = maxWidth >= 760.dp
                                val workspaceHeightPx = with(LocalDensity.current) { maxHeight.toPx() }.coerceAtLeast(360f)

                                @Composable
                                fun CanvasPreviewBlock(canvasModifier: Modifier) {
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
                                        onFloatingKeyframe = {
                                            onToggleKeyframeAtPlayhead(playheadUs)
                                        },
                                        onFloatingReplace = {
                                            player?.pause()
                                            showMediaLibraryDrawer = true
                                        },
                                        onFloatingDuplicate = onDuplicateSelectedClip,
                                        onFloatingToggleLock = onToggleTrackLock,
                                        onFloatingMore = {
                                            activeTool = StudioToolOption.TRANSFORM
                                        },
                                        onFloatingEditText = {
                                            activeTool = if (selectedTrackType == TrackType.SUBTITLE) {
                                                null
                                            } else {
                                                StudioToolOption.EDIT_TEXT
                                            }
                                            if (selectedTrackType == TrackType.SUBTITLE) {
                                                player?.pause()
                                                showSubtitlesDrawer = true
                                            }
                                        },
                                        onFloatingStyleText = {
                                            if (selectedTrackType == TrackType.SUBTITLE) {
                                                activeTool = StudioToolOption.SUBTITLES
                                            } else {
                                                activeTool = StudioToolOption.LOOKS
                                            }
                                        },
                                        onFloatingAnimateLayer = {
                                            activeTool = StudioToolOption.MOTION
                                        },
                                        onFloatingPositionLayer = {
                                            activeTool = StudioToolOption.TRANSFORM
                                        },
                                        colorCompareBefore = colorCompareBefore,
                                        isPlaying = isPlaying,
                                        isDoodleDrawMode = activeTool == StudioToolOption.DOODLES,
                                        draftDoodleSpec = if (activeTool == StudioToolOption.DOODLES && doodleDraftStrokes.isNotEmpty()) {
                                            com.kimo.core.model.DoodleLayerSpec(
                                                strokes = doodleDraftStrokes,
                                                animation = doodleAnimation,
                                                animationSpeed = doodleAnimationSpeed,
                                                loopAnimation = doodleLoopAnimation
                                            )
                                        } else null,
                                        activeDraftStroke = if (activeTool == StudioToolOption.DOODLES && doodleActivePoints.size >= 2) {
                                            com.kimo.core.model.DoodleStrokeSpec(
                                                id = "draft_live",
                                                points = doodleActivePoints,
                                                colorHex = doodleColorHex,
                                                strokeWidthNorm = doodleStrokeWidthNorm,
                                                brushStyle = doodleBrushStyle,
                                                opacity = doodleOpacity
                                            )
                                        } else null,
                                        onDoodleDragStart = { nx, ny ->
                                            player?.pause()
                                            doodleActivePoints = listOf(com.kimo.core.model.DoodlePoint(nx, ny))
                                        },
                                        onDoodleDragMove = { nx, ny ->
                                            doodleActivePoints = doodleActivePoints + com.kimo.core.model.DoodlePoint(nx, ny)
                                        },
                                        onDoodleDragEnd = {
                                            val simplified = StudioDoodleEngine.simplifyStroke(doodleActivePoints)
                                            if (simplified.size >= 2) {
                                                doodleDraftStrokes = doodleDraftStrokes + com.kimo.core.model.DoodleStrokeSpec(
                                                    id = "st_${System.nanoTime()}",
                                                    points = simplified,
                                                    colorHex = doodleColorHex,
                                                    strokeWidthNorm = doodleStrokeWidthNorm,
                                                    brushStyle = doodleBrushStyle,
                                                    opacity = doodleOpacity
                                                )
                                            }
                                            doodleActivePoints = emptyList()
                                        },
                                        doodleReplayEpoch = doodleReplayEpoch,
                                        showSafeZoneOverlay = showSafeZoneOverlay,
                                        onAssetDragActiveChanged = { dragging ->
                                            isCanvasAssetDragging = dragging
                                            if (dragging) pausePlaybackForScrub()
                                        },
                                        modifier = canvasModifier
                                    )
                                }

                                @Composable
                                fun TransportStripBlock() {
                                    val transportKfState = selectedClip?.let { clip ->
                                        MotionCurveEvaluator.evaluateKeyframeButtonState(
                                            clip = clip,
                                            playheadUs = playheadUs
                                        )
                                    } ?: com.kimo.core.model.KeyframeButtonState.NO_KEYFRAME
                                    val transportKfCount = selectedClip?.let { clip ->
                                        MotionCurveEvaluator.distinctKeyframeTimesUs(clip).size
                                    } ?: 0
                                    StudioTransportBar(
                                        isPlaying = isPlaying,
                                        canUndo = canUndo,
                                        canRedo = canRedo,
                                        isFullscreenPreview = isFullscreenPreview,
                                        showMoreMenu = showMoreMenu,
                                        hapticsEnabled = hapticsEnabled,
                                        playheadUs = playheadUs,
                                        totalDurationUs = timelineSnapshot.totalDurationUs,
                                        onUndo = onUndo,
                                        onRedo = onRedo,
                                        onPrevClip = {
                                            val clips = timelineSnapshot.orderedVisualClips
                                            val prevIdx = (timelineSnapshot.activeClipIndex - 1).coerceAtLeast(0)
                                            seekToUs(clips.getOrNull(prevIdx)?.timelineStartUs ?: 0L)
                                        },
                                        onTogglePlayPause = { togglePlayPause() },
                                        onNextClip = {
                                            val clips = timelineSnapshot.orderedVisualClips
                                            val nextIdx = (timelineSnapshot.activeClipIndex + 1)
                                                .coerceAtMost(clips.lastIndex.coerceAtLeast(0))
                                            seekToUs(clips.getOrNull(nextIdx)?.timelineStartUs ?: 0L)
                                        },
                                        onToggleFullscreen = {
                                            isFullscreenPreview = !isFullscreenPreview
                                        },
                                        onSetShowMoreMenu = { showMoreMenu = it },
                                        onAddMediaInline = { onOpenBulkUploadInline(selectedTrackId) },
                                        onStackMediaLayer = { onOpenBulkUploadStack(playheadUs) },
                                        onOpenAiAnalyze = {
                                            pausePlaybackForScrub()
                                            showAiAnalyzeDrawer = true
                                        },
                                        onOpenSubtitles = {
                                            pausePlaybackForScrub()
                                            showSubtitlesDrawer = true
                                        },
                                        onOpenFillerRemoval = {
                                            pausePlaybackForScrub()
                                            showFillerRemovalDrawer = true
                                        },
                                        onOpenSoundLibrary = {
                                            pausePlaybackForScrub()
                                            soundReplaceTargetClipId = null
                                            showSoundLibraryDrawer = true
                                        },
                                        onOpenBrandKit = { showBrandKitDrawer = true },
                                        onOpenThumbnailStudio = {
                                            pausePlaybackForScrub()
                                            onOpenThumbnailStudio(playheadUs)
                                        },
                                        onOpenEditHistory = {
                                            pausePlaybackForScrub()
                                            showEditHistoryDialog = true
                                        },
                                        showSafeZoneOverlay = showSafeZoneOverlay,
                                        onToggleSafeZoneOverlay = {
                                            showSafeZoneOverlay = !showSafeZoneOverlay
                                        },
                                        showKeyframeButton = selectedClip != null,
                                        keyframeButtonState = transportKfState,
                                        keyframeCount = transportKfCount,
                                        onToggleKeyframe = {
                                            pausePlaybackForScrub()
                                            if (transportKfState == com.kimo.core.model.KeyframeButtonState.KEYFRAME_AT_CURRENT_TIME) {
                                                onRemoveKeyframesNearPlayhead(playheadUs)
                                            } else {
                                                onToggleKeyframeAtPlayhead(playheadUs)
                                            }
                                        },
                                        onOpenKeyframeCurves = {
                                            pausePlaybackForScrub()
                                            activeTool = StudioToolOption.MOTION
                                        }
                                    )
                                }

                                @Composable
                                fun SelectedClipTimelineToolbar() {
                                    val clip = selectedClip ?: return
                                    val trackType = selectedTrackType ?: return
                                    val kfState = MotionCurveEvaluator.evaluateKeyframeButtonState(
                                        clip = clip,
                                        playheadUs = playheadUs
                                    )
                                    StudioCanvasFloatingToolbar(
                                        trackType = trackType,
                                        isTrackLocked = selectedTrack?.locked == true,
                                        hasKeyframeAtPlayhead = kfState == com.kimo.core.model.KeyframeButtonState.KEYFRAME_AT_CURRENT_TIME,
                                        keyframeButtonState = kfState,
                                        selectedLabel = clip.label.ifBlank { StudioContextualTools.contextBadgeLabel(trackType) },
                                        onDismissSelection = { onSelectClip(null, null) },
                                        hapticsEnabled = hapticsEnabled,
                                        onActionKeyframe = { onToggleKeyframeAtPlayhead(playheadUs) },
                                        onActionReplace = {
                                            player?.pause()
                                            if (trackType.isAudioTrack) {
                                                soundReplaceTargetClipId = clip.id
                                                showSoundLibraryDrawer = true
                                            } else {
                                                showMediaLibraryDrawer = true
                                            }
                                        },
                                        onActionDuplicate = onDuplicateSelectedClip,
                                        onActionToggleLock = {
                                            selectedTrackId?.let(onToggleTrackLock)
                                        },
                                        onActionDelete = {
                                            if (trackType.isAudioTrack) {
                                                showDeleteClipConfirm = true
                                            } else {
                                                selectedTrackId?.let { tid ->
                                                    activeTool = null
                                                    onDeleteClipById(tid, clip.id)
                                                }
                                            }
                                        },
                                        onActionMore = {
                                            activeTool = if (trackType.isAudioTrack) StudioToolOption.AUDIO else StudioToolOption.TRANSFORM
                                        },
                                        onActionEditText = {
                                            if (trackType == TrackType.SUBTITLE) {
                                                activeTool = null
                                                player?.pause()
                                                showSubtitlesDrawer = true
                                            } else {
                                                activeTool = StudioToolOption.EDIT_TEXT
                                            }
                                        },
                                        onActionStyleText = {
                                            activeTool = if (trackType == TrackType.SUBTITLE) {
                                                StudioToolOption.SUBTITLES
                                            } else {
                                                StudioToolOption.LOOKS
                                            }
                                        },
                                        onActionAnimateLayer = { activeTool = StudioToolOption.MOTION },
                                        onActionPositionLayer = { activeTool = StudioToolOption.TRANSFORM },
                                        onActionAudioVolume = { activeTool = StudioToolOption.AUDIO },
                                        onActionAudioFade = { activeTool = StudioToolOption.AUDIO },
                                        onActionAudioDenoise = {
                                            player?.pause()
                                            audioDrawerInitialTab = AudioStudioTab.DENOISE
                                            showAudioVoiceoverDrawer = true
                                        },
                                        onActionAudioSpeed = { activeTool = StudioToolOption.AUDIO },
                                        onActionBringForward = { onShiftClipLayerOrder(true) },
                                        onActionSendBack = { onShiftClipLayerOrder(false) },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }

                                @Composable
                                fun TimelineBlock(timelineModifier: Modifier) {
                                    StudioTimelineSection(
                                        project = project,
                                        playheadUs = playheadUs,
                                        totalDurationUs = timelineSnapshot.totalDurationUs,
                                        selectedTrackId = selectedTrackId,
                                        selectedClipId = selectedClipId,
                                        timelineZoom = timelineZoom,
                                        thumbnailsByAssetId = thumbnailsByAssetId,
                                        isPlaying = isPlaying,
                                        waveformsByKey = if (showTimelineWaveforms) waveformsByKey else emptyMap(),
                                        coverPreviewModel = coverPreviewModel,
                                        onOpenCoverOptions = {
                                            player?.pause()
                                            showCoverOptionsSheet = true
                                        },
                                        onOpenTransitionForClip = { trackId, clipId ->
                                            player?.pause()
                                            activeTool = null
                                            onSelectClip(trackId, clipId)
                                            showTransitionsDrawer = true
                                        },
                                        hapticsEnabled = hapticsEnabled,
                                        onZoomChange = onTimelineZoomChange,
                                        onSeekToUs = { targetUs ->
                                            seekToUs(targetUs, pausePlayback = true)
                                        },
                                        onPauseForScrub = {
                                            pausePlaybackForScrub()
                                        },
                                        onClipDragActiveChanged = { dragging ->
                                            isTimelineClipDragging = dragging
                                            if (dragging) pausePlaybackForScrub()
                                        },
                                        onSelectClip = { trackId, clipId, seekTargetUs ->
                                            onSelectClip(trackId, clipId)
                                            if (seekTargetUs != null) {
                                                seekToUs(seekTargetUs, pausePlayback = true)
                                            }
                                        },
                                        onClearSelection = {
                                            onSelectClip(null, null)
                                        },
                                        selectionActionBar = {
                                            SelectedClipTimelineToolbar()
                                        },
                                        splitPulseNonce = splitPulseNonce,
                                        splitCutUs = lastSplitCutUs,
                                        onMoveClipAcrossTracks = { srcTrackId, clipId, dstTrackId, newStartUs, createStack ->
                                            onMoveClipAcrossTracks(srcTrackId, clipId, dstTrackId, newStartUs, createStack, playheadUs)
                                        },
                                        onReorderClipInTrack = onReorderClipInTrack,
                                        onTrimClipStart = { trackId, clipId, deltaUs ->
                                            pausePlaybackForScrub()
                                            onTrimClipStart(trackId, clipId, deltaUs, playheadUs)
                                        },
                                        onTrimClipEnd = { trackId, clipId, deltaUs ->
                                            pausePlaybackForScrub()
                                            onTrimClipEnd(trackId, clipId, deltaUs, playheadUs)
                                        },
                                        onAddKeyframeAtPlayhead = { prop, value, easing ->
                                            onAddKeyframeAtPlayhead(playheadUs, prop, value, easing)
                                        },
                                        onRemoveKeyframesNearPlayhead = {
                                            onRemoveKeyframesNearPlayhead(playheadUs)
                                        },
                                        onToggleKeyframeAtPlayhead = {
                                            onToggleKeyframeAtPlayhead(playheadUs)
                                        },
                                        onToggleTrackVisibility = onToggleTrackVisibility,
                                        onToggleTrackMute = onToggleTrackMute,
                                        onToggleTrackLock = onToggleTrackLock,
                                        onAddInlineMediaToTrack = { trackId ->
                                            pausePlaybackForScrub()
                                            onOpenBulkUploadInline(trackId)
                                        },
                                        onStackMediaOnNewLayer = {
                                            pausePlaybackForScrub()
                                            onOpenBulkUploadStack(playheadUs)
                                        },
                                        onAddTextClick = {
                                            addTextInput = ""
                                            showAddTextDialog = true
                                        },
                                        onOpenAudioDrawer = {
                                            pausePlaybackForScrub()
                                            showAudioVoiceoverDrawer = true
                                        },
                                        modifier = timelineModifier
                                    )
                                }

                                if (isWideWorkspace) {
                                    // Tablet / Large foldable layout with automatic distraction-free drag focus
                                    Column(
                                        modifier = Modifier.fillMaxSize(),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        if (!isTimelineClipDragging) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .weight(if (isTimelineHidden || isCanvasAssetDragging) 1f else previewWeight),
                                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                                            ) {
                                                CanvasPreviewBlock(
                                                    canvasModifier = Modifier
                                                        .weight(1.3f)
                                                        .fillMaxSize()
                                                )
                                                if (!isCanvasAssetDragging) {
                                                    StudioSurfaceCard(
                                                        modifier = Modifier
                                                            .weight(0.7f)
                                                            .fillMaxSize()
                                                    ) {
                                                        Text(
                                                            text = selectedClip?.label?.ifBlank { "Selected Clip" } ?: "Studio Inspector",
                                                            style = MaterialTheme.typography.titleSmall,
                                                            color = MaterialTheme.colorScheme.onSurface,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Spacer(modifier = Modifier.height(6.dp))
                                                        Text(
                                                            text = selectedTrackType?.let {
                                                                "Track: ${StudioContextualTools.contextBadgeLabel(it)} • ${project.tracks.count { t -> t.clips.isNotEmpty() }} active layers"
                                                            } ?: "${project.assets.size} media files • Tap a clip to select, hold to drag ↑↓←→.",
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        if (!isDistractionFreeDrag) {
                                            StudioTimelineResizeHandle(
                                                workspaceHeightPx = workspaceHeightPx,
                                                currentFraction = timelineHeightFraction,
                                                hapticsEnabled = hapticsEnabled,
                                                onFractionChange = { next ->
                                                    hasUserResizedTimeline = true
                                                    timelineHeightFraction = next
                                                },
                                                onCommitFraction = { committed ->
                                                    hasUserResizedTimeline = true
                                                    timelineHeightFraction = committed
                                                    onTimelineHeightFractionChange(committed)
                                                }
                                            )
                                            TransportStripBlock()
                                        }
                                        if (!isTimelineHidden && !isCanvasAssetDragging) {
                                            TimelineBlock(
                                                timelineModifier = Modifier
                                                    .fillMaxWidth()
                                                    .weight(if (isTimelineClipDragging) 1f else timelineWeight)
                                            )
                                        }
                                    }
                                } else {
                                    // Phone portrait layout with distraction-free drag focus (only draggable tracks or canvas remain)
                                    Column(
                                        modifier = Modifier.fillMaxSize(),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        if (!isTimelineClipDragging) {
                                            CanvasPreviewBlock(
                                                canvasModifier = Modifier
                                                    .fillMaxWidth()
                                                    .weight(if (isTimelineHidden || isCanvasAssetDragging) 1f else previewWeight)
                                                    .padding(horizontal = if (isCanvasAssetDragging) 2.dp else 10.dp)
                                                    .heightIn(min = 112.dp)
                                            )
                                        }

                                        if (!isDistractionFreeDrag) {
                                            StudioTimelineResizeHandle(
                                                workspaceHeightPx = workspaceHeightPx,
                                                currentFraction = timelineHeightFraction,
                                                hapticsEnabled = hapticsEnabled,
                                                onFractionChange = { next ->
                                                    hasUserResizedTimeline = true
                                                    timelineHeightFraction = next
                                                },
                                                onCommitFraction = { committed ->
                                                    hasUserResizedTimeline = true
                                                    timelineHeightFraction = committed
                                                    onTimelineHeightFractionChange(committed)
                                                }
                                            )

                                            TransportStripBlock()
                                        }

                                        if (!isTimelineHidden && !isCanvasAssetDragging) {
                                            TimelineBlock(
                                                timelineModifier = Modifier
                                                    .fillMaxWidth()
                                                    .weight(if (isTimelineClipDragging) 1f else timelineWeight)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 5. Floating Tool Panel Anchored Directly ON TOP of the Bottom Bar (auto-hides during distraction-free drag)
                    val activeFloatingTool = activeTool
                    StudioFloatingToolOverlay(
                        visible = activeFloatingTool != null && !isDistractionFreeDrag,
                        title = activeFloatingTool?.label.orEmpty(),
                        subtitle = selectedClip?.let {
                            "${StudioContextualTools.contextBadgeLabel(selectedTrackType)} • ${it.label.take(24)}"
                        } ?: "Project Settings",
                        icon = activeFloatingTool?.icon ?: EditorIcons.Layers,
                        hapticsEnabled = hapticsEnabled,
                        onDismiss = { activeTool = null },
                        testTag = "studio_floating_panel_${activeFloatingTool?.name?.lowercase() ?: "none"}",
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .zIndex(60f)
                            .navigationBarsPadding()
                            .padding(bottom = 66.dp)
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
                                    val localUs = (playheadUs - clip.timelineStartUs).coerceAtLeast(0L)
                                    val t = MotionCurveEvaluator.evaluateTransformAt(clip, localUs)
                                    var latestT by remember(clip.id) { mutableStateOf(t) }
                                    LaunchedEffect(t) { latestT = t }
                                    var sliderUndoPushed by remember(clip.id) { mutableStateOf(false) }
                                    fun commitSliderEdit(next: TransformSpec, finished: Boolean) {
                                        latestT = next
                                        if (!sliderUndoPushed) {
                                            onBeginTransformEdit()
                                            sliderUndoPushed = true
                                        }
                                        onUpdateSelectedTransform(next, finished)
                                        if (finished) {
                                            sliderUndoPushed = false
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Scale (${(latestT.scaleX * 100).roundToInt()}%)",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        if (kotlin.math.abs(latestT.scaleX - 1f) > 0.01f) {
                                            Text(
                                                text = "Reset",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier
                                                    .clickable { onResetTransformProperty("scale") }
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    StudioSlider(
                                        label = "",
                                        valueText = "",
                                        value = latestT.scaleX.coerceIn(0.25f, 3.0f),
                                        onValueChange = { s ->
                                            commitSliderEdit(latestT.copy(scaleX = s, scaleY = s), false)
                                        },
                                        onValueChangeFinished = {
                                            commitSliderEdit(latestT, true)
                                        },
                                        onReset = { onResetTransformProperty("scale") },
                                        valueRange = 0.25f..3.0f,
                                        compact = true,
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "transform_scale_slider"
                                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Rotation (${latestT.rotationDegrees.roundToInt()}°)",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        if (kotlin.math.abs(latestT.rotationDegrees) > 0.5f) {
                                            Text(
                                                text = "Reset",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier
                                                    .clickable { onResetTransformProperty("rotation") }
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    StudioTactileRotaryDial(
                                        value = latestT.rotationDegrees.coerceIn(-180f, 180f),
                                        valueRange = -180f..180f,
                                        step = 1f,
                                        majorEverySteps = 15,
                                        valueFormatter = { "${it.roundToInt()}°" },
                                        accentColor = MaterialTheme.colorScheme.secondary,
                                        hapticsEnabled = hapticsEnabled,
                                        onValueChange = { deg ->
                                            commitSliderEdit(latestT.copy(rotationDegrees = deg), false)
                                        },
                                        onValueChangeFinished = {
                                            commitSliderEdit(latestT, true)
                                        },
                                        testTag = "transform_rotation_slider"
                                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Opacity (${(latestT.opacity * 100).roundToInt()}%)",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        if (latestT.opacity < 0.99f) {
                                            Text(
                                                text = "Reset",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier
                                                    .clickable { onResetTransformProperty("opacity") }
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    StudioSlider(
                                        label = "",
                                        valueText = "",
                                        value = latestT.opacity.coerceIn(0f, 1f),
                                        onValueChange = { op ->
                                            commitSliderEdit(latestT.copy(opacity = op), false)
                                        },
                                        onValueChangeFinished = {
                                            commitSliderEdit(latestT, true)
                                        },
                                        onReset = { onResetTransformProperty("opacity") },
                                        valueRange = 0f..1.0f,
                                        compact = true,
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "transform_opacity_slider"
                                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Crop Inset (${(((latestT.cropLeft + latestT.cropTop) / 2f) * 100f).roundToInt()}%)",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        if (latestT.cropLeft > 0.005f || latestT.cropTop > 0.005f || latestT.cropRight > 0.005f || latestT.cropBottom > 0.005f) {
                                            Text(
                                                text = "Reset",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier
                                                    .clickable { onResetTransformProperty("crop") }
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    StudioSlider(
                                        label = "",
                                        valueText = "",
                                        value = latestT.cropLeft.coerceIn(0f, 0.4f),
                                        onValueChange = { c ->
                                            commitSliderEdit(
                                                latestT.copy(cropLeft = c, cropRight = c, cropTop = c, cropBottom = c),
                                                false
                                            )
                                        },
                                        onValueChangeFinished = {
                                            commitSliderEdit(latestT, true)
                                        },
                                        onReset = { onResetTransformProperty("crop") },
                                        valueRange = 0f..0.4f,
                                        compact = true,
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "transform_crop_slider"
                                    )

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        StudioBorderlessButton(
                                            text = "Flip H",
                                            leadingIcon = EditorIcons.Flip,
                                            selected = latestT.flipHorizontal,
                                            onClick = {
                                                onBeginTransformEdit()
                                                onUpdateSelectedTransform(latestT.copy(flipHorizontal = !latestT.flipHorizontal), true)
                                            },
                                            hapticsEnabled = hapticsEnabled,
                                            testTag = "transform_flip_h"
                                        )
                                        StudioBorderlessButton(
                                            text = "Reset Position",
                                            leadingIcon = EditorIcons.FocusCenter,
                                            onClick = { onResetTransformProperty("position") },
                                            hapticsEnabled = hapticsEnabled,
                                            testTag = "transform_reset_position"
                                        )
                                        StudioBorderlessButton(
                                            text = "Reset All",
                                            leadingIcon = AppIcons.Reset,
                                            onClick = onResetSelectedTransform,
                                            hapticsEnabled = hapticsEnabled,
                                            testTag = "studio_action_reset_transform"
                                        )
                                        if (clip.effects.any { it.enabled }) {
                                            StudioBorderlessButton(
                                                text = "Clear Filters",
                                                leadingIcon = EditorIcons.EffectsOff,
                                                onClick = onResetClipEffects,
                                                hapticsEnabled = hapticsEnabled,
                                                testTag = "transform_clear_filters"
                                            )
                                        }
                                            StudioBorderlessButton(
                                                text = stringResource(R.string.studio_delete),
                                                leadingIcon = AppIcons.Delete,
                                                tint = KimoDesign.colors.destructive,
                                                onClick = { showDeleteClipConfirm = true },
                                                hapticsEnabled = hapticsEnabled,
                                                testTag = "transform_delete_clip"
                                            )
                                        }
                                        val isImageAsset = assetMap[clip.assetId]?.mediaType == MediaType.IMAGE ||
                                            selectedTrackType == TrackType.IMAGE ||
                                            selectedTrackType == TrackType.STICKER ||
                                            selectedTrackType == TrackType.GRAPHIC
                                        if (isImageAsset) {
                                            Spacer(modifier = Modifier.height(10.dp))
                                            StudioImageAssetPanel(
                                                clip = clip,
                                                hapticsEnabled = hapticsEnabled,
                                                onUpdateDurationUs = onUpdateSelectedImageDurationUs,
                                                onUpdateImageStyle = onUpdateSelectedImageStyle,
                                                onApplyKenBurns = onApplyKenBurnsPreset,
                                                onAddStickerGraphic = { specId -> onAddStickerGraphic(specId, playheadUs) },
                                                onOpenAssetsPicker = {
                                                    player?.pause()
                                                    activeTool = null
                                                    showAssetsPickerDrawer = true
                                                }
                                            )
                                        }
                                    }
                                }

                            StudioToolOption.EDIT_TEXT -> {
                                val isTextSelected = selectedTrackType == TrackType.TEXT && selectedClip != null
                                if (isTextSelected) {
                                    StudioTextStylePanel(
                                        clip = selectedClip,
                                        hapticsEnabled = hapticsEnabled,
                                        onUpdateLabel = onUpdateSelectedClipLabel,
                                        onUpdateStyle = onUpdateSelectedClipTextStyle,
                                        onAddNewText = {
                                            addTextInput = ""
                                            showAddTextDialog = true
                                        }
                                    )
                                } else {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        StudioPrimaryPillButton(
                                            text = stringResource(R.string.studio_add_text),
                                            leadingIcon = EditorIcons.Text,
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
                                        leadingIcon = AppIcons.Sparkle,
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
                                    onApplyMotionRecipe = onApplyMotionRecipe,
                                    onUpdateMotionRecipeParams = onUpdateMotionRecipeParams,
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
                                    onSeekToUs = { targetUs ->
                                        player?.pause()
                                        seekToUs(targetUs)
                                    },
                                    onToggleKeyframeAtPlayhead = { onToggleKeyframeAtPlayhead(playheadUs) },
                                    onCopyKeyframesAtPlayhead = { onCopyKeyframesAtPlayhead(playheadUs) },
                                    onPasteKeyframesAtPlayhead = { onPasteKeyframesAtPlayhead(playheadUs) },
                                    onDeleteKeyframeById = onDeleteKeyframeById,
                                    onResetKeyframeProperty = onResetKeyframeProperty,
                                    onUpdateClipTransitions = onUpdateSelectedClipTransitions,
                                    copiedKeyframesCount = copiedKeyframesCount,
                                    animateLiveTiles = !isPlaying,
                                    onPreviewMotionClip = { clipStartUs ->
                                        seekToUs(clipStartUs)
                                        if (!isPlaying) {
                                            isPlaying = true
                                            if (isVisualTimelinePureVideo && hardwarePlayerActive) {
                                                runCatching { player.play() }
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
                                        leadingIcon = EditorIcons.Split,
                                        selected = true,
                                        enabled = timelineSnapshot.totalDurationUs > 0L,
                                        onClick = {
                                            player?.pause()
                                            if (onSplitAtPlayhead(playheadUs)) {
                                                lastSplitCutUs = playheadUs
                                                splitPulseNonce++
                                            }
                                        },
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "studio_action_split"
                                    )
                                    StudioBorderlessButton(
                                        text = stringResource(R.string.studio_duplicate),
                                        leadingIcon = AppIcons.Copy,
                                        enabled = selectedClip != null,
                                        onClick = onDuplicateSelectedClip,
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "studio_action_duplicate"
                                    )
                                    StudioBorderlessButton(
                                        text = "Freeze",
                                        leadingIcon = MediaIcons.Image,
                                        enabled = timelineSnapshot.totalDurationUs > 0L,
                                        onClick = {
                                            player?.pause()
                                            onInsertFreezeFrameAtPlayhead(playheadUs)
                                        },
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "studio_action_freeze_frame"
                                    )
                                    if (project.tracks.any { it.type == TrackType.VIDEO && it.clips.isNotEmpty() }) {
                                        StudioBorderlessButton(
                                            text = "Extract Audio",
                                            leadingIcon = AudioIcons.MusicNote,
                                            onClick = {
                                                player?.pause()
                                                onExtractAudioFromVideo()
                                            },
                                            hapticsEnabled = hapticsEnabled,
                                            testTag = "studio_action_extract_audio"
                                        )
                                    }
                                    StudioBorderlessButton(
                                        text = "Smart Cuts",
                                        leadingIcon = AppIcons.Sparkle,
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
                                        leadingIcon = AppIcons.ChevronLeft,
                                        onClick = {
                                            player?.pause()
                                            seekToUs(timelineViewModel.stepFrames(-1))
                                        },
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "studio_step_back_button"
                                    )
                                    StudioBorderlessButton(
                                        text = "+1 Frame",
                                        leadingIcon = AppIcons.ChevronRight,
                                        onClick = {
                                            player?.pause()
                                            seekToUs(timelineViewModel.stepFrames(1))
                                        },
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "studio_step_forward_button"
                                    )
                                    StudioBorderlessButton(
                                        text = "Nudge -0.5s",
                                        leadingIcon = EditorIcons.Rewind,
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
                                        leadingIcon = EditorIcons.FastForward,
                                        enabled = selectedClip != null && selectedTrackId != null,
                                        onClick = {
                                            val clip = selectedClip ?: return@StudioBorderlessButton
                                            val trackId = selectedTrackId ?: return@StudioBorderlessButton
                                            onMoveClip(trackId, clip.id, clip.timelineStartUs + 500_000L, playheadUs)
                                        },
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "studio_action_nudge_forward"
                                    )
                                    StudioBorderlessButton(
                                        text = "Slip -0.25s",
                                        leadingIcon = EditorIcons.Rewind,
                                        enabled = selectedClip != null,
                                        onClick = { onSlipSelectedClipSourceWindow(-250_000L) },
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "studio_action_slip_back"
                                    )
                                    StudioBorderlessButton(
                                        text = "Slip +0.25s",
                                        leadingIcon = EditorIcons.FastForward,
                                        enabled = selectedClip != null,
                                        onClick = { onSlipSelectedClipSourceWindow(250_000L) },
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "studio_action_slip_forward"
                                    )
                                    StudioBorderlessButton(
                                        text = "Mirror H",
                                        leadingIcon = EditorIcons.Flip,
                                        selected = selectedClip?.transform?.flipHorizontal == true,
                                        enabled = effectiveVisualClip != null,
                                        onClick = { onToggleSelectedClipMirror(true) },
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "studio_action_mirror_h"
                                    )
                                    StudioBorderlessButton(
                                        text = "Mirror V",
                                        leadingIcon = EditorIcons.Flip,
                                        selected = selectedClip?.transform?.flipVertical == true,
                                        enabled = effectiveVisualClip != null,
                                        onClick = { onToggleSelectedClipMirror(false) },
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "studio_action_mirror_v"
                                    )
                                    StudioBorderlessButton(
                                        text = "Detect Beats",
                                        leadingIcon = AudioIcons.Waveform,
                                        enabled = selectedClip != null || timelineSnapshot.totalDurationUs > 0L,
                                        onClick = { onDetectBeatsForSelectedClip(0.55f) },
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "studio_action_detect_beats"
                                    )
                                    StudioBorderlessButton(
                                        text = "Split Beat",
                                        leadingIcon = EditorIcons.Split,
                                        enabled = timelineSnapshot.totalDurationUs > 0L,
                                        onClick = {
                                            player?.pause()
                                            onSplitClipAtNextBeat(playheadUs)
                                        },
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "studio_action_split_next_beat"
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

                                    // Visual Speed Ramp Curve Card with friendly 1-tap presets + Smooth Frame Blend
                                    Spacer(modifier = Modifier.height(10.dp))
                                    val rampPresets = remember {
                                        listOf(
                                            "Normal" to emptyList(),
                                            "Hero Slow-Mo" to listOf(
                                                com.kimo.core.model.SpeedRampPoint(0f, 2.4f),
                                                com.kimo.core.model.SpeedRampPoint(0.32f, 0.4f),
                                                com.kimo.core.model.SpeedRampPoint(0.68f, 0.4f),
                                                com.kimo.core.model.SpeedRampPoint(1f, 2.2f)
                                            ),
                                            "Fast Flash" to listOf(
                                                com.kimo.core.model.SpeedRampPoint(0f, 1.0f),
                                                com.kimo.core.model.SpeedRampPoint(0.5f, 3.5f),
                                                com.kimo.core.model.SpeedRampPoint(1f, 1.0f)
                                            ),
                                            "Beat Drop" to listOf(
                                                com.kimo.core.model.SpeedRampPoint(0f, 0.5f),
                                                com.kimo.core.model.SpeedRampPoint(0.45f, 3.0f),
                                                com.kimo.core.model.SpeedRampPoint(0.72f, 0.45f),
                                                com.kimo.core.model.SpeedRampPoint(1f, 1.4f)
                                            ),
                                            "Jump Cut" to listOf(
                                                com.kimo.core.model.SpeedRampPoint(0f, 3.6f),
                                                com.kimo.core.model.SpeedRampPoint(0.4f, 0.5f),
                                                com.kimo.core.model.SpeedRampPoint(0.6f, 0.5f),
                                                com.kimo.core.model.SpeedRampPoint(1f, 3.6f)
                                            )
                                        )
                                    }
                                    val activeRampName = selectedClip.speedRampPresetName ?: "Normal"
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("studio_speed_ramp_card")
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "Speed Curve",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            StudioSelectableChip(
                                                label = if (selectedClip.speedRampOpticalBlend) "Smooth Blend: ON" else "Smooth Blend: OFF",
                                                selected = selectedClip.speedRampOpticalBlend,
                                                onClick = {
                                                    onUpdateSelectedClipSpeedRamp(
                                                        selectedClip.speedRampPresetName,
                                                        selectedClip.speedRampPoints,
                                                        !selectedClip.speedRampOpticalBlend
                                                    )
                                                },
                                                hapticsEnabled = hapticsEnabled,
                                                testTag = "studio_speed_ramp_blend_toggle"
                                            )
                                        }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            rampPresets.forEachIndexed { idx, (label, pts) ->
                                                StudioSelectableChip(
                                                    label = label,
                                                    selected = activeRampName == label,
                                                    onClick = {
                                                        onUpdateSelectedClipSpeedRamp(
                                                            if (pts.isEmpty()) null else label,
                                                            pts,
                                                            selectedClip.speedRampOpticalBlend
                                                        )
                                                    },
                                                    hapticsEnabled = hapticsEnabled,
                                                    testTag = "studio_speed_ramp_preset_$idx"
                                                )
                                            }
                                        }
                                        val drawPoints = selectedClip.speedRampPoints.ifEmpty {
                                            listOf(
                                                com.kimo.core.model.SpeedRampPoint(0f, selectedClip.speed),
                                                com.kimo.core.model.SpeedRampPoint(1f, selectedClip.speed)
                                            )
                                        }
                                        val curveTint = MaterialTheme.colorScheme.primary
                                        androidx.compose.foundation.Canvas(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(54.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(Color(0xFF14171F))
                                                .padding(horizontal = 10.dp, vertical = 8.dp)
                                        ) {
                                            val midY = size.height * (1f - (1f - 0.25f) / 3.75f)
                                            drawLine(
                                                color = Color.White.copy(alpha = 0.16f),
                                                start = androidx.compose.ui.geometry.Offset(0f, midY),
                                                end = androidx.compose.ui.geometry.Offset(size.width, midY),
                                                strokeWidth = 1.dp.toPx()
                                            )
                                            val path = androidx.compose.ui.graphics.Path()
                                            drawPoints.forEachIndexed { i, pt ->
                                                val x = pt.positionFraction.coerceIn(0f, 1f) * size.width
                                                val normY = ((pt.speedMultiplier - 0.25f) / 3.75f).coerceIn(0f, 1f)
                                                val y = size.height * (1f - normY)
                                                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                                            }
                                            drawPath(
                                                path = path,
                                                color = curveTint,
                                                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.2.dp.toPx())
                                            )
                                            drawPoints.forEach { pt ->
                                                val x = pt.positionFraction.coerceIn(0f, 1f) * size.width
                                                val normY = ((pt.speedMultiplier - 0.25f) / 3.75f).coerceIn(0f, 1f)
                                                val y = size.height * (1f - normY)
                                                drawCircle(color = Color.White, radius = 4.dp.toPx(), center = androidx.compose.ui.geometry.Offset(x, y))
                                            }
                                        }
                                    }
                                }
                            }

                            StudioToolOption.COLOR -> {
                                val clip = effectiveVisualClip
                                if (clip == null) {
                                    Text(
                                        text = "Add or select a video/image clip to adjust color grading.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    StudioColorGradingPanel(
                                        colorGrade = clip.colorGrade,
                                        customPresets = project.customColorPresets,
                                        compareBefore = colorCompareBefore,
                                        hapticsEnabled = hapticsEnabled,
                                        previewModel = selectedClipPreviewModel,
                                        onCompareBeforeChange = { colorCompareBefore = it },
                                        onBeginEdit = onBeginTransformEdit,
                                        onUpdateColorGrade = onUpdateColorGrade,
                                        onApplyToAllClips = onApplyColorGradeToAllClips,
                                        onResetColorGrade = onResetColorGrade,
                                        onSaveCustomPreset = onSaveCustomColorPreset,
                                        onImportCubeLut = onImportCubeLut
                                    )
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
                                    showEffectsSection = true,
                                    animateLiveTiles = !isPlaying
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
                                        val fontLabel = BrandKitRepository.displayNameForFont(project.brandKit.fontKey)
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
                                    leadingIcon = AudioIcons.Waveform,
                                    leadingIconTint = KimoDesign.colors.trackAudio,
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
                                        text = "Denoise & Mixer",
                                        leadingIcon = AudioIcons.Waveform,
                                        selected = true,
                                        onClick = {
                                            player?.pause()
                                            activeTool = null
                                            audioDrawerInitialTab = AudioStudioTab.DENOISE
                                            showAudioVoiceoverDrawer = true
                                        },
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "audio_open_mixer_voiceover_button"
                                    )
                                    StudioBorderlessButton(
                                        text = "Record Voiceover",
                                        leadingIcon = AudioIcons.Voiceover,
                                        onClick = {
                                            player?.pause()
                                            activeTool = null
                                            showVoiceoverRecordBar = true
                                        },
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "audio_open_record_voiceover_button"
                                    )
                                    StudioBorderlessButton(
                                        text = if (project.subtitles.isEmpty()) {
                                            stringResource(R.string.studio_subtitles_generate)
                                        } else {
                                            "Subtitles (${project.subtitles.size})"
                                        },
                                        leadingIcon = EditorIcons.Subtitles,
                                        selected = project.subtitles.isNotEmpty(),
                                        onClick = {
                                            player?.pause()
                                            activeTool = null
                                            showSubtitlesDrawer = true
                                        },
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "audio_open_subtitles_button"
                                    )
                                    StudioBorderlessButton(
                                        text = "Remove Fillers",
                                        leadingIcon = EditorIcons.Effects,
                                        onClick = {
                                            player?.pause()
                                            activeTool = null
                                            showFillerRemovalDrawer = true
                                        },
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "audio_open_filler_removal_button"
                                    )
                                    StudioBorderlessButton(
                                        text = "Sound & SFX",
                                        leadingIcon = AudioIcons.MusicNote,
                                        onClick = {
                                            player?.pause()
                                            activeTool = null
                                            soundReplaceTargetClipId = null
                                            showSoundLibraryDrawer = true
                                        },
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "audio_open_sound_library_button"
                                    )
                                    if (project.tracks.any { it.type == TrackType.VIDEO && it.clips.isNotEmpty() }) {
                                        StudioBorderlessButton(
                                            text = "Extract Audio",
                                            leadingIcon = AudioIcons.Waveform,
                                            selected = selectedTrackType == TrackType.VIDEO,
                                            onClick = {
                                                player?.pause()
                                                onExtractAudioFromVideo()
                                            },
                                            hapticsEnabled = hapticsEnabled,
                                            testTag = "audio_extract_from_video_button"
                                        )
                                    }
                                    val isLinkedNow = selectedClip != null &&
                                        ((!selectedClip.audioDetached && selectedClip.linkedAudioClipId != null) ||
                                            selectedClip.sourceVideoClipId != null)
                                    if (selectedClip != null &&
                                        (selectedTrackType == TrackType.VIDEO || selectedTrackType == TrackType.AUDIO)
                                    ) {
                                        StudioBorderlessButton(
                                            text = if (isLinkedNow) "Unlink Audio" else "Link Audio",
                                            leadingIcon = if (isLinkedNow) AppIcons.LinkOff else AppIcons.Link,
                                            selected = isLinkedNow,
                                            onClick = onRelinkOrDetachAudio,
                                            hapticsEnabled = hapticsEnabled,
                                            testTag = "audio_toggle_link_button"
                                        )
                                    }
                                    StudioBorderlessButton(
                                        text = "Detect Beats",
                                        leadingIcon = AudioIcons.Waveform,
                                        selected = selectedClip?.beatMarkersUs?.isNotEmpty() == true,
                                        onClick = { onDetectBeatsForSelectedClip(0.55f) },
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "audio_detect_beats_button"
                                    )
                                    StudioBorderlessButton(
                                        text = "Split Beat",
                                        leadingIcon = EditorIcons.Split,
                                        onClick = {
                                            player?.pause()
                                            onSplitClipAtNextBeat(playheadUs)
                                        },
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "audio_split_beat_button"
                                    )
                                }
                                if (selectedClip != null &&
                                    (selectedTrackType?.isAudioTrack == true || selectedTrackType == TrackType.VIDEO)
                                ) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    val bars = waveformsByKey[selectedClip.waveformCacheKey].orEmpty()
                                    StudioAudioCustomPanel(
                                        clip = selectedClip,
                                        playheadUs = playheadUs,
                                        waveformBars = bars,
                                        hapticsEnabled = hapticsEnabled,
                                        onBeginEdit = onBeginTransformEdit,
                                        onUpdateAudioSpec = onUpdateAudioEnhancement,
                                        onUpdateSpeed = onUpdateSelectedClipSpeed,
                                        onAddVolumeKeyframeAtPlayhead = { vol ->
                                            onAddKeyframeAtPlayhead(
                                                playheadUs,
                                                KeyframeProperty.VOLUME,
                                                vol,
                                                EasingSpec()
                                            )
                                        },
                                        onTrimStartDeltaMs = { deltaMs ->
                                            selectedTrackId?.let { tid ->
                                                onTrimClipStart(tid, selectedClip.id, deltaMs * 1000L, playheadUs)
                                            }
                                        },
                                        onTrimEndDeltaMs = { deltaMs ->
                                            selectedTrackId?.let { tid ->
                                                onTrimClipEnd(tid, selectedClip.id, deltaMs * 1000L, playheadUs)
                                            }
                                        },
                                        onSplitAtPlayhead = {
                                            if (onSplitAtPlayhead(playheadUs)) {
                                                lastSplitCutUs = playheadUs
                                                splitPulseNonce++
                                            }
                                        },
                                        onReplaceAudio = {
                                            player?.pause()
                                            soundReplaceTargetClipId = selectedClip.id
                                            showSoundLibraryDrawer = true
                                        },
                                        onResetAudioFx = {
                                            onBeginTransformEdit()
                                            onUpdateAudioEnhancement(AudioEnhancementSpec())
                                            onUpdateSelectedClipSpeed(1.0f)
                                        }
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
                                            val previewObj: Any? = when {
                                                asset == null || asset.mediaType == com.kimo.core.model.MediaType.AUDIO -> null
                                                asset.mediaType == com.kimo.core.model.MediaType.IMAGE -> {
                                                    asset.localPath?.let { File(it) }?.takeIf { it.exists() }
                                                        ?: thumbnailsByAssetId[asset.id]?.firstOrNull()?.let { File(it) }?.takeIf { it.exists() }
                                                        ?: asset.uri.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
                                                }
                                                else -> {
                                                    // Video layer: use extracted JPEG thumbnail (never pass .mp4 to Coil)
                                                    thumbnailsByAssetId[asset.id]?.firstOrNull()?.let { File(it) }?.takeIf { it.exists() }
                                                }
                                            }
                                            Surface(
                                                onClick = {
                                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                                    onSelectClip(track.id, clip.id)
                                                    seekToUs(clip.timelineStartUs)
                                                },
                                                shape = RoundedCornerShape(12.dp),
                                                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                                border = BorderStroke(
                                                    width = if (isSelectedLayer) 2.dp else 1.dp,
                                                    color = if (isSelectedLayer) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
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
                                                                imageVector = when {
                                                                    track.type == TrackType.TEXT -> EditorIcons.Text
                                                                    track.type == TrackType.SUBTITLE -> EditorIcons.Subtitles
                                                                    track.type.isAudioTrack -> AudioIcons.Waveform
                                                                    asset?.mediaType == com.kimo.core.model.MediaType.IMAGE -> MediaIcons.Image
                                                                    else -> MediaIcons.VideoCamera
                                                                },
                                                                contentDescription = clip.label,
                                                                tint = MaterialTheme.colorScheme.primary,
                                                                modifier = Modifier.size(22.dp)
                                                            )
                                                        }
                                                    }
                                                    Column(modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)) {
                                                        Text(
                                                            text = clip.label.ifBlank { track.name },
                                                            style = MaterialTheme.typography.labelSmall,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = if (isSelectedLayer) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Text(
                                                            text = track.name,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                                        leadingIcon = EditorIcons.Layers,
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
                                        leadingIcon = MediaIcons.Gallery,
                                        onClick = {
                                            activeTool = null
                                            onOpenBulkUploadInline(selectedTrackId)
                                        },
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "layers_import_media_button"
                                    )
                                    StudioBorderlessButton(
                                        text = stringResource(R.string.studio_add_text),
                                        leadingIcon = EditorIcons.Text,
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
                                            color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerLowest,
                                            border = BorderStroke(
                                                width = if (selected) 1.8.dp else 1.dp,
                                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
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
                                                                if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
                                                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                                                            )
                                                    )
                                                }
                                                Text(
                                                    text = preset.label,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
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
                                        text = "Caption Style",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        if (!shrutiModelInstalled) {
                                            StudioBorderlessButton(
                                                text = "Models",
                                                leadingIcon = MediaIcons.Download,
                                                selected = true,
                                                onClick = onOpenAsrModelDownload,
                                                hapticsEnabled = hapticsEnabled,
                                                testTag = "quick_subtitles_download_model"
                                            )
                                        }
                                        StudioBorderlessButton(
                                            text = "Captions",
                                            leadingIcon = EditorIcons.Subtitles,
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
                                Spacer(modifier = Modifier.height(10.dp))
                                StudioCaptionQuickStylePanel(
                                    style = project.subtitleStyle,
                                    hapticsEnabled = hapticsEnabled,
                                    onUpdateStyle = onUpdateSubtitleStyle,
                                    onOpenFullCaptionsDrawer = {
                                        player?.pause()
                                        activeTool = null
                                        showSubtitlesDrawer = true
                                    }
                                )
                            }

                            StudioToolOption.DOODLES -> {
                                StudioDoodlePanel(
                                    strokeCount = doodleDraftStrokes.size,
                                    colorHex = doodleColorHex,
                                    strokeWidthNorm = doodleStrokeWidthNorm,
                                    brushStyle = doodleBrushStyle,
                                    opacity = doodleOpacity,
                                    animation = doodleAnimation,
                                    animationSpeed = doodleAnimationSpeed,
                                    loopAnimation = doodleLoopAnimation,
                                    hapticsEnabled = hapticsEnabled,
                                    onColorChange = { doodleColorHex = it },
                                    onStrokeWidthChange = { doodleStrokeWidthNorm = it },
                                    onBrushStyleChange = { doodleBrushStyle = it },
                                    onOpacityChange = { doodleOpacity = it },
                                    onAnimationChange = {
                                        doodleAnimation = it
                                        doodleReplayEpoch++
                                    },
                                    onAnimationSpeedChange = { doodleAnimationSpeed = it },
                                    onLoopChange = { doodleLoopAnimation = it },
                                    onInsertStamp = { stamp ->
                                        val offsetStep = (doodleDraftStrokes.size % 5) * 0.045f - 0.09f
                                        val stampPts = StudioDoodleEngine.generateStampPoints(
                                            stamp = stamp,
                                            centerX = (0.5f + offsetStep).coerceIn(0.24f, 0.76f),
                                            centerY = (0.48f + offsetStep * 0.6f).coerceIn(0.24f, 0.76f),
                                            radius = 0.18f
                                        )
                                        doodleDraftStrokes = doodleDraftStrokes + com.kimo.core.model.DoodleStrokeSpec(
                                            id = "stamp_${stamp.name}_${System.nanoTime()}",
                                            points = stampPts,
                                            colorHex = doodleColorHex,
                                            strokeWidthNorm = doodleStrokeWidthNorm,
                                            brushStyle = doodleBrushStyle,
                                            opacity = doodleOpacity
                                        )
                                        doodleReplayEpoch++
                                    },
                                    onReplayPreview = { doodleReplayEpoch++ },
                                    onUndoStroke = {
                                        if (doodleDraftStrokes.isNotEmpty()) {
                                            doodleDraftStrokes = doodleDraftStrokes.dropLast(1)
                                        }
                                    },
                                    onClearAll = {
                                        doodleDraftStrokes = emptyList()
                                        doodleActivePoints = emptyList()
                                    },
                                    onCommitDoodle = {
                                        if (doodleDraftStrokes.isNotEmpty()) {
                                            onSaveDoodleClip(
                                                com.kimo.core.model.DoodleLayerSpec(
                                                    strokes = doodleDraftStrokes,
                                                    animation = doodleAnimation,
                                                    animationSpeed = doodleAnimationSpeed,
                                                    loopAnimation = doodleLoopAnimation
                                                ),
                                                playheadUs,
                                                doodleEditClipId
                                            )
                                            doodleDraftStrokes = emptyList()
                                            doodleActivePoints = emptyList()
                                            doodleEditClipId = null
                                            activeTool = null
                                        }
                                    }
                                )
                            }

                            StudioToolOption.LINKS -> {
                                StudioLinksPanel(
                                    links = project.links,
                                    hapticsEnabled = hapticsEnabled,
                                    onSaveLink = onSaveProjectLink,
                                    onTogglePin = onToggleProjectLinkPin,
                                    onRemoveLink = onRemoveProjectLink
                                )
                            }

                            StudioToolOption.CUTOUTS -> {
                                StudioCutoutsPanel(
                                    clip = effectiveVisualClip,
                                    hapticsEnabled = hapticsEnabled,
                                    onUpdateCutout = onUpdateClipCutout
                                )
                            }

                            StudioToolOption.RESTYLE -> {
                                StudioRestylePanel(
                                    clip = effectiveVisualClip,
                                    previewModel = selectedClipPreviewModel,
                                    hapticsEnabled = hapticsEnabled,
                                    onUpdateRestyle = onUpdateClipRestyle
                                )
                            }

                            StudioToolOption.FRAMES -> {
                                StudioFramesAndSplitPanel(
                                    activeFrame = project.activeFrame,
                                    splitCollage = project.splitCollage,
                                    projectCreatedAtMs = project.createdAt,
                                    playheadUs = playheadUs,
                                    previewModel = selectedClipPreviewModel,
                                    hapticsEnabled = hapticsEnabled,
                                    onUpdateFrame = onUpdateProjectFrame,
                                    onUpdateSplitCollage = onUpdateProjectSplitCollage
                                )
                            }

                            else -> Unit
                        }
                    }

                    // 6. Pinned Context-Aware Bottom Tab Bar (hides cleanly during voiceover recording OR distraction-free drag!)
                    if (!showVoiceoverRecordBar && !isDistractionFreeDrag) {
                        val modifiedTools = remember(
                            effectiveVisualClip,
                            activeAudioSpec,
                            project.appliedPresetId,
                            project.links,
                            project.subtitles,
                            project.tracks,
                            project.aspectRatio,
                            project.activeFrame,
                            project.splitCollage
                        ) {
                            buildSet {
                                val grade = effectiveVisualClip?.colorGrade
                                if (grade != null && grade.enabled && (
                                        grade.exposure != 0f || grade.brightness != 0f || grade.contrast != 0f ||
                                            grade.saturation != 0f || grade.temperature != 0f || grade.tint != 0f ||
                                            grade.highlights != 0f || grade.shadows != 0f || grade.whites != 0f ||
                                            grade.blacks != 0f || grade.vibrance != 0f || grade.sharpness > 0f ||
                                            grade.vignette > 0f || grade.fade > 0f
                                        )
                                ) {
                                    add(StudioToolOption.COLOR)
                                }
                                if ((grade != null && grade.enabled && (grade.presetId != null || !grade.lutPath.isNullOrBlank())) ||
                                    !project.appliedPresetId.isNullOrBlank()
                                ) {
                                    add(StudioToolOption.LOOKS)
                                }
                                if (effectiveVisualClip?.cutout?.enabled == true) {
                                    add(StudioToolOption.CUTOUTS)
                                }
                                if (!effectiveVisualClip?.restylePresetId.isNullOrBlank()) {
                                    add(StudioToolOption.RESTYLE)
                                }
                                if (activeAudioSpec.noiseCleanEnabled ||
                                    activeAudioSpec.muted ||
                                    kotlin.math.abs(activeAudioSpec.volume - 1.0f) > 0.02f ||
                                    kotlin.math.abs(activeAudioSpec.pan) > 0.02f ||
                                    kotlin.math.abs(activeAudioSpec.eqLowDb) > 0.1f ||
                                    kotlin.math.abs(activeAudioSpec.eqMidDb) > 0.1f ||
                                    kotlin.math.abs(activeAudioSpec.eqHighDb) > 0.1f ||
                                    activeAudioSpec.reverbWetMix > 0.01f
                                ) {
                                    add(StudioToolOption.AUDIO)
                                }
                                if (effectiveVisualClip != null && effectiveVisualClip.transform != com.kimo.core.model.TransformSpec()) {
                                    add(StudioToolOption.TRANSFORM)
                                }
                                if (effectiveVisualClip != null && (
                                        effectiveVisualClip.keyframes.isNotEmpty() ||
                                            !effectiveVisualClip.motionRecipeId.isNullOrBlank() ||
                                            kotlin.math.abs(effectiveVisualClip.speed - 1.0f) > 0.02f
                                        )
                                ) {
                                    add(StudioToolOption.MOTION)
                                }
                                if (project.links.isNotEmpty()) add(StudioToolOption.LINKS)
                                if (project.subtitles.isNotEmpty()) add(StudioToolOption.SUBTITLES)
                                if (project.tracks.any { t -> t.clips.any { it.doodleSpec?.strokes?.isNotEmpty() == true } }) {
                                    add(StudioToolOption.DOODLES)
                                }
                                if (project.aspectRatio != com.kimo.core.model.AspectRatioPreset.PORTRAIT_9_16) {
                                    add(StudioToolOption.FORMAT)
                                }
                                if (project.activeFrame?.isActive == true || project.splitCollage != null) {
                                    add(StudioToolOption.FRAMES)
                                }
                            }
                        }
                        StudioContextualBottomBar(
                            tools = contextualTools,
                            activeTool = activeTool,
                            selectedTrackType = selectedTrackType,
                            forceGlobalTools = forceGlobalTools,
                            hapticsEnabled = hapticsEnabled,
                            modifiedTools = modifiedTools,
                            onToggleGlobalTools = {
                                forceGlobalTools = !forceGlobalTools
                                activeTool = null
                            },
                            onSelectTool = { tool ->
                                when (tool) {
                                    StudioToolOption.ADD_MEDIA -> {
                                        player?.pause()
                                        activeTool = null
                                        showMediaLibraryDrawer = true
                                    }
                                    StudioToolOption.MUSIC -> {
                                        player?.pause()
                                        activeTool = null
                                        showMusicLibraryDrawer = true
                                    }
                                    StudioToolOption.SFX -> {
                                        player?.pause()
                                        activeTool = null
                                        soundReplaceTargetClipId = null
                                        showSoundLibraryDrawer = true
                                    }
                                    StudioToolOption.STICKERS -> {
                                        player?.pause()
                                        activeTool = null
                                        showAssetsPickerDrawer = true
                                    }
                                    StudioToolOption.TRANSITIONS -> {
                                        player?.pause()
                                        activeTool = null
                                        showTransitionsDrawer = true
                                    }
                                    StudioToolOption.EXTRACT_AUDIO -> {
                                        player?.pause()
                                        activeTool = null
                                        onExtractAudioFromVideo()
                                    }
                                    StudioToolOption.VOICEOVER -> {
                                        player?.pause()
                                        activeTool = null
                                        showVoiceoverRecordBar = true
                                    }
                                    StudioToolOption.DELETE -> {
                                        activeTool = null
                                        if (selectedClip != null) {
                                            showDeleteClipConfirm = true
                                        }
                                    }
                                    StudioToolOption.DOODLES -> {
                                        player?.pause()
                                        if (activeTool == StudioToolOption.DOODLES) {
                                            activeTool = null
                                            doodleDraftStrokes = emptyList()
                                            doodleActivePoints = emptyList()
                                            doodleEditClipId = null
                                        } else {
                                            val existingDoodle = selectedClip?.doodleSpec
                                            if (existingDoodle != null && existingDoodle.strokes.isNotEmpty()) {
                                                doodleEditClipId = selectedClip.id
                                                doodleDraftStrokes = existingDoodle.strokes
                                                doodleAnimation = existingDoodle.animation
                                                doodleAnimationSpeed = existingDoodle.animationSpeed
                                                doodleLoopAnimation = existingDoodle.loopAnimation
                                            } else {
                                                doodleEditClipId = null
                                                doodleDraftStrokes = emptyList()
                                            }
                                            doodleActivePoints = emptyList()
                                            activeTool = StudioToolOption.DOODLES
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
                    }

                    // 6b. Slim Translucent Bottom Voiceover Recording Bar (keeps preview video unobstructed!)
                    StudioVoiceoverRecordBar(
                        visible = showVoiceoverRecordBar,
                        recordingState = voiceoverRecordingState,
                        audioSpec = activeAudioSpec,
                        teleprompterVisible = showEditorTeleprompter,
                        monitorVideoWhileRecording = monitorVideoWhileRecording,
                        hapticsEnabled = hapticsEnabled,
                        onToggleTeleprompter = { showEditorTeleprompter = !showEditorTeleprompter },
                        onToggleMonitorVideo = { monitorVideoWhileRecording = !monitorVideoWhileRecording },
                        onStartRecording = onStartVoiceoverRecord,
                        onPauseRecording = onPauseVoiceoverRecord,
                        onResumeRecording = onResumeVoiceoverRecord,
                        onStopRecording = onStopVoiceoverRecord,
                        onTogglePreview = onToggleVoiceoverRecordPreview,
                        onDiscardRecording = onDiscardVoiceoverRecord,
                        onSaveToTimeline = { autoDuck, spec ->
                            onSaveVoiceoverRecordingToTimeline(playheadUs, autoDuck, spec)
                            showVoiceoverRecordBar = false
                            showEditorTeleprompter = false
                        },
                        onOpenFullAudioMixer = {
                            showVoiceoverRecordBar = false
                            audioDrawerInitialTab = AudioStudioTab.DENOISE
                            showAudioVoiceoverDrawer = true
                        },
                        onDismiss = {
                            showVoiceoverRecordBar = false
                            showEditorTeleprompter = false
                        },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .widthIn(max = 820.dp)
                    )

                    // 6c. Floating Draggable Teleprompter Overlay for Edit Mode Voiceover Narration
                    val editorTeleprompterSeed = remember(project.notes, project.subtitles) {
                        project.notes.ifBlank {
                            project.subtitles.sortedBy { it.startUs }.joinToString("\n") { it.originalText }
                        }
                    }
                    StudioEditorTeleprompterOverlay(
                        visible = showEditorTeleprompter,
                        initialScript = editorTeleprompterSeed,
                        isRecording = isLiveVoiceRecording,
                        hapticsEnabled = hapticsEnabled,
                        onDismiss = { showEditorTeleprompter = false },
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 64.dp)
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
                            forceGlobalTools = false
                            pendingOpenTool = StudioToolOption.EDIT_TEXT
                            onAddTextOverlay(addTextInput, playheadUs)
                            showAddTextDialog = false
                            activeTool = StudioToolOption.EDIT_TEXT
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

                if (showEditHistoryDialog) {
                    StudioEditHistoryDialog(
                        entries = editHistoryEntries,
                        hapticsEnabled = hapticsEnabled,
                        onJumpToIndex = { index ->
                            onRestoreHistoryEntry(index)
                            showEditHistoryDialog = false
                        },
                        onDismiss = { showEditHistoryDialog = false },
                        checkpoints = projectCheckpoints,
                        onSaveCheckpoint = onSaveProjectCheckpoint,
                        onRestoreCheckpoint = { checkpointId ->
                            onRestoreProjectCheckpoint(checkpointId)
                            showEditHistoryDialog = false
                        },
                        onForkCheckpoint = { checkpointId ->
                            onForkProjectCheckpoint(checkpointId)
                            showEditHistoryDialog = false
                        },
                        onDeleteCheckpoint = onDeleteProjectCheckpoint
                    )
                }

                pendingRecoveryDraft?.let { draft ->
                    if (draft.projectId == project.id) {
                        StudioRecoveryDraftDialog(
                            draft = draft,
                            hapticsEnabled = hapticsEnabled,
                            onRestoreDraft = onRestoreRecoveryDraft,
                            onDiscardDraft = onDiscardRecoveryDraft
                        )
                    }
                }

                if (showExportDrawer) {
                    StudioExportDrawer(
                        project = project,
                        exportState = exportState,
                        deviceCapabilities = deviceCodecProfile,
                        subtitleDisplayMode = subtitleDisplayMode,
                        leadPreviewModel = leadPreviewModel,
                        hapticsEnabled = hapticsEnabled,
                        missingAssetIds = missingAssetIds,
                        onPersistExportSettings = onPersistExportSettings,
                        onSaveExportCopyToUri = onSaveExportCopyToUri,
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
                        onOpenVisionModelDownload = {
                            showAiAnalyzeDrawer = false
                            onOpenVisionModelDownload()
                        },
                        onDismiss = { showAiAnalyzeDrawer = false }
                    )
                }

                if (showCoverOptionsSheet) {
                    val allFilmstripThumbs = remember(project.tracks, thumbnailsByAssetId) {
                        project.tracks
                            .filter { it.type == TrackType.VIDEO }
                            .flatMap { it.clips }
                            .flatMap { clip -> thumbnailsByAssetId[clip.assetId].orEmpty() }
                    }
                    StudioCoverStudioDrawer(
                        coverPreviewModel = coverPreviewModel,
                        aspectRatio = project.aspectRatio,
                        totalDurationUs = timelineSnapshot.totalDurationUs,
                        currentPlayheadUs = playheadUs,
                        initialCoverTitle = project.coverTitle,
                        initialCoverStyleId = project.coverStyleId,
                        initialAccentColorHex = project.coverAccentColorHex,
                        initialCoverFrameUs = project.coverFrameUs,
                        filmstripThumbPaths = allFilmstripThumbs,
                        hapticsEnabled = hapticsEnabled,
                        onCaptureFrameAtUs = { targetUs ->
                            onCaptureCoverAtPlayhead(targetUs)
                        },
                        onPickGalleryPhoto = {
                            showCoverOptionsSheet = false
                            runCatching {
                                coverPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                        },
                        onOpenCoverDesigner = {
                            showCoverOptionsSheet = false
                            onOpenThumbnailStudio(playheadUs)
                        },
                        onSaveCoverMeta = onSaveCoverMeta,
                        onDismiss = { showCoverOptionsSheet = false }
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
                        selectedAsrModelName = selectedAsrModelName,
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
                        captionConfig = captionConfig,
                        onCaptionConfigChange = onCaptionConfigChange,
                        onDismiss = { showSubtitlesDrawer = false }
                    )
                }

                if (showFillerRemovalDrawer) {
                    StudioFillerRemovalDrawer(
                        uiState = fillerRemovalUiState,
                        hapticsEnabled = hapticsEnabled,
                        onAnalyzeFillers = onAnalyzeFillers,
                        onToggleCandidateAccepted = onToggleFillerCandidateAccepted,
                        onSetAllCandidatesAccepted = onSetAllFillerCandidatesAccepted,
                        onPreviewCandidateUs = { targetUs ->
                            player?.pause()
                            seekToUs(targetUs)
                        },
                        onTogglePreserveIndependentAudio = onTogglePreserveMusicAndVoiceoverForFillers,
                        onApplyAcceptedCuts = onApplyAcceptedFillerCuts,
                        onUndoAllFillerCuts = onUndoAllFillerCuts,
                        onDismiss = { showFillerRemovalDrawer = false }
                    )
                }

                if (showSoundLibraryDrawer) {
                    val replaceClip = soundReplaceTargetClipId?.let { targetId ->
                        project.tracks.flatMap { it.clips }.firstOrNull { it.id == targetId }
                    }
                    StudioSoundLibraryDrawer(
                        playheadUs = playheadUs,
                        replaceTargetLabel = replaceClip?.label,
                        hapticsEnabled = hapticsEnabled,
                        onAddSoundToTimeline = { item, _ ->
                            onAddSoundLibraryItem(item, playheadUs, soundReplaceTargetClipId)
                            soundReplaceTargetClipId = null
                            showSoundLibraryDrawer = false
                        },
                        onDismiss = {
                            soundReplaceTargetClipId = null
                            showSoundLibraryDrawer = false
                        }
                    )
                }

                if (showMusicLibraryDrawer) {
                    StudioMusicLibraryDrawer(
                        hapticsEnabled = hapticsEnabled,
                        onAddMusicToTimeline = { item, _ ->
                            onAddSoundLibraryItem(item, playheadUs, null)
                            showMusicLibraryDrawer = false
                        },
                        onDismiss = { showMusicLibraryDrawer = false }
                    )
                }

                if (showTransitionsDrawer) {
                    val transitionClip = selectedClip
                        ?: project.tracks.firstOrNull { it.type == TrackType.VIDEO }?.clips?.getOrNull(1)
                        ?: project.tracks.firstOrNull { it.type == TrackType.VIDEO }?.clips?.firstOrNull()
                    val previewModelForTransition = transitionClip?.let { tc ->
                        thumbnailsByAssetId[tc.assetId]?.firstOrNull()?.let { File(it) }?.takeIf { it.exists() }
                            ?: assetMap[tc.assetId]?.localPath?.let { File(it) }?.takeIf { it.exists() }
                    }
                    StudioTransitionsDrawer(
                        currentTransition = transitionClip?.inTransition ?: com.kimo.core.model.ClipTransitionSpec(),
                        targetClipLabel = transitionClip?.label,
                        liveBitmap = null,
                        previewModel = previewModelForTransition,
                        hapticsEnabled = hapticsEnabled,
                        onSelectTransition = { typeId, durationMs ->
                            val outSpec = transitionClip?.outTransition ?: com.kimo.core.model.ClipTransitionSpec()
                            onUpdateSelectedClipTransitions(
                                com.kimo.core.model.ClipTransitionSpec(type = typeId, durationMs = durationMs),
                                outSpec
                            )
                        },
                        onApplyToAllCuts = onApplyTransitionToAllCuts,
                        onDismiss = { showTransitionsDrawer = false }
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
                        recordingState = voiceoverRecordingState,
                        initialTab = audioDrawerInitialTab,
                        monitorVideoWhileRecording = monitorVideoWhileRecording,
                        onMonitorVideoWhileRecordingChange = { monitorVideoWhileRecording = it },
                        hapticsEnabled = hapticsEnabled,
                        onUpdateAudioSpec = { spec ->
                            noiseCleanEnabled = spec.noiseCleanEnabled
                            noisePreset = spec.preset
                            onUpdateAudioEnhancement(spec)
                        },
                        onCaptureNoiseProfile = onCaptureNoiseProfile,
                        onResetDenoise = onResetAudioDenoise,
                        onOpenAiModels = {
                            showAudioVoiceoverDrawer = false
                            onOpenAiModels()
                        },
                        onToggleAbCompareBypass = { bypass ->
                            timelineViewModel.setAudioCompareBypass(bypass)
                        },
                        onToggleTrackMute = onToggleTrackMute,
                        onUpdateTrackVolume = onUpdateTrackVolume,
                        onStartRecording = onStartVoiceoverRecord,
                        onPauseRecording = onPauseVoiceoverRecord,
                        onResumeRecording = onResumeVoiceoverRecord,
                        onStopRecording = onStopVoiceoverRecord,
                        onToggleRecordPreview = onToggleVoiceoverRecordPreview,
                        onDiscardRecording = onDiscardVoiceoverRecord,
                        onSaveRecordingToTimeline = { autoDuck, spec ->
                            onSaveVoiceoverRecordingToTimeline(playheadUs, autoDuck, spec)
                        },
                        onGenerateVoiceover = { script, lang, rate, pitch, autoDuck, voiceProfile ->
                            onGenerateVoiceover(script, lang, rate, pitch, playheadUs, autoDuck, voiceProfile)
                        },
                        onDismiss = { showAudioVoiceoverDrawer = false }
                    )
                }

                if (showMediaLibraryDrawer) {
                    val effectiveLibraryState = if (mediaLibraryState.assets.isNotEmpty() || mediaLibraryState.isImporting) {
                        mediaLibraryState
                    } else {
                        com.kimo.features.MediaLibraryState(assets = project.assets, isImporting = false)
                    }
                    StudioMediaLibraryDrawer(
                        project = project,
                        mediaLibraryState = effectiveLibraryState,
                        selectedMediaState = selectedMediaState,
                        previewSelectionState = previewSelectionState,
                        selectedTimelineClip = selectedClip,
                        thumbnailsByAssetId = thumbnailsByAssetId,
                        hapticsEnabled = hapticsEnabled,
                        onImportUrisToLibrary = onImportUrisToLibrary,
                        onToggleSelectAsset = onToggleMediaAssetSelection,
                        onSelectAll = onSelectAllMediaAssets,
                        onClearSelection = onClearMediaAssetSelection,
                        onPreviewAsset = onPreviewLibraryAsset,
                        onAddSelectedToTimeline = onAddSelectedLibraryAssetsToTimeline,
                        onReplaceSelectedClip = onReplaceSelectedClipWithLibraryAsset,
                        onRemoveAssets = onRemoveLibraryAssets,
                        onAddStickerGraphic = { specId -> onAddStickerGraphic(specId, playheadUs) },
                        onOpenAssetsPicker = { showAssetsPickerDrawer = true },
                        onOpenDoodleStudio = {
                            doodleEditClipId = null
                            doodleDraftStrokes = emptyList()
                            doodleActivePoints = emptyList()
                            activeTool = StudioToolOption.DOODLES
                        },
                        onDismiss = {
                            onPreviewLibraryAsset(null)
                            showMediaLibraryDrawer = false
                        }
                    )
                }

                if (showAssetsPickerDrawer) {
                    com.kimo.features.studio.assets.AssetsStickerPickerDrawer(
                        hapticsEnabled = hapticsEnabled,
                        onInsertAsset = { assetItem, customization ->
                            onAddStudioAsset(assetItem, customization, playheadUs)
                        },
                        onDismiss = { showAssetsPickerDrawer = false }
                    )
                }

                if (showProjectSearchSheet) {
                    StudioProjectSearchSheet(
                        project = project,
                        hapticsEnabled = hapticsEnabled,
                        onJumpToMatch = { timestampUs, trackId, clipId ->
                            player?.pause()
                            seekToUs(timestampUs)
                            if (trackId != null && clipId != null) {
                                onSelectClip(trackId, clipId)
                            }
                        },
                        onDismiss = { showProjectSearchSheet = false }
                    )
                }
            }
        }
    }
}



private data class PreviewPlaybackSlice(
    val clipId: String,
    val assetId: String,
    val mediaType: MediaType,
    val timelineStartUs: Long,
    val durationUs: Long,
    val mediaItem: MediaItem
)


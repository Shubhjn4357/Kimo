package com.kimo.features.studio

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import com.kimo.design.components.LocalStudioBorderless
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.kimo.R
import com.kimo.core.assets.StudioAssetItem
import com.kimo.core.assets.AssetStyleCustomization
import com.kimo.core.model.AspectRatioPreset
import com.kimo.core.model.AudioEnhancementSpec
import com.kimo.core.model.CanvasBackgroundMode
import com.kimo.core.model.CanvasBackgroundSpec
import com.kimo.core.model.ChromaKeySpec
import com.kimo.core.model.ClipBlendMode
import com.kimo.core.model.ClipCutoutSpec
import com.kimo.core.model.ClipTransitionSpec
import com.kimo.core.model.ColorGradeSpec
import com.kimo.core.model.DepthRevealAnimation
import com.kimo.core.model.HslColorBand
import com.kimo.core.model.VideoMaskSpec
import com.kimo.core.model.DoodleAnimationType
import com.kimo.core.model.DoodleBrushStyle
import com.kimo.core.model.DoodleLayerSpec
import com.kimo.core.model.DoodlePoint
import com.kimo.core.model.DoodleStrokeSpec
import com.kimo.core.model.EasingSpec
import com.kimo.core.model.EditorProject
import com.kimo.core.model.ImageMaskShape
import com.kimo.core.model.KenBurnsPreset
import com.kimo.core.model.KeyframeProperty
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import com.kimo.core.model.NoiseCleanPreset
import com.kimo.core.model.ProjectLinkSpec
import com.kimo.core.model.ScreenDemoSpec
import com.kimo.core.model.SpeedRampPoint
import com.kimo.core.model.SubtitleCue
import com.kimo.core.model.SubtitleStyleSpec
import com.kimo.core.model.TextOverlayStyleSpec
import com.kimo.core.model.EditorClip
import com.kimo.core.model.TrackType
import com.kimo.core.model.TransformSpec
import com.kimo.core.motion.MotionCurveEvaluator
import com.kimo.core.motion.MotionPresetId
import com.kimo.core.motion.VisualEffectPresetId
import com.kimo.core.storage.BrandKitRepository
import com.kimo.core.subtitles.SubtitleTemplatePreset
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.AudioIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.core.ui.icons.MediaIcons
import com.kimo.design.components.EditsCustomActionPill
import com.kimo.design.components.EditsCustomPrimaryCta
import com.kimo.design.components.EditsCustomSectionContainer
import com.kimo.design.components.EditsCustomSlider
import com.kimo.design.components.EditsUnderlineTabRow
import com.kimo.design.components.StudioTactileRotaryDial
import com.kimo.design.tokens.KimoDesign
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoSpacing
import com.kimo.feature.camera.domain.model.CameraFrameCustomization
import com.kimo.feature.camera.domain.model.MultiPanelState
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
internal fun StudioMediaRequiredGate(
    hapticsEnabled: Boolean,
    onUploadMediaClick: () -> Unit,
    onBack: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(KimoSpacing.lg),
        contentAlignment = Alignment.Center
    ) {
        EditsCustomSectionContainer(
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
                EditsCustomPrimaryCta(
                    text = "Upload Media Files",
                    leadingIcon = MediaIcons.Gallery,
                    onClick = onUploadMediaClick,
                    hapticsEnabled = hapticsEnabled,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "studio_gate_upload_button"
                )
                EditsCustomActionPill(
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
}

@Composable
internal fun StudioFloatingToolPanelBody(
    activeFloatingTool: StudioToolOption?,
    project: EditorProject,
    selectedTrackId: String?,
    selectedClipId: String?,
    selectedClip: EditorClip?,
    effectiveVisualClip: EditorClip?,
    selectedTrackType: TrackType?,
    assetMap: Map<String, MediaAsset>,
    thumbnailsByAssetId: Map<String, List<String>>,
    waveformsByKey: Map<String, List<Float>>,
    selectedClipPreviewModel: Any?,
    playheadUs: Long,
    totalDurationUs: Long,
    isPlaying: Boolean,
    activeSubtitleCue: SubtitleCue?,
    activeAudioSpec: AudioEnhancementSpec,
    noiseCleanEnabled: Boolean,
    noisePreset: NoiseCleanPreset,
    colorCompareBefore: Boolean,
    notesDraft: String,
    shrutiModelInstalled: Boolean,
    copiedKeyframesCount: Int,
    hapticsEnabled: Boolean,
    simpleStudioMode: Boolean = false,
    savedCameraLooks: List<com.kimo.core.model.CustomColorPreset> = emptyList(),
    doodleDraftStrokes: List<DoodleStrokeSpec>,
    doodleColorHex: Long,
    doodleStrokeWidthNorm: Float,
    doodleBrushStyle: DoodleBrushStyle,
    doodleOpacity: Float,
    doodleAnimation: DoodleAnimationType,
    doodleAnimationSpeed: Float,
    doodleLoopAnimation: Boolean,
    doodleEditClipId: String?,
    cutoutBrushIsAdd: Boolean = true,
    cutoutBrushRadiusNorm: Float = 0.065f,
    onCutoutBrushIsAddChange: (Boolean) -> Unit = {},
    onCutoutBrushRadiusChange: (Float) -> Unit = {},
    onPausePlayback: () -> Unit,
    onSeekToUs: (Long) -> Unit,
    onStartPreviewClipPlayback: (Long) -> Unit,
    onDismissTool: () -> Unit,
    onSelectClip: (String?, String?) -> Unit,
    onBeginTransformEdit: () -> Unit,
    onUpdateSelectedTransform: (TransformSpec, Boolean) -> Unit,
    onResetSelectedTransform: () -> Unit,
    onResetTransformProperty: (String) -> Unit,
    onResetClipEffects: () -> Unit,
    onRequestDeleteClip: () -> Unit,
    onUpdateSelectedImageDurationUs: (Long) -> Unit,
    onUpdateSelectedImageStyle: (ImageMaskShape, Float, Long, Long?, Long?) -> Unit,
    onApplyKenBurnsPreset: (KenBurnsPreset) -> Unit,
    onAddStickerGraphic: (String, Long) -> Unit,
    onOpenAssetsPicker: () -> Unit,
    onUpdateSelectedClipLabel: (String) -> Unit,
    onUpdateSelectedClipTextStyle: (TextOverlayStyleSpec) -> Unit,
    onOpenAddTextDialog: () -> Unit,
    onOpenAiAnalyzeDrawer: () -> Unit,
    onApplyMotionPreset: (MotionPresetId) -> Unit,
    onApplyMotionRecipe: (String?) -> Unit,
    onUpdateMotionRecipeParams: (Float, Float) -> Unit,
    onPreviewMotionRecipeParams: (Float, Float) -> Unit,
    onAddKeyframeAtPlayhead: (Long, KeyframeProperty, Float, EasingSpec) -> Unit,
    onRemoveKeyframesNearPlayhead: (Long) -> Unit,
    onUpdateSelectedClipEasing: (EasingSpec, String) -> Unit,
    onToggleVisualEffect: (VisualEffectPresetId) -> Unit,
    onUpdateVisualEffectIntensity: (String, Float) -> Unit,
    onPreviewVisualEffectIntensity: (String, Float) -> Unit,
    onToggleKeyframeAtPlayhead: (Long) -> Unit,
    onCopyKeyframesAtPlayhead: (Long) -> Unit,
    onPasteKeyframesAtPlayhead: (Long) -> Unit,
    onDeleteKeyframeById: (String) -> Unit,
    onResetKeyframeProperty: (KeyframeProperty) -> Unit,
    onUpdateSelectedClipTransitions: (ClipTransitionSpec, ClipTransitionSpec) -> Unit,
    onSplitAtPlayhead: (Long) -> Boolean,
    onDuplicateSelectedClip: () -> Unit,
    onInsertFreezeFrameAtPlayhead: (Long) -> Unit,
    onExtractAudioFromVideo: () -> Unit,
    onStepFrames: (Int) -> Long,
    onMoveClip: (String, String, Long, Long) -> Boolean,
    onSlipSelectedClipSourceWindow: (Long) -> Unit,
    onToggleSelectedClipMirror: (Boolean) -> Unit,
    onDetectBeatsForSelectedClip: (Float) -> Unit,
    onSplitClipAtNextBeat: (Long) -> Unit,
    onUpdateSelectedClipSpeed: (Float) -> Unit,
    onUpdateSelectedClipSpeedRamp: (String?, List<SpeedRampPoint>, Boolean) -> Unit,
    onAutoCutSilenceGaps: (List<com.kimo.core.audio.SilenceGapInterval>) -> Unit = {},
    onApplySmartProjectEdit: (EditorProject, String) -> Unit = { _, _ -> },
    onReplaceClipWithUri: (String?, String, Uri) -> Unit = { _, _, _ -> },
    onUpdateColorGrade: (ColorGradeSpec) -> Unit,
    onApplyColorGradeToAllClips: (ColorGradeSpec) -> Unit,
    onApplyCopycatColorGrade: (ColorGradeSpec, String) -> Unit = { _, _ -> },
    isAnalyzingCopycat: Boolean = false,
    onRequestCopycatImagePicker: (() -> Unit)? = null,
    onRequestImportCubeLutPicker: (() -> Unit)? = null,
    onResetColorGrade: () -> Unit,
    onSaveCustomColorPreset: (String, ColorGradeSpec) -> Unit,
    onImportCubeLut: (Uri) -> Unit,
    onColorCompareBeforeChange: (Boolean) -> Unit,
    onOpenBrandKitDrawer: () -> Unit,
    onNoiseCleanChange: (Boolean, NoiseCleanPreset) -> Unit,
    onOpenAudioDrawer: (AudioStudioTab) -> Unit,
    onOpenVoiceoverRecordBar: () -> Unit,
    onOpenSubtitlesDrawer: () -> Unit,
    onOpenFillerRemovalDrawer: () -> Unit,
    onOpenSoundLibrary: (replaceTargetClipId: String?) -> Unit,
    onRelinkOrDetachAudio: () -> Unit,
    onUpdateAudioEnhancement: (AudioEnhancementSpec) -> Unit,
    onTrimClipStart: (String, String, Long, Long) -> Unit,
    onTrimClipEnd: (String, String, Long, Long) -> Unit,
    onOpenBulkUploadStack: (Long) -> Unit,
    onOpenBulkUploadInline: (String?) -> Unit,
    onOpenCustomAspectDialog: () -> Unit,
    onUpdateAspect: (AspectRatioPreset) -> Unit,
    onNotesDraftChange: (String) -> Unit,
    onOpenAsrModelDownload: () -> Unit,
    onApplySubtitlePreset: (SubtitleTemplatePreset) -> Unit,
    onUpdateSubtitleStyle: (SubtitleStyleSpec) -> Unit,
    onDoodleDraftStrokesChange: (List<DoodleStrokeSpec>) -> Unit,
    onDoodleActivePointsClear: () -> Unit,
    onDoodleColorHexChange: (Long) -> Unit,
    onDoodleStrokeWidthNormChange: (Float) -> Unit,
    onDoodleBrushStyleChange: (DoodleBrushStyle) -> Unit,
    onDoodleOpacityChange: (Float) -> Unit,
    onDoodleAnimationChange: (DoodleAnimationType) -> Unit,
    onDoodleAnimationSpeedChange: (Float) -> Unit,
    onDoodleLoopChange: (Boolean) -> Unit,
    onDoodleReplayBump: () -> Unit,
    onDoodleEditClipIdClear: () -> Unit,
    onSaveDoodleClip: (DoodleLayerSpec, Long, String?) -> Unit,
    onSaveProjectLink: (ProjectLinkSpec) -> Unit,
    onToggleProjectLinkPin: (String) -> Unit,
    onRemoveProjectLink: (String) -> Unit,
    onUpdateClipCutout: (ClipCutoutSpec) -> Unit,
    onUpdateClipRestyle: (String?, Float) -> Unit,
    onUpdateProjectFrame: (CameraFrameCustomization?) -> Unit,
    onUpdateProjectSplitCollage: (MultiPanelState?) -> Unit,
    activeCompositeTab: StudioCompositeTab = StudioCompositeTab.BLEND,
    isChromaEyedropperActive: Boolean = false,
    onCompositeTabChange: (StudioCompositeTab) -> Unit = {},
    onToggleChromaEyedropper: (Boolean) -> Unit = {},
    onUpdateClipBlendMode: (ClipBlendMode, Float?) -> Unit = { _, _ -> },
    onUpdateClipVideoMask: (VideoMaskSpec, Boolean) -> Unit = { _, _ -> },
    onToggleClipMaskKeyframe: () -> Unit = {},
    onUpdateClipChromaKey: (ChromaKeySpec, Boolean) -> Unit = { _, _ -> },
    onAddAdjustmentLayer: () -> Unit = {},
    reversingProgressByClipId: Map<String, Float> = emptyMap(),
    isAudioEnvelopeEditMode: Boolean = false,
    onToggleAudioEnvelopeEditMode: (Boolean) -> Unit = {},
    onToggleReverseSelectedClip: () -> Unit = {},
    onApplyAutoDuckingEnvelope: (Float) -> Unit = {},
    onClearVolumeEnvelope: () -> Unit = {},
    showFloatingScopes: Boolean = false,
    onToggleFloatingScopes: (Boolean) -> Unit = {},
    selectedHslBand: HslColorBand = HslColorBand.RED,
    onSelectHslBand: (HslColorBand) -> Unit = {},
    isHslCanvasTouchActive: Boolean = false,
    onToggleHslCanvasTouch: (Boolean) -> Unit = {},
    hasCopiedAttributes: Boolean = false,
    onCopyClipAttributes: () -> Unit = {},
    onOpenPasteAttributes: () -> Unit = {},
    onUpdateCanvasBackground: (CanvasBackgroundSpec) -> Unit = {},
    onMatchCanvasBackgroundToFrame: () -> Unit = {},
    isMotionTrackMode: Boolean = false,
    trackingReticleDraft: TrackingReticleDraft = TrackingReticleDraft(),
    trackingProgressByClipId: Map<String, Float> = emptyMap(),
    onTrackingReticleDraftChange: (TrackingReticleDraft) -> Unit = {},
    onToggleMotionTrackReticle: (Boolean) -> Unit = {},
    onAutoDetectTrackingBox: () -> Unit = {},
    onStartTrackingTool: (TrackingReticleDraft) -> Unit = {},
    onUpdateMotionTrackSmoothness: (Float) -> Unit = {},
    onClearClipMotionTrack: () -> Unit = {},
    autoReframePacing: com.kimo.core.model.AutoReframePacing = com.kimo.core.model.AutoReframePacing.SMOOTH_CINEMA,
    autoReframeProgress: Float? = null,
    onSelectAutoReframePacing: (com.kimo.core.model.AutoReframePacing) -> Unit = {},
    onRunAutoReframe: () -> Unit = {},
    selectedPrivacyRegionId: String? = null,
    isPrivacyEditMode: Boolean = false,
    onTogglePrivacyEditMode: (Boolean) -> Unit = {},
    onSelectPrivacyRegion: (String) -> Unit = {},
    onAddPrivacyBlurBox: () -> Unit = {},
    onAutoDetectPrivacyFaces: () -> Unit = {},
    onTrackPrivacyRegion: (com.kimo.core.model.PrivacyBlurRegion) -> Unit = {},
    onUpdatePrivacyRegion: (com.kimo.core.model.PrivacyBlurRegion, Boolean) -> Unit = { _, _ -> },
    onRemovePrivacyRegion: (String) -> Unit = {},
    onUpdateProjectDepthTypography: (com.kimo.core.model.DepthTypographySpec) -> Unit = {},
    onAddProjectDepthTypography: (com.kimo.core.model.DepthTypographySpec) -> String? = { null },
    onRemoveProjectDepthTypography: (String) -> Unit = {},
    selectedDepthTextId: String? = null,
    onSelectDepthText: (String?) -> Unit = {},
    selectedVisualElementId: String? = null,
    onSelectVisualElement: (String?) -> Unit = {},
    onUpdateProjectVisualElements: (List<com.kimo.core.visualelements.VisualElement>, String) -> Unit = { _, _ -> },
    onAiStyleDepthTypography: () -> Unit = {},
    onSaveAsCustomTemplate: (String) -> Unit = {},
    isScreenDemoFocusPickMode: Boolean = false,
    onToggleScreenDemoFocusPickMode: (Boolean) -> Unit = {},
    onUpdateScreenDemo: (ScreenDemoSpec, Boolean) -> Unit = { _, _ -> },
    onAutoGenerateScreenDemoZooms: () -> Unit = {},
    onAddScreenDemoZoomAtPlayhead: () -> Unit = {},
    onAddScreenDemoTapAtPlayhead: () -> Unit = {},
    onResetClipMotion: () -> Unit = {},
    onUpdateSubtitleCue: (String, String, Long, Long) -> Unit = { _, _, _, _ -> },
    onOpenScreenRecorder: () -> Unit = {},
    onSwitchTool: (StudioToolOption) -> Unit = {}
) {
    val view = LocalView.current
    when (activeFloatingTool) {
        StudioToolOption.TRANSFORM -> {
            StudioTransformPanelSection(
                clip = selectedClip,
                assetMap = assetMap,
                selectedTrackType = selectedTrackType,
                playheadUs = playheadUs,
                hapticsEnabled = hapticsEnabled,
                onBeginTransformEdit = onBeginTransformEdit,
                onUpdateSelectedTransform = onUpdateSelectedTransform,
                onResetTransformProperty = onResetTransformProperty,
                onResetSelectedTransform = onResetSelectedTransform,
                onResetClipEffects = onResetClipEffects,
                onRequestDeleteClip = onRequestDeleteClip,
                onUpdateSelectedImageDurationUs = onUpdateSelectedImageDurationUs,
                onUpdateSelectedImageStyle = onUpdateSelectedImageStyle,
                onApplyKenBurnsPreset = onApplyKenBurnsPreset,
                onAddStickerGraphic = onAddStickerGraphic,
                onPausePlayback = onPausePlayback,
                onDismissTool = onDismissTool,
                onOpenAssetsPicker = onOpenAssetsPicker
            )
        }

        StudioToolOption.EDIT_TEXT -> {
            val textClipEntries = remember(project.tracks) {
                project.tracks
                    .filter { it.type == TrackType.TEXT }
                    .flatMap { tr -> tr.clips.map { cl -> tr.id to cl } }
            }
            val firstTextEntry = textClipEntries.firstOrNull()
            val isTextSelected = selectedTrackType == TrackType.TEXT && selectedClip != null

            // Auto-select the first template text clip when entering Edit Text without one selected
            LaunchedEffect(activeFloatingTool, firstTextEntry?.second?.id, selectedTrackType) {
                if (activeFloatingTool == StudioToolOption.EDIT_TEXT && !isTextSelected && firstTextEntry != null) {
                    onSelectClip(firstTextEntry.first, firstTextEntry.second.id)
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (project.depthTypography.enabled) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Depth Text: ${project.depthTypography.headline.ifBlank { "Active" }.take(22)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        EditsCustomActionPill(
                            text = "Customize Depth →",
                            leadingIcon = EditorIcons.Layers,
                            selected = true,
                            onClick = { onSwitchTool(StudioToolOption.DEPTH_TEXT) },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "text_panel_open_depth_text"
                        )
                    }
                }

                if (textClipEntries.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        textClipEntries.forEachIndexed { idx, (trId, textClip) ->
                            val selected = selectedClip?.id == textClip.id
                            EditsCustomActionPill(
                                text = textClip.label.ifBlank { "Text ${idx + 1}" }.take(18),
                                selected = selected,
                                onClick = {
                                    onSelectClip(trId, textClip.id)
                                    onSeekToUs(textClip.timelineStartUs)
                                },
                                hapticsEnabled = hapticsEnabled,
                                testTag = "template_text_chip_$idx"
                            )
                        }
                    }
                }

                if (isTextSelected && selectedClip != null) {
                    StudioTextStylePanel(
                        clip = selectedClip,
                        hapticsEnabled = hapticsEnabled,
                        onUpdateLabel = onUpdateSelectedClipLabel,
                        onUpdateStyle = onUpdateSelectedClipTextStyle,
                        onAddNewText = onOpenAddTextDialog
                    )
                } else {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        EditsCustomPrimaryCta(
                            text = stringResource(R.string.studio_add_text),
                            leadingIcon = EditorIcons.Text,
                            onClick = onOpenAddTextDialog,
                            hapticsEnabled = hapticsEnabled,
                            modifier = Modifier.weight(1f),
                            testTag = "studio_action_add_text"
                        )
                    }
                }
            }
        }

        StudioToolOption.MOTION -> {
            val layerSwitchEntries = remember(project.tracks) {
                project.tracks
                    .filter { it.type == TrackType.VIDEO || it.type == TrackType.TEXT || it.type == TrackType.OVERLAY || it.type == TrackType.IMAGE }
                    .flatMap { tr -> tr.clips.map { cl -> Triple(tr.id, tr.type, cl) } }
            }
            val hasAnyMotionOnClip = effectiveVisualClip != null && (
                effectiveVisualClip.keyframes.isNotEmpty() ||
                    effectiveVisualClip.motionRecipeId != null ||
                    effectiveVisualClip.kenBurnsPreset != KenBurnsPreset.NONE ||
                    effectiveVisualClip.inTransition.type != "none" ||
                    effectiveVisualClip.outTransition.type != "none"
                )
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (layerSwitchEntries.size > 1 || hasAnyMotionOnClip) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        layerSwitchEntries.take(6).forEachIndexed { idx, (trId, trType, cl) ->
                            val isSel = selectedClip?.id == cl.id
                            val prefix = when (trType) {
                                TrackType.TEXT -> "T"
                                TrackType.VIDEO -> "V"
                                else -> "L"
                            }
                            EditsCustomActionPill(
                                text = "$prefix${idx + 1}: ${cl.label.ifBlank { trType.name }.take(14)}",
                                selected = isSel,
                                onClick = {
                                    onSelectClip(trId, cl.id)
                                },
                                hapticsEnabled = hapticsEnabled
                            )
                        }
                        if (hasAnyMotionOnClip) {
                            EditsCustomActionPill(
                                text = "Reset Motion",
                                leadingIcon = AppIcons.Reset,
                                onClick = onResetClipMotion,
                                hapticsEnabled = hapticsEnabled,
                                testTag = "studio_motion_reset_all"
                            )
                        }
                    }
                }

                if (project.depthTypography.enabled) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        EditsCustomActionPill(
                            text = "Depth Text Motion →",
                            leadingIcon = EditorIcons.Layers,
                            onClick = { onSwitchTool(StudioToolOption.DEPTH_TEXT) },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "motion_panel_open_depth_text"
                        )
                    }
                }

                StudioMotionPanel(
                    selectedClip = effectiveVisualClip,
                    playheadUs = playheadUs,
                    hapticsEnabled = hapticsEnabled,
                    onApplyMotionPreset = onApplyMotionPreset,
                    onApplyMotionRecipe = onApplyMotionRecipe,
                    onUpdateMotionRecipeParams = onUpdateMotionRecipeParams,
                    onPreviewMotionRecipeParams = onPreviewMotionRecipeParams,
                    onAddKeyframeAtPlayhead = { prop, value, easing ->
                        onAddKeyframeAtPlayhead(playheadUs, prop, value, easing)
                    },
                    onRemoveKeyframesNearPlayhead = {
                        onRemoveKeyframesNearPlayhead(playheadUs)
                    },
                    onSelectEasingCurve = onUpdateSelectedClipEasing,
                    onToggleEffect = onToggleVisualEffect,
                    onUpdateEffectIntensity = onUpdateVisualEffectIntensity,
                    onPreviewEffectIntensity = onPreviewVisualEffectIntensity,
                    previewModel = selectedClipPreviewModel,
                    showMotionSection = true,
                    showEffectsSection = false,
                    onSeekToUs = { targetUs ->
                        onPausePlayback()
                        onSeekToUs(targetUs)
                    },
                    onToggleKeyframeAtPlayhead = { onToggleKeyframeAtPlayhead(playheadUs) },
                    onCopyKeyframesAtPlayhead = { onCopyKeyframesAtPlayhead(playheadUs) },
                    onPasteKeyframesAtPlayhead = { onPasteKeyframesAtPlayhead(playheadUs) },
                    onDeleteKeyframeById = onDeleteKeyframeById,
                    onResetKeyframeProperty = onResetKeyframeProperty,
                    onUpdateClipTransitions = onUpdateSelectedClipTransitions,
                    copiedKeyframesCount = copiedKeyframesCount,
                    animateLiveTiles = !isPlaying,
                    onPreviewMotionClip = onStartPreviewClipPlayback,
                    onApplyTimingEdit = { updatedClip, label ->
                        val updatedTracks = project.tracks.map { track ->
                            if (track.clips.none { it.id == updatedClip.id }) track
                            else track.copy(clips = track.clips.map { if (it.id == updatedClip.id) updatedClip else it })
                        }
                        onApplySmartProjectEdit(project.copy(tracks = updatedTracks, updatedAt = System.currentTimeMillis()), label)
                    },
                    trackingContent = {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            EditsCustomActionPill(
                                text = stringResource(R.string.studio_ai_analyze_title),
                                leadingIcon = AppIcons.Sparkle,
                                selected = true,
                                onClick = {
                                    onPausePlayback()
                                    onDismissTool()
                                    onOpenAiAnalyzeDrawer()
                                },
                                hapticsEnabled = hapticsEnabled,
                                testTag = "motion_open_ai_analyze_button"
                            )
                        }
                        StudioMotionTrackingCard(
                            selectedClip = effectiveVisualClip,
                            selectedTrackType = selectedTrackType,
                            isTrackingReticleOpen = isMotionTrackMode,
                            trackingProgress = effectiveVisualClip?.let { trackingProgressByClipId[it.id] },
                            hapticsEnabled = hapticsEnabled,
                            onToggleReticle = onToggleMotionTrackReticle,
                            onUpdateTrackSmoothness = onUpdateMotionTrackSmoothness,
                            onClearTrack = onClearClipMotionTrack
                        )
                    }
                )
            }
        }

        StudioToolOption.CUT -> {
            StudioCutSpeedPanel(
                selectedClip = selectedClip,
                effectiveVisualClip = effectiveVisualClip,
                selectedTrackId = selectedTrackId,
                playheadUs = playheadUs,
                totalDurationUs = totalDurationUs,
                canExtractAudio = project.tracks.any { it.type == TrackType.VIDEO && it.clips.isNotEmpty() },
                hasCopiedAttributes = hasCopiedAttributes,
                reversingProgressByClipId = reversingProgressByClipId,
                hapticsEnabled = hapticsEnabled,
                onPausePlayback = onPausePlayback,
                onSeekToUs = onSeekToUs,
                onDismissTool = onDismissTool,
                onSplitAtPlayhead = onSplitAtPlayhead,
                onDuplicateSelectedClip = onDuplicateSelectedClip,
                onRequestDeleteClip = onRequestDeleteClip,
                onInsertFreezeFrameAtPlayhead = onInsertFreezeFrameAtPlayhead,
                onToggleReverseSelectedClip = onToggleReverseSelectedClip,
                onExtractAudioFromVideo = onExtractAudioFromVideo,
                onStepFrames = onStepFrames,
                onCopyClipAttributes = onCopyClipAttributes,
                onOpenPasteAttributes = onOpenPasteAttributes,
                onOpenAiAnalyzeDrawer = onOpenAiAnalyzeDrawer,
                onToggleSelectedClipMirror = onToggleSelectedClipMirror,
                onMoveClip = onMoveClip,
                onSlipSelectedClipSourceWindow = onSlipSelectedClipSourceWindow,
                onDetectBeatsForSelectedClip = onDetectBeatsForSelectedClip,
                onSplitClipAtNextBeat = onSplitClipAtNextBeat,
                onUpdateSelectedClipSpeed = onUpdateSelectedClipSpeed,
                onUpdateSelectedClipSpeedRamp = onUpdateSelectedClipSpeedRamp,
                project = project,
                waveformsByKey = waveformsByKey,
                onAutoCutSilenceGaps = onAutoCutSilenceGaps,
                onApplySmartProjectEdit = onApplySmartProjectEdit,
                onReplaceClipWithUri = onReplaceClipWithUri
            )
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
                val matchContext = LocalContext.current
                val matchScope = androidx.compose.runtime.rememberCoroutineScope()
                val referenceShots = remember(project.tracks, clip.id, thumbnailsByAssetId) {
                    project.tracks
                        .filter { it.type == com.kimo.core.model.TrackType.VIDEO || it.type == com.kimo.core.model.TrackType.OVERLAY || it.type == com.kimo.core.model.TrackType.IMAGE }
                        .flatMap { it.clips }
                        .filter { it.id != clip.id }
                        .mapNotNull { other ->
                            val thumb = thumbnailsByAssetId[other.assetId]?.firstOrNull()
                                ?: project.assets.firstOrNull { it.id == other.assetId }?.localPath
                            thumb?.takeIf { it.isNotBlank() }?.let { other.label.ifBlank { "Clip" } to it }
                        }
                        .take(6)
                }
                StudioColorGradingPanel(
                    colorGrade = clip.colorGrade,
                    customPresets = project.customColorPresets,
                    compareBefore = colorCompareBefore,
                    hapticsEnabled = hapticsEnabled,
                    previewModel = selectedClipPreviewModel,
                    onCompareBeforeChange = onColorCompareBeforeChange,
                    onBeginEdit = onBeginTransformEdit,
                    onUpdateColorGrade = onUpdateColorGrade,
                    onApplyToAllClips = onApplyColorGradeToAllClips,
                    onApplyCopycatGrade = onApplyCopycatColorGrade,
                    isAnalyzingCopycat = isAnalyzingCopycat,
                    onRequestCopycatImagePicker = onRequestCopycatImagePicker,
                    onRequestImportCubeLutPicker = onRequestImportCubeLutPicker,
                    onResetColorGrade = onResetColorGrade,
                    onSaveCustomPreset = onSaveCustomColorPreset,
                    onImportCubeLut = onImportCubeLut,
                    showFloatingScopes = showFloatingScopes,
                    onToggleFloatingScopes = onToggleFloatingScopes,
                    selectedHslBand = selectedHslBand,
                    onSelectHslBand = onSelectHslBand,
                    isCanvasColorTouchActive = isHslCanvasTouchActive,
                    onToggleCanvasColorTouch = onToggleHslCanvasTouch,
                    hasCopiedAttributes = hasCopiedAttributes,
                    onCopyClipAttributes = onCopyClipAttributes,
                    onOpenPasteAttributes = onOpenPasteAttributes,
                    simpleStudioMode = simpleStudioMode,
                    savedCameraLooks = savedCameraLooks,
                    referenceShots = referenceShots,
                    onMatchShotToReference = { refModel ->
                        val srcModel = selectedClipPreviewModel ?: return@StudioColorGradingPanel
                        matchScope.launch {
                            val matched = withContext(Dispatchers.IO) {
                                val srcStats = com.kimo.core.color.ColorMatchEngine.extractStatsFromModel(matchContext, srcModel)
                                val refStats = com.kimo.core.color.ColorMatchEngine.extractStatsFromModel(matchContext, refModel)
                                if (srcStats != null && refStats != null) {
                                    com.kimo.core.color.ColorMatchEngine.computeColorMatchGrade(srcStats, refStats)
                                } else null
                            }
                            if (matched != null) {
                                onUpdateColorGrade(matched.copy(
                                    lensDistortion = clip.colorGrade.lensDistortion,
                                    deflickerStrength = clip.colorGrade.deflickerStrength
                                ))
                            }
                        }
                    }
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
                onPreviewEffectIntensity = onPreviewVisualEffectIntensity,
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
                EditsCustomActionPill(
                    text = stringResource(R.string.studio_brand_kit),
                    selected = true,
                    onClick = {
                        onDismissTool()
                        onOpenBrandKitDrawer()
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "brand_kit_open_drawer_button"
                )
            }
        }

        StudioToolOption.AUDIO -> {
            val canExtractAudio = project.tracks.any { it.type == TrackType.VIDEO && it.clips.isNotEmpty() }
            val audioClip = selectedClip?.takeIf {
                selectedTrackType?.isAudioTrack == true || selectedTrackType == TrackType.VIDEO
            }
            if (audioClip != null) {
                val bars = waveformsByKey[audioClip.waveformCacheKey].orEmpty()
                val isLinkedNow = (!audioClip.audioDetached && audioClip.linkedAudioClipId != null) ||
                    audioClip.sourceVideoClipId != null
                val canToggleAudioLink = selectedTrackType == TrackType.VIDEO || selectedTrackType == TrackType.AUDIO
                StudioAudioCustomPanel(
                    clip = audioClip,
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
                            onTrimClipStart(tid, audioClip.id, deltaMs * 1000L, playheadUs)
                        }
                    },
                    onTrimEndDeltaMs = { deltaMs ->
                        selectedTrackId?.let { tid ->
                            onTrimClipEnd(tid, audioClip.id, deltaMs * 1000L, playheadUs)
                        }
                    },
                    onSplitAtPlayhead = { onSplitAtPlayhead(playheadUs) },
                    onReplaceAudio = {
                        onPausePlayback()
                        onOpenSoundLibrary(audioClip.id)
                    },
                    onResetAudioFx = {
                        onBeginTransformEdit()
                        onUpdateAudioEnhancement(AudioEnhancementSpec())
                        onUpdateSelectedClipSpeed(1.0f)
                    },
                    isEnvelopeEditMode = isAudioEnvelopeEditMode,
                    onToggleEnvelopeEditMode = onToggleAudioEnvelopeEditMode,
                    onApplyAutoDuckingEnvelope = onApplyAutoDuckingEnvelope,
                    onClearVolumeEnvelope = onClearVolumeEnvelope,
                    noiseCleanEnabled = noiseCleanEnabled,
                    noisePreset = noisePreset,
                    onNoiseCleanChange = onNoiseCleanChange,
                    onOpenSoundLibrary = {
                        onPausePlayback()
                        onDismissTool()
                        onOpenSoundLibrary(null)
                    },
                    onOpenVoiceoverRecordBar = {
                        onPausePlayback()
                        onDismissTool()
                        onOpenVoiceoverRecordBar()
                    },
                    onOpenSubtitlesDrawer = {
                        onPausePlayback()
                        onDismissTool()
                        onOpenSubtitlesDrawer()
                    },
                    subtitlesCount = project.subtitles.size,
                    onOpenAudioMixerDrawer = {
                        onPausePlayback()
                        onDismissTool()
                        onOpenAudioDrawer(AudioStudioTab.DENOISE)
                    },
                    onOpenFillerRemovalDrawer = {
                        onPausePlayback()
                        onDismissTool()
                        onOpenFillerRemovalDrawer()
                    },
                    canExtractAudio = canExtractAudio,
                    onExtractAudioFromVideo = {
                        onPausePlayback()
                        onExtractAudioFromVideo()
                    },
                    isAudioLinked = isLinkedNow,
                    canToggleAudioLink = canToggleAudioLink,
                    onRelinkOrDetachAudio = onRelinkOrDetachAudio,
                    onDetectBeats = { onDetectBeatsForSelectedClip(0.55f) },
                    onSplitClipAtNextBeat = {
                        onPausePlayback()
                        onSplitClipAtNextBeat(playheadUs)
                    }
                )
            } else {
                StudioAudioGlobalQuickPanel(
                    noiseCleanEnabled = noiseCleanEnabled,
                    noisePreset = noisePreset,
                    subtitlesCount = project.subtitles.size,
                    canExtractAudio = canExtractAudio,
                    hapticsEnabled = hapticsEnabled,
                    onNoiseCleanChange = onNoiseCleanChange,
                    onOpenSoundLibrary = {
                        onPausePlayback()
                        onDismissTool()
                        onOpenSoundLibrary(null)
                    },
                    onOpenVoiceoverRecordBar = {
                        onPausePlayback()
                        onDismissTool()
                        onOpenVoiceoverRecordBar()
                    },
                    onOpenSubtitlesDrawer = {
                        onPausePlayback()
                        onDismissTool()
                        onOpenSubtitlesDrawer()
                    },
                    onOpenAudioMixerDrawer = {
                        onPausePlayback()
                        onDismissTool()
                        onOpenAudioDrawer(AudioStudioTab.DENOISE)
                    },
                    onOpenFillerRemovalDrawer = {
                        onPausePlayback()
                        onDismissTool()
                        onOpenFillerRemovalDrawer()
                    },
                    onExtractAudioFromVideo = {
                        onPausePlayback()
                        onExtractAudioFromVideo()
                    }
                )
            }
        }

        StudioToolOption.LAYERS -> {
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
                            asset == null || asset.mediaType == MediaType.AUDIO -> null
                            asset.mediaType == MediaType.IMAGE -> {
                                asset.localPath?.let { File(it) }?.takeIf { it.exists() }
                                    ?: thumbnailsByAssetId[asset.id]?.firstOrNull()?.let { File(it) }?.takeIf { it.exists() }
                                    ?: asset.uri.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
                            }
                            else -> {
                                thumbnailsByAssetId[asset.id]?.firstOrNull()?.let { File(it) }?.takeIf { it.exists() }
                            }
                        }
                        Surface(
                            onClick = {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                onSelectClip(track.id, clip.id)
                                onSeekToUs(clip.timelineStartUs)
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            border = if (isSelectedLayer) {
                                BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                            } else if (!LocalStudioBorderless.current) {
                                BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                            } else {
                                null
                            },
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
                                                asset?.mediaType == MediaType.IMAGE -> MediaIcons.Image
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
                EditsCustomActionPill(
                    text = "+ Stack Media on Top",
                    leadingIcon = EditorIcons.Layers,
                    selected = true,
                    onClick = {
                        onDismissTool()
                        onOpenBulkUploadStack(playheadUs)
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "layers_stack_media_button"
                )
                EditsCustomActionPill(
                    text = "+ Inline on Row",
                    leadingIcon = MediaIcons.Gallery,
                    onClick = {
                        onDismissTool()
                        onOpenBulkUploadInline(selectedTrackId)
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "layers_import_media_button"
                )
                EditsCustomActionPill(
                    text = stringResource(R.string.studio_add_text),
                    leadingIcon = EditorIcons.Text,
                    onClick = {
                        onDismissTool()
                        onOpenAddTextDialog()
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
                                onOpenCustomAspectDialog()
                            } else {
                                onUpdateAspect(preset)
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = if (selected) {
                            BorderStroke(1.8.dp, MaterialTheme.colorScheme.primary)
                        } else if (!LocalStudioBorderless.current) {
                            BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                        } else {
                            null
                        },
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
            Spacer(modifier = Modifier.height(10.dp))
            StudioAutoReframeSection(
                targetAspectLabel = project.aspectRatio.label,
                selectedPacing = autoReframePacing,
                progress = autoReframeProgress,
                hapticsEnabled = hapticsEnabled,
                onSelectPacing = onSelectAutoReframePacing,
                onRunAutoReframe = onRunAutoReframe
            )
            Spacer(modifier = Modifier.height(10.dp))
            StudioCanvasBackgroundFillSection(
                background = project.canvasBackground,
                hapticsEnabled = hapticsEnabled,
                onUpdateBackground = onUpdateCanvasBackground,
                onMatchDominantFrameColor = onMatchCanvasBackgroundToFrame
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (project.canvasBackground.mode != CanvasBackgroundMode.BLACK) {
                    EditsCustomActionPill(
                        text = "Reset BG",
                        leadingIcon = AppIcons.Reset,
                        onClick = {
                            onUpdateCanvasBackground(CanvasBackgroundSpec(mode = CanvasBackgroundMode.BLACK))
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "format_reset_canvas_bg"
                    )
                }
                EditsCustomActionPill(
                    text = if (project.screenDemo.enabled) "Edit Demo Frame" else "Screen Demo Frame",
                    leadingIcon = MediaIcons.Monitor,
                    selected = project.screenDemo.enabled,
                    onClick = { onSwitchTool(StudioToolOption.SCREEN_DEMO) },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "format_open_screen_demo"
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = notesDraft,
                onValueChange = onNotesDraftChange,
                label = { Text("Script & Voiceover Notes") },
                minLines = 2,
                maxLines = 3,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("studio_notes_input")
            )
        }

        StudioToolOption.SUBTITLES -> {
            StudioSubtitlesPanelSection(
                project = project,
                activeSubtitleCue = activeSubtitleCue,
                shrutiModelInstalled = shrutiModelInstalled,
                hapticsEnabled = hapticsEnabled,
                onOpenAsrModelDownload = onOpenAsrModelDownload,
                onPausePlayback = onPausePlayback,
                onDismissTool = onDismissTool,
                onOpenSubtitlesDrawer = onOpenSubtitlesDrawer,
                onSeekToUs = onSeekToUs,
                onUpdateSubtitleCue = onUpdateSubtitleCue,
                onApplySubtitlePreset = onApplySubtitlePreset,
                onUpdateSubtitleStyle = onUpdateSubtitleStyle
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
                onColorChange = onDoodleColorHexChange,
                onStrokeWidthChange = onDoodleStrokeWidthNormChange,
                onBrushStyleChange = onDoodleBrushStyleChange,
                onOpacityChange = onDoodleOpacityChange,
                onAnimationChange = {
                    onDoodleAnimationChange(it)
                    onDoodleReplayBump()
                },
                onAnimationSpeedChange = onDoodleAnimationSpeedChange,
                onLoopChange = onDoodleLoopChange,
                onInsertStamp = { stamp ->
                    val offsetStep = (doodleDraftStrokes.size % 5) * 0.045f - 0.09f
                    val stampPts = StudioDoodleEngine.generateStampPoints(
                        stamp = stamp,
                        centerX = (0.5f + offsetStep).coerceIn(0.24f, 0.76f),
                        centerY = (0.48f + offsetStep * 0.6f).coerceIn(0.24f, 0.76f),
                        radius = 0.18f
                    )
                    onDoodleDraftStrokesChange(
                        doodleDraftStrokes + DoodleStrokeSpec(
                            id = "stamp_${stamp.name}_${System.nanoTime()}",
                            points = stampPts,
                            colorHex = doodleColorHex,
                            strokeWidthNorm = doodleStrokeWidthNorm,
                            brushStyle = doodleBrushStyle,
                            opacity = doodleOpacity
                        )
                    )
                    onDoodleReplayBump()
                },
                onReplayPreview = onDoodleReplayBump,
                onUndoStroke = {
                    if (doodleDraftStrokes.isNotEmpty()) {
                        onDoodleDraftStrokesChange(doodleDraftStrokes.dropLast(1))
                    }
                },
                onClearAll = {
                    onDoodleDraftStrokesChange(emptyList())
                    onDoodleActivePointsClear()
                },
                onCommitDoodle = {
                    if (doodleDraftStrokes.isNotEmpty()) {
                        onSaveDoodleClip(
                            DoodleLayerSpec(
                                strokes = doodleDraftStrokes,
                                animation = doodleAnimation,
                                animationSpeed = doodleAnimationSpeed,
                                loopAnimation = doodleLoopAnimation
                            ),
                            playheadUs,
                            doodleEditClipId
                        )
                        onDoodleDraftStrokesChange(emptyList())
                        onDoodleActivePointsClear()
                        onDoodleEditClipIdClear()
                        onDismissTool()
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

        StudioToolOption.COMPOSITE -> {
            val targetClip = effectiveVisualClip
            val localUs = targetClip?.let { (playheadUs - it.timelineStartUs).coerceAtLeast(0L) } ?: 0L
            val evaluatedMask = targetClip?.let { MotionCurveEvaluator.evaluateMaskAt(it, localUs) }
                ?: VideoMaskSpec()
            val hasMaskKeyAtPlayhead = targetClip != null &&
                MotionCurveEvaluator.hasMaskKeyframeNear(targetClip, playheadUs)
            StudioCompositingPanel(
                selectedClip = targetClip,
                evaluatedMask = evaluatedMask,
                hasMaskKeyframeAtPlayhead = hasMaskKeyAtPlayhead,
                activeTab = activeCompositeTab,
                isChromaEyedropperActive = isChromaEyedropperActive,
                hapticsEnabled = hapticsEnabled,
                onTabChange = onCompositeTabChange,
                onUpdateBlendMode = onUpdateClipBlendMode,
                onUpdateVideoMask = onUpdateClipVideoMask,
                onToggleMaskKeyframe = onToggleClipMaskKeyframe,
                onUpdateChromaKey = onUpdateClipChromaKey,
                onToggleChromaEyedropper = onToggleChromaEyedropper,
                onAddAdjustmentLayer = onAddAdjustmentLayer,
                selectedPrivacyRegionId = selectedPrivacyRegionId,
                isPrivacyEditMode = isPrivacyEditMode,
                privacyTrackingProgress = targetClip?.let { trackingProgressByClipId[it.id] },
                onTogglePrivacyEditMode = onTogglePrivacyEditMode,
                onSelectPrivacyRegion = onSelectPrivacyRegion,
                onAddPrivacyBlurBox = onAddPrivacyBlurBox,
                onAutoDetectPrivacyFaces = onAutoDetectPrivacyFaces,
                onTrackPrivacyRegion = onTrackPrivacyRegion,
                onUpdatePrivacyRegion = onUpdatePrivacyRegion,
                onRemovePrivacyRegion = onRemovePrivacyRegion
            )
        }

        StudioToolOption.DEPTH_TEXT -> {
            val allDepthItems = project.effectiveDepthTypographyItems()
            val activeDepthSpec = allDepthItems.firstOrNull { it.id == selectedDepthTextId }
                ?: allDepthItems.firstOrNull()
                ?: project.depthTypography
            StudioDepthTypographyPanel(
                depthTypography = activeDepthSpec,
                depthTypographyItems = allDepthItems,
                selectedDepthTextId = activeDepthSpec.id,
                playheadUs = playheadUs,
                projectDurationUs = project.durationUs,
                hapticsEnabled = hapticsEnabled,
                onSelectDepthText = { id -> onSelectDepthText(id) },
                onAddDepthTypography = { spec ->
                    val newId = onAddProjectDepthTypography(spec)
                    if (newId != null) onSelectDepthText(newId)
                },
                onRemoveDepthTypography = { id ->
                    onRemoveProjectDepthTypography(id)
                    if (selectedDepthTextId == id) onSelectDepthText(null)
                },
                onUpdateDepthTypography = onUpdateProjectDepthTypography,
                onAiStyleDepthTypography = onAiStyleDepthTypography,
                onSaveAsCustomTemplate = onSaveAsCustomTemplate
            )
        }

        StudioToolOption.PROPS -> {
            StudioVisualElementsPanel(
                visualElements = project.visualElements,
                selectedElementId = selectedVisualElementId,
                playheadUs = playheadUs,
                projectDurationUs = project.durationUs,
                hapticsEnabled = hapticsEnabled,
                onSelectElement = onSelectVisualElement,
                onUpdateVisualElements = onUpdateProjectVisualElements
            )
        }

        StudioToolOption.CUTOUTS -> {
            StudioCutoutsPanel(
                clip = effectiveVisualClip,
                hapticsEnabled = hapticsEnabled,
                onUpdateCutout = onUpdateClipCutout,
                onOpenDepthText = { onSwitchTool(StudioToolOption.DEPTH_TEXT) },
                manualBrushIsAdd = cutoutBrushIsAdd,
                manualBrushRadiusNorm = cutoutBrushRadiusNorm,
                onManualBrushIsAddChange = onCutoutBrushIsAddChange,
                onManualBrushRadiusChange = onCutoutBrushRadiusChange,
                onUndoManualStroke = {
                    val c = effectiveVisualClip?.cutout ?: return@StudioCutoutsPanel
                    if (c.manualStrokes.isNotEmpty()) {
                        onUpdateClipCutout(c.copy(manualStrokes = c.manualStrokes.dropLast(1)))
                    }
                },
                onClearManualStrokes = {
                    val c = effectiveVisualClip?.cutout ?: return@StudioCutoutsPanel
                    if (c.manualStrokes.isNotEmpty()) {
                        onUpdateClipCutout(c.copy(manualStrokes = emptyList()))
                    }
                }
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

        StudioToolOption.SCREEN_DEMO -> {
            StudioScreenDemoPanel(
                spec = project.screenDemo,
                playheadUs = playheadUs,
                isFocusPickMode = isScreenDemoFocusPickMode,
                hapticsEnabled = hapticsEnabled,
                onToggleFocusPickMode = onToggleScreenDemoFocusPickMode,
                onUpdateSpec = onUpdateScreenDemo,
                onAutoGenerateZooms = onAutoGenerateScreenDemoZooms,
                onAddZoomAtPlayhead = onAddScreenDemoZoomAtPlayhead,
                onAddTapAtPlayhead = onAddScreenDemoTapAtPlayhead,
                onSeekToUs = { targetUs ->
                    onPausePlayback()
                    onSeekToUs(targetUs)
                },
                onOpenScreenRecorder = {
                    onPausePlayback()
                    onOpenScreenRecorder()
                }
            )
        }

        StudioToolOption.TRACKING -> {
            StudioTrackingPanel(
                effectiveVisualClip = effectiveVisualClip,
                selectedTrackType = selectedTrackType,
                draft = trackingReticleDraft,
                isTrackingReticleOpen = isMotionTrackMode,
                trackingProgress = effectiveVisualClip?.let { trackingProgressByClipId[it.id] },
                hapticsEnabled = hapticsEnabled,
                onDraftChange = onTrackingReticleDraftChange,
                onToggleReticle = onToggleMotionTrackReticle,
                onAutoRescan = onAutoDetectTrackingBox,
                onStartTrack = onStartTrackingTool,
                onUpdateTrackSmoothness = onUpdateMotionTrackSmoothness,
                onClearTrack = onClearClipMotionTrack
            )
        }

        else -> Unit
    }
}

@Composable
private fun StudioTransformPanelSection(
    clip: EditorClip?,
    assetMap: Map<String, MediaAsset>,
    selectedTrackType: TrackType?,
    playheadUs: Long,
    hapticsEnabled: Boolean,
    onBeginTransformEdit: () -> Unit,
    onUpdateSelectedTransform: (TransformSpec, Boolean) -> Unit,
    onResetTransformProperty: (String) -> Unit,
    onResetSelectedTransform: () -> Unit,
    onResetClipEffects: () -> Unit,
    onRequestDeleteClip: () -> Unit,
    onUpdateSelectedImageDurationUs: (Long) -> Unit,
    onUpdateSelectedImageStyle: (ImageMaskShape, Float, Long, Long?, Long?) -> Unit,
    onApplyKenBurnsPreset: (KenBurnsPreset) -> Unit,
    onAddStickerGraphic: (String, Long) -> Unit,
    onPausePlayback: () -> Unit,
    onDismissTool: () -> Unit,
    onOpenAssetsPicker: () -> Unit
) {
    if (clip == null) {
        Text(
            text = "Tap any video, layer, or text asset on the canvas to transform it.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        return
    }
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
        if (abs(latestT.scaleX - 1f) > 0.01f) {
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
    EditsCustomSlider(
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
        if (abs(latestT.rotationDegrees) > 0.5f) {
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
    EditsCustomSlider(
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
    EditsCustomSlider(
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
        EditsCustomActionPill(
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
        EditsCustomActionPill(
            text = "Reset Position",
            leadingIcon = EditorIcons.FocusCenter,
            onClick = { onResetTransformProperty("position") },
            hapticsEnabled = hapticsEnabled,
            testTag = "transform_reset_position"
        )
        EditsCustomActionPill(
            text = "Reset All",
            leadingIcon = AppIcons.Reset,
            onClick = onResetSelectedTransform,
            hapticsEnabled = hapticsEnabled,
            testTag = "studio_action_reset_transform"
        )
        if (clip.effects.any { it.enabled }) {
            EditsCustomActionPill(
                text = "Clear Filters",
                leadingIcon = EditorIcons.EffectsOff,
                onClick = onResetClipEffects,
                hapticsEnabled = hapticsEnabled,
                testTag = "transform_clear_filters"
            )
        }
        EditsCustomActionPill(
            text = stringResource(R.string.studio_delete),
            leadingIcon = AppIcons.Delete,
            destructive = true,
            onClick = onRequestDeleteClip,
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
                onPausePlayback()
                onDismissTool()
                onOpenAssetsPicker()
            }
        )
    }
}

private enum class CaptionsDrawerTab(val label: String) {
    TEMPLATES("Templates"),
    TEXT("Text"),
    STYLE("Style")
}

@Composable
private fun StudioSubtitlesPanelSection(
    project: EditorProject,
    activeSubtitleCue: SubtitleCue?,
    shrutiModelInstalled: Boolean,
    hapticsEnabled: Boolean,
    onOpenAsrModelDownload: () -> Unit,
    onPausePlayback: () -> Unit,
    onDismissTool: () -> Unit,
    onOpenSubtitlesDrawer: () -> Unit,
    onSeekToUs: (Long) -> Unit,
    onUpdateSubtitleCue: (String, String, Long, Long) -> Unit,
    onApplySubtitlePreset: (SubtitleTemplatePreset) -> Unit,
    onUpdateSubtitleStyle: (SubtitleStyleSpec) -> Unit
) {
    var activeTab by rememberSaveable { mutableStateOf(CaptionsDrawerTab.TEMPLATES) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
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
                    EditsCustomActionPill(
                        text = "Models",
                        leadingIcon = MediaIcons.Download,
                        selected = true,
                        onClick = onOpenAsrModelDownload,
                        hapticsEnabled = hapticsEnabled,
                        testTag = "quick_subtitles_download_model"
                    )
                }
                EditsCustomActionPill(
                    text = "Captions",
                    leadingIcon = EditorIcons.Subtitles,
                    onClick = {
                        onPausePlayback()
                        onDismissTool()
                        onOpenSubtitlesDrawer()
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "quick_subtitles_open_drawer"
                )
            }
        }

        val captionIconTabs = remember {
            listOf(
                EditsIconTabItem(CaptionsDrawerTab.TEMPLATES, "Templates", "quick_subtitles_tab_0", icon = EditorIcons.Layers),
                EditsIconTabItem(CaptionsDrawerTab.TEXT, "Caption text", "quick_subtitles_tab_1", icon = EditorIcons.Doodle),
                EditsIconTabItem(CaptionsDrawerTab.STYLE, "Caption style", "quick_subtitles_tab_2", icon = EditorIcons.Tune)
            )
        }
        EditsIconTabBar(
            items = captionIconTabs,
            selectedItem = activeTab,
            onSelect = { activeTab = it },
            hapticsEnabled = hapticsEnabled
        )

        when (activeTab) {
            CaptionsDrawerTab.TEMPLATES -> {
                AnimatedSubtitleTemplateCarousel(
                    selectedTemplateId = project.subtitleStyle.templateId,
                    brandKit = project.brandKit,
                    sampleText = activeSubtitleCue?.originalText
                        ?: project.subtitles.firstOrNull()?.originalText
                        ?: "Clean cuts flow fast",
                    onSelectPreset = onApplySubtitlePreset,
                    onEditPresetClick = { preset ->
                        onApplySubtitlePreset(preset)
                        onPausePlayback()
                        onDismissTool()
                        onOpenSubtitlesDrawer()
                    }
                )
            }

            CaptionsDrawerTab.TEXT -> {
                if (project.subtitles.isEmpty()) {
                    Text(
                        text = "No captions yet. Tap Captions above to generate or add cues.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    val editableCue = activeSubtitleCue ?: project.subtitles.first()
                    var cueDraft by remember(editableCue.id, editableCue.originalText) {
                        mutableStateOf(editableCue.originalText)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        project.subtitles.take(12).forEachIndexed { idx, cue ->
                            EditsCustomActionPill(
                                text = "${idx + 1}. ${cue.originalText.take(14)}",
                                selected = cue.id == editableCue.id,
                                onClick = {
                                    onPausePlayback()
                                    onSeekToUs(cue.startUs)
                                },
                                hapticsEnabled = hapticsEnabled,
                                testTag = "quick_subtitle_cue_chip_$idx"
                            )
                        }
                    }
                    OutlinedTextField(
                        value = cueDraft,
                        onValueChange = { nextText ->
                            cueDraft = nextText
                            if (nextText.isNotBlank()) {
                                onUpdateSubtitleCue(
                                    editableCue.id,
                                    nextText,
                                    editableCue.startUs,
                                    editableCue.endUs
                                )
                            }
                        },
                        label = { Text("Edit Caption Text") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("quick_subtitle_text_input")
                    )
                }
            }

            CaptionsDrawerTab.STYLE -> {
                StudioCaptionQuickStylePanel(
                    style = project.subtitleStyle,
                    hapticsEnabled = hapticsEnabled,
                    onUpdateStyle = onUpdateSubtitleStyle,
                    onOpenFullCaptionsDrawer = {
                        onPausePlayback()
                        onDismissTool()
                        onOpenSubtitlesDrawer()
                    }
                )
            }
        }
    }
}


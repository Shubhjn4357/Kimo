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
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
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
import com.kimo.core.model.CanvasBackgroundSpec
import com.kimo.core.model.ChromaKeySpec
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
import com.kimo.core.model.EditorProject
import com.kimo.core.model.ImageMaskShape
import com.kimo.core.model.KenBurnsPreset
import com.kimo.core.model.KeyframeProperty
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import com.kimo.core.model.NoiseCleanPreset
import com.kimo.core.model.ProjectLinkSpec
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
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.components.StudioExpressiveButtonGroup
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
                    onClick = onUploadMediaClick,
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
    doodleDraftStrokes: List<DoodleStrokeSpec>,
    doodleColorHex: Long,
    doodleStrokeWidthNorm: Float,
    doodleBrushStyle: DoodleBrushStyle,
    doodleOpacity: Float,
    doodleAnimation: DoodleAnimationType,
    doodleAnimationSpeed: Float,
    doodleLoopAnimation: Boolean,
    doodleEditClipId: String?,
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
    onUpdateColorGrade: (ColorGradeSpec) -> Unit,
    onApplyColorGradeToAllClips: (ColorGradeSpec) -> Unit,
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
    trackingProgressByClipId: Map<String, Float> = emptyMap(),
    onToggleMotionTrackReticle: (Boolean) -> Unit = {},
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
    onRemovePrivacyRegion: (String) -> Unit = {}
) {
    val view = LocalView.current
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
        }

        StudioToolOption.EDIT_TEXT -> {
            val isTextSelected = selectedTrackType == TrackType.TEXT && selectedClip != null
            if (isTextSelected) {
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
                    StudioPrimaryPillButton(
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
                        onPausePlayback()
                        onDismissTool()
                        onOpenAiAnalyzeDrawer()
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "motion_open_ai_analyze_button"
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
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
            Spacer(modifier = Modifier.height(8.dp))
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
                onPreviewMotionClip = onStartPreviewClipPlayback
            )
        }

        StudioToolOption.CUT -> {
            var showAdvancedCutTools by rememberSaveable { mutableStateOf(false) }
            var showSpeedCurve by rememberSaveable(selectedClip?.id) {
                mutableStateOf(selectedClip?.speedRampPoints?.isNotEmpty() == true)
            }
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
                    enabled = totalDurationUs > 0L,
                    onClick = {
                        onPausePlayback()
                        onSplitAtPlayhead(playheadUs)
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
                    enabled = totalDurationUs > 0L,
                    onClick = {
                        onPausePlayback()
                        onInsertFreezeFrameAtPlayhead(playheadUs)
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "studio_action_freeze_frame"
                )
                val activeRevProgress = selectedClip?.let { reversingProgressByClipId[it.id] }
                val reverseBtnLabel = when {
                    activeRevProgress != null -> "Rev ${(activeRevProgress * 100f).roundToInt().coerceIn(0, 100)}%"
                    selectedClip?.isReversed == true -> "Reversed"
                    else -> "Reverse"
                }
                StudioBorderlessButton(
                    text = reverseBtnLabel,
                    leadingIcon = AppIcons.Refresh,
                    selected = selectedClip?.isReversed == true || activeRevProgress != null,
                    enabled = selectedClip != null && !selectedClip.isFreezeFrame,
                    onClick = {
                        onPausePlayback()
                        onToggleReverseSelectedClip()
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "studio_action_reverse_clip"
                )
                if (project.tracks.any { it.type == TrackType.VIDEO && it.clips.isNotEmpty() }) {
                    StudioBorderlessButton(
                        text = "Extract Audio",
                        leadingIcon = AudioIcons.MusicNote,
                        onClick = {
                            onPausePlayback()
                            onExtractAudioFromVideo()
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "studio_action_extract_audio"
                    )
                }
                StudioBorderlessButton(
                    text = "-1F",
                    leadingIcon = AppIcons.ChevronLeft,
                    onClick = {
                        onPausePlayback()
                        onSeekToUs(onStepFrames(-1))
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "studio_step_back_button"
                )
                StudioBorderlessButton(
                    text = "+1F",
                    leadingIcon = AppIcons.ChevronRight,
                    onClick = {
                        onPausePlayback()
                        onSeekToUs(onStepFrames(1))
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "studio_step_forward_button"
                )
                StudioBorderlessButton(
                    text = if (showAdvancedCutTools) "Less" else "More",
                    leadingIcon = if (showAdvancedCutTools) AppIcons.ExpandLess else AppIcons.More,
                    selected = showAdvancedCutTools,
                    onClick = { showAdvancedCutTools = !showAdvancedCutTools },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "studio_cut_more_toggle"
                )
            }

            AnimatedVisibility(visible = showAdvancedCutTools) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StudioBorderlessButton(
                        text = "Copy FX",
                        leadingIcon = AppIcons.Copy,
                        enabled = selectedClip != null || effectiveVisualClip != null,
                        onClick = onCopyClipAttributes,
                        hapticsEnabled = hapticsEnabled,
                        testTag = "studio_cut_copy_fx_button"
                    )
                    if (hasCopiedAttributes) {
                        StudioBorderlessButton(
                            text = "Paste FX",
                            leadingIcon = AppIcons.Sparkle,
                            selected = true,
                            onClick = onOpenPasteAttributes,
                            hapticsEnabled = hapticsEnabled,
                            testTag = "studio_cut_paste_fx_button"
                        )
                    }
                    StudioBorderlessButton(
                        text = "Smart Cuts",
                        leadingIcon = AppIcons.Sparkle,
                        onClick = {
                            onPausePlayback()
                            onDismissTool()
                            onOpenAiAnalyzeDrawer()
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "cut_open_ai_analyze_button"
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
                        text = "Detect Beats",
                        leadingIcon = AudioIcons.Waveform,
                        enabled = selectedClip != null || totalDurationUs > 0L,
                        onClick = { onDetectBeatsForSelectedClip(0.55f) },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "studio_action_detect_beats"
                    )
                    StudioBorderlessButton(
                        text = "Split Beat",
                        leadingIcon = EditorIcons.Split,
                        enabled = totalDurationUs > 0L,
                        onClick = {
                            onPausePlayback()
                            onSplitClipAtNextBeat(playheadUs)
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "studio_action_split_next_beat"
                    )
                }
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
                        selectedItem = speedOptions.minByOrNull { abs(it - selectedClip.speed) } ?: 1.0f,
                        labelFor = { "${it}x" },
                        onSelect = onUpdateSelectedClipSpeed,
                        hapticsEnabled = hapticsEnabled,
                        testTagPrefix = "studio_clip_speed"
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    StudioSelectableChip(
                        label = "Curve",
                        selected = showSpeedCurve || selectedClip.speedRampPoints.isNotEmpty(),
                        onClick = { showSpeedCurve = !showSpeedCurve },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "studio_speed_curve_toggle"
                    )
                }

                AnimatedVisibility(visible = showSpeedCurve) {
                    val rampPresets = remember {
                        listOf(
                            "Normal" to emptyList(),
                            "Hero Slow-Mo" to listOf(
                                SpeedRampPoint(0f, 2.4f),
                                SpeedRampPoint(0.32f, 0.4f),
                                SpeedRampPoint(0.68f, 0.4f),
                                SpeedRampPoint(1f, 2.2f)
                            ),
                            "Fast Flash" to listOf(
                                SpeedRampPoint(0f, 1.0f),
                                SpeedRampPoint(0.5f, 3.5f),
                                SpeedRampPoint(1f, 1.0f)
                            ),
                            "Beat Drop" to listOf(
                                SpeedRampPoint(0f, 0.5f),
                                SpeedRampPoint(0.45f, 3.0f),
                                SpeedRampPoint(0.72f, 0.45f),
                                SpeedRampPoint(1f, 1.4f)
                            ),
                            "Jump Cut" to listOf(
                                SpeedRampPoint(0f, 3.6f),
                                SpeedRampPoint(0.4f, 0.5f),
                                SpeedRampPoint(0.6f, 0.5f),
                                SpeedRampPoint(1f, 3.6f)
                            )
                        )
                    }
                    val activeRampName = selectedClip.speedRampPresetName ?: "Normal"
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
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
                                SpeedRampPoint(0f, selectedClip.speed),
                                SpeedRampPoint(1f, selectedClip.speed)
                            )
                        }
                        val curveTint = MaterialTheme.colorScheme.primary
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            val midY = size.height * (1f - (1f - 0.25f) / 3.75f)
                            drawLine(
                                color = curveTint.copy(alpha = 0.22f),
                                start = Offset(0f, midY),
                                end = Offset(size.width, midY),
                                strokeWidth = 1.dp.toPx()
                            )
                            val path = Path()
                            drawPoints.forEachIndexed { i, pt ->
                                val x = pt.positionFraction.coerceIn(0f, 1f) * size.width
                                val normY = ((pt.speedMultiplier - 0.25f) / 3.75f).coerceIn(0f, 1f)
                                val y = size.height * (1f - normY)
                                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                            }
                            drawPath(
                                path = path,
                                color = curveTint,
                                style = Stroke(width = 2.2.dp.toPx())
                            )
                            drawPoints.forEach { pt ->
                                val x = pt.positionFraction.coerceIn(0f, 1f) * size.width
                                val normY = ((pt.speedMultiplier - 0.25f) / 3.75f).coerceIn(0f, 1f)
                                val y = size.height * (1f - normY)
                                drawCircle(color = curveTint, radius = 3.5.dp.toPx(), center = Offset(x, y))
                            }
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
                    onCompareBeforeChange = onColorCompareBeforeChange,
                    onBeginEdit = onBeginTransformEdit,
                    onUpdateColorGrade = onUpdateColorGrade,
                    onApplyToAllClips = onApplyColorGradeToAllClips,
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
                    onOpenPasteAttributes = onOpenPasteAttributes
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
                StudioBorderlessButton(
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
            StudioSettingSwitchRow(
                title = "Auto Noise Clean & Speech Boost",
                leadingIcon = AudioIcons.Waveform,
                leadingIconTint = KimoDesign.colors.trackAudio,
                checked = noiseCleanEnabled,
                onCheckedChange = { checked ->
                    onNoiseCleanChange(checked, noisePreset)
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
                        onNoiseCleanChange(true, preset)
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTagPrefix = "studio_noise_preset"
                )
            }
            var showMoreAudioTools by rememberSaveable { mutableStateOf(false) }
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StudioBorderlessButton(
                    text = "Mixer & AI",
                    leadingIcon = AudioIcons.Waveform,
                    selected = true,
                    onClick = {
                        onPausePlayback()
                        onDismissTool()
                        onOpenAudioDrawer(AudioStudioTab.DENOISE)
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "audio_open_mixer_voiceover_button"
                )
                StudioBorderlessButton(
                    text = "Record Mic",
                    leadingIcon = AudioIcons.Voiceover,
                    onClick = {
                        onPausePlayback()
                        onDismissTool()
                        onOpenVoiceoverRecordBar()
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "audio_open_record_voiceover_button"
                )
                StudioBorderlessButton(
                    text = "Music & SFX",
                    leadingIcon = AudioIcons.MusicNote,
                    onClick = {
                        onPausePlayback()
                        onDismissTool()
                        onOpenSoundLibrary(null)
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "audio_open_sound_library_button"
                )
                StudioBorderlessButton(
                    text = if (project.subtitles.isEmpty()) "Captions" else "Captions (${project.subtitles.size})",
                    leadingIcon = EditorIcons.Subtitles,
                    selected = project.subtitles.isNotEmpty(),
                    onClick = {
                        onPausePlayback()
                        onDismissTool()
                        onOpenSubtitlesDrawer()
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "audio_open_subtitles_button"
                )
                StudioBorderlessButton(
                    text = if (showMoreAudioTools) "Less" else "More",
                    leadingIcon = if (showMoreAudioTools) AppIcons.ExpandLess else AppIcons.More,
                    selected = showMoreAudioTools,
                    onClick = { showMoreAudioTools = !showMoreAudioTools },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "audio_more_tools_toggle"
                )
            }
            AnimatedVisibility(visible = showMoreAudioTools) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StudioBorderlessButton(
                        text = "Remove Fillers",
                        leadingIcon = EditorIcons.Effects,
                        onClick = {
                            onPausePlayback()
                            onDismissTool()
                            onOpenFillerRemovalDrawer()
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "audio_open_filler_removal_button"
                    )
                    if (project.tracks.any { it.type == TrackType.VIDEO && it.clips.isNotEmpty() }) {
                        StudioBorderlessButton(
                            text = "Extract Audio",
                            leadingIcon = AudioIcons.Waveform,
                            selected = selectedTrackType == TrackType.VIDEO,
                            onClick = {
                                onPausePlayback()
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
                            onPausePlayback()
                            onSplitClipAtNextBeat(playheadUs)
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "audio_split_beat_button"
                    )
                }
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
                        onSplitAtPlayhead(playheadUs)
                    },
                    onReplaceAudio = {
                        onPausePlayback()
                        onOpenSoundLibrary(selectedClip.id)
                    },
                    onResetAudioFx = {
                        onBeginTransformEdit()
                        onUpdateAudioEnhancement(AudioEnhancementSpec())
                        onUpdateSelectedClipSpeed(1.0f)
                    },
                    isEnvelopeEditMode = isAudioEnvelopeEditMode,
                    onToggleEnvelopeEditMode = onToggleAudioEnvelopeEditMode,
                    onApplyAutoDuckingEnvelope = onApplyAutoDuckingEnvelope,
                    onClearVolumeEnvelope = onClearVolumeEnvelope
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
                StudioBorderlessButton(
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
                StudioBorderlessButton(
                    text = "+ Inline on Row",
                    leadingIcon = MediaIcons.Gallery,
                    onClick = {
                        onDismissTool()
                        onOpenBulkUploadInline(selectedTrackId)
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "layers_import_media_button"
                )
                StudioBorderlessButton(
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
                            onPausePlayback()
                            onDismissTool()
                            onOpenSubtitlesDrawer()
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
                    onPausePlayback()
                    onDismissTool()
                    onOpenSubtitlesDrawer()
                }
            )
            Spacer(modifier = Modifier.height(10.dp))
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

package com.kimo.features.studio

import android.graphics.Bitmap
import android.graphics.ColorMatrix as AndroidColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.Shader
import android.net.Uri
import android.os.Build
import androidx.annotation.OptIn
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import com.kimo.design.components.LocalStudioBorderless
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.launch
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.foundation.clickable
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import coil.compose.AsyncImage
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import com.kimo.core.model.SubtitleCue
import com.kimo.core.model.TrackType
import com.kimo.core.model.TransformSpec
import com.kimo.core.motion.MotionCurveEvaluator
import com.kimo.core.subtitles.SubtitleStyleEngine
import com.kimo.core.subtitles.SubtitleVerticalPlacement
import com.kimo.core.timeline.TimelineEngine
import com.kimo.core.translation.SubtitleDisplayMode
import com.kimo.design.tokens.KimoDesign
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoSpacing
import androidx.compose.ui.zIndex
import java.io.File
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

data class CanvasLayerClip(
    val trackId: String,
    val trackType: TrackType,
    val clip: EditorClip,
    val asset: MediaAsset?
)

/**
 * Explicit visual compositing & interaction hierarchy on the Studio Canvas (top -> bottom).
 * Ensures gestures on captions, text, overlays, or behind-subject depth text never accidentally
 * drag or zoom the background video layer underneath.
 */
internal sealed class CanvasInteractiveTarget {
    abstract val id: String
    abstract val label: String
    abstract val badgeText: String
    abstract val isForeground: Boolean

    data class SubtitleTarget(val trackId: String?, val clipId: String?) : CanvasInteractiveTarget() {
        override val id: String = "canvas_target_subtitle"
        override val label: String = "Caption"
        override val badgeText: String = "CAPTION"
        override val isForeground: Boolean = true
    }

    data class TextTarget(val layer: CanvasLayerClip) : CanvasInteractiveTarget() {
        override val id: String = "canvas_target_clip_${layer.clip.id}"
        override val label: String = layer.clip.label.ifBlank { "Text" }.take(20)
        override val badgeText: String = "TEXT"
        override val isForeground: Boolean = true
    }

    data class OverlayTarget(val layer: CanvasLayerClip) : CanvasInteractiveTarget() {
        override val id: String = "canvas_target_clip_${layer.clip.id}"
        override val label: String = layer.clip.label.ifBlank {
            if (layer.clip.doodleSpec != null) {
                "Doodle"
            } else {
                when (layer.trackType) {
                    TrackType.STICKER -> "Sticker"
                    TrackType.GRAPHIC -> "Graphic"
                    TrackType.IMAGE -> "Photo"
                    else -> "Overlay"
                }
            }
        }.take(20)
        override val badgeText: String = if (layer.clip.doodleSpec != null) {
            "DOODLE"
        } else {
            when (layer.trackType) {
                TrackType.STICKER -> "STICKER"
                TrackType.GRAPHIC -> "GRAPHIC"
                TrackType.IMAGE -> "PHOTO"
                else -> "OVERLAY"
            }
        }
        override val isForeground: Boolean = true
    }

    data class VisualElementTarget(val element: com.kimo.core.visualelements.VisualElement) : CanvasInteractiveTarget() {
        override val id: String = "canvas_target_visual_${element.id}"
        override val label: String = element.text.ifBlank { element.type.label }.take(20)
        override val badgeText: String = element.type.label.uppercase().take(10)
        override val isForeground: Boolean = true
    }

    data object DepthTitleTarget : CanvasInteractiveTarget() {
        override val id: String = "canvas_target_depth_title"
        override val label: String = "Depth Title"
        override val badgeText: String = "DEPTH"
        override val isForeground: Boolean = true
    }

    data class BaseVideoTarget(val layer: CanvasLayerClip) : CanvasInteractiveTarget() {
        override val id: String = "canvas_target_clip_${layer.clip.id}"
        override val label: String = "Background Video"
        override val badgeText: String = "VIDEO"
        override val isForeground: Boolean = false
    }
}

@OptIn(UnstableApi::class)
@Composable
fun StudioInteractiveCanvas(
    project: EditorProject,
    player: Player?,
    hasPlayableComposition: Boolean,
    playheadUs: Long,
    activeAsset: MediaAsset?,
    selectedTrackId: String?,
    selectedClipId: String?,
    activeSubtitleCue: SubtitleCue?,
    subtitleDisplayMode: SubtitleDisplayMode,
    thumbnailsByAssetId: Map<String, List<String>>,
    hapticsEnabled: Boolean,
    onSelectClip: (trackId: String?, clipId: String?) -> Unit,
    onBeginTransformEdit: () -> Unit,
    onUpdateTransform: (TransformSpec, Boolean) -> Unit,
    onResetTransform: () -> Unit,
    onDeleteAsset: (trackId: String, clipId: String) -> Unit,
    isFullscreen: Boolean = false,
    onFloatingKeyframe: () -> Unit = {},
    onFloatingReplace: () -> Unit = {},
    onFloatingDuplicate: () -> Unit = {},
    onFloatingToggleLock: (String) -> Unit = {},
    onFloatingMore: () -> Unit = {},
    onFloatingEditText: () -> Unit = {},
    onFloatingStyleText: () -> Unit = {},
    onFloatingAnimateLayer: () -> Unit = {},
    onFloatingPositionLayer: () -> Unit = {},
    colorCompareBefore: Boolean = false,
    isPlaying: Boolean = false,
    isScrubbing: Boolean = false,
    isDoodleDrawMode: Boolean = false,
    draftDoodleSpec: com.kimo.core.model.DoodleLayerSpec? = null,
    activeDraftStroke: com.kimo.core.model.DoodleStrokeSpec? = null,
    onDoodleDragStart: ((Float, Float) -> Unit)? = null,
    onDoodleDragMove: ((Float, Float) -> Unit)? = null,
    onDoodleDragEnd: (() -> Unit)? = null,
    doodleReplayEpoch: Int = 0,
    showSafeZoneOverlay: Boolean = false,
    onAssetDragActiveChanged: (Boolean) -> Unit = {},
    onHoldCompareOriginalChanged: ((Boolean) -> Unit)? = null,
    isMaskEditMode: Boolean = false,
    isChromaEyedropperActive: Boolean = false,
    onUpdateVideoMask: ((com.kimo.core.model.VideoMaskSpec, Boolean) -> Unit)? = null,
    onToggleMaskKeyframe: (() -> Unit)? = null,
    onSampleChromaColor: ((Long, Boolean) -> Unit)? = null,
    onDismissChromaEyedropper: (() -> Unit)? = null,
    showFloatingScopes: Boolean = false,
    floatingScopeMode: com.kimo.core.color.FloatingScopeMode = com.kimo.core.color.FloatingScopeMode.WAVEFORM,
    onCycleFloatingScopeMode: ((com.kimo.core.color.FloatingScopeMode) -> Unit)? = null,
    onDismissFloatingScopes: (() -> Unit)? = null,
    isHslCanvasTouchActive: Boolean = false,
    selectedHslBand: com.kimo.core.model.HslColorBand = com.kimo.core.model.HslColorBand.RED,
    onSelectHslBand: ((com.kimo.core.model.HslColorBand) -> Unit)? = null,
    onUpdateHslBandFromCanvas: ((com.kimo.core.model.HslColorBand, com.kimo.core.model.HslBandAdjustment, Boolean) -> Unit)? = null,
    onDismissHslCanvasTouch: (() -> Unit)? = null,
    isMotionTrackMode: Boolean = false,
    trackingReticleDraft: TrackingReticleDraft = TrackingReticleDraft(),
    trackingProgress: Float? = null,
    onTrackingReticleChange: ((TrackingReticleDraft) -> Unit)? = null,
    onStartMotionTrack: ((TrackingReticleDraft) -> Unit)? = null,
    onDismissMotionTrack: (() -> Unit)? = null,
    isPrivacyBlurEditMode: Boolean = false,
    selectedPrivacyBlurRegionId: String? = null,
    onSelectPrivacyBlurRegion: ((String) -> Unit)? = null,
    onUpdatePrivacyBlurRegion: ((com.kimo.core.model.PrivacyBlurRegion, Boolean) -> Unit)? = null,
    onTrackPrivacyBlurRegion: ((com.kimo.core.model.PrivacyBlurRegion) -> Unit)? = null,
    onDismissPrivacyBlurEdit: (() -> Unit)? = null,
    autoReframeProgress: Float? = null,
    onQuickAutoReframe: (() -> Unit)? = null,
    slipPreview: TimelineEngine.SlipPreviewState? = null,
    slidePreview: TimelineEngine.SlidePreviewState? = null,
    isAudioEnvelopeEditMode: Boolean = false,
    isCompoundMultiSelectMode: Boolean = false,
    multiSelectedCount: Int = 0,
    onResetChromaKey: (() -> Unit)? = null,
    onResetMotionTrack: (() -> Unit)? = null,
    onResetPrivacyBlur: (() -> Unit)? = null,
    onResetHslBandTouch: (() -> Unit)? = null,
    onResetVideoMask: (() -> Unit)? = null,
    onDismissMaskEdit: (() -> Unit)? = null,
    onResetDoodleDraw: (() -> Unit)? = null,
    onDismissDoodleDraw: (() -> Unit)? = null,
    onResetAudioEnvelope: (() -> Unit)? = null,
    onDismissAudioEnvelope: (() -> Unit)? = null,
    onResetCompoundMultiSelect: (() -> Unit)? = null,
    onDismissCompoundMultiSelect: (() -> Unit)? = null,
    aiOverlayState: CanvasAiOverlayState = CanvasAiOverlayState(),
    onCancelAiOverlay: () -> Unit = {},
    isDepthTitleEditMode: Boolean = false,
    selectedDepthTextId: String? = null,
    onSelectDepthText: ((String?) -> Unit)? = null,
    onRemoveDepthTypography: ((String) -> Unit)? = null,
    onUpdateDepthTypography: ((com.kimo.core.model.DepthTypographySpec) -> Unit)? = null,
    isVisualPropsEditMode: Boolean = false,
    selectedVisualElementId: String? = null,
    onSelectVisualElement: ((String?) -> Unit)? = null,
    onUpdateVisualElements: ((List<com.kimo.core.visualelements.VisualElement>, String) -> Unit)? = null,
    onUpdateSubtitleStyle: ((com.kimo.core.model.SubtitleStyleSpec) -> Unit)? = null,
    isScreenDemoFocusPickMode: Boolean = false,
    onScreenDemoCanvasTap: ((Float, Float) -> Unit)? = null,
    isManualCutoutBrushMode: Boolean = false,
    cutoutBrushIsAdd: Boolean = true,
    cutoutBrushRadiusNorm: Float = 0.065f,
    onCommitManualCutoutStroke: ((com.kimo.core.model.CutoutBrushStroke) -> Unit)? = null,
    onCutoutBrushIsAddChange: ((Boolean) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val cutoutMaskEngine = remember(context) {
        com.kimo.core.rendering.SubjectCutoutMaskEngine(context.applicationContext)
    }
    DisposableEffect(cutoutMaskEngine) {
        onDispose {
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                cutoutMaskEngine.releaseRetriever()
            }
        }
    }
    val density = LocalDensity.current
    val ratio = project.width.toFloat() / project.height.toFloat().coerceAtLeast(1f)
    val effectiveProject = remember(project) {
        TimelineEngine.flattenCompoundClipsForPlaybackAndExport(project)
    }
    val assetMap = remember(effectiveProject.assets) { effectiveProject.assets.associateBy { it.id } }

    // Resolve all active visual layers at current playhead in compositing order (bottom -> top)
    val baseVideoLayer = remember(effectiveProject.tracks, assetMap, playheadUs) {
        effectiveProject.tracks
            .filter { it.type == TrackType.VIDEO && it.visible }
            .firstNotNullOfOrNull { track ->
                val active = track.clips.firstOrNull { clip ->
                    val end = clip.timelineStartUs + TimelineEngine.clipDurationUs(clip)
                    playheadUs in clip.timelineStartUs..end
                } ?: track.clips.firstOrNull()
                active?.let { CanvasLayerClip(track.id, track.type, it, assetMap[it.assetId]) }
            }
    }

    val sortedVisualTracksBottomToTop = remember(effectiveProject.tracks) {
        TimelineEngine.sortVisualTracksBottomToTop(effectiveProject.tracks)
    }

    val activeOverlayLayers = remember(sortedVisualTracksBottomToTop, assetMap, playheadUs) {
        sortedVisualTracksBottomToTop
            .filter { it.type.isOverlayVisualTrack && it.visible }
            .flatMap { track ->
                track.clips.filter { clip ->
                    clip.doodleSpec == null &&
                        playheadUs in clip.timelineStartUs..(clip.timelineStartUs + TimelineEngine.clipDurationUs(clip))
                }.map { clip ->
                    CanvasLayerClip(track.id, track.type, clip, assetMap[clip.assetId])
                }
            }
    }

    val activeDoodleLayers = remember(sortedVisualTracksBottomToTop, playheadUs) {
        sortedVisualTracksBottomToTop
            .filter { it.visible }
            .flatMap { track ->
                track.clips.filter { clip ->
                    clip.doodleSpec != null && clip.doodleSpec.strokes.isNotEmpty() &&
                        playheadUs in clip.timelineStartUs..(clip.timelineStartUs + TimelineEngine.clipDurationUs(clip))
                }.map { clip ->
                    CanvasLayerClip(track.id, track.type, clip, null)
                }
            }
    }

    val activeTextLayers = remember(sortedVisualTracksBottomToTop, playheadUs) {
        sortedVisualTracksBottomToTop
            .filter { it.type == TrackType.TEXT && it.visible }
            .flatMap { track ->
                track.clips.filter { clip ->
                    val end = clip.timelineStartUs + TimelineEngine.clipDurationUs(clip)
                    playheadUs in clip.timelineStartUs..end
                }.map { clip ->
                    CanvasLayerClip(track.id, track.type, clip, null)
                }
            }
    }

    val selectedLayer: CanvasLayerClip? = remember(
        project.tracks,
        selectedTrackId,
        selectedClipId,
        assetMap
    ) {
        if (selectedTrackId == null || selectedClipId == null) return@remember null
        val track = project.tracks.firstOrNull { it.id == selectedTrackId } ?: return@remember null
        val clip = track.clips.firstOrNull { it.id == selectedClipId } ?: return@remember null
        CanvasLayerClip(track.id, track.type, clip, assetMap[clip.assetId])
    }

    val isVisualSelection = selectedLayer != null &&
        (selectedLayer.trackType.isVisualTrack || selectedLayer.trackType == TrackType.TEXT || selectedLayer.trackType == TrackType.SUBTITLE)

    // Active subtitle track & clip for layer hierarchy and direct canvas selection
    val subtitleTrackForCanvas = remember(effectiveProject.tracks) {
        effectiveProject.tracks.firstOrNull { it.type == TrackType.SUBTITLE && it.visible }
    }
    val matchingSubtitleClip = remember(subtitleTrackForCanvas, playheadUs) {
        subtitleTrackForCanvas?.clips?.firstOrNull {
            playheadUs in it.timelineStartUs..(it.timelineStartUs + TimelineEngine.clipDurationUs(it))
        } ?: subtitleTrackForCanvas?.clips?.firstOrNull()
    }
    val allDepthItems = remember(project.depthTypography, project.depthTypographyItems) {
        project.effectiveDepthTypographyItems()
    }
    val activeDepthItemsNow = remember(allDepthItems, playheadUs) {
        allDepthItems.filter { ds ->
            val end = ds.endUs.coerceAtLeast(ds.startUs + 500_000L)
            ds.enabled && ds.headline.isNotBlank() && playheadUs in ds.startUs..end
        }
    }
    val activeEditableDepthSpec = remember(allDepthItems, activeDepthItemsNow, selectedDepthTextId, project.depthTypography) {
        allDepthItems.firstOrNull { it.id == selectedDepthTextId }
            ?: activeDepthItemsNow.lastOrNull()
            ?: allDepthItems.firstOrNull()
            ?: project.depthTypography
    }
    val isDepthTitleActiveNow = activeDepthItemsNow.isNotEmpty()

    // Track explicit special foreground canvas selection ("DEPTH_TITLE" or "SUBTITLE")
    var specialCanvasSelection by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(isDepthTitleEditMode) {
        if (isDepthTitleEditMode) {
            specialCanvasSelection = "DEPTH_TITLE"
        } else if (specialCanvasSelection == "DEPTH_TITLE") {
            specialCanvasSelection = null
        }
    }
    LaunchedEffect(selectedLayer?.clip?.id, selectedLayer?.trackType) {
        if (selectedLayer?.trackType == TrackType.SUBTITLE) {
            specialCanvasSelection = "SUBTITLE"
        } else if (selectedLayer != null && specialCanvasSelection != null) {
            specialCanvasSelection = null
        }
    }

    var showLayerHierarchyMenu by remember { mutableStateOf(false) }

    // Smooth 60fps local transform states for clips, captions, and depth title
    var rawTransform by remember {
        mutableStateOf(selectedLayer?.clip?.transform ?: TransformSpec())
    }
    var liveTransform by remember {
        mutableStateOf(selectedLayer?.clip?.transform ?: TransformSpec())
    }
    var activeTransformClipId by remember { mutableStateOf<String?>(null) }
    var isTransforming by remember { mutableStateOf(false) }
    var activeGestureTargetBadge by remember { mutableStateOf<String?>(null) }
    var liveSubtitleStyle by remember { mutableStateOf(project.subtitleStyle) }
    var liveDepthSpec by remember { mutableStateOf(activeEditableDepthSpec) }
    var liveVisualElementOverride by remember { mutableStateOf<com.kimo.core.visualelements.VisualElement?>(null) }
    var pendingClipTransformOverride by remember { mutableStateOf<Pair<String, TransformSpec>?>(null) }
    var isTransformingSpecial by remember { mutableStateOf(false) }

    // Plain mutable map of exact rendered pixel sizes (updated in onSizeChanged, read only on pointer down)
    // so hit-testing matches real component bounds with ZERO extra recompositions during drag.
    val measuredNodeSizesPx = remember { mutableMapOf<String, IntSize>() }

    // Sync only when parent project actually emits new values so gesture release never flashes back 1 frame.
    LaunchedEffect(project.subtitleStyle) {
        if (!isTransformingSpecial) {
            liveSubtitleStyle = project.subtitleStyle
        }
    }
    LaunchedEffect(activeEditableDepthSpec) {
        if (!isTransformingSpecial) {
            liveDepthSpec = activeEditableDepthSpec
        }
    }
    LaunchedEffect(project.visualElements) {
        if (!isTransformingSpecial) {
            liveVisualElementOverride = null
        }
    }

    val latestOnAssetDragActiveChanged by rememberUpdatedState(onAssetDragActiveChanged)
    LaunchedEffect(isTransforming, isTransformingSpecial) {
        latestOnAssetDragActiveChanged(isTransforming || isTransformingSpecial)
    }

    val selectedHasKeyframes = selectedLayer?.clip?.keyframes?.isNotEmpty() == true
    val transformEvalPlayheadUs = if (selectedHasKeyframes) playheadUs else 0L
    LaunchedEffect(
        selectedLayer?.clip?.id,
        selectedLayer?.clip?.transform,
        selectedLayer?.clip?.keyframes,
        transformEvalPlayheadUs
    ) {
        if (!isTransforming) {
            if (selectedLayer != null) {
                val localUs = (transformEvalPlayheadUs - selectedLayer.clip.timelineStartUs).coerceAtLeast(0L)
                val evaluated = MotionCurveEvaluator.evaluateTransformAt(selectedLayer.clip, localUs)
                rawTransform = evaluated
                liveTransform = evaluated
                activeTransformClipId = selectedLayer.clip.id
                pendingClipTransformOverride = null
            } else {
                activeTransformClipId = null
                pendingClipTransformOverride = null
            }
        }
    }

    val latestSelectedLayer by rememberUpdatedState(selectedLayer)
    val latestBaseVideoLayer by rememberUpdatedState(baseVideoLayer)
    val latestIsVisualSelection by rememberUpdatedState(isVisualSelection)
    val latestLiveTransform by rememberUpdatedState(liveTransform)
    val latestPlayheadUs by rememberUpdatedState(playheadUs)
    val latestOnSelectClip by rememberUpdatedState(onSelectClip)
    val latestOnBeginTransformEdit by rememberUpdatedState(onBeginTransformEdit)
    val latestOnUpdateTransform by rememberUpdatedState(onUpdateTransform)
    val latestOnUpdateDepthTypography by rememberUpdatedState(onUpdateDepthTypography)
    val latestOnUpdateSubtitleStyle by rememberUpdatedState(onUpdateSubtitleStyle)
    val latestOnSelectVisualElement by rememberUpdatedState(onSelectVisualElement)
    val latestOnUpdateVisualElements by rememberUpdatedState(onUpdateVisualElements)
    val latestProjectVisualElements by rememberUpdatedState(project.visualElements)
    val latestSelectedVisualElementId by rememberUpdatedState(selectedVisualElementId)
    val latestLiveSubtitleStyle by rememberUpdatedState(liveSubtitleStyle)
    val latestLiveDepthSpec by rememberUpdatedState(liveDepthSpec)
    val latestActiveSubtitleCue by rememberUpdatedState(activeSubtitleCue)
    val latestSubtitleTrack by rememberUpdatedState(subtitleTrackForCanvas)
    val latestMatchingSubClip by rememberUpdatedState(matchingSubtitleClip)
    val latestIsDepthTitleActive by rememberUpdatedState(isDepthTitleActiveNow)
    val latestSpecialSelection by rememberUpdatedState(specialCanvasSelection)

    var showHorizontalGuide by remember { mutableStateOf(false) }
    var showVerticalGuide by remember { mutableStateOf(false) }
    var snappedGuideX by remember { mutableStateOf<Float?>(null) }
    var snappedGuideY by remember { mutableStateOf<Float?>(null) }
    var snappedRotationAngle by remember { mutableStateOf<Int?>(null) }
    var snapshotPushed by remember { mutableStateOf(false) }

    fun effectiveTransformFor(layer: CanvasLayerClip): TransformSpec {
        if (isTransforming && (layer.clip.id == activeTransformClipId || layer.clip.id == selectedClipId)) {
            return liveTransform
        }
        val pending = pendingClipTransformOverride
        if (pending != null && pending.first == layer.clip.id) {
            return pending.second
        }
        if (isTransforming && selectedLayer?.clip?.compoundSpecId != null &&
            layer.clip.id.startsWith("${selectedLayer.clip.id}::")
        ) {
            val baseT = selectedLayer.clip.transform
            val localUs = (playheadUs - layer.clip.timelineStartUs).coerceAtLeast(0L)
            val evaluated = MotionCurveEvaluator.evaluateTransformAt(layer.clip, localUs)
            val dx = liveTransform.translateX - baseT.translateX
            val dy = liveTransform.translateY - baseT.translateY
            val sxRatio = if (abs(baseT.scaleX) > 0.01f) liveTransform.scaleX / baseT.scaleX else 1f
            val syRatio = if (abs(baseT.scaleY) > 0.01f) liveTransform.scaleY / baseT.scaleY else 1f
            val dRot = liveTransform.rotationDegrees - baseT.rotationDegrees
            return evaluated.copy(
                translateX = (evaluated.translateX + dx).coerceIn(-1.0f, 1.0f),
                translateY = (evaluated.translateY + dy).coerceIn(-1.0f, 1.0f),
                scaleX = (evaluated.scaleX * sxRatio).coerceIn(0.15f, 4.0f),
                scaleY = (evaluated.scaleY * syRatio).coerceIn(0.15f, 4.0f),
                rotationDegrees = evaluated.rotationDegrees + dRot
            )
        }
        val localUs = (playheadUs - layer.clip.timelineStartUs).coerceAtLeast(0L)
        return MotionCurveEvaluator.evaluateTransformAt(layer.clip, localUs)
    }

    val playheadMsForVisuals = (playheadUs / 1_000L).coerceAtLeast(0L)
    val activeVisualElementsTopToBottom = remember(
        project.visualElements,
        playheadMsForVisuals,
        liveVisualElementOverride
    ) {
        val baseActive = com.kimo.core.visualelements.VisualElementAnimationEngine
            .activeElementsAt(project.visualElements, playheadMsForVisuals)
            .filter {
                it.type != com.kimo.core.visualelements.VisualElementType.PARTICLE &&
                    it.type != com.kimo.core.visualelements.VisualElementType.FRAME
            }
        baseActive.asReversed().map { raw ->
            val el = if (liveVisualElementOverride?.id == raw.id) liveVisualElementOverride!! else raw
            el to com.kimo.core.visualelements.VisualElementAnimationEngine.evaluateAt(el, playheadMsForVisuals)
        }
    }
    val latestVisualElementsTopToBottom by rememberUpdatedState(activeVisualElementsTopToBottom)

    val activeOverlayLayersTopToBottom = remember(activeOverlayLayers) {
        activeOverlayLayers
            .withIndex()
            .sortedByDescending { (idx, layer) ->
                when (layer.trackType) {
                    TrackType.STICKER, TrackType.GRAPHIC -> 50f + idx
                    else -> 10f + idx
                }
            }
            .map { it.value }
    }

    // Complete deterministic top-to-bottom interactive hierarchy matching rendered zIndex:
    // 1. Caption (Subtitle, z=160) -> 2. Text (z=100+) -> 3. Doodle (z=92+) ->
    // 4. Stickers/Graphics (z=50+) -> 5. Overlays/Photos (z=10+) ->
    // 6. Visual Props/Cards (z=5) -> 7. Depth Title (z=2) -> 8. Background Video (z=1)
    val hitTestLayersTopToBottom = remember(
        activeTextLayers,
        activeDoodleLayers,
        activeOverlayLayersTopToBottom,
        baseVideoLayer,
        playheadUs,
        pendingClipTransformOverride
    ) {
        buildList {
            activeTextLayers.asReversed().forEach { layer ->
                add(layer to effectiveTransformFor(layer))
            }
            activeDoodleLayers.asReversed().forEach { layer ->
                add(layer to effectiveTransformFor(layer))
            }
            activeOverlayLayersTopToBottom.forEach { layer ->
                add(layer to effectiveTransformFor(layer))
            }
            baseVideoLayer?.let { base ->
                add(base to effectiveTransformFor(base))
            }
        }
    }
    val latestHitTestLayers by rememberUpdatedState(hitTestLayersTopToBottom)

    val canvasLayerHierarchy = remember(
        activeSubtitleCue,
        subtitleTrackForCanvas,
        matchingSubtitleClip,
        activeTextLayers,
        activeDoodleLayers,
        activeOverlayLayersTopToBottom,
        activeVisualElementsTopToBottom,
        isDepthTitleActiveNow,
        baseVideoLayer
    ) {
        buildList<CanvasInteractiveTarget> {
            if (activeSubtitleCue != null) {
                add(CanvasInteractiveTarget.SubtitleTarget(subtitleTrackForCanvas?.id, matchingSubtitleClip?.id))
            }
            activeTextLayers.asReversed().forEach { add(CanvasInteractiveTarget.TextTarget(it)) }
            activeDoodleLayers.asReversed().forEach { add(CanvasInteractiveTarget.OverlayTarget(it)) }
            activeOverlayLayersTopToBottom.forEach { add(CanvasInteractiveTarget.OverlayTarget(it)) }
            activeVisualElementsTopToBottom.forEach { (el, _) ->
                add(CanvasInteractiveTarget.VisualElementTarget(el))
            }
            if (isDepthTitleActiveNow) {
                add(CanvasInteractiveTarget.DepthTitleTarget)
            }
            baseVideoLayer?.let { add(CanvasInteractiveTarget.BaseVideoTarget(it)) }
        }
    }

    fun applyGestureTransform(nextRaw: TransformSpec, saveNow: Boolean): TransformSpec {
        val normalizedDeg = normalizeAngleDegrees(nextRaw.rotationDegrees)
        val clampedX = nextRaw.translateX.coerceIn(-1.0f, 1.0f)
        val clampedY = nextRaw.translateY.coerceIn(-1.0f, 1.0f)
        val clampedSx = nextRaw.scaleX.coerceIn(0.20f, 3.5f)
        val clampedSy = nextRaw.scaleY.coerceIn(0.20f, 3.5f)
        val normalizedRaw = nextRaw.copy(
            translateX = clampedX,
            translateY = clampedY,
            scaleX = clampedSx,
            scaleY = clampedSy,
            rotationDegrees = normalizedDeg
        )
        rawTransform = normalizedRaw

        // Crisp center-only magnetic snap (prevents sticky third/edge deadzones trapping drags)
        val centerSnapThreshold = 0.015f
        val snapX = abs(clampedX) <= centerSnapThreshold
        val snapY = abs(clampedY) <= centerSnapThreshold
        val resolvedX = if (snapX) 0f else clampedX
        val resolvedY = if (snapY) 0f else clampedY
        val nextGuideX: Float? = if (snapX) 0f else null
        val nextGuideY: Float? = if (snapY) 0f else null
        val cardinalSnap = snapAngleToCardinal(normalizedDeg, thresholdDeg = 2.5f)

        val finalTransform = normalizedRaw.copy(
            translateX = resolvedX,
            translateY = resolvedY,
            rotationDegrees = cardinalSnap.first
        )
        if ((nextGuideX != null && nextGuideX != snappedGuideX) ||
            (nextGuideY != null && nextGuideY != snappedGuideY) ||
            (cardinalSnap.second != null && cardinalSnap.second != snappedRotationAngle)
        ) {
            KimoHaptics.performSnapTick(view, hapticsEnabled)
        }
        snappedGuideX = nextGuideX
        snappedGuideY = nextGuideY
        showHorizontalGuide = nextGuideX == 0f
        showVerticalGuide = nextGuideY == 0f
        snappedRotationAngle = cardinalSnap.second
        liveTransform = finalTransform
        if (saveNow) {
            latestOnUpdateTransform(finalTransform, true)
        }
        return finalTransform
    }

    fun beginLayerTransform(layer: CanvasLayerClip): TransformSpec {
        val localUs = (latestPlayheadUs - layer.clip.timelineStartUs).coerceAtLeast(0L)
        val evaluated = MotionCurveEvaluator.evaluateTransformAt(layer.clip, localUs)
        if (!isTransforming || activeTransformClipId != layer.clip.id) {
            rawTransform = evaluated
            liveTransform = evaluated
            activeTransformClipId = layer.clip.id
        }
        if (!snapshotPushed) {
            latestOnBeginTransformEdit()
            snapshotPushed = true
        }
        isTransforming = true
        return evaluated
    }

    fun resolveCurrentlySelectedTarget(): CanvasInteractiveTarget? {
        if (latestSpecialSelection == "SUBTITLE" && latestActiveSubtitleCue != null) {
            return CanvasInteractiveTarget.SubtitleTarget(latestSubtitleTrack?.id, latestMatchingSubClip?.id)
        }
        if (latestSpecialSelection == "DEPTH_TITLE" && latestIsDepthTitleActive) {
            return CanvasInteractiveTarget.DepthTitleTarget
        }
        val selVisId = latestSelectedVisualElementId
        if (selVisId != null && latestSpecialSelection == null) {
            val activeVis = latestVisualElementsTopToBottom.firstOrNull { it.first.id == selVisId }?.first
            if (activeVis != null) {
                return CanvasInteractiveTarget.VisualElementTarget(activeVis)
            }
        }
        val sel = latestSelectedLayer ?: return null
        return when (sel.trackType) {
            TrackType.SUBTITLE -> if (latestActiveSubtitleCue != null) {
                CanvasInteractiveTarget.SubtitleTarget(sel.trackId, sel.clip.id)
            } else null
            TrackType.TEXT -> CanvasInteractiveTarget.TextTarget(sel)
            TrackType.VIDEO -> CanvasInteractiveTarget.BaseVideoTarget(sel)
            else -> if (sel.trackType.isVisualTrack) CanvasInteractiveTarget.OverlayTarget(sel) else null
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .pointerInput(Unit) {
                detectTapGestures(onTap = {
                    specialCanvasSelection = null
                    showLayerHierarchyMenu = false
                    latestOnSelectVisualElement?.invoke(null)
                    latestOnSelectClip(null, null)
                })
            },
        contentAlignment = Alignment.Center
    ) {
        val safeRatio = ratio.coerceIn(0.42f, 2.50f)
        val availW = maxWidth.coerceAtLeast(120.dp)
        val availH = maxHeight.coerceAtLeast(120.dp)
        val fitByWidthH = availW / safeRatio
        val (targetCanvasW, targetCanvasH) = if (fitByWidthH <= availH) {
            availW to fitByWidthH
        } else {
            (availH * safeRatio) to availH
        }
        val animatedCanvasW by animateDpAsState(
            targetValue = targetCanvasW.coerceIn(110.dp, availW),
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMedium
            ),
            label = "canvas_auto_width"
        )
        val animatedCanvasH by animateDpAsState(
            targetValue = targetCanvasH.coerceIn(110.dp, availH),
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMedium
            ),
            label = "canvas_auto_height"
        )

        Surface(
            shape = RoundedCornerShape(if (isFullscreen) 10.dp else 14.dp),
            color = KimoDesign.colors.mediaStageBackground,
            modifier = Modifier
                .width(animatedCanvasW)
                .height(animatedCanvasH)
                .clip(RoundedCornerShape(if (isFullscreen) 10.dp else 14.dp))
                .testTag("studio_interactive_canvas")
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    // Unified strict-hierarchy canvas gesture controller:
                    // Priority: 1. Caption -> 2. Text -> 3. Overlay/Sticker -> 4. Depth Title -> 5. Background Video
                    // Supports 1-finger drag, 2-finger pinch-zoom, and 2-finger rotate on EVERY layer type.
                    .pointerInput(isDoodleDrawMode, isMaskEditMode, isChromaEyedropperActive, isScreenDemoFocusPickMode, isManualCutoutBrushMode) {
                        if (isDoodleDrawMode || isMaskEditMode || isChromaEyedropperActive || isScreenDemoFocusPickMode || isManualCutoutBrushMode) return@pointerInput
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            showLayerHierarchyMenu = false
                            val wPx = size.width.toFloat().coerceAtLeast(1f)
                            val hPx = size.height.toFloat().coerceAtLeast(1f)
                            val touchSlop = viewConfiguration.touchSlop

                            val hitsAtDown = hitTestAllCanvasTargets(
                                pointPx = down.position,
                                canvasWidthPx = wPx,
                                canvasHeightPx = hPx,
                                layersTopToBottom = latestHitTestLayers,
                                hasActiveSubtitle = latestActiveSubtitleCue != null,
                                subtitleStyle = latestLiveSubtitleStyle,
                                subtitleTrackId = latestSubtitleTrack?.id,
                                subtitleClipId = latestMatchingSubClip?.id,
                                hasActiveDepthTitle = latestIsDepthTitleActive && latestOnUpdateDepthTypography != null,
                                depthSpec = latestLiveDepthSpec,
                                visualElementsTopToBottom = latestVisualElementsTopToBottom,
                                measuredSizesPx = measuredNodeSizesPx
                            )
                            val hitTargetOnDown = hitsAtDown.firstOrNull()
                            val currentSelectedTarget = resolveCurrentlySelectedTarget()
                            val selectedHitPaddingPx = with(density) { 14.dp.toPx() }
                            val selectedIsTouched = if (currentSelectedTarget != null && currentSelectedTarget.isForeground) {
                                hitTestAllCanvasTargets(
                                    pointPx = down.position,
                                    canvasWidthPx = wPx,
                                    canvasHeightPx = hPx,
                                    layersTopToBottom = latestHitTestLayers,
                                    hasActiveSubtitle = latestActiveSubtitleCue != null,
                                    subtitleStyle = latestLiveSubtitleStyle,
                                    subtitleTrackId = latestSubtitleTrack?.id,
                                    subtitleClipId = latestMatchingSubClip?.id,
                                    hasActiveDepthTitle = latestIsDepthTitleActive && latestOnUpdateDepthTypography != null,
                                    depthSpec = latestLiveDepthSpec,
                                    visualElementsTopToBottom = latestVisualElementsTopToBottom,
                                    measuredSizesPx = measuredNodeSizesPx,
                                    extraHitPadPx = selectedHitPaddingPx
                                ).any { isSameCanvasTarget(it, currentSelectedTarget) }
                            } else {
                                false
                            }

                            // Component-based select & drag hierarchy:
                            // 1. If touching the currently selected foreground component (even tucked behind another edge), drag it.
                            // 2. Otherwise select & drag the topmost visible foreground component under your finger.
                            // 3. Otherwise touch is on open background -> drag Base Video (2-finger pinch keeps selected foreground).
                            var gestureTarget: CanvasInteractiveTarget? = when {
                                selectedIsTouched -> currentSelectedTarget
                                hitTargetOnDown != null && hitTargetOnDown.isForeground -> hitTargetOnDown
                                else -> hitTargetOnDown ?: latestBaseVideoLayer?.let { CanvasInteractiveTarget.BaseVideoTarget(it) }
                            }

                            var pastTouchSlop = false
                            var totalPan = Offset.Zero
                            var totalZoom = 1f
                            var totalRotation = 0f
                            var hadMultiTouch = false
                            var transformed = false

                            // Separate UNSNAPPED raw accumulators per target so magnetic snapping NEVER glues a slow drag to center!
                            var workingClipTransform: TransformSpec? = null
                            var latestCommittedClipTransform: TransformSpec? = null

                            var rawSubX = 0.5f
                            var rawSubY = 0.5f
                            var rawSubRot = 0f
                            var rawSubFontSize = 16f
                            var committedSubtitleStyle: com.kimo.core.model.SubtitleStyleSpec? = null

                            var rawDepthX = 0.5f
                            var rawDepthY = 0.28f
                            var rawDepthRot = 0f
                            var rawDepthScale = 1f
                            var committedDepthSpec: com.kimo.core.model.DepthTypographySpec? = null

                            var rawElX = 0.5f
                            var rawElY = 0.5f
                            var rawElRot = 0f
                            var rawElScale = 1f
                            var baseElForDrag: com.kimo.core.visualelements.VisualElement? = null
                            var committedVisualElement: com.kimo.core.visualelements.VisualElement? = null

                            fun selectAndBeginTarget(target: CanvasInteractiveTarget) {
                                activeGestureTargetBadge = target.badgeText
                                when (target) {
                                    is CanvasInteractiveTarget.SubtitleTarget -> {
                                        latestOnSelectVisualElement?.invoke(null)
                                        specialCanvasSelection = "SUBTITLE"
                                        if (target.trackId != null && target.clipId != null) {
                                            latestOnSelectClip(target.trackId, target.clipId)
                                        }
                                        isTransformingSpecial = true
                                        val s = latestLiveSubtitleStyle
                                        rawSubX = s.horizontalPosition.coerceIn(0.05f, 0.95f)
                                        rawSubY = s.verticalPosition.coerceIn(0.05f, 0.95f)
                                        rawSubRot = s.rotationDegrees.coerceIn(-45f, 45f)
                                        rawSubFontSize = s.fontSizeSp.coerceIn(10f, 36f)
                                        committedSubtitleStyle = s
                                    }
                                    is CanvasInteractiveTarget.DepthTitleTarget -> {
                                        latestOnSelectVisualElement?.invoke(null)
                                        specialCanvasSelection = "DEPTH_TITLE"
                                        isTransformingSpecial = true
                                        val d = latestLiveDepthSpec
                                        rawDepthX = d.horizontalBias.coerceIn(0.05f, 0.95f)
                                        rawDepthY = d.verticalBias.coerceIn(0.05f, 0.95f)
                                        rawDepthRot = d.rotationDegrees.coerceIn(-45f, 45f)
                                        rawDepthScale = d.scaleFactor.coerceIn(0.55f, 1.85f)
                                        committedDepthSpec = d
                                    }
                                    is CanvasInteractiveTarget.VisualElementTarget -> {
                                        specialCanvasSelection = null
                                        latestOnSelectClip(null, null)
                                        latestOnSelectVisualElement?.invoke(target.element.id)
                                        isTransformingSpecial = true
                                        val latestMatch = latestProjectVisualElements.firstOrNull { it.id == target.element.id }
                                            ?: target.element
                                        baseElForDrag = latestMatch
                                        rawElX = latestMatch.x.coerceIn(0.05f, 0.95f)
                                        rawElY = latestMatch.y.coerceIn(0.05f, 0.95f)
                                        rawElRot = latestMatch.rotation
                                        rawElScale = latestMatch.scale.coerceIn(0.35f, 2.8f)
                                        committedVisualElement = latestMatch
                                        liveVisualElementOverride = latestMatch
                                    }
                                    is CanvasInteractiveTarget.TextTarget -> {
                                        latestOnSelectVisualElement?.invoke(null)
                                        specialCanvasSelection = null
                                        if (latestSelectedLayer?.clip?.id != target.layer.clip.id) {
                                            latestOnSelectClip(target.layer.trackId, target.layer.clip.id)
                                        }
                                        workingClipTransform = beginLayerTransform(target.layer)
                                    }
                                    is CanvasInteractiveTarget.OverlayTarget -> {
                                        latestOnSelectVisualElement?.invoke(null)
                                        specialCanvasSelection = null
                                        if (latestSelectedLayer?.clip?.id != target.layer.clip.id) {
                                            latestOnSelectClip(target.layer.trackId, target.layer.clip.id)
                                        }
                                        workingClipTransform = beginLayerTransform(target.layer)
                                    }
                                    is CanvasInteractiveTarget.BaseVideoTarget -> {
                                        latestOnSelectVisualElement?.invoke(null)
                                        specialCanvasSelection = null
                                        if (latestSelectedLayer?.clip?.id != target.layer.clip.id) {
                                            latestOnSelectClip(target.layer.trackId, target.layer.clip.id)
                                        }
                                        workingClipTransform = beginLayerTransform(target.layer)
                                    }
                                }
                            }

                            while (true) {
                                val event = awaitPointerEvent()
                                val pressedCount = event.changes.count { it.pressed }
                                if (pressedCount == 0) break
                                if (pressedCount >= 2 && !hadMultiTouch) {
                                    hadMultiTouch = true
                                    // On 2-finger pinch start, prefer an already-selected foreground layer,
                                    // or hit-test the 2-finger centroid so pinching around small foreground text never grabs Video.
                                    if (!pastTouchSlop && (gestureTarget == null || !gestureTarget.isForeground)) {
                                        if (currentSelectedTarget != null && currentSelectedTarget.isForeground) {
                                            gestureTarget = currentSelectedTarget
                                        } else {
                                            val centroid = event.calculateCentroid(useCurrent = false)
                                            val centroidHit = hitTestCanvasTarget(
                                                pointPx = centroid,
                                                canvasWidthPx = wPx,
                                                canvasHeightPx = hPx,
                                                layersTopToBottom = latestHitTestLayers,
                                                hasActiveSubtitle = latestActiveSubtitleCue != null,
                                                subtitleStyle = latestLiveSubtitleStyle,
                                                subtitleTrackId = latestSubtitleTrack?.id,
                                                subtitleClipId = latestMatchingSubClip?.id,
                                                hasActiveDepthTitle = latestIsDepthTitleActive && latestOnUpdateDepthTypography != null,
                                                depthSpec = latestLiveDepthSpec,
                                                visualElementsTopToBottom = latestVisualElementsTopToBottom,
                                                measuredSizesPx = measuredNodeSizesPx
                                            )
                                            if (centroidHit != null && centroidHit.isForeground) {
                                                gestureTarget = centroidHit
                                            }
                                        }
                                    }
                                }

                                val panChange = event.calculatePan()
                                val zoomChange = event.calculateZoom()
                                val rotationChange = event.calculateRotation()

                                if (!pastTouchSlop) {
                                    totalPan += panChange
                                    totalZoom *= zoomChange
                                    totalRotation += rotationChange
                                    val movedPx = hypot(totalPan.x.toDouble(), totalPan.y.toDouble()).toFloat()
                                    val zoomedEnough = abs(1f - totalZoom) > 0.015f
                                    val rotatedEnough = abs(totalRotation) > 1.2f
                                    if (movedPx > touchSlop || zoomedEnough || rotatedEnough || hadMultiTouch) {
                                        pastTouchSlop = true
                                        gestureTarget?.let { selectAndBeginTarget(it) }
                                    }
                                }

                                if (pastTouchSlop) {
                                    val target = gestureTarget
                                    if (target != null && (panChange != Offset.Zero || zoomChange != 1f || rotationChange != 0f)) {
                                        transformed = true
                                        when (target) {
                                            is CanvasInteractiveTarget.SubtitleTarget -> {
                                                rawSubX = (rawSubX + panChange.x / wPx).coerceIn(0.05f, 0.95f)
                                                rawSubY = (rawSubY + panChange.y / hPx).coerceIn(0.05f, 0.95f)
                                                rawSubRot = (rawSubRot + rotationChange).coerceIn(-45f, 45f)
                                                rawSubFontSize = (rawSubFontSize * zoomChange).coerceIn(10f, 36f)
                                                val snapX = abs(rawSubX - 0.5f) < 0.015f
                                                val snapY = abs(rawSubY - 0.5f) < 0.015f
                                                val snapRot = abs(rawSubRot) < 2.5f
                                                val nextGuideX = if (snapX) 0f else null
                                                val nextGuideY = if (snapY) 0f else null
                                                val nextSnapRot = if (snapRot) 0 else null
                                                if ((nextGuideX != null && nextGuideX != snappedGuideX) ||
                                                    (nextGuideY != null && nextGuideY != snappedGuideY) ||
                                                    (nextSnapRot != null && nextSnapRot != snappedRotationAngle)
                                                ) {
                                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                                }
                                                val nextStyle = latestLiveSubtitleStyle.copy(
                                                    horizontalPosition = if (snapX) 0.5f else rawSubX,
                                                    verticalPosition = if (snapY) 0.5f else rawSubY,
                                                    fontSizeSp = rawSubFontSize,
                                                    rotationDegrees = if (snapRot) 0f else rawSubRot
                                                )
                                                committedSubtitleStyle = nextStyle
                                                liveSubtitleStyle = nextStyle
                                                snappedGuideX = nextGuideX
                                                snappedGuideY = nextGuideY
                                                showHorizontalGuide = nextGuideX == 0f
                                                showVerticalGuide = nextGuideY == 0f
                                                snappedRotationAngle = nextSnapRot
                                            }
                                            is CanvasInteractiveTarget.DepthTitleTarget -> {
                                                rawDepthX = (rawDepthX + panChange.x / wPx).coerceIn(0.05f, 0.95f)
                                                rawDepthY = (rawDepthY + panChange.y / hPx).coerceIn(0.05f, 0.95f)
                                                rawDepthRot = (rawDepthRot + rotationChange).coerceIn(-45f, 45f)
                                                rawDepthScale = (rawDepthScale * zoomChange).coerceIn(0.55f, 1.85f)
                                                val snapX = abs(rawDepthX - 0.5f) < 0.015f
                                                val snapY = abs(rawDepthY - 0.5f) < 0.015f
                                                val snapRot = abs(rawDepthRot) < 2.5f
                                                val nextGuideX = if (snapX) 0f else null
                                                val nextGuideY = if (snapY) 0f else null
                                                val nextSnapRot = if (snapRot) 0 else null
                                                if ((nextGuideX != null && nextGuideX != snappedGuideX) ||
                                                    (nextGuideY != null && nextGuideY != snappedGuideY) ||
                                                    (nextSnapRot != null && nextSnapRot != snappedRotationAngle)
                                                ) {
                                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                                }
                                                val nextDepth = latestLiveDepthSpec.copy(
                                                    horizontalBias = if (snapX) 0.5f else rawDepthX,
                                                    verticalBias = if (snapY) 0.5f else rawDepthY,
                                                    scaleFactor = rawDepthScale,
                                                    rotationDegrees = if (snapRot) 0f else rawDepthRot
                                                )
                                                committedDepthSpec = nextDepth
                                                liveDepthSpec = nextDepth
                                                snappedGuideX = nextGuideX
                                                snappedGuideY = nextGuideY
                                                showHorizontalGuide = nextGuideX == 0f
                                                showVerticalGuide = nextGuideY == 0f
                                                snappedRotationAngle = nextSnapRot
                                            }
                                            is CanvasInteractiveTarget.VisualElementTarget -> {
                                                val base = baseElForDrag ?: target.element
                                                rawElX = (rawElX + panChange.x / wPx).coerceIn(0.05f, 0.95f)
                                                rawElY = (rawElY + panChange.y / hPx).coerceIn(0.05f, 0.95f)
                                                rawElRot = normalizeAngleDegrees(rawElRot + rotationChange)
                                                rawElScale = (rawElScale * zoomChange).coerceIn(0.35f, 2.8f)
                                                val snapX = abs(rawElX - 0.5f) < 0.015f
                                                val snapY = abs(rawElY - 0.5f) < 0.015f
                                                val cardinalSnap = snapAngleToCardinal(rawElRot, thresholdDeg = 2.5f)
                                                val nextGuideX = if (snapX) 0f else null
                                                val nextGuideY = if (snapY) 0f else null
                                                if ((nextGuideX != null && nextGuideX != snappedGuideX) ||
                                                    (nextGuideY != null && nextGuideY != snappedGuideY) ||
                                                    (cardinalSnap.second != null && cardinalSnap.second != snappedRotationAngle)
                                                ) {
                                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                                }
                                                val nextEl = base.copy(
                                                    x = if (snapX) 0.5f else rawElX,
                                                    y = if (snapY) 0.5f else rawElY,
                                                    scale = rawElScale,
                                                    rotation = cardinalSnap.first
                                                )
                                                committedVisualElement = nextEl
                                                liveVisualElementOverride = nextEl
                                                snappedGuideX = nextGuideX
                                                snappedGuideY = nextGuideY
                                                showHorizontalGuide = nextGuideX == 0f
                                                showVerticalGuide = nextGuideY == 0f
                                                snappedRotationAngle = cardinalSnap.second
                                            }
                                            is CanvasInteractiveTarget.TextTarget,
                                            is CanvasInteractiveTarget.OverlayTarget,
                                            is CanvasInteractiveTarget.BaseVideoTarget -> {
                                                val cur = workingClipTransform
                                                if (cur != null) {
                                                    val nextRaw = cur.copy(
                                                        translateX = (cur.translateX + panChange.x / wPx).coerceIn(-1.0f, 1.0f),
                                                        translateY = (cur.translateY + panChange.y / hPx).coerceIn(-1.0f, 1.0f),
                                                        scaleX = (cur.scaleX * zoomChange).coerceIn(0.20f, 3.5f),
                                                        scaleY = (cur.scaleY * zoomChange).coerceIn(0.20f, 3.5f),
                                                        rotationDegrees = normalizeAngleDegrees(cur.rotationDegrees + rotationChange)
                                                    )
                                                    workingClipTransform = nextRaw
                                                    latestCommittedClipTransform = applyGestureTransform(nextRaw, saveNow = false)
                                                }
                                            }
                                        }
                                    }
                                    event.changes.forEach { change ->
                                        if (change.pressed) change.consume()
                                    }
                                }
                            }

                            if (transformed || isTransforming || isTransformingSpecial || snapshotPushed) {
                                when (gestureTarget) {
                                    is CanvasInteractiveTarget.SubtitleTarget -> {
                                        committedSubtitleStyle?.let { finalSub ->
                                            liveSubtitleStyle = finalSub
                                            latestOnUpdateSubtitleStyle?.invoke(finalSub)
                                        }
                                    }
                                    is CanvasInteractiveTarget.DepthTitleTarget -> {
                                        committedDepthSpec?.let { finalDepth ->
                                            liveDepthSpec = finalDepth
                                            latestOnUpdateDepthTypography?.invoke(finalDepth)
                                        }
                                    }
                                    is CanvasInteractiveTarget.VisualElementTarget -> {
                                        val finalEl = committedVisualElement
                                        if (finalEl != null && transformed) {
                                            liveVisualElementOverride = finalEl
                                            val nextList = latestProjectVisualElements.map {
                                                if (it.id == finalEl.id) finalEl else it
                                            }
                                            latestOnUpdateVisualElements?.invoke(nextList, "Moved prop")
                                        } else {
                                            liveVisualElementOverride = null
                                        }
                                    }
                                    else -> {
                                        val finalToCommit = latestCommittedClipTransform ?: latestLiveTransform
                                        val committedClipId = activeTransformClipId
                                        if (isTransforming) {
                                            if (committedClipId != null) {
                                                pendingClipTransformOverride = committedClipId to finalToCommit
                                            }
                                            latestOnUpdateTransform(finalToCommit, true)
                                        }
                                    }
                                }
                                isTransforming = false
                                isTransformingSpecial = false
                                activeGestureTargetBadge = null
                                snapshotPushed = false
                                showHorizontalGuide = false
                                showVerticalGuide = false
                                snappedGuideX = null
                                snappedGuideY = null
                                snappedRotationAngle = null
                                activeTransformClipId = null
                            } else if (!hadMultiTouch && !pastTouchSlop) {
                                // Clean single-finger tap selects the topmost hit target in strict hierarchy
                                val hit = hitTargetOnDown
                                if (hit != null) {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    when (hit) {
                                        is CanvasInteractiveTarget.SubtitleTarget -> {
                                            latestOnSelectVisualElement?.invoke(null)
                                            if (latestSpecialSelection == "SUBTITLE") {
                                                specialCanvasSelection = null
                                                latestOnSelectClip(null, null)
                                            } else {
                                                specialCanvasSelection = "SUBTITLE"
                                                if (hit.trackId != null && hit.clipId != null) {
                                                    latestOnSelectClip(hit.trackId, hit.clipId)
                                                }
                                            }
                                        }
                                        is CanvasInteractiveTarget.DepthTitleTarget -> {
                                            latestOnSelectVisualElement?.invoke(null)
                                            if (latestSpecialSelection == "DEPTH_TITLE") {
                                                specialCanvasSelection = null
                                            } else {
                                                specialCanvasSelection = "DEPTH_TITLE"
                                                latestOnSelectClip(null, null)
                                            }
                                        }
                                        is CanvasInteractiveTarget.VisualElementTarget -> {
                                            specialCanvasSelection = null
                                            latestOnSelectClip(null, null)
                                            if (latestSelectedVisualElementId == hit.element.id) {
                                                latestOnSelectVisualElement?.invoke(null)
                                            } else {
                                                latestOnSelectVisualElement?.invoke(hit.element.id)
                                            }
                                        }
                                        is CanvasInteractiveTarget.TextTarget -> {
                                            latestOnSelectVisualElement?.invoke(null)
                                            specialCanvasSelection = null
                                            if (latestSelectedLayer?.clip?.id == hit.layer.clip.id) {
                                                latestOnSelectClip(null, null)
                                            } else {
                                                latestOnSelectClip(hit.layer.trackId, hit.layer.clip.id)
                                            }
                                        }
                                        is CanvasInteractiveTarget.OverlayTarget -> {
                                            latestOnSelectVisualElement?.invoke(null)
                                            specialCanvasSelection = null
                                            if (latestSelectedLayer?.clip?.id == hit.layer.clip.id) {
                                                latestOnSelectClip(null, null)
                                            } else {
                                                latestOnSelectClip(hit.layer.trackId, hit.layer.clip.id)
                                            }
                                        }
                                        is CanvasInteractiveTarget.BaseVideoTarget -> {
                                            latestOnSelectVisualElement?.invoke(null)
                                            specialCanvasSelection = null
                                            if (latestSelectedLayer?.clip?.id == hit.layer.clip.id) {
                                                latestOnSelectClip(null, null)
                                            } else {
                                                latestOnSelectClip(hit.layer.trackId, hit.layer.clip.id)
                                            }
                                        }
                                    }
                                } else {
                                    latestOnSelectVisualElement?.invoke(null)
                                    specialCanvasSelection = null
                                    latestOnSelectClip(null, null)
                                }
                            }
                        }
                    }
            ) {
                val canvasWidthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                val canvasHeightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)

                // Active Global Adjustment Layers at current playhead (O(1) skip when no adjustment tracks exist)
                val hasAdjustmentTracks = remember(effectiveProject.tracks) {
                    effectiveProject.tracks.any { it.type == TrackType.ADJUSTMENT && it.visible && it.clips.isNotEmpty() }
                }
                val activeAdjustmentClips = remember(effectiveProject.tracks, hasAdjustmentTracks, if (hasAdjustmentTracks) playheadUs else 0L) {
                    if (!hasAdjustmentTracks) emptyList()
                    else TimelineEngine.resolveActiveAdjustmentClips(effectiveProject, playheadUs)
                }

                // 1. Base Video / Primary Media Layer with LIVE 60fps graphicsLayer transform + transitions + GPU cached filters
                val liveVideoTextureViewRef = remember {
                    java.util.concurrent.atomic.AtomicReference<android.view.TextureView?>(null)
                }
                val baseTransform = baseVideoLayer?.let { effectiveTransformFor(it) } ?: TransformSpec()
                val baseLocalUs = baseVideoLayer?.let { (playheadUs - it.clip.timelineStartUs).coerceAtLeast(0L) } ?: 0L
                val baseDurUs = baseVideoLayer?.let { TimelineEngine.clipDurationUs(it.clip) } ?: 1L
                val baseTransition = baseVideoLayer?.let {
                    com.kimo.core.motion.TimelineTransitionLibrary.evaluateClipTransitions(
                        inTransition = it.clip.inTransition,
                        outTransition = it.clip.outTransition,
                        localUs = baseLocalUs,
                        clipDurationUs = baseDurUs
                    )
                } ?: com.kimo.core.motion.TransitionFrameState.Identity
                val baseClipProgress = (baseLocalUs.toFloat() / baseDurUs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                val baseRecipe = baseVideoLayer?.clip?.motionRecipeId?.let { rId ->
                    com.kimo.core.motion.MotionRecipeEngine.evaluateRecipeFrame(
                        recipeId = rId,
                        progress = baseClipProgress,
                        intensity = baseVideoLayer.clip.motionRecipeIntensity,
                        speed = baseVideoLayer.clip.motionRecipeSpeed
                    )
                } ?: com.kimo.core.motion.MotionRecipeFrameState.Identity
                val baseKeyframedBlur = (baseVideoLayer?.let { MotionCurveEvaluator.evaluateBlurAt(it.clip, baseLocalUs) } ?: 0f) +
                    baseTransition.blurDp + baseRecipe.blurDp
                val baseEffectsMerged = remember(baseVideoLayer?.clip?.effects, activeAdjustmentClips, colorCompareBefore) {
                    val own = baseVideoLayer?.clip?.effects.orEmpty()
                    if (colorCompareBefore || activeAdjustmentClips.isEmpty()) own
                    else own + activeAdjustmentClips.flatMap { it.effects }
                }
                val baseColorGrade = if (colorCompareBefore) {
                    null
                } else {
                    val ownGrade = baseVideoLayer?.clip?.colorGrade ?: com.kimo.core.model.ColorGradeSpec()
                    com.kimo.core.rendering.StudioCompositingEngine.mergeAdjustmentColorGrades(
                        base = ownGrade,
                        adjustments = activeAdjustmentClips.map { it.colorGrade }
                    )
                }
                val baseRestyleId = if (colorCompareBefore) {
                    null
                } else {
                    activeAdjustmentClips.lastOrNull { !it.restylePresetId.isNullOrBlank() }?.restylePresetId
                        ?: baseVideoLayer?.clip?.restylePresetId
                }
                val baseRestyleInt = activeAdjustmentClips.lastOrNull { !it.restylePresetId.isNullOrBlank() }?.restyleIntensity
                    ?: baseVideoLayer?.clip?.restyleIntensity ?: 0.85f
                val baseCutout = baseVideoLayer?.clip?.cutout
                val baseVisualLook = remember(
                    baseEffectsMerged,
                    baseColorGrade,
                    baseRestyleId,
                    baseRestyleInt,
                    baseCutout,
                    (baseKeyframedBlur * 2f).roundToInt()
                ) {
                    buildCanvasVisualLook(
                        effects = baseEffectsMerged,
                        colorGrade = baseColorGrade,
                        extraBlurRadius = baseKeyframedBlur,
                        restylePresetId = baseRestyleId,
                        restyleIntensity = baseRestyleInt,
                        cutout = baseCutout
                    )
                }

                val baseClip = baseVideoLayer?.clip
                val baseEvaluatedMask = if (baseClip != null && baseClip.videoMask.isActive) {
                    MotionCurveEvaluator.evaluateMaskAt(baseClip, baseLocalUs)
                } else {
                    com.kimo.core.model.VideoMaskSpec()
                }
                val baseChromaKey = baseClip?.chromaKey ?: com.kimo.core.model.ChromaKeySpec()
                val hasBasePrivacyBlurs = baseClip?.privacyBlurRegions?.isNotEmpty() == true
                val basePrivacyBlurs = remember(baseClip, hasBasePrivacyBlurs, if (hasBasePrivacyBlurs) baseLocalUs else 0L) {
                    if (!hasBasePrivacyBlurs) emptyList()
                    else baseClip?.let { MotionCurveEvaluator.evaluatePrivacyBlurRegionsAt(it, baseLocalUs) }.orEmpty()
                }
                val baseHasHslBands = baseColorGrade != null &&
                    com.kimo.core.color.HslSecondaryShaderEngine.hasActiveHslBands(baseColorGrade)
                val baseHasOpticalCleanup = baseColorGrade != null &&
                    (com.kimo.core.color.LensAndDeflickerShaderEngine.hasActiveOpticalCleanup(baseColorGrade) ||
                        com.kimo.core.color.FilmFinishShaderEngine.hasActiveFilmFinish(baseColorGrade))
                val baseCompositingRenderEffect = remember(
                    baseVisualLook.renderEffect,
                    baseColorGrade?.hslBands,
                    baseColorGrade?.lensDistortion,
                    baseColorGrade?.deflickerStrength,
                    baseColorGrade?.filmGrain,
                    baseColorGrade?.halation,
                    baseColorGrade?.enabled,
                    baseChromaKey,
                    baseEvaluatedMask,
                    basePrivacyBlurs,
                    canvasWidthPx.roundToInt(),
                    canvasHeightPx.roundToInt()
                ) {
                    chainLiveCompositingRenderEffect(
                        baseEffect = baseVisualLook.renderEffect,
                        chromaKey = baseChromaKey,
                        mask = baseEvaluatedMask,
                        widthPx = canvasWidthPx,
                        heightPx = canvasHeightPx,
                        colorGrade = baseColorGrade,
                        privacyBlurRegions = basePrivacyBlurs
                    )
                }
                val baseNeedsFallbackMaskClip = baseEvaluatedMask.isActive &&
                    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
                val baseIsImage = baseVideoLayer?.asset?.mediaType == MediaType.IMAGE
                val baseImageShape = when (baseClip?.imageMaskShape) {
                    com.kimo.core.model.ImageMaskShape.CIRCLE -> CircleShape
                    com.kimo.core.model.ImageMaskShape.ROUNDED_RECT -> RoundedCornerShape(18.dp)
                    com.kimo.core.model.ImageMaskShape.PILL -> RoundedCornerShape(50)
                    else -> RoundedCornerShape(0.dp)
                }

                // 0. Canvas Background Fill backdrop OR OpenScreen Demo 3-Stop Studio Wallpaper
                val screenDemo = project.screenDemo
                val screenDemoFrame = remember(screenDemo, if (screenDemo.enabled) playheadUs else 0L) {
                    com.kimo.core.screendemo.ScreenDemoEngine.evaluateAt(screenDemo, playheadUs)
                }
                val canvasBg = project.canvasBackground
                if (screenDemo.enabled) {
                    val (wPrimary, wSecondary, wAccent) = remember(
                        screenDemo.wallpaperPreset,
                        screenDemo.customPrimaryHex,
                        screenDemo.customSecondaryHex,
                        screenDemo.customAccentHex
                    ) {
                        com.kimo.core.screendemo.ScreenDemoEngine.resolveWallpaperColors(screenDemo)
                    }
                    val (gx, gy) = remember(screenDemo.gradientAngleDeg) {
                        com.kimo.core.screendemo.ScreenDemoEngine.gradientDirection(screenDemo.gradientAngleDeg)
                    }
                    androidx.compose.foundation.Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(0.25f)
                            .testTag("canvas_screen_demo_wallpaper")
                    ) {
                        if (size.width <= 1f || size.height <= 1f) return@Canvas
                        val cx = size.width * 0.5f
                        val cy = size.height * 0.5f
                        val halfDiag = hypot(size.width.toDouble(), size.height.toDouble()).toFloat() * 0.55f
                        drawRect(
                            brush = androidx.compose.ui.graphics.Brush.linearGradient(
                                colors = listOf(Color(wPrimary), Color(wSecondary), Color(wAccent)),
                                start = Offset(cx - gx * halfDiag, cy - gy * halfDiag),
                                end = Offset(cx + gx * halfDiag, cy + gy * halfDiag)
                            )
                        )
                        // Subtle top-left studio ambient glow matching ScreenDemoGlEffect
                        drawRect(
                            brush = androidx.compose.ui.graphics.Brush.radialGradient(
                                colors = listOf(Color(wAccent).copy(alpha = 0.16f), Color.Transparent),
                                center = Offset(size.width * 0.28f, size.height * 0.22f),
                                radius = (size.maxDimension * 0.65f).coerceAtLeast(1f)
                            )
                        )
                    }
                } else if (canvasBg.mode != com.kimo.core.model.CanvasBackgroundMode.BLACK) {
                    val needsVideoBackdrop = canvasBg.mode == com.kimo.core.model.CanvasBackgroundMode.BLUR_LIGHT ||
                        canvasBg.mode == com.kimo.core.model.CanvasBackgroundMode.BLUR_MEDIUM ||
                        canvasBg.mode == com.kimo.core.model.CanvasBackgroundMode.BLUR_STRONG
                    val backdropModel = remember(
                        needsVideoBackdrop,
                        baseVideoLayer?.clip?.assetId,
                        baseVideoLayer?.asset?.localPath,
                        thumbnailsByAssetId,
                        if (needsVideoBackdrop) playheadUs / 120_000L else 0L
                    ) {
                        if (!needsVideoBackdrop) return@remember null
                        resolveOverlayVisualModel(
                            asset = baseVideoLayer?.asset,
                            clip = baseVideoLayer?.clip ?: return@remember null,
                            playheadUs = playheadUs,
                            thumbnailsByAssetId = thumbnailsByAssetId
                        )
                    }
                    StudioCanvasBackgroundBackdropLayer(
                        background = canvasBg,
                        frameModel = backdropModel,
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(0.2f)
                    )
                }

                val demoPadH = if (screenDemo.enabled) {
                    with(density) { (canvasWidthPx * screenDemo.paddingFraction.coerceIn(0f, 0.28f)).toDp() }
                } else 0.dp
                val demoPadV = if (screenDemo.enabled) {
                    with(density) { (canvasHeightPx * screenDemo.paddingFraction.coerceIn(0f, 0.28f)).toDp() }
                } else 0.dp
                val demoShape = RoundedCornerShape(
                    if (screenDemo.enabled) screenDemo.cornerRadiusDp.coerceIn(0f, 44f).dp else 0.dp
                )
                val demoInnerW = (canvasWidthPx * (1f - 2f * if (screenDemo.enabled) screenDemo.paddingFraction.coerceIn(0f, 0.28f) else 0f))
                    .coerceAtLeast(1f)
                val demoInnerH = (canvasHeightPx * (1f - 2f * if (screenDemo.enabled) screenDemo.paddingFraction.coerceIn(0f, 0.28f) else 0f))
                    .coerceAtLeast(1f)
                val demoMotionBlurMod = if (screenDemo.enabled && screenDemoFrame.motionBlurDp > 0.35f) {
                    Modifier.blur(screenDemoFrame.motionBlurDp.coerceAtMost(12f).dp)
                } else Modifier

                var liveCutoutForBarsol by remember {
                    mutableStateOf<com.kimo.core.rendering.CutoutFrameResult?>(null)
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(1f)
                        .padding(horizontal = demoPadH, vertical = demoPadV)
                        .then(
                            if (screenDemo.enabled) {
                                Modifier
                                    .graphicsLayer {
                                        shadowElevation = with(density) { (26f * screenDemo.shadowElevation.coerceIn(0f, 1f)).dp.toPx() }
                                        shape = demoShape
                                        clip = true
                                    }
                                    .then(
                                        if (screenDemo.showDeviceBezel) {
                                            Modifier.border(
                                                width = 1.25.dp,
                                                color = Color.White.copy(alpha = 0.28f),
                                                shape = demoShape
                                            )
                                        } else Modifier
                                    )
                            } else Modifier
                        )
                ) {
                    val baseAsset = baseVideoLayer?.asset
                    val assetNaturalAspectRatio = remember(baseAsset?.id, baseAsset?.width, baseAsset?.height, baseAsset?.rotation) {
                        baseAsset?.let { asset ->
                            com.kimo.core.media.MediaImportEngine.resolveDisplayDimensions(asset)?.let { (w, h) ->
                                w.toFloat() / h.toFloat().coerceAtLeast(1f)
                            }
                        }
                    }
                    var liveVideoAspectRatio by remember(player) {
                        val vs = player?.videoSize
                        val initial = if (vs != null && vs.width > 0 && vs.height > 0) {
                            (vs.width * vs.pixelWidthHeightRatio) / vs.height.toFloat()
                        } else {
                            null
                        }
                        mutableStateOf(initial)
                    }
                    var hasRenderedVideoFrame by remember(player) {
                        mutableStateOf(
                            player != null &&
                                player.videoSize.width > 0 &&
                                player.playbackState == Player.STATE_READY
                        )
                    }
                    var playerReadyMediaIndex by remember(player) {
                        mutableStateOf(
                            if (player != null && player.playbackState == Player.STATE_READY) {
                                player.currentMediaItemIndex
                            } else {
                                -1
                            }
                        )
                    }
                    val orderedVideoClipIds = remember(effectiveProject.tracks, assetMap) {
                        effectiveProject.tracks
                            .filter { it.type == TrackType.VIDEO && it.visible }
                            .flatMap { it.clips }
                            .filter { clip -> assetMap[clip.assetId]?.mediaType == MediaType.VIDEO }
                            .sortedBy { it.timelineStartUs }
                            .map { it.id }
                    }
                    val targetVideoSliceIdx = remember(orderedVideoClipIds, baseVideoLayer?.clip?.id) {
                        baseVideoLayer?.clip?.id?.let { orderedVideoClipIds.indexOf(it) } ?: -1
                    }
                    DisposableEffect(player) {
                        val listener = object : Player.Listener {
                            override fun onRenderedFirstFrame() {
                                hasRenderedVideoFrame = true
                                playerReadyMediaIndex = player?.currentMediaItemIndex ?: -1
                            }
                            override fun onPlaybackStateChanged(playbackState: Int) {
                                if (playbackState == Player.STATE_READY && (player?.videoSize?.width ?: 0) > 0) {
                                    hasRenderedVideoFrame = true
                                    playerReadyMediaIndex = player?.currentMediaItemIndex ?: -1
                                }
                            }
                            override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                                if (videoSize.width > 0 && videoSize.height > 0) {
                                    liveVideoAspectRatio = (videoSize.width * videoSize.pixelWidthHeightRatio) /
                                        videoSize.height.toFloat()
                                    if (player?.playbackState == Player.STATE_READY) {
                                        hasRenderedVideoFrame = true
                                        playerReadyMediaIndex = player?.currentMediaItemIndex ?: -1
                                    }
                                }
                            }
                        }
                        player?.addListener(listener)
                        onDispose {
                            player?.removeListener(listener)
                        }
                    }

                    // Zero-lag, frame-synced TextureView cutout + DstOut depth mask pipeline:
                    // 1) TextureView ALWAYS stays at alpha = 1f (never culled by HardwareRenderer -> never freezes!).
                    // 2) Uses a single reusable 160px capture bitmap (zero per-frame GC allocation!).
                    // 3) Depth Text uses BlendMode.DstOut on Layer 2 so live 60fps HD video shines straight through!
                    // 4) Standalone Auto / Manual (+/-) Cutout covers Layer 1 with an opaque backdrop at zIndex(1.5f)
                    //    and renders the exact-sized subject cutout at zIndex(3f) inside the identical fitted video rect.
                    val depthSpec = liveDepthSpec
                    val activeDepthWindowEnd = depthSpec.endUs.coerceAtLeast(depthSpec.startUs + 500_000L)
                    val isDepthTextActive = depthSpec.enabled &&
                        depthSpec.headline.isNotBlank() &&
                        playheadUs in depthSpec.startUs..activeDepthWindowEnd
                    val activeClipCutout = baseClip?.cutout
                    val isClipCutoutActive = activeClipCutout?.enabled == true &&
                        activeClipCutout.mode != com.kimo.core.model.CutoutMode.NONE
                    val isManualCutoutActive = isClipCutoutActive &&
                        activeClipCutout?.mode == com.kimo.core.model.CutoutMode.MANUAL_BRUSH
                    val manualStrokesForEngine = if (isManualCutoutActive) {
                        activeClipCutout?.manualStrokes.orEmpty()
                    } else {
                        emptyList()
                    }
                    val manualBaseOnAuto = if (isManualCutoutActive) {
                        activeClipCutout?.baseOnAutoMask ?: true
                    } else {
                        true
                    }
                    val manualTrackMotion = if (isManualCutoutActive) {
                        activeClipCutout?.trackSubjectMotion ?: true
                    } else {
                        false
                    }
                    val hasActiveBarsolSilhouette = project.barsolSilhouetteCards.any {
                        playheadUs in it.startUs..it.endUs && it.useCutoutSilhouette
                    }
                    val needsForegroundCutout = (isDepthTextActive && depthSpec.cutoutOcclusionEnabled) ||
                        isClipCutoutActive ||
                        hasActiveBarsolSilhouette
                    val cutoutSourceAsset = baseAsset ?: activeAsset
                    val preferredCutoutPath = remember(cutoutSourceAsset?.proxyPath, cutoutSourceAsset?.localPath) {
                        cutoutSourceAsset?.proxyPath?.takeIf { File(it).exists() }
                            ?: cutoutSourceAsset?.localPath
                    }
                    val cutoutConfidence = if (isClipCutoutActive && activeClipCutout != null) {
                        (1f - activeClipCutout.sensitivity.coerceIn(0.1f, 0.9f) * 0.65f).coerceIn(0.25f, 0.85f)
                    } else {
                        depthSpec.confidenceThreshold
                    }
                    val cutoutFeather = if (isClipCutoutActive && activeClipCutout != null) {
                        activeClipCutout.feather.coerceIn(0f, 0.6f)
                    } else {
                        depthSpec.edgeFeather
                    }
                    val clipSourceUs = if (baseVideoLayer != null && cutoutSourceAsset?.mediaType != MediaType.IMAGE) {
                        com.kimo.core.rendering.SubjectCutoutMaskEngine.computeClipSourceTimestampUs(
                            playheadUs = playheadUs,
                            clipTimelineStartUs = baseVideoLayer.clip.timelineStartUs,
                            clipSourceStartUs = baseVideoLayer.clip.sourceStartUs,
                            clipSpeed = baseVideoLayer.clip.speed,
                            clipSourceEndUs = baseVideoLayer.clip.sourceEndUs
                        )
                    } else {
                        0L
                    }
                    val pausedCutoutBucketUs = if (cutoutSourceAsset?.mediaType == MediaType.IMAGE) {
                        0L
                    } else {
                        com.kimo.core.rendering.SubjectCutoutMaskEngine.quantizeTimestampBucketUs(
                            timestampUs = clipSourceUs,
                            bucketIntervalUs = com.kimo.core.rendering.SubjectCutoutMaskEngine.PAUSED_BUCKET_INTERVAL_US
                        )
                    }

                    val boundPlayerRef = remember {
                        java.util.concurrent.atomic.AtomicReference<Player?>(null)
                    }
                    val reusableCaptureBmpRef = remember {
                        java.util.concurrent.atomic.AtomicReference<android.graphics.Bitmap?>(null)
                    }
                    var syncedCutoutResult by remember(cutoutSourceAsset?.id) {
                        mutableStateOf<com.kimo.core.rendering.CutoutFrameResult?>(null)
                    }
                    var syncedCutoutCapturedFromTexture by remember(cutoutSourceAsset?.id) {
                        mutableStateOf(false)
                    }
                    // Active finger drag stroke while painting in Manual +/- Cutout mode
                    var activeManualBrushPoints by remember(baseClip?.id, isManualCutoutBrushMode) {
                        mutableStateOf<List<com.kimo.core.model.CutoutBrushPoint>>(emptyList())
                    }
                    var isActivelyPaintingManualCutout by remember(baseClip?.id, isManualCutoutBrushMode) {
                        mutableStateOf(false)
                    }
                    var manualStrokeCommitNonce by remember { mutableStateOf(0) }

                    val latestManualStrokes by rememberUpdatedState(manualStrokesForEngine)
                    val latestManualBaseOnAuto by rememberUpdatedState(manualBaseOnAuto)
                    val latestManualTrackMotion by rememberUpdatedState(manualTrackMotion)
                    val latestCutoutBrushIsAdd by rememberUpdatedState(cutoutBrushIsAdd)
                    val latestCutoutBrushRadius by rememberUpdatedState(cutoutBrushRadiusNorm)
                    val latestOnCommitManualStroke by rememberUpdatedState(onCommitManualCutoutStroke)
                    val latestPlayheadForCutout by rememberUpdatedState(playheadUs)

                    DisposableEffect(cutoutSourceAsset?.id) {
                        onDispose {
                            reusableCaptureBmpRef.getAndSet(null)?.let { bmp ->
                                if (!bmp.isRecycled) bmp.recycle()
                            }
                            cutoutMaskEngine.resetManualTracker()
                        }
                    }

                    fun captureTextureFrameReuse(
                        tv: android.view.TextureView,
                        maxDim: Int
                    ): android.graphics.Bitmap? {
                        if (!tv.isAttachedToWindow || !tv.isAvailable || tv.surfaceTexture == null ||
                            tv.width <= 8 || tv.height <= 8
                        ) return null
                        val scale = maxDim.toFloat() / maxOf(tv.width, tv.height).toFloat()
                        val cw = (tv.width * scale).roundToInt().coerceAtLeast(32)
                        val ch = (tv.height * scale).roundToInt().coerceAtLeast(32)
                        var reuse = reusableCaptureBmpRef.get()
                        if (reuse == null || reuse.isRecycled || reuse.width != cw || reuse.height != ch) {
                            reuse?.takeIf { !it.isRecycled }?.recycle()
                            reuse = runCatching {
                                android.graphics.Bitmap.createBitmap(cw, ch, android.graphics.Bitmap.Config.ARGB_8888)
                            }.getOrNull() ?: return null
                            reusableCaptureBmpRef.set(reuse)
                        }
                        return runCatching { tv.getBitmap(reuse) }.getOrNull()
                    }

                    // 1) Continuous zero-contention live playback cutout & mask tracking straight from TextureView
                    LaunchedEffect(
                        needsForegroundCutout,
                        cutoutSourceAsset?.id,
                        baseIsImage,
                        isPlaying,
                        cutoutConfidence,
                        cutoutFeather,
                        manualStrokesForEngine,
                        manualBaseOnAuto,
                        manualTrackMotion,
                        manualStrokeCommitNonce
                    ) {
                        if (!needsForegroundCutout || cutoutSourceAsset == null || cutoutSourceAsset.mediaType == MediaType.AUDIO) {
                            syncedCutoutResult = null
                            return@LaunchedEffect
                        }
                        if (baseIsImage) {
                            val imgResult = try {
                                cutoutMaskEngine.extractCutoutAndMaskFromMedia(
                                    uriString = cutoutSourceAsset.uri,
                                    localPath = preferredCutoutPath,
                                    isImage = true,
                                    timestampUs = 0L,
                                    confidenceThreshold = cutoutConfidence,
                                    edgeFeather = cutoutFeather,
                                    maxDimension = 320,
                                    manualStrokes = latestManualStrokes,
                                    baseOnAutoMask = latestManualBaseOnAuto,
                                    trackSubjectMotion = false
                                )
                            } catch (ce: kotlinx.coroutines.CancellationException) {
                                throw ce
                            } catch (_: Throwable) {
                                null
                            }
                            syncedCutoutResult = imgResult
                            syncedCutoutCapturedFromTexture = false
                            return@LaunchedEffect
                        }
                        if (!isPlaying) return@LaunchedEffect

                        // Smooth ~22fps conflated loop using reusable 160px capture bitmap (zero GC stalls, zero MMR contention)
                        while (true) {
                            val tv = liveVideoTextureViewRef.get()
                            if (tv != null) {
                                val captured = captureTextureFrameReuse(
                                    tv = tv,
                                    maxDim = com.kimo.core.rendering.SubjectCutoutMaskEngine.LIVE_PLAYBACK_MAX_DIM
                                )
                                if (captured != null) {
                                    val result = try {
                                        cutoutMaskEngine.extractCutoutAndMask(
                                            source = captured,
                                            confidenceThreshold = cutoutConfidence,
                                            edgeFeather = cutoutFeather,
                                            manualStrokes = latestManualStrokes,
                                            baseOnAutoMask = latestManualBaseOnAuto,
                                            trackSubjectMotion = latestManualTrackMotion
                                        )
                                    } catch (ce: kotlinx.coroutines.CancellationException) {
                                        throw ce
                                    } catch (_: Throwable) {
                                        null
                                    }
                                    if (result != null) {
                                        syncedCutoutResult = result
                                        syncedCutoutCapturedFromTexture = true
                                    }
                                }
                            }
                            kotlinx.coroutines.delay(45L)
                        }
                    }

                    // 2) Paused / post-scrub / post-brush-stroke crisp cutout capture
                    LaunchedEffect(
                        needsForegroundCutout,
                        cutoutSourceAsset?.id,
                        baseIsImage,
                        isPlaying,
                        isScrubbing,
                        pausedCutoutBucketUs,
                        hasRenderedVideoFrame,
                        cutoutConfidence,
                        cutoutFeather,
                        manualStrokesForEngine,
                        manualBaseOnAuto,
                        manualTrackMotion,
                        manualStrokeCommitNonce
                    ) {
                        if (!needsForegroundCutout || baseIsImage || isPlaying || cutoutSourceAsset == null ||
                            cutoutSourceAsset.mediaType == MediaType.AUDIO
                        ) {
                            return@LaunchedEffect
                        }
                        if (isScrubbing) {
                            // Never hold a stale cutout frame while dragging the timeline scrubber
                            syncedCutoutResult = null
                            return@LaunchedEffect
                        }
                        // Allow ExoPlayer a brief settle window to present the exact seeked frame
                        kotlinx.coroutines.delay(45L)
                        val tv = liveVideoTextureViewRef.get()
                        if (tv != null && hasRenderedVideoFrame) {
                            val captured = captureTextureFrameReuse(
                                tv = tv,
                                maxDim = com.kimo.core.rendering.SubjectCutoutMaskEngine.DEFAULT_PREVIEW_MAX_DIM
                            )
                            if (captured != null) {
                                val result = try {
                                    cutoutMaskEngine.extractCutoutAndMask(
                                        source = captured,
                                        confidenceThreshold = cutoutConfidence,
                                        edgeFeather = cutoutFeather,
                                        manualStrokes = latestManualStrokes,
                                        baseOnAutoMask = latestManualBaseOnAuto,
                                        trackSubjectMotion = latestManualTrackMotion
                                    )
                                } catch (ce: kotlinx.coroutines.CancellationException) {
                                    throw ce
                                } catch (_: Throwable) {
                                    null
                                }
                                if (result != null) {
                                    syncedCutoutResult = result
                                    syncedCutoutCapturedFromTexture = true
                                    return@LaunchedEffect
                                }
                            }
                        }
                        // Static paused fallback ONLY when TextureView hasn't rendered a frame yet
                        val fallback = try {
                            cutoutMaskEngine.extractCutoutAndMaskFromMedia(
                                uriString = cutoutSourceAsset.uri,
                                localPath = preferredCutoutPath,
                                isImage = false,
                                timestampUs = pausedCutoutBucketUs,
                                confidenceThreshold = cutoutConfidence,
                                edgeFeather = cutoutFeather,
                                maxDimension = com.kimo.core.rendering.SubjectCutoutMaskEngine.DEFAULT_PREVIEW_MAX_DIM,
                                bucketIntervalUs = com.kimo.core.rendering.SubjectCutoutMaskEngine.PAUSED_BUCKET_INTERVAL_US,
                                manualStrokes = latestManualStrokes,
                                baseOnAutoMask = latestManualBaseOnAuto,
                                trackSubjectMotion = latestManualTrackMotion
                            )
                        } catch (ce: kotlinx.coroutines.CancellationException) {
                            throw ce
                        } catch (_: Throwable) {
                            null
                        }
                        if (fallback != null && !fallback.cutoutBitmap.isRecycled) {
                            syncedCutoutResult = fallback
                            syncedCutoutCapturedFromTexture = false
                        }
                    }

                    val sharedBaseTransformModifier = Modifier
                        .fillMaxSize()
                        .then(demoMotionBlurMod)
                        .graphicsLayer {
                            transformOrigin = TransformOrigin(baseTransform.anchorX, baseTransform.anchorY)
                            val demoScale = if (screenDemo.enabled) screenDemoFrame.scale else 1f
                            val demoTxPx = if (screenDemo.enabled) screenDemoFrame.translateXFraction * demoInnerW else 0f
                            val demoTyPx = if (screenDemo.enabled) screenDemoFrame.translateYFraction * demoInnerH else 0f
                            translationX = (baseTransform.translateX + baseTransition.translateXFraction + baseRecipe.translateXFraction) * demoInnerW + demoTxPx
                            translationY = (baseTransform.translateY + baseTransition.translateYFraction + baseRecipe.translateYFraction) * demoInnerH + demoTyPx
                            scaleX = baseTransform.scaleX * baseTransition.scaleX * baseRecipe.scaleX * demoScale * if (baseTransform.flipHorizontal) -1f else 1f
                            scaleY = baseTransform.scaleY * baseTransition.scaleY * baseRecipe.scaleY * demoScale * if (baseTransform.flipVertical) -1f else 1f
                            rotationZ = baseTransform.rotationDegrees + baseTransition.rotationDegrees + baseRecipe.rotationDegrees
                            alpha = (baseTransform.opacity * baseTransition.alpha * baseRecipe.alpha).coerceIn(0f, 1f)
                            if (baseCompositingRenderEffect != null && (baseChromaKey.enabled || baseEvaluatedMask.isActive || baseHasHslBands || baseHasOpticalCleanup || basePrivacyBlurs.isNotEmpty())) {
                                renderEffect = baseCompositingRenderEffect
                            }
                        }
                        .then(
                            if (baseNeedsFallbackMaskClip) {
                                Modifier.clip(buildFallbackVideoMaskShape(baseEvaluatedMask))
                            } else Modifier
                        )
                        .then(
                            if (baseIsImage && baseClip?.imageMaskShape != null &&
                                baseClip.imageMaskShape != com.kimo.core.model.ImageMaskShape.NONE
                            ) {
                                Modifier.clip(baseImageShape)
                            } else Modifier
                        )
                        .then(
                            if (baseTransform.cropLeft > 0.001f || baseTransform.cropRight > 0.001f ||
                                baseTransform.cropTop > 0.001f || baseTransform.cropBottom > 0.001f
                            ) {
                                Modifier.clip(
                                    androidx.compose.foundation.shape.GenericShape { s, _ ->
                                        val left = s.width * baseTransform.cropLeft.coerceIn(0f, 0.45f)
                                        val top = s.height * baseTransform.cropTop.coerceIn(0f, 0.45f)
                                        val right = s.width * (1f - baseTransform.cropRight.coerceIn(0f, 0.45f))
                                        val bottom = s.height * (1f - baseTransform.cropBottom.coerceIn(0f, 0.45f))
                                        addRect(androidx.compose.ui.geometry.Rect(left, top, right.coerceAtLeast(left + 1f), bottom.coerceAtLeast(top + 1f)))
                                    }
                                )
                            } else {
                                Modifier
                            }
                        )

                    val activeCutoutResult = syncedCutoutResult
                    androidx.compose.runtime.SideEffect {
                        liveCutoutForBarsol = activeCutoutResult
                    }
                    val cutoutBitmapAspect = activeCutoutResult?.let {
                        it.width.toFloat() / it.height.toFloat().coerceAtLeast(1f)
                    }
                    // Single source of truth for video/cutout/mask/brush aspect ratio so all layers stay 100% locked in size
                    val effectiveVideoRatio = (liveVideoAspectRatio ?: assetNaturalAspectRatio ?: cutoutBitmapAspect)
                        ?.coerceIn(0.35f, 3.0f)

                    // LAYER 1: Base Video Surface + Color Grade + Clip Transitions
                    // CRITICAL: Never set alpha = 0f on TextureView during standalone cutout, because Android culls
                    // alpha=0 views and stops updating SurfaceTexture! Instead, Layer 1.5 draws the opaque backdrop on top.
                    val showStandaloneCutoutBackdrop = isClipCutoutActive &&
                        activeCutoutResult != null &&
                        !activeCutoutResult.cutoutBitmap.isRecycled

                    Box(
                        modifier = sharedBaseTransformModifier
                            .zIndex(1f)
                            .then(
                                if (baseIsImage && baseClip?.backgroundColorHex != null) {
                                    Modifier.background(Color(baseClip.backgroundColorHex))
                                } else Modifier
                            )
                            .then(
                                if (baseIsImage && baseClip != null && baseClip.borderWidthDp > 0.2f) {
                                    Modifier.border(
                                        width = baseClip.borderWidthDp.dp,
                                        color = Color(baseClip.borderColorHex),
                                        shape = baseImageShape
                                    )
                                } else Modifier
                            )
                    ) {
                        val blurModifier = if (baseVisualLook.renderEffect == null && baseVisualLook.blurDp > 0.2f) {
                            Modifier.blur(baseVisualLook.blurDp.dp)
                        } else {
                            Modifier
                        }

                        val fallbackThumb = remember(baseVideoLayer?.clip?.assetId, thumbnailsByAssetId) {
                            baseVideoLayer?.clip?.assetId?.let { aid ->
                                thumbnailsByAssetId[aid]
                                    ?.firstOrNull()
                                    ?.let { File(it) }
                                    ?.takeIf { it.exists() && it.length() > 0L }
                            }
                        }
                        val localCtx = androidx.compose.ui.platform.LocalContext.current
                        var liveVideoPosterBitmap by remember(baseAsset?.id, baseVideoLayer?.clip?.sourceStartUs) {
                            mutableStateOf<android.graphics.Bitmap?>(null)
                        }
                        LaunchedEffect(baseAsset?.id, baseAsset?.localPath, baseAsset?.uri, fallbackThumb, baseIsImage, isScrubbing) {
                            if (!isScrubbing && !baseIsImage && baseAsset != null && fallbackThumb == null) {
                                liveVideoPosterBitmap = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                    val frameUs = (baseVideoLayer.clip.sourceStartUs).coerceAtLeast(0L)
                                    decodeScaledVideoFrame(localCtx, baseAsset, frameUs, maxEdgePx = 720)
                                }
                            }
                        }

                        // 1a. Poster/thumbnail beneath TextureView until first video frame renders (uses exact same fitted box!)
                        if (!showStandaloneCutoutBackdrop &&
                            baseVideoLayer != null &&
                            (baseIsImage || !hasPlayableComposition || player == null || !hasRenderedVideoFrame)
                        ) {
                            val model: Any? = if (baseIsImage) {
                                baseAsset.localPath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
                                    ?: fallbackThumb
                                    ?: baseAsset.uri.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
                            } else {
                                fallbackThumb ?: liveVideoPosterBitmap
                            }
                            if (model != null) {
                                BoxWithConstraints(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    val fittedImgMod = computeFittedVideoBoxModifier(maxWidth, maxHeight, effectiveVideoRatio)
                                    AsyncImage(
                                        model = model,
                                        contentDescription = baseVideoLayer.clip.label,
                                        contentScale = ContentScale.Fit,
                                        colorFilter = baseVisualLook.composeColorFilter,
                                        modifier = fittedImgMod.then(blurModifier)
                                    )
                                }
                            }
                        }

                        // 1b. Hardware / Software ExoPlayer live video surface — ALWAYS alpha = 1f, strictly aspect-ratio locked
                        if (hasPlayableComposition && player != null && !baseIsImage) {
                            BoxWithConstraints(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                val fittedMod = computeFittedVideoBoxModifier(maxWidth, maxHeight, effectiveVideoRatio)
                                val activeBaseSurfaceEffect = if (baseChromaKey.enabled || baseEvaluatedMask.isActive || baseHasHslBands || baseHasOpticalCleanup) {
                                    null
                                } else {
                                    baseVisualLook.renderEffect
                                }
                                val surfaceModifier = if (activeBaseSurfaceEffect != null) {
                                    fittedMod
                                        .graphicsLayer {
                                            renderEffect = activeBaseSurfaceEffect
                                        }
                                        .then(blurModifier)
                                } else {
                                    fittedMod.then(blurModifier)
                                }
                                DisposableEffect(player) {
                                    liveVideoTextureViewRef.get()?.let { existingTv ->
                                        val prev = boundPlayerRef.getAndSet(player)
                                        if (prev != null && prev !== player) {
                                            runCatching { prev.clearVideoTextureView(existingTv) }
                                        }
                                        if (prev !== player) {
                                            runCatching { player.setVideoTextureView(existingTv) }
                                        }
                                    }
                                    onDispose {
                                        val tv = liveVideoTextureViewRef.get()
                                        if (tv != null) {
                                            runCatching { player.clearVideoTextureView(tv) }
                                        }
                                        boundPlayerRef.compareAndSet(player, null)
                                    }
                                }
                                AndroidView(
                                    factory = { ctx ->
                                        android.view.TextureView(ctx).apply {
                                            isOpaque = false
                                            liveVideoTextureViewRef.set(this)
                                            boundPlayerRef.set(player)
                                            runCatching { player.setVideoTextureView(this) }
                                        }
                                    },
                                    update = { tv ->
                                        if (liveVideoTextureViewRef.get() !== tv) {
                                            liveVideoTextureViewRef.set(tv)
                                        }
                                        val prev = boundPlayerRef.get()
                                        if (prev !== player) {
                                            if (prev != null) {
                                                runCatching { prev.clearVideoTextureView(tv) }
                                            }
                                            boundPlayerRef.set(player)
                                            runCatching { player.setVideoTextureView(tv) }
                                        }
                                    },
                                    onRelease = { tv ->
                                        boundPlayerRef.getAndSet(null)?.let { bound ->
                                            runCatching { bound.clearVideoTextureView(tv) }
                                        }
                                        runCatching { player.clearVideoTextureView(tv) }
                                        liveVideoTextureViewRef.compareAndSet(tv, null)
                                    },
                                    modifier = surfaceModifier
                                )
                            }
                        }

                        // 1c. Cross-clip scrub bridge
                        val isCrossClipDecodePending = !showStandaloneCutoutBackdrop &&
                            isScrubbing &&
                            hasPlayableComposition &&
                            player != null &&
                            !baseIsImage &&
                            baseVideoLayer != null &&
                            targetVideoSliceIdx >= 0 &&
                            playerReadyMediaIndex >= 0 &&
                            playerReadyMediaIndex != targetVideoSliceIdx
                        if (isCrossClipDecodePending && baseVideoLayer != null) {
                            val bridgeModel = remember(
                                baseVideoLayer.clip.id,
                                thumbnailsByAssetId,
                                playheadUs / 120_000L
                            ) {
                                resolveOverlayVisualModel(
                                    asset = baseAsset,
                                    clip = baseVideoLayer.clip,
                                    playheadUs = playheadUs,
                                    thumbnailsByAssetId = thumbnailsByAssetId
                                ) ?: fallbackThumb
                            }
                            if (bridgeModel != null) {
                                AsyncImage(
                                    model = bridgeModel,
                                    contentDescription = null,
                                    contentScale = ContentScale.Fit,
                                    colorFilter = baseVisualLook.composeColorFilter,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .then(blurModifier)
                                )
                            }
                        }

                        if (baseClip?.blendTintHex != null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color(baseClip.blendTintHex).copy(alpha = 0.26f))
                            )
                        }

                        if (baseVisualLook.renderEffect == null && !baseIsImage && baseVisualLook.fallbackOverlayColor != null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(baseVisualLook.fallbackOverlayColor)
                            )
                        }

                        if (baseVisualLook.vignetteAlpha > 0.01f) {
                            androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                                drawRect(
                                    color = Color.Black.copy(
                                        alpha = (baseVisualLook.vignetteAlpha * 0.72f).coerceIn(0f, 0.72f)
                                    ),
                                    style = androidx.compose.ui.graphics.drawscope.Stroke(
                                        width = size.minDimension * 0.22f
                                    )
                                )
                            }
                        }

                        if (baseTransition.flashAlpha > 0.02f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.White.copy(alpha = baseTransition.flashAlpha))
                            )
                        }
                        if (baseRecipe.recipeId != null) {
                            androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                                with(com.kimo.core.motion.MotionRecipeEngine) {
                                    drawMotionRecipeOverlay(
                                        state = baseRecipe,
                                        intensity = baseClip?.motionRecipeIntensity ?: 0.85f,
                                        label = baseClip?.label.orEmpty()
                                    )
                                }
                            }
                        }
                    }

                    // LAYER 1.5: Opaque Standalone Cutout Backdrop (keeps Layer 1 TextureView at alpha = 1f underneath
                    // so ExoPlayer NEVER freezes! Drops to 52% opacity while actively painting manual +/- strokes so
                    // you can clearly see the underlying video subject as you draw.)
                    if (showStandaloneCutoutBackdrop) {
                        val backdropAlpha = if (isManualCutoutBrushMode && isActivelyPaintingManualCutout) 0.52f else 1f
                        val explicitBackdropHex = activeClipCutout?.backgroundColorHex
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .zIndex(1.5f)
                                .graphicsLayer { alpha = backdropAlpha }
                        ) {
                            when {
                                explicitBackdropHex != null -> {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(Color(explicitBackdropHex))
                                    )
                                }
                                canvasBg.mode != com.kimo.core.model.CanvasBackgroundMode.BLACK -> {
                                    val cutoutBgFrameModel = remember(baseVideoLayer?.clip?.assetId, thumbnailsByAssetId) {
                                        baseVideoLayer?.clip?.assetId?.let { aid ->
                                            thumbnailsByAssetId[aid]?.firstOrNull()?.let { File(it) }?.takeIf { it.exists() }
                                        }
                                    }
                                    StudioCanvasBackgroundBackdropLayer(
                                        background = canvasBg,
                                        frameModel = cutoutBgFrameModel,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                else -> {
                                    // Crisp dark transparency studio stage
                                    androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                                        drawRect(color = Color(0xFF0C0E14))
                                        val tile = 18.dp.toPx().coerceAtLeast(10f)
                                        val cols = (size.width / tile).toInt() + 1
                                        val rows = (size.height / tile).toInt() + 1
                                        for (r in 0 until rows) {
                                            for (c in 0 until cols) {
                                                if ((r + c) % 2 == 0) {
                                                    drawRect(
                                                        color = Color(0xFF161923),
                                                        topLeft = Offset(c * tile, r * tile),
                                                        size = androidx.compose.ui.geometry.Size(tile, tile)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // LAYER 2: Behind-Subject Depth Typography
                    // When live video background is visible (!showStandaloneCutoutBackdrop), uses an Offscreen
                    // BlendMode.DstOut subject alpha mask aligned 1:1 to the exact video rect & transform so the
                    // crisp 60fps full-HD video subject shines straight through with ZERO lag or double-ghosting!
                    if (isDepthTextActive || activeDepthItemsNow.isNotEmpty()) {
                        val renderedDepthItems = remember(activeDepthItemsNow, liveDepthSpec, isDepthTextActive) {
                            val baseList = if (activeDepthItemsNow.isNotEmpty()) {
                                activeDepthItemsNow.map { item ->
                                    if (item.id == liveDepthSpec.id) liveDepthSpec else item
                                }
                            } else {
                                listOf(liveDepthSpec)
                            }
                            if (baseList.none { it.id == liveDepthSpec.id } && isDepthTextActive) {
                                baseList + liveDepthSpec
                            } else baseList
                        }
                        val depthHighlighted = !isFullscreen &&
                            (specialCanvasSelection == "DEPTH_TITLE" || isDepthTitleEditMode) &&
                            onUpdateDepthTypography != null
                        val useDstOutMask = !showStandaloneCutoutBackdrop &&
                            renderedDepthItems.any { it.cutoutOcclusionEnabled } &&
                            activeCutoutResult != null &&
                            !activeCutoutResult.maskBitmap.isRecycled

                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .zIndex(2f)
                                .then(
                                    if (useDstOutMask) {
                                        Modifier.graphicsLayer {
                                            compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen
                                        }
                                    } else {
                                        Modifier
                                    }
                                )
                        ) {
                            renderedDepthItems.forEach { itemSpec ->
                                key(itemSpec.id) {
                                    val revealSpeed = itemSpec.revealSpeed.coerceIn(0.4f, 2.5f)
                                    val revealDurationUs = (1_150_000f / revealSpeed).toLong().coerceAtLeast(250_000L)
                                    val revealProgress = ((playheadUs - itemSpec.startUs).toFloat() / revealDurationUs.toFloat())
                                        .coerceIn(0f, 1f)
                                    BehindSubjectTypographyOverlay(
                                        spec = itemSpec,
                                        revealProgress = revealProgress,
                                        foregroundCutout = null,
                                        interactiveEditEnabled = depthHighlighted && itemSpec.id == liveDepthSpec.id,
                                        hapticsEnabled = hapticsEnabled,
                                        onUpdateSpec = null,
                                        renderCutoutLayer = false,
                                        renderGestureLayer = false,
                                        onMeasuredBoundsPx = {
                                            if (itemSpec.id == liveDepthSpec.id) {
                                                measuredNodeSizesPx["__DEPTH_TITLE__"] = it
                                            }
                                        },
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }

                            if (useDstOutMask && activeCutoutResult != null) {
                                val maskImageBitmap = remember(activeCutoutResult.maskBitmap) {
                                    activeCutoutResult.maskBitmap.asImageBitmap()
                                }
                                Box(modifier = sharedBaseTransformModifier) {
                                    BoxWithConstraints(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        val fittedMaskMod = computeFittedVideoBoxModifier(maxWidth, maxHeight, effectiveVideoRatio)
                                        androidx.compose.foundation.Canvas(modifier = fittedMaskMod) {
                                            drawImage(
                                                image = maskImageBitmap,
                                                dstSize = androidx.compose.ui.unit.IntSize(
                                                    size.width.roundToInt().coerceAtLeast(1),
                                                    size.height.roundToInt().coerceAtLeast(1)
                                                ),
                                                blendMode = androidx.compose.ui.graphics.BlendMode.DstOut
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // LAYER 3: Pixel-Locked Standalone Subject Cutout (Auto or Manual +/-)
                    // Rendered inside the IDENTICAL sharedBaseTransformModifier + fittedVideoBoxModifier so size,
                    // aspect ratio, rotation, and position are 100% locked to the underlying video frame.
                    if (showStandaloneCutoutBackdrop && activeCutoutResult != null) {
                        val activeCutout = activeCutoutResult.cutoutBitmap
                        Box(
                            modifier = sharedBaseTransformModifier
                                .zIndex(3f)
                        ) {
                            BoxWithConstraints(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                val fittedCutoutMod = computeFittedVideoBoxModifier(maxWidth, maxHeight, effectiveVideoRatio)
                                val cutoutImageBitmap = remember(activeCutout) { activeCutout.asImageBitmap() }
                                val activeCutoutEffect = if (baseChromaKey.enabled || baseEvaluatedMask.isActive || baseHasHslBands) {
                                    null
                                } else {
                                    baseVisualLook.renderEffect
                                }
                                androidx.compose.foundation.Image(
                                    bitmap = cutoutImageBitmap,
                                    contentDescription = "Synced foreground subject cutout",
                                    contentScale = if (syncedCutoutCapturedFromTexture) ContentScale.FillBounds else ContentScale.Fit,
                                    colorFilter = if (activeCutoutEffect == null) baseVisualLook.composeColorFilter else null,
                                    modifier = fittedCutoutMod.then(
                                        if (activeCutoutEffect != null) {
                                            Modifier.graphicsLayer { renderEffect = activeCutoutEffect }
                                        } else Modifier
                                    )
                                )
                            }
                        }
                    }

                    // LAYER 3.5: First-class B-Roll, Props & Motion Graphics Elements Overlay
                    if (project.visualElements.isNotEmpty()) {
                        VisualElementsCanvasOverlay(
                            elements = project.visualElements,
                            playheadMs = playheadMsForVisuals,
                            selectedElementId = liveVisualElementOverride?.id ?: selectedVisualElementId,
                            interactiveEditEnabled = !isFullscreen,
                            enableInternalGestures = false,
                            elementOverride = liveVisualElementOverride,
                            onSelectElement = { id -> onSelectVisualElement?.invoke(id) },
                            onUpdateElement = { updated ->
                                val nextList = project.visualElements.map { if (it.id == updated.id) updated else it }
                                onUpdateVisualElements?.invoke(nextList, "Moved prop")
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .zIndex(5f)
                        )
                    }

                    // LAYER 4: Direct On-Canvas Manual +/- Cutout Brush Painting Overlay
                    // Sits inside the EXACT same sharedBaseTransformModifier + fittedVideoBoxModifier so painted
                    // strokes map 1:1 onto video frame pixels across every aspect ratio and track smoothly!
                    if (isManualCutoutBrushMode && !isFullscreen && onCommitManualCutoutStroke != null) {
                        Box(
                            modifier = sharedBaseTransformModifier
                                .zIndex(40f)
                        ) {
                            BoxWithConstraints(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                val fittedBrushMod = computeFittedVideoBoxModifier(maxWidth, maxHeight, effectiveVideoRatio)
                                val trackedDx = activeCutoutResult?.trackedOffsetX ?: 0f
                                val trackedDy = activeCutoutResult?.trackedOffsetY ?: 0f
                                val latestTrackedDx by rememberUpdatedState(trackedDx)
                                val latestTrackedDy by rememberUpdatedState(trackedDy)
                                Box(
                                    modifier = fittedBrushMod
                                        .testTag("canvas_manual_cutout_brush_surface")
                                        .pointerInput(baseClip?.id, isManualCutoutBrushMode) {
                                            awaitEachGesture {
                                                val down = awaitFirstDown(requireUnconsumed = false)
                                                down.consume()
                                                val w = size.width.toFloat().coerceAtLeast(1f)
                                                val h = size.height.toFloat().coerceAtLeast(1f)
                                                isActivelyPaintingManualCutout = true
                                                val startPt = com.kimo.core.model.CutoutBrushPoint(
                                                    x = (down.position.x / w).coerceIn(0f, 1f),
                                                    y = (down.position.y / h).coerceIn(0f, 1f)
                                                )
                                                var strokePts = listOf(startPt)
                                                activeManualBrushPoints = strokePts
                                                val pointerId = down.id
                                                while (true) {
                                                    val event = awaitPointerEvent()
                                                    val change = event.changes.firstOrNull { it.id == pointerId }
                                                        ?: event.changes.firstOrNull()
                                                        ?: break
                                                    if (!change.pressed) {
                                                        change.consume()
                                                        break
                                                    }
                                                    change.consume()
                                                    val nx = (change.position.x / w).coerceIn(0f, 1f)
                                                    val ny = (change.position.y / h).coerceIn(0f, 1f)
                                                    val prev = strokePts.lastOrNull()
                                                    if (prev == null ||
                                                        hypot((nx - prev.x).toDouble(), (ny - prev.y).toDouble()) >= 0.008
                                                    ) {
                                                        strokePts = strokePts + com.kimo.core.model.CutoutBrushPoint(nx, ny)
                                                        activeManualBrushPoints = strokePts
                                                    }
                                                }
                                                isActivelyPaintingManualCutout = false
                                                activeManualBrushPoints = emptyList()
                                                if (strokePts.isNotEmpty()) {
                                                    val dx = latestTrackedDx
                                                    val dy = latestTrackedDy
                                                    val hasPriorStrokes = latestManualStrokes.isNotEmpty()
                                                    // If painting a refinement on an already-tracked frame, align into anchor coordinates
                                                    val alignedPts = if (hasPriorStrokes && (kotlin.math.abs(dx) > 0.001f || kotlin.math.abs(dy) > 0.001f)) {
                                                        strokePts.map { pt ->
                                                            com.kimo.core.model.CutoutBrushPoint(
                                                                x = (pt.x - dx).coerceIn(0f, 1f),
                                                                y = (pt.y - dy).coerceIn(0f, 1f)
                                                            )
                                                        }
                                                    } else {
                                                        strokePts
                                                    }
                                                    val newStroke = com.kimo.core.model.CutoutBrushStroke(
                                                        id = "cut_${System.nanoTime()}",
                                                        isAdd = latestCutoutBrushIsAdd,
                                                        radiusNorm = latestCutoutBrushRadius.coerceIn(0.025f, 0.16f),
                                                        points = alignedPts,
                                                        timestampUs = latestPlayheadForCutout
                                                    )
                                                    val updatedStrokes = latestManualStrokes + newStroke
                                                    // Anchor optical motion tracker on first stroke or when currently unshifted
                                                    if (!hasPriorStrokes || (kotlin.math.abs(dx) <= 0.001f && kotlin.math.abs(dy) <= 0.001f)) {
                                                        liveVideoTextureViewRef.get()?.let { tv ->
                                                            captureTextureFrameReuse(
                                                                tv = tv,
                                                                maxDim = com.kimo.core.rendering.SubjectCutoutMaskEngine.LIVE_PLAYBACK_MAX_DIM
                                                            )?.let { snap ->
                                                                cutoutMaskEngine.anchorManualTrackerToFrame(snap, updatedStrokes)
                                                            }
                                                        }
                                                    }
                                                    latestOnCommitManualStroke?.invoke(newStroke)
                                                    manualStrokeCommitNonce++
                                                }
                                            }
                                        }
                                ) {
                                    androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                                        val minDim = size.minDimension.coerceAtLeast(1f)
                                        // 1) Faint tracked preview of committed +/- strokes
                                        manualStrokesForEngine.forEach { stroke ->
                                            val strokeColor = if (stroke.isAdd) {
                                                Color(0xFF34D399).copy(alpha = 0.22f)
                                            } else {
                                                Color(0xFFF87171).copy(alpha = 0.22f)
                                            }
                                            val strokeW = (stroke.radiusNorm * minDim * 2f).coerceAtLeast(8f)
                                            if (stroke.points.size == 1) {
                                                val p = stroke.points.first()
                                                drawCircle(
                                                    color = strokeColor,
                                                    radius = strokeW * 0.5f,
                                                    center = Offset((p.x + trackedDx) * size.width, (p.y + trackedDy) * size.height)
                                                )
                                            } else if (stroke.points.size >= 2) {
                                                val path = androidx.compose.ui.graphics.Path().apply {
                                                    val first = stroke.points.first()
                                                    moveTo((first.x + trackedDx) * size.width, (first.y + trackedDy) * size.height)
                                                    for (i in 1 until stroke.points.size) {
                                                        val pt = stroke.points[i]
                                                        lineTo((pt.x + trackedDx) * size.width, (pt.y + trackedDy) * size.height)
                                                    }
                                                }
                                                drawPath(
                                                    path = path,
                                                    color = strokeColor,
                                                    style = androidx.compose.ui.graphics.drawscope.Stroke(
                                                        width = strokeW,
                                                        cap = androidx.compose.ui.graphics.StrokeCap.Round,
                                                        join = androidx.compose.ui.graphics.StrokeJoin.Round
                                                    )
                                                )
                                            }
                                        }

                                        // 2) Live glowing active finger stroke + brush ring cursor
                                        if (activeManualBrushPoints.isNotEmpty()) {
                                            val liveColor = if (cutoutBrushIsAdd) Color(0xFF34D399) else Color(0xFFF87171)
                                            val liveRadiusPx = (cutoutBrushRadiusNorm * minDim).coerceAtLeast(6f)
                                            if (activeManualBrushPoints.size >= 2) {
                                                val livePath = androidx.compose.ui.graphics.Path().apply {
                                                    val p0 = activeManualBrushPoints.first()
                                                    moveTo(p0.x * size.width, p0.y * size.height)
                                                    for (i in 1 until activeManualBrushPoints.size) {
                                                        val p = activeManualBrushPoints[i]
                                                        lineTo(p.x * size.width, p.y * size.height)
                                                    }
                                                }
                                                drawPath(
                                                    path = livePath,
                                                    color = liveColor.copy(alpha = 0.48f),
                                                    style = androidx.compose.ui.graphics.drawscope.Stroke(
                                                        width = liveRadiusPx * 2f,
                                                        cap = androidx.compose.ui.graphics.StrokeCap.Round,
                                                        join = androidx.compose.ui.graphics.StrokeJoin.Round
                                                    )
                                                )
                                            }
                                            val tip = activeManualBrushPoints.last()
                                            val tipOffset = Offset(tip.x * size.width, tip.y * size.height)
                                            drawCircle(
                                                color = liveColor.copy(alpha = 0.24f),
                                                radius = liveRadiusPx,
                                                center = tipOffset
                                            )
                                            drawCircle(
                                                color = liveColor,
                                                radius = liveRadiusPx,
                                                center = tipOffset,
                                                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx())
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Compact floating +/- quick switcher pill while painting in Manual Cutout mode
                if (isManualCutoutBrushMode && !isFullscreen) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xDD0D1017),
                        border = BorderStroke(
                            1.dp,
                            if (cutoutBrushIsAdd) Color(0xFF34D399).copy(alpha = 0.7f)
                            else Color(0xFFF87171).copy(alpha = 0.7f)
                        ),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .zIndex(206f)
                            .padding(top = 8.dp)
                            .testTag("canvas_manual_cutout_hud")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                onClick = { onCutoutBrushIsAddChange?.invoke(true) },
                                shape = CircleShape,
                                color = if (cutoutBrushIsAdd) Color(0xFF10B981).copy(alpha = 0.28f) else Color.Transparent,
                                modifier = Modifier.testTag("canvas_manual_hud_add")
                            ) {
                                Text(
                                    text = "+ Add",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (cutoutBrushIsAdd) Color(0xFF6EE7B7) else Color.White.copy(alpha = 0.7f),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                            Surface(
                                onClick = { onCutoutBrushIsAddChange?.invoke(false) },
                                shape = CircleShape,
                                color = if (!cutoutBrushIsAdd) Color(0xFFEF4444).copy(alpha = 0.28f) else Color.Transparent,
                                modifier = Modifier.testTag("canvas_manual_hud_remove")
                            ) {
                                Text(
                                    text = "− Remove",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (!cutoutBrushIsAdd) Color(0xFFFCA5A5) else Color.White.copy(alpha = 0.7f),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }

                // 1d. OpenScreen Demo Virtual Cursor & Tap Highlight Ripples Overlay
                if (screenDemo.enabled && screenDemo.cursorEnabled &&
                    (screenDemoFrame.cursorVisible || screenDemoFrame.activeRipples.isNotEmpty())
                ) {
                    androidx.compose.foundation.Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(145f)
                            .testTag("canvas_screen_demo_cursor_overlay")
                    ) {
                        drawIntoCanvas { composeCanvas ->
                            com.kimo.core.screendemo.ScreenDemoEngine.drawCursorAndRipplesOnCanvas(
                                canvas = composeCanvas.nativeCanvas,
                                width = size.width.roundToInt().coerceAtLeast(1),
                                height = size.height.roundToInt().coerceAtLeast(1),
                                spec = screenDemo,
                                frameState = screenDemoFrame
                            )
                        }
                    }
                }

                // 1e. Tap-on-Canvas Focus Aiming Reticle for Screen Demo Zoom Regions & Tap Highlights
                if (isScreenDemoFocusPickMode && onScreenDemoCanvasTap != null) {
                    val latestDemoTap by rememberUpdatedState(onScreenDemoCanvasTap)
                    val latestDemoPad by rememberUpdatedState(if (screenDemo.enabled) screenDemo.paddingFraction else 0f)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(199f)
                            .pointerInput(Unit) {
                                detectTapGestures { offset ->
                                    val pad = latestDemoPad.coerceIn(0f, 0.28f)
                                    val wPx = size.width.toFloat().coerceAtLeast(1f)
                                    val hPx = size.height.toFloat().coerceAtLeast(1f)
                                    val nx = ((offset.x / wPx - pad) / (1f - 2f * pad).coerceAtLeast(0.1f))
                                        .coerceIn(0.05f, 0.95f)
                                    val ny = ((offset.y / hPx - pad) / (1f - 2f * pad).coerceAtLeast(0.1f))
                                        .coerceIn(0.05f, 0.95f)
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    latestDemoTap(nx, ny)
                                }
                            }
                            .testTag("canvas_screen_demo_focus_picker")
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color(0xD90D1117),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 10.dp)
                        ) {
                            Text(
                                text = "Tap anywhere on screen to aim zoom & tap highlight",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            )
                        }
                    }
                }

                // 2. Stacked Visual Overlay / Image / Sticker / Graphic Layers (deterministic bottom-to-top z-order, zero resting frame)
                val canvasContext = androidx.compose.ui.platform.LocalContext.current
                activeOverlayLayers.forEachIndexed { idx, overlayLayer ->
                    val t = effectiveTransformFor(overlayLayer)
                    val overlayLocalUs = (playheadUs - overlayLayer.clip.timelineStartUs).coerceAtLeast(0L)
                    val overlayDurUs = TimelineEngine.clipDurationUs(overlayLayer.clip)
                    val overlayTr = com.kimo.core.motion.TimelineTransitionLibrary.evaluateClipTransitions(
                        inTransition = overlayLayer.clip.inTransition,
                        outTransition = overlayLayer.clip.outTransition,
                        localUs = overlayLocalUs,
                        clipDurationUs = overlayDurUs
                    )
                    val overlayClipProgress = (overlayLocalUs.toFloat() / overlayDurUs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                    val overlayRecipe = overlayLayer.clip.motionRecipeId?.let { rId ->
                        com.kimo.core.motion.MotionRecipeEngine.evaluateRecipeFrame(
                            recipeId = rId,
                            progress = overlayClipProgress,
                            intensity = overlayLayer.clip.motionRecipeIntensity,
                            speed = overlayLayer.clip.motionRecipeSpeed
                        )
                    } ?: com.kimo.core.motion.MotionRecipeFrameState.Identity
                    val overlayKeyframedBlur = MotionCurveEvaluator.evaluateBlurAt(overlayLayer.clip, overlayLocalUs) +
                        overlayTr.blurDp + overlayRecipe.blurDp
                    val overlayEffectsMerged = remember(overlayLayer.clip.effects, activeAdjustmentClips, colorCompareBefore) {
                        val own = overlayLayer.clip.effects
                        if (colorCompareBefore || activeAdjustmentClips.isEmpty()) own
                        else own + activeAdjustmentClips.flatMap { it.effects }
                    }
                    val overlayColorGrade = if (colorCompareBefore) {
                        null
                    } else {
                        com.kimo.core.rendering.StudioCompositingEngine.mergeAdjustmentColorGrades(
                            base = overlayLayer.clip.colorGrade,
                            adjustments = activeAdjustmentClips.map { it.colorGrade }
                        )
                    }
                    val overlayRestyleId = if (colorCompareBefore) {
                        null
                    } else {
                        activeAdjustmentClips.lastOrNull { !it.restylePresetId.isNullOrBlank() }?.restylePresetId
                            ?: overlayLayer.clip.restylePresetId
                    }
                    val overlayRestyleInt = activeAdjustmentClips.lastOrNull { !it.restylePresetId.isNullOrBlank() }?.restyleIntensity
                        ?: overlayLayer.clip.restyleIntensity
                    val overlayCutout = overlayLayer.clip.cutout
                    val overlayLook = remember(
                        overlayEffectsMerged,
                        overlayColorGrade,
                        overlayRestyleId,
                        overlayRestyleInt,
                        overlayCutout,
                        (overlayKeyframedBlur * 4f).roundToInt()
                    ) {
                        buildCanvasVisualLook(
                            effects = overlayEffectsMerged,
                            colorGrade = overlayColorGrade,
                            extraBlurRadius = overlayKeyframedBlur,
                            restylePresetId = overlayRestyleId,
                            restyleIntensity = overlayRestyleInt,
                            cutout = overlayCutout
                        )
                    }
                    val overlayBaseModel = resolveOverlayVisualModel(
                        asset = overlayLayer.asset,
                        clip = overlayLayer.clip,
                        playheadUs = playheadUs,
                        thumbnailsByAssetId = thumbnailsByAssetId
                    )
                    var overlayVideoFallbackBitmap by remember(overlayLayer.clip.id, overlayLayer.asset?.id) {
                        mutableStateOf<android.graphics.Bitmap?>(null)
                    }
                    LaunchedEffect(overlayLayer.asset?.id, overlayBaseModel, overlayLayer.clip.sourceStartUs) {
                        val asset = overlayLayer.asset
                        if (asset != null && asset.mediaType == MediaType.VIDEO && overlayBaseModel == null) {
                            overlayVideoFallbackBitmap = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                decodeScaledVideoFrame(
                                    context = canvasContext,
                                    asset = asset,
                                    frameUs = overlayLayer.clip.sourceStartUs.coerceAtLeast(0L),
                                    maxEdgePx = 480
                                )
                            }
                        }
                    }
                    val imageModel: Any? = overlayBaseModel ?: overlayVideoFallbackBitmap

                    val overlayMaskShape = when (overlayLayer.clip.imageMaskShape) {
                        com.kimo.core.model.ImageMaskShape.CIRCLE -> CircleShape
                        com.kimo.core.model.ImageMaskShape.ROUNDED_RECT -> RoundedCornerShape(18.dp)
                        com.kimo.core.model.ImageMaskShape.PILL -> RoundedCornerShape(50)
                        com.kimo.core.model.ImageMaskShape.NONE -> RoundedCornerShape(10.dp)
                    }
                    val overlayZ = when (overlayLayer.trackType) {
                        TrackType.STICKER, TrackType.GRAPHIC -> 50f + idx
                        else -> 10f + idx
                    }

                    val overlayAspect = remember(overlayLayer.asset?.id, overlayLayer.asset?.width, overlayLayer.asset?.height, overlayLayer.asset?.rotation) {
                        overlayLayer.asset?.let { asset ->
                            com.kimo.core.media.MediaImportEngine.resolveDisplayDimensions(asset)?.let { (w, h) ->
                                (w.toFloat() / h.toFloat().coerceAtLeast(1f)).coerceIn(0.4f, 2.6f)
                            }
                        }
                    }
                    val overlayMaxW = with(density) { (canvasWidthPx * 0.80f).toDp().coerceAtLeast(64.dp) }
                    val overlayMaxH = with(density) { (canvasHeightPx * 0.62f).toDp().coerceAtLeast(64.dp) }
                    val (overlayBoxW, overlayBoxH) = if (overlayAspect != null) {
                        val fitH = overlayMaxW / overlayAspect
                        if (fitH <= overlayMaxH) overlayMaxW to fitH else (overlayMaxH * overlayAspect) to overlayMaxH
                    } else {
                        overlayMaxW to overlayMaxH
                    }
                    val overlayBoxWPx = with(density) { overlayBoxW.toPx() }.coerceAtLeast(1f)
                    val overlayBoxHPx = with(density) { overlayBoxH.toPx() }.coerceAtLeast(1f)
                    val overlayEvaluatedMask = MotionCurveEvaluator.evaluateMaskAt(overlayLayer.clip, overlayLocalUs)
                    val overlayChromaKey = overlayLayer.clip.chromaKey
                    val overlayPrivacyBlurs = remember(overlayLayer.clip, overlayLocalUs) {
                        MotionCurveEvaluator.evaluatePrivacyBlurRegionsAt(overlayLayer.clip, overlayLocalUs)
                    }
                    val overlayFinalRenderEffect = remember(
                        overlayLook.renderEffect,
                        overlayColorGrade?.hslBands,
                        overlayColorGrade?.lensDistortion,
                        overlayColorGrade?.deflickerStrength,
                        overlayColorGrade?.filmGrain,
                        overlayColorGrade?.halation,
                        overlayColorGrade?.enabled,
                        overlayChromaKey,
                        overlayEvaluatedMask,
                        overlayPrivacyBlurs,
                        overlayBoxWPx.roundToInt(),
                        overlayBoxHPx.roundToInt()
                    ) {
                        chainLiveCompositingRenderEffect(
                            baseEffect = overlayLook.renderEffect,
                            chromaKey = overlayChromaKey,
                            mask = overlayEvaluatedMask,
                            widthPx = overlayBoxWPx,
                            heightPx = overlayBoxHPx,
                            colorGrade = overlayColorGrade,
                            privacyBlurRegions = overlayPrivacyBlurs
                        )
                    }
                    val overlayNeedsFallbackMaskClip = overlayEvaluatedMask.isActive &&
                        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
                    val overlayBlendMode = overlayLayer.clip.blendMode
                    val overlayBlendModifier = if (overlayBlendMode != com.kimo.core.model.ClipBlendMode.NORMAL) {
                        val composeBlend = com.kimo.core.rendering.StudioCompositingEngine.run {
                            overlayBlendMode.toComposeBlendMode()
                        }
                        Modifier.drawWithContent {
                            val blendPaint = Paint().apply {
                                blendMode = composeBlend
                            }
                            drawIntoCanvas { canvas ->
                                canvas.saveLayer(Rect(Offset.Zero, size), blendPaint)
                                drawContent()
                                canvas.restore()
                            }
                        }
                    } else Modifier

                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .zIndex(overlayZ)
                            .width(overlayBoxW)
                            .height(overlayBoxH)
                            .onSizeChanged { measuredNodeSizesPx[overlayLayer.clip.id] = it }
                            .then(overlayBlendModifier)
                            .graphicsLayer {
                                transformOrigin = TransformOrigin(t.anchorX, t.anchorY)
                                translationX = (t.translateX + overlayTr.translateXFraction + overlayRecipe.translateXFraction) * canvasWidthPx
                                translationY = (t.translateY + overlayTr.translateYFraction + overlayRecipe.translateYFraction) * canvasHeightPx
                                scaleX = t.scaleX * overlayTr.scaleX * overlayRecipe.scaleX * if (t.flipHorizontal) -1f else 1f
                                scaleY = t.scaleY * overlayTr.scaleY * overlayRecipe.scaleY * if (t.flipVertical) -1f else 1f
                                rotationZ = t.rotationDegrees + overlayTr.rotationDegrees + overlayRecipe.rotationDegrees
                                alpha = (t.opacity * overlayTr.alpha * overlayRecipe.alpha).coerceIn(0f, 1f)
                                if (overlayBlendMode != com.kimo.core.model.ClipBlendMode.NORMAL) {
                                    compositingStrategy = CompositingStrategy.Offscreen
                                }
                                if (overlayFinalRenderEffect != null) {
                                    renderEffect = overlayFinalRenderEffect
                                }
                            }
                            .then(
                                if (overlayNeedsFallbackMaskClip) {
                                    Modifier.clip(buildFallbackVideoMaskShape(overlayEvaluatedMask))
                                } else {
                                    Modifier.clip(overlayMaskShape)
                                }
                            )
                            .then(
                                when {
                                    overlayLayer.clip.cutout.enabled && overlayLayer.clip.cutout.backgroundColorHex != null -> {
                                        Modifier.background(Color(overlayLayer.clip.cutout.backgroundColorHex))
                                    }
                                    overlayLayer.clip.backgroundColorHex != null -> {
                                        Modifier.background(Color(overlayLayer.clip.backgroundColorHex))
                                    }
                                    else -> Modifier
                                }
                            )
                            .then(
                                if (!isFullscreen && specialCanvasSelection == null && selectedClipId == overlayLayer.clip.id) {
                                    Modifier.border(
                                        width = 1.5.dp,
                                        color = MaterialTheme.colorScheme.primary,
                                        shape = overlayMaskShape
                                    )
                                } else if (overlayLayer.clip.borderWidthDp > 0.2f) {
                                    Modifier.border(
                                        width = overlayLayer.clip.borderWidthDp.dp,
                                        color = Color(overlayLayer.clip.borderColorHex),
                                        shape = overlayMaskShape
                                    )
                                } else Modifier
                            )
                            .testTag("canvas_overlay_${overlayLayer.clip.id}")
                    ) {
                        val overlayBlurMod = if (overlayLook.renderEffect == null && overlayLook.blurDp > 0.2f) {
                            Modifier.blur(overlayLook.blurDp.dp)
                        } else Modifier
                        if (imageModel != null) {
                            AsyncImage(
                                model = imageModel,
                                contentDescription = overlayLayer.clip.label,
                                contentScale = ContentScale.Fit,
                                colorFilter = if (overlayLook.renderEffect == null) overlayLook.composeColorFilter else null,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .then(overlayBlurMod)
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = overlayLayer.clip.label.ifBlank { "Layer" },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = KimoDesign.colors.mediaStageOnSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (overlayLayer.clip.blendTintHex != null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color(overlayLayer.clip.blendTintHex).copy(alpha = 0.26f))
                            )
                        }
                        if (overlayRecipe.recipeId != null) {
                            androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                                with(com.kimo.core.motion.MotionRecipeEngine) {
                                    drawMotionRecipeOverlay(
                                        state = overlayRecipe,
                                        intensity = overlayLayer.clip.motionRecipeIntensity,
                                        label = overlayLayer.clip.label
                                    )
                                }
                            }
                        }
                    }
                }

                // 2b. Animated Doodle Layers (synced to playhead during playback and crisp preview when paused)
                if (activeDoodleLayers.isNotEmpty()) {
                    activeDoodleLayers.forEachIndexed { idx, doodleLayer ->
                        val spec = doodleLayer.clip.doodleSpec ?: return@forEachIndexed
                        val t = effectiveTransformFor(doodleLayer)
                        val doodleLocalUs = (playheadUs - doodleLayer.clip.timelineStartUs).coerceAtLeast(0L)
                        val doodleDurUs = TimelineEngine.clipDurationUs(doodleLayer.clip).coerceAtLeast(300_000L)
                        val isPausedAtStart = !isPlaying && doodleLocalUs < 80_000L
                        androidx.compose.foundation.Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .zIndex(92f + idx)
                                .graphicsLayer {
                                    transformOrigin = TransformOrigin(t.anchorX, t.anchorY)
                                    translationX = t.translateX * canvasWidthPx
                                    translationY = t.translateY * canvasHeightPx
                                    scaleX = t.scaleX * if (t.flipHorizontal) -1f else 1f
                                    scaleY = t.scaleY * if (t.flipVertical) -1f else 1f
                                    rotationZ = t.rotationDegrees
                                    alpha = t.opacity.coerceIn(0f, 1f)
                                }
                                .testTag("canvas_doodle_${doodleLayer.clip.id}")
                        ) {
                            with(StudioDoodleEngine) {
                                drawAnimatedDoodleLayer(
                                    spec = spec,
                                    localUs = doodleLocalUs,
                                    clipDurationUs = doodleDurUs,
                                    isPausedAtZero = isPausedAtStart
                                )
                            }
                        }
                    }
                }

                // 2c. Live Interactive Finger-Drawing Overlay when Doodle Studio is open
                if (isDoodleDrawMode) {
                    val liveAnimSec = remember(doodleReplayEpoch, draftDoodleSpec?.animation) {
                        androidx.compose.animation.core.Animatable(0f)
                    }
                    LaunchedEffect(doodleReplayEpoch, draftDoodleSpec?.animation, draftDoodleSpec?.strokes?.size) {
                        liveAnimSec.snapTo(0f)
                        while (true) {
                            liveAnimSec.animateTo(
                                targetValue = 6f,
                                animationSpec = tween(durationMillis = 6000, easing = LinearEasing)
                            )
                            liveAnimSec.snapTo(0f)
                        }
                    }
                    val latestOnStart by rememberUpdatedState(onDoodleDragStart)
                    val latestOnMove by rememberUpdatedState(onDoodleDragMove)
                    val latestOnEnd by rememberUpdatedState(onDoodleDragEnd)

                    androidx.compose.foundation.Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(190f)
                            .pointerInput(isDoodleDrawMode, canvasWidthPx, canvasHeightPx) {
                                detectDragGestures(
                                    onDragStart = { offset ->
                                        latestOnStart?.invoke(
                                            (offset.x / canvasWidthPx).coerceIn(0f, 1f),
                                            (offset.y / canvasHeightPx).coerceIn(0f, 1f)
                                        )
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        val pos = change.position
                                        latestOnMove?.invoke(
                                            (pos.x / canvasWidthPx).coerceIn(0f, 1f),
                                            (pos.y / canvasHeightPx).coerceIn(0f, 1f)
                                        )
                                    },
                                    onDragEnd = { latestOnEnd?.invoke() },
                                    onDragCancel = { latestOnEnd?.invoke() }
                                )
                            }
                            .testTag("studio_doodle_draw_canvas")
                    ) {
                        val committed = draftDoodleSpec
                        if (committed != null && committed.strokes.isNotEmpty()) {
                            with(StudioDoodleEngine) {
                                drawAnimatedDoodleLayer(
                                    spec = committed,
                                    localUs = (liveAnimSec.value * 1_000_000f).toLong(),
                                    clipDurationUs = 3_000_000L,
                                    isPausedAtZero = false
                                )
                            }
                        }
                        val active = activeDraftStroke
                        if (active != null && active.points.size >= 2) {
                            with(StudioDoodleEngine) {
                                drawAnimatedDoodleLayer(
                                    spec = com.kimo.core.model.DoodleLayerSpec(
                                        strokes = listOf(active),
                                        animation = com.kimo.core.model.DoodleAnimationType.STATIC
                                    ),
                                    localUs = 0L,
                                    clipDurationUs = 1_000_000L,
                                    isPausedAtZero = true
                                )
                            }
                        }
                    }
                }

                // 2d. Non-destructive Instagram Reels / Shorts Safe Zone Overlay
                if (showSafeZoneOverlay) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(195f)
                            .testTag("studio_reels_safe_zone_overlay")
                    ) {
                        androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                            val topBandH = size.height * 0.13f
                            val bottomBandH = size.height * 0.24f
                            val rightRailW = size.width * 0.17f
                            val dangerTint = Color(0xFFEF232C).copy(alpha = 0.20f)
                            val guideStroke = Color(0xFF38BDF8).copy(alpha = 0.85f)
                            val dash = androidx.compose.ui.graphics.PathEffect.dashPathEffect(
                                floatArrayOf(10f, 8f),
                                0f
                            )

                            // Top Reels header / camera occlusion margin
                            drawRect(
                                color = dangerTint,
                                topLeft = Offset.Zero,
                                size = androidx.compose.ui.geometry.Size(size.width, topBandH)
                            )
                            // Bottom handle, caption & audio ticker occlusion margin
                            drawRect(
                                color = dangerTint,
                                topLeft = Offset(0f, size.height - bottomBandH),
                                size = androidx.compose.ui.geometry.Size(size.width, bottomBandH)
                            )
                            // Right interaction column (Like / Comment / Share / Audio)
                            drawRect(
                                color = dangerTint,
                                topLeft = Offset(size.width - rightRailW, topBandH),
                                size = androidx.compose.ui.geometry.Size(
                                    rightRailW,
                                    (size.height - topBandH - bottomBandH).coerceAtLeast(0f)
                                )
                            )
                            // Safe content box outline
                            val safeLeft = size.width * 0.04f
                            val safeWidth = (size.width - rightRailW - safeLeft).coerceAtLeast(0f)
                            val safeHeight = (size.height - topBandH - bottomBandH).coerceAtLeast(0f)
                            drawRect(
                                color = guideStroke,
                                topLeft = Offset(safeLeft, topBandH),
                                size = androidx.compose.ui.geometry.Size(safeWidth, safeHeight),
                                style = androidx.compose.ui.graphics.drawscope.Stroke(
                                    width = 1.6f,
                                    pathEffect = dash
                                )
                            )
                            // Simulated Reels right-rail interaction circles
                            val railCx = size.width - rightRailW * 0.5f
                            val iconStartY = size.height - bottomBandH - size.height * 0.28f
                            val iconGap = size.height * 0.068f
                            repeat(4) { idx ->
                                drawCircle(
                                    color = Color.White.copy(alpha = 0.34f),
                                    radius = (rightRailW * 0.23f).coerceAtLeast(6f),
                                    center = Offset(railCx, iconStartY + idx * iconGap)
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color(0xCC0A0B0E),
                            border = BorderStroke(0.75.dp, Color(0xFF38BDF8).copy(alpha = 0.65f)),
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 6.dp)
                        ) {
                            Text(
                                text = "REELS SAFE ZONE",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF38BDF8),
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                // 3. Brand Kit Logo Watermark (respects enabled, corner position, scale & opacity)
                val logoFile = if (project.brandKit.watermarkEnabled) {
                    project.brandKit.logoAssetId?.let { File(it) }?.takeIf { it.exists() }
                } else null
                if (logoFile != null) {
                    val watermarkAlign = when (project.brandKit.watermarkPosition) {
                        com.kimo.core.model.BrandWatermarkPosition.TOP_LEFT -> Alignment.TopStart
                        com.kimo.core.model.BrandWatermarkPosition.TOP_RIGHT -> Alignment.TopEnd
                        com.kimo.core.model.BrandWatermarkPosition.BOTTOM_LEFT -> Alignment.BottomStart
                        com.kimo.core.model.BrandWatermarkPosition.BOTTOM_RIGHT -> Alignment.BottomEnd
                    }
                    val logoSizeDp = (36f * project.brandKit.watermarkScale.coerceIn(0.6f, 1.8f)).dp
                    AsyncImage(
                        model = logoFile,
                        contentDescription = "Brand logo watermark",
                        contentScale = ContentScale.Crop,
                        alpha = project.brandKit.watermarkOpacity.coerceIn(0.1f, 1f),
                        modifier = Modifier
                            .align(watermarkAlign)
                            .zIndex(140f)
                            .padding(KimoSpacing.xs)
                            .size(logoSizeDp)
                            .clip(MaterialTheme.shapes.small)
                    )
                }

                // 4. Interactive Styled Text Track Overlays (frameless direct touch, always above media & stickers)
                activeTextLayers.forEachIndexed { idx, textLayer ->
                    val t = effectiveTransformFor(textLayer)
                    val style = textLayer.clip.textStyle
                    val textLocalUs = (playheadUs - textLayer.clip.timelineStartUs).coerceAtLeast(0L)
                    val textDurUs = TimelineEngine.clipDurationUs(textLayer.clip).coerceAtLeast(1L)
                    val textTr = com.kimo.core.motion.TimelineTransitionLibrary.evaluateClipTransitions(
                        inTransition = textLayer.clip.inTransition,
                        outTransition = textLayer.clip.outTransition,
                        localUs = textLocalUs,
                        clipDurationUs = textDurUs
                    )
                    val textLook = remember(textLayer.clip.effects, (textTr.blurDp * 4f).roundToInt()) {
                        buildCanvasVisualLook(effects = textLayer.clip.effects, extraBlurRadius = textTr.blurDp)
                    }

                    // Live text motion evaluation driven by playhead + custom speed/intensity/loop controls
                    val speedMul = style.motionSpeed.coerceIn(0.4f, 2.5f)
                    val intensityMul = style.motionIntensity.coerceIn(0.3f, 1.8f)
                    val animDurUs = (650_000f / speedMul).coerceAtLeast(180_000f)
                    val effectiveLocalUs = if (style.loopMotion) {
                        val loopPeriodUs = (animDurUs * 2.2f).toLong().coerceAtLeast(500_000L)
                        textLocalUs % loopPeriodUs
                    } else {
                        textLocalUs
                    }
                    val rawAnimProgress = (effectiveLocalUs.toFloat() / animDurUs).coerceIn(0f, 1f)
                    val isPausedAtStart = !isPlaying && textLocalUs < 120_000L
                    val animProgress = if (isPausedAtStart) 1f else rawAnimProgress
                    val clipProgress = (textLocalUs.toFloat() / textDurUs.toFloat()).coerceIn(0f, 1f)
                    val wavePeriodUs = (220_000.0 / speedMul).coerceAtLeast(80_000.0)
                    val waveVal = if (isPausedAtStart) 0f else kotlin.math.sin((textLocalUs / wavePeriodUs) * Math.PI).toFloat()
                    val motionScale = when (style.motion) {
                        com.kimo.core.model.TextOverlayMotion.POP_IN -> {
                            val peak = 0.12f * intensityMul
                            if (animProgress < 0.6f) (1f - 0.45f * intensityMul).coerceAtLeast(0.35f) + (animProgress / 0.6f) * (0.45f * intensityMul + peak)
                            else (1f + peak) - ((animProgress - 0.6f) / 0.4f) * peak
                        }
                        com.kimo.core.model.TextOverlayMotion.BOUNCE -> 1f + 0.08f * intensityMul * abs(waveVal)
                        com.kimo.core.model.TextOverlayMotion.ZOOM_BURST -> (1f + 0.45f * intensityMul) - (0.45f * intensityMul) * animProgress
                        else -> 1f
                    }
                    val motionOffsetX = when (style.motion) {
                        com.kimo.core.model.TextOverlayMotion.SLIDE_LEFT -> (1f - animProgress) * (-48f * intensityMul)
                        else -> 0f
                    }
                    val motionOffsetY = when (style.motion) {
                        com.kimo.core.model.TextOverlayMotion.SLIDE_UP -> (1f - animProgress) * (38f * intensityMul)
                        com.kimo.core.model.TextOverlayMotion.WAVE -> waveVal * (7f * intensityMul)
                        com.kimo.core.model.TextOverlayMotion.BOUNCE -> -abs(waveVal) * (9f * intensityMul)
                        else -> 0f
                    }
                    val motionLetterSpacingExtra = when (style.motion) {
                        com.kimo.core.model.TextOverlayMotion.TRACKING_EXPAND -> (1f - animProgress) * (6.5f * intensityMul)
                        else -> 0f
                    }
                    val motionAlpha = when (style.motion) {
                        com.kimo.core.model.TextOverlayMotion.FADE_GLOW ->
                            if (isPausedAtStart) 1f else (0.45f + 0.55f * abs(waveVal)).coerceIn(0.4f, 1f)
                        com.kimo.core.model.TextOverlayMotion.POP_IN,
                        com.kimo.core.model.TextOverlayMotion.SLIDE_UP,
                        com.kimo.core.model.TextOverlayMotion.SLIDE_LEFT,
                        com.kimo.core.model.TextOverlayMotion.ZOOM_BURST,
                        com.kimo.core.model.TextOverlayMotion.TRACKING_EXPAND ->
                            if (isPausedAtStart) 1f else (animProgress * 2.1f).coerceIn(0.15f, 1f)
                        else -> 1f
                    }

                    val rawText = if (style.uppercase) textLayer.clip.label.uppercase() else textLayer.clip.label
                    val displayText = if (style.motion == com.kimo.core.model.TextOverlayMotion.TYPEWRITER && !isPausedAtStart) {
                        val visibleChars = (rawText.length * animProgress).roundToInt().coerceIn(1, rawText.length.coerceAtLeast(1))
                        rawText.take(visibleChars)
                    } else {
                        rawText
                    }

                    // Active word / accent word highlighting when multiple words are present
                    val words = remember(displayText) { displayText.split(" ").filter { it.isNotEmpty() } }
                    val activeWordIdx = if (words.size > 1) {
                        (clipProgress * words.size).toInt().coerceIn(0, words.lastIndex)
                    } else -1
                    val styledAnnotatedText = remember(displayText, activeWordIdx, style.textColorHex, style.activeColorHex, style.accentColorHex) {
                        buildAnnotatedString {
                            if (words.size <= 1) {
                                withStyle(SpanStyle(color = Color(style.textColorHex))) {
                                    append(displayText)
                                }
                            } else {
                                words.forEachIndexed { idx, word ->
                                    if (idx > 0) append(" ")
                                    val wordColor = when {
                                        idx == activeWordIdx && (style.activeColorHex and 0x00FFFFFFL) != (style.textColorHex and 0x00FFFFFFL) ->
                                            Color(style.activeColorHex)
                                        idx == words.lastIndex && (style.accentColorHex and 0x00FFFFFFL) != (style.textColorHex and 0x00FFFFFFL) ->
                                            Color(style.accentColorHex)
                                        else -> Color(style.textColorHex)
                                    }
                                    withStyle(SpanStyle(color = wordColor)) {
                                        append(word)
                                    }
                                }
                            }
                        }
                    }

                    val textAlign = when (style.alignment) {
                        "left" -> TextAlign.Start
                        "right" -> TextAlign.End
                        else -> TextAlign.Center
                    }
                    val frameScaleFactor = (canvasWidthPx / with(density) { 340.dp.toPx() }).coerceIn(0.55f, 1.45f)
                    val scaledFontSp = (style.fontSizeSp * frameScaleFactor).coerceIn(10f, 64f).sp
                    val textShadow = if (style.shadowEnabled || style.motion == com.kimo.core.model.TextOverlayMotion.FADE_GLOW) {
                        Shadow(
                            color = if (style.motion == com.kimo.core.model.TextOverlayMotion.FADE_GLOW) {
                                Color(style.accentColorHex)
                            } else {
                                Color(style.shadowColorHex)
                            },
                            offset = Offset(0f, 2f),
                            blurRadius = if (style.motion == com.kimo.core.model.TextOverlayMotion.FADE_GLOW) {
                                (style.shadowBlurRadius * 1.6f).coerceIn(6f, 28f)
                            } else {
                                style.shadowBlurRadius.coerceIn(1f, 24f)
                            }
                        )
                    } else null

                    val isBorderlessText = style.backgroundAlpha <= 0.01f
                    val textShape = RoundedCornerShape(style.cornerRadiusDp.dp)
                    val bgColor = if (isBorderlessText) {
                        Color.Transparent
                    } else {
                        Color(style.backgroundColorHex).copy(alpha = style.backgroundAlpha.coerceIn(0f, 1f))
                    }

                    val textRecipe = textLayer.clip.motionRecipeId?.let { rId ->
                        com.kimo.core.motion.MotionRecipeEngine.evaluateRecipeFrame(
                            recipeId = rId,
                            progress = clipProgress,
                            intensity = textLayer.clip.motionRecipeIntensity,
                            speed = textLayer.clip.motionRecipeSpeed
                        )
                    } ?: com.kimo.core.motion.MotionRecipeFrameState.Identity

                    val isTextSelectedOnCanvas = !isFullscreen && specialCanvasSelection == null && selectedClipId == textLayer.clip.id
                    Surface(
                        shape = textShape,
                        color = bgColor,
                        border = if (isTextSelectedOnCanvas) {
                            BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                        } else null,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .zIndex(100f + idx)
                            .widthIn(max = with(density) { (canvasWidthPx * 0.90f).toDp() })
                            .onSizeChanged { measuredNodeSizesPx[textLayer.clip.id] = it }
                            .graphicsLayer {
                                transformOrigin = TransformOrigin(t.anchorX, t.anchorY)
                                translationX = (t.translateX + textTr.translateXFraction + textRecipe.translateXFraction) * canvasWidthPx + motionOffsetX
                                translationY = (t.translateY + textTr.translateYFraction + textRecipe.translateYFraction) * canvasHeightPx + motionOffsetY
                                scaleX = t.scaleX * textTr.scaleX * motionScale * textRecipe.scaleX
                                scaleY = t.scaleY * textTr.scaleY * motionScale * textRecipe.scaleY
                                rotationZ = t.rotationDegrees + textTr.rotationDegrees + textRecipe.rotationDegrees
                                alpha = (t.opacity * textTr.alpha * motionAlpha * textRecipe.alpha).coerceIn(0f, 1f)
                                if (textLook.renderEffect != null) {
                                    renderEffect = textLook.renderEffect
                                }
                            }
                            .testTag("canvas_text_${textLayer.clip.id}")
                    ) {
                        Box(
                            modifier = Modifier.padding(
                                horizontal = if (isBorderlessText) 6.dp else 12.dp,
                                vertical = if (isBorderlessText) 2.dp else 6.dp
                            ),
                            contentAlignment = Alignment.Center
                        ) {
                            val textFontFamily = remember(style.fontKey, canvasContext) {
                                com.kimo.core.fonts.FontCatalogRepository.resolveComposeFontFamily(
                                    canvasContext,
                                    style.fontKey
                                )
                            }
                            val baseTypography = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = textFontFamily,
                                fontSize = scaledFontSp,
                                fontWeight = if (style.bold) FontWeight.ExtraBold else FontWeight.Medium,
                                fontStyle = if (style.italic) androidx.compose.ui.text.font.FontStyle.Italic else androidx.compose.ui.text.font.FontStyle.Normal,
                                letterSpacing = (style.letterSpacingSp + motionLetterSpacingExtra).sp,
                                textAlign = textAlign
                            )
                            if (style.outlineEnabled && style.outlineWidthDp > 0.2f) {
                                Text(
                                    text = displayText,
                                    style = baseTypography.copy(
                                        drawStyle = androidx.compose.ui.graphics.drawscope.Stroke(
                                            width = with(density) { (style.outlineWidthDp * 1.6f).dp.toPx() },
                                            join = androidx.compose.ui.graphics.StrokeJoin.Round
                                        )
                                    ),
                                    color = Color(style.outlineColorHex),
                                    maxLines = 4,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = styledAnnotatedText,
                                style = baseTypography.copy(shadow = textShadow),
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // 5. Interactive Live Styled Subtitle Overlay (1:1 frame-proportional parity with MP4 burn-in)
                // Gestures (drag, pinch-zoom, rotate, tap) are owned by the unified strict-hierarchy canvas controller.
                if (activeSubtitleCue != null) {
                    val style = liveSubtitleStyle
                    val frame = SubtitleStyleEngine.evaluateRenderFrame(
                        cue = activeSubtitleCue,
                        playheadUs = playheadUs,
                        style = style,
                        displayMode = subtitleDisplayMode
                    )
                    val subNormX = style.horizontalPosition.coerceIn(0.05f, 0.95f)
                    val subNormY = style.verticalPosition.coerceIn(0.05f, 0.95f)
                    val isCaptionSelected = !isFullscreen &&
                        (specialCanvasSelection == "SUBTITLE" || selectedLayer?.trackType == TrackType.SUBTITLE)

                    KimoAnimatedSubtitleOverlay(
                        frame = frame,
                        style = style,
                        frameWidthPx = canvasWidthPx,
                        frameHeightPx = canvasHeightPx,
                        onClick = null,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .zIndex(160f)
                            .onSizeChanged { measuredNodeSizesPx["__SUBTITLE__"] = it }
                            .graphicsLayer {
                                translationX = (subNormX - 0.5f) * canvasWidthPx
                                translationY = (subNormY - 0.5f) * canvasHeightPx +
                                    frame.translateYFraction * canvasHeightPx
                                rotationZ = style.rotationDegrees.coerceIn(-45f, 45f)
                            }
                            .then(
                                if (isCaptionSelected) {
                                    Modifier.border(
                                        width = 1.5.dp,
                                        color = MaterialTheme.colorScheme.primary,
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                } else Modifier
                            )
                            .testTag("studio_live_subtitle_overlay")
                    )
                }

                // 5.1. Barsol Procedural Graphic Cards (Fanned 3D UI Decks, Silhouette Flip Cards, Kinetic Slams)
                if (project.barsolCardDecks.isNotEmpty() ||
                    project.barsolSilhouetteCards.isNotEmpty() ||
                    project.barsolKineticCards.isNotEmpty()
                ) {
                    val activeSilSpec = remember(project.barsolSilhouetteCards, playheadUs) {
                        project.barsolSilhouetteCards.firstOrNull { playheadUs in it.startUs..it.endUs }
                    }
                    val activeSilCutout = remember(activeSilSpec, liveCutoutForBarsol) {
                        val bmp = liveCutoutForBarsol?.cutoutBitmap
                        if (activeSilSpec != null && activeSilSpec.useCutoutSilhouette && bmp != null && !bmp.isRecycled) {
                            val w = bmp.width
                            val h = bmp.height
                            val px = IntArray(w * h)
                            bmp.getPixels(px, 0, w, 0, 0, w, h)
                            val alpha = FloatArray(w * h) { i -> ((px[i] ushr 24) and 0xFF) / 255f }
                            com.kimo.core.rendering.SubjectDepthCompositeEffect.buildSilhouetteBitmap(
                                width = w,
                                height = h,
                                maskAlpha = com.kimo.core.rendering.SubjectDepthCompositeEffect.applySteepSigmoid(alpha),
                                silhouetteColorArgb = activeSilSpec.theme.subjectHex.toInt()
                            )
                        } else null
                    }
                    DisposableEffect(activeSilCutout) {
                        onDispose {
                            if (activeSilCutout != null && !activeSilCutout.isRecycled) {
                                activeSilCutout.recycle()
                            }
                        }
                    }
                    val barsolCardsTypefaceCache = remember { mutableMapOf<com.kimo.core.rendering.BarsolFontRole, android.graphics.Typeface>() }
                    androidx.compose.foundation.Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(166f)
                            .testTag("studio_barsol_graphic_cards_overlay")
                    ) {
                        drawIntoCanvas { composeCanvas ->
                            com.kimo.core.rendering.ProceduralGraphicCardsRenderer.drawAllAt(
                                context = canvasContext,
                                canvas = composeCanvas.nativeCanvas,
                                widthPx = size.width,
                                heightPx = size.height,
                                decks = project.barsolCardDecks,
                                silhouetteCards = project.barsolSilhouetteCards,
                                kineticCards = project.barsolKineticCards,
                                silhouetteCutout = activeSilCutout,
                                presentationTimeUs = playheadUs,
                                typefaceCache = barsolCardsTypefaceCache
                            )
                        }
                    }
                }

                // 5.2. Barsol Vector Curved-Path Captions (Arc Under Shoulders, Overhead & 360° Orbit)
                if (project.barsolCurvedCaptions.isNotEmpty()) {
                    val curvedTypefaceCache = remember { mutableMapOf<com.kimo.core.rendering.BarsolFontRole, android.graphics.Typeface>() }
                    androidx.compose.foundation.Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(168f)
                            .testTag("studio_barsol_curved_captions_overlay")
                    ) {
                        drawIntoCanvas { composeCanvas ->
                            com.kimo.core.rendering.CurvedPathCaptionRenderer.drawCurvedCaptionsAt(
                                context = canvasContext,
                                canvas = composeCanvas.nativeCanvas,
                                widthPx = size.width,
                                heightPx = size.height,
                                cues = project.barsolCurvedCaptions,
                                safeZone = project.subjectSafeZone,
                                presentationTimeUs = playheadUs,
                                typefaceCache = curvedTypefaceCache
                            )
                        }
                    }
                }

                // 5.3. Barsol Live Shader Transition Cue Overlay (1:1 timed visual feedback matching GL export)
                val activeBarsolShaderCue = remember(project.barsolShaderCues, playheadUs) {
                    project.barsolShaderCues.firstOrNull { it.enabled && playheadUs in it.startUs..it.endUs }
                }
                if (activeBarsolShaderCue != null) {
                    val shaderProgress = com.kimo.core.rendering.TimedShaderMath.evaluateTimedProgress(
                        startUs = activeBarsolShaderCue.startUs,
                        endUs = activeBarsolShaderCue.endUs,
                        presentationTimeUs = playheadUs
                    )
                    val shaderIntensity = activeBarsolShaderCue.intensity.coerceIn(0f, 1.5f)
                    androidx.compose.foundation.Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(172f)
                            .testTag("studio_barsol_shader_preview_overlay")
                    ) {
                        val pulse = kotlin.math.sin(shaderProgress * Math.PI).toFloat().coerceIn(0f, 1f)
                        when (activeBarsolShaderCue.shaderType) {
                            com.kimo.core.rendering.BarsolShaderType.WHIP_PAN_PILLAR_WIPE -> {
                                val pillarW = size.width * 0.14f
                                val xCenter = shaderProgress * (size.width + pillarW * 2f) - pillarW
                                drawRect(
                                    color = Color.White.copy(alpha = (0.94f * shaderIntensity).coerceIn(0f, 1f)),
                                    topLeft = Offset(xCenter - pillarW * 0.5f, 0f),
                                    size = androidx.compose.ui.geometry.Size(pillarW, size.height)
                                )
                            }
                            com.kimo.core.rendering.BarsolShaderType.ANAMORPHIC_RED_LIGHT_LEAK -> {
                                val flareAlpha = (pulse * 0.62f * shaderIntensity).coerceIn(0f, 0.85f)
                                drawRect(
                                    brush = androidx.compose.ui.graphics.Brush.horizontalGradient(
                                        colors = listOf(
                                            Color(0xFFC81912).copy(alpha = flareAlpha),
                                            Color(0xFFC81912).copy(alpha = flareAlpha * 0.25f),
                                            Color.Transparent
                                        )
                                    )
                                )
                            }
                            com.kimo.core.rendering.BarsolShaderType.IRIS_SLIT_SPLIT -> {
                                val slitH = (size.height * 0.5f * (1f - pulse)).coerceAtLeast(0f)
                                if (slitH > 2f) {
                                    drawRect(color = Color(0xFF0A0A0A), topLeft = Offset.Zero, size = androidx.compose.ui.geometry.Size(size.width, slitH))
                                    drawRect(color = Color(0xFF0A0A0A), topLeft = Offset(0f, size.height - slitH), size = androidx.compose.ui.geometry.Size(size.width, slitH))
                                }
                            }
                            com.kimo.core.rendering.BarsolShaderType.EMBER_BURN_DISSOLVE -> {
                                val burnAlpha = (pulse * 0.55f * shaderIntensity).coerceIn(0f, 0.78f)
                                drawCircle(
                                    color = Color(0xFFFF6A1A).copy(alpha = burnAlpha),
                                    radius = size.minDimension * (0.12f + shaderProgress * 0.42f),
                                    center = Offset(size.width * 0.5f, size.height * 0.48f),
                                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 16.dp.toPx())
                                )
                            }
                            com.kimo.core.rendering.BarsolShaderType.PIXELATE_REVEAL -> {
                                val snapAlpha = ((1f - shaderProgress) * 0.28f * shaderIntensity).coerceIn(0f, 0.4f)
                                if (snapAlpha > 0.02f) {
                                    drawRect(color = Color.White.copy(alpha = snapAlpha))
                                }
                            }
                        }
                    }
                }

                // 5a. Luminous Gemini Dotted-Sheet AI Working Shimmer directly over the Video Canvas
                GeminiDottedSheetOverlay(
                    state = aiOverlayState,
                    onCancel = onCancelAiOverlay,
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(320f)
                )

                // 5b. Live Split-Collage Multi-Panel Gutters & Active 33-Frame Studio Overlay
                val splitSpec = project.splitCollage
                if (splitSpec != null && !isTransforming) {
                    val splitRects = remember(splitSpec) {
                        com.kimo.feature.camera.presentation.components.computeMultiPanelNormalizedRects(splitSpec)
                    }
                    val isPipSplit = splitSpec.layout == com.kimo.feature.camera.domain.model.MultiPanelLayoutStyle.TWO_PIP_FLOAT
                    androidx.compose.foundation.Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(175f)
                            .testTag("studio_canvas_split_collage_overlay")
                    ) {
                        val w = size.width
                        val h = size.height
                        val gutterPx = splitSpec.gutterWidthDp.dp.toPx()
                        val cornerPx = splitSpec.panelCornerRadiusDp.dp.toPx()
                        val maskPath = androidx.compose.ui.graphics.Path().apply {
                            fillType = androidx.compose.ui.graphics.PathFillType.EvenOdd
                            addRect(androidx.compose.ui.geometry.Rect(0f, 0f, w, h))
                            splitRects.forEachIndexed { idx, r ->
                                if (isPipSplit && idx == 1) return@forEachIndexed
                                val l = r.left * w + if (r.left > 0.001f) gutterPx * 0.5f else 0f
                                val t = r.top * h + if (r.top > 0.001f) gutterPx * 0.5f else 0f
                                val ri = r.right * w - if (r.right < 0.999f) gutterPx * 0.5f else 0f
                                val bo = r.bottom * h - if (r.bottom < 0.999f) gutterPx * 0.5f else 0f
                                addRoundRect(
                                    androidx.compose.ui.geometry.RoundRect(
                                        left = l,
                                        top = t,
                                        right = ri.coerceAtLeast(l + 4f),
                                        bottom = bo.coerceAtLeast(t + 4f),
                                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(cornerPx, cornerPx)
                                    )
                                )
                            }
                        }
                        drawPath(path = maskPath, color = Color(0xFF0A0B0E))
                        splitRects.forEachIndexed { idx, r ->
                            val l = r.left * w + if (r.left > 0.001f && !isPipSplit) gutterPx * 0.5f else 0f
                            val t = r.top * h + if (r.top > 0.001f && !isPipSplit) gutterPx * 0.5f else 0f
                            val ri = r.right * w - if (r.right < 0.999f && !isPipSplit) gutterPx * 0.5f else 0f
                            val bo = r.bottom * h - if (r.bottom < 0.999f && !isPipSplit) gutterPx * 0.5f else 0f
                            val cr = if (isPipSplit && idx == 1) cornerPx * 1.4f else cornerPx
                            drawRoundRect(
                                color = Color.White.copy(alpha = if (isPipSplit && idx == 1) 0.72f else 0.28f),
                                topLeft = Offset(l, t),
                                size = androidx.compose.ui.geometry.Size((ri - l).coerceAtLeast(2f), (bo - t).coerceAtLeast(2f)),
                                cornerRadius = androidx.compose.ui.geometry.CornerRadius(cr, cr),
                                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.2.dp.toPx())
                            )
                        }
                    }
                }
                val projectFrame = project.activeFrame
                if (projectFrame != null && projectFrame.isActive) {
                    val frameStamp = remember(project.createdAt, playheadUs / 1_000_000L) {
                        com.kimo.feature.camera.sensors.CameraLiveStampData(
                            epochMillis = project.createdAt + (playheadUs / 1000L).coerceAtLeast(0L),
                            locationPermissionGranted = false
                        )
                    }
                    com.kimo.feature.camera.presentation.components.CameraLiveFrameOverlay(
                        customization = projectFrame,
                        stampData = frameStamp,
                        exifSummary = "${project.frameRateNumerator}fps · ${project.aspectRatio.label}",
                        isCompactPreviewCard = false,
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(176f)
                    )
                }

                // 6. Frameless Center + Rule-of-Thirds + Safe-Zone Magnetic Guides (only while actively dragging/pinching/rotating)
                if (isTransforming) {
                    val centerGuideColor = MaterialTheme.colorScheme.primary
                    val thirdsGuideColor = Color(0xFFF59E0B)
                    val safeZoneGuideColor = Color(0xFF38BDF8)
                    androidx.compose.foundation.Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(200f)
                            .testTag("canvas_magnetic_snap_guides")
                    ) {
                        // Subtle Rule-of-Thirds grid while transforming
                        val subtleGrid = Color.White.copy(alpha = 0.14f)
                        val thirdW = size.width / 3f
                        val thirdH = size.height / 3f
                        drawLine(subtleGrid, Offset(thirdW, 0f), Offset(thirdW, size.height), strokeWidth = 0.8.dp.toPx())
                        drawLine(subtleGrid, Offset(thirdW * 2f, 0f), Offset(thirdW * 2f, size.height), strokeWidth = 0.8.dp.toPx())
                        drawLine(subtleGrid, Offset(0f, thirdH), Offset(size.width, thirdH), strokeWidth = 0.8.dp.toPx())
                        drawLine(subtleGrid, Offset(0f, thirdH * 2f), Offset(size.width, thirdH * 2f), strokeWidth = 0.8.dp.toPx())

                        // Active locked vertical magnetic snap line
                        snappedGuideX?.let { gx ->
                            val xPx = (0.5f + gx) * size.width
                            val lineColor = when {
                                abs(gx) < 0.01f -> centerGuideColor
                                abs(abs(gx) - 0.1667f) < 0.02f -> thirdsGuideColor
                                else -> safeZoneGuideColor
                            }
                            drawLine(
                                color = lineColor.copy(alpha = 0.92f),
                                start = Offset(xPx, 0f),
                                end = Offset(xPx, size.height),
                                strokeWidth = 1.5.dp.toPx()
                            )
                        }
                        // Active locked horizontal magnetic snap line
                        snappedGuideY?.let { gy ->
                            val yPx = (0.5f + gy) * size.height
                            val lineColor = when {
                                abs(gy) < 0.01f -> centerGuideColor
                                abs(abs(gy) - 0.1667f) < 0.02f -> thirdsGuideColor
                                else -> safeZoneGuideColor
                            }
                            drawLine(
                                color = lineColor.copy(alpha = 0.92f),
                                start = Offset(0f, yPx),
                                end = Offset(size.width, yPx),
                                strokeWidth = 1.5.dp.toPx()
                            )
                        }
                    }
                }
                if (isTransforming || isTransformingSpecial) {
                    Surface(
                        shape = CircleShape,
                        color = KimoDesign.colors.mediaStageBackground.copy(alpha = 0.88f),
                        border = if (!LocalStudioBorderless.current) BorderStroke(0.8.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)) else null,
                        shadowElevation = 0.dp,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .zIndex(201f)
                            .padding(top = 8.dp)
                            .testTag("canvas_transform_readout_pill")
                    ) {
                        val badgePrefix = activeGestureTargetBadge?.let { "$it · " }.orEmpty()
                        val readout = when {
                            isTransformingSpecial && liveVisualElementOverride != null -> {
                                val el = liveVisualElementOverride!!
                                "${badgePrefix}${(el.scale * 100f).roundToInt()}% • ${el.rotation.roundToInt()}°"
                            }
                            isTransformingSpecial && specialCanvasSelection == "SUBTITLE" -> {
                                "${badgePrefix}${liveSubtitleStyle.fontSizeSp.roundToInt()}sp • ${liveSubtitleStyle.rotationDegrees.roundToInt()}°"
                            }
                            isTransformingSpecial && specialCanvasSelection == "DEPTH_TITLE" -> {
                                "${badgePrefix}${(liveDepthSpec.scaleFactor * 100f).roundToInt()}% • ${liveDepthSpec.rotationDegrees.roundToInt()}°"
                            }
                            else -> {
                                "${badgePrefix}${(liveTransform.scaleX * 100f).roundToInt()}% • ${liveTransform.rotationDegrees.roundToInt()}°"
                            }
                        }
                        Text(
                            text = readout,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = KimoDesign.colors.mediaStageOnSurface,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                // On-canvas corner handles for Delete (top-left), Rotate (top-right), and Resize (bottom-right)
                // on the currently selected foreground layer (not shown on base full-screen video or during mode overlays).
                if (!isFullscreen &&
                    !isDoodleDrawMode &&
                    !isMaskEditMode &&
                    !isMotionTrackMode &&
                    !isPrivacyBlurEditMode &&
                    !isManualCutoutBrushMode &&
                    !isChromaEyedropperActive &&
                    !isHslCanvasTouchActive
                ) {
                    val handleTarget = resolveCurrentlySelectedTarget()
                    val latestOnDeleteAsset by rememberUpdatedState(onDeleteAsset)
                    val latestOnUpdateTransform by rememberUpdatedState(onUpdateTransform)
                    val latestOnUpdateSubtitleStyle by rememberUpdatedState(onUpdateSubtitleStyle)
                    val latestOnUpdateDepth by rememberUpdatedState(onUpdateDepthTypography)
                    val latestOnRemoveDepth by rememberUpdatedState(onRemoveDepthTypography)
                    val latestOnUpdateVisuals by rememberUpdatedState(onUpdateVisualElements)
                    val latestAllVisuals by rememberUpdatedState(project.visualElements)

                    var handleBaseScale by remember { mutableFloatStateOf(1f) }
                    var handleBaseRot by remember { mutableFloatStateOf(0f) }

                    when (handleTarget) {
                        is CanvasInteractiveTarget.VisualElementTarget -> {
                            val activeEl = liveVisualElementOverride?.takeIf { it.id == handleTarget.element.id }
                                ?: handleTarget.element
                            val cx = activeEl.x.coerceIn(0.05f, 0.95f) * canvasWidthPx
                            val cy = activeEl.y.coerceIn(0.05f, 0.95f) * canvasHeightPx
                            val bw = (activeEl.width.coerceIn(0.08f, 1.0f) * canvasWidthPx * abs(activeEl.scale)).coerceAtLeast(72f)
                            val bh = (activeEl.height.coerceIn(0.04f, 1.0f) * canvasHeightPx * abs(activeEl.scale)).coerceAtLeast(56f)
                            SelectedLayerCornerHandles(
                                centerXPx = cx,
                                centerYPx = cy,
                                boxWidthPx = bw,
                                boxHeightPx = bh,
                                rotationDegrees = activeEl.rotation,
                                accentColor = Color(activeEl.accentColor),
                                hapticsEnabled = hapticsEnabled,
                                onDelete = {
                                    val next = latestAllVisuals.filterNot { it.id == activeEl.id }
                                    latestOnUpdateVisuals?.invoke(next, "Deleted prop")
                                    onSelectVisualElement?.invoke(null)
                                    liveVisualElementOverride = null
                                },
                                onRotateStart = {
                                    handleBaseRot = activeEl.rotation
                                    isTransformingSpecial = true
                                    activeGestureTargetBadge = activeEl.type.label.uppercase()
                                },
                                onRotateDelta = { delta, snapped ->
                                    val nextRot = handleBaseRot + delta
                                    val finalRot = if (snapped) (Math.round(nextRot / 90f) * 90f) else nextRot
                                    val updated = activeEl.copy(rotation = finalRot)
                                    liveVisualElementOverride = updated
                                },
                                onRotateEnd = {
                                    val final = liveVisualElementOverride
                                    if (final != null) {
                                        val next = latestAllVisuals.map { if (it.id == final.id) final else it }
                                        latestOnUpdateVisuals?.invoke(next, "Rotated prop")
                                    }
                                    isTransformingSpecial = false
                                    liveVisualElementOverride = null
                                    activeGestureTargetBadge = null
                                },
                                onScaleStart = {
                                    handleBaseScale = activeEl.scale
                                    isTransformingSpecial = true
                                    activeGestureTargetBadge = activeEl.type.label.uppercase()
                                },
                                onScaleRatio = { ratio ->
                                    liveVisualElementOverride = activeEl.copy(
                                        scale = (handleBaseScale * ratio).coerceIn(0.25f, 3.5f)
                                    )
                                },
                                onScaleEnd = {
                                    val final = liveVisualElementOverride
                                    if (final != null) {
                                        val next = latestAllVisuals.map { if (it.id == final.id) final else it }
                                        latestOnUpdateVisuals?.invoke(next, "Resized prop")
                                    }
                                    isTransformingSpecial = false
                                    liveVisualElementOverride = null
                                    activeGestureTargetBadge = null
                                },
                                modifier = Modifier.zIndex(208f)
                            )
                        }

                        is CanvasInteractiveTarget.DepthTitleTarget -> {
                            val activeDepth = liveDepthSpec
                            if (activeDepth.enabled && activeDepth.headline.isNotBlank()) {
                                val cx = activeDepth.horizontalBias.coerceIn(0.05f, 0.95f) * canvasWidthPx
                                val cy = activeDepth.verticalBias.coerceIn(0.05f, 0.95f) * canvasHeightPx
                                val measured = measuredNodeSizesPx["__DEPTH_TITLE__"]
                                val bw = (measured?.width?.toFloat() ?: (canvasWidthPx * 0.62f)).coerceAtLeast(110f)
                                val bh = (measured?.height?.toFloat() ?: (canvasHeightPx * 0.16f)).coerceAtLeast(64f)
                                SelectedLayerCornerHandles(
                                    centerXPx = cx,
                                    centerYPx = cy,
                                    boxWidthPx = bw,
                                    boxHeightPx = bh,
                                    rotationDegrees = activeDepth.rotationDegrees,
                                    accentColor = Color(activeDepth.accentColorHex),
                                    hapticsEnabled = hapticsEnabled,
                                    onDelete = {
                                        if (latestOnRemoveDepth != null) {
                                            latestOnRemoveDepth?.invoke(activeDepth.id)
                                            onSelectDepthText?.invoke(null)
                                        } else {
                                            latestOnUpdateDepth?.invoke(activeDepth.copy(enabled = false))
                                        }
                                        specialCanvasSelection = null
                                    },
                                    onRotateStart = {
                                        handleBaseRot = activeDepth.rotationDegrees
                                        isTransformingSpecial = true
                                        activeGestureTargetBadge = "DEPTH TEXT"
                                    },
                                    onRotateDelta = { delta, snapped ->
                                        val nextRot = (handleBaseRot + delta).coerceIn(-45f, 45f)
                                        val finalRot = if (snapped && abs(nextRot) < 3f) 0f else nextRot
                                        liveDepthSpec = activeDepth.copy(rotationDegrees = finalRot)
                                    },
                                    onRotateEnd = {
                                        latestOnUpdateDepth?.invoke(liveDepthSpec)
                                        isTransformingSpecial = false
                                        activeGestureTargetBadge = null
                                    },
                                    onScaleStart = {
                                        handleBaseScale = activeDepth.scaleFactor
                                        isTransformingSpecial = true
                                        activeGestureTargetBadge = "DEPTH TEXT"
                                    },
                                    onScaleRatio = { ratio ->
                                        liveDepthSpec = activeDepth.copy(
                                            scaleFactor = (handleBaseScale * ratio).coerceIn(0.55f, 1.85f)
                                        )
                                    },
                                    onScaleEnd = {
                                        latestOnUpdateDepth?.invoke(liveDepthSpec)
                                        isTransformingSpecial = false
                                        activeGestureTargetBadge = null
                                    },
                                    modifier = Modifier.zIndex(208f)
                                )
                            }
                        }

                        is CanvasInteractiveTarget.SubtitleTarget -> {
                            val subStyle = liveSubtitleStyle
                            val cx = subStyle.horizontalPosition.coerceIn(0.05f, 0.95f) * canvasWidthPx
                            val cy = subStyle.verticalPosition.coerceIn(0.05f, 0.95f) * canvasHeightPx
                            val measured = measuredNodeSizesPx["__SUBTITLE__"]
                            val bw = (measured?.width?.toFloat() ?: (canvasWidthPx * 0.72f)).coerceAtLeast(110f)
                            val bh = (measured?.height?.toFloat() ?: (canvasHeightPx * 0.11f)).coerceAtLeast(52f)
                            SelectedLayerCornerHandles(
                                centerXPx = cx,
                                centerYPx = cy,
                                boxWidthPx = bw,
                                boxHeightPx = bh,
                                rotationDegrees = subStyle.rotationDegrees,
                                accentColor = MaterialTheme.colorScheme.primary,
                                hapticsEnabled = hapticsEnabled,
                                onDelete = if (matchingSubtitleClip != null) {
                                    {
                                        latestOnDeleteAsset(
                                            subtitleTrackForCanvas?.id ?: "track_subtitle",
                                            matchingSubtitleClip.id
                                        )
                                        specialCanvasSelection = null
                                    }
                                } else null,
                                onRotateStart = {
                                    handleBaseRot = subStyle.rotationDegrees
                                    isTransformingSpecial = true
                                    activeGestureTargetBadge = "CAPTION"
                                },
                                onRotateDelta = { delta, snapped ->
                                    val nextRot = (handleBaseRot + delta).coerceIn(-45f, 45f)
                                    liveSubtitleStyle = subStyle.copy(
                                        rotationDegrees = if (snapped && abs(nextRot) < 3f) 0f else nextRot
                                    )
                                },
                                onRotateEnd = {
                                    latestOnUpdateSubtitleStyle?.invoke(liveSubtitleStyle)
                                    isTransformingSpecial = false
                                    activeGestureTargetBadge = null
                                },
                                onScaleStart = {
                                    handleBaseScale = subStyle.fontSizeSp
                                    isTransformingSpecial = true
                                    activeGestureTargetBadge = "CAPTION"
                                },
                                onScaleRatio = { ratio ->
                                    liveSubtitleStyle = subStyle.copy(
                                        fontSizeSp = (handleBaseScale * ratio).coerceIn(12f, 52f)
                                    )
                                },
                                onScaleEnd = {
                                    latestOnUpdateSubtitleStyle?.invoke(liveSubtitleStyle)
                                    isTransformingSpecial = false
                                    activeGestureTargetBadge = null
                                },
                                modifier = Modifier.zIndex(208f)
                            )
                        }

                        is CanvasInteractiveTarget.TextTarget,
                        is CanvasInteractiveTarget.OverlayTarget -> {
                            val layer = when (handleTarget) {
                                is CanvasInteractiveTarget.TextTarget -> handleTarget.layer
                                is CanvasInteractiveTarget.OverlayTarget -> handleTarget.layer
                                else -> null
                            }
                            if (layer != null && layer.trackType != TrackType.VIDEO) {
                                val t = if (layer.clip.id == activeTransformClipId || layer.clip.id == selectedLayer?.clip?.id) {
                                    liveTransform
                                } else layer.clip.transform
                                val cx = (0.5f + t.translateX * 0.5f) * canvasWidthPx
                                val cy = (0.5f + t.translateY * 0.5f) * canvasHeightPx
                                val measured = measuredNodeSizesPx[layer.clip.id]
                                val baseW = measured?.width?.toFloat() ?: (canvasWidthPx * 0.42f)
                                val baseH = measured?.height?.toFloat() ?: (canvasHeightPx * 0.22f)
                                val bw = (baseW * abs(t.scaleX)).coerceAtLeast(80f)
                                val bh = (baseH * abs(t.scaleY)).coerceAtLeast(56f)
                                SelectedLayerCornerHandles(
                                    centerXPx = cx,
                                    centerYPx = cy,
                                    boxWidthPx = bw,
                                    boxHeightPx = bh,
                                    rotationDegrees = t.rotationDegrees,
                                    accentColor = MaterialTheme.colorScheme.primary,
                                    hapticsEnabled = hapticsEnabled,
                                    onDelete = {
                                        latestOnDeleteAsset(layer.trackId, layer.clip.id)
                                    },
                                    onRotateStart = {
                                        onBeginTransformEdit()
                                        handleBaseRot = t.rotationDegrees
                                        isTransforming = true
                                        activeTransformClipId = layer.clip.id
                                        activeGestureTargetBadge = layer.trackType.name
                                    },
                                    onRotateDelta = { delta, snapped ->
                                        val nextRot = handleBaseRot + delta
                                        val finalRot = if (snapped) (Math.round(nextRot / 90f) * 90f) else nextRot
                                        val updated = t.copy(rotationDegrees = finalRot)
                                        liveTransform = updated
                                        rawTransform = updated
                                        latestOnUpdateTransform(updated, false)
                                    },
                                    onRotateEnd = {
                                        pendingClipTransformOverride = layer.clip.id to liveTransform
                                        latestOnUpdateTransform(liveTransform, true)
                                        isTransforming = false
                                        activeGestureTargetBadge = null
                                    },
                                    onScaleStart = {
                                        onBeginTransformEdit()
                                        handleBaseScale = t.scaleX
                                        isTransforming = true
                                        activeTransformClipId = layer.clip.id
                                        activeGestureTargetBadge = layer.trackType.name
                                    },
                                    onScaleRatio = { ratio ->
                                        val nextScale = (handleBaseScale * ratio).coerceIn(0.20f, 3.5f)
                                        val updated = t.copy(scaleX = nextScale, scaleY = nextScale)
                                        liveTransform = updated
                                        rawTransform = updated
                                        latestOnUpdateTransform(updated, false)
                                    },
                                    onScaleEnd = {
                                        pendingClipTransformOverride = layer.clip.id to liveTransform
                                        latestOnUpdateTransform(liveTransform, true)
                                        isTransforming = false
                                        activeGestureTargetBadge = null
                                    },
                                    modifier = Modifier.zIndex(208f)
                                )
                            }
                        }

                        else -> Unit
                    }
                }

                // Compact Canvas Layer Hierarchy Picker (lets users see & select exact layer in z-order: Caption -> Text -> Overlay -> Depth -> Video)
                if (!isFullscreen && !isTransforming && !isTransformingSpecial && canvasLayerHierarchy.size > 1) {
                    val activeSelectedTarget = resolveCurrentlySelectedTarget()
                    Column(
                        horizontalAlignment = Alignment.Start,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .zIndex(203f)
                            .padding(start = 8.dp, bottom = 8.dp)
                    ) {
                        if (showLayerHierarchyMenu) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xEB0E1118),
                                border = if (!LocalStudioBorderless.current) BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)) else null,
                                shadowElevation = 8.dp,
                                modifier = Modifier
                                    .widthIn(min = 156.dp, max = 210.dp)
                                    .testTag("canvas_layer_hierarchy_popover")
                            ) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                    modifier = Modifier.padding(6.dp)
                                ) {
                                    Text(
                                        text = "LAYERS (TOP TO BOTTOM)",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, letterSpacing = 0.6.sp),
                                        color = Color.White.copy(alpha = 0.56f),
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                    canvasLayerHierarchy.forEach { target ->
                                        val isTargetSelected = activeSelectedTarget?.id == target.id
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(9.dp))
                                                .background(
                                                    if (isTargetSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)
                                                    else Color.Transparent
                                                )
                                                .clickable {
                                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                                    when (target) {
                                                        is CanvasInteractiveTarget.SubtitleTarget -> {
                                                            onSelectVisualElement?.invoke(null)
                                                            specialCanvasSelection = "SUBTITLE"
                                                            if (target.trackId != null && target.clipId != null) {
                                                                onSelectClip(target.trackId, target.clipId)
                                                            }
                                                        }
                                                        is CanvasInteractiveTarget.DepthTitleTarget -> {
                                                            onSelectVisualElement?.invoke(null)
                                                            specialCanvasSelection = "DEPTH_TITLE"
                                                            onSelectClip(null, null)
                                                        }
                                                        is CanvasInteractiveTarget.VisualElementTarget -> {
                                                            specialCanvasSelection = null
                                                            onSelectClip(null, null)
                                                            onSelectVisualElement?.invoke(target.element.id)
                                                        }
                                                        is CanvasInteractiveTarget.TextTarget -> {
                                                            onSelectVisualElement?.invoke(null)
                                                            specialCanvasSelection = null
                                                            onSelectClip(target.layer.trackId, target.layer.clip.id)
                                                        }
                                                        is CanvasInteractiveTarget.OverlayTarget -> {
                                                            onSelectVisualElement?.invoke(null)
                                                            specialCanvasSelection = null
                                                            onSelectClip(target.layer.trackId, target.layer.clip.id)
                                                        }
                                                        is CanvasInteractiveTarget.BaseVideoTarget -> {
                                                            onSelectVisualElement?.invoke(null)
                                                            specialCanvasSelection = null
                                                            onSelectClip(target.layer.trackId, target.layer.clip.id)
                                                        }
                                                    }
                                                    showLayerHierarchyMenu = false
                                                }
                                                .padding(horizontal = 8.dp, vertical = 7.dp)
                                                .testTag("canvas_layer_item_${target.id}")
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(7.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (isTargetSelected) MaterialTheme.colorScheme.primary
                                                        else Color.White.copy(alpha = 0.35f)
                                                    )
                                            )
                                            Text(
                                                text = target.label,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (isTargetSelected) Color.White else Color.White.copy(alpha = 0.82f),
                                                fontWeight = if (isTargetSelected) FontWeight.Bold else FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Text(
                                                text = target.badgeText,
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                                color = if (isTargetSelected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.45f),
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Surface(
                            shape = CircleShape,
                            color = if (showLayerHierarchyMenu) MaterialTheme.colorScheme.primary else Color(0xCC111318),
                            border = if (!LocalStudioBorderless.current) {
                                BorderStroke(
                                    0.8.dp,
                                    if (showLayerHierarchyMenu) Color.White else Color.White.copy(alpha = 0.28f)
                                )
                            } else {
                                null
                            },
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    showLayerHierarchyMenu = !showLayerHierarchyMenu
                                }
                                .testTag("canvas_layers_hierarchy_pill")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                            ) {
                                Icon(
                                    imageVector = com.kimo.core.ui.icons.EditorIcons.Layers,
                                    contentDescription = "Select canvas layer",
                                    tint = if (showLayerHierarchyMenu) MaterialTheme.colorScheme.onPrimary else Color.White,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = activeSelectedTarget?.badgeText?.let { "$it · ${canvasLayerHierarchy.size}" }
                                        ?: "Layers (${canvasLayerHierarchy.size})",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (showLayerHierarchyMenu) MaterialTheme.colorScheme.onPrimary else Color.White,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
                val pinnedLinks = remember(project.links) { project.links.filter { it.showOnCanvas } }
                if (pinnedLinks.isNotEmpty() && !isTransforming) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .zIndex(178f)
                            .padding(start = 8.dp, bottom = 30.dp, end = 8.dp)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        pinnedLinks.forEach { link ->
                            Surface(
                                shape = CircleShape,
                                color = Color(0xCC111318),
                                border = BorderStroke(0.8.dp, Color(link.accentHex).copy(alpha = 0.65f)),
                                modifier = Modifier.testTag("canvas_link_pill_${link.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = com.kimo.core.ui.icons.AppIcons.Link,
                                        contentDescription = link.title,
                                        tint = Color(link.accentHex),
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = link.title,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
                // 6b. Phase 1 Interactive On-Canvas Video Mask Manipulator & 4x Chroma Key Loupe
                val compositingTargetLayer = selectedLayer?.takeIf { it.trackType.isVisualTrack } ?: baseVideoLayer
                val evaluatedCompositingMask = if (compositingTargetLayer != null) {
                    val targetLocalUs = (playheadUs - compositingTargetLayer.clip.timelineStartUs).coerceAtLeast(0L)
                    MotionCurveEvaluator.evaluateMaskAt(compositingTargetLayer.clip, targetLocalUs)
                } else {
                    com.kimo.core.model.VideoMaskSpec()
                }
                val activeBannerSpec = resolveCanvasActiveModeBannerSpec(
                    isChromaEyedropperActive = isChromaEyedropperActive && compositingTargetLayer != null && onSampleChromaColor != null,
                    isMotionTrackMode = isMotionTrackMode && onTrackingReticleChange != null && onStartMotionTrack != null,
                    isPrivacyBlurEditMode = isPrivacyBlurEditMode && compositingTargetLayer != null,
                    isHslCanvasTouchActive = isHslCanvasTouchActive && compositingTargetLayer != null && onUpdateHslBandFromCanvas != null,
                    hslBandColorHex = selectedHslBand.swatchHex,
                    isMaskEditMode = isMaskEditMode && compositingTargetLayer != null && onUpdateVideoMask != null,
                    isMaskActive = evaluatedCompositingMask.isActive,
                    isDoodleDrawMode = isDoodleDrawMode,
                    isAudioEnvelopeEditMode = isAudioEnvelopeEditMode,
                    isCompoundMultiSelectMode = isCompoundMultiSelectMode,
                    multiSelectedCount = multiSelectedCount,
                    onResetChromaKey = onResetChromaKey,
                    onDismissChromaEyedropper = onDismissChromaEyedropper,
                    onResetMotionTrack = onResetMotionTrack,
                    onDismissMotionTrack = onDismissMotionTrack,
                    onResetPrivacyBlur = onResetPrivacyBlur,
                    onDismissPrivacyBlurEdit = onDismissPrivacyBlurEdit,
                    onResetHslBandTouch = onResetHslBandTouch ?: if (onUpdateHslBandFromCanvas != null) {
                        { onUpdateHslBandFromCanvas(selectedHslBand, com.kimo.core.model.HslBandAdjustment(), true) }
                    } else null,
                    onDismissHslCanvasTouch = onDismissHslCanvasTouch,
                    onResetVideoMask = onResetVideoMask ?: if (onUpdateVideoMask != null && evaluatedCompositingMask.isActive) {
                        { onUpdateVideoMask(com.kimo.core.model.VideoMaskSpec(shape = evaluatedCompositingMask.shape), true) }
                    } else null,
                    onDismissMaskEdit = onDismissMaskEdit,
                    onResetDoodleDraw = onResetDoodleDraw,
                    onDismissDoodleDraw = onDismissDoodleDraw,
                    onResetAudioEnvelope = onResetAudioEnvelope,
                    onDismissAudioEnvelope = onDismissAudioEnvelope,
                    onResetCompoundMultiSelect = onResetCompoundMultiSelect,
                    onDismissCompoundMultiSelect = onDismissCompoundMultiSelect
                )
                if (isMaskEditMode && compositingTargetLayer != null && onUpdateVideoMask != null) {
                    if (evaluatedCompositingMask.isActive) {
                        StudioVideoMaskCanvasOverlay(
                            mask = evaluatedCompositingMask,
                            hasMaskKeyframeAtPlayhead = MotionCurveEvaluator.hasMaskKeyframeNear(
                                compositingTargetLayer.clip,
                                playheadUs
                            ),
                            hapticsEnabled = hapticsEnabled,
                            onMaskChange = onUpdateVideoMask,
                            onToggleMaskKeyframe = { onToggleMaskKeyframe?.invoke() },
                            showTopHud = false,
                            modifier = Modifier
                                .fillMaxSize()
                                .zIndex(192f)
                        )
                    }
                }
                if (isChromaEyedropperActive && compositingTargetLayer != null && onSampleChromaColor != null) {
                    val sampleFrameUs = (compositingTargetLayer.clip.sourceStartUs +
                        ((playheadUs - compositingTargetLayer.clip.timelineStartUs).coerceAtLeast(0L) *
                            compositingTargetLayer.clip.speed).toLong()).coerceAtLeast(0L)
                    StudioChromaEyedropperLoupeOverlay(
                        chromaKey = compositingTargetLayer.clip.chromaKey,
                        activeAsset = compositingTargetLayer.asset,
                        sampleFrameUs = sampleFrameUs,
                        hapticsEnabled = hapticsEnabled,
                        onColorSampled = onSampleChromaColor,
                        onDismissPicker = { onDismissChromaEyedropper?.invoke() },
                        showTopInstructionPill = false,
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(196f)
                    )
                }

                // 6c. Phase 3 Direct On-Canvas 8-Band HSL Color Touch Drag Picker
                if (isHslCanvasTouchActive && compositingTargetLayer != null && onUpdateHslBandFromCanvas != null) {
                    val sampleFrameUs = (compositingTargetLayer.clip.sourceStartUs +
                        ((playheadUs - compositingTargetLayer.clip.timelineStartUs).coerceAtLeast(0L) *
                            compositingTargetLayer.clip.speed).toLong()).coerceAtLeast(0L)
                    StudioHslCanvasTouchDragOverlay(
                        colorGrade = compositingTargetLayer.clip.colorGrade,
                        activeAsset = compositingTargetLayer.asset,
                        sampleFrameUs = sampleFrameUs,
                        selectedBand = selectedHslBand,
                        hapticsEnabled = hapticsEnabled,
                        onSelectBand = { band -> onSelectHslBand?.invoke(band) },
                        onUpdateBand = onUpdateHslBandFromCanvas,
                        onDismiss = { onDismissHslCanvasTouch?.invoke() },
                        showTopHud = false,
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(195f)
                    )
                }

                // 6d. Phase 3 Floating Pinch-Resizable Real-Time Video Scopes PiP HUD
                if (showFloatingScopes && !isFullscreen) {
                    val scopeFramePath = remember(baseVideoLayer?.clip?.assetId, baseVideoLayer?.asset?.localPath, thumbnailsByAssetId, playheadUs) {
                        val layer = baseVideoLayer ?: return@remember null
                        val thumbs = thumbnailsByAssetId[layer.clip.assetId].orEmpty()
                        if (layer.asset?.mediaType == MediaType.IMAGE && !layer.asset.localPath.isNullOrBlank()) {
                            layer.asset.localPath
                        } else if (thumbs.isNotEmpty()) {
                            val dur = TimelineEngine.clipDurationUs(layer.clip).coerceAtLeast(1L)
                            val prog = ((playheadUs - layer.clip.timelineStartUs).toFloat() / dur.toFloat()).coerceIn(0f, 0.999f)
                            thumbs[(prog * thumbs.size).toInt().coerceIn(0, thumbs.lastIndex)]
                        } else {
                            null
                        }
                    }
                    StudioFloatingScopesOverlay(
                        colorGrade = if (colorCompareBefore) com.kimo.core.model.ColorGradeSpec(enabled = false)
                        else (baseColorGrade ?: com.kimo.core.model.ColorGradeSpec()),
                        frameSamplePath = scopeFramePath,
                        scopeMode = floatingScopeMode,
                        hapticsEnabled = hapticsEnabled,
                        containerWidthPx = canvasWidthPx,
                        containerHeightPx = canvasHeightPx,
                        onCycleScopeMode = { nextMode -> onCycleFloatingScopeMode?.invoke(nextMode) },
                        onDismiss = { onDismissFloatingScopes?.invoke() },
                        modifier = Modifier.zIndex(198f)
                    )
                }

                // 6e. Phase 4 Tracked Privacy Blur / Mosaic Interactive Boxes & Pre-API-33 Preview
                val privacyTargetLayer = selectedLayer?.takeIf { it.trackType.isVisualTrack } ?: baseVideoLayer
                if (privacyTargetLayer != null) {
                    val privLocalUs = (playheadUs - privacyTargetLayer.clip.timelineStartUs).coerceAtLeast(0L)
                    val activePrivacyRegions = MotionCurveEvaluator.evaluatePrivacyBlurRegionsAt(
                        clip = privacyTargetLayer.clip,
                        localTimeOffsetUs = privLocalUs
                    )
                    if (activePrivacyRegions.isNotEmpty() || isPrivacyBlurEditMode) {
                        StudioPrivacyBlurCanvasOverlay(
                            regions = activePrivacyRegions,
                            selectedRegionId = selectedPrivacyBlurRegionId,
                            isInteractive = isPrivacyBlurEditMode,
                            hapticsEnabled = hapticsEnabled,
                            onSelectRegion = { id -> onSelectPrivacyBlurRegion?.invoke(id) },
                            onUpdateRegion = { reg, commit -> onUpdatePrivacyBlurRegion?.invoke(reg, commit) },
                            onTrackSelectedRegion = { reg -> onTrackPrivacyBlurRegion?.invoke(reg) },
                            onDoneEditing = { onDismissPrivacyBlurEdit?.invoke() },
                            showTopHud = false,
                            modifier = Modifier
                                .fillMaxSize()
                                .zIndex(193f)
                        )
                    }
                }

                // 6f. Phase 4 Glowing Emerald 2D Motion Tracking Reticle Overlay
                if (isMotionTrackMode && onTrackingReticleChange != null && onStartMotionTrack != null) {
                    StudioMotionTrackingReticleOverlay(
                        draft = trackingReticleDraft,
                        trackingProgress = trackingProgress,
                        hapticsEnabled = hapticsEnabled,
                        onDraftChange = onTrackingReticleChange,
                        onStartTrack = onStartMotionTrack,
                        onDismiss = { onDismissMotionTrack?.invoke() },
                        showTopHud = false,
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(197f)
                    )
                }

                // 6g. Phase 4 Contextual 1-Tap Auto-Reframe Chip on Aspect Mismatch
                val baseAsset = baseVideoLayer?.asset
                val assetW = baseAsset?.width ?: 0
                val assetH = baseAsset?.height ?: 0
                val assetRatio = if (assetW > 0 && assetH > 0) {
                    assetW.toFloat() / assetH.toFloat()
                } else ratio
                val hasAspectMismatch = abs(assetRatio - ratio) > 0.24f &&
                    baseClip != null &&
                    baseClip.keyframes.none {
                        it.property == com.kimo.core.model.KeyframeProperty.TRANSLATE_X ||
                            it.property == com.kimo.core.model.KeyframeProperty.SCALE
                    }
                if (onQuickAutoReframe != null && !isFullscreen && activeBannerSpec == null) {
                    StudioAutoReframeCanvasChip(
                        visible = hasAspectMismatch || autoReframeProgress != null,
                        targetAspectLabel = project.aspectRatio.label,
                        progress = autoReframeProgress,
                        hapticsEnabled = hapticsEnabled,
                        onClick = onQuickAutoReframe,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .zIndex(201f)
                            .padding(top = 8.dp, start = 8.dp)
                    )
                }

                // 6h. Phase 5 Live Slip Dual-Frame Preview & Slide Cut Delta HUD
                val canvasFps = (project.frameRateNumerator / project.frameRateDenominator.coerceAtLeast(1)).coerceIn(24, 60)
                if (slipPreview != null) {
                    StudioSlipDualFramePreviewHud(
                        slipPreview = slipPreview,
                        asset = slipPreview.assetId?.let { assetMap[it] },
                        thumbnailsByAssetId = thumbnailsByAssetId,
                        frameRate = canvasFps,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .zIndex(204f)
                            .padding(bottom = 12.dp)
                    )
                } else if (slidePreview != null) {
                    StudioSlideCutDeltaHud(
                        slidePreview = slidePreview,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .zIndex(204f)
                            .padding(bottom = 12.dp)
                    )
                }

                // 6i. Phase 5 Unified Canvas Active-Mode Banner (single top-center HUD for all direct edit modes)
                if (!isFullscreen) {
                    StudioCanvasActiveModeBanner(
                        spec = activeBannerSpec,
                        hapticsEnabled = hapticsEnabled,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .zIndex(205f)
                            .padding(top = 8.dp, start = 8.dp, end = 8.dp)
                    )
                }

                // 7. Interactive Before/After Split-Wipe & Hold-to-Compare Original controls
                val baseClipHasLook = (baseClip != null && (
                    baseClip.colorGrade.enabled ||
                        !baseClip.restylePresetId.isNullOrBlank() ||
                        baseClip.effects.any { it.enabled }
                    )) || activeAdjustmentClips.isNotEmpty()
                var wipeCompareEnabled by remember(baseClip?.id) { mutableStateOf(false) }
                var wipeFraction by remember { mutableFloatStateOf(0.5f) }
                var capturedRawFrame by remember(baseClip?.id, wipeCompareEnabled, playheadUs / 120_000L) {
                    mutableStateOf<Bitmap?>(null)
                }
                LaunchedEffect(wipeCompareEnabled, playheadUs / 120_000L, baseClip?.id, baseIsImage) {
                    if (wipeCompareEnabled && !baseIsImage) {
                        capturedRawFrame = runCatching {
                            val tv = liveVideoTextureViewRef.get()
                            if (tv != null && tv.isAvailable && tv.width > 0 && tv.height > 0) tv.bitmap else null
                        }.getOrNull()
                    } else if (!wipeCompareEnabled) {
                        capturedRawFrame = null
                    }
                }
                if (wipeCompareEnabled && baseClipHasLook && !isTransforming) {
                    val rawImageModel = remember(baseIsImage, baseVideoLayer?.asset?.localPath, baseVideoLayer?.asset?.uri, baseClip?.assetId, thumbnailsByAssetId) {
                        if (baseIsImage) {
                            baseVideoLayer?.asset?.localPath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
                                ?: baseVideoLayer?.asset?.uri?.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
                        } else {
                            baseClip?.assetId?.let { aid ->
                                thumbnailsByAssetId[aid]?.firstOrNull()?.let(::File)?.takeIf { it.exists() && it.length() > 0L }
                            }
                        }
                    }
                    StudioBeforeAfterWipeOverlay(
                        wipeFraction = wipeFraction,
                        rawBitmap = capturedRawFrame,
                        rawImageModel = if (capturedRawFrame == null) rawImageModel else null,
                        contentScale = ContentScale.Fit,
                        hapticsEnabled = hapticsEnabled,
                        onWipeFractionChange = { wipeFraction = it },
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(195f)
                    )
                }
                if (activeBannerSpec == null && !isTransforming && baseClipHasLook) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .zIndex(202f)
                            .padding(top = 8.dp, end = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (baseClipHasLook) {
                            Surface(
                                shape = CircleShape,
                                color = if (wipeCompareEnabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.92f) else Color(0xBF111318),
                                border = if (!LocalStudioBorderless.current) {
                                    BorderStroke(
                                        0.8.dp,
                                        if (wipeCompareEnabled) Color.White else Color.White.copy(alpha = 0.28f)
                                    )
                                } else {
                                    null
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clickable {
                                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                                        wipeCompareEnabled = !wipeCompareEnabled
                                    }
                                    .testTag("studio_split_wipe_toggle_pill")
                            ) {
                                Text(
                                    text = if (wipeCompareEnabled) "WIPE ON" else "WIPE",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (wipeCompareEnabled) Color.Black else Color.White,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                )
                            }
                            if (onHoldCompareOriginalChanged != null) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (colorCompareBefore) MaterialTheme.colorScheme.primary.copy(alpha = 0.92f) else Color(0xBF111318),
                                    border = if (!LocalStudioBorderless.current) {
                                        BorderStroke(
                                            0.8.dp,
                                            if (colorCompareBefore) Color.White else Color.White.copy(alpha = 0.28f)
                                        )
                                    } else {
                                        null
                                    },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .pointerInput(onHoldCompareOriginalChanged) {
                                            detectTapGestures(
                                                onPress = {
                                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                                    onHoldCompareOriginalChanged(true)
                                                    tryAwaitRelease()
                                                    onHoldCompareOriginalChanged(false)
                                                }
                                            )
                                        }
                                        .testTag("studio_hold_compare_original_pill")
                                ) {
                                    Text(
                                        text = if (colorCompareBefore) "ORIGINAL" else "HOLD RAW",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (colorCompareBefore) Color.Black else Color.White,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

internal fun resolveOverlayVisualModel(
    asset: MediaAsset?,
    clip: EditorClip,
    playheadUs: Long,
    thumbnailsByAssetId: Map<String, List<String>>
): Any? {
    val thumbList = thumbnailsByAssetId[clip.assetId].orEmpty()
    val validThumbs = thumbList.map(::File).filter { it.exists() && it.length() > 0L }
    if (asset?.mediaType == MediaType.VIDEO) {
        if (validThumbs.isEmpty()) return null
        val clipDur = TimelineEngine.clipDurationUs(clip).coerceAtLeast(1L)
        val progress = ((playheadUs - clip.timelineStartUs).toFloat() / clipDur.toFloat()).coerceIn(0f, 0.999f)
        val frameIdx = (progress * validThumbs.size).toInt().coerceIn(0, validThumbs.lastIndex)
        return validThumbs[frameIdx]
    }
    return asset?.localPath?.let(::File)?.takeIf { it.exists() && it.length() > 0L }
        ?: validThumbs.firstOrNull()
        ?: asset?.uri?.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
}

internal fun computeFittedVideoBoxModifier(
    maxWidth: androidx.compose.ui.unit.Dp,
    maxHeight: androidx.compose.ui.unit.Dp,
    aspectRatio: Float?
): Modifier {
    if (aspectRatio == null || aspectRatio <= 0.05f || maxWidth <= 0.dp || maxHeight <= 0.dp) {
        return Modifier.fillMaxSize()
    }
    val boxRatio = maxWidth.value / maxHeight.value.coerceAtLeast(1f)
    return if (aspectRatio >= boxRatio) {
        Modifier
            .width(maxWidth)
            .height((maxWidth / aspectRatio).coerceAtMost(maxHeight))
    } else {
        Modifier
            .height(maxHeight)
            .width((maxHeight * aspectRatio).coerceAtMost(maxWidth))
    }
}

internal fun isSameCanvasTarget(
    a: CanvasInteractiveTarget,
    b: CanvasInteractiveTarget
): Boolean = when {
    a is CanvasInteractiveTarget.SubtitleTarget && b is CanvasInteractiveTarget.SubtitleTarget -> true
    a is CanvasInteractiveTarget.DepthTitleTarget && b is CanvasInteractiveTarget.DepthTitleTarget -> true
    a is CanvasInteractiveTarget.VisualElementTarget && b is CanvasInteractiveTarget.VisualElementTarget ->
        a.element.id == b.element.id
    a is CanvasInteractiveTarget.TextTarget && b is CanvasInteractiveTarget.TextTarget ->
        a.layer.clip.id == b.layer.clip.id
    a is CanvasInteractiveTarget.OverlayTarget && b is CanvasInteractiveTarget.OverlayTarget ->
        a.layer.clip.id == b.layer.clip.id
    a is CanvasInteractiveTarget.BaseVideoTarget && b is CanvasInteractiveTarget.BaseVideoTarget ->
        a.layer.clip.id == b.layer.clip.id
    else -> false
}

internal fun hitTestAllCanvasTargets(
    pointPx: Offset,
    canvasWidthPx: Float,
    canvasHeightPx: Float,
    layersTopToBottom: List<Pair<CanvasLayerClip, TransformSpec>>,
    hasActiveSubtitle: Boolean,
    subtitleStyle: com.kimo.core.model.SubtitleStyleSpec,
    subtitleTrackId: String?,
    subtitleClipId: String?,
    hasActiveDepthTitle: Boolean,
    depthSpec: com.kimo.core.model.DepthTypographySpec,
    visualElementsTopToBottom: List<Pair<com.kimo.core.visualelements.VisualElement, com.kimo.core.visualelements.AnimatedVisualTransform>> = emptyList(),
    measuredSizesPx: Map<String, IntSize> = emptyMap(),
    extraHitPadPx: Float = 0f
): List<CanvasInteractiveTarget> {
    if (canvasWidthPx <= 1f || canvasHeightPx <= 1f) return emptyList()
    val hits = mutableListOf<CanvasInteractiveTarget>()

    // 1. Topmost: Caption / Subtitle overlay (zIndex 160)
    if (hasActiveSubtitle) {
        val subCx = subtitleStyle.horizontalPosition.coerceIn(0.05f, 0.95f) * canvasWidthPx
        val subCy = subtitleStyle.verticalPosition.coerceIn(0.05f, 0.95f) * canvasHeightPx
        val dx = pointPx.x - subCx
        val dy = pointPx.y - subCy
        val rad = Math.toRadians(-subtitleStyle.rotationDegrees.toDouble())
        val cosR = cos(rad).toFloat()
        val sinR = sin(rad).toFloat()
        val localX = dx * cosR - dy * sinR
        val localY = dx * sinR + dy * cosR
        val measured = measuredSizesPx["__SUBTITLE__"]
        val halfW: Float
        val halfH: Float
        if (measured != null && measured.width > 0 && measured.height > 0) {
            halfW = (measured.width * 0.5f).coerceAtLeast(36f) + extraHitPadPx
            halfH = (measured.height * 0.5f).coerceAtLeast(28f) + extraHitPadPx
        } else {
            val fontScale = (subtitleStyle.fontSizeSp / 16f).coerceIn(0.75f, 2.0f)
            halfW = (canvasWidthPx * 0.44f).coerceAtLeast(72f) + extraHitPadPx
            halfH = (canvasHeightPx * 0.085f * fontScale).coerceAtLeast(48f) + extraHitPadPx
        }
        if (abs(localX) <= halfW && abs(localY) <= halfH) {
            hits.add(CanvasInteractiveTarget.SubtitleTarget(subtitleTrackId, subtitleClipId))
        }
    }

    // 2, 3 & 4. Text overlays (z=100+), Doodle layers (z=92+), Stickers/Graphics (z=50+), Overlays/Photos (z=10+)
    val foregroundClips = layersTopToBottom.filter { it.first.trackType != TrackType.VIDEO }
    for (hitClip in hitTestAllVisualLayers(
        pointPx = pointPx,
        canvasWidthPx = canvasWidthPx,
        canvasHeightPx = canvasHeightPx,
        layersTopToBottom = foregroundClips,
        measuredSizesPx = measuredSizesPx,
        extraHitPadPx = extraHitPadPx
    )) {
        hits.add(
            when (hitClip.trackType) {
                TrackType.TEXT -> CanvasInteractiveTarget.TextTarget(hitClip)
                else -> CanvasInteractiveTarget.OverlayTarget(hitClip)
            }
        )
    }

    // 5. Visual Elements: B-Roll, Props, Cards & Stickers (zIndex 5)
    for ((element, anim) in visualElementsTopToBottom) {
        if (element.type == com.kimo.core.visualelements.VisualElementType.PARTICLE ||
            element.type == com.kimo.core.visualelements.VisualElementType.FRAME
        ) {
            continue
        }
        val elCx = (element.x + anim.translationXNorm) * canvasWidthPx
        val elCy = (element.y + anim.translationYNorm) * canvasHeightPx
        val dx = pointPx.x - elCx
        val dy = pointPx.y - elCy
        val rad = Math.toRadians(-anim.rotationDeg.toDouble())
        val cosR = cos(rad).toFloat()
        val sinR = sin(rad).toFloat()
        val localX = dx * cosR - dy * sinR
        val localY = dx * sinR + dy * cosR
        val scale = abs(anim.scale).coerceAtLeast(0.25f)
        val halfW = (element.width.coerceIn(0.08f, 1.0f) * canvasWidthPx * 0.5f * scale).coerceAtLeast(36f) + extraHitPadPx
        val halfH = (element.height.coerceIn(0.04f, 1.0f) * canvasHeightPx * 0.5f * scale).coerceAtLeast(36f) + extraHitPadPx
        if (abs(localX) <= halfW && abs(localY) <= halfH) {
            hits.add(CanvasInteractiveTarget.VisualElementTarget(element))
        }
    }

    // 6. Behind-Subject Depth Title (zIndex 2, sits above background video, below foreground layers)
    if (hasActiveDepthTitle && depthSpec.enabled && depthSpec.headline.isNotBlank()) {
        val depthCx = depthSpec.horizontalBias.coerceIn(0.05f, 0.95f) * canvasWidthPx
        val depthCy = depthSpec.verticalBias.coerceIn(0.05f, 0.95f) * canvasHeightPx
        val dx = pointPx.x - depthCx
        val dy = pointPx.y - depthCy
        val rad = Math.toRadians(-depthSpec.rotationDegrees.toDouble())
        val cosR = cos(rad).toFloat()
        val sinR = sin(rad).toFloat()
        val localX = dx * cosR - dy * sinR
        val localY = dx * sinR + dy * cosR
        val measured = measuredSizesPx["__DEPTH_TITLE__"]
        val halfW: Float
        val halfH: Float
        if (measured != null && measured.width > 0 && measured.height > 0) {
            halfW = (measured.width * 0.5f).coerceAtLeast(48f) + extraHitPadPx
            halfH = (measured.height * 0.5f).coerceAtLeast(36f) + extraHitPadPx
        } else {
            val scale = depthSpec.scaleFactor.coerceIn(0.55f, 1.85f)
            halfW = (canvasWidthPx * 0.44f * scale).coerceIn(72f, (canvasWidthPx * 0.48f).coerceAtLeast(72f)) + extraHitPadPx
            halfH = (canvasHeightPx * 0.13f * scale).coerceAtLeast(52f) + extraHitPadPx
        }
        if (abs(localX) <= halfW && abs(localY) <= halfH) {
            hits.add(CanvasInteractiveTarget.DepthTitleTarget)
        }
    }

    // 7. Bottommost: Background Video layer (zIndex 1)
    val baseVideo = layersTopToBottom.firstOrNull { it.first.trackType == TrackType.VIDEO }?.first
    baseVideo?.let { hits.add(CanvasInteractiveTarget.BaseVideoTarget(it)) }
    return hits
}

internal fun hitTestCanvasTarget(
    pointPx: Offset,
    canvasWidthPx: Float,
    canvasHeightPx: Float,
    layersTopToBottom: List<Pair<CanvasLayerClip, TransformSpec>>,
    hasActiveSubtitle: Boolean,
    subtitleStyle: com.kimo.core.model.SubtitleStyleSpec,
    subtitleTrackId: String?,
    subtitleClipId: String?,
    hasActiveDepthTitle: Boolean,
    depthSpec: com.kimo.core.model.DepthTypographySpec,
    visualElementsTopToBottom: List<Pair<com.kimo.core.visualelements.VisualElement, com.kimo.core.visualelements.AnimatedVisualTransform>> = emptyList(),
    measuredSizesPx: Map<String, IntSize> = emptyMap(),
    extraHitPadPx: Float = 0f
): CanvasInteractiveTarget? = hitTestAllCanvasTargets(
    pointPx = pointPx,
    canvasWidthPx = canvasWidthPx,
    canvasHeightPx = canvasHeightPx,
    layersTopToBottom = layersTopToBottom,
    hasActiveSubtitle = hasActiveSubtitle,
    subtitleStyle = subtitleStyle,
    subtitleTrackId = subtitleTrackId,
    subtitleClipId = subtitleClipId,
    hasActiveDepthTitle = hasActiveDepthTitle,
    depthSpec = depthSpec,
    visualElementsTopToBottom = visualElementsTopToBottom,
    measuredSizesPx = measuredSizesPx,
    extraHitPadPx = extraHitPadPx
).firstOrNull()

internal fun hitTestAllVisualLayers(
    pointPx: Offset,
    canvasWidthPx: Float,
    canvasHeightPx: Float,
    layersTopToBottom: List<Pair<CanvasLayerClip, TransformSpec>>,
    measuredSizesPx: Map<String, IntSize> = emptyMap(),
    extraHitPadPx: Float = 0f
): List<CanvasLayerClip> {
    if (canvasWidthPx <= 1f || canvasHeightPx <= 1f) return emptyList()
    val cx = canvasWidthPx * 0.5f
    val cy = canvasHeightPx * 0.5f
    val hits = mutableListOf<CanvasLayerClip>()

    for ((layer, transform) in layersTopToBottom) {
        if (layer.trackType == TrackType.VIDEO) {
            hits.add(layer)
            continue
        }
        val doodleSpec = layer.clip.doodleSpec
        if (doodleSpec != null && doodleSpec.strokes.isNotEmpty()) {
            var minX = Float.POSITIVE_INFINITY
            var maxX = Float.NEGATIVE_INFINITY
            var minY = Float.POSITIVE_INFINITY
            var maxY = Float.NEGATIVE_INFINITY
            for (stroke in doodleSpec.strokes) {
                for (pt in stroke.points) {
                    if (pt.x < minX) minX = pt.x
                    if (pt.x > maxX) maxX = pt.x
                    if (pt.y < minY) minY = pt.y
                    if (pt.y > maxY) maxY = pt.y
                }
            }
            if (minX.isFinite() && maxX.isFinite() && minY.isFinite() && maxY.isFinite()) {
                // Invert Doodle graphicsLayer transform around canvas anchor (matches Compose rendering 1:1)
                val anchorPxX = canvasWidthPx * transform.anchorX
                val anchorPxY = canvasHeightPx * transform.anchorY
                val unshiftedX = pointPx.x - transform.translateX * canvasWidthPx - anchorPxX
                val unshiftedY = pointPx.y - transform.translateY * canvasHeightPx - anchorPxY
                val rad = Math.toRadians(-transform.rotationDegrees.toDouble())
                val cosR = cos(rad).toFloat()
                val sinR = sin(rad).toFloat()
                val unrotX = unshiftedX * cosR - unshiftedY * sinR
                val unrotY = unshiftedX * sinR + unshiftedY * cosR
                val sx = (transform.scaleX * if (transform.flipHorizontal) -1f else 1f)
                    .let { if (abs(it) < 0.1f) if (it < 0f) -0.1f else 0.1f else it }
                val sy = (transform.scaleY * if (transform.flipVertical) -1f else 1f)
                    .let { if (abs(it) < 0.1f) if (it < 0f) -0.1f else 0.1f else it }
                val localNormX = (unrotX / sx + anchorPxX) / canvasWidthPx
                val localNormY = (unrotY / sy + anchorPxY) / canvasHeightPx
                val padX = (0.045f + extraHitPadPx / canvasWidthPx)
                val padY = (0.045f + extraHitPadPx / canvasHeightPx)
                if (localNormX in (minX - padX)..(maxX + padX) &&
                    localNormY in (minY - padY)..(maxY + padY)
                ) {
                    hits.add(layer)
                }
                continue
            }
        }
        val layerCenterX = cx + transform.translateX * canvasWidthPx
        val layerCenterY = cy + transform.translateY * canvasHeightPx
        val dx = pointPx.x - layerCenterX
        val dy = pointPx.y - layerCenterY

        // Invert rotation into layer's local unrotated coordinates
        val rad = Math.toRadians(-transform.rotationDegrees.toDouble())
        val cosR = cos(rad).toFloat()
        val sinR = sin(rad).toFloat()
        val localX = dx * cosR - dy * sinR
        val localY = dx * sinR + dy * cosR

        val measured = measuredSizesPx[layer.clip.id]
        val halfW: Float
        val halfH: Float
        val minHalfW = if (layer.trackType == TrackType.TEXT) 48f else 36f
        val minHalfH = if (layer.trackType == TrackType.TEXT) 36f else 32f
        if (measured != null && measured.width > 0 && measured.height > 0) {
            halfW = (measured.width * 0.5f * abs(transform.scaleX).coerceAtLeast(0.20f))
                .coerceAtLeast(minHalfW) + extraHitPadPx
            halfH = (measured.height * 0.5f * abs(transform.scaleY).coerceAtLeast(0.20f))
                .coerceAtLeast(minHalfH) + extraHitPadPx
        } else {
            val (baseFracW, baseFracH) = when (layer.trackType) {
                TrackType.TEXT -> 0.80f to 0.20f
                TrackType.STICKER -> 0.48f to 0.36f
                TrackType.GRAPHIC, TrackType.OVERLAY, TrackType.IMAGE -> 0.74f to 0.54f
                else -> 0.68f to 0.48f
            }
            halfW = (canvasWidthPx * baseFracW * 0.5f * abs(transform.scaleX).coerceAtLeast(0.25f))
                .coerceAtLeast(minHalfW) + extraHitPadPx
            halfH = (canvasHeightPx * baseFracH * 0.5f * abs(transform.scaleY).coerceAtLeast(0.25f))
                .coerceAtLeast(minHalfH) + extraHitPadPx
        }

        if (abs(localX) <= halfW && abs(localY) <= halfH) {
            hits.add(layer)
        }
    }
    return hits
}

internal fun hitTestVisualLayer(
    pointPx: Offset,
    canvasWidthPx: Float,
    canvasHeightPx: Float,
    layersTopToBottom: List<Pair<CanvasLayerClip, TransformSpec>>,
    measuredSizesPx: Map<String, IntSize> = emptyMap(),
    extraHitPadPx: Float = 0f
): CanvasLayerClip? = hitTestAllVisualLayers(
    pointPx = pointPx,
    canvasWidthPx = canvasWidthPx,
    canvasHeightPx = canvasHeightPx,
    layersTopToBottom = layersTopToBottom,
    measuredSizesPx = measuredSizesPx,
    extraHitPadPx = extraHitPadPx
).firstOrNull()

internal fun normalizeAngleDegrees(degrees: Float): Float {
    var d = degrees % 360f
    if (d > 180f) d -= 360f
    if (d < -180f) d += 360f
    return d
}

internal fun snapAngleToCardinal(degrees: Float, thresholdDeg: Float = 3.5f): Pair<Float, Int?> {
    val norm = normalizeAngleDegrees(degrees)
    val cardinals = intArrayOf(0, 90, -90, 180, -180)
    for (c in cardinals) {
        if (abs(norm - c.toFloat()) <= thresholdDeg) {
            val snapped = if (c == -180) 180 else c
            return snapped.toFloat() to snapped
        }
    }
    return norm to null
}

internal fun decodeScaledVideoFrame(
    context: android.content.Context,
    asset: MediaAsset,
    frameUs: Long,
    maxEdgePx: Int
): android.graphics.Bitmap? = runCatching {
    val retriever = android.media.MediaMetadataRetriever()
    try {
        val localFile = asset.localPath?.let(::File)?.takeIf { it.exists() && it.length() > 0L }
        if (localFile != null) {
            retriever.setDataSource(localFile.absolutePath)
        } else {
            val uri = asset.uri.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
                ?: return@runCatching null
            retriever.setDataSource(context, uri)
        }
        val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            retriever.getScaledFrameAtTime(
                frameUs,
                android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                maxEdgePx,
                maxEdgePx
            ) ?: retriever.getScaledFrameAtTime(
                0L,
                android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                maxEdgePx,
                maxEdgePx
            )
        } else {
            retriever.getFrameAtTime(frameUs, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.getFrameAtTime(0L)
        }
        if (raw != null && (raw.width > maxEdgePx || raw.height > maxEdgePx)) {
            val scale = maxEdgePx.toFloat() / maxOf(raw.width, raw.height).toFloat()
            val scaledW = (raw.width * scale).roundToInt().coerceAtLeast(1)
            val scaledH = (raw.height * scale).roundToInt().coerceAtLeast(1)
            val resized = android.graphics.Bitmap.createScaledBitmap(raw, scaledW, scaledH, true)
            if (resized != raw) raw.recycle()
            resized
        } else {
            raw
        }
    } finally {
        runCatching { retriever.release() }
    }
}.getOrNull()

private data class CanvasVisualLook(
    val composeColorFilter: ColorFilter? = null,
    val renderEffect: RenderEffect? = null,
    val blurDp: Float = 0f,
    val vignetteAlpha: Float = 0f,
    val fallbackOverlayColor: Color? = null
)

/**
 * Combines ALL enabled visual effects and ColorGradeSpec on a clip into a single stacked
 * ColorMatrix + Blur and constructs an API 31+ RenderEffect so live TextureView video playback,
 * images, and stacked overlays render real-time color grading and blur identically to export.
 */
private fun buildCanvasVisualLook(
    effects: List<com.kimo.core.model.EffectSpec>,
    colorGrade: com.kimo.core.model.ColorGradeSpec? = null,
    extraBlurRadius: Float,
    restylePresetId: String? = null,
    restyleIntensity: Float = 0.85f,
    cutout: com.kimo.core.model.ClipCutoutSpec? = null
): CanvasVisualLook = runCatching {
    val cached = com.kimo.core.rendering.HardwarePreviewBuffer.getOrBuildVisualLook(
        effects = effects,
        colorGrade = colorGrade,
        extraBlurRadius = extraBlurRadius,
        restylePresetId = restylePresetId,
        restyleIntensity = restyleIntensity,
        cutout = cutout
    )
    CanvasVisualLook(
        composeColorFilter = cached.composeColorFilter,
        renderEffect = cached.renderEffect,
        blurDp = cached.blurDp,
        vignetteAlpha = cached.vignetteAlpha,
        fallbackOverlayColor = cached.fallbackOverlayColor
    )
}.getOrElse { CanvasVisualLook() }

/**
 * Chains Android 13+ AGSL 8-Band Selective HSL + Chroma Key + Parametric Video Masking on top
 * of any existing color/blur RenderEffect so live TextureView & image playback mirrors export 1:1.
 */
private fun chainLiveCompositingRenderEffect(
    baseEffect: RenderEffect?,
    chromaKey: com.kimo.core.model.ChromaKeySpec,
    mask: com.kimo.core.model.VideoMaskSpec,
    widthPx: Float,
    heightPx: Float,
    colorGrade: com.kimo.core.model.ColorGradeSpec? = null,
    privacyBlurRegions: List<com.kimo.core.model.PrivacyBlurRegion> = emptyList()
): RenderEffect? = runCatching {
    val hasHsl = colorGrade != null && com.kimo.core.color.HslSecondaryShaderEngine.hasActiveHslBands(colorGrade)
    val hasOptical = colorGrade != null && com.kimo.core.color.LensAndDeflickerShaderEngine.hasActiveOpticalCleanup(colorGrade)
    val hasFilm = colorGrade != null && com.kimo.core.color.FilmFinishShaderEngine.hasActiveFilmFinish(colorGrade)
    val hasPrivacyBlur = privacyBlurRegions.any { it.enabled }
    if (!hasHsl && !hasOptical && !hasFilm && !chromaKey.enabled && !mask.isActive && !hasPrivacyBlur) return@runCatching baseEffect
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return@runCatching baseEffect

    var currentAndroid: AndroidRenderEffect? = baseEffect?.asAndroidRenderEffect()
    if (hasPrivacyBlur) {
        val privAgsl = com.kimo.core.rendering.PrivacyBlurShaderEngine.buildLivePrivacyBlurRenderEffect(
            regions = privacyBlurRegions,
            surfaceWidthPx = widthPx,
            surfaceHeightPx = heightPx
        )
        if (privAgsl != null) {
            currentAndroid = if (currentAndroid != null) {
                runCatching { AndroidRenderEffect.createChainEffect(privAgsl, currentAndroid) }.getOrDefault(privAgsl)
            } else {
                privAgsl
            }
        }
    }
    if (hasHsl && colorGrade != null) {
        val hslAgsl = com.kimo.core.color.HslSecondaryShaderEngine.buildLiveHslRenderEffect(colorGrade)
        if (hslAgsl != null) {
            currentAndroid = if (currentAndroid != null) {
                runCatching { AndroidRenderEffect.createChainEffect(hslAgsl, currentAndroid) }.getOrDefault(hslAgsl)
            } else {
                hslAgsl
            }
        }
    }
    if (hasOptical && colorGrade != null) {
        val opticalAgsl = com.kimo.core.color.LensAndDeflickerShaderEngine.buildLiveLensAndDeflickerRenderEffect(
            grade = colorGrade,
            surfaceWidthPx = widthPx,
            surfaceHeightPx = heightPx
        )
        if (opticalAgsl != null) {
            currentAndroid = if (currentAndroid != null) {
                runCatching { AndroidRenderEffect.createChainEffect(opticalAgsl, currentAndroid) }.getOrDefault(opticalAgsl)
            } else {
                opticalAgsl
            }
        }
    }
    if (hasFilm && colorGrade != null) {
        val filmAgsl = com.kimo.core.color.FilmFinishShaderEngine.buildLiveFilmFinishRenderEffect(
            grade = colorGrade,
            surfaceWidthPx = widthPx,
            surfaceHeightPx = heightPx
        )
        if (filmAgsl != null) {
            currentAndroid = if (currentAndroid != null) {
                runCatching { AndroidRenderEffect.createChainEffect(filmAgsl, currentAndroid) }.getOrDefault(filmAgsl)
            } else {
                filmAgsl
            }
        }
    }
    if (chromaKey.enabled || mask.isActive) {
        val agsl = com.kimo.core.rendering.StudioCompositingEngine.buildLiveCompositingRenderEffect(
            chromaKey = chromaKey,
            mask = mask,
            surfaceWidthPx = widthPx,
            surfaceHeightPx = heightPx
        )
        if (agsl != null) {
            currentAndroid = if (currentAndroid != null) {
                runCatching { AndroidRenderEffect.createChainEffect(agsl, currentAndroid) }.getOrDefault(agsl)
            } else {
                agsl
            }
        }
    }
    currentAndroid?.asComposeRenderEffect() ?: baseEffect
}.getOrElse { baseEffect }

@Composable
private fun StudioCanvasBackgroundBackdropLayer(
    background: com.kimo.core.model.CanvasBackgroundSpec,
    frameModel: Any?,
    modifier: Modifier = Modifier
) {
    when (background.mode) {
        com.kimo.core.model.CanvasBackgroundMode.BLACK -> Unit
        com.kimo.core.model.CanvasBackgroundMode.SOLID -> {
            Box(modifier = modifier.background(Color(background.primaryColorHex)))
        }
        com.kimo.core.model.CanvasBackgroundMode.GRADIENT -> {
            androidx.compose.foundation.Canvas(modifier = modifier) {
                val rad = Math.toRadians(background.gradientAngleDeg.toDouble())
                val dx = cos(rad).toFloat() * size.width * 0.5f
                val dy = sin(rad).toFloat() * size.height * 0.5f
                val cx = size.width * 0.5f
                val cy = size.height * 0.5f
                drawRect(
                    brush = androidx.compose.ui.graphics.Brush.linearGradient(
                        colors = listOf(Color(background.primaryColorHex), Color(background.secondaryColorHex)),
                        start = Offset(cx - dx, cy - dy),
                        end = Offset(cx + dx, cy + dy)
                    )
                )
            }
        }
        com.kimo.core.model.CanvasBackgroundMode.BLUR_LIGHT,
        com.kimo.core.model.CanvasBackgroundMode.BLUR_MEDIUM,
        com.kimo.core.model.CanvasBackgroundMode.BLUR_STRONG -> {
            val blurRadiusDp = when (background.mode) {
                com.kimo.core.model.CanvasBackgroundMode.BLUR_LIGHT -> 10.dp
                com.kimo.core.model.CanvasBackgroundMode.BLUR_MEDIUM -> 18.dp
                else -> 28.dp
            }
            Box(modifier = modifier.background(Color(0xFF0A0C12))) {
                if (frameModel != null) {
                    AsyncImage(
                        model = frameModel,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = 1.24f
                                scaleY = 1.24f
                            }
                            .blur(blurRadiusDp)
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0x38000000))
                )
            }
        }
    }
}

@Composable
private fun StudioHslCanvasTouchDragOverlay(
    colorGrade: com.kimo.core.model.ColorGradeSpec,
    activeAsset: MediaAsset?,
    sampleFrameUs: Long,
    selectedBand: com.kimo.core.model.HslColorBand,
    hapticsEnabled: Boolean,
    onSelectBand: (com.kimo.core.model.HslColorBand) -> Unit,
    onUpdateBand: (com.kimo.core.model.HslColorBand, com.kimo.core.model.HslBandAdjustment, Boolean) -> Unit,
    onDismiss: () -> Unit,
    showTopHud: Boolean = true,
    modifier: Modifier = Modifier
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val view = LocalView.current
    var frameBitmap by remember(activeAsset?.id, sampleFrameUs / 150_000L) {
        mutableStateOf<android.graphics.Bitmap?>(null)
    }
    LaunchedEffect(activeAsset?.id, activeAsset?.localPath, sampleFrameUs / 150_000L) {
        val asset = activeAsset ?: return@LaunchedEffect
        frameBitmap = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            if (asset.mediaType == MediaType.IMAGE) {
                asset.localPath?.let { path ->
                    val opts = android.graphics.BitmapFactory.Options().apply {
                        inSampleSize = 4
                        inPreferredConfig = android.graphics.Bitmap.Config.ARGB_8888
                    }
                    android.graphics.BitmapFactory.decodeFile(path, opts)
                }
            } else {
                decodeScaledVideoFrame(context, asset, sampleFrameUs, maxEdgePx = 240)
            }
        }
    }

    var activeBand by remember { mutableStateOf(selectedBand) }
    var isDragging by remember { mutableStateOf(false) }
    var touchPoint by remember { mutableStateOf<Offset?>(null) }
    var liveAdj by remember(activeBand, colorGrade.hslBands) {
        mutableStateOf(colorGrade.hslBands[activeBand] ?: com.kimo.core.model.HslBandAdjustment())
    }
    val latestGrade by rememberUpdatedState(colorGrade)
    val latestBitmap by rememberUpdatedState(frameBitmap)

    Box(
        modifier = modifier
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    val h = size.height.toFloat().coerceAtLeast(1f)
                    val nx = (down.position.x / w).coerceIn(0f, 1f)
                    val ny = (down.position.y / h).coerceIn(0f, 1f)
                    val bmp = latestBitmap
                    val pickedBand = if (bmp != null && !bmp.isRecycled && bmp.width > 0 && bmp.height > 0) {
                        val px = (nx * (bmp.width - 1)).roundToInt().coerceIn(0, bmp.width - 1)
                        val py = (ny * (bmp.height - 1)).roundToInt().coerceIn(0, bmp.height - 1)
                        val argb = bmp.getPixel(px, py)
                        val r = ((argb ushr 16) and 0xFF) / 255f
                        val g = ((argb ushr 8) and 0xFF) / 255f
                        val b = (argb and 0xFF) / 255f
                        com.kimo.core.color.HslSecondaryShaderEngine.nearestBandForRgb(r, g, b)
                    } else {
                        activeBand
                    }
                    activeBand = pickedBand
                    onSelectBand(pickedBand)
                    val startAdj = latestGrade.hslBands[pickedBand] ?: com.kimo.core.model.HslBandAdjustment()
                    liveAdj = startAdj
                    touchPoint = down.position
                    isDragging = true
                    KimoHaptics.performSnapTick(view, hapticsEnabled)

                    var accumDx = 0f
                    var accumDy = 0f
                    var latestOut = startAdj
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            change.consume()
                            break
                        }
                        val delta = change.position - change.previousPosition
                        accumDx += delta.x
                        accumDy += delta.y
                        touchPoint = change.position
                        val nextHue = (startAdj.hueShiftDeg + (accumDx / w) * 120f).coerceIn(-60f, 60f)
                        val nextSat = (startAdj.saturationDelta - (accumDy / h) * 1.8f).coerceIn(-1f, 1f)
                        latestOut = startAdj.copy(hueShiftDeg = nextHue, saturationDelta = nextSat)
                        liveAdj = latestOut
                        onUpdateBand(pickedBand, latestOut, false)
                        change.consume()
                    }
                    isDragging = false
                    touchPoint = null
                    onUpdateBand(pickedBand, latestOut, true)
                }
            }
            .testTag("studio_hsl_canvas_touch_overlay")
    ) {
        // Crosshair ring at finger location while dragging
        val pt = touchPoint
        if (pt != null && isDragging) {
            androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    color = Color(activeBand.swatchHex),
                    radius = 22.dp.toPx(),
                    center = pt,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.5.dp.toPx())
                )
                drawCircle(
                    color = Color.White,
                    radius = 3.dp.toPx(),
                    center = pt
                )
            }
        }

        if (showTopHud) {
            // Top floating instruction / live telemetry HUD pill + Done button
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color(0xD90E1118),
                    border = if (!LocalStudioBorderless.current) BorderStroke(1.dp, Color(activeBand.swatchHex).copy(alpha = 0.85f)) else null
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(Color(activeBand.swatchHex))
                        )
                        Text(
                            text = if (isDragging) {
                                "${activeBand.label} · H ${liveAdj.hueShiftDeg.roundToInt()}° · S ${(liveAdj.saturationDelta * 100f).roundToInt()}%"
                            } else {
                                "Touch color & drag · ←→ Hue · ↑↓ Sat"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 1
                        )
                    }
                }
                Surface(
                    onClick = onDismiss,
                    shape = CircleShape,
                    color = Color(0xD91E293B),
                    border = if (!LocalStudioBorderless.current) BorderStroke(0.8.dp, Color.White.copy(alpha = 0.25f)) else null,
                    modifier = Modifier.testTag("hsl_canvas_touch_done_btn")
                ) {
                    Text(
                        text = "Done",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        } else if (isDragging) {
            Surface(
                shape = CircleShape,
                color = Color(0xD90E1118),
                border = if (!LocalStudioBorderless.current) BorderStroke(1.dp, Color(activeBand.swatchHex).copy(alpha = 0.85f)) else null,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(Color(activeBand.swatchHex))
                    )
                    Text(
                        text = "${activeBand.label} · H ${liveAdj.hueShiftDeg.roundToInt()}° · S ${(liveAdj.saturationDelta * 100f).roundToInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/**
 * Pre-API-33 fallback geometric clip shape for Parametric Video Masking so masks work cleanly
 * across older Android devices even when AGSL RuntimeShader is unavailable.
 */
private fun buildFallbackVideoMaskShape(
    mask: com.kimo.core.model.VideoMaskSpec
): androidx.compose.ui.graphics.Shape = androidx.compose.foundation.shape.GenericShape { size, _ ->
    val w = size.width.coerceAtLeast(1f)
    val h = size.height.coerceAtLeast(1f)
    val cx = mask.centerX * w
    val cy = mask.centerY * h
    val halfW = (mask.width * 0.5f * w).coerceAtLeast(4f)
    val halfH = (mask.height * 0.5f * h).coerceAtLeast(4f)
    val path = Path().apply {
        when (mask.shape) {
            com.kimo.core.model.VideoMaskShape.CIRCLE -> {
                addOval(Rect(cx - halfW, cy - halfH, cx + halfW, cy + halfH))
            }
            com.kimo.core.model.VideoMaskShape.RECTANGLE -> {
                val cr = mask.cornerRadius * minOf(halfW, halfH)
                addRoundRect(
                    androidx.compose.ui.geometry.RoundRect(
                        left = cx - halfW,
                        top = cy - halfH,
                        right = cx + halfW,
                        bottom = cy + halfH,
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(cr, cr)
                    )
                )
            }
            com.kimo.core.model.VideoMaskShape.LINEAR -> {
                addRect(Rect(0f, 0f, w, cy.coerceIn(1f, h)))
            }
            com.kimo.core.model.VideoMaskShape.MIRROR -> {
                addRect(Rect(0f, (cy - halfH).coerceAtLeast(0f), w, (cy + halfH).coerceAtMost(h)))
            }
            com.kimo.core.model.VideoMaskShape.HEART -> {
                val steps = 48
                for (i in 0..steps) {
                    val t = (i.toFloat() / steps) * (2.0 * Math.PI)
                    val hx = 16.0 * Math.pow(sin(t), 3.0)
                    val hy = -(13.0 * cos(t) - 5.0 * cos(2.0 * t) - 2.0 * cos(3.0 * t) - cos(4.0 * t))
                    val px = cx + (hx.toFloat() / 17f) * halfW
                    val py = cy + (hy.toFloat() / 16f) * halfH
                    if (i == 0) moveTo(px, py) else lineTo(px, py)
                }
                close()
            }
            com.kimo.core.model.VideoMaskShape.STAR -> {
                val points = 10
                for (i in 0 until points) {
                    val radiusFrac = if (i % 2 == 0) 1.0f else 0.42f
                    val angle = -Math.PI / 2.0 + i * (Math.PI / 5.0)
                    val px = cx + (cos(angle) * halfW * radiusFrac).toFloat()
                    val py = cy + (sin(angle) * halfH * radiusFrac).toFloat()
                    if (i == 0) moveTo(px, py) else lineTo(px, py)
                }
                close()
            }
            com.kimo.core.model.VideoMaskShape.NONE -> {
                addRect(Rect(0f, 0f, w, h))
            }
        }
    }
    if (mask.inverted) {
        val full = Path().apply { addRect(Rect(0f, 0f, w, h)) }
        op(full, path, androidx.compose.ui.graphics.PathOperation.Difference)
    } else {
        addPath(path)
    }
}


package com.kimo.features.studio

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
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.compose.PlayerSurface
import androidx.media3.ui.compose.SURFACE_TYPE_TEXTURE_VIEW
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
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val ratio = project.width.toFloat() / project.height.toFloat().coerceAtLeast(1f)
    val assetMap = remember(project.assets) { project.assets.associateBy { it.id } }

    // Resolve all active visual layers at current playhead in compositing order (bottom -> top)
    val baseVideoLayer = remember(project.tracks, assetMap, playheadUs) {
        project.tracks
            .filter { it.type == TrackType.VIDEO && it.visible }
            .firstNotNullOfOrNull { track ->
                val active = track.clips.firstOrNull { clip ->
                    val end = clip.timelineStartUs + TimelineEngine.clipDurationUs(clip)
                    playheadUs in clip.timelineStartUs..end
                } ?: track.clips.firstOrNull()
                active?.let { CanvasLayerClip(track.id, track.type, it, assetMap[it.assetId]) }
            }
    }

    val sortedVisualTracksBottomToTop = remember(project.tracks) {
        TimelineEngine.sortVisualTracksBottomToTop(project.tracks)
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
        (selectedLayer.trackType.isVisualTrack || selectedLayer.trackType == TrackType.TEXT)

    // Smooth 60fps local transform state: keep unsnapped rawTransform separate from snapped liveTransform
    // so dragging across center (x=0 or y=0) never gets trapped on the center snap guide.
    // Note: intentionally unkeyed on selectedClipId so selecting a layer at gesture start never resets mid-drag/pinch.
    var rawTransform by remember {
        mutableStateOf(selectedLayer?.clip?.transform ?: TransformSpec())
    }
    var liveTransform by remember {
        mutableStateOf(selectedLayer?.clip?.transform ?: TransformSpec())
    }
    var activeTransformClipId by remember { mutableStateOf<String?>(null) }
    var isTransforming by remember { mutableStateOf(false) }
    val latestOnAssetDragActiveChanged by rememberUpdatedState(onAssetDragActiveChanged)
    LaunchedEffect(isTransforming) {
        latestOnAssetDragActiveChanged(isTransforming)
    }

    LaunchedEffect(
        selectedLayer?.clip?.id,
        selectedLayer?.clip?.transform,
        selectedLayer?.clip?.keyframes,
        playheadUs,
        isTransforming
    ) {
        if (!isTransforming) {
            if (selectedLayer != null) {
                val localUs = (playheadUs - selectedLayer.clip.timelineStartUs).coerceAtLeast(0L)
                val evaluated = MotionCurveEvaluator.evaluateTransformAt(selectedLayer.clip, localUs)
                rawTransform = evaluated
                liveTransform = evaluated
                activeTransformClipId = selectedLayer.clip.id
            } else {
                activeTransformClipId = null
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

    var showHorizontalGuide by remember { mutableStateOf(false) }
    var showVerticalGuide by remember { mutableStateOf(false) }
    var snappedRotationAngle by remember { mutableStateOf<Int?>(null) }
    var snapshotPushed by remember { mutableStateOf(false) }

    fun effectiveTransformFor(layer: CanvasLayerClip): TransformSpec {
        if (isTransforming && (layer.clip.id == activeTransformClipId || layer.clip.id == selectedClipId)) {
            return liveTransform
        }
        val localUs = (playheadUs - layer.clip.timelineStartUs).coerceAtLeast(0L)
        return MotionCurveEvaluator.evaluateTransformAt(layer.clip, localUs)
    }

    // Top-to-bottom interactive layer list for accurate hit-testing in screen space
    val hitTestLayersTopToBottom = remember(
        activeTextLayers,
        activeOverlayLayers,
        baseVideoLayer,
        playheadUs,
        isTransforming,
        activeTransformClipId,
        liveTransform
    ) {
        buildList {
            activeTextLayers.asReversed().forEach { layer ->
                add(layer to effectiveTransformFor(layer))
            }
            activeOverlayLayers.asReversed().forEach { layer ->
                add(layer to effectiveTransformFor(layer))
            }
            baseVideoLayer?.let { base ->
                add(base to effectiveTransformFor(base))
            }
        }
    }
    val latestHitTestLayers by rememberUpdatedState(hitTestLayersTopToBottom)

    fun applyGestureTransform(nextRaw: TransformSpec, saveNow: Boolean): TransformSpec {
        val normalizedDeg = normalizeAngleDegrees(nextRaw.rotationDegrees)
        val normalizedRaw = nextRaw.copy(rotationDegrees = normalizedDeg)
        rawTransform = normalizedRaw
        val snapResult = TimelineEngine.snapTransformToCanvasGuides(normalizedRaw)
        val cardinalSnap = snapAngleToCardinal(snapResult.transform.rotationDegrees, thresholdDeg = 3.5f)
        val finalTransform = snapResult.transform.copy(rotationDegrees = cardinalSnap.first)
        if ((snapResult.snappedHorizontalCenter && !showHorizontalGuide) ||
            (snapResult.snappedVerticalCenter && !showVerticalGuide) ||
            (cardinalSnap.second != null && cardinalSnap.second != snappedRotationAngle)
        ) {
            KimoHaptics.performSnapTick(view, hapticsEnabled)
        }
        showHorizontalGuide = snapResult.snappedHorizontalCenter
        showVerticalGuide = snapResult.snappedVerticalCenter
        snappedRotationAngle = cardinalSnap.second
        liveTransform = finalTransform
        latestOnUpdateTransform(finalTransform, saveNow)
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

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .pointerInput(Unit) {
                detectTapGestures(onTap = { latestOnSelectClip(null, null) })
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
                stiffness = Spring.StiffnessMediumLow
            ),
            label = "canvas_auto_width"
        )
        val animatedCanvasH by animateDpAsState(
            targetValue = targetCanvasH.coerceIn(110.dp, availH),
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow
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
                    // Unified frameless screen-space gesture handler:
                    // 1-finger tap selects topmost hit layer, 1-finger drag moves it smoothly,
                    // 2-finger pinch zooms & twists to rotate anywhere on canvas with zero selection frame.
                    .pointerInput(isDoodleDrawMode) {
                        if (isDoodleDrawMode) return@pointerInput
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val wPx = size.width.toFloat().coerceAtLeast(1f)
                            val hPx = size.height.toFloat().coerceAtLeast(1f)
                            val touchSlop = viewConfiguration.touchSlop
                            val hitLayerOnDown = hitTestVisualLayer(
                                pointPx = down.position,
                                canvasWidthPx = wPx,
                                canvasHeightPx = hPx,
                                layersTopToBottom = latestHitTestLayers
                            )
                            var gestureTarget: CanvasLayerClip? = when {
                                hitLayerOnDown != null && hitLayerOnDown.trackType != TrackType.VIDEO -> hitLayerOnDown
                                latestIsVisualSelection && latestSelectedLayer != null -> latestSelectedLayer
                                else -> hitLayerOnDown ?: latestBaseVideoLayer
                            }
                            var pastTouchSlop = false
                            var totalPan = Offset.Zero
                            var totalZoom = 1f
                            var totalRotation = 0f
                            var hadMultiTouch = false
                            var transformed = false
                            var workingRawTransform: TransformSpec? = null
                            var latestCommittedTransform: TransformSpec? = null

                            while (true) {
                                val event = awaitPointerEvent()
                                val pressedCount = event.changes.count { it.pressed }
                                if (pressedCount == 0) break
                                if (pressedCount >= 2) {
                                    hadMultiTouch = true
                                    if (gestureTarget == null) {
                                        val centroid = event.calculateCentroid(useCurrent = false)
                                        gestureTarget = hitTestVisualLayer(
                                            pointPx = centroid,
                                            canvasWidthPx = wPx,
                                            canvasHeightPx = hPx,
                                            layersTopToBottom = latestHitTestLayers
                                        ) ?: latestSelectedLayer ?: latestBaseVideoLayer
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
                                        val target = gestureTarget
                                        if (target != null) {
                                            if (latestSelectedLayer?.clip?.id != target.clip.id) {
                                                latestOnSelectClip(target.trackId, target.clip.id)
                                            }
                                            workingRawTransform = beginLayerTransform(target)
                                        }
                                    }
                                }

                                if (pastTouchSlop) {
                                    val target = gestureTarget
                                    val cur = workingRawTransform
                                    if (target != null && cur != null &&
                                        (panChange != Offset.Zero || zoomChange != 1f || rotationChange != 0f)
                                    ) {
                                        transformed = true
                                        if (latestSelectedLayer?.clip?.id != target.clip.id) {
                                            latestOnSelectClip(target.trackId, target.clip.id)
                                        }
                                        val nextRaw = cur.copy(
                                            translateX = (cur.translateX + panChange.x / wPx).coerceIn(-0.95f, 0.95f),
                                            translateY = (cur.translateY + panChange.y / hPx).coerceIn(-0.95f, 0.95f),
                                            scaleX = (cur.scaleX * zoomChange).coerceIn(0.20f, 3.5f),
                                            scaleY = (cur.scaleY * zoomChange).coerceIn(0.20f, 3.5f),
                                            rotationDegrees = normalizeAngleDegrees(cur.rotationDegrees + rotationChange)
                                        )
                                        workingRawTransform = nextRaw
                                        latestCommittedTransform = applyGestureTransform(nextRaw, saveNow = false)
                                    }
                                    event.changes.forEach { change ->
                                        if (change.pressed) change.consume()
                                    }
                                }
                            }

                            if (transformed || isTransforming || snapshotPushed) {
                                val finalToCommit = latestCommittedTransform ?: latestLiveTransform
                                if (isTransforming) {
                                    latestOnUpdateTransform(finalToCommit, true)
                                }
                                isTransforming = false
                                snapshotPushed = false
                                showHorizontalGuide = false
                                showVerticalGuide = false
                                snappedRotationAngle = null
                                activeTransformClipId = null
                            } else if (!hadMultiTouch && !pastTouchSlop) {
                                // Clean single-finger tap: select hit overlay/text or toggle base video
                                val hit = hitLayerOnDown
                                if (hit != null) {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    if (latestSelectedLayer?.clip?.id == hit.clip.id) {
                                        latestOnSelectClip(null, null)
                                    } else {
                                        latestOnSelectClip(hit.trackId, hit.clip.id)
                                    }
                                } else {
                                    latestOnSelectClip(null, null)
                                }
                            }
                        }
                    }
            ) {
                val canvasWidthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                val canvasHeightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)

                // 1. Base Video / Primary Media Layer with LIVE 60fps graphicsLayer transform + transitions + GPU cached filters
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
                val baseColorGrade = if (colorCompareBefore) null else baseVideoLayer?.clip?.colorGrade
                val baseRestyleId = if (colorCompareBefore) null else baseVideoLayer?.clip?.restylePresetId
                val baseRestyleInt = baseVideoLayer?.clip?.restyleIntensity ?: 0.85f
                val baseCutout = baseVideoLayer?.clip?.cutout
                val baseVisualLook = remember(
                    baseVideoLayer?.clip?.effects,
                    baseColorGrade,
                    baseRestyleId,
                    baseRestyleInt,
                    baseCutout,
                    (baseKeyframedBlur * 2f).roundToInt()
                ) {
                    buildCanvasVisualLook(
                        effects = baseVideoLayer?.clip?.effects.orEmpty(),
                        colorGrade = baseColorGrade,
                        extraBlurRadius = baseKeyframedBlur,
                        restylePresetId = baseRestyleId,
                        restyleIntensity = baseRestyleInt,
                        cutout = baseCutout
                    )
                }

                val baseClip = baseVideoLayer?.clip
                val baseIsImage = baseVideoLayer?.asset?.mediaType == MediaType.IMAGE
                val baseImageShape = when (baseClip?.imageMaskShape) {
                    com.kimo.core.model.ImageMaskShape.CIRCLE -> CircleShape
                    com.kimo.core.model.ImageMaskShape.ROUNDED_RECT -> RoundedCornerShape(18.dp)
                    com.kimo.core.model.ImageMaskShape.PILL -> RoundedCornerShape(50)
                    else -> RoundedCornerShape(0.dp)
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(1f)
                        .graphicsLayer {
                            transformOrigin = TransformOrigin(baseTransform.anchorX, baseTransform.anchorY)
                            translationX = (baseTransform.translateX + baseTransition.translateXFraction + baseRecipe.translateXFraction) * canvasWidthPx
                            translationY = (baseTransform.translateY + baseTransition.translateYFraction + baseRecipe.translateYFraction) * canvasHeightPx
                            scaleX = baseTransform.scaleX * baseTransition.scaleX * baseRecipe.scaleX * if (baseTransform.flipHorizontal) -1f else 1f
                            scaleY = baseTransform.scaleY * baseTransition.scaleY * baseRecipe.scaleY * if (baseTransform.flipVertical) -1f else 1f
                            rotationZ = baseTransform.rotationDegrees + baseTransition.rotationDegrees + baseRecipe.rotationDegrees
                            alpha = (baseTransform.opacity * baseTransition.alpha * baseRecipe.alpha).coerceIn(0f, 1f)
                        }
                        .then(
                            if (baseIsImage && baseClip?.imageMaskShape != null &&
                                baseClip.imageMaskShape != com.kimo.core.model.ImageMaskShape.NONE
                            ) {
                                Modifier.clip(baseImageShape)
                            } else Modifier
                        )
                        .then(
                            when {
                                baseClip?.cutout?.enabled == true && baseClip.cutout.backgroundColorHex != null -> {
                                    Modifier.background(Color(baseClip.cutout.backgroundColorHex))
                                }
                                baseIsImage && baseClip?.backgroundColorHex != null -> {
                                    Modifier.background(Color(baseClip.backgroundColorHex))
                                }
                                else -> Modifier
                            }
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

                    val baseAsset = baseVideoLayer?.asset
                    val fallbackThumb = remember(baseVideoLayer?.clip?.assetId, thumbnailsByAssetId) {
                        baseVideoLayer?.clip?.assetId?.let { aid ->
                            thumbnailsByAssetId[aid]
                                ?.firstOrNull()
                                ?.let { File(it) }
                                ?.takeIf { it.exists() && it.length() > 0L }
                        }
                    }
                    // On-demand fast first-frame Bitmap fallback for VIDEO clips if thumbnail strip isn't ready yet
                    val context = androidx.compose.ui.platform.LocalContext.current
                    var liveVideoPosterBitmap by remember(baseAsset?.id, baseVideoLayer?.clip?.sourceStartUs) {
                        mutableStateOf<android.graphics.Bitmap?>(null)
                    }
                    LaunchedEffect(baseAsset?.id, baseAsset?.localPath, baseAsset?.uri, fallbackThumb, baseIsImage) {
                        if (!baseIsImage && baseAsset != null && fallbackThumb == null) {
                            liveVideoPosterBitmap = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                val frameUs = (baseVideoLayer.clip.sourceStartUs).coerceAtLeast(0L)
                                decodeScaledVideoFrame(context, baseAsset, frameUs, maxEdgePx = 720)
                            }
                        }
                    }

                    // Track when ExoPlayer actually renders a real video frame so we never show a black flash
                    var hasRenderedVideoFrame by remember(player, baseAsset?.id) {
                        mutableStateOf(
                            player != null &&
                                player.videoSize.width > 0 &&
                                player.playbackState == Player.STATE_READY
                        )
                    }
                    val assetNaturalAspectRatio = remember(baseAsset?.id, baseAsset?.width, baseAsset?.height, baseAsset?.rotation) {
                        baseAsset?.let { asset ->
                            com.kimo.core.media.MediaImportEngine.resolveDisplayDimensions(asset)?.let { (w, h) ->
                                w.toFloat() / h.toFloat().coerceAtLeast(1f)
                            }
                        }
                    }
                    var liveVideoAspectRatio by remember(player, baseAsset?.id) {
                        val vs = player?.videoSize
                        val initial = if (vs != null && vs.width > 0 && vs.height > 0) {
                            (vs.width * vs.pixelWidthHeightRatio) / vs.height.toFloat()
                        } else {
                            null
                        }
                        mutableStateOf(initial)
                    }
                    DisposableEffect(player, baseAsset?.id) {
                        val listener = object : Player.Listener {
                            override fun onRenderedFirstFrame() {
                                hasRenderedVideoFrame = true
                            }
                            override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                                if (videoSize.width > 0 && videoSize.height > 0) {
                                    liveVideoAspectRatio = (videoSize.width * videoSize.pixelWidthHeightRatio) /
                                        videoSize.height.toFloat()
                                    if (player?.playbackState == Player.STATE_READY) {
                                        hasRenderedVideoFrame = true
                                    }
                                }
                            }
                        }
                        player?.addListener(listener)
                        onDispose {
                            player?.removeListener(listener)
                        }
                    }

                    // 1a. Always paint poster/thumbnail beneath TextureView until first video frame renders (and for image clips / fallback)
                    if (baseVideoLayer != null && (baseIsImage || !hasPlayableComposition || player == null || !hasRenderedVideoFrame)) {
                        val model: Any? = if (baseIsImage) {
                            baseAsset.localPath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
                                ?: fallbackThumb
                                ?: baseAsset.uri.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
                        } else {
                            // For VIDEO assets, NEVER pass .mp4 directly to Coil AsyncImage (Coil cannot decode mp4 -> black screen)
                            fallbackThumb ?: liveVideoPosterBitmap
                        }
                        if (model != null) {
                            AsyncImage(
                                model = model,
                                contentDescription = baseVideoLayer.clip.label,
                                contentScale = ContentScale.Fit,
                                colorFilter = baseVisualLook.composeColorFilter,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .then(blurModifier)
                            )
                        }
                    }

                    // 1b. Hardware / Software ExoPlayer live video surface — strictly aspect-ratio preserved so landscape videos never squish/stretch
                    if (hasPlayableComposition && player != null && !baseIsImage) {
                        val effectiveVideoRatio = (liveVideoAspectRatio ?: assetNaturalAspectRatio)?.coerceIn(0.35f, 3.0f)
                        BoxWithConstraints(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            val fittedMod = if (effectiveVideoRatio != null && maxWidth > 0.dp && maxHeight > 0.dp) {
                                val boxRatio = maxWidth.value / maxHeight.value.coerceAtLeast(1f)
                                if (effectiveVideoRatio >= boxRatio) {
                                    Modifier
                                        .width(maxWidth)
                                        .height((maxWidth / effectiveVideoRatio).coerceAtMost(maxHeight))
                                } else {
                                    Modifier
                                        .height(maxHeight)
                                        .width((maxHeight * effectiveVideoRatio).coerceAtMost(maxWidth))
                                }
                            } else {
                                Modifier.fillMaxSize()
                            }
                            val surfaceModifier = if (baseVisualLook.renderEffect != null) {
                                fittedMod
                                    .graphicsLayer {
                                        renderEffect = baseVisualLook.renderEffect
                                    }
                                    .then(blurModifier)
                            } else {
                                fittedMod.then(blurModifier)
                            }
                            PlayerSurface(
                                player = player,
                                surfaceType = SURFACE_TYPE_TEXTURE_VIEW,
                                modifier = surfaceModifier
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

                    // Fallback tint veil for API < 31 TextureView playback where RenderEffect isn't available
                    if (baseVisualLook.renderEffect == null && !baseIsImage && baseVisualLook.fallbackOverlayColor != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(baseVisualLook.fallbackOverlayColor)
                        )
                    }

                    // Color Grading Vignette edge stroke shading overlay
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

                    // Transition light flash overlay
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
                    val overlayColorGrade = if (colorCompareBefore) null else overlayLayer.clip.colorGrade
                    val overlayRestyleId = if (colorCompareBefore) null else overlayLayer.clip.restylePresetId
                    val overlayRestyleInt = overlayLayer.clip.restyleIntensity
                    val overlayCutout = overlayLayer.clip.cutout
                    val overlayLook = remember(
                        overlayLayer.clip.effects,
                        overlayColorGrade,
                        overlayRestyleId,
                        overlayRestyleInt,
                        overlayCutout,
                        (overlayKeyframedBlur * 4f).roundToInt()
                    ) {
                        buildCanvasVisualLook(
                            effects = overlayLayer.clip.effects,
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

                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .zIndex(overlayZ)
                            .width(overlayBoxW)
                            .height(overlayBoxH)
                            .graphicsLayer {
                                transformOrigin = TransformOrigin(t.anchorX, t.anchorY)
                                translationX = (t.translateX + overlayTr.translateXFraction + overlayRecipe.translateXFraction) * canvasWidthPx
                                translationY = (t.translateY + overlayTr.translateYFraction + overlayRecipe.translateYFraction) * canvasHeightPx
                                scaleX = t.scaleX * overlayTr.scaleX * overlayRecipe.scaleX * if (t.flipHorizontal) -1f else 1f
                                scaleY = t.scaleY * overlayTr.scaleY * overlayRecipe.scaleY * if (t.flipVertical) -1f else 1f
                                rotationZ = t.rotationDegrees + overlayTr.rotationDegrees + overlayRecipe.rotationDegrees
                                alpha = (t.opacity * overlayTr.alpha * overlayRecipe.alpha).coerceIn(0f, 1f)
                                if (overlayLook.renderEffect != null) {
                                    renderEffect = overlayLook.renderEffect
                                }
                            }
                            .clip(overlayMaskShape)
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
                                if (overlayLayer.clip.borderWidthDp > 0.2f) {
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

                // 3. Brand Kit Logo Watermark (Top-End corner when configured)
                val logoFile = project.brandKit.logoAssetId?.let { File(it) }?.takeIf { it.exists() }
                if (logoFile != null) {
                    AsyncImage(
                        model = logoFile,
                        contentDescription = "Brand logo watermark",
                        contentScale = ContentScale.Crop,
                        alpha = project.brandKit.watermarkOpacity.coerceIn(0.1f, 1f),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .zIndex(140f)
                            .padding(KimoSpacing.xs)
                            .size(36.dp)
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

                    // Live text motion evaluation driven by playhead.
                    // When paused right at creation/start (t < 120ms), display resting full-opacity
                    // form so newly added text is immediately crisp and editable on the canvas.
                    val rawAnimProgress = (textLocalUs.toFloat() / 650_000f).coerceIn(0f, 1f)
                    val isPausedAtStart = !isPlaying && textLocalUs < 120_000L
                    val animProgress = if (isPausedAtStart) 1f else rawAnimProgress
                    val clipProgress = (textLocalUs.toFloat() / textDurUs.toFloat()).coerceIn(0f, 1f)
                    val waveVal = if (isPausedAtStart) 0f else kotlin.math.sin((textLocalUs / 220_000.0) * Math.PI).toFloat()
                    val motionScale = when (style.motion) {
                        com.kimo.core.model.TextOverlayMotion.POP_IN ->
                            if (animProgress < 0.6f) 0.55f + (animProgress / 0.6f) * 0.55f
                            else 1.10f - ((animProgress - 0.6f) / 0.4f) * 0.10f
                        com.kimo.core.model.TextOverlayMotion.BOUNCE -> 1f + 0.08f * abs(waveVal)
                        com.kimo.core.model.TextOverlayMotion.ZOOM_BURST -> 1.45f - 0.45f * animProgress
                        else -> 1f
                    }
                    val motionOffsetY = when (style.motion) {
                        com.kimo.core.model.TextOverlayMotion.SLIDE_UP -> (1f - animProgress) * 38f
                        com.kimo.core.model.TextOverlayMotion.WAVE -> waveVal * 7f
                        com.kimo.core.model.TextOverlayMotion.BOUNCE -> -abs(waveVal) * 9f
                        else -> 0f
                    }
                    val motionAlpha = when (style.motion) {
                        com.kimo.core.model.TextOverlayMotion.FADE_GLOW ->
                            if (isPausedAtStart) 1f else (0.45f + 0.55f * abs(waveVal)).coerceIn(0.4f, 1f)
                        com.kimo.core.model.TextOverlayMotion.POP_IN,
                        com.kimo.core.model.TextOverlayMotion.SLIDE_UP,
                        com.kimo.core.model.TextOverlayMotion.ZOOM_BURST ->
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

                    Surface(
                        shape = textShape,
                        color = bgColor,
                        border = null,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .zIndex(100f + idx)
                            .widthIn(max = with(density) { (canvasWidthPx * 0.90f).toDp() })
                            .graphicsLayer {
                                transformOrigin = TransformOrigin(t.anchorX, t.anchorY)
                                translationX = (t.translateX + textTr.translateXFraction + textRecipe.translateXFraction) * canvasWidthPx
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
                                letterSpacing = style.letterSpacingSp.sp,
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
                if (activeSubtitleCue != null) {
                    val subtitleTrack = project.tracks.firstOrNull { it.type == TrackType.SUBTITLE }
                    val matchingSubClip = subtitleTrack?.clips?.firstOrNull {
                        playheadUs in it.timelineStartUs..(it.timelineStartUs + TimelineEngine.clipDurationUs(it))
                    } ?: subtitleTrack?.clips?.firstOrNull()

                    val style = project.subtitleStyle
                    val frame = SubtitleStyleEngine.evaluateRenderFrame(
                        cue = activeSubtitleCue,
                        playheadUs = playheadUs,
                        style = style,
                        displayMode = subtitleDisplayMode
                    )
                    val verticalBias = (style.verticalPosition.coerceIn(0.12f, 0.90f) * 2f - 1f)
                        .coerceIn(-0.82f, 0.86f)

                    KimoAnimatedSubtitleOverlay(
                        frame = frame,
                        style = style,
                        frameWidthPx = canvasWidthPx,
                        frameHeightPx = canvasHeightPx,
                        onClick = {
                            if (subtitleTrack != null && matchingSubClip != null) {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                onSelectClip(subtitleTrack.id, matchingSubClip.id)
                            }
                        },
                        modifier = Modifier
                            .align(BiasAlignment(0f, verticalBias))
                            .zIndex(160f)
                            .graphicsLayer {
                                translationY = frame.translateYFraction * canvasHeightPx
                            }
                            .testTag("studio_live_subtitle_overlay")
                    )
                }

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

                // 6. Frameless Center Snapping Guide Crosshairs + Transient Transform Readout (only while actively dragging/pinching/rotating)
                if (showHorizontalGuide) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .zIndex(200f)
                            .width(1.2.dp)
                            .fillMaxHeight()
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.85f))
                    )
                }
                if (showVerticalGuide) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .zIndex(200f)
                            .height(1.2.dp)
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.85f))
                    )
                }
                if (isTransforming) {
                    Surface(
                        shape = CircleShape,
                        color = KimoDesign.colors.mediaStageBackground.copy(alpha = 0.86f),
                        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
                        shadowElevation = 0.dp,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .zIndex(201f)
                            .padding(top = 8.dp)
                            .testTag("canvas_transform_readout_pill")
                    ) {
                        val scalePct = (liveTransform.scaleX * 100f).roundToInt()
                        val angleDeg = liveTransform.rotationDegrees.roundToInt()
                        Text(
                            text = "${scalePct}% • ${angleDeg}°",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = KimoDesign.colors.mediaStageOnSurface,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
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
                // 7. Instant Hold-to-Compare Original pill (when any look, restyle, or filter is applied)
                val baseClipHasLook = baseClip != null && (
                    baseClip.colorGrade.enabled ||
                        !baseClip.restylePresetId.isNullOrBlank() ||
                        baseClip.effects.any { it.enabled }
                    )
                if (onHoldCompareOriginalChanged != null && baseClipHasLook && !isDoodleDrawMode && !isTransforming) {
                    Surface(
                        shape = CircleShape,
                        color = if (colorCompareBefore) MaterialTheme.colorScheme.primary.copy(alpha = 0.92f) else Color(0xBF111318),
                        border = BorderStroke(
                            0.8.dp,
                            if (colorCompareBefore) Color.White else Color.White.copy(alpha = 0.28f)
                        ),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .zIndex(202f)
                            .padding(top = 8.dp, end = 8.dp)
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

internal fun hitTestVisualLayer(
    pointPx: Offset,
    canvasWidthPx: Float,
    canvasHeightPx: Float,
    layersTopToBottom: List<Pair<CanvasLayerClip, TransformSpec>>
): CanvasLayerClip? {
    if (canvasWidthPx <= 1f || canvasHeightPx <= 1f) return null
    val cx = canvasWidthPx * 0.5f
    val cy = canvasHeightPx * 0.5f

    for ((layer, transform) in layersTopToBottom) {
        if (layer.trackType == TrackType.VIDEO) {
            return layer
        }
        val (baseFracW, baseFracH) = when (layer.trackType) {
            TrackType.TEXT -> 0.54f to 0.16f
            TrackType.STICKER -> 0.44f to 0.34f
            TrackType.GRAPHIC, TrackType.OVERLAY, TrackType.IMAGE -> 0.74f to 0.54f
            else -> 0.68f to 0.48f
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

        val halfW = (canvasWidthPx * baseFracW * 0.5f * abs(transform.scaleX).coerceAtLeast(0.2f))
            .coerceAtLeast(36f)
        val halfH = (canvasHeightPx * baseFracH * 0.5f * abs(transform.scaleY).coerceAtLeast(0.2f))
            .coerceAtLeast(28f)

        if (abs(localX) <= halfW && abs(localY) <= halfH) {
            return layer
        }
    }
    return null
}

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

private fun decodeScaledVideoFrame(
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
): CanvasVisualLook {
    val cached = com.kimo.core.rendering.HardwarePreviewBuffer.getOrBuildVisualLook(
        effects = effects,
        colorGrade = colorGrade,
        extraBlurRadius = extraBlurRadius,
        restylePresetId = restylePresetId,
        restyleIntensity = restyleIntensity,
        cutout = cutout
    )
    return CanvasVisualLook(
        composeColorFilter = cached.composeColorFilter,
        renderEffect = cached.renderEffect,
        blurDp = cached.blurDp,
        vignetteAlpha = cached.vignetteAlpha,
        fallbackOverlayColor = cached.fallbackOverlayColor
    )
}

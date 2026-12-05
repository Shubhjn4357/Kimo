package com.kimo.features.studio

import android.graphics.ColorMatrix as AndroidColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.Shader
import android.net.Uri
import android.os.Build
import androidx.annotation.OptIn
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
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
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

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

    val activeOverlayLayers = remember(project.tracks, assetMap, playheadUs) {
        project.tracks
            .filter { it.type.isOverlayVisualTrack && it.visible }
            .reversed() // Bottom-most overlay rendered first, top-most overlay on top
            .flatMap { track ->
                track.clips.filter { clip ->
                    val end = clip.timelineStartUs + TimelineEngine.clipDurationUs(clip)
                    playheadUs in clip.timelineStartUs..end
                }.map { clip ->
                    CanvasLayerClip(track.id, track.type, clip, assetMap[clip.assetId])
                }
            }
    }

    val activeTextLayers = remember(project.tracks, playheadUs) {
        project.tracks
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
    var rawTransform by remember(selectedClipId) {
        mutableStateOf(selectedLayer?.clip?.transform ?: TransformSpec())
    }
    var liveTransform by remember(selectedClipId) {
        mutableStateOf(selectedLayer?.clip?.transform ?: TransformSpec())
    }
    var activeTransformClipId by remember { mutableStateOf<String?>(null) }
    var isTransforming by remember { mutableStateOf(false) }

    LaunchedEffect(
        selectedLayer?.clip?.id,
        selectedLayer?.clip?.transform,
        selectedLayer?.clip?.keyframes,
        playheadUs,
        isTransforming
    ) {
        if (!isTransforming && selectedLayer != null) {
            val localUs = (playheadUs - selectedLayer.clip.timelineStartUs).coerceAtLeast(0L)
            val evaluated = MotionCurveEvaluator.evaluateTransformAt(selectedLayer.clip, localUs)
            rawTransform = evaluated
            liveTransform = evaluated
            activeTransformClipId = selectedLayer.clip.id
        }
    }

    val latestSelectedLayer by rememberUpdatedState(selectedLayer)
    val latestIsVisualSelection by rememberUpdatedState(isVisualSelection)
    val latestRawTransform by rememberUpdatedState(rawTransform)
    val latestLiveTransform by rememberUpdatedState(liveTransform)
    val latestPlayheadUs by rememberUpdatedState(playheadUs)
    val latestOnSelectClip by rememberUpdatedState(onSelectClip)
    val latestOnBeginTransformEdit by rememberUpdatedState(onBeginTransformEdit)
    val latestOnUpdateTransform by rememberUpdatedState(onUpdateTransform)

    var showHorizontalGuide by remember { mutableStateOf(false) }
    var showVerticalGuide by remember { mutableStateOf(false) }
    var snapshotPushed by remember { mutableStateOf(false) }

    fun effectiveTransformFor(layer: CanvasLayerClip): TransformSpec {
        if (isTransforming && (layer.clip.id == activeTransformClipId || layer.clip.id == selectedClipId)) {
            return liveTransform
        }
        val localUs = (playheadUs - layer.clip.timelineStartUs).coerceAtLeast(0L)
        return MotionCurveEvaluator.evaluateTransformAt(layer.clip, localUs)
    }

    fun applyGestureTransform(nextRaw: TransformSpec, saveNow: Boolean) {
        rawTransform = nextRaw
        val snapResult = TimelineEngine.snapTransformToCanvasGuides(nextRaw)
        if ((snapResult.snappedHorizontalCenter && !showHorizontalGuide) ||
            (snapResult.snappedVerticalCenter && !showVerticalGuide)
        ) {
            KimoHaptics.performSnapTick(view, hapticsEnabled)
        }
        showHorizontalGuide = snapResult.snappedHorizontalCenter
        showVerticalGuide = snapResult.snappedVerticalCenter
        liveTransform = snapResult.transform
        latestOnUpdateTransform(snapResult.transform, saveNow)
    }

    fun beginLayerTransform(layer: CanvasLayerClip) {
        if (!isTransforming || activeTransformClipId != layer.clip.id) {
            val localUs = (latestPlayheadUs - layer.clip.timelineStartUs).coerceAtLeast(0L)
            val evaluated = MotionCurveEvaluator.evaluateTransformAt(layer.clip, localUs)
            rawTransform = evaluated
            liveTransform = evaluated
            activeTransformClipId = layer.clip.id
        }
        if (!snapshotPushed) {
            latestOnBeginTransformEdit()
            snapshotPushed = true
        }
        isTransforming = true
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .pointerInput(Unit) {
                detectTapGestures(onTap = { latestOnSelectClip(null, null) })
            },
        contentAlignment = Alignment.Center
    ) {
        val safeRatio = ratio.coerceIn(0.45f, 1.95f)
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
                    // Track pointer release to end active transform cleanly & persist
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                if (event.changes.all { !it.pressed } && (isTransforming || snapshotPushed)) {
                                    if (isTransforming) {
                                        latestOnUpdateTransform(latestLiveTransform, true)
                                    }
                                    isTransforming = false
                                    snapshotPushed = false
                                    showHorizontalGuide = false
                                    showVerticalGuide = false
                                }
                            }
                        }
                    }
                    // Tap canvas background/base video to select base video (or clear if already selected)
                    .pointerInput(baseVideoLayer?.clip?.id, selectedClipId) {
                        detectTapGestures(
                            onTap = {
                                val base = baseVideoLayer
                                if (base != null) {
                                    if (selectedClipId == base.clip.id) {
                                        latestOnSelectClip(null, null)
                                    } else {
                                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                                        latestOnSelectClip(base.trackId, base.clip.id)
                                    }
                                }
                            }
                        )
                    }
                    // Multi-touch Pan + Pinch Zoom + Rotate on currently selected visual asset
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, rotation ->
                            val targetLayer = latestSelectedLayer
                            if (!latestIsVisualSelection || targetLayer == null) return@detectTransformGestures
                            beginLayerTransform(targetLayer)
                            val wPx = size.width.toFloat().coerceAtLeast(1f)
                            val hPx = size.height.toFloat().coerceAtLeast(1f)
                            val cur = latestRawTransform
                            val nextRaw = cur.copy(
                                translateX = (cur.translateX + pan.x / wPx).coerceIn(-0.95f, 0.95f),
                                translateY = (cur.translateY + pan.y / hPx).coerceIn(-0.95f, 0.95f),
                                scaleX = (cur.scaleX * zoom).coerceIn(0.25f, 3.0f),
                                scaleY = (cur.scaleY * zoom).coerceIn(0.25f, 3.0f),
                                rotationDegrees = (cur.rotationDegrees + rotation) % 360f
                            )
                            applyGestureTransform(nextRaw, saveNow = false)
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
                val baseKeyframedBlur = (baseVideoLayer?.let { MotionCurveEvaluator.evaluateBlurAt(it.clip, baseLocalUs) } ?: 0f) + baseTransition.blurDp
                val baseColorGrade = if (colorCompareBefore) null else baseVideoLayer?.clip?.colorGrade
                val baseVisualLook = remember(baseVideoLayer?.clip?.effects, baseColorGrade, (baseKeyframedBlur * 4f).roundToInt()) {
                    buildCanvasVisualLook(
                        effects = baseVideoLayer?.clip?.effects.orEmpty(),
                        colorGrade = baseColorGrade,
                        extraBlurRadius = baseKeyframedBlur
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
                        .graphicsLayer {
                            transformOrigin = TransformOrigin(baseTransform.anchorX, baseTransform.anchorY)
                            translationX = (baseTransform.translateX + baseTransition.translateXFraction) * canvasWidthPx
                            translationY = (baseTransform.translateY + baseTransition.translateYFraction) * canvasHeightPx
                            scaleX = baseTransform.scaleX * baseTransition.scaleX * if (baseTransform.flipHorizontal) -1f else 1f
                            scaleY = baseTransform.scaleY * baseTransition.scaleY * if (baseTransform.flipVertical) -1f else 1f
                            rotationZ = baseTransform.rotationDegrees + baseTransition.rotationDegrees
                            alpha = (baseTransform.opacity * baseTransition.alpha).coerceIn(0f, 1f)
                        }
                        .then(
                            if (baseIsImage && baseClip?.imageMaskShape != null &&
                                baseClip.imageMaskShape != com.kimo.core.model.ImageMaskShape.NONE
                            ) {
                                Modifier.clip(baseImageShape)
                            } else Modifier
                        )
                        .then(
                            if (baseIsImage && baseClip?.backgroundColorHex != null) {
                                Modifier.background(Color(baseClip.backgroundColorHex))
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
                                runCatching {
                                    val retriever = android.media.MediaMetadataRetriever()
                                    try {
                                        val localFile = baseAsset.localPath?.let(::File)?.takeIf { it.exists() && it.length() > 0L }
                                        if (localFile != null) {
                                            retriever.setDataSource(localFile.absolutePath)
                                        } else {
                                            retriever.setDataSource(context, Uri.parse(baseAsset.uri))
                                        }
                                        val frameUs = (baseVideoLayer.clip.sourceStartUs).coerceAtLeast(0L)
                                        retriever.getFrameAtTime(frameUs, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                                            ?: retriever.getFrameAtTime(0L)
                                    } finally {
                                        runCatching { retriever.release() }
                                    }
                                }.getOrNull()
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
                    DisposableEffect(player, baseAsset?.id) {
                        val listener = object : Player.Listener {
                            override fun onRenderedFirstFrame() {
                                hasRenderedVideoFrame = true
                            }
                            override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                                if (videoSize.width > 0 && videoSize.height > 0 && player?.playbackState == Player.STATE_READY) {
                                    hasRenderedVideoFrame = true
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
                                ?: Uri.parse(baseAsset.uri)
                        } else {
                            // For VIDEO assets, NEVER pass .mp4 directly to Coil AsyncImage (Coil cannot decode mp4 -> black screen)
                            fallbackThumb ?: liveVideoPosterBitmap
                        }
                        if (model != null) {
                            AsyncImage(
                                model = model,
                                contentDescription = baseVideoLayer.clip.label,
                                contentScale = if (baseIsImage && baseClip?.backgroundColorHex != null) ContentScale.Fit else ContentScale.Fit,
                                colorFilter = baseVisualLook.composeColorFilter,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .then(blurModifier)
                            )
                        }
                    }

                    // 1b. Hardware / Software ExoPlayer live video surface
                    if (hasPlayableComposition && player != null && !baseIsImage) {
                        val surfaceModifier = if (baseVisualLook.renderEffect != null) {
                            Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    renderEffect = baseVisualLook.renderEffect
                                }
                                .then(blurModifier)
                        } else {
                            Modifier
                                .fillMaxSize()
                                .then(blurModifier)
                        }
                        PlayerSurface(
                            player = player,
                            surfaceType = SURFACE_TYPE_TEXTURE_VIEW,
                            modifier = surfaceModifier
                        )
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
                }

                // 2. Stacked Visual Overlay / Image Layers (direct drag anywhere across full canvas + live filters)
                activeOverlayLayers.forEach { overlayLayer ->
                    val t = effectiveTransformFor(overlayLayer)
                    val isThisSelected = overlayLayer.clip.id == selectedClipId
                    val overlayLocalUs = (playheadUs - overlayLayer.clip.timelineStartUs).coerceAtLeast(0L)
                    val overlayDurUs = TimelineEngine.clipDurationUs(overlayLayer.clip)
                    val overlayTr = com.kimo.core.motion.TimelineTransitionLibrary.evaluateClipTransitions(
                        inTransition = overlayLayer.clip.inTransition,
                        outTransition = overlayLayer.clip.outTransition,
                        localUs = overlayLocalUs,
                        clipDurationUs = overlayDurUs
                    )
                    val overlayKeyframedBlur = MotionCurveEvaluator.evaluateBlurAt(overlayLayer.clip, overlayLocalUs) + overlayTr.blurDp
                    val overlayColorGrade = if (colorCompareBefore) null else overlayLayer.clip.colorGrade
                    val overlayLook = remember(overlayLayer.clip.effects, overlayColorGrade, (overlayKeyframedBlur * 4f).roundToInt()) {
                        buildCanvasVisualLook(
                            effects = overlayLayer.clip.effects,
                            colorGrade = overlayColorGrade,
                            extraBlurRadius = overlayKeyframedBlur
                        )
                    }
                    val thumbPath = thumbnailsByAssetId[overlayLayer.clip.assetId]?.firstOrNull()
                    val imageModel: Any? = overlayLayer.asset?.localPath?.let { File(it) }?.takeIf { it.exists() }
                        ?: thumbPath?.let { File(it) }?.takeIf { it.exists() }
                        ?: overlayLayer.asset?.uri?.let { Uri.parse(it) }
                    val latestOverlayLayer by rememberUpdatedState(overlayLayer)

                    val overlayMaskShape = when (overlayLayer.clip.imageMaskShape) {
                        com.kimo.core.model.ImageMaskShape.CIRCLE -> CircleShape
                        com.kimo.core.model.ImageMaskShape.ROUNDED_RECT -> RoundedCornerShape(18.dp)
                        com.kimo.core.model.ImageMaskShape.PILL -> RoundedCornerShape(50)
                        com.kimo.core.model.ImageMaskShape.NONE -> RoundedCornerShape(10.dp)
                    }

                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .fillMaxWidth(0.74f)
                            .fillMaxHeight(0.54f)
                            .graphicsLayer {
                                transformOrigin = TransformOrigin(t.anchorX, t.anchorY)
                                translationX = (t.translateX + overlayTr.translateXFraction) * canvasWidthPx
                                translationY = (t.translateY + overlayTr.translateYFraction) * canvasHeightPx
                                scaleX = t.scaleX * overlayTr.scaleX * if (t.flipHorizontal) -1f else 1f
                                scaleY = t.scaleY * overlayTr.scaleY * if (t.flipVertical) -1f else 1f
                                rotationZ = t.rotationDegrees + overlayTr.rotationDegrees
                                alpha = (t.opacity * overlayTr.alpha).coerceIn(0f, 1f)
                                if (overlayLook.renderEffect != null) {
                                    renderEffect = overlayLook.renderEffect
                                }
                            }
                            .clip(overlayMaskShape)
                            .then(
                                if (overlayLayer.clip.backgroundColorHex != null) {
                                    Modifier.background(Color(overlayLayer.clip.backgroundColorHex))
                                } else Modifier
                            )
                            .then(
                                when {
                                    overlayLayer.clip.borderWidthDp > 0.2f -> Modifier.border(
                                        width = overlayLayer.clip.borderWidthDp.dp,
                                        color = Color(overlayLayer.clip.borderColorHex),
                                        shape = overlayMaskShape
                                    )
                                    isThisSelected -> Modifier.border(
                                        width = 1.8.dp,
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                                        shape = overlayMaskShape
                                    )
                                    else -> Modifier
                                }
                            )
                            .pointerInput(overlayLayer.clip.id, selectedClipId) {
                                detectTapGestures(
                                    onTap = {
                                        val layer = latestOverlayLayer
                                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                                        if (latestSelectedLayer?.clip?.id == layer.clip.id) {
                                            latestOnSelectClip(null, null)
                                        } else {
                                            latestOnSelectClip(layer.trackId, layer.clip.id)
                                        }
                                    }
                                )
                            }
                            .pointerInput(overlayLayer.clip.id, canvasWidthPx, canvasHeightPx) {
                                detectTransformGestures { _, pan, zoom, rotation ->
                                    val layer = latestOverlayLayer
                                    if (latestSelectedLayer?.clip?.id != layer.clip.id) {
                                        latestOnSelectClip(layer.trackId, layer.clip.id)
                                    }
                                    beginLayerTransform(layer)
                                    val cur = latestRawTransform
                                    val nextRaw = cur.copy(
                                        translateX = (cur.translateX + pan.x / canvasWidthPx).coerceIn(-0.95f, 0.95f),
                                        translateY = (cur.translateY + pan.y / canvasHeightPx).coerceIn(-0.95f, 0.95f),
                                        scaleX = (cur.scaleX * zoom).coerceIn(0.25f, 3.0f),
                                        scaleY = (cur.scaleY * zoom).coerceIn(0.25f, 3.0f),
                                        rotationDegrees = (cur.rotationDegrees + rotation) % 360f
                                    )
                                    applyGestureTransform(nextRaw, saveNow = false)
                                }
                            }
                            .testTag("canvas_overlay_${overlayLayer.clip.id}")
                    ) {
                        val overlayBlurMod = if (overlayLook.renderEffect == null && overlayLook.blurDp > 0.2f) {
                            Modifier.blur(overlayLook.blurDp.dp)
                        } else Modifier
                        val isStickerOrGraphic = overlayLayer.trackType == TrackType.STICKER ||
                            overlayLayer.trackType == TrackType.GRAPHIC
                        if (imageModel != null) {
                            AsyncImage(
                                model = imageModel,
                                contentDescription = overlayLayer.clip.label,
                                contentScale = if (isStickerOrGraphic || overlayLayer.clip.backgroundColorHex != null) {
                                    ContentScale.Fit
                                } else {
                                    ContentScale.Crop
                                },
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
                            .padding(KimoSpacing.xs)
                            .size(36.dp)
                            .clip(MaterialTheme.shapes.small)
                    )
                }

                // 4. Interactive Styled Text Track Overlays (full typography, color, accent, active word, outline, shadow, motion, transitions)
                activeTextLayers.forEach { textLayer ->
                    val t = effectiveTransformFor(textLayer)
                    val isSelectedText = textLayer.clip.id == selectedClipId
                    val latestTextLayer by rememberUpdatedState(textLayer)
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

                    Surface(
                        shape = textShape,
                        color = bgColor,
                        border = if (isSelectedText) {
                            BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.72f))
                        } else {
                            null
                        },
                        modifier = Modifier
                            .align(Alignment.Center)
                            .widthIn(max = with(density) { (canvasWidthPx * 0.90f).toDp() })
                            .graphicsLayer {
                                transformOrigin = TransformOrigin(t.anchorX, t.anchorY)
                                translationX = (t.translateX + textTr.translateXFraction) * canvasWidthPx
                                translationY = (t.translateY + textTr.translateYFraction) * canvasHeightPx + motionOffsetY
                                scaleX = t.scaleX * textTr.scaleX * motionScale
                                scaleY = t.scaleY * textTr.scaleY * motionScale
                                rotationZ = t.rotationDegrees + textTr.rotationDegrees
                                alpha = (t.opacity * textTr.alpha * motionAlpha).coerceIn(0f, 1f)
                                if (textLook.renderEffect != null) {
                                    renderEffect = textLook.renderEffect
                                }
                            }
                            .pointerInput(textLayer.clip.id) {
                                detectTapGestures(
                                    onTap = {
                                        val layer = latestTextLayer
                                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                                        latestOnSelectClip(layer.trackId, layer.clip.id)
                                    }
                                )
                            }
                            .pointerInput(textLayer.clip.id, canvasWidthPx, canvasHeightPx) {
                                detectTransformGestures { _, pan, zoom, rotation ->
                                    val layer = latestTextLayer
                                    if (latestSelectedLayer?.clip?.id != layer.clip.id) {
                                        latestOnSelectClip(layer.trackId, layer.clip.id)
                                    }
                                    beginLayerTransform(layer)
                                    val cur = latestRawTransform
                                    val nextRaw = cur.copy(
                                        translateX = (cur.translateX + pan.x / canvasWidthPx).coerceIn(-0.95f, 0.95f),
                                        translateY = (cur.translateY + pan.y / canvasHeightPx).coerceIn(-0.95f, 0.95f),
                                        scaleX = (cur.scaleX * zoom).coerceIn(0.25f, 3.0f),
                                        scaleY = (cur.scaleY * zoom).coerceIn(0.25f, 3.0f),
                                        rotationDegrees = (cur.rotationDegrees + rotation) % 360f
                                    )
                                    applyGestureTransform(nextRaw, saveNow = false)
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
                            val baseTypography = MaterialTheme.typography.titleMedium.copy(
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
                            .graphicsLayer {
                                translationY = frame.translateYFraction * canvasHeightPx
                            }
                            .testTag("studio_live_subtitle_overlay")
                    )
                }

                // 6. Interactive Selection Bounding Box (only for secondary layers or active transform, never resting outline on base video)
                if (isVisualSelection &&
                    (selectedLayer.trackType != TrackType.VIDEO || isTransforming)
                ) {
                    val activeT = effectiveTransformFor(selectedLayer)
                    val baseFractionW = when (selectedLayer.trackType) {
                        TrackType.VIDEO -> 0.82f
                        TrackType.OVERLAY, TrackType.IMAGE, TrackType.GRAPHIC -> 0.68f
                        TrackType.STICKER -> 0.42f
                        TrackType.TEXT -> 0.62f
                        else -> 0.68f
                    }
                    val baseFractionH = when (selectedLayer.trackType) {
                        TrackType.VIDEO -> 0.78f
                        TrackType.OVERLAY, TrackType.IMAGE, TrackType.GRAPHIC -> 0.50f
                        TrackType.STICKER -> 0.36f
                        TrackType.TEXT -> 0.24f
                        else -> 0.45f
                    }
                    val maxBoxW = (canvasWidthPx * 0.94f).coerceAtLeast(24f)
                    val minBoxW = with(density) { 72.dp.toPx() }.coerceAtMost(maxBoxW)
                    val boxW = (canvasWidthPx * baseFractionW * activeT.scaleX).coerceIn(minBoxW, maxBoxW)

                    val maxBoxH = (canvasHeightPx * 0.92f).coerceAtLeast(24f)
                    val minBoxH = with(density) { 48.dp.toPx() }.coerceAtMost(maxBoxH)
                    val boxH = (canvasHeightPx * baseFractionH * activeT.scaleY).coerceIn(minBoxH, maxBoxH)
                    val offsetX = (activeT.translateX * canvasWidthPx).roundToInt()
                    val offsetY = (activeT.translateY * canvasHeightPx).roundToInt()

                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .offset { IntOffset(offsetX, offsetY) }
                            .size(
                                width = with(density) { boxW.toDp() },
                                height = with(density) { boxH.toDp() }
                            )
                            .border(
                                width = 1.6.dp,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.92f),
                                shape = RoundedCornerShape(10.dp)
                            )
                            .testTag("canvas_selection_box")
                    ) {
                        // 4 Single-Finger Corner Expand / Shrink Resize Handles
                        CanvasResizeHandle(
                            alignment = Alignment.TopStart,
                            dirX = -1f,
                            dirY = -1f,
                            testTag = "canvas_resize_top_left",
                            onResizeStart = {
                                beginLayerTransform(selectedLayer)
                                KimoHaptics.performDragStart(view, hapticsEnabled)
                            },
                            onResizeDelta = { deltaScale ->
                                val cur = latestRawTransform
                                val nextScale = (cur.scaleX + deltaScale).coerceIn(0.25f, 3.0f)
                                applyGestureTransform(cur.copy(scaleX = nextScale, scaleY = nextScale), saveNow = false)
                            },
                            onResizeEnd = {
                                latestOnUpdateTransform(latestLiveTransform, true)
                                isTransforming = false
                                snapshotPushed = false
                            }
                        )
                        CanvasResizeHandle(
                            alignment = Alignment.TopEnd,
                            dirX = 1f,
                            dirY = -1f,
                            testTag = "canvas_resize_top_right",
                            onResizeStart = {
                                beginLayerTransform(selectedLayer)
                                KimoHaptics.performDragStart(view, hapticsEnabled)
                            },
                            onResizeDelta = { deltaScale ->
                                val cur = latestRawTransform
                                val nextScale = (cur.scaleX + deltaScale).coerceIn(0.25f, 3.0f)
                                applyGestureTransform(cur.copy(scaleX = nextScale, scaleY = nextScale), saveNow = false)
                            },
                            onResizeEnd = {
                                latestOnUpdateTransform(latestLiveTransform, true)
                                isTransforming = false
                                snapshotPushed = false
                            }
                        )
                        CanvasResizeHandle(
                            alignment = Alignment.BottomStart,
                            dirX = -1f,
                            dirY = 1f,
                            testTag = "canvas_resize_bottom_left",
                            onResizeStart = {
                                beginLayerTransform(selectedLayer)
                                KimoHaptics.performDragStart(view, hapticsEnabled)
                            },
                            onResizeDelta = { deltaScale ->
                                val cur = latestRawTransform
                                val nextScale = (cur.scaleX + deltaScale).coerceIn(0.25f, 3.0f)
                                applyGestureTransform(cur.copy(scaleX = nextScale, scaleY = nextScale), saveNow = false)
                            },
                            onResizeEnd = {
                                latestOnUpdateTransform(latestLiveTransform, true)
                                isTransforming = false
                                snapshotPushed = false
                            }
                        )
                        CanvasResizeHandle(
                            alignment = Alignment.BottomEnd,
                            dirX = 1f,
                            dirY = 1f,
                            testTag = "canvas_resize_bottom_right",
                            onResizeStart = {
                                beginLayerTransform(selectedLayer)
                                KimoHaptics.performDragStart(view, hapticsEnabled)
                            },
                            onResizeDelta = { deltaScale ->
                                val cur = latestRawTransform
                                val nextScale = (cur.scaleX + deltaScale).coerceIn(0.25f, 3.0f)
                                applyGestureTransform(cur.copy(scaleX = nextScale, scaleY = nextScale), saveNow = false)
                            },
                            onResizeEnd = {
                                latestOnUpdateTransform(latestLiveTransform, true)
                                isTransforming = false
                                snapshotPushed = false
                            }
                        )
                    }
                }

                // Selected-asset quick options bar is rendered directly above the timeline (never obstructing the video canvas)

                // 7. Center Snapping Guide Crosshairs during direct canvas drag
                if (showHorizontalGuide) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .width(1.2.dp)
                            .fillMaxHeight()
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.85f))
                    )
                }
                if (showVerticalGuide) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .height(1.2.dp)
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.85f))
                    )
                }
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.CanvasResizeHandle(
    alignment: Alignment,
    dirX: Float,
    dirY: Float,
    testTag: String,
    onResizeStart: () -> Unit,
    onResizeDelta: (Float) -> Unit,
    onResizeEnd: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .align(alignment)
            .size(48.dp)
            .pointerInput(dirX, dirY) {
                detectDragGestures(
                    onDragStart = { onResizeStart() },
                    onDragEnd = { onResizeEnd() },
                    onDragCancel = { onResizeEnd() },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        val outwardPx = (dragAmount.x * dirX + dragAmount.y * dirY) * 0.5f
                        onResizeDelta(outwardPx / 180f)
                    }
                )
            }
            .testTag(testTag)
    ) {
        Box(
            modifier = Modifier
                .size(12.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary)
                .border(1.5.dp, KimoDesign.colors.mediaStageBackground, CircleShape)
        )
    }
}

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
    extraBlurRadius: Float
): CanvasVisualLook {
    val cached = com.kimo.core.rendering.HardwarePreviewBuffer.getOrBuildVisualLook(
        effects = effects,
        colorGrade = colorGrade,
        extraBlurRadius = extraBlurRadius
    )
    return CanvasVisualLook(
        composeColorFilter = cached.composeColorFilter,
        renderEffect = cached.renderEffect,
        blurDp = cached.blurDp,
        vignetteAlpha = cached.vignetteAlpha,
        fallbackOverlayColor = cached.fallbackOverlayColor
    )
}

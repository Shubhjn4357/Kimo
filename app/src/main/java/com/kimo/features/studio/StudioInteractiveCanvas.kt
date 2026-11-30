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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.RotateRight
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

                // 1. Base Video / Primary Media Layer with LIVE 60fps graphicsLayer transform + stacked visual filters
                val baseTransform = baseVideoLayer?.let { effectiveTransformFor(it) } ?: TransformSpec()
                val baseLocalUs = baseVideoLayer?.let { (playheadUs - it.clip.timelineStartUs).coerceAtLeast(0L) } ?: 0L
                val baseKeyframedBlur = baseVideoLayer?.let { MotionCurveEvaluator.evaluateBlurAt(it.clip, baseLocalUs) } ?: 0f
                val baseColorGrade = if (colorCompareBefore) null else baseVideoLayer?.clip?.colorGrade
                val baseVisualLook = remember(baseVideoLayer?.clip?.effects, baseColorGrade, baseKeyframedBlur) {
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
                            translationX = baseTransform.translateX * canvasWidthPx
                            translationY = baseTransform.translateY * canvasHeightPx
                            scaleX = baseTransform.scaleX * if (baseTransform.flipHorizontal) -1f else 1f
                            scaleY = baseTransform.scaleY * if (baseTransform.flipVertical) -1f else 1f
                            rotationZ = baseTransform.rotationDegrees
                            alpha = baseTransform.opacity.coerceIn(0f, 1f)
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

                    // Color Grading Vignette radial shading overlay
                    if (baseVisualLook.vignetteAlpha > 0.01f) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    androidx.compose.ui.graphics.Brush.radialGradient(
                                        0.45f to Color.Transparent,
                                        1.0f to Color.Black.copy(alpha = (baseVisualLook.vignetteAlpha * 0.72f).coerceIn(0f, 0.72f))
                                    )
                                )
                        )
                    }
                }

                // 2. Stacked Visual Overlay / Image Layers (direct drag anywhere across full canvas + live filters)
                activeOverlayLayers.forEach { overlayLayer ->
                    val t = effectiveTransformFor(overlayLayer)
                    val isThisSelected = overlayLayer.clip.id == selectedClipId
                    val overlayLocalUs = (playheadUs - overlayLayer.clip.timelineStartUs).coerceAtLeast(0L)
                    val overlayKeyframedBlur = MotionCurveEvaluator.evaluateBlurAt(overlayLayer.clip, overlayLocalUs)
                    val overlayColorGrade = if (colorCompareBefore) null else overlayLayer.clip.colorGrade
                    val overlayLook = remember(overlayLayer.clip.effects, overlayColorGrade, overlayKeyframedBlur) {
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
                                translationX = t.translateX * canvasWidthPx
                                translationY = t.translateY * canvasHeightPx
                                scaleX = t.scaleX * if (t.flipHorizontal) -1f else 1f
                                scaleY = t.scaleY * if (t.flipVertical) -1f else 1f
                                rotationZ = t.rotationDegrees
                                alpha = t.opacity.coerceIn(0f, 1f)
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

                // 4. Interactive Text Track Overlays (instant drag across 100% of canvas, pinch zoom, rotate)
                activeTextLayers.forEach { textLayer ->
                    val t = effectiveTransformFor(textLayer)
                    val isSelectedText = textLayer.clip.id == selectedClipId
                    val latestTextLayer by rememberUpdatedState(textLayer)
                    val textLook = remember(textLayer.clip.effects) {
                        buildCanvasVisualLook(effects = textLayer.clip.effects, extraBlurRadius = 0f)
                    }
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = KimoDesign.colors.mediaStageBackground.copy(alpha = 0.72f),
                        border = if (isSelectedText) {
                            BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.88f))
                        } else {
                            null
                        },
                        modifier = Modifier
                            .align(Alignment.Center)
                            .graphicsLayer {
                                transformOrigin = TransformOrigin(t.anchorX, t.anchorY)
                                translationX = t.translateX * canvasWidthPx
                                translationY = t.translateY * canvasHeightPx
                                scaleX = t.scaleX
                                scaleY = t.scaleY
                                rotationZ = t.rotationDegrees
                                alpha = t.opacity.coerceIn(0f, 1f)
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
                        Text(
                            text = textLayer.clip.label,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = KimoDesign.colors.mediaStageOnSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }

                // 5. Interactive Live Styled Subtitle Overlay (matches classic presets & MP4 export cleanly)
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
                    val placementAlign = when (SubtitleStyleEngine.resolvePlacement(style.verticalPosition)) {
                        SubtitleVerticalPlacement.TOP -> Alignment.TopCenter
                        SubtitleVerticalPlacement.MIDDLE -> Alignment.Center
                        SubtitleVerticalPlacement.BOTTOM -> Alignment.BottomCenter
                    }

                    KimoAnimatedSubtitleOverlay(
                        frame = frame,
                        style = style,
                        fontScaleFactor = 0.86f,
                        onClick = {
                            if (subtitleTrack != null && matchingSubClip != null) {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                onSelectClip(subtitleTrack.id, matchingSubClip.id)
                            }
                        },
                        modifier = Modifier
                            .align(placementAlign)
                            .padding(horizontal = KimoSpacing.md, vertical = KimoSpacing.md)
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
    val enabled = effects.filter { it.enabled }
    val hasGrade = colorGrade?.enabled == true
    if (enabled.isEmpty() && !hasGrade && extraBlurRadius <= 0.1f) return CanvasVisualLook()

    val combined = AndroidColorMatrix()
    var hasColorMatrix = false
    var totalBlurDp = extraBlurRadius.coerceIn(0f, 10f)
    val vignetteAlpha = if (hasGrade) colorGrade.vignette.coerceIn(0f, 1f) else 0f
    var fallbackTint: Color? = null

    enabled.forEach { spec ->
        val intensity = spec.intensity.coerceIn(0.05f, 1f)
        when (spec.effectType) {
            "mono_noir" -> {
                val sat = AndroidColorMatrix().apply { setSaturation((1f - intensity).coerceIn(0f, 1f)) }
                val c = 1f + 0.18f * intensity
                val o = -14f * intensity
                val contrast = AndroidColorMatrix(
                    floatArrayOf(
                        c, 0f, 0f, 0f, o,
                        0f, c, 0f, 0f, o,
                        0f, 0f, c, 0f, o,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                combined.postConcat(sat)
                combined.postConcat(contrast)
                hasColorMatrix = true
                fallbackTint = Color(0xFF1E222A).copy(alpha = 0.28f * intensity)
            }
            "vivid_pop" -> {
                val sat = AndroidColorMatrix().apply { setSaturation(1f + 0.75f * intensity) }
                val c = 1f + 0.12f * intensity
                val o = -10f * intensity
                val contrast = AndroidColorMatrix(
                    floatArrayOf(
                        c, 0f, 0f, 0f, o,
                        0f, c, 0f, 0f, o,
                        0f, 0f, c, 0f, o,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                combined.postConcat(sat)
                combined.postConcat(contrast)
                hasColorMatrix = true
                fallbackTint = Color(0xFFE040FB).copy(alpha = 0.10f * intensity)
            }
            "cinema_contrast" -> {
                val c = 1f + 0.30f * intensity
                val o = -22f * intensity
                val mat = AndroidColorMatrix(
                    floatArrayOf(
                        c, 0f, 0f, 0f, o,
                        0f, c, 0f, 0f, o,
                        0f, 0f, c * 1.04f, 0f, o,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                combined.postConcat(mat)
                hasColorMatrix = true
                fallbackTint = Color(0xFF1A237E).copy(alpha = 0.15f * intensity)
            }
            "warm_bloom" -> {
                val mat = AndroidColorMatrix(
                    floatArrayOf(
                        1f + 0.20f * intensity, 0f, 0f, 0f, 16f * intensity,
                        0f, 1f + 0.06f * intensity, 0f, 0f, 6f * intensity,
                        0f, 0f, 1f - 0.16f * intensity, 0f, -12f * intensity,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                combined.postConcat(mat)
                hasColorMatrix = true
                fallbackTint = Color(0xFFFFA726).copy(alpha = 0.16f * intensity)
            }
            "cool_studio" -> {
                val mat = AndroidColorMatrix(
                    floatArrayOf(
                        1f - 0.16f * intensity, 0f, 0f, 0f, -10f * intensity,
                        0f, 1f + 0.05f * intensity, 0f, 0f, 5f * intensity,
                        0f, 0f, 1f + 0.24f * intensity, 0f, 18f * intensity,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                combined.postConcat(mat)
                hasColorMatrix = true
                fallbackTint = Color(0xFF42A5F5).copy(alpha = 0.18f * intensity)
            }
            "soft_blur" -> {
                totalBlurDp = (totalBlurDp + (1.5f + 5.5f * intensity)).coerceAtMost(12f)
            }
        }
    }

    if (hasGrade) {
        val gradeArray = com.kimo.core.color.ColorGradingEngine.computeColorMatrixArray(colorGrade)
        combined.postConcat(AndroidColorMatrix(gradeArray))
        hasColorMatrix = true
    }

    val composeFilter = if (hasColorMatrix) {
        ColorFilter.colorMatrix(ColorMatrix(combined.array.copyOf()))
    } else null

    val renderEffect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        var nativeEffect: AndroidRenderEffect? = null
        if (hasColorMatrix) {
            nativeEffect = AndroidRenderEffect.createColorFilterEffect(
                ColorMatrixColorFilter(combined)
            )
        }
        if (totalBlurDp > 0.2f) {
            val radiusPx = (totalBlurDp * 2.5f).coerceIn(1f, 28f)
            nativeEffect = if (nativeEffect != null) {
                AndroidRenderEffect.createBlurEffect(radiusPx, radiusPx, nativeEffect, Shader.TileMode.CLAMP)
            } else {
                AndroidRenderEffect.createBlurEffect(radiusPx, radiusPx, Shader.TileMode.CLAMP)
            }
        }
        nativeEffect?.asComposeRenderEffect()
    } else null

    return CanvasVisualLook(
        composeColorFilter = composeFilter,
        renderEffect = renderEffect,
        blurDp = totalBlurDp,
        vignetteAlpha = vignetteAlpha,
        fallbackOverlayColor = fallbackTint
    )
}

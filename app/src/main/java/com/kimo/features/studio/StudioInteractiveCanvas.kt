package com.kimo.features.studio

import android.net.Uri
import androidx.annotation.OptIn
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Shadow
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
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoPalette
import com.kimo.design.tokens.KimoSpacing
import java.io.File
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
            .filter { (it.type == TrackType.OVERLAY || it.type == TrackType.IMAGE) && it.visible }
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

    val isVisualSelection = selectedLayer != null && selectedLayer.trackType in setOf(
        TrackType.VIDEO,
        TrackType.IMAGE,
        TrackType.OVERLAY,
        TrackType.TEXT
    )

    // Smooth 60fps local transform override during active drag / pinch / corner resize
    var liveTransform by remember(selectedClipId) {
        mutableStateOf(selectedLayer?.clip?.transform ?: TransformSpec())
    }
    var isTransforming by remember(selectedClipId) { mutableStateOf(false) }

    LaunchedEffect(selectedLayer?.clip?.transform, isTransforming) {
        if (!isTransforming && selectedLayer != null) {
            liveTransform = selectedLayer.clip.transform
        }
    }

    val latestSelectedLayer by rememberUpdatedState(selectedLayer)
    val latestLiveTransform by rememberUpdatedState(liveTransform)
    var showHorizontalGuide by remember { mutableStateOf(false) }
    var showVerticalGuide by remember { mutableStateOf(false) }
    var snapshotPushed by remember { mutableStateOf(false) }

    fun effectiveTransformFor(layer: CanvasLayerClip): TransformSpec {
        if (layer.clip.id == selectedClipId && isTransforming) {
            return liveTransform
        }
        val localUs = (playheadUs - layer.clip.timelineStartUs).coerceAtLeast(0L)
        return MotionCurveEvaluator.evaluateTransformAt(layer.clip, localUs)
    }

    fun applyGestureTransform(nextRaw: TransformSpec, saveNow: Boolean) {
        val snapResult = TimelineEngine.snapTransformToCanvasGuides(nextRaw)
        if ((snapResult.snappedHorizontalCenter && !showHorizontalGuide) ||
            (snapResult.snappedVerticalCenter && !showVerticalGuide)
        ) {
            KimoHaptics.performSnapTick(view, hapticsEnabled)
        }
        showHorizontalGuide = snapResult.snappedHorizontalCenter
        showVerticalGuide = snapResult.snappedVerticalCenter
        liveTransform = snapResult.transform
        onUpdateTransform(snapResult.transform, saveNow)
    }

    BoxWithConstraints(
        modifier = modifier.fillMaxWidth(),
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
            shape = RoundedCornerShape(24.dp),
            color = KimoPalette.StudioVoid,
            border = BorderStroke(
                width = 1.dp,
                color = if (isVisualSelection) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.58f)
                } else {
                    MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)
                }
            ),
            modifier = Modifier
                .width(animatedCanvasW)
                .height(animatedCanvasH)
                .clip(RoundedCornerShape(24.dp))
                .testTag("studio_interactive_canvas")
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    // Track pointer release to end active transform cleanly & persist
                    .pointerInput(selectedClipId) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                if (event.changes.all { !it.pressed } && (isTransforming || snapshotPushed)) {
                                    if (isTransforming) {
                                        onUpdateTransform(latestLiveTransform, true)
                                    }
                                    isTransforming = false
                                    snapshotPushed = false
                                    showHorizontalGuide = false
                                    showVerticalGuide = false
                                }
                            }
                        }
                    }
                    // Tap canvas background/base video to select base video (or clear if already selected & outside)
                    .pointerInput(baseVideoLayer?.clip?.id, selectedClipId) {
                        detectTapGestures(
                            onTap = {
                                val base = baseVideoLayer
                                if (base != null) {
                                    if (selectedClipId == base.clip.id) {
                                        // Keep selected or allow tapping outside controls; tap selects base if none selected
                                        onSelectClip(null, null)
                                    } else {
                                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                                        onSelectClip(base.trackId, base.clip.id)
                                    }
                                }
                            }
                        )
                    }
                    // Multi-touch Pan + Pinch Zoom + Rotate on currently selected visual asset
                    .pointerInput(selectedClipId, isVisualSelection) {
                        if (!isVisualSelection) return@pointerInput
                        detectTransformGestures { _, pan, zoom, rotation ->
                            if (latestSelectedLayer == null) return@detectTransformGestures
                            if (!snapshotPushed) {
                                onBeginTransformEdit()
                                snapshotPushed = true
                            }
                            isTransforming = true
                            val wPx = size.width.toFloat().coerceAtLeast(1f)
                            val hPx = size.height.toFloat().coerceAtLeast(1f)
                            val cur = latestLiveTransform
                            val raw = cur.copy(
                                translateX = (cur.translateX + pan.x / wPx).coerceIn(-0.95f, 0.95f),
                                translateY = (cur.translateY + pan.y / hPx).coerceIn(-0.95f, 0.95f),
                                scaleX = (cur.scaleX * zoom).coerceIn(0.25f, 3.0f),
                                scaleY = (cur.scaleY * zoom).coerceIn(0.25f, 3.0f),
                                rotationDegrees = (cur.rotationDegrees + rotation) % 360f
                            )
                            applyGestureTransform(raw, saveNow = false)
                        }
                    }
            ) {
                val canvasWidthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                val canvasHeightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)

                // 1. Base Video / Primary Media Layer with LIVE 60fps graphicsLayer transform
                val baseTransform = baseVideoLayer?.let { effectiveTransformFor(it) } ?: TransformSpec()
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            translationX = baseTransform.translateX * canvasWidthPx
                            translationY = baseTransform.translateY * canvasHeightPx
                            scaleX = baseTransform.scaleX * if (baseTransform.flipHorizontal) -1f else 1f
                            scaleY = baseTransform.scaleY * if (baseTransform.flipVertical) -1f else 1f
                            rotationZ = baseTransform.rotationDegrees
                            alpha = baseTransform.opacity.coerceIn(0.05f, 1f)
                        }
                ) {
                    val baseIsImage = baseVideoLayer?.asset?.mediaType == MediaType.IMAGE
                    val activeBaseEffect = baseVideoLayer?.clip?.effects?.lastOrNull { it.enabled }
                    val baseColorFilter = remember(activeBaseEffect?.effectType, activeBaseEffect?.intensity) {
                        val intensity = (activeBaseEffect?.intensity ?: 0.6f).coerceIn(0.1f, 1f)
                        when (activeBaseEffect?.effectType) {
                            "mono_noir" -> ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(1f - intensity) })
                            "vivid_pop" -> ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(1f + 0.7f * intensity) })
                            "cinema_contrast" -> {
                                val c = 1f + 0.28f * intensity
                                val o = -22f * intensity
                                ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(c, 0f, 0f, 0f, o, 0f, c, 0f, 0f, o, 0f, 0f, c, 0f, o, 0f, 0f, 0f, 1f, 0f)))
                            }
                            "warm_bloom" -> ColorFilter.colorMatrix(
                                ColorMatrix(
                                    floatArrayOf(
                                        1f + 0.16f * intensity, 0f, 0f, 0f, 14f * intensity,
                                        0f, 1f + 0.04f * intensity, 0f, 0f, 4f * intensity,
                                        0f, 0f, 1f - 0.14f * intensity, 0f, -10f * intensity,
                                        0f, 0f, 0f, 1f, 0f
                                    )
                                )
                            )
                            "cool_studio" -> ColorFilter.colorMatrix(
                                ColorMatrix(
                                    floatArrayOf(
                                        1f - 0.14f * intensity, 0f, 0f, 0f, -8f * intensity,
                                        0f, 1f + 0.03f * intensity, 0f, 0f, 4f * intensity,
                                        0f, 0f, 1f + 0.20f * intensity, 0f, 16f * intensity,
                                        0f, 0f, 0f, 1f, 0f
                                    )
                                )
                            )
                            else -> null
                        }
                    }
                    val baseBlurModifier = if (activeBaseEffect?.effectType == "soft_blur") {
                        Modifier.blur((activeBaseEffect.intensity * 4f).coerceIn(1f, 5f).dp)
                    } else Modifier

                    if (hasPlayableComposition && player != null && !baseIsImage) {
                        PlayerSurface(
                            player = player,
                            modifier = Modifier
                                .fillMaxSize()
                                .then(baseBlurModifier)
                        )
                    } else if (baseVideoLayer != null) {
                        // Direct high-res local image or fallback thumbnail with live 60fps graphicsLayer motion
                        val localImgFile = baseVideoLayer.asset?.localPath
                            ?.let { File(it) }
                            ?.takeIf { it.exists() && it.length() > 0L }
                        val fallbackThumb = thumbnailsByAssetId[baseVideoLayer.clip.assetId]
                            ?.firstOrNull()
                            ?.let { File(it) }
                            ?.takeIf { it.exists() && it.length() > 0L }
                        val model: Any? = localImgFile
                            ?: fallbackThumb
                            ?: baseVideoLayer.asset?.uri?.let { Uri.parse(it) }
                        if (model != null) {
                            AsyncImage(
                                model = model,
                                contentDescription = baseVideoLayer.clip.label,
                                contentScale = ContentScale.Crop,
                                colorFilter = baseColorFilter,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .then(baseBlurModifier)
                            )
                        }
                    }

                    // Live translucent color tint preview for video playback & effects
                    val effectOverlayColor = when (activeBaseEffect?.effectType) {
                        "warm_bloom" -> Color(0xFFFFA726).copy(alpha = 0.14f * activeBaseEffect.intensity)
                        "cool_studio" -> Color(0xFF42A5F5).copy(alpha = 0.16f * activeBaseEffect.intensity)
                        "cinema_contrast" -> Color(0xFF1A237E).copy(alpha = 0.12f * activeBaseEffect.intensity)
                        "vivid_pop" -> Color(0xFFE040FB).copy(alpha = 0.08f * activeBaseEffect.intensity)
                        else -> null
                    }
                    if (effectOverlayColor != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(effectOverlayColor)
                        )
                    }
                }

                // 2. Stacked Visual Overlay / Image Layers (directly tappable & transformable!)
                activeOverlayLayers.forEach { overlayLayer ->
                    val t = effectiveTransformFor(overlayLayer)
                    val isThisSelected = overlayLayer.clip.id == selectedClipId
                    val thumbPath = thumbnailsByAssetId[overlayLayer.clip.assetId]?.firstOrNull()
                    val imageModel: Any? = overlayLayer.asset?.localPath?.let { File(it) }?.takeIf { it.exists() }
                        ?: thumbPath?.let { File(it) }?.takeIf { it.exists() }
                        ?: overlayLayer.asset?.uri?.let { Uri.parse(it) }

                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .fillMaxWidth(0.74f)
                            .fillMaxHeight(0.54f)
                            .graphicsLayer {
                                translationX = t.translateX * canvasWidthPx
                                translationY = t.translateY * canvasHeightPx
                                scaleX = t.scaleX * if (t.flipHorizontal) -1f else 1f
                                scaleY = t.scaleY * if (t.flipVertical) -1f else 1f
                                rotationZ = t.rotationDegrees
                                alpha = t.opacity.coerceIn(0.05f, 1f)
                            }
                            .clip(RoundedCornerShape(10.dp))
                            .border(
                                width = if (isThisSelected) 2.dp else 0.8.dp,
                                color = if (isThisSelected) KimoPalette.IceCyan else Color.White.copy(alpha = 0.25f),
                                shape = RoundedCornerShape(10.dp)
                            )
                            .then(
                                if (!isThisSelected) {
                                    Modifier.clickable {
                                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                                        onSelectClip(overlayLayer.trackId, overlayLayer.clip.id)
                                    }
                                } else Modifier
                            )
                            .testTag("canvas_overlay_${overlayLayer.clip.id}")
                    ) {
                        if (imageModel != null) {
                            AsyncImage(
                                model = imageModel,
                                contentDescription = overlayLayer.clip.label,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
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
                                    color = KimoPalette.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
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

                // 4. Interactive Text Track Overlays (tap to select, drag/zoom/expand/shrink/delete)
                activeTextLayers.forEach { textLayer ->
                    val t = effectiveTransformFor(textLayer)
                    val isSelectedText = textLayer.clip.id == selectedClipId
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = KimoPalette.StudioVoid.copy(alpha = 0.72f),
                        border = if (isSelectedText) {
                            BorderStroke(1.8.dp, KimoPalette.IceCyan)
                        } else {
                            BorderStroke(0.8.dp, Color.White.copy(alpha = 0.22f))
                        },
                        modifier = Modifier
                            .align(Alignment.Center)
                            .graphicsLayer {
                                translationX = t.translateX * canvasWidthPx
                                translationY = t.translateY * canvasHeightPx
                                scaleX = t.scaleX
                                scaleY = t.scaleY
                                rotationZ = t.rotationDegrees
                                alpha = t.opacity.coerceIn(0.05f, 1f)
                            }
                            .then(
                                if (!isSelectedText) {
                                    Modifier.clickable {
                                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                                        onSelectClip(textLayer.trackId, textLayer.clip.id)
                                    }
                                } else Modifier
                            )
                            .testTag("canvas_text_${textLayer.clip.id}")
                    ) {
                        Text(
                            text = textLayer.clip.label,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = KimoPalette.TextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }

                // 5. Interactive Live Styled Subtitle Overlay (tap to select Subtitle track)
                if (activeSubtitleCue != null) {
                    val subtitleTrack = project.tracks.firstOrNull { it.type == TrackType.SUBTITLE }
                    val matchingSubClip = subtitleTrack?.clips?.firstOrNull {
                        playheadUs in it.timelineStartUs..(it.timelineStartUs + TimelineEngine.clipDurationUs(it))
                    } ?: subtitleTrack?.clips?.firstOrNull()
                    val isSubSelected = selectedTrackId != null && selectedTrackId == subtitleTrack?.id

                    val style = project.subtitleStyle
                    val frame = SubtitleStyleEngine.evaluateRenderFrame(
                        cue = activeSubtitleCue,
                        playheadUs = playheadUs,
                        style = style,
                        displayMode = subtitleDisplayMode
                    )
                    val fontFamily = remember(style.fontKey) {
                        SubtitleStyleEngine.resolveComposeFontFamily(style.fontKey)
                    }
                    val accentColor = Color(style.accentColorHex)
                    val textColor = Color(style.textColorHex)
                    val pillBg = Color(style.backgroundColorHex)
                        .copy(alpha = style.backgroundAlpha.coerceIn(0f, 1f))
                    val strokeShadow = if (style.strokeEnabled) {
                        Shadow(color = Color.Black, offset = Offset(0f, 2f), blurRadius = 6f)
                    } else null
                    val placementAlign = when (SubtitleStyleEngine.resolvePlacement(style.verticalPosition)) {
                        SubtitleVerticalPlacement.TOP -> Alignment.TopCenter
                        SubtitleVerticalPlacement.MIDDLE -> Alignment.Center
                        SubtitleVerticalPlacement.BOTTOM -> Alignment.BottomCenter
                    }
                    val annotatedPrimary = buildAnnotatedString {
                        frame.primaryWords.forEachIndexed { idx, word ->
                            if (idx > 0) append(' ')
                            val isActive = idx == frame.activeWordIndex
                            withStyle(
                                SpanStyle(
                                    color = if (isActive) accentColor else textColor,
                                    fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.SemiBold
                                )
                            ) {
                                append(word)
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = pillBg,
                        border = BorderStroke(
                            width = if (isSubSelected) 1.8.dp else 1.dp,
                            color = if (isSubSelected) KimoPalette.IceCyan else accentColor.copy(alpha = 0.55f)
                        ),
                        modifier = Modifier
                            .align(placementAlign)
                            .padding(horizontal = KimoSpacing.md, vertical = KimoSpacing.md)
                            .graphicsLayer {
                                alpha = frame.alpha
                                scaleX = frame.scale
                                scaleY = frame.scale
                                translationY = frame.translateYFraction * canvasHeightPx
                            }
                            .clickable {
                                if (subtitleTrack != null && matchingSubClip != null) {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    onSelectClip(subtitleTrack.id, matchingSubClip.id)
                                }
                            }
                            .testTag("studio_live_subtitle_overlay")
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = annotatedPrimary,
                                fontFamily = fontFamily,
                                fontSize = (style.fontSizeSp * 0.85f).coerceIn(11f, 22f).sp,
                                textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.bodyMedium.copy(shadow = strokeShadow),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (!frame.secondaryLine.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = frame.secondaryLine,
                                    fontFamily = fontFamily,
                                    fontSize = (style.fontSizeSp * 0.72f).coerceIn(10f, 18f).sp,
                                    fontWeight = FontWeight.Medium,
                                    color = accentColor,
                                    textAlign = TextAlign.Center,
                                    style = MaterialTheme.typography.bodySmall.copy(shadow = strokeShadow),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // 6. Interactive Selection Bounding Box + 4 Corner Expand/Shrink Handles + Quick Delete/Rotate Pill
                if (isVisualSelection && selectedLayer != null) {
                    val activeT = effectiveTransformFor(selectedLayer)
                    val baseFractionW = when (selectedLayer.trackType) {
                        TrackType.VIDEO -> 0.82f
                        TrackType.OVERLAY, TrackType.IMAGE -> 0.68f
                        TrackType.TEXT -> 0.62f
                        else -> 0.68f
                    }
                    val baseFractionH = when (selectedLayer.trackType) {
                        TrackType.VIDEO -> 0.78f
                        TrackType.OVERLAY, TrackType.IMAGE -> 0.50f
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
                                color = KimoPalette.IceCyan.copy(alpha = 0.92f),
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
                                if (!snapshotPushed) {
                                    onBeginTransformEdit()
                                    snapshotPushed = true
                                }
                                isTransforming = true
                                KimoHaptics.performDragStart(view, hapticsEnabled)
                            },
                            onResizeDelta = { deltaScale ->
                                val cur = latestLiveTransform
                                val nextScale = (cur.scaleX + deltaScale).coerceIn(0.25f, 3.0f)
                                applyGestureTransform(cur.copy(scaleX = nextScale, scaleY = nextScale), saveNow = false)
                            },
                            onResizeEnd = {
                                onUpdateTransform(latestLiveTransform, true)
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
                                if (!snapshotPushed) {
                                    onBeginTransformEdit()
                                    snapshotPushed = true
                                }
                                isTransforming = true
                                KimoHaptics.performDragStart(view, hapticsEnabled)
                            },
                            onResizeDelta = { deltaScale ->
                                val cur = latestLiveTransform
                                val nextScale = (cur.scaleX + deltaScale).coerceIn(0.25f, 3.0f)
                                applyGestureTransform(cur.copy(scaleX = nextScale, scaleY = nextScale), saveNow = false)
                            },
                            onResizeEnd = {
                                onUpdateTransform(latestLiveTransform, true)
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
                                if (!snapshotPushed) {
                                    onBeginTransformEdit()
                                    snapshotPushed = true
                                }
                                isTransforming = true
                                KimoHaptics.performDragStart(view, hapticsEnabled)
                            },
                            onResizeDelta = { deltaScale ->
                                val cur = latestLiveTransform
                                val nextScale = (cur.scaleX + deltaScale).coerceIn(0.25f, 3.0f)
                                applyGestureTransform(cur.copy(scaleX = nextScale, scaleY = nextScale), saveNow = false)
                            },
                            onResizeEnd = {
                                onUpdateTransform(latestLiveTransform, true)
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
                                if (!snapshotPushed) {
                                    onBeginTransformEdit()
                                    snapshotPushed = true
                                }
                                isTransforming = true
                                KimoHaptics.performDragStart(view, hapticsEnabled)
                            },
                            onResizeDelta = { deltaScale ->
                                val cur = latestLiveTransform
                                val nextScale = (cur.scaleX + deltaScale).coerceIn(0.25f, 3.0f)
                                applyGestureTransform(cur.copy(scaleX = nextScale, scaleY = nextScale), saveNow = false)
                            },
                            onResizeEnd = {
                                onUpdateTransform(latestLiveTransform, true)
                                isTransforming = false
                                snapshotPushed = false
                            }
                        )
                    }

                    // Compact Floating Canvas Control Pill (Asset Name + Scale% + Rotate + Fit + Delete + Done)
                    Surface(
                        shape = CircleShape,
                        color = KimoPalette.StudioVoid.copy(alpha = 0.86f),
                        border = BorderStroke(1.dp, KimoPalette.IceCyan.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 6.dp, start = 8.dp, end = 8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.OpenWith,
                                contentDescription = null,
                                tint = KimoPalette.IceCyan,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "${selectedLayer.clip.label.take(12)} • ${(activeT.scaleX * 100).roundToInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = KimoPalette.TextPrimary,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                            Surface(
                                onClick = {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    onBeginTransformEdit()
                                    val nextRot = (activeT.rotationDegrees + 15f) % 360f
                                    liveTransform = activeT.copy(rotationDegrees = nextRot)
                                    onUpdateTransform(liveTransform, true)
                                },
                                shape = CircleShape,
                                color = Color.White.copy(alpha = 0.12f),
                                modifier = Modifier.testTag("canvas_rotate_selected_asset")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.RotateRight,
                                    contentDescription = "Rotate asset",
                                    tint = KimoPalette.TextPrimary,
                                    modifier = Modifier
                                        .padding(4.dp)
                                        .size(14.dp)
                                )
                            }
                            Surface(
                                onClick = {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    onResetTransform()
                                },
                                shape = CircleShape,
                                color = Color.White.copy(alpha = 0.12f),
                                modifier = Modifier.testTag("canvas_reset_transform_badge")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CenterFocusStrong,
                                    contentDescription = "Fit asset",
                                    tint = KimoPalette.IceCyan,
                                    modifier = Modifier
                                        .padding(4.dp)
                                        .size(14.dp)
                                )
                            }
                            Surface(
                                onClick = {
                                    KimoHaptics.performPrimaryAction(view, hapticsEnabled)
                                    onDeleteAsset(selectedLayer.trackId, selectedLayer.clip.id)
                                },
                                shape = CircleShape,
                                color = KimoPalette.ErrorCoral.copy(alpha = 0.24f),
                                modifier = Modifier.testTag("canvas_delete_selected_asset")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = "Delete selected asset",
                                    tint = KimoPalette.ErrorCoral,
                                    modifier = Modifier
                                        .padding(4.dp)
                                        .size(14.dp)
                                )
                            }
                            Surface(
                                onClick = {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    onSelectClip(null, null)
                                },
                                shape = CircleShape,
                                color = Color.White.copy(alpha = 0.12f),
                                modifier = Modifier.testTag("canvas_deselect_asset")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Deselect asset",
                                    tint = KimoPalette.TextSecondary,
                                    modifier = Modifier
                                        .padding(4.dp)
                                        .size(14.dp)
                                )
                            }
                        }
                    }
                } else if (activeAsset != null) {
                    // Subtle top-start clip indicator pill when nothing is actively selected
                    Surface(
                        shape = CircleShape,
                        color = KimoPalette.StudioVoid.copy(alpha = 0.65f),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp)
                    ) {
                        Text(
                            text = "${activeAsset.displayName} • Tap to edit",
                            style = MaterialTheme.typography.labelSmall,
                            color = KimoPalette.TextSecondary,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                // 7. Center Snapping Guide Crosshairs during direct canvas drag
                if (showHorizontalGuide) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .width(1.2.dp)
                            .fillMaxHeight()
                            .background(KimoPalette.IceCyan.copy(alpha = 0.85f))
                    )
                }
                if (showVerticalGuide) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .height(1.2.dp)
                            .fillMaxWidth()
                            .background(KimoPalette.IceCyan.copy(alpha = 0.85f))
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
            .size(28.dp)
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
                .background(KimoPalette.IceCyan)
                .border(1.5.dp, KimoPalette.StudioVoid, CircleShape)
        )
    }
}

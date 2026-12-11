package com.kimo.feature.camera.presentation.components

import android.net.Uri
import androidx.annotation.OptIn
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.compose.PlayerSurface
import androidx.media3.ui.compose.SURFACE_TYPE_TEXTURE_VIEW
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.CameraIcons
import com.kimo.core.ui.icons.MediaIcons
import com.kimo.design.tokens.JetBrainsMonoFontFamily
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoPalette
import com.kimo.feature.camera.domain.model.CameraLensFacing
import com.kimo.feature.camera.domain.model.MultiPanelLayoutStyle
import com.kimo.feature.camera.domain.model.MultiPanelState
import com.kimo.feature.camera.domain.model.PanelSlotTransform
import com.kimo.feature.camera.domain.model.SavedFramePreset
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Pure geometry solver returning normalized [0..1] panel rectangles for any 2/3/4-frame layout
 * and its live draggable split ratios. Shared by BOTH live Compose rendering AND photo capture baking.
 */
fun computeMultiPanelNormalizedRects(state: MultiPanelState): List<Rect> {
    return when (state.layout) {
        MultiPanelLayoutStyle.TWO_TOP_BOTTOM -> {
            val r = state.primarySplitRatio.coerceIn(0.20f, 0.80f)
            listOf(
                Rect(0f, 0f, 1f, r),
                Rect(0f, r, 1f, 1f)
            )
        }
        MultiPanelLayoutStyle.TWO_LEFT_RIGHT -> {
            val r = state.primarySplitRatio.coerceIn(0.20f, 0.80f)
            listOf(
                Rect(0f, 0f, r, 1f),
                Rect(r, 0f, 1f, 1f)
            )
        }
        MultiPanelLayoutStyle.TWO_PIP_FLOAT -> {
            val pipW = state.pipWidthFraction.coerceIn(0.20f, 0.62f)
            val pipH = (pipW * 1.32f).coerceIn(0.20f, 0.56f)
            val left = state.pipOffsetXNorm.coerceIn(0.03f, (1f - pipW - 0.03f).coerceAtLeast(0.03f))
            val top = state.pipOffsetYNorm.coerceIn(0.06f, (1f - pipH - 0.06f).coerceAtLeast(0.06f))
            listOf(
                Rect(0f, 0f, 1f, 1f),
                Rect(left, top, left + pipW, top + pipH)
            )
        }
        MultiPanelLayoutStyle.THREE_TOP_DOWN -> {
            val (r1, r2) = state.threeWayRatios()
            listOf(
                Rect(0f, 0f, 1f, r1),
                Rect(0f, r1, 1f, r2),
                Rect(0f, r2, 1f, 1f)
            )
        }
        MultiPanelLayoutStyle.THREE_LEFT_RIGHT -> {
            val (r1, r2) = state.threeWayRatios()
            listOf(
                Rect(0f, 0f, r1, 1f),
                Rect(r1, 0f, r2, 1f),
                Rect(r2, 0f, 1f, 1f)
            )
        }
        MultiPanelLayoutStyle.THREE_HERO_TOP -> {
            val rY = state.primarySplitRatio.coerceIn(0.22f, 0.78f)
            val rX = state.secondarySplitRatio.coerceIn(0.22f, 0.78f)
            listOf(
                Rect(0f, 0f, 1f, rY),
                Rect(0f, rY, rX, 1f),
                Rect(rX, rY, 1f, 1f)
            )
        }
        MultiPanelLayoutStyle.THREE_HERO_LEFT -> {
            val rX = state.primarySplitRatio.coerceIn(0.22f, 0.78f)
            val rY = state.secondarySplitRatio.coerceIn(0.22f, 0.78f)
            listOf(
                Rect(0f, 0f, rX, 1f),
                Rect(rX, 0f, 1f, rY),
                Rect(rX, rY, 1f, 1f)
            )
        }
        MultiPanelLayoutStyle.FOUR_GRID_2X2 -> {
            val rX = state.primarySplitRatio.coerceIn(0.22f, 0.78f)
            val rY = state.secondarySplitRatio.coerceIn(0.22f, 0.78f)
            listOf(
                Rect(0f, 0f, rX, rY),
                Rect(rX, 0f, 1f, rY),
                Rect(0f, rY, rX, 1f),
                Rect(rX, rY, 1f, 1f)
            )
        }
        MultiPanelLayoutStyle.FOUR_TOP_DOWN -> {
            val (r1, r2, r3) = state.fourWayRatios()
            listOf(
                Rect(0f, 0f, 1f, r1),
                Rect(0f, r1, 1f, r2),
                Rect(0f, r2, 1f, r3),
                Rect(0f, r3, 1f, 1f)
            )
        }
        MultiPanelLayoutStyle.FOUR_LEFT_RIGHT -> {
            val (r1, r2, r3) = state.fourWayRatios()
            listOf(
                Rect(0f, 0f, r1, 1f),
                Rect(r1, 0f, r2, 1f),
                Rect(r2, 0f, r3, 1f),
                Rect(r3, 0f, 1f, 1f)
            )
        }
    }
}

/**
 * Interactive Multi-Panel Split Viewfinder Overlay supporting:
 * - 2-Frame (Top/Down, Left/Right, Float PiP), 3-Frame (3 Rows, 3 Cols, 1+2, 1|2), and 4-Frame (2×2 Grid, 4 Rows, 4 Cols)
 * - Draggable split divider handles with haptic midpoint snapping
 * - Per-panel 2-finger pinch-to-zoom, 2-finger rotation, 1-finger pan, and double-tap reset
 * - True Dual Concurrent Hardware camera feed on Slot 1 when available + zero-error live/freeze fallback on all devices
 */
@Composable
fun CameraMultiPanelOverlay(
    panelState: MultiPanelState,
    lensFacing: CameraLensFacing = CameraLensFacing.BACK,
    dualCameraSwapped: Boolean,
    canMountSecondaryHardware: Boolean = false,
    hasConcurrentDualHardware: Boolean,
    liveTileBitmapProvider: () -> ImageBitmap?,
    frozenSlotBitmaps: Map<Int, ImageBitmap>,
    hapticsEnabled: Boolean,
    onSecondaryPreviewReady: (PreviewView) -> Unit,
    onSelectSlot: (Int) -> Unit,
    onUpdateSplitRatios: (primary: Float?, secondary: Float?, tertiary: Float?) -> Unit,
    onUpdatePipTransform: (offsetXNorm: Float, offsetYNorm: Float, widthFraction: Float, rotationDeg: Float) -> Unit,
    onUpdateSlotTransform: (slotIndex: Int, scaleDelta: Float, rotationDelta: Float, panXNorm: Float, panYNorm: Float) -> Unit,
    onResetSlotTransform: (slotIndex: Int) -> Unit,
    onToggleFreezeSlot: (slotIndex: Int) -> Unit,
    onFreezeAndFlipSlot: (slotIndex: Int) -> Unit = {},
    onToggleMirrorSlot: (slotIndex: Int) -> Unit,
    onSwapDualLenses: () -> Unit,
    onPickMediaForSlot: (Int) -> Unit = {},
    onClearSlotMedia: (Int) -> Unit = {},
    onVideoSlotPositionChanged: (Int, Long) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val latestPanelState by rememberUpdatedState(panelState)
    val latestOnUpdateSplit by rememberUpdatedState(onUpdateSplitRatios)
    val latestOnUpdatePip by rememberUpdatedState(onUpdatePipTransform)
    val latestOnUpdateSlot by rememberUpdatedState(onUpdateSlotTransform)
    val latestHaptics by rememberUpdatedState(hapticsEnabled)

    val rects = remember(panelState) { computeMultiPanelNormalizedRects(panelState) }
    val isPip = panelState.layout == MultiPanelLayoutStyle.TWO_PIP_FLOAT

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .testTag("camera_multi_panel_overlay")
    ) {
        val totalW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val totalH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val gutterPx = with(density) { panelState.gutterWidthDp.dp.toPx() }
        val cornerDp = panelState.panelCornerRadiusDp.dp

        // Render each panel slot cleanly within its normalized bounds
        rects.forEachIndexed { slotIndex, normRect ->
            val isSelected = panelState.activeSlotIndex == slotIndex
            val transform = panelState.transformFor(slotIndex)
            val frozenBitmap = frozenSlotBitmaps[slotIndex]
            val slotLeftPx = (normRect.left * totalW + if (normRect.left > 0.001f && !isPip) gutterPx * 0.5f else 0f)
            val slotTopPx = (normRect.top * totalH + if (normRect.top > 0.001f && !isPip) gutterPx * 0.5f else 0f)
            val slotRightPx = (normRect.right * totalW - if (normRect.right < 0.999f && !isPip) gutterPx * 0.5f else 0f)
            val slotBottomPx = (normRect.bottom * totalH - if (normRect.bottom < 0.999f && !isPip) gutterPx * 0.5f else 0f)
            val slotWidthDp = with(density) { (slotRightPx - slotLeftPx).coerceAtLeast(24f).toDp() }
            val slotHeightDp = with(density) { (slotBottomPx - slotTopPx).coerceAtLeast(24f).toDp() }

            val customMedia = panelState.slotCustomMedia[slotIndex]
            val hasCustomVideo = customMedia != null && customMedia.isVideo && File(customMedia.localPath).exists()
            val isFloatingPipSlot = isPip && slotIndex == 1
            val isPrimaryTransparentLive = slotIndex == 0 && frozenBitmap == null && !hasCustomVideo && transform.isIdentity && !transform.mirrored

            Box(
                modifier = Modifier
                    .offset { IntOffset(slotLeftPx.roundToInt(), slotTopPx.roundToInt()) }
                    .width(slotWidthDp)
                    .height(slotHeightDp)
                    .graphicsLayer {
                        if (isFloatingPipSlot) {
                            rotationZ = panelState.pipRotationDeg
                        }
                    }
                    .clip(RoundedCornerShape(if (isFloatingPipSlot) 18.dp else cornerDp))
                    .background(if (isPrimaryTransparentLive) Color.Transparent else Color(0xFF0A0B0E))
                    .border(
                        width = if (isSelected) 1.8.dp else if (isFloatingPipSlot) 1.2.dp else 0.75.dp,
                        color = when {
                            isSelected -> KimoPalette.FocusGold
                            isFloatingPipSlot -> Color.White.copy(alpha = 0.65f)
                            else -> Color.White.copy(alpha = 0.22f)
                        },
                        shape = RoundedCornerShape(if (isFloatingPipSlot) 18.dp else cornerDp)
                    )
                    .pointerInput(slotIndex, isFloatingPipSlot, totalW, totalH) {
                        detectTapGestures(
                            onTap = {
                                KimoHaptics.performSnapTick(view, latestHaptics)
                                onSelectSlot(slotIndex)
                            },
                            onDoubleTap = {
                                KimoHaptics.performConfirm(view, latestHaptics)
                                if (latestPanelState.transformFor(slotIndex).isIdentity) {
                                    onSwapDualLenses()
                                } else {
                                    onResetSlotTransform(slotIndex)
                                }
                            }
                        )
                    }
                    .pointerInput(slotIndex, isFloatingPipSlot, totalW, totalH) {
                        detectTransformGestures { _, pan, zoom, rotation ->
                            if (isFloatingPipSlot) {
                                val st = latestPanelState
                                val nextW = (st.pipWidthFraction * zoom).coerceIn(0.20f, 0.60f)
                                val nextX = (st.pipOffsetXNorm + pan.x / totalW).coerceIn(0.02f, 0.98f - nextW)
                                val nextY = (st.pipOffsetYNorm + pan.y / totalH).coerceIn(0.05f, 0.88f - nextW)
                                val nextRot = (st.pipRotationDeg + rotation).coerceIn(-180f, 180f)
                                latestOnUpdatePip(nextX, nextY, nextW, nextRot)
                            } else {
                                val slotW = size.width.toFloat().coerceAtLeast(1f)
                                val slotH = size.height.toFloat().coerceAtLeast(1f)
                                latestOnUpdateSlot(
                                    slotIndex,
                                    zoom,
                                    rotation,
                                    pan.x / slotW,
                                    pan.y / slotH
                                )
                            }
                        }
                    }
                    .testTag(if (slotIndex == 1) "dual_camera_secondary_view" else "multi_panel_slot_$slotIndex")
            ) {
                val contentTransformModifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = transform.scale * (if (transform.mirrored) -1f else 1f)
                        scaleY = transform.scale
                        rotationZ = transform.rotationDeg
                        translationX = transform.offsetXNorm * size.width
                        translationY = transform.offsetYNorm * size.height
                    }

                when {
                    // 1. User picked a live Video for this split window — plays looping live inside the panel!
                    hasCustomVideo && customMedia != null -> {
                        MultiPanelLiveVideoSlot(
                            videoPath = customMedia.localPath,
                            slotIndex = slotIndex,
                            onPositionMs = { pos -> onVideoSlotPositionChanged(slotIndex, pos) },
                            modifier = contentTransformModifier
                        )
                    }
                    // 2. User picked a Photo or froze a still frame in this panel slot
                    frozenBitmap != null -> {
                        Image(
                            bitmap = frozenBitmap,
                            contentDescription = "Panel ${slotIndex + 1} media",
                            contentScale = ContentScale.Crop,
                            modifier = contentTransformModifier
                        )
                    }
                    // 3. Slot 1 with hardware concurrent Dual Camera stream (mount PreviewView whenever hardware supports concurrent dual so binding succeeds!)
                    slotIndex == 1 -> {
                        if (canMountSecondaryHardware || hasConcurrentDualHardware) {
                            AndroidView(
                                factory = { ctx ->
                                    PreviewView(ctx).apply {
                                        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                                        scaleType = PreviewView.ScaleType.FILL_CENTER
                                        onSecondaryPreviewReady(this)
                                    }
                                },
                                modifier = contentTransformModifier
                            )
                        } else {
                            LiveCameraPanelFeed(
                                slotIndex = slotIndex,
                                liveTileBitmapProvider = liveTileBitmapProvider,
                                hapticsEnabled = hapticsEnabled,
                                contentDescription = "Live split camera panel 2",
                                onPickMedia = { onPickMediaForSlot(slotIndex) },
                                modifier = contentTransformModifier
                            )
                        }
                    }
                    // 4. Slot 0 uses the underlying live primary PreviewView directly unless transformed/mirrored
                    slotIndex == 0 -> {
                        if (!isPrimaryTransparentLive) {
                            LiveCameraPanelFeed(
                                slotIndex = slotIndex,
                                liveTileBitmapProvider = liveTileBitmapProvider,
                                hapticsEnabled = hapticsEnabled,
                                contentDescription = "Live camera panel 1",
                                showPlaceholderIfNull = false,
                                onPickMedia = { onPickMediaForSlot(slotIndex) },
                                modifier = contentTransformModifier
                            )
                        }
                    }
                    // 5. Slots 2 & 3 (3-split & 4-split): crisp HD live camera feed + easy picker, OR full interactive media picker when blank!
                    else -> {
                        LiveCameraPanelFeed(
                            slotIndex = slotIndex,
                            liveTileBitmapProvider = liveTileBitmapProvider,
                            hapticsEnabled = hapticsEnabled,
                            contentDescription = "Live camera panel ${slotIndex + 1}",
                            showFloatingAddPill = true,
                            onPickMedia = { onPickMediaForSlot(slotIndex) },
                            modifier = contentTransformModifier
                        )
                    }
                }

                // Minimal slot indicator + compact quick actions when selected (Add/Swap Media, Lock & Flip, Freeze, Mirror, Clear)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                ) {
                    val isSeqTarget = panelState.sequentialCaptureEnabled &&
                        panelState.sequentialNextSlotIndex == slotIndex &&
                        frozenBitmap == null && !hasCustomVideo
                    val activeLensLabel = if (lensFacing == CameraLensFacing.FRONT) "FRONT" else "REAR"
                    val badgeText = when {
                        hasCustomVideo -> "VIDEO"
                        customMedia != null -> "PHOTO"
                        frozenBitmap != null -> "LOCK ${slotIndex + 1}"
                        isSeqTarget -> "${slotIndex + 1}/${panelState.layout.panelCount}"
                        slotIndex == 1 && hasConcurrentDualHardware -> if (dualCameraSwapped) "REAR" else "FRONT"
                        slotIndex == 0 && hasConcurrentDualHardware -> if (dualCameraSwapped) "FRONT" else "REAR"
                        else -> "$activeLensLabel ${slotIndex + 1}"
                    }
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp
                        ),
                        color = if (isSelected) KimoPalette.FocusGold else Color.White.copy(alpha = 0.9f),
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.Black.copy(alpha = 0.42f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )

                    if (isSelected) {
                        PanelMiniChip(
                            text = if (customMedia != null) "SWAP" else "+ MEDIA",
                            active = customMedia != null,
                            testTag = "multi_panel_pick_chip_slot_$slotIndex",
                            onClick = {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                onPickMediaForSlot(slotIndex)
                            }
                        )
                        if (customMedia != null) {
                            PanelMiniChip(
                                text = "CLEAR",
                                active = false,
                                testTag = "multi_panel_clear_media_slot_$slotIndex",
                                onClick = {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    onClearSlotMedia(slotIndex)
                                }
                            )
                        } else if (!hasConcurrentDualHardware && frozenBitmap == null) {
                            PanelMiniChip(
                                text = "LOCK & FLIP",
                                active = false,
                                testTag = "multi_panel_lock_flip_slot_$slotIndex",
                                onClick = {
                                    KimoHaptics.performConfirm(view, hapticsEnabled)
                                    onFreezeAndFlipSlot(slotIndex)
                                }
                            )
                        } else {
                            PanelMiniChip(
                                text = if (frozenBitmap != null) "LIVE" else "FREEZE",
                                active = frozenBitmap != null,
                                testTag = "multi_panel_freeze_slot_$slotIndex",
                                onClick = {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    onToggleFreezeSlot(slotIndex)
                                }
                            )
                        }
                        PanelMiniChip(
                            text = "MIRROR",
                            active = transform.mirrored,
                            testTag = "multi_panel_mirror_slot_$slotIndex",
                            onClick = {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                onToggleMirrorSlot(slotIndex)
                            }
                        )
                        if (!transform.isIdentity || (isFloatingPipSlot && abs(panelState.pipRotationDeg) > 1f)) {
                            PanelMiniChip(
                                text = "1×",
                                active = false,
                                testTag = "multi_panel_reset_slot_$slotIndex",
                                onClick = {
                                    KimoHaptics.performConfirm(view, hapticsEnabled)
                                    onResetSlotTransform(slotIndex)
                                }
                            )
                        }
                    }
                }

                // Accessible corner resize handle on floating PiP slot (zero duplicate rotate icons on Slot 1)
                if (isFloatingPipSlot) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .minimumInteractiveComponentSize()
                            .size(48.dp)
                            .semantics { contentDescription = "Resize picture-in-picture window" }
                            .pointerInput(totalW, totalH) {
                                detectDragGestures(
                                    onDragStart = { KimoHaptics.performSnapTick(view, latestHaptics) }
                                ) { change, dragAmount ->
                                    change.consume()
                                    val st = latestPanelState
                                    val deltaFrac = (dragAmount.x / totalW + dragAmount.y / totalH) * 0.65f
                                    val nextW = (st.pipWidthFraction + deltaFrac).coerceIn(0.22f, 0.60f)
                                    val clampedX = st.pipOffsetXNorm.coerceIn(0.02f, (0.98f - nextW).coerceAtLeast(0.02f))
                                    val clampedY = st.pipOffsetYNorm.coerceIn(0.05f, (0.88f - nextW).coerceAtLeast(0.05f))
                                    latestOnUpdatePip(clampedX, clampedY, nextW, st.pipRotationDeg)
                                }
                            }
                            .testTag("dual_pip_resize_handle")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.56f))
                                .border(1.4.dp, KimoPalette.FocusGold, CircleShape)
                        )
                    }
                }
            }
        }

        // Render interactive draggable split divider handles on top of panel boundaries!
        MultiPanelDraggableHandles(
            panelState = panelState,
            totalW = totalW,
            totalH = totalH,
            hapticsEnabled = hapticsEnabled,
            onUpdateSplitRatios = onUpdateSplitRatios
        )
    }
}

@Composable
private fun MultiPanelDraggableHandles(
    panelState: MultiPanelState,
    totalW: Float,
    totalH: Float,
    hapticsEnabled: Boolean,
    onUpdateSplitRatios: (primary: Float?, secondary: Float?, tertiary: Float?) -> Unit
) {
    val view = LocalView.current
    val latestState by rememberUpdatedState(panelState)
    val latestUpdate by rememberUpdatedState(onUpdateSplitRatios)
    val latestHaptics by rememberUpdatedState(hapticsEnabled)

    fun snapRatio(raw: Float, snapTargets: FloatArray = floatArrayOf(0.5f, 0.333f, 0.667f, 0.25f, 0.75f)): Float {
        for (target in snapTargets) {
            if (abs(raw - target) < 0.012f) return target
        }
        return raw
    }

    when (panelState.layout) {
        MultiPanelLayoutStyle.TWO_TOP_BOTTOM -> {
            HorizontalSplitHandle(
                yPx = panelState.primarySplitRatio.coerceIn(0.20f, 0.80f) * totalH,
                centerXPx = totalW * 0.5f,
                testTag = "multi_panel_divider_primary",
                onDragDeltaY = { dy ->
                    val next = snapRatio((latestState.primarySplitRatio + dy / totalH).coerceIn(0.20f, 0.80f))
                    if (abs(next - 0.5f) < 0.002f && abs(latestState.primarySplitRatio - 0.5f) >= 0.002f) {
                        KimoHaptics.performSnapTick(view, latestHaptics)
                    }
                    latestUpdate(next, null, null)
                }
            )
        }
        MultiPanelLayoutStyle.TWO_LEFT_RIGHT -> {
            VerticalSplitHandle(
                xPx = panelState.primarySplitRatio.coerceIn(0.20f, 0.80f) * totalW,
                centerYPx = totalH * 0.5f,
                testTag = "multi_panel_divider_primary",
                onDragDeltaX = { dx ->
                    val next = snapRatio((latestState.primarySplitRatio + dx / totalW).coerceIn(0.20f, 0.80f))
                    if (abs(next - 0.5f) < 0.002f && abs(latestState.primarySplitRatio - 0.5f) >= 0.002f) {
                        KimoHaptics.performSnapTick(view, latestHaptics)
                    }
                    latestUpdate(next, null, null)
                }
            )
        }
        MultiPanelLayoutStyle.THREE_TOP_DOWN -> {
            val (r1, r2) = panelState.threeWayRatios()
            HorizontalSplitHandle(
                yPx = r1 * totalH,
                centerXPx = totalW * 0.5f,
                testTag = "multi_panel_divider_primary",
                onDragDeltaY = { dy ->
                    val (c1, c2) = latestState.threeWayRatios()
                    val next1 = snapRatio((c1 + dy / totalH).coerceIn(0.18f, (c2 - 0.18f).coerceAtLeast(0.18f)))
                    latestUpdate(next1, null, null)
                }
            )
            HorizontalSplitHandle(
                yPx = r2 * totalH,
                centerXPx = totalW * 0.5f,
                testTag = "multi_panel_divider_secondary",
                onDragDeltaY = { dy ->
                    val (c1, c2) = latestState.threeWayRatios()
                    val next2 = snapRatio((c2 + dy / totalH).coerceIn((c1 + 0.18f).coerceAtMost(0.82f), 0.84f))
                    latestUpdate(null, next2, null)
                }
            )
        }
        MultiPanelLayoutStyle.THREE_LEFT_RIGHT -> {
            val (r1, r2) = panelState.threeWayRatios()
            VerticalSplitHandle(
                xPx = r1 * totalW,
                centerYPx = totalH * 0.5f,
                testTag = "multi_panel_divider_primary",
                onDragDeltaX = { dx ->
                    val (c1, c2) = latestState.threeWayRatios()
                    val next1 = snapRatio((c1 + dx / totalW).coerceIn(0.18f, (c2 - 0.18f).coerceAtLeast(0.18f)))
                    latestUpdate(next1, null, null)
                }
            )
            VerticalSplitHandle(
                xPx = r2 * totalW,
                centerYPx = totalH * 0.5f,
                testTag = "multi_panel_divider_secondary",
                onDragDeltaX = { dx ->
                    val (c1, c2) = latestState.threeWayRatios()
                    val next2 = snapRatio((c2 + dx / totalW).coerceIn((c1 + 0.18f).coerceAtMost(0.82f), 0.84f))
                    latestUpdate(null, next2, null)
                }
            )
        }
        MultiPanelLayoutStyle.THREE_HERO_TOP -> {
            val rY = panelState.primarySplitRatio.coerceIn(0.22f, 0.78f)
            val rX = panelState.secondarySplitRatio.coerceIn(0.22f, 0.78f)
            HorizontalSplitHandle(
                yPx = rY * totalH,
                centerXPx = totalW * 0.5f,
                testTag = "multi_panel_divider_primary",
                onDragDeltaY = { dy ->
                    val next = snapRatio((latestState.primarySplitRatio + dy / totalH).coerceIn(0.22f, 0.78f))
                    latestUpdate(next, null, null)
                }
            )
            VerticalSplitHandle(
                xPx = rX * totalW,
                centerYPx = ((rY + 1f) * 0.5f) * totalH,
                testTag = "multi_panel_divider_secondary",
                onDragDeltaX = { dx ->
                    val next = snapRatio((latestState.secondarySplitRatio + dx / totalW).coerceIn(0.22f, 0.78f))
                    latestUpdate(null, next, null)
                }
            )
        }
        MultiPanelLayoutStyle.THREE_HERO_LEFT -> {
            val rX = panelState.primarySplitRatio.coerceIn(0.22f, 0.78f)
            val rY = panelState.secondarySplitRatio.coerceIn(0.22f, 0.78f)
            VerticalSplitHandle(
                xPx = rX * totalW,
                centerYPx = totalH * 0.5f,
                testTag = "multi_panel_divider_primary",
                onDragDeltaX = { dx ->
                    val next = snapRatio((latestState.primarySplitRatio + dx / totalW).coerceIn(0.22f, 0.78f))
                    latestUpdate(next, null, null)
                }
            )
            HorizontalSplitHandle(
                yPx = rY * totalH,
                centerXPx = ((rX + 1f) * 0.5f) * totalW,
                testTag = "multi_panel_divider_secondary",
                onDragDeltaY = { dy ->
                    val next = snapRatio((latestState.secondarySplitRatio + dy / totalH).coerceIn(0.22f, 0.78f))
                    latestUpdate(null, next, null)
                }
            )
        }
        MultiPanelLayoutStyle.FOUR_GRID_2X2 -> {
            val rX = panelState.primarySplitRatio.coerceIn(0.22f, 0.78f)
            val rY = panelState.secondarySplitRatio.coerceIn(0.22f, 0.78f)
            // Free 2D crosshair handle at the 4-way center intersection!
            CrosshairSplitHandle(
                xPx = rX * totalW,
                yPx = rY * totalH,
                testTag = "multi_panel_crosshair",
                onDragDelta = { dx, dy ->
                    val nx = snapRatio((latestState.primarySplitRatio + dx / totalW).coerceIn(0.22f, 0.78f))
                    val ny = snapRatio((latestState.secondarySplitRatio + dy / totalH).coerceIn(0.22f, 0.78f))
                    latestUpdate(nx, ny, null)
                }
            )
        }
        MultiPanelLayoutStyle.FOUR_TOP_DOWN -> {
            val (r1, r2, r3) = panelState.fourWayRatios()
            HorizontalSplitHandle(
                yPx = r1 * totalH,
                centerXPx = totalW * 0.5f,
                testTag = "multi_panel_divider_primary",
                onDragDeltaY = { dy ->
                    val (c1, c2, _) = latestState.fourWayRatios()
                    latestUpdate((c1 + dy / totalH).coerceIn(0.14f, c2 - 0.14f), null, null)
                }
            )
            HorizontalSplitHandle(
                yPx = r2 * totalH,
                centerXPx = totalW * 0.5f,
                testTag = "multi_panel_divider_secondary",
                onDragDeltaY = { dy ->
                    val (c1, c2, c3) = latestState.fourWayRatios()
                    latestUpdate(null, (c2 + dy / totalH).coerceIn(c1 + 0.14f, c3 - 0.14f), null)
                }
            )
            HorizontalSplitHandle(
                yPx = r3 * totalH,
                centerXPx = totalW * 0.5f,
                testTag = "multi_panel_divider_tertiary",
                onDragDeltaY = { dy ->
                    val (_, c2, c3) = latestState.fourWayRatios()
                    latestUpdate(null, null, (c3 + dy / totalH).coerceIn(c2 + 0.14f, 0.88f))
                }
            )
        }
        MultiPanelLayoutStyle.FOUR_LEFT_RIGHT -> {
            val (r1, r2, r3) = panelState.fourWayRatios()
            VerticalSplitHandle(
                xPx = r1 * totalW,
                centerYPx = totalH * 0.5f,
                testTag = "multi_panel_divider_primary",
                onDragDeltaX = { dx ->
                    val (c1, c2, _) = latestState.fourWayRatios()
                    latestUpdate((c1 + dx / totalW).coerceIn(0.14f, c2 - 0.14f), null, null)
                }
            )
            VerticalSplitHandle(
                xPx = r2 * totalW,
                centerYPx = totalH * 0.5f,
                testTag = "multi_panel_divider_secondary",
                onDragDeltaX = { dx ->
                    val (c1, c2, c3) = latestState.fourWayRatios()
                    latestUpdate(null, (c2 + dx / totalW).coerceIn(c1 + 0.14f, c3 - 0.14f), null)
                }
            )
            VerticalSplitHandle(
                xPx = r3 * totalW,
                centerYPx = totalH * 0.5f,
                testTag = "multi_panel_divider_tertiary",
                onDragDeltaX = { dx ->
                    val (_, c2, c3) = latestState.fourWayRatios()
                    latestUpdate(null, null, (c3 + dx / totalW).coerceIn(c2 + 0.14f, 0.88f))
                }
            )
        }
        MultiPanelLayoutStyle.TWO_PIP_FLOAT -> Unit
    }
}

@Composable
private fun HorizontalSplitHandle(
    yPx: Float,
    centerXPx: Float,
    testTag: String,
    onDragDeltaY: (Float) -> Unit
) {
    val view = LocalView.current
    val density = LocalDensity.current
    var isDragging by remember { mutableStateOf(false) }
    val hitW = with(density) { 104.dp.toPx() }
    val hitH = with(density) { 56.dp.toPx() }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .offset { IntOffset((centerXPx - hitW * 0.5f).roundToInt(), (yPx - hitH * 0.5f).roundToInt()) }
            .size(width = 104.dp, height = 56.dp)
            .semantics { contentDescription = "Drag vertically to resize top and bottom split panels" }
            .pointerInput(testTag) {
                detectDragGestures(
                    onDragStart = {
                        isDragging = true
                        KimoHaptics.performSnapTick(view, true)
                    },
                    onDragEnd = { isDragging = false },
                    onDragCancel = { isDragging = false },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        onDragDeltaY(dragAmount.y)
                    }
                )
            }
            .testTag(testTag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .width(if (isDragging) 72.dp else 60.dp)
                .height(if (isDragging) 14.dp else 11.dp)
                .clip(CircleShape)
                .background(if (isDragging) KimoPalette.FocusGold else Color.White.copy(alpha = 0.94f))
                .border(1.4.dp, Color.Black.copy(alpha = 0.58f), CircleShape)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(3) {
                    Box(
                        modifier = Modifier
                            .size(3.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.55f))
                    )
                }
            }
        }
    }
}

@Composable
private fun VerticalSplitHandle(
    xPx: Float,
    centerYPx: Float,
    testTag: String,
    onDragDeltaX: (Float) -> Unit
) {
    val view = LocalView.current
    val density = LocalDensity.current
    var isDragging by remember { mutableStateOf(false) }
    val hitW = with(density) { 56.dp.toPx() }
    val hitH = with(density) { 104.dp.toPx() }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .offset { IntOffset((xPx - hitW * 0.5f).roundToInt(), (centerYPx - hitH * 0.5f).roundToInt()) }
            .size(width = 56.dp, height = 104.dp)
            .semantics { contentDescription = "Drag horizontally to resize left and right split panels" }
            .pointerInput(testTag) {
                detectDragGestures(
                    onDragStart = {
                        isDragging = true
                        KimoHaptics.performSnapTick(view, true)
                    },
                    onDragEnd = { isDragging = false },
                    onDragCancel = { isDragging = false },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        onDragDeltaX(dragAmount.x)
                    }
                )
            }
            .testTag(testTag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .width(if (isDragging) 14.dp else 11.dp)
                .height(if (isDragging) 72.dp else 60.dp)
                .clip(CircleShape)
                .background(if (isDragging) KimoPalette.FocusGold else Color.White.copy(alpha = 0.94f))
                .border(1.4.dp, Color.Black.copy(alpha = 0.58f), CircleShape)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(3) {
                    Box(
                        modifier = Modifier
                            .size(3.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.55f))
                    )
                }
            }
        }
    }
}

@Composable
private fun CrosshairSplitHandle(
    xPx: Float,
    yPx: Float,
    testTag: String,
    onDragDelta: (Float, Float) -> Unit
) {
    val view = LocalView.current
    val density = LocalDensity.current
    var isDragging by remember { mutableStateOf(false) }
    val hit = with(density) { 58.dp.toPx() }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .offset { IntOffset((xPx - hit * 0.5f).roundToInt(), (yPx - hit * 0.5f).roundToInt()) }
            .size(58.dp)
            .semantics { contentDescription = "Drag in any direction to resize 4-panel grid" }
            .pointerInput(testTag) {
                detectDragGestures(
                    onDragStart = {
                        isDragging = true
                        KimoHaptics.performSnapTick(view, true)
                    },
                    onDragEnd = { isDragging = false },
                    onDragCancel = { isDragging = false },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        onDragDelta(dragAmount.x, dragAmount.y)
                    }
                )
            }
            .testTag(testTag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(if (isDragging) 36.dp else 32.dp)
                .clip(CircleShape)
                .background(if (isDragging) KimoPalette.FocusGold else Color.White.copy(alpha = 0.94f))
                .border(1.8.dp, Color.Black.copy(alpha = 0.55f), CircleShape)
        ) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(if (isDragging) Color.Black else KimoPalette.FocusGold)
            )
        }
    }
}

@Composable
private fun PanelMiniChip(
    text: String,
    active: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 8.5.sp,
            fontWeight = FontWeight.Bold
        ),
        color = if (active) Color.Black else Color.White,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (active) KimoPalette.FocusGold else Color.Black.copy(alpha = 0.48f))
            .border(0.75.dp, Color.White.copy(alpha = 0.30f), RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 2.5.dp)
            .testTag(testTag)
    )
}

@OptIn(UnstableApi::class)
@Composable
private fun MultiPanelLiveVideoSlot(
    videoPath: String,
    slotIndex: Int,
    onPositionMs: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val latestOnPos by rememberUpdatedState(onPositionMs)
    val player = remember(videoPath) {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_ALL
            volume = 0f
            setMediaItem(MediaItem.fromUri(Uri.fromFile(File(videoPath))))
            prepare()
            playWhenReady = true
        }
    }
    DisposableEffect(player) {
        onDispose {
            runCatching { player.release() }
        }
    }
    LaunchedEffect(player) {
        while (isActive) {
            latestOnPos(player.currentPosition.coerceAtLeast(0L))
            delay(180L)
        }
    }
    PlayerSurface(
        player = player,
        surfaceType = SURFACE_TYPE_TEXTURE_VIEW,
        modifier = modifier.testTag("multi_panel_live_video_slot_$slotIndex")
    )
}

/**
 * Isolated live-frame reader so 20fps HD tile updates NEVER recompose divider handles,
 * PiP gesture containers, ExoPlayer video slots, or top badges.
 */
@Composable
private fun LiveCameraPanelFeed(
    slotIndex: Int,
    liveTileBitmapProvider: () -> ImageBitmap?,
    hapticsEnabled: Boolean,
    contentDescription: String,
    showPlaceholderIfNull: Boolean = true,
    showFloatingAddPill: Boolean = false,
    onPickMedia: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val liveFeed = liveTileBitmapProvider()
    Box(modifier = Modifier.fillMaxSize()) {
        if (liveFeed != null) {
            Image(
                bitmap = liveFeed,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = modifier
            )
            if (showFloatingAddPill) {
                Surface(
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onPickMedia()
                    },
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.54f),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .minimumInteractiveComponentSize()
                        .testTag("multi_panel_pick_media_slot_$slotIndex")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = AppIcons.Add,
                            contentDescription = "Pick photo or video for panel ${slotIndex + 1}",
                            tint = KimoPalette.FocusGold,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Add Media",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = Color.White
                        )
                    }
                }
            }
        } else if (showPlaceholderIfNull) {
            PanelMediaPickerPlaceholder(
                slotIndex = slotIndex,
                hapticsEnabled = hapticsEnabled,
                onPickMedia = onPickMedia
            )
        }
    }
}

@Composable
private fun PanelMediaPickerPlaceholder(
    slotIndex: Int,
    hapticsEnabled: Boolean,
    onPickMedia: () -> Unit
) {
    val view = LocalView.current
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF141820), Color(0xFF0C0F14))
                )
            )
            .clickable {
                KimoHaptics.performSnapTick(view, hapticsEnabled)
                onPickMedia()
            }
            .testTag("multi_panel_pick_media_slot_$slotIndex")
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(12.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = KimoPalette.FocusGold.copy(alpha = 0.16f),
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = AppIcons.Add,
                        contentDescription = "Add photo or video to panel ${slotIndex + 1}",
                        tint = KimoPalette.FocusGold,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
            Text(
                text = "Add Photo / Video",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.5.sp
                ),
                color = Color.White.copy(alpha = 0.90f)
            )
        }
    }
}

/**
 * Clean, uncluttered Dual Camera Control Strip:
 * - Shows ONE compact row of essential Dual layouts (`Top/Down`, `Side`, `PiP`, `2×2`), ONE single Swap button,
 *   and an optional collapsible "More" chip for advanced 3/4-panel & Gap/Reset options — zero duplicate icons!
 */
@Composable
fun CameraMultiPanelHudBar(
    panelState: MultiPanelState,
    hasFrozenSlots: Boolean = false,
    isConcurrentDualHardware: Boolean = false,
    lensFacing: CameraLensFacing = CameraLensFacing.BACK,
    showAudioMixControl: Boolean = true,
    pinnedRecipes: List<SavedFramePreset> = emptyList(),
    hapticsEnabled: Boolean,
    onSelectLayout: (MultiPanelLayoutStyle) -> Unit,
    onCycleGutter: () -> Unit,
    onResetSplits: () -> Unit,
    onSwapDualLenses: () -> Unit = {},
    onPickMediaForActiveSlot: () -> Unit = {},
    onToggleSequentialCapture: () -> Unit = {},
    onClearFrozenSlots: () -> Unit = {},
    onSetDualAudioMix: (Float) -> Unit = {},
    onPinCurrentRecipe: () -> Unit = {},
    onApplyPinnedRecipe: (SavedFramePreset) -> Unit = {},
    onOpenFramesDeck: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    var showAdvancedLayouts by remember { mutableStateOf(false) }

    val primaryLayouts = remember {
        listOf(
            MultiPanelLayoutStyle.TWO_TOP_BOTTOM,
            MultiPanelLayoutStyle.TWO_LEFT_RIGHT,
            MultiPanelLayoutStyle.TWO_PIP_FLOAT,
            MultiPanelLayoutStyle.FOUR_GRID_2X2
        )
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("camera_multi_panel_hud")
    ) {
        // Optional expanded advanced panel strip (3-frame, 4-frame, gap, reset, clear)
        if (showAdvancedLayouts) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(
                    listOf(
                        MultiPanelLayoutStyle.THREE_TOP_DOWN,
                        MultiPanelLayoutStyle.THREE_HERO_TOP,
                        MultiPanelLayoutStyle.FOUR_TOP_DOWN
                    ),
                    key = { it.name }
                ) { extraStyle ->
                    val selected = panelState.layout == extraStyle
                    Surface(
                        onClick = {
                            KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                            onSelectLayout(extraStyle)
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) KimoPalette.FocusGold else Color.Black.copy(alpha = 0.48f),
                        border = BorderStroke(
                            0.85.dp,
                            if (selected) KimoPalette.FocusGold else Color.White.copy(alpha = 0.28f)
                        ),
                        modifier = Modifier.testTag("dual_layout_${extraStyle.name.lowercase()}")
                    ) {
                        Text(
                            text = extraStyle.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = if (selected) Color.Black else Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
                item("gutter") {
                    Surface(
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onCycleGutter()
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = Color.Black.copy(alpha = 0.48f),
                        border = BorderStroke(0.85.dp, Color.White.copy(alpha = 0.28f)),
                        modifier = Modifier.testTag("dual_panel_gutter_btn")
                    ) {
                        Text(
                            text = if (panelState.gutterWidthDp <= 0.5f) "NO GAP" else "GAP ${panelState.gutterWidthDp.roundToInt()}",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
                item("even") {
                    Surface(
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onResetSplits()
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = Color.Black.copy(alpha = 0.48f),
                        border = BorderStroke(0.85.dp, Color.White.copy(alpha = 0.28f)),
                        modifier = Modifier.testTag("dual_panel_reset_btn")
                    ) {
                        Text(
                            text = "RESET",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        // Quick Actions Row (always visible & centered on every phone width — never clipped offscreen!)
        val lensActionLabel = when {
            isConcurrentDualHardware -> "Swap"
            lensFacing == CameraLensFacing.FRONT -> "Rear"
            else -> "Front"
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .height(34.dp)
                    .clip(RoundedCornerShape(17.dp))
                    .background(Color.Black.copy(alpha = 0.50f))
                    .border(0.9.dp, Color.White.copy(alpha = 0.30f), RoundedCornerShape(17.dp))
                    .clickable {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onSwapDualLenses()
                    }
                    .padding(horizontal = 11.dp)
                    .testTag("dual_cam_swap_button")
            ) {
                Icon(
                    imageVector = CameraIcons.FlipCamera,
                    contentDescription = if (isConcurrentDualHardware) "Swap front and rear cameras" else "Switch camera lens",
                    tint = Color.White,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = lensActionLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = Color.White,
                    maxLines = 1
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .height(34.dp)
                    .clip(RoundedCornerShape(17.dp))
                    .background(Color.Black.copy(alpha = 0.50f))
                    .border(0.9.dp, Color.White.copy(alpha = 0.30f), RoundedCornerShape(17.dp))
                    .clickable {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onPickMediaForActiveSlot()
                    }
                    .padding(horizontal = 11.dp)
                    .testTag("dual_cam_add_media_button")
            ) {
                Icon(
                    imageVector = AppIcons.Add,
                    contentDescription = "Add photo or video to selected panel",
                    tint = KimoPalette.FocusGold,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "Media",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = Color.White,
                    maxLines = 1
                )
            }

            if (hasFrozenSlots) {
                Surface(
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onClearFrozenSlots()
                    },
                    shape = RoundedCornerShape(17.dp),
                    color = Color(0xFFEF4444).copy(alpha = 0.38f),
                    border = BorderStroke(0.9.dp, Color(0xFFEF4444)),
                    modifier = Modifier
                        .height(34.dp)
                        .testTag("dual_panel_clear_frozen_btn")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 10.dp)
                    ) {
                        Text(
                            text = "LIVE",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = Color.White
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .height(34.dp)
                    .clip(RoundedCornerShape(17.dp))
                    .background(if (showAdvancedLayouts) Color.White.copy(alpha = 0.22f) else Color.Black.copy(alpha = 0.50f))
                    .border(
                        0.9.dp,
                        if (showAdvancedLayouts) Color.White.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.28f),
                        RoundedCornerShape(17.dp)
                    )
                    .clickable {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        showAdvancedLayouts = !showAdvancedLayouts
                    }
                    .padding(horizontal = 11.dp)
                    .testTag("dual_panel_more_toggle")
            ) {
                Text(
                    text = if (showAdvancedLayouts) "Less" else "More",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = Color.White,
                    maxLines = 1
                )
            }
        }

        // Primary Layout Selector Row: [ Top/Down | Side | PiP | 2×2 ]
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items(primaryLayouts, key = { it.name }) { style ->
                val isSelected = panelState.layout == style
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(38.dp)
                        .clip(RoundedCornerShape(19.dp))
                        .background(if (isSelected) KimoPalette.FocusGold else Color.Black.copy(alpha = 0.46f))
                        .border(
                            width = 0.9.dp,
                            color = if (isSelected) KimoPalette.FocusGold else Color.White.copy(alpha = 0.28f),
                            shape = RoundedCornerShape(19.dp)
                        )
                        .clickable {
                            KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                            onSelectLayout(style)
                        }
                        .padding(horizontal = 11.dp)
                        .testTag("dual_layout_${style.name.lowercase()}")
                ) {
                    MultiPanelMiniDiagram(
                        style = style,
                        tint = if (isSelected) Color.Black else Color.White.copy(alpha = 0.90f),
                        modifier = Modifier.size(width = 18.dp, height = 16.dp)
                    )
                    Text(
                        text = style.shortLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.5.sp,
                            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold
                        ),
                        color = if (isSelected) Color.Black else Color.White,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@Composable
private fun MultiPanelMiniDiagram(
    style: MultiPanelLayoutStyle,
    tint: Color,
    modifier: Modifier = Modifier
) {
    val previewState = remember(style) {
        MultiPanelState(
            layout = style,
            primarySplitRatio = when (style) {
                MultiPanelLayoutStyle.THREE_TOP_DOWN, MultiPanelLayoutStyle.THREE_LEFT_RIGHT -> 0.333f
                MultiPanelLayoutStyle.FOUR_TOP_DOWN, MultiPanelLayoutStyle.FOUR_LEFT_RIGHT -> 0.25f
                else -> 0.50f
            },
            secondarySplitRatio = when (style) {
                MultiPanelLayoutStyle.THREE_TOP_DOWN, MultiPanelLayoutStyle.THREE_LEFT_RIGHT -> 0.667f
                MultiPanelLayoutStyle.FOUR_TOP_DOWN, MultiPanelLayoutStyle.FOUR_LEFT_RIGHT -> 0.50f
                else -> 0.50f
            },
            tertiarySplitRatio = 0.75f
        )
    }
    val rects = remember(previewState) { computeMultiPanelNormalizedRects(previewState) }
    Canvas(modifier = modifier) {
        val gap = 2.dp.toPx()
        val cr = CornerRadius(3.dp.toPx(), 3.dp.toPx())
        rects.forEachIndexed { idx, r ->
            val left = r.left * size.width + gap * 0.5f
            val top = r.top * size.height + gap * 0.5f
            val w = ((r.right - r.left) * size.width - gap).coerceAtLeast(2f)
            val h = ((r.bottom - r.top) * size.height - gap).coerceAtLeast(2f)
            if (style == MultiPanelLayoutStyle.TWO_PIP_FLOAT && idx == 1) {
                drawRoundRect(
                    color = tint.copy(alpha = 0.35f),
                    topLeft = Offset(left, top),
                    size = Size(w, h),
                    cornerRadius = cr
                )
            }
            drawRoundRect(
                color = tint,
                topLeft = Offset(left, top),
                size = Size(w, h),
                cornerRadius = cr,
                style = Stroke(width = 1.3.dp.toPx())
            )
        }
    }
}

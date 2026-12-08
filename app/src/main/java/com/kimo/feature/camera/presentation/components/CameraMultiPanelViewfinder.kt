package com.kimo.feature.camera.presentation.components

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.CameraIcons
import com.kimo.design.tokens.JetBrainsMonoFontFamily
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoPalette
import com.kimo.feature.camera.domain.model.MultiPanelLayoutStyle
import com.kimo.feature.camera.domain.model.MultiPanelState
import com.kimo.feature.camera.domain.model.PanelSlotTransform
import com.kimo.feature.camera.domain.model.SavedFramePreset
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
    dualCameraSwapped: Boolean,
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
    onToggleMirrorSlot: (slotIndex: Int) -> Unit,
    onSwapDualLenses: () -> Unit,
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
    val liveFeed = liveTileBitmapProvider()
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

            val isFloatingPipSlot = isPip && slotIndex == 1
            val isPrimaryTransparentLive = slotIndex == 0 && frozenBitmap == null && transform.isIdentity && !transform.mirrored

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
                                onResetSlotTransform(slotIndex)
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
                    // 1. User froze a still frame in this panel slot
                    frozenBitmap != null -> {
                        Image(
                            bitmap = frozenBitmap,
                            contentDescription = "Panel ${slotIndex + 1} captured frame",
                            contentScale = ContentScale.Crop,
                            modifier = contentTransformModifier
                        )
                    }
                    // 2. Slot 1 with true hardware concurrent Dual Camera stream
                    slotIndex == 1 -> {
                        // Always mount secondary PreviewView when concurrent hardware is eligible
                        AndroidView(
                            factory = { ctx ->
                                PreviewView(ctx).apply {
                                    implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                                    scaleType = PreviewView.ScaleType.FILL_CENTER
                                    onSecondaryPreviewReady(this)
                                }
                            },
                            modifier = if (hasConcurrentDualHardware) contentTransformModifier else Modifier.size(1.dp)
                        )
                        // Seamless live fallback when single-ISP device doesn't run 2 hardware streams concurrently
                        if (!hasConcurrentDualHardware) {
                            if (liveFeed != null) {
                                Image(
                                    bitmap = liveFeed,
                                    contentDescription = "Live split camera panel 2",
                                    contentScale = ContentScale.Crop,
                                    modifier = contentTransformModifier
                                )
                            } else {
                                PanelLivePlaceholder(slotIndex = slotIndex, subtitle = "LIVE SPLIT")
                            }
                        }
                    }
                    // 3. Slot 0 uses the underlying live primary PreviewView directly unless transformed/mirrored
                    slotIndex == 0 -> {
                        if (!isPrimaryTransparentLive && liveFeed != null) {
                            Image(
                                bitmap = liveFeed,
                                contentDescription = "Live camera panel 1",
                                contentScale = ContentScale.Crop,
                                modifier = contentTransformModifier
                            )
                        }
                    }
                    // 4. Slots 2 & 3 render live camera stream (or user can tap Freeze to lock a different pose/angle!)
                    else -> {
                        if (liveFeed != null) {
                            Image(
                                bitmap = liveFeed,
                                contentDescription = "Live camera panel ${slotIndex + 1}",
                                contentScale = ContentScale.Crop,
                                modifier = contentTransformModifier
                            )
                        } else {
                            PanelLivePlaceholder(slotIndex = slotIndex, subtitle = "TAP FREEZE")
                        }
                    }
                }

                // Subtle slot label + active quick actions (Freeze, Flip, Reset)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                ) {
                    val isSeqTarget = panelState.sequentialCaptureEnabled &&
                        panelState.sequentialNextSlotIndex == slotIndex &&
                        frozenBitmap == null
                    val badgeText = when {
                        frozenBitmap != null -> "LOCKED ${slotIndex + 1}"
                        isSeqTarget -> "NEXT ${slotIndex + 1}/${panelState.layout.panelCount}"
                        slotIndex == 1 && hasConcurrentDualHardware -> if (dualCameraSwapped) "REAR" else "FRONT"
                        slotIndex == 0 && hasConcurrentDualHardware -> if (dualCameraSwapped) "FRONT" else "REAR"
                        else -> "CAM ${slotIndex + 1}"
                    }
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.6.sp
                        ),
                        color = if (isSelected) KimoPalette.FocusGold else Color.White.copy(alpha = 0.9f),
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.Black.copy(alpha = 0.42f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )

                    if (isSelected) {
                        PanelMiniChip(
                            text = if (frozenBitmap != null) "LIVE" else "FREEZE",
                            active = frozenBitmap != null,
                            testTag = "multi_panel_freeze_slot_$slotIndex",
                            onClick = {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                onToggleFreezeSlot(slotIndex)
                            }
                        )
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

                // Swap button on Slot 1 when Dual Hardware is active
                if (slotIndex == 1 && hasConcurrentDualHardware) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.42f))
                            .border(0.8.dp, Color.White.copy(alpha = 0.36f), CircleShape)
                            .clickable {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                onSwapDualLenses()
                            }
                            .testTag("dual_cam_swap_button")
                    ) {
                        Icon(
                            imageVector = CameraIcons.FlipCamera,
                            contentDescription = "Swap dual cameras",
                            tint = Color.White,
                            modifier = Modifier.size(15.dp)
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
    val density = LocalDensity.current
    val hitW = with(density) { 88.dp.toPx() }
    val hitH = with(density) { 48.dp.toPx() }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .offset { IntOffset((centerXPx - hitW * 0.5f).roundToInt(), (yPx - hitH * 0.5f).roundToInt()) }
            .size(width = 88.dp, height = 48.dp)
            .pointerInput(testTag) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    onDragDeltaY(dragAmount.y)
                }
            }
            .testTag(testTag)
    ) {
        Box(
            modifier = Modifier
                .width(54.dp)
                .height(8.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.92f))
                .border(1.dp, Color.Black.copy(alpha = 0.45f), CircleShape)
        )
    }
}

@Composable
private fun VerticalSplitHandle(
    xPx: Float,
    centerYPx: Float,
    testTag: String,
    onDragDeltaX: (Float) -> Unit
) {
    val density = LocalDensity.current
    val hitW = with(density) { 48.dp.toPx() }
    val hitH = with(density) { 88.dp.toPx() }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .offset { IntOffset((xPx - hitW * 0.5f).roundToInt(), (centerYPx - hitH * 0.5f).roundToInt()) }
            .size(width = 48.dp, height = 88.dp)
            .pointerInput(testTag) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    onDragDeltaX(dragAmount.x)
                }
            }
            .testTag(testTag)
    ) {
        Box(
            modifier = Modifier
                .width(8.dp)
                .height(54.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.92f))
                .border(1.dp, Color.Black.copy(alpha = 0.45f), CircleShape)
        )
    }
}

@Composable
private fun CrosshairSplitHandle(
    xPx: Float,
    yPx: Float,
    testTag: String,
    onDragDelta: (Float, Float) -> Unit
) {
    val density = LocalDensity.current
    val hit = with(density) { 52.dp.toPx() }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .offset { IntOffset((xPx - hit * 0.5f).roundToInt(), (yPx - hit * 0.5f).roundToInt()) }
            .size(52.dp)
            .pointerInput(testTag) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    onDragDelta(dragAmount.x, dragAmount.y)
                }
            }
            .testTag(testTag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.92f))
                .border(1.5.dp, Color.Black.copy(alpha = 0.48f), CircleShape)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(KimoPalette.FocusGold)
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

@Composable
private fun PanelLivePlaceholder(slotIndex: Int, subtitle: String) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF141820), Color(0xFF0D1016))
                )
            )
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "FRAME ${slotIndex + 1}",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                ),
                color = Color.White.copy(alpha = 0.85f)
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                color = Color.White.copy(alpha = 0.50f)
            )
        }
    }
}

/**
 * Clean, integrated borderless Multi-Panel Split Selector HUD (2 / 3 / 4 frames + Top-Down / Left-Right / Grid cards).
 */
@Composable
fun CameraMultiPanelHudBar(
    panelState: MultiPanelState,
    hasFrozenSlots: Boolean = false,
    showAudioMixControl: Boolean = true,
    pinnedRecipes: List<SavedFramePreset> = emptyList(),
    hapticsEnabled: Boolean,
    onSelectLayout: (MultiPanelLayoutStyle) -> Unit,
    onCycleGutter: () -> Unit,
    onResetSplits: () -> Unit,
    onToggleSequentialCapture: () -> Unit = {},
    onClearFrozenSlots: () -> Unit = {},
    onSetDualAudioMix: (Float) -> Unit = {},
    onPinCurrentRecipe: () -> Unit = {},
    onApplyPinnedRecipe: (SavedFramePreset) -> Unit = {},
    onOpenFramesDeck: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    var selectedCountTab by remember(panelState.layout.panelCount) {
        mutableIntStateOf(panelState.layout.panelCount.coerceIn(2, 4))
    }
    val layoutsForTab = remember(selectedCountTab) {
        MultiPanelLayoutStyle.forPanelCount(selectedCountTab)
    }
    val textShadow = Shadow(color = Color.Black.copy(alpha = 0.80f), offset = Offset(0f, 1.5f), blurRadius = 4f)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("camera_multi_panel_hud")
    ) {
        // Row 1: Clean borderless frame-count tabs (2 / 3 / 4 Frames)
        Row(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp)
        ) {
            listOf(2, 3, 4).forEach { count ->
                val active = selectedCountTab == count
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable {
                            KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                            selectedCountTab = count
                            val firstLayout = MultiPanelLayoutStyle.forPanelCount(count).first()
                            if (panelState.layout.panelCount != count) {
                                onSelectLayout(firstLayout)
                            }
                        }
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                        .testTag("dual_panel_count_$count")
                ) {
                    Text(
                        text = "$count FRAMES",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.5.sp,
                            fontWeight = if (active) FontWeight.ExtraBold else FontWeight.SemiBold,
                            letterSpacing = 0.6.sp,
                            shadow = textShadow
                        ),
                        color = if (active) KimoPalette.FocusGold else Color.White.copy(alpha = 0.74f),
                        maxLines = 1,
                        softWrap = false
                    )
                    Box(
                        modifier = Modifier
                            .width(24.dp)
                            .height(2.dp)
                            .background(if (active) KimoPalette.FocusGold else Color.Transparent)
                    )
                }
            }

            Surface(
                onClick = {
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    onOpenFramesDeck()
                },
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFFD71921).copy(alpha = 0.28f),
                border = BorderStroke(0.9.dp, Color(0xFFD71921).copy(alpha = 0.85f)),
                modifier = Modifier.testTag("dual_panel_open_frames_btn")
            ) {
                Text(
                    text = "FRAMES",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, fontWeight = FontWeight.Bold),
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        // Row 2: Quick Collage actions — Sequential Shutter, Clear Frozen, Gap, Even Splits, & Dual Mic Mix
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            item("seq") {
                val seqActive = panelState.sequentialCaptureEnabled
                Surface(
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onToggleSequentialCapture()
                    },
                    shape = RoundedCornerShape(10.dp),
                    color = if (seqActive) KimoPalette.FocusGold else Color.Black.copy(alpha = 0.30f),
                    border = BorderStroke(
                        0.9.dp,
                        if (seqActive) KimoPalette.FocusGold else Color.White.copy(alpha = 0.30f)
                    ),
                    modifier = Modifier.testTag("dual_panel_sequential_btn")
                ) {
                    Text(
                        text = if (seqActive) {
                            "SEQ ${panelState.sequentialNextSlotIndex + 1}/${panelState.layout.panelCount}"
                        } else {
                            "BOOTH SEQ"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = if (seqActive) Color.Black else Color.White,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }
            if (hasFrozenSlots) {
                item("clear") {
                    Surface(
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onClearFrozenSlots()
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFEF4444).copy(alpha = 0.32f),
                        border = BorderStroke(0.9.dp, Color(0xFFEF4444).copy(alpha = 0.78f)),
                        modifier = Modifier.testTag("dual_panel_clear_frozen_btn")
                    ) {
                        Text(
                            text = "CLEAR",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, fontWeight = FontWeight.Bold),
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
            }
            item("gutter") {
                Surface(
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onCycleGutter()
                    },
                    shape = RoundedCornerShape(10.dp),
                    color = Color.Black.copy(alpha = 0.28f),
                    border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.28f)),
                    modifier = Modifier.testTag("dual_panel_gutter_btn")
                ) {
                    Text(
                        text = if (panelState.gutterWidthDp <= 0.5f) "NO GAP" else "GAP ${panelState.gutterWidthDp.roundToInt()}",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, fontWeight = FontWeight.Bold),
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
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
                    color = Color.Black.copy(alpha = 0.28f),
                    border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.28f)),
                    modifier = Modifier.testTag("dual_panel_reset_btn")
                ) {
                    Text(
                        text = "EVEN",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, fontWeight = FontWeight.Bold),
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
            if (showAudioMixControl) {
                item("audio_mix") {
                    val bal = panelState.audioMixBalance
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.Black.copy(alpha = 0.34f))
                            .border(0.8.dp, Color.White.copy(alpha = 0.26f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                            .testTag("dual_panel_audio_mix_bar")
                    ) {
                        listOf(
                            "MAIN" to 0.1f,
                            "50/50" to 0.5f,
                            "VOICE+" to 0.9f
                        ).forEach { (label, target) ->
                            val selected = abs(bal - target) < 0.22f
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 8.5.sp,
                                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium
                                ),
                                color = if (selected) Color.Black else Color.White.copy(alpha = 0.80f),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(if (selected) KimoPalette.FocusGold else Color.Transparent)
                                    .clickable {
                                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                                        onSetDualAudioMix(target)
                                    }
                                    .padding(horizontal = 6.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }
            item("pin_recipe") {
                Surface(
                    onClick = {
                        KimoHaptics.performConfirm(view, hapticsEnabled)
                        onPinCurrentRecipe()
                    },
                    shape = RoundedCornerShape(10.dp),
                    color = KimoPalette.FocusGold.copy(alpha = 0.22f),
                    border = BorderStroke(0.9.dp, KimoPalette.FocusGold.copy(alpha = 0.80f)),
                    modifier = Modifier.testTag("dual_panel_pin_recipe_btn")
                ) {
                    Text(
                        text = "+ PIN",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        ),
                        color = KimoPalette.FocusGold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
            pinnedRecipes.take(2).forEachIndexed { idx, recipe ->
                item(key = "dual_pinned_${recipe.id}") {
                    val active = recipe.multiPanel == panelState
                    Surface(
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onApplyPinnedRecipe(recipe)
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = if (active) KimoPalette.FocusGold else Color.Black.copy(alpha = 0.34f),
                        border = BorderStroke(
                            0.8.dp,
                            if (active) KimoPalette.FocusGold else Color.White.copy(alpha = 0.34f)
                        ),
                        modifier = Modifier.testTag("dual_pinned_recipe_$idx")
                    ) {
                        Text(
                            text = "D${idx + 1} · ${recipe.name.take(8)}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = if (active) Color.Black else Color.White,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        // Row 3: Visual layout style cards with crisp geometric preview diagrams
        LazyRow(
            contentPadding = PaddingValues(horizontal = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items(layoutsForTab, key = { it.name }) { style ->
                val isSelected = panelState.layout == style
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isSelected) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.26f))
                        .border(
                            width = if (isSelected) 1.5.dp else 0.8.dp,
                            color = if (isSelected) KimoPalette.FocusGold else Color.White.copy(alpha = 0.26f),
                            shape = RoundedCornerShape(14.dp)
                        )
                        .clickable {
                            KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                            onSelectLayout(style)
                        }
                        .padding(horizontal = 10.dp, vertical = 7.dp)
                        .testTag("dual_layout_${style.name.lowercase()}")
                ) {
                    MultiPanelMiniDiagram(
                        style = style,
                        tint = if (isSelected) KimoPalette.FocusGold else Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(width = 34.dp, height = 26.dp)
                    )
                    Text(
                        text = style.label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.5.sp,
                            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium
                        ),
                        color = if (isSelected) KimoPalette.FocusGold else Color.White.copy(alpha = 0.82f),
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

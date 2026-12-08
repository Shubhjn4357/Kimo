package com.kimo.feature.camera.presentation.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import java.util.concurrent.atomic.AtomicBoolean
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kimo.core.ui.icons.AppIcons
import com.kimo.design.components.KimoGpuFilteredPreviewFrame
import com.kimo.design.components.cameraEffectToColorGradeSpec
import com.kimo.design.tokens.KimoHaptics
import com.kimo.feature.camera.domain.model.CameraEffectKind
import com.kimo.feature.camera.domain.model.CameraEffectSpec
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Transparent single-finger horizontal swipe layer over the live viewfinder when Effects mode is active.
 * Leaves single taps (tap-to-focus) and multi-touch gestures (pinch-to-zoom) completely unconsumed.
 */
@Composable
fun CameraEffectsViewfinderSwipeLayer(
    effects: List<CameraEffectKind>,
    activeKind: CameraEffectKind,
    hapticsEnabled: Boolean,
    onSelectEffect: (CameraEffectKind) -> Unit,
    modifier: Modifier = Modifier
) {
    if (effects.isEmpty()) return
    val view = LocalView.current
    val haptic = LocalHapticFeedback.current
    val activeIdx = remember(effects, activeKind) {
        effects.indexOf(activeKind).coerceAtLeast(0)
    }
    val latestActiveIdx by rememberUpdatedState(activeIdx)
    val latestOnSelect by rememberUpdatedState(onSelectEffect)
    val latestHaptics by rememberUpdatedState(hapticsEnabled)

    Box(
        modifier = modifier
            .pointerInput(effects.size) {
                val stepPx = 64.dp.toPx().coerceAtLeast(68f)
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var accumDx = 0f
                    val dragChange = awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
                        if (currentEvent.changes.size > 1) return@awaitHorizontalTouchSlopOrCancellation
                        change.consume()
                        accumDx += over
                    }
                    if (dragChange != null) {
                        horizontalDrag(dragChange.id) { change ->
                            if (currentEvent.changes.size > 1) return@horizontalDrag
                            val dx = change.positionChange().x
                            change.consume()
                            accumDx += dx
                            if (abs(accumDx) >= stepPx) {
                                val stepDir = if (accumDx < 0f) 1 else -1
                                accumDx = 0f
                                val nextIdx = (latestActiveIdx + stepDir).coerceIn(0, effects.lastIndex)
                                if (nextIdx != latestActiveIdx) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    KimoHaptics.performSnapTick(view, latestHaptics)
                                    latestOnSelect(effects[nextIdx])
                                }
                            }
                        }
                    }
                }
            }
            .testTag("camera_effects_viewfinder_swipe_layer")
    )
}

/**
 * Backgroundless, center-active horizontal live-preview Effects swipe carousel positioned right
 * above the live Shutter button:
 * - Zero top sort/tab strip and zero dark card container background.
 * - Fixed dead-center selection reticle with spring snap physics, active card scale (1.12f),
 *   dimmed neighbors (alpha = 0.6f), and tactile haptic tick on center crossing.
 * - All effects (including GPU subject-isolated Background Blur) apply instantaneously with zero model prompts.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CameraEffectsSwipeCarousel(
    activeEffect: CameraEffectSpec,
    hapticsEnabled: Boolean,
    liveTileBitmapProvider: () -> ImageBitmap?,
    onSelectEffect: (CameraEffectKind) -> Unit,
    modifier: Modifier = Modifier
) {
    val effects = remember { CameraEffectKind.entries }
    val view = LocalView.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val currentKind = if (activeEffect.enabled) activeEffect.kind else CameraEffectKind.NONE
    val activeIdx = remember(currentKind) { effects.indexOf(currentKind).coerceAtLeast(0) }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = activeIdx)
    val snapFlingBehavior = rememberSnapFlingBehavior(lazyListState = listState)
    val latestCurrentKind by rememberUpdatedState(currentKind)
    val latestOnSelect by rememberUpdatedState(onSelectEffect)
    val latestHaptics by rememberUpdatedState(hapticsEnabled)
    val isProgrammaticScroll = remember { AtomicBoolean(false) }

    fun currentCenteredIndex(): Int {
        val layout = listState.layoutInfo
        val items = layout.visibleItemsInfo
        if (items.isEmpty()) return activeIdx
        val viewportCenter = (layout.viewportStartOffset + layout.viewportEndOffset) / 2
        return items.minByOrNull { info ->
            abs((info.offset + info.size / 2) - viewportCenter)
        }?.index?.coerceIn(0, effects.lastIndex) ?: activeIdx
    }

    LaunchedEffect(listState) {
        snapshotFlow {
            val scrolling = listState.isScrollInProgress
            val centered = currentCenteredIndex()
            scrolling to centered
        }
            .distinctUntilChanged()
            .collect { (scrolling, centered) ->
                if (scrolling && !isProgrammaticScroll.get()) {
                    val targetKind = effects.getOrNull(centered)
                    if (targetKind != null && targetKind != latestCurrentKind) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        KimoHaptics.performSnapTick(view, latestHaptics)
                        latestOnSelect(targetKind)
                    }
                }
            }
    }

    LaunchedEffect(activeIdx) {
        val centered = currentCenteredIndex()
        if (centered != activeIdx) {
            isProgrammaticScroll.set(true)
            try {
                if (abs(centered - activeIdx) > 2) {
                    listState.scrollToItem(activeIdx)
                } else {
                    listState.animateScrollToItem(activeIdx)
                }
            } catch (_: Throwable) {
                // Cancelled cleanly if user grabs carousel mid-animation
            } finally {
                isProgrammaticScroll.set(false)
            }
        }
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Text(
            text = currentKind.label.uppercase(),
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.1.sp,
                shadow = Shadow(
                    color = Color.Black.copy(alpha = 0.78f),
                    offset = Offset(0f, 1.5f),
                    blurRadius = 5f
                )
            ),
            color = if (currentKind != CameraEffectKind.NONE) Color(0xFFFFD60A) else Color.White,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .clickable {
                    val nextIdx = (activeIdx + 1) % effects.size
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    onSelectEffect(effects[nextIdx])
                }
                .padding(horizontal = 10.dp, vertical = 4.dp)
                .testTag("camera_effects_active_pill")
        )

        val cardWidth = 56.dp
        val cardHeight = 70.dp
        BoxWithConstraints(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .height(78.dp)
                .testTag("camera_effects_swipe_carousel")
        ) {
            val sidePadding = ((maxWidth - cardWidth) / 2).coerceAtLeast(0.dp)

            LazyRow(
                state = listState,
                flingBehavior = snapFlingBehavior,
                contentPadding = PaddingValues(horizontal = sidePadding),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(
                    items = effects,
                    key = { _, kind -> kind.name }
                ) { index, kind ->
                    val isSelected = kind == currentKind
                    val gradeSpec = remember(kind) {
                        cameraEffectToColorGradeSpec(kind, intensity = 0.78f)
                    }

                    Box(
                        modifier = Modifier
                            .size(width = cardWidth, height = cardHeight)
                            .graphicsLayer {
                                val s = if (isSelected) 1.0f else 0.90f
                                scaleX = s
                                scaleY = s
                                alpha = if (isSelected) 1f else 0.72f
                            }
                            .clip(RoundedCornerShape(10.dp))
                            .border(
                                width = if (isSelected) 0.dp else 0.75.dp,
                                color = Color.White.copy(alpha = if (isSelected) 0f else 0.22f),
                                shape = RoundedCornerShape(10.dp)
                            )
                            .clickable {
                                if (!isSelected) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    onSelectEffect(kind)
                                } else {
                                    scope.launch {
                                        isProgrammaticScroll.set(true)
                                        try {
                                            listState.animateScrollToItem(index)
                                        } finally {
                                            isProgrammaticScroll.set(false)
                                        }
                                    }
                                }
                            }
                            .testTag("camera_effect_card_${kind.name.lowercase()}")
                    ) {
                        KimoGpuFilteredPreviewFrame(
                            gradeSpec = gradeSpec,
                            contentDescription = "${kind.label} effect preview",
                            liveBitmapProvider = liveTileBitmapProvider,
                            blurRadius = if (kind == CameraEffectKind.BG_BLUR) 4.dp else 0.dp,
                            grainAmount = if (kind == CameraEffectKind.SUBTLE_GRAIN) 0.50f else 0f,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }

            // Snug dead-center selection reticle hugging the full-bleed active effect card
            Box(
                modifier = Modifier
                    .size(width = 58.dp, height = 72.dp)
                    .border(
                        width = 2.dp,
                        color = Color.White,
                        shape = RoundedCornerShape(11.dp)
                    )
                    .border(
                        width = 0.75.dp,
                        color = Color(0xFFFFD60A).copy(alpha = 0.55f),
                        shape = RoundedCornerShape(11.dp)
                    )
                    .testTag("camera_effects_center_reticle")
            )
        }
    }
}

/**
 * Minimal, backgroundless bottom dock below the live Shutter when Effects mode is active:
 * `[ × | floating Strength pill scrubber | ↺ ]` — matches the clean integrated iPhone camera dock.
 */
@Composable
fun CameraEffectsBottomDock(
    activeEffect: CameraEffectSpec,
    sensorUiRotationDeg: Float,
    hapticsEnabled: Boolean,
    onChangeIntensity: (Float) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val haptic = LocalHapticFeedback.current
    val uiRot by animateFloatAsState(
        targetValue = sensorUiRotationDeg,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 360f),
        label = "camera_effects_dock_rot"
    )
    val isEffectActive = activeEffect.enabled && activeEffect.kind != CameraEffectKind.NONE
    var localIntensity by remember { mutableFloatStateOf(activeEffect.intensity) }
    var isDragging by remember { mutableStateOf(false) }

    LaunchedEffect(activeEffect.intensity, activeEffect.kind) {
        if (!isDragging) {
            localIntensity = activeEffect.intensity
        }
    }

    val latestOnChange by rememberUpdatedState(onChangeIntensity)
    val latestHaptics by rememberUpdatedState(hapticsEnabled)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 6.dp)
            .testTag("camera_effects_bottom_dock"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left: Circular Dismiss (×) button
        Surface(
            onClick = {
                KimoHaptics.performSnapTick(view, hapticsEnabled)
                onDismiss()
            },
            shape = CircleShape,
            color = Color.Black.copy(alpha = 0.20f),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.30f)),
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(48.dp)
                .testTag("camera_effects_dismiss")
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                Icon(
                    imageVector = AppIcons.Close,
                    contentDescription = "Close effects selector",
                    tint = Color.White,
                    modifier = Modifier
                        .size(21.dp)
                        .graphicsLayer { rotationZ = uiRot }
                )
            }
        }

        // Center: Sleek translucent Strength pill scrubber when an effect is active
        if (isEffectActive) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = "STRENGTH ${(localIntensity * 100f).roundToInt()}%",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.7.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    color = Color.White.copy(alpha = 0.86f),
                    maxLines = 1,
                    softWrap = false
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .width(148.dp)
                        .height(26.dp)
                        .pointerInput(Unit) {
                            detectTapGestures { offset ->
                                val pad = 11.dp.toPx()
                                val usable = (size.width - pad * 2f).coerceAtLeast(1f)
                                val next = ((offset.x - pad) / usable).coerceIn(0f, 1f)
                                localIntensity = next
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                KimoHaptics.performSnapTick(view, latestHaptics)
                                latestOnChange(next)
                            }
                        }
                        .pointerInput(Unit) {
                            detectHorizontalDragGestures(
                                onDragStart = { isDragging = true },
                                onHorizontalDrag = { change, _ ->
                                    change.consume()
                                    val pad = 11.dp.toPx()
                                    val usable = (size.width - pad * 2f).coerceAtLeast(1f)
                                    val next = ((change.position.x - pad) / usable).coerceIn(0f, 1f)
                                    localIntensity = next
                                    latestOnChange(next)
                                },
                                onDragEnd = {
                                    isDragging = false
                                    latestOnChange(localIntensity)
                                },
                                onDragCancel = {
                                    isDragging = false
                                    latestOnChange(localIntensity)
                                }
                            )
                        }
                        .testTag("camera_effect_intensity_slider")
                ) {
                    Canvas(
                        modifier = Modifier
                            .width(148.dp)
                            .height(20.dp)
                    ) {
                        val h = size.height
                        val r = h / 2f
                        val corner = CornerRadius(r, r)

                        drawRoundRect(
                            color = Color.Black.copy(alpha = 0.26f),
                            topLeft = Offset.Zero,
                            size = size,
                            cornerRadius = corner
                        )
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.24f),
                            topLeft = Offset.Zero,
                            size = size,
                            cornerRadius = corner,
                            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 0.8.dp.toPx())
                        )

                        val frac = localIntensity.coerceIn(0f, 1f)
                        val thumbCenterX = r + frac * (size.width - h).coerceAtLeast(0f)
                        val fillWidth = (thumbCenterX + r).coerceIn(h, size.width)

                        drawRoundRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(Color(0xFF9C7A32), Color(0xFFFFD60A)),
                                startX = 0f,
                                endX = fillWidth
                            ),
                            topLeft = Offset.Zero,
                            size = Size(fillWidth, h),
                            cornerRadius = corner
                        )

                        drawCircle(
                            color = Color.White,
                            radius = r - 1.5.dp.toPx(),
                            center = Offset(thumbCenterX, r)
                        )
                    }
                }
            }
        } else {
            Text(
                text = "SWIPE TO CHOOSE EFFECT",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.85.sp,
                    shadow = Shadow(
                        color = Color.Black.copy(alpha = 0.78f),
                        offset = Offset(0f, 1.5f),
                        blurRadius = 4f
                    )
                ),
                color = Color.White.copy(alpha = 0.82f),
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }

        // Right: Circular Reset (↺) button
        Surface(
            onClick = {
                localIntensity = 0.55f
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                KimoHaptics.performConfirm(view, hapticsEnabled)
                onReset()
            },
            shape = CircleShape,
            color = Color.Black.copy(alpha = 0.20f),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.30f)),
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(48.dp)
                .testTag("camera_effects_reset")
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                Icon(
                    imageVector = AppIcons.Reset,
                    contentDescription = "Reset effect",
                    tint = Color.White,
                    modifier = Modifier
                        .size(21.dp)
                        .graphicsLayer { rotationZ = uiRot }
                )
            }
        }
    }
}

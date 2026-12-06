package com.kimo.feature.camera.presentation.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kimo.design.components.GlassMaterialVariant
import com.kimo.design.components.LiquidGlassSpec
import com.kimo.design.components.kimoLiquidGlassSurface
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoPalette
import com.kimo.feature.camera.domain.model.CameraCaptureMode
import com.kimo.feature.camera.domain.model.CameraFlashMode
import com.kimo.feature.camera.domain.model.CameraQualityConfig
import com.kimo.feature.camera.domain.model.CameraResolution
import com.kimo.feature.camera.domain.model.TimerCountdownMode
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Pure math helper computing the horizontal pixel translation of [modeIndex] inside the
 * centered mode carousel so [activeIndex] is mathematically dead-center (0px offset) when at rest
 * and glides 1:1 with the user's finger during live horizontal dragging.
 */
fun computeCenteredModeOffsetPx(
    modeIndex: Int,
    activeIndex: Int,
    slotWidthPx: Float,
    liveDragPx: Float
): Float = (modeIndex - activeIndex) * slotWidthPx + liveDragPx

/**
 * Resolves the target mode index from a live drag offset in pixels with natural midpoint snapping.
 */
fun resolveDraggedModeIndex(
    activeIndex: Int,
    liveDragPx: Float,
    slotWidthPx: Float,
    modeCount: Int
): Int {
    if (modeCount <= 1 || slotWidthPx <= 0f) return 0
    val fractionalIndex = activeIndex.toFloat() - (liveDragPx / slotWidthPx)
    return fractionalIndex.roundToInt().coerceIn(0, modeCount - 1)
}

/**
 * iPhone-style mathematically centered, continuously live-draggable Camera Mode Capsule
 * (`VIDEO` | `PHOTO` | `SLOW-MO`):
 * - Active mode is ALWAYS dead-center inside the fixed center highlight pill.
 * - Dragging horizontally moves the entire mode strip live 1:1 under the user's finger with
 *   real-time scale/alpha/color focus interpolation, haptic midpoint detents, and spring snap on release.
 * - Long-press opens the unified CameraToolsOptionWindow.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CameraModeCarousel(
    currentMode: CameraCaptureMode,
    maxSlowMoFps: Int,
    quality: CameraQualityConfig,
    supportedResolutions: List<CameraResolution>,
    supportedFps: List<Int>,
    timerMode: TimerCountdownMode,
    hapticsEnabled: Boolean,
    onSelectMode: (CameraCaptureMode) -> Unit,
    onCycleResolution: () -> Unit = {},
    onCycleFps: () -> Unit = {},
    onToggleHorizontalLock: () -> Unit = {},
    onCycleTimer: () -> Unit = {},
    flashMode: CameraFlashMode = CameraFlashMode.OFF,
    supportsHdr: Boolean = false,
    onCycleFlash: () -> Unit = {},
    onToggleGrid: () -> Unit = {},
    onToggleLevel: () -> Unit = {},
    onToggleHdr: () -> Unit = {},
    onToggleAudio: () -> Unit = {},
    onOpenFullSettings: () -> Unit = {},
    onLongPressOpenToolsWindow: (() -> Unit)? = null,
    showInlineToolsWindow: Boolean = true,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val modes = CameraCaptureMode.entries
    val activeIdx = modes.indexOf(currentMode).coerceAtLeast(0)
    val latestActiveIdx by rememberUpdatedState(activeIdx)
    val latestOnSelectMode by rememberUpdatedState(onSelectMode)
    val latestHaptics by rememberUpdatedState(hapticsEnabled)

    val slotWidthDp = 76.dp
    val slotWidthPx = with(density) { slotWidthDp.toPx() }
    val dragOffsetPx = remember { Animatable(0f) }
    var lastHapticPreviewIdx by remember { mutableIntStateOf(activeIdx) }
    var inlineToolsVisible by remember { mutableStateOf(false) }

    // Smoothly spring back to 0 when external selection changes mode
    LaunchedEffect(activeIdx) {
        lastHapticPreviewIdx = activeIdx
        if (abs(dragOffsetPx.value) > 0.5f) {
            dragOffsetPx.animateTo(
                targetValue = 0f,
                animationSpec = spring(dampingRatio = 0.80f, stiffness = 520f)
            )
        }
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
    ) {
        if (showInlineToolsWindow) {
            CameraToolsOptionWindow(
                visible = inlineToolsVisible,
                captureMode = currentMode,
                flashMode = flashMode,
                quality = quality,
                timerMode = timerMode,
                supportedResolutions = supportedResolutions,
                supportedFps = supportedFps,
                supportsHdr = supportsHdr,
                hapticsEnabled = hapticsEnabled,
                onCycleFlash = onCycleFlash,
                onToggleHorizontalLock = onToggleHorizontalLock,
                onCycleTimer = onCycleTimer,
                onCycleResolution = onCycleResolution,
                onCycleFps = onCycleFps,
                onToggleGrid = onToggleGrid,
                onToggleLevel = onToggleLevel,
                onToggleHdr = onToggleHdr,
                onToggleAudio = onToggleAudio,
                onOpenFullSettings = {
                    inlineToolsVisible = false
                    onOpenFullSettings()
                },
                onDismiss = { inlineToolsVisible = false }
            )
        }

        // Centered, Live-Draggable Liquid Glass Mode Capsule
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .width(248.dp)
                .height(38.dp)
                .kimoLiquidGlassSurface(
                    spec = LiquidGlassSpec(
                        variant = GlassMaterialVariant.CLEAR,
                        cornerRadius = 999.dp,
                        tintColor = Color(0xFF141820).copy(alpha = 0.52f),
                        darkBackdrop = true,
                        rimLightStrength = 1.05f
                    ),
                    shape = CircleShape
                )
                .pointerInput(slotWidthPx, modes.size) {
                    detectHorizontalDragGestures(
                        onDragStart = {
                            lastHapticPreviewIdx = latestActiveIdx
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            val curIdx = latestActiveIdx
                            val minDrag = -((modes.lastIndex - curIdx) * slotWidthPx) - slotWidthPx * 0.28f
                            val maxDrag = (curIdx * slotWidthPx) + slotWidthPx * 0.28f
                            val rawNext = dragOffsetPx.value + dragAmount
                            // Gentle rubber-band resistance past ends
                            val bounded = when {
                                rawNext < -((modes.lastIndex - curIdx) * slotWidthPx) -> {
                                    val overscroll = rawNext + (modes.lastIndex - curIdx) * slotWidthPx
                                    -((modes.lastIndex - curIdx) * slotWidthPx) + overscroll * 0.35f
                                }
                                rawNext > curIdx * slotWidthPx -> {
                                    val overscroll = rawNext - curIdx * slotWidthPx
                                    curIdx * slotWidthPx + overscroll * 0.35f
                                }
                                else -> rawNext
                            }.coerceIn(minDrag, maxDrag)

                            scope.launch { dragOffsetPx.snapTo(bounded) }

                            val previewIdx = resolveDraggedModeIndex(curIdx, bounded, slotWidthPx, modes.size)
                            if (previewIdx != lastHapticPreviewIdx) {
                                lastHapticPreviewIdx = previewIdx
                                KimoHaptics.performSnapTick(view, latestHaptics)
                            }
                        },
                        onDragEnd = {
                            val curIdx = latestActiveIdx
                            val targetIdx = resolveDraggedModeIndex(curIdx, dragOffsetPx.value, slotWidthPx, modes.size)
                            val deltaSlots = targetIdx - curIdx
                            scope.launch {
                                if (targetIdx != curIdx) {
                                    // Preserve visual continuity while switching activeIdx so zero jump occurs!
                                    val residualPx = dragOffsetPx.value + deltaSlots * slotWidthPx
                                    KimoHaptics.performSegmentSelect(view, latestHaptics)
                                    latestOnSelectMode(modes[targetIdx])
                                    dragOffsetPx.snapTo(residualPx)
                                }
                                dragOffsetPx.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(dampingRatio = 0.78f, stiffness = 540f)
                                )
                            }
                        },
                        onDragCancel = {
                            scope.launch {
                                dragOffsetPx.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(dampingRatio = 0.80f, stiffness = 500f)
                                )
                            }
                        }
                    )
                }
                .testTag("camera_capture_mode_strip")
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.clip(CircleShape)
            ) {
                // Fixed dead-center Liquid Glass spotlight pill (sized generously for SLOW-MO / STUDIO / ACTION)
                Box(
                    modifier = Modifier
                        .width(82.dp)
                        .height(30.dp)
                        .kimoLiquidGlassSurface(
                            spec = LiquidGlassSpec(
                                variant = GlassMaterialVariant.TINTED,
                                cornerRadius = 999.dp,
                                tintColor = Color.White.copy(alpha = 0.22f),
                                darkBackdrop = true,
                                interactive = false,
                                rimLightStrength = 1.20f
                            ),
                            shape = CircleShape
                        )
                )

                val currentLiveDragPx = dragOffsetPx.value
                modes.forEachIndexed { idx, mode ->
                    val offsetX = computeCenteredModeOffsetPx(
                        modeIndex = idx,
                        activeIndex = activeIdx,
                        slotWidthPx = slotWidthPx,
                        liveDragPx = currentLiveDragPx
                    )
                    val distFromCenter = (abs(offsetX) / slotWidthPx).coerceIn(0f, 2f)
                    val focusWeight = (1f - distFromCenter).coerceIn(0f, 1f)
                    val edgeFade = if (distFromCenter > 1.15f) {
                        (1f - (distFromCenter - 1.15f) / 0.65f).coerceIn(0f, 1f)
                    } else 1f
                    val itemScale = 0.88f + 0.12f * focusWeight
                    val itemAlpha = ((0.44f + 0.56f * focusWeight) * edgeFade).coerceIn(0f, 1f)
                    val labelColor = lerp(Color.White.copy(alpha = 0.86f), KimoPalette.FocusGold, focusWeight)

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .width(slotWidthDp)
                            .height(34.dp)
                            .graphicsLayer {
                                translationX = offsetX
                                scaleX = itemScale
                                scaleY = itemScale
                                alpha = itemAlpha
                            }
                            .clip(CircleShape)
                            .combinedClickable(
                                onClick = {
                                    if (mode != currentMode) {
                                        val deltaSlots = idx - activeIdx
                                        KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                                        scope.launch {
                                            onSelectMode(mode)
                                            dragOffsetPx.snapTo(deltaSlots * slotWidthPx)
                                            dragOffsetPx.animateTo(
                                                targetValue = 0f,
                                                animationSpec = spring(dampingRatio = 0.80f, stiffness = 520f)
                                            )
                                        }
                                    }
                                },
                                onLongClick = {
                                    KimoHaptics.performConfirm(view, hapticsEnabled)
                                    if (onLongPressOpenToolsWindow != null) {
                                        onLongPressOpenToolsWindow()
                                    } else {
                                        inlineToolsVisible = !inlineToolsVisible
                                    }
                                }
                            )
                            .testTag("camera_mode_${mode.name.lowercase()}")
                    ) {
                        Text(
                            text = mode.label.uppercase(),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                letterSpacing = 0.5.sp
                            ),
                            fontWeight = if (focusWeight > 0.55f) FontWeight.ExtraBold else FontWeight.SemiBold,
                            color = labelColor,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

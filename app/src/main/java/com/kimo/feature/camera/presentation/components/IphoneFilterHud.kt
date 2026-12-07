package com.kimo.feature.camera.presentation.components

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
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
import com.kimo.design.components.cameraFilterToColorGradeSpec
import com.kimo.design.tokens.KimoHaptics
import com.kimo.feature.camera.domain.model.CameraFilterCatalog
import com.kimo.feature.camera.domain.model.CameraFilterCategory
import com.kimo.feature.camera.domain.model.CameraFilterPreset
import com.kimo.feature.camera.domain.model.PhotographicStylePadConfig
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Shared live drag state connecting the top `TONE / COLOR / PALETTE` telemetry pill,
 * the square iPhone Dot-Matrix Style Pad, and the bottom Palette pill scrubber.
 * Mutates only Compose float states inside leaf composables so dragging runs at 60fps
 * with zero CameraScreen or CameraPreview recompositions.
 */
@Stable
class IphoneFilterLiveDragState(
    initialTone: Float,
    initialColor: Float,
    initialPalette: Float,
    initialSkinProtection: Float
) {
    var tone by mutableFloatStateOf(initialTone)
    var color by mutableFloatStateOf(initialColor)
    var palette by mutableFloatStateOf(initialPalette)
    var skinProtection by mutableFloatStateOf(initialSkinProtection)
    var isDraggingPad by mutableStateOf(false)
    var isDraggingPalette by mutableStateOf(false)

    fun syncFromState(
        style: PhotographicStylePadConfig,
        filterIntensity: Float
    ) {
        if (!isDraggingPad) {
            tone = style.tone
            color = style.color
            skinProtection = style.skinProtection
        }
        if (!isDraggingPalette) {
            palette = filterIntensity
        }
    }
}

@Composable
fun rememberIphoneFilterLiveDragState(
    style: PhotographicStylePadConfig,
    filterIntensity: Float
): IphoneFilterLiveDragState {
    val dragState = remember {
        IphoneFilterLiveDragState(
            initialTone = style.tone,
            initialColor = style.color,
            initialPalette = filterIntensity,
            initialSkinProtection = style.skinProtection
        )
    }
    LaunchedEffect(style.tone, style.color, style.skinProtection, filterIntensity) {
        dragState.syncFromState(style, filterIntensity)
    }
    return dragState
}

internal fun iphoneGroupHeaderForPreset(preset: CameraFilterPreset): String = when (preset.category) {
    CameraFilterCategory.NATURAL,
    CameraFilterCategory.WARM,
    CameraFilterCategory.COOL,
    CameraFilterCategory.PORTRAIT -> "UNDERTONES"
    CameraFilterCategory.CINEMATIC -> "CINEMATIC"
    CameraFilterCategory.VINTAGE -> "VINTAGE"
    CameraFilterCategory.BLACK_AND_WHITE -> "MONOCHROME"
    CameraFilterCategory.TRAVEL -> "TRAVEL"
    CameraFilterCategory.NIGHT -> "NIGHT"
    CameraFilterCategory.PROFESSIONAL -> "PRO STYLES"
}

/**
 * Top telemetry header pill (`TONE -58   COLOR 90   PALETTE 100`) plus subtle viewfinder
 * group pill (`UNDERTONES` / style group) matching the integrated iPhone Photographic Styles HUD.
 */
@Composable
fun IphoneStyleTelemetryHeader(
    dragState: IphoneFilterLiveDragState,
    activePreset: CameraFilterPreset,
    hapticsEnabled: Boolean = true,
    onReset: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val toneInt = (dragState.tone * 100f).roundToInt().coerceIn(-100, 100)
    val colorInt = (dragState.color * 100f).roundToInt().coerceIn(-100, 100)
    val paletteInt = (dragState.palette * 100f).roundToInt().coerceIn(0, 100)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = Color(0xE8141416),
            border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.08f)),
            modifier = Modifier.testTag("iphone_filter_telemetry_pill")
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                TelemetryMetricItem(label = "TONE", value = "$toneInt")
                TelemetryMetricItem(label = "COLOR", value = "$colorInt")
                TelemetryMetricItem(label = "PALETTE", value = "$paletteInt")
                if (onReset != null) {
                    Text(
                        text = "↺",
                        color = Color(0xFFFACC15),
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable {
                                if (hapticsEnabled) {
                                    runCatching { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
                                }
                                dragState.tone = 0f
                                dragState.color = 0f
                                dragState.palette = 1f
                                onReset()
                            }
                            .padding(horizontal = 4.dp, vertical = 1.dp)
                            .testTag("iphone_filter_telemetry_reset")
                    )
                }
            }
        }

        Surface(
            shape = CircleShape,
            color = Color.Black.copy(alpha = 0.54f),
            border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.10f)),
            modifier = Modifier.testTag("iphone_filter_category_pill")
        ) {
            Text(
                text = iphoneGroupHeaderForPreset(activePreset),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.9.sp
                ),
                color = Color.White.copy(alpha = 0.94f),
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun TelemetryMetricItem(
    label: String,
    value: String
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.5.sp
            ),
            color = Color.White.copy(alpha = 0.58f),
            maxLines = 1,
            softWrap = false
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum"
            ),
            color = Color.White,
            maxLines = 1,
            softWrap = false
        )
    }
}

/**
 * Lower-viewfinder style title pill (`GOLD`, `TEAL & AMBER`, etc.) paired with a backgroundless,
 * center-active horizontal live-preview filter card carousel positioned cleanly above the Shutter.
 * Dragging/swiping snaps live miniature cards into the fixed center reticle with spring physics
 * and subtle haptic ticks — zero category chips and zero dark container clutter.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun IphoneFilterViewfinderIndicator(
    presets: List<CameraFilterPreset>,
    activePresetId: String,
    hapticsEnabled: Boolean,
    onSelectPreset: (String) -> Unit,
    liveTileBitmapProvider: () -> ImageBitmap? = { null },
    modifier: Modifier = Modifier
) {
    if (presets.isEmpty()) return
    val view = LocalView.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val activeIdx = remember(presets, activePresetId) {
        presets.indexOfFirst { it.id == activePresetId }.coerceAtLeast(0)
    }
    val activePreset = presets[activeIdx]
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = activeIdx)
    val snapFlingBehavior = rememberSnapFlingBehavior(lazyListState = listState)
    val latestActiveId by rememberUpdatedState(activePresetId)
    val latestOnSelect by rememberUpdatedState(onSelectPreset)
    val latestHaptics by rememberUpdatedState(hapticsEnabled)

    // Detect which card sits closest to the viewport center during swipe/fling
    val centeredIdx by remember(presets) {
        derivedStateOf {
            val layout = listState.layoutInfo
            val items = layout.visibleItemsInfo
            if (items.isEmpty()) {
                activeIdx
            } else {
                val viewportCenter = (layout.viewportStartOffset + layout.viewportEndOffset) / 2
                items.minByOrNull { info ->
                    abs((info.offset + info.size / 2) - viewportCenter)
                }?.index?.coerceIn(0, presets.lastIndex) ?: activeIdx
            }
        }
    }

    // Apply filter live with a tactile tick whenever a dragged/flung card crosses the center reticle
    LaunchedEffect(centeredIdx, listState.isScrollInProgress) {
        if (listState.isScrollInProgress) {
            val targetPreset = presets.getOrNull(centeredIdx)
            if (targetPreset != null && targetPreset.id != latestActiveId) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                KimoHaptics.performSnapTick(view, latestHaptics)
                latestOnSelect(targetPreset.id)
            }
        }
    }

    // Keep carousel aligned whenever selection changes from viewfinder swipe or Reset button
    LaunchedEffect(activeIdx) {
        if (!listState.isScrollInProgress && centeredIdx != activeIdx) {
            runCatching { listState.animateScrollToItem(activeIdx) }
        }
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Surface(
            onClick = {
                val nextIdx = (activeIdx + 1) % presets.size
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                KimoHaptics.performSnapTick(view, hapticsEnabled)
                onSelectPreset(presets[nextIdx].id)
                scope.launch { runCatching { listState.animateScrollToItem(nextIdx) } }
            },
            shape = RoundedCornerShape(8.dp),
            color = Color.Black.copy(alpha = 0.56f),
            border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.14f)),
            modifier = Modifier.testTag("iphone_filter_preset_pill")
        ) {
            Text(
                text = activePreset.name.uppercase(),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.9.sp
                ),
                color = Color.White,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )
        }

        // Backgroundless center-active live preview card strip
        val cardWidth = 50.dp
        val cardHeight = 56.dp
        BoxWithConstraints(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .height(70.dp)
                .testTag("iphone_filter_card_carousel")
        ) {
            val sidePadding = ((maxWidth - cardWidth) / 2).coerceAtLeast(0.dp)

            LazyRow(
                state = listState,
                flingBehavior = snapFlingBehavior,
                contentPadding = PaddingValues(horizontal = sidePadding),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(
                    items = presets,
                    key = { _, preset -> preset.id }
                ) { index, preset ->
                    val isSelected = preset.id == activePresetId
                    val tileScale by animateFloatAsState(
                        targetValue = if (isSelected) 1.12f else 0.94f,
                        animationSpec = spring(dampingRatio = 0.78f, stiffness = 460f),
                        label = "iphone_filter_card_scale_$index"
                    )
                    val tileAlpha by animateFloatAsState(
                        targetValue = if (isSelected) 1f else 0.60f,
                        animationSpec = spring(dampingRatio = 0.85f, stiffness = 420f),
                        label = "iphone_filter_card_alpha_$index"
                    )
                    val gradeSpec = remember(preset.id) {
                        cameraFilterToColorGradeSpec(preset, intensity = 0.92f)
                    }

                    Box(
                        modifier = Modifier
                            .size(width = cardWidth, height = cardHeight)
                            .graphicsLayer {
                                scaleX = tileScale
                                scaleY = tileScale
                                alpha = tileAlpha
                            }
                            .clip(RoundedCornerShape(10.dp))
                            .border(
                                width = if (isSelected) 1.dp else 0.75.dp,
                                color = Color.White.copy(alpha = if (isSelected) 0.35f else 0.18f),
                                shape = RoundedCornerShape(10.dp)
                            )
                            .clickable {
                                if (!isSelected) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    onSelectPreset(preset.id)
                                }
                                scope.launch { runCatching { listState.animateScrollToItem(index) } }
                            }
                            .testTag("iphone_filter_card_${preset.id}")
                    ) {
                        KimoGpuFilteredPreviewFrame(
                            gradeSpec = gradeSpec,
                            contentDescription = "${preset.name} filter preview",
                            liveBitmapProvider = liveTileBitmapProvider,
                            accentHintColor = Color(preset.previewSwatchHex),
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }

            // Fixed dead-center selection reticle framing the active live preview card
            Box(
                modifier = Modifier
                    .size(width = 60.dp, height = 66.dp)
                    .border(
                        width = 2.dp,
                        color = Color.White,
                        shape = RoundedCornerShape(13.dp)
                    )
                    .border(
                        width = 0.75.dp,
                        color = Color(0xFFFFD60A).copy(alpha = 0.55f),
                        shape = RoundedCornerShape(13.dp)
                    )
                    .testTag("iphone_filter_center_reticle")
            )
        }
    }
}

/**
 * Transparent single-finger horizontal swipe detector over the viewfinder when iPhone Filter HUD is open.
 * Leaves single taps (tap-to-focus) and multi-touch gestures (pinch-to-zoom) completely unconsumed.
 */
@Composable
fun IphoneFilterViewfinderSwipeLayer(
    presets: List<CameraFilterPreset>,
    activePresetId: String,
    hapticsEnabled: Boolean,
    onSelectPreset: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (presets.isEmpty()) return
    val view = LocalView.current
    val haptic = LocalHapticFeedback.current
    val activeIdx = remember(presets, activePresetId) {
        presets.indexOfFirst { it.id == activePresetId }.coerceAtLeast(0)
    }
    val latestActiveIdx by rememberUpdatedState(activeIdx)
    val latestOnSelect by rememberUpdatedState(onSelectPreset)
    val latestHaptics by rememberUpdatedState(hapticsEnabled)

    Box(
        modifier = modifier
            .pointerInput(presets.size) {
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
                                val nextIdx = (latestActiveIdx + stepDir).coerceIn(0, presets.lastIndex)
                                if (nextIdx != latestActiveIdx) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    KimoHaptics.performSnapTick(view, latestHaptics)
                                    latestOnSelect(presets[nextIdx].id)
                                }
                            }
                        }
                    }
                }
            }
            .testTag("iphone_filter_viewfinder_swipe_layer")
    )
}

/**
 * Integrated iPhone Photographic Style Bottom Control Dock:
 * - Left: Circular `×` Dismiss button (only inner icon rotates with sensor orientation)
 * - Center: 124.dp rounded-square 9×9 Dot-Matrix Pad (Tone Y × Color X) + 124.dp Palette pill scrubber below it
 * - Right: Circular `↺` Reset button (only inner icon rotates with sensor orientation)
 */
@Composable
fun IphoneFilterBottomDock(
    dragState: IphoneFilterLiveDragState,
    activePreset: CameraFilterPreset,
    sensorUiRotationDeg: Float,
    hapticsEnabled: Boolean,
    onLiveDragStyle: (tone: Float, color: Float, skinProtection: Float) -> Unit,
    onCommitStyle: (tone: Float, color: Float, skinProtection: Float) -> Unit,
    onLiveDragPalette: (Float) -> Unit,
    onCommitPalette: (Float) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val haptic = LocalHapticFeedback.current
    val uiRot by animateFloatAsState(
        targetValue = sensorUiRotationDeg,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 360f),
        label = "iphone_filter_dock_rot"
    )
    val accentTint = remember(activePreset.id) {
        if (activePreset.id == CameraFilterCatalog.NONE.id) {
            Color(0xFFC98B2E)
        } else {
            lerp(Color(activePreset.previewSwatchHex), Color(0xFFD69A3A), 0.35f)
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 6.dp)
            .testTag("iphone_filter_bottom_dock"),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left: Circular Dismiss (×) button
        IphoneCircularDockIconButton(
            icon = AppIcons.Close,
            contentDescription = "Close filter controls",
            iconRotationDeg = uiRot,
            testTag = "camera_filter_dismiss",
            onClick = {
                KimoHaptics.performSnapTick(view, hapticsEnabled)
                onDismiss()
            }
        )

        // Center: Square Dot-Matrix Pad + Palette Pill Scrubber
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            IphoneDotMatrixStylePad(
                dragState = dragState,
                accentColor = accentTint,
                hapticsEnabled = hapticsEnabled,
                onLiveDrag = onLiveDragStyle,
                onCommit = onCommitStyle
            )

            IphonePalettePillScrubber(
                dragState = dragState,
                accentColor = accentTint,
                hapticsEnabled = hapticsEnabled,
                onLiveDrag = onLiveDragPalette,
                onCommit = onCommitPalette
            )
        }

        // Right: Circular Reset (↺) button
        IphoneCircularDockIconButton(
            icon = AppIcons.Reset,
            contentDescription = "Reset filter and style adjustments",
            iconRotationDeg = uiRot,
            testTag = "camera_filter_reset",
            onClick = {
                dragState.tone = 0f
                dragState.color = 0f
                dragState.palette = 0.85f
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                KimoHaptics.performConfirm(view, hapticsEnabled)
                onLiveDragStyle(0f, 0f, dragState.skinProtection)
                onReset()
            }
        )
    }
}

@Composable
private fun IphoneCircularDockIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    iconRotationDeg: Float,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = Color(0xFF1F1F22),
        border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.08f)),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(48.dp)
            .testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = Color.White,
                modifier = Modifier
                    .size(21.dp)
                    .graphicsLayer { rotationZ = iconRotationDeg }
            )
        }
    }
}

/**
 * Exact 124.dp rounded-square iPhone Photographic Style Dot-Matrix Pad:
 * - Warm dynamic radial glow behind the active zone
 * - 9×9 radial proximity dot grid with illuminated crosshair row/column leading to the active puck
 * - Neutral center reference dot + crisp white active puck
 * - Magnetic 0.08f zero detent with haptic tick, zero parent recomposition during drag
 */
@Composable
private fun IphoneDotMatrixStylePad(
    dragState: IphoneFilterLiveDragState,
    accentColor: Color,
    hapticsEnabled: Boolean,
    onLiveDrag: (tone: Float, color: Float, skinProtection: Float) -> Unit,
    onCommit: (tone: Float, color: Float, skinProtection: Float) -> Unit
) {
    val view = LocalView.current
    val haptic = LocalHapticFeedback.current
    val latestOnLiveDrag by rememberUpdatedState(onLiveDrag)
    val latestOnCommit by rememberUpdatedState(onCommit)
    val latestHaptics by rememberUpdatedState(hapticsEnabled)

    Box(
        modifier = Modifier
            .size(124.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(Color(0xFF191817))
            .border(0.75.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(22.dp))
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val w = size.width.coerceAtLeast(1).toFloat()
                    val h = size.height.coerceAtLeast(1).toFloat()
                    val rawX = ((offset.x / w) * 2f - 1f).coerceIn(-1f, 1f)
                    val rawY = (1f - (offset.y / h) * 2f).coerceIn(-1f, 1f)
                    val cx = if (abs(rawX) < 0.06f) 0f else rawX
                    val cy = if (abs(rawY) < 0.06f) 0f else rawY
                    dragState.color = cx
                    dragState.tone = cy
                    if (latestHaptics) {
                        runCatching { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
                    }
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    latestOnLiveDrag(cy, cx, dragState.skinProtection)
                    latestOnCommit(cy, cx, dragState.skinProtection)
                }
            }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = {
                        dragState.isDraggingPad = true
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        val w = size.width.coerceAtLeast(1).toFloat()
                        val h = size.height.coerceAtLeast(1).toFloat()
                        val rawX = ((change.position.x / w) * 2f - 1f).coerceIn(-1f, 1f)
                        val rawY = (1f - (change.position.y / h) * 2f).coerceIn(-1f, 1f)
                        // Subtle independent magnetic snap (~6% width) when crossing X=0 or Y=0 center axes
                        val snapThreshold = 0.06f
                        val snappedX = if (abs(rawX) < snapThreshold) 0f else rawX
                        val snappedY = if (abs(rawY) < snapThreshold) 0f else rawY
                        val crossedX = dragState.color != 0f && snappedX == 0f
                        val crossedY = dragState.tone != 0f && snappedY == 0f
                        if ((crossedX || crossedY) && latestHaptics) {
                            runCatching { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        dragState.color = snappedX
                        dragState.tone = snappedY
                        latestOnLiveDrag(snappedY, snappedX, dragState.skinProtection)
                    },
                    onDragEnd = {
                        dragState.isDraggingPad = false
                        latestOnCommit(dragState.tone, dragState.color, dragState.skinProtection)
                    },
                    onDragCancel = {
                        dragState.isDraggingPad = false
                        latestOnCommit(dragState.tone, dragState.color, dragState.skinProtection)
                    }
                )
            }
            .testTag("camera_style_pad_surface")
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val gridCount = 9
            val inset = 13.dp.toPx()
            val innerW = (size.width - inset * 2f).coerceAtLeast(1f)
            val innerH = (size.height - inset * 2f).coerceAtLeast(1f)

            val normX = ((dragState.color + 1f) * 0.5f).coerceIn(0f, 1f)
            val normY = ((1f - dragState.tone) * 0.5f).coerceIn(0f, 1f)
            val px = inset + normX * innerW
            val py = inset + normY * innerH

            // Soft iPhone ambient top-corner warm gradient + directional radial glow around active puck
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.24f),
                        accentColor.copy(alpha = 0.42f),
                        Color(0xFF141210)
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(size.width * 0.4f, size.height)
                )
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        accentColor.copy(alpha = 0.48f),
                        accentColor.copy(alpha = 0.14f),
                        Color.Transparent
                    ),
                    center = Offset(px, (py * 0.65f).coerceAtLeast(inset)),
                    radius = size.width * 0.82f
                ),
                radius = size.width * 0.82f,
                center = Offset(px, (py * 0.65f).coerceAtLeast(inset))
            )

            val activeColF = normX * (gridCount - 1)
            val activeRowF = normY * (gridCount - 1)
            val influenceRadius = 38.dp.toPx()
            val baseDotR = 1.15.dp.toPx()
            val maxDotR = 2.15.dp.toPx()

            for (r in 0 until gridCount) {
                val dy = inset + innerH * (r.toFloat() / (gridCount - 1))
                val onActiveRow = abs(r - activeRowF) < 0.65f
                for (c in 0 until gridCount) {
                    val dx = inset + innerW * (c.toFloat() / (gridCount - 1))
                    val onActiveCol = abs(c - activeColF) < 0.65f
                    val dist = hypot(dx - px, dy - py)
                    val radial = (1f - (dist / influenceRadius)).coerceIn(0f, 1f)
                    val isCenter = (r == gridCount / 2 && c == gridCount / 2)

                    val crosshairBoost = when {
                        onActiveRow && dx <= px + 2f -> 0.68f
                        onActiveCol && dy <= py + 2f -> 0.56f
                        onActiveRow || onActiveCol -> 0.26f
                        else -> 0f
                    }
                    val strength = maxOf(radial, crosshairBoost)
                    val radius = when {
                        isCenter -> 2.1.dp.toPx()
                        else -> baseDotR + (maxDotR - baseDotR) * strength
                    }
                    val alpha = when {
                        isCenter -> 0.55f
                        else -> (0.24f + 0.72f * strength).coerceIn(0.24f, 0.96f)
                    }
                    val dotColor = if (onActiveRow || radial > 0.45f) {
                        Color.White.copy(alpha = alpha)
                    } else if (onActiveCol) {
                        lerp(Color.White, accentColor, 0.35f).copy(alpha = alpha)
                    } else {
                        Color.White.copy(alpha = alpha * 0.78f)
                    }
                    drawCircle(
                        color = dotColor,
                        radius = radius,
                        center = Offset(dx, dy)
                    )
                }
            }

            // Crisp floating iPhone white active puck
            drawCircle(
                color = Color.White.copy(alpha = 0.22f),
                radius = 7.8.dp.toPx(),
                center = Offset(px, py)
            )
            drawCircle(
                color = Color.White,
                radius = 4.8.dp.toPx(),
                center = Offset(px, py)
            )
        }
    }
}

/**
 * Exact 124.dp × 22.dp iPhone PALETTE horizontal pill scrubber right below the square dot-matrix pad.
 * Controls filter/palette intensity (0..100) smoothly with zero parent recompositions during drag.
 */
@Composable
private fun IphonePalettePillScrubber(
    dragState: IphoneFilterLiveDragState,
    accentColor: Color,
    hapticsEnabled: Boolean,
    onLiveDrag: (Float) -> Unit,
    onCommit: (Float) -> Unit
) {
    val view = LocalView.current
    val haptic = LocalHapticFeedback.current
    val latestOnLiveDrag by rememberUpdatedState(onLiveDrag)
    val latestOnCommit by rememberUpdatedState(onCommit)
    val latestHaptics by rememberUpdatedState(hapticsEnabled)

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .width(124.dp)
            .height(26.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val pad = 11.dp.toPx()
                    val usable = (size.width - pad * 2f).coerceAtLeast(1f)
                    val next = ((offset.x - pad) / usable).coerceIn(0f, 1f)
                    dragState.palette = next
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    KimoHaptics.performSnapTick(view, latestHaptics)
                    latestOnLiveDrag(next)
                    latestOnCommit(next)
                }
            }
            .pointerInput(Unit) {
                var lastDetent = -1
                detectHorizontalDragGestures(
                    onDragStart = {
                        dragState.isDraggingPalette = true
                        lastDetent = (dragState.palette * 2f).roundToInt()
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val pad = 11.dp.toPx()
                        val usable = (size.width - pad * 2f).coerceAtLeast(1f)
                        val next = ((change.position.x - pad) / usable).coerceIn(0f, 1f)
                        val detent = when {
                            next <= 0.02f -> 0
                            abs(next - 0.5f) <= 0.025f -> 1
                            next >= 0.98f -> 2
                            else -> -1
                        }
                        if (detent != -1 && detent != lastDetent) {
                            lastDetent = detent
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            KimoHaptics.performSnapTick(view, latestHaptics)
                        } else if (detent == -1) {
                            lastDetent = -1
                        }
                        dragState.palette = next
                        latestOnLiveDrag(next)
                    },
                    onDragEnd = {
                        dragState.isDraggingPalette = false
                        latestOnCommit(dragState.palette)
                    },
                    onDragCancel = {
                        dragState.isDraggingPalette = false
                        latestOnCommit(dragState.palette)
                    }
                )
            }
            .testTag("camera_filter_palette_slider")
    ) {
        Canvas(
            modifier = Modifier
                .width(124.dp)
                .height(20.dp)
        ) {
            val h = size.height
            val r = h / 2f
            val corner = CornerRadius(r, r)

            // Translucent dark track
            drawRoundRect(
                color = Color(0xFF282624),
                topLeft = Offset.Zero,
                size = size,
                cornerRadius = corner
            )

            val frac = dragState.palette.coerceIn(0f, 1f)
            val thumbCenterX = r + frac * (size.width - h).coerceAtLeast(0f)
            val fillWidth = (thumbCenterX + r).coerceIn(h, size.width)

            // Warm tinted fill capsule
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        lerp(Color(0xFF7B6B4F), accentColor, 0.45f),
                        lerp(accentColor, Color(0xFFDF9B38), 0.35f)
                    ),
                    startX = 0f,
                    endX = fillWidth
                ),
                topLeft = Offset.Zero,
                size = Size(fillWidth, h),
                cornerRadius = corner
            )

            // Crisp white circular thumb knob on the fill edge
            drawCircle(
                color = Color.White,
                radius = r - 1.5.dp.toPx(),
                center = Offset(thumbCenterX, r)
            )
        }
    }
}

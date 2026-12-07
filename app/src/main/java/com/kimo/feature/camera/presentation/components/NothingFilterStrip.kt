package com.kimo.feature.camera.presentation.components

import android.net.Uri
import android.view.HapticFeedbackConstants
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kimo.core.ui.icons.AppIcons
import com.kimo.design.components.KimoGpuFilteredPreviewFrame
import com.kimo.design.tokens.JetBrainsMonoFontFamily
import com.kimo.design.tokens.KimoHaptics
import com.kimo.feature.camera.effects.CameraLiveGlSurfaceProcessor
import com.kimo.feature.camera.effects.NothingFilterPreset
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private val NothingAccentRed = Color(0xFFD71921)

/**
 * Nothing Phone Camera-style Live Full-Width Horizontal 3D LUT Card Carousel.
 *
 * Renders bold portrait live-camera preview cards spanning the viewfinder with smooth center
 * snap-scrolling, parallax depth scaling, signature Nothing Red framing + dot indicator, and an
 * integrated `+ IMPORT .CUBE` card right inside the horizontal deck.
 *
 * Every built-in AND custom `.cube` LUT card renders real-time graded camera previews backed by
 * [liveTileBitmapProvider] + [CameraLiveGlSurfaceProcessor.cubeLutAtlas] so previews never appear blank.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NothingLiveFilterStrip(
    presets: List<NothingFilterPreset>,
    activeSlot: Int,
    lutIntensity: Float,
    glProcessor: CameraLiveGlSurfaceProcessor?,
    hapticsEnabled: Boolean = true,
    liveTileBitmapProvider: () -> ImageBitmap? = { null },
    onSelectSlot: (Int) -> Unit,
    onChangeIntensity: (Float) -> Unit,
    onImportCubeUri: (Uri) -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val cubePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportCubeUri(uri)
    }

    val cardWidthDp = 152.dp
    val cardHeightDp = 204.dp
    val cardGapDp = 14.dp

    val initialIdx = remember(presets) {
        presets.indexOfFirst { it.atlasSlot == activeSlot }.coerceAtLeast(0)
    }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialIdx)
    val snapFling = rememberSnapFlingBehavior(lazyListState = listState)

    val latestPresets by rememberUpdatedState(presets)
    val latestActiveSlot by rememberUpdatedState(activeSlot)
    val latestOnSelectSlot by rememberUpdatedState(onSelectSlot)
    val latestHaptics by rememberUpdatedState(hapticsEnabled)

    // Compute dead-center visible preset index for instant snap selection + parallax scaling
    val centeredIndex by remember(listState) {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val visible = layoutInfo.visibleItemsInfo
            if (visible.isEmpty()) return@derivedStateOf initialIdx
            val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2
            visible.minByOrNull { item ->
                abs((item.offset + item.size / 2) - viewportCenter)
            }?.index ?: initialIdx
        }
    }

    var lastSnappedIndex by remember { mutableIntStateOf(initialIdx) }
    var programmaticScrollTarget by remember { mutableIntStateOf(-1) }

    LaunchedEffect(listState) {
        snapshotFlow { centeredIndex to listState.isScrollInProgress }
            .distinctUntilChanged()
            .collect { (idx, inProgress) ->
                val list = latestPresets
                if (inProgress && programmaticScrollTarget < 0 && idx != lastSnappedIndex && idx in list.indices) {
                    lastSnappedIndex = idx
                    val targetSlot = list[idx].atlasSlot
                    if (targetSlot != latestActiveSlot) {
                        if (latestHaptics) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            runCatching { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
                        }
                        latestOnSelectSlot(targetSlot)
                    }
                }
            }
    }

    // Keep active card centered when activeSlot changes externally or after importing a .cube LUT
    LaunchedEffect(activeSlot, presets.size) {
        val targetIdx = presets.indexOfFirst { it.atlasSlot == activeSlot }
        if (targetIdx >= 0 && targetIdx != centeredIndex && !listState.isScrollInProgress) {
            lastSnappedIndex = targetIdx
            programmaticScrollTarget = targetIdx
            try {
                listState.animateScrollToItem(targetIdx)
            } finally {
                programmaticScrollTarget = -1
            }
        }
    }

    // Pull latest live camera preview bitmap once per frame for all visible cards
    val liveBitmap = liveTileBitmapProvider()

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(cardHeightDp + 24.dp)
            .testTag("nothing_lut_strip")
    ) {
        val sidePadDp = ((maxWidth - cardWidthDp) / 2f).coerceAtLeast(16.dp)

        LazyRow(
            state = listState,
            flingBehavior = snapFling,
            contentPadding = PaddingValues(horizontal = sidePadDp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(cardGapDp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxSize()
        ) {
            itemsIndexed(
                items = presets,
                key = { _, item -> "${item.id}_${item.atlasSlot}" }
            ) { index, preset ->
                val isSelected = preset.atlasSlot == activeSlot
                val isCentered = index == centeredIndex

                val cardScale by animateFloatAsState(
                    targetValue = if (isSelected || isCentered) 1.0f else 0.86f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMedium
                    ),
                    label = "nothing_card_scale_${preset.id}"
                )
                val cardAlpha by animateFloatAsState(
                    targetValue = if (isSelected || isCentered) 1.0f else 0.60f,
                    animationSpec = tween(160),
                    label = "nothing_card_alpha_${preset.id}"
                )

                // Exact 3D LUT bitmap preview for custom imported .cube slots
                val customGradedBitmap = remember(liveBitmap, preset.isCustomCube, preset.atlasSlot, glProcessor) {
                    if (preset.isCustomCube && liveBitmap != null && glProcessor != null) {
                        runCatching {
                            glProcessor.cubeLutAtlas
                                .applyCustomSlotToBitmap(preset.atlasSlot, liveBitmap.asAndroidBitmap())
                                ?.asImageBitmap()
                        }.getOrNull()
                    } else {
                        null
                    }
                }

                Box(
                    modifier = Modifier
                        .graphicsLayer {
                            scaleX = cardScale
                            scaleY = cardScale
                            alpha = cardAlpha
                        }
                        .size(width = cardWidthDp, height = cardHeightDp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xFF101216))
                        .border(
                            width = if (isSelected) 2.dp else 0.85.dp,
                            color = if (isSelected) NothingAccentRed else Color.White.copy(alpha = 0.24f),
                            shape = RoundedCornerShape(20.dp)
                        )
                        .clickable {
                            if (hapticsEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                runCatching { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
                            }
                            lastSnappedIndex = index
                            onSelectSlot(preset.atlasSlot)
                            scope.launch {
                                programmaticScrollTarget = index
                                try {
                                    listState.animateScrollToItem(index)
                                } finally {
                                    programmaticScrollTarget = -1
                                }
                            }
                        }
                        .testTag("nothing_lut_tile_${preset.id}")
                ) {
                    // Full-bleed live camera preview graded with this exact 3D LUT
                    if (customGradedBitmap != null) {
                        Image(
                            bitmap = customGradedBitmap,
                            contentDescription = "${preset.name} live 3D LUT preview",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        KimoGpuFilteredPreviewFrame(
                            gradeSpec = preset.previewGradeSpec,
                            contentDescription = "${preset.name} live 3D LUT preview",
                            liveBitmap = liveBitmap,
                            accentHintColor = Color(preset.accentHex),
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    // Subtle Nothing-style bottom & top gradient scrims for crisp typographic hierarchy
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colorStops = arrayOf(
                                        0.0f to Color.Black.copy(alpha = 0.42f),
                                        0.28f to Color.Transparent,
                                        0.62f to Color.Transparent,
                                        1.0f to Color.Black.copy(alpha = 0.78f)
                                    )
                                )
                            )
                    )

                    // Top row inside card: Monospace slot index + tag + signature Nothing red active dot
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter)
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = String.format("%02d  %s", index + 1, preset.tag),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.9.sp
                            ),
                            color = Color.White.copy(alpha = if (isSelected) 0.95f else 0.72f),
                            maxLines = 1,
                            softWrap = false
                        )
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isSelected) NothingAccentRed else Color.White.copy(alpha = 0.30f)
                                )
                        )
                    }

                    // Bottom metadata inside card: Bold Nothing-style preset name + live strength %
                    Column(
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomStart)
                            .padding(horizontal = 12.dp, vertical = 12.dp)
                    ) {
                        Text(
                            text = preset.name.uppercase(),
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.9.sp
                            ),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = if (isSelected) Modifier.testTag("nothing_lut_active_label") else Modifier
                        )
                        Text(
                            text = when {
                                preset.atlasSlot == 0 -> "NO LUT"
                                isSelected -> "ACTIVE · ${(lutIntensity * 100f).roundToInt()}%"
                                preset.isCustomCube -> "CUSTOM .CUBE"
                                else -> "33³ 3D LUT"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Medium,
                                letterSpacing = 0.7.sp
                            ),
                            color = if (isSelected && preset.atlasSlot > 0) NothingAccentRed else Color.White.copy(alpha = 0.65f),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            // Final integrated deck card: Nothing-style dashed technical "+ IMPORT .CUBE" card
            item(key = "nothing_import_cube_card") {
                val isCenteredImport = centeredIndex == presets.size
                val importScale by animateFloatAsState(
                    targetValue = if (isCenteredImport) 1.0f else 0.88f,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
                    label = "nothing_import_scale"
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .graphicsLayer {
                            scaleX = importScale
                            scaleY = importScale
                        }
                        .size(width = cardWidthDp, height = cardHeightDp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color.Black.copy(alpha = 0.28f))
                        .clickable {
                            if (hapticsEnabled) {
                                runCatching { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
                            }
                            cubePicker.launch(arrayOf("*/*"))
                        }
                        .testTag("nothing_lut_import_cube")
                ) {
                    Canvas(modifier = Modifier.fillMaxSize().padding(2.dp)) {
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.34f),
                            cornerRadius = CornerRadius(18.dp.toPx(), 18.dp.toPx()),
                            style = Stroke(
                                width = 1.2.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f)
                            )
                        )
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(NothingAccentRed.copy(alpha = 0.16f))
                                .border(1.dp, NothingAccentRed.copy(alpha = 0.72f), CircleShape)
                        ) {
                            Text(
                                text = "+",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                        Text(
                            text = "IMPORT .CUBE",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.0.sp
                            ),
                            color = Color.White,
                            maxLines = 1,
                            softWrap = false
                        )
                        Text(
                            text = "ADD 3D LUT",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 9.sp,
                                letterSpacing = 0.8.sp
                            ),
                            color = Color.White.copy(alpha = 0.56f),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}

/**
 * Containerless Nothing Camera-style bottom dock when 3D LUT deck is open:
 * `[ × | Nothing Red LUT Intensity Scrubber (0–100%) | ↺ ]`
 */
@Composable
fun NothingLutBottomDock(
    activeSlot: Int,
    lutIntensity: Float,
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
        label = "nothing_lut_dock_rot"
    )

    var localIntensity by remember { mutableFloatStateOf(lutIntensity.coerceIn(0f, 1f)) }
    var isDragging by remember { mutableStateOf(false) }

    LaunchedEffect(lutIntensity) {
        if (!isDragging) {
            localIntensity = lutIntensity.coerceIn(0f, 1f)
        }
    }

    val latestOnChange by rememberUpdatedState(onChangeIntensity)
    val latestHaptics by rememberUpdatedState(hapticsEnabled)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 6.dp)
            .testTag("nothing_lut_bottom_dock"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left: Dismiss (×)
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
                .testTag("camera_filter_dismiss")
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                Icon(
                    imageVector = AppIcons.Close,
                    contentDescription = "Close 3D LUT selector",
                    tint = Color.White,
                    modifier = Modifier
                        .size(21.dp)
                        .graphicsLayer { rotationZ = uiRot }
                )
            }
        }

        // Center: Sleek Nothing Red LUT Strength Scrubber
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(
                text = if (activeSlot > 0) "LUT STRENGTH ${(localIntensity * 100f).roundToInt()}%" else "SWIPE TO PICK 3D LUT",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                    fontFeatureSettings = "tnum"
                ),
                color = Color.White.copy(alpha = if (activeSlot > 0) 0.92f else 0.62f),
                maxLines = 1,
                softWrap = false
            )
            if (activeSlot > 0) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .width(172.dp)
                        .height(30.dp)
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
                                onDragEnd = { isDragging = false },
                                onDragCancel = { isDragging = false }
                            )
                        }
                        .testTag("nothing_lut_intensity_slider")
                ) {
                    Canvas(
                        modifier = Modifier
                            .width(172.dp)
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
                            style = Stroke(width = 0.8.dp.toPx())
                        )

                        val tickSpan = (size.width - h).coerceAtLeast(1f)
                        for (i in 0 until 15) {
                            val tx = r + (i / 14f) * tickSpan
                            drawLine(
                                color = Color.White.copy(alpha = 0.16f),
                                start = Offset(tx, r - 2.5.dp.toPx()),
                                end = Offset(tx, r + 2.5.dp.toPx()),
                                strokeWidth = 1.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }

                        val thumbX = r + localIntensity.coerceIn(0f, 1f) * tickSpan
                        drawRoundRect(
                            color = NothingAccentRed,
                            topLeft = Offset.Zero,
                            size = Size((thumbX + r).coerceIn(h, size.width), h),
                            cornerRadius = corner
                        )
                        drawCircle(
                            color = Color.White,
                            radius = r - 2.dp.toPx(),
                            center = Offset(thumbX, r)
                        )
                    }
                }
            }
        }

        // Right: Reset (↺)
        Surface(
            onClick = {
                localIntensity = 1f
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
                .testTag("camera_filter_reset")
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                Icon(
                    imageVector = AppIcons.Reset,
                    contentDescription = "Reset 3D LUT",
                    tint = Color.White,
                    modifier = Modifier
                        .size(21.dp)
                        .graphicsLayer { rotationZ = uiRot }
                )
            }
        }
    }
}

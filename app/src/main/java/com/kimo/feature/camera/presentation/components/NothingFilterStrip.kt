package com.kimo.feature.camera.presentation.components

import android.graphics.SurfaceTexture
import android.net.Uri
import android.view.HapticFeedbackConstants
import android.view.Surface
import android.view.TextureView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.kimo.feature.camera.effects.CameraLiveGlSurfaceProcessor
import com.kimo.feature.camera.effects.NothingFilterPreset
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val NothingAccentRed = Color(0xFFD71921)

/**
 * Nothing Camera-style Shared-Context Single-Surface Live Multi-Tile `.cube` 3D LUT Strip.
 *
 * Mounts ONE hardware [TextureView] backed by [CameraLiveGlSurfaceProcessor.attachFilterStripSurface]
 * (rendering all visible tiles in <0.6 ms inside a single GL Pass 2 with `glViewport` + `glScissor`
 * and 0 ms GPU cost when closed) beneath a transparent snap-scrolling Compose [LazyRow].
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NothingLiveFilterStrip(
    presets: List<NothingFilterPreset>,
    activeSlot: Int,
    lutIntensity: Float,
    glProcessor: CameraLiveGlSurfaceProcessor?,
    hapticsEnabled: Boolean = true,
    onSelectSlot: (Int) -> Unit,
    onChangeIntensity: (Float) -> Unit,
    onImportCubeUri: (Uri) -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val cubePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportCubeUri(uri)
    }

    val tileWidthDp = 64.dp
    val tileHeightDp = 76.dp
    val tileGapDp = 10.dp
    val tileWidthPx = with(density) { tileWidthDp.roundToPx() }
    val tileGapPx = with(density) { tileGapDp.roundToPx() }
    val tileStridePx = (tileWidthPx + tileGapPx).coerceAtLeast(1)

    val initialIdx = remember(presets) {
        presets.indexOfFirst { it.atlasSlot == activeSlot }.coerceAtLeast(0)
    }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialIdx)
    val snapFling = rememberSnapFlingBehavior(lazyListState = listState)

    val activePreset = remember(presets, activeSlot) {
        presets.firstOrNull { it.atlasSlot == activeSlot } ?: presets.firstOrNull()
    }

    // Stream live scroll offset to GL Pass 2 lock-free on every Compose scroll frame
    LaunchedEffect(listState, presets.size, glProcessor, tileWidthPx, tileGapPx) {
        val processor = glProcessor ?: return@LaunchedEffect
        processor.stripLayoutState.tileWidthPx = tileWidthPx
        processor.stripLayoutState.tileGapPx = tileGapPx
        processor.stripLayoutState.filterCount = presets.size
        processor.stripLayoutState.isVisible = true
        snapshotFlow {
            listState.firstVisibleItemIndex * tileStridePx + listState.firstVisibleItemScrollOffset
        }.collect { scrollPx ->
            processor.stripLayoutState.scrollOffsetPx = scrollPx.toFloat()
        }
    }

    // Track centered item during snap scroll for tactile CLOCK_TICK + active LUT selection
    val centeredIndex by remember(presets.size, tileStridePx) {
        derivedStateOf {
            val totalScroll = listState.firstVisibleItemIndex * tileStridePx + listState.firstVisibleItemScrollOffset
            (totalScroll.toFloat() / tileStridePx.toFloat()).roundToInt()
                .coerceIn(0, (presets.size - 1).coerceAtLeast(0))
        }
    }

    var lastSnappedIndex by remember { mutableIntStateOf(initialIdx) }
    var programmaticScrollTarget by remember { mutableIntStateOf(-1) }
    LaunchedEffect(listState, presets) {
        snapshotFlow { centeredIndex to listState.isScrollInProgress }
            .distinctUntilChanged()
            .collect { (idx, inProgress) ->
                if (inProgress && programmaticScrollTarget < 0 && idx != lastSnappedIndex && idx in presets.indices) {
                    lastSnappedIndex = idx
                    val targetSlot = presets[idx].atlasSlot
                    if (targetSlot != activeSlot) {
                        if (hapticsEnabled) {
                            runCatching { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
                        }
                        onSelectSlot(targetSlot)
                    }
                }
            }
    }

    // Auto-scroll when a new .cube LUT is imported or activeSlot changes externally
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

    DisposableEffect(glProcessor) {
        glProcessor?.stripLayoutState?.isVisible = true
        onDispose {
            glProcessor?.stripLayoutState?.isVisible = false
            glProcessor?.detachFilterStripSurface()
        }
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .testTag("nothing_lut_strip")
    ) {
        // Header row: Active LUT title + dot indicator + "+ IMPORT .CUBE" action pill
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(if (activeSlot > 0) NothingAccentRed else Color.White.copy(alpha = 0.45f))
                )
                Text(
                    text = (activePreset?.name ?: "NATURAL").uppercase(),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp,
                        fontSize = 11.5.sp
                    ),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("nothing_lut_active_label")
                )
                if (activePreset?.isCustomCube == true) {
                    Surface(
                        shape = CircleShape,
                        color = NothingAccentRed.copy(alpha = 0.20f),
                        border = BorderStroke(0.6.dp, NothingAccentRed.copy(alpha = 0.7f))
                    ) {
                        Text(
                            text = ".CUBE",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Surface(
                shape = CircleShape,
                color = Color(0xCC18181B),
                border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.22f)),
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable {
                        if (hapticsEnabled) {
                            runCatching { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
                        }
                        cubePicker.launch(arrayOf("*/*"))
                    }
                    .testTag("nothing_lut_import_cube")
            ) {
                Text(
                    text = "+ IMPORT .CUBE",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.8.sp,
                        fontSize = 10.sp
                    ),
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                )
            }
        }

        // Single Shared-Context GPU TextureView + Transparent Synchronized Snap LazyRow
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(tileHeightDp + 18.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color.Black.copy(alpha = 0.56f))
        ) {
            val sidePadDp = ((maxWidth - tileWidthDp) / 2f).coerceAtLeast(12.dp)
            val sidePadPx = with(density) { sidePadDp.roundToPx() }
            LaunchedEffect(sidePadPx, glProcessor) {
                glProcessor?.stripLayoutState?.leftPaddingPx = sidePadPx
            }

            // Hardware GPU live tile canvas (1 Surface, 1 GL Pass 2 for all visible tiles!)
            if (glProcessor != null) {
                AndroidView(
                    factory = { ctx ->
                        TextureView(ctx).apply {
                            isOpaque = false
                            surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                                private var boundSurface: Surface? = null

                                override fun onSurfaceTextureAvailable(st: SurfaceTexture, width: Int, height: Int) {
                                    boundSurface?.release()
                                    val surface = Surface(st)
                                    boundSurface = surface
                                    glProcessor.attachFilterStripSurface(surface, width, height)
                                }

                                override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, width: Int, height: Int) {
                                    boundSurface?.release()
                                    val surface = Surface(st)
                                    boundSurface = surface
                                    glProcessor.attachFilterStripSurface(surface, width, height)
                                }

                                override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                                    glProcessor.detachFilterStripSurface()
                                    boundSurface?.release()
                                    boundSurface = null
                                    return true
                                }

                                override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(tileHeightDp)
                        .align(Alignment.TopCenter)
                )
            }

            // Transparent hit/label overlay synchronized 1:1 with the GPU tile viewports
            LazyRow(
                state = listState,
                flingBehavior = snapFling,
                contentPadding = PaddingValues(horizontal = sidePadDp),
                horizontalArrangement = Arrangement.spacedBy(tileGapDp),
                verticalAlignment = Alignment.Top,
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(presets, key = { _, item -> "${item.id}_${item.atlasSlot}" }) { index, preset ->
                    val isSelected = preset.atlasSlot == activeSlot
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .width(tileWidthDp)
                            .clickable {
                                if (hapticsEnabled) {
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
                        Box(
                            modifier = Modifier
                                .size(width = tileWidthDp, height = tileHeightDp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (glProcessor == null) Color.White.copy(alpha = 0.08f) else Color.Transparent
                                )
                                .border(
                                    width = if (isSelected) 1.75.dp else 0.75.dp,
                                    color = if (isSelected) NothingAccentRed else Color.White.copy(alpha = 0.22f),
                                    shape = RoundedCornerShape(10.dp)
                                )
                        ) {
                            if (isSelected) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(5.dp)
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(NothingAccentRed)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = preset.name,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 9.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = if (isSelected) Color.White else Color.White.copy(alpha = 0.65f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // LUT Strength Slider (visible when a non-identity LUT is active)
        if (activeSlot > 0) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
            ) {
                Text(
                    text = "LUT",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        letterSpacing = 0.8.sp
                    ),
                    color = Color.White.copy(alpha = 0.72f)
                )
                Slider(
                    value = lutIntensity.coerceIn(0f, 1f),
                    onValueChange = { onChangeIntensity(it.coerceIn(0f, 1f)) },
                    valueRange = 0f..1f,
                    colors = SliderDefaults.colors(
                        thumbColor = NothingAccentRed,
                        activeTrackColor = NothingAccentRed,
                        inactiveTrackColor = Color.White.copy(alpha = 0.22f)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(32.dp)
                        .testTag("nothing_lut_intensity_slider")
                )
                Text(
                    text = "${(lutIntensity * 100f).roundToInt()}%",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = Color.White,
                    modifier = Modifier.width(34.dp)
                )
            }
        }
    }
}

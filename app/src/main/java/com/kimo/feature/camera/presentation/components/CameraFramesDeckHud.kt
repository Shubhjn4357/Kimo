package com.kimo.feature.camera.presentation.components

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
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
import com.kimo.core.ui.icons.CameraIcons
import com.kimo.design.tokens.JetBrainsMonoFontFamily
import com.kimo.design.tokens.KimoHaptics
import com.kimo.feature.camera.domain.model.CameraFrameCatalog
import com.kimo.feature.camera.domain.model.CameraFrameCategory
import com.kimo.feature.camera.domain.model.CameraFrameCustomization
import com.kimo.feature.camera.domain.model.CameraFrameSpec
import com.kimo.feature.camera.domain.model.CameraFrameStyleId
import com.kimo.feature.camera.domain.model.SavedFramePreset
import com.kimo.feature.camera.sensors.CameraLiveStampData
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.abs

private val FramesAccentRed = Color(0xFFD71921)

/**
 * Swipe anywhere horizontally on the live viewfinder while the Frames Deck is open
 * to glide smoothly across all 33 pre-built frames with haptic snap detents.
 */
@Composable
fun CameraFramesViewfinderSwipeLayer(
    frames: List<CameraFrameSpec>,
    activeFrameId: CameraFrameStyleId,
    hapticsEnabled: Boolean,
    onSelectFrame: (CameraFrameStyleId) -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val latestFrames by rememberUpdatedState(frames)
    val latestActive by rememberUpdatedState(activeFrameId)
    val latestSelect by rememberUpdatedState(onSelectFrame)
    val latestHaptics by rememberUpdatedState(hapticsEnabled)

    Box(
        modifier = modifier.pointerInput(Unit) {
            var accum = 0f
            detectHorizontalDragGestures(
                onDragStart = { accum = 0f },
                onHorizontalDrag = { _, dragAmount ->
                    accum += dragAmount
                    val threshold = 110f
                    if (abs(accum) >= threshold) {
                        val list = latestFrames
                        val curIdx = list.indexOfFirst { it.id == latestActive }.coerceAtLeast(0)
                        val delta = if (accum < 0f) 1 else -1
                        val nextIdx = (curIdx + delta).coerceIn(0, list.lastIndex)
                        accum = 0f
                        if (nextIdx != curIdx && nextIdx in list.indices) {
                            KimoHaptics.performSnapTick(view, latestHaptics)
                            latestSelect(list[nextIdx].id)
                        }
                    }
                }
            )
        }
    )
}

/**
 * Clean Nothing-style top telemetry & category header for the 33-frame Live Preview Deck.
 */
@Composable
fun CameraFramesTelemetryHeader(
    customization: CameraFrameCustomization,
    selectedCategory: CameraFrameCategory,
    filteredFrames: List<CameraFrameSpec>,
    locationPermissionGranted: Boolean,
    hapticsEnabled: Boolean,
    onSelectCategory: (CameraFrameCategory) -> Unit,
    onRequestLocationPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val activeIdx = filteredFrames.indexOfFirst { it.id == customization.frameId }.coerceAtLeast(0)

    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0.68f),
                    0.75f to Color.Black.copy(alpha = 0.25f),
                    1f to Color.Transparent
                )
            )
            .padding(top = 12.dp, bottom = 8.dp)
            .testTag("camera_frames_header")
    ) {
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(if (customization.isActive) FramesAccentRed else Color.White.copy(alpha = 0.45f))
                )
                Text(
                    text = String.format(
                        "FRAMES  %02d/%02d  ·  %s",
                        activeIdx + 1,
                        filteredFrames.size,
                        customization.spec.name.uppercase()
                    ),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.9.sp
                    ),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Surface(
                onClick = {
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    onRequestLocationPermission()
                },
                shape = RoundedCornerShape(10.dp),
                color = if (locationPermissionGranted) Color(0xFF10B981).copy(alpha = 0.24f) else Color.Black.copy(alpha = 0.36f),
                border = BorderStroke(
                    0.8.dp,
                    if (locationPermissionGranted) Color(0xFF34D399) else Color.White.copy(alpha = 0.32f)
                ),
                modifier = Modifier.testTag("frames_location_permission_chip")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = CameraIcons.LocationPin,
                        contentDescription = "Location stamp permission",
                        tint = if (locationPermissionGranted) Color(0xFF34D399) else Color.White,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = if (locationPermissionGranted) "GPS LIVE" else "ENABLE GPS",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = Color.White
                    )
                }
            }
        }

        // Horizontal category filter bar
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(CameraFrameCategory.entries, key = { it.name }) { category ->
                val selected = category == selectedCategory
                Text(
                    text = category.label.uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 9.5.sp,
                        fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                        letterSpacing = 0.7.sp
                    ),
                    color = if (selected) Color.White else Color.White.copy(alpha = 0.68f),
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) FramesAccentRed else Color.Black.copy(alpha = 0.30f))
                        .border(
                            width = 0.8.dp,
                            color = if (selected) FramesAccentRed else Color.White.copy(alpha = 0.24f),
                            shape = RoundedCornerShape(10.dp)
                        )
                        .clickable {
                            KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                            onSelectCategory(category)
                        }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                        .testTag("frames_cat_${category.name.lowercase()}")
                )
            }
        }
    }
}

/**
 * Nothing Phone Camera-style Full-Screen Live Preview Card Deck for all 33 Pre-Built Camera Frames.
 *
 * Every card displays a live real-time camera preview frame (`liveTileBitmapProvider`) overlaid
 * with the actual rendered frame artwork, clock, and location stamps, with center-snapping,
 * parallax depth scaling, and signature Nothing Red framing.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CameraFramesLiveCardDeck(
    frames: List<CameraFrameSpec>,
    customization: CameraFrameCustomization,
    stampData: CameraLiveStampData,
    exifSummary: String,
    hapticsEnabled: Boolean = true,
    mirrorPreview: Boolean = false,
    liveTileBitmapProvider: () -> ImageBitmap? = { null },
    onSelectFrame: (CameraFrameStyleId) -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val cardWidthDp = 158.dp
    val cardHeightDp = 216.dp
    val cardGapDp = 14.dp

    val initialIdx = remember(frames) {
        frames.indexOfFirst { it.id == customization.frameId }.coerceAtLeast(0)
    }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialIdx)
    val snapFling = rememberSnapFlingBehavior(lazyListState = listState)

    val latestFrames by rememberUpdatedState(frames)
    val latestActiveId by rememberUpdatedState(customization.frameId)
    val latestOnSelect by rememberUpdatedState(onSelectFrame)
    val latestHaptics by rememberUpdatedState(hapticsEnabled)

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

    var lastSnappedIdx by remember { mutableIntStateOf(initialIdx) }
    var programmaticTarget by remember { mutableIntStateOf(-1) }

    LaunchedEffect(listState) {
        snapshotFlow { centeredIndex to listState.isScrollInProgress }
            .distinctUntilChanged()
            .collect { (idx, inProgress) ->
                val list = latestFrames
                if (inProgress && programmaticTarget < 0 && idx != lastSnappedIdx && idx in list.indices) {
                    lastSnappedIdx = idx
                    val targetId = list[idx].id
                    if (targetId != latestActiveId) {
                        if (latestHaptics) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            runCatching { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
                        }
                        latestOnSelect(targetId)
                    }
                }
            }
    }

    LaunchedEffect(customization.frameId, frames) {
        val targetIdx = frames.indexOfFirst { it.id == customization.frameId }
        if (targetIdx >= 0 && targetIdx != centeredIndex && !listState.isScrollInProgress) {
            lastSnappedIdx = targetIdx
            programmaticTarget = targetIdx
            try {
                listState.animateScrollToItem(targetIdx)
            } finally {
                programmaticTarget = -1
            }
        }
    }

    val liveBitmap = liveTileBitmapProvider()

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(cardHeightDp + 24.dp)
            .testTag("frames_preview_deck_host")
    ) {
        val sidePadDp = ((maxWidth - cardWidthDp) / 2f).coerceAtLeast(16.dp)

        LazyRow(
            state = listState,
            flingBehavior = snapFling,
            contentPadding = PaddingValues(horizontal = sidePadDp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(cardGapDp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxSize()
                .testTag("frames_preview_deck")
        ) {
            itemsIndexed(
                items = frames,
                key = { _, item -> item.id.name }
            ) { index, frameSpec ->
                val isSelected = frameSpec.id == customization.frameId
                val isCentered = index == centeredIndex

                val cardScale by animateFloatAsState(
                    targetValue = if (isSelected || isCentered) 1.0f else 0.86f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMedium
                    ),
                    label = "frame_card_scale_${frameSpec.id.name}"
                )
                val cardAlpha by animateFloatAsState(
                    targetValue = if (isSelected || isCentered) 1.0f else 0.62f,
                    animationSpec = tween(160),
                    label = "frame_card_alpha_${frameSpec.id.name}"
                )

                val cardCustomization = remember(frameSpec, customization, isSelected) {
                    if (isSelected) {
                        customization
                    } else {
                        CameraFrameCustomization(
                            frameId = frameSpec.id,
                            showClockStamp = customization.showClockStamp,
                            showDateStamp = customization.showDateStamp,
                            showLocationStamp = customization.showLocationStamp,
                            showExifStamp = customization.showExifStamp,
                            use24HourClock = customization.use24HourClock
                        )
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
                            width = if (isSelected) 2.2.dp else 0.85.dp,
                            color = if (isSelected) FramesAccentRed else Color.White.copy(alpha = 0.24f),
                            shape = RoundedCornerShape(20.dp)
                        )
                        .clickable {
                            if (hapticsEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                runCatching { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
                            }
                            lastSnappedIdx = index
                            onSelectFrame(frameSpec.id)
                            scope.launch {
                                programmaticTarget = index
                                try {
                                    listState.animateScrollToItem(index)
                                } finally {
                                    programmaticTarget = -1
                                }
                            }
                        }
                        .testTag("frame_card_${frameSpec.id.name.lowercase()}")
                ) {
                    // 1. Live camera preview feed inside every card
                    if (liveBitmap != null) {
                        Image(
                            bitmap = liveBitmap,
                            contentDescription = "${frameSpec.name} live frame preview",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = if (mirrorPreview) -1f else 1f
                                }
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            Color(0xFF1B2432),
                                            Color(0xFF0E131C),
                                            Color(frameSpec.defaultAccentHex).copy(alpha = 0.22f)
                                        )
                                    )
                                )
                        )
                    }

                    // 2. Live rendered frame artwork right inside the card!
                    CameraLiveFrameOverlay(
                        customization = cardCustomization,
                        stampData = stampData,
                        exifSummary = exifSummary,
                        isCompactPreviewCard = true,
                        modifier = Modifier.fillMaxSize()
                    )

                    // 3. Subtle Nothing-style top badge & active dot
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter)
                            .background(
                                Brush.verticalGradient(
                                    0f to Color.Black.copy(alpha = 0.56f),
                                    1f to Color.Transparent
                                )
                            )
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = String.format("%02d %s", index + 1, frameSpec.shortTag),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp
                            ),
                            color = Color.White,
                            maxLines = 1
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (frameSpec.usesLocation) {
                                Icon(
                                    imageVector = CameraIcons.LocationPin,
                                    contentDescription = "Uses location stamp",
                                    tint = Color(0xFF34D399),
                                    modifier = Modifier.size(10.dp)
                                )
                            }
                            if (frameSpec.usesClock) {
                                Icon(
                                    imageVector = CameraIcons.ClockStamp,
                                    contentDescription = "Uses live clock stamp",
                                    tint = Color(0xFFFBBF24),
                                    modifier = Modifier.size(10.dp)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (isSelected) FramesAccentRed else Color.White.copy(alpha = 0.35f))
                            )
                        }
                    }

                    // 4. Bottom title pill cleanly showing frame name
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                            .background(
                                Brush.verticalGradient(
                                    0f to Color.Transparent,
                                    1f to Color.Black.copy(alpha = 0.78f)
                                )
                            )
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = frameSpec.name.uppercase(),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.8.sp
                            ),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = if (isSelected) Modifier.testTag("frames_active_card_label") else Modifier
                        )
                    }
                }
            }
        }
    }
}

/**
 * Clean containerless bottom dock + inline customizer for Camera Frames:
 * - Customize border color, thickness, corner roundness, custom caption, clock/date/location/24h/EXIF toggles!
 */
@Composable
fun CameraFramesBottomDock(
    customization: CameraFrameCustomization,
    savedPresets: List<SavedFramePreset> = emptyList(),
    locationPermissionGranted: Boolean,
    sensorUiRotationDeg: Float,
    hapticsEnabled: Boolean,
    onSetBorderColor: (Long?) -> Unit,
    onSetThickness: (Float) -> Unit,
    onSetCornerRadius: (Float) -> Unit,
    onToggleClock: () -> Unit,
    onToggleDate: () -> Unit,
    onToggleLocation: () -> Unit,
    onToggle24Hour: () -> Unit,
    onToggleExif: () -> Unit,
    onToggleCompass: () -> Unit = {},
    onToggleAltitude: () -> Unit = {},
    onToggleWeather: () -> Unit = {},
    onSetCaption: (String) -> Unit,
    onSavePreset: (String) -> Unit = {},
    onApplyPreset: (SavedFramePreset) -> Unit = {},
    onTogglePinPreset: (String) -> Unit = {},
    onDeletePreset: (String) -> Unit = {},
    onResetFrame: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    var showCustomizer by remember { mutableStateOf(false) }
    var showCaptionDialog by remember { mutableStateOf(false) }
    var showSavePresetDialog by remember { mutableStateOf(false) }
    var captionDraft by remember(customization.customCaption, customization.frameId) {
        mutableStateOf(customization.effectiveCaption)
    }
    var presetNameDraft by remember(customization.frameId, savedPresets.size) {
        mutableStateOf(customization.spec.name)
    }

    val uiRot by animateFloatAsState(
        targetValue = sensorUiRotationDeg,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 360f),
        label = "frames_dock_rot"
    )

    if (showCaptionDialog) {
        AlertDialog(
            onDismissRequest = { showCaptionDialog = false },
            title = { Text("Custom Frame Text", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = captionDraft,
                    onValueChange = { captionDraft = it.take(40) },
                    singleLine = true,
                    label = { Text("Caption / Stamp Title") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("frames_caption_input")
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onSetCaption(captionDraft.trim())
                        showCaptionDialog = false
                    },
                    modifier = Modifier.testTag("frames_caption_save")
                ) {
                    Text("Apply")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCaptionDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showSavePresetDialog) {
        AlertDialog(
            onDismissRequest = { showSavePresetDialog = false },
            title = { Text("Save Frame Preset", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = presetNameDraft,
                    onValueChange = { presetNameDraft = it.take(28) },
                    singleLine = true,
                    label = { Text("Preset Name") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("frames_preset_name_input")
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onSavePreset(presetNameDraft.trim().ifBlank { customization.spec.name })
                        showSavePresetDialog = false
                    },
                    modifier = Modifier.testTag("frames_preset_save_confirm")
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSavePresetDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("camera_frames_bottom_dock")
    ) {
        // Saved Frame Presets quick strip when user has saved custom combinations
        if (savedPresets.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("frames_saved_presets_row")
            ) {
                items(savedPresets, key = { it.id }) { preset ->
                    val isCurrent = customization == preset.customization
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isCurrent) FramesAccentRed else Color.Black.copy(alpha = 0.45f))
                            .border(
                                0.8.dp,
                                if (isCurrent) FramesAccentRed else Color.White.copy(alpha = 0.28f),
                                RoundedCornerShape(12.dp)
                            )
                            .clickable {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                onApplyPreset(preset)
                            }
                            .padding(start = 10.dp, end = 6.dp, top = 5.dp, bottom = 5.dp)
                            .testTag("frames_preset_chip_${preset.id}")
                    ) {
                        Text(
                            text = preset.name,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Icon(
                            imageVector = if (preset.isPinnedQuickRecipe) AppIcons.PinFilled else AppIcons.Pin,
                            contentDescription = "Pin ${preset.name} to quick bar",
                            tint = if (preset.isPinnedQuickRecipe) Color(0xFFFFD54F) else Color.White.copy(alpha = 0.72f),
                            modifier = Modifier
                                .size(14.dp)
                                .clickable {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    onTogglePinPreset(preset.id)
                                }
                                .testTag("frames_preset_pin_${preset.id}")
                        )
                        Icon(
                            imageVector = AppIcons.Close,
                            contentDescription = "Delete saved preset ${preset.name}",
                            tint = Color.White.copy(alpha = 0.78f),
                            modifier = Modifier
                                .size(14.dp)
                                .clickable {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    onDeletePreset(preset.id)
                                }
                                .testTag("frames_preset_delete_${preset.id}")
                        )
                    }
                }
            }
        }

        // Inline live customization tray (color swatches, stamp chips, presets, thickness & corner sliders)
        AnimatedVisibility(
            visible = showCustomizer && customization.isActive,
            enter = fadeIn(tween(150)) + expandVertically(),
            exit = fadeOut(tween(120)) + shrinkVertically()
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color.Black.copy(alpha = 0.56f))
                    .border(0.8.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(18.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("frames_customizer_tray")
            ) {
                // Row 1: Color swatches
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items(CameraFrameCatalog.customizableColorSwatches, key = { it.first }) { (label, hex) ->
                        val selected = customization.borderColorHex == hex
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(if (hex != null) Color(hex) else Color(0xFF232730))
                                .border(
                                    width = if (selected) 2.dp else 0.8.dp,
                                    color = if (selected) FramesAccentRed else Color.White.copy(alpha = 0.45f),
                                    shape = CircleShape
                                )
                                .clickable {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    onSetBorderColor(hex)
                                }
                                .testTag("frames_color_${label.lowercase()}")
                        ) {
                            if (hex == null) {
                                Text(
                                    text = "A",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = Color.White
                                )
                            }
                        }
                    }
                }

                // Row 2: Live Data Stamp toggles (Clock, Date, Location, 24h, EXIF, Edit Text)
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.testTag("frames_toggles_row")
                ) {
                    item("clock") {
                        FrameToggleChip("Clock", customization.showClockStamp, "frames_toggle_clock") {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onToggleClock()
                        }
                    }
                    item("date") {
                        FrameToggleChip("Date", customization.showDateStamp, "frames_toggle_date") {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onToggleDate()
                        }
                    }
                    item("loc") {
                        FrameToggleChip(
                            label = if (locationPermissionGranted) "Location" else "Location (GPS)",
                            active = customization.showLocationStamp && locationPermissionGranted,
                            testTag = "frames_toggle_location"
                        ) {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onToggleLocation()
                        }
                    }
                    item("24h") {
                        FrameToggleChip(if (customization.use24HourClock) "24H" else "12H", customization.use24HourClock, "frames_toggle_24h") {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onToggle24Hour()
                        }
                    }
                    item("exif") {
                        FrameToggleChip("Lens EXIF", customization.showExifStamp, "frames_toggle_exif") {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onToggleExif()
                        }
                    }
                    item("compass") {
                        FrameToggleChip("Compass", customization.showCompassStamp, "frames_toggle_compass") {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onToggleCompass()
                        }
                    }
                    item("altitude") {
                        FrameToggleChip("Altitude", customization.showAltitudeStamp, "frames_toggle_altitude") {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onToggleAltitude()
                        }
                    }
                    item("weather") {
                        FrameToggleChip("Weather", customization.showWeatherStamp, "frames_toggle_weather") {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onToggleWeather()
                        }
                    }
                    item("caption") {
                        FrameToggleChip("Edit Text", customization.customCaption.isNotBlank(), "frames_edit_caption_btn") {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            showCaptionDialog = true
                        }
                    }
                    item("save_preset") {
                        FrameToggleChip("+ Save Preset", false, "frames_save_preset_btn") {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            presetNameDraft = customization.customCaption.ifBlank { customization.spec.name }
                            showSavePresetDialog = true
                        }
                    }
                }

                // Row 3: Border Thickness & Corner Roundness sliders
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "BORDER ${(customization.borderThicknessScale * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = Color.White.copy(alpha = 0.80f)
                        )
                        Slider(
                            value = customization.borderThicknessScale,
                            onValueChange = onSetThickness,
                            valueRange = 0.55f..1.65f,
                            colors = SliderDefaults.colors(
                                thumbColor = Color.White,
                                activeTrackColor = FramesAccentRed,
                                inactiveTrackColor = Color.White.copy(alpha = 0.22f)
                            ),
                            modifier = Modifier
                                .height(26.dp)
                                .testTag("frames_thickness_slider")
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "CORNER ${customization.cornerRadiusDp.toInt()}dp",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = Color.White.copy(alpha = 0.80f)
                        )
                        Slider(
                            value = customization.cornerRadiusDp,
                            onValueChange = onSetCornerRadius,
                            valueRange = 0f..36f,
                            colors = SliderDefaults.colors(
                                thumbColor = Color.White,
                                activeTrackColor = FramesAccentRed,
                                inactiveTrackColor = Color.White.copy(alpha = 0.22f)
                            ),
                            modifier = Modifier
                                .height(26.dp)
                                .testTag("frames_roundness_slider")
                        )
                    }
                }
            }
        }

        // Main bottom action strip: [ × | Customize Frame | ↺ ]
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                onClick = {
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    onDismiss()
                },
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.22f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.30f)),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(48.dp)
                    .testTag("camera_frames_dismiss")
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Icon(
                        imageVector = AppIcons.Close,
                        contentDescription = "Close frames selector",
                        tint = Color.White,
                        modifier = Modifier
                            .size(21.dp)
                            .graphicsLayer { rotationZ = uiRot }
                    )
                }
            }

            Surface(
                onClick = {
                    if (customization.isActive) {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        showCustomizer = !showCustomizer
                    }
                },
                shape = RoundedCornerShape(22.dp),
                color = if (showCustomizer && customization.isActive) FramesAccentRed else Color.Black.copy(alpha = 0.28f),
                border = BorderStroke(
                    1.dp,
                    if (showCustomizer && customization.isActive) FramesAccentRed else Color.White.copy(alpha = 0.34f)
                ),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("camera_frames_customize_toggle")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                ) {
                    Icon(
                        imageVector = CameraIcons.Sliders,
                        contentDescription = "Customize active frame",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (!customization.isActive) {
                            "SWIPE TO PICK FRAME"
                        } else if (showCustomizer) {
                            "DONE CUSTOMIZING"
                        } else {
                            "CUSTOMIZE FRAME"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp
                        ),
                        color = Color.White
                    )
                }
            }

            Surface(
                onClick = {
                    KimoHaptics.performConfirm(view, hapticsEnabled)
                    showCustomizer = false
                    onResetFrame()
                },
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.22f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.30f)),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(48.dp)
                    .testTag("camera_frames_reset")
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Icon(
                        imageVector = AppIcons.Reset,
                        contentDescription = "Reset frame",
                        tint = Color.White,
                        modifier = Modifier
                            .size(21.dp)
                            .graphicsLayer { rotationZ = uiRot }
                    )
                }
            }
        }
    }
}

@Composable
private fun FrameToggleChip(
    label: String,
    active: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall.copy(
            fontSize = 10.sp,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
        ),
        color = if (active) Color.White else Color.White.copy(alpha = 0.72f),
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) FramesAccentRed.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.10f))
            .border(
                0.8.dp,
                if (active) FramesAccentRed else Color.White.copy(alpha = 0.25f),
                RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp)
            .testTag(testTag)
    )
}

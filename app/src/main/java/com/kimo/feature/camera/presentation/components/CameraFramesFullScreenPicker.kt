package com.kimo.feature.camera.presentation.components

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.CameraIcons
import com.kimo.design.tokens.JetBrainsMonoFontFamily
import com.kimo.design.tokens.KimoHaptics
import com.kimo.feature.camera.domain.model.CameraFrameCategory
import com.kimo.feature.camera.domain.model.CameraFrameCustomization
import com.kimo.feature.camera.domain.model.CameraFrameSpec
import com.kimo.feature.camera.domain.model.CameraFrameStyleId
import com.kimo.feature.camera.domain.model.SavedFramePreset
import com.kimo.feature.camera.sensors.CameraLiveStampData
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.abs

private val PickerAccentRed = Color(0xFFD71921)

/**
 * Minimal top chevron pill shown cleanly over the camera viewfinder whenever a Frame is active.
 * Keeps the live viewfinder completely uncluttered — tapping opens the full-screen Nothing-style
 * card picker to browse, switch, or customize frames.
 */
@Composable
fun CameraFrameChevronPill(
    customization: CameraFrameCustomization,
    hapticsEnabled: Boolean,
    onOpenPicker: () -> Unit,
    onClearFrame: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    Box(
        modifier = modifier
            .cameraFrostedGlass(shape = CircleShape)
            .testTag("camera_frames_chevron_pill")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.height(36.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onOpenPicker()
                    }
                    .padding(start = 12.dp, end = 8.dp, top = 7.dp, bottom = 7.dp)
                    .testTag("camera_frames_chevron_button")
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(PickerAccentRed)
                )
                Text(
                    text = customization.spec.name,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        platformStyle = PlatformTextStyle(includeFontPadding = false)
                    ),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Icon(
                    imageVector = AppIcons.ExpandMore,
                    contentDescription = "Choose camera frame",
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(16.dp)
                )
            }

            Box(
                modifier = Modifier
                    .width(0.8.dp)
                    .height(16.dp)
                    .background(Color.White.copy(alpha = 0.18f))
            )

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clickable {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onClearFrame()
                    }
                    .testTag("camera_frames_quick_clear")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                ) {
                    Icon(
                        imageVector = AppIcons.Close,
                        contentDescription = "Turn off frame",
                        tint = Color.White.copy(alpha = 0.72f),
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

/**
 * Full-screen uncluttered Nothing OS Presets-style Frame Card Selector.
 *
 * - Matte dark canvas with generous breathing room and large rounded portrait live-preview cards.
 * - Live feed inside every card respects front-camera-only mirroring (`mirrorPreview`).
 * - Centered indicator dots strip below the carousel for effortless glanceable navigation.
 * - Tapping a card selects that frame and returns directly to the clean main camera controls.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CameraFramesFullScreenCardPicker(
    frames: List<CameraFrameSpec>,
    selectedCategory: CameraFrameCategory,
    customization: CameraFrameCustomization,
    stampData: CameraLiveStampData,
    exifSummary: String,
    savedPresets: List<SavedFramePreset> = emptyList(),
    locationPermissionGranted: Boolean,
    sensorUiRotationDeg: Float,
    hapticsEnabled: Boolean,
    mirrorPreview: Boolean,
    liveTileBitmapProvider: () -> ImageBitmap?,
    onSelectCategory: (CameraFrameCategory) -> Unit,
    onPreviewFrame: (CameraFrameStyleId) -> Unit,
    onConfirmFrame: (CameraFrameStyleId) -> Unit,
    onRequestLocationPermission: () -> Unit,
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
    BackHandler(onBack = onDismiss)

    val view = LocalView.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    var showCustomizePanel by remember { mutableStateOf(false) }

    val initialIdx = remember(frames) {
        frames.indexOfFirst { it.id == customization.frameId }.coerceAtLeast(0)
    }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialIdx)
    val snapFling = rememberSnapFlingBehavior(lazyListState = listState)

    val latestFrames by rememberUpdatedState(frames)
    val latestActiveId by rememberUpdatedState(customization.frameId)
    val latestOnPreview by rememberUpdatedState(onPreviewFrame)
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
                        latestOnPreview(targetId)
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

    val activeSpec = frames.getOrNull(centeredIndex) ?: customization.spec
    val liveBitmap = liveTileBitmapProvider()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0A0B0E).copy(alpha = 0.96f))
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("camera_frames_fullscreen_picker")
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top bar: Close + GPS status pill
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(44.dp)
                        .cameraFrostedGlass(shape = CircleShape)
                        .clickable {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onDismiss()
                        }
                        .testTag("frames_picker_close_button")
                ) {
                    Icon(
                        imageVector = AppIcons.Close,
                        contentDescription = "Close frame picker",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Text(
                    text = "FRAMES",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.6.sp
                    ),
                    color = Color.White.copy(alpha = 0.72f)
                )

                Surface(
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onRequestLocationPermission()
                    },
                    shape = CircleShape,
                    color = if (locationPermissionGranted) Color(0xFF10B981).copy(alpha = 0.18f) else Color.White.copy(alpha = 0.08f),
                    border = BorderStroke(
                        0.8.dp,
                        if (locationPermissionGranted) Color(0xFF34D399) else Color.White.copy(alpha = 0.20f)
                    ),
                    modifier = Modifier.testTag("frames_location_permission_chip")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                    ) {
                        Icon(
                            imageVector = CameraIcons.LocationPin,
                            contentDescription = "GPS stamp permission",
                            tint = if (locationPermissionGranted) Color(0xFF34D399) else Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = if (locationPermissionGranted) "GPS" else "GPS OFF",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = Color.White
                        )
                    }
                }
            }

            // Minimal monochrome category pills
            LazyRow(
                contentPadding = PaddingValues(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
            ) {
                items(CameraFrameCategory.entries, key = { it.name }) { category ->
                    val selected = category == selectedCategory
                    Text(
                        text = category.label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (selected) Color.Black else Color.White.copy(alpha = 0.72f),
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (selected) Color.White else Color.White.copy(alpha = 0.08f))
                            .clickable {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                onSelectCategory(category)
                            }
                            .padding(horizontal = 13.dp, vertical = 6.dp)
                            .testTag("frames_cat_${category.name.lowercase()}")
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            // Editorial active frame title + index subtitle (Nothing Presets aesthetic)
            Text(
                text = activeSpec.name,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontSize = 24.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.3).sp
                ),
                color = Color.White,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .padding(horizontal = 24.dp)
                    .testTag("frames_active_card_label")
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = String.format(
                    "%02d / %02d  ·  %s",
                    (centeredIndex + 1).coerceIn(1, frames.size.coerceAtLeast(1)),
                    frames.size.coerceAtLeast(1),
                    activeSpec.shortTag.uppercase()
                ),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp,
                    letterSpacing = 1.1.sp
                ),
                color = Color.White.copy(alpha = 0.56f)
            )

            // Large Hero Portrait Card Carousel
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("frames_preview_deck_host"),
                contentAlignment = Alignment.Center
            ) {
                val cardWidthDp = (maxWidth * 0.64f).coerceIn(210.dp, 290.dp)
                val cardHeightDp = (maxHeight * 0.86f).coerceIn(280.dp, 420.dp)
                val sidePadDp = ((maxWidth - cardWidthDp) / 2f).coerceAtLeast(24.dp)

                LazyRow(
                    state = listState,
                    flingBehavior = snapFling,
                    contentPadding = PaddingValues(horizontal = sidePadDp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("frames_preview_deck")
                ) {
                    itemsIndexed(
                        items = frames,
                        key = { _, item -> item.id.name }
                    ) { index, frameSpec ->
                        val isCentered = index == centeredIndex
                        val isSelected = frameSpec.id == customization.frameId

                        val cardScale by animateFloatAsState(
                            targetValue = if (isCentered) 1.0f else 0.88f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMedium
                            ),
                            label = "picker_card_scale_${frameSpec.id.name}"
                        )
                        val cardAlpha by animateFloatAsState(
                            targetValue = if (isCentered) 1.0f else 0.48f,
                            animationSpec = tween(160),
                            label = "picker_card_alpha_${frameSpec.id.name}"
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
                                .clip(RoundedCornerShape(28.dp))
                                .background(Color(0xFF13161C))
                                .border(
                                    width = if (isCentered) 1.8.dp else 0.9.dp,
                                    color = if (isCentered) Color.White.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(28.dp)
                                )
                                .clickable {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    lastSnappedIdx = index
                                    onConfirmFrame(frameSpec.id)
                                }
                                .testTag("frame_card_${frameSpec.id.name.lowercase()}")
                        ) {
                            if (liveBitmap != null) {
                                Image(
                                    bitmap = liveBitmap,
                                    contentDescription = "${frameSpec.name} frame preview",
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
                                                    Color(0xFF1E2634),
                                                    Color(0xFF10141C),
                                                    Color(frameSpec.defaultAccentHex).copy(alpha = 0.28f)
                                                )
                                            )
                                        )
                                )
                            }

                            CameraLiveFrameOverlay(
                                customization = cardCustomization,
                                stampData = stampData,
                                exifSummary = exifSummary,
                                isCompactPreviewCard = true,
                                modifier = Modifier.fillMaxSize()
                            )

                            // Clean subtle bottom tap hint on centered card only
                            if (isCentered) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .padding(bottom = 12.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.56f))
                                        .border(0.7.dp, Color.White.copy(alpha = 0.24f), CircleShape)
                                        .padding(horizontal = 12.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        text = "Tap card to apply",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = Color.White.copy(alpha = 0.90f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Centered pill-dot swatch indicator strip matching Nothing OS card picker
            LazyRow(
                contentPadding = PaddingValues(horizontal = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp)
            ) {
                itemsIndexed(frames, key = { _, item -> "dot_${item.id.name}" }) { idx, spec ->
                    val isCurrent = idx == centeredIndex
                    val dotWidth by animateDpAsState(
                        targetValue = if (isCurrent) 22.dp else 7.dp,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "picker_dot_w_$idx"
                    )
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                scope.launch {
                                    programmaticTarget = idx
                                    lastSnappedIdx = idx
                                    onPreviewFrame(spec.id)
                                    try {
                                        listState.animateScrollToItem(idx)
                                    } finally {
                                        programmaticTarget = -1
                                    }
                                }
                            }
                    ) {
                        Box(
                            modifier = Modifier
                                .height(7.dp)
                                .width(dotWidth)
                                .clip(CircleShape)
                                .background(
                                    if (isCurrent) PickerAccentRed
                                    else Color.White.copy(alpha = 0.28f)
                                )
                        )
                    }
                }
            }

            // Optional expandable inline customizer (kept collapsed so picker remains uncluttered)
            AnimatedVisibility(
                visible = showCustomizePanel,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                CameraFramesBottomDock(
                    customization = customization,
                    savedPresets = savedPresets,
                    locationPermissionGranted = locationPermissionGranted,
                    sensorUiRotationDeg = sensorUiRotationDeg,
                    hapticsEnabled = hapticsEnabled,
                    onSetBorderColor = onSetBorderColor,
                    onSetThickness = onSetThickness,
                    onSetCornerRadius = onSetCornerRadius,
                    onToggleClock = onToggleClock,
                    onToggleDate = onToggleDate,
                    onToggleLocation = onToggleLocation,
                    onToggle24Hour = onToggle24Hour,
                    onToggleExif = onToggleExif,
                    onToggleCompass = onToggleCompass,
                    onToggleAltitude = onToggleAltitude,
                    onToggleWeather = onToggleWeather,
                    onSetCaption = onSetCaption,
                    onSavePreset = onSavePreset,
                    onApplyPreset = onApplyPreset,
                    onTogglePinPreset = onTogglePinPreset,
                    onDeletePreset = onDeletePreset,
                    onResetFrame = onResetFrame,
                    onDismiss = { showCustomizePanel = false },
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }

            // Clean bottom action bar: Off · Customize · Apply
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .height(48.dp)
                        .cameraFrostedGlass(shape = CircleShape)
                        .clickable {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onConfirmFrame(CameraFrameStyleId.NONE)
                        }
                        .padding(horizontal = 18.dp)
                        .testTag("frames_picker_off_button")
                ) {
                    Text(
                        text = "Off",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White.copy(alpha = 0.90f)
                    )
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .height(48.dp)
                        .weight(1f)
                        .cameraFrostedGlass(
                            shape = CircleShape,
                            active = showCustomizePanel,
                            accentColor = if (showCustomizePanel) PickerAccentRed else null
                        )
                        .clickable {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            showCustomizePanel = !showCustomizePanel
                        }
                        .testTag("camera_frames_customize_toggle")
                ) {
                    Text(
                        text = if (showCustomizePanel) "Hide Customize" else "Customize",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White
                    )
                }

                Surface(
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onConfirmFrame(activeSpec.id)
                    },
                    shape = CircleShape,
                    color = Color.White,
                    modifier = Modifier
                        .height(48.dp)
                        .weight(1f)
                        .testTag("frames_picker_apply_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "Apply",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = Color.Black
                        )
                    }
                }
            }
        }
    }
}

package com.kimo.features.studio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import com.kimo.design.components.LocalStudioBorderless
import com.kimo.design.components.StudioSlider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.kimo.design.tokens.KimoHaptics
import com.kimo.feature.camera.domain.model.CameraFrameCatalog
import com.kimo.feature.camera.domain.model.CameraFrameCategory
import com.kimo.feature.camera.domain.model.CameraFrameCustomization
import com.kimo.feature.camera.domain.model.CameraFrameStyleId
import com.kimo.feature.camera.domain.model.MultiPanelLayoutStyle
import com.kimo.feature.camera.domain.model.MultiPanelState
import com.kimo.feature.camera.presentation.components.CameraLiveFrameOverlay
import com.kimo.feature.camera.presentation.components.computeMultiPanelNormalizedRects
import com.kimo.feature.camera.sensors.CameraLiveStampData
import kotlin.math.roundToInt

/**
 * Studio Editor panel providing 1:1 access to all 33 customizable Live Frames
 * and all 2/3/4-panel Split Collage templates with live canvas & export parity.
 */
@Composable
fun StudioFramesAndSplitPanel(
    activeFrame: CameraFrameCustomization?,
    splitCollage: MultiPanelState?,
    projectCreatedAtMs: Long,
    playheadUs: Long,
    previewModel: Any?,
    hapticsEnabled: Boolean,
    onUpdateFrame: (CameraFrameCustomization?) -> Unit,
    onUpdateSplitCollage: (MultiPanelState?) -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    var selectedTab by remember { mutableIntStateOf(if (splitCollage != null && activeFrame?.isActive != true) 1 else 0) }
    var selectedCategory by remember { mutableStateOf(CameraFrameCategory.ALL) }
    var showCaptionDialog by remember { mutableStateOf(false) }

    val frameNow = activeFrame ?: CameraFrameCustomization(frameId = CameraFrameStyleId.NONE)
    var captionDraft by remember(frameNow.customCaption, frameNow.frameId) {
        mutableStateOf(frameNow.effectiveCaption)
    }

    val filteredFrames = remember(selectedCategory) {
        CameraFrameCatalog.filtered(selectedCategory)
    }
    val stampPreview = remember(projectCreatedAtMs, playheadUs / 1_000_000L) {
        CameraLiveStampData(
            epochMillis = projectCreatedAtMs + (playheadUs / 1000L).coerceAtLeast(0L),
            locationPermissionGranted = false
        )
    }

    if (showCaptionDialog) {
        AlertDialog(
            onDismissRequest = { showCaptionDialog = false },
            title = { Text("Frame Caption Text", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = captionDraft,
                    onValueChange = { captionDraft = it.take(40) },
                    singleLine = true,
                    label = { Text("Caption / Title") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("studio_frame_caption_input")
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onUpdateFrame(frameNow.copy(customCaption = captionDraft.trim()))
                        showCaptionDialog = false
                    },
                    modifier = Modifier.testTag("studio_frame_caption_save")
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

    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("studio_frames_and_split_panel")
    ) {
        // Tab Switcher: [ 33 Live Frames | Split Collage ]
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            listOf(
                0 to "33 Frames",
                1 to "Split Collage"
            ).forEach { (idx, label) ->
                val selected = selectedTab == idx
                Surface(
                    onClick = {
                        KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                        selectedTab = idx
                    },
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = if (selected) {
                        BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                    } else if (!LocalStudioBorderless.current) {
                        BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f))
                    } else {
                        null
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag(if (idx == 0) "studio_frames_tab_frames" else "studio_frames_tab_split")
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 8.dp)) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        if (selectedTab == 0) {
            // Category pills
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(horizontal = 2.dp)
            ) {
                items(CameraFrameCategory.entries, key = { it.name }) { cat ->
                    val active = selectedCategory == cat
                    Surface(
                        onClick = {
                            KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                            selectedCategory = cat
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = if (active) {
                            BorderStroke(0.8.dp, MaterialTheme.colorScheme.primary)
                        } else if (!LocalStudioBorderless.current) {
                            BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.30f))
                        } else {
                            null
                        },
                        modifier = Modifier.testTag("studio_frame_cat_${cat.name.lowercase()}")
                    ) {
                        Text(
                            text = cat.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            // 33-Frame visual preview card carousel
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(horizontal = 2.dp),
                modifier = Modifier.testTag("studio_frames_carousel")
            ) {
                items(filteredFrames, key = { it.id.name }) { spec ->
                    val isSelected = frameNow.frameId == spec.id
                    val cardCustomization = remember(spec, frameNow, isSelected) {
                        if (isSelected) frameNow else CameraFrameCustomization(frameId = spec.id)
                    }
                    Box(
                        modifier = Modifier
                            .size(width = 86.dp, height = 114.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF101216))
                            .border(
                                width = if (isSelected) 2.dp else 0.9.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                                shape = RoundedCornerShape(14.dp)
                            )
                            .clickable {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                if (spec.id == CameraFrameStyleId.NONE) {
                                    onUpdateFrame(null)
                                } else {
                                    onUpdateFrame(
                                        frameNow.copy(
                                            frameId = spec.id,
                                            borderColorHex = null,
                                            accentColorHex = null
                                        )
                                    )
                                }
                            }
                            .testTag("studio_frame_card_${spec.id.name.lowercase()}")
                    ) {
                        if (previewModel != null) {
                            StudioPreviewModelImage(
                                model = previewModel,
                                contentDescription = spec.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.linearGradient(
                                            listOf(Color(0xFF1E2633), Color(0xFF0E1218))
                                        )
                                    )
                            )
                        }
                        CameraLiveFrameOverlay(
                            customization = cardCustomization,
                            stampData = stampPreview,
                            isCompactPreviewCard = true,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.BottomCenter)
                                .background(Color.Black.copy(alpha = 0.72f))
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = spec.name,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Inline frame color & stamp customization when a frame is active
            if (frameNow.isActive) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items(CameraFrameCatalog.customizableColorSwatches, key = { it.first }) { (label, hex) ->
                        val selected = frameNow.borderColorHex == hex
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(if (hex != null) Color(hex) else Color(0xFF232730))
                                .border(
                                    width = if (selected) 2.dp else 0.8.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                                    shape = CircleShape
                                )
                                .clickable {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    onUpdateFrame(frameNow.copy(borderColorHex = hex))
                                }
                                .testTag("studio_frame_color_${label.lowercase()}")
                        ) {
                            if (hex == null) {
                                Text("A", style = MaterialTheme.typography.labelSmall, color = Color.White)
                            }
                        }
                    }
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item("clock") {
                        StudioFrameChip("Clock", frameNow.showClockStamp, "studio_frame_toggle_clock") {
                            onUpdateFrame(frameNow.copy(showClockStamp = !frameNow.showClockStamp))
                        }
                    }
                    item("date") {
                        StudioFrameChip("Date", frameNow.showDateStamp, "studio_frame_toggle_date") {
                            onUpdateFrame(frameNow.copy(showDateStamp = !frameNow.showDateStamp))
                        }
                    }
                    item("24h") {
                        StudioFrameChip(if (frameNow.use24HourClock) "24H" else "12H", frameNow.use24HourClock, "studio_frame_toggle_24h") {
                            onUpdateFrame(frameNow.copy(use24HourClock = !frameNow.use24HourClock))
                        }
                    }
                    item("exif") {
                        StudioFrameChip("EXIF", frameNow.showExifStamp, "studio_frame_toggle_exif") {
                            onUpdateFrame(frameNow.copy(showExifStamp = !frameNow.showExifStamp))
                        }
                    }
                    item("caption") {
                        StudioFrameChip("Edit Caption", frameNow.customCaption.isNotBlank(), "studio_frame_edit_caption") {
                            captionDraft = frameNow.effectiveCaption
                            showCaptionDialog = true
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    StudioSlider(
                        label = "Border",
                        valueText = "${(frameNow.borderThicknessScale * 100).roundToInt()}%",
                        value = frameNow.borderThicknessScale,
                        onValueChange = { onUpdateFrame(frameNow.copy(borderThicknessScale = it.coerceIn(0.55f, 1.65f))) },
                        valueRange = 0.55f..1.65f,
                        compact = true,
                        hapticsEnabled = hapticsEnabled,
                        testTag = "studio_frame_border_slider",
                        modifier = Modifier.weight(1f)
                    )
                    StudioSlider(
                        label = "Corner",
                        valueText = "${frameNow.cornerRadiusDp.roundToInt()}dp",
                        value = frameNow.cornerRadiusDp,
                        onValueChange = { onUpdateFrame(frameNow.copy(cornerRadiusDp = it.coerceIn(0f, 36f))) },
                        valueRange = 0f..36f,
                        compact = true,
                        hapticsEnabled = hapticsEnabled,
                        testTag = "studio_frame_corner_slider",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        } else {
            // Split Collage Layouts Tab (2 / 3 / 4 Panels)
            val currentSplit = splitCollage ?: MultiPanelState()
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onUpdateSplitCollage(null)
                    },
                    shape = RoundedCornerShape(10.dp),
                    color = if (splitCollage == null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = if (LocalStudioBorderless.current) null else BorderStroke(0.9.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                    modifier = Modifier.testTag("studio_split_off_btn")
                ) {
                    Text(
                        text = "Single",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (splitCollage == null) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
                if (splitCollage != null) {
                    Surface(
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            val nextGutter = when {
                                splitCollage.gutterWidthDp < 2f -> 4f
                                splitCollage.gutterWidthDp < 7f -> 9f
                                else -> 0f
                            }
                            onUpdateSplitCollage(splitCollage.copy(gutterWidthDp = nextGutter))
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = if (!LocalStudioBorderless.current) BorderStroke(0.9.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)) else null,
                        modifier = Modifier.testTag("studio_split_gap_btn")
                    ) {
                        Text(
                            text = if (splitCollage.gutterWidthDp <= 0.5f) "No Gap" else "Gap ${splitCollage.gutterWidthDp.roundToInt()}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                    Surface(
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            val is3 = splitCollage.layout == MultiPanelLayoutStyle.THREE_TOP_DOWN ||
                                splitCollage.layout == MultiPanelLayoutStyle.THREE_LEFT_RIGHT
                            val is4 = splitCollage.layout == MultiPanelLayoutStyle.FOUR_TOP_DOWN ||
                                splitCollage.layout == MultiPanelLayoutStyle.FOUR_LEFT_RIGHT
                            onUpdateSplitCollage(
                                splitCollage.copy(
                                    primarySplitRatio = when {
                                        is3 -> 0.333f
                                        is4 -> 0.25f
                                        else -> 0.5f
                                    },
                                    secondarySplitRatio = when {
                                        is3 -> 0.667f
                                        is4 -> 0.5f
                                        else -> 0.5f
                                    },
                                    tertiarySplitRatio = 0.75f
                                )
                            )
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = if (!LocalStudioBorderless.current) BorderStroke(0.9.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)) else null,
                        modifier = Modifier.testTag("studio_split_even_btn")
                    ) {
                        Text(
                            text = "Reset Even",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(horizontal = 2.dp),
                modifier = Modifier.testTag("studio_split_layouts_carousel")
            ) {
                items(MultiPanelLayoutStyle.entries, key = { it.name }) { style ->
                    val selected = splitCollage?.layout == style
                    val previewState = remember(style) {
                        MultiPanelState(
                            layout = style,
                            primarySplitRatio = when (style) {
                                MultiPanelLayoutStyle.THREE_TOP_DOWN, MultiPanelLayoutStyle.THREE_LEFT_RIGHT -> 0.333f
                                MultiPanelLayoutStyle.FOUR_TOP_DOWN, MultiPanelLayoutStyle.FOUR_LEFT_RIGHT -> 0.25f
                                else -> 0.5f
                            },
                            secondarySplitRatio = when (style) {
                                MultiPanelLayoutStyle.THREE_TOP_DOWN, MultiPanelLayoutStyle.THREE_LEFT_RIGHT -> 0.667f
                                else -> 0.5f
                            },
                            tertiarySplitRatio = 0.75f
                        )
                    }
                    val rects = remember(previewState) { computeMultiPanelNormalizedRects(previewState) }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                else MaterialTheme.colorScheme.surfaceContainerLowest
                            )
                            .border(
                                width = if (selected) 1.6.dp else 0.9.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.32f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable {
                                KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                                val base = splitCollage ?: currentSplit
                                val resetPrimary = when (style) {
                                    MultiPanelLayoutStyle.THREE_TOP_DOWN, MultiPanelLayoutStyle.THREE_LEFT_RIGHT -> 0.333f
                                    MultiPanelLayoutStyle.FOUR_TOP_DOWN, MultiPanelLayoutStyle.FOUR_LEFT_RIGHT -> 0.25f
                                    else -> 0.5f
                                }
                                val resetSecondary = when (style) {
                                    MultiPanelLayoutStyle.THREE_TOP_DOWN, MultiPanelLayoutStyle.THREE_LEFT_RIGHT -> 0.667f
                                    else -> 0.5f
                                }
                                onUpdateSplitCollage(
                                    base.copy(
                                        layout = style,
                                        primarySplitRatio = resetPrimary,
                                        secondarySplitRatio = resetSecondary,
                                        tertiarySplitRatio = 0.75f
                                    )
                                )
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                            .testTag("studio_split_layout_${style.name.lowercase()}")
                    ) {
                        val strokeColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        Canvas(modifier = Modifier.size(width = 36.dp, height = 28.dp)) {
                            val gap = 2.dp.toPx()
                            val cr = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                            rects.forEach { r ->
                                val l = r.left * size.width + gap * 0.5f
                                val t = r.top * size.height + gap * 0.5f
                                val w = ((r.right - r.left) * size.width - gap).coerceAtLeast(2f)
                                val h = ((r.bottom - r.top) * size.height - gap).coerceAtLeast(2f)
                                drawRoundRect(
                                    color = strokeColor,
                                    topLeft = Offset(l, t),
                                    size = Size(w, h),
                                    cornerRadius = cr,
                                    style = Stroke(width = 1.4.dp.toPx())
                                )
                            }
                        }
                        Text(
                            text = "${style.panelCount}P · ${style.label}",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
        }
    }
}

@Composable
private fun StudioFrameChip(
    label: String,
    active: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerLowest,
        border = if (LocalStudioBorderless.current) {
            null
        } else {
            BorderStroke(
                0.8.dp,
                if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.30f)
            )
        },
        modifier = Modifier.testTag(testTag)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

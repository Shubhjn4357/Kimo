package com.kimo.features.studio

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kimo.core.model.DoodleAnimationType
import com.kimo.core.model.DoodleBrushStyle
import com.kimo.core.model.DoodleLayerSpec
import com.kimo.core.model.DoodleMotionCategory
import com.kimo.core.model.DoodlePoint
import com.kimo.core.model.DoodleStrokeSpec
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.design.components.EditsUnderlineTabRow
import com.kimo.design.components.KIMO_EDITS_SUGGESTED_COLORS
import com.kimo.design.components.KimoEditsColorPanel
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.components.StudioSettingSwitchRow
import com.kimo.design.components.StudioSlider
import com.kimo.design.components.StudioStaggeredReveal
import com.kimo.design.tokens.KimoHaptics
import java.util.Locale
import kotlin.math.roundToInt

private enum class DoodlePanelTab(val label: String, val tagSuffix: String) {
    BRUSHES("Brushes", "brush"),
    SETTINGS("Settings", "draw"),
    COLOR("Color", "color"),
    MOTION("Motion", "animate")
}

private enum class DoodleBrushCategory(val label: String) {
    ALL("All"),
    CLASSIC("Classic"),
    ANALOG("Analog"),
    DIGITAL("Digital"),
    FX("FX")
}

private enum class DoodleBrushFilter(val label: String) {
    ALL("All Brushes"),
    BOLD("Bold & Glow"),
    FINE_INK("Precision Ink"),
    SOLID("Solid Strokes")
}

private enum class DoodleMotionFilter(val label: String) {
    ALL("All Animations"),
    REVEAL_LOOP("Reveal & Loop"),
    GLOW_PULSE("Glow & Bounce"),
    SHADER_FX("Energy & Shaders")
}

private val DOODLE_COLOR_SWATCHES = listOf(
    0xFFFFFFFFL,
    0xFF0A0B0EL,
    0xFFEF4444L,
    0xFFFACC15L,
    0xFF22C55EL,
    0xFF38BDF8L,
    0xFFA855F7L,
    0xFFEC4899L,
    0xFFF97316L,
    0xFF14B8A6L
)

private val PREVIEW_SQUIGGLE_POINTS = listOf(
    DoodlePoint(0.12f, 0.72f),
    DoodlePoint(0.24f, 0.28f),
    DoodlePoint(0.36f, 0.25f),
    DoodlePoint(0.47f, 0.68f),
    DoodlePoint(0.59f, 0.72f),
    DoodlePoint(0.71f, 0.28f),
    DoodlePoint(0.86f, 0.56f)
)

/**
 * Edits-inspired Animated Doodle Studio Panel:
 * - Top 4 icon+label tabs: Brushes, Settings, Color, Motion
 * - Brushes: Category underline row (All, Classic, Analog, Digital, FX) + Filter menu + 2-col wavy stroke grid + Quick Stamps
 * - Settings: Horizontal pill-thumb Stroke Size, Opacity & Draw Speed sliders
 * - Color: Unified Ref-4 KimoEditsColorPanel ("My colors" + 5-col "Suggested")
 * - Motion: Draw speed slider, Wiggle & Loop switches + Filter menu + 2-col vertical Animations grid
 */
@Composable
fun StudioDoodlePanel(
    strokeCount: Int,
    colorHex: Long,
    strokeWidthNorm: Float,
    brushStyle: DoodleBrushStyle,
    opacity: Float,
    animation: DoodleAnimationType,
    animationSpeed: Float,
    loopAnimation: Boolean,
    hapticsEnabled: Boolean,
    onColorChange: (Long) -> Unit,
    onStrokeWidthChange: (Float) -> Unit,
    onBrushStyleChange: (DoodleBrushStyle) -> Unit,
    onOpacityChange: (Float) -> Unit,
    onAnimationChange: (DoodleAnimationType) -> Unit,
    onAnimationSpeedChange: (Float) -> Unit,
    onLoopChange: (Boolean) -> Unit,
    onUndoStroke: () -> Unit,
    onClearAll: () -> Unit,
    onCommitDoodle: () -> Unit,
    onInsertStamp: (DoodleQuickStamp) -> Unit = {},
    onReplayPreview: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    var activeTab by rememberSaveable { mutableStateOf(DoodlePanelTab.BRUSHES) }

    val infiniteTransition = rememberInfiniteTransition(label = "doodle_tile_clock")
    val previewClockState = infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 6f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 6000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "doodle_preview_sec"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("studio_doodle_panel"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header actions bar (Play/Replay, Undo, Clear, Add)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(Color(colorHex))
                )
                Text(
                    text = if (strokeCount == 0) "Draw on video above" else "$strokeCount stroke${if (strokeCount == 1) "" else "s"} • ${animation.label}",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StudioBorderlessButton(
                    text = "Replay",
                    leadingIcon = EditorIcons.Play,
                    enabled = strokeCount > 0,
                    onClick = onReplayPreview,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "doodle_replay_btn"
                )
                StudioBorderlessButton(
                    text = "Undo",
                    leadingIcon = EditorIcons.Undo,
                    enabled = strokeCount > 0,
                    onClick = onUndoStroke,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "doodle_undo_btn"
                )
                StudioBorderlessButton(
                    text = "Clear",
                    enabled = strokeCount > 0,
                    onClick = onClearAll,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "doodle_clear_btn"
                )
                Surface(
                    onClick = {
                        KimoHaptics.performPrimaryAction(view, hapticsEnabled)
                        onCommitDoodle()
                    },
                    enabled = strokeCount > 0,
                    shape = CircleShape,
                    color = if (strokeCount > 0) Color.White else Color.White.copy(alpha = 0.16f),
                    modifier = Modifier
                        .height(34.dp)
                        .testTag("doodle_save_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = AppIcons.Check,
                            contentDescription = "Save doodle to timeline",
                            tint = if (strokeCount > 0) Color(0xFF0A0B0E) else Color.White.copy(alpha = 0.45f),
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "Add",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (strokeCount > 0) Color(0xFF0A0B0E) else Color.White.copy(alpha = 0.45f)
                        )
                    }
                }
            }
        }

        // Edits-style 4 Icon + Label Tabs: Brushes | Settings | Color | Motion
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            DoodlePanelTab.entries.forEach { tab ->
                val selected = tab == activeTab
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 52.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            activeTab = tab
                        }
                        .padding(vertical = 6.dp)
                        .testTag("doodle_tab_${tab.tagSuffix}"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (tab == DoodlePanelTab.COLOR) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.sweepGradient(
                                        listOf(
                                            Color(0xFFEF4444),
                                            Color(0xFFFACC15),
                                            Color(0xFF22C55E),
                                            Color(0xFF38BDF8),
                                            Color(0xFFA855F7),
                                            Color(0xFFEF4444)
                                        )
                                    )
                                )
                                .border(
                                    width = if (selected) 2.dp else 1.dp,
                                    color = if (selected) Color.White else Color.Black.copy(alpha = 0.4f),
                                    shape = CircleShape
                                )
                        )
                    } else {
                        val tabIcon: ImageVector = when (tab) {
                            DoodlePanelTab.BRUSHES -> EditorIcons.Doodle
                            DoodlePanelTab.SETTINGS -> EditorIcons.Tune
                            DoodlePanelTab.MOTION -> EditorIcons.Motion
                            DoodlePanelTab.COLOR -> EditorIcons.ColorPalette
                        }
                        Icon(
                            imageVector = tabIcon,
                            contentDescription = tab.label,
                            tint = if (selected) Color.White else Color.White.copy(alpha = 0.56f),
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) Color.White else Color.White.copy(alpha = 0.58f),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        when (activeTab) {
            DoodlePanelTab.BRUSHES -> {
                var selectedCat by rememberSaveable { mutableStateOf(DoodleBrushCategory.ALL) }
                var brushFilter by rememberSaveable { mutableStateOf(DoodleBrushFilter.ALL) }
                var showBrushFilterMenu by remember { mutableStateOf(false) }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    EditsUnderlineTabRow(
                        items = DoodleBrushCategory.entries,
                        selectedItem = selectedCat,
                        labelProvider = { it.label },
                        onSelect = { selectedCat = it },
                        darkChrome = true,
                        hapticsEnabled = hapticsEnabled,
                        testTagPrefix = "doodle_brush_cat",
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Box {
                        val hasFilter = brushFilter != DoodleBrushFilter.ALL
                        Surface(
                            onClick = {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                showBrushFilterMenu = true
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = if (hasFilter) Color.White.copy(alpha = 0.22f) else Color(0xFF1F2430),
                            border = BorderStroke(
                                1.dp,
                                if (hasFilter) Color.White else Color.White.copy(alpha = 0.16f)
                            ),
                            modifier = Modifier
                                .defaultMinSize(minWidth = 44.dp, minHeight = 36.dp)
                                .testTag("doodle_brush_filter_button")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    imageVector = AppIcons.Filter,
                                    contentDescription = "Filter brushes",
                                    tint = Color.White,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "Filter",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = showBrushFilterMenu,
                            onDismissRequest = { showBrushFilterMenu = false }
                        ) {
                            DoodleBrushFilter.entries.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(option.label) },
                                    trailingIcon = if (brushFilter == option) {
                                        {
                                            Icon(
                                                imageVector = AppIcons.Check,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    } else null,
                                    onClick = {
                                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                                        brushFilter = option
                                        showBrushFilterMenu = false
                                    },
                                    modifier = Modifier.testTag("doodle_brush_filter_${option.name.lowercase()}")
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Reset Filter") },
                                onClick = {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    brushFilter = DoodleBrushFilter.ALL
                                    selectedCat = DoodleBrushCategory.ALL
                                    showBrushFilterMenu = false
                                },
                                modifier = Modifier.testTag("doodle_brush_filter_reset")
                            )
                        }
                    }
                }

                val filteredBrushes = remember(selectedCat, brushFilter) {
                    DoodleBrushStyle.entries.filter { style ->
                        val catMatch = selectedCat == DoodleBrushCategory.ALL ||
                            style.category.equals(selectedCat.label, ignoreCase = true)
                        val filterMatch = when (brushFilter) {
                            DoodleBrushFilter.ALL -> true
                            DoodleBrushFilter.BOLD -> style == DoodleBrushStyle.MARKER || style == DoodleBrushStyle.HIGHLIGHTER || style == DoodleBrushStyle.NEON
                            DoodleBrushFilter.FINE_INK -> style == DoodleBrushStyle.NATURAL_ROUND || style == DoodleBrushStyle.CALLIGRAPHY || style == DoodleBrushStyle.DOTTED
                            DoodleBrushFilter.SOLID -> style == DoodleBrushStyle.SIMPLE_ROUND || style == DoodleBrushStyle.NATURAL_ROUND || style == DoodleBrushStyle.MARKER
                        }
                        catMatch && filterMatch
                    }
                }

                // 2-Column vertical wavy-stroke Brush grid (matching Ref Screenshot 2)
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    filteredBrushes.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            pair.forEach { style ->
                                val selected = style == brushStyle
                                val previewColor = when (style) {
                                    DoodleBrushStyle.HIGHLIGHTER -> if (colorHex == 0xFFFFFFFFL || colorHex == 0xFF0A0B0EL) 0xFFD9F99DL else colorHex
                                    DoodleBrushStyle.NEON -> if (colorHex == 0xFFFFFFFFL || colorHex == 0xFF0A0B0EL) 0xFFC084FCL else colorHex
                                    else -> if (colorHex == 0xFF0A0B0EL) 0xFFFFFFFFL else colorHex
                                }
                                val previewSpec = remember(style, previewColor) {
                                    DoodleLayerSpec(
                                        strokes = listOf(
                                            DoodleStrokeSpec(
                                                id = "brush_${style.name}",
                                                points = PREVIEW_SQUIGGLE_POINTS,
                                                colorHex = previewColor,
                                                strokeWidthNorm = 0.088f,
                                                brushStyle = style
                                            )
                                        ),
                                        animation = DoodleAnimationType.STATIC
                                    )
                                }

                                Column(
                                    modifier = Modifier.weight(1f),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Surface(
                                        onClick = {
                                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                                            onBrushStyleChange(style)
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        color = if (selected) Color(0xFF23262E) else Color(0xFF1C1F26),
                                        border = BorderStroke(
                                            width = if (selected) 2.dp else 0.8.dp,
                                            color = if (selected) Color.White else Color.White.copy(alpha = 0.12f)
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(74.dp)
                                            .testTag("doodle_brush_${style.name.lowercase()}")
                                    ) {
                                        Canvas(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                        ) {
                                            with(StudioDoodleEngine) {
                                                drawAnimatedDoodleLayer(
                                                    spec = previewSpec,
                                                    localUs = 0L,
                                                    clipDurationUs = 1_000_000L,
                                                    isPausedAtZero = true
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = style.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (selected) Color.White else Color.White.copy(alpha = 0.65f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                            if (pair.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }

                // Quick animated vector stamps with live animated Canvas previews
                Text(
                    text = "Quick Animated Stamps (${DoodleQuickStamp.entries.size})",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.72f)
                )
                val stampAnimPhase = rememberInfiniteTransition(label = "doodle_stamp_live_preview").animateFloat(
                    initialValue = 0f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 2200, easing = LinearEasing),
                        repeatMode = RepeatMode.Restart
                    ),
                    label = "doodle_stamp_phase"
                ).value
                val quantizedStampUs = ((stampAnimPhase * 28f).toInt() / 28f * 2_200_000f).toLong()

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DoodleQuickStamp.entries.chunked(3).forEachIndexed { rowIdx, rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            rowItems.forEachIndexed { colIdx, stamp ->
                                val stampSpec = remember(stamp, colorHex, brushStyle, animation) {
                                    DoodleLayerSpec(
                                        strokes = listOf(
                                            DoodleStrokeSpec(
                                                id = "preview_${stamp.name}",
                                                points = StudioDoodleEngine.generateStampPoints(
                                                    stamp = stamp,
                                                    centerX = 0.5f,
                                                    centerY = 0.5f,
                                                    radius = 0.34f
                                                ),
                                                colorHex = colorHex,
                                                strokeWidthNorm = 0.052f,
                                                brushStyle = brushStyle,
                                                opacity = 1f
                                            )
                                        ),
                                        animation = animation,
                                        animationSpeed = 1.0f,
                                        loopAnimation = true
                                    )
                                }
                                StudioStaggeredReveal(
                                    index = rowIdx * 3 + colIdx,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Surface(
                                        onClick = {
                                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                                            onInsertStamp(stamp)
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        color = Color(0xFF181C24),
                                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("doodle_stamp_${stamp.name.lowercase()}")
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 6.dp, vertical = 6.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(44.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(Color(0xFF0E1117)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Canvas(modifier = Modifier.fillMaxSize()) {
                                                    with(StudioDoodleEngine) {
                                                        drawAnimatedDoodleLayer(
                                                            spec = stampSpec,
                                                            localUs = quantizedStampUs,
                                                            clipDurationUs = 2_200_000L
                                                        )
                                                    }
                                                }
                                            }
                                            Text(
                                                text = stamp.label,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Medium,
                                                color = Color.White.copy(alpha = 0.88f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                    }
                                }
                            }
                            repeat(3 - rowItems.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            DoodlePanelTab.SETTINGS -> {
                StudioSlider(
                    label = "Stroke Size",
                    valueText = "${(strokeWidthNorm * 1000f).roundToInt()} px",
                    value = strokeWidthNorm.coerceIn(0.005f, 0.055f),
                    onValueChange = onStrokeWidthChange,
                    valueRange = 0.005f..0.055f,
                    compact = true,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "doodle_size_slider"
                )
                StudioSlider(
                    label = "Brush Opacity",
                    valueText = "${(opacity * 100f).roundToInt()}%",
                    value = opacity.coerceIn(0.2f, 1.0f),
                    onValueChange = onOpacityChange,
                    valueRange = 0.2f..1.0f,
                    compact = true,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "doodle_opacity_slider"
                )
                StudioSlider(
                    label = "Draw Speed",
                    valueText = String.format(Locale.US, "%.1fx", animationSpeed),
                    value = animationSpeed.coerceIn(0.4f, 2.5f),
                    onValueChange = onAnimationSpeedChange,
                    valueRange = 0.4f..2.5f,
                    compact = true,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "doodle_settings_speed_slider"
                )
                Text(
                    text = "Tip: Swipe anywhere across the video canvas above to paint freehand strokes in real time.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.65f)
                )
            }

            DoodlePanelTab.COLOR -> {
                KimoEditsColorPanel(
                    selectedHex = colorHex,
                    onSelectHex = onColorChange,
                    suggestedSwatches = (DOODLE_COLOR_SWATCHES + KIMO_EDITS_SUGGESTED_COLORS)
                        .distinctBy { it and 0x00FFFFFFL }
                        .take(20),
                    darkChrome = true,
                    hapticsEnabled = hapticsEnabled,
                    pickerTitle = "Doodle Brush Color",
                    testTagPrefix = "doodle_color"
                )
            }

            DoodlePanelTab.MOTION -> {
                var selectedCategory by rememberSaveable { mutableStateOf<DoodleMotionCategory?>(null) }
                var motionFilter by rememberSaveable { mutableStateOf(DoodleMotionFilter.ALL) }
                var showMotionFilterMenu by remember { mutableStateOf(false) }

                StudioSlider(
                    label = "Draw speed",
                    valueText = String.format(Locale.US, "%.1fx", animationSpeed),
                    value = animationSpeed.coerceIn(0.4f, 2.5f),
                    onValueChange = onAnimationSpeedChange,
                    valueRange = 0.4f..2.5f,
                    compact = true,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "doodle_anim_speed_slider"
                )

                StudioSettingSwitchRow(
                    title = "Wiggle",
                    checked = animation == DoodleAnimationType.WIGGLE_BOIL,
                    onCheckedChange = { checked ->
                        onAnimationChange(if (checked) DoodleAnimationType.WIGGLE_BOIL else DoodleAnimationType.DRAW_ON)
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "doodle_wiggle_switch"
                )

                StudioSettingSwitchRow(
                    title = "Loop",
                    checked = loopAnimation,
                    onCheckedChange = onLoopChange,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "doodle_anim_loop_switch"
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Animations (${DoodleAnimationType.entries.size})",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White.copy(alpha = 0.84f)
                    )
                    Box {
                        val hasFilter = motionFilter != DoodleMotionFilter.ALL
                        Surface(
                            onClick = {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                showMotionFilterMenu = true
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = if (hasFilter) Color.White.copy(alpha = 0.22f) else Color(0xFF1F2430),
                            border = BorderStroke(
                                1.dp,
                                if (hasFilter) Color.White else Color.White.copy(alpha = 0.16f)
                            ),
                            modifier = Modifier
                                .defaultMinSize(minWidth = 44.dp, minHeight = 36.dp)
                                .testTag("doodle_motion_filter_button")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    imageVector = AppIcons.Filter,
                                    contentDescription = "Filter doodle animations",
                                    tint = Color.White,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "Filter",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = showMotionFilterMenu,
                            onDismissRequest = { showMotionFilterMenu = false }
                        ) {
                            DoodleMotionFilter.entries.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(option.label) },
                                    trailingIcon = if (motionFilter == option) {
                                        {
                                            Icon(
                                                imageVector = AppIcons.Check,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    } else null,
                                    onClick = {
                                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                                        motionFilter = option
                                        showMotionFilterMenu = false
                                    },
                                    modifier = Modifier.testTag("doodle_motion_filter_${option.name.lowercase()}")
                                )
                            }
                        }
                    }
                }

                // Category filter chips across all 44 animations
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val catChoices = listOf<DoodleMotionCategory?>(null) + DoodleMotionCategory.entries
                    catChoices.forEach { cat ->
                        val active = selectedCategory == cat
                        Surface(
                            onClick = {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                selectedCategory = cat
                            },
                            shape = CircleShape,
                            color = if (active) Color.White else Color(0xFF1F2430),
                            border = BorderStroke(
                                1.dp,
                                if (active) Color.White else Color.White.copy(alpha = 0.14f)
                            ),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 36.dp)
                                .testTag("doodle_motion_cat_${cat?.name?.lowercase() ?: "all"}")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = cat?.label ?: "All",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (active) Color(0xFF111318) else Color.White.copy(alpha = 0.85f)
                                )
                            }
                        }
                    }
                }

                val orderedAnims = remember(motionFilter, selectedCategory) {
                    val prioritized = listOf(
                        DoodleAnimationType.STATIC,
                        DoodleAnimationType.DRAW_ON,
                        DoodleAnimationType.WIGGLE_BOIL,
                        DoodleAnimationType.LIGHTNING,
                        DoodleAnimationType.XFIRE,
                        DoodleAnimationType.MATRIX,
                        DoodleAnimationType.CYBER_GLITCH,
                        DoodleAnimationType.HOLO_PLASMA
                    )
                    val allOrdered = prioritized + DoodleAnimationType.entries.filter { it !in prioritized }
                    val byFilter = when (motionFilter) {
                        DoodleMotionFilter.ALL -> allOrdered
                        DoodleMotionFilter.REVEAL_LOOP -> allOrdered.filter {
                            it.category == DoodleMotionCategory.CLASSIC || it == DoodleAnimationType.COMET_TRAIL
                        }
                        DoodleMotionFilter.GLOW_PULSE -> allOrdered.filter {
                            it.category == DoodleMotionCategory.KINETIC ||
                                it == DoodleAnimationType.NEON_PULSE ||
                                it == DoodleAnimationType.RAINBOW_SHIFT
                        }
                        DoodleMotionFilter.SHADER_FX -> allOrdered.filter {
                            it.category == DoodleMotionCategory.ENERGY ||
                                it.category == DoodleMotionCategory.CYBER ||
                                it.category == DoodleMotionCategory.PRISM
                        }
                    }
                    if (selectedCategory == null) byFilter
                    else byFilter.filter { it.category == selectedCategory || it == DoodleAnimationType.STATIC }
                }

                // Virtualized 2-Column Animations grid (scroll-paused & 20fps quantized so 44 FX scroll smoothly)
                val animGridState = rememberLazyGridState()
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    state = animGridState,
                    contentPadding = PaddingValues(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 220.dp, max = 360.dp)
                        .testTag("doodle_animations_grid")
                ) {
                    items(items = orderedAnims, key = { it.name }) { animType ->
                        val selected = animType == animation
                        val displayLabel = if (animType == DoodleAnimationType.STATIC) "None" else animType.label
                        val previewSpec = remember(animType, colorHex, brushStyle, animationSpeed) {
                            DoodleLayerSpec(
                                strokes = listOf(
                                    DoodleStrokeSpec(
                                        id = "preview_${animType.name}",
                                        points = PREVIEW_SQUIGGLE_POINTS,
                                        colorHex = if (colorHex == 0xFF0A0B0EL) 0xFFFFFFFFL else colorHex,
                                        strokeWidthNorm = 0.082f,
                                        brushStyle = brushStyle
                                    )
                                ),
                                animation = animType,
                                animationSpeed = animationSpeed,
                                loopAnimation = true
                            )
                        }

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Surface(
                                onClick = {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    onAnimationChange(animType)
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) Color(0xFF23262E) else Color(0xFF1C1F26),
                                border = BorderStroke(
                                    width = if (selected) 2.dp else 0.8.dp,
                                    color = if (selected) Color.White else Color.White.copy(alpha = 0.12f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(74.dp)
                                    .testTag("doodle_anim_${animType.name.lowercase()}")
                            ) {
                                if (animType == DoodleAnimationType.STATIC) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.fillMaxSize()
                                    ) {
                                        Icon(
                                            imageVector = AppIcons.Close,
                                            contentDescription = "None",
                                            tint = Color.White,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                } else {
                                    Canvas(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 12.dp, vertical = 10.dp)
                                    ) {
                                        val quantizedSec = if (animGridState.isScrollInProgress) {
                                            0.85f
                                        } else {
                                            (previewClockState.value * 20f).roundToInt() / 20f
                                        }
                                        val previewLocalUs = (quantizedSec * 1_000_000f).toLong()
                                        with(StudioDoodleEngine) {
                                            drawAnimatedDoodleLayer(
                                                spec = previewSpec,
                                                localUs = previewLocalUs,
                                                clipDurationUs = 2_400_000L,
                                                isPausedAtZero = false
                                            )
                                        }
                                    }
                                }
                            }
                            Text(
                                text = "$displayLabel • ${animType.badge}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (selected) Color.White else Color.White.copy(alpha = 0.65f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }
}

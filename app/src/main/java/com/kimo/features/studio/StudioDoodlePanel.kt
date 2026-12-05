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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kimo.core.model.DoodleAnimationType
import com.kimo.core.model.DoodleBrushStyle
import com.kimo.core.model.DoodleLayerSpec
import com.kimo.core.model.DoodlePoint
import com.kimo.core.model.DoodleStrokeSpec
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.design.components.EditsUnderlineTabRow
import com.kimo.design.components.KimoColorPaletteRow
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.components.StudioSettingSwitchRow
import com.kimo.design.components.StudioSlider
import com.kimo.design.tokens.KimoHaptics
import java.util.Locale
import kotlin.math.roundToInt

private enum class DoodlePanelTab(val label: String) {
    DRAW("Draw"),
    ANIMATE("Animate"),
    BRUSH("Brush")
}

private val DOODLE_COLOR_SWATCHES = listOf(
    0xFFFFFFFFL,
    0xFFFF3B5CL,
    0xFFFFD60AL,
    0xFF34D399L,
    0xFF38BDF8L,
    0xFFA78BFAL,
    0xFFFF7A00L,
    0xFF0A0B0EL
)

private val PREVIEW_SQUIGGLE_POINTS = listOf(
    DoodlePoint(0.14f, 0.72f),
    DoodlePoint(0.24f, 0.28f),
    DoodlePoint(0.36f, 0.26f),
    DoodlePoint(0.46f, 0.68f),
    DoodlePoint(0.58f, 0.72f),
    DoodlePoint(0.70f, 0.28f),
    DoodlePoint(0.86f, 0.56f)
)

/**
 * Clean minimal Animated Doodle Studio panel:
 * - Draw directly on the video canvas with finger while this panel is open
 * - Pick color (with full KimoColorPaletteRow + HSV picker), brush style, stroke size
 * - Choose from 9 live-animated built-in draw animations with real-time motion preview tiles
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
    var activeTab by rememberSaveable { mutableStateOf(DoodlePanelTab.DRAW) }

    // Continuous smooth preview clock for the live animation & brush tiles
    val infiniteTransition = rememberInfiniteTransition(label = "doodle_tile_clock")
    val previewClockSec by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 6f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 6000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "doodle_preview_sec"
    )
    val previewLocalUs = (previewClockSec * 1_000_000f).toLong()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("studio_doodle_panel"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Sleek compact top status + undo/clear/save bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                horizontalArrangement = Arrangement.spacedBy(6.dp),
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

        EditsUnderlineTabRow(
            items = DoodlePanelTab.entries,
            selectedItem = activeTab,
            labelProvider = { it.label },
            onSelect = { activeTab = it },
            darkChrome = true,
            hapticsEnabled = hapticsEnabled,
            testTagPrefix = "doodle_tab"
        )

        when (activeTab) {
            DoodlePanelTab.DRAW -> {
                KimoColorPaletteRow(
                    label = "Color",
                    swatches = DOODLE_COLOR_SWATCHES,
                    selectedHex = colorHex,
                    onSelectHex = onColorChange,
                    hapticsEnabled = hapticsEnabled,
                    testTagPrefix = "doodle_color"
                )
                // Instant animated hand-drawn vector stamps (Instagram Edits style)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DoodleQuickStamp.entries.forEach { stamp ->
                        val stampPreviewSpec = remember(stamp, colorHex, brushStyle) {
                            DoodleLayerSpec(
                                strokes = listOf(
                                    DoodleStrokeSpec(
                                        id = "stamp_tile_${stamp.name}",
                                        points = StudioDoodleEngine.generateStampPoints(
                                            stamp = stamp,
                                            centerX = 0.5f,
                                            centerY = 0.5f,
                                            radius = 0.34f
                                        ),
                                        colorHex = if (colorHex == 0xFF0A0B0EL) 0xFFFFFFFFL else colorHex,
                                        strokeWidthNorm = 0.085f,
                                        brushStyle = brushStyle
                                    )
                                ),
                                animation = DoodleAnimationType.DRAW_ON,
                                animationSpeed = 1.25f,
                                loopAnimation = true
                            )
                        }
                        Surface(
                            onClick = {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                onInsertStamp(stamp)
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFF151820),
                            border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.14f)),
                            modifier = Modifier
                                .width(64.dp)
                                .height(62.dp)
                                .testTag("doodle_stamp_${stamp.name.lowercase()}")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Canvas(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(34.dp)
                                ) {
                                    with(StudioDoodleEngine) {
                                        drawAnimatedDoodleLayer(
                                            spec = stampPreviewSpec,
                                            localUs = previewLocalUs,
                                            clipDurationUs = 1_800_000L,
                                            isPausedAtZero = false
                                        )
                                    }
                                }
                                Text(
                                    text = stamp.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.78f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
                StudioSlider(
                    label = "Stroke Size",
                    valueText = "${(strokeWidthNorm * 1000f).roundToInt()}px",
                    value = strokeWidthNorm.coerceIn(0.005f, 0.055f),
                    onValueChange = onStrokeWidthChange,
                    valueRange = 0.005f..0.055f,
                    compact = true,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "doodle_stroke_size_slider"
                )
            }

            DoodlePanelTab.ANIMATE -> {
                // Live-animated horizontal card strip of all 9 built-in draw animations
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DoodleAnimationType.entries.forEach { animType ->
                        val selected = animType == animation
                        val previewSpec = remember(animType, colorHex, brushStyle, animationSpeed) {
                            DoodleLayerSpec(
                                strokes = listOf(
                                    DoodleStrokeSpec(
                                        id = "preview_${animType.name}",
                                        points = PREVIEW_SQUIGGLE_POINTS,
                                        colorHex = if (colorHex == 0xFF0A0B0EL) 0xFFFFFFFFL else colorHex,
                                        strokeWidthNorm = 0.068f,
                                        brushStyle = brushStyle
                                    )
                                ),
                                animation = animType,
                                animationSpeed = animationSpeed,
                                loopAnimation = true
                            )
                        }
                        Surface(
                            onClick = {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                onAnimationChange(animType)
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) Color(0xFF232836) else Color(0xFF151820),
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 0.8.dp,
                                color = if (selected) Color.White else Color.White.copy(alpha = 0.12f)
                            ),
                            modifier = Modifier
                                .width(84.dp)
                                .height(86.dp)
                                .testTag("doodle_anim_${animType.name.lowercase()}")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Canvas(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                ) {
                                    with(StudioDoodleEngine) {
                                        drawAnimatedDoodleLayer(
                                            spec = previewSpec,
                                            localUs = previewLocalUs,
                                            clipDurationUs = 2_400_000L,
                                            isPausedAtZero = false
                                        )
                                    }
                                }
                                Text(
                                    text = animType.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) Color.White else Color.White.copy(alpha = 0.72f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                StudioSlider(
                    label = "Animation Speed",
                    valueText = String.format(Locale.US, "%.1fx", animationSpeed),
                    value = animationSpeed.coerceIn(0.4f, 2.5f),
                    onValueChange = onAnimationSpeedChange,
                    valueRange = 0.4f..2.5f,
                    compact = true,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "doodle_anim_speed_slider"
                )

                StudioSettingSwitchRow(
                    title = "Loop Draw Animation",
                    checked = loopAnimation,
                    onCheckedChange = onLoopChange,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "doodle_anim_loop_switch"
                )
            }

            DoodlePanelTab.BRUSH -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DoodleBrushStyle.entries.forEach { style ->
                        val selected = style == brushStyle
                        val previewSpec = remember(style, colorHex) {
                            DoodleLayerSpec(
                                strokes = listOf(
                                    DoodleStrokeSpec(
                                        id = "brush_${style.name}",
                                        points = PREVIEW_SQUIGGLE_POINTS,
                                        colorHex = if (colorHex == 0xFF0A0B0EL) 0xFFFFFFFFL else colorHex,
                                        strokeWidthNorm = 0.072f,
                                        brushStyle = style
                                    )
                                ),
                                animation = DoodleAnimationType.STATIC
                            )
                        }
                        Surface(
                            onClick = {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                onBrushStyleChange(style)
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) Color(0xFF232836) else Color(0xFF151820),
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 0.8.dp,
                                color = if (selected) Color.White else Color.White.copy(alpha = 0.12f)
                            ),
                            modifier = Modifier
                                .width(82.dp)
                                .height(78.dp)
                                .testTag("doodle_brush_${style.name.lowercase()}")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Canvas(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(42.dp)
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
                                Text(
                                    text = style.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) Color.White else Color.White.copy(alpha = 0.72f),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                StudioSlider(
                    label = "Brush Opacity",
                    valueText = "${(opacity * 100f).roundToInt()}%",
                    value = opacity.coerceIn(0.2f, 1f),
                    onValueChange = onOpacityChange,
                    valueRange = 0.2f..1f,
                    compact = true,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "doodle_opacity_slider"
                )
            }
        }
    }
}

package com.kimo.feature.camera.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoPalette
import com.kimo.feature.camera.data.camera.HardwareDslrTelemetry
import com.kimo.feature.camera.domain.model.AnamorphicDeSqueeze
import com.kimo.feature.camera.domain.model.CameraCapabilities
import com.kimo.feature.camera.domain.model.CinemaFrameGuide
import com.kimo.feature.camera.domain.model.CineMistStrength
import com.kimo.feature.camera.domain.model.DualCameraMode
import com.kimo.feature.camera.domain.model.IntervalometerMode
import com.kimo.feature.camera.domain.model.ManualProConfig
import com.kimo.feature.camera.domain.model.ProControlParameter
import com.kimo.feature.camera.domain.model.ProPresetSlot
import com.kimo.feature.camera.domain.model.SavedFramePreset
import com.kimo.feature.camera.domain.model.SavedProPreset
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt

private val CINEMA_SHUTTER_STOPS_NS = longArrayOf(
    250_000L,       // 1/4000
    500_000L,       // 1/2000
    1_000_000L,     // 1/1000
    2_000_000L,     // 1/500
    4_000_000L,     // 1/250
    8_333_333L,     // 1/120
    16_666_666L,    // 1/60
    20_833_333L,    // 1/48
    33_333_333L,    // 1/30
    66_666_666L,    // 1/15
    125_000_000L,   // 1/8
    250_000_000L    // 1/4
)

internal fun formatProShutterNs(ns: Long): String {
    if (ns <= 0L) return "AUTO"
    val sec = ns / 1_000_000_000.0
    return if (sec >= 0.35) {
        String.format(java.util.Locale.US, "%.1fs", sec)
    } else {
        val denom = (1.0 / sec).roundToInt().coerceAtLeast(1)
        "1/$denom"
    }
}

/**
 * Integrated, backgroundless Pro Camera Control Deck matching Filter & Effect HUD ergonomics:
 * - ZERO container box or opaque backdrop — floats cleanly over the live camera image.
 * - Row 1: Card-style visual preview carousel (`IRE`, `HIST`, `PEAK`, `ZEBRA`, `MIST`, `180°`, `C1`–`C3`, `SPLIT`, `TRAILS`, `INTVL`, `ANAM`, `GUIDE`, `DUAL`, `MIC`).
 * - Row 2: Borderless editorial `ISO · S · MF · WB · AUTO` underlined text controls (plus inline Rack Focus when MF active).
 * - Row 3: Minimal hairline precision scrub slider directly over the viewfinder.
 * (PHOTO / VIDEO sub-mode is cleanly integrated in the top bar without pills.)
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CameraProModeHud(
    config: ManualProConfig,
    capabilities: CameraCapabilities,
    telemetry: HardwareDslrTelemetry,
    anamorphic: AnamorphicDeSqueeze,
    frameGuide: CinemaFrameGuide,
    dualCameraMode: DualCameraMode,
    hapticsEnabled: Boolean,
    liveHistogramBins: List<Float> = emptyList(),
    savedPresets: Map<ProPresetSlot, SavedProPreset> = emptyMap(),
    pinnedQuickRecipes: List<SavedFramePreset> = emptyList(),
    onSetSubModeVideo: (Boolean) -> Unit = {},
    onSelectParameter: (ProControlParameter) -> Unit,
    onSetIso: (Int?) -> Unit,
    onSetShutterNs: (Long?) -> Unit,
    onSetFocusDiopters: (Float?) -> Unit,
    onSetWhiteBalanceKelvin: (Int?) -> Unit,
    onToggleFocusPeaking: () -> Unit,
    onToggleZebraStripes: () -> Unit,
    onToggleFalseColor: () -> Unit = {},
    onCycleCineMist: () -> Unit = {},
    onToggleShutter180Lock: () -> Unit = {},
    onToggleHistogram: () -> Unit,
    onCycleAnamorphic: () -> Unit,
    onCycleFrameGuide: () -> Unit,
    onCycleDualCamera: () -> Unit,
    onTapPreset: (ProPresetSlot) -> Unit = {},
    onLongPressSavePreset: (ProPresetSlot) -> Unit = {},
    onTapPinnedRecipe: (SavedFramePreset) -> Unit = {},
    onSetRackPointA: () -> Unit = {},
    onSetRackPointB: () -> Unit = {},
    onCycleRackSpeed: () -> Unit = {},
    onTriggerRackPull: () -> Unit = {},
    onToggleSplitScreen: () -> Unit = {},
    onToggleLightTrails: () -> Unit = {},
    onCycleIntervalometer: () -> Unit = {},
    onToggleIntervalometerRun: () -> Unit = {},
    onCycleMicGain: () -> Unit = {},
    onToggleHeadphoneMonitor: () -> Unit = {},
    onResetSelectedToAuto: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val activeAccent = Color(0xFF00E5FF)
    val legibleShadow = Shadow(
        color = Color.Black.copy(alpha = 0.80f),
        offset = Offset(0f, 1.5f),
        blurRadius = 5f
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("camera_pro_mode_hud"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Row 1: Filter/Effect-style preview cards for Pro tools & C1/C2/C3 presets (no background bar)
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("pro_preview_card_carousel"),
            contentPadding = PaddingValues(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // IRE False Color preview card (7-band cinema spectrum)
            item(key = "ire") {
                ProVisualPreviewCard(
                    title = "IRE",
                    subtitle = if (config.falseColorEnabled) "ON" else null,
                    active = config.falseColorEnabled,
                    accent = Color(0xFFFF66B2),
                    testTag = "pro_toggle_false_color",
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onToggleFalseColor()
                    }
                ) {
                    val bands = listOf(
                        Color(0xFF7B1FA2),
                        Color(0xFF1565C0),
                        Color(0xFF00ACC1),
                        Color(0xFF43A047),
                        Color(0xFFF48FB1),
                        Color(0xFFFDD835),
                        Color(0xFFE53935)
                    )
                    val bw = size.width / bands.size
                    bands.forEachIndexed { idx, col ->
                        drawRect(
                            color = col.copy(alpha = if (config.falseColorEnabled) 0.92f else 0.72f),
                            topLeft = Offset(idx * bw, 0f),
                            size = Size(bw + 0.5f, size.height)
                        )
                    }
                }
            }

            // Live Exposure Histogram preview card
            item(key = "hist") {
                ProVisualPreviewCard(
                    title = "HIST",
                    subtitle = if (config.histogramEnabled) "LIVE" else null,
                    active = config.histogramEnabled,
                    accent = Color.White,
                    testTag = "pro_toggle_histogram",
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onToggleHistogram()
                    }
                ) {
                    val bins = if (liveHistogramBins.size >= 8) {
                        liveHistogramBins
                    } else {
                        listOf(0.18f, 0.35f, 0.62f, 0.85f, 0.78f, 0.52f, 0.34f, 0.22f, 0.48f, 0.68f, 0.42f, 0.16f)
                    }
                    val path = Path().apply {
                        val stepX = size.width / (bins.size - 1).coerceAtLeast(1)
                        moveTo(0f, size.height)
                        bins.forEachIndexed { idx, v ->
                            val y = size.height * (1f - v.coerceIn(0.05f, 0.95f) * 0.82f)
                            lineTo(idx * stepX, y)
                        }
                        lineTo(size.width, size.height)
                        close()
                    }
                    drawPath(
                        path = path,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.85f),
                                Color.White.copy(alpha = 0.18f)
                            )
                        )
                    )
                    drawLine(
                        color = Color.White.copy(alpha = 0.25f),
                        start = Offset(size.width * 0.5f, 0f),
                        end = Offset(size.width * 0.5f, size.height),
                        strokeWidth = 0.8.dp.toPx()
                    )
                }
            }

            // Custom Pro Presets C1 / C2 / C3 preview cards (tap recall/save, long-press overwrite)
            ProPresetSlot.entries.forEach { slot ->
                item(key = "preset_${slot.name}") {
                    val saved = savedPresets[slot]
                    val isSelected = config.activePresetSlot == slot
                    val previewSub = when {
                        saved?.iso != null -> "I${saved.iso}"
                        saved?.whiteBalanceKelvin != null -> "${saved.whiteBalanceKelvin / 100}00K"
                        saved != null -> "SAVED"
                        else -> "HOLD"
                    }
                    val kelvinTint = when {
                        (saved?.whiteBalanceKelvin ?: 5500) <= 4200 -> Color(0xFF4FC3F7)
                        (saved?.whiteBalanceKelvin ?: 5500) >= 6200 -> Color(0xFFFFB74D)
                        else -> Color(0xFFFFD54F)
                    }
                    ProVisualPreviewCard(
                        title = slot.label,
                        subtitle = previewSub,
                        active = isSelected,
                        accent = if (saved != null) KimoPalette.FocusGold else Color.White,
                        testTag = "pro_preset_${slot.name.lowercase()}",
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onTapPreset(slot)
                        },
                        onLongClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onLongPressSavePreset(slot)
                        }
                    ) {
                        drawRect(
                            brush = Brush.linearGradient(
                                colors = if (saved != null) {
                                    listOf(
                                        kelvinTint.copy(alpha = 0.45f),
                                        Color(0xFF1A1E28).copy(alpha = 0.82f)
                                    )
                                } else {
                                    listOf(
                                        Color.White.copy(alpha = 0.14f),
                                        Color.Black.copy(alpha = 0.46f)
                                    )
                                }
                            )
                        )
                        // Subtle aperture dial ticks
                        val cx = size.width * 0.5f
                        val cy = size.height * 0.44f
                        val r = size.minDimension * 0.28f
                        drawCircle(
                            color = (if (saved != null) KimoPalette.FocusGold else Color.White).copy(alpha = 0.72f),
                            radius = r,
                            center = Offset(cx, cy),
                            style = Stroke(width = 1.2.dp.toPx())
                        )
                        if (saved != null) {
                            drawCircle(
                                color = KimoPalette.FocusGold,
                                radius = 2.6.dp.toPx(),
                                center = Offset(cx, cy)
                            )
                        }
                    }
                }
            }

            // Pinned Dual / Frame Recipes right next to C1-C3 (up to 2) for 1-tap switching
            pinnedQuickRecipes.take(2).forEachIndexed { idx, recipe ->
                item(key = "pinned_recipe_${recipe.id}") {
                    val split = recipe.multiPanel
                    val recipeTitle = recipe.name.uppercase().take(6)
                    val recipeSub = split?.layout?.shortLabel ?: recipe.customization.spec.shortTag
                    val frameAccent = if (recipe.customization.isActive) {
                        Color(recipe.customization.effectiveAccentHex)
                    } else {
                        activeAccent
                    }
                    ProVisualPreviewCard(
                        title = recipeTitle,
                        subtitle = recipeSub,
                        active = split != null && dualCameraMode != DualCameraMode.OFF,
                        accent = frameAccent,
                        testTag = "pro_pinned_dual_recipe_$idx",
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onTapPinnedRecipe(recipe)
                        }
                    ) {
                        if (split != null) {
                            val rects = computeMultiPanelNormalizedRects(split)
                            val gap = 3.dp.toPx()
                            val cr = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx())
                            rects.forEachIndexed { slotIdx, r ->
                                val left = r.left * size.width + gap
                                val top = r.top * size.height + gap
                                val w = ((r.right - r.left) * size.width - gap * 2f).coerceAtLeast(3f)
                                val h = ((r.bottom - r.top) * size.height - gap * 2f).coerceAtLeast(3f)
                                drawRoundRect(
                                    color = if (slotIdx == 0) frameAccent.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.20f),
                                    topLeft = Offset(left, top),
                                    size = Size(w, h),
                                    cornerRadius = cr
                                )
                                drawRoundRect(
                                    color = if (slotIdx == 0) frameAccent else Color.White.copy(alpha = 0.85f),
                                    topLeft = Offset(left, top),
                                    size = Size(w, h),
                                    cornerRadius = cr,
                                    style = Stroke(width = 1.1.dp.toPx())
                                )
                            }
                        } else {
                            val m = 7.dp.toPx()
                            drawRoundRect(
                                color = frameAccent.copy(alpha = 0.85f),
                                topLeft = Offset(m, m * 0.7f),
                                size = Size(size.width - m * 2f, size.height - m * 1.9f),
                                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                                style = Stroke(width = 1.6.dp.toPx())
                            )
                        }
                    }
                }
            }

            // Focus Peaking preview card
            item(key = "peak") {
                ProVisualPreviewCard(
                    title = "PEAK",
                    subtitle = if (config.focusPeakingEnabled) "ON" else null,
                    active = config.focusPeakingEnabled,
                    accent = activeAccent,
                    testTag = "pro_toggle_peaking",
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onToggleFocusPeaking()
                    }
                ) {
                    val m = 8.dp.toPx()
                    drawRoundRect(
                        color = activeAccent.copy(alpha = if (config.focusPeakingEnabled) 0.95f else 0.65f),
                        topLeft = Offset(m, m * 0.7f),
                        size = Size(size.width - m * 2f, size.height - m * 1.9f),
                        cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx()),
                        style = Stroke(width = 1.6.dp.toPx())
                    )
                    drawCircle(
                        color = activeAccent.copy(alpha = 0.85f),
                        radius = 3.dp.toPx(),
                        center = Offset(size.width * 0.5f, size.height * 0.42f)
                    )
                }
            }

            // Zebra Stripes preview card
            item(key = "zebra") {
                ProVisualPreviewCard(
                    title = "ZEBRA",
                    subtitle = if (config.zebraStripesEnabled) "95%" else null,
                    active = config.zebraStripesEnabled,
                    accent = Color(0xFFFF5252),
                    testTag = "pro_toggle_zebra",
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onToggleZebraStripes()
                    }
                ) {
                    val step = 7.dp.toPx()
                    var x = -size.height
                    while (x < size.width + size.height) {
                        drawLine(
                            color = Color(0xFFFF5252).copy(alpha = if (config.zebraStripesEnabled) 0.85f else 0.52f),
                            start = Offset(x, 0f),
                            end = Offset(x + size.height, size.height),
                            strokeWidth = 2.4.dp.toPx()
                        )
                        x += step
                    }
                }
            }

            // Cine Black Mist Halation preview card
            item(key = "mist") {
                val active = config.cineMistStrength != CineMistStrength.OFF
                ProVisualPreviewCard(
                    title = "MIST",
                    subtitle = if (active) config.cineMistStrength.label else null,
                    active = active,
                    accent = Color(0xFFFFE0B2),
                    testTag = "pro_cycle_cine_mist",
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onCycleCineMist()
                    }
                ) {
                    val center = Offset(size.width * 0.5f, size.height * 0.42f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFFFFF3E0).copy(alpha = 0.92f),
                                Color(0xFFFFB74D).copy(alpha = 0.42f),
                                Color.Transparent
                            ),
                            center = center,
                            radius = size.minDimension * 0.56f
                        ),
                        radius = size.minDimension * 0.56f,
                        center = center
                    )
                }
            }

            // 180-degree Cinema Shutter Lock preview card
            item(key = "shutter180") {
                ProVisualPreviewCard(
                    title = "180°",
                    subtitle = if (config.shutterAngle180Locked) "LOCK" else null,
                    active = config.shutterAngle180Locked,
                    accent = KimoPalette.FocusGold,
                    testTag = "pro_toggle_shutter_180",
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onToggleShutter180Lock()
                    }
                ) {
                    val r = size.minDimension * 0.32f
                    val topLeft = Offset(size.width * 0.5f - r, size.height * 0.42f - r)
                    drawArc(
                        color = KimoPalette.FocusGold.copy(alpha = if (config.shutterAngle180Locked) 0.95f else 0.65f),
                        startAngle = -90f,
                        sweepAngle = 180f,
                        useCenter = true,
                        topLeft = topLeft,
                        size = Size(r * 2f, r * 2f)
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.55f),
                        radius = r,
                        center = Offset(size.width * 0.5f, size.height * 0.42f),
                        style = Stroke(width = 1.2.dp.toPx())
                    )
                }
            }

            // Before/After Split-Screen Look comparison card
            item(key = "split") {
                ProVisualPreviewCard(
                    title = "SPLIT",
                    subtitle = if (config.splitScreenEnabled) "A|B" else null,
                    active = config.splitScreenEnabled,
                    accent = KimoPalette.FocusGold,
                    testTag = "pro_toggle_split_screen",
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onToggleSplitScreen()
                    }
                ) {
                    drawRect(
                        color = Color(0xFF4B5563).copy(alpha = 0.55f),
                        topLeft = Offset.Zero,
                        size = Size(size.width * 0.5f, size.height)
                    )
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(Color(0xFFFF8A65).copy(alpha = 0.68f), Color(0xFF26A69A).copy(alpha = 0.68f))
                        ),
                        topLeft = Offset(size.width * 0.5f, 0f),
                        size = Size(size.width * 0.5f, size.height)
                    )
                    drawLine(
                        color = Color.White,
                        start = Offset(size.width * 0.5f, 0f),
                        end = Offset(size.width * 0.5f, size.height),
                        strokeWidth = 1.4.dp.toPx()
                    )
                }
            }

            // GPU Light Trails persistence card
            item(key = "trails") {
                ProVisualPreviewCard(
                    title = "TRAILS",
                    subtitle = if (config.lightTrailsEnabled) "ON" else null,
                    active = config.lightTrailsEnabled,
                    accent = Color(0xFFFFB74D),
                    testTag = "pro_toggle_light_trails",
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onToggleLightTrails()
                    }
                ) {
                    val p1 = Path().apply {
                        moveTo(4.dp.toPx(), size.height * 0.68f)
                        quadraticTo(size.width * 0.48f, size.height * 0.14f, size.width - 4.dp.toPx(), size.height * 0.52f)
                    }
                    val p2 = Path().apply {
                        moveTo(6.dp.toPx(), size.height * 0.80f)
                        quadraticTo(size.width * 0.56f, size.height * 0.30f, size.width - 4.dp.toPx(), size.height * 0.66f)
                    }
                    drawPath(p1, Color(0xFFFFD54F), style = Stroke(width = 2.dp.toPx()))
                    drawPath(p2, Color(0xFFFF5252).copy(alpha = 0.85f), style = Stroke(width = 1.6.dp.toPx()))
                }
            }

            // Intervalometer time-lapse burst card (tap cycles interval, long-press toggles run)
            item(key = "interval") {
                val active = config.intervalometerMode != IntervalometerMode.OFF
                val sub = when {
                    config.intervalRunning -> "${config.intervalShotsCaptured}●"
                    active -> config.intervalometerMode.label
                    else -> null
                }
                ProVisualPreviewCard(
                    title = "INTVL",
                    subtitle = sub,
                    active = active || config.intervalRunning,
                    accent = if (config.intervalRunning) KimoPalette.RecordingCrimson else activeAccent,
                    testTag = "pro_cycle_intervalometer",
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        if (config.intervalRunning) {
                            onToggleIntervalometerRun()
                        } else {
                            onCycleIntervalometer()
                        }
                    },
                    onLongClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onToggleIntervalometerRun()
                    }
                ) {
                    val cx = size.width * 0.5f
                    val cy = size.height * 0.42f
                    val r = size.minDimension * 0.30f
                    drawCircle(
                        color = (if (config.intervalRunning) KimoPalette.RecordingCrimson else activeAccent).copy(alpha = 0.82f),
                        radius = r,
                        center = Offset(cx, cy),
                        style = Stroke(width = 1.4.dp.toPx())
                    )
                    drawLine(
                        color = Color.White,
                        start = Offset(cx, cy),
                        end = Offset(cx, cy - r * 0.62f),
                        strokeWidth = 1.5.dp.toPx()
                    )
                    drawLine(
                        color = Color.White,
                        start = Offset(cx, cy),
                        end = Offset(cx + r * 0.46f, cy + r * 0.25f),
                        strokeWidth = 1.3.dp.toPx()
                    )
                }
            }

            // Anamorphic De-Squeeze card
            item(key = "anam") {
                val active = anamorphic != AnamorphicDeSqueeze.OFF
                ProVisualPreviewCard(
                    title = "ANAM",
                    subtitle = if (active) anamorphic.label else null,
                    active = active,
                    accent = KimoPalette.FocusGold,
                    testTag = "pro_toggle_anamorphic",
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onCycleAnamorphic()
                    }
                ) {
                    val barH = size.height * 0.20f
                    drawRect(Color.Black.copy(alpha = 0.72f), Offset.Zero, Size(size.width, barH))
                    drawRect(Color.Black.copy(alpha = 0.72f), Offset(0f, size.height - barH), Size(size.width, barH))
                    drawLine(
                        color = KimoPalette.FocusGold.copy(alpha = 0.78f),
                        start = Offset(4.dp.toPx(), size.height * 0.44f),
                        end = Offset(size.width - 4.dp.toPx(), size.height * 0.44f),
                        strokeWidth = 1.2.dp.toPx()
                    )
                }
            }

            // Cinema Frame Guide card
            item(key = "guide") {
                val active = frameGuide != CinemaFrameGuide.OFF
                ProVisualPreviewCard(
                    title = "GUIDE",
                    subtitle = if (active) frameGuide.label else null,
                    active = active,
                    accent = KimoPalette.FocusGold,
                    testTag = "pro_toggle_guide",
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onCycleFrameGuide()
                    }
                ) {
                    val pad = 7.dp.toPx()
                    drawRect(
                        color = Color.White.copy(alpha = if (active) 0.90f else 0.55f),
                        topLeft = Offset(pad, pad),
                        size = Size(size.width - pad * 2f, size.height * 0.58f),
                        style = Stroke(width = 1.1.dp.toPx())
                    )
                }
            }

            // Dual-Camera Director Mode card
            item(key = "dual") {
                val active = dualCameraMode != DualCameraMode.OFF
                ProVisualPreviewCard(
                    title = "DUAL",
                    subtitle = if (active) dualCameraMode.label else null,
                    active = active,
                    accent = activeAccent,
                    testTag = "pro_toggle_dual_cam",
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onCycleDualCamera()
                    }
                ) {
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.45f),
                        topLeft = Offset(6.dp.toPx(), 6.dp.toPx()),
                        size = Size(size.width - 12.dp.toPx(), size.height * 0.58f),
                        cornerRadius = CornerRadius(4.dp.toPx()),
                        style = Stroke(width = 1.1.dp.toPx())
                    )
                    drawRoundRect(
                        color = activeAccent.copy(alpha = 0.85f),
                        topLeft = Offset(size.width * 0.52f, 9.dp.toPx()),
                        size = Size(size.width * 0.30f, size.height * 0.28f),
                        cornerRadius = CornerRadius(3.dp.toPx())
                    )
                }
            }

            // External Mic Gain & Headphone Monitor card (tap cycles gain, long-press toggles monitor)
            item(key = "mic") {
                val active = config.micGainPreset.boostDb > 0f || config.headphoneMonitorEnabled
                ProVisualPreviewCard(
                    title = "MIC",
                    subtitle = if (config.headphoneMonitorEnabled) "${config.micGainPreset.label}·🎧" else config.micGainPreset.label,
                    active = active,
                    accent = Color(0xFF4CAF50),
                    testTag = "pro_cycle_mic_gain",
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onCycleMicGain()
                    },
                    onLongClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onToggleHeadphoneMonitor()
                    }
                ) {
                    val heights = listOf(0.28f, 0.54f, 0.78f, 0.44f, 0.66f)
                    val barW = 3.dp.toPx()
                    val gap = 4.dp.toPx()
                    val totalW = heights.size * barW + (heights.size - 1) * gap
                    val startX = (size.width - totalW) * 0.5f
                    val baseY = size.height * 0.64f
                    heights.forEachIndexed { idx, h ->
                        val bh = size.height * 0.45f * h
                        drawRoundRect(
                            color = if (idx == 2) Color(0xFFFFD54F) else Color(0xFF66BB6A),
                            topLeft = Offset(startX + idx * (barW + gap), baseY - bh),
                            size = Size(barW, bh),
                            cornerRadius = CornerRadius(2.dp.toPx())
                        )
                    }
                }
            }
        }

        // Inline borderless Rack Focus strip (only visible when MF is selected or A/B points set)
        if (config.selectedParameter == ProControlParameter.FOCUS ||
            config.canRackFocusPull ||
            config.rackFocusPointA != null ||
            config.rackFocusPointB != null
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ProBorderlessAction(
                    label = if (config.rackFocusPointA != null) "A ✓" else "SET A",
                    active = config.rackFocusPointA != null,
                    accent = activeAccent,
                    shadow = legibleShadow,
                    testTag = "pro_rack_set_a",
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onSetRackPointA()
                    }
                )
                ProBorderlessAction(
                    label = if (config.rackFocusPointB != null) "B ✓" else "SET B",
                    active = config.rackFocusPointB != null,
                    accent = activeAccent,
                    shadow = legibleShadow,
                    testTag = "pro_rack_set_b",
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onSetRackPointB()
                    }
                )
                ProBorderlessAction(
                    label = config.rackFocusSpeed.label,
                    active = false,
                    accent = Color.White,
                    shadow = legibleShadow,
                    testTag = "pro_rack_speed",
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onCycleRackSpeed()
                    }
                )
                if (config.canRackFocusPull) {
                    ProBorderlessAction(
                        label = when {
                            config.rackFocusPulling -> "PULLING…"
                            config.rackFocusAtB -> "PULL B→A"
                            else -> "PULL A→B"
                        },
                        active = true,
                        accent = if (config.rackFocusPulling) KimoPalette.FocusGold else activeAccent,
                        shadow = legibleShadow,
                        testTag = "pro_rack_pull",
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onTriggerRackPull()
                        }
                    )
                }
            }
        }

        // Row 2: Borderless, clean editorial ISO / S / MF / WB / AUTO text controls directly over preview
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val isoText = config.iso?.toString() ?: telemetry.iso.takeIf { it > 0 }?.toString() ?: "AUTO"
            val shutterText = config.shutterSpeedNs?.let(::formatProShutterNs)
                ?: telemetry.exposureTimeNs.takeIf { it > 0L }?.let(::formatProShutterNs)
                ?: "AUTO"
            val focusText = config.focusDistanceDiopters?.let { d ->
                if (d <= 0.1f) "∞" else String.format(java.util.Locale.US, "%.1fD", d)
            } ?: "AF"
            val wbText = config.whiteBalanceKelvin?.let { "${it}K" } ?: "AWB"

            ProBorderlessParamTab(
                title = "ISO",
                value = isoText,
                selected = config.selectedParameter == ProControlParameter.ISO,
                isManual = config.iso != null,
                shadow = legibleShadow,
                testTag = "pro_param_iso",
                modifier = Modifier.weight(1f),
                onClick = {
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    onSelectParameter(ProControlParameter.ISO)
                }
            )
            ProBorderlessParamTab(
                title = "S",
                value = shutterText,
                selected = config.selectedParameter == ProControlParameter.SHUTTER,
                isManual = config.shutterSpeedNs != null,
                shadow = legibleShadow,
                testTag = "pro_param_shutter",
                modifier = Modifier.weight(1f),
                onClick = {
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    onSelectParameter(ProControlParameter.SHUTTER)
                }
            )
            ProBorderlessParamTab(
                title = "MF",
                value = focusText,
                selected = config.selectedParameter == ProControlParameter.FOCUS,
                isManual = config.focusDistanceDiopters != null,
                shadow = legibleShadow,
                testTag = "pro_param_focus",
                modifier = Modifier.weight(1f),
                onClick = {
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    onSelectParameter(ProControlParameter.FOCUS)
                }
            )
            ProBorderlessParamTab(
                title = "WB",
                value = wbText,
                selected = config.selectedParameter == ProControlParameter.WHITE_BALANCE,
                isManual = config.whiteBalanceKelvin != null,
                shadow = legibleShadow,
                testTag = "pro_param_wb",
                modifier = Modifier.weight(1f),
                onClick = {
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    onSelectParameter(ProControlParameter.WHITE_BALANCE)
                }
            )

            val selectedIsManual = when (config.selectedParameter) {
                ProControlParameter.ISO -> config.iso != null
                ProControlParameter.SHUTTER -> config.shutterSpeedNs != null
                ProControlParameter.FOCUS -> config.focusDistanceDiopters != null
                ProControlParameter.WHITE_BALANCE -> config.whiteBalanceKelvin != null
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onResetSelectedToAuto()
                    }
                    .padding(horizontal = 8.dp, vertical = 6.dp)
                    .testTag("pro_param_auto_reset")
            ) {
                Text(
                    text = "AUTO",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.7.sp,
                        shadow = legibleShadow
                    ),
                    color = if (selectedIsManual) KimoPalette.FocusGold else Color.White.copy(alpha = 0.56f)
                )
            }
        }

        // Row 3: Minimal hairline precision scrub slider directly over preview (no dark container)
        Box(modifier = Modifier.padding(horizontal = 16.dp)) {
            when (config.selectedParameter) {
                ProControlParameter.ISO -> {
                    val minIso = capabilities.isoRangeMin.coerceAtLeast(50).toFloat()
                    val maxIso = capabilities.isoRangeMax.coerceAtLeast(minIso.toInt() + 100).toFloat()
                    val curIso = (config.iso ?: telemetry.iso.takeIf { it > 0 } ?: 200).toFloat().coerceIn(minIso, maxIso)
                    val logMin = ln(minIso.toDouble())
                    val logMax = ln(maxIso.toDouble())
                    val norm = ((ln(curIso.toDouble()) - logMin) / (logMax - logMin).coerceAtLeast(0.01)).toFloat().coerceIn(0f, 1f)
                    ProPrecisionSliderRow(
                        leftLabel = "${minIso.toInt()}",
                        rightLabel = "${maxIso.toInt()}",
                        value = norm,
                        shadow = legibleShadow,
                        testTag = "pro_slider_iso",
                        onValueChange = { t ->
                            val nextIso = exp(logMin + t.coerceIn(0f, 1f) * (logMax - logMin)).roundToInt()
                                .coerceIn(minIso.toInt(), maxIso.toInt())
                            onSetIso(nextIso)
                        }
                    )
                }
                ProControlParameter.SHUTTER -> {
                    val validStops = CINEMA_SHUTTER_STOPS_NS.filter {
                        it in capabilities.shutterRangeMinNs..capabilities.shutterRangeMaxNs
                    }.ifEmpty { CINEMA_SHUTTER_STOPS_NS.toList() }
                    val curNs = config.shutterSpeedNs ?: telemetry.exposureTimeNs.takeIf { it > 0L } ?: 16_666_666L
                    val nearestIdx = validStops.indices.minByOrNull { kotlin.math.abs(validStops[it] - curNs) } ?: 0
                    val norm = if (validStops.size > 1) nearestIdx.toFloat() / (validStops.size - 1).toFloat() else 0.5f
                    ProPrecisionSliderRow(
                        leftLabel = formatProShutterNs(validStops.first()),
                        rightLabel = formatProShutterNs(validStops.last()),
                        value = norm,
                        shadow = legibleShadow,
                        testTag = "pro_slider_shutter",
                        onValueChange = { t ->
                            val idx = (t.coerceIn(0f, 1f) * (validStops.size - 1)).roundToInt()
                                .coerceIn(0, validStops.lastIndex)
                            onSetShutterNs(validStops[idx])
                        }
                    )
                }
                ProControlParameter.FOCUS -> {
                    val maxDiopters = capabilities.minFocusDistanceDiopters.takeIf { it > 0.2f } ?: 10f
                    val curDiopters = (config.focusDistanceDiopters ?: telemetry.focusDistanceDiopters).coerceIn(0f, maxDiopters)
                    val norm = (curDiopters / maxDiopters).coerceIn(0f, 1f)
                    ProPrecisionSliderRow(
                        leftLabel = "∞",
                        rightLabel = "MACRO",
                        value = norm,
                        shadow = legibleShadow,
                        testTag = "pro_slider_focus",
                        onValueChange = { t ->
                            onSetFocusDiopters((t.coerceIn(0f, 1f) * maxDiopters))
                        }
                    )
                }
                ProControlParameter.WHITE_BALANCE -> {
                    val minK = 2500f
                    val maxK = 8000f
                    val curK = (config.whiteBalanceKelvin ?: 5500).toFloat().coerceIn(minK, maxK)
                    val norm = ((curK - minK) / (maxK - minK)).coerceIn(0f, 1f)
                    ProPrecisionSliderRow(
                        leftLabel = "2500K",
                        rightLabel = "8000K",
                        value = norm,
                        shadow = legibleShadow,
                        testTag = "pro_slider_wb",
                        onValueChange = { t ->
                            val snapped = ((minK + t.coerceIn(0f, 1f) * (maxK - minK)) / 100f).roundToInt() * 100
                            onSetWhiteBalanceKelvin(snapped.coerceIn(2500, 8000))
                        }
                    )
                }
            }
        }
    }
}

/**
 * Filter/Effect-style translucent visual preview card for Pro camera tools (IRE, HIST, C1–C3, PEAK, etc.).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ProVisualPreviewCard(
    title: String,
    subtitle: String?,
    active: Boolean,
    accent: Color,
    testTag: String,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    previewDraw: DrawScope.() -> Unit
) {
    val shape = RoundedCornerShape(12.dp)
    val borderColor = if (active) accent.copy(alpha = 0.92f) else Color.White.copy(alpha = 0.24f)
    val borderWidth = if (active) 1.5.dp else 0.8.dp
    val shadow = Shadow(
        color = Color.Black.copy(alpha = 0.85f),
        offset = Offset(0f, 1f),
        blurRadius = 3f
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
        modifier = Modifier
            .width(54.dp)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .testTag(testTag)
    ) {
        Box(
            modifier = Modifier
                .size(width = 54.dp, height = 44.dp)
                .clip(shape)
                .background(Color.Black.copy(alpha = 0.26f))
                .border(borderWidth, borderColor, shape)
        ) {
            Canvas(modifier = Modifier.fillMaxSize(), onDraw = previewDraw)

            // Bottom subtle readability scrim inside preview tile
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(16.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.62f))
                        )
                    )
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 8.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.3.sp,
                        shadow = shadow
                    ),
                    color = if (active) accent else Color.White.copy(alpha = 0.88f),
                    maxLines = 1,
                    overflow = TextOverflow.Clip,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 2.dp, start = 2.dp, end = 2.dp)
                )
            }
            if (active) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(accent)
                )
            }
        }

        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 9.sp,
                fontWeight = if (active) FontWeight.ExtraBold else FontWeight.SemiBold,
                letterSpacing = 0.4.sp,
                shadow = shadow
            ),
            color = if (active) accent else Color.White.copy(alpha = 0.84f),
            maxLines = 1
        )
    }
}

@Composable
private fun ProBorderlessAction(
    label: String,
    active: Boolean,
    accent: Color,
    shadow: Shadow,
    testTag: String,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 2.dp)
            .testTag(testTag)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.5.sp,
                shadow = shadow
            ),
            color = if (active) accent else Color.White.copy(alpha = 0.78f),
            maxLines = 1
        )
        Box(
            modifier = Modifier
                .width(18.dp)
                .height(1.8.dp)
                .background(if (active) accent else Color.Transparent)
        )
    }
}

@Composable
private fun ProBorderlessParamTab(
    title: String,
    value: String,
    selected: Boolean,
    isManual: Boolean,
    shadow: Shadow,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(1.dp),
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 3.dp, vertical = 3.dp)
            .testTag(testTag)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.6.sp,
                shadow = shadow
            ),
            color = if (isManual) KimoPalette.FocusGold else Color.White.copy(alpha = 0.68f),
            maxLines = 1
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Bold,
                shadow = shadow
            ),
            color = if (selected) Color.White else Color.White.copy(alpha = 0.84f),
            maxLines = 1
        )
        Box(
            modifier = Modifier
                .padding(top = 2.dp)
                .width(20.dp)
                .height(2.dp)
                .background(
                    when {
                        selected -> KimoPalette.FocusGold
                        isManual -> KimoPalette.FocusGold.copy(alpha = 0.42f)
                        else -> Color.Transparent
                    }
                )
        )
    }
}

@Composable
private fun ProPrecisionSliderRow(
    leftLabel: String,
    rightLabel: String,
    value: Float,
    shadow: Shadow,
    testTag: String,
    onValueChange: (Float) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(28.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = leftLabel,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                shadow = shadow
            ),
            color = Color.White.copy(alpha = 0.78f)
        )
        Spacer(Modifier.width(6.dp))
        Slider(
            value = value.coerceIn(0f, 1f),
            onValueChange = onValueChange,
            modifier = Modifier
                .weight(1f)
                .testTag(testTag),
            colors = SliderDefaults.colors(
                thumbColor = KimoPalette.FocusGold,
                activeTrackColor = Color.White.copy(alpha = 0.90f),
                inactiveTrackColor = Color.White.copy(alpha = 0.24f)
            )
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = rightLabel,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                shadow = shadow
            ),
            color = Color.White.copy(alpha = 0.78f)
        )
    }
}

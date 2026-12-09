package com.kimo.feature.camera.presentation.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kimo.core.ui.icons.AppIcons
import com.kimo.design.tokens.JetBrainsMonoFontFamily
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
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sin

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

private enum class ProPreviewKind {
    FALSE_COLOR_IRE,
    HISTOGRAM,
    PRESET_DIAL,
    PINNED_RECIPE,
    FOCUS_PEAKING,
    ZEBRA_STRIPES,
    CINE_MIST,
    SHUTTER_180,
    SPLIT_SCREEN,
    LIGHT_TRAILS,
    INTERVALOMETER,
    ANAMORPHIC,
    FRAME_GUIDE,
    DUAL_CAMERA,
    MIC_GAIN
}

/**
 * Clean, uncluttered Pro Camera Bottom HUD paired with [CameraProRightDrawer]:
 * - Bottom bar focuses on `ISO · S · MF · WB · AUTO`, active tool summary strip + drawer toggle (`PRO·N`),
 *   optional Rack Focus A/B strip, and the tactile precision scrub slider.
 * - Full visual preview cards + interactive ON/OFF switches live cleanly in the right-side draggable drawer.
 * - When `renderRightDrawerInOverlay = true` (standalone rendering), the preview drawer is embedded cleanly above the HUD.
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
    renderRightDrawerInOverlay: Boolean = true,
    drawerExpanded: Boolean = true,
    onDrawerExpandedChange: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val activeAccent = Color(0xFF00E5FF)
    var localDrawerExpanded by rememberSaveable { mutableStateOf(drawerExpanded) }

    val activeAssistTags = remember(config, anamorphic, frameGuide, dualCameraMode) {
        buildList {
            if (config.falseColorEnabled) add("IRE")
            if (config.histogramEnabled) add("HIST")
            if (config.focusPeakingEnabled) add("PEAK")
            if (config.zebraStripesEnabled) add("ZEBRA")
            if (config.cineMistStrength != CineMistStrength.OFF) add("MIST ${config.cineMistStrength.label}")
            if (config.shutterAngle180Locked) add("180°")
            if (config.splitScreenEnabled) add("SPLIT")
            if (config.lightTrailsEnabled) add("TRAILS")
            if (config.intervalRunning) add("INTVL ${config.intervalShotsCaptured}●")
            else if (config.intervalometerMode != IntervalometerMode.OFF) add("INTVL ${config.intervalometerMode.label}")
            if (anamorphic != AnamorphicDeSqueeze.OFF) add(anamorphic.label)
            if (frameGuide != CinemaFrameGuide.OFF) add(frameGuide.label)
            if (dualCameraMode != DualCameraMode.OFF) add(dualCameraMode.label)
            if (config.micGainPreset.boostDb > 0f || config.headphoneMonitorEnabled) add("MIC")
        }
    }

    val legibleShadow = remember {
        Shadow(
            color = Color.Black.copy(alpha = 0.78f),
            offset = Offset(0f, 1.5f),
            blurRadius = 4f
        )
    }

    val hudCardContent: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to Color.Transparent,
                            0.24f to Color.Black.copy(alpha = 0.30f),
                            1.0f to Color.Black.copy(alpha = 0.64f)
                        )
                    )
                )
                .padding(top = 4.dp, bottom = 6.dp)
                .testTag("camera_pro_mode_hud"),
            verticalArrangement = Arrangement.spacedBy(5.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val showAssistStrip = activeAssistTags.isNotEmpty() && !(renderRightDrawerInOverlay && localDrawerExpanded)
            if (showAssistStrip) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    activeAssistTags.forEach { tag ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(4.dp)
                                    .clip(CircleShape)
                                    .background(activeAccent)
                            )
                            Text(
                                text = tag,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.6.sp,
                                    shadow = legibleShadow,
                                    platformStyle = PlatformTextStyle(includeFontPadding = false)
                                ),
                                color = Color.White.copy(alpha = 0.90f),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            // Inline Rack Focus strip (only visible when MF is selected or A/B stored)
            AnimatedVisibility(
                visible = config.selectedParameter == ProControlParameter.FOCUS ||
                    config.canRackFocusPull ||
                    config.rackFocusPointA != null ||
                    config.rackFocusPointB != null,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                        ProCompactAssistChip(
                            label = if (config.rackFocusPointA != null) "A ✓" else "SET A",
                            active = config.rackFocusPointA != null,
                            accent = activeAccent,
                            testTag = "pro_rack_set_a",
                            onClick = {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                onSetRackPointA()
                            }
                        )
                        ProCompactAssistChip(
                            label = if (config.rackFocusPointB != null) "B ✓" else "SET B",
                            active = config.rackFocusPointB != null,
                            accent = activeAccent,
                            testTag = "pro_rack_set_b",
                            onClick = {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                onSetRackPointB()
                            }
                        )
                        ProCompactAssistChip(
                            label = config.rackFocusSpeed.label,
                            active = false,
                            accent = Color.White,
                            testTag = "pro_rack_speed",
                            onClick = {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                onCycleRackSpeed()
                            }
                        )
                        if (config.canRackFocusPull) {
                            ProCompactAssistChip(
                                label = when {
                                    config.rackFocusPulling -> "PULLING…"
                                    config.rackFocusAtB -> "PULL B→A"
                                    else -> "PULL A→B"
                                },
                                active = true,
                                accent = if (config.rackFocusPulling) KimoPalette.FocusGold else activeAccent,
                                testTag = "pro_rack_pull",
                                onClick = {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    onTriggerRackPull()
                                }
                            )
                        }
                    }
                }

                // Row 2: Clean segmented ISO / S / MF / WB / AUTO controls
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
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

                    ProParamSegment(
                        title = "ISO",
                        value = isoText,
                        selected = config.selectedParameter == ProControlParameter.ISO,
                        isManual = config.iso != null,
                        testTag = "pro_param_iso",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onSelectParameter(ProControlParameter.ISO)
                        }
                    )
                    ProParamSegment(
                        title = "S",
                        value = shutterText,
                        selected = config.selectedParameter == ProControlParameter.SHUTTER,
                        isManual = config.shutterSpeedNs != null,
                        testTag = "pro_param_shutter",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onSelectParameter(ProControlParameter.SHUTTER)
                        }
                    )
                    ProParamSegment(
                        title = "MF",
                        value = focusText,
                        selected = config.selectedParameter == ProControlParameter.FOCUS,
                        isManual = config.focusDistanceDiopters != null,
                        testTag = "pro_param_focus",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onSelectParameter(ProControlParameter.FOCUS)
                        }
                    )
                    ProParamSegment(
                        title = "WB",
                        value = wbText,
                        selected = config.selectedParameter == ProControlParameter.WHITE_BALANCE,
                        isManual = config.whiteBalanceKelvin != null,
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
                        modifier = Modifier
                            .width(0.8.dp)
                            .height(22.dp)
                            .background(Color.White.copy(alpha = 0.18f))
                    )
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .testTag("pro_param_auto_reset")
                            .height(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                onResetSelectedToAuto()
                            }
                            .padding(horizontal = 10.dp)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = "AUTO",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 0.8.sp,
                                    shadow = legibleShadow,
                                    platformStyle = PlatformTextStyle(includeFontPadding = false)
                                ),
                                color = if (selectedIsManual) KimoPalette.FocusGold else Color.White.copy(alpha = 0.56f)
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Box(
                                modifier = Modifier
                                    .width(if (selectedIsManual) 18.dp else 0.dp)
                                    .height(2.dp)
                                    .clip(CircleShape)
                                    .background(KimoPalette.FocusGold)
                            )
                        }
                    }
                }

                // Integrated precision scrub slider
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
                                testTag = "pro_slider_focus",
                                onValueChange = { t ->
                                    onSetFocusDiopters(t.coerceIn(0f, 1f) * maxDiopters)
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

    if (renderRightDrawerInOverlay) {
        Column(
            modifier = modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            horizontalAlignment = Alignment.End
        ) {
            CameraProRightDrawer(
                expanded = localDrawerExpanded,
                onExpandedChange = { localDrawerExpanded = it },
                config = config,
                anamorphic = anamorphic,
                frameGuide = frameGuide,
                dualCameraMode = dualCameraMode,
                hapticsEnabled = hapticsEnabled,
                liveHistogramBins = liveHistogramBins,
                savedPresets = savedPresets,
                pinnedQuickRecipes = pinnedQuickRecipes,
                onToggleFocusPeaking = onToggleFocusPeaking,
                onToggleZebraStripes = onToggleZebraStripes,
                onToggleFalseColor = onToggleFalseColor,
                onCycleCineMist = onCycleCineMist,
                onToggleShutter180Lock = onToggleShutter180Lock,
                onToggleHistogram = onToggleHistogram,
                onCycleAnamorphic = onCycleAnamorphic,
                onCycleFrameGuide = onCycleFrameGuide,
                onCycleDualCamera = onCycleDualCamera,
                onTapPreset = onTapPreset,
                onLongPressSavePreset = onLongPressSavePreset,
                onTapPinnedRecipe = onTapPinnedRecipe,
                onToggleSplitScreen = onToggleSplitScreen,
                onToggleLightTrails = onToggleLightTrails,
                onCycleIntervalometer = onCycleIntervalometer,
                onToggleIntervalometerRun = onToggleIntervalometerRun,
                onCycleMicGain = onCycleMicGain,
                onToggleHeadphoneMonitor = onToggleHeadphoneMonitor,
                maxPanelHeight = 56.dp
            )
            hudCardContent()
        }
    } else {
        Column(
            modifier = modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.End
        ) {
            hudCardContent()
        }
    }
}

/**
 * Interactive Right-Side Draggable Drawer for Pro Mode:
 * - Anchored cleanly on the right edge of the viewfinder with a 48dp accessible drag handle.
 * - Swipe LEFT (or tap handle) to slide out the drawer; swipe RIGHT (or tap handle/backdrop) to close.
 * - Houses visual preview thumbnail cards + interactive ON/OFF pill switches for all Pro assists,
 *   cinema optics, custom presets (`C1-C3`), and pinned dual/frame recipes.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CameraProRightDrawer(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    config: ManualProConfig,
    anamorphic: AnamorphicDeSqueeze,
    frameGuide: CinemaFrameGuide,
    dualCameraMode: DualCameraMode,
    hapticsEnabled: Boolean,
    liveHistogramBins: List<Float> = emptyList(),
    savedPresets: Map<ProPresetSlot, SavedProPreset> = emptyMap(),
    pinnedQuickRecipes: List<SavedFramePreset> = emptyList(),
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
    onToggleSplitScreen: () -> Unit = {},
    onToggleLightTrails: () -> Unit = {},
    onCycleIntervalometer: () -> Unit = {},
    onToggleIntervalometerRun: () -> Unit = {},
    onCycleMicGain: () -> Unit = {},
    onToggleHeadphoneMonitor: () -> Unit = {},
    maxPanelHeight: Dp = 396.dp,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val activeAccent = Color(0xFF00E5FF)
    var cumulativeDragX by remember { mutableFloatStateOf(0f) }
    var isDraggingHandle by remember { mutableStateOf(false) }

    val activeCount = remember(config, anamorphic, frameGuide, dualCameraMode) {
        listOf(
            config.falseColorEnabled,
            config.histogramEnabled,
            config.focusPeakingEnabled,
            config.zebraStripesEnabled,
            config.cineMistStrength != CineMistStrength.OFF,
            config.shutterAngle180Locked,
            config.splitScreenEnabled,
            config.lightTrailsEnabled,
            config.intervalometerMode != IntervalometerMode.OFF || config.intervalRunning,
            anamorphic != AnamorphicDeSqueeze.OFF,
            frameGuide != CinemaFrameGuide.OFF,
            dualCameraMode != DualCameraMode.OFF,
            config.micGainPreset.boostDb > 0f || config.headphoneMonitorEnabled
        ).count { it }
    }

    val isAccentState = expanded || activeCount > 0 || isDraggingHandle
    val targetHandleHeight = when {
        isDraggingHandle -> minOf(104.dp, maxPanelHeight)
        expanded -> minOf(96.dp, maxPanelHeight)
        activeCount > 0 -> minOf(90.dp, maxPanelHeight)
        else -> minOf(74.dp, maxPanelHeight)
    }
    val handleHeight by animateDpAsState(
        targetValue = targetHandleHeight,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 460f),
        label = "pro_handle_height"
    )
    val handleWidth by animateDpAsState(
        targetValue = when {
            isDraggingHandle -> 34.dp
            expanded -> 28.dp
            activeCount > 0 -> 30.dp
            else -> 26.dp
        },
        animationSpec = spring(dampingRatio = 0.74f, stiffness = 480f),
        label = "pro_handle_width"
    )
    val grabBarWidth by animateDpAsState(
        targetValue = if (isDraggingHandle) 4.dp else 2.5.dp,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = 500f),
        label = "pro_grab_bar_w"
    )
    val grabBarHeight by animateDpAsState(
        targetValue = when {
            isDraggingHandle -> minOf(36.dp, maxPanelHeight * 0.45f)
            activeCount > 0 -> minOf(24.dp, maxPanelHeight * 0.34f)
            else -> minOf(28.dp, maxPanelHeight * 0.40f)
        },
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 480f),
        label = "pro_grab_bar_h"
    )
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = spring(dampingRatio = 0.76f, stiffness = 420f),
        label = "pro_handle_chevron_rot"
    )
    val dragVisualShiftX by animateFloatAsState(
        targetValue = if (isDraggingHandle) cumulativeDragX.coerceIn(-16f, 16f) else 0f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 520f),
        label = "pro_handle_drag_shift"
    )
    val handleFillColor by animateColorAsState(
        targetValue = when {
            expanded -> Color(0xFF0A0C10).copy(alpha = 0.88f)
            isDraggingHandle -> Color(0xFF141820).copy(alpha = 0.84f)
            activeCount > 0 -> Color(0xFF0E1117).copy(alpha = 0.72f)
            else -> Color.Black.copy(alpha = 0.46f)
        },
        label = "pro_handle_fill"
    )
    val handleIndicatorColor by animateColorAsState(
        targetValue = if (isAccentState) KimoPalette.FocusGold else Color.White.copy(alpha = 0.78f),
        label = "pro_handle_indicator"
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.End,
        modifier = modifier
    ) {
        // Dynamic Right-Edge Draggable Handle (48dp accessible touch zone, fluid spring geometry)
        Box(
            contentAlignment = Alignment.CenterEnd,
            modifier = Modifier
                .testTag("pro_right_drawer_handle")
                .minimumInteractiveComponentSize()
                .graphicsLayer { translationX = dragVisualShiftX }
                .pointerInput(expanded) {
                    detectHorizontalDragGestures(
                        onDragStart = {
                            isDraggingHandle = true
                            cumulativeDragX = 0f
                        },
                        onDragCancel = {
                            isDraggingHandle = false
                            cumulativeDragX = 0f
                        },
                        onDragEnd = {
                            isDraggingHandle = false
                            cumulativeDragX = 0f
                        },
                        onHorizontalDrag = { _, dragAmount ->
                            cumulativeDragX += dragAmount
                            if (!expanded && cumulativeDragX < -22f) {
                                KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                                onExpandedChange(true)
                                cumulativeDragX = 0f
                                isDraggingHandle = false
                            } else if (expanded && cumulativeDragX > 22f) {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                onExpandedChange(false)
                                cumulativeDragX = 0f
                                isDraggingHandle = false
                            }
                        }
                    )
                }
                .clickable {
                    KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                    onExpandedChange(!expanded)
                }
        ) {
            Surface(
                shape = RoundedCornerShape(topStart = 18.dp, bottomStart = 18.dp),
                color = handleFillColor,
                border = BorderStroke(
                    width = if (isDraggingHandle) 1.dp else 0.7.dp,
                    color = if (isAccentState) {
                        KimoPalette.FocusGold.copy(alpha = if (isDraggingHandle) 0.85f else 0.50f)
                    } else {
                        Color.White.copy(alpha = 0.22f)
                    }
                ),
                modifier = Modifier
                    .width(handleWidth)
                    .height(handleHeight)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.fillMaxSize()
                ) {
                    Icon(
                        imageVector = AppIcons.ChevronLeft,
                        contentDescription = if (expanded) "Collapse Pro drawer" else "Open Pro drawer",
                        tint = handleIndicatorColor,
                        modifier = Modifier
                            .size(14.dp)
                            .graphicsLayer { rotationZ = chevronRotation }
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .width(grabBarWidth)
                            .height(grabBarHeight)
                            .clip(CircleShape)
                            .background(handleIndicatorColor.copy(alpha = if (isAccentState) 0.95f else 0.65f))
                    )
                    if (activeCount > 0 && maxPanelHeight > 68.dp) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "$activeCount",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                platformStyle = PlatformTextStyle(includeFontPadding = false)
                            ),
                            color = KimoPalette.FocusGold
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = expanded,
            enter = slideInHorizontally(spring(dampingRatio = 0.78f, stiffness = 420f)) { it } + fadeIn(),
            exit = slideOutHorizontally(spring(dampingRatio = 0.88f, stiffness = 500f)) { it } + fadeOut()
        ) {
            Surface(
                shape = RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp),
                color = Color(0xFF0A0C10).copy(alpha = 0.88f),
                border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.14f)),
                modifier = Modifier
                    .width(246.dp)
                    .heightIn(min = minOf(140.dp, maxPanelHeight), max = maxPanelHeight)
                    .pointerInput(Unit) {
                        var closeDragX = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { closeDragX = 0f },
                            onHorizontalDrag = { _, dragAmount ->
                                closeDragX += dragAmount
                                if (closeDragX > 36f) {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    onExpandedChange(false)
                                    closeDragX = 0f
                                }
                            }
                        )
                    }
                    .testTag("pro_right_drawer_panel")
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (maxPanelHeight > 140.dp) {
                        // Drawer header
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "PRO ASSISTS",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 0.9.sp
                                    ),
                                    color = Color.White.copy(alpha = 0.90f)
                                )
                                Text(
                                    text = "Drag right or tap outside to close",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                    color = Color.White.copy(alpha = 0.50f)
                                )
                            }
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                                        onExpandedChange(false)
                                    }
                            ) {
                                Icon(
                                    imageVector = AppIcons.Close,
                                    contentDescription = "Close Pro drawer",
                                    tint = Color.White.copy(alpha = 0.72f),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = Color.White.copy(alpha = 0.10f)
                        )
                    }

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pro_preview_card_carousel"),
                        contentPadding = PaddingValues(
                            horizontal = 8.dp,
                            vertical = if (maxPanelHeight <= 140.dp) 3.dp else 8.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        item(key = "ire") {
                            ProPreviewDrawerCard(
                                kind = ProPreviewKind.FALSE_COLOR_IRE,
                                title = "False Color",
                                subtitle = if (config.falseColorEnabled) "IRE Exposure Active" else "Exposure Heatmap",
                                active = config.falseColorEnabled,
                                accent = Color(0xFFFF66B2),
                                isBooleanSwitch = true,
                                testTag = "pro_toggle_false_color",
                                onClick = {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    onToggleFalseColor()
                                }
                            )
                        }
                        item(key = "hist") {
                            ProPreviewDrawerCard(
                                kind = ProPreviewKind.HISTOGRAM,
                                title = "Histogram",
                                subtitle = if (config.histogramEnabled) "Live Waveform" else "RGB Luma Graph",
                                active = config.histogramEnabled,
                                accent = Color.White,
                                isBooleanSwitch = true,
                                histogramBins = liveHistogramBins,
                                testTag = "pro_toggle_histogram",
                                onClick = {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    onToggleHistogram()
                                }
                            )
                        }
                        ProPresetSlot.entries.forEach { slot ->
                            item(key = "preset_${slot.name}") {
                                val saved = savedPresets[slot]
                                val isSelected = config.activePresetSlot == slot
                                val detail = when {
                                    saved?.iso != null -> "ISO ${saved.iso} · Tap load / Hold save"
                                    saved?.whiteBalanceKelvin != null -> "${saved.whiteBalanceKelvin}K · Hold save"
                                    saved != null -> "Saved look · Hold overwrite"
                                    else -> "Hold to save rig"
                                }
                                ProPreviewDrawerCard(
                                    kind = ProPreviewKind.PRESET_DIAL,
                                    title = "Preset ${slot.label}",
                                    subtitle = detail,
                                    active = isSelected,
                                    accent = KimoPalette.FocusGold,
                                    isBooleanSwitch = false,
                                    cycleBadge = if (saved != null) slot.label else "SAVE",
                                    testTag = "pro_preset_${slot.name.lowercase()}",
                                    onClick = {
                                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                                        onTapPreset(slot)
                                    },
                                    onLongClick = {
                                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                                        onLongPressSavePreset(slot)
                                    }
                                )
                            }
                        }
                        pinnedQuickRecipes.take(2).forEachIndexed { idx, recipe ->
                            item(key = "pinned_recipe_${recipe.id}") {
                                val split = recipe.multiPanel
                                val frameAccent = if (recipe.customization.isActive) {
                                    Color(recipe.customization.effectiveAccentHex)
                                } else {
                                    activeAccent
                                }
                                ProPreviewDrawerCard(
                                    kind = ProPreviewKind.PINNED_RECIPE,
                                    title = recipe.name,
                                    subtitle = split?.layout?.shortLabel ?: recipe.customization.spec.shortTag,
                                    active = split != null && dualCameraMode != DualCameraMode.OFF,
                                    accent = frameAccent,
                                    isBooleanSwitch = false,
                                    cycleBadge = "APPLY",
                                    testTag = "pro_pinned_dual_recipe_$idx",
                                    onClick = {
                                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                                        onTapPinnedRecipe(recipe)
                                    }
                                )
                            }
                        }
                        item(key = "peak") {
                            ProPreviewDrawerCard(
                                kind = ProPreviewKind.FOCUS_PEAKING,
                                title = "Focus Peaking",
                                subtitle = if (config.focusPeakingEnabled) "Cyan Edge Assist" else "Manual Edge Highlight",
                                active = config.focusPeakingEnabled,
                                accent = activeAccent,
                                isBooleanSwitch = true,
                                testTag = "pro_toggle_peaking",
                                onClick = {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    onToggleFocusPeaking()
                                }
                            )
                        }
                        item(key = "zebra") {
                            ProPreviewDrawerCard(
                                kind = ProPreviewKind.ZEBRA_STRIPES,
                                title = "Zebra 95%",
                                subtitle = if (config.zebraStripesEnabled) "Clipping Warning" else "Overexposure Stripes",
                                active = config.zebraStripesEnabled,
                                accent = Color(0xFFFF5252),
                                isBooleanSwitch = true,
                                testTag = "pro_toggle_zebra",
                                onClick = {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    onToggleZebraStripes()
                                }
                            )
                        }
                        item(key = "mist") {
                            val active = config.cineMistStrength != CineMistStrength.OFF
                            ProPreviewDrawerCard(
                                kind = ProPreviewKind.CINE_MIST,
                                title = "Cine Mist",
                                subtitle = if (active) "Halation ${config.cineMistStrength.label}" else "Optical Bloom Filter",
                                active = active,
                                accent = Color(0xFFFFE0B2),
                                isBooleanSwitch = false,
                                cycleBadge = if (active) config.cineMistStrength.label else "OFF",
                                testTag = "pro_cycle_cine_mist",
                                onClick = {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    onCycleCineMist()
                                }
                            )
                        }
                        item(key = "shutter180") {
                            ProPreviewDrawerCard(
                                kind = ProPreviewKind.SHUTTER_180,
                                title = "180° Shutter",
                                subtitle = if (config.shutterAngle180Locked) "Cinema Motion Lock" else "Auto Motion Blur",
                                active = config.shutterAngle180Locked,
                                accent = KimoPalette.FocusGold,
                                isBooleanSwitch = true,
                                testTag = "pro_toggle_shutter_180",
                                onClick = {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    onToggleShutter180Lock()
                                }
                            )
                        }
                        item(key = "split") {
                            ProPreviewDrawerCard(
                                kind = ProPreviewKind.SPLIT_SCREEN,
                                title = "Split A | B",
                                subtitle = if (config.splitScreenEnabled) "Live Look Compare" else "Before/After Wipe",
                                active = config.splitScreenEnabled,
                                accent = KimoPalette.FocusGold,
                                isBooleanSwitch = true,
                                testTag = "pro_toggle_split_screen",
                                onClick = {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    onToggleSplitScreen()
                                }
                            )
                        }
                        item(key = "trails") {
                            ProPreviewDrawerCard(
                                kind = ProPreviewKind.LIGHT_TRAILS,
                                title = "Light Trails",
                                subtitle = if (config.lightTrailsEnabled) "Long Exposure Active" else "Star & Traffic Streaks",
                                active = config.lightTrailsEnabled,
                                accent = Color(0xFFFFB74D),
                                isBooleanSwitch = true,
                                testTag = "pro_toggle_light_trails",
                                onClick = {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    onToggleLightTrails()
                                }
                            )
                        }
                        item(key = "interval") {
                            val active = config.intervalometerMode != IntervalometerMode.OFF
                            val badge = when {
                                config.intervalRunning -> "${config.intervalShotsCaptured}●"
                                active -> config.intervalometerMode.label
                                else -> "OFF"
                            }
                            ProPreviewDrawerCard(
                                kind = ProPreviewKind.INTERVALOMETER,
                                title = "Intervalometer",
                                subtitle = if (config.intervalRunning) "Capturing Timelapse" else "Hold to Start/Stop",
                                active = active || config.intervalRunning,
                                accent = if (config.intervalRunning) KimoPalette.RecordingCrimson else activeAccent,
                                isBooleanSwitch = false,
                                cycleBadge = badge,
                                testTag = "pro_cycle_intervalometer",
                                onClick = {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    if (config.intervalRunning) onToggleIntervalometerRun() else onCycleIntervalometer()
                                },
                                onLongClick = {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    onToggleIntervalometerRun()
                                }
                            )
                        }
                        item(key = "anam") {
                            val active = anamorphic != AnamorphicDeSqueeze.OFF
                            ProPreviewDrawerCard(
                                kind = ProPreviewKind.ANAMORPHIC,
                                title = "Anamorphic",
                                subtitle = if (active) "De-Squeeze ${anamorphic.label}" else "2.39:1 / 1.33x Squeeze",
                                active = active,
                                accent = KimoPalette.FocusGold,
                                isBooleanSwitch = false,
                                cycleBadge = if (active) anamorphic.label else "OFF",
                                testTag = "pro_toggle_anamorphic",
                                onClick = {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    onCycleAnamorphic()
                                }
                            )
                        }
                        item(key = "guide") {
                            val active = frameGuide != CinemaFrameGuide.OFF
                            ProPreviewDrawerCard(
                                kind = ProPreviewKind.FRAME_GUIDE,
                                title = "Frame Guide",
                                subtitle = if (active) frameGuide.label else "Cinema Safe Lines",
                                active = active,
                                accent = KimoPalette.FocusGold,
                                isBooleanSwitch = false,
                                cycleBadge = if (active) frameGuide.label else "OFF",
                                testTag = "pro_toggle_guide",
                                onClick = {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    onCycleFrameGuide()
                                }
                            )
                        }
                        item(key = "dual") {
                            val active = dualCameraMode != DualCameraMode.OFF
                            ProPreviewDrawerCard(
                                kind = ProPreviewKind.DUAL_CAMERA,
                                title = "Dual Lens",
                                subtitle = if (active) dualCameraMode.label else "Front + Back Feed",
                                active = active,
                                accent = activeAccent,
                                isBooleanSwitch = false,
                                cycleBadge = if (active) dualCameraMode.label else "OFF",
                                testTag = "pro_toggle_dual_cam",
                                onClick = {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    onCycleDualCamera()
                                }
                            )
                        }
                        item(key = "mic") {
                            val active = config.micGainPreset.boostDb > 0f || config.headphoneMonitorEnabled
                            ProPreviewDrawerCard(
                                kind = ProPreviewKind.MIC_GAIN,
                                title = "Mic Gain",
                                subtitle = if (config.headphoneMonitorEnabled) "Headphone Monitor ON" else "Hold to Toggle Monitor",
                                active = active,
                                accent = Color(0xFF4CAF50),
                                isBooleanSwitch = false,
                                cycleBadge = config.micGainPreset.label,
                                testTag = "pro_cycle_mic_gain",
                                onClick = {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    onCycleMicGain()
                                },
                                onLongClick = {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    onToggleHeadphoneMonitor()
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ProPreviewDrawerCard(
    kind: ProPreviewKind,
    title: String,
    subtitle: String,
    active: Boolean,
    accent: Color,
    isBooleanSwitch: Boolean,
    cycleBadge: String? = null,
    histogramBins: List<Float> = emptyList(),
    testTag: String,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .testTag(testTag)
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (active) accent.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.05f)
            )
            .border(
                width = 0.75.dp,
                color = if (active) accent.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.10f),
                shape = RoundedCornerShape(14.dp)
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(horizontal = 8.dp, vertical = 7.dp)
    ) {
        // Left: Visual Preview Card Thumbnail Canvas
        ProVisualPreviewThumbnail(
            kind = kind,
            active = active,
            accent = accent,
            histogramBins = histogramBins
        )

        // Middle: Title + Sublabel
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                    platformStyle = PlatformTextStyle(includeFontPadding = false)
                ),
                color = if (active) Color.White else Color.White.copy(alpha = 0.88f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 9.sp,
                    platformStyle = PlatformTextStyle(includeFontPadding = false)
                ),
                color = if (active) accent.copy(alpha = 0.90f) else Color.White.copy(alpha = 0.52f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Right: Interactive ON/OFF switch or Cycle Mode Pill
        if (isBooleanSwitch) {
            ProInteractiveSwitchPill(active = active, accent = accent)
        } else if (!cycleBadge.isNullOrBlank()) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .height(22.dp)
                    .clip(CircleShape)
                    .background(if (active) accent.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.10f))
                    .border(
                        0.7.dp,
                        if (active) accent.copy(alpha = 0.80f) else Color.White.copy(alpha = 0.18f),
                        CircleShape
                    )
                    .padding(horizontal = 7.dp)
            ) {
                Text(
                    text = cycleBadge,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.ExtraBold
                    ),
                    color = if (active) accent else Color.White.copy(alpha = 0.72f),
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
private fun ProInteractiveSwitchPill(
    active: Boolean,
    accent: Color
) {
    val trackColor by animateColorAsState(
        targetValue = if (active) accent.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.18f),
        label = "pro_switch_track"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (active) 14.dp else 2.dp,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 500f),
        label = "pro_switch_thumb"
    )
    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = Modifier
            .width(32.dp)
            .height(18.dp)
            .clip(CircleShape)
            .background(trackColor)
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(14.dp)
                .clip(CircleShape)
                .background(if (active) Color(0xFF0A0B0E) else Color.White.copy(alpha = 0.88f))
        )
    }
}

@Composable
private fun ProVisualPreviewThumbnail(
    kind: ProPreviewKind,
    active: Boolean,
    accent: Color,
    histogramBins: List<Float>
) {
    Box(
        modifier = Modifier
            .width(36.dp)
            .height(28.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF141820))
            .border(
                0.75.dp,
                if (active) accent.copy(alpha = 0.70f) else Color.White.copy(alpha = 0.14f),
                RoundedCornerShape(8.dp)
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(3.dp)) {
            val w = size.width
            val h = size.height
            when (kind) {
                ProPreviewKind.FALSE_COLOR_IRE -> {
                    val bands = listOf(
                        Color(0xFF6A1B9A),
                        Color(0xFF1976D2),
                        Color(0xFF00ACC1),
                        Color(0xFF43A047),
                        Color(0xFFF48FB1),
                        Color(0xFFFFA000),
                        Color(0xFFE53935)
                    )
                    val bw = w / bands.size
                    bands.forEachIndexed { i, c ->
                        drawRect(
                            color = c.copy(alpha = if (active) 1f else 0.72f),
                            topLeft = Offset(i * bw, 0f),
                            size = Size(bw + 0.5f, h)
                        )
                    }
                }
                ProPreviewKind.HISTOGRAM -> {
                    val bins = if (histogramBins.size >= 8) histogramBins else listOf(0.2f, 0.45f, 0.8f, 0.95f, 0.7f, 0.5f, 0.35f, 0.15f)
                    val step = w / bins.size.coerceAtLeast(1)
                    bins.forEachIndexed { idx, v ->
                        val barH = (v.coerceIn(0.08f, 1f) * h)
                        drawRect(
                            color = if (active) Color.White else Color.White.copy(alpha = 0.65f),
                            topLeft = Offset(idx * step + 0.5f, h - barH),
                            size = Size((step - 1f).coerceAtLeast(1f), barH)
                        )
                    }
                }
                ProPreviewKind.PRESET_DIAL -> {
                    drawCircle(
                        color = accent.copy(alpha = if (active) 0.95f else 0.55f),
                        style = Stroke(width = 2f)
                    )
                    drawCircle(
                        color = accent.copy(alpha = if (active) 0.45f else 0.2f),
                        radius = w * 0.20f
                    )
                }
                ProPreviewKind.PINNED_RECIPE -> {
                    drawRoundRect(
                        brush = Brush.linearGradient(listOf(accent, KimoPalette.FocusGold)),
                        cornerRadius = CornerRadius(4f, 4f)
                    )
                }
                ProPreviewKind.FOCUS_PEAKING -> {
                    val path = Path().apply {
                        moveTo(w * 0.15f, h * 0.8f)
                        lineTo(w * 0.42f, h * 0.22f)
                        lineTo(w * 0.62f, h * 0.58f)
                        lineTo(w * 0.85f, h * 0.28f)
                    }
                    drawPath(
                        path = path,
                        color = if (active) accent else accent.copy(alpha = 0.6f),
                        style = Stroke(width = 2.5f, cap = StrokeCap.Round)
                    )
                }
                ProPreviewKind.ZEBRA_STRIPES -> {
                    for (i in -2..5) {
                        val sx = i * (w * 0.26f)
                        drawLine(
                            color = Color(0xFFFF5252).copy(alpha = if (active) 0.95f else 0.62f),
                            start = Offset(sx, h),
                            end = Offset(sx + h * 0.7f, 0f),
                            strokeWidth = 2.2f
                        )
                    }
                }
                ProPreviewKind.CINE_MIST -> {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0xFFFFE0B2), Color(0xFFFFE0B2).copy(alpha = 0f)),
                            center = Offset(w * 0.5f, h * 0.5f),
                            radius = w * 0.55f
                        )
                    )
                }
                ProPreviewKind.SHUTTER_180 -> {
                    drawArc(
                        color = if (active) KimoPalette.FocusGold else Color.White.copy(alpha = 0.65f),
                        startAngle = -90f,
                        sweepAngle = 180f,
                        useCenter = true
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.3f),
                        style = Stroke(width = 1.4f)
                    )
                }
                ProPreviewKind.SPLIT_SCREEN -> {
                    drawRect(color = Color.White.copy(alpha = 0.18f), size = Size(w * 0.5f, h))
                    drawRect(color = accent.copy(alpha = 0.45f), topLeft = Offset(w * 0.5f, 0f), size = Size(w * 0.5f, h))
                    drawLine(
                        color = Color.White,
                        start = Offset(w * 0.5f, 0f),
                        end = Offset(w * 0.5f, h),
                        strokeWidth = 2f
                    )
                }
                ProPreviewKind.LIGHT_TRAILS -> {
                    val p = Path().apply {
                        moveTo(0f, h * 0.8f)
                        cubicTo(w * 0.35f, h * 0.1f, w * 0.65f, h * 0.9f, w, h * 0.2f)
                    }
                    drawPath(
                        path = p,
                        color = if (active) Color(0xFFFFB74D) else Color(0xFFFFB74D).copy(alpha = 0.55f),
                        style = Stroke(width = 2.4f, cap = StrokeCap.Round)
                    )
                }
                ProPreviewKind.INTERVALOMETER -> {
                    val r = (minOf(w, h) * 0.42f)
                    val cx = w / 2f
                    val cy = h / 2f
                    drawCircle(color = accent.copy(alpha = 0.6f), radius = r, style = Stroke(1.6f))
                    for (deg in listOf(0, 60, 120, 180, 240, 300)) {
                        val rad = Math.toRadians(deg.toDouble())
                        drawLine(
                            color = accent,
                            start = Offset(cx + (cos(rad) * r * 0.65f).toFloat(), cy + (sin(rad) * r * 0.65f).toFloat()),
                            end = Offset(cx + (cos(rad) * r * 0.9f).toFloat(), cy + (sin(rad) * r * 0.9f).toFloat()),
                            strokeWidth = 1.6f
                        )
                    }
                }
                ProPreviewKind.ANAMORPHIC -> {
                    drawRect(
                        color = Color.Black,
                        size = Size(w, h * 0.22f)
                    )
                    drawRect(
                        color = Color.Black,
                        topLeft = Offset(0f, h * 0.78f),
                        size = Size(w, h * 0.22f)
                    )
                    drawRect(
                        color = accent.copy(alpha = 0.45f),
                        topLeft = Offset(0f, h * 0.24f),
                        size = Size(w, h * 0.52f)
                    )
                }
                ProPreviewKind.FRAME_GUIDE -> {
                    drawRect(color = accent.copy(alpha = 0.85f), style = Stroke(width = 1.5f))
                    drawLine(color = accent.copy(alpha = 0.4f), start = Offset(w / 3f, 0f), end = Offset(w / 3f, h), strokeWidth = 1f)
                    drawLine(color = accent.copy(alpha = 0.4f), start = Offset(2f * w / 3f, 0f), end = Offset(2f * w / 3f, h), strokeWidth = 1f)
                }
                ProPreviewKind.DUAL_CAMERA -> {
                    drawRect(color = Color.White.copy(alpha = 0.22f), style = Stroke(1.3f))
                    drawRoundRect(
                        color = accent,
                        topLeft = Offset(w * 0.54f, h * 0.14f),
                        size = Size(w * 0.36f, h * 0.50f),
                        cornerRadius = CornerRadius(3f, 3f)
                    )
                }
                ProPreviewKind.MIC_GAIN -> {
                    val heights = listOf(0.35f, 0.75f, 0.95f, 0.60f, 0.40f)
                    val bw = w / heights.size
                    heights.forEachIndexed { idx, frac ->
                        val bh = h * frac
                        drawLine(
                            color = if (active) Color(0xFF4CAF50) else Color.White.copy(alpha = 0.6f),
                            start = Offset(idx * bw + bw / 2f, h - (h - bh) / 2f),
                            end = Offset(idx * bw + bw / 2f, (h - bh) / 2f),
                            strokeWidth = 2.4f,
                            cap = StrokeCap.Round
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ProCompactAssistChip(
    label: String,
    active: Boolean,
    accent: Color,
    testTag: String,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    val shadow = remember {
        Shadow(
            color = Color.Black.copy(alpha = 0.78f),
            offset = Offset(0f, 1.5f),
            blurRadius = 4f
        )
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .testTag(testTag)
            .height(28.dp)
            .clip(CircleShape)
            .background(
                if (active) accent.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.08f)
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(horizontal = 10.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 9.5.sp,
                fontWeight = if (active) FontWeight.ExtraBold else FontWeight.SemiBold,
                letterSpacing = 0.4.sp,
                shadow = shadow,
                platformStyle = PlatformTextStyle(includeFontPadding = false),
                lineHeightStyle = LineHeightStyle(
                    alignment = LineHeightStyle.Alignment.Center,
                    trim = LineHeightStyle.Trim.Both
                )
            ),
            color = if (active) accent else Color.White.copy(alpha = 0.88f),
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun ProParamSegment(
    title: String,
    value: String,
    selected: Boolean,
    isManual: Boolean,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val indicatorWidth by animateDpAsState(
        targetValue = if (selected) 22.dp else 0.dp,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 500f),
        label = "pro_param_indicator_w"
    )
    val shadow = remember {
        Shadow(
            color = Color.Black.copy(alpha = 0.80f),
            offset = Offset(0f, 1.5f),
            blurRadius = 4f
        )
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .testTag(testTag)
            .height(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            if (isManual) {
                Box(
                    modifier = Modifier
                        .size(4.dp)
                        .clip(CircleShape)
                        .background(KimoPalette.FocusGold)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 9.sp,
                    fontWeight = if (selected || isManual) FontWeight.ExtraBold else FontWeight.Bold,
                    letterSpacing = 0.7.sp,
                    shadow = shadow,
                    platformStyle = PlatformTextStyle(includeFontPadding = false)
                ),
                color = when {
                    isManual -> KimoPalette.FocusGold
                    selected -> Color.White.copy(alpha = 0.92f)
                    else -> Color.White.copy(alpha = 0.62f)
                },
                maxLines = 1
            )
        }
        Spacer(Modifier.height(1.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontFeatureSettings = "tnum",
                fontSize = 11.5.sp,
                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Bold,
                shadow = shadow,
                platformStyle = PlatformTextStyle(includeFontPadding = false)
            ),
            color = if (selected) Color.White else Color.White.copy(alpha = 0.84f),
            maxLines = 1
        )
        Spacer(Modifier.height(3.dp))
        Box(
            modifier = Modifier
                .width(indicatorWidth)
                .height(2.dp)
                .clip(CircleShape)
                .background(KimoPalette.FocusGold)
        )
    }
}

@Composable
private fun ProPrecisionSliderRow(
    leftLabel: String,
    rightLabel: String,
    value: Float,
    testTag: String,
    onValueChange: (Float) -> Unit
) {
    val shadow = remember {
        Shadow(
            color = Color.Black.copy(alpha = 0.80f),
            offset = Offset(0f, 1.5f),
            blurRadius = 4f
        )
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(28.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = leftLabel,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontFeatureSettings = "tnum",
                fontSize = 9.5.sp,
                fontWeight = FontWeight.SemiBold,
                shadow = shadow,
                platformStyle = PlatformTextStyle(includeFontPadding = false)
            ),
            color = Color.White.copy(alpha = 0.82f)
        )
        Spacer(Modifier.width(8.dp))
        Slider(
            value = value.coerceIn(0f, 1f),
            onValueChange = onValueChange,
            modifier = Modifier
                .weight(1f)
                .testTag(testTag),
            colors = SliderDefaults.colors(
                thumbColor = KimoPalette.FocusGold,
                activeTrackColor = KimoPalette.FocusGold.copy(alpha = 0.92f),
                inactiveTrackColor = Color.White.copy(alpha = 0.24f)
            )
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = rightLabel,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontFeatureSettings = "tnum",
                fontSize = 9.5.sp,
                fontWeight = FontWeight.SemiBold,
                shadow = shadow,
                platformStyle = PlatformTextStyle(includeFontPadding = false)
            ),
            color = Color.White.copy(alpha = 0.82f)
        )
    }
}

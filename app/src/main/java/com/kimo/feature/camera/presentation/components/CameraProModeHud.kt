package com.kimo.feature.camera.presentation.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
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
 * Streamlined, integrated Pro Camera HUD:
 * - Single clean frosted deck over the bottom gradient scrim (uncluttered, easy one-hand reach).
 * - Compact, collapsible Cinema Assists & Presets pill strip (one sleek row instead of bulky graphic boxes).
 * - Segmented tabular `ISO · S · MF · WB · AUTO` controls with an integrated smooth scrub slider directly below.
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
    var assistsExpanded by rememberSaveable { mutableStateOf(true) }

    val activeAssistCount = listOf(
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

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = Color.Black.copy(alpha = 0.56f),
        border = BorderStroke(0.85.dp, Color.White.copy(alpha = 0.16f)),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .testTag("camera_pro_mode_hud")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Row 1: Compact Cinema Assists strip with collapse toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .height(30.dp)
                        .clip(CircleShape)
                        .background(
                            if (activeAssistCount > 0) KimoPalette.FocusGold.copy(alpha = 0.16f)
                            else Color.White.copy(alpha = 0.08f)
                        )
                        .border(
                            width = 0.8.dp,
                            color = if (activeAssistCount > 0) KimoPalette.FocusGold.copy(alpha = 0.55f)
                            else Color.White.copy(alpha = 0.16f),
                            shape = CircleShape
                        )
                        .clickable {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            assistsExpanded = !assistsExpanded
                        }
                        .padding(horizontal = 9.dp)
                        .testTag("pro_tools_expand_toggle")
                ) {
                    Text(
                        text = if (activeAssistCount > 0) "PRO·$activeAssistCount" else "PRO",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.5.sp,
                            platformStyle = PlatformTextStyle(includeFontPadding = false)
                        ),
                        color = if (activeAssistCount > 0) KimoPalette.FocusGold else Color.White.copy(alpha = 0.88f)
                    )
                    Icon(
                        imageVector = if (assistsExpanded) AppIcons.ExpandLess else AppIcons.ExpandMore,
                        contentDescription = if (assistsExpanded) "Collapse pro tools" else "Expand pro tools",
                        tint = Color.White.copy(alpha = 0.78f),
                        modifier = Modifier.size(14.dp)
                    )
                }

                if (assistsExpanded) {
                    LazyRow(
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pro_preview_card_carousel"),
                        contentPadding = PaddingValues(end = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        item(key = "ire") {
                            ProCompactAssistChip(
                                label = "IRE",
                                detail = if (config.falseColorEnabled) "ON" else null,
                                active = config.falseColorEnabled,
                                accent = Color(0xFFFF66B2),
                                testTag = "pro_toggle_false_color",
                                onClick = {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    onToggleFalseColor()
                                }
                            )
                        }
                        item(key = "hist") {
                            ProCompactAssistChip(
                                label = "HIST",
                                detail = if (config.histogramEnabled) "LIVE" else null,
                                active = config.histogramEnabled,
                                accent = Color.White,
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
                                    saved?.iso != null -> "${saved.iso}"
                                    saved?.whiteBalanceKelvin != null -> "${saved.whiteBalanceKelvin / 100}K"
                                    saved != null -> "SAVED"
                                    else -> null
                                }
                                ProCompactAssistChip(
                                    label = slot.label,
                                    detail = detail,
                                    active = isSelected,
                                    accent = KimoPalette.FocusGold,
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
                                ProCompactAssistChip(
                                    label = recipe.name.uppercase().take(6),
                                    detail = split?.layout?.shortLabel ?: recipe.customization.spec.shortTag,
                                    active = split != null && dualCameraMode != DualCameraMode.OFF,
                                    accent = frameAccent,
                                    testTag = "pro_pinned_dual_recipe_$idx",
                                    onClick = {
                                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                                        onTapPinnedRecipe(recipe)
                                    }
                                )
                            }
                        }
                        item(key = "peak") {
                            ProCompactAssistChip(
                                label = "PEAK",
                                detail = if (config.focusPeakingEnabled) "ON" else null,
                                active = config.focusPeakingEnabled,
                                accent = activeAccent,
                                testTag = "pro_toggle_peaking",
                                onClick = {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    onToggleFocusPeaking()
                                }
                            )
                        }
                        item(key = "zebra") {
                            ProCompactAssistChip(
                                label = "ZEBRA",
                                detail = if (config.zebraStripesEnabled) "95%" else null,
                                active = config.zebraStripesEnabled,
                                accent = Color(0xFFFF5252),
                                testTag = "pro_toggle_zebra",
                                onClick = {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    onToggleZebraStripes()
                                }
                            )
                        }
                        item(key = "mist") {
                            val active = config.cineMistStrength != CineMistStrength.OFF
                            ProCompactAssistChip(
                                label = "MIST",
                                detail = if (active) config.cineMistStrength.label else null,
                                active = active,
                                accent = Color(0xFFFFE0B2),
                                testTag = "pro_cycle_cine_mist",
                                onClick = {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    onCycleCineMist()
                                }
                            )
                        }
                        item(key = "shutter180") {
                            ProCompactAssistChip(
                                label = "180°",
                                detail = if (config.shutterAngle180Locked) "LOCK" else null,
                                active = config.shutterAngle180Locked,
                                accent = KimoPalette.FocusGold,
                                testTag = "pro_toggle_shutter_180",
                                onClick = {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    onToggleShutter180Lock()
                                }
                            )
                        }
                        item(key = "split") {
                            ProCompactAssistChip(
                                label = "SPLIT",
                                detail = if (config.splitScreenEnabled) "A|B" else null,
                                active = config.splitScreenEnabled,
                                accent = KimoPalette.FocusGold,
                                testTag = "pro_toggle_split_screen",
                                onClick = {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    onToggleSplitScreen()
                                }
                            )
                        }
                        item(key = "trails") {
                            ProCompactAssistChip(
                                label = "TRAILS",
                                detail = if (config.lightTrailsEnabled) "ON" else null,
                                active = config.lightTrailsEnabled,
                                accent = Color(0xFFFFB74D),
                                testTag = "pro_toggle_light_trails",
                                onClick = {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    onToggleLightTrails()
                                }
                            )
                        }
                        item(key = "interval") {
                            val active = config.intervalometerMode != IntervalometerMode.OFF
                            val detail = when {
                                config.intervalRunning -> "${config.intervalShotsCaptured}●"
                                active -> config.intervalometerMode.label
                                else -> null
                            }
                            ProCompactAssistChip(
                                label = "INTVL",
                                detail = detail,
                                active = active || config.intervalRunning,
                                accent = if (config.intervalRunning) KimoPalette.RecordingCrimson else activeAccent,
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
                            ProCompactAssistChip(
                                label = "ANAM",
                                detail = if (active) anamorphic.label else null,
                                active = active,
                                accent = KimoPalette.FocusGold,
                                testTag = "pro_toggle_anamorphic",
                                onClick = {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    onCycleAnamorphic()
                                }
                            )
                        }
                        item(key = "guide") {
                            val active = frameGuide != CinemaFrameGuide.OFF
                            ProCompactAssistChip(
                                label = "GUIDE",
                                detail = if (active) frameGuide.label else null,
                                active = active,
                                accent = KimoPalette.FocusGold,
                                testTag = "pro_toggle_guide",
                                onClick = {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    onCycleFrameGuide()
                                }
                            )
                        }
                        item(key = "dual") {
                            val active = dualCameraMode != DualCameraMode.OFF
                            ProCompactAssistChip(
                                label = "DUAL",
                                detail = if (active) dualCameraMode.label else null,
                                active = active,
                                accent = activeAccent,
                                testTag = "pro_toggle_dual_cam",
                                onClick = {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    onCycleDualCamera()
                                }
                            )
                        }
                        item(key = "mic") {
                            val active = config.micGainPreset.boostDb > 0f || config.headphoneMonitorEnabled
                            ProCompactAssistChip(
                                label = "MIC",
                                detail = if (config.headphoneMonitorEnabled) "${config.micGainPreset.label}·MON" else config.micGainPreset.label,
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
                            )
                        }
                    }
                } else {
                    Text(
                        text = "Tap PRO to show assists & presets",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = Color.White.copy(alpha = 0.56f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            HorizontalDivider(
                color = Color.White.copy(alpha = 0.10f),
                thickness = 0.6.dp,
                modifier = Modifier.padding(horizontal = 10.dp)
            )

            // Inline Rack Focus strip (only visible when MF is active or A/B points are stored)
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
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ProCompactAssistChip(
                        label = if (config.rackFocusPointA != null) "A ✓" else "SET A",
                        detail = null,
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
                        detail = null,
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
                        detail = null,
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
                            detail = null,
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
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .height(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (selectedIsManual) KimoPalette.FocusGold.copy(alpha = 0.16f)
                            else Color.White.copy(alpha = 0.06f)
                        )
                        .border(
                            0.8.dp,
                            if (selectedIsManual) KimoPalette.FocusGold.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.14f),
                            RoundedCornerShape(12.dp)
                        )
                        .clickable {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onResetSelectedToAuto()
                        }
                        .padding(horizontal = 10.dp)
                        .testTag("pro_param_auto_reset")
                ) {
                    Text(
                        text = "AUTO",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.6.sp,
                            platformStyle = PlatformTextStyle(includeFontPadding = false)
                        ),
                        color = if (selectedIsManual) KimoPalette.FocusGold else Color.White.copy(alpha = 0.62f)
                    )
                }
            }

            // Row 3: Integrated precision scrub slider
            Box(modifier = Modifier.padding(horizontal = 12.dp)) {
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
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ProCompactAssistChip(
    label: String,
    detail: String?,
    active: Boolean,
    accent: Color,
    testTag: String,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .height(30.dp)
            .clip(CircleShape)
            .background(
                if (active) accent.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.07f)
            )
            .border(
                width = if (active) 1.dp else 0.7.dp,
                color = if (active) accent.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.14f),
                shape = CircleShape
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(horizontal = 10.dp)
            .testTag(testTag)
    ) {
        if (active) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(accent)
            )
        }
        Text(
            text = if (detail != null) "$label $detail" else label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 9.5.sp,
                fontWeight = if (active) FontWeight.ExtraBold else FontWeight.SemiBold,
                letterSpacing = 0.3.sp,
                platformStyle = PlatformTextStyle(includeFontPadding = false),
                lineHeightStyle = LineHeightStyle(
                    alignment = LineHeightStyle.Alignment.Center,
                    trim = LineHeightStyle.Trim.Both
                )
            ),
            color = if (active) accent else Color.White.copy(alpha = 0.86f),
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
    val shape = RoundedCornerShape(12.dp)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .height(38.dp)
            .clip(shape)
            .background(
                if (selected) Color.White.copy(alpha = 0.14f) else Color.Transparent
            )
            .border(
                width = if (selected) 0.9.dp else 0.dp,
                color = if (selected) KimoPalette.FocusGold.copy(alpha = 0.72f) else Color.Transparent,
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp)
            .testTag(testTag)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp,
                platformStyle = PlatformTextStyle(includeFontPadding = false)
            ),
            color = if (isManual) KimoPalette.FocusGold else Color.White.copy(alpha = 0.62f),
            maxLines = 1
        )
        Spacer(Modifier.height(1.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontFeatureSettings = "tnum",
                fontSize = 11.sp,
                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Bold,
                platformStyle = PlatformTextStyle(includeFontPadding = false)
            ),
            color = if (selected) Color.White else Color.White.copy(alpha = 0.88f),
            maxLines = 1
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
                platformStyle = PlatformTextStyle(includeFontPadding = false)
            ),
            color = Color.White.copy(alpha = 0.76f)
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
                inactiveTrackColor = Color.White.copy(alpha = 0.22f)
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
                platformStyle = PlatformTextStyle(includeFontPadding = false)
            ),
            color = Color.White.copy(alpha = 0.76f)
        )
    }
}

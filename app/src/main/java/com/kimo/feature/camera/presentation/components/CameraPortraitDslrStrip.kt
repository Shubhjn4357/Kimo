package com.kimo.feature.camera.presentation.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kimo.design.components.StudioOdometerText
import com.kimo.design.tokens.JetBrainsMonoFontFamily
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoPalette
import com.kimo.feature.camera.data.camera.HardwareDslrTelemetry
import com.kimo.feature.camera.domain.model.CameraCapabilities
import com.kimo.feature.camera.domain.model.ManualProConfig
import com.kimo.feature.camera.domain.model.ProControlParameter
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt

/**
 * Simple, clean DSLR Aperture Blur controller for **Portrait** mode:
 * - Dedicated strictly to optical DSLR background blur (`ƒ/1.4` .. `ƒ/16`) with zero Pro manual exposure clutter.
 * - Includes an instant odometer f-stop stepper badge + mechanical vernier DSLR aperture ring.
 */
@Composable
fun CameraPortraitBlurBar(
    blurIntensity: Float,
    supportsHardwareBokeh: Boolean = false,
    hapticsEnabled: Boolean,
    onChangeBlur: (Float) -> Unit,
    onLiveDragBlur: (Float) -> Unit = onChangeBlur,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val tickCoord = StudioApertureMath.blurToTickCoord(blurIntensity)
    val fStop = StudioApertureMath.tickCoordToFStop(tickCoord)
    val opticalShadow = Shadow(
        color = Color.Black.copy(alpha = 0.78f),
        offset = Offset(0f, 1.5f),
        blurRadius = 5f
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .testTag("camera_portrait_blur_bar"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(KimoPalette.FocusGold)
                )
                Text(
                    text = if (supportsHardwareBokeh) "DSLR BLUR · OPTICAL BOKEH" else "DSLR BLUR · APERTURE",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.9.sp,
                        fontSize = 10.sp,
                        shadow = opticalShadow
                    ),
                    color = KimoPalette.FocusGold,
                    modifier = Modifier.testTag("portrait_dslr_blur_badge")
                )
            }

            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(12.dp)
                    .background(Color.White.copy(alpha = 0.30f))
            )

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.24f))
                    .border(0.75.dp, KimoPalette.FocusGold.copy(alpha = 0.72f), CircleShape)
                    .clickable {
                        val quickBlurSteps = floatArrayOf(1.0f, 0.75f, 0.625f, 0.50f, 0.25f, 0.0f)
                        val nearestIdx = quickBlurSteps.indices.minByOrNull { abs(quickBlurSteps[it] - blurIntensity) } ?: 0
                        val nextBlur = quickBlurSteps[(nearestIdx + 1) % quickBlurSteps.size]
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onLiveDragBlur(nextBlur)
                        onChangeBlur(nextBlur)
                    }
                    .padding(horizontal = 10.dp, vertical = 3.dp)
                    .testTag("camera_portrait_aperture_pill")
            ) {
                StudioOdometerText(
                    text = StudioApertureMath.formatFStop(fStop),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.5.sp,
                        shadow = opticalShadow
                    ),
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
        }

        StudioApertureTickRuler(
            blurIntensity = blurIntensity,
            onLiveDragBlur = onLiveDragBlur,
            onBlurChange = onChangeBlur,
            hapticsEnabled = hapticsEnabled,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp)
                .testTag("camera_portrait_blur_ruler")
        )
    }
}

/**
 * Ultra-clean, borderless Hardware DSLR control strip for **Pro** mode
 * (also aliased as [CameraPortraitDslrStrip] for backward compatibility):
 * - Instant one-tap access to Camera2 DSLR controls (`ISO · S · MF · WB`)
 * - Collapsible precision slider + `AUTO` reset button that stays hidden until a parameter is tapped.
 */
@Composable
fun CameraPortraitDslrStrip(
    config: ManualProConfig,
    capabilities: CameraCapabilities,
    telemetry: HardwareDslrTelemetry,
    hapticsEnabled: Boolean,
    onSelectParameter: (ProControlParameter) -> Unit,
    onSetIso: (Int?) -> Unit,
    onSetShutterNs: (Long?) -> Unit,
    onSetFocusDiopters: (Float?) -> Unit,
    onSetWhiteBalanceKelvin: (Int?) -> Unit,
    onResetSelectedToAuto: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    var sliderExpanded by rememberSaveable { mutableStateOf(false) }

    val selectedParam = config.selectedParameter
    val hudShadow = Shadow(color = Color.Black.copy(alpha = 0.78f), blurRadius = 8f)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .testTag("camera_portrait_dslr_strip"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Subtle hardware bokeh & live optical status indicator
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(bottom = 2.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(if (capabilities.supportsBokehExtension) KimoPalette.FocusGold else Color.White.copy(alpha = 0.65f))
            )
            Text(
                text = if (capabilities.supportsBokehExtension) "PORTRAIT · HW BOKEH DSLR" else "PORTRAIT · DSLR",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.1.sp,
                    fontSize = 10.sp,
                    shadow = hudShadow
                ),
                color = Color.White.copy(alpha = 0.88f),
                modifier = Modifier.testTag("portrait_hw_bokeh_badge")
            )
        }

        // Collapsible borderless DSLR precision slider (opens only when user taps ISO / S / MF / WB)
        AnimatedVisibility(
            visible = sliderExpanded,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            val minIso = capabilities.isoRangeMin.coerceAtLeast(50)
            val maxIso = capabilities.isoRangeMax.coerceAtLeast(minIso + 100)
            val minShutter = capabilities.shutterRangeMinNs.coerceAtLeast(100_000L)
            val maxShutter = capabilities.shutterRangeMaxNs.coerceAtLeast(minShutter * 2L).coerceAtMost(500_000_000L)
            val maxDiopters = capabilities.minFocusDistanceDiopters.coerceAtLeast(1f)

            val normalizedValue = when (selectedParam) {
                ProControlParameter.ISO -> {
                    val cur = (config.iso ?: telemetry.iso.takeIf { it > 0 } ?: 200).coerceIn(minIso, maxIso)
                    ((cur - minIso).toFloat() / (maxIso - minIso).toFloat()).coerceIn(0f, 1f)
                }
                ProControlParameter.SHUTTER -> {
                    val cur = (config.shutterSpeedNs ?: telemetry.exposureTimeNs.takeIf { it > 0L } ?: 16_666_666L)
                        .coerceIn(minShutter, maxShutter)
                    val lo = ln(minShutter.toDouble())
                    val hi = ln(maxShutter.toDouble())
                    ((ln(cur.toDouble()) - lo) / (hi - lo).coerceAtLeast(0.01)).toFloat().coerceIn(0f, 1f)
                }
                ProControlParameter.FOCUS -> {
                    ((config.focusDistanceDiopters ?: 0f) / maxDiopters).coerceIn(0f, 1f)
                }
                ProControlParameter.WHITE_BALANCE -> {
                    val cur = (config.whiteBalanceKelvin ?: 5500).coerceIn(2400, 8200)
                    ((cur - 2400f) / (8200f - 2400f)).coerceIn(0f, 1f)
                }
            }

            val sliderTag = when (selectedParam) {
                ProControlParameter.ISO -> "pro_slider_iso"
                ProControlParameter.SHUTTER -> "pro_slider_shutter"
                ProControlParameter.FOCUS -> "pro_slider_focus"
                ProControlParameter.WHITE_BALANCE -> "pro_slider_wb"
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 2.dp)
                    .testTag("portrait_dslr_slider"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = selectedParam.shortLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        shadow = hudShadow
                    ),
                    color = KimoPalette.FocusGold,
                    modifier = Modifier.width(34.dp)
                )
                Slider(
                    value = normalizedValue,
                    onValueChange = { norm ->
                        when (selectedParam) {
                            ProControlParameter.ISO -> {
                                val target = (minIso + (maxIso - minIso) * norm).roundToInt()
                                val stepped = ((target + 25) / 50) * 50
                                onSetIso(stepped.coerceIn(minIso, maxIso))
                            }
                            ProControlParameter.SHUTTER -> {
                                val lo = ln(minShutter.toDouble())
                                val hi = ln(maxShutter.toDouble())
                                val targetNs = exp(lo + (hi - lo) * norm).toLong().coerceIn(minShutter, maxShutter)
                                onSetShutterNs(targetNs)
                            }
                            ProControlParameter.FOCUS -> {
                                onSetFocusDiopters((norm * maxDiopters).coerceIn(0f, maxDiopters))
                            }
                            ProControlParameter.WHITE_BALANCE -> {
                                val kelvin = (((2400f + norm * 5800f) / 100f).roundToInt() * 100).coerceIn(2400, 8200)
                                onSetWhiteBalanceKelvin(kelvin)
                            }
                        }
                    },
                    colors = SliderDefaults.colors(
                        thumbColor = KimoPalette.FocusGold,
                        activeTrackColor = KimoPalette.FocusGold,
                        inactiveTrackColor = Color.White.copy(alpha = 0.28f)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                        .testTag(sliderTag)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "AUTO",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        shadow = hudShadow
                    ),
                    color = Color.White.copy(alpha = 0.90f),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onResetSelectedToAuto()
                            sliderExpanded = false
                        }
                        .minimumInteractiveComponentSize()
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                        .testTag("portrait_dslr_auto_btn")
                )
            }
        }

        // Clean borderless DSLR readout & selector bar (ISO · S · MF · WB · AUTO)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val items = listOf(
                Triple(
                    ProControlParameter.ISO,
                    config.iso?.toString() ?: telemetry.iso.takeIf { it > 0 }?.toString() ?: "AUTO",
                    config.iso != null
                ),
                Triple(
                    ProControlParameter.SHUTTER,
                    config.shutterSpeedNs?.let(::formatProShutterNs)
                        ?: telemetry.exposureTimeNs.takeIf { it > 0L }?.let(::formatProShutterNs)
                        ?: "AUTO",
                    config.shutterSpeedNs != null
                ),
                Triple(
                    ProControlParameter.FOCUS,
                    config.focusDistanceDiopters?.let { d -> if (d < 0.25f) "∞" else String.format("%.1fD", d) } ?: "AF",
                    config.focusDistanceDiopters != null
                ),
                Triple(
                    ProControlParameter.WHITE_BALANCE,
                    config.whiteBalanceKelvin?.let { "${it}K" } ?: "AWB",
                    config.whiteBalanceKelvin != null
                )
            )
            items.forEach { (param, valueText, isManual) ->
                val isSelected = sliderExpanded && selectedParam == param
                val proTag = when (param) {
                    ProControlParameter.ISO -> "pro_param_iso"
                    ProControlParameter.SHUTTER -> "pro_param_shutter"
                    ProControlParameter.FOCUS -> "pro_param_focus"
                    ProControlParameter.WHITE_BALANCE -> "pro_param_wb"
                }
                Box(
                    modifier = Modifier.testTag(proTag)
                ) {
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                if (sliderExpanded && selectedParam == param) {
                                    sliderExpanded = false
                                } else {
                                    onSelectParameter(param)
                                    sliderExpanded = true
                                }
                            }
                            .minimumInteractiveComponentSize()
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                            .testTag("portrait_dslr_param_${param.name.lowercase()}"),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = param.shortLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                shadow = hudShadow
                            ),
                            color = if (isSelected || isManual) KimoPalette.FocusGold else Color.White.copy(alpha = 0.68f)
                        )
                        Text(
                            text = valueText,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                shadow = hudShadow
                            ),
                            color = if (isSelected) KimoPalette.FocusGold else Color.White
                        )
                    }
                }
            }

            val selectedIsManual = when (selectedParam) {
                ProControlParameter.ISO -> config.iso != null
                ProControlParameter.SHUTTER -> config.shutterSpeedNs != null
                ProControlParameter.FOCUS -> config.focusDistanceDiopters != null
                ProControlParameter.WHITE_BALANCE -> config.whiteBalanceKelvin != null
            }
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onResetSelectedToAuto()
                        sliderExpanded = false
                    }
                    .minimumInteractiveComponentSize()
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .testTag("pro_param_auto_reset"),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "AUTO",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        shadow = hudShadow
                    ),
                    color = if (selectedIsManual) KimoPalette.FocusGold else Color.White.copy(alpha = 0.56f)
                )
            }
        }
    }
}

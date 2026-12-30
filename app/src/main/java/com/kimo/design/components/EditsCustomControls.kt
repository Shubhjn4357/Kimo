package com.kimo.design.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kimo.core.ui.icons.AppIcons
import com.kimo.design.tokens.KimoHaptics
import kotlin.math.abs

/**
 * Custom Edits-style hairline divider — zero Material 3 card outlines.
 */
@Composable
fun EditsCustomDivider(
    modifier: Modifier = Modifier
) {
    HorizontalDivider(
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f),
        modifier = modifier
    )
}

/**
 * Integrated borderless grouped container using flat surfaceContainerLow chrome.
 */
@Composable
fun EditsCustomSectionContainer(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.72f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content
    )
}

/**
 * Bespoke Edits-style spring capsule switch — replaces Material 3 native Switch.
 */
@Composable
fun EditsCustomSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    hapticsEnabled: Boolean = true,
    activeTrackColor: Color = MaterialTheme.colorScheme.onSurface,
    activeThumbColor: Color = MaterialTheme.colorScheme.surface
) {
    val view = LocalView.current
    val trackColor by animateColorAsState(
        targetValue = if (checked) activeTrackColor else MaterialTheme.colorScheme.surfaceContainerHighest,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "edits_switch_track"
    )
    val thumbColor by animateColorAsState(
        targetValue = if (checked) activeThumbColor else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "edits_switch_thumb"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 18.dp else 3.dp,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
        label = "edits_switch_offset"
    )

    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(width = 42.dp, height = 24.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .clip(CircleShape)
            .background(trackColor)
            .clickable(
                enabled = enabled,
                role = Role.Switch
            ) {
                KimoHaptics.performSnapTick(view, hapticsEnabled)
                onCheckedChange(!checked)
            }
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(18.dp)
                .clip(CircleShape)
                .background(thumbColor)
        )
    }
}

/**
 * Borderless flat toggle row using custom Edits switch and hairline divider.
 */
@Composable
fun EditsCustomToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leadingIcon: ImageVector? = null,
    leadingIconTint: Color = MaterialTheme.colorScheme.onSurface,
    enabled: Boolean = true,
    showBottomDivider: Boolean = true,
    hapticsEnabled: Boolean = true,
    testTag: String? = null
) {
    val view = LocalView.current
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable(
                    enabled = enabled,
                    role = Role.Switch
                ) {
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    onCheckedChange(!checked)
                }
                .padding(horizontal = 4.dp, vertical = 8.dp)
                .semantics {
                    stateDescription = if (checked) "On" else "Off"
                }
                .let { if (testTag != null) it.testTag(testTag) else it }
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = leadingIconTint,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            EditsCustomSwitch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                enabled = enabled,
                hapticsEnabled = hapticsEnabled
            )
        }
        if (showBottomDivider) {
            EditsCustomDivider()
        }
    }
}

/**
 * Instagram Edits-style multilevel category drill-down row:
 * Left icon + primary title + optional right swatch/value + ChevronRight.
 */
@Composable
fun EditsCustomCategoryRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    valueText: String? = null,
    subtitle: String? = null,
    leadingIcon: ImageVector? = null,
    leadingIconTint: Color = MaterialTheme.colorScheme.onSurface,
    swatchColorHex: Long? = null,
    showChevron: Boolean = true,
    showBottomDivider: Boolean = true,
    enabled: Boolean = true,
    hapticsEnabled: Boolean = true,
    testTag: String? = null
) {
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .kimoPressScale(interactionSource, pressedScale = 0.985f, enabled = enabled)
                .clip(RoundedCornerShape(10.dp))
                .clickable(
                    interactionSource = interactionSource,
                    indication = androidx.compose.material3.ripple(),
                    enabled = enabled,
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onClick()
                    }
                )
                .padding(horizontal = 4.dp, vertical = 7.dp)
                .let { if (testTag != null) it.testTag(testTag) else it }
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = leadingIconTint.copy(alpha = if (enabled) 1f else 0.45f),
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.45f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (swatchColorHex != null) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(Color(swatchColorHex))
                )
            }
            if (!valueText.isNullOrBlank()) {
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (showChevron) {
                Icon(
                    imageVector = AppIcons.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        if (showBottomDivider) {
            EditsCustomDivider()
        }
    }
}

/**
 * Custom Canvas-drawn Edits slim precision slider replacing native Material 3 Slider.
 * Supports double-tap to reset and optional center detent tick for bipolar parameters.
 */
@Composable
fun EditsCustomSlider(
    label: String,
    valueText: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    modifier: Modifier = Modifier,
    onValueChangeFinished: (() -> Unit)? = null,
    onReset: (() -> Unit)? = null,
    bipolar: Boolean = false,
    enabled: Boolean = true,
    compact: Boolean = false,
    hapticsEnabled: Boolean = true,
    activeTrackColor: Color = MaterialTheme.colorScheme.onSurface,
    inactiveTrackColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    testTag: String? = null
) {
    val view = LocalView.current
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(1e-5f)
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)
    val latestOnValueChange = rememberUpdatedState(onValueChange)
    val latestOnValueChangeFinished = rememberUpdatedState(onValueChangeFinished)
    val latestOnReset = rememberUpdatedState(onReset)
    var isDragging by remember { mutableStateOf(false) }

    val thumbRadius by animateFloatAsState(
        targetValue = if (isDragging) 9.5f else 7.2f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMedium),
        label = "edits_slider_thumb"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.45f),
        verticalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 4.dp)
    ) {
        if (label.isNotEmpty() || valueText.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (valueText.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f))
                            .padding(horizontal = 10.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = valueText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        val latestFraction by rememberUpdatedState(fraction)
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .height(if (compact) 34.dp else 40.dp)
                .pointerInput(enabled, valueRange) {
                    if (!enabled) return@pointerInput
                    val padX = 9.dp.toPx()
                    val thumbHitHalfWidth = 28.dp.toPx()
                    var lastThumbTapMs = 0L
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val usableW = (size.width.toFloat() - padX * 2f).coerceAtLeast(1f)
                        val thumbX = padX + latestFraction * usableW
                        if (abs(down.position.x - thumbX) > thumbHitHalfWidth) {
                            return@awaitEachGesture
                        }
                        val grabOffsetX = down.position.x - thumbX
                        val downTimeMs = down.uptimeMillis
                        var dragged = false
                        var lastBucket = (latestFraction * 20f).toInt()
                        down.consume()
                        isDragging = true
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                isDragging = false
                                if (!dragged && latestOnReset.value != null) {
                                    if (downTimeMs - lastThumbTapMs in 1L..320L) {
                                        KimoHaptics.performConfirm(view, hapticsEnabled)
                                        latestOnReset.value?.invoke()
                                        lastThumbTapMs = 0L
                                    } else {
                                        lastThumbTapMs = downTimeMs
                                    }
                                } else {
                                    latestOnValueChangeFinished.value?.invoke()
                                }
                                break
                            }
                            if (abs(change.position.x - down.position.x) > viewConfiguration.touchSlop * 0.25f) {
                                dragged = true
                            }
                            if (dragged) {
                                change.consume()
                                val f = ((change.position.x - grabOffsetX - padX) / usableW).coerceIn(0f, 1f)
                                val bucket = (f * 20f).toInt()
                                if (bucket != lastBucket) {
                                    lastBucket = bucket
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                }
                                latestOnValueChange.value(valueRange.start + f * span)
                            }
                        }
                        isDragging = false
                    }
                }
                .let { if (testTag != null) it.testTag(testTag) else it }
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(22.dp)
            ) {
                val trackH = 3.5.dp.toPx()
                val cy = size.height * 0.5f
                val padX = 9.dp.toPx()
                val usableW = (size.width - padX * 2f).coerceAtLeast(1f)
                val thumbX = padX + fraction * usableW

                // Inactive track
                drawRoundRect(
                    color = inactiveTrackColor,
                    topLeft = Offset(padX, cy - trackH * 0.5f),
                    size = Size(usableW, trackH),
                    cornerRadius = CornerRadius(trackH, trackH)
                )

                // Active segment (center-outward for bipolar, left-to-thumb otherwise)
                val zeroFrac = if (bipolar && valueRange.start < 0f && valueRange.endInclusive > 0f) {
                    (-valueRange.start / span).coerceIn(0f, 1f)
                } else {
                    0f
                }
                val startX = padX + zeroFrac * usableW
                val fillLeft = minOf(startX, thumbX)
                val fillWidth = abs(thumbX - startX).coerceAtLeast(2f)
                drawRoundRect(
                    color = activeTrackColor,
                    topLeft = Offset(fillLeft, cy - trackH * 0.5f),
                    size = Size(fillWidth, trackH),
                    cornerRadius = CornerRadius(trackH, trackH)
                )

                if (bipolar && zeroFrac > 0f && zeroFrac < 1f) {
                    drawLine(
                        color = activeTrackColor.copy(alpha = 0.55f),
                        start = Offset(startX, cy - 5.dp.toPx()),
                        end = Offset(startX, cy + 5.dp.toPx()),
                        strokeWidth = 1.6.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }

                // Crisp circular thumb
                drawCircle(
                    color = activeTrackColor,
                    radius = thumbRadius.dp.toPx(),
                    center = Offset(thumbX, cy)
                )
            }
        }
    }
}

/**
 * Integrated flat segmented pill bar replacing Material 3 expressive button groups.
 */
@Composable
fun <T> EditsCustomSegmentedBar(
    items: List<T>,
    selectedItem: T,
    labelFor: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    scrollable: Boolean = false,
    hapticsEnabled: Boolean = true,
    testTagPrefix: String = "edits_segment"
) {
    val view = LocalView.current
    val containerModifier = modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(12.dp))
        .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.62f))
        .padding(3.dp)

    Row(
        modifier = if (scrollable) containerModifier.horizontalScroll(rememberScrollState()) else containerModifier,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEachIndexed { index, item ->
            val selected = item == selectedItem
            val bgColor by animateColorAsState(
                targetValue = if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                animationSpec = spring(stiffness = Spring.StiffnessMedium),
                label = "edits_seg_bg"
            )
            val fgColor by animateColorAsState(
                targetValue = if (selected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurfaceVariant,
                animationSpec = spring(stiffness = Spring.StiffnessMedium),
                label = "edits_seg_fg"
            )
            val itemMod = if (scrollable) Modifier else Modifier.weight(1f)
            Box(
                contentAlignment = Alignment.Center,
                modifier = itemMod
                    .minimumInteractiveComponentSize()
                    .defaultMinSize(minHeight = 38.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(bgColor)
                    .clickable {
                        KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                        onSelect(item)
                    }
                    .padding(horizontal = 10.dp, vertical = 7.dp)
                    .testTag("${testTagPrefix}_$index")
            ) {
                Text(
                    text = labelFor(item),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = fgColor,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

/**
 * Clean flat integrated filter/option chip replacing Material 3 FilterChip/AssistChip.
 */
@Composable
fun EditsCustomChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    enabled: Boolean = true,
    hapticsEnabled: Boolean = true,
    testTag: String? = null
) {
    val view = LocalView.current
    val bgColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onSurface
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f)
        },
        label = "edits_chip_bg"
    )
    val fgColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurface,
        label = "edits_chip_fg"
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .defaultMinSize(minHeight = 36.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .clip(RoundedCornerShape(10.dp))
            .background(bgColor)
            .clickable(enabled = enabled) {
                KimoHaptics.performSnapTick(view, hapticsEnabled)
                onClick()
            }
            .padding(horizontal = 12.dp, vertical = 7.dp)
            .let { if (testTag != null) it.testTag(testTag) else it }
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = fgColor,
                modifier = Modifier.size(15.dp)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = fgColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Clean flat action pill replacing chunky bordered Material 3 buttons inside studio panels.
 */
@Composable
fun EditsCustomActionPill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    selected: Boolean = false,
    enabled: Boolean = true,
    destructive: Boolean = false,
    hapticsEnabled: Boolean = true,
    testTag: String? = null
) {
    val view = LocalView.current
    val bgColor = when {
        destructive -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f)
        selected -> MaterialTheme.colorScheme.onSurface
        else -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.78f)
    }
    val fgColor = when {
        destructive -> MaterialTheme.colorScheme.onErrorContainer
        selected -> MaterialTheme.colorScheme.surface
        else -> MaterialTheme.colorScheme.onSurface
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .defaultMinSize(minHeight = 40.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .clip(RoundedCornerShape(12.dp))
            .background(bgColor)
            .clickable(enabled = enabled) {
                KimoHaptics.performSnapTick(view, hapticsEnabled)
                onClick()
            }
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .let { if (testTag != null) it.testTag(testTag) else it }
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = fgColor,
                modifier = Modifier.size(16.dp)
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = fgColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Clean Edits-style full-width primary pill CTA (high-contrast onSurface pill matching reference Captions sheet).
 */
@Composable
fun EditsCustomPrimaryCta(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    enabled: Boolean = true,
    hapticsEnabled: Boolean = true,
    testTag: String? = null
) {
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .alpha(if (enabled) 1f else 0.42f)
            .kimoPressScale(interactionSource, pressedScale = 0.975f, enabled = enabled)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.onSurface)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                enabled = enabled
            ) {
                KimoHaptics.performPrimaryAction(view, hapticsEnabled)
                onClick()
            }
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .let { if (testTag != null) it.testTag(testTag) else it }
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.surface,
                modifier = Modifier.size(18.dp)
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.surface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Clean integrated drawer / sub-page header with X (root) or < Back (nested category level).
 */
@Composable
fun EditsCustomDrawerHeader(
    title: String,
    isSubPage: Boolean,
    onBack: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    trailingContent: (@Composable RowScope.() -> Unit)? = null,
    hapticsEnabled: Boolean = true,
    backTestTag: String = "edits_subpage_back",
    closeTestTag: String = "edits_drawer_close"
) {
    val view = LocalView.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 44.dp)
            .padding(bottom = 4.dp)
    ) {
        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier.align(Alignment.CenterStart)
        ) {
            if (isSubPage) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .defaultMinSize(minHeight = 44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onBack()
                        }
                        .padding(horizontal = 6.dp)
                        .testTag(backTestTag)
                ) {
                    Icon(
                        imageVector = AppIcons.ChevronLeft,
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Back",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            } else {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(40.dp)
                        .clip(CircleShape)
                        .clickable {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onClose()
                        }
                        .semantics { contentDescription = "Close" }
                        .testTag(closeTestTag)
                ) {
                    Icon(
                        imageVector = AppIcons.Close,
                        contentDescription = "Close",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.Center)
        )

        if (trailingContent != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.align(Alignment.CenterEnd),
                content = trailingContent
            )
        }
    }
}

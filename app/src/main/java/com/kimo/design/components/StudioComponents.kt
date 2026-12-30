package com.kimo.design.components
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.MediaIcons

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kimo.core.ai.ModelDownloadProgress
import com.kimo.core.model.LocalModelSpec
import com.kimo.core.model.ModelCategory
import com.kimo.core.model.ModelInstallStatus
import com.kimo.design.tokens.KimoDesign
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoPalette
import com.kimo.design.tokens.KimoSpacing
import com.kimo.design.tokens.LocalKimoMotion
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

/** When true, Studio surfaces/cards/chips/buttons omit outer BorderStroke outlines for flat tonal styling. */
val LocalStudioBorderless = compositionLocalOf { true }

/**
 * Tactile spring scale micro-interaction shared across buttons, chips, icon pills, and cards.
 */
@Composable
fun Modifier.kimoPressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.955f,
    enabled: Boolean = true
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = 0.62f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "kimo_press_scale"
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

@Composable
fun StudioPrimaryPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    enabled: Boolean = true,
    hapticsEnabled: Boolean = true,
    testTag: String = "studio_primary_button"
) {
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scheme = MaterialTheme.colorScheme
    val cornerDp by animateDpAsState(
        targetValue = if (pressed && enabled) 11.dp else 16.dp,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessHigh),
        label = "primary_pill_corner"
    )
    val bgColor by animateColorAsState(
        targetValue = if (enabled) scheme.primary else scheme.surfaceContainerHighest,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "primary_pill_bg"
    )
    val fgColor by animateColorAsState(
        targetValue = if (enabled) scheme.onPrimary else scheme.onSurface.copy(alpha = 0.42f),
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "primary_pill_fg"
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .kimoPressScale(interactionSource, pressedScale = 0.965f, enabled = enabled)
            .defaultMinSize(minWidth = 88.dp, minHeight = 48.dp)
            .clip(RoundedCornerShape(cornerDp))
            .background(bgColor)
            .drawBehind {
                if (enabled) {
                    // Crisp 1dp top hardware specular rim highlight
                    drawLine(
                        color = Color.White.copy(alpha = if (pressed) 0.14f else 0.30f),
                        start = Offset(size.width * 0.12f, 0.8.dp.toPx()),
                        end = Offset(size.width * 0.88f, 0.8.dp.toPx()),
                        strokeWidth = 1.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(bounded = true, color = fgColor),
                onClick = {
                    KimoHaptics.performPrimaryAction(view, hapticsEnabled)
                    onClick()
                }
            )
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = fgColor,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = fgColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun StudioSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    enabled: Boolean = true,
    hapticsEnabled: Boolean = true,
    testTag: String = "studio_secondary_button"
) {
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scheme = MaterialTheme.colorScheme
    val cornerDp by animateDpAsState(
        targetValue = if (pressed && enabled) 11.dp else 15.dp,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessHigh),
        label = "secondary_btn_corner"
    )
    val bgColor by animateColorAsState(
        targetValue = if (enabled) scheme.surfaceContainerHigh else scheme.surfaceContainerLow,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "secondary_btn_bg"
    )
    val fgColor = if (enabled) scheme.onSurface else scheme.onSurface.copy(alpha = 0.42f)
    Surface(
        onClick = {
            KimoHaptics.performSnapTick(view, hapticsEnabled)
            onClick()
        },
        enabled = enabled,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(cornerDp),
        color = bgColor,
        contentColor = fgColor,
        border = if (LocalStudioBorderless.current) null else BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = if (enabled) 0.58f else 0.22f)),
        modifier = modifier
            .kimoPressScale(interactionSource, pressedScale = 0.965f, enabled = enabled)
            .defaultMinSize(minWidth = 84.dp, minHeight = 46.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .drawBehind {
                    if (enabled) {
                        drawLine(
                            color = Color.White.copy(alpha = if (pressed) 0.06f else 0.14f),
                            start = Offset(size.width * 0.12f, 0.8.dp.toPx()),
                            end = Offset(size.width * 0.88f, 0.8.dp.toPx()),
                            strokeWidth = 0.9.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                }
                .padding(horizontal = 14.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = fgColor,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Medium,
                color = fgColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Clean Material 3 tonal pill action button for inline card and toolbar actions.
 */
@Composable
fun StudioBorderlessButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    selected: Boolean = false,
    enabled: Boolean = true,
    tint: Color? = null,
    hapticsEnabled: Boolean = true,
    testTag: String = "studio_borderless_button"
) {
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scheme = MaterialTheme.colorScheme
    val cornerDp by animateDpAsState(
        targetValue = when {
            pressed && enabled -> 10.dp
            selected -> 20.dp
            else -> 13.dp
        },
        animationSpec = spring(dampingRatio = 0.70f, stiffness = Spring.StiffnessHigh),
        label = "borderless_corner"
    )
    val bgColor by animateColorAsState(
        targetValue = when {
            !enabled -> scheme.surfaceContainerLow
            selected -> scheme.primaryContainer
            else -> scheme.surfaceContainerHigh
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "borderless_bg"
    )
    val contentColor = tint ?: if (selected) {
        scheme.onPrimaryContainer
    } else {
        scheme.onSurface
    }
    Surface(
        onClick = {
            KimoHaptics.performSnapTick(view, hapticsEnabled)
            onClick()
        },
        enabled = enabled,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(cornerDp),
        color = bgColor,
        contentColor = if (enabled) contentColor else contentColor.copy(alpha = 0.4f),
        border = if (LocalStudioBorderless.current) {
            null
        } else {
            BorderStroke(
                width = if (selected && enabled) 1.3.dp else 1.dp,
                color = if (selected && enabled) scheme.primary.copy(alpha = 0.58f) else scheme.outlineVariant.copy(alpha = 0.42f)
            )
        },
        modifier = modifier
            .kimoPressScale(interactionSource, pressedScale = 0.965f, enabled = enabled)
            .defaultMinSize(minHeight = 44.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = if (enabled) contentColor else contentColor.copy(alpha = 0.4f),
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (enabled) contentColor else contentColor.copy(alpha = 0.4f),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Clean Material 3 segmented button group with Squircle-to-Pill morphing (`10dp <-> 24dp`),
 * animated accent stroke, scrollable overflow, and tactile haptics.
 */
@Composable
fun <T> StudioExpressiveButtonGroup(
    items: List<T>,
    selectedItem: T,
    labelFor: (T) -> String,
    iconFor: ((T) -> ImageVector?)? = null,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    scrollable: Boolean = true,
    hapticsEnabled: Boolean = true,
    testTagPrefix: String = "expr_group"
) {
    val view = LocalView.current
    val scheme = MaterialTheme.colorScheme
    val rowModifier = if (scrollable) {
        modifier.horizontalScroll(rememberScrollState())
    } else {
        modifier
    }
    Row(
        modifier = rowModifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEachIndexed { index, item ->
            val selected = item == selectedItem
            val itemInteraction = remember { MutableInteractionSource() }
            val pressed by itemInteraction.collectIsPressedAsState()
            val cornerRadius by animateDpAsState(
                targetValue = when {
                    pressed -> 10.dp
                    selected -> 24.dp
                    else -> 11.dp
                },
                animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
                label = "expr_corner_$index"
            )
            val containerColor by animateColorAsState(
                targetValue = if (selected) scheme.primary else scheme.surfaceContainerHigh,
                label = "expr_bg_$index"
            )
            val contentColor = if (selected) scheme.onPrimary else scheme.onSurfaceVariant
            Surface(
                onClick = {
                    KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                    onSelect(item)
                },
                interactionSource = itemInteraction,
                shape = RoundedCornerShape(cornerRadius),
                color = containerColor,
                contentColor = contentColor,
                border = when {
                    LocalStudioBorderless.current -> null
                    selected -> BorderStroke(1.5.dp, scheme.primary.copy(alpha = 0.9f))
                    else -> BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.5f))
                },
                modifier = Modifier
                    .kimoPressScale(itemInteraction, pressedScale = 0.94f)
                    .defaultMinSize(minHeight = KimoSpacing.minTouchTarget)
                    .testTag("${testTagPrefix}_$index")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    val icon = iconFor?.invoke(item)
                    if (icon != null) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = contentColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text(
                        text = labelFor(item),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = contentColor,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun StudioIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color = Color.Transparent,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    iconRotation: Float = 0f,
    hapticsEnabled: Boolean = true,
    testTag: String = "studio_icon_button"
) {
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val cornerDp by animateDpAsState(
        targetValue = if (pressed && enabled) 13.dp else 22.dp,
        animationSpec = spring(dampingRatio = 0.66f, stiffness = Spring.StiffnessHigh),
        label = "studio_icon_corner"
    )
    val effectiveContainer by animateColorAsState(
        targetValue = when {
            !enabled && containerColor == Color.Transparent -> Color.Transparent
            !enabled -> containerColor.copy(alpha = 0.40f)
            pressed && containerColor == Color.Transparent -> tint.copy(alpha = 0.12f)
            else -> containerColor
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "studio_icon_bg"
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .kimoPressScale(interactionSource, pressedScale = 0.90f, enabled = enabled)
            .minimumInteractiveComponentSize()
            .size(44.dp)
            .clip(RoundedCornerShape(cornerDp))
            .background(effectiveContainer)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(bounded = true, color = tint),
                onClick = {
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    onClick()
                }
            )
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (enabled) tint else tint.copy(alpha = 0.38f),
            modifier = Modifier
                .size(20.dp)
                .graphicsLayer { rotationZ = iconRotation }
        )
    }
}

@Composable
fun StudioSelectableChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    enabled: Boolean = true,
    darkChrome: Boolean = false,
    hapticsEnabled: Boolean = true,
    testTag: String = "studio_chip"
) {
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scheme = MaterialTheme.colorScheme
    val bgColor by animateColorAsState(
        targetValue = when {
            darkChrome && selected -> scheme.primary.copy(alpha = 0.24f)
            darkChrome -> Color(0xFF1A202B)
            selected -> scheme.primaryContainer
            else -> scheme.surfaceContainerHigh
        },
        label = "chip_bg"
    )
    val contentColor = when {
        darkChrome && selected -> Color.White
        darkChrome -> Color.White.copy(alpha = if (enabled) 0.84f else 0.35f)
        selected -> scheme.onPrimaryContainer
        else -> scheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.42f)
    }
    val borderStroke = when {
        LocalStudioBorderless.current -> null
        darkChrome && selected -> BorderStroke(1.5.dp, scheme.primary.copy(alpha = 0.86f))
        darkChrome -> BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
        selected -> BorderStroke(1.5.dp, scheme.primary.copy(alpha = 0.72f))
        else -> BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.5f))
    }
    val chipCorner by animateDpAsState(
        targetValue = when {
            pressed && enabled -> 9.dp
            selected -> 24.dp
            else -> 10.dp
        },
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "chip_corner"
    )
    Surface(
        onClick = {
            KimoHaptics.performSnapTick(view, hapticsEnabled)
            onClick()
        },
        enabled = enabled,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(chipCorner),
        color = bgColor,
        contentColor = contentColor,
        border = borderStroke,
        modifier = modifier
            .kimoPressScale(interactionSource, pressedScale = 0.94f, enabled = enabled)
            .defaultMinSize(minHeight = 40.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
            } else if (selected) {
                StudioLiveLedDot(
                    active = true,
                    color = if (darkChrome) scheme.primary else scheme.primary,
                    dotSize = 4.5.dp
                )
                Spacer(modifier = Modifier.width(3.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = contentColor,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun StudioSurfaceCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(16.dp)
    val cardBorder = if (LocalStudioBorderless.current) null else BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.45f))
    if (onClick != null) {
        Surface(
            onClick = onClick,
            interactionSource = interactionSource,
            shape = shape,
            color = scheme.surfaceContainerLow,
            contentColor = scheme.onSurface,
            tonalElevation = 1.dp,
            border = cardBorder,
            modifier = modifier.kimoPressScale(interactionSource, pressedScale = 0.975f)
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                content = content
            )
        }
    } else {
        Surface(
            shape = shape,
            color = scheme.surfaceContainerLow,
            contentColor = scheme.onSurface,
            tonalElevation = 1.dp,
            border = cardBorder,
            modifier = modifier
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                content = content
            )
        }
    }
}

/**
 * Collapsible Haptic Drawer for Studio inspector sections with smooth spring animation.
 */
@Composable
fun StudioCollapsibleHapticDrawer(
    title: String,
    subtitle: String? = null,
    icon: ImageVector? = null,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    hapticsEnabled: Boolean = true,
    testTag: String = "studio_collapsible_drawer",
    content: @Composable ColumnScope.() -> Unit
) {
    val view = LocalView.current
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "drawer_chevron_rotation"
    )
    StudioSurfaceCard(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = KimoSpacing.minTouchTarget)
                .clip(MaterialTheme.shapes.small)
                .clickable {
                    KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                    onToggle()
                }
                .testTag(testTag),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(KimoSpacing.xs))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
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
            }
            Icon(
                imageVector = AppIcons.ExpandMore,
                contentDescription = if (expanded) "Collapse" else "Expand",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.rotate(rotation)
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(),
            exit = shrinkVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeOut()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = KimoSpacing.sm),
                content = content
            )
        }
    }
}

const val STUDIO_DRAWER_MAX_HEIGHT_FRACTION: Float = 0.70f

/**
 * Pure height calculation for app-wide resizable drawers capped strictly at [maxFraction] (default 70%)
 * of the available window height.
 */
internal fun computeDrawerTargetHeightDp(
    windowHeightDp: Float,
    currentHeightDp: Float,
    dragDeltaDp: Float,
    minHeightDp: Float = 180f,
    maxFraction: Float = STUDIO_DRAWER_MAX_HEIGHT_FRACTION
): Float {
    val maxDp = (windowHeightDp * maxFraction).coerceAtLeast(minHeightDp)
    return (currentHeightDp - dragDeltaDp).coerceIn(minHeightDp, maxDp)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudioBottomDrawer(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    maxHeightFraction: Float = STUDIO_DRAWER_MAX_HEIGHT_FRACTION,
    content: @Composable ColumnScope.() -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val density = androidx.compose.ui.platform.LocalDensity.current
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val windowHeightPx = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.height
    val windowHeightDp = remember(windowHeightPx, configuration.screenHeightDp, density) {
        val cfgDp = configuration.screenHeightDp.toFloat().coerceAtLeast(360f)
        if (windowHeightPx > 0) {
            maxOf(cfgDp, with(density) { windowHeightPx.toDp().value })
        } else {
            cfgDp
        }
    }
    val minDrawerDp = 180f
    val maxDrawerDp = (windowHeightDp * maxHeightFraction.coerceIn(0.45f, 0.85f)).coerceAtLeast(240f)
    val initialClampedMin = minDrawerDp.coerceAtMost(maxDrawerDp)
    var measuredContentHeightDp by remember(maxDrawerDp) {
        mutableStateOf((maxDrawerDp * 0.62f).coerceIn(initialClampedMin, maxDrawerDp))
    }
    var draggedHeightDp by remember { mutableStateOf<Float?>(null) }
    var isDraggingSheet by remember { mutableStateOf(false) }
    val currentHeightState by rememberUpdatedState(draggedHeightDp ?: measuredContentHeightDp)
    val latestOnDismiss by rememberUpdatedState(onDismiss)
    val motion = LocalKimoMotion.current
    val animatedDraggedHeightDp by animateFloatAsState(
        targetValue = draggedHeightDp ?: measuredContentHeightDp,
        animationSpec = when {
            motion.reducedMotion -> snap()
            isDraggingSheet -> spring(dampingRatio = 1f, stiffness = 2400f)
            else -> spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)
        },
        label = "drawer_rubber_band_height"
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = null,
        containerColor = containerColor,
        contentColor = contentColor,
        modifier = modifier
    ) {
        val sheetHeightModifier = if (draggedHeightDp != null) {
            Modifier.height(animatedDraggedHeightDp.coerceIn(initialClampedMin, maxDrawerDp + 40f).dp)
        } else {
            Modifier.heightIn(max = maxDrawerDp.dp)
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                .navigationBarsPadding()
                .imePadding()
                .then(sheetHeightModifier)
                .onSizeChanged { size ->
                    if (draggedHeightDp == null && size.height > 0) {
                        measuredContentHeightDp = with(density) { size.height.toDp().value }
                            .coerceIn(initialClampedMin, maxDrawerDp)
                    }
                }
        ) {
            // App-wide top drag handle with rubber-band resistance past 70% height & spring settle
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp)
                    .pointerInput(maxDrawerDp, density) {
                        var workingDp = currentHeightState
                        detectVerticalDragGestures(
                            onDragStart = {
                                isDraggingSheet = true
                                workingDp = currentHeightState.coerceIn(initialClampedMin, maxDrawerDp)
                            },
                            onVerticalDrag = { change, dragAmountPx ->
                                change.consume()
                                val deltaDp = with(density) { dragAmountPx.toDp().value }
                                workingDp = (workingDp - deltaDp).coerceIn(96f, maxDrawerDp + 160f)
                                draggedHeightDp = computeDrawerRubberBandHeightDp(
                                    rawTargetDp = workingDp,
                                    minDp = initialClampedMin,
                                    maxDp = maxDrawerDp
                                )
                            },
                            onDragEnd = {
                                isDraggingSheet = false
                                if (workingDp < 132f) {
                                    latestOnDismiss()
                                } else {
                                    draggedHeightDp = workingDp.coerceIn(initialClampedMin, maxDrawerDp)
                                }
                            },
                            onDragCancel = {
                                isDraggingSheet = false
                                draggedHeightDp = workingDp.coerceIn(initialClampedMin, maxDrawerDp)
                            }
                        )
                    }
                    .pointerInput(maxDrawerDp) {
                        detectTapGestures(
                            onTap = {
                                val current = currentHeightState
                                draggedHeightDp = if (current >= maxDrawerDp - 24f) {
                                    null
                                } else {
                                    maxDrawerDp
                                }
                            }
                        )
                    }
                    .testTag("studio_bottom_drawer_drag_handle")
            ) {
                Box(
                    modifier = Modifier
                        .width(42.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.42f))
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (draggedHeightDp != null) Modifier.weight(1f, fill = true) else Modifier)
                    .padding(horizontal = KimoSpacing.md),
                content = content
            )
        }
    }
}

enum class StudioNotificationType {
    INFO,
    SUCCESS,
    WARNING
}

@Composable
fun StudioNotificationBanner(
    visible: Boolean,
    message: String,
    type: StudioNotificationType = StudioNotificationType.INFO,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    drainDurationMs: Int = 3400
) {
    val drainProgress = remember { Animatable(1f) }
    LaunchedEffect(visible, message) {
        if (visible) {
            drainProgress.snapTo(1f)
            drainProgress.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = drainDurationMs.coerceAtLeast(1000), easing = LinearEasing)
            )
        } else {
            drainProgress.snapTo(0f)
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)) { -it } + fadeIn(),
        exit = slideOutVertically { -it } + fadeOut(),
        modifier = modifier
    ) {
        val accent = when (type) {
            StudioNotificationType.SUCCESS -> KimoDesign.colors.success
            StudioNotificationType.WARNING -> KimoDesign.colors.warning
            StudioNotificationType.INFO -> MaterialTheme.colorScheme.primary
        }
        val icon = when (type) {
            StudioNotificationType.SUCCESS -> AppIcons.CheckCircleFilled
            StudioNotificationType.WARNING -> AppIcons.Warning
            StudioNotificationType.INFO -> AppIcons.Info
        }
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = if (LocalStudioBorderless.current) null else BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (type == StudioNotificationType.SUCCESS) {
                        StudioCheckmarkBurst(
                            visible = visible,
                            color = accent,
                            modifier = Modifier.size(20.dp)
                        )
                    } else {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (actionLabel != null && onAction != null) {
                        Surface(
                            onClick = onAction,
                            shape = CircleShape,
                            color = accent.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = actionLabel,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false,
                                color = accent,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(KimoSpacing.minTouchTarget)
                            .testTag("studio_notification_dismiss")
                    ) {
                        Icon(
                            imageVector = AppIcons.Close,
                            contentDescription = "Dismiss notification",
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                // Hairline Drain-Progress bar along bottom edge
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.4.dp)
                ) {
                    val p = drainProgress.value.coerceIn(0f, 1f)
                    if (p > 0.005f) {
                        drawRect(
                            color = accent.copy(alpha = 0.85f),
                            size = Size(size.width * p, size.height)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Custom mechanical pill toggle switch with Inertia Capsule-Stretch thumb mid-travel & TalkBack semantics.
 */
@Composable
fun StudioExpressiveSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    hapticsEnabled: Boolean = true,
    testTag: String = "studio_switch"
) {
    val view = LocalView.current
    val motion = LocalKimoMotion.current
    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimary
    val trackOff = MaterialTheme.colorScheme.surfaceVariant
    val thumbOff = MaterialTheme.colorScheme.onSurfaceVariant
    val outline = MaterialTheme.colorScheme.outline

    val thumbBias by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = motion.tactileDetentSpring(),
        label = "studio_switch_bias"
    )
    val trackColor by animateColorAsState(
        targetValue = when {
            !enabled && checked -> primary.copy(alpha = 0.42f)
            !enabled -> trackOff.copy(alpha = 0.42f)
            checked -> primary
            else -> trackOff
        },
        animationSpec = motion.crispSpring(),
        label = "studio_switch_track"
    )
    val thumbColor by animateColorAsState(
        targetValue = when {
            !enabled && checked -> onPrimary.copy(alpha = 0.72f)
            !enabled -> thumbOff.copy(alpha = 0.45f)
            checked -> onPrimary
            else -> thumbOff
        },
        animationSpec = motion.crispSpring(),
        label = "studio_switch_thumb"
    )

    val isBorderless = LocalStudioBorderless.current
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = { next ->
                    KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                    onCheckedChange(next)
                }
            )
            .testTag(testTag)
    ) {
        Canvas(
            modifier = Modifier.size(width = 50.dp, height = 28.dp)
        ) {
            val radius = size.height / 2f
            drawRoundRect(
                color = trackColor,
                cornerRadius = CornerRadius(radius, radius)
            )
            if (!checked && !isBorderless) {
                drawRoundRect(
                    color = outline.copy(alpha = if (enabled) 0.55f else 0.25f),
                    cornerRadius = CornerRadius(radius, radius),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.2.dp.toPx())
                )
            }
            val clampedBias = thumbBias.coerceIn(0f, 1f)
            val baseDiameter = (16f + 4f * clampedBias).dp.toPx()
            // Inertia Capsule-Stretch: thumb stretches horizontally mid-travel then snaps back to circle
            val travelStretch = sin(PI * clampedBias).toFloat().coerceIn(0f, 1f) * 6.5.dp.toPx()
            val thumbW = baseDiameter + travelStretch
            val thumbH = baseDiameter
            val inset = (size.height - baseDiameter) / 2f
            val travel = (size.width - thumbW - inset * 2f).coerceAtLeast(0f)
            val leftX = inset + travel * clampedBias
            drawRoundRect(
                color = thumbColor,
                topLeft = Offset(leftX, (size.height - thumbH) / 2f),
                size = Size(thumbW, thumbH),
                cornerRadius = CornerRadius(thumbH / 2f, thumbH / 2f)
            )
        }
    }
}

@Composable
fun StudioAlertDialog(
    title: String,
    body: String,
    confirmLabel: String,
    dismissLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    isDestructive: Boolean = false,
    hapticsEnabled: Boolean = true,
    content: (@Composable () -> Unit)? = null
) {
    val view = LocalView.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(KimoSpacing.xs)) {
                if (body.isNotBlank()) {
                    Text(
                        text = body,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                content?.invoke()
            }
        },
        confirmButton = {
            StudioBorderlessButton(
                text = confirmLabel,
                selected = !isDestructive,
                tint = if (isDestructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                onClick = {
                    KimoHaptics.performConfirm(view, hapticsEnabled)
                    onConfirm()
                },
                testTag = "dialog_confirm"
            )
        },
        dismissButton = {
            StudioBorderlessButton(
                text = dismissLabel,
                onClick = onDismiss,
                testTag = "dialog_cancel"
            )
        }
    )
}

/**
 * Custom animated rounded-capsule progress bar replacing Material LinearProgressIndicator.
 */
@Composable
fun StudioProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    trackColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    fillColor: Color = MaterialTheme.colorScheme.primary,
    height: Dp = 6.dp
) {
    val motion = LocalKimoMotion.current
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = motion.crispSpring(),
        label = "studio_progress_fill"
    )
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(CircleShape)
    ) {
        val radius = size.height / 2f
        drawRoundRect(
            color = trackColor,
            cornerRadius = CornerRadius(radius, radius)
        )
        val fillW = (size.width * animatedProgress).coerceIn(0f, size.width)
        if (fillW > 0f) {
            drawRoundRect(
                color = fillColor,
                size = Size(fillW.coerceAtLeast(size.height), size.height),
                cornerRadius = CornerRadius(radius, radius)
            )
        }
    }
}

@Composable
fun StudioIndeterminateProgressBar(
    modifier: Modifier = Modifier,
    trackColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    fillColor: Color = MaterialTheme.colorScheme.primary,
    height: Dp = 6.dp
) {
    val motion = LocalKimoMotion.current
    val transition = rememberInfiniteTransition(label = "studio_indeterminate")
    val phase by if (motion.reducedMotion) {
        remember { mutableStateOf(0.5f) }
    } else {
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1200)
            ),
            label = "studio_indeterminate_phase"
        )
    }
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(CircleShape)
    ) {
        val radius = size.height / 2f
        drawRoundRect(
            color = trackColor,
            cornerRadius = CornerRadius(radius, radius)
        )
        val segmentW = size.width * 0.34f
        val startX = -segmentW + (size.width + segmentW) * phase
        drawRoundRect(
            color = fillColor,
            topLeft = Offset(startX.coerceAtLeast(0f), 0f),
            size = Size(
                width = (segmentW - (0f - startX).coerceAtLeast(0f)).coerceAtMost(size.width - startX.coerceAtLeast(0f)).coerceAtLeast(0f),
                height = size.height
            ),
            cornerRadius = CornerRadius(radius, radius)
        )
    }
}


/**
 * Custom Canvas + pointerInput tactile slider featuring the unified horizontal capsule pill thumb
 * that scales smoothly with the active track on interaction and springs back on release.
 */
@Composable
fun StudioSlider(
    label: String,
    valueText: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    onValueChangeFinished: (() -> Unit)? = null,
    onReset: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    compact: Boolean = false,
    hapticsEnabled: Boolean = true,
    activeColor: Color = MaterialTheme.colorScheme.primary,
    inactiveColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    labelColor: Color = MaterialTheme.colorScheme.onSurface,
    valueTextColor: Color = activeColor,
    thumbIdleColor: Color = activeColor,
    testTag: String = "studio_slider"
) {
    val haptic = LocalHapticFeedback.current
    val motion = LocalKimoMotion.current
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(1e-5f)
    val isBipolar = valueRange.start < 0f && valueRange.endInclusive > 0f
    val zeroFraction = if (isBipolar) ((0f - valueRange.start) / span).coerceIn(0f, 1f) else -1f
    val clamped = value.coerceIn(valueRange.start, valueRange.endInclusive)
    val fraction = ((clamped - valueRange.start) / span).coerceIn(0f, 1f)

    var isInteracting by remember { mutableStateOf(false) }
    var lastHapticBucket by remember { mutableIntStateOf((fraction * 20f).roundToInt()) }
    var wasZeroLocked by remember { mutableStateOf(isBipolar && abs(clamped) <= span * 0.005f) }
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    val latestOnFinished by rememberUpdatedState(onValueChangeFinished)
    val latestOnReset by rememberUpdatedState(onReset)
    val latestHapticsEnabled by rememberUpdatedState(hapticsEnabled)
    val latestEnabled by rememberUpdatedState(enabled)

    val expandFraction by animateFloatAsState(
        targetValue = if (isInteracting && enabled) 1f else 0f,
        animationSpec = motion.tactileDetentSpring(),
        label = "studio_slider_thumb_expand"
    )
    val surfaceColor = MaterialTheme.colorScheme.surface
    val effectiveActiveColor = if (enabled) activeColor else activeColor.copy(alpha = 0.38f)
    val effectiveThumbColor = if (enabled) thumbIdleColor else thumbIdleColor.copy(alpha = 0.45f)

    Column(modifier = modifier.fillMaxWidth()) {
        if (label.isNotEmpty() || valueText.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.bodyMedium,
                    color = if (enabled) labelColor else labelColor.copy(alpha = 0.45f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (isInteracting && valueText.isNotEmpty()) {
                    Surface(
                        shape = CircleShape,
                        color = effectiveActiveColor.copy(alpha = 0.18f),
                        border = if (LocalStudioBorderless.current) null else BorderStroke(0.9.dp, effectiveActiveColor.copy(alpha = 0.55f))
                    ) {
                        StudioOdometerText(
                            text = valueText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = valueTextColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                } else {
                    Text(
                        text = valueText,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (enabled) valueTextColor else valueTextColor.copy(alpha = 0.45f),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

    val latestFraction by rememberUpdatedState(fraction)
    val trackTouchHeight = if (compact) 34.dp else 44.dp
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(trackTouchHeight)
            .semantics { stateDescription = valueText }
            .pointerInput(valueRange, enabled) {
                if (!latestEnabled) return@pointerInput
                val horizontalPad = 16.dp.toPx()
                val thumbHitHalfWidth = 28.dp.toPx()
                var lastThumbTapMs = 0L
                fun dispatchX(rawX: Float) {
                    val usable = (size.width - horizontalPad * 2f).coerceAtLeast(1f)
                    val f = ((rawX - horizontalPad) / usable).coerceIn(0f, 1f)
                    val rawVal = valueRange.start + f * span
                    val nextVal = applyBipolarZeroDetent(rawVal, valueRange)
                    val nowZero = isBipolar && nextVal == 0f
                    val bucket = (f * 20f).roundToInt()
                    if (nowZero && !wasZeroLocked) {
                        if (latestHapticsEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        lastHapticBucket = bucket
                    } else if (bucket != lastHapticBucket) {
                        lastHapticBucket = bucket
                        if (latestHapticsEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    }
                    wasZeroLocked = nowZero
                    latestOnValueChange(nextVal)
                }
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val usable = (size.width - horizontalPad * 2f).coerceAtLeast(1f)
                    val thumbX = horizontalPad + usable * latestFraction
                    if (abs(down.position.x - thumbX) > thumbHitHalfWidth) {
                        return@awaitEachGesture
                    }
                    val grabOffsetX = down.position.x - thumbX
                    val downTimeMs = down.uptimeMillis
                    var dragged = false
                    down.consume()
                    isInteracting = true
                    if (latestHapticsEnabled) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            isInteracting = false
                            if (!dragged && latestOnReset != null) {
                                if (downTimeMs - lastThumbTapMs in 1L..320L) {
                                    latestOnReset?.invoke()
                                    if (latestHapticsEnabled) {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    }
                                    lastThumbTapMs = 0L
                                } else {
                                    lastThumbTapMs = downTimeMs
                                }
                            } else {
                                latestOnFinished?.invoke()
                            }
                            break
                        }
                        if (abs(change.position.x - down.position.x) > viewConfiguration.touchSlop * 0.25f) {
                            dragged = true
                        }
                        if (dragged) {
                            change.consume()
                            dispatchX(change.position.x - grabOffsetX)
                        }
                    }
                    isInteracting = false
                }
            }
            .testTag(testTag)
    ) {
            val t = expandFraction.coerceIn(0f, 1f)
            val horizontalPad = 16.dp.toPx()
            val usableWidth = (size.width - horizontalPad * 2f).coerceAtLeast(1f)
            val centerY = size.height / 2f

            // Interactive track scales smoothly thicker on tap/drag for tactile feedback
            val baseTrackH = if (compact) 4.dp.toPx() else 5.dp.toPx()
            val expandedTrackH = if (compact) 7.5.dp.toPx() else 9.dp.toPx()
            val trackH = baseTrackH + (expandedTrackH - baseTrackH) * t
            val thumbX = horizontalPad + usableWidth * fraction

            // Inactive track capsule
            drawRoundRect(
                color = inactiveColor,
                topLeft = Offset(horizontalPad, centerY - trackH / 2f),
                size = Size(usableWidth, trackH),
                cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
            )
            // Active fill capsule (from zero notch if bipolar, else from start)
            if (isBipolar && zeroFraction in 0f..1f) {
                val zeroX = horizontalPad + usableWidth * zeroFraction
                val fillLeft = minOf(zeroX, thumbX)
                val fillW = abs(thumbX - zeroX)
                if (fillW > 0.5f) {
                    drawRoundRect(
                        color = effectiveActiveColor,
                        topLeft = Offset(fillLeft, centerY - trackH / 2f),
                        size = Size(fillW, trackH),
                        cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
                    )
                }
                // Crisp Zero-Detent center notch tick
                drawLine(
                    color = effectiveActiveColor.copy(alpha = 0.72f),
                    start = Offset(zeroX, centerY - trackH * 0.95f),
                    end = Offset(zeroX, centerY + trackH * 0.95f),
                    strokeWidth = 1.6.dp.toPx(),
                    cap = StrokeCap.Round
                )
            } else {
                val activeW = (thumbX - horizontalPad).coerceAtLeast(0f)
                if (activeW > 0f) {
                    drawRoundRect(
                        color = effectiveActiveColor,
                        topLeft = Offset(horizontalPad, centerY - trackH / 2f),
                        size = Size(activeW, trackH),
                        cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
                    )
                }
            }

            // Horizontal pill thumb that smoothly scales up with the track on tap/drag
            val baseThumbW = if (compact) 20.dp.toPx() else 24.dp.toPx()
            val baseThumbH = if (compact) 9.5.dp.toPx() else 11.dp.toPx()
            val thumbScale = 1f + 0.30f * t
            val thumbW = baseThumbW * thumbScale
            val thumbH = baseThumbH * thumbScale

            // Soft interactive glow halo when pressed/dragged
            if (t > 0.02f) {
                val glowPad = 4.5.dp.toPx() * t
                drawRoundRect(
                    color = effectiveActiveColor.copy(alpha = 0.22f * t),
                    topLeft = Offset(
                        thumbX - thumbW / 2f - glowPad,
                        centerY - thumbH / 2f - glowPad
                    ),
                    size = Size(thumbW + glowPad * 2f, thumbH + glowPad * 2f),
                    cornerRadius = CornerRadius((thumbH + glowPad * 2f) / 2f, (thumbH + glowPad * 2f) / 2f)
                )
            }

            // High-contrast surface ring around the horizontal pill thumb
            val ringPad = 2.dp.toPx()
            drawRoundRect(
                color = surfaceColor,
                topLeft = Offset(
                    thumbX - thumbW / 2f - ringPad,
                    centerY - thumbH / 2f - ringPad
                ),
                size = Size(thumbW + ringPad * 2f, thumbH + ringPad * 2f),
                cornerRadius = CornerRadius((thumbH + ringPad * 2f) / 2f, (thumbH + ringPad * 2f) / 2f)
            )

            // Main horizontal pill thumb
            drawRoundRect(
                color = effectiveThumbColor,
                topLeft = Offset(thumbX - thumbW / 2f, centerY - thumbH / 2f),
                size = Size(thumbW, thumbH),
                cornerRadius = CornerRadius(thumbH / 2f, thumbH / 2f)
            )

            // Subtle inner horizontal tactile sheen line
            val sheenW = thumbW * 0.44f
            val sheenH = (1.5f + 0.5f * t).dp.toPx()
            drawRoundRect(
                color = surfaceColor.copy(alpha = 0.72f),
                topLeft = Offset(thumbX - sheenW / 2f, centerY - sheenH / 2f),
                size = Size(sheenW, sheenH),
                cornerRadius = CornerRadius(sheenH / 2f, sheenH / 2f)
            )
        }
    }
}

/**
 * Nothing-style tactile horizontal ruler dial slider with edge-fading ticks,
 * Hardware Red center needle, bipolar zero-detent notch, and per-tick TextHandleMove haptics.
 */
@Composable
fun KimoRulerSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float> = 0f..100f,
    step: Float = 1f,
    modifier: Modifier = Modifier,
    tickColor: Color = MaterialTheme.colorScheme.onSurface,
    needleColor: Color = KimoPalette.HardwareRed,
    hapticsEnabled: Boolean = true,
    testTag: String = "kimo_ruler_slider"
) {
    val haptic = LocalHapticFeedback.current
    val currentValue by rememberUpdatedState(value.coerceIn(valueRange.start, valueRange.endInclusive))
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    val latestHapticsEnabled by rememberUpdatedState(hapticsEnabled)
    val safeStep = step.coerceAtLeast(0.01f)
    val isBipolar = valueRange.start < 0f && valueRange.endInclusive > 0f
    var lastTickIndex by remember { mutableIntStateOf(((currentValue - valueRange.start) / safeStep).roundToInt()) }

    val tickSpacingDp = 10.dp
    val totalSteps = ((valueRange.endInclusive - valueRange.start) / safeStep).roundToInt().coerceAtLeast(1)

    val surfaceColor = MaterialTheme.colorScheme.surface
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
            .pointerInput(valueRange, safeStep) {
                val pxPerStep = tickSpacingDp.toPx()
                var rawAccum = currentValue
                detectHorizontalDragGestures(
                    onDragStart = { rawAccum = currentValue },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        val deltaValue = -(dragAmount / pxPerStep) * safeStep
                        rawAccum = (rawAccum + deltaValue).coerceIn(valueRange.start, valueRange.endInclusive)
                        val newValue = if (isBipolar) {
                            applyBipolarZeroDetent(rawAccum, valueRange, deadzoneFraction = 0.025f)
                        } else {
                            rawAccum
                        }
                        val currentTickIndex = ((newValue - valueRange.start) / safeStep).roundToInt()
                        if (currentTickIndex != lastTickIndex) {
                            if (latestHapticsEnabled) {
                                haptic.performHapticFeedback(
                                    if (isBipolar && newValue == 0f) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove
                                )
                            }
                            lastTickIndex = currentTickIndex
                        }
                        latestOnValueChange(newValue)
                    }
                )
            }
            .drawBehind {
                val centerX = size.width / 2f
                val centerY = size.height / 2f
                val pxPerStep = tickSpacingDp.toPx()
                val currentStepFloat = (currentValue - valueRange.start) / safeStep
                val zeroStepFloat = if (isBipolar) (0f - valueRange.start) / safeStep else -9999f

                for (i in 0..totalSteps) {
                    val x = centerX + (i - currentStepFloat) * pxPerStep
                    if (x < 0f || x > size.width) continue

                    val isZeroNotch = isBipolar && abs(i - zeroStepFloat) < 0.45f
                    val isMajorTick = i % 5 == 0 || isZeroNotch
                    val tickHeight = when {
                        isZeroNotch -> 22.dp.toPx()
                        isMajorTick -> 18.dp.toPx()
                        else -> 9.dp.toPx()
                    }
                    val distanceFromCenter = abs(x - centerX)
                    val alpha = (1f - (distanceFromCenter / centerX.coerceAtLeast(1f))).coerceIn(0.15f, 1f)

                    drawLine(
                        color = if (isZeroNotch) needleColor.copy(alpha = alpha) else tickColor.copy(alpha = alpha),
                        start = Offset(x, centerY - tickHeight / 2f),
                        end = Offset(x, centerY + tickHeight / 2f),
                        strokeWidth = if (isMajorTick) 2.dp.toPx() else 1.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }

                // Unified horizontal pill thumb matching StudioSlider across the app
                val thumbW = 24.dp.toPx()
                val thumbH = 11.dp.toPx()
                val ringPad = 2.dp.toPx()
                drawRoundRect(
                    color = surfaceColor,
                    topLeft = Offset(centerX - thumbW / 2f - ringPad, centerY - thumbH / 2f - ringPad),
                    size = Size(thumbW + ringPad * 2f, thumbH + ringPad * 2f),
                    cornerRadius = CornerRadius((thumbH + ringPad * 2f) / 2f, (thumbH + ringPad * 2f) / 2f)
                )
                drawRoundRect(
                    color = needleColor,
                    topLeft = Offset(centerX - thumbW / 2f, centerY - thumbH / 2f),
                    size = Size(thumbW, thumbH),
                    cornerRadius = CornerRadius(thumbH / 2f, thumbH / 2f)
                )
                val sheenW = thumbW * 0.44f
                val sheenH = 1.6.dp.toPx()
                drawRoundRect(
                    color = surfaceColor.copy(alpha = 0.72f),
                    topLeft = Offset(centerX - sheenW / 2f, centerY - sheenH / 2f),
                    size = Size(sheenW, sheenH),
                    cornerRadius = CornerRadius(sheenH / 2f, sheenH / 2f)
                )
            }
            .testTag(testTag)
    )
}

@Composable
fun StudioModelCard(
    spec: LocalModelSpec,
    status: ModelInstallStatus,
    onActionClick: () -> Unit,
    modifier: Modifier = Modifier,
    downloadProgress: ModelDownloadProgress? = null,
    verifiedSha256: String? = null,
    onDownloadClick: (() -> Unit)? = null,
    onCancelClick: (() -> Unit)? = null,
    onVerifyClick: (() -> Unit)? = null,
    onDeleteClick: (() -> Unit)? = null,
    hapticsEnabled: Boolean = true
) {
    val isBuiltIn = spec.category == ModelCategory.TEXT_TO_SPEECH || spec.downloadUrl.startsWith("system://")
    StudioSurfaceCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("model_card_${spec.id}"),
        onClick = onActionClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = KimoSpacing.sm)
            ) {
                Text(
                    text = spec.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val sizeLabel = if (spec.approxSizeMb > 0.0) "${spec.approxSizeMb.toInt()} MB" else "Built-in"
                Text(
                    text = "${spec.provider} • $sizeLabel",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            when {
                (status == ModelInstallStatus.DOWNLOADING || status == ModelInstallStatus.VERIFYING) && onCancelClick != null -> {
                    StudioBorderlessButton(
                        text = "Cancel",
                        leadingIcon = AppIcons.Cancel,
                        tint = KimoDesign.colors.warning,
                        onClick = onCancelClick,
                        hapticsEnabled = hapticsEnabled,
                        testTag = "model_card_cancel_${spec.id}"
                    )
                }
                status == ModelInstallStatus.INSTALLED && !isBuiltIn -> {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(KimoDesign.colors.success.copy(alpha = 0.14f))
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "Ready",
                                style = MaterialTheme.typography.labelMedium,
                                color = KimoDesign.colors.success,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        if (onDeleteClick != null) {
                            StudioIconButton(
                                icon = AppIcons.Delete,
                                contentDescription = "Remove ${spec.name}",
                                tint = MaterialTheme.colorScheme.error,
                                onClick = onDeleteClick,
                                hapticsEnabled = hapticsEnabled,
                                testTag = "model_card_delete_${spec.id}"
                            )
                        }
                    }
                }
                isBuiltIn -> {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(KimoDesign.colors.success.copy(alpha = 0.14f))
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "Built-in",
                            style = MaterialTheme.typography.labelMedium,
                            color = KimoDesign.colors.success,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
                onDownloadClick != null -> {
                    StudioBorderlessButton(
                        text = if (status == ModelInstallStatus.FAILED) "Retry" else "Get",
                        leadingIcon = if (status == ModelInstallStatus.FAILED) AppIcons.Refresh else MediaIcons.Download,
                        selected = true,
                        onClick = onDownloadClick,
                        hapticsEnabled = hapticsEnabled,
                        testTag = "model_card_download_${spec.id}"
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(KimoSpacing.xxs))
        Text(
            text = spec.description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        if (downloadProgress != null && (status == ModelInstallStatus.DOWNLOADING || status == ModelInstallStatus.VERIFYING)) {
            Spacer(modifier = Modifier.height(KimoSpacing.sm))
            StudioProgressBar(
                progress = downloadProgress.progressFraction.coerceIn(0f, 1f),
                fillColor = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = downloadProgress.statusText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        } else if (downloadProgress?.errorMessage != null && status == ModelInstallStatus.FAILED) {
            Spacer(modifier = Modifier.height(KimoSpacing.xs))
            Text(
                text = downloadProgress.errorMessage,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        } else if (status == ModelInstallStatus.INSTALLED && !verifiedSha256.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Verified • ${verifiedSha256.take(10)}…",
                    style = MaterialTheme.typography.labelSmall,
                    color = KimoDesign.colors.success
                )
                if (onVerifyClick != null) {
                    StudioBorderlessButton(
                        text = "Re-check",
                        onClick = onVerifyClick,
                        hapticsEnabled = hapticsEnabled,
                        testTag = "model_card_verify_${spec.id}"
                    )
                }
            }
        }
    }
}

/**
 * Reusable pill-shaped segmented selector capsule with animated active fill, checkmark badge,
 * and non-wrapping single-line text labels (used for Creation Mode, Quality tiers, etc.).
 */
@Composable
fun <T> StudioSegmentedCapsule(
    items: List<T>,
    selectedItem: T,
    labelFor: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    weightFor: (T) -> Float = { 1f },
    showCheckmark: Boolean = true,
    hapticsEnabled: Boolean = true,
    testTagFor: (T) -> String = { "capsule_item_${it.hashCode()}" }
) {
    val view = LocalView.current
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface,
        border = if (LocalStudioBorderless.current) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.26f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEach { item ->
                val selected = item == selectedItem
                val bgColor by animateColorAsState(
                    targetValue = if (selected) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "capsule_item_bg"
                )
                Surface(
                    onClick = {
                        KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                        onSelect(item)
                    },
                    shape = CircleShape,
                    color = bgColor,
                    modifier = Modifier
                        .weight(weightFor(item))
                        .defaultMinSize(minHeight = KimoSpacing.minTouchTarget)
                        .testTag(testTagFor(item))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (selected && showCheckmark) {
                            Icon(
                                imageVector = AppIcons.CheckCircleFilled,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                        }
                        Text(
                            text = labelFor(item),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/**
 * Reusable dotted studio canvas box for script, storyboard, and offline cue entry.
 */
@Composable
fun StudioDottedCanvasBox(
    modifier: Modifier = Modifier,
    backgroundColor: Color = KimoDesign.colors.dottedCanvasBackground,
    dotColor: Color = KimoDesign.colors.dottedCanvasDot,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(backgroundColor)
    ) {
        androidx.compose.foundation.Canvas(modifier = Modifier.matchParentSize()) {
            val step = 12.dp.toPx()
            var x = step
            while (x < size.width) {
                var y = step
                while (y < size.height) {
                    drawCircle(
                        color = dotColor,
                        radius = 1.dp.toPx(),
                        center = androidx.compose.ui.geometry.Offset(x, y)
                    )
                    y += step
                }
                x += step
            }
        }
        content()
    }
}

/**
 * Reusable pill dropdown selector with native DropdownMenu and haptic feedback.
 */
@Composable
fun <T> StudioDropdownPill(
    items: List<T>,
    selectedItem: T,
    labelFor: (T) -> String,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String = "Select option",
    hapticsEnabled: Boolean = true,
    testTag: String = "studio_dropdown_pill"
) {
    val view = LocalView.current
    val scheme = MaterialTheme.colorScheme
    val chevronRot by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "dropdown_chevron_rot"
    )
    Box(modifier = modifier) {
        Surface(
            onClick = {
                KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                onExpandedChange(true)
            },
            shape = RoundedCornerShape(14.dp),
            color = scheme.surfaceContainerHigh,
            border = if (LocalStudioBorderless.current) {
                null
            } else {
                BorderStroke(
                    width = 1.dp,
                    color = if (expanded) scheme.primary.copy(alpha = 0.55f) else scheme.outlineVariant.copy(alpha = 0.45f)
                )
            },
            modifier = Modifier
                .defaultMinSize(minHeight = 40.dp)
                .testTag(testTag)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = labelFor(selectedItem),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = scheme.onSurface,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
                Icon(
                    imageVector = AppIcons.CaretDown,
                    contentDescription = contentDescription,
                    tint = if (expanded) scheme.primary else scheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(15.dp)
                        .rotate(chevronRot)
                )
            }
        }
        androidx.compose.material3.DropdownMenu(
            expanded = expanded,
            onDismissRequest = { onExpandedChange(false) },
            shape = RoundedCornerShape(16.dp),
            containerColor = scheme.surfaceContainerHigh
        ) {
            items.forEach { item ->
                val isSelected = item == selectedItem
                androidx.compose.material3.DropdownMenuItem(
                    text = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = labelFor(item),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (isSelected) scheme.primary else scheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (isSelected) {
                                Icon(
                                    imageVector = AppIcons.Check,
                                    contentDescription = null,
                                    tint = scheme.primary,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    },
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onSelect(item)
                        onExpandedChange(false)
                    }
                )
            }
        }
    }
}

/**
 * Custom animated theme-based loading spinner replacing native CircularProgressIndicator.
 */
@Composable
fun StudioLoadingSpinner(
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    strokeWidth: Dp = 2.5.dp,
    color: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = color.copy(alpha = 0.18f)
) {
    val infinite = rememberInfiniteTransition(label = "studio_spinner")
    val angle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 820, easing = androidx.compose.animation.core.LinearEasing)
        ),
        label = "studio_spinner_angle"
    )
    Canvas(modifier = modifier.size(size)) {
        val strokePx = strokeWidth.toPx()
        val inset = strokePx / 2f
        val arcSize = Size(this.size.width - strokePx, this.size.height - strokePx)
        drawArc(
            color = trackColor,
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = arcSize,
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokePx, cap = StrokeCap.Round)
        )
        drawArc(
            color = color,
            startAngle = angle,
            sweepAngle = 108f,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = arcSize,
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokePx, cap = StrokeCap.Round)
        )
    }
}

/**
 * Reusable titled switch row with optional leading icon and subtitle for Settings & Studio panels.
 */
@Composable
fun StudioSettingSwitchRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    leadingIconTint: Color = MaterialTheme.colorScheme.primary,
    enabled: Boolean = true,
    hapticsEnabled: Boolean = true,
    testTag: String = "studio_setting_switch"
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = KimoSpacing.xxs),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .padding(end = KimoSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(KimoSpacing.xs)
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = leadingIconTint,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        StudioExpressiveSwitch(
            checked = checked,
            enabled = enabled,
            hapticsEnabled = hapticsEnabled,
            onCheckedChange = onCheckedChange,
            testTag = testTag
        )
    }
}

/**
 * Reusable onboarding/pager pill step indicator.
 */
@Composable
fun StudioStepIndicator(
    stepCount: Int,
    activeStep: Int,
    modifier: Modifier = Modifier,
    activeColor: Color = MaterialTheme.colorScheme.primary
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (index in 0 until stepCount) {
            val isActive = index == activeStep
            val width by animateDpAsState(
                targetValue = if (isActive) 24.dp else 6.dp,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "step_dot_$index"
            )
            Box(
                modifier = Modifier
                    .width(width)
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(if (isActive) activeColor else activeColor.copy(alpha = 0.45f))
            )
        }
    }
}

/**
 * Reusable bottom icon dock bar with animated pill highlight and haptic selection.
 */
@Composable
fun <T> StudioExpressiveIconDock(
    items: List<T>,
    selectedItem: T?,
    iconFor: (T) -> ImageVector,
    contentDescriptionFor: (T) -> String,
    testTagFor: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    hapticsEnabled: Boolean = true
) {
    val view = LocalView.current
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        border = if (LocalStudioBorderless.current) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = KimoSpacing.sm, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEach { item ->
                val selected = item == selectedItem
                val bgColor by animateColorAsState(
                    targetValue = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        Color.Transparent
                    },
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "dock_bg_${item.hashCode()}"
                )
                val contentColor = if (selected) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
                Surface(
                    onClick = {
                        KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                        onSelect(item)
                    },
                    shape = CircleShape,
                    color = bgColor,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .defaultMinSize(minWidth = 52.dp, minHeight = 44.dp)
                        .testTag(testTagFor(item))
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Icon(
                            imageVector = iconFor(item),
                            contentDescription = contentDescriptionFor(item),
                            tint = contentColor,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }
    }
}

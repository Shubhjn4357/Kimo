package com.kimo.design.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kimo.core.ai.ModelDownloadProgress
import com.kimo.core.model.LocalModelSpec
import com.kimo.core.model.ModelCategory
import com.kimo.core.model.ModelInstallStatus
import com.kimo.design.tokens.KimoDesign
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoSpacing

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
    val brush = Brush.horizontalGradient(
        colors = listOf(
            MaterialTheme.colorScheme.primary,
            MaterialTheme.colorScheme.secondary
        )
    )
    Surface(
        onClick = {
            KimoHaptics.performPrimaryAction(view, hapticsEnabled)
            onClick()
        },
        enabled = enabled,
        shape = CircleShape,
        color = Color.Transparent,
        modifier = modifier
            .defaultMinSize(minHeight = 52.dp)
            .clip(CircleShape)
            .background(brush = brush, alpha = if (enabled) 1f else 0.38f)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = KimoSpacing.lg, vertical = KimoSpacing.sm),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(KimoSpacing.xs))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onPrimary,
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
    Button(
        onClick = {
            KimoHaptics.performSnapTick(view, hapticsEnabled)
            onClick()
        },
        enabled = enabled,
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.onSurface
        ),
        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp),
        contentPadding = PaddingValues(horizontal = KimoSpacing.md, vertical = KimoSpacing.xs),
        modifier = modifier
            .defaultMinSize(minHeight = KimoSpacing.minTouchTarget)
            .testTag(testTag)
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Clean, borderless Material 3 Expressive pill action button that never wraps labels.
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
    val bgColor by animateColorAsState(
        targetValue = when {
            !enabled -> Color.Transparent
            selected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
            else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "borderless_bg"
    )
    val contentColor = tint ?: if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    Surface(
        onClick = {
            KimoHaptics.performSnapTick(view, hapticsEnabled)
            onClick()
        },
        enabled = enabled,
        shape = CircleShape,
        color = bgColor,
        modifier = modifier
            .defaultMinSize(minHeight = KimoSpacing.minTouchTarget)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = if (enabled) contentColor else contentColor.copy(alpha = 0.4f),
                    modifier = Modifier.size(17.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                color = if (enabled) contentColor else contentColor.copy(alpha = 0.4f),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Material 3 Expressive connected button group with animated pill/rounded-rect morphing,
 * scrollable horizontal overflow so chips never wrap, and integrated haptic tick.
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
    val rowModifier = if (scrollable) {
        modifier.horizontalScroll(rememberScrollState())
    } else {
        modifier
    }
    Row(
        modifier = rowModifier,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEachIndexed { index, item ->
            val selected = item == selectedItem
            val cornerRadius by animateDpAsState(
                targetValue = if (selected) 24.dp else 10.dp,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "expr_corner_$index"
            )
            val containerColor by animateColorAsState(
                targetValue = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
                },
                label = "expr_bg_$index"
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
                shape = RoundedCornerShape(cornerRadius),
                color = containerColor,
                modifier = Modifier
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
    containerColor: Color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f),
    tint: Color = MaterialTheme.colorScheme.onSurface,
    hapticsEnabled: Boolean = true,
    testTag: String = "studio_icon_button"
) {
    val view = LocalView.current
    Surface(
        shape = CircleShape,
        color = if (enabled) containerColor else containerColor.copy(alpha = 0.35f),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(44.dp)
            .testTag(testTag)
    ) {
        IconButton(
            enabled = enabled,
            onClick = {
                KimoHaptics.performSnapTick(view, hapticsEnabled)
                onClick()
            }
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (enabled) tint else tint.copy(alpha = 0.38f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
fun StudioSelectableChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    hapticsEnabled: Boolean = true,
    testTag: String = "studio_chip"
) {
    val view = LocalView.current
    val bgColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        },
        label = "chip_bg"
    )
    Surface(
        onClick = {
            KimoHaptics.performSnapTick(view, hapticsEnabled)
            onClick()
        },
        shape = CircleShape,
        color = bgColor,
        modifier = modifier
            .defaultMinSize(minHeight = KimoSpacing.minTouchTarget)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = KimoSpacing.md, vertical = KimoSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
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
    val cardModifier = if (onClick != null) {
        modifier
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onClick)
    } else {
        modifier
    }
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.24f)),
        modifier = cardModifier
    ) {
        Column(
            modifier = Modifier.padding(KimoSpacing.md),
            content = content
        )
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
                imageVector = Icons.Default.ExpandMore,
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudioBottomDrawer(
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = KimoSpacing.md),
            content = content
        )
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
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically { -it } + fadeIn(),
        exit = slideOutVertically { -it } + fadeOut(),
        modifier = modifier
    ) {
        val accent = when (type) {
            StudioNotificationType.SUCCESS -> KimoDesign.colors.success
            StudioNotificationType.WARNING -> KimoDesign.colors.warning
            StudioNotificationType.INFO -> MaterialTheme.colorScheme.primary
        }
        val icon = when (type) {
            StudioNotificationType.SUCCESS -> Icons.Default.CheckCircle
            StudioNotificationType.WARNING -> Icons.Default.WarningAmber
            StudioNotificationType.INFO -> Icons.Default.Info
        }
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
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
                    TextButton(onClick = onAction) {
                        Text(
                            text = actionLabel,
                            maxLines = 1,
                            softWrap = false,
                            color = accent
                        )
                    }
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Dismiss notification",
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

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
    Switch(
        checked = checked,
        enabled = enabled,
        onCheckedChange = {
            KimoHaptics.performSegmentSelect(view, hapticsEnabled)
            onCheckedChange(it)
        },
        colors = SwitchDefaults.colors(
            checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
            checkedTrackColor = MaterialTheme.colorScheme.primary,
            uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
            uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant
        ),
        modifier = modifier.testTag(testTag)
    )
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

@Composable
fun StudioSlider(
    label: String,
    valueText: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    onValueChangeFinished: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    testTag: String = "studio_slider"
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                softWrap = false
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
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
    StudioSurfaceCard(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = spec.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${spec.provider} • ${spec.licenseName}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            val sizeLabel = if (spec.approxSizeMb > 0.0) "${spec.approxSizeMb} MB" else "Built-in"
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Text(
                    text = sizeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(KimoSpacing.xs))
        Text(
            text = spec.description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (downloadProgress != null && (status == ModelInstallStatus.DOWNLOADING || status == ModelInstallStatus.VERIFYING)) {
            Spacer(modifier = Modifier.height(KimoSpacing.sm))
            LinearProgressIndicator(
                progress = { downloadProgress.progressFraction.coerceIn(0f, 1f) },
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape)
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
                color = MaterialTheme.colorScheme.error
            )
        } else if (status == ModelInstallStatus.INSTALLED && !verifiedSha256.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(KimoSpacing.xs))
            Text(
                text = "SHA-256 verified: ${verifiedSha256.take(14)}…",
                style = MaterialTheme.typography.labelSmall,
                color = KimoDesign.colors.success
            )
        }

        Spacer(modifier = Modifier.height(KimoSpacing.sm))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val statusColor = when (status) {
                ModelInstallStatus.INSTALLED -> KimoDesign.colors.success
                ModelInstallStatus.FAILED -> MaterialTheme.colorScheme.error
                ModelInstallStatus.DOWNLOADING, ModelInstallStatus.VERIFYING -> MaterialTheme.colorScheme.primary
                ModelInstallStatus.NOT_DOWNLOADED -> MaterialTheme.colorScheme.onSurfaceVariant
            }
            val statusLabel = when (status) {
                ModelInstallStatus.INSTALLED -> "Ready Offline"
                ModelInstallStatus.NOT_DOWNLOADED -> "Not Downloaded"
                ModelInstallStatus.DOWNLOADING -> "Downloading…"
                ModelInstallStatus.VERIFYING -> "Verifying SHA-256…"
                ModelInstallStatus.FAILED -> "Retry Needed"
            }
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(statusColor.copy(alpha = 0.14f))
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = statusColor,
                    maxLines = 1,
                    softWrap = false
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                when {
                    (status == ModelInstallStatus.DOWNLOADING || status == ModelInstallStatus.VERIFYING) && onCancelClick != null -> {
                        StudioBorderlessButton(
                            text = "Cancel",
                            leadingIcon = Icons.Default.Cancel,
                            tint = KimoDesign.colors.warning,
                            onClick = onCancelClick,
                            hapticsEnabled = hapticsEnabled,
                            testTag = "model_card_cancel_${spec.id}"
                        )
                    }
                    status == ModelInstallStatus.INSTALLED && !isBuiltIn -> {
                        if (onVerifyClick != null) {
                            StudioBorderlessButton(
                                text = "Verify",
                                leadingIcon = Icons.Default.VerifiedUser,
                                onClick = onVerifyClick,
                                hapticsEnabled = hapticsEnabled,
                                testTag = "model_card_verify_${spec.id}"
                            )
                        }
                        if (onDeleteClick != null) {
                            StudioBorderlessButton(
                                text = "Delete",
                                leadingIcon = Icons.Default.DeleteOutline,
                                tint = MaterialTheme.colorScheme.error,
                                onClick = onDeleteClick,
                                hapticsEnabled = hapticsEnabled,
                                testTag = "model_card_delete_${spec.id}"
                            )
                        }
                    }
                    !isBuiltIn && onDownloadClick != null -> {
                        StudioBorderlessButton(
                            text = if (status == ModelInstallStatus.FAILED) "Retry" else "Download",
                            leadingIcon = Icons.Default.Download,
                            selected = true,
                            onClick = onDownloadClick,
                            hapticsEnabled = hapticsEnabled,
                            testTag = "model_card_download_${spec.id}"
                        )
                    }
                }
                StudioBorderlessButton(
                    text = "Details",
                    onClick = onActionClick,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "model_card_action_${spec.id}"
                )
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
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.26f)),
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
                                imageVector = Icons.Default.CheckCircle,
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
    Box(modifier = modifier) {
        Surface(
            onClick = {
                KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                onExpandedChange(true)
            },
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier
                .defaultMinSize(minHeight = 44.dp)
                .testTag(testTag)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = labelFor(selectedItem),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = contentDescription,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
        androidx.compose.material3.DropdownMenu(
            expanded = expanded,
            onDismissRequest = { onExpandedChange(false) }
        ) {
            items.forEach { item ->
                androidx.compose.material3.DropdownMenuItem(
                    text = {
                        Text(
                            text = labelFor(item),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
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
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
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

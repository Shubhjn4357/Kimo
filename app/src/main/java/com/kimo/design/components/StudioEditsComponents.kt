package com.kimo.design.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoSpacing

/**
 * Reusable Edits-style sheet primitives shared across Music Library, Sound FX Library,
 * Stickers/Assets Library, Project Media Library, Transitions, Text Presets, and Adjust panels.
 * Built directly on top of Material 3 tokens, `StudioSlider`, and `kimoPressScale`.
 */
@Composable
fun EditsSheetHeader(
    title: String? = null,
    subtitle: String? = null,
    leadingActionLabel: String? = null,
    leadingActionIcon: ImageVector? = null,
    onLeadingAction: (() -> Unit)? = null,
    trailingContent: (@Composable RowScope.() -> Unit)? = null,
    confirmIcon: ImageVector = AppIcons.Check,
    confirmContentDescription: String = "Done",
    onConfirmOrDismiss: () -> Unit,
    hapticsEnabled: Boolean = true,
    modifier: Modifier = Modifier,
    confirmTestTag: String = "edits_sheet_confirm"
) {
    val view = LocalView.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leadingActionLabel != null && onLeadingAction != null) {
            val interactionSource = remember { MutableInteractionSource() }
            Row(
                modifier = Modifier
                    .kimoPressScale(interactionSource, pressedScale = 0.96f)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(interactionSource = interactionSource, indication = null) {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onLeadingAction()
                    }
                    .defaultMinSize(minHeight = 48.dp)
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (leadingActionIcon != null) {
                    Icon(
                        imageVector = leadingActionIcon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Text(
                    text = leadingActionLabel,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        } else if (!title.isNullOrBlank()) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        } else {
            Spacer(modifier = Modifier.width(8.dp))
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (trailingContent != null) {
                trailingContent()
            }
            IconButton(
                onClick = {
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    onConfirmOrDismiss()
                },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag(confirmTestTag)
            ) {
                Icon(
                    imageVector = confirmIcon,
                    contentDescription = confirmContentDescription,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

/**
 * Borderless matte search pill used across Music, Sound FX, Stickers, and Media libraries.
 */
@Composable
fun EditsSearchPill(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    onSearchAction: (() -> Unit)? = null,
    testTag: String = "edits_search_pill"
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = AppIcons.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                if (value.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.onSurface),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSearchAction?.invoke() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(testTag)
                )
            }
            if (value.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clickable { onValueChange("") },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = AppIcons.Close,
                            contentDescription = "Clear search",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Clean scrollable underline tab bar matching the reference Edits style.
 */
@Composable
fun <T> EditsUnderlineTabRow(
    items: List<T>,
    selectedItem: T,
    labelProvider: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    leadingIconProvider: ((T) -> ImageVector?)? = null,
    darkChrome: Boolean = false,
    hapticsEnabled: Boolean = true,
    testTagPrefix: String = "edits_tab"
) {
    val view = LocalView.current
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEachIndexed { index, item ->
                val isSelected = item == selectedItem
                val textColor by animateColorAsState(
                    targetValue = if (isSelected) {
                        if (darkChrome) Color.White else MaterialTheme.colorScheme.onSurface
                    } else {
                        if (darkChrome) Color.White.copy(alpha = 0.56f) else MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    label = "edits_tab_color"
                )
                val indicatorColor by animateColorAsState(
                    targetValue = if (isSelected) {
                        if (darkChrome) Color.White else MaterialTheme.colorScheme.onSurface
                    } else {
                        Color.Transparent
                    },
                    label = "edits_tab_indicator"
                )
                val icon = leadingIconProvider?.invoke(item)
                val label = labelProvider(item)
                Column(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .defaultMinSize(minHeight = 44.dp)
                        .clickable {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onSelect(item)
                        }
                        .padding(top = 6.dp)
                        .testTag("${testTagPrefix}_$index"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(bottom = 10.dp)
                    ) {
                        if (icon != null) {
                            Icon(
                                imageVector = icon,
                                contentDescription = label,
                                tint = textColor,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        if (label.isNotEmpty()) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                color = textColor,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .width(if (label.isNotEmpty()) (label.length * 7).coerceIn(26, 74).dp else 24.dp)
                            .height(2.dp)
                            .clip(CircleShape)
                            .background(indicatorColor)
                    )
                }
            }
        }
        HorizontalDivider(
            thickness = 0.75.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
        )
    }
}

/**
 * Clean audio preview list row shared by both Music Library and Sound FX Library.
 */
@Composable
fun EditsMediaPreviewRow(
    title: String,
    subtitle: String,
    durationLabel: String,
    badgeColor: Color,
    badgeIcon: ImageVector,
    isPlaying: Boolean,
    isSaved: Boolean,
    isLoading: Boolean = false,
    onTogglePreview: () -> Unit,
    onToggleSave: () -> Unit,
    onAdd: () -> Unit,
    hapticsEnabled: Boolean = true,
    modifier: Modifier = Modifier,
    rowTestTag: String = "edits_media_row",
    addTestTag: String = "edits_media_row_add",
    leadingFrameless: Boolean = false,
    showTrendingArrow: Boolean = false,
    leadingArtwork: (@Composable androidx.compose.foundation.layout.BoxScope.() -> Unit)? = null
) {
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .kimoPressScale(interactionSource, pressedScale = 0.985f)
            .clip(RoundedCornerShape(14.dp))
            .clickable(interactionSource = interactionSource, indication = null) {
                KimoHaptics.performSnapTick(view, hapticsEnabled)
                onTogglePreview()
            }
            .padding(vertical = 8.dp, horizontal = 2.dp)
            .testTag(rowTestTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 48dp custom unique artwork (frameless for SFX, rounded album cover for Music) or default gradient badge
        Box(
            modifier = if (leadingArtwork != null) {
                Modifier
                    .size(48.dp)
                    .then(
                        if (leadingFrameless) Modifier else Modifier.clip(RoundedCornerShape(11.dp))
                    )
            } else {
                Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(
                                badgeColor.copy(alpha = 0.92f),
                                badgeColor.copy(alpha = 0.52f)
                            )
                        )
                    )
            },
            contentAlignment = Alignment.Center
        ) {
            if (leadingArtwork != null) {
                leadingArtwork()
            } else {
                Icon(
                    imageVector = if (isPlaying) EditorIcons.Pause else badgeIcon,
                    contentDescription = if (isPlaying) "Pause preview" else "Preview $title",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
                if (isPlaying) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(3.dp)
                            .background(Color.White.copy(alpha = 0.9f))
                    )
                }
            }
        }

        // Title + subtitle/duration metadata
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (isPlaying) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val metaText = if (showTrendingArrow) {
                "↗ $subtitle  •  $durationLabel"
            } else {
                "$subtitle  •  $durationLabel"
            }
            Text(
                text = metaText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Bookmark / Save icon
        IconButton(
            onClick = {
                KimoHaptics.performSnapTick(view, hapticsEnabled)
                onToggleSave()
            },
            modifier = Modifier.minimumInteractiveComponentSize()
        ) {
            Icon(
                imageVector = if (isSaved) AppIcons.HeartFilled else AppIcons.Heart,
                contentDescription = if (isSaved) "Remove from saved" else "Save",
                tint = if (isSaved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }

        // Crisp + Add pill button
        Surface(
            onClick = {
                KimoHaptics.performPrimaryAction(view, hapticsEnabled)
                onAdd()
            },
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .defaultMinSize(minWidth = 48.dp, minHeight = 40.dp)
                .testTag(addTestTag)
        ) {
            Box(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                if (isLoading) {
                    Text(
                        text = "…",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                } else {
                    Icon(
                        imageVector = AppIcons.Add,
                        contentDescription = "Add $title to timeline",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

/**
 * Clean dark preview tile card reused across Text Presets, Transitions, Stickers, and Aspect Ratio cards.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun EditsPreviewTileCard(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    cornerRadius: Dp = 14.dp,
    hapticsEnabled: Boolean = true,
    testTag: String = "edits_preview_tile",
    content: @Composable BoxScope.() -> Unit
) {
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(cornerRadius)
    val bgColor = if (selected) {
        MaterialTheme.colorScheme.surfaceVariant
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.56f)
    }
    val borderColor = MaterialTheme.colorScheme.onSurface
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .kimoPressScale(interactionSource, pressedScale = 0.96f)
            .clip(shape)
            .background(bgColor)
            .then(
                if (selected) {
                    Modifier.border(1.5.dp, borderColor, shape)
                } else {
                    Modifier
                }
            )
            .combinedClickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = {
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    onClick()
                },
                onLongClick = onLongClick?.let { longAction ->
                    {
                        KimoHaptics.performPrimaryAction(view, hapticsEnabled)
                        longAction()
                    }
                }
            )
            .testTag(testTag),
        content = content
    )
}

/**
 * Edits-style Adjust Slider row with label left, dark rounded value pill right, and horizontal tactile StudioSlider.
 */
@Composable
fun EditsSliderRow(
    label: String,
    valueText: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    onReset: (() -> Unit)? = null,
    hapticsEnabled: Boolean = true,
    modifier: Modifier = Modifier,
    testTag: String = "edits_slider"
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f)
            ) {
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )
            }
        }
        StudioSlider(
            label = "",
            valueText = "",
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            onReset = onReset,
            compact = true,
            hapticsEnabled = hapticsEnabled,
            activeColor = MaterialTheme.colorScheme.onSurface,
            inactiveColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
            thumbIdleColor = MaterialTheme.colorScheme.onSurface,
            testTag = testTag
        )
    }
}

/**
 * Full-width matte dark Reset button matching the Edits Adjust sheet footer.
 */
@Composable
fun EditsFullWidthResetButton(
    text: String = "Reset",
    onClick: () -> Unit,
    enabled: Boolean = true,
    hapticsEnabled: Boolean = true,
    modifier: Modifier = Modifier,
    testTag: String = "edits_reset_button"
) {
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        onClick = {
            KimoHaptics.performSnapTick(view, hapticsEnabled)
            onClick()
        },
        enabled = enabled,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (enabled) 0.78f else 0.35f),
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .kimoPressScale(interactionSource, pressedScale = 0.975f, enabled = enabled)
            .testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 12.dp)) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.45f)
            )
        }
    }
}

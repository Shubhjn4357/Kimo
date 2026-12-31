package com.kimo.features.studio

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kimo.core.ui.icons.AppIcons
import com.kimo.design.components.EditsCustomDrawerHeader
import com.kimo.design.components.EditsSheetHeader
import com.kimo.design.components.LocalStudioBorderless
import com.kimo.design.components.StudioBottomDrawer
import com.kimo.design.components.StudioLoadingSpinner
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoPalette
import com.kimo.design.tokens.KimoSpacing
import com.kimo.design.tokens.LocalKimoMotion

internal data class EditsIconTabItem<T>(
    val value: T,
    val contentDescription: String,
    val testTag: String,
    val icon: ImageVector? = null,
    val textGlyph: String? = null,
    val isColorWheel: Boolean = false
)

/**
 * Unified reusable Studio bottom-sheet drawer matching the calm Depth Text UX signature:
 * header (with optional active-tab/count subtitle or sub-page Back button), icon-only pill tab bar,
 * optional search pill, optional horizontal action strip, optional underline sub-tabs,
 * optional status banner, and body content with reduced-motion-safe tab transitions.
 */
@Composable
internal fun <T> KimoToolDrawer(
    title: String,
    tabs: List<EditsIconTabItem<T>>,
    selectedTab: T,
    onSelectTab: (T) -> Unit,
    onDismiss: () -> Unit,
    hapticsEnabled: Boolean,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    headerMetaText: String? = null,
    isSubPage: Boolean = false,
    onBack: (() -> Unit)? = null,
    useCustomSubPageHeader: Boolean = isSubPage || onBack != null,
    backTestTag: String = "edits_subpage_back",
    confirmIcon: ImageVector = AppIcons.Close,
    confirmContentDescription: String = "Close",
    confirmTestTag: String = "edits_drawer_close",
    drawerTestTag: String? = null,
    showTabs: Boolean = tabs.isNotEmpty() && !isSubPage,
    scrollableTabs: Boolean = tabs.size > 6,
    animateTabChanges: Boolean = false,
    scrollableBody: Boolean = false,
    maxHeightDp: Int? = null,
    bottomPadding: Dp = KimoSpacing.md,
    verticalSpacing: Dp = 8.dp,
    headerTrailingContent: (@Composable RowScope.() -> Unit)? = null,
    searchBar: (@Composable () -> Unit)? = null,
    actionStrip: (@Composable () -> Unit)? = null,
    subTabs: (@Composable () -> Unit)? = null,
    statusBanner: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.(activeTab: T) -> Unit
) {
    val reducedMotion = LocalKimoMotion.current.reducedMotion
    StudioBottomDrawer(onDismiss = onDismiss) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .let { if (maxHeightDp != null) it.heightIn(max = maxHeightDp.dp) else it }
                .let { if (scrollableBody) it.verticalScroll(rememberScrollState()) else it }
                .padding(bottom = bottomPadding)
                .let { if (drawerTestTag != null) it.testTag(drawerTestTag) else it },
            verticalArrangement = Arrangement.spacedBy(verticalSpacing)
        ) {
            val resolvedTrailing: (@Composable RowScope.() -> Unit)? = if (headerTrailingContent != null) {
                headerTrailingContent
            } else if (!headerMetaText.isNullOrBlank()) {
                {
                    Text(
                        text = headerMetaText,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(end = 4.dp)
                    )
                }
            } else {
                null
            }

            if (useCustomSubPageHeader) {
                EditsCustomDrawerHeader(
                    title = title,
                    isSubPage = isSubPage,
                    onBack = onBack ?: onDismiss,
                    onClose = onDismiss,
                    trailingContent = resolvedTrailing,
                    hapticsEnabled = hapticsEnabled,
                    backTestTag = backTestTag,
                    closeTestTag = confirmTestTag
                )
            } else {
                EditsSheetHeader(
                    title = title,
                    subtitle = subtitle,
                    trailingContent = resolvedTrailing,
                    confirmIcon = confirmIcon,
                    confirmContentDescription = confirmContentDescription,
                    onConfirmOrDismiss = onDismiss,
                    hapticsEnabled = hapticsEnabled,
                    confirmTestTag = confirmTestTag
                )
            }

            if (showTabs && tabs.isNotEmpty()) {
                EditsIconTabBar(
                    items = tabs,
                    selectedItem = selectedTab,
                    onSelect = onSelectTab,
                    hapticsEnabled = hapticsEnabled,
                    scrollable = scrollableTabs
                )
            }

            searchBar?.invoke()
            actionStrip?.invoke()
            subTabs?.invoke()
            statusBanner?.invoke()

            if (animateTabChanges) {
                AnimatedContent(
                    targetState = selectedTab,
                    transitionSpec = {
                        if (reducedMotion) {
                            EnterTransition.None togetherWith ExitTransition.None
                        } else {
                            fadeIn() togetherWith fadeOut()
                        }
                    },
                    label = "kimo_tool_drawer_tab"
                ) { tab ->
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(verticalSpacing)
                    ) {
                        content(tab)
                    }
                }
            } else {
                content(selectedTab)
            }
        }
    }
}

/**
 * Scrollable horizontal strip for calm secondary actions or filter chips inside Studio drawers.
 */
@Composable
internal fun EditsDrawerActionStrip(
    modifier: Modifier = Modifier,
    horizontalSpacing: Dp = 8.dp,
    content: @Composable RowScope.() -> Unit
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(horizontalSpacing),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

/**
 * Calm monochrome filter/action pill matching Depth Text's active white pill signature.
 * Reserves a full 48.dp interactive touch target.
 */
@Composable
internal fun EditsDrawerChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    hapticsEnabled: Boolean,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    testTag: String? = null
) {
    val view = LocalView.current
    val bgColor = if (selected) Color.White else KimoPalette.StudioSurfaceElevated
    val fgColor = if (selected) KimoPalette.OnAccentDark else Color.White.copy(alpha = 0.85f)
    Surface(
        onClick = {
            KimoHaptics.performSnapTick(view, hapticsEnabled)
            onClick()
        },
        shape = RoundedCornerShape(50),
        color = bgColor,
        border = null,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .let { if (testTag != null) it.testTag(testTag) else it }
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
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
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Shared calm loading, empty, or error state block for Studio drawers.
 */
@Composable
internal fun EditsDrawerEmptyState(
    message: String,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false,
    heightDp: Int = 180,
    actions: (@Composable RowScope.() -> Unit)? = null
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(heightDp.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 16.dp)
        ) {
            if (isLoading) {
                StudioLoadingSpinner(size = 26.dp, strokeWidth = 2.4.dp)
            }
            if (message.isNotBlank()) {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
            if (actions != null) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    content = actions
                )
            }
        }
    }
}

/**
 * Calm, icon-only drawer tab bar inspired by clean dark mobile video editors:
 * active item sits in a crisp white rounded-square pill (`#FFFFFF`), inactive items are subtle white icons.
 * Every tab reserves a full 48.dp interactive touch target.
 */
@Composable
internal fun <T> EditsIconTabBar(
    items: List<EditsIconTabItem<T>>,
    selectedItem: T,
    onSelect: (T) -> Unit,
    hapticsEnabled: Boolean,
    modifier: Modifier = Modifier,
    scrollable: Boolean = items.size > 6
) {
    val view = LocalView.current
    val reducedMotion = LocalKimoMotion.current.reducedMotion
    Row(
        modifier = modifier
            .fillMaxWidth()
            .let { if (scrollable) it.horizontalScroll(rememberScrollState()) else it }
            .padding(vertical = 2.dp),
        horizontalArrangement = if (scrollable) Arrangement.spacedBy(2.dp) else Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEach { item ->
            key(item.value) {
                val isSelected = item.value == selectedItem
                val pillBg by animateColorAsState(
                    targetValue = if (isSelected) Color.White else Color.Transparent,
                    animationSpec = if (reducedMotion) snap() else spring(stiffness = Spring.StiffnessMediumLow),
                    label = "edits_icon_tab_bg"
                )
                val iconTint by animateColorAsState(
                    targetValue = if (isSelected) KimoPalette.OnAccentDark else Color.White.copy(alpha = 0.80f),
                    animationSpec = if (reducedMotion) snap() else spring(stiffness = Spring.StiffnessMediumLow),
                    label = "edits_icon_tab_tint"
                )
                val scale by animateFloatAsState(
                    targetValue = if (isSelected) 1f else 0.94f,
                    animationSpec = if (reducedMotion) snap() else spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
                    label = "edits_icon_tab_scale"
                )

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .let { if (scrollable) it.widthIn(min = 48.dp) else it.weight(1f) }
                        .height(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                            onSelect(item.value)
                        }
                        .semantics {
                            contentDescription = item.contentDescription
                            selected = isSelected
                        }
                        .testTag(item.testTag)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(38.dp)
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                            }
                            .clip(RoundedCornerShape(10.dp))
                            .background(pillBg)
                    ) {
                        when {
                            item.isColorWheel -> {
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
                                            width = if (isSelected) 1.5.dp else 1.dp,
                                            color = if (isSelected) KimoPalette.OnAccentDark.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.25f),
                                            shape = CircleShape
                                        )
                                )
                            }
                            item.textGlyph != null -> {
                                Text(
                                    text = item.textGlyph,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        letterSpacing = (-0.5).sp
                                    ),
                                    color = iconTint,
                                    maxLines = 1
                                )
                            }
                            item.icon != null -> {
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = item.contentDescription,
                                    tint = iconTint,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Calm dark rounded grid card matching the clean reference aesthetic:
 * `#1F2126` surface, `14.dp` rounded corners, crisp `2.dp` white border when selected.
 */
@Composable
internal fun EditsCleanGridCard(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    heightDp: Int = 78,
    testTag: String? = null,
    content: @Composable () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = KimoPalette.StudioSurfaceElevated,
        border = if (selected) {
            BorderStroke(2.dp, Color.White)
        } else if (!LocalStudioBorderless.current) {
            BorderStroke(0.5.dp, Color.White.copy(alpha = 0.06f))
        } else {
            null
        },
        modifier = modifier
            .fillMaxWidth()
            .height(heightDp.dp)
            .let { if (testTag != null) it.testTag(testTag) else it }
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            content()
        }
    }
}

package com.kimo.features.studio

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kimo.core.model.EditorClip
import com.kimo.core.model.SubtitleAnimationStyle
import com.kimo.core.model.SubtitleStyleSpec
import com.kimo.core.model.TextOverlayMotion
import com.kimo.core.model.TextOverlayStyleSpec
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.design.components.EditsPreviewTileCard
import com.kimo.design.components.EditsUnderlineTabRow
import com.kimo.design.components.KIMO_EDITS_SUGGESTED_COLORS
import com.kimo.design.components.KimoColorPaletteRow
import com.kimo.design.components.KimoEditsColorPanel
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.components.StudioExpressiveSwitch
import com.kimo.design.components.StudioPrimaryPillButton
import com.kimo.design.components.StudioSlider
import com.kimo.design.tokens.KimoDesign
import com.kimo.design.tokens.KimoHaptics
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

private enum class TextCustomTab(val label: String) {
    TEXT("Text"),
    STYLES("Styles"),
    FONTS("Fonts"),
    COLOR("Color"),
    MOTION("Motion"),
    EFFECTS("FX")
}

private val TEXT_COLOR_SWATCHES = listOf(
    0xFFFFFFFFL,
    0xFF0B0E14L,
    0xFFFFD54FL,
    0xFF00E5FFL,
    0xFFFF4081L,
    0xFF69F0AEL,
    0xFFFF6E40L,
    0xFFB388FFL,
    0xFF448AFFL,
    0xFFFF5252L
)

private val BG_COLOR_SWATCHES = listOf(
    0xFF0B0E14L,
    0xFFFFFFFFL,
    0xFF1A237EL,
    0xFFB71C1CL,
    0xFF004D40L,
    0xFF4A148CL,
    0xFFE65100L,
    0xFF263238L
)

/**
 * Rich, minimal, interactive Text Overlay Studio panel shown whenever a Text clip is selected.
 * Covers Text content, Bold/Italic/Caps/Align/Size/Tracking, Color/Accent/Active/Background,
 * Outline/Shadow/Pill FX, and Live Motion Animation cards.
 */
@Composable
fun StudioTextStylePanel(
    clip: EditorClip,
    hapticsEnabled: Boolean,
    onUpdateLabel: (String) -> Unit,
    onUpdateStyle: (TextOverlayStyleSpec) -> Unit,
    onAddNewText: () -> Unit,
    modifier: Modifier = Modifier
) {
    val style = clip.textStyle
    var activeTab by rememberSaveable { mutableStateOf(TextCustomTab.STYLES) }
    var textDraft by remember(clip.id, clip.label) { mutableStateOf(clip.label) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("studio_text_style_panel"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val textIconTabs = remember {
            listOf(
                EditsIconTabItem(TextCustomTab.TEXT, "Edit text", "text_custom_tab_0", icon = EditorIcons.Doodle),
                EditsIconTabItem(TextCustomTab.STYLES, "Text styles", "text_custom_tab_1", icon = EditorIcons.Layers),
                EditsIconTabItem(TextCustomTab.FONTS, "Fonts", "text_custom_tab_2", textGlyph = "Aa"),
                EditsIconTabItem(TextCustomTab.COLOR, "Color", "text_custom_tab_3", isColorWheel = true),
                EditsIconTabItem(TextCustomTab.MOTION, "Animation", "text_custom_tab_4", icon = EditorIcons.Motion),
                EditsIconTabItem(TextCustomTab.EFFECTS, "Effects", "text_custom_tab_5", icon = AppIcons.Sparkle)
            )
        }
        EditsIconTabBar(
            items = textIconTabs,
            selectedItem = activeTab,
            onSelect = { activeTab = it },
            hapticsEnabled = hapticsEnabled
        )

        when (activeTab) {
            TextCustomTab.STYLES -> {
                val editorialPresets = remember {
                    listOf(
                        "Editorial" to TextOverlayStyleSpec(
                            fontKey = "playfair_display",
                            fontSizeSp = 28f,
                            bold = true,
                            uppercase = false,
                            textColorHex = 0xFFFFFFFFL,
                            accentColorHex = 0xFFFFFFFFL,
                            activeColorHex = 0xFFFFFFFFL,
                            backgroundAlpha = 0f,
                            outlineEnabled = false,
                            shadowEnabled = true,
                            shadowColorHex = 0xB8000000L,
                            shadowBlurRadius = 10f,
                            letterSpacingSp = 0.4f,
                            motion = TextOverlayMotion.SLIDE_UP
                        ),
                        "Minimal" to TextOverlayStyleSpec(
                            fontKey = "space_grotesk",
                            fontSizeSp = 22f,
                            bold = false,
                            uppercase = true,
                            textColorHex = 0xFFFFFFFFL,
                            accentColorHex = 0xFFFFFFFFL,
                            activeColorHex = 0xFFFFFFFFL,
                            backgroundAlpha = 0f,
                            outlineEnabled = false,
                            shadowEnabled = true,
                            shadowColorHex = 0x99000000L,
                            shadowBlurRadius = 8f,
                            letterSpacingSp = 2.4f,
                            motion = TextOverlayMotion.FADE_GLOW
                        ),
                        "Kinetic" to TextOverlayStyleSpec(
                            fontKey = "bebas_neue",
                            fontSizeSp = 30f,
                            bold = true,
                            uppercase = true,
                            textColorHex = 0xFFFFD54FL,
                            accentColorHex = 0xFF00E5FFL,
                            activeColorHex = 0xFFFFD54FL,
                            backgroundAlpha = 0f,
                            outlineEnabled = true,
                            outlineColorHex = 0xFF0B0E14L,
                            outlineWidthDp = 1.8f,
                            shadowEnabled = true,
                            shadowColorHex = 0xCC000000L,
                            shadowBlurRadius = 12f,
                            letterSpacingSp = 0.8f,
                            motion = TextOverlayMotion.POP_IN
                        ),
                        "Cinema" to TextOverlayStyleSpec(
                            fontKey = "instrument_serif",
                            fontSizeSp = 22f,
                            bold = false,
                            italic = true,
                            uppercase = false,
                            textColorHex = 0xFFF5F3EEL,
                            accentColorHex = 0xFFF5F3EEL,
                            activeColorHex = 0xFFF5F3EEL,
                            backgroundAlpha = 0f,
                            outlineEnabled = false,
                            shadowEnabled = true,
                            shadowColorHex = 0xD9000000L,
                            shadowBlurRadius = 14f,
                            letterSpacingSp = 0.9f,
                            motion = TextOverlayMotion.NONE
                        ),
                        "Neon Glow" to TextOverlayStyleSpec(
                            fontKey = "syne",
                            fontSizeSp = 26f,
                            bold = true,
                            uppercase = false,
                            textColorHex = 0xFF00E5FFL,
                            accentColorHex = 0xFFFF4081L,
                            activeColorHex = 0xFF00E5FFL,
                            backgroundAlpha = 0f,
                            outlineEnabled = false,
                            shadowEnabled = true,
                            shadowColorHex = 0xFF00E5FFL,
                            shadowBlurRadius = 18f,
                            letterSpacingSp = 1.0f,
                            motion = TextOverlayMotion.FADE_GLOW
                        ),
                        "Sunday" to TextOverlayStyleSpec(
                            fontKey = "poppins",
                            fontSizeSp = 24f,
                            bold = true,
                            uppercase = false,
                            textColorHex = 0xFF0B0E14L,
                            accentColorHex = 0xFFFFFFFFL,
                            activeColorHex = 0xFFFFD54FL,
                            backgroundColorHex = 0xFFFFFFFFL,
                            backgroundAlpha = 0.92f,
                            cornerRadiusDp = 14f,
                            outlineEnabled = false,
                            shadowEnabled = false,
                            letterSpacingSp = 0.3f,
                            motion = TextOverlayMotion.BOUNCE
                        ),
                        "Bold Pop" to TextOverlayStyleSpec(
                            fontKey = "anton",
                            fontSizeSp = 30f,
                            bold = true,
                            uppercase = true,
                            textColorHex = 0xFFFFFFFFL,
                            accentColorHex = 0xFFFB7185L,
                            activeColorHex = 0xFFFFD54FL,
                            backgroundColorHex = 0xFFEF4444L,
                            backgroundAlpha = 0.92f,
                            cornerRadiusDp = 10f,
                            outlineEnabled = false,
                            shadowEnabled = true,
                            shadowColorHex = 0x99000000L,
                            shadowBlurRadius = 8f,
                            letterSpacingSp = 0.6f,
                            motion = TextOverlayMotion.POP_IN
                        ),
                        "Highlight" to TextOverlayStyleSpec(
                            fontKey = "oswald",
                            fontSizeSp = 25f,
                            bold = true,
                            uppercase = true,
                            textColorHex = 0xFF0F172AL,
                            accentColorHex = 0xFFFDE047L,
                            activeColorHex = 0xFF0F172AL,
                            backgroundColorHex = 0xFFFDE047L,
                            backgroundAlpha = 0.95f,
                            cornerRadiusDp = 8f,
                            outlineEnabled = false,
                            shadowEnabled = false,
                            letterSpacingSp = 0.8f,
                            motion = TextOverlayMotion.SLIDE_LEFT
                        ),
                        "Street Caps" to TextOverlayStyleSpec(
                            fontKey = "anton",
                            fontSizeSp = 30f,
                            bold = true,
                            uppercase = true,
                            textColorHex = 0xFFF8FAFCL,
                            accentColorHex = 0xFF38BDF8L,
                            activeColorHex = 0xFF38BDF8L,
                            backgroundAlpha = 0f,
                            outlineEnabled = true,
                            outlineColorHex = 0xFF020617L,
                            outlineWidthDp = 2.6f,
                            shadowEnabled = true,
                            shadowColorHex = 0xCC000000L,
                            shadowBlurRadius = 10f,
                            letterSpacingSp = 1.2f,
                            motion = TextOverlayMotion.ZOOM_BURST
                        ),
                        "Retro Serif" to TextOverlayStyleSpec(
                            fontKey = "playfair_display",
                            fontSizeSp = 26f,
                            bold = true,
                            italic = true,
                            uppercase = false,
                            textColorHex = 0xFFFDE68AL,
                            accentColorHex = 0xFFF59E0BL,
                            activeColorHex = 0xFFFFFFFFL,
                            backgroundColorHex = 0xFF1E1B18L,
                            backgroundAlpha = 0.72f,
                            cornerRadiusDp = 12f,
                            outlineEnabled = false,
                            shadowEnabled = true,
                            shadowColorHex = 0xAA000000L,
                            shadowBlurRadius = 8f,
                            letterSpacingSp = 0.4f,
                            motion = TextOverlayMotion.SLIDE_UP
                        ),
                        "Clean Lower" to TextOverlayStyleSpec(
                            fontKey = "space_grotesk",
                            fontSizeSp = 21f,
                            bold = true,
                            uppercase = false,
                            textColorHex = 0xFFFFFFFFL,
                            accentColorHex = 0xFF34D399L,
                            activeColorHex = 0xFF34D399L,
                            backgroundColorHex = 0xFF0F172AL,
                            backgroundAlpha = 0.80f,
                            cornerRadiusDp = 12f,
                            outlineEnabled = false,
                            shadowEnabled = false,
                            letterSpacingSp = 0.2f,
                            motion = TextOverlayMotion.SLIDE_UP
                        ),
                        "Gold Luxe" to TextOverlayStyleSpec(
                            fontKey = "instrument_serif",
                            fontSizeSp = 27f,
                            bold = true,
                            uppercase = true,
                            textColorHex = 0xFFFFD166L,
                            accentColorHex = 0xFFFFFFFFL,
                            activeColorHex = 0xFFFFD166L,
                            backgroundAlpha = 0f,
                            outlineEnabled = true,
                            outlineColorHex = 0xFF451A03L,
                            outlineWidthDp = 1.2f,
                            shadowEnabled = true,
                            shadowColorHex = 0xD9000000L,
                            shadowBlurRadius = 14f,
                            letterSpacingSp = 2.0f,
                            motion = TextOverlayMotion.TRACKING_EXPAND
                        )
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${editorialPresets.size} Text Styles",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    StudioBorderlessButton(
                        text = "+ New Text",
                        leadingIcon = EditorIcons.Text,
                        onClick = onAddNewText,
                        hapticsEnabled = hapticsEnabled,
                        testTag = "floating_text_add_new_styles"
                    )
                }

                val styleContext = androidx.compose.ui.platform.LocalContext.current
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(vertical = 4.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(292.dp)
                        .testTag("text_styles_vertical_grid")
                ) {
                    items(editorialPresets, key = { it.first }) { (presetLabel, presetSpec) ->
                        val isMatch = style.textColorHex == presetSpec.textColorHex &&
                            style.uppercase == presetSpec.uppercase &&
                            style.italic == presetSpec.italic &&
                            (style.backgroundAlpha > 0.2f) == (presetSpec.backgroundAlpha > 0.2f) &&
                            style.motion == presetSpec.motion
                        val previewDisplay = if (presetSpec.uppercase) presetLabel.uppercase() else presetLabel
                        val tileFontFamily = remember(presetSpec.fontKey) {
                            com.kimo.core.fonts.FontCatalogRepository.resolveComposeFontFamily(
                                styleContext,
                                presetSpec.fontKey
                            )
                        }
                        EditsCleanGridCard(
                            selected = isMatch,
                            heightDp = 76,
                            onClick = { onUpdateStyle(presetSpec.copy(alignment = style.alignment)) },
                            testTag = "text_preset_${presetLabel.lowercase().replace(' ', '_')}"
                        ) {
                            Box(
                                modifier = Modifier.then(
                                    if (presetSpec.backgroundAlpha > 0.1f) {
                                        Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(
                                                Color(presetSpec.backgroundColorHex).copy(
                                                    alpha = presetSpec.backgroundAlpha
                                                )
                                            )
                                            .padding(horizontal = 10.dp, vertical = 4.dp)
                                    } else {
                                        Modifier.padding(horizontal = 6.dp)
                                    }
                                ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = previewDisplay,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = tileFontFamily,
                                        fontSize = 17.sp,
                                        fontWeight = if (presetSpec.bold) FontWeight.Bold else FontWeight.Medium,
                                        fontStyle = if (presetSpec.italic) FontStyle.Italic else FontStyle.Normal,
                                        letterSpacing = (presetSpec.letterSpacingSp * 0.6f).sp,
                                        shadow = if (presetSpec.shadowEnabled) {
                                            Shadow(
                                                color = Color(presetSpec.shadowColorHex),
                                                offset = Offset(0f, 1.5f),
                                                blurRadius = presetSpec.shadowBlurRadius.coerceAtMost(14f)
                                            )
                                        } else null
                                    ),
                                    color = Color(presetSpec.textColorHex),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            TextCustomTab.FONTS -> {
                val fontContext = androidx.compose.ui.platform.LocalContext.current
                val fontCategories = remember {
                    listOf(
                        com.kimo.core.fonts.FontCatalogCategory.ALL,
                        com.kimo.core.fonts.FontCatalogCategory.SANS,
                        com.kimo.core.fonts.FontCatalogCategory.SERIF,
                        com.kimo.core.fonts.FontCatalogCategory.DISPLAY,
                        com.kimo.core.fonts.FontCatalogCategory.HANDWRITING,
                        com.kimo.core.fonts.FontCatalogCategory.MONOSPACE
                    )
                }
                var selectedFontCat by rememberSaveable {
                    mutableStateOf(com.kimo.core.fonts.FontCatalogCategory.ALL)
                }
                val visibleFonts = remember(selectedFontCat) {
                    com.kimo.core.fonts.FontCatalogRepository.builtInEntries.filter { entry ->
                        selectedFontCat == com.kimo.core.fonts.FontCatalogCategory.ALL || entry.category == selectedFontCat
                    }
                }

                EditsUnderlineTabRow(
                    items = fontCategories,
                    selectedItem = selectedFontCat,
                    labelProvider = { it.label },
                    onSelect = { selectedFontCat = it },
                    darkChrome = true,
                    hapticsEnabled = hapticsEnabled,
                    testTagPrefix = "text_font_cat"
                )

                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(vertical = 4.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(276.dp)
                        .testTag("text_fonts_vertical_grid")
                ) {
                    items(visibleFonts, key = { it.key }) { entry ->
                        val isSelected = style.fontKey == entry.key
                        val entryFont = remember(entry.key) {
                            com.kimo.core.fonts.FontCatalogRepository.resolveComposeFontFamily(
                                fontContext,
                                entry.key
                            )
                        }
                        EditsCleanGridCard(
                            selected = isSelected,
                            heightDp = 76,
                            onClick = { onUpdateStyle(style.copy(fontKey = entry.key)) },
                            testTag = "text_font_tile_${entry.key}"
                        ) {
                            Text(
                                text = entry.displayName,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = entryFont,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                color = Color.White,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    }
                }
            }

            TextCustomTab.TEXT -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = textDraft,
                        onValueChange = {
                            textDraft = it
                            if (it.isNotBlank()) onUpdateLabel(it)
                        },
                        label = { Text("Text") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("floating_text_edit_input")
                    )
                    StudioBorderlessButton(
                        text = "+ New",
                        leadingIcon = EditorIcons.Text,
                        onClick = onAddNewText,
                        hapticsEnabled = hapticsEnabled,
                        testTag = "floating_text_add_new"
                    )
                }

                FontSelectorButtonRow(
                    selectedFontKey = style.fontKey,
                    hapticsEnabled = hapticsEnabled,
                    label = "Typeface",
                    sampleText = textDraft.ifBlank { "Creator" },
                    onSelectFontKey = { nextKey -> onUpdateStyle(style.copy(fontKey = nextKey)) },
                    testTagPrefix = "text_font_selector"
                )

                // Quick format toggles: Bold, Italic, CAPS, Align
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StudioBorderlessButton(
                        text = "Bold",
                        selected = style.bold,
                        onClick = { onUpdateStyle(style.copy(bold = !style.bold)) },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "text_style_bold"
                    )
                    StudioBorderlessButton(
                        text = "Italic",
                        selected = style.italic,
                        onClick = { onUpdateStyle(style.copy(italic = !style.italic)) },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "text_style_italic"
                    )
                    StudioBorderlessButton(
                        text = "CAPS",
                        selected = style.uppercase,
                        onClick = { onUpdateStyle(style.copy(uppercase = !style.uppercase)) },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "text_style_caps"
                    )
                    listOf("left" to "Left", "center" to "Center", "right" to "Right").forEach { (key, label) ->
                        StudioBorderlessButton(
                            text = label,
                            selected = style.alignment == key,
                            onClick = { onUpdateStyle(style.copy(alignment = key)) },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "text_align_$key"
                        )
                    }
                }

                CompactSliderRow(
                    label = "Size",
                    valueText = "${style.fontSizeSp.roundToInt()}sp",
                    value = style.fontSizeSp,
                    range = 12f..56f,
                    onChange = { onUpdateStyle(style.copy(fontSizeSp = it)) },
                    testTag = "text_size_slider"
                )
                CompactSliderRow(
                    label = "Spacing",
                    valueText = String.format("%.1f", style.letterSpacingSp),
                    value = style.letterSpacingSp,
                    range = -1f..8f,
                    onChange = { onUpdateStyle(style.copy(letterSpacingSp = it)) },
                    testTag = "text_spacing_slider"
                )
            }

            TextCustomTab.COLOR -> {
                var colorTargetIdx by rememberSaveable { mutableStateOf(0) }
                val activeHex = when (colorTargetIdx) {
                    0 -> style.textColorHex
                    1 -> style.accentColorHex
                    2 -> style.activeColorHex
                    else -> style.backgroundColorHex
                }
                KimoEditsColorPanel(
                    selectedHex = activeHex,
                    onSelectHex = { hex ->
                        when (colorTargetIdx) {
                            0 -> onUpdateStyle(style.copy(textColorHex = hex))
                            1 -> onUpdateStyle(style.copy(accentColorHex = hex))
                            2 -> onUpdateStyle(style.copy(activeColorHex = hex))
                            else -> onUpdateStyle(
                                style.copy(
                                    backgroundColorHex = hex,
                                    backgroundAlpha = if (style.backgroundAlpha < 0.08f) 0.72f else style.backgroundAlpha
                                )
                            )
                        }
                    },
                    targets = listOf("Text", "Accent", "Active", "Backdrop"),
                    selectedTargetIndex = colorTargetIdx,
                    onSelectTarget = { colorTargetIdx = it },
                    suggestedSwatches = KIMO_EDITS_SUGGESTED_COLORS,
                    darkChrome = true,
                    hapticsEnabled = hapticsEnabled,
                    pickerTitle = when (colorTargetIdx) {
                        0 -> "Text Color"
                        1 -> "Accent Color"
                        2 -> "Active Word Color"
                        else -> "Backdrop Color"
                    },
                    testTagPrefix = "text_color"
                )
                CompactSliderRow(
                    label = "Backdrop",
                    valueText = "${(style.backgroundAlpha * 100f).roundToInt()}%",
                    value = style.backgroundAlpha,
                    range = 0f..1f,
                    onChange = { onUpdateStyle(style.copy(backgroundAlpha = it)) },
                    testTag = "text_bg_alpha_slider"
                )
            }

            TextCustomTab.EFFECTS -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Outline", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    StudioExpressiveSwitch(
                        checked = style.outlineEnabled,
                        onCheckedChange = { onUpdateStyle(style.copy(outlineEnabled = it)) },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "text_outline_switch"
                    )
                }
                if (style.outlineEnabled) {
                    SwatchPickerRow(
                        label = "Stroke",
                        swatches = TEXT_COLOR_SWATCHES,
                        selectedHex = style.outlineColorHex,
                        hapticsEnabled = hapticsEnabled,
                        onSelect = { onUpdateStyle(style.copy(outlineColorHex = it)) },
                        testTagPrefix = "text_outline_color"
                    )
                    CompactSliderRow(
                        label = "Width",
                        valueText = String.format("%.1fdp", style.outlineWidthDp),
                        value = style.outlineWidthDp,
                        range = 0.5f..5f,
                        onChange = { onUpdateStyle(style.copy(outlineWidthDp = it)) },
                        testTag = "text_outline_width_slider"
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Shadow", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    StudioExpressiveSwitch(
                        checked = style.shadowEnabled,
                        onCheckedChange = { onUpdateStyle(style.copy(shadowEnabled = it)) },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "text_shadow_switch"
                    )
                }
                if (style.shadowEnabled) {
                    SwatchPickerRow(
                        label = "Shadow",
                        swatches = TEXT_COLOR_SWATCHES,
                        selectedHex = style.shadowColorHex or 0xFF000000L,
                        hapticsEnabled = hapticsEnabled,
                        onSelect = { onUpdateStyle(style.copy(shadowColorHex = it)) },
                        testTagPrefix = "text_shadow_color"
                    )
                    CompactSliderRow(
                        label = "Blur",
                        valueText = "${style.shadowBlurRadius.roundToInt()}px",
                        value = style.shadowBlurRadius,
                        range = 1f..24f,
                        onChange = { onUpdateStyle(style.copy(shadowBlurRadius = it)) },
                        testTag = "text_shadow_blur_slider"
                    )
                }

                CompactSliderRow(
                    label = "Corners",
                    valueText = "${style.cornerRadiusDp.roundToInt()}dp",
                    value = style.cornerRadiusDp,
                    range = 0f..28f,
                    onChange = { onUpdateStyle(style.copy(cornerRadiusDp = it)) },
                    testTag = "text_corner_slider"
                )
            }

            TextCustomTab.MOTION -> {
                val loopDurationMs = (1900f / style.motionSpeed.coerceIn(0.4f, 2.5f)).roundToInt().coerceIn(650, 4200)
                val loop = rememberInfiniteTransition(label = "text_motion_preview")
                val phase by loop.animateFloat(
                    initialValue = 0f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = loopDurationMs, easing = LinearEasing),
                        repeatMode = RepeatMode.Restart
                    ),
                    label = "text_motion_phase"
                )
                val motionFilterLabels = remember { listOf("All", "Intro", "Loop") }
                var selectedMotionFilter by rememberSaveable { mutableStateOf(0) }
                val visibleMotions = remember(selectedMotionFilter) {
                    when (selectedMotionFilter) {
                        1 -> listOf(
                            TextOverlayMotion.POP_IN,
                            TextOverlayMotion.SLIDE_UP,
                            TextOverlayMotion.SLIDE_LEFT,
                            TextOverlayMotion.ZOOM_BURST,
                            TextOverlayMotion.TYPEWRITER,
                            TextOverlayMotion.TRACKING_EXPAND
                        )
                        2 -> listOf(
                            TextOverlayMotion.BOUNCE,
                            TextOverlayMotion.WAVE,
                            TextOverlayMotion.FADE_GLOW
                        )
                        else -> TextOverlayMotion.entries
                    }
                }

                EditsUnderlineTabRow(
                    items = motionFilterLabels,
                    selectedItem = motionFilterLabels[selectedMotionFilter],
                    labelProvider = { it },
                    onSelect = { label -> selectedMotionFilter = motionFilterLabels.indexOf(label).coerceAtLeast(0) },
                    darkChrome = true,
                    hapticsEnabled = hapticsEnabled,
                    testTagPrefix = "text_motion_cat"
                )

                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(vertical = 4.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(236.dp)
                        .testTag("text_motion_vertical_grid")
                ) {
                    items(visibleMotions, key = { it.name }) { motion ->
                        LiveTextMotionTile(
                            motion = motion,
                            sampleText = motion.label,
                            style = style,
                            phase = phase,
                            selected = style.motion == motion,
                            onClick = { onUpdateStyle(style.copy(motion = motion)) }
                        )
                    }
                }

                if (style.motion != TextOverlayMotion.NONE) {
                    CompactSliderRow(
                        label = "Speed",
                        valueText = String.format(java.util.Locale.US, "%.1fx", style.motionSpeed),
                        value = style.motionSpeed,
                        range = 0.4f..2.5f,
                        onChange = { onUpdateStyle(style.copy(motionSpeed = it)) },
                        testTag = "text_motion_speed_slider"
                    )
                }
            }
        }
    }
}

/**
 * Inline Caption Quick-Style Panel shown when a Subtitle/Caption clip is selected, exposing
 * Bold/Caps, Text/Accent/Active/Background colors, Outline, Glow/Shadow, Size, and Motion directly.
 */
@Composable
fun StudioCaptionQuickStylePanel(
    style: SubtitleStyleSpec,
    hapticsEnabled: Boolean,
    onUpdateStyle: (SubtitleStyleSpec) -> Unit,
    onOpenFullCaptionsDrawer: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("studio_caption_quick_style_panel"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StudioBorderlessButton(
                    text = "CAPS",
                    selected = style.uppercase,
                    onClick = { onUpdateStyle(style.copy(uppercase = !style.uppercase)) },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "caption_quick_caps"
                )
                StudioBorderlessButton(
                    text = "Outline",
                    selected = style.strokeEnabled,
                    onClick = { onUpdateStyle(style.copy(strokeEnabled = !style.strokeEnabled)) },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "caption_quick_outline"
                )
                StudioBorderlessButton(
                    text = "Shadow",
                    selected = style.glowEnabled,
                    onClick = { onUpdateStyle(style.copy(glowEnabled = !style.glowEnabled)) },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "caption_quick_shadow"
                )
            }
            StudioPrimaryPillButton(
                text = "All Captions",
                onClick = onOpenFullCaptionsDrawer,
                hapticsEnabled = hapticsEnabled,
                testTag = "caption_open_full_drawer"
            )
        }

        FontSelectorButtonRow(
            selectedFontKey = style.fontKey,
            hapticsEnabled = hapticsEnabled,
            label = "Caption Font",
            sampleText = "Clean cuts",
            onSelectFontKey = { key -> onUpdateStyle(style.copy(fontKey = key)) },
            testTagPrefix = "caption_quick_font"
        )

        // Motion presets
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            SubtitleAnimationStyle.entries.forEach { anim ->
                StudioBorderlessButton(
                    text = anim.label,
                    selected = style.animationStyle == anim,
                    onClick = { onUpdateStyle(style.copy(animationStyle = anim)) },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "caption_anim_${anim.name.lowercase()}"
                )
            }
        }

        var captionTargetIdx by rememberSaveable { mutableStateOf(0) }
        val captionActiveHex = when (captionTargetIdx) {
            0 -> style.textColorHex
            1 -> style.accentColorHex
            else -> style.backgroundColorHex
        }
        KimoEditsColorPanel(
            selectedHex = captionActiveHex,
            onSelectHex = { hex ->
                when (captionTargetIdx) {
                    0 -> onUpdateStyle(style.copy(textColorHex = hex))
                    1 -> onUpdateStyle(style.copy(accentColorHex = hex))
                    else -> onUpdateStyle(
                        style.copy(
                            backgroundColorHex = hex,
                            backgroundAlpha = if (style.backgroundAlpha < 0.1f) 0.72f else style.backgroundAlpha
                        )
                    )
                }
            },
            targets = listOf("Text", "Active", "Backdrop"),
            selectedTargetIndex = captionTargetIdx,
            onSelectTarget = { captionTargetIdx = it },
            darkChrome = true,
            hapticsEnabled = hapticsEnabled,
            pickerTitle = when (captionTargetIdx) {
                0 -> "Caption Text Color"
                1 -> "Active Word Color"
                else -> "Caption Backdrop Color"
            },
            testTagPrefix = "caption_color"
        )

        CompactSliderRow(
            label = "Size",
            valueText = "${style.fontSizeSp.roundToInt()}sp",
            value = style.fontSizeSp,
            range = 10f..36f,
            onChange = { onUpdateStyle(style.copy(fontSizeSp = it)) },
            testTag = "caption_quick_size"
        )
        CompactSliderRow(
            label = "Backdrop",
            valueText = "${(style.backgroundAlpha * 100f).roundToInt()}%",
            value = style.backgroundAlpha,
            range = 0f..1f,
            onChange = { onUpdateStyle(style.copy(backgroundAlpha = it)) },
            testTag = "caption_quick_bg_alpha"
        )
    }
}

@Composable
private fun LiveTextMotionTile(
    motion: TextOverlayMotion,
    sampleText: String,
    style: TextOverlayStyleSpec,
    phase: Float,
    selected: Boolean,
    onClick: () -> Unit
) {
    val p = (phase * 1.45f).coerceIn(0f, 1f)
    val wave = sin(phase * 2.0 * PI).toFloat()
    val amp = style.motionIntensity.coerceIn(0.3f, 1.8f)

    val scale = when (motion) {
        TextOverlayMotion.POP_IN -> if (p < 0.55f) 0.5f + (p / 0.55f) * (0.62f * amp).coerceAtMost(0.75f) else (1.12f * amp.coerceAtMost(1.25f)) - ((p - 0.55f) / 0.45f) * 0.12f
        TextOverlayMotion.BOUNCE -> 1f + 0.14f * amp * abs(wave)
        TextOverlayMotion.ZOOM_BURST -> (1f + 0.42f * amp) - (0.42f * amp) * p
        else -> 1f
    }
    val tx = when (motion) {
        TextOverlayMotion.SLIDE_LEFT -> (1f - p) * (-22f * amp)
        else -> 0f
    }
    val ty = when (motion) {
        TextOverlayMotion.SLIDE_UP -> (1f - p) * (18f * amp)
        TextOverlayMotion.WAVE -> wave * (5f * amp)
        TextOverlayMotion.BOUNCE -> -abs(wave) * (7f * amp)
        else -> 0f
    }
    val extraSpacing = when (motion) {
        TextOverlayMotion.TRACKING_EXPAND -> (1f - p) * (4.5f * amp)
        else -> 0f
    }
    val alpha = when (motion) {
        TextOverlayMotion.FADE_GLOW -> (0.25f + 0.75f * abs(wave)).coerceIn(0.25f, 1f)
        TextOverlayMotion.POP_IN,
        TextOverlayMotion.SLIDE_UP,
        TextOverlayMotion.SLIDE_LEFT,
        TextOverlayMotion.ZOOM_BURST,
        TextOverlayMotion.TRACKING_EXPAND -> (p * 1.8f).coerceIn(0.15f, 1f)
        else -> 1f
    }
    val visibleText = if (motion == TextOverlayMotion.TYPEWRITER) {
        val count = ((sampleText.length) * p).roundToInt().coerceIn(1, sampleText.length.coerceAtLeast(1))
        sampleText.take(count)
    } else {
        sampleText
    }

    EditsCleanGridCard(
        selected = selected,
        heightDp = 76,
        onClick = onClick,
        testTag = "text_motion_${motion.name.lowercase()}"
    ) {
        val tileMotionFont = com.kimo.core.fonts.FontCatalogRepository.resolveComposeFontFamily(
            androidx.compose.ui.platform.LocalContext.current,
            style.fontKey
        )
        Text(
            text = visibleText,
            style = MaterialTheme.typography.titleMedium.copy(
                fontFamily = tileMotionFont,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = extraSpacing.sp,
                shadow = if (motion == TextOverlayMotion.FADE_GLOW) {
                    Shadow(
                        color = Color(style.accentColorHex),
                        offset = Offset(0f, 1f),
                        blurRadius = 12f
                    )
                } else null
            ),
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = tx
                translationY = ty
                this.alpha = alpha
            }
        )
    }
}

@Composable
private fun SwatchPickerRow(
    label: String,
    swatches: List<Long>,
    selectedHex: Long,
    hapticsEnabled: Boolean,
    onSelect: (Long) -> Unit,
    testTagPrefix: String
) {
    KimoColorPaletteRow(
        label = label,
        swatches = swatches,
        selectedHex = selectedHex,
        onSelectHex = onSelect,
        swatchSize = 26.dp,
        hapticsEnabled = hapticsEnabled,
        pickerTitle = "$label Color",
        testTagPrefix = testTagPrefix
    )
}

@Composable
private fun CompactSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    testTag: String
) {
    StudioSlider(
        label = label,
        valueText = valueText,
        value = value.coerceIn(range.start, range.endInclusive),
        onValueChange = onChange,
        valueRange = range,
        compact = true,
        testTag = testTag
    )
}

package com.kimo.features.studio
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.CameraIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.core.ui.icons.MediaIcons

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kimo.core.media.LocalStickerGraphicPack
import com.kimo.core.model.EditorClip
import com.kimo.core.model.ImageMaskShape
import com.kimo.core.model.KenBurnsPreset
import com.kimo.core.timeline.TimelineEngine
import com.kimo.design.components.StudioExpressiveButtonGroup
import com.kimo.design.components.StudioSlider
import com.kimo.design.components.StudioSurfaceCard
import com.kimo.design.tokens.KimoHaptics
import java.util.Locale
import kotlin.math.roundToInt

private val studioSwatchHexes = listOf(
    0xFFFFFFFFL,
    0xFF101318L,
    0xFF6750A4L,
    0xFF00B4D8L,
    0xFFE63946L,
    0xFFFFB703L,
    0xFF2EC4B6L
)

@Composable
fun StudioImageAssetPanel(
    clip: EditorClip,
    hapticsEnabled: Boolean,
    onUpdateDurationUs: (Long) -> Unit,
    onUpdateImageStyle: (
        maskShape: ImageMaskShape,
        borderWidthDp: Float,
        borderColorHex: Long,
        backgroundColorHex: Long?,
        blendTintHex: Long?
    ) -> Unit,
    onApplyKenBurns: (KenBurnsPreset) -> Unit,
    onAddStickerGraphic: (String) -> Unit,
    onOpenAssetsPicker: () -> Unit = {}
) {
    val view = LocalView.current
    val currentSec = (TimelineEngine.clipDurationUs(clip) / 1_000_000f).coerceIn(1f, 20f)
    var durationSecDraft by remember(clip.id, currentSec) { mutableFloatStateOf(currentSec) }
    var borderWidthDraft by remember(clip.id, clip.borderWidthDp) {
        mutableFloatStateOf(clip.borderWidthDp.coerceIn(0f, 12f))
    }

    StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = CameraIcons.Timer,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Text(
                text = String.format(Locale.US, "Image Duration: %.1fs", durationSecDraft),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        StudioSlider(
            label = "",
            valueText = "",
            value = durationSecDraft,
            onValueChange = { durationSecDraft = it },
            onValueChangeFinished = {
                KimoHaptics.performSnapTick(view, hapticsEnabled)
                onUpdateDurationUs((durationSecDraft * 1_000_000f).toLong().coerceIn(500_000L, 20_000_000L))
            },
            valueRange = 1.0f..20.0f,
            compact = true,
            hapticsEnabled = hapticsEnabled,
            testTag = "image_duration_slider"
        )

        Spacer(modifier = Modifier.height(6.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = AppIcons.Sparkle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary
            )
            Text(
                text = "Ken Burns Motion",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        StudioExpressiveButtonGroup(
            items = KenBurnsPreset.entries,
            selectedItem = clip.kenBurnsPreset,
            labelFor = { it.label },
            onSelect = onApplyKenBurns,
            hapticsEnabled = hapticsEnabled,
            testTagPrefix = "image_ken_burns"
        )

        Spacer(modifier = Modifier.height(8.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = EditorIcons.Crop,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "Mask Shape",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        StudioExpressiveButtonGroup(
            items = ImageMaskShape.entries,
            selectedItem = clip.imageMaskShape,
            labelFor = { it.label },
            onSelect = { mask ->
                onUpdateImageStyle(
                    mask,
                    clip.borderWidthDp,
                    clip.borderColorHex,
                    clip.backgroundColorHex,
                    clip.blendTintHex
                )
            },
            hapticsEnabled = hapticsEnabled,
            testTagPrefix = "image_mask_shape"
        )

        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Frame Border (${borderWidthDraft.roundToInt()} dp)",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        StudioSlider(
            label = "",
            valueText = "",
            value = borderWidthDraft,
            onValueChange = { borderWidthDraft = it },
            onValueChangeFinished = {
                onUpdateImageStyle(
                    clip.imageMaskShape,
                    borderWidthDraft,
                    clip.borderColorHex,
                    clip.backgroundColorHex,
                    clip.blendTintHex
                )
            },
            valueRange = 0f..12f,
            compact = true,
            hapticsEnabled = hapticsEnabled,
            testTag = "image_border_width_slider"
        )

        SwatchPickerRow(
            label = "Border Color",
            selectedHex = clip.borderColorHex,
            allowNone = false,
            onSelectHex = { hex ->
                onUpdateImageStyle(
                    clip.imageMaskShape,
                    if (clip.borderWidthDp < 1f) 4f else clip.borderWidthDp,
                    hex ?: 0xFFFFFFFFL,
                    clip.backgroundColorHex,
                    clip.blendTintHex
                )
            }
        )

        SwatchPickerRow(
            label = "Background Fill",
            selectedHex = clip.backgroundColorHex,
            allowNone = true,
            onSelectHex = { hex ->
                onUpdateImageStyle(
                    clip.imageMaskShape,
                    clip.borderWidthDp,
                    clip.borderColorHex,
                    hex,
                    clip.blendTintHex
                )
            }
        )

        SwatchPickerRow(
            label = "Color Tint Blend",
            selectedHex = clip.blendTintHex,
            allowNone = true,
            onSelectHex = { hex ->
                onUpdateImageStyle(
                    clip.imageMaskShape,
                    clip.borderWidthDp,
                    clip.borderColorHex,
                    clip.backgroundColorHex,
                    hex
                )
            }
        )
    }

    Spacer(modifier = Modifier.height(8.dp))

    StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = MediaIcons.Gallery,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.tertiary
                )
                Text(
                    text = "Stickers, Frames & Shapes",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            com.kimo.design.components.StudioBorderlessButton(
                text = "Browse All",
                leadingIcon = MediaIcons.Sticker,
                selected = true,
                onClick = onOpenAssetsPicker,
                hapticsEnabled = hapticsEnabled,
                testTag = "image_open_assets_picker_button"
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LocalStickerGraphicPack.builtInGraphics.forEach { gfx ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .clickable {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onAddStickerGraphic(gfx.id)
                        }
                        .testTag("graphic_pack_${gfx.id}")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(Color(gfx.accentHex))
                        )
                        Column {
                            Text(
                                text = gfx.title,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = gfx.trackType.displayLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SwatchPickerRow(
    label: String,
    selectedHex: Long?,
    allowNone: Boolean,
    onSelectHex: (Long?) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (allowNone) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(
                        width = if (selectedHex == null) 2.dp else 1.dp,
                        color = if (selectedHex == null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .size(28.dp)
                        .minimumInteractiveComponentSize()
                        .clickable { onSelectHex(null) }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "Ø",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
            studioSwatchHexes.forEach { hex ->
                val isSelected = selectedHex == hex
                Surface(
                    shape = CircleShape,
                    color = Color(hex),
                    border = BorderStroke(
                        width = if (isSelected) 2.5.dp else 1.dp,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .size(26.dp)
                        .clickable { onSelectHex(hex) }
                ) {
                    if (isSelected) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = AppIcons.Check,
                                contentDescription = "Selected",
                                tint = if (hex == 0xFFFFFFFFL || hex == 0xFFFFB703L) Color.Black else Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

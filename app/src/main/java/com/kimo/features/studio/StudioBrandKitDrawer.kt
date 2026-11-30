package com.kimo.features.studio

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.kimo.R
import com.kimo.core.model.BrandKitSpec
import com.kimo.core.storage.BrandColorSwatch
import com.kimo.core.storage.BrandKitRepository
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.components.StudioBottomDrawer
import com.kimo.design.components.StudioExpressiveButtonGroup
import com.kimo.design.components.StudioExpressiveSwitch
import com.kimo.design.components.StudioPrimaryPillButton
import com.kimo.design.components.StudioSecondaryButton
import com.kimo.design.components.StudioSlider
import com.kimo.design.tokens.KimoDesign
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoSpacing
import java.io.File

@Composable
fun StudioBrandKitDrawer(
    initialBrandKit: BrandKitSpec,
    hapticsEnabled: Boolean,
    onImportBrandLogo: (Uri, BrandKitSpec, (BrandKitSpec) -> Unit) -> Unit,
    onApplyBrandKit: (BrandKitSpec, saveAsDefault: Boolean, stampBrandCallout: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var brandName by remember(initialBrandKit) { mutableStateOf(initialBrandKit.brandName) }
    var primaryHex by remember(initialBrandKit) { mutableStateOf(initialBrandKit.primaryColorHex) }
    var secondaryHex by remember(initialBrandKit) { mutableStateOf(initialBrandKit.secondaryColorHex) }
    var fontKey by remember(initialBrandKit) { mutableStateOf(initialBrandKit.fontKey) }
    var logoAssetPath by remember(initialBrandKit) { mutableStateOf(initialBrandKit.logoAssetId) }
    var watermarkOpacity by remember(initialBrandKit) { mutableFloatStateOf(initialBrandKit.watermarkOpacity) }
    var saveAsDefault by remember { mutableStateOf(true) }
    var stampBrandCallout by remember { mutableStateOf(false) }

    fun currentDraftKit(): BrandKitSpec = initialBrandKit.copy(
        brandName = brandName.trim().ifBlank { "Kimo Creator" },
        primaryColorHex = primaryHex,
        secondaryColorHex = secondaryHex,
        fontKey = fontKey,
        logoAssetId = logoAssetPath,
        watermarkOpacity = watermarkOpacity.coerceIn(0.1f, 1f)
    )

    val logoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onImportBrandLogo(uri, currentDraftKit()) { updated ->
                logoAssetPath = updated.logoAssetId
            }
        }
    }

    val logoFallbackLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            onImportBrandLogo(uri, currentDraftKit()) { updated ->
                logoAssetPath = updated.logoAssetId
            }
        }
    }

    StudioBottomDrawer(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = KimoSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(KimoSpacing.md)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(KimoSpacing.xs)
                ) {
                    Icon(
                        imageVector = Icons.Default.Palette,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = stringResource(R.string.studio_brand_kit),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close Brand Kit"
                    )
                }
            }

            OutlinedTextField(
                value = brandName,
                onValueChange = { brandName = it },
                label = { Text("Brand / Creator Name") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("brand_kit_name_input")
            )

            // Zero-permission Photo Picker Brand Logo Section
            Text(
                text = "Brand Logo Watermark",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(KimoSpacing.sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val logoFile = logoAssetPath?.let { File(it) }?.takeIf { it.exists() }
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = KimoDesign.colors.mediaStageBackground,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
                    modifier = Modifier.size(60.dp)
                ) {
                    if (logoFile != null) {
                        AsyncImage(
                            model = logoFile,
                            contentDescription = "Brand logo preview",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.clip(MaterialTheme.shapes.medium)
                        )
                    } else {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.AddPhotoAlternate,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                StudioSecondaryButton(
                    text = if (logoFile != null) "Change Logo" else "Pick Logo",
                    leadingIcon = Icons.Default.AddPhotoAlternate,
                    onClick = {
                        runCatching {
                            logoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }.onFailure {
                            runCatching { logoFallbackLauncher.launch("image/*") }
                        }
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "brand_kit_pick_logo"
                )
                if (logoFile != null) {
                    StudioBorderlessButton(
                        text = "Clear",
                        tint = KimoDesign.colors.destructive,
                        onClick = { logoAssetPath = null },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "brand_kit_clear_logo"
                    )
                }
            }

            // Primary Color Swatches
            Text(
                text = "Primary Brand Accent",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            ColorSwatchRow(
                swatches = BrandKitRepository.colorSwatches,
                selectedHex = primaryHex,
                onSelectHex = { primaryHex = it },
                hapticsEnabled = hapticsEnabled,
                testTagPrefix = "brand_primary_color"
            )

            // Secondary Color Swatches
            Text(
                text = "Secondary Accent",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            ColorSwatchRow(
                swatches = BrandKitRepository.colorSwatches,
                selectedHex = secondaryHex,
                onSelectHex = { secondaryHex = it },
                hapticsEnabled = hapticsEnabled,
                testTagPrefix = "brand_secondary_color"
            )

            // Typography Choice
            Text(
                text = "Brand Typography",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            val selectedFontPair = BrandKitRepository.fontOptions.firstOrNull { it.first == fontKey }
                ?: BrandKitRepository.fontOptions.first()
            StudioExpressiveButtonGroup(
                items = BrandKitRepository.fontOptions,
                selectedItem = selectedFontPair,
                labelFor = { it.second },
                onSelect = { fontKey = it.first },
                hapticsEnabled = hapticsEnabled,
                testTagPrefix = "brand_font_option"
            )

            StudioSlider(
                label = "Watermark Opacity",
                valueText = "${(watermarkOpacity * 100).toInt()}%",
                value = watermarkOpacity,
                valueRange = 0.15f..1.0f,
                onValueChange = { watermarkOpacity = it },
                testTag = "brand_watermark_opacity_slider"
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Save as Default Brand Kit",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Auto-apply to new templates and studio edits",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                StudioExpressiveSwitch(
                    checked = saveAsDefault,
                    onCheckedChange = { saveAsDefault = it },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "brand_save_default_switch"
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Stamp Brand Callout on Canvas",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Adds a text overlay at current playhead",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                StudioExpressiveSwitch(
                    checked = stampBrandCallout,
                    onCheckedChange = { stampBrandCallout = it },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "brand_stamp_callout_switch"
                )
            }

            StudioPrimaryPillButton(
                text = stringResource(R.string.studio_brand_apply),
                leadingIcon = Icons.Default.Check,
                onClick = {
                    onApplyBrandKit(currentDraftKit(), saveAsDefault, stampBrandCallout)
                    onDismiss()
                },
                hapticsEnabled = hapticsEnabled,
                modifier = Modifier.fillMaxWidth(),
                testTag = "brand_kit_apply_button"
            )
        }
    }
}

@Composable
private fun ColorSwatchRow(
    swatches: List<BrandColorSwatch>,
    selectedHex: Long,
    onSelectHex: (Long) -> Unit,
    hapticsEnabled: Boolean,
    testTagPrefix: String
) {
    val view = LocalView.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        swatches.forEachIndexed { idx, swatch ->
            val selected = swatch.colorHex == selectedHex
            Surface(
                shape = CircleShape,
                color = Color.Transparent,
                border = if (selected) {
                    BorderStroke(2.5.dp, MaterialTheme.colorScheme.primary)
                } else {
                    BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                },
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable {
                        KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                        onSelectHex(swatch.colorHex)
                    }
                    .padding(4.dp)
                    .testTag("${testTagPrefix}_$idx")
            ) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color(swatch.colorHex)),
                    contentAlignment = Alignment.Center
                ) {
                    if (selected) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = swatch.label,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

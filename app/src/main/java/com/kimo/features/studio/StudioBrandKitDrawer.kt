package com.kimo.features.studio

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import com.kimo.design.components.LocalStudioBorderless
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.kimo.R
import com.kimo.core.fonts.FontCatalogRepository
import com.kimo.core.model.BrandKitSpec
import com.kimo.core.model.BrandWatermarkPosition
import com.kimo.core.storage.BrandKitRepository
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.core.ui.icons.MediaIcons
import com.kimo.design.components.KIMO_EDITS_SUGGESTED_COLORS
import com.kimo.design.components.KimoEditsColorPanel
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.components.StudioBottomDrawer
import com.kimo.design.components.StudioExpressiveButtonGroup
import com.kimo.design.components.StudioExpressiveSwitch
import com.kimo.design.components.StudioPrimaryPillButton
import com.kimo.design.components.StudioSecondaryButton
import com.kimo.design.components.StudioSlider
import com.kimo.design.tokens.KimoDesign
import com.kimo.design.tokens.KimoSpacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun StudioBrandKitDrawer(
    initialBrandKit: BrandKitSpec,
    savedProfiles: List<BrandKitSpec> = listOf(initialBrandKit),
    hapticsEnabled: Boolean,
    onImportBrandLogo: (Uri, BrandKitSpec, (BrandKitSpec) -> Unit) -> Unit,
    onSaveBrandProfile: (BrandKitSpec, createNew: Boolean) -> Unit = { _, _ -> },
    onDeleteBrandProfile: (String) -> Unit = {},
    onApplyBrandKit: (
        BrandKitSpec,
        saveAsDefault: Boolean,
        stampBrandCallout: Boolean,
        syncToProjectTextAndSubs: Boolean
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var activeKitId by remember(initialBrandKit) { mutableStateOf(initialBrandKit.id) }
    var brandName by remember(initialBrandKit) { mutableStateOf(initialBrandKit.brandName) }
    var tagline by remember(initialBrandKit) { mutableStateOf(initialBrandKit.tagline) }
    var primaryHex by remember(initialBrandKit) { mutableLongStateOf(initialBrandKit.primaryColorHex) }
    var secondaryHex by remember(initialBrandKit) { mutableLongStateOf(initialBrandKit.secondaryColorHex) }
    var fontKey by remember(initialBrandKit) { mutableStateOf(initialBrandKit.fontKey) }
    var logoAssetPath by remember(initialBrandKit) { mutableStateOf(initialBrandKit.logoAssetId) }
    var watermarkEnabled by remember(initialBrandKit) { mutableStateOf(initialBrandKit.watermarkEnabled) }
    var watermarkPosition by remember(initialBrandKit) { mutableStateOf(initialBrandKit.watermarkPosition) }
    var watermarkScale by remember(initialBrandKit) { mutableFloatStateOf(initialBrandKit.watermarkScale) }
    var watermarkOpacity by remember(initialBrandKit) { mutableFloatStateOf(initialBrandKit.watermarkOpacity) }
    var saveAsDefault by remember { mutableStateOf(true) }
    var stampBrandCallout by remember { mutableStateOf(false) }
    var syncProjectTextAndSubs by remember { mutableStateOf(true) }
    var paletteFeedback by remember { mutableStateOf<String?>(null) }

    fun loadIntoDraft(spec: BrandKitSpec) {
        activeKitId = spec.id
        brandName = spec.brandName
        tagline = spec.tagline
        primaryHex = spec.primaryColorHex
        secondaryHex = spec.secondaryColorHex
        fontKey = spec.fontKey
        logoAssetPath = spec.logoAssetId
        watermarkEnabled = spec.watermarkEnabled
        watermarkPosition = spec.watermarkPosition
        watermarkScale = spec.watermarkScale
        watermarkOpacity = spec.watermarkOpacity
        paletteFeedback = null
    }

    fun currentDraftKit(): BrandKitSpec = BrandKitSpec(
        id = activeKitId.ifBlank { "default_brand" },
        brandName = brandName.trim().ifBlank { "Kimo Creator" },
        tagline = tagline.trim(),
        primaryColorHex = primaryHex,
        secondaryColorHex = secondaryHex,
        fontKey = fontKey,
        logoAssetId = logoAssetPath,
        watermarkOpacity = watermarkOpacity.coerceIn(0.15f, 1f),
        watermarkPosition = watermarkPosition,
        watermarkScale = watermarkScale.coerceIn(0.6f, 1.8f),
        watermarkEnabled = watermarkEnabled
    )

    fun extractColorsFromLogo(path: String?) {
        if (path.isNullOrBlank()) return
        scope.launch {
            val extracted = withContext(Dispatchers.Default) {
                BrandKitRepository.extractBrandColorsFromImage(path)
            }
            if (extracted != null) {
                primaryHex = extracted.first
                secondaryHex = extracted.second
                paletteFeedback = "Extracted brand colors from logo"
            } else {
                paletteFeedback = "Could not extract dominant colors from this image"
            }
        }
    }

    val logoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onImportBrandLogo(uri, currentDraftKit()) { updated ->
                logoAssetPath = updated.logoAssetId
                watermarkEnabled = true
                extractColorsFromLogo(updated.logoAssetId)
            }
        }
    }

    val logoFallbackLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            onImportBrandLogo(uri, currentDraftKit()) { updated ->
                logoAssetPath = updated.logoAssetId
                watermarkEnabled = true
                extractColorsFromLogo(updated.logoAssetId)
            }
        }
    }

    val resolvedFontFamily = remember(context, fontKey) {
        FontCatalogRepository.resolveComposeFontFamily(context, fontKey)
    }

    StudioBottomDrawer(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = KimoSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(KimoSpacing.md)
        ) {
            // Header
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
                        imageVector = EditorIcons.ColorPalette,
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
                        imageVector = AppIcons.Close,
                        contentDescription = "Close Brand Kit"
                    )
                }
            }

            // Live Brand Preview Stage (real font, real watermark corner/scale/opacity, real palette)
            BrandKitLivePreviewCard(
                brandName = brandName.ifBlank { "Kimo Creator" },
                tagline = tagline.ifBlank { "@kimostudio • 4K Creator" },
                primaryColor = Color(primaryHex),
                secondaryColor = Color(secondaryHex),
                fontFamily = resolvedFontFamily,
                logoAssetPath = logoAssetPath,
                watermarkEnabled = watermarkEnabled,
                watermarkPosition = watermarkPosition,
                watermarkScale = watermarkScale,
                watermarkOpacity = watermarkOpacity
            )

            // Multi-Brand Profile Switcher
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Brand Profiles",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    StudioBorderlessButton(
                        text = "+ Save Profile",
                        onClick = {
                            onSaveBrandProfile(currentDraftKit(), true)
                            paletteFeedback = "Saved \"${brandName.ifBlank { "Kimo Creator" }}\" as a new profile"
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "brand_kit_save_profile_btn"
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .testTag("brand_kit_profiles_row"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val profilesToShow = savedProfiles.ifEmpty { listOf(currentDraftKit()) }
                    profilesToShow.forEach { profile ->
                        val isSelected = profile.id == activeKitId
                        Surface(
                            onClick = { loadIntoDraft(profile) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = if (isSelected) {
                                BorderStroke(1.3.dp, Color(profile.primaryColorHex))
                            } else if (!LocalStudioBorderless.current) {
                                BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                            } else {
                                null
                            },
                            modifier = Modifier.testTag("brand_profile_chip_${profile.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(Color(profile.primaryColorHex))
                                        .border(1.dp, Color(profile.secondaryColorHex), CircleShape)
                                )
                                Text(
                                    text = profile.brandName.ifBlank { "Brand" },
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (profilesToShow.size > 1 && isSelected) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clickable { onDeleteBrandProfile(profile.id) }
                                    ) {
                                        Icon(
                                            imageVector = AppIcons.Close,
                                            contentDescription = "Delete profile",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Brand Name + Optional Tagline / Handle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = brandName,
                    onValueChange = { brandName = it },
                    label = { Text("Brand Name") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("brand_kit_name_input")
                )
                OutlinedTextField(
                    value = tagline,
                    onValueChange = { tagline = it },
                    label = { Text("Handle / Tagline") },
                    placeholder = { Text("@channel") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("brand_kit_tagline_input")
                )
            }

            // Zero-permission Photo Picker Brand Logo + Auto-Extract Palette
            Text(
                text = "Brand Logo Watermark",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            val logoFile = logoAssetPath?.let { File(it) }?.takeIf { it.exists() }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(KimoSpacing.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = KimoDesign.colors.mediaStageBackground,
                    border = if (!LocalStudioBorderless.current) BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)) else null,
                    modifier = Modifier.size(56.dp)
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
                                imageVector = MediaIcons.Gallery,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                StudioSecondaryButton(
                    text = if (logoFile != null) "Change" else "Pick Logo",
                    leadingIcon = MediaIcons.Gallery,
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
                        text = "Extract Colors",
                        leadingIcon = AppIcons.Sparkle,
                        onClick = { extractColorsFromLogo(logoFile.absolutePath) },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "brand_kit_extract_palette_btn"
                    )
                    StudioBorderlessButton(
                        text = "Clear",
                        tint = KimoDesign.colors.destructive,
                        onClick = { logoAssetPath = null },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "brand_kit_clear_logo"
                    )
                }
            }

            paletteFeedback?.let { msg ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            // Full Watermark Visibility, Corner Position, Size & Opacity Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Show Watermark on Video & Export",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Toggle visibility without deleting your logo",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StudioExpressiveSwitch(
                    checked = watermarkEnabled,
                    onCheckedChange = { watermarkEnabled = it },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "brand_watermark_enabled_switch"
                )
            }

            if (watermarkEnabled) {
                StudioExpressiveButtonGroup(
                    items = BrandWatermarkPosition.entries,
                    selectedItem = watermarkPosition,
                    labelFor = { it.label },
                    onSelect = { watermarkPosition = it },
                    hapticsEnabled = hapticsEnabled,
                    testTagPrefix = "brand_watermark_pos"
                )

                StudioSlider(
                    label = "Watermark Size",
                    valueText = "${(watermarkScale * 100).toInt()}%",
                    value = watermarkScale,
                    valueRange = 0.6f..1.8f,
                    onValueChange = { watermarkScale = it },
                    compact = true,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "brand_watermark_scale_slider"
                )

                StudioSlider(
                    label = "Watermark Opacity",
                    valueText = "${(watermarkOpacity * 100).toInt()}%",
                    value = watermarkOpacity,
                    valueRange = 0.15f..1.0f,
                    onValueChange = { watermarkOpacity = it },
                    compact = true,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "brand_watermark_opacity_slider"
                )
            }

            // Unified Brand Colors (Primary | Secondary target pills)
            var brandColorTargetIdx by remember { mutableIntStateOf(0) }
            KimoEditsColorPanel(
                selectedHex = if (brandColorTargetIdx == 0) primaryHex else secondaryHex,
                onSelectHex = { hex ->
                    if (brandColorTargetIdx == 0) primaryHex = hex else secondaryHex = hex
                },
                targets = listOf("Primary", "Secondary"),
                selectedTargetIndex = brandColorTargetIdx,
                onSelectTarget = { brandColorTargetIdx = it },
                suggestedSwatches = (BrandKitRepository.colorSwatches.map { it.colorHex } + KIMO_EDITS_SUGGESTED_COLORS)
                    .distinctBy { it and 0x00FFFFFFL }
                    .take(20),
                darkChrome = false,
                hapticsEnabled = hapticsEnabled,
                pickerTitle = if (brandColorTargetIdx == 0) "Primary Brand Color" else "Secondary Accent Color",
                testTagPrefix = "brand_color"
            )

            // Typography Choice (220+ Font Catalog + Custom TTF/OTF)
            Text(
                text = "Brand Typography",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            FontSelectorButtonRow(
                selectedFontKey = fontKey,
                hapticsEnabled = hapticsEnabled,
                label = "Brand Font",
                sampleText = brandName.ifBlank { "Kimo Creator" },
                onSelectFontKey = { fontKey = it },
                testTagPrefix = "brand_font_option"
            )

            // Sync & Save Switches
            BrandToggleRow(
                title = "Sync Colors & Font to Subtitles & Titles",
                subtitle = "Updates project subtitle style and text overlays in one undoable step",
                checked = syncProjectTextAndSubs,
                onCheckedChange = { syncProjectTextAndSubs = it },
                hapticsEnabled = hapticsEnabled,
                testTag = "brand_sync_project_switch"
            )

            BrandToggleRow(
                title = "Save as Default Brand Kit",
                subtitle = "Auto-apply to new templates, covers, and studio edits",
                checked = saveAsDefault,
                onCheckedChange = { saveAsDefault = it },
                hapticsEnabled = hapticsEnabled,
                testTag = "brand_save_default_switch"
            )

            BrandToggleRow(
                title = "Stamp Brand Callout on Canvas",
                subtitle = "Adds a branded lower-third text overlay at current playhead",
                checked = stampBrandCallout,
                onCheckedChange = { stampBrandCallout = it },
                hapticsEnabled = hapticsEnabled,
                testTag = "brand_stamp_callout_switch"
            )

            StudioPrimaryPillButton(
                text = stringResource(R.string.studio_brand_apply),
                leadingIcon = AppIcons.Check,
                onClick = {
                    onApplyBrandKit(
                        currentDraftKit(),
                        saveAsDefault,
                        stampBrandCallout,
                        syncProjectTextAndSubs
                    )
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
private fun BrandKitLivePreviewCard(
    brandName: String,
    tagline: String,
    primaryColor: Color,
    secondaryColor: Color,
    fontFamily: androidx.compose.ui.text.font.FontFamily,
    logoAssetPath: String?,
    watermarkEnabled: Boolean,
    watermarkPosition: BrandWatermarkPosition,
    watermarkScale: Float,
    watermarkOpacity: Float
) {
    val logoFile = remember(logoAssetPath) {
        logoAssetPath?.let { File(it) }?.takeIf { it.exists() }
    }
    val watermarkAlign = when (watermarkPosition) {
        BrandWatermarkPosition.TOP_LEFT -> Alignment.TopStart
        BrandWatermarkPosition.TOP_RIGHT -> Alignment.TopEnd
        BrandWatermarkPosition.BOTTOM_LEFT -> Alignment.BottomStart
        BrandWatermarkPosition.BOTTOM_RIGHT -> Alignment.BottomEnd
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(136.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF0E1118),
                        primaryColor.copy(alpha = 0.24f),
                        Color(0xFF141923)
                    )
                )
            )
            .border(1.dp, primaryColor.copy(alpha = 0.42f), RoundedCornerShape(18.dp))
            .padding(12.dp)
            .testTag("brand_kit_live_preview_card")
    ) {
        // Live Brand Watermark preview in exact selected corner
        if (watermarkEnabled) {
            val previewLogoDp = (28f * watermarkScale.coerceIn(0.6f, 1.8f)).dp
            Box(
                modifier = Modifier
                    .align(watermarkAlign)
                    .size(previewLogoDp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(primaryColor.copy(alpha = 0.22f))
                    .border(0.8.dp, primaryColor.copy(alpha = 0.65f), RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (logoFile != null) {
                    AsyncImage(
                        model = logoFile,
                        contentDescription = "Watermark preview",
                        contentScale = ContentScale.Crop,
                        alpha = watermarkOpacity.coerceIn(0.15f, 1f),
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Text(
                        text = brandName.take(2).uppercase(),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = fontFamily,
                            fontWeight = FontWeight.Black
                        ),
                        color = primaryColor.copy(alpha = watermarkOpacity.coerceIn(0.25f, 1f))
                    )
                }
            }
        }

        // Branded Lower-Third & Subtitle Sample centered in the stage
        Column(
            modifier = Modifier.align(Alignment.CenterStart),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(28.dp)
                        .clip(CircleShape)
                        .background(primaryColor)
                )
                Column {
                    Text(
                        text = brandName,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = fontFamily,
                            fontWeight = FontWeight.ExtraBold
                        ),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = tagline,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = fontFamily,
                            letterSpacing = 0.4.sp
                        ),
                        color = secondaryColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xB3090C12))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "LIVE",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = fontFamily,
                        fontWeight = FontWeight.Black
                    ),
                    color = primaryColor
                )
                Text(
                    text = "BRAND SUBTITLE PREVIEW",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = fontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = Color.White
                )
            }
        }
    }
}

@Composable
private fun BrandToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    hapticsEnabled: Boolean,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        StudioExpressiveSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            hapticsEnabled = hapticsEnabled,
            testTag = testTag
        )
    }
}

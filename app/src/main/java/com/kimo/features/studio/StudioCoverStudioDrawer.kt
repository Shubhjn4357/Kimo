package com.kimo.features.studio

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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.kimo.core.fonts.FontCatalogRepository
import com.kimo.core.model.AspectRatioPreset
import com.kimo.core.model.BrandKitSpec
import com.kimo.core.model.BrandWatermarkPosition
import com.kimo.core.thumbnail.ResolvedCoverAspect
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.core.ui.icons.MediaIcons
import com.kimo.design.components.EditsSheetHeader
import com.kimo.design.components.EditsUnderlineTabRow
import com.kimo.design.components.KimoColorPaletteRow
import com.kimo.design.components.LocalStudioBorderless
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.components.StudioBottomDrawer
import com.kimo.design.components.StudioExpressiveSwitch
import com.kimo.design.components.StudioPrimaryPillButton
import com.kimo.design.components.StudioSlider
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoSpacing
import java.io.File
import java.util.Locale

private enum class CoverStudioTab(val label: String) {
    FRAME("Frame"),
    TITLE("Title"),
    GRID("Grid & Export")
}

private data class CoverTitleStyleOption(
    val id: String,
    val label: String
)

private val COVER_TITLE_STYLES = listOf(
    CoverTitleStyleOption("minimal", "Minimal"),
    CoverTitleStyleOption("editorial", "Editorial"),
    CoverTitleStyleOption("pill", "Pill Tag"),
    CoverTitleStyleOption("lower_third", "Lower Third"),
    CoverTitleStyleOption("bold_hook", "Bold Hook"),
    CoverTitleStyleOption("cinema_bar", "Cinema Bar")
)

private val COVER_ACCENT_SWATCHES = listOf(
    0xFFFFFFFFL,
    0xFF0A0B0EL,
    0xFFFFD60AL,
    0xFFFF4D6DL,
    0xFF38BDF8L,
    0xFF34D399L,
    0xFFA78BFAL,
    0xFFFB923CL
)

/**
 * Pro Cover Studio drawer:
 * - Auto-matches the cover preview & saved export aspect ratio to the actual video dimensions.
 * - Preserves custom gallery cover photos without overwriting them when editing titles/styles.
 * - Bakes headline typography (using Brand Kit / Catalog font), scrim, and optional Brand Logo
 *   directly into the saved cover image (plus optional Save to Device Gallery).
 */
@Composable
fun StudioCoverStudioDrawer(
    coverPreviewModel: Any?,
    aspectRatio: AspectRatioPreset,
    autoCoverAspect: ResolvedCoverAspect? = null,
    brandKit: BrandKitSpec = BrandKitSpec(),
    hasCustomCoverPhoto: Boolean = false,
    totalDurationUs: Long,
    currentPlayheadUs: Long,
    initialCoverTitle: String,
    initialCoverStyleId: String,
    initialAccentColorHex: Long,
    initialCoverFrameUs: Long,
    filmstripThumbPaths: List<String>,
    hapticsEnabled: Boolean,
    onCaptureFrameAtUs: (Long) -> Unit,
    onPickGalleryPhoto: () -> Unit,
    onOpenCoverDesigner: () -> Unit,
    onGenerateAiCutoutCover: (customHeadline: String?, saveToGallery: Boolean) -> Unit = { _, _ -> },
    onSaveCoverMeta: (title: String, styleId: String, accentColorHex: Long, frameUs: Long) -> Unit,
    onBakeAndSaveStyledCover: (
        title: String,
        styleId: String,
        accentColorHex: Long,
        frameUs: Long,
        useScrubbedVideoFrame: Boolean,
        includeBrandLogo: Boolean,
        alsoSaveToGallery: Boolean
    ) -> Unit = { title, styleId, accent, frameUs, useFrame, _, _ ->
        onSaveCoverMeta(title, styleId, accent, frameUs)
        if (useFrame) onCaptureFrameAtUs(frameUs)
    },
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    var activeTab by rememberSaveable { mutableStateOf(CoverStudioTab.FRAME) }
    var coverTitle by rememberSaveable(initialCoverTitle) { mutableStateOf(initialCoverTitle) }
    var coverStyleId by rememberSaveable(initialCoverStyleId) { mutableStateOf(initialCoverStyleId.ifBlank { "minimal" }) }
    var accentColorHex by rememberSaveable(initialAccentColorHex) { mutableLongStateOf(initialAccentColorHex) }
    var selectedFrameUs by rememberSaveable(currentPlayheadUs, initialCoverFrameUs) {
        mutableLongStateOf(if (initialCoverFrameUs > 0L) initialCoverFrameUs else currentPlayheadUs)
    }
    // Preserve custom gallery photo unless user explicitly scrubs or taps a video frame
    var useScrubbedVideoFrame by rememberSaveable(hasCustomCoverPhoto) { mutableStateOf(!hasCustomCoverPhoto) }
    var includeBrandLogo by rememberSaveable { mutableStateOf(brandKit.watermarkEnabled && !brandKit.logoAssetId.isNullOrBlank()) }
    var alsoSaveToGallery by rememberSaveable { mutableStateOf(false) }
    var showProfileGridCrop by rememberSaveable { mutableStateOf(false) }

    val validThumbs = remember(filmstripThumbPaths) {
        filmstripThumbPaths.map(::File).filter { it.exists() && it.length() > 0L }
    }
    val safeDurationUs = totalDurationUs.coerceAtLeast(1_000_000L)
    val scrubFraction = (selectedFrameUs.toFloat() / safeDurationUs.toFloat()).coerceIn(0f, 1f)
    val activeFramePreview: Any? = remember(validThumbs, scrubFraction, coverPreviewModel, useScrubbedVideoFrame) {
        if (useScrubbedVideoFrame && validThumbs.isNotEmpty()) {
            val idx = (scrubFraction * validThumbs.lastIndex).toInt().coerceIn(0, validThumbs.lastIndex)
            validThumbs[idx]
        } else {
            coverPreviewModel ?: validThumbs.firstOrNull()
        }
    }

    val resolvedAspect = autoCoverAspect?.aspectRatioFloat
        ?: (aspectRatio.width.toFloat() / aspectRatio.height.toFloat().coerceAtLeast(1f)).coerceIn(0.50f, 1.85f)
    val aspectBadgeText = if (autoCoverAspect != null) {
        "Auto ${autoCoverAspect.aspectLabel} • ${autoCoverAspect.width}×${autoCoverAspect.height}"
    } else {
        "Auto ${aspectRatio.label}"
    }
    val resolvedFontFamily = remember(context, brandKit.fontKey) {
        FontCatalogRepository.resolveComposeFontFamily(context, brandKit.fontKey)
    }
    val swatchesWithBrand = remember(brandKit.primaryColorHex, brandKit.secondaryColorHex) {
        (listOf(brandKit.primaryColorHex, brandKit.secondaryColorHex) + COVER_ACCENT_SWATCHES)
            .distinctBy { it and 0x00FFFFFFL }
    }

    fun commitAndSaveCover(forceGallery: Boolean = false) {
        KimoHaptics.performPrimaryAction(view, hapticsEnabled)
        onBakeAndSaveStyledCover(
            coverTitle.trim(),
            coverStyleId,
            accentColorHex,
            selectedFrameUs,
            useScrubbedVideoFrame,
            includeBrandLogo,
            alsoSaveToGallery || forceGallery
        )
        onDismiss()
    }

    StudioBottomDrawer(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = KimoSpacing.lg)
                .testTag("studio_cover_options_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            EditsSheetHeader(
                title = "Cover Studio",
                subtitle = aspectBadgeText,
                confirmIcon = AppIcons.Check,
                confirmContentDescription = "Save cover",
                onConfirmOrDismiss = { commitAndSaveCover(false) },
                hapticsEnabled = hapticsEnabled,
                confirmTestTag = "cover_studio_done_btn"
            )

            // Live Cover Preview Stage (auto-matched to exact video aspect ratio)
            val previewHeight = if (resolvedAspect >= 1.25f) 156.dp else 198.dp
            Box(
                modifier = Modifier
                    .height(previewHeight)
                    .aspectRatio(resolvedAspect)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFF14171F))
                    .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(18.dp))
                    .testTag("cover_studio_live_preview"),
                contentAlignment = Alignment.Center
            ) {
                if (activeFramePreview != null) {
                    StudioPreviewModelImage(
                        model = activeFramePreview,
                        contentDescription = "Cover preview",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = MediaIcons.Image,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.45f),
                        modifier = Modifier.size(34.dp)
                    )
                }

                // Subtle bottom readability scrim when title is present
                if (coverTitle.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0.0f to Color.Transparent,
                                    0.52f to Color.Black.copy(alpha = 0.18f),
                                    1.0f to Color.Black.copy(alpha = 0.66f)
                                )
                            )
                    )
                    CoverTitleOverlayPreview(
                        title = coverTitle,
                        styleId = coverStyleId,
                        accentColor = Color(accentColorHex),
                        fontFamily = resolvedFontFamily,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // Optional live Brand Kit watermark preview on cover
                val logoFile = if (includeBrandLogo && brandKit.watermarkEnabled) {
                    brandKit.logoAssetId?.let { File(it) }?.takeIf { it.exists() }
                } else null
                if (logoFile != null) {
                    val align = when (brandKit.watermarkPosition) {
                        BrandWatermarkPosition.TOP_LEFT -> Alignment.TopStart
                        BrandWatermarkPosition.TOP_RIGHT -> Alignment.TopEnd
                        BrandWatermarkPosition.BOTTOM_LEFT -> Alignment.BottomStart
                        BrandWatermarkPosition.BOTTOM_RIGHT -> Alignment.BottomEnd
                    }
                    AsyncImage(
                        model = logoFile,
                        contentDescription = "Brand logo on cover",
                        contentScale = ContentScale.Crop,
                        alpha = brandKit.watermarkOpacity.coerceIn(0.15f, 1f),
                        modifier = Modifier
                            .align(align)
                            .padding(8.dp)
                            .size((24f * brandKit.watermarkScale.coerceIn(0.6f, 1.8f)).dp)
                            .clip(RoundedCornerShape(6.dp))
                    )
                }

                // 4:5 Profile Feed Grid Safe-Area Overlay
                if (showProfileGridCrop || activeTab == CoverStudioTab.GRID) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth()
                                .fillMaxHeight(0.14f)
                                .background(Color.Black.copy(alpha = 0.56f))
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .fillMaxHeight(0.14f)
                                .background(Color.Black.copy(alpha = 0.56f))
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .fillMaxWidth()
                                .fillMaxHeight(0.72f)
                                .border(1.2.dp, Color.White.copy(alpha = 0.85f), RoundedCornerShape(4.dp))
                        )
                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.72f),
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 6.dp)
                        ) {
                            Text(
                                text = "4:5 Feed Safe Area",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            // Sleek Underline Tab Row
            EditsUnderlineTabRow(
                items = CoverStudioTab.entries,
                selectedItem = activeTab,
                labelProvider = { it.label },
                onSelect = { activeTab = it },
                darkChrome = true,
                hapticsEnabled = hapticsEnabled,
                testTagPrefix = "cover_studio_tab"
            )

            when (activeTab) {
                CoverStudioTab.FRAME -> {
                    if (hasCustomCoverPhoto && !useScrubbedVideoFrame) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFF1A2232),
                            border = if (!LocalStudioBorderless.current) BorderStroke(0.8.dp, Color(0xFF38BDF8).copy(alpha = 0.35f)) else null,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Using your custom gallery photo (locked until you scrub or tap Use Frame).",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFE0F2FE),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                            )
                        }
                    }

                    // Filmstrip Frame Scrubber Strip
                    if (validThumbs.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(10.dp))
                        ) {
                            val slots = validThumbs.size.coerceAtMost(8)
                            for (i in 0 until slots) {
                                val thumbIdx = ((i.toFloat() / (slots - 1).coerceAtLeast(1)) * validThumbs.lastIndex)
                                    .toInt()
                                    .coerceIn(0, validThumbs.lastIndex)
                                val slotFrac = i.toFloat() / (slots - 1).coerceAtLeast(1)
                                val isClosest = useScrubbedVideoFrame &&
                                    kotlin.math.abs(slotFrac - scrubFraction) < (0.55f / slots.coerceAtLeast(1))
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clickable {
                                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                                            useScrubbedVideoFrame = true
                                            selectedFrameUs = (slotFrac * safeDurationUs).toLong()
                                        }
                                        .then(
                                            if (isClosest) Modifier.border(2.dp, Color.White, RoundedCornerShape(6.dp))
                                            else Modifier
                                        )
                                ) {
                                    AsyncImage(
                                        model = validThumbs[thumbIdx],
                                        contentDescription = "Cover frame option ${i + 1}",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                        }
                    }

                    StudioSlider(
                        label = "Frame Time",
                        valueText = String.format(Locale.US, "%.1fs", selectedFrameUs / 1_000_000f),
                        value = scrubFraction,
                        onValueChange = { frac ->
                            useScrubbedVideoFrame = true
                            selectedFrameUs = (frac.coerceIn(0f, 1f) * safeDurationUs).toLong()
                        },
                        valueRange = 0f..1f,
                        compact = true,
                        hapticsEnabled = hapticsEnabled,
                        testTag = "cover_frame_scrub_slider"
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            onClick = {
                                useScrubbedVideoFrame = true
                                commitAndSaveCover(false)
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = Color.White,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("cover_use_frame_btn")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = EditorIcons.Split,
                                    contentDescription = "Use selected frame",
                                    tint = Color(0xFF0A0B0E),
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Use Frame",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFF0A0B0E),
                                    maxLines = 1
                                )
                            }
                        }
                        Surface(
                            onClick = {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                onPickGalleryPhoto()
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFF1D212B),
                            border = if (!LocalStudioBorderless.current) BorderStroke(0.8.dp, Color.White.copy(alpha = 0.14f)) else null,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("cover_pick_gallery_btn")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = MediaIcons.Image,
                                    contentDescription = "Choose photo",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Photo",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Medium,
                                    color = Color.White,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    // AI Cutout Cover Studio Hero Action
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF141B29),
                        border = if (!LocalStudioBorderless.current) BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.36f)) else null,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = AppIcons.Sparkle,
                                    contentDescription = "AI Cutout Cover",
                                    tint = Color(0xFF38BDF8),
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "AI Cutout Cover Generator",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                            Text(
                                text = "Auto-picks the sharpest expressive frame and composites behind-subject title + ML Kit subject cutout in your video's aspect ratio.",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.72f)
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    onClick = {
                                        KimoHaptics.performPrimaryAction(view, hapticsEnabled)
                                        onGenerateAiCutoutCover(coverTitle.trim().takeIf { it.isNotBlank() }, false)
                                        onDismiss()
                                    },
                                    shape = RoundedCornerShape(11.dp),
                                    color = Color(0xFF38BDF8),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("cover_ai_cutout_generate_btn")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = "Auto AI Cover",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF06111B)
                                        )
                                    }
                                }
                                Surface(
                                    onClick = {
                                        KimoHaptics.performPrimaryAction(view, hapticsEnabled)
                                        onGenerateAiCutoutCover(coverTitle.trim().takeIf { it.isNotBlank() }, true)
                                        onDismiss()
                                    },
                                    shape = RoundedCornerShape(11.dp),
                                    color = Color(0xFF1E293B),
                                    border = if (!LocalStudioBorderless.current) BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.45f)) else null,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("cover_ai_cutout_gallery_btn")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = "AI + Save Gallery",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color(0xFFE0F2FE)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    StudioBorderlessButton(
                        text = "Open Pro Thumbnail Studio",
                        leadingIcon = AppIcons.Sparkle,
                        onClick = onOpenCoverDesigner,
                        hapticsEnabled = hapticsEnabled,
                        testTag = "cover_open_designer_btn"
                    )
                }

                CoverStudioTab.TITLE -> {
                    OutlinedTextField(
                        value = coverTitle,
                        onValueChange = { if (it.length <= 42) coverTitle = it },
                        placeholder = { Text("Add cover headline (baked onto saved cover)") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color.White,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.16f),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("cover_title_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Headline Style",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.78f)
                        )
                        StudioBorderlessButton(
                            text = "Use Brand Kit",
                            leadingIcon = EditorIcons.ColorPalette,
                            onClick = {
                                accentColorHex = brandKit.primaryColorHex
                                if (!brandKit.logoAssetId.isNullOrBlank()) includeBrandLogo = true
                            },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "cover_use_brand_kit_btn"
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        COVER_TITLE_STYLES.forEach { opt ->
                            val selected = opt.id == coverStyleId
                            Surface(
                                onClick = {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    coverStyleId = opt.id
                                },
                                shape = CircleShape,
                                color = if (selected) Color.White else Color(0xFF1A1E27),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("cover_style_${opt.id}")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 14.dp)
                                ) {
                                    Text(
                                        text = opt.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                        color = if (selected) Color(0xFF0A0B0E) else Color.White.copy(alpha = 0.82f)
                                    )
                                }
                            }
                        }
                    }

                    KimoColorPaletteRow(
                        label = "Accent Color (Brand + Studio)",
                        swatches = swatchesWithBrand,
                        selectedHex = accentColorHex,
                        onSelectHex = { accentColorHex = it },
                        hapticsEnabled = hapticsEnabled,
                        testTagPrefix = "cover_accent_color"
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Include Brand Logo on Cover",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White
                        )
                        StudioExpressiveSwitch(
                            checked = includeBrandLogo,
                            onCheckedChange = { includeBrandLogo = it },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "cover_include_brand_logo_switch"
                        )
                    }
                }

                CoverStudioTab.GRID -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            onClick = {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                showProfileGridCrop = false
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = if (!showProfileGridCrop) Color.White else Color(0xFF1A1E27),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("cover_grid_9_16_btn")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "Full Video (${autoCoverAspect?.aspectLabel ?: aspectRatio.label})",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (!showProfileGridCrop) Color(0xFF0A0B0E) else Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Surface(
                            onClick = {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                showProfileGridCrop = true
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = if (showProfileGridCrop) Color.White else Color(0xFF1A1E27),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("cover_grid_4_5_btn")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "4:5 Profile Grid",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (showProfileGridCrop) Color(0xFF0A0B0E) else Color.White
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Also Save HD Cover to Gallery",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White
                        )
                        StudioExpressiveSwitch(
                            checked = alsoSaveToGallery,
                            onCheckedChange = { alsoSaveToGallery = it },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "cover_save_gallery_switch"
                        )
                    }

                    StudioPrimaryPillButton(
                        text = if (alsoSaveToGallery) "Save Styled Cover + Gallery" else "Save Styled Cover",
                        onClick = { commitAndSaveCover(false) },
                        hapticsEnabled = hapticsEnabled,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "cover_grid_save_btn"
                    )
                }
            }
        }
    }
}

@Composable
private fun CoverTitleOverlayPreview(
    title: String,
    styleId: String,
    accentColor: Color,
    fontFamily: FontFamily,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.padding(12.dp)
    ) {
        when (styleId) {
            "pill" -> {
                Surface(
                    shape = CircleShape,
                    color = accentColor,
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    Text(
                        text = title.uppercase(),
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = fontFamily),
                        fontWeight = FontWeight.ExtraBold,
                        color = if (accentColor == Color.White || accentColor == Color(0xFFFFD60A)) {
                            Color(0xFF0A0B0E)
                        } else Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
            }
            "lower_third" -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(bottom = 6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .height(22.dp)
                            .clip(CircleShape)
                            .background(accentColor)
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = fontFamily),
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            "bold_hook" -> {
                Text(
                    text = title.uppercase(),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = fontFamily,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 0.8.sp
                    ),
                    color = accentColor,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 10.dp)
                )
            }
            "cinema_bar" -> {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0xD905070B))
                        .padding(vertical = 4.dp, horizontal = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = title.uppercase(),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = fontFamily,
                            letterSpacing = 2.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = accentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            "editorial" -> {
                Text(
                    text = title.uppercase(),
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = fontFamily,
                        letterSpacing = 2.sp
                    ),
                    fontWeight = FontWeight.ExtraBold,
                    color = accentColor,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
            else -> {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = fontFamily),
                    fontWeight = FontWeight.Bold,
                    color = accentColor,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 8.dp)
                )
            }
        }
    }
}

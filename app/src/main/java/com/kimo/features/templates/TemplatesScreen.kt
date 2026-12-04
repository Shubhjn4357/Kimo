package com.kimo.features.templates
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.AudioIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.core.ui.icons.MediaIcons

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.kimo.core.model.BrandKitSpec
import com.kimo.core.model.SubtitleCue
import com.kimo.core.subtitles.SubtitleStyleEngine
import com.kimo.core.subtitles.SubtitleTemplatePreset
import com.kimo.core.translation.SubtitleDisplayMode
import com.kimo.features.studio.KimoAnimatedSubtitleOverlay
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kimo.R
import com.kimo.core.model.MotionTemplatePreset
import com.kimo.design.tokens.KimoDesign
import com.kimo.design.components.StudioBottomDrawer
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.components.StudioExpressiveButtonGroup
import com.kimo.design.components.StudioPrimaryPillButton
import com.kimo.design.components.StudioSurfaceCard
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoSpacing
import com.kimo.design.tokens.NotoDevanagariFontFamily
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

import com.kimo.core.ui.icons.CameraIcons
import com.kimo.feature.camera.domain.model.CameraFilterCatalog
import com.kimo.feature.camera.domain.model.CameraResolution
import com.kimo.feature.camera.domain.model.CameraSpeedMode

data class RecordingPresetTemplate(
    val id: String,
    val title: String,
    val subtitle: String,
    val resolution: CameraResolution,
    val fps: Int,
    val speed: CameraSpeedMode,
    val filterId: String
)

data class StoryboardTemplatePack(
    val id: String,
    val title: String,
    val subtitle: String,
    val scenes: List<Triple<String, String, Int>>
)

private val BUILT_IN_RECORDING_PRESETS = listOf(
    RecordingPresetTemplate(
        id = "rec_talking_head",
        title = "Talking Head 1080p",
        subtitle = "1080p • 30fps • Studio Skin look",
        resolution = CameraResolution.FHD_1080P,
        fps = 30,
        speed = CameraSpeedMode.NORMAL_1X,
        filterId = "port_glow"
    ),
    RecordingPresetTemplate(
        id = "rec_cinematic_60",
        title = "Smooth B-Roll 60fps",
        subtitle = "1080p • 60fps • 0.5x Slow-Mo • Teal & Amber",
        resolution = CameraResolution.FHD_1080P,
        fps = 60,
        speed = CameraSpeedMode.SLOW_0_5X,
        filterId = "cin_teal"
    ),
    RecordingPresetTemplate(
        id = "rec_4k_vlog",
        title = "Crisp 4K Creator",
        subtitle = "4K • 30fps • Crisp Day natural look",
        resolution = CameraResolution.UHD_4K,
        fps = 30,
        speed = CameraSpeedMode.NORMAL_1X,
        filterId = "nat_crisp"
    ),
    RecordingPresetTemplate(
        id = "rec_timelapse",
        title = "3x Hyperlapse Studio",
        subtitle = "1080p • 30fps • 3x Fast • Golden Hour",
        resolution = CameraResolution.FHD_1080P,
        fps = 30,
        speed = CameraSpeedMode.FAST_3X,
        filterId = "warm_golden"
    )
)

private val BUILT_IN_STORYBOARD_PACKS = listOf(
    StoryboardTemplatePack(
        id = "sb_tutorial",
        title = "30s Quick Tutorial",
        subtitle = "Hook -> 3 Steps -> Result CTA",
        scenes = listOf(
            Triple("Hook (3s)", "Stop scrolling! Here is the fastest way to level up your edit in 30 seconds.", 5),
            Triple("Step 1", "First, frame your shot at eye level and lock focus on your subject.", 8),
            Triple("Step 2", "Next, switch on the teleprompter so your delivery stays crisp and natural.", 8),
            Triple("CTA Outro", "Save this workflow for your next shoot and try it right now!", 6)
        )
    ),
    StoryboardTemplatePack(
        id = "sb_product",
        title = "Product Showcase Reel",
        subtitle = "Problem -> Reveal -> Demo -> Verdict",
        scenes = listOf(
            Triple("Problem Hook", "If you still struggle with flat lighting on mobile video, watch this.", 5),
            Triple("Reveal Shot", "Show the hero product close-up at 2x zoom with smooth panning.", 6),
            Triple("Live Demo", "Demonstrate the key benefit in one unbroken take.", 10),
            Triple("Verdict", "Drop a comment if you want the full preset settings.", 5)
        )
    ),
    StoryboardTemplatePack(
        id = "sb_day_vlog",
        title = "Mini Vlog Story",
        subtitle = "Morning -> Action -> Behind the Scenes -> Wrap",
        scenes = listOf(
            Triple("Opening Vibe", "Good morning! Come with me behind the scenes on today's shoot.", 5),
            Triple("Main Highlight", "Capture the centerpiece moment with clean natural audio.", 10),
            Triple("Takeaway", "Here is the one lesson I am taking into tomorrow's session.", 8)
        )
    )
)

private enum class TemplateHubSection(val label: String) {
    VIDEO("Video Templates"),
    CAMERA("Camera Presets"),
    STORYBOARDS("Storyboards"),
    COLORS("Color Looks")
}

@Composable
fun TemplatesScreen(
    presets: List<MotionTemplatePreset>,
    hapticsEnabled: Boolean,
    onUsePreset: (MotionTemplatePreset) -> Unit,
    onUseRecordingPreset: (RecordingPresetTemplate) -> Unit = {},
    onUseStoryboardPack: (StoryboardTemplatePack) -> Unit = {},
    onUseColorPreset: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    var activeSection by rememberSaveable { mutableStateOf(TemplateHubSection.VIDEO) }
    val categories = remember(presets) {
        listOf("All") + presets.map { it.category }.distinct()
    }
    var selectedCategory by rememberSaveable { mutableStateOf("All") }
    var inspectedPreset by remember { mutableStateOf<MotionTemplatePreset?>(null) }

    val visiblePresets = remember(presets, selectedCategory) {
        if (selectedCategory == "All") presets else presets.filter { it.category == selectedCategory }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = KimoSpacing.md)
            .testTag("templates_screen"),
        contentAlignment = Alignment.TopCenter
    ) {
        val columns = if (maxWidth >= 680.dp) 2 else 1

        Column(
            modifier = Modifier
                .widthIn(max = 880.dp)
                .fillMaxSize()
        ) {
            Spacer(modifier = Modifier.height(KimoSpacing.md))
            Text(
                text = stringResource(R.string.templates_title),
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(KimoSpacing.xxs))
            Text(
                text = stringResource(R.string.templates_subtitle),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(KimoSpacing.sm))

            // Top Studio Template Section Switcher (Video Templates | Camera Presets | Storyboards | Color Looks)
            StudioExpressiveButtonGroup(
                items = TemplateHubSection.entries,
                selectedItem = activeSection,
                labelFor = { it.label },
                onSelect = { activeSection = it },
                scrollable = true,
                hapticsEnabled = hapticsEnabled,
                testTagPrefix = "template_section"
            )

            Spacer(modifier = Modifier.height(KimoSpacing.sm))

            when (activeSection) {
                TemplateHubSection.CAMERA -> {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(columns),
                        verticalArrangement = Arrangement.spacedBy(KimoSpacing.sm),
                        horizontalArrangement = Arrangement.spacedBy(KimoSpacing.sm),
                        contentPadding = PaddingValues(bottom = 110.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(BUILT_IN_RECORDING_PRESETS, key = { it.id }) { rec ->
                            StudioSurfaceCard(modifier = Modifier.fillMaxWidth().testTag("rec_preset_${rec.id}")) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(CameraIcons.VideoCamera, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(rec.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                        Text(rec.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    StudioPrimaryPillButton(
                                        text = "Shoot",
                                        onClick = { onUseRecordingPreset(rec) },
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "shoot_preset_${rec.id}"
                                    )
                                }
                            }
                        }
                    }
                }
                TemplateHubSection.STORYBOARDS -> {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(columns),
                        verticalArrangement = Arrangement.spacedBy(KimoSpacing.sm),
                        horizontalArrangement = Arrangement.spacedBy(KimoSpacing.sm),
                        contentPadding = PaddingValues(bottom = 110.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(BUILT_IN_STORYBOARD_PACKS, key = { it.id }) { pack ->
                            StudioSurfaceCard(modifier = Modifier.fillMaxWidth().testTag("storyboard_pack_${pack.id}")) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(CameraIcons.Storyboard, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                            Column {
                                                Text(pack.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                                Text("${pack.scenes.size} scenes • ${pack.subtitle}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                        StudioPrimaryPillButton(
                                            text = "Load",
                                            onClick = { onUseStoryboardPack(pack) },
                                            hapticsEnabled = hapticsEnabled,
                                            testTag = "load_storyboard_${pack.id}"
                                        )
                                    }
                                    pack.scenes.forEachIndexed { idx, (sceneTitle, _, sec) ->
                                        Text(
                                            text = "${idx + 1}. $sceneTitle (${sec}s)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                TemplateHubSection.COLORS -> {
                    val colorPresets = remember { CameraFilterCatalog.presets.filter { it.id != "none" } }
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(if (columns == 2) 3 else 2),
                        verticalArrangement = Arrangement.spacedBy(KimoSpacing.sm),
                        horizontalArrangement = Arrangement.spacedBy(KimoSpacing.sm),
                        contentPadding = PaddingValues(bottom = 110.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(colorPresets, key = { it.id }) { look ->
                            StudioSurfaceCard(modifier = Modifier.fillMaxWidth().testTag("color_preset_${look.id}")) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(54.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color(look.previewSwatchHex))
                                    )
                                    Text(look.name, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                                    Text(look.category.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    StudioBorderlessButton(
                                        text = "Try in Camera",
                                        onClick = { onUseColorPreset(look.id) },
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "try_color_${look.id}"
                                    )
                                }
                            }
                        }
                    }
                }
                TemplateHubSection.VIDEO -> {
                    // Material 3 Expressive connected scrollable button group (zero text wrap)
                    StudioExpressiveButtonGroup(
                        items = categories,
                        selectedItem = selectedCategory,
                        labelFor = { it },
                        onSelect = { selectedCategory = it },
                        scrollable = true,
                        hapticsEnabled = hapticsEnabled,
                        testTagPrefix = "template_category"
                    )

                    Spacer(modifier = Modifier.height(KimoSpacing.md))

                    LazyVerticalGrid(
                        columns = GridCells.Fixed(columns),
                        verticalArrangement = Arrangement.spacedBy(KimoSpacing.sm),
                        horizontalArrangement = Arrangement.spacedBy(KimoSpacing.sm),
                        contentPadding = PaddingValues(bottom = 104.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(visiblePresets, key = { it.id }) { preset ->
                            StudioSurfaceCard(
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            inspectedPreset = preset
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("template_card_${preset.id}")
                    ) {
                        // Animated Live Motion Preview Stage (replaces plain text-only cards)
                        AnimatedTemplatePreview(
                            preset = preset,
                            isLarge = false,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(148.dp)
                        )

                        Spacer(modifier = Modifier.height(KimoSpacing.sm))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = preset.name,
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(KimoSpacing.xs))
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Text(
                                    text = "${preset.defaultAspect.label} • ${preset.defaultDurationSec}s",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = preset.description,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )

                        Spacer(modifier = Modifier.height(KimoSpacing.sm))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            preset.tags.forEach { tag ->
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                                ) {
                                    Text(
                                        text = tag,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(KimoSpacing.sm))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StudioBorderlessButton(
                                text = stringResource(R.string.templates_preview_label),
                                leadingIcon = EditorIcons.PlayCircle,
                                onClick = { inspectedPreset = preset },
                                hapticsEnabled = hapticsEnabled,
                                testTag = "preview_preset_${preset.id}"
                            )
                            StudioBorderlessButton(
                                text = stringResource(R.string.templates_use_preset),
                                leadingIcon = MediaIcons.FilmSlate,
                                selected = true,
                                onClick = { onUsePreset(preset) },
                                hapticsEnabled = hapticsEnabled,
                                testTag = "use_preset_${preset.id}"
                            )
                        }
                    }
                }
            }
                }
            }
        }
    }

    // Bottom Drawer with Selected Template Animated Preview, Details & Sticky "Use Preset" at Bottom
    val activePreset = inspectedPreset
    if (activePreset != null) {
        StudioBottomDrawer(onDismiss = { inspectedPreset = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 640.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = activePreset.category,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = activePreset.name,
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(
                        onClick = { inspectedPreset = null },
                        modifier = Modifier.testTag("template_drawer_close")
                    ) {
                        Icon(
                            imageVector = AppIcons.Close,
                            contentDescription = stringResource(R.string.action_cancel)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(KimoSpacing.sm))

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(KimoSpacing.sm)
                ) {
                    AnimatedTemplatePreview(
                        preset = activePreset,
                        isLarge = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp)
                    )

                    Text(
                        text = activePreset.description,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = stringResource(R.string.templates_details_heading),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(KimoSpacing.xs))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(KimoSpacing.sm)
                        ) {
                            DetailSpecBadge(
                                icon = EditorIcons.AspectRatio,
                                label = "Aspect ${activePreset.defaultAspect.label}"
                            )
                            DetailSpecBadge(
                                icon = AppIcons.Clock,
                                label = "${activePreset.defaultDurationSec}s Timeline"
                            )
                            DetailSpecBadge(
                                icon = AudioIcons.Waveform,
                                label = "Auto Noise Clean"
                            )
                        }
                        Spacer(modifier = Modifier.height(KimoSpacing.xs))
                        Text(
                            text = "Includes pre-configured Video, Overlay, Text, Subtitle, and Speech-Clean Audio tracks with OpenMotion easing curves.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(KimoSpacing.xs)
                    ) {
                        activePreset.tags.forEach { tag ->
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Text(
                                    text = tag,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(KimoSpacing.md))

                StudioPrimaryPillButton(
                    text = stringResource(R.string.templates_use_preset),
                    leadingIcon = MediaIcons.FilmSlate,
                    onClick = {
                        inspectedPreset = null
                        onUsePreset(activePreset)
                    },
                    hapticsEnabled = hapticsEnabled,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = KimoSpacing.sm),
                    testTag = "template_drawer_use_preset"
                )
            }
        }
    }
}

@Composable
private fun DetailSpecBadge(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

private data class TemplateVisualStyle(
    val primary: Color,
    val accent: Color,
    val bgTint: Color,
    val logoTag: String,
    val headline: String,
    val captionWords: List<String>,
    val secondaryCaption: String? = null
)

@Composable
private fun templateVisualStyleFor(preset: MotionTemplatePreset): TemplateVisualStyle {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val tertiary = MaterialTheme.colorScheme.tertiary
    return when (preset.id) {
        "preset_brand_reveal" -> TemplateVisualStyle(
            primary = primary,
            accent = secondary,
            bgTint = Color(0xFF0E2336),
            logoTag = "BRAND",
            headline = "KIMO STUDIO",
            captionWords = listOf("Launch", "your", "brand", "story")
        )
        "preset_ken_burns_story" -> TemplateVisualStyle(
            primary = Color(0xFF81D4FA),
            accent = Color(0xFFFFD54F),
            bgTint = Color(0xFF1A2332),
            logoTag = "PHOTO",
            headline = "CINEMA PAN",
            captionWords = listOf("Smooth", "24fps", "photo", "motion")
        )
        "preset_product_hero" -> TemplateVisualStyle(
            primary = tertiary,
            accent = secondary,
            bgTint = Color(0xFF1F1836),
            logoTag = "HERO",
            headline = "SPOTLIGHT 3D",
            captionWords = listOf("New", "drop", "in", "4K")
        )
        "preset_bilingual_reel" -> TemplateVisualStyle(
            primary = secondary,
            accent = primary,
            bgTint = Color(0xFF0F2B28),
            logoTag = "REEL",
            headline = "कहानी • STORY",
            captionWords = listOf("Create", "fast", "offline"),
            secondaryCaption = "ऑफ़लाइन कहानी बनाएं"
        )
        "preset_doc_interview" -> TemplateVisualStyle(
            primary = Color(0xFF80CBC4),
            accent = Color(0xFFFFCC80),
            bgTint = Color(0xFF15252A),
            logoTag = "VOICE",
            headline = "CLEAN INTERVIEW",
            captionWords = listOf("Crystal", "clear", "studio", "voice")
        )
        else -> TemplateVisualStyle(
            primary = primary,
            accent = tertiary,
            bgTint = Color(0xFF181D33),
            logoTag = "TYPE",
            headline = "CREATE • MOTION",
            captionWords = listOf("Bold", "kinetic", "captions")
        )
    }
}

@Composable
private fun AnimatedTemplatePreview(
    preset: MotionTemplatePreset,
    isLarge: Boolean,
    modifier: Modifier = Modifier
) {
    val style = templateVisualStyleFor(preset)
    val reducedMotion = com.kimo.design.tokens.LocalKimoMotion.current.reducedMotion
    val phase: Float
    val breath: Float
    if (reducedMotion) {
        phase = 0.25f
        breath = 1.0f
    } else {
        val transition = rememberInfiniteTransition(label = "tpl_anim_${preset.id}")
        val animatedPhase by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "tpl_phase_${preset.id}"
        )
        val animatedBreath by transition.animateFloat(
            initialValue = 0.98f,
            targetValue = 1.04f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2400, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "tpl_breath_${preset.id}"
        )
        phase = animatedPhase
        breath = animatedBreath
    }

    val aspectRatio = (preset.defaultAspect.width.toFloat() / preset.defaultAspect.height.toFloat().coerceAtLeast(1f))
        .coerceIn(0.56f, 1.78f)
    val matchedSubtitlePreset = remember(preset.id) {
        when (preset.id) {
            "preset_brand_reveal" -> SubtitleTemplatePreset.BRAND_KIT
            "preset_ken_burns_story" -> SubtitleTemplatePreset.MINIMAL
            "preset_product_hero" -> SubtitleTemplatePreset.HORMOZI
            "preset_bilingual_reel" -> SubtitleTemplatePreset.DEVANAGARI_CLEAN
            "preset_doc_interview" -> SubtitleTemplatePreset.PODCAST
            else -> SubtitleTemplatePreset.TIKTOK
        }
    }
    val demoSubSpec = remember(matchedSubtitlePreset, style) {
        SubtitleStyleEngine.presetSpec(
            preset = matchedSubtitlePreset,
            brandKit = BrandKitSpec(primaryColorHex = 0xFF00BF49),
            preserveBurnIn = true
        )
    }
    val demoCue = remember(preset.id, style) {
        SubtitleCue(
            id = "tpl_cue_${preset.id}",
            startUs = 0L,
            endUs = 3_600_000L,
            originalText = style.captionWords.joinToString(" "),
            translatedText = style.secondaryCaption,
            sourceLanguage = "en",
            targetLanguage = if (style.secondaryCaption != null) "hi" else null
        )
    }
    val subFrame = SubtitleStyleEngine.evaluateRenderFrame(
        cue = demoCue,
        playheadUs = (phase * 3_600_000f).toLong().coerceIn(0L, 3_599_999L),
        style = demoSubSpec,
        displayMode = if (style.secondaryCaption != null) SubtitleDisplayMode.BILINGUAL else SubtitleDisplayMode.ORIGINAL
    )

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(KimoDesign.colors.mediaStageBackground)
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(18.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        // Centered Proportional Format Preview Viewport (shows actual 9:16, 16:9, 1:1, 3:4 frame cleanly)
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxHeight()
                .aspectRatio(aspectRatio, matchHeightConstraintsFirst = true)
                .clip(RoundedCornerShape(14.dp))
                .background(style.bgTint)
                .border(1.dp, style.primary.copy(alpha = 0.42f), RoundedCornerShape(14.dp))
        ) {
            // Crisp matte studio framing, subtle optical rings & deterministic grain
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val driftX = (sin(phase * 2.0 * PI) * w * 0.10).toFloat()
                val driftY = (kotlin.math.cos(phase * 2.0 * PI) * h * 0.08).toFloat()
                drawCircle(
                    color = style.primary.copy(alpha = 0.14f),
                    center = Offset(w * 0.46f + driftX, h * 0.38f + driftY),
                    radius = maxOf(w, h) * 0.42f
                )
                drawCircle(
                    color = style.accent.copy(alpha = 0.10f),
                    center = Offset(w * 0.62f - driftX * 0.7f, h * 0.60f - driftY * 0.6f),
                    radius = maxOf(w, h) * 0.30f
                )
                // Subtle matte film grain specks
                for (i in 0 until 24) {
                    val gx = ((i * 37 % 100) / 100f) * w
                    val gy = ((i * 53 % 100) / 100f) * h
                    drawCircle(
                        color = Color.White.copy(alpha = 0.04f),
                        radius = 1.2f,
                        center = Offset(gx, gy)
                    )
                }

                if (preset.id == "preset_bilingual_reel" || preset.id == "preset_doc_interview") {
                    val bars = 14
                    val step = w / (bars + 3)
                    for (i in 0 until bars) {
                        val env = 0.35f + 0.65f * abs(sin(phase * 2.0 * PI + i * 0.42)).toFloat()
                        val barH = h * 0.16f * env
                        val x = step * (i + 1.5f)
                        drawLine(
                            color = style.primary.copy(alpha = 0.55f),
                            start = Offset(x, h * 0.64f - barH / 2f),
                            end = Offset(x, h * 0.64f + barH / 2f),
                            strokeWidth = 2.6f,
                            cap = androidx.compose.ui.graphics.StrokeCap.Round
                        )
                    }
                }
            }

            // Smooth Kinetic Headline
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(bottom = 24.dp, start = 6.dp, end = 6.dp)
                    .graphicsLayer {
                        scaleX = breath
                        scaleY = breath
                        translationY = (sin(phase * 2.0 * PI) * 4.0).toFloat()
                    }
            ) {
                Text(
                    text = style.headline,
                    fontFamily = if (preset.id == "preset_bilingual_reel") NotoDevanagariFontFamily else null,
                    fontSize = if (isLarge) 14.sp else 10.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                    letterSpacing = 0.6.sp,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Real animated subtitle overlay matching the template's style
            KimoAnimatedSubtitleOverlay(
                frame = subFrame,
                style = demoSubSpec,
                fontScaleFactor = if (isLarge) 0.62f else 0.44f,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 4.dp, vertical = 8.dp)
            )

            // Sleek 2dp playhead progress hairline
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth(phase.coerceIn(0.05f, 1f))
                    .height(2.dp)
                    .background(style.primary.copy(alpha = 0.88f))
            )
        }

        // Single minimal format badge in top-start
        Surface(
            shape = CircleShape,
            color = Color.Black.copy(alpha = 0.58f),
            modifier = Modifier.align(Alignment.TopStart)
        ) {
            Text(
                text = "${preset.defaultAspect.label} • ${preset.defaultDurationSec}s",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.90f),
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }

        // Compact palette dots in top-end
        Row(
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 4.dp, end = 2.dp)
        ) {
            Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(style.primary))
            Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(style.accent))
        }
    }
}

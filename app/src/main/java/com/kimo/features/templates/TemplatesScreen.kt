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
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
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
import com.kimo.design.components.StudioIconButton
import com.kimo.design.components.StudioPrimaryPillButton
import com.kimo.design.components.StudioSurfaceCard
import com.kimo.design.components.cameraFilterToColorGradeSpec
import com.kimo.design.components.kimoPressScale
import com.kimo.core.color.ColorGradingEngine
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun TemplatesScreen(
    presets: List<MotionTemplatePreset>,
    hapticsEnabled: Boolean,
    onUsePreset: (MotionTemplatePreset) -> Unit,
    onUseRecordingPreset: (RecordingPresetTemplate) -> Unit = {},
    onUseStoryboardPack: (StoryboardTemplatePack) -> Unit = {},
    onUseColorPreset: (String) -> Unit = {},
    onRefresh: suspend () -> Unit = { delay(280L) },
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    var activeSection by rememberSaveable { mutableStateOf(TemplateHubSection.VIDEO) }
    val categories = remember(presets) {
        listOf("All") + presets.map { it.category }.distinct()
    }
    var selectedCategory by rememberSaveable { mutableStateOf("All") }
    var inspectedPreset by remember { mutableStateOf<MotionTemplatePreset?>(null) }
    var isRefreshing by remember { mutableStateOf(false) }
    var ctxPreset by remember { mutableStateOf<MotionTemplatePreset?>(null) }
    var ctxColorId by remember { mutableStateOf<String?>(null) }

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
            val activeCtxPreset = ctxPreset
            val activeCtxColor = ctxColorId?.let { id -> CameraFilterCatalog.presets.firstOrNull { it.id == id } }
            if (activeCtxPreset != null || activeCtxColor != null) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("templates_contextual_header")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            StudioIconButton(
                                icon = AppIcons.Close,
                                contentDescription = "Clear selection",
                                onClick = {
                                    ctxPreset = null
                                    ctxColorId = null
                                },
                                containerColor = Color.Transparent,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                hapticsEnabled = hapticsEnabled
                            )
                            Text(
                                text = activeCtxPreset?.name ?: activeCtxColor?.name.orEmpty(),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (activeCtxPreset != null) {
                                StudioBorderlessButton(
                                    text = "Preview",
                                    leadingIcon = EditorIcons.PlayCircle,
                                    onClick = {
                                        inspectedPreset = activeCtxPreset
                                        ctxPreset = null
                                    },
                                    hapticsEnabled = hapticsEnabled
                                )
                                StudioBorderlessButton(
                                    text = "Use",
                                    leadingIcon = MediaIcons.FilmSlate,
                                    selected = true,
                                    onClick = {
                                        onUsePreset(activeCtxPreset)
                                        ctxPreset = null
                                    },
                                    hapticsEnabled = hapticsEnabled
                                )
                            } else if (activeCtxColor != null) {
                                StudioBorderlessButton(
                                    text = "Try in Camera",
                                    leadingIcon = CameraIcons.Camera,
                                    selected = true,
                                    onClick = {
                                        onUseColorPreset(activeCtxColor.id)
                                        ctxColorId = null
                                    },
                                    hapticsEnabled = hapticsEnabled
                                )
                            }
                        }
                    }
                }
            } else {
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
            }

            Spacer(modifier = Modifier.height(KimoSpacing.sm))

            // Top Studio Template Section Switcher (Video Templates | Camera Presets | Storyboards | Color Looks)
            StudioExpressiveButtonGroup(
                items = TemplateHubSection.entries,
                selectedItem = activeSection,
                labelFor = { it.label },
                onSelect = {
                    activeSection = it
                    ctxPreset = null
                    ctxColorId = null
                },
                scrollable = true,
                hapticsEnabled = hapticsEnabled,
                testTagPrefix = "template_section"
            )

            Spacer(modifier = Modifier.height(KimoSpacing.sm))

            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = {
                    if (!isRefreshing) {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        scope.launch {
                            isRefreshing = true
                            runCatching { onRefresh() }
                            isRefreshing = false
                        }
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("templates_pull_refresh")
            ) {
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
                    val onboardingRefs = remember {
                        listOf(
                            R.drawable.img_onboarding_hero,
                            R.drawable.img_onboarding_pose_camera,
                            R.drawable.img_onboarding_pose_effects,
                            R.drawable.ic_launcher_art
                        )
                    }
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(if (columns == 2) 3 else 2),
                        verticalArrangement = Arrangement.spacedBy(KimoSpacing.sm),
                        horizontalArrangement = Arrangement.spacedBy(KimoSpacing.sm),
                        contentPadding = PaddingValues(bottom = 110.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(colorPresets, key = { it.id }) { look ->
                            val isSelectedLook = ctxColorId == look.id
                            val lookInteraction = remember { MutableInteractionSource() }
                            val gradeSpec = remember(look.id) { cameraFilterToColorGradeSpec(look, 1f) }
                            val colorMatrix = remember(gradeSpec) {
                                ColorMatrix(ColorGradingEngine.computeColorMatrixArray(gradeSpec))
                            }
                            val refRes = remember(look.id) {
                                onboardingRefs[kotlin.math.abs(look.id.hashCode()) % onboardingRefs.size]
                            }
                            Surface(
                                shape = MaterialTheme.shapes.large,
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    width = if (isSelectedLook) 2.dp else 1.dp,
                                    color = if (isSelectedLook) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.24f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .kimoPressScale(lookInteraction, pressedScale = 0.965f)
                                    .clip(MaterialTheme.shapes.large)
                                    .combinedClickable(
                                        interactionSource = lookInteraction,
                                        indication = androidx.compose.material3.ripple(),
                                        onClick = { onUseColorPreset(look.id) },
                                        onLongClick = {
                                            KimoHaptics.performPrimaryAction(view, hapticsEnabled)
                                            ctxPreset = null
                                            ctxColorId = if (isSelectedLook) null else look.id
                                        }
                                    )
                                    .testTag("color_preset_${look.id}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    // 4:3 vertical (3:4) single-ref onboarding card with applied look
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(0.75f)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(KimoDesign.colors.mediaStageBackground)
                                    ) {
                                        Image(
                                            painter = painterResource(id = refRes),
                                            contentDescription = look.name,
                                            contentScale = ContentScale.Crop,
                                            colorFilter = ColorFilter.colorMatrix(colorMatrix),
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        Surface(
                                            shape = CircleShape,
                                            color = Color.Black.copy(alpha = 0.56f),
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(6.dp)
                                        ) {
                                            Text(
                                                text = look.category.label,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White,
                                                maxLines = 1,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = look.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    StudioBorderlessButton(
                                        text = "Try in Camera",
                                        onClick = { onUseColorPreset(look.id) },
                                        hapticsEnabled = hapticsEnabled,
                                        modifier = Modifier.fillMaxWidth(),
                                        testTag = "try_color_${look.id}"
                                    )
                                }
                            }
                        }
                    }
                }
                TemplateHubSection.VIDEO -> {
                    Column(modifier = Modifier.fillMaxSize()) {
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
                        columns = GridCells.Fixed(if (columns == 2) 3 else 2),
                        verticalArrangement = Arrangement.spacedBy(KimoSpacing.sm),
                        horizontalArrangement = Arrangement.spacedBy(KimoSpacing.sm),
                        contentPadding = PaddingValues(bottom = 104.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(visiblePresets, key = { it.id }) { preset ->
                            val isSelectedTpl = ctxPreset?.id == preset.id
                            val tplInteraction = remember { MutableInteractionSource() }
                            Surface(
                                shape = MaterialTheme.shapes.large,
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    width = if (isSelectedTpl) 2.dp else 1.dp,
                                    color = if (isSelectedTpl) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.24f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .kimoPressScale(tplInteraction, pressedScale = 0.965f)
                                    .clip(MaterialTheme.shapes.large)
                                    .combinedClickable(
                                        interactionSource = tplInteraction,
                                        indication = androidx.compose.material3.ripple(),
                                        onClick = {
                                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                                            inspectedPreset = preset
                                        },
                                        onLongClick = {
                                            KimoHaptics.performPrimaryAction(view, hapticsEnabled)
                                            ctxColorId = null
                                            ctxPreset = if (isSelectedTpl) null else preset
                                        }
                                    )
                                    .testTag("template_card_${preset.id}")
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                        // 3:4 Vertical Single-Ref Onboarding Card showing applied template effect
                        AnimatedTemplatePreview(
                            preset = preset,
                            isLarge = false,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(0.75f)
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
    val refDrawableId = remember(preset.id) {
        when (preset.id) {
            "preset_brand_reveal" -> R.drawable.img_onboarding_hero
            "preset_ken_burns_story" -> R.drawable.img_onboarding_pose_camera
            "preset_product_hero" -> R.drawable.img_onboarding_pose_effects
            "preset_bilingual_reel" -> R.drawable.img_onboarding_hero
            "preset_doc_interview" -> R.drawable.img_onboarding_pose_camera
            else -> R.drawable.ic_launcher_art
        }
    }
    val lookMatrix = remember(preset.id) {
        val grade = when (preset.id) {
            "preset_brand_reveal" -> ColorGradingEngine.builtInPresets.firstOrNull { it.id == "cinematic_teal_amber" }?.grade
            "preset_ken_burns_story" -> ColorGradingEngine.builtInPresets.firstOrNull { it.id == "film_kodak_gold" }?.grade
            "preset_product_hero" -> ColorGradingEngine.builtInPresets.firstOrNull { it.id == "product_crisp_commercial" }?.grade
            "preset_bilingual_reel" -> ColorGradingEngine.builtInPresets.firstOrNull { it.id == "social_viral_punch" }?.grade
            "preset_doc_interview" -> ColorGradingEngine.builtInPresets.firstOrNull { it.id == "doc_true_neutral" }?.grade
            else -> ColorGradingEngine.builtInPresets.firstOrNull { it.id == "warm_golden_hour" }?.grade
        } ?: com.kimo.core.model.ColorGradeSpec(enabled = true, contrast = 0.14f)
        ColorMatrix(ColorGradingEngine.computeColorMatrixArray(grade))
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(KimoDesign.colors.mediaStageBackground)
            .border(1.dp, style.primary.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
    ) {
        // Single reference onboarding image with applied template look (zero live canvas polling overhead)
        Image(
            painter = painterResource(id = refDrawableId),
            contentDescription = preset.name,
            contentScale = ContentScale.Crop,
            colorFilter = ColorFilter.colorMatrix(lookMatrix),
            modifier = Modifier.fillMaxSize()
        )

        // Subtle studio bottom scrim for legible headline & style tag
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.18f),
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.72f)
                        )
                    )
                )
        )

        // Minimal format badge in top-start
        Surface(
            shape = CircleShape,
            color = Color.Black.copy(alpha = 0.62f),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(8.dp)
        ) {
            Text(
                text = "${preset.defaultAspect.label} • ${preset.defaultDurationSec}s",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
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
                .padding(8.dp)
        ) {
            Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(style.primary))
            Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(style.accent))
        }

        // Applied Template Title / Caption Preview at Bottom
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = style.headline,
                fontFamily = if (preset.id == "preset_bilingual_reel") NotoDevanagariFontFamily else null,
                fontSize = if (isLarge) 16.sp else 11.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
                letterSpacing = 0.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = style.captionWords.joinToString(" "),
                style = MaterialTheme.typography.labelSmall,
                color = style.accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

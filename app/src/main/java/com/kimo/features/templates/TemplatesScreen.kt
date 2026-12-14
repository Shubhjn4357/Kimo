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
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.annotation.OptIn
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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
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
import androidx.compose.ui.platform.LocalContext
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
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.compose.PlayerSurface
import androidx.media3.ui.compose.SURFACE_TYPE_TEXTURE_VIEW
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

private const val TEMPLATE_PREVIEW_USER_AGENT = "Mozilla/5.0 (Linux; Android) KimoEditor/1.0"

private val CURATED_TEMPLATE_WEB_CLIPS: List<String> = listOf(
    "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerBlazes.mp4",
    "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerEscapes.mp4",
    "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerFun.mp4",
    "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerJoy.mp4",
    "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerMeltdowns.mp4",
    "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/WeAreGoingOnBullrun.mp4",
    "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/SubaruOutbackOnStreetAndDirt.mp4"
)

internal fun resolveWebPreviewUrlForPreset(preset: MotionTemplatePreset): String {
    val categoryKey = preset.category.lowercase()
    val idx = when {
        categoryKey.contains("cinema") || categoryKey.contains("film") -> 0
        categoryKey.contains("travel") || categoryKey.contains("vlog") -> 1
        categoryKey.contains("music") || categoryKey.contains("rhythm") || categoryKey.contains("beat") -> 2
        categoryKey.contains("creator") || categoryKey.contains("social") || categoryKey.contains("reel") -> 3
        categoryKey.contains("action") || categoryKey.contains("sport") -> 4
        categoryKey.contains("product") || categoryKey.contains("brand") -> 5
        else -> abs(preset.id.hashCode()) % CURATED_TEMPLATE_WEB_CLIPS.size
    }
    return CURATED_TEMPLATE_WEB_CLIPS[idx % CURATED_TEMPLATE_WEB_CLIPS.size]
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun TemplatesScreen(
    presets: List<MotionTemplatePreset>,
    hapticsEnabled: Boolean,
    onUsePreset: (MotionTemplatePreset) -> Unit,
    onUsePresetWithDepth: (MotionTemplatePreset, com.kimo.core.model.DepthTypographySpec) -> Unit = { preset, _ -> onUsePreset(preset) },
    userPreviewModel: Any? = null,
    onUseRecordingPreset: (RecordingPresetTemplate) -> Unit = {},
    onUseStoryboardPack: (StoryboardTemplatePack) -> Unit = {},
    onUseColorPreset: (String) -> Unit = {},
    onRefresh: suspend () -> Unit = { delay(280L) },
    customTemplateIds: Set<String> = emptySet(),
    customDepthByPresetId: Map<String, com.kimo.core.model.DepthTypographySpec> = emptyMap(),
    onDeleteCustomTemplate: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    var activeSection by rememberSaveable { mutableStateOf(TemplateHubSection.VIDEO) }
    var useStackedCarousel by rememberSaveable { mutableStateOf(true) }
    val categories = remember(presets) {
        listOf("All") + presets.map { it.category }.distinct()
    }
    var selectedCategory by rememberSaveable { mutableStateOf("All") }
    var selectedAspectFilter by rememberSaveable { mutableStateOf<com.kimo.core.model.AspectRatioPreset?>(null) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var inspectedPreset by remember { mutableStateOf<MotionTemplatePreset?>(null) }
    var showFilterMenu by rememberSaveable { mutableStateOf(false) }
    var isRefreshing by remember { mutableStateOf(false) }
    var ctxPreset by remember { mutableStateOf<MotionTemplatePreset?>(null) }
    var ctxColorId by remember { mutableStateOf<String?>(null) }

    val activeFilterCount = remember(activeSection, selectedCategory, selectedAspectFilter, searchQuery) {
        var count = 0
        if (activeSection != TemplateHubSection.VIDEO) count++
        if (activeSection == TemplateHubSection.VIDEO) {
            if (selectedCategory != "All") count++
            if (selectedAspectFilter != null) count++
            if (searchQuery.isNotBlank()) count++
        }
        count
    }

    val aspectFilterOptions = remember {
        listOf(
            null,
            com.kimo.core.model.AspectRatioPreset.PORTRAIT_9_16,
            com.kimo.core.model.AspectRatioPreset.LANDSCAPE_16_9,
            com.kimo.core.model.AspectRatioPreset.SQUARE_1_1,
            com.kimo.core.model.AspectRatioPreset.LANDSCAPE_4_3,
            com.kimo.core.model.AspectRatioPreset.PORTRAIT_3_4
        )
    }

    val visiblePresets = remember(presets, selectedCategory, selectedAspectFilter, searchQuery) {
        val q = searchQuery.trim().lowercase()
        val categoryAndQuery = presets.filter { preset ->
            val catMatch = selectedCategory == "All" || preset.category == selectedCategory
            val queryMatch = q.isEmpty() ||
                preset.name.lowercase().contains(q) ||
                preset.category.lowercase().contains(q) ||
                preset.description.lowercase().contains(q) ||
                preset.headlineSample.lowercase().contains(q) ||
                preset.defaultAspect.label.lowercase().contains(q) ||
                preset.tags.any { it.lowercase().contains(q) }
            catMatch && queryMatch
        }
        val aspect = selectedAspectFilter
        if (aspect == null) {
            categoryAndQuery
        } else {
            val nativeMatches = categoryAndQuery.filter { it.defaultAspect == aspect }
            if (nativeMatches.isNotEmpty()) {
                nativeMatches
            } else {
                // Adapt category presets to the selected canvas size so switching ratio never produces a dead empty stack
                categoryAndQuery.map { it.copy(defaultAspect = aspect) }
            }
        }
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
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.templates_title),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val activeSummary = remember(activeSection, selectedAspectFilter, selectedCategory, visiblePresets.size) {
                            when (activeSection) {
                                TemplateHubSection.VIDEO -> {
                                    val ratioText = selectedAspectFilter?.label ?: "All sizes"
                                    val catText = if (selectedCategory == "All") "${visiblePresets.size} templates" else selectedCategory
                                    "$ratioText • $catText"
                                }
                                else -> activeSection.label
                            }
                        }
                        Text(
                            text = activeSummary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (activeSection == TemplateHubSection.VIDEO) {
                            StudioIconButton(
                                icon = if (useStackedCarousel) AppIcons.Grid else EditorIcons.Layers,
                                contentDescription = if (useStackedCarousel) "Switch to Grid view" else "Switch to Stack view",
                                onClick = {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    useStackedCarousel = !useStackedCarousel
                                },
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                tint = MaterialTheme.colorScheme.onSurface,
                                hapticsEnabled = hapticsEnabled,
                                modifier = Modifier.testTag("templates_view_mode_toggle")
                            )
                        }
                        Surface(
                            onClick = {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                showFilterMenu = true
                            },
                            shape = CircleShape,
                            color = if (activeFilterCount > 0) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (activeFilterCount > 0) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                                }
                            ),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("templates_filter_menu_btn")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Icon(
                                    imageVector = AppIcons.Filter,
                                    contentDescription = "Open template filters",
                                    tint = if (activeFilterCount > 0) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Filter",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (activeFilterCount > 0) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    maxLines = 1,
                                    softWrap = false
                                )
                                if (activeFilterCount > 0) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primary
                                    ) {
                                        Text(
                                            text = activeFilterCount.toString(),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (activeFilterCount > 0 && activeCtxPreset == null && activeCtxColor == null) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .testTag("templates_active_filter_strip"),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (activeSection != TemplateHubSection.VIDEO) {
                        TemplateActiveFilterPill(
                            label = activeSection.label,
                            onRemove = { activeSection = TemplateHubSection.VIDEO }
                        )
                    } else {
                        selectedAspectFilter?.let { ratio ->
                            TemplateActiveFilterPill(
                                label = "Size: ${ratio.label}",
                                onRemove = { selectedAspectFilter = null }
                            )
                        }
                        if (selectedCategory != "All") {
                            TemplateActiveFilterPill(
                                label = selectedCategory,
                                onRemove = { selectedCategory = "All" }
                            )
                        }
                        if (searchQuery.isNotBlank()) {
                            TemplateActiveFilterPill(
                                label = "\"${searchQuery.trim().take(16)}\"",
                                onRemove = { searchQuery = "" }
                            )
                        }
                    }
                    Surface(
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            activeSection = TemplateHubSection.VIDEO
                            selectedCategory = "All"
                            selectedAspectFilter = null
                            searchQuery = ""
                        },
                        shape = CircleShape,
                        color = Color.Transparent,
                        modifier = Modifier.testTag("templates_clear_all_filters_pill")
                    ) {
                        Text(
                            text = "Clear all",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                        )
                    }
                }
            }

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
                                        Text(
                                            text = rec.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = rec.subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    StudioPrimaryPillButton(
                                        text = "Shoot",
                                        onClick = { onUseRecordingPreset(rec) },
                                        hapticsEnabled = hapticsEnabled,
                                        modifier = Modifier.defaultMinSize(minWidth = 76.dp, minHeight = 44.dp),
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
                            val totalSec = remember(pack.id) { pack.scenes.sumOf { it.third } }
                            StudioSurfaceCard(modifier = Modifier.fillMaxWidth().testTag("storyboard_pack_${pack.id}")) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(CameraIcons.Storyboard, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = pack.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${pack.scenes.size} scenes • ${totalSec}s",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    StudioPrimaryPillButton(
                                        text = "Load",
                                        onClick = { onUseStoryboardPack(pack) },
                                        hapticsEnabled = hapticsEnabled,
                                        modifier = Modifier.defaultMinSize(minWidth = 76.dp, minHeight = 44.dp),
                                        testTag = "load_storyboard_${pack.id}"
                                    )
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
                            val isSelectedLook = ctxColorId == look.id
                            val lookInteraction = remember { MutableInteractionSource() }
                            val gradeSpec = remember(look.id) { cameraFilterToColorGradeSpec(look, 1f) }
                            val colorCardShape = RoundedCornerShape(18.dp)
                            Surface(
                                shape = colorCardShape,
                                color = if (isSelectedLook) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.36f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerLow
                                },
                                border = BorderStroke(
                                    width = if (isSelectedLook) 2.dp else 1.dp,
                                    color = if (isSelectedLook) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                                    }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .kimoPressScale(lookInteraction, pressedScale = 0.965f)
                                    .clip(colorCardShape)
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
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(0.75f)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(KimoDesign.colors.mediaStageBackground)
                                    ) {
                                        com.kimo.design.components.KimoGpuFilteredPreviewFrame(
                                            gradeSpec = gradeSpec,
                                            contentDescription = look.name,
                                            previewModel = userPreviewModel,
                                            accentHintColor = Color(look.previewSwatchHex),
                                            fallbackDrawableRes = com.kimo.design.components.resolveOnboardingPreviewDrawable(kotlin.math.abs(look.id.hashCode())),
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
                                }
                            }
                        }
                    }
                }
                TemplateHubSection.VIDEO -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                    if (visiblePresets.isEmpty()) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(bottom = 84.dp)
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "No templates match this filter",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                StudioBorderlessButton(
                                    text = "Reset Filters",
                                    selected = true,
                                    onClick = {
                                        selectedCategory = "All"
                                        selectedAspectFilter = null
                                        searchQuery = ""
                                    },
                                    hapticsEnabled = hapticsEnabled,
                                    testTag = "templates_reset_filters_btn"
                                )
                            }
                        }
                    } else if (useStackedCarousel) {
                        StackedTemplateCardCarousel(
                            presets = visiblePresets,
                            userPreviewModel = userPreviewModel,
                            hapticsEnabled = hapticsEnabled,
                            onUsePresetWithDepth = onUsePresetWithDepth,
                            onInspectPreset = { inspectedPreset = it },
                            selectedAspectOverride = selectedAspectFilter,
                            customTemplateIds = customTemplateIds,
                            customDepthByPresetId = customDepthByPresetId,
                            onDeleteCustomTemplate = onDeleteCustomTemplate,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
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
                            val tplShape = RoundedCornerShape(18.dp)
                            Surface(
                                shape = tplShape,
                                color = if (isSelectedTpl) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.36f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerLow
                                },
                                border = BorderStroke(
                                    width = if (isSelectedTpl) 2.dp else 1.dp,
                                    color = if (isSelectedTpl) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                                    }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .kimoPressScale(tplInteraction, pressedScale = 0.965f)
                                    .clip(tplShape)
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
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    // Smooth GPU-graded animated motion preview sized to the template's active aspect ratio
                                    val gridPreviewRatio = aspectRatioFloatFor(selectedAspectFilter ?: preset.defaultAspect)
                                    AnimatedTemplatePreview(
                                        preset = preset,
                                        isLarge = false,
                                        previewModel = userPreviewModel,
                                        enableWebVideo = false,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(gridPreviewRatio)
                                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = preset.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${preset.defaultAspect.label} • ${preset.category}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        StudioBorderlessButton(
                                            text = stringResource(R.string.templates_use_preset),
                                            selected = true,
                                            onClick = { onUsePreset(preset) },
                                            hapticsEnabled = hapticsEnabled,
                                            modifier = Modifier.defaultMinSize(minWidth = 58.dp, minHeight = 40.dp),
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
    }

    // Dedicated Filter & Browse Drawer (replaces cluttered stacked top pills)
    if (showFilterMenu) {
        StudioBottomDrawer(onDismiss = { showFilterMenu = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("templates_filter_drawer")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Browse & Filter",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Choose section, canvas ratio, category or search",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = { showFilterMenu = false },
                        modifier = Modifier.testTag("templates_filter_drawer_close")
                    ) {
                        Icon(
                            imageVector = AppIcons.Close,
                            contentDescription = "Close filters"
                        )
                    }
                }

                Spacer(modifier = Modifier.height(KimoSpacing.sm))

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // 1. Section Selector
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "COLLECTION",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            TemplateHubSection.entries.forEach { section ->
                                val selected = activeSection == section
                                TemplateFilterChoiceChip(
                                    label = section.label,
                                    selected = selected,
                                    onClick = {
                                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                                        activeSection = section
                                        ctxPreset = null
                                        ctxColorId = null
                                    },
                                    testTag = "template_section_${section.name.lowercase()}"
                                )
                            }
                        }
                    }

                    if (activeSection == TemplateHubSection.VIDEO) {
                        // 2. Search Input
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "SEARCH",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            androidx.compose.material3.OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                singleLine = true,
                                placeholder = {
                                    Text(
                                        text = "Search ${presets.size}+ motion templates…",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = AppIcons.Search,
                                        contentDescription = "Search templates",
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                trailingIcon = if (searchQuery.isNotEmpty()) {
                                    {
                                        StudioIconButton(
                                            icon = AppIcons.Close,
                                            contentDescription = "Clear search",
                                            onClick = { searchQuery = "" },
                                            containerColor = Color.Transparent,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            hapticsEnabled = hapticsEnabled
                                        )
                                    }
                                } else null,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("templates_search_input")
                            )
                        }

                        // 3. Aspect Ratio / Template Size
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "TEMPLATE SIZE",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                aspectFilterOptions.forEach { ratio ->
                                    val selected = selectedAspectFilter == ratio
                                    TemplateFilterChoiceChip(
                                        label = ratio?.label ?: "All Ratios",
                                        selected = selected,
                                        onClick = {
                                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                                            selectedAspectFilter = ratio
                                        },
                                        testTag = "template_aspect_${ratio?.name?.lowercase() ?: "all"}"
                                    )
                                }
                            }
                        }

                        // 4. Category Chips
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "CATEGORY",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                categories.forEach { cat ->
                                    val selected = selectedCategory == cat
                                    TemplateFilterChoiceChip(
                                        label = if (cat == "All") "All (${presets.size})" else cat,
                                        selected = selected,
                                        onClick = {
                                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                                            selectedCategory = cat
                                        },
                                        testTag = "template_category_${cat.lowercase().replace(" ", "_")}"
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(KimoSpacing.md))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StudioBorderlessButton(
                        text = "Reset",
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            activeSection = TemplateHubSection.VIDEO
                            selectedCategory = "All"
                            selectedAspectFilter = null
                            searchQuery = ""
                        },
                        hapticsEnabled = hapticsEnabled,
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                        testTag = "templates_filter_reset_btn"
                    )
                    StudioPrimaryPillButton(
                        text = if (activeSection == TemplateHubSection.VIDEO) {
                            "Show ${visiblePresets.size} Templates"
                        } else {
                            "View ${activeSection.label}"
                        },
                        onClick = { showFilterMenu = false },
                        hapticsEnabled = hapticsEnabled,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp),
                        testTag = "templates_filter_apply_btn"
                    )
                }
            }
        }
    }

    // Bottom Drawer with Selected Template Animated Preview, Details & Sticky "Use Preset" at Bottom
    val activePreset = inspectedPreset
    if (activePreset != null) {
        StudioBottomDrawer(onDismiss = { inspectedPreset = null }) {
            Column(
                modifier = Modifier.fillMaxWidth()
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
                    val inspectAspectRatio = aspectRatioFloatFor(activePreset.defaultAspect)
                    BoxWithConstraints(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp)
                    ) {
                        val dims = resolveStackedCardDimensions(
                            maxWidthDp = maxWidth.value + 24f,
                            maxHeightDp = 260f + 28f,
                            aspectRatio = inspectAspectRatio
                        )
                        AnimatedTemplatePreview(
                            preset = activePreset,
                            isLarge = true,
                            previewModel = userPreviewModel,
                            enableWebVideo = true,
                            modifier = Modifier
                                .width(dims.widthDp.dp)
                                .height(dims.heightDp.dp)
                        )
                    }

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
    return TemplateVisualStyle(
        primary = Color(preset.accentHex),
        accent = Color(preset.accentHex),
        bgTint = Color(preset.secondaryHex),
        logoTag = preset.category.take(6).uppercase(),
        headline = preset.headlineSample.ifBlank { preset.name.uppercase() },
        captionWords = preset.tags.ifEmpty { listOf("Motion", "Ready") },
        secondaryCaption = if (preset.id == "preset_bilingual_reel") "ऑफ़लाइन कहानी बनाएं" else null
    )
}

@OptIn(UnstableApi::class)
@Composable
private fun AnimatedTemplatePreview(
    preset: MotionTemplatePreset,
    isLarge: Boolean,
    previewModel: Any? = null,
    enableWebVideo: Boolean = isLarge,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val style = templateVisualStyleFor(preset)
    val gradeSpec = remember(preset.colorPresetId) {
        ColorGradingEngine.builtInPresets
            .firstOrNull { it.id == preset.colorPresetId }
            ?.grade
            ?: com.kimo.core.model.ColorGradeSpec(enabled = true, contrast = 0.14f)
    }
    val webPreviewUrl = remember(preset.id) { resolveWebPreviewUrlForPreset(preset) }
    var hasRenderedWebFrame by remember(preset.id, enableWebVideo) { mutableStateOf(false) }
    var webVideoError by remember(preset.id, enableWebVideo) { mutableStateOf(false) }
    var webPlayer by remember(preset.id, enableWebVideo) { mutableStateOf<ExoPlayer?>(null) }

    // Delay live web preview creation and preflight HTTP reachability on IO so 403/404 never hit ExoPlayerImplInternal
    LaunchedEffect(preset.id, enableWebVideo, previewModel) {
        if (!enableWebVideo || previewModel != null || !hasActiveNetwork(context)) {
            webPlayer = null
            return@LaunchedEffect
        }
        delay(220L)
        if (!probeReachableHttpVideoStream(webPreviewUrl)) {
            webVideoError = true
            webPlayer = null
            return@LaunchedEffect
        }
        val created = runCatching {
            val httpFactory = DefaultHttpDataSource.Factory()
                .setUserAgent(TEMPLATE_PREVIEW_USER_AGENT)
                .setAllowCrossProtocolRedirects(true)
            val loadControl = DefaultLoadControl.Builder()
                .setBufferDurationsMs(1200, 3500, 400, 800)
                .build()
            ExoPlayer.Builder(context)
                .setMediaSourceFactory(DefaultMediaSourceFactory(httpFactory))
                .setLoadControl(loadControl)
                .build()
                .apply {
                    setMediaItem(MediaItem.fromUri(webPreviewUrl))
                    repeatMode = Player.REPEAT_MODE_ALL
                    volume = 0f
                    playWhenReady = true
                    prepare()
                }
        }.getOrNull()
        if (created == null) {
            webVideoError = true
        }
        webPlayer = created
    }

    DisposableEffect(webPlayer) {
        val player = webPlayer
        if (player != null) {
            val listener = object : Player.Listener {
                override fun onRenderedFirstFrame() {
                    hasRenderedWebFrame = true
                    webVideoError = false
                }

                override fun onPlayerError(error: PlaybackException) {
                    webVideoError = true
                }
            }
            player.addListener(listener)
            onDispose {
                runCatching {
                    player.removeListener(listener)
                    player.playWhenReady = false
                    player.clearVideoSurface()
                    player.release()
                }
            }
        } else {
            onDispose {}
        }
    }

    // Smooth GPU motion loop on both cards (subtle ambient motion) and full drawer inspection
    val infinite = rememberInfiniteTransition(label = "tpl_gpu_motion_${preset.id}")
    val animPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isLarge) 2800 else 3600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "tpl_motion_phase"
    )

    val motionScale = when (preset.motionPresetId) {
        "ZOOM_IN_FOCUS" -> 1.0f + (if (isLarge) 0.18f else 0.11f) * animPhase
        "ZOOM_OUT_REVEAL" -> (if (isLarge) 1.20f else 1.13f) - (if (isLarge) 0.18f else 0.11f) * animPhase
        "SPRING_POP" -> 0.95f + 0.09f * sin(animPhase * PI).toFloat()
        "PULSE_SPOTLIGHT" -> 1.01f + 0.08f * abs(sin(animPhase * PI * 2.0)).toFloat()
        else -> 1.03f + (if (isLarge) 0.10f else 0.06f) * animPhase
    }
    val motionShiftX = when (preset.motionPresetId) {
        "PAN_LEFT" -> (0.5f - animPhase) * (if (isLarge) 20f else 10f)
        "KEN_BURNS" -> (animPhase - 0.5f) * (if (isLarge) 12f else 6f)
        else -> 0f
    }
    val motionRotation = when (preset.motionPresetId) {
        "TILT_FLOAT" -> (animPhase - 0.5f) * (if (isLarge) 4.0f else 2.2f)
        else -> 0f
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(KimoDesign.colors.mediaStageBackground)
            .border(1.dp, style.primary.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
    ) {
        // Real user media preview OR GPU-graded onboarding photography (immediate + offline/buffering fallback)
        com.kimo.design.components.KimoGpuFilteredPreviewFrame(
            gradeSpec = gradeSpec,
            contentDescription = preset.name,
            previewModel = previewModel,
            accentHintColor = style.primary,
            fallbackDrawableRes = com.kimo.design.components.resolveOnboardingPreviewDrawable(abs(preset.id.hashCode())),
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = motionScale
                    scaleY = motionScale
                    translationX = motionShiftX
                    rotationZ = motionRotation
                }
        )

        // Live streaming web video footage layered cleanly without TextureView matrix transforms
        val activePlayer = webPlayer
        if (activePlayer != null && !webVideoError) {
            PlayerSurface(
                player = activePlayer,
                surfaceType = SURFACE_TYPE_TEXTURE_VIEW,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = if (hasRenderedWebFrame) 1f else 0f
                    }
            )
        }

        // Subtle animated cinematic scrim + kinetic motion framing lines
        Canvas(modifier = Modifier.fillMaxSize()) {
            val pad = if (isLarge) 14.dp.toPx() else 8.dp.toPx()
            val cornerLen = if (isLarge) 16.dp.toPx() else 10.dp.toPx()
            val strokeW = 1.4.dp.toPx()
            val bracketAlpha = 0.28f + 0.35f * animPhase
            val bracketColor = Color.White.copy(alpha = bracketAlpha)
            drawLine(bracketColor, Offset(pad, pad), Offset(pad + cornerLen, pad), strokeWidth = strokeW)
            drawLine(bracketColor, Offset(pad, pad), Offset(pad, pad + cornerLen), strokeWidth = strokeW)
            drawLine(
                bracketColor,
                Offset(size.width - pad, size.height - pad),
                Offset(size.width - pad - cornerLen, size.height - pad),
                strokeWidth = strokeW
            )
            drawLine(
                bracketColor,
                Offset(size.width - pad, size.height - pad),
                Offset(size.width - pad, size.height - pad - cornerLen),
                strokeWidth = strokeW
            )
        }

        // Subtle studio bottom scrim for legible headline & live caption preview
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.22f),
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.80f)
                        )
                    )
                )
        )

        // Clean format badge in top-start
        Surface(
            shape = CircleShape,
            color = Color.Black.copy(alpha = 0.62f),
            border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.22f)),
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

        // Live footage status badge top-end
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp)
        ) {
            if (hasRenderedWebFrame && !webVideoError) {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.56f)
                ) {
                    Text(
                        text = "LIVE",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = style.primary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(style.primary))
            Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.85f)))
        }

        // Applied Template Kinetic Title + Animated Word-Highlight Caption Preview at Bottom
        val headlineOffsetY = (1f - animPhase) * (if (isLarge) 6f else 3f)
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(10.dp)
                .graphicsLayer { translationY = headlineOffsetY },
            verticalArrangement = Arrangement.spacedBy(3.dp)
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
            if (isLarge) {
                val words = remember(preset.id) { style.captionWords.take(3) }
                val activeWordIdx = ((animPhase * words.size).toInt()).coerceIn(0, (words.size - 1).coerceAtLeast(0))
                Text(
                    text = buildAnnotatedString {
                        words.forEachIndexed { idx, word ->
                            if (idx > 0) append(" • ")
                            withStyle(
                                SpanStyle(
                                    color = if (idx == activeWordIdx) style.accent else Color.White.copy(alpha = 0.72f),
                                    fontWeight = if (idx == activeWordIdx) FontWeight.Bold else FontWeight.Medium
                                )
                            ) {
                                append(word)
                            }
                        }
                    },
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun TemplateActiveFilterPill(
    label: String,
    onRemove: () -> Unit
) {
    Surface(
        onClick = onRemove,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(start = 10.dp, end = 6.dp, top = 5.dp, bottom = 5.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 1,
                softWrap = false
            )
            Icon(
                imageVector = AppIcons.Close,
                contentDescription = "Remove $label filter",
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

@Composable
private fun TemplateFilterChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
            }
        ),
        modifier = Modifier
            .defaultMinSize(minHeight = 40.dp)
            .testTag(testTag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

private fun hasActiveNetwork(context: Context): Boolean {
    return runCatching {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }.getOrDefault(false)
}

internal suspend fun probeReachableHttpVideoStream(url: String): Boolean = withContext(Dispatchers.IO) {
    if (!url.startsWith("https://", ignoreCase = true) && !url.startsWith("http://", ignoreCase = true)) {
        return@withContext false
    }
    var conn: HttpURLConnection? = null
    try {
        conn = (URL(url).openConnection() as? HttpURLConnection) ?: return@withContext false
        conn.requestMethod = "HEAD"
        conn.instanceFollowRedirects = true
        conn.connectTimeout = 2500
        conn.readTimeout = 2500
        conn.setRequestProperty("User-Agent", TEMPLATE_PREVIEW_USER_AGENT)
        val code = conn.responseCode
        if (code in 200..299) return@withContext true
        if (code == HttpURLConnection.HTTP_BAD_METHOD) {
            conn.disconnect()
            conn = (URL(url).openConnection() as? HttpURLConnection) ?: return@withContext false
            conn.requestMethod = "GET"
            conn.instanceFollowRedirects = true
            conn.connectTimeout = 2500
            conn.readTimeout = 2500
            conn.setRequestProperty("User-Agent", TEMPLATE_PREVIEW_USER_AGENT)
            conn.setRequestProperty("Range", "bytes=0-1")
            return@withContext conn.responseCode in 200..299
        }
        false
    } catch (_: Throwable) {
        false
    } finally {
        runCatching { conn?.disconnect() }
    }
}

package com.kimo.features.thumbnail

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kimo.core.model.BrandKitSpec
import com.kimo.core.model.EditorProject
import com.kimo.core.thumbnail.ThumbnailFilterKind
import com.kimo.core.thumbnail.ThumbnailLayer
import com.kimo.core.thumbnail.ThumbnailLayerType
import com.kimo.core.thumbnail.ThumbnailPresetSize
import com.kimo.core.thumbnail.ThumbnailSafeZoneGuide
import com.kimo.core.thumbnail.ThumbnailShapeKind
import com.kimo.core.thumbnail.ThumbnailStudioEngine
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.CameraIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.core.ui.icons.MediaIcons
import com.kimo.design.components.KimoColorPaletteRow
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.components.StudioExpressiveButtonGroup
import com.kimo.design.components.StudioExpressiveSwitch
import com.kimo.design.components.StudioIconButton
import com.kimo.design.components.StudioLoadingSpinner
import com.kimo.design.components.StudioPrimaryPillButton
import com.kimo.design.components.StudioSegmentedCapsule
import com.kimo.design.components.StudioSelectableChip
import com.kimo.design.components.StudioSlider
import com.kimo.design.components.StudioSurfaceCard
import com.kimo.design.tokens.KimoSpacing
import com.kimo.features.studio.FontSelectorButtonRow
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID
import kotlin.math.roundToInt

private enum class ThumbEditorSection(val label: String) {
    TEMPLATES("Templates"),
    LAYERS("Layers"),
    STYLE("Edit Layer"),
    CANVAS("Canvas & Save")
}

private val THUMB_COLOR_SWATCHES = listOf(
    0xFFFFFFFFL,
    0xFF0A0B0EL,
    0xFFFFD60AL,
    0xFFFF4D6DL,
    0xFF38BDF8L,
    0xFF34D399L,
    0xFFA78BFAL,
    0xFFFB923CL
)

@Composable
fun ThumbnailStudioScreen(
    project: EditorProject?,
    defaultBrandKit: BrandKitSpec = BrandKitSpec(),
    initialPlayheadUs: Long = 0L,
    hapticsEnabled: Boolean = true,
    onCaptureTimelineFrame: suspend (EditorProject, Long) -> String?,
    onSuggestCoverHooks: (suspend (EditorProject) -> List<String>)? = null,
    onSaveThumbnailResult: (projectId: String, filePath: String, isExportThumbnail: Boolean) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val activeBrandKit = remember(project?.brandKit, defaultBrandKit) {
        val kit = project?.brandKit
        if (kit == null || kit == BrandKitSpec()) defaultBrandKit else kit
    }
    val autoVideoAspect = remember(project?.id, project?.aspectRatio, project?.width, project?.height, project?.assets) {
        ThumbnailStudioEngine.resolveVideoAutoAspect(project)
    }

    // Defaults to AUTO_VIDEO so cover aspect automatically matches the video's orientation/dimensions
    var selectedPresetSize by rememberSaveable { mutableStateOf(ThumbnailPresetSize.AUTO_VIDEO) }
    var customWidth by rememberSaveable { mutableIntStateOf(autoVideoAspect.width) }
    var customHeight by rememberSaveable { mutableIntStateOf(autoVideoAspect.height) }
    var saveAsExportCover by rememberSaveable { mutableStateOf(true) }
    var alsoSaveToGallery by rememberSaveable { mutableStateOf(false) }
    var includeBrandWatermark by rememberSaveable {
        mutableStateOf(activeBrandKit.watermarkEnabled && !activeBrandKit.logoAssetId.isNullOrBlank())
    }
    var safeZoneGuide by rememberSaveable { mutableStateOf(ThumbnailSafeZoneGuide.NONE) }

    var bgStartHex by rememberSaveable { mutableLongStateOf(0xFF141E30) }
    var bgEndHex by rememberSaveable { mutableLongStateOf(0xFF243B55) }
    var backgroundImagePath by rememberSaveable { mutableStateOf<String?>(null) }
    var backgroundFilter by rememberSaveable { mutableStateOf(ThumbnailFilterKind.NONE) }
    var bgBrightness by rememberSaveable { mutableFloatStateOf(0f) }
    var bgContrast by rememberSaveable { mutableFloatStateOf(1f) }
    var bgVignette by rememberSaveable { mutableFloatStateOf(0.24f) }

    val layers = remember {
        mutableStateListOf(
            ThumbnailLayer(
                type = ThumbnailLayerType.STICKER,
                label = "Badge",
                normX = 0.28f,
                normY = 0.22f,
                text = project?.creationMode?.name?.replace('_', ' ') ?: "NEW VIDEO",
                fontKey = activeBrandKit.fontKey,
                accentColorHex = activeBrandKit.primaryColorHex,
                textColorHex = 0xFF0A0A0E
            ),
            ThumbnailLayer(
                type = ThumbnailLayerType.TEXT,
                label = "Headline",
                normX = 0.50f,
                normY = 0.72f,
                text = (project?.coverTitle?.takeIf { it.isNotBlank() } ?: project?.name ?: "KIMO STUDIO")
                    .uppercase()
                    .take(28),
                fontKey = activeBrandKit.fontKey,
                textColorHex = 0xFFFFFFFF,
                accentColorHex = activeBrandKit.primaryColorHex
            )
        )
    }
    var selectedLayerId by remember { mutableStateOf<String?>(layers.lastOrNull()?.id) }
    var activeSection by rememberSaveable { mutableStateOf(ThumbEditorSection.TEMPLATES) }
    var isRendering by remember { mutableStateOf(false) }
    var isProcessingAi by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var aiHookSuggestions by remember { mutableStateOf<List<String>>(emptyList()) }

    // Undo / Redo snapshots for non-destructive multi-layer editing
    val undoStack = remember { mutableStateListOf<List<ThumbnailLayer>>() }
    val redoStack = remember { mutableStateListOf<List<ThumbnailLayer>>() }
    fun recordUndoSnapshot() {
        undoStack.add(layers.toList())
        if (undoStack.size > 24) undoStack.removeAt(0)
        redoStack.clear()
    }

    // Auto-load existing project cover or capture live video frame on launch
    LaunchedEffect(project?.id) {
        val target = project ?: return@LaunchedEffect
        if (backgroundImagePath.isNullOrBlank()) {
            val existingCover = target.exportThumbnailPath?.takeIf { File(it).exists() }
                ?: target.projectThumbnailPath?.takeIf { File(it).exists() }
            if (existingCover != null) {
                backgroundImagePath = existingCover
            } else {
                val captured = onCaptureTimelineFrame(target, initialPlayheadUs)
                if (!captured.isNullOrBlank()) {
                    backgroundImagePath = captured
                }
            }
        }
    }

    var pendingPhotoTargetMode by remember { mutableStateOf("background") } // background | image | cutout
    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val path = ThumbnailStudioEngine.importUserImageToTempFile(context, uri)
                if (path != null) {
                    when (pendingPhotoTargetMode) {
                        "background" -> backgroundImagePath = path
                        "cutout" -> {
                            isProcessingAi = true
                            statusBanner = "Extracting ML Kit subject cutout…"
                            val (cutoutPath, isRealAlpha) = ThumbnailStudioEngine.extractRealSubjectCutoutToFile(context, path)
                            isProcessingAi = false
                            recordUndoSnapshot()
                            val newLayer = ThumbnailLayer(
                                type = ThumbnailLayerType.CUTOUT_SUBJECT,
                                label = if (isRealAlpha) "AI Cutout" else "Subject Cutout",
                                normX = 0.68f,
                                normY = 0.54f,
                                imagePath = cutoutPath,
                                accentColorHex = activeBrandKit.primaryColorHex,
                                strokeEnabled = true,
                                hasRealCutoutAlpha = isRealAlpha
                            )
                            layers.add(newLayer)
                            selectedLayerId = newLayer.id
                            statusBanner = if (isRealAlpha) {
                                "Real AI subject cutout added! Move Headline behind it in Layers."
                            } else {
                                "Subject cutout added with rim highlight."
                            }
                        }
                        else -> {
                            recordUndoSnapshot()
                            val newLayer = ThumbnailLayer(
                                type = ThumbnailLayerType.IMAGE,
                                label = "Photo",
                                normX = 0.68f,
                                normY = 0.48f,
                                imagePath = path
                            )
                            layers.add(newLayer)
                            selectedLayerId = newLayer.id
                        }
                    }
                }
            }
        }
    }

    val canvasW = when (selectedPresetSize) {
        ThumbnailPresetSize.AUTO_VIDEO -> autoVideoAspect.width
        ThumbnailPresetSize.CUSTOM -> customWidth
        else -> selectedPresetSize.width
    }
    val canvasH = when (selectedPresetSize) {
        ThumbnailPresetSize.AUTO_VIDEO -> autoVideoAspect.height
        ThumbnailPresetSize.CUSTOM -> customHeight
        else -> selectedPresetSize.height
    }
    val aspect = (canvasW.toFloat() / canvasH.coerceAtLeast(1)).coerceIn(0.45f, 2.2f)
    val swatchesWithBrand = remember(activeBrandKit.primaryColorHex, activeBrandKit.secondaryColorHex) {
        (listOf(activeBrandKit.primaryColorHex, activeBrandKit.secondaryColorHex) + THUMB_COLOR_SWATCHES)
            .distinctBy { it and 0x00FFFFFFL }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(padding)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = KimoSpacing.md)
        ) {
            // Top Bar with Back, Auto-Aspect subtitle, Undo/Redo, and Save Cover
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    StudioIconButton(
                        icon = AppIcons.Back,
                        contentDescription = "Back",
                        onClick = onBack,
                        hapticsEnabled = hapticsEnabled,
                        testTag = "thumb_studio_back"
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Thumbnail Studio",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1
                        )
                        Text(
                            text = if (selectedPresetSize == ThumbnailPresetSize.AUTO_VIDEO) {
                                "Auto ${autoVideoAspect.aspectLabel} • ${canvasW}×${canvasH}"
                            } else {
                                "${selectedPresetSize.label} • ${canvasW}×${canvasH}"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("thumb_studio_aspect_label")
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    StudioIconButton(
                        icon = EditorIcons.Undo,
                        contentDescription = "Undo layer edit",
                        enabled = undoStack.isNotEmpty(),
                        onClick = {
                            if (undoStack.isNotEmpty()) {
                                redoStack.add(layers.toList())
                                val prev = undoStack.removeAt(undoStack.lastIndex)
                                layers.clear()
                                layers.addAll(prev)
                                selectedLayerId = layers.lastOrNull()?.id
                            }
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "thumb_studio_undo_btn"
                    )
                    StudioIconButton(
                        icon = EditorIcons.Redo,
                        contentDescription = "Redo layer edit",
                        enabled = redoStack.isNotEmpty(),
                        onClick = {
                            if (redoStack.isNotEmpty()) {
                                undoStack.add(layers.toList())
                                val next = redoStack.removeAt(redoStack.lastIndex)
                                layers.clear()
                                layers.addAll(next)
                                selectedLayerId = layers.lastOrNull()?.id
                            }
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "thumb_studio_redo_btn"
                    )

                    if (isRendering) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.primary)
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                                .testTag("thumb_studio_save_button")
                        ) {
                            StudioLoadingSpinner(
                                size = 15.dp,
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Text(
                                text = "Saving…",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    } else {
                        StudioPrimaryPillButton(
                            text = "Save",
                            leadingIcon = AppIcons.Check,
                            enabled = project != null,
                            onClick = {
                                val targetProject = project ?: return@StudioPrimaryPillButton
                                isRendering = true
                                statusBanner = null
                                scope.launch {
                                    val savedPath = ThumbnailStudioEngine.renderAndSaveThumbnail(
                                        context = context,
                                        projectId = targetProject.id,
                                        isExportThumbnail = saveAsExportCover,
                                        width = canvasW,
                                        height = canvasH,
                                        bgStartHex = bgStartHex,
                                        bgEndHex = bgEndHex,
                                        backgroundImagePath = backgroundImagePath,
                                        backgroundFilter = backgroundFilter,
                                        layers = layers.toList(),
                                        bgBrightness = bgBrightness,
                                        bgContrast = bgContrast,
                                        bgVignette = bgVignette,
                                        brandKitWatermark = if (includeBrandWatermark) activeBrandKit else null,
                                        alsoSaveToGallery = alsoSaveToGallery
                                    )
                                    isRendering = false
                                    if (savedPath != null) {
                                        onSaveThumbnailResult(targetProject.id, savedPath, saveAsExportCover)
                                        statusBanner = when {
                                            alsoSaveToGallery -> "Saved HD Cover + Exported to Pictures/Kimo Covers!"
                                            saveAsExportCover -> "Saved high-res Video Export Cover!"
                                            else -> "Updated Project Card Thumbnail!"
                                        }
                                    } else {
                                        statusBanner = "Could not render thumbnail."
                                    }
                                }
                            },
                            testTag = "thumb_studio_save_button"
                        )
                    }
                }
            }

            statusBanner?.takeIf { it.isNotBlank() }?.let { banner ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp)
                ) {
                    Text(
                        text = banner,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }

            // Interactive Pinch/Rotate/Drag Thumbnail Canvas Stage
            ThumbnailStudioCanvasStage(
                aspect = aspect,
                bgStartHex = bgStartHex,
                bgEndHex = bgEndHex,
                backgroundImagePath = backgroundImagePath,
                backgroundFilter = backgroundFilter,
                bgBrightness = bgBrightness,
                bgContrast = bgContrast,
                bgVignette = bgVignette,
                layers = layers,
                selectedLayerId = selectedLayerId,
                safeZoneGuide = safeZoneGuide,
                brandKit = activeBrandKit,
                includeBrandWatermark = includeBrandWatermark,
                onSelectLayer = { selectedLayerId = it },
                onTransformLayer = { layerId, nx, ny, nScale, nRot ->
                    val idx = layers.indexOfFirst { it.id == layerId }
                    if (idx >= 0) {
                        layers[idx] = layers[idx].copy(
                            normX = nx,
                            normY = ny,
                            scale = nScale,
                            rotationDeg = nRot
                        )
                    }
                }
            )

            Spacer(modifier = Modifier.height(8.dp))

            StudioSegmentedCapsule(
                items = ThumbEditorSection.entries,
                selectedItem = activeSection,
                labelFor = { it.label },
                onSelect = { activeSection = it },
                hapticsEnabled = hapticsEnabled,
                testTagFor = { "thumb_section_${it.name.lowercase()}" }
            )

            Spacer(modifier = Modifier.height(8.dp))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when (activeSection) {
                    ThumbEditorSection.TEMPLATES -> {
                        // Quick Actions: Apply Brand Kit + Gemini AI Cover Hooks
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StudioBorderlessButton(
                                text = "Apply Brand Kit",
                                leadingIcon = EditorIcons.ColorPalette,
                                onClick = {
                                    recordUndoSnapshot()
                                    for (i in layers.indices) {
                                        val l = layers[i]
                                        layers[i] = when (l.type) {
                                            ThumbnailLayerType.TEXT -> l.copy(
                                                fontKey = activeBrandKit.fontKey,
                                                accentColorHex = activeBrandKit.primaryColorHex
                                            )
                                            ThumbnailLayerType.STICKER -> l.copy(
                                                fontKey = activeBrandKit.fontKey,
                                                accentColorHex = activeBrandKit.primaryColorHex
                                            )
                                            else -> l.copy(accentColorHex = activeBrandKit.secondaryColorHex)
                                        }
                                    }
                                    includeBrandWatermark = activeBrandKit.watermarkEnabled && !activeBrandKit.logoAssetId.isNullOrBlank()
                                    statusBanner = "Applied ${activeBrandKit.brandName} colors & font to cover!"
                                },
                                hapticsEnabled = hapticsEnabled,
                                testTag = "thumb_apply_brand_kit_btn"
                            )
                            if (onSuggestCoverHooks != null && project != null) {
                                StudioBorderlessButton(
                                    text = if (isProcessingAi) "Thinking…" else "AI Hook Ideas",
                                    leadingIcon = AppIcons.Sparkle,
                                    enabled = !isProcessingAi,
                                    onClick = {
                                        isProcessingAi = true
                                        scope.launch {
                                            val ideas = runCatching { onSuggestCoverHooks(project) }
                                                .getOrDefault(emptyList())
                                            isProcessingAi = false
                                            aiHookSuggestions = ideas
                                            if (ideas.isEmpty()) {
                                                statusBanner = "Could not fetch AI hook ideas right now."
                                            }
                                        }
                                    },
                                    hapticsEnabled = hapticsEnabled,
                                    testTag = "thumb_ai_hooks_btn"
                                )
                            }
                        }

                        if (aiHookSuggestions.isNotEmpty()) {
                            Text("Gemini AI Cover Hooks (tap to apply)", style = MaterialTheme.typography.labelMedium)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                aiHookSuggestions.forEachIndexed { idx, hook ->
                                    StudioSelectableChip(
                                        label = hook,
                                        selected = false,
                                        onClick = {
                                            recordUndoSnapshot()
                                            val textIdx = layers.indexOfFirst { it.id == selectedLayerId && it.type == ThumbnailLayerType.TEXT }
                                                .takeIf { it >= 0 }
                                                ?: layers.indexOfFirst { it.type == ThumbnailLayerType.TEXT }
                                            if (textIdx >= 0) {
                                                layers[textIdx] = layers[textIdx].copy(text = hook)
                                                selectedLayerId = layers[textIdx].id
                                            } else {
                                                val l = ThumbnailLayer(
                                                    type = ThumbnailLayerType.TEXT,
                                                    label = "AI Hook",
                                                    normX = 0.5f,
                                                    normY = 0.72f,
                                                    text = hook,
                                                    fontKey = activeBrandKit.fontKey
                                                )
                                                layers.add(l)
                                                selectedLayerId = l.id
                                            }
                                        },
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "thumb_ai_hook_chip_$idx"
                                    )
                                }
                            }
                        }

                        Text("Starter Templates", style = MaterialTheme.typography.titleSmall)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ThumbnailStudioEngine.templates.forEach { tpl ->
                                Surface(
                                    onClick = {
                                        recordUndoSnapshot()
                                        bgStartHex = tpl.bgStartHex
                                        bgEndHex = tpl.bgEndHex
                                        layers.clear()
                                        layers.add(
                                            ThumbnailLayer(
                                                type = ThumbnailLayerType.STICKER,
                                                label = "Badge",
                                                normX = 0.28f,
                                                normY = 0.22f,
                                                text = tpl.badgeSample,
                                                fontKey = tpl.fontKey,
                                                accentColorHex = tpl.accentHex,
                                                textColorHex = 0xFF0A0A0E
                                            )
                                        )
                                        layers.add(
                                            ThumbnailLayer(
                                                type = ThumbnailLayerType.TEXT,
                                                label = "Headline",
                                                normX = 0.50f,
                                                normY = 0.72f,
                                                text = tpl.titleSample,
                                                fontKey = tpl.fontKey,
                                                textColorHex = tpl.textHex,
                                                accentColorHex = tpl.accentHex
                                            )
                                        )
                                        selectedLayerId = layers.last().id
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                                    modifier = Modifier.width(134.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .background(Color(tpl.bgStartHex))
                                            .border(1.dp, Color(tpl.bgEndHex).copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                                            .padding(10.dp)
                                    ) {
                                        Column {
                                            Text(
                                                text = tpl.name,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = Color(tpl.accentHex),
                                                fontWeight = FontWeight.Bold
                                            )
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = tpl.titleSample,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color(tpl.textHex),
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    ThumbEditorSection.LAYERS -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StudioBorderlessButton(
                                text = "Capture Frame",
                                leadingIcon = CameraIcons.Camera,
                                onClick = {
                                    val target = project ?: return@StudioBorderlessButton
                                    scope.launch {
                                        val framePath = onCaptureTimelineFrame(target, initialPlayheadUs)
                                        if (framePath != null) {
                                            backgroundImagePath = framePath
                                            statusBanner = "Captured timeline frame into cover background."
                                        } else {
                                            statusBanner = "No video/image frame found on timeline."
                                        }
                                    }
                                },
                                hapticsEnabled = hapticsEnabled,
                                testTag = "thumb_capture_frame_btn"
                            )
                            StudioBorderlessButton(
                                text = "AI Cutout Frame",
                                leadingIcon = AppIcons.Sparkle,
                                enabled = !isProcessingAi && !backgroundImagePath.isNullOrBlank(),
                                onClick = {
                                    val src = backgroundImagePath ?: return@StudioBorderlessButton
                                    isProcessingAi = true
                                    statusBanner = "Extracting ML Kit subject cutout from frame…"
                                    scope.launch {
                                        val (cutoutPath, isReal) = ThumbnailStudioEngine.extractRealSubjectCutoutToFile(context, src)
                                        isProcessingAi = false
                                        recordUndoSnapshot()
                                        val layer = ThumbnailLayer(
                                            type = ThumbnailLayerType.CUTOUT_SUBJECT,
                                            label = if (isReal) "AI Frame Cutout" else "Subject Cutout",
                                            normX = 0.50f,
                                            normY = 0.56f,
                                            scale = 1.15f,
                                            imagePath = cutoutPath,
                                            accentColorHex = activeBrandKit.primaryColorHex,
                                            strokeEnabled = true,
                                            hasRealCutoutAlpha = isReal
                                        )
                                        layers.add(layer)
                                        selectedLayerId = layer.id
                                        statusBanner = if (isReal) "AI Cutout added on top — text layers below sit behind the subject!" else "Subject cutout added."
                                    }
                                },
                                hapticsEnabled = hapticsEnabled,
                                testTag = "thumb_cutout_current_frame_btn"
                            )
                            StudioBorderlessButton(
                                text = "Bg Photo",
                                leadingIcon = MediaIcons.Gallery,
                                onClick = {
                                    pendingPhotoTargetMode = "background"
                                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                                hapticsEnabled = hapticsEnabled
                            )
                            StudioBorderlessButton(
                                text = "Cutout Photo",
                                leadingIcon = CameraIcons.FaceRetouch,
                                onClick = {
                                    pendingPhotoTargetMode = "cutout"
                                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                                hapticsEnabled = hapticsEnabled,
                                testTag = "thumb_add_cutout_btn"
                            )
                            StudioBorderlessButton(
                                text = "+ Text",
                                leadingIcon = EditorIcons.Text,
                                onClick = {
                                    recordUndoSnapshot()
                                    val l = ThumbnailLayer(
                                        type = ThumbnailLayerType.TEXT,
                                        label = "Text ${layers.size + 1}",
                                        normX = 0.50f,
                                        normY = 0.45f,
                                        text = "NEW HEADLINE",
                                        fontKey = activeBrandKit.fontKey,
                                        accentColorHex = activeBrandKit.primaryColorHex
                                    )
                                    layers.add(l)
                                    selectedLayerId = l.id
                                    activeSection = ThumbEditorSection.STYLE
                                },
                                hapticsEnabled = hapticsEnabled,
                                testTag = "thumb_add_text_btn"
                            )
                            StudioBorderlessButton(
                                text = "+ Badge",
                                leadingIcon = AppIcons.Sparkle,
                                onClick = {
                                    recordUndoSnapshot()
                                    val l = ThumbnailLayer(
                                        type = ThumbnailLayerType.STICKER,
                                        label = "Badge ${layers.size + 1}",
                                        normX = 0.30f,
                                        normY = 0.25f,
                                        text = "NEW",
                                        fontKey = activeBrandKit.fontKey,
                                        accentColorHex = activeBrandKit.primaryColorHex,
                                        textColorHex = 0xFF0A0A0E
                                    )
                                    layers.add(l)
                                    selectedLayerId = l.id
                                    activeSection = ThumbEditorSection.STYLE
                                },
                                hapticsEnabled = hapticsEnabled
                            )
                            StudioBorderlessButton(
                                text = "+ Shape",
                                leadingIcon = AppIcons.Category,
                                onClick = {
                                    recordUndoSnapshot()
                                    val l = ThumbnailLayer(
                                        type = ThumbnailLayerType.SHAPE,
                                        label = "Arrow",
                                        normX = 0.65f,
                                        normY = 0.35f,
                                        accentColorHex = activeBrandKit.primaryColorHex,
                                        shapeKind = ThumbnailShapeKind.ARROW_RIGHT
                                    )
                                    layers.add(l)
                                    selectedLayerId = l.id
                                    activeSection = ThumbEditorSection.STYLE
                                },
                                hapticsEnabled = hapticsEnabled
                            )
                            if (!activeBrandKit.logoAssetId.isNullOrBlank() && File(activeBrandKit.logoAssetId).exists()) {
                                StudioBorderlessButton(
                                    text = "+ Brand Logo",
                                    leadingIcon = EditorIcons.ColorPalette,
                                    onClick = {
                                        recordUndoSnapshot()
                                        val l = ThumbnailLayer(
                                            type = ThumbnailLayerType.IMAGE,
                                            label = "Brand Logo",
                                            normX = 0.84f,
                                            normY = 0.18f,
                                            scale = 0.65f,
                                            imagePath = activeBrandKit.logoAssetId,
                                            strokeEnabled = false
                                        )
                                        layers.add(l)
                                        selectedLayerId = l.id
                                    },
                                    hapticsEnabled = hapticsEnabled,
                                    testTag = "thumb_add_brand_logo_btn"
                                )
                            }
                        }

                        // Layer stack (top-most rendered last in list, shown top-to-bottom for intuitive Photoshop/Canva ordering)
                        layers.indices.reversed().forEach { idx ->
                            val l = layers[idx]
                            StudioSurfaceCard(
                                onClick = { selectedLayerId = l.id },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${l.type.label}: ${l.text.ifBlank { l.label }}",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = if (l.id == selectedLayerId) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = buildString {
                                                append("Scale ${(l.scale * 100f).roundToInt()}%")
                                                if (!l.visible) append(" • Hidden")
                                                if (l.locked) append(" • Locked")
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        // Move Forward (closer to front = higher index)
                                        StudioIconButton(
                                            icon = AppIcons.ArrowUp,
                                            contentDescription = "Bring layer forward",
                                            enabled = idx < layers.lastIndex,
                                            onClick = {
                                                if (idx < layers.lastIndex) {
                                                    recordUndoSnapshot()
                                                    val item = layers.removeAt(idx)
                                                    layers.add(idx + 1, item)
                                                }
                                            },
                                            testTag = "thumb_layer_up_$idx"
                                        )
                                        // Move Backward (closer to background = lower index)
                                        StudioIconButton(
                                            icon = AppIcons.ArrowDown,
                                            contentDescription = "Send layer backward",
                                            enabled = idx > 0,
                                            onClick = {
                                                if (idx > 0) {
                                                    recordUndoSnapshot()
                                                    val item = layers.removeAt(idx)
                                                    layers.add(idx - 1, item)
                                                }
                                            },
                                            testTag = "thumb_layer_down_$idx"
                                        )
                                        StudioIconButton(
                                            icon = AppIcons.Copy,
                                            contentDescription = "Duplicate layer",
                                            onClick = {
                                                recordUndoSnapshot()
                                                val copy = l.copy(
                                                    id = "tl_${UUID.randomUUID().toString().take(8)}",
                                                    normX = (l.normX + 0.05f).coerceAtMost(0.92f),
                                                    normY = (l.normY + 0.05f).coerceAtMost(0.92f),
                                                    locked = false
                                                )
                                                layers.add(idx + 1, copy)
                                                selectedLayerId = copy.id
                                            }
                                        )
                                        StudioIconButton(
                                            icon = AppIcons.Delete,
                                            contentDescription = "Delete layer",
                                            tint = MaterialTheme.colorScheme.error,
                                            onClick = {
                                                recordUndoSnapshot()
                                                layers.removeAt(idx)
                                                if (selectedLayerId == l.id) selectedLayerId = layers.lastOrNull()?.id
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    ThumbEditorSection.STYLE -> {
                        val selIdx = layers.indexOfFirst { it.id == selectedLayerId }
                        val sel = layers.getOrNull(selIdx)
                        if (sel == null) {
                            Text(
                                text = "Tap a layer on the canvas to customize typography, color, outline, shadow, scale, and filter.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                                if (sel.type == ThumbnailLayerType.TEXT || sel.type == ThumbnailLayerType.STICKER) {
                                    OutlinedTextField(
                                        value = sel.text,
                                        onValueChange = { layers[selIdx] = sel.copy(text = it) },
                                        label = { Text("Text Content") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    FontSelectorButtonRow(
                                        selectedFontKey = sel.fontKey,
                                        hapticsEnabled = hapticsEnabled,
                                        label = "Layer Font",
                                        sampleText = sel.text.ifBlank { "HEADLINE" },
                                        onSelectFontKey = { nextFont ->
                                            recordUndoSnapshot()
                                            layers[selIdx] = sel.copy(fontKey = nextFont)
                                        },
                                        testTagPrefix = "thumb_layer_font"
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    KimoColorPaletteRow(
                                        label = if (sel.type == ThumbnailLayerType.TEXT) "Text Color" else "Badge Color",
                                        swatches = swatchesWithBrand,
                                        selectedHex = if (sel.type == ThumbnailLayerType.TEXT) sel.textColorHex else sel.accentColorHex,
                                        onSelectHex = { hex ->
                                            layers[selIdx] = if (sel.type == ThumbnailLayerType.TEXT) {
                                                sel.copy(textColorHex = hex)
                                            } else {
                                                sel.copy(accentColorHex = hex)
                                            }
                                        },
                                        hapticsEnabled = hapticsEnabled,
                                        testTagPrefix = "thumb_layer_color"
                                    )
                                }
                                if (sel.type == ThumbnailLayerType.SHAPE) {
                                    StudioExpressiveButtonGroup(
                                        items = ThumbnailShapeKind.entries,
                                        selectedItem = sel.shapeKind,
                                        labelFor = { it.label },
                                        onSelect = { layers[selIdx] = sel.copy(shapeKind = it) },
                                        hapticsEnabled = hapticsEnabled
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    KimoColorPaletteRow(
                                        label = "Shape Accent",
                                        swatches = swatchesWithBrand,
                                        selectedHex = sel.accentColorHex,
                                        onSelectHex = { layers[selIdx] = sel.copy(accentColorHex = it) },
                                        hapticsEnabled = hapticsEnabled,
                                        testTagPrefix = "thumb_shape_color"
                                    )
                                }
                                if (sel.type == ThumbnailLayerType.IMAGE || sel.type == ThumbnailLayerType.CUTOUT_SUBJECT) {
                                    StudioExpressiveButtonGroup(
                                        items = ThumbnailFilterKind.entries,
                                        selectedItem = sel.filterKind,
                                        labelFor = { it.label },
                                        onSelect = { layers[selIdx] = sel.copy(filterKind = it) },
                                        hapticsEnabled = hapticsEnabled
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    KimoColorPaletteRow(
                                        label = "Outline Rim Color",
                                        swatches = swatchesWithBrand,
                                        selectedHex = sel.accentColorHex,
                                        onSelectHex = { layers[selIdx] = sel.copy(accentColorHex = it) },
                                        hapticsEnabled = hapticsEnabled,
                                        testTagPrefix = "thumb_rim_color"
                                    )
                                }

                                StudioSlider(
                                    label = "Scale",
                                    valueText = "${(sel.scale * 100f).roundToInt()}%",
                                    value = sel.scale,
                                    onValueChange = { layers[selIdx] = sel.copy(scale = it) },
                                    valueRange = 0.35f..2.8f,
                                    compact = true,
                                    hapticsEnabled = hapticsEnabled,
                                    testTag = "thumb_layer_scale_slider"
                                )
                                StudioSlider(
                                    label = "Rotation",
                                    valueText = "${sel.rotationDeg.roundToInt()}°",
                                    value = sel.rotationDeg,
                                    onValueChange = { layers[selIdx] = sel.copy(rotationDeg = it) },
                                    valueRange = -180f..180f,
                                    compact = true,
                                    hapticsEnabled = hapticsEnabled,
                                    testTag = "thumb_layer_rotation_slider"
                                )
                                StudioSlider(
                                    label = "Opacity",
                                    valueText = "${(sel.opacity * 100f).roundToInt()}%",
                                    value = sel.opacity,
                                    onValueChange = { layers[selIdx] = sel.copy(opacity = it) },
                                    valueRange = 0.1f..1f,
                                    compact = true,
                                    hapticsEnabled = hapticsEnabled,
                                    testTag = "thumb_layer_opacity_slider"
                                )
                                LayerToggleRow(
                                    label = "Outline / Rim Glow",
                                    checked = sel.strokeEnabled,
                                    onCheckedChange = { layers[selIdx] = sel.copy(strokeEnabled = it) },
                                    hapticsEnabled = hapticsEnabled,
                                    testTag = "thumb_layer_stroke_switch"
                                )
                                LayerToggleRow(
                                    label = "Drop Shadow",
                                    checked = sel.shadowEnabled,
                                    onCheckedChange = { layers[selIdx] = sel.copy(shadowEnabled = it) },
                                    hapticsEnabled = hapticsEnabled,
                                    testTag = "thumb_layer_shadow_switch"
                                )
                                LayerToggleRow(
                                    label = "Visible",
                                    checked = sel.visible,
                                    onCheckedChange = { layers[selIdx] = sel.copy(visible = it) },
                                    hapticsEnabled = hapticsEnabled,
                                    testTag = "thumb_layer_visible_switch"
                                )
                                LayerToggleRow(
                                    label = "Lock Position",
                                    checked = sel.locked,
                                    onCheckedChange = { layers[selIdx] = sel.copy(locked = it) },
                                    hapticsEnabled = hapticsEnabled,
                                    testTag = "thumb_layer_lock_switch"
                                )
                            }
                        }
                    }

                    ThumbEditorSection.CANVAS -> {
                        StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                            Text("Canvas Aspect (Auto-Matches Video)", style = MaterialTheme.typography.titleSmall)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ThumbnailPresetSize.entries.forEach { sizePreset ->
                                    val label = if (sizePreset == ThumbnailPresetSize.AUTO_VIDEO) {
                                        "Auto (${autoVideoAspect.aspectLabel})"
                                    } else {
                                        sizePreset.label
                                    }
                                    StudioSelectableChip(
                                        label = label,
                                        selected = selectedPresetSize == sizePreset,
                                        onClick = { selectedPresetSize = sizePreset },
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "thumb_aspect_${sizePreset.name.lowercase()}"
                                    )
                                }
                            }

                            if (selectedPresetSize == ThumbnailPresetSize.CUSTOM) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = customWidth.toString(),
                                        onValueChange = { customWidth = it.toIntOrNull()?.coerceIn(320, 2160) ?: customWidth },
                                        label = { Text("Width") },
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = customHeight.toString(),
                                        onValueChange = { customHeight = it.toIntOrNull()?.coerceIn(320, 2160) ?: customHeight },
                                        label = { Text("Height") },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))
                            Text("Platform Safe-Zone Guide", style = MaterialTheme.typography.labelMedium)
                            StudioExpressiveButtonGroup(
                                items = ThumbnailSafeZoneGuide.entries,
                                selectedItem = safeZoneGuide,
                                labelFor = { it.label },
                                onSelect = { safeZoneGuide = it },
                                hapticsEnabled = hapticsEnabled,
                                testTagPrefix = "thumb_safe_guide"
                            )

                            Spacer(modifier = Modifier.height(6.dp))
                            Text("Background Look & Grade", style = MaterialTheme.typography.labelMedium)
                            StudioExpressiveButtonGroup(
                                items = ThumbnailFilterKind.entries,
                                selectedItem = backgroundFilter,
                                labelFor = { it.label },
                                onSelect = { backgroundFilter = it },
                                hapticsEnabled = hapticsEnabled
                            )
                            StudioSlider(
                                label = "Brightness",
                                valueText = "${(bgBrightness * 100f).roundToInt()}%",
                                value = bgBrightness,
                                onValueChange = { bgBrightness = it },
                                valueRange = -0.35f..0.35f,
                                compact = true,
                                hapticsEnabled = hapticsEnabled,
                                testTag = "thumb_bg_brightness_slider"
                            )
                            StudioSlider(
                                label = "Contrast",
                                valueText = "${(bgContrast * 100f).roundToInt()}%",
                                value = bgContrast,
                                onValueChange = { bgContrast = it },
                                valueRange = 0.65f..1.45f,
                                compact = true,
                                hapticsEnabled = hapticsEnabled,
                                testTag = "thumb_bg_contrast_slider"
                            )
                            StudioSlider(
                                label = "Vignette",
                                valueText = "${(bgVignette * 100f).roundToInt()}%",
                                value = bgVignette,
                                onValueChange = { bgVignette = it },
                                valueRange = 0f..0.8f,
                                compact = true,
                                hapticsEnabled = hapticsEnabled,
                                testTag = "thumb_bg_vignette_slider"
                            )

                            LayerToggleRow(
                                label = "Show Brand Logo Watermark",
                                checked = includeBrandWatermark,
                                onCheckedChange = { includeBrandWatermark = it },
                                hapticsEnabled = hapticsEnabled,
                                testTag = "thumb_brand_watermark_switch"
                            )
                            LayerToggleRow(
                                label = "Also Export HD Copy to Gallery",
                                checked = alsoSaveToGallery,
                                onCheckedChange = { alsoSaveToGallery = it },
                                hapticsEnabled = hapticsEnabled,
                                testTag = "thumb_export_gallery_switch"
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (saveAsExportCover) "Target: Video Export Cover" else "Target: Project Library Thumbnail",
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                    Text(
                                        text = "Project and Export thumbnails are stored independently.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                StudioExpressiveSwitch(
                                    checked = saveAsExportCover,
                                    onCheckedChange = { saveAsExportCover = it },
                                    hapticsEnabled = hapticsEnabled,
                                    testTag = "thumb_target_export_switch"
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LayerToggleRow(
    label: String,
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
        Text(label, style = MaterialTheme.typography.labelMedium)
        StudioExpressiveSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            hapticsEnabled = hapticsEnabled,
            testTag = testTag
        )
    }
}

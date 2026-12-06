package com.kimo.features.thumbnail
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.CameraIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.core.ui.icons.MediaIcons

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.kimo.core.model.EditorProject
import com.kimo.core.thumbnail.ThumbnailFilterKind
import com.kimo.core.thumbnail.ThumbnailLayer
import com.kimo.core.thumbnail.ThumbnailLayerType
import com.kimo.core.thumbnail.ThumbnailPresetSize
import com.kimo.core.thumbnail.ThumbnailShapeKind
import com.kimo.core.thumbnail.ThumbnailStudioEngine
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.components.StudioExpressiveButtonGroup
import com.kimo.design.components.StudioExpressiveSwitch
import com.kimo.design.components.StudioIconButton
import com.kimo.design.components.StudioSegmentedCapsule
import com.kimo.design.components.StudioSelectableChip
import com.kimo.design.components.StudioSlider
import com.kimo.design.components.StudioSurfaceCard
import com.kimo.design.tokens.KimoSpacing
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.roundToInt

private enum class ThumbEditorSection(val label: String) {
    TEMPLATES("Templates"),
    LAYERS("Add Layers"),
    STYLE("Edit Layer"),
    CANVAS("Canvas & Save")
}

@Composable
fun ThumbnailStudioScreen(
    project: EditorProject?,
    initialPlayheadUs: Long = 0L,
    hapticsEnabled: Boolean = true,
    onCaptureTimelineFrame: suspend (EditorProject, Long) -> String?,
    onSaveThumbnailResult: (projectId: String, filePath: String, isExportThumbnail: Boolean) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    var selectedPresetSize by rememberSaveable { mutableStateOf(ThumbnailPresetSize.YOUTUBE_16_9) }
    var customWidth by rememberSaveable { mutableIntStateOf(1280) }
    var customHeight by rememberSaveable { mutableIntStateOf(720) }
    var saveAsExportCover by rememberSaveable { mutableStateOf(true) }

    var bgStartHex by rememberSaveable { mutableLongStateOf(0xFF141E30) }
    var bgEndHex by rememberSaveable { mutableLongStateOf(0xFF243B55) }
    var backgroundImagePath by rememberSaveable { mutableStateOf<String?>(null) }
    var backgroundFilter by rememberSaveable { mutableStateOf(ThumbnailFilterKind.NONE) }

    val layers = remember {
        mutableStateListOf(
            ThumbnailLayer(
                type = ThumbnailLayerType.STICKER,
                label = "Badge",
                normX = 0.24f,
                normY = 0.24f,
                text = project?.creationMode?.name?.replace('_', ' ') ?: "NEW VIDEO",
                accentColorHex = 0xFFFFB703,
                textColorHex = 0xFF0A0A0E
            ),
            ThumbnailLayer(
                type = ThumbnailLayerType.TEXT,
                label = "Headline",
                normX = 0.50f,
                normY = 0.72f,
                text = (project?.name?.uppercase() ?: "KIMO STUDIO").take(26),
                textColorHex = 0xFFFFFFFF
            )
        )
    }
    var selectedLayerId by remember { mutableStateOf<String?>(layers.lastOrNull()?.id) }
    var activeSection by rememberSaveable { mutableStateOf(ThumbEditorSection.TEMPLATES) }
    var isRendering by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<String?>(null) }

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
                            val newLayer = ThumbnailLayer(
                                type = ThumbnailLayerType.CUTOUT_SUBJECT,
                                label = "Cutout Subject",
                                normX = 0.72f,
                                normY = 0.52f,
                                imagePath = path,
                                accentColorHex = 0xFFFFB703,
                                strokeEnabled = true
                            )
                            layers.add(newLayer)
                            selectedLayerId = newLayer.id
                        }
                        else -> {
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

    val canvasW = if (selectedPresetSize == ThumbnailPresetSize.CUSTOM) customWidth else selectedPresetSize.width
    val canvasH = if (selectedPresetSize == ThumbnailPresetSize.CUSTOM) customHeight else selectedPresetSize.height
    val aspect = (canvasW.toFloat() / canvasH.coerceAtLeast(1)).coerceIn(0.45f, 2.2f)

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
            // Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    StudioIconButton(
                        icon = AppIcons.Back,
                        contentDescription = "Back",
                        onClick = onBack,
                        hapticsEnabled = hapticsEnabled,
                        testTag = "thumb_studio_back"
                    )
                    Column {
                        Text(
                            text = "Thumbnail Studio",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "${project?.name ?: "Cover"} • ${canvasW}x${canvasH}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (isRendering) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.primary)
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                            .testTag("thumb_studio_save_button")
                    ) {
                        com.kimo.design.components.StudioLoadingSpinner(
                            size = 16.dp,
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Text(
                            text = "Saving…",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                } else {
                    com.kimo.design.components.StudioPrimaryPillButton(
                        text = "Save Cover",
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
                                    layers = layers.toList()
                                )
                                isRendering = false
                                if (savedPath != null) {
                                    onSaveThumbnailResult(targetProject.id, savedPath, saveAsExportCover)
                                    statusBanner = if (saveAsExportCover) {
                                        "Saved high-res Video Export Cover!"
                                    } else {
                                        "Updated Project Card Thumbnail!"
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
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            // Direct Drag-and-Drop Thumbnail Canvas
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(225.dp),
                contentAlignment = Alignment.Center
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .aspectRatio(aspect)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(bgStartHex))
                        .border(1.5.dp, Color(bgEndHex).copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                        .testTag("thumb_studio_canvas")
                ) {
                    val boxW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                    val boxH = constraints.maxHeight.toFloat().coerceAtLeast(1f)

                    backgroundImagePath?.takeIf { it.isNotBlank() }?.let { bgPath ->
                        AsyncImage(
                            model = File(bgPath),
                            contentDescription = "Background frame",
                            contentScale = ContentScale.Crop,
                            colorFilter = composeFilterFor(backgroundFilter),
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    layers.forEachIndexed { idx, layer ->
                        val isSelected = layer.id == selectedLayerId
                        val xPx = (layer.normX * boxW).roundToInt()
                        val yPx = (layer.normY * boxH).roundToInt()
                        Box(
                            modifier = Modifier
                                .offset {
                                    IntOffset(xPx - 48, yPx - 24)
                                }
                                .graphicsLayer {
                                    scaleX = layer.scale
                                    scaleY = layer.scale
                                    rotationZ = layer.rotationDeg
                                    alpha = layer.opacity
                                }
                                .pointerInput(layer.id, boxW, boxH) {
                                    detectDragGestures(
                                        onDragStart = { selectedLayerId = layer.id },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            val current = layers.getOrNull(idx) ?: return@detectDragGestures
                                            val nextX = (current.normX + dragAmount.x / boxW).coerceIn(0.05f, 0.95f)
                                            val nextY = (current.normY + dragAmount.y / boxH).coerceIn(0.05f, 0.95f)
                                            layers[idx] = current.copy(normX = nextX, normY = nextY)
                                        }
                                    )
                                }
                                .clickable { selectedLayerId = layer.id }
                                .then(
                                    if (isSelected) {
                                        Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(8.dp))
                                    } else {
                                        Modifier
                                    }
                                )
                                .padding(4.dp)
                        ) {
                            when (layer.type) {
                                ThumbnailLayerType.TEXT -> {
                                    Text(
                                        text = layer.text.ifBlank { "TITLE" },
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = if (layer.fontBold) FontWeight.ExtraBold else FontWeight.Medium
                                        ),
                                        color = Color(layer.textColorHex)
                                    )
                                }
                                ThumbnailLayerType.STICKER -> {
                                    Surface(
                                        shape = CircleShape,
                                        color = Color(layer.accentColorHex)
                                    ) {
                                        Text(
                                            text = layer.text.ifBlank { "HOT" },
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = Color(layer.textColorHex),
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                                ThumbnailLayerType.SHAPE -> {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = Color(layer.accentColorHex),
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = layer.shapeKind.label.take(1),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onPrimary
                                            )
                                        }
                                    }
                                }
                                ThumbnailLayerType.IMAGE, ThumbnailLayerType.CUTOUT_SUBJECT -> {
                                    val shape = if (layer.type == ThumbnailLayerType.CUTOUT_SUBJECT) CircleShape else RoundedCornerShape(8.dp)
                                    AsyncImage(
                                        model = layer.imagePath?.let { File(it) },
                                        contentDescription = layer.label,
                                        contentScale = ContentScale.Crop,
                                        colorFilter = composeFilterFor(layer.filterKind),
                                        modifier = Modifier
                                            .size(82.dp)
                                            .clip(shape)
                                            .then(
                                                if (layer.strokeEnabled) {
                                                    Modifier.border(2.dp, Color(layer.accentColorHex), shape)
                                                } else Modifier
                                            )
                                    )
                                }
                            }
                        }
                    }
                }
            }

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
                                        bgStartHex = tpl.bgStartHex
                                        bgEndHex = tpl.bgEndHex
                                        layers.clear()
                                        layers.add(
                                            ThumbnailLayer(
                                                type = ThumbnailLayerType.STICKER,
                                                label = "Badge",
                                                normX = 0.24f,
                                                normY = 0.24f,
                                                text = tpl.badgeSample,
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
                                                textColorHex = tpl.textHex,
                                                accentColorHex = tpl.accentHex
                                            )
                                        )
                                        selectedLayerId = layers.last().id
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                                    modifier = Modifier.width(132.dp)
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
                                text = "Bg Photo",
                                leadingIcon = MediaIcons.Gallery,
                                onClick = {
                                    pendingPhotoTargetMode = "background"
                                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                                hapticsEnabled = hapticsEnabled
                            )
                            StudioBorderlessButton(
                                text = "Cutout Subject",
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
                                    val l = ThumbnailLayer(
                                        type = ThumbnailLayerType.TEXT,
                                        label = "Text ${layers.size + 1}",
                                        normX = 0.50f,
                                        normY = 0.45f,
                                        text = "NEW HEADLINE"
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
                                    val l = ThumbnailLayer(
                                        type = ThumbnailLayerType.STICKER,
                                        label = "Badge ${layers.size + 1}",
                                        normX = 0.30f,
                                        normY = 0.25f,
                                        text = "NEW",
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
                                    val l = ThumbnailLayer(
                                        type = ThumbnailLayerType.SHAPE,
                                        label = "Arrow",
                                        normX = 0.65f,
                                        normY = 0.35f,
                                        shapeKind = ThumbnailShapeKind.ARROW_RIGHT
                                    )
                                    layers.add(l)
                                    selectedLayerId = l.id
                                    activeSection = ThumbEditorSection.STYLE
                                },
                                hapticsEnabled = hapticsEnabled
                            )
                        }

                        layers.forEachIndexed { idx, l ->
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
                                            color = if (l.id == selectedLayerId) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "Scale ${(l.scale * 100f).roundToInt()}% • ${l.rotationDeg.roundToInt()} deg",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    StudioIconButton(
                                        icon = AppIcons.Delete,
                                        contentDescription = "Delete layer",
                                        tint = MaterialTheme.colorScheme.error,
                                        onClick = {
                                            layers.removeAt(idx)
                                            if (selectedLayerId == l.id) selectedLayerId = layers.lastOrNull()?.id
                                        }
                                    )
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
                                }
                                if (sel.type == ThumbnailLayerType.SHAPE) {
                                    StudioExpressiveButtonGroup(
                                        items = ThumbnailShapeKind.entries,
                                        selectedItem = sel.shapeKind,
                                        labelFor = { it.label },
                                        onSelect = { layers[selIdx] = sel.copy(shapeKind = it) },
                                        hapticsEnabled = hapticsEnabled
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
                                }

                                StudioSlider(
                                    label = "Scale",
                                    valueText = "${(sel.scale * 100f).roundToInt()}%",
                                    value = sel.scale,
                                    onValueChange = { layers[selIdx] = sel.copy(scale = it) },
                                    valueRange = 0.4f..2.6f,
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
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Outline Stroke", style = MaterialTheme.typography.labelMedium)
                                    StudioExpressiveSwitch(
                                        checked = sel.strokeEnabled,
                                        onCheckedChange = { layers[selIdx] = sel.copy(strokeEnabled = it) },
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "thumb_layer_stroke_switch"
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Drop Shadow", style = MaterialTheme.typography.labelMedium)
                                    StudioExpressiveSwitch(
                                        checked = sel.shadowEnabled,
                                        onCheckedChange = { layers[selIdx] = sel.copy(shadowEnabled = it) },
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "thumb_layer_shadow_switch"
                                    )
                                }
                            }
                        }
                    }

                    ThumbEditorSection.CANVAS -> {
                        StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                            Text("Canvas Size & Aspect", style = MaterialTheme.typography.titleSmall)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ThumbnailPresetSize.entries.forEach { sizePreset ->
                                    StudioSelectableChip(
                                        label = sizePreset.label,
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
                            Text("Background Image Filter", style = MaterialTheme.typography.labelMedium)
                            StudioExpressiveButtonGroup(
                                items = ThumbnailFilterKind.entries,
                                selectedItem = backgroundFilter,
                                labelFor = { it.label },
                                onSelect = { backgroundFilter = it },
                                hapticsEnabled = hapticsEnabled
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

private fun composeFilterFor(kind: ThumbnailFilterKind): ColorFilter? {
    return when (kind) {
        ThumbnailFilterKind.NONE -> null
        ThumbnailFilterKind.VIVID -> ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(1.45f) })
        ThumbnailFilterKind.WARM -> ColorFilter.colorMatrix(
            ColorMatrix(
                floatArrayOf(
                    1.15f, 0f, 0f, 0f, 12f,
                    0f, 1.03f, 0f, 0f, 4f,
                    0f, 0f, 0.88f, 0f, -8f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
        ThumbnailFilterKind.COOL -> ColorFilter.colorMatrix(
            ColorMatrix(
                floatArrayOf(
                    0.90f, 0f, 0f, 0f, -6f,
                    0f, 1.04f, 0f, 0f, 4f,
                    0f, 0f, 1.18f, 0f, 14f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
        ThumbnailFilterKind.BW_DRAMA -> ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
    }
}

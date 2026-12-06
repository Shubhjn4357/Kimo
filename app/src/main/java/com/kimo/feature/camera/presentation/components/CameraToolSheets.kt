package com.kimo.feature.camera.presentation.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import com.kimo.design.components.EditsUnderlineTabRow
import com.kimo.design.components.KimoColorPaletteRow
import com.kimo.design.components.StudioBottomDrawer
import com.kimo.design.components.StudioExpressiveSwitch
import com.kimo.design.components.StudioIconButton
import com.kimo.design.components.StudioLoadingSpinner
import com.kimo.design.components.StudioSelectableChip
import com.kimo.design.components.StudioSlider
import com.kimo.design.tokens.KimoPalette
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kimo.core.audio.MusicMoodFilter
import com.kimo.core.audio.MusicSourceFilter
import com.kimo.core.audio.SoundLibraryCatalog
import com.kimo.core.audio.SoundLibraryItem
import com.kimo.core.audio.StudioMusicTrack
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.AudioIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.core.ui.icons.MediaIcons
import com.kimo.design.components.KimoLiveFilterTile
import com.kimo.design.components.cameraEffectToColorGradeSpec
import com.kimo.design.components.cameraFilterToColorGradeSpec
import com.kimo.feature.camera.domain.model.BuiltInGreenScreenBackdrops
import com.kimo.feature.camera.domain.model.BuiltInTitleCards
import com.kimo.feature.camera.domain.model.CameraAudioMixMode
import com.kimo.feature.camera.domain.model.CameraEffectKind
import com.kimo.feature.camera.domain.model.CameraFilterCatalog
import com.kimo.feature.camera.domain.model.CameraFilterCategory
import com.kimo.feature.camera.domain.model.CameraMusicConfig
import com.kimo.feature.camera.domain.model.CameraSpeedMode
import com.kimo.feature.camera.domain.model.CameraTool
import com.kimo.feature.camera.domain.model.CameraUiState
import com.kimo.feature.camera.domain.model.GreenScreenConfig
import com.kimo.feature.camera.domain.model.GreenScreenKeyColor
import com.kimo.feature.camera.domain.model.RetouchConfig
import com.kimo.feature.camera.domain.model.TimerCountdownMode
import com.kimo.feature.camera.domain.model.TitleCardSpec
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Full-height bottom drawer for Music Library showing track artwork/gradient thumbnail,
 * title/artist metadata, play/pause preview button, search, filters, and audio mixing controls.
 */
@Composable
fun CameraMusicBottomDrawer(
    state: CameraUiState,
    onDismiss: () -> Unit,
    onSearchMusic: (query: String, mood: MusicMoodFilter, source: MusicSourceFilter) -> Unit,
    onPreviewTrack: (StudioMusicTrack) -> Unit,
    onSelectCatalogTrack: (StudioMusicTrack) -> Unit,
    onSelectSoundItem: (SoundLibraryItem) -> Unit,
    onImportMusic: () -> Unit,
    onToggleMusicPreview: () -> Unit,
    onUpdateMusic: ((CameraMusicConfig) -> CameraMusicConfig) -> Unit
) {
    var query by remember(state.musicSearchQuery) { mutableStateOf(state.musicSearchQuery) }

    StudioBottomDrawer(
        onDismiss = onDismiss,
        containerColor = KimoPalette.CameraTraySurface,
        contentColor = Color.White,
        modifier = Modifier.testTag("camera_music_bottom_drawer")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Music Library",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    CameraCompactActionPill(
                        label = "Import File",
                        icon = AudioIcons.AudioFile,
                        onClick = onImportMusic,
                        testTag = "camera_music_import_btn"
                    )
                    StudioIconButton(
                        icon = AppIcons.Close,
                        contentDescription = "Close Music Drawer",
                        onClick = onDismiss,
                        containerColor = Color.Transparent,
                        tint = Color.White,
                        testTag = "camera_music_close_btn"
                    )
                }
            }

            OutlinedTextField(
                value = query,
                onValueChange = {
                    query = it
                    onSearchMusic(it, state.musicMood, state.musicSource)
                },
                placeholder = { Text("Search tracks, moods, CC0 beats…", fontSize = 13.sp, maxLines = 1) },
                leadingIcon = { Icon(AppIcons.Search, contentDescription = null, tint = Color.White.copy(alpha = 0.65f), modifier = Modifier.size(18.dp)) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = Color.White.copy(alpha = 0.45f),
                    unfocusedBorderColor = Color.White.copy(alpha = 0.22f),
                    focusedPlaceholderColor = Color.White.copy(alpha = 0.48f),
                    unfocusedPlaceholderColor = Color.White.copy(alpha = 0.48f)
                ),
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("camera_music_search_field")
            )

            // Source + Mood chip strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MusicSourceFilter.entries.forEach { src ->
                    StudioSelectableChip(
                        label = src.label,
                        selected = state.musicSource == src,
                        darkChrome = true,
                        onClick = { onSearchMusic(query, state.musicMood, src) },
                        testTag = "camera_music_src_${src.name.lowercase()}"
                    )
                }
                MusicMoodFilter.entries.forEach { mood ->
                    StudioSelectableChip(
                        label = mood.label,
                        selected = state.musicMood == mood,
                        darkChrome = true,
                        onClick = { onSearchMusic(query, mood, state.musicSource) },
                        testTag = "camera_music_mood_${mood.name.lowercase()}"
                    )
                }
            }

            // Active selected track banner
            if (state.music.enabled && state.music.title.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = KimoPalette.RecordingCrimson.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, KimoPalette.RecordingCrimson.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(AudioIcons.MusicNotes, contentDescription = null, tint = KimoPalette.RecordingCrimson, modifier = Modifier.size(18.dp))
                            Text(
                                text = state.music.title,
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                onClick = onToggleMusicPreview,
                                shape = CircleShape,
                                color = Color.White,
                                modifier = Modifier.testTag("camera_music_preview_btn")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    Icon(
                                        imageVector = if (state.isMusicPreviewPlaying) EditorIcons.Pause else EditorIcons.Play,
                                        contentDescription = if (state.isMusicPreviewPlaying) "Pause preview" else "Play preview",
                                        tint = Color.Black,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = if (state.isMusicPreviewPlaying) "Pause" else "Play",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.Black,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            StudioIconButton(
                                icon = AppIcons.Delete,
                                contentDescription = "Remove music",
                                onClick = { onUpdateMusic { it.copy(enabled = false, title = "", localPath = null) } },
                                containerColor = Color.Transparent,
                                tint = KimoPalette.ErrorCoral,
                                testTag = "camera_music_remove_btn"
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CameraAudioMixMode.entries.forEach { mode ->
                                StudioSelectableChip(
                                    label = mode.label,
                                    selected = state.music.mixMode == mode,
                                    darkChrome = true,
                                    onClick = { onUpdateMusic { it.copy(mixMode = mode) } },
                                    testTag = "camera_music_mix_${mode.name.lowercase()}"
                                )
                            }
                        }
                        DarkSlider("Volume", "${(state.music.volume * 100).roundToInt()}%", state.music.volume, 0f..1.2f) { v ->
                            onUpdateMusic { it.copy(volume = v) }
                        }
                    }
                }
            }

            // Library Track List: Left Thumbnail + Middle Title/Meta + Right Play Button + Use Action
            if (state.isLoadingMusicCatalog && state.musicCatalogTracks.isEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StudioLoadingSpinner(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("Loading music library…", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.78f))
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    items(items = state.musicCatalogTracks, key = { it.id }) { track ->
                        val isSelected = state.music.trackId == track.id && state.music.enabled
                        val isBusy = state.downloadingMusicTrackId == track.id
                        val isTrackPlaying = isSelected && state.isMusicPreviewPlaying
                        val accent = Color(track.accentColorHex)

                        Surface(
                            onClick = { onSelectCatalogTrack(track) },
                            shape = RoundedCornerShape(14.dp),
                            color = if (isSelected) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.06f),
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) Color.White else Color.White.copy(alpha = 0.10f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("camera_music_track_${track.id}")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.padding(10.dp)
                            ) {
                                // Track Square Thumbnail Artwork + Subtle Waveform Overlay
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(50.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            Brush.linearGradient(
                                                colors = listOf(accent.copy(alpha = 0.92f), KimoPalette.CameraHudSurface)
                                            )
                                        )
                                ) {
                                    Canvas(modifier = Modifier.size(width = 34.dp, height = 18.dp)) {
                                        val bars = track.waveformBars.ifEmpty { listOf(0.4f, 0.8f, 0.5f, 0.9f, 0.45f, 0.7f) }
                                        val count = bars.size.coerceAtMost(8)
                                        val slot = size.width / count
                                        for (i in 0 until count) {
                                            val bh = (bars[i] * size.height).coerceAtLeast(3f)
                                            drawRoundRect(
                                                color = Color.White.copy(alpha = 0.85f),
                                                topLeft = Offset(i * slot + 1f, (size.height - bh) / 2f),
                                                size = Size((slot - 2f).coerceAtLeast(1.5f), bh),
                                                cornerRadius = CornerRadius(2f, 2f)
                                            )
                                        }
                                    }
                                }

                                // Track Title & Source/Duration Metadata
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = track.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${track.artist.ifBlank { track.source.label }} • ${track.durationMs / 1000L}s",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.65f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                // Right: Circular Play/Pause preview button + Selected indicator
                                if (isBusy) {
                                    StudioLoadingSpinner(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                                } else {
                                    Surface(
                                        onClick = { onPreviewTrack(track) },
                                        shape = CircleShape,
                                        color = if (isTrackPlaying) KimoPalette.RecordingCrimson else Color.White.copy(alpha = 0.18f),
                                        modifier = Modifier
                                            .size(36.dp)
                                            .testTag("camera_music_play_${track.id}")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = if (isTrackPlaying) EditorIcons.Pause else EditorIcons.Play,
                                                contentDescription = if (isTrackPlaying) "Pause ${track.title}" else "Play ${track.title}",
                                                tint = Color.White,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    Icon(
                                        imageVector = if (isSelected) AppIcons.CheckCircleFilled else AppIcons.Add,
                                        contentDescription = if (isSelected) "Selected" else "Use track",
                                        tint = if (isSelected) KimoPalette.ActiveEmerald else Color.White.copy(alpha = 0.72f),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (state.musicCatalogTracks.isEmpty()) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Built-in Offline Tracks", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.8f))
                                SoundLibraryCatalog.builtInSounds.take(8).forEach { item ->
                                    val selected = state.music.trackId == item.id && state.music.enabled
                                    Surface(
                                        onClick = { onSelectSoundItem(item) },
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (selected) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.06f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            modifier = Modifier.padding(10.dp)
                                        ) {
                                            Icon(AudioIcons.MusicNotes, contentDescription = null, tint = KimoPalette.RecordingCrimson)
                                            Text(item.name, color = Color.White, modifier = Modifier.weight(1f), maxLines = 1)
                                            Icon(EditorIcons.Play, contentDescription = "Use", tint = Color.White)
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

/**
 * Contextual floating configuration card for active camera tools
 * (Green Screen, Timer, Speed, Filters, Retouch, Effects).
 */
@Composable
fun CameraActiveToolSheet(
    state: CameraUiState,
    liveTileBitmap: ImageBitmap? = null,
    liveTileBitmapProvider: () -> ImageBitmap? = { liveTileBitmap },
    onDismiss: () -> Unit,
    onUpdateGreenScreen: ((GreenScreenConfig) -> GreenScreenConfig) -> Unit,
    onSetGreenScreenColor: (GreenScreenKeyColor) -> Unit,
    onSetGreenScreenCustomKeyColor: (Long) -> Unit = {},
    onSetGreenScreenSolidBackdrop: (Long?) -> Unit = {},
    onSelectGreenScreenBackdrop: (String, String) -> Unit = { _, _ -> },
    onPickGreenScreenImage: () -> Unit,
    onPickGreenScreenVideo: () -> Unit,
    onCaptureBgPlate: () -> Unit = {},
    onClearBgPlate: () -> Unit = {},
    onOpenAiModels: () -> Unit,
    onSetTimerMode: (TimerCountdownMode) -> Unit,
    onSetCustomTimerSec: (Int) -> Unit,
    onSetTimerAudioTick: (Boolean) -> Unit,
    onSetTimerHapticTick: (Boolean) -> Unit,
    onSetSpeedMode: (CameraSpeedMode) -> Unit,
    onSelectFilter: (String) -> Unit,
    onSetFilterIntensity: (Float) -> Unit,
    onUpdatePhotographicStyle: (tone: Float, color: Float, skinProtection: Float) -> Unit = { _, _, _ -> },
    onLiveDragPhotographicStyle: (tone: Float, color: Float, skinProtection: Float) -> Unit = { _, _, _ -> },
    onResetPhotographicStyle: () -> Unit = {},
    onToggleFavoriteFilter: (String) -> Unit,
    onResetFilter: () -> Unit,
    onUpdateRetouch: ((RetouchConfig) -> RetouchConfig) -> Unit,
    onResetRetouch: () -> Unit,
    onSelectEffect: (CameraEffectKind) -> Unit,
    onSelectOpener: (String?) -> Unit = {},
    onOpenOpenerEditDrawer: (Boolean) -> Unit = {},
    onUpdateOpenerCustomization: (title: String, subtitle: String, durationSec: Int) -> Unit = { _, _, _ -> },
    onSetEffectIntensity: (Float) -> Unit,
    onResetEffect: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeTool = state.activeTool ?: return
    if (activeTool == CameraTool.MUSIC || activeTool == CameraTool.TELEPROMPTER) return

    val density = androidx.compose.ui.platform.LocalDensity.current
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val windowHeightPx = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.height
    val windowHeightDp = remember(windowHeightPx, configuration.screenHeightDp, density) {
        if (windowHeightPx > 0) with(density) { windowHeightPx.toDp().value }
        else configuration.screenHeightDp.toFloat().coerceAtLeast(640f)
    }
    val maxSheetHeightDp = (windowHeightDp * com.kimo.design.components.STUDIO_DRAWER_MAX_HEIGHT_FRACTION).coerceAtLeast(320f)
    val defaultMaxHeightDp = 316f.coerceAtMost(maxSheetHeightDp)
    val minSheetHeightDp = 180f
    var draggedSheetHeightDp by remember(activeTool) { mutableStateOf<Float?>(null) }
    val latestOnDismiss by androidx.compose.runtime.rememberUpdatedState(onDismiss)

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = KimoPalette.CameraTraySurface.copy(alpha = 0.94f),
        tonalElevation = 6.dp,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .testTag("camera_tool_sheet_${activeTool.name.lowercase()}")
    ) {
        val sheetHeightModifier = draggedSheetHeightDp?.let { explicit ->
            Modifier.height(explicit.coerceIn(minSheetHeightDp, maxSheetHeightDp).dp)
        } ?: Modifier.heightIn(max = defaultMaxHeightDp.dp)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(sheetHeightModifier)
                .padding(horizontal = 14.dp, vertical = 6.dp)
        ) {
            // Draggable top grip bar: pull UP to 70% screen height, pull DOWN to shrink/dismiss, tap to toggle 70%
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(24.dp)
                    .pointerInput(maxSheetHeightDp, density) {
                        var workingDp = draggedSheetHeightDp ?: defaultMaxHeightDp
                        detectVerticalDragGestures(
                            onDragStart = {
                                workingDp = draggedSheetHeightDp ?: defaultMaxHeightDp
                            },
                            onVerticalDrag = { change, dragAmountPx ->
                                change.consume()
                                val deltaDp = with(density) { dragAmountPx.toDp().value }
                                workingDp = (workingDp - deltaDp).coerceIn(88f, maxSheetHeightDp)
                                draggedSheetHeightDp = workingDp.coerceIn(minSheetHeightDp, maxSheetHeightDp)
                            },
                            onDragEnd = {
                                if (workingDp < 126f) {
                                    latestOnDismiss()
                                } else {
                                    draggedSheetHeightDp = workingDp.coerceIn(minSheetHeightDp, maxSheetHeightDp)
                                }
                            }
                        )
                    }
                    .pointerInput(maxSheetHeightDp) {
                        detectTapGestures(
                            onTap = {
                                val cur = draggedSheetHeightDp ?: defaultMaxHeightDp
                                draggedSheetHeightDp = if (cur >= maxSheetHeightDp - 24f) null else maxSheetHeightDp
                            }
                        )
                    }
                    .testTag("camera_tool_sheet_drag_handle")
            ) {
                Box(
                    modifier = Modifier
                        .width(40.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.42f))
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = activeTool.label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
                StudioIconButton(
                    icon = AppIcons.Close,
                    contentDescription = "Close ${activeTool.label}",
                    onClick = onDismiss,
                    containerColor = Color.Transparent,
                    tint = Color.White,
                    testTag = "camera_tool_sheet_close"
                )
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = draggedSheetHeightDp != null)
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 8.dp)
            ) {

            when (activeTool) {
                CameraTool.GREEN_SCREEN -> GreenScreenToolContent(
                    config = state.greenScreen,
                    onUpdate = onUpdateGreenScreen,
                    onSetColor = onSetGreenScreenColor,
                    onSetCustomKeyColor = onSetGreenScreenCustomKeyColor,
                    onSetSolidBackdrop = onSetGreenScreenSolidBackdrop,
                    onSelectBackdrop = onSelectGreenScreenBackdrop,
                    onPickImage = onPickGreenScreenImage,
                    onPickVideo = onPickGreenScreenVideo,
                    onCaptureBgPlate = onCaptureBgPlate,
                    onClearBgPlate = onClearBgPlate
                )
                CameraTool.TIMER -> TimerToolContent(
                    state = state,
                    onSetMode = onSetTimerMode,
                    onSetCustomSec = onSetCustomTimerSec,
                    onSetAudioTick = onSetTimerAudioTick,
                    onSetHapticTick = onSetTimerHapticTick
                )
                CameraTool.SPEED -> SpeedToolContent(
                    current = state.speedMode,
                    onSelect = onSetSpeedMode
                )
                CameraTool.FILTERS -> FiltersToolContent(
                    activeId = state.activeFilterId,
                    intensity = state.filterIntensity,
                    photographicStyle = state.photographicStyle,
                    favorites = state.favoriteFilterIds,
                    liveTileBitmapProvider = liveTileBitmapProvider,
                    onSelect = onSelectFilter,
                    onIntensity = onSetFilterIntensity,
                    onUpdatePhotographicStyle = onUpdatePhotographicStyle,
                    onLiveDragPhotographicStyle = onLiveDragPhotographicStyle,
                    onResetPhotographicStyle = onResetPhotographicStyle,
                    onToggleFavorite = onToggleFavoriteFilter,
                    onReset = onResetFilter
                )
                CameraTool.RETOUCH -> RetouchToolContent(
                    retouch = state.retouch,
                    onUpdate = onUpdateRetouch,
                    onReset = onResetRetouch
                )
                CameraTool.EFFECTS -> EffectsToolContent(
                    state = state,
                    liveTileBitmapProvider = liveTileBitmapProvider,
                    onSelect = onSelectEffect,
                    onSelectOpener = onSelectOpener,
                    onOpenOpenerEditDrawer = onOpenOpenerEditDrawer,
                    onIntensity = onSetEffectIntensity,
                    onReset = onResetEffect,
                    onOpenAiModels = onOpenAiModels
                )
                CameraTool.MUSIC, CameraTool.TELEPROMPTER -> Unit
            }
            }
        }
    }
}

@Composable
private fun GreenScreenToolContent(
    config: GreenScreenConfig,
    onUpdate: ((GreenScreenConfig) -> GreenScreenConfig) -> Unit,
    onSetColor: (GreenScreenKeyColor) -> Unit,
    onSetCustomKeyColor: (Long) -> Unit,
    onSetSolidBackdrop: (Long?) -> Unit,
    onSelectBackdrop: (String, String) -> Unit,
    onPickImage: () -> Unit,
    onPickVideo: () -> Unit,
    onCaptureBgPlate: () -> Unit,
    onClearBgPlate: () -> Unit
) {
    var showFineTune by remember { mutableStateOf(false) }

    // Row 1: Simple On/Off + Mode Pills (Zero-AI GPU Smart Cutout vs Physical Chroma Key)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            StudioSelectableChip(
                label = "Smart Cutout",
                selected = config.enabled && config.useOfflinePersonSegmentation,
                darkChrome = true,
                onClick = { onUpdate { it.copy(enabled = true, useOfflinePersonSegmentation = true) } },
                testTag = "camera_gs_mode_ai"
            )
            StudioSelectableChip(
                label = "Chroma Key",
                selected = config.enabled && !config.useOfflinePersonSegmentation,
                darkChrome = true,
                onClick = { onUpdate { it.copy(enabled = true, useOfflinePersonSegmentation = false) } },
                testTag = "camera_gs_mode_chroma"
            )
        }
        StudioExpressiveSwitch(
            checked = config.enabled,
            onCheckedChange = { v -> onUpdate { it.copy(enabled = v) } },
            testTag = "camera_dark_switch_enable_green_screen"
        )
    }

    // Row 2: One clean horizontal strip for Lock BG Plate / Photo / Video / Studio Backdrops
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (config.useOfflinePersonSegmentation) {
            CameraCompactActionPill(
                label = if (config.bgPlateLocked) "Clear BG" else "Lock BG",
                icon = if (config.bgPlateLocked) AppIcons.Reset else AppIcons.CheckCircleFilled,
                onClick = {
                    if (config.bgPlateLocked) onClearBgPlate() else onCaptureBgPlate()
                },
                testTag = "camera_gs_lock_bg_plate"
            )
        }
        CameraCompactActionPill(
            label = "Photo",
            icon = MediaIcons.Image,
            onClick = onPickImage,
            testTag = "camera_gs_pick_image"
        )
        CameraCompactActionPill(
            label = "Video",
            icon = MediaIcons.Video,
            onClick = onPickVideo,
            testTag = "camera_gs_pick_video"
        )
        BuiltInGreenScreenBackdrops.presets.forEach { preset ->
            val selected = config.enabled &&
                config.backgroundLocalPath == null &&
                config.customBackdropColorHex == null &&
                config.backdropPresetId == preset.id
            Surface(
                onClick = { onSelectBackdrop(preset.id, preset.label) },
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(
                    width = if (selected) 1.5.dp else 0.75.dp,
                    color = if (selected) Color.White else Color.White.copy(alpha = 0.18f)
                ),
                modifier = Modifier
                    .size(width = 72.dp, height = 36.dp)
                    .testTag("camera_gs_backdrop_${preset.id}")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.background(
                        Brush.verticalGradient(listOf(Color(preset.topHex), Color(preset.bottomHex)))
                    )
                ) {
                    Text(
                        text = preset.label.substringBefore(" "),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = if (preset.id == "clean_white") Color.Black else Color.White,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
        }
    }

    // Row 3: Quick Solid Backdrop Color Swatches (Chroma Green, Blue, Black, White, Magenta, Cyan, Amber + custom wheel)
    KimoColorPaletteRow(
        label = "Backdrop",
        selectedHex = config.customBackdropColorHex,
        onSelectHex = { hex -> onSetSolidBackdrop(hex) },
        swatches = listOf(
            0xFF00B140L,
            0xFF0D47E0L,
            0xFF0B0D12L,
            0xFFFFFFFFL,
            0xFFE11D48L,
            0xFF06B6D4L,
            0xFFF59E0BL
        ),
        allowNone = true,
        onClearNone = { onSetSolidBackdrop(null) },
        darkChrome = true,
        swatchSize = 24.dp,
        pickerTitle = "Backdrop Color",
        testTagPrefix = "camera_gs_bg_color"
    )

    // Row 4: Chroma Key Target Color Picker (only when physical Chroma Key is active)
    if (!config.useOfflinePersonSegmentation) {
        KimoColorPaletteRow(
            label = "Key Color",
            selectedHex = config.effectiveKeySwatchHex(),
            onSelectHex = { hex ->
                val preset = GreenScreenKeyColor.entries.firstOrNull { (it.swatchHex and 0x00FFFFFFL) == (hex and 0x00FFFFFFL) }
                if (preset != null) onSetColor(preset) else onSetCustomKeyColor(hex)
            },
            swatches = GreenScreenKeyColor.entries.map { it.swatchHex } + listOf(0xFFE63946L, 0xFFFFD60AL),
            darkChrome = true,
            swatchSize = 24.dp,
            pickerTitle = "Chroma Key Color",
            testTagPrefix = "camera_gs_key_color"
        )
    }

    // Collapsible Fine-Tune section keeps default experience effortless
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable { showFineTune = !showFineTune }
            .padding(vertical = 4.dp)
            .testTag("camera_gs_finetune_toggle"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = if (showFineTune) "Hide fine-tune" else "Fine-tune edges & size",
            style = MaterialTheme.typography.labelMedium,
            color = Color.White.copy(alpha = 0.78f)
        )
        Icon(
            imageVector = if (showFineTune) AppIcons.ExpandLess else AppIcons.ExpandMore,
            contentDescription = if (showFineTune) "Collapse fine tune" else "Expand fine tune",
            tint = Color.White.copy(alpha = 0.72f),
            modifier = Modifier.size(16.dp)
        )
    }

    if (showFineTune) {
        DarkSlider("Subject Size", "${(config.subjectScale * 100).roundToInt()}%", config.subjectScale, 0.55f..1.85f) { v ->
            onUpdate { it.copy(subjectScale = v, enabled = true) }
        }
        DarkSlider(
            if (config.useOfflinePersonSegmentation) "Cutout Threshold" else "Key Strength",
            "${(config.threshold * 100).roundToInt()}%",
            config.threshold,
            0.05f..0.85f
        ) { v ->
            onUpdate { it.copy(threshold = v, enabled = true) }
        }
        DarkSlider("Edge Smoothness", "${(config.edgeSoftness * 100).roundToInt()}%", config.edgeSoftness, 0.01f..0.45f) { v ->
            onUpdate { it.copy(edgeSoftness = v) }
        }
        if (!config.useOfflinePersonSegmentation) {
            DarkSlider("Spill Clean", "${(config.spillSuppression * 100).roundToInt()}%", config.spillSuppression, 0f..1f) { v ->
                onUpdate { it.copy(spillSuppression = v) }
            }
        }
    }
}

@Composable
private fun TimerToolContent(
    state: CameraUiState,
    onSetMode: (TimerCountdownMode) -> Unit,
    onSetCustomSec: (Int) -> Unit,
    onSetAudioTick: (Boolean) -> Unit,
    onSetHapticTick: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        TimerCountdownMode.entries.forEach { mode ->
            StudioSelectableChip(
                label = if (mode == TimerCountdownMode.CUSTOM) "${state.customTimerSeconds}s" else mode.label,
                selected = state.timerMode == mode,
                darkChrome = true,
                onClick = { onSetMode(mode) },
                testTag = "camera_timer_${mode.name.lowercase()}"
            )
        }
    }
    if (state.timerMode == TimerCountdownMode.CUSTOM) {
        DarkSlider("Custom Countdown", "${state.customTimerSeconds}s", state.customTimerSeconds.toFloat(), 1f..30f) {
            onSetCustomSec(it.roundToInt())
        }
    }
    DarkToggle("Audio countdown tone", state.timerAudioTickEnabled, onSetAudioTick)
    DarkToggle("Haptic countdown pulse", state.timerHapticTickEnabled, onSetHapticTick)
}

@Composable
private fun SpeedToolContent(
    current: CameraSpeedMode,
    onSelect: (CameraSpeedMode) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        CameraSpeedMode.entries.forEach { mode ->
            StudioSelectableChip(
                label = mode.label,
                selected = current == mode,
                darkChrome = true,
                onClick = { onSelect(mode) },
                testTag = "camera_speed_${mode.name.lowercase()}"
            )
        }
    }
    Text(
        text = current.captureNote,
        style = MaterialTheme.typography.bodySmall,
        color = Color.White.copy(alpha = 0.78f)
    )
}

@Composable
private fun FiltersToolContent(
    activeId: String,
    intensity: Float,
    photographicStyle: com.kimo.feature.camera.domain.model.PhotographicStylePadConfig,
    favorites: Set<String>,
    liveTileBitmapProvider: () -> ImageBitmap?,
    onSelect: (String) -> Unit,
    onIntensity: (Float) -> Unit,
    onUpdatePhotographicStyle: (tone: Float, color: Float, skinProtection: Float) -> Unit,
    onLiveDragPhotographicStyle: (tone: Float, color: Float, skinProtection: Float) -> Unit,
    onResetPhotographicStyle: () -> Unit,
    onToggleFavorite: (String) -> Unit,
    onReset: () -> Unit
) {
    var selectedCategory by remember { mutableStateOf<CameraFilterCategory?>(null) }
    var showStylePad by remember { mutableStateOf(photographicStyle.isActive) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        StudioSelectableChip(
            label = if (photographicStyle.isActive) "Style Pad •" else "Style Pad",
            selected = showStylePad,
            darkChrome = true,
            onClick = { showStylePad = !showStylePad },
            testTag = "camera_filter_style_pad_toggle"
        )
        StudioSelectableChip(
            label = "All",
            selected = selectedCategory == null,
            darkChrome = true,
            onClick = { selectedCategory = null },
            testTag = "camera_filter_cat_all"
        )
        CameraFilterCategory.entries.forEach { cat ->
            StudioSelectableChip(
                label = cat.label,
                selected = selectedCategory == cat,
                darkChrome = true,
                onClick = { selectedCategory = cat },
                testTag = "camera_filter_cat_${cat.name.lowercase()}"
            )
        }
    }

    // iPhone-inspired 2D Photographic Style Control Pad (Tone Y × Color X + YCbCr Skin-Tone Guard)
    if (showStylePad) {
        PhotographicStyle2DPad(
            config = photographicStyle,
            onLiveDrag = onLiveDragPhotographicStyle,
            onUpdate = onUpdatePhotographicStyle,
            onReset = onResetPhotographicStyle
        )
    }

    val visible = remember(selectedCategory) {
        if (selectedCategory == null) CameraFilterCatalog.presets
        else CameraFilterCatalog.presets.filter { it.category == selectedCategory || it.id == CameraFilterCatalog.NONE.id }
    }

    // Decoupled from activeId and intensity so dragging intensity slider never rebuilds all filter tiles
    val proItems = remember(visible, favorites) {
        visible.map { preset ->
            com.kimo.design.components.ProFilterItem(
                id = preset.id,
                name = preset.name,
                monogram = com.kimo.design.components.buildFilterMonogram(preset.name),
                gradeSpec = cameraFilterToColorGradeSpec(preset = preset, intensity = 1f),
                tintColor = Color(preset.previewSwatchHex),
                isNone = preset.id == CameraFilterCatalog.NONE.id,
                isFavorite = preset.id in favorites
            )
        }
    }

    // Ref-1 Live GPU Filter Strip (real live camera frame filtered via GPU ColorMatrix, isolated recomposition)
    com.kimo.design.components.KimoProFilterStrip(
        items = proItems,
        selectedId = activeId,
        liveBitmapProvider = liveTileBitmapProvider,
        onSelect = { item -> onSelect(item.id) },
        onToggleFavorite = { item -> if (!item.isNone) onToggleFavorite(item.id) },
        testTagPrefix = "camera_filter"
    )

    val activePreset = remember(activeId) {
        CameraFilterCatalog.presets.firstOrNull { it.id == activeId }
    }
    if (activePreset != null && activePreset.id != CameraFilterCatalog.NONE.id) {
        com.kimo.design.components.KimoPrecisionRulerSlider(
            label = activePreset.name,
            valueText = "${(intensity * 100f).roundToInt()}",
            value = intensity,
            valueRange = 0f..1f,
            bipolar = false,
            accentFillColor = Color(activePreset.previewSwatchHex),
            onValueChange = onIntensity,
            testTag = "camera_filter_precision_slider"
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CameraCompactActionPill(
                label = if (activePreset.id in favorites) "Saved" else "Favorite",
                icon = if (activePreset.id in favorites) AppIcons.HeartFilled else AppIcons.Heart,
                onClick = { onToggleFavorite(activePreset.id) },
                testTag = "camera_filter_favorite"
            )
            CameraCompactActionPill(
                label = "Reset",
                icon = AppIcons.Reset,
                onClick = onReset,
                testTag = "camera_filter_reset"
            )
        }
    }
}

/**
 * iPhone-inspired 2D Photographic Style Control Pad:
 * - Compact 168.dp square 9x9 dynamic dot-matrix pad with radial proximity scaling/brightening
 * - Drag X = Color/Undertone (-100..+100), Drag Y = Tone/Contrast (-100..+100)
 * - Zero Compose parent recomposition during drag: mutates local floats and pushes @Volatile GPU uniforms,
 *   committing to ViewModel only on tap / dragEnd / dragCancel.
 * - 0.08f magnetic center zero-detent lock with HapticFeedbackType.TextHandleMove tick
 */
@Composable
private fun PhotographicStyle2DPad(
    config: com.kimo.feature.camera.domain.model.PhotographicStylePadConfig,
    onLiveDrag: (tone: Float, color: Float, skinProtection: Float) -> Unit = { _, _, _ -> },
    onUpdate: (tone: Float, color: Float, skinProtection: Float) -> Unit,
    onReset: () -> Unit
) {
    val view = androidx.compose.ui.platform.LocalView.current
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val latestOnLiveDrag by androidx.compose.runtime.rememberUpdatedState(onLiveDrag)
    val latestOnUpdate by androidx.compose.runtime.rememberUpdatedState(onUpdate)

    var localTone by remember { mutableFloatStateOf(config.tone) }
    var localColor by remember { mutableFloatStateOf(config.color) }
    var localSkinProtect by remember { mutableFloatStateOf(config.skinProtection) }
    var isDragging by remember { mutableStateOf(false) }

    LaunchedEffect(config.tone, config.color, config.skinProtection, isDragging) {
        if (!isDragging) {
            localTone = config.tone
            localColor = config.color
            localSkinProtect = config.skinProtection
        }
    }

    val isPadActive = kotlin.math.abs(localTone) > 0.02f || kotlin.math.abs(localColor) > 0.02f

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0x88121212),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.20f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("camera_photographic_style_pad")
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "TONE ${(localTone * 100f).roundToInt()}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = KimoPalette.FocusGold
                    )
                    Text(
                        text = "COLOR ${(localColor * 100f).roundToInt()}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White.copy(alpha = 0.88f)
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val skinGuarded = localSkinProtect > 0.15f
                    Surface(
                        onClick = {
                            val nextSkin = if (skinGuarded) 0f else 0.72f
                            localSkinProtect = nextSkin
                            com.kimo.design.tokens.KimoHaptics.performSnapTick(view, true)
                            latestOnLiveDrag(localTone, localColor, nextSkin)
                            latestOnUpdate(localTone, localColor, nextSkin)
                        },
                        shape = CircleShape,
                        color = if (skinGuarded) KimoPalette.ActiveEmerald.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.08f),
                        border = BorderStroke(
                            1.dp,
                            if (skinGuarded) KimoPalette.ActiveEmerald else Color.White.copy(alpha = 0.18f)
                        ),
                        modifier = Modifier.testTag("camera_style_pad_skin_guard")
                    ) {
                        Text(
                            text = if (skinGuarded) "Skin Guard ON" else "Skin Guard OFF",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            fontWeight = FontWeight.SemiBold,
                            color = if (skinGuarded) KimoPalette.ActiveEmerald else Color.White.copy(alpha = 0.70f),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    if (isPadActive || config.isActive) {
                        Surface(
                            onClick = {
                                localTone = 0f
                                localColor = 0f
                                com.kimo.design.tokens.KimoHaptics.performSnapTick(view, true)
                                latestOnLiveDrag(0f, 0f, localSkinProtect)
                                onReset()
                            },
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.12f),
                            modifier = Modifier.testTag("camera_style_pad_reset")
                        ) {
                            Text(
                                text = "Reset",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            // Square 168.dp 9x9 Dynamic Dot-Matrix Pad (Zero-Recomposition GL Uniform Push)
            Box(
                modifier = Modifier
                    .size(168.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0x88121212))
                    .border(1.dp, Color.White.copy(alpha = 0.20f), RoundedCornerShape(18.dp))
                    .pointerInput(Unit) {
                        detectTapGestures { offset ->
                            val w = size.width.coerceAtLeast(1).toFloat()
                            val h = size.height.coerceAtLeast(1).toFloat()
                            var cx = ((offset.x / w) * 2f - 1f).coerceIn(-1f, 1f)
                            var cy = (1f - (offset.y / h) * 2f).coerceIn(-1f, 1f)
                            if (kotlin.math.abs(cx) < 0.08f) cx = 0f
                            if (kotlin.math.abs(cy) < 0.08f) cy = 0f
                            localColor = cx
                            localTone = cy
                            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                            com.kimo.design.tokens.KimoHaptics.performSnapTick(view, true)
                            latestOnLiveDrag(cy, cx, localSkinProtect)
                            latestOnUpdate(cy, cx, localSkinProtect)
                        }
                    }
                    .pointerInput(Unit) {
                        var snappedCenter = false
                        detectDragGestures(
                            onDragStart = {
                                isDragging = true
                                snappedCenter = kotlin.math.abs(localColor) < 0.08f && kotlin.math.abs(localTone) < 0.08f
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                val w = size.width.coerceAtLeast(1).toFloat()
                                val h = size.height.coerceAtLeast(1).toFloat()
                                var cx = ((change.position.x / w) * 2f - 1f).coerceIn(-1f, 1f)
                                var cy = (1f - (change.position.y / h) * 2f).coerceIn(-1f, 1f)
                                val nearZero = kotlin.math.abs(cx) < 0.08f && kotlin.math.abs(cy) < 0.08f
                                if (nearZero) {
                                    cx = 0f
                                    cy = 0f
                                    if (!snappedCenter) {
                                        snappedCenter = true
                                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                                        com.kimo.design.tokens.KimoHaptics.performSnapTick(view, true)
                                    }
                                } else {
                                    snappedCenter = false
                                }
                                localColor = cx
                                localTone = cy
                                latestOnLiveDrag(cy, cx, localSkinProtect)
                            },
                            onDragEnd = {
                                isDragging = false
                                latestOnUpdate(localTone, localColor, localSkinProtect)
                            },
                            onDragCancel = {
                                isDragging = false
                                latestOnUpdate(localTone, localColor, localSkinProtect)
                            }
                        )
                    }
                    .testTag("camera_style_pad_surface")
            ) {
                Canvas(modifier = Modifier.matchParentSize()) {
                    val gridCount = 9
                    val padInset = 14.dp.toPx()
                    val innerW = (size.width - padInset * 2f).coerceAtLeast(1f)
                    val innerH = (size.height - padInset * 2f).coerceAtLeast(1f)

                    // Active puck position
                    val px = padInset + ((localColor + 1f) * 0.5f).coerceIn(0f, 1f) * innerW
                    val py = padInset + ((1f - localTone) * 0.5f).coerceIn(0f, 1f) * innerH
                    val influenceRadius = 48.dp.toPx()
                    val minRadius = 1.5.dp.toPx()
                    val maxRadius = 3.8.dp.toPx()

                    // Center axes hairlines
                    drawLine(
                        color = Color.White.copy(alpha = 0.14f),
                        start = Offset(size.width * 0.5f, padInset * 0.6f),
                        end = Offset(size.width * 0.5f, size.height - padInset * 0.6f),
                        strokeWidth = 1.dp.toPx()
                    )
                    drawLine(
                        color = Color.White.copy(alpha = 0.14f),
                        start = Offset(padInset * 0.6f, size.height * 0.5f),
                        end = Offset(size.width - padInset * 0.6f, size.height * 0.5f),
                        strokeWidth = 1.dp.toPx()
                    )

                    // 9x9 dynamic radial-falloff dot matrix
                    for (r in 0 until gridCount) {
                        val dy = padInset + innerH * (r.toFloat() / (gridCount - 1))
                        for (c in 0 until gridCount) {
                            val dx = padInset + innerW * (c.toFloat() / (gridCount - 1))
                            val dist = hypot(dx - px, dy - py)
                            val influence = (1f - (dist / influenceRadius)).coerceIn(0f, 1f)
                            val radius = minRadius + (maxRadius - minRadius) * influence
                            val dotAlpha = 0.25f + (0.95f - 0.25f) * influence
                            val isCenterDot = (r == gridCount / 2 && c == gridCount / 2)
                            val dotColor = when {
                                influence > 0.35f -> androidx.compose.ui.graphics.lerp(
                                    Color.White.copy(alpha = dotAlpha),
                                    Color(0xFFFFD60A).copy(alpha = dotAlpha),
                                    (influence - 0.35f) / 0.65f
                                )
                                isCenterDot -> Color(0xFFFFD60A).copy(alpha = 0.65f)
                                else -> Color.White.copy(alpha = dotAlpha)
                            }
                            drawCircle(
                                color = dotColor,
                                radius = radius,
                                center = Offset(dx, dy)
                            )
                        }
                    }

                    // Vector tether from origin to puck
                    drawLine(
                        color = Color(0xFFFFD60A).copy(alpha = 0.60f),
                        start = Offset(size.width * 0.5f, size.height * 0.5f),
                        end = Offset(px, py),
                        strokeWidth = 1.5.dp.toPx()
                    )
                    // Translucent gold aura + crisp white ring + #FFD60A core puck
                    drawCircle(
                        color = Color(0xFFFFD60A).copy(alpha = 0.24f),
                        radius = 14.dp.toPx(),
                        center = Offset(px, py)
                    )
                    drawCircle(
                        color = Color.White,
                        radius = 7.5.dp.toPx(),
                        center = Offset(px, py)
                    )
                    drawCircle(
                        color = Color(0xFFFFD60A),
                        radius = 4.2.dp.toPx(),
                        center = Offset(px, py)
                    )
                }
            }
        }
    }
}

@Composable
private fun RetouchToolContent(
    retouch: RetouchConfig,
    onUpdate: ((RetouchConfig) -> RetouchConfig) -> Unit,
    onReset: () -> Unit
) {
    var selectedParamId by remember { mutableStateOf("smooth") }
    val params = remember(retouch) {
        listOf(
            com.kimo.design.components.ProAdjustParam(
                id = "smooth",
                label = "Glow",
                icon = AppIcons.Sparkle,
                value = retouch.skinSmoothing,
                range = 0f..1f,
                displayInt = (retouch.skinSmoothing * 100f).roundToInt(),
                bipolar = false
            ),
            com.kimo.design.components.ProAdjustParam(
                id = "contrast",
                label = "Contrast",
                icon = EditorIcons.AdjustContrast,
                value = retouch.contrast,
                range = -0.30f..0.30f,
                displayInt = (retouch.contrast / 0.30f * 100f).roundToInt(),
                bipolar = true
            ),
            com.kimo.design.components.ProAdjustParam(
                id = "exposure",
                label = "Exposure",
                icon = EditorIcons.AdjustExposure,
                value = retouch.exposure,
                range = -0.35f..0.35f,
                displayInt = (retouch.exposure / 0.35f * 100f).roundToInt(),
                bipolar = true
            ),
            com.kimo.design.components.ProAdjustParam(
                id = "warmth",
                label = "Warmth",
                icon = EditorIcons.AdjustTemperature,
                value = retouch.colorBalance,
                range = -0.40f..0.40f,
                displayInt = (retouch.colorBalance / 0.40f * 100f).roundToInt(),
                bipolar = true
            ),
            com.kimo.design.components.ProAdjustParam(
                id = "brightness",
                label = "Bright",
                icon = EditorIcons.AdjustSaturation,
                value = retouch.brightness,
                range = -0.35f..0.35f,
                displayInt = (retouch.brightness / 0.35f * 100f).roundToInt(),
                bipolar = true
            )
        )
    }
    val activeParam = params.firstOrNull { it.id == selectedParamId } ?: params.first()

    com.kimo.design.components.KimoProAdjustStrip(
        params = params,
        selectedParamId = activeParam.id,
        onSelectParam = { selectedParamId = it.id },
        onResetAll = onReset,
        testTagPrefix = "camera_retouch"
    )

    com.kimo.design.components.KimoPrecisionRulerSlider(
        label = activeParam.label,
        valueText = if (activeParam.displayInt > 0 && activeParam.bipolar) "+${activeParam.displayInt}" else "${activeParam.displayInt}",
        value = activeParam.value,
        valueRange = activeParam.range,
        bipolar = activeParam.bipolar,
        onValueChange = { v ->
            onUpdate { cur ->
                when (activeParam.id) {
                    "smooth" -> cur.copy(enabled = true, skinSmoothing = v)
                    "contrast" -> cur.copy(enabled = true, contrast = v)
                    "exposure" -> cur.copy(enabled = true, exposure = v)
                    "warmth" -> cur.copy(enabled = true, colorBalance = v)
                    "brightness" -> cur.copy(enabled = true, brightness = v)
                    else -> cur
                }
            }
        },
        testTag = "camera_retouch_precision_slider"
    )
}

@Composable
private fun EffectsToolContent(
    state: CameraUiState,
    liveTileBitmapProvider: () -> ImageBitmap?,
    onSelect: (CameraEffectKind) -> Unit,
    onSelectOpener: (String?) -> Unit,
    onOpenOpenerEditDrawer: (Boolean) -> Unit,
    onIntensity: (Float) -> Unit,
    onReset: () -> Unit,
    onOpenAiModels: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(if (state.activeOpenerId != null && !state.activeEffect.enabled) 1 else 0) }
    val tabLabels = remember { listOf("Effects", "Openers") }

    EditsUnderlineTabRow(
        items = tabLabels,
        selectedItem = tabLabels[selectedTab],
        labelProvider = { it },
        onSelect = { selectedTab = tabLabels.indexOf(it).coerceAtLeast(0) },
        darkChrome = true,
        testTagPrefix = "camera_effects_tab"
    )

    if (selectedTab == 0) {
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 2.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(items = CameraEffectKind.entries, key = { it.name }) { kind ->
                val unavailableAi = kind.requiresOptionalModel && !state.segmentationModelInstalled
                val selected = state.activeEffect.kind == kind && (kind == CameraEffectKind.NONE || state.activeEffect.enabled)
                val gradeSpec = remember(kind) {
                    cameraEffectToColorGradeSpec(
                        kind = kind,
                        intensity = 0.72f
                    )
                }
                KimoLiveFilterTile(
                    label = if (unavailableAi) "Get Blur" else kind.label,
                    gradeSpec = gradeSpec,
                    liveBitmapProvider = liveTileBitmapProvider,
                    selected = selected,
                    blurRadius = if (kind == CameraEffectKind.BG_BLUR) 1.5.dp else 0.dp,
                    grainAmount = if (kind == CameraEffectKind.SUBTLE_GRAIN) 0.55f else 0f,
                    darkChrome = true,
                    tileWidth = 72.dp,
                    previewHeight = 96.dp,
                    onClick = {
                        if (unavailableAi) onOpenAiModels() else onSelect(kind)
                    },
                    testTag = "camera_effect_${kind.name.lowercase()}"
                )
            }
        }
        if (state.activeEffect.enabled && state.activeEffect.kind != CameraEffectKind.NONE) {
            com.kimo.design.components.KimoPrecisionRulerSlider(
                label = state.activeEffect.kind.label,
                valueText = "${(state.activeEffect.intensity * 100).roundToInt()}",
                value = state.activeEffect.intensity,
                valueRange = 0f..1f,
                bipolar = false,
                onValueChange = onIntensity,
                testTag = "camera_effect_precision_slider"
            )
            CameraCompactActionPill(
                label = "Reset",
                icon = AppIcons.Reset,
                onClick = onReset,
                testTag = "camera_effect_reset"
            )
        }
    } else {
        // Minimal Opener Cards (zero heavy borders, crisp visual preview, no inline text inputs)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                onClick = { onSelectOpener(null) },
                shape = RoundedCornerShape(14.dp),
                color = Color.White.copy(alpha = if (state.activeOpenerId == null) 0.16f else 0.06f),
                border = if (state.activeOpenerId == null) BorderStroke(1.5.dp, Color.White) else null,
                modifier = Modifier
                    .size(width = 68.dp, height = 64.dp)
                    .testTag("camera_opener_none")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "None",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = if (state.activeOpenerId == null) 1f else 0.72f),
                        fontWeight = FontWeight.Medium
                    )
                }
            }
            BuiltInTitleCards.cards.forEach { card ->
                val selected = state.activeOpenerId == card.id
                Surface(
                    onClick = { onSelectOpener(card.id) },
                    shape = RoundedCornerShape(14.dp),
                    color = Color(card.backgroundHex).copy(alpha = 0.88f),
                    border = if (selected) BorderStroke(1.5.dp, Color.White) else null,
                    modifier = Modifier
                        .size(width = 104.dp, height = 64.dp)
                        .testTag("camera_opener_${card.id}")
                ) {
                    Column(
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 18.dp, height = 2.5.dp)
                                .clip(CircleShape)
                                .background(Color(card.accentHex))
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = card.title,
                            style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.5.sp),
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = card.animationLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                            color = Color.White.copy(alpha = 0.56f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        state.activeOpener?.let { activeOpener ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White.copy(alpha = 0.07f))
                    .clickable { onOpenOpenerEditDrawer(false) }
                    .padding(horizontal = 12.dp, vertical = 9.dp)
                    .testTag("camera_opener_open_drawer_btn"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Tap opener text on screen to edit style",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.82f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "Customize",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color(activeOpener.accentHex)
                )
            }
        }
    }
}

/**
 * Reusable Bottom Drawer for dynamic tap-on-text Camera Opener customization.
 * Opens whenever the creator taps the live opener title/subtitle on the viewfinder
 * or taps Customize in the Openers tab.
 */
@Composable
fun CameraOpenerEditDrawer(
    opener: TitleCardSpec,
    focusSubtitle: Boolean,
    onUpdateText: (title: String, subtitle: String, durationSec: Int) -> Unit,
    onUpdateStyle: (textColorHex: Long?, accentHex: Long?, scale: Float?) -> Unit,
    onRemoveOpener: () -> Unit,
    onDismiss: () -> Unit
) {
    val titleFocusRequester = remember { FocusRequester() }
    val subtitleFocusRequester = remember { FocusRequester() }

    LaunchedEffect(focusSubtitle) {
        runCatching {
            if (focusSubtitle) subtitleFocusRequester.requestFocus()
        }
    }

    StudioBottomDrawer(
        onDismiss = onDismiss,
        containerColor = KimoPalette.CameraTraySurface,
        contentColor = Color.White,
        modifier = Modifier.testTag("camera_opener_edit_drawer")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Customize Opener",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        onClick = onRemoveOpener,
                        shape = CircleShape,
                        color = KimoPalette.ErrorCoral.copy(alpha = 0.16f),
                        modifier = Modifier.testTag("camera_opener_remove_btn")
                    ) {
                        Text(
                            text = "Remove",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = KimoPalette.ErrorCoral,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                    Surface(
                        onClick = onDismiss,
                        shape = CircleShape,
                        color = Color.White,
                        modifier = Modifier.testTag("camera_opener_edit_done_btn")
                    ) {
                        Text(
                            text = "Done",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.Black,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            OutlinedTextField(
                value = opener.title,
                onValueChange = { onUpdateText(it, opener.subtitle, opener.durationSec) },
                label = { Text("Headline", fontSize = 11.sp, color = Color.White.copy(alpha = 0.7f)) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = Color(opener.accentHex),
                    unfocusedBorderColor = Color.White.copy(alpha = 0.22f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(titleFocusRequester)
                    .testTag("camera_opener_title_input")
            )

            OutlinedTextField(
                value = opener.subtitle,
                onValueChange = { onUpdateText(opener.title, it, opener.durationSec) },
                label = { Text("Subtitle", fontSize = 11.sp, color = Color.White.copy(alpha = 0.7f)) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = Color(opener.accentHex),
                    unfocusedBorderColor = Color.White.copy(alpha = 0.22f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(subtitleFocusRequester)
                    .testTag("camera_opener_subtitle_input")
            )

            KimoColorPaletteRow(
                label = "Text",
                selectedHex = opener.textColorHex,
                onSelectHex = { hex -> onUpdateStyle(hex, null, null) },
                darkChrome = true,
                pickerTitle = "Opener Text Color",
                testTagPrefix = "camera_opener_text_color"
            )

            KimoColorPaletteRow(
                label = "Accent",
                selectedHex = opener.accentHex,
                onSelectHex = { hex -> onUpdateStyle(null, hex, null) },
                darkChrome = true,
                pickerTitle = "Opener Accent Color",
                testTagPrefix = "camera_opener_accent_color"
            )

            DarkSlider(
                label = "Size",
                valueText = "${(opener.scale * 100).roundToInt()}%",
                value = opener.scale,
                range = 0.75f..1.45f,
                onChange = { sc -> onUpdateStyle(null, null, sc) }
            )

            DarkSlider(
                label = "Duration",
                valueText = "${opener.durationSec}s",
                value = opener.durationSec.toFloat(),
                range = 2f..6f,
                onChange = { sec -> onUpdateText(opener.title, opener.subtitle, sec.roundToInt()) }
            )

            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun CameraCompactActionPill(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = Color.White.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
        modifier = Modifier.testTag(testTag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
        ) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun DarkSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    StudioSlider(
        label = label,
        valueText = valueText,
        value = value,
        onValueChange = onChange,
        valueRange = range,
        compact = true,
        activeColor = MaterialTheme.colorScheme.primary,
        inactiveColor = Color.White.copy(alpha = 0.18f),
        labelColor = Color.White.copy(alpha = 0.85f),
        valueTextColor = Color.White,
        thumbIdleColor = Color.White,
        testTag = "camera_dark_slider_${label.lowercase().replace(" ", "_")}"
    )
}

@Composable
private fun DarkToggle(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.9f), modifier = Modifier.weight(1f))
        StudioExpressiveSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            testTag = "camera_dark_switch_${label.lowercase().replace(" ", "_")}"
        )
    }
}

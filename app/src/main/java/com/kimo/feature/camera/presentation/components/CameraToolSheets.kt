package com.kimo.feature.camera.presentation.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import com.kimo.design.components.StudioBottomDrawer
import com.kimo.design.components.StudioExpressiveSwitch
import com.kimo.design.components.StudioIconButton
import com.kimo.design.components.StudioSelectableChip
import com.kimo.design.components.StudioSlider
import com.kimo.design.tokens.KimoPalette
import androidx.compose.runtime.getValue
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
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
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
                                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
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
    onDismiss: () -> Unit,
    onUpdateGreenScreen: ((GreenScreenConfig) -> GreenScreenConfig) -> Unit,
    onSetGreenScreenColor: (GreenScreenKeyColor) -> Unit,
    onSelectGreenScreenBackdrop: (String, String) -> Unit = { _, _ -> },
    onPickGreenScreenImage: () -> Unit,
    onPickGreenScreenVideo: () -> Unit,
    onOpenAiModels: () -> Unit,
    onSetTimerMode: (TimerCountdownMode) -> Unit,
    onSetCustomTimerSec: (Int) -> Unit,
    onSetTimerAudioTick: (Boolean) -> Unit,
    onSetTimerHapticTick: (Boolean) -> Unit,
    onSetSpeedMode: (CameraSpeedMode) -> Unit,
    onSelectFilter: (String) -> Unit,
    onSetFilterIntensity: (Float) -> Unit,
    onToggleFavoriteFilter: (String) -> Unit,
    onResetFilter: () -> Unit,
    onUpdateRetouch: ((RetouchConfig) -> RetouchConfig) -> Unit,
    onResetRetouch: () -> Unit,
    onSelectEffect: (CameraEffectKind) -> Unit,
    onSelectOpener: (String?) -> Unit = {},
    onUpdateOpenerCustomization: (title: String, subtitle: String, durationSec: Int) -> Unit = { _, _, _ -> },
    onSetEffectIntensity: (Float) -> Unit,
    onResetEffect: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeTool = state.activeTool ?: return
    if (activeTool == CameraTool.MUSIC || activeTool == CameraTool.TELEPROMPTER) return

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = KimoPalette.CameraTraySurface.copy(alpha = 0.94f),
        tonalElevation = 6.dp,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .testTag("camera_tool_sheet_${activeTool.name.lowercase()}")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 330.dp)
                .verticalScroll(rememberScrollState())
                .padding(14.dp)
        ) {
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

            when (activeTool) {
                CameraTool.GREEN_SCREEN -> GreenScreenToolContent(
                    config = state.greenScreen,
                    visionModelLabel = state.selectedVisionModelLabel,
                    onOpenAiModels = onOpenAiModels,
                    onUpdate = onUpdateGreenScreen,
                    onSetColor = onSetGreenScreenColor,
                    onSelectBackdrop = onSelectGreenScreenBackdrop,
                    onPickImage = onPickGreenScreenImage,
                    onPickVideo = onPickGreenScreenVideo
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
                    favorites = state.favoriteFilterIds,
                    liveTileBitmap = liveTileBitmap,
                    onSelect = onSelectFilter,
                    onIntensity = onSetFilterIntensity,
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
                    liveTileBitmap = liveTileBitmap,
                    onSelect = onSelectEffect,
                    onSelectOpener = onSelectOpener,
                    onUpdateOpenerCustomization = onUpdateOpenerCustomization,
                    onIntensity = onSetEffectIntensity,
                    onReset = onResetEffect,
                    onOpenAiModels = onOpenAiModels
                )
                CameraTool.MUSIC, CameraTool.TELEPROMPTER -> Unit
            }
        }
    }
}

@Composable
private fun GreenScreenToolContent(
    config: GreenScreenConfig,
    visionModelLabel: String?,
    onOpenAiModels: () -> Unit,
    onUpdate: ((GreenScreenConfig) -> GreenScreenConfig) -> Unit,
    onSetColor: (GreenScreenKeyColor) -> Unit,
    onSelectBackdrop: (String, String) -> Unit,
    onPickImage: () -> Unit,
    onPickVideo: () -> Unit
) {
    CameraCompactActionPill(
        label = "Vision: ${visionModelLabel ?: "None (Tap to choose)"}",
        icon = AppIcons.Sparkle,
        onClick = onOpenAiModels,
        testTag = "camera_gs_vision_model_pill"
    )
    DarkToggle("Enable Green Screen", config.enabled) { v ->
        onUpdate { it.copy(enabled = v) }
    }
    DarkToggle("Subject Cutout (AI / Meta Edits)", config.useOfflinePersonSegmentation) { v ->
        onUpdate { it.copy(useOfflinePersonSegmentation = v, enabled = true) }
    }

    // Studio Preset Backdrops row (defaults to Chroma Green #00B140)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        BuiltInGreenScreenBackdrops.presets.forEach { preset ->
            val selected = config.enabled && config.backgroundLocalPath == null && config.backdropPresetId == preset.id
            Surface(
                onClick = { onSelectBackdrop(preset.id, preset.label) },
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(
                    width = if (selected) 2.dp else 1.dp,
                    color = if (selected) Color.White else Color.White.copy(alpha = 0.2f)
                ),
                modifier = Modifier
                    .size(width = 76.dp, height = 42.dp)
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
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }
    }

    if (!config.useOfflinePersonSegmentation) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GreenScreenKeyColor.entries.forEach { color ->
                val selected = config.keyColor == color
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color(color.swatchHex))
                        .border(if (selected) 2.5.dp else 1.dp, Color.White, CircleShape)
                        .clickable { onSetColor(color) }
                        .testTag("camera_gs_color_${color.name.lowercase()}")
                )
            }
            Text(config.keyColor.label, style = MaterialTheme.typography.labelSmall, color = Color.White)
        }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CameraCompactActionPill(
            label = "Photo BG",
            icon = MediaIcons.Image,
            onClick = onPickImage,
            testTag = "camera_gs_pick_image"
        )
        CameraCompactActionPill(
            label = "Video BG",
            icon = MediaIcons.Video,
            onClick = onPickVideo,
            testTag = "camera_gs_pick_video"
        )
    }

    DarkSlider("Subject Size", "${(config.subjectScale * 100).roundToInt()}%", config.subjectScale, 0.55f..1.85f) { v ->
        onUpdate { it.copy(subjectScale = v, enabled = true) }
    }
    DarkSlider(
        if (config.useOfflinePersonSegmentation) "Cutout Sensitivity" else "Chroma Threshold",
        "${(config.threshold * 100).roundToInt()}%",
        config.threshold,
        0.05f..0.85f
    ) { v ->
        onUpdate { it.copy(threshold = v, enabled = true) }
    }
    DarkSlider("Edge Softness", "${(config.edgeSoftness * 100).roundToInt()}%", config.edgeSoftness, 0.01f..0.45f) { v ->
        onUpdate { it.copy(edgeSoftness = v) }
    }
    if (!config.useOfflinePersonSegmentation) {
        DarkSlider("Spill Suppression", "${(config.spillSuppression * 100).roundToInt()}%", config.spillSuppression, 0f..1f) { v ->
            onUpdate { it.copy(spillSuppression = v) }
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
    favorites: Set<String>,
    liveTileBitmap: ImageBitmap?,
    onSelect: (String) -> Unit,
    onIntensity: (Float) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onReset: () -> Unit
) {
    var selectedCategory by remember { mutableStateOf<CameraFilterCategory?>(null) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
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

    val visible = remember(selectedCategory) {
        if (selectedCategory == null) CameraFilterCatalog.presets
        else CameraFilterCatalog.presets.filter { it.category == selectedCategory || it.id == CameraFilterCatalog.NONE.id }
    }

    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 2.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(items = visible, key = { it.id }) { preset ->
            val selected = preset.id == activeId
            val isFav = preset.id in favorites
            val effectiveIntensity = if (selected) intensity else 1f
            val tileGrade = remember(preset.id, effectiveIntensity) {
                cameraFilterToColorGradeSpec(
                    preset = preset,
                    intensity = effectiveIntensity
                )
            }
            KimoLiveFilterTile(
                label = preset.name,
                gradeSpec = tileGrade,
                liveBitmap = null,
                selected = selected,
                showFavoriteButton = preset.id != CameraFilterCatalog.NONE.id,
                isFavorite = isFav,
                onToggleFavorite = { onToggleFavorite(preset.id) },
                accentHintColor = Color(preset.previewSwatchHex),
                darkChrome = true,
                tileWidth = 72.dp,
                previewHeight = 96.dp,
                onClick = { onSelect(preset.id) },
                testTag = "camera_filter_${preset.id}"
            )
        }
    }

    if (activeId != CameraFilterCatalog.NONE.id) {
        DarkSlider("Intensity", "${(intensity * 100).roundToInt()}%", intensity, 0f..1f, onIntensity)
        CameraCompactActionPill(
            label = "Reset",
            icon = AppIcons.Reset,
            onClick = onReset,
            testTag = "camera_filter_reset"
        )
    }
}

@Composable
private fun RetouchToolContent(
    retouch: RetouchConfig,
    onUpdate: ((RetouchConfig) -> RetouchConfig) -> Unit,
    onReset: () -> Unit
) {
    DarkToggle("GPU Retouch", retouch.enabled) { v -> onUpdate { it.copy(enabled = v) } }
    DarkSlider("Smooth", "${(retouch.skinSmoothing * 100).roundToInt()}%", retouch.skinSmoothing, 0f..1f) { v ->
        onUpdate { it.copy(enabled = true, skinSmoothing = v) }
    }
    DarkSlider("Brightness", String.format("%+.0f%%", retouch.brightness * 100), retouch.brightness, -0.35f..0.35f) { v ->
        onUpdate { it.copy(enabled = true, brightness = v) }
    }
    DarkSlider("Exposure", String.format("%+.0f%%", retouch.exposure * 100), retouch.exposure, -0.35f..0.35f) { v ->
        onUpdate { it.copy(enabled = true, exposure = v) }
    }
    DarkSlider("Contrast", String.format("%+.0f%%", retouch.contrast * 100), retouch.contrast, -0.30f..0.30f) { v ->
        onUpdate { it.copy(enabled = true, contrast = v) }
    }
    DarkSlider("Balance", String.format("%+.0f%%", retouch.colorBalance * 100), retouch.colorBalance, -0.40f..0.40f) { v ->
        onUpdate { it.copy(enabled = true, colorBalance = v) }
    }
    CameraCompactActionPill(
        label = "Reset",
        icon = AppIcons.Reset,
        onClick = onReset,
        testTag = "camera_retouch_reset"
    )
}

@Composable
private fun EffectsToolContent(
    state: CameraUiState,
    liveTileBitmap: ImageBitmap?,
    onSelect: (CameraEffectKind) -> Unit,
    onSelectOpener: (String?) -> Unit,
    onUpdateOpenerCustomization: (title: String, subtitle: String, durationSec: Int) -> Unit,
    onIntensity: (Float) -> Unit,
    onReset: () -> Unit,
    onOpenAiModels: () -> Unit
) {
    CameraCompactActionPill(
        label = "Vision: ${state.selectedVisionModelLabel ?: "None (Tap to choose)"}",
        icon = AppIcons.Sparkle,
        onClick = onOpenAiModels,
        testTag = "camera_effects_vision_model_pill"
    )
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 2.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(items = CameraEffectKind.entries, key = { it.name }) { kind ->
            val unavailableAi = kind.requiresOptionalModel && !state.segmentationModelInstalled
            val selected = state.activeEffect.kind == kind && (kind == CameraEffectKind.NONE || state.activeEffect.enabled)
            val effectiveIntensity = if (selected) state.activeEffect.intensity else 0.7f
            val gradeSpec = remember(kind, effectiveIntensity) {
                cameraEffectToColorGradeSpec(
                    kind = kind,
                    intensity = effectiveIntensity
                )
            }
            KimoLiveFilterTile(
                label = if (unavailableAi) "Get Blur" else kind.label,
                gradeSpec = gradeSpec,
                liveBitmap = null,
                selected = selected,
                blurRadius = if (kind == CameraEffectKind.BG_BLUR) 2.5.dp else 0.dp,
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
        DarkSlider(
            label = "Intensity",
            valueText = "${(state.activeEffect.intensity * 100).roundToInt()}%",
            value = state.activeEffect.intensity,
            range = 0f..1f,
            onChange = onIntensity
        )
        CameraCompactActionPill(
            label = "Reset",
            icon = AppIcons.Reset,
            onClick = onReset,
            testTag = "camera_effect_reset"
        )
    }

    Text(
        text = "Openers (Live Viewfinder & Editor Text)",
        style = MaterialTheme.typography.labelSmall,
        color = Color.White.copy(alpha = 0.78f),
        maxLines = 1,
        softWrap = false
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            onClick = { onSelectOpener(null) },
            shape = RoundedCornerShape(12.dp),
            color = Color.White.copy(alpha = 0.08f),
            border = BorderStroke(
                width = if (state.activeOpenerId == null) 2.dp else 1.dp,
                color = if (state.activeOpenerId == null) Color.White else Color.White.copy(alpha = 0.18f)
            ),
            modifier = Modifier
                .width(70.dp)
                .testTag("camera_opener_none")
        ) {
            Column(modifier = Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("None", style = MaterialTheme.typography.labelSmall, color = Color.White, fontWeight = FontWeight.SemiBold)
                Text("Clear", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = Color.White.copy(alpha = 0.6f))
            }
        }
        BuiltInTitleCards.cards.forEach { card ->
            val selected = state.activeOpenerId == card.id
            Surface(
                onClick = { onSelectOpener(card.id) },
                shape = RoundedCornerShape(12.dp),
                color = Color(card.backgroundHex),
                border = BorderStroke(
                    width = if (selected) 2.dp else 1.dp,
                    color = if (selected) Color.White else Color(card.accentHex).copy(alpha = 0.65f)
                ),
                modifier = Modifier
                    .width(114.dp)
                    .testTag("camera_opener_${card.id}")
            ) {
                Column(modifier = Modifier.padding(8.dp)) {
                    Text(
                        text = card.title,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = if (selected) "Active • ${card.animationLabel}" else card.animationLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = Color(card.accentHex),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }

    val activeOpener = state.activeOpener
    if (activeOpener != null) {
        OutlinedTextField(
            value = activeOpener.title,
            onValueChange = { onUpdateOpenerCustomization(it, activeOpener.subtitle, activeOpener.durationSec) },
            label = { Text("Opener Headline", fontSize = 11.sp, color = Color.White.copy(alpha = 0.72f)) },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                focusedBorderColor = Color(activeOpener.accentHex),
                unfocusedBorderColor = Color.White.copy(alpha = 0.24f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("camera_opener_title_input")
        )
        OutlinedTextField(
            value = activeOpener.subtitle,
            onValueChange = { onUpdateOpenerCustomization(activeOpener.title, it, activeOpener.durationSec) },
            label = { Text("Subtitle", fontSize = 11.sp, color = Color.White.copy(alpha = 0.72f)) },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                focusedBorderColor = Color(activeOpener.accentHex),
                unfocusedBorderColor = Color.White.copy(alpha = 0.24f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("camera_opener_subtitle_input")
        )
        DarkSlider(
            label = "Duration",
            valueText = "${activeOpener.durationSec}s",
            value = activeOpener.durationSec.toFloat(),
            range = 2f..6f,
            onChange = { sec -> onUpdateOpenerCustomization(activeOpener.title, activeOpener.subtitle, sec.roundToInt()) }
        )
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

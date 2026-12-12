package com.kimo.features.studio

import android.media.MediaPlayer
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.kimo.core.audio.MusicMoodFilter
import com.kimo.core.audio.MusicSourceFilter
import com.kimo.core.audio.OpenSourceMusicRepository
import com.kimo.core.audio.SoundCategory
import com.kimo.core.audio.SoundLibraryCatalog
import com.kimo.core.audio.SoundLibraryItem
import com.kimo.core.audio.StudioMusicTrack
import com.kimo.core.audio.VideoAudioExtractor
import com.kimo.core.model.TrackType
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.AudioIcons
import com.kimo.core.ui.icons.MediaIcons
import com.kimo.design.components.EditsMediaPreviewRow
import com.kimo.design.components.EditsSearchPill
import com.kimo.design.components.EditsSheetHeader
import com.kimo.design.components.EditsUnderlineTabRow
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.components.StudioBottomDrawer
import com.kimo.design.tokens.KimoSpacing
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

private enum class MusicLibraryTab(
    val label: String,
    val mood: MusicMoodFilter,
    val source: MusicSourceFilter = MusicSourceFilter.ALL
) {
    SAVED("Saved", MusicMoodFilter.FEATURED),
    DEVICE("Device", MusicMoodFilter.FEATURED, MusicSourceFilter.OFFLINE),
    FOR_YOU("For you", MusicMoodFilter.FEATURED),
    TRENDING("Trending", MusicMoodFilter.UPBEAT),
    ORIGINAL("Original", MusicMoodFilter.CINEMATIC, MusicSourceFilter.OFFLINE),
    ROYALTY_FREE("Royalty-free", MusicMoodFilter.LOFI)
}

/**
 * Dedicated Studio Music Library Drawer cleanly separated from Sound FX.
 * Uses reusable Edits primitives, OpenSourceMusicRepository (Openverse + Internet Archive + CC0 Originals),
 * and local device audio import.
 */
@Composable
fun StudioMusicLibraryDrawer(
    hapticsEnabled: Boolean,
    onAddMusicToTimeline: (SoundLibraryItem, Long) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val musicRepository = remember(context) { OpenSourceMusicRepository(context) }

    var prefs by remember { mutableStateOf(SoundLibraryCatalog.loadPrefs(context)) }
    var selectedTab by rememberSaveable { mutableStateOf(MusicLibraryTab.FOR_YOU) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var tracks by remember { mutableStateOf<List<StudioMusicTrack>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var previewingId by remember { mutableStateOf<String?>(null) }
    var busyAddId by remember { mutableStateOf<String?>(null) }
    var isExtractingAudio by remember { mutableStateOf(false) }

    val mediaPlayer = remember { MediaPlayer() }
    var playerReleased by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            playerReleased = true
            runCatching {
                if (mediaPlayer.isPlaying) mediaPlayer.stop()
                mediaPlayer.release()
            }
        }
    }

    fun stopPreview() {
        if (!playerReleased) {
            runCatching {
                if (mediaPlayer.isPlaying) mediaPlayer.stop()
                mediaPlayer.reset()
            }
        }
        previewingId = null
    }

    fun togglePreview(track: StudioMusicTrack) {
        if (previewingId == track.id) {
            stopPreview()
            return
        }
        scope.launch {
            previewingId = track.id
            val file = musicRepository.ensureLocalFile(track)
            val dataSource = file?.absolutePath ?: track.previewUrl
            if (dataSource.isNullOrBlank() || playerReleased) {
                previewingId = null
                return@launch
            }
            runCatching {
                mediaPlayer.reset()
                mediaPlayer.setDataSource(dataSource)
                mediaPlayer.setOnErrorListener { mp, _, _ ->
                    runCatching { mp.reset() }
                    previewingId = null
                    true
                }
                mediaPlayer.setOnCompletionListener { previewingId = null }
                mediaPlayer.setOnPreparedListener { mp ->
                    if (!playerReleased) {
                        runCatching { mp.start() }.onFailure { previewingId = null }
                    }
                }
                mediaPlayer.prepareAsync()
            }.onFailure {
                previewingId = null
            }
        }
    }

    val importAudioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val imported = SoundLibraryCatalog.importUserSoundFromUri(context, uri)
                if (imported != null) {
                    prefs = SoundLibraryCatalog.loadPrefs(context)
                    selectedTab = MusicLibraryTab.DEVICE
                }
            }
        }
    }

    val extractVideoAudioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                isExtractingAudio = true
                val extracted = VideoAudioExtractor.extractAudioFromVideoUri(
                    context = context,
                    videoUri = uri,
                    targetTrackType = TrackType.MUSIC
                )
                isExtractingAudio = false
                if (extracted != null) {
                    prefs = SoundLibraryCatalog.loadPrefs(context)
                    selectedTab = MusicLibraryTab.DEVICE
                }
            }
        }
    }

    LaunchedEffect(selectedTab, searchQuery, prefs.userImportedItems.size) {
        if (selectedTab == MusicLibraryTab.DEVICE) {
            val q = searchQuery.trim().lowercase()
            tracks = prefs.userImportedItems
                .filter { q.isEmpty() || it.name.lowercase().contains(q) }
                .map { item ->
                    StudioMusicTrack(
                        id = item.id,
                        title = item.name,
                        artist = "Device Audio",
                        source = MusicSourceFilter.OFFLINE,
                        categoryLabel = "Device",
                        durationMs = item.durationMs.coerceAtLeast(1_000L),
                        previewUrl = null,
                        downloadUrl = null,
                        localPath = item.localPath,
                        licenseLabel = "Device File",
                        accentColorHex = 0xFF38BDF8L,
                        offlineItem = item
                    )
                }
            isLoading = false
            return@LaunchedEffect
        }
        if (searchQuery.isNotBlank()) delay(220L)
        isLoading = true
        val loaded = musicRepository.searchCatalog(
            query = searchQuery,
            mood = selectedTab.mood,
            source = selectedTab.source
        )
        tracks = if (selectedTab == MusicLibraryTab.SAVED) {
            loaded.filter { it.id in prefs.favoriteIds }
        } else {
            loaded
        }
        isLoading = false
    }

    StudioBottomDrawer(onDismiss = {
        stopPreview()
        onDismiss()
    }) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 620.dp)
                .padding(bottom = KimoSpacing.md)
                .testTag("studio_music_library_drawer"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            EditsSheetHeader(
                title = "Music",
                trailingContent = {
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                        StudioBorderlessButton(
                            text = if (isExtractingAudio) "Extracting…" else "Extract",
                            leadingIcon = MediaIcons.VideoFile,
                            enabled = !isExtractingAudio,
                            onClick = {
                                extractVideoAudioLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                )
                            },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "music_library_extract_button"
                        )
                        StudioBorderlessButton(
                            text = "Import",
                            leadingIcon = MediaIcons.FolderOpen,
                            onClick = { importAudioLauncher.launch(arrayOf("audio/*")) },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "music_library_import_button"
                        )
                    }
                },
                confirmIcon = AppIcons.Close,
                confirmContentDescription = "Close music library",
                onConfirmOrDismiss = {
                    stopPreview()
                    onDismiss()
                },
                hapticsEnabled = hapticsEnabled,
                confirmTestTag = "music_library_close"
            )

            EditsSearchPill(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = "Search music…",
                testTag = "music_library_search"
            )

            EditsUnderlineTabRow(
                items = MusicLibraryTab.entries,
                selectedItem = selectedTab,
                labelProvider = { it.label },
                onSelect = { selectedTab = it },
                hapticsEnabled = hapticsEnabled,
                testTagPrefix = "music_tab"
            )

            if (isLoading && tracks.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp),
                    contentAlignment = Alignment.Center
                ) {
                    com.kimo.design.components.StudioLoadingSpinner(size = 26.dp, strokeWidth = 2.5.dp)
                }
            } else if (tracks.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = when (selectedTab) {
                                MusicLibraryTab.SAVED -> "No saved music tracks yet"
                                MusicLibraryTab.DEVICE -> "No imported device tracks yet"
                                else -> "No tracks matched \"$searchQuery\""
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (selectedTab == MusicLibraryTab.DEVICE) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                StudioBorderlessButton(
                                    text = "Import Audio",
                                    leadingIcon = MediaIcons.FolderOpen,
                                    onClick = { importAudioLauncher.launch(arrayOf("audio/*")) },
                                    hapticsEnabled = hapticsEnabled,
                                    testTag = "music_library_empty_import"
                                )
                                StudioBorderlessButton(
                                    text = "Extract Video",
                                    leadingIcon = MediaIcons.VideoFile,
                                    onClick = {
                                        extractVideoAudioLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                        )
                                    },
                                    hapticsEnabled = hapticsEnabled,
                                    testTag = "music_library_empty_extract"
                                )
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    items(tracks, key = { it.id }) { track ->
                        val isSaved = track.id in prefs.favoriteIds
                        val isPlayingTrack = previewingId == track.id
                        val isTrendingStyle = selectedTab == MusicLibraryTab.TRENDING ||
                            selectedTab == MusicLibraryTab.FOR_YOU
                        EditsMediaPreviewRow(
                            title = track.title,
                            subtitle = track.artist,
                            durationLabel = formatMusicDuration(track.durationMs),
                            badgeColor = Color(track.accentColorHex),
                            badgeIcon = AudioIcons.MusicNote,
                            isPlaying = isPlayingTrack,
                            isSaved = isSaved,
                            isLoading = busyAddId == track.id,
                            showTrendingArrow = isTrendingStyle,
                            leadingArtwork = {
                                MusicUniqueCoverArt(
                                    track = track,
                                    isPlaying = isPlayingTrack
                                )
                            },
                            onTogglePreview = { togglePreview(track) },
                            onToggleSave = {
                                val nextFavs = if (isSaved) prefs.favoriteIds - track.id else prefs.favoriteIds + track.id
                                prefs = prefs.copy(favoriteIds = nextFavs)
                                SoundLibraryCatalog.savePrefs(context, prefs)
                            },
                            onAdd = {
                                if (busyAddId != null) return@EditsMediaPreviewRow
                                scope.launch {
                                    busyAddId = track.id
                                    stopPreview()
                                    val file = musicRepository.ensureLocalFile(track)
                                    busyAddId = null
                                    if (file != null) {
                                        val soundItem = track.offlineItem?.copy(
                                            localPath = file.absolutePath,
                                            targetTrackType = TrackType.MUSIC
                                        ) ?: SoundLibraryItem(
                                            id = track.id,
                                            name = track.title,
                                            category = SoundCategory.MUSIC,
                                            durationMs = track.durationMs.coerceAtLeast(3_000L),
                                            localPath = file.absolutePath,
                                            waveformBars = track.waveformBars,
                                            targetTrackType = TrackType.MUSIC,
                                            licenseAttribution = track.licenseLabel
                                        )
                                        onAddMusicToTimeline(soundItem, 500_000L)
                                        onDismiss()
                                    }
                                }
                            },
                            hapticsEnabled = hapticsEnabled,
                            rowTestTag = "music_row_${track.id}",
                            addTestTag = "music_add_${track.id}"
                        )
                    }
                    item { Spacer(modifier = Modifier.height(8.dp)) }
                }
            }
        }
    }
}

private fun formatMusicDuration(durationMs: Long): String {
    val totalSec = (durationMs / 1000L).coerceAtLeast(1L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return String.format(Locale.US, "%d:%02d", mins, secs)
}

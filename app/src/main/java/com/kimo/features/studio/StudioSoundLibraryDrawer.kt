package com.kimo.features.studio

import android.media.MediaPlayer
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import com.kimo.core.audio.SoundCategory
import com.kimo.core.audio.SoundLibraryCatalog
import com.kimo.core.audio.SoundLibraryItem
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
import kotlinx.coroutines.launch
import java.util.Locale

private enum class SfxTab(val label: String) {
    SAVED("Saved"),
    FOR_YOU("For you"),
    TRANSITIONS("Transitions"),
    CINEMATIC("Cinematic"),
    IMPACTS("Action"),
    AMBIENT("Background"),
    UI("UI")
}

/**
 * Dedicated Studio Sound Effects Drawer (cleanly separated from Music Library).
 * Matches the Edits Sound Effects reference: borderless search pill, underline category tabs,
 * colorful icon preview rows with instant preview, save bookmark, and 1-tap add to SFX track.
 */
@Composable
fun StudioSoundLibraryDrawer(
    playheadUs: Long,
    replaceTargetLabel: String? = null,
    hapticsEnabled: Boolean,
    onAddSoundToTimeline: (SoundLibraryItem, Long) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var prefs by remember { mutableStateOf(SoundLibraryCatalog.loadPrefs(context)) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedTab by rememberSaveable { mutableStateOf(SfxTab.FOR_YOU) }
    var previewingSoundId by remember { mutableStateOf<String?>(null) }

    val mediaPlayer = remember { MediaPlayer() }
    var isPlayerReleased by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        onDispose {
            isPlayerReleased = true
            runCatching {
                if (mediaPlayer.isPlaying) mediaPlayer.stop()
                mediaPlayer.release()
            }
        }
    }

    fun stopPreview() {
        if (!isPlayerReleased) {
            runCatching {
                if (mediaPlayer.isPlaying) mediaPlayer.stop()
                mediaPlayer.reset()
            }
        }
        previewingSoundId = null
    }

    fun togglePreview(item: SoundLibraryItem) {
        if (previewingSoundId == item.id) {
            stopPreview()
            return
        }
        scope.launch {
            val readyItem = SoundLibraryCatalog.ensureSoundFileReady(context, item)
            val path = readyItem.localPath ?: return@launch
            if (isPlayerReleased) return@launch
            runCatching {
                mediaPlayer.reset()
                mediaPlayer.setDataSource(path)
                mediaPlayer.setOnErrorListener { mp, _, _ ->
                    runCatching { mp.reset() }
                    previewingSoundId = null
                    true
                }
                mediaPlayer.setOnCompletionListener { previewingSoundId = null }
                mediaPlayer.setOnPreparedListener { mp ->
                    if (!isPlayerReleased) {
                        runCatching {
                            mp.start()
                            previewingSoundId = readyItem.id
                        }.onFailure { previewingSoundId = null }
                    }
                }
                mediaPlayer.prepareAsync()

                val nextRecent = (listOf(readyItem.id) + prefs.recentIds).distinct().take(20)
                prefs = prefs.copy(recentIds = nextRecent)
                SoundLibraryCatalog.savePrefs(context, prefs)
            }.onFailure {
                previewingSoundId = null
            }
        }
    }

    val importSoundLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val imported = SoundLibraryCatalog.importUserSoundFromUri(context, uri)
                if (imported != null) {
                    prefs = SoundLibraryCatalog.loadPrefs(context)
                }
            }
        }
    }

    // Focus strictly on Sound FX + imported clips (Music beds live in StudioMusicLibraryDrawer)
    val allSfxItems = remember(prefs.userImportedItems) {
        val builtInSfx = SoundLibraryCatalog.builtInSounds.filter { it.category != SoundCategory.MUSIC }
        prefs.userImportedItems + builtInSfx
    }

    val filteredItems = remember(allSfxItems, searchQuery, selectedTab, prefs.favoriteIds) {
        val q = searchQuery.trim().lowercase(Locale.getDefault())
        allSfxItems.filter { item ->
            val matchesQuery = q.isEmpty() ||
                item.name.lowercase(Locale.getDefault()).contains(q) ||
                item.category.label.lowercase(Locale.getDefault()).contains(q)
            val matchesTab = when (selectedTab) {
                SfxTab.SAVED -> item.id in prefs.favoriteIds
                SfxTab.FOR_YOU -> true
                SfxTab.TRANSITIONS -> item.category == SoundCategory.TRANSITIONS ||
                    item.category == SoundCategory.WHOOSHES
                SfxTab.CINEMATIC -> item.category == SoundCategory.CINEMATIC
                SfxTab.IMPACTS -> item.category == SoundCategory.IMPACTS ||
                    item.category == SoundCategory.HUMAN_SOUNDS
                SfxTab.AMBIENT -> item.category == SoundCategory.AMBIENT ||
                    item.category == SoundCategory.NATURE ||
                    item.category == SoundCategory.ATMOSPHERE
                SfxTab.UI -> item.category == SoundCategory.UI_SOUNDS
            }
            matchesQuery && matchesTab
        }
    }

    StudioBottomDrawer(onDismiss = {
        stopPreview()
        onDismiss()
    }) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = KimoSpacing.md)
                .testTag("studio_sound_library_drawer"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            EditsSheetHeader(
                title = if (replaceTargetLabel != null) "Replace: $replaceTargetLabel" else "Sound effects",
                trailingContent = {
                    StudioBorderlessButton(
                        text = "Import",
                        leadingIcon = MediaIcons.FolderOpen,
                        onClick = { importSoundLauncher.launch(arrayOf("audio/*")) },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "sound_library_import_button"
                    )
                },
                confirmIcon = AppIcons.Close,
                confirmContentDescription = "Close sound effects",
                onConfirmOrDismiss = {
                    stopPreview()
                    onDismiss()
                },
                hapticsEnabled = hapticsEnabled,
                confirmTestTag = "sound_library_close"
            )

            EditsSearchPill(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = "Search sound effects",
                testTag = "sound_library_search"
            )

            EditsUnderlineTabRow(
                items = SfxTab.entries,
                selectedItem = selectedTab,
                labelProvider = { it.label },
                onSelect = { selectedTab = it },
                hapticsEnabled = hapticsEnabled,
                testTagPrefix = "sfx_tab"
            )

            if (filteredItems.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (selectedTab == SfxTab.SAVED) {
                            "Tap the heart on any sound effect to save it here."
                        } else {
                            "No sound effects matched \"$searchQuery\"."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    items(filteredItems, key = { it.id }) { item ->
                        val isSaved = item.id in prefs.favoriteIds
                        val isRecent = item.id in prefs.recentIds
                        val isPlayingItem = previewingSoundId == item.id
                        val metaLabel = if (isRecent) "${item.category.label} • Recents" else item.category.label
                        EditsMediaPreviewRow(
                            title = item.name,
                            subtitle = metaLabel,
                            durationLabel = formatSfxDuration(item.durationMs),
                            badgeColor = sfxCategoryBadgeColor(item.category),
                            badgeIcon = AudioIcons.Waveform,
                            isPlaying = isPlayingItem,
                            isSaved = isSaved,
                            leadingFrameless = true,
                            leadingArtwork = {
                                SfxUniqueArtworkBadge(
                                    item = item,
                                    isPlaying = isPlayingItem
                                )
                            },
                            onTogglePreview = { togglePreview(item) },
                            onToggleSave = {
                                val nextFavs = if (isSaved) prefs.favoriteIds - item.id else prefs.favoriteIds + item.id
                                prefs = prefs.copy(favoriteIds = nextFavs)
                                SoundLibraryCatalog.savePrefs(context, prefs)
                            },
                            onAdd = {
                                scope.launch {
                                    stopPreview()
                                    val ready = SoundLibraryCatalog.ensureSoundFileReady(context, item)
                                        .copy(targetTrackType = TrackType.SFX)
                                    val nextRecent = (listOf(ready.id) + prefs.recentIds).distinct().take(20)
                                    prefs = prefs.copy(recentIds = nextRecent)
                                    SoundLibraryCatalog.savePrefs(context, prefs)
                                    onAddSoundToTimeline(ready, 150_000L)
                                    onDismiss()
                                }
                            },
                            hapticsEnabled = hapticsEnabled,
                            rowTestTag = "sfx_row_${item.id}",
                            addTestTag = "sound_add_${item.id}"
                        )
                    }
                    item { Spacer(modifier = Modifier.height(8.dp)) }
                }
            }
        }
    }
}

private fun sfxCategoryBadgeColor(category: SoundCategory): Color = when (category) {
    SoundCategory.TRANSITIONS -> Color(0xFF0EA5E9)
    SoundCategory.WHOOSHES -> Color(0xFF38BDF8)
    SoundCategory.CINEMATIC -> Color(0xFF8B5CF6)
    SoundCategory.IMPACTS -> Color(0xFFEF4444)
    SoundCategory.HUMAN_SOUNDS -> Color(0xFFF97316)
    SoundCategory.AMBIENT -> Color(0xFF10B981)
    SoundCategory.NATURE -> Color(0xFF22C55E)
    SoundCategory.ATMOSPHERE -> Color(0xFF6366F1)
    SoundCategory.UI_SOUNDS -> Color(0xFFF59E0B)
    SoundCategory.MUSIC -> Color(0xFFEC4899)
}

private fun formatSfxDuration(durationMs: Long): String {
    val totalSec = (durationMs / 1000.0).coerceAtLeast(0.5)
    return if (totalSec < 60.0) {
        String.format(Locale.US, "0:%02d", totalSec.toInt().coerceAtLeast(1))
    } else {
        val mins = (totalSec / 60).toInt()
        val secs = (totalSec % 60).toInt()
        String.format(Locale.US, "%d:%02d", mins, secs)
    }
}

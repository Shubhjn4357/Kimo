package com.kimo.features.studio
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.AudioIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.core.ui.icons.MediaIcons

import android.media.MediaPlayer
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kimo.core.audio.SoundCategory
import com.kimo.core.audio.SoundLibraryCatalog
import com.kimo.core.audio.SoundLibraryItem
import com.kimo.core.audio.SoundLibraryPrefsSnapshot
import com.kimo.core.audio.SoundSortMode
import com.kimo.core.model.TrackType
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.components.StudioBottomDrawer
import com.kimo.design.components.StudioExpressiveButtonGroup
import com.kimo.design.components.StudioIconButton
import com.kimo.design.components.StudioPrimaryPillButton
import com.kimo.design.components.StudioSelectableChip
import com.kimo.design.components.StudioSurfaceCard
import com.kimo.design.tokens.KimoSpacing
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

private enum class SoundQuickFilter(val label: String) {
    ALL("All"),
    FAVORITES("Favorites"),
    RECENT("Recent")
}

private enum class SoundKindFilter(val label: String) {
    ALL("All Audio"),
    MUSIC("Music Beds"),
    SFX("Sound FX")
}

private enum class SoundFadePreset(val label: String, val durationUs: Long) {
    NONE("No Fade", 0L),
    SMOOTH("0.5s Fade", 500_000L),
    CINEMATIC("1.5s Fade", 1_500_000L)
}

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
    var quickFilter by rememberSaveable { mutableStateOf(SoundQuickFilter.ALL) }
    var kindFilter by rememberSaveable { mutableStateOf(SoundKindFilter.ALL) }
    var fadePreset by rememberSaveable { mutableStateOf(SoundFadePreset.SMOOTH) }
    var selectedCategory by rememberSaveable { mutableStateOf<SoundCategory?>(null) }
    var sortMode by rememberSaveable { mutableStateOf(SoundSortMode.FEATURED) }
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
                mediaPlayer.setOnCompletionListener {
                    previewingSoundId = null
                }
                mediaPlayer.setOnPreparedListener { mp ->
                    if (!isPlayerReleased) {
                        runCatching {
                            mp.start()
                            previewingSoundId = readyItem.id
                        }.onFailure {
                            previewingSoundId = null
                        }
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

    val allItems = remember(prefs.userImportedItems) {
        prefs.userImportedItems + SoundLibraryCatalog.builtInSounds
    }

    val filteredItems = remember(allItems, searchQuery, quickFilter, kindFilter, selectedCategory, sortMode, prefs.favoriteIds, prefs.recentIds) {
        val base = allItems.filter { item ->
            val matchesQuery = searchQuery.isBlank() ||
                item.name.contains(searchQuery, ignoreCase = true) ||
                item.category.label.contains(searchQuery, ignoreCase = true)
            val matchesCategory = selectedCategory == null || item.category == selectedCategory
            val matchesKind = when (kindFilter) {
                SoundKindFilter.ALL -> true
                SoundKindFilter.MUSIC -> item.targetTrackType == TrackType.MUSIC
                SoundKindFilter.SFX -> item.targetTrackType == TrackType.SFX
            }
            val matchesQuick = when (quickFilter) {
                SoundQuickFilter.ALL -> true
                SoundQuickFilter.FAVORITES -> item.id in prefs.favoriteIds
                SoundQuickFilter.RECENT -> item.id in prefs.recentIds
            }
            matchesQuery && matchesCategory && matchesKind && matchesQuick
        }
        when (sortMode) {
            SoundSortMode.FEATURED -> base
            SoundSortMode.DURATION_ASC -> base.sortedBy { it.durationMs }
            SoundSortMode.DURATION_DESC -> base.sortedByDescending { it.durationMs }
            SoundSortMode.NAME -> base.sortedBy { it.name.lowercase(Locale.getDefault()) }
        }
    }

    StudioBottomDrawer(onDismiss = {
        stopPreview()
        onDismiss()
    }) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = KimoSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(KimoSpacing.sm)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = AudioIcons.MusicNote,
                        contentDescription = "Sound Library",
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column {
                        Text(
                            text = if (replaceTargetLabel != null) "Replace Audio: $replaceTargetLabel" else "Sound & SFX Library",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Offline CC0 1.0 SFX + local audio import",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                StudioBorderlessButton(
                    text = "Import",
                    leadingIcon = MediaIcons.FolderOpen,
                    onClick = { importSoundLauncher.launch(arrayOf("audio/*")) },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "sound_library_import_button"
                )
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                leadingIcon = { Icon(AppIcons.Search, contentDescription = null) },
                label = { Text("Search sounds, SFX, music…") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sound_library_search_input")
            )

            // Track-kind tabs (All / Music Beds / Sound FX) + Fade-In/Out presets
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SoundKindFilter.entries.forEach { kind ->
                    StudioSelectableChip(
                        label = kind.label,
                        selected = kindFilter == kind,
                        onClick = { kindFilter = kind },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "sound_kind_${kind.name.lowercase()}"
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                SoundFadePreset.entries.forEach { fade ->
                    StudioSelectableChip(
                        label = fade.label,
                        selected = fadePreset == fade,
                        onClick = { fadePreset = fade },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "sound_fade_${fade.name.lowercase()}"
                    )
                }
            }

            // Quick filters + Sort
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SoundQuickFilter.entries.forEach { qf ->
                    StudioSelectableChip(
                        label = qf.label,
                        selected = quickFilter == qf,
                        onClick = { quickFilter = qf },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "sound_filter_${qf.name.lowercase()}"
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                StudioExpressiveButtonGroup(
                    items = SoundSortMode.entries,
                    selectedItem = sortMode,
                    labelFor = { it.label },
                    onSelect = { sortMode = it },
                    scrollable = false,
                    hapticsEnabled = hapticsEnabled,
                    testTagPrefix = "sound_sort"
                )
            }

            // All 10 Categories strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StudioSelectableChip(
                    label = "All Categories",
                    selected = selectedCategory == null,
                    onClick = { selectedCategory = null },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "sound_cat_all"
                )
                SoundCategory.entries.forEach { cat ->
                    StudioSelectableChip(
                        label = cat.label,
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "sound_cat_${cat.name.lowercase()}"
                    )
                }
            }

            if (filteredItems.isEmpty()) {
                StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "No matching sounds. Clear filters or import a local audio file.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                filteredItems.forEach { item ->
                    val isFav = item.id in prefs.favoriteIds
                    val isPlaying = previewingSoundId == item.id
                    SoundLibraryRowCard(
                        item = item,
                        isFavorite = isFav,
                        isPlaying = isPlaying,
                        isReplaceMode = replaceTargetLabel != null,
                        hapticsEnabled = hapticsEnabled,
                        onToggleFavorite = {
                            val nextFavs = if (isFav) prefs.favoriteIds - item.id else prefs.favoriteIds + item.id
                            prefs = prefs.copy(favoriteIds = nextFavs)
                            SoundLibraryCatalog.savePrefs(context, prefs)
                        },
                        onTogglePreview = { togglePreview(item) },
                        onAddToTimeline = {
                            stopPreview()
                            scope.launch {
                                val ready = SoundLibraryCatalog.ensureSoundFileReady(context, item).copy(
                                    defaultFadeInUs = fadePreset.durationUs,
                                    defaultFadeOutUs = fadePreset.durationUs
                                )
                                val nextRecent = (listOf(ready.id) + prefs.recentIds).distinct().take(20)
                                prefs = prefs.copy(recentIds = nextRecent)
                                SoundLibraryCatalog.savePrefs(context, prefs)
                                onAddSoundToTimeline(ready, playheadUs)
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun SoundLibraryRowCard(
    item: SoundLibraryItem,
    isFavorite: Boolean,
    isPlaying: Boolean,
    isReplaceMode: Boolean,
    hapticsEnabled: Boolean,
    onToggleFavorite: () -> Unit,
    onTogglePreview: () -> Unit,
    onAddToTimeline: () -> Unit
) {
    val activeWaveColor = MaterialTheme.colorScheme.primary
    val mutedWaveColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
    val durSec = item.durationMs / 1000f

    StudioSurfaceCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("sound_item_${item.id}")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StudioIconButton(
                    icon = if (isPlaying) EditorIcons.Stop else EditorIcons.Play,
                    contentDescription = if (isPlaying) "Stop preview" else "Preview ${item.name}",
                    onClick = onTogglePreview,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "sound_preview_${item.id}"
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${item.category.label} • ${String.format(Locale.US, "%.1fs", durSec)} • ${item.licenseAttribution}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                StudioIconButton(
                    icon = if (isFavorite) AppIcons.StarFilled else AppIcons.Star,
                    contentDescription = if (isFavorite) "Remove favorite" else "Favorite sound",
                    onClick = onToggleFavorite,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "sound_fav_${item.id}"
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Canvas(
                    modifier = Modifier
                        .weight(1f)
                        .height(26.dp)
                ) {
                    val bars = item.waveformBars
                    if (bars.isNotEmpty()) {
                        val barW = (size.width / (bars.size * 1.6f)).coerceAtLeast(2f)
                        val gap = (size.width / bars.size)
                        bars.forEachIndexed { idx, amp ->
                            val h = (amp.coerceIn(0.12f, 1f) * size.height)
                            val x = idx * gap
                            val y = (size.height - h) / 2f
                            drawRoundRect(
                                color = if (isPlaying) activeWaveColor else mutedWaveColor,
                                topLeft = Offset(x, y),
                                size = Size(barW, h),
                                cornerRadius = CornerRadius(3f, 3f)
                            )
                        }
                    }
                }
                StudioBorderlessButton(
                    text = if (isReplaceMode) "Replace" else "Add",
                    leadingIcon = AppIcons.Add,
                    selected = true,
                    onClick = onAddToTimeline,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "sound_add_${item.id}"
                )
            }
        }
    }
}

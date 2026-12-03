package com.kimo.feature.camera.presentation.components

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.compose.PlayerSurface
import androidx.media3.ui.compose.SURFACE_TYPE_TEXTURE_VIEW
import coil.compose.AsyncImage
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.CameraIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.feature.camera.domain.model.RecordedTake
import com.kimo.feature.camera.domain.model.StoryboardScene
import java.io.File

/**
 * Multi-clip Review, Retake, Reorder, Delete & Send-to-Editor sheet.
 * Never opens the editor automatically — user chooses Review, Retake, Continue Recording, or Edit.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClipReviewSheet(
    takes: List<RecordedTake>,
    onRetakeLast: () -> Unit,
    onDeleteTake: (String) -> Unit,
    onReorderTake: (Int, Int) -> Unit,
    onContinueRecording: () -> Unit,
    onEditInFullEditor: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var previewIndex by remember(takes.size) { mutableStateOf(takes.lastIndex.coerceAtLeast(0)) }
    val activeTake = takes.getOrNull(previewIndex)

    val player = remember(activeTake?.filePath) {
        activeTake?.let { take ->
            val file = File(take.filePath)
            if (file.exists() && file.length() > 0L) {
                ExoPlayer.Builder(context).build().apply {
                    setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
                    repeatMode = Player.REPEAT_MODE_ONE
                    prepare()
                    playWhenReady = true
                }
            } else null
        }
    }
    DisposableEffect(player) {
        onDispose { runCatching { player?.release() } }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .testTag("camera_clip_review_sheet")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Recorded Clips (${takes.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    val totalSec = takes.sumOf { it.durationMs } / 1000L
                    Text(
                        text = "Total ${totalSec}s • Reorder, preview, retake, or edit",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(onClick = onRetakeLast, enabled = takes.isNotEmpty()) {
                    Icon(AppIcons.Reset, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Retake")
                }
            }

            if (activeTake != null) {
                val clipRatio = (activeTake.width.toFloat() / activeTake.height.coerceAtLeast(1))
                    .coerceIn(0.45f, 2.0f)
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .heightIn(min = 120.dp, max = 260.dp)
                        .aspectRatio(clipRatio, matchHeightConstraintsFirst = clipRatio < 1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.Black)
                        .testTag("clip_review_dynamic_preview")
                ) {
                    if (player != null) {
                        PlayerSurface(
                            player = player,
                            surfaceType = SURFACE_TYPE_TEXTURE_VIEW,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else if (activeTake.thumbnailPath != null) {
                        AsyncImage(
                            model = File(activeTake.thumbnailPath),
                            contentDescription = "Recorded take preview",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 220.dp)
            ) {
                itemsIndexed(takes, key = { _, t -> t.id }) { index, take ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (index == previewIndex) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { previewIndex = index }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color.Black),
                                contentAlignment = Alignment.Center
                            ) {
                                if (take.thumbnailPath != null && File(take.thumbnailPath).exists()) {
                                    AsyncImage(
                                        model = File(take.thumbnailPath),
                                        contentDescription = "Take ${index + 1}",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(CameraIcons.VideoCamera, contentDescription = null, tint = Color.White)
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Take ${index + 1} • ${take.durationMs / 1000}s",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "${take.width}x${take.height} • ${take.fps}fps${if (take.hasGreenScreen) " • Green Screen" else ""}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = { onReorderTake(index, (index - 1).coerceAtLeast(0)) },
                                enabled = index > 0
                            ) {
                                Icon(AppIcons.ArrowUp, contentDescription = "Move clip earlier", modifier = Modifier.size(18.dp))
                            }
                            IconButton(
                                onClick = { onReorderTake(index, (index + 1).coerceAtMost(takes.lastIndex)) },
                                enabled = index < takes.lastIndex
                            ) {
                                Icon(AppIcons.ArrowDown, contentDescription = "Move clip later", modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { onDeleteTake(take.id) }) {
                                Icon(AppIcons.Delete, contentDescription = "Delete clip", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onContinueRecording,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("camera_continue_recording_button")
                ) {
                    Text("Record More")
                }
                Button(
                    onClick = onEditInFullEditor,
                    enabled = takes.isNotEmpty(),
                    modifier = Modifier
                        .weight(1.3f)
                        .testTag("camera_open_in_editor_button")
                ) {
                    Icon(EditorIcons.Split, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Edit (${takes.size})")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoryboardSheet(
    scenes: List<StoryboardScene>,
    onAddScene: (title: String, notes: String, script: String, instructions: String, durationSec: Int) -> Unit,
    onToggleComplete: (StoryboardScene) -> Unit,
    onMoveScene: (Int, Int) -> Unit,
    onDeleteScene: (String) -> Unit,
    onLoadIntoTeleprompter: (StoryboardScene) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember { mutableStateOf("") }
    var script by remember { mutableStateOf("") }
    var instructions by remember { mutableStateOf("") }
    var showAddForm by remember { mutableStateOf(scenes.isEmpty()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .testTag("camera_storyboard_sheet")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Storyboard (${scenes.size} scenes)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                OutlinedButton(onClick = { showAddForm = !showAddForm }) {
                    Icon(AppIcons.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (showAddForm) "Hide" else "Add Scene")
                }
            }

            if (showAddForm) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Scene Title (e.g., Hook)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = script,
                    onValueChange = { script = it },
                    label = { Text("Spoken Script (loads into Teleprompter)") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = instructions,
                    onValueChange = { instructions = it },
                    label = { Text("Camera / Framing Instructions") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        onAddScene(title.ifBlank { "Scene ${scenes.size + 1}" }, "", script, instructions, 10)
                        title = ""
                        script = ""
                        instructions = ""
                        showAddForm = false
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Save Scene")
                }
            }

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 280.dp)
            ) {
                itemsIndexed(scenes, key = { _, s -> s.id }) { idx, scene ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(8.dp)
                        ) {
                            Checkbox(checked = scene.isCompleted, onCheckedChange = { onToggleComplete(scene) })
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${idx + 1}. ${scene.title}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                if (scene.recordingInstructions.isNotBlank()) {
                                    Text(scene.recordingInstructions, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                }
                            }
                            IconButton(onClick = { onLoadIntoTeleprompter(scene) }) {
                                Icon(CameraIcons.Teleprompter, contentDescription = "Load scene into teleprompter", modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { onMoveScene(idx, (idx - 1).coerceAtLeast(0)) }, enabled = idx > 0) {
                                Icon(AppIcons.ArrowUp, contentDescription = "Move up", modifier = Modifier.size(16.dp))
                            }
                            IconButton(onClick = { onDeleteScene(scene.id) }) {
                                Icon(AppIcons.Delete, contentDescription = "Delete scene", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

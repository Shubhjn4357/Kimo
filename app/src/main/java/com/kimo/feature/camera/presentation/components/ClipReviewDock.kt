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
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.compose.PlayerSurface
import androidx.media3.ui.compose.SURFACE_TYPE_TEXTURE_VIEW
import coil.compose.AsyncImage
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.CameraIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.design.components.StudioBottomDrawer
import com.kimo.design.components.StudioExpressiveSwitch
import com.kimo.design.components.StudioIconButton
import com.kimo.design.components.StudioPrimaryPillButton
import com.kimo.design.components.StudioSecondaryButton
import com.kimo.design.components.StudioSlider
import com.kimo.feature.camera.domain.model.RecordedTake
import com.kimo.feature.camera.domain.model.StoryboardScene
import java.io.File
import kotlin.math.roundToLong

/**
 * Multi-clip Review, Retake, Quick Trim, Reorder, Delete & Send-to-Editor sheet.
 * Uses exclusively Studio* design primitives, pinned action footer, and ExoPlayer VideoSize aspect-fit preview.
 */
@Composable
fun ClipReviewSheet(
    takes: List<RecordedTake>,
    onRetakeLast: () -> Unit,
    onDeleteTake: (String) -> Unit,
    onReorderTake: (Int, Int) -> Unit,
    onTrimTake: (takeId: String, trimStartMs: Long, trimEndMs: Long) -> Unit = { _, _, _ -> },
    onContinueRecording: () -> Unit,
    onEditInFullEditor: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var previewIndex by remember(takes.size) { mutableStateOf(takes.lastIndex.coerceAtLeast(0)) }
    val activeTake = takes.getOrNull(previewIndex)
    var isPlaying by remember(activeTake?.id) { mutableStateOf(true) }
    var decodedRatio by remember(activeTake?.id) {
        mutableFloatStateOf(
            activeTake?.let { (it.width.toFloat() / it.height.coerceAtLeast(1)).coerceIn(0.45f, 2.0f) } ?: (9f / 16f)
        )
    }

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
        val listener = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.height > 0 && videoSize.width > 0) {
                    val ratio = ((videoSize.width.toFloat() * videoSize.pixelWidthHeightRatio) / videoSize.height.toFloat())
                        .coerceIn(0.45f, 2.0f)
                    decodedRatio = ratio
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }
        }
        player?.addListener(listener)
        onDispose {
            runCatching {
                player?.removeListener(listener)
                player?.release()
            }
        }
    }

    StudioBottomDrawer(
        onDismiss = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp)
                .testTag("camera_clip_review_sheet")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Recorded Clips (${takes.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    val totalSec = takes.sumOf { it.effectiveDurationMs } / 1000L
                    Text(
                        text = "Total ${totalSec}s • Reorder, trim, preview, or edit",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StudioSecondaryButton(
                    text = "Retake",
                    leadingIcon = AppIcons.Reset,
                    enabled = takes.isNotEmpty(),
                    onClick = onRetakeLast,
                    testTag = "clip_review_retake_button"
                )
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
            ) {
                if (activeTake != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .heightIn(min = 104.dp, max = 180.dp)
                            .aspectRatio(decodedRatio, matchHeightConstraintsFirst = decodedRatio < 1f)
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
                            StudioIconButton(
                                icon = if (isPlaying) EditorIcons.Pause else EditorIcons.Play,
                                contentDescription = if (isPlaying) "Pause clip preview" else "Play clip preview",
                                onClick = {
                                    if (player.isPlaying) {
                                        player.pause()
                                        isPlaying = false
                                    } else {
                                        player.play()
                                        isPlaying = true
                                    }
                                },
                                containerColor = Color.Black.copy(alpha = 0.56f),
                                tint = Color.White,
                                testTag = "clip_review_play_pause",
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(8.dp)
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

                    // Quick non-destructive Trim In / Trim Out range sliders for the selected take
                    val rawDurMs = activeTake.durationMs.coerceAtLeast(500L)
                    val trimStartMs = activeTake.trimStartMs.coerceIn(0L, (rawDurMs - 250L).coerceAtLeast(0L))
                    val trimEndMs = (activeTake.trimEndMs ?: rawDurMs).coerceIn(
                        (trimStartMs + 250L).coerceAtMost(rawDurMs),
                        rawDurMs
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        StudioSlider(
                            label = "Trim In",
                            valueText = String.format("%.1fs", trimStartMs / 1000f),
                            value = trimStartMs.toFloat(),
                            onValueChange = { nextStart ->
                                val s = nextStart.roundToLong().coerceIn(0L, (trimEndMs - 250L).coerceAtLeast(0L))
                                onTrimTake(activeTake.id, s, trimEndMs)
                                runCatching { player?.seekTo(s) }
                            },
                            valueRange = 0f..(rawDurMs - 250L).coerceAtLeast(1L).toFloat(),
                            compact = true,
                            testTag = "clip_review_trim_start_slider"
                        )
                        StudioSlider(
                            label = "Trim Out",
                            valueText = String.format("%.1fs", trimEndMs / 1000f),
                            value = trimEndMs.toFloat(),
                            onValueChange = { nextEnd ->
                                val e = nextEnd.roundToLong().coerceIn((trimStartMs + 250L).coerceAtMost(rawDurMs), rawDurMs)
                                onTrimTake(activeTake.id, trimStartMs, e)
                            },
                            valueRange = 250f.coerceAtMost(rawDurMs.toFloat())..rawDurMs.toFloat(),
                            compact = true,
                            testTag = "clip_review_trim_end_slider"
                        )
                    }
                }

                takes.forEachIndexed { index, take ->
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
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                                    text = "Take ${index + 1} • ${String.format("%.1fs", take.effectiveDurationMs / 1000f)}",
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
                            StudioIconButton(
                                icon = AppIcons.ArrowUp,
                                contentDescription = "Move clip earlier",
                                enabled = index > 0,
                                onClick = { onReorderTake(index, (index - 1).coerceAtLeast(0)) },
                                testTag = "clip_review_up_$index"
                            )
                            StudioIconButton(
                                icon = AppIcons.ArrowDown,
                                contentDescription = "Move clip later",
                                enabled = index < takes.lastIndex,
                                onClick = { onReorderTake(index, (index + 1).coerceAtMost(takes.lastIndex)) },
                                testTag = "clip_review_down_$index"
                            )
                            StudioIconButton(
                                icon = AppIcons.Delete,
                                contentDescription = "Delete clip",
                                tint = MaterialTheme.colorScheme.error,
                                onClick = { onDeleteTake(take.id) },
                                testTag = "clip_review_delete_$index"
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StudioSecondaryButton(
                    text = "Record More",
                    onClick = onContinueRecording,
                    testTag = "camera_continue_recording_button",
                    modifier = Modifier.weight(1f)
                )
                StudioPrimaryPillButton(
                    text = "Edit (${takes.size})",
                    leadingIcon = EditorIcons.Split,
                    enabled = takes.isNotEmpty(),
                    onClick = onEditInFullEditor,
                    testTag = "camera_open_in_editor_button",
                    modifier = Modifier.weight(1.3f)
                )
            }
        }
    }
}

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

    StudioBottomDrawer(
        onDismiss = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp)
                .testTag("camera_storyboard_sheet")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Storyboard (${scenes.size} scenes)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                StudioSecondaryButton(
                    text = if (showAddForm) "Hide" else "Add Scene",
                    leadingIcon = if (showAddForm) AppIcons.ExpandLess else AppIcons.Add,
                    onClick = { showAddForm = !showAddForm },
                    testTag = "storyboard_toggle_add_button"
                )
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
            ) {
                if (showAddForm) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Scene Title (e.g., Hook)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("storyboard_title_input")
                    )
                    OutlinedTextField(
                        value = script,
                        onValueChange = { script = it },
                        label = { Text("Spoken Script (loads into Teleprompter)") },
                        minLines = 2,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("storyboard_script_input")
                    )
                    OutlinedTextField(
                        value = instructions,
                        onValueChange = { instructions = it },
                        label = { Text("Camera / Framing Instructions") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("storyboard_instructions_input")
                    )
                    StudioPrimaryPillButton(
                        text = "Save Scene",
                        leadingIcon = AppIcons.Check,
                        onClick = {
                            onAddScene(title.ifBlank { "Scene ${scenes.size + 1}" }, "", script, instructions, 10)
                            title = ""
                            script = ""
                            instructions = ""
                            showAddForm = false
                        },
                        testTag = "storyboard_save_scene_button",
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                scenes.forEachIndexed { idx, scene ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(10.dp)
                        ) {
                            StudioExpressiveSwitch(
                                checked = scene.isCompleted,
                                onCheckedChange = { onToggleComplete(scene) },
                                testTag = "storyboard_scene_done_$idx"
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${idx + 1}. ${scene.title}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (scene.recordingInstructions.isNotBlank()) {
                                    Text(
                                        text = scene.recordingInstructions,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            StudioIconButton(
                                icon = CameraIcons.Teleprompter,
                                contentDescription = "Load scene into teleprompter",
                                onClick = { onLoadIntoTeleprompter(scene) },
                                testTag = "storyboard_teleprompter_$idx"
                            )
                            StudioIconButton(
                                icon = AppIcons.ArrowUp,
                                contentDescription = "Move scene earlier",
                                enabled = idx > 0,
                                onClick = { onMoveScene(idx, (idx - 1).coerceAtLeast(0)) },
                                testTag = "storyboard_up_$idx"
                            )
                            StudioIconButton(
                                icon = AppIcons.Delete,
                                contentDescription = "Delete scene",
                                tint = MaterialTheme.colorScheme.error,
                                onClick = { onDeleteScene(scene.id) },
                                testTag = "storyboard_delete_$idx"
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

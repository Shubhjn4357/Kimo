package com.kimo.features.studio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import com.kimo.design.components.LocalStudioBorderless
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.TrackType
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.core.ui.icons.MediaIcons
import com.kimo.design.tokens.KimoHaptics
import java.io.File
import java.util.Locale

/**
 * Quick Magnetic Storyboard Reorder Mode:
 * Collapses the multi-track timeline into large visual clip cards with instant 1-tap
 * Left/Right magnetic swap reordering, duration badges, and tap-to-seek preview.
 */
@Composable
fun StudioStoryboardReorderBar(
    project: EditorProject,
    selectedTrackId: String?,
    selectedClipId: String?,
    thumbnailsByAssetId: Map<String, List<String>>,
    hapticsEnabled: Boolean,
    onSelectAndSeekClip: (trackId: String, clipId: String, startUs: Long) -> Unit,
    onReorderClipInTrack: (trackId: String, fromIndex: Int, toIndex: Int) -> Unit,
    onExitStoryboard: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val primaryTrack = remember(project.tracks) {
        project.tracks.firstOrNull { it.type == TrackType.VIDEO && it.clips.isNotEmpty() }
            ?: project.tracks.firstOrNull { it.clips.isNotEmpty() }
    }
    val assetById = remember(project.assets) { project.assets.associateBy { it.id } }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Color(0xFF0E1014))
            .padding(vertical = 8.dp)
            .testTag("studio_storyboard_reorder_view"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = EditorIcons.Layers,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = "Storyboard Reorder",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (primaryTrack != null) {
                    Text(
                        text = "• ${primaryTrack.clips.size} clips",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .clickable {
                        KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                        onExitStoryboard()
                    }
                    .testTag("studio_storyboard_done_btn")
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                    border = if (!LocalStudioBorderless.current) BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)) else null
                ) {
                    Text(
                        text = "Done",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
            }
        }

        if (primaryTrack == null || primaryTrack.clips.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(104.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Add clips to rearrange your story visually.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            val orderedClips = remember(primaryTrack.clips) {
                primaryTrack.clips.sortedBy { it.timelineStartUs }
            }
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                itemsIndexed(orderedClips, key = { _, c -> c.id }) { index, clip ->
                    val isSelected = selectedTrackId == primaryTrack.id && selectedClipId == clip.id
                    val asset = clip.assetId?.let { assetById[it] }
                    val thumbModel = remember(clip.id, clip.assetId, asset?.localPath, asset?.uri, thumbnailsByAssetId) {
                        resolveStoryboardThumb(clip, asset, thumbnailsByAssetId)
                    }
                    val clipDurUs = com.kimo.core.timeline.TimelineEngine.clipDurationUs(clip)
                    val secText = String.format(Locale.US, "%.1fs", clipDurUs.coerceAtLeast(0L) / 1_000_000f)

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF171A21),
                        border = if (isSelected) {
                            BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                        } else if (!LocalStudioBorderless.current) {
                            BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))
                        } else {
                            null
                        },
                        modifier = Modifier
                            .width(126.dp)
                            .height(128.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                                onSelectAndSeekClip(primaryTrack.id, clip.id, clip.timelineStartUs)
                            }
                            .testTag("storyboard_clip_card_$index")
                    ) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .background(Color(0xFF202530))
                            ) {
                                if (thumbModel != null) {
                                    AsyncImage(
                                        model = thumbModel,
                                        contentDescription = clip.label,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(
                                        imageVector = MediaIcons.Video,
                                        contentDescription = null,
                                        tint = Color.White.copy(alpha = 0.35f),
                                        modifier = Modifier
                                            .align(Alignment.Center)
                                            .size(26.dp)
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.verticalGradient(
                                                colors = listOf(Color(0x66000000), Color.Transparent, Color(0xAA000000))
                                            )
                                        )
                                )
                                // Clip index pill
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(6.dp)
                                        .clip(CircleShape)
                                        .background(if (isSelected) MaterialTheme.colorScheme.primary else Color(0xB3000000))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = String.format(Locale.US, "%02d", index + 1),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary else Color.White
                                    )
                                }
                                // Duration pill
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(6.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xB3000000))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = secText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White
                                    )
                                }
                                Text(
                                    text = clip.label.ifBlank { "Clip ${index + 1}" },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(horizontal = 6.dp, vertical = 4.dp)
                                )
                            }

                            // Instant Magnetic Left / Right Reorder Bar
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .background(Color(0xFF12151B))
                                    .padding(horizontal = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val canMoveLeft = index > 0
                                val canMoveRight = index < orderedClips.lastIndex
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                        .clickable(enabled = canMoveLeft) {
                                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                                            onReorderClipInTrack(primaryTrack.id, index, index - 1)
                                        }
                                        .testTag("storyboard_move_left_$index"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (canMoveLeft) Color.White.copy(alpha = 0.08f) else Color.Transparent
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = AppIcons.ChevronLeft,
                                            contentDescription = "Move clip left",
                                            tint = if (canMoveLeft) Color.White else Color.White.copy(alpha = 0.22f),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "Swap",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.55f)
                                )
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                        .clickable(enabled = canMoveRight) {
                                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                                            onReorderClipInTrack(primaryTrack.id, index, index + 1)
                                        }
                                        .testTag("storyboard_move_right_$index"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (canMoveRight) Color.White.copy(alpha = 0.08f) else Color.Transparent
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = AppIcons.ChevronRight,
                                            contentDescription = "Move clip right",
                                            tint = if (canMoveRight) Color.White else Color.White.copy(alpha = 0.22f),
                                            modifier = Modifier.size(16.dp)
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

private fun resolveStoryboardThumb(
    clip: EditorClip,
    asset: MediaAsset?,
    thumbnailsByAssetId: Map<String, List<String>>
): Any? {
    val thumbPath = clip.assetId?.let { assetId ->
        thumbnailsByAssetId[assetId]?.firstOrNull { it.isNotBlank() }
    }
    if (!thumbPath.isNullOrBlank()) {
        return File(thumbPath)
    }
    val localPath = asset?.localPath?.takeIf { it.isNotBlank() }
    if (localPath != null) {
        return File(localPath)
    }
    return asset?.uri?.takeIf { it.isNotBlank() }
}

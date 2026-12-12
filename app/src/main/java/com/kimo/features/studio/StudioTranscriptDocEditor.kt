package com.kimo.features.studio

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kimo.core.model.SubtitleCue
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.design.components.EditsCustomActionPill
import com.kimo.design.components.EditsCustomSectionContainer
import com.kimo.design.tokens.KimoDesign
import com.kimo.design.tokens.KimoHaptics
import java.util.Locale

/**
 * Document-style Text-Based Video Editor:
 * - Tap any sentence to jump playhead to that moment in the video
 * - Tap Up/Down arrows to reorder the actual video clip segment on the timeline
 * - Tap Scissors to split & ripple-cut that sentence out of the video (with full Undo)
 */
@Composable
fun StudioTranscriptDocEditor(
    cues: List<SubtitleCue>,
    playheadUs: Long,
    hapticsEnabled: Boolean,
    onSeekToUs: (Long) -> Unit,
    onCutVideoByCue: (String) -> Unit,
    onReorderVideoByCue: (String, Boolean) -> Unit,
    onGenerateCaptions: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val sortedCues = cues.sortedBy { it.startUs }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("studio_transcript_doc_editor"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        EditsCustomSectionContainer {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Edit Video Like a Document",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Delete or reorder any line to ripple-cut or rearrange the video timeline.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "${sortedCues.size} lines",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        if (sortedCues.isEmpty()) {
            EditsCustomSectionContainer {
                Text(
                    text = "Generate Auto Captions first to unlock Text-Based Video Editing.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                EditsCustomActionPill(
                    text = "Generate Captions Now",
                    leadingIcon = AppIcons.Sparkle,
                    selected = true,
                    onClick = onGenerateCaptions,
                    hapticsEnabled = hapticsEnabled,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "transcript_doc_generate_btn"
                )
            }
        } else {
            sortedCues.forEachIndexed { idx, cue ->
                val isAtPlayhead = playheadUs in cue.startUs..cue.endUs
                val cardBg = if (isAtPlayhead) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.24f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                }
                val cardBorder = if (isAtPlayhead) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                } else {
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(cardBg)
                        .border(1.dp, cardBorder, RoundedCornerShape(12.dp))
                        .clickable {
                            KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                            onSeekToUs(cue.startUs)
                        }
                        .padding(10.dp)
                        .testTag("transcript_doc_card_$idx"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${formatDocTime(cue.startUs)} – ${formatDocTime(cue.endUs)}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isAtPlayhead) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = String.format(
                                Locale.US,
                                "%.1fs",
                                (cue.endUs - cue.startUs).coerceAtLeast(0L) / 1_000_000f
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Text(
                        text = cue.originalText,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (isAtPlayhead) FontWeight.SemiBold else FontWeight.Normal,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        EditsCustomActionPill(
                            text = "Up",
                            leadingIcon = AppIcons.ExpandLess,
                            enabled = idx > 0,
                            onClick = { onReorderVideoByCue(cue.id, true) },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "transcript_doc_up_$idx"
                        )
                        EditsCustomActionPill(
                            text = "Down",
                            leadingIcon = AppIcons.ExpandMore,
                            enabled = idx < sortedCues.lastIndex,
                            onClick = { onReorderVideoByCue(cue.id, false) },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "transcript_doc_down_$idx"
                        )
                        Box(modifier = Modifier.weight(1f))
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(KimoDesign.colors.destructive.copy(alpha = 0.14f))
                                .clickable {
                                    KimoHaptics.performPrimaryAction(view, hapticsEnabled)
                                    onCutVideoByCue(cue.id)
                                }
                                .padding(horizontal = 10.dp, vertical = 7.dp)
                                .testTag("transcript_doc_cut_$idx"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = EditorIcons.Split,
                                contentDescription = "Cut sentence from video",
                                tint = KimoDesign.colors.destructive,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Cut Video",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = KimoDesign.colors.destructive
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatDocTime(us: Long): String {
    val totalSec = (us.coerceAtLeast(0L) / 1_000_000L).toInt()
    val mins = totalSec / 60
    val secs = totalSec % 60
    return String.format(Locale.US, "%02d:%02d", mins, secs)
}

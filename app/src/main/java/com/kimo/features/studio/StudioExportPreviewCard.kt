package com.kimo.features.studio
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.AudioIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.core.ui.icons.MediaIcons
import com.kimo.core.ui.icons.NavigationIcons

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import com.kimo.design.components.LocalStudioBorderless
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.kimo.R
import com.kimo.core.asr.SubtitleFormatter
import com.kimo.core.export.BasicMediaExporter
import com.kimo.core.export.DeviceCodecProber
import com.kimo.core.export.DeviceCodecProfile
import com.kimo.core.export.ExportBitrateTier
import com.kimo.core.export.ExportRenderProfile
import com.kimo.core.export.ExportState
import com.kimo.core.export.ExportVideoCodec
import com.kimo.core.export.SocialExportPresets
import com.kimo.core.media.AutoClipPipelineEngine
import com.kimo.core.model.AspectRatioPreset
import com.kimo.core.model.EditorProject
import com.kimo.core.model.ExportResolution
import com.kimo.core.model.TrackType
import com.kimo.core.translation.SubtitleDisplayMode
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.components.StudioBottomDrawer
import com.kimo.design.components.StudioExpressiveButtonGroup
import com.kimo.design.components.StudioNotificationType
import com.kimo.design.components.StudioPrimaryPillButton
import com.kimo.design.components.StudioProgressBar
import com.kimo.design.components.StudioSecondaryButton
import com.kimo.design.components.StudioSettingSwitchRow
import com.kimo.design.components.StudioSlider
import com.kimo.design.components.StudioSurfaceCard
import com.kimo.design.tokens.KimoDesign
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoSpacing
import kotlin.math.roundToInt

@Composable
internal fun LiveExportGenerationPreviewCard(
    project: EditorProject,
    leadPreviewModel: Any?,
    exportState: ExportState.Exporting,
    exportW: Int,
    exportH: Int,
    profile: ExportRenderProfile,
    videoBitrateMbps: Float
) {
    val transition = rememberInfiniteTransition(label = "export_live_preview")
    val sheenProgress by transition.animateFloat(
        initialValue = -0.35f,
        targetValue = 1.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "export_sheen"
    )
    val zoomPulse by transition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.055f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "export_zoom_pulse"
    )

    val aspectRatio = (project.width.toFloat() / project.height.toFloat().coerceAtLeast(1f))
        .coerceIn(0.56f, 1.8f)
    val totalFrames = ((project.durationUs / 1_000_000.0) * profile.fps).roundToInt().coerceAtLeast(1)
    val renderedFrames = ((exportState.progressPercent / 100.0) * totalFrames).roundToInt().coerceIn(0, totalFrames)
    val elapsedSec = (exportState.elapsedMs / 1000L).coerceAtLeast(0L)
    val elapsedText = String.format("%d:%02d", elapsedSec / 60L, elapsedSec % 60L)
    val etaText = exportState.estimatedRemainingMs?.let { remMs ->
        val remSec = (remMs / 1000L).coerceAtLeast(1L)
        "~${remSec}s left"
    } ?: "Estimating…"
    val activeSubCue = remember(project.subtitles, exportState.progressPercent) {
        if (project.subtitles.isEmpty()) null else {
            val targetUs = ((exportState.progressPercent / 100.0) * project.durationUs).toLong()
            project.subtitles.firstOrNull { targetUs in it.startUs..it.endUs } ?: project.subtitles.first()
        }
    }

    StudioSurfaceCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("export_live_generating_preview")
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Smooth Studio Live Render Viewport
            BoxWithConstraints(
                modifier = Modifier
                    .widthIn(max = 260.dp)
                    .heightIn(max = 216.dp)
                    .aspectRatio(aspectRatio)
                    .clip(RoundedCornerShape(18.dp))
                    .background(KimoDesign.colors.mediaStageBackground),
                contentAlignment = Alignment.Center
            ) {
                val previewWpx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                val previewHpx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
                if (leadPreviewModel != null) {
                    StudioPreviewModelImage(
                        model = leadPreviewModel,
                        contentDescription = "Generating video frame preview",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = zoomPulse
                                scaleY = zoomPulse
                            }
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(KimoDesign.colors.elevatedBackground)
                            .border(
                                width = 1.dp,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                                shape = RoundedCornerShape(18.dp)
                            )
                    )
                }

                // Crisp angled optical glass sweep without gradient blur
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val cx = sheenProgress * w
                    drawLine(
                        color = Color.White.copy(alpha = 0.08f),
                        start = Offset(cx - w * 0.14f, 0f),
                        end = Offset(cx + w * 0.14f, h),
                        strokeWidth = (w * 0.16f).coerceAtLeast(12f)
                    )
                }

                // Live subtitle preview inside generating frame
                if (activeSubCue != null && project.subtitleStyle.burnInOnExport) {
                    val targetUs = ((exportState.progressPercent / 100.0) * project.durationUs).toLong()
                        .coerceIn(activeSubCue.startUs, activeSubCue.endUs)
                    val frame = com.kimo.core.subtitles.SubtitleStyleEngine.evaluateRenderFrame(
                        cue = activeSubCue,
                        playheadUs = targetUs,
                        style = project.subtitleStyle,
                        displayMode = com.kimo.core.translation.SubtitleDisplayMode.ORIGINAL
                    )
                    val verticalBias = (project.subtitleStyle.verticalPosition.coerceIn(0.12f, 0.90f) * 2f - 1f)
                        .coerceIn(-0.82f, 0.86f)
                    KimoAnimatedSubtitleOverlay(
                        frame = frame,
                        style = project.subtitleStyle,
                        frameWidthPx = previewWpx,
                        frameHeightPx = previewHpx,
                        modifier = Modifier.align(BiasAlignment(0f, verticalBias))
                    )
                }

                // Clean frosted progress chip + bottom hairline progress
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.62f),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                ) {
                    Text(
                        text = "${exportState.progressPercent}% • $renderedFrames/$totalFrames",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth((exportState.progressPercent / 100f).coerceIn(0.03f, 1f))
                        .height(3.dp)
                        .background(MaterialTheme.colorScheme.primary)
                )
            }

            Spacer(modifier = Modifier.height(KimoSpacing.md))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = exportState.stageLabel,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "${exportState.progressPercent}%",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = String.format(
                    "%d×%d • %dfps • %.1f Mbps • %s • %dk AAC",
                    exportW,
                    exportH,
                    profile.fps,
                    videoBitrateMbps,
                    profile.codec.shortLabel,
                    profile.audioBitrateKbps
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth()
            )

            if (exportState.fallbackNotice != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = exportState.fallbackNotice,
                    style = MaterialTheme.typography.labelSmall,
                    color = KimoDesign.colors.warning,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(modifier = Modifier.height(KimoSpacing.sm))
            StudioProgressBar(
                progress = (exportState.progressPercent / 100f).coerceIn(0.02f, 1f),
                height = 8.dp,
                fillColor = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Elapsed $elapsedText",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = etaText,
                    style = MaterialTheme.typography.labelMedium,
                    color = KimoDesign.colors.info
                )
            }
        }
    }
}

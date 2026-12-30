package com.kimo.features.studio

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import com.kimo.design.components.LocalStudioBorderless
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.kimo.core.model.EditorClip
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import com.kimo.core.model.TimelineTrimMode
import com.kimo.core.timeline.TimelineEngine
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private val CompoundTeal = KimoPalette.TimelineCompoundTeal
private val SlipCyan = KimoPalette.TimelineSlipCyan
private val SlideAmber = KimoPalette.TimelineSlideAmber

@Composable
fun StudioCompoundBreadcrumbBar(
    breadcrumbLabels: List<Pair<String, String>>,
    hapticsEnabled: Boolean,
    onJumpToLevel: (Int) -> Unit,
    onUngroupCurrent: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (breadcrumbLabels.isEmpty()) return
    val view = LocalView.current
    Surface(
        color = KimoPalette.TimelineCompoundSurface,
        border = if (!LocalStudioBorderless.current) BorderStroke(1.dp, CompoundTeal.copy(alpha = 0.48f)) else null,
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 3.dp)
            .testTag("compound_breadcrumb_bar")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = EditorIcons.Layers,
                contentDescription = "Nested Compound Timeline",
                tint = CompoundTeal,
                modifier = Modifier.size(15.dp)
            )
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.08f),
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onJumpToLevel(-1)
                        }
                        .testTag("compound_breadcrumb_root")
                ) {
                    Text(
                        text = "Main Timeline",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White.copy(alpha = 0.85f),
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                breadcrumbLabels.forEachIndexed { index, (_, label) ->
                    Icon(
                        imageVector = AppIcons.ChevronRight,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.45f),
                        modifier = Modifier.size(12.dp)
                    )
                    val isLeaf = index == breadcrumbLabels.lastIndex
                    Surface(
                        shape = CircleShape,
                        color = if (isLeaf) CompoundTeal.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.08f),
                        border = if (isLeaf && !LocalStudioBorderless.current) BorderStroke(1.dp, CompoundTeal.copy(alpha = 0.7f)) else null,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(enabled = !isLeaf) {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                onJumpToLevel(index)
                            }
                            .testTag("compound_breadcrumb_node_$index")
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (isLeaf) FontWeight.Bold else FontWeight.Medium,
                            color = if (isLeaf) CompoundTeal else Color.White.copy(alpha = 0.84f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
            Surface(
                onClick = {
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    onUngroupCurrent()
                },
                shape = CircleShape,
                color = KimoPalette.StudioSurfaceElevated,
                border = if (!LocalStudioBorderless.current) BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)) else null,
                modifier = Modifier
                    .defaultMinSize(minHeight = 28.dp)
                    .testTag("compound_breadcrumb_ungroup")
            ) {
                Text(
                    text = "Ungroup",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White.copy(alpha = 0.86f),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
            Surface(
                onClick = {
                    KimoHaptics.performConfirm(view, hapticsEnabled)
                    onDone()
                },
                shape = CircleShape,
                color = CompoundTeal,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .defaultMinSize(minHeight = 28.dp)
                    .testTag("compound_done_button")
            ) {
                Text(
                    text = "Done",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = KimoPalette.TimelineOnCompoundDark,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
fun StudioTrimModeAndCompoundPills(
    trimMode: TimelineTrimMode,
    onTrimModeChange: ((TimelineTrimMode) -> Unit)?,
    isCompoundMultiSelectMode: Boolean,
    selectedMultiCount: Int,
    onToggleCompoundMultiSelectMode: ((Boolean) -> Unit)?,
    onCreateCompound: (() -> Unit)?,
    selectedClip: EditorClip?,
    onEnterSelectedCompound: (() -> Unit)?,
    onUngroupSelectedCompound: (() -> Unit)?,
    hapticsEnabled: Boolean
) {
    val view = LocalView.current

    if (onTrimModeChange != null) {
        Surface(
            shape = CircleShape,
            color = KimoPalette.CameraHudSurface,
            border = if (!LocalStudioBorderless.current) BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)) else null,
            modifier = Modifier
                .defaultMinSize(minHeight = 28.dp)
                .testTag("timeline_trim_mode_selector")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                TimelineTrimMode.entries.forEach { mode ->
                    val active = trimMode == mode
                    val accentColor = when (mode) {
                        TimelineTrimMode.NORMAL -> Color.White
                        TimelineTrimMode.SLIP -> SlipCyan
                        TimelineTrimMode.SLIDE -> SlideAmber
                    }
                    Surface(
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onTrimModeChange(mode)
                        },
                        shape = CircleShape,
                        color = if (active) accentColor.copy(alpha = 0.2f) else Color.Transparent,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .defaultMinSize(minHeight = 24.dp)
                            .testTag("trim_mode_${mode.name.lowercase()}")
                    ) {
                        Text(
                            text = mode.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            color = if (active) accentColor else Color.White.copy(alpha = 0.65f),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }
    }

    if (onToggleCompoundMultiSelectMode != null) {
        Surface(
            onClick = {
                KimoHaptics.performSnapTick(view, hapticsEnabled)
                onToggleCompoundMultiSelectMode(!isCompoundMultiSelectMode)
            },
            shape = CircleShape,
            color = if (isCompoundMultiSelectMode) CompoundTeal.copy(alpha = 0.22f) else KimoPalette.CameraTraySurface,
            border = if (!LocalStudioBorderless.current) {
                BorderStroke(
                    width = 1.dp,
                    color = if (isCompoundMultiSelectMode) CompoundTeal else Color.White.copy(alpha = 0.16f)
                )
            } else {
                null
            },
            modifier = Modifier
                .defaultMinSize(minHeight = 28.dp)
                .testTag("timeline_multiselect_toggle")
        ) {
            Text(
                text = if (isCompoundMultiSelectMode) "Cancel Select" else "Select",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (isCompoundMultiSelectMode) CompoundTeal else Color.White.copy(alpha = 0.78f),
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
            )
        }
    }

    if (isCompoundMultiSelectMode && selectedMultiCount > 0 && onCreateCompound != null) {
        Surface(
            onClick = {
                KimoHaptics.performConfirm(view, hapticsEnabled)
                onCreateCompound()
            },
            shape = CircleShape,
            color = CompoundTeal,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .defaultMinSize(minHeight = 28.dp)
                .testTag("timeline_create_compound_pill")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Icon(
                    imageVector = EditorIcons.Layers,
                    contentDescription = "Create Compound Clip",
                    tint = KimoPalette.TimelineOnCompoundDark,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = "Compound ($selectedMultiCount)",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = KimoPalette.TimelineOnCompoundDark
                )
            }
        }
    } else if (selectedClip?.compoundSpecId != null) {
        if (onEnterSelectedCompound != null) {
            Surface(
                onClick = {
                    KimoHaptics.performConfirm(view, hapticsEnabled)
                    onEnterSelectedCompound()
                },
                shape = CircleShape,
                color = CompoundTeal.copy(alpha = 0.22f),
                border = if (!LocalStudioBorderless.current) BorderStroke(1.dp, CompoundTeal) else null,
                modifier = Modifier
                    .defaultMinSize(minHeight = 28.dp)
                    .testTag("timeline_enter_compound_pill")
            ) {
                Text(
                    text = "Enter",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = CompoundTeal,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                )
            }
        }
        if (onUngroupSelectedCompound != null) {
            Surface(
                onClick = {
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    onUngroupSelectedCompound()
                },
                shape = CircleShape,
                color = KimoPalette.CameraTraySurface,
                border = if (!LocalStudioBorderless.current) BorderStroke(1.dp, CompoundTeal.copy(alpha = 0.55f)) else null,
                modifier = Modifier
                    .defaultMinSize(minHeight = 28.dp)
                    .testTag("timeline_ungroup_compound_pill")
            ) {
                Text(
                    text = "Ungroup",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White.copy(alpha = 0.88f),
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
fun StudioSlipDualFramePreviewHud(
    slipPreview: TimelineEngine.SlipPreviewState,
    asset: MediaAsset?,
    thumbnailsByAssetId: Map<String, List<String>>,
    frameRate: Int,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var inFrameBitmap by remember(slipPreview.clipId, slipPreview.inSourceUs, asset?.id) {
        mutableStateOf<Bitmap?>(null)
    }
    var outFrameBitmap by remember(slipPreview.clipId, slipPreview.outSourceUs, asset?.id) {
        mutableStateOf<Bitmap?>(null)
    }

    LaunchedEffect(asset?.id, slipPreview.inSourceUs, slipPreview.outSourceUs) {
        if (asset != null && asset.mediaType == MediaType.VIDEO) {
            val (inBmp, outBmp) = withContext(Dispatchers.IO) {
                val decodedIn = decodeScaledVideoFrame(context, asset, slipPreview.inSourceUs, maxEdgePx = 220)
                val decodedOut = decodeScaledVideoFrame(
                    context,
                    asset,
                    (slipPreview.outSourceUs - 33_000L).coerceAtLeast(slipPreview.inSourceUs),
                    maxEdgePx = 220
                )
                decodedIn to decodedOut
            }
            inFrameBitmap = inBmp
            outFrameBitmap = outBmp
        }
    }

    val fallbackThumb = remember(asset?.id, thumbnailsByAssetId) {
        val list = thumbnailsByAssetId[asset?.id].orEmpty()
        list.firstOrNull()?.let(::File)?.takeIf { it.exists() && it.length() > 0L }
            ?: asset?.localPath?.let(::File)?.takeIf { it.exists() && it.length() > 0L }
    }
    val deltaFrames = ((slipPreview.deltaUs / 1_000_000f) * frameRate.coerceIn(24, 60)).roundToInt()
    val signPrefix = if (slipPreview.deltaUs >= 0L) "+" else "-"
    val absSec = abs(slipPreview.deltaUs) / 1_000_000f

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = KimoPalette.StudioCharcoal.copy(alpha = 0.92f),
        border = if (!LocalStudioBorderless.current) BorderStroke(1.2.dp, SlipCyan.copy(alpha = 0.78f)) else null,
        shadowElevation = 6.dp,
        modifier = modifier.testTag("canvas_slip_dual_hud")
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SlipFrameSlotCard(
                    label = "IN FRAME",
                    timeUs = slipPreview.inSourceUs,
                    bitmap = inFrameBitmap,
                    fallbackFile = fallbackThumb
                )
                Surface(
                    shape = CircleShape,
                    color = SlipCyan.copy(alpha = 0.22f),
                    border = if (!LocalStudioBorderless.current) BorderStroke(1.dp, SlipCyan) else null
                ) {
                    Text(
                        text = String.format(
                            Locale.US,
                            "SLIP\n%s%dF\n%s%.2fs",
                            signPrefix,
                            abs(deltaFrames),
                            signPrefix,
                            absSec
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = SlipCyan,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                }
                SlipFrameSlotCard(
                    label = "OUT FRAME",
                    timeUs = slipPreview.outSourceUs,
                    bitmap = outFrameBitmap,
                    fallbackFile = fallbackThumb
                )
            }
        }
    }
}

@Composable
private fun SlipFrameSlotCard(
    label: String,
    timeUs: Long,
    bitmap: Bitmap?,
    fallbackFile: File?
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Box(
            modifier = Modifier
                .size(width = 88.dp, height = 56.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(KimoPalette.CameraTraySurface)
        ) {
            when {
                bitmap != null -> Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = label,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                fallbackFile != null -> AsyncImage(
                    model = fallbackFile,
                    contentDescription = label,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .background(Color.Black.copy(alpha = 0.68f))
                    .padding(horizontal = 4.dp, vertical = 1.dp)
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = SlipCyan
                )
            }
        }
        Text(
            text = formatHudSeconds(timeUs),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = Color.White.copy(alpha = 0.88f)
        )
    }
}

@Composable
fun StudioSlideCutDeltaHud(
    slidePreview: TimelineEngine.SlidePreviewState,
    modifier: Modifier = Modifier
) {
    val signMain = if (slidePreview.deltaUs >= 0L) "+" else "-"
    val signLeft = if (slidePreview.leftDeltaUs >= 0L) "+" else "-"
    val signRight = if (slidePreview.rightDeltaUs >= 0L) "+" else "-"
    Surface(
        shape = CircleShape,
        color = KimoPalette.StudioCharcoal.copy(alpha = 0.92f),
        border = if (!LocalStudioBorderless.current) BorderStroke(1.2.dp, SlideAmber.copy(alpha = 0.82f)) else null,
        shadowElevation = 6.dp,
        modifier = modifier.testTag("canvas_slide_delta_hud")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
        ) {
            Text(
                text = "SLIDE",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = SlideAmber
            )
            Text(
                text = String.format(Locale.US, "%s%.2fs", signMain, abs(slidePreview.deltaUs) / 1_000_000f),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            Text(
                text = String.format(
                    Locale.US,
                    "L %s%.2fs  |  R %s%.2fs",
                    signLeft,
                    abs(slidePreview.leftDeltaUs) / 1_000_000f,
                    signRight,
                    abs(slidePreview.rightDeltaUs) / 1_000_000f
                ),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = Color.White.copy(alpha = 0.78f)
            )
        }
    }
}

private fun formatHudSeconds(timeUs: Long): String {
    val clamped = timeUs.coerceAtLeast(0L)
    val secs = clamped / 1_000_000.0
    return String.format(Locale.US, "%.2fs", secs)
}

package com.kimo.features.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kimo.core.database.AppSettings
import com.kimo.core.model.AspectRatioPreset
import com.kimo.core.model.ExportResolution
import com.kimo.core.model.NoiseCleanPreset
import com.kimo.core.ui.icons.AppIcons
import com.kimo.design.components.StudioPrimaryPillButton
import com.kimo.design.components.StudioSurfaceCard
import com.kimo.design.tokens.JetBrainsMonoFontFamily
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoPalette

data class CreatorWorkflowProfileSpec(
    val id: String,
    val title: String,
    val aspectLabel: String,
    val fps: Int,
    val resolution: ExportResolution,
    val aspectPreset: AspectRatioPreset,
    val noiseCleanEnabled: Boolean,
    val noiseCleanPreset: NoiseCleanPreset,
    val frameAspectRatio: Float,
    val showRuleOfThirds: Boolean,
    val showCinemaScopeBars: Boolean,
    val showVerticalSafeZone: Boolean,
    val gradientStart: Color,
    val gradientEnd: Color,
    val highlightAccent: Color,
    val subtitle: String,
    val detailNotes: String,
    val testTag: String
)

val CREATOR_WORKFLOW_PROFILES = listOf(
    CreatorWorkflowProfileSpec(
        id = "reels",
        title = "Reels 9:16",
        aspectLabel = "9:16",
        fps = 60,
        resolution = ExportResolution.FHD_1080P,
        aspectPreset = AspectRatioPreset.PORTRAIT_9_16,
        noiseCleanEnabled = true,
        noiseCleanPreset = NoiseCleanPreset.STUDIO_SPEECH,
        frameAspectRatio = 9f / 16f,
        showRuleOfThirds = false,
        showCinemaScopeBars = false,
        showVerticalSafeZone = true,
        gradientStart = Color(0xFF0E2A3F),
        gradientEnd = Color(0xFF14586E),
        highlightAccent = KimoPalette.IceCyan,
        subtitle = "1080p • 60fps • Clean Speech",
        detailNotes = "Optimized vertical 9:16 frame with UI safe-zone guides, silky 60fps motion, and automatic Studio Speech voice cleanup.",
        testTag = "settings_profile_reels"
    ),
    CreatorWorkflowProfileSpec(
        id = "cinema",
        title = "Cinema 16:9",
        aspectLabel = "16:9",
        fps = 24,
        resolution = ExportResolution.UHD_4K,
        aspectPreset = AspectRatioPreset.LANDSCAPE_16_9,
        noiseCleanEnabled = false,
        noiseCleanPreset = NoiseCleanPreset.LIGHT,
        frameAspectRatio = 16f / 9f,
        showRuleOfThirds = true,
        showCinemaScopeBars = true,
        showVerticalSafeZone = false,
        gradientStart = Color(0xFF1E172A),
        gradientEnd = Color(0xFF47253B),
        highlightAccent = KimoPalette.WarningAmber,
        subtitle = "4K • 24fps • Natural Film",
        detailNotes = "Filmic 24fps cadence in 4K UHD with natural ambient room tone preserved and 2.39:1 scope framing markers.",
        testTag = "settings_profile_cinema"
    ),
    CreatorWorkflowProfileSpec(
        id = "vlog",
        title = "Vlog 16:9",
        aspectLabel = "16:9",
        fps = 30,
        resolution = ExportResolution.FHD_1080P,
        aspectPreset = AspectRatioPreset.LANDSCAPE_16_9,
        noiseCleanEnabled = true,
        noiseCleanPreset = NoiseCleanPreset.MAX_CROWD_CUT,
        frameAspectRatio = 16f / 9f,
        showRuleOfThirds = true,
        showCinemaScopeBars = false,
        showVerticalSafeZone = false,
        gradientStart = Color(0xFF102A24),
        gradientEnd = Color(0xFF1E6655),
        highlightAccent = KimoPalette.MintGlow,
        subtitle = "1080p • 30fps • Wind Cut",
        detailNotes = "Lightweight handheld 30fps run-and-gun profile with rule-of-thirds composition guides and outdoor wind noise reduction.",
        testTag = "settings_profile_vlog"
    )
)

fun CreatorWorkflowProfileSpec.isSelectedFor(settings: AppSettings): Boolean = when (id) {
    "reels" -> settings.defaultAspectRatio == AspectRatioPreset.PORTRAIT_9_16 && settings.defaultFps == 60
    "cinema" -> settings.defaultAspectRatio == AspectRatioPreset.LANDSCAPE_16_9 &&
        settings.defaultFps == 24 &&
        settings.defaultResolution == ExportResolution.UHD_4K
    "vlog" -> settings.defaultAspectRatio == AspectRatioPreset.LANDSCAPE_16_9 && settings.defaultFps == 30
    else -> false
}

@Composable
fun CreatorWorkflowProfilesSection(
    settings: AppSettings,
    onApplyProfile: (CreatorWorkflowProfileSpec) -> Unit,
    onInspectProfile: (CreatorWorkflowProfileSpec) -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("settings_workflow_profiles_card"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Creator Workflow Profiles",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Visual framing & audio presets • tap card to apply",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CREATOR_WORKFLOW_PROFILES.forEach { profile ->
                val selected = profile.isSelectedFor(settings)
                val borderColor by animateColorAsState(
                    targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    animationSpec = tween(180),
                    label = "profile_border_${profile.id}"
                )
                val cardBg by animateColorAsState(
                    targetValue = if (selected) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.34f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                    animationSpec = tween(180),
                    label = "profile_bg_${profile.id}"
                )

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = cardBg,
                    border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor),
                    modifier = Modifier
                        .width(156.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .clickable {
                            KimoHaptics.performSegmentSelect(view, settings.hapticsEnabled)
                            onApplyProfile(profile)
                        }
                        .testTag(profile.testTag)
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Visual proportional mini-viewfinder preview stage
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(86.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.48f))
                                .padding(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .then(
                                        if (profile.frameAspectRatio < 1f) {
                                            Modifier
                                                .height(74.dp)
                                                .aspectRatio(profile.frameAspectRatio)
                                        } else {
                                            Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(profile.frameAspectRatio)
                                        }
                                    )
                                    .clip(RoundedCornerShape(7.dp))
                            ) {
                                WorkflowViewportCanvas(
                                    profile = profile,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }

                            // Active indicator pill top-right inside viewport stage
                            if (selected) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .size(18.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = AppIcons.Check,
                                        contentDescription = "${profile.title} active",
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(11.dp)
                                    )
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = profile.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${profile.fps}fps",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Text(
                                text = profile.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 32.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    KimoHaptics.performSnapTick(view, settings.hapticsEnabled)
                                    onInspectProfile(profile)
                                }
                                .padding(horizontal = 4.dp, vertical = 4.dp)
                                .testTag("${profile.testTag}_inspect"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (selected) "Active Preset" else "Apply Preset",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Icon(
                                imageVector = AppIcons.ChevronRight,
                                contentDescription = "Inspect ${profile.title}",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CreatorWorkflowProfileDetailPage(
    profile: CreatorWorkflowProfileSpec,
    isSelected: Boolean,
    hapticsEnabled: Boolean,
    onApplyProfile: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("settings_profile_detail_${profile.id}"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(176.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f))
                        .padding(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .then(
                                if (profile.frameAspectRatio < 1f) {
                                    Modifier
                                        .height(152.dp)
                                        .aspectRatio(profile.frameAspectRatio)
                                } else {
                                    Modifier
                                        .fillMaxWidth(0.92f)
                                        .aspectRatio(profile.frameAspectRatio)
                                }
                            )
                            .clip(RoundedCornerShape(10.dp))
                    ) {
                        WorkflowViewportCanvas(
                            profile = profile,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = profile.title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = profile.detailNotes,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ProfileSpecRow("Aspect Ratio", "${profile.aspectPreset.label} (${profile.aspectLabel})")
                ProfileSpecRow("Resolution", profile.resolution.label)
                ProfileSpecRow("Frame Rate", "${profile.fps} fps")
                ProfileSpecRow(
                    "Auto Noise Cleanup",
                    if (profile.noiseCleanEnabled) "On (${profile.noiseCleanPreset.label})" else "Off (Raw Audio)"
                )
            }
        }

        StudioPrimaryPillButton(
            text = if (isSelected) "Currently Active Profile" else "Apply ${profile.title} Defaults",
            onClick = onApplyProfile,
            hapticsEnabled = hapticsEnabled,
            testTag = "settings_profile_detail_apply_${profile.id}",
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun ProfileSpecRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun WorkflowViewportCanvas(
    profile: CreatorWorkflowProfileSpec,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(profile.gradientStart, profile.gradientEnd),
                start = Offset.Zero,
                end = Offset(size.width, size.height)
            )
        )
        // Horizon / subject silhouette arc so the mini frame looks like a real shot
        val hillPath = Path().apply {
            moveTo(0f, size.height * 0.78f)
            quadraticTo(size.width * 0.32f, size.height * 0.56f, size.width * 0.68f, size.height * 0.72f)
            quadraticTo(size.width * 0.86f, size.height * 0.80f, size.width, size.height * 0.66f)
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
            close()
        }
        drawPath(
            path = hillPath,
            color = Color.Black.copy(alpha = 0.28f)
        )
        // Subject glow focal point
        drawCircle(
            color = profile.highlightAccent.copy(alpha = 0.36f),
            radius = size.minDimension * 0.14f,
            center = Offset(size.width * 0.5f, size.height * 0.42f)
        )
        drawCircle(
            color = profile.highlightAccent.copy(alpha = 0.85f),
            radius = size.minDimension * 0.055f,
            center = Offset(size.width * 0.5f, size.height * 0.42f),
            style = Stroke(width = 1.4.dp.toPx())
        )

        if (profile.showRuleOfThirds) {
            val gridColor = Color.White.copy(alpha = 0.24f)
            val strokePx = 0.8.dp.toPx()
            drawLine(gridColor, Offset(size.width / 3f, 0f), Offset(size.width / 3f, size.height), strokePx)
            drawLine(gridColor, Offset(size.width * 2f / 3f, 0f), Offset(size.width * 2f / 3f, size.height), strokePx)
            drawLine(gridColor, Offset(0f, size.height / 3f), Offset(size.width, size.height / 3f), strokePx)
            drawLine(gridColor, Offset(0f, size.height * 2f / 3f), Offset(size.width, size.height * 2f / 3f), strokePx)
        }

        if (profile.showCinemaScopeBars) {
            val barH = size.height * 0.13f
            drawRect(Color.Black.copy(alpha = 0.78f), Offset.Zero, Size(size.width, barH))
            drawRect(Color.Black.copy(alpha = 0.78f), Offset(0f, size.height - barH), Size(size.width, barH))
        }

        if (profile.showVerticalSafeZone) {
            val dash = PathEffect.dashPathEffect(floatArrayOf(5f, 4f), 0f)
            drawRoundRect(
                color = profile.highlightAccent.copy(alpha = 0.52f),
                topLeft = Offset(size.width * 0.12f, size.height * 0.14f),
                size = Size(size.width * 0.76f, size.height * 0.72f),
                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                style = Stroke(width = 1.dp.toPx(), pathEffect = dash)
            )
        }
    }
}

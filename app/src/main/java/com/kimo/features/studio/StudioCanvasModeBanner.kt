package com.kimo.features.studio

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoPalette

enum class StudioCanvasActiveMode {
    CHROMA_PICKER,
    MOTION_TRACK,
    PRIVACY_BLUR,
    HSL_TOUCH,
    VIDEO_MASK,
    DOODLE_DRAW,
    AUDIO_ENVELOPE,
    MULTI_SELECT
}

internal data class CanvasActiveModeBannerSpec(
    val mode: StudioCanvasActiveMode,
    val title: String,
    val instruction: String,
    val accentColor: Color,
    val onReset: (() -> Unit)? = null,
    val onDone: () -> Unit
)

internal fun resolveCanvasActiveModeBannerSpec(
    isChromaEyedropperActive: Boolean,
    isMotionTrackMode: Boolean,
    isPrivacyBlurEditMode: Boolean,
    isHslCanvasTouchActive: Boolean,
    hslBandColorHex: Long,
    isMaskEditMode: Boolean,
    isMaskActive: Boolean,
    isDoodleDrawMode: Boolean,
    isAudioEnvelopeEditMode: Boolean,
    isCompoundMultiSelectMode: Boolean,
    multiSelectedCount: Int,
    onResetChromaKey: (() -> Unit)?,
    onDismissChromaEyedropper: (() -> Unit)?,
    onResetMotionTrack: (() -> Unit)?,
    onDismissMotionTrack: (() -> Unit)?,
    onResetPrivacyBlur: (() -> Unit)?,
    onDismissPrivacyBlurEdit: (() -> Unit)?,
    onResetHslBandTouch: (() -> Unit)?,
    onDismissHslCanvasTouch: (() -> Unit)?,
    onResetVideoMask: (() -> Unit)?,
    onDismissMaskEdit: (() -> Unit)?,
    onResetDoodleDraw: (() -> Unit)?,
    onDismissDoodleDraw: (() -> Unit)?,
    onResetAudioEnvelope: (() -> Unit)?,
    onDismissAudioEnvelope: (() -> Unit)?,
    onResetCompoundMultiSelect: (() -> Unit)?,
    onDismissCompoundMultiSelect: (() -> Unit)?
): CanvasActiveModeBannerSpec? = when {
    isChromaEyedropperActive -> CanvasActiveModeBannerSpec(
        mode = StudioCanvasActiveMode.CHROMA_PICKER,
        title = "Chroma",
        instruction = "Drag to pick color",
        accentColor = KimoPalette.TimelineEnvelopeEmerald,
        onReset = onResetChromaKey,
        onDone = { onDismissChromaEyedropper?.invoke() }
    )
    isMotionTrackMode -> CanvasActiveModeBannerSpec(
        mode = StudioCanvasActiveMode.MOTION_TRACK,
        title = "Track",
        instruction = "Drag box onto target",
        accentColor = KimoPalette.TimelineEnvelopeEmerald,
        onReset = onResetMotionTrack,
        onDone = { onDismissMotionTrack?.invoke() }
    )
    isPrivacyBlurEditMode -> CanvasActiveModeBannerSpec(
        mode = StudioCanvasActiveMode.PRIVACY_BLUR,
        title = "Privacy",
        instruction = "Drag & resize blur box",
        accentColor = KimoPalette.TimelineSlipCyan,
        onReset = onResetPrivacyBlur,
        onDone = { onDismissPrivacyBlurEdit?.invoke() }
    )
    isHslCanvasTouchActive -> CanvasActiveModeBannerSpec(
        mode = StudioCanvasActiveMode.HSL_TOUCH,
        title = "Color Touch",
        instruction = "Drag ←→ Hue · ↑↓ Sat",
        accentColor = Color(hslBandColorHex),
        onReset = onResetHslBandTouch,
        onDone = { onDismissHslCanvasTouch?.invoke() }
    )
    isMaskEditMode && isMaskActive -> CanvasActiveModeBannerSpec(
        mode = StudioCanvasActiveMode.VIDEO_MASK,
        title = "Mask",
        instruction = "Drag handles · Pinch scale",
        accentColor = KimoPalette.TimelineMarkerGold,
        onReset = onResetVideoMask,
        onDone = { onDismissMaskEdit?.invoke() }
    )
    isDoodleDrawMode -> CanvasActiveModeBannerSpec(
        mode = StudioCanvasActiveMode.DOODLE_DRAW,
        title = "Doodle",
        instruction = "Draw directly on frame",
        accentColor = Color(0xFFE879F9),
        onReset = onResetDoodleDraw,
        onDone = { onDismissDoodleDraw?.invoke() }
    )
    isAudioEnvelopeEditMode -> CanvasActiveModeBannerSpec(
        mode = StudioCanvasActiveMode.AUDIO_ENVELOPE,
        title = "Envelope",
        instruction = "Tap waveform points",
        accentColor = KimoPalette.TimelineEnvelopeEmerald,
        onReset = onResetAudioEnvelope,
        onDone = { onDismissAudioEnvelope?.invoke() }
    )
    isCompoundMultiSelectMode -> CanvasActiveModeBannerSpec(
        mode = StudioCanvasActiveMode.MULTI_SELECT,
        title = "Select ($multiSelectedCount)",
        instruction = "Tap clips to group",
        accentColor = KimoPalette.TimelineCompoundTeal,
        onReset = onResetCompoundMultiSelect,
        onDone = { onDismissCompoundMultiSelect?.invoke() }
    )
    else -> null
}

@Composable
internal fun StudioCanvasActiveModeBanner(
    spec: CanvasActiveModeBannerSpec?,
    hapticsEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    AnimatedVisibility(
        visible = spec != null,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
    ) {
        if (spec == null) return@AnimatedVisibility
        Surface(
            shape = CircleShape,
            color = KimoPalette.StudioCharcoal.copy(alpha = 0.91f),
            border = BorderStroke(1.dp, spec.accentColor.copy(alpha = 0.72f)),
            modifier = Modifier
                .widthIn(max = 520.dp)
                .testTag("studio_canvas_active_mode_banner")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(start = 10.dp, end = 5.dp, top = 4.dp, bottom = 4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(spec.accentColor, CircleShape)
                )
                Text(
                    text = "${spec.title} · ${spec.instruction}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (spec.onReset != null) {
                    Surface(
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            spec.onReset.invoke()
                        },
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.10f),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .defaultMinSize(minHeight = 28.dp)
                            .testTag("canvas_mode_banner_reset_btn")
                    ) {
                        Text(
                            text = "Reset",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = Color.White.copy(alpha = 0.90f),
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                        )
                    }
                }
                Surface(
                    onClick = {
                        KimoHaptics.performConfirm(view, hapticsEnabled)
                        spec.onDone()
                    },
                    shape = CircleShape,
                    color = spec.accentColor,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .defaultMinSize(minHeight = 28.dp)
                        .testTag("canvas_mode_banner_done_btn")
                ) {
                    Text(
                        text = "Done",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = KimoPalette.OnAccentDark,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }
    }
}

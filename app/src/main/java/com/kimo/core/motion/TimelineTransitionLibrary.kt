package com.kimo.core.motion

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.kimo.core.model.ClipTransitionSpec
import com.kimo.core.ui.icons.AppIcons
import com.kimo.design.tokens.KimoDesign
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

/**
 * Custom high-frame-rate transition animation library for Kimo's multi-track timeline.
 * Evaluates smooth GPU transform, opacity, blur, and flash states for clip entrances,
 * exits, and inter-clip transitions without allocating per-frame Compose objects.
 */
enum class TimelineTransitionType(
    val id: String,
    val label: String,
    val subtitle: String
) {
    NONE("none", "Cut", "Instant"),
    CROSS_DISSOLVE("cross_dissolve", "Dissolve", "Silky fade"),
    SLIDE_LEFT("slide_left", "Slide L", "Crisp sweep"),
    SLIDE_UP("slide_up", "Slide Up", "Lift in"),
    ZOOM_IN_BURST("zoom_in", "Zoom In", "Expo punch"),
    ZOOM_OUT_PUNCH("zoom_out", "Zoom Out", "Pull reveal"),
    WHIP_PAN("whip_pan", "Whip Pan", "Motion blur"),
    BLUR_DISSOLVE("blur_dissolve", "Dream", "Focus pull"),
    SPRING_POP("spring_pop", "Spring", "Elastic pop"),
    SPIN_IN("spin_in", "Swirl", "Smooth spin"),
    GLITCH_FLASH("flash", "Flash", "Light sweep");

    companion object {
        fun fromId(id: String?): TimelineTransitionType {
            return entries.firstOrNull { it.id == id } ?: NONE
        }
    }
}

data class TransitionFrameState(
    val alpha: Float = 1f,
    val translateXFraction: Float = 0f,
    val translateYFraction: Float = 0f,
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
    val rotationDegrees: Float = 0f,
    val blurDp: Float = 0f,
    val flashAlpha: Float = 0f
) {
    companion object {
        val Identity = TransitionFrameState()
    }
}

object TimelineTransitionLibrary {

    private fun easeOutExpo(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        return if (x >= 1f) 1f else 1f - 2f.pow(-10f * x)
    }

    private fun easeInOutQuint(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        return if (x < 0.5f) {
            16f * x * x * x * x * x
        } else {
            1f - (-2f * x + 2f).pow(5) / 2f
        }
    }

    private fun easeOutSpring(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        if (x <= 0f) return 0f
        if (x >= 1f) return 1f
        val decay = exp(-6.8f * x)
        return (1f - decay * cos(x * 11.5f)).coerceIn(0f, 1.14f)
    }

    /**
     * Evaluates both entrance (inTransition) and exit (outTransition) for any clip at [localUs]
     * inside a clip of [clipDurationUs] length.
     */
    fun evaluateClipTransitions(
        inTransition: ClipTransitionSpec,
        outTransition: ClipTransitionSpec,
        localUs: Long,
        clipDurationUs: Long
    ): TransitionFrameState {
        val safeDur = clipDurationUs.coerceAtLeast(1L)
        val clampedLocal = localUs.coerceIn(0L, safeDur)
        val inType = TimelineTransitionType.fromId(inTransition.type)
        val outType = TimelineTransitionType.fromId(outTransition.type)

        val inDurUs = (inTransition.durationMs.coerceIn(120L, 2000L) * 1000L).coerceAtMost(safeDur / 2L)
        val outDurUs = (outTransition.durationMs.coerceIn(120L, 2000L) * 1000L).coerceAtMost(safeDur / 2L)

        var state = TransitionFrameState.Identity

        if (inType != TimelineTransitionType.NONE && inDurUs > 0L && clampedLocal < inDurUs) {
            val progress = (clampedLocal.toFloat() / inDurUs.toFloat()).coerceIn(0f, 1f)
            state = evaluateSingle(inType, progress, isExit = false)
        }

        val remainingUs = safeDur - clampedLocal
        if (outType != TimelineTransitionType.NONE && outDurUs > 0L && remainingUs < outDurUs) {
            // progress goes 1 -> 0 as clip reaches end
            val progress = (remainingUs.toFloat() / outDurUs.toFloat()).coerceIn(0f, 1f)
            val exitState = evaluateSingle(outType, progress, isExit = true)
            state = combine(state, exitState)
        }

        return state
    }

    /**
     * Evaluates a single transition at normalized visibility progress [p] in [0f..1f]
     * where 0f = fully transitioned out, 1f = fully resting/visible.
     */
    fun evaluateSingle(
        type: TimelineTransitionType,
        p: Float,
        isExit: Boolean = false
    ): TransitionFrameState {
        val x = p.coerceIn(0f, 1f)
        val dir = if (isExit) -1f else 1f
        return when (type) {
            TimelineTransitionType.NONE -> TransitionFrameState.Identity
            TimelineTransitionType.CROSS_DISSOLVE -> {
                val e = easeInOutQuint(x)
                TransitionFrameState(alpha = e)
            }
            TimelineTransitionType.SLIDE_LEFT -> {
                val e = easeOutExpo(x)
                TransitionFrameState(
                    alpha = (x * 1.4f).coerceIn(0f, 1f),
                    translateXFraction = (1f - e) * 0.45f * dir
                )
            }
            TimelineTransitionType.SLIDE_UP -> {
                val e = easeOutExpo(x)
                TransitionFrameState(
                    alpha = (x * 1.35f).coerceIn(0f, 1f),
                    translateYFraction = (1f - e) * 0.38f * dir
                )
            }
            TimelineTransitionType.ZOOM_IN_BURST -> {
                val e = easeOutExpo(x)
                val s = 0.62f + 0.38f * e
                TransitionFrameState(
                    alpha = (x * 1.6f).coerceIn(0f, 1f),
                    scaleX = s,
                    scaleY = s,
                    blurDp = (1f - e) * 3.5f
                )
            }
            TimelineTransitionType.ZOOM_OUT_PUNCH -> {
                val e = easeOutExpo(x)
                val s = 1.42f - 0.42f * e
                TransitionFrameState(
                    alpha = (x * 1.5f).coerceIn(0f, 1f),
                    scaleX = s,
                    scaleY = s,
                    blurDp = (1f - e) * 2.5f
                )
            }
            TimelineTransitionType.WHIP_PAN -> {
                val e = easeInOutQuint(x)
                val velocity = sin(x * PI).toFloat().coerceIn(0f, 1f)
                TransitionFrameState(
                    alpha = (x * 1.8f).coerceIn(0f, 1f),
                    translateXFraction = (1f - e) * 0.72f * dir,
                    scaleX = 1f + velocity * 0.14f,
                    blurDp = velocity * 6.5f
                )
            }
            TimelineTransitionType.BLUR_DISSOLVE -> {
                val e = easeInOutQuint(x)
                TransitionFrameState(
                    alpha = e,
                    scaleX = 1.06f - 0.06f * e,
                    scaleY = 1.06f - 0.06f * e,
                    blurDp = (1f - e) * 9.0f
                )
            }
            TimelineTransitionType.SPRING_POP -> {
                val s = easeOutSpring(x)
                TransitionFrameState(
                    alpha = (x * 2.4f).coerceIn(0f, 1f),
                    scaleX = (0.45f + 0.55f * s).coerceIn(0.4f, 1.15f),
                    scaleY = (0.45f + 0.55f * s).coerceIn(0.4f, 1.15f)
                )
            }
            TimelineTransitionType.SPIN_IN -> {
                val e = easeOutExpo(x)
                val s = 0.70f + 0.30f * e
                TransitionFrameState(
                    alpha = (x * 1.5f).coerceIn(0f, 1f),
                    scaleX = s,
                    scaleY = s,
                    rotationDegrees = (1f - e) * 28f * dir,
                    blurDp = (1f - e) * 3.0f
                )
            }
            TimelineTransitionType.GLITCH_FLASH -> {
                val e = easeOutExpo(x)
                val peak = sin(x * PI).toFloat().coerceIn(0f, 1f)
                TransitionFrameState(
                    alpha = (0.35f + 0.65f * e).coerceIn(0f, 1f),
                    scaleX = 1f + peak * 0.08f,
                    scaleY = 1f + peak * 0.08f,
                    flashAlpha = peak * 0.78f
                )
            }
        }
    }

    private fun combine(a: TransitionFrameState, b: TransitionFrameState): TransitionFrameState {
        return TransitionFrameState(
            alpha = (a.alpha * b.alpha).coerceIn(0f, 1f),
            translateXFraction = a.translateXFraction + b.translateXFraction,
            translateYFraction = a.translateYFraction + b.translateYFraction,
            scaleX = a.scaleX * b.scaleX,
            scaleY = a.scaleY * b.scaleY,
            rotationDegrees = a.rotationDegrees + b.rotationDegrees,
            blurDp = (a.blurDp + b.blurDp).coerceAtMost(14f),
            flashAlpha = maxOf(a.flashAlpha, b.flashAlpha)
        )
    }
}

/**
 * Interactive live-preview tile for multi-track timeline transitions using the real active frame.
 */
@Composable
fun TimelineTransitionPreviewTile(
    transition: TimelineTransitionType,
    liveBitmap: ImageBitmap?,
    previewModel: Any?,
    phase: Float,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Animate transition in during first 60% of loop, hold clean during remaining 40%
    val progress = if (phase < 0.62f) (phase / 0.62f).coerceIn(0f, 1f) else 1f
    val tr = TimelineTransitionLibrary.evaluateSingle(transition, progress, isExit = false)

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.32f)
        ),
        modifier = modifier
            .width(86.dp)
            .clickable(onClick = onClick)
            .testTag("transition_tile_${transition.id}")
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                    .background(KimoDesign.colors.mediaStageBackground),
                contentAlignment = Alignment.Center
            ) {
                val frameMod = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = tr.alpha
                        translationX = tr.translateXFraction * size.width
                        translationY = tr.translateYFraction * size.height
                        scaleX = tr.scaleX
                        scaleY = tr.scaleY
                        rotationZ = tr.rotationDegrees
                    }
                    .then(if (tr.blurDp > 0.3f) Modifier.blur((tr.blurDp * 0.45f).dp) else Modifier)

                when {
                    liveBitmap != null -> {
                        Image(
                            bitmap = liveBitmap,
                            contentDescription = transition.label,
                            contentScale = ContentScale.Crop,
                            modifier = frameMod
                        )
                    }
                    previewModel != null -> {
                        AsyncImage(
                            model = previewModel,
                            contentDescription = transition.label,
                            contentScale = ContentScale.Crop,
                            modifier = frameMod
                        )
                    }
                    else -> {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .then(frameMod)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.72f))
                        )
                    }
                }

                if (tr.flashAlpha > 0.02f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.White.copy(alpha = tr.flashAlpha))
                    )
                }

                if (selected) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp)
                            .size(15.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = AppIcons.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(10.dp)
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            ) {
                Text(
                    text = transition.label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = transition.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

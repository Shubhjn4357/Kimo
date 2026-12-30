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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.kimo.R
import com.kimo.core.model.ClipTransitionSpec
import com.kimo.core.ui.icons.AppIcons
import com.kimo.design.tokens.KimoDesign
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

enum class TransitionCategory(val label: String) {
    ALL("All"),
    BASIC("Basic"),
    MOVEMENT("Movement"),
    ZOOM("Zoom"),
    LIGHT("Light"),
    GLITCH("Glitch"),
    SPIN("Spin")
}

/**
 * Custom high-frame-rate transition animation library for Kimo's multi-track timeline.
 * Evaluates smooth GPU transform, opacity, blur, and flash states for clip entrances,
 * exits, and inter-clip transitions without allocating per-frame Compose objects.
 */
enum class TimelineTransitionType(
    val id: String,
    val label: String,
    val subtitle: String,
    val category: TransitionCategory
) {
    NONE("none", "None", "Hard cut", TransitionCategory.BASIC),
    CROSS_DISSOLVE("cross_dissolve", "Dissolve", "Silky fade", TransitionCategory.BASIC),
    BLUR_DISSOLVE("blur_dissolve", "Blur Fade", "Focus pull", TransitionCategory.BASIC),
    DIP_TO_BLACK("dip_black", "Fade Black", "Cinematic dip", TransitionCategory.BASIC),
    DIP_TO_WHITE("dip_white", "Fade White", "Bright wash", TransitionCategory.BASIC),
    SPLIT_REVEAL("split_reveal", "Reveal", "Center open", TransitionCategory.BASIC),

    SLIDE_LEFT("slide_left", "Slide Left", "Crisp sweep", TransitionCategory.MOVEMENT),
    SLIDE_RIGHT("slide_right", "Slide Right", "Reverse sweep", TransitionCategory.MOVEMENT),
    SLIDE_UP("slide_up", "Slide Up", "Lift in", TransitionCategory.MOVEMENT),
    SLIDE_DOWN("slide_down", "Slide Down", "Drop in", TransitionCategory.MOVEMENT),
    PUSH_LEFT("push_left", "Push", "Full carry", TransitionCategory.MOVEMENT),
    WHIP_PAN("whip_pan", "Whip Pan", "Horizontal blur", TransitionCategory.MOVEMENT),
    WHIP_UP("whip_up", "Whip Up", "Vertical blur", TransitionCategory.MOVEMENT),
    WHIP_DOWN("whip_down", "Whip Down", "Fast drop", TransitionCategory.MOVEMENT),

    ZOOM_IN_BURST("zoom_in", "Zoom In", "Expo punch", TransitionCategory.ZOOM),
    ZOOM_OUT_PUNCH("zoom_out", "Zoom Out", "Pull reveal", TransitionCategory.ZOOM),
    SPRING_POP("spring_pop", "Spring Pop", "Elastic bounce", TransitionCategory.ZOOM),
    ZOOM_ROTATE("zoom_rotate", "Hyper Zoom", "Tilt punch", TransitionCategory.ZOOM),

    GLITCH_FLASH("flash", "Flash", "Light sweep", TransitionCategory.LIGHT),
    LIGHT_LEAK("light_leak", "Light Leak", "Warm flare", TransitionCategory.LIGHT),
    STROBE_CUT("strobe_cut", "Strobe", "Pulse beat", TransitionCategory.LIGHT),

    RGB_GLITCH("rgb_glitch", "Glitch", "Jitter snap", TransitionCategory.GLITCH),

    SPIN_IN("spin_in", "Swirl In", "Smooth spin", TransitionCategory.SPIN),
    SPIN_OUT("spin_out", "Swirl Out", "Counter spin", TransitionCategory.SPIN),

    BARSOL_WHIP_PILLAR("barsol_whip_pillar", "Pillar Whip", "White whip bar wipe", TransitionCategory.MOVEMENT),
    BARSOL_RED_LEAK("barsol_red_leak", "Red Film Leak", "Crimson flare wash", TransitionCategory.LIGHT),
    BARSOL_IRIS_SLIT("barsol_iris_slit", "Iris Slit", "Horizontal tear open", TransitionCategory.BASIC),
    BARSOL_PIXEL_REVEAL("barsol_pixel_reveal", "Mosaic Snap", "Pixel grid lock", TransitionCategory.GLITCH),
    BARSOL_EMBER_BURN("barsol_ember_burn", "Ember Burn", "Fire edge dissolve", TransitionCategory.LIGHT);

    companion object {
        fun fromId(id: String?): TimelineTransitionType {
            val normalized = when (id?.trim()?.lowercase()) {
                "dissolve" -> "cross_dissolve"
                "fade_black" -> "dip_black"
                "flash_white" -> "flash"
                "glitch" -> "rgb_glitch"
                "whip_left" -> "whip_pan"
                else -> id
            }
            return entries.firstOrNull { it.id == normalized } ?: NONE
        }

        fun byCategory(category: TransitionCategory): List<TimelineTransitionType> {
            return if (category == TransitionCategory.ALL) entries
            else entries.filter { it == NONE || it.category == category }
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
            TimelineTransitionType.DIP_TO_BLACK -> {
                val e = (x * x).coerceIn(0f, 1f)
                TransitionFrameState(alpha = e, scaleX = 0.98f + 0.02f * e, scaleY = 0.98f + 0.02f * e)
            }
            TimelineTransitionType.DIP_TO_WHITE -> {
                val e = easeInOutQuint(x)
                val peak = sin(x * PI).toFloat().coerceIn(0f, 1f)
                TransitionFrameState(alpha = (0.4f + 0.6f * e).coerceIn(0f, 1f), flashAlpha = peak * 0.92f)
            }
            TimelineTransitionType.SPLIT_REVEAL -> {
                val e = easeOutExpo(x)
                TransitionFrameState(
                    alpha = (x * 1.8f).coerceIn(0f, 1f),
                    scaleX = (0.15f + 0.85f * e).coerceIn(0.15f, 1f),
                    scaleY = 1f
                )
            }
            TimelineTransitionType.SLIDE_LEFT -> {
                val e = easeOutExpo(x)
                TransitionFrameState(
                    alpha = (x * 1.4f).coerceIn(0f, 1f),
                    translateXFraction = (1f - e) * 0.45f * dir
                )
            }
            TimelineTransitionType.SLIDE_RIGHT -> {
                val e = easeOutExpo(x)
                TransitionFrameState(
                    alpha = (x * 1.4f).coerceIn(0f, 1f),
                    translateXFraction = -(1f - e) * 0.45f * dir
                )
            }
            TimelineTransitionType.SLIDE_UP -> {
                val e = easeOutExpo(x)
                TransitionFrameState(
                    alpha = (x * 1.35f).coerceIn(0f, 1f),
                    translateYFraction = (1f - e) * 0.38f * dir
                )
            }
            TimelineTransitionType.SLIDE_DOWN -> {
                val e = easeOutExpo(x)
                TransitionFrameState(
                    alpha = (x * 1.35f).coerceIn(0f, 1f),
                    translateYFraction = -(1f - e) * 0.38f * dir
                )
            }
            TimelineTransitionType.PUSH_LEFT -> {
                val e = easeInOutQuint(x)
                TransitionFrameState(
                    alpha = 1f,
                    translateXFraction = (1f - e) * 1.0f * dir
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
            TimelineTransitionType.ZOOM_ROTATE -> {
                val e = easeOutExpo(x)
                val s = 0.52f + 0.48f * e
                TransitionFrameState(
                    alpha = (x * 1.7f).coerceIn(0f, 1f),
                    scaleX = s,
                    scaleY = s,
                    rotationDegrees = (1f - e) * 16f * dir,
                    blurDp = (1f - e) * 4.5f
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
            TimelineTransitionType.WHIP_UP -> {
                val e = easeInOutQuint(x)
                val velocity = sin(x * PI).toFloat().coerceIn(0f, 1f)
                TransitionFrameState(
                    alpha = (x * 1.8f).coerceIn(0f, 1f),
                    translateYFraction = (1f - e) * 0.72f * dir,
                    scaleY = 1f + velocity * 0.14f,
                    blurDp = velocity * 6.5f
                )
            }
            TimelineTransitionType.WHIP_DOWN -> {
                val e = easeInOutQuint(x)
                val velocity = sin(x * PI).toFloat().coerceIn(0f, 1f)
                TransitionFrameState(
                    alpha = (x * 1.8f).coerceIn(0f, 1f),
                    translateYFraction = -(1f - e) * 0.72f * dir,
                    scaleY = 1f + velocity * 0.14f,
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
            TimelineTransitionType.SPIN_OUT -> {
                val e = easeOutExpo(x)
                val s = 1.32f - 0.32f * e
                TransitionFrameState(
                    alpha = (x * 1.5f).coerceIn(0f, 1f),
                    scaleX = s,
                    scaleY = s,
                    rotationDegrees = -(1f - e) * 32f * dir,
                    blurDp = (1f - e) * 3.5f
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
            TimelineTransitionType.LIGHT_LEAK -> {
                val e = easeInOutQuint(x)
                val glow = sin(x * PI).toFloat().coerceIn(0f, 1f)
                TransitionFrameState(
                    alpha = (0.25f + 0.75f * e).coerceIn(0f, 1f),
                    scaleX = 1f + glow * 0.04f,
                    scaleY = 1f + glow * 0.04f,
                    blurDp = glow * 4.0f,
                    flashAlpha = glow * 0.62f
                )
            }
            TimelineTransitionType.STROBE_CUT -> {
                val pulse = if (((x * 6f).toInt() % 2) == 0) 0.52f else 1f
                TransitionFrameState(
                    alpha = (0.4f + 0.6f * x).coerceIn(0f, 1f),
                    flashAlpha = if (x < 0.75f && pulse < 0.8f) 0.55f else 0f
                )
            }
            TimelineTransitionType.RGB_GLITCH -> {
                val e = easeOutExpo(x)
                val jitter = sin(x * PI * 7.0).toFloat() * (1f - e)
                TransitionFrameState(
                    alpha = (0.5f + 0.5f * e).coerceIn(0f, 1f),
                    translateXFraction = jitter * 0.12f,
                    scaleX = 1f + kotlin.math.abs(jitter) * 0.09f,
                    flashAlpha = kotlin.math.abs(jitter) * 0.35f
                )
            }
            TimelineTransitionType.BARSOL_WHIP_PILLAR -> {
                val e = easeInOutQuint(x)
                val velocity = sin(x * PI).toFloat().coerceIn(0f, 1f)
                TransitionFrameState(
                    alpha = (x * 1.9f).coerceIn(0f, 1f),
                    translateXFraction = (1f - e) * 0.85f * dir,
                    scaleX = 1f + velocity * 0.18f,
                    blurDp = velocity * 8.0f,
                    flashAlpha = velocity * 0.45f
                )
            }
            TimelineTransitionType.BARSOL_RED_LEAK -> {
                val e = easeInOutQuint(x)
                val glow = sin(x * PI).toFloat().coerceIn(0f, 1f)
                TransitionFrameState(
                    alpha = (0.30f + 0.70f * e).coerceIn(0f, 1f),
                    scaleX = 1f + glow * 0.05f,
                    scaleY = 1f + glow * 0.05f,
                    flashAlpha = glow * 0.68f
                )
            }
            TimelineTransitionType.BARSOL_IRIS_SLIT -> {
                val e = easeOutExpo(x)
                TransitionFrameState(
                    alpha = (x * 1.6f).coerceIn(0f, 1f),
                    scaleY = (0.08f + 0.92f * e).coerceIn(0.08f, 1f)
                )
            }
            TimelineTransitionType.BARSOL_PIXEL_REVEAL -> {
                val e = easeOutExpo(x)
                val snap = (1f - e)
                TransitionFrameState(
                    alpha = (0.45f + 0.55f * e).coerceIn(0f, 1f),
                    scaleX = 1f + snap * 0.06f,
                    scaleY = 1f + snap * 0.06f,
                    blurDp = snap * 4.0f
                )
            }
            TimelineTransitionType.BARSOL_EMBER_BURN -> {
                val e = easeInOutQuint(x)
                val peak = sin(x * PI).toFloat().coerceIn(0f, 1f)
                TransitionFrameState(
                    alpha = (0.25f + 0.75f * e).coerceIn(0f, 1f),
                    flashAlpha = peak * 0.52f,
                    blurDp = peak * 2.5f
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
    modifier: Modifier = Modifier,
    fallbackDrawableRes: Int = R.drawable.img_onboarding_hero,
    tileWidth: Dp = 86.dp,
    phaseProvider: (() -> Float)? = null
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.32f)
        ),
        modifier = modifier
            .then(if (tileWidth != Dp.Unspecified) Modifier.width(tileWidth) else Modifier)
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
                        val p = phaseProvider?.invoke() ?: phase
                        val progress = if (p < 0.62f) (p / 0.62f).coerceIn(0f, 1f) else 1f
                        val tr = TimelineTransitionLibrary.evaluateSingle(transition, progress, isExit = false)
                        alpha = tr.alpha
                        translationX = tr.translateXFraction * size.width
                        translationY = tr.translateYFraction * size.height
                        scaleX = tr.scaleX
                        scaleY = tr.scaleY
                        rotationZ = tr.rotationDegrees
                    }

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
                        val context = LocalContext.current
                        val boundedRequest = remember(previewModel, context) {
                            ImageRequest.Builder(context)
                                .data(previewModel)
                                .size(200, 150)
                                .crossfade(false)
                                .build()
                        }
                        AsyncImage(
                            model = boundedRequest,
                            contentDescription = transition.label,
                            contentScale = ContentScale.Crop,
                            modifier = frameMod
                        )
                    }
                    else -> {
                        Image(
                            painter = painterResource(id = fallbackDrawableRes),
                            contentDescription = transition.label,
                            contentScale = ContentScale.Crop,
                            modifier = frameMod
                        )
                    }
                }

                androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                    val p = phaseProvider?.invoke() ?: phase
                    val progress = if (p < 0.62f) (p / 0.62f).coerceIn(0f, 1f) else 1f
                    val tr = TimelineTransitionLibrary.evaluateSingle(transition, progress, isExit = false)
                    if (tr.flashAlpha > 0.02f) {
                        drawRect(color = Color.White.copy(alpha = tr.flashAlpha))
                    }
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

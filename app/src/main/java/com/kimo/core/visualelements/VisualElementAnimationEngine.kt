package com.kimo.core.visualelements

import java.util.UUID
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Computed per-frame visual transform shared between live Compose preview and Media3 export.
 */
data class AnimatedVisualTransform(
    val alpha: Float,
    val translationXNorm: Float,
    val translationYNorm: Float,
    val scale: Float,
    val rotationDeg: Float,
    val counterProgress: Float,
    val loopPhase: Float
)

/**
 * Pure Kotlin animation, easing, keyframe interpolation, and first-class timeline manipulation
 * engine for [VisualElement] objects.
 */
object VisualElementAnimationEngine {

    private const val MIN_DURATION_MS = 300L
    private const val ENTER_WINDOW_MS = 480L
    private const val EXIT_WINDOW_MS = 420L

    fun activeElementsAt(elements: List<VisualElement>, playheadMs: Long): List<VisualElement> =
        elements
            .filter { it.visible && playheadMs >= it.startTimeMs && playheadMs < it.startTimeMs + it.durationMs }
            .sortedWith(compareBy<VisualElement>({ it.layer.zOrderBase }, { it.zIndex }))

    fun evaluateAt(element: VisualElement, playheadMs: Long): AnimatedVisualTransform {
        val localMs = (playheadMs - element.startTimeMs).coerceIn(0L, element.durationMs.coerceAtLeast(1L))
        val durMs = element.durationMs.coerceAtLeast(1L)
        val remainingMs = (durMs - localMs).coerceAtLeast(0L)

        val enterDuration = minOf(ENTER_WINDOW_MS, durMs / 2L).coerceAtLeast(120L)
        val exitDuration = minOf(EXIT_WINDOW_MS, durMs / 2L).coerceAtLeast(120L)

        val enterT = (localMs.toFloat() / enterDuration.toFloat()).coerceIn(0f, 1f)
        val exitT = (1f - (remainingMs.toFloat() / exitDuration.toFloat())).coerceIn(0f, 1f)

        val enterEase = easeOutCubic(enterT)
        val exitEase = easeInCubic(exitT)
        val bobPhase = (localMs.toFloat() / 1000f) * element.motionSpeed.coerceIn(0.25f, 3f)

        var alpha = element.opacity.coerceIn(0f, 1f)
        var tx = 0f
        var ty = 0f
        var scale = element.scale.coerceIn(0.25f, 3.0f)
        var rotation = element.rotation

        // Entrance animation
        when (element.animationIn) {
            VisualAnimationPreset.FADE_UP.id -> {
                alpha *= enterEase
                ty += (1f - enterEase) * 0.055f
            }
            VisualAnimationPreset.FADE_DOWN.id -> {
                alpha *= enterEase
                ty -= (1f - enterEase) * 0.055f
            }
            VisualAnimationPreset.POP_SCALE.id -> {
                alpha *= enterT.coerceIn(0f, 1f)
                scale *= (0.55f + 0.45f * easeOutBack(enterT))
            }
            VisualAnimationPreset.SLIDE_LEFT.id -> {
                alpha *= enterEase
                tx -= (1f - enterEase) * 0.16f
            }
            VisualAnimationPreset.SLIDE_RIGHT.id -> {
                alpha *= enterEase
                tx += (1f - enterEase) * 0.16f
            }
            VisualAnimationPreset.ZOOM_IN.id -> {
                alpha *= enterEase
                scale *= (1.30f - 0.30f * enterEase)
            }
            VisualAnimationPreset.FLOAT_BOB.id -> {
                alpha *= enterEase
                ty += sin(bobPhase * PI.toFloat() * 1.4f) * 0.012f
            }
            else -> Unit
        }

        // Exit animation
        if (remainingMs < exitDuration) {
            when (element.animationOut) {
                VisualOutAnimationPreset.FADE_OUT.id -> alpha *= (1f - exitEase)
                VisualOutAnimationPreset.SLIDE_DOWN.id -> {
                    alpha *= (1f - exitEase)
                    ty += exitEase * 0.05f
                }
                VisualOutAnimationPreset.SHRINK_OUT.id -> {
                    alpha *= (1f - exitEase)
                    scale *= (1f - 0.35f * exitEase)
                }
                VisualOutAnimationPreset.ZOOM_OUT.id -> {
                    alpha *= (1f - exitEase)
                    scale *= (1f + 0.25f * exitEase)
                }
                else -> Unit
            }
        }

        // Optional keyframe interpolation overrides
        if (element.keyframes.isNotEmpty()) {
            val sorted = element.keyframes.sortedBy { it.offsetMs }
            val before = sorted.lastOrNull { it.offsetMs <= localMs }
            val after = sorted.firstOrNull { it.offsetMs > localMs }
            if (before != null && after != null && after.offsetMs > before.offsetMs) {
                val frac = ((localMs - before.offsetMs).toFloat() / (after.offsetMs - before.offsetMs).toFloat())
                    .coerceIn(0f, 1f)
                val eased = easeOutCubic(frac)
                if (before.x != null && after.x != null) tx += lerp(before.x, after.x, eased) - element.x
                if (before.y != null && after.y != null) ty += lerp(before.y, after.y, eased) - element.y
                if (before.scale != null && after.scale != null) scale = lerp(before.scale, after.scale, eased)
                if (before.rotation != null && after.rotation != null) rotation = lerp(before.rotation, after.rotation, eased)
                if (before.opacity != null && after.opacity != null) alpha = lerp(before.opacity, after.opacity, eased)
            } else if (before != null) {
                before.scale?.let { scale = it }
                before.rotation?.let { rotation = it }
                before.opacity?.let { alpha = it }
                before.x?.let { tx += it - element.x }
                before.y?.let { ty += it - element.y }
            }
        }

        val countDuration = minOf(1_400L, (durMs * 0.65f).toLong()).coerceAtLeast(300L)
        val counterProgress = easeOutCubic((localMs.toFloat() / countDuration.toFloat()).coerceIn(0f, 1f))

        return AnimatedVisualTransform(
            alpha = alpha.coerceIn(0f, 1f),
            translationXNorm = tx,
            translationYNorm = ty,
            scale = scale.coerceIn(0.1f, 4f),
            rotationDeg = rotation,
            counterProgress = counterProgress,
            loopPhase = (bobPhase % 1f)
        )
    }

    // ── First-Class Timeline Manipulation Operations ─────────────────────────────────────

    fun splitAtTimeMs(elements: List<VisualElement>, elementId: String, splitTimeMs: Long): List<VisualElement> {
        val target = elements.firstOrNull { it.id == elementId } ?: return elements
        val endMs = target.startTimeMs + target.durationMs
        if (splitTimeMs <= target.startTimeMs + MIN_DURATION_MS || splitTimeMs >= endMs - MIN_DURATION_MS) {
            return elements
        }
        val firstDur = splitTimeMs - target.startTimeMs
        val secondDur = endMs - splitTimeMs
        val first = target.copy(durationMs = firstDur)
        val second = target.copy(
            id = "ve_${UUID.randomUUID().toString().take(8)}",
            startTimeMs = splitTimeMs,
            durationMs = secondDur,
            zIndex = target.zIndex + 1
        )
        return elements.flatMap { if (it.id == elementId) listOf(first, second) else listOf(it) }
    }

    fun duplicateElement(elements: List<VisualElement>, elementId: String): Pair<List<VisualElement>, String?> {
        val target = elements.firstOrNull { it.id == elementId } ?: return elements to null
        val nextZ = (elements.maxOfOrNull { it.zIndex } ?: 0) + 1
        val cloneId = "ve_${UUID.randomUUID().toString().take(8)}"
        val clone = target.copy(
            id = cloneId,
            x = (target.x + 0.04f).coerceIn(0.1f, 0.9f),
            y = (target.y + 0.04f).coerceIn(0.1f, 0.9f),
            zIndex = nextZ
        )
        return (elements + clone) to cloneId
    }

    fun trimElement(
        elements: List<VisualElement>,
        elementId: String,
        newStartMs: Long,
        newDurationMs: Long
    ): List<VisualElement> = elements.map { el ->
        if (el.id != elementId) el
        else el.copy(
            startTimeMs = newStartMs.coerceAtLeast(0L),
            durationMs = newDurationMs.coerceAtLeast(MIN_DURATION_MS)
        )
    }

    fun moveZOrder(elements: List<VisualElement>, elementId: String, bringForward: Boolean): List<VisualElement> {
        val target = elements.firstOrNull { it.id == elementId } ?: return elements
        val newZ = if (bringForward) {
            (elements.maxOfOrNull { it.zIndex } ?: target.zIndex) + 1
        } else {
            (elements.minOfOrNull { it.zIndex } ?: target.zIndex) - 1
        }
        return elements.map { if (it.id == elementId) it.copy(zIndex = newZ) else it }
    }

    fun extractStyle(element: VisualElement): VisualStyleClipboard = VisualStyleClipboard(
        backgroundColor = element.backgroundColor,
        foregroundColor = element.foregroundColor,
        accentColor = element.accentColor,
        cornerRadius = element.cornerRadius,
        borderWidth = element.borderWidth,
        blurStrength = element.blurStrength,
        shadowStrength = element.shadowStrength,
        opacity = element.opacity,
        animationIn = element.animationIn,
        animationOut = element.animationOut,
        blendModeName = element.blendModeName
    )

    fun pasteStyle(element: VisualElement, style: VisualStyleClipboard): VisualElement = element.copy(
        backgroundColor = style.backgroundColor,
        foregroundColor = style.foregroundColor,
        accentColor = style.accentColor,
        cornerRadius = style.cornerRadius,
        borderWidth = style.borderWidth,
        blurStrength = style.blurStrength,
        shadowStrength = style.shadowStrength,
        opacity = style.opacity,
        animationIn = style.animationIn,
        animationOut = style.animationOut,
        blendModeName = style.blendModeName
    )

    fun groupElements(elements: List<VisualElement>, ids: Set<String>): List<VisualElement> {
        if (ids.size < 2) return elements
        val groupId = "grp_${UUID.randomUUID().toString().take(6)}"
        return elements.map { if (it.id in ids) it.copy(groupId = groupId) else it }
    }

    fun ungroupElements(elements: List<VisualElement>, groupId: String): List<VisualElement> =
        elements.map { if (it.groupId == groupId) it.copy(groupId = null) else it }

    fun frameSignature(active: List<VisualElement>, playheadMs: Long): String {
        if (active.isEmpty()) return "EMPTY"
        val bucketMs = (playheadMs / 33L) * 33L
        return buildString(128) {
            append("VE|").append(bucketMs)
            active.forEach { el ->
                append('|').append(el.id)
                    .append(':').append(el.text)
                    .append(':').append((el.x * 100f).roundToInt())
                    .append(':').append((el.y * 100f).roundToInt())
                    .append(':').append((el.scale * 100f).roundToInt())
                    .append(':').append(el.backgroundColor)
                    .append(':').append(el.accentColor)
                    .append(':').append(el.zIndex)
            }
        }
    }

    private fun easeOutCubic(t: Float): Float {
        val inv = 1f - t.coerceIn(0f, 1f)
        return 1f - inv * inv * inv
    }

    private fun easeInCubic(t: Float): Float {
        val c = t.coerceIn(0f, 1f)
        return c * c * c
    }

    private fun easeOutBack(t: Float): Float {
        val c = t.coerceIn(0f, 1f) - 1f
        val c1 = 1.70158f
        val c3 = c1 + 1f
        return 1f + c3 * c * c * c + c1 * c * c
    }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t
}

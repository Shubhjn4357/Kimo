package com.kimo.core.motion

import com.kimo.core.model.EasingSpec
import com.kimo.core.model.EditorClip
import com.kimo.core.model.Keyframe
import com.kimo.core.model.KeyframeProperty
import com.kimo.core.timeline.TimelineEngine
import java.util.UUID
import kotlin.math.roundToLong

data class CopiedKeyframeTimingEntry(
    val normalizedTime: Float, // 0f..1f across source clip duration
    val property: KeyframeProperty,
    val value: Float,
    val easing: EasingSpec
)

data class ClipTimingClipboard(
    val sourceLabel: String,
    val entries: List<CopiedKeyframeTimingEntry>
)

/**
 * Pure Kotlin helper for copying & pasting keyframe animation timing across clips
 * of different durations, and applying an easing curve to all keyframes on a clip.
 */
object KeyframeTimingClipboard {

    fun captureFromClip(clip: EditorClip): ClipTimingClipboard? {
        if (clip.keyframes.isEmpty()) return null
        val durUs = TimelineEngine.clipDurationUs(clip).coerceAtLeast(100_000L).toFloat()
        val entries = clip.keyframes
            .sortedBy { it.timeOffsetUs }
            .map { kf ->
                CopiedKeyframeTimingEntry(
                    normalizedTime = (kf.timeOffsetUs.toFloat() / durUs).coerceIn(0f, 1f),
                    property = kf.property,
                    value = kf.value,
                    easing = kf.easing
                )
            }
        return ClipTimingClipboard(
            sourceLabel = clip.label.ifBlank { "Clip" },
            entries = entries
        )
    }

    /**
     * Pastes captured keyframe timing onto [target], scaling timestamps proportionally
     * to [target]'s duration while keeping the target clip's media, trim, and color intact.
     */
    fun applyToClip(target: EditorClip, clipboard: ClipTimingClipboard): EditorClip {
        if (clipboard.entries.isEmpty()) return target
        val targetDurUs = TimelineEngine.clipDurationUs(target).coerceAtLeast(100_000L)
        val scaledKeyframes = clipboard.entries.map { entry ->
            Keyframe(
                id = "kf_${UUID.randomUUID().toString().take(8)}",
                timeOffsetUs = (entry.normalizedTime * targetDurUs).roundToLong().coerceIn(0L, targetDurUs),
                property = entry.property,
                value = entry.value,
                easing = entry.easing,
                enabled = true
            )
        }
        return target.copy(keyframes = scaledKeyframes)
    }

    /**
     * Applies [easing] uniformly to every keyframe on [clip] so motion feel stays cohesive.
     */
    fun applyEasingToAllKeyframes(clip: EditorClip, easing: EasingSpec): EditorClip {
        if (clip.keyframes.isEmpty()) return clip
        return clip.copy(
            keyframes = clip.keyframes.map { it.copy(easing = easing) }
        )
    }
}

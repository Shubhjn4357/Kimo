package com.kimo.features.studio

import com.kimo.core.model.EditorProject
import com.kimo.core.timeline.TimelineEngine
import kotlin.math.abs

internal data class MagneticSnapResult(
    val snappedUs: Long,
    val snapLineUs: Long?,
    val didSnap: Boolean
)

/**
 * Computes a zoom-aware magnetic snap threshold so snapping feels consistently strong
 * (`~11.dp` in screen space) whether zoomed all the way in or zoomed all the way out.
 */
internal fun computeMagneticSnapThresholdUs(
    pxPerSecPx: Float,
    densityPx: Float,
    magnetDp: Float = 11f
): Long {
    val safePxPerSec = pxPerSecPx.coerceAtLeast(1f)
    val magnetPx = (magnetDp * densityPx.coerceAtLeast(1f))
    val us = ((magnetPx / safePxPerSec) * 1_000_000f).toLong()
    return us.coerceIn(55_000L, 420_000L)
}

/**
 * Collects all magnetic snap anchor timestamps (in microseconds) across the timeline:
 * `0s`, the playhead dragbar, clip start/end edges across every track, Depth Text bounds,
 * Props & B-Roll bounds, and timeline markers.
 */
internal fun collectTimelineSnapTargetsUs(
    project: EditorProject,
    playheadUs: Long,
    includePlayhead: Boolean = true,
    excludeClipId: String? = null,
    excludeDepthText: Boolean = false,
    excludeVisualElementId: String? = null
): List<Long> {
    val targets = ArrayList<Long>(project.tracks.size * 6 + project.visualElements.size * 2 + 8)
    targets.add(0L)
    if (includePlayhead && playheadUs >= 0L) {
        targets.add(playheadUs)
    }
    project.tracks.forEach { track ->
        track.clips.forEach { clip ->
            if (clip.id != excludeClipId) {
                val startUs = clip.timelineStartUs.coerceAtLeast(0L)
                val durUs = TimelineEngine.clipDurationUs(clip)
                val endUs = startUs + durUs
                targets.add(startUs)
                targets.add(endUs)
                clip.beatMarkersUs.forEach { beatOffsetUs ->
                    if (beatOffsetUs in 0L..durUs) {
                        targets.add(startUs + beatOffsetUs)
                    }
                }
            }
        }
    }
    project.markers.forEach { marker ->
        if (marker.timeUs >= 0L) targets.add(marker.timeUs)
    }
    if (!excludeDepthText) {
        project.effectiveDepthTypographyItems().forEach { dt ->
            if (dt.enabled) {
                if (dt.startUs >= 0L) targets.add(dt.startUs)
                if (dt.endUs > dt.startUs) targets.add(dt.endUs)
            }
        }
    }
    project.visualElements.forEach { el ->
        if (el.id != excludeVisualElementId) {
            val startUs = (el.startTimeMs * 1_000L).coerceAtLeast(0L)
            val endUs = startUs + (el.durationMs.coerceAtLeast(100L) * 1_000L)
            targets.add(startUs)
            targets.add(endUs)
        }
    }
    return targets.distinct().sorted()
}

/**
 * Magnetically snaps a single moving edge (trim handle or playhead scrub) to the nearest target.
 */
internal fun snapEdgeMagneticallyUs(
    rawEdgeUs: Long,
    targetsUs: List<Long>,
    thresholdUs: Long
): MagneticSnapResult {
    var bestTarget: Long? = null
    var bestDist = thresholdUs + 1L
    for (target in targetsUs) {
        val dist = abs(rawEdgeUs - target)
        if (dist < bestDist) {
            bestDist = dist
            bestTarget = target
        }
    }
    return if (bestTarget != null) {
        MagneticSnapResult(snappedUs = bestTarget, snapLineUs = bestTarget, didSnap = true)
    } else {
        MagneticSnapResult(snappedUs = rawEdgeUs, snapLineUs = null, didSnap = false)
    }
}

/**
 * Magnetically snaps a moving clip/layer span by checking BOTH its leading start edge
 * and trailing end edge against all timeline snap targets, returning the tighter pull.
 */
internal fun snapSpanMoveMagneticallyUs(
    rawStartUs: Long,
    durationUs: Long,
    targetsUs: List<Long>,
    thresholdUs: Long
): MagneticSnapResult {
    val safeStart = rawStartUs.coerceAtLeast(0L)
    val safeDur = durationUs.coerceAtLeast(0L)
    val rawEnd = safeStart + safeDur

    var bestStart = safeStart
    var bestLine: Long? = null
    var bestDist = thresholdUs + 1L

    for (target in targetsUs) {
        val startDist = abs(safeStart - target)
        if (startDist < bestDist) {
            bestDist = startDist
            bestStart = target.coerceAtLeast(0L)
            bestLine = target
        }
        val endDist = abs(rawEnd - target)
        if (endDist < bestDist && target >= safeDur) {
            bestDist = endDist
            bestStart = (target - safeDur).coerceAtLeast(0L)
            bestLine = target
        }
    }
    return if (bestLine != null) {
        MagneticSnapResult(snappedUs = bestStart, snapLineUs = bestLine, didSnap = true)
    } else {
        MagneticSnapResult(snappedUs = safeStart, snapLineUs = null, didSnap = false)
    }
}

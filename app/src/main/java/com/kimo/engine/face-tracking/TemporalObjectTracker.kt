package com.kimo.engine.facetracking

import com.kimo.domain.analysis.DetectedSubjectKind
import com.kimo.domain.analysis.NormalizedRect
import com.kimo.domain.analysis.ObjectTrack
import com.kimo.domain.analysis.TrackedObjectObservation
import com.kimo.engine.FrameDetectionSample
import com.kimo.engine.TemporalTracker
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Deterministic IoU + centroid temporal tracker maintaining persistent TrackIds across frames,
 * velocity vectors, and short-term occlusion bridging.
 */
class TemporalObjectTracker(
    private val maxOcclusionGapMs: Long = 1_800L,
    private val minMatchScore: Float = 0.25f
) : TemporalTracker {

    private data class ActiveTrackState(
        val trackId: String,
        val kind: DetectedSubjectKind,
        val label: String,
        val observations: MutableList<TrackedObjectObservation>,
        var lastBox: NormalizedRect,
        var lastSeenMs: Long,
        var detCounter: Int = 0
    )

    override fun associateTracks(
        assetId: String,
        samples: List<FrameDetectionSample>
    ): List<ObjectTrack> {
        if (samples.isEmpty()) return emptyList()
        val tracks = mutableListOf<ActiveTrackState>()
        var nextTrackNum = 1

        samples.sortedBy { it.timestampMs }.forEach { sample ->
            val candidates = mutableListOf<Triple<DetectedSubjectKind, String, NormalizedRect>>()
            sample.faces.forEach { candidates.add(Triple(DetectedSubjectKind.FACE, "Face", it)) }
            if (sample.faces.isEmpty()) {
                sample.persons.forEach { candidates.add(Triple(DetectedSubjectKind.PERSON, "Subject", it)) }
            }
            sample.objects.forEach { (label, box) ->
                candidates.add(Triple(DetectedSubjectKind.OBJECT, label, box))
            }

            val matchedTrackIds = HashSet<String>()
            candidates.forEach { (kind, label, box) ->
                var bestTrack: ActiveTrackState? = null
                var bestScore = minMatchScore

                for (track in tracks) {
                    if (track.trackId in matchedTrackIds) continue
                    if (track.kind != kind) continue
                    val gapMs = sample.timestampMs - track.lastSeenMs
                    if (gapMs < 0L || gapMs > maxOcclusionGapMs) continue

                    val iou = computeIoU(track.lastBox, box)
                    val dist = hypot(track.lastBox.centerX - box.centerX, track.lastBox.centerY - box.centerY)
                    val proximity = (1f - dist * 1.4f).coerceIn(0f, 1f)
                    val score = iou * 0.65f + proximity * 0.35f
                    if (score >= bestScore) {
                        bestScore = score
                        bestTrack = track
                    }
                }

                if (bestTrack != null) {
                    matchedTrackIds.add(bestTrack.trackId)
                    val prevObs = bestTrack.observations.last()
                    val dtSec = ((sample.timestampMs - prevObs.timestampMs).coerceAtLeast(1L)) / 1000f
                    val vx = (box.centerX - prevObs.box.centerX) / dtSec
                    val vy = (box.centerY - prevObs.box.centerY) / dtSec
                    bestTrack.detCounter++
                    bestTrack.observations.add(
                        TrackedObjectObservation(
                            timestampMs = sample.timestampMs,
                            detectionId = "${bestTrack.trackId}_d${bestTrack.detCounter}",
                            box = box,
                            confidence = bestScore.coerceIn(0.5f, 0.98f),
                            velocityX = vx,
                            velocityY = vy,
                            isOccluded = false
                        )
                    )
                    bestTrack.lastBox = box
                    bestTrack.lastSeenMs = sample.timestampMs
                } else {
                    val trackId = "${assetId}_trk_${nextTrackNum++}"
                    val state = ActiveTrackState(
                        trackId = trackId,
                        kind = kind,
                        label = label,
                        observations = mutableListOf(
                            TrackedObjectObservation(
                                timestampMs = sample.timestampMs,
                                detectionId = "${trackId}_d0",
                                box = box,
                                confidence = 0.85f
                            )
                        ),
                        lastBox = box,
                        lastSeenMs = sample.timestampMs
                    )
                    tracks.add(state)
                    matchedTrackIds.add(trackId)
                }
            }
        }

        val totalSpanMs = (samples.maxOf { it.timestampMs } - samples.minOf { it.timestampMs }).coerceAtLeast(1L)
        return tracks.map { st ->
            val firstMs = st.observations.first().timestampMs
            val lastMs = st.observations.last().timestampMs
            val avgConf = st.observations.map { it.confidence }.average().toFloat()
            val motion = st.observations.map { abs(it.velocityX) + abs(it.velocityY) }.average().toFloat()
            val visibility = (st.observations.size.toFloat() / samples.size.toFloat()).coerceIn(0f, 1f)
            val spanFraction = ((lastMs - firstMs).toFloat() / totalSpanMs.toFloat()).coerceIn(0.1f, 1f)
            ObjectTrack(
                trackId = st.trackId,
                assetId = assetId,
                kind = st.kind,
                label = st.label,
                firstSeenMs = firstMs,
                lastSeenMs = lastMs,
                avgConfidence = avgConf,
                visibilityRatio = maxOf(visibility, spanFraction * 0.6f).coerceIn(0f, 1f),
                motionIntensity = motion.coerceIn(0f, 2f),
                observations = st.observations
            )
        }.sortedByDescending { it.visibilityRatio * it.observations.size }
    }

    companion object {
        fun computeIoU(a: NormalizedRect, b: NormalizedRect): Float {
            val interLeft = maxOf(a.left, b.left)
            val interTop = maxOf(a.top, b.top)
            val interRight = minOf(a.right, b.right)
            val interBottom = minOf(a.bottom, b.bottom)
            val interW = (interRight - interLeft).coerceAtLeast(0f)
            val interH = (interBottom - interTop).coerceAtLeast(0f)
            val interArea = interW * interH
            if (interArea <= 0f) return 0f
            val unionArea = (a.width * a.height) + (b.width * b.height) - interArea
            return if (unionArea > 0f) (interArea / unionArea).coerceIn(0f, 1f) else 0f
        }
    }
}

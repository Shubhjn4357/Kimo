package com.kimo.features.studio

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ScrubbingModeParameters
import com.google.common.collect.ImmutableSet
import kotlin.math.abs

internal enum class ScrubSeekTier {
    /** Slow forward drag or short-clip precision scrub: exact intra-GOP decoding. */
    EXACT_PRECISION,

    /** Moderate forward drag or controlled backward scrub: tight tolerance (~180–250ms) to avoid GOP stalls. */
    RESPONSIVE_DRAG,

    /** Fast drag or fling across timeline: wider sync-point tolerance (~500ms) for fluid 60fps preview. */
    FAST_FLING
}

internal data class ScrubSeekDecision(
    val shouldDispatch: Boolean,
    val tier: ScrubSeekTier,
    val tierChanged: Boolean,
    val fractionalTolerance: Double?,
    val targetSliceIdx: Int,
    val targetOffsetMs: Long,
    val isSliceBoundaryCross: Boolean
)

/**
 * Velocity- and direction-adaptive Media3 scrubbing coordinator.
 *
 * Eliminates decoder starvation, frozen frames, and frame jumps during timeline scrubbing by:
 * 1. Keeping forward slow drags frame-exact (benefiting from Media3 intra-GOP keyframe-reset skipping).
 * 2. Applying tight fractional seek tolerance on backward drags and faster drags so hardware MediaCodec
 *    never stalls decoding 30–60 P/B frames per scroll pixel.
 * 3. Applying hysteresis to tier transitions so ScrubbingModeParameters isn't thrashed on noisy touch speed.
 * 4. Frame-pacing seeks while guaranteeing immediate dispatch on clip boundary crossings and exact settle
 *    when the user pauses mid-hold or lifts their finger.
 */
internal class StudioScrubbingEngine {

    private var active: Boolean = false
    private var lastSliceIdx: Int = -1
    private var lastOffsetMs: Long = -1L
    private var lastDispatchWallMs: Long = 0L
    private var lastSampleWallMs: Long = 0L
    private var lastSampleTargetUs: Long = 0L
    private var smoothedSpeedRatio: Double = 0.0
    private var currentTier: ScrubSeekTier = ScrubSeekTier.EXACT_PRECISION
    private var lastTierChangeWallMs: Long = 0L
    private var lastDispatchedWasExact: Boolean = false

    private var pendingTargetUs: Long? = null
    private var pendingSliceIdx: Int = -1
    private var pendingOffsetMs: Long = -1L
    private var pendingSliceDurationUs: Long = 0L

    fun begin(initialPlayheadUs: Long, nowMs: Long = System.currentTimeMillis()) {
        active = true
        lastSliceIdx = -1
        lastOffsetMs = -1L
        lastDispatchWallMs = 0L
        lastSampleWallMs = nowMs
        lastSampleTargetUs = initialPlayheadUs
        smoothedSpeedRatio = 0.0
        currentTier = ScrubSeekTier.EXACT_PRECISION
        lastTierChangeWallMs = nowMs
        lastDispatchedWasExact = false
        clearPending()
    }

    fun evaluateScrub(
        targetUs: Long,
        sliceIdx: Int,
        offsetMs: Long,
        sliceDurationUs: Long,
        nowMs: Long = System.currentTimeMillis()
    ): ScrubSeekDecision {
        if (!active) {
            begin(targetUs, nowMs)
        }

        val isSliceCross = lastSliceIdx >= 0 && sliceIdx != lastSliceIdx
        val isFirstSeek = lastSliceIdx < 0

        // Skip sub-frame noise (<8ms) on the same slice once we've dispatched at least one seek
        if (!isFirstSeek && !isSliceCross && abs(offsetMs - lastOffsetMs) < MIN_DELTA_MS) {
            return ScrubSeekDecision(
                shouldDispatch = false,
                tier = currentTier,
                tierChanged = false,
                fractionalTolerance = fractionalToleranceFor(currentTier, sliceDurationUs, isBackward = false),
                targetSliceIdx = sliceIdx,
                targetOffsetMs = offsetMs,
                isSliceBoundaryCross = false
            )
        }

        val dtMs = (nowMs - lastSampleWallMs).coerceAtLeast(1L)
        val deltaUs = targetUs - lastSampleTargetUs
        val isBackward = deltaUs < -12_000L
        val instantSpeed = abs(deltaUs).toDouble() / (dtMs.toDouble() * 1000.0)
        smoothedSpeedRatio = if (isFirstSeek) {
            instantSpeed
        } else {
            smoothedSpeedRatio * 0.62 + instantSpeed * 0.38
        }
        lastSampleWallMs = nowMs
        lastSampleTargetUs = targetUs

        val desiredTier = resolveDesiredTier(
            speedRatio = smoothedSpeedRatio,
            isBackward = isBackward,
            sliceDurationUs = sliceDurationUs
        )
        val tierChanged = if (desiredTier != currentTier) {
            // Escalate to faster tolerance immediately to prevent stalls; de-escalate after brief hysteresis
            val escalating = desiredTier.ordinal > currentTier.ordinal
            val canDeescalate = (nowMs - lastTierChangeWallMs) >= TIER_DEESCALATE_HOLD_MS
            if (isFirstSeek || escalating || canDeescalate) {
                currentTier = desiredTier
                lastTierChangeWallMs = nowMs
                true
            } else {
                false
            }
        } else {
            false
        }

        val minIntervalMs = minIntervalMsFor(currentTier)
        val elapsedSinceDispatch = nowMs - lastDispatchWallMs
        val shouldDispatch = isFirstSeek || isSliceCross || elapsedSinceDispatch >= minIntervalMs

        val tolerance = fractionalToleranceFor(currentTier, sliceDurationUs, isBackward)

        if (shouldDispatch) {
            lastSliceIdx = sliceIdx
            lastOffsetMs = offsetMs
            lastDispatchWallMs = nowMs
            lastDispatchedWasExact = (currentTier == ScrubSeekTier.EXACT_PRECISION && tolerance == null)
            clearPending()
        } else {
            pendingTargetUs = targetUs
            pendingSliceIdx = sliceIdx
            pendingOffsetMs = offsetMs
            pendingSliceDurationUs = sliceDurationUs
        }

        return ScrubSeekDecision(
            shouldDispatch = shouldDispatch,
            tier = currentTier,
            tierChanged = tierChanged,
            fractionalTolerance = tolerance,
            targetSliceIdx = sliceIdx,
            targetOffsetMs = offsetMs,
            isSliceBoundaryCross = isSliceCross
        )
    }

    /**
     * When the user pauses their finger while still holding the timeline (no new scroll events for >=32ms),
     * flush any coalesced target so the preview immediately sharpens to the exact held frame.
     */
    fun flushPendingIfIdle(nowMs: Long = System.currentTimeMillis()): ScrubSeekDecision? {
        if (!active) return null
        val pSliceIdx = pendingSliceIdx
        val pOffsetMs = pendingOffsetMs
        if (pendingTargetUs == null || pSliceIdx < 0 || pOffsetMs < 0L) return null
        if ((nowMs - lastDispatchWallMs) < IDLE_FLUSH_MS) return null

        val isSliceCross = lastSliceIdx >= 0 && pSliceIdx != lastSliceIdx
        val tierChanged = currentTier != ScrubSeekTier.EXACT_PRECISION
        currentTier = ScrubSeekTier.EXACT_PRECISION
        lastTierChangeWallMs = nowMs
        lastSliceIdx = pSliceIdx
        lastOffsetMs = pOffsetMs
        lastDispatchWallMs = nowMs
        lastDispatchedWasExact = true
        clearPending()

        return ScrubSeekDecision(
            shouldDispatch = true,
            tier = ScrubSeekTier.EXACT_PRECISION,
            tierChanged = tierChanged,
            fractionalTolerance = null,
            targetSliceIdx = pSliceIdx,
            targetOffsetMs = pOffsetMs,
            isSliceBoundaryCross = isSliceCross
        )
    }

    /**
     * Returns true if exiting scrubbing mode should issue a final exact settle seek to [finalSliceIdx]/[finalOffsetMs].
     * Skips redundant seeks when we already rendered the exact same frame (<16ms delta), preventing finger-up jumps.
     */
    fun endAndNeedsFinalExactSeek(finalSliceIdx: Int, finalOffsetMs: Long): Boolean {
        val alreadyExactAtTarget = active &&
            lastDispatchedWasExact &&
            pendingTargetUs == null &&
            finalSliceIdx >= 0 &&
            finalSliceIdx == lastSliceIdx &&
            abs(finalOffsetMs - lastOffsetMs) <= EXACT_SETTLE_SKIP_MS
        reset()
        return finalSliceIdx >= 0 && !alreadyExactAtTarget
    }

    fun reset() {
        active = false
        lastSliceIdx = -1
        lastOffsetMs = -1L
        lastDispatchWallMs = 0L
        lastSampleWallMs = 0L
        lastSampleTargetUs = 0L
        smoothedSpeedRatio = 0.0
        currentTier = ScrubSeekTier.EXACT_PRECISION
        lastTierChangeWallMs = 0L
        lastDispatchedWasExact = false
        clearPending()
    }

    private fun clearPending() {
        pendingTargetUs = null
        pendingSliceIdx = -1
        pendingOffsetMs = -1L
        pendingSliceDurationUs = 0L
    }

    private fun resolveDesiredTier(
        speedRatio: Double,
        isBackward: Boolean,
        sliceDurationUs: Long
    ): ScrubSeekTier {
        if (sliceDurationUs <= SHORT_CLIP_EXACT_US && speedRatio <= 2.4 && !isBackward) {
            return ScrubSeekTier.EXACT_PRECISION
        }
        return when {
            speedRatio > FAST_FLING_SPEED_THRESHOLD -> ScrubSeekTier.FAST_FLING
            isBackward && speedRatio > 0.35 -> ScrubSeekTier.RESPONSIVE_DRAG
            speedRatio > RESPONSIVE_DRAG_SPEED_THRESHOLD -> ScrubSeekTier.RESPONSIVE_DRAG
            else -> ScrubSeekTier.EXACT_PRECISION
        }
    }

    private fun minIntervalMsFor(tier: ScrubSeekTier): Long = when (tier) {
        ScrubSeekTier.EXACT_PRECISION -> 16L
        ScrubSeekTier.RESPONSIVE_DRAG -> 24L
        ScrubSeekTier.FAST_FLING -> 36L
    }

    companion object {
        private const val MIN_DELTA_MS = 8L
        private const val SHORT_CLIP_EXACT_US = 3_000_000L
        private const val RESPONSIVE_DRAG_SPEED_THRESHOLD = 1.35
        private const val FAST_FLING_SPEED_THRESHOLD = 3.8
        private const val TIER_DEESCALATE_HOLD_MS = 140L
        private const val IDLE_FLUSH_MS = 40L
        private const val EXACT_SETTLE_SKIP_MS = 16L

        internal fun fractionalToleranceFor(
            tier: ScrubSeekTier,
            sliceDurationUs: Long,
            isBackward: Boolean
        ): Double? {
            if (tier == ScrubSeekTier.EXACT_PRECISION) return null
            val durationMs = (sliceDurationUs / 1000L).coerceAtLeast(1_000L).toDouble()
            val targetWindowMs = when (tier) {
                ScrubSeekTier.EXACT_PRECISION -> return null
                ScrubSeekTier.RESPONSIVE_DRAG -> if (isBackward) 260.0 else 180.0
                ScrubSeekTier.FAST_FLING -> 520.0
            }
            val rawFraction = targetWindowMs / durationMs
            return when (tier) {
                ScrubSeekTier.RESPONSIVE_DRAG -> rawFraction.coerceIn(0.002, 0.045)
                ScrubSeekTier.FAST_FLING -> rawFraction.coerceIn(0.006, 0.085)
                ScrubSeekTier.EXACT_PRECISION -> null
            }
        }

        @OptIn(UnstableApi::class)
        fun buildScrubbingModeParameters(fractionalTolerance: Double?): ScrubbingModeParameters {
            return ScrubbingModeParameters.DEFAULT.buildUpon()
                .setDisabledTrackTypes(
                    ImmutableSet.of(
                        C.TRACK_TYPE_AUDIO,
                        C.TRACK_TYPE_METADATA,
                        C.TRACK_TYPE_TEXT
                    )
                )
                .setShouldIncreaseCodecOperatingRate(true)
                .setAllowSkippingMediaCodecFlush(true)
                .setAllowSkippingKeyFrameReset(true)
                .setFractionalSeekTolerance(fractionalTolerance, fractionalTolerance)
                .build()
        }
    }
}

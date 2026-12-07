package com.kimo.feature.camera.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

/**
 * High-frequency (100–400 Hz) zero-allocation IMU ring buffer for frame-timestamp-synchronized
 * Gyroscopic Horizon Lock across both live OpenGL Preview and recorded MediaCodec VideoCapture.
 *
 * Key engineering details:
 * 1. Queries [Sensor.TYPE_GAME_ROTATION_VECTOR] at [SensorManager.SENSOR_DELAY_FASTEST] — fused
 *    on the hardware sensor hub from gyroscope + accelerometer without magnetometer jumps.
 * 2. Projects World-Up directly from Row 3 of the 3x3 rotation matrix (`R[6]`, `R[7]`) via
 *    `atan2(upX, upY)` with a zenith/nadir gimbal-lock freeze (`hypot(upX, upY) > 0.15f`).
 * 3. Stores the last 128 samples in primitive [LongArray] + [FloatArray] ring buffers (zero GC).
 * 4. Aligns Camera2 frame timestamps (`REALTIME` vs `MONOTONIC`) and subtracts exposure-midpoint
 *    + ISP readout latency (~16ms) before performing shortest-angle linear interpolation across ±π.
 * 5. Emits a 60Hz-throttled [uiRollDegrees] [StateFlow] for draw-phase-only artificial horizon HUDs.
 */
class HorizonGyroBuffer(
    context: Context? = null,
    private val elapsedRealtimeNanosProvider: () -> Long = { SystemClock.elapsedRealtimeNanos() },
    private val monotonicNanosProvider: () -> Long = { System.nanoTime() }
) : SensorEventListener {

    private val sensorManager: SensorManager? =
        context?.getSystemService(Context.SENSOR_SERVICE) as? SensorManager

    // Prefer drift-resistant hardware-fused Game Rotation Vector (no magnetometer interference)
    private val gameRotationSensor: Sensor? =
        sensorManager?.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
    private val rotationVectorSensor: Sensor? =
        sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val accelerometerSensor: Sensor? =
        sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private val ringLock = Any()
    private val timestamps = LongArray(CAPACITY)
    private val rollsRad = FloatArray(CAPACITY)
    private var head = 0
    private var count = 0

    // Pre-allocated rotation matrix scratchpad (zero allocation in onSensorChanged)
    private val rotMatrix = FloatArray(9)

    @Volatile
    private var lastValidRollRad: Float = 0f

    @Volatile
    private var hasReceivedSample: Boolean = false

    @Volatile
    private var isStarted: Boolean = false

    /**
     * True when CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE == REALTIME (elapsedRealtimeNanos),
     * matching Android SensorEvent.timestamp directly. When false (UNKNOWN / MONOTONIC), frame
     * timestamps are aligned into the sensor boottime clock domain automatically.
     */
    @Volatile
    var cameraUsesRealtimeClock: Boolean = true
        private set

    /**
     * Exposure midpoint + ISP readout latency offset subtracted from camera frame timestamps so
     * sampled IMU roll aligns accurately with the physical exposure window (eliminates wobble).
     */
    @Volatile
    var exposureLatencyOffsetNs: Long = DEFAULT_EXPOSURE_LATENCY_NS

    private val _uiRollDegrees = MutableStateFlow(0f)
    val uiRollDegrees: StateFlow<Float> = _uiRollDegrees.asStateFlow()

    private var lastUiEmitNs: Long = 0L

    fun setCameraUsesRealtimeClock(usesRealtime: Boolean) {
        cameraUsesRealtimeClock = usesRealtime
    }

    fun hasSamples(): Boolean = hasReceivedSample

    fun latestRollRadians(): Float = lastValidRollRad

    fun start() {
        val manager = sensorManager ?: return
        if (isStarted) return
        val sensor = gameRotationSensor ?: rotationVectorSensor ?: accelerometerSensor ?: return
        val registered = runCatching {
            manager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_FASTEST)
        }.getOrDefault(false)
        isStarted = registered
    }

    fun stop() {
        if (!isStarted) return
        isStarted = false
        runCatching { sensorManager?.unregisterListener(this) }
    }

    fun clear() {
        synchronized(ringLock) {
            head = 0
            count = 0
        }
        lastValidRollRad = 0f
        hasReceivedSample = false
        lastUiEmitNs = 0L
        _uiRollDegrees.value = 0f
    }

    /**
     * Records a timestamped roll sample (radians) into the zero-allocation ring buffer.
     * Exposed internally for deterministic JVM unit tests and sensor fusion feeds.
     */
    fun recordSample(timestampNs: Long, rollRad: Float) {
        val wrapped = wrapAngleRad(rollRad)
        lastValidRollRad = wrapped
        hasReceivedSample = true
        synchronized(ringLock) {
            timestamps[head] = timestampNs
            rollsRad[head] = wrapped
            head = (head + 1) and CAPACITY_MASK
            if (count < CAPACITY) count++
        }
        if (timestampNs - lastUiEmitNs >= UI_EMIT_INTERVAL_NS || lastUiEmitNs == 0L) {
            lastUiEmitNs = timestampNs
            _uiRollDegrees.value = Math.toDegrees(wrapped.toDouble()).toFloat()
        }
    }

    override fun onSensorChanged(event: SensorEvent) {
        val rollRad = when (event.sensor.type) {
            Sensor.TYPE_GAME_ROTATION_VECTOR,
            Sensor.TYPE_ROTATION_VECTOR -> {
                SensorManager.getRotationMatrixFromVector(rotMatrix, event.values)
                // Row 3 of R is World-Up (gravity opposite) in device coordinates: (R[6], R[7], R[8]).
                // Projecting onto the device XY plane avoids Euler pitch singularities cleanly.
                extractRollFromWorldUp(
                    upX = rotMatrix[6],
                    upY = rotMatrix[7],
                    previousRollRad = lastValidRollRad
                )
            }
            Sensor.TYPE_ACCELEROMETER -> {
                val ax = event.values.getOrElse(0) { 0f }
                val ay = event.values.getOrElse(1) { 9.81f }
                val norm = hypot(ax.toDouble(), ay.toDouble()).toFloat()
                if (norm > 1.47f) {
                    atan2(ax.toDouble(), ay.toDouble()).toFloat()
                } else {
                    lastValidRollRad
                }
            }
            else -> return
        }
        recordSample(event.timestamp, rollRad)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    /**
     * Returns the interpolated roll angle (radians) at the exact exposure midpoint of a camera
     * frame stamped at [frameTimestampNs]. Safe to call from the dedicated OpenGL ES thread at 60/120fps.
     */
    fun sampleRollAt(frameTimestampNs: Long): Float {
        if (!hasReceivedSample) return 0f

        val alignedFrameNs = if (cameraUsesRealtimeClock || frameTimestampNs <= 0L) {
            frameTimestampNs
        } else {
            val clockDelta = elapsedRealtimeNanosProvider() - monotonicNanosProvider()
            frameTimestampNs + clockDelta
        }
        val targetNs = alignedFrameNs - exposureLatencyOffsetNs

        synchronized(ringLock) {
            if (count == 0) return lastValidRollRad
            val newestIdx = (head - 1) and CAPACITY_MASK
            if (count == 1 || frameTimestampNs <= 0L) return rollsRad[newestIdx]

            val oldestIdx = (head - count) and CAPACITY_MASK
            val newestTs = timestamps[newestIdx]
            val oldestTs = timestamps[oldestIdx]

            if (targetNs >= newestTs) return rollsRad[newestIdx]
            if (targetNs <= oldestTs) return rollsRad[oldestIdx]

            // Reverse scan from newest sample — camera frames lag live IMU by ~16-33ms,
            // so this typically hits the bracketing pair in 2 to 6 iterations with zero allocation.
            var currIdx = newestIdx
            var remaining = count - 1
            while (remaining > 0) {
                val prevIdx = (currIdx - 1) and CAPACITY_MASK
                val prevTs = timestamps[prevIdx]
                val currTs = timestamps[currIdx]
                if (targetNs in prevTs..currTs) {
                    val span = (currTs - prevTs).coerceAtLeast(1L)
                    val t = ((targetNs - prevTs).toDouble() / span.toDouble()).toFloat().coerceIn(0f, 1f)
                    return lerpAngleRad(rollsRad[prevIdx], rollsRad[currIdx], t)
                }
                currIdx = prevIdx
                remaining--
            }
            return rollsRad[newestIdx]
        }
    }

    companion object {
        private const val CAPACITY = 128 // Power of 2 for bitmask modulo
        private const val CAPACITY_MASK = CAPACITY - 1
        private const val UI_EMIT_INTERVAL_NS = 16_000_000L // ~60Hz UI HUD throttle
        const val DEFAULT_EXPOSURE_LATENCY_NS = 16_000_000L // ~16ms exposure midpoint + ISP readout
        const val ZENITH_FREEZE_THRESHOLD = 0.15f

        /**
         * Extracts roll angle (radians) from World-Up vector components `(upX, upY)` in device coordinates.
         * Freezes smoothly at [previousRollRad] when pointing straight up or straight down (`hypot <= 0.15`)
         * so zenith/nadir shots never suffer gimbal spin.
         */
        fun extractRollFromWorldUp(upX: Float, upY: Float, previousRollRad: Float): Float {
            val horizMag = hypot(upX.toDouble(), upY.toDouble()).toFloat()
            return if (horizMag > ZENITH_FREEZE_THRESHOLD) {
                wrapAngleRad(atan2(upX.toDouble(), upY.toDouble()).toFloat())
            } else {
                previousRollRad
            }
        }

        fun wrapAngleRad(angleRad: Float): Float {
            val twoPi = (2.0 * PI).toFloat()
            var a = angleRad % twoPi
            if (a > PI.toFloat()) a -= twoPi
            if (a < -PI.toFloat()) a += twoPi
            return a
        }

        fun shortestAngleDeltaRad(fromRad: Float, toRad: Float): Float {
            return wrapAngleRad(toRad - fromRad)
        }

        /**
         * Shortest-arc linear interpolation between two angles in radians across the ±π seam.
         */
        fun lerpAngleRad(aRad: Float, bRad: Float, t: Float): Float {
            val clampedT = t.coerceIn(0f, 1f)
            return wrapAngleRad(aRad + shortestAngleDeltaRad(aRad, bRad) * clampedT)
        }

        /**
         * Dynamic inscribed-rectangle crop factor hiding black corners at any roll angle [rollRad]
         * for a viewport with [aspectRatio] (`width / height`).
         */
        fun computeInscribedCropScale(rollRad: Float, aspectRatio: Float): Float {
            val c = abs(cos(rollRad.toDouble())).toFloat()
            val s = abs(sin(rollRad.toDouble())).toFloat()
            val safeAspect = aspectRatio.coerceIn(0.35f, 3.0f)
            val scaleX = c + s / safeAspect
            val scaleY = c + s * safeAspect
            return max(scaleX, scaleY).coerceIn(1.0f, 2.45f)
        }

        /**
         * Constant worst-case diagonal crop scale across a full 360° roll for [aspectRatio]
         * so zoom never pulses/breathes during extreme 360° action spins.
         */
        fun computeConstant360CropScale(aspectRatio: Float): Float {
            val safeAspect = aspectRatio.coerceIn(0.35f, 3.0f)
            val k = max(safeAspect, 1f / safeAspect)
            return hypot(1.0, k.toDouble()).toFloat().coerceIn(1.0f, 2.45f)
        }
    }
}

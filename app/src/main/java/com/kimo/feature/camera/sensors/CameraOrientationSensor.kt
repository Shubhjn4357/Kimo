package com.kimo.feature.camera.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.runtime.Immutable
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * Snapshot of consolidated device orientation telemetry used across Horizon Lock,
 * Horizon Level HUD, and UI icon cardinal rotation.
 */
@Immutable
data class CameraOrientationState(
    val rollDegrees: Float = 0f,
    val pitchDegrees: Float = 0f,
    val cardinalRotationDegrees: Float = 0f,
    val isLevel: Boolean = true
)

/**
 * Single timestamped roll sample recorded during video capture for frame-accurate
 * GPU Horizontal Lock baking into the recorded MP4.
 */
@Immutable
data class HorizonRollSample(
    val timestampMs: Long,
    val rollDegrees: Float
)

/**
 * Thread-safe horizon roll telemetry track recorded during capture and queried by
 * [com.kimo.feature.camera.effects.HorizonLockGlEffect] during Media3 GPU baking.
 */
class HorizonRollTrack(
    initialSamples: List<HorizonRollSample> = emptyList()
) {
    private val samples = CopyOnWriteArrayList<HorizonRollSample>(initialSamples)

    fun clear() {
        samples.clear()
    }

    fun recordSample(timestampMs: Long, rollDegrees: Float) {
        val clampedMs = timestampMs.coerceAtLeast(0L)
        val clampedRoll = rollDegrees.coerceIn(-45f, 45f)
        val last = samples.lastOrNull()
        if (last != null && clampedMs <= last.timestampMs) {
            samples[samples.lastIndex] = HorizonRollSample(clampedMs, clampedRoll)
        } else {
            samples.add(HorizonRollSample(clampedMs, clampedRoll))
        }
    }

    fun snapshot(): HorizonRollTrack = HorizonRollTrack(samples.toList())

    fun sampleCount(): Int = samples.size

    fun maxAbsRollDegrees(): Float = samples.maxOfOrNull { abs(it.rollDegrees) } ?: 0f

    fun hasMeaningfulTilt(): Boolean = samples.isNotEmpty() && maxAbsRollDegrees() >= 0.35f

    /**
     * Linearly interpolates smoothed roll angle (degrees) at [presentationTimeUs].
     */
    fun rollAtTimeUs(presentationTimeUs: Long): Float {
        val list = samples
        if (list.isEmpty()) return 0f
        if (list.size == 1) return list[0].rollDegrees

        val timeMs = (presentationTimeUs / 1000L).coerceAtLeast(0L)
        if (timeMs <= list.first().timestampMs) return list.first().rollDegrees
        if (timeMs >= list.last().timestampMs) return list.last().rollDegrees

        // Binary search for bracketing samples
        var low = 0
        var high = list.lastIndex
        while (low + 1 < high) {
            val mid = (low + high) ushr 1
            if (list[mid].timestampMs <= timeMs) {
                low = mid
            } else {
                high = mid
            }
        }
        val a = list[low]
        val b = list[high]
        val span = (b.timestampMs - a.timestampMs).coerceAtLeast(1L)
        val t = ((timeMs - a.timestampMs).toFloat() / span.toFloat()).coerceIn(0f, 1f)
        return a.rollDegrees + (b.rollDegrees - a.rollDegrees) * t
    }

    companion object {
        /**
         * Computes the minimum zoom scale needed to keep a rotated rectangle of [aspectRatio] (width / height)
         * completely inscribed inside the original frame so zero black corners appear.
         */
        fun computeAdaptiveCropScale(rollDegrees: Float, aspectRatio: Float = 9f / 16f): Float {
            val absRad = abs(rollDegrees.coerceIn(-45f, 45f)) * (PI / 180.0)
            val c = cos(absRad).toFloat()
            val s = sin(absRad).toFloat()
            val safeAspect = aspectRatio.coerceIn(0.35f, 3.0f)
            val scaleX = c + s / safeAspect
            val scaleY = c + s * safeAspect
            return max(scaleX, scaleY).coerceIn(1.0f, 1.85f)
        }
    }
}

/**
 * Single consolidated hardware orientation sensor for the entire Camera Studio (fixes CAM-06).
 * Prefers [Sensor.TYPE_ROTATION_VECTOR] (gyro + accel sensor fusion) for jitter-free horizon tracking,
 * falling back seamlessly to [Sensor.TYPE_ACCELEROMETER] on devices without a gyroscope.
 */
class CameraOrientationSensor(
    context: Context
) {
    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val rotationVectorSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val accelerometerSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private var activeListener: SensorEventListener? = null
    private var filteredRoll = 0f
    private var filteredPitch = 0f
    private var lastCardinal = 0f

    @Volatile
    var latestState: CameraOrientationState = CameraOrientationState()
        private set

    fun start(onChanged: (CameraOrientationState) -> Unit) {
        stop()
        val manager = sensorManager ?: return
        val sensor = rotationVectorSensor ?: accelerometerSensor ?: return
        val usingRotationVector = sensor.type == Sensor.TYPE_ROTATION_VECTOR
        val rotMatrix = FloatArray(9)
        val orientationAngles = FloatArray(3)

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val rawRoll: Float
                val rawPitch: Float
                val cardinalCandidate: Float

                if (usingRotationVector && event.sensor.type == Sensor.TYPE_ROTATION_VECTOR) {
                    SensorManager.getRotationMatrixFromVector(rotMatrix, event.values)
                    SensorManager.getOrientation(rotMatrix, orientationAngles)
                    // Gravity projection on device X/Y axes from rotation matrix row 2
                    val gx = rotMatrix[6]
                    val gy = rotMatrix[7]
                    val gz = rotMatrix[8]
                    rawRoll = Math.toDegrees(atan2(gx.toDouble(), gy.toDouble())).toFloat()
                    rawPitch = Math.toDegrees(atan2(gz.toDouble(), kotlin.math.hypot(gx.toDouble(), gy.toDouble()))).toFloat()
                    cardinalCandidate = quantizeCardinal(gx * 9.81f, gy * 9.81f, lastCardinal)
                } else {
                    val ax = event.values.getOrElse(0) { 0f }
                    val ay = event.values.getOrElse(1) { 9.81f }
                    val az = event.values.getOrElse(2) { 0f }
                    rawRoll = Math.toDegrees(atan2(ax.toDouble(), ay.toDouble())).toFloat()
                    rawPitch = Math.toDegrees(atan2(az.toDouble(), kotlin.math.hypot(ax.toDouble(), ay.toDouble()))).toFloat()
                    cardinalCandidate = quantizeCardinal(ax, ay, lastCardinal)
                }

                val clampedRoll = rawRoll.coerceIn(-45f, 45f)
                val alpha = if (usingRotationVector) 0.28f else 0.18f
                filteredRoll += (clampedRoll - filteredRoll) * alpha
                filteredPitch += (rawPitch.coerceIn(-90f, 90f) - filteredPitch) * alpha
                lastCardinal = cardinalCandidate

                val next = CameraOrientationState(
                    rollDegrees = filteredRoll,
                    pitchDegrees = filteredPitch,
                    cardinalRotationDegrees = lastCardinal,
                    isLevel = abs(filteredRoll) <= 1.6f
                )
                latestState = next
                onChanged(next)
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        activeListener = listener
        manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
    }

    fun stop() {
        val listener = activeListener ?: return
        sensorManager?.unregisterListener(listener)
        activeListener = null
    }

    companion object {
        internal fun quantizeCardinal(ax: Float, ay: Float, previous: Float): Float = when {
            ax > 6.8f -> 90f
            ax < -6.8f -> -90f
            ay < -6.8f -> 180f
            ay > 6.8f -> 0f
            else -> previous
        }
    }
}

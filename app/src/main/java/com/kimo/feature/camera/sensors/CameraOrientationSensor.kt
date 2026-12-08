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
    val unwrappedRollDegrees: Float = 0f,
    val pitchDegrees: Float = 0f,
    val cardinalRotationDegrees: Float = 0f,
    val cardinalTiltDegrees: Float = 0f,
    val shakeOffsetX: Float = 0f,
    val shakeOffsetY: Float = 0f,
    val rollingShutterSkew: Float = 0f,
    val isLevel: Boolean = true
)

/**
 * Single timestamped roll sample recorded during video capture for frame-accurate
 * GPU Horizontal Lock baking into the recorded MP4.
 */
@Immutable
data class HorizonRollSample(
    val timestampMs: Long,
    val rollDegrees: Float,
    val shakeOffsetX: Float = 0f,
    val shakeOffsetY: Float = 0f
)

@Immutable
data class HorizonMotionSample(
    val rollDegrees: Float = 0f,
    val shakeOffsetX: Float = 0f,
    val shakeOffsetY: Float = 0f
)

/**
 * Thread-safe horizon roll + micro-shake telemetry track recorded during capture and queried by
 * [com.kimo.feature.camera.effects.HorizonLockGlEffect] during Media3 GPU baking.
 */
class HorizonRollTrack(
    initialSamples: List<HorizonRollSample> = emptyList(),
    private val maxAbsRollDegreesLimit: Float = 45f
) {
    private val samples = CopyOnWriteArrayList<HorizonRollSample>(initialSamples)

    fun clear() {
        samples.clear()
    }

    fun recordSample(
        timestampMs: Long,
        rollDegrees: Float,
        shakeOffsetX: Float = 0f,
        shakeOffsetY: Float = 0f
    ) {
        val clampedMs = timestampMs.coerceAtLeast(0L)
        val limit = maxAbsRollDegreesLimit.coerceIn(1f, 180f)
        val normalizedRoll = normalizeAngleDegrees(rollDegrees).coerceIn(-limit, limit)
        val clampedShakeX = shakeOffsetX.coerceIn(-0.08f, 0.08f)
        val clampedShakeY = shakeOffsetY.coerceIn(-0.08f, 0.08f)
        val sample = HorizonRollSample(clampedMs, normalizedRoll, clampedShakeX, clampedShakeY)
        val last = samples.lastOrNull()
        if (last != null && clampedMs <= last.timestampMs) {
            samples[samples.lastIndex] = sample
        } else {
            samples.add(sample)
        }
    }

    fun snapshot(): HorizonRollTrack = HorizonRollTrack(samples.toList(), maxAbsRollDegreesLimit)

    fun sampleCount(): Int = samples.size

    fun maxAbsRollDegrees(): Float = samples.maxOfOrNull { abs(it.rollDegrees) } ?: 0f

    fun maxAbsShake(): Float = samples.maxOfOrNull { max(abs(it.shakeOffsetX), abs(it.shakeOffsetY)) } ?: 0f

    fun hasMeaningfulTilt(): Boolean = samples.isNotEmpty() && maxAbsRollDegrees() >= 0.25f

    fun hasMeaningfulMotion(): Boolean = samples.isNotEmpty() && (maxAbsRollDegrees() >= 0.25f || maxAbsShake() >= 0.002f)

    /**
     * Shortest-arc linearly interpolates smoothed roll angle (degrees) and micro-shake offsets at [presentationTimeUs].
     */
    fun sampleAtTimeUs(presentationTimeUs: Long): HorizonMotionSample {
        val list = samples
        if (list.isEmpty()) return HorizonMotionSample()
        if (list.size == 1) {
            val s = list[0]
            return HorizonMotionSample(s.rollDegrees, s.shakeOffsetX, s.shakeOffsetY)
        }

        val timeMs = (presentationTimeUs / 1000L).coerceAtLeast(0L)
        if (timeMs <= list.first().timestampMs) {
            val s = list.first()
            return HorizonMotionSample(s.rollDegrees, s.shakeOffsetX, s.shakeOffsetY)
        }
        if (timeMs >= list.last().timestampMs) {
            val s = list.last()
            return HorizonMotionSample(s.rollDegrees, s.shakeOffsetX, s.shakeOffsetY)
        }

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
        val delta = shortestAngleDeltaDegrees(a.rollDegrees, b.rollDegrees)
        return HorizonMotionSample(
            rollDegrees = normalizeAngleDegrees(a.rollDegrees + delta * t),
            shakeOffsetX = a.shakeOffsetX + (b.shakeOffsetX - a.shakeOffsetX) * t,
            shakeOffsetY = a.shakeOffsetY + (b.shakeOffsetY - a.shakeOffsetY) * t
        )
    }

    /**
     * Shortest-arc linearly interpolates smoothed roll angle (degrees) at [presentationTimeUs].
     */
    fun rollAtTimeUs(presentationTimeUs: Long): Float = sampleAtTimeUs(presentationTimeUs).rollDegrees

    companion object {
        fun normalizeAngleDegrees(angle: Float): Float {
            var a = angle % 360f
            if (a > 180f) a -= 360f
            if (a < -180f) a += 360f
            return a
        }

        fun shortestAngleDeltaDegrees(fromDeg: Float, toDeg: Float): Float {
            return normalizeAngleDegrees(toDeg - fromDeg)
        }

        /**
         * Computes the minimum zoom scale needed to keep a rotated rectangle of [aspectRatio] (width / height)
         * completely inscribed inside the original frame across full -180..180° roll so zero black corners appear.
         */
        fun computeAdaptiveCropScale(rollDegrees: Float, aspectRatio: Float = 9f / 16f): Float {
            val rad = rollDegrees * (PI / 180.0)
            val c = abs(cos(rad)).toFloat()
            val s = abs(sin(rad)).toFloat()
            val safeAspect = aspectRatio.coerceIn(0.35f, 3.0f)
            val scaleX = c + s / safeAspect
            val scaleY = c + s * safeAspect
            return max(scaleX, scaleY).coerceIn(1.0f, 2.45f)
        }
    }
}

/**
 * Consolidated hardware + software Horizon Lock orientation engine (Samsung S26-style full 360° horizon lock
 * + gyro micro-shake stabilization).
 * Priority order:
 * 1. [Sensor.TYPE_GAME_ROTATION_VECTOR] (drift-free high-rate hardware gyro + accel fusion)
 * 2. [Sensor.TYPE_ROTATION_VECTOR] (hardware 9-DOF fusion)
 * 3. Software complementary filter fusing [Sensor.TYPE_GYROSCOPE] + [Sensor.TYPE_ACCELEROMETER]
 * 4. [Sensor.TYPE_ACCELEROMETER] low-pass fallback on budget devices without a gyroscope
 */
class CameraOrientationSensor(
    context: Context
) {
    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val gameRotationVectorSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
    private val rotationVectorSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val gyroscopeSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
    private val accelerometerSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    enum class PrecisionMode {
        /** Low-power UI cardinal orientation (~15Hz accelerometer, gyroscope OFF). */
        COARSE_UI_ONLY,
        /** Full 200Hz/FASTEST hardware fusion + gyroscope micro-shake damping for Horizon Lock / Level HUD. */
        HIGH_PRECISION_GYRO
    }

    private var activeListener: SensorEventListener? = null
    private var activePrecisionMode: PrecisionMode? = null
    private var filteredRoll = 0f
    private var unwrappedRoll = 0f
    private var filteredPitch = 0f
    private var lastCardinal = 0f
    private var initializedRoll = false
    private var shakeOffsetX = 0f
    private var shakeOffsetY = 0f
    private var rollingShutterSkew = 0f

    @Volatile
    var latestState: CameraOrientationState = CameraOrientationState()
        private set

    fun currentPrecisionMode(): PrecisionMode? = activePrecisionMode

    fun start(
        precisionMode: PrecisionMode = PrecisionMode.HIGH_PRECISION_GYRO,
        onChanged: (CameraOrientationState) -> Unit
    ) {
        stop()
        val manager = sensorManager ?: return
        val allowGyroAndFastest = precisionMode == PrecisionMode.HIGH_PRECISION_GYRO
        val primaryFusion = if (allowGyroAndFastest) (gameRotationVectorSensor ?: rotationVectorSensor) else null
        val useSoftwareComplementary = allowGyroAndFastest &&
            primaryFusion == null &&
            gyroscopeSensor != null &&
            accelerometerSensor != null
        val fallbackAccelOnly = primaryFusion == null && !useSoftwareComplementary

        if (primaryFusion == null && accelerometerSensor == null) return
        activePrecisionMode = precisionMode

        val rotMatrix = FloatArray(9)
        var lastGyroTimestampNs = 0L
        var softwareRoll = 0f
        var softwarePitch = 0f
        var softwareSeeded = false

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                var rawRoll: Float? = null
                var rawPitch: Float? = null
                var cardinalCandidate = lastCardinal

                when (event.sensor.type) {
                    Sensor.TYPE_GAME_ROTATION_VECTOR,
                    Sensor.TYPE_ROTATION_VECTOR -> {
                        SensorManager.getRotationMatrixFromVector(rotMatrix, event.values)
                        // Gravity vector in device coordinates from rotation matrix row 2
                        val gx = rotMatrix[6]
                        val gy = rotMatrix[7]
                        val gz = rotMatrix[8]
                        val xyMag = kotlin.math.hypot(gx.toDouble(), gy.toDouble()).toFloat()
                        // Preserve roll smoothly when phone is tilted nearly flat (gimbal lock guard)
                        rawRoll = if (xyMag > 0.14f) {
                            Math.toDegrees(atan2(gx.toDouble(), gy.toDouble())).toFloat()
                        } else {
                            filteredRoll
                        }
                        rawPitch = Math.toDegrees(atan2(gz.toDouble(), xyMag.toDouble())).toFloat()
                        cardinalCandidate = quantizeCardinal(gx * 9.81f, gy * 9.81f, lastCardinal)
                    }

                    Sensor.TYPE_GYROSCOPE -> {
                        val dtSec = if (lastGyroTimestampNs != 0L) {
                            ((event.timestamp - lastGyroTimestampNs) * 1e-9f).coerceIn(0f, 0.08f)
                        } else 0f
                        lastGyroTimestampNs = event.timestamp

                        // High-pass damped micro-shake counter-offset + rolling-shutter scanline skew estimate (Samsung VDIS / Gyroflow style)
                        if (dtSec > 0f) {
                            val omegaX = event.values.getOrElse(0) { 0f } // pitch tremor -> vertical shake
                            val omegaY = event.values.getOrElse(1) { 0f } // yaw pan -> horizontal shake + rolling shutter slant
                            shakeOffsetX = ((shakeOffsetX - omegaY * dtSec * 0.44f) * 0.85f).coerceIn(-0.042f, 0.042f)
                            shakeOffsetY = ((shakeOffsetY + omegaX * dtSec * 0.44f) * 0.85f).coerceIn(-0.042f, 0.042f)
                            // Typical mobile CMOS readout time ~14ms: skew proportional to horizontal yaw velocity
                            val rawSkew = (-omegaY * 0.014f).coerceIn(-0.045f, 0.045f)
                            rollingShutterSkew = rollingShutterSkew * 0.72f + rawSkew * 0.28f
                        }

                        if (useSoftwareComplementary && dtSec > 0f && softwareSeeded) {
                            val omegaZDeg = Math.toDegrees(event.values.getOrElse(2) { 0f }.toDouble()).toFloat()
                            softwareRoll = HorizonRollTrack.normalizeAngleDegrees(softwareRoll - omegaZDeg * dtSec)
                            rawRoll = softwareRoll
                            rawPitch = softwarePitch
                        }
                    }

                    Sensor.TYPE_ACCELEROMETER -> {
                        val ax = event.values.getOrElse(0) { 0f }
                        val ay = event.values.getOrElse(1) { 9.81f }
                        val az = event.values.getOrElse(2) { 0f }
                        val xyMag = kotlin.math.hypot(ax.toDouble(), ay.toDouble()).toFloat()
                        val accelRoll = if (xyMag > 1.4f) {
                            Math.toDegrees(atan2(ax.toDouble(), ay.toDouble())).toFloat()
                        } else {
                            filteredRoll
                        }
                        val accelPitch = Math.toDegrees(atan2(az.toDouble(), xyMag.toDouble())).toFloat()
                        cardinalCandidate = quantizeCardinal(ax, ay, lastCardinal)

                        if (useSoftwareComplementary) {
                            if (!softwareSeeded) {
                                softwareRoll = accelRoll
                                softwarePitch = accelPitch
                                softwareSeeded = true
                            } else {
                                // Complementary fusion: 94% gyro integration + 6% gravity reference removes drift
                                val driftDelta = HorizonRollTrack.shortestAngleDeltaDegrees(softwareRoll, accelRoll)
                                softwareRoll = HorizonRollTrack.normalizeAngleDegrees(softwareRoll + driftDelta * 0.06f)
                                softwarePitch += (accelPitch - softwarePitch) * 0.12f
                            }
                            rawRoll = softwareRoll
                            rawPitch = softwarePitch
                        } else if (fallbackAccelOnly) {
                            rawRoll = accelRoll
                            rawPitch = accelPitch
                        }
                    }
                }

                val targetRoll = rawRoll ?: return
                val targetPitch = (rawPitch ?: filteredPitch).coerceIn(-90f, 90f)

                if (!initializedRoll) {
                    filteredRoll = HorizonRollTrack.normalizeAngleDegrees(targetRoll)
                    unwrappedRoll = filteredRoll
                    filteredPitch = targetPitch
                    initializedRoll = true
                } else {
                    val delta = HorizonRollTrack.shortestAngleDeltaDegrees(filteredRoll, targetRoll)
                    // Adaptive responsiveness: near-instant tracking during active rotation, rock-solid jitter damping when steady
                    val alpha = when {
                        primaryFusion != null && abs(delta) > 4.5f -> 0.56f
                        primaryFusion != null -> 0.30f
                        useSoftwareComplementary -> 0.36f
                        else -> 0.22f
                    }
                    val appliedDelta = delta * alpha
                    filteredRoll = HorizonRollTrack.normalizeAngleDegrees(filteredRoll + appliedDelta)
                    unwrappedRoll += appliedDelta
                    filteredPitch += (targetPitch - filteredPitch) * 0.22f
                }

                // Gentle decay when gyro isn't firing
                if (gyroscopeSensor == null) {
                    shakeOffsetX *= 0.85f
                    shakeOffsetY *= 0.85f
                    rollingShutterSkew *= 0.82f
                }

                lastCardinal = cardinalCandidate
                val cardinalTilt = HorizonRollTrack.shortestAngleDeltaDegrees(lastCardinal, filteredRoll)
                val next = CameraOrientationState(
                    rollDegrees = filteredRoll,
                    unwrappedRollDegrees = unwrappedRoll,
                    pitchDegrees = filteredPitch,
                    cardinalRotationDegrees = lastCardinal,
                    cardinalTiltDegrees = cardinalTilt,
                    shakeOffsetX = shakeOffsetX,
                    shakeOffsetY = shakeOffsetY,
                    rollingShutterSkew = rollingShutterSkew,
                    isLevel = abs(cardinalTilt) <= 1.5f
                )
                latestState = next
                onChanged(next)
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        activeListener = listener
        when {
            primaryFusion != null -> {
                manager.registerListener(listener, primaryFusion, SensorManager.SENSOR_DELAY_FASTEST)
                gyroscopeSensor?.let { manager.registerListener(listener, it, SensorManager.SENSOR_DELAY_GAME) }
            }
            useSoftwareComplementary -> {
                manager.registerListener(listener, gyroscopeSensor, SensorManager.SENSOR_DELAY_GAME)
                manager.registerListener(listener, accelerometerSensor, SensorManager.SENSOR_DELAY_GAME)
            }
            else -> {
                val delay = if (precisionMode == PrecisionMode.HIGH_PRECISION_GYRO) {
                    SensorManager.SENSOR_DELAY_GAME
                } else {
                    SensorManager.SENSOR_DELAY_UI
                }
                accelerometerSensor?.let { manager.registerListener(listener, it, delay) }
            }
        }
    }

    fun stop() {
        val listener = activeListener ?: return
        sensorManager?.unregisterListener(listener)
        activeListener = null
        activePrecisionMode = null
        initializedRoll = false
        shakeOffsetX = 0f
        shakeOffsetY = 0f
        rollingShutterSkew = 0f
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

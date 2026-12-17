package com.kimo.feature.camera.data.audio

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.os.Process
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sqrt

data class AudioMeterReading(
    val levelDb: Float = -60f,
    val peakHoldDb: Float = -60f,
    val isClipping: Boolean = false
)

/**
 * Low-latency real hardware microphone dB monitor with optional hardware Voice Isolation
 * ([NoiseSuppressor]). Runs only while previewing in Video/Pro mode and yields cleanly
 * during active CameraX [VideoCapture] recording (where RecordingStats.audioStats feeds live dB).
 */
class LiveAudioLevelMonitor(private val context: Context) {
    private val running = AtomicBoolean(false)
    private var workerThread: Thread? = null
    private var activeVoiceIsolation: Boolean = false

    private val _reading = MutableStateFlow(AudioMeterReading())
    val reading: StateFlow<AudioMeterReading> = _reading.asStateFlow()

    @Volatile
    private var peakHoldDb: Float = -60f

    @Volatile
    private var lastPeakUpdateMs: Long = 0L

    fun hasRecordPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    @SuppressLint("MissingPermission")
    @Synchronized
    fun start(voiceIsolationEnabled: Boolean) {
        if (!hasRecordPermission()) {
            resetReadings()
            return
        }
        if (running.get() && activeVoiceIsolation == voiceIsolationEnabled) return
        if (running.get()) {
            stopInternal()
        }
        activeVoiceIsolation = voiceIsolationEnabled
        running.set(true)
        val thread = Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
            runAudioLoop(voiceIsolationEnabled)
        }, "KimoAudioMeter").apply {
            isDaemon = true
            start()
        }
        workerThread = thread
    }

    @Synchronized
    fun stop() {
        stopInternal()
        resetReadings()
    }

    private fun stopInternal() {
        running.set(false)
        runCatching { workerThread?.join(180L) }
        workerThread = null
    }

    fun resetReadings() {
        peakHoldDb = -60f
        _reading.value = AudioMeterReading()
    }

    /**
     * Feeds real-time microphone amplitude from CameraX [RecordingStats.audioStats.audioAmplitude]
     * while video recording is active (so the live meter continues smoothly with zero mic conflict).
     */
    fun updateFromRecordingAmplitude(amplitude: Double) {
        val db = amplitudeToDb(amplitude)
        emitDb(db)
    }

    private fun emitDb(db: Float) {
        val clamped = db.coerceIn(-60f, 0f)
        val now = System.currentTimeMillis()
        if (clamped >= peakHoldDb || (now - lastPeakUpdateMs) > 650L) {
            peakHoldDb = if (clamped >= peakHoldDb) clamped else (peakHoldDb - 1.8f).coerceAtLeast(clamped)
            lastPeakUpdateMs = now
        }
        _reading.value = AudioMeterReading(
            levelDb = clamped,
            peakHoldDb = peakHoldDb.coerceIn(-60f, 0f),
            isClipping = clamped >= -1.5f
        )
    }

    @SuppressLint("MissingPermission")
    private fun runAudioLoop(voiceIsolation: Boolean) {
        val sampleRate = 16000
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuf <= 0) {
            running.set(false)
            return
        }
        val bufSize = max(minBuf, 2048)
        val source = if (voiceIsolation) {
            MediaRecorder.AudioSource.VOICE_COMMUNICATION
        } else {
            MediaRecorder.AudioSource.MIC
        }
        var recorder: AudioRecord? = null
        var suppressor: NoiseSuppressor? = null
        var echoCanceler: AcousticEchoCanceler? = null
        try {
            recorder = AudioRecord(
                source,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufSize
            )
            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                return
            }
            if (voiceIsolation && NoiseSuppressor.isAvailable()) {
                suppressor = runCatching {
                    NoiseSuppressor.create(recorder.audioSessionId)?.apply { enabled = true }
                }.getOrNull()
            }
            if (voiceIsolation && AcousticEchoCanceler.isAvailable()) {
                echoCanceler = runCatching {
                    AcousticEchoCanceler.create(recorder.audioSessionId)?.apply { enabled = true }
                }.getOrNull()
            }
            recorder.startRecording()
            val pcm = ShortArray(1024)
            while (running.get()) {
                val read = recorder.read(pcm, 0, pcm.size)
                if (read > 0) {
                    val rawDb = pcmToDb(pcm, read)
                    val db = if (voiceIsolation && rawDb < -40f) {
                        (rawDb - (-40f - rawDb) * 0.65f).coerceAtLeast(-60f)
                    } else {
                        rawDb
                    }
                    emitDb(db)
                } else {
                    Thread.sleep(30L)
                }
            }
        } catch (_: Throwable) {
            // Device mic unavailable or busy — fail silently
        } finally {
            runCatching { echoCanceler?.release() }
            runCatching { suppressor?.release() }
            runCatching {
                if (recorder?.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    recorder.stop()
                }
            }
            runCatching { recorder?.release() }
        }
    }

    companion object {
        /**
         * Pure RMS + peak-weighted PCM-16 to dBFS conversion (`-60f..0f`).
         */
        fun pcmToDb(samples: ShortArray, count: Int = samples.size): Float {
            val n = count.coerceAtMost(samples.size)
            if (n <= 0) return -60f
            var sumSq = 0.0
            var peak = 0
            for (i in 0 until n) {
                val s = samples[i].toInt()
                sumSq += s.toDouble() * s.toDouble()
                val a = abs(s)
                if (a > peak) peak = a
            }
            if (peak == 0) return -60f
            val rmsNorm = sqrt(sumSq / n) / 32767.0
            val peakNorm = peak / 32767.0
            val blended = (rmsNorm * 0.72 + peakNorm * 0.28).coerceAtLeast(1e-6)
            return (20.0 * log10(blended)).toFloat().coerceIn(-60f, 0f)
        }

        /**
         * Converts CameraX `AudioStats.audioAmplitude` (0.0..1.0 normalized amplitude or dB fallback) to dBFS (`-60f..0f`).
         */
        fun amplitudeToDb(amplitude: Double): Float {
            if (!amplitude.isFinite() || amplitude <= 0.0001) return -60f
            val norm = amplitude.coerceIn(0.0001, 1.0)
            return (20.0 * log10(norm)).toFloat().coerceIn(-60f, 0f)
        }
    }
}

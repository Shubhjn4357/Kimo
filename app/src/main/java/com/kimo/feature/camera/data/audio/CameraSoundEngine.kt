package com.kimo.feature.camera.data.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaActionSound
import android.os.Build
import android.os.SystemClock
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

data class CameraSoundConfig(
    val masterEnabled: Boolean = true,
    val zoomTickEnabled: Boolean = true,
    val shutterEnabled: Boolean = true,
    val recordEnabled: Boolean = true,
    val countdownEnabled: Boolean = true
)

/**
 * Low-latency tactile camera sound engine generating authentic mechanical zoom detents ("tick-tick"),
 * photo shutter release ("chichak"), video record start/stop clicks, and studio timer chimes.
 * Every sound category is individually toggleable from App Settings.
 */
class CameraSoundEngine {

    private val executor = Executors.newSingleThreadExecutor()
    private val mediaActionSound: MediaActionSound? = runCatching {
        MediaActionSound().apply {
            load(MediaActionSound.SHUTTER_CLICK)
            load(MediaActionSound.START_VIDEO_RECORDING)
            load(MediaActionSound.STOP_VIDEO_RECORDING)
            load(MediaActionSound.FOCUS_COMPLETE)
        }
    }.getOrNull()

    private val zoomTickPcm = synthesizeZoomTickPcm()
    private val shutterClickPcm = synthesizeShutterChichakPcm()
    private val recordStartPcm = synthesizeRecordTonePcm(ascending = true)
    private val recordStopPcm = synthesizeRecordTonePcm(ascending = false)
    private val countdownTickPcm = synthesizeBellChimePcm(freqHz = 980.0, durationMs = 75)
    private val countdownFinalPcm = synthesizeBellChimePcm(freqHz = 1480.0, durationMs = 150)

    @Volatile
    private var config = CameraSoundConfig()

    @Volatile
    private var lastZoomTickMs = 0L

    fun updateConfig(newConfig: CameraSoundConfig) {
        config = newConfig
    }

    fun playZoomTick() {
        val c = config
        if (!c.masterEnabled || !c.zoomTickEnabled) return
        val now = SystemClock.uptimeMillis()
        if (now - lastZoomTickMs < 42L) return
        lastZoomTickMs = now
        playPcmAsync(zoomTickPcm, volume = 0.42f)
    }

    fun playShutterClick() {
        val c = config
        if (!c.masterEnabled || !c.shutterEnabled) return
        executor.execute {
            runCatching { mediaActionSound?.play(MediaActionSound.SHUTTER_CLICK) }
            playPcmSync(shutterClickPcm, volume = 0.85f)
        }
    }

    fun playRecordStart() {
        val c = config
        if (!c.masterEnabled || !c.recordEnabled) return
        executor.execute {
            runCatching { mediaActionSound?.play(MediaActionSound.START_VIDEO_RECORDING) }
            playPcmSync(recordStartPcm, volume = 0.72f)
        }
    }

    fun playRecordStop() {
        val c = config
        if (!c.masterEnabled || !c.recordEnabled) return
        executor.execute {
            runCatching { mediaActionSound?.play(MediaActionSound.STOP_VIDEO_RECORDING) }
            playPcmSync(recordStopPcm, volume = 0.72f)
        }
    }

    fun playFocusLock() {
        val c = config
        if (!c.masterEnabled || !c.zoomTickEnabled) return
        playPcmAsync(zoomTickPcm, volume = 0.30f)
    }

    fun playCountdownBeep(isFinal: Boolean) {
        val c = config
        if (!c.masterEnabled || !c.countdownEnabled) return
        playPcmAsync(if (isFinal) countdownFinalPcm else countdownTickPcm, volume = 0.62f)
    }

    private fun playPcmAsync(pcm: ShortArray, volume: Float) {
        executor.execute {
            playPcmSync(pcm, volume)
        }
    }

    private fun playPcmSync(pcm: ShortArray, volume: Float) {
        runCatching {
            val byteSize = pcm.size * 2
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val format = AudioFormat.Builder()
                .setSampleRate(SAMPLE_RATE)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build()
            val track = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                AudioTrack.Builder()
                    .setAudioAttributes(attrs)
                    .setAudioFormat(format)
                    .setBufferSizeInBytes(byteSize)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
            } else {
                @Suppress("DEPRECATION")
                AudioTrack(
                    AudioManager.STREAM_SYSTEM,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    byteSize,
                    AudioTrack.MODE_STATIC
                )
            }
            track.setVolume(volume.coerceIn(0f, 1f))
            track.write(pcm, 0, pcm.size)
            track.play()
            val durationMs = ((pcm.size * 1000L) / SAMPLE_RATE) + 25L
            Thread.sleep(durationMs)
            track.stop()
            track.release()
        }
    }

    fun release() {
        runCatching { mediaActionSound?.release() }
        runCatching { executor.shutdownNow() }
    }

    companion object {
        private const val SAMPLE_RATE = 44_100

        /**
         * Short mechanical zoom lens detent ("tick").
         */
        private fun synthesizeZoomTickPcm(): ShortArray {
            val len = (SAMPLE_RATE * 14) / 1000 // 14ms
            return ShortArray(len) { i ->
                val t = i.toDouble() / SAMPLE_RATE
                val env = exp(-t * 360.0)
                val carrier = sin(2.0 * PI * 2250.0 * t) * 0.65 + sin(2.0 * PI * 1120.0 * t) * 0.35
                (carrier * env * 14_000.0).toInt().coerceIn(-32767, 32767).toShort()
            }
        }

        /**
         * Crisp two-stage DSLR/cinema shutter release ("chi-chak").
         */
        private fun synthesizeShutterChichakPcm(): ShortArray {
            val len = (SAMPLE_RATE * 58) / 1000 // 58ms
            val curtainDelay = (SAMPLE_RATE * 20) / 1000
            return ShortArray(len) { i ->
                val t1 = i.toDouble() / SAMPLE_RATE
                val env1 = exp(-t1 * 240.0)
                val click1 = (sin(2.0 * PI * 2800.0 * t1) * 0.6 + sin(2.0 * PI * 920.0 * t1) * 0.4) * env1

                var click2 = 0.0
                if (i >= curtainDelay) {
                    val t2 = (i - curtainDelay).toDouble() / SAMPLE_RATE
                    val env2 = exp(-t2 * 200.0)
                    click2 = (sin(2.0 * PI * 1950.0 * t2) * 0.65 + sin(2.0 * PI * 640.0 * t2) * 0.35) * env2 * 0.9
                }
                ((click1 + click2) * 20_000.0).toInt().coerceIn(-32767, 32767).toShort()
            }
        }

        /**
         * Distinct two-pulse studio click for Video Recording Start (ascending) & Stop (descending).
         */
        private fun synthesizeRecordTonePcm(ascending: Boolean): ShortArray {
            val len = (SAMPLE_RATE * 115) / 1000
            val split = (SAMPLE_RATE * 48) / 1000
            val f1 = if (ascending) 880.0 else 1180.0
            val f2 = if (ascending) 1320.0 else 760.0
            return ShortArray(len) { i ->
                val sample = if (i < split) {
                    val t = i.toDouble() / SAMPLE_RATE
                    sin(2.0 * PI * f1 * t) * exp(-t * 48.0)
                } else {
                    val t = (i - split).toDouble() / SAMPLE_RATE
                    sin(2.0 * PI * f2 * t) * exp(-t * 36.0)
                }
                (sample * 17_500.0).toInt().coerceIn(-32767, 32767).toShort()
            }
        }

        private fun synthesizeBellChimePcm(freqHz: Double, durationMs: Int): ShortArray {
            val len = (SAMPLE_RATE * durationMs) / 1000
            return ShortArray(len) { i ->
                val t = i.toDouble() / SAMPLE_RATE
                val attack = (t / 0.006).coerceAtMost(1.0)
                val decay = exp(-t * 18.0)
                val wave = sin(2.0 * PI * freqHz * t) * attack * decay
                (wave * 17_000.0).toInt().coerceIn(-32767, 32767).toShort()
            }
        }
    }
}

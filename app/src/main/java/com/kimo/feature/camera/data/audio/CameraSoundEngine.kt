package com.kimo.feature.camera.data.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaActionSound
import android.media.ToneGenerator
import android.os.Build
import android.os.SystemClock
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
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
 * Ultra-low-latency tactile camera sound engine generating authentic mechanical zoom detents ("tick-tick"),
 * photo shutter release ("chichak"), video record start/stop clicks, and studio timer chimes.
 *
 * Uses pre-allocated MODE_STATIC AudioTrack buffers routed via USAGE_MEDIA so timer countdown chimes
 * remain clearly audible even when Android System Touch Sounds are muted, with a ToneGenerator fallback.
 */
class CameraSoundEngine {

    private val executor = Executors.newSingleThreadExecutor()
    private val released = AtomicBoolean(false)

    private val mediaActionSound: MediaActionSound? = runCatching {
        MediaActionSound().apply {
            load(MediaActionSound.SHUTTER_CLICK)
            load(MediaActionSound.START_VIDEO_RECORDING)
            load(MediaActionSound.STOP_VIDEO_RECORDING)
            load(MediaActionSound.FOCUS_COMPLETE)
        }
    }.getOrNull()

    private var toneGenerator: ToneGenerator? = null

    private val zoomTickPcm = synthesizeZoomTickPcm()
    private val shutterClickPcm = synthesizeShutterChichakPcm()
    private val recordStartPcm = synthesizeRecordTonePcm(ascending = true)
    private val recordStopPcm = synthesizeRecordTonePcm(ascending = false)
    private val countdownTickPcm = synthesizeBellChimePcm(freqHz = 1046.5, durationMs = 110)
    private val countdownFinalPcm = synthesizeBellChimePcm(freqHz = 1568.0, durationMs = 190)

    // Pre-warmed static tracks for zero-allocation instant playback
    private var zoomTickTrack: AudioTrack? = null
    private var focusLockTrack: AudioTrack? = null
    private var shutterTrack: AudioTrack? = null
    private var recordStartTrack: AudioTrack? = null
    private var recordStopTrack: AudioTrack? = null
    private var countdownTrack: AudioTrack? = null
    private var countdownFinalTrack: AudioTrack? = null

    @Volatile
    private var config = CameraSoundConfig()

    @Volatile
    private var lastZoomTickMs = 0L

    private val zoomTickPending = AtomicBoolean(false)

    init {
        executor.execute {
            if (released.get()) return@execute
            zoomTickTrack = createStaticTrack(zoomTickPcm, volume = 0.48f)
            focusLockTrack = createStaticTrack(zoomTickPcm, volume = 0.34f)
            shutterTrack = createStaticTrack(shutterClickPcm, volume = 0.88f)
            recordStartTrack = createStaticTrack(recordStartPcm, volume = 0.78f)
            recordStopTrack = createStaticTrack(recordStopPcm, volume = 0.78f)
            countdownTrack = createStaticTrack(countdownTickPcm, volume = 0.90f)
            countdownFinalTrack = createStaticTrack(countdownFinalPcm, volume = 0.96f)
            toneGenerator = runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 90) }.getOrNull()
        }
    }

    fun updateConfig(newConfig: CameraSoundConfig) {
        config = newConfig
    }

    fun playZoomTick() {
        val c = config
        if (!c.masterEnabled || !c.zoomTickEnabled || released.get()) return
        val now = SystemClock.uptimeMillis()
        if (now - lastZoomTickMs < 32L) return
        lastZoomTickMs = now
        // Coalesce burst ticks so fast zoom drags never build up a delayed queue
        if (!zoomTickPending.compareAndSet(false, true)) return
        executor.execute {
            zoomTickPending.set(false)
            if (!released.get()) {
                replayStaticTrack(zoomTickTrack)
            }
        }
    }

    fun playShutterClick() {
        val c = config
        if (!c.masterEnabled || !c.shutterEnabled || released.get()) return
        executor.execute {
            if (released.get()) return@execute
            runCatching { mediaActionSound?.play(MediaActionSound.SHUTTER_CLICK) }
            replayStaticTrack(shutterTrack)
        }
    }

    fun playRecordStart() {
        val c = config
        if (!c.masterEnabled || !c.recordEnabled || released.get()) return
        executor.execute {
            if (released.get()) return@execute
            runCatching { mediaActionSound?.play(MediaActionSound.START_VIDEO_RECORDING) }
            replayStaticTrack(recordStartTrack)
        }
    }

    fun playRecordStop() {
        val c = config
        if (!c.masterEnabled || !c.recordEnabled || released.get()) return
        executor.execute {
            if (released.get()) return@execute
            runCatching { mediaActionSound?.play(MediaActionSound.STOP_VIDEO_RECORDING) }
            replayStaticTrack(recordStopTrack)
        }
    }

    fun playFocusLock() {
        val c = config
        if (!c.masterEnabled || !c.zoomTickEnabled || released.get()) return
        executor.execute {
            if (!released.get()) {
                replayStaticTrack(focusLockTrack)
            }
        }
    }

    fun playCountdownBeep(isFinal: Boolean) {
        val c = config
        if (!c.masterEnabled || !c.countdownEnabled || released.get()) return
        executor.execute {
            if (released.get()) return@execute
            val targetTrack = if (isFinal) {
                countdownFinalTrack ?: createStaticTrack(countdownFinalPcm, volume = 0.96f).also {
                    countdownFinalTrack = it
                }
            } else {
                countdownTrack ?: createStaticTrack(countdownTickPcm, volume = 0.90f).also {
                    countdownTrack = it
                }
            }
            val played = replayStaticTrack(targetTrack)
            if (!played) {
                runCatching {
                    val tg = toneGenerator ?: ToneGenerator(AudioManager.STREAM_MUSIC, 90).also {
                        toneGenerator = it
                    }
                    tg.startTone(
                        if (isFinal) ToneGenerator.TONE_PROP_ACK else ToneGenerator.TONE_PROP_BEEP,
                        if (isFinal) 180 else 110
                    )
                }
            }
        }
    }

    private fun createStaticTrack(pcm: ShortArray, volume: Float): AudioTrack? = runCatching {
        val byteSize = pcm.size * 2
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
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
                AudioManager.STREAM_MUSIC,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                byteSize,
                AudioTrack.MODE_STATIC
            )
        }
        if (track.state != AudioTrack.STATE_INITIALIZED) {
            track.release()
            return null
        }
        track.setVolume(volume.coerceIn(0f, 1f))
        val written = track.write(pcm, 0, pcm.size)
        if (written <= 0) {
            track.release()
            return null
        }
        track
    }.getOrNull()

    private fun replayStaticTrack(track: AudioTrack?): Boolean {
        val t = track ?: return false
        return runCatching {
            if (t.state != AudioTrack.STATE_INITIALIZED) return false
            // MODE_STATIC requires PLAYSTATE_STOPPED before reloadStaticData() on Android
            if (t.playState != AudioTrack.PLAYSTATE_STOPPED) {
                t.stop()
            }
            val reloaded = t.reloadStaticData()
            t.setPlaybackHeadPosition(0)
            t.play()
            reloaded == AudioTrack.SUCCESS || t.playState == AudioTrack.PLAYSTATE_PLAYING
        }.getOrDefault(false)
    }

    fun release() {
        if (!released.compareAndSet(false, true)) return
        executor.execute {
            listOf(
                zoomTickTrack,
                focusLockTrack,
                shutterTrack,
                recordStartTrack,
                recordStopTrack,
                countdownTrack,
                countdownFinalTrack
            ).forEach { track ->
                runCatching {
                    track?.stop()
                    track?.release()
                }
            }
            zoomTickTrack = null
            focusLockTrack = null
            shutterTrack = null
            recordStartTrack = null
            recordStopTrack = null
            countdownTrack = null
            countdownFinalTrack = null
            runCatching { toneGenerator?.release() }
            toneGenerator = null
            runCatching { mediaActionSound?.release() }
        }
        runCatching { executor.shutdown() }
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

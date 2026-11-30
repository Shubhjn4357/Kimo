package com.kimo.core.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import com.kimo.core.asr.AudioPcmExtractor
import com.kimo.core.model.AudioEnhancementSpec
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import com.kimo.core.model.NoiseCleanPreset
import com.kimo.core.model.TrackType
import com.kimo.core.model.VoiceCharacterPreset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.util.UUID
import kotlin.math.abs
import kotlin.math.sqrt

enum class VoiceoverRecordStatus {
    IDLE,
    RECORDING,
    PAUSED,
    STOPPED_READY
}

data class VoiceoverRecordingSnapshot(
    val status: VoiceoverRecordStatus = VoiceoverRecordStatus.IDLE,
    val elapsedMs: Long = 0L,
    val waveformPeaks: List<Float> = emptyList(),
    val recordedFilePath: String? = null,
    val recordedDurationUs: Long = 0L,
    val isPreviewPlaying: Boolean = false,
    val errorMessage: String? = null
)

/**
 * Native Android AudioRecord live microphone voiceover recorder writing 44.1 kHz 16-bit mono WAV
 * directly to app-private storage, with Pause/Resume, real-time peak meter bars, take preview
 * playback, Retake/Delete, and Phase 10 Noise Profile floor capture helper.
 */
class LiveVoiceoverRecorder(
    private val context: Context
) {
    private val voiceoverDir: File by lazy {
        File(context.filesDir, "voiceovers_live").apply { mkdirs() }
    }

    private val _state = MutableStateFlow(VoiceoverRecordingSnapshot())
    val state: StateFlow<VoiceoverRecordingSnapshot> = _state.asStateFlow()

    private var recordJob: Job? = null
    private var mediaPlayer: MediaPlayer? = null

    @Volatile
    private var isPausedFlag = false

    @Volatile
    private var stopRequested = false

    private var currentPcmFile: File? = null
    private var totalPcmBytesWritten: Long = 0L

    @SuppressLint("MissingPermission")
    fun startRecording(scope: CoroutineScope) {
        stopPlayback()
        recordJob?.cancel()
        discardCurrentFileOnly()

        val preferredRates = intArrayOf(48_000, 44_100)
        var sampleRate = 48_000
        var minBuf = 4096
        for (rate in preferredRates) {
            val probe = AudioRecord.getMinBufferSize(
                rate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            if (probe > 0) {
                sampleRate = rate
                minBuf = probe.coerceAtLeast(4096)
                break
            }
        }

        val pcmFile = File(voiceoverDir, "live_vo_${System.currentTimeMillis()}.wav")
        currentPcmFile = pcmFile
        totalPcmBytesWritten = 0L
        isPausedFlag = false
        stopRequested = false

        _state.value = VoiceoverRecordingSnapshot(
            status = VoiceoverRecordStatus.RECORDING,
            elapsedMs = 0L,
            waveformPeaks = emptyList(),
            recordedFilePath = pcmFile.absolutePath,
            errorMessage = null
        )

        recordJob = scope.launch(Dispatchers.IO) {
            var recorder: AudioRecord? = null
            try {
                // Prefer UNPROCESSED raw mic audio (Android 7+ / minSdk 24) to avoid OEM hardware AGC/NR
                // distorting speech before DeepFilterNet + SpeechNoiseCleanDsp processes it.
                val sourceCandidates = intArrayOf(
                    MediaRecorder.AudioSource.UNPROCESSED,
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    MediaRecorder.AudioSource.MIC
                )
                for (source in sourceCandidates) {
                    val candidate = runCatching {
                        AudioRecord(
                            source,
                            sampleRate,
                            AudioFormat.CHANNEL_IN_MONO,
                            AudioFormat.ENCODING_PCM_16BIT,
                            minBuf * 2
                        )
                    }.getOrNull()
                    if (candidate != null && candidate.state == AudioRecord.STATE_INITIALIZED) {
                        recorder = candidate
                        break
                    }
                    runCatching { candidate?.release() }
                }
                if (recorder == null || recorder.state != AudioRecord.STATE_INITIALIZED) {
                    _state.value = VoiceoverRecordingSnapshot(
                        status = VoiceoverRecordStatus.IDLE,
                        errorMessage = "Microphone could not be initialized on this device."
                    )
                    return@launch
                }

                FileOutputStream(pcmFile).use { fos ->
                    // Reserve 44-byte WAV header
                    fos.write(ByteArray(44))
                    val readBuf = ShortArray(minBuf / 2)
                    val byteBuf = ByteArray(readBuf.size * 2)
                    val peaks = ArrayList<Float>(120)

                    recorder.startRecording()
                    while (isActive && !stopRequested) {
                        val readSamples = recorder.read(readBuf, 0, readBuf.size)
                        if (readSamples <= 0) {
                            delay(10)
                            continue
                        }
                        if (isPausedFlag) {
                            continue
                        }

                        var maxPeak = 0f
                        var bi = 0
                        for (i in 0 until readSamples) {
                            val s = readBuf[i].toInt()
                            byteBuf[bi++] = (s and 0xFF).toByte()
                            byteBuf[bi++] = ((s ushr 8) and 0xFF).toByte()
                            val norm = abs(s) / 32768f
                            if (norm > maxPeak) maxPeak = norm
                        }
                        fos.write(byteBuf, 0, readSamples * 2)
                        totalPcmBytesWritten += (readSamples * 2L)

                        if (peaks.size >= 72) peaks.removeAt(0)
                        peaks.add(maxPeak.coerceIn(0.04f, 1f))

                        val durationMs = (totalPcmBytesWritten * 1000L) / (sampleRate * 2L)
                        _state.value = _state.value.copy(
                            status = if (isPausedFlag) VoiceoverRecordStatus.PAUSED else VoiceoverRecordStatus.RECORDING,
                            elapsedMs = durationMs,
                            waveformPeaks = peaks.toList()
                        )
                    }
                    runCatching { recorder.stop() }
                }

                patchWavHeader(pcmFile, sampleRate, 1, 16, totalPcmBytesWritten)
                val finalDurationUs = (totalPcmBytesWritten * 1_000_000L) / (sampleRate * 2L)
                if (totalPcmBytesWritten > 2048L) {
                    _state.value = _state.value.copy(
                        status = VoiceoverRecordStatus.STOPPED_READY,
                        recordedFilePath = pcmFile.absolutePath,
                        recordedDurationUs = finalDurationUs,
                        elapsedMs = finalDurationUs / 1000L,
                        errorMessage = null
                    )
                } else {
                    pcmFile.delete()
                    _state.value = VoiceoverRecordingSnapshot(
                        status = VoiceoverRecordStatus.IDLE,
                        errorMessage = "Recording was too short. Hold Record longer and try again."
                    )
                }
            } catch (e: Exception) {
                runCatching { pcmFile.delete() }
                _state.value = VoiceoverRecordingSnapshot(
                    status = VoiceoverRecordStatus.IDLE,
                    errorMessage = e.localizedMessage ?: "Microphone recording failed."
                )
            } finally {
                runCatching { recorder?.release() }
            }
        }
    }

    fun pauseRecording() {
        if (_state.value.status == VoiceoverRecordStatus.RECORDING) {
            isPausedFlag = true
            _state.value = _state.value.copy(status = VoiceoverRecordStatus.PAUSED)
        }
    }

    fun resumeRecording() {
        if (_state.value.status == VoiceoverRecordStatus.PAUSED) {
            isPausedFlag = false
            _state.value = _state.value.copy(status = VoiceoverRecordStatus.RECORDING)
        }
    }

    fun stopRecording() {
        stopRequested = true
    }

    fun togglePreviewPlayback() {
        val path = _state.value.recordedFilePath ?: return
        val file = File(path)
        if (!file.exists()) return

        if (_state.value.isPreviewPlaying) {
            stopPlayback()
            return
        }

        stopPlayback()
        runCatching {
            val mp = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                prepare()
                setOnCompletionListener {
                    _state.value = _state.value.copy(isPreviewPlaying = false)
                }
                start()
            }
            mediaPlayer = mp
            _state.value = _state.value.copy(isPreviewPlaying = true)
        }.onFailure {
            _state.value = _state.value.copy(isPreviewPlaying = false)
        }
    }

    fun stopPlayback() {
        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        }
        mediaPlayer = null
        if (_state.value.isPreviewPlaying) {
            _state.value = _state.value.copy(isPreviewPlaying = false)
        }
    }

    fun discardTake() {
        stopPlayback()
        stopRequested = true
        recordJob?.cancel()
        discardCurrentFileOnly()
        _state.value = VoiceoverRecordingSnapshot()
    }

    fun discardTakeQuietResetOnly() {
        stopPlayback()
        stopRequested = true
        recordJob?.cancel()
        currentPcmFile = null
        totalPcmBytesWritten = 0L
        _state.value = VoiceoverRecordingSnapshot()
    }

    private fun discardCurrentFileOnly() {
        runCatching { currentPcmFile?.delete() }
        currentPcmFile = null
        totalPcmBytesWritten = 0L
    }

    private fun patchWavHeader(
        file: File,
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int,
        dataBytes: Long
    ) {
        if (!file.exists()) return
        val byteRate = sampleRate * channels * (bitsPerSample / 8)
        val blockAlign = channels * (bitsPerSample / 8)
        val riffSize = (36L + dataBytes).toInt()
        val dataSize = dataBytes.toInt()
        val header = ByteArray(44)
        fun putAscii(offset: Int, s: String) {
            for (i in s.indices) header[offset + i] = s[i].code.toByte()
        }
        fun putIntLE(offset: Int, v: Int) {
            header[offset] = (v and 0xFF).toByte()
            header[offset + 1] = ((v ushr 8) and 0xFF).toByte()
            header[offset + 2] = ((v ushr 16) and 0xFF).toByte()
            header[offset + 3] = ((v ushr 24) and 0xFF).toByte()
        }
        fun putShortLE(offset: Int, v: Int) {
            header[offset] = (v and 0xFF).toByte()
            header[offset + 1] = ((v ushr 8) and 0xFF).toByte()
        }
        putAscii(0, "RIFF")
        putIntLE(4, riffSize)
        putAscii(8, "WAVE")
        putAscii(12, "fmt ")
        putIntLE(16, 16)
        putShortLE(20, 1)
        putShortLE(22, channels)
        putIntLE(24, sampleRate)
        putIntLE(28, byteRate)
        putShortLE(32, blockAlign)
        putShortLE(34, bitsPerSample)
        putAscii(36, "data")
        putIntLE(40, dataSize)
        RandomAccessFile(file, "rw").use { raf ->
            raf.seek(0L)
            raf.write(header)
        }
    }

    companion object {
        /**
         * Phase 10 Noise Profile Capture: samples the lowest-energy 10% frames from an asset
         * on Dispatchers.Default to calibrate exact ambient room-tone noiseFloorRms.
         */
        suspend fun captureNoiseFloorFromAsset(
            context: Context,
            asset: MediaAsset
        ): Float? = withContext(Dispatchers.Default) {
            val pcm = AudioPcmExtractor.extractMono16kPcm(context, asset) ?: return@withContext null
            if (pcm.samples.isEmpty()) return@withContext null
            val windowSize = (pcm.sampleRateHz / 20).coerceAtLeast(320) // 50ms windows
            val rmsList = ArrayList<Float>()
            var idx = 0
            while (idx + windowSize <= pcm.samples.size) {
                var sumSq = 0.0
                for (i in idx until (idx + windowSize)) {
                    val v = pcm.samples[i] / 32768.0
                    sumSq += v * v
                }
                val rms = sqrt(sumSq / windowSize).toFloat()
                if (rms > 0.0002f) {
                    rmsList.add(rms)
                }
                idx += windowSize
            }
            if (rmsList.isEmpty()) return@withContext 0.0045f
            rmsList.sort()
            val sampleCount = (rmsList.size / 10).coerceAtLeast(1)
            var avg = 0f
            for (i in 0 until sampleCount) avg += rmsList[i]
            (avg / sampleCount).coerceIn(0.001f, 0.14f)
        }

        fun attachRecordedVoiceoverToProject(
            project: EditorProject,
            filePath: String,
            durationUs: Long,
            startUs: Long,
            autoDuckBackground: Boolean,
            enhancements: AudioEnhancementSpec
        ): EditorProject {
            val file = File(filePath)
            val assetId = "vo_mic_${UUID.randomUUID().toString().take(8)}"
            val asset = MediaAsset(
                id = assetId,
                uri = Uri.fromFile(file).toString(),
                localPath = file.absolutePath,
                displayName = "Mic Voiceover",
                mediaType = MediaType.AUDIO,
                durationUs = durationUs.coerceAtLeast(300_000L)
            )
            val clip = EditorClip(
                id = "vo_clip_${UUID.randomUUID().toString().take(8)}",
                assetId = assetId,
                label = "Mic Voiceover",
                timelineStartUs = startUs.coerceAtLeast(0L),
                sourceStartUs = 0L,
                sourceEndUs = durationUs.coerceAtLeast(300_000L),
                audioEnhancement = enhancements.copy(
                    preset = NoiseCleanPreset.STUDIO_SPEECH,
                    autoDuckEnabled = autoDuckBackground
                )
            )

            val updatedTracks = project.tracks.map { track ->
                when (track.type) {
                    TrackType.VOICEOVER -> track.copy(
                        visible = true,
                        muted = false,
                        clips = (track.clips + clip).sortedBy { it.timelineStartUs }
                    )
                    TrackType.AUDIO -> if (autoDuckBackground) {
                        track.copy(
                            clips = track.clips.map { c ->
                                c.copy(audioEnhancement = c.audioEnhancement.copy(volume = minOf(c.audioEnhancement.volume, 0.45f)))
                            }
                        )
                    } else track
                    else -> track
                }
            }
            return project.copy(
                assets = project.assets + asset,
                tracks = updatedTracks
            )
        }
    }
}

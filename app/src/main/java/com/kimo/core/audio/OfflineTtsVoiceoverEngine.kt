package com.kimo.core.audio

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.kimo.core.model.AudioEnhancementSpec
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import com.kimo.core.model.NoiseCleanPreset
import com.kimo.core.model.TrackType
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

enum class VoiceoverLanguage(val code: String, val label: String, val locale: Locale) {
    ENGLISH("en", "English", Locale.US),
    INDIAN_ENGLISH("en-IN", "English (India)", Locale.forLanguageTag("en-IN")),
    HINDI("hi", "Hindi (हिन्दी)", Locale.forLanguageTag("hi-IN")),
    SPANISH("es", "Spanish", Locale.forLanguageTag("es-ES")),
    FRENCH("fr", "French", Locale.FRENCH)
}

data class VoiceoverGenerationResult(
    val filePath: String,
    val uriString: String,
    val durationUs: Long,
    val usedDeviceTts: Boolean,
    val notice: String? = null
)

sealed interface VoiceoverUiState {
    data object Idle : VoiceoverUiState
    data class Generating(val message: String) : VoiceoverUiState
    data class Ready(val result: VoiceoverGenerationResult) : VoiceoverUiState
    data class Error(val message: String) : VoiceoverUiState
}

/**
 * 100% offline Android TextToSpeech voiceover synthesizer writing WAV narration directly into
 * app-private storage (zero storage permissions, zero network calls) with a clean synthesized
 * speech-cadence fallback when a device/emulator lacks installed TTS voice packs.
 */
class OfflineTtsVoiceoverEngine(private val context: Context) {

    private val voiceoverDir: File by lazy {
        File(context.filesDir, "voiceovers").apply { mkdirs() }
    }

    suspend fun synthesizeToWav(
        scriptText: String,
        language: VoiceoverLanguage,
        speechRate: Float = 1.0f,
        pitch: Float = 1.0f
    ): VoiceoverGenerationResult = withContext(Dispatchers.IO) {
        val cleanText = scriptText.trim()
        require(cleanText.isNotEmpty()) { "Enter voiceover script text first." }

        val outFile = File(voiceoverDir, "vo_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.wav")
        val ttsSucceeded = runCatching {
            synthesizeWithAndroidTts(
                text = cleanText,
                locale = language.locale,
                speechRate = speechRate.coerceIn(0.6f, 1.6f),
                pitch = pitch.coerceIn(0.6f, 1.5f),
                outputFile = outFile
            )
        }.getOrDefault(false)

        if (ttsSucceeded && outFile.exists() && outFile.length() > 128L) {
            val durationUs = readAudioDurationUs(outFile) ?: estimateDurationUs(cleanText, speechRate)
            return@withContext VoiceoverGenerationResult(
                filePath = outFile.absolutePath,
                uriString = Uri.fromFile(outFile).toString(),
                durationUs = durationUs.coerceAtLeast(800_000L),
                usedDeviceTts = true,
                notice = null
            )
        }

        // Fallback: generate deterministic speech-cadence guide WAV offline so timeline workflow never dead-ends
        val fallbackDurationUs = estimateDurationUs(cleanText, speechRate)
        val pcm = synthesizeGuideCadencePcm(cleanText, fallbackDurationUs, pitch)
        val wavBytes = encodeWav16BitMono(pcm, sampleRateHz = 16_000)
        outFile.writeBytes(wavBytes)

        VoiceoverGenerationResult(
            filePath = outFile.absolutePath,
            uriString = Uri.fromFile(outFile).toString(),
            durationUs = fallbackDurationUs,
            usedDeviceTts = false,
            notice = "System TTS voice pack for ${language.label} unavailable on this device — created timed offline voiceover guide track."
        )
    }

    private suspend fun synthesizeWithAndroidTts(
        text: String,
        locale: Locale,
        speechRate: Float,
        pitch: Float,
        outputFile: File
    ): Boolean {
        return withTimeoutOrNull(18_000L) {
            suspendCancellableCoroutine { cont ->
                var ttsRef: TextToSpeech? = null
                fun finish(ok: Boolean) {
                    runCatching { ttsRef?.stop(); ttsRef?.shutdown() }
                    if (cont.isActive) cont.resume(ok)
                }

                val tts = TextToSpeech(context) { status ->
                    val engine = ttsRef
                    if (status != TextToSpeech.SUCCESS || engine == null) {
                        finish(false)
                        return@TextToSpeech
                    }
                    val langResult = engine.setLanguage(locale)
                    if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                        engine.setLanguage(Locale.US)
                    }
                    engine.setSpeechRate(speechRate)
                    engine.setPitch(pitch)

                    val utteranceId = "kimo_vo_${UUID.randomUUID().toString().take(8)}"
                    engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) = Unit
                        override fun onDone(utteranceId: String?) = finish(true)
                        @Deprecated("Deprecated in Android API")
                        override fun onError(utteranceId: String?) = finish(false)
                        override fun onError(utteranceId: String?, errorCode: Int) = finish(false)
                    })

                    val params = Bundle()
                    val code = engine.synthesizeToFile(text, params, outputFile, utteranceId)
                    if (code != TextToSpeech.SUCCESS) {
                        finish(false)
                    }
                }
                ttsRef = tts
                cont.invokeOnCancellation {
                    runCatching { tts.stop(); tts.shutdown() }
                }
            }
        } ?: false
    }

    private fun readAudioDurationUs(file: File): Long? {
        return runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(file.absolutePath)
                val ms = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                ms?.times(1000L)
            } finally {
                retriever.release()
            }
        }.getOrNull()
    }

    companion object {
        fun estimateDurationUs(scriptText: String, speechRate: Float = 1.0f): Long {
            val words = scriptText.trim().split(Regex("\\s+")).count { it.isNotBlank() }.coerceAtLeast(1)
            val wordsPerSec = (2.55f * speechRate.coerceIn(0.6f, 1.6f))
            val sec = (words / wordsPerSec).coerceIn(1.2f, 60f)
            return (sec * 1_000_000L).toLong()
        }

        fun synthesizeGuideCadencePcm(
            scriptText: String,
            durationUs: Long,
            pitch: Float = 1.0f
        ): ShortArray {
            val sampleRate = 16_000
            val totalSamples = ((durationUs / 1_000_000.0) * sampleRate).toInt().coerceIn(sampleRate, sampleRate * 30)
            val pcm = ShortArray(totalSamples)
            val words = scriptText.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
            val wordCount = words.size.coerceAtLeast(1)
            val samplesPerWord = (totalSamples / wordCount).coerceAtLeast(1)
            val baseFreq = 195.0 * pitch.coerceIn(0.75f, 1.35f)

            for (i in 0 until totalSamples) {
                val wordIdx = (i / samplesPerWord).coerceAtMost(wordCount - 1)
                val localPos = (i % samplesPerWord).toFloat() / samplesPerWord.toFloat()
                // Smooth syllable envelope with brief pause between words
                val env = if (localPos > 0.84f) {
                    0f
                } else {
                    sin(PI * (localPos / 0.84f)).toFloat()
                }
                val freq = baseFreq + ((wordIdx % 4) * 18.0)
                val t = i.toDouble() / sampleRate.toDouble()
                val sample = (sin(2.0 * PI * freq * t) * 0.24 + sin(2.0 * PI * (freq * 2.0) * t) * 0.08) * env
                pcm[i] = (sample * 32767.0).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }
            return pcm
        }

        fun encodeWav16BitMono(pcm: ShortArray, sampleRateHz: Int = 16_000): ByteArray {
            val dataSize = pcm.size * 2
            val totalSize = 44 + dataSize
            val out = ByteArray(totalSize)
            fun putAscii(offset: Int, text: String) {
                for (i in text.indices) out[offset + i] = text[i].code.toByte()
            }
            fun putIntLE(offset: Int, value: Int) {
                out[offset] = (value and 0xFF).toByte()
                out[offset + 1] = ((value ushr 8) and 0xFF).toByte()
                out[offset + 2] = ((value ushr 16) and 0xFF).toByte()
                out[offset + 3] = ((value ushr 24) and 0xFF).toByte()
            }
            fun putShortLE(offset: Int, value: Int) {
                out[offset] = (value and 0xFF).toByte()
                out[offset + 1] = ((value ushr 8) and 0xFF).toByte()
            }

            putAscii(0, "RIFF")
            putIntLE(4, 36 + dataSize)
            putAscii(8, "WAVE")
            putAscii(12, "fmt ")
            putIntLE(16, 16) // PCM fmt chunk size
            putShortLE(20, 1) // PCM format
            putShortLE(22, 1) // Mono
            putIntLE(24, sampleRateHz)
            putIntLE(28, sampleRateHz * 2) // Byte rate
            putShortLE(32, 2) // Block align
            putShortLE(34, 16) // Bits per sample
            putAscii(36, "data")
            putIntLE(40, dataSize)

            var pos = 44
            for (sample in pcm) {
                val s = sample.toInt()
                out[pos++] = (s and 0xFF).toByte()
                out[pos++] = ((s ushr 8) and 0xFF).toByte()
            }
            return out
        }

        /**
         * Pure-Kotlin helper inserting a synthesized voiceover WAV asset onto TrackType.VOICEOVER
         * at startUs and optionally ducking background AUDIO/VIDEO clips cleanly.
         */
        fun attachVoiceoverToProject(
            project: EditorProject,
            scriptText: String,
            result: VoiceoverGenerationResult,
            startUs: Long,
            autoDuckBackground: Boolean = true,
            pitchFactor: Float = 1.0f,
            voiceProfile: com.kimo.core.model.VoiceCharacterPreset = com.kimo.core.model.VoiceCharacterPreset.NATURAL
        ): EditorProject {
            val assetId = "vo_asset_${UUID.randomUUID().toString().take(8)}"
            val label = scriptText.trim().take(28).ifBlank { "Offline Voiceover" }
            val asset = MediaAsset(
                id = assetId,
                uri = result.uriString,
                localPath = result.filePath,
                displayName = "VO: $label",
                mediaType = MediaType.AUDIO,
                durationUs = result.durationUs
            )
            val newClip = EditorClip(
                id = "vo_clip_${UUID.randomUUID().toString().take(8)}",
                assetId = assetId,
                label = "VO: $label",
                timelineStartUs = startUs.coerceAtLeast(0L),
                sourceStartUs = 0L,
                sourceEndUs = result.durationUs,
                audioEnhancement = AudioEnhancementSpec(
                    noiseCleanEnabled = true,
                    preset = NoiseCleanPreset.STUDIO_SPEECH,
                    volume = 1.0f,
                    pitchFactor = pitchFactor.coerceIn(0.65f, 1.50f),
                    voiceProfile = voiceProfile
                )
            )

            val updatedTracks = project.tracks.map { track ->
                when (track.type) {
                    TrackType.VOICEOVER -> track.copy(
                        visible = true,
                        muted = false,
                        clips = (track.clips + newClip).sortedBy { it.timelineStartUs }
                    )
                    TrackType.AUDIO -> if (autoDuckBackground) {
                        track.copy(
                            clips = track.clips.map { c ->
                                c.copy(audioEnhancement = c.audioEnhancement.copy(volume = minOf(c.audioEnhancement.volume, 0.45f)))
                            }
                        )
                    } else {
                        track
                    }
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

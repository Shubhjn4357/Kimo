package com.kimo.engine.transcription

import com.kimo.core.asr.AsrLanguage
import com.kimo.core.asr.LocalShrutiAsrEngine
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import com.kimo.domain.analysis.AudioIntelligenceReport
import com.kimo.domain.common.DomainError
import com.kimo.domain.common.DomainErrorCode
import com.kimo.domain.common.OperationResult
import com.kimo.domain.media.MediaKind
import com.kimo.domain.media.StudioMediaAsset
import com.kimo.domain.transcription.TranscriptDocument
import com.kimo.domain.transcription.TranscriptSegment
import com.kimo.engine.SpeechTranscriptionEngine

/**
 * Common offline ASR adapter wrapping LocalShrutiAsrEngine and installed language packs.
 * Never invents fake word-level timings when only segment timestamps are available.
 */
class UnifiedSpeechTranscriptionEngine(
    private val localShrutiAsrEngine: LocalShrutiAsrEngine,
    private val isShrutiInstalled: () -> Boolean
) : SpeechTranscriptionEngine {

    override val providerId: String = "shruti_unified_local"

    override suspend fun transcribe(
        asset: StudioMediaAsset,
        languageHint: String,
        audioReport: AudioIntelligenceReport?
    ): OperationResult<TranscriptDocument> {
        val shrutiReady = isShrutiInstalled()
        if (!shrutiReady) {
            return OperationResult.Failure(
                DomainError(
                    code = DomainErrorCode.MODEL_NOT_INSTALLED,
                    message = "Install an offline ASR pack (e.g. Shruti Hindi/English/Hinglish) to generate transcripts automatically.",
                    recoverable = true
                )
            )
        }

        val asrLang = AsrLanguage.entries.firstOrNull { it.code.equals(languageHint, ignoreCase = true) }
            ?: AsrLanguage.AUTO
        val legacyAsset = MediaAsset(
            id = asset.id,
            uri = asset.uri,
            displayName = asset.displayName,
            mediaType = if (asset.mediaKind == MediaKind.AUDIO) MediaType.AUDIO else MediaType.VIDEO,
            durationUs = asset.durationMs * 1000L,
            width = asset.width,
            height = asset.height,
            rotation = asset.rotationDegrees
        )

        val result = localShrutiAsrEngine.transcribeOffline(
            asset = legacyAsset,
            scriptNotes = "",
            language = asrLang,
            totalDurationUs = asset.durationMs * 1000L,
            shrutiModelInstalled = true
        )

        val segments = result.cues.map { cue ->
            TranscriptSegment(
                id = cue.id,
                assetId = asset.id,
                startMs = cue.startUs / 1000L,
                endMs = cue.endUs / 1000L,
                text = cue.originalText,
                language = cue.sourceLanguage,
                words = emptyList(),
                hasWordTimings = false // Never invent word timestamps unless forced alignment exists
            )
        }

        return OperationResult.Success(
            TranscriptDocument(
                assetId = asset.id,
                detectedLanguage = result.detectedLanguage,
                engineId = result.engineLabel,
                segments = segments
            )
        )
    }
}

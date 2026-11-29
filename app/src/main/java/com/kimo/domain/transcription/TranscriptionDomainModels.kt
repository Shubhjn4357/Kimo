package com.kimo.domain.transcription

import kotlinx.serialization.Serializable

@Serializable
data class WordTiming(
    val word: String,
    val startMs: Long,
    val endMs: Long,
    val confidence: Float = 1.0f
)

@Serializable
data class TranscriptSegment(
    val id: String,
    val assetId: String,
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val language: String,
    val speakerId: String? = null,
    val words: List<WordTiming> = emptyList(),
    val hasWordTimings: Boolean = false
)

@Serializable
data class TranscriptDocument(
    val assetId: String,
    val detectedLanguage: String,
    val engineId: String,
    val segments: List<TranscriptSegment>
)

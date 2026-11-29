package com.kimo.engine.audioanalysis

import android.content.Context
import com.kimo.core.asr.AudioPcmExtractor
import com.kimo.core.dispatchers.DispatcherProvider
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import com.kimo.domain.analysis.AudioIntelligenceReport
import com.kimo.domain.analysis.AudioSegmentStats
import com.kimo.domain.analysis.MediaProbeReport
import com.kimo.domain.media.MediaKind
import com.kimo.domain.media.StudioMediaAsset
import com.kimo.engine.AudioAnalysisEngine
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sqrt
import kotlinx.coroutines.withContext

class LocalAudioIntelligenceEngine(
    private val context: Context,
    private val dispatchers: DispatcherProvider
) : AudioAnalysisEngine {

    override suspend fun analyzeAudio(
        asset: StudioMediaAsset,
        probe: MediaProbeReport
    ): AudioIntelligenceReport? = withContext(dispatchers.default) {
        if (!probe.audioAvailable || asset.mediaKind == MediaKind.IMAGE) return@withContext null

        val legacyAsset = MediaAsset(
            id = asset.id,
            uri = asset.uri,
            displayName = asset.displayName,
            mediaType = if (asset.mediaKind == MediaKind.AUDIO) MediaType.AUDIO else MediaType.VIDEO,
            durationUs = probe.durationMs * 1000L,
            width = probe.width,
            height = probe.height,
            rotation = probe.rotationDegrees
        )
        val pcm = AudioPcmExtractor.extractMono16kPcm(context, legacyAsset) ?: return@withContext null
        analyzePcmSamples(asset.id, pcm.samples, pcm.sampleRateHz)
    }

    companion object {
        fun analyzePcmSamples(
            assetId: String,
            samples: ShortArray,
            sampleRateHz: Int,
            windowMs: Int = 500
        ): AudioIntelligenceReport {
            if (samples.isEmpty() || sampleRateHz <= 0) {
                return AudioIntelligenceReport(
                    assetId = assetId,
                    avgRmsDb = -60f,
                    peakDb = -60f,
                    estimatedNoiseFloorDb = -60f,
                    clippingRatio = 0f,
                    speechCoverageRatio = 0f,
                    pauseCount = 0,
                    segments = emptyList()
                )
            }

            val windowSamples = ((sampleRateHz * windowMs) / 1000).coerceAtLeast(320)
            val rawStats = mutableListOf<WindowRaw>()
            var offset = 0
            while (offset < samples.size) {
                val end = minOf(samples.size, offset + windowSamples)
                val len = (end - offset).coerceAtLeast(1)
                var sumSq = 0.0
                var maxAbs = 0f
                var clipCount = 0
                var speechBandEnergy = 0.0
                var zeroCrossings = 0
                var prevSign = samples[offset] >= 0

                var prev1 = 0f
                var prev2 = 0f
                for (i in offset until end) {
                    val s = samples[i] / 32768f
                    val a = abs(s)
                    if (a > maxAbs) maxAbs = a
                    if (a >= 0.98f) clipCount++
                    sumSq += s * s
                    val sign = samples[i] >= 0
                    if (sign != prevSign) {
                        zeroCrossings++
                        prevSign = sign
                    }
                    val bp = (s - prev2) * 0.5f
                    speechBandEnergy += bp * bp
                    prev2 = prev1
                    prev1 = s
                }

                val rms = sqrt(sumSq / len).toFloat().coerceAtLeast(1e-6f)
                val rmsDb = (20f * log10(rms)).coerceIn(-80f, 0f)
                val peakDb = (20f * log10(maxAbs.coerceAtLeast(1e-6f))).coerceIn(-80f, 0f)
                val zcrHz = (zeroCrossings.toFloat() * sampleRateHz) / (2f * len)
                val speechBandRatio = (sqrt(speechBandEnergy / len).toFloat() / rms).coerceIn(0f, 1.5f)
                val startMs = (offset.toLong() * 1000L) / sampleRateHz
                val endMs = (end.toLong() * 1000L) / sampleRateHz

                rawStats.add(
                    WindowRaw(
                        startMs = startMs,
                        endMs = endMs,
                        rmsDb = rmsDb,
                        peakDb = peakDb,
                        clipRatio = clipCount.toFloat() / len,
                        zcrHz = zcrHz,
                        speechRatio = speechBandRatio
                    )
                )
                offset = end
            }

            val sortedRms = rawStats.map { it.rmsDb }.sorted()
            val noiseFloorDb = sortedRms[(sortedRms.size * 0.15f).toInt().coerceIn(0, sortedRms.lastIndex)]
            val speechThresholdDb = (noiseFloorDb + 6.5f).coerceAtLeast(-46f)

            val segments = rawStats.mapIndexed { idx, w ->
                val prevDb = rawStats.getOrNull(idx - 1)?.rmsDb ?: w.rmsDb
                val aboveFloor = w.rmsDb > speechThresholdDb
                val isVoiceBand = w.zcrHz in 220f..3600f && w.speechRatio > 0.30f
                val speechProb = if (!aboveFloor) {
                    0.05f
                } else {
                    ((w.rmsDb - noiseFloorDb) / 24f * (if (isVoiceBand) 1.0f else 0.55f)).coerceIn(0.1f, 0.99f)
                }
                val isSpeech = aboveFloor && speechProb >= 0.35f
                val crestDb = (w.peakDb - w.rmsDb).coerceAtLeast(0f)
                val isMusic = aboveFloor && !isSpeech && crestDb < 11f
                val isPause = !aboveFloor

                AudioSegmentStats(
                    startMs = w.startMs,
                    endMs = w.endMs,
                    rmsDb = w.rmsDb,
                    peakDb = w.peakDb,
                    noiseFloorDb = noiseFloorDb,
                    speechProbability = speechProb,
                    isClipping = w.clipRatio > 0.005f,
                    isPause = isPause,
                    isSpeech = isSpeech,
                    isMusicLikely = isMusic,
                    energyDeltaDb = w.rmsDb - prevDb
                )
            }

            val avgRms = segments.map { it.rmsDb }.average().toFloat()
            val maxPeak = segments.maxOf { it.peakDb }
            val clipRate = rawStats.map { it.clipRatio }.average().toFloat()
            val speechCount = segments.count { it.isSpeech }
            val speechCoverage = speechCount.toFloat() / segments.size.coerceAtLeast(1)

            var pauses = 0
            var inPause = false
            for (seg in segments) {
                if (seg.isPause && !inPause) {
                    pauses++
                    inPause = true
                } else if (!seg.isPause) {
                    inPause = false
                }
            }

            return AudioIntelligenceReport(
                assetId = assetId,
                avgRmsDb = avgRms,
                peakDb = maxPeak,
                estimatedNoiseFloorDb = noiseFloorDb,
                clippingRatio = clipRate,
                speechCoverageRatio = speechCoverage,
                pauseCount = pauses,
                segments = segments
            )
        }

        private data class WindowRaw(
            val startMs: Long,
            val endMs: Long,
            val rmsDb: Float,
            val peakDb: Float,
            val clipRatio: Float,
            val zcrHz: Float,
            val speechRatio: Float
        )
    }
}

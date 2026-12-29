package com.kimo.ai.inspector

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.inspector.frame.FrameExtractor
import com.google.common.util.concurrent.ListenableFuture
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetector
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.kimo.core.ai.LocalMediaAnalyzer
import com.kimo.core.ai.VideoContextDigest
import com.kimo.core.ai.VideoMotionContextSegment
import com.kimo.core.asr.AudioPcmExtractor
import com.kimo.core.audio.AudioExtractionManager
import com.kimo.core.audio.StudioSilenceTrimEngine
import com.kimo.core.model.EditorProject
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import com.kimo.core.model.TrackType
import com.kimo.core.timeline.TimelineEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private const val INSPECTOR_TAG = "VideoInspectorEngine"

/**
 * Pre-Edit Video Inspector ("watch before editing" engine).
 *
 * Extracts sampled frames (1 fps + shot-boundary priority) via Media3 [FrameExtractor]
 * (with [MediaMetadataRetriever] fallback), stitches a 4×3 numbered `360x640` contact sheet JPEG,
 * computes 50 ms PCM RMS envelopes, silence intervals (> 280 ms below -38 dBFS), onset beat peaks,
 * word-level ASR tokens, and ML Kit face/subject safe zones into a structured [MediaManifest].
 */
class VideoInspectorEngine(
    private val context: Context,
    private val localMediaAnalyzer: LocalMediaAnalyzer? = null
) {
    private val faceDetector: FaceDetector? by lazy {
        runCatching {
            val opts = FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_NONE)
                .setMinFaceSize(0.10f)
                .build()
            FaceDetection.getClient(opts)
        }.onFailure { err ->
            Log.w(INSPECTOR_TAG, "ML Kit FaceDetector unavailable: ${err.localizedMessage}")
        }.getOrNull()
    }

    suspend fun inspectProject(
        project: EditorProject,
        waveformsByKey: Map<String, List<Float>> = emptyMap(),
        ensureCaptionsIfEmpty: (suspend (EditorProject) -> EditorProject)? = null
    ): MediaManifest = withContext(Dispatchers.Default) {
        val workingProject = if (project.subtitles.isEmpty() && ensureCaptionsIfEmpty != null) {
            runCatching { ensureCaptionsIfEmpty(project) }.getOrDefault(project)
        } else {
            project
        }

        val effectiveProject = TimelineEngine.flattenCompoundClipsForPlaybackAndExport(workingProject)
        val assetMap = effectiveProject.assets.associateBy { it.id }
        val primaryClip = effectiveProject.tracks
            .firstOrNull { it.type.isVisualTrack && it.visible && it.clips.isNotEmpty() }
            ?.clips
            ?.sortedBy { it.timelineStartUs }
            ?.firstOrNull()
        val primaryAsset = primaryClip?.let { assetMap[it.assetId] }

        val durationMs = (TimelineEngine.computeProjectDurationUs(effectiveProject) / 1_000L)
            .coerceAtLeast(primaryAsset?.durationUs?.div(1_000L) ?: 3_000L)
        val width = (primaryAsset?.width ?: effectiveProject.width).coerceAtLeast(360)
        val height = (primaryAsset?.height ?: effectiveProject.height).coerceAtLeast(360)
        val fps = effectiveProject.frameRateNumerator.toFloat().coerceIn(24f, 60f)

        // 1. Audio signal analysis: 50ms RMS envelope, silence > 280ms below -38 dBFS, beat onsets
        val pcm = primaryAsset?.let { asset ->
            if (asset.mediaType != MediaType.IMAGE) {
                withContext(Dispatchers.IO) {
                    runCatching { AudioPcmExtractor.extractMono16kPcm(context, asset) }.getOrNull()
                }
            } else null
        }

        val rmsEnvelope: List<AudioEnergyRmsSample> = if (pcm != null && pcm.samples.isNotEmpty()) {
            InspectorSignalMath.computeRmsEnvelope(
                samples = pcm.samples,
                sampleRateHz = pcm.sampleRateHz,
                windowMs = InspectorSignalMath.DEFAULT_RMS_WINDOW_MS
            )
        } else {
            synthesizeEnvelopeFromWaveforms(
                project = effectiveProject,
                durationMs = durationMs,
                waveformsByKey = waveformsByKey
            )
        }

        val silenceIntervals = if (rmsEnvelope.isNotEmpty()) {
            InspectorSignalMath.detectSilenceIntervals(
                envelope = rmsEnvelope,
                windowMs = InspectorSignalMath.DEFAULT_RMS_WINDOW_MS,
                thresholdDbfs = InspectorSignalMath.DEFAULT_SILENCE_THRESHOLD_DBFS,
                minDurationMs = InspectorSignalMath.DEFAULT_MIN_SILENCE_MS
            )
        } else {
            StudioSilenceTrimEngine.detectSilenceGaps(
                project = effectiveProject,
                waveformsByKey = waveformsByKey,
                minSilenceMs = InspectorSignalMath.DEFAULT_MIN_SILENCE_MS
            ).gaps.map {
                SilenceGapMs(startMs = it.startUs / 1_000L, endMs = it.endUs / 1_000L, avgDbfs = -45f)
            }
        }

        val beatPeaksMs = if (rmsEnvelope.isNotEmpty()) {
            InspectorSignalMath.detectBeatPeaksMs(rmsEnvelope)
        } else {
            val peaks = primaryClip?.waveformCacheKey?.let { waveformsByKey[it] }.orEmpty()
            AudioExtractionManager.detectBeatMarkersUs(peaks, durationMs * 1_000L)
                .map { it / 1_000L }
        }

        // 2. Word-level ASR tokens
        val wordTokens = InspectorSignalMath.tokenizeSubtitlesToWords(
            cues = workingProject.subtitles,
            envelope = rmsEnvelope
        )

        // 3. Visual frame sampling (1 fps + shot boundary selection -> 4x3 contact sheet)
        val extracted = withContext(Dispatchers.IO) {
            sampleFramesForProject(effectiveProject, durationMs)
        }

        // 4. ML Kit face / subject safe-zone detection across sampled frames
        val frameSafeZones = mutableMapOf<Long, SubjectSafeZone>()
        val sampledMeta = mutableListOf<SampledFrameEntry>()
        val sheetInputs = mutableListOf<ContactSheetBuilder.SheetFrameInput>()

        extracted.forEachIndexed { idx, frame ->
            val safeZone = detectSubjectSafeZone(frame.bitmap, primaryAsset)
            frameSafeZones[frame.timestampMs] = safeZone
            sampledMeta.add(
                SampledFrameEntry(
                    index = idx + 1,
                    timestampMs = frame.timestampMs,
                    isShotBoundary = frame.isShotBoundary,
                    avgLuma = frame.avgLuma
                )
            )
            sheetInputs.add(
                ContactSheetBuilder.SheetFrameInput(
                    index = idx + 1,
                    timestampMs = frame.timestampMs,
                    bitmap = frame.bitmap,
                    isShotBoundary = frame.isShotBoundary
                )
            )
        }

        val contactSheetFile = File(
            File(context.cacheDir, "inspector").apply { mkdirs() },
            "${effectiveProject.id}_sheet.jpg"
        )
        val sheetBitmap = if (sheetInputs.isNotEmpty()) {
            withContext(Dispatchers.IO) {
                ContactSheetBuilder.buildContactSheet(sheetInputs, contactSheetFile)
            }
        } else null

        sheetInputs.forEach { if (!it.bitmap.isRecycled) it.bitmap.recycle() }
        if (sheetBitmap != null && !sheetBitmap.isRecycled) sheetBitmap.recycle()

        val aggregateSafeZone = mergeSafeZones(frameSafeZones.values.toList())

        MediaManifest(
            projectId = workingProject.id,
            primarySourceUri = primaryAsset?.uri.orEmpty(),
            durationMs = durationMs,
            width = width,
            height = height,
            fps = fps,
            contactSheetPath = contactSheetFile.takeIf { it.exists() }?.absolutePath,
            sampledFrames = sampledMeta,
            wordTimestamps = wordTokens,
            silenceIntervals = silenceIntervals,
            beatPeaksMs = beatPeaksMs,
            audioRmsEnvelope = downsampleEnvelopeForManifest(rmsEnvelope, maxSamples = 160),
            subjectBounds = aggregateSafeZone,
            frameSubjectBounds = frameSafeZones
        )
    }

    /**
     * Converts a [MediaManifest] into [VideoContextDigest] for backwards compatibility with
     * [com.kimo.core.ai.AutonomousAiEditPipeline] & [com.kimo.core.ai.KimoGeminiGateway].
     */
    fun toVideoContextDigest(project: EditorProject, manifest: MediaManifest): VideoContextDigest {
        val frames = manifest.sampledFrames
        val segments = frames.mapIndexed { idx, entry ->
            val nextMs = frames.getOrNull(idx + 1)?.timestampMs ?: manifest.durationMs
            val lumaPrev = frames.getOrNull(idx - 1)?.avgLuma ?: entry.avgLuma
            val motion = if (entry.isShotBoundary) 0.72f else (abs(entry.avgLuma - lumaPrev) * 3.5f).coerceIn(0.05f, 0.9f)
            val zone = manifest.frameSubjectBounds[entry.timestampMs] ?: manifest.subjectBounds
            VideoMotionContextSegment(
                startSec = entry.timestampMs / 1000.0,
                endSec = max(entry.timestampMs + 300L, nextMs) / 1000.0,
                motionIntensity = motion,
                avgLuminance = entry.avgLuma,
                subjectCenterX = zone.centerX,
                subjectCenterY = zone.centerY,
                isSceneCut = entry.isShotBoundary
            )
        }
        val avgMotion = if (segments.isNotEmpty()) segments.map { it.motionIntensity }.average().toFloat() else 0.28f
        val avgLuma = if (frames.isNotEmpty()) frames.map { it.avgLuma }.average().toFloat() else 0.5f
        val silenceSec = manifest.silenceIntervals.sumOf { it.durationMs } / 1000.0

        return VideoContextDigest(
            durationSec = (manifest.durationMs.coerceAtLeast(1_000L)) / 1000.0,
            clipCount = project.tracks.filter { it.type.isVisualTrack }.sumOf { it.clips.size },
            avgMotionIntensity = avgMotion,
            avgLuminance = avgLuma,
            safeOverlayAnchorX = manifest.subjectBounds.recommendedSideCardAnchorX(),
            safeOverlayAnchorY = manifest.subjectBounds.recommendedCaptionY(),
            silenceGapCount = manifest.silenceIntervals.size,
            silenceDurationSec = silenceSec,
            beatTimesSec = manifest.beatPeaksMs.take(24).map { it / 1000.0 },
            motionSegments = segments,
            transcriptExcerpt = manifest.transcriptText.take(800)
        )
    }

    private data class ExtractedFrameSample(
        val timestampMs: Long,
        val bitmap: Bitmap,
        val isShotBoundary: Boolean,
        val avgLuma: Float
    )

    @OptIn(UnstableApi::class)
    private suspend fun sampleFramesForProject(
        project: EditorProject,
        durationMs: Long
    ): List<ExtractedFrameSample> {
        val visualClips = project.tracks
            .filter { it.type.isVisualTrack && it.visible }
            .flatMap { it.clips }
            .sortedBy { it.timelineStartUs }
        if (visualClips.isEmpty()) return emptyList()

        val assetMap = project.assets.associateBy { it.id }
        val stepMs = max(1000L, durationMs / ContactSheetBuilder.MAX_CELLS.toLong())
        val denseTimestampsMs = mutableListOf<Long>()
        var t = 150L
        while (t < durationMs && denseTimestampsMs.size < 24) {
            denseTimestampsMs.add(t)
            t += stepMs.coerceAtLeast(900L)
        }
        if (denseTimestampsMs.isEmpty()) denseTimestampsMs.add(0L)

        // Include explicit clip boundary timestamps as guaranteed shot-boundary candidates
        val clipCutTimestamps = visualClips.map { it.timelineStartUs / 1_000L }.toSet()

        val samples = mutableListOf<ExtractedFrameSample>()
        var prevLuma = -1f
        for (tsMs in denseTimestampsMs) {
            val timelineUs = tsMs * 1_000L
            val clip = visualClips.firstOrNull {
                val end = it.timelineStartUs + TimelineEngine.clipDurationUs(it)
                timelineUs in it.timelineStartUs..end
            } ?: visualClips.last()
            val asset = assetMap[clip.assetId] ?: continue

            val sourceUs = clip.sourceStartUs + ((timelineUs - clip.timelineStartUs) * clip.speed)
                .toLong().coerceAtLeast(0L)
            val bmp = extractSingleFrame(asset, sourceUs / 1_000L) ?: continue
            val luma = computeAverageLuma(bmp)
            val isVisualJump = prevLuma >= 0f && abs(luma - prevLuma) >= 0.22f
            val nearCut = clipCutTimestamps.any { abs(it - tsMs) <= 450L }
            samples.add(
                ExtractedFrameSample(
                    timestampMs = tsMs,
                    bitmap = bmp,
                    isShotBoundary = isVisualJump || nearCut,
                    avgLuma = luma
                )
            )
            prevLuma = luma
        }

        // Select up to 12 frames keeping shot boundaries prioritized cleanly in chronological order
        if (samples.size <= ContactSheetBuilder.MAX_CELLS) return samples

        val kept = linkedSetOf<Int>()
        samples.forEachIndexed { idx, s ->
            if (s.isShotBoundary && kept.size < ContactSheetBuilder.MAX_CELLS) kept.add(idx)
        }
        var stride = 0
        while (kept.size < ContactSheetBuilder.MAX_CELLS && stride < samples.size) {
            val pick = (stride * samples.size) / ContactSheetBuilder.MAX_CELLS
            kept.add(pick.coerceIn(0, samples.lastIndex))
            stride++
        }
        val keptSorted = kept.sorted()
        val chosen = keptSorted.map { samples[it] }
        samples.forEachIndexed { idx, item ->
            if (idx !in kept && !item.bitmap.isRecycled) item.bitmap.recycle()
        }
        return chosen
    }

    @OptIn(UnstableApi::class)
    private suspend fun extractSingleFrame(asset: MediaAsset, positionMs: Long): Bitmap? {
        if (asset.mediaType == MediaType.IMAGE) {
            val file = asset.localPath?.let { File(it) }?.takeIf { it.exists() }
            val raw = if (file != null) {
                BitmapFactory.decodeFile(file.absolutePath)
            } else {
                runCatching {
                    context.contentResolver.openInputStream(Uri.parse(asset.uri))?.use {
                        BitmapFactory.decodeStream(it)
                    }
                }.getOrNull()
            }
            return raw?.let { scaleDownMaxEdge(it, 280) }
        }

        val mediaUri = asset.localPath?.let { File(it) }?.takeIf { it.exists() }?.let { Uri.fromFile(it) }
            ?: runCatching { Uri.parse(asset.uri) }.getOrNull()

        // Prefer Media3 FrameExtractor when available on device; fall back to MediaMetadataRetriever cleanly
        if (mediaUri != null) {
            val media3Bitmap = runCatching {
                val mediaItem = MediaItem.fromUri(mediaUri)
                FrameExtractor.Builder(context, mediaItem).build().use { extractor ->
                    val frame = withTimeoutOrNull(2_500L) {
                        extractor.getFrame(positionMs.coerceAtLeast(0L)).awaitFuture()
                    }
                    frame?.bitmap
                }
            }.getOrNull()
            if (media3Bitmap != null && !media3Bitmap.isRecycled) {
                return scaleDownMaxEdge(media3Bitmap, 280)
            }
        }

        val retriever = MediaMetadataRetriever()
        return try {
            val localFile = asset.localPath?.let { File(it) }?.takeIf { it.exists() }
            if (localFile != null) {
                retriever.setDataSource(localFile.absolutePath)
            } else {
                retriever.setDataSource(context, Uri.parse(asset.uri))
            }
            val raw = retriever.getFrameAtTime(
                positionMs.coerceAtLeast(0L) * 1_000L,
                MediaMetadataRetriever.OPTION_CLOSEST_SYNC
            ) ?: retriever.frameAtTime
            raw?.let { scaleDownMaxEdge(it, 280) }
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private suspend fun detectSubjectSafeZone(
        bitmap: Bitmap,
        primaryAsset: MediaAsset?
    ): SubjectSafeZone {
        val detector = faceDetector
        if (detector != null && !bitmap.isRecycled && bitmap.width >= 32 && bitmap.height >= 32) {
            val faces = withTimeoutOrNull(1_200L) {
                suspendCancellableCoroutine { cont ->
                    runCatching {
                        val image = InputImage.fromBitmap(bitmap, 0)
                        detector.process(image)
                            .addOnSuccessListener { list -> if (cont.isActive) cont.resume(list) }
                            .addOnFailureListener { if (cont.isActive) cont.resume(emptyList()) }
                    }.onFailure {
                        if (cont.isActive) cont.resume(emptyList())
                    }
                }
            }.orEmpty()

            if (faces.isNotEmpty()) {
                val w = bitmap.width.toFloat().coerceAtLeast(1f)
                val h = bitmap.height.toFloat().coerceAtLeast(1f)
                val best = faces.maxByOrNull { it.boundingBox.width() * it.boundingBox.height() }!!
                val box = best.boundingBox
                // Expand slightly below chin to guard upper torso/shoulders in 9:16 editorial cuts
                return SubjectSafeZone(
                    left = (box.left / w - 0.08f),
                    top = (box.top / h - 0.06f),
                    right = (box.right / w + 0.08f),
                    bottom = (box.bottom / h + 0.20f),
                    confidence = 0.92f,
                    hasDetectedFace = true
                ).clamped()
            }
        }

        // Fall back to LocalMediaAnalyzer cached subject box if available
        val analyzer = localMediaAnalyzer
        if (primaryAsset != null && analyzer != null) {
            val local = runCatching {
                analyzer.analyzeAsset(primaryAsset, mirageInstalled = false, forceRefresh = false)
            }.getOrNull()
            val box = local?.subjectBox
            if (box != null) {
                return SubjectSafeZone(
                    left = box.centerX - box.width * 0.5f,
                    top = box.centerY - box.height * 0.5f,
                    right = box.centerX + box.width * 0.5f,
                    bottom = box.centerY + box.height * 0.5f,
                    confidence = 0.65f,
                    hasDetectedFace = false
                ).clamped()
            }
        }

        return SubjectSafeZone()
    }

    private fun mergeSafeZones(zones: List<SubjectSafeZone>): SubjectSafeZone {
        if (zones.isEmpty()) return SubjectSafeZone()
        val detected = zones.filter { it.hasDetectedFace }
        val pool = detected.ifEmpty { zones }
        return SubjectSafeZone(
            left = pool.minOf { it.left },
            top = pool.minOf { it.top },
            right = pool.maxOf { it.right },
            bottom = pool.maxOf { it.bottom },
            confidence = pool.map { it.confidence }.average().toFloat(),
            hasDetectedFace = detected.isNotEmpty()
        ).clamped()
    }

    private fun synthesizeEnvelopeFromWaveforms(
        project: EditorProject,
        durationMs: Long,
        waveformsByKey: Map<String, List<Float>>
    ): List<AudioEnergyRmsSample> {
        val clip = project.tracks
            .filter { it.type == TrackType.VIDEO || it.type == TrackType.AUDIO || it.type == TrackType.VOICEOVER }
            .filterNot { it.muted }
            .flatMap { it.clips }
            .firstOrNull()
        val peaks = clip?.waveformCacheKey?.let { waveformsByKey[it] }
            ?: clip?.assetId?.let { waveformsByKey["wf_$it"] }
            ?: emptyList()
        if (peaks.isEmpty() || durationMs <= 0L) return emptyList()
        val stepMs = max(50L, durationMs / peaks.size.coerceAtLeast(1))
        return peaks.mapIndexed { idx, peak ->
            val rms = peak.coerceIn(0f, 1f)
            val db = if (rms <= 1e-4f) -72f else (20f * kotlin.math.log10(rms)).coerceIn(-72f, 0f)
            AudioEnergyRmsSample(timeMs = idx * stepMs, rmsLinear = rms, dbfs = db)
        }
    }

    private fun downsampleEnvelopeForManifest(
        envelope: List<AudioEnergyRmsSample>,
        maxSamples: Int
    ): List<AudioEnergyRmsSample> {
        if (envelope.size <= maxSamples) return envelope
        val step = envelope.size.toFloat() / maxSamples.toFloat()
        return List(maxSamples) { idx ->
            envelope[(idx * step).toInt().coerceIn(0, envelope.lastIndex)]
        }
    }

    private fun computeAverageLuma(bitmap: Bitmap): Float {
        if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) return 0.5f
        val stepX = max(1, bitmap.width / 16)
        val stepY = max(1, bitmap.height / 16)
        var sum = 0.0
        var count = 0
        var y = 0
        while (y < bitmap.height) {
            var x = 0
            while (x < bitmap.width) {
                val px = bitmap.getPixel(x, y)
                val r = ((px ushr 16) and 0xFF) / 255f
                val g = ((px ushr 8) and 0xFF) / 255f
                val b = (px and 0xFF) / 255f
                sum += 0.299 * r + 0.587 * g + 0.114 * b
                count++
                x += stepX
            }
            y += stepY
        }
        return if (count > 0) (sum / count).toFloat().coerceIn(0f, 1f) else 0.5f
    }

    private fun scaleDownMaxEdge(src: Bitmap, maxEdgePx: Int): Bitmap {
        val w = src.width.coerceAtLeast(1)
        val h = src.height.coerceAtLeast(1)
        val maxEdge = max(w, h)
        if (maxEdge <= maxEdgePx) return src
        val ratio = maxEdgePx.toFloat() / maxEdge.toFloat()
        val dstW = (w * ratio).roundToInt().coerceAtLeast(16)
        val dstH = (h * ratio).roundToInt().coerceAtLeast(16)
        return Bitmap.createScaledBitmap(src, dstW, dstH, true).also {
            if (it !== src && !src.isRecycled) src.recycle()
        }
    }

    private suspend fun <T> ListenableFuture<T>.awaitFuture(): T =
        suspendCancellableCoroutine { cont ->
            cont.invokeOnCancellation { cancel(true) }
            addListener(
                {
                    try {
                        if (cont.isActive) cont.resume(get())
                    } catch (ce: CancellationException) {
                        cont.cancel(ce)
                    } catch (t: Throwable) {
                        if (cont.isActive) cont.resumeWith(Result.failure(t.cause ?: t))
                    }
                },
                { runnable -> runnable.run() }
            )
        }
}

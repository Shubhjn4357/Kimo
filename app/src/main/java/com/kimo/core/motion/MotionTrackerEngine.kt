package com.kimo.core.motion

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.kimo.core.model.AspectRatioPreset
import com.kimo.core.model.AutoReframePacing
import com.kimo.core.model.EasingSpec
import com.kimo.core.model.EasingType
import com.kimo.core.model.EditorClip
import com.kimo.core.model.Keyframe
import com.kimo.core.model.KeyframeProperty
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import com.kimo.core.model.MotionTrackBinding
import com.kimo.core.model.PrivacyBlurKeyframe
import com.kimo.core.model.PrivacyBlurRegion
import com.kimo.core.model.PrivacyBlurShape
import com.kimo.core.model.PrivacyBlurStyle
import com.kimo.core.model.TrackingMode
import com.kimo.core.model.TrackingSelectionMode
import com.kimo.core.model.TrackingTargetType
import com.kimo.core.model.TransformSpec
import com.kimo.core.timeline.TimelineEngine
import com.kimo.domain.analysis.AssetIntelligenceBundle
import com.kimo.domain.analysis.DetectedSubjectKind
import com.kimo.domain.analysis.MediaProbeReport
import com.kimo.domain.analysis.NormalizedRect
import com.kimo.domain.analysis.ObjectTrack
import com.kimo.domain.analysis.TrackedObjectObservation
import com.kimo.domain.analysis.VisualQualitySummary
import com.kimo.engine.autoreframe.AutoReframeEngine
import com.kimo.engine.autoreframe.ReframeMode
import com.kimo.engine.autoreframe.ReframeOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class TrackSamplePoint(
    val timeOffsetUs: Long,
    val centerX: Float,
    val centerY: Float,
    val width: Float,
    val height: Float,
    val confidence: Float = 1f
)

data class LumaFrame(
    val timeOffsetUs: Long,
    val width: Int,
    val height: Int,
    val luma: FloatArray,
    val detectedFaces: List<NormalizedRect> = emptyList()
)

data class AutoReframeResult(
    val baseTransform: TransformSpec,
    val keyframes: List<Keyframe>,
    val detectedFacesCount: Int
)

/**
 * Phase 4 Offline 2D Motion Tracker, Smart Auto-Reframe Analyzer, and Multi-Face Privacy Tracker.
 * Runs 100% on-device using bundled ML Kit Face Detection + pure-Kotlin Multi-Scale Zero-Mean
 * Normalized Cross-Correlation (ZNCC) + Savitzky–Golay / Moving-Average smoothing + RDP reduction.
 */
object MotionTrackerEngine {

    /**
     * Pure-Kotlin 2D ZNCC patch tracker operating on a sequence of [LumaFrame]s.
     * Supports coarse-to-fine search, scale hypothesis refinement (0.94x / 1.0x / 1.06x),
     * confidence gating on occlusions, and Face-Lock snap when faces are provided.
     */
    fun trackPatchSequence(
        frames: List<LumaFrame>,
        initialBox: NormalizedRect,
        mode: TrackingMode = TrackingMode.PATCH_2D,
        allowScaleAdaptation: Boolean = true
    ): List<TrackSamplePoint> {
        if (frames.isEmpty()) return emptyList()
        val first = frames.first()
        var curCx = initialBox.centerX.coerceIn(0.05f, 0.95f)
        var curCy = initialBox.centerY.coerceIn(0.05f, 0.95f)
        var curW = initialBox.width.coerceIn(0.06f, 0.72f)
        var curH = initialBox.height.coerceIn(0.06f, 0.72f)

        val out = mutableListOf(
            TrackSamplePoint(
                timeOffsetUs = first.timeOffsetUs,
                centerX = curCx,
                centerY = curCy,
                width = curW,
                height = curH,
                confidence = 1f
            )
        )
        if (frames.size == 1) return out

        val gridN = 12 // 12x12 bilinear patch descriptor -> fast, zero JNI overhead
        var templatePatch = sampleNormalizedPatch(first, curCx, curCy, curW, curH, gridN)
        var velX = 0f
        var velY = 0f

        for (i in 1 until frames.size) {
            val frame = frames[i]
            val predictedCx = (curCx + velX * 0.65f).coerceIn(0.04f, 0.96f)
            val predictedCy = (curCy + velY * 0.65f).coerceIn(0.04f, 0.96f)

            // 1. Face-Lock preference if mode == FACE_LOCK and a face overlaps / lies close to predicted target
            val matchedFace = if (mode == TrackingMode.FACE_LOCK && frame.detectedFaces.isNotEmpty()) {
                frame.detectedFaces.minByOrNull { f ->
                    hypot((f.centerX - predictedCx).toDouble(), (f.centerY - predictedCy).toDouble())
                }?.takeIf { f ->
                    hypot((f.centerX - predictedCx).toDouble(), (f.centerY - predictedCy).toDouble()) <= 0.24
                }
            } else null

            if (matchedFace != null) {
                val nextCx = matchedFace.centerX.coerceIn(0.04f, 0.96f)
                val nextCy = matchedFace.centerY.coerceIn(0.04f, 0.96f)
                val nextW = (curW * 0.45f + matchedFace.width * 0.55f).coerceIn(0.06f, 0.72f)
                val nextH = (curH * 0.45f + matchedFace.height * 0.55f).coerceIn(0.06f, 0.72f)
                velX = (nextCx - curCx).coerceIn(-0.18f, 0.18f)
                velY = (nextCy - curCy).coerceIn(-0.18f, 0.18f)
                curCx = nextCx
                curCy = nextCy
                if (allowScaleAdaptation) {
                    curW = nextW
                    curH = nextH
                }
                val freshPatch = sampleNormalizedPatch(frame, curCx, curCy, curW, curH, gridN)
                templatePatch = blendTemplate(templatePatch, freshPatch, alpha = 0.25f)
                out.add(TrackSamplePoint(frame.timeOffsetUs, curCx, curCy, curW, curH, confidence = 0.96f))
                continue
            }

            // 2. Coarse-to-fine 2D ZNCC search over predicted window
            val searchRadius = max(0.14f, max(curW, curH) * 0.85f).coerceAtMost(0.32f)
            val coarseStep = (searchRadius / 5f).coerceIn(0.015f, 0.055f)
            var bestCx = predictedCx
            var bestCy = predictedCy
            var bestScore = -1f

            var oy = -searchRadius
            while (oy <= searchRadius + 1e-4f) {
                var ox = -searchRadius
                while (ox <= searchRadius + 1e-4f) {
                    val tx = (predictedCx + ox).coerceIn(0.04f, 0.96f)
                    val ty = (predictedCy + oy).coerceIn(0.04f, 0.96f)
                    val cand = sampleNormalizedPatch(frame, tx, ty, curW, curH, gridN)
                    val score = computeZncc(templatePatch, cand)
                    if (score > bestScore) {
                        bestScore = score
                        bestCx = tx
                        bestCy = ty
                    }
                    ox += coarseStep
                }
                oy += coarseStep
            }

            // Fine sub-step search around coarse peak (plus optional multi-scale check)
            val fineRadius = coarseStep * 1.15f
            val fineStep = (fineRadius / 3f).coerceAtLeast(0.005f)
            val scaleHypotheses = if (allowScaleAdaptation) floatArrayOf(0.95f, 1.0f, 1.05f) else floatArrayOf(1.0f)
            var bestScale = 1.0f
            val peakCx = bestCx
            val peakCy = bestCy
            for (scaleMul in scaleHypotheses) {
                val tw = (curW * scaleMul).coerceIn(0.06f, 0.72f)
                val th = (curH * scaleMul).coerceIn(0.06f, 0.72f)
                var fy = -fineRadius
                while (fy <= fineRadius + 1e-4f) {
                    var fx = -fineRadius
                    while (fx <= fineRadius + 1e-4f) {
                        val tx = (peakCx + fx).coerceIn(0.04f, 0.96f)
                        val ty = (peakCy + fy).coerceIn(0.04f, 0.96f)
                        val cand = sampleNormalizedPatch(frame, tx, ty, tw, th, gridN)
                        val score = computeZncc(templatePatch, cand) - if (scaleMul != 1f) 0.012f else 0f
                        if (score > bestScore) {
                            bestScore = score
                            bestCx = tx
                            bestCy = ty
                            bestScale = scaleMul
                        }
                        fx += fineStep
                    }
                    fy += fineStep
                }
            }

            // 3. Confidence gate: hold damped prediction on severe occlusion/blur instead of snapping randomly
            if (bestScore >= 0.42f) {
                velX = (bestCx - curCx).coerceIn(-0.18f, 0.18f)
                velY = (bestCy - curCy).coerceIn(-0.18f, 0.18f)
                curCx = bestCx
                curCy = bestCy
                if (allowScaleAdaptation) {
                    curW = (curW * bestScale).coerceIn(0.06f, 0.72f)
                    curH = (curH * bestScale).coerceIn(0.06f, 0.72f)
                }
                if (bestScore >= 0.72f) {
                    val fresh = sampleNormalizedPatch(frame, curCx, curCy, curW, curH, gridN)
                    templatePatch = blendTemplate(templatePatch, fresh, alpha = 0.14f)
                }
            } else {
                velX *= 0.4f
                velY *= 0.4f
                curCx = (curCx + velX).coerceIn(0.04f, 0.96f)
                curCy = (curCy + velY).coerceIn(0.04f, 0.96f)
            }

            out.add(
                TrackSamplePoint(
                    timeOffsetUs = frame.timeOffsetUs,
                    centerX = curCx,
                    centerY = curCy,
                    width = curW,
                    height = curH,
                    confidence = bestScore.coerceIn(0f, 1f)
                )
            )
        }
        return out
    }

    /**
     * Smooths a raw trajectory using a Gaussian-weighted Savitzky–Golay-style kernel,
     * preserving the exact start & end anchor timestamps.
     */
    fun smoothTrajectory(
        points: List<TrackSamplePoint>,
        smoothness: Float
    ): List<TrackSamplePoint> {
        if (points.size <= 2 || smoothness <= 0.05f) return points
        val radius = when {
            smoothness >= 0.75f -> 3
            smoothness >= 0.35f -> 2
            else -> 1
        }
        val mix = smoothness.coerceIn(0f, 1f)
        return points.mapIndexed { i, p ->
            if (i == 0 || i == points.lastIndex) return@mapIndexed p
            var wSum = 0f
            var sx = 0f
            var sy = 0f
            var sw = 0f
            var sh = 0f
            for (k in (i - radius).coerceAtLeast(0)..(i + radius).coerceAtMost(points.lastIndex)) {
                val dist = abs(k - i)
                val weight = (radius + 1 - dist).toFloat()
                val n = points[k]
                sx += n.centerX * weight
                sy += n.centerY * weight
                sw += n.width * weight
                sh += n.height * weight
                wSum += weight
            }
            val inv = 1f / wSum.coerceAtLeast(1e-4f)
            p.copy(
                centerX = p.centerX * (1f - mix) + (sx * inv) * mix,
                centerY = p.centerY * (1f - mix) + (sy * inv) * mix,
                width = p.width * (1f - mix) + (sw * inv) * mix,
                height = p.height * (1f - mix) + (sh * inv) * mix
            )
        }
    }

    /**
     * Ramer–Douglas–Peucker (RDP) trajectory simplification in normalized [0..1] space so baked
     * keyframe curves stay crisp, editable, and jitter-free rather than dumping every frame.
     */
    fun simplifyTrajectoryRdp(
        points: List<TrackSamplePoint>,
        epsilon: Float = 0.008f
    ): List<TrackSamplePoint> {
        if (points.size <= 2) return points
        val first = points.first()
        val last = points.last()
        var maxDist = 0f
        var splitIndex = 0
        for (i in 1 until points.lastIndex) {
            val d = perpendicularDistance(points[i], first, last)
            if (d > maxDist) {
                maxDist = d
                splitIndex = i
            }
        }
        return if (maxDist > epsilon) {
            val left = simplifyTrajectoryRdp(points.subList(0, splitIndex + 1), epsilon)
            val right = simplifyTrajectoryRdp(points.subList(splitIndex, points.size), epsilon)
            left.dropLast(1) + right
        } else {
            listOf(first, last)
        }
    }

    /**
     * Converts simplified target track points into relative transform keyframes (`TRANSLATE_X`,
     * `TRANSLATE_Y`, and optional `SCALE`) anchored cleanly to the layer's initial offset from
     * the target at frame 0 so pinned text/stickers keep the exact offset the creator arranged.
     */
    fun bakeOverlayTrackingKeyframes(
        points: List<TrackSamplePoint>,
        initialTransform: TransformSpec,
        pinPosition: Boolean,
        pinScale: Boolean
    ): List<Keyframe> {
        if (points.isEmpty()) return emptyList()
        val anchor = points.first()
        val baseArea = sqrt((anchor.width * anchor.height).coerceAtLeast(1e-4f))
        val out = mutableListOf<Keyframe>()
        val linear = EasingSpec(type = EasingType.LINEAR, p1x = 0f, p1y = 0f, p2x = 1f, p2y = 1f)
        points.forEach { pt ->
            val dx = pt.centerX - anchor.centerX
            val dy = pt.centerY - anchor.centerY
            if (pinPosition) {
                out.add(
                    Keyframe(
                        id = "kf_trk_x_${UUID.randomUUID().toString().take(8)}",
                        timeOffsetUs = pt.timeOffsetUs.coerceAtLeast(0L),
                        property = KeyframeProperty.TRANSLATE_X,
                        value = (initialTransform.translateX + dx).coerceIn(-0.92f, 0.92f),
                        easing = linear
                    )
                )
                out.add(
                    Keyframe(
                        id = "kf_trk_y_${UUID.randomUUID().toString().take(8)}",
                        timeOffsetUs = pt.timeOffsetUs.coerceAtLeast(0L),
                        property = KeyframeProperty.TRANSLATE_Y,
                        value = (initialTransform.translateY + dy).coerceIn(-0.92f, 0.92f),
                        easing = linear
                    )
                )
            }
            if (pinScale) {
                val curArea = sqrt((pt.width * pt.height).coerceAtLeast(1e-4f))
                val ratio = (curArea / baseArea).coerceIn(0.55f, 1.85f)
                out.add(
                    Keyframe(
                        id = "kf_trk_s_${UUID.randomUUID().toString().take(8)}",
                        timeOffsetUs = pt.timeOffsetUs.coerceAtLeast(0L),
                        property = KeyframeProperty.SCALE,
                        value = (initialTransform.scaleX * ratio).coerceIn(0.25f, 4.0f),
                        easing = linear
                    )
                )
            }
        }
        return out.sortedBy { it.timeOffsetUs }
    }

    /**
     * Converts simplified target track points into [PrivacyBlurKeyframe] entries aligned to a
     * clip's local timeline microsecond axis.
     */
    fun bakePrivacyBlurKeyframes(points: List<TrackSamplePoint>): List<PrivacyBlurKeyframe> {
        return points.map { pt ->
            PrivacyBlurKeyframe(
                timeOffsetUs = pt.timeOffsetUs.coerceAtLeast(0L),
                centerX = pt.centerX.coerceIn(0f, 1f),
                centerY = pt.centerY.coerceIn(0f, 1f),
                width = (pt.width * 1.12f).coerceIn(0.06f, 0.85f),
                height = (pt.height * 1.12f).coerceIn(0.06f, 0.85f)
            )
        }
    }

    // -------------------------------------------------------------------------
    // Offline Clip Samplers + Bundled ML Kit Face Detector
    // -------------------------------------------------------------------------

    suspend fun trackOverlayTargetOnVideoClip(
        context: Context,
        videoClip: EditorClip,
        videoAsset: MediaAsset,
        overlayClip: EditorClip,
        binding: MotionTrackBinding,
        onProgress: (Float) -> Unit = {}
    ): List<Keyframe> = withContext(Dispatchers.Default) {
        val frames = sampleLumaFramesForClip(
            context = context,
            clip = videoClip,
            asset = videoAsset,
            runFaceDetector = binding.mode == TrackingMode.FACE_LOCK,
            sampleCount = 18,
            onProgress = { p -> onProgress(p * 0.72f) }
        )
        if (frames.isEmpty()) return@withContext emptyList()

        val initRect = NormalizedRect(
            left = binding.targetBoxLeft.coerceIn(0f, 0.94f),
            top = binding.targetBoxTop.coerceIn(0f, 0.94f),
            right = binding.targetBoxRight.coerceIn(0.06f, 1f),
            bottom = binding.targetBoxBottom.coerceIn(0.06f, 1f)
        )
        val raw = trackPatchSequence(
            frames = frames,
            initialBox = initRect,
            mode = binding.mode,
            allowScaleAdaptation = binding.pinScale
        )
        onProgress(0.88f)
        val smoothed = smoothTrajectory(raw, binding.smoothness)
        val simplified = simplifyTrajectoryRdp(
            points = smoothed,
            epsilon = if (binding.smoothness > 0.6f) 0.011f else 0.007f
        )

        // Remap video-clip-local timestamps onto overlay-clip-local timeline timestamps
        val remapped = simplified.mapNotNull { pt ->
            val timelineUs = videoClip.timelineStartUs + pt.timeOffsetUs
            val overlayLocalUs = timelineUs - overlayClip.timelineStartUs
            val overlayDur = TimelineEngine.clipDurationUs(overlayClip)
            if (overlayLocalUs < -80_000L || overlayLocalUs > overlayDur + 80_000L) {
                null
            } else {
                pt.copy(timeOffsetUs = overlayLocalUs.coerceIn(0L, overlayDur))
            }
        }.ifEmpty {
            simplified.map { pt ->
                val dur = TimelineEngine.clipDurationUs(overlayClip).coerceAtLeast(1L)
                pt.copy(timeOffsetUs = pt.timeOffsetUs.coerceIn(0L, dur))
            }
        }
        onProgress(1f)
        bakeOverlayTrackingKeyframes(
            points = remapped,
            initialTransform = overlayClip.transform,
            pinPosition = binding.pinPosition,
            pinScale = binding.pinScale
        )
    }

    /**
     * Auto-detects either the primary Face (via ML Kit Face Detection) or primary Subject
     * (via edge-energy visual saliency) at [localUs] so the dedicated Tracking tool can
     * immediately snap its tracking box onto the target in Auto mode.
     */
    suspend fun autoDetectTrackingTargetAtTime(
        context: Context,
        clip: EditorClip,
        asset: MediaAsset,
        localUs: Long,
        targetType: TrackingTargetType
    ): NormalizedRect? = withContext(Dispatchers.Default) {
        val localFile = asset.localPath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
        val faceDetector = if (targetType == TrackingTargetType.FACE) {
            runCatching {
                FaceDetection.getClient(
                    FaceDetectorOptions.Builder()
                        .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                        .setMinFaceSize(0.08f)
                        .build()
                )
            }.getOrNull()
        } else null

        val bmp: Bitmap? = if (asset.mediaType == MediaType.IMAGE) {
            runCatching {
                val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                if (localFile != null) BitmapFactory.decodeFile(localFile.absolutePath, opts)
                else context.contentResolver.openInputStream(Uri.parse(asset.uri))?.use {
                    BitmapFactory.decodeStream(it, null, opts)
                }
            }.getOrNull()
        } else {
            val retriever = MediaMetadataRetriever()
            try {
                if (localFile != null) retriever.setDataSource(localFile.absolutePath)
                else retriever.setDataSource(context, Uri.parse(asset.uri))
                val sourceUs = (clip.sourceStartUs + (localUs.coerceAtLeast(0L) * clip.speed).toLong()).coerceAtLeast(0L)
                retriever.getFrameAtTime(sourceUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: retriever.getFrameAtTime(sourceUs)
            } catch (_: Throwable) {
                null
            } finally {
                runCatching { retriever.release() }
            }
        }

        if (bmp == null) {
            runCatching { faceDetector?.close() }
            return@withContext null
        }

        return@withContext try {
            val detected = if (targetType == TrackingTargetType.FACE && faceDetector != null) {
                detectFacesNormalized(faceDetector, bmp).maxByOrNull { it.width * it.height }
            } else {
                null
            }
            if (detected != null) {
                detected
            } else {
                val targetW = 128
                val targetH = ((bmp.height.toFloat() / bmp.width.coerceAtLeast(1).toFloat()) * targetW)
                    .roundToInt().coerceIn(72, 160)
                val scaled = Bitmap.createScaledBitmap(bmp, targetW, targetH, true)
                val luma = extractLumaArray(scaled)
                if (scaled !== bmp) scaled.recycle()
                estimateSalientRegion(LumaFrame(localUs, targetW, targetH, luma))
            }
        } finally {
            if (!bmp.isRecycled) bmp.recycle()
            runCatching { faceDetector?.close() }
        }
    }

    /**
     * Tracks a Face or Subject on a primary [videoClip] and bakes smooth camera-follow centering
     * keyframes (`TRANSLATE_X`, `TRANSLATE_Y`, and optional headroom `SCALE`) so the tracked subject
     * stays centered throughout playback & export.
     */
    suspend fun trackVideoSubjectFollowKeyframes(
        context: Context,
        videoClip: EditorClip,
        videoAsset: MediaAsset,
        binding: MotionTrackBinding,
        onProgress: (Float) -> Unit = {}
    ): List<Keyframe> = withContext(Dispatchers.Default) {
        val wantsFace = binding.targetType == TrackingTargetType.FACE || binding.mode == TrackingMode.FACE_LOCK
        val frames = sampleLumaFramesForClip(
            context = context,
            clip = videoClip,
            asset = videoAsset,
            runFaceDetector = wantsFace,
            sampleCount = 18,
            onProgress = { p -> onProgress(p * 0.75f) }
        )
        if (frames.isEmpty()) return@withContext emptyList()

        val firstFrame = frames.first()
        val initialBox = if (binding.selectionMode == TrackingSelectionMode.AUTO) {
            when {
                wantsFace -> firstFrame.detectedFaces.maxByOrNull { it.width * it.height }
                    ?: estimateSalientRegion(firstFrame)
                else -> estimateSalientRegion(firstFrame)
                    ?: firstFrame.detectedFaces.maxByOrNull { it.width * it.height }
            } ?: NormalizedRect(
                left = binding.targetBoxLeft.coerceIn(0f, 0.94f),
                top = binding.targetBoxTop.coerceIn(0f, 0.94f),
                right = binding.targetBoxRight.coerceIn(0.06f, 1f),
                bottom = binding.targetBoxBottom.coerceIn(0.06f, 1f)
            )
        } else {
            NormalizedRect(
                left = binding.targetBoxLeft.coerceIn(0f, 0.94f),
                top = binding.targetBoxTop.coerceIn(0f, 0.94f),
                right = binding.targetBoxRight.coerceIn(0.06f, 1f),
                bottom = binding.targetBoxBottom.coerceIn(0.06f, 1f)
            )
        }

        val raw = trackPatchSequence(
            frames = frames,
            initialBox = initialBox,
            mode = if (wantsFace) TrackingMode.FACE_LOCK else TrackingMode.PATCH_2D,
            allowScaleAdaptation = binding.pinScale
        )
        onProgress(0.90f)
        val smoothed = smoothTrajectory(raw, binding.smoothness)
        val simplified = simplifyTrajectoryRdp(
            points = smoothed,
            epsilon = if (binding.smoothness > 0.6f) 0.011f else 0.007f
        )
        onProgress(1f)
        bakeVideoFollowTrackingKeyframes(
            points = simplified,
            initialTransform = videoClip.transform,
            targetType = binding.targetType,
            pinPosition = binding.pinPosition,
            pinScale = binding.pinScale
        )
    }

    fun bakeVideoFollowTrackingKeyframes(
        points: List<TrackSamplePoint>,
        initialTransform: TransformSpec,
        targetType: TrackingTargetType,
        pinPosition: Boolean,
        pinScale: Boolean
    ): List<Keyframe> {
        if (points.isEmpty()) return emptyList()
        val anchor = points.first()
        val baseArea = sqrt((anchor.width * anchor.height).coerceAtLeast(1e-4f))
        val targetAnchorY = if (targetType == TrackingTargetType.FACE) 0.44f else 0.50f
        val followZoom = initialTransform.scaleX.coerceAtLeast(1.18f).coerceAtMost(2.2f)
        val ease = EasingSpec(type = EasingType.EASE_IN_OUT, p1x = 0.35f, p1y = 0f, p2x = 0.65f, p2y = 1f)
        val out = mutableListOf<Keyframe>()
        points.forEach { pt ->
            val curArea = sqrt((pt.width * pt.height).coerceAtLeast(1e-4f))
            val relScale = if (pinScale) (baseArea / curArea).coerceIn(0.88f, 1.35f) else 1f
            val effectiveScale = (followZoom * relScale).coerceIn(1.05f, 2.4f)
            if (pinPosition) {
                val tx = ((0.50f - pt.centerX) * effectiveScale * 0.72f).coerceIn(-0.48f, 0.48f)
                val ty = ((targetAnchorY - pt.centerY) * effectiveScale * 0.72f).coerceIn(-0.48f, 0.48f)
                out.add(
                    Keyframe(
                        id = "kf_ftrk_x_${UUID.randomUUID().toString().take(8)}",
                        timeOffsetUs = pt.timeOffsetUs.coerceAtLeast(0L),
                        property = KeyframeProperty.TRANSLATE_X,
                        value = tx,
                        easing = ease
                    )
                )
                out.add(
                    Keyframe(
                        id = "kf_ftrk_y_${UUID.randomUUID().toString().take(8)}",
                        timeOffsetUs = pt.timeOffsetUs.coerceAtLeast(0L),
                        property = KeyframeProperty.TRANSLATE_Y,
                        value = ty,
                        easing = ease
                    )
                )
            }
            if (pinScale || pinPosition) {
                out.add(
                    Keyframe(
                        id = "kf_ftrk_s_${UUID.randomUUID().toString().take(8)}",
                        timeOffsetUs = pt.timeOffsetUs.coerceAtLeast(0L),
                        property = KeyframeProperty.SCALE,
                        value = effectiveScale,
                        easing = ease
                    )
                )
            }
        }
        return out.sortedBy { it.timeOffsetUs }
    }


    suspend fun trackPrivacyBlurRegionOnClip(
        context: Context,
        clip: EditorClip,
        asset: MediaAsset,
        region: PrivacyBlurRegion,
        onProgress: (Float) -> Unit = {}
    ): List<PrivacyBlurKeyframe> = withContext(Dispatchers.Default) {
        val frames = sampleLumaFramesForClip(
            context = context,
            clip = clip,
            asset = asset,
            runFaceDetector = true,
            sampleCount = 16,
            onProgress = { p -> onProgress(p * 0.78f) }
        )
        if (frames.isEmpty()) return@withContext emptyList()
        val halfW = (region.width * 0.5f).coerceIn(0.03f, 0.45f)
        val halfH = (region.height * 0.5f).coerceIn(0.03f, 0.45f)
        val initialBox = NormalizedRect(
            left = (region.centerX - halfW).coerceIn(0f, 0.94f),
            top = (region.centerY - halfH).coerceIn(0f, 0.94f),
            right = (region.centerX + halfW).coerceIn(0.06f, 1f),
            bottom = (region.centerY + halfH).coerceIn(0.06f, 1f)
        )
        val preferFace = frames.firstOrNull()?.detectedFaces?.any { f ->
            hypot((f.centerX - region.centerX).toDouble(), (f.centerY - region.centerY).toDouble()) < 0.22
        } == true
        val raw = trackPatchSequence(
            frames = frames,
            initialBox = initialBox,
            mode = if (preferFace) TrackingMode.FACE_LOCK else TrackingMode.PATCH_2D,
            allowScaleAdaptation = true
        )
        val smoothed = smoothTrajectory(raw, smoothness = 0.50f)
        val simplified = simplifyTrajectoryRdp(smoothed, epsilon = 0.007f)
        onProgress(1f)
        bakePrivacyBlurKeyframes(simplified)
    }

    suspend fun autoDetectAndTrackFacesForBlur(
        context: Context,
        clip: EditorClip,
        asset: MediaAsset,
        style: PrivacyBlurStyle = PrivacyBlurStyle.MOSAIC,
        onProgress: (Float) -> Unit = {}
    ): List<PrivacyBlurRegion> = withContext(Dispatchers.Default) {
        val frames = sampleLumaFramesForClip(
            context = context,
            clip = clip,
            asset = asset,
            runFaceDetector = true,
            sampleCount = 14,
            onProgress = { p -> onProgress(p * 0.72f) }
        )
        if (frames.isEmpty()) return@withContext emptyList()

        // Seed face candidates from the frame with the most detected faces (usually frame 0 or early frames)
        val seedFrame = frames.maxByOrNull { it.detectedFaces.size }
        val seedFaces = seedFrame?.detectedFaces.orEmpty()
        if (seedFaces.isEmpty()) {
            onProgress(1f)
            return@withContext emptyList()
        }

        val distinctSeeds = mutableListOf<NormalizedRect>()
        seedFaces.sortedByDescending { it.width * it.height }.forEach { face ->
            val overlaps = distinctSeeds.any { existing ->
                hypot((existing.centerX - face.centerX).toDouble(), (existing.centerY - face.centerY).toDouble()) < 0.14
            }
            if (!overlaps && distinctSeeds.size < 4) {
                distinctSeeds.add(face)
            }
        }

        val regions = distinctSeeds.mapIndexed { idx, seedBox ->
            val tracked = trackPatchSequence(
                frames = frames,
                initialBox = seedBox,
                mode = TrackingMode.FACE_LOCK,
                allowScaleAdaptation = true
            )
            val smoothed = smoothTrajectory(tracked, smoothness = 0.52f)
            val simplified = simplifyTrajectoryRdp(smoothed, epsilon = 0.008f)
            val kfs = bakePrivacyBlurKeyframes(simplified)
            val firstKf = kfs.firstOrNull()
            PrivacyBlurRegion(
                id = "blur_${UUID.randomUUID().toString().take(8)}",
                label = "Face ${idx + 1}",
                shape = PrivacyBlurShape.ELLIPSE,
                style = style,
                intensity = 0.76f,
                feather = 0.22f,
                centerX = firstKf?.centerX ?: seedBox.centerX,
                centerY = firstKf?.centerY ?: seedBox.centerY,
                width = firstKf?.width ?: (seedBox.width * 1.15f).coerceIn(0.08f, 0.7f),
                height = firstKf?.height ?: (seedBox.height * 1.15f).coerceIn(0.08f, 0.7f),
                enabled = true,
                keyframes = kfs
            )
        }
        onProgress(1f)
        regions
    }

    /**
     * 1-Tap Smart Auto-Reframe Analyzer powered by [AutoReframeEngine] + ML Kit Face Detection
     * + visual saliency fallback. Bakes clamped `TRANSLATE_X`, `TRANSLATE_Y`, and `SCALE`
     * keyframes onto the selected clip cleanly matching the project's target aspect ratio.
     */
    suspend fun runAutoReframeOnClip(
        context: Context,
        clip: EditorClip,
        asset: MediaAsset,
        targetAspect: AspectRatioPreset,
        targetWidth: Int,
        targetHeight: Int,
        pacing: AutoReframePacing,
        autoReframeEngine: AutoReframeEngine = AutoReframeEngine(),
        onProgress: (Float) -> Unit = {}
    ): AutoReframeResult = withContext(Dispatchers.Default) {
        val clipDurMs = (TimelineEngine.clipDurationUs(clip) / 1_000L).coerceAtLeast(300L)
        val frames = sampleLumaFramesForClip(
            context = context,
            clip = clip,
            asset = asset,
            runFaceDetector = true,
            sampleCount = 14,
            onProgress = { p -> onProgress(p * 0.75f) }
        )

        val observations = mutableListOf<TrackedObjectObservation>()
        var faceHits = 0
        frames.forEachIndexed { idx, frame ->
            val tsMs = (frame.timeOffsetUs / 1_000L).coerceAtLeast(0L)
            val bestBox = frame.detectedFaces.maxByOrNull { it.width * it.height }?.also { faceHits++ }
                ?: estimateSalientRegion(frame)
            if (bestBox != null) {
                observations.add(
                    TrackedObjectObservation(
                        timestampMs = tsMs,
                        detectionId = "obs_$idx",
                        box = bestBox,
                        confidence = if (frame.detectedFaces.isNotEmpty()) 0.92f else 0.58f
                    )
                )
            }
        }

        val srcW = asset.width?.takeIf { it > 0 } ?: 1920
        val srcH = asset.height?.takeIf { it > 0 } ?: 1080
        val srcAspect = (srcW.toFloat() / srcH.toFloat().coerceAtLeast(1f)).coerceIn(0.25f, 4.0f)

        val primaryTrack = if (observations.isNotEmpty()) {
            listOf(
                ObjectTrack(
                    trackId = "primary_subject",
                    assetId = asset.id,
                    kind = if (faceHits > 0) DetectedSubjectKind.FACE else DetectedSubjectKind.SALIENT_REGION,
                    label = if (faceHits > 0) "Face" else "Subject",
                    firstSeenMs = observations.first().timestampMs,
                    lastSeenMs = observations.last().timestampMs,
                    avgConfidence = if (faceHits > 0) 0.9f else 0.6f,
                    visibilityRatio = 1f,
                    motionIntensity = 0.5f,
                    observations = observations
                )
            )
        } else emptyList()

        val bundle = AssetIntelligenceBundle(
            assetId = asset.id,
            probe = MediaProbeReport(
                assetId = asset.id,
                durationMs = clipDurMs,
                width = srcW,
                height = srcH,
                frameRate = 30f,
                isVariableFrameRate = false,
                videoCodec = "h264",
                audioCodec = null,
                audioAvailable = false,
                rotationDegrees = 0,
                aspectRatio = srcAspect,
                bitrateBps = 4_000_000L
            ),
            scenes = emptyList(),
            audio = null,
            transcript = null,
            tracks = primaryTrack,
            visualQuality = VisualQualitySummary(
                assetId = asset.id,
                sharpness = 0.7f,
                exposure = 0.6f,
                contrast = 0.5f,
                compositionScore = 0.7f,
                motionIntensity = 0.4f,
                cameraMotionScore = 0.3f,
                dominantSubjectBox = observations.firstOrNull()?.box
            )
        )

        val reframeW = if (targetAspect == AspectRatioPreset.CUSTOM) targetWidth.coerceAtLeast(1) else targetAspect.width
        val reframeH = if (targetAspect == AspectRatioPreset.CUSTOM) targetHeight.coerceAtLeast(1) else targetAspect.height
        val cropPath = autoReframeEngine.computeDetailedCropPath(
            bundle = bundle,
            startMs = 0L,
            endMs = clipDurMs,
            options = ReframeOptions(
                targetAspectWidth = reframeW,
                targetAspectHeight = reframeH,
                mode = if (faceHits > 0) ReframeMode.FACE_CENTERED else ReframeMode.PERSON_CENTERED,
                smoothingAlpha = pacing.smoothingAlpha,
                deadZoneFraction = pacing.deadZoneFraction,
                sampleIntervalMs = (clipDurMs / 16L).coerceIn(120L, 450L)
            )
        )
        onProgress(0.92f)

        val ease = EasingSpec(type = EasingType.EASE_IN_OUT, p1x = 0.35f, p1y = 0f, p2x = 0.65f, p2y = 1f)
        val specs = cropPath.map { kf ->
            kf.timestampMs * 1_000L to autoReframeEngine.cropToTransformSpec(kf.cropBox, clip.transform)
        }
        val firstSpec = specs.firstOrNull()?.second ?: clip.transform
        val keyframes = mutableListOf<Keyframe>()
        specs.forEach { (timeUs, spec) ->
            keyframes.add(
                Keyframe(
                    id = "kf_ar_x_${UUID.randomUUID().toString().take(8)}",
                    timeOffsetUs = timeUs,
                    property = KeyframeProperty.TRANSLATE_X,
                    value = spec.translateX.coerceIn(-0.88f, 0.88f),
                    easing = ease
                )
            )
            keyframes.add(
                Keyframe(
                    id = "kf_ar_y_${UUID.randomUUID().toString().take(8)}",
                    timeOffsetUs = timeUs,
                    property = KeyframeProperty.TRANSLATE_Y,
                    value = spec.translateY.coerceIn(-0.88f, 0.88f),
                    easing = ease
                )
            )
            keyframes.add(
                Keyframe(
                    id = "kf_ar_s_${UUID.randomUUID().toString().take(8)}",
                    timeOffsetUs = timeUs,
                    property = KeyframeProperty.SCALE,
                    value = spec.scaleX.coerceIn(1.0f, 2.8f),
                    easing = ease
                )
            )
        }
        onProgress(1f)
        AutoReframeResult(
            baseTransform = firstSpec,
            keyframes = keyframes.sortedBy { it.timeOffsetUs },
            detectedFacesCount = faceHits
        )
    }

    // -------------------------------------------------------------------------
    // Internal Frame Decoding, ML Kit Face Detection & ZNCC Math
    // -------------------------------------------------------------------------

    private suspend fun sampleLumaFramesForClip(
        context: Context,
        clip: EditorClip,
        asset: MediaAsset,
        runFaceDetector: Boolean,
        sampleCount: Int,
        onProgress: (Float) -> Unit
    ): List<LumaFrame> {
        val localDurUs = TimelineEngine.clipDurationUs(clip).coerceAtLeast(100_000L)
        val localFile = asset.localPath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
        val faceDetector = if (runFaceDetector) {
            runCatching {
                FaceDetection.getClient(
                    FaceDetectorOptions.Builder()
                        .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                        .setMinFaceSize(0.08f)
                        .build()
                )
            }.getOrNull()
        } else null

        if (asset.mediaType == MediaType.IMAGE) {
            val bmp = runCatching {
                val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                if (localFile != null) BitmapFactory.decodeFile(localFile.absolutePath, opts)
                else context.contentResolver.openInputStream(Uri.parse(asset.uri))?.use {
                    BitmapFactory.decodeStream(it, null, opts)
                }
            }.getOrNull() ?: return emptyList()
            val frame = try {
                val scaled = Bitmap.createScaledBitmap(bmp, 160, 160, true)
                val faces = if (faceDetector != null) detectFacesNormalized(faceDetector, bmp) else emptyList()
                val luma = extractLumaArray(scaled)
                if (scaled !== bmp) scaled.recycle()
                LumaFrame(0L, 160, 160, luma, faces)
            } finally {
                bmp.recycle()
                runCatching { faceDetector?.close() }
            }
            onProgress(1f)
            return listOf(frame)
        }

        val retriever = MediaMetadataRetriever()
        val out = mutableListOf<LumaFrame>()
        try {
            if (localFile != null) {
                retriever.setDataSource(localFile.absolutePath)
            } else {
                retriever.setDataSource(context, Uri.parse(asset.uri))
            }
            val count = sampleCount.coerceIn(4, 24)
            for (i in 0 until count) {
                val frac = if (count <= 1) 0f else i.toFloat() / (count - 1).toFloat()
                val localUs = (localDurUs * frac).toLong().coerceIn(0L, localDurUs)
                val sourceUs = (clip.sourceStartUs + (localUs * clip.speed).toLong()).coerceAtLeast(0L)
                val bmp = retriever.getFrameAtTime(sourceUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: retriever.getFrameAtTime(sourceUs)
                if (bmp != null) {
                    try {
                        val faces = if (faceDetector != null) detectFacesNormalized(faceDetector, bmp) else emptyList()
                        val targetW = 128
                        val targetH = ((bmp.height.toFloat() / bmp.width.coerceAtLeast(1).toFloat()) * targetW)
                            .roundToInt().coerceIn(72, 160)
                        val scaled = Bitmap.createScaledBitmap(bmp, targetW, targetH, true)
                        val luma = extractLumaArray(scaled)
                        if (scaled !== bmp) scaled.recycle()
                        out.add(LumaFrame(localUs, targetW, targetH, luma, faces))
                    } finally {
                        bmp.recycle()
                    }
                }
                onProgress((i + 1).toFloat() / count.toFloat())
            }
        } catch (_: Throwable) {
            // Gracefully return any already-decoded frames
        } finally {
            runCatching { retriever.release() }
            runCatching { faceDetector?.close() }
        }
        return out
    }

    private suspend fun detectFacesNormalized(
        detector: com.google.mlkit.vision.face.FaceDetector,
        bitmap: Bitmap
    ): List<NormalizedRect> = suspendCancellableCoroutine { cont ->
        val w = bitmap.width.coerceAtLeast(1).toFloat()
        val h = bitmap.height.coerceAtLeast(1).toFloat()
        val image = InputImage.fromBitmap(bitmap, 0)
        detector.process(image)
            .addOnSuccessListener { faces ->
                if (!cont.isActive) return@addOnSuccessListener
                val rects = faces.map { face ->
                    val b = face.boundingBox
                    NormalizedRect(
                        left = (b.left / w).coerceIn(0f, 0.95f),
                        top = (b.top / h).coerceIn(0f, 0.95f),
                        right = (b.right / w).coerceIn(0.05f, 1f),
                        bottom = (b.bottom / h).coerceIn(0.05f, 1f)
                    )
                }
                cont.resume(rects)
            }
            .addOnFailureListener {
                if (cont.isActive) cont.resume(emptyList())
            }
    }

    private fun extractLumaArray(bmp: Bitmap): FloatArray {
        val w = bmp.width
        val h = bmp.height
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, 0, 0, w, h)
        val out = FloatArray(w * h)
        for (i in px.indices) {
            val c = px[i]
            val r = (c ushr 16) and 0xFF
            val g = (c ushr 8) and 0xFF
            val b = c and 0xFF
            out[i] = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
        }
        return out
    }

    private fun estimateSalientRegion(frame: LumaFrame): NormalizedRect? {
        val w = frame.width
        val h = frame.height
        if (w < 8 || h < 8 || frame.luma.size < w * h) return null
        var sumW = 0f
        var sumX = 0f
        var sumY = 0f
        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val gx = abs(frame.luma[row + x + 1] - frame.luma[row + x - 1])
                val gy = abs(frame.luma[row + w + x] - frame.luma[row - w + x])
                val edge = gx + gy
                val centerBias = 1f - 0.35f * (abs(x.toFloat() / w - 0.5f) + abs(y.toFloat() / h - 0.5f))
                val weight = edge * centerBias
                sumW += weight
                sumX += (x.toFloat() / w) * weight
                sumY += (y.toFloat() / h) * weight
            }
        }
        if (sumW < 1e-3f) return NormalizedRect(0.25f, 0.25f, 0.75f, 0.75f)
        val cx = (sumX / sumW).coerceIn(0.18f, 0.82f)
        val cy = (sumY / sumW).coerceIn(0.18f, 0.82f)
        return NormalizedRect(
            left = (cx - 0.18f).coerceIn(0f, 0.8f),
            top = (cy - 0.22f).coerceIn(0f, 0.8f),
            right = (cx + 0.18f).coerceIn(0.2f, 1f),
            bottom = (cy + 0.22f).coerceIn(0.2f, 1f)
        )
    }

    private fun sampleNormalizedPatch(
        frame: LumaFrame,
        centerX: Float,
        centerY: Float,
        boxW: Float,
        boxH: Float,
        gridN: Int
    ): FloatArray {
        val out = FloatArray(gridN * gridN)
        val startU = centerX - boxW * 0.5f
        val startV = centerY - boxH * 0.5f
        val w = frame.width
        val h = frame.height
        for (gy in 0 until gridN) {
            val v = (startV + (gy + 0.5f) / gridN * boxH).coerceIn(0f, 0.999f)
            val py = (v * (h - 1)).coerceIn(0f, (h - 1.001f).coerceAtLeast(0f))
            val y0 = py.toInt().coerceIn(0, h - 1)
            val y1 = (y0 + 1).coerceAtMost(h - 1)
            val fy = py - y0
            for (gx in 0 until gridN) {
                val u = (startU + (gx + 0.5f) / gridN * boxW).coerceIn(0f, 0.999f)
                val px = (u * (w - 1)).coerceIn(0f, (w - 1.001f).coerceAtLeast(0f))
                val x0 = px.toInt().coerceIn(0, w - 1)
                val x1 = (x0 + 1).coerceAtMost(w - 1)
                val fx = px - x0
                val v00 = frame.luma[y0 * w + x0]
                val v10 = frame.luma[y0 * w + x1]
                val v01 = frame.luma[y1 * w + x0]
                val v11 = frame.luma[y1 * w + x1]
                val top = v00 + (v10 - v00) * fx
                val bot = v01 + (v11 - v01) * fx
                out[gy * gridN + gx] = top + (bot - top) * fy
            }
        }
        return out
    }

    fun computeZncc(a: FloatArray, b: FloatArray): Float {
        if (a.size != b.size || a.isEmpty()) return 0f
        var meanA = 0f
        var meanB = 0f
        for (i in a.indices) {
            meanA += a[i]
            meanB += b[i]
        }
        meanA /= a.size
        meanB /= b.size
        var num = 0f
        var denA = 0f
        var denB = 0f
        for (i in a.indices) {
            val da = a[i] - meanA
            val db = b[i] - meanB
            num += da * db
            denA += da * da
            denB += db * db
        }
        val denom = sqrt((denA * denB).toDouble()).toFloat()
        if (denom < 1e-6f) return 0f
        return (num / denom).coerceIn(-1f, 1f)
    }

    private fun blendTemplate(old: FloatArray, fresh: FloatArray, alpha: Float): FloatArray {
        val inv = 1f - alpha
        return FloatArray(old.size) { i -> old[i] * inv + fresh[i] * alpha }
    }

    private fun perpendicularDistance(
        pt: TrackSamplePoint,
        start: TrackSamplePoint,
        end: TrackSamplePoint
    ): Float {
        val dx = end.centerX - start.centerX
        val dy = end.centerY - start.centerY
        val mag = hypot(dx.toDouble(), dy.toDouble()).toFloat()
        if (mag < 1e-5f) {
            return hypot((pt.centerX - start.centerX).toDouble(), (pt.centerY - start.centerY).toDouble()).toFloat()
        }
        val num = abs(dy * pt.centerX - dx * pt.centerY + end.centerX * start.centerY - end.centerY * start.centerX)
        return num / mag
    }
}

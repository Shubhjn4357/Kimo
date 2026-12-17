package com.kimo.feature.camera.data.recording

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.ChannelMixingAudioProcessor
import androidx.media3.common.audio.ChannelMixingMatrix
import androidx.media3.common.audio.SpeedProvider
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.common.C
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.transformer.Transformer
import com.kimo.core.audio.DeepFilterAudioProcessor
import com.kimo.core.audio.KimoSpeechAudioProcessor
import com.kimo.core.audio.StudioAudioCleanupChainFactory
import com.kimo.core.filesystem.AppPrivateStorageLayout
import com.kimo.core.media.NativeGallerySaver
import com.kimo.core.model.AspectRatioPreset
import com.kimo.core.model.AudioEnhancementSpec
import com.kimo.core.model.CreationMode
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.EditorTrack
import com.kimo.core.model.ExportResolution
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import com.kimo.core.model.NoiseCleanPreset
import com.kimo.core.model.TextOverlayMotion
import com.kimo.core.model.TextOverlayStyleSpec
import com.kimo.core.model.TrackType
import com.kimo.core.model.VoiceCharacterPreset
import com.kimo.core.storage.ProjectRepository
import com.kimo.feature.camera.domain.model.CameraCaptureMode
import com.kimo.feature.camera.domain.model.CameraAudioMixMode
import com.kimo.feature.camera.domain.model.CameraEffectKind
import com.kimo.feature.camera.domain.model.CameraEffectSpec
import com.kimo.feature.camera.domain.model.CameraFilterCatalog
import com.kimo.feature.camera.domain.model.CameraFilterPreset
import com.kimo.feature.camera.domain.model.CameraFrameCustomization
import com.kimo.feature.camera.domain.model.CameraLensFacing
import com.kimo.feature.camera.domain.model.CameraMicSource
import com.kimo.feature.camera.domain.model.CameraMusicConfig
import com.kimo.feature.camera.domain.model.CameraQualityConfig
import com.kimo.feature.camera.domain.model.CameraResolution
import com.kimo.feature.camera.domain.model.CameraSpeedMode
import com.kimo.feature.camera.domain.model.GreenScreenConfig
import com.kimo.feature.camera.domain.model.MultiPanelState
import com.kimo.feature.camera.domain.model.RecordedTake
import com.kimo.feature.camera.domain.model.RetouchConfig
import com.kimo.feature.camera.domain.model.StudioPortraitMode
import com.kimo.feature.camera.domain.model.TitleCardSpec
import com.kimo.feature.camera.effects.CameraFrameVideoOverlay
import com.kimo.feature.camera.effects.CameraLookRetouchGlEffect
import com.kimo.feature.camera.effects.CameraVisualPreviewHelper
import com.kimo.feature.camera.effects.ChromaKeyGlEffect
import com.kimo.feature.camera.effects.DualCameraAudioMixProcessor
import com.kimo.feature.camera.effects.HorizonLockGlEffect
import com.kimo.feature.camera.effects.MultiPanelVideoGlEffect
import com.kimo.feature.camera.sensors.CameraLiveStampData
import com.kimo.feature.camera.sensors.HorizonRollTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID
import kotlin.coroutines.resume

/**
 * Processes raw CameraX recordings via Media3 Transformer when GPU Green Screen,
 * Filters/Retouch, Speed (0.25x..3x), or explicit Mic + Music audio mixing are active,
 * extracts metadata + thumbnails, and integrates takes cleanly into ProjectRepository.
 */
class CameraRecordingProcessor(
    private val context: Context,
    private val storageLayout: AppPrivateStorageLayout,
    private val projectRepository: ProjectRepository
) {
    fun recordingsDirectory(): File {
        return File(context.filesDir, "kimo_camera_recordings").apply { mkdirs() }
    }

    fun createNewRawRecordingFile(): File {
        return File(recordingsDirectory(), "raw_take_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.mp4")
    }

    @OptIn(UnstableApi::class)
    suspend fun finalizeRecordingTake(
        rawFile: File,
        lensFacing: CameraLensFacing,
        quality: CameraQualityConfig,
        speedMode: CameraSpeedMode,
        filter: CameraFilterPreset,
        filterIntensity: Float,
        retouch: RetouchConfig,
        effect: CameraEffectSpec,
        greenScreen: GreenScreenConfig,
        music: CameraMusicConfig,
        horizonRollTrack: HorizonRollTrack? = null,
        alreadyGpuBaked: Boolean = false,
        horizonAlreadyGpuBaked: Boolean = alreadyGpuBaked,
        markersMs: List<Long> = emptyList(),
        multiPanelState: MultiPanelState? = null,
        frozenSlotBitmaps: Map<Int, Bitmap> = emptyMap(),
        activeFrame: CameraFrameCustomization? = null,
        liveStampData: CameraLiveStampData? = null,
        exifSummary: String = "24mm · f/1.8",
        recordingStartEpochMs: Long = System.currentTimeMillis()
    ): RecordedTake = withContext(Dispatchers.IO) {
        val needsHorizonLock = !horizonAlreadyGpuBaked &&
            quality.horizontalLockEnabled &&
            horizonRollTrack?.hasMeaningfulMotion() == true
        val needsSpeedChange = kotlin.math.abs(speedMode.multiplier - 1.0f) > 0.01f
        val needsMultiPanelBake = multiPanelState != null
        val needsFrameOverlayBake = activeFrame?.isActive == true
        val needsDualAudioMix = multiPanelState != null &&
            kotlin.math.abs(multiPanelState.audioMixBalance - 0.5f) > 0.04f
        val needsVideoTransform = needsSpeedChange || needsHorizonLock || needsMultiPanelBake || needsFrameOverlayBake || (
            !alreadyGpuBaked && (
                greenScreen.enabled ||
                    (filter.id != CameraFilterCatalog.NONE.id && filterIntensity > 0.01f) ||
                    !retouch.isDefault ||
                    (effect.enabled && effect.kind != CameraEffectKind.NONE)
                )
            )

        val hasMusicFile = music.enabled && !music.localPath.isNullOrBlank() && File(music.localPath).exists()
        val needsAudioMix = hasMusicFile && !music.preserveSeparateAudioTrack
        val needsAudioMute = music.enabled && music.mixMode == CameraAudioMixMode.MUSIC_ONLY
        val needsVoiceIsolation = shouldBakeVoiceIsolation(quality, music)

        val finalFile = if (needsVideoTransform || needsAudioMix || needsAudioMute || needsDualAudioMix || needsVoiceIsolation) {
            val processedFile = File(recordingsDirectory(), "take_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.mp4")
            val success = runMedia3Bake(
                inputVideo = rawFile,
                outputVideo = processedFile,
                quality = quality,
                speedMode = speedMode,
                filter = filter,
                filterIntensity = filterIntensity,
                retouch = retouch,
                effect = effect,
                greenScreen = greenScreen,
                music = music,
                bakeMusicIntoTake = needsAudioMix,
                horizonRollTrack = if (needsHorizonLock) horizonRollTrack else null,
                multiPanelState = multiPanelState,
                frozenSlotBitmaps = frozenSlotBitmaps,
                activeFrame = activeFrame?.takeIf { it.isActive },
                liveStampData = liveStampData,
                exifSummary = exifSummary,
                recordingStartEpochMs = recordingStartEpochMs
            )
            if (success && processedFile.exists() && processedFile.length() > 8_192L) {
                runCatching { rawFile.delete() }
                processedFile
            } else {
                runCatching { processedFile.delete() }
                rawFile
            }
        } else {
            rawFile
        }

        val savedGalleryUri = if (quality.saveToGalleryCopy) {
            NativeGallerySaver.saveVideoToGallery(context, finalFile).uri?.toString()
        } else null

        val probe = probeMetadataAndGenerateThumbnail(finalFile)
        RecordedTake(
            id = "take_${UUID.randomUUID().toString().take(8)}",
            filePath = finalFile.absolutePath,
            rawAudioPath = if (hasMusicFile && music.preserveSeparateAudioTrack) music.localPath else null,
            thumbnailPath = probe.thumbnailPath,
            durationMs = probe.durationMs,
            width = probe.width,
            height = probe.height,
            fps = quality.fps,
            speedMultiplier = speedMode.multiplier,
            filterId = filter.id.takeIf { it != CameraFilterCatalog.NONE.id },
            hasGreenScreen = greenScreen.enabled,
            musicTitle = music.title.takeIf { music.enabled && it.isNotBlank() },
            musicPath = music.localPath.takeIf { hasMusicFile },
            musicVolume = music.volume,
            preserveSeparateAudioTrack = music.preserveSeparateAudioTrack,
            fileSizeBytes = finalFile.length(),
            lensFacing = lensFacing,
            createdAtMs = System.currentTimeMillis(),
            galleryUri = savedGalleryUri,
            markersMs = markersMs
        )
    }

    suspend fun applyCameraLookToPhotoFile(
        photoFile: File,
        captureMode: CameraCaptureMode,
        studioMode: StudioPortraitMode,
        studioBlurIntensity: Float,
        studioCutoutBackdropHex: Long = 0xFF1A2436L,
        studioStageWhiteBackdrop: Boolean = false,
        filter: CameraFilterPreset,
        filterIntensity: Float,
        retouch: RetouchConfig,
        photographicStyle: com.kimo.feature.camera.domain.model.PhotographicStylePadConfig = com.kimo.feature.camera.domain.model.PhotographicStylePadConfig(),
        proLogEnabled: Boolean = false,
        anamorphicFactor: Float = 1.0f,
        manualWbKelvin: Int? = null,
        cineMistIntensity: Float = 0f,
        focusNormX: Float = 0.5f,
        focusNormY: Float = 0.46f,
        liveGlProcessor: com.kimo.feature.camera.effects.CameraLiveGlSurfaceProcessor? = null
    ) = withContext(Dispatchers.IO) {
        val hasFilter = filter.id != CameraFilterCatalog.NONE.id && filterIntensity > 0.02f
        val hasStudio = captureMode.isPortraitOrStudio ||
            (captureMode.usesDslrApertureBlur && studioBlurIntensity > 0.01f)
        val hasStyle = photographicStyle.isActive
        val hasActiveLut = liveGlProcessor?.hasActive3dLutForPhotoCapture() == true
        val hasAnamorphic = anamorphicFactor > 1.01f
        val hasManualWb = manualWbKelvin != null
        val hasCineMist = cineMistIntensity > 0.01f
        val needsLookGrade = hasFilter || !retouch.isDefault || hasStudio || hasStyle ||
            hasActiveLut || proLogEnabled || hasAnamorphic || hasManualWb || hasCineMist
        runCatching {
            val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
            val maxEdge = if (activityManager?.isLowRamDevice == true) 2560 else 4096

            // Preserve EXIF camera metadata & orientation so Portrait bokeh/anchor coordinates match upright image
            val srcExif = runCatching { androidx.exifinterface.media.ExifInterface(photoFile.absolutePath) }.getOrNull()
            val exifOrientation = srcExif?.getAttributeInt(
                androidx.exifinterface.media.ExifInterface.TAG_ORIENTATION,
                androidx.exifinterface.media.ExifInterface.ORIENTATION_NORMAL
            ) ?: androidx.exifinterface.media.ExifInterface.ORIENTATION_NORMAL
            val preservedTags = listOf(
                androidx.exifinterface.media.ExifInterface.TAG_MAKE,
                androidx.exifinterface.media.ExifInterface.TAG_MODEL,
                androidx.exifinterface.media.ExifInterface.TAG_DATETIME,
                androidx.exifinterface.media.ExifInterface.TAG_DATETIME_ORIGINAL,
                androidx.exifinterface.media.ExifInterface.TAG_EXPOSURE_TIME,
                androidx.exifinterface.media.ExifInterface.TAG_F_NUMBER,
                androidx.exifinterface.media.ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
                androidx.exifinterface.media.ExifInterface.TAG_FOCAL_LENGTH,
                androidx.exifinterface.media.ExifInterface.TAG_WHITE_BALANCE
            ).mapNotNull { tag -> srcExif?.getAttribute(tag)?.let { tag to it } }

            val boundsOpts = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeFile(photoFile.absolutePath, boundsOpts)
            val rawW = boundsOpts.outWidth
            val rawH = boundsOpts.outHeight
            if (rawW <= 0 || rawH <= 0) return@withContext

            var sampleSize = 1
            while (maxOf(rawW, rawH) / sampleSize > maxEdge) {
                sampleSize *= 2
            }
            val decodeOpts = android.graphics.BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = android.graphics.BitmapFactory.decodeFile(photoFile.absolutePath, decodeOpts) ?: return@withContext
            // Preserve Android 14+ (API 34+) Ultra HDR Gainmap across EXIF rotation & GPU/CPU look baking
            val preservedGainmap = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE && decoded.hasGainmap()) {
                runCatching {
                    val gm = decoded.gainmap
                    if (gm != null) {
                        val orientedGmBmp = applyExifOrientationToBitmap(gm.gainmapContents, exifOrientation)
                        android.graphics.Gainmap(gm, orientedGmBmp)
                    } else null
                }.getOrNull()
            } else null
            val orientedSrc = applyExifOrientationToBitmap(decoded, exifOrientation)
            if (orientedSrc !== decoded && !decoded.isRecycled) decoded.recycle()

            // Software Sensor Super-Resolution Upscale: lift low-res/secondary sensor frames up to crisp 2560px ceiling
            val minTargetLongEdge = if (activityManager?.isLowRamDevice == true) 1920 else 2560
            val curLongEdge = maxOf(orientedSrc.width, orientedSrc.height)
            val src = if (curLongEdge in 320 until minTargetLongEdge) {
                val scaleFactor = (minTargetLongEdge.toFloat() / curLongEdge.toFloat()).coerceAtMost(2.0f)
                val upW = (orientedSrc.width * scaleFactor).toInt().coerceAtLeast(orientedSrc.width)
                val upH = (orientedSrc.height * scaleFactor).toInt().coerceAtLeast(orientedSrc.height)
                runCatching {
                    Bitmap.createScaledBitmap(orientedSrc, upW, upH, true).also {
                        if (it !== orientedSrc && !orientedSrc.isRecycled) orientedSrc.recycle()
                    }
                }.getOrDefault(orientedSrc)
            } else {
                orientedSrc
            }

            var gpuOut: Bitmap? = null
            var cpuOut: Bitmap? = null
            try {
                val baseSpec = com.kimo.design.components.combineCameraLookGradeSpec(
                    filter = filter,
                    filterIntensity = filterIntensity,
                    retouch = retouch,
                    effect = CameraEffectSpec()
                )
                val mergedSpec = if (!hasStudio) {
                    baseSpec
                } else {
                    val b = baseSpec ?: com.kimo.core.model.ColorGradeSpec(enabled = true)
                    b.copy(
                        enabled = true,
                        saturation = if (studioMode.monochrome) -1f else b.saturation,
                        contrast = (b.contrast + studioMode.contrastBoost).coerceIn(-0.6f, 0.9f),
                        exposure = (b.exposure + if (studioMode.highKey) 0.14f else 0f).coerceIn(-1.2f, 1.2f),
                        temperature = (b.temperature + studioMode.warmth).coerceIn(-0.8f, 0.8f)
                    )
                }

                val gpuParams = com.kimo.feature.camera.effects.LiveCameraRenderParams.fromCameraState(
                    activeGrade = mergedSpec,
                    activeFilter = filter,
                    filterIntensity = filterIntensity,
                    photographicStyle = photographicStyle,
                    retouch = retouch,
                    activeEffect = CameraEffectSpec(),
                    captureMode = captureMode,
                    studioPortraitMode = studioMode,
                    studioBlurIntensity = studioBlurIntensity,
                    studioCutoutBackdropHex = studioCutoutBackdropHex,
                    studioStageWhiteBackdrop = studioStageWhiteBackdrop,
                    greenScreen = GreenScreenConfig(enabled = false),
                    useNeuralPersonCutout = false,
                    proLogEnabled = proLogEnabled,
                    anamorphicFactor = anamorphicFactor,
                    manualWbKelvin = manualWbKelvin,
                    cineMistIntensity = cineMistIntensity
                )
                val stillMask = if (hasStudio) {
                    com.kimo.feature.camera.effects.StageLightMaskAnalyzer.segmentBitmapMask(
                        source = src,
                        allowNonHumanDepth = true,
                        focusNormX = focusNormX,
                        focusNormY = focusNormY
                    )
                } else null
                gpuOut = if (needsLookGrade && liveGlProcessor != null) {
                    liveGlProcessor.renderBitmapWithCurrentLook(
                        source = src,
                        maxEdge = maxEdge,
                        paramsOverride = gpuParams,
                        subjectMaskBytes = stillMask?.maskBytes,
                        subjectMaskWidth = stillMask?.width ?: 0,
                        subjectMaskHeight = stillMask?.height ?: 0
                    )
                } else null

                val finalBmp = gpuOut ?: run {
                    val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888).also { cpuOut = it }
                    val canvas = android.graphics.Canvas(out)
                    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG)

                    val cpuSpec = if (!hasStyle) {
                        mergedSpec
                    } else {
                        val b = mergedSpec ?: com.kimo.core.model.ColorGradeSpec(enabled = true)
                        val styleDampen = 1f - (photographicStyle.skinProtection * 0.25f)
                        b.copy(
                            enabled = true,
                            exposure = (b.exposure + photographicStyle.tone * 0.36f).coerceIn(-1.2f, 1.2f),
                            contrast = (b.contrast - photographicStyle.tone * 0.18f).coerceIn(-0.6f, 0.9f),
                            saturation = (b.saturation + photographicStyle.color * 0.72f * styleDampen).coerceIn(-1f, 1f),
                            temperature = (b.temperature + photographicStyle.color * 0.24f * styleDampen).coerceIn(-0.8f, 0.8f)
                        )
                    }
                    if (cpuSpec != null) {
                        val matrix = com.kimo.core.color.ColorGradingEngine.computeColorMatrixArray(cpuSpec)
                        paint.colorFilter = android.graphics.ColorMatrixColorFilter(matrix)
                    }
                    canvas.drawBitmap(src, 0f, 0f, paint)

                    // True CPU depth-masked DSLR optical bokeh & Studio lighting composite when GPU path is inactive
                    if (hasStudio && stillMask != null && studioBlurIntensity > 0.02f) {
                        applyCpuDepthBokehAndStudioLighting(
                            target = out,
                            mask = stillMask,
                            studioMode = studioMode,
                            blurIntensity = studioBlurIntensity,
                            cutoutBackdropHex = studioCutoutBackdropHex,
                            stageWhiteBackdrop = studioStageWhiteBackdrop
                        )
                    }
                    out
                }

                // Software Optical Micro-Contrast & Edge Detail Mapping Pass (luminance-only sharpening + highlight roll-off)
                if (!proLogEnabled) {
                    applySoftwareSensorDetailMapping(
                        bitmap = finalBmp,
                        sharpnessStrength = if (hasStudio) 0.24f else 0.30f
                    )
                }

                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE && preservedGainmap != null) {
                    runCatching { finalBmp.gainmap = preservedGainmap }
                }

                FileOutputStream(photoFile).use { fos ->
                    finalBmp.compress(Bitmap.CompressFormat.JPEG, 100, fos)
                }
                runCatching {
                    val dstExif = androidx.exifinterface.media.ExifInterface(photoFile.absolutePath)
                    preservedTags.forEach { (k, v) -> dstExif.setAttribute(k, v) }
                    dstExif.setAttribute(
                        androidx.exifinterface.media.ExifInterface.TAG_ORIENTATION,
                        androidx.exifinterface.media.ExifInterface.ORIENTATION_NORMAL.toString()
                    )
                    dstExif.saveAttributes()
                }
            } finally {
                if (!src.isRecycled) src.recycle()
                gpuOut?.takeIf { !it.isRecycled }?.recycle()
                cpuOut?.takeIf { !it.isRecycled }?.recycle()
            }
        }
    }

    /**
     * Depth-masked CPU optical bokeh & Studio lighting fallback so Portrait & Studio captures
     * always keep the foreground subject tack-sharp over a smooth depth-ramped bokeh background.
     */
    private fun applyCpuDepthBokehAndStudioLighting(
        target: Bitmap,
        mask: com.kimo.feature.camera.effects.StageLightMaskAnalyzer.StillMaskResult,
        studioMode: StudioPortraitMode,
        blurIntensity: Float,
        cutoutBackdropHex: Long,
        stageWhiteBackdrop: Boolean
    ) {
        val w = target.width
        val h = target.height
        if (w < 16 || h < 16 || mask.width < 4 || mask.height < 4) return

        // Downscale -> upscale 2-pass pyramidal optical blur (fast, creamy circular CoC with zero blockiness)
        val downDiv = (3.5f + blurIntensity * 11.5f).coerceIn(3f, 16f)
        val smallW = (w / downDiv).toInt().coerceAtLeast(24)
        val smallH = (h / downDiv).toInt().coerceAtLeast(24)
        val midW = ((w + smallW) / 2).coerceAtLeast(smallW)
        val midH = ((h + smallH) / 2).coerceAtLeast(smallH)
        val smallBmp = Bitmap.createScaledBitmap(target, smallW, smallH, true)
        val midBmp = Bitmap.createScaledBitmap(smallBmp, midW, midH, true)
        val blurredBg = Bitmap.createScaledBitmap(midBmp, w, h, true)
        smallBmp.recycle()
        midBmp.recycle()

        try {
            val fgRow = IntArray(w)
            val bgRow = IntArray(w)
            val mw = mask.width
            val mh = mask.height
            val mBytes = mask.maskBytes
            val channels = mask.channels.coerceAtLeast(2)
            val useCutout = studioMode == StudioPortraitMode.STUDIO_CUTOUT
            val useStage = studioMode.stageBlackBackdrop
            val useColorPop = studioMode == StudioPortraitMode.COLOR_POP
            val bgSolidR = if (useStage) (if (stageWhiteBackdrop) 248 else 8) else ((cutoutBackdropHex shr 16) and 0xFF).toInt()
            val bgSolidG = if (useStage) (if (stageWhiteBackdrop) 248 else 8) else ((cutoutBackdropHex shr 8) and 0xFF).toInt()
            val bgSolidB = if (useStage) (if (stageWhiteBackdrop) 248 else 10) else (cutoutBackdropHex and 0xFF).toInt()

            for (y in 0 until h) {
                target.getPixels(fgRow, 0, w, 0, y, w, 1)
                blurredBg.getPixels(bgRow, 0, w, 0, y, w, 1)
                val my = ((y.toFloat() / (h - 1).coerceAtLeast(1)) * (mh - 1)).toInt().coerceIn(0, mh - 1)
                val maskRowOffset = my * mw
                for (x in 0 until w) {
                    val mx = ((x.toFloat() / (w - 1).coerceAtLeast(1)) * (mw - 1)).toInt().coerceIn(0, mw - 1)
                    val mIdx = (maskRowOffset + mx) * channels
                    val conf = (mBytes[mIdx].toInt() and 0xFF) / 255f
                    val depthZ = (mBytes[mIdx + 1].toInt() and 0xFF) / 255f
                    val fg = fgRow[x]
                    val fR = (fg shr 16) and 0xFF
                    val fG = (fg shr 8) and 0xFF
                    val fB = fg and 0xFF

                    val bg = bgRow[x]
                    var bR = (bg shr 16) and 0xFF
                    var bG = (bg shr 8) and 0xFF
                    var bB = bg and 0xFF

                    if (useCutout || useStage) {
                        val solidMix = ((1f - conf) * 1.15f).coerceIn(0f, 1f)
                        bR = (bR + (bgSolidR - bR) * solidMix).toInt().coerceIn(0, 255)
                        bG = (bG + (bgSolidG - bG) * solidMix).toInt().coerceIn(0, 255)
                        bB = (bB + (bgSolidB - bB) * solidMix).toInt().coerceIn(0, 255)
                    } else if (useColorPop) {
                        val luma = (0.299f * bR + 0.587f * bG + 0.114f * bB).toInt()
                        bR = luma; bG = luma; bB = luma
                    }

                    val blurWeight = if (useCutout || useStage) {
                        (1f - conf).coerceIn(0f, 1f)
                    } else {
                        ((1f - conf) * (0.35f + 0.65f * depthZ) * (0.40f + 0.60f * blurIntensity)).coerceIn(0f, 1f)
                    }
                    val inv = 1f - blurWeight
                    val oR = (fR * inv + bR * blurWeight).toInt().coerceIn(0, 255)
                    val oG = (fG * inv + bG * blurWeight).toInt().coerceIn(0, 255)
                    val oB = (fB * inv + bB * blurWeight).toInt().coerceIn(0, 255)
                    fgRow[x] = (0xFF shl 24) or (oR shl 16) or (oG shl 8) or oB
                }
                target.setPixels(fgRow, 0, w, 0, y, w, 1)
            }
        } finally {
            if (!blurredBg.isRecycled) blurredBg.recycle()
        }
    }

    /**
     * Software optical sensor detail mapping & luminance micro-contrast pass:
     * computes a fast 3-row sliding unsharp detail boost on luminance only (preventing chroma noise)
     * plus smooth highlight shoulder roll-off for crisp, balanced full-resolution captures.
     */
    private fun applySoftwareSensorDetailMapping(
        bitmap: Bitmap,
        sharpnessStrength: Float = 0.28f
    ) {
        val w = bitmap.width
        val h = bitmap.height
        if (w < 8 || h < 8 || !bitmap.isMutable) return
        val strength = sharpnessStrength.coerceIn(0f, 0.55f)
        if (strength <= 0.01f) return

        var prevRow = IntArray(w)
        var curRow = IntArray(w)
        var nextRow = IntArray(w)
        val outRow = IntArray(w)

        bitmap.getPixels(prevRow, 0, w, 0, 0, w, 1)
        bitmap.getPixels(curRow, 0, w, 0, 1, w, 1)

        for (y in 1 until h - 1) {
            bitmap.getPixels(nextRow, 0, w, 0, y + 1, w, 1)
            outRow[0] = curRow[0]
            outRow[w - 1] = curRow[w - 1]
            for (x in 1 until w - 1) {
                val c = curRow[x]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                val lC = (r * 77 + g * 150 + b * 29) shr 8

                val pU = prevRow[x]
                val pD = nextRow[x]
                val pL = curRow[x - 1]
                val pR = curRow[x + 1]
                val lAvg = (
                    (((pU shr 16) and 0xFF) * 77 + ((pU shr 8) and 0xFF) * 150 + (pU and 0xFF) * 29) +
                        (((pD shr 16) and 0xFF) * 77 + ((pD shr 8) and 0xFF) * 150 + (pD and 0xFF) * 29) +
                        (((pL shr 16) and 0xFF) * 77 + ((pL shr 8) and 0xFF) * 150 + (pL and 0xFF) * 29) +
                        (((pR shr 16) and 0xFF) * 77 + ((pR shr 8) and 0xFF) * 150 + (pR and 0xFF) * 29)
                    ) shr 10

                val diff = lC - lAvg
                // Suppress sensor grain (threshold <= 3) and avoid hard halo clipping on extreme high-contrast edges
                val delta = if (kotlin.math.abs(diff) <= 3) {
                    0
                } else {
                    (diff * strength).toInt().coerceIn(-22, 22)
                }
                val oR = (r + delta).coerceIn(0, 255)
                val oG = (g + delta).coerceIn(0, 255)
                val oB = (b + delta).coerceIn(0, 255)
                outRow[x] = (0xFF shl 24) or (oR shl 16) or (oG shl 8) or oB
            }
            bitmap.setPixels(outRow, 0, w, 0, y, w, 1)
            val tmp = prevRow
            prevRow = curRow
            curRow = nextRow
            nextRow = tmp
        }
    }

    private fun applyExifOrientationToBitmap(source: Bitmap, orientation: Int): Bitmap {
        val matrix = android.graphics.Matrix()
        when (orientation) {
            androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            androidx.exifinterface.media.ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            androidx.exifinterface.media.ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            androidx.exifinterface.media.ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            androidx.exifinterface.media.ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return source
        }
        return runCatching {
            Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        }.getOrDefault(source)
    }

    suspend fun savePhotoToNativeGallery(photoFile: File): String? = withContext(Dispatchers.IO) {
        NativeGallerySaver.savePhotoToGallery(context, photoFile).uri?.toString()
    }

    suspend fun saveRawDngToNativeGallery(dngFile: File): String? = withContext(Dispatchers.IO) {
        NativeGallerySaver.saveRawDngToGallery(context, dngFile).uri?.toString()
    }

    @OptIn(UnstableApi::class)
    private suspend fun runMedia3Bake(
        inputVideo: File,
        outputVideo: File,
        quality: CameraQualityConfig,
        speedMode: CameraSpeedMode,
        filter: CameraFilterPreset,
        filterIntensity: Float,
        retouch: RetouchConfig,
        effect: CameraEffectSpec,
        greenScreen: GreenScreenConfig,
        music: CameraMusicConfig,
        bakeMusicIntoTake: Boolean,
        horizonRollTrack: HorizonRollTrack? = null,
        multiPanelState: MultiPanelState? = null,
        frozenSlotBitmaps: Map<Int, Bitmap> = emptyMap(),
        activeFrame: CameraFrameCustomization? = null,
        liveStampData: CameraLiveStampData? = null,
        exifSummary: String = "24mm · f/1.8",
        recordingStartEpochMs: Long = System.currentTimeMillis()
    ): Boolean {
        val bgBitmap = if (greenScreen.enabled && !greenScreen.backgroundIsVideo) {
            CameraVisualPreviewHelper.loadBackgroundBitmap(greenScreen.backgroundLocalPath)
        } else null
        val bgVideoPath = if (greenScreen.enabled && greenScreen.backgroundIsVideo) {
            greenScreen.backgroundLocalPath?.takeIf { File(it).exists() }
        } else null

        val videoEffects = mutableListOf<Effect>()
        if (horizonRollTrack != null && horizonRollTrack.hasMeaningfulMotion()) {
            videoEffects += HorizonLockGlEffect(horizonRollTrack)
        }
        if (greenScreen.enabled) {
            videoEffects += ChromaKeyGlEffect(
                config = greenScreen,
                backgroundBitmap = bgBitmap,
                backgroundVideoPath = bgVideoPath
            )
        }
        val lookEffect = CameraLookRetouchGlEffect(filter, filterIntensity, retouch, effect)
        if (!lookEffect.isNoOp(1080, 1920)) {
            videoEffects += lookEffect
        }
        if (multiPanelState != null) {
            videoEffects += MultiPanelVideoGlEffect(
                panelState = multiPanelState,
                frozenSlotBitmaps = frozenSlotBitmaps
            )
        }
        if (activeFrame != null && activeFrame.isActive) {
            val baseW = quality.aspectRatio.width.coerceAtLeast(360)
            val baseH = quality.aspectRatio.height.coerceAtLeast(360)
            val frameOverlay = CameraFrameVideoOverlay(
                customization = activeFrame,
                stampData = liveStampData ?: CameraLiveStampData(),
                exifSummary = exifSummary,
                recordingStartEpochMs = recordingStartEpochMs,
                targetWidth = baseW,
                targetHeight = baseH
            )
            videoEffects += androidx.media3.effect.OverlayEffect(listOf(frameOverlay))
        }
        val audioProcessors = mutableListOf<AudioProcessor>()
        if (multiPanelState != null && kotlin.math.abs(multiPanelState.audioMixBalance - 0.5f) > 0.04f) {
            audioProcessors += DualCameraAudioMixProcessor(multiPanelState.audioMixBalance)
        }
        val removeVideoAudio = music.enabled && music.mixMode == CameraAudioMixMode.MUSIC_ONLY
        if (!removeVideoAudio && shouldBakeVoiceIsolation(quality, music)) {
            val isolationSpec = voiceIsolationAudioSpec()
            val deepFilter = DeepFilterAudioProcessor(
                context = context.applicationContext,
                initialAttenuationLimitDb = DeepFilterAudioProcessor.attenuationDbFromSpec(isolationSpec),
                initialEnabled = true,
                initialDeReverbStrength = isolationSpec.deReverbStrength,
                initialDeClickSmoothEnabled = isolationSpec.deClickSmoothEnabled
            )
            val speechDsp = KimoSpeechAudioProcessor(
                spec = isolationSpec,
                duckingGain = 1.0f,
                bypassNoiseClean = false,
                alwaysActivateFormat = true
            )
            audioProcessors += StudioAudioCleanupChainFactory.buildAudioCleanupChain(
                deepFilterProcessor = deepFilter,
                downstreamProcessors = listOf(speechDsp),
                speed = 1.0f,
                pitch = 1.0f
            )
        }
        val mainEditedBuilder = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(inputVideo)))
            .setRemoveAudio(removeVideoAudio)
            .setEffects(Effects(audioProcessors, videoEffects))
        if (kotlin.math.abs(speedMode.multiplier - 1.0f) > 0.01f) {
            val constantSpeed = speedMode.multiplier
            mainEditedBuilder.setSpeed(
                object : SpeedProvider {
                    override fun getSpeed(timeUs: Long): Float = constantSpeed
                    override fun getNextSpeedChangeTimeUs(timeUs: Long): Long = C.TIME_UNSET
                }
            )
        }
        val mainEdited = mainEditedBuilder.build()

        val mainTrackTypes = if (removeVideoAudio) {
            setOf(C.TRACK_TYPE_VIDEO)
        } else {
            setOf(C.TRACK_TYPE_VIDEO, C.TRACK_TYPE_AUDIO)
        }
        val sequences = mutableListOf(
            EditedMediaItemSequence.Builder(mainTrackTypes)
                .addItem(mainEdited)
                .build()
        )
        if (bakeMusicIntoTake && !music.localPath.isNullOrBlank()) {
            val musicFile = File(music.localPath)
            if (musicFile.exists() && musicFile.length() > 0L) {
                val musicMediaItemBuilder = MediaItem.Builder().setUri(Uri.fromFile(musicFile))
                if (music.trimStartMs > 0L || (music.trimEndMs > music.trimStartMs)) {
                    musicMediaItemBuilder.setClippingConfiguration(
                        MediaItem.ClippingConfiguration.Builder()
                            .setStartPositionMs(music.trimStartMs.coerceAtLeast(0L))
                            .apply {
                                if (music.trimEndMs > music.trimStartMs + 250L) {
                                    setEndPositionMs(music.trimEndMs)
                                }
                            }
                            .build()
                    )
                }
                val musicClipDurationUs = ((music.trimEndMs - music.trimStartMs).takeIf { it > 0L } ?: music.durationMs.coerceAtLeast(1_000L)) * 1000L
                val musicVolumeProcessor = CameraMusicGainFadeProcessor(
                    gain = music.volume.coerceIn(0f, 1.5f),
                    fadeInUs = music.fadeInMs * 1000L,
                    fadeOutUs = music.fadeOutMs * 1000L,
                    clipDurationUs = musicClipDurationUs
                )
                val musicItem = EditedMediaItem.Builder(musicMediaItemBuilder.build())
                    .setRemoveVideo(true)
                    .setEffects(Effects(listOf(musicVolumeProcessor), emptyList()))
                    .build()
                sequences += EditedMediaItemSequence.Builder(setOf(C.TRACK_TYPE_AUDIO))
                    .addItem(musicItem)
                    .setIsLooping(music.loop)
                    .build()
            }
        }

        val composition = Composition.Builder(sequences).build()
        return withContext(Dispatchers.Main) {
            suspendCancellableCoroutine { cont ->
                val transformer = Transformer.Builder(context)
                    .setVideoMimeType(MimeTypes.VIDEO_H264)
                    .setAudioMimeType(MimeTypes.AUDIO_AAC)
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            bgBitmap?.recycle()
                            if (cont.isActive) cont.resume(true)
                        }

                        override fun onError(
                            composition: Composition,
                            exportResult: ExportResult,
                            exportException: ExportException
                        ) {
                            bgBitmap?.recycle()
                            if (cont.isActive) cont.resume(false)
                        }
                    })
                    .build()

                cont.invokeOnCancellation {
                    runCatching { transformer.cancel() }
                    bgBitmap?.recycle()
                }
                runCatching {
                    transformer.start(composition, outputVideo.absolutePath)
                }.onFailure {
                    bgBitmap?.recycle()
                    if (cont.isActive) cont.resume(false)
                }
            }
        }
    }

    private data class ProbedTakeMeta(
        val durationMs: Long,
        val width: Int,
        val height: Int,
        val thumbnailPath: String?
    )

    private fun probeMetadataAndGenerateThumbnail(videoFile: File): ProbedTakeMeta {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(videoFile.absolutePath)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                ?.coerceAtLeast(500L) ?: 1_000L
            val rawW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 1080
            val rawH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 1920
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            val (w, h) = if (rotation == 90 || rotation == 270) rawH to rawW else rawW to rawH

            val frame = retriever.getFrameAtTime(200_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.getFrameAtTime(0L)
            val thumbPath = if (frame != null) {
                val thumbFile = File(recordingsDirectory(), "thumb_${videoFile.nameWithoutExtension}.jpg")
                FileOutputStream(thumbFile).use { out ->
                    frame.compress(Bitmap.CompressFormat.JPEG, 86, out)
                }
                frame.recycle()
                thumbFile.absolutePath
            } else null

            ProbedTakeMeta(durationMs, w, h, thumbPath)
        } catch (_: Exception) {
            ProbedTakeMeta(1_000L, 1080, 1920, null)
        } finally {
            runCatching { retriever.release() }
        }
    }

    // Gallery saving delegated to Play-policy-compliant NativeGallerySaver.

    /**
     * Bridges one or multiple recorded camera takes directly into an editable EditorProject
     * inside the existing ProjectRepository — zero duplicate project/media schemas.
     */
    suspend fun buildEditorProjectFromTakes(
        projectName: String,
        takes: List<RecordedTake>,
        aspectRatio: AspectRatioPreset,
        resolution: CameraResolution,
        fps: Int,
        notes: String = "",
        activeOpener: TitleCardSpec? = null
    ): EditorProject = withContext(Dispatchers.IO) {
        val exportRes = when (resolution) {
            CameraResolution.HD_720P -> ExportResolution.HD_720P
            CameraResolution.UHD_4K -> ExportResolution.UHD_4K
            CameraResolution.UHD_8K -> ExportResolution.UHD_8K
            else -> ExportResolution.FHD_1080P
        }
        val base = projectRepository.createProject(
            name = projectName.ifBlank { "Camera Recording" },
            notes = notes,
            creationMode = CreationMode.VIDEO_EDIT,
            aspectRatio = aspectRatio,
            resolution = exportRes,
            noiseCleanEnabled = true,
            noiseCleanPreset = NoiseCleanPreset.STUDIO_SPEECH
        )

        val assets = mutableListOf<MediaAsset>()
        val videoClips = mutableListOf<EditorClip>()
        val audioClips = mutableListOf<EditorClip>()
        var cursorUs = 0L

        takes.forEachIndexed { idx, take ->
            val file = File(take.filePath)
            val rawDurUs = (take.durationMs.coerceAtLeast(500L)) * 1000L
            val srcStartUs = (take.trimStartMs.coerceAtLeast(0L) * 1000L)
                .coerceAtMost((rawDurUs - 250_000L).coerceAtLeast(0L))
            val srcEndUs = ((take.trimEndMs ?: take.durationMs).coerceAtLeast(0L) * 1000L)
                .coerceIn(srcStartUs + 250_000L, rawDurUs.coerceAtLeast(srcStartUs + 250_000L))
            val effectiveDurUs = (srcEndUs - srcStartUs).coerceAtLeast(250_000L)
            val assetId = "cam_ast_${take.id}"
            assets += MediaAsset(
                id = assetId,
                uri = Uri.fromFile(file).toString(),
                localPath = file.absolutePath,
                displayName = "Take ${idx + 1}",
                mediaType = MediaType.VIDEO,
                durationUs = rawDurUs,
                width = take.width,
                height = take.height
            )
            videoClips += EditorClip(
                id = "cam_clip_${take.id}",
                assetId = assetId,
                label = "Take ${idx + 1}",
                timelineStartUs = cursorUs,
                sourceStartUs = srcStartUs,
                sourceEndUs = srcEndUs,
                speed = 1.0f
            )

            // Preserve separate soundtrack on TrackType.AUDIO when requested
            val musicPath = take.musicPath
            if (take.preserveSeparateAudioTrack && !musicPath.isNullOrBlank() && File(musicPath).exists()) {
                val musicFile = File(musicPath)
                val musicAssetId = "cam_mus_${take.id}"
                assets += MediaAsset(
                    id = musicAssetId,
                    uri = Uri.fromFile(musicFile).toString(),
                    localPath = musicFile.absolutePath,
                    displayName = take.musicTitle ?: musicFile.nameWithoutExtension,
                    mediaType = MediaType.AUDIO,
                    durationUs = rawDurUs
                )
                audioClips += EditorClip(
                    id = "cam_aclip_${take.id}",
                    assetId = musicAssetId,
                    label = take.musicTitle ?: "Background Music",
                    timelineStartUs = cursorUs,
                    sourceStartUs = 0L,
                    sourceEndUs = effectiveDurUs,
                    audioEnhancement = AudioEnhancementSpec(volume = take.musicVolume.coerceIn(0f, 2f))
                )
            }
            cursorUs += effectiveDurUs
        }

        val openerClips = if (activeOpener != null) {
            val clipId = "clip_opener_${UUID.randomUUID().toString().take(8)}"
            val motion = when (activeOpener.id) {
                "tc_minimal" -> TextOverlayMotion.SLIDE_UP
                "tc_hook" -> TextOverlayMotion.POP_IN
                "tc_chapter" -> TextOverlayMotion.FADE_GLOW
                else -> TextOverlayMotion.FADE_GLOW
            }
            val openerLabel = if (activeOpener.subtitle.isNotBlank()) {
                "${activeOpener.title}\n${activeOpener.subtitle}"
            } else {
                activeOpener.title
            }
            val openerDurUs = (activeOpener.durationSec.coerceIn(2, 6) * 1_000_000L)
                .coerceAtMost(cursorUs.coerceAtLeast(2_000_000L))
            listOf(
                EditorClip(
                    id = clipId,
                    assetId = "text_$clipId",
                    label = openerLabel,
                    timelineStartUs = 0L,
                    sourceStartUs = 0L,
                    sourceEndUs = openerDurUs,
                    textStyle = TextOverlayStyleSpec(
                        textColorHex = activeOpener.textColorHex,
                        accentColorHex = activeOpener.accentHex,
                        backgroundColorHex = activeOpener.backgroundHex,
                        fontSizeSp = (26f * activeOpener.scale).coerceIn(16f, 48f),
                        alignment = "center",
                        motion = motion
                    )
                )
            )
        } else {
            emptyList()
        }

        val tracks = buildList {
            add(
                EditorTrack(
                    id = "track_video_main",
                    name = "Main Video",
                    type = TrackType.VIDEO,
                    clips = videoClips
                )
            )
            if (audioClips.isNotEmpty()) {
                add(
                    EditorTrack(
                        id = "track_audio_music",
                        name = "Music",
                        type = TrackType.AUDIO,
                        clips = audioClips
                    )
                )
            }
            if (openerClips.isNotEmpty()) {
                add(
                    EditorTrack(
                        id = "track_text_opener",
                        name = "Text",
                        type = TrackType.TEXT,
                        clips = openerClips
                    )
                )
            }
        }

        val updated = base.copy(
            frameRateNumerator = fps,
            durationUs = cursorUs.coerceAtLeast(1_000_000L),
            assets = assets,
            tracks = tracks,
            exportThumbnailPath = takes.firstOrNull()?.thumbnailPath,
            updatedAt = System.currentTimeMillis()
        )
        projectRepository.saveProject(updated)
        updated
    }

    companion object {
        fun shouldBakeVoiceIsolation(
            quality: CameraQualityConfig,
            music: CameraMusicConfig
        ): Boolean {
            if (music.enabled && music.mixMode == CameraAudioMixMode.MUSIC_ONLY) return false
            return quality.voiceIsolationEnabled || quality.micSource == CameraMicSource.VOICE_ISOLATION
        }

        fun voiceIsolationAudioSpec(): AudioEnhancementSpec {
            return AudioEnhancementSpec(
                noiseCleanEnabled = true,
                preset = com.kimo.core.model.NoiseCleanPreset.MAX_CROWD_CUT,
                suppressionStrength = 0.94f,
                voiceIsolationLevel = 0.94f,
                voiceClarityBoost = 0.72f,
                loudnessTargetLufs = -14f,
                voiceProfile = com.kimo.core.model.VoiceCharacterPreset.WARM_PODCAST,
                deepFilterEnabled = true,
                deReverbStrength = 0.72f,
                deClickSmoothEnabled = true,
                normalizeEnabled = true
            )
        }
    }
}

@UnstableApi
private class CameraMusicGainFadeProcessor(
    private val gain: Float,
    private val fadeInUs: Long,
    private val fadeOutUs: Long,
    private val clipDurationUs: Long
) : BaseAudioProcessor() {

    private var processedFrames: Long = 0L

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        return inputAudioFormat
    }

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        processedFrames = 0L
    }

    override fun onReset() {
        processedFrames = 0L
    }

    override fun queueInput(inputBuffer: java.nio.ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return
        val channels = inputAudioFormat.channelCount.coerceAtLeast(1)
        val sampleRate = inputAudioFormat.sampleRate.coerceAtLeast(1)
        val out = replaceOutputBuffer(remaining)
        val bytesPerFrame = channels * 2
        val frames = remaining / bytesPerFrame

        for (frame in 0 until frames) {
            val timeUs = (processedFrames * 1_000_000L) / sampleRate
            val fadeInScale = if (fadeInUs > 0L && timeUs < fadeInUs) {
                (timeUs.toFloat() / fadeInUs.toFloat()).coerceIn(0f, 1f)
            } else 1f
            val fadeOutScale = if (fadeOutUs > 0L && clipDurationUs > 0L && timeUs > (clipDurationUs - fadeOutUs)) {
                ((clipDurationUs - timeUs).toFloat() / fadeOutUs.toFloat()).coerceIn(0f, 1f)
            } else 1f
            val totalGain = gain * fadeInScale * fadeOutScale
            for (ch in 0 until channels) {
                val sample = inputBuffer.short.toInt()
                val scaled = (sample * totalGain).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                out.putShort(scaled.toShort())
            }
            processedFrames++
        }
        // Drain any leftover odd bytes safely
        while (inputBuffer.hasRemaining()) {
            out.put(inputBuffer.get())
        }
        out.flip()
    }
}

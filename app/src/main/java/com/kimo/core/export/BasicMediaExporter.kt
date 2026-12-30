package com.kimo.core.export

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.core.content.FileProvider
import androidx.media3.common.C
import androidx.media3.common.Effect
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import com.kimo.core.model.EditorProject
import com.kimo.core.model.ExportResolution
import com.kimo.core.playback.CompositionPreviewSpec
import com.kimo.core.playback.StudioCompositionFactory
import com.kimo.core.rendering.DepthTypographyBurnInOverlay
import com.kimo.core.rendering.SubjectCutoutMaskEngine
import com.kimo.core.rendering.SubtitleBurnInOverlay
import com.kimo.core.translation.SubtitleDisplayMode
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
import java.io.File

sealed interface ExportState {
    data object Idle : ExportState
    data class Exporting(
        val progressPercent: Int,
        val elapsedMs: Long,
        val estimatedRemainingMs: Long? = null,
        val stageLabel: String = "Preparing your video…",
        val fallbackNotice: String? = null
    ) : ExportState
    data class Completed(
        val outputFilePath: String,
        val fileSizeBytes: Long,
        val durationMs: Long,
        val verifiedReport: VerifiedExportReport? = null,
        val appliedProfile: ExportRenderProfile = ExportRenderProfile(),
        val savedToGallery: Boolean = false
    ) : ExportState
    data class Failed(
        val message: String,
        val canRetryWithSafeFallback: Boolean = false
    ) : ExportState
    data object Cancelled : ExportState
}

@OptIn(UnstableApi::class)
class BasicMediaExporter(private val context: Context) {

    private val cutoutMaskEngine: SubjectCutoutMaskEngine by lazy {
        SubjectCutoutMaskEngine(context.applicationContext)
    }

    private val exportsDir: File by lazy {
        File(context.filesDir, "exports").apply { mkdirs() }
    }

    private val _exportState = MutableStateFlow<ExportState>(ExportState.Idle)
    val exportState: StateFlow<ExportState> = _exportState.asStateFlow()

    val deviceCapabilities: DeviceCodecProfile by lazy {
        DeviceCodecProber.probe()
    }

    private var activeTransformer: Transformer? = null
    private var progressJob: Job? = null
    @Volatile
    private var userCancelled = false

    fun startExport(
        project: EditorProject,
        missingAssetIds: Set<String>,
        scope: CoroutineScope,
        subtitleDisplayMode: SubtitleDisplayMode = SubtitleDisplayMode.BILINGUAL,
        profile: ExportRenderProfile = ExportRenderProfile.fromProject(project)
    ) {
        if (_exportState.value is ExportState.Exporting) return
        userCancelled = false

        val unreadable = findUnreadableAssets(project, missingAssetIds)
        if (unreadable.isNotEmpty()) {
            _exportState.value = ExportState.Failed(
                message = "One or more clips can't be read anymore (${unreadable.first().displayName}). Tap Relink to choose the file again.",
                canRetryWithSafeFallback = false
            )
            return
        }

        val (effectiveProfile, fallbackNotice) = DeviceCodecProber.resolveSafeProfile(
            requested = profile,
            capabilities = deviceCapabilities
        )
        val diskCheck = checkDiskSpaceForProfile(
            project = project,
            profile = effectiveProfile,
            clipCountMultiplier = 1
        )
        if (!diskCheck.hasEnoughSpace) {
            _exportState.value = ExportState.Failed(
                message = diskCheck.failureMessage(),
                canRetryWithSafeFallback = false
            )
            return
        }

        KimoExportForegroundService.onCancelRequested = { cancelExport() }
        KimoExportForegroundService.startOrUpdate(
            context = context,
            progressPercent = 0,
            stageLabel = "Preparing your video…",
            indeterminate = true
        )
        runExportAttempt(
            project = project,
            missingAssetIds = missingAssetIds,
            scope = scope,
            subtitleDisplayMode = subtitleDisplayMode,
            effectiveProfile = effectiveProfile,
            fallbackNotice = fallbackNotice,
            attempt = 1,
            forceDefaultBitrate = false,
            forceBurnInDisabled = false,
            toneMapHdrToSdr = !effectiveProfile.hdrEnabled
        )
    }

    private fun runExportAttempt(
        project: EditorProject,
        missingAssetIds: Set<String>,
        scope: CoroutineScope,
        subtitleDisplayMode: SubtitleDisplayMode,
        effectiveProfile: ExportRenderProfile,
        fallbackNotice: String?,
        attempt: Int,
        forceDefaultBitrate: Boolean,
        forceBurnInDisabled: Boolean,
        toneMapHdrToSdr: Boolean
    ) {
        if (userCancelled) return
        val projectForExport = project.copy(
            targetResolution = effectiveProfile.resolution,
            frameRateNumerator = effectiveProfile.fps,
            subtitleStyle = project.subtitleStyle.copy(
                burnInOnExport = effectiveProfile.burnInSubtitles && !forceBurnInDisabled
            )
        )

        val rawDims = resolveExportDimensions(
            project = projectForExport,
            overrideResolution = effectiveProfile.resolution,
            overrideAspectRatio = effectiveProfile.aspectRatioOverride
        )
        val targetW = if (attempt >= 2) alignTo16(rawDims.first) else rawDims.first
        val targetH = if (attempt >= 2) alignTo16(rawDims.second) else rawDims.second

        val spec = buildExportComposition(
            project = projectForExport,
            missingAssetIds = missingAssetIds,
            subtitleDisplayMode = subtitleDisplayMode,
            targetW = targetW,
            targetH = targetH,
            bypassNoiseClean = !effectiveProfile.includeCleanedAudio || attempt >= 3,
            toneMapHdrToSdr = toneMapHdrToSdr,
            skipVideoEffects = attempt >= 3
        )
        if (spec == null) {
            _exportState.value = ExportState.Failed(
                message = "Add at least one video, photo, or audio clip before saving.",
                canRetryWithSafeFallback = false
            )
            return
        }

        val targetBitrateBps = DeviceCodecProber.computeTargetBitrateBps(
            width = targetW,
            height = targetH,
            fps = effectiveProfile.fps,
            codec = effectiveProfile.codec,
            tier = effectiveProfile.bitrateTier,
            customBitrateMbps = effectiveProfile.customVideoBitrateMbps,
            hdrEnabled = effectiveProfile.hdrEnabled
        )

        val safeName = project.name.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "kimo_video" }
        val outputFile = File(exportsDir, "${safeName}_${System.currentTimeMillis()}.mp4")
        val startedAtMs = System.currentTimeMillis()
        val expectedDurationMs = (project.durationUs / 1000L).coerceAtLeast(500L)

        _exportState.value = ExportState.Exporting(
            progressPercent = 0,
            elapsedMs = 0L,
            estimatedRemainingMs = null,
            stageLabel = if (attempt == 1) "Preparing your video…" else "Retrying in safe mode…",
            fallbackNotice = fallbackNotice
        )

        val encoderFactoryBuilder = DefaultEncoderFactory.Builder(context)
            .setEnableFallback(true)
        if (!forceDefaultBitrate) {
            encoderFactoryBuilder.setRequestedVideoEncoderSettings(
                VideoEncoderSettings.Builder()
                    .setBitrate(targetBitrateBps)
                    .build()
            )
        }
        val encoderFactory = encoderFactoryBuilder.build()

        val transformerBuilder = Transformer.Builder(context)
            .setEncoderFactory(encoderFactory)
            .setVideoMimeType(effectiveProfile.codec.mimeType)
            .setMaxDelayBetweenMuxerSamplesMs(20_000L)

        if (spec.hasAudioSequence) {
            transformerBuilder.setAudioMimeType(MimeTypes.AUDIO_AAC)
        }

        val transformer = transformerBuilder
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    progressJob?.cancel()
                    activeTransformer = null
                    _exportState.value = ExportState.Exporting(
                        progressPercent = 99,
                        elapsedMs = System.currentTimeMillis() - startedAtMs,
                        estimatedRemainingMs = 0L,
                        stageLabel = "Finalizing video file…",
                        fallbackNotice = fallbackNotice
                    )
                    scope.launch {
                        val verified = ExportOutputVerifier.verifyMp4(
                            filePath = outputFile.absolutePath,
                            expectedDurationMs = expectedDurationMs
                        )
                        val fileLen = outputFile.length().coerceAtLeast(exportResult.fileSizeBytes)
                        if (outputFile.exists() && fileLen > 0L && verified.isValid) {
                            val savedToGallery = if (effectiveProfile.autoSaveToGallery) {
                                _exportState.value = ExportState.Exporting(
                                    progressPercent = 99,
                                    elapsedMs = System.currentTimeMillis() - startedAtMs,
                                    estimatedRemainingMs = 0L,
                                    stageLabel = "Saving to Gallery…",
                                    fallbackNotice = fallbackNotice
                                )
                                saveExportToGallery(outputFile.absolutePath, safeName) != null
                            } else {
                                false
                            }
                            _exportState.value = ExportState.Completed(
                                outputFilePath = outputFile.absolutePath,
                                fileSizeBytes = fileLen,
                                durationMs = verified.durationMs.takeIf { it > 0L } ?: expectedDurationMs.coerceAtLeast(0L),
                                verifiedReport = verified,
                                appliedProfile = effectiveProfile,
                                savedToGallery = savedToGallery
                            )
                            KimoExportForegroundService.stop(context)
                        } else {
                            runCatching { if (outputFile.exists()) outputFile.delete() }
                            handleFailureOrAutoRetry(
                                reason = verified.warningMessage ?: "Saved file had no readable video frames.",
                                attempt = attempt,
                                project = project,
                                missingAssetIds = missingAssetIds,
                                scope = scope,
                                subtitleDisplayMode = subtitleDisplayMode,
                                effectiveProfile = effectiveProfile
                            )
                        }
                    }
                }

                override fun onError(
                    composition: Composition,
                    exportResult: ExportResult,
                    exportException: ExportException
                ) {
                    progressJob?.cancel()
                    activeTransformer = null
                    runCatching { if (outputFile.exists()) outputFile.delete() }
                    handleFailureOrAutoRetry(
                        reason = friendlyExportError(exportException),
                        attempt = attempt,
                        project = project,
                        missingAssetIds = missingAssetIds,
                        scope = scope,
                        subtitleDisplayMode = subtitleDisplayMode,
                        effectiveProfile = effectiveProfile
                    )
                }
            })
            .build()

        activeTransformer = transformer

        runCatching {
            transformer.start(spec.composition, outputFile.absolutePath)
        }.onFailure { err ->
            activeTransformer = null
            runCatching { if (outputFile.exists()) outputFile.delete() }
            handleFailureOrAutoRetry(
                reason = err.message ?: "Unable to start video saving on this device.",
                attempt = attempt,
                project = project,
                missingAssetIds = missingAssetIds,
                scope = scope,
                subtitleDisplayMode = subtitleDisplayMode,
                effectiveProfile = effectiveProfile
            )
            return
        }

        progressJob?.cancel()
        progressJob = scope.launch(Dispatchers.Main) {
            val holder = ProgressHolder()
            var lastPct = -1
            var lastProgressAdvanceMs = System.currentTimeMillis()
            val stallTimeoutMs = 18_000L
            while (isActive && activeTransformer != null) {
                val state = transformer.getProgress(holder)
                val pct = if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                    holder.progress.coerceIn(0, 98)
                } else {
                    (_exportState.value as? ExportState.Exporting)?.progressPercent ?: 0
                }
                val nowMs = System.currentTimeMillis()
                if (pct != lastPct) {
                    lastPct = pct
                    lastProgressAdvanceMs = nowMs
                } else if (nowMs - lastProgressAdvanceMs > stallTimeoutMs && !userCancelled) {
                    // Transformer stalled (common on buggy OEM hardware codecs or GL drivers) -> cancel & auto-retry safely
                    runCatching { transformer.cancel() }
                    activeTransformer = null
                    runCatching { if (outputFile.exists()) outputFile.delete() }
                    handleFailureOrAutoRetry(
                        reason = "Export stalled at $pct%. Retrying in compatibility mode.",
                        attempt = attempt,
                        project = project,
                        missingAssetIds = missingAssetIds,
                        scope = scope,
                        subtitleDisplayMode = subtitleDisplayMode,
                        effectiveProfile = effectiveProfile
                    )
                    return@launch
                }
                val elapsed = nowMs - startedAtMs
                val etaMs = if (pct in 3..97 && elapsed > 600L) {
                    ((elapsed.toDouble() / pct.toDouble()) * (100 - pct)).toLong().coerceAtLeast(250L)
                } else {
                    null
                }
                val stage = when {
                    pct < 15 -> "Preparing your clips…"
                    pct < 85 -> "Creating your video…"
                    else -> "Almost done, saving…"
                }
                _exportState.value = ExportState.Exporting(
                    progressPercent = pct,
                    elapsedMs = elapsed,
                    estimatedRemainingMs = etaMs,
                    stageLabel = stage,
                    fallbackNotice = fallbackNotice
                )
                KimoExportForegroundService.startOrUpdate(
                    context = context,
                    progressPercent = pct,
                    stageLabel = stage,
                    indeterminate = false
                )
                delay(150L)
            }
        }
    }

    private fun handleFailureOrAutoRetry(
        reason: String,
        attempt: Int,
        project: EditorProject,
        missingAssetIds: Set<String>,
        scope: CoroutineScope,
        subtitleDisplayMode: SubtitleDisplayMode,
        effectiveProfile: ExportRenderProfile
    ) {
        if (userCancelled) return
        if (attempt == 1) {
            // Automatically retry with universal 720p H.264 compatibility settings before showing any error
            val safe = DeviceCodecProber.safeFallbackProfile(effectiveProfile).copy(
                resolution = ExportResolution.HD_720P,
                fps = 30
            )
            scope.launch(Dispatchers.Main) {
                runExportAttempt(
                    project = project,
                    missingAssetIds = missingAssetIds,
                    scope = scope,
                    subtitleDisplayMode = subtitleDisplayMode,
                    effectiveProfile = safe,
                    fallbackNotice = "Switched to 720p compatibility mode for your device",
                    attempt = 2,
                    forceDefaultBitrate = true,
                    forceBurnInDisabled = false,
                    toneMapHdrToSdr = true
                )
            }
            return
        }
        if (attempt == 2) {
            // Second compatibility retry: disable GPU overlay/HDR tone-map if the device GL driver failed on overlay/HDR
            val safe = DeviceCodecProber.safeFallbackProfile(effectiveProfile).copy(
                resolution = ExportResolution.HD_720P,
                fps = 30,
                burnInSubtitles = false
            )
            scope.launch(Dispatchers.Main) {
                runExportAttempt(
                    project = project,
                    missingAssetIds = missingAssetIds,
                    scope = scope,
                    subtitleDisplayMode = subtitleDisplayMode,
                    effectiveProfile = safe,
                    fallbackNotice = "Safe fallback: color, overlays, captions & noise clean skipped for device compatibility",
                    attempt = 3,
                    forceDefaultBitrate = true,
                    forceBurnInDisabled = true,
                    toneMapHdrToSdr = false
                )
            }
            return
        }
        _exportState.value = ExportState.Failed(
            message = reason,
            canRetryWithSafeFallback = true
        )
        KimoExportForegroundService.stop(context)
    }

    private fun findUnreadableAssets(
        project: EditorProject,
        missingAssetIds: Set<String>
    ) = project.assets.filter { asset ->
        if (asset.id in missingAssetIds) return@filter false
        val local = asset.localPath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
        if (local != null) return@filter false
        val canOpen = asset.uri.takeIf { it.isNotBlank() }?.let { raw ->
            runCatching {
                context.contentResolver.openAssetFileDescriptor(Uri.parse(raw), "r")?.use { true } ?: false
            }.getOrDefault(false)
        } ?: false
        !canOpen
    }

    private fun friendlyExportError(e: ExportException): String {
        return when (e.errorCode) {
            ExportException.ERROR_CODE_ENCODER_INIT_FAILED,
            ExportException.ERROR_CODE_ENCODING_FORMAT_UNSUPPORTED ->
                "Your device couldn't encode at this resolution or format. Try 720p Standard quality."
            ExportException.ERROR_CODE_DECODER_INIT_FAILED,
            ExportException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED ->
                "One of your video clips uses a format your device couldn't decode."
            ExportException.ERROR_CODE_IO_FILE_NOT_FOUND,
            ExportException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE,
            ExportException.ERROR_CODE_IO_UNSPECIFIED ->
                "Couldn't read a source file or write to storage. Check free space and re-import the clip."
            ExportException.ERROR_CODE_MUXING_FAILED ->
                "Couldn't finish saving the MP4 file. Try Standard 720p quality."
            else -> "Couldn't save video (${e.errorCodeName.lowercase().replace('_', ' ')}). Try 720p Standard quality."
        }
    }

    fun cancelExport() {
        userCancelled = true
        progressJob?.cancel()
        runCatching { activeTransformer?.cancel() }
        activeTransformer = null
        KimoExportForegroundService.stop(context)
        _exportState.value = ExportState.Cancelled
    }

    fun checkDiskSpaceForProfile(
        project: EditorProject,
        profile: ExportRenderProfile,
        clipCountMultiplier: Int = 1
    ): ExportDiskCheckResult {
        val (effectiveProfile, _) = DeviceCodecProber.resolveSafeProfile(
            requested = profile,
            capabilities = deviceCapabilities
        )
        val previewDims = resolveExportDimensions(
            project = project,
            overrideResolution = effectiveProfile.resolution,
            overrideAspectRatio = effectiveProfile.aspectRatioOverride
        )
        val estBitrate = DeviceCodecProber.computeTargetBitrateBps(
            width = previewDims.first,
            height = previewDims.second,
            fps = effectiveProfile.fps,
            codec = effectiveProfile.codec,
            tier = effectiveProfile.bitrateTier,
            customBitrateMbps = effectiveProfile.customVideoBitrateMbps,
            hdrEnabled = effectiveProfile.hdrEnabled
        )
        return ExportDiskSpaceChecker.checkAvailableSpace(
            targetDir = exportsDir,
            durationMs = (project.durationUs / 1000L).coerceAtLeast(1000L),
            videoBitrateBps = estBitrate,
            autoSaveToGallery = effectiveProfile.autoSaveToGallery,
            clipCountMultiplier = clipCountMultiplier
        )
    }

    fun resetState() {
        if (_exportState.value !is ExportState.Exporting) {
            _exportState.value = ExportState.Idle
        }
    }

    suspend fun saveExportToGallery(filePath: String, displayName: String): Uri? = withContext(Dispatchers.IO) {
        val src = File(filePath)
        if (!src.exists()) return@withContext null

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, "$displayName.mp4")
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/Kimo Editor")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: return@withContext null
            runCatching {
                resolver.openOutputStream(uri)?.use { out ->
                    src.inputStream().use { input -> input.copyTo(out) }
                }
                values.clear()
                values.put(MediaStore.Video.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                uri
            }.getOrNull()
        } else {
            createShareUri(filePath)
        }
    }

    suspend fun copyExportToSafUri(filePath: String, destinationUri: Uri): Boolean = withContext(Dispatchers.IO) {
        val src = File(filePath)
        if (!src.exists()) return@withContext false
        runCatching {
            context.contentResolver.openOutputStream(destinationUri)?.use { out ->
                src.inputStream().use { input -> input.copyTo(out) }
                true
            } ?: false
        }.getOrDefault(false)
    }

    fun createShareUri(filePath: String): Uri? {
        val file = File(filePath)
        if (!file.exists()) return null
        return runCatching {
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
        }.getOrNull()
    }

    fun buildShareIntent(filePath: String): Intent? {
        val uri = createShareUri(filePath) ?: return null
        return Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun buildExportComposition(
        project: EditorProject,
        missingAssetIds: Set<String>,
        subtitleDisplayMode: SubtitleDisplayMode,
        targetW: Int,
        targetH: Int,
        bypassNoiseClean: Boolean,
        toneMapHdrToSdr: Boolean,
        skipVideoEffects: Boolean = false
    ): CompositionPreviewSpec? {
        if (skipVideoEffects) {
            return StudioCompositionFactory.buildSynchronizedComposition(
                project = project,
                missingAssetIds = missingAssetIds,
                targetWidth = null,
                targetHeight = null,
                compositionEffects = null,
                bypassNoiseClean = true,
                context = context,
                applyClipPresentation = false,
                toneMapHdrToSdr = false,
                skipVideoEffects = true
            )
        }
        val compositionVideoEffects = mutableListOf<Effect>()
        val depthOverlay = DepthTypographyBurnInOverlay.createOverlayEffect(
            context = context,
            project = project,
            cutoutMaskEngine = cutoutMaskEngine,
            targetWidth = targetW,
            targetHeight = targetH
        )
        val visualElementsOverlay = com.kimo.core.rendering.VisualCompositionEffect.createOverlayEffect(
            project = project,
            targetWidth = targetW,
            targetHeight = targetH
        )
        val burnIn = SubtitleBurnInOverlay.createBurnInOverlayEffect(
            context = context,
            project = project,
            displayMode = subtitleDisplayMode,
            targetWidth = targetW,
            targetHeight = targetH
        )
        val visualClips = com.kimo.core.timeline.TimelineEngine
            .flattenCompoundClipsForPlaybackAndExport(project)
            .tracks
            .filter { it.type.isVisualTrack && it.visible }
            .flatMap { it.clips }
        val singleVideoAsset = if (visualClips.size == 1) {
            project.assets.firstOrNull { it.id == visualClips.first().assetId }
        } else null
        val hasSplitCollage = project.splitCollage != null
        val hasActiveFrame = project.activeFrame?.isActive == true
        val hasScreenDemo = project.screenDemo.enabled
        val screenDemoCursorOverlay = if (hasScreenDemo) {
            com.kimo.core.screendemo.ScreenDemoCursorOverlay.createOverlayEffect(
                spec = project.screenDemo,
                targetWidth = targetW,
                targetHeight = targetH
            )
        } else null
        val barsolShaderEffects = StudioCompositionFactory.buildBarsolShaderEffects(project)
        val primaryVisualClip = visualClips.firstOrNull()
        val primaryVisualAsset = primaryVisualClip?.let { clip ->
            project.assets.firstOrNull { it.id == clip.assetId }
        }
        val curvedCaptionOverlay = com.kimo.core.rendering.CurvedPathCaptionOverlay.createOverlayEffect(
            context = context,
            project = project,
            cues = project.barsolCurvedCaptions,
            safeZone = project.subjectSafeZone,
            targetWidth = targetW,
            targetHeight = targetH
        )
        val graphicCardsOverlay = com.kimo.core.rendering.BarsolGraphicCardsOverlay.createOverlayEffect(
            context = context,
            decks = project.barsolCardDecks,
            silhouetteCards = project.barsolSilhouetteCards,
            kineticCards = project.barsolKineticCards,
            cutoutMaskEngine = cutoutMaskEngine,
            primaryClipUri = primaryVisualAsset?.uri,
            primaryClipPath = primaryVisualAsset?.localPath,
            targetWidth = targetW,
            targetHeight = targetH
        )
        val singleClipIsPlainVideo = singleVideoAsset != null &&
            singleVideoAsset.mediaType == com.kimo.core.model.MediaType.VIDEO &&
            depthOverlay == null &&
            visualElementsOverlay == null &&
            burnIn == null &&
            barsolShaderEffects.isEmpty() &&
            curvedCaptionOverlay == null &&
            graphicCardsOverlay == null &&
            !hasSplitCollage &&
            !hasActiveFrame &&
            !hasScreenDemo &&
            visualClips.first().effects.none { it.enabled } &&
            !visualClips.first().colorGrade.enabled &&
            visualClips.first().keyframes.none { it.enabled } &&
            visualClips.first().blendTintHex == null &&
            visualClips.first().transform == com.kimo.core.model.TransformSpec() &&
            singleVideoAsset.width in (targetW - 32)..(targetW + 32) &&
            singleVideoAsset.height in (targetH - 32)..(targetH + 32)

        if (!singleClipIsPlainVideo) {
            compositionVideoEffects.add(
                Presentation.createForWidthAndHeight(
                    targetW,
                    targetH,
                    Presentation.LAYOUT_SCALE_TO_FIT
                )
            )
        }
        val splitCollage = project.splitCollage
        if (splitCollage != null) {
            compositionVideoEffects.add(
                com.kimo.feature.camera.effects.MultiPanelVideoGlEffect(splitCollage)
            )
        }
        if (barsolShaderEffects.isNotEmpty()) {
            compositionVideoEffects.addAll(barsolShaderEffects)
        }
        if (hasScreenDemo) {
            compositionVideoEffects.add(
                com.kimo.core.screendemo.ScreenDemoGlEffect(
                    spec = project.screenDemo,
                    targetWidth = targetW,
                    targetHeight = targetH
                )
            )
        }
        if (screenDemoCursorOverlay != null) {
            compositionVideoEffects.add(screenDemoCursorOverlay)
        }
        if (depthOverlay != null) {
            compositionVideoEffects.add(depthOverlay)
        }
        if (graphicCardsOverlay != null) {
            compositionVideoEffects.add(graphicCardsOverlay)
        }
        if (visualElementsOverlay != null) {
            compositionVideoEffects.add(visualElementsOverlay)
        }
        if (curvedCaptionOverlay != null) {
            compositionVideoEffects.add(curvedCaptionOverlay)
        }
        if (burnIn != null) {
            compositionVideoEffects.add(burnIn)
        }
        val compEffects = if (compositionVideoEffects.isNotEmpty()) {
            Effects(emptyList(), compositionVideoEffects)
        } else {
            null
        }
        return StudioCompositionFactory.buildSynchronizedComposition(
            project = project,
            missingAssetIds = missingAssetIds,
            targetWidth = targetW,
            targetHeight = targetH,
            compositionEffects = compEffects,
            bypassNoiseClean = bypassNoiseClean,
            context = context,
            applyClipPresentation = false,
            toneMapHdrToSdr = toneMapHdrToSdr,
            skipVideoEffects = false
        )
    }

    private fun alignTo16(dim: Int): Int {
        val rounded = ((dim + 8) / 16) * 16
        return rounded.coerceAtLeast(320)
    }

    companion object {
        fun resolveExportDimensions(
            project: EditorProject,
            overrideResolution: ExportResolution? = null,
            overrideAspectRatio: com.kimo.core.model.AspectRatioPreset? = null
        ): Pair<Int, Int> {
            val baseW = (overrideAspectRatio?.width ?: project.width).coerceAtLeast(320)
            val baseH = (overrideAspectRatio?.height ?: project.height).coerceAtLeast(320)
            val shortTarget = (overrideResolution ?: project.targetResolution).shortEdgePx
            val currentShort = minOf(baseW, baseH)
            val scale = shortTarget.toFloat() / currentShort.toFloat()
            val w = ((baseW * scale).toInt() / 2) * 2
            val h = ((baseH * scale).toInt() / 2) * 2
            return w.coerceAtLeast(360) to h.coerceAtLeast(360)
        }
    }
}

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
import com.kimo.core.playback.StudioCompositionFactory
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
        val stageLabel: String = "Rendering MP4 locally…",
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

    fun startExport(
        project: EditorProject,
        missingAssetIds: Set<String>,
        scope: CoroutineScope,
        subtitleDisplayMode: SubtitleDisplayMode = SubtitleDisplayMode.BILINGUAL,
        profile: ExportRenderProfile = ExportRenderProfile(
            resolution = project.targetResolution,
            fps = project.frameRateNumerator.coerceIn(24, 60),
            burnInSubtitles = project.subtitleStyle.burnInOnExport
        )
    ) {
        if (_exportState.value is ExportState.Exporting) return

        val (effectiveProfile, fallbackNotice) = DeviceCodecProber.resolveSafeProfile(
            requested = profile,
            capabilities = deviceCapabilities
        )
        val projectForExport = project.copy(
            targetResolution = effectiveProfile.resolution,
            frameRateNumerator = effectiveProfile.fps,
            subtitleStyle = project.subtitleStyle.copy(burnInOnExport = effectiveProfile.burnInSubtitles)
        )

        val (targetW, targetH) = resolveExportDimensions(projectForExport)
        val composition = buildExportComposition(
            project = projectForExport,
            missingAssetIds = missingAssetIds,
            subtitleDisplayMode = subtitleDisplayMode,
            targetW = targetW,
            targetH = targetH,
            bypassNoiseClean = !effectiveProfile.includeCleanedAudio
        )
        if (composition == null) {
            _exportState.value = ExportState.Failed(
                message = "Add at least one available video, photo, or audio clip before exporting.",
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
            customBitrateMbps = effectiveProfile.customVideoBitrateMbps
        )

        val safeName = project.name.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "kimo_export" }
        val outputFile = File(exportsDir, "${safeName}_${System.currentTimeMillis()}.mp4")
        val startedAtMs = System.currentTimeMillis()
        val expectedDurationMs = (project.durationUs / 1000L).coerceAtLeast(500L)

        _exportState.value = ExportState.Exporting(
            progressPercent = 0,
            elapsedMs = 0L,
            estimatedRemainingMs = null,
            stageLabel = "Initializing ${effectiveProfile.codec.shortLabel} encoder…",
            fallbackNotice = fallbackNotice
        )

        val encoderFactory = DefaultEncoderFactory.Builder(context)
            .setRequestedVideoEncoderSettings(
                VideoEncoderSettings.Builder()
                    .setBitrate(targetBitrateBps)
                    .build()
            )
            .setEnableFallback(true)
            .build()

        val canOfferSafeFallback = effectiveProfile.codec != ExportVideoCodec.H264 ||
            effectiveProfile.resolution == ExportResolution.UHD_4K ||
            effectiveProfile.fps > 30 ||
            effectiveProfile.bitrateTier == ExportBitrateTier.MASTER

        val transformer = Transformer.Builder(context)
            .setEncoderFactory(encoderFactory)
            .setVideoMimeType(effectiveProfile.codec.mimeType)
            .setAudioMimeType(MimeTypes.AUDIO_AAC)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    progressJob?.cancel()
                    activeTransformer = null
                    _exportState.value = ExportState.Exporting(
                        progressPercent = 99,
                        elapsedMs = System.currentTimeMillis() - startedAtMs,
                        estimatedRemainingMs = 0L,
                        stageLabel = "Verifying MP4 audio & video streams…",
                        fallbackNotice = fallbackNotice
                    )
                    scope.launch {
                        val verified = ExportOutputVerifier.verifyMp4(
                            filePath = outputFile.absolutePath,
                            expectedDurationMs = exportResult.durationMs.coerceAtLeast(expectedDurationMs)
                        )
                        val fileLen = outputFile.length().coerceAtLeast(exportResult.fileSizeBytes)
                        if (outputFile.exists() && fileLen > 0L && verified.isValid) {
                            val savedToGallery = if (effectiveProfile.autoSaveToGallery) {
                                _exportState.value = ExportState.Exporting(
                                    progressPercent = 99,
                                    elapsedMs = System.currentTimeMillis() - startedAtMs,
                                    estimatedRemainingMs = 0L,
                                    stageLabel = "Saving MP4 to Movies/Kimo Editor…",
                                    fallbackNotice = fallbackNotice
                                )
                                saveExportToGallery(outputFile.absolutePath, safeName) != null
                            } else {
                                false
                            }
                            _exportState.value = ExportState.Completed(
                                outputFilePath = outputFile.absolutePath,
                                fileSizeBytes = fileLen,
                                durationMs = verified.durationMs.coerceAtLeast(exportResult.durationMs.coerceAtLeast(0L)),
                                verifiedReport = verified,
                                appliedProfile = effectiveProfile,
                                savedToGallery = savedToGallery
                            )
                        } else {
                            runCatching { if (outputFile.exists()) outputFile.delete() }
                            _exportState.value = ExportState.Failed(
                                message = verified.warningMessage
                                    ?: "Export completed but failed post-render stream verification.",
                                canRetryWithSafeFallback = canOfferSafeFallback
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
                    _exportState.value = ExportState.Failed(
                        message = exportException.message ?: "Export failed during Media3 encoding.",
                        canRetryWithSafeFallback = canOfferSafeFallback
                    )
                }
            })
            .build()

        activeTransformer = transformer

        runCatching {
            transformer.start(composition, outputFile.absolutePath)
        }.onFailure { err ->
            activeTransformer = null
            _exportState.value = ExportState.Failed(
                message = err.message ?: "Unable to start Media3 Transformer.",
                canRetryWithSafeFallback = canOfferSafeFallback
            )
            return
        }

        progressJob?.cancel()
        progressJob = scope.launch(Dispatchers.Main) {
            val holder = ProgressHolder()
            while (isActive && activeTransformer != null) {
                val state = transformer.getProgress(holder)
                val pct = if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                    holder.progress.coerceIn(0, 98)
                } else {
                    (_exportState.value as? ExportState.Exporting)?.progressPercent ?: 0
                }
                val elapsed = System.currentTimeMillis() - startedAtMs
                val etaMs = if (pct in 3..97 && elapsed > 600L) {
                    ((elapsed.toDouble() / pct.toDouble()) * (100 - pct)).toLong().coerceAtLeast(250L)
                } else {
                    null
                }
                val stage = when {
                    pct < 15 -> "Compositing multi-track timeline…"
                    pct < 85 -> "Encoding ${effectiveProfile.codec.shortLabel} & cleaned AAC audio…"
                    else -> "Muxing final MP4 container…"
                }
                _exportState.value = ExportState.Exporting(
                    progressPercent = pct,
                    elapsedMs = elapsed,
                    estimatedRemainingMs = etaMs,
                    stageLabel = stage,
                    fallbackNotice = fallbackNotice
                )
                delay(150L)
            }
        }
    }

    fun cancelExport() {
        progressJob?.cancel()
        runCatching { activeTransformer?.cancel() }
        activeTransformer = null
        _exportState.value = ExportState.Cancelled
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
        bypassNoiseClean: Boolean
    ): Composition? {
        val compositionVideoEffects = mutableListOf<Effect>(
            Presentation.createForWidthAndHeight(
                targetW,
                targetH,
                Presentation.LAYOUT_SCALE_TO_FIT
            )
        )
        SubtitleBurnInOverlay.createBurnInOverlayEffect(
            context = context,
            project = project,
            displayMode = subtitleDisplayMode,
            targetWidth = targetW,
            targetHeight = targetH
        )?.let { burnIn ->
            compositionVideoEffects.add(burnIn)
        }
        return StudioCompositionFactory.buildSynchronizedComposition(
            project = project,
            missingAssetIds = missingAssetIds,
            targetWidth = targetW,
            targetHeight = targetH,
            compositionEffects = Effects(emptyList(), compositionVideoEffects),
            bypassNoiseClean = bypassNoiseClean
        )?.composition
    }

    companion object {
        fun resolveExportDimensions(
            project: EditorProject,
            overrideResolution: ExportResolution? = null
        ): Pair<Int, Int> {
            val baseW = project.width.coerceAtLeast(320)
            val baseH = project.height.coerceAtLeast(320)
            val shortTarget = (overrideResolution ?: project.targetResolution).shortEdgePx
            val currentShort = minOf(baseW, baseH)
            val scale = shortTarget.toFloat() / currentShort.toFloat()
            val w = ((baseW * scale).toInt() / 2) * 2
            val h = ((baseH * scale).toInt() / 2) * 2
            return w.coerceAtLeast(360) to h.coerceAtLeast(360)
        }
    }
}

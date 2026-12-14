package com.kimo.core.media

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Generates lightweight 540p H.264/AAC editing proxies inside app-private storage so scrubbing,
 * playback, and filter/motion previews stay silky smooth while strictly preserving [MediaAsset.localPath]
 * and [MediaAsset.uri] untouched for full-quality export.
 */
class ProxyMediaManager(private val context: Context) {

    private val proxiesDir: File by lazy {
        File(context.filesDir, "proxies").apply { mkdirs() }
    }
    private val mainHandler = Handler(Looper.getMainLooper())
    private val proxyMutex = Mutex()

    fun resolvePlayableModel(asset: MediaAsset, optimizeForFasterEditing: Boolean): Uri? {
        if (optimizeForFasterEditing && asset.mediaType == MediaType.VIDEO) {
            val proxyFile = asset.proxyPath?.let(::File)?.takeIf { it.exists() && it.length() > 0L }
            if (proxyFile != null) {
                return Uri.fromFile(proxyFile)
            }
        }
        val localFile = asset.localPath?.let(::File)?.takeIf { it.exists() && it.length() > 0L }
        return localFile?.let(Uri::fromFile)
            ?: asset.uri.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
    }

    fun shouldGenerateProxy(asset: MediaAsset): Boolean {
        if (asset.mediaType != MediaType.VIDEO) return false
        val existingProxy = asset.proxyPath?.let(::File)?.takeIf { it.exists() && it.length() > 0L }
        if (existingProxy != null) return false

        val expectedFile = proxyFileFor(asset.id)
        if (expectedFile.exists() && expectedFile.length() > 0L) return false

        val minEdge = minOf(asset.width ?: 0, asset.height ?: 0)
        val localBytes = asset.localPath?.let(::File)?.takeIf { it.exists() }?.length() ?: 0L
        return minEdge > 540 || localBytes > 6L * 1024L * 1024L
    }

    fun proxyFileFor(assetId: String): File = File(proxiesDir, "${assetId}_proxy.mp4")

    @OptIn(UnstableApi::class)
    suspend fun ensureProxyGenerated(asset: MediaAsset): String? {
        if (asset.mediaType != MediaType.VIDEO) return null
        val existingProxy = asset.proxyPath?.let(::File)?.takeIf { it.exists() && it.length() > 0L }
        if (existingProxy != null) return existingProxy.absolutePath

        val outFile = proxyFileFor(asset.id)
        if (outFile.exists() && outFile.length() > 0L) {
            return outFile.absolutePath
        }
        if (!shouldGenerateProxy(asset)) return null

        val srcUri = asset.localPath?.let(::File)?.takeIf { it.exists() && it.length() > 0L }?.let(Uri::fromFile)
            ?: asset.uri.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
            ?: return null

        return proxyMutex.withLock {
            if (outFile.exists() && outFile.length() > 0L) {
                return@withLock outFile.absolutePath
            }
            val tmpFile = File(proxiesDir, "${asset.id}_proxy.tmp.mp4").apply {
                if (exists()) delete()
            }
            val success = withContext(Dispatchers.Main.immediate) {
                runProxyTranscode(srcUri, tmpFile)
            }
            withContext(Dispatchers.IO) {
                if (success && tmpFile.exists() && tmpFile.length() > 0L) {
                    if (outFile.exists()) outFile.delete()
                    if (!tmpFile.renameTo(outFile)) {
                        tmpFile.copyTo(outFile, overwrite = true)
                        tmpFile.delete()
                    }
                    outFile.takeIf { it.exists() && it.length() > 0L }?.absolutePath
                } else {
                    tmpFile.delete()
                    null
                }
            }
        }
    }

    private fun hasAudioTrack(sourceUri: Uri): Boolean {
        val extractor = android.media.MediaExtractor()
        return try {
            extractor.setDataSource(context, sourceUri, null)
            var found = false
            for (i in 0 until extractor.trackCount) {
                val mime = extractor.getTrackFormat(i).getString(android.media.MediaFormat.KEY_MIME)
                if (mime != null && mime.startsWith("audio/")) {
                    found = true
                    break
                }
            }
            found
        } catch (_: Throwable) {
            false
        } finally {
            runCatching { extractor.release() }
        }
    }

    @OptIn(UnstableApi::class)
    private suspend fun runProxyTranscode(
        sourceUri: Uri,
        tmpOutputFile: File
    ): Boolean {
        val includeAudio = withContext(Dispatchers.IO) { hasAudioTrack(sourceUri) }
        return suspendCancellableCoroutine { cont: CancellableContinuation<Boolean> ->
            val settled = AtomicBoolean(false)
            fun finish(result: Boolean) {
                if (settled.compareAndSet(false, true) && cont.isActive) {
                    cont.resume(result)
                }
            }

            val transformerHolder = arrayOfNulls<Transformer>(1)
            runCatching {
                val scaleEffect = Presentation.createForShortSide(540)
                val edited = EditedMediaItem.Builder(MediaItem.fromUri(sourceUri))
                    .setRemoveAudio(!includeAudio)
                    .setEffects(Effects(emptyList(), listOf(scaleEffect)))
                    .build()
                val trackTypes = if (includeAudio) {
                    setOf(C.TRACK_TYPE_VIDEO, C.TRACK_TYPE_AUDIO)
                } else {
                    setOf(C.TRACK_TYPE_VIDEO)
                }
                val sequence = EditedMediaItemSequence.Builder(trackTypes)
                    .addItem(edited)
                    .build()
                val composition = Composition.Builder(listOf(sequence)).build()

                // Short-GOP (0.5s keyframe interval) 540p H.264 proxy so both forward and backward
                // timeline scrubbing hit nearby I-frames instantly without decoder stalls.
                val proxyEncoderFactory = DefaultEncoderFactory.Builder(context)
                    .setEnableFallback(true)
                    .setRequestedVideoEncoderSettings(
                        VideoEncoderSettings.Builder()
                            .setBitrate(2_400_000)
                            .setiFrameIntervalSeconds(0.5f)
                            .build()
                    )
                    .build()
                val builder = Transformer.Builder(context)
                    .setVideoMimeType(MimeTypes.VIDEO_H264)
                    .setEncoderFactory(proxyEncoderFactory)
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            finish(true)
                        }

                        override fun onError(
                            composition: Composition,
                            exportResult: ExportResult,
                            exportException: ExportException
                        ) {
                            Log.d(TAG, "Proxy transcode fallback (using original for preview): ${exportException.message}")
                            finish(false)
                        }
                    })
                if (includeAudio) {
                    builder.setAudioMimeType(MimeTypes.AUDIO_AAC)
                }
                val transformer = builder.build()
                transformerHolder[0] = transformer
                transformer.start(composition, tmpOutputFile.absolutePath)
            }.onFailure { err ->
                Log.d(TAG, "Proxy transcode skipped (using original): ${err.message}")
                finish(false)
            }

            cont.invokeOnCancellation {
                mainHandler.post {
                    runCatching { transformerHolder[0]?.cancel() }
                    runCatching { tmpOutputFile.delete() }
                }
            }
        }
    }

    companion object {
        private const val TAG = "KimoProxyMedia"
    }
}

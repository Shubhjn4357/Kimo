package com.kimo.core.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import com.kimo.core.model.EditorClip
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import kotlin.coroutines.coroutineContext
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Hardware-backed non-destructive clip reversal engine.
 *
 * Decodes source video frames in reverse chronological order and encodes them using
 * Android's hardware H.264 MediaCodec (Surface input) + MediaMuxer into an app-private
 * cached MP4, while also extracting and reversing PCM audio samples (if present) into
 * an AAC track muxed into the same MP4.
 *
 * Original clip source metadata stays intact so the user can toggle Reverse ON/OFF
 * instantaneously with zero re-encoding once cached.
 */
object ClipReverseEngine {

    private const val MAX_REVERSE_EDGE = 1280
    private const val DEFAULT_REVERSE_FPS = 24
    private const val VIDEO_BITRATE_BPS = 6_000_000
    private const val AUDIO_BITRATE_BPS = 128_000

    /**
     * Pure helper computing reverse sampling timestamps for a clip window `[sourceStartUs, sourceEndUs]`.
     */
    fun computeReverseFrameTimestampsUs(
        sourceStartUs: Long,
        sourceEndUs: Long,
        fps: Int = DEFAULT_REVERSE_FPS
    ): List<Long> {
        val safeFps = fps.coerceIn(12, 60)
        val safeStart = sourceStartUs.coerceAtLeast(0L)
        val safeEnd = sourceEndUs.coerceAtLeast(safeStart + 100_000L)
        val durationUs = safeEnd - safeStart
        val frameStepUs = (1_000_000L / safeFps).coerceAtLeast(16_667L)
        val count = ((durationUs / frameStepUs).toInt() + 1).coerceIn(2, 1800)
        return List(count) { idx ->
            val t = safeEnd - idx.toLong() * frameStepUs
            t.coerceIn(safeStart, safeEnd)
        }
    }

    /**
     * Reverses an interleaved 16-bit PCM sample array frame-by-frame while preserving
     * per-channel stereo ordering (Left stays Left, Right stays Right).
     */
    fun reversePcm16Interleaved(pcmBytes: ByteArray, channelCount: Int): ByteArray {
        val safeChannels = channelCount.coerceIn(1, 8)
        val frameBytes = safeChannels * 2
        if (pcmBytes.size < frameBytes * 2) return pcmBytes.copyOf()
        val totalFrames = pcmBytes.size / frameBytes
        val out = ByteArray(totalFrames * frameBytes)
        for (i in 0 until totalFrames) {
            val srcOffset = (totalFrames - 1 - i) * frameBytes
            val dstOffset = i * frameBytes
            System.arraycopy(pcmBytes, srcOffset, out, dstOffset, frameBytes)
        }
        return out
    }

    /**
     * Generates (or reuses) a cached hardware-encoded reversed MP4 for [clip] / [asset].
     * Emits smooth `0f..1f` progress updates on the caller's callback.
     */
    suspend fun buildReversedClipFile(
        context: Context,
        clip: EditorClip,
        asset: MediaAsset,
        targetFps: Int = DEFAULT_REVERSE_FPS,
        onProgress: (Float) -> Unit = {}
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val cacheDir = File(context.filesDir, "reversed_clips").apply { mkdirs() }
            val sig = abs("${asset.id}_${clip.sourceStartUs}_${clip.sourceEndUs}_$targetFps".hashCode())
            val outFile = File(cacheDir, "rev_${clip.id}_$sig.mp4")
            if (outFile.exists() && outFile.length() > 4096L) {
                onProgress(1f)
                return@runCatching outFile
            }
            val tmpFile = File(cacheDir, "rev_${clip.id}_${sig}_tmp.mp4")
            if (tmpFile.exists()) tmpFile.delete()

            if (asset.mediaType == MediaType.AUDIO) {
                reverseAudioOnlyToMp4(context, asset, clip.sourceStartUs, clip.sourceEndUs, tmpFile, onProgress)
            } else {
                reverseVideoAndAudioToMp4(context, asset, clip.sourceStartUs, clip.sourceEndUs, targetFps, tmpFile, onProgress)
            }

            if (!tmpFile.exists() || tmpFile.length() <= 1024L) {
                error("Reversed clip output was empty.")
            }
            if (outFile.exists()) outFile.delete()
            if (!tmpFile.renameTo(outFile)) {
                tmpFile.copyTo(outFile, overwrite = true)
                tmpFile.delete()
            }
            onProgress(1f)
            outFile
        }.onFailure { err ->
            if (err is CancellationException) throw err
        }
    }

    private suspend fun reverseVideoAndAudioToMp4(
        context: Context,
        asset: MediaAsset,
        sourceStartUs: Long,
        sourceEndUs: Long,
        targetFps: Int,
        outputFile: File,
        onProgress: (Float) -> Unit
    ) {
        val retriever = MediaMetadataRetriever()
        var videoEncoder: MediaCodec? = null
        var audioEncoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false

        try {
            setDataSource(context, retriever, asset)

            val rawW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 720
            val rawH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 1280
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            val orientedW = if (rotation == 90 || rotation == 270) rawH else rawW
            val orientedH = if (rotation == 90 || rotation == 270) rawW else rawH
            val maxSide = maxOf(orientedW, orientedH).coerceAtLeast(1)
            val scale = min(1f, MAX_REVERSE_EDGE.toFloat() / maxSide.toFloat())
            // H.264 requires even dimensions (multiple of 16 preferred for maximum hardware compatibility)
            val encW = (((orientedW * scale).roundToInt() / 16).coerceAtLeast(2)) * 16
            val encH = (((orientedH * scale).roundToInt() / 16).coerceAtLeast(2)) * 16

            val timestamps = computeReverseFrameTimestampsUs(sourceStartUs, sourceEndUs, targetFps)
            val frameStepUs = (1_000_000L / targetFps.coerceIn(12, 60)).coerceAtLeast(16_667L)

            // Decode & reverse PCM audio first (fast, in-memory for clip slice)
            val reversedAudio = runCatching {
                decodeAndReverseAudioSlice(context, asset, sourceStartUs, sourceEndUs)
            }.getOrNull()
            onProgress(0.08f)

            val videoFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, encW, encH).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, VIDEO_BITRATE_BPS)
                setInteger(MediaFormat.KEY_FRAME_RATE, targetFps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }
            videoEncoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC).apply {
                configure(videoFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            }
            val inputSurface = videoEncoder.createInputSurface()
            videoEncoder.start()

            if (reversedAudio != null && reversedAudio.pcm.isNotEmpty()) {
                val aFmt = MediaFormat.createAudioFormat(
                    MediaFormat.MIMETYPE_AUDIO_AAC,
                    reversedAudio.sampleRate,
                    reversedAudio.channelCount
                ).apply {
                    setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                    setInteger(MediaFormat.KEY_BIT_RATE, AUDIO_BITRATE_BPS)
                    setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 65_536)
                }
                audioEncoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).apply {
                    configure(aFmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                    start()
                }
            }

            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var videoTrackIndex = -1
            var audioTrackIndex = -1
            val expectAudio = audioEncoder != null
            val pendingVideoSamples = mutableListOf<Pair<ByteArray, MediaCodec.BufferInfo>>()
            val pendingAudioSamples = mutableListOf<Pair<ByteArray, MediaCodec.BufferInfo>>()

            fun maybeStartMuxer() {
                if (!muxerStarted && videoTrackIndex >= 0 && (!expectAudio || audioTrackIndex >= 0)) {
                    muxer.start()
                    muxerStarted = true
                    pendingVideoSamples.forEach { (bytes, info) ->
                        muxer.writeSampleData(videoTrackIndex, ByteBuffer.wrap(bytes), info)
                    }
                    pendingVideoSamples.clear()
                    pendingAudioSamples.forEach { (bytes, info) ->
                        muxer.writeSampleData(audioTrackIndex, ByteBuffer.wrap(bytes), info)
                    }
                    pendingAudioSamples.clear()
                }
            }

            fun drainVideo(eos: Boolean) {
                if (eos) videoEncoder.signalEndOfInputStream()
                val info = MediaCodec.BufferInfo()
                while (true) {
                    val outIdx = videoEncoder.dequeueOutputBuffer(info, if (eos) 10_000L else 0L)
                    when {
                        outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> if (!eos) break
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            videoTrackIndex = muxer.addTrack(videoEncoder.outputFormat)
                            maybeStartMuxer()
                        }
                        outIdx >= 0 -> {
                            val outBuf = videoEncoder.getOutputBuffer(outIdx)
                            if (outBuf != null && info.size > 0 && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                                outBuf.position(info.offset)
                                outBuf.limit(info.offset + info.size)
                                if (muxerStarted) {
                                    muxer.writeSampleData(videoTrackIndex, outBuf, info)
                                } else {
                                    val copy = ByteArray(info.size)
                                    outBuf.get(copy)
                                    val clonedInfo = MediaCodec.BufferInfo().apply {
                                        set(0, info.size, info.presentationTimeUs, info.flags)
                                    }
                                    pendingVideoSamples.add(copy to clonedInfo)
                                }
                            }
                            videoEncoder.releaseOutputBuffer(outIdx, false)
                            if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                        }
                    }
                }
            }

            val paint = Paint(Paint.FILTER_BITMAP_FLAG)
            val dstRect = Rect(0, 0, encW, encH)
            var lastGoodBitmap: Bitmap? = null

            timestamps.forEachIndexed { idx, sampleUs ->
                coroutineContext.ensureActive()
                val bmp = decodeScaledFrame(retriever, sampleUs, encW, encH) ?: lastGoodBitmap
                if (bmp != null) {
                    if (bmp !== lastGoodBitmap) {
                        lastGoodBitmap?.recycle()
                        lastGoodBitmap = bmp
                    }
                    val canvas: Canvas = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        inputSurface.lockHardwareCanvas()
                    } else {
                        inputSurface.lockCanvas(null)
                    }
                    try {
                        canvas.drawBitmap(bmp, null, dstRect, paint)
                    } finally {
                        inputSurface.unlockCanvasAndPost(canvas)
                    }
                    drainVideo(eos = false)
                }
                val videoFrac = (idx + 1).toFloat() / timestamps.size.coerceAtLeast(1)
                onProgress((0.08f + videoFrac * 0.78f).coerceIn(0.08f, 0.86f))
            }
            lastGoodBitmap?.recycle()
            drainVideo(eos = true)

            if (audioEncoder != null && reversedAudio != null) {
                encodePcmToMuxer(
                    encoder = audioEncoder,
                    pcm = reversedAudio.pcm,
                    sampleRate = reversedAudio.sampleRate,
                    channelCount = reversedAudio.channelCount,
                    onOutputFormat = { fmt ->
                        audioTrackIndex = muxer.addTrack(fmt)
                        maybeStartMuxer()
                    },
                    onSample = { buf, info ->
                        if (muxerStarted) {
                            muxer.writeSampleData(audioTrackIndex, buf, info)
                        } else {
                            val copy = ByteArray(info.size)
                            buf.get(copy)
                            val clonedInfo = MediaCodec.BufferInfo().apply {
                                set(0, info.size, info.presentationTimeUs, info.flags)
                            }
                            pendingAudioSamples.add(copy to clonedInfo)
                        }
                    }
                )
            }
            // If audio track never emitted format, start muxer with video only
            if (!muxerStarted && videoTrackIndex >= 0) {
                muxer.start()
                muxerStarted = true
                pendingVideoSamples.forEach { (bytes, info) ->
                    muxer.writeSampleData(videoTrackIndex, ByteBuffer.wrap(bytes), info)
                }
                pendingVideoSamples.clear()
            }
            onProgress(0.98f)
        } finally {
            runCatching { videoEncoder?.stop() }
            runCatching { videoEncoder?.release() }
            runCatching { audioEncoder?.stop() }
            runCatching { audioEncoder?.release() }
            if (muxerStarted) {
                runCatching { muxer?.stop() }
            }
            runCatching { muxer?.release() }
            runCatching { retriever.release() }
        }
    }

    private suspend fun reverseAudioOnlyToMp4(
        context: Context,
        asset: MediaAsset,
        sourceStartUs: Long,
        sourceEndUs: Long,
        outputFile: File,
        onProgress: (Float) -> Unit
    ) {
        val reversed = decodeAndReverseAudioSlice(context, asset, sourceStartUs, sourceEndUs)
            ?: error("Could not decode audio stream for reversal.")
        onProgress(0.45f)
        val aFmt = MediaFormat.createAudioFormat(
            MediaFormat.MIMETYPE_AUDIO_AAC,
            reversed.sampleRate,
            reversed.channelCount
        ).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, AUDIO_BITRATE_BPS)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 65_536)
        }
        val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        val muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var trackIdx = -1
        var started = false
        try {
            encoder.configure(aFmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            encoder.start()
            encodePcmToMuxer(
                encoder = encoder,
                pcm = reversed.pcm,
                sampleRate = reversed.sampleRate,
                channelCount = reversed.channelCount,
                onOutputFormat = { fmt ->
                    trackIdx = muxer.addTrack(fmt)
                    muxer.start()
                    started = true
                },
                onSample = { buf, info ->
                    if (started && trackIdx >= 0) {
                        muxer.writeSampleData(trackIdx, buf, info)
                    }
                }
            )
            onProgress(0.98f)
        } finally {
            runCatching { encoder.stop() }
            runCatching { encoder.release() }
            if (started) runCatching { muxer.stop() }
            runCatching { muxer.release() }
        }
    }

    private data class ReversedPcmAudio(
        val pcm: ByteArray,
        val sampleRate: Int,
        val channelCount: Int
    )

    private suspend fun decodeAndReverseAudioSlice(
        context: Context,
        asset: MediaAsset,
        sourceStartUs: Long,
        sourceEndUs: Long
    ): ReversedPcmAudio? {
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        try {
            val localFile = asset.localPath?.let(::File)?.takeIf { it.exists() && it.length() > 0L }
            if (localFile != null) {
                extractor.setDataSource(localFile.absolutePath)
            } else {
                val uri = Uri.parse(asset.uri)
                extractor.setDataSource(context, uri, null)
            }
            var audioTrack = -1
            var audioFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrack = i
                    audioFormat = fmt
                    break
                }
            }
            if (audioTrack < 0 || audioFormat == null) return null
            val mime = audioFormat.getString(MediaFormat.KEY_MIME) ?: return null
            val sampleRate = audioFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            val channelCount = audioFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)

            extractor.selectTrack(audioTrack)
            if (sourceStartUs > 0L) {
                extractor.seekTo(sourceStartUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            }

            decoder = MediaCodec.createDecoderByType(mime).apply {
                configure(audioFormat, null, null, 0)
                start()
            }
            val pcmOut = ByteArrayOutputStream()
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            val maxPcmBytes = 32 * 1024 * 1024 // safety cap (~3 minutes stereo 48kHz)

            while (!outputDone && pcmOut.size() < maxPcmBytes) {
                coroutineContext.ensureActive()
                if (!inputDone) {
                    val inIdx = decoder.dequeueInputBuffer(5_000L)
                    if (inIdx >= 0) {
                        val inBuf = decoder.getInputBuffer(inIdx)!!
                        val sampleSize = extractor.readSampleData(inBuf, 0)
                        val sampleTime = extractor.sampleTime
                        if (sampleSize < 0 || (sourceEndUs > 0L && sampleTime > sourceEndUs + 25_000L)) {
                            decoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            decoder.queueInputBuffer(inIdx, 0, sampleSize, sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val outIdx = decoder.dequeueOutputBuffer(info, 5_000L)
                if (outIdx >= 0) {
                    val outBuf = decoder.getOutputBuffer(outIdx)
                    if (outBuf != null && info.size > 0 && info.presentationTimeUs >= sourceStartUs - 20_000L) {
                        val chunk = ByteArray(info.size)
                        outBuf.position(info.offset)
                        outBuf.get(chunk)
                        pcmOut.write(chunk)
                    }
                    decoder.releaseOutputBuffer(outIdx, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outputDone = true
                    }
                }
            }
            val rawPcm = pcmOut.toByteArray()
            if (rawPcm.isEmpty()) return null
            val reversedBytes = reversePcm16Interleaved(rawPcm, channelCount)
            return ReversedPcmAudio(reversedBytes, sampleRate, channelCount)
        } finally {
            runCatching { decoder?.stop() }
            runCatching { decoder?.release() }
            runCatching { extractor.release() }
        }
    }

    private suspend fun encodePcmToMuxer(
        encoder: MediaCodec,
        pcm: ByteArray,
        sampleRate: Int,
        channelCount: Int,
        onOutputFormat: (MediaFormat) -> Unit,
        onSample: (ByteBuffer, MediaCodec.BufferInfo) -> Unit
    ) {
        val bytesPerFrame = channelCount.coerceIn(1, 8) * 2
        var offset = 0
        var framesSubmitted = 0L
        var inputDone = false
        var outputDone = false
        val info = MediaCodec.BufferInfo()

        while (!outputDone) {
            coroutineContext.ensureActive()
            if (!inputDone) {
                val inIdx = encoder.dequeueInputBuffer(5_000L)
                if (inIdx >= 0) {
                    val inBuf = encoder.getInputBuffer(inIdx)!!
                    inBuf.clear()
                    val remaining = pcm.size - offset
                    if (remaining <= 0) {
                        encoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        val chunk = min(remaining, inBuf.capacity())
                        val alignedChunk = (chunk / bytesPerFrame) * bytesPerFrame
                        val ptsUs = (framesSubmitted * 1_000_000L) / sampleRate.coerceAtLeast(8000)
                        inBuf.put(pcm, offset, alignedChunk)
                        encoder.queueInputBuffer(inIdx, 0, alignedChunk, ptsUs, 0)
                        offset += alignedChunk
                        framesSubmitted += (alignedChunk / bytesPerFrame)
                    }
                }
            }
            val outIdx = encoder.dequeueOutputBuffer(info, 5_000L)
            when {
                outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> onOutputFormat(encoder.outputFormat)
                outIdx >= 0 -> {
                    val outBuf = encoder.getOutputBuffer(outIdx)
                    if (outBuf != null && info.size > 0 && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                        outBuf.position(info.offset)
                        outBuf.limit(info.offset + info.size)
                        onSample(outBuf, info)
                    }
                    encoder.releaseOutputBuffer(outIdx, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outputDone = true
                    }
                }
            }
        }
    }

    private fun setDataSource(context: Context, retriever: MediaMetadataRetriever, asset: MediaAsset) {
        val localFile = asset.localPath?.let(::File)?.takeIf { it.exists() && it.length() > 0L }
        if (localFile != null) {
            retriever.setDataSource(localFile.absolutePath)
        } else {
            val uri = Uri.parse(asset.uri)
            retriever.setDataSource(context, uri)
        }
    }

    private fun decodeScaledFrame(
        retriever: MediaMetadataRetriever,
        timeUs: Long,
        targetW: Int,
        targetH: Int
    ): Bitmap? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            retriever.getScaledFrameAtTime(
                timeUs,
                MediaMetadataRetriever.OPTION_CLOSEST,
                targetW,
                targetH
            ) ?: retriever.getScaledFrameAtTime(
                timeUs,
                MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                targetW,
                targetH
            )
        } else {
            retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
                ?: retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
        }
    }.getOrNull()
}

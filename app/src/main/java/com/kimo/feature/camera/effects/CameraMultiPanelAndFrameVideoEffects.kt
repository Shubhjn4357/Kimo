package com.kimo.feature.camera.effects

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.PorterDuff
import android.opengl.GLES20
import android.opengl.GLUtils
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import com.kimo.feature.camera.domain.model.CameraFrameCustomization
import com.kimo.feature.camera.domain.model.MultiPanelLayoutStyle
import com.kimo.feature.camera.domain.model.MultiPanelState
import com.kimo.feature.camera.presentation.components.computeMultiPanelNormalizedRects
import com.kimo.feature.camera.sensors.CameraLiveStampData
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Hardware-accelerated OpenGL ES 2.0 Media3 [GlEffect] that bakes Multi-Panel 2/3/4-frame
 * Split & Collage layouts (respecting draggable divider ratios, rounded corners, gutter spacing,
 * per-slot zoom/rotation/pan/mirror, and any frozen slot snapshots) directly into recorded MP4s
 * and exported Editor timelines.
 */
@UnstableApi
class MultiPanelVideoGlEffect(
    private val panelState: MultiPanelState,
    private val frozenSlotBitmaps: Map<Int, Bitmap> = emptyMap()
) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        return MultiPanelVideoShaderProgram(panelState, frozenSlotBitmaps, useHdr)
    }

    override fun isNoOp(inputWidth: Int, inputHeight: Int): Boolean = false
}

@UnstableApi
private class MultiPanelVideoShaderProgram(
    private val panelState: MultiPanelState,
    private val frozenSlotBitmaps: Map<Int, Bitmap>,
    useHdr: Boolean
) : BaseGlShaderProgram(useHdr, 1) {

    private data class SlotVideoSampler(
        val retriever: android.media.MediaMetadataRetriever,
        val durationUs: Long,
        val texId: Int,
        var lastSampleBucket: Long = Long.MIN_VALUE
    )

    private var glProgram: GlProgram? = null
    private var outputW: Int = 1080
    private var outputH: Int = 1920
    private val frozenTexIds = mutableMapOf<Int, Int>()
    private val slotVideoSamplers = mutableMapOf<Int, SlotVideoSampler>()

    init {
        try {
            val program = GlProgram(VERTEX_SHADER, FRAGMENT_SHADER)
            program.setBufferAttribute(
                "aFramePosition",
                GlUtil.getNormalizedCoordinateBounds(),
                GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE
            )
            glProgram = program
        } catch (e: Exception) {
            throw VideoFrameProcessingException(e)
        }
    }

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        outputW = inputWidth.coerceAtLeast(1)
        outputH = inputHeight.coerceAtLeast(1)
        uploadFrozenSlotTextures()
        setupSlotVideoSamplers()
        return Size(outputW, outputH)
    }

    private fun setupSlotVideoSamplers() {
        releaseSlotVideoSamplers()
        panelState.slotCustomMedia.forEach { (slotIdx, media) ->
            if (media.isVideo && java.io.File(media.localPath).exists()) {
                runCatching {
                    val retriever = android.media.MediaMetadataRetriever()
                    retriever.setDataSource(media.localPath)
                    val durMs = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)
                        ?.toLongOrNull()
                        ?.coerceAtLeast(200L)
                        ?: 3_000L
                    val tex = IntArray(1)
                    GLES20.glGenTextures(1, tex, 0)
                    if (tex[0] != 0) {
                        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex[0])
                        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
                        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
                        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
                        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
                        slotVideoSamplers[slotIdx] = SlotVideoSampler(
                            retriever = retriever,
                            durationUs = durMs * 1_000L,
                            texId = tex[0]
                        )
                    } else {
                        retriever.release()
                    }
                }
            }
        }
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
    }

    private fun updateSlotVideoTextureIfNeeded(slotIdx: Int, presentationTimeUs: Long): Int? {
        val sampler = slotVideoSamplers[slotIdx] ?: return null
        val stepUs = 80_000L // ~12.5fps smooth moving video inside split panel during fast export
        val bucket = presentationTimeUs.coerceAtLeast(0L) / stepUs
        if (bucket != sampler.lastSampleBucket) {
            sampler.lastSampleBucket = bucket
            val loopedUs = (presentationTimeUs.coerceAtLeast(0L) % sampler.durationUs.coerceAtLeast(100_000L))
            val frame = runCatching {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O_MR1) {
                    sampler.retriever.getScaledFrameAtTime(
                        loopedUs,
                        android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        720,
                        720
                    )
                } else {
                    sampler.retriever.getFrameAtTime(
                        loopedUs,
                        android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                    )
                }
            }.getOrNull()
            if (frame != null && !frame.isRecycled) {
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, sampler.texId)
                GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, frame, 0)
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
                frame.recycle()
            } else if (sampler.lastSampleBucket == 0L) {
                return null
            }
        }
        return sampler.texId
    }

    private fun uploadFrozenSlotTextures() {
        releaseFrozenTextures()
        frozenSlotBitmaps.forEach { (slotIdx, bmp) ->
            if (!bmp.isRecycled && bmp.width > 0 && bmp.height > 0) {
                val tex = IntArray(1)
                GLES20.glGenTextures(1, tex, 0)
                if (tex[0] != 0) {
                    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex[0])
                    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
                    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
                    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
                    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
                    GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0)
                    frozenTexIds[slotIdx] = tex[0]
                }
            }
        }
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        val program = glProgram ?: return
        try {
            GLES20.glClearColor(0.039f, 0.043f, 0.055f, 1.0f)
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
            GLES20.glEnable(GLES20.GL_BLEND)
            GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)

            val rects = computeMultiPanelNormalizedRects(panelState)
            val isPip = panelState.layout == MultiPanelLayoutStyle.TWO_PIP_FLOAT
            val minDim = minOf(outputW, outputH).toFloat().coerceAtLeast(1f)
            val gutterNormX = ((panelState.gutterWidthDp / 360f) * minDim) / outputW.toFloat()
            val gutterNormY = ((panelState.gutterWidthDp / 360f) * minDim) / outputH.toFloat()
            val baseCornerNorm = (panelState.panelCornerRadiusDp / 360f)

            program.use()
            rects.forEachIndexed { idx, norm ->
                val l = norm.left + if (norm.left > 0.001f && !isPip) gutterNormX * 0.5f else 0f
                val t = norm.top + if (norm.top > 0.001f && !isPip) gutterNormY * 0.5f else 0f
                val r = norm.right - if (norm.right < 0.999f && !isPip) gutterNormX * 0.5f else 0f
                val b = norm.bottom - if (norm.bottom < 0.999f && !isPip) gutterNormY * 0.5f else 0f

                val slotW = (r - l).coerceAtLeast(0.05f)
                val slotH = (b - t).coerceAtLeast(0.05f)
                val transform = panelState.transformFor(idx)
                val videoSlotTex = updateSlotVideoTextureIfNeeded(idx, presentationTimeUs)
                val frozenTex = videoSlotTex ?: frozenTexIds[idx]
                val activeTex = frozenTex ?: inputTexId
                val rad = (-transform.rotationDeg * PI / 180.0)
                val pipRad = if (isPip && idx == 1) (-panelState.pipRotationDeg * PI / 180.0) else 0.0
                val cornerNorm = if (isPip && idx == 1) baseCornerNorm * 1.4f else baseCornerNorm

                program.setSamplerTexIdUniform("uTexSampler", activeTex, 0)
                program.setFloatsUniform("uSlotRect", floatArrayOf(l, t, r, b))
                program.setFloatsUniform("uViewport", floatArrayOf(outputW.toFloat(), outputH.toFloat()))
                program.setFloatUniform("uSlotAspect", (slotW * outputW) / (slotH * outputH))
                program.setFloatUniform("uVideoAspect", outputW.toFloat() / outputH.toFloat())
                program.setFloatUniform("uCornerNorm", cornerNorm)
                program.setFloatUniform("uZoom", transform.scale.coerceIn(0.6f, 3.5f))
                program.setFloatUniform("uCos", cos(rad).toFloat())
                program.setFloatUniform("uSin", sin(rad).toFloat())
                program.setFloatUniform("uMirrorX", if (transform.mirrored) -1f else 1f)
                program.setFloatsUniform("uPan", floatArrayOf(transform.offsetXNorm, transform.offsetYNorm))
                program.setFloatUniform("uFlipFrozenY", if (frozenTex != null) 1f else 0f)
                program.setFloatUniform("uPipBorder", if (isPip && idx == 1) 1f else 0f)
                program.setFloatUniform("uPipCos", cos(pipRad).toFloat())
                program.setFloatUniform("uPipSin", sin(pipRad).toFloat())
                program.bindAttributesAndUniforms()
                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            }
            GLES20.glDisable(GLES20.GL_BLEND)
        } catch (e: Exception) {
            throw VideoFrameProcessingException(e, presentationTimeUs)
        }
    }

    private fun releaseSlotVideoSamplers() {
        if (slotVideoSamplers.isNotEmpty()) {
            val ids = slotVideoSamplers.values.map { it.texId }.toIntArray()
            GLES20.glDeleteTextures(ids.size, ids, 0)
            slotVideoSamplers.values.forEach { runCatching { it.retriever.release() } }
            slotVideoSamplers.clear()
        }
    }

    private fun releaseFrozenTextures() {
        if (frozenTexIds.isNotEmpty()) {
            val ids = frozenTexIds.values.toIntArray()
            GLES20.glDeleteTextures(ids.size, ids, 0)
            frozenTexIds.clear()
        }
    }

    override fun release() {
        super.release()
        releaseSlotVideoSamplers()
        releaseFrozenTextures()
        runCatching { glProgram?.delete() }
    }

    companion object {
        private const val VERTEX_SHADER = """
            attribute vec4 aFramePosition;
            varying vec2 vScreenUv;
            void main() {
                gl_Position = aFramePosition;
                // Top-left (0,0) normalized coordinates matching UI Compose & Android Canvas
                vScreenUv = vec2(aFramePosition.x * 0.5 + 0.5, 0.5 - aFramePosition.y * 0.5);
            }
        """

        private const val FRAGMENT_SHADER = """
            precision mediump float;
            uniform sampler2D uTexSampler;
            uniform vec4 uSlotRect;     // left, top, right, bottom in [0..1] top-left space
            uniform vec2 uViewport;
            uniform float uSlotAspect;
            uniform float uVideoAspect;
            uniform float uCornerNorm;
            uniform float uZoom;
            uniform float uCos;
            uniform float uSin;
            uniform float uMirrorX;
            uniform vec2 uPan;
            uniform float uFlipFrozenY;
            uniform float uPipBorder;
            uniform float uPipCos;
            uniform float uPipSin;
            varying vec2 vScreenUv;

            float roundedBoxSdf(vec2 p, vec2 halfSize, float r) {
                vec2 q = abs(p) - halfSize + vec2(r);
                return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
            }

            void main() {
                vec2 slotCenter = vec2((uSlotRect.x + uSlotRect.z) * 0.5, (uSlotRect.y + uSlotRect.w) * 0.5);
                vec2 slotSize = max(vec2(uSlotRect.z - uSlotRect.x, uSlotRect.w - uSlotRect.y), vec2(0.01));

                // Optional floating PiP box rotation around slot center
                vec2 rel = vScreenUv - slotCenter;
                vec2 relMetric = vec2(rel.x * uViewport.x, rel.y * uViewport.y);
                vec2 rotMetric = vec2(
                    relMetric.x * uPipCos - relMetric.y * uPipSin,
                    relMetric.x * uPipSin + relMetric.y * uPipCos
                );
                vec2 slotLocal = vec2(rotMetric.x / (slotSize.x * uViewport.x), rotMetric.y / (slotSize.y * uViewport.y));

                float minSidePx = min(uViewport.x, uViewport.y);
                vec2 pxPos = slotLocal * vec2(slotSize.x * uViewport.x, slotSize.y * uViewport.y);
                vec2 halfBoxPx = vec2(slotSize.x * uViewport.x, slotSize.y * uViewport.y) * 0.5;
                float rPx = clamp(uCornerNorm * minSidePx, 0.0, min(halfBoxPx.x, halfBoxPx.y) * 0.45);
                float distPx = roundedBoxSdf(pxPos, halfBoxPx, rPx);
                if (distPx > 1.2) {
                    discard;
                }
                float alphaMask = 1.0 - smoothstep(-0.8, 1.2, distPx);

                // Center-crop & per-slot zoom, rotate, pan, mirror inside the panel slot
                vec2 centered = (slotLocal - uPan) / max(uZoom, 0.5);
                centered.x *= uMirrorX;
                vec2 metric = vec2(centered.x * uSlotAspect, centered.y);
                vec2 rot = vec2(
                    metric.x * uCos - metric.y * uSin,
                    metric.x * uSin + metric.y * uCos
                );
                vec2 sampleCentered = vec2(rot.x / max(uVideoAspect, 0.1), rot.y);
                // Maintain cover-crop scale against source texture
                float cover = min(1.0, max(uSlotAspect / max(uVideoAspect, 0.1), uVideoAspect / max(uSlotAspect, 0.1)));
                vec2 texUv = sampleCentered / max(cover, 0.35) + vec2(0.5);
                if (uFlipFrozenY < 0.5) {
                    // GL texture coordinates have Y=0 at bottom while vScreenUv has Y=0 at top
                    texUv.y = 1.0 - texUv.y;
                }
                vec4 texColor = texture2D(uTexSampler, clamp(texUv, vec2(0.0), vec2(1.0)));

                if (uPipBorder > 0.5 && distPx > -2.5) {
                    texColor.rgb = mix(texColor.rgb, vec3(1.0), 0.55);
                }
                gl_FragColor = vec4(texColor.rgb, alphaMask);
            }
        """
    }
}

/**
 * Media3 [BitmapOverlay] that renders any active [CameraFrameCustomization] (hollow border,
 * film sprockets, Polaroid mat, Leica footer, Nothing dot-matrix, VHS OSD, Swiss Clock, GPS city,
 * compass heading, altitude, and local weather) cleanly onto recorded/exported MP4 frames with a
 * ticking second-accurate clock.
 */
@UnstableApi
class CameraFrameVideoOverlay(
    private val customization: CameraFrameCustomization,
    private val stampData: CameraLiveStampData,
    private val exifSummary: String,
    private val recordingStartEpochMs: Long,
    targetWidth: Int,
    targetHeight: Int
) : BitmapOverlay() {

    private val overlayScale: Float = run {
        val maxEdge = maxOf(targetWidth, targetHeight).coerceAtLeast(320)
        if (maxEdge > 960) 960f / maxEdge.toFloat() else 1f
    }
    private val renderWidth: Int = (targetWidth * overlayScale).roundToInt().coerceAtLeast(320)
    private val renderHeight: Int = (targetHeight * overlayScale).roundToInt().coerceAtLeast(320)

    private val frameBitmap: Bitmap = Bitmap.createBitmap(
        renderWidth,
        renderHeight,
        Bitmap.Config.ARGB_8888
    )
    private val canvas = Canvas(frameBitmap)
    private var lastRenderedSecond: Long = Long.MIN_VALUE

    override fun getBitmap(presentationTimeUs: Long): Bitmap {
        val sec = (presentationTimeUs.coerceAtLeast(0L) / 1_000_000L)
        if (sec != lastRenderedSecond) {
            lastRenderedSecond = sec
            canvas.drawColor(android.graphics.Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
            val tickingStamp = stampData.copy(
                epochMillis = recordingStartEpochMs + sec * 1_000L
            )
            CameraFrameBitmapRenderer.drawFrameOverlayLayer(
                canvas = canvas,
                w = renderWidth.toFloat(),
                h = renderHeight.toFloat(),
                customization = customization,
                stampData = tickingStamp,
                exifSummary = exifSummary
            )
        }
        return frameBitmap
    }

    override fun release() {
        super.release()
        if (!frameBitmap.isRecycled) {
            frameBitmap.recycle()
        }
    }
}

/**
 * Dual-Camera / Multi-Panel Audio Mix Processor shaping mic balance between Rear/Main ambience
 * (`balance = 0f`), Balanced Dual Mix (`0.5f`), and Front/Voice-Presence clarity (`1f`).
 */
@UnstableApi
class DualCameraAudioMixProcessor(
    private val balanceFrontBack: Float
) : BaseAudioProcessor() {

    private val norm = balanceFrontBack.coerceIn(0f, 1f)
    private val voicePresenceGain = 1.0f + (norm - 0.5f).coerceAtLeast(0f) * 0.42f
    private var prevLeft = 0f
    private var prevRight = 0f

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        return inputAudioFormat
    }

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        prevLeft = 0f
        prevRight = 0f
    }

    override fun onReset() {
        prevLeft = 0f
        prevRight = 0f
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return
        val channels = inputAudioFormat.channelCount.coerceAtLeast(1)
        val out = replaceOutputBuffer(remaining)
        val bytesPerFrame = channels * 2
        val frames = remaining / bytesPerFrame

        // Subtle high-pass vocal sheen when Front/Voice-focused vs warm low-end when Main/Ambience-focused
        val warmthBlend = (0.5f - norm).coerceAtLeast(0f) * 0.25f

        for (i in 0 until frames) {
            for (ch in 0 until channels) {
                val sample = inputBuffer.short.toFloat()
                val prev = if (ch == 0) prevLeft else prevRight
                val smoothed = sample * (1f - warmthBlend) + prev * warmthBlend
                if (ch == 0) prevLeft = smoothed else prevRight = smoothed
                val boosted = (smoothed * voicePresenceGain).toInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                out.putShort(boosted.toShort())
            }
        }
        while (inputBuffer.hasRemaining()) {
            out.put(inputBuffer.get())
        }
        out.flip()
    }
}

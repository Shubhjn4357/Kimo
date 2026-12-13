package com.kimo.feature.camera.effects

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.opengl.GLES20
import android.opengl.GLUtils
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import com.kimo.feature.camera.domain.model.BuiltInGreenScreenBackdrops
import com.kimo.feature.camera.domain.model.CameraEffectKind
import com.kimo.feature.camera.domain.model.CameraEffectSpec
import com.kimo.feature.camera.domain.model.CameraFilterCatalog
import com.kimo.feature.camera.domain.model.CameraFilterPreset
import com.kimo.feature.camera.domain.model.GreenScreenConfig
import com.kimo.feature.camera.domain.model.RetouchConfig
import com.kimo.feature.camera.sensors.HorizonRollTrack
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * Real OpenGL ES 2.0 GPU shader pipeline for Green Screen Chroma-Keying,
 * Camera Filters, Subtle Retouching, and Modular Camera Effects.
 *
 * Used during post-capture Media3 Transformer rendering so recorded MP4 output
 * faithfully reflects the exact visual effects chosen in the camera workspace.
 */
@UnstableApi
class ChromaKeyGlEffect(
    private val config: GreenScreenConfig,
    private val backgroundBitmap: Bitmap? = null,
    private val backgroundVideoPath: String? = null
) : GlEffect {

    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        return ChromaKeyShaderProgram(config, backgroundBitmap, backgroundVideoPath, useHdr)
    }

    override fun isNoOp(inputWidth: Int, inputHeight: Int): Boolean = !config.enabled
}

@UnstableApi
private class ChromaKeyShaderProgram(
    private val config: GreenScreenConfig,
    private val backgroundBitmap: Bitmap?,
    private val backgroundVideoPath: String?,
    useHdr: Boolean
) : BaseGlShaderProgram(useHdr, 1) {

    private var glProgram: GlProgram? = null
    private var bgTexId: Int = 0
    private var hasBgTex: Float = 0f
    private var videoBackdropRetriever: MediaMetadataRetriever? = null
    private var videoBackdropDurationUs: Long = 0L
    private var lastVideoFrameBucket: Long = -1L

    init {
        try {
            val program = GlProgram(VERTEX_SHADER, FRAGMENT_SHADER)
            program.setBufferAttribute(
                "aFramePosition",
                GlUtil.getNormalizedCoordinateBounds(),
                GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE
            )
            program.setFloatsUniform("uTexTransformationMatrix", GlUtil.create4x4IdentityMatrix())
            glProgram = program

            if (backgroundBitmap != null && !backgroundBitmap.isRecycled) {
                uploadBitmapToBgTexture(backgroundBitmap)
            } else if (!backgroundVideoPath.isNullOrBlank() && File(backgroundVideoPath).exists()) {
                runCatching {
                    val retriever = MediaMetadataRetriever().apply {
                        setDataSource(backgroundVideoPath)
                    }
                    val durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                        ?.toLongOrNull()?.coerceAtLeast(500L) ?: 3_000L
                    videoBackdropRetriever = retriever
                    videoBackdropDurationUs = durMs * 1000L
                    // Pre-upload frame 0 immediately so even first frame has crisp backdrop
                    uploadVideoBackdropFrameAt(0L)
                }
            }
        } catch (e: Exception) {
            throw VideoFrameProcessingException(e)
        }
    }

    private fun ensureBgTextureAllocated() {
        if (bgTexId != 0) return
        val tex = IntArray(1)
        GLES20.glGenTextures(1, tex, 0)
        bgTexId = tex[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, bgTexId)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
    }

    private fun uploadBitmapToBgTexture(bitmap: Bitmap) {
        ensureBgTextureAllocated()
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, bgTexId)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
        hasBgTex = 1f
    }

    private fun uploadVideoBackdropFrameAt(presentationTimeUs: Long) {
        val retriever = videoBackdropRetriever ?: return
        val dur = videoBackdropDurationUs.coerceAtLeast(500_000L)
        val loopedUs = ((presentationTimeUs.coerceAtLeast(0L)) % dur)
        // Quantize to ~30fps buckets (33ms) for smooth motion without per-frame decode overhead
        val bucket = loopedUs / 33_333L
        if (bucket == lastVideoFrameBucket) return
        lastVideoFrameBucket = bucket

        val frame = runCatching {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(loopedUs, MediaMetadataRetriever.OPTION_CLOSEST, 720, 1280)
            } else {
                retriever.getFrameAtTime(loopedUs, MediaMetadataRetriever.OPTION_CLOSEST)
            }
        }.getOrNull() ?: return

        try {
            uploadBitmapToBgTexture(frame)
        } finally {
            frame.recycle()
        }
    }

    override fun configure(inputWidth: Int, inputHeight: Int): Size = Size(inputWidth, inputHeight)

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        val program = glProgram ?: return
        try {
            if (videoBackdropRetriever != null) {
                uploadVideoBackdropFrameAt(presentationTimeUs)
            }
            val preset = BuiltInGreenScreenBackdrops.byId(config.backdropPresetId)
            val topHex = config.customBackdropColorHex ?: preset.topHex
            val botHex = config.customBackdropColorHex ?: preset.bottomHex
            val topR = ((topHex shr 16) and 0xFF) / 255f
            val topG = ((topHex shr 8) and 0xFF) / 255f
            val topB = (topHex and 0xFF) / 255f
            val botR = ((botHex shr 16) and 0xFF) / 255f
            val botG = ((botHex shr 8) and 0xFF) / 255f
            val botB = (botHex and 0xFF) / 255f
            val (keyR, keyG, keyB) = config.effectiveKeyRgb()

            program.use()
            program.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
            program.setSamplerTexIdUniform("uBgSampler", if (bgTexId != 0) bgTexId else inputTexId, 1)
            program.setFloatUniform("uHasBg", hasBgTex)
            program.setFloatUniform("uCutoutMode", if (config.useOfflinePersonSegmentation) 1f else 0f)
            program.setFloatsUniform("uBgTopColor", floatArrayOf(topR, topG, topB))
            program.setFloatsUniform("uBgBotColor", floatArrayOf(botR, botG, botB))
            program.setFloatsUniform(
                "uKeyColor",
                floatArrayOf(keyR, keyG, keyB)
            )
            program.setFloatUniform("uThreshold", config.threshold.coerceIn(0.05f, 0.85f))
            program.setFloatUniform("uSoftness", config.edgeSoftness.coerceIn(0.01f, 0.45f))
            program.setFloatUniform("uSpill", config.spillSuppression.coerceIn(0f, 1f))
            program.setFloatUniform("uBgScale", config.backgroundScale.coerceIn(0.5f, 2.5f))
            program.setFloatsUniform(
                "uBgOffset",
                floatArrayOf(config.backgroundOffsetX, config.backgroundOffsetY)
            )
            program.setFloatUniform("uSubjectScale", config.subjectScale.coerceIn(0.5f, 2.2f))
            program.bindAttributesAndUniforms()
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        } catch (e: Exception) {
            throw VideoFrameProcessingException(e, presentationTimeUs)
        }
    }

    override fun release() {
        super.release()
        runCatching { videoBackdropRetriever?.release() }
        videoBackdropRetriever = null
        runCatching { glProgram?.delete() }
        if (bgTexId != 0) {
            GLES20.glDeleteTextures(1, intArrayOf(bgTexId), 0)
            bgTexId = 0
        }
    }

    companion object {
        private const val VERTEX_SHADER = """
            attribute vec4 aFramePosition;
            uniform mat4 uTexTransformationMatrix;
            varying vec2 vTexSamplingCoord;
            void main() {
                gl_Position = aFramePosition;
                vec4 texCoord = vec4(aFramePosition.x * 0.5 + 0.5, aFramePosition.y * 0.5 + 0.5, 0.0, 1.0);
                vTexSamplingCoord = (uTexTransformationMatrix * texCoord).xy;
            }
        """

        private const val FRAGMENT_SHADER = """
            precision mediump float;
            uniform sampler2D uTexSampler;
            uniform sampler2D uBgSampler;
            uniform float uHasBg;
            uniform float uCutoutMode;
            uniform vec3 uBgTopColor;
            uniform vec3 uBgBotColor;
            uniform vec3 uKeyColor;
            uniform float uThreshold;
            uniform float uSoftness;
            uniform float uSpill;
            uniform float uBgScale;
            uniform vec2 uBgOffset;
            uniform float uSubjectScale;
            varying vec2 vTexSamplingCoord;

            vec2 rgbToCbCr(vec3 rgb) {
                float cb = -0.168736 * rgb.r - 0.331264 * rgb.g + 0.5 * rgb.b;
                float cr = 0.5 * rgb.r - 0.418688 * rgb.g - 0.081312 * rgb.b;
                return vec2(cb, cr);
            }

            void main() {
                vec2 fgUv = (vTexSamplingCoord - vec2(0.5)) / max(uSubjectScale, 0.5) + vec2(0.5);
                float inBounds = step(0.0, fgUv.x) * step(fgUv.x, 1.0) * step(0.0, fgUv.y) * step(fgUv.y, 1.0);
                vec4 fg = texture2D(uTexSampler, clamp(fgUv, vec2(0.0), vec2(1.0)));

                float mask = 1.0;
                vec3 fgClean = fg.rgb;
                if (uCutoutMode > 0.5) {
                    vec3 bgTL = texture2D(uTexSampler, vec2(0.06, 0.92)).rgb;
                    vec3 bgTR = texture2D(uTexSampler, vec2(0.94, 0.92)).rgb;
                    vec3 bgML = texture2D(uTexSampler, vec2(0.05, 0.58)).rgb;
                    vec3 bgMR = texture2D(uTexSampler, vec2(0.95, 0.58)).rgb;
                    float dBg = min(min(distance(fg.rgb, bgTL), distance(fg.rgb, bgTR)),
                                    min(distance(fg.rgb, bgML), distance(fg.rgb, bgMR)));
                    vec2 p = vec2((fgUv.x - 0.5) / 0.34, (fgUv.y - 0.38) / 0.48);
                    float portraitPrior = 1.0 - smoothstep(0.58, 1.18, length(p));
                    float skinCue = smoothstep(0.03, 0.18, fg.r - fg.b) * smoothstep(0.15, 0.55, fg.r);
                    float score = dBg * 1.45 + portraitPrior * 0.52 + skinCue * 0.22;
                    float cut = clamp(0.42 + (uThreshold - 0.36) * 0.8, 0.18, 0.82);
                    float feather = clamp(uSoftness * 1.1, 0.06, 0.30);
                    mask = smoothstep(cut, cut + feather, score) * inBounds;
                } else {
                    vec2 fgChroma = rgbToCbCr(fg.rgb);
                    vec2 keyChroma = rgbToCbCr(uKeyColor);
                    float dist = distance(fgChroma, keyChroma);
                    float soft = max(uSoftness, 0.02);
                    mask = smoothstep(uThreshold, uThreshold + soft, dist) * inBounds;
                    if (uSpill > 0.01) {
                        float edgeFactor = mix(1.0, 0.42, mask) * uSpill;
                        float origLuma = dot(fgClean, vec3(0.299, 0.587, 0.114));
                        if (uKeyColor.g >= uKeyColor.b && uKeyColor.g >= uKeyColor.r) {
                            float limitG = (fgClean.r + fgClean.b) * 0.5;
                            float spillAmt = max(0.0, fgClean.g - limitG);
                            fgClean.g -= spillAmt * edgeFactor;
                        } else if (uKeyColor.b >= uKeyColor.r && uKeyColor.b >= uKeyColor.g) {
                            float limitB = (fgClean.r + fgClean.g) * 0.5;
                            float spillAmt = max(0.0, fgClean.b - limitB);
                            fgClean.b -= spillAmt * edgeFactor;
                        } else {
                            float limitR = (fgClean.g + fgClean.b) * 0.5;
                            float spillAmt = max(0.0, fgClean.r - limitR);
                            fgClean.r -= spillAmt * edgeFactor;
                        }
                        float newLuma = dot(fgClean, vec3(0.299, 0.587, 0.114));
                        fgClean = clamp(fgClean + vec3((origLuma - newLuma) * 0.35), 0.0, 1.0);
                    }
                }

                vec2 bgUv = (vTexSamplingCoord - vec2(0.5)) / uBgScale + vec2(0.5) - uBgOffset;
                vec3 presetBg = mix(uBgBotColor, uBgTopColor, clamp(vTexSamplingCoord.y, 0.0, 1.0));
                vec3 bgColor = uHasBg > 0.5
                    ? texture2D(uBgSampler, clamp(bgUv, vec2(0.0), vec2(1.0))).rgb
                    : presetBg;

                vec3 finalRgb = mix(bgColor, fgClean, mask);
                gl_FragColor = vec4(finalRgb, 1.0);
            }
        """
    }
}

/**
 * Frame-accurate OpenGL ES 2.0 Horizontal Lock shader (fixes CAM-01 preview-to-recording parity).
 * Counter-rotates every recorded video frame by the timestamp-interpolated roll telemetry
 * and applies dynamic inscribed crop scaling so zero black corners appear.
 */
@UnstableApi
class HorizonLockGlEffect(
    private val rollTrack: HorizonRollTrack
) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        return HorizonLockShaderProgram(rollTrack, useHdr)
    }

    override fun isNoOp(inputWidth: Int, inputHeight: Int): Boolean = !rollTrack.hasMeaningfulMotion()
}

@UnstableApi
private class HorizonLockShaderProgram(
    private val rollTrack: HorizonRollTrack,
    useHdr: Boolean
) : BaseGlShaderProgram(useHdr, 1) {

    private var glProgram: GlProgram? = null
    private var frameAspect: Float = 9f / 16f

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
        frameAspect = if (inputHeight > 0) inputWidth.toFloat() / inputHeight.toFloat() else (9f / 16f)
        return Size(inputWidth, inputHeight)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        val program = glProgram ?: return
        try {
            val sample = rollTrack.sampleAtTimeUs(presentationTimeUs)
            val rollDeg = sample.rollDegrees
            val rad = (-rollDeg * PI / 180.0)
            val cropScale = (HorizonRollTrack.computeAdaptiveCropScale(rollDeg, frameAspect) * 1.04f)
                .coerceIn(1.04f, 2.60f)

            program.use()
            program.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
            program.setFloatUniform("uCos", cos(rad).toFloat())
            program.setFloatUniform("uSin", sin(rad).toFloat())
            program.setFloatUniform("uScale", cropScale)
            program.setFloatUniform("uAspect", frameAspect)
            program.setFloatsUniform("uOffset", floatArrayOf(sample.shakeOffsetX, -sample.shakeOffsetY))
            program.bindAttributesAndUniforms()
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        } catch (e: Exception) {
            throw VideoFrameProcessingException(e, presentationTimeUs)
        }
    }

    override fun release() {
        super.release()
        runCatching { glProgram?.delete() }
    }

    companion object {
        private const val VERTEX_SHADER = """
            attribute vec4 aFramePosition;
            varying vec2 vTexSamplingCoord;
            void main() {
                gl_Position = aFramePosition;
                vTexSamplingCoord = vec2(aFramePosition.x * 0.5 + 0.5, aFramePosition.y * 0.5 + 0.5);
            }
        """

        private const val FRAGMENT_SHADER = """
            precision mediump float;
            uniform sampler2D uTexSampler;
            uniform float uCos;
            uniform float uSin;
            uniform float uScale;
            uniform float uAspect;
            uniform vec2 uOffset;
            varying vec2 vTexSamplingCoord;

            void main() {
                vec2 centered = (vTexSamplingCoord - vec2(0.5) - uOffset) / max(uScale, 1.0);
                // Aspect-corrected rotation preserves square pixels without shearing
                vec2 metric = vec2(centered.x * uAspect, centered.y);
                vec2 rotated = vec2(
                    metric.x * uCos - metric.y * uSin,
                    metric.x * uSin + metric.y * uCos
                );
                vec2 uv = vec2(rotated.x / max(uAspect, 0.1), rotated.y) + vec2(0.5);
                gl_FragColor = texture2D(uTexSampler, clamp(uv, vec2(0.0), vec2(1.0)));
            }
        """
    }
}

@UnstableApi
class CameraLookRetouchGlEffect(
    private val filter: CameraFilterPreset,
    private val filterIntensity: Float,
    private val retouch: RetouchConfig,
    private val effect: CameraEffectSpec,
    private val cineMistIntensity: Float = 0f
) : GlEffect {

    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        return CameraLookRetouchShaderProgram(filter, filterIntensity, retouch, effect, cineMistIntensity, useHdr)
    }

    override fun isNoOp(inputWidth: Int, inputHeight: Int): Boolean {
        val noFilter = filter.id == CameraFilterCatalog.NONE.id || filterIntensity <= 0.01f
        val noRetouch = retouch.isDefault
        val noEffect = !effect.enabled || effect.kind == CameraEffectKind.NONE || effect.intensity <= 0.01f
        val noMist = cineMistIntensity <= 0.01f
        return noFilter && noRetouch && noEffect && noMist
    }
}

@UnstableApi
private class CameraLookRetouchShaderProgram(
    private val filter: CameraFilterPreset,
    private val filterIntensity: Float,
    private val retouch: RetouchConfig,
    private val effect: CameraEffectSpec,
    private val cineMistIntensity: Float,
    useHdr: Boolean
) : BaseGlShaderProgram(useHdr, 1) {

    private var glProgram: GlProgram? = null

    init {
        try {
            val program = GlProgram(VERTEX_SHADER, FRAGMENT_SHADER)
            program.setBufferAttribute(
                "aFramePosition",
                GlUtil.getNormalizedCoordinateBounds(),
                GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE
            )
            program.setFloatsUniform("uTexTransformationMatrix", GlUtil.create4x4IdentityMatrix())
            glProgram = program
        } catch (e: Exception) {
            throw VideoFrameProcessingException(e)
        }
    }

    override fun configure(inputWidth: Int, inputHeight: Int): Size = Size(inputWidth, inputHeight)

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        val program = glProgram ?: return
        try {
            val fi = if (filter.id == CameraFilterCatalog.NONE.id) 0f else filterIntensity.coerceIn(0f, 1f)
            val exposure = filter.exposure * fi + if (retouch.enabled) retouch.exposure + retouch.brightness * 0.6f else 0f
            val contrast = 1f + (filter.contrast - 1f) * fi + if (retouch.enabled) retouch.contrast else 0f
            val saturation = 1f + (filter.saturation - 1f) * fi
            val warmth = filter.warmth * fi + if (retouch.enabled) retouch.colorBalance else 0f
            val vignette = (filter.vignette * fi + if (effect.enabled && effect.kind == CameraEffectKind.SOFT_VIGNETTE) effect.intensity * 0.65f else 0f)
                .coerceIn(0f, 0.88f)
            val smooth = if (retouch.enabled) retouch.skinSmoothing.coerceIn(0f, 1f) else 0f
            val glow = if (effect.enabled && effect.kind == CameraEffectKind.GLOW_HALATION) effect.intensity.coerceIn(0f, 1f) else 0f
            val grain = if (effect.enabled && effect.kind == CameraEffectKind.SUBTLE_GRAIN) effect.intensity.coerceIn(0f, 1f) else 0f
            val splitTone = if (effect.enabled && effect.kind == CameraEffectKind.SPLIT_TONE) effect.intensity.coerceIn(0f, 1f) else 0f
            val mist = cineMistIntensity.coerceIn(0f, 1f)
            val timeSeed = ((presentationTimeUs / 33_333L) % 997L).toFloat() * 0.137f

            program.use()
            program.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
            program.setFloatUniform("uExposure", exposure)
            program.setFloatUniform("uContrast", contrast.coerceIn(0.4f, 2.0f))
            program.setFloatUniform("uSaturation", saturation.coerceIn(0f, 2.0f))
            program.setFloatUniform("uWarmth", warmth.coerceIn(-0.6f, 0.6f))
            program.setFloatUniform("uVignette", vignette)
            program.setFloatUniform("uSkinSmooth", smooth)
            program.setFloatUniform("uGlow", glow)
            program.setFloatUniform("uGrain", grain)
            program.setFloatUniform("uSplitTone", splitTone)
            program.setFloatUniform("uCineMist", mist)
            program.setFloatUniform("uTimeSeed", timeSeed)
            program.bindAttributesAndUniforms()
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        } catch (e: Exception) {
            throw VideoFrameProcessingException(e, presentationTimeUs)
        }
    }

    override fun release() {
        super.release()
        runCatching { glProgram?.delete() }
    }

    companion object {
        private const val VERTEX_SHADER = """
            attribute vec4 aFramePosition;
            uniform mat4 uTexTransformationMatrix;
            varying vec2 vTexSamplingCoord;
            void main() {
                gl_Position = aFramePosition;
                vec4 texCoord = vec4(aFramePosition.x * 0.5 + 0.5, aFramePosition.y * 0.5 + 0.5, 0.0, 1.0);
                vTexSamplingCoord = (uTexTransformationMatrix * texCoord).xy;
            }
        """

        private const val FRAGMENT_SHADER = """
            precision mediump float;
            uniform sampler2D uTexSampler;
            uniform float uExposure;
            uniform float uContrast;
            uniform float uSaturation;
            uniform float uWarmth;
            uniform float uVignette;
            uniform float uSkinSmooth;
            uniform float uGlow;
            uniform float uGrain;
            uniform float uSplitTone;
            uniform float uCineMist;
            uniform float uTimeSeed;
            varying vec2 vTexSamplingCoord;

            float hashGrain(vec2 p) {
                vec3 p3 = fract(vec3(p.xyx) * 0.1031);
                p3 += dot(p3, p3.yzx + 33.33);
                return fract((p3.x + p3.y) * p3.z);
            }

            void main() {
                vec4 base = texture2D(uTexSampler, vTexSamplingCoord);
                vec3 col = base.rgb;

                // Subtle bilateral-like skin smoothing when retouch enabled
                if (uSkinSmooth > 0.01) {
                    vec2 stepUv = vec2(0.0025, 0.0025);
                    vec3 avg = (
                        texture2D(uTexSampler, vTexSamplingCoord + vec2(stepUv.x, 0.0)).rgb +
                        texture2D(uTexSampler, vTexSamplingCoord - vec2(stepUv.x, 0.0)).rgb +
                        texture2D(uTexSampler, vTexSamplingCoord + vec2(0.0, stepUv.y)).rgb +
                        texture2D(uTexSampler, vTexSamplingCoord - vec2(0.0, stepUv.y)).rgb
                    ) * 0.25;
                    float edgeDiff = length(col - avg);
                    float skinLike = smoothstep(0.02, 0.14, col.r - col.b);
                    float weight = clamp(1.0 - edgeDiff * 6.0, 0.0, 1.0) * skinLike * uSkinSmooth * 0.55;
                    col = mix(col, avg, weight);
                }

                // Exposure & contrast
                col = col * pow(2.0, uExposure);
                col = (col - 0.5) * uContrast + 0.5;

                // Saturation
                float luma = dot(col, vec3(0.2126, 0.7152, 0.0722));
                col = mix(vec3(luma), col, uSaturation);

                // Warmth / Color balance
                col.r += uWarmth * 0.16;
                col.b -= uWarmth * 0.16;

                // Teal-shadow / golden-highlight split toning
                if (uSplitTone > 0.01) {
                    float shadowMask = 1.0 - smoothstep(0.18, 0.62, luma);
                    float hiMask = smoothstep(0.45, 0.90, luma);
                    vec3 tealTint = vec3(-0.08, 0.04, 0.11);
                    vec3 goldTint = vec3(0.12, 0.06, -0.08);
                    col += (tealTint * shadowMask + goldTint * hiMask) * uSplitTone;
                }

                // Soft film halation glow (crimson-amber highlight bleed)
                if (uGlow > 0.01) {
                    vec2 hStep = vec2(0.0045, 0.0045);
                    vec3 hBlur = (
                        texture2D(uTexSampler, vTexSamplingCoord + vec2(hStep.x, hStep.y)).rgb +
                        texture2D(uTexSampler, vTexSamplingCoord + vec2(-hStep.x, hStep.y)).rgb +
                        texture2D(uTexSampler, vTexSamplingCoord + vec2(hStep.x, -hStep.y)).rgb +
                        texture2D(uTexSampler, vTexSamplingCoord + vec2(-hStep.x, -hStep.y)).rgb
                    ) * 0.25;
                    float hLuma = dot(hBlur, vec3(0.2126, 0.7152, 0.0722));
                    float bright = smoothstep(0.60, 0.98, max(luma, hLuma));
                    col += vec3(1.0, 0.78, 0.62) * bright * uGlow * 0.22;
                }

                // Black Pro-Mist optical bloom & lifted shadow haze
                if (uCineMist > 0.01) {
                    vec2 mStep = vec2(0.006, 0.006);
                    vec3 mBlur = (
                        texture2D(uTexSampler, vTexSamplingCoord + vec2(mStep.x, 0.0)).rgb +
                        texture2D(uTexSampler, vTexSamplingCoord - vec2(mStep.x, 0.0)).rgb +
                        texture2D(uTexSampler, vTexSamplingCoord + vec2(0.0, mStep.y)).rgb +
                        texture2D(uTexSampler, vTexSamplingCoord - vec2(0.0, mStep.y)).rgb
                    ) * 0.25;
                    float mBright = smoothstep(0.50, 0.95, dot(mBlur, vec3(0.2126, 0.7152, 0.0722)));
                    col = mix(col, max(col, mBlur + vec3(0.06, 0.055, 0.05)), mBright * uCineMist * 0.50);
                    col = col * (1.0 - 0.08 * uCineMist) + vec3(0.03 * uCineMist);
                }

                // 35mm organic film grain & soft matte roll-off
                if (uGrain > 0.01) {
                    float n = hashGrain(vTexSamplingCoord * vec2(420.0, 740.0) + vec2(uTimeSeed, uTimeSeed * 1.7)) - 0.5;
                    float midMask = 1.0 - abs(luma - 0.5) * 1.4;
                    col += vec3(n) * (0.14 * uGrain * clamp(midMask, 0.35, 1.0));
                    col = mix(col, col * 0.94 + vec3(0.035), uGrain * 0.35);
                }

                // Cinema vignette
                if (uVignette > 0.01) {
                    float d = distance(vTexSamplingCoord, vec2(0.5));
                    float v = smoothstep(0.35, 0.88, d);
                    col *= (1.0 - v * uVignette);
                }

                gl_FragColor = vec4(clamp(col, 0.0, 1.0), base.a);
            }
        """
    }
}

object CameraVisualPreviewHelper {
    fun loadBackgroundBitmap(path: String?): Bitmap? {
        if (path.isNullOrBlank()) return null
        val file = File(path)
        if (!file.exists() || file.length() <= 0L) return null
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        var sample = 1
        while (opts.outWidth / sample > 1280 || opts.outHeight / sample > 1280) {
            sample *= 2
        }
        return BitmapFactory.decodeFile(
            file.absolutePath,
            BitmapFactory.Options().apply { inSampleSize = sample }
        )
    }

    /**
     * Builds a lightweight Compose ColorFilter approximation for filter swatches & thumbnail previews.
     */
    fun buildColorFilter(
        filter: CameraFilterPreset,
        intensity: Float,
        retouch: RetouchConfig
    ): ColorFilter? {
        val fi = if (filter.id == CameraFilterCatalog.NONE.id) 0f else intensity.coerceIn(0f, 1f)
        if (fi <= 0.01f && retouch.isDefault) return null

        val expGain = 2f.pow(filter.exposure * fi + if (retouch.enabled) retouch.exposure + retouch.brightness * 0.5f else 0f)
        val contrast = (1f + (filter.contrast - 1f) * fi + if (retouch.enabled) retouch.contrast else 0f).coerceIn(0.5f, 1.8f)
        val sat = (1f + (filter.saturation - 1f) * fi).coerceIn(0f, 2f)
        val warm = (filter.warmth * fi + if (retouch.enabled) retouch.colorBalance else 0f).coerceIn(-0.5f, 0.5f)

        val satMatrix = ColorMatrix().apply { setToSaturation(sat) }
        val scale = expGain * contrast
        val translate = 128f * (1f - contrast)
        val adj = ColorMatrix(
            floatArrayOf(
                scale * (1f + warm * 0.18f), 0f, 0f, 0f, translate + warm * 14f,
                0f, scale, 0f, 0f, translate,
                0f, 0f, scale * (1f - warm * 0.18f), 0f, translate - warm * 14f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        satMatrix.timesAssign(adj)
        return ColorFilter.colorMatrix(satMatrix)
    }
}

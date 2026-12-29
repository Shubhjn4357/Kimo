package com.kimo.core.rendering

import android.content.Context
import android.opengl.GLES20
import androidx.annotation.OptIn
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram

/**
 * Pure math and asset-loading helpers for [TimedShaderEffect].
 */
object TimedShaderMath {
    const val VERTEX_SHADER_PATH = "shaders/kimo_quad.vert"

    fun isActiveAt(startUs: Long, endUs: Long, presentationTimeUs: Long): Boolean {
        if (endUs <= startUs) return false
        return presentationTimeUs in startUs..endUs
    }

    fun evaluateTimedProgress(startUs: Long, endUs: Long, presentationTimeUs: Long): Float {
        if (endUs <= startUs) return 0f
        if (presentationTimeUs < startUs) return 0f
        if (presentationTimeUs > endUs) return 1f
        return ((presentationTimeUs - startUs).toFloat() / (endUs - startUs).toFloat()).coerceIn(0f, 1f)
    }

    fun loadShaderAsset(context: Context, assetPath: String): String {
        return context.assets.open(assetPath).bufferedReader().use { it.readText() }
    }
}

/**
 * Reusable time-windowed Media3 [GlEffect] executing any GLSL ES 3.00 fragment shader
 * from `assets/shaders/` identically inside both `CompositionPlayer` preview and `Transformer` export.
 * Outside `[startUs, endUs]`, `uProgress` collapses to `0f` so frames pass through untouched.
 */
@OptIn(UnstableApi::class)
class TimedShaderEffect(
    private val shaderType: BarsolShaderType,
    private val startUs: Long,
    private val endUs: Long,
    private val intensity: Float = 1.0f
) : GlEffect {

    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        return TimedGlShaderProgram(
            context = context,
            shaderType = shaderType,
            startUs = startUs,
            endUs = endUs,
            intensity = intensity,
            useHdr = useHdr
        )
    }

    override fun isNoOp(inputWidth: Int, inputHeight: Int): Boolean {
        return endUs <= startUs || intensity <= 0.005f
    }
}

@OptIn(UnstableApi::class)
private class TimedGlShaderProgram(
    context: Context,
    private val shaderType: BarsolShaderType,
    private val startUs: Long,
    private val endUs: Long,
    private val intensity: Float,
    useHdr: Boolean
) : BaseGlShaderProgram(useHdr, 1) {

    private val glProgram: GlProgram = try {
        val vert = TimedShaderMath.loadShaderAsset(context, TimedShaderMath.VERTEX_SHADER_PATH)
        val frag = TimedShaderMath.loadShaderAsset(context, shaderType.fragmentAssetPath)
        GlProgram(vert, frag).apply {
            setBufferAttribute(
                "aFramePosition",
                GlUtil.getNormalizedCoordinateBounds(),
                GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE
            )
            setFloatsUniform("uTransformationMatrix", GlUtil.create4x4IdentityMatrix())
            setFloatsUniform("uTexTransformationMatrix", GlUtil.create4x4IdentityMatrix())
        }
    } catch (e: Exception) {
        throw VideoFrameProcessingException(e)
    }

    private var outWidth = 1080f
    private var outHeight = 1920f

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        val w = inputWidth.coerceAtLeast(1)
        val h = inputHeight.coerceAtLeast(1)
        outWidth = w.toFloat()
        outHeight = h.toFloat()
        return Size(w, h)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        try {
            val active = TimedShaderMath.isActiveAt(startUs, endUs, presentationTimeUs)
            val progress = if (active) {
                TimedShaderMath.evaluateTimedProgress(startUs, endUs, presentationTimeUs)
            } else {
                0f
            }
            val effIntensity = if (active) intensity.coerceIn(0f, 1.5f) else 0f

            glProgram.use()
            glProgram.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
            glProgram.setFloatUniform("uProgress", progress)
            glProgram.setFloatUniform("uIntensity", effIntensity)
            glProgram.setFloatsUniform("uResolution", floatArrayOf(outWidth, outHeight))
            glProgram.bindAttributesAndUniforms()
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            GlUtil.checkGlError()
        } catch (e: Exception) {
            throw VideoFrameProcessingException(e)
        }
    }

    override fun release() {
        super.release()
        runCatching { glProgram.delete() }
    }
}

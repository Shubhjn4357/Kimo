package com.kimo.feature.camera.effects

import android.content.Context
import android.net.Uri
import android.opengl.EGL14
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES20
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.StringReader
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.floor
import kotlin.math.min

/**
 * Built-in or user-imported `.cube` 3D LUT preset stored inside [CubeLutAtlas].
 */
data class NothingFilterPreset(
    val id: String,
    val name: String,
    val atlasSlot: Int,
    val isCustomCube: Boolean = false
)

/**
 * Shared scroll/layout geometry streamed lock-free from Compose into the OpenGL HandlerThread
 * so Pass 2 renders only the 5–6 currently visible live filter tiles onto a single EGLSurface.
 */
data class StripLayoutState(
    @Volatile var isVisible: Boolean = false,
    @Volatile var scrollOffsetPx: Float = 0f,
    @Volatile var tileWidthPx: Int = 140,
    @Volatile var tileGapPx: Int = 16,
    @Volatile var leftPaddingPx: Int = 0,
    @Volatile var filterCount: Int = 8
)

/**
 * Nothing Camera-style 2D-unwrapped 3D LUT Texture Atlas (`(N*N) x (N*maxSlots)` RGBA).
 *
 * Packs up to [maxSlots] industry-standard 33x33x33 `.cube` 3D LUTs into a single resident
 * OpenGL ES 2.0 `GL_TEXTURE_2D` (~2.2 MB in VRAM for 16 slots at 33³), enabling zero-rebind
 * single-pass grading for the main viewfinder, VideoCapture MP4, and the live multi-tile strip.
 */
class CubeLutAtlas(
    val lutSize: Int = DEFAULT_LUT_SIZE,
    val maxSlots: Int = DEFAULT_MAX_SLOTS
) {
    val atlasWidth: Int = lutSize * lutSize     // 1089 px for 33³
    val atlasHeight: Int = lutSize * maxSlots   // 528 px for 16 slots
    var textureId: Int = 0
        private set

    /** Call once on the GL HandlerThread during renderer initialization. */
    fun initGlTexture(): Int {
        if (textureId != 0) return textureId
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        textureId = ids[0]

        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 1)

        GLES20.glTexImage2D(
            GLES20.GL_TEXTURE_2D,
            0,
            GLES20.GL_RGBA,
            atlasWidth,
            atlasHeight,
            0,
            GLES20.GL_RGBA,
            GLES20.GL_UNSIGNED_BYTE,
            null
        )

        // Pre-populate built-in Nothing-inspired monochrome & filmic presets (slots 0..7)
        uploadSlot(0, generateProceduralLut { r, g, b -> Triple(r, g, b) })
        uploadSlot(1, generateProceduralLut { r, g, b ->
            // B&W Film: crisp high-contrast silver monochrome
            val y = 0.299f * r + 0.587f * g + 0.114f * b
            val c = ((y - 0.5f) * 1.28f + 0.5f).coerceIn(0f, 1f)
            Triple(c, c, c)
        })
        uploadSlot(2, generateProceduralLut { r, g, b ->
            // Warm Gold: golden highlights with softly muted cyan shadows
            Triple(
                (r * 1.08f + 0.01f).coerceIn(0f, 1f),
                (g * 1.02f).coerceIn(0f, 1f),
                (b * 0.88f + 0.03f).coerceIn(0f, 1f)
            )
        })
        uploadSlot(3, generateProceduralLut { r, g, b ->
            // Silver Street: cool desaturated street-photography curve
            val y = 0.299f * r + 0.587f * g + 0.114f * b
            Triple(
                (y * 0.72f + r * 0.28f).coerceIn(0f, 1f),
                (y * 0.70f + g * 0.30f).coerceIn(0f, 1f),
                (y * 0.65f + b * 0.35f + 0.02f).coerceIn(0f, 1f)
            )
        })
        uploadSlot(4, generateProceduralLut { r, g, b ->
            // Positive Slide: punchy slide-film S-curve contrast and shadow depth
            fun sCurve(v: Float) = (v * v * (3f - 2f * v)).coerceIn(0f, 1f)
            Triple(sCurve(r), sCurve(g), sCurve(b))
        })
        uploadSlot(5, generateProceduralLut { r, g, b ->
            // Teal & Amber: cinema shadow teal push + amber skin/highlight warmth
            val luma = 0.299f * r + 0.587f * g + 0.114f * b
            val hi = ((luma - 0.35f) / 0.65f).coerceIn(0f, 1f)
            val sh = (1f - hi)
            Triple(
                (r * (1.0f + 0.10f * hi) - 0.03f * sh).coerceIn(0f, 1f),
                (g * 1.01f + 0.02f * sh).coerceIn(0f, 1f),
                (b * (1.0f - 0.10f * hi) + 0.06f * sh).coerceIn(0f, 1f)
            )
        })
        uploadSlot(6, generateProceduralLut { r, g, b ->
            // Kodak 400: warm lifted matte shadows + subtle pastel roll-off
            Triple(
                (r * 0.94f + 0.045f).coerceIn(0f, 1f),
                (g * 0.92f + 0.035f).coerceIn(0f, 1f),
                (b * 0.84f + 0.055f).coerceIn(0f, 1f)
            )
        })
        uploadSlot(7, generateProceduralLut { r, g, b ->
            // Tokyo Neon: vivid magenta/cyan night pop with crisp dark shadows
            val rr = ((r - 0.45f) * 1.18f + 0.48f).coerceIn(0f, 1f)
            val gg = ((g - 0.50f) * 1.06f + 0.48f).coerceIn(0f, 1f)
            val bb = ((b - 0.46f) * 1.22f + 0.52f).coerceIn(0f, 1f)
            Triple(rr, gg, bb)
        })
        GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 4)

        return textureId
    }

    /** Upload one unpacked `(lutSize*lutSize) x lutSize` RGBA slice into [slot] on the GL thread. */
    fun uploadSlot(slot: Int, rgbaSlice: ByteBuffer) {
        if (textureId == 0) return
        require(slot in 0 until maxSlots) { "LUT slot $slot out of bounds (0 until $maxSlots)" }
        rgbaSlice.position(0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId)
        GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 1)
        GLES20.glTexSubImage2D(
            GLES20.GL_TEXTURE_2D,
            0,
            0,
            slot * lutSize,
            atlasWidth,
            lutSize,
            GLES20.GL_RGBA,
            GLES20.GL_UNSIGNED_BYTE,
            rgbaSlice
        )
        GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 4)
    }

    /** Parse any standard `.cube` file (17³, 32³, 33³, etc.) from SAF [uri] on Dispatchers.IO. */
    fun parseCubeUri(context: Context, uri: Uri): ParsedCubeLut {
        var title: String? = null
        val text = context.contentResolver.openInputStream(uri)?.use { stream ->
            BufferedReader(InputStreamReader(stream)).readText()
        } ?: error("Cannot open .cube file")
        val parsed = parseCubeText(text)
        title = parsed.title
        return parsed.copy(title = title)
    }

    data class ParsedCubeLut(
        val title: String?,
        val sourceSize: Int,
        val rgbaSlice: ByteBuffer
    )

    /**
     * Pure `.cube` parser + trilinear resampler (JVM-testable with zero Android dependencies).
     * Handles `TITLE`, `LUT_3D_SIZE`, `DOMAIN_MIN`/`DOMAIN_MAX`, comments (`#`), and 17³/32³/33³ cubes.
     */
    fun parseCubeText(cubeText: String): ParsedCubeLut {
        var srcSize = 0
        var title: String? = null
        val rawRgb = ArrayList<Float>(33 * 33 * 33 * 3)

        BufferedReader(StringReader(cubeText)).forEachLine { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#")) return@forEachLine
            if (line.startsWith("TITLE", ignoreCase = true)) {
                title = line.substringAfter("TITLE").trim().trim('"').ifBlank { null }
                return@forEachLine
            }
            if (line.startsWith("LUT_3D_SIZE", ignoreCase = true)) {
                srcSize = line.substringAfter("LUT_3D_SIZE").trim().toIntOrNull() ?: 0
                return@forEachLine
            }
            if (line[0].isLetter()) return@forEachLine // Skip DOMAIN_MIN, DOMAIN_MAX, LUT_1D_SIZE, etc.

            val parts = line.split(WHITESPACE_REGEX)
            if (parts.size >= 3) {
                val r = parts[0].toFloatOrNull()
                val g = parts[1].toFloatOrNull()
                val b = parts[2].toFloatOrNull()
                if (r != null && g != null && b != null) {
                    rawRgb.add(r.coerceIn(0f, 1f))
                    rawRgb.add(g.coerceIn(0f, 1f))
                    rawRgb.add(b.coerceIn(0f, 1f))
                }
            }
        }

        require(srcSize >= 2 && rawRgb.size >= srcSize * srcSize * srcSize * 3) {
            "Invalid .cube LUT file (size=$srcSize, entries=${rawRgb.size / 3})"
        }

        val packed = generateProceduralLut { r, g, b ->
            sampleSrcCube(rawRgb, srcSize, r, g, b)
        }
        return ParsedCubeLut(title = title, sourceSize = srcSize, rgbaSlice = packed)
    }

    fun generateProceduralLut(
        transform: (r: Float, g: Float, b: Float) -> Triple<Float, Float, Float>
    ): ByteBuffer {
        val buf = ByteBuffer.allocateDirect(atlasWidth * lutSize * 4).order(ByteOrder.nativeOrder())
        val denom = (lutSize - 1).toFloat()

        // Row y = g, Column x = b * lutSize + r (matches half-texel-safe GLSL applyLutAtlas)
        for (g in 0 until lutSize) {
            val gf = g / denom
            for (b in 0 until lutSize) {
                val bf = b / denom
                for (r in 0 until lutSize) {
                    val rf = r / denom
                    val (outR, outG, outB) = transform(rf, gf, bf)
                    buf.put((outR * 255f + 0.5f).toInt().coerceIn(0, 255).toByte())
                    buf.put((outG * 255f + 0.5f).toInt().coerceIn(0, 255).toByte())
                    buf.put((outB * 255f + 0.5f).toInt().coerceIn(0, 255).toByte())
                    buf.put(0xFF.toByte())
                }
            }
        }
        buf.position(0)
        return buf
    }

    fun release() {
        if (textureId != 0) {
            GLES20.glDeleteTextures(1, intArrayOf(textureId), 0)
            textureId = 0
        }
    }

    companion object {
        const val DEFAULT_LUT_SIZE = 33
        const val DEFAULT_MAX_SLOTS = 16
        private val WHITESPACE_REGEX = Regex("\\s+")

        val BUILT_IN_PRESETS: List<NothingFilterPreset> = listOf(
            NothingFilterPreset("lut_orig", "Original", atlasSlot = 0),
            NothingFilterPreset("lut_bw_film", "B&W Film", atlasSlot = 1),
            NothingFilterPreset("lut_warm", "Warm Gold", atlasSlot = 2),
            NothingFilterPreset("lut_silver", "Silver", atlasSlot = 3),
            NothingFilterPreset("lut_positive", "Positive", atlasSlot = 4),
            NothingFilterPreset("lut_teal_amber", "Teal & Amber", atlasSlot = 5),
            NothingFilterPreset("lut_kodak", "Film 400", atlasSlot = 6),
            NothingFilterPreset("lut_tokyo", "Tokyo Neon", atlasSlot = 7)
        )

        internal fun sampleSrcCube(
            data: List<Float>,
            n: Int,
            r: Float,
            g: Float,
            b: Float
        ): Triple<Float, Float, Float> {
            val fr = r.coerceIn(0f, 1f) * (n - 1)
            val fg = g.coerceIn(0f, 1f) * (n - 1)
            val fb = b.coerceIn(0f, 1f) * (n - 1)
            val r0 = floor(fr).toInt().coerceIn(0, n - 1)
            val g0 = floor(fg).toInt().coerceIn(0, n - 1)
            val b0 = floor(fb).toInt().coerceIn(0, n - 1)
            val r1 = min(r0 + 1, n - 1)
            val g1 = min(g0 + 1, n - 1)
            val b1 = min(b0 + 1, n - 1)
            val tr = fr - r0
            val tg = fg - g0
            val tb = fb - b0

            fun fetch(ri: Int, gi: Int, bi: Int, ch: Int): Float =
                data[((bi * n + gi) * n + ri) * 3 + ch]

            fun trilerp(ch: Int): Float {
                val c00 = fetch(r0, g0, b0, ch) * (1f - tr) + fetch(r1, g0, b0, ch) * tr
                val c10 = fetch(r0, g1, b0, ch) * (1f - tr) + fetch(r1, g1, b0, ch) * tr
                val c01 = fetch(r0, g0, b1, ch) * (1f - tr) + fetch(r1, g0, b1, ch) * tr
                val c11 = fetch(r0, g1, b1, ch) * (1f - tr) + fetch(r1, g1, b1, ch) * tr
                val c0 = c00 * (1f - tg) + c10 * tg
                val c1 = c01 * (1f - tg) + c11 * tg
                return c0 * (1f - tb) + c1 * tb
            }
            return Triple(trilerp(0), trilerp(1), trilerp(2))
        }
    }
}

/**
 * Shared-context Pass 2 renderer for the single-TextureView live multi-tile filter strip.
 * Loops strictly over visible tiles using `glViewport` + `glScissor` so 6 tiles render in <0.6ms.
 */
internal fun renderLiveFilterStripPass(
    eglDisplay: EGLDisplay,
    stripSurface: EGLSurface,
    stripWidth: Int,
    stripHeight: Int,
    externalTexId: Int,
    lutAtlasTexId: Int,
    layout: StripLayoutState,
    bindTileUniforms: (lutSlot: Int) -> Unit,
    drawFullQuad: () -> Unit
) {
    if (!layout.isVisible || stripSurface == EGL14.EGL_NO_SURFACE || stripWidth <= 0 || stripHeight <= 0) return
    if (externalTexId == 0 || lutAtlasTexId == 0) return

    GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
    GLES20.glViewport(0, 0, stripWidth, stripHeight)
    GLES20.glDisable(GLES20.GL_SCISSOR_TEST)
    GLES20.glClearColor(0f, 0f, 0f, 0f)
    GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)

    GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
    GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, externalTexId)
    GLES20.glActiveTexture(GLES20.GL_TEXTURE4)
    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, lutAtlasTexId)

    GLES20.glEnable(GLES20.GL_SCISSOR_TEST)

    val tileW = layout.tileWidthPx.coerceAtLeast(16)
    val stride = tileW + layout.tileGapPx.coerceAtLeast(0)
    val count = layout.filterCount.coerceIn(0, CubeLutAtlas.DEFAULT_MAX_SLOTS)

    for (slot in 0 until count) {
        val leftX = (layout.leftPaddingPx + slot * stride - layout.scrollOffsetPx).toInt()
        if (leftX + tileW < 0 || leftX > stripWidth) continue

        val scX = leftX.coerceAtLeast(0)
        val scW = (leftX + tileW).coerceAtMost(stripWidth) - scX
        if (scW <= 0) continue

        GLES20.glViewport(leftX, 0, tileW, stripHeight)
        GLES20.glScissor(scX, 0, scW, stripHeight)

        bindTileUniforms(slot)
        drawFullQuad()
    }

    GLES20.glDisable(GLES20.GL_SCISSOR_TEST)
    EGL14.eglSwapBuffers(eglDisplay, stripSurface)
}

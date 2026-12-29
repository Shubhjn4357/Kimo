package com.kimo.core.rendering

import com.kimo.R
import kotlinx.serialization.Serializable

/**
 * Strict 4-font Barsol editorial role palette mapped to offline bundled TTF assets in `res/font/`.
 */
@Serializable
enum class BarsolFontRole(
    val fontId: String,
    val resId: Int,
    val label: String
) {
    CONDENSED_DISPLAY("anton", R.font.anton, "Condensed Display"),
    BRUSH_SCRIPT("caveat", R.font.caveat, "Brush Script"),
    GEOMETRIC_SANS("montserrat", R.font.montserrat, "Geometric Sans"),
    IMPACT_BOLD("bangers", R.font.bangers, "Impact Bold")
}

/**
 * Five custom OpenGL ES 3.00 fragment shaders shipped in `assets/shaders/`.
 */
@Serializable
enum class BarsolShaderType(
    val id: String,
    val label: String,
    val fragmentAssetPath: String
) {
    WHIP_PAN_PILLAR_WIPE(
        id = "barsol_whip_pillar",
        label = "Pillar Whip",
        fragmentAssetPath = "shaders/WhipPanPillarWipe.frag"
    ),
    ANAMORPHIC_RED_LIGHT_LEAK(
        id = "barsol_red_leak",
        label = "Red Film Leak",
        fragmentAssetPath = "shaders/AnamorphicRedLightLeak.frag"
    ),
    IRIS_SLIT_SPLIT(
        id = "barsol_iris_slit",
        label = "Iris Slit",
        fragmentAssetPath = "shaders/IrisSlitSplit.frag"
    ),
    PIXELATE_REVEAL(
        id = "barsol_pixel_reveal",
        label = "Mosaic Snap",
        fragmentAssetPath = "shaders/PixelateReveal.frag"
    ),
    EMBER_BURN_DISSOLVE(
        id = "barsol_ember_burn",
        label = "Ember Burn",
        fragmentAssetPath = "shaders/EmberBurnDissolve.frag"
    );

    companion object {
        fun fromId(id: String?): BarsolShaderType? =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) || it.name.equals(id, ignoreCase = true) }
    }
}

@Serializable
data class BarsolShaderCueSpec(
    val id: String,
    val shaderType: BarsolShaderType,
    val startUs: Long,
    val endUs: Long,
    val intensity: Float = 1.0f,
    val enabled: Boolean = true
)

@Serializable
enum class CurvedCaptionPathMode(val label: String) {
    ARC_BELOW_SHOULDERS("Arc Under"),
    ARC_OVERHEAD("Arc Over"),
    ORBIT_ELLIPSE("Orbit Loop")
}

@Serializable
data class CurvedCaptionCueSpec(
    val id: String,
    val text: String,
    val emphasizedWord: String = "",
    val startUs: Long,
    val endUs: Long,
    val pathMode: CurvedCaptionPathMode = CurvedCaptionPathMode.ARC_BELOW_SHOULDERS,
    val centerX: Float = 0.50f,
    val centerY: Float = 0.78f,
    val radiusNorm: Float = 0.34f,
    val arcSweepDeg: Float = 115f,
    val fontRole: BarsolFontRole = BarsolFontRole.GEOMETRIC_SANS,
    val accentFontRole: BarsolFontRole = BarsolFontRole.BRUSH_SCRIPT,
    val textColorHex: Long = 0xFFFFFFFFL,
    val accentColorHex: Long = 0xFFC81912L,
    val fontSizeScale: Float = 1.0f
)

@Serializable
data class BarsolCardItemSpec(
    val title: String,
    val metric: String = "",
    val tag: String = ""
)

@Serializable
data class BarsolCardDeckSpec(
    val id: String,
    val cards: List<BarsolCardItemSpec> = listOf(
        BarsolCardItemSpec("HOOK #1", "3.2M", "RETENTION"),
        BarsolCardItemSpec("CUT 1.8s", "+44%", "PACE"),
        BarsolCardItemSpec("MORE VIEWS", "89%", "WATCH")
    ),
    val startUs: Long,
    val endUs: Long,
    val anchorX: Float = 0.74f,
    val anchorY: Float = 0.38f,
    val fanSpreadDeg: Float = 28f,
    val scale: Float = 1.0f
)

@Serializable
enum class BarsolSilhouetteTheme(
    val bgHex: Long,
    val subjectHex: Long,
    val headlineHex: Long,
    val accentHex: Long
) {
    CRIMSON_BG_BLACK_SUBJECT(
        bgHex = 0xFF5A0D0AL,
        subjectHex = 0xFF0A0A0AL,
        headlineHex = 0xFFFFFFFFL,
        accentHex = 0xFFEDE8DFL
    ),
    CREAM_BG_BLACK_SUBJECT(
        bgHex = 0xFFEDE8DFL,
        subjectHex = 0xFF0A0A0AL,
        headlineHex = 0xFF0A0A0AL,
        accentHex = 0xFFC81912L
    ),
    OBSIDIAN_BG_WHITE_SUBJECT(
        bgHex = 0xFF0A0A0AL,
        subjectHex = 0xFFEDE8DFL,
        headlineHex = 0xFFFFFFFFL,
        accentHex = 0xFFC81912L
    )
}

@Serializable
data class BarsolSilhouetteCardSpec(
    val id: String,
    val headline: String,
    val kicker: String = "",
    val accentWord: String = "",
    val theme: BarsolSilhouetteTheme = BarsolSilhouetteTheme.CRIMSON_BG_BLACK_SUBJECT,
    val startUs: Long,
    val endUs: Long,
    val useCutoutSilhouette: Boolean = true
)

@Serializable
data class BarsolKineticTextCardSpec(
    val id: String,
    val topWord: String = "IT",
    val middleWord: String = "WON'T",
    val bottomWord: String = "WORK.",
    val startUs: Long,
    val endUs: Long,
    val backgroundColorHex: Long = 0xFF0A0A0AL,
    val middleAccentColorHex: Long = 0xFFC81912L,
    val textColorHex: Long = 0xFFFFFFFFL
)

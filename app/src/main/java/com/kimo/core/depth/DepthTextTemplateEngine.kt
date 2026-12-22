package com.kimo.core.depth

import com.kimo.core.model.DepthEffectType
import com.kimo.core.model.DepthPlacement
import com.kimo.core.model.DepthRevealAnimation
import com.kimo.core.model.DepthTypographySpec
import com.kimo.core.model.MaskMode
import java.util.LinkedHashMap
import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

/**
 * Organized categories for the 25-style Professional Depth Typography Template Engine.
 */
@Serializable
enum class DepthTextCategory(val label: String, val code: String) {
    SUBJECT("Subject", "A"),
    THREE_D("3D", "B"),
    NEON("Neon", "C"),
    CINEMATIC("Cinematic", "D"),
    MOTION("Motion", "E"),
    CREATIVE("Creative", "F"),
    CUSTOM("Custom", "U")
}

/**
 * Picker chip filter options including Favorites and Recents.
 */
enum class DepthTextFilter(val label: String) {
    ALL("All"),
    FAVORITES("Fav"),
    RECENT("Recent"),
    SUBJECT("Subject"),
    THREE_D("3D"),
    NEON("Neon"),
    CINEMATIC("Cinematic"),
    MOTION("Motion"),
    CREATIVE("Creative"),
    CUSTOM("Custom")
}

/**
 * Parameter-driven typography template descriptor.
 * All 25 templates share the same reusable rendering modules rather than separate hardcoded shaders.
 */
@Serializable
data class DepthTextTemplate(
    val id: String,
    val number: Int,
    val name: String,
    val category: DepthTextCategory,
    val placement: DepthPlacement = DepthPlacement.BEHIND_SUBJECT,
    val effectType: DepthEffectType = DepthEffectType.BASIC,
    val maskMode: MaskMode = MaskMode.SUBJECT,
    val fontId: String = "anton",
    val gradientStyleId: String = "editorial",
    val primaryColorHex: Long = 0xFFFFFFFFL,
    val accentColorHex: Long = 0xFF60A5FAL,
    val extrusionDepth: Float = 0f,
    val extrusionColorHex: Long = 0xFF1F2937L,
    val bevelSize: Float = 0f,
    val glowEnabled: Boolean = false,
    val glowIntensity: Float = 0.45f,
    val blurRadius: Float = 0f,
    val shadowOpacity: Float = 0f,
    val perspectiveX: Float = 0f,
    val perspectiveY: Float = 0f,
    val perspectiveZ: Float = 0f,
    val parallaxStrength: Float = 0f,
    val distortionAmount: Float = 0f,
    val echoCount: Int = 0,
    val scaleFactor: Float = 1.0f,
    val verticalBias: Float = 0.28f,
    val letterSpacingEm: Float = 0.04f,
    val rotationDegrees: Float = 0f,
    val revealAnimation: DepthRevealAnimation = DepthRevealAnimation.RISE_BEHIND,
    val revealSpeed: Float = 1.0f,
    val uppercase: Boolean = true,
    val badge: String = "",
    val headlineSample: String = "DEPTH",
    val kickerSample: String = "",
    val isCustom: Boolean = false
)

enum class DepthMaterialMode {
    NONE,
    CHROME,
    GLASS,
    BUBBLE,
    BEVELED_GOLD,
    HOLOGRAPHIC
}

enum class DepthLightingMode {
    NONE,
    NEON_RIM,
    CYBERPUNK,
    VOLUMETRIC,
    ELECTRIC_PULSE
}

enum class DepthDistortionMode {
    NONE,
    GLITCH,
    LIQUID_MELT
}

enum class DepthKineticMode {
    NONE,
    STRETCH,
    ECHO
}

/**
 * Computed plan telling both the live Compose preview and Media3 export renderer
 * which of the 10 reusable rendering modules to activate for the current spec.
 */
data class DepthRenderModulePlan(
    val subjectMaskActive: Boolean,
    val extrusionActive: Boolean,
    val materialActive: Boolean,
    val glowLightingActive: Boolean,
    val perspectiveActive: Boolean,
    val depthBlurActive: Boolean,
    val parallaxActive: Boolean,
    val kineticAnimActive: Boolean,
    val distortionActive: Boolean,
    val shadowEdgeActive: Boolean,
    val requiresForegroundCutout: Boolean,
    val splitSandwich: Boolean,
    val giantBackground: Boolean,
    val extrusionLayerCount: Int,
    val echoLayerCount: Int,
    val materialMode: DepthMaterialMode,
    val lightingMode: DepthLightingMode,
    val distortionMode: DepthDistortionMode,
    val kineticMode: DepthKineticMode,
    val subjectShadowEnabled: Boolean,
    val subjectEdgeRimEnabled: Boolean
) {
    val activeModuleCount: Int
        get() = listOf(
            subjectMaskActive,
            extrusionActive,
            materialActive,
            glowLightingActive,
            perspectiveActive,
            depthBlurActive,
            parallaxActive,
            kineticAnimActive,
            distortionActive,
            shadowEdgeActive
        ).count { it }
}

/**
 * Pure Kotlin parameter-driven engine managing the 25 Professional Depth Typography templates,
 * module dispatch plans, filtering, and frame-level render signatures.
 */
object DepthTextTemplateEngine {

    val builtInTemplates: List<DepthTextTemplate> = listOf(
        // ── Category A: Subject-Aware Depth Typography (01–06) ───────────────────────────
        DepthTextTemplate(
            id = "01_behind_classic",
            number = 1,
            name = "Behind Classic",
            category = DepthTextCategory.SUBJECT,
            placement = DepthPlacement.BEHIND_SUBJECT,
            effectType = DepthEffectType.BASIC,
            maskMode = MaskMode.SUBJECT,
            fontId = "anton",
            gradientStyleId = "editorial",
            primaryColorHex = 0xFFFFFFFFL,
            accentColorHex = 0xFFEF4444L,
            shadowOpacity = 0.42f,
            scaleFactor = 1.05f,
            verticalBias = 0.28f,
            letterSpacingEm = 0.04f,
            revealAnimation = DepthRevealAnimation.RISE_BEHIND,
            badge = "MASK",
            headlineSample = "FOCUS"
        ),
        DepthTextTemplate(
            id = "02_subject_wrap",
            number = 2,
            name = "Subject Wrap",
            category = DepthTextCategory.SUBJECT,
            placement = DepthPlacement.BEHIND_SUBJECT,
            effectType = DepthEffectType.BASIC,
            maskMode = MaskMode.SUBJECT,
            fontId = "playfair_display",
            gradientStyleId = "solid",
            primaryColorHex = 0xFFF8FAFCL,
            accentColorHex = 0xFF94A3B8L,
            shadowOpacity = 0.50f,
            scaleFactor = 1.18f,
            verticalBias = 0.42f,
            letterSpacingEm = 0.02f,
            rotationDegrees = -4f,
            revealAnimation = DepthRevealAnimation.SPLIT_HORIZON,
            badge = "WRAP",
            headlineSample = "AURA"
        ),
        DepthTextTemplate(
            id = "03_giant_background",
            number = 3,
            name = "Giant Backdrop",
            category = DepthTextCategory.SUBJECT,
            placement = DepthPlacement.BACKGROUND,
            effectType = DepthEffectType.BASIC,
            maskMode = MaskMode.SUBJECT,
            fontId = "bebas_neue",
            gradientStyleId = "editorial",
            primaryColorHex = 0xFFFFFFFFL,
            accentColorHex = 0xFFCBD5E1L,
            shadowOpacity = 0.28f,
            scaleFactor = 1.55f,
            verticalBias = 0.40f,
            letterSpacingEm = 0.08f,
            revealAnimation = DepthRevealAnimation.KINETIC_ZOOM,
            badge = "MEGA",
            headlineSample = "BOLD"
        ),
        DepthTextTemplate(
            id = "04_foreground_float",
            number = 4,
            name = "Float Front",
            category = DepthTextCategory.SUBJECT,
            placement = DepthPlacement.IN_FRONT,
            effectType = DepthEffectType.BASIC,
            maskMode = MaskMode.NONE,
            fontId = "space_grotesk",
            gradientStyleId = "editorial",
            primaryColorHex = 0xFFFFFFFFL,
            accentColorHex = 0xFF38BDF8L,
            glowEnabled = true,
            glowIntensity = 0.28f,
            shadowOpacity = 0.65f,
            scaleFactor = 0.96f,
            verticalBias = 0.72f,
            letterSpacingEm = 0.10f,
            parallaxStrength = 0.18f,
            revealAnimation = DepthRevealAnimation.RISE_BEHIND,
            badge = "FRONT",
            headlineSample = "FLOAT",
            kickerSample = "EDITION"
        ),
        DepthTextTemplate(
            id = "05_split_sandwich",
            number = 5,
            name = "Split Sandwich",
            category = DepthTextCategory.SUBJECT,
            placement = DepthPlacement.SPLIT_SANDWICH,
            effectType = DepthEffectType.BASIC,
            maskMode = MaskMode.SUBJECT,
            fontId = "anton",
            gradientStyleId = "sunset",
            primaryColorHex = 0xFFFFFFFFL,
            accentColorHex = 0xFFFDE047L,
            shadowOpacity = 0.48f,
            scaleFactor = 1.12f,
            verticalBias = 0.34f,
            letterSpacingEm = 0.05f,
            revealAnimation = DepthRevealAnimation.SPLIT_HORIZON,
            badge = "SPLIT",
            headlineSample = "CINEMA",
            kickerSample = "CHAPTER 01"
        ),
        DepthTextTemplate(
            id = "06_subject_shadow",
            number = 6,
            name = "Subject Shadow",
            category = DepthTextCategory.SUBJECT,
            placement = DepthPlacement.BEHIND_SUBJECT,
            effectType = DepthEffectType.BASIC,
            maskMode = MaskMode.SUBJECT_SHADOW,
            fontId = "oswald",
            gradientStyleId = "solid",
            primaryColorHex = 0xFFF1F5F9L,
            accentColorHex = 0xFF0F172AL,
            shadowOpacity = 0.72f,
            scaleFactor = 1.16f,
            verticalBias = 0.32f,
            letterSpacingEm = 0.06f,
            revealAnimation = DepthRevealAnimation.RISE_BEHIND,
            badge = "SHADOW",
            headlineSample = "SHADOW"
        ),

        // ── Category B: 3D & Extruded Typography (07–12) ─────────────────────────────────
        DepthTextTemplate(
            id = "07_extruded_block",
            number = 7,
            name = "3D Block",
            category = DepthTextCategory.THREE_D,
            placement = DepthPlacement.BEHIND_SUBJECT,
            effectType = DepthEffectType.EXTRUDED_3D,
            maskMode = MaskMode.SUBJECT,
            fontId = "anton",
            gradientStyleId = "solid",
            primaryColorHex = 0xFFF97316L,
            accentColorHex = 0xFF7C2D12L,
            extrusionDepth = 0.75f,
            extrusionColorHex = 0xFF431407L,
            bevelSize = 0.25f,
            shadowOpacity = 0.55f,
            scaleFactor = 1.05f,
            verticalBias = 0.30f,
            letterSpacingEm = 0.04f,
            perspectiveX = 8f,
            perspectiveY = -12f,
            badge = "3D",
            headlineSample = "RADIO"
        ),
        DepthTextTemplate(
            id = "08_chrome_metallic",
            number = 8,
            name = "Chrome Metal",
            category = DepthTextCategory.THREE_D,
            placement = DepthPlacement.BEHIND_SUBJECT,
            effectType = DepthEffectType.CHROME,
            maskMode = MaskMode.SUBJECT,
            fontId = "syne",
            gradientStyleId = "chrome",
            primaryColorHex = 0xFFF8FAFCL,
            accentColorHex = 0xFF64748BL,
            extrusionDepth = 0.35f,
            extrusionColorHex = 0xFF334155L,
            bevelSize = 0.55f,
            glowEnabled = true,
            glowIntensity = 0.38f,
            shadowOpacity = 0.52f,
            scaleFactor = 1.04f,
            verticalBias = 0.30f,
            letterSpacingEm = 0.07f,
            badge = "CHROME",
            headlineSample = "CHROME"
        ),
        DepthTextTemplate(
            id = "09_liquid_glass",
            number = 9,
            name = "Liquid Glass",
            category = DepthTextCategory.THREE_D,
            placement = DepthPlacement.IN_FRONT,
            effectType = DepthEffectType.GLASS,
            maskMode = MaskMode.NONE,
            fontId = "space_grotesk",
            gradientStyleId = "glass",
            primaryColorHex = 0xFFE0F2FEL,
            accentColorHex = 0xFF7DD3FCL,
            bevelSize = 0.45f,
            glowEnabled = true,
            glowIntensity = 0.32f,
            blurRadius = 0.14f,
            shadowOpacity = 0.38f,
            scaleFactor = 1.08f,
            verticalBias = 0.46f,
            letterSpacingEm = 0.06f,
            badge = "GLASS",
            headlineSample = "GLASS"
        ),
        DepthTextTemplate(
            id = "10_inflated_bubble",
            number = 10,
            name = "Inflated Pop",
            category = DepthTextCategory.THREE_D,
            placement = DepthPlacement.BEHIND_SUBJECT,
            effectType = DepthEffectType.BUBBLE,
            maskMode = MaskMode.SUBJECT,
            fontId = "syne",
            gradientStyleId = "sunset",
            primaryColorHex = 0xFFF9A8D4L,
            accentColorHex = 0xFFEC4899L,
            extrusionDepth = 0.48f,
            extrusionColorHex = 0xFF831843L,
            bevelSize = 0.72f,
            glowEnabled = true,
            glowIntensity = 0.34f,
            shadowOpacity = 0.44f,
            scaleFactor = 1.06f,
            verticalBias = 0.30f,
            letterSpacingEm = 0.03f,
            badge = "PUFF",
            headlineSample = "PUFF"
        ),
        DepthTextTemplate(
            id = "11_beveled_gold",
            number = 11,
            name = "Beveled Gold",
            category = DepthTextCategory.THREE_D,
            placement = DepthPlacement.BEHIND_SUBJECT,
            effectType = DepthEffectType.BEVELED_GOLD,
            maskMode = MaskMode.SUBJECT,
            fontId = "playfair_display",
            gradientStyleId = "gold",
            primaryColorHex = 0xFFFEF08AL,
            accentColorHex = 0xFFB45309L,
            extrusionDepth = 0.58f,
            extrusionColorHex = 0xFF451A03L,
            bevelSize = 0.68f,
            glowEnabled = true,
            glowIntensity = 0.42f,
            shadowOpacity = 0.62f,
            scaleFactor = 1.02f,
            verticalBias = 0.28f,
            letterSpacingEm = 0.09f,
            badge = "GOLD",
            headlineSample = "ROYAL"
        ),
        DepthTextTemplate(
            id = "12_isometric_depth",
            number = 12,
            name = "Isometric 3D",
            category = DepthTextCategory.THREE_D,
            placement = DepthPlacement.BEHIND_SUBJECT,
            effectType = DepthEffectType.EXTRUDED_3D,
            maskMode = MaskMode.SUBJECT,
            fontId = "bebas_neue",
            gradientStyleId = "cyber",
            primaryColorHex = 0xFFBAE6FDL,
            accentColorHex = 0xFF0284C7L,
            extrusionDepth = 0.85f,
            extrusionColorHex = 0xFF0C4A6EL,
            bevelSize = 0.30f,
            shadowOpacity = 0.56f,
            scaleFactor = 1.10f,
            verticalBias = 0.34f,
            letterSpacingEm = 0.06f,
            perspectiveX = 24f,
            perspectiveY = -28f,
            perspectiveZ = -12f,
            badge = "ISO",
            headlineSample = "BUILD"
        ),

        // ── Category C: Neon, Glow & Lighting (13–16) ────────────────────────────────────
        DepthTextTemplate(
            id = "13_neon_depth_rim",
            number = 13,
            name = "Neon Rim",
            category = DepthTextCategory.NEON,
            placement = DepthPlacement.BEHIND_SUBJECT,
            effectType = DepthEffectType.NEON,
            maskMode = MaskMode.SUBJECT_EDGE,
            fontId = "bebas_neue",
            gradientStyleId = "cyber",
            primaryColorHex = 0xFFE0F2FEL,
            accentColorHex = 0xFF22D3EEL,
            glowEnabled = true,
            glowIntensity = 0.88f,
            shadowOpacity = 0.32f,
            scaleFactor = 1.10f,
            verticalBias = 0.30f,
            letterSpacingEm = 0.08f,
            revealAnimation = DepthRevealAnimation.MASKED_SLIDE,
            badge = "NEON",
            headlineSample = "NEON"
        ),
        DepthTextTemplate(
            id = "14_cyberpunk_glow",
            number = 14,
            name = "Cyberpunk",
            category = DepthTextCategory.NEON,
            placement = DepthPlacement.BEHIND_SUBJECT,
            effectType = DepthEffectType.CYBERPUNK,
            maskMode = MaskMode.SUBJECT_EDGE,
            fontId = "syne",
            gradientStyleId = "cyberpunk",
            primaryColorHex = 0xFFFF00A8L,
            accentColorHex = 0xFF00F0FFL,
            extrusionDepth = 0.28f,
            extrusionColorHex = 0xFF2E1065L,
            glowEnabled = true,
            glowIntensity = 0.94f,
            scaleFactor = 1.08f,
            verticalBias = 0.32f,
            letterSpacingEm = 0.05f,
            distortionAmount = 0.16f,
            revealAnimation = DepthRevealAnimation.KINETIC_ZOOM,
            badge = "CYBER",
            headlineSample = "2099"
        ),
        DepthTextTemplate(
            id = "15_volumetric_light",
            number = 15,
            name = "Volumetric",
            category = DepthTextCategory.NEON,
            placement = DepthPlacement.BEHIND_SUBJECT,
            effectType = DepthEffectType.VOLUMETRIC,
            maskMode = MaskMode.SUBJECT,
            fontId = "anton",
            gradientStyleId = "solid",
            primaryColorHex = 0xFFFFFBEBL,
            accentColorHex = 0xFFFDE68AL,
            glowEnabled = true,
            glowIntensity = 0.78f,
            blurRadius = 0.10f,
            scaleFactor = 1.14f,
            verticalBias = 0.28f,
            letterSpacingEm = 0.09f,
            revealAnimation = DepthRevealAnimation.RISE_BEHIND,
            badge = "RAYS",
            headlineSample = "LIGHT"
        ),
        DepthTextTemplate(
            id = "16_electric_pulse",
            number = 16,
            name = "Electric Pulse",
            category = DepthTextCategory.NEON,
            placement = DepthPlacement.BEHIND_SUBJECT,
            effectType = DepthEffectType.ELECTRIC_PULSE,
            maskMode = MaskMode.SUBJECT_EDGE,
            fontId = "oswald",
            gradientStyleId = "cyber",
            primaryColorHex = 0xFFECFEFFL,
            accentColorHex = 0xFF06B6D4L,
            glowEnabled = true,
            glowIntensity = 0.92f,
            scaleFactor = 1.12f,
            verticalBias = 0.30f,
            letterSpacingEm = 0.07f,
            distortionAmount = 0.22f,
            revealAnimation = DepthRevealAnimation.KINETIC_ZOOM,
            revealSpeed = 1.4f,
            badge = "PULSE",
            headlineSample = "VOLT"
        ),

        // ── Category D: Cinematic Perspective & Environmental Depth (17–19) ──────────────
        DepthTextTemplate(
            id = "17_perspective_floor",
            number = 17,
            name = "Floor Plane",
            category = DepthTextCategory.CINEMATIC,
            placement = DepthPlacement.BEHIND_SUBJECT,
            effectType = DepthEffectType.PERSPECTIVE_FLOOR,
            maskMode = MaskMode.SUBJECT,
            fontId = "anton",
            gradientStyleId = "editorial",
            primaryColorHex = 0xFFFFFFFFL,
            accentColorHex = 0xFF94A3B8L,
            extrusionDepth = 0.30f,
            extrusionColorHex = 0xFF0F172AL,
            shadowOpacity = 0.56f,
            scaleFactor = 1.24f,
            verticalBias = 0.72f,
            letterSpacingEm = 0.08f,
            perspectiveX = 38f,
            perspectiveY = 0f,
            revealAnimation = DepthRevealAnimation.RISE_BEHIND,
            badge = "FLOOR",
            headlineSample = "GROUND"
        ),
        DepthTextTemplate(
            id = "18_perspective_wall",
            number = 18,
            name = "Wall Plane",
            category = DepthTextCategory.CINEMATIC,
            placement = DepthPlacement.BEHIND_SUBJECT,
            effectType = DepthEffectType.PERSPECTIVE_WALL,
            maskMode = MaskMode.SUBJECT,
            fontId = "oswald",
            gradientStyleId = "sunset",
            primaryColorHex = 0xFFFEE2E2L,
            accentColorHex = 0xFFFB7185L,
            extrusionDepth = 0.24f,
            extrusionColorHex = 0xFF4C0519L,
            shadowOpacity = 0.48f,
            scaleFactor = 1.18f,
            verticalBias = 0.36f,
            letterSpacingEm = 0.06f,
            perspectiveX = -4f,
            perspectiveY = 30f,
            revealAnimation = DepthRevealAnimation.MASKED_SLIDE,
            badge = "WALL",
            headlineSample = "STUDIO"
        ),
        DepthTextTemplate(
            id = "19_atmospheric_float",
            number = 19,
            name = "Atmosphere",
            category = DepthTextCategory.CINEMATIC,
            placement = DepthPlacement.BACKGROUND,
            effectType = DepthEffectType.ATMOSPHERIC,
            maskMode = MaskMode.SUBJECT,
            fontId = "instrument_serif",
            gradientStyleId = "editorial",
            primaryColorHex = 0xFFE2E8F0L,
            accentColorHex = 0xFF64748BL,
            glowEnabled = true,
            glowIntensity = 0.26f,
            blurRadius = 0.42f,
            shadowOpacity = 0.22f,
            scaleFactor = 1.38f,
            verticalBias = 0.34f,
            letterSpacingEm = 0.14f,
            parallaxStrength = 0.28f,
            revealAnimation = DepthRevealAnimation.RISE_BEHIND,
            badge = "MIST",
            headlineSample = "SILENCE"
        ),

        // ── Category E: Motion & Parallax (20–22) ────────────────────────────────────────
        DepthTextTemplate(
            id = "20_parallax_float",
            number = 20,
            name = "Parallax Float",
            category = DepthTextCategory.MOTION,
            placement = DepthPlacement.BEHIND_SUBJECT,
            effectType = DepthEffectType.PARALLAX,
            maskMode = MaskMode.SUBJECT,
            fontId = "space_grotesk",
            gradientStyleId = "cyber",
            primaryColorHex = 0xFFFFFFFFL,
            accentColorHex = 0xFF60A5FAL,
            glowEnabled = true,
            glowIntensity = 0.30f,
            shadowOpacity = 0.45f,
            scaleFactor = 1.08f,
            verticalBias = 0.30f,
            letterSpacingEm = 0.08f,
            parallaxStrength = 0.82f,
            perspectiveY = -8f,
            revealAnimation = DepthRevealAnimation.MASKED_SLIDE,
            badge = "DRIFT",
            headlineSample = "DRIFT"
        ),
        DepthTextTemplate(
            id = "21_kinetic_stretch",
            number = 21,
            name = "Kinetic Stretch",
            category = DepthTextCategory.MOTION,
            placement = DepthPlacement.BEHIND_SUBJECT,
            effectType = DepthEffectType.KINETIC_STRETCH,
            maskMode = MaskMode.SUBJECT,
            fontId = "anton",
            gradientStyleId = "sunset",
            primaryColorHex = 0xFFFEF08AL,
            accentColorHex = 0xFFF97316L,
            shadowOpacity = 0.46f,
            scaleFactor = 1.12f,
            verticalBias = 0.30f,
            letterSpacingEm = 0.02f,
            parallaxStrength = 0.42f,
            revealAnimation = DepthRevealAnimation.KINETIC_ZOOM,
            revealSpeed = 1.35f,
            badge = "FLEX",
            headlineSample = "SPEED"
        ),
        DepthTextTemplate(
            id = "22_motion_echo",
            number = 22,
            name = "Motion Echo",
            category = DepthTextCategory.MOTION,
            placement = DepthPlacement.BEHIND_SUBJECT,
            effectType = DepthEffectType.MOTION_ECHO,
            maskMode = MaskMode.SUBJECT,
            fontId = "bebas_neue",
            gradientStyleId = "solid",
            primaryColorHex = 0xFFFFFFFFL,
            accentColorHex = 0xFF38BDF8L,
            glowEnabled = true,
            glowIntensity = 0.32f,
            echoCount = 4,
            shadowOpacity = 0.30f,
            scaleFactor = 1.10f,
            verticalBias = 0.32f,
            letterSpacingEm = 0.08f,
            parallaxStrength = 0.35f,
            revealAnimation = DepthRevealAnimation.RISE_BEHIND,
            badge = "ECHO",
            headlineSample = "ECHO"
        ),

        // ── Category F: Advanced Creative (23–25) ────────────────────────────────────────
        DepthTextTemplate(
            id = "23_digital_glitch",
            number = 23,
            name = "Digital Glitch",
            category = DepthTextCategory.CREATIVE,
            placement = DepthPlacement.BEHIND_SUBJECT,
            effectType = DepthEffectType.GLITCH,
            maskMode = MaskMode.SUBJECT,
            fontId = "syne",
            gradientStyleId = "cyber",
            primaryColorHex = 0xFFFFFFFFL,
            accentColorHex = 0xFF00F0FFL,
            glowEnabled = true,
            glowIntensity = 0.56f,
            distortionAmount = 0.72f,
            echoCount = 2,
            scaleFactor = 1.08f,
            verticalBias = 0.30f,
            letterSpacingEm = 0.06f,
            revealAnimation = DepthRevealAnimation.MASKED_SLIDE,
            revealSpeed = 1.5f,
            badge = "RGB",
            headlineSample = "GLITCH"
        ),
        DepthTextTemplate(
            id = "24_liquid_melt",
            number = 24,
            name = "Liquid Melt",
            category = DepthTextCategory.CREATIVE,
            placement = DepthPlacement.BEHIND_SUBJECT,
            effectType = DepthEffectType.LIQUID_MELT,
            maskMode = MaskMode.SUBJECT,
            fontId = "playfair_display",
            gradientStyleId = "sunset",
            primaryColorHex = 0xFFFDE047L,
            accentColorHex = 0xFFEC4899L,
            bevelSize = 0.35f,
            glowEnabled = true,
            glowIntensity = 0.44f,
            distortionAmount = 0.65f,
            blurRadius = 0.08f,
            shadowOpacity = 0.42f,
            scaleFactor = 1.12f,
            verticalBias = 0.32f,
            letterSpacingEm = 0.03f,
            revealAnimation = DepthRevealAnimation.RISE_BEHIND,
            badge = "MELT",
            headlineSample = "DRIP"
        ),
        DepthTextTemplate(
            id = "25_holographic_depth",
            number = 25,
            name = "Holographic",
            category = DepthTextCategory.CREATIVE,
            placement = DepthPlacement.BEHIND_SUBJECT,
            effectType = DepthEffectType.HOLOGRAPHIC,
            maskMode = MaskMode.SUBJECT_EDGE,
            fontId = "space_grotesk",
            gradientStyleId = "holographic",
            primaryColorHex = 0xFFA5F3FCL,
            accentColorHex = 0xFFC084FCL,
            extrusionDepth = 0.25f,
            extrusionColorHex = 0xFF312E81L,
            bevelSize = 0.50f,
            glowEnabled = true,
            glowIntensity = 0.68f,
            parallaxStrength = 0.45f,
            shadowOpacity = 0.36f,
            scaleFactor = 1.10f,
            verticalBias = 0.30f,
            letterSpacingEm = 0.08f,
            perspectiveY = 10f,
            revealAnimation = DepthRevealAnimation.KINETIC_ZOOM,
            badge = "HOLO",
            headlineSample = "PRISM"
        )
    )

    fun findById(id: String, customTemplates: List<DepthTextTemplate> = emptyList()): DepthTextTemplate? =
        customTemplates.firstOrNull { it.id == id } ?: builtInTemplates.firstOrNull { it.id == id }

    /**
     * Applies a template onto the user's current [DepthTypographySpec] while preserving
     * their authored headline, kicker, and timeline timing window.
     */
    fun applyTemplate(
        spec: DepthTypographySpec,
        template: DepthTextTemplate
    ): DepthTypographySpec {
        val cutoutEnabled = template.placement != DepthPlacement.IN_FRONT &&
            template.maskMode != MaskMode.NONE
        return spec.copy(
            enabled = true,
            headline = spec.headline.ifBlank { template.headlineSample },
            kicker = spec.kicker.ifBlank { template.kickerSample },
            templateId = template.id,
            placement = template.placement,
            effectType = template.effectType,
            maskMode = template.maskMode,
            cutoutOcclusionEnabled = cutoutEnabled,
            fontId = template.fontId,
            gradientStyleId = template.gradientStyleId,
            primaryColorHex = template.primaryColorHex,
            accentColorHex = template.accentColorHex,
            extrusionDepth = template.extrusionDepth.coerceIn(0f, 1f),
            extrusionColorHex = template.extrusionColorHex,
            bevelSize = template.bevelSize.coerceIn(0f, 1f),
            glowEnabled = template.glowEnabled,
            glowIntensity = template.glowIntensity.coerceIn(0.05f, 1f),
            blurRadius = template.blurRadius.coerceIn(0f, 1f),
            shadowOpacity = template.shadowOpacity.coerceIn(0f, 1f),
            perspectiveX = template.perspectiveX.coerceIn(-45f, 45f),
            perspectiveY = template.perspectiveY.coerceIn(-45f, 45f),
            perspectiveZ = template.perspectiveZ.coerceIn(-45f, 45f),
            parallaxStrength = template.parallaxStrength.coerceIn(0f, 1f),
            distortionAmount = template.distortionAmount.coerceIn(0f, 1f),
            echoCount = template.echoCount.coerceIn(0, 6),
            scaleFactor = template.scaleFactor.coerceIn(0.55f, 1.85f),
            verticalBias = template.verticalBias.coerceIn(0.10f, 0.84f),
            letterSpacingEm = template.letterSpacingEm.coerceIn(-0.02f, 0.25f),
            rotationDegrees = template.rotationDegrees.coerceIn(-35f, 35f),
            revealAnimation = template.revealAnimation,
            revealSpeed = template.revealSpeed.coerceIn(0.4f, 2.5f),
            uppercase = template.uppercase
        )
    }

    /**
     * Snapshots a user's customized [DepthTypographySpec] into a reusable custom [DepthTextTemplate].
     */
    fun createCustomTemplate(
        id: String,
        name: String,
        spec: DepthTypographySpec,
        number: Int = 99
    ): DepthTextTemplate = DepthTextTemplate(
        id = id,
        number = number,
        name = name.trim().ifBlank { "Custom Look" }.take(24),
        category = DepthTextCategory.CUSTOM,
        placement = spec.placement,
        effectType = spec.effectType,
        maskMode = spec.maskMode,
        fontId = spec.fontId,
        gradientStyleId = spec.gradientStyleId,
        primaryColorHex = spec.primaryColorHex,
        accentColorHex = spec.accentColorHex,
        extrusionDepth = spec.extrusionDepth,
        extrusionColorHex = spec.extrusionColorHex,
        bevelSize = spec.bevelSize,
        glowEnabled = spec.glowEnabled,
        glowIntensity = spec.glowIntensity,
        blurRadius = spec.blurRadius,
        shadowOpacity = spec.shadowOpacity,
        perspectiveX = spec.perspectiveX,
        perspectiveY = spec.perspectiveY,
        perspectiveZ = spec.perspectiveZ,
        parallaxStrength = spec.parallaxStrength,
        distortionAmount = spec.distortionAmount,
        echoCount = spec.echoCount,
        scaleFactor = spec.scaleFactor,
        verticalBias = spec.verticalBias,
        letterSpacingEm = spec.letterSpacingEm,
        rotationDegrees = spec.rotationDegrees,
        revealAnimation = spec.revealAnimation,
        revealSpeed = spec.revealSpeed,
        uppercase = spec.uppercase,
        badge = "MINE",
        headlineSample = spec.headline.ifBlank { "CUSTOM" }.take(12),
        kickerSample = spec.kicker.take(14),
        isCustom = true
    )

    /**
     * Builds a preview-friendly [DepthTypographySpec] for rendering a live miniature card
     * of any template using the shared Compose renderer.
     */
    fun toPreviewSpec(template: DepthTextTemplate, customHeadline: String? = null): DepthTypographySpec {
        val sample = customHeadline?.trim()?.takeIf { it.isNotEmpty() }?.take(12) ?: template.headlineSample
        return applyTemplate(
            spec = DepthTypographySpec(
                enabled = true,
                headline = sample,
                kicker = template.kickerSample
            ),
            template = template
        )
    }

    /**
     * Resolves which of the 10 reusable rendering modules run for any [DepthTypographySpec].
     * Both the live Compose preview and Media3 export overlay consume this exact plan.
     */
    fun resolveModulePlan(spec: DepthTypographySpec): DepthRenderModulePlan {
        val materialMode = when (spec.effectType) {
            DepthEffectType.CHROME -> DepthMaterialMode.CHROME
            DepthEffectType.GLASS -> DepthMaterialMode.GLASS
            DepthEffectType.BUBBLE -> DepthMaterialMode.BUBBLE
            DepthEffectType.BEVELED_GOLD -> DepthMaterialMode.BEVELED_GOLD
            DepthEffectType.HOLOGRAPHIC -> DepthMaterialMode.HOLOGRAPHIC
            else -> DepthMaterialMode.NONE
        }

        val lightingMode = when (spec.effectType) {
            DepthEffectType.NEON -> DepthLightingMode.NEON_RIM
            DepthEffectType.CYBERPUNK -> DepthLightingMode.CYBERPUNK
            DepthEffectType.VOLUMETRIC -> DepthLightingMode.VOLUMETRIC
            DepthEffectType.ELECTRIC_PULSE -> DepthLightingMode.ELECTRIC_PULSE
            else -> if (spec.glowEnabled) DepthLightingMode.NEON_RIM else DepthLightingMode.NONE
        }

        val distortionMode = when (spec.effectType) {
            DepthEffectType.GLITCH -> DepthDistortionMode.GLITCH
            DepthEffectType.LIQUID_MELT -> DepthDistortionMode.LIQUID_MELT
            else -> if (spec.distortionAmount > 0.05f && spec.effectType == DepthEffectType.CYBERPUNK) {
                DepthDistortionMode.GLITCH
            } else {
                DepthDistortionMode.NONE
            }
        }

        val kineticMode = when {
            spec.effectType == DepthEffectType.MOTION_ECHO || spec.echoCount > 0 -> DepthKineticMode.ECHO
            spec.effectType == DepthEffectType.KINETIC_STRETCH -> DepthKineticMode.STRETCH
            else -> DepthKineticMode.NONE
        }

        val effectiveMask = if (!spec.cutoutOcclusionEnabled || spec.placement == DepthPlacement.IN_FRONT) {
            MaskMode.NONE
        } else {
            spec.maskMode
        }

        val subjectMaskActive = effectiveMask != MaskMode.NONE
        val subjectShadowEnabled = effectiveMask == MaskMode.SUBJECT_SHADOW
        val subjectEdgeRimEnabled = effectiveMask == MaskMode.SUBJECT_EDGE

        val extrusionLayers = if (spec.extrusionDepth > 0.03f) {
            (2 + (spec.extrusionDepth.coerceIn(0f, 1f) * 8f).roundToInt()).coerceIn(2, 10)
        } else {
            0
        }

        val echoLayers = when {
            spec.echoCount > 0 -> spec.echoCount.coerceIn(1, 6)
            spec.effectType == DepthEffectType.MOTION_ECHO -> 4
            else -> 0
        }

        val perspectiveActive = kotlin.math.abs(spec.perspectiveX) > 0.5f ||
            kotlin.math.abs(spec.perspectiveY) > 0.5f ||
            kotlin.math.abs(spec.perspectiveZ) > 0.5f

        return DepthRenderModulePlan(
            subjectMaskActive = subjectMaskActive,
            extrusionActive = extrusionLayers > 0,
            materialActive = materialMode != DepthMaterialMode.NONE || spec.bevelSize > 0.04f,
            glowLightingActive = lightingMode != DepthLightingMode.NONE || spec.glowEnabled,
            perspectiveActive = perspectiveActive,
            depthBlurActive = spec.blurRadius > 0.03f,
            parallaxActive = spec.parallaxStrength > 0.03f,
            kineticAnimActive = kineticMode != DepthKineticMode.NONE,
            distortionActive = distortionMode != DepthDistortionMode.NONE || spec.distortionAmount > 0.04f,
            shadowEdgeActive = spec.shadowOpacity > 0.03f || subjectShadowEnabled || subjectEdgeRimEnabled,
            requiresForegroundCutout = subjectMaskActive,
            splitSandwich = spec.placement == DepthPlacement.SPLIT_SANDWICH,
            giantBackground = spec.placement == DepthPlacement.BACKGROUND,
            extrusionLayerCount = extrusionLayers,
            echoLayerCount = echoLayers,
            materialMode = materialMode,
            lightingMode = lightingMode,
            distortionMode = distortionMode,
            kineticMode = kineticMode,
            subjectShadowEnabled = subjectShadowEnabled,
            subjectEdgeRimEnabled = subjectEdgeRimEnabled
        )
    }

    fun filterTemplates(
        allTemplates: List<DepthTextTemplate>,
        filter: DepthTextFilter,
        favoriteIds: Set<String>,
        recentIds: List<String>,
        query: String = ""
    ): List<DepthTextTemplate> {
        val base = when (filter) {
            DepthTextFilter.ALL -> allTemplates
            DepthTextFilter.FAVORITES -> allTemplates.filter { it.id in favoriteIds }
            DepthTextFilter.RECENT -> recentIds.mapNotNull { id -> allTemplates.firstOrNull { it.id == id } }
            DepthTextFilter.SUBJECT -> allTemplates.filter { it.category == DepthTextCategory.SUBJECT }
            DepthTextFilter.THREE_D -> allTemplates.filter { it.category == DepthTextCategory.THREE_D }
            DepthTextFilter.NEON -> allTemplates.filter { it.category == DepthTextCategory.NEON }
            DepthTextFilter.CINEMATIC -> allTemplates.filter { it.category == DepthTextCategory.CINEMATIC }
            DepthTextFilter.MOTION -> allTemplates.filter { it.category == DepthTextCategory.MOTION }
            DepthTextFilter.CREATIVE -> allTemplates.filter { it.category == DepthTextCategory.CREATIVE }
            DepthTextFilter.CUSTOM -> allTemplates.filter { it.category == DepthTextCategory.CUSTOM || it.isCustom }
        }
        val cleanQuery = query.trim().lowercase()
        if (cleanQuery.isEmpty()) return base
        return base.filter { t ->
            t.name.lowercase().contains(cleanQuery) ||
                t.category.label.lowercase().contains(cleanQuery) ||
                t.badge.lowercase().contains(cleanQuery) ||
                t.effectType.label.lowercase().contains(cleanQuery)
        }
    }

    /**
     * Generates a deterministic cache key covering every visual parameter so unchanged frames
     * skip expensive rasterization in both preview caches and Media3 export overlays.
     */
    fun specRenderSignature(
        spec: DepthTypographySpec,
        quantizedAnimStep: Int,
        cutoutBucketMs: Long
    ): String = buildString(180) {
        append(spec.templateId).append('|')
        append(spec.headline).append('|')
        append(spec.kicker).append('|')
        append(spec.fontId).append('|')
        append(spec.placement.ordinal).append('|')
        append(spec.effectType.ordinal).append('|')
        append(spec.maskMode.ordinal).append('|')
        append(spec.cutoutOcclusionEnabled).append('|')
        append(spec.gradientStyleId).append('|')
        append(spec.primaryColorHex).append('|')
        append(spec.accentColorHex).append('|')
        append(spec.extrusionColorHex).append('|')
        append((spec.extrusionDepth * 100f).roundToInt()).append('|')
        append((spec.bevelSize * 100f).roundToInt()).append('|')
        append(spec.glowEnabled).append('|')
        append((spec.glowIntensity * 100f).roundToInt()).append('|')
        append((spec.blurRadius * 100f).roundToInt()).append('|')
        append((spec.shadowOpacity * 100f).roundToInt()).append('|')
        append(spec.perspectiveX.roundToInt()).append('|')
        append(spec.perspectiveY.roundToInt()).append('|')
        append(spec.perspectiveZ.roundToInt()).append('|')
        append((spec.parallaxStrength * 100f).roundToInt()).append('|')
        append((spec.distortionAmount * 100f).roundToInt()).append('|')
        append(spec.echoCount).append('|')
        append((spec.scaleFactor * 100f).roundToInt()).append('|')
        append((spec.horizontalBias * 100f).roundToInt()).append('|')
        append((spec.verticalBias * 100f).roundToInt()).append('|')
        append(spec.rotationDegrees.roundToInt()).append('|')
        append((spec.letterSpacingEm * 100f).roundToInt()).append('|')
        append(spec.revealAnimation.ordinal).append('|')
        append(spec.uppercase).append('|')
        append(quantizedAnimStep).append('|')
        append(cutoutBucketMs)
    }
}

/**
 * Thread-safe bounded LRU cache for reusable depth typography style/texture/plan entries.
 * Never stores mutable shader instances across preview and export pipelines.
 */
class DepthTypographyTextureCache<K, V>(
    private val maxEntries: Int = 32,
    private val onEvict: ((K, V) -> Unit)? = null
) {
    private val lock = Any()
    private val map = object : LinkedHashMap<K, V>(maxEntries, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, V>?): Boolean {
            val shouldRemove = size > maxEntries
            if (shouldRemove && eldest != null) {
                onEvict?.invoke(eldest.key, eldest.value)
            }
            return shouldRemove
        }
    }

    fun get(key: K): V? = synchronized(lock) { map[key] }

    fun put(key: K, value: V) {
        synchronized(lock) {
            map[key] = value
        }
    }

    fun getOrPut(key: K, factory: () -> V): V {
        synchronized(lock) {
            map[key]?.let { return it }
            val created = factory()
            map[key] = created
            return created
        }
    }

    fun size(): Int = synchronized(lock) { map.size }

    fun clear() {
        synchronized(lock) {
            if (onEvict != null) {
                map.forEach { (k, v) -> onEvict.invoke(k, v) }
            }
            map.clear()
        }
    }
}

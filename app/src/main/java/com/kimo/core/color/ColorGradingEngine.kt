package com.kimo.core.color

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Brightness
import androidx.media3.effect.Contrast
import androidx.media3.effect.HslAdjustment
import androidx.media3.effect.RgbAdjustment
import androidx.media3.effect.RgbMatrix
import com.kimo.core.model.ColorGradeSpec
import com.kimo.core.model.ColorWheelOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

enum class ColorGradeCategory(val label: String) {
    ALL("All"),
    CAMERA("Camera"),
    CINEMATIC("Cinematic"),
    FILM("Film"),
    WARM("Warm"),
    COOL("Cool"),
    VINTAGE("Vintage"),
    MOODY("Moody"),
    PORTRAIT("Portrait"),
    TRAVEL("Travel"),
    DOCUMENTARY("Documentary"),
    PRODUCT("Product"),
    NIGHT("Night"),
    BLACK_AND_WHITE("B&W"),
    SOCIAL_MEDIA("Social"),
    CUSTOM("Custom")
}

data class ColorGradePresetSpec(
    val id: String,
    val category: ColorGradeCategory,
    val name: String,
    val description: String,
    val swatchHexes: List<Long>,
    val grade: ColorGradeSpec,
    val secondaryCategory: ColorGradeCategory? = null
)

data class ImportedCubeLut(
    val filePath: String,
    val displayName: String,
    val redGain: Float,
    val greenGain: Float,
    val blueGain: Float
)

object ColorGradingEngine {

    val editorCorePresets: List<ColorGradePresetSpec> = listOf(
        ColorGradePresetSpec(
            id = "cinematic_teal_amber",
            category = ColorGradeCategory.CINEMATIC,
            name = "Teal & Amber",
            description = "Hollywood blockbuster split shadows and skin warmth",
            swatchHexes = listOf(0xFF0E4D64, 0xFFE2955A, 0xFF1B263B),
            grade = ColorGradeSpec(
                enabled = true,
                presetId = "cinematic_teal_amber",
                contrast = 0.20f,
                temperature = 0.14f,
                saturation = 0.08f,
                shadows = -0.10f,
                shadowsWheel = ColorWheelOffset(hueDegrees = 195f, amount = 0.25f),
                highlightsWheel = ColorWheelOffset(hueDegrees = 35f, amount = 0.22f)
            )
        ),
        ColorGradePresetSpec(
            id = "cinematic_anamorphic",
            category = ColorGradeCategory.CINEMATIC,
            name = "Anamorphic Slate",
            description = "Rich crushed blacks with subtle cobalt highlights",
            swatchHexes = listOf(0xFF18222F, 0xFF567996, 0xFFD9C6B0),
            grade = ColorGradeSpec(
                enabled = true,
                presetId = "cinematic_anamorphic",
                contrast = 0.24f,
                blacks = -0.18f,
                vignette = 0.28f,
                highlightsWheel = ColorWheelOffset(hueDegrees = 215f, amount = 0.14f)
            )
        ),
        ColorGradePresetSpec(
            id = "film_kodak_gold",
            category = ColorGradeCategory.FILM,
            name = "Kodak 2383",
            description = "Classic 35mm print density with soft rolled shadows",
            swatchHexes = listOf(0xFFD49E54, 0xFF5A4331, 0xFFF2DEC0),
            grade = ColorGradeSpec(
                enabled = true,
                presetId = "film_kodak_gold",
                temperature = 0.18f,
                contrast = 0.16f,
                fade = 0.12f,
                vibrance = 0.14f
            )
        ),
        ColorGradePresetSpec(
            id = "film_fuji_pastel",
            category = ColorGradeCategory.FILM,
            name = "Fuji Pro 400H",
            description = "Airy pastel highlights with crisp emerald undertones",
            swatchHexes = listOf(0xFF91B8A2, 0xFFF2EDE4, 0xFF516E63),
            grade = ColorGradeSpec(
                enabled = true,
                presetId = "film_fuji_pastel",
                exposure = 0.15f,
                tint = -0.12f,
                highlights = 0.14f,
                fade = 0.10f
            )
        ),
        ColorGradePresetSpec(
            id = "warm_golden_hour",
            category = ColorGradeCategory.WARM,
            name = "Golden Hour",
            description = "Sunlit amber glow ideal for outdoor reels",
            swatchHexes = listOf(0xFFF4A261, 0xFFE76F51, 0xFFFFE5B4),
            grade = ColorGradeSpec(
                enabled = true,
                presetId = "warm_golden_hour",
                temperature = 0.36f,
                brightness = 0.05f,
                saturation = 0.14f,
                vibrance = 0.18f
            )
        ),
        ColorGradePresetSpec(
            id = "warm_terracotta",
            category = ColorGradeCategory.WARM,
            name = "Sunbaked Clay",
            description = "Deep warm contrast with earthy midtones",
            swatchHexes = listOf(0xFFC86D51, 0xFF7B3F2E, 0xFFF2C6A0),
            grade = ColorGradeSpec(
                enabled = true,
                presetId = "warm_terracotta",
                temperature = 0.28f,
                tint = 0.10f,
                contrast = 0.16f,
                vignette = 0.18f
            )
        ),
        ColorGradePresetSpec(
            id = "cool_nordic",
            category = ColorGradeCategory.COOL,
            name = "Nordic Ice",
            description = "Clean crisp azure daylight with neutral skin",
            swatchHexes = listOf(0xFF6DAEDB, 0xFF1D4E89, 0xFFE6F4FA),
            grade = ColorGradeSpec(
                enabled = true,
                presetId = "cool_nordic",
                temperature = -0.30f,
                contrast = 0.12f,
                whites = 0.12f
            )
        ),
        ColorGradePresetSpec(
            id = "cool_arctic_mint",
            category = ColorGradeCategory.COOL,
            name = "Arctic Mint",
            description = "Modern cyan studio wash for tech and desk setups",
            swatchHexes = listOf(0xFF4ECDC4, 0xFF292F36, 0xFFF7FFF7),
            grade = ColorGradeSpec(
                enabled = true,
                presetId = "cool_arctic_mint",
                temperature = -0.22f,
                tint = -0.14f,
                saturation = 0.10f,
                sharpness = 0.22f
            )
        ),
        ColorGradePresetSpec(
            id = "vintage_70s",
            category = ColorGradeCategory.VINTAGE,
            name = "70s Super 8",
            description = "Matte lifted blacks and warm faded nostalgia",
            swatchHexes = listOf(0xFFB5835A, 0xFF7A6352, 0xFFE9D8BE),
            grade = ColorGradeSpec(
                enabled = true,
                presetId = "vintage_70s",
                fade = 0.28f,
                temperature = 0.24f,
                saturation = -0.18f,
                vignette = 0.30f
            )
        ),
        ColorGradePresetSpec(
            id = "vintage_polaroid",
            category = ColorGradeCategory.VINTAGE,
            name = "Instant Print",
            description = "Soft magenta-warm tint with gentle edge fade",
            swatchHexes = listOf(0xFFC89B9B, 0xFF56474D, 0xFFF2E9E4),
            grade = ColorGradeSpec(
                enabled = true,
                presetId = "vintage_polaroid",
                fade = 0.22f,
                tint = 0.16f,
                contrast = -0.06f,
                vignette = 0.22f
            )
        ),
        ColorGradePresetSpec(
            id = "moody_obsidian",
            category = ColorGradeCategory.MOODY,
            name = "Obsidian Matte",
            description = "Desaturated dark tones for dramatic storytelling",
            swatchHexes = listOf(0xFF2B2D42, 0xFF555B6E, 0xFF8D99AE),
            grade = ColorGradeSpec(
                enabled = true,
                presetId = "moody_obsidian",
                exposure = -0.22f,
                contrast = 0.24f,
                saturation = -0.32f,
                vignette = 0.38f
            )
        ),
        ColorGradePresetSpec(
            id = "moody_forest",
            category = ColorGradeCategory.MOODY,
            name = "Deep Pine",
            description = "Rich forest shadows and muted highlights",
            swatchHexes = listOf(0xFF1B4332, 0xFF40916C, 0xFF081C15),
            grade = ColorGradeSpec(
                enabled = true,
                presetId = "moody_forest",
                tint = -0.18f,
                exposure = -0.14f,
                contrast = 0.18f,
                blacks = -0.16f
            )
        ),
        ColorGradePresetSpec(
            id = "portrait_luminous",
            category = ColorGradeCategory.PORTRAIT,
            name = "Luminous Skin",
            description = "Natural peach warmth and gentle highlight rolloff",
            swatchHexes = listOf(0xFFE8B4A0, 0xFFC57B57, 0xFFFFF1E6),
            grade = ColorGradeSpec(
                enabled = true,
                presetId = "portrait_luminous",
                brightness = 0.06f,
                temperature = 0.10f,
                shadows = 0.16f,
                vibrance = 0.12f
            )
        ),
        ColorGradePresetSpec(
            id = "portrait_studio_key",
            category = ColorGradeCategory.PORTRAIT,
            name = "Studio Key Light",
            description = "Clean crisp contrast tuned for talking-head clips",
            swatchHexes = listOf(0xFFE29578, 0xFF83C5BE, 0xFFEDF6F9),
            grade = ColorGradeSpec(
                enabled = true,
                presetId = "portrait_studio_key",
                contrast = 0.12f,
                sharpness = 0.25f,
                highlights = -0.08f,
                shadows = 0.14f
            )
        ),
        ColorGradePresetSpec(
            id = "travel_coastline",
            category = ColorGradeCategory.TRAVEL,
            name = "Coastline Sun",
            description = "Vibrant turquoise oceans and crisp sand highlights",
            swatchHexes = listOf(0xFF00B4D8, 0xFFF4D35E, 0xFF03045E),
            grade = ColorGradeSpec(
                enabled = true,
                presetId = "travel_coastline",
                vibrance = 0.34f,
                saturation = 0.16f,
                contrast = 0.14f,
                temperature = 0.08f
            )
        ),
        ColorGradePresetSpec(
            id = "travel_alpine",
            category = ColorGradeCategory.TRAVEL,
            name = "Alpine Horizon",
            description = "Sharp mountain clarity with cool atmospheric depth",
            swatchHexes = listOf(0xFF457B9D, 0xFFA8DADC, 0xFF1D3557),
            grade = ColorGradeSpec(
                enabled = true,
                presetId = "travel_alpine",
                temperature = -0.14f,
                contrast = 0.20f,
                sharpness = 0.35f,
                whites = 0.16f
            )
        ),
        ColorGradePresetSpec(
            id = "doc_true_neutral",
            category = ColorGradeCategory.DOCUMENTARY,
            name = "True Neutral",
            description = "Balanced Broadcast Rec.709 punch without color bias",
            swatchHexes = listOf(0xFF495057, 0xFFADB5BD, 0xFFF8F9FA),
            grade = ColorGradeSpec(
                enabled = true,
                presetId = "doc_true_neutral",
                contrast = 0.14f,
                shadows = 0.10f,
                highlights = -0.10f,
                sharpness = 0.18f
            )
        ),
        ColorGradePresetSpec(
            id = "doc_journal",
            category = ColorGradeCategory.DOCUMENTARY,
            name = "Field Journal",
            description = "Slightly muted documentary tone for interview footage",
            swatchHexes = listOf(0xFF5C6B73, 0xFF9DB4C0, 0xFF253237),
            grade = ColorGradeSpec(
                enabled = true,
                presetId = "doc_journal",
                saturation = -0.14f,
                contrast = 0.16f,
                vignette = 0.15f
            )
        ),
        ColorGradePresetSpec(
            id = "product_crisp_commercial",
            category = ColorGradeCategory.PRODUCT,
            name = "Commercial Pop",
            description = "Ultra-clean whites, vivid colors and sharp detail",
            swatchHexes = listOf(0xFFFFFFFF, 0xFF3A86FF, 0xFFFF006E),
            grade = ColorGradeSpec(
                enabled = true,
                presetId = "product_crisp_commercial",
                whites = 0.22f,
                contrast = 0.18f,
                vibrance = 0.26f,
                sharpness = 0.45f
            )
        ),
        ColorGradePresetSpec(
            id = "product_luxury_dark",
            category = ColorGradeCategory.PRODUCT,
            name = "Obsidian Gloss",
            description = "Deep blacks and specular highlight contrast",
            swatchHexes = listOf(0xFF101014, 0xFFC9A227, 0xFF343A40),
            grade = ColorGradeSpec(
                enabled = true,
                presetId = "product_luxury_dark",
                blacks = -0.22f,
                contrast = 0.28f,
                sharpness = 0.36f,
                vignette = 0.25f
            )
        ),
        ColorGradePresetSpec(
            id = "night_neon_tokyo",
            category = ColorGradeCategory.NIGHT,
            name = "Neon Cyberpunk",
            description = "Electric magenta & cyan lift for night city walks",
            swatchHexes = listOf(0xFFFF007F, 0xFF00E5FF, 0xFF140F2D),
            grade = ColorGradeSpec(
                enabled = true,
                presetId = "night_neon_tokyo",
                tint = 0.24f,
                temperature = -0.18f,
                vibrance = 0.36f,
                contrast = 0.22f
            )
        ),
        ColorGradePresetSpec(
            id = "night_clean_lowlight",
            category = ColorGradeCategory.NIGHT,
            name = "Night Recovery",
            description = "Lifts shadows cleanly while guarding highlight clipping",
            swatchHexes = listOf(0xFF22223B, 0xFF4A4E69, 0xFF9A8C98),
            grade = ColorGradeSpec(
                enabled = true,
                presetId = "night_clean_lowlight",
                exposure = 0.35f,
                shadows = 0.32f,
                highlights = -0.18f,
                contrast = 0.08f
            )
        ),
        ColorGradePresetSpec(
            id = "bw_silver_gelatin",
            category = ColorGradeCategory.BLACK_AND_WHITE,
            name = "Silver Gelatin",
            description = "High-contrast classic monochrome film print",
            swatchHexes = listOf(0xFF111111, 0xFF777777, 0xFFEEEEEE),
            grade = ColorGradeSpec(
                enabled = true,
                presetId = "bw_silver_gelatin",
                saturation = -1.0f,
                contrast = 0.30f,
                blacks = -0.14f,
                vignette = 0.22f
            )
        ),
        ColorGradePresetSpec(
            id = "bw_soft_noir",
            category = ColorGradeCategory.BLACK_AND_WHITE,
            name = "Matte Noir",
            description = "Silky faded charcoal monochrome",
            swatchHexes = listOf(0xFF2B2B2B, 0xFF888888, 0xFFD9D9D9),
            grade = ColorGradeSpec(
                enabled = true,
                presetId = "bw_soft_noir",
                saturation = -1.0f,
                fade = 0.22f,
                contrast = 0.16f
            )
        ),
        ColorGradePresetSpec(
            id = "social_viral_punch",
            category = ColorGradeCategory.SOCIAL_MEDIA,
            name = "Creator Punch",
            description = "Bright, punchy saturation engineered for Reels/Shorts",
            swatchHexes = listOf(0xFFFF595E, 0xFFFFCA3A, 0xFF1982C4),
            grade = ColorGradeSpec(
                enabled = true,
                presetId = "social_viral_punch",
                brightness = 0.06f,
                contrast = 0.18f,
                vibrance = 0.30f,
                saturation = 0.14f,
                sharpness = 0.24f
            )
        ),
        ColorGradePresetSpec(
            id = "social_clean_minimal",
            category = ColorGradeCategory.SOCIAL_MEDIA,
            name = "Clean Minimal",
            description = "Soft neutral warmth for aesthetic lifestyle vlogs",
            swatchHexes = listOf(0xFFE6CCB2, 0xFFEDE0D4, 0xFF7F5539),
            grade = ColorGradeSpec(
                enabled = true,
                presetId = "social_clean_minimal",
                exposure = 0.12f,
                temperature = 0.10f,
                fade = 0.08f,
                saturation = -0.06f
            )
        ),
        ColorGradePresetSpec(
            id = "edits_disco_plum",
            category = ColorGradeCategory.SOCIAL_MEDIA,
            name = "Disco",
            description = "Muted lavender-plum highlights with retro sheen",
            swatchHexes = listOf(0xFF8C738B, 0xFF3E3144, 0xFFE5D4E8),
            grade = ColorGradeSpec(
                enabled = true,
                presetId = "edits_disco_plum",
                contrast = 0.14f,
                tint = 0.24f,
                saturation = -0.10f,
                fade = 0.14f,
                highlightsWheel = ColorWheelOffset(hueDegrees = 310f, amount = 0.22f)
            )
        ),
        ColorGradePresetSpec(
            id = "edits_leica_slate",
            category = ColorGradeCategory.CINEMATIC,
            name = "Leica",
            description = "Editorial cool-steel contrast with velvety shadows",
            swatchHexes = listOf(0xFF7B93AC, 0xFF283442, 0xFFE2E8F0),
            grade = ColorGradeSpec(
                enabled = true,
                presetId = "edits_leica_slate",
                contrast = 0.24f,
                temperature = -0.12f,
                saturation = -0.18f,
                shadows = -0.08f,
                sharpness = 0.20f
            )
        ),
        ColorGradePresetSpec(
            id = "edits_dv_vintage",
            category = ColorGradeCategory.VINTAGE,
            name = "DV Cam",
            description = "Warm early-2000s handheld camcorder grain & roll-off",
            swatchHexes = listOf(0xFF4F433D, 0xFFBFA58E, 0xFF2B2320),
            grade = ColorGradeSpec(
                enabled = true,
                presetId = "edits_dv_vintage",
                temperature = 0.18f,
                contrast = 0.10f,
                fade = 0.22f,
                saturation = -0.12f,
                vignette = 0.26f
            )
        ),
        ColorGradePresetSpec(
            id = "edits_studio_teal",
            category = ColorGradeCategory.COOL,
            name = "Studio Teal",
            description = "Deep cyan-teal studio tone with crisp skin separation",
            swatchHexes = listOf(0xFF0A607A, 0xFF0D2E3B, 0xFFC5EEF7),
            grade = ColorGradeSpec(
                enabled = true,
                presetId = "edits_studio_teal",
                temperature = -0.24f,
                contrast = 0.18f,
                vibrance = 0.16f,
                shadowsWheel = ColorWheelOffset(hueDegrees = 192f, amount = 0.28f)
            )
        ),
        ColorGradePresetSpec(
            id = "edits_tokyo_neon",
            category = ColorGradeCategory.MOODY,
            name = "Tokyo Neon",
            description = "Electric magenta-cyan night grade for urban reels",
            swatchHexes = listOf(0xFFD946EF, 0xFF06B6D4, 0xFF141122),
            grade = ColorGradeSpec(
                enabled = true,
                presetId = "edits_tokyo_neon",
                contrast = 0.26f,
                saturation = 0.24f,
                tint = 0.22f,
                shadowsWheel = ColorWheelOffset(hueDegrees = 190f, amount = 0.26f),
                highlightsWheel = ColorWheelOffset(hueDegrees = 315f, amount = 0.24f)
            )
        )
    )

    /**
     * All live Camera filter presets bridged 1:1 into ColorGradeSpec so every Camera look
     * can be re-applied or matched inside the Studio Editor with identical math.
     */
    val cameraPresets: List<ColorGradePresetSpec> by lazy {
        com.kimo.feature.camera.domain.model.CameraFilterCatalog.cameraCorePresets
            .filter { it.id != com.kimo.feature.camera.domain.model.CameraFilterCatalog.NONE.id }
            .map { cam ->
                val semanticCategory = when (cam.category) {
                    com.kimo.feature.camera.domain.model.CameraFilterCategory.CINEMATIC -> ColorGradeCategory.CINEMATIC
                    com.kimo.feature.camera.domain.model.CameraFilterCategory.WARM -> ColorGradeCategory.WARM
                    com.kimo.feature.camera.domain.model.CameraFilterCategory.COOL -> ColorGradeCategory.COOL
                    com.kimo.feature.camera.domain.model.CameraFilterCategory.VINTAGE -> ColorGradeCategory.VINTAGE
                    com.kimo.feature.camera.domain.model.CameraFilterCategory.PORTRAIT -> ColorGradeCategory.PORTRAIT
                    com.kimo.feature.camera.domain.model.CameraFilterCategory.BLACK_AND_WHITE -> ColorGradeCategory.BLACK_AND_WHITE
                    com.kimo.feature.camera.domain.model.CameraFilterCategory.TRAVEL -> ColorGradeCategory.TRAVEL
                    com.kimo.feature.camera.domain.model.CameraFilterCategory.NIGHT -> ColorGradeCategory.NIGHT
                    com.kimo.feature.camera.domain.model.CameraFilterCategory.PROFESSIONAL -> ColorGradeCategory.DOCUMENTARY
                    com.kimo.feature.camera.domain.model.CameraFilterCategory.NATURAL -> ColorGradeCategory.SOCIAL_MEDIA
                }
                ColorGradePresetSpec(
                    id = cam.id,
                    category = ColorGradeCategory.CAMERA,
                    secondaryCategory = semanticCategory,
                    name = cam.name,
                    description = "Camera Look • ${cam.category.label}",
                    swatchHexes = listOf(cam.previewSwatchHex),
                    grade = ColorGradeSpec(
                        enabled = true,
                        presetId = cam.id,
                        intensity = 1f,
                        exposure = cam.exposure,
                        contrast = cam.contrast - 1f,
                        saturation = cam.saturation - 1f,
                        temperature = cam.warmth,
                        tint = cam.tint,
                        vignette = cam.vignette
                    )
                )
            }
    }

    /**
     * Unified built-in catalog containing both Studio Editor grades and all Camera filters.
     */
    val builtInPresets: List<ColorGradePresetSpec> by lazy {
        editorCorePresets + cameraPresets
    }

    fun matchesCategory(preset: ColorGradePresetSpec, category: ColorGradeCategory): Boolean =
        category == ColorGradeCategory.ALL ||
            preset.category == category ||
            preset.secondaryCategory == category

    /**
     * Converts a user-saved Camera Pro Preset slot (C1/C2/C3) into a reusable Editor CustomColorPreset
     * preserving its filter, intensity, Photographic Style tone/color offsets, and cine mist warmth.
     */
    fun savedProPresetToColorPreset(
        saved: com.kimo.feature.camera.domain.model.SavedProPreset
    ): com.kimo.core.model.CustomColorPreset {
        val basePreset = com.kimo.feature.camera.domain.model.CameraFilterCatalog.byId(saved.activeFilterId)
        val k = saved.filterIntensity.coerceIn(0f, 1f)
        val hasBase = basePreset.id != com.kimo.feature.camera.domain.model.CameraFilterCatalog.NONE.id && k > 0.01f
        val mist = saved.cineMistStrength.intensity
        val presetId = "camera_pro_slot_${saved.slot.name.lowercase()}"
        val displayLabel = saved.label.trim().ifBlank { saved.slot.label }
        val grade = ColorGradeSpec(
            enabled = true,
            presetId = presetId,
            intensity = 1f,
            exposure = ((if (hasBase) basePreset.exposure * k else 0f) + saved.styleTone * 0.22f).coerceIn(-1f, 1f),
            contrast = ((if (hasBase) (basePreset.contrast - 1f) * k else 0f) - saved.styleTone * 0.14f).coerceIn(-0.6f, 0.9f),
            saturation = ((if (hasBase) (basePreset.saturation - 1f) * k else 0f) + saved.styleColor * 0.45f).coerceIn(-1f, 1f),
            temperature = ((if (hasBase) basePreset.warmth * k else 0f) + mist * 0.10f).coerceIn(-0.8f, 0.8f),
            tint = (if (hasBase) basePreset.tint * k else 0f).coerceIn(-0.6f, 0.6f),
            vignette = (if (hasBase) basePreset.vignette * k else 0f).coerceIn(0f, 0.85f),
            fade = (mist * 0.18f).coerceIn(0f, 0.5f),
            brightness = (mist * 0.05f).coerceIn(-0.3f, 0.3f)
        )
        return com.kimo.core.model.CustomColorPreset(
            id = presetId,
            name = "Cam ${saved.slot.label}: $displayLabel",
            grade = grade
        )
    }

    fun interpolateWithIntensity(presetGrade: ColorGradeSpec, intensity: Float): ColorGradeSpec {
        val k = intensity.coerceIn(0f, 1f)
        fun mix(target: Float, neutral: Float = 0f): Float = neutral + (target - neutral) * k
        return presetGrade.copy(
            enabled = true,
            intensity = k,
            exposure = mix(presetGrade.exposure),
            brightness = mix(presetGrade.brightness),
            contrast = mix(presetGrade.contrast),
            saturation = mix(presetGrade.saturation),
            temperature = mix(presetGrade.temperature),
            tint = mix(presetGrade.tint),
            highlights = mix(presetGrade.highlights),
            shadows = mix(presetGrade.shadows),
            whites = mix(presetGrade.whites),
            blacks = mix(presetGrade.blacks),
            vibrance = mix(presetGrade.vibrance),
            sharpness = mix(presetGrade.sharpness),
            vignette = mix(presetGrade.vignette),
            fade = mix(presetGrade.fade),
            redGain = mix(presetGrade.redGain, 1f),
            greenGain = mix(presetGrade.greenGain, 1f),
            blueGain = mix(presetGrade.blueGain, 1f),
            rgbCurveGamma = mix(presetGrade.rgbCurveGamma, 1f),
            lumaLift = mix(presetGrade.lumaLift),
            lumaGain = mix(presetGrade.lumaGain, 1f),
            hslHueShift = mix(presetGrade.hslHueShift),
            hslSaturation = mix(presetGrade.hslSaturation),
            hslLuminance = mix(presetGrade.hslLuminance),
            shadowsWheel = presetGrade.shadowsWheel.copy(amount = presetGrade.shadowsWheel.amount * k),
            midtonesWheel = presetGrade.midtonesWheel.copy(amount = presetGrade.midtonesWheel.amount * k),
            highlightsWheel = presetGrade.highlightsWheel.copy(amount = presetGrade.highlightsWheel.amount * k)
        )
    }

    private fun Float.finiteOr(fallback: Float = 0f): Float = if (isFinite()) this else fallback

    /**
     * Computes a 4x5 Android/Compose ColorMatrix array [20 floats] matching every active slider,
     * RGB channel gain, HSL saturation/luminance/hue, color wheel cast, fade, and LUT gain.
     */
    fun computeColorMatrixArray(spec: ColorGradeSpec): FloatArray {
        if (!spec.enabled) {
            return identityColorMatrix()
        }

        val safeExposure = spec.exposure.finiteOr(0f).coerceIn(-2f, 2f)
        val safeContrast = spec.contrast.finiteOr(0f).coerceIn(-0.6f, 0.9f)
        val safeGamma = spec.rgbCurveGamma.finiteOr(1f).coerceIn(0.6f, 1.6f)
        val safeLumaGain = spec.lumaGain.finiteOr(1f).coerceIn(0.5f, 1.6f)
        val safeWhites = spec.whites.finiteOr(0f).coerceIn(-1f, 1f)
        val safeBrightness = spec.brightness.finiteOr(0f).coerceIn(-1f, 1f)
        val safeHslLum = spec.hslLuminance.finiteOr(0f).coerceIn(-1f, 1f)
        val safeLumaLift = spec.lumaLift.finiteOr(0f).coerceIn(-1f, 1f)
        val safeShadows = spec.shadows.finiteOr(0f).coerceIn(-1f, 1f)
        val safeHighlights = spec.highlights.finiteOr(0f).coerceIn(-1f, 1f)
        val safeBlacks = spec.blacks.finiteOr(0f).coerceIn(-1f, 1f)
        val safeFade = spec.fade.finiteOr(0f).coerceIn(0f, 1f)
        val safeTemp = spec.temperature.finiteOr(0f).coerceIn(-1f, 1f)
        val safeTint = spec.tint.finiteOr(0f).coerceIn(-1f, 1f)
        val safeRedGain = spec.redGain.finiteOr(1f).coerceIn(0.2f, 2.5f)
        val safeGreenGain = spec.greenGain.finiteOr(1f).coerceIn(0.2f, 2.5f)
        val safeBlueGain = spec.blueGain.finiteOr(1f).coerceIn(0.2f, 2.5f)
        val safeSat = spec.saturation.finiteOr(0f).coerceIn(-1f, 1.5f)
        val safeVibrance = spec.vibrance.finiteOr(0f).coerceIn(-1f, 1.5f)
        val safeHslSat = spec.hslSaturation.finiteOr(0f).coerceIn(-1f, 1.5f)

        val exposureMul = 2.0.pow(safeExposure.toDouble()).toFloat()
        val contrastScale = (1f + safeContrast).coerceIn(0.3f, 2.2f)
        val gammaContrast = (1f / safeGamma).coerceIn(0.6f, 1.6f)
        val totalScale = (exposureMul * contrastScale * safeLumaGain * (1f + safeWhites * 0.16f) * (0.85f + 0.15f * gammaContrast))
            .finiteOr(1f)
            .coerceIn(0.25f, 3.0f)

        val baseOffset = (
            safeBrightness * 255f +
                safeHslLum * 180f +
                safeLumaLift * 140f +
                safeShadows * 28f +
                safeHighlights * 14f +
                safeBlacks * 36f +
                safeFade * 46f +
                (1f - contrastScale) * 127.5f
            ).finiteOr(0f)

        // Color wheel vectors
        fun wheelRgb(wheel: ColorWheelOffset): Triple<Float, Float, Float> {
            val amt = wheel.amount.finiteOr(0f).coerceIn(0f, 1f)
            if (amt <= 0.001f) return Triple(0f, 0f, 0f)
            val rad = wheel.hueDegrees.finiteOr(0f) * PI.toFloat() / 180f
            val r = cos(rad) * amt
            val g = cos(rad - 2.0943952f) * amt
            val b = cos(rad + 2.0943952f) * amt
            return Triple(r, g, b)
        }
        val (sr, sg, sb) = wheelRgb(spec.shadowsWheel)
        val (mr, mg, mb) = wheelRgb(spec.midtonesWheel)
        val (hr, hg, hb) = wheelRgb(spec.highlightsWheel)

        val lutK = spec.lutIntensity.finiteOr(1f).coerceIn(0f, 1f)
        val effLutR = 1f + (spec.lutRedGain.finiteOr(1f) - 1f) * lutK
        val effLutG = 1f + (spec.lutGreenGain.finiteOr(1f) - 1f) * lutK
        val effLutB = 1f + (spec.lutBlueGain.finiteOr(1f) - 1f) * lutK

        val (masterSlopeRaw, masterBiasRaw) = SplineLutGenerator.approximateLinearTransform(spec.masterCurvePoints)
        val (rCurveSlopeRaw, rCurveBiasRaw) = SplineLutGenerator.approximateLinearTransform(spec.redCurvePoints)
        val (gCurveSlopeRaw, gCurveBiasRaw) = SplineLutGenerator.approximateLinearTransform(spec.greenCurvePoints)
        val (bCurveSlopeRaw, bCurveBiasRaw) = SplineLutGenerator.approximateLinearTransform(spec.blueCurvePoints)
        val masterSlope = masterSlopeRaw.finiteOr(1f)
        val masterBias = masterBiasRaw.finiteOr(0f)
        val rCurveSlope = rCurveSlopeRaw.finiteOr(1f)
        val rCurveBias = rCurveBiasRaw.finiteOr(0f)
        val gCurveSlope = gCurveSlopeRaw.finiteOr(1f)
        val gCurveBias = gCurveBiasRaw.finiteOr(0f)
        val bCurveSlope = bCurveSlopeRaw.finiteOr(1f)
        val bCurveBias = bCurveBiasRaw.finiteOr(0f)

        val rGain = (safeRedGain * effLutR * masterSlope * rCurveSlope * (1f + safeTemp * 0.22f + safeTint * 0.08f + mr * 0.25f + hr * 0.18f))
            .finiteOr(1f)
            .coerceIn(0.35f, 2.4f)
        val gGain = (safeGreenGain * effLutG * masterSlope * gCurveSlope * (1f - safeTint * 0.18f + mg * 0.25f + hg * 0.18f))
            .finiteOr(1f)
            .coerceIn(0.35f, 2.4f)
        val bGain = (safeBlueGain * effLutB * masterSlope * bCurveSlope * (1f - safeTemp * 0.22f + safeTint * 0.08f + mb * 0.25f + hb * 0.18f))
            .finiteOr(1f)
            .coerceIn(0.35f, 2.4f)

        val rOff = (baseOffset + sr * 38f + (masterBias + rCurveBias) * 255f).finiteOr(0f)
        val gOff = (baseOffset + sg * 38f + (masterBias + gCurveBias) * 255f).finiteOr(0f)
        val bOff = (baseOffset + sb * 38f + (masterBias + bCurveBias) * 255f).finiteOr(0f)

        // Saturation + Vibrance + HSL saturation combined into luminance-preserving saturation matrix
        val totalSat = (1f + safeSat + safeVibrance * 0.55f + safeHslSat).finiteOr(1f).coerceIn(0f, 2.5f)
        val invSat = 1f - totalSat
        val lumR = 0.2126f * invSat
        val lumG = 0.7152f * invSat
        val lumB = 0.0722f * invSat

        val m = FloatArray(20)
        m[0] = (lumR + totalSat) * totalScale * rGain
        m[1] = lumG * totalScale * rGain
        m[2] = lumB * totalScale * rGain
        m[3] = 0f
        m[4] = rOff

        m[5] = lumR * totalScale * gGain
        m[6] = (lumG + totalSat) * totalScale * gGain
        m[7] = lumB * totalScale * gGain
        m[8] = 0f
        m[9] = gOff

        m[10] = lumR * totalScale * bGain
        m[11] = lumG * totalScale * bGain
        m[12] = (lumB + totalSat) * totalScale * bGain
        m[13] = 0f
        m[14] = bOff

        m[15] = 0f
        m[16] = 0f
        m[17] = 0f
        m[18] = 1f
        m[19] = 0f

        val fallback = identityColorMatrix()
        for (i in m.indices) {
            if (!m[i].isFinite()) m[i] = fallback[i]
        }
        return m
    }

    @OptIn(UnstableApi::class)
    fun buildMedia3ColorEffects(spec: ColorGradeSpec): List<Effect> {
        if (!spec.enabled) return emptyList()
        val out = mutableListOf<Effect>()

        val m = computeColorMatrixArray(spec)
        // Media3 RgbMatrix applies a 4x4 homogeneous linear transform in [0..1] RGB space
        val mat4 = floatArrayOf(
            m[0], m[1], m[2], m[4] / 255f,
            m[5], m[6], m[7], m[9] / 255f,
            m[10], m[11], m[12], m[14] / 255f,
            0f, 0f, 0f, 1f
        )
        out += RgbMatrix { _, _ -> mat4 }

        if (kotlin.math.abs(spec.hslHueShift) > 1f) {
            out += HslAdjustment.Builder()
                .adjustHue(spec.hslHueShift.coerceIn(-180f, 180f))
                .build()
        }

        // Phase 8: Exact 256-entry GPU 1D LUT Tone Curve pass (Master + R/G/B) when customized
        val toneLuts = SplineLutGenerator.computeChannelLuts(spec)
        if (!toneLuts.isIdentity) {
            out += ToneCurveLutGlEffect(toneLuts)
        }
        return out
    }

    fun importCubeLut(context: Context, uri: Uri): ImportedCubeLut? {
        return runCatching {
            val resolver = context.contentResolver
            var displayName = "Custom LUT"
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        displayName = cursor.getString(idx) ?: displayName
                    }
                }
            }
            val lutDir = File(context.filesDir, "color_luts").apply { mkdirs() }
            val dest = File(lutDir, "lut_${UUID.randomUUID().toString().take(8)}.cube")
            resolver.openInputStream(uri)?.use { input ->
                dest.outputStream().use { output ->
                    input.copyTo(output)
                }
            } ?: return null

            // Sample RGB centroids from the 3D LUT entries to map into real GPU color gains
            var sumR = 0.0
            var sumG = 0.0
            var sumB = 0.0
            var count = 0
            dest.bufferedReader().useLines { lines ->
                for (raw in lines) {
                    val line = raw.trim()
                    if (line.isEmpty() || line.startsWith("#") || line.startsWith("TITLE") ||
                        line.startsWith("LUT_") || line.startsWith("DOMAIN_")
                    ) continue
                    val parts = line.split(Regex("\\s+"))
                    if (parts.size == 3) {
                        val r = parts[0].toDoubleOrNull()
                        val g = parts[1].toDoubleOrNull()
                        val b = parts[2].toDoubleOrNull()
                        if (r != null && g != null && b != null) {
                            sumR += r
                            sumG += g
                            sumB += b
                            count++
                        }
                    }
                }
            }
            if (count == 0) {
                dest.delete()
                return null
            }
            val meanR = (sumR / count).toFloat().coerceIn(0.15f, 0.9f)
            val meanG = (sumG / count).toFloat().coerceIn(0.15f, 0.9f)
            val meanB = (sumB / count).toFloat().coerceIn(0.15f, 0.9f)
            // Neutral 3D LUT cube centroid is (0.5, 0.5, 0.5)
            val redGain = (meanR / 0.5f).coerceIn(0.65f, 1.45f)
            val greenGain = (meanG / 0.5f).coerceIn(0.65f, 1.45f)
            val blueGain = (meanB / 0.5f).coerceIn(0.65f, 1.45f)

            ImportedCubeLut(
                filePath = dest.absolutePath,
                displayName = displayName.substringBeforeLast("."),
                redGain = redGain,
                greenGain = greenGain,
                blueGain = blueGain
            )
        }.getOrNull()
    }

    /**
     * Copycat Color Grading Engine: decodes an Android Photo Picker reference image at safe preview
     * scale on IO threads, extracts tonal contrast, black fade, white balance temperature/tint,
     * saturation/vibrance, radial vignette, and 3-way Shadow/Midtone/Highlight color wheels.
     */
    suspend fun extractColorGradeFromImageUri(
        context: Context,
        uri: Uri
    ): Pair<ColorGradeSpec, String>? = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            var displayName = "Copycat Grade"
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val rawName = cursor.getString(idx)?.substringBeforeLast(".")?.trim()
                        if (!rawName.isNullOrBlank()) {
                            displayName = rawName.take(24)
                        }
                    }
                }
            }

            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }
            val srcW = boundsOpts.outWidth
            val srcH = boundsOpts.outHeight
            if (srcW <= 0 || srcH <= 0) return@runCatching null

            var sampleSize = 1
            while (maxOf(srcW, srcH) / sampleSize > 256) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return@runCatching null

            val targetMax = 160
            val w = decoded.width.coerceAtLeast(1)
            val h = decoded.height.coerceAtLeast(1)
            val scaled = if (maxOf(w, h) > targetMax) {
                val scale = targetMax.toFloat() / maxOf(w, h).toFloat()
                Bitmap.createScaledBitmap(
                    decoded,
                    (w * scale).toInt().coerceAtLeast(1),
                    (h * scale).toInt().coerceAtLeast(1),
                    true
                )
            } else {
                decoded
            }
            val sw = scaled.width
            val sh = scaled.height
            val pixels = IntArray(sw * sh)
            scaled.getPixels(pixels, 0, sw, 0, 0, sw, sh)
            if (scaled !== decoded && !scaled.isRecycled) scaled.recycle()
            if (!decoded.isRecycled) decoded.recycle()

            val grade = analyzeRgbPixelsToGrade(pixels, sw, sh)
            grade to displayName
        }.getOrNull()
    }

    /**
     * Pure pixel-histogram & 3-zone chromatic statistical analyzer mapping ARGB pixel arrays
     * into an editable [ColorGradeSpec] tagged as `"copycat"`.
     */
    fun analyzeRgbPixelsToGrade(
        pixels: IntArray,
        width: Int,
        height: Int
    ): ColorGradeSpec {
        if (pixels.isEmpty() || width <= 0 || height <= 0) {
            return ColorGradeSpec(enabled = true, presetId = "copycat", intensity = 1f)
        }
        val hist = IntArray(64)
        var validCount = 0
        var sumR = 0.0
        var sumG = 0.0
        var sumB = 0.0
        var sumLuma = 0.0
        var sumSat = 0.0

        var shdR = 0.0
        var shdG = 0.0
        var shdB = 0.0
        var shdCount = 0

        var midR = 0.0
        var midG = 0.0
        var midB = 0.0
        var midCount = 0

        var hiR = 0.0
        var hiG = 0.0
        var hiB = 0.0
        var hiCount = 0

        var centerLumaSum = 0.0
        var centerCount = 0
        var cornerLumaSum = 0.0
        var cornerCount = 0

        val wF = width.toFloat().coerceAtLeast(1f)
        val hF = height.toFloat().coerceAtLeast(1f)

        for (y in 0 until height) {
            val ny = (y + 0.5f) / hF - 0.5f
            val rowOffset = y * width
            for (x in 0 until width) {
                val idx = rowOffset + x
                if (idx >= pixels.size) break
                val argb = pixels[idx]
                val a = (argb ushr 24) and 0xFF
                if (a < 8) continue

                val r = ((argb ushr 16) and 0xFF) / 255f
                val g = ((argb ushr 8) and 0xFF) / 255f
                val b = (argb and 0xFF) / 255f

                val luma = (0.2126f * r + 0.7152f * g + 0.0722f * b).coerceIn(0f, 1f)
                val maxC = maxOf(r, g, b)
                val minC = minOf(r, g, b)
                val sat = if (maxC > 0.001f) (maxC - minC) / maxC else 0f

                val bin = (luma * 63f).toInt().coerceIn(0, 63)
                hist[bin]++
                validCount++

                sumR += r
                sumG += g
                sumB += b
                sumLuma += luma
                sumSat += sat

                when {
                    luma < 0.30f -> {
                        shdR += r; shdG += g; shdB += b; shdCount++
                    }
                    luma > 0.70f -> {
                        hiR += r; hiG += g; hiB += b; hiCount++
                    }
                    else -> {
                        midR += r; midG += g; midB += b; midCount++
                    }
                }

                val nx = (x + 0.5f) / wF - 0.5f
                val rad2 = nx * nx + ny * ny
                if (rad2 < 0.06f) {
                    centerLumaSum += luma
                    centerCount++
                } else if (rad2 > 0.28f) {
                    cornerLumaSum += luma
                    cornerCount++
                }
            }
        }

        if (validCount == 0) {
            return ColorGradeSpec(enabled = true, presetId = "copycat", intensity = 1f)
        }

        fun percentileLuma(q: Float): Float {
            val target = (validCount * q).toInt().coerceIn(0, validCount - 1)
            var acc = 0
            for (i in 0 until 64) {
                acc += hist[i]
                if (acc > target) {
                    return i / 63f
                }
            }
            return 1f
        }

        val meanR = (sumR / validCount).toFloat()
        val meanG = (sumG / validCount).toFloat()
        val meanB = (sumB / validCount).toFloat()
        val meanLuma = (sumLuma / validCount).toFloat()
        val meanSat = (sumSat / validCount).toFloat()

        val p5 = percentileLuma(0.05f)
        val p25 = percentileLuma(0.25f)
        val p75 = percentileLuma(0.75f)
        val p95 = percentileLuma(0.95f)
        val drSpread = (p95 - p5).coerceIn(0.05f, 1f)
        val midSpread = (p75 - p25).coerceIn(0.04f, 0.75f)

        val isMonochrome = meanSat < 0.065f
        val exposure = ((meanLuma - 0.46f) * 0.48f).coerceIn(-0.42f, 0.42f)
        val contrast = if (isMonochrome) {
            (((drSpread - 0.68f) * 0.75f) + 0.14f).coerceIn(-0.20f, 0.55f)
        } else {
            (((drSpread - 0.72f) * 0.62f) + ((midSpread - 0.30f) * 0.32f)).coerceIn(-0.34f, 0.55f)
        }

        val fade = if (p5 > 0.055f) ((p5 - 0.05f) * 1.45f).coerceIn(0f, 0.36f) else 0f
        val blacks = when {
            p5 < 0.025f && meanLuma < 0.42f -> -((0.03f - p5) * 3.0f).coerceIn(0f, 0.24f)
            else -> ((p5 - 0.045f) * 0.55f).coerceIn(-0.18f, 0.18f)
        }
        val highlights = ((0.88f - p95) * 0.42f).coerceIn(-0.24f, 0.24f)

        val saturation = if (isMonochrome) {
            -0.94f
        } else {
            ((meanSat - 0.30f) * 0.92f).coerceIn(-0.62f, 0.52f)
        }
        val vibrance = if (isMonochrome) 0f else ((meanSat - 0.28f) * 0.50f).coerceIn(-0.28f, 0.32f)

        val temperature = if (isMonochrome) {
            0f
        } else {
            ((meanR - meanB) * 0.95f).coerceIn(-0.52f, 0.52f)
        }
        val tint = if (isMonochrome) {
            0f
        } else {
            ((((meanR + meanB) * 0.5f) - meanG) * 0.90f).coerceIn(-0.42f, 0.42f)
        }

        fun zoneColorWheel(sr: Double, sg: Double, sb: Double, cnt: Int, boost: Float): ColorWheelOffset {
            if (isMonochrome || cnt < 16) return ColorWheelOffset()
            val zr = (sr / cnt).toFloat()
            val zg = (sg / cnt).toFloat()
            val zb = (sb / cnt).toFloat()
            val zl = (0.2126f * zr + 0.7152f * zg + 0.0722f * zb)
            val dr = zr - zl
            val dg = zg - zl
            val db = zb - zl
            val chroma = sqrt(dr * dr + dg * dg + db * db)
            if (chroma < 0.015f) return ColorWheelOffset()
            val hueRad = atan2(1.7320508f * (zg - zb), 2f * zr - zg - zb)
            var hueDeg = (hueRad * (180f / PI.toFloat()))
            if (hueDeg < 0f) hueDeg += 360f
            val amt = ((chroma - 0.012f) * boost).coerceIn(0f, 0.34f)
            return ColorWheelOffset(hueDegrees = hueDeg, amount = amt)
        }

        val centerLuma = if (centerCount > 0) (centerLumaSum / centerCount).toFloat() else meanLuma
        val cornerLuma = if (cornerCount > 0) (cornerLumaSum / cornerCount).toFloat() else meanLuma
        val vignette = if (centerLuma - cornerLuma > 0.09f) {
            ((centerLuma - cornerLuma) * 0.90f).coerceIn(0f, 0.42f)
        } else {
            0f
        }

        return ColorGradeSpec(
            enabled = true,
            presetId = "copycat",
            intensity = 1.0f,
            exposure = exposure,
            contrast = contrast,
            saturation = saturation,
            vibrance = vibrance,
            temperature = temperature,
            tint = tint,
            highlights = highlights,
            blacks = blacks,
            fade = fade,
            vignette = vignette,
            shadowsWheel = zoneColorWheel(shdR, shdG, shdB, shdCount, 1.35f),
            midtonesWheel = zoneColorWheel(midR, midG, midB, midCount, 1.10f),
            highlightsWheel = zoneColorWheel(hiR, hiG, hiB, hiCount, 1.25f)
        )
    }

    private fun identityColorMatrix(): FloatArray = floatArrayOf(
        1f, 0f, 0f, 0f, 0f,
        0f, 1f, 0f, 0f, 0f,
        0f, 0f, 1f, 0f, 0f,
        0f, 0f, 0f, 1f, 0f
    )
}

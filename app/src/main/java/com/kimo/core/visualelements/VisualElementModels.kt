package com.kimo.core.visualelements

import kotlinx.serialization.Serializable

@Serializable
enum class VisualElementType(val label: String) {
    CARD("Card"),
    LABEL("Label"),
    BADGE("Badge"),
    CALLOUT("Callout"),
    ARROW("Arrow"),
    PRODUCT("Product"),
    MOCKUP("Mockup"),
    CHART("Chart"),
    COUNTER("Counter"),
    STICKER("Sticker"),
    SHAPE("Shape"),
    PARTICLE("Particle"),
    FRAME("Frame"),
    IMAGE("Image"),
    CUSTOM("Custom")
}

@Serializable
enum class ElementLayer(val label: String, val zOrderBase: Float) {
    BACKGROUND("Background", 0.5f),
    BROLL("B-Roll", 1.2f),
    SUBJECT("Subject", 2.2f),
    FOREGROUND("Foreground", 3.6f),
    UI_OVERLAY("UI Overlay", 4.6f)
}

@Serializable
enum class VisualCategory(val label: String, val code: String) {
    CARDS("Cards", "A"),
    LABELS("Labels", "B"),
    CALLOUTS("Callouts", "C"),
    PRODUCTS("Products", "D"),
    CHARTS("Charts", "E"),
    SOCIAL("Social", "F"),
    CINEMATIC("FX", "G"),
    CUSTOM("Custom", "U")
}

enum class VisualFilter(val label: String) {
    ALL("All"),
    FAVORITES("Fav"),
    RECENT("Recent"),
    CARDS("Cards"),
    LABELS("Labels"),
    CALLOUTS("Callouts"),
    PRODUCTS("Products"),
    CHARTS("Charts"),
    SOCIAL("Social"),
    CINEMATIC("FX"),
    CUSTOM("Custom")
}

@Serializable
enum class VisualAnimationPreset(val id: String, val label: String) {
    FADE_UP("fade_up", "Fade Up"),
    FADE_DOWN("fade_down", "Fade Down"),
    POP_SCALE("pop_scale", "Pop"),
    SLIDE_LEFT("slide_left", "Slide L"),
    SLIDE_RIGHT("slide_right", "Slide R"),
    ZOOM_IN("zoom_in", "Zoom In"),
    FLOAT_BOB("float_bob", "Float"),
    NONE("none", "None")
}

@Serializable
enum class VisualOutAnimationPreset(val id: String, val label: String) {
    FADE_OUT("fade_out", "Fade Out"),
    SLIDE_DOWN("slide_down", "Drop Out"),
    SHRINK_OUT("shrink_out", "Shrink"),
    ZOOM_OUT("zoom_out", "Zoom Out"),
    NONE("none", "None")
}

@Serializable
data class VisualKeyframe(
    val id: String,
    val offsetMs: Long,
    val x: Float? = null,
    val y: Float? = null,
    val scale: Float? = null,
    val rotation: Float? = null,
    val opacity: Float? = null
)

@Serializable
data class VisualChartBar(
    val label: String,
    val value: Float
)

/**
 * Unified, configurable, animated timeline object representing any B-Roll card, prop, label,
 * callout, product showcase, UI mockup, infographic, social prop, or cinematic overlay.
 *
 * All positional coordinates ([x], [y], [width], [height]) are normalized (`0f..1f`) relative
 * to the composition canvas so elements adapt seamlessly to 9:16, 16:9, 1:1, and 4:5 exports.
 */
@Serializable
data class VisualElement(
    val id: String,
    val templateId: String,
    val type: VisualElementType,
    val layer: ElementLayer = ElementLayer.FOREGROUND,
    val x: Float = 0.5f,
    val y: Float = 0.5f,
    val width: Float = 0.48f,
    val height: Float = 0.16f,
    val rotation: Float = 0f,
    val scale: Float = 1f,
    val opacity: Float = 1f,
    val cornerRadius: Float = 20f,
    val backgroundColor: Long = 0xCC161B26L,
    val foregroundColor: Long = 0xFFFFFFFFL,
    val accentColor: Long = 0xFF38BDF8L,
    val borderWidth: Float = 1.2f,
    val blurStrength: Float = 0.35f,
    val shadowStrength: Float = 0.45f,
    val startTimeMs: Long = 0L,
    val durationMs: Long = 3_000L,
    val animationIn: String = VisualAnimationPreset.FADE_UP.id,
    val animationOut: String = VisualOutAnimationPreset.FADE_OUT.id,
    val text: String = "",
    val subtext: String = "",
    val metaText: String = "",
    val counterTarget: Float = 100f,
    val counterPrefix: String = "",
    val counterSuffix: String = "%",
    val pointerAngleDeg: Float = 225f,
    val chartBars: List<VisualChartBar> = emptyList(),
    val assetUri: String? = null,
    val zIndex: Int = 0,
    val groupId: String? = null,
    val pinnedToSubject: Boolean = false,
    val visible: Boolean = true,
    val blendModeName: String = "normal",
    val keyframes: List<VisualKeyframe> = emptyList(),
    val density: Float = 0.5f,
    val motionSpeed: Float = 1.0f
)

@Serializable
data class VisualTemplate(
    val id: String,
    val number: Int,
    val name: String,
    val category: VisualCategory,
    val type: VisualElementType,
    val layer: ElementLayer = ElementLayer.FOREGROUND,
    val width: Float = 0.48f,
    val height: Float = 0.16f,
    val defaultX: Float = 0.5f,
    val defaultY: Float = 0.5f,
    val cornerRadius: Float = 20f,
    val backgroundColor: Long = 0xCC161B26L,
    val foregroundColor: Long = 0xFFFFFFFFL,
    val accentColor: Long = 0xFF38BDF8L,
    val borderWidth: Float = 1.2f,
    val blurStrength: Float = 0.35f,
    val shadowStrength: Float = 0.45f,
    val durationMs: Long = 3_000L,
    val animationIn: String = VisualAnimationPreset.FADE_UP.id,
    val animationOut: String = VisualOutAnimationPreset.FADE_OUT.id,
    val sampleText: String = "",
    val sampleSubtext: String = "",
    val sampleMeta: String = "",
    val counterTarget: Float = 100f,
    val counterPrefix: String = "",
    val counterSuffix: String = "%",
    val pointerAngleDeg: Float = 225f,
    val chartBars: List<VisualChartBar> = emptyList(),
    val badge: String = "",
    val keywords: List<String> = emptyList(),
    val isCustom: Boolean = false,
    val density: Float = 0.5f
)

/**
 * Reusable style snapshot for Copy Style / Paste Style across visual elements.
 */
@Serializable
data class VisualStyleClipboard(
    val backgroundColor: Long,
    val foregroundColor: Long,
    val accentColor: Long,
    val cornerRadius: Float,
    val borderWidth: Float,
    val blurStrength: Float,
    val shadowStrength: Float,
    val opacity: Float,
    val animationIn: String,
    val animationOut: String,
    val blendModeName: String
)

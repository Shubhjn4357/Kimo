package com.kimo.feature.camera.domain.model

import kotlinx.serialization.Serializable

/**
 * Multi-Panel Split & Collage layouts supporting 2, 3, and 4 frames in Top-Down,
 * Left-Right, Hero-Split, Floating PiP, and 2×2 Grid arrangements.
 */
@Serializable
enum class MultiPanelLayoutStyle(
    val label: String,
    val shortLabel: String,
    val panelCount: Int,
    val orientationHint: String
) {
    TWO_TOP_BOTTOM("Top / Down", "2 V", 2, "Top-Down"),
    TWO_LEFT_RIGHT("Left / Right", "2 H", 2, "Side-by-Side"),
    TWO_PIP_FLOAT("Float PiP", "PiP", 2, "Draggable PiP"),
    THREE_TOP_DOWN("3 Rows", "3 V", 3, "Top-Down 3"),
    THREE_LEFT_RIGHT("3 Columns", "3 H", 3, "Left-Right 3"),
    THREE_HERO_TOP("1 Top + 2 Bot", "1+2", 3, "Hero Top"),
    THREE_HERO_LEFT("1 Left + 2 R", "1|2", 3, "Hero Left"),
    FOUR_GRID_2X2("2×2 Grid", "2×2", 4, "Quad Grid"),
    FOUR_TOP_DOWN("4 Rows", "4 V", 4, "4-Strip Vertical"),
    FOUR_LEFT_RIGHT("4 Columns", "4 H", 4, "4-Strip Horizontal");

    companion object {
        fun forPanelCount(count: Int): List<MultiPanelLayoutStyle> = entries.filter { it.panelCount == count }
    }
}

/**
 * Individual transform state for each panel inside Multi-Panel / Dual mode
 * driven directly by 2-finger pinch-to-zoom, 2-finger rotate, and 1-finger pan gestures.
 */
@Serializable
data class PanelSlotTransform(
    val scale: Float = 1f,
    val rotationDeg: Float = 0f,
    val offsetXNorm: Float = 0f,
    val offsetYNorm: Float = 0f,
    val mirrored: Boolean = false,
    val useSecondaryLens: Boolean = false
) {
    val isIdentity: Boolean
        get() = kotlin.math.abs(scale - 1f) < 0.01f &&
            kotlin.math.abs(rotationDeg) < 0.5f &&
            kotlin.math.abs(offsetXNorm) < 0.005f &&
            kotlin.math.abs(offsetYNorm) < 0.005f
}

/**
 * User-picked photo or video attached live to a specific Multi-Panel split slot.
 */
@Serializable
data class MultiPanelSlotMedia(
    val localPath: String,
    val isVideo: Boolean = false
)

/**
 * Complete state for Dual / Multi-Panel Split Camera mode.
 * All split ratios are live-adjusted via draggable handles (`0.20f..0.80f`).
 */
@Serializable
data class MultiPanelState(
    val layout: MultiPanelLayoutStyle = MultiPanelLayoutStyle.TWO_TOP_BOTTOM,
    val activeSlotIndex: Int = 0,
    val primarySplitRatio: Float = 0.50f,
    val secondarySplitRatio: Float = 0.50f,
    val tertiarySplitRatio: Float = 0.75f,
    val pipOffsetXNorm: Float = 0.62f,
    val pipOffsetYNorm: Float = 0.14f,
    val pipWidthFraction: Float = 0.34f,
    val pipRotationDeg: Float = 0f,
    val gutterWidthDp: Float = 3f,
    val panelCornerRadiusDp: Float = 12f,
    val sequentialCaptureEnabled: Boolean = false,
    val sequentialNextSlotIndex: Int = 0,
    val audioMixBalance: Float = 0.5f,
    val slotTransforms: Map<Int, PanelSlotTransform> = mapOf(
        1 to PanelSlotTransform(useSecondaryLens = true)
    ),
    val slotCustomMedia: Map<Int, MultiPanelSlotMedia> = emptyMap()
) {
    fun transformFor(slotIndex: Int): PanelSlotTransform {
        return slotTransforms[slotIndex] ?: PanelSlotTransform(useSecondaryLens = slotIndex == 1)
    }

    fun threeWayRatios(): Pair<Float, Float> {
        val r1 = primarySplitRatio.coerceIn(0.18f, 0.56f)
        val r2 = secondarySplitRatio.coerceIn((r1 + 0.18f).coerceAtMost(0.82f), 0.84f)
        return r1 to r2
    }

    fun fourWayRatios(): Triple<Float, Float, Float> {
        val r1 = primarySplitRatio.coerceIn(0.14f, 0.42f)
        val r2 = secondarySplitRatio.coerceIn((r1 + 0.14f).coerceAtMost(0.66f), 0.68f)
        val r3 = tertiarySplitRatio.coerceIn((r2 + 0.14f).coerceAtMost(0.86f), 0.88f)
        return Triple(r1, r2, r3)
    }
}

enum class CameraFrameCategory(val label: String) {
    ALL("All"),
    CLOCK("Clock & Time"),
    LOCATION("Location"),
    FILM("Film & Retro"),
    EDITORIAL("Editorial"),
    CINEMA("Cinema & HUD"),
    COLLAGE("Collage & Art")
}

@Serializable
enum class CameraFrameStyleId {
    NONE,
    // Clock & Time (6)
    QUARTZ_DATE_98,
    SWISS_CLOCK_MINIMAL,
    VHS_REC_TIME,
    FLIP_CLOCK_MONO,
    SUNDIAL_GOLDEN_HOUR,
    NEON_DIGITAL_WATCH,
    // Location & GPS (6)
    POSTCARD_CITY,
    GPS_FIELD_LOG,
    PASSPORT_TRAVEL,
    WEATHER_GEO_CARD,
    ROADTRIP_MILEPOST,
    LAT_LON_STAMP_CORNER,
    // Film & Retro (7)
    POLAROID_CLASSIC,
    POLAROID_BLACK,
    KODAK_35MM_SPROCKET,
    FUJI_MEDIUM_120,
    SUPER_8_GATE,
    DISPOSABLE_01,
    CONTACT_SHEET_PRO,
    // Editorial & Magazine (5)
    VOGUE_COVER,
    LEICA_GALLERY_BAR,
    MUSEUM_MATTE,
    DAILY_DISPATCH,
    VINYL_ALBUM_SLEEVE,
    // Cinema & Tech HUD (6)
    ANAMORPHIC_239,
    DIRECTOR_CLAPPER,
    ARRI_MONITOR_HUD,
    DOC_LOWER_THIRD,
    NOTHING_DOT_MATRIX,
    CYBER_TELEMETRY_HUD,
    // Collage & Art (3)
    PHOTOBOOTH_STRIP,
    COMIC_MANGA_GUTTER,
    SCRAPBOOK_TAPE
}

data class CameraFrameSpec(
    val id: CameraFrameStyleId,
    val name: String,
    val shortTag: String,
    val category: CameraFrameCategory,
    val defaultBorderHex: Long,
    val defaultAccentHex: Long,
    val usesLocation: Boolean = false,
    val usesClock: Boolean = false,
    val usesExif: Boolean = false,
    val defaultCaption: String = ""
)

object CameraFrameCatalog {
    val frames: List<CameraFrameSpec> = listOf(
        CameraFrameSpec(
            id = CameraFrameStyleId.NONE,
            name = "Clean View",
            shortTag = "RAW",
            category = CameraFrameCategory.ALL,
            defaultBorderHex = 0x00000000L,
            defaultAccentHex = 0xFFFFFFFFL
        ),
        // --- Clock & Time ---
        CameraFrameSpec(
            id = CameraFrameStyleId.QUARTZ_DATE_98,
            name = "'98 Quartz",
            shortTag = "TIME",
            category = CameraFrameCategory.CLOCK,
            defaultBorderHex = 0x00000000L,
            defaultAccentHex = 0xFFFF6D1FL,
            usesClock = true
        ),
        CameraFrameSpec(
            id = CameraFrameStyleId.SWISS_CLOCK_MINIMAL,
            name = "Swiss Clock",
            shortTag = "CLOCK",
            category = CameraFrameCategory.CLOCK,
            defaultBorderHex = 0xFFF7F5F0L,
            defaultAccentHex = 0xFFD71921L,
            usesClock = true,
            defaultCaption = "PRECISION TIME"
        ),
        CameraFrameSpec(
            id = CameraFrameStyleId.VHS_REC_TIME,
            name = "VHS '94 OSD",
            shortTag = "VHS",
            category = CameraFrameCategory.CLOCK,
            defaultBorderHex = 0xFF0A0A0CL,
            defaultAccentHex = 0xFF00E676L,
            usesClock = true
        ),
        CameraFrameSpec(
            id = CameraFrameStyleId.FLIP_CLOCK_MONO,
            name = "Flip Clock",
            shortTag = "FLIP",
            category = CameraFrameCategory.CLOCK,
            defaultBorderHex = 0xFF141518L,
            defaultAccentHex = 0xFFF2F2F2L,
            usesClock = true
        ),
        CameraFrameSpec(
            id = CameraFrameStyleId.SUNDIAL_GOLDEN_HOUR,
            name = "Golden Hour",
            shortTag = "SOLAR",
            category = CameraFrameCategory.CLOCK,
            defaultBorderHex = 0xFF1F1711L,
            defaultAccentHex = 0xFFFFC857L,
            usesClock = true,
            usesLocation = true
        ),
        CameraFrameSpec(
            id = CameraFrameStyleId.NEON_DIGITAL_WATCH,
            name = "Chrono Neon",
            shortTag = "DIGI",
            category = CameraFrameCategory.CLOCK,
            defaultBorderHex = 0xFF070B12L,
            defaultAccentHex = 0xFF00E5FFL,
            usesClock = true
        ),
        // --- Location & GPS ---
        CameraFrameSpec(
            id = CameraFrameStyleId.POSTCARD_CITY,
            name = "City Postcard",
            shortTag = "GEO",
            category = CameraFrameCategory.LOCATION,
            defaultBorderHex = 0xFFF5EFE2L,
            defaultAccentHex = 0xFFD71921L,
            usesLocation = true,
            usesClock = true,
            defaultCaption = "GREETINGS FROM"
        ),
        CameraFrameSpec(
            id = CameraFrameStyleId.GPS_FIELD_LOG,
            name = "GPS Field Log",
            shortTag = "GPS",
            category = CameraFrameCategory.LOCATION,
            defaultBorderHex = 0xFF0E1311L,
            defaultAccentHex = 0xFF4ADE80L,
            usesLocation = true,
            usesClock = true
        ),
        CameraFrameSpec(
            id = CameraFrameStyleId.PASSPORT_TRAVEL,
            name = "Passport Ink",
            shortTag = "STAMP",
            category = CameraFrameCategory.LOCATION,
            defaultBorderHex = 0xFFF3EBDDL,
            defaultAccentHex = 0xFF1E3A8AL,
            usesLocation = true,
            usesClock = true,
            defaultCaption = "ARRIVAL"
        ),
        CameraFrameSpec(
            id = CameraFrameStyleId.WEATHER_GEO_CARD,
            name = "Geo Glass Card",
            shortTag = "PIN",
            category = CameraFrameCategory.LOCATION,
            defaultBorderHex = 0xCC10141BL,
            defaultAccentHex = 0xFF60A5FAL,
            usesLocation = true,
            usesClock = true,
            usesExif = true
        ),
        CameraFrameSpec(
            id = CameraFrameStyleId.ROADTRIP_MILEPOST,
            name = "Roadtrip Tag",
            shortTag = "ROUTE",
            category = CameraFrameCategory.LOCATION,
            defaultBorderHex = 0xFF171A1EL,
            defaultAccentHex = 0xFFFBBF24L,
            usesLocation = true,
            usesClock = true,
            defaultCaption = "ON THE ROAD"
        ),
        CameraFrameSpec(
            id = CameraFrameStyleId.LAT_LON_STAMP_CORNER,
            name = "Minimal Coords",
            shortTag = "COORD",
            category = CameraFrameCategory.LOCATION,
            defaultBorderHex = 0x00000000L,
            defaultAccentHex = 0xFFFFFFFFL,
            usesLocation = true,
            usesClock = true
        ),
        // --- Film & Retro ---
        CameraFrameSpec(
            id = CameraFrameStyleId.POLAROID_CLASSIC,
            name = "Polaroid White",
            shortTag = "INST",
            category = CameraFrameCategory.FILM,
            defaultBorderHex = 0xFFFAF8F4L,
            defaultAccentHex = 0xFF222222L,
            usesClock = true,
            usesLocation = true,
            defaultCaption = "Captured on Kimo"
        ),
        CameraFrameSpec(
            id = CameraFrameStyleId.POLAROID_BLACK,
            name = "Polaroid Noir",
            shortTag = "NOIR",
            category = CameraFrameCategory.FILM,
            defaultBorderHex = 0xFF111214L,
            defaultAccentHex = 0xFFE5E7EBL,
            usesClock = true,
            usesLocation = true,
            defaultCaption = "Midnight Frame"
        ),
        CameraFrameSpec(
            id = CameraFrameStyleId.KODAK_35MM_SPROCKET,
            name = "35mm Sprocket",
            shortTag = "35MM",
            category = CameraFrameCategory.FILM,
            defaultBorderHex = 0xFF0C0A09L,
            defaultAccentHex = 0xFFF59E0BL,
            usesClock = true,
            defaultCaption = "PORTRA 400"
        ),
        CameraFrameSpec(
            id = CameraFrameStyleId.FUJI_MEDIUM_120,
            name = "120 Medium Fmt",
            shortTag = "120",
            category = CameraFrameCategory.FILM,
            defaultBorderHex = 0xFF0D0F0EL,
            defaultAccentHex = 0xFF10B981L,
            usesClock = true,
            defaultCaption = "PRO 400H · 6×7"
        ),
        CameraFrameSpec(
            id = CameraFrameStyleId.SUPER_8_GATE,
            name = "Super 8 Gate",
            shortTag = "8MM",
            category = CameraFrameCategory.FILM,
            defaultBorderHex = 0xFF080706L,
            defaultAccentHex = 0xFFFB923CL,
            usesClock = true
        ),
        CameraFrameSpec(
            id = CameraFrameStyleId.DISPOSABLE_01,
            name = "Disposable '01",
            shortTag = "FLASH",
            category = CameraFrameCategory.FILM,
            defaultBorderHex = 0xFF151210L,
            defaultAccentHex = 0xFFFF4D4DL,
            usesClock = true
        ),
        CameraFrameSpec(
            id = CameraFrameStyleId.CONTACT_SHEET_PRO,
            name = "Contact Sheet",
            shortTag = "PROOF",
            category = CameraFrameCategory.FILM,
            defaultBorderHex = 0xFF090909L,
            defaultAccentHex = 0xFFEAB308L,
            usesClock = true,
            usesExif = true
        ),
        // --- Editorial & Magazine ---
        CameraFrameSpec(
            id = CameraFrameStyleId.VOGUE_COVER,
            name = "Editorial Cover",
            shortTag = "MAG",
            category = CameraFrameCategory.EDITORIAL,
            defaultBorderHex = 0x00000000L,
            defaultAccentHex = 0xFFFFFFFFL,
            usesClock = true,
            defaultCaption = "KIMO STUDIO"
        ),
        CameraFrameSpec(
            id = CameraFrameStyleId.LEICA_GALLERY_BAR,
            name = "Gallery EXIF",
            shortTag = "EXIF",
            category = CameraFrameCategory.EDITORIAL,
            defaultBorderHex = 0xFFFFFFFFL,
            defaultAccentHex = 0xFFD71921L,
            usesClock = true,
            usesLocation = true,
            usesExif = true,
            defaultCaption = "KIMO OPTICS"
        ),
        CameraFrameSpec(
            id = CameraFrameStyleId.MUSEUM_MATTE,
            name = "Museum Matte",
            shortTag = "ART",
            category = CameraFrameCategory.EDITORIAL,
            defaultBorderHex = 0xFFF4F1EAL,
            defaultAccentHex = 0xFF1F2937L,
            usesClock = true,
            usesLocation = true,
            defaultCaption = "EXHIBITION SERIES"
        ),
        CameraFrameSpec(
            id = CameraFrameStyleId.DAILY_DISPATCH,
            name = "Daily Dispatch",
            shortTag = "PRESS",
            category = CameraFrameCategory.EDITORIAL,
            defaultBorderHex = 0xFFEDE6D6L,
            defaultAccentHex = 0xFF18181BL,
            usesClock = true,
            usesLocation = true,
            defaultCaption = "THE DAILY FRAME"
        ),
        CameraFrameSpec(
            id = CameraFrameStyleId.VINYL_ALBUM_SLEEVE,
            name = "Vinyl Sleeve",
            shortTag = "LP",
            category = CameraFrameCategory.EDITORIAL,
            defaultBorderHex = 0xFF161618L,
            defaultAccentHex = 0xFFF43F5EL,
            usesClock = true,
            defaultCaption = "SIDE A · STEREO"
        ),
        // --- Cinema & Tech HUD ---
        CameraFrameSpec(
            id = CameraFrameStyleId.ANAMORPHIC_239,
            name = "Cinema 2.39:1",
            shortTag = "SCOPE",
            category = CameraFrameCategory.CINEMA,
            defaultBorderHex = 0xFF000000L,
            defaultAccentHex = 0xFFEAB308L,
            usesClock = true,
            usesExif = true
        ),
        CameraFrameSpec(
            id = CameraFrameStyleId.DIRECTOR_CLAPPER,
            name = "Scene Clapper",
            shortTag = "SLATE",
            category = CameraFrameCategory.CINEMA,
            defaultBorderHex = 0xFF0E0E10L,
            defaultAccentHex = 0xFFFFFFFFL,
            usesClock = true,
            defaultCaption = "SCENE 01 · TAKE 1"
        ),
        CameraFrameSpec(
            id = CameraFrameStyleId.ARRI_MONITOR_HUD,
            name = "Cinema Monitor",
            shortTag = "MON",
            category = CameraFrameCategory.CINEMA,
            defaultBorderHex = 0xFF050608L,
            defaultAccentHex = 0xFF22D3EEL,
            usesClock = true,
            usesExif = true
        ),
        CameraFrameSpec(
            id = CameraFrameStyleId.DOC_LOWER_THIRD,
            name = "Doc Broadcast",
            shortTag = "DOC",
            category = CameraFrameCategory.CINEMA,
            defaultBorderHex = 0x00000000L,
            defaultAccentHex = 0xFFD71921L,
            usesClock = true,
            usesLocation = true,
            defaultCaption = "LIVE FIELD REPORT"
        ),
        CameraFrameSpec(
            id = CameraFrameStyleId.NOTHING_DOT_MATRIX,
            name = "Nothing Matrix",
            shortTag = "DOT",
            category = CameraFrameCategory.CINEMA,
            defaultBorderHex = 0xFF0D0E10L,
            defaultAccentHex = 0xFFD71921L,
            usesClock = true,
            usesLocation = true,
            usesExif = true,
            defaultCaption = "NOTHING (KIMO)"
        ),
        CameraFrameSpec(
            id = CameraFrameStyleId.CYBER_TELEMETRY_HUD,
            name = "Telemetry HUD",
            shortTag = "HUD",
            category = CameraFrameCategory.CINEMA,
            defaultBorderHex = 0x00000000L,
            defaultAccentHex = 0xFF38BDF8L,
            usesClock = true,
            usesLocation = true,
            usesExif = true
        ),
        // --- Collage & Art ---
        CameraFrameSpec(
            id = CameraFrameStyleId.PHOTOBOOTH_STRIP,
            name = "Photo Booth",
            shortTag = "BOOTH",
            category = CameraFrameCategory.COLLAGE,
            defaultBorderHex = 0xFFFAFAFAL,
            defaultAccentHex = 0xFF111827L,
            usesClock = true,
            usesLocation = true,
            defaultCaption = "KIMO BOOTH"
        ),
        CameraFrameSpec(
            id = CameraFrameStyleId.COMIC_MANGA_GUTTER,
            name = "Graphic Novel",
            shortTag = "INK",
            category = CameraFrameCategory.COLLAGE,
            defaultBorderHex = 0xFFFFFFFFL,
            defaultAccentHex = 0xFF09090BL,
            usesClock = true,
            defaultCaption = "CHAPTER 01"
        ),
        CameraFrameSpec(
            id = CameraFrameStyleId.SCRAPBOOK_TAPE,
            name = "Washi Journal",
            shortTag = "TAPE",
            category = CameraFrameCategory.COLLAGE,
            defaultBorderHex = 0xFFF3E8D8L,
            defaultAccentHex = 0xFFD97706L,
            usesClock = true,
            usesLocation = true,
            defaultCaption = "Field Notes"
        )
    )

    fun byId(id: CameraFrameStyleId): CameraFrameSpec =
        frames.firstOrNull { it.id == id } ?: frames.first()

    fun filtered(category: CameraFrameCategory): List<CameraFrameSpec> {
        if (category == CameraFrameCategory.ALL) return frames
        return listOf(frames.first()) + frames.filter { it.category == category }
    }

    val customizableColorSwatches: List<Pair<String, Long?>> = listOf(
        "Auto" to null,
        "White" to 0xFFFAFAFAL,
        "Carbon" to 0xFF101114L,
        "Cream" to 0xFFF4ECDDL,
        "Red" to 0xFFD71921L,
        "Gold" to 0xFFEAB308L,
        "Sage" to 0xFF2D4739L,
        "Cobalt" to 0xFF1D4ED8L
    )
}

/**
 * Fully customizable active frame settings applied live in viewfinder AND baked on photo capture.
 */
@Serializable
data class CameraFrameCustomization(
    val frameId: CameraFrameStyleId = CameraFrameStyleId.NONE,
    val borderColorHex: Long? = null,
    val accentColorHex: Long? = null,
    val borderThicknessScale: Float = 1.0f,
    val cornerRadiusDp: Float = 14f,
    val showClockStamp: Boolean = true,
    val showDateStamp: Boolean = true,
    val showLocationStamp: Boolean = true,
    val showExifStamp: Boolean = true,
    val showCompassStamp: Boolean = true,
    val showAltitudeStamp: Boolean = true,
    val showWeatherStamp: Boolean = true,
    val use24HourClock: Boolean = true,
    val customCaption: String = "",
    val feedScale: Float = 1f,
    val feedRotationDeg: Float = 0f,
    val feedOffsetXNorm: Float = 0f,
    val feedOffsetYNorm: Float = 0f
) {
    val isActive: Boolean
        get() = frameId != CameraFrameStyleId.NONE

    val spec: CameraFrameSpec
        get() = CameraFrameCatalog.byId(frameId)

    val effectiveBorderHex: Long
        get() = borderColorHex ?: spec.defaultBorderHex

    val effectiveAccentHex: Long
        get() = accentColorHex ?: spec.defaultAccentHex

    val effectiveCaption: String
        get() = customCaption.ifBlank { spec.defaultCaption }
}

@Serializable
data class SavedFramePreset(
    val id: String,
    val name: String,
    val customization: CameraFrameCustomization,
    val multiPanel: MultiPanelState? = null,
    val isPinnedQuickRecipe: Boolean = false,
    val createdAtMs: Long = System.currentTimeMillis()
) {
    val isDualRecipe: Boolean
        get() = multiPanel != null
}


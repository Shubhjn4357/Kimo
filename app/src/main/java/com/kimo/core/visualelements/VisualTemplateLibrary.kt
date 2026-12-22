package com.kimo.core.visualelements

import java.util.UUID

/**
 * Catalog of 30 parameter-driven B-Roll, Props & Motion Graphics templates across categories A–G,
 * plus a Smart B-Roll Placement Engine that classifies user inputs (keywords, prices, locations,
 * stats, quotes, charts, product images) and positions elements safely without overlapping existing ones.
 */
object VisualTemplateLibrary {

    val builtInTemplates: List<VisualTemplate> = listOf(
        // ── A. Floating Cards & Information Panels (01–04) ───────────────────────────────
        VisualTemplate(
            id = "01_glass_info_card",
            number = 1,
            name = "Glass Info",
            category = VisualCategory.CARDS,
            type = VisualElementType.CARD,
            layer = ElementLayer.FOREGROUND,
            width = 0.68f,
            height = 0.16f,
            defaultY = 0.72f,
            cornerRadius = 22f,
            backgroundColor = 0x7A1E293BL,
            foregroundColor = 0xFFF8FAFCL,
            accentColor = 0xFF38BDF8L,
            borderWidth = 1.4f,
            blurStrength = 0.72f,
            shadowStrength = 0.55f,
            animationIn = VisualAnimationPreset.FADE_UP.id,
            sampleText = "Key Takeaway",
            sampleSubtext = "Clean frosted glass info overlay",
            sampleMeta = "INFO",
            badge = "GLASS",
            keywords = listOf("info", "card", "glass", "fact", "note")
        ),
        VisualTemplate(
            id = "02_floating_ui_card",
            number = 2,
            name = "Floating UI",
            category = VisualCategory.CARDS,
            type = VisualElementType.CARD,
            layer = ElementLayer.FOREGROUND,
            width = 0.66f,
            height = 0.15f,
            defaultY = 0.24f,
            cornerRadius = 18f,
            backgroundColor = 0xF2FFFFFFL,
            foregroundColor = 0xFF0F172AL,
            accentColor = 0xFF6366F1L,
            borderWidth = 0.6f,
            blurStrength = 0.12f,
            shadowStrength = 0.70f,
            animationIn = VisualAnimationPreset.POP_SCALE.id,
            sampleText = "New Update Live",
            sampleSubtext = "Tap to explore what changed",
            sampleMeta = "NOW",
            badge = "UI",
            keywords = listOf("ui", "notification", "alert", "app", "update")
        ),
        VisualTemplate(
            id = "03_editorial_panel",
            number = 3,
            name = "Editorial Panel",
            category = VisualCategory.CARDS,
            type = VisualElementType.CARD,
            layer = ElementLayer.FOREGROUND,
            width = 0.76f,
            height = 0.20f,
            defaultY = 0.70f,
            cornerRadius = 10f,
            backgroundColor = 0xEC0B0F17L,
            foregroundColor = 0xFFFFFFFFL,
            accentColor = 0xFFF59E0BL,
            borderWidth = 1.0f,
            shadowStrength = 0.60f,
            animationIn = VisualAnimationPreset.SLIDE_LEFT.id,
            sampleText = "“Design is how it works.”",
            sampleSubtext = "Editorial quote & chapter summary",
            sampleMeta = "CHAPTER 01",
            badge = "EDIT",
            keywords = listOf("quote", "editorial", "story", "chapter", "headline")
        ),
        VisualTemplate(
            id = "04_holographic_panel",
            number = 4,
            name = "Holo Panel",
            category = VisualCategory.CARDS,
            type = VisualElementType.CARD,
            layer = ElementLayer.UI_OVERLAY,
            width = 0.70f,
            height = 0.17f,
            defaultY = 0.26f,
            cornerRadius = 16f,
            backgroundColor = 0x800D1025L,
            foregroundColor = 0xFFE0F2FEL,
            accentColor = 0xFF00F5D4L,
            borderWidth = 2.0f,
            blurStrength = 0.55f,
            shadowStrength = 0.65f,
            animationIn = VisualAnimationPreset.ZOOM_IN.id,
            sampleText = "SYSTEM ONLINE",
            sampleSubtext = "Futuristic holographic telemetry",
            sampleMeta = "HUD",
            badge = "HOLO",
            keywords = listOf("hud", "holo", "cyber", "tech", "sci-fi")
        ),

        // ── B. Labels, Tags & Badges (05–10) ─────────────────────────────────────────────
        VisualTemplate(
            id = "05_pill_label",
            number = 5,
            name = "Pill Label",
            category = VisualCategory.LABELS,
            type = VisualElementType.LABEL,
            layer = ElementLayer.UI_OVERLAY,
            width = 0.42f,
            height = 0.068f,
            defaultY = 0.18f,
            cornerRadius = 99f,
            backgroundColor = 0xFF0F172AL,
            foregroundColor = 0xFFFFFFFFL,
            accentColor = 0xFF38BDF8L,
            borderWidth = 1.0f,
            animationIn = VisualAnimationPreset.POP_SCALE.id,
            sampleText = "NEW DROP",
            badge = "PILL",
            keywords = listOf("pill", "tag", "label", "short", "keyword")
        ),
        VisualTemplate(
            id = "06_price_tag",
            number = 6,
            name = "Price Tag",
            category = VisualCategory.LABELS,
            type = VisualElementType.BADGE,
            layer = ElementLayer.UI_OVERLAY,
            width = 0.44f,
            height = 0.095f,
            defaultX = 0.72f,
            defaultY = 0.24f,
            cornerRadius = 14f,
            backgroundColor = 0xFF10B981L,
            foregroundColor = 0xFFFFFFFFL,
            accentColor = 0xFFFEF08AL,
            borderWidth = 1.2f,
            animationIn = VisualAnimationPreset.POP_SCALE.id,
            sampleText = "$49",
            sampleSubtext = "30% OFF",
            sampleMeta = "$69",
            badge = "SALE",
            keywords = listOf("price", "sale", "discount", "cost", "$", "deal")
        ),
        VisualTemplate(
            id = "07_breaking_news",
            number = 7,
            name = "Breaking Strip",
            category = VisualCategory.LABELS,
            type = VisualElementType.LABEL,
            layer = ElementLayer.UI_OVERLAY,
            width = 0.88f,
            height = 0.095f,
            defaultY = 0.82f,
            cornerRadius = 8f,
            backgroundColor = 0xFFDC2626L,
            foregroundColor = 0xFFFFFFFFL,
            accentColor = 0xFFFEF08AL,
            borderWidth = 0f,
            animationIn = VisualAnimationPreset.SLIDE_LEFT.id,
            sampleText = "MAJOR LAUNCH ANNOUNCED",
            sampleSubtext = "Live coverage & specs",
            sampleMeta = "BREAKING",
            badge = "LIVE",
            keywords = listOf("news", "breaking", "live", "alert", "lower third")
        ),
        VisualTemplate(
            id = "08_location_tag",
            number = 8,
            name = "Location Tag",
            category = VisualCategory.LABELS,
            type = VisualElementType.BADGE,
            layer = ElementLayer.UI_OVERLAY,
            width = 0.56f,
            height = 0.092f,
            defaultX = 0.36f,
            defaultY = 0.16f,
            cornerRadius = 16f,
            backgroundColor = 0xD90F172AL,
            foregroundColor = 0xFFFFFFFFL,
            accentColor = 0xFFFB7185L,
            borderWidth = 1.0f,
            animationIn = VisualAnimationPreset.SLIDE_RIGHT.id,
            sampleText = "Tokyo, Japan",
            sampleSubtext = "35.6762° N, 139.6503° E",
            badge = "PIN",
            keywords = listOf("location", "place", "city", "map", "travel", "pin")
        ),
        VisualTemplate(
            id = "09_category_badge",
            number = 9,
            name = "Category Badge",
            category = VisualCategory.LABELS,
            type = VisualElementType.BADGE,
            layer = ElementLayer.UI_OVERLAY,
            width = 0.40f,
            height = 0.068f,
            defaultX = 0.28f,
            defaultY = 0.12f,
            cornerRadius = 10f,
            backgroundColor = 0xFF7C3AEDL,
            foregroundColor = 0xFFFFFFFFL,
            accentColor = 0xFFFDE047L,
            borderWidth = 0f,
            animationIn = VisualAnimationPreset.FADE_DOWN.id,
            sampleText = "TUTORIAL",
            sampleMeta = "01",
            badge = "TAG",
            keywords = listOf("category", "status", "badge", "step", "topic")
        ),
        VisualTemplate(
            id = "10_mention_tag",
            number = 10,
            name = "Mention Tag",
            category = VisualCategory.LABELS,
            type = VisualElementType.BADGE,
            layer = ElementLayer.UI_OVERLAY,
            width = 0.54f,
            height = 0.092f,
            defaultX = 0.36f,
            defaultY = 0.78f,
            cornerRadius = 99f,
            backgroundColor = 0xE6111827L,
            foregroundColor = 0xFFFFFFFFL,
            accentColor = 0xFFEC4899L,
            borderWidth = 1.2f,
            animationIn = VisualAnimationPreset.SLIDE_LEFT.id,
            sampleText = "@creator",
            sampleSubtext = "Follow for more tips",
            badge = "@ID",
            keywords = listOf("@", "mention", "handle", "user", "profile", "credit")
        ),

        // ── C. Callouts & Pointers (11–14) ───────────────────────────────────────────────
        VisualTemplate(
            id = "11_speech_bubble",
            number = 11,
            name = "Speech Bubble",
            category = VisualCategory.CALLOUTS,
            type = VisualElementType.CALLOUT,
            layer = ElementLayer.FOREGROUND,
            width = 0.52f,
            height = 0.12f,
            defaultX = 0.60f,
            defaultY = 0.30f,
            cornerRadius = 22f,
            backgroundColor = 0xFFFFFFFFL,
            foregroundColor = 0xFF0F172AL,
            accentColor = 0xFF38BDF8L,
            shadowStrength = 0.50f,
            animationIn = VisualAnimationPreset.POP_SCALE.id,
            sampleText = "Watch this part!",
            badge = "CHAT",
            keywords = listOf("bubble", "speech", "say", "dialogue", "callout")
        ),
        VisualTemplate(
            id = "12_arrow_callout",
            number = 12,
            name = "Arrow Callout",
            category = VisualCategory.CALLOUTS,
            type = VisualElementType.ARROW,
            layer = ElementLayer.FOREGROUND,
            width = 0.42f,
            height = 0.14f,
            defaultX = 0.64f,
            defaultY = 0.42f,
            cornerRadius = 10f,
            backgroundColor = 0x00000000L,
            foregroundColor = 0xFFFFFFFFL,
            accentColor = 0xFFFDE047L,
            borderWidth = 3.5f,
            pointerAngleDeg = 220f,
            animationIn = VisualAnimationPreset.SLIDE_RIGHT.id,
            sampleText = "LOOK HERE",
            badge = "ARROW",
            keywords = listOf("arrow", "point", "look", "pointer", "direct")
        ),
        VisualTemplate(
            id = "13_focus_ring",
            number = 13,
            name = "Focus Ring",
            category = VisualCategory.CALLOUTS,
            type = VisualElementType.CALLOUT,
            layer = ElementLayer.FOREGROUND,
            width = 0.34f,
            height = 0.22f,
            defaultX = 0.5f,
            defaultY = 0.46f,
            cornerRadius = 999f,
            backgroundColor = 0x00000000L,
            foregroundColor = 0xFFFFFFFFL,
            accentColor = 0xFFEF4444L,
            borderWidth = 4.5f,
            animationIn = VisualAnimationPreset.ZOOM_IN.id,
            sampleText = "FOCUS",
            badge = "RING",
            keywords = listOf("ring", "circle", "focus", "zoom", "highlight")
        ),
        VisualTemplate(
            id = "14_highlight_box",
            number = 14,
            name = "Highlight Box",
            category = VisualCategory.CALLOUTS,
            type = VisualElementType.CALLOUT,
            layer = ElementLayer.FOREGROUND,
            width = 0.46f,
            height = 0.18f,
            defaultX = 0.5f,
            defaultY = 0.5f,
            cornerRadius = 14f,
            backgroundColor = 0x2238BDF8L,
            foregroundColor = 0xFFFFFFFFL,
            accentColor = 0xFF38BDF8L,
            borderWidth = 3.0f,
            animationIn = VisualAnimationPreset.POP_SCALE.id,
            sampleText = "DETAIL",
            badge = "BOX",
            keywords = listOf("box", "frame", "bracket", "detail", "region")
        ),

        // ── D. Product & Object Showcases (15–18) ────────────────────────────────────────
        VisualTemplate(
            id = "15_floating_product",
            number = 15,
            name = "Float Product",
            category = VisualCategory.PRODUCTS,
            type = VisualElementType.PRODUCT,
            layer = ElementLayer.BROLL,
            width = 0.52f,
            height = 0.30f,
            defaultY = 0.44f,
            cornerRadius = 24f,
            backgroundColor = 0xAA0F172AL,
            foregroundColor = 0xFFFFFFFFL,
            accentColor = 0xFF38BDF8L,
            shadowStrength = 0.80f,
            animationIn = VisualAnimationPreset.FLOAT_BOB.id,
            sampleText = "Featured Product",
            sampleSubtext = "Tap Edit to add photo",
            badge = "PROD",
            keywords = listOf("product", "item", "showcase", "merch", "unbox")
        ),
        VisualTemplate(
            id = "16_product_pedestal",
            number = 16,
            name = "Pedestal",
            category = VisualCategory.PRODUCTS,
            type = VisualElementType.PRODUCT,
            layer = ElementLayer.BROLL,
            width = 0.58f,
            height = 0.32f,
            defaultY = 0.48f,
            cornerRadius = 20f,
            backgroundColor = 0xFF1E293BL,
            foregroundColor = 0xFFFFFFFFL,
            accentColor = 0xFFA78BFAL,
            shadowStrength = 0.72f,
            animationIn = VisualAnimationPreset.FADE_UP.id,
            sampleText = "Studio Edition",
            sampleSubtext = "3D Podium Showcase",
            badge = "STAGE",
            keywords = listOf("pedestal", "podium", "stage", "3d", "display")
        ),
        VisualTemplate(
            id = "17_device_mockup",
            number = 17,
            name = "Phone Mockup",
            category = VisualCategory.PRODUCTS,
            type = VisualElementType.MOCKUP,
            layer = ElementLayer.BROLL,
            width = 0.44f,
            height = 0.42f,
            defaultY = 0.46f,
            cornerRadius = 28f,
            backgroundColor = 0xFF0A0D14L,
            foregroundColor = 0xFFFFFFFFL,
            accentColor = 0xFF22D3EEL,
            borderWidth = 3.0f,
            shadowStrength = 0.75f,
            animationIn = VisualAnimationPreset.ZOOM_IN.id,
            sampleText = "App Preview",
            sampleSubtext = "Insert screenshot",
            badge = "PHONE",
            keywords = listOf("phone", "device", "mockup", "screen", "app")
        ),
        VisualTemplate(
            id = "18_floating_photo_frame",
            number = 18,
            name = "Photo Frame",
            category = VisualCategory.PRODUCTS,
            type = VisualElementType.IMAGE,
            layer = ElementLayer.BROLL,
            width = 0.56f,
            height = 0.32f,
            defaultY = 0.44f,
            cornerRadius = 14f,
            backgroundColor = 0xFFF8FAFCL,
            foregroundColor = 0xFF0F172AL,
            accentColor = 0xFF64748BL,
            shadowStrength = 0.68f,
            animationIn = VisualAnimationPreset.FADE_UP.id,
            sampleText = "B-Roll Snapshot",
            sampleSubtext = "Polaroid frame",
            badge = "FRAME",
            keywords = listOf("photo", "polaroid", "broll", "picture", "snapshot")
        ),

        // ── E. Data Visualization & Infographics (19–22) ─────────────────────────────────
        VisualTemplate(
            id = "19_stats_counter",
            number = 19,
            name = "Stats Counter",
            category = VisualCategory.CHARTS,
            type = VisualElementType.COUNTER,
            layer = ElementLayer.FOREGROUND,
            width = 0.52f,
            height = 0.16f,
            defaultY = 0.28f,
            cornerRadius = 18f,
            backgroundColor = 0xD90B1120L,
            foregroundColor = 0xFFFFFFFFL,
            accentColor = 0xFF34D399L,
            borderWidth = 1.4f,
            animationIn = VisualAnimationPreset.POP_SCALE.id,
            sampleText = "Growth YoY",
            counterTarget = 248f,
            counterPrefix = "+",
            counterSuffix = "%",
            badge = "STAT",
            keywords = listOf("stat", "number", "count", "percent", "%", "metric", "growth")
        ),
        VisualTemplate(
            id = "20_progress_ring",
            number = 20,
            name = "Progress Ring",
            category = VisualCategory.CHARTS,
            type = VisualElementType.CHART,
            layer = ElementLayer.FOREGROUND,
            width = 0.38f,
            height = 0.22f,
            defaultX = 0.72f,
            defaultY = 0.32f,
            cornerRadius = 22f,
            backgroundColor = 0xCC0F172AL,
            foregroundColor = 0xFFFFFFFFL,
            accentColor = 0xFF38BDF8L,
            animationIn = VisualAnimationPreset.ZOOM_IN.id,
            sampleText = "Complete",
            counterTarget = 84f,
            counterSuffix = "%",
            badge = "RING",
            keywords = listOf("progress", "ring", "score", "rating", "gauge")
        ),
        VisualTemplate(
            id = "21_bar_chart",
            number = 21,
            name = "Bar Chart",
            category = VisualCategory.CHARTS,
            type = VisualElementType.CHART,
            layer = ElementLayer.FOREGROUND,
            width = 0.68f,
            height = 0.24f,
            defaultY = 0.64f,
            cornerRadius = 18f,
            backgroundColor = 0xE00F172AL,
            foregroundColor = 0xFFFFFFFFL,
            accentColor = 0xFF38BDF8L,
            borderWidth = 1.2f,
            animationIn = VisualAnimationPreset.FADE_UP.id,
            sampleText = "Monthly Performance",
            chartBars = listOf(
                VisualChartBar("Q1", 0.35f),
                VisualChartBar("Q2", 0.58f),
                VisualChartBar("Q3", 0.76f),
                VisualChartBar("Q4", 0.96f)
            ),
            badge = "CHART",
            keywords = listOf("chart", "bar", "graph", "data", "analytics", "trend")
        ),
        VisualTemplate(
            id = "22_comparison_panel",
            number = 22,
            name = "Compare Card",
            category = VisualCategory.CHARTS,
            type = VisualElementType.CARD,
            layer = ElementLayer.FOREGROUND,
            width = 0.78f,
            height = 0.20f,
            defaultY = 0.52f,
            cornerRadius = 18f,
            backgroundColor = 0xE6111827L,
            foregroundColor = 0xFFFFFFFFL,
            accentColor = 0xFF34D399L,
            borderWidth = 1.2f,
            animationIn = VisualAnimationPreset.FADE_UP.id,
            sampleText = "Before vs After",
            sampleSubtext = "3x faster workflow",
            sampleMeta = "A / B",
            badge = "VS",
            keywords = listOf("compare", "vs", "before", "after", "pros", "cons")
        ),

        // ── F. Social Media & Creator Props (23–25) ──────────────────────────────────────
        VisualTemplate(
            id = "23_subscribe_cta",
            number = 23,
            name = "Subscribe CTA",
            category = VisualCategory.SOCIAL,
            type = VisualElementType.STICKER,
            layer = ElementLayer.UI_OVERLAY,
            width = 0.62f,
            height = 0.095f,
            defaultY = 0.80f,
            cornerRadius = 99f,
            backgroundColor = 0xFFFFFFFFL,
            foregroundColor = 0xFF0F172AL,
            accentColor = 0xFFEF4444L,
            shadowStrength = 0.65f,
            animationIn = VisualAnimationPreset.FADE_UP.id,
            sampleText = "SUBSCRIBE",
            sampleSubtext = "Hit the bell",
            badge = "CTA",
            keywords = listOf("subscribe", "follow", "like", "bell", "cta", "youtube")
        ),
        VisualTemplate(
            id = "24_comment_card",
            number = 24,
            name = "Comment Card",
            category = VisualCategory.SOCIAL,
            type = VisualElementType.CARD,
            layer = ElementLayer.FOREGROUND,
            width = 0.74f,
            height = 0.15f,
            defaultY = 0.26f,
            cornerRadius = 18f,
            backgroundColor = 0xF5FFFFFFL,
            foregroundColor = 0xFF0F172AL,
            accentColor = 0xFF3B82F6L,
            shadowStrength = 0.62f,
            animationIn = VisualAnimationPreset.POP_SCALE.id,
            sampleText = "@alex · 2m ago",
            sampleSubtext = "How did you shoot that shot?!",
            badge = "REPLY",
            keywords = listOf("comment", "reply", "question", "q&a", "feedback")
        ),
        VisualTemplate(
            id = "25_reaction_props",
            number = 25,
            name = "Reactions",
            category = VisualCategory.SOCIAL,
            type = VisualElementType.STICKER,
            layer = ElementLayer.UI_OVERLAY,
            width = 0.44f,
            height = 0.12f,
            defaultX = 0.76f,
            defaultY = 0.68f,
            cornerRadius = 99f,
            backgroundColor = 0xAA0F172AL,
            foregroundColor = 0xFFFFFFFFL,
            accentColor = 0xFFFB7185L,
            animationIn = VisualAnimationPreset.FLOAT_BOB.id,
            sampleText = "🔥 ❤️ 👏",
            badge = "REACT",
            keywords = listOf("emoji", "reaction", "fire", "heart", "clap")
        ),

        // ── G. Cinematic Decorative Elements (26–30) ─────────────────────────────────────
        VisualTemplate(
            id = "26_dust_particles",
            number = 26,
            name = "Dust Particles",
            category = VisualCategory.CINEMATIC,
            type = VisualElementType.PARTICLE,
            layer = ElementLayer.FOREGROUND,
            width = 1.0f,
            height = 1.0f,
            defaultX = 0.5f,
            defaultY = 0.5f,
            cornerRadius = 0f,
            backgroundColor = 0x00000000L,
            foregroundColor = 0xFFFFFFFFL,
            accentColor = 0xFFFDE68AL,
            durationMs = 4_500L,
            animationIn = VisualAnimationPreset.NONE.id,
            animationOut = VisualOutAnimationPreset.FADE_OUT.id,
            sampleText = "Atmosphere Dust",
            density = 0.62f,
            badge = "DUST",
            keywords = listOf("dust", "particle", "bokeh", "spark", "snow")
        ),
        VisualTemplate(
            id = "27_light_leaks",
            number = 27,
            name = "Light Leaks",
            category = VisualCategory.CINEMATIC,
            type = VisualElementType.PARTICLE,
            layer = ElementLayer.FOREGROUND,
            width = 1.0f,
            height = 1.0f,
            defaultX = 0.5f,
            defaultY = 0.5f,
            cornerRadius = 0f,
            backgroundColor = 0x00000000L,
            foregroundColor = 0xFFFF8A65L,
            accentColor = 0xFFFDE047L,
            durationMs = 3_500L,
            animationIn = VisualAnimationPreset.NONE.id,
            animationOut = VisualOutAnimationPreset.FADE_OUT.id,
            sampleText = "Warm Light Leak",
            density = 0.55f,
            badge = "LEAK",
            keywords = listOf("leak", "flare", "glow", "film burn", "sun")
        ),
        VisualTemplate(
            id = "28_gradient_shapes",
            number = 28,
            name = "Gradient Blob",
            category = VisualCategory.CINEMATIC,
            type = VisualElementType.SHAPE,
            layer = ElementLayer.BACKGROUND,
            width = 0.62f,
            height = 0.36f,
            defaultX = 0.72f,
            defaultY = 0.24f,
            cornerRadius = 999f,
            backgroundColor = 0xAA6366F1L,
            foregroundColor = 0xFFFFFFFFL,
            accentColor = 0xFFEC4899L,
            blurStrength = 0.65f,
            animationIn = VisualAnimationPreset.FLOAT_BOB.id,
            sampleText = "Ambient Blob",
            badge = "BLOB",
            keywords = listOf("blob", "shape", "gradient", "orb", "abstract")
        ),
        VisualTemplate(
            id = "29_floating_objects",
            number = 29,
            name = "Float Prism",
            category = VisualCategory.CINEMATIC,
            type = VisualElementType.SHAPE,
            layer = ElementLayer.FOREGROUND,
            width = 0.28f,
            height = 0.16f,
            defaultX = 0.20f,
            defaultY = 0.30f,
            cornerRadius = 18f,
            backgroundColor = 0x8838BDF8L,
            foregroundColor = 0xFFFFFFFFL,
            accentColor = 0xFFC084FCL,
            shadowStrength = 0.55f,
            animationIn = VisualAnimationPreset.FLOAT_BOB.id,
            sampleText = "Floating Geometric",
            badge = "3D FX",
            keywords = listOf("geometric", "cube", "prism", "object", "float")
        ),
        VisualTemplate(
            id = "30_cinematic_frame",
            number = 30,
            name = "Cinema Frame",
            category = VisualCategory.CINEMATIC,
            type = VisualElementType.FRAME,
            layer = ElementLayer.UI_OVERLAY,
            width = 1.0f,
            height = 1.0f,
            defaultX = 0.5f,
            defaultY = 0.5f,
            cornerRadius = 0f,
            backgroundColor = 0xE6000000L,
            foregroundColor = 0xFFFFFFFFL,
            accentColor = 0xFFF59E0BL,
            borderWidth = 2.0f,
            durationMs = 5_000L,
            animationIn = VisualAnimationPreset.NONE.id,
            animationOut = VisualOutAnimationPreset.FADE_OUT.id,
            sampleText = "24FPS · REC",
            badge = "FILM",
            keywords = listOf("frame", "letterbox", "cinema", "viewfinder", "rec")
        )
    )

    fun findById(id: String, customTemplates: List<VisualTemplate> = emptyList()): VisualTemplate? =
        customTemplates.firstOrNull { it.id == id } ?: builtInTemplates.firstOrNull { it.id == id }

    /**
     * Instantiates a configurable, first-class [VisualElement] timeline object from any template.
     */
    fun instantiateTemplate(
        template: VisualTemplate,
        startTimeMs: Long = 0L,
        textOverride: String? = null,
        assetUri: String? = null,
        existingElements: List<VisualElement> = emptyList(),
        useSmartPlacement: Boolean = true
    ): VisualElement {
        val nextZ = (existingElements.maxOfOrNull { it.zIndex } ?: 0) + 1
        val (targetX, targetY) = if (useSmartPlacement && template.width < 0.9f && template.height < 0.9f) {
            findSafePosition(template.defaultX, template.defaultY, template.layer, existingElements)
        } else {
            template.defaultX to template.defaultY
        }

        return VisualElement(
            id = "ve_${UUID.randomUUID().toString().take(8)}",
            templateId = template.id,
            type = template.type,
            layer = template.layer,
            x = targetX.coerceIn(0.08f, 0.92f),
            y = targetY.coerceIn(0.08f, 0.92f),
            width = template.width,
            height = template.height,
            cornerRadius = template.cornerRadius,
            backgroundColor = template.backgroundColor,
            foregroundColor = template.foregroundColor,
            accentColor = template.accentColor,
            borderWidth = template.borderWidth,
            blurStrength = template.blurStrength,
            shadowStrength = template.shadowStrength,
            startTimeMs = startTimeMs.coerceAtLeast(0L),
            durationMs = template.durationMs.coerceAtLeast(500L),
            animationIn = template.animationIn,
            animationOut = template.animationOut,
            text = textOverride?.trim()?.takeIf { it.isNotEmpty() } ?: template.sampleText,
            subtext = template.sampleSubtext,
            metaText = template.sampleMeta,
            counterTarget = template.counterTarget,
            counterPrefix = template.counterPrefix,
            counterSuffix = template.counterSuffix,
            pointerAngleDeg = template.pointerAngleDeg,
            chartBars = template.chartBars,
            assetUri = assetUri,
            zIndex = nextZ,
            density = template.density
        )
    }

    /**
     * Smart B-Roll Placement Engine:
     * Inspects natural user text input (e.g. "+42% growth", "Tokyo, Japan", "$49", "@alex",
     * a quotation, or a chart keyword) and automatically selects and positions the right template.
     */
    fun smartCreateFromInput(
        rawInput: String,
        startTimeMs: Long,
        existingElements: List<VisualElement>,
        assetUri: String? = null
    ): VisualElement {
        val text = rawInput.trim()
        val lower = text.lowercase()

        val selectedTemplateId = when {
            assetUri != null -> "15_floating_product"
            Regex("""^[\$€£₹]\s*\d""").containsMatchIn(text) || lower.contains("off") || lower.contains("sale") -> "06_price_tag"
            Regex("""^[+\-]?\d+(\.\d+)?\s*%""").containsMatchIn(text) || Regex("""\d+\s*(x|k|m|b|\+)""").containsMatchIn(lower) -> "19_stats_counter"
            text.startsWith("@") -> "10_mention_tag"
            text.contains(",") && !text.startsWith("\"") && text.length <= 36 -> "08_location_tag"
            text.startsWith("\"") || text.startsWith("“") -> "03_editorial_panel"
            lower.contains("chart") || lower.contains("graph") || lower.contains("data") -> "21_bar_chart"
            lower.contains("vs") || lower.contains("compare") || lower.contains("before") -> "22_comparison_panel"
            lower.contains("subscribe") || lower.contains("follow") -> "23_subscribe_cta"
            lower.contains("breaking") || lower.contains("news") || lower.contains("live") -> "07_breaking_news"
            lower.contains("look") || lower.contains("here") || lower.contains("arrow") -> "12_arrow_callout"
            text.split(Regex("\\s+")).size <= 2 && text.isNotEmpty() -> "05_pill_label"
            else -> "01_glass_info_card"
        }

        val template = findById(selectedTemplateId) ?: builtInTemplates.first()
        val parsedNumber = Regex("""\d+(\.\d+)?""").find(text)?.value?.toFloatOrNull()
        val element = instantiateTemplate(
            template = template,
            startTimeMs = startTimeMs,
            textOverride = text.takeIf { it.isNotEmpty() },
            assetUri = assetUri,
            existingElements = existingElements,
            useSmartPlacement = true
        )

        return if (template.type == VisualElementType.COUNTER && parsedNumber != null) {
            element.copy(
                counterTarget = parsedNumber,
                counterPrefix = if (text.startsWith("+")) "+" else if (text.startsWith("$")) "$" else "",
                counterSuffix = when {
                    text.contains("%") -> "%"
                    lower.contains("k") -> "K"
                    lower.contains("m") -> "M"
                    lower.contains("x") -> "x"
                    else -> ""
                },
                text = text.replace(Regex("""^[+\-\$€£₹]*\d+(\.\d+)?[%kKmMxX+]*\s*"""), "").ifBlank { "Metric" }
            )
        } else {
            element
        }
    }

    /**
     * Nudges candidate positions vertically when another foreground element already sits nearby
     * at the same timestamp so inserted props stay legible and respect safe margins.
     */
    private fun findSafePosition(
        defaultX: Float,
        defaultY: Float,
        layer: ElementLayer,
        existing: List<VisualElement>
    ): Pair<Float, Float> {
        if (layer == ElementLayer.BACKGROUND) return defaultX to defaultY
        val candidates = listOf(
            defaultX to defaultY,
            defaultX to (defaultY - 0.16f).coerceIn(0.14f, 0.84f),
            defaultX to (defaultY + 0.16f).coerceIn(0.14f, 0.84f),
            0.5f to 0.22f,
            0.5f to 0.74f
        )
        return candidates.firstOrNull { (cx, cy) ->
            existing.none { el ->
                kotlin.math.abs(el.x - cx) < 0.22f && kotlin.math.abs(el.y - cy) < 0.11f
            }
        } ?: (defaultX to defaultY)
    }

    fun createCustomTemplate(
        id: String,
        name: String,
        element: VisualElement,
        number: Int = 99
    ): VisualTemplate = VisualTemplate(
        id = id,
        number = number,
        name = name.trim().ifBlank { "Custom Prop" }.take(22),
        category = VisualCategory.CUSTOM,
        type = element.type,
        layer = element.layer,
        width = element.width,
        height = element.height,
        defaultX = element.x,
        defaultY = element.y,
        cornerRadius = element.cornerRadius,
        backgroundColor = element.backgroundColor,
        foregroundColor = element.foregroundColor,
        accentColor = element.accentColor,
        borderWidth = element.borderWidth,
        blurStrength = element.blurStrength,
        shadowStrength = element.shadowStrength,
        durationMs = element.durationMs,
        animationIn = element.animationIn,
        animationOut = element.animationOut,
        sampleText = element.text.ifBlank { name }.take(28),
        sampleSubtext = element.subtext.take(40),
        sampleMeta = element.metaText.take(16),
        counterTarget = element.counterTarget,
        counterPrefix = element.counterPrefix,
        counterSuffix = element.counterSuffix,
        pointerAngleDeg = element.pointerAngleDeg,
        chartBars = element.chartBars,
        badge = "MINE",
        isCustom = true,
        density = element.density
    )

    fun filterTemplates(
        allTemplates: List<VisualTemplate>,
        filter: VisualFilter,
        favoriteIds: Set<String>,
        recentIds: List<String>,
        query: String = ""
    ): List<VisualTemplate> {
        val base = when (filter) {
            VisualFilter.ALL -> allTemplates
            VisualFilter.FAVORITES -> allTemplates.filter { it.id in favoriteIds }
            VisualFilter.RECENT -> recentIds.mapNotNull { id -> allTemplates.firstOrNull { it.id == id } }
            VisualFilter.CARDS -> allTemplates.filter { it.category == VisualCategory.CARDS }
            VisualFilter.LABELS -> allTemplates.filter { it.category == VisualCategory.LABELS }
            VisualFilter.CALLOUTS -> allTemplates.filter { it.category == VisualCategory.CALLOUTS }
            VisualFilter.PRODUCTS -> allTemplates.filter { it.category == VisualCategory.PRODUCTS }
            VisualFilter.CHARTS -> allTemplates.filter { it.category == VisualCategory.CHARTS }
            VisualFilter.SOCIAL -> allTemplates.filter { it.category == VisualCategory.SOCIAL }
            VisualFilter.CINEMATIC -> allTemplates.filter { it.category == VisualCategory.CINEMATIC }
            VisualFilter.CUSTOM -> allTemplates.filter { it.category == VisualCategory.CUSTOM || it.isCustom }
        }
        val cleanQuery = query.trim().lowercase()
        if (cleanQuery.isEmpty()) return base
        return base.filter { t ->
            t.name.lowercase().contains(cleanQuery) ||
                t.badge.lowercase().contains(cleanQuery) ||
                t.category.label.lowercase().contains(cleanQuery) ||
                t.keywords.any { it.contains(cleanQuery) }
        }
    }
}

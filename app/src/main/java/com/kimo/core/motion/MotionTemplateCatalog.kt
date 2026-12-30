package com.kimo.core.motion

import com.kimo.core.model.AspectRatioPreset
import com.kimo.core.model.MotionTemplatePreset

/**
 * Curated library of ready-to-use parameterized motion & creator templates across
 * 18 categories (260+ distinct recipes), inspired by Instagram Edits, CapCut Pro,
 * and modern 2027 editorial motion design.
 *
 * Every template maps to a real built-in [com.kimo.core.color.ColorGradingEngine] preset,
 * a real [MotionPresetId] keyframe recipe, a real [com.kimo.core.subtitles.SubtitleTemplatePreset]
 * caption style, and a real [TimelineTransitionLibrary] cut transition.
 */
object MotionTemplateCatalog {

    private data class CategoryBlueprint(
        val category: String,
        val defaultAspect: AspectRatioPreset,
        val defaultDurationSec: Int,
        val colorIds: List<String>,
        val motionIds: List<String>,
        val subtitleIds: List<String>,
        val transitions: List<String>,
        val palettes: List<Pair<Long, Long>>,
        val tagsPool: List<String>,
        val items: List<Triple<String, String, String>> // (Name, Headline, Description)
    )

    private val legacyFeaturedTemplates: List<MotionTemplatePreset> = listOf(
        MotionTemplatePreset(
            id = "preset_brand_reveal",
            name = "Kimo Brand Reveal",
            category = "Brand",
            description = "Spring-eased logo push-in with clean lower-third title card and subtle bloom.",
            defaultAspect = AspectRatioPreset.PORTRAIT_9_16,
            defaultDurationSec = 8,
            tags = listOf("Spring", "Brand Kit", "Lower Third"),
            colorPresetId = "product_crisp_commercial",
            motionPresetId = "SPRING_POP",
            subtitleTemplateId = "brand_kit",
            transitionType = "zoom_in",
            accentHex = 0xFF38BDF8L,
            secondaryHex = 0xFF0A0B0EL,
            headlineSample = "KIMO STUDIO",
            captionSample = "Brand Identity Motion"
        ),
        MotionTemplatePreset(
            id = "preset_ken_burns_story",
            name = "Cinematic Ken Burns",
            category = "Cinematic",
            description = "Slow zoom-in and diagonal pan with warm film grain and soft vignette.",
            defaultAspect = AspectRatioPreset.LANDSCAPE_16_9,
            defaultDurationSec = 10,
            tags = listOf("Image-to-Motion", "Film Grain", "24fps"),
            colorPresetId = "cinematic_teal_amber",
            motionPresetId = "KEN_BURNS",
            subtitleTemplateId = "cinema_sub",
            transitionType = "cross_dissolve",
            accentHex = 0xFFE2955AL,
            secondaryHex = 0xFF0E4D64L,
            headlineSample = "STORY CHAPTER 01",
            captionSample = "24fps Anamorphic Drift"
        ),
        MotionTemplatePreset(
            id = "preset_product_hero",
            name = "Product Spotlight",
            category = "Product Ad",
            description = "Subject-isolated parallax motion with crisp highlight sweep and callout text.",
            defaultAspect = AspectRatioPreset.PORTRAIT_3_4,
            defaultDurationSec = 6,
            tags = listOf("Parallax", "Spotlight", "Ads"),
            colorPresetId = "product_luxury_dark",
            motionPresetId = "ZOOM_IN_FOCUS",
            subtitleTemplateId = "gold_luxe",
            transitionType = "flash",
            accentHex = 0xFFFFD166L,
            secondaryHex = 0xFF1A1712L,
            headlineSample = "SPOTLIGHT EDITION",
            captionSample = "Drop 01 • Limited"
        ),
        MotionTemplatePreset(
            id = "preset_bilingual_reel",
            name = "Hindi + English Creator Reel",
            category = "Social",
            description = "Auto Noise Clean speech preset with animated Devanagari + English subtitle styling.",
            defaultAspect = AspectRatioPreset.PORTRAIT_9_16,
            defaultDurationSec = 15,
            tags = listOf("Noise Clean", "Bilingual", "Reels"),
            colorPresetId = "social_viral_punch",
            motionPresetId = "PULSE_SPOTLIGHT",
            subtitleTemplateId = "devanagari_clean",
            transitionType = "slide_up",
            accentHex = 0xFFFFCA6AL,
            secondaryHex = 0xFFEF232CL,
            headlineSample = "कहानी • CREATOR REEL",
            captionSample = "Bilingual Viral Cut"
        ),
        MotionTemplatePreset(
            id = "preset_kinetic_type",
            name = "Kinetic Typography",
            category = "Typography",
            description = "Snappy bezier word reveals synced to beat markers on charcoal studio canvas.",
            defaultAspect = AspectRatioPreset.SQUARE_1_1,
            defaultDurationSec = 8,
            tags = listOf("Bezier", "Kinetic", "Beat Sync"),
            colorPresetId = "moody_obsidian",
            motionPresetId = "SPRING_POP",
            subtitleTemplateId = "hormozi",
            transitionType = "whip_pan",
            accentHex = 0xFF00BF49L,
            secondaryHex = 0xFFFFFFFFL,
            headlineSample = "CREATE WITH MOTION",
            captionSample = "Snappy Kinetic Cut"
        ),
        MotionTemplatePreset(
            id = "preset_doc_interview",
            name = "Clean Field Interview",
            category = "Documentary",
            description = "Max crowd-voice suppression + studio vocal clarity EQ with editorial lower-thirds.",
            defaultAspect = AspectRatioPreset.LANDSCAPE_16_9,
            defaultDurationSec = 20,
            tags = listOf("Voice Isolation", "Editorial", "Clean Audio"),
            colorPresetId = "doc_true_neutral",
            motionPresetId = "TILT_FLOAT",
            subtitleTemplateId = "editorial_serif",
            transitionType = "dip_black",
            accentHex = 0xFFE6C888L,
            secondaryHex = 0xFF1F242DL,
            headlineSample = "FIELD DOCUMENTARY",
            captionSample = "Broadcast Vocal Clarity"
        )
    )

    private val categoryBlueprints: List<CategoryBlueprint> = listOf(
        // 1. Reels Hooks (16)
        CategoryBlueprint(
            category = "Reels Hooks",
            defaultAspect = AspectRatioPreset.PORTRAIT_9_16,
            defaultDurationSec = 9,
            colorIds = listOf("social_viral_punch", "cinematic_teal_amber", "warm_golden_hour", "night_neon_tokyo"),
            motionIds = listOf("SPRING_POP", "ZOOM_IN_FOCUS", "PULSE_SPOTLIGHT", "PAN_LEFT"),
            subtitleIds = listOf("hormozi", "mrbeast", "crimson_hook", "karaoke_pop"),
            transitions = listOf("zoom_in", "whip_pan", "flash", "slide_up"),
            palettes = listOf(0xFFEF232CL to 0xFFFFFFFFL, 0xFF00BF49L to 0xFF101820L, 0xFFFFCA28L to 0xFF18140CL, 0xFFFF2D6FL to 0xFF1A0D18L),
            tagsPool = listOf("Reels", "3s Hook", "Retention", "Edits Ready"),
            items = listOf(
                Triple("3-Second Scroll Stopper", "STOP SCROLLING", "Immediate snap-zoom hook with bold crimson highlight captions."),
                Triple("Wait Till The End", "WAIT FOR IT", "Escalating beat zoom with tension build and flash cut."),
                Triple("3 Things Nobody Tells You", "3 SECRETS", "Numbered list hook with kinetic punch-in transitions."),
                Triple("Before vs After Reveal", "BEFORE → AFTER", "Split momentum reveal with crisp flash transition."),
                Triple("Hot Take Opener", "UNPOPULAR OPINION", "High-contrast hook opener engineered for talking-head Reels."),
                Triple("POV Story Starter", "POV: YOU FOUND THIS", "Smooth push-in frame with glass pill caption rhythm."),
                Triple("Mistake To Fix Today", "STOP DOING THIS", "Urgent red-accent opener with crisp word bounce."),
                Triple("Creator Secret Sauce", "THE REAL TRICK", "Fast zoom-in emphasis with neon outline typography."),
                Triple("Zero To Viral Hook", "WATCH THIS CUT", "High-energy whip pan entrance with Hormozi word boxes."),
                Triple("Quick Tip Rapid Fire", "PRO TIP #01", "Clean punch-in framing for 15-second educational Reels."),
                Triple("Day In My Life Hook", "06:00 AM START", "Warm daylight film grade with gentle float opener."),
                Triple("Myth Buster Slam", "MYTH BUSTED", "Punchy comic burst stamp with snappy scale settle."),
                Triple("Save This For Later", "BOOKMARK THIS", "Retention-focused CTA opener with clean glass card."),
                Triple("Storytime Cold Open", "SO THIS HAPPENED", "Handheld drift with conversational karaoke captions."),
                Triple("Ranking Top 5 Countdown", "TOP 5 PICKS", "Countdown rhythm template with rhythmic beat pulses."),
                Triple("Reaction Hook Split", "NO WAY THIS WORKED", "Dynamic pop-in framing for commentary and reaction clips.")
            )
        ),
        // 2. Viral Edits (16)
        CategoryBlueprint(
            category = "Viral Edits",
            defaultAspect = AspectRatioPreset.PORTRAIT_9_16,
            defaultDurationSec = 12,
            colorIds = listOf("social_viral_punch", "night_neon_tokyo", "moody_obsidian", "cinematic_anamorphic"),
            motionIds = listOf("PULSE_SPOTLIGHT", "ZOOM_IN_FOCUS", "ZOOM_OUT_REVEAL", "SPRING_POP"),
            subtitleIds = listOf("tiktok", "edits_clean", "outline_bold", "electric_lime"),
            transitions = listOf("whip_pan", "zoom_in", "zoom_out", "rgb_glitch"),
            palettes = listOf(0xFF25F4EEL to 0xFFFF006EL, 0xFFB8FF00L to 0xFF0E1408L, 0xFF38BDF8L to 0xFF091526L, 0xFFFF5E3AL to 0xFF200E0EL),
            tagsPool = listOf("Viral", "Velocity", "Beat Sync", "Trending"),
            items = listOf(
                Triple("Velocity Beat Drop", "BEAT DROP", "Rhythmic zoom pulses calibrated for high-tempo audio drops."),
                Triple("Whip Pan Hypercut", "HYPERCUT", "Fast directional whip transitions with crisp punch-in motion."),
                Triple("Flash Frame Montage", "FLASH REEL", "High-impact white flash cuts for gym, cars, and nightlife."),
                Triple("Glitch Pulse Remix", "GLITCH MODE", "Cyber-cyan glitch accents paired with punchy bass scale hits."),
                Triple("Match Cut Flow", "MATCH FLOW", "Seamless scale-matched cuts for smooth outfit and travel edits."),
                Triple("Speed Ramp Thrill", "SPEED RAMP", "Dynamic acceleration feel with crisp zoom-in focal lock."),
                Triple("Neon Night Drive", "MIDNIGHT RUN", "Tokyo neon color matrix with glowing electric cyan captions."),
                Triple("Bass Hit Shake", "BASS IMPACT", "Beat-reactive spotlight pulse for hype montages."),
                Triple("Zoom Burst Loop", "LOOP READY", "Seamless start-to-end pullback crafted for infinite Reels loops."),
                Triple("Acid Lime Hype", "HIGH ENERGY", "Bold acid-lime accents over deep obsidian contrast."),
                Triple("Cyberpunk Cutaway", "FUTURE CUT", "Magenta & cyan neon bloom with crisp mono telemetry."),
                Triple("Gym PR Montage", "NEW RECORD", "Gritty high-contrast silver slate with bold uppercase hooks."),
                Triple("Streetwear Fit Check", "FIT CHECK", "Editorial pan + pull reveal tuned for fashion Reels."),
                Triple("Supercar Exhaust Edit", "FULL THROTTLE", "Anamorphic crushed blacks with punchy flash transitions."),
                Triple("Gaming Highlight Reel", "CLUTCH PLAY", "Electric cyan glow with rapid scale-snap callouts."),
                Triple("Festival Aftermovie", "LIVE TONIGHT", "Warm sunset bloom + beat-synced zoom hits.")
            )
        ),
        // 3. Cinematic (15 new + 1 legacy = 16)
        CategoryBlueprint(
            category = "Cinematic",
            defaultAspect = AspectRatioPreset.LANDSCAPE_16_9,
            defaultDurationSec = 14,
            colorIds = listOf("cinematic_teal_amber", "cinematic_anamorphic", "film_kodak_gold", "moody_forest"),
            motionIds = listOf("KEN_BURNS", "ZOOM_OUT_REVEAL", "PAN_LEFT", "TILT_FLOAT"),
            subtitleIds = listOf("cinema_sub", "editorial_serif", "minimal", "gold_luxe"),
            transitions = listOf("cross_dissolve", "dip_black", "dip_black", "slide_left"),
            palettes = listOf(0xFFE2955AL to 0xFF0E4D64L, 0xFF567996L to 0xFF141E2BL, 0xFFD49E54L to 0xFF281F16L, 0xFF81A896L to 0xFF13221CL),
            tagsPool = listOf("24fps", "Anamorphic", "Film Look", "Story"),
            items = listOf(
                Triple("Anamorphic Widescreen", "ACT ONE", "Rich crushed blacks, cobalt highlights, and slow cinema drift."),
                Triple("Kodak 2383 Print", "35MM MEMORIES", "Classic theatrical print density with soft rolled shadows."),
                Triple("Golden Hour Narrative", "GOLDEN LIGHT", "Warm sunset film wash paired with slow pullback reveal."),
                Triple("Noir Shadow Tale", "AFTER DARK", "High-contrast monochrome noir mood with subtle vignette."),
                Triple("Nordic Mist Film", "NORTHERN AIR", "Cool desaturated teal slate with airy slow pan."),
                Triple("Forest Moody Drift", "INTO THE WOODS", "Deep emerald shadows with poetic lower-third captions."),
                Triple("Slow Cinema Opening", "PROLOGUE", "Unrushed Ken Burns zoom with quiet fade-from-black entry."),
                Triple("Indie Festival Trailer", "OFFICIAL SELECTION", "Letterbox-friendly typography with dramatic dissolve cuts."),
                Triple("Rainy Night Reflection", "NEON RAIN", "Moody low-light sheen with soft cyan cinema subtitles."),
                Triple("Desert Sun Epilogue", "HORIZON", "Terracotta warmth with sweeping horizontal glide."),
                Triple("Vintage 16mm Archive", "REEL 1978", "Warm 70s film fade with retro monospace date stamps."),
                Triple("Quiet Morning Essay", "CHAPTER TWO", "Fuji pastel highlights with gentle floating camera feel."),
                Triple("Epic Reveal Pullback", "THE JOURNEY", "Wide pullback reveal built for drone and landscape footage."),
                Triple("Silver Gelatin Drama", "MONOCHROME", "Timeless silver-gelatin B&W tone with refined serif subs."),
                Triple("Director Cut Credits", "DIRECTED BY YOU", "Clean cinema end-card structure with fade-to-black finish.")
            )
        ),
        // 4. Typography & Kinetic (15 new + 1 legacy = 16)
        CategoryBlueprint(
            category = "Typography",
            defaultAspect = AspectRatioPreset.PORTRAIT_9_16,
            defaultDurationSec = 10,
            colorIds = listOf("moody_obsidian", "social_clean_minimal", "bw_soft_noir", "night_neon_tokyo"),
            motionIds = listOf("SPRING_POP", "PULSE_SPOTLIGHT", "ZOOM_IN_FOCUS", "TILT_FLOAT"),
            subtitleIds = listOf("hormozi", "newspaper_cutout", "highlighter_yellow", "minimal_mono"),
            transitions = listOf("slide_up", "whip_pan", "cross_dissolve", "zoom_in"),
            palettes = listOf(0xFFFFE135L to 0xFF111318L, 0xFFFFFFFFL to 0xFF0A0B0EL, 0xFF34D399L to 0xFF0B1714L, 0xFFEF232CL to 0xFFF5F3EEL),
            tagsPool = listOf("Kinetic", "Typography", "Words", "Clean"),
            items = listOf(
                Triple("Swiss Grid Manifesto", "DESIGN MATTERS", "Ultra-clean grotesk grid with stark monochrome contrast."),
                Triple("Highlighter Punch", "KEY TAKEAWAY", "Yellow marker highlight sweep with snappy scale pops."),
                Triple("Newspaper Cutout Zine", "BREAKING IDEA", "Editorial paper-cutout word blocks with crimson accents."),
                Triple("Terminal Code Stream", "> BUILD_FAST.SH", "Monospace typewriter cadence for tech and dev creators."),
                Triple("Quote Card Floating", "STAY CURIOUS", "Minimal serif quote stage with slow ambient float."),
                Triple("Big Bold Statement", "NO EXCUSES", "Oversized outline bold captions with beat-synced zoom."),
                Triple("Lyric Karaoke Bounce", "SING ALONG", "Synchronized pink karaoke pill highlight for music clips."),
                Triple("Minimalist Chapter Title", "PART 01", "Subtle glass pill caption over refined dark canvas."),
                Triple("Retro VHS Date Stamp", "REC • 1998", "Amber CRT glow monospace captions with vintage fade."),
                Triple("Editorial Magazine Cover", "ISSUE NO. 27", "High-fashion serif title framing with warm gold accents."),
                Triple("Checklist Steps Flow", "STEP 1 • 2 • 3", "Structured tutorial captions with crisp mint active words."),
                Triple("Podcast Quote Snippet", "LISTEN CLOSELY", "Clean dark backdrop card tailored for audio-first clips."),
                Triple("Comic Pop Callout", "BOOM! DONE", "Graphic comic burst cards with energetic spring pop."),
                Triple("Neon Lyric Glow", "ELECTRIC NIGHT", "Glowing cyan/magenta lyric typography on midnight canvas."),
                Triple("Minimal Lower Third", "NAME • TITLE", "Broadcast-grade understated lower-third identifier.")
            )
        ),
        // 5. Product Ad & E-Commerce (15 new + 1 legacy = 16)
        CategoryBlueprint(
            category = "Product Ad",
            defaultAspect = AspectRatioPreset.PORTRAIT_4_5_OR_3_4_SAFE,
            defaultDurationSec = 8,
            colorIds = listOf("product_crisp_commercial", "product_luxury_dark", "warm_terracotta", "social_clean_minimal"),
            motionIds = listOf("ZOOM_IN_FOCUS", "SPRING_POP", "ZOOM_OUT_REVEAL", "PAN_LEFT"),
            subtitleIds = listOf("gold_luxe", "edits_clean", "glass_pill", "highlighter_yellow"),
            transitions = listOf("flash", "zoom_in", "slide_left", "cross_dissolve"),
            palettes = listOf(0xFFFFD166L to 0xFF14120EL, 0xFF38BDF8L to 0xFF0E1622L, 0xFF2EE6A6L to 0xFF0B1C17L, 0xFFEF232CL to 0xFF1A0E10L),
            tagsPool = listOf("E-Com", "UGC Ad", "Conversion", "Commercial"),
            items = listOf(
                Triple("Luxury Watch Showcase", "CRAFTED PRECISION", "Dark obsidian studio lighting with warm gold luxe captions."),
                Triple("Skincare Dewy Glow", "PURE RADIANCE", "Luminous soft skin tone grade with airy pastel pan."),
                Triple("Sneaker Drop Hype", "DROP LIVE NOW", "Fast zoom-in focal lock with crisp crimson CTA badges."),
                Triple("Tech Gadget Unbox", "UNBOXING PRO", "Commercial crisp clarity with clean monospace spec callouts."),
                Triple("Coffee Pour Ritual", "MORNING ROAST", "Warm terracotta richness with slow Ken Burns push-in."),
                Triple("UGC Problem-Solution", "FINALLY FIXED", "Authentic creator cadence with bold retention subtitles."),
                Triple("3-Benefit Feature Card", "WHY IT WINS", "Structured three-beat slide-left sequence for paid ads."),
                Triple("Flash Sale Countdown", "48H ONLY • 40% OFF", "High-urgency crimson hook framing with crisp flash cuts."),
                Triple("Perfume Noir Mood", "EAU DE STUDIO", "Moody velvet vignette with slow floating camera motion."),
                Triple("Minimal Studio Desk", "CLEAN SETUP", "Neutral commercial balance with subtle glass-pill specs."),
                Triple("App UI Demo Frame", "TRY IT FREE", "Crisp focus push-in tailored for screen recordings."),
                Triple("Jewelry Sparkle Close", "FINE EDITION", "Warm highlight sheen with refined gold-bordered captions."),
                Triple("Food Menu Craving", "FRESH DAILY", "Vibrant appetite-boosting warmth with punchy beat cuts."),
                Triple("Comparison Split Ad", "US VS THEM", "Clean side-by-side rhythm with bold yellow callouts."),
                Triple("Customer Review Proof", "★★★★★ 4.9 RATED", "Trust-building editorial card with soft lavender highlights.")
            )
        ),
        // 6. Vlog & Lifestyle (16)
        CategoryBlueprint(
            category = "Vlog",
            defaultAspect = AspectRatioPreset.PORTRAIT_9_16,
            defaultDurationSec = 14,
            colorIds = listOf("film_fuji_pastel", "warm_golden_hour", "portrait_luminous", "social_clean_minimal"),
            motionIds = listOf("TILT_FLOAT", "KEN_BURNS", "PAN_LEFT", "ZOOM_OUT_REVEAL"),
            subtitleIds = listOf("edits_clean", "minimal", "lavender_soft", "glass_pill"),
            transitions = listOf("cross_dissolve", "slide_up", "dip_black", "zoom_out"),
            palettes = listOf(0xFFF6C28BL to 0xFF1E1915L, 0xFFC4B5FDL to 0xFF1E172DL, 0xFF91B8A2L to 0xFF14211BL, 0xFF38BDF8L to 0xFF141B26L),
            tagsPool = listOf("Vlog", "Aesthetic", "Daily", "Lifestyle"),
            items = listOf(
                Triple("Morning Routine Aesthetic", "MORNING RESET", "Soft Fuji pastel light with calm floating transitions."),
                Triple("Mini Vlog 60s Diary", "TODAY'S DIARY", "Clean minimal captions with smooth dissolve pacing."),
                Triple("Cafe Study Session", "COFFEE + CODE", "Warm cozy tones paired with subtle monospace timestamps."),
                Triple("GRWM Mirror Flow", "GET READY WITH ME", "Luminous skin-flattering grade with crisp karaoke pop."),
                Triple("Weekend Reset Reel", "SUNDAY RESET", "Airy pastel highlights and relaxing Ken Burns drift."),
                Triple("Desk Setup Tour", "MY WORKSPACE", "Clean commercial contrast with tidy glass pill callouts."),
                Triple("Rainy Day Cozy Log", "COZY VIBES", "Soft muted blues with warm amber lower captions."),
                Triple("Grocery & Cook With Me", "WHAT I EAT", "Bright fresh saturation with quick playful pop cuts."),
                Triple("Evening Wind Down", "NIGHT ROUTINE", "Soft lavender twilight palette with gentle fade transitions."),
                Triple("Solo Date Diary", "SOLO DATE", "Polaroid vintage warmth with poetic serif captions."),
                Triple("City Walk Montage", "WALKING THROUGH", "Horizontal glide pan tuned for B-roll street clips."),
                Triple("Book & Tea Aesthetic", "CURRENT READ", "Creamy editorial tones with subtle fade-pop titles."),
                Triple("Apartment Tour Smooth", "HOME TOUR", "Wide pullback reveal showing off interior spaces."),
                Triple("Productivity Sprint", "DEEP WORK 2H", "Crisp minimal slate with timer-style monospace badges."),
                Triple("Pet Day Out Cute", "BEST FRIEND", "Warm sunlit vibrance with bouncy playful word pop."),
                Triple("Monthly Photo Dump", "LATELY • 2027", "Rhythmic photo-to-motion reel with clean film grain.")
            )
        ),
        // 7. Travel & Adventure (16)
        CategoryBlueprint(
            category = "Travel",
            defaultAspect = AspectRatioPreset.PORTRAIT_9_16,
            defaultDurationSec = 12,
            colorIds = listOf("travel_coastline", "travel_alpine", "warm_golden_hour", "film_kodak_gold"),
            motionIds = listOf("ZOOM_OUT_REVEAL", "KEN_BURNS", "PAN_LEFT", "TILT_FLOAT"),
            subtitleIds = listOf("editorial_serif", "sunset_glow", "cinema_sub", "glass_pill"),
            transitions = listOf("whip_pan", "cross_dissolve", "zoom_out", "flash"),
            palettes = listOf(0xFF38BDF8L to 0xFF0A2538L, 0xFFFF7A3DL to 0xFF281210L, 0xFF34D399L to 0xFF0D221CL, 0xFFE2955AL to 0xFF241B12L),
            tagsPool = listOf("Travel", "Wanderlust", "Drone", "Postcard"),
            items = listOf(
                Triple("Coastal Summer Escape", "AMALFI SUN", "Crisp turquoise coastline grade with breezy horizontal pan."),
                Triple("Alpine Peak Drone", "ABOVE THE CLOUDS", "Cool crisp mountain clarity with sweeping pullback reveal."),
                Triple("Window Seat Takeoff", "BOARDING NOW", "Warm golden cloud light with clean boarding-pass mono."),
                Triple("Postcard From Tokyo", "TOKYO • NIGHTS", "Neon rain reflections with glowing electric captions."),
                Triple("Road Trip Highway", "OPEN ROAD", "Kodak warm print look with rhythmic cut transitions."),
                Triple("Hidden Gem Guide", "MUST VISIT SPOT", "Fast creator guide layout with bold highlight tags."),
                Triple("Sunset Beach Silhouette", "GOLDEN COAST", "Sunset glow captions over warm amber contrast."),
                Triple("3 Days Itinerary Reel", "72 HOURS IN...", "Clean day-by-day chapter captions with crisp slide-up."),
                Triple("Train Window Dreams", "PASSING VIEWS", "Soft vintage 70s film roll with gentle floating camera."),
                Triple("Mountain Campfire", "UNDER THE STARS", "Deep moody forest shadows with warm firelight highlights."),
                Triple("Island Ferry Montage", "BLUE HORIZON", "Vibrant ocean blues with snappy whip-pan cuts."),
                Triple("Desert Dunes Cinematic", "SAND & WIND", "Terracotta warmth with sweeping Ken Burns motion."),
                Triple("Passport Stamp Opener", "NEXT STOP", "Graphic cutout stamp feel with punchy spring reveal."),
                Triple("Solo Backpacking Reel", "WANDER FREE", "Documentary neutral grade with honest editorial subs."),
                Triple("Hotel Room Reveal", "CHECK-IN VIEW", "Smooth zoom-out reveal timed for balcony door opens."),
                Triple("Travel Recap Memories", "2027 MILES", "Fast photo-burst montage with warm nostalgic fade.")
            )
        ),
        // 8. Brand & Studio (15 new + 1 legacy = 16)
        CategoryBlueprint(
            category = "Brand",
            defaultAspect = AspectRatioPreset.PORTRAIT_9_16,
            defaultDurationSec = 10,
            colorIds = listOf("product_crisp_commercial", "cool_nordic", "moody_obsidian", "social_clean_minimal"),
            motionIds = listOf("SPRING_POP", "ZOOM_IN_FOCUS", "TILT_FLOAT", "KEN_BURNS"),
            subtitleIds = listOf("brand_kit", "glass_pill", "edits_clean", "gold_luxe"),
            transitions = listOf("cross_dissolve", "slide_left", "zoom_in", "dip_black"),
            palettes = listOf(0xFF38BDF8L to 0xFF0E1726L, 0xFFA8F0D8L to 0xFF0F211CL, 0xFFFFD166L to 0xFF1A160EL, 0xFFFFFFFFL to 0xFF14161CL),
            tagsPool = listOf("Brand Kit", "Agency", "Launch", "Clean"),
            items = listOf(
                Triple("Founder Story Intro", "WHY WE BUILT THIS", "Authentic studio key lighting with brand-kit bordered subs."),
                Triple("Startup Launch Teaser", "INTRODUCING V2", "High-contrast obsidian reveal with spring-eased headline."),
                Triple("Agency Showreel Cut", "SELECTED WORK", "Fast crisp showcase cadence with precision slide cuts."),
                Triple("Keynote Feature Reveal", "NEW IN 2027", "Clean dark stage aesthetic with luminous cyan accents."),
                Triple("Brand Palette Manifesto", "OUR CRAFT", "Balanced commercial color with editorial typography."),
                Triple("Client Case Study", "+240% GROWTH", "Metric-forward opener with punchy scale-snap numbers."),
                Triple("Hiring Culture Reel", "JOIN THE TEAM", "Warm inviting portrait grade with friendly pop captions."),
                Triple("Behind The Brand", "IN THE STUDIO", "Documentary warmth paired with clean lower-third tags."),
                Triple("Minimal Logo Bumper", "STUDIO PRESENT", "3-second crisp brand bumper with smooth dissolve out."),
                Triple("Milestone Celebration", "100K COMMUNITY", "Festive gold luxe palette with bouncy word celebration."),
                Triple("Design System Showcase", "BUILT TO SCALE", "Nordic cool minimalism with crisp monospace labels."),
                Triple("Newsletter Promo Clip", "WEEKLY BRIEF", "Clean high-legibility card built for LinkedIn & Reels."),
                Triple("Event Keynote Promo", "LIVE OCT 18", "High-impact crimson & obsidian schedule announcement."),
                Triple("App Store Preview Cut", "SMOOTH & FAST", "Focused center-zoom framing for mobile product demos."),
                Triple("Partner Spotlight Card", "COLLABORATION", "Refined dual-tone aesthetic with subtle glass border.")
            )
        ),
        // 9. Social & Talking Head (15 new + 1 legacy = 16)
        CategoryBlueprint(
            category = "Social",
            defaultAspect = AspectRatioPreset.PORTRAIT_9_16,
            defaultDurationSec = 15,
            colorIds = listOf("portrait_luminous", "portrait_studio_key", "social_viral_punch", "social_clean_minimal"),
            motionIds = listOf("ZOOM_IN_FOCUS", "PULSE_SPOTLIGHT", "KEN_BURNS", "SPRING_POP"),
            subtitleIds = listOf("hormozi", "edits_clean", "mint_fresh", "tiktok"),
            transitions = listOf("slide_up", "cross_dissolve", "zoom_in", "whip_pan"),
            palettes = listOf(0xFF00BF49L to 0xFF0C1C14L, 0xFFEF232CL to 0xFF1F0C10L, 0xFF2EE6A6L to 0xFF0A1D18L, 0xFF25F4EEL to 0xFF0C1A20L),
            tagsPool = listOf("Talking Head", "Reels", "Shorts", "Creator"),
            items = listOf(
                Triple("Hormozi Authority Reel", "LISTEN TO THIS", "Punchy green active-word boxes with subtle punch-in zoom."),
                Triple("Clean Creator Commentary", "HERE'S THE TRUTH", "Instagram Edits signature clean bar with red accent words."),
                Triple("Mint Fresh Explainer", "HOW IT WORKS", "Bright mint pill word highlights on crisp studio skin tone."),
                Triple("YouTube Shorts Energy", "YOU NEED THIS", "High-saturation viral punch with bold yellow MrBeast subs."),
                Triple("Q&A Comment Reply", "ASKED BY YOU", "Clean conversational framing with glass question header."),
                Triple("30-Second Masterclass", "LEARN IN 30S", "Structured educational pace with steady focus push-in."),
                Triple("Creator Myth vs Fact", "FACT CHECK", "Snappy punch-in cuts with crisp high-contrast captions."),
                Triple("Car Talk Rant Reel", "REAL TALK", "Natural daylight balance with punchy karaoke word tracking."),
                Triple("Walk & Talk Smooth", "QUICK THOUGHT", "Balanced portrait warmth with easy-to-read centered subs."),
                Triple("Hinglish Creator Punch", "DEKHO YEH TRICK", "Devanagari-ready crisp typography with lively word bounce."),
                Triple("LinkedIn Thought Leader", "CAREER LESSON", "Polished studio key light with refined dark editorial subs."),
                Triple("Unfiltered Storytime", "TRUE STORY", "Warm personal tone with subtle slide-up caption rhythm."),
                Triple("Daily Motivation Hit", "START TODAY", "Moody contrast with bold white-outline motivational type."),
                Triple("Tech News Rapid Brief", "JUST DROPPED", "Crisp cyan accent tags with fast zoom-in cutaways."),
                Triple("Creator Collab Split", "TOGETHER LIVE", "High-energy dual-color accent palette with smooth dissolves.")
            )
        ),
        // 10. Documentary & Podcast (15 new + 1 legacy = 16)
        CategoryBlueprint(
            category = "Documentary",
            defaultAspect = AspectRatioPreset.LANDSCAPE_16_9,
            defaultDurationSec = 18,
            colorIds = listOf("doc_true_neutral", "doc_journal", "portrait_studio_key", "bw_soft_noir"),
            motionIds = listOf("KEN_BURNS", "TILT_FLOAT", "ZOOM_IN_FOCUS", "PAN_LEFT"),
            subtitleIds = listOf("podcast", "editorial_serif", "minimal", "cinema_sub"),
            transitions = listOf("cross_dissolve", "dip_black", "dip_black", "slide_left"),
            palettes = listOf(0xFF93C5FDL to 0xFF151A24L, 0xFFE6C888L to 0xFF1B1813L, 0xFFA8F0D8L to 0xFF121C1AL, 0xFFE2E8F0L to 0xFF14161CL),
            tagsPool = listOf("Podcast", "Interview", "Editorial", "Clean Voice"),
            items = listOf(
                Triple("Studio Podcast Clip", "EPISODE #42", "Crisp dark podcast subtitle pill with vocal clarity preset."),
                Triple("Mini Doc Profile", "THE MAKER", "True neutral documentary color with classic lower-thirds."),
                Triple("Journalist Field Report", "ON LOCATION", "Journalistic warmth with clean timestamped captions."),
                Triple("Video Essay Chapter", "PART ONE", "Thoughtful slow Ken Burns motion over archival frames."),
                Triple("Fireside Chat Vertical", "DEEP DIVE", "Intimate warm key light with readable centered subs."),
                Triple("Black & White Biography", "IN THEIR WORDS", "Soft noir monochrome for timeless portrait storytelling."),
                Triple("Founder Roundtable", "LESSONS LEARNED", "Broadcast-balanced color with crisp speaker emphasis."),
                Triple("Behind The Scenes Doc", "MAKING OF", "Natural filmic roll-off with understated editorial captions."),
                Triple("Historical Archive Pan", "ARCHIVE 1994", "Gentle photo pan-and-zoom with vintage warm wash."),
                Triple("Street Interview VoxPop", "ASKING STRANGERS", "High-clarity voice isolation + lively karaoke captions."),
                Triple("Audio Waveform Clip", "LISTEN NOW", "Clean podcast stage designed for voice-first storytelling."),
                Triple("Science & Tech Essay", "THE FUTURE", "Cool studio precision with crisp monospace annotations."),
                Triple("True Crime Tension", "CASE FILE 07", "Moody obsidian shadows with suspenseful fade-to-black cuts."),
                Triple("Nature Conservation", "WILD EARTH", "Rich natural greens with gentle floating camera motion."),
                Triple("Artisan Craft Portrait", "HANDMADE", "Warm golden workshop tones with serene dissolve pacing.")
            )
        ),
        // 11. Music & Beat Sync (16)
        CategoryBlueprint(
            category = "Music & Beats",
            defaultAspect = AspectRatioPreset.PORTRAIT_9_16,
            defaultDurationSec = 10,
            colorIds = listOf("night_neon_tokyo", "moody_obsidian", "cinematic_anamorphic", "social_viral_punch"),
            motionIds = listOf("PULSE_SPOTLIGHT", "SPRING_POP", "ZOOM_IN_FOCUS", "ZOOM_OUT_REVEAL"),
            subtitleIds = listOf("karaoke_pop", "neon", "cyber_magenta", "glitch_cyan"),
            transitions = listOf("flash", "zoom_in", "whip_pan", "rgb_glitch"),
            palettes = listOf(0xFFFF4FD8L to 0xFF1E081FL, 0xFF7CE8FFL to 0xFF071730L, 0xFF00F5D4L to 0xFF06161CL, 0xFFFF5E3AL to 0xFF240C10L),
            tagsPool = listOf("Music", "Lyrics", "BPM Sync", "Visualizer"),
            items = listOf(
                Triple("Neon Lyric Visualizer", "FEEL THE BEAT", "Glowing neon cyan lyrics synced to rhythmic pulse hits."),
                Triple("Lo-Fi Chill Loop", "LATE NIGHT LOFI", "Warm faded film haze with gentle floating motion."),
                Triple("Trap Drop Flash", "DROP IN 3..2..", "High-contrast obsidian with explosive white flash cuts."),
                Triple("Indie Acoustic Session", "UNPLUGGED LIVE", "Warm golden studio tone with understated serif lyrics."),
                Triple("Synthwave Retro Drive", "NEON HORIZON", "Cyber magenta glow paired with retro VHS typography."),
                Triple("DJ Set Highlight", "CLUB LIVE", "Fast pulse spotlight framing with neon blue flashes."),
                Triple("Singer Songwriter Reel", "NEW SINGLE OUT", "Luminous portrait warmth with smooth karaoke highlight."),
                Triple("Hip-Hop Cypher Cut", "BARS ONLY", "Gritty high-contrast B&W with bold punch-in zoom."),
                Triple("K-Pop Dance Edit", "CHOREO CUT", "Vibrant vivid pop color with crisp whip transitions."),
                Triple("Album Cover Motion", "OUT FRIDAY", "Parallax float animation crafted for cover-art promos."),
                Triple("Concert Crowd Energy", "SOLD OUT NIGHT", "Rich anamorphic concert grade with flash-frame cuts."),
                Triple("Guitar Riff Close-Up", "SOLO SESSION", "Warm amber highlights with crisp beat zoom pulses."),
                Triple("Ambient Piano Mood", "QUIET NOTES", "Soft arctic mint coolness with dreamy dissolve flow."),
                Triple("Phonk Drift Edit", "NIGHT DRIFT", "Glitch cyan overlays with intense dark contrast."),
                Triple("Vocal Acapella Focus", "RAW VOCALS", "Studio vocal clarity with clean centered karaoke subs."),
                Triple("Tracklist Teaser", "TRACK 01 • 02", "Crisp monospace tracklist reveal with slide-up motion.")
            )
        ),
        // 12. Retro & Film (16)
        CategoryBlueprint(
            category = "Retro & Film",
            defaultAspect = AspectRatioPreset.PORTRAIT_3_4,
            defaultDurationSec = 10,
            colorIds = listOf("vintage_70s", "vintage_polaroid", "film_kodak_gold", "bw_silver_gelatin"),
            motionIds = listOf("KEN_BURNS", "TILT_FLOAT", "ZOOM_OUT_REVEAL", "PAN_LEFT"),
            subtitleIds = listOf("retro_vhs", "cinema_sub", "newspaper_cutout", "editorial_serif"),
            transitions = listOf("cross_dissolve", "dip_black", "dip_black", "flash"),
            palettes = listOf(0xFFFF9F1CL to 0xFF1A140CL, 0xFFD49E54L to 0xFF281F16L, 0xFFE5D4C0L to 0xFF1E1A16L, 0xFFC0C5CEL to 0xFF121316L),
            tagsPool = listOf("35mm", "VHS", "Super 8", "Nostalgia"),
            items = listOf(
                Triple("Super 8 Summer", "SUMMER '89", "Warm golden fade with organic slow drift and VHS stamps."),
                Triple("Polaroid Instant Stack", "INSTANT FRAME", "Soft Polaroid wash with gentle spring-eased frame pop."),
                Triple("Camcorder MiniDV 2002", "SP • 00:14:22", "Crisp retro camcorder timestamp with nostalgic contrast."),
                Triple("35mm Kodak Portra", "PORTRA 400", "Luminous warm skin tones and airy rolled shadows."),
                Triple("70s Disco Fever", "SATURDAY NIGHT", "Rich vintage amber saturation with playful beat pulses."),
                Triple("90s Skate Tape", "STREET TAPE", "High-contrast VHS grit with punchy whip cuts."),
                Triple("Old Cinema Newsreel", "SPECIAL REPORT", "Silver gelatin B&W with classic typewriter captions."),
                Triple("Analog Darkroom Print", "CONTACT SHEET", "Deep blacks and luminous silver highlights."),
                Triple("Disposable Camera Dump", "FLASH ON", "Punchy flash-frame transitions for candid photo dumps."),
                Triple("Y2K Cyber Gloss", "YEAR 2000", "Cool chrome-cyan sheen with bold glitch typography."),
                Triple("Classic Diner Warmth", "LATE COFFEE", "Terracotta neon glow with relaxed dissolve rhythm."),
                Triple("Vintage Vinyl Spin", "SIDE A • 33RPM", "Warm cozy grain paired with subtle circular drift."),
                Triple("Sepia Memory Box", "KEEPSAKE", "Faded warm sepia wash with quiet editorial titles."),
                Triple("80s Arcade Neon", "INSERT COIN", "Vibrant magenta & cyan glow with retro pixel vibe."),
                Triple("Classic Postcard Reel", "WISH YOU WERE HERE", "Warm matte shadows with crisp handwritten-feel titles."),
                Triple("Noir Detective Intro", "MIDNIGHT FILE", "Dramatic soft noir B&W with suspenseful zoom-in.")
            )
        ),
        // 13. Fitness & Sports (16)
        CategoryBlueprint(
            category = "Fitness & Sports",
            defaultAspect = AspectRatioPreset.PORTRAIT_9_16,
            defaultDurationSec = 10,
            colorIds = listOf("moody_obsidian", "social_viral_punch", "cinematic_anamorphic", "bw_silver_gelatin"),
            motionIds = listOf("PULSE_SPOTLIGHT", "ZOOM_IN_FOCUS", "SPRING_POP", "PAN_LEFT"),
            subtitleIds = listOf("crimson_hook", "outline_bold", "electric_lime", "hormozi"),
            transitions = listOf("whip_pan", "flash", "zoom_in", "slide_up"),
            palettes = listOf(0xFFEF232CL to 0xFF140A0CL, 0xFFB8FF00L to 0xFF0E1408L, 0xFF38BDF8L to 0xFF0A141EL, 0xFFFFFFFFL to 0xFF101216L),
            tagsPool = listOf("Fitness", "Workout", "Sports", "Hype"),
            items = listOf(
                Triple("HIIT Timer Circuit", "45S ON • 15S REST", "High-visibility acid lime callouts with beat pulses."),
                Triple("Gym Transformation", "DAY 1 → DAY 90", "Dramatic dark contrast with punchy before/after cuts."),
                Triple("Morning Run Pace", "5K • 21:30", "Crisp cool Nordic light with clean monospace pace stats."),
                Triple("Heavy Lift PR Hit", "NO LIMITS", "Crushed obsidian blacks with crimson word impact."),
                Triple("Yoga Sunrise Flow", "BREATHE DEEP", "Warm golden morning glow with fluid dissolve pacing."),
                Triple("Basketball Highlight", "GAME WINNER", "High-energy whip cuts with snappy zoom focal lock."),
                Triple("Football Match Reel", "MATCHDAY", "Anamorphic stadium color with bold outline captions."),
                Triple("Cycling Climb Vlog", "ELEVATION +800M", "Alpine crisp clarity with sweeping horizontal pan."),
                Triple("Boxing Pad Work", "ROUND THREE", "Gritty silver B&W with rapid flash-cut accents."),
                Triple("3-Exercise Form Guide", "FIX YOUR FORM", "Clean instructional layout with crisp mint active words."),
                Triple("Protein Recipe Quick", "42G PROTEIN", "Vibrant fresh food grade with bouncy pop captions."),
                Triple("Marathon Finish Line", "42.2 KM DONE", "Emotional warm film grade with triumphant pullback."),
                Triple("Calisthenics Street", "BODYWEIGHT PRO", "Urban concrete contrast with electric cyan highlights."),
                Triple("Surf Wave Barrel", "HIGH TIDE", "Turquoise coastline color with smooth slow pan."),
                Triple("Tennis Rally Fast", "MATCH POINT", "Crisp daylight contrast with quick beat zoom hits."),
                Triple("Recovery & Stretch", "COOL DOWN", "Calm lavender-slate palette with unhurried fades.")
            )
        ),
        // 14. Food, Fashion & Beauty (16)
        CategoryBlueprint(
            category = "Food & Style",
            defaultAspect = AspectRatioPreset.PORTRAIT_9_16,
            defaultDurationSec = 10,
            colorIds = listOf("warm_terracotta", "portrait_luminous", "film_fuji_pastel", "product_luxury_dark"),
            motionIds = listOf("ZOOM_IN_FOCUS", "KEN_BURNS", "TILT_FLOAT", "ZOOM_OUT_REVEAL"),
            subtitleIds = listOf("editorial_serif", "gold_luxe", "glass_pill", "lavender_soft"),
            transitions = listOf("cross_dissolve", "flash", "slide_left", "zoom_in"),
            palettes = listOf(0xFFE2955AL to 0xFF24160EL, 0xFFFFD166L to 0xFF1A150DL, 0xFFC4B5FDL to 0xFF1E172DL, 0xFF2EE6A6L to 0xFF0E201BL),
            tagsPool = listOf("Recipe", "Fashion", "Beauty", "Aesthetic"),
            items = listOf(
                Triple("60-Second Recipe Flow", "3 INGREDIENTS", "Appetizing warm tones with crisp step-by-step captions."),
                Triple("Street Food Sizzle", "CRISPY & HOT", "Vibrant warm contrast with snappy close-up zoom hits."),
                Triple("Pastry Bakery ASMR", "FRESH BAKED", "Golden buttery highlights with serene slow Ken Burns."),
                Triple("Lookbook Autumn Edit", "AUTUMN EDIT", "High-fashion terracotta grade with refined serif titles."),
                Triple("Makeup Glow Tutorial", "GLASS SKIN", "Luminous portrait tones with soft lavender caption pills."),
                Triple("Capsule Wardrobe 5 Ways", "5 OUTFITS", "Clean minimal framing with smooth slide-left outfit swaps."),
                Triple("Matcha Pour Aesthetic", "ICED MATCHA", "Airy Fuji emerald pastel with calm glass-pill subtitles."),
                Triple("Fine Dining Plating", "CHEF'S TABLE", "Luxury dark studio contrast with gold-bordered captions."),
                Triple("Hair Transformation Cut", "FRESH CUT", "Dynamic flash reveal with bright luminous skin balance."),
                Triple("Cocktail Mixology Dark", "SIGNATURE POUR", "Moody obsidian bar glow with amber highlight shimmer."),
                Triple("Runway Slow Motion", "COLLECTION 27", "Anamorphic fashion sheen with sleek pullback reveal."),
                Triple("Nail Art Macro Zoom", "DETAIL WORK", "Crisp commercial clarity with tight focus push-in."),
                Triple("Bistro Brunch Reel", "SUNDAY BRUNCH", "Warm golden daylight with breezy dissolve cuts."),
                Triple("Fragrance & Jewelry", "MINIMAL LUXE", "Velvet dark backdrop with floating camera elegance."),
                Triple("Home Baker Sourdough", "CRUST & CRUMB", "Warm artisanal grain with editorial lower-thirds."),
                Triple("Thrift Flip Before/After", "THRIFT FLIP", "Fun creator bounce captions with crisp flash transitions.")
            )
        ),
        // 15. YouTube, Screen Demo & Widescreen 16:9 (12)
        CategoryBlueprint(
            category = "YouTube & Demo 16:9",
            defaultAspect = AspectRatioPreset.LANDSCAPE_16_9,
            defaultDurationSec = 14,
            colorIds = listOf("product_crisp_commercial", "cinematic_teal_amber", "moody_obsidian", "portrait_luminous"),
            motionIds = listOf("ZOOM_IN_FOCUS", "KEN_BURNS", "PAN_LEFT", "ZOOM_OUT_REVEAL"),
            subtitleIds = listOf("editorial_serif", "cinema_sub", "hormozi", "brand_kit"),
            transitions = listOf("cross_dissolve", "zoom_in", "slide_left", "flash"),
            palettes = listOf(0xFF38BDF8L to 0xFF0E1B3AL, 0xFF34D399L to 0xFF06211BL, 0xFFF59E0BL to 0xFF1F160EL, 0xFF818CF8L to 0xFF121028L),
            tagsPool = listOf("16:9", "Widescreen", "Screen Demo", "YouTube"),
            items = listOf(
                Triple("SaaS Product Walkthrough", "PRODUCT DEMO", "Smooth screen demo zoom regions over aurora studio gradient."),
                Triple("Feature Launch Keynote", "INTRODUCING 2.0", "Crisp widescreen headline reveal with floating glass UI framing."),
                Triple("YouTube Tech Breakdown", "FULL REVIEW", "Balanced commercial color with clean lower-third callout cards."),
                Triple("Changelog Release Highlight", "WHAT'S NEW", "Snappy feature focus zooms with animated cursor click ripples."),
                Triple("Podcast Studio Wide", "EPISODE 48", "Studio vocal clarity EQ with widescreen bilingual caption bar."),
                Triple("Widescreen Cinema Essay", "ACT ONE", "Anamorphic 24fps film drift with subtle letterbox serif captions."),
                Triple("Dev Live Coding Recap", "BUILD LOG", "Dark obsidian slate gradient framing with sharp crisp contrast."),
                Triple("Gaming Highlight 60fps", "CLUTCH PLAY", "Punchy contrast push-in with electric cyan callout banner."),
                Triple("App Onboarding Tour", "GET STARTED", "Rounded floating card frame with smooth click spotlight focus."),
                Triple("Travel Widescreen Film", "HORIZONS", "Teal & amber coastal color grade with sweeping horizontal pan."),
                Triple("Quarterly Deck Video", "Q4 RESULTS", "Clean emerald studio gradient with structured metric headlines."),
                Triple("Documentary Wide Interview", "IN THE FIELD", "Max crowd suppression with warm documentary title placement.")
            )
        ),
        // 16. Square Social 1:1 (10)
        CategoryBlueprint(
            category = "Square Feed 1:1",
            defaultAspect = AspectRatioPreset.SQUARE_1_1,
            defaultDurationSec = 10,
            colorIds = listOf("social_viral_punch", "product_luxury_dark", "warm_terracotta", "edits_studio_teal"),
            motionIds = listOf("SPRING_POP", "ZOOM_IN_FOCUS", "PULSE_SPOTLIGHT", "KEN_BURNS"),
            subtitleIds = listOf("hormozi", "glass_pill", "gold_luxe", "glitch_cyan"),
            transitions = listOf("whip_pan", "zoom_in", "flash", "cross_dissolve"),
            palettes = listOf(0xFF60A5FAL to 0xFF0E131FL, 0xFFFFD166L to 0xFF1A150DL, 0xFF2DD4BFL to 0xFF091B1EL, 0xFFF472B6L to 0xFF220E1AL),
            tagsPool = listOf("1:1", "Square", "Carousel", "Feed"),
            items = listOf(
                Triple("Square Carousel Hook", "STOP SCROLLING", "Bold centered square framing built for LinkedIn & IG feeds."),
                Triple("Product Drop 1:1", "NEW ARRIVAL", "Luxury obsidian backdrop with spring-pop badge and spotlight."),
                Triple("Founder Quote Card", "BUILD IN PUBLIC", "Editorial square framing with clean glass-pill caption bar."),
                Triple("App Feature Square Demo", "TAP TO TRY", "Centered screen recording over ocean glass 1:1 backdrop."),
                Triple("Podcast Audiogram Square", "LISTEN NOW", "Crisp vocal isolation with energetic word-by-word captions."),
                Triple("Tutorial Step-by-Step 1:1", "3 QUICK STEPS", "Clean instructional spacing leaving room for UI headers."),
                Triple("Sale Promo Banner", "LIMITED OFFER", "High-impact flash transition with kinetic price callout."),
                Triple("Minimal Brand Loop", "STUDIO DROP", "Smooth scale pullback over charcoal canvas gradient."),
                Triple("Album Track Teaser", "OUT FRIDAY", "Beat-synced pulse spotlight with bold neon typography."),
                Triple("Comparison Split 1:1", "BEFORE VS AFTER", "Balanced square staging with snappy horizontal whip swap.")
            )
        ),
        // 17. Classic Editorial 4:3 (8)
        CategoryBlueprint(
            category = "Editorial 4:3",
            defaultAspect = AspectRatioPreset.LANDSCAPE_4_3,
            defaultDurationSec = 12,
            colorIds = listOf("film_fuji_pastel", "film_kodak_gold", "bw_silver_gelatin", "cinematic_teal_amber"),
            motionIds = listOf("KEN_BURNS", "TILT_FLOAT", "ZOOM_OUT_REVEAL", "PAN_LEFT"),
            subtitleIds = listOf("editorial_serif", "cinema_sub", "minimal", "sunset_glow"),
            transitions = listOf("cross_dissolve", "slide_right", "zoom_in", "cross_dissolve"),
            palettes = listOf(0xFFE6C79CL to 0xFF2B2118L, 0xFF94A3B8L to 0xFF0F172AL, 0xFFFCA5A5L to 0xFF271316L, 0xFF6EE7B7L to 0xFF0A2018L),
            tagsPool = listOf("4:3", "Editorial", "Archive", "Slideshow"),
            items = listOf(
                Triple("Academy Classic 4:3", "ARCHIVE 04", "Timeless 4:3 aspect ratio with soft serif title card."),
                Triple("iPad Screen Showcase", "TABLET DEMO", "Clean 4:3 screen demo framing over warm sand studio gradient."),
                Triple("Super 8 Family Tape", "HOME MOVIES", "Kodak Portra warmth paired with gentle organic drift."),
                Triple("Photo Exhibition Reel", "CURATED", "Balanced 4:3 gallery framing with airy minimal captions."),
                Triple("Retro Broadcast Cut", "ON AIR", "Classic monochrome gelatin grain with sharp title lower-third."),
                Triple("Design Portfolio Deck", "CASE STUDY", "Tactile 4:3 slide pacing with smooth horizontal transitions."),
                Triple("Coffee Table Lookbook", "ISSUE 09", "Warm sunlit film shadows with poised editorial typography."),
                Triple("Classic Studio Portrait", "ATELIER", "Luminous midtones framed for medium-format 4:3 clips.")
            )
        ),
        // 18. Portrait Feed 3:4 (8)
        CategoryBlueprint(
            category = "Portrait 3:4",
            defaultAspect = AspectRatioPreset.PORTRAIT_3_4,
            defaultDurationSec = 10,
            colorIds = listOf("portrait_luminous", "warm_terracotta", "social_viral_punch", "moody_obsidian"),
            motionIds = listOf("ZOOM_IN_FOCUS", "SPRING_POP", "KEN_BURNS", "TILT_FLOAT"),
            subtitleIds = listOf("lavender_soft", "glass_pill", "gold_luxe", "outline_bold"),
            transitions = listOf("cross_dissolve", "slide_up", "zoom_in", "flash"),
            palettes = listOf(0xFFC4B5FDL to 0xFF1E172DL, 0xFFE2955AL to 0xFF24160EL, 0xFF38BDF8L to 0xFF0C1E33L, 0xFF2EE6A6L to 0xFF0E201BL),
            tagsPool = listOf("3:4", "Portrait", "Instagram", "Fashion"),
            items = listOf(
                Triple("IG Feed Portrait 3:4", "NEW POST", "Taller 3:4 feed ratio maximizing vertical screen real estate."),
                Triple("Outfit Check 3:4", "FIT CHECK", "Luminous portrait tones with floating lavender caption pill."),
                Triple("Mobile App Feature 3:4", "CLEAN UI", "Framed portrait screen demo with crisp rounded corners."),
                Triple("Cafe Morning Aesthetic", "MORNING RITUAL", "Soft warm terracotta grade with calm slow push-in."),
                Triple("Skincare Texture Macro", "GLOW ROUTINE", "Commercial clarity zoom-in with understated cream titles."),
                Triple("Gallery Poster Frame", "EXHIBITION", "Sleek editorial margin framing with gentle tilt-float motion."),
                Triple("Weekend Vlog Mini", "48 HOURS", "Fast cut portrait story with subtle flash frame beats."),
                Triple("Creator Spotlight 3:4", "BEHIND THE SHOT", "Rich contrast grade with punchy outline subtitle accent.")
            )
        )
    )

    private val AspectRatioPreset.Companion.PORTRAIT_4_5_OR_3_4_SAFE: AspectRatioPreset
        get() = AspectRatioPreset.PORTRAIT_3_4

    val allCategories: List<String> = listOf("All") + categoryBlueprints.map { it.category }

    val allTemplates: List<MotionTemplatePreset> by lazy {
        val out = ArrayList<MotionTemplatePreset>(272)
        out.addAll(legacyFeaturedTemplates)

        categoryBlueprints.forEachIndexed { catIdx, bp ->
            val slug = bp.category.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')
            bp.items.forEachIndexed { idx, (name, headline, desc) ->
                val colorId = bp.colorIds[(idx + catIdx) % bp.colorIds.size]
                val motionId = bp.motionIds[(idx + catIdx) % bp.motionIds.size]
                val subtitleId = bp.subtitleIds[(idx + catIdx) % bp.subtitleIds.size]
                val transition = bp.transitions[(idx + catIdx) % bp.transitions.size]
                val palette = bp.palettes[idx % bp.palettes.size]
                val duration = (bp.defaultDurationSec + (idx % 4) * 2).coerceIn(5, 24)
                val tag1 = bp.tagsPool[idx % bp.tagsPool.size]
                val tag2 = bp.tagsPool[(idx + 1) % bp.tagsPool.size]
                val tag3 = motionId.replace('_', ' ').lowercase()
                    .replaceFirstChar { it.uppercase() }

                out.add(
                    MotionTemplatePreset(
                        id = "tpl_${slug}_${idx + 1}",
                        name = name,
                        category = bp.category,
                        description = desc,
                        defaultAspect = bp.defaultAspect,
                        defaultDurationSec = duration,
                        tags = listOf(tag1, tag2, tag3),
                        colorPresetId = colorId,
                        motionPresetId = motionId,
                        subtitleTemplateId = subtitleId,
                        transitionType = transition,
                        accentHex = palette.first,
                        secondaryHex = palette.second,
                        headlineSample = headline,
                        captionSample = name
                    )
                )
            }
        }
        out
    }

    fun filterTemplates(
        category: String,
        query: String,
        aspectRatio: AspectRatioPreset? = null
    ): List<MotionTemplatePreset> {
        val q = query.trim().lowercase()
        return allTemplates.filter { preset ->
            val catMatch = category == "All" || preset.category.equals(category, ignoreCase = true)
            val aspectMatch = aspectRatio == null || preset.defaultAspect == aspectRatio
            val queryMatch = q.isEmpty() ||
                preset.name.lowercase().contains(q) ||
                preset.category.lowercase().contains(q) ||
                preset.description.lowercase().contains(q) ||
                preset.headlineSample.lowercase().contains(q) ||
                preset.defaultAspect.label.lowercase().contains(q) ||
                preset.tags.any { it.lowercase().contains(q) }
            catMatch && aspectMatch && queryMatch
        }
    }

    fun pacingLabel(preset: MotionTemplatePreset): String = when {
        preset.defaultDurationSec <= 8 -> "Fast Cut"
        preset.defaultDurationSec <= 13 -> "Balanced"
        else -> "Story Paced"
    }

    fun recommendedFontPairing(preset: MotionTemplatePreset): String = when (preset.subtitleTemplateId) {
        "editorial_serif", "cinema_sub", "gold_luxe" -> "Playfair Display + Inter"
        "minimal_mono", "retro_vhs" -> "JetBrains Mono + Space Grotesk"
        "devanagari_clean" -> "Noto Sans Devanagari + Inter"
        "hormozi", "mrbeast", "crimson_hook", "outline_bold" -> "Anton + Montserrat"
        "comic_burst", "newspaper_cutout" -> "Bangers + Oswald"
        else -> "Space Grotesk + Inter"
    }

    fun describeTemplate(preset: MotionTemplatePreset): String {
        val pace = pacingLabel(preset)
        val fonts = recommendedFontPairing(preset)
        return "${preset.defaultAspect.label} • ${preset.defaultDurationSec}s • $pace • $fonts"
    }
}

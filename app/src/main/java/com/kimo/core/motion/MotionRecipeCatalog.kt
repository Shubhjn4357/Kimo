package com.kimo.core.motion

/**
 * Categorized catalog of 60 standalone named motion graphics recipes across
 * Kinetic Text & Subtitles (14), 2.5D & Camera Motion (16), UI & Device Mockups (14),
 * and Data, Math & Audio Graphics (16).
 */
enum class MotionRecipeCategory(val label: String) {
    KINETIC_TEXT("Kinetic Text"),
    CAMERA_25D("2.5D Camera"),
    UI_MOCKUPS("UI Mockups"),
    DATA_MATH_AUDIO("Data & Audio")
}

data class MotionRecipeSpec(
    val id: String,
    val index: Int,
    val name: String,
    val category: MotionRecipeCategory,
    val subtitle: String,
    val badge: String,
    val defaultIntensity: Float = 0.85f,
    val defaultSpeed: Float = 1.0f,
    val primaryHex: Long = 0xFF38BDF8L,
    val secondaryHex: Long = 0xFFA855F7L
)

object MotionRecipeCatalog {

    val allRecipes: List<MotionRecipeSpec> = listOf(
        // 1–14: Kinetic Text & Subtitles
        MotionRecipeSpec("recipe_01_kinetic_slam", 1, "Kinetic Slam", MotionRecipeCategory.KINETIC_TEXT, "Heavy scale drop + settle", "Slam", 0.90f, 1.0f, 0xFFF97316L, 0xFFFACC15L),
        MotionRecipeSpec("recipe_02_typewriter_pulse", 2, "Typewriter Pulse", MotionRecipeCategory.KINETIC_TEXT, "Crisp progressive reveal", "Type", 0.85f, 1.0f, 0xFF38BDF8L, 0xFFE2E8F0L),
        MotionRecipeSpec("recipe_03_karaoke_highlighter", 3, "Highlighter Sweep", MotionRecipeCategory.KINETIC_TEXT, "Marker bar sweep under text", "Mark", 0.85f, 1.0f, 0xFFFACC15L, 0xFF22C55EL),
        MotionRecipeSpec("recipe_04_elastic_drop", 4, "Elastic Drop", MotionRecipeCategory.KINETIC_TEXT, "Spring drop bounce settle", "Spring", 0.88f, 1.0f, 0xFFA855F7L, 0xFFEC4899L),
        MotionRecipeSpec("recipe_05_split_curtain_reveal", 5, "Split Curtain", MotionRecipeCategory.KINETIC_TEXT, "Center-out curtain mask", "Mask", 0.80f, 1.0f, 0xFF2DD4BFL, 0xFF0EA5E9L),
        MotionRecipeSpec("recipe_06_glitch_scramble", 6, "Glitch Scramble", MotionRecipeCategory.KINETIC_TEXT, "Chromatic jitter snap", "Glitch", 0.82f, 1.25f, 0xFFEC4899L, 0xFF22D3EEL),
        MotionRecipeSpec("recipe_07_arch_marquee", 7, "Arch Marquee", MotionRecipeCategory.KINETIC_TEXT, "Continuous lateral ribbon drift", "Loop", 0.78f, 1.0f, 0xFFF59E0BL, 0xFFEF4444L),
        MotionRecipeSpec("recipe_08_underline_swipe", 8, "Underline Swipe", MotionRecipeCategory.KINETIC_TEXT, "Animated accent underline", "Line", 0.85f, 1.0f, 0xFF3B82F6L, 0xFF38BDF8L),
        MotionRecipeSpec("recipe_09_staggered_stack", 9, "Stagger Stack", MotionRecipeCategory.KINETIC_TEXT, "Rhythmic stairstep rise", "Step", 0.85f, 1.0f, 0xFF10B981L, 0xFF34D399L),
        MotionRecipeSpec("recipe_10_box_wipe_headline", 10, "Box Wipe Title", MotionRecipeCategory.KINETIC_TEXT, "Editorial solid plate wipe", "Wipe", 0.90f, 1.0f, 0xFFFFFFFFL, 0xFF38BDF8L),
        MotionRecipeSpec("recipe_11_editorial_spread", 11, "Editorial Spread", MotionRecipeCategory.KINETIC_TEXT, "Tracking expand + fade", "Serif", 0.75f, 0.90f, 0xFFE2E8F0L, 0xFF94A3B8L),
        MotionRecipeSpec("recipe_12_neon_flicker", 12, "Neon Flicker", MotionRecipeCategory.KINETIC_TEXT, "Electric tube ignition glow", "Glow", 0.90f, 1.2f, 0xFF22D3EEL, 0xFFC084FCL),
        MotionRecipeSpec("recipe_13_pill_badge_pop", 13, "Pill Badge Pop", MotionRecipeCategory.KINETIC_TEXT, "Overshoot pill callout", "Badge", 0.88f, 1.0f, 0xFF6366F1L, 0xFF38BDF8L),
        MotionRecipeSpec("recipe_14_whisper_blur_in", 14, "Whisper Focus", MotionRecipeCategory.KINETIC_TEXT, "Rack defocus clear dissolve", "Soft", 0.80f, 0.95f, 0xFFCBD5E1L, 0xFF38BDF8L),

        // 15–30: 2.5D & Camera Motion
        MotionRecipeSpec("recipe_15_dolly_push_in", 15, "Dolly Push In", MotionRecipeCategory.CAMERA_25D, "Smooth optical forward push", "Dolly", 0.85f, 1.0f, 0xFF0EA5E9L, 0xFF6366F1L),
        MotionRecipeSpec("recipe_16_dolly_pull_out", 16, "Dolly Pull Out", MotionRecipeCategory.CAMERA_25D, "Wide reveal pullback", "Pull", 0.85f, 1.0f, 0xFF38BDF8L, 0xFF0284C7L),
        MotionRecipeSpec("recipe_17_whip_pan_left", 17, "Whip Pan Left", MotionRecipeCategory.CAMERA_25D, "High-velocity lateral whip", "Whip", 0.92f, 1.15f, 0xFFF43F5EL, 0xFFFB923CL),
        MotionRecipeSpec("recipe_18_whip_pan_right", 18, "Whip Pan Right", MotionRecipeCategory.CAMERA_25D, "Snappy right whip pan", "Whip", 0.92f, 1.15f, 0xFFFB923CL, 0xFFF43F5EL),
        MotionRecipeSpec("recipe_19_orbit_tilt_25d", 19, "2.5D Orbit Tilt", MotionRecipeCategory.CAMERA_25D, "Parallax depth arc drift", "2.5D", 0.82f, 1.0f, 0xFF8B5CF6L, 0xFF38BDF8L),
        MotionRecipeSpec("recipe_20_handheld_breathe", 20, "Handheld Breathe", MotionRecipeCategory.CAMERA_25D, "Organic micro-float rig", "Rig", 0.72f, 1.0f, 0xFF2DD4BFL, 0xFF14B8A6L),
        MotionRecipeSpec("recipe_21_crash_zoom", 21, "Crash Zoom", MotionRecipeCategory.CAMERA_25D, "Punchy exponential zoom burst", "Punch", 0.95f, 1.25f, 0xFFEF4444L, 0xFFFACC15L),
        MotionRecipeSpec("recipe_22_dutch_cant", 22, "Dutch Horizon Tilt", MotionRecipeCategory.CAMERA_25D, "Cinema diagonal cant sweep", "Tilt", 0.80f, 1.0f, 0xFFF59E0BL, 0xFFEC4899L),
        MotionRecipeSpec("recipe_23_vertigo_zolly", 23, "Vertigo Zolly", MotionRecipeCategory.CAMERA_25D, "Hitchcock push-pull warp", "Zolly", 0.88f, 1.0f, 0xFF6366F1L, 0xFFEC4899L),
        MotionRecipeSpec("recipe_24_crane_rise", 24, "Crane Rise", MotionRecipeCategory.CAMERA_25D, "Ascending jib elevation", "Crane", 0.85f, 1.0f, 0xFF10B981L, 0xFF38BDF8L),
        MotionRecipeSpec("recipe_25_crane_drop", 25, "Crane Descend", MotionRecipeCategory.CAMERA_25D, "Descending jib reveal", "Drop", 0.85f, 1.0f, 0xFF0EA5E9L, 0xFF22C55EL),
        MotionRecipeSpec("recipe_26_parallax_deck", 26, "Parallax Deck", MotionRecipeCategory.CAMERA_25D, "Multi-plane grid depth slide", "Depth", 0.84f, 1.0f, 0xFFA855F7L, 0xFF38BDF8L),
        MotionRecipeSpec("recipe_27_shutter_snap_shake", 27, "Impact Shake", MotionRecipeCategory.CAMERA_25D, "Damped impact camera shake", "Shake", 0.90f, 1.3f, 0xFFF97316L, 0xFFEF4444L),
        MotionRecipeSpec("recipe_28_rack_focus_glide", 28, "Rack Focus", MotionRecipeCategory.CAMERA_25D, "Lens defocus pull into crisp", "Lens", 0.85f, 1.0f, 0xFFE2E8F0L, 0xFF38BDF8L),
        MotionRecipeSpec("recipe_29_cinema_roll_360", 29, "Horizon Barrel", MotionRecipeCategory.CAMERA_25D, "Smooth FPV horizon sweep", "FPV", 0.86f, 1.0f, 0xFF06B6D4L, 0xFF8B5CF6L),
        MotionRecipeSpec("recipe_30_viewfinder_lock", 30, "Viewfinder Lock", MotionRecipeCategory.CAMERA_25D, "Rec HUD brackets + micro track", "HUD", 0.85f, 1.0f, 0xFFEF4444L, 0xFFFFFFFFL),

        // 31–44: UI & Device Mockups
        MotionRecipeSpec("recipe_31_phone_bezel_frame", 31, "Phone Frame", MotionRecipeCategory.UI_MOCKUPS, "Sleek rounded device frame", "Phone", 0.85f, 1.0f, 0xFF94A3B8L, 0xFF38BDF8L),
        MotionRecipeSpec("recipe_32_browser_window_chrome", 32, "Browser Window", MotionRecipeCategory.UI_MOCKUPS, "Glass desktop tab header", "Web", 0.85f, 1.0f, 0xFF64748BL, 0xFF22C55EL),
        MotionRecipeSpec("recipe_33_notification_banner", 33, "Push Banner", MotionRecipeCategory.UI_MOCKUPS, "Dynamic top toast drop-in", "Alert", 0.88f, 1.0f, 0xFF38BDF8L, 0xFF0F172AL),
        MotionRecipeSpec("recipe_34_chat_bubble_reply", 34, "Chat Bubble", MotionRecipeCategory.UI_MOCKUPS, "Spring reply pill pop-up", "Chat", 0.85f, 1.0f, 0xFF22C55EL, 0xFF38BDF8L),
        MotionRecipeSpec("recipe_35_reels_hud_chrome", 35, "Social Chrome", MotionRecipeCategory.UI_MOCKUPS, "Creator feed engagement rails", "Social", 0.82f, 1.0f, 0xFFEC4899L, 0xFFF43F5EL),
        MotionRecipeSpec("recipe_36_spotlight_cursor", 36, "Cursor Click", MotionRecipeCategory.UI_MOCKUPS, "Pointer ripple + focus ring", "Click", 0.88f, 1.0f, 0xFFFFFFFFL, 0xFF38BDF8L),
        MotionRecipeSpec("recipe_37_lower_third_glass", 37, "Glass Lower 3rd", MotionRecipeCategory.UI_MOCKUPS, "Frosted creator name strap", "Card", 0.85f, 1.0f, 0xFF38BDF8L, 0xFFA855F7L),
        MotionRecipeSpec("recipe_38_search_bar_reveal", 38, "Search Pill", MotionRecipeCategory.UI_MOCKUPS, "Query capsule expand reveal", "Search", 0.85f, 1.0f, 0xFFE2E8F0L, 0xFF38BDF8L),
        MotionRecipeSpec("recipe_39_split_compare_wiper", 39, "Before / After", MotionRecipeCategory.UI_MOCKUPS, "Sliding comparison divider", "Split", 0.85f, 1.0f, 0xFFFFFFFFL, 0xFF38BDF8L),
        MotionRecipeSpec("recipe_40_live_badge_pulse", 40, "Live Tag", MotionRecipeCategory.UI_MOCKUPS, "Pulsing broadcast indicator", "Live", 0.90f, 1.1f, 0xFFEF4444L, 0xFFFFFFFFL),
        MotionRecipeSpec("recipe_41_chapter_progress_bar", 41, "Chapter Bar", MotionRecipeCategory.UI_MOCKUPS, "Clean top story scrubber", "Story", 0.85f, 1.0f, 0xFF38BDF8L, 0xFFE2E8F0L),
        MotionRecipeSpec("recipe_42_tag_chip_carousel", 42, "Topic Chip", MotionRecipeCategory.UI_MOCKUPS, "Floating tag pill callout", "Tag", 0.82f, 1.0f, 0xFF6366F1L, 0xFF38BDF8L),
        MotionRecipeSpec("recipe_43_pip_floating_card", 43, "Floating Card", MotionRecipeCategory.UI_MOCKUPS, "Rounded picture-in-picture tilt", "PiP", 0.85f, 1.0f, 0xFFA855F7L, 0xFF22D3EEL),
        MotionRecipeSpec("recipe_44_app_dock_bounce", 44, "Dock Bounce", MotionRecipeCategory.UI_MOCKUPS, "macOS-style launch settle", "Dock", 0.88f, 1.0f, 0xFF38BDF8L, 0xFF10B981L),

        // 45–60: Data, Math & Audio Graphics
        MotionRecipeSpec("recipe_45_audio_eq_16band", 45, "16-Band EQ", MotionRecipeCategory.DATA_MATH_AUDIO, "Harmonic stereo spectrum bars", "EQ", 0.90f, 1.1f, 0xFF22D3EEL, 0xFFA855F7L),
        MotionRecipeSpec("recipe_46_waveform_ribbon", 46, "Voice Waveform", MotionRecipeCategory.DATA_MATH_AUDIO, "Dual-phase audio ribbon", "Wave", 0.85f, 1.0f, 0xFF38BDF8L, 0xFF2DD4BFL),
        MotionRecipeSpec("recipe_47_radial_progress_ring", 47, "Progress Ring", MotionRecipeCategory.DATA_MATH_AUDIO, "Sweeping circular metric arc", "Ring", 0.85f, 1.0f, 0xFF22C55EL, 0xFF38BDF8L),
        MotionRecipeSpec("recipe_48_kpi_bar_chart", 48, "KPI Bar Growth", MotionRecipeCategory.DATA_MATH_AUDIO, "Animated vertical stat bars", "Chart", 0.85f, 1.0f, 0xFF38BDF8L, 0xFF6366F1L),
        MotionRecipeSpec("recipe_49_spline_trend_line", 49, "Trend Line", MotionRecipeCategory.DATA_MATH_AUDIO, "Bezier data trajectory trace", "Trend", 0.85f, 1.0f, 0xFF10B981L, 0xFF22D3EEL),
        MotionRecipeSpec("recipe_50_vinyl_beat_disc", 50, "Vinyl Beat Disc", MotionRecipeCategory.DATA_MATH_AUDIO, "Spinning groove + BPM pulse", "BPM", 0.88f, 1.0f, 0xFFF59E0BL, 0xFFEC4899L),
        MotionRecipeSpec("recipe_51_sine_oscilloscope", 51, "Oscilloscope", MotionRecipeCategory.DATA_MATH_AUDIO, "Phase-locked dual sine wave", "Math", 0.85f, 1.0f, 0xFF22D3EEL, 0xFF38BDF8L),
        MotionRecipeSpec("recipe_52_fibonacci_radar", 52, "Radar Sweep", MotionRecipeCategory.DATA_MATH_AUDIO, "Orbital sonar sweep rings", "Sonar", 0.85f, 1.0f, 0xFF14B8A6L, 0xFF38BDF8L),
        MotionRecipeSpec("recipe_53_bpm_metronome_tick", 53, "Beat Flash Grid", MotionRecipeCategory.DATA_MATH_AUDIO, "Beat-synced corner pulse", "Beat", 0.90f, 1.2f, 0xFFEC4899L, 0xFFFACC15L),
        MotionRecipeSpec("recipe_54_timecode_telemetry", 54, "Timecode HUD", MotionRecipeCategory.DATA_MATH_AUDIO, "Studio SMPTE telemetry frame", "TC", 0.80f, 1.0f, 0xFF94A3B8L, 0xFF38BDF8L),
        MotionRecipeSpec("recipe_55_golden_grid_guides", 55, "Golden Ratio", MotionRecipeCategory.DATA_MATH_AUDIO, "Animated rule-of-thirds overlay", "Grid", 0.78f, 1.0f, 0xFFFACC15L, 0xFFFFFFFFL),
        MotionRecipeSpec("recipe_56_bass_shock_ring", 56, "Bass Shockwave", MotionRecipeCategory.DATA_MATH_AUDIO, "Expanding radial beat ripple", "Bass", 0.92f, 1.15f, 0xFFA855F7L, 0xFFEC4899L),
        MotionRecipeSpec("recipe_57_matrix_dot_pulse", 57, "Dot Matrix", MotionRecipeCategory.DATA_MATH_AUDIO, "Harmonic LED dot grid", "Dots", 0.82f, 1.0f, 0xFF38BDF8L, 0xFF22C55EL),
        MotionRecipeSpec("recipe_58_frequency_VU_meter", 58, "Stereo VU Meter", MotionRecipeCategory.DATA_MATH_AUDIO, "Peak-hold L/R decibel meter", "VU", 0.86f, 1.05f, 0xFF22C55EL, 0xFFF59E0BL),
        MotionRecipeSpec("recipe_59_spiral_orbit_nodes", 59, "Orbital Nodes", MotionRecipeCategory.DATA_MATH_AUDIO, "Math vector constellation", "Orbit", 0.84f, 1.0f, 0xFF6366F1L, 0xFF22D3EEL),
        MotionRecipeSpec("recipe_60_cinematic_countdown", 60, "Film Leader", MotionRecipeCategory.DATA_MATH_AUDIO, "Aperture sweep + cue ring", "Cue", 0.88f, 1.0f, 0xFFE2E8F0L, 0xFFF97316L)
    )

    private val byId = allRecipes.associateBy { it.id }

    fun findById(id: String?): MotionRecipeSpec? = id?.let { byId[it] }

    fun byCategory(category: MotionRecipeCategory?): List<MotionRecipeSpec> =
        if (category == null) allRecipes else allRecipes.filter { it.category == category }
}

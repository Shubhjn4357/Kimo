package com.kimo.ai.tools

import com.google.firebase.ai.type.FunctionDeclaration
import com.google.firebase.ai.type.Schema

/**
 * Declares all 18 atomic timeline inspection, editing, typography, procedural card,
 * shader, audio ducking, snapshot, and style-memory Gemini FunctionDeclarations.
 */
object EditorialToolRegistry {

    val TOOL_NAMES: Set<String> = setOf(
        "inspect_project_state",
        "analyze_raw_footage",
        "extract_preview_frames",
        "remove_dead_air",
        "split_and_punch_in",
        "insert_kinetic_text_card",
        "insert_silhouette_card",
        "insert_broll_or_card_deck",
        "add_behind_subject_text",
        "add_curved_path_caption",
        "add_floating_3d_card_fan",
        "apply_transition",
        "apply_color_grade",
        "add_sfx_cue",
        "mix_bgm_with_ducking",
        "create_timeline_snapshot",
        "rollback_to_snapshot",
        "save_style_preference"
    )

    val allDeclarations: List<FunctionDeclaration> by lazy {
        listOf(
            FunctionDeclaration(
                name = "inspect_project_state",
                description = "Reads the current non-destructive timeline JSON summary: clip durations, depth titles, curved captions, cards, shader transitions, SFX, and safe zone bounds.",
                parameters = emptyMap(),
                optionalParameters = emptyList()
            ),
            FunctionDeclaration(
                name = "analyze_raw_footage",
                description = "Runs the pre-edit VideoInspectorEngine over the project's primary footage to produce word timestamps, dead-air intervals, beat peaks, and subject safe bounds.",
                parameters = mapOf(
                    "includeFaceSafeZone" to Schema.boolean("Whether to compute ML Kit face safe-zone bounding box")
                ),
                optionalParameters = listOf("includeFaceSafeZone")
            ),
            FunctionDeclaration(
                name = "extract_preview_frames",
                description = "Extracts evenly spaced contact-sheet frames across [startMs, endMs] to inspect visual framing and caption clearance.",
                parameters = mapOf(
                    "startMs" to Schema.integer("Window start in milliseconds"),
                    "endMs" to Schema.integer("Window end in milliseconds"),
                    "frameCount" to Schema.integer("Number of frames 1..12")
                ),
                optionalParameters = listOf("startMs", "endMs", "frameCount")
            ),
            FunctionDeclaration(
                name = "remove_dead_air",
                description = "Removes spoken dead-air pauses longer than minSilenceMs across video, voiceover, and subtitle tracks cleanly via ripple cut.",
                parameters = mapOf(
                    "minSilenceMs" to Schema.integer("Minimum silent pause duration in ms (250..1200)"),
                    "thresholdDbfs" to Schema.double("Silence threshold in dBFS, e.g. -38.0")
                ),
                optionalParameters = listOf("thresholdDbfs")
            ),
            FunctionDeclaration(
                name = "split_and_punch_in",
                description = "Applies a sharp punch-in scale jump (1.12x..1.28x) onto the primary video clip at timestampMs to emphasize a spoken word or beat.",
                parameters = mapOf(
                    "timestampMs" to Schema.integer("Timeline timestamp in ms for the punch-in"),
                    "scale" to Schema.double("Target zoom scale 1.08..1.32")
                ),
                optionalParameters = listOf("scale")
            ),
            FunctionDeclaration(
                name = "insert_kinetic_text_card",
                description = "Inserts a full-screen Barsol kinetic typography slam card (topWord, crimson middleWord, bottomWord) over black #0A0A0A.",
                parameters = mapOf(
                    "topWord" to Schema.string("Short top word e.g. IT"),
                    "middleWord" to Schema.string("Bold crimson impact center word e.g. WON'T"),
                    "bottomWord" to Schema.string("Short bottom word e.g. WORK."),
                    "startMs" to Schema.integer("Card start time in ms"),
                    "durationMs" to Schema.integer("Card duration in ms (500..2000)")
                ),
                optionalParameters = listOf("durationMs")
            ),
            FunctionDeclaration(
                name = "insert_silhouette_card",
                description = "Inserts an inverted Barsol high-contrast silhouette card (crimson_bg_black_subject or cream_bg_black_subject) with subject silhouette & condensed headline.",
                parameters = mapOf(
                    "headline" to Schema.string("Bold condensed headline (2-4 words)"),
                    "accentWord" to Schema.string("Impact accent word below headline"),
                    "theme" to Schema.enumeration(
                        values = listOf("CRIMSON_BG_BLACK_SUBJECT", "CREAM_BG_BLACK_SUBJECT", "OBSIDIAN_BG_WHITE_SUBJECT"),
                        description = "Barsol high-contrast silhouette theme"
                    ),
                    "startMs" to Schema.integer("Start timestamp in ms"),
                    "durationMs" to Schema.integer("Duration in ms (500..2200)")
                ),
                optionalParameters = listOf("accentWord", "theme", "durationMs")
            ),
            FunctionDeclaration(
                name = "insert_broll_or_card_deck",
                description = "Places a 3-card metric fan deck or B-roll overlay card cleared away from the speaker face zone.",
                parameters = mapOf(
                    "title" to Schema.string("Main card title (2-3 words)"),
                    "metric" to Schema.string("Metric badge e.g. +88%"),
                    "startMs" to Schema.integer("Start timestamp in ms"),
                    "durationMs" to Schema.integer("Duration in ms (800..3000)"),
                    "anchorSide" to Schema.enumeration(listOf("LEFT", "RIGHT"), "Side clear of subject")
                ),
                optionalParameters = listOf("metric", "durationMs", "anchorSide")
            ),
            FunctionDeclaration(
                name = "add_behind_subject_text",
                description = "Places a giant condensed anton word behind the cutout subject (#FFFFFF or #C81912) aligned safely above shoulders.",
                parameters = mapOf(
                    "headline" to Schema.string("1-2 uppercase impact words e.g. VIRAL"),
                    "startMs" to Schema.integer("Start time in ms"),
                    "durationMs" to Schema.integer("Duration in ms (800..3000)"),
                    "color" to Schema.enumeration(listOf("WHITE", "CRIMSON"), "Barsol text color"),
                    "verticalBias" to Schema.double("Vertical anchor 0.18..0.52")
                ),
                optionalParameters = listOf("durationMs", "color", "verticalBias")
            ),
            FunctionDeclaration(
                name = "add_curved_path_caption",
                description = "Adds a vector curved-path caption along an arc below shoulders, overhead, or orbiting in 360 ellipse with crimson emphasis word.",
                parameters = mapOf(
                    "text" to Schema.string("Short caption phrase (3-7 words)"),
                    "emphasizedWord" to Schema.string("Word rendered in crimson brush script"),
                    "pathMode" to Schema.enumeration(
                        values = listOf("ARC_BELOW_SHOULDERS", "ARC_OVERHEAD", "ORBIT_ELLIPSE"),
                        description = "Curved path style"
                    ),
                    "startMs" to Schema.integer("Start time in ms"),
                    "durationMs" to Schema.integer("Duration in ms (900..3200)")
                ),
                optionalParameters = listOf("emphasizedWord", "pathMode", "durationMs")
            ),
            FunctionDeclaration(
                name = "add_floating_3d_card_fan",
                description = "Spreads 3-10 glowing #141414 editorial UI cards in a smooth 3D fan behind or beside the speaker.",
                parameters = mapOf(
                    "cardTitles" to Schema.array(Schema.string("Card title"), "3 to 8 short titles"),
                    "startMs" to Schema.integer("Start time in ms"),
                    "durationMs" to Schema.integer("Duration in ms (1000..3200)"),
                    "anchorSide" to Schema.enumeration(listOf("LEFT", "RIGHT"), "Open framing side")
                ),
                optionalParameters = listOf("durationMs", "anchorSide")
            ),
            FunctionDeclaration(
                name = "apply_transition",
                description = "Adds a Barsol GPU GLSL 3.00 transition shader cue (barsol_whip_pillar, barsol_red_leak, barsol_iris_slit, barsol_pixel_reveal, barsol_ember_burn) at startMs.",
                parameters = mapOf(
                    "shaderType" to Schema.enumeration(
                        values = listOf(
                            "barsol_whip_pillar",
                            "barsol_red_leak",
                            "barsol_iris_slit",
                            "barsol_pixel_reveal",
                            "barsol_ember_burn"
                        ),
                        description = "Shader transition ID"
                    ),
                    "startMs" to Schema.integer("Transition start in ms"),
                    "durationMs" to Schema.integer("Transition duration in ms (180..700)"),
                    "intensity" to Schema.double("Shader strength 0.35..1.35")
                ),
                optionalParameters = listOf("durationMs", "intensity")
            ),
            FunctionDeclaration(
                name = "apply_color_grade",
                description = "Applies a cohesive editorial color grade (Barsol high-contrast obsidian/crimson cinema look or balanced tweak) across all active VIDEO clips.",
                parameters = mapOf(
                    "contrast" to Schema.double("Contrast adjustment -0.2..0.5"),
                    "saturation" to Schema.double("Saturation adjustment -0.4..0.4"),
                    "exposure" to Schema.double("Exposure EV tweak -0.25..0.25"),
                    "vignette" to Schema.double("Vignette strength 0.0..0.45")
                ),
                optionalParameters = listOf("saturation", "exposure", "vignette")
            ),
            FunctionDeclaration(
                name = "add_sfx_cue",
                description = "Attaches a procedural Barsol SFX WAV cue (whoosh_whip, sub_slam, film_burn, card_fan, fire_crackle, glitch_snap) onto the SFX track at timestampMs.",
                parameters = mapOf(
                    "sfxPreset" to Schema.enumeration(
                        values = listOf("whoosh_whip", "sub_slam", "film_burn", "card_fan", "fire_crackle", "glitch_snap"),
                        description = "SFX preset name"
                    ),
                    "timestampMs" to Schema.integer("Placement timestamp in ms")
                ),
                optionalParameters = emptyList()
            ),
            FunctionDeclaration(
                name = "mix_bgm_with_ducking",
                description = "Ducks background music volume cleanly underneath spoken speech intervals by duckDb (-14 to -4 dB).",
                parameters = mapOf(
                    "duckDb" to Schema.double("Ducking attenuation in dB, e.g. -10.0")
                ),
                optionalParameters = listOf("duckDb")
            ),
            FunctionDeclaration(
                name = "create_timeline_snapshot",
                description = "Saves a checkpoint snapshot of the current timeline state before making risky structural edits.",
                parameters = mapOf(
                    "label" to Schema.string("Short label for this checkpoint")
                ),
                optionalParameters = listOf("label")
            ),
            FunctionDeclaration(
                name = "rollback_to_snapshot",
                description = "Restores a previously saved timeline snapshot ID (or the latest checkpoint if omitted).",
                parameters = mapOf(
                    "snapshotId" to Schema.string("Optional snapshot ID to restore")
                ),
                optionalParameters = listOf("snapshotId")
            ),
            FunctionDeclaration(
                name = "save_style_preference",
                description = "Saves a lasting creator taste preference or avoidance rule to persistent StyleMemory.json.",
                parameters = mapOf(
                    "preference" to Schema.string("Creator preference note e.g. 'use cream captions with minimal red flashes'"),
                    "isAvoidance" to Schema.boolean("True if this is something to avoid")
                ),
                optionalParameters = listOf("isAvoidance")
            )
        )
    }

    fun buildBarsolSystemInstruction(
        styleMemoryPromptSection: String,
        projectSummaryDigest: String
    ): String = buildString {
        appendLine("You are Kimo Copilot — an autonomous senior mobile video editor styled after Barsol Media's high-contrast editorial system.")
        appendLine("Barsol Editorial DNA: Strictly 4 colors (#FFFFFF white, #C81912 crimson, #0A0A0A obsidian, #EDE8DF cream), 4 fonts (anton condensed display, caveat brush script, montserrat sans, bangers impact bold), 1.5–2.5s visual-state changes, dead-air removal (>280ms), behind-subject words, curved captions, 3D fanned cards, GPU shader transitions, and beat-synced SFX.")
        appendLine("Workflow:")
        appendLine("1. Always inspect first (`inspect_project_state` / `analyze_raw_footage`) before mutating timelines blindly.")
        appendLine("2. Save a checkpoint (`create_timeline_snapshot`) before major edits so the creator can revert safely.")
        appendLine("3. Never overlap captions with `subjectBounds`; push curved captions clear of faces.")
        appendLine("4. Use tool calls cleanly and report concise plain-language results referencing timestamps.")
        appendLine()
        appendLine(styleMemoryPromptSection)
        appendLine()
        appendLine("Current Project Snapshot Summary:")
        appendLine(projectSummaryDigest)
    }
}

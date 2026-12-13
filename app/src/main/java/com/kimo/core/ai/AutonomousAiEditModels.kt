package com.kimo.core.ai

import com.kimo.core.motion.MotionPresetId
import kotlinx.serialization.Serializable

enum class AiAutoEditVibe(
    val label: String,
    val description: String,
    val defaultMusicMood: String,
    val defaultCaptionStyle: String,
    val colorLookLabel: String,
    val fxLabel: String,
    val pacingLabel: String,
    val sampleHookText: String,
    val sampleCaptionLine: String
) {
    VIRAL_REEL(
        label = "Viral Reel",
        description = "Fast cuts, zoom punch-ins, kinetic hooks, upbeat SFX & GIPHY/GIF reactions",
        defaultMusicMood = "UPBEAT",
        defaultCaptionStyle = "hormozi",
        colorLookLabel = "Punchy Vivid",
        fxLabel = "Zoom Punch",
        pacingLabel = "Fast Cuts",
        sampleHookText = "WAIT FOR IT",
        sampleCaptionLine = "THIS CHANGED EVERYTHING"
    ),
    CINEMATIC_VLOG(
        label = "Cinematic Vlog",
        description = "Film color grade, halation/mist GPU FX, atmospheric music & seamless B-roll",
        defaultMusicMood = "CINEMATIC",
        defaultCaptionStyle = "minimal_cinema",
        colorLookLabel = "Fuji 400H",
        fxLabel = "Dream Mist",
        pacingLabel = "Smooth Drift",
        sampleHookText = "GOLDEN HOUR",
        sampleCaptionLine = "somewhere between dawn and dusk"
    ),
    CLEAN_EXPLAINER(
        label = "Explainer",
        description = "Silence auto-cut, voice denoise, crisp callouts & subtle lo-fi speech ducking",
        defaultMusicMood = "LOFI",
        defaultCaptionStyle = "clean_box",
        colorLookLabel = "Clean Studio",
        fxLabel = "Voice Clean",
        pacingLabel = "Zero Silence",
        sampleHookText = "3 KEY STEPS",
        sampleCaptionLine = "Step 1: Lock your framing first"
    ),
    HIGH_ENERGY_MONTAGE(
        label = "High-Energy",
        description = "Beat-synced cuts, speed ramps, whip transitions, risers & visual hits",
        defaultMusicMood = "UPBEAT",
        defaultCaptionStyle = "neon_pop",
        colorLookLabel = "Teal & Neon",
        fxLabel = "Speed Ramp",
        pacingLabel = "Beat Sync",
        sampleHookText = "DROP THE BEAT",
        sampleCaptionLine = "FULL SPEED AHEAD"
    ),
    PODCAST_CLIP(
        label = "Podcast Clip",
        description = "Dead-air trim, studio vocal clarity, speaker punch-ins & bold word highlights",
        defaultMusicMood = "LOFI",
        defaultCaptionStyle = "hormozi",
        colorLookLabel = "Warm Broadcast",
        fxLabel = "Studio Vocal",
        pacingLabel = "Speech Lock",
        sampleHookText = "HOT TAKE",
        sampleCaptionLine = "Here is the part nobody talks about"
    ),
    RETRO_FILM(
        label = "Retro 16mm",
        description = "Analog grain, warm chromatic glow, vintage serif titles & chill vinyl groove",
        defaultMusicMood = "CHILL",
        defaultCaptionStyle = "minimal_cinema",
        colorLookLabel = "Kodak 16mm",
        fxLabel = "Film Halation",
        pacingLabel = "Analog Flow",
        sampleHookText = "REC • 1998",
        sampleCaptionLine = "captured on warm 16mm stock"
    )
}

data class AiAutoEditOptions(
    val vibe: AiAutoEditVibe = AiAutoEditVibe.VIRAL_REEL,
    val autoCutSilence: Boolean = true,
    val autoCaptions: Boolean = true,
    val autoColorAndFx: Boolean = true,
    val autoMotionAndCuts: Boolean = true,
    val autoMusic: Boolean = true,
    val autoSfx: Boolean = true,
    val autoBroll: Boolean = true,
    val autoGifsAndStickers: Boolean = true,
    val autoTitles: Boolean = true,
    val customPrompt: String = ""
)

data class VideoMotionContextSegment(
    val startSec: Double,
    val endSec: Double,
    val motionIntensity: Float,
    val avgLuminance: Float,
    val subjectCenterX: Float,
    val subjectCenterY: Float,
    val isSceneCut: Boolean = false
)

data class VideoContextDigest(
    val durationSec: Double,
    val clipCount: Int,
    val avgMotionIntensity: Float,
    val avgLuminance: Float,
    val safeOverlayAnchorX: Float,
    val safeOverlayAnchorY: Float,
    val silenceGapCount: Int,
    val silenceDurationSec: Double,
    val beatTimesSec: List<Double>,
    val motionSegments: List<VideoMotionContextSegment>,
    val transcriptExcerpt: String
)

@Serializable
data class AiPunchInCue(
    val timeSec: Double = 1.5,
    val durationSec: Double = 1.6,
    val zoomScale: Double = 1.14
)

@Serializable
data class AiBrollCue(
    val timeSec: Double = 3.0,
    val durationSec: Double = 2.4,
    val searchQuery: String = "cinematic city bokeh",
    val styleMode: String = "FULL_CUTAWAY" // FULL_CUTAWAY or PIP_CORNER
)

@Serializable
data class AiGifStickerCue(
    val timeSec: Double = 2.0,
    val durationSec: Double = 1.8,
    val searchQuery: String = "fire spark",
    val preferSticker: Boolean = true,
    val anchorX: Double = 0.78,
    val anchorY: Double = 0.24
)

@Serializable
data class AiSfxCue(
    val timeSec: Double = 0.5,
    val soundQuery: String = "whoosh transition",
    val category: String = "WHOOSHES", // WHOOSHES, IMPACTS, TRANSITIONS, UI_SOUNDS, CINEMATIC
    val volume: Double = 0.65
)

@Serializable
data class AiTextCalloutCue(
    val timeSec: Double = 2.2,
    val durationSec: Double = 1.9,
    val text: String = "KEY MOMENT",
    val anchorY: Double = 0.74
)

@Serializable
data class AutonomousAiEditBlueprint(
    val summary: String = "Autonomous AI edit complete.",
    val detectedTopic: String = "Creator Video",
    val detectedMood: String = "Energetic",
    val colorPresetId: String = "cinematic_teal_amber",
    val colorIntensity: Double = 0.78,
    val cameraGpuFx: String = "NONE",
    val cameraGpuFxIntensity: Double = 0.45,
    val motionPreset: String = MotionPresetId.KEN_BURNS.name,
    val transitionType: String = "CROSS_DISSOLVE",
    val speedRampStyle: String = "NONE",
    val enableVoiceDenoise: Boolean = true,
    val captionStyleId: String = "hormozi",
    val musicMood: String = "UPBEAT",
    val musicSearchQuery: String = "upbeat modern beat",
    val musicVolume: Double = 0.28,
    val applyDepthTypography: Boolean = true,
    val depthTypography: DepthTypographySuggestion? = null,
    val punchIns: List<AiPunchInCue> = emptyList(),
    val brollCues: List<AiBrollCue> = emptyList(),
    val gifStickerCues: List<AiGifStickerCue> = emptyList(),
    val sfxCues: List<AiSfxCue> = emptyList(),
    val textCallouts: List<AiTextCalloutCue> = emptyList()
)

data class AutonomousAiEditReport(
    val summary: String,
    val detectedTopic: String,
    val detectedMood: String,
    val modelUsed: String,
    val silenceCutsTrimmed: Int = 0,
    val captionsGeneratedCount: Int = 0,
    val appliedColorPresetName: String? = null,
    val appliedCameraFxName: String? = null,
    val musicTrackTitle: String? = null,
    val musicDuckedUnderSpeech: Boolean = false,
    val sfxAddedCount: Int = 0,
    val brollAddedCount: Int = 0,
    val gifStickersAddedCount: Int = 0,
    val gifSourceLabel: String = "Open GIFs",
    val punchInsAddedCount: Int = 0,
    val textCalloutsAddedCount: Int = 0,
    val depthTitleApplied: Boolean = false
) {
    fun toCompactBadgeSummary(): String {
        val parts = mutableListOf<String>()
        if (silenceCutsTrimmed > 0) parts += "$silenceCutsTrimmed cuts"
        appliedColorPresetName?.let { parts += it }
        appliedCameraFxName?.let { parts += it }
        if (musicTrackTitle != null) parts += if (musicDuckedUnderSpeech) "Music + Ducking" else "Music"
        if (sfxAddedCount > 0) parts += "$sfxAddedCount SFX"
        if (brollAddedCount > 0) parts += "$brollAddedCount B-Roll"
        if (gifStickersAddedCount > 0) parts += "$gifStickersAddedCount $gifSourceLabel"
        if (punchInsAddedCount > 0) parts += "$punchInsAddedCount Punch-Ins"
        if (textCalloutsAddedCount > 0) parts += "$textCalloutsAddedCount Callouts"
        if (captionsGeneratedCount > 0) parts += "$captionsGeneratedCount Captions"
        return if (parts.isEmpty()) summary else parts.joinToString(" • ")
    }
}

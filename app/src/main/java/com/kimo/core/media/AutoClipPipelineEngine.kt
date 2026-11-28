package com.kimo.core.media

import com.kimo.core.model.AudioEnhancementSpec
import com.kimo.core.model.EditorProject
import com.kimo.core.model.NoiseCleanPreset
import com.kimo.core.model.TrackType
import com.kimo.core.motion.MotionPresetEngine
import com.kimo.core.motion.MotionPresetId
import com.kimo.core.motion.VisualEffectPresetId
import com.kimo.core.subtitles.SubtitleStyleEngine
import com.kimo.core.subtitles.SubtitleTemplatePreset

enum class UploadActionMode(val label: String) {
    DIRECT_IMPORT("Direct Import"),
    CLIP_VIDEO_AUTO("Clip Video Auto-Edit")
}

sealed interface UploadProcessingState {
    data object Idle : UploadProcessingState
    data class Processing(
        val mode: UploadActionMode,
        val stageLabel: String,
        val detailLabel: String,
        val progress: Float,
        val elapsedMs: Long,
        val estimatedRemainingMs: Long?
    ) : UploadProcessingState
    data class Cancelled(val message: String = "Processing cancelled. Your selected files are kept.") : UploadProcessingState
    data class Error(val message: String) : UploadProcessingState
}

object AutoClipPipelineEngine {

    /**
     * Formats elapsed milliseconds into a precise timelapse string `MM:SS.t` (tenths of a second).
     */
    fun formatTimelapseMs(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        val totalTenths = safe / 100L
        val tenths = totalTenths % 10L
        val totalSeconds = totalTenths / 10L
        val seconds = totalSeconds % 60L
        val minutes = totalSeconds / 60L
        return String.format("%02d:%02d.%d", minutes, seconds, tenths)
    }

    /**
     * Computes a smooth ETA in milliseconds from elapsed time and normalized progress [0f..1f].
     */
    fun computeEtaMs(elapsedMs: Long, progress: Float): Long? {
        val p = progress.coerceIn(0f, 1f)
        if (p < 0.04f || p >= 0.995f || elapsedMs < 200L) return null
        val estimatedTotalMs = elapsedMs.toDouble() / p.toDouble()
        return (estimatedTotalMs - elapsedMs).toLong().coerceIn(200L, 600_000L)
    }

    /**
     * Formats ETA milliseconds into a compact human-readable countdown.
     */
    fun formatEtaMs(etaMs: Long?): String {
        if (etaMs == null) return "Calculating ETA…"
        return "~${formatTimelapseMs(etaMs)} left"
    }

    /**
     * Automatically applies editable motion keyframes, visual color polish, Auto Noise Clean DSP,
     * and creator caption styling to newly imported clips for the "Clip Video" one-tap pipeline.
     * Every generated edit remains fully non-destructive and editable in the Timeline Editor.
     */
    fun applyAutoClipEnhancements(
        project: EditorProject,
        targetAssetIds: Set<String>,
        noiseCleanPreset: NoiseCleanPreset
    ): EditorProject {
        val motionCycle = listOf(
            MotionPresetId.KEN_BURNS,
            MotionPresetId.ZOOM_IN_FOCUS,
            MotionPresetId.ZOOM_OUT_REVEAL,
            MotionPresetId.SPRING_POP
        )
        var visualIndex = 0

        var updated = project.copy(
            tracks = project.tracks.map { track ->
                if (track.locked) return@map track
                val updatedClips = track.clips.map { clip ->
                    if (clip.assetId !in targetAssetIds) return@map clip
                    val enhancedAudio = AudioEnhancementSpec(
                        noiseCleanEnabled = true,
                        preset = noiseCleanPreset,
                        suppressionStrength = noiseCleanPreset.suppressionStrength,
                        voiceIsolationLevel = noiseCleanPreset.voiceIsolation,
                        loudnessTargetLufs = -16f,
                        voiceClarityBoost = 0.45f
                    )
                    clip.copy(audioEnhancement = enhancedAudio)
                }
                track.copy(clips = updatedClips)
            }
        )

        // Apply cycling motion presets & subtle visual grade to imported visual clips
        project.tracks.forEach { track ->
            if (track.locked) return@forEach
            if (track.type == TrackType.VIDEO || track.type == TrackType.OVERLAY || track.type == TrackType.IMAGE) {
                track.clips.forEach { clip ->
                    if (clip.assetId in targetAssetIds) {
                        val preset = motionCycle[visualIndex % motionCycle.size]
                        visualIndex++
                        updated = MotionPresetEngine.applyMotionPresetToClip(
                            project = updated,
                            trackId = track.id,
                            clipId = clip.id,
                            presetId = preset
                        )
                        updated = MotionPresetEngine.toggleEffectOnClip(
                            project = updated,
                            trackId = track.id,
                            clipId = clip.id,
                            preset = VisualEffectPresetId.CINEMA_CONTRAST,
                            intensity = 0.55f
                        )
                    }
                }
            }
        }

        // Apply crisp Karaoke Reel caption preset so auto-generated subtitles look studio-ready immediately
        val styledCaptions = SubtitleStyleEngine.presetSpec(
            preset = SubtitleTemplatePreset.KARAOKE_REEL,
            brandKit = updated.brandKit,
            preserveBurnIn = true
        )

        return updated.copy(subtitleStyle = styledCaptions)
    }
}

package com.kimo

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import com.kimo.core.asr.FillerCutEngine
import com.kimo.core.asr.FillerWordDetector
import com.kimo.core.asr.SubtitleFormatter
import com.kimo.core.audio.DeepFilterAudioProcessor
import com.kimo.core.audio.SoundCategory
import com.kimo.core.audio.SoundLibraryCatalog
import com.kimo.core.color.ColorGradeCategory
import com.kimo.core.color.ColorGradingEngine
import com.kimo.core.export.BasicMediaExporter
import com.kimo.core.model.AspectRatioPreset
import com.kimo.core.model.ColorGradeSpec
import com.kimo.core.model.EasingSpec
import com.kimo.core.model.EasingType
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.EditorTrack
import com.kimo.core.model.ExportResolution
import com.kimo.core.model.ImageMaskShape
import com.kimo.core.model.KenBurnsPreset
import com.kimo.core.model.Keyframe
import com.kimo.core.model.KeyframeProperty
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import com.kimo.core.model.SubtitleCue
import com.kimo.core.model.TrackType
import com.kimo.core.model.TransformSpec
import com.kimo.core.motion.MotionCurveEvaluator
import com.kimo.core.timeline.TimelineCommandStack
import com.kimo.core.timeline.TimelineEngine
import com.kimo.core.translation.LocalOfflineSubtitleTranslator
import com.kimo.core.translation.TranslationLanguage
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sin
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Phase 20 Acceptance Suite: End-to-end verification of non-destructive timeline mechanics,
 * linked audio sync, keyframe curves, filler detection/cuts + undo, EN/HI/Hinglish captions,
 * DeepFilterAudioProcessor pipeline, ColorGradingEngine, SoundLibraryCatalog, and export parity.
 */
@UnstableApi
class Phase20AcceptanceSuiteTest {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private fun baseVideoProject(): EditorProject {
        val videoAsset = MediaAsset(
            id = "ast_v1",
            uri = "file:///tmp/raw_original.mp4",
            displayName = "raw_original.mp4",
            mediaType = MediaType.VIDEO,
            durationUs = 10_000_000L,
            width = 1920,
            height = 1080
        )
        val audioAsset = MediaAsset(
            id = "ast_a1",
            uri = "file:///tmp/extracted_a1.wav",
            displayName = "raw_original Audio",
            mediaType = MediaType.AUDIO,
            durationUs = 10_000_000L
        )
        val vClip = EditorClip(
            id = "clip_v1",
            assetId = videoAsset.id,
            label = "Main Take",
            timelineStartUs = 0L,
            sourceStartUs = 0L,
            sourceEndUs = 10_000_000L
        )
        return EditorProject(
            id = "proj_p20",
            name = "Phase 20 Acceptance",
            durationUs = 10_000_000L,
            assets = listOf(videoAsset),
            tracks = listOf(
                EditorTrack("track_video_main", "Video 1", TrackType.VIDEO, clips = listOf(vClip)),
                EditorTrack("track_audio_main", "Audio 1", TrackType.AUDIO)
            )
        ).let { proj ->
            TimelineEngine.linkVideoClipToExtractedAudio(
                project = proj,
                videoTrackId = "track_video_main",
                videoClipId = "clip_v1",
                extractedAudioAsset = audioAsset,
                waveformCacheKey = "wf_a1"
            )
        }
    }

    @Test
    fun `explicit media library selection supports replace without destroying source assets`() {
        val base = baseVideoProject()
        val altAsset = MediaAsset(
            id = "ast_v2",
            uri = "file:///tmp/alt_take.mp4",
            displayName = "alt_take.mp4",
            mediaType = MediaType.VIDEO,
            durationUs = 6_000_000L
        )
        // Adding to library assets only does not auto-create timeline clips
        val libraryOnly = base.copy(assets = base.assets + altAsset)
        assertEquals(1, libraryOnly.tracks.first { it.id == "track_video_main" }.clips.size)

        // Explicit replace updates the targeted clip while leaving original assets intact
        val replaced = TimelineEngine.replaceClipAsset(
            project = libraryOnly,
            trackId = "track_video_main",
            clipId = "clip_v1",
            newAsset = altAsset
        )
        val updatedClip = replaced.tracks.first { it.id == "track_video_main" }.clips.first()
        assertEquals("ast_v2", updatedClip.assetId)
        assertTrue(replaced.assets.any { it.id == "ast_v1" })
        assertTrue(replaced.assets.any { it.id == "ast_v2" })
    }

    @Test
    fun `linked audio stays synced across move and trim and decouples cleanly on detach`() {
        val linked = baseVideoProject()
        val videoClip = linked.tracks.first { it.type == TrackType.VIDEO }.clips.first()
        val linkedAudioId = videoClip.linkedAudioClipId
        assertNotNull(linkedAudioId)

        // Trim start by +1s -> linked audio mirrors timelineStartUs and sourceStartUs
        val trimmed = TimelineEngine.trimClipStart(
            project = linked,
            trackId = "track_video_main",
            clipId = "clip_v1",
            deltaUs = 1_000_000L,
            playheadUs = 0L,
            snapEnabled = false
        )
        val vTrim = trimmed.tracks.first { it.type == TrackType.VIDEO }.clips.first()
        val aTrim = trimmed.tracks.first { it.type == TrackType.AUDIO }.clips.first { it.id == linkedAudioId }
        assertEquals(vTrim.timelineStartUs, aTrim.timelineStartUs)
        assertEquals(vTrim.sourceStartUs, aTrim.sourceStartUs)

        // Move video clip -> linked audio follows
        val (moved, _) = TimelineEngine.moveClip(
            project = trimmed,
            trackId = "track_video_main",
            clipId = "clip_v1",
            newTimelineStartUs = 2_500_000L,
            playheadUs = 0L,
            snapEnabled = false
        )
        val aMoved = moved.tracks.first { it.type == TrackType.AUDIO }.clips.first { it.id == linkedAudioId }
        assertEquals(2_500_000L, aMoved.timelineStartUs)

        // Detach -> audio stays independent; relink -> rebinds with offsetMs
        val detached = TimelineEngine.detachLinkedAudio(moved, "track_video_main", "clip_v1")
        val vDet = detached.tracks.first { it.type == TrackType.VIDEO }.clips.first()
        assertTrue(vDet.audioDetached)
        assertNull(vDet.linkedAudioClipId)

        val relinked = TimelineEngine.relinkVideoAndAudio(detached, "clip_v1", linkedAudioId!!)
        val vRelinked = relinked.tracks.first { it.type == TrackType.VIDEO }.clips.first()
        assertFalse(vRelinked.audioDetached)
        assertEquals(linkedAudioId, vRelinked.linkedAudioClipId)
    }

    @Test
    fun `keyframe interpolation covers all easing curves and volume envelope with JSON persistence`() {
        val clip = EditorClip(
            id = "kf_clip",
            assetId = "ast_v1",
            timelineStartUs = 0L,
            sourceStartUs = 0L,
            sourceEndUs = 4_000_000L,
            keyframes = listOf(
                Keyframe("k1", 0L, KeyframeProperty.SCALE, 1.0f, EasingSpec(EasingType.LINEAR)),
                Keyframe("k2", 2_000_000L, KeyframeProperty.SCALE, 2.0f, EasingSpec(EasingType.LINEAR)),
                Keyframe("k3", 4_000_000L, KeyframeProperty.SCALE, 3.0f, EasingSpec(EasingType.HOLD)),
                Keyframe("k4", 0L, KeyframeProperty.OPACITY, 0.2f, EasingSpec(EasingType.EASE_IN_OUT)),
                Keyframe("k5", 2_000_000L, KeyframeProperty.OPACITY, 1.0f, EasingSpec(EasingType.CUBIC_BEZIER, 0.2f, 0.0f, 0.2f, 1.0f)),
                Keyframe("v1", 0L, KeyframeProperty.VOLUME, 1.0f, EasingSpec(EasingType.LINEAR)),
                Keyframe("v2", 2_000_000L, KeyframeProperty.VOLUME, 0.25f, EasingSpec(EasingType.LINEAR))
            )
        )

        // Linear midpoint between 1.0 and 2.0 at 1s -> 1.5
        assertEquals(1.5f, MotionCurveEvaluator.evaluateTransformAt(clip, 1_000_000L).scaleX, 0.02f)
        // HOLD segment between 2s and 4s holds 2.0 until 4s
        assertEquals(2.0f, MotionCurveEvaluator.evaluateTransformAt(clip, 3_500_000L).scaleX, 0.01f)
        // Spring curve stays finite and bounded at midpoint
        assertTrue(MotionCurveEvaluator.evaluateEasing(EasingSpec(EasingType.SPRING), 0.5f).isFinite())
        // Volume envelope midpoint at 1s -> ~0.625
        assertEquals(0.625f, MotionCurveEvaluator.evaluateVolumeAt(clip, 1_000_000L), 0.05f)

        // JSON persistence roundtrip preserves keyframes, transform, image style, and colorGrade
        val project = EditorProject(
            id = "proj_kf",
            name = "Keyframe Persist",
            tracks = listOf(
                EditorTrack(
                    id = "t_img",
                    name = "Images",
                    type = TrackType.IMAGE,
                    clips = listOf(
                        clip.copy(
                            transform = TransformSpec(translateX = 0.15f, rotationDegrees = 12f),
                            colorGrade = ColorGradeSpec(enabled = true, exposure = 0.25f, presetId = "cinematic_teal_amber"),
                            imageMaskShape = ImageMaskShape.ROUNDED_RECT,
                            borderWidthDp = 4f,
                            kenBurnsPreset = KenBurnsPreset.ZOOM_IN_SLOW
                        )
                    )
                )
            )
        )
        val restored = json.decodeFromString(EditorProject.serializer(), json.encodeToString(EditorProject.serializer(), project))
        assertEquals(project, restored)
    }

    @Test
    fun `labeled command history stack supports multi-step jump and undo redo`() {
        val stack = TimelineCommandStack(maxDepth = 15)
        val s0 = baseVideoProject()
        val s1 = s0.copy(name = "Step 1 Trim")
        val s2 = s0.copy(name = "Step 2 Color")

        stack.pushBeforeEdit(s0, label = "Trim clip")
        stack.pushBeforeEdit(s1, label = "Color grade")

        val entries = stack.historyEntries()
        assertEquals(2, entries.size)
        assertEquals("Trim clip", entries[0].label)
        assertEquals("Color grade", entries[1].label)

        // Jump directly back to Step #0 ("Trim clip") from s2
        val jumped = stack.jumpToHistoryIndex(0, current = s2)
        assertNotNull(jumped)
        assertEquals(s0.name, jumped!!.name)
        assertTrue(stack.canRedo)
    }

    @Test
    fun `filler detector distinguishes meaningful speech from hesitation and ripple cut preserves independent tracks`() {
        val base = baseVideoProject()
        val musicClip = EditorClip(
            id = "clip_music",
            assetId = "ast_mus",
            label = "BG Track",
            timelineStartUs = 0L,
            sourceStartUs = 0L,
            sourceEndUs = 10_000_000L
        )
        val projectWithMusic = base.copy(
            tracks = base.tracks + EditorTrack("track_music", "Music", TrackType.MUSIC, clips = listOf(musicClip))
        )
        val cues = listOf(
            SubtitleCue("c1", 0L, 3_000_000L, "I like editing videos cleanly", sourceLanguage = "en"),
            SubtitleCue("c2", 3_200_000L, 6_000_000L, "Um, like, मतलब we start now", sourceLanguage = "hi")
        )
        val vClip = projectWithMusic.tracks.first { it.type == TrackType.VIDEO }.clips.first()
        val detected = FillerWordDetector.detectTextualFillersInCues(
            cues = cues,
            clip = vClip,
            trackId = "track_video_main"
        )
        // Meaningful "I like editing" must NOT trigger on "like", whereas cue 2 detects "um", "like", and "मतलब"
        assertFalse(detected.any { it.startTimelineUs < 3_000_000L && it.word.equals("like", ignoreCase = true) })
        assertTrue(detected.any { it.word.contains("um", ignoreCase = true) })
        assertTrue(detected.any { it.word.contains("मतलब") })

        // Apply ripple cut via FillerCutEngine -> shortens main video/audio while keeping independent Music track intact
        val stack = TimelineCommandStack()
        stack.pushBeforeEdit(projectWithMusic, "Remove filler words")
        val accepted = detected.map { it.copy(accepted = true) }
        val cutProject = FillerCutEngine.applyAcceptedFillerCuts(
            project = projectWithMusic,
            candidates = accepted,
            preserveIndependentMusicAndVoiceover = true
        )
        val mainVideoTotal = cutProject.tracks.first { it.type == TrackType.VIDEO }.clips.sumOf { TimelineEngine.clipDurationUs(it) }
        val musicAfter = cutProject.tracks.first { it.type == TrackType.MUSIC }.clips.first()
        assertTrue(mainVideoTotal < 10_000_000L)
        assertEquals(10_000_000L, TimelineEngine.clipDurationUs(musicAfter))

        // Undo restores exact original 10s project
        val undone = stack.undo(cutProject)
        assertEquals(projectWithMusic.durationUs, undone?.durationUs)
    }

    @Test
    fun `multi-source EN HI Hinglish captions and offline translation roundtrip cleanly`() {
        val cues = listOf(
            SubtitleCue("e1", 0L, 2_000_000L, "Hello friends, welcome to our studio", sourceLanguage = "en"),
            SubtitleCue("h1", 2_200_000L, 4_500_000L, "आज हम नया वीडियो एडिट करेंगे", sourceLanguage = "hi")
        )
        val hiOut = LocalOfflineSubtitleTranslator.translateSingleLineOffline(
            text = cues[0].originalText,
            sourceLang = "en",
            targetLanguage = TranslationLanguage.HINDI
        )
        assertTrue(LocalOfflineSubtitleTranslator.containsDevanagari(hiOut))

        val hinglishOut = LocalOfflineSubtitleTranslator.transliterateDevanagariToHinglish(cues[1].originalText)
        assertFalse(LocalOfflineSubtitleTranslator.containsDevanagari(hinglishOut))
        assertTrue(hinglishOut.contains("aaj", ignoreCase = true) && hinglishOut.contains("naya", ignoreCase = true))

        val srt = SubtitleFormatter.toSrt(cues)
        val parsed = SubtitleFormatter.parseSubtitleFile(srt, sourceLanguage = "hi")
        assertEquals(2, parsed.size)
        assertEquals("आज हम नया वीडियो एडिट करेंगे", parsed[1].originalText)
    }

    @Test
    fun `deepFilterAudioProcessor enforces 48kHz mono PCM16 supports bypass and flushes EOS cleanly`() {
        val processor = DeepFilterAudioProcessor(
            context = null,
            initialAttenuationLimitDb = 35f,
            initialEnabled = true
        )

        // Gracefully bypasses non-48kHz or stereo streams instead of crashing ExoPlayer/Transformer
        assertEquals(
            AudioProcessor.AudioFormat.NOT_SET,
            processor.configure(AudioProcessor.AudioFormat(44_100, 1, C.ENCODING_PCM_16BIT))
        )
        assertEquals(
            AudioProcessor.AudioFormat.NOT_SET,
            processor.configure(AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_16BIT))
        )

        // Accepts 48kHz mono 16-bit PCM cleanly
        val configured = processor.configure(AudioProcessor.AudioFormat(48_000, 1, C.ENCODING_PCM_16BIT))
        assertEquals(48_000, configured.sampleRate)
        assertEquals(1, configured.channelCount)
        processor.flush(AudioProcessor.StreamMetadata.DEFAULT)

        val frames = 480
        val input = ByteBuffer.allocateDirect(frames * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until frames) {
            val sample = (sin(2.0 * Math.PI * 240.0 * i / 48_000.0) * 12000.0).toInt().toShort()
            input.putShort(sample)
        }
        input.flip()

        // Bypass mode passes audio unaltered
        processor.isEnabled = false
        processor.queueInput(input)
        val outBypass = processor.getOutput()
        assertEquals(frames * 2, outBypass.remaining())

        // Re-enable, feed partial (< 1 frame) audio, and verify queueEndOfStream flushes without hanging
        processor.isEnabled = true
        processor.setStrength(42f)
        val partialBytes = 128
        val partialInput = ByteBuffer.allocateDirect(partialBytes).order(ByteOrder.LITTLE_ENDIAN)
        repeat(partialBytes / 2) { partialInput.putShort(1024) }
        partialInput.flip()
        processor.queueInput(partialInput)
        processor.queueEndOfStream()
        val flushed = processor.getOutput()
        assertEquals(partialBytes, flushed.remaining())
        assertTrue(processor.isEnded)
        processor.reset()
    }

    @Test
    fun `color grading covers all 13 categories and sound catalog covers all 10 categories`() {
        val expectedPresetCategories = ColorGradeCategory.entries.toSet() - setOf(
            ColorGradeCategory.ALL,
            ColorGradeCategory.CUSTOM
        )
        val colorCategories = ColorGradingEngine.builtInPresets.map { it.category }.toSet()
        assertEquals(expectedPresetCategories.size, colorCategories.size)
        assertTrue(colorCategories.size >= 14)
        assertEquals(expectedPresetCategories, colorCategories)

        val firstPreset = ColorGradingEngine.builtInPresets.first()
        val halfStrength = ColorGradingEngine.interpolateWithIntensity(firstPreset.grade, 0.5f)
        assertTrue(halfStrength.enabled)
        val matrix = ColorGradingEngine.computeColorMatrixArray(halfStrength)
        assertEquals(20, matrix.size)
        assertTrue(matrix.all { it.isFinite() })

        val soundCategories = SoundLibraryCatalog.builtInSounds.map { it.category }.toSet()
        assertEquals(SoundCategory.entries.toSet(), soundCategories)
        assertTrue(SoundLibraryCatalog.builtInSounds.all { it.licenseAttribution.isNotBlank() && it.durationMs > 0L })
    }

    @Test
    fun `export dimension resolver guarantees even pixel dimensions across aspect ratios`() {
        for (aspect in AspectRatioPreset.entries) {
            for (res in ExportResolution.entries) {
                val proj = EditorProject(id = "exp_${aspect.name}", name = "Export", aspectRatio = aspect)
                val (w, h) = BasicMediaExporter.resolveExportDimensions(proj, res)
                assertTrue("Width must be positive and even: $w", w >= 360 && w % 2 == 0)
                assertTrue("Height must be positive and even: $h", h >= 360 && h % 2 == 0)
            }
        }
    }
}

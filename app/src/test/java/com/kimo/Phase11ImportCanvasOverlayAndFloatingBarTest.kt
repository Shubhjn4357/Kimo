package com.kimo

import androidx.compose.ui.geometry.Offset
import com.kimo.core.audio.DeepFilterAudioProcessor
import com.kimo.core.audio.KimoSpeechAudioProcessor
import com.kimo.core.model.AudioEnhancementSpec
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.EditorTrack
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import com.kimo.core.model.TrackType
import com.kimo.core.model.TransformSpec
import com.kimo.core.timeline.TimelineEngine
import com.kimo.features.studio.CanvasLayerClip
import com.kimo.features.studio.hitTestVisualLayer
import com.kimo.features.studio.normalizeAngleDegrees
import com.kimo.features.studio.resolveOverlayVisualModel
import com.kimo.features.studio.snapAngleToCardinal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Phase11ImportCanvasOverlayAndFloatingBarTest {

    private fun sampleClip(
        id: String,
        assetId: String = "asset_$id",
        startUs: Long = 0L,
        durUs: Long = 4_000_000L,
        transform: TransformSpec = TransformSpec()
    ): EditorClip = EditorClip(
        id = id,
        assetId = assetId,
        label = id,
        timelineStartUs = startUs,
        sourceStartUs = 0L,
        sourceEndUs = durUs,
        transform = transform
    )

    @Test
    fun timelineAndCanvasHierarchyAreExactInversesWithUpperLayersOnTop() {
        val baseVideo = EditorTrack(id = "t_video", name = "Video", type = TrackType.VIDEO, clips = listOf(sampleClip("v1")))
        val overlayOld = EditorTrack(id = "t_ov_old", name = "Overlay 1", type = TrackType.OVERLAY, clips = listOf(sampleClip("o1")))
        val overlayNew = EditorTrack(id = "t_ov_new", name = "Overlay 2", type = TrackType.OVERLAY, clips = listOf(sampleClip("o2")))
        val sticker = EditorTrack(id = "t_sticker", name = "Sticker", type = TrackType.STICKER, clips = listOf(sampleClip("s1")))
        val text = EditorTrack(id = "t_text", name = "Text", type = TrackType.TEXT, clips = listOf(sampleClip("txt1")))
        val audio = EditorTrack(id = "t_audio", name = "Audio", type = TrackType.AUDIO, clips = listOf(sampleClip("a1")))

        // Deliberately scrambled list order, with overlayNew prepended before overlayOld
        val tracks = listOf(audio, baseVideo, overlayNew, overlayOld, text, sticker)

        val timelineTopToBottom = TimelineEngine.sortTracksForTimelineHierarchy(tracks)
        assertEquals(
            listOf("t_text", "t_sticker", "t_ov_new", "t_ov_old", "t_video", "t_audio"),
            timelineTopToBottom.map { it.id }
        )

        val canvasBottomToTop = TimelineEngine.sortVisualTracksBottomToTop(tracks)
        assertEquals(
            listOf("t_video", "t_ov_old", "t_ov_new", "t_sticker", "t_text"),
            canvasBottomToTop.map { it.id }
        )
    }

    @Test
    fun droppingVisualClipOnOccupiedTimeRangeAutoStacksAboveInsteadOfHiding() {
        val baseClip = sampleClip("base1", startUs = 0L, durUs = 5_000_000L)
        val overlayClip = sampleClip("ov1", startUs = 0L, durUs = 5_000_000L)
        val movingClip = sampleClip("mv1", startUs = 6_000_000L, durUs = 4_000_000L)

        val project = EditorProject(
            id = "p_stack",
            name = "Stack Test",
            tracks = listOf(
                EditorTrack(id = "t_overlay", name = "Overlay 1", type = TrackType.OVERLAY, clips = listOf(overlayClip)),
                EditorTrack(id = "t_video", name = "Video", type = TrackType.VIDEO, clips = listOf(baseClip, movingClip))
            )
        )

        // Drop movingClip onto t_overlay at 1s (which overlaps ov1 [0s..5s])
        val (updated, movedTrackId) = TimelineEngine.moveClipAcrossTracks(
            project = project,
            sourceTrackId = "t_video",
            clipId = "mv1",
            targetTrackId = "t_overlay",
            newTimelineStartUs = 1_000_000L,
            createNewStackAbove = false,
            playheadUs = 0L,
            snapEnabled = false
        )

        assertTrue(movedTrackId.isNotBlank() && movedTrackId != "t_overlay")
        // Must have auto-created a brand new upper overlay layer ahead of t_overlay
        val topTrack = updated.tracks.first()
        assertEquals(TrackType.OVERLAY, topTrack.type)
        assertTrue(topTrack.id != "t_overlay")
        val stackedClip = topTrack.clips.firstOrNull { it.id == "mv1" }
        assertNotNull(stackedClip)
        // Full-screen video moved into an overlay layer is scaled down cleanly for PiP visibility
        assertTrue(stackedClip!!.transform.scaleX < 0.85f)
        // Original overlay clip remains undisturbed on t_overlay
        assertTrue(updated.tracks.first { it.id == "t_overlay" }.clips.any { it.id == "ov1" })
    }

    @Test
    fun shiftClipLayerOrderMovesOverlayForwardAndBackwardDeterministically() {
        val ovTop = EditorTrack(id = "t_ov_top", name = "Overlay Top", type = TrackType.OVERLAY, clips = listOf(sampleClip("c_top")))
        val ovBottom = EditorTrack(id = "t_ov_bot", name = "Overlay Bottom", type = TrackType.OVERLAY, clips = listOf(sampleClip("c_bot")))
        val base = EditorTrack(id = "t_vid", name = "Video", type = TrackType.VIDEO, clips = listOf(sampleClip("c_vid")))
        val project = EditorProject(id = "p_order", name = "Order", tracks = listOf(ovTop, ovBottom, base))

        val (broughtForward, forwardTrackId) = TimelineEngine.shiftClipLayerOrder(
            project = project,
            trackId = "t_ov_bot",
            clipId = "c_bot",
            bringForward = true
        )
        assertEquals("t_ov_bot", forwardTrackId)
        val visualAfterForward = TimelineEngine.sortVisualTracksBottomToTop(broughtForward.tracks).map { it.id }
        assertEquals(listOf("t_vid", "t_ov_top", "t_ov_bot"), visualAfterForward)

        val (sentBack, backTrackId) = TimelineEngine.shiftClipLayerOrder(
            project = broughtForward,
            trackId = "t_ov_bot",
            clipId = "c_bot",
            bringForward = false
        )
        assertEquals("t_ov_bot", backTrackId)
        val visualAfterBack = TimelineEngine.sortVisualTracksBottomToTop(sentBack.tracks).map { it.id }
        assertEquals(listOf("t_vid", "t_ov_bot", "t_ov_top"), visualAfterBack)
    }

    @Test
    fun resolveOverlayVisualModelNeverReturnsRawMp4ForVideoOverlay() {
        val tmpMp4 = File.createTempFile("kimo_test_vid_", ".mp4").apply {
            writeBytes(byteArrayOf(1, 2, 3, 4))
            deleteOnExit()
        }
        val tmpThumb0 = File.createTempFile("kimo_test_thumb0_", ".jpg").apply {
            writeBytes(byteArrayOf(5, 6, 7, 8))
            deleteOnExit()
        }
        val tmpThumb1 = File.createTempFile("kimo_test_thumb1_", ".jpg").apply {
            writeBytes(byteArrayOf(9, 10, 11, 12))
            deleteOnExit()
        }
        val videoAsset = MediaAsset(
            id = "a_vid",
            uri = "file://${tmpMp4.absolutePath}",
            localPath = tmpMp4.absolutePath,
            displayName = "clip.mp4",
            mediaType = MediaType.VIDEO,
            durationUs = 4_000_000L
        )
        val clip = sampleClip("c_ov_vid", assetId = "a_vid", startUs = 0L, durUs = 4_000_000L)

        // Without thumbnails yet, must return null (NEVER the raw .mp4 file)
        assertNull(resolveOverlayVisualModel(videoAsset, clip, playheadUs = 1_000_000L, thumbnailsByAssetId = emptyMap()))

        // With thumbnails present, picks the playhead-matched thumbnail frame
        val thumbs = mapOf("a_vid" to listOf(tmpThumb0.absolutePath, tmpThumb1.absolutePath))
        val earlyFrame = resolveOverlayVisualModel(videoAsset, clip, playheadUs = 500_000L, thumbnailsByAssetId = thumbs) as File
        val lateFrame = resolveOverlayVisualModel(videoAsset, clip, playheadUs = 3_500_000L, thumbnailsByAssetId = thumbs) as File
        assertEquals(tmpThumb0.absolutePath, earlyFrame.absolutePath)
        assertEquals(tmpThumb1.absolutePath, lateFrame.absolutePath)
    }

    @Test
    fun framelessCanvasHitTestRespectsTopToBottomOrderAndRotation() {
        val textLayer = CanvasLayerClip("t_text", TrackType.TEXT, sampleClip("txt"), null)
        val overlayLayer = CanvasLayerClip("t_ov", TrackType.OVERLAY, sampleClip("ov"), null)
        val videoLayer = CanvasLayerClip("t_vid", TrackType.VIDEO, sampleClip("vid"), null)

        val layers = listOf(
            textLayer to TransformSpec(translateX = 0f, translateY = -0.35f, scaleX = 1f, scaleY = 1f),
            overlayLayer to TransformSpec(translateX = 0f, translateY = 0f, scaleX = 0.8f, scaleY = 0.8f, rotationDegrees = 90f),
            videoLayer to TransformSpec()
        )

        // Center touch hits overlay (rotated 90 degrees at center)
        val centerHit = hitTestVisualLayer(Offset(500f, 500f), 1000f, 1000f, layers)
        assertEquals("ov", centerHit?.clip?.id)

        // Upper touch hits text layer above everything
        val topHit = hitTestVisualLayer(Offset(500f, 150f), 1000f, 1000f, layers)
        assertEquals("txt", topHit?.clip?.id)

        // Corner touch outside text & overlay falls through to base video
        val cornerHit = hitTestVisualLayer(Offset(25f, 975f), 1000f, 1000f, layers)
        assertEquals("vid", cornerHit?.clip?.id)

        // Cardinal rotation snap + angle normalization
        assertEquals(0f, snapAngleToCardinal(2.1f).first, 0.001f)
        assertEquals(90f, snapAngleToCardinal(88.0f).first, 0.001f)
        assertEquals(-90f, normalizeAngleDegrees(270f), 0.001f)
    }

    @Test
    fun audioProcessorsInitializeLazilyWithoutTouchingNativeJniOrCrashing() {
        val df = DeepFilterAudioProcessor(context = null, initialEnabled = false)
        assertFalse(df.isEnabled)
        df.setStrength(24f)
        df.reset()

        val speech = KimoSpeechAudioProcessor(spec = AudioEnhancementSpec())
        speech.updateConfig(spec = AudioEnhancementSpec(noiseCleanEnabled = true))
        speech.reset()
    }
}

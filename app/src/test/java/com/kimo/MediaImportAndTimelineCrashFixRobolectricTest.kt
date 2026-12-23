package com.kimo

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.test.core.app.ApplicationProvider
import com.kimo.core.audio.KimoSpeechAudioProcessor
import com.kimo.core.media.MediaImportEngine
import com.kimo.core.media.StagedMediaItem
import com.kimo.core.model.AudioEnhancementSpec
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.EditorTrack
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import com.kimo.core.model.NoiseCleanPreset
import com.kimo.core.model.TrackType
import com.kimo.design.tokens.KimoTheme
import com.kimo.features.studio.StudioSoundLibraryDrawer
import com.kimo.features.studio.StudioTimelineSection
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

@UnstableApi
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MediaImportAndTimelineCrashFixRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `StudioTimelineSection with selected clip renders keyframe quick-bar without nested horizontalScroll crash`() {
        val asset = MediaAsset(
            id = "ast_1",
            uri = "file:///tmp/sample.mp4",
            displayName = "sample.mp4",
            mediaType = MediaType.VIDEO,
            durationUs = 4_000_000L
        )
        val clip = EditorClip(
            id = "clip_1",
            assetId = asset.id,
            label = "sample.mp4",
            timelineStartUs = 0L,
            sourceStartUs = 0L,
            sourceEndUs = 4_000_000L
        )
        val track = EditorTrack(
            id = "track_video",
            name = "Main Video",
            type = TrackType.VIDEO,
            clips = listOf(clip)
        )
        val project = EditorProject(
            id = "proj_ui_1",
            name = "Crash Guard Test",
            durationUs = 4_000_000L,
            assets = listOf(asset),
            tracks = listOf(track)
        )

        var clearedSelection = false
        composeRule.setContent {
            KimoTheme {
                Column(modifier = Modifier.fillMaxWidth()) {
                    StudioTimelineSection(
                        state = com.kimo.features.studio.StudioTimelineCoreState(
                            project = project,
                            playheadUs = 0L,
                            totalDurationUs = 4_000_000L,
                            selectedTrackId = track.id,
                            selectedClipId = clip.id,
                            timelineZoom = 1f,
                            thumbnailsByAssetId = emptyMap(),
                            hapticsEnabled = false
                        ),
                        clipCallbacks = com.kimo.features.studio.StudioTimelineClipCallbacks(
                            onSelectClip = { _, _, _ -> },
                            onClearSelection = { clearedSelection = true },
                            onMoveClipAcrossTracks = { _, _, _, _, _ -> false },
                            onReorderClipInTrack = { _, _, _ -> },
                            onTrimClipStart = { _, _, _ -> },
                            onTrimClipEnd = { _, _, _ -> },
                            onAddKeyframeAtPlayhead = { _, _, _ -> },
                            onRemoveKeyframesNearPlayhead = {},
                            selectionActionBar = {
                                Text("Selected Options", modifier = Modifier.testTag("timeline_selection_bar_probe"))
                            }
                        ),
                        hostCallbacks = com.kimo.features.studio.StudioTimelineHostCallbacks(
                            onZoomChange = {},
                            onSeekToUs = {},
                            onToggleTrackVisibility = {},
                            onToggleTrackMute = {},
                            onToggleTrackLock = {},
                            onAddInlineMediaToTrack = {},
                            onStackMediaOnNewLayer = {},
                            onAddTextClick = {},
                            onOpenAudioDrawer = {}
                        ),
                        modifier = Modifier.heightIn(max = 320.dp)
                    )
                }
            }
        }

        composeRule.waitForIdle()
        // Selected clip action bar renders directly above timeline tracks
        composeRule.onNodeWithTag("timeline_selection_bar_probe").assertIsDisplayed()
        // Tap already-selected clip again to unselect cleanly
        composeRule.onNodeWithTag("timeline_clip_${clip.id}").performClick()
        composeRule.waitForIdle()
        assertTrue(clearedSelection)
    }

    @Test
    fun `StudioSoundLibraryDrawer renders without nested horizontalScroll crash`() {
        composeRule.setContent {
            KimoTheme {
                StudioSoundLibraryDrawer(
                    playheadUs = 0L,
                    hapticsEnabled = false,
                    onAddSoundToTimeline = { _, _ -> },
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("sound_library_search").assertIsDisplayed()
        composeRule.onNodeWithTag("sfx_tab_0").assertIsDisplayed()
    }

    @Test
    fun `KimoSpeechAudioProcessor processes PCM float cleanly and rejects unsupported 24-bit PCM without throwing`() {
        val processor = KimoSpeechAudioProcessor(
            spec = AudioEnhancementSpec(
                noiseCleanEnabled = true,
                preset = NoiseCleanPreset.STUDIO_SPEECH
            ),
            alwaysActivateFormat = true
        )
        val floatFormat = AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_FLOAT)
        val negotiated = processor.configure(floatFormat)
        assertEquals(C.ENCODING_PCM_FLOAT, negotiated.encoding)

        processor.flush(AudioProcessor.StreamMetadata.DEFAULT)
        val input = ByteBuffer.allocateDirect(16).order(ByteOrder.LITTLE_ENDIAN)
        input.putFloat(0.25f).putFloat(-0.25f).putFloat(0.5f).putFloat(-0.5f).flip()
        processor.queueInput(input)
        assertEquals(0, input.remaining())
        val output = processor.getOutput()
        assertEquals(16, output.remaining())
        while (output.hasRemaining()) {
            val s = output.float
            assertTrue(s.isFinite())
        }

        val unsupportedFormat = AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_24BIT)
        assertEquals(AudioProcessor.AudioFormat.NOT_SET, processor.configure(unsupportedFormat))
    }

    @Test
    fun `MediaImportEngine handles missing URIs safely and copies local file assets cleanly`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val engine = MediaImportEngine(context)

        val missingFileResult = engine.inspectUriForStaging(
            Uri.fromFile(File(context.cacheDir, "does_not_exist_12345.mp4"))
        )
        assertNull(missingFileResult)

        val tempVideo = File(context.cacheDir, "unit_dummy_clip.mp4").apply {
            writeBytes(byteArrayOf(0x00, 0x00, 0x00, 0x18, 0x66, 0x74, 0x79, 0x70))
        }
        try {
            val fileUri = Uri.fromFile(tempVideo)
            val staged = engine.inspectUriForStaging(fileUri)
            assertNotNull(staged)
            assertEquals(MediaType.VIDEO, staged?.mediaType)

            val materialized = engine.materializeAsset(
                staged ?: StagedMediaItem(
                    id = "s1",
                    uriString = fileUri.toString(),
                    displayName = "unit_dummy_clip.mp4",
                    mimeType = "video/mp4",
                    mediaType = MediaType.VIDEO,
                    sizeBytes = tempVideo.length()
                )
            )
            assertNotNull(materialized.localPath)
            val copied = File(materialized.localPath!!)
            assertTrue(copied.exists() && copied.length() == tempVideo.length())
        } finally {
            tempVideo.delete()
        }
    }
}

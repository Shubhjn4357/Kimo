package com.kimo.core.rendering

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.core.app.ApplicationProvider
import com.kimo.ai.barsol.BarsolEditorialConfig
import com.kimo.ai.barsol.BarsolEditorialV1
import com.kimo.ai.inspector.AudioEnergyRmsSample
import com.kimo.ai.inspector.MediaManifest
import com.kimo.ai.inspector.SilenceGapMs
import com.kimo.ai.inspector.SubjectSafeZone
import com.kimo.ai.inspector.WordTimestampToken
import com.kimo.core.audio.SoundLibraryCatalog
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.EditorTrack
import com.kimo.core.model.KeyframeProperty
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import com.kimo.core.model.SubtitleCue
import com.kimo.core.model.TrackType
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BarsolEditorialPhase2Test {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun shaderAssetsLoadWithGles300HeadersAndRequiredUniforms() {
        val vert = TimedShaderMath.loadShaderAsset(context, TimedShaderMath.VERTEX_SHADER_PATH)
        assertTrue(vert.contains("#version 300 es"))
        assertTrue(vert.contains("aFramePosition"))
        assertTrue(vert.contains("uTransformationMatrix"))
        assertTrue(vert.contains("uTexTransformationMatrix"))

        BarsolShaderType.entries.forEach { shader ->
            val frag = TimedShaderMath.loadShaderAsset(context, shader.fragmentAssetPath)
            assertTrue("${shader.name} missing GLES 3.00 header", frag.contains("#version 300 es"))
            assertTrue("${shader.name} missing uTexSampler", frag.contains("uniform sampler2D uTexSampler"))
            assertTrue("${shader.name} missing uProgress", frag.contains("uniform float uProgress"))
            assertTrue("${shader.name} missing uIntensity", frag.contains("uniform float uIntensity"))
            assertTrue("${shader.name} missing uResolution", frag.contains("uniform vec2 uResolution"))
        }
    }

    @Test
    fun timedShaderMathEvaluatesWindowAndClampedProgress() {
        assertFalse(TimedShaderMath.isActiveAt(1_000_000L, 1_500_000L, 999_999L))
        assertTrue(TimedShaderMath.isActiveAt(1_000_000L, 1_500_000L, 1_250_000L))
        assertFalse(TimedShaderMath.isActiveAt(1_000_000L, 1_500_000L, 1_500_001L))

        assertEquals(0f, TimedShaderMath.evaluateTimedProgress(1_000_000L, 2_000_000L, 500_000L), 0.001f)
        assertEquals(0.5f, TimedShaderMath.evaluateTimedProgress(1_000_000L, 2_000_000L, 1_500_000L), 0.001f)
        assertEquals(1f, TimedShaderMath.evaluateTimedProgress(1_000_000L, 2_000_000L, 2_500_000L), 0.001f)
    }

    @Test
    fun subjectDepthCompositeSmoothSigmoidTemporalAndR8CacheWorkAccurately() {
        val w = 8
        val h = 8
        val raw = FloatArray(w * h) { idx ->
            val x = idx % w
            val y = idx / w
            if (x in 2..5 && y in 2..5) 0.92f else 0.08f
        }
        val smooth = SubjectDepthCompositeEffect.smoothMask3x3(raw, w, h)
        assertEquals(raw.size, smooth.size)

        val sharp = SubjectDepthCompositeEffect.applySteepSigmoid(smooth)
        assertTrue("Foreground center should stay crisp ~1.0", sharp[3 * w + 3] > 0.95f)
        assertTrue("Background corner should stay ~0.0", sharp[0] < 0.05f)

        val prev2 = FloatArray(w * h) { 0.2f }
        val prev1 = FloatArray(w * h) { 0.4f }
        val curr = FloatArray(w * h) { 1.0f }
        val blended = SubjectDepthCompositeEffect.blendTemporalRingBuffer(prev2, prev1, curr)
        // 0.2*0.2 + 0.3*0.4 + 0.5*1.0 = 0.04 + 0.12 + 0.50 = 0.66
        assertEquals(0.66f, blended[0], 0.01f)

        val silhouette = SubjectDepthCompositeEffect.buildSilhouetteBitmap(w, h, sharp)
        assertEquals(w, silhouette.width)
        assertEquals(h, silhouette.height)

        val hash = SubjectDepthCompositeEffect.MaskDiskCache.computeClipMaskHash("clip1", 333L, w, h)
        val saved = SubjectDepthCompositeEffect.MaskDiskCache.saveR8Mask(context, hash, sharp)
        assertNotNull(saved)
        val loaded = SubjectDepthCompositeEffect.MaskDiskCache.loadR8Mask(context, hash, sharp.size)
        assertNotNull(loaded)
        assertEquals(sharp[3 * w + 3], loaded!![3 * w + 3], 0.02f)
    }

    @Test
    fun curvedCaptionsAndProceduralCardsRenderSafelyWithinCanvas() {
        val spring0 = CurvedPathCaptionRenderer.evaluateSpringPop130ms(0L)
        val springPeak = CurvedPathCaptionRenderer.evaluateSpringPop130ms(130L)
        val springRest = CurvedPathCaptionRenderer.evaluateSpringPop130ms(260L)
        assertTrue(spring0 < 0.75f)
        assertTrue(springPeak >= 1.0f)
        assertEquals(1.0f, springRest, 0.01f)

        val safeZone = SubjectSafeZone(left = 0.28f, top = 0.18f, right = 0.72f, bottom = 0.68f, confidence = 0.9f)
        val cue = CurvedCaptionCueSpec(
            id = "c1",
            text = "copied our transitions",
            emphasizedWord = "transitions",
            startUs = 0L,
            endUs = 2_000_000L,
            pathMode = CurvedCaptionPathMode.ARC_BELOW_SHOULDERS,
            centerY = 0.55f // intentionally collides with face; should be pushed clear below shoulders
        )
        val resolvedY = CurvedPathCaptionRenderer.resolveSafeCenterY(cue, safeZone)
        assertTrue("Safe centerY=$resolvedY must push below safeZone.bottom=0.68", resolvedY >= 0.79f)

        val bmp = Bitmap.createBitmap(540, 960, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        CurvedPathCaptionRenderer.drawCurvedCaptionsAt(
            context = context,
            canvas = canvas,
            widthPx = 540f,
            heightPx = 960f,
            cues = listOf(
                cue,
                cue.copy(id = "c2", pathMode = CurvedCaptionPathMode.ORBIT_ELLIPSE, centerY = 0.52f)
            ),
            safeZone = safeZone,
            presentationTimeUs = 450_000L
        )
        ProceduralGraphicCardsRenderer.drawAllAt(
            context = context,
            canvas = canvas,
            widthPx = 540f,
            heightPx = 960f,
            decks = listOf(BarsolCardDeckSpec(id = "d1", startUs = 0L, endUs = 2_000_000L)),
            silhouetteCards = listOf(
                BarsolSilhouetteCardSpec(
                    id = "s1",
                    headline = "EVERY HOOK",
                    accentWord = "MATTERS",
                    startUs = 0L,
                    endUs = 1_000_000L,
                    useCutoutSilhouette = false
                )
            ),
            kineticCards = listOf(
                BarsolKineticTextCardSpec(id = "k1", startUs = 0L, endUs = 1_000_000L)
            ),
            silhouetteCutout = null,
            presentationTimeUs = 450_000L
        )
    }

    @Test
    fun barsolSfxCatalogSynthesizesCleanPcm() {
        val barsolIds = listOf(
            "snd_barsol_whoosh_whip",
            "snd_barsol_sub_slam",
            "snd_barsol_film_burn",
            "snd_barsol_card_fan",
            "snd_barsol_fire_crackle",
            "snd_barsol_glitch_snap"
        )
        val all = SoundLibraryCatalog.builtInSounds
        barsolIds.forEach { id ->
            val item = all.firstOrNull { it.id == id }
            assertNotNull("Missing $id in SoundLibraryCatalog", item)
            val ready = kotlinx.coroutines.runBlocking {
                SoundLibraryCatalog.ensureSoundFileReady(context, item!!)
            }
            val file = java.io.File(ready.localPath.orEmpty())
            assertTrue("Generated WAV missing for $id", file.exists() && file.length() > 128L)
        }
    }

    @Test
    fun barsolEditorialV1BuildsCompleteTimelineAndSurvivesJsonRoundTrip() {
        val baseProject = EditorProject(
            id = "proj_barsol",
            name = "Barsol Test",
            assets = listOf(
                MediaAsset(
                    id = "a_vid",
                    uri = "file:///tmp/vid.mp4",
                    displayName = "vid.mp4",
                    mediaType = MediaType.VIDEO,
                    durationUs = 7_500_000L,
                    width = 1080,
                    height = 1920
                ),
                MediaAsset(
                    id = "a_bgm",
                    uri = "file:///tmp/bgm.mp3",
                    displayName = "bgm.mp3",
                    mediaType = MediaType.AUDIO,
                    durationUs = 7_500_000L
                )
            ),
            tracks = listOf(
                EditorTrack(
                    id = "t_vid",
                    name = "Video",
                    type = TrackType.VIDEO,
                    clips = listOf(
                        EditorClip(
                            id = "c_vid_1",
                            assetId = "a_vid",
                            label = "Main",
                            timelineStartUs = 0L,
                            sourceStartUs = 0L,
                            sourceEndUs = 7_500_000L
                        )
                    )
                ),
                EditorTrack(
                    id = "t_music",
                    name = "Music",
                    type = TrackType.MUSIC,
                    clips = listOf(
                        EditorClip(
                            id = "c_bgm_1",
                            assetId = "a_bgm",
                            label = "Beat",
                            timelineStartUs = 0L,
                            sourceStartUs = 0L,
                            sourceEndUs = 7_500_000L
                        )
                    )
                )
            ),
            subtitles = listOf(
                SubtitleCue(id = "sub1", startUs = 200_000L, endUs = 1_600_000L, originalText = "Steal our viral edits today")
            ),
            durationUs = 7_500_000L
        )

        val manifest = MediaManifest(
            projectId = "proj_barsol",
            primarySourceUri = "file:///tmp/vid.mp4",
            durationMs = 7500L,
            width = 1080,
            height = 1920,
            wordTimestamps = listOf(
                WordTimestampToken("STEAL", 200L, 650L, isEmphasized = true),
                WordTimestampToken("our", 650L, 900L),
                WordTimestampToken("viral", 900L, 1400L, isEmphasized = true),
                WordTimestampToken("edits", 1400L, 1900L),
                WordTimestampToken("hook", 3200L, 3800L, isEmphasized = true)
            ),
            silenceIntervals = listOf(
                SilenceGapMs(startMs = 2000L, endMs = 2700L, avgDbfs = -48f)
            ),
            audioRmsEnvelope = listOf(
                AudioEnergyRmsSample(300L, 0.7f, -6f),
                AudioEnergyRmsSample(2300L, 0.01f, -52f),
                AudioEnergyRmsSample(3300L, 0.85f, -3f)
            ),
            beatPeaksMs = listOf(1200L, 2900L, 4800L),
            subjectBounds = SubjectSafeZone(0.25f, 0.14f, 0.75f, 0.68f, 0.91f)
        )

        val styled = BarsolEditorialV1.applyEditorialPass(
            project = baseProject,
            manifest = manifest,
            config = BarsolEditorialConfig()
        )

        val trimmedVideoDur = styled.tracks.first { it.type == TrackType.VIDEO }
            .clips.maxOf { it.timelineStartUs + (it.sourceEndUs - it.sourceStartUs) }
        // Silence cut tightened video duration from 7.5s (~610ms removed)
        assertTrue("Expected trimmed video duration < 7.3s, was $trimmedVideoDur", trimmedVideoDur < 7_300_000L)
        assertTrue(styled.depthTypographyItems.isNotEmpty())
        assertTrue(styled.barsolCurvedCaptions.isNotEmpty())
        assertTrue(styled.barsolCardDecks.isNotEmpty())
        assertTrue(styled.barsolSilhouetteCards.isNotEmpty())
        assertTrue(styled.barsolKineticCards.isNotEmpty())
        assertTrue(styled.barsolShaderCues.isNotEmpty())

        val vidClip = styled.tracks.first { it.type == TrackType.VIDEO }.clips.first()
        assertTrue(vidClip.colorGrade.enabled)
        assertTrue(vidClip.keyframes.any { it.property == KeyframeProperty.SCALE_X && it.value > 1.05f })

        val musicClip = styled.tracks.first { it.type == TrackType.MUSIC }.clips.first()
        assertTrue(
            "Music should receive ducking volume keyframes",
            musicClip.keyframes.any { it.property == KeyframeProperty.VOLUME && it.value < 0.75f }
        )

        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val encoded = json.encodeToString(styled)
        val decoded = json.decodeFromString<EditorProject>(encoded)
        assertEquals(styled.barsolShaderCues.size, decoded.barsolShaderCues.size)
        assertEquals(styled.barsolCurvedCaptions.size, decoded.barsolCurvedCaptions.size)
        assertEquals(styled.barsolSilhouetteCards.size, decoded.barsolSilhouetteCards.size)
    }
}

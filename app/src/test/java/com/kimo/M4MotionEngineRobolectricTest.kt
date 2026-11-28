package com.kimo

import androidx.test.core.app.ApplicationProvider
import com.kimo.core.model.AspectRatioPreset
import com.kimo.core.model.BrandKitSpec
import com.kimo.core.model.CreationMode
import com.kimo.core.model.EasingSpec
import com.kimo.core.model.EasingType
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.EditorTrack
import com.kimo.core.model.Keyframe
import com.kimo.core.model.KeyframeProperty
import com.kimo.core.model.MotionTemplatePreset
import com.kimo.core.model.NoiseCleanPreset
import com.kimo.core.model.TrackType
import com.kimo.core.motion.MotionCurveEvaluator
import com.kimo.core.motion.MotionPresetEngine
import com.kimo.core.motion.MotionPresetId
import com.kimo.core.motion.VisualEffectPresetId
import com.kimo.core.storage.BrandKitRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class M4MotionEngineRobolectricTest {

    private fun sampleClip(keyframes: List<Keyframe> = emptyList()): EditorClip = EditorClip(
        id = "clip_1",
        assetId = "asset_1",
        label = "Hero Clip",
        timelineStartUs = 1_000_000L,
        sourceStartUs = 0L,
        sourceEndUs = 4_000_000L,
        keyframes = keyframes
    )

    private fun sampleProject(lockedVideo: Boolean = false): EditorProject = EditorProject(
        id = "proj_m4",
        name = "M4 Motion Test",
        durationUs = 5_000_000L,
        brandKit = BrandKitSpec(
            brandName = "Aether Studio",
            primaryColorHex = 0xFFBCE3FA,
            secondaryColorHex = 0xFFA8F0D8,
            fontKey = "space_grotesk",
            watermarkOpacity = 0.8f
        ),
        tracks = listOf(
            EditorTrack(
                id = "track_video",
                name = "Video",
                type = TrackType.VIDEO,
                locked = lockedVideo,
                clips = listOf(sampleClip())
            ),
            EditorTrack(
                id = "track_text",
                name = "Text",
                type = TrackType.TEXT
            )
        )
    )

    @Test
    fun `solveCubicBezier converges accurately at endpoints and eases faster early for ease_out`() {
        assertEquals(0f, MotionCurveEvaluator.solveCubicBezier(0.16f, 1f, 0.3f, 1f, 0f), 1e-4f)
        assertEquals(1f, MotionCurveEvaluator.solveCubicBezier(0.16f, 1f, 0.3f, 1f, 1f), 1e-4f)
        val easeOutMid = MotionCurveEvaluator.solveCubicBezier(0.16f, 1f, 0.3f, 1f, 0.25f)
        assertTrue("Expected ease_out at 0.25 > 0.40, got $easeOutMid", easeOutMid > 0.40f)
    }

    @Test
    fun `evaluateSpring exhibits realistic overshoot and settles to 1`() {
        val bouncy = MotionCurveEvaluator.namedCurves.first { it.id == "spring_bouncy" }.easing
        val samples = MotionCurveEvaluator.sampleCurve(bouncy, samples = 40)
        assertEquals(41, samples.size)
        assertEquals(0f, samples.first().second, 1e-4f)
        assertEquals(1f, samples.last().second, 1e-4f)
        assertTrue("Expected bouncy spring overshoot > 1.0", samples.any { it.second > 1.02f })
    }

    @Test
    fun `evaluateProperty and evaluateTransformAt interpolate keyframes across timeline`() {
        val linear = EasingSpec(EasingType.LINEAR)
        val clip = sampleClip(
            keyframes = listOf(
                Keyframe("k1", 0L, KeyframeProperty.SCALE, 1.0f, linear),
                Keyframe("k2", 2_000_000L, KeyframeProperty.SCALE, 1.5f, linear),
                Keyframe("k3", 0L, KeyframeProperty.TRANSLATE_X, -0.2f, linear),
                Keyframe("k4", 2_000_000L, KeyframeProperty.TRANSLATE_X, 0.2f, linear),
                Keyframe("k5", 0L, KeyframeProperty.ROTATION, 0f, linear),
                Keyframe("k6", 2_000_000L, KeyframeProperty.ROTATION, 10f, linear),
                Keyframe("k7", 0L, KeyframeProperty.OPACITY, 0f, linear),
                Keyframe("k8", 2_000_000L, KeyframeProperty.OPACITY, 1f, linear)
            )
        )

        val midTransform = MotionCurveEvaluator.evaluateTransformAt(clip, 1_000_000L)
        assertEquals(1.25f, midTransform.scaleX, 0.01f)
        assertEquals(0f, midTransform.translateX, 0.01f)
        assertEquals(5f, midTransform.rotationDegrees, 0.1f)
        assertEquals(0.5f, midTransform.opacity, 0.01f)

        val endTransform = MotionCurveEvaluator.evaluateTransformAt(clip, 3_500_000L)
        assertEquals(1.5f, endTransform.scaleX, 0.001f)
        assertEquals(0.2f, endTransform.translateX, 0.001f)
    }

    @Test
    fun `applyMotionPresetToClip populates keyframes and respects locked tracks`() {
        val unlocked = MotionPresetEngine.applyMotionPresetToClip(
            project = sampleProject(lockedVideo = false),
            trackId = "track_video",
            clipId = "clip_1",
            presetId = MotionPresetId.KEN_BURNS
        )
        val clip = unlocked.tracks.first().clips.first()
        assertEquals(6, clip.keyframes.size)
        assertTrue(clip.keyframes.any { it.property == KeyframeProperty.SCALE })

        val cleared = MotionPresetEngine.applyMotionPresetToClip(
            project = unlocked,
            trackId = "track_video",
            clipId = "clip_1",
            presetId = MotionPresetId.NONE
        )
        assertTrue(cleared.tracks.first().clips.first().keyframes.isEmpty())

        val locked = MotionPresetEngine.applyMotionPresetToClip(
            project = sampleProject(lockedVideo = true),
            trackId = "track_video",
            clipId = "clip_1",
            presetId = MotionPresetId.SPRING_POP
        )
        assertTrue(locked.tracks.first().clips.first().keyframes.isEmpty())
    }

    @Test
    fun `upsertKeyframeAtPlayhead and removeKeyframesNearPlayhead mutate keyframes cleanly`() {
        val easing = EasingSpec(EasingType.EASE_OUT)
        val p1 = MotionPresetEngine.upsertKeyframeAtPlayhead(
            project = sampleProject(),
            trackId = "track_video",
            clipId = "clip_1",
            playheadUs = 2_000_000L, // local offset = 1_000_000L
            property = KeyframeProperty.SCALE,
            value = 1.35f,
            easing = easing
        )
        // Update same window replaces rather than duplicates
        val p2 = MotionPresetEngine.upsertKeyframeAtPlayhead(
            project = p1,
            trackId = "track_video",
            clipId = "clip_1",
            playheadUs = 2_050_000L,
            property = KeyframeProperty.SCALE,
            value = 1.60f,
            easing = easing
        )
        val kfs = p2.tracks.first().clips.first().keyframes
        assertEquals(1, kfs.size)
        assertEquals(1.60f, kfs.first().value, 0.001f)

        val p3 = MotionPresetEngine.removeKeyframesNearPlayhead(
            project = p2,
            trackId = "track_video",
            clipId = "clip_1",
            playheadUs = 2_050_000L
        )
        assertTrue(p3.tracks.first().clips.first().keyframes.isEmpty())
    }

    @Test
    fun `toggleEffectOnClip and updateEffectIntensity manage GL shaders cleanly`() {
        val toggledOn = MotionPresetEngine.toggleEffectOnClip(
            project = sampleProject(),
            trackId = "track_video",
            clipId = "clip_1",
            preset = VisualEffectPresetId.CINEMA_CONTRAST
        )
        val effects = toggledOn.tracks.first().clips.first().effects
        assertEquals(1, effects.size)
        assertEquals(VisualEffectPresetId.CINEMA_CONTRAST.effectType, effects.first().effectType)

        val tuned = MotionPresetEngine.updateEffectIntensity(
            project = toggledOn,
            trackId = "track_video",
            clipId = "clip_1",
            effectType = VisualEffectPresetId.CINEMA_CONTRAST.effectType,
            intensity = 0.92f
        )
        assertEquals(0.92f, tuned.tracks.first().clips.first().effects.first().intensity, 0.001f)

        val toggledOff = MotionPresetEngine.toggleEffectOnClip(
            project = tuned,
            trackId = "track_video",
            clipId = "clip_1",
            preset = VisualEffectPresetId.CINEMA_CONTRAST
        )
        assertTrue(toggledOff.tracks.first().clips.first().effects.isEmpty())
    }

    @Test
    fun `hydrateTemplateProject populates brand callout keyframes and noise settings`() {
        val preset = MotionTemplatePreset(
            id = "preset_brand_reveal",
            name = "Brand Reveal",
            category = "Brand",
            description = "Logo & title spring intro",
            defaultAspect = AspectRatioPreset.PORTRAIT_9_16,
            defaultDurationSec = 6,
            tags = listOf("Brand", "Spring")
        )
        val base = sampleProject().copy(creationMode = CreationMode.BRAND_TEMPLATE)
        val hydrated = MotionPresetEngine.hydrateTemplateProject(base, preset)

        assertEquals("preset_brand_reveal", hydrated.appliedPresetId)
        val textClips = hydrated.tracks.first { it.type == TrackType.TEXT }.clips
        assertEquals(1, textClips.size)
        assertEquals("Aether Studio", textClips.first().label)
        assertFalse(textClips.first().keyframes.isEmpty())

        val videoClip = hydrated.tracks.first { it.type == TrackType.VIDEO }.clips.first()
        assertFalse(videoClip.keyframes.isEmpty())
        assertTrue(videoClip.audioEnhancement.noiseCleanEnabled)
        assertEquals(NoiseCleanPreset.STUDIO_SPEECH, videoClip.audioEnhancement.preset)
    }

    @Test
    fun `BrandKitRepository persists and reloads default BrandKitSpec offline`() = runTest {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val repo1 = BrandKitRepository(context)
        val customKit = BrandKitSpec(
            brandName = "Kimo Motion Lab",
            primaryColorHex = 0xFFA8F0D8,
            secondaryColorHex = 0xFFB8B5FF,
            fontKey = "jetbrains_mono",
            logoAssetId = "/tmp/logo.png",
            watermarkOpacity = 0.65f
        )
        repo1.saveDefaultBrandKit(customKit)
        assertEquals(customKit, repo1.defaultBrandKit.value)

        val repo2 = BrandKitRepository(context)
        assertEquals(customKit, repo2.defaultBrandKit.value)
    }
}

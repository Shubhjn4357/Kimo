package com.kimo

import com.kimo.core.media.NativeGallerySaver
import com.kimo.design.components.argbLongToHsv
import com.kimo.design.components.formatArgbHex
import com.kimo.design.components.hsvToArgbLong
import com.kimo.design.components.isLightArgbColor
import com.kimo.design.components.parseHexColorOrNull
import com.kimo.feature.camera.data.audio.CameraSoundConfig
import com.kimo.feature.camera.domain.model.BuiltInTitleCards
import com.kimo.feature.camera.domain.model.CameraQualityConfig
import com.kimo.feature.camera.domain.model.CameraUiState
import com.kimo.feature.camera.domain.model.GreenScreenConfig
import com.kimo.feature.camera.domain.model.GreenScreenKeyColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class Phase13CameraGalleryColorPickerAndOpenerTest {

    @Test
    fun colorPickerHelpers_roundTripHsvAndParseHexCleanly() {
        val pureBlue = 0xFF3B82F6L
        val (h, s, v) = argbLongToHsv(pureBlue)
        val reconstructed = hsvToArgbLong(h, s, v)
        assertEquals(formatArgbHex(pureBlue), formatArgbHex(reconstructed))

        assertEquals(0xFFFF5C8AL, parseHexColorOrNull("#FF5C8A"))
        assertEquals(0xFF00B140L, parseHexColorOrNull("00b140"))
        assertNull(parseHexColorOrNull("#FFF"))
        assertNull(parseHexColorOrNull("ZZZZZZ"))

        assertTrue(isLightArgbColor(0xFFFFFFFFL))
        assertFalse(isLightArgbColor(0xFF0E1116L))
    }

    @Test
    fun nativeGalleryDefaults_saveToGalleryCopyEnabledAndDisplayNamesFormatted() {
        val defaultQuality = CameraQualityConfig()
        assertTrue(defaultQuality.saveToGalleryCopy)
        assertEquals("Gallery & Studio", defaultQuality.saveLocationLabel)

        val imgName = NativeGallerySaver.buildTimestampedDisplayName("Kimo_IMG", ".JPG", 1_700_000_000_000L)
        val vidName = NativeGallerySaver.buildTimestampedDisplayName("Kimo_VID", "mp4", 1_700_000_000_000L)
        assertTrue(imgName.startsWith("Kimo_IMG_") && imgName.endsWith(".jpg"))
        assertTrue(vidName.startsWith("Kimo_VID_") && vidName.endsWith(".mp4"))
    }

    @Test
    fun greenScreenConfig_honorsCustomKeyAndBackdropColors() {
        val defaultGs = GreenScreenConfig(keyColor = GreenScreenKeyColor.CHROMA_GREEN)
        assertEquals(0xFF00D138L, defaultGs.effectiveKeySwatchHex())

        val customGs = defaultGs.copy(
            customKeyColorHex = 0xFF00FFCCL,
            customBackdropColorHex = 0xFF1A1D24L
        )
        assertEquals(0xFF00FFCCL, customGs.effectiveKeySwatchHex())
        val (r, g, b) = customGs.effectiveKeyRgb()
        assertEquals(0f, r, 0.01f)
        assertEquals(1f, g, 0.01f)
        assertEquals(0xCC / 255f, b, 0.01f)
    }

    @Test
    fun cameraUiState_activeOpenerAppliesDynamicCustomizationOverrides() {
        val baseCard = BuiltInTitleCards.cards.first()
        val state = CameraUiState(
            activeOpenerId = baseCard.id,
            customOpenerTitle = "Episode 04",
            customOpenerSubtitle = "Behind the lens",
            customOpenerDurationSec = 5,
            customOpenerTextColorHex = 0xFFFFD54FL,
            customOpenerAccentHex = 0xFF4ADE80L,
            customOpenerScale = 1.3f
        )

        val opener = state.activeOpener
        assertNotNull(opener)
        assertEquals("Episode 04", opener!!.title)
        assertEquals("Behind the lens", opener.subtitle)
        assertEquals(5, opener.durationSec)
        assertEquals(0xFFFFD54FL, opener.textColorHex)
        assertEquals(0xFF4ADE80L, opener.accentHex)
        assertEquals(1.3f, opener.scale, 0.001f)
    }

    @Test
    fun cameraSoundConfig_countdownEnabledByDefault() {
        val cfg = CameraSoundConfig()
        assertTrue(cfg.masterEnabled)
        assertTrue(cfg.countdownEnabled)
        assertTrue(cfg.shutterEnabled)
        assertTrue(cfg.recordEnabled)
    }
}

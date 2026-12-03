package com.kimo

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.kimo.core.database.AccentPalette
import com.kimo.core.database.ThemeMode
import com.kimo.design.tokens.DefaultKimoLayoutTokens
import com.kimo.design.tokens.KimoColorEngine
import com.kimo.design.tokens.KimoMotionTokens
import com.kimo.design.tokens.KimoPalette
import com.kimo.design.tokens.KimoSpacing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KimoDesignTokenTest {

    @Test
    fun contrastRatio_blackAndWhite_isTwentyOneToOne() {
        val ratio = KimoColorEngine.contrastRatio(Color.Black, Color.White)
        assertTrue("Expected contrast ~21:1, got $ratio", ratio in 20.9f..21.1f)
        assertEquals(1f, KimoColorEngine.contrastRatio(Color.Gray, Color.Gray), 0.01f)
    }

    @Test
    fun customAccentColorScheme_guaranteesAccessibleContrastAcrossStudioSwatchesAndExtremes() {
        val testAccents = listOf(
            KimoPalette.IceCyan,
            KimoPalette.MintGlow,
            KimoPalette.LavenderAccent,
            KimoPalette.HardwareRed,
            Color(0xFFF6C667),
            Color(0xFF000000),
            Color(0xFFFFFFFF),
            Color(0xFFFFFF00),
            Color(0xFF1A0033),
            Color(0xFF00FF66)
        )

        testAccents.forEach { accent ->
            listOf(true, false).forEach { isDark ->
                val scheme = KimoColorEngine.buildCustomAccentColorScheme(accent, isDark = isDark)
                val onPrimaryContrast = KimoColorEngine.contrastRatio(scheme.onPrimary, scheme.primary)
                val primaryOnSurfaceContrast = KimoColorEngine.contrastRatio(scheme.primary, scheme.surface)

                assertTrue(
                    "Expected onPrimary/primary contrast >= 4.5 for $accent (isDark=$isDark), got $onPrimaryContrast",
                    onPrimaryContrast >= 4.5f
                )
                assertTrue(
                    "Expected primary/surface contrast >= 4.5 for $accent (isDark=$isDark), got $primaryOnSurfaceContrast",
                    primaryOnSurfaceContrast >= 4.5f
                )
            }
        }
    }

    @Test
    fun colorToHslAndArgb_roundTripsAccurately() {
        val swatches = listOf(
            KimoPalette.IceCyan,
            KimoPalette.MintGlow,
            KimoPalette.LavenderAccent,
            KimoPalette.HardwareRed
        )
        swatches.forEach { original ->
            val argb = KimoColorEngine.colorToArgbLong(original)
            val restored = KimoColorEngine.colorFromArgbLong(argb)
            assertEquals(original, restored)

            val (h, s, l) = KimoColorEngine.colorToHsl(original)
            val fromHsl = KimoColorEngine.hslToColor(h, s, l)
            assertEquals(original.red, fromHsl.red, 0.02f)
            assertEquals(original.green, fromHsl.green, 0.02f)
            assertEquals(original.blue, fromHsl.blue, 0.02f)
        }
    }

    @Test
    fun motionTokens_storeReducedMotionFlagAndDefaults() {
        val normal = KimoMotionTokens(reducedMotion = false)
        val reduced = KimoMotionTokens(reducedMotion = true)

        assertTrue(normal.fastDurationMs > 100)
        assertTrue(normal.standardDurationMs > 150)
        assertTrue(reduced.reducedMotion)
    }

    @Test
    fun layoutTokens_meetMinimumAccessibilityTouchTargets() {
        assertTrue(KimoSpacing.minTouchTarget >= 48.dp)
        assertTrue(DefaultKimoLayoutTokens.spacing.minTouchTarget >= 48.dp)
        assertTrue(DefaultKimoLayoutTokens.controlHeight.comfortable >= 48.dp)
    }

    @Test
    fun themeEnums_haveNonBlankLabels() {
        assertTrue(ThemeMode.entries.all { it.label.isNotBlank() })
        assertTrue(AccentPalette.entries.all { it.label.isNotBlank() })
    }
}

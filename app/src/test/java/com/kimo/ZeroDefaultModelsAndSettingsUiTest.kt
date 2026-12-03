package com.kimo

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.kimo.application.KimoContainer
import com.kimo.core.asr.AsrLanguage
import com.kimo.core.database.AppSettings
import com.kimo.core.model.ModelCategory
import com.kimo.core.storage.ModelRegistryRepository
import com.kimo.feature.camera.domain.model.CameraUiState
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
@Config(sdk = [36])
class ZeroDefaultModelsAndSettingsUiTest {

    @Test
    fun appSettingsAndCameraUiStateDefaultToZeroSelectedModels() {
        val defaults = AppSettings()
        assertNull("Speech ASR model must have no default", defaults.selectedAsrModelId)
        assertNull("Vision model must have no default", defaults.selectedVisionModelId)
        assertNull("Custom accent tint defaults to null (Auto)", defaults.customAccentArgb)

        val cameraDefaults = CameraUiState()
        assertNull(cameraDefaults.selectedVisionModelId)
        assertNull(cameraDefaults.selectedVisionModelLabel)
    }

    @Test
    fun catalogIncludesOriserveHinglishSwiftAndApexWithZeroStarterDefaults() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val container = KimoContainer(context)
        val catalog = container.modelRegistryRepository.catalog

        val swift = catalog.firstOrNull { it.id == "oriserve_hinglish_swift_onnx" }
        val apex = catalog.firstOrNull { it.id == "oriserve_hinglish_apex_onnx" }

        assertNotNull("Oriserve Hinglish Swift (~250 MB) must be in catalog", swift)
        assertNotNull("Oriserve Hinglish Apex (~750 MB) must be in catalog", apex)
        assertEquals(250.0, swift!!.approxSizeMb, 0.5)
        assertEquals(750.0, apex!!.approxSizeMb, 0.5)
        assertEquals(ModelCategory.SPEECH_TO_TEXT, swift.category)
        assertEquals(ModelCategory.SPEECH_TO_TEXT, apex.category)

        val speechAndVision = catalog.filter {
            it.category == ModelCategory.SPEECH_TO_TEXT || it.category == ModelCategory.VISION
        }
        assertTrue(speechAndVision.isNotEmpty())
        assertFalse(
            "No Speech or Vision pack should be marked as a default/recommended starter",
            speechAndVision.any { it.isRecommendedStarter }
        )

        // Strict zero-default ASR resolution: null preferredModelId must never fall back to Whisper
        assertNull(container.resolveInstalledWhisperModelFiles(AsrLanguage.AUTO, null))
        assertNull(container.resolveInstalledWhisperModelFiles(AsrLanguage.ENGLISH, ""))
    }
}

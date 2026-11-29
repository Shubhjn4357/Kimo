package com.kimo

import android.content.ComponentCallbacks2
import com.kimo.core.ai.ModelDownloadManager
import com.kimo.data.modelcatalog.ModelRecommendationEngine
import com.kimo.data.modeldownload.ModelLifecycleManager
import com.kimo.domain.model.DeviceCapabilityProfile
import com.kimo.domain.model.MarketplaceModelSpec
import com.kimo.domain.model.ModelLifecycleState
import com.kimo.domain.model.ModelRecommendation
import com.kimo.domain.model.ModelRuntimeKind
import com.kimo.domain.model.ModelTask
import com.kimo.domain.model.RecommendationTier
import com.kimo.domain.repository.ModelMarketplaceRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase8To9ModelMarketplaceUnitTest {

    private val testCatalog = listOf(
        MarketplaceModelSpec(
            id = "asr_tiny", name = "ASR Tiny", provider = "Test", version = "1.0",
            downloadUrl = "https://example.com/tiny.bin", pinnedRevision = "r1",
            expectedSha256 = null, sizeBytes = 40_000_000L, licenseName = "MIT",
            runtime = ModelRuntimeKind.SHERPA_ONNX, supportedAbis = listOf("arm64-v8a"),
            supportedTasks = listOf(ModelTask.AUTO_SUBTITLES), supportedLanguages = listOf("en"),
            ramRequirementMb = 160, storageRequirementMb = 50, minAndroidSdk = 24
        ),
        MarketplaceModelSpec(
            id = "asr_balanced", name = "ASR Balanced", provider = "Test", version = "1.0",
            downloadUrl = "https://example.com/bal.bin", pinnedRevision = "r1",
            expectedSha256 = null, sizeBytes = 80_000_000L, licenseName = "Apache-2.0",
            runtime = ModelRuntimeKind.CACTUS_LOCAL, supportedAbis = listOf("arm64-v8a"),
            supportedTasks = listOf(ModelTask.AUTO_SUBTITLES), supportedLanguages = listOf("en", "hi"),
            ramRequirementMb = 240, storageRequirementMb = 90, minAndroidSdk = 24
        ),
        MarketplaceModelSpec(
            id = "asr_large", name = "ASR Large", provider = "Test", version = "1.0",
            downloadUrl = "https://example.com/large.bin", pinnedRevision = "r1",
            expectedSha256 = null, sizeBytes = 250_000_000L, licenseName = "MIT",
            runtime = ModelRuntimeKind.SHERPA_ONNX, supportedAbis = listOf("arm64-v8a"),
            supportedTasks = listOf(ModelTask.AUTO_SUBTITLES), supportedLanguages = listOf("en", "multi"),
            ramRequirementMb = 1600, storageRequirementMb = 300, minAndroidSdk = 26
        ),
        MarketplaceModelSpec(
            id = "tts_hindi", name = "Hindi Voice", provider = "Test", version = "1.0",
            downloadUrl = "https://example.com/hi.onnx", pinnedRevision = "r1",
            expectedSha256 = null, sizeBytes = 60_000_000L, licenseName = "MIT",
            runtime = ModelRuntimeKind.ONNX_RUNTIME, supportedAbis = listOf("arm64-v8a"),
            supportedTasks = listOf(ModelTask.VOICEOVER_TTS), supportedLanguages = listOf("hi"),
            ramRequirementMb = 180, storageRequirementMb = 70, minAndroidSdk = 24
        )
    )

    @Test
    fun taskRecommendation_filtersStrictlyByTaskAndDeviceRam() {
        val midRangeDevice = DeviceCapabilityProfile(
            totalRamMb = 4096, availableRamMb = 1800, availableStorageMb = 4000,
            androidApiLevel = 33, supportedAbis = listOf("arm64-v8a"), cpuCores = 8
        )
        val recs = ModelRecommendationEngine.recommendForTask(
            task = ModelTask.AUTO_SUBTITLES,
            catalog = testCatalog,
            device = midRangeDevice,
            lifecycleStates = emptyMap(),
            languageCode = "en"
        )

        assertTrue(recs.none { it.model.id == "tts_hindi" }) // never suggest irrelevant TTS for subtitles
        assertEquals(3, recs.size)
        assertEquals(RecommendationTier.RECOMMENDED, recs.first { it.model.id == "asr_balanced" }.tier)
        assertEquals(RecommendationTier.GOOD, recs.first { it.model.id == "asr_tiny" }.tier)
        assertEquals(RecommendationTier.BEST, recs.first { it.model.id == "asr_large" }.tier)

        val lowRamDevice = midRangeDevice.copy(totalRamMb = 2048, availableRamMb = 600)
        val lowRamRecs = ModelRecommendationEngine.recommendForTask(
            task = ModelTask.AUTO_SUBTITLES,
            catalog = testCatalog,
            device = lowRamDevice,
            lifecycleStates = emptyMap()
        )
        assertFalse(lowRamRecs.first { it.model.id == "asr_large" }.isCompatible)
    }

    @Test
    fun consentSummary_calculatesExactStorageAndDependencies() {
        val summary = ModelRecommendationEngine.buildConsentSummary(
            spec = testCatalog[1].copy(dependencies = listOf("asr_tiny")),
            catalog = testCatalog,
            availableStorageBytes = 500L * 1024L * 1024L,
            wifiOnlyConfigured = true,
            isInstalled = { false }
        )
        assertEquals(120_000_000L, summary.totalAdditionalBytes)
        assertTrue(summary.hasSufficientStorage)
        assertEquals(listOf("asr_tiny"), summary.dependencyIds)
    }

    @Test
    fun lifecycleManager_preventsConcurrentHeavyweightLoadsOnLowMemoryDevice() = runTest {
        var freeMb = 700
        val fakeRepo = object : ModelMarketplaceRepository {
            override val catalog: List<MarketplaceModelSpec> = testCatalog
            private val _states = MutableStateFlow(
                mapOf(
                    "asr_balanced" to ModelLifecycleState.READY,
                    "asr_large" to ModelLifecycleState.READY
                )
            )
            override val lifecycleStates: StateFlow<Map<String, ModelLifecycleState>> = _states.asStateFlow()
            override fun recommendModelsForTask(task: ModelTask, device: DeviceCapabilityProfile, languageCode: String?) = emptyList<ModelRecommendation>()
            override suspend fun updateModelState(modelId: String, state: ModelLifecycleState) {
                _states.update { it + (modelId to state) }
            }
        }

        val manager = ModelLifecycleManager(fakeRepo) { freeMb }
        val heavy1 = testCatalog[2].copy(id = "heavy_1", ramRequirementMb = 400)
        val heavy2 = testCatalog[2].copy(id = "heavy_2", ramRequirementMb = 400)
        fakeRepo.updateModelState("heavy_1", ModelLifecycleState.READY)
        fakeRepo.updateModelState("heavy_2", ModelLifecycleState.READY)

        assertTrue(manager.acquireModel(heavy1).isSuccess)
        // Heavy 1 is RUNNING, freeMb=700 < 400+320 => concurrent heavy load blocked
        assertTrue(manager.acquireModel(heavy2).isFailure)

        // Once Heavy 1 finishes execution (idle), Heavy 2 evicts Heavy 1 cleanly and loads
        manager.releaseExecution("heavy_1")
        assertTrue(manager.acquireModel(heavy2).isSuccess)
        assertFalse(manager.loadedModelIds().contains("heavy_1"))

        manager.releaseExecution("heavy_2")
        manager.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW)
        assertTrue(manager.loadedModelIds().isEmpty())
    }

    @Test
    fun sha256Verification_rejectsMismatchedDigest() {
        val sample = "offline-model-weights".toByteArray()
        val digest = ModelDownloadManager.computeBytesSha256(sample)
        assertTrue(ModelDownloadManager.verifySha256(digest, digest))
        assertFalse(ModelDownloadManager.verifySha256(digest, "0".repeat(64)))
    }
}

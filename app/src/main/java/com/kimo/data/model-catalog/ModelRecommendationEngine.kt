package com.kimo.data.modelcatalog

import com.kimo.domain.model.DeviceCapabilityProfile
import com.kimo.domain.model.MarketplaceModelSpec
import com.kimo.domain.model.ModelBenchmarkProfile
import com.kimo.domain.model.ModelLifecycleState
import com.kimo.domain.model.ModelRecommendation
import com.kimo.domain.model.ModelTask
import com.kimo.domain.model.RecommendationTier

data class PreDownloadConsentSummary(
    val modelId: String,
    val modelName: String,
    val version: String,
    val exactSizeBytes: Long,
    val dependenciesBytes: Long,
    val totalAdditionalBytes: Long,
    val availableStorageBytes: Long,
    val expectedRemainingBytes: Long,
    val hasSufficientStorage: Boolean,
    val wifiOnlyConfigured: Boolean,
    val licenseName: String,
    val dependencyIds: List<String>
)

/**
 * Hardware-aware, task-scoped recommendation engine assigning GOOD / RECOMMENDED / BEST
 * tiers strictly from device capabilities, ABI/SDK/RAM/storage constraints, and any
 * locally measured benchmark history (never fabricating speeds).
 */
object ModelRecommendationEngine {

    fun recommendForTask(
        task: ModelTask,
        catalog: List<MarketplaceModelSpec>,
        device: DeviceCapabilityProfile,
        lifecycleStates: Map<String, ModelLifecycleState>,
        measuredBenchmarks: Map<String, ModelBenchmarkProfile> = emptyMap(),
        languageCode: String? = null
    ): List<ModelRecommendation> {
        val taskCandidates = catalog.filter { spec ->
            task in spec.supportedTasks && matchesLanguage(spec, languageCode)
        }
        if (taskCandidates.isEmpty()) return emptyList()

        val enriched = taskCandidates.map { spec ->
            val measured = measuredBenchmarks[spec.id]
            if (measured != null && measured.sampleCount > 0) {
                spec.copy(benchmarkProfile = measured)
            } else {
                spec
            }
        }

        val evaluations = enriched.map { spec ->
            val compat = evaluateCompatibility(spec, device)
            Triple(spec, compat.first, compat.second)
        }

        val compatible = evaluations.filter { it.second }
        val sortedByCost = compatible.sortedWith(
            compareBy<Triple<MarketplaceModelSpec, Boolean, String>> { it.first.ramRequirementMb }
                .thenBy { it.first.sizeBytes }
        )

        val goodId = sortedByCost.firstOrNull()?.first?.id
        val bestId = compatible.maxByOrNull { (spec, _, _) ->
            qualityRankScore(spec)
        }?.first?.id

        val recommendedId = chooseBalancedModelId(compatible, device, goodId, bestId)

        return evaluations.map { (spec, isCompat, notes) ->
            val tier = when (spec.id) {
                recommendedId -> RecommendationTier.RECOMMENDED
                bestId -> RecommendationTier.BEST
                goodId -> RecommendationTier.GOOD
                else -> if (spec.ramRequirementMb <= 180) RecommendationTier.GOOD else RecommendationTier.BEST
            }
            ModelRecommendation(
                model = spec,
                tier = tier,
                isCompatible = isCompat,
                compatibilityNotes = notes,
                installState = lifecycleStates[spec.id] ?: ModelLifecycleState.UNLOADED
            )
        }.sortedWith(
            compareByDescending<ModelRecommendation> { it.isCompatible }
                .thenBy { tierOrder(it.tier) }
                .thenBy { it.model.sizeBytes }
        )
    }

    fun buildConsentSummary(
        spec: MarketplaceModelSpec,
        catalog: List<MarketplaceModelSpec>,
        availableStorageBytes: Long,
        wifiOnlyConfigured: Boolean,
        isInstalled: (String) -> Boolean
    ): PreDownloadConsentSummary {
        val missingDeps = spec.dependencies.mapNotNull { depId ->
            catalog.firstOrNull { it.id == depId }?.takeIf { !isInstalled(it.id) }
        }
        val depBytes = missingDeps.sumOf { it.sizeBytes }
        val totalAdd = spec.sizeBytes + depBytes
        val safetyReserveBytes = 64L * 1024L * 1024L
        val remaining = (availableStorageBytes - totalAdd).coerceAtLeast(0L)
        return PreDownloadConsentSummary(
            modelId = spec.id,
            modelName = spec.name,
            version = spec.version,
            exactSizeBytes = spec.sizeBytes,
            dependenciesBytes = depBytes,
            totalAdditionalBytes = totalAdd,
            availableStorageBytes = availableStorageBytes,
            expectedRemainingBytes = remaining,
            hasSufficientStorage = availableStorageBytes >= totalAdd + safetyReserveBytes,
            wifiOnlyConfigured = wifiOnlyConfigured,
            licenseName = spec.licenseName,
            dependencyIds = missingDeps.map { it.id }
        )
    }

    fun evaluateCompatibility(
        spec: MarketplaceModelSpec,
        device: DeviceCapabilityProfile
    ): Pair<Boolean, String> {
        if (device.androidApiLevel < spec.minAndroidSdk) {
            return false to "Requires Android API ${spec.minAndroidSdk} (device API ${device.androidApiLevel})"
        }
        val abiMatch = spec.supportedAbis.isEmpty() ||
            spec.supportedAbis.contains("noarch") ||
            spec.supportedAbis.any { it in device.supportedAbis }
        if (!abiMatch) {
            return false to "Incompatible ABI (requires ${spec.supportedAbis.joinToString("/")})"
        }
        if (spec.ramRequirementMb > 0 && device.totalRamMb > 0 && spec.ramRequirementMb > (device.totalRamMb * 0.65f)) {
            return false to "Exceeds device RAM budget (${spec.ramRequirementMb} MB needed)"
        }
        if (spec.ramRequirementMb > 0 && device.availableRamMb > 0 && spec.ramRequirementMb > device.availableRamMb + 256) {
            return false to "Low free RAM (${device.availableRamMb} MB free, ${spec.ramRequirementMb} MB needed)"
        }
        if (spec.storageRequirementMb > 0 && device.availableStorageMb < spec.storageRequirementMb + 64L) {
            return false to "Needs ${spec.storageRequirementMb} MB free storage (${device.availableStorageMb} MB available)"
        }
        val perfNote = if (spec.benchmarkProfile.sampleCount > 0 && spec.benchmarkProfile.measuredLatencyMsFor10sClip != null) {
            "Compatible • Measured ${spec.benchmarkProfile.measuredLatencyMsFor10sClip}ms / 10s clip"
        } else {
            "Compatible • ${spec.ramRequirementMb} MB RAM est."
        }
        return true to perfNote
    }

    private fun chooseBalancedModelId(
        compatible: List<Triple<MarketplaceModelSpec, Boolean, String>>,
        device: DeviceCapabilityProfile,
        goodId: String?,
        bestId: String?
    ): String? {
        if (compatible.isEmpty()) return null
        if (compatible.size == 1) return compatible.first().first.id
        // If device has tight RAM (< 1500 MB free), recommend the lightweight/balanced model instead of heavy packs
        val budgetRamMb = (device.availableRamMb * 0.65f).toInt().coerceAtLeast(180)
        val withinBudget = compatible
            .map { it.first }
            .filter { it.ramRequirementMb <= budgetRamMb }
        val pool = withinBudget.ifEmpty { compatible.map { it.first } }
        // Prefer balanced downloadable pack over zero-footprint pure-Kotlin fallback when RAM allows,
        // unless pool only contains built-in or device is low-RAM.
        val middleCandidate = pool
            .sortedBy { qualityRankScore(it) }
            .let { list ->
                if (list.size >= 3) list[list.size / 2]
                else list.lastOrNull { it.id != goodId } ?: list.first()
            }
        return middleCandidate.id ?: bestId ?: goodId
    }

    private fun qualityRankScore(spec: MarketplaceModelSpec): Float {
        val measuredBoost = spec.benchmarkProfile.measuredTokensOrFramesPerSec?.let { 10f } ?: 0f
        val sizeScore = (spec.sizeBytes / (1024f * 1024f)).coerceAtMost(400f)
        val nonFallbackBonus = if (spec.sizeBytes > 0L) 25f else 0f
        return sizeScore + nonFallbackBonus + measuredBoost
    }

    private fun matchesLanguage(spec: MarketplaceModelSpec, languageCode: String?): Boolean {
        if (languageCode.isNullOrBlank()) return true
        val norm = languageCode.trim().lowercase()
        return spec.supportedLanguages.any {
            val s = it.lowercase()
            s == "multi" || s == norm || s.startsWith("$norm-") || norm.startsWith("$s-")
        }
    }

    private fun tierOrder(tier: RecommendationTier): Int = when (tier) {
        RecommendationTier.RECOMMENDED -> 0
        RecommendationTier.BEST -> 1
        RecommendationTier.GOOD -> 2
    }
}

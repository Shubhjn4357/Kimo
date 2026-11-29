package com.kimo.data.modeldownload

import android.content.ComponentCallbacks2
import com.kimo.domain.model.MarketplaceModelSpec
import com.kimo.domain.model.ModelLifecycleState
import com.kimo.domain.repository.ModelMarketplaceRepository
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Phase 9 Model Lifecycle & Memory Pressure Manager.
 * Tracks READY -> LOADING -> RUNNING -> UNLOADING transitions and prevents simultaneous
 * loading of heavyweight models on low-memory devices.
 */
class ModelLifecycleManager(
    private val marketplaceRepository: ModelMarketplaceRepository,
    private val availableMemoryMbProvider: () -> Int
) {
    private val mutex = Mutex()
    private val activeLoadedIds = ConcurrentHashMap<String, LoadedHandle>()

    data class LoadedHandle(
        val modelId: String,
        val ramRequirementMb: Int,
        val loadedAtMs: Long,
        var lastUsedAtMs: Long,
        var isRunning: Boolean
    )

    suspend fun acquireModel(spec: MarketplaceModelSpec): Result<LoadedHandle> = mutex.withLock {
        val currentState = marketplaceRepository.lifecycleStates.value[spec.id] ?: ModelLifecycleState.UNLOADED
        if (currentState == ModelLifecycleState.DOWNLOADING ||
            currentState == ModelLifecycleState.VERIFYING ||
            currentState == ModelLifecycleState.INSTALLING
        ) {
            return Result.failure(IllegalStateException("${spec.name} is still installing."))
        }
        if (currentState == ModelLifecycleState.FAILED) {
            return Result.failure(IllegalStateException("${spec.name} failed verification. Re-download required."))
        }

        val existing = activeLoadedIds[spec.id]
        if (existing != null) {
            existing.lastUsedAtMs = System.currentTimeMillis()
            existing.isRunning = true
            marketplaceRepository.updateModelState(spec.id, ModelLifecycleState.RUNNING)
            return Result.success(existing)
        }

        val freeMb = availableMemoryMbProvider()
        val isHeavy = spec.ramRequirementMb >= HEAVYWEIGHT_THRESHOLD_MB
        if (isHeavy) {
            // Evict any idle loaded heavyweight models first to protect device memory
            evictIdleHeavyweightModelsLocked(excludeId = spec.id)
            val runningHeavyCount = activeLoadedIds.values.count {
                it.isRunning && it.ramRequirementMb >= HEAVYWEIGHT_THRESHOLD_MB
            }
            if (runningHeavyCount > 0 && freeMb < spec.ramRequirementMb + LOW_MEM_SAFETY_BUFFER_MB) {
                return Result.failure(
                    IllegalStateException(
                        "Cannot load ${spec.name} concurrently with another active heavyweight model (free RAM: ${freeMb}MB)."
                    )
                )
            }
            if (freeMb < spec.ramRequirementMb + MINIMUM_HEADROOM_MB) {
                return Result.failure(
                    IllegalStateException(
                        "Insufficient RAM to load ${spec.name} (${spec.ramRequirementMb}MB needed, ${freeMb}MB free)."
                    )
                )
            }
        }

        marketplaceRepository.updateModelState(spec.id, ModelLifecycleState.LOADING)
        val now = System.currentTimeMillis()
        val handle = LoadedHandle(
            modelId = spec.id,
            ramRequirementMb = spec.ramRequirementMb,
            loadedAtMs = now,
            lastUsedAtMs = now,
            isRunning = true
        )
        activeLoadedIds[spec.id] = handle
        marketplaceRepository.updateModelState(spec.id, ModelLifecycleState.RUNNING)
        return Result.success(handle)
    }

    suspend fun releaseExecution(modelId: String) = mutex.withLock {
        val handle = activeLoadedIds[modelId] ?: return@withLock
        handle.isRunning = false
        handle.lastUsedAtMs = System.currentTimeMillis()
        marketplaceRepository.updateModelState(modelId, ModelLifecycleState.READY)
    }

    suspend fun unloadModel(modelId: String) = mutex.withLock {
        if (activeLoadedIds.containsKey(modelId)) {
            marketplaceRepository.updateModelState(modelId, ModelLifecycleState.UNLOADING)
            activeLoadedIds.remove(modelId)
            marketplaceRepository.updateModelState(modelId, ModelLifecycleState.READY)
        }
    }

    suspend fun onTrimMemory(level: Int) = mutex.withLock {
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            evictIdleHeavyweightModelsLocked(excludeId = null, forceAllIdle = true)
        }
    }

    fun loadedModelIds(): Set<String> = activeLoadedIds.keys.toSet()

    private suspend fun evictIdleHeavyweightModelsLocked(excludeId: String?, forceAllIdle: Boolean = false) {
        val victims = activeLoadedIds.values
            .filter {
                it.modelId != excludeId &&
                    !it.isRunning &&
                    (forceAllIdle || it.ramRequirementMb >= HEAVYWEIGHT_THRESHOLD_MB)
            }
            .sortedBy { it.lastUsedAtMs }

        for (victim in victims) {
            marketplaceRepository.updateModelState(victim.modelId, ModelLifecycleState.UNLOADING)
            activeLoadedIds.remove(victim.modelId)
            marketplaceRepository.updateModelState(victim.modelId, ModelLifecycleState.READY)
        }
    }

    companion object {
        const val HEAVYWEIGHT_THRESHOLD_MB = 250
        const val LOW_MEM_SAFETY_BUFFER_MB = 320
        const val MINIMUM_HEADROOM_MB = 128
    }
}

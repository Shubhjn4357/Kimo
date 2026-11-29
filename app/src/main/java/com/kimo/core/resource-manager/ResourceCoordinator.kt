package com.kimo.core.resourcemanager

import android.app.ActivityManager
import android.content.Context
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.StatFs
import com.kimo.domain.common.DomainError
import com.kimo.domain.common.DomainErrorCode
import com.kimo.domain.common.OperationResult
import com.kimo.domain.repository.ProcessingPriority
import com.kimo.domain.repository.ResourceCoordinatorPort
import com.kimo.domain.repository.ResourceSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.ConcurrentHashMap

/**
 * Abstraction for sampling device RAM, thermal state, battery, and free storage so
 * [ResourceCoordinator] is both accurate on Android hardware and 100% unit-testable on JVM.
 */
fun interface DeviceMetricsProvider {
    fun sample(isForeground: Boolean): ResourceSnapshot
}

class AndroidDeviceMetricsProvider(private val context: Context) : DeviceMetricsProvider {
    override fun sample(isForeground: Boolean): ResourceSnapshot {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)
        val availRamMb = ((memInfo.availMem / (1024L * 1024L)).toInt()).coerceAtLeast(128)
        val totalRamMb = ((memInfo.totalMem / (1024L * 1024L)).toInt()).coerceAtLeast(availRamMb)
        val isLowMemory = memInfo.lowMemory || availRamMb < 450

        val thermalCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
                pm?.currentThermalStatus ?: PowerManager.THERMAL_STATUS_NONE
            }.getOrDefault(0)
        } else {
            0
        }
        // THERMAL_STATUS_MODERATE = 2, SEVERE = 3, CRITICAL = 4
        val isThermalThrottled = thermalCode >= 2

        val storageMb = runCatching {
            val stat = StatFs(context.filesDir.absolutePath)
            stat.availableBytes / (1024L * 1024L)
        }.getOrDefault(2048L)

        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val batteryPct = runCatching {
            bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        }.getOrNull()?.takeIf { it in 0..100 } ?: 100
        val isCharging = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                bm?.isCharging == true
            } else {
                false
            }
        }.getOrDefault(false)

        return ResourceSnapshot(
            availableMemoryMb = availRamMb,
            totalMemoryMb = totalRamMb,
            isLowMemory = isLowMemory,
            thermalStatusCode = thermalCode,
            isThermalThrottled = isThermalThrottled,
            availableStorageMb = storageMb,
            batteryPercent = batteryPct,
            isCharging = isCharging,
            isAppForeground = isForeground
        )
    }
}

/**
 * Phase 15 Resource-Aware Processing Coordinator.
 * Enforces priority ordering (Interactive Playback > Editing > User Inference > Background Analysis >
 * Thumbnails > Cache Maintenance), bounded decoder/analysis concurrency, thermal/RAM throttling,
 * low-storage gating, and stale job cancellation.
 */
class ResourceCoordinator(
    private val metricsProvider: DeviceMetricsProvider,
    maxBackgroundSlots: Int = 2
) : ResourceCoordinatorPort {

    @Volatile
    private var appForeground: Boolean = true

    private val _snapshot = MutableStateFlow(metricsProvider.sample(true))
    override val snapshot: StateFlow<ResourceSnapshot> = _snapshot.asStateFlow()

    private val interactiveGate = Semaphore(permits = 2)
    private val heavyAnalysisGate = Semaphore(permits = maxBackgroundSlots.coerceIn(1, 2))
    private val singleDecodeGate = Semaphore(permits = 1)
    private val activeJobsByTag = ConcurrentHashMap<String, Job>()

    override fun refreshSnapshot() {
        _snapshot.value = metricsProvider.sample(appForeground)
    }

    fun setAppForeground(foreground: Boolean) {
        appForeground = foreground
        refreshSnapshot()
    }

    override fun recommendedConcurrency(priority: ProcessingPriority): Int {
        val snap = _snapshot.value
        return when (priority) {
            ProcessingPriority.INTERACTIVE_PLAYBACK,
            ProcessingPriority.INTERACTIVE_EDITING -> 2
            ProcessingPriority.USER_REQUESTED_INFERENCE,
            ProcessingPriority.BACKGROUND_ANALYSIS -> {
                when {
                    snap.isLowMemory || snap.isThermalThrottled -> 1
                    !snap.isCharging && snap.batteryPercent in 1..15 -> 1
                    snap.totalMemoryMb >= 6_000 -> 2
                    else -> 1
                }
            }
            ProcessingPriority.THUMBNAIL_GENERATION,
            ProcessingPriority.CACHE_MAINTENANCE -> 1
        }
    }

    fun verifyPreflightResources(
        requiredStorageMb: Long = 120L,
        requiredRamMb: Int = 260
    ): OperationResult<ResourceSnapshot> {
        refreshSnapshot()
        val snap = _snapshot.value
        if (snap.availableStorageMb < requiredStorageMb) {
            return OperationResult.Failure(
                DomainError(
                    code = DomainErrorCode.INSUFFICIENT_STORAGE,
                    message = "Low storage (${snap.availableStorageMb} MB free). Free at least $requiredStorageMb MB to continue."
                )
            )
        }
        if (snap.isLowMemory && snap.availableMemoryMb < requiredRamMb) {
            return OperationResult.Failure(
                DomainError(
                    code = DomainErrorCode.LOW_MEMORY,
                    message = "Low available memory (${snap.availableMemoryMb} MB). Close other apps and try again."
                )
            )
        }
        return OperationResult.Success(snap)
    }

    fun cancelTag(taskTag: String) {
        activeJobsByTag.remove(taskTag)?.cancel(CancellationException("Replaced by newer task ($taskTag)"))
    }

    fun cancelAllBackgroundTasks() {
        val keys = activeJobsByTag.keys.toList()
        keys.forEach { key ->
            if (key.startsWith("bg_") || key.startsWith("thumb_") || key.startsWith("cache_")) {
                cancelTag(key)
            }
        }
    }

    override suspend fun <T> schedule(
        priority: ProcessingPriority,
        taskTag: String,
        block: suspend () -> T
    ): T {
        refreshSnapshot()
        // Replace any stale task using the exact same tag
        val currentJob = currentCoroutineContext().job
        activeJobsByTag.put(taskTag, currentJob)?.let { previous ->
            if (previous != currentJob && previous.isActive) {
                previous.cancel(CancellationException("Superseded by newer task: $taskTag"))
            }
        }

        val gate = when (priority) {
            ProcessingPriority.INTERACTIVE_PLAYBACK,
            ProcessingPriority.INTERACTIVE_EDITING -> interactiveGate
            ProcessingPriority.USER_REQUESTED_INFERENCE,
            ProcessingPriority.BACKGROUND_ANALYSIS -> {
                if (recommendedConcurrency(priority) <= 1) singleDecodeGate else heavyAnalysisGate
            }
            ProcessingPriority.THUMBNAIL_GENERATION,
            ProcessingPriority.CACHE_MAINTENANCE -> singleDecodeGate
        }

        return try {
            gate.withPermit {
                block()
            }
        } finally {
            activeJobsByTag.remove(taskTag, currentJob)
        }
    }

    companion object {
        fun createAndroid(context: Context): ResourceCoordinator {
            return ResourceCoordinator(AndroidDeviceMetricsProvider(context.applicationContext))
        }
    }
}

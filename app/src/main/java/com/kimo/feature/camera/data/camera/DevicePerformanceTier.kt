package com.kimo.feature.camera.data.camera

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.util.Size
import androidx.camera.lifecycle.ProcessCameraProvider
import com.google.common.util.concurrent.ListenableFuture
import com.kimo.feature.camera.domain.model.CameraResolution

/**
 * Runtime device performance classification modeled after Snapchat's Project Mushroom:
 * automatically scales analysis buffers, ML frame cadence, and Fast Snap capture edges
 * on budget/low-RAM devices (<= 4 GB RAM or Android low-RAM flag) while unlocking full
 * fidelity on mid-range and flagship hardware.
 */
enum class PerformanceTier {
    BUDGET,
    STANDARD
}

data class DevicePerformanceProfile(
    val tier: PerformanceTier,
    val analysisWidth: Int,
    val analysisHeight: Int,
    val fastSnapMaxEdge: Int,
    val mlFrameSkipMod: Int,
    val defaultVideoResolution: CameraResolution,
    val isLowRamOrBudget: Boolean
) {
    val analysisSize: Size
        get() = Size(analysisWidth, analysisHeight)
}

object DevicePerformanceTierResolver {
    private const val BUDGET_RAM_THRESHOLD_BYTES = 4_300_000_000L

    fun resolve(context: Context): DevicePerformanceProfile {
        val am = runCatching {
            context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        }.getOrNull()
        val memInfo = ActivityManager.MemoryInfo()
        val totalRamBytes = if (am != null) {
            runCatching { am.getMemoryInfo(memInfo); memInfo.totalMem }.getOrDefault(6_000_000_000L)
        } else {
            6_000_000_000L
        }
        val lowRamFlag = am?.isLowRamDevice == true
        return fromDeviceMetrics(
            isLowRamDevice = lowRamFlag,
            totalMemoryBytes = totalRamBytes,
            sdkInt = Build.VERSION.SDK_INT
        )
    }

    internal fun fromDeviceMetrics(
        isLowRamDevice: Boolean,
        totalMemoryBytes: Long,
        sdkInt: Int = Build.VERSION.SDK_INT
    ): DevicePerformanceProfile {
        val isBudget = isLowRamDevice || (totalMemoryBytes in 1L..BUDGET_RAM_THRESHOLD_BYTES) || sdkInt < Build.VERSION_CODES.O
        return if (isBudget) {
            DevicePerformanceProfile(
                tier = PerformanceTier.BUDGET,
                analysisWidth = 320,
                analysisHeight = 180,
                fastSnapMaxEdge = 1280,
                mlFrameSkipMod = 2,
                defaultVideoResolution = CameraResolution.HD_720P,
                isLowRamOrBudget = true
            )
        } else {
            DevicePerformanceProfile(
                tier = PerformanceTier.STANDARD,
                analysisWidth = 640,
                analysisHeight = 360,
                fastSnapMaxEdge = 1920,
                mlFrameSkipMod = 1,
                defaultVideoResolution = CameraResolution.FHD_1080P,
                isLowRamOrBudget = false
            )
        }
    }
}

/**
 * Cold-start CameraX provider warmup singleton triggered in [com.kimo.application.KimoApplication.onCreate]
 * before Compose finishes its first layout pass, eliminating cold camera open latency.
 */
object CameraWarmupHolder {
    @Volatile
    private var cachedProviderFuture: ListenableFuture<ProcessCameraProvider>? = null

    @Volatile
    private var cachedProfile: DevicePerformanceProfile? = null

    fun isWarmedUp(): Boolean = cachedProviderFuture != null

    fun warmup(context: Context) {
        val appContext = context.applicationContext ?: context
        if (cachedProfile == null) {
            cachedProfile = runCatching { DevicePerformanceTierResolver.resolve(appContext) }.getOrNull()
        }
        if (cachedProviderFuture == null) {
            cachedProviderFuture = runCatching {
                ProcessCameraProvider.getInstance(appContext)
            }.getOrNull()
        }
    }

    fun getOrRequestProviderFuture(context: Context): ListenableFuture<ProcessCameraProvider> {
        val appContext = context.applicationContext ?: context
        val existing = cachedProviderFuture
        if (existing != null) return existing
        return ProcessCameraProvider.getInstance(appContext).also {
            cachedProviderFuture = it
        }
    }

    fun profile(context: Context): DevicePerformanceProfile {
        val existing = cachedProfile
        if (existing != null) return existing
        return DevicePerformanceTierResolver.resolve(context.applicationContext ?: context).also {
            cachedProfile = it
        }
    }
}

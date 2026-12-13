package com.kimo.core.export

import android.os.StatFs
import java.io.File
import kotlin.math.ceil

data class ExportDiskCheckResult(
    val hasEnoughSpace: Boolean,
    val estimatedOutputBytes: Long,
    val requiredFreeBytes: Long,
    val availableBytes: Long
) {
    val estimatedMb: Long get() = ceil(estimatedOutputBytes / (1024.0 * 1024.0)).toLong().coerceAtLeast(1L)
    val requiredMb: Long get() = ceil(requiredFreeBytes / (1024.0 * 1024.0)).toLong().coerceAtLeast(1L)
    val availableMb: Long get() = (availableBytes / (1024L * 1024L)).coerceAtLeast(0L)

    fun failureMessage(): String =
        "Not enough storage to export (${requiredMb} MB needed, ${availableMb} MB free). Free space in Settings or switch to 720p."
}

/**
 * Estimates exported MP4 size and verifies available disk space before starting Media3 Transformer.
 */
object ExportDiskSpaceChecker {

    private const val MIN_HEADROOM_BYTES = 48L * 1024L * 1024L
    private const val AUDIO_FALLBACK_BPS = 192_000L

    fun estimateOutputBytes(
        durationMs: Long,
        videoBitrateBps: Int,
        includeAudio: Boolean = true
    ): Long {
        val safeDurationSec = (durationMs.coerceAtLeast(1000L)) / 1000.0
        val totalBps = videoBitrateBps.coerceAtLeast(1_000_000).toLong() +
            if (includeAudio) AUDIO_FALLBACK_BPS else 0L
        return ((totalBps / 8.0) * safeDurationSec).toLong().coerceAtLeast(512L * 1024L)
    }

    fun checkAvailableSpace(
        targetDir: File,
        durationMs: Long,
        videoBitrateBps: Int,
        autoSaveToGallery: Boolean,
        clipCountMultiplier: Int = 1
    ): ExportDiskCheckResult {
        val availableBytes = runCatching {
            val checkTarget = if (targetDir.exists()) targetDir else targetDir.parentFile ?: targetDir
            StatFs(checkTarget.absolutePath).availableBytes
        }.getOrElse { targetDir.usableSpace }

        return evaluate(
            availableBytes = availableBytes,
            durationMs = durationMs,
            videoBitrateBps = videoBitrateBps,
            autoSaveToGallery = autoSaveToGallery,
            clipCountMultiplier = clipCountMultiplier
        )
    }

    fun evaluate(
        availableBytes: Long,
        durationMs: Long,
        videoBitrateBps: Int,
        autoSaveToGallery: Boolean,
        clipCountMultiplier: Int = 1
    ): ExportDiskCheckResult {
        val perFileBytes = estimateOutputBytes(
            durationMs = durationMs,
            videoBitrateBps = videoBitrateBps,
            includeAudio = true
        )
        val totalEstimated = perFileBytes * clipCountMultiplier.coerceAtLeast(1)
        // Account for temporary muxing + optional MediaStore gallery copy
        val safetyMultiplier = if (autoSaveToGallery) 2.15 else 1.35
        val requiredFreeBytes = (totalEstimated * safetyMultiplier).toLong() + MIN_HEADROOM_BYTES
        return ExportDiskCheckResult(
            hasEnoughSpace = availableBytes >= requiredFreeBytes,
            estimatedOutputBytes = totalEstimated,
            requiredFreeBytes = requiredFreeBytes,
            availableBytes = availableBytes
        )
    }
}

package com.kimo.core.filesystem

import android.content.Context
import java.io.File

/**
 * Canonical app-private directory layout for downloaded weights, streaming caches,
 * extracted audio, proxies, thumbnails, and intermediate renders.
 * Original user media remains untouched in its original Content URI location.
 */
class AppPrivateStorageLayout(context: Context) {
    private val rootFilesDir: File = context.filesDir
    private val rootCacheDir: File = context.cacheDir

    val modelsDir: File get() = File(rootFilesDir, "models").apply { mkdirs() }
    fun modelPackDir(modelId: String): File = File(modelsDir, modelId).apply { mkdirs() }
    val projectsDir: File get() = File(rootFilesDir, "projects").apply { mkdirs() }
    val voiceoversDir: File get() = File(rootFilesDir, "voiceovers").apply { mkdirs() }
    val exportsDir: File get() = File(rootFilesDir, "exports").apply { mkdirs() }
    val brandDir: File get() = File(rootFilesDir, "brand").apply { mkdirs() }

    val tempFramesDir: File get() = File(rootCacheDir, "decoded_frames").apply { mkdirs() }
    val audioExtractsDir: File get() = File(rootCacheDir, "audio_extracts").apply { mkdirs() }
    val proxyMediaDir: File get() = File(rootCacheDir, "proxy_media").apply { mkdirs() }
    val analysisCacheDir: File get() = File(rootCacheDir, "analysis_cache").apply { mkdirs() }
    val thumbnailsDir: File get() = File(rootCacheDir, "thumbnails").apply { mkdirs() }
    val renderIntermediatesDir: File get() = File(rootCacheDir, "render_intermediates").apply { mkdirs() }

    fun calculateEvictableCacheBytes(): Long {
        return listOf(
            tempFramesDir,
            audioExtractsDir,
            proxyMediaDir,
            analysisCacheDir,
            thumbnailsDir,
            renderIntermediatesDir
        ).sumOf { dirSize(it) }
    }

    fun evictCachesDownTo(maxBytes: Long): Long {
        var total = calculateEvictableCacheBytes()
        if (total <= maxBytes) return 0L
        val candidates = listOf(
            tempFramesDir,
            renderIntermediatesDir,
            audioExtractsDir,
            proxyMediaDir,
            analysisCacheDir,
            thumbnailsDir
        ).flatMap { dir ->
            dir.walkTopDown().filter { it.isFile }.toList()
        }.sortedBy { it.lastModified() }

        var freed = 0L
        for (file in candidates) {
            if (total <= maxBytes) break
            val len = file.length()
            if (file.delete()) {
                total -= len
                freed += len
            }
        }
        return freed
    }

    private fun dirSize(dir: File): Long {
        if (!dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }
}

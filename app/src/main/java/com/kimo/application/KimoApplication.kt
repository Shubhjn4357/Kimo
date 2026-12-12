package com.kimo.application

import android.app.Application
import android.os.Build
import android.util.Log
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class KimoApplication : Application(), ImageLoaderFactory {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val container: KimoContainer by lazy { KimoContainer(this) }

    override fun onCreate() {
        super.onCreate()
        installCrashLogger()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        appScope.launch {
            runCatching { container.modelLifecycleManager.onTrimMemory(level) }
        }
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            // Software bitmaps avoid Hardware Bitmap + Compose blur/graphicsLayer GPU crashes on OEM devices
            .allowHardware(false)
            .crossfade(true)
            .components {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    add(ImageDecoderDecoder.Factory())
                } else {
                    add(GifDecoder.Factory())
                }
            }
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.20)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(cacheDir, "kimo_image_cache"))
                    .maxSizeBytes(64L * 1024L * 1024L)
                    .build()
            }
            .respectCacheHeaders(false)
            .build()
    }

    private fun installCrashLogger() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val sw = StringWriter()
                throwable.printStackTrace(PrintWriter(sw))
                val trace = sw.toString()
                Log.e("KimoCrash", "Uncaught on ${thread.name}: $trace")
                File(filesDir, "last_crash.log").writeText(
                    "Thread: ${thread.name}\nTime: ${System.currentTimeMillis()}\n$trace"
                )
            }
            previous?.uncaughtException(thread, throwable)
        }
    }
}

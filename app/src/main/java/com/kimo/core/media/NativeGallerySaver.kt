package com.kimo.core.media

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.FileInputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class GallerySaveResult(
    val uri: Uri?,
    val displayName: String,
    val isVideo: Boolean
)

/**
 * Play-policy-compliant native Android Gallery saver.
 * - Android 10+ (API 29+): writes directly into MediaStore (`DCIM/KimoStudio` for photos,
 *   `Movies/KimoStudio` for videos) using Scoped Storage with zero storage permissions required.
 * - Android 8–9 (API 26–28): writes into public DCIM/Movies KimoStudio folder and indexes via
 *   `MediaScannerConnection` so captures appear immediately in the default Android Gallery.
 */
object NativeGallerySaver {

    const val PHOTO_ALBUM_RELATIVE_PATH = "DCIM/KimoStudio"
    const val VIDEO_ALBUM_RELATIVE_PATH = "Movies/KimoStudio"

    fun buildTimestampedDisplayName(prefix: String, extension: String, nowMs: Long = System.currentTimeMillis()): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(nowMs))
        val cleanExt = extension.trimStart('.').lowercase(Locale.US)
        return "${prefix}_$stamp.$cleanExt"
    }

    fun savePhotoToGallery(
        context: Context,
        sourceFile: File,
        displayName: String = buildTimestampedDisplayName("Kimo_IMG", "jpg")
    ): GallerySaveResult {
        if (!sourceFile.exists() || sourceFile.length() <= 0L) {
            return GallerySaveResult(uri = null, displayName = displayName, isVideo = false)
        }
        val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveViaScopedMediaStore(
                context = context,
                sourceFile = sourceFile,
                collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                displayName = displayName,
                mimeType = "image/jpeg",
                relativePath = "${Environment.DIRECTORY_DCIM}/KimoStudio"
            )
        } else {
            saveLegacyPublicMedia(
                context = context,
                sourceFile = sourceFile,
                publicDirType = Environment.DIRECTORY_DCIM,
                displayName = displayName,
                mimeType = "image/jpeg"
            )
        }
        return GallerySaveResult(uri = uri, displayName = displayName, isVideo = false)
    }

    fun saveRawDngToGallery(
        context: Context,
        sourceFile: File,
        displayName: String = buildTimestampedDisplayName("Kimo_RAW", "dng")
    ): GallerySaveResult {
        if (!sourceFile.exists() || sourceFile.length() <= 0L) {
            return GallerySaveResult(uri = null, displayName = displayName, isVideo = false)
        }
        val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveViaScopedMediaStore(
                context = context,
                sourceFile = sourceFile,
                collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                displayName = displayName,
                mimeType = "image/x-adobe-dng",
                relativePath = "${Environment.DIRECTORY_DCIM}/KimoStudio"
            )
        } else {
            saveLegacyPublicMedia(
                context = context,
                sourceFile = sourceFile,
                publicDirType = Environment.DIRECTORY_DCIM,
                displayName = displayName,
                mimeType = "image/x-adobe-dng"
            )
        }
        return GallerySaveResult(uri = uri, displayName = displayName, isVideo = false)
    }

    fun saveVideoToGallery(
        context: Context,
        sourceFile: File,
        displayName: String = buildTimestampedDisplayName("Kimo_VID", "mp4")
    ): GallerySaveResult {
        if (!sourceFile.exists() || sourceFile.length() <= 0L) {
            return GallerySaveResult(uri = null, displayName = displayName, isVideo = true)
        }
        val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveViaScopedMediaStore(
                context = context,
                sourceFile = sourceFile,
                collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                displayName = displayName,
                mimeType = "video/mp4",
                relativePath = "${Environment.DIRECTORY_MOVIES}/KimoStudio"
            )
        } else {
            saveLegacyPublicMedia(
                context = context,
                sourceFile = sourceFile,
                publicDirType = Environment.DIRECTORY_MOVIES,
                displayName = displayName,
                mimeType = "video/mp4"
            )
        }
        return GallerySaveResult(uri = uri, displayName = displayName, isVideo = true)
    }

    fun buildOpenNativeGalleryIntent(lastSavedUri: Uri?, isVideo: Boolean): Intent {
        return if (lastSavedUri != null) {
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(lastSavedUri, if (isVideo) "video/*" else "image/*")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, "image/*")
            }
        }
    }

    private fun saveViaScopedMediaStore(
        context: Context,
        sourceFile: File,
        collection: Uri,
        displayName: String,
        mimeType: String,
        relativePath: String
    ): Uri? = runCatching {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
        }
        val uri = resolver.insert(collection, values) ?: return null
        val copied = runCatching {
            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(sourceFile).use { input -> input.copyTo(out) }
            } ?: error("Null MediaStore OutputStream")
        }.isSuccess
        if (!copied) {
            runCatching { resolver.delete(uri, null, null) }
            return null
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            resolver.update(uri, done, null, null)
        }
        uri
    }.getOrNull()

    @Suppress("DEPRECATION")
    private fun saveLegacyPublicMedia(
        context: Context,
        sourceFile: File,
        publicDirType: String,
        displayName: String,
        mimeType: String
    ): Uri? = runCatching {
        val baseDir = Environment.getExternalStoragePublicDirectory(publicDirType)
        val albumDir = File(baseDir, "KimoStudio").apply { mkdirs() }
        val target = File(albumDir, displayName)
        FileInputStream(sourceFile).use { input ->
            target.outputStream().use { out -> input.copyTo(out) }
        }
        MediaScannerConnection.scanFile(
            context.applicationContext,
            arrayOf(target.absolutePath),
            arrayOf(mimeType),
            null
        )
        Uri.fromFile(target)
    }.getOrNull()
}

package com.kimo.feature.camera.permissions

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.StatFs
import android.provider.Settings
import androidx.core.content.ContextCompat
import java.io.File

data class StorageStatus(
    val availableMb: Long,
    val totalMb: Long,
    val isLowStorage: Boolean
)

/**
 * Least-privilege camera, microphone, hardware capability, and storage helper.
 * On Android 10+ (API 29+), gallery saves use zero-permission Scoped Storage MediaStore;
 * WRITE_EXTERNAL_STORAGE is only checked on API <= 28.
 */
object CameraPermissionManager {
    const val LOW_STORAGE_THRESHOLD_MB = 250L

    fun hasCameraPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasAudioPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasLocationPermission(context: Context): Boolean {
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return coarse || fine
    }

    fun hasPreciseLocationPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Google Play compliant foreground-only location request: includes COARSE (preferred) and FINE
     * so Android 12+ lets the user grant Approximate or Precise location seamlessly.
     */
    fun locationPermissionsToRequest(): Array<String> = arrayOf(
        Manifest.permission.ACCESS_COARSE_LOCATION,
        Manifest.permission.ACCESS_FINE_LOCATION
    )

    fun needsLegacyGalleryWritePermission(): Boolean {
        return Build.VERSION.SDK_INT <= Build.VERSION_CODES.P
    }

    fun hasLegacyGalleryWritePermission(context: Context): Boolean {
        if (!needsLegacyGalleryWritePermission()) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_EXTERNAL_STORAGE
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasAnyCameraHardware(context: Context): Boolean {
        val pm = context.packageManager
        return pm.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) ||
            pm.hasSystemFeature(PackageManager.FEATURE_CAMERA_FRONT)
    }

    fun hasMicrophoneHardware(context: Context): Boolean {
        return context.packageManager.hasSystemFeature(PackageManager.FEATURE_MICROPHONE)
    }

    fun queryStorageStatus(directory: File): StorageStatus {
        return runCatching {
            val target = if (directory.exists()) directory else directory.parentFile ?: directory
            val stat = StatFs(target.absolutePath)
            val availBytes = stat.availableBytes
            val totalBytes = stat.totalBytes
            val availMb = availBytes / (1024L * 1024L)
            val totalMb = totalBytes / (1024L * 1024L)
            StorageStatus(
                availableMb = availMb,
                totalMb = totalMb,
                isLowStorage = availMb < LOW_STORAGE_THRESHOLD_MB
            )
        }.getOrElse {
            StorageStatus(availableMb = 2048L, totalMb = 16384L, isLowStorage = false)
        }
    }

    fun hasEnoughStorageForRecording(directory: File, estimatedMb: Long): Boolean {
        val status = queryStorageStatus(directory)
        return status.availableMb >= (estimatedMb + 100L).coerceAtLeast(LOW_STORAGE_THRESHOLD_MB)
    }

    fun buildAppSettingsIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null)
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}

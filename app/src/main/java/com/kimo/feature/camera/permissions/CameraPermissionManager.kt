package com.kimo.feature.camera.permissions

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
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
 * Never requests broad storage permissions (relies on app-private storage, Photo Picker, and SAF).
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

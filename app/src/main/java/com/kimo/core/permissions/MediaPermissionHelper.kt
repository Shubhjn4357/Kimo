package com.kimo.core.permissions

import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * Play-policy compliant Content URI permission helper.
 * Relies strictly on Photo Picker and SAF persistable read permissions without broad storage permissions.
 */
object MediaPermissionHelper {

    fun tryTakePersistableReadPermission(context: Context, uri: Uri): Boolean {
        return runCatching {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
            context.contentResolver.takePersistableUriPermission(uri, flags)
            true
        }.getOrDefault(false)
    }

    fun hasReadableUriAccess(context: Context, uri: Uri): Boolean {
        return runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { true } ?: false
        }.getOrDefault(false)
    }
}

package com.kimo.core.export

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.kimo.MainActivity
import com.kimo.R

/**
 * Play-policy compliant Foreground Service (`mediaProcessing`) that protects active MP4 exports
 * against OEM background throttling / screen-off suspension and exposes live notification progress + cancel.
 */
class KimoExportForegroundService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null
    private var foregroundStarted = false
    private var lastNotifyMs = 0L
    private var lastNotifyPercent = -1

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
        promoteForeground(
            progressPercent = 0,
            stageLabel = "Preparing export…",
            indeterminate = true
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannel()
        when (intent?.action) {
            ACTION_CANCEL_FROM_NOTIFICATION -> {
                onCancelRequested?.invoke()
                stopExportAndSelf()
                return START_NOT_STICKY
            }
            ACTION_STOP_EXPORT -> {
                stopExportAndSelf()
                return START_NOT_STICKY
            }
            ACTION_START_EXPORT, ACTION_UPDATE_PROGRESS -> {
                acquireWakeLockIfNeeded()
                val progress = intent.getIntExtra(EXTRA_PROGRESS, 0).coerceIn(0, 100)
                val label = intent.getStringExtra(EXTRA_STAGE_LABEL).orEmpty()
                    .ifBlank { "Rendering video…" }
                val indeterminate = intent.getBooleanExtra(EXTRA_INDETERMINATE, false)
                val now = System.currentTimeMillis()
                if (!foregroundStarted ||
                    progress != lastNotifyPercent ||
                    now - lastNotifyMs >= 450L
                ) {
                    lastNotifyPercent = progress
                    lastNotifyMs = now
                    promoteForeground(progress, label, indeterminate)
                }
            }
            else -> {
                if (!foregroundStarted) {
                    promoteForeground(0, "Preparing export…", true)
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        releaseWakeLock()
        foregroundStarted = false
        super.onDestroy()
    }

    private fun stopExportAndSelf() {
        releaseWakeLock()
        if (foregroundStarted) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
            foregroundStarted = false
        }
        stopSelf()
    }

    private fun promoteForeground(
        progressPercent: Int,
        stageLabel: String,
        indeterminate: Boolean
    ) {
        val notification = buildNotification(progressPercent, stageLabel, indeterminate)
        if (!foregroundStarted) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING
                )
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            foregroundStarted = true
        } else {
            val mgr = getSystemService(NotificationManager::class.java)
            mgr?.notify(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(
        progressPercent: Int,
        stageLabel: String,
        indeterminate: Boolean
    ): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPending = PendingIntent.getActivity(
            this,
            1001,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val cancelIntent = Intent(this, KimoExportForegroundService::class.java).apply {
            action = ACTION_CANCEL_FROM_NOTIFICATION
        }
        val cancelPending = PendingIntent.getService(
            this,
            1002,
            cancelIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Exporting Kimo Video")
            .setContentText(if (indeterminate) stageLabel else "$stageLabel ($progressPercent%)")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setProgress(100, progressPercent, indeterminate)
            .setContentIntent(contentPending)
            .addAction(0, "Cancel", cancelPending)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = getSystemService(NotificationManager::class.java) ?: return
            if (mgr.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Video Exports",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Shows progress while exporting videos in the background."
                    setShowBadge(false)
                }
                mgr.createNotificationChannel(channel)
            }
        }
    }

    private fun acquireWakeLockIfNeeded() {
        if (wakeLock?.isHeld == true) return
        runCatching {
            val pm = getSystemService(PowerManager::class.java) ?: return
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKE_LOCK_TAG).apply {
                setReferenceCounted(false)
                acquire(30L * 60L * 1000L) // Max 30 min guard
            }
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            wakeLock?.let { wl ->
                if (wl.isHeld) wl.release()
            }
        }
        wakeLock = null
    }

    companion object {
        private const val CHANNEL_ID = "kimo_video_export"
        private const val NOTIFICATION_ID = 4108
        private const val WAKE_LOCK_TAG = "kimo:export_render_wakelock"

        private const val ACTION_START_EXPORT = "com.emptysol.kimo.action.START_EXPORT"
        private const val ACTION_UPDATE_PROGRESS = "com.emptysol.kimo.action.UPDATE_EXPORT_PROGRESS"
        private const val ACTION_STOP_EXPORT = "com.emptysol.kimo.action.STOP_EXPORT"
        private const val ACTION_CANCEL_FROM_NOTIFICATION = "com.emptysol.kimo.action.CANCEL_EXPORT"

        private const val EXTRA_PROGRESS = "extra_progress"
        private const val EXTRA_STAGE_LABEL = "extra_stage_label"
        private const val EXTRA_INDETERMINATE = "extra_indeterminate"

        @Volatile
        var onCancelRequested: (() -> Unit)? = null

        fun startOrUpdate(
            context: Context,
            progressPercent: Int,
            stageLabel: String,
            indeterminate: Boolean = false
        ) {
            runCatching {
                val intent = Intent(context.applicationContext, KimoExportForegroundService::class.java).apply {
                    action = if (progressPercent <= 0) ACTION_START_EXPORT else ACTION_UPDATE_PROGRESS
                    putExtra(EXTRA_PROGRESS, progressPercent.coerceIn(0, 100))
                    putExtra(EXTRA_STAGE_LABEL, stageLabel)
                    putExtra(EXTRA_INDETERMINATE, indeterminate)
                }
                ContextCompat.startForegroundService(context.applicationContext, intent)
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.applicationContext.stopService(
                    Intent(context.applicationContext, KimoExportForegroundService::class.java)
                )
            }
        }
    }
}

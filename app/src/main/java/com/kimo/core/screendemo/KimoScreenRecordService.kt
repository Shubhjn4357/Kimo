package com.kimo.core.screendemo

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.kimo.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

sealed interface ScreenRecordState {
    data object Idle : ScreenRecordState
    data class Recording(
        val elapsedMs: Long,
        val outputPath: String,
        val micEnabled: Boolean,
        val width: Int,
        val height: Int,
        val fps: Int
    ) : ScreenRecordState

    data class Completed(
        val outputPath: String,
        val durationMs: Long,
        val width: Int,
        val height: Int,
        val applyDemoFraming: Boolean
    ) : ScreenRecordState

    data class Error(val message: String) : ScreenRecordState
}

/**
 * Google Play-compliant Android MediaProjection Foreground Service (`foregroundServiceType="mediaProjection"`).
 *
 * Follows Android 14/15/16 MediaProjection safety rules:
 * 1. Calls `ServiceCompat.startForeground(..., FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)` BEFORE calling
 *    `MediaProjectionManager.getMediaProjection()`.
 * 2. Registers `MediaProjection.Callback` BEFORE calling `createVirtualDisplay()`.
 * 3. Uses each projection consent token strictly once and cleans up VirtualDisplay + MediaRecorder safely.
 */
class KimoScreenRecordService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var timerJob: Job? = null
    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var mediaRecorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var startedAtMs: Long = 0L
    private var recordWidth: Int = 1080
    private var recordHeight: Int = 1920
    private var recordFps: Int = 30
    private var recordMic: Boolean = false
    private var applyDemoFramingOnFinish: Boolean = true
    private var stopping: Boolean = false

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            stopRecordingAndEmit(cancelledBySystem = false)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val resultData: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_RESULT_DATA)
                }
                recordWidth = align16(intent.getIntExtra(EXTRA_WIDTH, 1080).coerceIn(480, 1920))
                recordHeight = align16(intent.getIntExtra(EXTRA_HEIGHT, 1920).coerceIn(480, 2400))
                recordFps = intent.getIntExtra(EXTRA_FPS, 30).coerceIn(24, 60)
                recordMic = intent.getBooleanExtra(EXTRA_MIC_ENABLED, false)
                applyDemoFramingOnFinish = intent.getBooleanExtra(EXTRA_APPLY_DEMO_FRAMING, true)
                val densityDpi = intent.getIntExtra(EXTRA_DENSITY_DPI, resources.configuration.densityDpi)
                    .coerceIn(120, 640)

                if (resultCode != Activity.RESULT_OK || resultData == null) {
                    _state.value = ScreenRecordState.Error("Screen recording permission was not granted.")
                    stopSelf()
                    return START_NOT_STICKY
                }

                // MANDATORY on Android 14+: enter foreground with MEDIA_PROJECTION type BEFORE getMediaProjection()
                ensureChannel()
                val notification = buildNotification(elapsedMs = 0L)
                runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        ServiceCompat.startForeground(
                            this,
                            NOTIFICATION_ID,
                            notification,
                            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                        )
                    } else {
                        startForeground(NOTIFICATION_ID, notification)
                    }
                }.onFailure { err ->
                    Log.e(TAG, "Failed to start foreground screen record service", err)
                    _state.value = ScreenRecordState.Error("Unable to start screen recording service.")
                    stopSelf()
                    return START_NOT_STICKY
                }

                startCaptureSession(resultCode, resultData, densityDpi)
            }

            ACTION_STOP -> {
                stopRecordingAndEmit(cancelledBySystem = false)
            }
        }
        return START_NOT_STICKY
    }

    private fun startCaptureSession(resultCode: Int, resultData: Intent, densityDpi: Int) {
        stopping = false
        val recordingsDir = File(filesDir, "screen_recordings").apply { mkdirs() }
        val targetFile = File(recordingsDir, "kimo_screen_${System.currentTimeMillis()}.mp4")
        outputFile = targetFile

        val manager = getSystemService(MediaProjectionManager::class.java)
        val projection = runCatching {
            manager.getMediaProjection(resultCode, resultData)
        }.onFailure { err ->
            Log.e(TAG, "getMediaProjection failed", err)
        }.getOrNull()

        if (projection == null) {
            _state.value = ScreenRecordState.Error("Could not acquire screen capture session.")
            stopSelf()
            return
        }
        mediaProjection = projection
        projection.registerCallback(projectionCallback, Handler(Looper.getMainLooper()))

        val recorder = runCatching {
            createConfiguredRecorder(targetFile, recordWidth, recordHeight, recordFps, recordMic)
        }.onFailure { err ->
            Log.e(TAG, "MediaRecorder prepare failed", err)
        }.getOrNull()

        if (recorder == null) {
            cleanupResources()
            _state.value = ScreenRecordState.Error("Could not initialize video encoder for screen capture.")
            stopSelf()
            return
        }
        mediaRecorder = recorder

        val display = runCatching {
            projection.createVirtualDisplay(
                "KimoScreenDemoCapture",
                recordWidth,
                recordHeight,
                densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                recorder.surface,
                null,
                null
            )
        }.onFailure { err ->
            Log.e(TAG, "createVirtualDisplay failed", err)
        }.getOrNull()

        if (display == null) {
            cleanupResources()
            _state.value = ScreenRecordState.Error("Could not start virtual display capture.")
            stopSelf()
            return
        }
        virtualDisplay = display

        runCatching {
            recorder.start()
        }.onFailure { err ->
            Log.e(TAG, "MediaRecorder start failed", err)
            cleanupResources()
            _state.value = ScreenRecordState.Error("Screen recorder failed to start.")
            stopSelf()
            return
        }

        startedAtMs = System.currentTimeMillis()
        _state.value = ScreenRecordState.Recording(
            elapsedMs = 0L,
            outputPath = targetFile.absolutePath,
            micEnabled = recordMic,
            width = recordWidth,
            height = recordHeight,
            fps = recordFps
        )

        timerJob?.cancel()
        timerJob = serviceScope.launch {
            val nm = getSystemService(NotificationManager::class.java)
            while (isActive && !stopping) {
                val elapsed = (System.currentTimeMillis() - startedAtMs).coerceAtLeast(0L)
                _state.value = ScreenRecordState.Recording(
                    elapsedMs = elapsed,
                    outputPath = targetFile.absolutePath,
                    micEnabled = recordMic,
                    width = recordWidth,
                    height = recordHeight,
                    fps = recordFps
                )
                runCatching { nm.notify(NOTIFICATION_ID, buildNotification(elapsed)) }
                delay(500L)
            }
        }
    }

    private fun createConfiguredRecorder(
        file: File,
        width: Int,
        height: Int,
        fps: Int,
        includeMic: Boolean
    ): MediaRecorder {
        val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(this)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        if (includeMic) {
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
        }
        recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE)
        recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        recorder.setOutputFile(file.absolutePath)
        recorder.setVideoSize(width, height)
        recorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264)
        if (includeMic) {
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            recorder.setAudioEncodingBitRate(128_000)
            recorder.setAudioSamplingRate(44_100)
        }
        val bitrate = ((width.toLong() * height.toLong() * fps.toLong()) / 5L)
            .coerceIn(4_000_000L, 14_000_000L)
            .toInt()
        recorder.setVideoEncodingBitRate(bitrate)
        recorder.setVideoFrameRate(fps)
        recorder.prepare()
        return recorder
    }

    private fun stopRecordingAndEmit(cancelledBySystem: Boolean) {
        if (stopping) return
        stopping = true
        timerJob?.cancel()
        timerJob = null

        val durationMs = if (startedAtMs > 0L) {
            (System.currentTimeMillis() - startedAtMs).coerceAtLeast(500L)
        } else {
            0L
        }
        val file = outputFile

        runCatching { mediaRecorder?.stop() }
        cleanupResources()

        if (!cancelledBySystem && file != null && file.exists() && file.length() > 1024L) {
            _state.value = ScreenRecordState.Completed(
                outputPath = file.absolutePath,
                durationMs = durationMs,
                width = recordWidth,
                height = recordHeight,
                applyDemoFraming = applyDemoFramingOnFinish
            )
        } else {
            runCatching { file?.delete() }
            if (_state.value is ScreenRecordState.Recording) {
                _state.value = ScreenRecordState.Idle
            }
        }

        runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    private fun cleanupResources() {
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        runCatching { mediaRecorder?.reset() }
        runCatching { mediaRecorder?.release() }
        mediaRecorder = null
        runCatching { mediaProjection?.unregisterCallback(projectionCallback) }
        runCatching { mediaProjection?.stop() }
        mediaProjection = null
    }

    override fun onDestroy() {
        if (!stopping && mediaRecorder != null) {
            stopRecordingAndEmit(cancelledBySystem = true)
        } else {
            cleanupResources()
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val ch = NotificationChannel(
                    CHANNEL_ID,
                    "Screen Recording",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Active screen demo recording controls"
                    setShowBadge(false)
                }
                nm.createNotificationChannel(ch)
            }
        }
    }

    private fun buildNotification(elapsedMs: Long): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPi = PendingIntent.getActivity(
            this,
            101,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = Intent(this, KimoScreenRecordService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPi = PendingIntent.getService(
            this,
            102,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val totalSec = elapsedMs / 1000L
        val formatted = String.format("%02d:%02d", totalSec / 60L, totalSec % 60L)
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.presence_video_online)
            .setContentTitle("Recording Screen Demo • $formatted")
            .setContentText(if (recordMic) "Screen + Mic active — tap Stop to edit in Studio" else "Tap Stop to open in Screen Demo Studio")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openPi)
            .addAction(android.R.drawable.ic_media_pause, "Stop & Edit", stopPi)
            .build()
    }

    private fun align16(v: Int): Int = ((v + 8) / 16) * 16

    companion object {
        private const val TAG = "KimoScreenRecord"
        private const val CHANNEL_ID = "kimo_screen_record_channel"
        private const val NOTIFICATION_ID = 4409
        const val ACTION_START = "com.kimo.action.START_SCREEN_RECORD"
        const val ACTION_STOP = "com.kimo.action.STOP_SCREEN_RECORD"
        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_RESULT_DATA = "extra_result_data"
        const val EXTRA_WIDTH = "extra_width"
        const val EXTRA_HEIGHT = "extra_height"
        const val EXTRA_FPS = "extra_fps"
        const val EXTRA_MIC_ENABLED = "extra_mic_enabled"
        const val EXTRA_APPLY_DEMO_FRAMING = "extra_apply_demo_framing"
        const val EXTRA_DENSITY_DPI = "extra_density_dpi"

        private val _state = MutableStateFlow<ScreenRecordState>(ScreenRecordState.Idle)
        val state: StateFlow<ScreenRecordState> = _state.asStateFlow()

        fun startRecording(
            context: Context,
            resultCode: Int,
            resultData: Intent,
            width: Int,
            height: Int,
            densityDpi: Int,
            fps: Int = 30,
            micEnabled: Boolean = false,
            applyDemoFraming: Boolean = true
        ) {
            val intent = Intent(context, KimoScreenRecordService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, resultData)
                putExtra(EXTRA_WIDTH, width)
                putExtra(EXTRA_HEIGHT, height)
                putExtra(EXTRA_DENSITY_DPI, densityDpi)
                putExtra(EXTRA_FPS, fps)
                putExtra(EXTRA_MIC_ENABLED, micEnabled)
                putExtra(EXTRA_APPLY_DEMO_FRAMING, applyDemoFraming)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stopRecording(context: Context) {
            val intent = Intent(context, KimoScreenRecordService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.startService(intent) }
        }

        fun consumeCompletedOrError() {
            if (_state.value is ScreenRecordState.Completed || _state.value is ScreenRecordState.Error) {
                _state.value = ScreenRecordState.Idle
            }
        }
    }
}

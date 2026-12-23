package com.kimo.features.screendemo

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import com.kimo.design.components.StudioExpressiveSwitch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.kimo.core.screendemo.KimoScreenRecordService
import com.kimo.core.screendemo.ScreenRecordState
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.AudioIcons
import com.kimo.core.ui.icons.CameraIcons
import com.kimo.core.ui.icons.MediaIcons
import com.kimo.design.components.EditsCustomActionPill
import java.util.Locale

@Composable
fun ScreenRecorderDialog(
    hapticsEnabled: Boolean,
    onDismiss: () -> Unit,
    onRecordingStarted: () -> Unit = {}
) {
    val context = LocalContext.current
    val config = LocalConfiguration.current
    var targetShortSide by remember { mutableIntStateOf(1080) }
    var targetFps by remember { mutableIntStateOf(30) }
    var micEnabled by remember { mutableStateOf(true) }
    var applyDemoFraming by remember { mutableStateOf(true) }

    val screenCaptureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            val metrics = context.resources.displayMetrics
            val rawW = metrics.widthPixels.coerceAtLeast(720)
            val rawH = metrics.heightPixels.coerceAtLeast(720)
            val shortSide = minOf(rawW, rawH).toFloat().coerceAtLeast(1f)
            val scale = (targetShortSide.toFloat() / shortSide).coerceAtMost(1f)
            val recW = (rawW * scale).toInt().coerceAtLeast(480)
            val recH = (rawH * scale).toInt().coerceAtLeast(480)

            KimoScreenRecordService.startRecording(
                context = context,
                resultCode = result.resultCode,
                resultData = result.data!!,
                width = recW,
                height = recH,
                densityDpi = metrics.densityDpi,
                fps = targetFps,
                micEnabled = micEnabled,
                applyDemoFraming = applyDemoFraming
            )
            onRecordingStarted()
            onDismiss()
        } else {
            Toast.makeText(context, "Screen capture permission cancelled.", Toast.LENGTH_SHORT).show()
        }
    }

    fun launchProjectionConsent() {
        val mpm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
        if (mpm == null) {
            Toast.makeText(context, "Screen recording unavailable on this device.", Toast.LENGTH_SHORT).show()
            return
        }
        screenCaptureLauncher.launch(mpm.createScreenCaptureIntent())
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        launchProjectionConsent()
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            micEnabled = false
            Toast.makeText(context, "Recording without microphone audio.", Toast.LENGTH_SHORT).show()
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            launchProjectionConsent()
        }
    }

    fun handleStartRecordingClick() {
        if (micEnabled &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED
        ) {
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        launchProjectionConsent()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = MediaIcons.Monitor,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = "Record Screen Demo",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Capture any app or walkthrough (${config.screenWidthDp}x${config.screenHeightDp}dp) and auto-import into Kimo Studio.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Text(
                    text = "Resolution",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1080 to "1080p HD", 720 to "720p Fast").forEach { (res, label) ->
                        EditsCustomActionPill(
                            text = label,
                            selected = targetShortSide == res,
                            onClick = { targetShortSide = res },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "screen_record_res_$res"
                        )
                    }
                }

                Text(
                    text = "Frame Rate",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(30 to "30 fps", 60 to "60 fps").forEach { (fps, label) ->
                        EditsCustomActionPill(
                            text = label,
                            selected = targetFps == fps,
                            onClick = { targetFps = fps },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "screen_record_fps_$fps"
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = AudioIcons.Microphone,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Microphone narration",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    StudioExpressiveSwitch(
                        checked = micEnabled,
                        onCheckedChange = { micEnabled = it },
                        testTag = "screen_record_mic_switch"
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = AppIcons.Sparkle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Column {
                            Text(
                                text = "Auto-apply Demo Studio",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = "Rounded frame, wallpaper & auto-zooms",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    StudioExpressiveSwitch(
                        checked = applyDemoFraming,
                        onCheckedChange = { applyDemoFraming = it },
                        testTag = "screen_record_auto_demo_switch"
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = ::handleStartRecordingClick,
                modifier = Modifier.testTag("screen_record_start_confirm")
            ) {
                Icon(
                    imageVector = CameraIcons.VideoCamera,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Start Recording")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun ScreenRecordingActiveBanner(
    recording: ScreenRecordState.Recording,
    onStopClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val totalSec = (recording.elapsedMs / 1000L).coerceAtLeast(0L)
    val timer = String.format(Locale.US, "%02d:%02d", totalSec / 60L, totalSec % 60L)
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
        shadowElevation = 6.dp,
        modifier = modifier
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .fillMaxWidth()
            .testTag("screen_recording_active_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFEF4444))
                )
                Column {
                    Text(
                        text = "Recording Screen • $timer",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${recording.width}x${recording.height} • ${recording.fps}fps${if (recording.micEnabled) " • Mic On" else ""}",
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
            Button(
                onClick = onStopClick,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier.testTag("screen_recording_stop_button")
            ) {
                Text("Stop & Edit")
            }
        }
    }
}

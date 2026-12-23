package com.kimo.application

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import java.io.File

/**
 * Surfaces any previous uncaught crash captured by [KimoApplication]'s crash logger
 * (`filesDir/last_crash.log`) so real-device stack traces can be viewed and copied without ADB.
 */
@Composable
fun LastCrashReportDialogHost() {
    val context = LocalContext.current
    val crashFile = remember(context) { File(context.filesDir, "last_crash.log") }
    var crashLog by remember(crashFile) {
        mutableStateOf(
            runCatching {
                if (crashFile.exists() && crashFile.length() > 0L) {
                    crashFile.readText().take(12_000)
                } else {
                    null
                }
            }.getOrNull()
        )
    }
    var copied by remember { mutableStateOf(false) }
    val logText = crashLog ?: return

    AlertDialog(
        onDismissRequest = {
            runCatching { crashFile.delete() }
            crashLog = null
        },
        title = {
            Text(
                text = "Previous Crash Log",
                style = MaterialTheme.typography.titleMedium
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState())
                    .horizontalScroll(rememberScrollState())
            ) {
                Text(
                    text = logText,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier.testTag("last_crash_log_text")
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    clipboard?.setPrimaryClip(ClipData.newPlainText("Kimo Crash Log", logText))
                    copied = true
                },
                modifier = Modifier.testTag("last_crash_copy_button")
            ) {
                Text(if (copied) "Copied" else "Copy")
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    runCatching { crashFile.delete() }
                    crashLog = null
                },
                modifier = Modifier.testTag("last_crash_dismiss_button")
            ) {
                Text("Dismiss")
            }
        },
        modifier = Modifier.testTag("last_crash_report_dialog")
    )
}

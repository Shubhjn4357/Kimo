package com.kimo.feature.camera.presentation.components

import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kimo.core.ui.icons.AppIconSize
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.AudioIcons
import com.kimo.core.ui.icons.CameraIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.core.ui.icons.MediaIcons
import com.kimo.design.components.StudioExpressiveSwitch
import com.kimo.design.components.StudioIconButton
import com.kimo.design.components.StudioSelectableChip
import com.kimo.design.components.StudioSlider
import com.kimo.design.tokens.KimoDesign
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoPalette
import com.kimo.feature.camera.domain.model.TeleprompterConfig
import com.kimo.feature.camera.domain.model.TeleprompterScript
import com.kimo.feature.camera.domain.model.TeleprompterScrollDirection
import com.kimo.feature.camera.domain.model.TeleprompterTextAlign
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val SCRIPT_CATEGORIES = listOf("Talking Head", "Tutorial", "Product Hook", "Storyboard", "Imported")
private val TELEPROMPTER_COLORS = listOf(0xFFFFFFFFL, 0xFFFDE047L, 0xFF38BDF8L, 0xFF86EFACL, 0xFFFCA5A5L)

/**
 * Floating Teleprompter Studio positioned close to the camera lens over the live camera preview.
 * Supports editing, multiple scripts, categories, .txt import, clipboard paste, 60fps auto-scroll
 * synchronized with recording, manual scroll, mirror mode, Bluetooth remote keys, and optional
 * offline voice-following scroll via on-device SpeechRecognizer.
 */
@Composable
fun TeleprompterOverlay(
    config: TeleprompterConfig,
    scripts: List<TeleprompterScript>,
    activeScript: TeleprompterScript?,
    isScrolling: Boolean,
    resetNonce: Int,
    voiceFollowingAvailableOffline: Boolean,
    voiceFollowingListening: Boolean,
    onUpdateConfig: ((TeleprompterConfig) -> TeleprompterConfig) -> Unit,
    onSetScrolling: (Boolean) -> Unit,
    onResetScroll: () -> Unit,
    onSelectScript: (String) -> Unit,
    onSaveScript: (title: String, body: String, category: String, id: String?) -> Unit,
    onDeleteScript: (String) -> Unit,
    onImportTextFile: () -> Unit,
    onSetVoiceListening: (Boolean) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    containerSize: IntSize = IntSize.Zero
) {
    if (!config.visible) return

    val context = LocalContext.current
    val view = LocalView.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()

    var showSettings by remember { mutableStateOf(false) }
    var showScriptsDrawer by remember { mutableStateOf(false) }
    var draftTitle by remember(activeScript?.id) { mutableStateOf(activeScript?.title ?: "My Script") }
    var draftBody by remember(activeScript?.id) {
        mutableStateOf(
            activeScript?.body
                ?: "Tap Edit or Paste to enter your script.\n\nKeep your eyes near the camera lens while Kimo scrolls smoothly in sync with your recording."
        )
    }
    var draftCategory by remember(activeScript?.id) { mutableStateOf(activeScript?.category ?: "Talking Head") }
    var scrollCountdown by remember { mutableStateOf(0) }

    // Reset scroll offset on explicit reset
    LaunchedEffect(resetNonce) {
        if (resetNonce > 0) {
            scrollState.scrollTo(0)
        }
    }

    // Smooth frame-accurate auto-scroll with optional pre-scroll countdown
    LaunchedEffect(isScrolling, config.scrollSpeedPxPerSec, config.scrollDirection, config.isEditing) {
        if (!isScrolling || config.isEditing) {
            scrollCountdown = 0
            return@LaunchedEffect
        }
        if (config.countdownBeforeScrollSec > 0 && scrollState.value == 0) {
            for (c in config.countdownBeforeScrollSec downTo 1) {
                scrollCountdown = c
                delay(1000L)
            }
            scrollCountdown = 0
        }
        var lastNanos = 0L
        var accumulator = 0f
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastNanos != 0L) {
                    val dtSec = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.1f)
                    val delta = config.scrollSpeedPxPerSec * dtSec *
                        if (config.scrollDirection == TeleprompterScrollDirection.UP) 1f else -1f
                    accumulator += delta
                }
                lastNanos = frameNanos
            }
            val step = accumulator.roundToInt()
            if (step != 0) {
                accumulator -= step
                val target = (scrollState.value + step).coerceIn(0, scrollState.maxValue)
                scrollState.scrollTo(target)
                if ((step > 0 && target >= scrollState.maxValue) || (step < 0 && target <= 0)) {
                    onSetScrolling(false)
                    break
                }
            }
        }
    }

    // Optional offline voice-following scroll via on-device SpeechRecognizer
    DisposableEffect(config.voiceFollowingEnabled, voiceFollowingAvailableOffline, isScrolling) {
        if (!config.voiceFollowingEnabled || !voiceFollowingAvailableOffline || !isScrolling) {
            onSetVoiceListening(false)
            onDispose { }
        } else {
            val recognizer = runCatching { SpeechRecognizer.createSpeechRecognizer(context) }.getOrNull()
            if (recognizer != null) {
                val words = draftBody.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
                recognizer.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) = onSetVoiceListening(true)
                    override fun onBeginningOfSpeech() = Unit
                    override fun onRmsChanged(rmsdB: Float) = Unit
                    override fun onBufferReceived(buffer: ByteArray?) = Unit
                    override fun onEndOfSpeech() = onSetVoiceListening(false)
                    override fun onError(error: Int) = onSetVoiceListening(false)
                    override fun onEvent(eventType: Int, params: Bundle?) = Unit
                    override fun onPartialResults(partialResults: Bundle?) {
                        val spoken = partialResults
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()
                            ?.lowercase()
                            ?: return
                        val lastSpokenWord = spoken.split(Regex("\\s+")).lastOrNull { it.length >= 3 } ?: return
                        val matchIdx = words.indexOfFirst { it.lowercase().contains(lastSpokenWord) }
                        if (matchIdx >= 0 && words.isNotEmpty() && scrollState.maxValue > 0) {
                            val fraction = matchIdx.toFloat() / words.size.toFloat()
                            scope.launch {
                                scrollState.animateScrollTo((fraction * scrollState.maxValue).roundToInt())
                            }
                        }
                    }

                    override fun onResults(results: Bundle?) = onPartialResults(results)
                })
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                }
                runCatching { recognizer.startListening(intent) }
            }
            onDispose {
                onSetVoiceListening(false)
                runCatching { recognizer?.destroy() }
            }
        }
    }

    val textAlignment = when (config.alignment) {
        TeleprompterTextAlign.LEFT -> TextAlign.Start
        TeleprompterTextAlign.CENTER -> TextAlign.Center
        TeleprompterTextAlign.RIGHT -> TextAlign.End
    }
    val density = LocalDensity.current
    val latestConfig by androidx.compose.runtime.rememberUpdatedState(config)
    val latestContainerSize by androidx.compose.runtime.rememberUpdatedState(containerSize)
    var lastResizeHapticStep by remember { mutableStateOf(-1) }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = KimoPalette.CameraHudSurface.copy(alpha = config.backgroundOpacity.coerceIn(0.22f, 0.94f)),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
        shadowElevation = 14.dp,
        modifier = modifier
            .zIndex(1000f)
            .fillMaxWidth(config.widthFraction.coerceIn(0.56f, 0.98f))
            .onPreviewKeyEvent { ev ->
                // Bluetooth remote / keyboard media keys support
                if (ev.type == KeyEventType.KeyDown) {
                    when (ev.key) {
                        Key.Spacebar, Key.MediaPlayPause -> {
                            onSetScrolling(!isScrolling)
                            true
                        }
                        Key.VolumeUp -> {
                            onUpdateConfig { it.copy(scrollSpeedPxPerSec = (it.scrollSpeedPxPerSec + 8f).coerceAtMost(140f)) }
                            true
                        }
                        Key.VolumeDown -> {
                            onUpdateConfig { it.copy(scrollSpeedPxPerSec = (it.scrollSpeedPxPerSec - 8f).coerceAtLeast(12f)) }
                            true
                        }
                        else -> false
                    }
                } else false
            }
            .testTag("teleprompter_overlay")
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            // Sleek Top Drag Handle Pill — drag anywhere on screen (horizontal & vertical)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp)
                    .pointerInput(Unit) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            val measuredW = latestContainerSize.width.takeIf { it > 0 }?.toFloat() ?: 460f
                            val measuredH = latestContainerSize.height.takeIf { it > 0 }?.toFloat() ?: 520f
                            val dxFrac = dragAmount.x / measuredW
                            val dyFrac = dragAmount.y / measuredH
                            onUpdateConfig { c ->
                                c.copy(
                                    horizontalOffsetFraction = (c.horizontalOffsetFraction + dxFrac).coerceIn(-0.25f, 0.25f),
                                    verticalPositionFraction = (c.verticalPositionFraction + dyFrac).coerceIn(0f, 0.56f)
                                )
                            }
                        }
                    }
                    .testTag("teleprompter_drag_handle")
            ) {
                Box(
                    modifier = Modifier
                        .width(42.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.42f))
                )
            }

            // Top Controls Row: Close, Script picker, Settings, Edit, Expand/Collapse
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    StudioIconButton(
                        icon = AppIcons.Close,
                        contentDescription = "Close teleprompter",
                        onClick = onClose,
                        containerColor = Color.Transparent,
                        tint = Color.White,
                        testTag = "teleprompter_close_button"
                    )

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color.White.copy(alpha = 0.12f),
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { showScriptsDrawer = !showScriptsDrawer }
                            .testTag("teleprompter_scripts_toggle")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = draftTitle.ifBlank { "Script" },
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Icon(
                                imageVector = if (showScriptsDrawer) AppIcons.ExpandLess else AppIcons.ExpandMore,
                                contentDescription = "Switch script",
                                tint = Color.White.copy(alpha = 0.8f),
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StudioIconButton(
                        icon = AppIcons.Settings,
                        contentDescription = "Teleprompter settings",
                        onClick = { showSettings = !showSettings },
                        containerColor = Color.Transparent,
                        tint = if (showSettings) MaterialTheme.colorScheme.primary else Color.White,
                        testTag = "teleprompter_settings_button"
                    )
                    StudioIconButton(
                        icon = if (config.isEditing) AppIcons.Check else AppIcons.Edit,
                        contentDescription = if (config.isEditing) "Save script edits" else "Edit script",
                        onClick = {
                            if (config.isEditing) {
                                onSaveScript(draftTitle, draftBody, draftCategory, activeScript?.id)
                            }
                            onUpdateConfig { it.copy(isEditing = !it.isEditing) }
                        },
                        containerColor = Color.Transparent,
                        tint = if (config.isEditing) KimoPalette.ActiveEmerald else Color.White,
                        testTag = "teleprompter_edit_button"
                    )
                    StudioIconButton(
                        icon = if (config.isExpanded) AppIcons.ExpandLess else AppIcons.ExpandMore,
                        contentDescription = if (config.isExpanded) "Collapse teleprompter" else "Expand teleprompter",
                        onClick = { onUpdateConfig { it.copy(isExpanded = !it.isExpanded) } },
                        containerColor = Color.Transparent,
                        tint = Color.White,
                        testTag = "teleprompter_expand_button"
                    )
                }
            }

            // Multiple Scripts Library + Import/Paste strip
            AnimatedVisibility(visible = showScriptsDrawer) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 6.dp, bottom = 6.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TeleprompterMiniChip(
                            icon = AppIcons.Add,
                            label = "New",
                            testTag = "teleprompter_new_script",
                            onClick = {
                                draftTitle = "Script ${scripts.size + 1}"
                                draftBody = ""
                                draftCategory = "Talking Head"
                                onSaveScript(draftTitle, draftBody, draftCategory, null)
                                onUpdateConfig { it.copy(isEditing = true, isExpanded = true) }
                                showScriptsDrawer = false
                            }
                        )
                        TeleprompterMiniChip(
                            icon = MediaIcons.Document,
                            label = "Import .txt",
                            testTag = "teleprompter_import_txt",
                            onClick = onImportTextFile
                        )
                        TeleprompterMiniChip(
                            icon = AppIcons.Paste,
                            label = "Paste",
                            testTag = "teleprompter_paste",
                            onClick = {
                                val pasted = clipboard.getText()?.text.orEmpty()
                                if (pasted.isNotBlank()) {
                                    draftBody = pasted
                                    onSaveScript(draftTitle, draftBody, draftCategory, activeScript?.id)
                                }
                            }
                        )
                        TeleprompterMiniChip(
                            icon = AppIcons.Save,
                            label = "Save",
                            testTag = "teleprompter_save_script",
                            onClick = { onSaveScript(draftTitle, draftBody, draftCategory, activeScript?.id) }
                        )
                    }

                    if (scripts.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            scripts.forEach { script ->
                                val selected = script.id == activeScript?.id
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    StudioSelectableChip(
                                        label = "${script.title} (${script.category})",
                                        selected = selected,
                                        darkChrome = true,
                                        onClick = {
                                            onSelectScript(script.id)
                                            showScriptsDrawer = false
                                        },
                                        testTag = "teleprompter_script_${script.id}"
                                    )
                                    if (scripts.size > 1) {
                                        StudioIconButton(
                                            icon = AppIcons.Close,
                                            contentDescription = "Delete script",
                                            onClick = { onDeleteScript(script.id) },
                                            containerColor = Color.Transparent,
                                            tint = Color.White.copy(alpha = 0.72f),
                                            testTag = "teleprompter_delete_script_${script.id}"
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Main Script Reading / Editing Body
            if (config.isExpanded) {
                if (config.isEditing) {
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = draftTitle,
                        onValueChange = { draftTitle = it },
                        label = { Text("Script Title", color = Color.White.copy(alpha = 0.7f)) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.25f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("teleprompter_title_input")
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SCRIPT_CATEGORIES.forEach { cat ->
                            StudioSelectableChip(
                                label = cat,
                                selected = draftCategory == cat,
                                darkChrome = true,
                                onClick = { draftCategory = cat },
                                testTag = "teleprompter_cat_${cat.lowercase().replace(' ', '_')}"
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = draftBody,
                        onValueChange = { draftBody = it },
                        placeholder = { Text("Write or paste your script...", color = Color.White.copy(alpha = 0.5f)) },
                        minLines = 4,
                        maxLines = 7,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.25f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("teleprompter_body_input")
                    )
                } else {
                    val scriptLines = remember(draftBody) {
                        val rawLines = draftBody.ifBlank { "Tap Edit to write your script." }
                            .split('\n')
                            .flatMap { line ->
                                if (line.length <= 44) listOf(line)
                                else line.chunked(42)
                            }
                            .ifEmpty { listOf("Tap Edit to write your script.") }
                        rawLines
                    }
                    val activeLineIdx = remember(scrollState.value, scrollState.maxValue, scriptLines.size) {
                        if (scriptLines.size <= 1 || scrollState.maxValue <= 0) 0
                        else {
                            val frac = (scrollState.value.toFloat() / scrollState.maxValue.toFloat()).coerceIn(0f, 1f)
                            (frac * (scriptLines.size - 1)).roundToInt().coerceIn(0, scriptLines.lastIndex)
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(config.heightDp.coerceIn(115f, 340f).dp)
                            .clip(RoundedCornerShape(14.dp))
                            .padding(vertical = 2.dp)
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(scrollState)
                                .graphicsLayer {
                                    scaleX = if (config.mirrorMode) -1f else 1f
                                }
                                .padding(horizontal = 6.dp, vertical = 14.dp)
                                .testTag("teleprompter_script_text")
                        ) {
                            scriptLines.forEachIndexed { idx, lineText ->
                                val isActiveLine = config.highlightReadingLine && idx == activeLineIdx
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isActiveLine) KimoPalette.FocusGold.copy(alpha = 0.14f) else Color.Transparent,
                                    border = if (isActiveLine) BorderStroke(1.dp, KimoPalette.FocusGold.copy(alpha = 0.45f)) else null,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            if (scriptLines.size > 1 && scrollState.maxValue > 0) {
                                                val target = ((idx.toFloat() / (scriptLines.size - 1)) * scrollState.maxValue).roundToInt()
                                                scope.launch { scrollState.animateScrollTo(target) }
                                            }
                                        }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        if (isActiveLine) {
                                            Box(
                                                modifier = Modifier
                                                    .width(3.dp)
                                                    .height(18.dp)
                                                    .clip(CircleShape)
                                                    .background(KimoPalette.FocusGold)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                        }
                                        Text(
                                            text = lineText.ifEmpty { " " },
                                            color = if (isActiveLine) {
                                                Color.White
                                            } else {
                                                Color(config.textColorHex).copy(alpha = if (idx < activeLineIdx) 0.40f else 0.72f)
                                            },
                                            fontSize = (if (isActiveLine) config.fontSizeSp + 1.5f else config.fontSizeSp).sp,
                                            lineHeight = (config.fontSizeSp * config.lineSpacingMultiplier).sp,
                                            textAlign = textAlignment,
                                            fontWeight = if (isActiveLine) FontWeight.Bold else FontWeight.Medium,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(72.dp))
                        }

                        // Subtle reading-zone top/bottom scrim so eyes naturally track near the camera lens
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth()
                                .height(16.dp)
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            KimoPalette.CameraHudSurface.copy(alpha = 0.65f),
                                            Color.Transparent
                                        )
                                    )
                                )
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .height(18.dp)
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            Color.Transparent,
                                            KimoPalette.CameraHudSurface.copy(alpha = 0.70f)
                                        )
                                    )
                                )
                        )

                        if (scrollCountdown > 0) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.align(Alignment.Center)
                            ) {
                                Text(
                                    text = "$scrollCountdown",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }

                    // Compact Teleprompter Playback + Inline Speed & Size Adjust Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp, end = 16.dp)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TeleprompterMiniChip(
                            icon = if (isScrolling) EditorIcons.Pause else EditorIcons.Play,
                            label = if (isScrolling) "Pause" else "Scroll",
                            highlighted = isScrolling,
                            testTag = "teleprompter_play_pause_button",
                            onClick = { onSetScrolling(!isScrolling) }
                        )
                        TeleprompterMiniChip(
                            icon = AppIcons.Reset,
                            label = "Top",
                            testTag = "teleprompter_reset_button",
                            onClick = onResetScroll
                        )
                        if (voiceFollowingListening) {
                            Icon(
                                imageVector = AudioIcons.MicrophoneActive,
                                contentDescription = "Voice-following active",
                                tint = KimoPalette.ActiveEmerald,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        // Inline Speed Stepper (- / val / +)
                        Surface(
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.10f)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = "−",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .clickable {
                                            onUpdateConfig { it.copy(scrollSpeedPxPerSec = (it.scrollSpeedPxPerSec - 8f).coerceAtLeast(12f)) }
                                        }
                                        .padding(horizontal = 4.dp)
                                        .testTag("teleprompter_speed_dec")
                                )
                                Text(
                                    text = "${config.scrollSpeedPxPerSec.roundToInt()}px/s",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = KimoDesign.colors.focusReticle,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    text = "+",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .clickable {
                                            onUpdateConfig { it.copy(scrollSpeedPxPerSec = (it.scrollSpeedPxPerSec + 8f).coerceAtMost(140f)) }
                                        }
                                        .padding(horizontal = 4.dp)
                                        .testTag("teleprompter_speed_inc")
                                )
                            }
                        }
                        // Inline Font Size Stepper (A- / val / A+)
                        Surface(
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.10f)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = "A-",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .clickable {
                                            onUpdateConfig { it.copy(fontSizeSp = (it.fontSizeSp - 2f).coerceAtLeast(14f)) }
                                        }
                                        .padding(horizontal = 3.dp)
                                        .testTag("teleprompter_size_dec")
                                )
                                Text(
                                    text = "${config.fontSizeSp.roundToInt()}sp",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    text = "A+",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .clickable {
                                            onUpdateConfig { it.copy(fontSizeSp = (it.fontSizeSp + 2f).coerceAtMost(44f)) }
                                        }
                                        .padding(horizontal = 3.dp)
                                        .testTag("teleprompter_size_inc")
                                )
                            }
                        }
                    }
                }
            }

            // Collapsible Full Teleprompter Settings Panel
            AnimatedVisibility(visible = showSettings) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(top = 10.dp)
                        .testTag("teleprompter_settings_panel")
                ) {
                    TeleprompterSliderRow(
                        label = "Scroll Speed",
                        valueText = "${config.scrollSpeedPxPerSec.roundToInt()}",
                        value = config.scrollSpeedPxPerSec,
                        range = 12f..140f,
                        onChange = { v -> onUpdateConfig { it.copy(scrollSpeedPxPerSec = v) } }
                    )
                    TeleprompterSliderRow(
                        label = "Text Size",
                        valueText = "${config.fontSizeSp.roundToInt()}sp",
                        value = config.fontSizeSp,
                        range = 16f..44f,
                        onChange = { v -> onUpdateConfig { it.copy(fontSizeSp = v) } }
                    )
                    TeleprompterSliderRow(
                        label = "Background Opacity",
                        valueText = "${(config.backgroundOpacity * 100).roundToInt()}%",
                        value = config.backgroundOpacity,
                        range = 0.15f..0.95f,
                        onChange = { v -> onUpdateConfig { it.copy(backgroundOpacity = v) } }
                    )
                    TeleprompterSliderRow(
                        label = "Lens Position (Y)",
                        valueText = "${(config.verticalPositionFraction * 100).roundToInt()}%",
                        value = config.verticalPositionFraction,
                        range = 0.0f..0.42f,
                        onChange = { v -> onUpdateConfig { it.copy(verticalPositionFraction = v) } }
                    )
                    TeleprompterSliderRow(
                        label = "Line Spacing",
                        valueText = String.format("%.2fx", config.lineSpacingMultiplier),
                        value = config.lineSpacingMultiplier,
                        range = 1.05f..2.0f,
                        onChange = { v -> onUpdateConfig { it.copy(lineSpacingMultiplier = v) } }
                    )
                    TeleprompterSliderRow(
                        label = "Text Width",
                        valueText = "${(config.widthFraction * 100).roundToInt()}%",
                        value = config.widthFraction,
                        range = 0.55f..1.0f,
                        onChange = { v -> onUpdateConfig { it.copy(widthFraction = v) } }
                    )

                    // Alignment + Text Color + Scroll Direction
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf(
                                Triple(TeleprompterTextAlign.LEFT, CameraIcons.AlignLeft, "Align left"),
                                Triple(TeleprompterTextAlign.CENTER, CameraIcons.AlignCenter, "Align center"),
                                Triple(TeleprompterTextAlign.RIGHT, CameraIcons.AlignRight, "Align right")
                            ).forEach { (align, icon, cd) ->
                                StudioIconButton(
                                    icon = icon,
                                    contentDescription = cd,
                                    onClick = { onUpdateConfig { it.copy(alignment = align) } },
                                    containerColor = if (config.alignment == align) Color.White.copy(alpha = 0.22f) else Color.Transparent,
                                    tint = Color.White,
                                    testTag = "teleprompter_align_${align.name.lowercase()}"
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TELEPROMPTER_COLORS.forEach { hex ->
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(Color(hex))
                                        .border(
                                            width = if (config.textColorHex == hex) 2.dp else 0.5.dp,
                                            color = if (config.textColorHex == hex) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.4f),
                                            shape = CircleShape
                                        )
                                        .clickable { onUpdateConfig { it.copy(textColorHex = hex) } }
                                )
                            }
                        }
                    }

                    // Toggles: Auto-scroll during recording, Mirror mode, Scroll Direction, Countdown, Voice-following
                    TeleprompterToggleRow(
                        label = "Auto-scroll with recording",
                        checked = config.autoScrollDuringRecording,
                        onCheckedChange = { v -> onUpdateConfig { it.copy(autoScrollDuringRecording = v) } }
                    )
                    TeleprompterToggleRow(
                        label = "Mirror mode (beam-splitter rig)",
                        checked = config.mirrorMode,
                        onCheckedChange = { v -> onUpdateConfig { it.copy(mirrorMode = v) } }
                    )
                    TeleprompterToggleRow(
                        label = "Reverse scroll direction (Down)",
                        checked = config.scrollDirection == TeleprompterScrollDirection.DOWN,
                        onCheckedChange = { down ->
                            onUpdateConfig {
                                it.copy(
                                    scrollDirection = if (down) TeleprompterScrollDirection.DOWN else TeleprompterScrollDirection.UP
                                )
                            }
                        }
                    )
                    TeleprompterToggleRow(
                        label = "3s countdown before scrolling",
                        checked = config.countdownBeforeScrollSec > 0,
                        onCheckedChange = { enabled ->
                            onUpdateConfig { it.copy(countdownBeforeScrollSec = if (enabled) 3 else 0) }
                        }
                    )
                    TeleprompterToggleRow(
                        label = if (voiceFollowingAvailableOffline) {
                            "Offline voice-following scroll"
                        } else {
                            "Voice-following (install on-device speech pack)"
                        },
                        checked = config.voiceFollowingEnabled,
                        enabled = voiceFollowingAvailableOffline,
                        onCheckedChange = { v -> onUpdateConfig { it.copy(voiceFollowingEnabled = v) } }
                    )
                }
            }
        }
            // Bottom-Right Corner Resize Handle (width + height with measured bounds & haptics)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(34.dp)
                    .padding(4.dp)
                    .pointerInput(Unit) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            val measuredW = latestContainerSize.width.takeIf { it > 0 }?.toFloat() ?: 520f
                            val dHeightDp = with(density) { dragAmount.y.toDp().value }
                            onUpdateConfig { c ->
                                val nextWidth = (c.widthFraction + dragAmount.x / measuredW).coerceIn(0.52f, 1.0f)
                                val nextHeight = (c.heightDp + dHeightDp).coerceIn(110f, 340f)
                                val step = ((nextHeight - 110f) / 24f).roundToInt()
                                if (step != lastResizeHapticStep) {
                                    lastResizeHapticStep = step
                                    KimoHaptics.performSnapTick(view, true)
                                }
                                c.copy(widthFraction = nextWidth, heightDp = nextHeight)
                            }
                        }
                    }
                    .testTag("teleprompter_resize_handle")
            ) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .border(
                            width = 2.dp,
                            color = Color.White.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(bottomEnd = 6.dp)
                        )
                )
            }
        }
    }
}

@Composable
private fun TeleprompterMiniChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    highlighted: Boolean = false,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = CircleShape,
        color = if (highlighted) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.14f),
        modifier = Modifier
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = Color.White,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun TeleprompterSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    StudioSlider(
        label = label,
        valueText = valueText,
        value = value.coerceIn(range.start, range.endInclusive),
        onValueChange = onChange,
        valueRange = range,
        compact = true,
        labelColor = Color.White.copy(alpha = 0.85f),
        valueTextColor = Color.White,
        inactiveColor = Color.White.copy(alpha = 0.20f)
    )
}

@Composable
private fun TeleprompterToggleRow(
    label: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (enabled) Color.White.copy(alpha = 0.9f) else Color.White.copy(alpha = 0.45f),
            modifier = Modifier.weight(1f)
        )
        StudioExpressiveSwitch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

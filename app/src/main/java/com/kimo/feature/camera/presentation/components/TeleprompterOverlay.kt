package com.kimo.feature.camera.presentation.components

import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.AudioIcons
import com.kimo.core.ui.icons.CameraIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.core.ui.icons.MediaIcons
import com.kimo.design.components.KimoColorPaletteRow
import com.kimo.design.components.StudioExpressiveSwitch
import com.kimo.design.components.StudioSelectableChip
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoPalette
import com.kimo.feature.camera.domain.model.TeleprompterConfig
import com.kimo.feature.camera.domain.model.TeleprompterScript
import com.kimo.feature.camera.domain.model.TeleprompterScrollDirection
import com.kimo.feature.camera.domain.model.TeleprompterTextAlign
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val TELEPROMPTER_COLORS = listOf(0xFFFFFFFFL, 0xFFFDE047L, 0xFF38BDF8L, 0xFF86EFACL, 0xFFFCA5A5L)
private val TELEPROMPTER_CARD_BASE = Color(0xFF20242A)
private val TELEPROMPTER_POPOVER_BG = Color(0xEB22262C)
private val TELEPROMPTER_TRACK_BG = Color(0xFF14171B)

/**
 * Ultra-clean Teleprompter Studio overlay modeled directly after the reference design:
 * - Pure flat translucent charcoal surface (ZERO shadowElevation, ZERO outer BorderStroke — eliminates
 *   the Android translucent inverted-shadow halo glitch completely).
 * - Minimal header: direct inline script view + single crisp `X` close icon, top area draggable.
 * - Minimal bottom row: icon-only sliders/play/reset/edit controls on left + diagonal `//` resize grip on right.
 * - Tapping the bottom-left sliders icon opens a sleek floating popover right underneath featuring thick
 *   recessed pill sliders with white rounded-square thumbs for Teleprompter speed and Text size, plus
 *   collapsible scripts/import/mirror/opacity tools.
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
    containerSize: IntSize = IntSize.Zero,
    sensorUiRotationDeg: Float = 0f,
    onUpdateConfigLive: ((TeleprompterConfig) -> TeleprompterConfig) -> Unit = onUpdateConfig
) {
    if (!config.visible) return

    val context = LocalContext.current
    val view = LocalView.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()

    var showSettings by remember { mutableStateOf(false) }
    var showMoreOptions by remember { mutableStateOf(false) }
    var draftTitle by remember(activeScript?.id) { mutableStateOf(activeScript?.title ?: "My Script") }
    var draftBody by remember(activeScript?.id) { mutableStateOf(activeScript?.body.orEmpty()) }
    var draftCategory by remember(activeScript?.id) { mutableStateOf(activeScript?.category ?: "Talking Head") }
    var scrollCountdown by remember { mutableIntStateOf(0) }

    LaunchedEffect(resetNonce) {
        if (resetNonce > 0) {
            scrollState.scrollTo(0)
        }
    }

    // Smooth 60fps frame-accurate auto-scroll with optional pre-scroll countdown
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
    val latestContainerSize by rememberUpdatedState(containerSize)
    var lastResizeHapticStep by remember { mutableIntStateOf(-1) }

    val animatedUiRotation by animateFloatAsState(
        targetValue = sensorUiRotationDeg,
        animationSpec = spring(dampingRatio = 0.80f, stiffness = 340f),
        label = "teleprompter_sensor_rot"
    )

    val latestConfig by rememberUpdatedState(config)
    val latestOnUpdateConfig by rememberUpdatedState(onUpdateConfig)
    val latestOnUpdateConfigLive by rememberUpdatedState(onUpdateConfigLive)

    Column(
        horizontalAlignment = Alignment.Start,
        modifier = modifier
            .zIndex(1000f)
            .fillMaxWidth(config.widthFraction.coerceIn(0.62f, 0.96f))
            .graphicsLayer {
                rotationZ = animatedUiRotation
            }
            .onPreviewKeyEvent { ev ->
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
        // Main Flat Translucent Charcoal Card — ZERO shadowElevation & ZERO BorderStroke (no invert-shadow glitch!)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(
                    TELEPROMPTER_CARD_BASE.copy(alpha = config.backgroundOpacity.coerceIn(0.32f, 0.94f))
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 10.dp, top = 4.dp, bottom = 8.dp)
            ) {
                // Dedicated Top Drag Handle Bar (zero scroll/click conflict, 1:1 finger tracking!)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(38.dp)
                        .pointerInput(Unit) {
                            var liveH = latestConfig.horizontalOffsetFraction
                            var liveV = latestConfig.verticalPositionFraction
                            val xRangePx = with(density) { 200.dp.toPx().coerceAtLeast(1f) }
                            val yRangePx = with(density) { 240.dp.toPx().coerceAtLeast(1f) }
                            detectDragGestures(
                                onDragStart = {
                                    liveH = latestConfig.horizontalOffsetFraction
                                    liveV = latestConfig.verticalPositionFraction
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    liveH = (liveH + dragAmount.x / xRangePx).coerceIn(-0.42f, 0.42f)
                                    liveV = (liveV + dragAmount.y / yRangePx).coerceIn(0f, 1.35f)
                                    val snapH = liveH
                                    val snapV = liveV
                                    latestOnUpdateConfigLive { c ->
                                        c.copy(
                                            horizontalOffsetFraction = snapH,
                                            verticalPositionFraction = snapV
                                        )
                                    }
                                },
                                onDragEnd = {
                                    val snapH = liveH
                                    val snapV = liveV
                                    latestOnUpdateConfig { c ->
                                        c.copy(
                                            horizontalOffsetFraction = snapH,
                                            verticalPositionFraction = snapV
                                        )
                                    }
                                },
                                onDragCancel = {
                                    val snapH = liveH
                                    val snapV = liveV
                                    latestOnUpdateConfig { c ->
                                        c.copy(
                                            horizontalOffsetFraction = snapH,
                                            verticalPositionFraction = snapV
                                        )
                                    }
                                }
                            )
                        }
                        .testTag("teleprompter_drag_handle")
                ) {
                    // Tactile centered pill grip indicator
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .width(44.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.42f))
                    )
                    // Single crisp top-right Close `X` icon
                    TeleprompterMinimalIconButton(
                        icon = AppIcons.Close,
                        contentDescription = "Close teleprompter",
                        tint = Color.White.copy(alpha = 0.92f),
                        testTag = "teleprompter_close_button",
                        modifier = Modifier.align(Alignment.CenterEnd),
                        onClick = {
                            KimoHaptics.performSnapTick(view, true)
                            onClose()
                        }
                    )
                }

                // Main Script Area
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top
                ) {
                    // Script reading or direct borderless inline editing
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(
                                if (config.isExpanded) config.heightDp.coerceIn(115f, 320f).dp
                                else 44.dp
                            )
                    ) {
                        if (config.isEditing) {
                            BasicTextField(
                                value = draftBody,
                                onValueChange = { draftBody = it },
                                textStyle = TextStyle(
                                    color = Color(config.textColorHex),
                                    fontSize = config.fontSizeSp.sp,
                                    lineHeight = (config.fontSizeSp * config.lineSpacingMultiplier).sp,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = textAlignment
                                ),
                                cursorBrush = SolidColor(Color.White),
                                decorationBox = { innerTextField ->
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .verticalScroll(rememberScrollState())
                                            .padding(top = 4.dp, end = 6.dp)
                                    ) {
                                        if (draftBody.isBlank()) {
                                            Text(
                                                text = "Add your script here...",
                                                color = Color.White.copy(alpha = 0.54f),
                                                fontSize = 21.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                        innerTextField()
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("teleprompter_body_input")
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(scrollState)
                                    .clickable {
                                        onUpdateConfig { it.copy(isEditing = true, isExpanded = true) }
                                    }
                                    .graphicsLayer {
                                        scaleX = if (config.mirrorMode) -1f else 1f
                                    }
                                    .padding(top = 4.dp, end = 6.dp)
                                    .testTag("teleprompter_script_text")
                            ) {
                                if (draftBody.isBlank()) {
                                    Text(
                                        text = "Add your script here...",
                                        color = Color.White.copy(alpha = 0.62f),
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        textAlign = textAlignment,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                } else {
                                    Text(
                                        text = draftBody,
                                        color = Color(config.textColorHex).copy(alpha = 0.94f),
                                        fontSize = config.fontSizeSp.sp,
                                        lineHeight = (config.fontSizeSp * config.lineSpacingMultiplier).sp,
                                        fontWeight = FontWeight.SemiBold,
                                        textAlign = textAlignment,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(bottom = 52.dp)
                                    )
                                }
                            }
                        }

                        if (scrollCountdown > 0) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(Color.White)
                            ) {
                                Text(
                                    text = "$scrollCountdown",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = TELEPROMPTER_TRACK_BG
                                )
                            }
                        }
                    }
                }

                // Minimal Bottom Bar: Sliders + subtle icon-only play/reset/edit on left, diagonal `//` resize grip on right
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        TeleprompterMinimalIconButton(
                            icon = EditorIcons.Tune,
                            contentDescription = "Teleprompter settings",
                            tint = if (showSettings) Color.White else Color.White.copy(alpha = 0.88f),
                            activeBackground = showSettings,
                            testTag = "teleprompter_settings_button",
                            onClick = {
                                KimoHaptics.performSnapTick(view, true)
                                showSettings = !showSettings
                            }
                        )
                        TeleprompterMinimalIconButton(
                            icon = if (isScrolling) EditorIcons.Pause else EditorIcons.Play,
                            contentDescription = if (isScrolling) "Pause teleprompter" else "Scroll teleprompter",
                            tint = if (isScrolling) KimoPalette.FocusGold else Color.White.copy(alpha = 0.78f),
                            testTag = "teleprompter_play_pause_button",
                            onClick = {
                                KimoHaptics.performSnapTick(view, true)
                                onSetScrolling(!isScrolling)
                            }
                        )
                        TeleprompterMinimalIconButton(
                            icon = AppIcons.Reset,
                            contentDescription = "Reset teleprompter to top",
                            tint = Color.White.copy(alpha = 0.72f),
                            testTag = "teleprompter_reset_button",
                            onClick = {
                                KimoHaptics.performSnapTick(view, true)
                                onResetScroll()
                            }
                        )
                        TeleprompterMinimalIconButton(
                            icon = if (config.isEditing) AppIcons.Check else AppIcons.Edit,
                            contentDescription = if (config.isEditing) "Save script edits" else "Edit script",
                            tint = if (config.isEditing) KimoPalette.ActiveEmerald else Color.White.copy(alpha = 0.72f),
                            testTag = "teleprompter_edit_button",
                            onClick = {
                                KimoHaptics.performSnapTick(view, true)
                                if (config.isEditing) {
                                    onSaveScript(draftTitle, draftBody, draftCategory, activeScript?.id)
                                }
                                onUpdateConfig { it.copy(isEditing = !it.isEditing, isExpanded = true) }
                            }
                        )
                        if (voiceFollowingListening) {
                            Icon(
                                imageVector = AudioIcons.MicrophoneActive,
                                contentDescription = "Voice-following active",
                                tint = KimoPalette.ActiveEmerald,
                                modifier = Modifier
                                    .padding(start = 4.dp)
                                    .size(16.dp)
                            )
                        }
                    }

                    // Bottom-Right Double-Line Diagonal Resize Grip (`//`) matching Instagram Edits reference
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(40.dp)
                            .pointerInput(Unit) {
                                var liveW = latestConfig.widthFraction
                                var liveH = latestConfig.heightDp
                                detectDragGestures(
                                    onDragStart = {
                                        liveW = latestConfig.widthFraction
                                        liveH = latestConfig.heightDp
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        val measuredW = latestContainerSize.width.takeIf { it > 0 }?.toFloat() ?: 520f
                                        val dHeightDp = with(density) { dragAmount.y.toDp().value }
                                        liveW = (liveW + dragAmount.x / measuredW).coerceIn(0.62f, 0.96f)
                                        liveH = (liveH + dHeightDp).coerceIn(115f, 320f)
                                        val step = ((liveH - 115f) / 24f).roundToInt()
                                        if (step != lastResizeHapticStep) {
                                            lastResizeHapticStep = step
                                            KimoHaptics.performSnapTick(view, true)
                                        }
                                        val snapW = liveW
                                        val snapH = liveH
                                        latestOnUpdateConfigLive { c ->
                                            c.copy(widthFraction = snapW, heightDp = snapH, isExpanded = true)
                                        }
                                    },
                                    onDragEnd = {
                                        val snapW = liveW
                                        val snapH = liveH
                                        latestOnUpdateConfig { c ->
                                            c.copy(widthFraction = snapW, heightDp = snapH, isExpanded = true)
                                        }
                                    },
                                    onDragCancel = {
                                        val snapW = liveW
                                        val snapH = liveH
                                        latestOnUpdateConfig { c ->
                                            c.copy(widthFraction = snapW, heightDp = snapH, isExpanded = true)
                                        }
                                    }
                                )
                            }
                            .testTag("teleprompter_resize_handle")
                    ) {
                        Canvas(modifier = Modifier.size(16.dp)) {
                            val strokeW = 2.dp.toPx()
                            val gripColor = Color.White.copy(alpha = 0.42f)
                            drawLine(
                                color = gripColor,
                                start = Offset(size.width * 0.18f, size.height * 0.88f),
                                end = Offset(size.width * 0.88f, size.height * 0.18f),
                                strokeWidth = strokeW,
                                cap = StrokeCap.Round
                            )
                            drawLine(
                                color = gripColor,
                                start = Offset(size.width * 0.56f, size.height * 0.92f),
                                end = Offset(size.width * 0.92f, size.height * 0.56f),
                                strokeWidth = strokeW,
                                cap = StrokeCap.Round
                            )
                        }
                    }
                }
            }
        }

        // Sleek Floating Popover directly below left edge (matching Edits speed + text size block sliders)
        AnimatedVisibility(
            visible = showSettings,
            enter = fadeIn() + scaleIn(
                initialScale = 0.92f,
                transformOrigin = TransformOrigin(0f, 0f)
            ),
            exit = fadeOut() + scaleOut(
                targetScale = 0.92f,
                transformOrigin = TransformOrigin(0f, 0f)
            )
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .padding(top = 6.dp)
                    .width(264.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(TELEPROMPTER_POPOVER_BG)
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .testTag("teleprompter_settings_panel")
            ) {
                EditsBlockThumbSlider(
                    label = "Teleprompter speed",
                    value = config.scrollSpeedPxPerSec,
                    range = 12f..140f,
                    onValueChange = { v -> onUpdateConfig { it.copy(scrollSpeedPxPerSec = v) } },
                    testTag = "teleprompter_speed_slider"
                )

                EditsBlockThumbSlider(
                    label = "Text size",
                    value = config.fontSizeSp,
                    range = 16f..44f,
                    onValueChange = { v -> onUpdateConfig { it.copy(fontSizeSp = v) } },
                    testTag = "teleprompter_size_slider"
                )

                // Compact expandable row for Scripts, Paste, Import, Opacity, Mirror, Voice-follow
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { showMoreOptions = !showMoreOptions }
                        .padding(vertical = 4.dp)
                        .testTag("teleprompter_more_options_toggle"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (showMoreOptions) "Less options" else "Scripts & options",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.72f),
                        fontWeight = FontWeight.Medium
                    )
                    Icon(
                        imageVector = if (showMoreOptions) AppIcons.ExpandLess else AppIcons.ExpandMore,
                        contentDescription = if (showMoreOptions) "Hide more options" else "Show more options",
                        tint = Color.White.copy(alpha = 0.72f),
                        modifier = Modifier.size(16.dp)
                    )
                }

                AnimatedVisibility(visible = showMoreOptions) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        // Quick Script actions (New / Paste / Import .txt)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            TeleprompterPopoverChip(
                                icon = AppIcons.Add,
                                label = "New",
                                testTag = "teleprompter_new_script",
                                onClick = {
                                    draftTitle = "Script ${scripts.size + 1}"
                                    draftBody = ""
                                    onSaveScript(draftTitle, draftBody, draftCategory, null)
                                    onUpdateConfig { it.copy(isEditing = true, isExpanded = true) }
                                    showSettings = false
                                }
                            )
                            TeleprompterPopoverChip(
                                icon = AppIcons.Paste,
                                label = "Paste",
                                testTag = "teleprompter_paste",
                                onClick = {
                                    scope.launch {
                                        val clipData = clipboard.getClipEntry()?.clipData
                                        val pasted = if (clipData != null && clipData.itemCount > 0) {
                                            clipData.getItemAt(0).coerceToText(context)?.toString().orEmpty()
                                        } else {
                                            ""
                                        }
                                        if (pasted.isNotBlank()) {
                                            draftBody = pasted
                                            onSaveScript(draftTitle, draftBody, draftCategory, activeScript?.id)
                                        }
                                    }
                                }
                            )
                            TeleprompterPopoverChip(
                                icon = MediaIcons.Document,
                                label = "Import",
                                testTag = "teleprompter_import_txt",
                                onClick = onImportTextFile
                            )
                        }

                        if (scripts.size > 1) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                scripts.forEach { script ->
                                    val selected = script.id == activeScript?.id
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        StudioSelectableChip(
                                            label = script.title,
                                            selected = selected,
                                            darkChrome = true,
                                            onClick = { onSelectScript(script.id) },
                                            testTag = "teleprompter_script_${script.id}"
                                        )
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .clickable { onDeleteScript(script.id) }
                                                .testTag("teleprompter_delete_script_${script.id}")
                                        ) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .size(28.dp)
                                                    .clip(CircleShape)
                                            ) {
                                                Icon(
                                                    imageVector = AppIcons.Close,
                                                    contentDescription = "Delete script",
                                                    tint = Color.White.copy(alpha = 0.65f),
                                                    modifier = Modifier.size(13.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        EditsBlockThumbSlider(
                            label = "Opacity",
                            value = config.backgroundOpacity,
                            range = 0.32f..0.94f,
                            onValueChange = { v -> onUpdateConfig { it.copy(backgroundOpacity = v) } },
                            testTag = "teleprompter_opacity_slider"
                        )

                        // Alignment & text color row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                listOf(
                                    Triple(TeleprompterTextAlign.LEFT, CameraIcons.AlignLeft, "Align left"),
                                    Triple(TeleprompterTextAlign.CENTER, CameraIcons.AlignCenter, "Align center"),
                                    Triple(TeleprompterTextAlign.RIGHT, CameraIcons.AlignRight, "Align right")
                                ).forEach { (align, icon, cd) ->
                                    TeleprompterMinimalIconButton(
                                        icon = icon,
                                        contentDescription = cd,
                                        tint = Color.White,
                                        activeBackground = config.alignment == align,
                                        testTag = "teleprompter_align_${align.name.lowercase()}",
                                        onClick = { onUpdateConfig { it.copy(alignment = align) } }
                                    )
                                }
                            }
                            KimoColorPaletteRow(
                                selectedHex = config.textColorHex,
                                onSelectHex = { hex -> onUpdateConfig { it.copy(textColorHex = hex) } },
                                swatches = TELEPROMPTER_COLORS,
                                swatchSize = 22.dp,
                                darkChrome = true,
                                pickerTitle = "Teleprompter Text Color",
                                testTagPrefix = "teleprompter_text_color",
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(start = 8.dp)
                            )
                        }

                        TeleprompterToggleRow(
                            label = "Auto-scroll on record",
                            checked = config.autoScrollDuringRecording,
                            onCheckedChange = { v -> onUpdateConfig { it.copy(autoScrollDuringRecording = v) } }
                        )
                        TeleprompterToggleRow(
                            label = "Mirror text",
                            checked = config.mirrorMode,
                            onCheckedChange = { v -> onUpdateConfig { it.copy(mirrorMode = v) } }
                        )
                        TeleprompterToggleRow(
                            label = "3s scroll countdown",
                            checked = config.countdownBeforeScrollSec > 0,
                            onCheckedChange = { enabled ->
                                onUpdateConfig { it.copy(countdownBeforeScrollSec = if (enabled) 3 else 0) }
                            }
                        )
                        if (voiceFollowingAvailableOffline) {
                            TeleprompterToggleRow(
                                label = "Voice-follow scroll",
                                checked = config.voiceFollowingEnabled,
                                onCheckedChange = { v -> onUpdateConfig { it.copy(voiceFollowingEnabled = v) } }
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Uses the unified app-wide horizontal pill thumb slider for Teleprompter speed, size, and opacity controls.
 */
@Composable
private fun EditsBlockThumbSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    testTag: String
) {
    com.kimo.design.components.StudioSlider(
        label = label,
        valueText = "",
        value = value,
        valueRange = range,
        onValueChange = onValueChange,
        compact = true,
        activeColor = Color.White,
        inactiveColor = Color.White.copy(alpha = 0.22f),
        labelColor = Color.White.copy(alpha = 0.94f),
        valueTextColor = Color.White,
        thumbIdleColor = Color.White,
        testTag = testTag
    )
}

@Composable
private fun TeleprompterMinimalIconButton(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    activeBackground: Boolean = false,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(38.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(if (activeBackground) Color.White.copy(alpha = 0.16f) else Color.Transparent)
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun TeleprompterPopoverChip(
    icon: ImageVector,
    label: String,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color.White.copy(alpha = 0.10f))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp)
            .testTag(testTag)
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
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false
        )
    }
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
            color = if (enabled) Color.White.copy(alpha = 0.88f) else Color.White.copy(alpha = 0.45f),
            modifier = Modifier.weight(1f)
        )
        StudioExpressiveSwitch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

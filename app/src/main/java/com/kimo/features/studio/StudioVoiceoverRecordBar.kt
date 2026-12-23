package com.kimo.features.studio

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import com.kimo.design.components.LocalStudioBorderless
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import com.kimo.core.audio.VoiceoverRecordStatus
import com.kimo.core.audio.VoiceoverRecordingSnapshot
import com.kimo.core.model.AudioEnhancementSpec
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.AudioIcons
import com.kimo.core.ui.icons.CameraIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.design.components.StudioIconButton
import com.kimo.design.components.StudioMicAmplitudeRipple
import com.kimo.design.components.StudioOdometerText
import com.kimo.design.components.StudioReactiveWaveform
import com.kimo.design.components.StudioTallyDot
import com.kimo.design.tokens.KimoHaptics
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Slim translucent bottom Voiceover Recording Bar for Edit Mode.
 * Keeps the video preview canvas 100% unobstructed while narrating and includes a 1-tap
 * Teleprompter toggle so creators can read a scrolling script while watching their video.
 */
@Composable
fun StudioVoiceoverRecordBar(
    visible: Boolean,
    recordingState: VoiceoverRecordingSnapshot,
    audioSpec: AudioEnhancementSpec,
    teleprompterVisible: Boolean,
    monitorVideoWhileRecording: Boolean,
    hapticsEnabled: Boolean,
    onToggleTeleprompter: () -> Unit,
    onToggleMonitorVideo: () -> Unit,
    onStartRecording: () -> Unit,
    onPauseRecording: () -> Unit,
    onResumeRecording: () -> Unit,
    onStopRecording: () -> Unit,
    onTogglePreview: () -> Unit,
    onDiscardRecording: () -> Unit,
    onSaveToTimeline: (autoDuck: Boolean, spec: AudioEnhancementSpec) -> Unit,
    onOpenFullAudioMixer: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    var micPermissionError by remember { mutableStateOf(false) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            micPermissionError = false
            onStartRecording()
        } else {
            micPermissionError = true
        }
    }

    fun requestOrStartRecord() {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            micPermissionError = false
            KimoHaptics.performPrimaryAction(view, hapticsEnabled)
            onStartRecording()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(
            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
            initialOffsetY = { it }
        ) + fadeIn(),
        exit = slideOutVertically(
            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
            targetOffsetY = { it }
        ) + fadeOut(),
        modifier = modifier
    ) {
        val totalTenths = (recordingState.elapsedMs / 100L).coerceAtLeast(0L)
        val mins = totalTenths / 600L
        val secs = (totalTenths / 10L) % 60L
        val tenths = totalTenths % 10L
        val timerLabel = String.format(Locale.US, "%02d:%02d.%d", mins, secs, tenths)
        val isRecording = recordingState.status == VoiceoverRecordStatus.RECORDING
        val recordPulseScale by animateFloatAsState(
            targetValue = if (isRecording) 1.08f else 1f,
            animationSpec = spring(stiffness = Spring.StiffnessMedium),
            label = "vo_record_pulse"
        )

        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            border = if (!LocalStudioBorderless.current) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)) else null,
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .testTag("studio_voiceover_record_bar")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Row 1: Compact live waveform + timer + Teleprompter & Mixer toggles + Close
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Live pulsing tally dot + rolling odometer timecode
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        StudioTallyDot(
                            active = isRecording,
                            color = if (isRecording) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                            dotSize = 7.dp
                        )
                        StudioOdometerText(
                            text = timerLabel,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = if (isRecording) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.testTag("vo_bar_timer")
                        )
                    }

                    // Slim live reactive spring-damped mic waveform meter
                    val activeBarColor = if (isRecording) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                    val idleBarColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.24f)
                    StudioReactiveWaveform(
                        peaks = recordingState.waveformPeaks,
                        active = isRecording,
                        activeColor = activeBarColor,
                        idleColor = idleBarColor,
                        barCount = 28,
                        modifier = Modifier
                            .weight(1f)
                            .height(26.dp)
                            .testTag("vo_bar_waveform")
                    )

                    // 1-tap crisp rounded-square Teleprompter toggle matching Edits style
                    Surface(
                        onClick = {
                            KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                            onToggleTeleprompter()
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = if (teleprompterVisible) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f)
                        },
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 40.dp)
                            .testTag("vo_bar_teleprompter_toggle")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = CameraIcons.Teleprompter,
                                contentDescription = "Toggle Teleprompter",
                                tint = if (teleprompterVisible) MaterialTheme.colorScheme.surface
                                else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Script",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (teleprompterVisible) MaterialTheme.colorScheme.surface
                                else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    StudioIconButton(
                        icon = EditorIcons.Tune,
                        contentDescription = "Open Audio Mixer",
                        onClick = onOpenFullAudioMixer,
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        hapticsEnabled = hapticsEnabled,
                        testTag = "vo_bar_open_mixer"
                    )

                    StudioIconButton(
                        icon = AppIcons.Close,
                        contentDescription = "Close Voiceover Recorder",
                        onClick = {
                            if (isRecording || recordingState.status == VoiceoverRecordStatus.PAUSED) {
                                onStopRecording()
                            }
                            onDismiss()
                        },
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        hapticsEnabled = hapticsEnabled,
                        testTag = "vo_bar_close"
                    )
                }

                if (micPermissionError) {
                    Text(
                        text = "Microphone permission is required to record voiceover.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                // Row 2: Clean centered Edits-style circular crimson Record transport + Sync toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    // Sync video monitor toggle
                    Surface(
                        onClick = {
                            KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                            onToggleMonitorVideo()
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = if (monitorVideoWhileRecording) {
                            MaterialTheme.colorScheme.surfaceVariant
                        } else {
                            Color.Transparent
                        },
                        border = if (!LocalStudioBorderless.current) {
                            BorderStroke(
                                1.dp,
                                if (monitorVideoWhileRecording) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                                else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                            )
                        } else {
                            null
                        },
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 40.dp)
                            .testTag("vo_bar_monitor_video_toggle")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = EditorIcons.Play,
                                contentDescription = "Watch video while recording",
                                tint = if (monitorVideoWhileRecording) MaterialTheme.colorScheme.onSurface
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Sync",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = if (monitorVideoWhileRecording) MaterialTheme.colorScheme.onSurface
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    // Primary Record / Pause / Stop / Save controls
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        when (recordingState.status) {
                            VoiceoverRecordStatus.IDLE -> {
                                // Prominent Edits-style crimson circular record button with crisp white outer ring
                                Surface(
                                    onClick = { requestOrStartRecord() },
                                    shape = CircleShape,
                                    color = Color.Transparent,
                                    border = BorderStroke(2.5.dp, Color.White),
                                    modifier = Modifier
                                        .size(62.dp)
                                        .testTag("vo_bar_record_button")
                                ) {
                                    Box(
                                        modifier = Modifier.padding(5.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(50.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.error),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = AudioIcons.Microphone,
                                                contentDescription = "Start Recording",
                                                tint = Color.White,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            VoiceoverRecordStatus.RECORDING -> {
                                StudioIconButton(
                                    icon = EditorIcons.Pause,
                                    contentDescription = "Pause Recording",
                                    onClick = onPauseRecording,
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    hapticsEnabled = hapticsEnabled,
                                    testTag = "vo_bar_pause_button"
                                )
                                val liveMicAmp = recordingState.waveformPeaks.lastOrNull() ?: 0.15f
                                StudioMicAmplitudeRipple(
                                    active = true,
                                    amplitude = liveMicAmp,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(76.dp)
                                ) {
                                    Surface(
                                        onClick = {
                                            KimoHaptics.performConfirm(view, hapticsEnabled)
                                            onStopRecording()
                                        },
                                        shape = CircleShape,
                                        color = Color.Transparent,
                                        border = BorderStroke(2.5.dp, Color.White),
                                        modifier = Modifier
                                            .graphicsLayer {
                                                scaleX = recordPulseScale
                                                scaleY = recordPulseScale
                                            }
                                            .size(62.dp)
                                            .testTag("vo_bar_stop_button")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Box(
                                                modifier = Modifier
                                                    .size(24.dp)
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(MaterialTheme.colorScheme.error)
                                            )
                                        }
                                    }
                                }
                            }

                            VoiceoverRecordStatus.PAUSED -> {
                                Surface(
                                    onClick = onResumeRecording,
                                    shape = CircleShape,
                                    color = Color.Transparent,
                                    border = BorderStroke(2.5.dp, Color.White),
                                    modifier = Modifier
                                        .size(62.dp)
                                        .testTag("vo_bar_resume_button")
                                ) {
                                    Box(
                                        modifier = Modifier.padding(5.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(50.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.error),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = AudioIcons.Microphone,
                                                contentDescription = "Resume Recording",
                                                tint = Color.White,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }
                                }
                                StudioIconButton(
                                    icon = EditorIcons.Stop,
                                    contentDescription = "Stop Recording",
                                    onClick = onStopRecording,
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    hapticsEnabled = hapticsEnabled,
                                    testTag = "vo_bar_stop_button"
                                )
                            }

                            VoiceoverRecordStatus.STOPPED_READY -> {
                                StudioIconButton(
                                    icon = if (recordingState.isPreviewPlaying) EditorIcons.Pause else EditorIcons.Play,
                                    contentDescription = "Preview Take",
                                    onClick = onTogglePreview,
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    hapticsEnabled = hapticsEnabled,
                                    testTag = "vo_bar_preview_button"
                                )
                                StudioIconButton(
                                    icon = AppIcons.Delete,
                                    contentDescription = "Discard Take",
                                    tint = MaterialTheme.colorScheme.error,
                                    onClick = onDiscardRecording,
                                    containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                                    hapticsEnabled = hapticsEnabled,
                                    testTag = "vo_bar_discard_button"
                                )
                                Surface(
                                    onClick = {
                                        KimoHaptics.performConfirm(view, hapticsEnabled)
                                        onSaveToTimeline(true, audioSpec)
                                    },
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("vo_bar_save_button")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(
                                            imageVector = AppIcons.Check,
                                            contentDescription = "Add to Timeline",
                                            tint = MaterialTheme.colorScheme.surface,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = "Add",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.surface
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Subtle status label balancing the right side
                    Text(
                        text = when (recordingState.status) {
                            VoiceoverRecordStatus.IDLE -> "Tap to rec"
                            VoiceoverRecordStatus.RECORDING -> "Live"
                            VoiceoverRecordStatus.PAUSED -> "Paused"
                            VoiceoverRecordStatus.STOPPED_READY -> "Ready"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        modifier = Modifier.widthIn(min = 54.dp)
                    )
                }
            }
        }
    }
}

/**
 * Floating draggable & auto-scrolling Teleprompter overlay for Edit Mode voiceover recording.
 * Floats cleanly above the preview canvas (high Z-order) with translucent backdrop so the user
 * can watch the video AND read their script simultaneously.
 */
@Composable
fun StudioEditorTeleprompterOverlay(
    visible: Boolean,
    initialScript: String,
    isRecording: Boolean,
    hapticsEnabled: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    var scriptText by rememberSaveable(initialScript) {
        mutableStateOf(
            initialScript.ifBlank {
                "Tap Edit to paste or write your voiceover script.\n\nPress Auto-Scroll or Record to read hands-free while watching your video."
            }
        )
    }
    var isEditingScript by remember { mutableStateOf(false) }
    var isScrolling by remember { mutableStateOf(false) }
    var scrollSpeed by rememberSaveable { mutableFloatStateOf(1.0f) }
    var fontSizeSp by rememberSaveable { mutableFloatStateOf(18f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    val scrollState = rememberScrollState()

    // Auto-start scrolling when recording starts if user hasn't paused it
    LaunchedEffect(isRecording) {
        if (isRecording && !isEditingScript) {
            isScrolling = true
        } else if (!isRecording) {
            isScrolling = false
        }
    }

    LaunchedEffect(isScrolling, scrollSpeed, visible) {
        while (visible && isScrolling && !isEditingScript) {
            val stepPx = (1.6f * scrollSpeed).roundToInt().coerceAtLeast(1)
            if (scrollState.value < scrollState.maxValue) {
                scrollState.scrollTo((scrollState.value + stepPx).coerceAtMost(scrollState.maxValue))
            } else {
                isScrolling = false
            }
            delay(32L)
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + slideInVertically { -it / 3 },
        exit = fadeOut() + slideOutVertically { -it / 3 },
        modifier = modifier.zIndex(920f)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.92f),
            contentColor = MaterialTheme.colorScheme.inverseOnSurface,
            shape = RoundedCornerShape(20.dp),
            border = if (!LocalStudioBorderless.current) BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)) else null,
            modifier = Modifier
                .widthIn(max = 360.dp)
                .fillMaxWidth(0.92f)
                .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        offsetX = (offsetX + dragAmount.x).coerceIn(-160f, 160f)
                        offsetY = (offsetY + dragAmount.y).coerceIn(-40f, 360f)
                    }
                }
                .testTag("studio_editor_teleprompter_overlay")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = CameraIcons.Teleprompter,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.88f),
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "Teleprompter",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Surface(
                            onClick = {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                isScrolling = !isScrolling
                            },
                            shape = CircleShape,
                            color = if (isScrolling) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.16f),
                            modifier = Modifier.testTag("vo_teleprompter_play_scroll")
                        ) {
                            Icon(
                                imageVector = if (isScrolling) EditorIcons.Pause else EditorIcons.Play,
                                contentDescription = if (isScrolling) "Pause Scroll" else "Auto Scroll",
                                tint = Color.White,
                                modifier = Modifier
                                    .padding(6.dp)
                                    .size(14.dp)
                            )
                        }
                        Surface(
                            onClick = {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                scrollSpeed = when {
                                    scrollSpeed < 1.0f -> 1.0f
                                    scrollSpeed < 1.6f -> 1.6f
                                    else -> 0.6f
                                }
                            },
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.16f),
                            modifier = Modifier.testTag("vo_teleprompter_speed")
                        ) {
                            Text(
                                text = String.format(Locale.US, "%.1fx", scrollSpeed),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        Surface(
                            onClick = {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                fontSizeSp = if (fontSizeSp >= 22f) 15f else fontSizeSp + 3f
                            },
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.16f),
                            modifier = Modifier.testTag("vo_teleprompter_font_size")
                        ) {
                            Text(
                                text = "Aa",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        Surface(
                            onClick = {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                isEditingScript = !isEditingScript
                            },
                            shape = CircleShape,
                            color = if (isEditingScript) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.16f),
                            modifier = Modifier.testTag("vo_teleprompter_edit")
                        ) {
                            Text(
                                text = if (isEditingScript) "Done" else "Edit",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        Surface(
                            onClick = onDismiss,
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.16f),
                            modifier = Modifier.testTag("vo_teleprompter_close")
                        ) {
                            Icon(
                                imageVector = AppIcons.Close,
                                contentDescription = "Close Teleprompter",
                                tint = Color.White,
                                modifier = Modifier
                                    .padding(6.dp)
                                    .size(14.dp)
                            )
                        }
                    }
                }

                if (isEditingScript) {
                    OutlinedTextField(
                        value = scriptText,
                        onValueChange = { scriptText = it },
                        placeholder = { Text("Write your narration script…", color = Color.White.copy(alpha = 0.6f)) },
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 120.dp)
                            .testTag("vo_teleprompter_input")
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 64.dp, max = 124.dp)
                            .verticalScroll(scrollState)
                    ) {
                        Text(
                            text = scriptText,
                            color = Color.White,
                            fontSize = fontSizeSp.sp,
                            lineHeight = (fontSizeSp * 1.38f).sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

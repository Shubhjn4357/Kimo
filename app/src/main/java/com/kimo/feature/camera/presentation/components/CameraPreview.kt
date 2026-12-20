package com.kimo.feature.camera.presentation.components

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import androidx.annotation.OptIn
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Observer
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.compose.PlayerSurface
import com.kimo.core.rendering.HardwarePreviewBuffer
import com.kimo.core.ui.icons.AppIconSize
import com.kimo.core.ui.icons.CameraIcons
import com.kimo.design.components.StudioPrimaryPillButton
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoPalette
import com.kimo.feature.camera.data.camera.CameraXController
import com.kimo.feature.camera.domain.model.AnamorphicDeSqueeze
import com.kimo.feature.camera.domain.model.BuiltInGreenScreenBackdrops
import com.kimo.feature.camera.domain.model.CameraCaptureMode
import com.kimo.feature.camera.domain.model.CameraEffectKind
import com.kimo.feature.camera.domain.model.CameraFilterCatalog
import com.kimo.feature.camera.domain.model.CameraFlashMode
import com.kimo.feature.camera.domain.model.CameraLensFacing
import com.kimo.feature.camera.domain.model.CameraLookRecipe
import com.kimo.feature.camera.domain.model.CameraTool
import com.kimo.feature.camera.domain.model.CameraTrackedTargetBox
import com.kimo.feature.camera.domain.model.CameraUiState
import com.kimo.feature.camera.domain.model.CineMistStrength
import com.kimo.feature.camera.domain.model.DualCameraMode
import com.kimo.feature.camera.domain.model.FocusTapIndicator
import com.kimo.feature.camera.domain.model.GreenScreenConfig
import com.kimo.feature.camera.domain.model.RecordingPhase
import com.kimo.feature.camera.domain.model.StudioPortraitMode
import com.kimo.feature.camera.effects.DoubleBufferedMaskStore
import com.kimo.feature.camera.effects.GreenScreenBgController
import com.kimo.feature.camera.effects.GreenScreenGestureLayer
import com.kimo.feature.camera.effects.GreenScreenTransformState
import com.kimo.feature.camera.effects.StageLightMaskAnalyzer
import com.kimo.feature.camera.presentation.state.CameraHudMode
import com.kimo.feature.camera.sensors.CameraOrientationSensor
import com.kimo.feature.camera.sensors.HorizonGyroBuffer
import com.kimo.feature.camera.sensors.HorizonRollTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Unified single-pass AGSL RuntimeShader combining:
 * 1. Highlight shoulder roll-off + photographic finishing
 * 2. Active Filter / Retouch / Effect 3x3 color matrix + RGB offset
 * 3. YCbCr Chroma Key + spill suppression
 *
 * Eliminates double GPU offscreen passes (PreviewView RenderEffect + Compose RenderEffect)
 * and prevents per-frame RuntimeShader/RenderEffect allocations during 60/120fps camera rendering.
 */
private const val UNIFIED_CAMERA_LIVE_SHADER = """
    uniform shader inputShader;
    uniform float uApplyPhotoFinish;
    uniform float uApplyGrade;
    uniform float4 uRowR;
    uniform float4 uRowG;
    uniform float4 uRowB;
    uniform float uApplyChroma;
    uniform float3 uKeyColor;
    uniform float uThreshold;
    uniform float uSoftness;
    uniform float uSpill;

    float2 rgbToCbCr(float3 rgb) {
        float cb = -0.168736 * rgb.r - 0.331264 * rgb.g + 0.5 * rgb.b;
        float cr = 0.5 * rgb.r - 0.418688 * rgb.g - 0.081312 * rgb.b;
        return float2(cb, cr);
    }

    half4 main(float2 fragCoord) {
        half4 color = inputShader.eval(fragCoord);
        float3 rgb = max(color.rgb, float3(0.0));

        // 1. Chroma key alpha mask evaluated on raw sensor color before stylized grading
        float mask = 1.0;
        if (uApplyChroma > 0.5) {
            float2 fgChroma = rgbToCbCr(rgb);
            float2 keyChroma = rgbToCbCr(uKeyColor);
            float dist = distance(fgChroma, keyChroma);
            mask = smoothstep(uThreshold, uThreshold + max(uSoftness, 0.02), dist);
            if (uSpill > 0.01) {
                float edgeFactor = mix(1.0, 0.42, mask) * uSpill;
                float origLuma = dot(rgb, float3(0.299, 0.587, 0.114));
                if (uKeyColor.g >= uKeyColor.b && uKeyColor.g >= uKeyColor.r) {
                    rgb.g -= max(0.0, rgb.g - (rgb.r + rgb.b) * 0.5) * edgeFactor;
                } else if (uKeyColor.b >= uKeyColor.r && uKeyColor.b >= uKeyColor.g) {
                    rgb.b -= max(0.0, rgb.b - (rgb.r + rgb.g) * 0.5) * edgeFactor;
                } else {
                    rgb.r -= max(0.0, rgb.r - (rgb.g + rgb.b) * 0.5) * edgeFactor;
                }
                float newLuma = dot(rgb, float3(0.299, 0.587, 0.114));
                rgb = clamp(rgb + float3((origLuma - newLuma) * 0.35), 0.0, 1.0);
            }
        }

        // 2. Photographic highlight roll-off & subtle contrast
        if (uApplyPhotoFinish > 0.5) {
            float3 over = max(rgb - float3(0.82), float3(0.0));
            float3 shoulder = float3(0.82) + (over / (float3(1.0) + over * 2.2)) * 0.24;
            rgb = mix(rgb, shoulder, step(float3(0.82), rgb));
            rgb = clamp((rgb - float3(0.5)) * 1.03 + float3(0.5), 0.0, 1.0);
            rgb.r += 0.006;
            rgb.b -= 0.0045;
            float lumaP = dot(rgb, float3(0.2126, 0.7152, 0.0722));
            float maxC = max(rgb.r, max(rgb.g, rgb.b));
            float minC = min(rgb.r, min(rgb.g, rgb.b));
            float satBoost = mix(1.05, 1.0, clamp(maxC - minC, 0.0, 1.0) * 0.45);
            rgb = mix(float3(lumaP), rgb, satBoost);
        }

        // 3. Active Filter / Retouch / Effect color matrix (single-pass GPU)
        if (uApplyGrade > 0.5) {
            float rOut = dot(rgb, uRowR.xyz) + uRowR.w;
            float gOut = dot(rgb, uRowG.xyz) + uRowG.w;
            float bOut = dot(rgb, uRowB.xyz) + uRowB.w;
            rgb = float3(rOut, gOut, bOut);
        }

        rgb = clamp(rgb, 0.0, 1.0);
        return half4(rgb * mask, color.a * mask);
    }
"""

/**
 * High-performance rounded CameraX PreviewView engineered for 60/120fps fluidity:
 * - Single consolidated CameraOrientationSensor driving Horizontal Lock, HUD Level, and UI rotation (fixes CAM-06).
 * - Zero-cancellation continuous pinch-to-zoom + double-tap lens flip + tap-to-focus + long-press AE/AF Lock.
 * - Coupled vertical EV sun slider (-5..+5) attached directly beside the focus box.
 * - Real-time GPU AGSL Green Screen over built-in gradients, custom photos, AND live looping ExoPlayer videos (fixes CAM-02).
 * - Adaptive inscribed Horizontal Lock matching recorded MP4 HorizonLockGlEffect 1:1 (fixes CAM-01).
 */
@Composable
fun CameraPreview(
    state: CameraUiState,
    controller: CameraXController,
    sampleLiveTiles: Boolean,
    hapticsEnabled: Boolean = true,
    onLiveTileFrame: (ImageBitmap?) -> Unit,
    onRequestCameraPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onCapabilitiesReady: (com.kimo.feature.camera.domain.model.CameraCapabilities) -> Unit,
    onZoomObserved: (Float) -> Unit,
    onSetZoom: (Float) -> Unit,
    onSetExposure: (Int) -> Unit,
    onFocusTap: (Float, Float, Boolean) -> Unit,
    onUnlockAeAf: () -> Unit = {},
    onFlipCamera: () -> Unit = {},
    onSwipeCaptureMode: (Int) -> Unit = {},
    onSensorOrientationChanged: (Float) -> Unit = {},
    onHorizonRollChanged: (Float, Float, Float) -> Unit = { _, _, _ -> },
    onSplitScreenDrag: (Float) -> Unit = {},
    onTapOpener: (focusSubtitle: Boolean) -> Unit = {},
    recordingStartedNonce: Int = 0,
    onUpdateGreenScreenTransform: (scale: Float, offsetX: Float, offsetY: Float) -> Unit = { _, _, _ -> },
    onResetGreenScreenTransform: () -> Unit = {},
    onHistogramUpdated: (List<Float>) -> Unit = {},
    onToggleVoiceIsolation: () -> Unit = {},
    onSwapDualCamera: () -> Unit = {},
    onCloseDualCamera: () -> Unit = {},
    liveTileBitmapProvider: () -> ImageBitmap? = { null },
    liveHistogramBins: List<Float> = emptyList(),
    liveAudioLevelDb: Float = -60f,
    liveAudioPeakHoldDb: Float = -60f,
    liveAudioClipping: Boolean = false,
    frozenSlotBitmaps: Map<Int, ImageBitmap> = emptyMap(),
    onDualHardwareStateChanged: (Boolean, String?) -> Unit = { _, _ -> },
    onSelectMultiPanelSlot: (Int) -> Unit = {},
    onUpdateMultiPanelSplitRatios: (Float?, Float?, Float?) -> Unit = { _, _, _ -> },
    onUpdateMultiPanelPipTransform: (Float, Float, Float, Float) -> Unit = { _, _, _, _ -> },
    onUpdateMultiPanelSlotTransform: (Int, Float, Float, Float, Float) -> Unit = { _, _, _, _, _ -> },
    onResetMultiPanelSlotTransform: (Int) -> Unit = {},
    onToggleFreezeMultiPanelSlot: (Int, Bitmap?) -> Unit = { _, _ -> },
    onFreezeAndFlipMultiPanelSlot: (Int, Bitmap?) -> Unit = { _, _ -> },
    onClearFrozenMultiPanelSlots: () -> Unit = {},
    onToggleMultiPanelSlotMirror: (Int) -> Unit = {},
    onPickMultiPanelSlotMedia: (Int) -> Unit = {},
    onClearMultiPanelSlotMedia: (Int) -> Unit = {},
    onMultiPanelVideoPositionChanged: (Int, Long) -> Unit = { _, _ -> },
    onRequestLocationPermission: () -> Unit = {},
    onPhysicalLensSwitched: (Boolean) -> Unit = {},
    onReady: () -> Unit,
    onError: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    val haptic = LocalHapticFeedback.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }
    var secondaryPreviewViewRef by remember { mutableStateOf<PreviewView?>(null) }
    var dualHardwareBindFailed by remember { mutableStateOf(false) }
    var containerSize by remember { mutableStateOf(IntSize(1, 1)) }
    var isStreaming by remember { mutableStateOf(false) }
    val isEmulator = remember { CameraXController.isEmulatorDevice() }
    var glProcessorActive by remember { mutableStateOf(!isEmulator) }
    var physicalLensSwitchNonce by remember { mutableIntStateOf(0) }
    var lastPhysicalSwitchIsUw by remember { mutableStateOf(false) }
    val latestOnPhysicalLensSwitched by rememberUpdatedState(onPhysicalLensSwitched)

    // Track last applied GPU RenderEffect signature so AndroidView.update NEVER rebuilds RenderThread needlessly
    var lastAppliedEffectSignature by remember { mutableStateOf<String?>(null) }

    // Single consolidated sensor state read strictly in draw phase / GL thread (zero CameraPreview recompositions!)
    val continuousRollDeg = remember { mutableFloatStateOf(0f) }
    val shakeOffsetXNorm = remember { mutableFloatStateOf(0f) }
    val shakeOffsetYNorm = remember { mutableFloatStateOf(0f) }
    val horizonLevelDeg = remember { mutableFloatStateOf(0f) }
    val horizonCardinalDeg = remember { mutableFloatStateOf(0f) }
    val horizonIsLevel = remember { mutableStateOf(true) }
    var greenScreenPreviewBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    var neuralCutoutBitmap by remember { mutableStateOf<ImageBitmap?>(null) }

    val neuralVisionRuntime = remember(context) {
        (context.applicationContext as? com.kimo.application.KimoApplication)
            ?.container
            ?.mediaPipeNeuralVisionRuntime
    }
    val hasSelfieSegmenterModel = remember(neuralVisionRuntime, state.greenScreen.enabled, state.captureMode) {
        neuralVisionRuntime?.hasSelfieSegmenterInstalled() == true
    }

    val latestZoom by rememberUpdatedState(state.zoomRatio)
    val latestMinZoom by rememberUpdatedState(state.capabilities.minZoomRatio)
    val latestMaxZoom by rememberUpdatedState(state.capabilities.maxZoomRatio)
    val latestOnSetZoom by rememberUpdatedState(onSetZoom)
    val latestOnFocusTap by rememberUpdatedState(onFocusTap)
    val latestOnFlipCamera by rememberUpdatedState(onFlipCamera)
    val latestOnLiveTileFrame by rememberUpdatedState(onLiveTileFrame)
    val latestOnSensorOrientationChanged by rememberUpdatedState(onSensorOrientationChanged)
    val latestOnHorizonRollChanged by rememberUpdatedState(onHorizonRollChanged)
    val latestHorizonLock by rememberUpdatedState(state.quality.horizontalLockEnabled)
    val latestShowLevel by rememberUpdatedState(state.quality.showLevelIndicator)
    val latestHaptics by rememberUpdatedState(hapticsEnabled)
    val latestOnHistogramUpdated by rememberUpdatedState(onHistogramUpdated)
    val latestOnCloseDualCamera by rememberUpdatedState(onCloseDualCamera)
    val latestLensFacing by rememberUpdatedState(state.lensFacing)
    val latestOnSwipeCaptureMode by rememberUpdatedState(onSwipeCaptureMode)
    val latestCanSwipeMode by rememberUpdatedState(
        !state.isDualOrMultiPanelActive &&
            state.recordingPhase == RecordingPhase.IDLE &&
            !state.greenScreen.enabled &&
            !(state.captureMode == CameraCaptureMode.PRO && state.manualPro.splitScreenEnabled) &&
            state.activeTool != CameraTool.FILTERS &&
            state.activeTool != CameraTool.EFFECTS &&
            state.activeTool != CameraTool.RETOUCH
    )

    // Ensure preview ref clears cleanly when permission drops so re-grant remounts cleanly immediately
    LaunchedEffect(state.cameraPermissionGranted) {
        if (!state.cameraPermissionGranted) {
            previewViewRef = null
            isStreaming = false
            greenScreenPreviewBitmap = null
            neuralCutoutBitmap = null
        }
    }

    // 200Hz hardware-fused TYPE_GAME_ROTATION_VECTOR ring buffer ONLY when Horizontal Lock is active
    val horizonGyroBuffer = remember(context) { HorizonGyroBuffer(context) }
    val gyroUiRollState = horizonGyroBuffer.uiRollDegrees.collectAsStateWithLifecycle()
    DisposableEffect(horizonGyroBuffer, controller, state.quality.horizontalLockEnabled) {
        if (state.quality.horizontalLockEnabled) {
            horizonGyroBuffer.start()
            controller.attachHorizonGyroBuffer(horizonGyroBuffer)
        } else {
            controller.attachHorizonGyroBuffer(null)
            horizonGyroBuffer.stop()
            horizonGyroBuffer.clear()
        }
        onDispose {
            controller.attachHorizonGyroBuffer(null)
            horizonGyroBuffer.stop()
        }
    }

    // Consolidated CameraOrientationSensor: low-rate UI cardinal detection by default,
    // dynamically upgrading to high-precision gyro fusion ONLY when Horizon Lock or Level HUD is active.
    val sensorPrecision = if (state.quality.horizontalLockEnabled || state.quality.showLevelIndicator) {
        CameraOrientationSensor.PrecisionMode.HIGH_PRECISION_GYRO
    } else {
        CameraOrientationSensor.PrecisionMode.COARSE_UI_ONLY
    }
    val orientationSensor = remember(context) { CameraOrientationSensor(context) }
    DisposableEffect(orientationSensor, controller, sensorPrecision) {
        var lastCardinal = 0f
        var wasLevel = true
        if (sensorPrecision == CameraOrientationSensor.PrecisionMode.COARSE_UI_ONLY) {
            continuousRollDeg.floatValue = 0f
            shakeOffsetXNorm.floatValue = 0f
            shakeOffsetYNorm.floatValue = 0f
            controller.liveGlProcessor.updateMotionTransform(
                horizonLockEnabled = false,
                rollDegrees = 0f,
                shakeOffsetX = 0f,
                shakeOffsetY = 0f,
                rollingShutterSkew = 0f
            )
        }
        orientationSensor.start(precisionMode = sensorPrecision) { orientation ->
            horizonLevelDeg.floatValue = orientation.cardinalTiltDegrees
            horizonCardinalDeg.floatValue = orientation.cardinalRotationDegrees
            horizonIsLevel.value = orientation.isLevel
            if (latestShowLevel && orientation.isLevel && !wasLevel) {
                KimoHaptics.performSnapTick(view, latestHaptics)
            }
            wasLevel = orientation.isLevel
            if (latestHorizonLock) {
                continuousRollDeg.floatValue = orientation.unwrappedRollDegrees
                shakeOffsetXNorm.floatValue = orientation.shakeOffsetX
                shakeOffsetYNorm.floatValue = orientation.shakeOffsetY
                controller.liveGlProcessor.updateMotionTransform(
                    horizonLockEnabled = true,
                    rollDegrees = orientation.unwrappedRollDegrees,
                    shakeOffsetX = orientation.shakeOffsetX,
                    shakeOffsetY = orientation.shakeOffsetY,
                    rollingShutterSkew = orientation.rollingShutterSkew
                )
                latestOnHorizonRollChanged(
                    orientation.unwrappedRollDegrees,
                    orientation.shakeOffsetX,
                    orientation.shakeOffsetY
                )
            } else {
                if (abs(continuousRollDeg.floatValue) > 0.05f) continuousRollDeg.floatValue = 0f
                if (abs(shakeOffsetXNorm.floatValue) > 0.001f) shakeOffsetXNorm.floatValue = 0f
                if (abs(shakeOffsetYNorm.floatValue) > 0.001f) shakeOffsetYNorm.floatValue = 0f
                controller.liveGlProcessor.updateMotionTransform(
                    horizonLockEnabled = false,
                    rollDegrees = 0f,
                    shakeOffsetX = 0f,
                    shakeOffsetY = 0f,
                    rollingShutterSkew = 0f
                )
            }
            if (orientation.cardinalRotationDegrees != lastCardinal) {
                lastCardinal = orientation.cardinalRotationDegrees
                latestOnSensorOrientationChanged(lastCardinal)
            }
        }
        onDispose {
            orientationSensor.stop()
        }
    }

    // Observe real CameraX preview stream state for seamless transition veil
    DisposableEffect(previewViewRef, lifecycleOwner) {
        val pv = previewViewRef
        if (pv == null) {
            onDispose { }
        } else {
            val observer = Observer<PreviewView.StreamState> { streamState ->
                isStreaming = streamState == PreviewView.StreamState.STREAMING
            }
            pv.previewStreamState.observe(lifecycleOwner, observer)
            onDispose {
                runCatching { pv.previewStreamState.removeObserver(observer) }
            }
        }
    }

    // Smooth 3D flip animation when toggling Front <-> Back lens
    val lensFlipAnim = remember { Animatable(0f) }
    var initializedLens by remember { mutableStateOf(false) }
    LaunchedEffect(state.lensFacing) {
        if (!initializedLens) {
            initializedLens = true
            return@LaunchedEffect
        }
        lensFlipAnim.snapTo(-14f)
        lensFlipAnim.animateTo(
            targetValue = 0f,
            animationSpec = spring(dampingRatio = 0.78f, stiffness = 360f)
        )
    }

    // Crisp 110ms optical shutter blink when capturing a still photo
    val shutterBlinkAlpha = remember { Animatable(0f) }
    LaunchedEffect(state.shutterFlashNonce) {
        if (state.shutterFlashNonce > 0) {
            shutterBlinkAlpha.snapTo(0.85f)
            shutterBlinkAlpha.animateTo(0f, animationSpec = tween(130, easing = FastOutSlowInEasing))
        }
    }

    // Release CameraX resources cleanly when leaving the screen
    DisposableEffect(Unit) {
        onDispose {
            latestOnLiveTileFrame(null)
            controller.release()
        }
    }

    // Green Screen backdrop bitmap cache loaded asynchronously on IO with bounded size, cleared when Green Screen is off
    val useGpuAgslChromaKey = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    val latestGsConfig by rememberUpdatedState(state.greenScreen)
    val cachedCustomBgBitmap by produceState<Bitmap?>(
        initialValue = null,
        key1 = state.greenScreen.enabled,
        key2 = state.greenScreen.backgroundLocalPath,
        key3 = state.greenScreen.backgroundIsVideo
    ) {
        val path = state.greenScreen.backgroundLocalPath
        value = if (state.greenScreen.enabled &&
            !state.greenScreen.backgroundIsVideo &&
            !path.isNullOrBlank()
        ) {
            withContext(Dispatchers.IO) {
                runCatching {
                    val file = File(path)
                    if (!file.exists()) null else {
                        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeFile(path, bounds)
                        var sampleSize = 1
                        val maxEdge = 1440
                        while ((bounds.outWidth / sampleSize) > maxEdge || (bounds.outHeight / sampleSize) > maxEdge) {
                            sampleSize *= 2
                        }
                        BitmapFactory.Options().apply {
                            inSampleSize = sampleSize
                            inPreferredConfig = Bitmap.Config.ARGB_8888
                        }.let { opts -> BitmapFactory.decodeFile(path, opts) }
                    }
                }.getOrNull()
            }
        } else {
            null
        }
    }

    // Dynamic ML Subject Segmentation: instantiated strictly when Portrait / Blur / Green Screen Smart Cutout is active,
    // and immediately closed & deloaded on mode switches so standard Video/Photo modes carry zero ML overhead.
    val wantsSubjectCutout = (state.greenScreen.enabled && state.greenScreen.useOfflinePersonSegmentation) ||
        state.captureMode.usesDslrApertureBlur ||
        (state.activeEffect.enabled && state.activeEffect.kind == CameraEffectKind.BG_BLUR)
    val selfieSegmenterFile = remember(wantsSubjectCutout, neuralVisionRuntime, hasSelfieSegmenterModel) {
        if (wantsSubjectCutout) neuralVisionRuntime?.resolveSelfieSegmenterFile() else null
    }
    val depthModelFile = remember(wantsSubjectCutout, neuralVisionRuntime) {
        if (wantsSubjectCutout) neuralVisionRuntime?.resolveMonocularDepthFile() else null
    }
    val doubleBufferedMaskStore = remember(wantsSubjectCutout) {
        if (wantsSubjectCutout) DoubleBufferedMaskStore() else null
    }
    val stageLightMaskAnalyzer = remember(
        wantsSubjectCutout,
        context,
        doubleBufferedMaskStore,
        selfieSegmenterFile,
        depthModelFile
    ) {
        val store = doubleBufferedMaskStore
        if (wantsSubjectCutout && store != null) {
            StageLightMaskAnalyzer(
                context = context,
                maskStore = store,
                modelFile = selfieSegmenterFile,
                depthModelFile = depthModelFile,
                isFrontCamera = state.lensFacing == CameraLensFacing.FRONT
            )
        } else {
            null
        }
    }

    val latestStageLightMaskAnalyzer by rememberUpdatedState(stageLightMaskAnalyzer)
    val useAiGpuMaskFeed = glProcessorActive && wantsSubjectCutout && (stageLightMaskAnalyzer?.isModelReady == true)
    val useNeuralPersonCutout = !glProcessorActive &&
        hasSelfieSegmenterModel &&
        state.greenScreen.enabled &&
        state.greenScreen.useOfflinePersonSegmentation
    val needsFrameAnalysis = useAiGpuMaskFeed || useNeuralPersonCutout

    DisposableEffect(stageLightMaskAnalyzer, doubleBufferedMaskStore, controller) {
        val analyzer = stageLightMaskAnalyzer
        val store = doubleBufferedMaskStore
        if (analyzer != null && store != null) {
            controller.attachMaskStore(store)
            analyzer.onNoPersonDetected = {
                controller.liveGlProcessor.clearAiPersonMask()
            }
        } else {
            controller.setDirectImageAnalyzer(null)
            controller.attachMaskStore(null)
            controller.liveGlProcessor.clearAiPersonMask()
        }
        onDispose {
            analyzer?.onNoPersonDetected = null
            controller.setDirectImageAnalyzer(null)
            controller.attachMaskStore(null)
            store?.reset()
            controller.liveGlProcessor.clearAiPersonMask()
            analyzer?.close()
        }
    }

    LaunchedEffect(
        useAiGpuMaskFeed,
        state.lensFacing,
        state.captureMode,
        state.activeEffect.enabled,
        state.activeEffect.kind,
        state.greenScreen.enabled,
        stageLightMaskAnalyzer,
        doubleBufferedMaskStore,
        controller
    ) {
        val analyzer = stageLightMaskAnalyzer
        if (analyzer != null) {
            val isFront = state.lensFacing == CameraLensFacing.FRONT
            analyzer.isFrontCamera = isFront
            analyzer.allowNonHumanDepth = !state.greenScreen.enabled &&
                (state.captureMode.usesDslrApertureBlur || (state.activeEffect.enabled && state.activeEffect.kind == CameraEffectKind.BG_BLUR))
            analyzer.enableSegmentation = useAiGpuMaskFeed
            analyzer.isEnabled = useAiGpuMaskFeed
            controller.setDirectImageAnalyzer(if (useAiGpuMaskFeed) analyzer else null)
        } else {
            controller.setDirectImageAnalyzer(null)
        }
        if (!useAiGpuMaskFeed) {
            doubleBufferedMaskStore?.reset()
            controller.liveGlProcessor.clearAiPersonMask()
        }
    }

    // Clear neural cutout immediately when disabled
    LaunchedEffect(useNeuralPersonCutout) {
        if (!useNeuralPersonCutout) {
            neuralCutoutBitmap = null
        }
    }

    // Reset Portrait focus plane back to auto subject tracking on lens switch or leaving Portrait/Studio mode
    LaunchedEffect(state.lensFacing, state.captureMode.usesDslrApertureBlur, stageLightMaskAnalyzer, controller) {
        controller.liveGlProcessor.clearUserFocusOverride()
        stageLightMaskAnalyzer?.focusPointNormX = 0.5f
        stageLightMaskAnalyzer?.focusPointNormY = 0.46f
    }

    val hasProGpuEffect = state.captureMode == CameraCaptureMode.PRO && (
        state.manualPro.focusPeakingEnabled ||
            state.manualPro.zebraStripesEnabled ||
            state.manualPro.falseColorEnabled ||
            state.manualPro.cineMistStrength != CineMistStrength.OFF ||
            state.manualPro.splitScreenEnabled ||
            state.manualPro.lightTrailsEnabled ||
            state.manualPro.whiteBalanceKelvin != null
        )
    val hasCustomGpuLook = (state.activeFilter.id != CameraFilterCatalog.NONE.id && state.filterIntensity > 0.02f) ||
        state.photographicStyle.isActive ||
        state.quality.colorMode == com.kimo.feature.camera.domain.model.CameraColorMode.LOG ||
        (state.retouch.enabled && !state.retouch.isDefault) ||
        (state.activeEffect.enabled && state.activeEffect.kind != CameraEffectKind.NONE && state.activeEffect.intensity > 0.01f) ||
        state.greenScreen.enabled ||
        state.quality.horizontalLockEnabled ||
        state.quality.anamorphicDeSqueeze != AnamorphicDeSqueeze.OFF ||
        controller.liveGlProcessor.hasActive3dLutForPhotoCapture() ||
        state.captureMode.isPortraitOrStudio ||
        hasProGpuEffect

    // Rebind CameraX ONLY when hardware session inputs genuinely change (never on Horizon Lock or Video/Photo/Studio switches!)
    val lastAnalysisTs = remember { java.util.concurrent.atomic.AtomicLong(0L) }
    val hardwareSessionGroup = controller.hardwareSessionGroup(state.captureMode)
    val wantsDualHardwareConcurrent = state.isDualOrMultiPanelActive &&
        state.capabilities.supportsConcurrentDualCamera &&
        !dualHardwareBindFailed
    val isPortraitHardwareBokeh = state.captureMode == CameraCaptureMode.PORTRAIT && !hasCustomGpuLook
    val wideBypassExtension = state.isWideAngleMode && (
        state.captureMode == CameraCaptureMode.PORTRAIT ||
            state.nightBoostEnabled ||
            state.quality.colorMode == com.kimo.feature.camera.domain.model.CameraColorMode.HDR
        )
    LaunchedEffect(
        state.cameraPermissionGranted,
        state.cameraAvailable,
        state.lensFacing,
        wantsDualHardwareConcurrent,
        hardwareSessionGroup,
        isPortraitHardwareBokeh,
        wideBypassExtension,
        state.quality.resolution,
        state.quality.fps,
        state.quality.colorMode,
        state.quality.ultraHdrEnabled,
        state.quality.rawCaptureEnabled,
        state.quality.videoStabilizationEnabled,
        state.nightBoostEnabled,
        hasCustomGpuLook,
        needsFrameAnalysis,
        useAiGpuMaskFeed,
        depthModelFile,
        previewViewRef
    ) {
        val pv = previewViewRef ?: return@LaunchedEffect
        if (wantsDualHardwareConcurrent) return@LaunchedEffect
        if (state.cameraPermissionGranted && state.cameraAvailable) {
            controller.bindCamera(
                lifecycleOwner = lifecycleOwner,
                previewView = pv,
                lensFacing = state.lensFacing,
                qualityConfig = state.quality,
                flashMode = state.flashMode,
                captureMode = state.captureMode,
                nightBoostEnabled = state.nightBoostEnabled,
                hasCustomGpuLook = hasCustomGpuLook,
                zoomRatio = state.zoomRatio,
                enableFrameAnalysis = needsFrameAnalysis,
                onAnalysisFrame = if (needsFrameAnalysis) {
                    { rawFrame ->
                        try {
                            val now = android.os.SystemClock.uptimeMillis()
                            if (now - lastAnalysisTs.get() >= 48L) {
                                lastAnalysisTs.set(now)
                                if (useAiGpuMaskFeed) {
                                    val maskFrame = neuralVisionRuntime?.segmentForegroundMaskBytes(rawFrame)
                                    if (maskFrame != null) {
                                        controller.liveGlProcessor.uploadAiPersonMask(
                                            maskBytes = maskFrame.maskBytes,
                                            width = maskFrame.width,
                                            height = maskFrame.height
                                        )
                                    }
                                } else {
                                    val gs = latestGsConfig
                                    val seg = neuralVisionRuntime?.segmentForegroundCutout(
                                        source = rawFrame,
                                        threshold = (0.30f + gs.threshold * 0.45f).coerceIn(0.25f, 0.78f),
                                        softness = (0.10f + gs.edgeSoftness * 0.45f).coerceIn(0.08f, 0.35f)
                                    )
                                    if (seg != null) {
                                        neuralCutoutBitmap = seg.asImageBitmap()
                                    }
                                }
                            }
                        } finally {
                            if (!rawFrame.isRecycled) rawFrame.recycle()
                        }
                    }
                } else null,
                onCapabilitiesReady = { caps ->
                    onCapabilitiesReady(caps.copy(supportsNeuralDepthModel = depthModelFile != null))
                },
                onZoomChanged = onZoomObserved,
                onGlProcessorActiveChanged = { active -> glProcessorActive = active },
                onPhysicalLensSwitched = { enteringUw ->
                    lastPhysicalSwitchIsUw = enteringUw
                    physicalLensSwitchNonce++
                    latestOnPhysicalLensSwitched(enteringUw)
                },
                onReady = onReady,
                onError = onError
            )
        }
    }

    // Zero-rebind Camera2 hardware profile sync when switching Video <-> Photo <-> Portrait (syncs AF, Face Detect & Scene Mode)
    LaunchedEffect(state.captureMode, state.cameraPermissionGranted, state.cameraAvailable, controller) {
        if (state.cameraPermissionGranted && state.cameraAvailable) {
            controller.syncCaptureModeHardwareProfile(state.captureMode)
        }
    }

    // Zero-rebind Horizon Lock hardware profile sync (OIS ON + OEM EIS OFF + Ultrawide FOV auto-widen/restore)
    LaunchedEffect(
        state.quality.horizontalLockEnabled,
        state.captureMode,
        state.quality.videoStabilizationEnabled,
        state.lensFacing,
        state.cameraPermissionGranted,
        state.cameraAvailable,
        controller
    ) {
        if (state.cameraPermissionGranted && state.cameraAvailable) {
            controller.syncHorizonLockHardwareProfile(
                enabled = state.quality.horizontalLockEnabled,
                captureMode = state.captureMode,
                videoStabilizationEnabled = state.quality.videoStabilizationEnabled,
                lensFacing = state.lensFacing
            )
        }
    }

    // Dedicated PRO & Hardware Portrait DSLR Mode: apply Camera2 manual ISO / Shutter / Focus / White Balance live without rebinding
    LaunchedEffect(
        state.manualPro,
        state.captureMode,
        state.cameraPermissionGranted,
        state.cameraAvailable,
        controller
    ) {
        if (state.cameraPermissionGranted && state.cameraAvailable) {
            controller.applyManualProControls(
                config = state.manualPro,
                isProMode = state.captureMode.supportsManualDslrControls
            )
        }
    }

    // Live GPU Exposure Histogram (~8Hz readback strictly when Pro Mode Histogram is toggled ON)
    DisposableEffect(
        state.captureMode,
        state.manualPro.histogramEnabled,
        glProcessorActive,
        state.cameraPermissionGranted,
        state.cameraAvailable,
        controller
    ) {
        val shouldStreamHistogram = state.captureMode == CameraCaptureMode.PRO &&
            state.manualPro.histogramEnabled &&
            glProcessorActive &&
            state.cameraPermissionGranted &&
            state.cameraAvailable
        if (shouldStreamHistogram) {
            controller.liveGlProcessor.setHistogramCallback(true) { bins ->
                latestOnHistogramUpdated(bins)
            }
        } else {
            controller.liveGlProcessor.setHistogramCallback(false, null)
        }
        onDispose {
            controller.liveGlProcessor.setHistogramCallback(false, null)
        }
    }

    // CPU PreviewView luminance fallback sampler whenever GL histogram readback is inactive
    LaunchedEffect(
        state.captureMode,
        state.manualPro.histogramEnabled,
        glProcessorActive,
        state.cameraPermissionGranted,
        state.cameraAvailable,
        previewViewRef
    ) {
        val needsCpuFallback = state.captureMode == CameraCaptureMode.PRO &&
            state.manualPro.histogramEnabled &&
            !glProcessorActive &&
            state.cameraPermissionGranted &&
            state.cameraAvailable
        if (!needsCpuFallback) return@LaunchedEffect
        while (isActive) {
            val pv = previewViewRef
            if (pv != null && pv.width > 0 && pv.height > 0) {
                val raw = controller.snapshotPreviewBitmap(pv)
                if (raw != null && !raw.isRecycled) {
                    val bins = withContext(Dispatchers.Default) {
                        val sampleBmp = Bitmap.createScaledBitmap(raw, 64, 64, false)
                        val pixels = IntArray(sampleBmp.width * sampleBmp.height)
                        sampleBmp.getPixels(pixels, 0, sampleBmp.width, 0, 0, sampleBmp.width, sampleBmp.height)
                        if (sampleBmp !== raw) sampleBmp.recycle()
                        computeBitmapLuminanceHistogramBins(pixels)
                    }
                    if (!raw.isRecycled) raw.recycle()
                    latestOnHistogramUpdated(bins)
                }
            }
            delay(220L)
        }
    }

    // Resilient Dual-Camera Concurrent Hardware binding (zero-error fallback to Single-ISP Live Split)
    LaunchedEffect(
        state.isDualOrMultiPanelActive,
        state.dualCameraSwapped,
        state.capabilities.supportsConcurrentDualCamera,
        dualHardwareBindFailed,
        state.cameraPermissionGranted,
        state.cameraAvailable,
        previewViewRef,
        secondaryPreviewViewRef
    ) {
        if (!state.isDualOrMultiPanelActive) {
            // Never unbind provider here (bindCamera handles rebind cleanly without racing)
            controller.unbindDualConcurrentCamera(unbindProvider = false)
            secondaryPreviewViewRef = null
            dualHardwareBindFailed = false
            onClearFrozenMultiPanelSlots()
            onDualHardwareStateChanged(false, null)
            return@LaunchedEffect
        }
        if (!state.capabilities.supportsConcurrentDualCamera || dualHardwareBindFailed) {
            onDualHardwareStateChanged(false, null)
            return@LaunchedEffect
        }
        val primaryPv = previewViewRef ?: return@LaunchedEffect
        val secondaryPv = secondaryPreviewViewRef ?: return@LaunchedEffect
        if (state.cameraPermissionGranted && state.cameraAvailable) {
            controller.bindDualConcurrentCamera(
                lifecycleOwner = lifecycleOwner,
                primaryPreviewView = primaryPv,
                secondaryPreviewView = secondaryPv,
                swapped = state.dualCameraSwapped,
                onBound = { active ->
                    onDualHardwareStateChanged(active, null)
                    onReady()
                },
                onFallbackSingleLens = { infoMsg ->
                    dualHardwareBindFailed = true
                    onDualHardwareStateChanged(false, infoMsg)
                }
            )
        }
    }

    // Zero-stall live tile feed for Filters, Effects, 33 Frames Deck, AND crisp HD Multi-Panel Split panels!
    val needsLiveTileFeed = sampleLiveTiles ||
        (state.isDualOrMultiPanelActive && (!state.isDualHardwareConcurrentActive || state.multiPanel.layout.panelCount > 2))
    val useHighResLiveFeed = state.isDualOrMultiPanelActive
    DisposableEffect(
        needsLiveTileFeed,
        useHighResLiveFeed,
        glProcessorActive,
        state.cameraPermissionGranted,
        state.cameraAvailable,
        controller
    ) {
        if (needsLiveTileFeed && glProcessorActive && state.cameraPermissionGranted && state.cameraAvailable) {
            controller.liveGlProcessor.setLiveTileSampling(
                enabled = true,
                highResMode = useHighResLiveFeed
            ) { tileImg ->
                latestOnLiveTileFrame(tileImg)
            }
        } else {
            controller.liveGlProcessor.setLiveTileSampling(enabled = false, highResMode = false, onTileReady = null)
            if (!needsLiveTileFeed) {
                latestOnLiveTileFrame(null)
            }
        }
        onDispose {
            controller.liveGlProcessor.setLiveTileSampling(enabled = false, highResMode = false, onTileReady = null)
        }
    }

    LaunchedEffect(
        needsLiveTileFeed,
        useHighResLiveFeed,
        glProcessorActive,
        state.cameraPermissionGranted,
        state.cameraAvailable,
        previewViewRef,
        state.recordingPhase
    ) {
        val isRecording = state.recordingPhase == com.kimo.feature.camera.domain.model.RecordingPhase.RECORDING
        if (glProcessorActive || !needsLiveTileFeed || !state.cameraPermissionGranted || !state.cameraAvailable ||
            (isRecording && !useHighResLiveFeed)
        ) {
            return@LaunchedEffect
        }
        while (isActive) {
            val pv = previewViewRef
            if (pv != null && pv.width > 0 && pv.height > 0) {
                val raw = controller.snapshotPreviewBitmap(pv)
                if (raw != null && !raw.isRecycled) {
                    val targetW = if (useHighResLiveFeed) 720 else 96
                    val scaledImg = withContext(Dispatchers.Default) {
                        HardwarePreviewBuffer.downsampleCameraBitmap(raw, targetWidthPx = targetW)
                    }
                    raw.recycle()
                    if (scaledImg != null) {
                        latestOnLiveTileFrame(scaledImg)
                    }
                }
            }
            delay(if (useHighResLiveFeed) 50L else 220L)
        }
    }

    // Push custom Green Screen Photo backdrop into GPU texture once (zero per-frame uploads)
    LaunchedEffect(cachedCustomBgBitmap, state.greenScreen.enabled, state.greenScreen.backgroundIsVideo, glProcessorActive) {
        if (glProcessorActive && state.greenScreen.enabled && !state.greenScreen.backgroundIsVideo && !useNeuralPersonCutout) {
            controller.liveGlProcessor.setGreenScreenPhotoBackdrop(cachedCustomBgBitmap)
        } else {
            controller.liveGlProcessor.setGreenScreenPhotoBackdrop(null)
        }
    }

    // Lazily allocate GreenScreenBgController (ExoPlayer) strictly while a Green Screen video backdrop is active
    val glVideoBackdropPath = state.greenScreen.backgroundLocalPath?.takeIf {
        glProcessorActive &&
            state.greenScreen.enabled &&
            state.greenScreen.backgroundIsVideo &&
            !useNeuralPersonCutout &&
            File(it).exists()
    }
    val hasGlVideoBackdrop = glVideoBackdropPath != null
    val greenScreenBgController = remember(hasGlVideoBackdrop, context, controller) {
        if (hasGlVideoBackdrop) GreenScreenBgController(context, controller.liveGlProcessor) else null
    }
    DisposableEffect(greenScreenBgController) {
        onDispose {
            greenScreenBgController?.release()
        }
    }
    LaunchedEffect(glVideoBackdropPath, greenScreenBgController) {
        val bgCtrl = greenScreenBgController
        if (bgCtrl == null) {
            controller.liveGlProcessor.clearGreenScreenVideoBackdrop()
            return@LaunchedEffect
        }
        if (glVideoBackdropPath == null) {
            bgCtrl.stopVideoBackdrop()
        } else {
            bgCtrl.startVideoBackdrop(Uri.fromFile(File(glVideoBackdropPath)))
        }
    }
    LaunchedEffect(recordingStartedNonce, glVideoBackdropPath, greenScreenBgController) {
        if (recordingStartedNonce > 0 && glVideoBackdropPath != null) {
            greenScreenBgController?.syncForRecordingStart()
        }
    }

    // Live Edits-style Green Screen pinch-to-scale & drag-to-reposition state synced with GreenScreenConfig
    val greenScreenTransformState = remember {
        GreenScreenTransformState(
            initialScale = state.greenScreen.subjectScale,
            initialOffsetX = state.greenScreen.subjectOffsetX,
            initialOffsetY = state.greenScreen.subjectOffsetY
        )
    }
    LaunchedEffect(
        state.greenScreen.subjectScale,
        state.greenScreen.subjectOffsetX,
        state.greenScreen.subjectOffsetY
    ) {
        greenScreenTransformState.syncFromConfig(
            scale = state.greenScreen.subjectScale,
            offsetX = state.greenScreen.subjectOffsetX,
            offsetY = state.greenScreen.subjectOffsetY
        )
    }

    // Legacy pre-API 33 fallback compositor (ONLY runs if both GL SurfaceProcessor AND AGSL are unavailable)
    LaunchedEffect(
        glProcessorActive,
        state.greenScreen.enabled,
        state.greenScreen.backgroundLocalPath,
        state.greenScreen.backgroundIsVideo,
        state.cameraPermissionGranted,
        state.cameraAvailable,
        previewViewRef,
        cachedCustomBgBitmap,
        useGpuAgslChromaKey,
        useNeuralPersonCutout
    ) {
        if (glProcessorActive || useNeuralPersonCutout || useGpuAgslChromaKey || !state.greenScreen.enabled || !state.cameraPermissionGranted || !state.cameraAvailable) {
            greenScreenPreviewBitmap = null
            return@LaunchedEffect
        }
        val videoRetriever = if (state.greenScreen.backgroundIsVideo && !state.greenScreen.backgroundLocalPath.isNullOrBlank()) {
            runCatching {
                MediaMetadataRetriever().apply { setDataSource(state.greenScreen.backgroundLocalPath) }
            }.getOrNull()
        } else null
        val videoDurMs = videoRetriever?.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            ?.toLongOrNull()?.coerceAtLeast(500L) ?: 3_000L
        val startMs = System.currentTimeMillis()
        try {
            while (isActive) {
                val pv = previewViewRef
                if (pv != null && pv.width > 0 && pv.height > 0) {
                    val raw = controller.snapshotPreviewBitmap(pv)
                    if (raw != null && !raw.isRecycled) {
                        val cfg = latestGsConfig
                        val keyed = withContext(Dispatchers.Default) {
                            val dynamicBg = if (videoRetriever != null) {
                                val elapsedUs = ((System.currentTimeMillis() - startMs) % videoDurMs) * 1000L
                                runCatching {
                                    videoRetriever.getFrameAtTime(elapsedUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                                }.getOrNull()
                            } else cachedCustomBgBitmap
                            try {
                                composeGreenScreenPreviewFrame(
                                    cameraFrame = raw,
                                    config = cfg,
                                    customBackground = dynamicBg
                                )
                            } finally {
                                if (videoRetriever != null && dynamicBg != null && dynamicBg !== cachedCustomBgBitmap) {
                                    dynamicBg.recycle()
                                }
                            }
                        }
                        raw.recycle()
                        if (keyed != null) {
                            greenScreenPreviewBitmap = keyed.asImageBitmap()
                        }
                    }
                }
                delay(66L)
            }
        } finally {
            runCatching { videoRetriever?.release() }
        }
    }

    // Single-source-of-truth look recipe merging Filters + Styles + Retouch + Effects + Studio Portrait + Green Screen
    val activeFilter = state.activeFilter
    val lookRecipe = remember(
        state.captureMode,
        activeFilter.id,
        state.filterIntensity,
        state.photographicStyle,
        state.retouch,
        state.activeEffect,
        state.studioPortraitMode,
        state.studioBlurIntensity,
        state.studioCutoutBackdropHex,
        state.studioStageWhiteBackdrop,
        state.greenScreen,
        state.nightBoostEnabled,
        state.quality.colorMode,
        state.quality.anamorphicDeSqueeze,
        state.manualPro
    ) {
        CameraLookRecipe.fromUiState(state)
    }
    val activeGrade = remember(lookRecipe) {
        val base = lookRecipe.resolveEffectiveColorGradeSpec()
        val style = lookRecipe.photographicStyle
        if (!style.isActive) {
            base
        } else {
            val b = base ?: com.kimo.core.model.ColorGradeSpec(enabled = true)
            b.copy(
                enabled = true,
                exposure = (b.exposure + style.tone * 0.42f).coerceIn(-1.2f, 1.2f),
                contrast = (b.contrast - style.tone * 0.22f).coerceIn(-0.6f, 0.9f),
                saturation = (b.saturation + style.color * 0.85f).coerceIn(-1f, 1f),
                temperature = (b.temperature + style.color * 0.28f).coerceIn(-0.8f, 0.8f)
            )
        }
    }

    val blurRadiusPx = remember(state.activeEffect, state.retouch, state.captureMode, state.studioBlurIntensity) {
        when {
            state.activeEffect.enabled && state.activeEffect.kind == CameraEffectKind.BG_BLUR ->
                (state.activeEffect.intensity * 10f).coerceIn(1.5f, 12f)
            state.captureMode.usesDslrApertureBlur && state.studioBlurIntensity > 0.04f ->
                (state.studioBlurIntensity * 9f).coerceIn(0.8f, 10f)
            state.activeEffect.enabled && state.activeEffect.kind == CameraEffectKind.GLOW_HALATION ->
                (state.activeEffect.intensity * 2.2f).coerceIn(0f, 2.5f)
            state.retouch.enabled && state.retouch.skinSmoothing > 0.35f ->
                ((state.retouch.skinSmoothing - 0.35f) * 2.0f).coerceIn(0f, 1.4f)
            else -> 0f
        }
    }

    val effectSignature = remember(activeGrade, blurRadiusPx) {
        if (activeGrade == null && blurRadiusPx <= 0.05f) {
            "none"
        } else {
            "${activeGrade.hashCode()}|${(blurRadiusPx * 10f).roundToInt()}"
        }
    }

    // Push single-pass live GPU shader uniforms atomically to CameraLiveGlSurfaceProcessor (0 rebinds, 0 allocations per frame)
    val liveGlParams = remember(lookRecipe, useNeuralPersonCutout) {
        lookRecipe.toLiveRenderParams(useNeuralPersonCutout = useNeuralPersonCutout)
    }
    LaunchedEffect(liveGlParams, controller) {
        controller.liveGlProcessor.updateRenderParams(liveGlParams)
    }

    // Smooth optical crossfade + micro-scale settle across 1x <-> 0.6x ultra-wide physical lens switch
    var prevWideAngleMode by remember { mutableStateOf(state.isWideAngleMode) }
    var handledSwitchNonce by remember { mutableIntStateOf(0) }
    val uwLensVeilAlpha = remember { Animatable(0f) }
    val uwLensScale = remember { Animatable(1f) }
    LaunchedEffect(state.isWideAngleMode, physicalLensSwitchNonce) {
        val wideToggled = state.isWideAngleMode != prevWideAngleMode
        val physicalRebound = physicalLensSwitchNonce != handledSwitchNonce
        if (wideToggled || physicalRebound) {
            val enteringWide = if (physicalRebound) lastPhysicalSwitchIsUw else state.isWideAngleMode
            prevWideAngleMode = state.isWideAngleMode
            handledSwitchNonce = physicalLensSwitchNonce
            uwLensScale.snapTo(if (enteringWide) 1.045f else 0.955f)
            uwLensVeilAlpha.snapTo(if (physicalRebound) 0.28f else 0.22f)
            launch {
                uwLensScale.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(dampingRatio = 0.84f, stiffness = 460f)
                )
            }
            uwLensVeilAlpha.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
            )
        }
    }

    val transitionVeilAlpha by animateFloatAsState(
        targetValue = if (!isStreaming && state.cameraPermissionGranted && state.cameraAvailable) 0.48f else 0f,
        animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing),
        label = "camera_stream_veil"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(24.dp))
            .background(Color.Black)
            .onSizeChanged { containerSize = it }
            .testTag("camera_preview_container")
    ) {
        if (!state.cameraAvailable) {
            CameraUnavailablePlaceholder(
                title = "Camera Hardware Unavailable",
                body = "No active camera sensor was reported on this device. You can still import clips directly into the Editor."
            )
        } else if (!state.cameraPermissionGranted) {
            CameraPermissionPrompt(
                permanentlyDenied = state.cameraPermissionPermanentlyDenied,
                onRequestPermission = onRequestCameraPermission,
                onOpenSettings = onOpenAppSettings
            )
        } else {
            val hidingRawForNeuralCutout = useNeuralPersonCutout && neuralCutoutBitmap != null
            // Fallback-only AGSL RenderEffect (disabled completely when zero-copy GL SurfaceProcessor is active OR when unfiltered!)
            val applyChromaInShader = !glProcessorActive &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                state.greenScreen.enabled &&
                !useNeuralPersonCutout
            val applyGradeInShader = !glProcessorActive &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                activeGrade != null &&
                !hidingRawForNeuralCutout

            val unifiedShader = remember(glProcessorActive) {
                if (!glProcessorActive && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    RuntimeShader(UNIFIED_CAMERA_LIVE_SHADER)
                } else null
            }

            // Single cached Compose RenderEffect — ONLY allocated in fallback mode when a grade or chroma key is actually active!
            val cachedUnifiedRenderEffect = remember(
                glProcessorActive,
                unifiedShader,
                applyGradeInShader,
                activeGrade,
                applyChromaInShader,
                state.greenScreen.keyColor,
                state.greenScreen.customKeyColorHex,
                state.greenScreen.threshold,
                state.greenScreen.edgeSoftness,
                state.greenScreen.spillSuppression,
                hidingRawForNeuralCutout
            ) {
                if (glProcessorActive || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || unifiedShader == null || hidingRawForNeuralCutout) {
                    null
                } else if (!applyGradeInShader && !applyChromaInShader) {
                    null
                } else {
                    unifiedShader.setFloatUniform("uApplyPhotoFinish", 0f)
                    if (applyGradeInShader) {
                        val m = com.kimo.core.color.ColorGradingEngine.computeColorMatrixArray(activeGrade)
                        unifiedShader.setFloatUniform("uApplyGrade", 1f)
                        unifiedShader.setFloatUniform("uRowR", m[0], m[1], m[2], m[4] / 255f)
                        unifiedShader.setFloatUniform("uRowG", m[5], m[6], m[7], m[9] / 255f)
                        unifiedShader.setFloatUniform("uRowB", m[10], m[11], m[12], m[14] / 255f)
                    } else {
                        unifiedShader.setFloatUniform("uApplyGrade", 0f)
                        unifiedShader.setFloatUniform("uRowR", 1f, 0f, 0f, 0f)
                        unifiedShader.setFloatUniform("uRowG", 0f, 1f, 0f, 0f)
                        unifiedShader.setFloatUniform("uRowB", 0f, 0f, 1f, 0f)
                    }
                    if (applyChromaInShader) {
                        val (kr, kg, kb) = state.greenScreen.effectiveKeyRgb()
                        unifiedShader.setFloatUniform("uApplyChroma", 1f)
                        unifiedShader.setFloatUniform("uKeyColor", kr, kg, kb)
                        unifiedShader.setFloatUniform("uThreshold", state.greenScreen.threshold.coerceIn(0.05f, 0.85f))
                        unifiedShader.setFloatUniform("uSoftness", state.greenScreen.edgeSoftness.coerceIn(0.01f, 0.45f))
                        unifiedShader.setFloatUniform("uSpill", state.greenScreen.spillSuppression.coerceIn(0f, 1f))
                    } else {
                        unifiedShader.setFloatUniform("uApplyChroma", 0f)
                        unifiedShader.setFloatUniform("uKeyColor", 0f, 0.82f, 0.22f)
                        unifiedShader.setFloatUniform("uThreshold", 0.36f)
                        unifiedShader.setFloatUniform("uSoftness", 0.14f)
                        unifiedShader.setFloatUniform("uSpill", 0.45f)
                    }
                    AndroidRenderEffect.createRuntimeShaderEffect(unifiedShader, "inputShader").asComposeRenderEffect()
                }
            }

            // Native PreviewView RenderEffect is ALWAYS null when zero-copy GL SurfaceProcessor is active
            val pvNativeEffectSignature = remember(glProcessorActive, activeGrade, blurRadiusPx, hidingRawForNeuralCutout) {
                when {
                    glProcessorActive || hidingRawForNeuralCutout -> "none"
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                        if (blurRadiusPx > 0.05f) "blur_${(blurRadiusPx * 10f).roundToInt()}" else "none"
                    }
                    else -> effectSignature
                }
            }

            // Fallback AGSL Chroma Key backdrop sits behind PreviewView ONLY when GL SurfaceProcessor is inactive
            if (!glProcessorActive && state.greenScreen.enabled && useGpuAgslChromaKey && !useNeuralPersonCutout) {
                GreenScreenBackdropLayer(
                    config = state.greenScreen,
                    customPhotoBitmap = cachedCustomBgBitmap,
                    modifier = Modifier.fillMaxSize()
                )
            }

            AndroidView(
                factory = { ctx ->
                    PreviewView(ctx).apply {
                        // PERFORMANCE (hardware SurfaceView) on real devices; COMPATIBLE (TextureView) on emulators
                        // so Compose RoundedCornerShape clipping & streaming emulator capture never render black.
                        implementationMode = CameraXController.preferredPreviewImplementationMode()
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                        clipToOutline = !isEmulator
                        previewViewRef = this
                    }
                },
                update = { pv ->
                    if (previewViewRef !== pv) {
                        previewViewRef = pv
                        lastAppliedEffectSignature = null
                    }
                    val desiredMode = CameraXController.preferredPreviewImplementationMode(
                        useCompatibleForDual = state.isDualOrMultiPanelActive &&
                            (wantsDualHardwareConcurrent || state.isDualHardwareConcurrentActive)
                    )
                    if (pv.implementationMode != desiredMode) {
                        pv.implementationMode = desiredMode
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && lastAppliedEffectSignature != pvNativeEffectSignature) {
                        lastAppliedEffectSignature = pvNativeEffectSignature
                        val finalEffect = when {
                            pvNativeEffectSignature == "none" -> null
                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                                HardwarePreviewBuffer.getOrBuildCameraNativeRenderEffect(
                                    gradeSpec = null,
                                    blurRadiusPx = blurRadiusPx
                                )
                            }
                            else -> {
                                HardwarePreviewBuffer.getOrBuildCameraNativeRenderEffect(
                                    gradeSpec = activeGrade,
                                    blurRadiusPx = blurRadiusPx
                                )
                            }
                        }
                        pv.setRenderEffect(finalEffect)
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val lensScale = uwLensScale.value
                        if (glProcessorActive) {
                            // Zero-copy SurfaceView path: all color/chroma/blur/horizon transforms execute on GL thread!
                            alpha = 1f
                            renderEffect = null
                            rotationZ = 0f
                            rotationY = 0f
                            scaleX = lensScale
                            scaleY = lensScale
                            translationX = 0f
                            translationY = 0f
                        } else {
                            alpha = if (hidingRawForNeuralCutout) 0.001f else 1f
                            renderEffect = cachedUnifiedRenderEffect

                            val flip = lensFlipAnim.value
                            rotationY = if (abs(flip) > 0.05f) flip else 0f
                            cameraDistance = 14f * density

                            val gsSubjectScale = if (state.greenScreen.enabled) state.greenScreen.subjectScale.coerceIn(0.5f, 2.2f) else 1f
                            val baseTx = if (state.greenScreen.enabled) state.greenScreen.subjectOffsetX * size.width else 0f
                            val baseTy = if (state.greenScreen.enabled) state.greenScreen.subjectOffsetY * size.height else 0f

                            if (latestHorizonLock) {
                                val roll = continuousRollDeg.floatValue
                                val aspect = if (size.height > 1f) size.width / size.height else (9f / 16f)
                                val adaptiveScale = HorizonRollTrack.computeAdaptiveCropScale(roll, aspect) * 1.06f * gsSubjectScale * lensScale
                                rotationZ = -roll
                                scaleX = adaptiveScale
                                scaleY = adaptiveScale
                                translationX = baseTx + shakeOffsetXNorm.floatValue * size.width
                                translationY = baseTy + shakeOffsetYNorm.floatValue * size.height
                            } else {
                                rotationZ = 0f
                                val s = (if (abs(flip) > 0.05f) {
                                    (1f - (abs(flip) / 14f) * 0.04f) * gsSubjectScale
                                } else {
                                    gsSubjectScale
                                }) * lensScale
                                scaleX = s
                                scaleY = s
                                translationX = baseTx
                                translationY = baseTy
                            }
                        }
                    }
                    // Stable keys: NEVER key on zoomRatio so pinch gestures stay uninterrupted at 120Hz!
                    .pointerInput(Unit) {
                        var pinchZoom = latestZoom
                        var lastPinchMs = 0L
                        detectTransformGestures { _, _, zoomChange, _ ->
                            if (abs(zoomChange - 1f) > 0.002f) {
                                val nowMs = android.os.SystemClock.uptimeMillis()
                                if (nowMs - lastPinchMs > 180L || abs(pinchZoom - latestZoom) > 0.12f) {
                                    pinchZoom = latestZoom
                                }
                                lastPinchMs = nowMs
                                val prevPinch = pinchZoom
                                pinchZoom = (pinchZoom * zoomChange).coerceIn(latestMinZoom, latestMaxZoom)
                                val crossedDetent = (prevPinch < 1.0f && pinchZoom >= 1.0f) ||
                                    (prevPinch >= 1.0f && pinchZoom < 1.0f) ||
                                    (prevPinch < 0.92f && pinchZoom >= 0.92f) ||
                                    (prevPinch >= 0.92f && pinchZoom < 0.92f)
                                if (crossedDetent && latestHaptics) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    KimoHaptics.performSnapTick(view, true)
                                }
                                latestOnSetZoom(pinchZoom)
                            }
                        }
                    }
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onDoubleTap = {
                                KimoHaptics.performConfirm(view, latestHaptics)
                                latestOnFlipCamera()
                            },
                            onLongPress = { offset ->
                                val pv = previewViewRef ?: return@detectTapGestures
                                controller.lockFocusAndExposure(pv, offset.x, offset.y)
                                KimoHaptics.performConfirm(view, latestHaptics)
                                val fx = (offset.x / containerSize.width.coerceAtLeast(1)).coerceIn(0.05f, 0.95f)
                                val fy = (offset.y / containerSize.height.coerceAtLeast(1)).coerceIn(0.05f, 0.95f)
                                val analyzerFx = if (latestLensFacing == CameraLensFacing.FRONT) 1f - fx else fx
                                controller.liveGlProcessor.updateFocusPoint(fx, 1f - fy)
                                latestStageLightMaskAnalyzer?.focusPointNormX = analyzerFx
                                latestStageLightMaskAnalyzer?.focusPointNormY = fy
                                latestOnFocusTap(fx, fy, true)
                            },
                            onTap = { offset ->
                                val pv = previewViewRef ?: return@detectTapGestures
                                controller.tapToFocus(pv, offset.x, offset.y)
                                KimoHaptics.performSnapTick(view, latestHaptics)
                                val fx = (offset.x / containerSize.width.coerceAtLeast(1)).coerceIn(0.05f, 0.95f)
                                val fy = (offset.y / containerSize.height.coerceAtLeast(1)).coerceIn(0.05f, 0.95f)
                                val analyzerFx = if (latestLensFacing == CameraLensFacing.FRONT) 1f - fx else fx
                                controller.liveGlProcessor.updateFocusPoint(fx, 1f - fy)
                                latestStageLightMaskAnalyzer?.focusPointNormX = analyzerFx
                                latestStageLightMaskAnalyzer?.focusPointNormY = fy
                                latestOnFocusTap(fx, fy, false)
                            }
                        )
                    }
                    .pointerInput(Unit) {
                        var dragAccumX = 0f
                        var swipeCommitted = false
                        val swipeThresholdPx = 72.dp.toPx()
                        detectHorizontalDragGestures(
                            onDragStart = {
                                dragAccumX = 0f
                                swipeCommitted = false
                            },
                            onDragCancel = {
                                dragAccumX = 0f
                                swipeCommitted = false
                            },
                            onDragEnd = {
                                dragAccumX = 0f
                                swipeCommitted = false
                            },
                            onHorizontalDrag = { _, dragAmount ->
                                if (!latestCanSwipeMode || swipeCommitted) return@detectHorizontalDragGestures
                                dragAccumX += dragAmount
                                if (abs(dragAccumX) >= swipeThresholdPx) {
                                    swipeCommitted = true
                                    val step = if (dragAccumX < 0f) 1 else -1
                                    KimoHaptics.performSegmentSelect(view, latestHaptics)
                                    latestOnSwipeCaptureMode(step)
                                }
                            }
                        )
                    }
            )

            // Edits-style live Green Screen pinch-to-scale & drag-to-reposition overlay (active ONLY when Green Screen is enabled)
            val hudMode = remember(state.activeTool, state.recordingPhase, state.showSettingsSheet) {
                CameraHudMode.resolve(state, showNothingLutStrip = false)
            }
            GreenScreenGestureLayer(
                active = state.greenScreen.enabled && hudMode.allowsGreenScreenGestures,
                transformState = greenScreenTransformState,
                onLiveTransform = { scale, ox, oy ->
                    controller.liveGlProcessor.updateGreenScreenSubjectTransform(scale, ox, oy)
                },
                onCommitTransform = onUpdateGreenScreenTransform,
                modifier = Modifier.fillMaxSize()
            )

            // Real MediaPipe SelfieSegmenter foreground person cutout layer (+ opaque backdrop drawn cleanly over SurfaceView)
            val neuralImg = neuralCutoutBitmap
            if (useNeuralPersonCutout && neuralImg != null) {
                GreenScreenBackdropLayer(
                    config = state.greenScreen,
                    customPhotoBitmap = cachedCustomBgBitmap,
                    modifier = Modifier.fillMaxSize()
                )
                val neuralColorFilter = remember(activeGrade) {
                    activeGrade?.let { HardwarePreviewBuffer.getOrBuildColorFilter(it) }
                }
                Image(
                    bitmap = neuralImg,
                    contentDescription = "Live AI person cutout over green screen backdrop",
                    contentScale = ContentScale.Crop,
                    colorFilter = neuralColorFilter,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val gsSubjectScale = state.greenScreen.subjectScale.coerceIn(0.5f, 2.2f)
                            val baseTx = state.greenScreen.subjectOffsetX * size.width
                            val baseTy = state.greenScreen.subjectOffsetY * size.height
                            if (latestHorizonLock) {
                                val roll = continuousRollDeg.floatValue
                                val aspect = if (size.height > 1f) size.width / size.height else (9f / 16f)
                                val adaptiveScale = HorizonRollTrack.computeAdaptiveCropScale(roll, aspect) * 1.06f * gsSubjectScale
                                rotationZ = -roll
                                scaleX = adaptiveScale
                                scaleY = adaptiveScale
                                translationX = baseTx + shakeOffsetXNorm.floatValue * size.width
                                translationY = baseTy + shakeOffsetYNorm.floatValue * size.height
                            } else {
                                rotationZ = 0f
                                scaleX = gsSubjectScale
                                scaleY = gsSubjectScale
                                translationX = baseTx
                                translationY = baseTy
                            }
                        }
                )
            }

            // Legacy pre-API 33 Green Screen Compositor Layer
            val gsImg = greenScreenPreviewBitmap
            if (!useNeuralPersonCutout && !useGpuAgslChromaKey && state.greenScreen.enabled && gsImg != null) {
                Image(
                    bitmap = gsImg,
                    contentDescription = "Live green screen chroma key preview",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            if (latestHorizonLock) {
                                val roll = continuousRollDeg.floatValue
                                val aspect = if (size.height > 1f) size.width / size.height else (9f / 16f)
                                val adaptiveScale = HorizonRollTrack.computeAdaptiveCropScale(roll, aspect) * 1.06f
                                rotationZ = -roll
                                scaleX = adaptiveScale
                                scaleY = adaptiveScale
                                translationX = shakeOffsetXNorm.floatValue * size.width
                                translationY = shakeOffsetYNorm.floatValue * size.height
                            } else {
                                rotationZ = 0f
                                scaleX = 1f
                                scaleY = 1f
                                translationX = 0f
                                translationY = 0f
                            }
                        }
                )
            }

            // Fallback color wash on pre-Android 12 devices ONLY when GL SurfaceProcessor is inactive
            val showLegacyLookTint = !glProcessorActive &&
                Build.VERSION.SDK_INT < Build.VERSION_CODES.S &&
                activeFilter.id != CameraFilterCatalog.NONE.id && state.filterIntensity > 0.05f
            if (showLegacyLookTint) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Color(activeFilter.previewSwatchHex).copy(alpha = (state.filterIntensity * 0.14f).coerceIn(0f, 0.18f))
                        )
                )
            }

            // Optical edge vignette + film grain run inside single-pass GL shader when active (0 full-screen Canvas overdraw!)
            val vignetteStrength = if (glProcessorActive) 0f else (activeFilter.vignette * state.filterIntensity) +
                if (state.activeEffect.enabled && state.activeEffect.kind == CameraEffectKind.SOFT_VIGNETTE) {
                    state.activeEffect.intensity * 0.48f
                } else 0f
            val showGrain = !glProcessorActive && state.activeEffect.enabled && state.activeEffect.kind == CameraEffectKind.SUBTLE_GRAIN
            val showCreatorFrame = state.activeEffect.enabled && state.activeEffect.kind == CameraEffectKind.STUDIO_FRAME
            if (vignetteStrength > 0.04f || showGrain || showCreatorFrame) {
                CameraOpticalOverlay(
                    vignetteStrength = vignetteStrength,
                    grainIntensity = if (showGrain) state.activeEffect.intensity else 0f,
                    showCreatorFrame = showCreatorFrame
                )
            }

            // Rule-of-thirds composition grid
            if (state.quality.showGrid) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val gridColor = Color.White.copy(alpha = 0.22f)
                    val stroke = 1.dp.toPx()
                    drawLine(gridColor, Offset(size.width / 3f, 0f), Offset(size.width / 3f, size.height), stroke)
                    drawLine(gridColor, Offset(size.width * 2f / 3f, 0f), Offset(size.width * 2f / 3f, size.height), stroke)
                    drawLine(gridColor, Offset(0f, size.height / 3f), Offset(size.width, size.height / 3f), stroke)
                    drawLine(gridColor, Offset(0f, size.height * 2f / 3f), Offset(size.width, size.height * 2f / 3f), stroke)
                }
            }

            // Cinema Frame Guides (2.39:1 CinemaScope, 1.85:1 Flat, 9:16 Safe Zone)
            CinemaFrameGuidesOverlay(
                guide = state.quality.cinemaFrameGuide,
                modifier = Modifier.fillMaxSize()
            )

            // Interactive Multi-Panel Split & Dual-Camera Mode (2 / 3 / 4 Frames, Draggable Handles, Pinch/Zoom/Rotate)
            if (state.isDualOrMultiPanelActive) {
                CameraMultiPanelOverlay(
                    panelState = state.multiPanel,
                    lensFacing = state.lensFacing,
                    dualCameraSwapped = state.dualCameraSwapped,
                    canMountSecondaryHardware = wantsDualHardwareConcurrent,
                    hasConcurrentDualHardware = state.isDualHardwareConcurrentActive,
                    liveTileBitmapProvider = liveTileBitmapProvider,
                    frozenSlotBitmaps = frozenSlotBitmaps,
                    hapticsEnabled = hapticsEnabled,
                    onSecondaryPreviewReady = { secondaryPreviewViewRef = it },
                    onSelectSlot = onSelectMultiPanelSlot,
                    onUpdateSplitRatios = onUpdateMultiPanelSplitRatios,
                    onUpdatePipTransform = onUpdateMultiPanelPipTransform,
                    onUpdateSlotTransform = onUpdateMultiPanelSlotTransform,
                    onResetSlotTransform = onResetMultiPanelSlotTransform,
                    onToggleFreezeSlot = { slotIdx ->
                        if (frozenSlotBitmaps.containsKey(slotIdx)) {
                            onToggleFreezeMultiPanelSlot(slotIdx, null)
                        } else {
                            val snap = if (slotIdx == 1 && state.isDualHardwareConcurrentActive) {
                                controller.snapshotSecondaryPreviewBitmap()
                                    ?: previewViewRef?.let { pv -> controller.snapshotPreviewBitmap(pv) }
                            } else {
                                previewViewRef?.let { pv -> controller.snapshotPreviewBitmap(pv) }
                            }
                            onToggleFreezeMultiPanelSlot(slotIdx, snap)
                        }
                    },
                    onFreezeAndFlipSlot = { slotIdx ->
                        val snap = if (slotIdx == 1 && state.isDualHardwareConcurrentActive) {
                            controller.snapshotSecondaryPreviewBitmap()
                                ?: previewViewRef?.let { pv -> controller.snapshotPreviewBitmap(pv) }
                        } else {
                            previewViewRef?.let { pv -> controller.snapshotPreviewBitmap(pv) }
                        }
                        onFreezeAndFlipMultiPanelSlot(slotIdx, snap)
                    },
                    onToggleMirrorSlot = onToggleMultiPanelSlotMirror,
                    onSwapDualLenses = onSwapDualCamera,
                    onPickMediaForSlot = onPickMultiPanelSlotMedia,
                    onClearSlotMedia = onClearMultiPanelSlotMedia,
                    onVideoSlotPositionChanged = onMultiPanelVideoPositionChanged,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Live Canvas / Aspect Ratio crop matte overlay when aspect ratio != 9:16 Full
            if (state.quality.aspectRatio != com.kimo.core.model.AspectRatioPreset.PORTRAIT_9_16 &&
                state.quality.aspectRatio != com.kimo.core.model.AspectRatioPreset.CUSTOM
            ) {
                val targetAspect = state.quality.aspectRatio.width.toFloat() /
                    state.quality.aspectRatio.height.toFloat().coerceAtLeast(1f)
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("camera_aspect_ratio_mask")
                ) {
                    val w = size.width
                    val h = size.height
                    if (w > 1f && h > 1f) {
                        val viewAspect = w / h
                        val matteColor = Color.Black.copy(alpha = 0.68f)
                        val guideColor = Color.White.copy(alpha = 0.42f)
                        if (targetAspect > viewAspect) {
                            val cropH = (w / targetAspect).coerceIn(1f, h)
                            val barH = ((h - cropH) / 2f).coerceAtLeast(0f)
                            drawRect(matteColor, Offset(0f, 0f), androidx.compose.ui.geometry.Size(w, barH))
                            drawRect(matteColor, Offset(0f, h - barH), androidx.compose.ui.geometry.Size(w, barH))
                            drawLine(guideColor, Offset(0f, barH), Offset(w, barH), strokeWidth = 1.dp.toPx())
                            drawLine(guideColor, Offset(0f, h - barH), Offset(w, h - barH), strokeWidth = 1.dp.toPx())
                        } else {
                            val cropW = (h * targetAspect).coerceIn(1f, w)
                            val barW = ((w - cropW) / 2f).coerceAtLeast(0f)
                            drawRect(matteColor, Offset(0f, 0f), androidx.compose.ui.geometry.Size(barW, h))
                            drawRect(matteColor, Offset(w - barW, 0f), androidx.compose.ui.geometry.Size(barW, h))
                            drawLine(guideColor, Offset(barW, 0f), Offset(barW, h), strokeWidth = 1.dp.toPx())
                            drawLine(guideColor, Offset(w - barW, 0f), Offset(w - barW, h), strokeWidth = 1.dp.toPx())
                        }
                    }
                }
            }

            // Live 33-Frame Customizable Frame & Clock/GPS Stamp Overlay
            if (state.activeFrame.isActive) {
                val tel by controller.dslrTelemetry.collectAsStateWithLifecycle()
                val exifText = "24mm · f/1.8 · ISO ${tel.iso} · ${tel.formattedShutterSpeed()}"
                CameraLiveFrameOverlay(
                    customization = state.activeFrame,
                    stampData = state.liveStampData,
                    exifSummary = exifText,
                    horizonTiltDeg = horizonLevelDeg.floatValue,
                    isCompactPreviewCard = false,
                    onRequestLocationPermission = onRequestLocationPermission,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Live GPU Exposure Histogram + Focus Peaking HUD indicator (Pro Mode)
            if (state.captureMode == CameraCaptureMode.PRO &&
                (state.manualPro.histogramEnabled || state.manualPro.focusPeakingEnabled)
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(top = 60.dp, start = 14.dp)
                ) {
                    if (state.manualPro.histogramEnabled) {
                        LiveExposureHistogramOverlay(bins = liveHistogramBins)
                    }
                    if (state.manualPro.focusPeakingEnabled) {
                        val peakColor = Color(0xFF00E5FF)
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color.Black.copy(alpha = 0.28f),
                            border = BorderStroke(0.9.dp, peakColor.copy(alpha = 0.80f)),
                            modifier = Modifier.testTag("camera_pro_peaking_badge")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(peakColor)
                                )
                                Text(
                                    text = "PEAK · CYAN",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 8.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.5.sp
                                    ),
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }

            // Cinema False Color IRE Legend (preview-only luminance band guide)
            if (state.captureMode == CameraCaptureMode.PRO && state.manualPro.falseColorEnabled) {
                FalseColorIreLegendOverlay(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 12.dp)
                )
            }

            // Before/After Look Split-Screen draggable divider (preview-only RAW vs graded look)
            if (state.captureMode == CameraCaptureMode.PRO && state.manualPro.splitScreenEnabled) {
                SplitScreenDividerOverlay(
                    position = state.manualPro.splitScreenPosition,
                    onPositionChange = onSplitScreenDrag,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Live Audio Level Meter & Voice Isolation badge (Video / Pro Video modes)
            if (state.quality.audioMeterEnabled &&
                state.quality.recordAudio &&
                !state.isEffectiveStillCaptureMode &&
                state.audioPermissionGranted
            ) {
                LiveAudioLevelMeterOverlay(
                    levelDb = liveAudioLevelDb,
                    peakHoldDb = liveAudioPeakHoldDb,
                    isClipping = liveAudioClipping,
                    voiceIsolationEnabled = state.quality.voiceIsolationEnabled,
                    onToggleVoiceIsolation = onToggleVoiceIsolation,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 60.dp, end = 14.dp)
                )
            }

            // Live Opener Title Card Preview inside Viewfinder (non-overlapping with Teleprompter)
            val activeOpener = state.activeOpener
            AnimatedVisibility(
                visible = activeOpener != null,
                enter = fadeIn(tween(220)) + scaleIn(initialScale = 0.90f, animationSpec = spring(dampingRatio = 0.78f)) +
                    slideInVertically(tween(220)) { -it / 4 },
                exit = fadeOut(tween(150)),
                modifier = Modifier
                    .align(if (state.teleprompter.visible) Alignment.BottomCenter else Alignment.TopCenter)
                    .padding(
                        top = if (state.teleprompter.visible) 0.dp else 84.dp,
                        bottom = if (state.teleprompter.visible) 184.dp else 0.dp
                    )
            ) {
                if (activeOpener != null) {
                    AnimatedContent(
                        targetState = activeOpener,
                        transitionSpec = {
                            (fadeIn(tween(220)) + scaleIn(initialScale = 0.92f)) togetherWith fadeOut(tween(140))
                        },
                        label = "camera_opener_live_preview"
                    ) { opener ->
                        // 2027 Minimal Borderless Editorial Opener Typography — tap directly on text to edit in bottom drawer
                        val titleSp = (24f * opener.scale).coerceIn(18f, 36f).sp
                        val subtitleSp = (11f * opener.scale).coerceIn(9.5f, 16f).sp
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    KimoHaptics.performSnapTick(view, latestHaptics)
                                    onTapOpener(false)
                                }
                                .padding(horizontal = 24.dp, vertical = 6.dp)
                                .testTag("camera_active_opener_preview")
                        ) {
                            Text(
                                text = opener.subtitle.uppercase(Locale.US),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = subtitleSp,
                                    letterSpacing = 2.2.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    shadow = Shadow(
                                        color = Color.Black.copy(alpha = 0.72f),
                                        offset = Offset(0f, 1.5f),
                                        blurRadius = 6f
                                    )
                                ),
                                color = Color(opener.accentHex),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .clickable {
                                        KimoHaptics.performSnapTick(view, latestHaptics)
                                        onTapOpener(true)
                                    }
                                    .testTag("camera_active_opener_subtitle")
                            )
                            Text(
                                text = opener.title,
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontSize = titleSp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = (-0.4).sp,
                                    shadow = Shadow(
                                        color = Color.Black.copy(alpha = 0.78f),
                                        offset = Offset(0f, 2f),
                                        blurRadius = 10f
                                    )
                                ),
                                color = Color(opener.textColorHex),
                                maxLines = 2,
                                textAlign = TextAlign.Center,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("camera_active_opener_title")
                            )
                            Box(
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .width(34.dp)
                                    .height(2.dp)
                                    .background(Color(opener.accentHex).copy(alpha = 0.90f), CircleShape)
                            )
                        }
                    }
                }
            }

            // Zero-recomposition Live Artificial Horizon HUD (reads 200Hz Gyro buffer in Canvas draw phase only!)
            if (state.quality.showLevelIndicator || state.quality.horizontalLockEnabled) {
                val effectiveHorizonRollState = remember(horizonGyroBuffer, gyroUiRollState, horizonLevelDeg) {
                    androidx.compose.runtime.derivedStateOf {
                        if (horizonGyroBuffer.hasSamples()) gyroUiRollState.value else horizonLevelDeg.floatValue
                    }
                }
                ArtificialHorizonHud(
                    rollDegreesState = effectiveHorizonRollState,
                    cardinalRotationProvider = { horizonCardinalDeg.floatValue },
                    isHorizonLocked = state.quality.horizontalLockEnabled,
                    hapticsEnabled = hapticsEnabled,
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            // Default hardware Face Tracking Box overlay (smooth temporal filter + tap-to-meter + coupled EV slider)
            val showSubjectTrackingOverlay = state.faceTrackingEnabled &&
                state.trackedTargets.isNotEmpty() &&
                !state.isDualOrMultiPanelActive
            if (showSubjectTrackingOverlay) {
                CameraFaceTrackingOverlay(
                    targets = state.trackedTargets,
                    containerSize = containerSize,
                    exposureIndex = state.exposureIndex,
                    exposureMin = state.capabilities.exposureRangeMin,
                    exposureMax = state.capabilities.exposureRangeMax,
                    exposureStepEv = state.capabilities.exposureStepEv,
                    hapticsEnabled = hapticsEnabled,
                    onTapTarget = { fx, fy, lockAeAf ->
                        val pv = previewViewRef
                        if (pv != null) {
                            val px = fx * containerSize.width.coerceAtLeast(1)
                            val py = fy * containerSize.height.coerceAtLeast(1)
                            if (lockAeAf) {
                                controller.lockFocusAndExposure(pv, px, py)
                            } else {
                                controller.tapToFocus(pv, px, py)
                            }
                        }
                        if (lockAeAf) {
                            KimoHaptics.performConfirm(view, latestHaptics)
                        } else {
                            KimoHaptics.performSnapTick(view, latestHaptics)
                        }
                        val analyzerFx = if (latestLensFacing == CameraLensFacing.FRONT) 1f - fx else fx
                        controller.liveGlProcessor.updateFocusPoint(fx, 1f - fy)
                        latestStageLightMaskAnalyzer?.focusPointNormX = analyzerFx
                        latestStageLightMaskAnalyzer?.focusPointNormY = fy
                        latestOnFocusTap(fx, fy, lockAeAf)
                    },
                    onSetExposure = onSetExposure,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Spring-animated Tap-to-Focus + Long-Press AE/AF Lock + coupled vertical EV sun drag (-5..+5)
            FocusReticleOverlay(
                focusIndicator = state.focusIndicator,
                containerSize = containerSize,
                exposureIndex = state.exposureIndex,
                exposureMin = state.capabilities.exposureRangeMin,
                exposureMax = state.capabilities.exposureRangeMax,
                exposureStepEv = state.capabilities.exposureStepEv,
                hapticsEnabled = hapticsEnabled,
                showExposureSlider = !showSubjectTrackingOverlay,
                onSetExposure = onSetExposure,
                onUnlockAeAf = {
                    stageLightMaskAnalyzer?.focusPointNormX = 0.5f
                    stageLightMaskAnalyzer?.focusPointNormY = 0.46f
                    onUnlockAeAf()
                }
            )

            // Integrated borderless Green Screen status indicator (+ quick Reset action when pinched/dragged)
            if (state.greenScreen.enabled) {
                val isGsTransformed = abs(greenScreenTransformState.fgScale - 1f) > 0.03f ||
                    abs(greenScreenTransformState.fgOffsetX) > 0.02f ||
                    abs(greenScreenTransformState.fgOffsetY) > 0.02f
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 58.dp, end = 16.dp)
                ) {
                    if (isGsTransformed) {
                        Text(
                            text = "RESET",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                letterSpacing = 0.8.sp,
                                shadow = Shadow(Color.Black.copy(alpha = 0.82f), Offset(0f, 1f), 4f)
                            ),
                            color = KimoPalette.FocusGold,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable {
                                    KimoHaptics.performSnapTick(view, latestHaptics)
                                    greenScreenTransformState.resetTransform()
                                    controller.liveGlProcessor.updateGreenScreenSubjectTransform(1f, 0f, 0f)
                                    onResetGreenScreenTransform()
                                }
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                                .testTag("camera_greenscreen_reset_transform")
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(
                                    if (state.greenScreen.useOfflinePersonSegmentation) Color(0xFF00B140)
                                    else Color(state.greenScreen.effectiveKeySwatchHex())
                                )
                        )
                        Text(
                            text = if (state.greenScreen.useOfflinePersonSegmentation) "CUTOUT" else "CHROMA",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                letterSpacing = 0.7.sp,
                                shadow = Shadow(Color.Black.copy(alpha = 0.82f), Offset(0f, 1f), 4f)
                            ),
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // Smooth lens-switch / ultra-wide crossfade / stream-init veil (prevents jarring black cuts)
            val combinedVeilAlpha = maxOf(transitionVeilAlpha, uwLensVeilAlpha.value)
            if (combinedVeilAlpha > 0.01f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(KimoPalette.CameraTrayBackground.copy(alpha = combinedVeilAlpha))
                )
            }

            // Tactile optical shutter blink on photo capture
            if (shutterBlinkAlpha.value > 0.01f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.White.copy(alpha = shutterBlinkAlpha.value))
                )
            }
        }
    }
}

/**
 * Full-screen front-camera screen flash ring with soft-feathered central circular cutout so the user
 * illuminates their face directly from the display while still seeing what the camera captures.
 */
@Composable
fun FrontCameraScreenFlashOverlay(
    lensFacing: CameraLensFacing,
    flashMode: CameraFlashMode,
    screenFlashActive: Boolean,
    shutterFlashNonce: Int,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isFrontFlashMode = lensFacing == CameraLensFacing.FRONT && flashMode != CameraFlashMode.OFF
    val isContinuousBoost = isFrontFlashMode &&
        (flashMode == CameraFlashMode.ON || flashMode == CameraFlashMode.TORCH)

    DisposableEffect(isContinuousBoost, screenFlashActive, context) {
        val window = (context as? Activity)?.window
        val prevBrightness = window?.attributes?.screenBrightness
        if ((isContinuousBoost || screenFlashActive) && window != null) {
            val attrs = window.attributes
            attrs.screenBrightness = 1.0f
            window.attributes = attrs
        }
        onDispose {
            if ((isContinuousBoost || screenFlashActive) && window != null && prevBrightness != null) {
                val attrs = window.attributes
                attrs.screenBrightness = prevBrightness
                window.attributes = attrs
            }
        }
    }

    val entryProgress by animateFloatAsState(
        targetValue = if (isFrontFlashMode || screenFlashActive) 1f else 0f,
        animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
        label = "front_flash_contract"
    )
    val burstPulse = remember { Animatable(0f) }
    LaunchedEffect(shutterFlashNonce, isFrontFlashMode) {
        if (shutterFlashNonce > 0 && isFrontFlashMode) {
            burstPulse.animateTo(1f, animationSpec = tween(durationMillis = 90, easing = FastOutSlowInEasing))
            delay(150L)
            burstPulse.animateTo(0f, animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing))
        }
    }

    if (entryProgress <= 0.01f && !screenFlashActive && burstPulse.value <= 0.01f) return

    val baseAlpha = when {
        screenFlashActive -> 0.72f
        flashMode == CameraFlashMode.TORCH -> 0.62f
        flashMode == CameraFlashMode.ON -> 0.48f
        flashMode == CameraFlashMode.AUTO -> 0.34f
        else -> 0f
    }
    val effectiveFillAlpha = (baseAlpha * entryProgress + burstPulse.value * 0.32f).coerceIn(0f, 0.90f)
    val cutoutScale = (1.28f - 0.28f * entryProgress) * (1f - burstPulse.value * 0.16f)

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .testTag("camera_front_screen_flash_overlay")
    ) {
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) return@Canvas

        // Semi-transparent warm-white full-screen flash layer
        drawRect(
            color = Color(0xFFFFFBF2).copy(alpha = effectiveFillAlpha)
        )

        // Central circular transparent cutout window with soft feathered inner edge
        val center = Offset(w * 0.5f, h * 0.41f)
        val cutoutRadius = (minOf(w, h) * 0.33f * cutoutScale).coerceAtLeast(36.dp.toPx())
        drawCircle(
            brush = Brush.radialGradient(
                0.0f to Color.Black,
                0.76f to Color.Black,
                1.0f to Color.Transparent,
                center = center,
                radius = cutoutRadius
            ),
            radius = cutoutRadius,
            center = center,
            blendMode = BlendMode.Clear
        )

        // Delicate luminous rim framing the viewfinder peephole
        drawCircle(
            color = Color.White.copy(alpha = (0.44f * entryProgress + burstPulse.value * 0.30f).coerceIn(0f, 0.85f)),
            radius = cutoutRadius * 0.82f,
            center = center,
            style = Stroke(width = 1.dp.toPx())
        )
    }
}

/**
 * Fast off-main-thread chroma key compositor (~216px width) so Green Screen renders visibly live on viewfinder.
 */
private fun composeGreenScreenPreviewFrame(
    cameraFrame: Bitmap,
    config: GreenScreenConfig,
    customBackground: Bitmap?
): Bitmap? {
    val srcW = cameraFrame.width
    val srcH = cameraFrame.height
    if (srcW <= 4 || srcH <= 4) return null

    val targetW = 216
    val targetH = ((srcH.toFloat() / srcW.toFloat()) * targetW).roundToInt().coerceAtLeast(120)
    val scaled = if (srcW != targetW || srcH != targetH) {
        Bitmap.createScaledBitmap(cameraFrame, targetW, targetH, false)
    } else {
        cameraFrame
    }

    val pixelCount = targetW * targetH
    val fgPixels = IntArray(pixelCount)
    scaled.getPixels(fgPixels, 0, targetW, 0, 0, targetW, targetH)
    if (scaled !== cameraFrame) scaled.recycle()

    val bgPixels = IntArray(pixelCount)
    if (customBackground != null && !customBackground.isRecycled) {
        val bgScaled = Bitmap.createScaledBitmap(customBackground, targetW, targetH, false)
        bgScaled.getPixels(bgPixels, 0, targetW, 0, 0, targetW, targetH)
        bgScaled.recycle()
    } else {
        val preset = BuiltInGreenScreenBackdrops.byId(config.backdropPresetId)
        val topHex = config.customBackdropColorHex ?: preset.topHex
        val botHex = config.customBackdropColorHex ?: preset.bottomHex
        val topR = ((topHex shr 16) and 0xFF).toInt()
        val topG = ((topHex shr 8) and 0xFF).toInt()
        val topB = (topHex and 0xFF).toInt()
        val botR = ((botHex shr 16) and 0xFF).toInt()
        val botG = ((botHex shr 8) and 0xFF).toInt()
        val botB = (botHex and 0xFF).toInt()
        for (y in 0 until targetH) {
            val t = y.toFloat() / (targetH - 1).coerceAtLeast(1)
            val r = (topR + (botR - topR) * t).toInt()
            val g = (topG + (botG - topG) * t).toInt()
            val b = (topB + (botB - topB) * t).toInt()
            val rowColor = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            val rowOffset = y * targetW
            for (x in 0 until targetW) {
                bgPixels[rowOffset + x] = rowColor
            }
        }
    }

    val (keyR, keyG, keyB) = config.effectiveKeyRgb()
    val thresh = config.threshold.coerceIn(0.05f, 0.85f)
    val softness = config.edgeSoftness.coerceIn(0.02f, 0.45f)
    val spill = config.spillSuppression.coerceIn(0f, 1f)

    for (i in 0 until pixelCount) {
        val fg = fgPixels[i]
        val r = ((fg shr 16) and 0xFF) / 255f
        val g = ((fg shr 8) and 0xFF) / 255f
        val b = (fg and 0xFF) / 255f

        val dr = r - keyR
        val dg = g - keyG
        val db = b - keyB
        val dist = sqrt(dr * dr + dg * dg + db * db)

        val alpha = when {
            dist < thresh -> 0f
            dist < thresh + softness -> ((dist - thresh) / softness).coerceIn(0f, 1f)
            else -> 1f
        }

        if (alpha <= 0.02f) {
            fgPixels[i] = bgPixels[i]
        } else {
            var outR = r
            var outG = g
            var outB = b
            if (spill > 0.01f && alpha < 0.99f) {
                val maxRb = maxOf(r, b)
                if (keyG > keyB && outG > maxRb) {
                    outG -= (outG - maxRb) * spill * (1f - alpha * 0.5f)
                } else if (keyB > keyG && outB > maxOf(r, g)) {
                    outB -= (outB - maxOf(r, g)) * spill * (1f - alpha * 0.5f)
                }
            }
            val bg = bgPixels[i]
            val bgR = ((bg shr 16) and 0xFF) / 255f
            val bgG = ((bg shr 8) and 0xFF) / 255f
            val bgB = (bg and 0xFF) / 255f

            val invA = 1f - alpha
            val fr = ((outR * alpha + bgR * invA) * 255f).toInt().coerceIn(0, 255)
            val fgC = ((outG * alpha + bgG * invA) * 255f).toInt().coerceIn(0, 255)
            val fb = ((outB * alpha + bgB * invA) * 255f).toInt().coerceIn(0, 255)
            fgPixels[i] = (0xFF shl 24) or (fr shl 16) or (fgC shl 8) or fb
        }
    }

    return Bitmap.createBitmap(fgPixels, targetW, targetH, Bitmap.Config.ARGB_8888)
}

/**
 * High-speed optical overlay using a pre-baked deterministic grain table.
 */
@Composable
private fun CameraOpticalOverlay(
    vignetteStrength: Float,
    grainIntensity: Float,
    showCreatorFrame: Boolean
) {
    val grainSamples = remember {
        FloatArray(220 * 3).also { arr ->
            var seed = 4242
            for (i in 0 until 220) {
                seed = (seed * 1103515245 + 12345) and 0x7fffffff
                arr[i * 3] = (seed % 1000) / 1000f
                seed = (seed * 1103515245 + 12345) and 0x7fffffff
                arr[i * 3 + 1] = (seed % 1000) / 1000f
                seed = (seed * 1103515245 + 12345) and 0x7fffffff
                arr[i * 3 + 2] = if ((seed and 1) == 0) 1f else 0f
            }
        }
    }

    Canvas(modifier = Modifier.fillMaxSize()) {
        if (vignetteStrength > 0.04f) {
            val radialRadius = (size.maxDimension * 0.72f).coerceAtLeast(1f)
            drawRect(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0.0f to Color.Transparent,
                        0.55f to Color.Transparent,
                        1.0f to Color.Black.copy(alpha = (vignetteStrength * 0.44f).coerceIn(0f, 0.48f))
                    ),
                    center = center,
                    radius = radialRadius
                )
            )
        }
        if (grainIntensity > 0.02f) {
            val alpha = (grainIntensity * 0.14f).coerceIn(0.03f, 0.18f)
            val light = Color.White.copy(alpha = alpha)
            val dark = Color.Black.copy(alpha = alpha)
            var i = 0
            while (i < grainSamples.size) {
                val x = grainSamples[i] * size.width
                val y = grainSamples[i + 1] * size.height
                drawCircle(
                    color = if (grainSamples[i + 2] > 0.5f) light else dark,
                    radius = 1.25f,
                    center = Offset(x, y)
                )
                i += 3
            }
        }
        if (showCreatorFrame) {
            val inset = 18.dp.toPx()
            drawRect(
                color = Color.White.copy(alpha = 0.28f),
                topLeft = Offset(inset, inset),
                size = androidx.compose.ui.geometry.Size(size.width - inset * 2f, size.height - inset * 2f),
                style = Stroke(width = 1.2.dp.toPx())
            )
        }
    }
}

/**
 * Live GPU backdrop layer rendered directly behind the AGSL chroma-keyed PreviewView:
 * supports built-in studio gradients, custom full-resolution Photos, and looping Media3 ExoPlayer Videos.
 */
@OptIn(UnstableApi::class)
@Composable
private fun GreenScreenBackdropLayer(
    config: GreenScreenConfig,
    customPhotoBitmap: Bitmap?,
    modifier: Modifier = Modifier
) {
    val scale = config.backgroundScale.coerceIn(0.5f, 2.5f)
    val offsetX = config.backgroundOffsetX
    val offsetY = config.backgroundOffsetY
    val videoPath = config.backgroundLocalPath?.takeIf { config.backgroundIsVideo && File(it).exists() }

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = offsetX * size.width
                translationY = offsetY * size.height
            }
            .testTag("camera_greenscreen_backdrop_layer")
    ) {
        when {
            videoPath != null -> {
                val context = LocalContext.current
                val player = remember(videoPath) {
                    ExoPlayer.Builder(context).build().apply {
                        setMediaItem(MediaItem.fromUri(Uri.fromFile(File(videoPath))))
                        repeatMode = Player.REPEAT_MODE_ALL
                        volume = 0f
                        playWhenReady = true
                        prepare()
                    }
                }
                DisposableEffect(player) {
                    onDispose {
                        runCatching { player.release() }
                    }
                }
                PlayerSurface(
                    player = player,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("camera_greenscreen_video_backdrop")
                )
            }
            customPhotoBitmap != null && !customPhotoBitmap.isRecycled -> {
                val imgBitmap = remember(customPhotoBitmap) { customPhotoBitmap.asImageBitmap() }
                Image(
                    bitmap = imgBitmap,
                    contentDescription = "Green screen photo backdrop",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            config.customBackdropColorHex != null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(config.customBackdropColorHex))
                )
            }
            else -> {
                val preset = BuiltInGreenScreenBackdrops.byId(config.backdropPresetId)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(preset.topHex), Color(preset.bottomHex))
                            )
                        )
                )
            }
        }
    }
}

/**
 * Pro DSLR / iPhone-style Multi-Orientation Horizon Level indicator:
 * - Syncs accurately across Portrait (0°), Landscape Left (+90°), Landscape Right (-90°), and Upside-Down (180°).
 * - Draws fixed cardinal outer horizon reference ticks (`—   —`) and a live tilting inner spirit bar that snaps
 *   flush and illuminates gold when level (`|cardinalTilt| <= 1.5°`).
 * - Reads all sensor floats strictly inside Canvas draw phase (0 Compose recompositions at 120Hz).
 */
@Composable
private fun HorizonLevelOverlay(
    rollDegreesProvider: () -> Float,
    cardinalRotationProvider: () -> Float,
    isLevelProvider: () -> Boolean,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.testTag("camera_horizon_level_overlay")) {
        val tiltDegrees = rollDegreesProvider().coerceIn(-45f, 45f)
        val cardinalDegrees = cardinalRotationProvider()
        val isLevel = isLevelProvider()
        val activeColor = if (isLevel) KimoPalette.FocusGold else Color.White.copy(alpha = 0.90f)
        val refColor = if (isLevel) KimoPalette.FocusGold.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.42f)
        val shadowColor = Color.Black.copy(alpha = 0.45f)
        val cx = size.width / 2f
        val cy = size.height / 2f
        val barHalf = size.minDimension * 0.24f
        val tickInner = barHalf + 6.dp.toPx()
        val tickOuter = barHalf + 18.dp.toPx()
        val strokePx = if (isLevel) 2.2.dp.toPx() else 1.75.dp.toPx()
        val shadowStrokePx = strokePx + 1.8.dp.toPx()

        rotate(degrees = cardinalDegrees, pivot = Offset(cx, cy)) {
            // Fixed cardinal outer horizon reference ticks (left & right)
            drawLine(
                color = shadowColor,
                start = Offset(cx - tickOuter, cy),
                end = Offset(cx - tickInner, cy),
                strokeWidth = shadowStrokePx,
                cap = StrokeCap.Round
            )
            drawLine(
                color = shadowColor,
                start = Offset(cx + tickInner, cy),
                end = Offset(cx + tickOuter, cy),
                strokeWidth = shadowStrokePx,
                cap = StrokeCap.Round
            )
            drawLine(
                color = refColor,
                start = Offset(cx - tickOuter, cy),
                end = Offset(cx - tickInner, cy),
                strokeWidth = 1.5.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawLine(
                color = refColor,
                start = Offset(cx + tickInner, cy),
                end = Offset(cx + tickOuter, cy),
                strokeWidth = 1.5.dp.toPx(),
                cap = StrokeCap.Round
            )

            // Live inner horizon bar rotating opposite to device tilt so it stays parallel to real-world horizon
            val visualTilt = if (isLevel) 0f else -tiltDegrees
            rotate(degrees = visualTilt, pivot = Offset(cx, cy)) {
                drawLine(
                    color = shadowColor,
                    start = Offset(cx - barHalf, cy),
                    end = Offset(cx + barHalf, cy),
                    strokeWidth = shadowStrokePx,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = activeColor,
                    start = Offset(cx - barHalf, cy),
                    end = Offset(cx + barHalf, cy),
                    strokeWidth = strokePx,
                    cap = StrokeCap.Round
                )
            }

            // Crisp center pivot dot
            drawCircle(
                color = shadowColor,
                radius = 3.2.dp.toPx(),
                center = Offset(cx, cy)
            )
            drawCircle(
                color = activeColor,
                radius = 2.2.dp.toPx(),
                center = Offset(cx, cy)
            )
        }
    }
}

/**
 * iPhone-inspired Tap-to-Focus + Long-Press AE/AF Lock reticle with coupled vertical EV sun slider (-5..+5).
 */
@Composable
private fun FocusReticleOverlay(
    focusIndicator: FocusTapIndicator?,
    containerSize: IntSize,
    exposureIndex: Int,
    exposureMin: Int,
    exposureMax: Int,
    exposureStepEv: Float,
    hapticsEnabled: Boolean,
    showExposureSlider: Boolean = true,
    onSetExposure: (Int) -> Unit,
    onUnlockAeAf: () -> Unit
) {
    val view = LocalView.current
    var visible by remember { mutableStateOf(false) }
    var isDraggingEv by remember { mutableStateOf(false) }
    val scale = remember { Animatable(1.36f) }

    val initialNormalizedEv = remember(exposureIndex, exposureMin, exposureMax) {
        when {
            exposureMax <= exposureMin -> 0f
            exposureIndex >= 0 -> ((exposureIndex.toFloat() / exposureMax.coerceAtLeast(1)) * 5f).coerceIn(0f, 5f)
            else -> ((exposureIndex.toFloat() / (-exposureMin).coerceAtLeast(1)) * 5f).coerceIn(-5f, 0f)
        }
    }
    var normalizedEv by remember(focusIndicator?.timestampMs) {
        mutableFloatStateOf(initialNormalizedEv)
    }
    LaunchedEffect(exposureIndex) {
        if (!isDraggingEv) {
            normalizedEv = initialNormalizedEv
        }
    }

    // Reticle pop animation triggers ONLY on new focus tap / lock state (never resets when starting EV drag!)
    LaunchedEffect(focusIndicator?.timestampMs, focusIndicator?.isAeAfLocked) {
        if (focusIndicator != null) {
            visible = true
            scale.snapTo(if (focusIndicator.isAeAfLocked) 1.44f else 1.32f)
            scale.animateTo(
                targetValue = 1.0f,
                animationSpec = spring(dampingRatio = 0.68f, stiffness = 520f)
            )
        }
    }

    // Separate auto-hide timer paused smoothly whenever finger is dragging EV or AE/AF is locked
    LaunchedEffect(focusIndicator?.timestampMs, focusIndicator?.isAeAfLocked, isDraggingEv) {
        if (focusIndicator != null && !isDraggingEv && !focusIndicator.isAeAfLocked) {
            delay(3000L)
            visible = false
        }
    }

    AnimatedVisibility(
        visible = visible && focusIndicator != null,
        enter = fadeIn(tween(120)),
        exit = fadeOut(tween(220)),
        modifier = Modifier.fillMaxSize()
    ) {
        val focus = focusIndicator ?: return@AnimatedVisibility
        val density = androidx.compose.ui.platform.LocalDensity.current
        val boxSizePx = with(density) { 68.dp.roundToPx() }
        val evAreaWidthPx = with(density) { 54.dp.roundToPx() }
        val lineHeightPx = with(density) { 132.dp.toPx() }
        val pxX = (focus.xFraction * containerSize.width).roundToInt()
            .coerceIn(boxSizePx / 2 + 12, (containerSize.width - boxSizePx / 2 - 12).coerceAtLeast(boxSizePx))
        val pxY = (focus.yFraction * containerSize.height).roundToInt()
            .coerceIn(boxSizePx / 2 + 24, (containerSize.height - boxSizePx / 2 - 24).coerceAtLeast(boxSizePx))

        val placeLeftOfBox = pxX + boxSizePx / 2 + evAreaWidthPx + 14 > containerSize.width
        val evOffsetX = if (placeLeftOfBox) pxX - boxSizePx / 2 - evAreaWidthPx - 4 else pxX + boxSizePx / 2 + 4
        val evOffsetY = (pxY - lineHeightPx / 2f).roundToInt()
            .coerceIn(20, (containerSize.height - lineHeightPx.roundToInt() - 20).coerceAtLeast(24))

        val latestOnSetExposure by rememberUpdatedState(onSetExposure)
        val latestHaptics by rememberUpdatedState(hapticsEnabled)
        val sunScale by animateFloatAsState(
            targetValue = if (isDraggingEv) 1.28f else 1.0f,
            animationSpec = spring(dampingRatio = 0.65f, stiffness = 560f),
            label = "ev_sun_scale"
        )
        val smoothNormalizedEv by animateFloatAsState(
            targetValue = normalizedEv,
            animationSpec = if (isDraggingEv) {
                spring(dampingRatio = 1f, stiffness = 3200f)
            } else {
                spring(dampingRatio = 0.84f, stiffness = 520f)
            },
            label = "ev_handle_pos"
        )

        Box(modifier = Modifier.fillMaxSize()) {
            // Persistent AE/AF Lock badge at top-center (tap to unlock)
            if (focus.isAeAfLocked) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = KimoPalette.FocusGold,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 62.dp)
                        .clickable { onUnlockAeAf() }
                        .testTag("camera_ae_af_lock_badge")
                ) {
                    Text(
                        text = "AE/AF LOCK",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = KimoPalette.CameraTrayBackground,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            // Animated 4-corner Optical L-Bracket Focus Reticle (double-pulse on AE/AF lock)
            val lockPulse = remember { Animatable(0f) }
            LaunchedEffect(focus.timestampMs, focus.isAeAfLocked) {
                if (focus.isAeAfLocked) {
                    lockPulse.snapTo(1f)
                    lockPulse.animateTo(0f, animationSpec = tween(durationMillis = 220))
                    lockPulse.snapTo(0.85f)
                    lockPulse.animateTo(0f, animationSpec = tween(durationMillis = 260))
                } else {
                    lockPulse.snapTo(0.75f)
                    lockPulse.animateTo(0f, animationSpec = tween(durationMillis = 260))
                }
            }
            val reticleColor = if (focus.isAeAfLocked) KimoPalette.FocusGold else KimoPalette.FocusAmber
            Canvas(
                modifier = Modifier
                    .offset { IntOffset(pxX - boxSizePx / 2, pxY - boxSizePx / 2) }
                    .size(68.dp)
                    .graphicsLayer {
                        val pulseScale = 1f + lockPulse.value * 0.08f
                        scaleX = scale.value * pulseScale
                        scaleY = scale.value * pulseScale
                    }
                    .testTag("camera_focus_reticle")
            ) {
                val w = size.width
                val h = size.height
                val leg = w * 0.28f
                val stroke = (if (focus.isAeAfLocked) 2.4.dp else 1.8.dp).toPx()
                val inset = stroke / 2f
                val bracketColor = if (lockPulse.value > 0.12f) {
                    androidx.compose.ui.graphics.lerp(reticleColor, Color.White, lockPulse.value * 0.65f)
                } else {
                    reticleColor
                }

                // Subtle perimeter guide at low alpha so bounding area reads cleanly
                drawRect(
                    color = reticleColor.copy(alpha = if (focus.isAeAfLocked) 0.22f else 0.12f),
                    topLeft = Offset(inset, inset),
                    size = androidx.compose.ui.geometry.Size(w - stroke, h - stroke),
                    style = Stroke(width = 0.8.dp.toPx())
                )

                // Top-Left corner bracket
                drawLine(bracketColor, Offset(inset, inset + leg), Offset(inset, inset), strokeWidth = stroke, cap = StrokeCap.Round)
                drawLine(bracketColor, Offset(inset, inset), Offset(inset + leg, inset), strokeWidth = stroke, cap = StrokeCap.Round)
                // Top-Right corner bracket
                drawLine(bracketColor, Offset(w - inset - leg, inset), Offset(w - inset, inset), strokeWidth = stroke, cap = StrokeCap.Round)
                drawLine(bracketColor, Offset(w - inset, inset), Offset(w - inset, inset + leg), strokeWidth = stroke, cap = StrokeCap.Round)
                // Bottom-Left corner bracket
                drawLine(bracketColor, Offset(inset, h - inset - leg), Offset(inset, h - inset), strokeWidth = stroke, cap = StrokeCap.Round)
                drawLine(bracketColor, Offset(inset, h - inset), Offset(inset + leg, h - inset), strokeWidth = stroke, cap = StrokeCap.Round)
                // Bottom-Right corner bracket
                drawLine(bracketColor, Offset(w - inset - leg, h - inset), Offset(w - inset, h - inset), strokeWidth = stroke, cap = StrokeCap.Round)
                drawLine(bracketColor, Offset(w - inset, h - inset - leg), Offset(w - inset, h - inset), strokeWidth = stroke, cap = StrokeCap.Round)

                // Crisp optical center cross-tick
                val cx = w / 2f
                val cy = h / 2f
                val tick = 4.dp.toPx()
                drawLine(bracketColor.copy(alpha = 0.72f), Offset(cx - tick, cy), Offset(cx + tick, cy), strokeWidth = 1.2.dp.toPx(), cap = StrokeCap.Round)
                drawLine(bracketColor.copy(alpha = 0.72f), Offset(cx, cy - tick), Offset(cx, cy + tick), strokeWidth = 1.2.dp.toPx(), cap = StrokeCap.Round)
            }

            // Coupled iPhone-style vertical EV sun slider (-5..+5) with responsive 54dp touch lane & consume()
            if (showExposureSlider && exposureMin < exposureMax) {
                var lastEvIndex by remember(focus.timestampMs) { mutableStateOf(exposureIndex) }
                Box(
                    modifier = Modifier
                        .offset { IntOffset(evOffsetX, evOffsetY) }
                        .width(54.dp)
                        .height(132.dp)
                        .pointerInput(exposureMin, exposureMax) {
                            detectVerticalDragGestures(
                                onDragStart = {
                                    isDraggingEv = true
                                    KimoHaptics.performSnapTick(view, latestHaptics)
                                },
                                onDragEnd = { isDraggingEv = false },
                                onDragCancel = { isDraggingEv = false },
                                onVerticalDrag = { change, dragAmount ->
                                    change.consume()
                                    val deltaEv = -(dragAmount / (lineHeightPx * 0.82f)) * 10f
                                    val nextEv = (normalizedEv + deltaEv).coerceIn(-5f, 5f)
                                    normalizedEv = nextEv
                                    val mappedIndex = if (nextEv >= 0f) {
                                        ((nextEv / 5f) * exposureMax).roundToInt()
                                    } else {
                                        ((nextEv / 5f) * (-exposureMin)).roundToInt()
                                    }.coerceIn(exposureMin, exposureMax)
                                    if (mappedIndex != lastEvIndex) {
                                        lastEvIndex = mappedIndex
                                        KimoHaptics.performSnapTick(view, latestHaptics)
                                    }
                                    latestOnSetExposure(mappedIndex)
                                }
                            )
                        }
                        .testTag("camera_exposure_slider")
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val cx = size.width / 2f
                        val topY = 12.dp.toPx()
                        val botY = size.height - 12.dp.toPx()
                        val trackH = botY - topY
                        val fracFromBottom = ((smoothNormalizedEv + 5f) / 10f).coerceIn(0f, 1f)
                        val handleY = botY - fracFromBottom * trackH
                        val sunGap = 12.dp.toPx() * sunScale

                        // Upper and lower vertical EV guide lines broken neatly around the sun glyph
                        if (handleY - sunGap > topY) {
                            drawLine(
                                color = KimoPalette.FocusAmber.copy(alpha = if (isDraggingEv) 0.92f else 0.72f),
                                start = Offset(cx, topY),
                                end = Offset(cx, handleY - sunGap),
                                strokeWidth = if (isDraggingEv) 2.dp.toPx() else 1.5.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }
                        if (handleY + sunGap < botY) {
                            drawLine(
                                color = KimoPalette.FocusAmber.copy(alpha = if (isDraggingEv) 0.92f else 0.72f),
                                start = Offset(cx, handleY + sunGap),
                                end = Offset(cx, botY),
                                strokeWidth = if (isDraggingEv) 2.dp.toPx() else 1.5.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }

                        // Soft glow halo while actively dragging EV
                        if (isDraggingEv) {
                            drawCircle(
                                color = KimoPalette.FocusGold.copy(alpha = 0.24f),
                                radius = 15.dp.toPx() * sunScale,
                                center = Offset(cx, handleY)
                            )
                        }

                        // Animated iPhone-style sun glyph at current EV handle position
                        val coreR = 4.2.dp.toPx() * sunScale
                        drawCircle(
                            color = KimoPalette.FocusGold,
                            radius = coreR,
                            center = Offset(cx, handleY)
                        )
                        val rayInner = 6.2.dp.toPx() * sunScale
                        val rayOuter = 8.8.dp.toPx() * sunScale
                        for (i in 0 until 8) {
                            val angle = i * (PI / 4.0)
                            drawLine(
                                color = KimoPalette.FocusGold,
                                start = Offset(cx + (cos(angle) * rayInner).toFloat(), handleY + (sin(angle) * rayInner).toFloat()),
                                end = Offset(cx + (cos(angle) * rayOuter).toFloat(), handleY + (sin(angle) * rayOuter).toFloat()),
                                strokeWidth = 1.6.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }
                    }

                    // Crisp floating EV readout
                    if (isDraggingEv || abs(smoothNormalizedEv) >= 0.05f) {
                        val evValue = exposureIndex * exposureStepEv
                        Text(
                            text = String.format(Locale.US, "%+.1f", evValue),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                shadow = Shadow(Color.Black.copy(alpha = 0.85f), Offset(0f, 1f), 4f)
                            ),
                            color = KimoPalette.FocusGold,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .offset(y = (-16).dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CameraPermissionPrompt(
    permanentlyDenied: Boolean,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
            modifier = Modifier.size(64.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = CameraIcons.Camera,
                    contentDescription = "Camera permission required",
                    tint = Color.White,
                    modifier = Modifier.size(AppIconSize.Xl)
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Enable Camera Access",
            style = MaterialTheme.typography.titleLarge,
            color = Color.White,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = if (permanentlyDenied) {
                "Camera access was permanently denied. Open App Settings to enable the camera and start recording offline."
            } else {
                "Kimo uses your device camera locally for recording, teleprompter takes, and green-screen capture. Recordings stay private on your device."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.78f),
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(20.dp))
        if (permanentlyDenied) {
            StudioPrimaryPillButton(
                text = "Open App Settings",
                onClick = onOpenSettings,
                testTag = "camera_open_settings_button"
            )
        } else {
            StudioPrimaryPillButton(
                text = "Allow Camera",
                onClick = onRequestPermission,
                testTag = "camera_grant_permission_button"
            )
        }
    }
}

@Composable
private fun CameraUnavailablePlaceholder(title: String, body: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = CameraIcons.CameraSlash,
            contentDescription = title,
            tint = Color.White.copy(alpha = 0.7f),
            modifier = Modifier.size(44.dp)
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.72f),
            textAlign = TextAlign.Center
        )
    }
}

/**
 * Smooth, interactive corner-bracket tracking boxes rendered over detected faces/subjects in the Camera viewfinder.
 * Supports tap-to-focus/meter, long-press AE/AF lock, and a coupled vertical EV exposure slider beside the active box.
 */
@Composable
fun CameraFaceTrackingOverlay(
    targets: List<CameraTrackedTargetBox>,
    modifier: Modifier = Modifier,
    containerSize: IntSize = IntSize(1, 1),
    exposureIndex: Int = 0,
    exposureMin: Int = 0,
    exposureMax: Int = 0,
    exposureStepEv: Float = 0.33f,
    hapticsEnabled: Boolean = true,
    onTapTarget: (normX: Float, normY: Float, lockAeAf: Boolean) -> Unit = { _, _, _ -> },
    onSetExposure: (Int) -> Unit = {}
) {
    if (targets.isEmpty()) return
    val density = LocalDensity.current
    val view = LocalView.current
    val latestOnTapTarget by rememberUpdatedState(onTapTarget)
    val latestOnSetExposure by rememberUpdatedState(onSetExposure)
    val latestHaptics by rememberUpdatedState(hapticsEnabled)

    var activeTargetId by remember { mutableStateOf<String?>(null) }
    val visibleTargets = targets.take(3)
    val activeIdx = visibleTargets.indexOfFirst { it.id == activeTargetId }.takeIf { it >= 0 } ?: 0

    var isDraggingSubjectEv by remember { mutableStateOf(false) }
    val initialNormalizedEv = remember(exposureIndex, exposureMin, exposureMax) {
        when {
            exposureMax <= exposureMin -> 0f
            exposureIndex >= 0 -> ((exposureIndex.toFloat() / exposureMax.coerceAtLeast(1)) * 5f).coerceIn(0f, 5f)
            else -> ((exposureIndex.toFloat() / (-exposureMin).coerceAtLeast(1)) * 5f).coerceIn(-5f, 0f)
        }
    }
    var normalizedEv by remember(activeIdx) { mutableFloatStateOf(initialNormalizedEv) }
    LaunchedEffect(exposureIndex) {
        if (!isDraggingSubjectEv) {
            normalizedEv = initialNormalizedEv
        }
    }
    val smoothNormalizedEv by animateFloatAsState(
        targetValue = normalizedEv,
        animationSpec = if (isDraggingSubjectEv) {
            spring(dampingRatio = 1f, stiffness = 3200f)
        } else {
            spring(dampingRatio = 0.86f, stiffness = 480f)
        },
        label = "subject_ev_pos"
    )
    val sunScale by animateFloatAsState(
        targetValue = if (isDraggingSubjectEv) 1.28f else 1.0f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 560f),
        label = "subject_ev_sun_scale"
    )

    androidx.compose.foundation.layout.BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .testTag("camera_face_tracking_overlay")
    ) {
        val layoutW = with(density) { maxWidth.toPx() }.coerceAtLeast(containerSize.width.toFloat())
        val layoutH = with(density) { maxHeight.toPx() }.coerceAtLeast(containerSize.height.toFloat())

        visibleTargets.forEachIndexed { idx, target ->
            val smoothSpec = spring<Float>(dampingRatio = 0.94f, stiffness = 240f)
            val animLeft by animateFloatAsState(
                targetValue = target.left.coerceIn(0.01f, 0.94f),
                animationSpec = smoothSpec,
                label = "face_box_l_$idx"
            )
            val animTop by animateFloatAsState(
                targetValue = target.top.coerceIn(0.01f, 0.94f),
                animationSpec = smoothSpec,
                label = "face_box_t_$idx"
            )
            val animRight by animateFloatAsState(
                targetValue = target.right.coerceIn(0.06f, 0.99f),
                animationSpec = smoothSpec,
                label = "face_box_r_$idx"
            )
            val animBottom by animateFloatAsState(
                targetValue = target.bottom.coerceIn(0.06f, 0.99f),
                animationSpec = smoothSpec,
                label = "face_box_b_$idx"
            )
            val isPrimary = idx == activeIdx
            val boxColor = if (isPrimary) KimoPalette.FocusGold else Color.White.copy(alpha = 0.85f)

            val leftPx = (animLeft * layoutW).coerceIn(4f, (layoutW - 24f).coerceAtLeast(4f))
            val topPx = (animTop * layoutH).coerceIn(4f, (layoutH - 24f).coerceAtLeast(4f))
            val rightPx = (animRight * layoutW).coerceIn(leftPx + 24f, (layoutW - 4f).coerceAtLeast(leftPx + 24f))
            val bottomPx = (animBottom * layoutH).coerceIn(topPx + 24f, (layoutH - 4f).coerceAtLeast(topPx + 24f))
            val bwPx = rightPx - leftPx
            val bhPx = bottomPx - topPx
            val minHitPx = with(density) { 48.dp.toPx() }
            val hitW = maxOf(bwPx, minHitPx)
            val hitH = maxOf(bhPx, minHitPx)
            val hitX = ((leftPx + rightPx) * 0.5f - hitW * 0.5f).roundToInt()
                .coerceIn(0, (layoutW - hitW).roundToInt().coerceAtLeast(0))
            val hitY = ((topPx + bottomPx) * 0.5f - hitH * 0.5f).roundToInt()
                .coerceIn(0, (layoutH - hitH).roundToInt().coerceAtLeast(0))

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("camera_face_tracking_box_$idx")
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cornerLen = (minOf(bwPx, bhPx) * 0.24f).coerceIn(10.dp.toPx(), 26.dp.toPx())
                    val strokePx = if (isPrimary) 2.2.dp.toPx() else 1.5.dp.toPx()

                    drawRect(
                        color = boxColor.copy(alpha = if (isPrimary) 0.16f else 0.10f),
                        topLeft = Offset(leftPx, topPx),
                        size = androidx.compose.ui.geometry.Size(bwPx, bhPx),
                        style = Stroke(width = 1.dp.toPx())
                    )

                    drawLine(boxColor, Offset(leftPx, topPx), Offset(leftPx + cornerLen, topPx), strokePx, StrokeCap.Round)
                    drawLine(boxColor, Offset(leftPx, topPx), Offset(leftPx, topPx + cornerLen), strokePx, StrokeCap.Round)
                    drawLine(boxColor, Offset(rightPx - cornerLen, topPx), Offset(rightPx, topPx), strokePx, StrokeCap.Round)
                    drawLine(boxColor, Offset(rightPx, topPx), Offset(rightPx, topPx + cornerLen), strokePx, StrokeCap.Round)
                    drawLine(boxColor, Offset(leftPx, bottomPx - cornerLen), Offset(leftPx, bottomPx), strokePx, StrokeCap.Round)
                    drawLine(boxColor, Offset(leftPx, bottomPx), Offset(leftPx + cornerLen, bottomPx), strokePx, StrokeCap.Round)
                    drawLine(boxColor, Offset(rightPx, bottomPx - cornerLen), Offset(rightPx, bottomPx), strokePx, StrokeCap.Round)
                    drawLine(boxColor, Offset(rightPx - cornerLen, bottomPx), Offset(rightPx, bottomPx), strokePx, StrokeCap.Round)
                }

                // Direct Tap-to-Meter & Long-Press AE/AF Lock on each tracked box
                Box(
                    modifier = Modifier
                        .offset { IntOffset(hitX, hitY) }
                        .width(with(density) { hitW.toDp() })
                        .height(with(density) { hitH.toDp() })
                        .pointerInput(target.id) {
                            detectTapGestures(
                                onTap = {
                                    activeTargetId = target.id
                                    val cx = ((animLeft + animRight) * 0.5f).coerceIn(0.05f, 0.95f)
                                    val cy = ((animTop + animBottom) * 0.5f).coerceIn(0.05f, 0.95f)
                                    latestOnTapTarget(cx, cy, false)
                                },
                                onLongPress = {
                                    activeTargetId = target.id
                                    val cx = ((animLeft + animRight) * 0.5f).coerceIn(0.05f, 0.95f)
                                    val cy = ((animTop + animBottom) * 0.5f).coerceIn(0.05f, 0.95f)
                                    latestOnTapTarget(cx, cy, true)
                                }
                            )
                        }
                        .testTag("camera_face_tracking_hit_$idx")
                )

                if (isPrimary) {
                    val tagX = leftPx.roundToInt().coerceIn(8, (layoutW - 80f).toInt().coerceAtLeast(8))
                    val tagY = (topPx - with(density) { 22.dp.toPx() }).roundToInt().coerceAtLeast(12)
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color.Black.copy(alpha = 0.42f),
                        border = BorderStroke(0.75.dp, boxColor.copy(alpha = 0.78f)),
                        modifier = Modifier
                            .offset { IntOffset(tagX, tagY) }
                            .testTag("camera_face_tracking_label")
                    ) {
                        Text(
                            text = target.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.7.sp
                            ),
                            color = boxColor,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }

                    if (exposureMin < exposureMax) {
                        val sliderAreaWPx = with(density) { 48.dp.toPx() }
                        val sliderAreaHPx = with(density) { 116.dp.toPx() }
                        val placeLeft = rightPx + sliderAreaWPx + 8f > layoutW
                        val evX = if (placeLeft) {
                            (leftPx - sliderAreaWPx - 2f).roundToInt().coerceAtLeast(4)
                        } else {
                            (rightPx + 2f).roundToInt().coerceAtMost((layoutW - sliderAreaWPx - 4f).roundToInt().coerceAtLeast(4))
                        }
                        val centerY = (topPx + bottomPx) * 0.5f
                        val evY = (centerY - sliderAreaHPx * 0.5f).roundToInt()
                            .coerceIn(24, (layoutH - sliderAreaHPx - 24f).roundToInt().coerceAtLeast(24))
                        var lastEvIndex by remember(target.id) { mutableStateOf(exposureIndex) }

                        Box(
                            modifier = Modifier
                                .offset { IntOffset(evX, evY) }
                                .width(48.dp)
                                .height(116.dp)
                                .pointerInput(exposureMin, exposureMax) {
                                    detectVerticalDragGestures(
                                        onDragStart = {
                                            isDraggingSubjectEv = true
                                            KimoHaptics.performSnapTick(view, latestHaptics)
                                        },
                                        onDragEnd = { isDraggingSubjectEv = false },
                                        onDragCancel = { isDraggingSubjectEv = false },
                                        onVerticalDrag = { change, dragAmount ->
                                            change.consume()
                                            val deltaEv = -(dragAmount / (sliderAreaHPx * 0.82f)) * 10f
                                            val nextEv = (normalizedEv + deltaEv).coerceIn(-5f, 5f)
                                            normalizedEv = nextEv
                                            val mappedIndex = if (nextEv >= 0f) {
                                                ((nextEv / 5f) * exposureMax).roundToInt()
                                            } else {
                                                ((nextEv / 5f) * (-exposureMin)).roundToInt()
                                            }.coerceIn(exposureMin, exposureMax)
                                            if (mappedIndex != lastEvIndex) {
                                                lastEvIndex = mappedIndex
                                                KimoHaptics.performSnapTick(view, latestHaptics)
                                            }
                                            latestOnSetExposure(mappedIndex)
                                        }
                                    )
                                }
                                .testTag("camera_subject_exposure_slider")
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val cx = size.width / 2f
                                val topY = 10.dp.toPx()
                                val botY = size.height - 10.dp.toPx()
                                val trackH = botY - topY
                                val fracFromBottom = ((smoothNormalizedEv + 5f) / 10f).coerceIn(0f, 1f)
                                val handleY = botY - fracFromBottom * trackH
                                val sunGap = 11.dp.toPx() * sunScale

                                if (handleY - sunGap > topY) {
                                    drawLine(
                                        color = KimoPalette.FocusAmber.copy(alpha = if (isDraggingSubjectEv) 0.92f else 0.72f),
                                        start = Offset(cx, topY),
                                        end = Offset(cx, handleY - sunGap),
                                        strokeWidth = if (isDraggingSubjectEv) 2.dp.toPx() else 1.5.dp.toPx(),
                                        cap = StrokeCap.Round
                                    )
                                }
                                if (handleY + sunGap < botY) {
                                    drawLine(
                                        color = KimoPalette.FocusAmber.copy(alpha = if (isDraggingSubjectEv) 0.92f else 0.72f),
                                        start = Offset(cx, handleY + sunGap),
                                        end = Offset(cx, botY),
                                        strokeWidth = if (isDraggingSubjectEv) 2.dp.toPx() else 1.5.dp.toPx(),
                                        cap = StrokeCap.Round
                                    )
                                }
                                if (isDraggingSubjectEv) {
                                    drawCircle(
                                        color = KimoPalette.FocusGold.copy(alpha = 0.24f),
                                        radius = 14.dp.toPx() * sunScale,
                                        center = Offset(cx, handleY)
                                    )
                                }
                                drawCircle(
                                    color = KimoPalette.FocusGold,
                                    radius = 4.dp.toPx() * sunScale,
                                    center = Offset(cx, handleY)
                                )
                                val rayInner = 5.8.dp.toPx() * sunScale
                                val rayOuter = 8.4.dp.toPx() * sunScale
                                for (i in 0 until 8) {
                                    val angle = i * (PI / 4.0)
                                    drawLine(
                                        color = KimoPalette.FocusGold,
                                        start = Offset(cx + (cos(angle) * rayInner).toFloat(), handleY + (sin(angle) * rayInner).toFloat()),
                                        end = Offset(cx + (cos(angle) * rayOuter).toFloat(), handleY + (sin(angle) * rayOuter).toFloat()),
                                        strokeWidth = 1.5.dp.toPx(),
                                        cap = StrokeCap.Round
                                    )
                                }
                            }
                            if (isDraggingSubjectEv || abs(smoothNormalizedEv) >= 0.05f) {
                                val evValue = exposureIndex * exposureStepEv
                                Text(
                                    text = String.format(Locale.US, "%+.1f", evValue),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        shadow = Shadow(Color.Black.copy(alpha = 0.85f), Offset(0f, 1f), 4f)
                                    ),
                                    color = KimoPalette.FocusGold,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .offset(y = (-14).dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}


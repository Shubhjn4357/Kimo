package com.kimo.feature.camera.presentation.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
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
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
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
import com.kimo.core.rendering.HardwarePreviewBuffer
import com.kimo.core.ui.icons.AppIconSize
import com.kimo.core.ui.icons.CameraIcons
import com.kimo.design.components.combineCameraLookGradeSpec
import com.kimo.feature.camera.data.camera.CameraXController
import com.kimo.feature.camera.domain.model.BuiltInGreenScreenBackdrops
import com.kimo.feature.camera.domain.model.CameraEffectKind
import com.kimo.feature.camera.domain.model.CameraFilterCatalog
import com.kimo.feature.camera.domain.model.CameraUiState
import com.kimo.feature.camera.domain.model.FocusTapIndicator
import com.kimo.feature.camera.domain.model.GreenScreenConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

private const val CAMERA_GRADE_SHADER = """
    uniform shader inputShader;
    uniform float uContrast;
    uniform float uSaturation;
    uniform float uWarmth;

    half4 main(float2 fragCoord) {
        half4 color = inputShader.eval(fragCoord);
        float3 rgb = color.rgb;

        // 1. Filmic S-Curve (highlight roll-off + shadow lift)
        rgb = rgb / (rgb + 0.18) * 1.15;
        rgb = mix(rgb, smoothstep(0.0, 1.0, rgb), uContrast - 1.0);

        // 2. Subtle warmth / skin-tone protection
        rgb.r += uWarmth;
        rgb.b -= uWarmth * 0.8;

        // 3. Luminance-preserving saturation
        float luma = dot(rgb, float3(0.2126, 0.7152, 0.0722));
        rgb = mix(float3(luma), rgb, uSaturation);

        return half4(clamp(rgb, 0.0, 1.0), color.a);
    }
"""

/**
 * High-performance rounded CameraX PreviewView engineered for 60/120fps fluidity:
 * - Immediate permission-grant binding without needing an app restart.
 * - Zero-cancellation continuous pinch-to-zoom + double-tap lens flip + tap-to-focus.
 * - Backgroundless vertical EV slider line (-5..+5) attached directly beside the focus box.
 * - Sensor-driven Horizontal Lock counter-rotation + smooth cardinal orientation callbacks.
 * - Live throttled GPU/chroma-key Green Screen preview + animated Opener preview overlay.
 */
@Composable
fun CameraPreview(
    state: CameraUiState,
    controller: CameraXController,
    sampleLiveTiles: Boolean,
    onLiveTileFrame: (ImageBitmap?) -> Unit,
    onRequestCameraPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onCapabilitiesReady: (com.kimo.feature.camera.domain.model.CameraCapabilities) -> Unit,
    onZoomObserved: (Float) -> Unit,
    onSetZoom: (Float) -> Unit,
    onSetExposure: (Int) -> Unit,
    onFocusTap: (Float, Float) -> Unit,
    onFlipCamera: () -> Unit = {},
    onSensorOrientationChanged: (Float) -> Unit = {},
    onReady: () -> Unit,
    onError: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }
    var containerSize by remember { mutableStateOf(IntSize(1, 1)) }
    var isStreaming by remember { mutableStateOf(false) }

    // Track last applied GPU RenderEffect signature so AndroidView.update NEVER rebuilds RenderThread needlessly
    var lastAppliedEffectSignature by remember { mutableStateOf<String?>(null) }

    // Sensor roll state read ONLY inside graphicsLayer / callback to avoid recomposing PreviewView!
    val continuousRollDeg = remember { mutableFloatStateOf(0f) }
    var greenScreenPreviewBitmap by remember { mutableStateOf<ImageBitmap?>(null) }

    val latestZoom by rememberUpdatedState(state.zoomRatio)
    val latestMinZoom by rememberUpdatedState(state.capabilities.minZoomRatio)
    val latestMaxZoom by rememberUpdatedState(state.capabilities.maxZoomRatio)
    val latestOnSetZoom by rememberUpdatedState(onSetZoom)
    val latestOnFocusTap by rememberUpdatedState(onFocusTap)
    val latestOnFlipCamera by rememberUpdatedState(onFlipCamera)
    val latestOnLiveTileFrame by rememberUpdatedState(onLiveTileFrame)
    val latestOnSensorOrientationChanged by rememberUpdatedState(onSensorOrientationChanged)
    val latestHorizonLock by rememberUpdatedState(state.quality.horizontalLockEnabled)

    // Ensure preview ref clears cleanly when permission drops so re-grant remounts cleanly immediately
    LaunchedEffect(state.cameraPermissionGranted) {
        if (!state.cameraPermissionGranted) {
            previewViewRef = null
            isStreaming = false
            greenScreenPreviewBitmap = null
        }
    }

    // Accelerometer listener for UI orientation rotation & Samsung-style Horizontal Lock stabilization
    DisposableEffect(Unit) {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val accel = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        var filteredRoll = 0f
        var lastCardinal = 0f
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val ax = event.values[0]
                val ay = event.values[1]
                // Smooth horizon angle in degrees
                val rawDeg = Math.toDegrees(atan2(ax.toDouble(), ay.toDouble())).toFloat()
                if (latestHorizonLock) {
                    val clamped = rawDeg.coerceIn(-45f, 45f)
                    filteredRoll += (clamped - filteredRoll) * 0.24f
                    continuousRollDeg.floatValue = filteredRoll
                } else if (abs(continuousRollDeg.floatValue) > 0.05f) {
                    filteredRoll *= 0.8f
                    continuousRollDeg.floatValue = if (abs(filteredRoll) < 0.2f) 0f else filteredRoll
                }

                // Quantize cardinal orientation for UI buttons/icons with hysteresis
                val nextCardinal = when {
                    ax > 6.8f -> 90f
                    ax < -6.8f -> -90f
                    ay < -6.8f -> 180f
                    ay > 6.8f -> 0f
                    else -> lastCardinal
                }
                if (nextCardinal != lastCardinal) {
                    lastCardinal = nextCardinal
                    latestOnSensorOrientationChanged(nextCardinal)
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (accel != null) {
            sensorManager.registerListener(listener, accel, SensorManager.SENSOR_DELAY_GAME)
        }
        onDispose {
            sensorManager?.unregisterListener(listener)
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

    // Rebind CameraX whenever permission or lens/quality config changes
    LaunchedEffect(
        state.cameraPermissionGranted,
        state.cameraAvailable,
        state.lensFacing,
        state.quality.resolution,
        state.quality.fps,
        state.quality.colorMode,
        state.quality.videoStabilizationEnabled,
        state.quality.horizontalLockEnabled,
        previewViewRef
    ) {
        val pv = previewViewRef ?: return@LaunchedEffect
        if (state.cameraPermissionGranted && state.cameraAvailable) {
            controller.bindCamera(
                lifecycleOwner = lifecycleOwner,
                previewView = pv,
                lensFacing = state.lensFacing,
                qualityConfig = state.quality,
                flashMode = state.flashMode,
                onCapabilitiesReady = onCapabilitiesReady,
                onZoomChanged = onZoomObserved,
                onReady = onReady,
                onError = onError
            )
        }
    }

    // Throttled live tile frame sampler (~11fps, 160px downscaled off main thread via HardwarePreviewBuffer)
    LaunchedEffect(sampleLiveTiles, state.cameraPermissionGranted, state.cameraAvailable, previewViewRef) {
        if (!sampleLiveTiles || !state.cameraPermissionGranted || !state.cameraAvailable) {
            latestOnLiveTileFrame(null)
            return@LaunchedEffect
        }
        while (isActive) {
            val pv = previewViewRef
            if (pv != null && pv.width > 0 && pv.height > 0) {
                val raw = controller.snapshotPreviewBitmap(pv)
                if (raw != null && !raw.isRecycled) {
                    val scaledImg = withContext(Dispatchers.Default) {
                        HardwarePreviewBuffer.downsampleCameraBitmap(raw, targetWidthPx = 160)
                    }
                    if (scaledImg != null) {
                        latestOnLiveTileFrame(scaledImg)
                    }
                }
            }
            delay(90L)
        }
    }

    // Live Green Screen chroma-key viewfinder compositor (~14fps at optimized preview resolution)
    val latestGsConfig by rememberUpdatedState(state.greenScreen)
    val cachedCustomBgBitmap = remember(
        state.greenScreen.backgroundLocalPath,
        state.greenScreen.backgroundIsVideo
    ) {
        val path = state.greenScreen.backgroundLocalPath
        if (!state.greenScreen.backgroundIsVideo && !path.isNullOrBlank() && File(path).exists()) {
            runCatching { BitmapFactory.decodeFile(path) }.getOrNull()
        } else null
    }

    LaunchedEffect(
        state.greenScreen.enabled,
        state.cameraPermissionGranted,
        state.cameraAvailable,
        previewViewRef,
        cachedCustomBgBitmap
    ) {
        if (!state.greenScreen.enabled || !state.cameraPermissionGranted || !state.cameraAvailable) {
            greenScreenPreviewBitmap = null
            return@LaunchedEffect
        }
        while (isActive) {
            val pv = previewViewRef
            if (pv != null && pv.width > 0 && pv.height > 0) {
                val raw = controller.snapshotPreviewBitmap(pv)
                if (raw != null && !raw.isRecycled) {
                    val cfg = latestGsConfig
                    val keyed = withContext(Dispatchers.Default) {
                        composeGreenScreenPreviewFrame(
                            cameraFrame = raw,
                            config = cfg,
                            customBackground = cachedCustomBgBitmap
                        )
                    }
                    raw.recycle()
                    if (keyed != null) {
                        greenScreenPreviewBitmap = keyed.asImageBitmap()
                    }
                }
            }
            delay(70L)
        }
    }

    // Unified live look spec merging Filters + Retouch + Effects simultaneously
    val activeFilter = state.activeFilter
    val activeGrade = remember(
        activeFilter.id,
        state.filterIntensity,
        state.retouch,
        state.activeEffect
    ) {
        combineCameraLookGradeSpec(
            filter = activeFilter,
            filterIntensity = state.filterIntensity,
            retouch = state.retouch,
            effect = state.activeEffect
        )
    }

    val blurRadiusPx = remember(state.activeEffect, state.retouch) {
        when {
            state.activeEffect.enabled && state.activeEffect.kind == CameraEffectKind.BG_BLUR ->
                (state.activeEffect.intensity * 10f).coerceIn(1.5f, 12f)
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
            val photographicShader = remember {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    RuntimeShader(CAMERA_GRADE_SHADER)
                } else null
            }
            val applyPhotographicGrade = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                photographicShader != null &&
                activeFilter.saturation > 0.25f

            AndroidView(
                factory = { ctx ->
                    PreviewView(ctx).apply {
                        // COMPATIBLE (TextureView) enables real-time GPU RenderEffect filters & live tile snapshots
                        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                        previewViewRef = this
                    }
                },
                update = { pv ->
                    if (previewViewRef !== pv) {
                        previewViewRef = pv
                        lastAppliedEffectSignature = null
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && lastAppliedEffectSignature != effectSignature) {
                        lastAppliedEffectSignature = effectSignature
                        val finalEffect = HardwarePreviewBuffer.getOrBuildCameraNativeRenderEffect(
                            gradeSpec = activeGrade,
                            blurRadiusPx = blurRadiusPx
                        )
                        pv.setRenderEffect(finalEffect)
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        if (applyPhotographicGrade && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && photographicShader != null) {
                            photographicShader.setFloatUniform("uContrast", 1.08f)
                            photographicShader.setFloatUniform("uSaturation", 1.10f)
                            photographicShader.setFloatUniform("uWarmth", 0.018f)
                            renderEffect = AndroidRenderEffect
                                .createRuntimeShaderEffect(photographicShader, "inputShader")
                                .asComposeRenderEffect()
                        } else {
                            renderEffect = null
                        }
                        val flip = lensFlipAnim.value
                        if (abs(flip) > 0.05f) {
                            rotationY = flip
                            cameraDistance = 14f * density
                        }
                        if (latestHorizonLock) {
                            rotationZ = -continuousRollDeg.floatValue
                            scaleX = 1.20f
                            scaleY = 1.20f
                        } else if (abs(flip) > 0.05f) {
                            val s = 1f - (abs(flip) / 14f) * 0.04f
                            scaleX = s
                            scaleY = s
                        }
                    }
                    // Stable keys: NEVER key on zoomRatio so pinch gestures stay uninterrupted at 120Hz!
                    .pointerInput(Unit) {
                        var pinchZoom = latestZoom
                        detectTransformGestures { _, _, zoomChange, _ ->
                            if (abs(zoomChange - 1f) > 0.002f) {
                                if (abs(pinchZoom - latestZoom) > 0.12f) {
                                    pinchZoom = latestZoom
                                }
                                pinchZoom = (pinchZoom * zoomChange).coerceIn(latestMinZoom, latestMaxZoom)
                                latestOnSetZoom(pinchZoom)
                            }
                        }
                    }
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onDoubleTap = {
                                latestOnFlipCamera()
                            },
                            onTap = { offset ->
                                val pv = previewViewRef ?: return@detectTapGestures
                                controller.tapToFocus(pv, offset.x, offset.y)
                                val fx = (offset.x / containerSize.width.coerceAtLeast(1)).coerceIn(0.05f, 0.95f)
                                val fy = (offset.y / containerSize.height.coerceAtLeast(1)).coerceIn(0.05f, 0.95f)
                                latestOnFocusTap(fx, fy)
                            }
                        )
                    }
            )

            // Live Chroma-Key Green Screen Compositor Layer
            val gsImg = greenScreenPreviewBitmap
            if (state.greenScreen.enabled && gsImg != null) {
                Image(
                    bitmap = gsImg,
                    contentDescription = "Live green screen chroma key preview",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            if (latestHorizonLock) {
                                rotationZ = -continuousRollDeg.floatValue
                                scaleX = 1.20f
                                scaleY = 1.20f
                            }
                        }
                )
            }

            // Fallback color wash on pre-Android 12 devices
            val showLegacyLookTint = Build.VERSION.SDK_INT < Build.VERSION_CODES.S &&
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

            // Optical edge vignette + pre-baked GPU film grain + Creator Frame overlay
            val vignetteStrength = (activeFilter.vignette * state.filterIntensity) +
                if (state.activeEffect.enabled && state.activeEffect.kind == CameraEffectKind.SOFT_VIGNETTE) {
                    state.activeEffect.intensity * 0.48f
                } else 0f
            val showGrain = state.activeEffect.enabled && state.activeEffect.kind == CameraEffectKind.SUBTLE_GRAIN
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

            // Live Opener Title Card Preview inside Viewfinder
            val activeOpener = state.activeOpener
            AnimatedVisibility(
                visible = activeOpener != null,
                enter = fadeIn(tween(220)) + scaleIn(initialScale = 0.90f, animationSpec = spring(dampingRatio = 0.78f)) +
                    slideInVertically(tween(220)) { -it / 4 },
                exit = fadeOut(tween(150)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 84.dp)
            ) {
                if (activeOpener != null) {
                    AnimatedContent(
                        targetState = activeOpener,
                        transitionSpec = {
                            (fadeIn(tween(220)) + scaleIn(initialScale = 0.92f)) togetherWith fadeOut(tween(140))
                        },
                        label = "camera_opener_live_preview"
                    ) { opener ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color(opener.backgroundHex).copy(alpha = 0.88f),
                            border = BorderStroke(1.2.dp, Color(opener.accentHex)),
                            modifier = Modifier
                                .padding(horizontal = 24.dp)
                                .testTag("camera_active_opener_preview")
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
                            ) {
                                Text(
                                    text = opener.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = opener.subtitle,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color(opener.accentHex),
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // Self-contained smoothed Horizon Level Overlay (zero parent recompositions!)
            if (state.quality.showLevelIndicator) {
                HorizonLevelOverlay(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(width = 144.dp, height = 28.dp)
                )
            }

            // Self-contained spring-animated Tap-to-Focus box + sleek backgroundless vertical EV slider line (-5..+5)
            FocusReticleOverlay(
                focusIndicator = state.focusIndicator,
                containerSize = containerSize,
                exposureIndex = state.exposureIndex,
                exposureMin = state.capabilities.exposureRangeMin,
                exposureMax = state.capabilities.exposureRangeMax,
                exposureStepEv = state.capabilities.exposureStepEv,
                onSetExposure = onSetExposure
            )

            // Active GPU Green Screen badge on viewfinder
            if (state.greenScreen.enabled) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.Black.copy(alpha = 0.62f),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 60.dp, end = 12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(Color(state.greenScreen.keyColor.swatchHex))
                        )
                        Text(
                            text = "Chroma Key • ${state.greenScreen.backgroundLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            // Smooth lens-switch / stream-init veil (prevents jarring black cuts)
            if (transitionVeilAlpha > 0.01f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF0A0C10).copy(alpha = transitionVeilAlpha))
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

            // Front Camera Screen-Flash illumination ring
            if (state.screenFlashActive) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .border(28.dp, Color.White.copy(alpha = 0.92f), RoundedCornerShape(24.dp))
                )
            }
        }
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
        val topR = ((preset.topHex shr 16) and 0xFF).toInt()
        val topG = ((preset.topHex shr 8) and 0xFF).toInt()
        val topB = (preset.topHex and 0xFF).toInt()
        val botR = ((preset.bottomHex shr 16) and 0xFF).toInt()
        val botG = ((preset.bottomHex shr 8) and 0xFF).toInt()
        val botB = (preset.bottomHex and 0xFF).toInt()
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

    val keyR = config.keyColor.r
    val keyG = config.keyColor.g
    val keyB = config.keyColor.b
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
            val edgeW = size.minDimension * 0.18f
            drawRect(
                color = Color.Black.copy(alpha = (vignetteStrength * 0.42f).coerceIn(0f, 0.55f)),
                style = Stroke(width = edgeW)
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
 * Self-contained hardware accelerometer horizon level indicator.
 */
@Composable
private fun HorizonLevelOverlay(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var smoothedDeg by remember { mutableFloatStateOf(0f) }

    DisposableEffect(Unit) {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val accel = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        var filtered = 0f
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val x = event.values[0]
                val y = event.values[1]
                val rawDeg = Math.toDegrees(atan2(x.toDouble(), y.toDouble())).toFloat().coerceIn(-45f, 45f)
                filtered += (rawDeg - filtered) * 0.16f
                if (abs(filtered - smoothedDeg) > 0.25f) {
                    smoothedDeg = filtered
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (accel != null) {
            sensorManager.registerListener(listener, accel, SensorManager.SENSOR_DELAY_UI)
        }
        onDispose {
            sensorManager?.unregisterListener(listener)
        }
    }

    val isLevel = abs(smoothedDeg) <= 1.8f
    val levelColor = if (isLevel) Color(0xFF22C55E) else Color.White.copy(alpha = 0.82f)
    Canvas(modifier = modifier) {
        val midY = size.height / 2f
        val tiltRad = Math.toRadians(smoothedDeg.toDouble())
        val dx = (size.width * 0.36f * cos(tiltRad)).toFloat()
        val dy = (size.width * 0.36f * sin(tiltRad)).toFloat()
        val cx = size.width / 2f
        drawLine(
            color = levelColor,
            start = Offset(cx - dx, midY - dy),
            end = Offset(cx + dx, midY + dy),
            strokeWidth = 2.dp.toPx()
        )
        drawCircle(
            color = levelColor,
            radius = 3.dp.toPx(),
            center = Offset(cx, midY)
        )
    }
}

/**
 * Sleek tap-to-focus box with a backgroundless vertical EV line + slim horizontal center handle (-5..+5 EV gesture).
 */
@Composable
private fun FocusReticleOverlay(
    focusIndicator: FocusTapIndicator?,
    containerSize: IntSize,
    exposureIndex: Int,
    exposureMin: Int,
    exposureMax: Int,
    exposureStepEv: Float,
    onSetExposure: (Int) -> Unit
) {
    var visible by remember { mutableStateOf(false) }
    var isDraggingEv by remember { mutableStateOf(false) }
    val scale = remember { Animatable(1.36f) }

    // Normalized EV in -5..+5 display scale mapped cleanly from hardware exposure index bounds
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

    LaunchedEffect(focusIndicator?.timestampMs, isDraggingEv) {
        if (focusIndicator != null) {
            visible = true
            if (!isDraggingEv) {
                scale.snapTo(1.36f)
                scale.animateTo(
                    targetValue = 1.0f,
                    animationSpec = spring(dampingRatio = 0.68f, stiffness = 520f)
                )
            }
            if (!isDraggingEv) {
                delay(2800L)
                visible = false
            }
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
        val evAreaWidthPx = with(density) { 38.dp.roundToPx() }
        val lineHeightPx = with(density) { 104.dp.toPx() }
        val pxX = (focus.xFraction * containerSize.width).roundToInt()
            .coerceIn(boxSizePx / 2 + 12, (containerSize.width - boxSizePx / 2 - 12).coerceAtLeast(boxSizePx))
        val pxY = (focus.yFraction * containerSize.height).roundToInt()
            .coerceIn(boxSizePx / 2 + 24, (containerSize.height - boxSizePx / 2 - 24).coerceAtLeast(boxSizePx))

        val placeLeftOfBox = pxX + boxSizePx / 2 + evAreaWidthPx + 16 > containerSize.width
        val evOffsetX = if (placeLeftOfBox) pxX - boxSizePx / 2 - evAreaWidthPx - 6 else pxX + boxSizePx / 2 + 6
        val evOffsetY = (pxY - lineHeightPx / 2f).roundToInt().coerceIn(20, (containerSize.height - lineHeightPx.roundToInt() - 20).coerceAtLeast(24))

        val latestOnSetExposure by rememberUpdatedState(onSetExposure)

        Box(modifier = Modifier.fillMaxSize()) {
            // Focus Box
            Box(
                modifier = Modifier
                    .offset { IntOffset(pxX - boxSizePx / 2, pxY - boxSizePx / 2) }
                    .size(68.dp)
                    .graphicsLayer {
                        scaleX = scale.value
                        scaleY = scale.value
                    }
                    .border(1.7.dp, Color(0xFFFACC15), RoundedCornerShape(10.dp))
            )

            // Sleek no-background vertical EV line with slim horizontal middle handle (-5..+5)
            if (exposureMin < exposureMax) {
                Box(
                    modifier = Modifier
                        .offset { IntOffset(evOffsetX, evOffsetY) }
                        .width(38.dp)
                        .height(104.dp)
                        .pointerInput(exposureMin, exposureMax) {
                            detectVerticalDragGestures(
                                onDragStart = { isDraggingEv = true },
                                onDragEnd = { isDraggingEv = false },
                                onDragCancel = { isDraggingEv = false },
                                onVerticalDrag = { _, dragAmount ->
                                    val deltaEv = -(dragAmount / lineHeightPx) * 10f
                                    normalizedEv = (normalizedEv + deltaEv).coerceIn(-5f, 5f)
                                    val mappedIndex = if (normalizedEv >= 0f) {
                                        ((normalizedEv / 5f) * exposureMax).roundToInt()
                                    } else {
                                        ((normalizedEv / 5f) * (-exposureMin)).roundToInt()
                                    }.coerceIn(exposureMin, exposureMax)
                                    latestOnSetExposure(mappedIndex)
                                }
                            )
                        }
                        .testTag("camera_exposure_slider")
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val cx = size.width / 2f
                        val topY = 6.dp.toPx()
                        val botY = size.height - 6.dp.toPx()
                        val trackH = botY - topY
                        // Normalized -5..+5 -> 1f top, 0f bottom, 0.5f middle
                        val fracFromBottom = ((normalizedEv + 5f) / 10f).coerceIn(0f, 1f)
                        val handleY = botY - fracFromBottom * trackH

                        // Thin backgroundless vertical EV track
                        drawLine(
                            color = Color(0xFFFACC15).copy(alpha = 0.72f),
                            start = Offset(cx, topY),
                            end = Offset(cx, botY),
                            strokeWidth = 1.6.dp.toPx()
                        )
                        // Subtle center 0-EV reference tick
                        val midY = topY + trackH / 2f
                        drawLine(
                            color = Color.White.copy(alpha = 0.45f),
                            start = Offset(cx - 3.dp.toPx(), midY),
                            end = Offset(cx + 3.dp.toPx(), midY),
                            strokeWidth = 1.dp.toPx()
                        )
                        // Slim horizontal handle attached directly across the middle/current EV position
                        drawLine(
                            color = Color(0xFFFACC15),
                            start = Offset(cx - 9.dp.toPx(), handleY),
                            end = Offset(cx + 9.dp.toPx(), handleY),
                            strokeWidth = 3.dp.toPx()
                        )
                    }

                    // Crisp floating text readout with zero card background
                    if (isDraggingEv || abs(normalizedEv) >= 0.05f) {
                        Text(
                            text = String.format("%+.1f", normalizedEv),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                shadow = Shadow(Color.Black.copy(alpha = 0.85f), Offset(0f, 1f), 4f)
                            ),
                            color = Color(0xFFFACC15),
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
            Button(
                onClick = onOpenSettings,
                modifier = Modifier.testTag("camera_open_settings_button")
            ) {
                Text("Open App Settings")
            }
        } else {
            Button(
                onClick = onRequestPermission,
                modifier = Modifier.testTag("camera_grant_permission_button")
            ) {
                Text("Allow Camera")
            }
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

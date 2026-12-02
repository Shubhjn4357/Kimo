package com.kimo.feature.camera.presentation.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.graphics.Shader
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Observer
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.kimo.core.color.ColorGradingEngine
import com.kimo.core.ui.icons.AppIconSize
import com.kimo.core.ui.icons.CameraIcons
import com.kimo.design.components.combineCameraLookGradeSpec
import com.kimo.feature.camera.data.camera.CameraXController
import com.kimo.feature.camera.domain.model.CameraEffectKind
import com.kimo.feature.camera.domain.model.CameraFilterCatalog
import com.kimo.feature.camera.domain.model.CameraUiState
import com.kimo.feature.camera.domain.model.FocusTapIndicator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * High-performance rounded CameraX PreviewView engineered for 60/120fps fluidity:
 * - Zero-cancellation continuous pinch-to-zoom (never restarts pointerInput on zoomRatio changes).
 * - Memoized GPU RenderEffect chain (ColorMatrix + optional soft blur) combining Filters + Retouch + Effects live.
 * - Throttled off-main-thread live camera frame sampler feeding real viewfinder frames into filter/effect tiles.
 * - Smooth 3D lens-flip transition + PreviewStreamState crossfade veil (zero black flash).
 * - Isolated HorizonLevelOverlay & FocusReticleOverlay so sensor/focus ticks never recompose PreviewView.
 * - Pre-baked GPU film grain tile + instantaneous optical photo shutter blink.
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
    onReady: () -> Unit,
    onError: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }
    var containerSize by remember { mutableStateOf(IntSize(1, 1)) }
    var isStreaming by remember { mutableStateOf(false) }

    // Track last applied GPU RenderEffect signature so AndroidView.update NEVER rebuilds RenderThread needlessly
    var lastAppliedEffectSignature by remember { mutableStateOf<String?>(null) }

    // Keep latest callbacks/zoom without restarting pointerInput coroutines mid-gesture!
    val latestZoom by rememberUpdatedState(state.zoomRatio)
    val latestMinZoom by rememberUpdatedState(state.capabilities.minZoomRatio)
    val latestMaxZoom by rememberUpdatedState(state.capabilities.maxZoomRatio)
    val latestOnSetZoom by rememberUpdatedState(onSetZoom)
    val latestOnFocusTap by rememberUpdatedState(onFocusTap)
    val latestOnLiveTileFrame by rememberUpdatedState(onLiveTileFrame)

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
        state.lensFacing,
        state.quality.resolution,
        state.quality.fps,
        state.quality.colorMode,
        state.quality.videoStabilizationEnabled,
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

    // Throttled live tile frame sampler (~8fps, 128x160 downscaled off main thread) ONLY while Filters/Effects sheet is open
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
                        runCatching {
                            val targetW = 128
                            val targetH = ((raw.height.toFloat() / raw.width.coerceAtLeast(1).toFloat()) * targetW)
                                .roundToInt()
                                .coerceIn(96, 192)
                            val small = Bitmap.createScaledBitmap(raw, targetW, targetH, true)
                            if (small !== raw) raw.recycle()
                            small.asImageBitmap()
                        }.getOrNull()
                    }
                    if (scaledImg != null) {
                        latestOnLiveTileFrame(scaledImg)
                    }
                }
            }
            delay(130L)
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
                        val colorEffect = if (activeGrade != null) {
                            val matrix = ColorGradingEngine.computeColorMatrixArray(activeGrade)
                            RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(matrix))
                        } else {
                            null
                        }
                        val finalEffect = when {
                            blurRadiusPx > 0.25f && colorEffect != null -> {
                                val blur = RenderEffect.createBlurEffect(blurRadiusPx, blurRadiusPx, Shader.TileMode.CLAMP)
                                RenderEffect.createChainEffect(colorEffect, blur)
                            }
                            blurRadiusPx > 0.25f -> {
                                RenderEffect.createBlurEffect(blurRadiusPx, blurRadiusPx, Shader.TileMode.CLAMP)
                            }
                            else -> colorEffect
                        }
                        pv.setRenderEffect(finalEffect)
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val flip = lensFlipAnim.value
                        if (abs(flip) > 0.05f) {
                            rotationY = flip
                            cameraDistance = 14f * density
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
                                // Sync start if external zoom moved since last frame
                                if (abs(pinchZoom - latestZoom) > 0.12f) {
                                    pinchZoom = latestZoom
                                }
                                pinchZoom = (pinchZoom * zoomChange).coerceIn(latestMinZoom, latestMaxZoom)
                                latestOnSetZoom(pinchZoom)
                            }
                        }
                    }
                    .pointerInput(Unit) {
                        detectTapGestures { offset ->
                            val pv = previewViewRef ?: return@detectTapGestures
                            controller.tapToFocus(pv, offset.x, offset.y)
                            val fx = (offset.x / containerSize.width.coerceAtLeast(1)).coerceIn(0.05f, 0.95f)
                            val fy = (offset.y / containerSize.height.coerceAtLeast(1)).coerceIn(0.05f, 0.95f)
                            latestOnFocusTap(fx, fy)
                        }
                    }
            )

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

            // Self-contained smoothed Horizon Level Overlay (zero parent recompositions!)
            if (state.quality.showLevelIndicator) {
                HorizonLevelOverlay(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(width = 144.dp, height = 28.dp)
                )
            }

            // Self-contained spring-animated Tap-to-Focus reticle & quick EV pill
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
                            text = if (state.greenScreen.useOfflinePersonSegmentation) {
                                "Person Cutout • ${state.greenScreen.backgroundLabel}"
                            } else {
                                "Chroma Key • ${state.greenScreen.backgroundLabel}"
                            },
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
 * High-speed optical overlay using a pre-baked deterministic grain table (zero per-frame nested loops).
 */
@Composable
private fun CameraOpticalOverlay(
    vignetteStrength: Float,
    grainIntensity: Float,
    showCreatorFrame: Boolean
) {
    val grainSamples = remember {
        // 220 deterministic normalized (x, y, polarity) specks — ultra-fast GPU draw pass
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
 * Self-contained hardware accelerometer horizon level with exponential moving average smoothing.
 * Keeps sensor updates completely isolated from CameraScreen & PreviewView recompositions.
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
 * Self-contained spring-animated tap-to-focus lock-in reticle and quick EV compensation pill.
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
    val scale = remember { Animatable(1.36f) }

    LaunchedEffect(focusIndicator?.timestampMs) {
        if (focusIndicator != null) {
            visible = true
            scale.snapTo(1.36f)
            scale.animateTo(
                targetValue = 1.0f,
                animationSpec = spring(dampingRatio = 0.68f, stiffness = 520f)
            )
            delay(2600L)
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
        val pxX = (focus.xFraction * containerSize.width).roundToInt()
        val pxY = (focus.yFraction * containerSize.height).roundToInt()
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .offset { IntOffset((pxX - 36).coerceAtLeast(8), (pxY - 36).coerceAtLeast(8)) }
                    .size(72.dp)
                    .graphicsLayer {
                        scaleX = scale.value
                        scaleY = scale.value
                    }
                    .border(1.8.dp, Color(0xFFFACC15), RoundedCornerShape(14.dp))
            )
            if (exposureMin < exposureMax) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.Black.copy(alpha = 0.66f),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 176.dp, start = 48.dp, end = 48.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "EV ${String.format("%+.1f", exposureIndex * exposureStepEv)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFFACC15),
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                        Slider(
                            value = exposureIndex.toFloat(),
                            onValueChange = { onSetExposure(it.roundToInt()) },
                            valueRange = exposureMin.toFloat()..exposureMax.toFloat(),
                            colors = SliderDefaults.colors(
                                thumbColor = Color(0xFFFACC15),
                                activeTrackColor = Color(0xFFFACC15)
                            ),
                            modifier = Modifier
                                .width(150.dp)
                                .testTag("camera_exposure_slider")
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

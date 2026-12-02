package com.kimo.feature.camera.presentation.components

import android.content.Context
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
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
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.kimo.core.color.ColorGradingEngine
import com.kimo.core.ui.icons.AppIconSize
import com.kimo.core.ui.icons.CameraIcons
import com.kimo.design.components.cameraEffectToColorGradeSpec
import com.kimo.design.components.cameraFilterToColorGradeSpec
import com.kimo.feature.camera.data.camera.CameraXController
import com.kimo.feature.camera.domain.model.CameraEffectKind
import com.kimo.feature.camera.domain.model.CameraFilterCatalog
import com.kimo.feature.camera.domain.model.CameraUiState
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.roundToInt

/**
 * Full-bleed rounded CameraX PreviewView with real pinch-to-zoom, tap-to-focus metering,
 * exposure adjustment slider, rule-of-thirds grid, hardware accelerometer level indicator,
 * live look/green-screen indicators, and front screen-flash illumination.
 */
@Composable
fun CameraPreview(
    state: CameraUiState,
    controller: CameraXController,
    onRequestCameraPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onCapabilitiesReady: (com.kimo.feature.camera.domain.model.CameraCapabilities) -> Unit,
    onZoomObserved: (Float) -> Unit,
    onSetZoom: (Float) -> Unit,
    onSetExposure: (Int) -> Unit,
    onFocusTap: (Float, Float) -> Unit,
    onTiltUpdated: (Float) -> Unit,
    onReady: () -> Unit,
    onError: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }
    var containerSize by remember { mutableStateOf(IntSize(1, 1)) }
    var showFocusUi by remember { mutableStateOf(false) }

    // Auto-hide focus reticle & exposure slider 2.8s after last tap
    LaunchedEffect(state.focusIndicator?.timestampMs) {
        if (state.focusIndicator != null) {
            showFocusUi = true
            delay(2800L)
            showFocusUi = false
        }
    }

    // Hardware accelerometer for true horizon level indicator
    DisposableEffect(state.quality.showLevelIndicator) {
        if (!state.quality.showLevelIndicator) {
            onDispose { }
        } else {
            val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
            val accel = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    val x = event.values[0]
                    val y = event.values[1]
                    val deg = Math.toDegrees(atan2(x.toDouble(), y.toDouble())).toFloat()
                    onTiltUpdated(deg.coerceIn(-45f, 45f))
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
    }

    // Release CameraX resources cleanly when leaving the screen
    DisposableEffect(Unit) {
        onDispose {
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
            val activeFilter = state.activeFilter
            val activeGrade = remember(
                activeFilter.id,
                state.filterIntensity,
                state.activeEffect.kind,
                state.activeEffect.enabled,
                state.activeEffect.intensity
            ) {
                when {
                    activeFilter.id != CameraFilterCatalog.NONE.id && state.filterIntensity > 0.02f ->
                        cameraFilterToColorGradeSpec(activeFilter, state.filterIntensity)
                    state.activeEffect.enabled && state.activeEffect.kind != CameraEffectKind.NONE ->
                        cameraEffectToColorGradeSpec(state.activeEffect.kind, state.activeEffect.intensity)
                    else -> null
                }
            }

            AndroidView(
                factory = { ctx ->
                    PreviewView(ctx).apply {
                        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                        previewViewRef = this
                    }
                },
                update = { pv ->
                    previewViewRef = pv
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        val effect = if (activeGrade != null) {
                            val matrix = ColorGradingEngine.computeColorMatrixArray(activeGrade)
                            RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(matrix))
                        } else {
                            null
                        }
                        pv.setRenderEffect(effect)
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(state.capabilities.minZoomRatio, state.capabilities.maxZoomRatio, state.zoomRatio) {
                        detectTransformGestures { _, _, zoomChange, _ ->
                            if (abs(zoomChange - 1f) > 0.005f) {
                                onSetZoom(state.zoomRatio * zoomChange)
                            }
                        }
                    }
                    .pointerInput(previewViewRef) {
                        detectTapGestures { offset ->
                            val pv = previewViewRef ?: return@detectTapGestures
                            controller.tapToFocus(pv, offset.x, offset.y)
                            val fx = (offset.x / containerSize.width.coerceAtLeast(1)).coerceIn(0.05f, 0.95f)
                            val fy = (offset.y / containerSize.height.coerceAtLeast(1)).coerceIn(0.05f, 0.95f)
                            onFocusTap(fx, fy)
                        }
                    }
            )

            // Fallback color wash on pre-Android 12 devices + optical edge vignette & film grain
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
            val vignetteStrength = (activeFilter.vignette * state.filterIntensity) +
                if (state.activeEffect.enabled && state.activeEffect.kind == CameraEffectKind.SOFT_VIGNETTE) {
                    state.activeEffect.intensity * 0.45f
                } else 0f
            val showGrain = state.activeEffect.enabled && state.activeEffect.kind == CameraEffectKind.SUBTLE_GRAIN
            if (vignetteStrength > 0.05f || showGrain) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    if (vignetteStrength > 0.05f) {
                        val edgeW = size.minDimension * 0.18f
                        drawRect(
                            color = Color.Black.copy(alpha = (vignetteStrength * 0.42f).coerceIn(0f, 0.55f)),
                            style = Stroke(width = edgeW)
                        )
                    }
                    if (showGrain) {
                        val alpha = (state.activeEffect.intensity * 0.14f).coerceIn(0.03f, 0.18f)
                        val step = 10.dp.toPx().coerceAtLeast(8f)
                        var seed = 42
                        var y = 4f
                        while (y < size.height) {
                            var x = 4f
                            while (x < size.width) {
                                seed = (seed * 1103515245 + 12345) and 0x7fffffff
                                if ((seed % 100) > 62) {
                                    drawCircle(
                                        color = if ((seed % 2) == 0) Color.White.copy(alpha = alpha) else Color.Black.copy(alpha = alpha),
                                        radius = 1.2f,
                                        center = Offset(x, y)
                                    )
                                }
                                x += step
                            }
                            y += step
                        }
                    }
                }
            }

            // Rule-of-thirds composition grid
            if (state.quality.showGrid) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val gridColor = Color.White.copy(alpha = 0.24f)
                    val stroke = 1.dp.toPx()
                    drawLine(gridColor, Offset(size.width / 3f, 0f), Offset(size.width / 3f, size.height), stroke)
                    drawLine(gridColor, Offset(size.width * 2f / 3f, 0f), Offset(size.width * 2f / 3f, size.height), stroke)
                    drawLine(gridColor, Offset(0f, size.height / 3f), Offset(size.width, size.height / 3f), stroke)
                    drawLine(gridColor, Offset(0f, size.height * 2f / 3f), Offset(size.width, size.height * 2f / 3f), stroke)
                }
            }

            // Live Horizon Level Indicator
            if (state.quality.showLevelIndicator) {
                val isLevel = abs(state.deviceTiltDegrees) <= 2.0f
                val levelColor = if (isLevel) Color(0xFF22C55E) else Color.White.copy(alpha = 0.8f)
                Canvas(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(width = 140.dp, height = 28.dp)
                ) {
                    val midY = size.height / 2f
                    val tiltRad = Math.toRadians(state.deviceTiltDegrees.toDouble())
                    val dx = (size.width * 0.36f * kotlin.math.cos(tiltRad)).toFloat()
                    val dy = (size.width * 0.36f * kotlin.math.sin(tiltRad)).toFloat()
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

            // Tap-to-focus reticle + quick exposure adjustment slider
            val focus = state.focusIndicator
            AnimatedVisibility(
                visible = showFocusUi && focus != null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize()
            ) {
                if (focus != null) {
                    val pxX = (focus.xFraction * containerSize.width).roundToInt()
                    val pxY = (focus.yFraction * containerSize.height).roundToInt()
                    Box(modifier = Modifier.fillMaxSize()) {
                        Box(
                            modifier = Modifier
                                .offset { IntOffset((pxX - 36).coerceAtLeast(8), (pxY - 36).coerceAtLeast(8)) }
                                .size(72.dp)
                                .border(1.8.dp, Color(0xFFFACC15), CircleShape)
                        )
                        if (state.capabilities.exposureRangeMin < state.capabilities.exposureRangeMax) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = Color.Black.copy(alpha = 0.62f),
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 86.dp, start = 48.dp, end = 48.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = "EV ${String.format("%+.1f", state.exposureIndex * state.capabilities.exposureStepEv)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFFFACC15),
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Slider(
                                        value = state.exposureIndex.toFloat(),
                                        onValueChange = { onSetExposure(it.roundToInt()) },
                                        valueRange = state.capabilities.exposureRangeMin.toFloat()..state.capabilities.exposureRangeMax.toFloat(),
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

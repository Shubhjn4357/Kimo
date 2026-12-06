package com.kimo.design.components

import android.content.Context
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.PowerManager
import android.view.Surface
import android.view.WindowManager
import android.view.accessibility.AccessibilityManager
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoSpacing
import com.kimo.design.tokens.LocalKimoMotion
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.intellij.lang.annotations.Language
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Optical material presets ported from QWEA0/Liquid-Glass-Android:
 * - [REGULAR]: frosted multi-stop liquid lens with adaptive dark/light luminance tint
 * - [CLEAR]: high-translucency optical glass with pronounced beveled rim refraction & RGB dispersion
 * - [TINTED]: vibrant tinted accent glass with pigment scatter for primary actions & active states
 * - [SUBTLE]: quiet translucent frosted glass for drawers, cards, and secondary HUD rails
 */
enum class GlassMaterialVariant {
    REGULAR,
    CLEAR,
    TINTED,
    SUBTLE
}

@Immutable
data class LiquidGlassSpec(
    val variant: GlassMaterialVariant = GlassMaterialVariant.REGULAR,
    val cornerRadius: Dp = 24.dp,
    val tintColor: Color? = null,
    val refractiveIndex: Float = 1.46f,
    val dispersionStrength: Float = 0.42f,
    val vibrancy: Float = 1.18f,
    val rimLightStrength: Float = 1.0f,
    val interactive: Boolean = true,
    val useGravitySpecular: Boolean = true,
    val darkBackdrop: Boolean? = null
)

@Immutable
data class GravityLightState(
    val lightAngleRad: Float = -0.82f,
    val tiltX: Float = -0.35f,
    val tiltY: Float = -0.65f
)

@Immutable
data class LiquidGlassCapabilities(
    val supportsAgslShader: Boolean,
    val supportsRenderEffectBlur: Boolean,
    val lowPowerOrReducedMotion: Boolean
)

/**
 * Lifecycle-ref-counted hardware gravity/accelerometer specular light controller.
 * Computes a smooth, display-rotation-aware specular light angle across all Liquid Glass rims.
 */
object KimoGravityLightSource : SensorEventListener {
    private val _state = MutableStateFlow(GravityLightState())
    val state: StateFlow<GravityLightState> = _state.asStateFlow()

    private var activeConsumers = 0
    private var sensorManager: SensorManager? = null
    private var registered = false
    private var appContext: Context? = null
    private var smoothedX = -0.35f
    private var smoothedY = -0.65f

    @Synchronized
    fun acquire(context: Context) {
        activeConsumers++
        if (registered) return
        val app = context.applicationContext
        appContext = app
        runCatching {
            val sm = app.getSystemService(Context.SENSOR_SERVICE) as? SensorManager ?: return
            sensorManager = sm
            val sensor = sm.getDefaultSensor(Sensor.TYPE_GRAVITY)
                ?: sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
                ?: return
            registered = sm.registerListener(this, sensor, SensorManager.SENSOR_DELAY_UI)
        }
    }

    @Synchronized
    fun release() {
        if (activeConsumers > 0) activeConsumers--
        if (activeConsumers == 0 && registered) {
            runCatching { sensorManager?.unregisterListener(this) }
            registered = false
        }
    }

    override fun onSensorChanged(event: SensorEvent) {
        val rawX = event.values.getOrNull(0) ?: return
        val rawY = event.values.getOrNull(1) ?: return
        val rotation = runCatching {
            val wm = appContext?.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
            @Suppress("DEPRECATION")
            wm?.defaultDisplay?.rotation ?: Surface.ROTATION_0
        }.getOrDefault(Surface.ROTATION_0)

        val (rotX, rotY) = when (rotation) {
            Surface.ROTATION_90 -> -rawY to rawX
            Surface.ROTATION_180 -> -rawX to -rawY
            Surface.ROTATION_270 -> rawY to -rawX
            else -> rawX to rawY
        }

        val normX = (-rotX / 9.81f).coerceIn(-1f, 1f)
        val normY = (-rotY / 9.81f).coerceIn(-1f, 1f)
        val alpha = 0.14f
        smoothedX += (normX - smoothedX) * alpha
        smoothedY += (normY - smoothedY) * alpha
        val angle = atan2(smoothedY.toDouble(), smoothedX.toDouble()).toFloat()
        _state.value = GravityLightState(
            lightAngleRad = angle,
            tiltX = smoothedX,
            tiltY = smoothedY
        )
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}

@Composable
fun rememberLiquidGlassCapabilities(): LiquidGlassCapabilities {
    val context = LocalContext.current
    val motion = LocalKimoMotion.current
    return remember(context, motion.reducedMotion) {
        val isPowerSave = runCatching {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            pm?.isPowerSaveMode == true
        }.getOrDefault(false)
        val isReducedTransparency = runCatching {
            val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
            am?.isEnabled == true && am.isTouchExplorationEnabled
        }.getOrDefault(false)
        LiquidGlassCapabilities(
            supportsAgslShader = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU,
            supportsRenderEffectBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
            lowPowerOrReducedMotion = motion.reducedMotion || isPowerSave || isReducedTransparency
        )
    }
}

@Composable
fun rememberGravityLightState(enabled: Boolean = true): GravityLightState {
    val context = LocalContext.current
    val caps = rememberLiquidGlassCapabilities()
    val useSensor = enabled && !caps.lowPowerOrReducedMotion
    DisposableEffect(useSensor, context) {
        if (useSensor) {
            KimoGravityLightSource.acquire(context)
        }
        onDispose {
            if (useSensor) {
                KimoGravityLightSource.release()
            }
        }
    }
    val collected by KimoGravityLightSource.state.collectAsStateWithLifecycle()
    return if (useSensor) collected else GravityLightState()
}

/**
 * AGSL Surface Shader (QWEA0/Liquid-Glass-Android optical lens core):
 * - Rounded-rect SDF shape & 3D convex bevel normals
 * - RGB chromatic dispersion prism split along beveled rim
 * - Luminance-adaptive pigment scatter & overhead lens sheen
 * - Touch liquid bulge ripple (`uTouchPos`, `uTouchAmp`, `uPress`)
 * - 2-lobe physical gravity-driven specular rim reflections (`uLightAngle`)
 */
@Language("AGSL")
private const val LIQUID_GLASS_SURFACE_AGSL = """
    uniform float2 uSize;
    uniform float uCornerRadius;
    uniform float uRefract;
    uniform float uDispersion;
    uniform float uVibrancy;
    uniform float uPress;
    uniform float2 uTouchPos;
    uniform float uTouchAmp;
    uniform float uLightAngle;
    uniform float4 uTintColor;
    uniform float uRimStrength;
    uniform float uIsDark;

    float sdRoundedRect(float2 p, float2 halfSize, float radius) {
        float2 q = abs(p) - (halfSize - float2(radius));
        return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - radius;
    }

    half4 main(float2 fragCoord) {
        float2 safeSize = max(uSize, float2(2.0, 2.0));
        float minDim = min(safeSize.x, safeSize.y);
        float radius = clamp(uCornerRadius, 1.0, minDim * 0.5);
        float2 halfSize = safeSize * 0.5;
        float2 p = fragCoord - halfSize;

        float d = sdRoundedRect(p, halfSize, radius);
        if (d > 1.5) {
            return half4(0.0, 0.0, 0.0, 0.0);
        }

        float alphaMask = clamp(1.0 - smoothstep(-0.75, 1.0, d), 0.0, 1.0);
        float2 eps = float2(1.25, 0.0);
        float nx = sdRoundedRect(p + eps.xy, halfSize, radius) - sdRoundedRect(p - eps.xy, halfSize, radius);
        float ny = sdRoundedRect(p + eps.yx, halfSize, radius) - sdRoundedRect(p - eps.yx, halfSize, radius);
        float2 grad = normalize(float2(nx, ny) + float2(1e-5, 1e-5));

        float bevelBand = clamp(minDim * 0.30, 6.0, 28.0);
        float rimT = clamp(1.0 - (-d / bevelBand), 0.0, 1.0);
        float rimCurve = rimT * rimT * (3.0 - 2.0 * rimT);

        // Touch bulge wave
        float touchDist = length(fragCoord - uTouchPos);
        float touchWave = exp(-touchDist / max(minDim * 0.65, 24.0)) * uTouchAmp;

        // Chromatic RGB dispersion split near beveled lens rim
        float dispersionMask = rimCurve * uDispersion * (0.22 + uRefract * 0.08);
        float3 prismTint = float3(
            1.0 + dispersionMask * max(grad.x, 0.0),
            1.0 + dispersionMask * 0.25,
            1.0 + dispersionMask * max(-grad.x, 0.0)
        );

        // 2-lobe physical gravity specular reflection + soft opposite bounce lobe
        float2 lightVec = float2(cos(uLightAngle), sin(uLightAngle));
        float rimAlign = dot(grad, lightVec);
        float primarySpec = pow(max(rimAlign, 0.0), 3.6) * (0.48 + 0.38 * rimCurve);
        float oppositeSpec = pow(max(-rimAlign, 0.0), 2.8) * 0.16;
        float edgeGlow = smoothstep(-3.0, 0.0, d) * (0.24 + primarySpec + oppositeSpec) * uRimStrength;

        float topLift = clamp((-p.y / max(halfSize.y, 1.0)) * 0.5 + 0.5, 0.0, 1.0);
        float internalGlow = topLift * (uIsDark > 0.5 ? 0.09 : 0.20) + uPress * 0.08 + touchWave * 0.18;

        float luma = dot(uTintColor.rgb, float3(0.2126, 0.7152, 0.0722));
        float3 vibrantBase = mix(float3(luma), uTintColor.rgb, clamp(uVibrancy, 0.85, 1.45));
        float3 specRgb = mix(float3(1.0), prismTint, 0.55) * (edgeGlow + internalGlow);
        float3 finalRgb = clamp(vibrantBase + specRgb, 0.0, 1.0);
        float finalAlpha = clamp(uTintColor.a + edgeGlow * 0.42 + touchWave * 0.14, 0.0, 1.0) * alphaMask;
        return half4(half3(finalRgb), half(finalAlpha));
    }
"""

/**
 * AGSL Backdrop Content Refraction Shader for blurred background layers via RenderEffect.createRuntimeShaderEffect.
 */
@Language("AGSL")
private const val LENS_BACKDROP_REFRACT_AGSL = """
    uniform shader content;
    uniform float2 uSize;
    uniform float uCornerRadius;
    uniform float uRefract;
    uniform float uDispersion;

    float sdRoundedRect(float2 p, float2 halfSize, float radius) {
        float2 q = abs(p) - (halfSize - float2(radius));
        return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - radius;
    }

    half4 main(float2 fragCoord) {
        float2 safeSize = max(uSize, float2(2.0, 2.0));
        float minDim = min(safeSize.x, safeSize.y);
        float radius = clamp(uCornerRadius, 1.0, minDim * 0.5);
        float2 halfSize = safeSize * 0.5;
        float2 p = fragCoord - halfSize;
        float d = sdRoundedRect(p, halfSize, radius);
        float2 eps = float2(1.25, 0.0);
        float nx = sdRoundedRect(p + eps.xy, halfSize, radius) - sdRoundedRect(p - eps.xy, halfSize, radius);
        float ny = sdRoundedRect(p + eps.yx, halfSize, radius) - sdRoundedRect(p - eps.yx, halfSize, radius);
        float2 grad = normalize(float2(nx, ny) + float2(1e-5, 1e-5));
        float bevelBand = clamp(minDim * 0.28, 6.0, 28.0);
        float rimT = clamp(1.0 - (-d / bevelBand), 0.0, 1.0);
        float rimCurve = rimT * rimT * (3.0 - 2.0 * rimT);
        float2 shift = -grad * rimCurve * uRefract * 8.0;
        float disp = rimCurve * uDispersion * 3.5;
        half4 r = content.eval(clamp(fragCoord + shift + grad * disp, float2(0.0), safeSize - 1.0));
        half4 g = content.eval(clamp(fragCoord + shift, float2(0.0), safeSize - 1.0));
        half4 b = content.eval(clamp(fragCoord + shift - grad * disp, float2(0.0), safeSize - 1.0));
        return half4(r.r, g.g, b.b, g.a);
    }
"""

/**
 * Progressive vertical edge blur for scrollable containers and floating headers/toolbars.
 */
fun Modifier.kimoScrollEdgeBlur(
    radiusDp: Dp = 10.dp,
    enabled: Boolean = true
): Modifier = composed {
    if (!enabled || radiusDp <= 0.dp || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
        return@composed this
    }
    val caps = rememberLiquidGlassCapabilities()
    if (!caps.supportsRenderEffectBlur || caps.lowPowerOrReducedMotion) {
        return@composed this
    }
    val radiusPx = with(LocalDensity.current) { radiusDp.toPx() }.coerceIn(1f, 36f)
    this.graphicsLayer {
        renderEffect = RenderEffect
            .createBlurEffect(radiusPx, radiusPx, Shader.TileMode.CLAMP)
            .asComposeRenderEffect()
    }
}

/**
 * Applies AGSL optical lens backdrop refraction (plus RenderEffect blur) strictly on a dedicated background layer.
 */
fun Modifier.kimoLiquidGlassBackdropRefraction(
    cornerRadius: Dp = 22.dp,
    refractStrength: Float = 0.85f,
    dispersionStrength: Float = 0.40f,
    blurDp: Dp = 8.dp,
    enabled: Boolean = true
): Modifier = composed {
    val caps = rememberLiquidGlassCapabilities()
    if (!enabled || !caps.supportsAgslShader || caps.lowPowerOrReducedMotion || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        return@composed this
    }
    val density = LocalDensity.current
    val cornerPx = with(density) { cornerRadius.toPx() }
    val blurPx = with(density) { blurDp.toPx() }.coerceIn(1f, 28f)
    val shader = remember { runCatching { RuntimeShader(LENS_BACKDROP_REFRACT_AGSL) }.getOrNull() }
        ?: return@composed this
    this.graphicsLayer {
        shader.setFloatUniform("uSize", size.width.coerceAtLeast(2f), size.height.coerceAtLeast(2f))
        shader.setFloatUniform("uCornerRadius", cornerPx)
        shader.setFloatUniform("uRefract", refractStrength)
        shader.setFloatUniform("uDispersion", dispersionStrength)
        val refractFx = RenderEffect.createRuntimeShaderEffect(shader, "content")
        val blurFx = RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP)
        renderEffect = RenderEffect.createChainEffect(refractFx, blurFx).asComposeRenderEffect()
    }
}

/**
 * Applies native iOS-style Liquid Glass shell behind crisp child content:
 * - On API 33+: Uses pre-compiled AGSL [LIQUID_GLASS_SURFACE_AGSL] `RuntimeShader` via `ShaderBrush`
 *   with RGB chromatic dispersion, luminance vibrancy, gravity-driven 2-lobe specular rim lighting,
 *   and touch bulge ripple (compiled once via `remember`, zero per-frame shader compilation!).
 * - On API 24–32 or reduced-motion/battery-saver: Renders a precision multi-stop frosted lens +
 *   2-lobe gravity-oriented specular bevel border fallback with zero crash or frame drop.
 */
@Stable
fun Modifier.kimoLiquidGlassSurface(
    spec: LiquidGlassSpec = LiquidGlassSpec(),
    shape: Shape? = null,
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource? = null
): Modifier = composed {
    val caps = rememberLiquidGlassCapabilities()
    val scheme = MaterialTheme.colorScheme
    val isDark = spec.darkBackdrop ?: (scheme.background.luminance() < 0.45f)
    val gravity = rememberGravityLightState(enabled = spec.useGravitySpecular)
    val density = LocalDensity.current

    val resolvedShape = shape ?: RoundedCornerShape(spec.cornerRadius)
    val cornerPx = with(density) { spec.cornerRadius.toPx() }

    val pressedState = interactionSource?.collectIsPressedAsState()
    var localPressed by remember { mutableStateOf(false) }
    var touchPos by remember { mutableStateOf(Offset.Zero) }

    val isPressed = (pressedState?.value == true) || localPressed
    val pressAnim by animateFloatAsState(
        targetValue = if (isPressed && spec.interactive && enabled) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMedium),
        label = "liquid_glass_press"
    )
    val touchAmpAnim by animateFloatAsState(
        targetValue = if (isPressed && spec.interactive && enabled && !caps.lowPowerOrReducedMotion) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow),
        label = "liquid_glass_touch_amp"
    )

    val baseTint = resolveGlassTintColor(spec = spec, isDark = isDark, enabled = enabled)
    val animatedTint by animateColorAsState(
        targetValue = baseTint,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "liquid_glass_tint"
    )

    val agslShader = remember(caps.supportsAgslShader, caps.lowPowerOrReducedMotion) {
        if (caps.supportsAgslShader && !caps.lowPowerOrReducedMotion && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { RuntimeShader(LIQUID_GLASS_SURFACE_AGSL) }.getOrNull()
        } else null
    }
    val agslBrush = remember(agslShader) {
        agslShader?.let { androidx.compose.ui.graphics.ShaderBrush(it) }
    }

    val touchTrackingModifier = if (spec.interactive && enabled) {
        Modifier.pointerInput(spec.interactive, enabled) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                touchPos = down.position
                localPressed = true
                do {
                    val ev = awaitPointerEvent()
                    val first = ev.changes.firstOrNull()
                    if (first != null) {
                        touchPos = first.position
                    }
                } while (ev.changes.any { it.pressed })
                localPressed = false
            }
        }
    } else Modifier

    val effectiveRefract = when (spec.variant) {
        GlassMaterialVariant.CLEAR -> (spec.refractiveIndex - 1f) * 2.3f
        GlassMaterialVariant.REGULAR -> (spec.refractiveIndex - 1f) * 1.65f
        GlassMaterialVariant.TINTED -> (spec.refractiveIndex - 1f) * 1.45f
        GlassMaterialVariant.SUBTLE -> (spec.refractiveIndex - 1f) * 1.0f
    }.coerceIn(0.15f, 1.35f)

    this
        .clip(resolvedShape)
        .then(touchTrackingModifier)
        .drawWithCache {
            val radiusPx = cornerPx.coerceIn(1f, min(size.width, size.height) * 0.5f)
            val tintTop = animatedTint.copy(alpha = (animatedTint.alpha + (if (isDark) 0.08f else 0.14f)).coerceIn(0f, 1f))
            val tintMid = animatedTint
            val tintBot = animatedTint.copy(alpha = (animatedTint.alpha * 0.86f).coerceIn(0f, 1f))

            val lightAngle = gravity.lightAngleRad
            val lx = cos(lightAngle.toDouble()).toFloat()
            val ly = sin(lightAngle.toDouble()).toFloat()
            val rimStart = Offset(
                x = size.width * (0.5f + lx * 0.55f),
                y = size.height * (0.5f + ly * 0.55f)
            )
            val rimEnd = Offset(
                x = size.width * (0.5f - lx * 0.55f),
                y = size.height * (0.5f - ly * 0.55f)
            )
            val rimHighlightAlpha = ((if (isDark) 0.44f else 0.78f) * spec.rimLightStrength + pressAnim * 0.16f)
                .coerceIn(0.08f, 0.92f)
            val rimShadowAlpha = (if (isDark) 0.10f else 0.18f) * spec.rimLightStrength

            val rimBrush = Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = rimHighlightAlpha),
                    Color.White.copy(alpha = rimHighlightAlpha * 0.24f),
                    Color.White.copy(alpha = rimShadowAlpha * 0.5f),
                    Color.White.copy(alpha = rimHighlightAlpha * 0.34f)
                ),
                start = rimStart,
                end = rimEnd
            )
            val bgBrush = Brush.verticalGradient(
                colors = listOf(tintTop, tintMid, tintBot)
            )
            val centerTouch = if (touchPos == Offset.Zero) {
                Offset(size.width * 0.5f, size.height * 0.5f)
            } else {
                touchPos
            }

            onDrawWithContent {
                val brushToUse = if (agslShader != null && agslBrush != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val updated = runCatching {
                        val argb = animatedTint.toArgb()
                        val tr = ((argb ushr 16) and 0xFF) / 255f
                        val tg = ((argb ushr 8) and 0xFF) / 255f
                        val tb = (argb and 0xFF) / 255f
                        agslShader.setFloatUniform("uSize", size.width.coerceAtLeast(2f), size.height.coerceAtLeast(2f))
                        agslShader.setFloatUniform("uCornerRadius", radiusPx)
                        agslShader.setFloatUniform("uRefract", effectiveRefract)
                        agslShader.setFloatUniform("uDispersion", spec.dispersionStrength)
                        agslShader.setFloatUniform("uVibrancy", spec.vibrancy)
                        agslShader.setFloatUniform("uPress", pressAnim)
                        agslShader.setFloatUniform("uTouchPos", centerTouch.x, centerTouch.y)
                        agslShader.setFloatUniform("uTouchAmp", touchAmpAnim)
                        agslShader.setFloatUniform("uLightAngle", gravity.lightAngleRad)
                        agslShader.setFloatUniform("uTintColor", tr, tg, tb, animatedTint.alpha)
                        agslShader.setFloatUniform("uRimStrength", spec.rimLightStrength)
                        agslShader.setFloatUniform("uIsDark", if (isDark) 1f else 0f)
                        true
                    }.getOrDefault(false)
                    if (updated) agslBrush else null
                } else null

                if (brushToUse != null) {
                    drawRoundRect(
                        brush = brushToUse,
                        cornerRadius = CornerRadius(radiusPx, radiusPx)
                    )
                } else {
                    drawRoundRect(
                        brush = bgBrush,
                        cornerRadius = CornerRadius(radiusPx, radiusPx)
                    )
                    val bloomAlpha = (if (isDark) 0.10f else 0.24f) + touchAmpAnim * 0.14f
                    drawRoundRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = bloomAlpha.coerceIn(0f, 0.42f)),
                                Color.Transparent
                            ),
                            center = Offset(
                                x = (size.width * 0.5f) + (gravity.tiltX * size.width * 0.24f),
                                y = (size.height * 0.16f) + (touchAmpAnim * (centerTouch.y - size.height * 0.16f) * 0.5f)
                            ),
                            radius = (size.maxDimension * 0.72f).coerceAtLeast(32f)
                        ),
                        cornerRadius = CornerRadius(radiusPx, radiusPx)
                    )
                }

                // Crisp 2-lobe gravity-oriented specular glass rim bevel
                drawRoundRect(
                    brush = rimBrush,
                    cornerRadius = CornerRadius(radiusPx, radiusPx),
                    style = Stroke(width = 1.15.dp.toPx())
                )

                // Keep foreground typography & icons razor sharp over glass body
                drawContent()

                // Interactive radial touch specular ripple across glass top
                if (touchAmpAnim > 0.02f) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = (0.20f * touchAmpAnim).coerceIn(0f, 0.28f)),
                                Color.Transparent
                            ),
                            center = centerTouch,
                            radius = (size.maxDimension * 0.46f * (0.4f + 0.6f * touchAmpAnim)).coerceAtLeast(24f)
                        ),
                        center = centerTouch,
                        radius = (size.maxDimension * 0.46f).coerceAtLeast(24f),
                        blendMode = BlendMode.Plus
                    )
                }
            }
        }
}

@Composable
private fun resolveGlassTintColor(
    spec: LiquidGlassSpec,
    isDark: Boolean,
    enabled: Boolean
): Color {
    val scheme = MaterialTheme.colorScheme
    val alphaFactor = if (enabled) 1f else 0.45f
    val explicit = spec.tintColor
    if (explicit != null) {
        val targetAlpha = when (spec.variant) {
            GlassMaterialVariant.CLEAR -> 0.26f
            GlassMaterialVariant.SUBTLE -> 0.22f
            GlassMaterialVariant.REGULAR -> 0.54f
            GlassMaterialVariant.TINTED -> 0.78f
        }
        val effectiveAlpha = if (explicit.alpha < 0.99f) explicit.alpha else targetAlpha
        return explicit.copy(alpha = (effectiveAlpha * alphaFactor).coerceIn(0f, 1f))
    }
    return when (spec.variant) {
        GlassMaterialVariant.CLEAR -> if (isDark) {
            Color(0xFF1A202B).copy(alpha = 0.34f * alphaFactor)
        } else {
            Color.White.copy(alpha = 0.48f * alphaFactor)
        }
        GlassMaterialVariant.REGULAR -> if (isDark) {
            scheme.surfaceContainerHigh.copy(alpha = 0.72f * alphaFactor)
        } else {
            Color.White.copy(alpha = 0.78f * alphaFactor)
        }
        GlassMaterialVariant.TINTED -> scheme.primary.copy(alpha = 0.84f * alphaFactor)
        GlassMaterialVariant.SUBTLE -> if (isDark) {
            scheme.surfaceContainer.copy(alpha = 0.56f * alphaFactor)
        } else {
            scheme.surfaceContainerLow.copy(alpha = 0.70f * alphaFactor)
        }
    }
}

@Composable
fun LiquidGlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
    cornerRadius: Dp = 22.dp,
    variant: GlassMaterialVariant = GlassMaterialVariant.REGULAR,
    tintColor: Color? = null,
    darkBackdrop: Boolean? = null,
    useGravitySpecular: Boolean = true,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    hapticsEnabled: Boolean = true,
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable BoxScope.() -> Unit
) {
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    val clickModifier = if (onClick != null) {
        Modifier
            .kimoPressScale(interactionSource, pressedScale = 0.96f, enabled = enabled)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = ripple(bounded = true),
                onClick = {
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    onClick()
                }
            )
    } else Modifier

    Box(
        contentAlignment = contentAlignment,
        modifier = modifier
            .then(
                Modifier.kimoLiquidGlassSurface(
                    spec = LiquidGlassSpec(
                        variant = variant,
                        cornerRadius = cornerRadius,
                        tintColor = tintColor,
                        interactive = onClick != null,
                        useGravitySpecular = useGravitySpecular,
                        darkBackdrop = darkBackdrop
                    ),
                    shape = shape,
                    enabled = enabled,
                    interactionSource = if (onClick != null) interactionSource else null
                )
            )
            .then(clickModifier),
        content = content
    )
}

@Composable
fun LiquidGlassButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    enabled: Boolean = true,
    variant: GlassMaterialVariant = GlassMaterialVariant.TINTED,
    tintColor: Color? = null,
    contentColor: Color? = null,
    hapticsEnabled: Boolean = true,
    minHeight: Dp = 48.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = KimoSpacing.lg, vertical = KimoSpacing.sm),
    testTag: String = "liquid_glass_button"
) {
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    val scheme = MaterialTheme.colorScheme
    val fg = contentColor ?: when (variant) {
        GlassMaterialVariant.TINTED -> scheme.onPrimary
        else -> scheme.onSurface
    }
    val effectiveFg = if (enabled) fg else fg.copy(alpha = 0.42f)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .kimoPressScale(interactionSource, pressedScale = 0.955f, enabled = enabled)
            .defaultMinSize(minHeight = minHeight)
            .kimoLiquidGlassSurface(
                spec = LiquidGlassSpec(
                    variant = variant,
                    cornerRadius = 999.dp,
                    tintColor = tintColor ?: if (variant == GlassMaterialVariant.TINTED) scheme.primary else null,
                    interactive = true
                ),
                shape = CircleShape,
                enabled = enabled,
                interactionSource = interactionSource
            )
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = effectiveFg),
                onClick = {
                    if (variant == GlassMaterialVariant.TINTED) {
                        KimoHaptics.performPrimaryAction(view, hapticsEnabled)
                    } else {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                    }
                    onClick()
                }
            )
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(contentPadding),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = effectiveFg,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = effectiveFg,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun LiquidGlassChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    enabled: Boolean = true,
    darkChrome: Boolean = false,
    hapticsEnabled: Boolean = true,
    testTag: String = "liquid_glass_chip"
) {
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    val scheme = MaterialTheme.colorScheme
    val variant = if (selected) GlassMaterialVariant.TINTED else GlassMaterialVariant.REGULAR
    val tint = when {
        darkChrome && selected -> scheme.primary.copy(alpha = 0.44f)
        darkChrome -> Color(0xFF1C222D).copy(alpha = 0.56f)
        selected -> scheme.primary.copy(alpha = 0.22f)
        else -> scheme.surfaceContainerHigh.copy(alpha = 0.58f)
    }
    val fg = when {
        !enabled -> (if (darkChrome) Color.White else scheme.onSurfaceVariant).copy(alpha = 0.40f)
        darkChrome && selected -> Color.White
        darkChrome -> Color.White.copy(alpha = 0.84f)
        selected -> scheme.primary
        else -> scheme.onSurfaceVariant
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .kimoPressScale(interactionSource, pressedScale = 0.94f, enabled = enabled)
            .defaultMinSize(minHeight = KimoSpacing.minTouchTarget)
            .kimoLiquidGlassSurface(
                spec = LiquidGlassSpec(
                    variant = variant,
                    cornerRadius = 999.dp,
                    tintColor = tint,
                    darkBackdrop = darkChrome,
                    rimLightStrength = if (selected) 1.15f else 0.75f
                ),
                shape = CircleShape,
                enabled = enabled,
                interactionSource = interactionSource
            )
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = fg),
                onClick = {
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    onClick()
                }
            )
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = KimoSpacing.md, vertical = KimoSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = fg,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun LiquidGlassIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tintColor: Color? = null,
    contentTint: Color? = null,
    darkBackdrop: Boolean? = null,
    sizeDp: Dp = 44.dp,
    iconSize: Dp = 20.dp,
    hapticsEnabled: Boolean = true,
    testTag: String = "liquid_glass_icon_button"
) {
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    val fg = contentTint ?: MaterialTheme.colorScheme.onSurface
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .kimoPressScale(interactionSource, pressedScale = 0.90f, enabled = enabled)
            .minimumInteractiveComponentSize()
            .size(sizeDp)
            .kimoLiquidGlassSurface(
                spec = LiquidGlassSpec(
                    variant = GlassMaterialVariant.REGULAR,
                    cornerRadius = 999.dp,
                    tintColor = tintColor,
                    darkBackdrop = darkBackdrop
                ),
                shape = CircleShape,
                enabled = enabled,
                interactionSource = interactionSource
            )
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = fg),
                onClick = {
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    onClick()
                }
            )
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (enabled) fg else fg.copy(alpha = 0.38f),
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
fun LiquidGlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 22.dp,
    variant: GlassMaterialVariant = GlassMaterialVariant.SUBTLE,
    tintColor: Color? = null,
    darkBackdrop: Boolean? = null,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(KimoSpacing.md),
    content: @Composable ColumnScope.() -> Unit
) {
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    val clickMod = if (onClick != null) {
        Modifier
            .kimoPressScale(interactionSource, pressedScale = 0.975f)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true),
                onClick = {
                    KimoHaptics.performSnapTick(view, true)
                    onClick()
                }
            )
    } else Modifier

    Column(
        modifier = modifier
            .kimoLiquidGlassSurface(
                spec = LiquidGlassSpec(
                    variant = variant,
                    cornerRadius = cornerRadius,
                    tintColor = tintColor,
                    interactive = onClick != null,
                    darkBackdrop = darkBackdrop
                ),
                shape = RoundedCornerShape(cornerRadius),
                interactionSource = if (onClick != null) interactionSource else null
            )
            .then(clickMod)
            .padding(contentPadding),
        content = content
    )
}

package com.kimo.feature.camera.effects

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer

enum class GreenScreenBgType(val id: Int) {
    NONE(0),
    PHOTO(1),
    VIDEO(2)
}

/**
 * Lock-free live framing state for Edits-style Green Screen pinch-to-scale & drag-to-reposition.
 * Streams normalized foreground cutout scale and offset straight to [CameraLiveGlSurfaceProcessor]
 * at 60 FPS with zero CameraX rebinds.
 */
@Stable
class GreenScreenTransformState(
    initialScale: Float = 1.0f,
    initialOffsetX: Float = 0.0f,
    initialOffsetY: Float = 0.0f,
    initialLightWrap: Float = DEFAULT_LIGHT_WRAP
) {
    var fgScale by mutableFloatStateOf(initialScale.coerceIn(MIN_SCALE, MAX_SCALE))
    var fgOffsetX by mutableFloatStateOf(initialOffsetX.coerceIn(-MAX_OFFSET, MAX_OFFSET))
    var fgOffsetY by mutableFloatStateOf(initialOffsetY.coerceIn(-MAX_OFFSET, MAX_OFFSET))
    var lightWrap by mutableFloatStateOf(initialLightWrap.coerceIn(0f, 0.35f))
    var isTransforming by mutableStateOf(false)

    fun syncFromConfig(scale: Float, offsetX: Float, offsetY: Float) {
        if (!isTransforming) {
            fgScale = scale.coerceIn(MIN_SCALE, MAX_SCALE)
            fgOffsetX = offsetX.coerceIn(-MAX_OFFSET, MAX_OFFSET)
            fgOffsetY = offsetY.coerceIn(-MAX_OFFSET, MAX_OFFSET)
        }
    }

    fun applyGestureDelta(panXNorm: Float, panYNorm: Float, zoomFactor: Float) {
        fgScale = (fgScale * zoomFactor).coerceIn(MIN_SCALE, MAX_SCALE)
        fgOffsetX = (fgOffsetX + panXNorm).coerceIn(-MAX_OFFSET, MAX_OFFSET)
        fgOffsetY = (fgOffsetY + panYNorm).coerceIn(-MAX_OFFSET, MAX_OFFSET)
    }

    fun resetTransform() {
        fgScale = 1.0f
        fgOffsetX = 0.0f
        fgOffsetY = 0.0f
    }

    companion object {
        const val MIN_SCALE = 0.35f
        const val MAX_SCALE = 1.65f
        const val MAX_OFFSET = 0.48f
        const val DEFAULT_LIGHT_WRAP = 0.12f

        /**
         * Pure center-crop (aspect-fill) UV mapping matching the GLSL `aspectFillUv()` function.
         * Guarantees 16:9 photos/videos fill a 9:16 viewport cleanly with zero stretching.
         */
        fun computeAspectFillUv(
            u: Float,
            v: Float,
            targetAspect: Float,
            mediaAspect: Float
        ): Pair<Float, Float> {
            val safeTarget = targetAspect.coerceAtLeast(0.05f)
            val safeMedia = mediaAspect.coerceAtLeast(0.05f)
            var cx = u - 0.5f
            var cy = v - 0.5f
            if (safeMedia > safeTarget) {
                cx *= (safeTarget / safeMedia)
            } else {
                cy *= (safeMedia / safeTarget)
            }
            return (cx + 0.5f) to (cy + 0.5f)
        }
    }
}

/**
 * Transparent pinch-to-scale & drag-to-reposition overlay active ONLY when Green Screen is enabled,
 * leaving normal camera tap-to-focus and lens pinch-to-zoom completely untouched otherwise.
 */
@Composable
fun GreenScreenGestureLayer(
    active: Boolean,
    transformState: GreenScreenTransformState,
    onLiveTransform: (scale: Float, offsetX: Float, offsetY: Float) -> Unit,
    onCommitTransform: (scale: Float, offsetX: Float, offsetY: Float) -> Unit,
    modifier: Modifier = Modifier
) {
    if (!active) return

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(active) {
                detectTransformGestures { _, pan, zoom, _ ->
                    if (size.width <= 0 || size.height <= 0) return@detectTransformGestures
                    transformState.isTransforming = true
                    val dx = pan.x / size.width.toFloat()
                    // Screen coordinates are top-down (same convention as GreenScreenConfig.subjectOffsetY)
                    val dy = pan.y / size.height.toFloat()
                    transformState.applyGestureDelta(dx, dy, zoom)
                    onLiveTransform(
                        transformState.fgScale,
                        transformState.fgOffsetX,
                        transformState.fgOffsetY
                    )
                    onCommitTransform(
                        transformState.fgScale,
                        transformState.fgOffsetX,
                        transformState.fgOffsetY
                    )
                    transformState.isTransforming = false
                }
            }
            .testTag("camera_greenscreen_gesture_layer")
    )
}

/**
 * Hardware-accelerated looping ExoPlayer video backdrop controller wired directly into
 * [CameraLiveGlSurfaceProcessor]'s secondary `GL_TEXTURE_EXTERNAL_OES` texture.
 *
 * Calls [syncForRecordingStart] right when CameraX VideoCapture begins recording so reaction
 * videos restart cleanly from 0 ms in sync with the creator's capture.
 */
class GreenScreenBgController(
    private val context: Context,
    private val glProcessor: CameraLiveGlSurfaceProcessor
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var exoPlayer: ExoPlayer? = null
    private var activeUri: Uri? = null
    private var released = false

    @Volatile
    var bgVideoAspect: Float = 9f / 16f
        private set

    fun startVideoBackdrop(uri: Uri, muteAudio: Boolean = true) {
        if (released) return
        if (activeUri == uri && exoPlayer != null) {
            exoPlayer?.volume = if (muteAudio) 0f else 1f
            exoPlayer?.playWhenReady = true
            return
        }
        activeUri = uri
        val player = exoPlayer ?: ExoPlayer.Builder(context).build().also { p ->
            p.repeatMode = Player.REPEAT_MODE_ALL
            p.addListener(object : Player.Listener {
                override fun onVideoSizeChanged(videoSize: VideoSize) {
                    if (videoSize.width > 0 && videoSize.height > 0) {
                        val ratio = (videoSize.width * videoSize.pixelWidthHeightRatio) / videoSize.height.toFloat()
                        bgVideoAspect = ratio.coerceIn(0.25f, 4.0f)
                        glProcessor.setGreenScreenVideoAspect(bgVideoAspect)
                    }
                }
            })
            exoPlayer = p
        }
        player.volume = if (muteAudio) 0f else 1f
        player.setMediaItem(MediaItem.fromUri(uri))
        player.playWhenReady = true

        glProcessor.acquireGreenScreenVideoSurface { surface ->
            mainHandler.post {
                if (!released && surface != null && surface.isValid && exoPlayer === player) {
                    runCatching {
                        player.setVideoSurface(surface)
                        player.prepare()
                        player.play()
                    }
                }
            }
        }
    }

    /** Restarts the looping background video from frame 0 the instant VideoCapture begins. */
    fun syncForRecordingStart() {
        mainHandler.post {
            exoPlayer?.let { p ->
                runCatching {
                    p.seekTo(0L)
                    p.play()
                }
            }
        }
    }

    fun stopVideoBackdrop() {
        activeUri = null
        glProcessor.clearGreenScreenVideoBackdrop()
        exoPlayer?.let { p ->
            runCatching {
                p.pause()
                p.clearMediaItems()
            }
        }
    }

    fun release() {
        released = true
        activeUri = null
        glProcessor.clearGreenScreenVideoBackdrop()
        val p = exoPlayer
        exoPlayer = null
        if (p != null) {
            runCatching {
                p.clearVideoSurface()
                p.release()
            }
        }
    }
}

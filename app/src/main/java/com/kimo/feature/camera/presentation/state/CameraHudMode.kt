package com.kimo.feature.camera.presentation.state

import com.kimo.feature.camera.domain.model.CameraTool
import com.kimo.feature.camera.domain.model.CameraUiState
import com.kimo.feature.camera.domain.model.RecordingPhase

/**
 * Single-source-of-truth sealed state machine for Camera Studio overlays & HUD modes.
 *
 * Eliminates conflicting boolean checks across top bars, tool rails, viewfinder gesture layers,
 * bottom docks, and back-button handling.
 */
sealed interface CameraHudMode {
    data object Idle : CameraHudMode
    data object Recording : CameraHudMode
    data object StylesFilter : CameraHudMode
    data object LutStrip : CameraHudMode
    data object FramesDeck : CameraHudMode
    data object EffectsSwipe : CameraHudMode
    data object Retouch : CameraHudMode
    data object ToolsWindow : CameraHudMode
    data object MusicDrawer : CameraHudMode
    data class ToolSheet(val tool: CameraTool) : CameraHudMode

    val isFullScreenLookHud: Boolean
        get() = this is StylesFilter || this is LutStrip || this is FramesDeck || this is EffectsSwipe || this is Retouch

    val hidesLeftToolRail: Boolean
        get() = this is Recording || isFullScreenLookHud

    val hidesTopBar: Boolean
        get() = isFullScreenLookHud

    val usesCompactShutterOnly: Boolean
        get() = isFullScreenLookHud

    val supportsBackDismiss: Boolean
        get() = isFullScreenLookHud || this is ToolsWindow || this is ToolSheet || this is MusicDrawer

    val shouldSampleLiveTiles: Boolean
        get() = this is StylesFilter || this is LutStrip || this is FramesDeck || this is EffectsSwipe

    val allowsGreenScreenGestures: Boolean
        get() = !isFullScreenLookHud

    val activeSheetToolOrNull: CameraTool?
        get() = (this as? ToolSheet)?.tool

    companion object {
        fun resolve(
            state: CameraUiState,
            showNothingLutStrip: Boolean
        ): CameraHudMode {
            val isCapturing = state.recordingPhase == RecordingPhase.RECORDING ||
                state.recordingPhase == RecordingPhase.PAUSED
            if (isCapturing) return Recording

            return when (state.activeTool) {
                CameraTool.FILTERS -> if (showNothingLutStrip) LutStrip else StylesFilter
                CameraTool.FRAMES -> FramesDeck
                CameraTool.EFFECTS -> EffectsSwipe
                CameraTool.RETOUCH -> Retouch
                CameraTool.MUSIC -> MusicDrawer
                CameraTool.TELEPROMPTER, null -> if (state.showSettingsSheet) ToolsWindow else Idle
                else -> ToolSheet(state.activeTool)
            }
        }
    }
}

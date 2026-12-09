package com.kimo.feature.camera.presentation.controller

import com.kimo.feature.camera.domain.model.CameraCapabilities
import com.kimo.feature.camera.domain.model.CameraCaptureMode
import com.kimo.feature.camera.domain.model.CameraColorMode
import com.kimo.feature.camera.domain.model.CameraQualityConfig
import com.kimo.feature.camera.domain.model.CameraResolution
import com.kimo.feature.camera.domain.model.CameraTool
import com.kimo.feature.camera.domain.model.CameraUiState
import com.kimo.feature.camera.domain.model.RecordingPhase
import com.kimo.feature.camera.presentation.components.visibleRailToolsForMode

/**
 * Pure, independently testable sub-controller owning Camera capture mode transitions,
 * hardware capability clamping, Slow-Mo FPS selection, resolution/FPS cycling, and Horizon Lock.
 */
class CameraCaptureSettingsController {

    data class CaptureModeResult(
        val nextState: CameraUiState,
        val hardwareZoomToApply: Float? = null
    )

    /**
     * Clamps current quality settings against newly observed hardware [capabilities] while
     * preserving valid Slow-Mo FPS selections (including 120/240 FPS high-speed options).
     */
    fun applyCapabilities(
        current: CameraUiState,
        capabilities: CameraCapabilities
    ): CameraUiState {
        val clampedRes = if (current.quality.resolution in capabilities.supportedResolutions) {
            current.quality.resolution
        } else {
            capabilities.supportedResolutions.lastOrNull() ?: CameraResolution.FHD_1080P
        }

        val slowOptions = capabilities.slowMoFpsOptions
        val clampedSlowTarget = if (current.slowMoTargetFps in slowOptions) {
            current.slowMoTargetFps
        } else {
            slowOptions.lastOrNull() ?: 60
        }

        val clampedFps = if (current.captureMode == CameraCaptureMode.SLOW_MO) {
            clampedSlowTarget
        } else if (current.quality.fps in capabilities.supportedFps) {
            current.quality.fps
        } else {
            capabilities.supportedFps.firstOrNull { it == 30 } ?: capabilities.supportedFps.firstOrNull() ?: 30
        }

        val clampedColor = if (current.quality.colorMode == CameraColorMode.HDR && !capabilities.supportsHdr) {
            CameraColorMode.SDR
        } else {
            current.quality.colorMode
        }

        return current.copy(
            capabilities = capabilities,
            slowMoTargetFps = clampedSlowTarget,
            quality = current.quality.copy(
                resolution = clampedRes,
                fps = clampedFps,
                colorMode = clampedColor
            )
        )
    }

    /**
     * Selects a Slow-Mo FPS option (`30`, `60`, `120`, `240`) from [CameraCapabilities.slowMoFpsOptions]
     * without mutating Video mode's speed multiplier or getting clobbered on CameraX rebind.
     */
    fun selectSlowMoFps(
        current: CameraUiState,
        targetFps: Int
    ): CameraUiState {
        if (current.recordingPhase != RecordingPhase.IDLE) return current
        val options = current.capabilities.slowMoFpsOptions
        val resolvedFps = when {
            targetFps in options -> targetFps
            else -> options.minByOrNull { kotlin.math.abs(it - targetFps) } ?: targetFps.coerceIn(30, 240)
        }
        return current.copy(
            slowMoTargetFps = resolvedFps,
            quality = current.quality.copy(fps = resolvedFps),
            statusBanner = "Slow-Mo • $resolvedFps FPS"
        )
    }

    /**
     * Pure capture-mode transition handling Action snapshot/restore, Slow-Mo FPS activation,
     * tool rail sanitization, and standard FPS restoration when leaving Slow-Mo.
     */
    fun transitionCaptureMode(
        current: CameraUiState,
        mode: CameraCaptureMode
    ): CaptureModeResult {
        if (current.recordingPhase != RecordingPhase.IDLE) {
            return CaptureModeResult(current)
        }
        val caps = current.capabilities
        val allowedTools = visibleRailToolsForMode(mode) + CameraTool.EFFECTS
        val sanitizedActiveTool = current.activeTool?.takeIf { it in allowedTools }
        val keepTeleprompter = (mode == CameraCaptureMode.VIDEO || mode == CameraCaptureMode.ACTION) && current.teleprompter.visible

        val leavingAction = current.captureMode == CameraCaptureMode.ACTION && mode != CameraCaptureMode.ACTION
        val restoredBaseQuality = if (leavingAction && current.preActionQualitySnapshot != null) {
            current.preActionQualitySnapshot
        } else {
            current.quality
        }
        val restoredBaseZoom = if (leavingAction && current.preActionZoomSnapshot != null) {
            current.preActionZoomSnapshot.coerceIn(caps.minZoomRatio, caps.maxZoomRatio)
        } else {
            current.zoomRatio
        }
        val clearedActionSnapshotQuality = if (leavingAction) null else current.preActionQualitySnapshot
        val clearedActionSnapshotZoom = if (leavingAction) null else current.preActionZoomSnapshot
        val zoomToRestore = if (leavingAction && current.preActionZoomSnapshot != null) restoredBaseZoom else null

        val restoredStandardFps = if (current.captureMode == CameraCaptureMode.SLOW_MO && restoredBaseQuality.fps !in caps.supportedFps) {
            if (60 in caps.supportedFps) 60 else 30
        } else {
            restoredBaseQuality.fps
        }

        val rawResult = when (mode) {
            CameraCaptureMode.SLOW_MO -> {
                val slowOptions = caps.slowMoFpsOptions
                val slowFps = if (current.slowMoTargetFps in slowOptions) {
                    current.slowMoTargetFps
                } else {
                    slowOptions.lastOrNull() ?: 60
                }
                CaptureModeResult(
                    nextState = current.copy(
                        captureMode = mode,
                        activeTool = sanitizedActiveTool,
                        teleprompter = current.teleprompter.copy(visible = false),
                        slowMoTargetFps = slowFps,
                        quality = restoredBaseQuality.copy(fps = slowFps),
                        zoomRatio = restoredBaseZoom,
                        preActionQualitySnapshot = clearedActionSnapshotQuality,
                        preActionZoomSnapshot = clearedActionSnapshotZoom,
                        statusBanner = "Slow-Mo • $slowFps FPS"
                    ),
                    hardwareZoomToApply = zoomToRestore
                )
            }
            CameraCaptureMode.VIDEO -> CaptureModeResult(
                nextState = current.copy(
                    captureMode = mode,
                    activeTool = sanitizedActiveTool,
                    teleprompter = current.teleprompter.copy(visible = keepTeleprompter),
                    quality = restoredBaseQuality.copy(fps = restoredStandardFps),
                    zoomRatio = restoredBaseZoom,
                    preActionQualitySnapshot = clearedActionSnapshotQuality,
                    preActionZoomSnapshot = clearedActionSnapshotZoom
                ),
                hardwareZoomToApply = zoomToRestore
            )
            CameraCaptureMode.PHOTO -> CaptureModeResult(
                nextState = current.copy(
                    captureMode = mode,
                    activeTool = sanitizedActiveTool,
                    teleprompter = current.teleprompter.copy(visible = false),
                    quality = restoredBaseQuality.copy(fps = restoredStandardFps),
                    zoomRatio = restoredBaseZoom,
                    preActionQualitySnapshot = clearedActionSnapshotQuality,
                    preActionZoomSnapshot = clearedActionSnapshotZoom
                ),
                hardwareZoomToApply = zoomToRestore
            )
            CameraCaptureMode.PORTRAIT -> CaptureModeResult(
                nextState = current.copy(
                    captureMode = mode,
                    activeTool = sanitizedActiveTool,
                    teleprompter = current.teleprompter.copy(visible = false),
                    showDepthMapOverlay = false,
                    quality = restoredBaseQuality.copy(fps = restoredStandardFps),
                    zoomRatio = restoredBaseZoom,
                    preActionQualitySnapshot = clearedActionSnapshotQuality,
                    preActionZoomSnapshot = clearedActionSnapshotZoom,
                    statusBanner = if (caps.supportsBokehExtension) "Portrait • Hardware Bokeh DSLR" else "Portrait • DSLR"
                ),
                hardwareZoomToApply = zoomToRestore
            )
            CameraCaptureMode.STUDIO -> CaptureModeResult(
                nextState = current.copy(
                    captureMode = mode,
                    activeTool = sanitizedActiveTool,
                    teleprompter = current.teleprompter.copy(visible = false),
                    quality = restoredBaseQuality.copy(fps = restoredStandardFps),
                    zoomRatio = restoredBaseZoom,
                    preActionQualitySnapshot = clearedActionSnapshotQuality,
                    preActionZoomSnapshot = clearedActionSnapshotZoom,
                    statusBanner = "Studio • ${current.studioPortraitMode.label}"
                ),
                hardwareZoomToApply = zoomToRestore
            )
            CameraCaptureMode.ACTION -> {
                val snapshotQuality = current.preActionQualitySnapshot ?: restoredBaseQuality
                val snapshotZoom = current.preActionZoomSnapshot ?: restoredBaseZoom
                val actionFps = when {
                    60 in caps.supportedFps -> 60
                    caps.supportedFps.isNotEmpty() -> caps.supportedFps.max()
                    else -> 30
                }
                val actionResolution = when {
                    CameraResolution.QHD_1440P in caps.supportedResolutions -> CameraResolution.QHD_1440P
                    CameraResolution.FHD_1080P in caps.supportedResolutions -> CameraResolution.FHD_1080P
                    else -> snapshotQuality.resolution
                }
                val actionZoom = if (caps.minZoomRatio < 0.9f) {
                    caps.minZoomRatio
                } else {
                    1.0f.coerceIn(caps.minZoomRatio, caps.maxZoomRatio)
                }
                CaptureModeResult(
                    nextState = current.copy(
                        captureMode = mode,
                        activeTool = sanitizedActiveTool,
                        teleprompter = current.teleprompter.copy(visible = keepTeleprompter),
                        preActionQualitySnapshot = snapshotQuality,
                        preActionZoomSnapshot = snapshotZoom,
                        zoomRatio = actionZoom,
                        quality = snapshotQuality.copy(
                            resolution = actionResolution,
                            fps = actionFps,
                            videoStabilizationEnabled = true,
                            horizontalLockEnabled = true
                        ),
                        statusBanner = "Action • Steady $actionFps FPS • H-Lock"
                    ),
                    hardwareZoomToApply = actionZoom
                )
            }
            CameraCaptureMode.DUAL -> CaptureModeResult(
                nextState = current.copy(
                    captureMode = mode,
                    activeTool = sanitizedActiveTool,
                    teleprompter = current.teleprompter.copy(visible = false),
                    quality = restoredBaseQuality.copy(fps = restoredStandardFps),
                    zoomRatio = restoredBaseZoom,
                    preActionQualitySnapshot = clearedActionSnapshotQuality,
                    preActionZoomSnapshot = clearedActionSnapshotZoom,
                    statusBanner = "Dual Panel • ${current.multiPanel.layout.label}"
                ),
                hardwareZoomToApply = zoomToRestore
            )
            CameraCaptureMode.PRO -> CaptureModeResult(
                nextState = current.copy(
                    captureMode = mode,
                    activeTool = sanitizedActiveTool,
                    teleprompter = current.teleprompter.copy(visible = current.teleprompter.visible && current.manualPro.proSubModeVideo),
                    quality = restoredBaseQuality.copy(fps = restoredStandardFps),
                    zoomRatio = restoredBaseZoom,
                    preActionQualitySnapshot = clearedActionSnapshotQuality,
                    preActionZoomSnapshot = clearedActionSnapshotZoom,
                    statusBanner = if (current.manualPro.proSubModeVideo) "Pro Video • Manual" else "Pro Photo • Manual"
                ),
                hardwareZoomToApply = zoomToRestore
            )
        }
        val sanitizedNext = com.kimo.feature.camera.domain.model.CameraConflictGuard.sanitizeOnModeTransition(rawResult.nextState)
        val isolatedNext = sanitizedNext.copy(
            dualCameraMode = if (mode == CameraCaptureMode.DUAL) sanitizedNext.dualCameraMode else com.kimo.feature.camera.domain.model.DualCameraMode.OFF,
            isDualHardwareConcurrentActive = if (mode == CameraCaptureMode.DUAL) sanitizedNext.isDualHardwareConcurrentActive else false,
            multiPanel = if (mode == CameraCaptureMode.DUAL) {
                sanitizedNext.multiPanel
            } else {
                sanitizedNext.multiPanel.copy(sequentialCaptureEnabled = false)
            },
            showDepthMapOverlay = if (mode.isPortraitOrStudio) sanitizedNext.showDepthMapOverlay else false
        )
        return rawResult.copy(nextState = isolatedNext)
    }

    fun nextCycledResolution(current: CameraUiState): CameraResolution? {
        val supported = current.capabilities.supportedResolutions
        if (supported.isEmpty()) return null
        val idx = supported.indexOf(current.quality.resolution)
        return supported[(idx + 1) % supported.size]
    }

    fun nextCycledFps(current: CameraUiState): Int {
        val supported = if (current.captureMode == CameraCaptureMode.SLOW_MO) {
            current.capabilities.slowMoFpsOptions
        } else {
            current.capabilities.supportedFps.ifEmpty { listOf(30, 60) }
        }
        val activeFps = if (current.captureMode == CameraCaptureMode.SLOW_MO) {
            current.slowMoTargetFps
        } else {
            current.quality.fps
        }
        val idx = supported.indexOf(activeFps)
        return supported[(idx + 1) % supported.size]
    }

    fun toggleHorizontalLockQuality(quality: CameraQualityConfig): CameraQualityConfig {
        val nextEnabled = !quality.horizontalLockEnabled
        return quality.copy(
            horizontalLockEnabled = nextEnabled,
            videoStabilizationEnabled = if (nextEnabled) true else quality.videoStabilizationEnabled
        )
    }
}

package com.kimo.feature.camera.domain.model

/**
 * Deterministic conflict resolution engine for live Camera pipelines & capture mode transitions.
 * Prevents mutually incompatible LUTs, filters, effects, green-screen segmentation, Night Boost,
 * and stabilization pipelines from colliding silently or stalling frame rates.
 */
object CameraConflictGuard {

    data class LookConflictResult(
        val nextState: CameraUiState,
        val clearNothingLutSlot: Boolean = false,
        val bannerMessage: String? = null
    )

    fun resolveSelectFilter(
        current: CameraUiState,
        filterId: String,
        activeNothingLutSlot: Int
    ): LookConflictResult {
        val isApplyingFilter = filterId != CameraFilterCatalog.NONE.id
        val presetName = CameraFilterCatalog.byId(filterId).name
        val hadLut = activeNothingLutSlot > 0
        val clearLut = isApplyingFilter && hadLut
        val banner = when {
            clearLut -> "Switched from 3D LUT to $presetName"
            else -> current.statusBanner
        }
        return LookConflictResult(
            nextState = current.copy(
                activeFilterId = filterId,
                statusBanner = banner
            ),
            clearNothingLutSlot = clearLut,
            bannerMessage = banner
        )
    }

    fun resolveSelectNothingLutSlot(
        current: CameraUiState,
        slot: Int
    ): LookConflictResult {
        if (slot <= 0) {
            return LookConflictResult(nextState = current)
        }
        val hadFilter = current.activeFilterId != CameraFilterCatalog.NONE.id
        val hadTonePad = current.photographicStyle.tone != 0f || current.photographicStyle.color != 0f
        if (!hadFilter && !hadTonePad) {
            return LookConflictResult(nextState = current)
        }
        val banner = "3D LUT active • Photographic filter reset"
        return LookConflictResult(
            nextState = current.copy(
                activeFilterId = CameraFilterCatalog.NONE.id,
                photographicStyle = PhotographicStylePadConfig(),
                statusBanner = banner
            ),
            bannerMessage = banner
        )
    }

    fun resolveSelectEffect(
        current: CameraUiState,
        kind: CameraEffectKind
    ): CameraUiState {
        if (kind == CameraEffectKind.BG_BLUR &&
            (current.captureMode == CameraCaptureMode.ACTION || current.captureMode == CameraCaptureMode.DUAL)
        ) {
            return current.copy(
                activeEffect = CameraEffectSpec(),
                statusBanner = "Background Blur paused in ${current.captureMode.label} mode"
            )
        }

        val disablesGreenScreen = (kind == CameraEffectKind.BG_BLUR || kind == CameraEffectKind.STUDIO_FRAME) &&
            current.greenScreen.enabled
        val nextGreenScreen = if (disablesGreenScreen) {
            current.greenScreen.copy(enabled = false)
        } else {
            current.greenScreen
        }

        val nextEffect = CameraEffectSpec(
            id = kind.name.lowercase(),
            kind = kind,
            enabled = kind != CameraEffectKind.NONE,
            intensity = if (current.activeEffect.kind == kind) current.activeEffect.intensity else 0.55f
        )

        val banner = when {
            disablesGreenScreen -> "Green Screen paused for ${kind.label}"
            else -> current.statusBanner
        }
        return current.copy(
            activeEffect = nextEffect,
            greenScreen = nextGreenScreen,
            statusBanner = banner
        )
    }

    fun resolveUpdateGreenScreen(
        current: CameraUiState,
        updatedGreenScreen: GreenScreenConfig
    ): CameraUiState {
        if (!updatedGreenScreen.enabled) {
            return current.copy(greenScreen = updatedGreenScreen)
        }
        if (current.captureMode == CameraCaptureMode.ACTION ||
            current.captureMode == CameraCaptureMode.DUAL ||
            current.captureMode == CameraCaptureMode.SLOW_MO
        ) {
            return current.copy(
                greenScreen = updatedGreenScreen.copy(enabled = false),
                statusBanner = "Green Screen unavailable in ${current.captureMode.label} mode"
            )
        }
        val conflictingEffect = current.activeEffect.enabled &&
            (current.activeEffect.kind == CameraEffectKind.BG_BLUR ||
                current.activeEffect.kind == CameraEffectKind.STUDIO_FRAME)
        val nextEffect = if (conflictingEffect) CameraEffectSpec() else current.activeEffect
        val banner = if (conflictingEffect) {
            "Green Screen enabled • Conflicting blur effect off"
        } else {
            current.statusBanner
        }
        return current.copy(
            greenScreen = updatedGreenScreen,
            activeEffect = nextEffect,
            statusBanner = banner
        )
    }

    fun sanitizeOnModeTransition(
        nextState: CameraUiState
    ): CameraUiState {
        return when (nextState.captureMode) {
            CameraCaptureMode.ACTION -> {
                val clearedGs = nextState.greenScreen.enabled
                val clearedBlur = nextState.activeEffect.enabled && nextState.activeEffect.kind == CameraEffectKind.BG_BLUR
                if (!clearedGs && !clearedBlur) {
                    nextState
                } else {
                    nextState.copy(
                        greenScreen = nextState.greenScreen.copy(enabled = false),
                        activeEffect = if (clearedBlur) CameraEffectSpec() else nextState.activeEffect,
                        statusBanner = "Action Mode • Paused cutout blur for steady FPS"
                    )
                }
            }
            CameraCaptureMode.DUAL -> {
                val clearedGs = nextState.greenScreen.enabled
                val clearedBlur = nextState.activeEffect.enabled && nextState.activeEffect.kind == CameraEffectKind.BG_BLUR
                if (!clearedGs && !clearedBlur) {
                    nextState
                } else {
                    nextState.copy(
                        greenScreen = nextState.greenScreen.copy(enabled = false),
                        activeEffect = if (clearedBlur) CameraEffectSpec() else nextState.activeEffect,
                        statusBanner = "Dual Panel • Conflicting cutout paused"
                    )
                }
            }
            CameraCaptureMode.SLOW_MO -> {
                val turnOffNightBoost = nextState.nightBoostEnabled && nextState.slowMoTargetFps >= 120
                val clearedGs = nextState.greenScreen.enabled
                if (!turnOffNightBoost && !clearedGs) {
                    nextState
                } else {
                    nextState.copy(
                        nightBoostEnabled = if (turnOffNightBoost) false else nextState.nightBoostEnabled,
                        greenScreen = nextState.greenScreen.copy(enabled = false),
                        statusBanner = if (turnOffNightBoost) {
                            "Slow-Mo ${nextState.slowMoTargetFps}fps • Night Boost off"
                        } else {
                            nextState.statusBanner
                        }
                    )
                }
            }
            else -> nextState
        }
    }
}

package com.kimo.feature.camera.domain.model

import com.kimo.core.model.ColorGradeSpec
import com.kimo.design.components.combineCameraLookGradeSpec
import com.kimo.feature.camera.effects.LiveCameraRenderParams

/**
 * Shared render-graph look recipe consumed by the live Camera GPU shader, photo/video capture,
 * and post-capture editor handoff so live viewfinder and recorded output stay 1:1.
 */
data class CameraLookRecipe(
    val captureMode: CameraCaptureMode = CameraCaptureMode.VIDEO,
    val activeFilter: CameraFilterPreset = CameraFilterCatalog.NONE,
    val filterIntensity: Float = 0.85f,
    val photographicStyle: PhotographicStylePadConfig = PhotographicStylePadConfig(),
    val lutAtlasSlot: Int = 0,
    val lutAtlasIntensity: Float = 1f,
    val retouch: RetouchConfig = RetouchConfig(),
    val activeEffect: CameraEffectSpec = CameraEffectSpec(),
    val studioPortraitMode: StudioPortraitMode = StudioPortraitMode.NATURAL,
    val studioBlurIntensity: Float = 0.55f,
    val studioCutoutBackdropHex: Long = 0xFF1A2436L,
    val studioStageWhiteBackdrop: Boolean = false,
    val greenScreen: GreenScreenConfig = GreenScreenConfig(),
    val nightBoostEnabled: Boolean = false,
    val activeArLens: CameraArLensPreset = CameraArLensPreset.NONE
) {
    /**
     * Merges Filter + Retouch + Effect + Studio Portrait color grading into one ColorGradeSpec.
     */
    fun resolveEffectiveColorGradeSpec(): ColorGradeSpec? {
        val base = combineCameraLookGradeSpec(
            filter = activeFilter,
            filterIntensity = filterIntensity,
            retouch = retouch,
            effect = activeEffect
        )
        if (!captureMode.isPortraitOrStudio) return base

        val sp = studioPortraitMode
        if (sp == StudioPortraitMode.NATURAL && base == null) return null

        val b = base ?: ColorGradeSpec(enabled = true)
        return b.copy(
            enabled = true,
            saturation = if (sp.monochrome) -1f else b.saturation,
            contrast = (b.contrast + sp.contrastBoost).coerceIn(-0.6f, 0.9f),
            exposure = (b.exposure + if (sp.highKey) 0.14f else 0f).coerceIn(-1.2f, 1.2f),
            temperature = (b.temperature + sp.warmth).coerceIn(-0.8f, 0.8f)
        )
    }

    /**
     * Builds the single-pass OpenGL ES render parameter snapshot from this recipe.
     */
    fun toLiveRenderParams(useNeuralPersonCutout: Boolean): LiveCameraRenderParams {
        return LiveCameraRenderParams.fromCameraState(
            activeGrade = resolveEffectiveColorGradeSpec(),
            activeFilter = activeFilter,
            filterIntensity = filterIntensity,
            photographicStyle = photographicStyle,
            retouch = retouch,
            activeEffect = activeEffect,
            captureMode = captureMode,
            studioPortraitMode = studioPortraitMode,
            studioBlurIntensity = studioBlurIntensity,
            studioCutoutBackdropHex = studioCutoutBackdropHex,
            studioStageWhiteBackdrop = studioStageWhiteBackdrop,
            greenScreen = greenScreen,
            useNeuralPersonCutout = useNeuralPersonCutout,
            nightBoostEnabled = nightBoostEnabled,
            activeArLens = activeArLens
        )
    }

    companion object {
        fun fromUiState(
            state: CameraUiState,
            lutAtlasSlot: Int = 0,
            lutAtlasIntensity: Float = 1f
        ): CameraLookRecipe = CameraLookRecipe(
            captureMode = state.captureMode,
            activeFilter = state.activeFilter,
            filterIntensity = state.filterIntensity,
            photographicStyle = state.photographicStyle,
            lutAtlasSlot = lutAtlasSlot,
            lutAtlasIntensity = lutAtlasIntensity,
            retouch = state.retouch,
            activeEffect = state.activeEffect,
            studioPortraitMode = state.studioPortraitMode,
            studioBlurIntensity = state.studioBlurIntensity,
            studioCutoutBackdropHex = state.studioCutoutBackdropHex,
            studioStageWhiteBackdrop = state.studioStageWhiteBackdrop,
            greenScreen = state.greenScreen,
            nightBoostEnabled = state.nightBoostEnabled,
            activeArLens = state.activeArLens
        )
    }
}

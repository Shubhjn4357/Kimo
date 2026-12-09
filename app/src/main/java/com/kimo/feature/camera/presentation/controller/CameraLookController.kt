package com.kimo.feature.camera.presentation.controller

import android.content.Context
import android.net.Uri
import com.kimo.feature.camera.domain.model.CameraEffectKind
import com.kimo.feature.camera.domain.model.CameraEffectSpec
import com.kimo.feature.camera.domain.model.CameraFilterCatalog
import com.kimo.feature.camera.domain.model.CameraUiState
import com.kimo.feature.camera.domain.model.PhotographicStylePadConfig
import com.kimo.feature.camera.domain.model.RetouchConfig
import com.kimo.feature.camera.effects.CameraLiveGlSurfaceProcessor
import com.kimo.feature.camera.effects.CubeLutAtlas
import com.kimo.feature.camera.effects.GreenScreenTransformState
import com.kimo.feature.camera.effects.NothingFilterPreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

/**
 * Focused sub-controller owning live camera look state (Filters, 2D Photographic Styles,
 * Nothing `.cube` 3D LUT Atlas, Retouch, Effects, and Green Screen framing transforms)
 * synchronized with [CameraLiveGlSurfaceProcessor].
 */
class CameraLookController(
    private val uiState: MutableStateFlow<CameraUiState>,
    private val glProcessorProvider: () -> CameraLiveGlSurfaceProcessor
) {
    private val _nothingLutPresets = MutableStateFlow(CubeLutAtlas.BUILT_IN_PRESETS)
    val nothingLutPresets: StateFlow<List<NothingFilterPreset>> = _nothingLutPresets.asStateFlow()

    private val _activeNothingLutSlot = MutableStateFlow(0)
    val activeNothingLutSlot: StateFlow<Int> = _activeNothingLutSlot.asStateFlow()

    private val _nothingLutIntensity = MutableStateFlow(1f)
    val nothingLutIntensity: StateFlow<Float> = _nothingLutIntensity.asStateFlow()

    fun selectFilter(filterId: String) {
        val currentLutSlot = _activeNothingLutSlot.value
        val result = com.kimo.feature.camera.domain.model.CameraConflictGuard.resolveSelectFilter(
            current = uiState.value,
            filterId = filterId,
            activeNothingLutSlot = currentLutSlot
        )
        if (result.clearNothingLutSlot) {
            _activeNothingLutSlot.value = 0
            glProcessorProvider().setActiveLutAtlasSlot(0, 1f)
        }
        uiState.value = result.nextState
    }

    fun setFilterIntensity(intensity: Float) {
        val clamped = intensity.coerceIn(0f, 1f)
        glProcessorProvider().updateStylePalette(clamped)
        uiState.update { it.copy(filterIntensity = clamped) }
    }

    fun updatePhotographicStyle(
        tone: Float = uiState.value.photographicStyle.tone,
        color: Float = uiState.value.photographicStyle.color,
        skinProtection: Float = uiState.value.photographicStyle.skinProtection
    ) {
        uiState.update {
            it.copy(
                photographicStyle = PhotographicStylePadConfig(
                    tone = tone.coerceIn(-1f, 1f),
                    color = color.coerceIn(-1f, 1f),
                    skinProtection = skinProtection.coerceIn(0f, 1f)
                )
            )
        }
    }

    fun resetPhotographicStyle() {
        glProcessorProvider().updateStyleUniforms(0f, 0f, 0.8f)
        uiState.update { it.copy(photographicStyle = PhotographicStylePadConfig()) }
    }

    fun resetFilter() {
        _activeNothingLutSlot.value = 0
        _nothingLutIntensity.value = 1f
        val gl = glProcessorProvider()
        gl.setActiveLutAtlasSlot(0, 1f)
        gl.updateColorMatrixUniforms(null)
        gl.updateStyleUniforms(0f, 0f, 0.8f)
        gl.updateStylePalette(0.85f)
        uiState.update {
            it.copy(
                activeFilterId = CameraFilterCatalog.NONE.id,
                filterIntensity = 0.85f,
                photographicStyle = PhotographicStylePadConfig()
            )
        }
    }

    fun selectNothingLutSlot(slot: Int) {
        val gl = glProcessorProvider()
        val clamped = slot.coerceIn(0, gl.cubeLutAtlas.maxSlots - 1)
        _activeNothingLutSlot.value = clamped
        gl.setActiveLutAtlasSlot(clamped, _nothingLutIntensity.value)
        if (clamped > 0) {
            val resolved = com.kimo.feature.camera.domain.model.CameraConflictGuard.resolveSelectNothingLutSlot(
                current = uiState.value,
                slot = clamped
            )
            if (resolved.nextState != uiState.value) {
                gl.updateColorMatrixUniforms(null)
                gl.updateStyleUniforms(0f, 0f, 0.8f)
                uiState.value = resolved.nextState
            }
        }
    }

    fun setNothingLutIntensity(intensity: Float) {
        val clamped = intensity.coerceIn(0f, 1f)
        _nothingLutIntensity.value = clamped
        glProcessorProvider().setActiveLutAtlasSlot(_activeNothingLutSlot.value, clamped)
    }

    suspend fun importCubeLutUri(context: Context, uri: Uri) {
        val gl = glProcessorProvider()
        val parsed = withContext(Dispatchers.IO) {
            runCatching { gl.cubeLutAtlas.parseCubeUri(context, uri) }.getOrNull()
        }
        if (parsed == null) {
            uiState.update { it.copy(errorBanner = "Could not parse .cube 3D LUT file.") }
            return
        }
        val currentList = _nothingLutPresets.value
        val maxSlots = gl.cubeLutAtlas.maxSlots
        val usedSlots = currentList.map { it.atlasSlot }.toSet()
        val targetSlot = (8 until maxSlots).firstOrNull { it !in usedSlots } ?: (maxSlots - 1)
        gl.cubeLutAtlas.cacheCustomSliceForPreview(targetSlot, parsed.rgbaSlice)
        gl.uploadLutAtlasSlot(targetSlot, parsed.rgbaSlice)
        val cleanTitle = parsed.title?.trim().orEmpty().ifBlank { "Custom LUT ${targetSlot - 7}" }.take(18)
        val newPreset = NothingFilterPreset(
            id = "custom_cube_$targetSlot",
            name = cleanTitle,
            atlasSlot = targetSlot,
            isCustomCube = true,
            tag = ".CUBE"
        )
        _nothingLutPresets.value = currentList.filterNot { it.atlasSlot == targetSlot } + newPreset
        _activeNothingLutSlot.value = targetSlot
        gl.setActiveLutAtlasSlot(targetSlot, _nothingLutIntensity.value)
        uiState.update { it.copy(statusBanner = "Imported .cube LUT: $cleanTitle") }
    }

    fun updateRetouch(transform: (RetouchConfig) -> RetouchConfig) {
        uiState.update { it.copy(retouch = transform(it.retouch)) }
    }

    fun resetRetouch() {
        uiState.update { it.copy(retouch = RetouchConfig()) }
    }

    fun selectEffect(kind: CameraEffectKind) {
        uiState.update { cur ->
            com.kimo.feature.camera.domain.model.CameraConflictGuard.resolveSelectEffect(cur, kind)
        }
    }

    fun setEffectIntensity(intensity: Float) {
        uiState.update { it.copy(activeEffect = it.activeEffect.copy(intensity = intensity.coerceIn(0f, 1f))) }
    }

    fun resetEffect() {
        uiState.update {
            it.copy(
                activeEffect = CameraEffectSpec(),
                activeOpenerId = null,
                customOpenerTitle = "",
                customOpenerSubtitle = "",
                customOpenerDurationSec = null,
                customOpenerTextColorHex = null,
                customOpenerAccentHex = null,
                customOpenerScale = 1.0f,
                showOpenerEditDrawer = false
            )
        }
    }

    fun updateGreenScreenSubjectTransform(scale: Float, offsetX: Float, offsetY: Float) {
        val clampedScale = scale.coerceIn(
            GreenScreenTransformState.MIN_SCALE,
            GreenScreenTransformState.MAX_SCALE
        )
        val clampedX = offsetX.coerceIn(
            -GreenScreenTransformState.MAX_OFFSET,
            GreenScreenTransformState.MAX_OFFSET
        )
        val clampedY = offsetY.coerceIn(
            -GreenScreenTransformState.MAX_OFFSET,
            GreenScreenTransformState.MAX_OFFSET
        )
        glProcessorProvider().updateGreenScreenSubjectTransform(clampedScale, clampedX, clampedY)
        uiState.update {
            it.copy(
                greenScreen = it.greenScreen.copy(
                    subjectScale = clampedScale,
                    subjectOffsetX = clampedX,
                    subjectOffsetY = clampedY
                )
            )
        }
    }

    fun resetGreenScreenSubjectTransform() {
        updateGreenScreenSubjectTransform(1f, 0f, 0f)
    }
}

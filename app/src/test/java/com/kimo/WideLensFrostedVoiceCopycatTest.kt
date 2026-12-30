package com.kimo

import android.content.Context
import android.os.Looper
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.kimo.core.color.ColorGradingEngine
import com.kimo.application.KimoContainer
import com.kimo.core.model.AspectRatioPreset
import com.kimo.core.model.ColorGradeSpec
import com.kimo.core.model.CreationMode
import com.kimo.core.model.ExportResolution
import com.kimo.core.model.NoiseCleanPreset
import com.kimo.core.model.TrackType
import com.kimo.feature.camera.data.camera.CameraXController
import com.kimo.feature.camera.data.recording.CameraRecordingProcessor
import com.kimo.feature.camera.domain.model.CameraAudioMixMode
import com.kimo.feature.camera.domain.model.CameraCapabilities
import com.kimo.feature.camera.domain.model.CameraCaptureMode
import com.kimo.feature.camera.domain.model.CameraMicSource
import com.kimo.feature.camera.domain.model.CameraMusicConfig
import com.kimo.feature.camera.domain.model.CameraQualityConfig
import com.kimo.feature.camera.domain.model.CameraUiState
import com.kimo.feature.camera.presentation.components.CameraTopBar
import com.kimo.feature.camera.presentation.components.CameraZoomSelector
import com.kimo.features.MainViewModel
import com.kimo.features.ProjectLoadState
import com.kimo.features.studio.StudioColorGradingPanel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WideLensFrostedVoiceCopycatTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun awaitCondition(timeoutMs: Long = 3_000L, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        val mainLooper = Shadows.shadowOf(Looper.getMainLooper())
        while (!predicate() && System.currentTimeMillis() < deadline) {
            mainLooper.idle()
            Thread.sleep(20L)
        }
        mainLooper.idle()
    }

    @Test
    fun `resolveWideLensAction switches physical UW, unlocks HAL or subcamera, and restores main cleanly`() {
        assertEquals(
            CameraXController.Companion.WideLensAction.SWITCH_TO_STANDALONE_UW,
            CameraXController.resolveWideLensAction(
                requestedZoom = 0.6f,
                logicalHwMinZoom = 1.0f,
                standalonePhysicalUwId = "2",
                logicalSubUwId = null,
                activeUsingStandaloneUw = false,
                activeUsingLogicalSubUw = false,
                activeWideUnlockMode = false,
                activeRecording = false
            )
        )

        assertEquals(
            CameraXController.Companion.WideLensAction.UNLOCK_WIDE_OR_SUBCAMERA,
            CameraXController.resolveWideLensAction(
                requestedZoom = 0.6f,
                logicalHwMinZoom = 1.0f,
                standalonePhysicalUwId = null,
                logicalSubUwId = "3",
                activeUsingStandaloneUw = false,
                activeUsingLogicalSubUw = false,
                activeWideUnlockMode = false,
                activeRecording = false
            )
        )

        assertEquals(
            CameraXController.Companion.WideLensAction.APPLY_HW_ZOOM,
            CameraXController.resolveWideLensAction(
                requestedZoom = 0.6f,
                logicalHwMinZoom = 0.6f,
                standalonePhysicalUwId = null,
                logicalSubUwId = null,
                activeUsingStandaloneUw = false,
                activeUsingLogicalSubUw = false,
                activeWideUnlockMode = false,
                activeRecording = false
            )
        )

        assertEquals(
            CameraXController.Companion.WideLensAction.RESTORE_MAIN_PROFILE,
            CameraXController.resolveWideLensAction(
                requestedZoom = 1.0f,
                logicalHwMinZoom = 1.0f,
                standalonePhysicalUwId = "2",
                logicalSubUwId = null,
                activeUsingStandaloneUw = true,
                activeUsingLogicalSubUw = false,
                activeWideUnlockMode = false,
                activeRecording = false
            )
        )

        assertEquals(
            CameraXController.Companion.WideLensAction.APPLY_HW_ZOOM,
            CameraXController.resolveWideLensAction(
                requestedZoom = 0.6f,
                logicalHwMinZoom = 1.0f,
                standalonePhysicalUwId = "2",
                logicalSubUwId = null,
                activeUsingStandaloneUw = false,
                activeUsingLogicalSubUw = false,
                activeWideUnlockMode = false,
                activeRecording = true
            )
        )
    }

    @Test
    fun `cameraRecordingProcessor enables DeepFilter voice isolation when toggled or micSource active`() {
        assertTrue(
            CameraRecordingProcessor.shouldBakeVoiceIsolation(
                quality = CameraQualityConfig(voiceIsolationEnabled = true, micSource = CameraMicSource.DEFAULT),
                music = CameraMusicConfig(enabled = false)
            )
        )
        assertTrue(
            CameraRecordingProcessor.shouldBakeVoiceIsolation(
                quality = CameraQualityConfig(voiceIsolationEnabled = false, micSource = CameraMicSource.VOICE_ISOLATION),
                music = CameraMusicConfig(enabled = true, mixMode = CameraAudioMixMode.MIC_AND_MUSIC)
            )
        )
        assertFalse(
            CameraRecordingProcessor.shouldBakeVoiceIsolation(
                quality = CameraQualityConfig(voiceIsolationEnabled = false, micSource = CameraMicSource.DEFAULT),
                music = CameraMusicConfig(enabled = false)
            )
        )
        assertFalse(
            CameraRecordingProcessor.shouldBakeVoiceIsolation(
                quality = CameraQualityConfig(voiceIsolationEnabled = true, micSource = CameraMicSource.VOICE_ISOLATION),
                music = CameraMusicConfig(enabled = true, mixMode = CameraAudioMixMode.MUSIC_ONLY)
            )
        )

        val spec = CameraRecordingProcessor.voiceIsolationAudioSpec()
        assertTrue(spec.noiseCleanEnabled)
        assertTrue(spec.deepFilterEnabled)
        assertEquals(NoiseCleanPreset.MAX_CROWD_CUT, spec.preset)
        assertTrue(spec.suppressionStrength >= 0.9f)
        assertTrue(spec.voiceIsolationLevel >= 0.9f)
    }

    @Test
    fun `cameraZoomSelector compact pill keeps bounds crisp and toggles wide stop`() {
        val stops = CameraCapabilities.buildZoomStops(
            minZoom = 0.6f,
            maxZoom = 8.0f,
            forceIncludeUltraWideStop = true
        )
        var currentZoom by mutableStateOf(1.0f)

        composeRule.setContent {
            MaterialTheme {
                CameraZoomSelector(
                    stops = stops,
                    currentZoom = currentZoom,
                    minZoom = 0.6f,
                    maxZoom = 8.0f,
                    hapticsEnabled = false,
                    onSelectZoom = { currentZoom = it },
                    onAnimateZoomTo = { currentZoom = it }
                )
            }
        }

        val pillBounds = composeRule.onNodeWithTag("camera_zoom_curved_pill")
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .boundsInRoot
        assertTrue("Expected compact pill width <= 275f, got ${pillBounds.width}", pillBounds.width <= 275f)

        composeRule.onNodeWithTag("camera_zoom_stop_0.6x").assertIsDisplayed().performClick()
        assertEquals(0.6f, currentZoom, 0.001f)
    }

    @Test
    fun `frosted camera top bar buttons expose all interactive targets cleanly`() {
        var flashClicks = 0
        var hdrClicks = 0
        var qualityClicks = 0

        composeRule.setContent {
            MaterialTheme {
                androidx.compose.foundation.layout.Column {
                    CameraTopBar(
                        state = CameraUiState(captureMode = CameraCaptureMode.VIDEO),
                        onOpenToolsWindow = {},
                        onOpenStoryboard = {},
                        onImportToEditor = {},
                        onOpenClipReview = {},
                        onCycleFlash = { flashClicks++ },
                        onToggleHdr = { hdrClicks++ },
                        onCycleQuality = { qualityClicks++ }
                    )
                    CameraTopBar(
                        state = CameraUiState(captureMode = CameraCaptureMode.PHOTO),
                        onOpenToolsWindow = {},
                        onOpenStoryboard = {},
                        onImportToEditor = {},
                        onOpenClipReview = {},
                        onCycleFlash = { flashClicks++ },
                        onToggleHdr = { hdrClicks++ },
                        onCycleQuality = { qualityClicks++ }
                    )
                }
            }
        }

        composeRule.onAllNodesWithTag("camera_header_flash_status")[0].assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("camera_header_hdr_status").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("camera_header_quality_button").assertIsDisplayed().performClick()
        assertEquals(1, flashClicks)
        assertEquals(1, hdrClicks)
        assertEquals(1, qualityClicks)
    }

    @Test
    fun `analyzeRgbPixelsToGrade extracts warm cool faded monochrome and vignetted copycat grades`() {
        fun solidBuffer(r: Int, g: Int, b: Int, w: Int = 24, h: Int = 24): IntArray {
            val argb = (0xFF shl 24) or ((r and 0xFF) shl 16) or ((g and 0xFF) shl 8) or (b and 0xFF)
            return IntArray(w * h) { argb }
        }

        val warmGrade = ColorGradingEngine.analyzeRgbPixelsToGrade(solidBuffer(235, 165, 95), 24, 24)
        assertTrue(warmGrade.enabled)
        assertEquals("copycat", warmGrade.presetId)
        assertTrue("Expected warm temperature > 0.05, got ${warmGrade.temperature}", warmGrade.temperature > 0.05f)

        val coolGrade = ColorGradingEngine.analyzeRgbPixelsToGrade(solidBuffer(90, 155, 235), 24, 24)
        assertTrue(coolGrade.enabled)
        assertEquals("copycat", coolGrade.presetId)
        assertTrue("Expected cool temperature < -0.05, got ${coolGrade.temperature}", coolGrade.temperature < -0.05f)

        // Faded/lifted black point image (minimum luma around ~0.24)
        val liftedPixels = IntArray(24 * 24) { idx ->
            val v = if (idx % 2 == 0) 68 else 190
            (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }
        val monoFadedGrade = ColorGradingEngine.analyzeRgbPixelsToGrade(liftedPixels, 24, 24)
        assertEquals("copycat", monoFadedGrade.presetId)
        assertTrue("Expected monochrome saturation < -0.6, got ${monoFadedGrade.saturation}", monoFadedGrade.saturation < -0.6f)
        assertTrue("Expected lifted fade > 0.05, got ${monoFadedGrade.fade}", monoFadedGrade.fade > 0.05f)

        // Bright center + dark corners -> positive vignette
        val w = 32
        val h = 32
        val vignetted = IntArray(w * h) { idx ->
            val x = idx % w
            val y = idx / w
            val nx = (x + 0.5f) / w - 0.5f
            val ny = (y + 0.5f) / h - 0.5f
            val dist = nx * nx + ny * ny
            val c = if (dist < 0.08f) 215 else if (dist > 0.25f) 45 else 150
            (0xFF shl 24) or (c shl 16) or (c shl 8) or c
        }
        val vignetteGrade = ColorGradingEngine.analyzeRgbPixelsToGrade(vignetted, w, h)
        assertEquals("copycat", vignetteGrade.presetId)
        assertTrue("Expected vignette > 0.05, got ${vignetteGrade.vignette}", vignetteGrade.vignette > 0.05f)
    }

    @Test
    fun `applyCopycatColorGradeAsAdjustmentLayer creates editable top adjustment track and selects it`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val container = KimoContainer(context)
        val vm = MainViewModel(container)

        awaitCondition { vm.settingsLoaded.value }

        var createdId: String? = null
        vm.createAndOpenProject(
            name = "Copycat Test",
            creationMode = CreationMode.VIDEO_EDIT,
            aspectRatio = AspectRatioPreset.PORTRAIT_9_16,
            resolution = ExportResolution.FHD_1080P,
            noiseCleanEnabled = false
        ) { id -> createdId = id }

        awaitCondition { createdId != null && vm.activeProjectState.value is ProjectLoadState.Ready }

        val extracted = ColorGradeSpec(
            enabled = true,
            presetId = "copycat",
            intensity = 1f,
            temperature = 0.28f,
            contrast = 0.16f,
            fade = 0.12f,
            vignette = 0.22f
        )
        vm.applyCopycatColorGradeAsAdjustmentLayer(extracted, "Copycat · Golden")

        val ready = vm.activeProjectState.value as ProjectLoadState.Ready
        val adjTracks = ready.project.tracks.filter { it.type == TrackType.ADJUSTMENT }
        assertTrue("Expected top ADJUSTMENT track created", adjTracks.isNotEmpty())
        val copycatClip = adjTracks.flatMap { it.clips }.firstOrNull { it.colorGrade.presetId == "copycat" }
        assertNotNull("Expected copycat adjustment clip", copycatClip)
        assertEquals("Copycat · Golden", copycatClip!!.label)
        assertEquals(0.28f, copycatClip.colorGrade.temperature, 0.001f)
        assertEquals(0L, copycatClip.timelineStartUs)
        assertTrue(copycatClip.sourceEndUs >= ready.project.durationUs)
        assertEquals(copycatClip.id, vm.selectedClipId.value)
    }

    @Test
    fun `studioColorGradingPanel renders copycat button and copycat layer intensity slider`() {
        var gradeState by mutableStateOf(
            ColorGradeSpec(
                enabled = true,
                presetId = "copycat",
                intensity = 1.0f,
                temperature = 0.24f,
                contrast = 0.14f
            )
        )

        composeRule.setContent {
            MaterialTheme {
                StudioColorGradingPanel(
                    colorGrade = gradeState,
                    customPresets = emptyList(),
                    compareBefore = false,
                    hapticsEnabled = false,
                    onCompareBeforeChange = {},
                    onBeginEdit = {},
                    onUpdateColorGrade = { gradeState = it },
                    onResetColorGrade = { gradeState = ColorGradeSpec(enabled = false) },
                    onSaveCustomPreset = { _, _ -> },
                    onImportCubeLut = {},
                    onApplyCopycatGrade = { g, _ -> gradeState = g }
                )
            }
        }

        composeRule.onNodeWithTag("color_copycat_button").assertIsDisplayed()
        composeRule.onNodeWithText("Copycat Layer").assertIsDisplayed()
        composeRule.onNodeWithTag("color_preset_intensity_slider").assertIsDisplayed()
    }

    @Test
    fun `studioShellScreen selecting Color in clip dock and global hub renders without crashing`() {
        val videoAsset = com.kimo.core.model.MediaAsset(
            id = "ast_col_1",
            uri = "content://kimo/sample_color.mp4",
            displayName = "SampleColor.mp4",
            mediaType = com.kimo.core.model.MediaType.VIDEO,
            durationUs = 6_000_000L,
            width = 1080,
            height = 1920
        )
        val project = com.kimo.core.model.EditorProject(
            id = "proj_color_diag",
            name = "Color Crash Diag",
            creationMode = CreationMode.VIDEO_EDIT,
            aspectRatio = AspectRatioPreset.PORTRAIT_9_16,
            targetResolution = ExportResolution.FHD_1080P,
            durationUs = 6_000_000L,
            assets = listOf(videoAsset),
            tracks = listOf(
                com.kimo.core.model.EditorTrack(
                    id = "t_vid",
                    name = "Video",
                    type = TrackType.VIDEO,
                    clips = listOf(
                        com.kimo.core.model.EditorClip(
                            id = "c_vid",
                            assetId = videoAsset.id,
                            label = "SampleColor.mp4",
                            timelineStartUs = 0L,
                            sourceStartUs = 0L,
                            sourceEndUs = 6_000_000L
                        )
                    )
                )
            )
        )
        var selectedTrack by mutableStateOf<String?>("t_vid")
        var selectedClip by mutableStateOf<String?>("c_vid")
        val shellState = com.kimo.features.studio.StudioShellState(
            projectId = project.id,
            projectState = ProjectLoadState.Ready(project),
            thumbnailsByAssetId = emptyMap(),
            missingAssetIds = emptySet(),
            selectedTrackId = selectedTrack,
            selectedClipId = selectedClip,
            canUndo = false,
            canRedo = false,
            timelineZoom = 1f,
            notification = null,
            exportState = com.kimo.core.export.ExportState.Idle,
            deviceCodecProfile = com.kimo.core.export.DeviceCodecProfile(
                supportsH264 = true,
                supportsHevc = true,
                supportsAac = true,
                supports4kH264 = false,
                supports4kHevc = false,
                maxSupportedFps = 60,
                preferredVideoEncoderName = "c2.android.avc.encoder",
                summaryLabel = "1080p 60fps"
            ),
            aiAnalysisMode = com.kimo.core.ai.AiAnalysisMode.LOCAL_OFFLINE,
            aiAnalysisState = com.kimo.core.ai.AiAnalysisUiState.Idle,
            asrMode = com.kimo.core.asr.AsrEngineMode.LOCAL_OFFLINE,
            asrLanguage = com.kimo.core.asr.AsrLanguage.AUTO,
            asrState = com.kimo.core.asr.AsrUiState.Idle,
            translationMode = com.kimo.core.translation.TranslationEngineMode.LOCAL_OFFLINE,
            targetTranslationLanguage = com.kimo.core.translation.TranslationLanguage.HINDI,
            subtitleDisplayMode = com.kimo.core.translation.SubtitleDisplayMode.ORIGINAL,
            translationState = com.kimo.core.translation.TranslationUiState.Idle,
            voiceoverState = com.kimo.core.audio.VoiceoverUiState.Idle,
            defaultNoiseCleanEnabled = false,
            defaultNoiseCleanPreset = NoiseCleanPreset.STUDIO_SPEECH,
            defaultBrandKit = com.kimo.core.model.BrandKitSpec(),
            hapticsEnabled = false
        )
        val timelineActions = com.kimo.features.studio.StudioTimelineActions(
            onUpdateAspect = {},
            onUpdateCustomAspect = { _, _ -> },
            onUpdateNotes = {},
            onUpdateNoiseClean = { _, _ -> },
            onUpdateAudioEnhancement = {},
            onUpdateTrackVolume = { _, _ -> },
            onGenerateVoiceover = { _, _, _, _, _, _, _ -> },
            onSelectClip = { tId, cId -> selectedTrack = tId; selectedClip = cId },
            onTimelineZoomChange = {},
            onUndo = {},
            onRedo = {},
            onMoveClip = { _, _, _, _ -> true },
            onMoveClipAcrossTracks = { _, _, _, _, _, _ -> true },
            onReorderClipInTrack = { _, _, _ -> },
            onTrimClipStart = { _, _, _, _ -> },
            onTrimClipEnd = { _, _, _, _ -> },
            onSplitAtPlayhead = { true },
            onDuplicateSelectedClip = {},
            onDeleteSelectedClip = {},
            onDeleteClipById = { _, _ -> },
            onUpdateSelectedClipLabel = {},
            onUpdateSelectedClipSpeed = {},
            onAddTextOverlay = { _, _ -> },
            onBeginTransformEdit = {},
            onUpdateSelectedTransform = { _, _ -> },
            onResetSelectedTransform = {},
            onToggleTrackVisibility = {},
            onToggleTrackMute = {},
            onToggleTrackLock = {},
            onApplyMotionPreset = {},
            onAddKeyframeAtPlayhead = { _, _, _, _ -> },
            onRemoveKeyframesNearPlayhead = {},
            onUpdateSelectedClipEasing = { _, _ -> },
            onToggleVisualEffect = {},
            onUpdateVisualEffectIntensity = { _, _ -> }
        )
        val projectActions = com.kimo.features.studio.StudioProjectActions(
            onLoadProject = {},
            onBack = {},
            onOpenBulkUploadInline = {},
            onOpenBulkUploadStack = {},
            onRelinkAsset = { _, _ -> },
            onRenameProject = { _, _ -> },
            onApplyBrandKit = { _, _, _, _, _ -> },
            onImportBrandLogo = { _, _, _ -> },
            onSetAiAnalysisMode = {},
            onRunAiAnalysis = {},
            onApplyAiSmartFraming = {},
            onApplyAiSmartCut = { _, _ -> },
            onSetAsrMode = {},
            onSetAsrLanguage = {},
            onGenerateSubtitles = {},
            onAddManualSubtitleCue = { _, _, _ -> },
            onUpdateSubtitleCue = { _, _, _, _ -> },
            onDeleteSubtitleCue = {},
            onSetTranslationMode = {},
            onSetTargetTranslationLanguage = {},
            onSetSubtitleDisplayMode = {},
            onTranslateSubtitles = {},
            onUpdateSubtitleCueTranslation = { _, _ -> },
            onClearSubtitleTranslations = {},
            onUpdateSubtitleStyle = {},
            onApplySubtitlePreset = {},
            onShowStudioNotification = { _, _ -> },
            onStartMp4Export = {},
            onCancelMp4Export = {},
            onResetExportState = {},
            onSaveExportToGallery = {},
            onBuildShareIntent = { null },
            onDismissNotification = {}
        )

        composeRule.setContent {
            com.kimo.design.tokens.KimoTheme {
                com.kimo.features.studio.StudioShellScreen(
                    state = shellState,
                    timelineActions = timelineActions,
                    projectActions = projectActions
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dock_tool_color").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("studio_floating_panel_color").assertIsDisplayed()
        composeRule.onNodeWithTag("color_copycat_button").assertIsDisplayed()
    }

    @Test
    fun `studioShellScreen selecting Color with real thumbnail duplicate preset IDs and Pro tabs never crashes`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val thumbFile = java.io.File(context.cacheDir, "test_color_thumb.jpg")
        val bmp = android.graphics.Bitmap.createBitmap(64, 64, android.graphics.Bitmap.Config.ARGB_8888)
        bmp.eraseColor(android.graphics.Color.rgb(210, 140, 95))
        java.io.FileOutputStream(thumbFile).use { fos ->
            bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, fos)
        }
        bmp.recycle()

        val photoAsset = com.kimo.core.model.MediaAsset(
            id = "ast_photo_1",
            uri = android.net.Uri.fromFile(thumbFile).toString(),
            displayName = "SampleFrame.jpg",
            mediaType = com.kimo.core.model.MediaType.IMAGE,
            durationUs = 4_000_000L,
            width = 64,
            height = 64
        )
        val duplicateLook = com.kimo.core.model.CustomColorPreset(
            id = "dup_look_1",
            name = "Saved Look One",
            grade = ColorGradeSpec(enabled = true, presetId = "dup_look_1", contrast = 0.2f)
        )
        val customDuplicate = com.kimo.core.model.CustomColorPreset(
            id = "dup_look_1",
            name = "Custom Duplicate",
            grade = ColorGradeSpec(enabled = true, presetId = "dup_look_1", saturation = 0.3f)
        )
        var projectStateHolder by mutableStateOf(
            com.kimo.core.model.EditorProject(
                id = "proj_color_stress",
                name = "Color Stress",
                creationMode = CreationMode.VIDEO_EDIT,
                aspectRatio = AspectRatioPreset.PORTRAIT_9_16,
                targetResolution = ExportResolution.FHD_1080P,
                durationUs = 4_000_000L,
                assets = listOf(photoAsset),
                customColorPresets = listOf(customDuplicate),
                tracks = listOf(
                    com.kimo.core.model.EditorTrack(
                        id = "t_vid_stress",
                        name = "Video",
                        type = TrackType.VIDEO,
                        clips = listOf(
                            com.kimo.core.model.EditorClip(
                                id = "c_vid_stress",
                                assetId = photoAsset.id,
                                label = "SampleFrame.jpg",
                                timelineStartUs = 0L,
                                sourceStartUs = 0L,
                                sourceEndUs = 4_000_000L
                            )
                        )
                    )
                )
            )
        )

        val shellState = com.kimo.features.studio.StudioShellState(
            projectId = projectStateHolder.id,
            projectState = ProjectLoadState.Ready(projectStateHolder),
            thumbnailsByAssetId = mapOf(photoAsset.id to listOf(thumbFile.absolutePath)),
            missingAssetIds = emptySet(),
            selectedTrackId = "t_vid_stress",
            selectedClipId = "c_vid_stress",
            canUndo = false,
            canRedo = false,
            timelineZoom = 1f,
            notification = null,
            exportState = com.kimo.core.export.ExportState.Idle,
            deviceCodecProfile = com.kimo.core.export.DeviceCodecProfile(
                supportsH264 = true,
                supportsHevc = true,
                supportsAac = true,
                supports4kH264 = false,
                supports4kHevc = false,
                maxSupportedFps = 60,
                preferredVideoEncoderName = "c2.android.avc.encoder",
                summaryLabel = "1080p 60fps"
            ),
            aiAnalysisMode = com.kimo.core.ai.AiAnalysisMode.LOCAL_OFFLINE,
            aiAnalysisState = com.kimo.core.ai.AiAnalysisUiState.Idle,
            asrMode = com.kimo.core.asr.AsrEngineMode.LOCAL_OFFLINE,
            asrLanguage = com.kimo.core.asr.AsrLanguage.AUTO,
            asrState = com.kimo.core.asr.AsrUiState.Idle,
            translationMode = com.kimo.core.translation.TranslationEngineMode.LOCAL_OFFLINE,
            targetTranslationLanguage = com.kimo.core.translation.TranslationLanguage.HINDI,
            subtitleDisplayMode = com.kimo.core.translation.SubtitleDisplayMode.ORIGINAL,
            translationState = com.kimo.core.translation.TranslationUiState.Idle,
            voiceoverState = com.kimo.core.audio.VoiceoverUiState.Idle,
            defaultNoiseCleanEnabled = false,
            defaultNoiseCleanPreset = NoiseCleanPreset.STUDIO_SPEECH,
            defaultBrandKit = com.kimo.core.model.BrandKitSpec(),
            hapticsEnabled = false,
            simpleStudioMode = false,
            savedCameraLooks = listOf(duplicateLook)
        )
        val timelineActions = com.kimo.features.studio.StudioTimelineActions(
            onUpdateAspect = {},
            onUpdateCustomAspect = { _, _ -> },
            onUpdateNotes = {},
            onUpdateNoiseClean = { _, _ -> },
            onUpdateAudioEnhancement = {},
            onUpdateTrackVolume = { _, _ -> },
            onGenerateVoiceover = { _, _, _, _, _, _, _ -> },
            onSelectClip = { _, _ -> },
            onTimelineZoomChange = {},
            onUndo = {},
            onRedo = {},
            onMoveClip = { _, _, _, _ -> true },
            onMoveClipAcrossTracks = { _, _, _, _, _, _ -> true },
            onReorderClipInTrack = { _, _, _ -> },
            onTrimClipStart = { _, _, _, _ -> },
            onTrimClipEnd = { _, _, _, _ -> },
            onSplitAtPlayhead = { true },
            onDuplicateSelectedClip = {},
            onDeleteSelectedClip = {},
            onDeleteClipById = { _, _ -> },
            onUpdateSelectedClipLabel = {},
            onUpdateSelectedClipSpeed = {},
            onAddTextOverlay = { _, _ -> },
            onBeginTransformEdit = {},
            onUpdateSelectedTransform = { _, _ -> },
            onResetSelectedTransform = {},
            onToggleTrackVisibility = {},
            onToggleTrackMute = {},
            onToggleTrackLock = {},
            onApplyMotionPreset = {},
            onAddKeyframeAtPlayhead = { _, _, _, _ -> },
            onRemoveKeyframesNearPlayhead = {},
            onUpdateSelectedClipEasing = { _, _ -> },
            onToggleVisualEffect = {},
            onUpdateVisualEffectIntensity = { _, _ -> },
            onUpdateColorGrade = { grade ->
                projectStateHolder = projectStateHolder.copy(
                    tracks = projectStateHolder.tracks.map { tr ->
                        tr.copy(clips = tr.clips.map { it.copy(colorGrade = grade) })
                    }
                )
            }
        )
        val projectActions = com.kimo.features.studio.StudioProjectActions(
            onLoadProject = {},
            onBack = {},
            onOpenBulkUploadInline = {},
            onOpenBulkUploadStack = {},
            onRelinkAsset = { _, _ -> },
            onRenameProject = { _, _ -> },
            onApplyBrandKit = { _, _, _, _, _ -> },
            onImportBrandLogo = { _, _, _ -> },
            onSetAiAnalysisMode = {},
            onRunAiAnalysis = {},
            onApplyAiSmartFraming = {},
            onApplyAiSmartCut = { _, _ -> },
            onSetAsrMode = {},
            onSetAsrLanguage = {},
            onGenerateSubtitles = {},
            onAddManualSubtitleCue = { _, _, _ -> },
            onUpdateSubtitleCue = { _, _, _, _ -> },
            onDeleteSubtitleCue = {},
            onSetTranslationMode = {},
            onSetTargetTranslationLanguage = {},
            onSetSubtitleDisplayMode = {},
            onTranslateSubtitles = {},
            onUpdateSubtitleCueTranslation = { _, _ -> },
            onClearSubtitleTranslations = {},
            onUpdateSubtitleStyle = {},
            onApplySubtitlePreset = {},
            onShowStudioNotification = { _, _ -> },
            onStartMp4Export = {},
            onCancelMp4Export = {},
            onResetExportState = {},
            onSaveExportToGallery = {},
            onBuildShareIntent = { null },
            onDismissNotification = {}
        )

        composeRule.setContent {
            com.kimo.design.tokens.KimoTheme {
                com.kimo.features.studio.StudioShellScreen(
                    state = shellState.copy(projectState = ProjectLoadState.Ready(projectStateHolder)),
                    timelineActions = timelineActions,
                    projectActions = projectActions
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dock_tool_color").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("studio_floating_panel_color").assertIsDisplayed()
        composeRule.onNodeWithTag("color_before_after_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("color_tab_1").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("color_pro_subtab_1").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("color_pro_subtab_2").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("color_pro_subtab_3").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("color_import_lut_button").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun `colorGradingEngine and precision controls handle NaN floats and zero size canvases safely`() {
        val corrupted = ColorGradeSpec(
            enabled = true,
            presetId = "copycat",
            intensity = Float.NaN,
            brightness = Float.NaN,
            contrast = Float.POSITIVE_INFINITY,
            saturation = Float.NEGATIVE_INFINITY,
            temperature = Float.NaN,
            exposure = Float.NaN
        )
        val matrix = ColorGradingEngine.computeColorMatrixArray(corrupted)
        assertEquals(20, matrix.size)
        assertTrue("Expected finite matrix entries", matrix.all { it.isFinite() })

        composeRule.setContent {
            MaterialTheme {
                androidx.compose.foundation.layout.Column {
                    com.kimo.design.components.KimoGpuStudioReferenceCanvas(
                        gradeSpec = corrupted,
                        modifier = androidx.compose.ui.Modifier.size(0.dp)
                    )
                    StudioColorGradingPanel(
                        colorGrade = corrupted,
                        customPresets = emptyList(),
                        compareBefore = false,
                        hapticsEnabled = false,
                        onCompareBeforeChange = {},
                        onBeginEdit = {},
                        onUpdateColorGrade = {},
                        onResetColorGrade = {},
                        onSaveCustomPreset = { _, _ -> }
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("color_preset_intensity_slider").assertIsDisplayed()
    }
}


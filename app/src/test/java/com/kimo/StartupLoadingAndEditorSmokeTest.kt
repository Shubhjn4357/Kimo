package com.kimo

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.kimo.application.KimoContainer
import com.kimo.core.ai.AiAnalysisMode
import com.kimo.core.ai.AiAnalysisUiState
import com.kimo.core.asr.AsrEngineMode
import com.kimo.core.asr.AsrLanguage
import com.kimo.core.asr.AsrUiState
import com.kimo.core.audio.VoiceoverUiState
import com.kimo.core.export.DeviceCodecProfile
import com.kimo.core.export.ExportState
import com.kimo.core.model.AspectRatioPreset
import com.kimo.core.model.BrandKitSpec
import com.kimo.core.model.CreationMode
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.EditorTrack
import com.kimo.core.model.ExportResolution
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import com.kimo.core.model.NoiseCleanPreset
import com.kimo.core.model.TrackType
import com.kimo.core.translation.SubtitleDisplayMode
import com.kimo.core.translation.TranslationEngineMode
import com.kimo.core.translation.TranslationLanguage
import com.kimo.core.translation.TranslationUiState
import com.kimo.design.tokens.KimoTheme
import com.kimo.features.MainViewModel
import com.kimo.features.ProjectLoadState
import com.kimo.features.studio.StudioProjectActions
import com.kimo.features.studio.StudioShellScreen
import com.kimo.features.studio.StudioShellState
import com.kimo.features.studio.StudioTimelineActions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StartupLoadingAndEditorSmokeTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun awaitMainCondition(
        timeoutMs: Long = 3_000L,
        predicate: () -> Boolean
    ) {
        val deadline = System.currentTimeMillis() + timeoutMs
        val mainLooper = org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
        while (!predicate() && System.currentTimeMillis() < deadline) {
            mainLooper.idle()
            Thread.sleep(25L)
        }
        mainLooper.idle()
    }

    @Test
    fun mainViewModel_settingsLoadedCompletesPromptlyOnColdStart() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val container = KimoContainer(context)
        val vm = MainViewModel(container)

        awaitMainCondition(3_000L) { vm.settingsLoaded.value }
        assertTrue("settingsLoaded must transition to true cleanly", vm.settingsLoaded.value)
    }

    @Test
    fun mainViewModel_loadMissingProjectTransitionsToError_andCreatedProjectLoadsReady() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val container = KimoContainer(context)
        val vm = MainViewModel(container)

        awaitMainCondition(3_000L) { vm.settingsLoaded.value }

        vm.loadProject("missing_project_id_999")
        awaitMainCondition(3_000L) { vm.activeProjectState.value is ProjectLoadState.Error }
        assertTrue(vm.activeProjectState.value is ProjectLoadState.Error)

        var createdId: String? = null
        vm.createAndOpenProject(
            name = "Smoke Reel",
            creationMode = CreationMode.VIDEO_EDIT,
            aspectRatio = AspectRatioPreset.PORTRAIT_9_16,
            resolution = ExportResolution.FHD_1080P,
            noiseCleanEnabled = false
        ) { id ->
            createdId = id
        }
        awaitMainCondition(3_000L) {
            createdId != null && vm.activeProjectState.value is ProjectLoadState.Ready
        }

        val ready = vm.activeProjectState.value as ProjectLoadState.Ready
        assertEquals(createdId, ready.project.id)
        assertEquals("Smoke Reel", ready.project.name)
    }

    @Test
    fun studioShellScreen_rendersReadyVideoProjectWithoutVerifyErrorOrCrash() {
        val asset = MediaAsset(
            id = "ast_smoke",
            uri = "content://kimo/smoke_clip.mp4",
            displayName = "SmokeClip.mp4",
            mediaType = MediaType.VIDEO,
            durationUs = 4_000_000L,
            width = 1080,
            height = 1920
        )
        val clip = EditorClip(
            id = "clip_smoke",
            assetId = asset.id,
            label = "SmokeClip.mp4",
            timelineStartUs = 0L,
            sourceStartUs = 0L,
            sourceEndUs = 4_000_000L
        )
        val project = EditorProject(
            id = "proj_smoke",
            name = "Smoke Cut",
            creationMode = CreationMode.VIDEO_EDIT,
            aspectRatio = AspectRatioPreset.PORTRAIT_9_16,
            targetResolution = ExportResolution.FHD_1080P,
            durationUs = 4_000_000L,
            assets = listOf(asset),
            tracks = listOf(
                EditorTrack(
                    id = "track_v1",
                    name = "Video 1",
                    type = TrackType.VIDEO,
                    clips = listOf(clip)
                )
            )
        )

        val shellState = StudioShellState(
            projectId = project.id,
            projectState = ProjectLoadState.Ready(project),
            thumbnailsByAssetId = emptyMap(),
            missingAssetIds = emptySet(),
            selectedTrackId = "track_v1",
            selectedClipId = "clip_smoke",
            canUndo = false,
            canRedo = false,
            timelineZoom = 1f,
            notification = null,
            exportState = ExportState.Idle,
            deviceCodecProfile = DeviceCodecProfile(
                supportsH264 = true,
                supportsHevc = true,
                supportsAac = true,
                supports4kH264 = false,
                supports4kHevc = false,
                maxSupportedFps = 60,
                preferredVideoEncoderName = "c2.android.avc.encoder",
                summaryLabel = "1080p 60fps"
            ),
            aiAnalysisMode = AiAnalysisMode.LOCAL_OFFLINE,
            aiAnalysisState = AiAnalysisUiState.Idle,
            asrMode = AsrEngineMode.LOCAL_OFFLINE,
            asrLanguage = AsrLanguage.AUTO,
            asrState = AsrUiState.Idle,
            translationMode = TranslationEngineMode.LOCAL_OFFLINE,
            targetTranslationLanguage = TranslationLanguage.HINDI,
            subtitleDisplayMode = SubtitleDisplayMode.BILINGUAL,
            translationState = TranslationUiState.Idle,
            voiceoverState = VoiceoverUiState.Idle,
            defaultNoiseCleanEnabled = true,
            defaultNoiseCleanPreset = NoiseCleanPreset.STUDIO_SPEECH,
            defaultBrandKit = BrandKitSpec(),
            hapticsEnabled = false
        )

        val timelineActions = StudioTimelineActions(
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
            onUpdateVisualEffectIntensity = { _, _ -> }
        )

        val projectActions = StudioProjectActions(
            onLoadProject = {},
            onBack = {},
            onOpenBulkUploadInline = {},
            onOpenBulkUploadStack = {},
            onRelinkAsset = { _, _ -> },
            onRenameProject = { _, _ -> },
            onApplyBrandKit = { _, _, _, _ -> },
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
            KimoTheme {
                StudioShellScreen(
                    state = shellState,
                    timelineActions = timelineActions,
                    projectActions = projectActions
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Smoke Cut").assertIsDisplayed()
    }
}

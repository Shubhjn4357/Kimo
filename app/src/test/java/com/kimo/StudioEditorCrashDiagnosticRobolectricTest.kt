package com.kimo

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.media3.exoplayer.ExoPlayer
import androidx.test.core.app.ApplicationProvider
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
import com.kimo.core.model.DepthTypographySpec
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.EditorTrack
import com.kimo.core.model.ExportResolution
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import com.kimo.core.model.NoiseCleanPreset
import com.kimo.core.model.SubtitleCue
import com.kimo.core.model.TrackType
import com.kimo.core.motion.MotionPresetEngine
import com.kimo.core.motion.MotionTemplateCatalog
import com.kimo.core.translation.SubtitleDisplayMode
import com.kimo.core.translation.TranslationEngineMode
import com.kimo.core.translation.TranslationLanguage
import com.kimo.core.translation.TranslationUiState
import com.kimo.design.tokens.KimoTheme
import com.kimo.features.ProjectLoadState
import com.kimo.features.studio.StudioInteractiveCanvas
import com.kimo.features.studio.StudioProjectActions
import com.kimo.features.studio.StudioShellScreen
import com.kimo.features.studio.StudioShellState
import com.kimo.features.studio.StudioTimelineActions
import androidx.compose.ui.geometry.Offset
import androidx.room.Room
import com.kimo.core.database.KimoDatabase
import com.kimo.core.model.SubtitleStyleSpec
import com.kimo.core.storage.ProjectRecoveryManager
import com.kimo.core.storage.ProjectRepository
import com.kimo.features.studio.CanvasInteractiveTarget
import com.kimo.features.studio.hitTestCanvasTarget
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StudioEditorCrashDiagnosticRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun studioInteractiveCanvas_withRealExoPlayerSubtitlesDepthAndText_rendersWithoutError() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val player = ExoPlayer.Builder(context).build()
        try {
            val videoAsset = MediaAsset(
                id = "ast_v1",
                uri = "content://kimo/sample.mp4",
                displayName = "Sample.mp4",
                mediaType = MediaType.VIDEO,
                durationUs = 6_000_000L,
                width = 1080,
                height = 1920
            )
            val baseProject = EditorProject(
                id = "proj_diag",
                name = "Diagnostic Reel",
                creationMode = CreationMode.BRAND_TEMPLATE,
                aspectRatio = AspectRatioPreset.PORTRAIT_9_16,
                targetResolution = ExportResolution.FHD_1080P,
                durationUs = 6_000_000L,
                assets = listOf(videoAsset),
                tracks = listOf(
                    EditorTrack(
                        id = "t_vid",
                        name = "Video",
                        type = TrackType.VIDEO,
                        clips = listOf(
                            EditorClip(
                                id = "c_vid",
                                assetId = videoAsset.id,
                                label = "Sample.mp4",
                                timelineStartUs = 0L,
                                sourceStartUs = 0L,
                                sourceEndUs = 6_000_000L
                            )
                        )
                    )
                )
            )
            val preset = MotionTemplateCatalog.allTemplates.first()
            val hydrated = MotionPresetEngine.hydrateTemplateProject(baseProject, preset).copy(
                depthTypography = DepthTypographySpec(
                    enabled = true,
                    headline = "CINEMA",
                    startUs = 0L,
                    endUs = 6_000_000L
                )
            )
            val cue = hydrated.subtitles.firstOrNull() ?: SubtitleCue(
                id = "sub_1",
                startUs = 0L,
                endUs = 4_000_000L,
                originalText = "Hello Studio World"
            )

            composeRule.setContent {
                KimoTheme {
                    StudioInteractiveCanvas(
                        project = hydrated,
                        player = player,
                        hasPlayableComposition = true,
                        playheadUs = 500_000L,
                        activeAsset = videoAsset,
                        selectedTrackId = "t_vid",
                        selectedClipId = "c_vid",
                        activeSubtitleCue = cue,
                        subtitleDisplayMode = SubtitleDisplayMode.ORIGINAL,
                        thumbnailsByAssetId = emptyMap(),
                        hapticsEnabled = false,
                        onSelectClip = { _, _ -> },
                        onBeginTransformEdit = {},
                        onUpdateTransform = { _, _ -> },
                        onResetTransform = {},
                        onDeleteAsset = { _, _ -> },
                        onUpdateDepthTypography = {},
                        onUpdateSubtitleStyle = {}
                    )
                }
            }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("studio_interactive_canvas").assertIsDisplayed()
            composeRule.onNodeWithTag("canvas_layers_hierarchy_pill").assertIsDisplayed().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("canvas_layer_hierarchy_popover").assertIsDisplayed()
        } finally {
            player.release()
        }
    }

    @Test
    fun studioShellScreen_withHydratedTemplateProject_rendersCleanly() {
        val videoAsset = MediaAsset(
            id = "ast_v2",
            uri = "content://kimo/sample2.mp4",
            displayName = "Sample2.mp4",
            mediaType = MediaType.VIDEO,
            durationUs = 6_000_000L,
            width = 1080,
            height = 1920
        )
        val baseProject = EditorProject(
            id = "proj_diag_shell",
            name = "Diagnostic Shell",
            creationMode = CreationMode.BRAND_TEMPLATE,
            aspectRatio = AspectRatioPreset.PORTRAIT_9_16,
            targetResolution = ExportResolution.FHD_1080P,
            durationUs = 6_000_000L,
            assets = listOf(videoAsset),
            tracks = listOf(
                EditorTrack(
                    id = "t_vid",
                    name = "Video",
                    type = TrackType.VIDEO,
                    clips = listOf(
                        EditorClip(
                            id = "c_vid",
                            assetId = videoAsset.id,
                            label = "Sample2.mp4",
                            timelineStartUs = 0L,
                            sourceStartUs = 0L,
                            sourceEndUs = 6_000_000L
                        )
                    )
                )
            )
        )
        val preset = MotionTemplateCatalog.allTemplates.first()
        val hydrated = MotionPresetEngine.hydrateTemplateProject(baseProject, preset).copy(
            depthTypography = DepthTypographySpec(
                enabled = true,
                headline = "CINEMA",
                startUs = 0L,
                endUs = 6_000_000L
            )
        )

        val shellState = StudioShellState(
            projectId = hydrated.id,
            projectState = ProjectLoadState.Ready(hydrated),
            thumbnailsByAssetId = emptyMap(),
            missingAssetIds = emptySet(),
            selectedTrackId = "t_vid",
            selectedClipId = "c_vid",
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
            subtitleDisplayMode = SubtitleDisplayMode.ORIGINAL,
            translationState = TranslationUiState.Idle,
            voiceoverState = VoiceoverUiState.Idle,
            defaultNoiseCleanEnabled = false,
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
            KimoTheme {
                StudioShellScreen(
                    state = shellState,
                    timelineActions = timelineActions,
                    projectActions = projectActions
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("studio_interactive_canvas").assertIsDisplayed()
    }

    @Test
    fun hitTestCanvasTarget_withNarrowCanvasAndDepthTitle_doesNotThrowCoerceInException() {
        val depth = DepthTypographySpec(
            enabled = true,
            headline = "KIMO",
            horizontalBias = 0.5f,
            verticalBias = 0.35f,
            scaleFactor = 1.0f
        )
        val hit = hitTestCanvasTarget(
            pointPx = Offset(50f, 70f),
            canvasWidthPx = 100f,
            canvasHeightPx = 200f,
            layersTopToBottom = emptyList(),
            hasActiveSubtitle = false,
            subtitleStyle = SubtitleStyleSpec(),
            subtitleTrackId = null,
            subtitleClipId = null,
            hasActiveDepthTitle = true,
            depthSpec = depth
        )
        assertTrue(hit is CanvasInteractiveTarget.DepthTitleTarget)
    }

    @Test
    fun projectRepository_loadProject_recoversFromUnknownEnumAndCorruptedPrimaryFile() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, KimoDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val recoveryManager = ProjectRecoveryManager(context)
            val repo = ProjectRepository(context, db.projectDao(), recoveryManager)

            val created = repo.createProject(name = "Resilient Project")
            val projectsDir = File(context.filesDir, "projects")
            val primaryFile = File(projectsDir, "${created.id}.json")

            // 1) Inject an unknown enum value to verify coerceInputValues = true fallback
            val withUnknownEnum = primaryFile.readText()
                .replace("\"PORTRAIT_9_16\"", "\"FUTURE_ENUM_VALUE\"")
            primaryFile.writeText(withUnknownEnum)

            val loadedLegacy = repo.loadProject(created.id)
            assertNotNull(loadedLegacy)
            assertEquals(created.id, loadedLegacy?.id)

            // 2) Corrupt the primary JSON file after writing a recovery draft and verify fallback succeeds
            recoveryManager.writeDraft(created.copy(name = "Recovered From Draft"), "Pre-crash edit")
            primaryFile.writeText("{not valid json!!!")

            val recovered = repo.loadProject(created.id)
            assertNotNull(recovered)
            assertEquals("Recovered From Draft", recovered?.name)
        } finally {
            db.close()
        }
    }

    @Test
    fun studioShellScreen_errorState_displaysRetryAndBackActions() {
        var retriedProjectId: String? = null
        var backClicked = false

        val shellState = StudioShellState(
            projectId = "proj_broken_42",
            projectState = ProjectLoadState.Error("Project file could not be opened."),
            thumbnailsByAssetId = emptyMap(),
            missingAssetIds = emptySet(),
            selectedTrackId = null,
            selectedClipId = null,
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
            subtitleDisplayMode = SubtitleDisplayMode.ORIGINAL,
            translationState = TranslationUiState.Idle,
            voiceoverState = VoiceoverUiState.Idle,
            defaultNoiseCleanEnabled = false,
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
            onLoadProject = { retriedProjectId = it },
            onBack = { backClicked = true },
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
            KimoTheme {
                StudioShellScreen(
                    state = shellState,
                    timelineActions = timelineActions,
                    projectActions = projectActions
                )
            }
        }
        composeRule.waitForIdle()
        retriedProjectId = null
        composeRule.onNodeWithTag("studio_error_retry").assertIsDisplayed().performClick()
        assertEquals("proj_broken_42", retriedProjectId)

        composeRule.onNodeWithTag("studio_error_back").assertIsDisplayed().performClick()
        assertTrue(backClicked)
    }

    @Test
    fun canvasFullscreenPreviewButton_triggersCallback_andFullscreenLocksTransformGestures() {
        val videoAsset = MediaAsset(
            id = "ast_fs_1",
            uri = "content://kimo/fs.mp4",
            displayName = "Fullscreen.mp4",
            mediaType = MediaType.VIDEO,
            durationUs = 4_000_000L,
            width = 1080,
            height = 1920
        )
        val clip = EditorClip(
            id = "c_fs_vid",
            assetId = videoAsset.id,
            label = "Fullscreen.mp4",
            timelineStartUs = 0L,
            sourceStartUs = 0L,
            sourceEndUs = 4_000_000L
        )
        val project = EditorProject(
            id = "proj_fs",
            name = "Fullscreen Check",
            creationMode = CreationMode.BRAND_TEMPLATE,
            aspectRatio = AspectRatioPreset.PORTRAIT_9_16,
            targetResolution = ExportResolution.FHD_1080P,
            durationUs = 4_000_000L,
            assets = listOf(videoAsset),
            tracks = listOf(
                EditorTrack(
                    id = "t_fs_vid",
                    name = "Video",
                    type = TrackType.VIDEO,
                    clips = listOf(clip)
                )
            )
        )
        var toggledCount = 0
        var transformUpdates = 0

        composeRule.setContent {
            KimoTheme {
                StudioInteractiveCanvas(
                    project = project,
                    player = null,
                    hasPlayableComposition = false,
                    playheadUs = 0L,
                    activeAsset = videoAsset,
                    selectedTrackId = null,
                    selectedClipId = null,
                    activeSubtitleCue = null,
                    subtitleDisplayMode = SubtitleDisplayMode.ORIGINAL,
                    thumbnailsByAssetId = emptyMap(),
                    hapticsEnabled = false,
                    onSelectClip = { _, _ -> },
                    onBeginTransformEdit = {},
                    onUpdateTransform = { _, _ -> transformUpdates++ },
                    onResetTransform = {},
                    onDeleteAsset = { _, _ -> },
                    isFullscreen = false,
                    onToggleFullscreen = { toggledCount++ }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("canvas_fullscreen_preview_button")
            .assertIsDisplayed()
            .performClick()
        assertEquals(1, toggledCount)
        assertEquals(0, transformUpdates)
    }
}

package com.kimo.navigation
import com.kimo.core.ui.icons.NavigationIcons
import kotlinx.coroutines.launch

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.kimo.R
import com.kimo.core.model.AspectRatioPreset
import com.kimo.core.model.CreationMode
import com.kimo.core.model.ExportResolution
import com.kimo.core.model.ModelInstallStatus
import com.kimo.core.model.MotionTemplatePreset
import com.kimo.features.MainViewModel
import com.kimo.features.home.HomeCreationScreen
import com.kimo.features.models.ModelsScreen
import com.kimo.features.models.OnDemandModelDownloadSheet
import com.kimo.features.onboarding.ModelSetupScreen
import com.kimo.features.onboarding.OnboardingScreen
import com.kimo.features.projects.ProjectsScreen
import com.kimo.features.settings.AboutScreen
import com.kimo.features.settings.HelpScreen
import com.kimo.features.settings.PrivacyPolicyScreen
import com.kimo.features.settings.SettingsScreen
import com.kimo.features.settings.TermsOfUseScreen
import com.kimo.features.settings.ThirdPartyNoticesScreen
import com.kimo.feature.camera.presentation.CameraScreen
import com.kimo.feature.camera.presentation.CameraSettingsScreen
import com.kimo.feature.camera.presentation.CameraViewModel
import com.kimo.feature.camera.presentation.SavedStudioScreen
import com.kimo.core.ui.icons.AppIcons
import com.kimo.design.components.FloatingGlassBottomNavBar
import com.kimo.design.components.FloatingGlassNavItem
import com.kimo.feature.clipstudio.ClipStudioScreen
import com.kimo.feature.clipstudio.ClipStudioViewModel
import com.kimo.features.studio.StudioShellScreen
import com.kimo.features.templates.TemplatesScreen
import com.kimo.features.upload.BulkMediaUploadSheet

import com.kimo.features.ideas.IdeasHubScreen

private sealed interface UploadTargetContext {
    data object HomeNewProject : UploadTargetContext
    data class TemplateWithMedia(val preset: MotionTemplatePreset) : UploadTargetContext
    data class StudioInlineRow(val trackId: String?) : UploadTargetContext
    data class StudioStackLayer(val insertAtUs: Long) : UploadTargetContext
}

private data class PendingHomeDraft(
    val title: String = "",
    val notes: String = "",
    val mode: CreationMode = CreationMode.VIDEO_EDIT,
    val aspect: AspectRatioPreset = AspectRatioPreset.PORTRAIT_9_16,
    val resolution: ExportResolution = ExportResolution.FHD_1080P
)

private data class TopLevelNavItem(
    val route: Any,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val TOP_LEVEL_ITEMS = listOf(
    TopLevelNavItem(
        route = HomeRoute,
        labelRes = R.string.nav_dashboard,
        selectedIcon = NavigationIcons.DashboardSelected,
        unselectedIcon = NavigationIcons.Dashboard,
        testTag = "nav_tab_dashboard"
    ),
    TopLevelNavItem(
        route = ProjectsRoute,
        labelRes = R.string.nav_projects,
        selectedIcon = NavigationIcons.ProjectsGridSelected,
        unselectedIcon = NavigationIcons.ProjectsGrid,
        testTag = "nav_tab_projects"
    ),
    TopLevelNavItem(
        route = CameraCreateRoute,
        labelRes = R.string.nav_create,
        selectedIcon = NavigationIcons.CameraRingSelected,
        unselectedIcon = NavigationIcons.CameraRing,
        testTag = "nav_tab_create"
    ),
    TopLevelNavItem(
        route = IdeasRoute,
        labelRes = R.string.nav_ideas,
        selectedIcon = NavigationIcons.IdeasSelected,
        unselectedIcon = NavigationIcons.Ideas,
        testTag = "nav_tab_ideas"
    ),
    TopLevelNavItem(
        route = SettingsRoute,
        labelRes = R.string.nav_settings,
        selectedIcon = NavigationIcons.SettingsSelected,
        unselectedIcon = NavigationIcons.Settings,
        testTag = "nav_tab_settings"
    )
)

internal fun resolveInitialStartDestination(): Any = CameraCreateRoute

@Composable
private fun KimoCameraVisionSyncHost(
    viewModel: MainViewModel,
    cameraViewModel: CameraViewModel,
    selectedVisionModelId: String?
) {
    if (selectedVisionModelId == null) {
        androidx.compose.runtime.LaunchedEffect(Unit) {
            cameraViewModel.syncVisionModelSelection(viewModel.settings.value, viewModel.modelCatalog, emptySet())
        }
        return
    }
    val modelStates by viewModel.modelStates.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    androidx.compose.runtime.LaunchedEffect(selectedVisionModelId, modelStates) {
        val installedIds = modelStates
            .filter { it.installStatus == ModelInstallStatus.INSTALLED.name }
            .map { it.id }
            .toSet()
        cameraViewModel.syncVisionModelSelection(settings, viewModel.modelCatalog, installedIds)
    }
}

@Composable
private fun KimoOnDemandModelPromptHost(
    viewModel: MainViewModel,
    onOpenModelsLibrary: () -> Unit
) {
    val activePrompt by viewModel.onDemandModelPrompt.collectAsStateWithLifecycle()
    val prompt = activePrompt ?: return
    val modelStates by viewModel.modelStates.collectAsStateWithLifecycle()
    val modelDownloads by viewModel.modelDownloads.collectAsStateWithLifecycle()
    OnDemandModelDownloadSheet(
        prompt = prompt,
        modelStates = modelStates,
        modelDownloads = modelDownloads,
        onDownloadModel = viewModel::downloadModel,
        onCancelDownload = viewModel::cancelModelDownload,
        onDismiss = viewModel::dismissOnDemandModelPrompt,
        onOpenModelsLibrary = onOpenModelsLibrary
    )
}

@Composable
fun KimoApp(viewModel: MainViewModel) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    var showBulkUploadSheet by remember { mutableStateOf(false) }
    var showPromptCreationDrawer by remember { mutableStateOf(false) }
    var uploadTargetContext by remember { mutableStateOf<UploadTargetContext>(UploadTargetContext.HomeNewProject) }
    var pendingHomeDraft by remember { mutableStateOf(PendingHomeDraft()) }

    val cameraViewModel: CameraViewModel = androidx.lifecycle.viewmodel.compose.viewModel(
        factory = CameraViewModel.factory(viewModel.kimoContainer)
    )
    androidx.compose.runtime.LaunchedEffect(
        settings.cameraSoundsEnabled,
        settings.cameraZoomSoundEnabled,
        settings.cameraShutterSoundEnabled,
        settings.cameraRecordSoundEnabled,
        settings.cameraCountdownSoundEnabled
    ) {
        cameraViewModel.syncSoundSettings(settings)
    }
    KimoCameraVisionSyncHost(
        viewModel = viewModel,
        cameraViewModel = cameraViewModel,
        selectedVisionModelId = settings.selectedVisionModelId
    )
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val startDestination: Any = remember { resolveInitialStartDestination() }

    val inStudioFlow = currentDestination?.let { dest ->
        dest.hasRoute<StudioRoute>() || dest.hasRoute<ThumbnailStudioRoute>()
    } ?: false
    var wasInStudioFlow by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(inStudioFlow) {
        if (wasInStudioFlow && !inStudioFlow) {
            viewModel.releaseStudioEditorCaches()
        }
        wasInStudioFlow = inStudioFlow
    }

    val showTopLevelChrome = currentDestination?.let { dest ->
        dest.hasRoute<IdeasRoute>() ||
            dest.hasRoute<CameraCreateRoute>() ||
            dest.hasRoute<SavedRoute>() ||
            dest.hasRoute<TemplatesRoute>() ||
            dest.hasRoute<HomeRoute>() ||
            dest.hasRoute<ProjectsRoute>() ||
            dest.hasRoute<ClipStudioRoute>() ||
            dest.hasRoute<ModelsRoute>() ||
            dest.hasRoute<SettingsRoute>()
    } ?: false

    val coroutineScope = androidx.compose.runtime.rememberCoroutineScope()
    val preWarmCameraSession: () -> Unit = {
        if (!com.kimo.feature.camera.data.camera.CameraWarmupHolder.isWarmedUp()) {
            coroutineScope.launch(kotlinx.coroutines.Dispatchers.Default) {
                runCatching {
                    com.kimo.feature.camera.data.camera.CameraWarmupHolder.warmup(viewModel.kimoContainer.appContext)
                }
            }
        }
    }

    fun navigateTopLevel(route: Any) {
        if (route == CameraCreateRoute) {
            preWarmCameraSession()
        }
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp
        val isCameraActive = currentDestination?.hasRoute<CameraCreateRoute>() == true

        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            containerColor = if (isCameraActive) com.kimo.design.tokens.KimoDesign.colors.cameraTrayBackground else MaterialTheme.colorScheme.background,
            bottomBar = {
                if (showTopLevelChrome && !useNavigationRail) {
                    val dashboardLabel = stringResource(R.string.nav_dashboard)
                    val projectsLabel = stringResource(R.string.nav_projects)
                    val createLabel = stringResource(R.string.nav_create)
                    val ideasLabel = stringResource(R.string.nav_ideas)
                    val settingsLabel = stringResource(R.string.nav_settings)
                    val capsuleNavItems = remember(
                        dashboardLabel,
                        projectsLabel,
                        createLabel,
                        ideasLabel,
                        settingsLabel
                    ) {
                        listOf(
                            FloatingGlassNavItem(
                                id = "dashboard",
                                label = dashboardLabel,
                                selectedIcon = NavigationIcons.DashboardSelected,
                                unselectedIcon = NavigationIcons.Dashboard,
                                testTag = "nav_tab_dashboard"
                            ),
                            FloatingGlassNavItem(
                                id = "projects",
                                label = projectsLabel,
                                selectedIcon = NavigationIcons.ProjectsGridSelected,
                                unselectedIcon = NavigationIcons.ProjectsGrid,
                                testTag = "nav_tab_projects"
                            ),
                            FloatingGlassNavItem(
                                id = "camera",
                                label = createLabel,
                                selectedIcon = NavigationIcons.CameraRingSelected,
                                unselectedIcon = NavigationIcons.CameraRing,
                                testTag = "nav_tab_create"
                            ),
                            FloatingGlassNavItem(
                                id = "ideas",
                                label = ideasLabel,
                                selectedIcon = NavigationIcons.IdeasSelected,
                                unselectedIcon = NavigationIcons.Ideas,
                                testTag = "nav_tab_ideas"
                            ),
                            FloatingGlassNavItem(
                                id = "settings",
                                label = settingsLabel,
                                selectedIcon = NavigationIcons.SettingsSelected,
                                unselectedIcon = NavigationIcons.Settings,
                                testTag = "nav_tab_settings"
                            )
                        )
                    }
                    val selectedIndex = when {
                        currentDestination.hasRoute<HomeRoute>() ||
                            currentDestination.hasRoute<TemplatesRoute>() -> 0
                        currentDestination.hasRoute<ProjectsRoute>() -> 1
                        currentDestination.hasRoute<CameraCreateRoute>() -> 2
                        currentDestination.hasRoute<IdeasRoute>() ||
                            currentDestination.hasRoute<SavedRoute>() ||
                            currentDestination.hasRoute<ClipStudioRoute>() -> 3
                        currentDestination.hasRoute<SettingsRoute>() ||
                            currentDestination.hasRoute<ModelsRoute>() -> 4
                        else -> -1
                    }
                    FloatingGlassBottomNavBar(
                        items = capsuleNavItems,
                        selectedIndex = selectedIndex,
                        hapticsEnabled = settings.hapticsEnabled,
                        forceDarkChrome = isCameraActive,
                        onTabHoverOrPressStart = { idx ->
                            if (idx == 2) preWarmCameraSession()
                        },
                        onSelectIndex = { idx ->
                            val target: Any = when (idx) {
                                0 -> HomeRoute
                                1 -> ProjectsRoute
                                2 -> CameraCreateRoute
                                3 -> IdeasRoute
                                else -> SettingsRoute
                            }
                            navigateTopLevel(target)
                        }
                    )
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (showTopLevelChrome && useNavigationRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .statusBarsPadding()
                            .testTag("kimo_navigation_rail")
                    ) {
                        TOP_LEVEL_ITEMS.forEach { item ->
                            val selected = when (item.route) {
                                HomeRoute -> currentDestination.hasRoute<HomeRoute>() ||
                                    currentDestination.hasRoute<TemplatesRoute>()
                                IdeasRoute -> currentDestination.hasRoute<IdeasRoute>() ||
                                    currentDestination.hasRoute<SavedRoute>() ||
                                    currentDestination.hasRoute<ClipStudioRoute>()
                                SettingsRoute -> currentDestination.hasRoute<SettingsRoute>() ||
                                    currentDestination.hasRoute<ModelsRoute>()
                                else -> currentDestination.hasRoute(item.route::class)
                            }
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = stringResource(item.labelRes)
                                    )
                                },
                                label = { Text(stringResource(item.labelRes)) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primary,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = startDestination,
                    modifier = Modifier.weight(1f)
                ) {
                    composable<OnboardingRoute> {
                        OnboardingScreen(
                            onGetStarted = {
                                viewModel.completeOnboarding()
                                navController.navigate(CameraCreateRoute) {
                                    popUpTo<OnboardingRoute> { inclusive = true }
                                }
                            },
                            onExploreModels = {
                                navController.navigate(ModelSetupRoute)
                            }
                        )
                    }

                    composable<ModelSetupRoute> {
                        ModelSetupScreen(
                            starterModels = viewModel.modelCatalog.filter { it.isRecommendedStarter },
                            onBack = { navController.popBackStack() },
                            onContinue = {
                                viewModel.completeOnboarding()
                                navController.navigate(CameraCreateRoute) {
                                    popUpTo<OnboardingRoute> { inclusive = true }
                                }
                            }
                        )
                    }

                    composable<IdeasRoute> {
                        val projects by viewModel.projects.collectAsStateWithLifecycle()
                        IdeasHubScreen(
                            projects = projects,
                            templatePresets = viewModel.templatePresets,
                            cameraRepository = viewModel.kimoContainer.cameraStudioRepository,
                            hapticsEnabled = settings.hapticsEnabled,
                            onOpenCamera = { navigateTopLevel(CameraCreateRoute) },
                            onOpenImportMedia = {
                                pendingHomeDraft = PendingHomeDraft(
                                    aspect = settings.defaultAspectRatio,
                                    resolution = settings.defaultResolution
                                )
                                uploadTargetContext = UploadTargetContext.HomeNewProject
                                showBulkUploadSheet = true
                            },
                            onOpenProject = { projectId ->
                                navController.navigate(StudioRoute(projectId))
                            },
                            onOpenTakeInEditor = { take ->
                                cameraViewModel.openSavedTakeInEditor(take) { project ->
                                    navController.navigate(StudioRoute(project.id))
                                }
                            },
                            onLaunchCameraWithScript = { scriptId ->
                                cameraViewModel.openScriptInTeleprompter(scriptId)
                                navigateTopLevel(CameraCreateRoute)
                            },
                            onLaunchCameraWithFilter = { filterId ->
                                cameraViewModel.selectFilter(filterId)
                                navigateTopLevel(CameraCreateRoute)
                            },
                            onUseTemplate = { preset ->
                                uploadTargetContext = UploadTargetContext.TemplateWithMedia(preset)
                                showBulkUploadSheet = true
                            },
                            onOpenSavedVault = {
                                navController.navigate(SavedRoute) { launchSingleTop = true }
                            },
                            onOpenClipStudio = {
                                navController.navigate(ClipStudioRoute) { launchSingleTop = true }
                            },
                            onOpenSettings = { navigateTopLevel(SettingsRoute) },
                            onSyncShotListToStoryboard = { title, lines ->
                                cameraViewModel.importShotListNoteToStoryboard(title, lines)
                                navigateTopLevel(CameraCreateRoute)
                            },
                            modifier = Modifier.statusBarsPadding()
                        )
                    }

                    composable<CameraCreateRoute> {
                        CameraScreen(
                            viewModel = cameraViewModel,
                            hapticsEnabled = settings.hapticsEnabled,
                            onImportMediaToEditor = {
                                pendingHomeDraft = PendingHomeDraft(
                                    aspect = settings.defaultAspectRatio,
                                    resolution = settings.defaultResolution
                                )
                                uploadTargetContext = UploadTargetContext.HomeNewProject
                                showBulkUploadSheet = true
                            },
                            onOpenAiModels = { viewModel.openOnDemandModelPromptForVision() },
                            onOpenCameraSettings = { navController.navigate(CameraSettingsRoute) },
                            onOpenProjectInEditor = { projectId ->
                                navController.navigate(StudioRoute(projectId))
                            }
                        )
                    }

                    composable<CameraSettingsRoute> {
                        CameraSettingsScreen(
                            cameraViewModel = cameraViewModel,
                            appSettings = settings,
                            onSetCameraSoundsEnabled = viewModel::setCameraSoundsEnabled,
                            onSetCameraZoomSoundEnabled = viewModel::setCameraZoomSoundEnabled,
                            onSetCameraShutterSoundEnabled = viewModel::setCameraShutterSoundEnabled,
                            onSetCameraRecordSoundEnabled = viewModel::setCameraRecordSoundEnabled,
                            onSetCameraCountdownSoundEnabled = viewModel::setCameraCountdownSoundEnabled,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable<SavedRoute> {
                        val projects by viewModel.projects.collectAsStateWithLifecycle()
                        SavedStudioScreen(
                            projects = projects,
                            templatePresets = viewModel.templatePresets,
                            cameraRepository = viewModel.kimoContainer.cameraStudioRepository,
                            hapticsEnabled = settings.hapticsEnabled,
                            onOpenProject = { projectId ->
                                navController.navigate(StudioRoute(projectId))
                            },
                            onDeleteProject = viewModel::deleteProject,
                            onDuplicateProject = viewModel::duplicateProject,
                            onToggleProjectFavorite = viewModel::toggleProjectFavorite,
                            onOpenTakeInEditor = { take ->
                                cameraViewModel.openSavedTakeInEditor(take) { project ->
                                    navController.navigate(StudioRoute(project.id))
                                }
                            },
                            onLaunchCameraWithScript = { scriptId ->
                                cameraViewModel.openScriptInTeleprompter(scriptId)
                                navigateTopLevel(CameraCreateRoute)
                            },
                            onLaunchCameraWithFilter = { filterId ->
                                cameraViewModel.selectFilter(filterId)
                                navigateTopLevel(CameraCreateRoute)
                            },
                            onUseTemplate = { preset ->
                                uploadTargetContext = UploadTargetContext.TemplateWithMedia(preset)
                                showBulkUploadSheet = true
                            },
                            onOpenImportMedia = {
                                pendingHomeDraft = PendingHomeDraft(
                                    aspect = settings.defaultAspectRatio,
                                    resolution = settings.defaultResolution
                                )
                                uploadTargetContext = UploadTargetContext.HomeNewProject
                                showBulkUploadSheet = true
                            },
                            onOpenClipStudio = { navigateTopLevel(ClipStudioRoute) },
                            onOpenAiModels = { navigateTopLevel(ModelsRoute) },
                            onOpenSettings = { navigateTopLevel(SettingsRoute) },
                            modifier = Modifier.statusBarsPadding()
                        )
                    }

                    composable<HomeRoute> {
                        val projects by viewModel.projects.collectAsStateWithLifecycle()
                        val modelStates by viewModel.modelStates.collectAsStateWithLifecycle()
                        val stagedMedia by viewModel.stagedMedia.collectAsStateWithLifecycle()
                        val cameraTakes by viewModel.kimoContainer.cameraStudioRepository.recordingsFlow
                            .collectAsStateWithLifecycle(initialValue = emptyList())
                        HomeCreationScreen(
                            settings = settings,
                            recentProjects = projects,
                            modelCatalog = viewModel.modelCatalog,
                            modelStates = modelStates,
                            stagedMediaCount = stagedMedia.size,
                            onOpenBulkUpload = {
                                pendingHomeDraft = PendingHomeDraft(
                                    aspect = settings.defaultAspectRatio,
                                    resolution = settings.defaultResolution
                                )
                                uploadTargetContext = UploadTargetContext.HomeNewProject
                                showBulkUploadSheet = true
                            },
                            onCreateProject = { title, notes, mode, aspect, resolution, noiseClean, presetId ->
                                if (stagedMedia.isNotEmpty()) {
                                    viewModel.createProjectFromStagedMedia(
                                        name = title,
                                        notes = notes,
                                        creationMode = mode,
                                        aspectRatio = aspect,
                                        resolution = resolution,
                                        autoEditMode = noiseClean,
                                        presetId = presetId
                                    ) { createdId ->
                                        navController.navigate(StudioRoute(createdId))
                                    }
                                } else {
                                    // Strict media-required gate: never load an empty editor without uploaded files.
                                    pendingHomeDraft = PendingHomeDraft(
                                        title = title,
                                        notes = notes,
                                        mode = mode,
                                        aspect = aspect,
                                        resolution = resolution
                                    )
                                    uploadTargetContext = UploadTargetContext.HomeNewProject
                                    showBulkUploadSheet = true
                                }
                            },
                            onOpenProject = { projectId ->
                                navController.navigate(StudioRoute(projectId))
                            },
                            onViewAllProjects = {
                                navigateTopLevel(ProjectsRoute)
                            },
                            onSelectAsrModel = viewModel::setSelectedAsrModelId,
                            onSelectVisionModel = viewModel::setSelectedVisionModelId,
                            recentTakes = cameraTakes,
                            onLaunchProCamera = {
                                cameraViewModel.setCaptureMode(com.kimo.feature.camera.domain.model.CameraCaptureMode.PRO)
                                navigateTopLevel(CameraCreateRoute)
                            },
                            onLaunchTeleprompter = {
                                cameraViewModel.updateTeleprompter { it.copy(visible = true) }
                                navigateTopLevel(CameraCreateRoute)
                            },
                            onSendToTeleprompter = { draftText ->
                                cameraViewModel.launchTeleprompterWithDraftText(draftText)
                                navigateTopLevel(CameraCreateRoute)
                            },
                            onOpenTemplates = {
                                navController.navigate(TemplatesRoute) { launchSingleTop = true }
                            },
                            onOpenTakeInEditor = { take ->
                                cameraViewModel.openSavedTakeInEditor(take) { project ->
                                    navController.navigate(StudioRoute(project.id))
                                }
                            },
                            modifier = Modifier.statusBarsPadding()
                        )
                    }

                    composable<ProjectsRoute> {
                        val projects by viewModel.projects.collectAsStateWithLifecycle()
                        val cameraTakes by viewModel.kimoContainer.cameraStudioRepository.recordingsFlow
                            .collectAsStateWithLifecycle(initialValue = emptyList())
                        ProjectsScreen(
                            projects = projects,
                            hapticsEnabled = settings.hapticsEnabled,
                            onNewProject = { showPromptCreationDrawer = true },
                            onOpenUploadDrawer = {
                                pendingHomeDraft = PendingHomeDraft(
                                    aspect = settings.defaultAspectRatio,
                                    resolution = settings.defaultResolution
                                )
                                uploadTargetContext = UploadTargetContext.HomeNewProject
                                showBulkUploadSheet = true
                            },
                            onOpenPromptDrawer = { showPromptCreationDrawer = true },
                            onOpenCamera = { navigateTopLevel(CameraCreateRoute) },
                            onOpenTemplates = { navController.navigate(TemplatesRoute) { launchSingleTop = true } },
                            onOpenProject = { projectId ->
                                navController.navigate(StudioRoute(projectId))
                            },
                            onOpenThumbnailStudio = { projectId ->
                                viewModel.loadProject(projectId)
                                navController.navigate(ThumbnailStudioRoute(projectId = projectId, playheadUs = 0L))
                            },
                            onToggleFavorite = viewModel::toggleProjectFavorite,
                            onRenameProject = viewModel::renameProject,
                            onDuplicateProject = viewModel::duplicateProject,
                            onDeleteProject = viewModel::deleteProject,
                            onSetProjectFolder = viewModel::setProjectFolder,
                            onBackupProjectToUri = viewModel::exportProjectBackupToUri,
                            onImportProjectBackupUri = { uri ->
                                viewModel.importProjectBackupFromUri(uri) { importedId ->
                                    navController.navigate(StudioRoute(importedId))
                                }
                            },
                            cameraTakes = cameraTakes,
                            onCreateProjectFromTakes = { chosen ->
                                cameraViewModel.openMultipleTakesInEditor(
                                    takes = chosen,
                                    projectName = "Camera Takes (${chosen.size})"
                                ) { project ->
                                    navController.navigate(StudioRoute(project.id))
                                }
                            },
                            onBranchProjectCutB = viewModel::branchProjectCutB,
                            modifier = Modifier.statusBarsPadding()
                        )
                    }

                    composable<TemplatesRoute> {
                        val projects by viewModel.projects.collectAsStateWithLifecycle()
                        val stagedMedia by viewModel.stagedMedia.collectAsStateWithLifecycle()
                        val templatePreviewModel: Any? = remember(projects, stagedMedia) {
                            val projectThumb = projects.firstOrNull { !it.thumbnailUri.isNullOrBlank() }?.thumbnailUri
                            when {
                                !projectThumb.isNullOrBlank() && projectThumb.startsWith("/") ->
                                    java.io.File(projectThumb).takeIf { it.exists() }
                                !projectThumb.isNullOrBlank() -> runCatching { android.net.Uri.parse(projectThumb) }.getOrNull()
                                else -> stagedMedia.firstOrNull()?.let { item ->
                                    item.previewPath?.let { java.io.File(it).takeIf { f -> f.exists() } }
                                        ?: item.uriString.takeIf { it.isNotBlank() }?.let { runCatching { android.net.Uri.parse(it) }.getOrNull() }
                                }
                            }
                        }
                        TemplatesScreen(
                            presets = viewModel.templatePresets,
                            hapticsEnabled = settings.hapticsEnabled,
                            userPreviewModel = templatePreviewModel,
                            onUsePreset = { preset ->
                                if (stagedMedia.isNotEmpty()) {
                                    viewModel.createProjectFromStagedMedia(
                                        name = preset.name,
                                        notes = preset.description,
                                        creationMode = CreationMode.BRAND_TEMPLATE,
                                        aspectRatio = preset.defaultAspect,
                                        resolution = settings.defaultResolution,
                                        autoEditMode = settings.defaultNoiseCleanEnabled,
                                        presetId = preset.id
                                    ) { createdId ->
                                        navController.navigate(StudioRoute(createdId))
                                    }
                                } else {
                                    // Templates also require at least one uploaded file before opening the Studio Editor.
                                    uploadTargetContext = UploadTargetContext.TemplateWithMedia(preset)
                                    showBulkUploadSheet = true
                                }
                            },
                            onUseRecordingPreset = { rec ->
                                cameraViewModel.applyRecordingPreset(
                                    resolution = rec.resolution,
                                    fps = rec.fps,
                                    speed = rec.speed,
                                    filterId = rec.filterId,
                                    label = rec.title
                                )
                                navigateTopLevel(CameraCreateRoute)
                            },
                            onUseStoryboardPack = { pack ->
                                cameraViewModel.loadStoryboardTemplate(pack.title, pack.scenes)
                                navigateTopLevel(CameraCreateRoute)
                            },
                            onUseColorPreset = { filterId ->
                                cameraViewModel.selectFilter(filterId)
                                navigateTopLevel(CameraCreateRoute)
                            },
                            modifier = Modifier.statusBarsPadding()
                        )
                    }

                    composable<ModelsRoute> {
                        val modelStates by viewModel.modelStates.collectAsStateWithLifecycle()
                        val modelDownloads by viewModel.modelDownloads.collectAsStateWithLifecycle()
                        val modelStorageBytes by viewModel.modelStorageBytes.collectAsStateWithLifecycle()
                        val studioNotification by viewModel.studioNotification.collectAsStateWithLifecycle()
                        ModelsScreen(
                            catalog = viewModel.modelCatalog,
                            modelStates = modelStates,
                            modelDownloads = modelDownloads,
                            storageUsedBytes = modelStorageBytes,
                            wifiOnlyDownloads = settings.wifiOnlyDownloads,
                            notification = studioNotification,
                            hapticsEnabled = settings.hapticsEnabled,
                            onDownloadModel = viewModel::downloadModel,
                            onCancelDownload = viewModel::cancelModelDownload,
                            onVerifyModel = viewModel::verifyModel,
                            onDeleteModel = viewModel::deleteModel,
                            onDismissNotification = viewModel::dismissStudioNotification,
                            modifier = Modifier.statusBarsPadding()
                        )
                    }

                    composable<ClipStudioRoute> {
                        val clipStudioViewModel: ClipStudioViewModel = androidx.lifecycle.viewmodel.compose.viewModel(
                            factory = ClipStudioViewModel.factory(viewModel.kimoContainer)
                        )
                        ClipStudioScreen(
                            viewModel = clipStudioViewModel,
                            hapticsEnabled = settings.hapticsEnabled,
                            onOpenMontageProject = { projectId ->
                                navController.navigate(StudioRoute(projectId))
                            },
                            modifier = Modifier.statusBarsPadding()
                        )
                    }

                    composable<SettingsRoute> {
                        var cacheUsageMb by remember { mutableStateOf(0L) }
                        androidx.compose.runtime.LaunchedEffect(Unit) {
                            cacheUsageMb = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                viewModel.currentCacheUsageMb()
                            }
                        }
                        SettingsScreen(
                            settings = settings,
                            onThemeModeChange = viewModel::setThemeMode,
                            onDynamicColorChange = viewModel::setDynamicColor,
                            onAccentPaletteChange = viewModel::setAccentPalette,
                            onCustomAccentChange = viewModel::setCustomAccentArgb,
                            selectedAsrModelLabel = viewModel.selectedAsrModelSpec()?.name,
                            selectedVisionModelLabel = viewModel.selectedVisionModelSpec()?.name,
                            onChooseAsrModel = viewModel::openOnDemandModelPromptForAsr,
                            onClearAsrModel = { viewModel.setSelectedAsrModelId(null) },
                            onChooseVisionModel = viewModel::openOnDemandModelPromptForVision,
                            onClearVisionModel = { viewModel.setSelectedVisionModelId(null) },
                            onDefaultAspectChange = viewModel::setDefaultAspectRatio,
                            onDefaultResolutionChange = viewModel::setDefaultResolution,
                            onDefaultFpsChange = viewModel::setDefaultFps,
                            onDefaultNoiseCleanChange = viewModel::setDefaultNoiseCleanEnabled,
                            onDefaultNoisePresetChange = viewModel::setDefaultNoiseCleanPreset,
                            onTimelineSnapChange = viewModel::setTimelineSnapEnabled,
                            onHapticsChange = viewModel::setHapticsEnabled,
                            onReducedMotionChange = viewModel::setReducedMotion,
                            onWifiOnlyChange = viewModel::setWifiOnlyDownloads,
                            onInferenceThreadsChange = viewModel::setInferenceThreads,
                            onCameraSoundsChange = viewModel::setCameraSoundsEnabled,
                            onCameraZoomSoundChange = viewModel::setCameraZoomSoundEnabled,
                            onCameraShutterSoundChange = viewModel::setCameraShutterSoundEnabled,
                            onCameraRecordSoundChange = viewModel::setCameraRecordSoundEnabled,
                            onCameraCountdownSoundChange = viewModel::setCameraCountdownSoundEnabled,
                            onOptimizeForFasterEditingChange = viewModel::setOptimizeForFasterEditing,
                            onAutoSaveExportsToGalleryChange = viewModel::setAutoSaveExportsToGallery,
                            onShowTimelineWaveformsChange = viewModel::setShowTimelineWaveforms,
                            onPreviewFrameRateCapChange = viewModel::setPreviewFrameRateCap,
                            onOpenHelp = { navController.navigate(HelpRoute) { launchSingleTop = true } },
                            onOpenAbout = { navController.navigate(AboutRoute) { launchSingleTop = true } },
                            cacheUsageMb = cacheUsageMb,
                            onCacheLimitChange = { limit ->
                                viewModel.setCacheLimitMb(limit)
                                coroutineScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                    val updated = viewModel.currentCacheUsageMb()
                                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                                        cacheUsageMb = updated
                                    }
                                }
                            },
                            onClearTemporaryCache = {
                                viewModel.clearTemporaryCache {
                                    coroutineScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                        val updated = viewModel.currentCacheUsageMb()
                                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                                            cacheUsageMb = updated
                                        }
                                    }
                                }
                            },
                            onExportSettingsBackup = viewModel::exportSettingsAndPresetsToUri,
                            onImportSettingsBackup = viewModel::importSettingsAndPresetsFromUri,
                            modifier = Modifier.statusBarsPadding()
                        )
                    }

                    composable<HelpRoute> {
                        HelpScreen(
                            hapticsEnabled = settings.hapticsEnabled,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable<AboutRoute> {
                        AboutScreen(
                            hapticsEnabled = settings.hapticsEnabled,
                            onOpenTerms = { navController.navigate(TermsOfUseRoute) { launchSingleTop = true } },
                            onOpenThirdPartyNotices = { navController.navigate(ThirdPartyNoticesRoute) { launchSingleTop = true } },
                            onOpenPrivacyPolicy = { navController.navigate(PrivacyPolicyRoute) { launchSingleTop = true } },
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable<TermsOfUseRoute> {
                        TermsOfUseScreen(
                            hapticsEnabled = settings.hapticsEnabled,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable<ThirdPartyNoticesRoute> {
                        ThirdPartyNoticesScreen(
                            hapticsEnabled = settings.hapticsEnabled,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable<PrivacyPolicyRoute> {
                        PrivacyPolicyScreen(
                            hapticsEnabled = settings.hapticsEnabled,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable<StudioRoute> { backStackEntry ->
                        val route = backStackEntry.toRoute<StudioRoute>()
                        val activeProjectState by viewModel.activeProjectState.collectAsStateWithLifecycle()
                        val thumbnailsByAssetId by viewModel.thumbnailsByAssetId.collectAsStateWithLifecycle()
                        val waveformsByKey by viewModel.waveformsByKey.collectAsStateWithLifecycle()
                        val fillerRemovalUiState by viewModel.fillerRemovalUiState.collectAsStateWithLifecycle()
                        val copiedKeyframes by viewModel.copiedKeyframes.collectAsStateWithLifecycle()
                        val missingAssetIds by viewModel.missingAssetIds.collectAsStateWithLifecycle()
                        val selectedTrackId by viewModel.selectedTrackId.collectAsStateWithLifecycle()
                        val selectedClipId by viewModel.selectedClipId.collectAsStateWithLifecycle()
                        val mediaLibraryState by viewModel.mediaLibraryState.collectAsStateWithLifecycle()
                        val selectedMediaState by viewModel.selectedMediaState.collectAsStateWithLifecycle()
                        val previewSelectionState by viewModel.previewSelectionState.collectAsStateWithLifecycle()
                        val canUndo by viewModel.canUndo.collectAsStateWithLifecycle()
                        val canRedo by viewModel.canRedo.collectAsStateWithLifecycle()
                        val editHistoryEntries by viewModel.editHistoryEntries.collectAsStateWithLifecycle()
                        val projectCheckpoints by viewModel.projectCheckpoints.collectAsStateWithLifecycle()
                        val pendingRecoveryDraft by viewModel.pendingRecoveryDraft.collectAsStateWithLifecycle()
                        val timelineZoom by viewModel.timelineZoom.collectAsStateWithLifecycle()
                        val studioNotification by viewModel.studioNotification.collectAsStateWithLifecycle()
                        val exportState by viewModel.exportState.collectAsStateWithLifecycle()
                        val defaultBrandKit by viewModel.defaultBrandKit.collectAsStateWithLifecycle()
                        val aiAnalysisMode by viewModel.aiAnalysisMode.collectAsStateWithLifecycle()
                        val aiAnalysisState by viewModel.aiAnalysisState.collectAsStateWithLifecycle()
                        val asrMode by viewModel.asrMode.collectAsStateWithLifecycle()
                        val asrLanguage by viewModel.asrLanguage.collectAsStateWithLifecycle()
                        val captionConfig by viewModel.captionConfig.collectAsStateWithLifecycle()
                        val asrState by viewModel.asrUiState.collectAsStateWithLifecycle()
                        val translationMode by viewModel.translationMode.collectAsStateWithLifecycle()
                        val targetTranslationLanguage by viewModel.targetTranslationLanguage.collectAsStateWithLifecycle()
                        val subtitleDisplayMode by viewModel.subtitleDisplayMode.collectAsStateWithLifecycle()
                        val translationState by viewModel.translationUiState.collectAsStateWithLifecycle()
                        val voiceoverState by viewModel.voiceoverUiState.collectAsStateWithLifecycle()
                        val voiceoverRecordingState by viewModel.voiceoverRecordingState.collectAsStateWithLifecycle()
                        val timelineRippleEnabled by viewModel.timelineRippleEnabled.collectAsStateWithLifecycle()
                        StudioShellScreen(
                            state = com.kimo.features.studio.StudioShellState(
                                projectId = route.projectId,
                                projectState = activeProjectState,
                                thumbnailsByAssetId = thumbnailsByAssetId,
                                waveformsByKey = waveformsByKey,
                                missingAssetIds = missingAssetIds,
                                selectedTrackId = selectedTrackId,
                                selectedClipId = selectedClipId,
                                canUndo = canUndo,
                                canRedo = canRedo,
                                timelineZoom = timelineZoom,
                                initialTimelineHeightFraction = settings.timelineHeightFraction,
                                optimizeForFasterEditing = settings.optimizeForFasterEditing,
                                previewFrameRateCap = settings.previewFrameRateCap,
                                showTimelineWaveforms = settings.showTimelineWaveforms,
                                notification = studioNotification,
                                exportState = exportState,
                                deviceCodecProfile = viewModel.deviceCodecProfile,
                                aiAnalysisMode = aiAnalysisMode,
                                aiAnalysisState = aiAnalysisState,
                                asrMode = asrMode,
                                asrLanguage = asrLanguage,
                                asrState = asrState,
                                translationMode = translationMode,
                                targetTranslationLanguage = targetTranslationLanguage,
                                subtitleDisplayMode = subtitleDisplayMode,
                                translationState = translationState,
                                voiceoverState = voiceoverState,
                                voiceoverRecordingState = voiceoverRecordingState,
                                defaultNoiseCleanEnabled = settings.defaultNoiseCleanEnabled,
                                defaultNoiseCleanPreset = settings.defaultNoiseCleanPreset,
                                defaultBrandKit = defaultBrandKit,
                                hapticsEnabled = settings.hapticsEnabled,
                                fillerRemovalUiState = fillerRemovalUiState,
                                copiedKeyframesCount = copiedKeyframes.size,
                                snapEnabled = settings.timelineSnapEnabled,
                                rippleEnabled = timelineRippleEnabled,
                                captionConfig = captionConfig,
                                shrutiModelInstalled = viewModel.isSelectedAsrModelInstalled(),
                                selectedAsrModelName = viewModel.selectedAsrModelSpec()?.name,
                                translationModelInstalled = viewModel.hasTranslationModelInstalled(),
                                mediaLibraryState = mediaLibraryState,
                                selectedMediaState = selectedMediaState,
                                previewSelectionState = previewSelectionState,
                                editHistoryEntries = editHistoryEntries,
                                projectCheckpoints = projectCheckpoints,
                                pendingRecoveryDraft = pendingRecoveryDraft
                            ),
                            timelineActions = com.kimo.features.studio.StudioTimelineActions(
                                onTimelineHeightFractionChange = viewModel::setTimelineHeightFraction,
                                onToggleOptimizeForFasterEditing = viewModel::setOptimizeForFasterEditing,
                                onUpdateAspect = viewModel::updateActiveProjectAspect,
                                onUpdateCustomAspect = viewModel::updateActiveProjectCustomAspect,
                                onUpdateNotes = viewModel::updateActiveProjectNotes,
                                onUpdateNoiseClean = viewModel::updateActiveProjectNoiseClean,
                                onUpdateAudioEnhancement = viewModel::updateActiveProjectAudioEnhancement,
                                onCaptureNoiseProfile = viewModel::captureNoiseProfileForActiveAudio,
                                onResetAudioDenoise = viewModel::resetAudioDenoiseSpec,
                                onStartVoiceoverRecord = viewModel::startLiveVoiceoverRecording,
                                onPauseVoiceoverRecord = viewModel::pauseLiveVoiceoverRecording,
                                onResumeVoiceoverRecord = viewModel::resumeLiveVoiceoverRecording,
                                onStopVoiceoverRecord = viewModel::stopLiveVoiceoverRecording,
                                onToggleVoiceoverRecordPreview = viewModel::toggleLiveVoiceoverPreview,
                                onDiscardVoiceoverRecord = viewModel::discardLiveVoiceoverRecording,
                                onSaveVoiceoverRecordingToTimeline = viewModel::saveRecordedVoiceoverToTimeline,
                                onAddSoundLibraryItem = viewModel::addSoundLibraryItemToTimeline,
                                onUpdateTrackVolume = viewModel::updateTrackVolume,
                                onGenerateVoiceover = viewModel::generateOfflineVoiceover,
                                onSelectClip = viewModel::selectClip,
                                onTimelineZoomChange = viewModel::setTimelineZoom,
                                onUndo = viewModel::undo,
                                onRedo = viewModel::redo,
                                onMoveClip = { trackId, clipId, newStartUs, playheadUs ->
                                    viewModel.moveClip(trackId, clipId, newStartUs, playheadUs)
                                },
                                onMoveClipAcrossTracks = viewModel::moveClipAcrossTracks,
                                onShiftClipLayerOrder = viewModel::shiftSelectedClipLayerOrder,
                                onReorderClipInTrack = viewModel::reorderClipInTrack,
                                onTrimClipStart = viewModel::trimClipStart,
                                onTrimClipEnd = viewModel::trimClipEnd,
                                onSplitAtPlayhead = viewModel::splitSelectedOrActiveClipAtPlayhead,
                                onDuplicateSelectedClip = viewModel::duplicateSelectedClip,
                                onDeleteSelectedClip = viewModel::deleteSelectedClip,
                                onDeleteClipById = viewModel::deleteClipById,
                                onUpdateSelectedClipLabel = viewModel::updateSelectedClipLabel,
                                onUpdateSelectedClipSpeed = viewModel::updateSelectedClipSpeed,
                                onUpdateSelectedClipSpeedRamp = viewModel::updateSelectedClipSpeedRamp,
                                onAddTextOverlay = viewModel::addTextOverlay,
                                onUpdateSelectedClipTextStyle = viewModel::updateSelectedClipTextStyle,
                                onUpdateSelectedClipTransitions = viewModel::updateSelectedClipTransitions,
                                onPreviewSelectedClipTransitions = viewModel::previewSelectedClipTransitions,
                                onApplyTransitionToAllCuts = viewModel::applyTransitionToAllCuts,
                                onUpdateProjectVideoFormat = viewModel::updateProjectVideoFormat,
                                onUpdateProjectFrame = viewModel::updateActiveProjectFrame,
                                onUpdateProjectSplitCollage = viewModel::updateActiveProjectSplitCollage,
                                onExtractAudioFromVideo = viewModel::extractAudioFromSelectedVideoClip,
                                onBeginTransformEdit = viewModel::pushTransformUndoSnapshot,
                                onUpdateSelectedTransform = viewModel::updateSelectedClipTransform,
                                onResetSelectedTransform = viewModel::resetSelectedClipTransform,
                                onResetTransformProperty = viewModel::resetSelectedClipTransformProperty,
                                onUpdateSelectedImageDurationUs = viewModel::updateSelectedClipImageDurationUs,
                                onUpdateSelectedImageStyle = viewModel::updateSelectedClipImageStyle,
                                onApplyKenBurnsPreset = viewModel::applyKenBurnsPresetToSelectedClip,
                                onAddStickerGraphic = viewModel::addStickerGraphicToTimeline,
                                onAddStudioAsset = viewModel::addStudioAssetToTimeline,
                                onResetClipEffects = viewModel::resetSelectedClipEffects,
                                onUpdateColorGrade = viewModel::updateSelectedClipColorGrade,
                                onApplyColorGradeToAllClips = viewModel::applyColorGradeToAllClips,
                                onResetColorGrade = viewModel::resetSelectedClipColorGrade,
                                onSaveCustomColorPreset = viewModel::saveCustomColorPreset,
                                onImportCubeLut = viewModel::importCubeLutToSelectedClip,
                                onToggleTrackVisibility = viewModel::toggleTrackVisibility,
                                onToggleTrackMute = viewModel::toggleTrackMute,
                                onToggleTrackLock = viewModel::toggleTrackLock,
                                onApplyMotionPreset = viewModel::applyMotionPresetToSelectedClip,
                                onApplyMotionRecipe = viewModel::applyMotionRecipeToSelectedClip,
                                onUpdateMotionRecipeParams = viewModel::updateSelectedClipMotionRecipeParams,
                                onPreviewMotionRecipeParams = viewModel::previewSelectedClipMotionRecipeParams,
                                onToggleKeyframeAtPlayhead = viewModel::toggleKeyframeAtPlayhead,
                                onAddKeyframeAtPlayhead = viewModel::addKeyframeAtPlayhead,
                                onRemoveKeyframesNearPlayhead = viewModel::removeKeyframesNearPlayhead,
                                onCopyKeyframesAtPlayhead = viewModel::copyKeyframesAtPlayhead,
                                onPasteKeyframesAtPlayhead = viewModel::pasteKeyframesAtPlayhead,
                                onDeleteKeyframeById = viewModel::deleteKeyframeById,
                                onResetKeyframeProperty = viewModel::resetKeyframeProperty,
                                onUpdateSelectedClipEasing = viewModel::updateSelectedClipEasingCurve,
                                onToggleVisualEffect = viewModel::toggleVisualEffectOnSelectedClip,
                                onUpdateVisualEffectIntensity = viewModel::updateVisualEffectIntensity,
                                onPreviewVisualEffectIntensity = viewModel::previewVisualEffectIntensity,
                                onToggleSnap = viewModel::setTimelineSnapEnabled,
                                onToggleRipple = viewModel::setTimelineRippleEnabled,
                                onSaveDoodleClip = viewModel::addOrUpdateDoodleClip,
                                onInsertFreezeFrameAtPlayhead = { playheadUs ->
                                    viewModel.insertFreezeFrameAtPlayhead(playheadUs)
                                },
                                onRelinkOrDetachAudio = { viewModel.relinkOrDetachSelectedClipAudio() },
                                onPlayheadChanged = viewModel::updateStudioPlayheadUs,
                                onUpdateClipCutout = viewModel::updateSelectedClipCutout,
                                onUpdateClipRestyle = viewModel::updateSelectedClipRestyle,
                                onSlipSelectedClipSourceWindow = viewModel::slipSelectedClipSourceWindow,
                                onToggleSelectedClipMirror = viewModel::toggleSelectedClipMirror,
                                onDetectBeatsForSelectedClip = viewModel::detectBeatsForSelectedClip,
                                onSplitClipAtNextBeat = viewModel::splitClipAtNextBeat
                            ),
                            projectActions = com.kimo.features.studio.StudioProjectActions(
                                onLoadProject = viewModel::loadProject,
                                onBack = { navController.popBackStack() },
                                onOpenBulkUploadInline = { trackId ->
                                    uploadTargetContext = UploadTargetContext.StudioInlineRow(trackId)
                                    showBulkUploadSheet = true
                                },
                                onOpenBulkUploadStack = { insertAtUs ->
                                    uploadTargetContext = UploadTargetContext.StudioStackLayer(insertAtUs)
                                    showBulkUploadSheet = true
                                },
                                onRelinkAsset = viewModel::relinkMissingAsset,
                                onRenameProject = viewModel::renameProject,
                                onFlushPendingSave = viewModel::flushPendingProjectSave,
                                onAnalyzeFillers = viewModel::analyzeFillersForProject,
                                onToggleFillerCandidateAccepted = viewModel::toggleFillerCandidateAccepted,
                                onSetAllFillerCandidatesAccepted = viewModel::setAllFillerCandidatesAccepted,
                                onTogglePreserveMusicAndVoiceoverForFillers = viewModel::setPreserveMusicAndVoiceoverForFillers,
                                onApplyAcceptedFillerCuts = viewModel::applyAcceptedFillerCuts,
                                onUndoAllFillerCuts = viewModel::undoAllFillerCuts,
                                onApplyBrandKit = viewModel::applyBrandKit,
                                onImportBrandLogo = viewModel::importBrandLogo,
                                onSetAiAnalysisMode = viewModel::setAiAnalysisMode,
                                onRunAiAnalysis = viewModel::analyzeSelectedOrFirstAsset,
                                onApplyAiSmartFraming = viewModel::applyAiSmartFramingAndMotion,
                                onApplyAiSmartCut = viewModel::applyAiSmartCut,
                                onSetAsrMode = viewModel::setAsrMode,
                                onSetAsrLanguage = viewModel::setAsrLanguage,
                                onCaptionConfigChange = viewModel::updateCaptionConfig,
                                onGenerateSubtitles = viewModel::generateAutoSubtitles,
                                onAddManualSubtitleCue = viewModel::addManualSubtitleCue,
                                onImportSubtitleCues = viewModel::importSubtitleCues,
                                onUpdateSubtitleCue = viewModel::updateSubtitleCue,
                                onDeleteSubtitleCue = viewModel::deleteSubtitleCue,
                                onSetTranslationMode = viewModel::setTranslationMode,
                                onSetTargetTranslationLanguage = viewModel::setTargetTranslationLanguage,
                                onSetSubtitleDisplayMode = viewModel::setSubtitleDisplayMode,
                                onTranslateSubtitles = viewModel::translateProjectSubtitles,
                                onUpdateSubtitleCueTranslation = viewModel::updateSubtitleCueTranslation,
                                onClearSubtitleTranslations = viewModel::clearSubtitleTranslations,
                                onUpdateSubtitleStyle = viewModel::updateSubtitleStyle,
                                onApplySubtitlePreset = viewModel::applySubtitlePreset,
                                onShowStudioNotification = viewModel::showStudioNotification,
                                onStartMp4Export = viewModel::startMp4Export,
                                onCancelMp4Export = viewModel::cancelMp4Export,
                                onResetExportState = viewModel::resetExportState,
                                onSaveExportToGallery = viewModel::saveLastExportToGallery,
                                onBuildShareIntent = viewModel::buildShareExportIntent,
                                onOpenAsrModelDownload = viewModel::openOnDemandModelPromptForAsr,
                                onOpenTranslationModelDownload = viewModel::openOnDemandModelPromptForTranslation,
                                onOpenAiModels = {
                                    navController.navigate(ModelsRoute) {
                                        launchSingleTop = true
                                    }
                                },
                                onOpenVisionModelDownload = viewModel::openOnDemandModelPromptForVision,
                                onOpenThumbnailStudio = { playheadUs ->
                                    navController.navigate(ThumbnailStudioRoute(projectId = route.projectId, playheadUs = playheadUs))
                                },
                                onCaptureCoverAtPlayhead = viewModel::captureAndSetProjectCover,
                                onImportGalleryCover = viewModel::importGalleryImageAsProjectCover,
                                onSaveCoverMeta = viewModel::updateProjectCoverMetadata,
                                onImportUrisToLibrary = viewModel::importPickedUrisToProjectLibrary,
                                onToggleMediaAssetSelection = viewModel::toggleMediaAssetSelection,
                                onSelectAllMediaAssets = viewModel::selectAllMediaAssets,
                                onClearMediaAssetSelection = viewModel::clearMediaAssetSelection,
                                onPreviewLibraryAsset = viewModel::previewLibraryAsset,
                                onAddSelectedLibraryAssetsToTimeline = { stack ->
                                    viewModel.addSelectedLibraryAssetsToTimeline(stackAsNewLayer = stack)
                                },
                                onReplaceSelectedClipWithLibraryAsset = { assetId ->
                                    viewModel.replaceSelectedTimelineClipWithLibraryAsset(assetId)
                                },
                                onRemoveLibraryAssets = { ids, removeClips ->
                                    viewModel.removeLibraryAssets(ids, removeClips)
                                },
                                onRestoreHistoryEntry = viewModel::restoreHistoryEntry,
                                onSaveProjectCheckpoint = viewModel::saveProjectCheckpoint,
                                onRestoreProjectCheckpoint = viewModel::restoreProjectCheckpoint,
                                onForkProjectCheckpoint = { checkpointId ->
                                    viewModel.forkProjectFromCheckpoint(checkpointId) { forkedId ->
                                        navController.navigate(StudioRoute(forkedId))
                                    }
                                },
                                onDeleteProjectCheckpoint = viewModel::deleteProjectCheckpoint,
                                onPersistExportSettings = viewModel::updateProjectExportSettings,
                                onSaveExportCopyToUri = viewModel::saveExportCopyToSafUri,
                                onRestoreRecoveryDraft = viewModel::restoreRecoveryDraft,
                                onDiscardRecoveryDraft = viewModel::discardRecoveryDraft,
                                onSaveProjectLink = viewModel::addOrUpdateProjectLink,
                                onRemoveProjectLink = viewModel::removeProjectLink,
                                onToggleProjectLinkPin = viewModel::toggleProjectLinkCanvasPin,
                                onDismissNotification = viewModel::dismissStudioNotification
                            )
                        )
                    }

                    composable<ThumbnailStudioRoute> { backStackEntry ->
                        val route = backStackEntry.toRoute<ThumbnailStudioRoute>()
                        val activeProjectState by viewModel.activeProjectState.collectAsStateWithLifecycle()
                        val loadedProject = (activeProjectState as? com.kimo.features.ProjectLoadState.Ready)?.project
                            ?.takeIf { it.id == route.projectId }
                        androidx.compose.runtime.LaunchedEffect(route.projectId, loadedProject == null) {
                            if (loadedProject == null) {
                                viewModel.loadProject(route.projectId)
                            }
                        }
                        com.kimo.features.thumbnail.ThumbnailStudioScreen(
                            project = loadedProject,
                            initialPlayheadUs = route.playheadUs,
                            hapticsEnabled = settings.hapticsEnabled,
                            onCaptureTimelineFrame = viewModel::captureTimelineFrameForThumbnail,
                            onSaveThumbnailResult = viewModel::saveThumbnailForProject,
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }

        androidx.compose.runtime.LaunchedEffect(showBulkUploadSheet) {
            if (showBulkUploadSheet) {
                viewModel.refreshGrantedFolders()
            }
        }

        if (showBulkUploadSheet) {
            val stagedMedia by viewModel.stagedMedia.collectAsStateWithLifecycle()
            val grantedFolders by viewModel.grantedFolders.collectAsStateWithLifecycle()
            val activeFolderTreeUri by viewModel.activeFolderTreeUri.collectAsStateWithLifecycle()
            val folderMediaItems by viewModel.folderMediaItems.collectAsStateWithLifecycle()
            val isScanningFolder by viewModel.isScanningFolder.collectAsStateWithLifecycle()
            val uploadProcessingState by viewModel.uploadProcessingState.collectAsStateWithLifecycle()
            BulkMediaUploadSheet(
                stagedItems = stagedMedia,
                processingState = uploadProcessingState,
                hapticsEnabled = settings.hapticsEnabled,
                onDismiss = {
                    viewModel.resetUploadProcessingState()
                    showBulkUploadSheet = false
                },
                onPickMultipleMediaUris = viewModel::stagePickerUris,
                onRemoveStagedItem = viewModel::removeStagedItem,
                onReorderStagedItem = viewModel::reorderStagedItem,
                onClearStaged = viewModel::clearStagedMedia,
                onCancelProcessing = viewModel::cancelUploadProcessing,
                grantedFolders = grantedFolders,
                activeFolderTreeUri = activeFolderTreeUri,
                folderMediaItems = folderMediaItems,
                isScanningFolder = isScanningFolder,
                onFolderPermissionGranted = viewModel::onFolderPermissionGranted,
                onSelectGrantedFolder = viewModel::selectGrantedFolder,
                onStageFolderItems = viewModel::stageFolderSelection,
                onConfirmUpload = { autoEditMode ->
                    when (val target = uploadTargetContext) {
                        UploadTargetContext.HomeNewProject -> {
                            viewModel.createProjectFromStagedMedia(
                                name = pendingHomeDraft.title,
                                notes = pendingHomeDraft.notes,
                                creationMode = pendingHomeDraft.mode,
                                aspectRatio = pendingHomeDraft.aspect,
                                resolution = pendingHomeDraft.resolution,
                                autoEditMode = autoEditMode
                            ) { createdId ->
                                showBulkUploadSheet = false
                                navController.navigate(StudioRoute(createdId))
                            }
                        }
                        is UploadTargetContext.TemplateWithMedia -> {
                            viewModel.createProjectFromStagedMedia(
                                name = target.preset.name,
                                notes = target.preset.description,
                                creationMode = CreationMode.BRAND_TEMPLATE,
                                aspectRatio = target.preset.defaultAspect,
                                resolution = settings.defaultResolution,
                                autoEditMode = autoEditMode,
                                presetId = target.preset.id
                            ) { createdId ->
                                showBulkUploadSheet = false
                                navController.navigate(StudioRoute(createdId))
                            }
                        }
                        is UploadTargetContext.StudioInlineRow -> {
                            viewModel.importStagedIntoActiveProject(
                                autoEditMode = autoEditMode,
                                targetTrackId = target.trackId,
                                stackAsNewLayer = false
                            ) {
                                showBulkUploadSheet = false
                            }
                        }
                        is UploadTargetContext.StudioStackLayer -> {
                            viewModel.importStagedIntoActiveProject(
                                autoEditMode = autoEditMode,
                                targetTrackId = null,
                                stackAsNewLayer = true,
                                insertAtUs = target.insertAtUs
                            ) {
                                showBulkUploadSheet = false
                            }
                        }
                    }
                }
            )
        }

        if (showPromptCreationDrawer) {
            com.kimo.features.projects.DedicatedPromptCreationDrawer(
                settings = settings,
                onDismiss = { showPromptCreationDrawer = false },
                onSubmitAiPromptProject = { title, prompt, refUri, refName, mode, aspect, resolution, noiseClean ->
                    viewModel.createAiPromptProject(
                        name = title,
                        prompt = prompt,
                        referenceUri = refUri,
                        referenceName = refName,
                        creationMode = mode,
                        aspectRatio = aspect,
                        resolution = resolution,
                        noiseCleanEnabled = noiseClean
                    ) { createdId ->
                        showPromptCreationDrawer = false
                        navController.navigate(StudioRoute(createdId))
                    }
                }
            )
        }

        KimoOnDemandModelPromptHost(
            viewModel = viewModel,
            onOpenModelsLibrary = {
                navigateTopLevel(ModelsRoute)
            }
        )
    }
}

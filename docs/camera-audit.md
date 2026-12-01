# Kimo Creator Studio — Application & Camera Audit

## 1. Existing Architecture Inventory
- **Namespace / Application ID**: `com.kimo` / `com.aistudio.brandmotion.kxmpzq`
- **Build Stack**: AGP `9.1.1`, Kotlin `2.4.21`, Jetpack Compose BOM `2024.09.00`, Material 3, Navigation Compose `2.8.9` (`@Serializable` type-safe routes), Room `2.7.0` (KSP), DataStore Preferences `1.1.7`, Media3 `1.11.1` (ExoPlayer, Transformer, Effect, UI Compose), ONNX Runtime `1.22.0`, MediaPipe Tasks Vision `0.10.21`, AndroidDeepFilterNet `0.0.8`.
- **DI Pattern**: Lightweight manual constructor injection container (`com.kimo.application.KimoContainer`).

## 2. Navigation Audit
- Previously exposed 6 top-level routes (`HomeRoute`, `ProjectsRoute`, `ClipStudioRoute`, `TemplatesRoute`, `ModelsRoute`, `SettingsRoute`) plus `StudioRoute(projectId)` and `ThumbnailStudioRoute(projectId, playheadUs)` via a 2-tab + "More" floating glass bar.
- Upgraded to a 4-destination Creator Studio dock (`Create`, `Saved`, `Templates`, `Insights`) with `Create` serving as the primary native Camera + Creator Studio workspace while preserving deep integration with Projects, Clip Studio, AI Models, Settings, and the full Studio Editor.

## 3. Icon Library Audit
- Previously depended on `androidx.compose.material:material-icons-core` and `androidx.compose.material:material-icons-extended` with 130+ distinct `Icons.Default.*` / `Icons.Filled.*` / `Icons.Outlined.*` / `Icons.Rounded.*` / `Icons.AutoMirrored.*` usages scattered across 35+ files.
- Migrating 100% of icons to centralized Phosphor Icons (`com.adamglin:phosphor-icon:1.0.0`) under `com.kimo.core.ui.icons.*`, then removing the Material Icons dependencies from `app/build.gradle.kts`.

## 4. Camera, Media Storage & Permissions Audit
- **Camera Dependencies**: `androidx-camera-core`, `camera-camera2`, `camera-lifecycle`, `camera-view` were pre-cataloged at `1.5.0` (commented out); enabled alongside `androidx-camera-video:1.5.0`.
- **Manifest Permissions**: Added `android.permission.CAMERA` and optional `android.hardware.camera` / `microphone` `<uses-feature>` flags. `RECORD_AUDIO` already declared. Media and script picking remain Play-policy compliant via Android Photo Picker (`PickVisualMedia`) and Storage Access Framework (`OpenDocument`).
- **Storage Layout**: `AppPrivateStorageLayout` manages app-private project, media, thumbnail, cache, and model directories; camera recordings save into app-private `recordings/` and integrate directly into `ProjectRepository` and `MediaImportEngine` without duplicating storage.
- **Database**: `KimoDatabase` (Room v4 -> v5 via `MIGRATION_4_5`) adds offline persistence for `teleprompter_scripts`, `camera_recordings`, `storyboard_scenes`, and `creator_ideas`.

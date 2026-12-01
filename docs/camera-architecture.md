# Native Camera & Creator Studio Architecture

## 1. Layered Module Structure
- **`core/ui/icons/`**: Unified Phosphor Icons library (`AppIcons`, `CameraIcons`, `EditorIcons`, `NavigationIcons`, `AudioIcons`, `MediaIcons`).
- **`core/database/`**: Room `KimoDatabase` (v5) + `CameraStudioEntitiesAndDaos.kt` (`teleprompter_scripts`, `camera_recordings`, `storyboard_scenes`, `creator_ideas`) + `CameraPreferencesDataStore.kt` for persistent camera & teleprompter settings.
- **`feature/camera/domain/`**: Pure Kotlin domain models (`CameraUiState`, `CameraCapabilities`, `TeleprompterConfig`, `GreenScreenConfig`, `CameraFilterPreset`, `RetouchConfig`, `CameraEffectSpec`, `CameraMusicConfig`, `RecordedTake`, `StoryboardScene`, `TitleCardSpec`) and repository interfaces.
- **`feature/camera/permissions/`**: `CameraPermissionManager` — least-privilege runtime checks for `CAMERA` and `RECORD_AUDIO`, rationale & permanent denial guidance, hardware availability, and `StatFs` real-time storage estimator.
- **`feature/camera/data/camera/`**: `CameraXController` — off-main-thread `ProcessCameraProvider`, lifecycle-bound `Preview`, `VideoCapture<Recorder>`, `ImageCapture`, `ImageAnalysis`, hardware capability probing (`QualitySelector`, `zoomState`, dynamic ranges, FPS ranges, flash unit), pinch-to-zoom, tap-to-focus metering, exposure compensation, front/rear lens switching, and safe error recovery.
- **`feature/camera/data/recording/`**: `CameraRecordingProcessor` — Media3 `Transformer` post-capture & audio-mixing pipeline that faithfully bakes GPU Chroma-Key Green Screen, GPU Color/Retouch shaders, Recording Speed (0.25x–3x), and explicit Microphone + Background Music mixing (trim, volume, fade-in/out, loop, offset) into valid MP4 takes, extracts metadata + thumbnails, and imports directly into `ProjectRepository`.
- **`feature/camera/effects/`**: `CameraGlEffects.kt` — OpenGL ES 2.0 `GlShaderProgram` (`ChromaKeyGlEffect` & `CameraLookRetouchGlEffect`) plus optional on-demand offline MediaPipe subject segmentation integration via `MediaPipeNeuralVisionRuntime`.
- **`feature/camera/presentation/`**: `CameraScreen`, `CameraViewModel`, and focused components (`CameraPreview`, `CameraTopBar`, `CameraToolRail`, `CameraZoomSelector`, `RecordButton`, `CameraBottomDock`, `CameraSettingsSheet`, `TeleprompterOverlay`, `CameraToolSheets`, `ClipReviewDock`).

## 2. Camera-to-Editor Integration Flow
1. User records one or multiple clips in `Create` (Camera Studio).
2. Each completed recording saves a real MP4 to app-private storage, runs `CameraRecordingProcessor` when GPU Green Screen / Filter / Retouch / Speed / Background Music mixing is enabled (preserving raw audio or mixing explicitly), generates a real JPEG thumbnail, extracts metadata (`durationUs`, dimensions, FPS, audio availability), and records it in `camera_recordings`.
3. User reviews clips in the non-intrusive `ClipReviewDock` (preview with ExoPlayer, retake, delete, reorder, or record another clip).
4. Only when the user explicitly taps **Edit** does `CameraToEditorBridge` create or update a project via `ProjectRepository` with `MediaAsset` + `EditorClip` tracks (including separate audio track when music is attached) and navigate to `StudioRoute(projectId)`.

## 3. Editor Workspace Restructuring
- **Minimal Top Bar**: Back/Close + Project Name + Resolution badge + Export button (no cluttered static tool rows).
- **Floating Context Bar Above Selected Clip**: Appears specifically anchored above the active selected clip on the timeline (tap clip to select, tap again to unselect, long-press to drag).
- **Compact Collapsible Timeline Control Bottom-Sheet**: Houses timeline tools and track/keyframe controls in a collapsible bottom sheet with drag/tap toggle so the video preview maximizes cleanly.

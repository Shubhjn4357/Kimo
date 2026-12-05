# Kimo Editor — Final Technical Architecture (`TECHNICAL_ARCHITECTURE.md`)

**Application Identity:** Kimo Editor (`com.aistudio.brandmotion.kxmpzq`)  
**Namespace:** `com.kimo`  
**Build Targets:** Kotlin + Jetpack Compose (Material 3) · `minSdk = 24` · `targetSdk = 36` · `compileSdk = 36.1` · ABI `arm64-v8a`  
**Architecture Style:** Offline-first Clean Modular MVVM with manual constructor DI (`KimoContainer`) and `StateFlow` UI state streams.

---

## 1. Module & Package Architecture

```text
app/src/main/java/com/kimo/
├── application/        # KimoApplication, KimoContainer (manual DI), ResourceCoordinator hooks
├── navigation/         # KimoRoutes (@Serializable type-safe routes), KimoApp (adaptive Bar/Rail + BackHandler)
├── design/
│   ├── tokens/         # KimoTokens, KimoTheme (Light/Dark + Palette presets), KimoMotionTokens, KimoHaptics
│   └── components/     # Custom M3 component library (StudioSlider, StudioExpressiveSwitch, KimoColorPicker,
│                       # KimoGpuFilteredPreviewFrame, StudioEditsComponents, KimoPrecisionRulerSlider)
├── core/
│   ├── ui/icons/       # Internal SVG ImageVector icon packs (App, Audio, Camera, Editor, Media, Navigation)
│   ├── model/          # EditorProject (schema v3), EditorTrack, EditorClip, ClipCutoutSpec, ProjectLinkSpec, Restyle
│   ├── database/       # Room KimoDatabase v7 (non-destructive migrations 1..7), DataStore settings/camera prefs
│   ├── storage/        # ProjectRepository, ProjectCheckpoint, ProjectRecoveryManager, BrandKitRepository
│   ├── timeline/       # TimelineEngine, TimelineCommandStack (undo/redo), MultiTrackTimelineViewModel
│   ├── motion/         # MotionCurveEvaluator (Bezier + spring), MotionPresetEngine, MotionTemplateCatalog (224+)
│   ├── rendering/      # HardwarePreviewBuffer (LRU ColorFilter/RenderEffect/frame pool + RestylePresetCatalog), StudioEffectBuilder
│   ├── playback/       # StudioCompositionFactory (Media3 Composition builder synced with Canvas + Export)
│   ├── export/         # BasicMediaExporter, DeviceCodecCapabilities, ExportOutputVerifier, SubtitleBurnInOverlay
│   ├── audio/          # AudioExtractionManager (PCM + beat sync), SpeechNoiseCleanDsp, DeepFilterAudioProcessor,
│   │                   # LiveVoiceoverRecorder, SoundLibraryCatalog, OpenSourceMusicRepository
│   ├── asr/            # OnnxWhisperAsrRuntime, ShrutiAsrEngine, HybridAsrEngine, FillerRemoval
│   ├── subtitles/      # SubtitleStyleEngine (28+ viral/minimal/editorial presets, karaoke, typewriter)
│   ├── translation/    # LocalOfflineSubtitleTranslator, HybridSubtitleTranslationEngine
│   ├── fonts/          # FontCatalog (200+ families), OnDemandFontCache
│   ├── assets/         # BuiltInAssetsCatalog, OpenSourceStickerClient, AssetLibraryRepository
│   └── resourcemanager/# Device thermal/RAM/storage gating via ResourceCoordinator
├── domain/ & data/     # Media intelligence, clip candidate scoring, auto-reframe, EditPlan validation, WorkManager packs
├── engine/             # ClipCandidateGenerator, ClipScoringEngine, AutoReframeEngine, PromptToEditPlanner, MediaPipeVision
└── feature/ & features/
    ├── camera/         # CameraViewModel, CameraXController, CameraOrientationSensor (Horizon Lock), ChromaKeyGlEffect,
    │                   # TeleprompterOverlay, ClipReviewDock, NativeGallerySaver (MediaStore), CameraSettingsScreen
    ├── clipstudio/     # Multi-video highlight clip studio & smart montage ranker
    └── studio/         # StudioShellScreen, StudioInteractiveCanvas (frameless multi-touch), StudioTimelineSection,
                        # StudioContextualDock, StudioMetaEditsPanels (Links, Cutouts, Restyle, Search), StudioDoodleEngine,
                        # StudioAudioCustomPanel, StudioCoverStudioDrawer, StudioExportDrawer
```

---

## 2. State, Lifecycle & Rendering Guarantees

1. **Single Source of Truth (`EditorProject`)**: Timeline edits, multi-layer Z-order (`sortVisualTracksBottomToTop` vs. `sortTracksForTimelineHierarchy`), keyframes, Restyle presets, Cutouts, Doodles, Beat markers, and Export profiles flow monotonically from immutable `TimelineEngine` transforms into `MainViewModel` -> Room index + atomic JSON snapshots + `ProjectRecoveryManager`.
2. **Preview-to-Export Parity**:
   - **Camera**: CameraX GL surface + single-pass shader (`ChromaKeyGlEffect`, `HorizonLockGlEffect`, LUT/grade) matches exported MP4 effects cleanly.
   - **Editor**: `HardwarePreviewBuffer` drives Compose GPU filters/effects in `StudioInteractiveCanvas` and filter/restyle cards, while `StudioEffectBuilder` + `SubtitleBurnInOverlay` emit matching Media3 `Effect` chains for `Transformer` export.
3. **Hardware & Memory Adaptation**: `DeviceCodecCapabilities` probes hardware encoders via `MediaCodecList` before unlocking 2K/4K/8K, high-FPS (up to 120fps), HEVC, or HDR10, applying safe fallback ladders rather than crashing on constrained GPUs. `ResourceCoordinator` caps background analysis concurrency under memory/thermal pressure.
4. **Offline-First & Zero Dead-End Privacy**: Editing, keyframing, DSP speech cleanup, audio extraction, beat sync, and exports operate locally without network dependency; AI packs download on demand via `WorkManager` with SHA-256 verification and Play-compliant Scoped Storage / Photo Picker flows.

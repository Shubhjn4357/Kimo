# Kimo Editor — Current Architecture Report (Phase 0)

**App Identity:** Kimo Editor (`com.aistudio.brandmotion.kxmpzq`)  
**Namespace:** `com.kimo`  
**Audit Baseline:** Preserved M0–M12 Implementation (`31,320` lines across Kotlin sources and tests)  
**Target SDK / ABI:** `minSdk = 24`, `targetSdk = 36`, `compileSdk = 36.1`, `abiFilters = ["arm64-v8a"]`

---

## 1. High-Level Architectural Topology

The application is currently structured as a single Gradle application module (`:app`) organized internally by package layers (`application/`, `navigation/`, `design/`, `features/`, `core/`). Dependency wiring uses manual constructor injection via `KimoContainer`, instantiated lazily by `KimoApplication`.

```text
MainActivity
 └── KimoTheme (Dynamic Color + Studio Light/Dark + 3 Palettes)
      └── KimoApp (Navigation Compose + Compact Frosted Bottom Bar / Tablet Rail)
           ├── MainViewModel (2,364 lines — coordinates projects, import, AI, ASR, NMT, TTS, export)
           ├── MultiTrackTimelineViewModel (288 lines — reactive timeline track layers & playhead state)
           └── KimoContainer (Manual DI Graph)
                ├── Storage / DB: KimoDatabase (Room v1), SettingsRepository (DataStore),
                │                 ProjectRepository (JSON files), ModelRegistryRepository, BrandKitRepository
                ├── Media & Render: MediaImportEngine, AutoClipPipelineEngine, StudioCompositionFactory,
                │                   StudioEffectBuilder, SubtitleBurnInOverlay, TimelineEngine, MotionPresetEngine,
                │                   MotionCurveEvaluator, BasicMediaExporter, DeviceCodecProber, ExportOutputVerifier
                ├── Audio & Speech: AudioPcmExtractor, SpeechNoiseCleanDsp, KimoSpeechAudioProcessor,
                │                   OfflineTtsVoiceoverEngine
                └── AI / Models: ModelDownloadManager, LocalMediaAnalyzer, HybridMediaAnalyzer,
                                 LocalShrutiAsrEngine, HybridAsrEngine, LocalOfflineSubtitleTranslator,
                                 HybridSubtitleTranslationEngine, Optional FirebaseGemini* Adapters
```

---

## 2. Startup & Dependency Injection Flow

1. `KimoApplication` (`56` lines) lazily constructs `KimoContainer(this)`.
2. `MainActivity.onCreate()` (`37` lines):
   - Calls `configureAppCheck(this, intent)` (`FirebaseAppCheckConfig.kt`, `71` lines) before Compose setup (Debug provider in debuggable builds, Play Integrity / reCAPTCHA in release).
   - Enables edge-to-edge via `enableEdgeToEdge()`.
   - Observes `viewModel.settings` and wraps `KimoApp` inside `KimoTheme`.
3. `KimoContainer` (`85` lines) instantiates singletons on demand:
   - `KimoDatabase` (`kimo_editor.db`), `SettingsRepository` (`kimo_settings` DataStore), `ProjectRepository`, `ModelRegistryRepository`, `BrandKitRepository`.
   - `MediaImportEngine`, `BasicMediaExporter`, `ModelDownloadManager`.
   - Hybrid offline-first + optional Gemini assist triplets:
     - Vision/Scene: `LocalMediaAnalyzer` + `FirebaseGeminiMediaAnalyzer` -> `HybridMediaAnalyzer`
     - ASR/Captions: `LocalShrutiAsrEngine` + `FirebaseGeminiSubtitleTranscriber` -> `HybridAsrEngine`
     - Translation: `LocalOfflineSubtitleTranslator` + `FirebaseGeminiSubtitleTranslator` -> `HybridSubtitleTranslationEngine`
     - Voiceover: `OfflineTtsVoiceoverEngine`

---

## 3. Navigation & Screen Architecture

Navigation uses Jetpack Navigation Compose (`2.8.9`) with `@Serializable` type-safe routes defined in `KimoRoutes.kt` (`27` lines) and hosted in `KimoApp.kt` (`677` lines):

| Route | Screen Composable | Role | Adaptive Chrome |
|---|---|---|---|
| `OnboardingRoute` | `OnboardingScreen` | First-run welcome | Fullscreen |
| `ModelSetupRoute` | `ModelSetupScreen` | Starter offline model overview | Fullscreen |
| `HomeRoute` | `HomeCreationScreen` (`771` lines) | Create Hub (Image Motion / Video Edit modes, aspect preview, model selector, recent projects) | Floating Frosted Bar / Rail |
| `ProjectsRoute` | `ProjectsScreen` (`387` lines) | Saved project library (open, rename, duplicate, delete) | Floating Frosted Bar / Rail |
| `TemplatesRoute` | `TemplatesScreen` (`727` lines) | Animated motion template presets + preview sheet | Floating Frosted Bar / Rail |
| `ModelsRoute` | `ModelsScreen` (`298` lines) | Local model catalog, download progress, SHA-256 verify/delete | Floating Frosted Bar / Rail |
| `SettingsRoute` | `SettingsScreen` (`247` lines) | Theme, dynamic color, aspect/res defaults, noise clean defaults, Wi-Fi-only, thread count | Floating Frosted Bar / Rail |
| `StudioRoute(projectId)` | `StudioShellScreen` (`2,530` lines) | Full multi-track timeline editor, canvas, contextual dock & tool drawers | Fullscreen Studio |

Global modal overlays mounted in `KimoApp`:
- `BulkMediaUploadSheet` (`891` lines): Zero-permission `PickMultipleVisualMedia` + SAF `OpenMultipleDocuments` staging queue, swipeable media carousel, **Import** vs **Clip Video** auto-edit triggers.
- `OnDemandModelDownloadSheet` (`285` lines): Triggered when ASR or translation runs without required local packs downloaded.

---

## 4. Persistence Architecture

### 4.1 Room Database (`KimoDatabase.kt`, version `1`)
- **`projects` (`ProjectEntity`)**: Lightweight index (`id`, `name`, `creationMode`, `aspectRatioLabel`, `resolutionLabel`, `durationUs`, `assetCount`, `noiseCleanEnabled`, `projectFilePath`, `thumbnailUri`, `schemaVersion`, `createdAt`, `updatedAt`).
- **`model_registry` (`ModelRegistryEntity`)**: Download/install state (`id`, `name`, `category`, `version`, `approxSizeMb`, `installStatus`, `localPath`, `verifiedSha256`, `updatedAt`).
- **`ai_cache` (`AiCacheEntity`)**: Cached JSON outputs (`cacheKey`, `assetId`, `modelId`, `modelVersion`, `payloadJson`, `createdAt`).
- **Migration Risk Note**: Currently configures `.fallbackToDestructiveMigration(dropAllTables = true)` with `exportSchema = false`. Phase 3/17 additions must replace destructive fallback with explicit Room migrations (`1 -> 2 -> ...`).

### 4.2 File & Preferences Storage
- **Project JSON Documents (`ProjectRepository`)**: Full `EditorProject` serialized via `kotlinx.serialization` into `filesDir/projects/<id>.json`.
- **Brand Kit (`BrandKitRepository`)**: `BrandKitSpec` JSON + copied logo image stored in app-private `filesDir/brand/`.
- **App-Private Media & Artifacts**:
  - Imported/materialized assets (where copied locally) & thumbnails via `MediaImportEngine`
  - Downloaded model weights in `filesDir/models/<modelId>/`
  - Synthesized TTS WAVs in `filesDir/voiceovers/`
  - Exported MP4s in `filesDir/exports/` (with optional MediaStore save to `Movies/Kimo Editor` + `FileProvider` share)
- **Preferences (`SettingsRepository`)**: Jetpack DataStore (`kimo_settings`) holding theme, dynamic color, palette, export defaults, noise-clean defaults, snap, haptics, reduced motion, Wi-Fi-only downloads, and inference threads (`1..4`).

---

## 5. Video Editing, Subtitle, Audio & Rendering Engines

- **Timeline Engine (`TimelineEngine.kt`, `608` lines)**: Pure-Kotlin immutable microsecond (`Long`) timeline operations (`TimelineCommandStack` 60-step undo/redo, magnetic snap, clip move, cross-track move, dynamic stack layering, reorder, trim start/end, split at playhead, duplicate, delete, speed, transform & canvas guide snapping).
- **Motion & Keyframes (`MotionCurveEvaluator.kt`, `MotionPresetEngine.kt`)**: Pure-Kotlin cubic-bezier (Newton-Raphson + bisection) and analytical damped harmonic spring evaluator; evaluates `TransformSpec`, blur, and volume keyframes at microsecond precision.
- **Unified Media3 Playback & Export Graph (`StudioCompositionFactory.kt`, `StudioEffectBuilder.kt`)**:
  - Builds a Media3 `Composition` from `VIDEO`, `OVERLAY`/`IMAGE`, `AUDIO`, and `VOICEOVER` sequences.
  - Shares `StudioEffectBuilder` (`MatrixTransformation`, `Contrast`, `Brightness`, `RgbAdjustment`, `HslAdjustment`, `GaussianBlur`, `RgbFilter`) and `KimoSpeechAudioProcessor` across both `CompositionPlayer` preview and `Transformer` export.
  - `SubtitleBurnInOverlay` (`409` lines) renders styled/karaoke/bilingual captions, `TEXT` track overlays, and Brand Kit logo watermarks via Media3 `BitmapOverlay` + `OverlayEffect`.
- **Audio DSP & Voiceover (`SpeechNoiseCleanDsp.kt`, `KimoSpeechAudioProcessor.kt`, `AudioPcmExtractor.kt`, `OfflineTtsVoiceoverEngine.kt`)**:
  - `AudioPcmExtractor` (`287` lines) uses `MediaExtractor` + `MediaCodec` to decode audio to 16 kHz mono PCM, compute adaptive noise-floor VAD speech windows, and write RIFF WAVs.
  - `SpeechNoiseCleanDsp` (`424` lines) applies 5-stage filtering (95 Hz HPF, adaptive VAD gate, 2.8 kHz presence EQ, soft-knee compressor + tanh limiter, LUFS normalization) plus `VoiceCharacterPreset` pitch/EQ.
- **Export Verification (`DeviceCodecCapabilities.kt`, `BasicMediaExporter.kt`, `ExportOutputVerifier.kt`)**:
  - Probes `MediaCodecList` for HW/SW H.264, HEVC, 4K, and 60fps support; downgrades unsafe requests cleanly; validates output MP4 tracks and dimensions after Media3 `Transformer` completes.

---

## 6. AI & Model Runtime State

- **Local Vision (`LocalMediaAnalyzer`)**: Pure-Kotlin `MediaMetadataRetriever` frame sampler (`6` frames/video, `96x96` bitmap) computing luminance, contrast, warmth, saturation, gradient edge-saliency centroid/bounding box, and 8-bin luma histogram cuts. `mirage_v1` weights can be downloaded via `ModelDownloadManager`, **but no native Mirage `.cact` inference runtime/JNI bridge is currently integrated**.
- **Local ASR (`LocalShrutiAsrEngine`)**: Decodes 16 kHz mono PCM + runs VAD speech window detection and script-phrase alignment (`alignTextToSpeechWindows`). When no script is entered, it returns empty cues + a clear download/script prompt (never fake captions). **No native Shruti `.cact` / Cactus JNI / sherpa-onnx ASR decoder is currently integrated**.
- **Local Translation (`LocalOfflineSubtitleTranslator`)**: Pure-Kotlin Devanagari↔Hinglish phonetic transliterator + offline EN/HI/Hinglish/ES/FR dictionaries. **No native OPUS-MT ONNX/Marian decoder is currently integrated**.
- **Optional Cloud Assist (`FirebaseGemini*`)**: Uses Firebase AI Logic (`gemini-3.8-flash`) with strict JSON schema output, lazy initialization, 60s timeout, and automatic fallback to local engines.

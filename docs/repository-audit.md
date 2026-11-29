# Kimo Editor — Repository Audit Report (Phase 0)

**Date:** 2026-11-28  
**Scope:** Complete source, build, resource, test, and documentation audit prior to Phase 1+ enhancements.

---

## 1. Repository Size & Module Layout

- **Gradle Modules:** Single module (`:app`) declared in `/settings.gradle.kts`.
- **Total Kotlin Lines (`app/src/`):** `31,320` lines across `63` Kotlin files (`53` main sources + `10` / `18` total test files).
- **App Identity & Build Tooling (`/app/build.gradle.kts`, `/gradle/libs.versions.toml`):**
  - `namespace = "com.kimo"`, `applicationId = "com.aistudio.brandmotion.kxmpzq"`
  - `compileSdk = 36` (`minorApiLevel = 1`), `minSdk = 24`, `targetSdk = 36`
  - `ndk.abiFilters += listOf("arm64-v8a")`
  - `AGP 9.1.1`, `Kotlin 2.4.21`, `KSP 2.3.5`, `Compose BOM 2024.09.00`, `Java 11`
  - Signing configs (`release`, `debugConfig`) preserved intact.

---

## 2. Complete Source File Inventory & Size Hotspots

Files exceeding the target `~250`-line modularity threshold are flagged below for incremental decomposition in Phases 2–16:

| Lines | File Path | Role | Audit Flag |
|---|---|---|---|
| `2,530` | `features/studio/StudioShellScreen.kt` | Studio editor root + drawers + preview + timeline wiring | **Critical God Screen (>10x target)** |
| `2,364` | `features/MainViewModel.kt` | Global VM handling projects, import, AI, ASR, NMT, TTS, models, export, settings | **Critical God VM (>9x target)** |
| `1,323` | `design/components/StudioComponents.kt` | Shared M3 design components | Large shared component catalog — split by family |
| `1,263` | `features/studio/StudioTimelineSection.kt` | Dynamic multi-track timeline UI + drag/trim/keyframe gestures | Split track header, clip block, keyframe lane |
| `1,201` | `features/studio/StudioAutoSubtitlesDrawer.kt` | Captions / Translate / Style 3-tab drawer | Split into 3 tab sub-composables |
| `942` | `core/media/MediaImportEngine.kt` | Picker staging, SAF folder scan, metadata inspection, thumbnails, relink | Split probe/thumbnail/SAF/relink responsibilities |
| `930` | `features/studio/StudioInteractiveCanvas.kt` | Live canvas, video/overlay/subtitle transform handles, fullscreen preview | Split transform overlay & fullscreen controls |
| `913` | `features/studio/StudioExportDrawer.kt` | Export config, live export preview, verified report, share/save | Split config sheet & live render card |
| `891` | `features/upload/BulkMediaUploadSheet.kt` | Upload dropzone, staged carousel, auto-clip progress | Split upload carousel & progress card |
| `783` | `features/studio/StudioMotionPanel.kt` | Motion presets, keyframe curve graph, visual effects | Split curve graph & effect sliders |
| `771` | `features/home/HomeCreationScreen.kt` | Create Hub screen | Split hero/mode/format/recent cards |
| `727` | `features/templates/TemplatesScreen.kt` | Animated template browser & drawer | Split animated preview renderer |
| `679` | `core/asr/ShrutiAsrEngine.kt` | Formatter, Local VAD/aligner, Gemini transcriber, Hybrid engine | Split formatter vs providers |
| `677` | `navigation/KimoApp.kt` | NavHost, bottom bar, upload/model sheets | Extract upload & model modal coordinators |
| `611` | `core/translation/SubtitleTranslationEngine.kt` | Local lexicon/transliterator, Gemini translator, Hybrid | Split local engine vs cloud adapter |
| `608` | `core/timeline/TimelineEngine.kt` | Immutable timeline engine & undo/redo command stack | Well-structured domain engine (extract split helpers) |
| `596` | `features/studio/StudioAudioVoiceoverDrawer.kt` | Noise Clean + Audio Mix + Offline Voiceover UI | Split Noise Clean tab & Voiceover tab |
| `493` | `core/ai/MediaAnalyzerEngine.kt` | Pure-Kotlin frame metrics + Hybrid analyzer | Extract probing/sampling from analysis |
| `433` | `features/studio/SubtitlePreviewComponents.kt` | Animated subtitle style preview cards | Modular |
| `424` | `core/audio/SpeechNoiseCleanDsp.kt` | 5-stage pure-Kotlin audio DSP | Modular |
| `411` | `features/studio/StudioContextualDock.kt` | Contextual bottom action dock | Modular |
| `409` | `core/rendering/SubtitleBurnInOverlay.kt` | Media3 `BitmapOverlay` subtitle/text/logo compositor | Modular |
| `401` | `features/studio/StudioBrandKitDrawer.kt` | Brand kit drawer | Modular |
| `393` | `core/playback/StudioCompositionFactory.kt` | Media3 `Composition` builder for preview & export | Modular |
| `389` | `design/components/FloatingGlassBottomNavBar.kt` | Frosted dynamic bottom pill + More menu | Modular |
| `387` | `features/projects/ProjectsScreen.kt` | Saved project library | Modular |
| `384` | `core/export/BasicMediaExporter.kt` | Media3 `Transformer` export coordinator | Modular |
| `363` | `features/studio/StudioAiAnalyzeDrawer.kt` | AI Clip & Scene Analyze drawer | Modular |
| `346` | `core/subtitles/SubtitleStyleEngine.kt` | Caption templates & frame animation math | Modular |
| `337` | `core/motion/MotionPresetEngine.kt` | Motion presets & template hydration | Modular |
| `315` | `core/audio/OfflineTtsVoiceoverEngine.kt` | Android `TextToSpeech` WAV generator | Modular |
| `314` | `core/ai/ModelDownloadManager.kt` | OkHttp `Range` downloader + SHA-256 check | Needs WorkManager & lifecycle states |
| `312` | `core/ai/FirebaseGeminiMediaAnalyzer.kt` | Optional Firebase AI Logic vision analyzer | Modular |
| `298` | `features/models/ModelsScreen.kt` | Model library UI | Expand into Model Marketplace |
| `<=288` | Remaining 23 files (`MultiTrackTimelineViewModel`, `OnboardingScreens`, `OnDemandModelDownloadSheet`, `ProjectModels`, `AudioPcmExtractor`, `SettingsScreen`, `DeviceCodecCapabilities`, `MotionCurveEvaluator`, `ExportOutputVerifier`, `ModelRegistryRepository`, `KimoSpeechAudioProcessor`, `StudioEffectBuilder`, `ProjectRepository`, `SettingsDataStore`, `AutoClipPipelineEngine`, `KimoTheme`, `KimoTokens`, `KimoTypography`, `EntitiesAndDaos`, `BrandKitRepository`, `KimoContainer`, `FirebaseAppCheckConfig`, `MediaAnalysisModels`, `ModelCatalogModels`, `KimoDatabase`, `KimoApplication`, `MainActivity`, `KimoRoutes`, `MediaModels`) | Core models, DB, theme, tokens, DSP/codec helpers | Clean & modular |

---

## 3. Existing Tests Inventory (`18` Test Files)

### Pure-JVM Unit Tests (`10` Suites — Verified Passing)
1. `ExampleUnitTest.kt` (`16` lines)
2. `TimelineKeyframeEngineUnitTest.kt` (`157` lines) — Bezier/spring math, keyframe interpolation, `TimelineEngine`
3. `M5AiAndModelManagerUnitTest.kt` (`183` lines) — SHA-256 verification, pixel saliency, Gemini JSON parsing
4. `M6ShrutiAsrSubtitleUnitTest.kt` (`136` lines) — PCM VAD, WAV encoding, SRT/VTT formatting/parsing
5. `M7OfflineTranslationUnitTest.kt` (`138` lines) — Devanagari↔Hinglish, EN/HI/ES/FR lexicon translation
6. `M8SubtitleStudioUnitTest.kt` (`143` lines) — Subtitle presets, karaoke timing, project round-trip
7. `M9AudioDspAndTimelineViewModelUnitTest.kt` (`196` lines) — `SpeechNoiseCleanDsp` SNR/bounds, TTS fallback, `MultiTrackTimelineViewModel`
8. `StudioEditorUxUnitTest.kt` (`209` lines) — Cross-track stacking, empty layer pruning, contextual dock
9. `M10ExportPipelineUnitTest.kt` (`198` lines) — `DeviceCodecProber`, bitrate math, `ExportOutputVerifier` evaluation
10. `M11UploadAndQaUnitTest.kt` (`102` lines) — Timelapse/ETA math, `AutoClipPipelineEngine`
11. `M12SubtitlesAudioAndModelPromptUnitTest.kt` (`174` lines) — Real caption template extras, pitch/voice presets, zero-fake ASR guard, on-demand model prompt state

### Robolectric & Instrumented Tests (`7` Robolectric + `1` Instrumented)
- `ExampleRobolectricTest.kt` (`21` lines)
- `M1PersistenceRobolectricTest.kt` (`121` lines)
- `M2MediaImportRobolectricTest.kt` (`142` lines)
- `M3TimelineAndExportRobolectricTest.kt` (`249` lines)
- `M4MotionEngineRobolectricTest.kt` (`255` lines)
- `MediaImportAndTimelineCrashFixRobolectricTest.kt` (`178` lines)
- `TimelineKeyframeSyncRobolectricTest.kt` (`201` lines)
- `app/src/androidTest/java/com/kimo/ExampleInstrumentedTest.kt` (`22` lines)

**Important Test Environment Finding:** Robolectric suites configured against SDK 36 fail in strictly offline CI/container sandboxes unless Android 36 Robolectric instrumentation JARs are pre-cached; CI currently executes the 10 pure-JVM suites explicitly. Phase 18 will add offline-capable unit suites and Robolectric SDK pinning (`@Config(sdk = [34])` or pre-cached SDKs) as needed.

---

## 4. Performance Bottlenecks Identified

1. **Uniform Sparse Frame Sampling (`LocalMediaAnalyzer`)**: Currently calls `MediaMetadataRetriever.getFrameAtTime` uniformly only `6` times (`96x96`) per video, ignoring shot cuts, bitrate/codec headers, VFR streams, and audio energy peaks.
2. **MainViewModel God-State & Recomposition Coupling (`2,364` lines)**: Dozens of unrelated `StateFlow`s live in `MainViewModel` and are all collected at the top of `KimoApp`, risking wider recomposition scopes and tangled business logic.
3. **Unbounded Model Download Coroutines (`ModelDownloadManager`)**: Downloads run inside caller `viewModelScope` using a `ConcurrentHashMap<String, Job>` without `WorkManager` persistence, download queue prioritization, process-death resumption, or memory-pressure model eviction.
4. **No Central `ResourceCoordinator`**: Thumbnail extraction, frame decoding, audio PCM decoding, AI analysis, and Media3 export do not coordinate memory budgets, thermal throttling, battery state, or priority queues.
5. **Sequential File-Open Risk in Multi-Video Workflows**: `MediaImportEngine` copies/inspects assets sequentially per project import without a dedicated multi-video `MediaAsset` analysis queue, file checksum deduplication, or process-death checkpoints.
6. **Whole-File PCM Buffer in `AudioPcmExtractor`**: Current `AudioPcmExtractor` accumulates 16 kHz mono samples in memory (`ByteArrayOutputStream`); long-duration videos (e.g., 30–60+ min) need chunked/bounded streaming analysis buffers.

---

## 5. Duplicate Functionality & Pipeline Overlap

1. **Frame/Metadata Probing Split**: `MediaImportEngine` (`MediaMetadataRetriever` + `ExifInterface`) and `LocalMediaAnalyzer` (`MediaMetadataRetriever` frame extraction) and `ExportOutputVerifier` (`MediaExtractor` + `MediaMetadataRetriever`) duplicate data-source opening and metadata probing without a shared `engine/media-probe` service.
2. **Clip Highlighting Overlap**: `LocalMediaAnalyzer.detectSmartCuts` produces `SmartClipSuggestion` intervals from 6 sampled frames, whereas `AutoClipPipelineEngine` applies uniform presets on import without multi-modal scene, audio, VAD, transcript, and tracking signals.
3. **Model Identification Naming Drift**: `LocalShrutiAsrEngine` records cache `modelId = "shruti_asr_hi_en"` while `ModelRegistryRepository` uses `"shruti_hi_en"`.

---

## 6. Capabilities Missing vs. Master Mission (Phases 1–19)

| Capability | Current Baseline | Gap to Address |
|---|---|---|
| Clean Architecture Layer Boundaries | Nested packages inside `:app` | Add typed `domain/*`, `data/*`, `core/*`, `engine/*`, `feature/*` separation & interfaces (Phase 2) |
| Multi-Video Clip Studio Session | Single-project import staging (`StagedMediaItem`) | Persistent multi-video session, `MediaAsset` checksum/FPS/codec/audio fields, dedupe (Phase 3) |
| Media Probing & Adaptive Scene Detection | 6 uniform frames; basic width/height/duration | Full `MediaExtractor` codec/bitrate/FPS/VFR probe, adaptive histogram & shot grouping (Phase 4) |
| Audio Intelligence (RMS, Clipping, Noise Floor, Speech/Music) | 16 kHz PCM VAD windows only | Full deterministic DSP metrics, pause detection, noise/clipping stats (Phase 4) |
| Native CV, ML Kit / MediaPipe / LiteRT / ONNX & Temporal Tracking | Pixel gradient saliency only (`mirage_v1` runtime absent) | Face/person/object detection, quality metrics, temporal `TrackId` tracking + re-id (Phase 4) |
| Real Offline ASR / NMT Runtimes | Pure-Kotlin VAD aligner & dictionaries (no `.cact`/ONNX/Whisper runtime) | Native/ONNX/sherpa-onnx/LiteRT runtime adapters behind common interfaces (Phases 4, 8, 9, 10) |
| TextTiling & Candidate Generation | None | `ClipCandidateGenerator`, `TranscriptSegmenter` (TextTiling), `SceneBoundaryAnalyzer`, `MomentDetector`, `ClipDeduplicator` (Phase 5) |
| 10-Factor Deterministic Clip Scoring & Cross-Video Ranking | None | `ClipScoringEngine` (`ClipScore`), presets, custom weights, global multi-video montage builder (Phases 6–7) |
| Model Marketplace (`GOOD` / `RECOMMENDED` / `BEST`) & `WorkManager` | Flat 7-model list + `viewModelScope` OkHttp | Hardware-aware tiered recommendations, benchmark history, consent sheet, `WorkManager`, lifecycle eviction (Phases 8–9) |
| Auto-Reframe (`Face`, `Speaker`, `Two-Person Stacked`, smooth crop) | Static manual crop/transform + 1-shot saliency center | Track-driven smoothed keyframed crop paths + safe zones (Phase 11) |
| Prompt-to-Edit (`EditPlan` JSON Schema) | None | Validated `EditPlan` schema planner + deterministic local fallback + editable preview (Phase 13) |
| `ResourceCoordinator` & Checkpointed Recovery | None | Thermal/memory/battery priority queues & Room checkpoints (Phases 15, 17) |

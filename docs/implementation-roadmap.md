# Kimo Editor — Phased Implementation Roadmap (Phase 0)

**Date:** 2026-11-28  
**Goal:** Incrementally upgrade Kimo Editor (`M0–M12` baseline) through Master Mission **Phases 1–19** with zero regressions, strict offline guarantees, and compile/test verification at every phase.

---

## Execution Strategy & Architectural Guardrails

1. **Preserve Existing App & Signing:** Keep `com.kimo` namespace, `com.aistudio.brandmotion.kxmpzq` applicationId, `signingConfigs`, `buildTypes`, `debug.keystore*`, and all M0–M12 workflows intact.
2. **Modularization Without Build Churn:**
   - First extract clean architectural packages and typed interfaces inside `:app` (`core/`, `domain/`, `data/`, `engine/`, `feature/`) in **Phase 2**, breaking up `MainViewModel` (`2,364`L) and `StudioShellScreen` (`2,530`L) incrementally without breaking existing routes or tests.
   - Where native libraries or clean library separation warrant Gradle subprojects (`:core:common`, `:domain:*`, `:engine:*`), introduce them carefully only when Gradle sync & `compile_applet` stay fast and reliable.
3. **Offline-First & Deterministic Core:** All probing, scene cuts, audio DSP, TextTiling fallback, 10-factor clip scoring, timeline edits, and rendering work deterministically offline; AI models enhance results on demand behind typed providers.
4. **Verification Gate After Every Phase:** Run `compile_applet`, run all pure-JVM unit tests (`gradle :app:testDebugUnitTest --tests ...`) plus new phase tests, inspect regressions, and update documentation before advancing.

---

## Phase-by-Phase Roadmap (`Phase 1` → `Phase 19`)

| Phase | Deliverables & Key Components | Primary Verification Gate |
|---|---|---|
| **Phase 1: Reference Repository Analysis** | Inspect PeakCut, ClipsAI, OpenShorts, OpenMontage, SupoClip source trees, pipelines, licenses, Python-only libs, and Kotlin equivalents -> `docs/reference-repository-analysis.md` | License & source verification; update `docs/licensing-register.md` |
| **Phase 2: Clean Architecture** | Typed `domain/*`, `data/*`, `core/*`, `engine/*`, `feature/*` contracts, dependency inversion, `KimoContainer` modularization, begin splitting `MainViewModel` | `compile_applet` + existing 10 pure-JVM suites |
| **Phase 3: Multi-Video Import Studio** | AI Clip Studio entry point, multi-video SAF/Photo Picker session, `MediaAsset` / Room entity (`checksum`, `fileSize`, `frameRate`, `videoCodec`, `audioCodec`, `audioAvailable`, `analysisStatus`), reorder/remove/dedupe, streaming buffers | `compile_applet` + Phase 3 asset/dedupe unit tests |
| **Phase 4: Local Media Intelligence Engine** | `engine/media-probe` (`MediaExtractor` FPS/VFR/codec/bitrate/integrity), adaptive histogram scene/shot detection, full DSP/VAD audio intelligence (RMS, clipping, pause, noise floor), unified ASR interface, CV (`MediaPipe`/`ML Kit`/`LiteRT`/Mirage) with task routing & temporal `TrackId` tracker | `compile_applet` + DSP/scene/tracker/probe unit tests |
| **Phase 5: Intelligent Clip Candidate Generation** | `ClipCandidateGenerator`, `TranscriptSegmenter` (Kotlin TextTiling + embedding optionality + deterministic keyword/sentence fallback), `SceneBoundaryAnalyzer`, `SemanticBoundaryAnalyzer`, `MomentDetector`, `ClipDeduplicator`; 15s/30s/45s/60s/90s/Custom durations; word/sentence-safe cuts | `compile_applet` + TextTiling & boundary unit tests |
| **Phase 6: Multi-Factor Clip Ranking** | Deterministic 10-factor `ClipScoringEngine` (`ClipScore` with explanations, confidence, positive/negative signals, presets, custom weights, missing-signal normalization, zero fake virality claims) | `compile_applet` + scoring/rerank/normalization unit tests |
| **Phase 7: Multi-Video Comparison & Montage** | Cross-video global candidate index, Top-N / highest speech / visual / subject / story / chronological / topic / diversity montages, cross-video duplicate suppression, strict source asset traceability | `compile_applet` + multi-video ranking/montage tests |
| **Phase 8: Model Marketplace & Recommendations** | Expanded `ModelCatalog` (version, URL, pinned revision, SHA-256, ABI, RAM, storage, min SDK, benchmark profile, dependencies) + hardware-aware `ModelRecommendationEngine` (`GOOD` / `RECOMMENDED` / `BEST` per task) + consent sheet | `compile_applet` + recommendation/compatibility tests |
| **Phase 9: Model Download & Runtime Lifecycle** | `WorkManager`-backed resumable HTTPS downloader, queue, notifications, checksum & atomic install, corrupt cleanup, version migration, `ModelLifecycleManager` (`UNLOADED`..`RUNNING`..`UNLOADING`) with low-RAM eviction | `compile_applet` + download/checksum/lifecycle state tests |
| **Phase 10: Python-to-Kotlin Migration** | Native Android replacements & JNI contracts (if needed) for OpenCV/FFmpeg/WhisperX/PyTorch/MediaPipe/YOLO/NumPy/TextTiling/Pillow -> `docs/python-to-kotlin-migration.md` | `compile_applet` + parity/numerical unit tests |
| **Phase 11: Auto-Reframe & Smart Composition** | `9:16`, `16:9`, `1:1`, `4:5`, `3:4`, custom; face/person/active-speaker/2-person stacked/PiP framing; smoothed box crop interpolation (anti-jitter), subtitle-safe zones, manual override | `compile_applet` + crop smoothing & safe-zone tests |
| **Phase 12: Automatic Subtitles Enhancements** | Word-timing fidelity (no invented timings), punctuation, SRT/VTT import & export, editable timeline cue objects, pinch zoom/drag-drop, template & safe-zone polish | `compile_applet` + SRT/VTT import & alignment tests |
| **Phase 13: Prompt-to-Edit System** | Validated `EditPlan` JSON schema planner (optional local instruction model + Gemini assist + deterministic local parser fallback) producing editable timelines/presets/subtitles/transitions/music | `compile_applet` + `EditPlan` schema validation & fallback tests |
| **Phase 14: Unified Motion & Video Rendering** | Shared preview/export effect registry across trimming, splitting, merging, transitions, keyframes, speed ramps, color grading/LUTs, blur, masks, overlays, audio mixing/fades, proxy previews | `compile_applet` + render/composition parity tests |
| **Phase 15: Resource-Aware Processing** | `ResourceCoordinator` tracking memory, thermal status, CPU/GPU, storage, battery/charging, foreground/background priority queue (`Playback > Editing > Inference > Analysis > Thumbnails > Cache`), bounded queues, Room checkpoints & process-death resume | `compile_applet` + scheduler/checkpoint recovery tests |
| **Phase 16: Clip Studio UX & Navigation** | 12-screen AI Clip Studio flow (`Clip Studio Home` → `Export`) integrated cleanly into existing frosted navigation + tablet rail; 9-stage progress & non-destructive partial inspection; decompose oversized Studio files | `compile_applet` + navigation/UX state tests |
| **Phase 17: Storage & Project Persistence** | Versioned Room schema migrations for assets, sessions, scene boundaries, object tracks, transcripts, candidates, scores, edit plans, projects, exports, model states; user-configurable cache eviction (never auto-deleting user originals) | `compile_applet` + Room migration & cache eviction tests |
| **Phase 18: Testing & Validation** | Full test matrix (1 video, multi-video, corrupt, unsupported codecs, silent, speech/music, multi-speaker, low-light, interrupted download, checksum mismatch, process death, offline cold start) -> `docs/qa-report.md`, `docs/performance-report.md`, `docs/offline-validation.md`, `docs/model-benchmark-report.md` | All pure-JVM suites green |
| **Phase 19: Final Release Verification** | Verify all deliverables, Play policy hygiene, `compile_applet` APK assembly, and final sign-off | Clean build + final report |

---

## Final Completion Status (Phases 0–19)

All 20 phases (0 through 19) have been implemented, wired into Kimo Editor, and verified with `compile_applet` and pure-JVM unit test suites:

- **Phase 0–1:** Architecture audit, repository audit, integration matrix, licensing register, and reference repository analysis (`docs/*.md`).
- **Phase 2–3:** Clean architecture ports/domain models (`domain/`, `engine/EngineContracts.kt`), multi-video Room session/asset entities (`MIGRATION_1_2`), and `MultiVideoImportCoordinator`.
- **Phase 4–7:** `AndroidMediaProbeEngine`, `AdaptiveSceneDetector`, `LocalAudioIntelligenceEngine`, `UnifiedSpeechTranscriptionEngine`, `LocalVisionIntelligenceEngine`, `TemporalObjectTracker`, `TextTilingSegmenter`, `ClipCandidateGenerator`, `ClipDeduplicator`, 10-factor explainable `ClipScoringEngine`, and `MultiVideoRankerAndMontageBuilder`.
- **Phase 8–9:** `ModelMarketplaceRepositoryImpl`, `ModelRecommendationEngine`, `ModelLifecycleManager`, `ModelDownloadCoordinator`, plus explicit Pre-Download User Consent dialog in `ModelsScreen.kt`.
- **Phase 10–14:** `docs/python-to-kotlin-migration.md`, `AutoReframeEngine`, SRT/VTT import & subtitle safe zones (`SubtitleFormatter` + `SubtitleStyleEngine` + `StudioAutoSubtitlesDrawer`), `PromptToEditPlanner` + `EditPlanValidator` + `EditPlanToProjectBuilder`, and shared transition/LUT/speed-ramp parity (`MotionCurveEvaluator` + `StudioEffectBuilder`).
- **Phase 15–17:** `ResourceCoordinator` (RAM/thermal/storage/battery priority gating & bounded concurrency), Room `version = 3` (`MIGRATION_2_3`, `AnalysisPersistenceEntities.kt`, `AnalysisRepositoryImpl`), cache limit & clear controls (`SettingsDataStore` + `SettingsScreen`), and modular offline **Smart Clip Studio** UX (`ClipStudioViewModel`, `ClipStudioScreen`, `ClipReviewSheet`, `ClipStudioRoute`).
- **Phase 18–19:** `Phase18ComprehensiveQaUnitTest.kt`, `docs/qa-report.md`, `docs/performance-report.md`, `docs/offline-validation.md`, `docs/model-benchmark-report.md`, and updated `THIRD_PARTY_NOTICES.md`.


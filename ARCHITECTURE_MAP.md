# Kimo Editorial Video Studio — Architecture Map (Phase 0 Audit)

Generated before feature implementation. Every new module extends Kimo's existing single source of truth rather than duplicating models, timeline engines, renderers, or AI gateways.

---

## 1. Existing Kimo Core Mapping

| Domain | Existing Kimo Implementation | Integration / Extension Plan |
|---|---|---|
| **Timeline & Project Schema** | `com.kimo.core.model.EditorProject`, `EditorTrack`, `EditorClip`, `DepthTypographySpec`, `SubtitleCue`, `ClipTransitionSpec`, `VisualElement` | Preserve all existing fields & defaults for backwards JSON compatibility. Add Barsol fields with safe defaults (e.g., `barsolEditorialSpec` / extended `DepthTypographySpec` or `TimelineTransitionType` IDs + curved caption / graphic card visual elements). |
| **Timeline Mutation Engine** | `com.kimo.core.timeline.TimelineEngine`, `com.kimo.features.MainViewModel` (`commandStack.pushBeforeEdit`, `commitScopedMutation`) | Reuse `TimelineEngine` + `MainViewModel` snapshot stack (`TimelineSnapshotManager`) so every Gemini tool call produces an atomic, undoable edit state. |
| **Gemini AI Gateway** | `com.kimo.core.ai.KimoGeminiGateway` (`PRIMARY_GEMINI_MODEL = "gemini-4-hydrogen"` `ThinkingLevel.LOW`, `FALLBACK_GEMINI_MODEL = "gemini-3.5-flash-lite"` `ThinkingLevel.MINIMAL`, App Check configured via `FirebaseAppCheckConfig`) | Extend `KimoGeminiGateway` with `Tool.functionDeclarations(...)` + `Chat` multi-turn function-calling loop and clean-context multimodal grading call. **Never** create a separate Gemini client or use `GEMINI_API_KEY`. |
| **Autonomous AI Pipeline** | `com.kimo.core.ai.AutonomousAiEditPipeline` & `AutonomousAiEditModels` (`AiAutoEditVibe`, `VideoContextDigest`) | Upgrade Stage 1 to consume `VideoInspectorEngine.inspectProject(...)` (`MediaManifest`) and integrate the `BarsolEditorialV1` declarative preset + `SelfGradingLoopController` verification pass. |
| **Speech & Word-Level ASR** | `com.kimo.core.asr.MultiSourceCaptionEngine`, `HybridAsrEngine`, `AudioPcmExtractor`, `StudioSilenceTrimEngine` | Extract word-level millisecond tokens & silence intervals (`> 280ms` below `-38dBFS`) from PCM + ASR output into `MediaManifest`. |
| **Audio Analysis, SFX & Ducking** | `com.kimo.engine.audioanalysis.LocalAudioIntelligenceEngine`, `AudioExtractionManager`, `AudioDuckingEnvelopeEngine`, `SoundLibraryCatalog`, `KimoSpeechAudioProcessor` | Reuse `AudioExtractionManager` & `AudioPcmExtractor` for 50ms RMS envelope + onset beat grid; register Barsol SFX cues (`whoosh_whip`, `sub_slam`, `film_burn`, `card_fan`, `fire_crackle`, `glitch_snap`) in `SoundLibraryCatalog`; drive voice-ducked BGM (`-10dB` / `-14 LUFS`) via `AudioDuckingEnvelopeEngine`. |
| **Vision, Segmentation & Face Safe Zones** | `com.kimo.core.rendering.SubjectCutoutMaskEngine` (ML Kit Selfie Segmentation), `com.google.mlkit:face-detection:16.1.7`, `LocalMediaAnalyzer` | Compute normalized `SubjectSafeZone` (`left, top, right, bottom`) via ML Kit Face Detection + Subject bounds; upgrade `SubjectCutoutMaskEngine` / `SubjectDepthCompositeEffect` with 3×3 Gaussian smoothing, steep sigmoid anti-halo (`1/(1+exp(-12*(m-0.5)))`), 3-frame temporal ring buffer, per-clip `cacheDir/masks/<clipHash>.r8` cache, and silhouette mode (`#0A0A0A` subject over `#5A0D0A` crimson / `#EDE8DF` cream). |
| **Preview & Export Rendering Parity** | `StudioCompositionFactory`, `StudioEffectBuilder`, `BasicMediaExporter`, `DepthTypographyBurnInOverlay`, `VisualCompositionEffect`, `StudioInteractiveCanvas`, `BehindSubjectTypographyLayer`, `TimelineTransitionLibrary` | Wire `TimedShaderEffect` (`BaseGlShaderProgram` + GLSL shaders in `assets/shaders/`) and `CurvedPathCaptionOverlay` / `ProceduralGraphicCards` / `SubjectDepthCompositeEffect` identically in both `StudioCompositionFactory` (preview/export) and live Compose canvas (`StudioInteractiveCanvas`). |
| **Bundled Fonts (`res/font/`)** | `FontCatalogRepository` & `res/font/*.ttf` (25 bundled fonts: `anton.ttf`, `bebas_neue.ttf`, `oswald.ttf`, `caveat.ttf`, `dancing_script.ttf`, `montserrat.ttf`, `space_grotesk.ttf`, `bangers.ttf`, `syne.ttf`, etc.) | Map all 4 Barsol Font Roles cleanly to already-bundled offline `.ttf` fonts without network font fetching. |
| **Studio UI & Navigation** | `StudioShellScreen`, `StudioAiAnalyzeDrawer`, `StudioDockHubsUi`, `StudioWorkspaceComponents` | Dock AI Copilot drawer cleanly into `StudioShellScreen` / `MainViewModel` with streaming messages, clickable timestamp tool pills, self-grade scorecard, one-tap `"Apply Barsol Editorial Template"`, and `"Revert AI Pass"`. Enforce `48.dp` touch targets, M3 tokens, `testTag`, and `contentDescription`. |

---

## 2. Target Module Layout (Phases 1–5)

1. **Phase 1 — `com.kimo.ai.inspector` (`VideoInspectorEngine.kt`, `MediaManifestModels.kt`)**
   - `MediaManifest`, `WordTimestampToken`, `SilenceGapMs`, `AudioEnergyRmsSample`, `SubjectSafeZone` (`@Serializable`).
   - Frame extraction via Media3 `FrameExtractor` (with `MediaMetadataRetriever` resilience fallback) → 4×3 numbered `360x640` contact sheet JPEG (`ContactSheetBuilder`).
   - 50ms RMS energy envelope + onset beat grid + silence gap intervals (`> 280ms`, `< -38dBFS`) + ASR word tokens + ML Kit face-safe boxes.

2. **Phase 2 — `assets/shaders/` & `com.kimo.core.rendering` / `com.kimo.ai.barsol`**
   - `assets/shaders/kimo_quad.vert`, `WhipPanPillarWipe.frag`, `AnamorphicRedLightLeak.frag`, `IrisSlitSplit.frag`, `PixelateReveal.frag`, `EmberBurnDissolve.frag`.
   - `TimedShaderEffect.kt` (`GlEffect` / `BaseGlShaderProgram` shared across preview & export).
   - `SubjectDepthCompositeEffect.kt` (smoothed sigmoid temporal-stabilized cutout mask + `uSilhouetteMode` + `.r8` mask disk cache).
   - `CurvedPathCaptionOverlay.kt` (`BitmapOverlay` + `drawTextOnPath` + `ARC_BELOW_SHOULDERS` / `ARC_OVERHEAD` / `ORBIT_ELLIPSE` + mixed-font crimson pop + Compose parity renderer).
   - `ProceduralGraphicCards.kt` (`FannedCardDeckEffect`, `SilhouetteFlipCardEffect`, Barsol `VisualElement` builders).
   - `BarsolSfxCatalog` additions in `SoundLibraryCatalog.kt` + BGM ducking helper.
   - `BarsolEditorialV1.kt` (`@Serializable` declarative style DNA: `#FFFFFF`, `#C81912`, `#0A0A0A`, `#EDE8DF`, `#5A0D0A`, 4 font roles, 1.5–2.5s pacing, punch-in jump scales `1.0x -> 1.15x -> 1.25x`).

3. **Phase 3 — `com.kimo.ai.tools` (`EditorialToolRegistry.kt`, `TimelineToolExecutor.kt`, `StyleMemoryStore.kt`, `KimoCopilotOrchestrator.kt`)**
   - 18 Gemini `FunctionDeclaration` tools bound to `KimoGeminiGateway` multi-turn `Chat` execution loop.
   - `StyleMemoryStore` persisting `filesDir/StyleMemory.json` and injected into every Gemini prompt.
   - Atomic snapshot creation & rollback before/during AI tool execution.

4. **Phase 4 — `com.kimo.ai.critic` (`SelfGradingLoopController.kt`, `SelfGradeReport.kt`)**
   - Composite contact-sheet sampling at cut midpoints, behind-subject peaks, and 0.5s intervals.
   - Clean-context Gemini Multimodal Critic scoring 6 weighted axes (0–100): Mask Integrity (20), Caption Safe Zone (20), Pacing & Rhythm (15), Typography & Palette (15), Transition & Shader Polish (15), Audio-Visual Sync (15).
   - Iterative patch loop (max 3 passes) with regression rollback guard (`totalScore >= 85 && criticalDefects.isEmpty()`).

5. **Phase 5 — `com.kimo.features.studio` (`StudioAiCopilotSheet.kt` + `MainViewModel` / `StudioShellScreen` integration)**
   - Streaming chat messages, clickable tool-execution pills (seek playhead), 6-axis Self-Grade Scorecard card, one-tap `"Apply Barsol Editorial Template"`, and `"Revert AI Pass"`.

---

## 3. Dependency & Verification Notes
- **Media3 Inspector**: `androidx.media3:media3-inspector:1.11.1` & `androidx.media3:media3-inspector-frame:1.11.1` match `media3 = "1.11.1"` in `libs.versions.toml` and will be added cleanly in Phase 1.
- **GL Effects & Shaders**: OpenGL ES shaders (`TimedShaderEffect`) + Media3 `BitmapOverlay` work natively on Android 7.0+ (minSdk 24) with Media3 `Transformer` and `CompositionPlayer`—zero external native binary risk. Optional FFmpegKit hybrid wrapper can be checked carefully or avoided if Maven artifact resolution fails in sandbox.
- **Testing**: Local JVM + Robolectric unit tests (`@Config(sdk = [36])`, `testOptions.unitTests.isIncludeAndroidResources = true`) — no `androidTest/` or `adb`.

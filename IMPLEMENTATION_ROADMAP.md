# Kimo Studio — 18-Phase Implementation Roadmap (`IMPLEMENTATION_ROADMAP.md`)

**Audit Phase:** Phase 1 — Full Repository and Product Audit  
**Source of Truth:** `/plan.md`  
**Execution Policy:** Strictly sequential, one phase at a time. Each phase must compile cleanly (`compile_applet`), pass relevant JVM/Robolectric tests (`gradle :app:testDebugUnitTest`), preserve preview-to-export parity where applicable, and satisfy the Definition of Done before starting the next phase.

---

## Architecture & Module Mapping (Android Kotlin + Jetpack Compose)

To preserve existing working Android modules while eliminating god-files (`StudioShellScreen.kt` = 3,678 lines, `StudioTimelineSection.kt` = 1,623 lines, `CameraViewModel.kt` = 1,304 lines), the rebuild progressively organizes `app/src/main/java/com/kimo/` into clean feature packages:

```text
app/src/main/java/com/kimo/
├── design/
│   ├── tokens/        # Phase 2: KimoTokens, KimoColorScheme, KimoTypography, KimoLayout, KimoMotion
│   ├── icons/         # Phase 3: Internal custom SVG ImageVector icon library (KimoIcons)
│   └── components/    # Phase 3: KimoSlider, KimoButton, KimoToggle, KimoBottomDrawer, KimoCard, etc.
├── navigation/        # Phase 4: KimoApp shell, adaptive bottom bar / rail, routes
├── features/
│   ├── ideas/         # Phase 4: Edits-style Ideas & Stickies masonry hub + Collections
│   ├── inspiration/   # Phase 4: Inspiration / Templates discovery hub
│   ├── projects/      # Phase 4: Clean Projects management hub
│   ├── settings/      # Phases 2, 4, 18: Theme/Accent presets, camera/editor/performance settings
│   ├── camera/        # Phases 5–6: Modularized capture, sensors, zoom, focus/EV, slow-mo, greenscreen, teleprompter, review
│   └── studio/        # Phases 7–12: Modularized canvas, timeline, clips, curves, typography, captions, audio, motion, effects
└── core/
    ├── motion/        # Phases 3, 11: Shared physics/easing/Bezier engine + 17 presets + 60 recipes
    ├── effects/       # Phases 12, 15: 200+ procedural GPU effects & transitions registry
    ├── fonts/         # Phase 10: 200+ on-demand searchable Google Fonts repository + cache
    ├── ai/            # Phase 13: Firebase AI Logic Creative Director
    ├── rendering/     # Phase 14: Unified GLSL/Media3 render graph, pooled scrubber, DeviceRenderProfile
    └── export/        # Phase 16: High-parity exporter, smart fallback, autosave & crash recovery
```

---

## Sequential Phase Execution Plan (Phases 2 → 18)

### Phase 2 — Complete Design Token System
- **Depends On:** Phase 1
- **Key Modules:** `design/tokens/KimoTokens.kt`, `design/tokens/KimoTheme.kt`, `design/tokens/KimoMotionTokens.kt`, `core/database/SettingsDataStore.kt`, `features/settings/SettingsScreen.kt`
- **Deliverables:**
  - Full semantic color tokens (`background`, `elevatedBackground`, `surface`, `secondarySurface`, `textPrimary`, `textSecondary`, `disabledText`, `border`, `divider`, `primaryAccent`, `secondaryAccent`, `active`, `selected`, `warning`, `error`, `success`, `recording`, `playback`, `audioWaveform`, `videoWaveform`, `selectionHandles`).
  - Complete typography, spacing, control-height, touch-target (48dp min), icon-size, panel-dimension, radius, border, elevation, and blur token scales.
  - Dark, Light, System Dynamic, User-Selected Accent Color (with WCAG AA contrast derivation), and Saved Theme Presets persisted in DataStore.
  - Sweep and eliminate all 221 hardcoded `Color(0x...)` literals across the app.
- **Exit Gate:** `compile_applet` passes; grep confirms `Color(0x` restricted strictly to `design/tokens/` definitions and user preset swatches; Light & Dark themes render consistently across all screens.

### Phase 3 — Custom Component System & Internal SVG Icon Library
- **Depends On:** Phase 2
- **Key Modules:** `design/components/` (`KimoSlider.kt`, `KimoButton.kt`, `KimoToggle.kt`, `KimoBottomDrawer.kt`, `KimoSegmentedControl.kt`, `KimoFloatingBar.kt`, `KimoCard.kt`), `design/icons/KimoIcons.kt`, `core/ui/icons/AppIcons.kt` (compatibility shim → migration), `app/build.gradle.kts`
- **Deliverables:**
  - Signature `KimoSlider` with slim rounded track and curved vertical `2×4` pill thumb that expands smoothly on touch/drag with haptic detents and double-tap reset.
  - Complete custom button, toggle, segmented control, chip, badge, tooltip, and unified `KimoBottomDrawer` family replacing all 54 M3 `Slider`, 21 `ModalBottomSheet`, and 14 `Switch` calls.
  - 100% internally authored custom SVG `ImageVector` icon library (`KimoIcons`) with consistent stroke weight and active/inactive states; remove `libs.phosphor.icon` from `build.gradle.kts`.
  - Centralized `LocalKimoMotion` physics engine honoring `reducedMotionEnabled`.
- **Exit Gate:** `compile_applet` passes; zero Phosphor icon imports; zero stock Material 3 `Slider`/`ModalBottomSheet`/`Switch` in feature screens.

### Phase 4 — App Shell, Navigation & Creator Hub (`Ideas` / `Projects` / `Inspiration`)
- **Depends On:** Phases 2–3
- **Key Modules:** `navigation/KimoApp.kt`, `features/ideas/IdeasHubScreen.kt`, `features/studio/SavedStudioScreen.kt`, `features/studio/TemplatesScreen.kt`
- **Deliverables:**
  - Instagram Edits-inspired `Ideas` screen matching `/public/assets/aistudio/image_8da8341f.png`: top `Stickies`, `Saved`, `Collections` tiles + 2-column masonry grid of video covers and pastel sticky notes.
  - Clean 5-destination compact bottom navigation bar (mobile) & adaptive `NavigationRail` (tablet/foldable `>= 600.dp`) with safe-area and IME keyboard awareness.
  - `Projects` hub upgraded with a rounded bottom `+` FAB opening a crisp floating action menu (`Upload Media`, `Prompt Brief`, `Record Camera`, `Templates`) that launches a dedicated Upload Drawer or dedicated Prompt Creation Drawer without jarring screen hops.
  - Media-required entry guard preserved; clean project creation, rename, duplicate, search, and delete flows.
- **Exit Gate:** `compile_applet` + navigation & hub unit tests pass.

### Phase 5 — Reengineered iPhone-Inspired Camera Capture Engine
- **Depends On:** Phases 2–4
- **Key Modules:** `feature/camera/` (modularized into `capture/`, `sensors/`, `zoom/`, `focus/`, `greenscreen/`, `recording/`)
- **Deliverables:**
  - Single consolidated `CameraOrientationSensor` (fixing duplicate accelerometer listeners `CAM-06`).
  - True Camera2-derived optical zoom stops (`CAM-04`) + container-proportional logarithmic curved zoom dial with optical haptic detents.
  - Smooth Tap-to-Focus + AE/AF Lock long-press + coupled iPhone-style vertical EV sun drag.
  - Dedicated `SLOW_MO` capture mode querying hardware high-speed 60/120/240fps capability (`CAM-03`).
  - Real-time GPU `SurfaceProcessor` / GLSL Horizontal Lock (`CAM-01`) and GPU Green Screen supporting both **photo and video** backdrops (`CAM-02`) with preview-to-recording parity.
- **Exit Gate:** `compile_applet` + `CameraStudioVerificationTest` expanded and passing.

### Phase 6 — Camera Settings, Teleprompter, Opener Cards & Clip Review Drawer
- **Depends On:** Phase 5
- **Key Modules:** `feature/camera/presentation/TeleprompterOverlay.kt`, `ClipReviewDock.kt`, `CameraToolSheets.kt`, `CameraViewModel.kt`, `core/database/CameraPreferencesDataStore.kt`
- **Deliverables:**
  - Container-normalized teleprompter dragging/resizing with complete DataStore persistence (`CAM-07`).
  - Opener title cards editable inline and preserved as editable `TrackType.TEXT` clips on editor handoff (`CAM-05`).
  - Rebuilt `ClipReviewDock` using `StudioBottomDrawer` with true decoded `VideoSize` aspect-fit playback, quick trim, delete, re-record, and instant import to editor (`CAM-08`).
  - iPhone-style scrollable & draggable centered Camera Mode Carousel (`Video | Photo | Slow-Mo`), clean minimal header (no duplicate controls), smooth Big "D" semicircular radial zoom dial with focal-length callouts (`13mm`/`26mm`/`52mm`), and unified frosted-glass Tools Option Window (`Flash`, `H-Lock`, `Timer`, `Res`, `FPS`, `Grid`, `Level`, `HDR`, `Settings`) opened by tapping Tools or long-pressing active mode.
  - Hardware-derived resolution/FPS/HDR settings, unlimited recording with low-storage/thermal safeguards, verified Oriserve Hinglish Swift/Apex ONNX links (`di12355/whisper-hinglish-swift-onnx`, `onnx-community/Whisper-Hindi2Hinglish-Apex-ONNX`) & simplified zero-default Model Selector UI.
- **Exit Gate:** `compile_applet` + camera persistence & review unit tests pass.

### Phase 7 — Media Library, Dedicated Assets & Sticker Picker, Audio Extraction, Voiceover & Music System
- **Depends On:** Phases 3–4
- **Key Modules:** `core/assets/` (`AssetLibraryRepository.kt`, `OpenSourceStickerClient.kt`, `BuiltInAssetsCatalog.kt`), `features/studio/assets/AssetsStickerPickerDrawer.kt`, `core/audio/`, `features/studio/audio/`, `core/media/`
- **Deliverables:**
  - **Dedicated Assets & Sticker Picker** (`StudioBottomDrawer`): categorized drawer & menu (`Stickers`, `Frames`, `Shapes`, `Badges`, `Callouts`, `Social`, `Open Library`), filter chips (`Built-In`, `Open Source`, `Favorites`, `Recent`, style filters), and instant search across both built-in and remote catalogs.
  - **Built-In Offline Packs**: customizable vector **Frames** (Polaroid, Filmstrip, Viewfinder HUD, Editorial Mat, Neon, Tape/Stamp), **Stickers** (Creator badges, arrows, highlights, sparkles, reactions), and **Shapes** (geometric primitives, speech bubbles, bursts, ribbons, blobs) ready instantly with color/stroke/opacity controls.
  - **Open-Source Dynamic On-Demand Library**: live HTTP integration with open-source sticker/vector APIs (Iconify OpenMoji/Noto/Fluent Emoji & Openverse/Wikimedia CC0 illustrations) featuring **dynamic infinite scroll pagination**, local disk/LRU caching, license metadata, and graceful offline fallback.
  - One-tap **Extract Audio** from any video clip into an independent editable audio track.
  - Real-time timeline **Voiceover Recorder** with live level metering, countdown, and automatic waveform clip insertion.
  - Categorized **Music & Sound Effects** drawer with beat markers, trim/fade-in/fade-out, volume keyframing, and clear licensing attribution.
- **Exit Gate:** `compile_applet` + asset catalog search/pagination, built-in pack, audio extraction & timeline sync tests pass.

### Phase 8 — True Multi-Point Tone Curve & Interactive Cubic Bezier Easing Editor ✅ COMPLETED
- **Depends On:** Phases 2–3
- **Key Modules:** `features/studio/color/KimoToneCurveEditor.kt`, `core/color/SplineLutGenerator.kt`, `core/color/ColorGradingEngine.kt`, `features/studio/motion/KimoBezierCurveEditor.kt`, `design/components/StudioComponents.kt`, `features/studio/StudioTimelineSection.kt`, `feature/camera/sensors/CameraOrientationSensor.kt`, `feature/camera/presentation/components/CameraZoomSelector.kt`
- **Deliverables:**
  - Monotonic cubic Hermite spline Tone Curve editor (`ED-01`): Master/R/G/B channels, luminance histogram backdrop, ghost channel curves, tap-to-add (up to 9 points), smooth X/Y drag, double-tap/button remove, presets, and 256-entry 1D LUT (`ToneCurveLutGlEffect`) shared by GPU preview and export.
  - Interactive Cubic Bezier easing editor (`ED-05`) with draggable P1/P2 handles, tangent arms, overshoot headroom (`-0.45..1.45`), named presets, `cubic-bezier(...)` readout, and live animated velocity dot persisted on keyframes.
  - Cross-app UX & Camera upgrades integrated and verified:
    - Horizontal-thumb scaling `StudioSlider` (thumb + track scale smoothly on tap/drag) and universal `Modifier.kimoPressScale` tactile interaction across buttons, chips, cards, and icon controls.
    - Tightened Projects `+` FAB bottom spacing; AI-first `DedicatedPromptDrawer` with optional Reference Image/File analysis (never blindly appended to timeline).
    - Cascading `deleteProject` across Room entities (`camera_recordings`, `storyboard_scenes`, `creator_ideas`) and active state; `PullToRefreshBox` and long-press Contextual Top Header Action Bars on all 4 main tabs (`Projects`, `Ideas`, `Templates`, `Saved`).
    - Mutually exclusive `TimelineGestureOwner` (`POSITION_BAR` vs `RULER_DRAG`) with magnetic clip-edge snapping, floating timecode scrub badge, and pinch-to-zoom timeline scale.
    - Samsung S26-style full `-180..180°` Horizon Lock (`TYPE_GAME_ROTATION_VECTOR` → `TYPE_ROTATION_VECTOR` → software gyro+accel complementary filter → accel fallback) with adaptive zero-black-corner crop scaling.
    - Camera2 `HIGH_QUALITY` ISP tuning (`NOISE_REDUCTION`, `EDGE`, `COLOR_CORRECTION`, `ABERRATION`, `TONEMAP`, `AE_ANTIBANDING`) + fixed non-blown-out `CAMERA_GRADE_SHADER` highlight shoulder.
    - Meta Edits-style Subject Cutout Green Screen defaulting to Chroma Green (`#00B140`) with AGSL/OpenGL preview-to-export parity and subject size controls.
    - Mathematically aligned Big "D" semicircular zoom dial ticks (`zoomRatioToNormalized` / `buildAlignedZoomDialTicks`), max-Z (`zIndex(1000f)`) Teleprompter overlay, and 3:4 vertical (`72dp × 96dp`) single-ref onboarding cards across Filters, Effects, Motion, and Templates.
- **Exit Gate:** `compile_applet` + `SplineAndBezierPhase8Test` unit tests verifying spline interpolation (`f(x_i) == y_i`), monotonicity, Bezier overshoot, 360° horizon crop math, and aligned zoom dial ticks.

### Phase 9 — Reengineered Multi-Track Timeline, Stability, Pro Camera & Edits Studio Workspace ✅ COMPLETED
- **Depends On:** Phases 3–4, 7–8
- **Key Modules:** `features/studio/StudioVoiceoverRecordBar.kt`, `features/studio/StudioTimelineSection.kt`, `features/studio/StudioContextualDock.kt`, `features/studio/StudioTextStylePanel.kt`, `features/studio/StudioInteractiveCanvas.kt`, `features/studio/StudioShellScreen.kt`, `features/MainViewModel.kt`, `core/asr/OnnxWhisperAsrRuntime.kt`, `core/assets/OpenSourceStickerClient.kt`, `feature/camera/`
- **Deliverables:**
  - **Upload & Reopen Crash Fix + Explicit Extract Audio:** Moved waveform/audio jobs off main thread with defensive `runCatching`, disabled automatic video-to-audio extraction on upload/reopen, and added dedicated 1-tap `Extract Audio` action on the Video contextual dock (`StudioContextualDock.kt`).
  - **AI-First Prompt-to-Video Creation:** Prompt-created projects immediately synthesize styled 1080p storyboard scenes, Ken Burns keyframes, 2027 borderless editorial titles, and synchronized subtitle cues without forcing an upload gate.
  - **Offline Subtitle & Open-Source Asset Fixes:** Upgraded `OnnxWhisperAsrRuntime` to support HuggingFace Optimum merged KV-cache decoders (`use_cache_branch` / `past_key_values.*` <-> `present.*` for Oriserve Hinglish Swift/Apex) with automatic installed ASR model discovery; upgraded `OpenSourceStickerClient` with mobile TLS timeouts, dual Iconify mirror failover, and clean keyword query normalization.
  - **Pro Camera Studio Overhaul:** Portrait-locked camera activity with rotating icons/badges & Teleprompter (`sensorUiRotationDeg`); `0.5x` ultra-wide wheel stop with automatic physical ultra-wide rear lens switching; 360° unwrapped Horizon Lock + gyro micro-shake compensation; fixed Focus/EV vertical drag handle; MediaPipe `SelfieSegmenter` subject cutout matte for Green Screen; mathematically dead-centered 1:1 live-draggable `CameraModeCarousel`; strictly mode-aware controls (`PHOTO` / `VIDEO` / `SLOW_MO`) with zero duplicate chrome and synced on-screen Slow-Mo Speed + FPS bar; 2027 minimal borderless Opener viewfinder typography.
  - **Phase 9 Studio Editor Upgrades:** Fixed single-finger horizontal drag-to-scroll on the multi-track timeline by converting pinch zoom to a 2-finger-only detector (`StudioTimelineSection.kt`); created slim translucent bottom `StudioVoiceoverRecordBar` with 1-tap floating draggable `StudioEditorTeleprompterOverlay` so creators can watch the video, read their script, and record voiceover simultaneously; updated default `TextOverlayStyleSpec` and quick presets to 2027 minimal borderless editorial typography.
- **Exit Gate:** `compile_applet` + `Phase9StabilityCameraAndEditorUnitTest` and full JVM/Robolectric test suite passing.

### Phase 10 — Typography Engine (200+ Fonts) & Pro Captions System
- **Depends On:** Phases 3, 9
- **Key Modules:** `core/fonts/FontCatalogRepository.kt`, `features/studio/typography/`, `core/subtitles/`
- **Deliverables:**
  - On-demand searchable 200+ Google Fonts catalog (categories: Sans, Serif, Display, Handwritten, Monospace, Editorial; favorites; instant lazy download + disk caching; never loads all 200 at once).
  - Full text controls: weight, tracking, line height, outline, shadow, glow, background pill, alignment, curve/warp, opacity.
  - Pro Captions engine: word-level timing, active-word highlight, karaoke/pop/typewriter styles, full styling parity between preview and burn-in export.
- **Exit Gate:** `compile_applet` + font catalog search/cache and caption timing unit tests pass.

### Phase 11 — Motion Design Engine (17 Named Presets + 60 Animation Recipes + Keyframes)
- **Depends On:** Phases 8–10
- **Key Modules:** `core/motion/MotionPresetEngine.kt`, `core/motion/AnimationRecipeRegistry.kt`, `features/studio/motion/`
- **Deliverables:**
  - All 17 named creative motion presets + 60 reusable parameterizable animation recipes (In, Out, Loop, Text per-word/char, Camera motion).
  - Visual keyframe diamond lane on timeline clips with custom Bezier easing (`Phase 8`), copy/paste keyframes, and synchronized playback.
- **Exit Gate:** `compile_applet` + deterministic keyframe & preset evaluation tests pass.

### Phase 12 — 200+ Procedural Visual Effects & Motion Graphics Registry
- **Depends On:** Phases 11, 14 (shared shader primitives)
- **Key Modules:** `core/effects/EffectsRegistry.kt`, `core/effects/shaders/`, `features/studio/effects/`
- **Deliverables:**
  - Parameterized, lazily instantiated registry of 200+ real visual effects, film/LUT looks, optical glows, distortions, retro/VHS/CRT, light leaks, split-screens, vignettes, particles, and motion graphics overlays—all built from reusable GPU shader primitives.
  - Category tabs, search, favorites, real-time intensity/parameter sliders (`KimoSlider`), and live thumbnails.
- **Exit Gate:** `compile_applet` + registry completeness & shader parameter validation tests pass.

### Phase 13 — AI Creative Director (Firebase AI Logic / Gemini)
- **Depends On:** Phases 4, 9–11
- **Key Modules:** `core/ai/FirebaseGeminiMediaAnalyzer.kt`, `core/ai/AiCreativeDirector.kt`, `features/studio/ai/`
- **Deliverables:**
  - Fix invalid `"gemini-3.8-flash"` model ID (`APP-05`) → valid `gemini-2.5-flash` via Firebase AI Logic (`Firebase.ai`) with structured JSON output.
  - Creator-controlled AI Creative Director: scene pacing & smart-cut suggestions, hook/title/script generator, caption polish, template/effect/music recommendations with one-tap preview & undoable apply.
  - Graceful offline and error states (zero fake hardcoded AI answers).
- **Exit Gate:** `compile_applet` + JSON schema parsing & failure-handling unit tests pass.

### Phase 14 — Unified GPU-Accelerated Rendering Engine & Performance Optimization
- **Depends On:** Phases 8, 11–12
- **Key Modules:** `core/rendering/RenderGraphCompiler.kt`, `core/rendering/GlShaderEffects.kt`, `core/rendering/PooledFrameExtractor.kt`, `core/rendering/DeviceRenderProfile.kt`
- **Deliverables:**
  - Single unified render graph shared by live preview and export—eliminating `HardwarePreviewBuffer` vs. `StudioEffectBuilder` divergence (`RND-04`).
  - Animated two-pass separable GLSL blur shader wired to `KeyframeProperty.BLUR` (`RND-03`) and 1D Tone Curve LUT shader (`ED-01`).
  - Pooled frame extractor with memory-bounded `LruCache` replacing per-bucket `MediaMetadataRetriever` (`RND-05`).
  - `DeviceRenderProfile` for adaptive preview proxies and thermal/memory safety (`RND-06`).
- **Exit Gate:** `compile_applet` + rendering graph parity & cache eviction unit tests pass.

### Phase 15 — Professional GPU Transitions Engine
- **Depends On:** Phase 14
- **Key Modules:** `core/motion/TimelineTransitionLibrary.kt`, `core/effects/transitions/GpuTransitionShaders.kt`
- **Deliverables:**
  - Full categorized GPU transition library (Cross Dissolve, Dip to Black/White, Directional Wipes, Whip Pan with Motion Blur, Zoom Burst/Punch, Spin, Blur Dissolve, Glitch, Light Flash, Spring Pop, Film Burn, Radial Wipe).
  - 100% preview-to-export parity (`RND-01`): every transition compiles into Media3 `GlEffect` for MP4 export with adjustable duration and easing.
- **Exit Gate:** `compile_applet` + transition curve & export-graph inclusion tests pass.

### Phase 16 — Export Pipeline, Autosave & Crash Recovery
- **Depends On:** Phases 14–15
- **Key Modules:** `core/export/BasicMediaExporter.kt`, `core/storage/ProjectRecoveryManager.kt`, `features/studio/export/`
- **Deliverables:**
  - Faithful export retry strategy preserving all color grades, transitions, blur/motion keyframes, and text/caption burn-ins (`RND-02`).
  - Hardware-derived resolution/FPS/HDR/bitrate selector with accurate file-size estimation, live progress/cancel, gallery save, and share sheet.
  - Periodic debounced autosave + crash-recovery prompt on relaunch + missing-media batch relink.
- **Exit Gate:** `compile_applet` + export config, fallback policy, and crash recovery tests pass.

### Phase 17 — Automated QA, Verification & Performance Benchmarks
- **Depends On:** Phases 2–16
- **Key Modules:** `app/src/test/java/com/kimo/` (JVM + Robolectric test suites)
- **Deliverables:**
  - Comprehensive automated verification covering Camera, Editor, Timeline, Curves, Fonts, Effects, Transitions, AI Director schema, Rendering Graph, Export, and Recovery.
  - Produce all 5 Phase 17 reports: `CAMERA_TEST_REPORT.md`, `EDITOR_TEST_REPORT.md`, `UI_UX_TEST_REPORT.md`, `RENDERING_BENCHMARKS.md`, `REGRESSION_REPORT.md`.
- **Exit Gate:** `gradle :app:testDebugUnitTest` passes 100% with zero regressions.

### Phase 18 — Final Product Polish & Release Readiness
- **Depends On:** Phase 17
- **Deliverables:**
  - Full visual, accessibility (`contentDescription`, 48dp targets, contrast, font scaling), and localization (`strings.xml` zero raw copy) audit pass across every screen.
  - Remove dead code, duplicate controls, unused assets/dependencies, and stale legacy docs.
  - Deliver final commercial-readiness Feature Implementation Matrix.
- **Exit Gate:** Clean `compile_applet` + full test suite green + release readiness checklist verified.

# Final Master Agentic Prompt: Complete Video App Transformation

**Research-backed specification · Native Android Execution · 18 implementation phases**

**Mission:** Completely transform the existing Android application into a premium, creator-first native video production studio inspired by Instagram Edits, the simplicity and ergonomics of iPhone Camera, and the creative power of professional non-linear video-editing and motion-graphics software.

---

## 1. Research Findings and Design Direction

Three reference principles anchor the product transformation:

1. **Instagram Edits — Creator Workflow**  
   Frame-accurate editing, multitrack timelines, camera capture, teleprompter, captions, green screen, transitions, reusable templates, object-aware AI effects, links, cutouts, restyle, beat sync, search, and creative tools.  
   *(References: Meta April 2025 launch, December 2025 feature update, April 2026 product update — adjustable tools, teleprompter improvements, caption customization, speed curves, subject/object AI effects, titles, and storyboards.)*
2. **iPhone Camera / Apple Camera Control HIG — Capture Experience**  
   Large unobstructed viewfinder, zero duplicate controls, context-aware tools, gesture-based zoom/exposure adjustments, responsive portrait/landscape adaptation, and appropriately sized contextual sheets.
3. **Professional Editing & Motion Design (Vclip / NLE Principles)**  
   Non-destructive multitrack editing, visual effect inspectors, interactive Bezier keyframe & tone curves, GPU compositing, 2.5D/kinetic animation, and 200+ parameterized motion and effect presets.

**Target Design Language:** Dark-first, spatial, fluid, precise, rounded, compact, tactile, content-focused, and creator-first — retaining **Kimo Editor**'s own brand identity while matching flagship native quality.

---

# MASTER AGENTIC UPDATE PLAN
# NATIVE ANDROID CREATOR STUDIO
## Jetpack Compose + CameraX + Media3 + Professional Motion Graphics

**PLATFORM:** Native Android  
**LANGUAGE:** Kotlin  
**UI:** Jetpack Compose (custom tokens, custom drawing primitives, in-house SVG `ImageVector` icon system)  
**ARCHITECTURE:** Modular, lifecycle-aware MVVM / Unidirectional Data Flow  
**IMPLEMENTATION:** 18 sequential phases (Phases 0–18)

---

# PART 1 — PROJECT MISSION & MANDATORY RULES

## 1. Engineering Team Role
Act as a Principal Android Architect, Jetpack Compose Engineer, CameraX Engineer, Media3 Video Editor Engineer, OpenGL ES Graphics Engineer, Computer Vision Engineer, Motion Graphics Developer, Accessibility/Performance Engineer, and Android QA Engineer.

Do not use React Native, Flutter, WebView, Remotion, GSAP, or a web runtime as the foundation for the camera, timeline, rendering, or editor. Build a pure native Android application using Android-native libraries and APIs.

## 2. Mandatory Implementation Rules
1. Inspect the existing repository before modifying it.
2. Preserve working functionality, migrations, and user project data.
3. Do not duplicate existing services or create competing rendering engines.
4. Use Kotlin and strict typing (sealed UI states, immutable models, zero `Any` / unsafe casts).
5. Avoid redundant dependencies (`gradle/libs.versions.toml` is the single version source).
6. Use lifecycle-aware architecture (`ViewModel`, `StateFlow`, `collectAsStateWithLifecycle`).
7. Never execute heavy I/O, AI inference, or frame decoding on the main thread.
8. Never fake camera hardware capabilities (8K, 120/240 FPS, HDR10, optical zoom stops).
9. Never simulate editing operations or show dead placeholder controls.
10. Never display a success message for an incomplete operation.
11. All applied filters, LUTs, tone curves, doodles, cutouts, captions, and transitions must work in preview and Media3 export parity.
12. All editing must be 100% non-destructive (original media untouched).
13. Implement real persistence (`Room`, `DataStore`, `MediaStore`, `Photo Picker`, `SAF`).
14. Test and compile after every phase (`compile_applet` + `gradle :app:testDebugUnitTest`).
15. Execute real implementations, not documentation-only placeholders.
16. Where a device hardware limit prevents a capability, fall back honestly and surface capability notices clearly.

---

# PART 2 — NATIVE ANDROID TECHNOLOGY STACK

### Native UI
- Kotlin + Jetpack Compose BOM (`Foundation`, `UI`, `Animation`, `Graphics`, `Material 3` tokens).
- Navigation Compose (`@Serializable` type-safe routes) + adaptive `WindowSizeClass` layouts (`NavigationBar` compact / `NavigationRail` wide).
- AndroidX Lifecycle, Coroutines, `StateFlow`, `ViewModel`.
- Custom internally authored SVG `ImageVector` icon library (`com.kimo.core.ui.icons`) replacing external icon packs, plus custom canvas buttons, sliders, color pickers, curves, and drawers.

### Camera
- CameraX (`camera-core`, `camera-lifecycle`, `camera-camera2`, `camera-video`, `camera-view`, `camera-extensions`).
- Camera2 interop (`Camera2Interop`, `Camera2CameraInfo`, `CameraCharacteristics`) for physical ultra-wide/telephoto/logical zoom bounds, exposure step ranges, AE FPS ranges, high-speed capabilities, and OIS/stabilization probing.
- Note on High-Speed Capture: Probe real device hardware FPS/high-speed capabilities honestly (`Recorder.getHighSpeedVideoCapabilities()` / `HighSpeedVideoSessionConfig` when supported on newer CameraX APIs, or `StreamConfigurationMap.highSpeedVideoFpsRanges` on CameraX 1.5.0); never fabricate 120/240 FPS capture from a 30 FPS stream.

### Media
- Media3 (`media3-common`, `media3-exoplayer`, `media3-effect`, `media3-transformer`, `media3-ui-compose`).
- `MediaExtractor` + `MediaMuxer` + `MediaCodec` + `AudioRecord` / `AudioTrack` for sample-accurate lossless audio extraction, waveform generation, speech DSP, and multi-track synchronization.

### Graphics & Shaders
- OpenGL ES 3.0 + GLSL shaders (`UNIFIED_CAMERA_LIVE_SHADER`, `CAMERA_GRADE_SHADER`, `HorizonLockGlEffect`, `ToneCurveLutGlEffect`, `ChromaKey` / `Restyle` / LUT shaders).
- Media3 `GlEffect` and `GlShaderProgram` (`DefaultShaderProgram`) for consistent editor preview & export parity.
- CameraX `CameraEffect` / `SurfaceProcessor` + Compose `Canvas` + `RenderEffect` for crisp live overlays.

### AI & Computer Vision
- MediaPipe Tasks Vision (Subject / Selfie Segmentation + pose/face analysis).
- ONNX Runtime Android + `android-deepfilternet` for offline ASR/noise reduction models selected explicitly by the user (strict zero-default model selector: defaults to `None` until chosen).
- Firebase AI Logic (`Firebase.ai` + App Check) for cloud AI Creative Director planning when enabled.

### Persistence & Storage
- Room (versioned schemas + non-destructive SQL migrations), Preferences `DataStore`, `WorkManager`, `MediaStore` (Scoped Storage `DCIM/KimoStudio` & `Movies/KimoStudio`), Android `Photo Picker`, `Storage Access Framework` (SAF), and `ExifInterface`.

---

# PART 3 — NAVIGATION & PRODUCT INFORMATION ARCHITECTURE

- **Compact Adaptive Destinations**:
  1. **Ideas** (`IdeasHubScreen`): Creative scripts, notes, shot prompts, swipe-down refresh, contextual long-press action bar.
  2. **Inspiration** (`TemplatesScreen`): Searchable **224+ parameterized motion templates** across 14 categories rendered with real GPU/project-aware previews.
  3. **Projects** (`ProjectsScreen`): Recent projects, folders, search, thumbnails, `.kimo.json` portable backup/import, rounded `+` FAB expandable menu (**Upload Media**, **Prompt Brief**, **Record Camera**, **Templates**).
  4. **Camera** (`CameraScreen`): iPhone-inspired capture surface with live GPU preview, zoom dial, EV control, green screen, filters, teleprompter, storyboards, and aspect-accurate review drawer.
  5. **Settings** (`SettingsScreen`): Unified dark/light/system selector, dynamic wallpaper toggle, single accent swatch strip, typography/reduced-motion accessibility, storage/cache management, and explicit AI Model selection.
- **Full-Bleed Studio Workspace (`StudioShellScreen`)**: Focused preview canvas + compact transport bar + continuous drag-resizable multi-track timeline + floating contextual drawers anchored above the bottom dock.

---

# PART 4 — 18 SEQUENTIAL IMPLEMENTATION PHASES

## PHASE 0 — FULL REPOSITORY AUDIT
Inspect AGP, Kotlin, SDK versions, Compose config, navigation, ViewModels, DI, CameraX, Media3, timeline, export, Room/DataStore, AI models, design tokens, and existing defects.  
**Deliverables:** `APP_AUDIT.md`, `CAMERA_AUDIT.md`, `EDITOR_AUDIT.md`, `UX_UI_AUDIT.md`, `RENDERING_AUDIT.md`, `FEATURE_GAP_MATRIX.md`, `IMPLEMENTATION_ROADMAP.md` *(plus unified Phase 18 validation suite)*.

## PHASE 1 — ANDROID ARCHITECTURE AND MODULAR MIGRATION
Organize clean feature/core boundaries (`core/{common,model,database,storage,media,playback,audio,asr,motion,subtitles,export,fonts,assets,rendering}`, `design/{tokens,components}`, `core/ui/icons`, `feature/camera/*`, `features/{home,projects,ideas,templates,studio,settings,thumbnail,clipstudio}`, `navigation/`) with unidirectional state flow (`ViewModel` + `StateFlow`), zero UI coupling to Room/Camera internals, and crash-safe project migrations.

## PHASE 2 — CENTRALIZED DESIGN SYSTEM (`KimoTheme`)
Unified `KimoDesign` color tokens (`background`, `surface`, `elevated`, `textPrimary`, `textSecondary`, `accent`, `success`, `warning`, `error`, track colors `trackVideo`/`trackOverlay`/`trackText`/`trackSubtitle`/`trackAudio`/`trackVoiceover`/`trackEffect`), typography scale, spacing/radius/drawer/timeline layout tokens, Dark/Light/System theme support, dynamic color toggle, and saved custom accent color via `KimoColorPicker`.

## PHASE 3 — CUSTOM JETPACK COMPOSE COMPONENT LIBRARY
Build reusable Compose Foundation & `Canvas` controls styled strictly via `KimoTheme` (no generic Material visual defaults):
- Custom buttons (`StudioPillButton`, `StudioTonalButton`, `StudioIconButton`, `StudioBorderlessButton`, segmented button groups, compact tooltips, progress indicators).
- Internally authored SVG `ImageVector` icon library (`AppIcons`, `EditorIcons`, `MediaIcons`, `AudioIcons`, `NavigationIcons`) with semantic `contentDescription` and accessibility `>= 48.dp` touch targets.
- Signature custom tactile slider (`StudioSlider`) and ruler slider (`KimoRulerSlider`, `KimoPrecisionRulerSlider`): slim curved track, zero unwanted outlines, live value readout, double-tap reset, `TextHandleMove` haptics, and **unified horizontal capsule pill thumb** across the entire app *(explicitly chosen by user request to replace vertical/detached circular thumbs consistently across Camera and Editor)*, with smooth track/thumb scale animation on tap/drag.
- Custom draggable `StudioBottomDrawer` and floating tool overlays (`StudioFloatingToolOverlay`) preserving live preview context, plus `EditsSheetHeader`, `EditsUnderlineTabRow`, `KimoProFilterStrip`, `KimoProAdjustStrip`, and universal `KimoColorPicker`.

## PHASE 4 — NAVIGATION AND HOME WORKSPACE
Adaptive compact navigation bar / navigation rail across Window Size Classes, live project cards displaying real thumbnails/aspect ratios/duration/dirty state, folder organization, rename/duplicate/delete/recover workflows, bulk media upload drawer, prompt creation drawer, and zero fake production mock items.

## PHASE 5 — CAMERAX CAMERA ENGINE
Lifecycle-aware `CameraXController` coordinating `CameraCapabilityProvider`, `CameraSessionController`, `CameraRecordingController`, `CameraSettingsRepository`, `CameraOrientationSensor`, `CameraZoomController`, `CameraFocusController`, and GL `CameraEffectProcessor`.
- Bind `Preview` + `VideoCapture` + `ImageCapture` + optional `ImageAnalysis` (`320x240`, `STRATEGY_KEEP_ONLY_LATEST`) safely according to true hardware combination support.
- Fix lifecycle & permission resume bugs: immediately re-check camera/mic permissions on `ON_RESUME`, reinitialize and rebind camera use cases without app restart, and restore persisted quality/stabilization settings cleanly.

## PHASE 6 — CAMERA CONTROLS, ORIENTATION & RECORDING
- Clean rotate-camera switch + double-tap viewfinder flip preserving compatible capture state.
- Dynamic `ZoomState`-driven zoom ratio & Big "D" logarithmic radial dial aligned to real hardware ultra-wide/wide/telephoto stops (`0.5×`, `1×`, `2×`, `3×`, `5×` — only supported stops shown; no hardcoded `12.9×` ceiling).
- Viewfinder tap focus & metering + minimal reticle + slim vertical EV gesture controller strictly clamped to real `ExposureState` min/max/step.
- Consolidated `OrientationEventListener` + shortest-arc `HorizonRollTrack` + `±45°` default / `±180°` optional Horizon Lock with inscribed zero-corner-gap zoom crop and rotation hysteresis.
- Truthful capability-filtered resolutions (`720p`, `1080p`, `2K`, `4K`, `8K` only when reported by Camera2/Encoder) & FPS (`24`, `25`, `30`, `50`, `60`, `120`, `240`) + dedicated `SLOW_MO` mode (`HighSpeedVideoSessionConfig` / `highSpeedVideoFpsRanges` when hardware-supported), unlimited multi-segment recording with thermal/storage guards, audible countdown chime, and Scoped Storage `MediaStore` save to device Gallery.

## PHASE 7 — LIVE CAMERA EFFECTS AND GREEN SCREEN
Single-pass zero-lag `UNIFIED_CAMERA_LIVE_SHADER` integrating photographic finish, active LUT/color matrix grading, and YCbCr chroma-keying + `MediaPipe` CPU/GPU-assisted subject segmentation fallback on throttled `ImageAnalysis` (`STRATEGY_KEEP_ONLY_LATEST`, immediate `ImageProxy.close()`).
- Support solid colors, images, videos, custom backdrops, blur, feathering, threshold, spill suppression, **30 live camera filters** with slide-up tinted preview cards, before/after compare, and live Openers with tap-to-edit bottom drawer (`CameraOpenerEditDrawer`).

## PHASE 8 — TELEPROMPTER AND RECORDING REVIEW
Movable & resizable Compose `TeleprompterOverlay` above all camera overlays (`zIndex`) with font size, scroll speed, active-line highlight, pause/resume, countdown, width, line spacing, opacity slider, script persistence, and recording-sync auto-start/pause.
- Dynamic-aspect recording review drawer (`ReviewDrawer`) displaying real source video dimensions, duration, trim/play/pause, retake, delete, and direct add-to-project without forcing 4:3 onto 9:16 portrait clips.

## PHASE 9 — ROOM, DATASTORE AND MEDIA MANAGEMENT
Versioned Room database (`MIGRATION_1_2` .. `MIGRATION_6_7` without destructive wipe) storing projects, folders, named save-state checkpoints, tracks, clips, effects, keyframes, captions, text/doodles, assets, links, cutouts, restyle specs, and export configs.
- `SettingsRepository` (`DataStore`) persisting theme, camera preferences, default resolution/FPS, teleprompter settings, **continuous timeline height fraction (`timelineHeightFraction`)**, haptics, reduced motion, cache limits, and strict zero-default AI model choices.
- `MediaStore` + Photo Picker + SAF custom backup/export + URI permission persistence + missing-media relink audit (`auditMediaIntegrity`) + crash draft recovery.

## PHASE 10 — MEDIA3 PLAYBACK AND EDITOR PREVIEW
Dual-engine `StudioCompositionFactory` + Media3 `ExoPlayer` / `AudioProcessor` graph driving frame-accurate seeking, aspect ratio fit/fill, audio/video sync, proxy/thumbnail caching, embedded clip speed & pitch, multi-track auxiliary audio/voiceover players with auto-ducking, and coordinate-aligned `StudioInteractiveCanvas` overlays (1-finger drag + 2-finger pinch-scale & twist-rotation unkeyed from selection resets, snap guides, Reels safe-zone guide overlay, Cover Studio safe-zone preview).

## PHASE 11 — MULTITRACK TIMELINE
Custom Canvas + Compose `StudioTimelineSection`:
- Vertically and horizontally centered fixed white playhead (`0.0s` anchored dead-center; filmstrip glides during playback; bidirectional drag scrub + magnetic clip-edge snap playhead bar; 2-finger pinch zoom).
- Top-to-bottom overlay hierarchy (`OVERLAY`, `TEXT`, `SUBTITLE`, `EFFECT`, `VIDEO`, `AUDIO`, `VOICEOVER`), embedded video bottom waveforms, beat-marker sync dots, checkerboard cutout previews, doodle miniature strokes, and contextual tool strip anchored cleanly *above* the filmstrip.
- **Single Horizontal Timeline Drag Handle**: Eliminate separate up/down preview-collapse chevron buttons; provide one dedicated horizontal drag handle between transport strip and timeline (`Drag up to expand`, `Drag down to collapse`, persisted to `DataStore`), preserving scroll position, playhead position, and live preview responsiveness.
- Visible inline `+` Quick-Add control at track end opening the 4-tile Media Start Hub, plus Split, Trim, Slip Source Window, Mirror H/V, Move Across Tracks, Duplicate, Delete, Ripple Edit, Undo/Redo, and Interactive Bezier Keyframe Editor (`Position`, `Scale`, `Rotation`, `Opacity`, `Volume`, `Speed`, `RGB`, `Color Curves`).

## PHASE 12 — CONTEXTUAL INSPECTORS, CAPTIONS, AUDIO & DOODLES
Contextual inspectors dynamically ordered per selected track type:
- **Video**: Transform, Cutouts (Subject / Chroma Green / Blue / Dark Key + Backdrop), Restyle (8 presets), Slip, Mirror, Speed, Opacity, Color Grading (32 filters, exposure/contrast/saturation/warmth/grain/vignette, Fritsch-Carlson spline `KimoToneCurveEditor` LUT, Apply All), Filters, Stabilization, Motion, Keyframes.
- **Image / Sticker / Asset**: Position, Size, Crop, Rotation, Border, Corner Roundness, Shadow, Blur, Ken Burns/Animation, Shape Masks, Duration.
- **Text & Cover Studio**: Live canvas placement, 200+ fonts, weight/size/tracking/line-height, universal `KimoColorPicker`, highlight/active-word color, pill/gradient/glow/outline/shadow, 2.5D/kinetic motion, keyframes, and `Cover` filmstrip scrubber (`9:16` / `4:5` grid safe check).
- **Captions**: **28+ stylized templates** (`All`, `Viral`, `Minimal`, `Neon`, `Editorial`, `Graphic`), word-level timestamps, `WORD_BOUNCE`/`TYPEWRITER`/`SCALE_SNAP` animations, active-word highlighting, offline ASR & offline translation model support, and burned-in MP4 export parity.
- **Doodles**: Direct canvas finger drawing (5 brushes, 9 built-in stroke animations, 8 quick stamps with Replay) rendered as editable timeline clips with export burn-in parity.
- **Audio & Extract Audio**: Sample-accurate `MediaExtractor` + `MediaMuxer` audio separation onto an independent `AUDIO` track preserving timestamps, interactive volume/fade keyframes, pitch/speed, `SpeechNoiseCleanDsp` (wind/hum/hiss, de-reverb, EQ, loudness normalize, 0%–200% boost), DeepFilterNet neural clean option, countdown Voiceover recorder with auto-ducking, Beat Detection + `Split Beat`, and Search Timeline (`Links`, clips, captions, notes).

## PHASE 13 — MOTION GRAPHICS AND EFFECT REGISTRY
Native Kotlin + OpenGL ES/GLSL `MotionCurveEvaluator`, `MotionPresetEngine`, `MotionTemplateCatalog`, and `RestylePresetCatalog` (zero web frameworks):
- Full easing math (Linear, Ease In/Out/InOut, Cubic Bezier, Spring, Damped Spring, Bounce, Elastic, Back, Overshoot, Anticipation, Stagger, Follow-Through) + 17 camera movement types + 27 transition families + 18 typography animation engines + **all 60 named motion recipes** + **224+ parameterized, previewable & export-executable motion templates** with non-stubbed schema parameters.

## PHASE 14 — AI CREATIVE DIRECTOR
Native offline/cloud AI planning & analysis pipeline (`AiDirectorOrchestrator`):
- Scene detection, face/object/pose tracking (MediaPipe), audio beat analysis (`AudioExtractionManager`), speech word timestamps (`AudioPcmExtractor`), filler-word detection & non-destructive cut removal, B-roll matching, and natural-language AI Creative Director generating reversible Kotlin `EditorProject` patches + keyframes + structured motion configurations.

## PHASE 15 — GPU RENDERING AND EXPORT
Five compatible native rendering stages sharing parameter schemas: Camera preview, Live Camera GL shader pipeline, Editor Canvas/ExoPlayer preview, Multi-track Timeline Composition, and Media3 `Transformer` + custom `GlEffect`/`GlShaderProgram` (`ToneCurveLutGlEffect`, `CutoutGlEffect`, `HorizonLockGlEffect`, `ColorGradeGlEffect`, `RestyleGlEffect`) export.
- Capability probing via `DeviceCodecProber` (`720p`–`8K`, `24`–`120fps`, `H.264`/`HEVC`/`HDR10`) with honest fallback ladder, custom bitrate up to `80 Mbps`, aspect override, missing-media pre-flight warning, progress tracking, cancellation, background `WorkManager` resilience, and thermal/memory-safe resource cleanup.

## PHASE 16 — MUSIC, FONT AND ASSET LIBRARY
- **Fonts**: Searchable **200+ font family catalogue** (`FontCatalogRepository`) categorized with weights, widths, italics, variable axes, favorites, on-demand downloadable font caching, and custom font import (not bundled synchronously into APK).
- **Music & SFX**: Contextual `StudioSoundLibraryDrawer` showing artwork, duration, BPM, source/license, live preview play, add-to-timeline, audio import, waveforms, fades, and beat sync.
- **Assets & Stickers**: Categorized `StudioAssetPickerDrawer` with built-in vector/sticker packs, SVG graphics, licensing metadata, and on-demand open asset discovery.

## PHASE 17 — PROJECT RECOVERY AND FULL QA
Verify full recording-to-export and editor-to-reimport workflows via unit, engine, and Robolectric Compose UI tests (`Phase17FullWorkflowVerificationTest`, `CameraStudioVerificationTest`, `Phase14TimelineCoverDoodleAndMixerTest`, `Phase15EditsGpuTemplatesAndTimelineTest`, `Phase16ProjectManagementAndExportTest`, etc.):
- Camera permissions resume, lifecycle, lens switch, zoom bounds, focus/EV, orientation/horizon lock, slow motion, green screen, teleprompter, review drawer.
- Editor import, split, trim, slip, mirror, inline media, extract audio, text/doodles/captions on canvas & export, cutouts, restyle, beat split, search, Bezier curves, timeline drag resizing, autosave/recovery, export & re-import.

## PHASE 18 — FINAL PRODUCT POLISH AND RELEASE READINESS
Audit every screen and module; eliminate dead controls, duplicate chevrons, placeholder previews, unused dependencies/assets, sub-`48.dp` touch targets, and hardcoded theme literals.
Produce the full Android validation suite:
- `ANDROID_IMPLEMENTATION_REPORT.md`
- `CAMERA_VALIDATION.md`
- `EDITOR_VALIDATION.md`
- `GPU_BENCHMARKS.md`
- `EFFECT_CATALOG_STATUS.md`
- `UI_COMPONENT_STATUS.md`
- `RELEASE_READINESS.md`
*(alongside `TECHNICAL_ARCHITECTURE.md` and `FINAL_FEATURE_MATRIX.md`)*.

---

# PART 5 — DEFINITION OF DONE (25 VERIFICATION GATES)

1. Fully native Android application (Kotlin, Jetpack Compose, CameraX, Media3, OpenGL ES).
2. Consistent Jetpack Compose design system (`KimoTheme` Dark/Light/System + dynamic + custom accents).
3. Original in-house SVG/vector icon library (`com.kimo.core.ui.icons`).
4. Custom buttons, drawers, color pickers, and unified tactile sliders.
5. Functional camera capture saving cleanly to `MediaStore` DCIM/Movies Gallery.
6. Dynamic camera zoom strictly clamped to hardware `ZoomState` & optical lens stops.
7. Working tap-to-focus, AE/AF lock, and hardware-clamped `ExposureState` EV adjustment.
8. Accurate hardware-probed resolution & FPS capability selection (720p–8K, 24–240fps where supported).
9. Dedicated slow-motion mode grounded in actual device high-speed hardware capabilities.
10. Functional single-pass GPU Green Screen (Chroma Key + MediaPipe cutout + spill suppression + custom backdrops).
11. Functional draggable/resizable Teleprompter synced with recording state.
12. Dynamic-aspect-ratio recording review drawer respecting source metadata.
13. Multitrack editing with vertically & horizontally centered playhead and z-hierarchy.
14. Functional inline media insertion (`+` control + 4-tile Media Start Hub).
15. Continuous horizontal drag-handle timeline resizing persisted to `DataStore` (chevron-free).
16. Working lossless `MediaExtractor` + `MediaMuxer` Extract Audio onto independent tracks.
17. Text, animated Doodles, and 28+ Captions visibly rendered on canvas and burned into MP4 export.
18. Fully editable contextual inspectors (Transform, Color Curves, Restyle, Cutouts, Slip, Mirror, Keyframes).
19. At least 200+ functioning parameterized effect & motion templates (224 motion templates + 32 editor filters + 30 camera filters + 60 recipes).
20. 200+ searchable font families loaded on demand with favorites & custom import.
21. AI-generated editable non-destructive effect plans & smart filler/speech workflows.
22. GPU-accelerated OpenGL ES / Media3 `GlEffect` shaders with measured fallback paths.
23. Consistent preview-to-export Media3 `Transformer` parity.
24. Non-destructive Room + atomic save-state checkpoint + `.kimo.json` backup/recovery.
25. Full device capability, regression, and performance validation reporting (`ANDROID_IMPLEMENTATION_REPORT.md` .. `RELEASE_READINESS.md`).

---

# PART 6 — VERIFIED NATIVE ANDROID IMPLEMENTATION CHECKPOINTS

- **Design System & Controls (Phases 2–3)**: Unified `KimoTheme`, `com.kimo.core.ui.icons` custom SVG `ImageVector` icon library, `StudioSlider` & `KimoPrecisionRulerSlider` unified on the horizontal capsule pill thumb, dynamic theme-adaptive `FloatingGlassBottomNavBar`, unified Edits-style `KimoEditsColorPanel` (`"My colors"` persistent store + 5-column `"Suggested"` rounded-square grid + HSV/Hex sheet) across Editor Text/Subtitles/Doodles/BrandKit & Settings, `StudioBottomDrawer`, `EditsSheetHeader`, and `>= 48.dp` accessible touch targets.
- **Adaptive App Shell & Libraries (Phases 4, 16)**: 5-tab Dynamic Theme Glass Bar / Navigation Rail (`Ideas`, `Inspiration`, `Projects`, `Camera`, `Settings`), expandable `+` FAB, folder filtering, `.kimo.json` portable backup/import, **226+ searchable categorized Google Fonts** (`FontCatalogRepository` with 24 bundled offline `.ttf`s, on-demand OkHttp caching, favorites, Filter menu, 2-column vertical live grid, and `.ttf`/`.otf` import), sound & asset pickers, and explicit zero-default AI model selection.
- **CameraX Pro Engine (Phases 5–8)**: Hardware-probed `ZoomState` & Big "D" dial (`0.5×`–`5×`), `ExposureState` EV slider, consolidated `HorizonRollTrack` + `HorizonLockGlEffect`, dedicated **Action** movie mode (locked high-stabilization + H-Lock + 60fps/2K snapshot restore), dedicated **Studio** portrait mode with draggable curved arc dial (`Natural`, `Studio`, `Contour`, `Stage Mono`, `High-Key`, `Darkroom` + depth blur), mode-isolated **Slow-Mo** FPS-only capture (`60`/`120`/`240 FPS` without mutating Video mode speed), `UNIFIED_CAMERA_LIVE_SHADER` + throttled `ImageAnalysis` MediaPipe cutout, 30 GPU camera filters with slide-up preview cards, `CameraOpenerEditDrawer`, smooth 1:1 top-handle draggable `TeleprompterOverlay`, audible `CameraSoundEngine` countdown chime, Scoped Storage `MediaStore` Gallery save, and dynamic-aspect `ReviewDrawer`.
- **Studio Editor, Timeline & Effects (Phases 9–15)**: Centered horizontal & vertical scrolling timeline with single horizontal drag handle persisting height to `DataStore`, above-strip floating bar, Cover Studio (`9:16`/`4:5` grid), Edits-style 4-tab animated Doodles (`Brushes`, `Settings`, `Color`, `Motion` with 7 brushes, 9 draw animations, 8 stamps, 2-col vertical grids + Filter menus), multi-touch unkeyed drag/pinch/rotate canvas gestures, Meta Edits Links/Cutouts/Restyle/Slip/Mirror/Beat Split/Search, lossless `MediaExtractor`+`MediaMuxer` Extract Audio, `SpeechNoiseCleanDsp` + Voiceover ducking, Fritsch-Carlson spline Tone Curves + interactive Bezier Keyframes, 28+ Captions, **all 60 standalone named Motion Recipes** (`MotionRecipeCatalog` + `MotionRecipeEngine` live canvas & MP4 burn-in parity) in categorized 2-column vertical live grids with onboarding photo fallbacks and Filter menus, **224+ parameterized Motion Templates**, and Media3 `Transformer` + custom `GlEffect` export ladder (`720p`–`8K`, `24`–`120fps`, `H.264`/`HEVC`/`HDR10`).
- **Verification & Validation (Phases 17–18)**: Full Robolectric + Compose UI + unit regression suite passing (`compile_applet` + `gradle :app:testDebugUnitTest`, including `Phase18CreatorStudioUpgradeTest`), plus complete Phase 18 Android validation reports (`ANDROID_IMPLEMENTATION_REPORT.md`, `CAMERA_VALIDATION.md`, `EDITOR_VALIDATION.md`, `GPU_BENCHMARKS.md`, `EFFECT_CATALOG_STATUS.md`, `UI_COMPONENT_STATUS.md`, `RELEASE_READINESS.md`, `TECHNICAL_ARCHITECTURE.md`, `FINAL_FEATURE_MATRIX.md`).
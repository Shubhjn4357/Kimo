# Kimo Studio — Application & Repository Audit (`APP_AUDIT.md`)

**Audit Phase:** Phase 1 — Full Repository and Product Audit  
**Source of Truth:** `/plan.md`  
**Platform / Runtime:** Native Android (Kotlin, Jetpack Compose, Material 3, CameraX 1.5, Media3 ExoPlayer/Transformer, Room + KSP, DataStore, Firebase AI Logic)  
**App Identity:** `Kimo Editor` (`com.kimo`)

---

## 1. Executive Architecture Summary

The codebase is a substantial native Android video creation studio (`app/src/main/java/com/kimo/`) combining a CameraX capture studio (`feature/camera`), a multi-track timeline editor (`features/studio`), a local Room/DataStore persistence layer (`core/database`, `core/storage`), an ExoPlayer/Media3 rendering & export pipeline (`core/rendering`, `core/export`, `core/playback`), a motion/transition engine (`core/motion`), and Firebase AI Logic integration (`core/ai`).

While core capture, local persistence, and basic timeline playback compile and pass existing JVM tests, the application suffers from **architectural bloat (3,600+ line UI files)**, **inconsistent design tokens and default Material 3 components**, **incomplete parity between live preview and exported video**, and **product-flow misalignment** compared to the target Instagram Edits × iPhone Camera creator studio specification in `/plan.md` and `/public/assets/aistudio/image_8da8341f.png`.

> **Platform Mapping Note:** `/plan.md` references TypeScript/React module examples (`src/hooks/`, `src/workers/`, `Full TypeScript`). Because this repository is a native Android Jetpack Compose application, every phase in the rebuild maps directly to idiomatic Kotlin, Compose state holders, `ViewModel` + `StateFlow`, `CoroutineScope` / `WorkManager`, and Media3/CameraX/OpenGL ES primitives—preserving existing working Android infrastructure without rewriting the platform.

---

## 2. Subsystem Inventory

| Area | Primary Location(s) | Current State | Key Risks / Notes |
| --- | --- | --- | --- |
| **App Entry & Navigation** | `navigation/KimoApp.kt` (915 lines) | 4-tab `FloatingGlassBottomNavBar` (`Camera`, `Projects`, `Effects`, `Settings`) + `NavigationRail` on `>= 600.dp`. Secondary routes (`HomeRoute`, `ProjectsRoute`, `ClipStudioRoute`, `ModelsRoute`, `StudioRoute`). | Does not align with target 5-tab creator hub (`Ideas`, `Inspiration`, `Projects`, `Camera`, `Settings` or Edits-style clean navigation); mixes modal onboarding and legacy routes. |
| **Authentication** | None active for projects; `FirebaseAppCheck` + `Firebase.ai` for Gemini. | Fully local-first Room + DataStore persistence; no login gate. | Matches offline-first creator studio requirement; no auth defects, though cloud sync is absent. |
| **Project Creation & Persistence** | `core/database/KimoDatabase.kt`, `EntitiesAndDaos.kt`, `CameraStudioEntitiesAndDaos.kt`, `core/storage/ProjectRepository.kt`, `ProjectRecoveryManager.kt` | Room database with project JSON serialization, camera takes/sessions, clip sessions, analysis persistence, recovery snapshots, and DataStore settings (`SettingsDataStore.kt`, `CameraPreferencesDataStore.kt`). | Camera teleprompter persistence omits `horizontalOffsetFraction` and `heightDp`; autosave/recovery UI surfacing is minimal. |
| **Media Import** | `StudioShellScreen.kt` (Photo Picker / SAF launchers), `core/media/`, `core/filesystem/` | Uses Android Photo Picker (`PickVisualMedia`) and SAF (`OpenDocument`) for video/image/audio; enforces media-required guard before entering empty editor (`StudioShellScreen.kt:472`). | Relink banner works, but missing-asset batch relink and inline media insertion UX are buried/inconsistent. |
| **Camera Lifecycle** | `feature/camera/` (`CameraScreen.kt`, `CameraViewModel.kt`, `CameraXController.kt`, `CameraPreview.kt`, `CameraRecordingProcessor.kt`) | CameraX lifecycle-bound preview/video/image capture with permission rebind identity fix (`System.identityHashCode(previewView)`). | Monolithic `CameraViewModel.kt` (1,304 lines) & `CameraPreview.kt` (1,165 lines); preview/recording parity gaps for Horizon Lock, Green Screen video backdrops, and Opener cards. |
| **Editor State** | `MainViewModel.kt`, `core/timeline/TimelineEngine.kt`, `features/studio/StudioShellScreen.kt` (3,678 lines) | Multi-track timeline model (`VIDEO`, `IMAGE`, `AUDIO`, `TEXT`, `SUBTITLE`, `EFFECT`), undo/redo stack, playhead scrubbing, clip split/trim. | Severe god-composable (`StudioShellScreen.kt` = 3,678 lines); tightly coupled UI state, drawers, player sync, and gesture handlers. |
| **Export Pipeline** | `core/export/BasicMediaExporter.kt` (618 lines), `core/rendering/StudioEffectBuilder.kt` (258 lines) | Media3 Transformer multi-attempt export with audio mixing and bitmap subtitle/text burn-in. | Attempt 3 silently strips all video effects & overlays; `TimelineTransitionLibrary` transitions are never exported. |
| **Shared Component Library** | `design/components/` (`ProColorAndFilterComponents.kt` = 1,089 lines, etc.), `core/ui/icons/AppIcons.kt` | Heavy reliance on default Material 3 `Slider` (54), `ModalBottomSheet` (21), `Switch` (14), `FilterChip`, and `PhosphorIcons` (219 refs). | Fails Phase 3 mandate for custom component system and internal SVG icon library. |
| **Theme Provider** | `design/tokens/KimoTokens.kt` (105 lines), `KimoTheme.kt` (313 lines) | Supports Dark/Light/System, Dynamic Color, 3 fixed `AccentPalette` presets (`ICE_MINT`, `LAVENDER_SKY`, `PRO_AMBER`). | 221 hardcoded `Color(0x...)` literals bypass tokens; no custom user accent color picker or saved theme presets. |
| **Settings** | `features/settings/SettingsScreen.kt` (413 lines) | Collapsible sections for Appearance, Editing Defaults, Camera Sounds, Audio, Privacy/Cache. | Missing custom accent color controls, reduced-motion coverage across all custom canvases, and camera/export capability diagnostics. |
| **Localization** | `app/src/main/res/values/strings.xml` (170 lines) | English `values/strings.xml` only; no alternate `values-xx` locale directories. | Extensive hardcoded English strings inline across Camera, Editor, Saved, Templates, and Settings composables (e.g., `SettingsScreen.kt:171–176`, `StudioShellScreen.kt:1598`, `StudioWorkspaceComponents.kt:520–544`). |

---

## 3. Application-Level Defects

### APP-01 — Severe Monolithic UI Files Blocking Maintainability & Recomposition Performance
- **Severity:** High
- **Affected Module:** `features/studio/StudioShellScreen.kt` (3,678 lines), `features/studio/StudioTimelineSection.kt` (1,623 lines), `feature/camera/presentation/CameraViewModel.kt` (1,304 lines), `feature/camera/presentation/CameraPreview.kt` (1,165 lines), `design/components/ProColorAndFilterComponents.kt` (1,089 lines), `features/studio/StudioMotionPanel.kt` (1,019 lines), `feature/camera/presentation/TeleprompterOverlay.kt` (1,004 lines)
- **Reproduction Steps:**
  1. Open `StudioShellScreen.kt` and inspect state declarations, player binding, gesture handlers, floating tool overlays, drawers, and dialogs.
  2. Trigger playhead scrubbing or text styling changes inside the studio editor and observe broad composable scope invalidation.
- **Root Cause:** Features were appended directly into single top-level files without splitting state holders, inspector panels, timeline track renderers, and camera sub-features into dedicated modules.
- **Proposed Fix:** Decompose `StudioShellScreen.kt` into focused modules (`StudioTopBar`, `StudioCanvasHost`, `StudioTimelineWorkspace`, `StudioInspectorHost`, `StudioExportCoordinator`) and split `CameraPreview.kt`, `CameraViewModel.kt`, and `ProColorAndFilterComponents.kt` into feature-oriented submodules during Phases 5–10.

### APP-02 — Main Navigation & Ideas/Projects IA Does Not Match Creator Studio Architecture
- **Severity:** High
- **Affected Module:** `navigation/KimoApp.kt` (lines 1–915), `features/studio/SavedStudioScreen.kt` (lines 1–250), `features/studio/TemplatesScreen.kt` (lines 1–250)
- **Reproduction Steps:**
  1. Launch the app and inspect the bottom navigation bar (`FloatingGlassBottomNavBar`).
  2. Navigate to the `Projects` (`SavedStudioScreen`) tab and switch to the `Ideas` sub-tab.
  3. Compare against `/plan.md` Phase 4 and reference `/public/assets/aistudio/image_8da8341f.png`.
- **Root Cause:** `KimoApp.kt` exposes only 4 tabs (`Camera`, `Projects`, `Effects`, `Settings`), burying Ideas/Stickies inside a plain vertical `LazyColumn` sub-tab inside `SavedStudioScreen` rather than providing a first-class Ideas masonry board (`Stickies`, `Saved`, `Collections`) and streamlined bottom navigation.
- **Proposed Fix:** Redesign the primary shell navigation in Phase 4 to match the compact creator studio layout: first-class Ideas & Stickies masonry workspace, clean Projects hub, Inspiration/Templates hub, instant Camera capture entry, and unified Settings, with full keyboard/safe-area/adaptive rail support.

### APP-03 — Extensive Inline Hardcoded English Strings Breaking Localization
- **Severity:** Medium
- **Affected Module:** `app/src/main/res/values/strings.xml`, `features/settings/SettingsScreen.kt` (lines 171–176), `features/studio/StudioShellScreen.kt` (line 1598), `features/studio/StudioWorkspaceComponents.kt` (lines 490, 499, 520–544), `feature/camera/presentation/*.kt`
- **Reproduction Steps:**
  1. Search for literal UI strings in `SettingsScreen.kt`, `StudioWorkspaceComponents.kt`, and `CameraScreen.kt`.
  2. Inspect `app/src/main/res/` for locale resource folders (`values-*`).
- **Root Cause:** New UI panels and camera/editor menus were written with inline Kotlin string literals instead of `stringResource(R.string.*)` entries, and no non-default locale catalogs exist.
- **Proposed Fix:** Extract all user-facing copy into `res/values/strings.xml` using semantic keys as each subsystem is rebuilt (Phases 3–18), and verify zero raw user-facing string literals in final polish (Phase 18).

### APP-04 — Incomplete Persistence of Camera Teleprompter Layout State
- **Severity:** Medium
- **Affected Module:** `feature/camera/presentation/CameraViewModel.kt` (lines 132–147), `core/database/CameraPreferencesDataStore.kt`
- **Reproduction Steps:**
  1. Open Camera → enable Teleprompter.
  2. Drag the teleprompter horizontally (`horizontalOffsetFraction`) and resize its height (`heightDp`).
  3. Close and relaunch the app.
  4. Observe that horizontal offset and height revert to defaults.
- **Root Cause:** `CameraViewModel` restores script, font size, scroll speed, opacity, and vertical offset from `CameraPreferencesDataStore`, but omits persisting and restoring `horizontalOffsetFraction` and `heightDp`.
- **Proposed Fix:** Add `teleprompterHorizontalOffset` and `teleprompterHeightDp` keys to `CameraPreferencesDataStore` and wire them into `CameraViewModel` save/restore flows in Phase 6.

### APP-05 — Invalid Gemini Model ID in AI Media Analyzer Breaks Cloud AI Requests
- **Severity:** Critical
- **Affected Module:** `core/ai/FirebaseGeminiMediaAnalyzer.kt` (line 31)
- **Reproduction Steps:**
  1. Trigger AI media analysis / smart cuts on a clip while online.
  2. Inspect the model identifier passed to `Firebase.ai.generativeModel(...)`.
- **Root Cause:** Line 31 hardcodes `GEMINI_MODEL_NAME = "gemini-3.8-flash"`, which is a non-existent Gemini model ID; every cloud request fails and silently falls back to local heuristic stubs.
- **Proposed Fix:** Update to a valid supported Firebase AI Logic Gemini model (e.g., `gemini-2.5-flash`) with structured JSON response schema validation and graceful error reporting as part of Phase 13 (AI Creative Director).

### APP-06 — Legacy Documentation Sprawl in `/docs` Diverges From Current Source of Truth
- **Severity:** Low
- **Affected Module:** `/docs/` (26 historical audit/plan documents)
- **Reproduction Steps:**
  1. List `/docs/` and compare older milestone plans (`MASTER_PLAN.md`, `editor-audit.md`, `camera-audit.md`) against `/plan.md`.
- **Root Cause:** Prior iterative milestones accumulated 26 markdown documents reflecting earlier architectures (e.g., M1–M3 offline-only shell).
- **Proposed Fix:** Treat root `/plan.md` and the Phase 1 root reports (`APP_AUDIT.md`, `UX_UI_AUDIT.md`, `CAMERA_AUDIT.md`, `EDITOR_AUDIT.md`, `RENDERING_AUDIT.md`, `FEATURE_GAP_MATRIX.md`, `IMPLEMENTATION_ROADMAP.md`) as the canonical source of truth and prune/archive obsolete `/docs/` files during Phase 18 cleanup.

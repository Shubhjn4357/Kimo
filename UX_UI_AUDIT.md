# Kimo Studio — UX, UI & Design System Audit (`UX_UI_AUDIT.md`)

**Audit Phase:** Phase 1 — Full Repository and Product Audit  
**Reference Benchmarks:** `/plan.md` (Phases 2–4, 9) & `/public/assets/aistudio/image_8da8341f.png` (Instagram Edits-inspired creator UI)

---

## 1. Quantitative Baseline Metrics

Measured directly across `app/src/main/java/com/kimo/` and `app/src/main/res/`:

| Metric | Current Count | Target State (`/plan.md`) | Status |
| --- | --- | --- | --- |
| Hardcoded `Color(0x...)` literals in Kotlin UI | **221** | **0** (all derived from `KimoTheme`/`KimoTokens`) | Critical Gap |
| Material 3 `Slider(` instances | **54** | **0** (custom slim rounded track + expanding 2×4 pill thumb) | Critical Gap |
| Material 3 `ModalBottomSheet` instances | **21** | **0** (unified custom `KimoBottomDrawer` system) | High Gap |
| Material 3 `Switch(` instances | **14** | **0** (custom tactile `KimoToggle`) | High Gap |
| Third-party `PhosphorIcons` references | **219** | **0** (100% internally authored custom SVG `ImageVector` set) | Critical Gap |
| Bundled font files (`res/font/`) | **4** | **200+** searchable on-demand font catalog + bundled core families | Critical Gap |

---

## 2. Visual Benchmark Gap vs. Reference Layout (`image_8da8341f.png`)

Inspecting the supplied 3-screen reference (`/public/assets/aistudio/image_8da8341f.png`):

1. **Ideas Screen (Left Panel of Reference):**
   - *Reference:* Clean dark `#0B0B0D` canvas, bold `Ideas` header, 3 minimal rounded icon-tile cards (`Stickies`, `Saved`, `Collections`), 2-column masonry grid mixing media cover cards and pastel sticky note cards, compact 5-icon bottom bar.
   - *Current App:* `SavedStudioScreen.kt` wraps Ideas inside a segmented sub-tab (`SavedHubTab.IDEAS`) rendered as a single-column `LazyColumn` beneath a generic Projects header; bottom bar has 4 glass pills (`Camera`, `Projects`, `Effects`, `Settings`).
2. **Editor — Selected Clip Mode (Center Panel of Reference):**
   - *Reference:* Ultra-compact top bar (`X`, `Project Title v`, `4K` badge, `Export` CTA), large clean rounded 9:16 video preview with zero floating clutter over the frame, single tight transport row (`Play` left, `00:00 / 00:53` + playhead indicator center, `Undo`/`Redo` right), color-coded audio pill track above yellow-outlined selected video clip strip with crisp trim handles, and a clean bottom contextual action dock (`<`, `Split`, `Animate`, `Adjust`, `Duplicate`, `Replace`, `Delete`).
   - *Current App:* `StudioShellScreen.kt` + `StudioTimelineSection.kt` + `StudioContextualDock.kt` stacks multiple competing chrome bars: top bar + preview + transport bar with collapse chevron/fullscreen/overflow + floating selection pill bar inside timeline (`StudioTimelineSection.kt:323`) + floating rounded tool card overlay (`StudioFloatingToolOverlay`, `heightIn(max = 265.dp)`) + rounded bottom dock.
3. **Editor — Multi-Track Unselected Mode (Right Panel of Reference):**
   - *Reference:* Stacked semantic tracks: blue text pill (`Dance break`), magenta audio waveform bars (`Voiceover`, `Flux Vox Maxwell`), video thumbnail strip with a prominent high-contrast white rounded-square inline `+` button on the right edge, and global bottom dock (`Audio`, `Text`, `Voice`, `Captions`, `Overlay`, `Sticker`, `Sound`).
   - *Current App:* Inline `+` button is rendered at `laneAccent.copy(alpha = 0.16f)` at the far right of the scrolling timeline (`StudioTimelineSection.kt:1145–1169`), disappearing off-screen for clips >6s; global dock lacks direct `Overlay`, `Sticker`, and `Sound` top-level items matching the reference.

---

## 3. UX / UI & Design System Defects

### UX-01 — 221 Hardcoded Color Literals Violate Centralized Token Architecture
- **Severity:** Critical
- **Affected Module:** `CameraScreen.kt`, `CameraPreview.kt`, `CameraZoomSelector.kt`, `TeleprompterOverlay.kt`, `ProColorAndFilterComponents.kt` (lines 480–780), `navigation/KimoApp.kt` (line 232), `StudioTimelineSection.kt`
- **Reproduction Steps:**
  1. Switch the app theme to Light Mode in `SettingsScreen`.
  2. Open Color Grading (`KimoToneCurveEditor` / `KimoDaVinciColorWheel`), Camera overlays, and Timeline tracks.
  3. Observe dark hardcoded backgrounds (`Color(0xFF101319)`, `Color(0xFF0A0C10)`) and mismatched text/accent contrast.
- **Root Cause:** Components hardcode `Color(0x...)` directly instead of consuming semantic `KimoDesign.colors` tokens, and `KimoTokens.kt` (105 lines) is missing semantic tokens for `elevatedBackground`, `secondarySurface`, `disabledText`, `border`, `divider`, `active`, `selected`, `recording`, `playback`, `audioWaveform`, `videoWaveform`, `selectionHandles`, elevation, blur, and border widths.
- **Proposed Fix:** Build the complete Phase 2 `KimoTokens` + `KimoTheme` token system (colors, typography, spacing, control heights, touch targets, icon sizes, panel sizes, radii, borders, elevation, blur) with Dark, Light, System, User-Selected Accent Color, and Saved Theme Presets, and eliminate all 221 raw `Color(0x...)` usages.

### UX-02 — Default Material 3 Controls (`Slider`, `ModalBottomSheet`, `Switch`, `FilterChip`) Used Everywhere
- **Severity:** Critical
- **Affected Module:** 54 `Slider(` calls, 21 `ModalBottomSheet` calls, 14 `Switch(` calls across `design/components/`, `features/studio/`, `feature/camera/`, and `features/settings/`
- **Reproduction Steps:**
  1. Open Color Grading, Motion Panel, Teleprompter settings, Camera Speed/Timer sheets, and Settings.
  2. Observe standard stock Material 3 sliders with circular thumbs, standard M3 switches, and inconsistent `ModalBottomSheet` shapes/scrims.
- **Root Cause:** Shared UI wrappers either invoke Material 3 components directly or wrap them lightly without custom drawing/interaction physics.
- **Proposed Fix:** Implement the Phase 3 custom component library:
  - `KimoSlider`: custom Canvas/gesture slider with slim rounded track and vertical curved `2×4` pill thumb that smoothly expands on press/drag with haptic snap ticks and double-tap reset.
  - `KimoButton` (primary, secondary, ghost, icon, pill, destructive), `KimoToggle`, `KimoSegmentedControl`, `KimoBottomDrawer`, `KimoFloatingActionBar`, `KimoTooltip`, and `KimoCard` powered by the shared motion system.

### UX-03 — Reliance on Third-Party `PhosphorIcons` Package Instead of Internal SVG Icon System
- **Severity:** High
- **Affected Module:** `core/ui/icons/AppIcons.kt` (179 lines; 219 `com.adamglin.PhosphorIcons` references), `app/build.gradle.kts` (`libs.phosphor.icon`)
- **Reproduction Steps:**
  1. Inspect `core/ui/icons/AppIcons.kt` and `app/build.gradle.kts`.
  2. Observe all navigation, camera, media, and editor icons delegate to external `PhosphorIcons`.
- **Root Cause:** External icon pack was imported as a shortcut rather than authoring a unified custom vector library matching the studio stroke weight and corner geometry.
- **Proposed Fix:** Author an internal custom `ImageVector` icon library (`KimoIcons` covering navigation, camera, editor, timeline, audio, typography, effects, color, AI, export) with uniform 1.75dp stroke/24dp grid, active/inactive variants, and remove `libs.phosphor.icon` from `build.gradle.kts` in Phase 3.

### UX-04 — Theme System Lacks User Custom Accent Picker & Saved Theme Presets
- **Severity:** Medium
- **Affected Module:** `design/tokens/KimoTheme.kt` (lines 1–313), `core/database/SettingsDataStore.kt`, `features/settings/SettingsScreen.kt` (lines 153–180)
- **Reproduction Steps:**
  1. Open Settings → Appearance & Colors.
  2. Attempt to choose a custom accent hue or save/switch named theme presets.
- **Root Cause:** `AccentPalette` is a closed 3-item enum (`ICE_MINT`, `LAVENDER_SKY`, `PRO_AMBER`); no custom ARGB accent token generator or preset storage exists.
- **Proposed Fix:** Add dynamic accessible accent-palette derivation from any user-selected color (with WCAG AA contrast validation for `onPrimary`/`onSurface`) plus saved custom theme presets persisted in `SettingsDataStore` in Phase 2.

### UX-05 — Excessive Vertical Chrome Stacking & Competing Tool Overlays in Editor
- **Severity:** High
- **Affected Module:** `features/studio/StudioShellScreen.kt` (lines 1621–1710, floating overlay), `features/studio/StudioTimelineSection.kt` (line 323 floating selection pill), `features/studio/StudioContextualDock.kt` (lines 1–408)
- **Reproduction Steps:**
  1. Select a clip on the timeline and open any adjustment tool (e.g., Motion or Color).
  2. Observe the floating selection bar inside the timeline colliding visually with `StudioFloatingToolOverlay` and `StudioContextualDock`, leaving cramped preview space.
- **Root Cause:** Three separate layers (`StudioTimelineSection` selection pill, `StudioFloatingToolOverlay`, and `StudioContextualDock`) independently manage clip selection tools rather than swapping cleanly into a single contextual bottom bar and expandable inspector drawer.
- **Proposed Fix:** Unify editor chrome in Phase 9 to mirror the Instagram Edits hierarchy: compact top bar, unobstructed canvas, clean transport bar, single draggable preview/timeline divider, and mutually exclusive global dock vs. selected-clip contextual dock (`<`, `Split`, `Animate`, `Adjust`, `Duplicate`, `Replace`, `Delete`).

### UX-06 — Missing Reduced-Motion Compliance on Custom Canvas & Overlay Animations
- **Severity:** Medium
- **Affected Module:** `CameraPreview.kt`, `CameraZoomSelector.kt`, `StudioInteractiveCanvas.kt`, `StudioMotionPanel.kt`
- **Reproduction Steps:**
  1. Enable Reduced Motion in `SettingsScreen`.
  2. Interact with camera zoom dial, recording indicators, and studio tool drawers.
  3. Observe spring animations and continuous pulses continuing unchanged.
- **Root Cause:** `settings.reducedMotionEnabled` is not propagated through a `CompositionLocal` shared motion engine (`LocalKimoMotion`).
- **Proposed Fix:** Create a centralized `KimoMotion` system (Phase 2/3) exposing `LocalKimoMotion` that automatically switches springs/overshoots to instant or crisp cross-fades when reduced motion is enabled and forbids decorative pulsing.

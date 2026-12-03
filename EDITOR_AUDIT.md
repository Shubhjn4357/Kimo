# Kimo Studio — Video Editor & Motion Subsystem Audit (`EDITOR_AUDIT.md`)

**Audit Phase:** Phase 1 — Full Repository and Product Audit  
**Scope:** `app/src/main/java/com/kimo/features/studio/`, `core/timeline/`, `core/motion/`, `core/color/`, `core/subtitles/`, `core/audio/`, `design/components/ProColorAndFilterComponents.kt`

---

## 1. Editor Subsystem Health Overview

| Area | Primary File(s) | Current Status | Key Findings |
| --- | --- | --- | --- |
| **Studio Workspace Layout** | `StudioShellScreen.kt` (3,678 lines), `StudioWorkspaceComponents.kt` (827 lines), `StudioContextualDock.kt` (408 lines) | Cluttered / Monolithic | No smooth draggable preview/timeline splitter (uses binary collapse chevron in transport bar); overlapping floating selection bars and tool cards. |
| **Multi-Track Timeline** | `StudioTimelineSection.kt` (1,623 lines), `core/timeline/TimelineEngine.kt` | Functional Core / UX Defects | Supports split (with linked-audio validation), multi-track lanes, pinch-zoom, and scrubbing; **trim handles give zero live drag preview**, and **inline `+` button scrolls off-screen** and has low contrast. |
| **Video Playback & Scrubbing** | `core/playback/`, `HardwarePreviewBuffer.kt` (451 lines) | Partial | ExoPlayer plays primary video; scrubbing falls back to per-bucket `MediaMetadataRetriever` creation on IO thread (causes scrub latency/GC churn). |
| **Color Grading & Tone Curve** | `StudioColorGradingPanel.kt` (546 lines), `ProColorAndFilterComponents.kt` (lines 479–776) | **Critically Broken Curve** | **Curve math does not match handle positions** (handles float detached from curve!); only 3 fixed-X points on Master and 1 point on R/G/B; fake sine-wave histogram; dark hardcoded colors. |
| **Motion, Keyframes & Easing** | `StudioMotionPanel.kt` (1,019 lines), `core/motion/MotionPresetEngine.kt` (672 lines) | Severely Under-Target | Only **7** motion presets (`MotionPresetId`) and **6** visual effects (`VisualEffectPresetId`); `MotionCurveGraphCard` is read-only (cannot drag Bezier P1/P2 handles). |
| **Transitions** | `core/motion/TimelineTransitionLibrary.kt` (394 lines) | **Preview-Only (Broken Export)** | Only **10** transitions exist, and **none of them are rendered by `StudioEffectBuilder` on MP4 export**. |
| **Typography & Fonts** | `StudioTextStylePanel.kt` (706 lines), `app/src/main/res/font/` | Severely Under-Target | Only **4** bundled fonts; no 200+ searchable Google Fonts catalog, no category filters, no favorites, no per-word/per-character animation recipes. |
| **Captions & Subtitles** | `core/subtitles/`, `core/asr/`, `SubtitleBurnInOverlay.kt` | Partial | Basic cue editing and burn-in work, but lack full customizable caption styling presets (word highlight, karaoke bounce, per-word timing, font catalog integration). |
| **Audio & Voiceover** | `core/audio/`, `StudioTimelineSection.kt` | Partial | Waveform bars render for audio clips, linked audio splits cleanly, but audio extraction from video clips, dedicated voiceover recorder, and sound-effects browser are incomplete or buried. |

---

## 2. Detailed Editor Defects

### ED-01 — Tone Curve Editor Handles Are Mathematically Detached From the Rendered Spline
- **Severity:** Critical
- **Affected Module:** `design/components/ProColorAndFilterComponents.kt` (lines 479–776, `KimoToneCurveEditor`), `core/model/ColorGradeSpec`
- **Reproduction Steps:**
  1. Open Editor → Color / Adjust → Tone Curve.
  2. Switch to Red, Green, or Blue channel and drag the center handle up or down, or adjust Midtone/Gain on Master.
  3. Observe that the drawn curve does **not** pass through the circular drag handle(s).
  4. Try tapping the curve to add a new control point or dragging a point horizontally: unsupported.
- **Root Cause:**
  1. Lines 496–504 compute handle Y positions with linear approximations (`midNormY = 0.5f + (1f - gamma) * 0.42f`, R/G/B `= 0.5f + (gain - 1f) * 0.35f`), while lines 689–700 plot the curve using `liftBase + x.pow(gamma) * channelGain`. For example, at `x = 0.5` with `gamma = 1.5`, `0.5^1.5 = 0.353` whereas the handle sits at `0.5 + (-0.5)*0.42 = 0.29` (visible offset). On R/G/B channels, `rgbCurveGamma` bends the curve while the handle ignores gamma completely.
  2. `ColorGradeSpec` stores only scalar lift/gamma/gain instead of per-channel `(x, y)` control point lists for monotonic cubic Hermite (Fritsch-Carlson) spline interpolation.
  3. Lines 660–674 draw a hardcoded fake sine wave (`sin(x * PI)`) labeled as a histogram instead of computing real frame luminance distribution or a clean studio grid.
- **Proposed Fix:** Replace `KimoToneCurveEditor` in Phase 8 with a true multi-point monotonic cubic spline editor (Master/R/G/B channels, tap-to-add, drag X+Y, double-tap/drag-off to remove, reset per channel) backed by a 256-entry 1D LUT generated directly from the spline and shared identically by both GPU preview and Media3 export.

### ED-02 — Missing Draggable Preview/Timeline Resizer; Binary Collapse Chevron Clutters Transport Bar
- **Severity:** High
- **Affected Module:** `features/studio/StudioShellScreen.kt` (lines 1621–1630), `features/studio/StudioWorkspaceComponents.kt` (lines 488–496)
- **Reproduction Steps:**
  1. Open a multi-track project in the Studio Editor.
  2. Try to smoothly drag the boundary between the video preview canvas and the timeline to inspect 4+ tracks.
  3. Notice there is no drag divider; instead you must tap the `ExpandLess`/`ExpandMore` chevron in the transport bar (`StudioWorkspaceComponents.kt:489`), which abruptly jumps `previewWeight` from `0.54f` to `0.26f`.
- **Root Cause:** Preview/timeline split relies on a boolean `isPreviewCollapsed` state toggled from the transport bar rather than a continuous gesture-driven splitter with snap points.
- **Proposed Fix:** Remove the duplicate collapse chevron from the transport bar (Phase 9) and replace it with a single tactile drag handle between the preview canvas and timeline featuring smooth continuous resizing (`0.22f..0.72f`), spring snap detents (Compact / Balanced / Expanded Timeline), and automatic persistence.

### ED-03 — Inline `+` Media Insertion Button Scrolls Off-Screen & Has Poor Visual Contrast
- **Severity:** High
- **Affected Module:** `features/studio/StudioTimelineSection.kt` (lines 1013, 1145–1169)
- **Reproduction Steps:**
  1. Create a project with a 15-second video clip.
  2. Look at the video track in the timeline at `t = 00:00`: no `+` button is visible to append/insert media inline.
  3. Scroll all the way to `t = 00:15` to find a faint translucent pill (`laneAccent.copy(alpha = 0.16f)`).
- **Root Cause:** `inlineAddOffsetDp` is positioned strictly at the end of the clip row inside the horizontally scrolling track container and styled with low-alpha background instead of a crisp, discoverable primary-track `+` affordance matching `/public/assets/aistudio/image_8da8341f.png`.
- **Proposed Fix:** In Phase 9, render the Instagram Edits-style high-contrast rounded-square `+` button cleanly docked at the trailing edge of the main video track (and optionally sticky when near the viewport edge), opening the unified media/camera insertion sheet with instant append-or-insert-at-playhead support.

### ED-04 — Timeline Trim Handles Provide Zero Live Visual Feedback While Dragging
- **Severity:** High
- **Affected Module:** `features/studio/StudioTimelineSection.kt` (lines 1555–1558, 1590–1593)
- **Reproduction Steps:**
  1. Select a clip in the timeline.
  2. Press and drag the left or right trim handle.
  3. Notice the clip edges, duration readout, and preview frame do **not** update while dragging—the clip only jumps after lifting your finger (`onDragEnd`).
- **Root Cause:** The `detectHorizontalDragGestures` handlers accumulate `dragDeltaPx` locally without rendering live clip-edge width/offset shifts or scrubbing the preview frame during `onHorizontalDrag`, only committing `onTrimStart`/`onTrimEnd` in `onDragEnd`.
- **Proposed Fix:** Drive live visual trim bounds, frame-accurate canvas preview scrubbing, magnetic snap haptics, and floating duration tooltip continuously during drag, committing one atomic undoable command on release (Phase 9).

### ED-05 — Motion Easing Curve Graph Is Read-Only (No Interactive Cubic Bezier Editing)
- **Severity:** High
- **Affected Module:** `features/studio/StudioMotionPanel.kt` (lines 697–835, `MotionCurveGraphCard`)
- **Reproduction Steps:**
  1. Open Motion / Keyframes panel and tap the easing curve visualization.
  2. Try to drag P1 or P2 Bezier handles to customize acceleration/deceleration.
  3. Observe the graph does not respond to touch gestures.
- **Root Cause:** `MotionCurveGraphCard` draws a static `Canvas` path for fixed `MotionEasing` enum presets without pointer hit-testing or custom `(x1, y1, x2, y2)` Bezier storage on `Keyframe`.
- **Proposed Fix:** Upgrade `MotionCurveGraphCard` (Phase 8 & 11) to an interactive cubic Bezier curve editor with draggable P1/P2 control points, overshoot support (`y < 0` or `y > 1`), live animated preview dot, and custom curve serialization on keyframes.

### ED-06 — Contextual Clip Toolbar & Global Dock Do Not Match Clean Edits Workflow
- **Severity:** Medium
- **Affected Module:** `features/studio/StudioContextualDock.kt` (lines 1–408), `features/studio/StudioTimelineSection.kt` (line 323)
- **Reproduction Steps:**
  1. Open a project with no clip selected vs. a clip selected.
  2. Compare bottom toolbar actions to `/public/assets/aistudio/image_8da8341f.png`.
  3. Observe missing top-level `Overlay`, `Sticker`, `Sound`, `Voice` buttons in global mode, and a separate floating pill bar inside the timeline duplicating actions from the bottom dock in selected mode.
- **Root Cause:** Toolbar items evolved incrementally across milestones without consolidating selected-clip actions vs. global-insert actions into a clean two-mode bottom dock.
- **Proposed Fix:** Rebuild `StudioContextualDock` in Phase 9 into two clean modes matching the reference UI:
  - **Global Mode:** `Audio`, `Text`, `Voice`, `Captions`, `Overlay`, `Sticker`, `Sound`, `Effects`, `AI Director`
  - **Selected Clip Mode:** `< (Back)`, `Split`, `Animate`, `Adjust`, `Speed`, `Volume / Extract Audio`, `Duplicate`, `Replace`, `Delete`.

### ED-07 — Typography, Effects, Motion & Transition Catalogs Far Below Phase 10–12 Spec
- **Severity:** High
- **Affected Module:** `StudioTextStylePanel.kt`, `app/src/main/res/font/`, `core/motion/MotionPresetEngine.kt`, `core/motion/TimelineTransitionLibrary.kt`
- **Reproduction Steps:**
  1. Open Text → Font Picker: only 4 bundled font files exist; no search, categories, favorites, or lazy-loaded font catalog.
  2. Open Motion / Effects / Transitions: only 7 motion presets, 6 visual effects, and 10 transitions exist.
- **Root Cause:** Early MVP catalogs were hardcoded small enums rather than extensible recipe registries and on-demand font/shader loaders.
- **Proposed Fix:** Implement the Phase 10 lazy-loaded 200+ Google Fonts searchable catalog + caption styling system, Phase 11 17 named motion presets + 60 reusable animation recipes, and Phase 12 200+ procedural GPU effects & transitions registry built from composable rendering primitives.

# Kimo Editor — Phase 0: Target Interaction, Layout & Design Consistency Specification (Phases 1–20)

This specification is the single source of truth for implementing Phases 1 through 20 one phase at a time while preserving strict visual, color, layout, and architectural consistency across the entire application.

---

## 1. Visual Design System & Color Consistency Contract

### 1.1 Semantic Theme Tokens (Zero Hardcoded `KimoPalette` in Feature UI)
Every screen (`Home`, `Projects`, `Studio`, `Smart Clips`, `Templates`, `Models`, `Settings`, and all drawers/sheets) MUST pull colors exclusively from `MaterialTheme.colorScheme` and `KimoTheme.semanticColors`:

| Token Role | Source | Dark Mode | Light Mode |
|---|---|---|---|
| App Canvas Background | `colorScheme.background` | Dynamic / Deep Obsidian | Dynamic / Soft Alabaster |
| Elevated Cards / Panels | `colorScheme.surfaceContainerLow` / `surfaceContainer` | Elevated neutral | Soft tonal white |
| Floating Tool Panels / Sheets | `colorScheme.surfaceContainerHigh` | Frosted elevated surface | Crisp light elevated surface |
| Primary Brand Accent | `colorScheme.primary` | User Accent / Dynamic You | User Accent / Dynamic You |
| Destructive / Delete | `colorScheme.error` / `errorContainer` | M3 Error | M3 Error |
| Video Stage Backdrop | `semanticColors.mediaStageBackground` | `#05070B` | `#0B0E14` (media viewport only) |
| Track: Video | `semanticColors.trackVideo` | Derived from `primary` | Derived from `primary` |
| Track: Audio | `semanticColors.trackAudio` | Emerald / Mint (high contrast) | Deep Emerald (4.5:1+ contrast) |
| Track: Voiceover | `semanticColors.trackVoiceover` | Teal / Indigo accent | Deep Teal / Indigo |
| Track: Text | `semanticColors.trackText` | Derived from `secondary` | Derived from `secondary` |
| Track: Subtitle | `semanticColors.trackSubtitle` | Warm Amber / Tertiary | Deep Amber / Tertiary |
| Track: Overlay / FX | `semanticColors.trackOverlay` | Derived from `tertiary` | Derived from `tertiary` |
| Keyframe Active / Idle | `semanticColors.keyframeActive` / `keyframeIdle` | High-contrast Primary / Amber | High-contrast Primary / Amber |
| Status: Success / Warning / Info | `semanticColors.success` / `warning` / `info` | High-contrast dark-safe | High-contrast light-safe |

### 1.2 Spacing, Shape & Accessibility Standards
- **Spacing Grid**: `4dp` (`xxs`), `8dp` (`xs`), `12dp` (`sm`), `16dp` (`md`), `24dp` (`lg`).
- **Shapes**: Chips/Pills (`CircleShape`), Timeline Clips (`10.dp`), Cards/Preset Tiles (`14.dp`), Floating Inspector Panels (`20.dp`), Bottom Drawers (`24.dp` top corners).
- **Touch Targets**: Every interactive icon button, track toggle, trim handle, and keyframe diamond MUST provide at least `48.dp × 48.dp` touch slop/target area (using visual icon sizing inside a `48.dp` hit box or `minimumInteractiveComponentSize()`).
- **Edge-to-Edge**: Single `statusBarsPadding()` at top, `navigationBarsPadding()` at bottom, zero double-padding gaps.
- **No Technical Jargon**: Use human-friendly labels everywhere (e.g., *"Clean Audio"* instead of *"DSP Spectral Gate"*, *"Smooth"* instead of *"Cubic Bezier"*, *"Keyframes"* instead of *"Motion Points"*).

---

## 2. Adaptive Studio Layout Specification (Phase 1 & Phase 6)

### 2.1 Vertical Workspace Zones (Portrait Phone)
1. **Top Studio Header (`52.dp`)**:
   - Left: Back button (`48dp`).
   - Center: Project title (tap to rename) + subtle resolution/FPS pill.
   - Right: Primary `Export` pill button (`40dp` visual height, `48dp` touch target).
2. **Adaptive Video Preview Stage (Dynamic Weight / Collapsible)**:
   - Smoothly animates height via `animateFloatAsState` based on active layout mode:
     - **Standard (1–2 tracks, no tool open)**: ~52% preview / ~48% timeline.
     - **Multi-Track (3+ tracks, no tool open)**: ~40% preview / ~60% timeline.
     - **Tool Panel Active**: ~38% preview / floating compact inspector / scrollable timeline peek.
     - **Expanded Timeline / Collapsed Preview**: ~24% mini-preview / ~76% multi-track timeline.
   - **No floating fullscreen button blocking canvas**: Fullscreen moves into the transport bar.
3. **Symmetrical Playback Controls Bar (`52.dp`, Phase 4)**:
   - Uses a `Box` with `Alignment.Center` so **Play/Pause is always mathematically centered**:
     - **Left Zone**: `Undo` (`48dp`) + `Redo` (`48dp`) + compact elapsed timecode (`00:12.4`).
     - **Center Zone**: `Play / Pause` primary circular button (`44dp` visual, `48dp` hit target).
     - **Right Zone**: `Keyframe Diamond` quick toggle (when a visual/audio clip is selected) or `Timeline Expand/Collapse` toggle + `Fullscreen Preview` (`48dp`) + `More` (`48dp`).
4. **Adaptive Multi-Track Timeline**:
   - Dynamic track row heights by type:
     - Video / Overlay: `58.dp` (real frame filmstrip)
     - Audio / Voiceover: `46.dp` (real PCM waveform + volume line)
     - Text / Subtitle: `36.dp` (readable text pill)
     - Keyframe-expanded selected clip: `+18.dp` dedicated diamond lane
   - Full-height playhead hairline spanning all tracks dynamically (`fillMaxHeight()`).
   - Fixed sticky left track header (`56.dp`) with clean mute/visibility/lock tap targets + inline `+` button at row end.
5. **Bottom Context-Aware Toolbar (`64.dp` + nav bar inset)**:
   - **Neutral / Nothing Selected (Default on Import & Open)**:
     `Add Media`, `Audio`, `Text`, `Captions`, `Voiceover`, `Color`, `Canvas`, `Layers`
   - **Video Clip Selected**:
     `Edit/Split`, `Transform`, `Color`, `Filters`, `Motion`, `Audio`, `Delete` (+ `All` back chip)
   - **Audio / Voiceover Clip Selected**:
     `Volume`, `Voice Pitch`, `Clean Audio`, `Split`, `Unlink/Relink`, `Delete`
   - **Text / Caption Clip Selected**:
     `Edit Text`, `Style`, `Transform`, `Motion`, `Split`, `Delete`

### 2.2 Tablet / Landscape / Foldable (`Medium` & `Expanded` >= 840dp)
- Side-by-side layout: Left 55% = Preview Canvas + Transport Bar; Right 45% = Active Inspector Panel; Bottom full-width = Multi-Track Timeline.

---

## 3. Core Interaction & State Rules (Phases 2–15)

### 3.1 Strict Selection Lifecycle (Phase 3)
- **On Create / Open / Import**: `selectedTrackId = null`, `selectedClipId = null`.
- **Tap Clip (Timeline or Canvas)**: Selects `(trackId, clipId)`, shows subtle border on timeline clip & contextual tools.
- **Tap Empty Canvas or Timeline Background**: Deselects (`null, null`), returns to Global Toolbar, closes clip-only tool panels.
- **Undo / Redo**: Never auto-selects a clip; if previously selected clip was removed by undo, clears selection to `null`.

### 3.2 Bulletproof Edit Persistence & Undo Transactions (Phase 2)
- **Single Source of Truth**: Every clip property (`TransformSpec`, `ColorGradeSpec`, `EffectSpec`, `AudioEnhancementSpec`, `Keyframe`) lives in immutable `EditorProject` inside `MainViewModel`.
- **Slider Drag Lifecycle**:
  1. `onDragStart` (first change): push ONE undo snapshot via `beginContinuousEdit()`.
  2. `onValueChange`: update in-memory `EditorProject` immediately for 60fps preview (no disk write per pixel).
  3. `onValueChangeFinished`: ALWAYS schedule atomic disk persistence (`persistActiveProjectNow()`) serialized through a `Mutex` in `ProjectRepository` — regardless of whether `updated == current`.
- **Transform + Keyframe Rule**:
  - If a clip has NO keyframes on property `P`: editing `P` updates `clip.transform` (or `clip.colorGrade`).
  - If a clip HAS keyframes on property `P`: editing `P` automatically upserts a keyframe for `P` at the current playhead time so the edited value immediately sticks and never snaps back!

### 3.3 Automatic Linked Audio Track on Video Import (Phase 5)
- When a video containing an audio stream is imported:
  1. Place the video clip on `TrackType.VIDEO` with `audioDetached = true` (so the video track does not double-play audio).
  2. Automatically create a synchronized `EditorClip` on `TrackType.AUDIO` with `sourceVideoClipId = videoClip.id` and `videoClip.linkedAudioClipId = audioClip.id`.
  3. Compute real normalized PCM amplitude peaks (`List<Float>`, ~60–120 bars) asynchronously and cache on disk (`filesDir/waveforms/<assetId>.peaks`) for instant crisp waveform rendering.
  4. Moving, trimming, splitting, speed-changing, or deleting a linked video clip mirrors onto its linked audio clip while linked; user can tap **Unlink Audio** at any time to edit them independently, or **Relink** to re-attach.

### 3.4 Simplified One-Tap Keyframes (Phase 7)
- Select clip -> move playhead -> tap **Keyframe Diamond** (`◆`) -> move/scale/rotate/fade clip directly on canvas or sliders -> move playhead -> adjust again (auto-inserts second keyframe!).
- Diamond turns highlighted when playhead sits on a keyframe (`±120ms`); tapping again removes the keyframe at playhead.
- Dedicated Prev/Next Keyframe jump buttons and simple easing chips (`Linear`, `Ease In`, `Ease Out`, `Smooth`, `Spring`, `Hold`).

### 3.5 Flexible Auto-Captions (Phase 8)
- Source picker inside Captions drawer:
  1. **Selected Clip** (if a video/audio/voiceover clip is selected)
  2. **All Videos** (concatenated/per-clip timeline-offset cues)
  3. **Voiceover Track**
  4. **Audio Track(s)**
  5. **Full Timeline Audio**
- Runs offline ONNX Whisper ASR (or VAD + script alignment / optional Gemini Assist) and places time-accurate cues on `TrackType.SUBTITLE`.

### 3.6 Real Microphone Voiceover & Per-Clip Voice Effects (Phases 9–10)
- `Voiceover` drawer offers two tabs: **Record Mic** (primary) and **Text-to-Speech**.
- **Record Mic**: Runtime `RECORD_AUDIO` request -> optional 3-2-1 countdown -> mute timeline toggle -> live `AudioRecord` PCM capture to WAV + real-time VU waveform -> Pause/Resume/Stop -> Preview/Re-record/Keep -> inserts on `TrackType.VOICEOVER` at playhead.
- **Voice Effects & Pitch**: Per-clip pitch shift (`-12` to `+12` semitones / `0.5x–2.0x`) + tone presets (`Natural`, `Deep`, `Studio`, `Broadcast`, `High`, `Chipmunk`, `Robot`) rendered in both live multi-track preview and Media3 export.

### 3.7 Dedicated Color Grading & Filters Studio (Phases 11–12)
- `ColorGradeSpec` persisted on `EditorClip`: `exposure`, `brightness`, `contrast`, `saturation`, `vibrance`, `temperature`, `tint`, `highlights`, `shadows`, `sharpness`, `vignette`, `fade`, `presetId`, `presetIntensity`.
- Built-in filter presets (Cinematic, Warm, Cool, Vintage, Dramatic, Vivid, Moody, B&W, Soft Pastel, Film Matte, Teal & Orange, Golden Hour) with intensity slider.
- Press-and-hold **Before / After** button on preview canvas, **Reset Color**, and **Copy / Paste Grade** to other clips.
- Identical GPU `ColorMatrix` / GL shader evaluation in live preview and Media3 Transformer export.

---

## 4. Phased Implementation Plan (Single Phase At A Time — Aligned With `plan.md`)

| Phase | Focus | Primary Files / Deliverables |
|---:|---|---|
| **0** | **Audit Existing Editor (COMPLETED)** | `docs/editor-audit.md`, `docs/editor-bug-report.md`, `docs/editor-interaction-spec.md`, updated `plan.md` |
| **1** | **Adaptive Editor Layout & App-Wide Design Consistency** | `KimoTheme.kt` (`LocalKimoSemanticColors`), remove hardcoded `KimoPalette` leaks across screens, 3-region adaptive editor layout (Preview Canvas, Adaptive Timeline, Contextual Floating Toolbar), modularize `StudioShellScreen` |
| **2** | **Correct Video Import & Explicit Selection** | Separate `MediaLibraryState`, `SelectedMediaState`, `TimelineSelectionState`, `PreviewSelectionState`; remove forced auto-selection on open/import/undo/redo; preview-before-add & replace-clip flows |
| **3** | **Automatic Audio Extraction & Linked Tracks** | `EditorClip` link fields (`sourceVideoId`, `linkedAudioId`, `offsetMs`), async PCM extractor & waveform cache, auto-linked audio track on video import, live multi-track audio preview, detach/relink |
| **4** | **Collapsible & Expandable Track System** | Adaptive expand-selected / collapse-unselected tracks across all 12 track types, smooth height transitions preserving time-to-pixel scale, pinned tracks, 48dp accessible controls |
| **5** | **Complete Keyframe System Redesign** | Direct-manipulation keyframing, state-aware floating keyframe diamond (`NO_KEYFRAME` / `AT_TIME` / `EXISTS_ELSEWHERE`), auto-keyframe on canvas/slider edits, `HOLD` easing, optional Animation tab |
| **6** | **Fix Non-Destructive Transform & Filter Persistence** | Per-project `Mutex` in `ProjectRepository`, transactional continuous edit undo/commit, fix `updateSelectedClipTransform` & filter persistence, `0f..1f` opacity + single-track export opacity |
| **7** | **Fix Playback Controls & Symmetrical Alignment** | Mathematically centered Play/Pause (`Undo` + `Prev` | `Play/Pause` | `Next` + `Redo` + `More`), move Fullscreen out of canvas, landscape & small-phone responsive layout |
| **8** | **Automatic Caption System Repair** | 7-option transcription source selector (Selected Video, All Videos, All Video Audio, Selected Audio, Voiceover, Music, Full Mix), timeline-offset multi-video merging, EN/HI/Hinglish |
| **9** | **Voiceover Studio** | Real `AudioRecord` mic capture with runtime permission, timer, pause/resume, retake, waveform, video-sync recording, duration-preserving pitch shifting & voice effects |
| **10** | **Dedicated Audio Denoise Studio** | Auto/manual local DSP denoise, noise profile capture, voice isolation, hum/hiss/wind controls, real A/B preview comparison, non-destructive cache & bypass/reset |
| **11** | **Professional Color Grading Studio** | Dedicated Color tab, `ColorGradeSpec` (14 basic + RGB/HSL/wheels/curves/LUT), 13 preset categories, custom presets, Before/After compare, GPU preview & export parity |
| **12** | **Project Library Enhancement** | Rich project cards (cover thumbnail, date, duration, resolution, FPS, asset count, status), search/sort/filter/favorite, rename/duplicate/delete, frame/image/template thumbnail tools |
| **13** | **Dedicated Video Thumbnail Studio** | Multi-aspect canvas (YouTube/Reels/Shorts/Custom), independent image/text/shape/sticker/cutout layers, drag-and-drop editing, optional offline subject cutout, templates |
| **14** | **Automatic Filler Word Detection & Removal** | Offline EN/HI filler detection + custom dictionary, confidence review list, accept/reject, synchronized ripple video/audio cuts with crossfades & zero-crossing alignment |
| **15** | **Sound Library & Sound Effects** | Documented-license bundled sound assets + SAF local import, 10 categories, waveform previews, search/favorites/recent/duration sort |
| **16** | **Dedicated Audio Customization Panel** | Full contextual audio editor (volume, fades, speed, pitch, pan, EQ, denoise, compression, reverb, normalize, auto-ducking under voiceover, loop, volume keyframes) |
| **17** | **Image & Media Asset Studio** | First-class image assets & sequences, grid/list media picker with preview before import, duration/crop/mask/border/blend/Ken Burns & transitions |
| **18** | **Unified Non-Destructive Editing Architecture** | Command-based editing, versioned serialization, autosave & crash recovery, draft-vs-commit persistence policy across one single source of truth |
| **19** | **Performance, Animation & Haptics** | Background dispatchers, lazy timeline & caches, bounded cancellation queues, fluid native transitions, purposeful editing haptics |
| **20** | **Testing, Verification & Final Reports** | Comprehensive unit/Robolectric regression suite for all mandatory tests + `docs/editor-remediation-report.md`, `docs/interaction-test-report.md`, `docs/performance-report.md`, `docs/export-validation-report.md` |

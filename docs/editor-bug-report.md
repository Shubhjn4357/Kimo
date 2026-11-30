# Kimo Editor — Phase 0: Verified Bug Report & Root-Cause Analysis

Every bug below was reproduced and verified directly in source code with exact file paths and line numbers.

---

## BUG-01 [CRITICAL]: Opacity, Scale & Rotation Slider Edits Never Persist & Reset to 100%

### Symptoms
- Changing Opacity (e.g., to 50%), Scale, or Rotation in the Transform panel appears to change briefly, then resets back to `100%` / `0°` when switching tools, scrubbing, reopening the project, or interacting with a keyframed clip.
- Exported single-video MP4s completely ignore clip Opacity.

### Verified Root Causes (4 Interacting Bugs)
1. **No-Op Disk Save on `onValueChangeFinished` (`StudioShellScreen.kt:1319-1371` + `MainViewModel.kt:1222-1233`)**:
   - While dragging, `Slider.onValueChange` calls `onUpdateSelectedTransform(t.copy(...), saveImmediately = false)`, mutating `_activeProjectState` in memory only.
   - When the user releases the slider, `onValueChangeFinished` calls `onUpdateSelectedTransform(clip.transform, saveImmediately = true)`.
   - In `MainViewModel.kt:1226-1232`:
     ```kotlin
     val updated = TimelineEngine.updateClipTransform(current, trackId, clipId, transform)
     if (updated != current) { // FALSE! transform is already in current!
         _activeProjectState.value = ProjectLoadState.Ready(updated)
         if (saveImmediately) {
             viewModelScope.launch { container.projectRepository.saveProject(updated) }
         }
     }
     ```
   - Because `updated == current`, `saveProject(updated)` is **skipped 100% of the time**. Furthermore, if `clip` was captured in a stale closure before the final recomposition, `onValueChangeFinished` overwrites the slider value back to the stale value (e.g., `1.0f` = 100%).
2. **Missing Undo Snapshot on Slider Edits (`StudioShellScreen.kt:1319-1371`)**:
   - None of the Transform sliders call `onBeginTransformEdit()` on drag start, so undo/redo cannot revert slider adjustments cleanly.
3. **Keyframes Silently Override Base `clip.transform` (`MotionCurveEvaluator.kt:165-179` + `StudioInteractiveCanvas.kt:230-236`)**:
   - Sliders write to `clip.transform`, while `StudioInteractiveCanvas` renders `MotionCurveEvaluator.evaluateTransformAt(clip, localUs)`.
   - If the clip has any `SCALE`, `OPACITY`, `ROTATION`, or `TRANSLATE` keyframes (including auto-applied `SPRING_POP` or `ken_burns_auto` clips), `evaluateProperty()` completely ignores `clip.transform` and returns the keyframe value (`100%`), making the slider edit immediately snap back!
4. **Export Drops Opacity on Single-Video Timelines (`StudioEffectBuilder.kt:38-65` + `StudioCompositionFactory.kt:269-278`)**:
   - `StudioEffectBuilder.buildClipVideoEffects` never applies `opacity`, and `VideoCompositorSettings` (`setAlphaScale`) is only attached when `visualClipSequences.size > 1`.
5. **Opacity Clamped to 10% Minimum (`StudioShellScreen.kt:1362, 1369`)**:
   - Range is `0.1f..1.0f` instead of `0.0f..1.0f`, preventing full fade-to-transparent (`0%`).

### Fix Plan (Phase 2 & Phase 7)
- Separate immediate UI drag state (`MutableStateFlow` / ViewModel draft) from debounced/commit persistence (`saveProject` serialized via per-project `Mutex`), ALWAYS persisting on `onValueChangeFinished` even when in-memory state matches, and pushing a single undo snapshot at drag start.
- Unify transform & keyframe editing: when a property has keyframes, editing it updates/inserts the keyframe at the current playhead (or explicitly edits base transform when unkeyframed).
- Apply `opacity` in Media3 single-track & multi-track export shaders/compositor, and widen slider range to `0f..1f`.

---

## BUG-02 [CRITICAL]: Filter Intensity Drag Causes File-Save Race & Loses Persistence / Undo

### Symptoms
- Dragging a visual filter strength slider can drop changes on reload or fail to undo.

### Verified Root Causes
1. **Concurrent Unsynchronized `.tmp` File Writes (`MainViewModel.kt:1402-1410` + `ProjectRepository.kt:82-88`)**:
   - `StudioMotionPanel.kt:379` fires `onUpdateEffectIntensity` on every frame of slider movement.
   - Each call launches a separate `viewModelScope.launch { container.projectRepository.saveProject(updated) }`.
   - `ProjectRepository.saveProject` writes to `${updated.id}.json.tmp` and renames it to `${updated.id}.json` with **no lock/mutex** — concurrent coroutines clobber the same `.tmp` file mid-write or fail `renameTo`.
2. **Missing Undo History (`MainViewModel.kt:1402-1410`)**:
   - `updateVisualEffectIntensity` never records an undo snapshot.

### Fix Plan (Phase 2)
- Add a per-project `Mutex` in `ProjectRepository.saveProject` + coalesced/debounced persistence in `MainViewModel` + transaction-based undo capture on slider drag start and commit on `onValueChangeFinished`.

---

## BUG-03 [HIGH]: Video / Media Auto-Selects Immediately on Import, Open, Undo & Redo

### Symptoms
- Importing a video or opening a project immediately selects the first clip, highlights it on the timeline, shows the clip-specific bottom toolbar instead of global tools, and opens the keyframe quick-bar.

### Verified Root Causes
- `MainViewModel.kt:305-327`: `resetEditorSession()` calls `autoSelectFirstClipIfNeeded(project)` unconditionally.
- `MainViewModel.kt:836-844`: `importStagedIntoActiveProject()` force-selects the newly imported clip (`_selectedTrackId.value = addedTrack.id; _selectedClipId.value = addedClip.id`).
- `MainViewModel.kt:934, 944`: `undo()` and `redo()` also call `autoSelectFirstClipIfNeeded(restored)`.

### Fix Plan (Phase 3)
- Default selection to `null` (`selectedTrackId = null`, `selectedClipId = null`) on project creation, project open, and media import.
- Preserve explicit user selection (including `null` / unselected state) across undo/redo unless the selected clip no longer exists, in which case clear selection to `null` instead of selecting another clip.
- Tap clip on timeline or canvas to select; tap empty canvas/timeline background to deselect.

---

## BUG-04 [HIGH]: Separate Audio & Voiceover Tracks Are Silent During Live Video Preview

### Symptoms
- Adding background music, extracted audio, or a voiceover track to a project that contains video clips results in silence for those audio tracks during live preview (they only appear in final export).

### Verified Root Cause
- `StudioShellScreen.kt:585-597`:
  ```kotlin
  val sourceClips = if (baseVideoClips.isNotEmpty()) {
      baseVideoClips
  } else {
      project.tracks.filter { (it.type == TrackType.AUDIO || it.type == TrackType.VOICEOVER) && !it.muted } ...
  }
  ```
- Only a single `ExoPlayer` is instantiated and fed exclusively `baseVideoClips` whenever any video clip is present! Separate `AUDIO` and `VOICEOVER` tracks are completely skipped in live preview.

### Fix Plan (Phase 5 & Phase 10)
- Build a synchronized multi-track audio preview mixer (dedicated audio `ExoPlayer` instances or synchronized `CompositionPlayer` / multi-player audio clock synced to `playheadUs`, respecting per-track mute, solo, volume, ducking, and pitch).

---

## BUG-05 [HIGH]: No Automatic Extracted Linked Audio Track on Video Import

### Symptoms
- Importing a video with audio does not create a visible, editable linked audio track below the video track. Users cannot view real audio waveforms or independently edit/mute/replace/unlink video audio.

### Verified Root Cause
- `MediaImportEngine.kt:735-940` only creates a `TrackType.VIDEO` clip; `EditorClip` (`ProjectModels.kt`) has no linked audio fields (`linkedAudioClipId`, `sourceVideoClipId`, `audioDetached`); `StudioTimelineSection.kt:76-98 (tail)` renders fake sine waves instead of real PCM amplitude peaks.

### Fix Plan (Phase 5)
- Detect audio stream via `MediaExtractor`, extract/index PCM waveform peaks asynchronously, create a linked `TrackType.AUDIO` clip synchronized with the video clip (muting embedded audio playback on the video clip so audio is never doubled), and support synchronized move/trim/split/delete plus `Unlink Audio` / `Relink Audio`.

---

## BUG-06 [HIGH]: Asymmetrical Playback Controls Bar & Obscured Preview Fullscreen Button

### Symptoms
- The Play/Pause button is visually off-center because the left side has 2 buttons (`Undo`, `Redo`) and the right side has 1 button (`MoreHoriz`).
- Fullscreen toggle floats over the bottom-right corner of the video preview (`StudioInteractiveCanvas.kt:899-922`), covering video content.
- No quick Keyframe toggle or Preview Expand/Collapse control exists in the transport bar.

### Verified Root Cause
- `StudioShellScreen.kt:1089-1222` uses `Arrangement.SpaceBetween` with asymmetric left/right children and omits centered transport alignment.

### Fix Plan (Phase 4)
- Refactor to a mathematically centered 3-zone transport bar (`Box` with `Alignment.Center` for Play/Pause + Timecode, balanced Left `[Undo, Redo]` and Right `[Add Keyframe / Preview Size / Fullscreen]` controls), moving Fullscreen cleanly out of the video canvas.

---

## BUG-07 [HIGH]: Non-Adaptive Timeline & Fixed Cramped Track Layout

### Symptoms
- Adding multiple tracks (Video + Linked Audio + Overlay + Text + Subtitles + Voiceover) squeezes tracks inside a hard-capped `260.dp` scroll box while wasting preview height.
- Track header icons (`16.dp`), keyframe diamonds (`9.dp`), and trim handles (`12.dp`) are too small for comfortable touch interaction.

### Verified Root Cause
- `StudioShellScreen.kt:1281` hard-clamps `StudioTimelineSection` to `Modifier.heightIn(max = 260.dp)`.
- `StudioTimelineSection.kt:113` hardcodes `TRACK_ROW_HEIGHT = 56.dp` and line 563 hardcodes playhead height `(16 + dynamicTracks.size * 62).dp`.

### Fix Plan (Phase 1 & Phase 6)
- Implement dynamic preview-to-timeline height ratios (Compact / Balanced / Expanded timeline + Collapsible Preview + draggable splitter) and per-track-type heights (Video filmstrip `58dp`, Audio waveform `46dp`, Text/Caption `38dp`, expanded keyframe lane `72dp`) with 48dp accessible hit targets.

---

## BUG-08 [MEDIUM]: Complex Keyframe Workflow & Missing Auto-Keyframing

### Symptoms
- Adding keyframes requires switching between the timeline quick-bar and `StudioMotionPanel`, manually picking property chips, dragging a disconnected `draftKfValue` slider that doesn't preview live, and clicking `+ Keyframe`.

### Verified Root Cause
- `StudioMotionPanel.kt:206-298` isolates `draftKfValue` in local Compose state without live canvas binding; `StudioTimelineSection.kt:574-647` duplicates a separate property picker.

### Fix Plan (Phase 7)
- One-tap Keyframe Diamond toggle in transport/inspector; automatic keyframe recording when adjusting position/scale/rotation/opacity/color while a property is keyframed; interactive diamond scrubbing & Prev/Next jump; clean curve selector (Linear, Ease In, Ease Out, Ease In-Out, Spring, Hold).

---

## BUG-09 [MEDIUM]: Auto-Captions Always Targets First Asset (Ignores Selected Clip, Multi-Video & Voiceover)

### Symptoms
- Users cannot generate captions specifically for a selected video clip, all video clips on the timeline, the voiceover track, or the full timeline audio mix.

### Verified Root Cause
- `MainViewModel.kt:1987-1989` unconditionally picks `current.assets.firstOrNull { AUDIO } ?: current.assets.firstOrNull { VIDEO }`.

### Fix Plan (Phase 8)
- Add explicit `CaptionSourceTarget` selector (`SELECTED_CLIP`, `ALL_VIDEOS`, `VOICEOVER_TRACK`, `AUDIO_TRACK`, `FULL_TIMELINE_AUDIO`) and transcribe/merge time-aligned cues across all targeted timeline clips.

---

## BUG-10 [MEDIUM]: No Real Microphone Voiceover Recording & Limited Voice Pitch DSP

### Symptoms
- Voiceover drawer only generates robotic Android TTS from typed text; users cannot record their own voice over the video timeline with live waveform, countdown, and voice pitch/tone presets.

### Verified Root Cause
- `StudioAudioVoiceoverDrawer.kt:398-560` contains only TTS input; no `AudioRecord`/`MediaRecorder` capture service or runtime `RECORD_AUDIO` request exists in Studio.

### Fix Plan (Phase 9 & Phase 10)
- Build real offline `VoiceoverRecorderEngine` (`AudioRecord` -> WAV/PCM with live RMS waveform, 3-2-1 countdown, optional project mute while recording, take preview/re-record/keep) and per-clip pitch/tone presets (`Deep`, `Natural`, `High`, `Studio`, `Broadcast`, `Chipmunk`, `Robot` + custom semitone slider) applied identically in preview and export.

---

## BUG-11 [MEDIUM]: Missing Dedicated Color Grading & Adjustments Studio

### Symptoms
- Filters are buried inside `StudioMotionPanel` with only 6 presets and zero manual adjustments (Brightness, Contrast, Exposure, Saturation, Vibrance, Temperature, Tint, Highlights, Shadows, Sharpness, Vignette, Fade).

### Verified Root Cause
- `EditorClip` has no `ColorGradeSpec`; `StudioMotionPanel.kt` conflates Motion and Filters.

### Fix Plan (Phase 11 & Phase 12)
- Add persistent `ColorGradeSpec` on `EditorClip`, dedicated Color Grading & Filter Studio panel with live real-time GPU preview + Before/After hold compare + Copy/Paste Grade across clips + full Media3 GL shader export parity.

---

## BUG-12 [MEDIUM]: Bare Project Library Without Thumbnails, Sorting, or Filtering

### Symptoms
- `ProjectsScreen.kt` renders a generic circle icon instead of actual video/photo thumbnails, lacks duration & clip-count badges, and has no sort or category filter controls.

### Verified Root Cause
- `ProjectsScreen.kt:293-309` ignores `ProjectEntity.thumbnailUri`; `ProjectRepository.kt:105` stores raw asset URI rather than a cached JPEG frame path.

### Fix Plan (Phase 14)
- Cache deterministic cover thumbnails (`filesDir/project_thumbs/<id>.jpg`) on save/import, upgrade `ProjectsScreen` with rich 16:9/4:3 thumbnail cards, duration & clip count badges, sort chips (Recent / Name / Duration), filter chips (All / Video / Photo / Favorites), and favorite pinning.

---

## BUG-13 [MEDIUM]: App-Wide Design, Color & Theme Inconsistency

### Symptoms
- Switching to Light Mode, System Light Theme, Dynamic Material You Color, or alternative Accent Palettes leaves Studio timelines, motion tiles, upload cards, drawers, and delete icons stuck in hardcoded dark navy (`#0B101B`), hardcoded cyan (`#52E5FF`), and hardcoded hex coral (`#FF7A85`).

### Verified Root Cause
- 220+ direct references to `KimoPalette.*` and raw `Color(0x...)` across 18 UI files (see `editor-audit.md` Section 2.2).

### Fix Plan (Phase 1 & Enforced in Phases 2–20)
- Introduce `LocalKimoSemanticColors` in `KimoTheme.kt` and systematically migrate all Studio & app screens to semantic `MaterialTheme.colorScheme` + `KimoTheme.semanticColors` tokens so Light, Dark, Dynamic Color, and all 5 accent palettes look unified and intentional everywhere.

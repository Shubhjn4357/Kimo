# MASTER MISSION: ADAPTIVE VIDEO EDITOR UX, TIMELINE, KEYFRAMES, AUDIO, COLOR GRADING AND MEDIA WORKFLOW OVERHAUL

## SYSTEM ROLE

Act as a Principal Android Video Editor Engineer, Kotlin Architect, Interaction Designer, Motion Graphics Engineer, Audio Processing Engineer and QA Lead.

Your mission is to upgrade the existing Android video editing application (**Kimo Editor**, `com.kimo` / `com.aistudio.brandmotion.kxmpzq`) into a professional, intuitive, responsive and fully editable mobile creative studio.

The existing UI has a good visual foundation. Preserve its overall design language, dark appearance, rounded controls, floating contextual toolbar, premium appearance and existing navigation where appropriate — while enforcing **strict design, color, and layout consistency** across every screen using semantic Material 3 theme tokens (zero hardcoded palette leaks, consistent spacing/shapes, accessible 48dp touch targets, adaptive phone/tablet layouts).

However, the current editing experience is too complicated and has several functional bugs.

This is a functional and UX remediation project, not merely a visual redesign.

You must inspect the actual code, reproduce the bugs, implement the improvements and verify every workflow **one phase at a time**.

Do not create mock screens or placeholder buttons.

---

## PRESERVED EXISTING APPLICATION BASELINE (COMPLETED)

Preserve and build upon the verified compiling Android codebase (`compile_applet` & `NeuralRuntimesUnitTest` passing):

- **App Identity & Build**: `namespace = "com.kimo"`, `applicationId = "com.aistudio.brandmotion.kxmpzq"`, `minSdk = 24`, `targetSdk = 36`, `compileSdk = 36.1`, `arm64-v8a` ABI filter, Jetpack Compose + Material 3 + Media3 `1.11.1` + Room `2.7.0` (schema v3) + DataStore + KSP + Kotlin `2.4.21` + ONNX Runtime Android `1.22.0` + MediaPipe Tasks Vision `0.10.21`.
- **Working Core Systems to Preserve**:
  - **Persistence & Settings**: `KimoDatabase` (projects, models, AI cache), `SettingsDataStore`, `ProjectRepository`, `ModelRegistryRepository`, `BrandKitRepository`.
  - **Media & Offline Intelligence**: `MediaImportEngine`, Photo Picker / SAF import, `BulkMediaUploadSheet`, `MultiVideoAnalysisEngine`, `LocalVisionIntelligenceEngine` (MediaPipe BlazeFace / Selfie Segmentation + deterministic Laplacian/saliency), `OnnxWhisperAsrRuntime`, `ShrutiAsrEngine`, `SmartClipsScreen`, `ModelDownloadManager`, `ModelsScreen`.
  - **Multi-Track Studio & Motion**: `StudioShellScreen`, `StudioInteractiveCanvas`, `StudioTimelineSection`, `TimelineEngine`, `TimelineCommandStack`, `MotionCurveEvaluator`, `MotionPresetEngine`, `StudioEffectBuilder`.
  - **Audio, Subtitles & Export**: `AudioPcmExtractor`, `SpeechNoiseCleanDsp`, `KimoSpeechAudioProcessor`, `OfflineTtsVoiceoverEngine`, `SubtitleStyleEngine`, `SubtitleTranslationEngine`, `SubtitleBurnInOverlay`, `DeviceCodecProber`, `BasicMediaExporter`, `ExportOutputVerifier`.
  - **Navigation**: `KimoApp`, `FloatingGlassBottomNavBar`, tablet `NavigationRail`.

---

## PHASE EXECUTION TRACKER (SINGLE PHASE AT A TIME)

| Phase | Title | Status |
|---:|---|---|
| **0** | Audit Existing Editor & Design Consistency | **COMPLETED** (`docs/editor-audit.md`, `docs/editor-bug-report.md`, `docs/editor-interaction-spec.md`) |
| **1** | Adaptive Editor Layout & App-Wide Design/Color Consistency | **COMPLETED** (`KimoTokens`, `StudioWorkspaceComponents`, adaptive `StudioShellScreen`, zero `KimoPalette` leaks outside theme) |
| **2** | Correct Video Import and Selection | **COMPLETED** (`MediaLibraryState`, `SelectedMediaState`, `TimelineSelectionState`, `PreviewSelectionState`, `StudioMediaLibraryDrawer`, zero auto-select on import) |
| **3** | Automatic Audio Extraction | **COMPLETED** (`AudioExtractionManager`, `AudioExtractionOutcome`, `waveformCacheKey`, `linkedAudioClipId`, `detach`/`relink`) |
| **4** | Collapsible and Expandable Track System | **COMPLETED** (13 `TrackType`s, animated compact/expanded tracks, pin toggle, stable time-to-pixel ruler) |
| **5** | Complete Keyframe System Redesign | **COMPLETED** (State-aware floating icon, direct-manipulation auto-keyframing, Method A/B removal, 16 `KeyframeProperty`s, `HOLD`+curves, Keyframe Inspector) |
| **6** | Fix Non-Destructive Transform and Filter Persistence | **COMPLETED** (Per-project `Mutex`, debounced+flushed persistence, non-stale sliders, crop/anchor/reset actions, single-track export opacity `RgbMatrix`) |
| **7** | Fix Playback Controls and Alignment | **COMPLETED** (Symmetrical 3-zone `StudioTransportBar`: LEFT Undo+Prev, CENTER mathematical Play/Pause, RIGHT Next+Redo+More, timecode strip) |
| **8** | Automatic Caption System Repair | **COMPLETED** (`MultiSourceCaptionEngine`, 7 explicit `CaptionSourceTarget`s, PCM slicing, multi-video timeline mapping, speaker/word/punctuation config) |
| **9** | Voiceover Studio | **COMPLETED** (`LiveVoiceoverRecorder`, `AudioRecord` 44.1kHz WAV, Pause/Resume/Stop/Preview/Retake/Delete/Save, live waveform, monitor-video switch, duration-preserving `DurationPreservingPitchShifter`, full DSP) |
| **10** | Dedicated Audio Denoise Studio | **COMPLETED** (`StudioAudioVoiceoverDrawer` Denoise Studio tab, Auto/Manual modes, `captureNoiseFloorFromAsset`, 50/60Hz Hum/De-Hiss/Wind DSP, A/B bypass compare, reset, AI Models link) |
| **11** | Professional Color Grading Studio | **COMPLETED** (`ColorGradingEngine`, `ColorGradeSpec`, 13 preset categories / 26 presets, 14 basic + RGB/HSL + Color Wheels + `.cube` LUT parser, Before/After toggle, custom presets, live GPU `ColorMatrix` + Media3 `RgbMatrix` export) |
| **12** | Project Library Enhancement | **COMPLETED** (Rich `ProjectEntity` + `MIGRATION_3_4`, `MediaMetadataRetriever` representative covers, separate project vs export covers, search/sort/filter/favorite/rename/duplicate/delete, status badges) |
| **13** | Dedicated Video Thumbnail Studio | **COMPLETED** (`ThumbnailStudioEngine`, `ThumbnailStudioScreen`, `ThumbnailStudioRoute`, 5 presets + Custom W/H, drag layers, frame capture, Photo Picker cutout/bg, templates, offline JPEG renderer) |
| **14** | Automatic Filler Word Detection and Removal | **COMPLETED** (`FillerWordDetector` EN+HI/Hinglish lexicon + acoustic pause/burst VAD, `FillerCutEngine` frame-snapped linked video+audio ripple cuts + 15ms fades + undo all, `StudioFillerRemovalDrawer`) |
| **15** | Sound Library and Sound Effects | **COMPLETED** (`SoundLibraryCatalog` 10 categories + procedural CC0-1.0 WAV synth + Document Picker local import + favorites/recents, `StudioSoundLibraryDrawer` search/sort/waveform/live `MediaPlayer` preview/timeline attach) |
| **16** | Dedicated Audio Customization Panel | **COMPLETED** (`StudioAudioCustomPanel` with live waveform+fade+keyframe Canvas, Volume+Keyframe, Fade In/Out, Speed/Pitch, Pan/Channels, 3-band EQ, Voice Preset, Reverb, Compressor, Normalize, Auto-Duck, Loop, Trim/Split/Replace/Reset + live/export `SpeechNoiseCleanDsp` fade/keyframe parity) |
| **17** | Image and Media Asset Studio | **IN PROGRESS** |
| **18** | Unified Non-Destructive Editing Architecture | Pending |
| **19** | Performance and Animation | Pending |
| **20** | Testing and Acceptance Criteria | Pending |

---

# PHASE 0: AUDIT EXISTING EDITOR [COMPLETED]

Inspect the complete existing application before changing it.

Identify:

- Video import implementation.
- Media selection state.
- Timeline implementation.
- Audio extraction pipeline.
- Audio and video track relationship.
- Keyframe implementation.
- Transform property storage.
- Opacity implementation.
- Scale and rotation persistence.
- Filter implementation.
- Undo/redo implementation.
- Subtitle generation.
- Voiceover implementation.
- Audio mixing.
- Export pipeline.
- Project persistence.
- Thumbnail generation.
- Navigation and bottom toolbars.
- App-wide design, color token, and layout consistency.

Reproduce the reported bugs.

Deliverables created:

- `docs/editor-audit.md`
- `docs/editor-bug-report.md`
- `docs/editor-interaction-spec.md`

Preserve working functionality. Do not replace the entire editor with a new implementation unless the existing architecture is fundamentally unusable.

---

# PHASE 1: ADAPTIVE EDITOR LAYOUT & DESIGN CONSISTENCY [COMPLETED]

Establish app-wide design/color/layout consistency (`LocalKimoSemanticColors`, eliminating hardcoded `KimoPalette` leaks across screens and drawers, enforcing 48dp touch targets and cohesive spacing/shapes) and redesign the editor around three primary regions:

1. Preview Canvas.
2. Adaptive Timeline.
3. Contextual Editing Panel.

## 1.1 Preview canvas

Keep the preview as the primary workspace.

Requirements:

- Maintain correct aspect ratio.
- Support portrait, landscape and square projects.
- Support pinch zoom.
- Support pan.
- Support drag positioning.
- Support selection outlines.
- Show transformation handles when an element is selected.
- Show contextual floating controls.
- Allow direct manipulation of selected elements.
- Show accurate playback frames.
- Avoid unnecessary controls over the video.

The preview must reflect current editing properties.

## 1.2 Contextual floating toolbar

When the user taps a video, image, text, audio element or overlay, show a floating contextual toolbar.

Position it intelligently so it does not obstruct the selected content.

For a selected visual layer, provide:

- Keyframe.
- Replace.
- Duplicate.
- Lock/unlock.
- Delete.
- More options.

For audio, provide:

- Volume.
- Fade.
- Denoise.
- Speed.
- Replace.
- Duplicate.
- Delete.

For text and captions, provide:

- Edit.
- Style.
- Animation.
- Position.
- Duplicate.
- Delete.

The toolbar must adapt to the selected layer type.

Use contextual controls instead of displaying every advanced option simultaneously.

## 1.3 Adaptive timeline

The timeline must occupy a consistent bottom workspace.

Requirements:

- Horizontal scrolling.
- Zoom in/out.
- Accurate playhead positioning.
- Snapping.
- Trim handles.
- Split.
- Duplicate.
- Delete.
- Lock.
- Visibility.
- Mute.
- Track reordering where supported.

The selected track should automatically expand.

Non-selected tracks should collapse into compact rows.

When another track is selected:

- Expand the newly selected track.
- Collapse the previously expanded track.
- Preserve its scroll position.
- Keep the playhead position unchanged.

Do not expand every track simultaneously.

Provide a clear visual distinction between selected and unselected tracks.

---

# PHASE 2: CORRECT VIDEO IMPORT AND SELECTION [COMPLETED]

The current editor automatically selects the imported video.

Remove this behavior.

Importing media must NOT automatically activate it as the editing selection.

Implement explicit selection.

Required workflow:

1. User imports one or multiple videos.
2. Application displays the imported media.
3. User can select a video.
4. User can deselect the currently selected video.
5. User can select another video.
6. User can add selected media to the timeline.
7. User can replace an existing timeline clip.
8. User can preview imported media without adding it to the timeline.

Support:

- Single selection.
- Multiple selection where the operation supports it.
- Select all.
- Clear selection.
- Preview.
- Add to timeline.
- Replace selected clip.
- Remove from project media library.

Do not confuse imported media with timeline clips.

Maintain separate states:

- `MediaLibraryState`
- `SelectedMediaState`
- `TimelineSelectionState`
- `PreviewSelectionState`

Use stable media IDs rather than filenames as identity.

Do not automatically replace existing timeline clips.

---

# PHASE 3: AUTOMATIC AUDIO EXTRACTION [COMPLETED]

Whenever a video is added to the timeline, automatically extract or prepare its audio.

The user must not need to manually extract audio.

Create a linked audio track for every video clip containing an audio stream.

```text
VIDEO TRACK
[================ VIDEO CLIP ================]

AUDIO TRACK
[================ AUDIO WAVEFORM ============]
```

Requirements:

- Extract audio locally.
- Generate waveform data.
- Preserve original timestamps.
- Preserve source synchronization.
- Support video-only files.
- Detect missing audio tracks.
- Avoid repeatedly extracting unchanged media.
- Cache extracted audio.
- Reuse cached audio across editing sessions.
- Support source audio replacement and detachment.
- Support mute and volume independently.
- Maintain a relationship between original video and extracted audio.

Use a stable relationship:

- `sourceVideoId`
- `linkedAudioId`
- `sourceStartTime`
- `sourceEndTime`
- `timelineStartTime`
- `timelineEndTime`
- `offsetMs`

Audio extraction must run asynchronously.

Never block the UI while extracting audio.

If audio extraction fails, show an actionable error and preserve the video clip.

---

# PHASE 4: COLLAPSIBLE AND EXPANDABLE TRACK SYSTEM [COMPLETED]

Implement adaptive track expansion for ALL supported tracks.

Track types:

- Video.
- Extracted video audio.
- Music.
- Voiceover.
- Sound effects.
- Text.
- Subtitles.
- Images.
- Overlays.
- Stickers.
- Graphics.
- Adjustment layers.

Default state:

- Compact height.
- Minimal waveform or thumbnail preview.
- Track name and selection indicator.

Expanded state:

- Larger waveform or thumbnails.
- Trim handles.
- Additional controls.
- Keyframe markers.
- Layer-specific editing.

Only the currently active track should normally occupy the expanded workspace.

Provide optional pinned tracks for advanced users.

Use smooth height transitions.

Do not animate timeline geometry in a way that changes the actual time-to-pixel mapping unexpectedly.

---

# PHASE 5: COMPLETE KEYFRAME SYSTEM REDESIGN

This is a major priority.

The existing keyframe interface is too complicated.

Replace it with a contextual, direct-manipulation keyframe workflow.

## 5.1 Basic keyframe workflow

Example: User wants to create a zoom animation.

1. Select a video clip.
2. Move the playhead to the starting frame.
3. Tap the floating keyframe button.
4. The current transform values are saved.
5. Move the playhead to the ending frame.
6. Pinch to zoom.
7. Drag to reposition.
8. Change opacity or rotation if desired.
9. The system creates or updates the ending keyframe.
10. The animation interpolates automatically.

The user should not need to navigate through a complicated property editor to create basic animations.

## 5.2 Dynamic keyframe icon

Implement a state-aware keyframe control.

States:

- `NO_KEYFRAME`: Show a plus icon.
- `KEYFRAME_AT_CURRENT_TIME`: Show a filled keyframe indicator or minus/remove icon.
- `KEYFRAME_EXISTS_ELSEWHERE`: Show the normal add-keyframe action and visually indicate nearby keyframes.

The icon must update immediately when the playhead moves.

When a keyframe is removed, restore the add state.

## 5.3 Keyframe removal

Support two methods:

- **METHOD A**: Tap the active keyframe icon to remove the keyframe at the current playhead.
- **METHOD B**: Show a keyframe marker on the timeline. Allow dragging the playhead or keyframe selector onto the marker and display the remove action.

Never delete a keyframe merely because the user drags across it. Deletion must be explicit.

## 5.4 Direct manipulation

When the user taps the preview, show the contextual floating toolbar.

When keyframe editing is active, allow:

- Pinch zoom.
- Drag position.
- Rotation gesture.
- Opacity adjustment.
- Filter adjustment.
- Crop.
- Scale.
- Anchor position.
- Other supported properties.

Changes must apply at the current playhead time.

## 5.5 Keyframe interpolation

Support:

- Linear.
- Ease in.
- Ease out.
- Ease in-out.
- Cubic Bezier.
- Hold/step.

Provide optional advanced curve controls. Keep advanced curve editing out of the default workflow.

## 5.6 Keyframe data model

Use typed data structures (`Keyframe`: `id`, `layerId`, `property`, `timestampMs`, `value`, `interpolation`, `bezierControlPoints`, `enabled`).

Support keyframes for: Position X, Position Y, Scale X, Scale Y, Rotation, Opacity, Crop, Volume, Color properties, Blur, Supported effects, Text animation properties.

Create a single common animation evaluation engine.

## 5.7 Dedicated keyframe tab

Add an optional dedicated animation tab showing:

- Property list.
- Keyframe timeline.
- Current values.
- Previous keyframe / Next keyframe.
- Add/remove keyframe.
- Interpolation.
- Copy/paste keyframes.
- Delete selected keyframe.
- Reset property.

The basic workflow must remain possible directly on the preview canvas.

---

# PHASE 6: FIX NON-DESTRUCTIVE TRANSFORM AND FILTER PERSISTENCE

Critical bug:

The user decreases opacity, navigates away and returns, and the value resets to 100%. The same problem occurs with scale, rotation and filters.

Implement a persistent non-destructive property model. All editing operations must be represented as editable project data until final export.

Store:

- Original source reference.
- Base transform.
- Animated transform.
- Opacity (`0f..1f`).
- Scale.
- Rotation.
- Position.
- Crop.
- Filters.
- Color adjustments.
- Effect stack.
- Keyframes.
- Layer order.
- Audio properties.

Separate: `OriginalAsset`, `EditableProjectState`, `RenderedPreview`, `ExportedOutput`.

The original source must never be modified. Every editor screen must read the same project state. Use one source of truth for property values.

Do not reset values when switching tabs, collapsing tracks, selecting another clip, opening advanced settings, returning to the timeline, reopening a project, or rebuilding the preview.

Implement explicit property reset actions. Undo and redo must restore previous values. Commit changes transactionally (serialized persistence via per-project Mutex). Never bake transforms into intermediate video files during normal editing. Only final export renders the complete effect stack (including single-track opacity).

---

# PHASE 7: FIX PLAYBACK CONTROLS AND ALIGNMENT

The playback toolbar currently has inconsistent alignment. Redesign it around a symmetrical central playback control.

Required arrangement:

- **LEFT**: Undo, Previous frame or previous clip.
- **CENTER**: Play/Pause (mathematically centered).
- **RIGHT**: Next frame or next clip, Redo, More options.

Requirements:

- Center play/pause exactly within the preview control region.
- Maintain equal visual spacing, consistent icon dimensions, and 48dp touch targets.
- Keep playhead time readable.
- Avoid irregular spacing across screen sizes; stay reachable on small phones; support landscape layout.
- Use a responsive layout rather than hardcoded screen coordinates.

---

# PHASE 8: AUTOMATIC CAPTION SYSTEM REPAIR

Current bug: Auto-captioning only works on a hardcoded single video/audio asset. Correct target-resolution logic.

## 8.1 Target selection

Add an explicit transcription source selector:

1. Selected video.
2. All timeline videos.
3. All video audio tracks.
4. Selected audio track.
5. Voiceover track.
6. Music track where speech detection is requested.
7. Entire timeline audio mix.

Do not automatically use the currently selected visual clip when the user explicitly chooses another source.

## 8.2 Caption generation

Pipeline: Audio source resolution -> Audio extraction -> Voice activity detection -> ASR -> Timestamp normalization -> Sentence segmentation -> Word timing where supported -> Subtitle generation -> Timeline insertion.

Support Hindi, English and Hinglish where the installed ASR model supports them.

## 8.3 Multi-video captioning

For multiple videos: process each source independently, map transcript timestamps to timeline positions, respect source trimming and clip offsets, handle repeated clips, avoid duplicate captions, preserve speaker information where available, and skip timeline gaps.

## 8.4 Caption configuration

Provide: Source selector, Language, Auto-detect, Translation target, Word-level captions where supported, Sentence-level fallback, Speaker labels, Punctuation, Filler-word detection, Caption templates, Preview. Generated subtitles must be editable.

---

# PHASE 9: VOICEOVER STUDIO

Add a dedicated live microphone recording workflow alongside existing offline TTS.

Required UI:

- Large record button.
- Recording timer.
- Pause/resume.
- Stop.
- Playback.
- Retake.
- Save.
- Delete.
- Waveform preview.

Request microphone permission only when recording is initiated. Use Android `AudioRecord` or appropriate native recording implementation.

## Voiceover editing

Support: Volume, Pitch shifting (proper duration-preserving pitch-shifting DSP), Playback speed, Fade in, Fade out, Trim, Split, Noise reduction, Equalizer, Compression, Reverb, Voice effects, Channel configuration, Audio normalization.

Support recording while previewing video with configurable monitoring/playback behavior. Keep voiceover independent from original video audio.

---

# PHASE 10: DEDICATED AUDIO DENOISE STUDIO

Add a dedicated Denoise tool and contextual audio controls.

Provide:

1. Automatic noise reduction.
2. Manual noise reduction.
3. Noise profile capture where supported.
4. Voice isolation.
5. Background hum reduction.
6. Hiss reduction.
7. Wind noise reduction.
8. Noise strength.
9. Voice preservation.
10. Preview A/B comparison.

Use efficient local DSP first; optional local AI denoise models via the model marketplace. Never run denoising on the UI thread. Always preserve original audio; store processed audio as a non-destructive effect or derived cache; allow bypass and reset.

---

# PHASE 11: PROFESSIONAL COLOR GRADING STUDIO

Add a dedicated Color tab (separate from basic video properties).

## Basic controls

Exposure, Brightness, Contrast, Saturation, Temperature, Tint, Highlights, Shadows, Whites, Blacks, Vibrance, Sharpness, Vignette, Fade.

## Advanced controls

- **RGB**: Red, Green, Blue, individual channel curves.
- **HSL**: Hue, Saturation, Luminance.
- **Color wheels**: Shadows, Midtones, Highlights.
- **Additional tools**: RGB curves, Luma curve, White balance, Color balance, LUT import, LUT intensity, Custom color palette, Before/after comparison.

## Preset library

Professionally tuned categories: Cinematic, Film, Warm, Cool, Vintage, Moody, Portrait, Travel, Documentary, Product, Night, Black and white, Social media.

Each preset: preview thumbnail, name, short description, adjustable intensity, apply, save as custom preset, reset.

Centralize grading parameters in `ColorGradeSpec`. Use GPU shaders / GPU rendering for real-time preview with equivalent grading operations in final export.

---

# PHASE 12: PROJECT LIBRARY ENHANCEMENT

Upgrade the project browser so each entry displays:

- Project thumbnail.
- Project name.
- Last modified date.
- Duration.
- Resolution.
- Frame rate.
- Number of media assets.
- Project status.

Support: Create project, Rename, Duplicate, Delete, Search, Sort, Filter, Favorite, Resume editing.

## Thumbnail management

Generate thumbnail automatically from a representative frame. Allow the user to: select a frame from timeline, import an image, create a thumbnail from a template, add text/graphics, apply filters, crop, reposition, resize, change typography. Optional AI-assisted thumbnail option (manual workflow must work without any downloaded model). Keep project thumbnail separate from video export thumbnail.

---

# PHASE 13: DEDICATED VIDEO THUMBNAIL STUDIO

Create a thumbnail editing workspace supporting:

- Custom canvas sizes, YouTube thumbnails, Reels covers, Shorts covers, Social media covers, Custom aspect ratio.
- Drag-and-drop direct canvas manipulation.
- Independent editable layers: Image, Text, Backgrounds, Shapes, Stickers, Cutout subjects, Shadows, Outlines, Gradients, Filters, Typography, Templates.
- Optional person detection / background removal via existing media intelligence engine.
- Template previews.

---

# PHASE 14: AUTOMATIC FILLER WORD DETECTION AND REMOVAL [COMPLETED]

Build a dedicated local Filler Removal workflow.

Detect common filler expressions:

- **English**: Um, Uh, Hmm, You know, Like (when used as filler), repeated unnecessary phrases.
- **Hindi**: मतलब, अ..., उम, तो..., वो..., repeated hesitation phrases.
- User-customized filler dictionaries. Distinguish meaningful speech from filler usage.

## Pipeline & Synchronized Editing

1. Select audio source -> Extract audio -> VAD -> Transcribe -> Detect filler candidates -> Inspect word timestamps & surrounding pauses -> Generate removal suggestions -> Preview proposed edits -> Manual accept/reject -> Synchronized timeline cuts -> Smooth audio crossfades & zero-crossing-aware cuts -> Preview final result.
2. Cut/ripple-edit linked video and audio while preserving independent music/voiceover tracks and frame-aware trim points. Never modify original media destructively.
3. Review list: Timestamp, Detected word, Confidence, Suggested action, Preview, Accept, Reject.
4. Modes: Remove filler only, Remove filler + long pauses, Reduce pauses, Manual review only, Undo all changes.

---

# PHASE 15: SOUND LIBRARY AND SOUND EFFECTS [COMPLETED]

Add a dedicated Sound Library supporting built-in bundled sound assets (with documented licenses — no unlicensed copyrighted music) and user-imported local sound files via Android document picker.

Categories: Music, Cinematic, Ambient, Transitions, Impacts, Whooshes, UI sounds, Nature, Human sounds, Background atmosphere.

Each item: Name, Category, Duration, Waveform, Preview, Attribution/license, Add to timeline.

Controls: Search, Category filters, Favorites, Recent, Sort by duration, Preview playback.

---

# PHASE 16: DEDICATED AUDIO CUSTOMIZATION PANEL [COMPLETED]

When selecting a sound or audio clip, open the contextual audio editor with:

Volume, Fade in, Fade out, Speed, Pitch, Pan, Equalizer, Noise reduction, Compression, Reverb, Normalize, Ducking (e.g., auto-duck music under voiceover), Loop, Trim, Split, Replace, Reset, manual volume keyframes, and waveform preview. All effects remain non-destructive until export.

---

# PHASE 17: IMAGE AND MEDIA ASSET STUDIO [COMPLETED]

Treat images as first-class timeline assets supporting:

Import image, preview before import, multiple images, image sequence, duration, crop, scale, rotation, position, opacity, filters, color grading, keyframes, transitions, pan & zoom, Ken Burns animation, background, border, mask, blend mode, local graphics & transparent PNGs.

Media picker with Grid/List view, Search, Sort, Preview, Selection, and explicit Import confirmation (never auto-adding without confirmation).

---

# PHASE 18: UNIFIED NON-DESTRUCTIVE EDITING ARCHITECTURE [COMPLETED]

Unify all editing state under one single-source-of-truth project model (`Project`, `Timeline`, `Track`, `Clip`, `Layer`, `Transform`, `Keyframe`, `Effect`, `AudioEffect`, `ColorGrade`, `Subtitle`, `AssetReference`).

Implement: Command-based editing operations, Undo/Redo, Autosave, Project recovery, Transactional persistence, Edit history, Stable object IDs, Versioned project serialization, Draft state and commit policy (never writing every animation frame/slider pixel to disk).

---

# PHASE 19: PERFORMANCE AND ANIMATION [COMPLETED]

Keep the main thread free with proper coroutine dispatchers and GPU acceleration.

Optimize: Video preview, Timeline thumbnails, Audio waveforms, Keyframe interpolation, Color grading, Audio effects, Subtitle preview, Gesture interactions using lazy timeline rendering, thumbnail/waveform caching, proxy previews, debounced expensive ops, bounded queues, and task cancellation.

Smooth native animations for track expansion, floating toolbar, tab transitions, bottom panels, property selection, keyframe state, asset picker, and preview controls. Meaningful haptics for keyframe add/remove, snap, split, selection, record start/stop, and export complete.

---

# PHASE 20: TESTING AND ACCEPTANCE CRITERIA [IN PROGRESS]

Verify every reported bug and mandatory test suite across:

- Import & explicit selection.
- Automatic linked audio extraction & sync.
- Collapsible/expandable timeline & snapping.
- Keyframes & interpolation persistence.
- Non-destructive transform & filter persistence.
- Multi-source auto-captions (EN/HI/Hinglish).
- Live mic voiceover & pitch shifting.
- Audio denoise A/B, bypass, undo & export.
- Color grading presets, custom presets & persistence.
- Synchronized filler word removal & undo.
- Project library & thumbnail management.
- End-to-end export validation (resolution, FPS, audio, effects, subtitles, keyframes, color grading, untouched source assets).

Generate:

- `docs/editor-remediation-report.md`
- `docs/interaction-test-report.md`
- `docs/performance-report.md`
- `docs/export-validation-report.md`

---

# FINAL REQUIREMENTS

- Do not mark a feature complete just because its UI exists.
- Every button, slider, keyframe, linked audio track, subtitle, denoise effect, color preset, filler cut, and export must perform its real operation and persist cleanly.
- Keep original assets untouched.
- Implement incrementally, compile after every major phase, and report completion status honestly with any unresolved issues clearly identified.

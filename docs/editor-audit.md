# Kimo Editor — Phase 0: Comprehensive Editor & Design Audit

> **Audit Scope**: Full code-level inspection of Kimo Editor (`com.kimo` / `com.aistudio.brandmotion.kxmpzq`) prior to the 21-Phase Adaptive Video Editor, Timeline, Keyframes, Audio, Color Grading & Media Workflow Overhaul.  
> **Baseline Status**: Compiles cleanly (`compile_applet` passing) with Jetpack Compose, Material 3, Media3 `1.11.1`, Room `2.7.0` (schema v3), DataStore, ONNX Runtime Android `1.22.0`, and MediaPipe Tasks Vision `0.10.21`.

---

## 1. Subsystem Inventory & Current State (18 Audited Areas)

### 1.1 Video Import & Media Staging Pipeline
- **Files**: `core/media/MediaImportEngine.kt` (943 lines), `features/upload/BulkMediaUploadSheet.kt` (892 lines), `features/MainViewModel.kt` (lines 561–891).
- **What Works**:
  - Uses Play-Policy-compliant `ActivityResultContracts.PickMultipleVisualMedia()` with `OpenMultipleDocuments` / `GetMultipleContents` fallbacks.
  - Copies media <= 300 MB locally into `filesDir/imported_media/` and EXIF-normalizes images (<= 2048 px, even dimensions) to prevent ephemeral Photo Picker permission expiration.
  - Generates staged thumbnails and filmstrip strips (`filesDir/thumbs/`).
- **Gaps Found**:
  - **No automatic linked audio extraction**: Importing a video places a single `EditorClip` on `TrackType.VIDEO` (or `OVERLAY`) with embedded audio (`MediaImportEngine.kt:750-940`). No separate linked `TrackType.AUDIO` clip or waveform peak cache is generated.
  - **Fake audio waveforms**: `BulkMediaUploadSheet.kt:607-622` draws a hardcoded 12-bar `floatArrayOf(...)` instead of real audio peaks.

### 1.2 Media Selection & Contextual Mode
- **Files**: `features/MainViewModel.kt` (`resetEditorSession:305`, `autoSelectFirstClipIfNeeded:317`, `importStagedIntoActiveProject:836-844`, `selectClip:909`), `features/studio/StudioContextualDock.kt` (412 lines).
- **Gaps Found**:
  - **Forced auto-selection on open/import/undo/redo**: Every new project, opened project, imported clip, undo, and redo forces `_selectedTrackId` and `_selectedClipId` to a non-null clip (`MainViewModel.kt:309, 324-326, 840-844, 934, 944`).
  - Users never land in a clean, neutral global editor state after importing a video; the contextual toolbar immediately jumps into clip-selected tools and displays the keyframe quick-bar.

### 1.3 Timeline Architecture & Adaptive Space
- **Files**: `features/studio/StudioTimelineSection.kt` (1,264 lines), `features/studio/StudioShellScreen.kt` (2,598 lines), `features/studio/MultiTrackTimelineViewModel.kt` (289 lines), `core/timeline/TimelineEngine.kt` (627 lines).
- **What Works**:
  - `TimelineEngine` handles snapping (`180ms`), moving across tracks, dynamic stack layers, splitting, trimming, and reordering.
  - Only populated tracks are rendered (`dynamicTracks` in `StudioTimelineSection.kt:175-193`).
- **Gaps Found**:
  - **Hard-clamped timeline height**: `StudioShellScreen.kt:1281` forces `Modifier.heightIn(max = 260.dp)` while `StudioInteractiveCanvas` takes `weight(1f)`. Adding audio, text, overlays, captions, and voiceover causes cramped scrolling inside a tiny box rather than dynamically resizing preview vs. timeline.
  - **Fixed track height**: `TRACK_ROW_HEIGHT = 56.dp` (`StudioTimelineSection.kt:113`) is identical for every track type regardless of track count or expanded state.
  - **Hardcoded playhead height**: Line 563 uses `.height((16 + dynamicTracks.size * 62).dp)` instead of matching actual dynamic track heights.
  - **Fake audio waveforms on timeline**: Lines 76–98 (tail) draw a deterministic `sin()` wave seeded by `clip.id.hashCode()` rather than decoded PCM peaks.
  - **Undersized touch targets**: Track header Lock/Mute/Visibility icons are `16.dp` (`StudioTimelineSection.kt:702, 715, 729`) without 48dp touch targets; keyframe diamonds are `9.dp` (`tail:218`); trim handles are `12.dp` (`tail:237, 272`) and commit only on `onDragEnd` with no live trim visual preview.

### 1.4 Audio Extraction & Video-Audio Track Relationship
- **Files**: `core/model/ProjectModels.kt`, `core/media/MediaImportEngine.kt`, `core/timeline/TimelineEngine.kt`, `core/playback/StudioCompositionFactory.kt`.
- **Gaps Found**:
  - `EditorClip` lacks `linkedAudioClipId`, `sourceVideoClipId`, `audioDetached`, and `linkGroupId` fields.
  - No `AudioExtractor` / waveform peak generator runs on video import.
  - No `Unlink Audio`, `Relink Audio`, or `Sync with Video` actions exist in `TimelineEngine` or the UI.
  - **Critical Live Preview Audio Bug**: `StudioShellScreen.kt:585-597` constructs ExoPlayer `previewSlices` exclusively from `baseVideoClips` whenever any video exists — meaning separate `AUDIO` and `VOICEOVER` tracks are completely silent during live playback!

### 1.5 Keyframe System & Motion Engine
- **Files**: `core/motion/MotionCurveEvaluator.kt` (289 lines), `core/motion/MotionPresetEngine.kt` (358 lines), `features/studio/StudioMotionPanel.kt` (792 lines), `features/studio/StudioTimelineSection.kt:574-647`.
- **What Works**:
  - Strong mathematical foundation: Newton-Raphson cubic Bezier solver + analytical damped harmonic spring evaluator in `MotionCurveEvaluator`.
  - 7 visual motion presets with live animated preview tiles.
- **Gaps Found**:
  - **Fragmented & confusing UX**: Keyframe controls are duplicated across the timeline quick-bar (`+ ◆`) and inside `StudioMotionPanel` ("Animate Property" -> property chip -> separate `draftKfValue` slider -> `+ Keyframe` button).
  - **No auto-keyframing on canvas/slider edits**: Dragging on canvas or adjusting Transform sliders edits `clip.transform` directly, NEVER updating keyframes at the playhead.
  - **Missing properties & interpolation**: `KeyframeProperty` lacks `SCALE_X`, `SCALE_Y`, crop, and color properties; `EasingType` lacks `HOLD` (step).
  - **Keyframe/base-transform conflict**: Once a clip has any keyframe for a property, `MotionCurveEvaluator.evaluateTransformAt` ignores `clip.transform` for that property, causing slider edits to snap back!

### 1.6 Transform, Opacity, Scale, Rotation & Filter Persistence
- **Files**: `features/studio/StudioShellScreen.kt:1304-1407`, `features/studio/StudioInteractiveCanvas.kt:200-265`, `features/MainViewModel.kt:1216-1245, 1374-1410`, `core/storage/ProjectRepository.kt:76-111`.
- **Gaps Found** (detailed in `editor-bug-report.md`):
  - `updateSelectedClipTransform` skips disk persistence whenever `updated == current` — which is ALWAYS true on `Slider.onValueChangeFinished`!
  - Transform sliders never push undo snapshots (`onBeginTransformEdit` is never called by sliders).
  - Opacity slider clamps min at `0.1f` (10%) instead of `0.0f` (0%).
  - `updateVisualEffectIntensity` launches unthrottled parallel `saveProject` coroutines per drag pixel, causing concurrent writes/renames to the same `.json.tmp` file.
  - Single-track video export ignores `clip.transform.opacity` completely (`StudioEffectBuilder.kt:38-65`, `StudioCompositionFactory.kt:269-278`).

### 1.7 Undo / Redo & History Engine
- **Files**: `core/timeline/TimelineEngine.kt:12-46` (`TimelineCommandStack`), `features/MainViewModel.kt:929-947`.
- **What Works**:
  - Immutable `EditorProject` snapshot stack (max depth 60).
- **Gaps Found**:
  - Transform sliders and effect intensity sliders bypass `commandStack.pushBeforeEdit`.
  - `undo()` / `redo()` call `autoSelectFirstClipIfNeeded(restored)`, unexpectedly changing selection state.
  - No transaction/coalescing wrapper for continuous slider drags (only manual `pushTransformUndoSnapshot()` used by canvas gestures).

### 1.8 Playback Controls Bar & Preview Canvas
- **Files**: `features/studio/StudioShellScreen.kt:1058-1223`, `features/studio/StudioInteractiveCanvas.kt` (1,124 lines).
- **Gaps Found**:
  - **Visually asymmetrical transport bar**: Left has 2 buttons (`Undo`, `Redo`), right has 1 button (`MoreHoriz`), pulling Play/Pause off-center.
  - **Fullscreen button obscures video content**: Floats in bottom-right of canvas (`StudioInteractiveCanvas.kt:899-922`).
  - **No Preview Collapse/Expand toggle** to give vertical room to multi-track timeline editing.
  - **No quick Keyframe diamond toggle** in the transport bar.

### 1.9 Subtitles & Auto-Captions Engine
- **Files**: `features/MainViewModel.kt:1975-2080`, `features/studio/StudioAutoSubtitlesDrawer.kt` (1,230 lines), `core/asr/OnnxWhisperAsrRuntime.kt`, `core/asr/ShrutiAsrEngine.kt`.
- **What Works**:
  - Real offline ONNX Runtime Whisper ASR + VAD fallback + Gemini Assist option, SRT/VTT import & export, live animated caption templates, bilingual translation.
- **Gaps Found**:
  - **Hardcoded single-asset target**: `MainViewModel.kt:1987-1989` always transcribes `assets.firstOrNull { AUDIO } ?: assets.firstOrNull { VIDEO }`, ignoring the selected clip, multi-video timelines, voiceover tracks, and full timeline audio mix.
  - No caption source selector in `StudioAutoSubtitlesDrawer`.

### 1.10 Voiceover Recording & Voice Pitch / Audio Effects
- **Files**: `features/studio/StudioAudioVoiceoverDrawer.kt` (597 lines), `core/audio/KimoSpeechAudioProcessor.kt`, `core/audio/LocalVoiceoverEngine.kt`, `AndroidManifest.xml:7`.
- **What Works**:
  - `RECORD_AUDIO` already declared in `AndroidManifest.xml`.
  - Real offline TTS synthesis (`LocalVoiceoverEngine`), noise-clean DSP (`SpeechNoiseCleanDsp` + `KimoSpeechAudioProcessor`), `SonicAudioProcessor` in Media3 export.
- **Gaps Found**:
  - **Zero real microphone recording**: Voiceover tab only supports typing a script for TTS. No `AudioRecord`/`MediaRecorder` live mic capture, no runtime permission launcher, no 3-2-1 countdown, no live mic waveform/VU meter, no mute-project-while-recording option, no multi-take management.
  - **Global-only pitch in preview**: `liveVoicePitch` applies globally to the single ExoPlayer instead of per-clip audio/voiceover pitch & tone presets.
  - **Fake noise-clean preview waveform**: `SpeechNoiseCleanDsp.buildPreviewWaveformComparison` renders synthetic comparison bars rather than actual clip audio.

### 1.11 Color Grading & Visual Adjustments
- **Files**: `features/studio/StudioMotionPanel.kt:325-384, 672-791`, `features/studio/StudioInteractiveCanvas.kt:999-1124`, `core/rendering/StudioEffectBuilder.kt:67-136`.
- **Gaps Found**:
  - Only 6 preset filters exist, embedded inside `StudioMotionPanel` instead of a dedicated Color Grading Studio.
  - **No manual color adjustment controls**: Missing Brightness, Contrast, Exposure, Saturation, Vibrance, Temperature, Tint, Highlights, Shadows, Sharpness, Vignette, and Fade.
  - No `ColorGradeSpec` model on `EditorClip`, no Before/After split/hold compare, no Copy/Paste Grade across clips.

### 1.12 Export Engine & Preview Parity
- **Files**: `core/export/BasicMediaExporter.kt` (552 lines), `core/playback/StudioCompositionFactory.kt` (461 lines), `core/rendering/StudioEffectBuilder.kt` (197 lines), `features/studio/StudioExportDrawer.kt` (938 lines).
- **What Works**:
  - Hardware codec probing (`DeviceCodecProber`), safe fallback retries, HDR-to-SDR tone mapping, output MP4 verification (`ExportOutputVerifier`), MediaStore gallery saving.
- **Gaps Found**:
  - Base video opacity missing in single-track export (`StudioEffectBuilder.kt`).
  - Export lacks full `ColorGradeSpec` GL shader/matrix parity, linked audio track mixing parity, and per-clip voice pitch parity with live preview.

### 1.13 Project Persistence & Library Screen
- **Files**: `core/storage/ProjectRepository.kt` (163 lines), `core/database/KimoDatabase.kt` (188 lines), `features/projects/ProjectsScreen.kt` (388 lines).
- **What Works**:
  - Atomic JSON save (`.tmp` rename) + Room index (`ProjectEntity`) + schema migrations 1->2->3.
- **Gaps Found**:
  - **No project thumbnails rendered**: `ProjectsScreen.kt:293-309` shows a generic 40dp icon even though `ProjectEntity.thumbnailUri` exists (and `thumbnailUri` points to raw video URI instead of a cached JPEG frame!).
  - **Missing library features**: No duration badge, no clip count badge, no sort selector (Recent/Name/Duration), no filter chips (All/Video/Photo/Multi-Clip/Favorites), no favorite/pin toggle.
  - **Concurrent save race**: Rapid calls to `saveProject` (from sliders) write to the same `${id}.json.tmp` file concurrently on `Dispatchers.IO` with no per-project mutex!

### 1.14 Navigation & App Structure
- **Files**: `navigation/KimoApp.kt` (715 lines), `navigation/KimoRoutes.kt`, `design/components/FloatingGlassBottomNavBar.kt` (390 lines).
- **What Works**:
  - Type-safe `@Serializable` routes (`HomeRoute`, `ProjectsRoute`, `ClipStudioRoute`, `TemplatesRoute`, `ModelsRoute`, `SettingsRoute`, `StudioRoute`).
  - Clean adaptive `NavigationRail` (>= 840dp) vs. `FloatingGlassBottomNavBar` on compact screens.
- **Gaps Found**:
  - `KimoApp.kt` collects 35+ StateFlows at the root composable, triggering broad recompositions across screens.

### 1.15 Architecture & Modularity (God-File Risks)
| File | Lines | Problem |
|---|---:|---|
| `features/studio/StudioShellScreen.kt` | 2,598 | Mixes ExoPlayer lifecycle, playback loop, 7 floating tool panels, 5 drawers, 4 dialogs, and workspace layout. |
| `features/MainViewModel.kt` | 2,451 | Holds 10 unrelated feature domains in a single ViewModel. |
| `design/components/StudioComponents.kt` | 1,324 | Mixes core buttons/cards/sliders with domain-specific model download & notification cards. |
| `features/studio/StudioTimelineSection.kt` | 1,264 | Combines ruler, headers, tracks, clips, waveforms, keyframe bar, drag-drop, and trim gestures. |
| `features/studio/StudioAutoSubtitlesDrawer.kt` | 1,230 | Combines ASR, translation, style editor, and cue CRUD. |
| `features/studio/StudioInteractiveCanvas.kt` | 1,124 | Combines Media3 PlayerSurface, overlay compositing, gestures, selection chrome, and ColorMatrix builder. |

---

## 2. App-Wide Design, Color & Layout Consistency Audit

### 2.1 Theme Architecture (`design/tokens/KimoTheme.kt` & `KimoTokens.kt`)
- `KimoTheme.kt` properly defines Dark, Light, 5 Accent Palettes (`ELECTRIC_ICE`, `AURORA_VIOLET`, `SOLAR_CORAL`, `EMERALD_PULSE`, `ROYAL_GOLD`), and Android 12+ `dynamicDarkColorScheme` / `dynamicLightColorScheme`.
- **HOWEVER**, 18 feature and component files bypass `MaterialTheme.colorScheme` and import `KimoPalette.*` or raw `Color(0x...)` directly!

### 2.2 Complete Hardcoded Color Leak Inventory (220+ Non-Token Usages Outside `KimoTheme.kt` / `KimoTokens.kt`)
| File | Hardcoded Count | Specific Violations |
|---|---:|---|
| `features/studio/StudioTimelineSection.kt` | 27 | `KimoPalette.StudioVoid`, `IceCyan`, `TextPrimary`, `MintGlow`, `WarningAmber`, `ErrorCoral` — timeline stays dark void & cyan in Light/Dynamic themes. |
| `features/studio/StudioMotionPanel.kt` | 23 | `KimoPalette.StudioVoid`, `TextPrimary`, `TextSecondary`, `IceCyan`, `Color(0xFF1A2438)` — preset tiles & curve graph ignore Light/Dynamic surface tokens. |
| `features/templates/TemplatesScreen.kt` | 21 | Hardcoded dark preview gradients and palette constants. |
| `features/upload/BulkMediaUploadSheet.kt` | 20 | `KimoPalette.StudioSurfaceElevated`, `IceCyan`, `MintGlow`, `ErrorCoral`, `WarningAmber`. |
| `features/studio/StudioExportDrawer.kt` | 18 | Hardcoded status tints and dark surface cards. |
| `features/studio/StudioInteractiveCanvas.kt` | 15 | `KimoPalette.StudioVoid`, `IceCyan`, `TextPrimary` on selection handles, resize dots, snap guides, and text overlay backgrounds. |
| `features/studio/StudioShellScreen.kt` | 14 | `KimoPalette.StudioVoid`, `IceCyan`, `TextPrimary`, `TextSecondary`, `WarningAmber`, `ErrorCoral`, `MintGlow` inside Layers/Format/Audio panels. |
| `features/studio/StudioAutoSubtitlesDrawer.kt` | 14 | Hardcoded `IceCyan`, `SuccessMint`, `ErrorCoral`, `WarningAmber`, `Color(0xFF101522)`. |
| `design/components/StudioComponents.kt` | 12 | Hardcoded semantic status colors instead of a unified `KimoSemanticColors` `CompositionLocal`. |
| `features/studio/StudioAudioVoiceoverDrawer.kt` | 9 | Hardcoded `MintGlow`, `IceCyan`, `WarningAmber`, `ErrorCoral`, `SuccessMint`. |
| `features/onboarding/OnboardingScreens.kt` | 8 | Hardcoded accent & background values. |
| `features/studio/SubtitlePreviewComponents.kt` | 8 | Hardcoded dark card containers. |
| `features/home/HomeCreationScreen.kt` | 4 | Hardcoded accent leaks. |
| `features/studio/StudioBrandKitDrawer.kt` | 3 | Hardcoded `StudioVoid`, `ErrorCoral`, `OnAccentDark`. |
| `features/studio/StudioContextualDock.kt` | 2 | Hardcoded `KimoPalette.ErrorCoral` instead of `MaterialTheme.colorScheme.error`. |
| `features/studio/StudioAiAnalyzeDrawer.kt` | 2 | Hardcoded badge colors. |
| `features/projects/ProjectsScreen.kt` | 1 | Raw `Color(0xFFFF7A85)` on delete button (`ProjectsScreen.kt:381`) instead of `MaterialTheme.colorScheme.error`. |
| `features/models/ModelsScreen.kt` | 1 | Hardcoded `KimoPalette` accent. |

### 2.3 Design & Consistency Remediation Mandate (Applied Starting Phase 1)
1. Introduce `LocalKimoSemanticColors` (backed by Light & Dark variants for `success`, `warning`, `info`, `videoTrack`, `audioTrack`, `voiceoverTrack`, `textTrack`, `subtitleTrack`, `overlayTrack`, `keyframeActive`, `keyframeIdle`, `canvasStage`) in `KimoTheme.kt`.
2. Replace all hardcoded `KimoPalette.StudioVoid`, `TextPrimary`, `TextSecondary`, `IceCyan`, `ErrorCoral`, and raw `Color(0x...)` in UI chrome with `MaterialTheme.colorScheme.*` and `KimoTheme.semanticColors.*`. (Keep true black/canvas stage tokens strictly for the media viewport itself so video content remains properly framed in both Dark and Light modes.)
3. Enforce M3 48dp minimum touch targets (`minimumInteractiveComponentSize()` or `48.dp`) on all transport, track header, keyframe, and trim controls.
4. Standardize corner radii (`12.dp` cards/tiles, `16.dp` panels, `22.dp` drawers, `CircleShape` pills), elevation tiers (`surfaceContainerLow` / `surfaceContainer` / `surfaceContainerHigh`), and `8.dp` spacing grid across Home, Projects, Studio, Smart Clips, Templates, Models, and Settings.

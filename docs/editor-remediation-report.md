# Kimo Editor — Remediation Report (Phases 0–20)

All 13 verified defects from `docs/editor-bug-report.md` and every phase of `plan.md` (Phases 0–20) have been remediated and verified in code.

## Resolved Defects

| ID | Issue | Root Cause | Implemented Fix | Primary Files |
|---|---|---|---|---|
| BUG-01 | Opacity/Scale/Rotation reset to 100% | `updated == current` skipped disk save on slider finish; keyframes overrode base transform; single-video export dropped opacity | Draft/commit separation with coalesced debounced save + forced commit on release; unified keyframe-aware property update; Media3 export alpha scaling; 0–100% opacity range | `MainViewModel.kt`, `StudioShellScreen.kt`, `StudioEffectBuilder.kt`, `StudioCompositionFactory.kt` |
| BUG-02 | Filter drag file race & missing undo | Unsynchronized concurrent `.tmp` writes; no undo snapshot | Per-project `Mutex` in `ProjectRepository`; coalesced undo snapshots (`650ms` window) | `ProjectRepository.kt`, `MainViewModel.kt` |
| BUG-03 | Unwanted auto-selection on import/open/undo | `autoSelectFirstClipIfNeeded` forced selection | Selection defaults to `null`; explicit Media Library selection; selection preserved or cleared on undo/redo | `MainViewModel.kt`, `StudioMediaLibrarySheet.kt` |
| BUG-04 | Auxiliary audio/voiceover silent in preview | Single `ExoPlayer` fed only base video | Synchronized secondary audio + voiceover players synced to `playheadUs` with track mute/volume/ducking/pitch | `StudioShellScreen.kt` |
| BUG-05 | No linked extracted audio track | No audio extraction or clip linking fields | `AudioExtractionManager` + `EditorClip` (`linkedAudioClipId`, `sourceVideoClipId`, `audioDetached`, `offsetMs`) + real PCM waveforms + detach/relink | `AudioExtractionManager.kt`, `TimelineEngine.kt`, `ProjectModels.kt` |
| BUG-06 | Asymmetric transport bar & covered fullscreen | `SpaceBetween` layout + floating overlay button | Centered 3-zone `StudioTransportBar` with dedicated Fullscreen, Edit History, Undo/Redo, and Keyframe actions | `StudioWorkspaceComponents.kt` |
| BUG-07 | Non-adaptive timeline & small touch targets | Fixed `260.dp` cap & `56.dp` rows | Collapsible/expandable track heights with spring animation, track pinning, and 48dp touch targets | `StudioTimelineSection.kt` |
| BUG-08 | Complex keyframing | Isolated local slider state | One-tap keyframe toggle, live canvas binding, copy/paste/reset, prev/next navigation, 6 easing curves (`LINEAR`, `EASE_IN`, `EASE_OUT`, `EASE_IN_OUT`, `CUBIC_BEZIER`, `HOLD`, `SPRING`) | `MotionCurveEvaluator.kt`, `StudioMotionPanel.kt`, `StudioTimelineSection.kt` |
| BUG-09 | Auto-captions ignored target source | Hardcoded first asset lookup | Explicit `CaptionSourceTarget` (`SELECTED_CLIP`, `ALL_VIDEOS`, `VOICEOVER_TRACK`, `AUDIO_TRACK`, `FULL_TIMELINE_AUDIO`) + EN/HI/Hinglish support | `MainViewModel.kt`, `LocalShrutiAsrEngine.kt`, `LocalOfflineSubtitleTranslator.kt` |
| BUG-10 | No mic voiceover recording / pitch DSP | TTS-only drawer | `VoiceoverRecorderEngine` (`AudioRecord` -> WAV + live RMS) + duration-preserving pitch/speed (`SonicAudioProcessor`) + DeepFilterNet 48kHz mono cleanup chain | `VoiceoverRecorderEngine.kt`, `DeepFilterAudioProcessor.kt`, `StudioAudioVoiceoverDrawer.kt` |
| BUG-11 | Missing Color Grading Studio | Buried 6-filter list | `ColorGradeSpec` + `ColorGradingEngine` (13 preset categories, RGB/HSL/wheels, `.cube` LUT import, custom presets, A/B compare) | `ColorGradingEngine.kt`, `StudioColorGradingPanel.kt` |
| BUG-12 | Bare Project Library | Generic circle placeholder | Auto-extracted representative frame thumbnails, custom Thumbnail Studio, separate export thumbnail, search/sort/filter/favorite | `ProjectsScreen.kt`, `ThumbnailStudioScreen.kt`, `ProjectRepository.kt` |
| BUG-13 | Theme/color token inconsistency | Hardcoded hex colors | Semantic `MaterialTheme.colorScheme` + `KimoDesign.colors` tokens across Light/Dark/Dynamic themes | `KimoTheme.kt`, `KimoTokens.kt` |

## Additional Completed Capabilities (Phases 14–19)
- **Phase 14**: Offline EN/HI/Hinglish `FillerWordDetector` + synchronized frame-aware `FillerCutEngine` ripple edits preserving independent music/voiceover tracks + full Undo.
- **Phase 15–16**: `SoundLibraryCatalog` (10 categories, CC0 offline WAV synthesis, local import) + full contextual audio editor (volume, fades, speed, pitch, pan, 3-band EQ, denoise, compression, reverb, normalize, auto-ducking, loop, volume keyframes).
- **Phase 17**: First-class Image Studio (`ImageMaskShape`, border, background, blend tint, duration, `KenBurnsPreset`) + offline transparent RGBA PNG `LocalStickerGraphicPack`.
- **Phase 18**: Unified non-destructive schema v2 (`EditorProject.CURRENT_SCHEMA_VERSION = 2`), schema migration (`migrateIfNeeded`), atomic crash recovery (`ProjectRecoveryManager`), labeled command history (`EditHistoryEntry`, `StudioEditHistoryDialog`, `StudioRecoveryDraftDialog`).
- **Phase 19**: Bounded `LruCache` caches for thumbnails (48) and waveforms (64), cancellable IO jobs, spring track animations, and tactile `KimoHaptics` across keyframe, snap, record, and export actions.

# MASTER AGENTIC UPDATE MISSION
# OFFLINE AI CLIP INTELLIGENCE + MULTI-VIDEO ANALYSIS + MODEL MARKETPLACE

## ROLE

Act as a Principal Android Architect, Kotlin Multiplatform/Native Engineer, Computer Vision Engineer, ML Engineer, Video Processing Engineer, UX Architect and QA Automation Lead.

Your mission is to UPDATE the existing Android application (**Kimo Editor**, `com.kimo` / `com.aistudio.brandmotion.kxmpzq`) into a professional, fully offline-capable AI Video Intelligence and Motion Editing Studio.

This is an enhancement of an existing application, NOT a replacement project.

The application must use Kotlin, Jetpack Compose and native Android architecture.

Do not create a separate web application, Python server, cloud backend or mandatory online AI dependency.

All media analysis, clip detection, subtitle generation, timeline operations and rendering must work locally after required runtime components and model files have been installed.

AI should be optional for most operations. Use deterministic algorithms wherever possible.

---

## PRESERVED EXISTING APPLICATION BASELINE (M0–M12 COMPLETED)

Before executing Phase 0+, preserve and build upon the verified existing codebase:

- **App Identity & Build**: `namespace = "com.kimo"`, `applicationId = "com.aistudio.brandmotion.kxmpzq"`, `minSdk = 24`, `targetSdk = 36`, `compileSdk = 36.1`, `arm64-v8a` ABI filter, Jetpack Compose + Material 3 + Media3 `1.11.1` + Room `2.7.0` + DataStore + KSP + Kotlin `2.4.21`.
- **Completed Baseline Features (M0–M12)**:
  - **Persistence & Settings**: `KimoDatabase` (Room entities/DAOs for projects, models, AI cache), `SettingsDataStore`, `ProjectRepository`, `ModelRegistryRepository`, `BrandKitRepository`.
  - **Media Import & Playback**: `MediaImportEngine`, zero-permission Photo Picker & SAF `OpenMultipleDocuments` / `OpenDocumentTree`, `BulkMediaUploadSheet`, `StudioCompositionFactory`, `ExoPlayer` + `PlayerSurface` preview.
  - **Multi-Track Studio & Motion**: `StudioShellScreen`, `StudioInteractiveCanvas` (with Fullscreen Cinema Preview), `StudioTimelineSection`, `MultiTrackTimelineViewModel`, `TimelineEngine`, `TimelineCommandStack` (60-step undo/redo), `MotionCurveEvaluator`, `MotionPresetEngine`, `StudioEffectBuilder`.
  - **Subtitles & Translation**: `AudioPcmExtractor`, `ShrutiAsrEngine` (zero fake caption fallback), `SubtitleTranslationEngine`, `SubtitleStyleEngine` (classic & creator templates with live animated previews), `SubtitleBurnInOverlay`, `StudioAutoSubtitlesDrawer`, `SubtitlePreviewComponents`.
  - **Audio DSP & Offline TTS**: 5-stage `SpeechNoiseCleanDsp`, `KimoSpeechAudioProcessor` (`PCM_16BIT` + `PCM_FLOAT` + Voice Character EQ), live `PlaybackParameters` pitch/speed, `OfflineTtsVoiceoverEngine`, `StudioAudioVoiceoverDrawer`.
  - **Export & CI**: `DeviceCodecProber`, `BasicMediaExporter` (Media3 `Transformer` + `DefaultEncoderFactory` + bitrate/codec controls + animated live preview), `ExportOutputVerifier`, `.github/workflows/build.yaml`.
  - **On-Demand Model Packs & Navigation**: `ModelDownloadManager`, `ModelsScreen`, `OnDemandModelDownloadSheet`, compact frosted dynamic-color `FloatingGlassBottomNavBar` (`Create`, `Projects`, circular `More` drawer for `Templates`, `AI Models`, `Settings`) + tablet `NavigationRail`.

---

# PHASE 0: REPOSITORY AUDIT AND EXISTING APP PRESERVATION

Before modifying anything:

1. Inspect the complete existing repository.
2. Identify the current application architecture.
3. Identify existing screens, navigation, ViewModels, repositories, services, database and media-processing components.
4. Identify existing AI integrations and downloaded models.
5. Inspect existing video editor, timeline, subtitle engine and renderer.
6. Identify existing dependencies, minimum Android SDK and supported ABIs.
7. Identify performance bottlenecks.
8. Identify duplicate functionality.
9. Identify existing tests.
10. Generate a dependency and integration report.

Do not blindly replace existing working functionality.

Create:

- `docs/architecture-current.md`
- `docs/repository-audit.md`
- `docs/integration-matrix.md`
- `docs/licensing-register.md`
- `docs/implementation-roadmap.md`

Use existing naming conventions where reasonable.

All source code must remain strongly typed. No unnecessary `Any`, unchecked casts, duplicated business logic or god classes.

Keep files reasonably small, ideally under 250 lines where practical.

---

# PHASE 1: REFERENCE REPOSITORY ANALYSIS

Inspect these repositories and their actual source code, not only their README files:

1. `https://github.com/haziqahmedqasmi/PeakCut`
2. `https://github.com/ClipsAI/clipsai`
3. `https://github.com/mutonby/openshorts`
4. `https://github.com/OpenMontageInc/OpenMontage`
5. `https://github.com/FujiwaraChoki/supoclip`

For every repository:

- Inspect the directory tree.
- Inspect its processing pipeline.
- Inspect its important algorithms.
- Identify reusable algorithms and architectural patterns.
- Identify dependencies that are unsuitable for Android.
- Identify model requirements.
- Identify rendering implementation.
- Identify license restrictions.
- Record source file paths and relevant functions.
- Identify what must be rewritten in Kotlin.
- Identify suitable native replacements.

Create:

- `docs/reference-repository-analysis.md`

IMPORTANT LICENSE RULES:

- Preserve MIT copyright and license notices.
- Do not copy SupoClip covered source into a commercial distribution without permission.
- Verify OpenMontage's applicable license before copying or adapting its source.
- Verify model licenses independently from repository licenses.
- Maintain third-party notices and attribution.
- Do not bundle incompatible dependencies.

Do not clone and merge entire Python applications into Android.

Extract algorithms, translate compatible logic and implement native adapters.

---

# PHASE 2: CLEAN ARCHITECTURE

Implement a modular architecture (layered cleanly within Gradle/package boundaries while preserving all existing working `com.kimo` entry points):

```text
app/
core/
  common/
  database/
  filesystem/
  permissions/
  dispatchers/
  logging/
  media/
  model-runtime/
  model-manager/
  resource-manager/
  design-system/
  navigation/

domain/
  model/
  media/
  analysis/
  transcription/
  clipping/
  ranking/
  timeline/
  rendering/
  subtitles/
  projects/

data/
  local/
  database/
  repositories/
  model-catalog/
  model-download/

feature/
  home/
  media-import/
  clip-studio/
  multi-video-analysis/
  clip-results/
  timeline-editor/
  subtitle-studio/
  model-marketplace/
  project-library/
  export/
  settings/

engine/
  media-probe/
  audio-analysis/
  scene-detection/
  vision/
  object-detection/
  face-tracking/
  segmentation/
  transcription/
  semantic-analysis/
  clip-ranking/
  auto-reframe/
  motion/
  rendering/
```

Each module/layer must expose typed interfaces.

Use dependency inversion.

The domain layer must not depend directly on Android UI, MediaCodec, FFmpeg or specific model providers.

Use repository interfaces and injectable implementations.

---

# PHASE 3: MULTI-VIDEO IMPORT STUDIO

Create a new AI Clip Studio entry point.

Support:

- Single video import.
- Multiple video import.
- Multi-selection through Android Photo Picker or Storage Access Framework.
- Import from supported local storage locations.
- Add videos to an existing session.
- Remove selected videos.
- Reorder videos.
- Duplicate import detection.
- Import progress.
- Thumbnail extraction.
- Video metadata inspection.
- Audio track detection.
- Missing codec handling.
- Permission persistence where supported.

Use content URIs rather than assuming arbitrary filesystem paths.

Create a persistent `MediaAsset` / Clip Studio asset entity:

- `id`
- `uri`
- `displayName`
- `mimeType`
- `fileSize`
- `durationMs`
- `width`
- `height`
- `frameRate`
- `videoCodec`
- `audioCodec`
- `audioAvailable`
- `importTimestamp`
- `analysisStatus`
- `thumbnailReference`
- `checksum`

A session must contain multiple `MediaAsset` records.

Do not load complete video files into memory.

Use streaming and bounded buffers.

---

# PHASE 4: LOCAL MEDIA INTELLIGENCE ENGINE

Implement a multi-stage analysis pipeline.

## 4.1 Media probing

Extract:

- Duration.
- Resolution.
- Frame rate.
- Codec.
- Audio streams.
- Rotation metadata.
- Aspect ratio.
- Bitrate.
- Variable frame rate information.
- File integrity.

Use Android `MediaExtractor`, `MediaMetadataRetriever` and appropriate Media3 APIs.

## 4.2 Scene detection

Implement:

- Histogram difference.
- Frame similarity.
- Abrupt cut detection.
- Gradual transition detection.
- Shot boundary detection.
- Scene grouping.

Use sampled frames and adaptive sampling intervals.

Avoid decoding every frame during initial analysis.

Provide an optional detailed analysis mode.

## 4.3 Audio analysis

Implement:

- RMS loudness.
- Peak levels.
- Silence detection.
- Speech activity.
- Voice activity detection.
- Audio clipping.
- Background noise estimation.
- Music and speech separation where supported.
- Audio energy changes.
- Pause detection.

Use local DSP and VAD algorithms.

AI should not be required for basic audio analysis.

## 4.4 Speech and transcript analysis

Integrate existing Shruti and other installed ASR providers through a common interface.

Support:

- Timestamped transcription.
- Word-level timestamps where supported.
- Sentence segmentation.
- Language detection.
- Speaker diarization where supported.
- Hinglish.
- Hindi and English.
- Downloadable language packs.

Do not invent word-level timing when the model only provides sentence-level timestamps.

## 4.5 Computer vision

Implement mobile-compatible analysis for:

- Person detection.
- Face detection.
- Object detection.
- Face tracking.
- Person tracking.
- Subject position.
- Subject visibility.
- Object movement.
- Camera motion estimation.
- Foreground segmentation.
- Background separation.
- Image sharpness.
- Exposure.
- Contrast.
- Composition.
- Motion intensity.

Prefer:

- MediaPipe Tasks / LiteRT.
- Google ML Kit where appropriate.
- OpenCV.
- ONNX Runtime Mobile where supported.
- Existing Mirage integration.
- Existing model adapters.

Do not automatically run every model.

Use task-specific model routing.

## 4.6 Temporal tracking

Do not independently detect objects in isolated frames and treat them as separate people.

Implement temporal association:

- Detection IDs.
- Track IDs.
- Bounding-box history.
- Confidence.
- Movement vectors.
- Track duration.
- Occlusion handling.
- Re-identification where supported.

This data will power auto-reframing and clip ranking.

---

# PHASE 5: INTELLIGENT CLIP CANDIDATE GENERATION

Create:

- `ClipCandidateGenerator`
- `TranscriptSegmenter`
- `SceneBoundaryAnalyzer`
- `SemanticBoundaryAnalyzer`
- `MomentDetector`
- `ClipDeduplicator`

Generate candidate intervals using:

1. Speech boundaries.
2. Scene boundaries.
3. Topic changes.
4. Audio peaks.
5. Movement events.
6. Face activity.
7. Object interactions.
8. Visual changes.
9. User-selected duration.
10. Minimum and maximum clip constraints.

Implement TextTiling-style topic segmentation inspired by ClipsAI.

Use mobile-compatible sentence embeddings only when available.

Provide a deterministic fallback using transcript similarity, sentence boundaries and topic keyword changes.

Do not make embedding models mandatory.

Candidates must retain source asset ID, start timestamp, end timestamp and evidence metadata.

Avoid cutting:

- In the middle of a word.
- In the middle of a sentence when possible.
- Immediately before a meaningful conclusion.
- During important subject movement.
- At an abrupt audio discontinuity.

Allow configurable clip durations:

- 15 seconds.
- 30 seconds.
- 45 seconds.
- 60 seconds.
- 90 seconds.
- Custom.

---

# PHASE 6: MULTI-FACTOR CLIP RANKING

Create a deterministic `ClipScoringEngine`.

Initial weighted scoring:

- Speech importance: 15%.
- Audio dynamics: 10%.
- Scene activity: 10%.
- Subject visibility: 10%.
- Semantic coherence: 15%.
- Hook potential: 10%.
- Expression signals: 10%.
- Visual quality: 10%.
- Standalone context: 5%.
- Ending quality: 5%.

Every factor must be independently inspectable.

Requirements:

- Normalize missing features.
- Do not assign false high scores to unavailable signals.
- Penalize low-confidence detections appropriately.
- Avoid double-counting correlated signals.
- Support custom user weights.
- Support different presets for podcasts, interviews, gaming, travel, education, product videos and cinematic montages.
- Record score explanations.
- Support reranking without rerunning expensive inference.

Output `ClipScore`:

- `overallScore`
- `individualScores`
- `confidence`
- `positiveSignals`
- `negativeSignals`
- `startTimeMs`
- `endTimeMs`
- `sourceAssetId`
- `explanation`

Never label an internal heuristic score as a genuine prediction of virality.

---

# PHASE 7: MULTI-VIDEO COMPARISON AND BEST MOMENT SELECTION

Analyze every selected video independently first.

Then build a global candidate index.

Support:

- Best moments from all videos.
- Top N clips.
- Highest speech quality.
- Highest visual quality.
- Best subject visibility.
- Most engaging audio.
- Most coherent stories.
- Chronological montage.
- Topic-based montage.
- Diversity-based montage.
- Avoid repetitive clips.
- Avoid overlapping source intervals.
- Detect duplicate moments across videos.

Implement a global ranking system.

The user must be able to select multiple candidates and combine them.

Keep source references so every resulting segment can be traced back to its original video.

---

# PHASE 8: MODEL MARKETPLACE AND ON-DEMAND MODEL RECOMMENDATION

Create a centralized `ModelCatalog` and `ModelRecommendationEngine`.

Every model must declare:

- Model ID.
- Version.
- Download URL.
- Pinned revision.
- SHA-256.
- Size.
- License.
- Runtime.
- ABI support.
- Supported tasks.
- Supported languages.
- RAM requirement.
- Storage requirement.
- Minimum Android version.
- Benchmark profile.
- Dependencies.

Implement three recommendation levels:

- **GOOD**: Smallest compatible model, suitable for lower-end devices.
- **RECOMMENDED**: Best measured quality/performance/resource balance.
- **BEST**: Highest-quality compatible option.

Recommendation must be task-specific:

- Automatic subtitles -> Recommend ASR models.
- Background removal -> Recommend segmentation models.
- Multi-person tracking -> Recommend detection and tracking components.
- Hindi voiceover -> Recommend a Hindi TTS voice.
- Automatic translation -> Recommend the required translation direction and language pack.
- Prompt-to-edit -> Recommend a small local instruction model.
- Depth-based cinematic effects -> Recommend a depth estimation model.

Never suggest irrelevant models.

The model marketplace must show:

- Good / Recommended / Best.
- Model size.
- Estimated RAM.
- Language.
- Accuracy benchmarks.
- Speed benchmarks.
- Download status.
- Compatibility.
- License.
- Install / update / remove actions.

Recommendations must consider actual device capabilities, not merely Android version.

Use measured benchmark history where available.

Do not invent estimated processing speeds.

Provide a manual model selector.

Do not automatically download large models without consent.

Before downloading show:

- Exact size.
- Available storage.
- Wi-Fi/mobile data choice.
- Expected additional storage.
- License information.

---

# PHASE 9: MODEL DOWNLOAD AND RUNTIME MANAGEMENT

Implement a centralized model download manager.

Features:

- HTTPS downloads.
- Resume support.
- Retry.
- Cancellation.
- Checksum verification.
- Atomic installation.
- Corrupt-file cleanup.
- Version migration.
- Dependency installation.
- Storage checks.
- Model deletion.
- Model update.
- Offline model manifest.
- Download queue.
- WorkManager integration.
- Download notifications.
- Persistent progress.

Do not download arbitrary native executable libraries at runtime.

Native runtime libraries must be packaged and verified with the application.

Implement model lifecycle management:

- `UNLOADED`
- `DOWNLOADING`
- `VERIFYING`
- `INSTALLING`
- `READY`
- `LOADING`
- `RUNNING`
- `UNLOADING`
- `FAILED`

Prevent simultaneous loading of several heavyweight models on low-memory devices.

Implement explicit unloading and memory-pressure handling.

---

# PHASE 10: PYTHON-TO-KOTLIN MIGRATION

Analyze Python algorithms from:

- ClipsAI.
- OpenShorts.
- PeakCut.
- OpenMontage where applicable.

Do not embed a complete Python interpreter just to reuse video processing logic.

Do not ship FastAPI, Flask, PyTorch or a Python web server inside the Android application.

Instead, create native equivalents:

- Python OpenCV -> OpenCV Android / native image-processing implementation.
- Python FFmpeg -> Android Media3 Transformer, MediaCodec and appropriate native integration where required.
- Python WhisperX -> Shruti, sherpa-onnx or compatible offline ASR runtime.
- Python PyTorch inference -> LiteRT, ONNX Runtime Mobile or supported native inference engine.
- Python MediaPipe -> MediaPipe Tasks Android.
- Python YOLO -> Compatible LiteRT/ONNX model with native preprocessing and postprocessing.
- Python NumPy audio processing -> Kotlin DSP or optimized native C/C++ implementation.
- Python TextTiling -> Kotlin implementation of the segmentation algorithm.
- Python sentence embeddings -> Optional compact mobile embedding model or deterministic fallback.
- Python clip ranking -> Kotlin deterministic weighted scoring.
- Python timeline orchestration -> Kotlin domain engine.
- Python Pillow caption composition -> Android Canvas or GPU-based text rendering.

Where native C/C++ provides better performance, expose a small stable JNI API.

Never expose native memory ownership ambiguously.

Document model conversions, quantization and accuracy differences.

Create:

- `docs/python-to-kotlin-migration.md`

---

# PHASE 11: AUTO-REFRAME AND SMART COMPOSITION

Implement:

- `9:16`
- `16:9`
- `1:1`
- `4:5`
- `3:4`
- Custom dimensions.

Support:

- Face-centered crop.
- Person-centered crop.
- Active-speaker crop.
- Two-person stacked layout.
- Picture-in-picture.
- Dynamic crop movement.
- Subject-following tracking.
- Smooth crop interpolation.
- Safe margins.
- Subtitle-safe zones.

Use tracked bounding boxes and smooth interpolation.

Avoid jittering crop positions.

Support manual override.

---

# PHASE 12: AUTOMATIC SUBTITLES

Implement:

- ASR transcript.
- Word timestamps where supported.
- Sentence timing fallback.
- Subtitle segmentation.
- Automatic punctuation where supported.
- Translation.
- Multiple subtitle templates.
- Karaoke highlighting.
- Animated captions.
- Word emphasis.
- Custom fonts.
- Stroke.
- Shadow.
- Background.
- Positioning.
- Drag and drop.
- Pinch zoom.
- Subtitle safe zones.

Subtitles must remain editable timeline objects.

Support SRT and VTT import/export.

Never permanently burn subtitles during analysis.

Burn only during final export when selected.

---

# PHASE 13: PROMPT-TO-EDIT SYSTEM

Integrate a small local instruction planner behind a validated `EditPlan` schema (preserving optional Gemini assist with deterministic local fallback).

Example prompt:

> "Create a 45-second cinematic video from these clips. Use the strongest moments, keep the main person centered, add bold animated Hindi subtitles, use slow zooms and finish with a smooth fade."

The system should:

1. Interpret the prompt.
2. Inspect available assets and analysis.
3. Select suitable clips.
4. Generate a structured edit plan.
5. Select motion presets.
6. Set timeline positions.
7. Choose subtitle templates.
8. Suggest transitions.
9. Add music placement if available.
10. Present an editable preview.

The model must never generate arbitrary executable commands.

Use a validated `EditPlan` schema.

AI is an assistant, not the renderer.

The user must be able to inspect and modify every generated decision.

---

# PHASE 14: MOTION AND VIDEO RENDERING

Use native Android rendering components:

- Media3 Transformer.
- MediaCodec.
- OpenGL ES.
- Vulkan where justified.
- Android Canvas.
- Hardware video decoding.
- Hardware video encoding.

Implement:

- Timeline trimming.
- Splitting.
- Merging.
- Transitions.
- Keyframes.
- Zoom.
- Pan.
- Rotation.
- Speed ramps.
- Color grading.
- LUTs.
- Blur.
- Masks.
- Overlay layers.
- Text animation.
- Audio mixing.
- Volume automation.
- Fade in/out.

Preview and export must share the same effect definitions.

Avoid implementing different logic for preview and final render.

Use proxy media or reduced-resolution previews when needed.

---

# PHASE 15: RESOURCE-AWARE PROCESSING

Create a central `ResourceCoordinator`.

It must consider:

- Available memory.
- Thermal status.
- CPU load.
- GPU availability.
- Storage space.
- Battery state.
- Charging state.
- Foreground/background status.

Processing priority:

1. Interactive playback.
2. Interactive editing.
3. User-requested inference.
4. Background media analysis.
5. Thumbnail generation.
6. Cache maintenance.

Use bounded queues.

Avoid unbounded coroutine launches.

Never decode all videos simultaneously.

Analyze multiple files sequentially or with tightly controlled concurrency.

Cancel stale analysis jobs.

Persist processing checkpoints.

Allow analysis to resume after process death.

Use foreground WorkManager jobs for long-running user-visible work where appropriate.

---

# PHASE 16: UX AND NAVIGATION

Add an AI Clip Studio destination without disrupting existing navigation.

Screens:

1. Clip Studio Home.
2. Media Import.
3. Multi-Video Session.
4. Analysis Progress.
5. Clip Discovery.
6. Ranked Results.
7. Clip Review.
8. Multi-Clip Selection.
9. Montage Builder.
10. Model Marketplace.
11. Timeline Editor.
12. Export.

Design requirements:

- Dark/light theme.
- Dynamic color support.
- Clean spacing.
- Minimal visual clutter.
- Rounded floating controls.
- Smooth Compose animations.
- Haptic feedback.
- Gesture-based editing.
- Accessible controls.
- Responsive layout.
- No unnecessary cards.
- No excessive borders.
- No fake live status indicators.

Analysis progress stages:

1. `Importing`
2. `Probing`
3. `Extracting Audio`
4. `Detecting Scenes`
5. `Transcribing`
6. `Detecting Subjects`
7. `Generating Candidates`
8. `Scoring`
9. `Preparing Results`

Allow the user to inspect partial results without corrupting an active job.

---

# PHASE 17: STORAGE AND PROJECT PERSISTENCE

Use Room for metadata and analysis indexes.

Use app-private storage for:

- Model weights.
- Temporary decoded frames.
- Audio extracts.
- Proxy files.
- Analysis cache.
- Thumbnails.
- Render intermediates.

Keep original user media in its original location unless explicitly imported or copied.

Persist:

- Media assets.
- Analysis sessions.
- Scene boundaries.
- Object tracks.
- Transcripts.
- Candidate clips.
- Scores.
- Edit plans.
- Timeline projects.
- Export history.
- Model installation state.

Implement cache eviction with user-configurable storage limits.

Never delete original source videos automatically.

---

# PHASE 18: TESTING AND VALIDATION

Create unit, integration and instrumentation/Robolectric tests.

Test scenarios:

- One video.
- Multiple videos.
- Corrupt videos.
- Unsupported codecs.
- Silent videos.
- Speech-only videos.
- Music-only videos.
- Multiple speakers.
- Low-light videos.
- Fast movement.
- Static camera.
- Multiple people.
- Overlapping scenes.
- Long-duration media.
- Low-storage device.
- Low-memory device.
- Model download interrupted.
- Checksum mismatch.
- Offline cold start.
- App process death.
- Analysis recovery.
- Export failure recovery.

Validate:

- Timestamp precision.
- Audio-video synchronization.
- Crop stability.
- Subtitle alignment.
- Duplicate detection.
- Ranking reproducibility.
- Timeline edit persistence.
- Preview/export consistency.

Generate:

- `docs/qa-report.md`
- `docs/performance-report.md`
- `docs/offline-validation.md`
- `docs/model-benchmark-report.md`

---

# PHASE 19: REQUIRED DELIVERABLES

1. Working updated Android application.
2. Multi-video import workflow.
3. Local media intelligence engine.
4. Computer vision integration.
5. Automatic clip candidate generation.
6. Multi-factor scoring.
7. Cross-video ranking.
8. Model marketplace.
9. Good / Recommended / Best model suggestions.
10. On-demand model downloader.
11. Native video composition.
12. Subtitle integration.
13. Prompt-to-edit planner.
14. Persistent timeline projects.
15. Offline processing.
16. Resource management.
17. Full test suite.
18. License documentation.
19. Architecture documentation.
20. APK build and verification report.

---

# NON-NEGOTIABLE ENGINEERING RULES

- Do not replace the existing application.
- Do not remove existing features.
- Do not require internet after model installation.
- Do not upload user videos.
- Do not use Python as the production Android processing backend.
- Do not load all AI models simultaneously.
- Do not run detection on every frame unnecessarily.
- Do not use AI for deterministic editing operations.
- Do not invent model benchmarks.
- Do not copy incompatible licensed source.
- Do not block the main thread.
- Do not decode complete videos into RAM.
- Do not export videos by screen recording the preview.
- Do not make analysis results destructive.
- Do not hardcode model URLs throughout feature modules.
- Do not create duplicate media pipelines.
- Do not mark incomplete functionality as production-ready.

Work in incremental phases.

After each phase:
1. Compile.
2. Run relevant tests.
3. Inspect regressions.
4. Update documentation.
5. Report completed work and outstanding blockers.

Do not stop after creating architecture documents or mock UI.

Implement, integrate, test and verify the actual application.

## FINAL SUCCESS CONDITION

A user can select multiple local videos, disconnect the internet, analyze all selected files, identify the strongest moments, review ranked clip suggestions, combine them into a montage, edit the timeline, generate local subtitles and export a finished MP4 without mandatory cloud APIs or network access after installation of the required models and runtime components.

# Kimo Editor — Master Architecture & Milestone Plan

## 1. Mission & Product Constraints
**Kimo Editor** is a native Android Brand-Motion & AI Video Editing Studio built with **Kotlin**, **Jetpack Compose**, **Android Media3 (`Composition` / `CompositionPlayer` / `Transformer`)**, **Room**, **DataStore**, and **native C/C++ via JNI**.

### Non-Negotiable Principles
1. **Strictly Offline-First Core**: All editing, timeline evaluation, OpenMotion-inspired keyframing, Auto Noise Clean speech isolation, Mirage vision, Shruti ASR, offline translation, Android `TextToSpeech` voiceover, and MP4/SRT/VTT export operate completely offline after optional on-demand model downloads.
2. **Optional Gemini AI Assist with Local Fallback**: Gemini AI (`Firebase.ai`) is used **only** for optional user-triggered analysis and smart-clipping suggestions (`MediaAnalyzer`), and automatically falls back to local Mirage + scene-cut/audio heuristics when offline or unprovisioned.
3. **Single Source of Truth**: One versioned microsecond-based `EditorProject` state model drives both live preview (`CompositionPlayer` + custom `Effect` / `AudioProcessor`) and export (`Transformer`).
4. **Play-Compliant & Secure**: Zero broad storage permissions (`PickVisualMedia` + SAF `OpenDocument`), no dynamic executable loading (`.so`/`.dex` bundled in APK; `.cact` / model packs downloaded as verified data files with SHA-256 checks).
5. **Visual Identity**: Dark studio charcoal (`#0B0D12` / `#14171F`) with ice-cyan (`#BCE3FA`), mint (`#A8F0D8`), and soft lavender (`#B8B5FF`) accents, plus an optional **Dynamic Material You** wallpaper theming toggle.

---

## 2. Target Modular Architecture

```text
app/                        # Navigation, Permissions, MainActivity, DI wiring
design/                     # Theme, tokens, typography, haptics, reusable Studio components
core/
  ├── model/                # Versioned EditorProject, Tracks, Clips, Keyframes, AudioEnhancementSpec
  ├── database/             # Room DAOs, Project/Asset/Model/Cache persistence, DataStore settings
  ├── timeline/             # Microsecond evaluator, undo/redo command stack, snap/trim/split engine
  ├── motion/               # OpenMotion-ported easing curves, springs, camera & brand presets
  ├── audio/                # MediaExtractor/Codec PCM decode, 16kHz resample, VAD, Auto Noise Clean DSP
  ├── rendering/            # Media3 CompositionBuilder, GL shaders, AudioProcessor, Export Studio
  └── model-manager/        # WorkManager resumable HTTPS downloader, SHA-256 verification, lifecycle
ai/
  ├── contracts/            # VisionEngine, SpeechRecognitionEngine, TranslationEngine, MediaAnalyzer, TtsEngine
  ├── mirage/               # Native Cactus/Mirage JNI adapter + frame sampler + cache
  ├── shruti/               # Native Cactus/Shruti JNI adapter + bounded inference queue
  ├── translation/          # Offline En<->Hi translation engine
  ├── tts/                  # Android offline TextToSpeech file synthesizer
  └── gemini-assist/        # Optional Firebase AI Logic clip/media analyzer + automatic local fallback
native/
  └── cactus-jni/           # CMake + C/C++ JNI bridge + native spectral denoiser DSP
```

---

## 3. Milestones (`M0` – `M11`)

| Milestone | Scope | Exit Gate |
|---|---|---|
| **M0** | Upstream repo & model audit (`open-motion`, `cicada`, `handy`, `shruti`, `mirage`, NMT, Noise Clean DSP) | All 9 `docs/` & `docs/research/` specs complete; SHAs & licenses recorded |
| **M1** | Gradle setup, custom adaptive icon, `font-util` typography, Design System, Room/DataStore, Navigation (`Onboarding -> Model Setup -> Home -> Projects -> Settings`) | APK compiles; projects can be created, saved, reopened, and deleted |
| **M2** | Photo Picker / SAF media import, metadata extraction, async thumbnail strips, `ExoPlayer`/`CompositionPlayer` preview | Multiple clips & images import, order, and play back smoothly |
| **M3** | Multi-track timeline UI, clip select/move/trim/split/duplicate/delete, direct canvas transforms, undo/redo, basic MP4 export | Multi-clip video edits export to verified MP4 with undo/redo |
| **M4** | OpenMotion keyframe engine, cubic-bezier/spring interpolation, camera & brand presets, Image-to-Motion, GL effects | Motion presets & shaders preview and export identically |
| **M5** | On-demand Model Manager (`WorkManager` + Range resume + SHA-256), Mirage JNI runtime, subject-aware motion, optional Gemini analyze/clip + local fallback | Local vision & optional Gemini fallback verified; downloads verify SHA-256 |
| **M6** | Audio extractor, 16 kHz resampler, Handy/Cicada VAD chunker, pre-ASR speech clean, Shruti offline ASR | Offline transcription generates timeline subtitles with network disabled |
| **M7** | Offline En↔Hi translation runtime + on-demand language pack + bilingual cue preservation | Subtitle segments translate locally offline |
| **M8** | Subtitle Studio (12+ templates, Devanagari typography, canvas drag/pinch/rotate, word reveal, SRT/VTT/burned-in export) | Hindi & English animated subtitles match in preview and export |
| **M9** | **Auto Noise Clean & Speech Optimization** DSP (`AudioProcessor` A/B preview, loud background-voice suppression, LUFS norm), waveforms, audio mixer, offline TTS voiceover | Noisy raw video speech cleans cleanly; voiceover & music mix on export |
| **M10** | Multi-layer compositor verification, `MediaCodecList` probing (720p–4K, H.264/HEVC, 24–60fps), `ModelLifecycleCoordinator`, export cancellation & verification | Complex multi-track projects export reliably under memory budget |
| **M11** | Robolectric/unit test suite, offline E2E verification, Third-Party Notices UI, `docs/FINAL_*.md` reports | All unit/Robolectric tests pass and release APK compiles cleanly |

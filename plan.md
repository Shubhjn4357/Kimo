# Kimo Editor — Phased Implementation Plan (M0–M11)

## Confirmed Product & Architecture Decisions
- **Product**: Native Android Brand-Motion & AI Video Editing Studio (`Kotlin` + `Jetpack Compose` + `Media3` + `Room` + `DataStore` + `JNI`).
- **AI Execution Mode**: Strictly offline-first core (local `Mirage`, `Shruti`, local translation, Android offline `TextToSpeech`). **Gemini AI Logic (`Firebase.ai`)** is wired strictly as an optional user-triggered assistant for specific tasks (clip/media analysis and smart-clipping suggestions) with **automatic fallback to the local AI engine** when offline or unprovisioned.
- **Auto Noise Clean & Sound Optimization**: Offline speech-isolating noise reduction pipeline (`High-Pass Rumble Filter -> VAD-Guided Spectral/Background-Voice Suppression -> Vocal Presence EQ -> Compressor/Limiter -> LUFS Loudness Normalization`) integrated as a non-destructive Media3 `AudioProcessor` with A/B preview, export parity, and pre-ASR cleanup for noisy raw videos.
- **Visual Direction**: Deep studio charcoal (`#0B0D12` / `#14171F`) with ice-cyan (`#BCE3FA`), mint (`#A8F0D8`), and lavender (`#B8B5FF`) accents, plus an optional **Dynamic Material You** wallpaper theming toggle in Settings.
- **Cadence**: Executed strictly phase by phase across **M0 through M11**, verifying compilation and tests at every gate.

---

## Phase Schedule & Exit Criteria

### M0 — Repository & Model Audit (Completed)
- Cloned and audited `open-motion` (`1c93d99b`), `cicada` (`be9785d5`), `handy` (`e95d4888`), and `shruti` (`68a8d77e`) in `third_party/upstream/` (read-only reference; excluded from APK) and verified Media3 `CompositionPlayer` + `Transformer` parity and offline speech-denoising DSP pipeline.
- Recorded exact commit SHAs, licenses, reusable algorithms, Android ABI/runtime compatibility, and local translation model candidates.
- Delivered `/docs/MASTER_PLAN.md`, `/docs/IMPLEMENTATION_STATUS.md`, `/docs/DECISIONS.md`, `/docs/RISK_REGISTER.md`, `/docs/THIRD_PARTY_LICENSES.md`, and `/docs/research/{OPENMOTION_ANALYSIS,CICADA_ANALYSIS,HANDY_ANALYSIS,MODEL_ANALYSIS}.md`.
- **Exit Criteria**: Met — all upstream audits documented and architecture boundaries finalized.

### M1 — Android Foundation, Design System & Persistence
- Configure Gradle dependencies/modules, custom adaptive launcher icon, and local typography via `font-util`.
- Build centralized design tokens (`Color`, `Typography`, `Shapes`, `Spacing`, `Haptics`, `Motion`) with studio dark theme + optional Material You dynamic color + light mode.
- Implement Room database, DataStore preferences, versioned `EditorProject` schema (including `AudioEnhancementSpec`), and type-safe Navigation Compose across `Onboarding -> Model Setup -> Creation Hub (Home) -> Projects -> Templates -> AI Models -> Settings`.
- **Exit Criteria**: App compiles cleanly; users can navigate the 3-screen-inspired flow and create, save, reopen, and delete projects locally.

### M2 — Media Import & Live Preview
- Implement zero-permission Photo Picker & Storage Access Framework (`OpenDocument`) with persistable URI permissions.
- Extract video/image/audio metadata (`MediaMetadataRetriever` / `MediaExtractor`), generate async thumbnail strips, and manage proxy/missing-media recovery.
- Build live multi-clip `Media3 ExoPlayer` preview and timeline scrubbing/seek/frame-step.
- **Exit Criteria**: Multiple videos, images, and audio clips can be imported, ordered, and previewed in real time.

### M3 — Core Multi-Track Video Editor & Basic Export
- Build interactive multi-track timeline (`Video`, `Image`, `Overlay`, `Text`, `Subtitle`, `Audio`, `Voiceover`, `Effects`) with select, move, trim start/end, split at playhead, duplicate, delete, mute/lock/hide, zoom, and snap + haptics.
- Implement direct canvas gestures (drag, pinch-to-zoom, rotate, resize handles, center/safe-area snapping) backed by an undo/redo command stack.
- Support aspect ratios (`9:16`, `16:9`, `1:1`, `4:5`, `3:4`, custom) and basic `Media3 Transformer` MP4 export with cancellation.
- **Exit Criteria**: Users can edit a multi-clip project with undo/redo and export a playable MP4.

### M4 — OpenMotion-Inspired Motion Engine & Brand Kit
- Port OpenMotion-inspired microsecond keyframe curves (`Linear`, `EaseIn`, `EaseOut`, `EaseInOut`, `CubicBezier`, `Spring`) for position, scale, rotation, opacity, blur, and color.
- Implement procedural camera presets (Ken Burns, slow zoom, pan, push/pull, parallax, reveal, shake), Image-to-Motion workflow, text animations, and reusable Brand Motion presets (logo, brand colors, intro/outro, lower thirds, watermark).
- Add GL effect specs (vignette, bloom/glow, film grain, chromatic aberration, blur, color grading) with preview/export parity.
- **Exit Criteria**: Motion presets and GL effects edit cleanly, preview accurately, and render identically on export.

### M5 — Mirage Local Vision & Optional Gemini Clip/Analyze Assist
- Build the secure on-demand Model Manager (`WorkManager` + HTTPS + HTTP Range `.part` resume + SHA-256 verification + pause/cancel/remove).
- Integrate `Mirage` (`mirage.cact`) via native C++/JNI wrapper (`ai/cactus-runtime`, `ai/mirage`, `native/cactus-jni`) for local subject detection, bounding boxes, OCR, and segmentation masks with subject-aware motion presets.
- Add **optional** user-triggered Gemini AI Logic (`Firebase.ai` + App Check) strictly for media/clipping analysis (`gemini-3.8-flash` / `gemini-4-neon`), with automatic seamless fallback to Mirage + local scene-cut heuristics when offline or unprovisioned.
- **Exit Criteria**: Images/frames analyze locally offline with Mirage; optional Gemini clip analysis works online and falls back gracefully offline.

### M6 — Shruti Offline ASR & Clean-Speech Audio Preprocessing
- Implement Handy/Cicada-inspired audio extraction (`MediaExtractor` + `MediaCodec`), mono 16kHz PCM resampling, pre-ASR speech noise reduction & normalization, and energy/VAD chunking.
- Integrate `Shruti` (`shruti.cact` Hindi/English/Hinglish) via native C/JNI adapter behind `SpeechRecognitionEngine` with bounded serialized inference queue.
- Generate timeline-aligned subtitle cues with manual spelling/timing correction.
- **Exit Criteria**: Offline speech-to-text generates accurate timeline-positioned subtitle segments even on noisy clips with network disabled.

### M7 — Offline Translation
- Evaluate and benchmark compact offline translation models (En↔Hi) and integrate the selected local runtime behind `TranslationEngine` as an on-demand downloadable pack.
- Preserve source cues, timestamps, and user edits while supporting original-only, translated-only, and bilingual subtitle display.
- **Exit Criteria**: Selected language pair translates subtitle segments completely offline after pack download.

### M8 — Subtitle Studio & Canvas Typography
- Create 12+ animated subtitle templates (Minimal, Cinematic, Karaoke, Creator, Documentary, Bold, Product Ad, Gaming, Social, Editorial, Hindi-focused, Bilingual) with full Devanagari/Indic font support via `font-util`.
- Enable direct canvas drag, pinch resize, rotation, alignment, background/stroke/shadow styling, word/line reveal animations, and SRT / VTT / burned-in MP4 export.
- **Exit Criteria**: Subtitles render accurately in Hindi and English on preview and export identically as burned-in, SRT, and VTT.

### M9 — Auto Noise Clean, Sound Optimization, Audio Mixing & Offline TTS
- Build the offline **Auto Noise Clean & Speech Isolation** DSP/JNI `AudioProcessor` (high-pass rumble filter, VAD-guided spectral & background-voice suppression for loud background voices/crowd noise, vocal presence EQ, dynamics compression, and LUFS loudness normalization) with presets (`Light`, `Studio Speech`, `Max Crowd Cut`) and instant A/B compare.
- Add async audio waveform rendering (before/after clean comparison), multi-track volume, fade-in/fade-out, original audio mute/replace, and audio trimming/sync.
- Integrate Android's offline-capable `TextToSpeech` engine behind a replaceable `TtsEngine` interface (offline voice detection, preview, WAV synthesis to file, and direct placement onto the Voiceover track).
- **Exit Criteria**: Raw noisy clips clean up cleanly in preview, music and offline-synthesized voiceovers mix cleanly, and cleaned audio matches in export.

### M10 — Production Multi-Layer Compositor & Export Studio
- Verify multi-layer Media3/OpenGL composition (video + image + overlay + animated text + burned-in subtitles + noise-cleaned/mixed audio DSP).
- Probe `MediaCodecList` dynamically for supported resolutions (`720p`/`1080p`/`1440p`/`4K`), FPS (`24`/`30`/`60`), and codecs (`H.264`/`HEVC`/`AAC`).
- Wire `ModelLifecycleCoordinator` to unload idle AI models prior to high-memory export, enforce render cancellation, and verify output file streams before reporting completion.
- **Exit Criteria**: Complex multi-track projects with cleaned speech audio export reliably across verified device profiles with safe memory handling.

### M11 — Production QA, Offline Acceptance & Final Documentation
- Expand Robolectric & unit test suites (timeline operations, undo/redo, keyframe math, PCM speech denoiser & loudness limiter tests, SRT/VTT export, SHA-256 verification, offline AI fallback, gesture math).
- Build in-app Privacy & Third-Party Licenses notices screen.
- Produce `docs/FINAL_ARCHITECTURE.md`, `docs/FINAL_REPOSITORY_MAPPING.md`, `docs/FINAL_MODEL_INTEGRATION.md`, `docs/FINAL_PERFORMANCE_REPORT.md`, `docs/FINAL_TEST_REPORT.md`, and `docs/FINAL_LICENSE_REPORT.md` containing strictly verified metrics and build/test outputs.
- **Exit Criteria**: Full acceptance suite passes, release APK builds cleanly, and all final documentation is complete.

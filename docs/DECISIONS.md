# Kimo Editor — Architecture Decision Records (ADRs)

## ADR-001: Native Kotlin/Compose + Media3 Instead of Web/Node Runtime
- **Decision**: Port OpenMotion's mathematical spec (`spec.ts`, `easing.ts`, `transform.ts`, procedural presets) into pure Kotlin and Media3 GL shaders. Exclude `open-motion/open-motion/src/server/`, `mcp/`, and `web/` from the APK.
- **Rationale**: Puppeteer/Chromium/Node.js cannot run inside a Google Play-compliant native Android editor, and Media3 `Composition` + OpenGL effects deliver real-time preview and hardware-accelerated MP4 export.

## ADR-002: Media3 `CompositionPlayer` + `Transformer` Unified Rendering Graph
- **Decision**: Use Jetpack Media3 `Composition`, `EditedMediaItem`, `CompositionPlayer` (preview), and `Transformer` (export) sharing one `TimelineEvaluator` and one effect/shader specification registry. For simultaneous multi-video overlays, use `MultipleInputVideoGraph.Factory` and `OverlayEffect` (or isolated `Canvas`/GL compositor fallback where needed).
- **Rationale**: Verified via Android Knowledge Base (`kb://android/media/media3/transformer/compositionplayer`) that `CompositionPlayer` and `Transformer` consume the identical `Composition` object, eliminating preview-vs-export drift.

## ADR-003: Cactus C Runtime via JNI over `sherpa-onnx` for Shruti ASR
- **Decision**: Target the Cactus C API (`cactus.h`: `cactus_load`, `cactus_transcribe`, `cactus_stream_transcribe_process`) wrapped behind `SpeechRecognitionEngine` via JNI, downloading `.cact` model weights on demand (`29.5 MB` for Hindi/English/Hinglish).
- **Rationale**: Shruti's own `onnx/docs/limits.md` and `integrate.md` document that 9 of 22 `sherpa-onnx` packs (including Hindi, Tamil, Kannada, Telugu, Punjabi) failed parity tests against the Cactus engine and consume ~`190 MB` RAM vs ~`63 MB` for Cactus, while `sherpa-onnx` also lacks the explicit `language="en"` flag needed for Indian-accented English.

## ADR-004: Strictly Offline Core + Optional Gemini Assist with Local Fallback
- **Decision**: Keep all core editing, Mirage vision, Shruti ASR, translation, Auto Noise Clean, and Android `TextToSpeech` strictly offline. Gate optional Gemini AI Logic (`Firebase.ai`) exclusively behind user-triggered "AI Clip & Scene Analyze" actions via a `MediaAnalyzer` interface with automatic local fallback (Mirage + frame-difference / VAD scene-cut detector).
- **Rationale**: Satisfies user preference for strictly offline editing while supporting optional smart analysis/clipping with zero hard cloud dependency.

## ADR-005: Non-Destructive Offline Auto Noise Clean & Speech Optimization
- **Decision**: Implement a multi-stage offline DSP pipeline (`High-Pass 80 Hz -> Cicada/Handy VAD-Guided Adaptive Spectral & Background-Voice Attenuation -> Vocal Presence EQ 2.5–5 kHz -> RMS Compressor + Limiter -> -16 LUFS Normalization`) as a Media3 `BaseAudioProcessor` shared by preview, pre-ASR cleanup, and MP4 export.
- **Rationale**: Cleans raw videos with loud background chatter without altering source media files, improves Shruti transcription accuracy in noisy environments, and preserves A/B preview/export parity.

## ADR-006: Microsecond Timebase & Versioned Schema
- **Decision**: Represent all timeline positions, trims, keyframes, and subtitle cues in integer `Long` microseconds (`us`), with rational frame rates (`frameRateNumerator / frameRateDenominator`) and explicit schema `version`.
- **Rationale**: Prevents floating-point frame drift across long timelines and matches Media3's microsecond `EditedMediaItem` / `Clip` APIs directly.

## ADR-007: Zero-Permission Media Picking & App-Private Verified Model Weights
- **Decision**: Use Android Photo Picker (`PickVisualMedia`) and SAF (`OpenDocument` with `takePersistableUriPermission`) instead of `READ_MEDIA_*` / `READ_EXTERNAL_STORAGE`. Store downloaded `.cact` and NMT weights in `context.filesDir/models/` after WorkManager HTTPS download and SHA-256 verification.
- **Rationale**: Required for Google Play Developer Program compliance (`play-policy`) and safe process-restart persistence.

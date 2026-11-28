# AI Models, Local Translation & Speech Noise Reduction Analysis

## 1. Shruti Offline Speech-to-Text (`udgamlabs/shruti`)
- **Upstream Commit SHA**: `68a8d77e88e58ed1201cc20a9c4adc5d9750723f` (Apache-2.0)
- **Primary Model**: `https://huggingface.co/udgamlabs/Shruti/resolve/main/shruti.cact`
  - **Size**: ~`29.5 MB`
  - **Verified SHA-256 (`SHA256SUMS`)**: `b189e954aaed4a9fd41acbad3ac05e486381e96325b22a4c695b9ea5153d7065`
  - **Capabilities**: Hindi, English, and Hindi-English code-mixed (Hinglish) offline transcription.
- **Additional Discovered Language Packs** (on-demand via Model Manager, ~`29.5–29.7 MB` each, exact digests recorded in `third_party/upstream/shruti/SHA256SUMS`):
  - Marathi (`f51a9294...`), Tamil (`8202f454...`), Bengali (`0a423c25...`), Telugu (`19716672...`), Gujarati (`23fd52c8...`), Odia (`e2818089...`), Kannada (`492cdfde...`), Urdu (`b5aaecd7...`), Malayalam (`5c8e3904...`), Punjabi (`30d8f09c...`), plus 11 more Indic `.cact` packs.
- **Runtime Evaluation (Cactus C Engine vs. `sherpa-onnx`)**:
  - **Winner — Cactus C Engine via JNI (`cactus.h`)**: `cactus_load`, `cactus_transcribe`, `cactus_stream_transcribe_process`, `cactus_stream_transcribe_stop`, `cactus_last_error`. Verified in `shruti/onnx/docs/integrate.md` & `limits.md`: ~`63 MB` phone RAM, ~`1.5s` for 10s clip including load on 2 threads, supports `language="en"` for Indian-accented English (`24.9` vs `29.4` WER).
  - **Rejected Primary — `sherpa-onnx`**: 9 of 22 ONNX packs (including Hindi, Tamil, Kannada, Telugu, Punjabi) failed parity tests against the Cactus engine, takes `~53 MB` download and `~190–234 MB` RAM, and lacks a `language="en"` option.
- **Timing Constraint**: Shruti outputs segment text without native word-level forced alignment. Kimo Editor preserves exact VAD segment `[startUs, endUs]` bounds and labels any karaoke word-reveal splits as editable estimated timings.

---

## 2. Mirage Local Vision Understanding (`Cactus-Compute/mirage`)
- **Artifact**: `https://huggingface.co/Cactus-Compute/mirage/resolve/main/mirage.cact` (~`21.6 MB`)
- **Capabilities**: Vision-language scene understanding, object detection, bounding boxes, OCR, spatial relationships, and subject/foreground-background segmentation masks.
- **Strict Scope Boundary**: Mirage performs **visual analysis and segmentation only** — it does **not** generate video diffusion frames.
- **Execution Policy**: Run only on sampled keyframes or user-selected frames (never every frame of a long video), cache results per `(assetId, frameTimestampUs, modelVersion)`, and unload when Media3 export begins.
- **Checksum Policy**: Establish pinned revision byte size and verified artifact SHA-256 rather than trusting Hugging Face Xet pointer metadata.

---

## 3. Optional Gemini AI Logic Assist + Local Fallback
- Per confirmed user specification, **Gemini AI (`Firebase.ai`)** is strictly optional and used only for user-triggered clip/media analysis and smart-clipping recommendations (`gemini-3.8-flash` / `gemini-4-neon`).
- Whenever offline, unprovisioned, or declined, `MediaAnalyzer` automatically runs the **local fallback** combining Mirage frame analysis + VAD speech-pause / scene-cut heuristics.

---

## 4. Offline Translation Candidates (English ↔ Hindi)

| Candidate | Est. Download Size | Peak RAM | License | Android Feasibility | Verdict |
|---|---|---|---|---|---|
| **IndicTrans2 (200M–1B)** | `250 MB–1.2 GB` | `600 MB–2+ GB` | MIT | Too heavy for mobile video editor alongside Media3 + ASR | Defer |
| **OPUS-MT / Marian `en-hi` & `hi-en` (int8 ONNX)** | `~40–75 MB` per pair | `~120–180 MB` | MIT / CC-BY-4.0 | Fully open-source, self-hosted/HF manifest download | **Primary Open-Weights Candidate** |
| **ML Kit On-Device Translation (`en`↔`hi`)** | `~30 MB` per language | `~60–90 MB` | Apache-2.0 SDK (Google Terms) | Battle-tested on Android, zero custom native runtime bloat | **Verified Android Fallback Option** |

Both sit cleanly behind `TranslationEngine` (`M7`) with on-demand download and strict source-cue/timing preservation.

---

## 5. Offline Auto Noise Clean & Speech Optimization DSP (`M6` & `M9`)
To turn raw clips with **loud background voices, crowd chatter, wind, and room reverb** into clean speech audio without cloud APIs:
1. **Stage 1 — Subsonic & Rumble High-Pass (`80 Hz`)**: 2nd-order Butterworth biquad removes handling thuds, wind rumble, and AC hum.
2. **Stage 2 — Adaptive Noise Floor & Speech-Presence Gate**: Combines Cicada's `VoiceGate` percentile noise-floor tracker with Handy's `SmoothedVad` hysteresis (`prefill + onset + hangover`) and spectral energy-ratio weighting (`300 Hz – 3.4 kHz` speech band dominance vs broadband/chatter floor) to suppress loud background voices and stationary noise smoothly without metallic gating clicks.
3. **Stage 3 — Speech Clarity EQ**: Gentle low-mid mud cut (`220 Hz, -2.5 dB`) + vocal presence boost (`3.2 kHz, +3 dB`) + sibilance taming.
4. **Stage 4 — Dynamics & LUFS Loudness Normalization**: Soft-knee RMS compressor + lookahead brickwall limiter targeting `-16 LUFS` / `-1.0 dBTP` so quiet voices and loud bursts normalize evenly without clipping.
5. **Preview/Export Parity**: Implemented as a single Media3 `BaseAudioProcessor` with three user presets (`Light`, `Studio Speech`, `Max Crowd Cut`) and instant A/B toggle, plus a pre-ASR pass feeding clean 16 kHz mono PCM to Shruti.

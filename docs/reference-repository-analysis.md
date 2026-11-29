# Phase 1 — Reference Repository Analysis

**Date:** 2026-11-28  
**Method:** Source architecture, module path, dependency, algorithm, and license inspection via repository documentation and public GitHub code indexing (without cloning full Python backends into the Android workspace).  
**Rule:** Zero Python server code, Docker stacks, FastAPI/Next.js apps, or AGPL/non-commercial source may be copied into Kimo Editor. Only compatible algorithms are cleanly designed and written natively in Kotlin/Android.

---

## 1. `https://github.com/haziqahmedqasmi/PeakCut`

- **Repository License:** **MIT License** (bundled studio fonts e.g. Anton, Archivo Black, Poppins carry **SIL OFL 1.1**).
- **Inspected Directory Layout & Modules:**
  - `studio/`: FastAPI Python backend (`studio/db.py`, `studio/ai.py`, `studio/fetch_model.py`, captioning/rendering helpers `captions.py`, `studio/fonts/`).
  - `web/`: Lightweight HTML/JS studio & workspace frontend.
  - `data/`, `docker-compose.yml`, `DEPLOY.md`, `AGENTS.md`: Postgres, Caddy, rolling stream buffers, downloaded ASR models.
- **Processing Pipeline & Algorithms:**
  1. Ingestion / rolling stream buffer (`yt-dlp` / file upload) evaluating chunks with audio loudness spikes + transcript signals.
  2. Offline ASR via `sherpa-onnx` (NVIDIA Parakeet EN / FastConformer AR) generating word-level timestamps locally.
  3. Moment extraction combining audio loudness spikes, transcript structure, and optional BYOK LLM JSON scoring.
  4. Vertical `9:16` cropping and word-by-word animated ASS caption rendering via `ffmpeg`.
- **Android-Unsuitable Dependencies:** FastAPI, Docker, Postgres, `yt-dlp`, CLI `ffmpeg` subprocesses, desktop OAuth auto-posting queues.
- **Model Requirements:** Local `sherpa-onnx` speech models; optional cloud/Ollama LLM.
- **Native Kotlin / Android Replacements:**
  - `sherpa-onnx` Android AAR / Cactus / Shruti behind `AsrEngine` interface.
  - Pure-Kotlin RMS/loudness spike + VAD energy analysis (`engine/audio-analysis`).
  - Media3 `Transformer` + `OverlayEffect` (`SubtitleBurnInOverlay`) instead of CLI `ffmpeg` ASS burn-in.
- **License Restrictions:** Preserve MIT notice if any MIT-licensed algorithmic pattern is referenced; keep OFL fonts attributed properly.

---

## 2. `https://github.com/ClipsAI/clipsai`

- **Repository License:** **MIT License** (third-party model dependencies such as `whisperx`, `pyannote`, and `bert` embeddings carry their own separate licenses/HF terms).
- **Inspected Directory Layout & Modules:**
  - `clipsai/transcribe/`: `Transcriber` wrapping `whisperx` for word-level start/end timestamps.
  - `clipsai/clip/`: `ClipFinder` implementing **TextTiling** (Marti Hearst lexical cohesion + sentence embedding similarity) to detect semantic topic shifts and emit coherent `[start_time, end_time]` clip candidates.
  - `clipsai/resize/`: `resize()` orchestrating `PySceneDetect` shot cuts, `Pyannote` speaker diarization, face detection (`MTCNN` / `MediaPipe`), and tracked `Rect` crop segments (`crops.segments`, `crop_width`, `crop_height`).
  - `clipsai/media_editor/`: `MediaEditor.resize_video()` executing `AudioVideoFile` trims/crops via `ffmpeg`.
- **Reusable Algorithms & Architectural Patterns:**
  1. **TextTiling topic segmentation (`ClipFinder`)**: Group words into sentences/blocks, compute block-to-block cosine similarity (embedding or TF-IDF/keyword overlap), calculate **depth scores** at block boundaries (`depth = 0.5 * (left_peak - valley) + 0.5 * (right_peak - valley)`), and place topic cuts at depth peaks exceeding adaptive threshold `mean + k * std_dev`, then clamp to min/max clip durations without splitting words/sentences.
  2. **Scene + Active-Speaker Reframe (`resize`)**: Partition timeline by scene cuts first so camera pans do not bridge hard cuts; compute smoothed `Rect` crop windows per scene centered on active face/speaker; fall back to two-speaker or center framing when speaker changes rapidly.
- **Android-Unsuitable Dependencies:** Python `whisperx`, `pyannote.audio` (requires PyTorch + HF token), desktop `MTCNN`, `PySceneDetect`, `ffmpeg-python`, `libmagic`.
- **Native Kotlin / Android Replacements:**
  - `TranscriptSegmenter` (`engine/semantic-analysis` & `domain/clipping`): Pure-Kotlin TextTiling with deterministic TF-IDF / token-Jaccard fallback + optional mobile sentence embedding model.
  - `SceneBoundaryAnalyzer` (`engine/scene-detection`): Native `MediaMetadataRetriever` / `MediaCodec` luminance-histogram + frame similarity cut detection.
  - `AutoReframeEngine` (`engine/auto-reframe`): Temporal `TrackId` face/person tracking + MediaPipe/ML Kit + EMA/Savitzky-style crop smoothing outputting Media3 `MatrixTransformation` keyframes.
- **License Restrictions:** Clean MIT for Kimo's clean-room Kotlin TextTiling & smoothed scene-bounded crop architecture; preserve MIT attribution where applicable; do **not** bundle `pyannote` or GPL components.

---

## 3. `https://github.com/mutonby/openshorts`

- **Repository License:** Dual boundary — **Core application is MIT License**; **`cloud/` directory is governed by the restrictive OpenShorts Commercial License** (strictly excluded from inspection/adaptation).
- **Inspected Directory Layout & Modules:**
  - `main.py`: End-to-end orchestration (scene split, ASR, highlight detection, reframing, rendering).
  - `reframe_v2.py`: Dynamic `9:16` auto-reframe and face-centered / dual-speaker / screen-share layout switching.
  - `hook_placement.py`: Face/subject bounding box overlap checks (`mediapipe`, `ultralytics` YOLO) to keep hook text/captions inside non-occluding safe zones.
  - `clip_selection.py`: Transcript windowing, duration bounding, smart clip extraction.
  - `cloud/`: SaaS billing/key management (**EXCLUDED — Commercial License**).
- **Reusable Algorithms & Architectural Patterns:**
  1. **Face-aware safe-zone placement (`hook_placement`)**: Check vertical overlay/subtitle Y-bands against tracked face bounding boxes so captions automatically shift out of face regions.
  2. **Reframe layout state machine (`reframe_v2`)**: Distinguish single centered speaker vs wide/two-speaker split (`Two-Person Stacked`) vs B-roll/screen mode, preventing rapid layout flicker via dwell-time hysteresis.
- **Android-Unsuitable Dependencies:** `ultralytics` PyTorch YOLO, `faster_whisper` CTranslate2 Python bindings, `ffmpeg` CLI, Docker, `cloud/` commercial SaaS modules.
- **Native Kotlin / Android Replacements:**
  - MediaPipe Tasks / LiteRT / ML Kit face & object detection behind `VisionEngine` + `TemporalObjectTracker`.
  - `SafeZoneLayoutResolver` in `engine/auto-reframe` & `engine/subtitles` shifting caption bands cleanly around detected subject boxes.
- **License Restrictions:** **Never** read or adapt anything inside `cloud/`. Preserve MIT attribution for any MIT-inspired patterns; never bundle GPL/AGPL dependencies or ultralytics AGPL weights/code (ultralytics AGPL-3.0 code is unsuitable for Play commercial apps — use Apache-2.0 MediaPipe / LiteRT / TFLite models instead).

---

## 4. `https://github.com/OpenMontageInc/OpenMontage`

- **Repository License:** **GNU Affero General Public License v3.0 (`AGPL-3.0`)**.
- **Inspected Directory Layout & Modules:**
  - `pipeline_defs/`: Declarative YAML pipeline manifests defining multi-stage production playbooks and quality gates.
  - `skills/`: Markdown task playbooks guiding step execution.
  - `tools/`: `tools/tool_registry.py`, `tools/cost_tracker.py`, and 100+ Python scripts wrapping `ffprobe`, `whisper`, Remotion/HyperFrames, TTS, and cloud generation APIs.
- **Compliance & Reuse Ruling (CRITICAL):**
  - Because `OpenMontage` is licensed under **AGPL-3.0**, **zero source code, YAML manifests, or Python tool scripts from OpenMontage may be copied or directly translated into Kimo Editor** (AGPL-3.0 copyleft is incompatible with proprietary/Play Store distribution unless the entire app is licensed under AGPL-3.0).
- **Clean Architectural Lessons Only (100% Original Kotlin Design):**
  - Declarative multi-stage `EditPlan` schema separating planning from deterministic timeline execution (`Phase 13`).
  - Pre-execution resource/cost validation and post-render verification gates (`ExportOutputVerifier` + `ResourceCoordinator`, `Phase 15`).
- **Android-Unsuitable Dependencies:** Remotion/HyperFrames/Node.js, Python runtime, `ffprobe`, cloud API orchestrators, AGPL-3.0 codebase.

---

## 5. `https://github.com/FujiwaraChoki/supoclip`

- **Repository License:** **AGPL-3.0 / SupoClip Noncommercial Source License**.
- **Inspected Directory Layout & Modules (High-Level Only):**
  - `backend/src/` (`main.py`, `api/routes/`, `services/`, `repositories/`, `workers/`, `video_utils.py`): FastAPI + ARQ + Redis + PostgreSQL.
  - `frontend/`: Next.js + Tailwind + Prisma web studio.
  - `mcp/`: Model Context Protocol server.
- **Hard License Ban (CRITICAL):**
  - Per Master Mission rules: **"Do not copy SupoClip covered source into a commercial distribution without permission."**
  - **ZERO source code, formulas, prompts, or UI markup from SupoClip is copied or adapted.** All multi-factor clip scoring (`ClipScoringEngine`), karaoke caption styling, and vertical tracking in Kimo Editor are written 100% independently in clean Kotlin based on deterministic DSP/vision engineering principles and Kimo Editor's existing M0–M12 design.

---

## 6. Cross-Repository Synthesis -> Kotlin Native Migration Targets

| Capability | Reference Inspiration (Permissive / Clean-Room Only) | Native Kimo Kotlin Target |
|---|---|---|
| **Topic Segmentation (TextTiling)** | `ClipsAI` (`ClipFinder` MIT pattern) | `engine/semantic-analysis/TextTilingSegmenter.kt` (Kotlin depth-score segmentation + TF-IDF/keyword fallback + optional mobile embeddings) |
| **Scene & Shot Detection** | `ClipsAI` (`PySceneDetect` pattern) + Kimo `LocalMediaAnalyzer` | `engine/scene-detection/AdaptiveSceneDetector.kt` (histogram + MAD frame diff + gradual dissolve detector) |
| **Audio Loudness & VAD Peaks** | `PeakCut` audio spike pattern + Kimo `AudioPcmExtractor` / `SpeechNoiseCleanDsp` | `engine/audio-analysis/LocalAudioIntelligenceEngine.kt` (RMS, peak, clipping, noise floor, pauses, speech/music heuristic) |
| **Active-Speaker / Face Reframe & Safe Zones** | `ClipsAI` (`resize` MIT) + `OpenShorts` core (`reframe_v2` / `hook_placement` MIT patterns) | `engine/auto-reframe/AutoReframeEngine.kt` + `SafeZoneResolver.kt` (temporal `TrackId` + smoothed crop matrix + 2-person stacked layout) |
| **Word-Synced Captions & Burn-In** | Kimo M6/M8 `SubtitleStyleEngine` + `SubtitleBurnInOverlay` | `engine/subtitles/` + Media3 `OverlayEffect` (no FFmpeg/ASS needed) |
| **Multi-Stage Verified `EditPlan`** | Clean architectural pattern (`Phase 13`) | `domain/clipping/EditPlan.kt` + `PromptToEditPlanner.kt` (validated JSON schema + deterministic local fallback) |

*Note: Exact line-by-line source file inspections inside remote repos were bounded by web search access in this offline-first Android workspace; no source code lines were copied from AGPL/Noncommercial repositories.*

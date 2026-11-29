# Python-to-Kotlin Native Android Migration Blueprint (Phase 10)

This document maps every media intelligence, transcript segmentation, clipping, reframing, subtitle, and montage workflow inspected in the Phase 1 reference repositories (**PeakCut**, **ClipsAI**, **OpenShorts**, **OpenMontage**, **SupoClip**) to Kimo Editor's native Android / Kotlin architecture.

> **Zero-Python & Offline Guarantee:** Kimo Editor ships **no** embedded Python interpreter, no Flask/FastAPI server, no `subprocess` FFmpeg wrapper, and no mandatory cloud backend. Every analysis, ranking, reframing, timeline, subtitle, and MP4 export operation runs natively on Android via Kotlin Coroutines, MediaCodec/MediaExtractor, Media3 Transformer/ExoPlayer, Room, and optional on-device runtimes.

---

## 1. Subsystem-by-Subsystem Replacement Matrix

| Reference Capability (Python Stack) | Typical Python Dependency | Native Android / Kotlin Replacement in Kimo | Module / File |
|---|---|---|---|
| Media probing & metadata (`ffprobe`, `pymediainfo`) | `ffmpeg-python`, `moviepy` | `MediaExtractor` + `MediaMetadataRetriever` with VFR/rotation/integrity validation | `engine/mediaprobe/AndroidMediaProbeEngine.kt` |
| Audio PCM extraction & silence/energy analysis | `librosa`, `pydub`, `scipy.signal` | `MediaExtractor` + `MediaCodec` -> 16 kHz mono PCM + pure-Kotlin RMS/dB/ZCR/SNR/VAD/music-vs-speech DSP | `engine/audio-analysis/LocalAudioIntelligenceEngine.kt`, `core/audio/AudioPcmExtractor.kt` |
| Scene boundary & shot-cut detection | `PySceneDetect`, `cv2.calcHist` | Hardware-decoded frame sampling + HSV/luma histogram Bhattacharyya/L1 delta + block motion delta + abrupt/dissolve/fade classification | `engine/scene-detection/AdaptiveSceneDetector.kt` |
| Face / person / salient subject detection | `mediapipe` (Python), `ultralytics` YOLO, `dlib` | Lightweight on-device vision analyzer (skin-chroma & edge-saliency + Media3/Android `FaceDetector` + optional local Mirage ONNX/LiteRT pack) | `engine/vision/LocalVisionIntelligenceEngine.kt` |
| Multi-frame temporal subject tracking | `ByteTrack`, `DeepSORT`, `norfair` | Pure-Kotlin IoU + centroid velocity Kalman-style tracker with occlusion gap bridging and track-ID persistence | `engine/face-tracking/TemporalObjectTracker.kt` |
| Speech transcription & word timestamps | `faster-whisper`, `whisperx`, `vosk` | Offline Shruti ASR engine (`LocalShrutiAsrEngine`) + `UnifiedSpeechTranscriptionEngine` with VAD timestamp refinement | `core/asr/ShrutiAsrEngine.kt`, `engine/transcription/UnifiedSpeechTranscriptionEngine.kt` |
| Topic & semantic segmentation | `nltk` TextTiling, `sentence-transformers` | Pure-Kotlin `TextTilingSegmenter` (lexical block cosine similarity + depth-score valley picking + keyword extraction) | `engine/semantic-analysis/TextTilingSegmenter.kt` |
| Clip candidate generation & deduplication | Custom Python sliding windows / LLM prompts | Multi-signal boundary alignment (scene cuts, speech pauses, topic valleys, audio peaks) + IoU & Jaccard deduplicator | `engine/clipping/ClipCandidateGenerator.kt`, `engine/clipping/ClipDeduplicator.kt` |
| Explainable multi-factor clip scoring | Ad-hoc LLM JSON ranking / heuristics | Deterministic 10-factor weighted scoring (`ClipScoringEngine`) with 8 domain presets + human-readable positive/negative signal explanations | `engine/clip-ranking/ClipScoringEngine.kt` |
| Cross-video comparison & montage builder | `moviepy` `concatenate_videoclips` | `MultiVideoRankerAndMontageBuilder` (9 strategies: Best Overall, Story, Diversity, Chronological, etc.) with exact `(sourceAssetId, startMs, endMs)` provenance | `engine/clip-ranking/MultiVideoRankerAndMontageBuilder.kt` |
| Auto-reframe & active speaker crop | `clipsai.resize`, `cv2` crop smoothing | `AutoReframeEngine` (9:16, 16:9, 1:1, 4:5, 3:4, custom; face/person/speaker/two-person stacked/PiP; EMA + dead-zone stabilization; safe zones; manual override) | `engine/auto-reframe/AutoReframeEngine.kt` |
| Natural-language prompt-to-edit | OpenAI / Gemini Python agent scripts | `PromptToEditPlanner` + `EditPlanValidator` + `EditPlanToProjectBuilder` generating strictly typed, inspectable `EditPlan` objects offline | `engine/prompt-edit/PromptToEditPlanner.kt` |
| Subtitles (SRT/VTT import/export, karaoke burn-in) | `pysrt`, `ffmpeg` ASS filter | `SubtitleFormatter` (SRT/VTT import + export), `SubtitleStyleEngine` (9 animated presets + safe zones), Media3 `BitmapOverlay` burn-in | `core/asr/ShrutiAsrEngine.kt`, `core/subtitles/SubtitleStyleEngine.kt`, `core/export/BasicMediaExporter.kt` |
| Motion keyframes, easing, compositing, export | `ffmpeg` `filter_complex`, `Remotion` | `MotionCurveEvaluator` (Newton-Raphson Cubic Bezier + analytical damped Spring), `StudioEffectBuilder` (Media3 GL effects + `VideoCompositorSettings`), `BasicMediaExporter` | `core/motion/MotionCurveEvaluator.kt`, `core/rendering/StudioEffectBuilder.kt`, `core/export/BasicMediaExporter.kt` |

---

## 2. Model Format, Quantization & Tradeoffs

When optional local AI models are installed via the Model Marketplace:

| Task | Target Runtime Format | Quantization | Accuracy vs. Speed Tradeoff | Fallback When Model Not Installed |
|---|---|---|---|---|
| Offline Speech-to-Text (`shruti_hi_en_int8`, `whisper_tiny/base`) | ONNX / GGML / TFLite INT8 | INT8 dynamic/static | ~2.5x–4x faster than FP32 on ARM NEON, <1.5% WER delta on clean speech; ~65–240 MB disk | Explicit on-demand Model Download prompt (never fabricates fake dialogue) |
| Visual Subject / Segmentation (`mirage_v1`) | LiteRT (TFLite) / ONNX INT8/FP16 | FP16 (GPU/NNAPI) or INT8 (CPU) | INT8 keeps peak RAM <140 MB on 4 GB devices; FP16 preserves sharper mask edges on 8+ GB devices | Native Android `FaceDetector` + luminance/chroma saliency + optical-block motion tracker |
| Offline Subtitle Translation (`indic_trans_lite`) | Quantized seq2seq / phrase table | INT8 | Minimal memory footprint (<90 MB); handles common creator phrases offline | Explicit model download prompt or manual translation editing |
| Audio Noise Cleaning | Pure-Kotlin spectral gate + voice EQ (`StudioAudioDsp`) | FP32 PCM streaming | Zero model download required; deterministic real-time processing with <15 MB buffer overhead | Always available natively |

---

## 3. Native Memory & JNI Ownership Rules

1. **Bounded Buffer Lifetimes:** Decoded `Bitmap` frames sampled during scene/vision analysis are downscaled to analysis resolution (e.g., max 320px edge) and explicitly recycled immediately after feature extraction. Never accumulate raw bitmaps across a video.
2. **Sequential Multi-Video Decoding:** `ResourceCoordinator` enforces bounded analysis concurrency (default 1 video decoded at a time on <=6 GB RAM devices) so `MediaCodec` hardware decoder instances are never exhausted (`MediaCodec.CodecException` prevention).
3. **Explicit Resource Release:** Every `MediaExtractor`, `MediaMetadataRetriever`, `MediaCodec`, and `ParcelFileDescriptor` is opened inside `try/finally` or `.use {}` blocks on `Dispatchers.IO`.
4. **JNI / Model Session Lifecycle:** `ModelLifecycleManager` tracks loaded runtime handles, validates available RAM before loading, unloads idle models on `onTrimMemory`, and rejects loading when device memory headroom is insufficient.
5. **Atomic Model Verification:** Downloads stream to `.part` temporary files, verify SHA-256 checksums (or declared verification digest) and minimum payload size, and atomically rename into `files/models/<category>/<modelId>/`.

---

## 4. Determinism & Reproducibility Contract

- All heuristic and scoring stages (`AdaptiveSceneDetector`, `LocalAudioIntelligenceEngine`, `TextTilingSegmenter`, `ClipCandidateGenerator`, `ClipDeduplicator`, `ClipScoringEngine`, `AutoReframeEngine`, `PromptToEditPlanner`) are **pure, deterministic Kotlin functions** over their inputs.
- Re-running scoring or ranking with identical weights and bundles yields identical candidate ordering, timestamps, and score breakdowns.
- Every generated `EditPlan` is strictly validated by `EditPlanValidator` and contains only declarative timeline instructions—no shell strings, no FFmpeg CLI injection, and no dynamic code execution.

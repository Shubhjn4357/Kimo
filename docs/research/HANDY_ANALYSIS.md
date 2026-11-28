# Handy Upstream Audit

- **Repository**: `https://github.com/cjpais/Handy.git`
- **Audited Commit SHA**: `e95d488805ed95268f5f0e7482b806c4d9851d51` (2026-11-27)
- **License**: MIT (`third_party/upstream/handy/LICENSE`)
- **Upstream Tech Stack**: Rust + Tauri desktop app + React/TypeScript frontend.

---

## 1. Architecture Map

```text
handy/
├── src-tauri/src/
│   ├── audio_toolkit/
│   │   ├── chunking.rs          # Pause-based long-form chunk planner (5–40s, lookahead 5s, join_transcripts)
│   │   ├── vad/smoothed.rs      # Hysteresis-smoothed VAD (prefill, onset, hangover frames)
│   │   └── audio/               # Decode, resample, visualizer primitives
│   ├── managers/model/
│   │   └── download.rs          # Resumable HTTP downloader, RateMeter, stall timeout, SHA-256 verification
│   ├── engine_supervisor/       # Worker lifecycle supervision & cancellation protocols
│   └── catalog/catalog.json     # Structured model metadata catalog schema
└── src/                         # Tauri React UI (excluded from Android)
```

---

## 2. Reusable Algorithms & Lifecycle Patterns

| Upstream File | Pattern / Algorithm | Android Adaptation (`Kimo Editor`) | Milestone |
|---|---|---|---|
| `audio_toolkit/vad/smoothed.rs` | `SmoothedVad` state machine (`prefill_frames`, `onset_frames`, `hangover_frames`) preventing clipped word starts/tails | Port to Kotlin in `core/audio`; used both for ASR segmentation and **Auto Noise Clean** speech-gate smoothing so speech tails are never chopped | `M6`, `M9` |
| `audio_toolkit/chunking.rs` | `speech_segments` -> `cut_candidates` -> `plan_cuts` (30s target, 5–40s bounds, quietest pause midpoint), plus `join_transcripts()` handling spaced vs unspaced scripts | Port to Kotlin for long video/audio transcription pipelines (`>40s` clips) preserving exact microsecond sample offsets | `M6` |
| `managers/model/download.rs` | `RateMeter` trailing 5s window, `Content-Range` offset check, `200` vs `206` handling, `416` EOF edge case, `.part` partial file resume, 64KB chunked SHA-256 verification deleting corrupted files | Implement in Kotlin using `OkHttp` + `WorkManager` + `MessageDigest("SHA-256")` inside `core/model-manager` | `M5` |
| `engine_supervisor/` | Single serialized worker supervision, explicit load/unload & crash recovery | Implement via `ModelLifecycleCoordinator` with `Mutex` + bounded `Dispatchers.Default.limitedParallelism(1)` | `M5`, `M10` |

---

## 3. Android Compatibility Assessment
- **Desktop Components Excluded**: Tauri IPC, WebKit, Swift/Apple Intelligence bridges, Windows/macOS paste hooks, and desktop React UI are **not** used.
- **TTS Note**: Confirmed Handy only performs speech-to-text; Kimo Editor implements voiceover synthesis using Android's offline-capable `TextToSpeech` API behind `TtsEngine` (`M9`).

# On-Device Model Benchmark & Capability Report (Phase 19)

> **Transparency Notice:** Real-time factors (RTF), latency (ms), and thermal curves vary substantially across SoCs (Snapdragon, Dimensity, Exynos, Tensor). Because this cloud build container has no physical Android NPU/GPU hardware attached, **no synthetic or fabricated benchmark numbers are invented below**. This report documents exact model specifications, device-tier routing logic, and the physical-device benchmark protocol.

## 1. Local Model Catalog & Quantization Profiles

| Model ID | Task | Quantization / Format | Approx. Disk Size | Recommended Min RAM | License |
|---|---|---|---|---|---|
| `shruti_hi_en_int8` | Offline Speech-to-Text (Hindi / English / Hinglish) | INT8 Data Weights | ~88 MB | 3 GB | Apache-2.0 |
| `whisper_tiny_int8` | Lightweight Multilingual Speech-to-Text | INT8 Quantized | ~75 MB | 2 GB | MIT |
| `whisper_base_int8` | Balanced Multilingual Speech-to-Text | INT8 Quantized | ~145 MB | 4 GB | MIT |
| `indic_trans_lite` | Offline Subtitle Translation | INT8 Quantized | ~92 MB | 3 GB | MIT |
| `mirage_v1` | Visual Subject & Framing Assist | INT8 / FP16 | ~48 MB | 3 GB | Apache-2.0 |
| Deterministic Built-In Suite | Scene Cut, Audio DSP, TextTiling, Scoring, Auto-Reframe, Prompt Planner | Native Kotlin (0 MB extra) | 0 MB | 2 GB | First-Party |

## 2. Automatic Device Tier Recommendation Logic (`ModelRecommendationEngine`)

- **Good (Low-RAM / Budget <= 4 GB RAM):** Recommends lightweight INT8 models (`whisper_tiny_int8` / `shruti_hi_en_int8`), single-worker analysis concurrency (`1` active video), and standard frame sampling.
- **Recommended (Mid-Range 6–8 GB RAM):** Recommends balanced INT8/FP16 models (`shruti_hi_en_int8`, `whisper_base_int8`, `mirage_v1`) with adaptive thermal throttling.
- **Best (Flagship >= 8 GB RAM + High Free Storage):** Supports full multilingual models + detailed frame sampling + bounded 2-worker concurrency when thermally cool.

## 3. Physical Hardware Benchmark Protocol

To populate hardware-verified numbers before Play release, run on 3 reference devices (4 GB ARM64, 6 GB ARM64, 12 GB ARM64) in Airplane Mode:
1. Measure ASR Real-Time Factor (`audio_duration_s / transcribe_time_s`) on 60s clean speech & noisy speech clips.
2. Measure peak RSS memory (`adb shell dumpsys meminfo com.aistudio.brandmotion.kxmpzq`) during 3-video sequential analysis.
3. Verify zero `OutOfMemoryError` and clean `onTrimMemory` model unloading under memory pressure.

# Third-Party Open-Source Notices — Kimo Editor

Kimo Editor uses the following open-source libraries, fonts, and clean-room architectural inspirations. All licenses are respected and preserved below.

---

## AndroidX & Jetpack Libraries
- **AndroidX Core KTX, Activity Compose, Lifecycle, Navigation Compose, Room, DataStore, ExifInterface**
  - Copyright © The Android Open Source Project
  - License: Apache License 2.0 (`https://www.apache.org/licenses/LICENSE-2.0`)

## Jetpack Compose & Material 3
- **androidx.compose.ui, androidx.compose.material3, androidx.compose.material:material-icons-extended**
  - Copyright © The Android Open Source Project
  - License: Apache License 2.0 (`https://www.apache.org/licenses/LICENSE-2.0`)

## AndroidX Media3 (`1.11.1`)
- **media3-common, media3-exoplayer, media3-transformer, media3-effect, media3-ui-compose**
  - Copyright © The Android Open Source Project
  - License: Apache License 2.0 (`https://www.apache.org/licenses/LICENSE-2.0`)

## Kotlin & Kotlinx
- **Kotlin Standard Library, Kotlinx Coroutines, Kotlinx Serialization JSON**
  - Copyright © JetBrains s.r.o. and Kotlin Programming Language contributors
  - License: Apache License 2.0 (`https://www.apache.org/licenses/LICENSE-2.0`)

## Image Loading & Networking
- **Coil (`io.coil-kt:coil-compose`)**
  - Copyright © Coil Contributors
  - License: Apache License 2.0 (`https://www.apache.org/licenses/LICENSE-2.0`)
- **OkHttp (`com.squareup.okhttp3:okhttp`)**
  - Copyright © Square, Inc.
  - License: Apache License 2.0 (`https://www.apache.org/licenses/LICENSE-2.0`)

## Firebase Android SDKs
- **Firebase AI Logic (`firebase-ai`), Firebase App Check (`firebase-appcheck-recaptcha`, `firebase-appcheck-debug`)**
  - Copyright © Google LLC
  - License: Apache License 2.0 (`https://www.apache.org/licenses/LICENSE-2.0`)

## Bundled Typography (Google Fonts)
- **Space Grotesk** — SIL Open Font License 1.1 (`OFL-1.1`)
- **Plus Jakarta Sans** — SIL Open Font License 1.1 (`OFL-1.1`)
- **JetBrains Mono** — SIL Open Font License 1.1 (`OFL-1.1`)
- **Noto Sans Devanagari** — SIL Open Font License 1.1 (`OFL-1.1`)

## Clean-Room Architecture & DSP References
- **OpenMotion-inspired keyframe solver:** Clean-room pure-Kotlin implementation of cubic-bezier Newton-Raphson interpolation, analytical damped harmonic spring curves, transition fades, and speed ramps (`MotionCurveEvaluator.kt`).
- **Offline Speech Noise Clean DSP (`SpeechNoiseCleanDsp.kt`):** Clean-room pure-Kotlin implementation of biquad high-pass filtering, symmetric-envelope adaptive VAD noise gating, vocal presence peaking EQ, soft-knee compression, tanh brickwall limiting, pitch/voice character shaping, and LUFS normalization.
- **Offline Multi-Video Intelligence, TextTiling, Clip Scoring, Auto-Reframe & Prompt Planner:** Clean-room pure-Kotlin implementations (`AdaptiveSceneDetector`, `LocalAudioIntelligenceEngine`, `LocalVisionIntelligenceEngine`, `TemporalObjectTracker`, `TextTilingSegmenter`, `ClipCandidateGenerator`, `ClipDeduplicator`, `ClipScoringEngine`, `MultiVideoRankerAndMontageBuilder`, `AutoReframeEngine`, `PromptToEditPlanner`) containing **zero** Python code, **zero** AGPL code, and **zero** noncommercial dependencies.
- **Optional Downloadable On-Device Model Weights:** Explicitly user-consented, SHA-256 verified data-only weights (`Apache-2.0` / `MIT` open weights) stored privately inside app storage without dynamic executable code loading.

## Testing Libraries (Test Scope Only)
- **JUnit 4** — Eclipse Public License 1.0
- **Robolectric** — MIT / Apache License 2.0
- **Kotlinx Coroutines Test** — Apache License 2.0

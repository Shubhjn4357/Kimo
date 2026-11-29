# Kimo Editor — Licensing & Attribution Register (Phase 0)

**Date:** 2026-11-28  
**Canonical Notice File:** `/THIRD_PARTY_NOTICES.md`  
**Prior Audit:** `/docs/THIRD_PARTY_LICENSES.md`

---

## 1. Runtime Dependencies (Bundled in APK)

| Dependency / Group | License | Attribution / Compliance Obligation | Verification Status |
|---|---|---|---|
| AndroidX (`core-ktx`, `activity-compose`, `lifecycle-*`, `navigation-compose`, `room-*`, `datastore-preferences`, `exifinterface`) | **Apache-2.0** | Standard Apache-2.0 attribution in `THIRD_PARTY_NOTICES.md` | Verified |
| Jetpack Compose & Material 3 (`ui`, `ui-graphics`, `material3`, `material-icons-*`) | **Apache-2.0** | Standard Apache-2.0 attribution | Verified |
| AndroidX Media3 (`common`, `exoplayer`, `transformer`, `effect`, `ui-compose` `1.11.1`) | **Apache-2.0** | Standard Apache-2.0 attribution | Verified |
| Kotlin Stdlib, Kotlinx Coroutines (`1.10.2`), Kotlinx Serialization (`1.8.0`) | **Apache-2.0** | JetBrains attribution preserved | Verified |
| Coil (`io.coil-kt:coil-compose:2.7.0`) | **Apache-2.0** | Coil Contributors attribution preserved | Verified |
| OkHttp (`com.squareup.okhttp3:okhttp:4.10.0`) | **Apache-2.0** | Square, Inc. attribution preserved | Verified |
| Firebase Android SDKs (`firebase-ai`, `firebase-appcheck-recaptcha`, `firebase-appcheck-debug`) | **Apache-2.0** | Google LLC attribution + Firebase terms | Verified |

---

## 2. Bundled Assets & Fonts

| Asset | Source | License | Obligation |
|---|---|---|---|
| `space_grotesk.ttf` | Google Fonts (`font-util`) | **SIL Open Font License 1.1 (`OFL-1.1`)** | Font files & OFL notice preserved |
| `plus_jakarta_sans.ttf` | Google Fonts (`font-util`) | **SIL OFL 1.1** | Font files & OFL notice preserved |
| `jetbrains_mono.ttf` | Google Fonts (`font-util`) | **SIL OFL 1.1** | Font files & OFL notice preserved |
| `noto_sans_devanagari.ttf` | Google Fonts (`font-util`) | **SIL OFL 1.1** | Font files & OFL notice preserved |

---

## 3. Clean-Room & Prior Upstream References (`M0` Audit)

| Component / Reference | Upstream URL | Commit / Version | License | Status in Kimo Editor |
|---|---|---|---|---|
| **OpenMotion** | `https://github.com/Yuan-ManX/open-motion` | `1c93d99b064e8674f244a8f24227358ec6f61618` | **MIT** | Clean-room Kotlin port (`MotionCurveEvaluator.kt`, presets); no Node/Chromium bundled |
| **Cicada** | `https://github.com/wquguru/cicada` | `be9785d562dfcfd22e3d1753a991400c5781f330` | **Apache-2.0** | Clean-room DSP pattern (`SpeechNoiseCleanDsp.kt` percentile gate) |
| **Handy** | `https://github.com/cjpais/Handy` | `e95d488805ed95268f5f0e7482b806c4d9851d51` | **MIT** | Clean-room VAD hysteresis (`AudioPcmExtractor.kt`) & download patterns |
| **Shruti (Weights & Reference)** | `https://github.com/udgamlabs/shruti` | `68a8d77e88e58ed1201cc20a9c4adc5d9750723f` | **Apache-2.0** | Downloaded on-demand only; never bundled in APK |
| **Mirage (Weights & Reference)** | `https://huggingface.co/Cactus-Compute/mirage` | v1.0 | **Apache-2.0** | Downloaded on-demand only; verify exact model card & SHA-256 |
| **OPUS-MT (`en-hi`)** | `https://huggingface.co/Helsinki-NLP/opus-mt-en-hi` | `1.0-int8` (planned) | **CC-BY-4.0 / MIT** | Downloaded on-demand only; requires verified binary URL + license display |

---

## 4. Test-Scope Dependencies (Excluded from Release APK)

- **JUnit 4 (`4.13.2`)** — Eclipse Public License 1.0 (EPL-1.0)
- **Robolectric (`4.16.1`)** — MIT / Apache-2.0
- **Kotlinx Coroutines Test (`1.10.2`)** — Apache-2.0
- **AndroidX Test (`core`, `runner`, `junit`, `espresso-core`)** — Apache-2.0

---

## 5. Phase 1 Reference Repository License Rulings (Verified)

Per Master Mission rules and Phase 1 inspection (`docs/reference-repository-analysis.md`):

| Repository | Verified License | Ruling for Kimo Editor |
|---|---|---|
| **`https://github.com/haziqahmedqasmi/PeakCut`** | **MIT License** (studio fonts SIL OFL 1.1) | Algorithmic audio/rolling-peak inspiration permitted cleanly in Kotlin; no Python/FastAPI/`yt-dlp`/`ffmpeg` bundled. Preserve MIT notice if referenced. |
| **`https://github.com/ClipsAI/clipsai`** | **MIT License** (external `whisperx`/`pyannote` models separate) | Clean-room Kotlin **TextTiling** segmentation & scene-bounded smoothed crop inspiration permitted cleanly; do not bundle `pyannote` or Python libs. Preserve MIT notice. |
| **`https://github.com/mutonby/openshorts`** | **MIT License** (core) / **OpenShorts Commercial License** (`cloud/` dir) | **STRICTLY EXCLUDE `cloud/`**. Do not bundle AGPL `ultralytics` weights/runtime. Safe-zone & reframe layout state-machine patterns implemented cleanly in Kotlin using Apache-2.0 Android/MediaPipe/LiteRT components. |
| **`https://github.com/OpenMontageInc/OpenMontage`** | **GNU AGPL-3.0** | **COPyleft BLOCK**: Do **NOT** copy, translate, or adapt OpenMontage source code, manifests, or tool scripts into Kimo Editor. Only high-level clean architectural concepts (verified JSON edit plan & quality gates) designed independently in Kotlin. |
| **`https://github.com/FujiwaraChoki/supoclip`** | **AGPL-3.0 / SupoClip Noncommercial Source License** | **HARD BAN**: Do **NOT** copy or adapt any SupoClip covered source code into Kimo Editor without explicit permission. |

**Play Policy & Runtime Compliance Rule:**
- Never download executable native libraries (`.so`, `.dex`, `.jar`) dynamically at runtime (Google Play DCL ban). All native runtimes (LiteRT, MediaPipe, ONNX Runtime Mobile, OpenCV, sherpa-onnx, JNI C++) must be packaged inside the signed APK and attributed here and in `THIRD_PARTY_NOTICES.md`.

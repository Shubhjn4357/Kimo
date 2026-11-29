# Kimo Editor — Dependency & Integration Matrix (Phase 0)

**Date:** 2026-11-28  
**Build Configuration:** `/gradle/libs.versions.toml`, `/app/build.gradle.kts`, `/app/src/main/AndroidManifest.xml`

---

## 1. Gradle & Android Platform Integrations

| Integration | Artifact / Version | Current Usage | Target Phase Upgrade / Note |
|---|---|---|---|
| **AGP & Kotlin** | AGP `9.1.1`, Kotlin `2.4.21`, KSP `2.3.5` | Built-in Kotlin support, Compose compiler, Serialization, Room KSP | Keep versions pinned; avoid wrapper (`gradlew`) |
| **Jetpack Compose + Material 3** | Compose BOM `2024.09.00`, Activity Compose `1.10.1` | All UI screens, Canvas, Drawers, Dynamic Color M3 theme | Add Adaptive/Clip Studio screens cleanly (Phase 16) |
| **Navigation Compose** | `androidx.navigation:navigation-compose:2.8.9` | Type-safe `@Serializable` routes (`KimoRoutes.kt`) | Add Clip Studio routes without disrupting existing tabs |
| **AndroidX Media3** | `1.11.1` (`common`, `exoplayer`, `transformer`, `effect`, `ui-compose`) | `CompositionPlayer` preview, `Transformer` export, `OverlayEffect`, `BaseAudioProcessor`, `SonicAudioProcessor` | Extend for auto-reframe dynamic matrix crops, transitions, proxy rendering (Phases 11, 14) |
| **Room Persistence** | `2.7.0` (`runtime`, `ktx`, `compiler` via KSP) | `KimoDatabase` v1 (`projects`, `model_registry`, `ai_cache`) | Upgrade to proper versioned migrations + tables for `MediaAsset`, sessions, tracks, transcripts, candidates, scores, edit plans, exports (Phases 3, 17) |
| **Preferences DataStore** | `androidx.datastore:datastore-preferences:1.1.7` | `SettingsRepository` (`kimo_settings`) | Add cache storage limits & Clip Studio preferences (Phase 17) |
| **Networking** | `com.squareup.okhttp3:okhttp:4.10.0` | `ModelDownloadManager` HTTP `Range` downloads | Pair with `WorkManager` + foreground download notifications (Phase 9) |
| **Image Loading** | `io.coil-kt:coil-compose:2.7.0` | Asset & thumbnail display | Preserve; pair with bounded memory disk cache |
| **Serialization & Coroutines** | `kotlinx-serialization-json:1.8.0`, `kotlinx-coroutines-android:1.10.2` | Project JSON, AI cache, `EditPlan` schema | Add `EditPlan`, `ClipScore`, and checkpoint serialization |
| **ExifInterface** | `androidx.exifinterface:exifinterface:1.4.0` | Image orientation inspection during import | Keep in `engine/media-probe` |
| **Firebase AI Logic & App Check** | Firebase BOM `35.1.0` (`firebase-ai`, `firebase-appcheck-recaptcha`, `firebase-appcheck-debug`) | Optional `gemini-3.8-flash` vision/ASR/translation assist with automatic local fallback | Preserve as strictly optional enhancement; never required offline |
| **WorkManager** | *Not yet added to `libs.versions.toml` / `app/build.gradle.kts`* | Missing (`ModelDownloadManager` uses `CoroutineScope`) | Add `androidx.work:work-runtime-ktx` in Phase 8/9 & Phase 15 |
| **On-Device ML / CV Runtimes** | *Not yet added* | Pure-Kotlin heuristics (`LocalMediaAnalyzer`, `LocalShrutiAsrEngine`, `LocalOfflineSubtitleTranslator`) | Evaluate & integrate Play-compliant LiteRT / MediaPipe Tasks / ML Kit / ONNX Runtime Mobile / sherpa-onnx adapters behind engine interfaces (Phases 4, 8–10) |
| **Unused / Commented in `build.gradle.kts`** | `accompanist-permissions`, `camera-*`, `retrofit`, `moshi`, `play-services-location`, `firebase-firestore`, `firebase-auth`, `credentials` | Commented out to keep APK minimal | Keep disabled unless explicitly needed |

---

## 2. Permissions & Hardware Capability Matrix (`AndroidManifest.xml`)

| Manifest Entry | Type | Current Use | Play Policy Compliance |
|---|---|---|---|
| `android.permission.INTERNET` | Normal | Model weight downloads & optional Gemini assist | Compliant |
| `android.permission.ACCESS_NETWORK_STATE` | Normal | Wi-Fi-only gating & offline detection | Compliant |
| `android.permission.RECORD_AUDIO` | Runtime (Dangerous) | Reserved for voice capture; gated appropriately | Compliant |
| `<queries> RECOGNIZE_SPEECH` | Query | System speech recognition lookup | Compliant |
| `FileProvider` (`${applicationId}.fileprovider`) | Component | Sharing exported MP4s & documents safely | Compliant |
| `READ_EXTERNAL_STORAGE` / `READ_MEDIA_IMAGES` / `READ_MEDIA_VIDEO` | **ABSENT** | Uses `PickVisualMedia`, `PickMultipleVisualMedia`, SAF `OpenMultipleDocuments` / `OpenDocumentTree` | **100% Play Photo Picker compliant** |

---

## 3. Model Catalog & Integration Matrix (`ModelRegistryRepository.kt`)

| Model ID | Name & Provider | Category | Size | Checksum Status (`expectedSha256`) | Current Execution Backend | Phase 8–10 Target |
|---|---|---|---|---|---|---|
| `mirage_v1` | Mirage Vision & Segmentation (Cactus Compute) | `VISION` | `21.6 MB` | `null` (length-64 check only — needs pinned Hub revision SHA) | Pure-Kotlin pixel gradient saliency fallback (`LocalMediaAnalyzer`) | Pinned SHA-256 + LiteRT/Cactus vision/segmentation adapter + `RECOMMENDED` tier |
| `shruti_hi_en` | Shruti Hindi + English + Hinglish (Udgam Labs) | `SPEECH_TO_TEXT` | `29.5 MB` | Pinned (`b189e954...3d7065`) | Pure-Kotlin `AudioPcmExtractor` VAD + script aligner (zero fake captions) | Native ASR adapter (Whisper/sherpa-onnx/Cactus) + `RECOMMENDED` tier |
| `shruti_mr` | Shruti Marathi + English (Udgam Labs) | `SPEECH_TO_TEXT` | `29.6 MB` | Pinned (`f51a9294...df5bb05`) | Pure-Kotlin VAD + script aligner | Same native ASR interface |
| `shruti_ta` | Shruti Tamil + English (Udgam Labs) | `SPEECH_TO_TEXT` | `29.6 MB` | Pinned (`8202f454...a4dec8`) | Pure-Kotlin VAD + script aligner | Same native ASR interface |
| `shruti_bn` | Shruti Bengali + English (Udgam Labs) | `SPEECH_TO_TEXT` | `29.6 MB` | Pinned (`0a423c25...a7c572`) | Pure-Kotlin VAD + script aligner | Same native ASR interface |
| `opus_mt_en_hi` | OPUS-MT English ↔ Hindi Pack (Helsinki-NLP) | `TRANSLATION` | `48.0 MB` | `null` (**URL points to repo page, not concrete `.onnx`/archive binary**) | Pure-Kotlin Devanagari↔Hinglish transliterator + lexicons | Real quantized NMT artifact URL + pinned SHA-256 + ONNX/ML Kit fallback |
| `android_offline_tts` | System Offline Voice Synthesis | `TEXT_TO_SPEECH` | `0.0 MB` | System engine (`system://tts`) | `OfflineTtsVoiceoverEngine` (`TextToSpeech.synthesizeToFile` + cadence WAV fallback) | Add per-language voice pack checks & recommendations |
| *(Missing)* | Detection / Face / Person Tracking / Segmentation / Embeddings / Depth / Instruction LLM | `VISION`, `SEGMENTATION`, `EMBEDDING`, `INSTRUCTION_LLM`, `DEPTH` | TBD | To be pinned per verified artifact | Currently absent from `ModelCatalog` | Add `GOOD` / `RECOMMENDED` / `BEST` marketplace entries in Phase 8 |

---

## 4. Bundled Typography Assets (`app/src/main/res/font/`)

All 4 fonts were downloaded locally via `font-util` (zero runtime Google Fonts network dependency):
- `space_grotesk.ttf`
- `plus_jakarta_sans.ttf`
- `jetbrains_mono.ttf`
- `noto_sans_devanagari.ttf`

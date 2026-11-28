# Kimo Editor

**Kimo Editor** is an offline-first native Android brand-motion and multi-track video editing studio built with **Kotlin**, **Jetpack Compose**, **Material 3**, and **Android Media3 (`1.11.1`)**.

It brings multi-track NLE precision, OpenMotion-inspired keyframe animation, offline speech noise reduction, bilingual Hindi/English/Hinglish subtitles, offline TTS voiceovers, and hardware-probed MP4 export directly to Android devices (`arm64-v8a`)—without uploading user media to the cloud.

---

## Key Features

- **Clean Media Upload & One-Tap Auto-Edit (`Import` vs `Clip Video`):**
  - Zero-permission Android Photo Picker & SAF multi-file upload inside a clean dashed-border upload drawer.
  - Horizontal swipeable selected media strip with two-tap reveal-trash removal.
  - Choose **Import** for direct raw placement on the timeline, or **Clip Video** to run a cancellable multi-stage pipeline with live timelapse & ETA that automatically applies smart framing, motion keyframes, color polish, Auto Noise Clean, and editable subtitles.
- **Dynamic Layer-by-Layer Multi-Track Timeline:**
  - Displays only populated track layers dynamically (grows as you add media inline on a row or stack new layers on top).
  - Touch-and-hold drag-and-drop across rows (or upward above row 0 to auto-stack onto a new overlay layer), trim handles, split at playhead, duplicate, speed control (`0.5x–2.0x`), magnetic snapping, and 60-step Undo/Redo.
- **Interactive Video Canvas & Contextual Dock:**
  - Tap to select video, image/overlay, text, or subtitle assets directly on the live preview canvas.
  - Pan, pinch-zoom, rotate with magnetic center crosshairs, expand/shrink via 4 corner resize handles, or delete in one tap.
  - Asset-contextual bottom tab bar adapts automatically to the selected asset type (with a quick toggle back to global project tools) and opens tool controls in elevated floating cards above the bottom bar.
- **Motion Engine & Brand Kit:**
  - Microsecond-accurate cubic-bezier and damped harmonic spring interpolation (`MotionCurveEvaluator`) with procedural presets (`Ken Burns`, `Zoom Focus`, `Pull Reveal`, `Spring Pop`, `3D Float`, `Pulse`) and real Media3 GL effects.
  - Persistent offline Brand Kit with custom colors, local typography, and zero-permission logo watermarking.
- **Offline Auto Noise Clean DSP, Audio Mixer & TTS Voiceover:**
  - 5-stage offline speech DSP (`SpeechNoiseCleanDsp`: 95 Hz high-pass rumble filter, adaptive VAD background-voice gate, 2.8 kHz presence EQ, soft-knee compressor + brickwall limiter, LUFS normalization) running identically in `CompositionPlayer` preview and `Transformer` export via `KimoSpeechAudioProcessor`.
  - Live A/B Compare (Listen Raw), per-track volume/mute mixer, automatic background ducking during voiceover, and 100% offline Android `TextToSpeech` WAV narration synthesis.
- **Offline Subtitles, Bilingual Translation & Burn-In Studio:**
  - Offline speech window detection & script alignment (`LocalShrutiAsrEngine`), optional Gemini 3.8 Flash assist via Firebase AI Logic with automatic offline fallback.
  - Offline Devanagari ↔ Hinglish transliteration and bilingual lexicons (`Original` / `Translated` / `Bilingual`), 6 animated caption templates (including word-by-word karaoke), MP4 hardware burn-in (`SubtitleBurnInOverlay`), and `.SRT`/`.VTT` SAF export.
- **Production Export Studio (`M10`):**
  - Live `MediaCodecList` hardware encoder probing (H.264 / HEVC, 720p / 1080p / 4K, 24 / 30 / 60fps) with automatic safe fallbacks, bitrate & file-size estimation, ETA progress, post-render `MediaExtractor` MP4 stream verification, Gallery save (`MediaStore`), and `FileProvider` share.

---

## Tech Stack & Architecture

- **Language & UI:** Kotlin, Jetpack Compose, Material 3 (Dark Studio + optional Material You dynamic color), Navigation Compose (`@Serializable` routes)
- **Media & Rendering:** AndroidX Media3 `1.11.1` (`CompositionPlayer`, `PlayerSurface`, `Transformer`, `DefaultEncoderFactory`, `Effects`, `BitmapOverlay`, `BaseAudioProcessor`)
- **Local Persistence:** Room (projects, model registry, AI analysis cache) + DataStore Preferences
- **Optional Cloud Assist:** Firebase AI Logic (`ai_logic` + App Check) with automatic offline local fallback
- **Target Platform:** `arm64-v8a` (`minSdk = 24`, `targetSdk = 36`, `compileSdk = 36.1`)

---

## Building Locally

Requires **JDK 21**, **Gradle 9.3.1**, and **Android SDK 36.1**.

```bash
# Run pure-JVM unit tests (Timeline, Motion, AI/Model Manager, ASR, Translation, Subtitles, DSP, Export, Upload UX)
gradle :app:testDebugUnitTest \
  --tests com.kimo.M11UploadAndQaUnitTest \
  --tests com.kimo.M10ExportPipelineUnitTest \
  --tests com.kimo.StudioEditorUxUnitTest \
  --tests com.kimo.M9AudioDspAndTimelineViewModelUnitTest \
  --tests com.kimo.M8SubtitleStudioUnitTest \
  --tests com.kimo.M7OfflineTranslationUnitTest \
  --tests com.kimo.M6ShrutiAsrSubtitleUnitTest \
  --tests com.kimo.M5AiAndModelManagerUnitTest \
  --tests com.kimo.TimelineKeyframeEngineUnitTest

# Build debug APK
gradle :app:assembleDebug
```

---

## GitHub Actions Release Pipeline (`arm64-v8a`)

`.github/workflows/build.yaml` runs unit tests, builds a signed `arm64-v8a` release APK, verifies the APK signature via `apksigner`, and publishes the `.apk` + `.sha256` checksum to **GitHub Releases** on pushes to `main`, `v*` tags, or manual `workflow_dispatch`.

### One-Time Persistent Keystore Setup (Consistent Fingerprint Across Releases)

To ensure every release APK has the **exact same SHA-256 signing certificate fingerprint** (so updates install cleanly over previous versions) without exposing your private key in git:

1. Generate one persistent `upload` keystore locally:
   ```bash
   keytool -genkeypair -v \
     -keystore my-upload-key.jks \
     -storetype PKCS12 \
     -keyalg RSA -keysize 2048 \
     -validity 10000 \
     -alias upload
   ```
2. Base64-encode the keystore:
   ```bash
   base64 -w 0 my-upload-key.jks
   ```
3. In your GitHub repository, go to **Settings → Secrets and variables → Actions** and add:
   - `RELEASE_KEYSTORE_BASE64` — the base64 output from step 2
   - `RELEASE_STORE_PASSWORD` — your keystore password
   - `RELEASE_KEY_PASSWORD` — your `upload` key password

---

## Privacy & Google Play Policy Compliance

- **Zero broad storage permissions:** Uses Android Photo Picker (`PickMultipleVisualMedia`), Storage Access Framework (`OpenMultipleDocuments`, `CreateDocument`), and scoped `MediaStore` — never requests `READ_EXTERNAL_STORAGE`, `READ_MEDIA_IMAGES`, or `READ_MEDIA_VIDEO`.
- **No dynamic executable code loading:** Optional local AI model downloads store verified data weights only (SHA-256 checked in app-private storage).
- **Offline-first core:** All editing, audio noise cleaning, subtitle generation, translation, voiceover synthesis, and MP4 export work completely offline.

See [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md) for open-source attributions and [`docs/FINAL_QA_REPORT.md`](docs/FINAL_QA_REPORT.md) for full verification evidence.

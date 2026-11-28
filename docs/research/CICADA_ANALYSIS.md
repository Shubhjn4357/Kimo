# Cicada Upstream Audit

- **Repository**: `https://github.com/wquguru/cicada.git`
- **Audited Commit SHA**: `be9785d562dfcfd22e3d1753a991400c5781f330` (2026-11-25)
- **License**: Apache-2.0 (`third_party/upstream/cicada/LICENSE`)
- **Primary Target**: `third_party/upstream/cicada/android/` (pure-JVM Kotlin `core/` + Android `app/`).

---

## 1. Architecture Map

```text
cicada/android/
├── core/src/main/kotlin/cicada/   # Pure JVM Kotlin (Java 17/21, zero Android dependencies)
│   ├── Segmenter.kt               # 16 kHz mono VAD segmenter, VoiceGate noise floor, 100 Hz rumble check
│   ├── Audio.kt                   # PCM / WAV utilities
│   ├── Translator.kt              # Cloud LLM + Google Translate (MUST BE REPLACED; keep isNoise / cleanTranslation)
│   ├── ListenEngine.kt            # Streaming audio capture -> segmenter -> transcript pipeline
│   ├── Correction.kt              # Post-ASR transcript correction structures
│   ├── Export.kt                  # Transcript formatting/export utilities
│   └── SessionStore.kt            # Persistent session history storage
└── app/src/main/kotlin/com/wquguru/cicada/
    ├── Recorder.kt, ListenService.kt  # Foreground service & audio capture lifecycle
    └── Overlay.kt, Ui.kt              # Android subtitle overlay UI references
```

---

## 2. Reusable Kotlin Components vs. Non-Compliant Cloud Dependencies

| Upstream File | Reusable Logic | Limitation / Action Required | Target Module |
|---|---|---|---|
| `core/.../Segmenter.kt` (`Segmenter`, `VoiceGate`) | Adaptive noise-floor tracker (`-56` to `-40 dBFS`), 100 Hz high-pass rumble rejection (`isRumble`), steady-fan/hum rejection (`isSteady`), short-word swell detection (`isWord`), zero-crossing voiced check (`isVoiced`), forced cut in last `2s` at quietest frame | None — pure JVM Kotlin, thread-isolated (`16 kHz` mono `ShortArray`) | `core/audio` (`M6`, `M9`) |
| `core/.../Translator.kt` (`isNoise`, `cleanTranslation`) | Hallucination/filler/clock/repeated-token filtering (`isNoise`), script validation | **Critical**: `LingClient` & `translate.googleapis.com` rely on remote APIs & keys. **Strip all network calls**; replace with `Shruti` local ASR + offline `TranslationEngine` | `ai/translation` & `core/subtitles` (`M6`, `M7`) |
| `core/.../ListenEngine.kt` & `Export.kt` | Event-driven transcription pipeline & cue export patterns | Adapt for timeline-synchronized video audio extraction rather than live meeting mic only | `core/subtitles` (`M6`, `M8`) |
| `app/.../ListenService.kt` | Foreground service notification lifecycle for long audio processing | Combine with `WorkManager` / `mediaProcessing` FGS type per Android 14+ rules | `app/` & `core/audio` (`M6`, `M10`) |

---

## 3. Android Compatibility Assessment
- `cicada/android/core/build.gradle.kts` uses pure Kotlin stdlib + `java.*` (JVM 17 bytecode), making `Segmenter`, `VoiceGate`, `isNoise`, and `Wav` helpers directly compatible with Android `minSdk = 24` and unit-testable on JVM.
- `VoiceGate` directly powers both `M6` ASR segmentation AND `M9` **Auto Noise Clean** adaptive room noise-floor tracking.

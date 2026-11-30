# Kimo Editor — Export Pipeline Validation Report (Phase 20)

## Verified Pipeline Architecture (`BasicMediaExporter`, `StudioCompositionFactory`, `StudioEffectBuilder`)

1. **Resolution & Aspect-Ratio Parity**:
   - `BasicMediaExporter.resolveExportDimensions` produces positive, even-aligned pixel dimensions (`% 2 == 0`) across all `AspectRatioPreset` (`9:16`, `16:9`, `1:1`, `4:5`, `CUSTOM`) and `ExportResolution` (`720p`, `1080p`, `4K`) combinations — verified via `Phase20AcceptanceSuiteTest` and `M3TimelineAndExportRobolectricTest`.
2. **Non-Destructive Source Integrity**:
   - Original imported media URIs and local copies are read-only inputs to Media3 `Transformer`. All trims, splits, speed ramps, transforms, color grades, audio filters, and filler cuts are stored declaratively in `EditorProject` (schema v2) and rendered into a new output MP4 file.
3. **Preview / Export Effect & Curve Parity**:
   - **Motion & Keyframes**: `MotionCurveEvaluator` evaluates transforms, opacity, blur, and volume envelopes identically in preview (`StudioInteractiveCanvas`) and export (`StudioEffectBuilder` / `StudioCompositionFactory`).
   - **Color Grading**: `ColorGradingEngine.computeColorMatrixArray` and `buildMedia3ColorEffects` share identical `ColorGradeSpec` math across preview and GPU Media3 `Effect` export.
   - **Audio Processing**: `StudioAudioCleanupChainFactory` shares the exact `SonicAudioProcessor` (48 kHz + duration-preserving pitch/speed) -> `ChannelMixingAudioProcessor` (mono downmix) -> `DeepFilterAudioProcessor` -> `KimoSpeechAudioProcessor` chain between `ExoPlayer` live preview and Media3 `Transformer` export.
   - **Subtitles**: `SubtitleStyleEngine` and `SubtitleFormatter` enforce portrait safe-zone clamping (`<= 0.82f`) and clean SRT/VTT roundtrips (EN/HI/Hinglish).
4. **Post-Export Integrity & Automatic Retry**:
   - `ExportOutputVerifier.verifyMp4` validates file existence, non-zero byte length, readable video track, and duration before marking `ExportState.Completed` (with optional MediaStore Gallery save and completion haptic).

## Environment Verification Boundary
- **Verified in JVM / Robolectric**: Dimension math, composition/effect builders, `DeepFilterAudioProcessor` 48kHz mono PCM16 framing & bypass, `KimoSpeechAudioProcessor` PCM16/PCM_FLOAT output bounds, `ColorGradingEngine` matrix & Media3 effect generation, subtitle formatting, and preflight storage checks (`115/115` tests passing).
- **Requires Physical Android Device**: Real hardware `MediaCodec` H.264/AAC encoding via Media3 `Transformer` and visual frame inspection of output MP4 files (no emulator/ADB/hardware codec is available in this build container).

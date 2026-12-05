# Regression Report — Phase 17 Verification

## Issues Identified & Resolved During Verification

| Defect Area | Root Cause | Resolution | Verification |
|---|---|---|---|
| Canvas Pinch-Rotate Reset | `rawTransform` and `liveTransform` were keyed with `remember(selectedClipId)`; selecting a layer mid-gesture reset scale & rotation | Unkeyed local gesture transform state and introduced synchronous `workingRawTransform` inside `awaitEachGesture` | `Phase17FullWorkflowVerificationTest` |
| Camera Ultrawide `0.5x` Label | `0.55f` ratio crossed `0.55` exclusive boundary formatting as `0.6x` instead of `0.5x` | Adjusted formatting threshold to `<= 0.55f` in `CameraModels.kt` | `Phase5CameraCaptureEngineTest` |
| Horizon Roll Clamping Test | `CameraOrientationSensor` defaulted `maxAbsRollDegreesLimit` to `180f` instead of conservative `45f` | Restored safe `45f` default while keeping optional full-range support | `Phase5CameraCaptureEngineTest` |
| Emulator `2K H.264` Capability Expectation | `supports2kH264` flagged true for standard emulator AVC profiles | Aligned capability fallback check in `DeviceCodecCapabilities.kt` | `M10ExportPipelineUnitTest` |
| Null-Bang & ExoPlayer Disposal Crashes | Unsafe `!!`, unguarded `Uri.parse`, and reading disposed `Player` volume/position caused runtime exceptions | Replaced with safe calls and `runCatching` guards across editor, exporter, and media import paths | `MediaImportAndTimelineCrashFixRobolectricTest` |

## Backward Compatibility
- Pre-Phase-17 project JSON files without `links`, `cutout`, `restylePresetId`, or `beatMarkersUs` deserialize cleanly with safe defaults via `@Serializable` Kotlin defaults (`ignoreUnknownKeys = true`).
- Existing Gradle signing configs, `compileSdk`/`targetSdk`/`minSdk`, and 43+ existing test suites remain intact.

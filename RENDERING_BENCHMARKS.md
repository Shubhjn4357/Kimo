# Rendering Benchmarks — Phase 17 Verification

## Rendering Architecture Summary
- **Camera Preview & Capture**: GPU GLSL effects (`ChromaKeyGlEffect`, `HorizonLockGlEffect`, LUT/color matrix shader) on CameraX GL pipeline with zero CPU bitmap readback during normal preview.
- **Editor Preview**: Media3 `ExoPlayer` texture surface paired with `HardwarePreviewBuffer` (`LruCache`-backed quantized `ColorFilter` & `RenderEffect` cache) for 60fps scrub/filter responsiveness.
- **Export Composition**: Single-pass hardware `Transformer` graph (`StudioCompositionFactory` + `StudioEffectBuilder`) translating grade, effects, cutout chroma/luma filters, and Restyle presets into `RgbAdjustment` / `Contrast` / `HslAdjustment` matrices.

## Guardrails & Device Adaptation

| Scenario | Mechanism | Result |
|---|---|---|
| Low / Mid-Tier GPUs | Quantized `HardwarePreviewBuffer` cache prevents per-frame filter allocations; adaptive resolution ladder drops safely to `720p` / `1080p` | Zero OOM / no UI jank |
| 2K / 4K / 8K Capability Guard | `DeviceCodecCapabilities` probes real `MediaCodecList` encoders before offering >1080p export profiles | Prevents encoder init crashes |
| Background Analysis Load | `ResourceCoordinator` throttles concurrent decode tasks under thermal or low-memory pressure (`recommendedConcurrency = 1`) | Responsive foreground UI |
| Audio DSP Processing | `SpeechNoiseCleanDsp` processes interleaved PCM in-place (zero per-frame heap allocation, bounded 0%–200% gain) | Glitch-free 48kHz processing |
| Multi-Layer Compositing | Deterministic bottom-to-top Z-order evaluation (`sortVisualTracksBottomToTop`) synced with ExoPlayer timeline slices | Preview/export parity |

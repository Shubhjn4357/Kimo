# GPU Rendering & Pipeline Benchmarks (`GPU_BENCHMARKS.md`)

**Render Stages:** Camera Preview (`SurfaceProcessor` / GLSL) -> Live Filters & Green Screen -> Editor Preview (`HardwarePreviewBuffer` + ExoPlayer `Surface`) -> Media3 `Transformer` Export (`GlEffect` / `GlShaderProgram`).

| Pipeline Component | Technique & Allocation Profile | Measured Status | Constraint / Fallback |
|---|---|---|---|
| **Single-Pass Live Camera Shader** | `UNIFIED_CAMERA_LIVE_SHADER` combines color matrix, photographic highlights, and YCbCr chroma-keying in 1 GPU pass | Complete and tested | Eliminates multi-pass FBO copies on mid-range Adreno/Mali GPUs |
| **Throttled Camera AI Cutout** | `ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST` at `320x240` with strict `imageProxy.close()` & GPU composite | Complete and tested | CPU segmentation falls back on devices lacking NNAPI/GPU delegate |
| **Preview Filter & LUT Cache** | `HardwarePreviewBuffer` (`LruCache`-backed quantized `ColorFilter` / `RenderEffect` objects) | Complete and tested | Avoids per-frame allocation during scrub & filter strip preview |
| **Tone Curve & Color Parity** | Fritsch-Carlson spline compiled to 256-entry 1D LUT (`ToneCurveLutGlEffect`) shared by preview and export | Complete and tested | Verified parity in `RENDERING_BENCHMARKS.md` |
| **Export Capability Ladder** | `DeviceCodecProber` queries real `MediaCodecList` before unlocking `2K`/`4K`/`8K`, `120fps`, `HEVC Main10 HDR10` | Complete and tested | Auto-downgrades `8K -> 4K -> 2K -> 1080p` and warns user transparently |

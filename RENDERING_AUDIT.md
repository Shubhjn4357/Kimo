# Kimo Studio — Rendering, GPU & Export Pipeline Audit (`RENDERING_AUDIT.md`)

**Audit Phase:** Phase 1 — Full Repository and Product Audit  
**Scope:** `core/rendering/StudioEffectBuilder.kt` (258 lines), `core/rendering/HardwarePreviewBuffer.kt` (451 lines), `core/export/BasicMediaExporter.kt` (618 lines), `core/motion/TimelineTransitionLibrary.kt` (394 lines), `core/motion/MotionPresetEngine.kt` (672 lines), `core/subtitles/SubtitleBurnInOverlay.kt`, `feature/camera/data/CameraRecordingProcessor.kt` (502 lines)

---

## 1. Preview vs. Export Parity Matrix

| Feature / Effect | Live Editor / Camera Preview | Final MP4 Export (`BasicMediaExporter` / `CameraRecordingProcessor`) | Parity Status |
| --- | --- | --- | --- |
| **Basic Trim & Clip Order** | ExoPlayer `EditedMediaItem` / timeline seek | Media3 `Transformer` `EditedMediaItemSequence` | **Match** |
| **Transform Keyframes (X/Y/Scale/Rotation)** | Compose `graphicsLayer` + `StudioInteractiveCanvas` | `StudioEffectBuilder` `MatrixTransformation` | **Partial** (pivot/aspect differences possible on rotated video) |
| **Opacity Keyframes** | Compose `graphicsLayer.alpha` | `StudioEffectBuilder` `RgbMatrix` alpha scale | **Match** |
| **Blur Keyframes (`KeyframeProperty.BLUR`)** | Compose `Modifier.blur(...)` | **Ignored** (`StudioEffectBuilder` never reads `KeyframeProperty.BLUR`) | **Broken** |
| **Timeline Transitions (`TimelineTransitionLibrary` — 10 types)** | Compose transform/alpha/blur on live canvas | **Completely Ignored** (`StudioEffectBuilder:88–109` only checks `effectType.startsWith("transition_")`, never `clip.inTransition`/`outTransition`) | **Critical Mismatch** |
| **Color Grading (Exposure, Contrast, Sat, Temp, Lift/Gamma/Gain)** | Compose ColorMatrix / `HardwarePreviewBuffer` | `StudioEffectBuilder` `RgbAdjustment` / `Contrast` / `HslAdjustment` | **Partial** (curve LUTs & certain presets diverge) |
| **Named Visual Looks (`golden_hour`, `teal_orange`, `clean_studio`, `ken_burns_auto`)** | **Missing** from `HardwarePreviewBuffer.kt:145–224` | Applied in `StudioEffectBuilder.kt:152–178` | **Mismatch** |
| **Text & Subtitle Overlays** | Compose overlay + `MotionPresetEngine` | `SubtitleBurnInOverlay` bitmap overlay in `Transformer` | **Partial** (Attempt 3 fallback silently drops all overlays!) |
| **Camera Horizontal Lock** | `CameraPreview.kt:450–453` `graphicsLayer.rotationZ` | **Never applied** in `CameraRecordingProcessor.kt` | **Critical Mismatch** |
| **Camera Green Screen (Photo Backdrop)** | 14fps CPU pixel loop @ 216px width | GPU `ChromaKeyGlEffect` in `CameraRecordingProcessor.kt:174` | **Mismatch / Low Perf** |
| **Camera Green Screen (Video Backdrop)** | **Skipped** (`!backgroundIsVideo`) | **Skipped** (`!backgroundIsVideo`) | **Broken** |
| **Camera Opener Title Cards** | Compose overlay in viewfinder | **Never baked or transferred to editor** | **Broken** |

---

## 2. Detailed Rendering & Export Defects

### RND-01 — All 10 `TimelineTransitionType` Transitions Are Completely Omitted From MP4 Export
- **Severity:** Critical
- **Affected Module:** `core/rendering/StudioEffectBuilder.kt` (lines 88–109), `core/motion/TimelineTransitionLibrary.kt` (lines 1–394)
- **Reproduction Steps:**
  1. Add two clips to the editor timeline and apply any transition (`SLIDE_LEFT`, `SLIDE_UP`, `ZOOM_IN_BURST`, `ZOOM_OUT_PUNCH`, `WHIP_PAN`, `BLUR_DISSOLVE`, `SPRING_POP`, `SPIN_IN`, `GLITCH_FLASH`, `CROSS_DISSOLVE`) via `clip.inTransition` / `clip.outTransition`.
  2. Play the preview in the editor: transition animates smoothly.
  3. Export the project to MP4 and inspect the output video.
  4. Observe hard cuts with zero transition effects rendered.
- **Root Cause:** `StudioEffectBuilder.kt:88–109` only inspects `TrackType.EFFECT` clips whose `effectType.startsWith("transition_")` for simple opacity fade, and never evaluates `clip.inTransition` or `clip.outTransition` using `TimelineTransitionLibrary` to generate GPU `MatrixTransformation`, cross-fade shader, or blur GL effects.
- **Proposed Fix:** Build a unified GPU transition pipeline in Phases 14–15 where every transition (`TimelineTransitionType` and Phase 15 shader transitions) compiles to both a real-time GLSL/Media3 `GlEffect` preview shader and the exact same `GlEffect` during `Transformer` export.

### RND-02 — Export Attempt 3 Fallback Silently Strips All Video Effects, Color Grades, Text & Subtitles
- **Severity:** Critical
- **Affected Module:** `core/export/BasicMediaExporter.kt` (lines 394–416)
- **Reproduction Steps:**
  1. Trigger a Media3 `Transformer` failure on attempts 1 and 2 (e.g., unsupported codec/color/effect combination on an older GPU).
  2. Observe attempt 3 execute with `skipVideoEffects = attempt >= 3` and `forceBurnInDisabled = true`.
  3. Export reports "Success" even though the resulting MP4 has **no color grade, no motion/effects, no text overlays, and no burned-in captions**.
- **Root Cause:** `BasicMediaExporter` prioritizes returning a file over fidelity, silently disabling all video effects and overlay burn-in on attempt 3 without notifying the user or attempting targeted software-encoder / lower-resolution fallback first.
- **Proposed Fix:** In Phase 16, refactor export retry strategy to: (1) retry with conservative bitrate/SDR color-space conversion while **preserving all effects and overlays**, (2) fall back to software-assisted frame encoding if hardware encoder rejects a surface format, and (3) explicitly warn the user if any effect truly cannot be rendered rather than silently succeeding with stripped content.

### RND-03 — `KeyframeProperty.BLUR` Animates in Preview Only and Is Dropped on Export
- **Severity:** High
- **Affected Module:** `core/rendering/StudioEffectBuilder.kt` (lines 1–258)
- **Reproduction Steps:**
  1. Add a blur keyframe ramp (`0px → 18px`) on a video clip in the Motion panel.
  2. Preview in canvas: clip blurs smoothly.
  3. Export to MP4: clip stays completely sharp.
- **Root Cause:** `StudioEffectBuilder` evaluates transform (`X`, `Y`, `SCALE`, `ROTATION`) and `OPACITY` keyframes, but contains no `GlEffect` (e.g., `GaussianBlur` or dynamic-radius two-pass GLSL blur shader) wired to `KeyframeProperty.BLUR`.
- **Proposed Fix:** Add a uniform-driven two-pass separable GLSL blur `GlEffect` keyed to `presentationTimeUs` in Phase 14 so animated blur keyframes and blur transitions render identically in preview and export.

### RND-04 — Visual Preset Divergence Between `HardwarePreviewBuffer` and `StudioEffectBuilder`
- **Severity:** High
- **Affected Module:** `core/rendering/HardwarePreviewBuffer.kt` (lines 145–224), `core/rendering/StudioEffectBuilder.kt` (lines 152–178)
- **Reproduction Steps:**
  1. Apply named looks `"golden_hour"`, `"teal_orange"`, `"clean_studio"`, or `"ken_burns_auto"` to a clip.
  2. Compare the live preview frame against the exported MP4.
  3. Notice distinct color/motion differences because `HardwarePreviewBuffer` does not implement those preset branches.
- **Root Cause:** Preview color/effect interpretation and export Media3 effect building live in two disconnected switch statements rather than one shared effect-graph descriptor compiled to a single GPU shader/effect pipeline.
- **Proposed Fix:** Consolidate all color grades, LUTs, procedural effects, and transitions into a single `RenderGraphNode` / `EffectPipelineCompiler` used by both live playback preview and `BasicMediaExporter` (Phase 14).

### RND-05 — Scrubbing Bottleneck: Per-Bucket `MediaMetadataRetriever` Instantiation Causes Latency & Memory Churn
- **Severity:** High
- **Affected Module:** `core/rendering/HardwarePreviewBuffer.kt` (line 325)
- **Reproduction Steps:**
  1. Load a 4K/60fps video clip and scrub rapidly across the timeline.
  2. Observe delayed frame updates, GC spikes, and sluggish scrub responsiveness.
- **Root Cause:** `HardwarePreviewBuffer.kt:325` allocates, configures (`setDataSource`), extracts a frame, and releases a brand-new `MediaMetadataRetriever` instance for every 500ms time bucket on `Dispatchers.IO`, rather than pooling retrievers / leveraging ExoPlayer seek-to-nearest-sync + an LRU `Bitmap` thumbnail strip cache.
- **Proposed Fix:** Implement a bounded pooled frame-extraction service with `LruCache` (device-memory-aware), pre-warmed timeline filmstrip caching, cancellation of stale scrub requests, and hardware ExoPlayer fast-seek scrubbing in Phases 14 & 16.

### RND-06 — No Device Capability / Thermal / Memory Guardrails for High-Resolution Multi-Layer Graphs
- **Severity:** Medium
- **Affected Module:** `core/export/BasicMediaExporter.kt`, `core/rendering/HardwarePreviewBuffer.kt`, `feature/camera/data/CameraXController.kt`
- **Reproduction Steps:**
  1. Stack 4+ 4K clips with blur/effects on a mid-range device and export at 4K 60fps.
  2. Observe OOM risk, thermal throttling, or encoder codec failure without adaptive proxy scaling.
- **Root Cause:** Rendering pipeline lacks a centralized `DeviceRenderProfile` (querying `MediaCodecList`, `ActivityManager.memoryClass`, and `PowerManager.currentThermalStatus`) to drive adaptive preview proxy resolution (`720p`/`1080p`) and truthful export resolution/FPS gating.
- **Proposed Fix:** Build `DeviceRenderProfile` in Phase 14 to gate 4K/8K/60fps/120fps options honestly from real device encoder/camera capabilities and scale live preview resolution automatically under thermal or memory pressure.

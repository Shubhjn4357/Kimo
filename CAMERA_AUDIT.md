# Kimo Studio — Camera Subsystem Audit (`CAMERA_AUDIT.md`)

**Audit Phase:** Phase 1 — Full Repository and Product Audit  
**Scope:** `app/src/main/java/com/kimo/feature/camera/` (CameraX capture, zoom, focus/EV, orientation/horizon lock, slow motion, green screen, filters, teleprompter, recording processor, permissions, clip review drawer)

---

## 1. Camera Subsystem Health Overview

| Capability | Primary File(s) | Current Status | Critical Parity / Reliability Issue |
| --- | --- | --- | --- |
| **CameraX Initialization & Permission Rebind** | `CameraXController.kt` (655 lines) | Working (recently fixed) | Identity hash of `PreviewView` now triggers immediate rebind on permission grant; still lacks structured retry/recovery UI on camera hardware disconnect. |
| **Front / Back Switching** | `CameraXController.kt`, `CameraViewModel.kt` | Working | Does not preserve equivalent FOV/zoom safely when switching back→front without momentary jump. |
| **Zoom Calculations & Dial UI** | `CameraModels.kt` (lines 151–172), `CameraXController.kt` (line 408), `CameraZoomSelector.kt` (457 lines) | Partial / Defective | `buildZoomStops` marks telephoto (`2x`/`3x`/`5x`) as `isOpticalEquivalent = false`; drag sensitivity uses fixed `330f` px divisor; expanded dial crowds stops inside fixed `164.dp`. |
| **Focus & Exposure (Tap-to-Focus / EV)** | `CameraPreview.kt` (lines 1–1165) | Partial | Tap-to-focus & EV slider exist, but lack dedicated AE/AF Lock long-press indicator persistence and iPhone-style vertical sun-drag coupled smoothly to reticle. |
| **Resolution & FPS Selection** | `CameraModels.kt` (lines 36–149), `CameraXController.kt` | Partial | `CameraResolution` lists up to `UHD_8K` and `CameraQualityConfig` handles `120fps` bitrate estimates, but hardware high-speed (120fps) Camera2 session binding is not implemented. |
| **Slow Motion Mode** | `CameraModels.kt` (lines 13–16, 60–70), `CameraRecordingProcessor.kt` (line 188) | Defective / Missing Mode | No dedicated Slow-Motion capture mode (`CameraCaptureMode` only has `VIDEO`/`PHOTO`); `0.25x`/`0.5x` slows normal 30fps capture post-hoc via `SpeedChangeEffect`, producing choppy 7.5–15fps output. |
| **Sensor Orientation & Horizontal Lock** | `CameraPreview.kt` (lines 168, 450–453, 853), `CameraRecordingProcessor.kt` | **Critical Defect** | Horizontal Lock rotates preview visually via `graphicsLayer`, **but never bakes horizon stabilization into the recorded MP4**; duplicate accelerometer listeners run simultaneously. |
| **Green Screen (Chroma Key)** | `CameraPreview.kt` (lines 318–355, 684–784), `CameraRecordingProcessor.kt` (lines 174–181) | **Critical Defect** | Preview uses slow main-thread `previewView.bitmap` polling (`~14fps`, 216px width, CPU loop); **video green-screen backgrounds are completely ignored in both preview AND recording**. |
| **Filters & Retouch** | `CameraModels.kt` (lines 176–220), `CameraPreview.kt`, `CameraRecordingProcessor.kt` | Partial | Preview applies approximate Compose overlays/matrices while recording uses Media3 GL effects; visual parity drifts under HDR/vignette/warmth. |
| **Opener Title Cards** | `CameraPreview.kt` (lines 549–599), `CameraRecordingProcessor.kt` | **High Defect** | Opener overlays display in viewfinder only and are **never baked into recorded clips or exported into editor text tracks**. |
| **Teleprompter** | `TeleprompterOverlay.kt` (1,004 lines), `CameraViewModel.kt` (lines 132–147) | Partial / Defective | Drag math uses hardcoded `460f`/`520f` divisors instead of container dimensions; X position and resized height are not persisted across restarts. |
| **Recording Lifecycle & Limits** | `CameraViewModel.kt` (lines 961–1040), `CameraRecordingProcessor.kt` (502 lines) | Working (Unlimited default) | Supports pause/resume, unlimited duration (`maxDurationSeconds = 0`), countdown timer, and music playback sync; lacks live thermal/storage low-space auto-save safeguard. |
| **Clip Review Drawer** | `ClipReviewDock.kt` (384 lines) | Partial / Defective | Uses stock M3 `ModalBottomSheet`, hardcodes `260.dp` height cap and `(0.45f, 2.0f)` aspect ratio clamp, causing cropped or distorted playback for rotated/wide takes. |

---

## 2. Detailed Camera Defects

### CAM-01 — Horizontal Lock Only Rotates Viewfinder Preview; Recorded Video Is NOT Horizon-Locked
- **Severity:** Critical
- **Affected Module:** `feature/camera/presentation/CameraPreview.kt` (lines 450–453), `feature/camera/data/CameraRecordingProcessor.kt` (lines 1–502)
- **Reproduction Steps:**
  1. Enable **Horizontal Lock** in Camera settings.
  2. Tilt the phone 35° while recording a video clip.
  3. Notice the live viewfinder stays level (with 1.20× crop scale).
  4. Open the recorded clip in `ClipReviewDock` or the Studio Editor.
  5. Observe that the recorded video is tilted 35° with zero horizon stabilization.
- **Root Cause:** `CameraPreview.kt` applies `rotationZ = -continuousRollDeg.floatValue` and `scaleX/Y = 1.20f` purely on the Compose `graphicsLayer` wrapping `PreviewView`. Roll telemetry timestamps are never captured during recording or passed to a GPU rotation/crop transformation in `CameraRecordingProcessor.kt`.
- **Proposed Fix:** Record timestamped gyro/accelerometer roll keyframes during capture and apply a frame-accurate GPU `MatrixTransformation` (with adaptive dynamic crop factor) in `CameraRecordingProcessor.kt` (or a live CameraX `CameraEffect` OpenGL surface processor so preview and recording share the exact same GPU frames) in Phase 5.

### CAM-02 — Green Screen Video Backgrounds Silently Fail in Both Preview & Recording, and Preview Uses 14fps CPU Polling
- **Severity:** Critical
- **Affected Module:** `feature/camera/presentation/CameraPreview.kt` (lines 318–355, 684–784), `feature/camera/data/CameraRecordingProcessor.kt` (lines 174–181)
- **Reproduction Steps:**
  1. Open Camera → Green Screen → select a **Video** background from gallery.
  2. Observe the live viewfinder: no green-screen compositing occurs.
  3. Record a clip and review it: the video background is absent from the recorded file.
  4. Select a **Photo** background: observe choppy ~14fps blocky 216px preview and UI jank.
- **Root Cause:**
  1. Both `CameraPreview.kt:318` (`!state.greenScreen.backgroundIsVideo`) and `CameraRecordingProcessor.kt:174` (`!greenScreen.backgroundIsVideo`) explicitly skip video backdrops.
  2. Live preview polls `previewView.bitmap` on the main thread every ~70ms (`snapshotPreviewBitmap`) and runs a Kotlin pixel loop over a downscaled 216px bitmap.
- **Proposed Fix:** Replace CPU bitmap polling with a real-time OpenGL ES GPU chroma-key + spill-suppression + edge-feather shader via CameraX `CameraEffect` (`SurfaceProcessor`) supporting both static image textures and decoded ExoPlayer `SurfaceTexture` video backdrops, sharing the same shader parameters for recording in Phase 5 & Phase 14.

### CAM-03 — No Dedicated Slow-Motion Mode & Choppy Post-Hoc Slowdown
- **Severity:** High
- **Affected Module:** `feature/camera/domain/model/CameraModels.kt` (lines 13–16, 60–70), `feature/camera/presentation/CameraScreen.kt` (line 286), `feature/camera/data/CameraRecordingProcessor.kt` (line 188)
- **Reproduction Steps:**
  1. Inspect capture mode selector (`CameraScreen.kt:286`): only `Video` and `Photo` modes exist.
  2. Select `0.25x` in Speed tool and record a clip on a 30fps stream.
  3. Play back the recorded clip: playback runs at an effective 7.5fps stutter.
- **Root Cause:** Slow-motion capture does not query Camera2 `StreamConfigurationMap.getHighSpeedVideoSizes()` / `getHighSpeedVideoFpsRanges()` or bind a high-speed 120/240fps session when supported, relying solely on post-recording `SpeedChangeEffect` time-stretching.
- **Proposed Fix:** Add a dedicated `SLOW_MO` capture mode in Phase 5–6 that queries real hardware high-speed FPS capabilities (60/120/240fps), exposes only genuinely supported rates per device, binds high-FPS capture when available, and clearly labels frame-rate capability on devices limited to 60fps.

### CAM-04 — Zoom Stop Optical Metadata Bug & Non-Responsive Zoom Dial Drag Math
- **Severity:** High
- **Affected Module:** `feature/camera/domain/model/CameraModels.kt` (lines 151–172), `feature/camera/presentation/CameraZoomSelector.kt` (lines 137, 425), `feature/camera/data/CameraXController.kt` (line 408)
- **Reproduction Steps:**
  1. Open Camera on a multi-lens device supporting `0.5x`–`10x`.
  2. Inspect `CameraCapabilities.buildZoomStops`: `2x`, `3x`, `5x` are all flagged `isOpticalEquivalent = false` because line 164 checks `opticalHint && ratio <= 1.01f`.
  3. Drag horizontally on the zoom wheel on a compact phone vs. a wide tablet: zoom speed varies wildly because `CameraZoomSelector.kt:137` divides pixels by hardcoded `330f`.
  4. Expand the curved dial with 5 stops: labels crowd inside fixed `164.dp` span (`line 425`).
- **Root Cause:** Hardcoded pixel/dp math and an inverted `ratio <= 1.01f` check in `buildZoomStops`, plus `minZoom` clamping to `0.5f` (`CameraXController.kt:408`) instead of respecting actual device `zoomState.minZoomRatio` (e.g., `0.6x`).
- **Proposed Fix:** Derive zoom stops strictly from Camera2 physical lens focal lengths / `ZoomState` min/max ratios, compute logarithmic drag curves normalized to container width (`BoxWithConstraints`), and render a precision iPhone-style curved arc dial with haptic detents at native optical stops in Phase 5.

### CAM-05 — Opener Title Cards Render in Preview Only and Never Save to Recording or Project
- **Severity:** High
- **Affected Module:** `feature/camera/presentation/CameraPreview.kt` (lines 549–599), `feature/camera/data/CameraRecordingProcessor.kt`, `feature/camera/presentation/CameraViewModel.kt`
- **Reproduction Steps:**
  1. Enable an Opener title card overlay in Camera.
  2. Record a take and send it to the Studio Editor.
  3. Observe the title card is completely gone from both the MP4 file and the editor's Text track.
- **Root Cause:** `state.activeOpener` is drawn only as a Compose overlay inside `CameraPreview.kt` and is never passed to `CameraRecordingProcessor` or converted into a non-destructive `TimelineClip` (`TrackType.TEXT`) on project handoff.
- **Proposed Fix:** Convert active opener cards into editable `TrackType.TEXT` overlay clips on editor handoff (non-destructive) and optionally burn them in on direct gallery save in Phase 6.

### CAM-06 — Duplicate Accelerometer Sensor Registrations When Horizon Level Is Active
- **Severity:** Medium
- **Affected Module:** `feature/camera/presentation/CameraPreview.kt` (lines 168 & 853)
- **Reproduction Steps:**
  1. Enable both Horizon Level indicator and Horizontal Lock in Camera settings.
  2. Inspect `SensorManager.registerListener` calls in `CameraPreview.kt`.
- **Root Cause:** `CameraPreview` registers a `Sensor.TYPE_ACCELEROMETER` listener at line 168, and child composable `HorizonLevelOverlay` registers a second independent `Sensor.TYPE_ACCELEROMETER` listener at line 853.
- **Proposed Fix:** Consolidate all orientation, pitch, and roll telemetry into a single `CameraOrientationSensor` state holder (`TYPE_ROTATION_VECTOR` with accelerometer fallback) shared by Horizontal Lock, Horizon Level UI, and EXIF/video rotation metadata in Phase 5.

### CAM-07 — Teleprompter Drag Scaling Hardcoded & Layout Persistence Incomplete
- **Severity:** Medium
- **Affected Module:** `feature/camera/presentation/TeleprompterOverlay.kt` (lines 271–272), `feature/camera/presentation/CameraViewModel.kt` (lines 132–147)
- **Reproduction Steps:**
  1. Drag the teleprompter window across the viewfinder on screens of different resolutions/orientations: drag tracking drifts from finger position.
  2. Resize height and move horizontally, restart app: position and height reset.
- **Root Cause:** Drag deltas divide raw pixels by hardcoded constants `460f` and `520f` instead of actual viewport width/height, and `CameraPreferencesDataStore` omits horizontal offset and height persistence.
- **Proposed Fix:** Measure parent viewport with `onSizeChanged`, map pointer drag 1:1 in normalized coordinates clamped to safe areas, and persist full teleprompter geometry in Phase 6.

### CAM-08 — Clip Review Drawer Clips Aspect Ratio & Uses Stock Material Sheet
- **Severity:** Medium
- **Affected Module:** `feature/camera/presentation/ClipReviewDock.kt` (lines 135–145)
- **Reproduction Steps:**
  1. Record a 16:9 landscape clip or 9:16 portrait clip with rotated metadata.
  2. Open `ClipReviewDock` to preview the take.
  3. Observe `PlayerSurface` constrained to a clamped ratio `(0.45f..2.0f)` and `260.dp` height, distorting or cropping non-matching aspect ratios.
- **Root Cause:** `ClipReviewDock` uses stock `ModalBottomSheet` and places raw `PlayerSurface` inside `Modifier.fillMaxSize()` without honoring decoded video `VideoSize` (width/height/unappliedRotationDegrees) aspect-fit scaling.
- **Proposed Fix:** Rebuild `ClipReviewDock` in Phase 6 using the custom `KimoBottomDrawer`, reading live `ExoPlayer.videoSize` for true aspect-fit framing, instant trim/delete/re-record/import-to-editor controls, and smooth looping playback.

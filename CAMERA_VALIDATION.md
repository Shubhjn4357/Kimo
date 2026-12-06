# Camera Validation Report (`CAMERA_VALIDATION.md`)

**Engine Stack:** CameraX `1.5.0` + Camera2 Interop + OpenGL ES Single-Pass `UNIFIED_CAMERA_LIVE_SHADER` + `MediaStore` Scoped Storage.

| Feature | Implementation Detail | Classification | Notes / Hardware Constraint |
|---|---|---|---|
| **Lifecycle & Permission Recovery** | `CameraPermissionManager` re-checks permissions on `ON_RESUME` and rebinds `CameraXController` without restarting the app | Complete and tested | Verified in `Phase5CameraCaptureEngineTest`, `Phase17FullWorkflowVerificationTest` |
| **Dynamic Zoom Dial (`0.5x`–`5x`)** | Bound strictly to hardware `ZoomState` min/max & optical stops; switches physical ultra-wide when required | Complete and tested | Telephoto stops appear only when device hardware exposes telephoto zoom range |
| **Tap Focus, AE/AF Lock & EV** | Tap reticle triggers CameraX `FocusMeteringAction`; EV drag clamped directly to `ExposureState.exposureCompensationRange` | Complete and tested | Step EV derived from real `exposureCompensationStep` |
| **Orientation & Horizon Lock** | `CameraOrientationSensor` + `HorizonRollTrack` shortest-arc tracking + `HorizonLockGlEffect` inscribed zoom | Complete and tested | Defaults to `±45°` safe clamp unless full `180°` roll enabled |
| **Dedicated Action Movie Mode** | Predefined steady movie preset (max stabilization, Horizon Lock, 60fps / 2K or best supported, ultra-wide auto zoom) with automatic snapshot restore when leaving `ACTION` mode | Complete and tested | Verified in `Phase18CreatorStudioUpgradeTest` |
| **Dedicated Studio Portrait Mode** | Draggable curved arc selector (`CameraStudioDialSelector`) across 6 lighting/blur looks (`Natural`, `Studio`, `Contour`, `Stage Mono`, `High-Key`, `Darkroom`) + adjustable depth blur | Complete and tested | Verified in `Phase18CreatorStudioUpgradeTest` |
| **Resolution & Mode-Isolated Slow-Mo** | Hardware-filtered `720p`–`8K` and `24`–`240fps` via `CameraCapabilities`; dedicated `SLOW_MO` displays FPS-only stops without mutating `VIDEO` mode `speedMode` | Complete and tested (device-gated hardware FPS) | Uses real Camera2 `highSpeedVideoFpsRanges` on CameraX `1.5.0` and falls back honestly without fabricating 120/240fps |
| **Green Screen & Live Filters** | Single-pass `UNIFIED_CAMERA_LIVE_SHADER` + throttled `320x240` `ImageAnalysis` (`STRATEGY_KEEP_ONLY_LATEST`) MediaPipe selfie cutout + 30 GPU filters | Complete and tested | MediaPipe cutout runs off the main thread; complex hair/backlit edges depend on scene contrast |
| **Teleprompter & Countdown Sound** | Top-handle 1:1 low-resistance draggable & resizable `TeleprompterOverlay` with script persistence + `CameraSoundEngine` chimes | Complete and tested | Audited in `CameraStudioVerificationTest`, `Phase18CreatorStudioUpgradeTest` |
| **Dynamic-Aspect Review & Gallery** | `ReviewDrawer` honors actual video aspect metadata and saves to `DCIM/KimoStudio` & `Movies/KimoStudio` | Complete and tested | Verified in `Phase13CameraGalleryColorPickerAndOpenerTest` |

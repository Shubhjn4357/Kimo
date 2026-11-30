# Kimo Editor — Performance & Animation Report (Phase 19–20)

## Verified Architecture & Main-Thread Safeguards

1. **Off-Main-Thread Dispatching & Task Cancellation**:
   - Media probing, thumbnail strip extraction (`MediaImportEngine.generateThumbnailStrip`), PCM waveform extraction (`AudioExtractionManager`), ASR, filler analysis, and Room/JSON persistence execute on `Dispatchers.IO` / `container.dispatchers.io`.
   - `MainViewModel.refreshAssetsAndThumbnails` cancels superseded `thumbnailRefreshJob` coroutines and enforces cooperative `ensureActive()` cancellation inside frame-extraction loops.
2. **Bounded Memory Caches (`LruCache`)**:
   - `MediaImportEngine.thumbnailStripMemoryCache`: bounded `LruCache<String, List<String>>(48)` preventing redundant disk reads and `MediaMetadataRetriever` re-decodes during recomposition.
   - `AudioExtractionManager.waveformMemoryCache`: bounded `LruCache<String, List<Float>>(64)` serving timeline waveform strips instantaneously from memory.
3. **Draft vs. Commit Persistence Policy**:
   - Continuous transform, audio, and color slider drags update in-memory `StateFlow` at UI refresh rate while coalescing undo snapshots (`650ms` window) and throttling atomic crash-recovery drafts (`1200ms` min interval) instead of writing every drag tick to disk.
   - Clean commits (`saveProject`) use per-project `Mutex` serialization and atomic `.tmp` rename, then clear pending recovery drafts.
4. **Tiered Audio Processing & Adaptive Buffering**:
   - `DeviceAudioTierDetector` classifies devices (`LOW_END` vs `STANDARD_HIGH`) to tune `DefaultLoadControl` buffers and switch between live DeepFilterNet (`DeepFilterAudioProcessor`) vs lightweight DSP preview + full neural export.
5. **Bounded Multi-Video Concurrency & Storage Quotas**:
   - `ResourceCoordinator` caps concurrent video workers to 1 on `<6 GB` RAM / low-memory / thermal-throttled devices (2 max on flagship devices) and respects configurable cache limits (`128 MB`–`4096 MB`).
6. **Native Animations & Haptics**:
   - `StudioTimelineSection` uses `spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)` for track expansion with stable `key(track.id)` / `key(clip.id)` scoping.
   - `KimoHaptics` fires consistent tactile feedback on keyframe add/remove, timeline/canvas snap, mic record start/stop, and export completion.

## On-Device Profiling Targets (Not Measured in Headless Build Container)
No fabricated FPS, PSS memory, or render-time measurements are claimed. Verify on target Android hardware (4 GB budget, 6–8 GB mid-range, 12 GB flagship):
- Preview frame pacing during simultaneous video + audio + overlay + subtitle playback.
- Peak PSS memory under multi-clip 1080p editing and 5-video analysis.
- Thermal behavior during extended 1080p/4K Media3 Transformer exports.

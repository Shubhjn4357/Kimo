# Performance & Resource Architecture Report (Phase 18)

## 1. Enforced Runtime & Memory Safeguards

1. **Bounded Multi-Video Concurrency (`ResourceCoordinator`):**
   - Devices with `<6 GB` total RAM, active low-memory flags, thermal status `>= MODERATE`, or battery `<= 15%` (unplugged) are strictly capped to **1 active video analysis worker** (`singleDecodeGate`).
   - High-RAM unthrottled devices are capped at **2 workers max**. Never decodes all selected videos concurrently.
2. **Priority Scheduling (`ProcessingPriority`):**
   - Interactive playback (1) and timeline editing (2) bypass background analysis (4), thumbnail generation (5), and cache maintenance (6).
   - Stale tasks with identical tags are cooperatively cancelled when superseded.
3. **Zero Unbounded Bitmap Retention:**
   - Vision and scene detectors decode downscaled frames and recycle `Bitmap` buffers immediately after feature extraction.
4. **Live Preview Stability (`StudioShellScreen`):**
   - `ExoPlayer` only rebuilds playlists when the structural `previewPlaylistSignature` changes (clip IDs, URIs, trim bounds, order, speed), eliminating playback stalls during text dragging, filter toggles, or keyframe edits.
   - Buffering states no longer overwrite user `isPlaying` intent or spam `seekTo` inside the playback loop.
5. **Bounded Cache Eviction (`AppPrivateStorageLayout` + `SettingsDataStore`):**
   - User-configurable cache limit (`128 MB` – `4096 MB`, default `512 MB`) with oldest-first eviction across `decoded_frames`, `render_intermediates`, `audio_extracts`, `proxy_media`, `analysis_cache`, and `thumbnails`.
   - Original user media URIs and downloaded model weights are never evicted by cache cleanup.

## 2. On-Device Profiling Targets (Not Measured in Headless Build Container)

> No fabricated timing or FPS numbers are reported here. Measure the following on target physical Android hardware (low-RAM 4 GB, mid-range 6–8 GB, flagship 12 GB):
- Live preview frame stability (target: smooth 30/60 fps with zero stalls during drag/filter edits).
- Peak PSS memory during 5-video sequential analysis (target: `< 512 MB` on 4 GB devices).
- Export throughput and thermal stability across 1080p H.264 MP4 renders.

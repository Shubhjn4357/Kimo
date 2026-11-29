# Offline Validation Checklist (Phase 18–19)

## Verified Offline-First Architecture Guarantees

1. **Zero Mandatory Network Dependency:**
   - App cold-start, project creation, multi-video import, media probing, audio DSP analysis, scene boundary detection, vision saliency/face detection, temporal tracking, TextTiling topic segmentation, clip candidate generation, 10-factor clip scoring, multi-video montage building, auto-reframe, prompt-to-edit planning, timeline editing, motion keyframes, visual looks, audio noise cleaning/pitch, SRT/VTT import/export, and MP4 export all operate **100% locally offline**.
2. **Zero Silent or Automatic Model Downloads:**
   - Optional AI packs (`Shruti ASR`, `Whisper`, `Mirage Vision`, `IndicTrans`) are never downloaded automatically in the background.
   - Tapping download in **AI Packs** always displays an explicit **Pre-Download Consent Dialog** listing exact download size, estimated temporary unpack space, current available phone storage, active network policy (`Wi-Fi only` vs `Wi-Fi or Mobile`), and license notice.
3. **No Fabricated Captions When ASR Pack Is Missing:**
   - If the user requests offline auto-captions without an installed ASR pack, Kimo surfaces the on-demand Model Download drawer rather than generating fake placeholder dialogue.
4. **Process-Death Recovery & Local Persistence:**
   - Multi-video sessions, imported assets, completed analysis bundles, ranked candidates, edit plans, export history, and per-asset stage checkpoints are persisted in Room (`KimoDatabase` v3 with `MIGRATION_1_2` and `MIGRATION_2_3`).
   - Interrupted multi-video analysis resumes from the last completed asset checkpoint without re-analyzing finished videos.
5. **Play Policy & Privacy Compliance:**
   - Zero broad media permissions (`READ_EXTERNAL_STORAGE`, `READ_MEDIA_VIDEO`, `READ_MEDIA_IMAGES`). All imports use Android Photo Picker (`PickMultipleVisualMedia`) and SAF (`OpenMultipleDocuments` / `OpenDocument`).
   - No dynamic executable code loading (`.dex`, `.jar`, `.so`); model downloads are verified data-only weights stored in app-private storage.

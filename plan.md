# Kimo Upgrade Plan: Barsol Media Style Editorial AI Engine

## 1. Reference Video Frame-by-Frame Deconstruction (Barsol Media Style DNA)
Every visual beat in the 34.2s reference clip follows a strict high-contrast editorial system built on 4 colors (`#FFFFFF` white, `#C81912` crimson, `#0A0A0A` obsidian, `#EDE8DF` warm cream), 4 paired fonts (ultra-condensed display sans, brush script, clean geometric sans, bold impact sans), tight 1.5–2.5s visual-state changes, and aggressive audio-visual punctuation.

| Timestamp | Speech / Beat | Visual Layering & Typography | Transition / Shader Mechanic | Audio / SFX Cue |
|---|---|---|---|---|
| 00:00.0–00:01.2 | "Steal our edits." | Wide studio shot. Giant white condensed STEAL masked behind speaker; then 3D perspective tunnel walls of vertical EDITS + script our. | Whip-pan + white vertical pillar wipe with strong horizontal directional motion blur (00:01.25–00:01.50). | Tight bass drop + heavy whoosh on wipe. |
| 00:01.5–00:02.0 | "Go ahead." | 45° angle medium close-up. Red GO + white handwritten ahead behind/beside head with spring scale-in. | Zoom-through text crash cut: giant white IT rushes into camera on black/crimson void (00:01.95). | Sharp riser + punch hit. |
| 00:02.0–00:03.0 | "It won't work." | Full-screen kinetic text card (no footage). IT top, stretched red WON'T fills frame; WORK sits inside center split. | Horizontal eye-slit / iris tear mask rips open across WON'T (00:02.50), followed by diagonal red light-slash cut (00:03.00). | Sub-bass slam + metallic tear/whoosh. |
| 00:03.0–00:05.7 | "Half this app copied our transitions this month." | 45° shot. Curved bezier-path captions wrap around speaker's lap; red script transitions in foreground; 4 glowing 3D-fanned video preview cards emerge behind her shoulder. | Cut to front wide shot with giant white BUT behind speaker, washed out by red anamorphic light-leak / film-burn flash (00:05.85–00:06.15). | Card-flip ticks + warm film-burn sizzle. |
| 00:06.1–00:08.1 | "...but the copies just don't hit the same." | Crimson-lit B-roll (retro printer printing B&W portraits). Floating curved neon-glow words (THE, COPIES, JUST, DON'T) drift above printer; then full-height red HIT → THE → SAME slam behind printer. | Vertical whip-blur + push-in (00:08.05–00:08.25) into next B-roll. | Printer hum / paper feed + 3 beat-synced bass hits. |
| 00:08.2–00:10.4 | "Because editing isn't the only reason..." | Symmetrical rear-angle desk B-roll with slow push-in. Dark red EDITING masked behind monitor/wall; curved arc captions orbit the chair. | Clean beat-synced hard cut back to 45° shot (00:10.40). | Subtle low-pass beat + riser. |
| 00:10.4–00:12.7 | "...it went viral. The first sentence was:" | 45° shot. Extruded crimson VIRAL behind subject + white script it went in front; angle jump to The First SENTENCE WAS behind subject. | Motion-blur zoom dip into solid crimson (00:12.60). | Dual pop SFX on word slams. |
| 00:12.8–00:15.0 | "Every hook we write does one thing." | 2-card high-contrast silhouette flip: (1) crimson bg + black seated writer silhouette + white EVERY HOOK WE, then (2) inverted cream bg + standing writer silhouette + black ONE THING. | Pixelate/mosaic-to-sharp reveal shader on HOOK (00:13.0) and ONE (00:14.0). | Digital glitch/click + crisp beat snap. |
| 00:15.0–00:18.7 | "First it tells you what you believe, then it tells you why that's wrong." | Wide front shot: 360° circular orbiting arc text around body + red script Believe overhead. Cut to 45° shot: 3D-skewed dark UI card (MORE FOLLOWERS) flips in beside her; giant red WRONG slams behind her. | Fire/ember paper-burn dissolve shader eats a glowing orange hole through the UI card (00:18.0–00:18.6), exited via white anamorphic flare flash (00:18.75). | Fire crackle + bass impact + bright lens whoosh. |
| 00:18.8–00:23.9 | "Write 10 of those before you film anything. Then use the one that makes you think twice." | Dark motion-graphics canvas with bokeh strips & red top-right flare. 10-card radial 3D fan deck spreads open smoothly while mixed-font kinetic captions blur/slide in above. | Clean rhythmic cut back to 45° studio shot (00:23.95). | Paper-fan riffle + ambient swell. |
| 00:24.0–00:29.0 | "You can copy the edit, but you can't copy the people that think of it." | 45° shot: orbiting text around red COPY. Bookend white pillar whip-wipe (00:25.40) to front wide shot → progressive punch-in zooms with rapid beat-synced giant white behind-subject words (THE → PEOPLE → THAT → THINK → OF → IT). | Pillar whip-pan (motif callback from 00:01.25) + 108%–125% jump punch-ins on every stressed word. | Whoosh callback + rapid snare/perc hits. |
| 00:29.0–00:34.2 | "We are Barsol Media." + Outro | Calm wide shot with subtle italic centered captions (We are BARSOLMEDIA), dip to black with red/white bokeh orbs, glowing logo reveal + contact lines. | Smooth fade-to-black + subtle specular sweep across monogram. | Beat resolves into clean fade-out. |

## 2. Translating the 4 Reference Repo Patterns to Native Android (Kimo)
| Reference Repo Pattern | What It Solves | Native Android Upgrade inside Kimo |
|---|---|---|
| `bradautomates/claude-video` (Watch) | Prevents the AI from editing blind by supplying frames + timestamps first. | Media3 FrameExtractor + Kimo's existing speech/ASR pipeline for word-level millisecond timestamps + PCM energy/beat peak & silence detector. |
| `appariciojunior/video-editor-skills` | Non-destructive timeline edits + persistent feedback memory. | Kimo Non-Destructive Timeline Graph + persistent `StyleMemory.json` injected into every Gemini session. |
| `remotion-dev/skills` | Declarative, parameterized motion graphics & repeatable templates. | Declarative Motion Template Engine: Jetpack Media3 OverlayEffect + custom OpenGL ES 3.00 GlShaderPrograms driven by strict Kotlin `@Serializable` JSON presets (`BarsolEditorialV1`). |
| Synetic Self-Critique Loops | Automated render → inspect → fix cycles until visual quality passes. | Closed-Loop Self-Grading Agent: Extracts transition/caption composite frames → sends to Gemini Multimodal Grader with a 100-point rubric → emits targeted repair tool calls until score ≥ 85. |

## 3. Architecture Plan & Hybrid Media3 + FFmpegKit Split

### Module A: Pre-Edit "Watch & Analyze" Pipeline (`VideoInspectorEngine`)
- **Word-Level ASR Alignment**: Extract `[{word, startMs, endMs, confidence, isEmphasis}]` and detect silence gaps (`> 280ms` below `-38dBFS`).
- **Audio Energy & Beat Grid**: Compute 50ms RMS envelope + onset timestamps for BGM beat-snapping and hook-punch timing.
- **Key Visual Sampling**: Extract 1 fps + shot-boundary keyframes resized to `360x640` into a stitched 4×3 numbered contact sheet JPEG.
- **Safe-Zone & Face Bounding Box**: Run ML Kit Face Detection on sampled frames to record `subjectBounds` (normalized `[x, y, w, h]`).

### Module B: Native Barsol-Style Rendering Toolkit (`KimoEffectsEngine`)
- `SubjectDepthCompositeEffect` (Behind-Subject Text & Cards, 3x3 Gaussian blur + sigmoid anti-halo + 3-frame temporal ring buffer + `uSilhouetteMode` toggle).
- `KineticTypographyEngine` & `CurvedPathCaptionOverlay` (4 paired fonts: `CONDENSED_DISPLAY`, `BRUSH_SCRIPT`, `GEOMETRIC_SANS`, `IMPACT_BOLD`; 4-color palette `#FFFFFF`, `#C81912`, `#0A0A0A`, `#EDE8DF`; Bezier `drawTextOnPath` & orbiting captions anchored safely outside `faceBounds`).
- `ProceduralGraphicCards`: `FannedCardDeckEffect` (3–10 3D tilted cards with red outer glow) and `SilhouetteFlipCardEffect`.
- 5 Custom GLSL 3.00 ES Transition Shaders (`kimo_quad.vert`):
  1. `WhipPanPillarWipe.frag`
  2. `AnamorphicRedLightLeak.frag`
  3. `IrisSlitSplit.frag`
  4. `PixelateReveal.frag`
  5. `EmberBurnDissolve.frag`
- `AudioSfxAndDuckingManager` + Hybrid Audio/Mux DSP (`whoosh_whip`, `sub_slam`, `film_burn`, `card_fan`, `fire_crackle`, `glitch_snap`, BGM sidechain ducking, `-14 LUFS` loudnorm).

### Module C: Gemini AI Chat & Function-Calling Tool Registry
18 atomic timeline tools (`inspect_project_state`, `analyze_raw_footage`, `extract_preview_frames`, `remove_dead_air`, `split_and_punch_in`, `insert_kinetic_text_card`, `insert_silhouette_card`, `insert_broll_or_card_deck`, `add_behind_subject_text`, `add_curved_path_caption`, `add_floating_3d_card_fan`, `apply_transition`, `apply_color_grade`, `add_sfx_cue`, `mix_bgm_with_ducking`, `create_timeline_snapshot`, `rollback_to_snapshot`, `save_style_preference`) + persistent `StyleMemory.json`.

### Module D: Closed-Loop Self-Grading Agentic Engine (`SelfGradingLoopController`)
1. Inspect (`analyze_raw_footage`) → Plan → Snapshot
2. Execute tool batch
3. Fast Draft Render (composite frames / contact sheet)
4. Visual Self-Grade across 6 rubric checks (0–100): Mask Integrity (0–20), Caption Safe Zone (0–20), Pacing & Visual Rhythm (0–15), Typography & Palette Fidelity (0–15), Transition & Shader Polish (0–15), Audio-Visual Sync (0–15).
5. Loop up to 3 iterations with regression guard (rollback if score < bestScore) until `totalScore >= 85 && criticalDefects.isEmpty()`.

### Module E: Jetpack Compose Chat + Timeline Sync UI
- Expandable AI Copilot Sheet integrated with Studio screen.
- Live clickable tool-execution pills (tap seeks playhead to timestamp).
- Self-grade scorecard cards, one-tap `"Apply Barsol Editorial Template"`, and `"Revert AI Pass"`.

## 4. Phased Execution Checklist
- **PHASE 0**: Repository Audit + `ARCHITECTURE_MAP.md` (mandatory before writing feature code).
- **PHASE 1**: Pre-Edit Video Inspector (`VideoInspectorEngine` + `MediaManifest` + silence/RMS/onset + contact sheet + ML Kit face safe-zone + Phase 1 tests).
- **PHASE 2**: Barsol-Style GPU Effects, Shaders, Overlays, Audio SFX/Ducking, Declarative `BarsolEditorialV1` Template + Phase 2 tests.
- **PHASE 3**: Gemini Function-Calling Tool Registry, Chat Orchestrator & `StyleMemoryStore` + Phase 3 tests.
- **PHASE 4**: Closed-Loop Self-Grading Agent (`SelfGradingLoopController`) + Phase 4 tests.
- **PHASE 5**: Jetpack Compose AI Copilot Drawer, Scorecard UI, Tool Pills, Template Action & Timeline Integration + Phase 5 tests.
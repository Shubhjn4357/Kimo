# OpenMotion Upstream Audit

- **Repository**: `https://github.com/Yuan-ManX/open-motion.git`
- **Audited Commit SHA**: `1c93d99b064e8674f244a8f24227358ec6f61618` (2026-08-17)
- **License**: MIT (`third_party/upstream/open-motion/LICENSE`)
- **Upstream Tech Stack**: TypeScript + Node.js + Express + `@modelcontextprotocol/sdk` + React/Vite/Tailwind + `puppeteer-core` + `ffmpeg-static`.

---

## 1. Architecture Map

```text
open-motion/
├── open-motion/src/
│   ├── shared/motion/     # Portable Zod schemas: spec.ts, easing.ts, transform.ts
│   ├── motion/templates/  # ~100 procedural motion presets (kenBurns, parallax, kineticText...)
│   ├── server/ & mcp/     # Node Express + MCP server (NOT Android-compatible)
│   ├── export/            # Puppeteer + ffmpeg-static video export (NOT Android-compatible)
│   └── db/ & agent/       # SQLite/Node agent runtime (NOT Android-compatible)
└── web/src/motion/        # cssRenderer, webglRenderer, motionValues, smartGuides, timelineSplit
```

---

## 2. Reusable Algorithms & Schemas Inventory

| Upstream File | Reusable Concept | Target Kimo Editor Module | Porting Strategy |
|---|---|---|---|
| `src/shared/motion/spec.ts` | `MotionComponent`, `Keyframe` (`offset 0..1`), `GlobalTiming` (BPM quantization), `FillMode`, `Direction` | `core/motion` & `core/model` | Port directly to `@Serializable` Kotlin data classes using microsecond durations |
| `src/shared/motion/easing.ts` | 17 named presets + `PRESET_BEZIER` cubic-bezier curves (`bounce`, `back`, `elastic`, `snappy`, `smooth`, `soft`), `SpringEasing` (`stiffness`, `damping`, `mass`) | `core/motion` | Port exact cubic-bezier solver (Newton-Raphson) + analytical damped harmonic spring evaluator in pure Kotlin |
| `src/shared/motion/transform.ts` | Transform properties (`translateX/Y/Z`, `scale/X/Y`, `rotate/X/Y/Z`, `skewX/Y`) & visual properties (`opacity`, `blur`, `color`, `clipPath`) | `core/motion` & `core/rendering` | Map to Android `Matrix`, Compose `graphicsLayer`, and Media3 GL `OverlayEffect` / shader uniforms |
| `src/motion/templates/kenBurns.ts`, `parallax.ts`, `logoReveal.ts`, `kineticTypography.ts`, `typewriter.ts`, `splitText.ts` | Procedural parameter generators for camera & text motion | `core/motion/presets` | Convert into versioned, parameterized Kotlin preset factories editable after application |
| `web/src/motion/smartGuides.ts` | Center/edge alignment snapping & threshold math | `features/studio` canvas | Port snapping math cleanly to Compose canvas overlay |
| `web/src/motion/shaderPresets.ts` | Bloom, glow, chromatic aberration, vignette, film grain parameters | `core/rendering` | Implement as OpenGL ES 2.0/3.0 `GlEffect` / `BaseGlShaderProgram` for Media3 preview & export parity |

---

## 3. Android Compatibility Assessment
- **Incompatible & Excluded**: `src/server/`, `src/mcp/`, `src/export/` (`puppeteer-core`, `ffmpeg-static`), `web/` DOM/CSS renderer. None of these enter the Android build.
- **Compatible (Clean-Room Kotlin Port)**: All math in `shared/motion/`, easing curves, spring physics, smart guides, and preset parameterizations are 100% portable to pure Kotlin (`M4`).

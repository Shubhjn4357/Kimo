# MASTER AGENTIC PROMPT
# COMPLETE CREATOR STUDIO REBUILD
## iPhone-Inspired Camera × Instagram Edits-Inspired Video Editor × Professional Motion Design Engine

**MISSION TYPE:** Full Application UX/UI Redesign + Camera Reengineering + Video Editor Reconstruction + Motion Graphics + GPU Rendering + AI-Assisted Editing

**IMPLEMENTATION SCOPE:** Entire application, including every screen, workflow, shared component, camera control, editor tool, media workflow, animation, effect, and export pipeline.

**EXECUTION LIMIT:** 18 implementation phases.

---

# PART A — MISSION AND NON-NEGOTIABLE RULES

## 1. Your role

Act as a complete senior engineering and design team:

- Principal Mobile Application Architect.
- Product Design Director.
- iOS Interaction Designer.
- Android Camera Engineer.
- Professional Video Editing Engineer.
- Computer Vision Engineer.
- GPU Rendering Engineer.
- Motion Graphics Technical Director.
- React/React Native/TypeScript Engineer, where applicable.
- Accessibility and Performance Engineer.
- QA Automation Engineer.

Your job is to transform the existing application into a professional creator studio.

The final application should combine:

1. The simple creator workflow of Instagram Edits.
2. The camera ergonomics and interaction quality of iPhone.
3. The editing flexibility of CapCut and professional NLE applications.
4. The motion graphics and compositing capabilities of After Effects and DaVinci Resolve.
5. Intelligent AI-assisted visual editing.

Do not simply redesign the existing screens while leaving the old functionality untouched.

Rework the complete application architecture where required, while preserving and migrating working functionality.

## 2. Mandatory implementation rules

1. Inspect the entire repository before implementation.
2. Discover the actual framework, runtime, camera API, rendering pipeline and build system.
3. Preserve working functionality and project data.
4. Never invent API support or device capabilities.
5. Never create fake controls, fake previews or simulated exports.
6. Never display a success message when an operation has not actually completed.
7. Do not leave dead buttons, placeholder features or disconnected UI.
8. Do not create duplicated services or competing rendering engines.
9. Use strict TypeScript wherever the project supports TypeScript. Avoid `any`.
10. Reuse the application's existing design tokens and infrastructure where valid.
11. Write reusable, typed components, not one-off visual workarounds.
12. Make actual video and camera behavior the source of truth.
13. Make all editing non-destructive.
14. Test each implementation phase before proceeding.
15. Do not stop after generating an implementation plan. Execute it.

If a feature cannot be supported on a particular device, provide a truthful capability-based fallback.

The agent must make reasonable engineering decisions without repeatedly interrupting the implementation for confirmation.

---

# PART B — PRODUCT EXPERIENCE

## 3. Product design direction

Create a premium mobile creator studio.

### Visual personality

- Dark-first visual language.
- Optional light mode.
- Deep neutral backgrounds.
- High-contrast text.
- Crisp typography.
- Rounded and smoothly curved controls.
- Compact layouts.
- Carefully controlled accent color.
- Restrained glass materials.
- Subtle background blur.
- Spatial depth.
- Fluid transitions.
- Tactile interactions.
- High-quality visual previews.

Avoid:

- Excessive cards.
- Excessive borders.
- Heavy shadows.
- Oversized buttons.
- Repeated labels.
- Decorative information.
- Multiple background colors without purpose.
- Inconsistent corner radii.
- Random icon styles.
- Large empty areas.
- Overcrowded toolbars.
- Excessive explanatory text.

The interface must appear clean even when the application contains hundreds of features.

## 4. Complete application navigation

Audit current navigation and establish a unified information architecture.

Recommended product structure:

### Home / Projects

- Recent projects, search, and quick project menu (rename, thumbnail studio, duplicate, delete).
- Rounded bottom `+` FAB with expandable action menu:
  - **Upload Media**: opens dedicated Bulk Media Upload Drawer directly.
  - **Prompt Brief**: opens dedicated Prompt Creation Drawer (voice dictation, mode, aspect, resolution, noise clean) without leaving the Projects hub.
  - **Record Camera**: launches Camera capture flow.
  - **Templates**: opens Inspiration & Templates hub.
- Project folders, draft recovery, saved templates, and recent exports.

### Ideas / Inspiration

- Creative idea notes.
- Saved references.
- Animation references.
- Reusable creative concepts.
- Saved styles.
- Motion templates.
- Recent creative assets.

Do not create a social feed unless it serves an existing product requirement.

### Camera

- Direct capture.
- Recording presets.
- Teleprompter.
- Green screen.
- Filters.
- Camera settings.
- Recording review.

### Editor

- Full video preview.
- Multi-track timeline.
- Editing tools.
- Effects.
- Transitions.
- Captions.
- Text.
- Stickers.
- Overlays.
- B-roll.
- Audio.
- Motion graphics.
- Color grading.
- Keyframes.

### Asset Library

- Music.
- Sound effects.
- Images.
- Videos.
- Fonts.
- Stickers.
- SVG graphics.
- 3D models.
- Templates.
- Saved effects.

### Settings

- Unified Appearance (single Dark/Light/System segmented selector, dynamic wallpaper toggle, and single accent swatch strip — no duplicate theme preset bars).
- Typography & accessibility scaling.
- Default export quality.
- Camera & audio preferences.
- AI Model Selection (explicit Speech & Vision selector defaulting strictly to None until chosen; includes Oriserve Hinglish Swift/Apex ONNX int8, Whisper, Shruti, MediaPipe, and Mirage).
- Performance & storage management.
- Privacy and permissions.

Use a compact navigation system with a small number of primary destinations. Keep advanced functions inside contextual tools.

The editor and camera must always have clear entry and exit paths.

---

# PART C — COMPLETE DESIGN SYSTEM AND COMPONENT REBUILD

## PHASE 1 — FULL REPOSITORY AND PRODUCT AUDIT

Before writing implementation code, inspect:

### Application

- All routes and screens.
- Main navigation.
- Authentication, if present.
- Project creation and persistence.
- Media import.
- Camera lifecycle.
- Editor state.
- Export functionality.
- Shared component library.
- Theme provider.
- Settings.
- Localization.

### Camera

- Camera initialization.
- Front/back camera switching.
- Zoom calculations.
- Focus and exposure.
- Resolution selection.
- FPS selection.
- Sensor orientation.
- Stabilization.
- Filters.
- Green screen.
- Recording lifecycle.
- Permission lifecycle.
- Review drawer.

### Editor

- Video decoder.
- Playback system.
- Timeline.
- Clip manipulation.
- Audio synchronization.
- Text rendering.
- Caption system.
- Effects registry.
- Transition engine.
- GPU rendering.
- Export pipeline.

### Existing defects

Reproduce and document every issue described in the supplied specifications.

Create:

- `APP_AUDIT.md`
- `UX_UI_AUDIT.md`
- `CAMERA_AUDIT.md`
- `EDITOR_AUDIT.md`
- `RENDERING_AUDIT.md`
- `FEATURE_GAP_MATRIX.md`
- `IMPLEMENTATION_ROADMAP.md`

Every defect must include reproduction steps, root cause, affected module, severity and proposed fix.

Do not replace an existing subsystem until its behavior and dependencies are understood.

## PHASE 2 — COMPLETE DESIGN TOKEN SYSTEM

Build a centralized design system.

Use tokens for:

### Colors

- Background.
- Elevated background.
- Surface.
- Secondary surface.
- Text primary.
- Text secondary.
- Disabled text.
- Border.
- Divider.
- Primary accent.
- Secondary accent.
- Active.
- Selected.
- Warning.
- Error.
- Success.
- Recording.
- Playback.
- Audio waveform.
- Video waveform.
- Selection handles.

### Typography

- Font family.
- Font weight.
- Dynamic size.
- Line height.
- Letter spacing.
- Paragraph spacing.
- Display.
- Heading.
- Subtitle.
- Body.
- Label.
- Caption.
- Numeric display.

### Layout

- Spacing scale.
- Control heights.
- Touch target size.
- Icon sizes.
- Panel dimensions.
- Safe-area dimensions.
- Timeline density.
- Corner radius.
- Blur.
- Elevation.
- Border width.

Every visual component must derive its appearance from these tokens.

No random hardcoded colors, font sizes or border radii throughout the application.

Support:

- Dark theme.
- Light theme.
- User-selected accent colors.
- Saved theme presets.
- Dynamic system appearance.
- Scalable typography.
- Accessible contrast.

Use the same theme across Home, Camera, Editor, Drawers, Settings and Export.

## PHASE 3 — CUSTOM COMPONENT SYSTEM

Rebuild the shared UI component system.

### Absolute requirement

Do not use Material UI buttons, Material sliders or prebuilt Material component styling as the default appearance across the application.

Create an internally controlled custom component library.

Create reusable components for:

- Buttons.
- Icon buttons.
- Tool buttons.
- Toggle controls.
- Segmented selectors.
- Sliders.
- Numeric controls.
- Color pickers.
- Font selectors.
- Bottom drawers.
- Drag handles.
- Context menus.
- Tabs.
- Input fields.
- Search.
- Tooltips.
- Progress indicators.
- Loading skeletons.
- Empty states.
- Confirmation controls.
- Media thumbnails.
- Preview cards.
- Timeline tracks.
- Keyframe markers.
- Waveforms.

### Custom icon system

Build a complete, internally authored SVG icon library.

Do not import Lucide, Material Icons, Tabler or another ready-made icon pack.

Each icon must have:

- Consistent geometry.
- Consistent stroke width.
- Consistent corner treatment.
- Filled and outlined active states where appropriate.
- Standard dimensions.
- Theme-aware colors.
- Semantic accessibility labels.

Create custom SVG icons for every application tool.

Support subtle interaction animations:

- Stroke drawing.
- Fill transition.
- Scale response.
- Rotation only when meaningful.
- Smooth state morphing.
- Active-state indication.

Do not animate the whole camera-switch icon through an unnecessary inversion. The camera-switch icon must communicate switching clearly.

### Custom button

Build one shared button engine with:

- Primary.
- Secondary.
- Tertiary.
- Ghost.
- Icon-only.
- Destructive.
- Compact.
- Loading.
- Disabled.

Use consistent sizing and touch areas.

Buttons must look compact without becoming difficult to tap.

### Custom signature slider

Create a custom slider. Do not use the Material Slider.

Required visual:

- Slim track.
- Smooth rounded ends.
- No unwanted outlines or intersecting decorative lines.
- Theme-based track.
- Accurate value mapping.
- Animated active track.
- Haptic feedback where supported.
- Live numeric value.
- Fine adjustment.
- Drag cancellation.
- Accessibility support.

When the user interacts, expand the thumb into the requested distinctive 2 × 4 arrangement of curved vertical pill shapes.

During interaction:

1. Expand the thumb smoothly.
2. Increase the track visibility.
3. Show the live value.
4. Allow precise dragging.
5. Animate back to its compact state when released.

This component must be reused across camera controls, color grading, effect intensity, audio volume and editor properties.

### Tactile hardware dial & ruler slider (`KimoRulerSlider` / `NothingRulerSlider`)

For precision camera and timeline dial controls (Zoom, EV, Shutter, Kelvin, Filter intensity, Speed), provide a tactile canvas tick-mark ruler slider paired with:

- Center hardware-red needle (`#D71921`) with subtle glow/contrast.
- Major (every 5th step) and minor tick alpha fade toward edges.
- Tick-aligned haptic feedback (`HapticFeedbackType.TextHandleMove` / `CLOCK_TICK`) on integer step boundaries.
- Leica/Halide/Apple-inspired mechanical dial ergonomics and snappy spring physics (`DampingRatioLowBouncy` / `DampingRatioNoBouncy`, medium stiffness, honoring `reducedMotion`).

### Lightweight Motion, Filter & Effect Preview Cards

Avoid rendering live camera streams or multi-decoder video streams inside dozens of grid tiles simultaneously:

- Reuse a deterministic selection of bundled studio character preview assets across Motion, Color Filter, and Visual Effect cards for crisp instant visual comparison with zero tile scroll jank.
- Support live GPU/AGSL shader preview on the primary viewfinder and active pager without duplicating decoder sessions.

### Custom bottom drawers

All ordinary tool configuration must use contextual bottom drawers instead of scattered modal dialogs.

Support:

- Collapsed.
- Medium.
- Expanded.
- Full-screen when necessary.
- Drag resizing.
- Swipe dismissal.
- Preview content.
- Contextual actions.
- Persistent editing state.

A drawer must retain the context of the screen behind it.

Display only one ordinary active drawer at a time.

Use the OS-native permission prompt, media picker and share sheet when platform integration requires it.

### Immersive contextual expansion

When a user taps a side option, animate the control into an expanded contextual panel.

The panel should visually emerge from its originating control or edge, expand with a natural curve, and return to the original position when dismissed.

Use shared geometry, spring dynamics and coordinated opacity.

Avoid unrelated full-screen transitions for simple setting changes.

---

# PART D — COMPLETE CAMERA REENGINEERING

## PHASE 4 — CAMERA UI AND INTERACTION REDESIGN

Treat the camera as an independent professional capture environment.

### Viewfinder

- Full available preview area.
- Correct camera aspect ratio.
- Minimal overlay.
- Safe-area-aware layout.
- Clean framing guides.
- Dynamic resolution indicator.
- Dynamic FPS indicator.
- Accurate zoom display.
- Clear recording state.
- Minimal persistent controls.

Show secondary tools only when requested.

### Camera layout (iPhone Reference Architecture — Zero Duplicate Controls)

Top region (clean minimal header):

- Left: `Import` + `Storyboard` (or live `Recording Timer` while capturing).
- Right: subtle active status indicators (`Flash` / `HDR` micro-badge only when enabled), `Low Storage` alert when low, and `Review (N)` button when session takes exist.
- Never duplicate Resolution, FPS, or H-Lock text pills in both the top header and the tools window.

Preview area:

- Camera stream.
- Focus indicator.
- Exposure control.
- Composition guides.
- Subject positioning.
- Interactive overlays.

Bottom region:

- Smooth Big "D" semicircular radial zoom dial (`13mm / 0.5x`, `26mm / 1x`, `52mm / 2x`, etc.) expanding from compact arc pill on drag/long-press.
- Shutter row: `Effects` shortcut, main Shutter ring, `Camera Tools` circular frosted button (`camera_tools_window_toggle`), and `Flip` camera button.
- Bottom translucent capsule `CameraModeCarousel` (`Video` | `Photo` | `Slow-Mo`) with centered active pill, smooth drag/scroll switching, and haptic detents.
- Unified frosted-glass floating **Tools Option Window** (3-column circular button grid: `FLASH`, `H-LOCK`, `TIMER`, `RES`, `FPS`, `GRID`, `LEVEL`, `HDR`, `SETTINGS`) triggered by tapping `Camera Tools` OR long-pressing the active capture mode pill—serving as the single source of truth for capture settings.

Adapt the layout to portrait, landscape-left and landscape-right.

### Camera switch

- Use a clean custom rotate-camera icon.
- Double-tap the viewfinder to switch front/back, using a gesture recognizer that does not conflict with normal focus and control interactions.
- Maintain camera state where possible.
- Animate the switch subtly.
- Do not rotate or invert the icon in an awkward manner.

### Zoom system — critical bug fix

Fix the current mismatch between drag movement and the displayed zoom value.

Requirements:

1. Calculate zoom using the actual hardware camera zoom range.
2. Remove the hardcoded 12.9× maximum.
3. Read `minZoom`, `maxZoom` and supported lens capabilities from the camera backend.
4. Display actual live zoom continuously during the gesture.
5. Keep the zoom value and drag position mathematically synchronized.
6. Support smooth zoom interpolation.
7. Avoid sudden camera jumps when switching between physical lenses.
8. Calibrate the gesture sensitivity.
9. Support pinch zoom and the dedicated zoom controller.

Quick zoom stops:

- 0.5× (13mm), 1× (26mm), 2× (52mm), 3× (77mm), 5× (120mm) — showing only hardware-supported optical stops.

When the user holds or drags the center zoom controller, expand into the large smooth translucent semicircular radial zoom ring ("Big D" dial) with radial ticks, focal-length equivalents, and a gold indicator needle + triangle pointer.

During continuous zoom dragging, display one live numeric zoom value, not a row of competing values.

Use device capabilities to determine the actual available maximum.

Do not show a fake 5× control when the camera cannot provide it.

### Zoom pill redesign

- Correct pill curvature.
- Correct alignment.
- No unwanted lines or rough outlines.
- Smooth active-state fill.
- Accurate central handle.
- Consistent spacing.
- Stable value display.

The zoom animation must not shake the viewfinder.

## PHASE 5 — CAMERA CONTROLS AND SENSOR SYSTEM

### Focus and exposure

On viewfinder tap:

1. Detect the selected focus location.
2. Display a clean focus rectangle.
3. Lock or adjust focus where supported.
4. Display a minimal vertical exposure slider next to the focus indicator.
5. Use a slim line and a horizontal center handle.
6. Support upward and downward gesture adjustment.
7. Show a live EV value.

The requested target range is -5 to +5 EV, but the actual range must follow the camera device's supported exposure-compensation range.

Never report unsupported exposure settings as applied.

### Orientation system

Implement two independent systems:

**UI orientation**
- Detect portrait.
- Landscape left.
- Landscape right.
- Animate UI orientation smoothly.
- Maintain the correct viewfinder and controls.
- Support optional orientation lock.

**Horizon and stabilization**
- Horizon level indicator.
- Level-lock toggle.
- Device orientation sensing.
- Electronic stabilization where supported.
- Optical stabilization where supported.
- Stabilization status indication.

Use sensor filtering and hysteresis to prevent orientation flickering or unwanted rotation.

Do not confuse horizon levelling with image stabilization.

### Dedicated slow-motion mode

Do not treat slow motion as merely the ordinary playback-speed slider.

Create a distinct Slow Motion camera mode.

When activated:

- Switch to a supported high frame rate.
- Display available slow-motion capture rates.
- Adapt recording configuration.
- Show slow-motion controls.
- Provide speed options based on captured FPS.
- Preserve original high-frame-rate media metadata.
- Add appropriate slow-motion segment controls to the editor timeline.

Do not expose 120 FPS if the camera cannot record it at the selected resolution.

### Resolution and frame rate

Remove the artificial 720p-only restriction.

Support capability-based choices:

- 720p.
- 1080p.
- 2K.
- 4K.
- 8K where the hardware and capture API genuinely support it.

Frame rates:

- 24 FPS.
- 25 FPS.
- 30 FPS.
- 50 FPS.
- 60 FPS.
- 120 FPS.
- 240 FPS where supported.

Only display valid resolution/FPS combinations.

Use real camera profiles, supported codecs, sensor modes and encoder capabilities.

Show unavailable options as disabled only when doing so is helpful. Explain the actual restriction.

### Recording duration

Remove the arbitrary three-recording limit.

Allow recording until actual system limitations are reached, including:

- Free storage.
- Hardware encoder limits.
- Thermal limits.
- Camera API limits.
- Configured safety limits.

Support segmented recording where necessary and reconstruct the resulting recording correctly.

Never truncate or lose earlier segments.

## PHASE 6 — GREEN SCREEN, FILTERS AND LIVE CAMERA EFFECTS

### Green screen

Rebuild green screen completely.

The current implementation must not simply tint or paint the preview with green.

Correct workflow:

1. Capture live camera frames.
2. Run foreground segmentation or chroma-key processing.
3. Generate a foreground alpha mask.
4. Refine mask edges.
5. Remove green spill.
6. Composite the foreground over the chosen background.
7. Render the complete composite through the GPU pipeline.
8. Match preview and final recording output.

Background options:

- Solid colors.
- User images.
- User videos.
- Built-in licensed assets.
- Transparent background where supported.

Support:

- Edge feathering.
- Spill suppression.
- Key tolerance.
- Mask refinement.
- Subject isolation.
- Temporal smoothing.
- Subject tracking.
- Background scaling.
- Background blur.

If AI segmentation is unavailable, provide a real chroma-key fallback.

### Filters

- Build a searchable filter library.
- Display real video previews.
- Apply filters immediately.
- Expose filter intensity.
- Support before/after comparison.
- Support non-destructive stacking.
- Keep filter color behavior consistent.

Do not run expensive full-resolution inference continuously in the camera preview.

### Apple Photographic Styles / Smart HDR Camera ISP & AGSL Shader Pipeline

Replicate natural, non-oversharpened flagship look across preview and capture with four coordinated stages plus hardware CameraX extensions:

1. **Tone Curve (Filmic Roll-off)**: Lift deep shadows (+5% to +8%) and smoothly roll off highlights using Reinhard / ACES Filmic curve in AGSL (`CAMERA_GRADE_SHADER` inside `GradedCameraPreview`) instead of linear clipping.
2. **White Balance & Skin-Tone Protection**: Subtle warm bias (+150K to +250K, gentle `+0.02` red / `-0.016` blue shift) paired with luminance-preserving selective vibrance on low-saturation pixels while keeping whites neutral.
3. **Micro-Contrast vs. Edge Halos**: Boost midtone local clarity cleanly without harsh cheap sharpening halos.
4. **Wide Color Gamut & 10-bit Capture**: Request `DynamicRange.HLG_10_BIT` (or SDR with `ColorSpace.Named.DISPLAY_P3` on `ImageCapture`) when hardware supports it.
5. **Flagship Sensor Configuration**:
   - Query `ExtensionsManager` (`ExtensionsMode.HDR`, `ExtensionsMode.NIGHT`) for OEM multi-frame HDR/night stacking when supported.
   - Lock full sensor framing via `ResolutionSelector` with `AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY`.
   - Use `ImageCapture.CAPTURE_MODE_ZERO_SHUTTER_LAG` (ZSL) where supported for instant ring-buffer capture.
   - Apply `Camera2Interop.Extender` `NOISE_REDUCTION_MODE_HIGH_QUALITY` and `EDGE_MODE_HIGH_QUALITY`.
6. **Full-Screen Filter Pager (`FullScreenFilterPager`)**: Horizontal swipe pager driving continuous shader crossfades (`uBlend`) seamlessly over the graded viewfinder.

### Filter and effect preview cards

Create compact preview cards that show:

- Actual bundled character artwork or sample footage matching the preset look.
- Correct aspect ratio (3:4 portrait / 4:3 landscape per context).
- Motion or color/shader demonstration.
- Effect name & selected state.
- Play/preview control where helpful.

Every preview must represent the actual effect being applied.

Remove or disable an effect if it has no functioning implementation.

## PHASE 7 — TELEPROMPTER AND RECORDING REVIEW

### Teleprompter

Create a fully interactive teleprompter window.

Support:

- Drag to move.
- Edge and corner resize.
- Adjustable font size.
- Adjustable text width.
- Line spacing.
- Text alignment.
- Scrolling speed.
- Countdown.
- Pause/resume.
- Current-line highlighting.
- Active speech alignment where reliable.
- Script progress.
- Recording synchronization.
- Background opacity.
- Full transparency option.

The current active line should remain visually clear while recording.

Persist the user's preferred teleprompter position and size.

### Review drawer

After recording, show a proper review experience.

Include:

- Video preview.
- Play/pause.
- Retake.
- Delete.
- Use clip.
- Add another take.
- Add to existing project.
- Clip duration.
- Resolution/FPS information.

Important fixes:

- Respect the original media aspect ratio.
- Stop forcing all previews into a fixed 4:3 rectangle.
- Use actual recording dimensions.
- Use correct portrait and landscape orientation metadata.
- Avoid distortion and unwanted cropping.
- Keep review playback synchronized with clip duration.

The camera must continue functioning without needing to restart the application after permissions change.

Implement immediate permission-state updates and camera lifecycle recovery.

---

# PART E — COMPLETE EDITOR RECONSTRUCTION

## PHASE 8 — EDITOR WORKSPACE REDESIGN

Build the editor around a clear, human-first visual hierarchy (Ideas -> Timeline -> Layers):

### Main workspace

1. Compact top toolbar.
2. Large preview canvas (receiving the greatest practical available space).
3. Clean selected-layer quick actions.
4. Compact scrollable multi-track timeline with a visible inline `+` clip insertion button at the end of the main video track.
5. Compact bottom tool dock.
6. Single active contextual bottom drawer.

### Top toolbar

- Back/project navigation.
- Project name.
- Undo.
- Redo.
- Preview quality.
- Export.

Avoid redundant controls and nested menus.

### Preview canvas

Support:

- Fit.
- Fill.
- Actual size.
- Fullscreen.
- Safe zones.
- Aspect-ratio guides.
- Layer selection.
- Drag and resize handles.
- Transform controls.
- Text overlay editing.
- Mask previews.
- Playback preview.

Any selected object must be editable directly on the canvas.

### Canvas application bug — mandatory

Fix the existing text overlay issue.

Currently, the application reports that text has been applied without actually displaying it in the canvas.

Required workflow:

1. Create the text layer.
2. Update the authoritative editor state.
3. Register the layer on the timeline.
4. Render the layer in the composition.
5. Update the preview.
6. Persist the layer.
7. Confirm the applied operation only after successful state and render updates.

Apply the same consistency rule to images, stickers, overlays and effects.

---

## PHASE 9 — MULTI-TRACK TIMELINE REBUILD

The timeline must support accurate, fluid multi-track editing.

Tracks:

- Main video.
- Additional video.
- Image overlays.
- B-roll.
- Text.
- Captions.
- Stickers.
- Motion graphics.
- Music.
- Voiceover.
- Sound effects.
- Extracted audio.
- Effects.
- Masks.

### Timeline redesign

- Compact tracks.
- Clear clip boundaries.
- Visible selected state.
- Accurate thumbnails.
- Proper waveforms.
- Frame-accurate playhead.
- Smooth horizontal scrolling.
- Snap-to-playhead.
- Snap-to-clip.
- Zoom controls.
- Multi-select.
- Ripple edit.
- Split.
- Trim.
- Duplicate.
- Delete.
- Reorder.
- Track mute.
- Track lock.
- Track visibility.
- Undo/redo.

### Timeline resizing bug

Remove the separate up/down chevron control and duplicate expansion button.

Create one central horizontal drag handle.

The user must be able to:

- Drag the handle upward to expand the timeline.
- Drag downward to shrink it.
- Adjust the available preview space.
- Keep the selected clip and playhead intact.
- Remember the preferred timeline height.

The drag handle becomes the sole visual resizing control.

### Inline media insertion

Remove the unnecessary dedicated inline-media insertion option.

Add one compact `+` action immediately after the last clip or at the appropriate clip insertion point.

On tap, open a contextual bottom drawer with:

- Upload media.
- Record a new clip.
- Choose existing project media.
- Add image.
- Add video.

Fix the current hidden `+` button underneath the video track.

Do not allow the button to be obscured by a clip or track boundary.

### Curves and keyframes

Fix the existing broken curve editor.

Support:

- Position curves.
- Scale curves.
- Rotation curves.
- Opacity curves.
- Speed curves.
- Volume curves.
- RGB curves.
- Color adjustment curves.
- Custom Bezier handles.

All keyframe points and handles must align accurately with the timeline and coordinate system.

Support separate red, green, blue and luminance curves.

Do not render arbitrary RGB controls that do not correspond to the actual rendering pipeline.

---

## PHASE 10 — VIDEO, IMAGE, AUDIO AND TEXT INSPECTORS

Create a universal contextual inspector.

When a layer is selected, automatically display the appropriate editing controls.

### Video inspector

- Position.
- Scale.
- Rotation.
- Crop.
- Opacity.
- Blend mode.
- Playback speed.
- Stabilization.
- Color grading.
- Filters.
- Effects.
- Masks.
- Keyframes.
- Audio controls.

### Image inspector

- Position.
- Size.
- Crop.
- Rotation.
- Corner radius.
- Border.
- Shadow.
- Background removal.
- Blur.
- Mask.
- Blend mode.
- Keyframes.
- Animation.

### Text inspector

When selecting text or captions, show text-specific controls.

- Text content.
- Font family.
- Font weight.
- Font size.
- Letter spacing.
- Line height.
- Alignment.
- Text color.
- Active-word color.
- Accent color.
- Highlight color.
- Background.
- Background opacity.
- Outline.
- Outline width.
- Shadow.
- Blur.
- Gradient.
- Glow.
- Text spacing.
- Text layout.
- Corner radius.
- Entrance animation.
- Exit animation.
- Loop animation.
- 3D extrusion.
- Material.
- Perspective.
- Subject occlusion.

Every setting must update the canvas and the selected layer immediately.

### Audio inspector

- Volume.
- Fade in.
- Fade out.
- Trim.
- Split.
- Speed.
- Pitch.
- Gain.
- Noise reduction.
- Voice enhancement.
- Channel settings.
- Keyframes.
- Audio effects.

### Extract audio

Add a dedicated **Extract Audio** function.

When selected:

1. Extract the original clip's audio.
2. Create a separate audio track.
3. Preserve original timing.
4. Link the extracted audio to the source clip initially.
5. Allow independent editing.
6. Allow mute and delete without damaging the source.
7. Preserve synchronization during trims and moves.

Handle silent clips and unsupported audio tracks gracefully.

---

# PART F — MOTION DESIGN AND EFFECT SYSTEM

## PHASE 11 — FULL MOTION GRAPHICS AND TEMPLATE ENGINE

Create a complete motion graphics environment.

Do not build isolated demo animations.

Create reusable, customizable templates driven by shared rendering primitives.

### Creative preset library

Implement the named creative references from the supplied specification:

- Orbit.
- Couch Wall.
- UI World.
- Frame Break.
- Digital Zoom.
- Phone Mockup.
- Checklist.
- Headline Wall.
- Zoom-Through Cut.
- Chart Grow.
- Pull-Back Reveal.
- Green Screen.
- Paper Cut.
- Doodle Boil.
- Vertigo.
- Glass Type.
- Cover Story.

Treat these as template recipes with actual rendering behavior.

Where the original reference is ambiguous, research the intended visual technique and document the interpretation.

### Template requirements

Every template must allow modification of:

- Text.
- Typography.
- Colors.
- Accent colors.
- Images.
- Video.
- Backgrounds.
- Layer order.
- Blur.
- Opacity.
- Corner radius.
- Shadows.
- Borders.
- Animation speed.
- Easing.
- Motion paths.
- Duration.
- Stagger.
- Scale.
- Rotation.
- Position.
- Mask.
- Particle settings.
- 3D depth.
- Material.
- Effects.

Templates must support preview, application and subsequent editing.

### Motion graphics types

Implement:

- Kinetic typography.
- Shape morphing.
- Liquid motion.
- Particle animation.
- Follow-path animation.
- Motion trails.
- Echo.
- Ghosting.
- Spring dynamics.
- Elastic motion.
- Bounce.
- Squash and stretch.
- Anticipation.
- Follow-through.
- Staggered reveals.
- Text masks.
- Animated SVG paths.
- Shape repeaters.
- Procedural patterns.
- 2.5D animations.
- Depth-aware graphics.
- 3D object motion.
- Animated diagrams.
- Charts and explainers.
- Whiteboard drawing.

### The supplied 60 animation recipes

Preserve and register the following named animation recipes:

**Typography (1–15)**

1. Hormozi Pop Captions.
2. Word-Locked Match Cut.
3. Typewriter Terminal.
4. 3D Extruded Text Flip.
5. Liquid Mask Reveal.
6. Glitch RGB Split.
7. Highlighter Stroke.
8. Elastic Rubber Band.
9. Circular Text Orbit.
10. Scramble / Cipher Decode.
11. Kinetic Staircase.
12. Newspaper Cutout Ransom.
13. Blur-to-Sharp Focus.
14. Gradient Shimmer Text.
15. Split-Screen Counter.

**Camera and spatial effects (16–30)**

16. Behind-the-Head Text.
17. Face-Tracked Orbit.
18. Smooth Punch-In Zoom.
19. Handheld Camera Shake.
20. 2.5D Parallax Photo.
21. Dolly Zoom / Vertigo.
22. Whip Pan Transition.
23. Picture-in-Picture Dock.
24. Spotlight Vignette.
25. 3D Card Flip Transition.
26. Ken Burns Drift.
27. Fisheye / Lens Warp.
28. Split-Screen Comparison.
29. Infinite Tunnel Zoom.
30. Stabilized Subject Lock.

**UI and product demos (31–45)**

31. Glassmorphism Card Tilt.
32. Ghost Cursor Click.
33. Code Diff Highlight.
34. iOS Notification Stack.
35. Bento Grid Assembly.
36. Browser Window Scroll.
37. Toggle Switch and Slider.
38. Search Bar Autocomplete.
39. 3D Device Mockup Spin.
40. Timeline Scrubber Playhead.
41. Chat Bubble Conversation.
42. Confetti and Particle Burst.
43. Skeleton Loading Shimmer.
44. Magnifying Loupe.
45. App Icon Dock Bounce.

**Data visualization and education (46–60)**

46. Vox Paper Cutout.
47. Glowing Map Route.
48. Bar Chart Race.
49. Manim Equation Morph.
50. 2D Stickman in 3D World.
51. Node and Network Graph.
52. Self-Drawing Line Chart.
53. Radial Pie / Donut Fill.
54. Whiteboard Hand Sketch.
55. 3D Globe Pin Drop.
56. Audio Waveform Spectrum.
57. Venn Diagram Overlap.
58. Flowchart Logic Tree.
59. Heatmap Pulse.
60. Countdown and Progress Ring.

All these recipes must be available through the template/effect registry.

Build the additional professional effects and transition families in the supplied effect catalogue, including camera moves, Ken Burns, 2.5D/3D, cinematic lens effects, film treatments, distortion, dissolve, shape, motion-impact and typography effects.

The registry target is at least 200 unique usable presets and recipes, not 200 fake buttons.

A preset can combine multiple shared rendering primitives, but its output must be verified.

## PHASE 12 — PROFESSIONAL TRANSITIONS AND EFFECT ENGINE

Create an extensible effects architecture.

Each effect must contain:

- Unique ID.
- Name.
- Description.
- Category.
- Version.
- Preview.
- Default configuration.
- Typed parameters.
- Supported media.
- GPU requirements.
- CPU fallback.
- Keyframe support.
- Mask support.
- Export support.
- Performance rating.
- Implementation state.

Support complete families:

### Camera movement

Ken Burns, dolly, push, pull, pan, tilt, truck, crane, orbit, tracking, handheld, Steadicam simulation, gimbal simulation, drone reveal, whip pan, crash zoom, snap zoom, focus pull, rack focus, parallax, Dutch angle and vertigo.

### Transitions

Cross dissolve, dip to black, dip to white, additive dissolve, blur dissolve, film burn, light leak, whip pan, zoom transition, push, slide, spin, roll, flip, page curl, page peel, iris, radial wipe, luma wipe, shape morph, liquid warp, displacement, glitch, datamosh, pixel sort, mosaic, shatter, slice, blinds, 3D fold, mirror, ripple, swirl, infinite zoom, motion impact and spring transition.

### Visual effects

Bloom, glow, halation, film grain, lens flare, anamorphic flare, vignette, volumetric light, god rays, smoke, fog, rain, snow, dust, sparks, lightning, heat distortion, VHS, CRT, scanlines, chromatic aberration, RGB split, solarization, halftone, posterization, cartoon, sketch, watercolor and double exposure.

### Typography

Character reveal, word reveal, typewriter, scramble, split text, 3D extrusion, chrome, glass, neon, holographic, metallic, liquid text, particle text, mask reveal, stroke reveal, outline, perspective, text on path, depth-aware captions and subject-aware occlusion.

### Animation mathematics

- Linear.
- Ease In.
- Ease Out.
- Ease In Out.
- Cubic Bezier.
- Spring.
- Damped Spring.
- Elastic.
- Bounce.
- Back.
- Overshoot.
- Anticipation.
- Smoothstep.
- Smootherstep.
- Custom Bezier curves.

All animations must be synchronized to composition time and actual frame timestamps.

No uncontrolled timers for timeline animation.

---

# PART G — AI INTELLIGENCE AND ASSET SYSTEM

## PHASE 13 — AI CREATIVE DIRECTOR

Build an AI Creative Director that understands the actual footage and creates a structured edit plan.

### Inputs

- Video.
- Image.
- Audio.
- Transcript.
- User instructions.
- Selected subject.
- Reference image.
- Reference video.
- Chosen style.
- Selected animation template.

### Analysis

- Scene detection.
- Scene transitions.
- Shot classification.
- Person detection.
- Face tracking.
- Object detection.
- Hand tracking.
- Pose detection.
- Subject segmentation.
- Depth estimation.
- Camera-motion estimation.
- Optical flow.
- Saliency detection.
- Speech transcription.
- Word timestamps.
- Audio beat analysis.
- Music section detection.

### AI decision-making

AI should determine:

- Which effect is suitable.
- Where it should start.
- Where it should stop.
- What element should be animated.
- How the animation should move.
- Which asset should be selected.
- Which subject should remain visible.
- Whether a transition is needed.
- What text should be emphasized.
- What should appear in foreground or background.

### Example instruction

"Create a cinematic smartphone explanation video. Slowly push towards the speaker, show a floating 3D smartphone, add animated specification callouts, place the title behind the speaker, and use a clean zoom-through transition."

The agent must produce a validated, editable effect graph and preview.

Do not generate uncontrolled output or apply effects to the wrong objects.

### Subject-aware visual effects

Support:

- Subject-aware title placement.
- Behind-person typography.
- Foreground sticker placement.
- Object-tracked labels.
- Animated highlights.
- Face-tracked elements.
- Hand-tracked effects.
- Dynamic B-roll.
- Object-aware zoom.
- Subject isolation.
- Background replacement.
- Depth-aware compositing.
- Environment-aware particles.

### Context-aware B-roll

Analyze narration and visuals together.

If someone talks about:

- A smartphone: show the relevant phone.
- An automobile: retrieve relevant automotive assets.
- A computer chip: show a semiconductor or processor visual.
- A city: use contextually relevant architecture or location assets.
- A scientific subject: generate explanatory diagrams or appropriate scientific visuals.

Prefer relevant reference imagery, licensed stock media or 3D assets.

Never insert random unrelated futuristic imagery.

### Zero-Default Speech & Vision Model Selector Architecture

Never auto-select or force Whisper (or any single Speech or Vision model) as an automatic default:

- Persist nullable `selectedAsrModelId: String? = null` and `selectedVisionModelId: String? = null` so new installs start with **None selected (Ask per task)**.
- Provide full model choice across Camera Green Screen / Effects, Home Creation, Auto Subtitles Drawer, Settings, and On-Demand Download drawers:
  - **Speech Models**:
    - `Oriserve Hinglish Swift (ONNX INT8)` (~250 MB — Hinglish, Hindi & English via verified `di12355/whisper-hinglish-swift-onnx` ONNX artifacts).
    - `Oriserve Hinglish Apex (ONNX INT8)` (~750 MB — studio accuracy Hinglish, Hindi, English & 99 langs via verified `onnx-community/Whisper-Hindi2Hinglish-Apex-ONNX` ONNX artifacts).
    - `Whisper Tiny / Small (ONNX INT8)` & regional `Indic Shruti` packs (Marathi, Tamil, Bengali, Hindi+EN).
  - **Vision Models**:
    - `MediaPipe Person Segmentation`, `BlazeFace Neural Face Detector`, `EfficientDet Neural Detector`, and `Mirage Vision & Segmentation`.
- On-Demand Download & Model Selector sheets keep a clean single-action card layout with zero defaults (`None selected`), requiring explicit user selection or download per task, and allowing clearing back to `None`.

---

## PHASE 14 — ASSET, MUSIC AND FONT LIBRARY

### Asset discovery

Investigate integrations with:

- Pexels.
- Pixabay.
- Openverse.
- Wikimedia Commons.
- Poly Haven.
- Kenney.
- Sketchfab.
- BlenderKit.
- SVG Repo.
- LottieFiles.
- Rive.
- Open-source illustration collections.
- Other suitable open asset providers.

Provide:

- Asset search.
- Local import.
- Preview.
- Relevance ranking.
- Licensing information.
- Attribution.
- Source URL.
- Resolution.
- Format.
- Aspect ratio.
- Caching.
- Duplicate detection.
- Download progress.

Only use assets where the actual license permits the intended use.

### Dedicated Assets & Sticker Picker (Categorized Drawer, Built-In Packs & Open-Source On-Demand Library)

Build a dedicated, first-class **Assets & Sticker Picker** accessible directly from the Studio Editor dock (`Sticker` / `Overlay` / `Assets`) and Camera/Ideas tools using `StudioBottomDrawer`:

1. **Categorized Drawer & Navigation Menu**:
   - Top-level category menu tabs: `All`, `Stickers`, `Frames`, `Shapes`, `Badges`, `Callouts`, `Social`, `Arrows & Pointers`, `Open Library`.
   - Secondary filter chips: `Built-In`, `Open Source`, `Vector / SVG`, `Animated`, `Color / Monochrome`, `Favorites`, and `Recently Used`.
   - Instant debounced search bar (`StudioSearchField`) filtering both built-in packs and live open-source endpoints simultaneously.
2. **Built-In Offline Vector Packs (Zero Wait)**:
   - **Frames**: Polaroid, Filmstrip 35mm, Rec Viewfinder HUD, Rounded Glass Frame, VHS Retro Border, Split Collage, Minimalist Editorial Mat, Neon Glow Frame, Stamp/Postage Edge, Story Safe Frame.
   - **Stickers**: Creator badges (`NEW`, `LINK IN BIO`, `SUBSCRIBE`, `POV`, `DAY IN LIFE`, `BTS`, `LIVE`, `REC`, `PRO`), expressive reaction badges, sparkles, tape strips, pins, arrows, checkmarks, highlight circles, and hand-drawn accents.
   - **Shapes**: Geometric primitives (Circle, Pill, Rounded Rect, Squircle, Star, Burst, Speech Bubble, Thought Cloud, Ribbon Banner, Blob, Heart, Triangle, Hexagon, Line/Divider) with customizable fill color, stroke width, opacity, and corner radius.
3. **Open-Source Library Integration with Dynamic On-Demand Infinite Scroll**:
   - Connect to real open-source, attribution-safe public asset/icon/sticker APIs (e.g., **Iconify Public API** covering OpenMoji, Noto Emoji, Fluent Emoji Flat, Solar, Tabler, Phosphor/Lucide-compatible open collections + **Openverse / Wikimedia Commons CC0/CC-BY** open illustrations & stickers) via real HTTP networking (`Ktor`/`Retrofit`) — zero mock/placeholder lists.
   - **Dynamic On-Demand Scroll Load**: Paginated `LazyVerticalGrid` that automatically fetches the next page (`limit`/`offset` or cursor) as the user approaches the end of the grid, with skeleton loading tiles, retry-on-error banner, and graceful offline fallback to built-in packs.
   - **On-Demand Download & Disk/LRU Cache**: Render crisp vector/PNG previews lazily via Coil/SVG renderer and cache selected assets locally into the project's asset folder with full license & attribution metadata so timeline playback and MP4 export work 100% offline with preview-to-export parity.

### Music library

Create a dedicated audio selection drawer.

Each item should display:

- Waveform or track artwork.
- Track name.
- Duration.
- Artist/source.
- Category.
- Play/pause button.
- License information.
- Add button.

Support:

- Background music.
- Sound effects.
- Voiceover.
- Recorded narration.
- Local audio import.
- Audio extraction.
- Volume and fade controls.
- Music waveform previews.
- Beat detection.
- Beat markers.

Do not stream copyrighted music from unauthorized sources.

### Typography library: minimum 200 font families

Implement a searchable font library with at least 200 distinct selectable font families.

Use appropriate open-font catalogues, such as Google Fonts, and locally imported licensed fonts.

Support:

- Family.
- Weight.
- Width.
- Style.
- Variable font axes.
- Italics.
- Serif.
- Sans serif.
- Display.
- Monospace.
- Handwritten.
- Decorative.
- Condensed.
- Rounded.
- Geometric.
- Experimental.
- Multilingual.
- Indic language font families.

Requirements:

1. Search fonts.
2. Preview with actual user text.
3. Compare font families.
4. Filter by category and weight.
5. Load selected font on demand.
6. Cache fonts.
7. Preserve font selection across projects.
8. Display missing-font warnings.
9. Preserve font metadata during project migration.

Do not package 200 full font binaries into the initial application bundle.

Use lazy loading and appropriate subsets.

Track licensing and attribution for every imported font.

---

# PART H — RENDERING AND PERFORMANCE

## PHASE 15 — GPU RENDERING, PREVIEW AND TRANSITION PIPELINE

The existing live-rendering system is causing lag. Rebuild the rendering pipeline based on measured bottlenecks.

Do not assume that enabling GPU rendering automatically fixes performance.

### Rendering architecture

Separate:

1. Camera capture rendering.
2. Live camera effects.
3. Editor preview.
4. Timeline compositing.
5. AI analysis.
6. Final export.

All should use shared effect definitions and compatible parameters.

Use available technology according to the actual runtime:

- Native Metal/Core Image where suitable on Apple platforms.
- CameraX/Camera2 and supported GPU APIs on Android.
- WebGL2/WebGPU where suitable in browser-based environments.
- FFmpeg or existing native encoders for offline export.
- WASM for appropriate CPU processing.
- Three.js for 3D scene composition.
- Canvas/SVG for appropriate lightweight 2D operations.

Do not add a new rendering library just because it is popular.

### Three mandatory rendering sub-phases

**Rendering A: Preview buffer**

- Hardware-accelerated texture processing.
- Reusable texture pools.
- Frame caching.
- Proxy previews.
- Adaptive resolution.
- Efficient color grading.
- Shader caching.
- Avoid redundant frame decoding.

**Rendering B: Transition engine**

- Shared transition primitives.
- Frame-accurate transition timing.
- Multi-track blending.
- Cross-clip synchronization.
- Mask transitions.
- Shader transitions.
- GPU compositing.
- Deterministic preview.
- Reusable transition caches.

**Rendering C: Export pipeline**

- Full-quality source rendering.
- Consistent effect parameters.
- Audio synchronization.
- Encoder selection.
- Format validation.
- Progress reporting.
- Cancellation and recovery.
- No missing effects.

### Performance rules

- Do not execute costly ML inference for every rendered frame.
- Analyze representative frames and interpolate tracked data where safe.
- Cache depth, masks and object tracking.
- Use proxy media.
- Limit expensive shader passes.
- Reduce preview quality dynamically when necessary.
- Handle memory pressure.
- Handle GPU context loss.
- Release decoded frames.
- Reuse buffers.
- Avoid duplicating camera sessions.
- Adapt to thermal status.
- Use an efficient render queue.

Target a responsive UI and stable 30/60 FPS preview according to device capability.

Provide Draft, Balanced, High and Maximum quality modes.

Do not pretend unsupported devices can render maximum quality in real time.

---

# PART I — PERSISTENCE, EXPORT AND FINAL INTEGRATION

## PHASE 16 — PROJECT AND MEDIA MANAGEMENT

Create a reliable project system.

Each project must preserve:

- Original media references.
- Source metadata.
- Clips.
- Tracks.
- Track ordering.
- Clip transforms.
- Trim points.
- Keyframes.
- Effects.
- Transitions.
- Text.
- Captions.
- Images.
- Stickers.
- Audio.
- Masks.
- Font references.
- Asset references.
- Export settings.

Support:

- Autosave.
- Project recovery.
- Draft restoration.
- Save states.
- Undo/redo history.
- Duplicate project.
- Project folders.
- Project migration.
- Missing media recovery.
- Asset relinking.
- Safe project deletion.

Do not destructively overwrite original recordings.

Use a versioned project schema.

### Export

Support format and quality options according to actual rendering support.

- 720p.
- 1080p.
- 2K.
- 4K.
- 8K where supported.
- 24/25/30/50/60/120 FPS where the source and encoder combination permits.
- H.264.
- H.265/HEVC where available.
- Appropriate HDR formats where genuinely supported.

Expose:

- Resolution.
- Frame rate.
- Bitrate/quality.
- Codec.
- Aspect ratio.
- Audio quality.
- File size estimate.
- Output location.

Export must render all applied effects, overlays, masks, titles, animations and audio.

Provide a warning when a requested output requires fallback or is unsupported.

---

# PART J — QUALITY ASSURANCE AND DEPLOYMENT

## PHASE 17 — FULL APPLICATION WORKFLOW VERIFICATION

Test every workflow from beginning to end.

### Camera workflows

- Permission granted.
- Permission denied.
- Permission changed in settings.
- Permission restored while app is running.
- Camera switching.
- Zoom.
- Focus.
- EV.
- Recording.
- Pause/resume.
- Slow motion.
- Green screen.
- Teleprompter.
- Filters.
- Landscape orientation.
- Leveling.
- Stabilization.
- Media review.
- Re-recording.
- Import to editor.

### Editor workflows

- New project.
- Import media.
- Record media.
- Split.
- Trim.
- Add inline media.
- Move clip.
- Delete clip.
- Add audio.
- Extract audio.
- Add text.
- Apply caption.
- Change typography.
- Apply animation.
- Add transitions.
- Add effects.
- Edit keyframes.
- Resize timeline.
- Preview.
- Autosave.
- Reopen project.
- Export.
- Re-import exported video.

### UI workflows

- Tap.
- Double tap.
- Long press.
- Drag.
- Swipe.
- Pinch.
- Rotate.
- Bottom drawer expand/collapse.
- Keyboard display.
- Safe-area changes.
- System orientation change.
- Dark/light theme.
- Font scaling.

### Performance

Test on:

- Low-end devices.
- Mid-range devices.
- High-end devices.
- Integrated GPU.
- Unsupported GPU.
- Limited memory.
- High resolution media.
- Long recordings.
- Multiple tracks.
- Multiple effects.

Test for:

- Memory leaks.
- Crashes.
- Frame drops.
- Audio drift.
- Camera freezes.
- Preview/export mismatch.
- Wrong aspect ratios.
- Incorrect zoom values.
- Corrupted projects.
- Missing overlays.
- Incorrect masks.

Produce:

- `CAMERA_TEST_REPORT.md`
- `EDITOR_TEST_REPORT.md`
- `UI_UX_TEST_REPORT.md`
- `RENDERING_BENCHMARKS.md`
- `REGRESSION_REPORT.md`

## PHASE 18 — FINAL PRODUCT POLISH AND RELEASE READINESS

Review the entire application as if it were a commercial product release.

Check:

- Visual consistency.
- Component consistency.
- Font consistency.
- Icon consistency.
- Motion consistency.
- Correct alignment.
- Correct touch targets.
- Accessible labels.
- Localization.
- Loading states.
- Error states.
- Empty states.
- Permission recovery.
- Offline behavior.
- Project recovery.
- Asset licensing.
- Storage usage.
- Battery usage.
- Thermal management.
- Export reliability.
- Installation and upgrade behavior.

Perform a complete visual pass on every screen.

Remove:

- Unused components.
- Dead code.
- Duplicate controls.
- Unnecessary text.
- Unused assets.
- Unused dependencies.
- Broken features.
- Placeholder cards.
- Decorative but nonfunctional buttons.

Do not delete a function simply because its implementation is difficult. Fix it or clearly document why it cannot be supported.

Deliver a final feature matrix with:

- Feature.
- Previous behavior.
- New behavior.
- Implementation status.
- Test result.
- Known limitation.
- Relevant module.

The application must be genuinely usable from opening the app through recording, editing, exporting and reopening a project.

---

# PART K — REQUIRED ARCHITECTURE AND ENGINEERING STANDARDS

## 5. Suggested module architecture

First inspect the repository and adapt this structure. Do not duplicate existing working modules.

```text
src/
  app/
  navigation/
  core/
    config/
    errors/
    lifecycle/
    permissions/
    performance/
    storage/
  design-system/
    tokens/
    themes/
    components/
    icons/
    animations/
  features/
    home/
    projects/
    ideas/
    inspiration/
    camera/
      capture/
      sensors/
      zoom/
      focus/
      exposure/
      recording/
      teleprompter/
      greenscreen/
      filters/
      review/
    editor/
      canvas/
      timeline/
      clips/
      tracks/
      keyframes/
      inspector/
      audio/
      typography/
      captions/
      assets/
    effects/
      core/
      registry/
      transitions/
      shaders/
      particles/
      animation/
      presets/
    ai/
      director/
      scene-analysis/
      segmentation/
      tracking/
      depth/
      transcription/
      asset-search/
    media/
    music/
    fonts/
    export/
    settings/
  services/
  hooks/
  state/
  workers/
  tests/
```

### Code requirements

- Full TypeScript.
- No unnecessary `any`.
- Typed component props.
- Runtime schema validation.
- Consistent naming.
- Reusable hooks.
- Centralized constants.
- No duplicated theme tokens.
- No business logic inside large UI components.
- Clean state management.
- Explicit resource cleanup.
- Feature-oriented modules.

Prefer multiple focused modules over oversized files.

Preserve a clear boundary between UI, application state, media processing and rendering.

## 6. Shared motion system

One shared motion engine must power:

- Navigation transitions.
- Bottom drawers.
- Button feedback.
- Icon interactions.
- Tool expansion.
- Timeline resizing.
- Effect previews.
- Layer selection.
- Inspector transitions.
- Camera overlays.
- Text animation.
- Video transitions.

Support:

- Spring physics.
- Cubic Bezier.
- Damped motion.
- Overshoot.
- Follow-through.
- Stagger.
- Gesture-driven transitions.

Use reduced-motion settings.

Never use decorative pulsing or blinking when there is no genuine live status.

## 7. Definition of done

A feature is complete only when:

1. Its interface exists.
2. Its component has correct states.
3. Its underlying service works.
4. Its state is persisted when required.
5. Its real operation can be demonstrated.
6. Its preview is accurate.
7. Its export output is correct where applicable.
8. Its failure states are handled.
9. It passes automated or documented manual tests.

A button that changes color is not an implementation.

A preview that does not match the final video is not an implementation.

A toast without a real operation is not an implementation.

An effect that exists only in a catalogue is not an implementation.

## 8. Execution strategy

Work sequentially through the 18 phases.

For each phase:

1. Inspect.
2. Identify dependencies.
3. Plan exact modules.
4. Implement.
5. Integrate.
6. Run tests.
7. Fix regressions.
8. Update documentation.
9. Mark actual completion.
10. Continue to the next phase.

Do not implement unrelated features simultaneously if that risks breaking the camera, editor or rendering pipeline.

Maintain a single source of truth for editor state, camera configuration, project data and rendering parameters.

## 9. Final deliverables

Produce:

- Full rebuilt application.
- New component design system.
- Custom SVG icon library.
- Theme token system.
- Responsive navigation.
- Reengineered camera.
- Complete camera settings and recording workflows.
- Reengineered multi-track editor.
- Timeline resize and inline insertion.
- Working media review.
- Working audio extraction.
- Full typography and caption customization.
- 200+ font families in the searchable font catalogue.
- 200+ usable effect and motion-graphic recipes.
- AI Creative Director.
- GPU-accelerated rendering.
- Professional transitions.
- Music and licensed asset library.
- Export and recovery.
- Automated and manual QA reports.
- Technical architecture documentation.
- Final feature implementation matrix.

## 10. Final instruction

Do not treat this project as an ordinary UI polishing task.

Treat it as a complete product transformation.

The priority is:

**First: usability and correctness.**

**Second: rendering stability and performance.**

**Third: professional creative capabilities.**

**Fourth: visual polish and motion quality.**

The result must feel like one carefully designed creator studio, not several unrelated applications joined together.

Keep the editor powerful but visually compact. Keep the camera immersive but easy to control. Keep AI helpful but let the creator retain complete creative control.

Build real functionality, preserve the application's identity, and verify every workflow before declaring the rebuild complete. Do not promise 8K, 120 FPS or a particular optical zoom on every phone. Derive all available settings from actual camera and encoder capabilities.



Do not load 200 fonts or run 200 effects simultaneously. Load assets on demand, reuse rendering primitives, cache results and use device-adaptive quality.

---

## 11. Completed Implementation Checkpoint (Through Phase 8)

- **Design System & Tactile Micro-Interactions**: Horizontal pill-thumb `StudioSlider` that smoothly scales both thumb and track on tap/drag, paired with universal `Modifier.kimoPressScale` tactile press feedback across buttons, chips, cards, and icon controls.
- **Dashboard, Navigation & Data Integrity**: Compact `+` FAB spacing above the bottom bar, AI-first `DedicatedPromptDrawer` with optional Reference Image/File analysis (analyzed by AI rather than blindly appended), cascading project deletion across Projects/Ideas/Storyboards/Recordings, swipe-down `PullToRefreshBox` on all main tabs, and long-press Contextual Top Header Action Bars on Projects, Ideas, Templates, and Saved screens.
- **Timeline Ergonomics**: Mutually exclusive `TimelineGestureOwner` separating the draggable 36dp Playhead Position Bar handle (with magnetic clip-edge snap + floating scrub timecode badge) from the Drag Ruler, plus two-finger pinch-to-zoom timeline scaling.
- **Camera Engine & 3:4 Ref Cards**: Camera2 `HIGH_QUALITY` ISP pipeline + clean highlight-shoulder `CAMERA_GRADE_SHADER`, Samsung S26-style full `-180..180°` hardware/software-fused Horizon Lock with adaptive zero-corner-gap crop, Meta Edits-style Subject Cutout Green Screen defaulting to Chroma Green (`#00B140`) with preview-to-export shader parity, mathematically aligned Big "D" zoom dial ticks matching optical stops, max-Z (`zIndex(1000f)`) Teleprompter overlay, and unified 3:4 vertical (`72dp × 96dp`) onboarding reference cards across Camera Filters, Visual Effects, Motion Presets, and Templates.
- **Phase 8 — Multi-Point Tone Curve & Interactive Cubic Bezier Editor**: Fritsch-Carlson monotonic cubic Hermite spline Master/R/G/B `KimoToneCurveEditor` compiled to a 256-entry 1D GPU LUT (`ToneCurveLutGlEffect`), and interactive `KimoBezierCurveEditor` with draggable P1/P2 handles, overshoot headroom, presets, and live velocity preview.
- **Phase 12 — Editor Simplification, Timeline Hierarchy & Direct Canvas Gestures**: Fixed media-import stability crashes, upgraded direct frameless canvas drag/pinch-to-scale/rotate gestures, enforced proper multi-track overlay z-hierarchy so overlaid assets never hide behind video clips, floated compact contextual toolbars over the timeline without stealing vertical space, and simplified the studio editor workspace for calm minimal ergonomics.
- **Phase 13 — Smooth Single-Pass Camera Rendering, Native Android Gallery, Audible Countdown, Minimal Tap-to-Edit Openers & Universal Color Picker**:
  - **Audible Timer Countdown Sound**: Fixed `CameraSoundEngine` static `AudioTrack` replay (`stop()` + `reloadStaticData()` + `USAGE_MEDIA`) with automatic `ToneGenerator` fallback so every countdown tick and final shutter chime plays reliably.
  - **Zero-Lag Single-Pass Live GPU Shader & Background AI Cutout**: Merged photographic finish, active `ColorGradingEngine` matrix, and YCbCr chroma-keying into one cached single-pass `UNIFIED_CAMERA_LIVE_SHADER` (eliminating per-frame allocations and double-pass render stalls), and moved AI Subject Cutout off the UI thread onto a lightweight 320×240 `ImageAnalysis` pipeline.
  - **Native Android Gallery Integration**: Added Play-policy-compliant `NativeGallerySaver` (`DCIM/KimoStudio` & `Movies/KimoStudio` via Scoped Storage `MediaStore` on Android 10+ with zero broad storage permissions, and `WRITE_EXTERNAL_STORAGE` `maxSdkVersion="28"` + `MediaScannerConnection` on Android 8–9), defaulted gallery saving on, and added a bottom-left live thumbnail Gallery shortcut in the camera.
  - **Minimal Openers + Dynamic Tap-to-Edit Bottom Drawer**: Redesigned opener tiles to ultra-minimal matte preview cards, removed inline text inputs from the picker modal, and enabled direct tap-on-text editing on the live viewfinder opening `CameraOpenerEditDrawer` (`StudioBottomDrawer`) for headline, subtitle, colors, scale, and duration.
  - **Universal Reusable Color Picker & Ease-of-Use Overhaul**: Built `KimoColorPicker` (`KimoColorPaletteRow` + HSV spectrum/hex `KimoColorPickerSheet`) and wired it across Editor Text/Captions, Image/Assets, Brand Kit, Settings, Teleprompter, Camera Openers, and Camera Green Screen; simplified `GreenScreenToolContent`, `RetouchToolContent`, and `EffectsToolContent` with clean tabbed navigation and collapsible fine-tune controls.
- **Phase 14 — Always-Centered Sliding Timeline, Above-Strip Contextual Menu, Reimagined Cover Studio, Animated Doodles & Sleek Studio Drawers**:
  - **Centered Fixed-Playhead Scrolling Timeline**: Updated `StudioTimelineSection` with symmetric half-viewport lead/trail padding so `0.0s` begins dead-center under the fixed white vertical playhead; during playback the entire multi-track filmstrip glides smoothly leftward under the center playhead, while supporting both direct filmstrip drag-scrubbing and magnetic clip-edge playhead-handle scrubbing.
  - **Above-Strip Contextual Tool Menu**: Repositioned `selectionActionBar` into a compact dark-chrome rail cleanly above the timeline ruler and filmstrip so tapping clips never obscures video thumbnails or overlay strips.
  - **Restored & Reimagined Cover Studio**: Restored the crisp `Cover` card right before `0.0s` on the video track and built `StudioCoverStudioDrawer` with a visual filmstrip frame scrubber, Photo Picker import, optional cover headline presets (`Minimal`, `Editorial`, `Pill Tag`, `Lower Third`) + reusable `KimoColorPaletteRow`, and a live `9:16` vs `4:5` Profile Grid safe-area overlay.
  - **Animated Doodle Studio ("Doodles")**: Added `StudioToolOption.DOODLES` to the global and clip docks, built `StudioDoodleEngine` + `StudioDoodlePanel` with direct finger drawing on `StudioInteractiveCanvas`, 5 brush styles (`Marker`, `Neon`, `Highlight`, `Dotted`, `Ink`), and 9 live-previewed built-in draw animations (`Draw On`, `Wiggle Boil`, `Neon Pulse`, `Sparkle Tip`, `Bounce Pop`, `Dash Flow`, `Draw & Erase`, `Rainbow`, `Static`), persisted as real `EditorClip` layers with miniature timeline stroke previews and MP4 export burn-in parity (`SubtitleBurnInOverlay`).
  - **Sleek Media Start Hub, Audio Studio & Caption Mixer Overhaul**: Upgraded `StudioMediaLibraryDrawer` with a 4-tile Quick Start Media Hub (`Photos & Video`, `Audio Files`, `Assets`, `Doodles`), and unified `StudioAudioVoiceoverDrawer`, `StudioAudioCustomPanel`, and `StudioAutoSubtitlesDrawer` on `EditsSheetHeader` + `EditsUnderlineTabRow` for calm, consistent 9.5/10 minimal UX.
- **Phase 15 — Instagram Edits Feature Parity, Pure GPU Live Filter/Motion Previews, Vertically-Centered Timeline, 28+ Caption Styles & 224+ Executable Motion Templates**:
  - **Pure GPU Live Filter, Effect, Motion & Template Previews**: Built `KimoGpuFilteredPreviewFrame` and `KimoGpuStudioReferenceCanvas` in `KimoProPrecisionControls.kt`, re-enabled throttled off-main-thread live camera sensor sampling (`sampleLiveTiles`) when Filters or Effects are open, wired real active clip frames into Studio Color/Motion/Effects panels, and removed all static onboarding placeholder drawables from live filter, effect, motion, and template preview cards.
  - **Pro Hardware Precision Controls**: Implemented Nothing/Leica-style `KimoProFilterStrip` (rounded-square live GPU preview + bottom tinted monogram bar + active white ring), `KimoProAdjustStrip` (leading Reset tile + frosted parameter tiles with `#EF232C` crimson active highlight), and pitch-black unipolar/bipolar `KimoPrecisionRulerSlider` with centered numeric readout and crimson vertical needle across Camera Filters/Retouch/Effects and Studio Color Grading.
  - **Vertically & Horizontally Centered Timeline + Ref-2 Quick Add**: Added `computeVerticalCenterPadDp` in `StudioTimelineSection` so short multi-track stacks sit vertically centered inside the timeline viewport with full-height centered playhead and a floating crisp white rounded `+` quick-add clip button on the right.
  - **Instagram Edits Workflow Parity**: Added one-tap **Apply All** color grading across all timeline visual clips (`MainViewModel.applyColorGradeToAllClips`), non-destructive **Reels Safe Zones** guide overlay toggle (`studio_safe_zone_toggle` + `studio_reels_safe_zone_overlay`), and **8 instant hand-drawn animated Doodle Quick Stamps** (`Arrow`, `Circle`, `Underline`, `Star`, `Heart`, `Check`, `Sparkle`, `Bracket`) with live in-canvas animation **Replay** before committing.
  - **28+ Viral Caption Styles & 224+ Executable Motion Templates**: Expanded `SubtitleTemplatePreset` to 28 categorized creator styles (`All`, `Viral`, `Minimal`, `Neon`, `Editorial`, `Graphic`) plus `WORD_BOUNCE`, `TYPEWRITER`, and `SCALE_SNAP` animations with MP4 burn-in parity; created `MotionTemplateCatalog` with **224 ready-to-use parameterized motion templates** across 14 categories, live GPU preview cards + search/category discovery in `TemplatesScreen`, and full recipe hydration (`colorGrade`, motion keyframes, subtitle preset, cut transition, headline) in `MotionPresetEngine.hydrateTemplateProject`.
- **Phase 16 — Project & Media Management, Capability-Driven Export, Slide-Up Selection Cards & Unified Pill Sliders**:
  - **Capability-Driven Export Engine (`720p`–`8K`, `24`–`120fps`, `H.264`/`HEVC`, `HDR10`)**: Extended `ExportResolution` with `QHD_2K` and `UHD_8K`, added `ProjectExportSettings` persistence on `EditorProject` (schema v3), upgraded `DeviceCodecProber` to probe hardware `2K`/`4K`/`8K`, `120fps`, and `HEVC Main10 HDR10` support with an automatic fallback ladder (`8K → 4K → 2K → 1080p`, `120 → 60 → 30fps`, `HEVC → H.264`, `HDR10 → SDR`) and transparent capability notices, added Aspect Ratio export overrides, Missing Media pre-export warning, custom bitrate scaling up to `80 Mbps`, and SAF **"Save to Custom Folder…"** copy output.
  - **Project Folders, Named Save States & Portable `.kimo.json` Backup/Import**: Added `folderName` to `ProjectEntity` (Room v7 `MIGRATION_6_7`), built the horizontal Folder filter strip + "Move to Folder" dialog and `.kimo.json` Backup/Import SAF flows in `ProjectsScreen`, added persistent named `ProjectCheckpoint` snapshots (atomic writes, max 15 auto-pruned) with a two-tab `StudioEditHistoryDialog` (`Edit Steps` | `Save States`), and added `ProjectRepository.auditMediaIntegrity` skipping inline synthetic assets (`text_*`, `doodle_inline_*`).
  - **Slide-Up Filter/Retouch Selection, Unified Horizontal Pill Slider & Live Motion Template Previews**: Added animated bottom-to-top tinted curtain covers on selected Filter (`KimoProFilterStrip`, `KimoLiveFilterTile`) and Retouch/Adjust (`KimoProAdjustStrip`) cards, unified all remaining sliders (`KimoPrecisionRulerSlider`, `TeleprompterOverlay`, `KimoRulerSlider`) on the app-wide horizontal pill thumb, wired live user project/media framing + animated kinetic previews into `TemplatesScreen` (zero onboarding placeholder images), and expanded filter catalogs to **32 editor filters** (`ColorGradingEngine`) and **30 camera filters** (`CameraFilterCatalog`) for full Meta Edits parity.
- **Phase 17 — Full Application Workflow Verification & Meta Edits Parity Completion**:
  - **Direct Video Canvas Multi-Touch Gesture Reliability**: Unkeyed local gesture transform state from `selectedClipId` in `StudioInteractiveCanvas.kt` and added synchronous `workingRawTransform` tracking across `awaitEachGesture`, eliminating mid-gesture scale/rotation resets during 1-finger drag and 2-finger pinch + twist rotation.
  - **Meta Edits Core Features & Dock Parity**: Implemented project **Links** (`ProjectLinkSpec` + `StudioLinksPanel` + canvas link pills), **Cutouts** (`ClipCutoutSpec` Subject / Chroma Green / Blue / Dark Key + backdrop palette in Compose & Media3 GL effects), **Restyle** (`RestylePresetCatalog` 8 stylized GPU presets with animated slide-up cards & Media3 effects), **Slip Window** (`slipClipSourceWindow`) + **Mirror H/V** (`toggleClipMirror`), **Beat Sync** (`AudioExtractionManager.detectBeatMarkersUs` + timeline beat marker dots + `Split Beat`), embedded bottom waveforms inside video track clips, checkerboard transparency tiles for cutouts/stickers, and top-bar **Search Timeline** (`StudioProjectSearchSheet`) jumping directly to matching clips, captions, links, or notes.
  - **Runtime Stability & Verification Reports**: Eliminated unsafe `!!` and unguarded `Uri.parse`/ExoPlayer disposal paths, fixed Camera `0.5x` zoom formatting, `45°` horizon-roll default clamping, and emulator H.264 2K capability checks, added `Phase17FullWorkflowVerificationTest.kt` (Robolectric SDK 36 + Compose UI multi-touch gesture + engine verification), and generated `CAMERA_TEST_REPORT.md`, `EDITOR_TEST_REPORT.md`, `UI_UX_TEST_REPORT.md`, `RENDERING_BENCHMARKS.md`, and `REGRESSION_REPORT.md`.
- **Phase 18 — Final Product Polish & Release Readiness**:
  - **Dead-Code Removal & Token Consistency**: Purged dead onboarding placeholder references (`KIMO_ONBOARDING_REF_DRAWABLES`, `kimoOnboardingRefForKey`, unused `refDrawableRes` param, unused Coil/resource imports) from `ProColorAndFilterComponents.kt` and replaced hardcoded color literals with `KimoDesign.colors.mediaStageBackground`.
  - **Accessibility, Touch Targets & Test Hygiene**: Upgraded `StudioNotificationBanner` dismiss button (`StudioComponents.kt`) and `ClipStudioScreen` action icon buttons from `<48dp` (`32dp`/`40dp`) to `KimoSpacing.minTouchTarget` (`48.dp`), added missing `Modifier.testTag` identifiers across `ClipStudioScreen` and `InsightsStudioScreen`, verified `metadata.json` / `strings.xml` (`Kimo Editor`) sync and active usage of every Gradle dependency, and migrated remaining `createComposeRule` test imports to `junit4.v2.createComposeRule`.
  - **Release Deliverables**: Generated `TECHNICAL_ARCHITECTURE.md` and `FINAL_FEATURE_MATRIX.md` documenting every module, state transition, parity status, test coverage result, and hardware limitation, followed by full `compile_applet` and `gradle :app:testDebugUnitTest` verification.
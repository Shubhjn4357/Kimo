# UI Component Library Status (`UI_COMPONENT_STATUS.md`)

**Token System:** `design/tokens/` (`KimoTheme`, Dark/Light/System, Dynamic Wallpaper toggle, Custom Accent Color).  
**Iconography:** `core/ui/icons/` (`AppIcons`, `EditorIcons`, `MediaIcons`, `AudioIcons`, `NavigationIcons`) — 100% custom in-house SVG `ImageVector` assets (`androidx.compose.material.icons` commented out in Gradle).

| Component | File | Implementation Notes | Status |
|---|---|---|---|
| **Buttons (`StudioPillButton`, `StudioTonalButton`, `StudioIconButton`, `StudioBorderlessButton`)** | `design/components/StudioComponents.kt` | Custom `Modifier.kimoPressScale` springs, haptic feedback, `>= 48.dp` accessible touch targets | Complete and tested |
| **Dynamic Theme Bottom Nav (`FloatingGlassBottomNavBar`)** | `design/components/FloatingGlassBottomNavBar.kt` | Uses `MaterialTheme.colorScheme` surfaces/accent dynamically across Light, Dark, Wallpaper, and Custom Accent themes | Complete and tested |
| **Signature Slider (`StudioSlider`) & Ruler (`KimoPrecisionRulerSlider`)** | `StudioComponents.kt`, `KimoProPrecisionControls.kt` | Unified horizontal capsule pill thumb + live readout + double-tap reset + `TextHandleMove` haptics | Complete and tested |
| **Bottom Drawers (`StudioBottomDrawer`, `StudioFloatingToolOverlay`, `EditsSheetHeader`)** | `StudioComponents.kt`, `StudioEditsComponents.kt` | Gesture dismiss, IME-safe padding, context-preserving floating docks above timeline | Complete and tested |
| **Horizontal Timeline Resize Handle** | `features/studio/StudioShellScreen.kt` | Single `studio_timeline_resize_handle` bar (`0.30f`–`0.72f`, DataStore-persisted); all separate chevrons removed | Complete and tested |
| **Pro Filter, Motion, Font & Doodle Vertical Grids** | `ProColorAndFilterComponents.kt`, `KimoProPrecisionControls.kt`, `StudioMotionPanel.kt`, `StudioFontPicker.kt`, `StudioDoodlePanel.kt` | 2-column vertical categorized live previews with bundled onboarding photo fallback when media is absent, slide-up filter curtains, and Filter dropdown menus | Complete and tested |
| **Unified Edits Color Picker (`KimoEditsColorPanel`, `KimoColorPickerSheet`)** | `design/components/KimoColorPicker.kt` | Persistent `"My colors"` `+` tile + 5-column `"Suggested"` rounded-square grid + HSV/Hex sheet unified across Text, Subtitles, Doodles, Brand Kit, Settings, and Camera sheets | Complete and tested |
| **Studio Portrait Curved Dial (`CameraStudioDialSelector`)** | `feature/camera/presentation/components/CameraStudioDialSelector.kt` | Draggable curved arc selector matching Zoom dial ergonomics for 6 portrait lighting/monochrome modes + depth blur slider | Complete and tested |
| **Tone & Bezier Curve Editors** | `features/studio/color/KimoToneCurveEditor.kt` | Interactive Fritsch-Carlson cubic Hermite spline & P1/P2 velocity handles | Complete and tested |

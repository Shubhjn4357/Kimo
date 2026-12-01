# Global Phosphor Icon Migration Guide

## Decision & Compatibility
- **Selected Implementation**: `com.adamglin:phosphor-icon:1.0.0` (Compose Multiplatform / Jetpack Compose native `ImageVector` library from official Phosphor SVG geometry — zero runtime downloads, full offline vector rendering).
- **Compatibility**: Verified with Kotlin `2.4.21`, AGP `9.1.1`, Jetpack Compose BOM `2024.09.00`, Material 3, and Robolectric 4.16.1.
- **Removed Legacy Libraries**: `androidx.compose.material:material-icons-core` and `androidx.compose.material:material-icons-extended` commented out / removed from `app/build.gradle.kts` after 100% call-site replacement.

## Centralized Icon Architecture (`com.kimo.core.ui.icons`)
| File | Responsibility |
| --- | --- |
| `AppIcons.kt` | Global actions, status, confirmation, search, dialogs, sizing tokens (`AppIconSize`) |
| `CameraIcons.kt` | Camera tool rail, shutter/pause/stop, flash, lens flip, zoom, grid, level, teleprompter, green screen, storyboard |
| `EditorIcons.kt` | Timeline editing, split, trim, keyframes, undo/redo, layers, text, subtitles, color grading, motion, export |
| `NavigationIcons.kt` | Bottom dock & navigation rail (paired `Regular` unselected + `Fill`/`Bold` active states) |
| `AudioIcons.kt` | Music, microphone, voiceover, waveform, speaker/mute, denoise, sound FX |
| `MediaIcons.kt` | Video, photo, gallery, folders, stickers, import/export, share, cloud/offline status |

## Weight & Sizing Rules
- **Regular** (`PhosphorIcons.Regular.*`): Standard toolbar, form, and unselected navigation controls.
- **Bold** (`PhosphorIcons.Bold.*`): Emphasized controls, drag handles, directional chevrons, and high-legibility camera overlays.
- **Fill** (`PhosphorIcons.Fill.*`): Selected tabs, active toggles (favorites, flash on, recording dot, active keyframe, active audio).
- **Consistent Dimensions**: `AppIconSize.Xs` (`14.dp`), `Sm` (`18.dp`), `Md` (`22.dp`), `Lg` (`26.dp`), `Xl` (`32.dp`).
- **Accessibility**: Every icon button and meaningful icon retains explicit `contentDescription` semantics; decorative icons pass `null` with merged parent semantics.

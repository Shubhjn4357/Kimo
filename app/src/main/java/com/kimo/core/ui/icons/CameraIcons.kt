package com.kimo.core.ui.icons

import androidx.compose.ui.graphics.vector.ImageVector
import com.adamglin.PhosphorIcons
import com.adamglin.phosphoricons.Bold
import com.adamglin.phosphoricons.Fill
import com.adamglin.phosphoricons.Regular
import com.adamglin.phosphoricons.bold.ArrowsClockwise
import com.adamglin.phosphoricons.bold.SlidersHorizontal
import com.adamglin.phosphoricons.fill.Lightning
import com.adamglin.phosphoricons.fill.Record
import com.adamglin.phosphoricons.fill.Sparkle
import com.adamglin.phosphoricons.fill.Stop
import com.adamglin.phosphoricons.fill.Timer
import com.adamglin.phosphoricons.regular.Aperture
import com.adamglin.phosphoricons.regular.ArrowsClockwise
import com.adamglin.phosphoricons.regular.Camera
import com.adamglin.phosphoricons.regular.CameraSlash
import com.adamglin.phosphoricons.regular.Compass
import com.adamglin.phosphoricons.regular.FilmSlate
import com.adamglin.phosphoricons.regular.FlipHorizontal
import com.adamglin.phosphoricons.regular.Gauge
import com.adamglin.phosphoricons.regular.GridFour
import com.adamglin.phosphoricons.regular.Lightning
import com.adamglin.phosphoricons.regular.LightningSlash
import com.adamglin.phosphoricons.regular.MagicWand
import com.adamglin.phosphoricons.regular.MusicNotes
import com.adamglin.phosphoricons.regular.Note
import com.adamglin.phosphoricons.regular.Pause
import com.adamglin.phosphoricons.regular.Play
import com.adamglin.phosphoricons.regular.Screencast
import com.adamglin.phosphoricons.regular.Scroll
import com.adamglin.phosphoricons.regular.Sliders
import com.adamglin.phosphoricons.regular.SlidersHorizontal
import com.adamglin.phosphoricons.regular.Smiley
import com.adamglin.phosphoricons.regular.Sparkle
import com.adamglin.phosphoricons.regular.TextAlignCenter
import com.adamglin.phosphoricons.regular.TextAlignLeft
import com.adamglin.phosphoricons.regular.TextAlignRight
import com.adamglin.phosphoricons.regular.Timer
import com.adamglin.phosphoricons.regular.UserFocus
import com.adamglin.phosphoricons.regular.VideoCamera

/**
 * Centralized Phosphor Icons for the Native Camera & Creator Studio.
 */
object CameraIcons {
    val Camera: ImageVector get() = PhosphorIcons.Regular.Camera
    val CameraSlash: ImageVector get() = PhosphorIcons.Regular.CameraSlash
    val VideoCamera: ImageVector get() = PhosphorIcons.Regular.VideoCamera
    val FlipCamera: ImageVector get() = PhosphorIcons.Regular.ArrowsClockwise
    val FlipCameraBold: ImageVector get() = PhosphorIcons.Bold.ArrowsClockwise
    val HorizonLock: ImageVector get() = PhosphorIcons.Regular.Compass

    // Left vertical tool rail (matching creator studio controls)
    val Music: ImageVector get() = PhosphorIcons.Regular.MusicNotes
    val GreenScreen: ImageVector get() = PhosphorIcons.Regular.UserFocus
    val Timer: ImageVector get() = PhosphorIcons.Regular.Timer
    val TimerActive: ImageVector get() = PhosphorIcons.Fill.Timer
    val Speed: ImageVector get() = PhosphorIcons.Regular.Gauge
    val Teleprompter: ImageVector get() = PhosphorIcons.Regular.Scroll
    val Filters: ImageVector get() = PhosphorIcons.Regular.Aperture
    val Retouch: ImageVector get() = PhosphorIcons.Regular.MagicWand
    val Effects: ImageVector get() = PhosphorIcons.Regular.Sparkle
    val EffectsActive: ImageVector get() = PhosphorIcons.Fill.Sparkle

    // Flash & capture controls
    val FlashOff: ImageVector get() = PhosphorIcons.Regular.LightningSlash
    val FlashOn: ImageVector get() = PhosphorIcons.Fill.Lightning
    val FlashAuto: ImageVector get() = PhosphorIcons.Regular.Lightning
    val RecordActive: ImageVector get() = PhosphorIcons.Fill.Record
    val StopRecording: ImageVector get() = PhosphorIcons.Fill.Stop
    val PauseRecording: ImageVector get() = PhosphorIcons.Regular.Pause
    val ResumeRecording: ImageVector get() = PhosphorIcons.Regular.Play

    // Framing, hardware settings & studio overlays
    val QualitySettings: ImageVector get() = PhosphorIcons.Regular.SlidersHorizontal
    val QualitySettingsBold: ImageVector get() = PhosphorIcons.Bold.SlidersHorizontal
    val Sliders: ImageVector get() = PhosphorIcons.Regular.Sliders
    val Grid: ImageVector get() = PhosphorIcons.Regular.GridFour
    val Level: ImageVector get() = PhosphorIcons.Regular.Screencast
    val Mirror: ImageVector get() = PhosphorIcons.Regular.FlipHorizontal
    val Storyboard: ImageVector get() = PhosphorIcons.Regular.FilmSlate
    val IdeaNote: ImageVector get() = PhosphorIcons.Regular.Note
    val FaceRetouch: ImageVector get() = PhosphorIcons.Regular.Smiley
    val AlignLeft: ImageVector get() = PhosphorIcons.Regular.TextAlignLeft
    val AlignCenter: ImageVector get() = PhosphorIcons.Regular.TextAlignCenter
    val AlignRight: ImageVector get() = PhosphorIcons.Regular.TextAlignRight
}

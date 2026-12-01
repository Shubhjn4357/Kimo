package com.kimo.core.ui.icons

import androidx.compose.ui.graphics.vector.ImageVector
import com.adamglin.PhosphorIcons
import com.adamglin.phosphoricons.Bold
import com.adamglin.phosphoricons.Fill
import com.adamglin.phosphoricons.Regular
import com.adamglin.phosphoricons.bold.ArrowClockwise
import com.adamglin.phosphoricons.bold.ArrowCounterClockwise
import com.adamglin.phosphoricons.bold.ArrowsOutCardinal
import com.adamglin.phosphoricons.bold.Scissors
import com.adamglin.phosphoricons.fill.Diamond
import com.adamglin.phosphoricons.fill.Eye
import com.adamglin.phosphoricons.fill.Lock
import com.adamglin.phosphoricons.fill.Pause
import com.adamglin.phosphoricons.fill.Play
import com.adamglin.phosphoricons.fill.Stop
import com.adamglin.phosphoricons.regular.ArrowClockwise
import com.adamglin.phosphoricons.regular.ArrowCounterClockwise
import com.adamglin.phosphoricons.regular.ArrowsOutCardinal
import com.adamglin.phosphoricons.regular.ClosedCaptioning
import com.adamglin.phosphoricons.regular.CornersIn
import com.adamglin.phosphoricons.regular.CornersOut
import com.adamglin.phosphoricons.regular.Crop
import com.adamglin.phosphoricons.regular.Diamond
import com.adamglin.phosphoricons.regular.Eraser
import com.adamglin.phosphoricons.regular.Eye
import com.adamglin.phosphoricons.regular.EyeSlash
import com.adamglin.phosphoricons.regular.Faders
import com.adamglin.phosphoricons.regular.FastForward
import com.adamglin.phosphoricons.regular.FlipHorizontal
import com.adamglin.phosphoricons.regular.FrameCorners
import com.adamglin.phosphoricons.regular.Gauge
import com.adamglin.phosphoricons.regular.Lock
import com.adamglin.phosphoricons.regular.LockOpen
import com.adamglin.phosphoricons.regular.MagicWand
import com.adamglin.phosphoricons.regular.Palette
import com.adamglin.phosphoricons.regular.Pause
import com.adamglin.phosphoricons.regular.Play
import com.adamglin.phosphoricons.regular.PlayCircle
import com.adamglin.phosphoricons.regular.Rewind
import com.adamglin.phosphoricons.regular.Rows
import com.adamglin.phosphoricons.regular.Scissors
import com.adamglin.phosphoricons.regular.SkipBack
import com.adamglin.phosphoricons.regular.SkipForward
import com.adamglin.phosphoricons.regular.SlidersHorizontal
import com.adamglin.phosphoricons.regular.Sparkle
import com.adamglin.phosphoricons.regular.Stack
import com.adamglin.phosphoricons.regular.Stop
import com.adamglin.phosphoricons.regular.Subtitles
import com.adamglin.phosphoricons.regular.Swap
import com.adamglin.phosphoricons.regular.TextAa
import com.adamglin.phosphoricons.regular.TextT
import com.adamglin.phosphoricons.regular.Translate
import com.adamglin.phosphoricons.regular.UserFocus

/**
 * Centralized Phosphor Icons for the Timeline Editor & Post-Production Studio.
 */
object EditorIcons {
    // Transport
    val Play: ImageVector get() = PhosphorIcons.Fill.Play
    val PlayOutline: ImageVector get() = PhosphorIcons.Regular.Play
    val PlayCircle: ImageVector get() = PhosphorIcons.Regular.PlayCircle
    val Pause: ImageVector get() = PhosphorIcons.Fill.Pause
    val PauseOutline: ImageVector get() = PhosphorIcons.Regular.Pause
    val Stop: ImageVector get() = PhosphorIcons.Fill.Stop
    val StopOutline: ImageVector get() = PhosphorIcons.Regular.Stop
    val Rewind: ImageVector get() = PhosphorIcons.Regular.Rewind
    val FastForward: ImageVector get() = PhosphorIcons.Regular.FastForward
    val SkipPrevious: ImageVector get() = PhosphorIcons.Regular.SkipBack
    val SkipNext: ImageVector get() = PhosphorIcons.Regular.SkipForward

    // Undo / Redo & History
    val Undo: ImageVector get() = PhosphorIcons.Regular.ArrowCounterClockwise
    val UndoBold: ImageVector get() = PhosphorIcons.Bold.ArrowCounterClockwise
    val Redo: ImageVector get() = PhosphorIcons.Regular.ArrowClockwise
    val RedoBold: ImageVector get() = PhosphorIcons.Bold.ArrowClockwise

    // Clip & Track Actions
    val Split: ImageVector get() = PhosphorIcons.Regular.Scissors
    val SplitBold: ImageVector get() = PhosphorIcons.Bold.Scissors
    val Replace: ImageVector get() = PhosphorIcons.Regular.Swap
    val Layers: ImageVector get() = PhosphorIcons.Regular.Stack
    val TimelineRows: ImageVector get() = PhosphorIcons.Regular.Rows
    val Keyframe: ImageVector get() = PhosphorIcons.Regular.Diamond
    val KeyframeFilled: ImageVector get() = PhosphorIcons.Fill.Diamond
    val Lock: ImageVector get() = PhosphorIcons.Fill.Lock
    val LockOutline: ImageVector get() = PhosphorIcons.Regular.Lock
    val LockOpen: ImageVector get() = PhosphorIcons.Regular.LockOpen
    val Visible: ImageVector get() = PhosphorIcons.Fill.Eye
    val VisibleOutline: ImageVector get() = PhosphorIcons.Regular.Eye
    val Hidden: ImageVector get() = PhosphorIcons.Regular.EyeSlash

    // Transform, Framing, Color, Effects, Text & Captions
    val Transform: ImageVector get() = PhosphorIcons.Regular.ArrowsOutCardinal
    val TransformBold: ImageVector get() = PhosphorIcons.Bold.ArrowsOutCardinal
    val Crop: ImageVector get() = PhosphorIcons.Regular.Crop
    val AspectRatio: ImageVector get() = PhosphorIcons.Regular.FrameCorners
    val Flip: ImageVector get() = PhosphorIcons.Regular.FlipHorizontal
    val Fullscreen: ImageVector get() = PhosphorIcons.Regular.CornersOut
    val FullscreenExit: ImageVector get() = PhosphorIcons.Regular.CornersIn
    val FocusCenter: ImageVector get() = PhosphorIcons.Regular.UserFocus
    val Compare: ImageVector get() = PhosphorIcons.Regular.Faders

    val ColorPalette: ImageVector get() = PhosphorIcons.Regular.Palette
    val Tune: ImageVector get() = PhosphorIcons.Regular.SlidersHorizontal
    val Effects: ImageVector get() = PhosphorIcons.Regular.MagicWand
    val EffectsOff: ImageVector get() = PhosphorIcons.Regular.Eraser
    val Motion: ImageVector get() = PhosphorIcons.Regular.Sparkle
    val Speed: ImageVector get() = PhosphorIcons.Regular.Gauge

    val Text: ImageVector get() = PhosphorIcons.Regular.TextT
    val TextStyle: ImageVector get() = PhosphorIcons.Regular.TextAa
    val Subtitles: ImageVector get() = PhosphorIcons.Regular.ClosedCaptioning
    val CaptionTrack: ImageVector get() = PhosphorIcons.Regular.Subtitles
    val Translate: ImageVector get() = PhosphorIcons.Regular.Translate
}

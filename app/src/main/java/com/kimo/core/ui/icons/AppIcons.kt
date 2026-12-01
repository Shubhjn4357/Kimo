package com.kimo.core.ui.icons

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.adamglin.PhosphorIcons
import com.adamglin.phosphoricons.Bold
import com.adamglin.phosphoricons.Fill
import com.adamglin.phosphoricons.Regular
import com.adamglin.phosphoricons.bold.ArrowDown
import com.adamglin.phosphoricons.bold.ArrowLeft
import com.adamglin.phosphoricons.bold.ArrowRight
import com.adamglin.phosphoricons.bold.ArrowUp
import com.adamglin.phosphoricons.bold.CaretDown
import com.adamglin.phosphoricons.bold.CaretLeft
import com.adamglin.phosphoricons.bold.CaretRight
import com.adamglin.phosphoricons.bold.CaretUp
import com.adamglin.phosphoricons.bold.Check
import com.adamglin.phosphoricons.bold.DotsSixVertical
import com.adamglin.phosphoricons.bold.Plus
import com.adamglin.phosphoricons.bold.X
import com.adamglin.phosphoricons.fill.CheckCircle
import com.adamglin.phosphoricons.fill.Heart
import com.adamglin.phosphoricons.fill.PushPin
import com.adamglin.phosphoricons.fill.SealCheck
import com.adamglin.phosphoricons.fill.ShieldCheck
import com.adamglin.phosphoricons.fill.Sparkle
import com.adamglin.phosphoricons.fill.Star
import com.adamglin.phosphoricons.fill.Warning
import com.adamglin.phosphoricons.regular.ArrowClockwise
import com.adamglin.phosphoricons.regular.ArrowCounterClockwise
import com.adamglin.phosphoricons.regular.ArrowDown
import com.adamglin.phosphoricons.regular.ArrowLeft
import com.adamglin.phosphoricons.regular.ArrowRight
import com.adamglin.phosphoricons.regular.ArrowUp
import com.adamglin.phosphoricons.regular.ArrowsClockwise
import com.adamglin.phosphoricons.regular.ArrowsDownUp
import com.adamglin.phosphoricons.regular.ArrowsLeftRight
import com.adamglin.phosphoricons.regular.Broom
import com.adamglin.phosphoricons.regular.CaretDown
import com.adamglin.phosphoricons.regular.CaretLeft
import com.adamglin.phosphoricons.regular.CaretRight
import com.adamglin.phosphoricons.regular.CaretUp
import com.adamglin.phosphoricons.regular.Check
import com.adamglin.phosphoricons.regular.CheckCircle
import com.adamglin.phosphoricons.regular.CheckSquare
import com.adamglin.phosphoricons.regular.Circle
import com.adamglin.phosphoricons.regular.ClipboardText
import com.adamglin.phosphoricons.regular.Clock
import com.adamglin.phosphoricons.regular.ClockCounterClockwise
import com.adamglin.phosphoricons.regular.Copy
import com.adamglin.phosphoricons.regular.DotsThree
import com.adamglin.phosphoricons.regular.FloppyDisk
import com.adamglin.phosphoricons.regular.Funnel
import com.adamglin.phosphoricons.regular.GearSix
import com.adamglin.phosphoricons.regular.HardDrives
import com.adamglin.phosphoricons.regular.Heart
import com.adamglin.phosphoricons.regular.Info
import com.adamglin.phosphoricons.regular.Link
import com.adamglin.phosphoricons.regular.LinkBreak
import com.adamglin.phosphoricons.regular.List
import com.adamglin.phosphoricons.regular.MagnifyingGlass
import com.adamglin.phosphoricons.regular.Minus
import com.adamglin.phosphoricons.regular.MinusCircle
import com.adamglin.phosphoricons.regular.PencilSimple
import com.adamglin.phosphoricons.regular.Plus
import com.adamglin.phosphoricons.regular.PlusCircle
import com.adamglin.phosphoricons.regular.PushPin
import com.adamglin.phosphoricons.regular.SealCheck
import com.adamglin.phosphoricons.regular.Selection
import com.adamglin.phosphoricons.regular.ShieldCheck
import com.adamglin.phosphoricons.regular.Sparkle
import com.adamglin.phosphoricons.regular.Square
import com.adamglin.phosphoricons.regular.SquaresFour
import com.adamglin.phosphoricons.regular.Star
import com.adamglin.phosphoricons.regular.Trash
import com.adamglin.phosphoricons.regular.Warning
import com.adamglin.phosphoricons.regular.WifiHigh
import com.adamglin.phosphoricons.regular.X
import com.adamglin.phosphoricons.regular.XCircle

/**
 * Standardized Phosphor icon dimensions across the entire Kimo Creator Studio.
 */
object AppIconSize {
    val Xs = 14.dp
    val Sm = 18.dp
    val Md = 22.dp
    val Lg = 26.dp
    val Xl = 32.dp
}

/**
 * Centralized Phosphor Icons for general UI actions, status, and system indicators.
 * Regular = default controls, Bold = emphasized/selected, Fill = active states.
 */
object AppIcons {
    val Add: ImageVector get() = PhosphorIcons.Regular.Plus
    val AddBold: ImageVector get() = PhosphorIcons.Bold.Plus
    val AddCircle: ImageVector get() = PhosphorIcons.Regular.PlusCircle
    val Remove: ImageVector get() = PhosphorIcons.Regular.Minus
    val RemoveCircle: ImageVector get() = PhosphorIcons.Regular.MinusCircle
    val Close: ImageVector get() = PhosphorIcons.Regular.X
    val CloseBold: ImageVector get() = PhosphorIcons.Bold.X
    val Cancel: ImageVector get() = PhosphorIcons.Regular.XCircle

    val Back: ImageVector get() = PhosphorIcons.Regular.ArrowLeft
    val BackBold: ImageVector get() = PhosphorIcons.Bold.ArrowLeft
    val Forward: ImageVector get() = PhosphorIcons.Regular.ArrowRight
    val ForwardBold: ImageVector get() = PhosphorIcons.Bold.ArrowRight
    val ArrowUp: ImageVector get() = PhosphorIcons.Regular.ArrowUp
    val ArrowUpBold: ImageVector get() = PhosphorIcons.Bold.ArrowUp
    val ArrowDown: ImageVector get() = PhosphorIcons.Regular.ArrowDown
    val ArrowDownBold: ImageVector get() = PhosphorIcons.Bold.ArrowDown

    val ChevronLeft: ImageVector get() = PhosphorIcons.Bold.CaretLeft
    val ChevronRight: ImageVector get() = PhosphorIcons.Bold.CaretRight
    val ExpandMore: ImageVector get() = PhosphorIcons.Bold.CaretDown
    val ExpandLess: ImageVector get() = PhosphorIcons.Bold.CaretUp
    val CaretDown: ImageVector get() = PhosphorIcons.Regular.CaretDown
    val CaretUp: ImageVector get() = PhosphorIcons.Regular.CaretUp
    val CaretLeft: ImageVector get() = PhosphorIcons.Regular.CaretLeft
    val CaretRight: ImageVector get() = PhosphorIcons.Regular.CaretRight

    val Check: ImageVector get() = PhosphorIcons.Bold.Check
    val CheckRegular: ImageVector get() = PhosphorIcons.Regular.Check
    val CheckCircle: ImageVector get() = PhosphorIcons.Regular.CheckCircle
    val CheckCircleFilled: ImageVector get() = PhosphorIcons.Fill.CheckCircle
    val Verified: ImageVector get() = PhosphorIcons.Fill.SealCheck
    val VerifiedRegular: ImageVector get() = PhosphorIcons.Regular.SealCheck
    val ShieldVerified: ImageVector get() = PhosphorIcons.Fill.ShieldCheck
    val ShieldRegular: ImageVector get() = PhosphorIcons.Regular.ShieldCheck

    val Search: ImageVector get() = PhosphorIcons.Regular.MagnifyingGlass
    val Filter: ImageVector get() = PhosphorIcons.Regular.Funnel
    val More: ImageVector get() = PhosphorIcons.Regular.DotsThree
    val DragHandle: ImageVector get() = PhosphorIcons.Bold.DotsSixVertical
    val Edit: ImageVector get() = PhosphorIcons.Regular.PencilSimple
    val Delete: ImageVector get() = PhosphorIcons.Regular.Trash
    val Sweep: ImageVector get() = PhosphorIcons.Regular.Broom
    val Copy: ImageVector get() = PhosphorIcons.Regular.Copy
    val Paste: ImageVector get() = PhosphorIcons.Regular.ClipboardText
    val Save: ImageVector get() = PhosphorIcons.Regular.FloppyDisk
    val Refresh: ImageVector get() = PhosphorIcons.Regular.ArrowsClockwise
    val Reset: ImageVector get() = PhosphorIcons.Regular.ArrowCounterClockwise
    val Restore: ImageVector get() = PhosphorIcons.Regular.ClockCounterClockwise
    val History: ImageVector get() = PhosphorIcons.Regular.ClockCounterClockwise
    val Clock: ImageVector get() = PhosphorIcons.Regular.Clock
    val Swap: ImageVector get() = PhosphorIcons.Regular.ArrowsLeftRight
    val Link: ImageVector get() = PhosphorIcons.Regular.Link
    val LinkOff: ImageVector get() = PhosphorIcons.Regular.LinkBreak
    val Reorder: ImageVector get() = PhosphorIcons.Regular.ArrowsDownUp
    val Wifi: ImageVector get() = PhosphorIcons.Regular.WifiHigh

    val Star: ImageVector get() = PhosphorIcons.Regular.Star
    val StarFilled: ImageVector get() = PhosphorIcons.Fill.Star
    val Heart: ImageVector get() = PhosphorIcons.Regular.Heart
    val HeartFilled: ImageVector get() = PhosphorIcons.Fill.Heart
    val Pin: ImageVector get() = PhosphorIcons.Regular.PushPin
    val PinFilled: ImageVector get() = PhosphorIcons.Fill.PushPin
    val Sparkle: ImageVector get() = PhosphorIcons.Regular.Sparkle
    val SparkleFilled: ImageVector get() = PhosphorIcons.Fill.Sparkle

    val Warning: ImageVector get() = PhosphorIcons.Regular.Warning
    val WarningFilled: ImageVector get() = PhosphorIcons.Fill.Warning
    val Info: ImageVector get() = PhosphorIcons.Regular.Info
    val ErrorCircle: ImageVector get() = PhosphorIcons.Regular.XCircle

    val Settings: ImageVector get() = PhosphorIcons.Regular.GearSix
    val Storage: ImageVector get() = PhosphorIcons.Regular.HardDrives
    val Grid: ImageVector get() = PhosphorIcons.Regular.SquaresFour
    val ListView: ImageVector get() = PhosphorIcons.Regular.List
    val SelectAll: ImageVector get() = PhosphorIcons.Regular.Selection
    val CheckboxChecked: ImageVector get() = PhosphorIcons.Regular.CheckSquare
    val CheckboxUnchecked: ImageVector get() = PhosphorIcons.Regular.Square
    val RadioUnchecked: ImageVector get() = PhosphorIcons.Regular.Circle
    val Category: ImageVector get() = PhosphorIcons.Regular.SquaresFour
    val RotateCw: ImageVector get() = PhosphorIcons.Regular.ArrowClockwise
}

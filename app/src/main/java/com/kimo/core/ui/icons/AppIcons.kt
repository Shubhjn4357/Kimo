package com.kimo.core.ui.icons

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.kimo.core.ui.icons.KimoIconGeometry.STROKE_BOLD
import com.kimo.core.ui.icons.KimoIconGeometry.build
import com.kimo.core.ui.icons.KimoIconGeometry.circle
import com.kimo.core.ui.icons.KimoIconGeometry.fill
import com.kimo.core.ui.icons.KimoIconGeometry.roundRect
import com.kimo.core.ui.icons.KimoIconGeometry.stroke

/**
 * Standardized custom SVG icon dimensions across the entire Kimo Creator Studio.
 */
object AppIconSize {
    val Xs = 14.dp
    val Sm = 18.dp
    val Md = 22.dp
    val Lg = 26.dp
    val Xl = 32.dp
}

/**
 * Internally authored custom SVG icons for general UI actions, status, and system indicators.
 */
object AppIcons {
    val Add: ImageVector by lazy {
        build("Add") {
            stroke {
                moveTo(12f, 5f); lineTo(12f, 19f)
                moveTo(5f, 12f); lineTo(19f, 12f)
            }
        }
    }

    val AddBold: ImageVector by lazy {
        build("AddBold") {
            stroke(STROKE_BOLD) {
                moveTo(12f, 5f); lineTo(12f, 19f)
                moveTo(5f, 12f); lineTo(19f, 12f)
            }
        }
    }

    val AddCircle: ImageVector by lazy {
        build("AddCircle") {
            stroke {
                circle(12f, 12f, 8.8f)
                moveTo(12f, 8.4f); lineTo(12f, 15.6f)
                moveTo(8.4f, 12f); lineTo(15.6f, 12f)
            }
        }
    }

    val Remove: ImageVector by lazy {
        build("Remove") {
            stroke { moveTo(5.5f, 12f); lineTo(18.5f, 12f) }
        }
    }

    val RemoveCircle: ImageVector by lazy {
        build("RemoveCircle") {
            stroke {
                circle(12f, 12f, 8.8f)
                moveTo(8.4f, 12f); lineTo(15.6f, 12f)
            }
        }
    }

    val Close: ImageVector by lazy {
        build("Close") {
            stroke {
                moveTo(6f, 6f); lineTo(18f, 18f)
                moveTo(18f, 6f); lineTo(6f, 18f)
            }
        }
    }

    val CloseBold: ImageVector by lazy {
        build("CloseBold") {
            stroke(STROKE_BOLD) {
                moveTo(6f, 6f); lineTo(18f, 18f)
                moveTo(18f, 6f); lineTo(6f, 18f)
            }
        }
    }

    val Cancel: ImageVector by lazy {
        build("Cancel") {
            stroke {
                circle(12f, 12f, 8.8f)
                moveTo(9.2f, 9.2f); lineTo(14.8f, 14.8f)
                moveTo(14.8f, 9.2f); lineTo(9.2f, 14.8f)
            }
        }
    }

    val Back: ImageVector by lazy {
        build("Back") {
            stroke {
                moveTo(19f, 12f); lineTo(5.5f, 12f)
                moveTo(11f, 6.5f); lineTo(5.5f, 12f); lineTo(11f, 17.5f)
            }
        }
    }

    val BackBold: ImageVector by lazy {
        build("BackBold") {
            stroke(STROKE_BOLD) {
                moveTo(19f, 12f); lineTo(5.5f, 12f)
                moveTo(11f, 6.5f); lineTo(5.5f, 12f); lineTo(11f, 17.5f)
            }
        }
    }

    val Forward: ImageVector by lazy {
        build("Forward") {
            stroke {
                moveTo(5f, 12f); lineTo(18.5f, 12f)
                moveTo(13f, 6.5f); lineTo(18.5f, 12f); lineTo(13f, 17.5f)
            }
        }
    }

    val ForwardBold: ImageVector by lazy {
        build("ForwardBold") {
            stroke(STROKE_BOLD) {
                moveTo(5f, 12f); lineTo(18.5f, 12f)
                moveTo(13f, 6.5f); lineTo(18.5f, 12f); lineTo(13f, 17.5f)
            }
        }
    }

    val ArrowUp: ImageVector by lazy {
        build("ArrowUp") {
            stroke {
                moveTo(12f, 19f); lineTo(12f, 5.5f)
                moveTo(6.5f, 11f); lineTo(12f, 5.5f); lineTo(17.5f, 11f)
            }
        }
    }

    val ArrowUpBold: ImageVector by lazy {
        build("ArrowUpBold") {
            stroke(STROKE_BOLD) {
                moveTo(12f, 19f); lineTo(12f, 5.5f)
                moveTo(6.5f, 11f); lineTo(12f, 5.5f); lineTo(17.5f, 11f)
            }
        }
    }

    val ArrowDown: ImageVector by lazy {
        build("ArrowDown") {
            stroke {
                moveTo(12f, 5f); lineTo(12f, 18.5f)
                moveTo(6.5f, 13f); lineTo(12f, 18.5f); lineTo(17.5f, 13f)
            }
        }
    }

    val ArrowDownBold: ImageVector by lazy {
        build("ArrowDownBold") {
            stroke(STROKE_BOLD) {
                moveTo(12f, 5f); lineTo(12f, 18.5f)
                moveTo(6.5f, 13f); lineTo(12f, 18.5f); lineTo(17.5f, 13f)
            }
        }
    }

    val ChevronLeft: ImageVector by lazy {
        build("ChevronLeft") {
            stroke(STROKE_BOLD) {
                moveTo(14.8f, 6f); lineTo(8.8f, 12f); lineTo(14.8f, 18f)
            }
        }
    }

    val ChevronRight: ImageVector by lazy {
        build("ChevronRight") {
            stroke(STROKE_BOLD) {
                moveTo(9.2f, 6f); lineTo(15.2f, 12f); lineTo(9.2f, 18f)
            }
        }
    }

    val ExpandMore: ImageVector by lazy {
        build("ExpandMore") {
            stroke(STROKE_BOLD) {
                moveTo(6f, 9.2f); lineTo(12f, 15.2f); lineTo(18f, 9.2f)
            }
        }
    }

    val ExpandLess: ImageVector by lazy {
        build("ExpandLess") {
            stroke(STROKE_BOLD) {
                moveTo(6f, 14.8f); lineTo(12f, 8.8f); lineTo(18f, 14.8f)
            }
        }
    }

    val CaretDown: ImageVector by lazy {
        build("CaretDown") {
            stroke { moveTo(6.5f, 9.5f); lineTo(12f, 15f); lineTo(17.5f, 9.5f) }
        }
    }

    val CaretUp: ImageVector by lazy {
        build("CaretUp") {
            stroke { moveTo(6.5f, 14.5f); lineTo(12f, 9f); lineTo(17.5f, 14.5f) }
        }
    }

    val CaretLeft: ImageVector by lazy {
        build("CaretLeft") {
            stroke { moveTo(14.5f, 6.5f); lineTo(9f, 12f); lineTo(14.5f, 17.5f) }
        }
    }

    val CaretRight: ImageVector by lazy {
        build("CaretRight") {
            stroke { moveTo(9.5f, 6.5f); lineTo(15f, 12f); lineTo(9.5f, 17.5f) }
        }
    }

    val Check: ImageVector by lazy {
        build("Check") {
            stroke(STROKE_BOLD) { moveTo(5f, 12.5f); lineTo(9.5f, 17f); lineTo(19f, 7.2f) }
        }
    }

    val CheckRegular: ImageVector by lazy {
        build("CheckRegular") {
            stroke { moveTo(5f, 12.5f); lineTo(9.5f, 17f); lineTo(19f, 7.2f) }
        }
    }

    val CheckCircle: ImageVector by lazy {
        build("CheckCircle") {
            stroke {
                circle(12f, 12f, 8.8f)
                moveTo(8.5f, 12.2f); lineTo(10.8f, 14.5f); lineTo(15.6f, 9.6f)
            }
        }
    }

    val CheckCircleFilled: ImageVector by lazy {
        build("CheckCircleFilled") {
            fill {
                moveTo(12f, 2.8f)
                arcTo(9.2f, 9.2f, 0f, true, false, 12f, 21.2f)
                arcTo(9.2f, 9.2f, 0f, true, false, 12f, 2.8f)
                close()
                moveTo(10.8f, 15.8f); lineTo(7.4f, 12.4f); lineTo(8.7f, 11.1f); lineTo(10.8f, 13.2f)
                lineTo(15.3f, 8.7f); lineTo(16.6f, 10f); close()
            }
        }
    }

    val Verified: ImageVector by lazy {
        build("Verified") {
            fill {
                moveTo(12f, 2.6f); lineTo(14.5f, 4.4f); lineTo(17.6f, 4.2f); lineTo(18.9f, 7f)
                lineTo(21.2f, 9f); lineTo(20.6f, 12f); lineTo(21.2f, 15f); lineTo(18.9f, 17f)
                lineTo(17.6f, 19.8f); lineTo(14.5f, 19.6f); lineTo(12f, 21.4f); lineTo(9.5f, 19.6f)
                lineTo(6.4f, 19.8f); lineTo(5.1f, 17f); lineTo(2.8f, 15f); lineTo(3.4f, 12f)
                lineTo(2.8f, 9f); lineTo(5.1f, 7f); lineTo(6.4f, 4.2f); lineTo(9.5f, 4.4f); close()
                moveTo(10.7f, 15.4f); lineTo(7.6f, 12.3f); lineTo(8.9f, 11f); lineTo(10.7f, 12.8f)
                lineTo(15.1f, 8.4f); lineTo(16.4f, 9.7f); close()
            }
        }
    }

    val VerifiedRegular: ImageVector by lazy {
        build("VerifiedRegular") {
            stroke {
                moveTo(12f, 3f); lineTo(14.4f, 4.6f); lineTo(17.4f, 4.4f); lineTo(18.6f, 7.1f)
                lineTo(20.8f, 9f); lineTo(20.2f, 12f); lineTo(20.8f, 15f); lineTo(18.6f, 16.9f)
                lineTo(17.4f, 19.6f); lineTo(14.4f, 19.4f); lineTo(12f, 21f); lineTo(9.6f, 19.4f)
                lineTo(6.6f, 19.6f); lineTo(5.4f, 16.9f); lineTo(3.2f, 15f); lineTo(3.8f, 12f)
                lineTo(3.2f, 9f); lineTo(5.4f, 7.1f); lineTo(6.6f, 4.4f); lineTo(9.6f, 4.6f); close()
                moveTo(8.6f, 12.2f); lineTo(10.9f, 14.5f); lineTo(15.6f, 9.7f)
            }
        }
    }

    val ShieldVerified: ImageVector by lazy {
        build("ShieldVerified") {
            fill {
                moveTo(12f, 2.8f); lineTo(19.5f, 5.6f); lineTo(19.5f, 11.8f)
                quadTo(19.5f, 17.5f, 12f, 21.2f); quadTo(4.5f, 17.5f, 4.5f, 11.8f)
                lineTo(4.5f, 5.6f); close()
                moveTo(10.8f, 15.2f); lineTo(7.8f, 12.2f); lineTo(9.1f, 10.9f); lineTo(10.8f, 12.6f)
                lineTo(15f, 8.4f); lineTo(16.3f, 9.7f); close()
            }
        }
    }

    val ShieldRegular: ImageVector by lazy {
        build("ShieldRegular") {
            stroke {
                moveTo(12f, 3.2f); lineTo(19.2f, 5.9f); lineTo(19.2f, 11.8f)
                quadTo(19.2f, 17.2f, 12f, 20.8f); quadTo(4.8f, 17.2f, 4.8f, 11.8f)
                lineTo(4.8f, 5.9f); close()
                moveTo(8.8f, 12f); lineTo(11f, 14.2f); lineTo(15.4f, 9.8f)
            }
        }
    }

    val Search: ImageVector by lazy {
        build("Search") {
            stroke {
                circle(10.6f, 10.6f, 6.4f)
                moveTo(15.2f, 15.2f); lineTo(20f, 20f)
            }
        }
    }

    val Filter: ImageVector by lazy {
        build("Filter") {
            stroke {
                moveTo(4f, 5.5f); lineTo(20f, 5.5f); lineTo(14f, 12.4f); lineTo(14f, 18.8f)
                lineTo(10f, 16.8f); lineTo(10f, 12.4f); close()
            }
        }
    }

    val More: ImageVector by lazy {
        build("More") {
            fill {
                circle(6f, 12f, 1.5f)
                circle(12f, 12f, 1.5f)
                circle(18f, 12f, 1.5f)
            }
        }
    }

    val DragHandle: ImageVector by lazy {
        build("DragHandle") {
            fill {
                circle(9.5f, 6.5f, 1.35f)
                circle(14.5f, 6.5f, 1.35f)
                circle(9.5f, 12f, 1.35f)
                circle(14.5f, 12f, 1.35f)
                circle(9.5f, 17.5f, 1.35f)
                circle(14.5f, 17.5f, 1.35f)
            }
        }
    }

    val Edit: ImageVector by lazy {
        build("Edit") {
            stroke {
                moveTo(4.5f, 19.5f); lineTo(5.4f, 15.4f); lineTo(16.6f, 4.2f)
                quadTo(17.6f, 3.2f, 18.8f, 4.4f); lineTo(19.6f, 5.2f)
                quadTo(20.8f, 6.4f, 19.8f, 7.4f); lineTo(8.6f, 18.6f); close()
                moveTo(14.4f, 6.4f); lineTo(17.6f, 9.6f)
            }
        }
    }

    val Delete: ImageVector by lazy {
        build("Delete") {
            stroke {
                moveTo(4.5f, 6.5f); lineTo(19.5f, 6.5f)
                moveTo(9.2f, 6.5f); lineTo(9.8f, 4f); lineTo(14.2f, 4f); lineTo(14.8f, 6.5f)
                moveTo(6.5f, 6.5f); lineTo(7.4f, 19f); quadTo(7.5f, 20f, 8.6f, 20f)
                lineTo(15.4f, 20f); quadTo(16.5f, 20f, 16.6f, 19f); lineTo(17.5f, 6.5f)
                moveTo(10.2f, 10.2f); lineTo(10.4f, 16.5f)
                moveTo(13.8f, 10.2f); lineTo(13.6f, 16.5f)
            }
        }
    }

    val Sweep: ImageVector by lazy {
        build("Sweep") {
            stroke {
                moveTo(18f, 3.8f); lineTo(11.8f, 10f)
                moveTo(9f, 10.2f); lineTo(13.8f, 15f); lineTo(8.5f, 20.2f)
                lineTo(4.2f, 19.2f); lineTo(3.8f, 15.5f); close()
                moveTo(6.2f, 14f); lineTo(10f, 17.8f)
            }
        }
    }

    val Copy: ImageVector by lazy {
        build("Copy") {
            stroke {
                roundRect(8.2f, 8.2f, 19.5f, 19.5f, 2.2f)
                moveTo(15.8f, 8.2f); lineTo(15.8f, 5.8f); quadTo(15.8f, 4.5f, 14.5f, 4.5f)
                lineTo(5.8f, 4.5f); quadTo(4.5f, 4.5f, 4.5f, 5.8f); lineTo(4.5f, 14.5f)
                quadTo(4.5f, 15.8f, 5.8f, 15.8f); lineTo(8.2f, 15.8f)
            }
        }
    }

    val Paste: ImageVector by lazy {
        build("Paste") {
            stroke {
                roundRect(5f, 5f, 19f, 20f, 2.2f)
                roundRect(8.8f, 3.2f, 15.2f, 6.6f, 1.2f)
                moveTo(8.5f, 11.2f); lineTo(15.5f, 11.2f)
                moveTo(8.5f, 14.8f); lineTo(14f, 14.8f)
            }
        }
    }

    val Save: ImageVector by lazy {
        build("Save") {
            stroke {
                moveTo(5.5f, 4f); lineTo(16.2f, 4f); lineTo(19.8f, 7.6f); lineTo(19.8f, 18.8f)
                quadTo(19.8f, 20f, 18.6f, 20f); lineTo(5.5f, 20f)
                quadTo(4.2f, 20f, 4.2f, 18.8f); lineTo(4.2f, 5.2f)
                quadTo(4.2f, 4f, 5.5f, 4f); close()
                roundRect(8f, 4f, 15f, 8.6f, 0.8f)
                roundRect(7.4f, 13.5f, 16.6f, 20f, 1f)
            }
        }
    }

    val Refresh: ImageVector by lazy {
        build("Refresh") {
            stroke {
                moveTo(19.2f, 10.2f); arcTo(7.4f, 7.4f, 0f, false, false, 6.2f, 7.4f)
                moveTo(19.5f, 5.6f); lineTo(19.4f, 10.4f); lineTo(14.8f, 10.2f)
                moveTo(4.8f, 13.8f); arcTo(7.4f, 7.4f, 0f, false, false, 17.8f, 16.6f)
                moveTo(4.5f, 18.4f); lineTo(4.6f, 13.6f); lineTo(9.2f, 13.8f)
            }
        }
    }

    val Reset: ImageVector by lazy {
        build("Reset") {
            stroke {
                moveTo(4.8f, 11.8f); arcTo(7.5f, 7.5f, 0f, true, false, 7f, 6.8f)
                moveTo(4.6f, 5.2f); lineTo(4.5f, 9.8f); lineTo(9.1f, 9.6f)
            }
        }
    }

    val Restore: ImageVector by lazy {
        build("Restore") {
            stroke {
                moveTo(4.6f, 12f); arcTo(7.6f, 7.6f, 0f, true, false, 6.8f, 6.6f)
                moveTo(4.5f, 5f); lineTo(4.5f, 9.2f); lineTo(8.8f, 9.2f)
                moveTo(12f, 8.2f); lineTo(12f, 12.2f); lineTo(15f, 14f)
            }
        }
    }

    val History: ImageVector by lazy { Restore }

    val Clock: ImageVector by lazy {
        build("Clock") {
            stroke {
                circle(12f, 12f, 8.8f)
                moveTo(12f, 7.5f); lineTo(12f, 12f); lineTo(15.2f, 14f)
            }
        }
    }

    val Swap: ImageVector by lazy {
        build("Swap") {
            stroke {
                moveTo(5f, 8.5f); lineTo(19f, 8.5f)
                moveTo(15.2f, 5f); lineTo(19f, 8.5f); lineTo(15.2f, 12f)
                moveTo(19f, 15.5f); lineTo(5f, 15.5f)
                moveTo(8.8f, 12f); lineTo(5f, 15.5f); lineTo(8.8f, 19f)
            }
        }
    }

    val Link: ImageVector by lazy {
        build("Link") {
            stroke {
                moveTo(10.2f, 13.8f); lineTo(13.8f, 10.2f)
                moveTo(9.2f, 15.8f); lineTo(7.4f, 17.6f); arcTo(3.2f, 3.2f, 0f, false, true, 2.9f, 13.1f); lineTo(5.6f, 10.4f)
                arcTo(3.2f, 3.2f, 0f, false, true, 10.1f, 10.4f)
                moveTo(14.8f, 8.2f); lineTo(16.6f, 6.4f); arcTo(3.2f, 3.2f, 0f, false, true, 21.1f, 10.9f); lineTo(18.4f, 13.6f)
                arcTo(3.2f, 3.2f, 0f, false, true, 13.9f, 13.6f)
            }
        }
    }

    val LinkOff: ImageVector by lazy {
        build("LinkOff") {
            stroke {
                moveTo(4f, 4f); lineTo(20f, 20f)
                moveTo(9f, 15.8f); lineTo(7.4f, 17.4f); arcTo(3.2f, 3.2f, 0f, false, true, 2.9f, 12.9f); lineTo(5.2f, 10.6f)
                moveTo(14.8f, 8.2f); lineTo(16.6f, 6.4f); arcTo(3.2f, 3.2f, 0f, false, true, 21.1f, 10.9f); lineTo(18.8f, 13.2f)
            }
        }
    }

    val Reorder: ImageVector by lazy {
        build("Reorder") {
            stroke {
                moveTo(7.5f, 5f); lineTo(7.5f, 19f)
                moveTo(4.5f, 8f); lineTo(7.5f, 5f); lineTo(10.5f, 8f)
                moveTo(16.5f, 19f); lineTo(16.5f, 5f)
                moveTo(13.5f, 16f); lineTo(16.5f, 19f); lineTo(19.5f, 16f)
            }
        }
    }

    val Wifi: ImageVector by lazy {
        build("Wifi") {
            stroke {
                moveTo(3.5f, 9.2f); arcTo(12.2f, 12.2f, 0f, false, true, 20.5f, 9.2f)
                moveTo(6.8f, 12.6f); arcTo(7.6f, 7.6f, 0f, false, true, 17.2f, 12.6f)
                moveTo(10f, 16f); arcTo(3.2f, 3.2f, 0f, false, true, 14f, 16f)
                circle(12f, 18.8f, 0.8f)
            }
        }
    }

    val Star: ImageVector by lazy {
        build("Star") {
            stroke {
                moveTo(12f, 3.2f); lineTo(14.7f, 8.6f); lineTo(20.6f, 9.5f); lineTo(16.3f, 13.7f)
                lineTo(17.3f, 19.6f); lineTo(12f, 16.8f); lineTo(6.7f, 19.6f); lineTo(7.7f, 13.7f)
                lineTo(3.4f, 9.5f); lineTo(9.3f, 8.6f); close()
            }
        }
    }

    val StarFilled: ImageVector by lazy {
        build("StarFilled") {
            fill {
                moveTo(12f, 3f); lineTo(14.8f, 8.6f); lineTo(21f, 9.5f); lineTo(16.5f, 13.9f)
                lineTo(17.6f, 20f); lineTo(12f, 17.1f); lineTo(6.4f, 20f); lineTo(7.5f, 13.9f)
                lineTo(3f, 9.5f); lineTo(9.2f, 8.6f); close()
            }
        }
    }

    val Heart: ImageVector by lazy {
        build("Heart") {
            stroke {
                moveTo(12f, 19.8f)
                curveTo(6f, 15.6f, 3.5f, 12.2f, 3.5f, 8.6f)
                arcTo(4.4f, 4.4f, 0f, false, true, 12f, 7.1f)
                arcTo(4.4f, 4.4f, 0f, false, true, 20.5f, 8.6f)
                curveTo(20.5f, 12.2f, 18f, 15.6f, 12f, 19.8f)
                close()
            }
        }
    }

    val HeartFilled: ImageVector by lazy {
        build("HeartFilled") {
            fill {
                moveTo(12f, 20.2f)
                curveTo(5.8f, 15.8f, 3.2f, 12.2f, 3.2f, 8.5f)
                arcTo(4.6f, 4.6f, 0f, false, true, 12f, 6.8f)
                arcTo(4.6f, 4.6f, 0f, false, true, 20.8f, 8.5f)
                curveTo(20.8f, 12.2f, 18.2f, 15.8f, 12f, 20.2f)
                close()
            }
        }
    }

    val Pin: ImageVector by lazy {
        build("Pin") {
            stroke {
                moveTo(8.5f, 4.5f); lineTo(16.5f, 4.5f)
                moveTo(9.5f, 4.5f); lineTo(8.5f, 10.5f); lineTo(6f, 13.5f); lineTo(18f, 13.5f)
                lineTo(15.5f, 10.5f); lineTo(14.5f, 4.5f)
                moveTo(12f, 13.5f); lineTo(12f, 20.5f)
            }
        }
    }

    val PinFilled: ImageVector by lazy {
        build("PinFilled") {
            fill {
                moveTo(8.2f, 4f); lineTo(15.8f, 4f); lineTo(15f, 10.4f); lineTo(18.2f, 13.8f)
                lineTo(5.8f, 13.8f); lineTo(9f, 10.4f); close()
            }
            stroke(STROKE_BOLD) { moveTo(12f, 13.5f); lineTo(12f, 20.5f) }
        }
    }

    val Sparkle: ImageVector by lazy {
        build("Sparkle") {
            stroke {
                moveTo(12f, 3f); quadTo(13.2f, 10.8f, 21f, 12f)
                quadTo(13.2f, 13.2f, 12f, 21f); quadTo(10.8f, 13.2f, 3f, 12f)
                quadTo(10.8f, 10.8f, 12f, 3f); close()
            }
        }
    }

    val SparkleFilled: ImageVector by lazy {
        build("SparkleFilled") {
            fill {
                moveTo(12f, 2.6f); quadTo(13.3f, 10.7f, 21.4f, 12f)
                quadTo(13.3f, 13.3f, 12f, 21.4f); quadTo(10.7f, 13.3f, 2.6f, 12f)
                quadTo(10.7f, 10.7f, 12f, 2.6f); close()
            }
        }
    }

    val Warning: ImageVector by lazy {
        build("Warning") {
            stroke {
                moveTo(12f, 4f); lineTo(20.6f, 19.2f); lineTo(3.4f, 19.2f); close()
                moveTo(12f, 9.8f); lineTo(12f, 13.8f)
                circle(12f, 16.5f, 0.7f)
            }
        }
    }

    val WarningFilled: ImageVector by lazy {
        build("WarningFilled") {
            fill {
                moveTo(12f, 3.4f); lineTo(21f, 19.6f); lineTo(3f, 19.6f); close()
                moveTo(11.1f, 9.6f); lineTo(12.9f, 9.6f); lineTo(12.7f, 14.2f); lineTo(11.3f, 14.2f); close()
                circle(12f, 16.8f, 1f)
            }
        }
    }

    val Info: ImageVector by lazy {
        build("Info") {
            stroke {
                circle(12f, 12f, 8.8f)
                moveTo(12f, 11.2f); lineTo(12f, 16f)
                circle(12f, 8.2f, 0.7f)
            }
        }
    }

    val ErrorCircle: ImageVector by lazy { Cancel }

    val Settings: ImageVector by lazy {
        build("Settings") {
            stroke {
                circle(12f, 12f, 3.2f)
                moveTo(12f, 3.4f); lineTo(14.1f, 4.7f); lineTo(16.6f, 4.7f); lineTo(17.7f, 6.9f)
                lineTo(19.8f, 8.3f); lineTo(19.5f, 10.8f); lineTo(20.5f, 13f); lineTo(18.7f, 14.8f)
                lineTo(18.2f, 17.3f); lineTo(15.8f, 18.1f); lineTo(13.8f, 19.8f); lineTo(10.2f, 19.8f)
                lineTo(8.2f, 18.1f); lineTo(5.8f, 17.3f); lineTo(5.3f, 14.8f); lineTo(3.5f, 13f)
                lineTo(4.5f, 10.8f); lineTo(4.2f, 8.3f); lineTo(6.3f, 6.9f); lineTo(7.4f, 4.7f)
                lineTo(9.9f, 4.7f); close()
            }
        }
    }

    val Storage: ImageVector by lazy {
        build("Storage") {
            stroke {
                roundRect(4f, 4.5f, 20f, 10.5f, 2f)
                roundRect(4f, 13.5f, 20f, 19.5f, 2f)
                circle(7.6f, 7.5f, 0.8f)
                circle(7.6f, 16.5f, 0.8f)
                moveTo(11f, 7.5f); lineTo(16.8f, 7.5f)
                moveTo(11f, 16.5f); lineTo(16.8f, 16.5f)
            }
        }
    }

    val Grid: ImageVector by lazy {
        build("Grid") {
            stroke {
                roundRect(4f, 4f, 10.4f, 10.4f, 1.8f)
                roundRect(13.6f, 4f, 20f, 10.4f, 1.8f)
                roundRect(4f, 13.6f, 10.4f, 20f, 1.8f)
                roundRect(13.6f, 13.6f, 20f, 20f, 1.8f)
            }
        }
    }

    val ListView: ImageVector by lazy {
        build("ListView") {
            stroke {
                moveTo(8f, 6.5f); lineTo(20f, 6.5f)
                moveTo(8f, 12f); lineTo(20f, 12f)
                moveTo(8f, 17.5f); lineTo(20f, 17.5f)
                circle(4.5f, 6.5f, 0.8f)
                circle(4.5f, 12f, 0.8f)
                circle(4.5f, 17.5f, 0.8f)
            }
        }
    }

    val SelectAll: ImageVector by lazy {
        build("SelectAll") {
            stroke {
                moveTo(4f, 7.5f); lineTo(4f, 5f); quadTo(4f, 4f, 5f, 4f); lineTo(7.5f, 4f)
                moveTo(16.5f, 4f); lineTo(19f, 4f); quadTo(20f, 4f, 20f, 5f); lineTo(20f, 7.5f)
                moveTo(20f, 16.5f); lineTo(20f, 19f); quadTo(20f, 20f, 19f, 20f); lineTo(16.5f, 20f)
                moveTo(7.5f, 20f); lineTo(5f, 20f); quadTo(4f, 20f, 4f, 19f); lineTo(4f, 16.5f)
                roundRect(8f, 8f, 16f, 16f, 1.5f)
            }
        }
    }

    val CheckboxChecked: ImageVector by lazy {
        build("CheckboxChecked") {
            stroke {
                roundRect(4f, 4f, 20f, 20f, 3f)
                moveTo(8f, 12.2f); lineTo(10.8f, 15f); lineTo(16.2f, 9.2f)
            }
        }
    }

    val CheckboxUnchecked: ImageVector by lazy {
        build("CheckboxUnchecked") {
            stroke { roundRect(4f, 4f, 20f, 20f, 3f) }
        }
    }

    val RadioUnchecked: ImageVector by lazy {
        build("RadioUnchecked") {
            stroke { circle(12f, 12f, 8.2f) }
        }
    }

    val Category: ImageVector by lazy { Grid }

    val RotateCw: ImageVector by lazy {
        build("RotateCw") {
            stroke {
                moveTo(19.2f, 11.8f); arcTo(7.5f, 7.5f, 0f, true, true, 17f, 6.8f)
                moveTo(19.4f, 5.2f); lineTo(19.5f, 9.8f); lineTo(14.9f, 9.6f)
            }
        }
    }
}

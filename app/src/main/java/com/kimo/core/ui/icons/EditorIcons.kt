package com.kimo.core.ui.icons

import androidx.compose.ui.graphics.vector.ImageVector
import com.kimo.core.ui.icons.KimoIconGeometry.STROKE_BOLD
import com.kimo.core.ui.icons.KimoIconGeometry.build
import com.kimo.core.ui.icons.KimoIconGeometry.circle
import com.kimo.core.ui.icons.KimoIconGeometry.fill
import com.kimo.core.ui.icons.KimoIconGeometry.roundRect
import com.kimo.core.ui.icons.KimoIconGeometry.stroke

/**
 * Internally authored custom SVG icons for the Timeline Editor & Post-Production Studio.
 */
object EditorIcons {
    // Transport
    val Play: ImageVector by lazy {
        build("Play") {
            fill { moveTo(7.2f, 5.2f); lineTo(19.2f, 12f); lineTo(7.2f, 18.8f); close() }
        }
    }

    val PlayOutline: ImageVector by lazy {
        build("PlayOutline") {
            stroke { moveTo(7.5f, 5.5f); lineTo(18.5f, 12f); lineTo(7.5f, 18.5f); close() }
        }
    }

    val PlayCircle: ImageVector by lazy {
        build("PlayCircle") {
            stroke {
                circle(12f, 12f, 8.8f)
                moveTo(10f, 8.6f); lineTo(16f, 12f); lineTo(10f, 15.4f); close()
            }
        }
    }

    val Pause: ImageVector by lazy {
        build("Pause") {
            fill {
                roundRect(6.2f, 5.2f, 10.2f, 18.8f, 1.2f)
                roundRect(13.8f, 5.2f, 17.8f, 18.8f, 1.2f)
            }
        }
    }

    val PauseOutline: ImageVector by lazy {
        build("PauseOutline") {
            stroke {
                roundRect(6.5f, 5.5f, 10f, 18.5f, 1f)
                roundRect(14f, 5.5f, 17.5f, 18.5f, 1f)
            }
        }
    }

    val Stop: ImageVector by lazy {
        build("Stop") {
            fill { roundRect(6f, 6f, 18f, 18f, 2f) }
        }
    }

    val StopOutline: ImageVector by lazy {
        build("StopOutline") {
            stroke { roundRect(6f, 6f, 18f, 18f, 2f) }
        }
    }

    val Rewind: ImageVector by lazy {
        build("Rewind") {
            stroke {
                moveTo(11.5f, 7f); lineTo(5f, 12f); lineTo(11.5f, 17f); close()
                moveTo(19f, 7f); lineTo(12.5f, 12f); lineTo(19f, 17f); close()
            }
        }
    }

    val FastForward: ImageVector by lazy {
        build("FastForward") {
            stroke {
                moveTo(5f, 7f); lineTo(11.5f, 12f); lineTo(5f, 17f); close()
                moveTo(12.5f, 7f); lineTo(19f, 12f); lineTo(12.5f, 17f); close()
            }
        }
    }

    val SkipPrevious: ImageVector by lazy {
        build("SkipPrevious") {
            stroke {
                moveTo(6.5f, 6f); lineTo(6.5f, 18f)
                moveTo(17.5f, 6.5f); lineTo(9.8f, 12f); lineTo(17.5f, 17.5f); close()
            }
        }
    }

    val SkipNext: ImageVector by lazy {
        build("SkipNext") {
            stroke {
                moveTo(17.5f, 6f); lineTo(17.5f, 18f)
                moveTo(6.5f, 6.5f); lineTo(14.2f, 12f); lineTo(6.5f, 17.5f); close()
            }
        }
    }

    // Undo / Redo & History
    val Undo: ImageVector by lazy {
        build("Undo") {
            stroke {
                moveTo(6.2f, 9f); lineTo(14.2f, 9f); arcTo(5.2f, 5.2f, 0f, true, true, 14.2f, 19.4f); lineTo(8.5f, 19.4f)
                moveTo(9.8f, 5.4f); lineTo(5.8f, 9f); lineTo(9.8f, 12.6f)
            }
        }
    }

    val UndoBold: ImageVector by lazy {
        build("UndoBold") {
            stroke(STROKE_BOLD) {
                moveTo(6.2f, 9f); lineTo(14.2f, 9f); arcTo(5.2f, 5.2f, 0f, true, true, 14.2f, 19.4f); lineTo(8.5f, 19.4f)
                moveTo(9.8f, 5.4f); lineTo(5.8f, 9f); lineTo(9.8f, 12.6f)
            }
        }
    }

    val Redo: ImageVector by lazy {
        build("Redo") {
            stroke {
                moveTo(17.8f, 9f); lineTo(9.8f, 9f); arcTo(5.2f, 5.2f, 0f, true, false, 9.8f, 19.4f); lineTo(15.5f, 19.4f)
                moveTo(14.2f, 5.4f); lineTo(18.2f, 9f); lineTo(14.2f, 12.6f)
            }
        }
    }

    val RedoBold: ImageVector by lazy {
        build("RedoBold") {
            stroke(STROKE_BOLD) {
                moveTo(17.8f, 9f); lineTo(9.8f, 9f); arcTo(5.2f, 5.2f, 0f, true, false, 9.8f, 19.4f); lineTo(15.5f, 19.4f)
                moveTo(14.2f, 5.4f); lineTo(18.2f, 9f); lineTo(14.2f, 12.6f)
            }
        }
    }

    // Clip & Track Actions
    val Split: ImageVector by lazy {
        build("Split") {
            stroke {
                circle(6.8f, 7.2f, 2.4f)
                circle(6.8f, 16.8f, 2.4f)
                moveTo(8.8f, 8.8f); lineTo(19f, 17.2f)
                moveTo(8.8f, 15.2f); lineTo(19f, 6.8f)
            }
        }
    }

    val SplitBold: ImageVector by lazy {
        build("SplitBold") {
            stroke(STROKE_BOLD) {
                circle(6.8f, 7.2f, 2.4f)
                circle(6.8f, 16.8f, 2.4f)
                moveTo(8.8f, 8.8f); lineTo(19f, 17.2f)
                moveTo(8.8f, 15.2f); lineTo(19f, 6.8f)
            }
        }
    }

    val Replace: ImageVector by lazy { AppIcons.Swap }

    val Layers: ImageVector by lazy {
        build("Layers") {
            stroke {
                moveTo(12f, 4.2f); lineTo(20f, 8.6f); lineTo(12f, 13f); lineTo(4f, 8.6f); close()
                moveTo(4f, 12.4f); lineTo(12f, 16.8f); lineTo(20f, 12.4f)
                moveTo(4f, 16f); lineTo(12f, 20.2f); lineTo(20f, 16f)
            }
        }
    }

    val TimelineRows: ImageVector by lazy {
        build("TimelineRows") {
            stroke {
                roundRect(4f, 5f, 20f, 8.4f, 1.5f)
                roundRect(4f, 10.6f, 20f, 14f, 1.5f)
                roundRect(4f, 16.2f, 20f, 19.6f, 1.5f)
            }
        }
    }

    val Keyframe: ImageVector by lazy {
        build("Keyframe") {
            stroke { moveTo(12f, 4f); lineTo(20f, 12f); lineTo(12f, 20f); lineTo(4f, 12f); close() }
        }
    }

    val KeyframeFilled: ImageVector by lazy {
        build("KeyframeFilled") {
            fill { moveTo(12f, 3.6f); lineTo(20.4f, 12f); lineTo(12f, 20.4f); lineTo(3.6f, 12f); close() }
        }
    }

    val Lock: ImageVector by lazy {
        build("Lock") {
            fill { roundRect(5f, 10f, 19f, 20.2f, 2.4f) }
            stroke { moveTo(8.2f, 10f); lineTo(8.2f, 7.6f); arcTo(3.8f, 3.8f, 0f, false, true, 15.8f, 7.6f); lineTo(15.8f, 10f) }
        }
    }

    val LockOutline: ImageVector by lazy {
        build("LockOutline") {
            stroke {
                roundRect(5.2f, 10.2f, 18.8f, 20f, 2.2f)
                moveTo(8.2f, 10.2f); lineTo(8.2f, 7.6f); arcTo(3.8f, 3.8f, 0f, false, true, 15.8f, 7.6f); lineTo(15.8f, 10.2f)
            }
        }
    }

    val LockOpen: ImageVector by lazy {
        build("LockOpen") {
            stroke {
                roundRect(5.2f, 10.2f, 18.8f, 20f, 2.2f)
                moveTo(8.2f, 10.2f); lineTo(8.2f, 7.4f); arcTo(3.8f, 3.8f, 0f, false, true, 15.6f, 6.2f)
            }
        }
    }

    val Visible: ImageVector by lazy {
        build("Visible") {
            fill {
                moveTo(2.4f, 12f); quadTo(6.8f, 5.2f, 12f, 5.2f); quadTo(17.2f, 5.2f, 21.6f, 12f)
                quadTo(17.2f, 18.8f, 12f, 18.8f); quadTo(6.8f, 18.8f, 2.4f, 12f); close()
            }
        }
    }

    val VisibleOutline: ImageVector by lazy {
        build("VisibleOutline") {
            stroke {
                moveTo(2.8f, 12f); quadTo(7f, 5.8f, 12f, 5.8f); quadTo(17f, 5.8f, 21.2f, 12f)
                quadTo(17f, 18.2f, 12f, 18.2f); quadTo(7f, 18.2f, 2.8f, 12f); close()
                circle(12f, 12f, 2.5f)
            }
        }
    }

    val Hidden: ImageVector by lazy {
        build("Hidden") {
            stroke {
                moveTo(3.5f, 3.5f); lineTo(20.5f, 20.5f)
                moveTo(3.2f, 12f); quadTo(7f, 6.2f, 12f, 6.2f); quadTo(14.5f, 6.2f, 16.8f, 7.6f)
                moveTo(20.8f, 12f); quadTo(17f, 17.8f, 12f, 17.8f); quadTo(9.4f, 17.8f, 7f, 16.2f)
            }
        }
    }

    // Transform, Framing, Color, Effects, Text & Captions
    val Transform: ImageVector by lazy {
        build("Transform") {
            stroke {
                moveTo(12f, 4f); lineTo(12f, 20f)
                moveTo(4f, 12f); lineTo(20f, 12f)
                moveTo(9.5f, 6.5f); lineTo(12f, 4f); lineTo(14.5f, 6.5f)
                moveTo(9.5f, 17.5f); lineTo(12f, 20f); lineTo(14.5f, 17.5f)
                moveTo(6.5f, 9.5f); lineTo(4f, 12f); lineTo(6.5f, 14.5f)
                moveTo(17.5f, 9.5f); lineTo(20f, 12f); lineTo(17.5f, 14.5f)
            }
        }
    }

    val TransformBold: ImageVector by lazy {
        build("TransformBold") {
            stroke(STROKE_BOLD) {
                moveTo(12f, 4f); lineTo(12f, 20f)
                moveTo(4f, 12f); lineTo(20f, 12f)
                moveTo(9.5f, 6.5f); lineTo(12f, 4f); lineTo(14.5f, 6.5f)
                moveTo(9.5f, 17.5f); lineTo(12f, 20f); lineTo(14.5f, 17.5f)
                moveTo(6.5f, 9.5f); lineTo(4f, 12f); lineTo(6.5f, 14.5f)
                moveTo(17.5f, 9.5f); lineTo(20f, 12f); lineTo(17.5f, 14.5f)
            }
        }
    }

    val Crop: ImageVector by lazy {
        build("Crop") {
            stroke {
                moveTo(7f, 3.5f); lineTo(7f, 17f); lineTo(20.5f, 17f)
                moveTo(3.5f, 7f); lineTo(17f, 7f); lineTo(17f, 20.5f)
            }
        }
    }

    val AspectRatio: ImageVector by lazy {
        build("AspectRatio") {
            stroke {
                roundRect(3.5f, 5f, 20.5f, 19f, 2.2f)
                moveTo(7f, 10.5f); lineTo(7f, 8.2f); lineTo(9.5f, 8.2f)
                moveTo(17f, 13.5f); lineTo(17f, 15.8f); lineTo(14.5f, 15.8f)
            }
        }
    }

    val Flip: ImageVector by lazy {
        build("Flip") {
            stroke {
                moveTo(12f, 4f); lineTo(12f, 20f)
                moveTo(9f, 7f); lineTo(4.5f, 17f); lineTo(9f, 17f); close()
                moveTo(15f, 7f); lineTo(19.5f, 17f); lineTo(15f, 17f); close()
            }
        }
    }

    val Fullscreen: ImageVector by lazy {
        build("Fullscreen") {
            stroke {
                moveTo(4.5f, 8.5f); lineTo(4.5f, 4.5f); lineTo(8.5f, 4.5f)
                moveTo(15.5f, 4.5f); lineTo(19.5f, 4.5f); lineTo(19.5f, 8.5f)
                moveTo(19.5f, 15.5f); lineTo(19.5f, 19.5f); lineTo(15.5f, 19.5f)
                moveTo(8.5f, 19.5f); lineTo(4.5f, 19.5f); lineTo(4.5f, 15.5f)
            }
        }
    }

    val FullscreenExit: ImageVector by lazy {
        build("FullscreenExit") {
            stroke {
                moveTo(8.5f, 4.5f); lineTo(8.5f, 8.5f); lineTo(4.5f, 8.5f)
                moveTo(15.5f, 4.5f); lineTo(15.5f, 8.5f); lineTo(19.5f, 8.5f)
                moveTo(15.5f, 19.5f); lineTo(15.5f, 15.5f); lineTo(19.5f, 15.5f)
                moveTo(8.5f, 19.5f); lineTo(8.5f, 15.5f); lineTo(4.5f, 15.5f)
            }
        }
    }

    val FocusCenter: ImageVector by lazy { CameraIcons.GreenScreen }

    val Compare: ImageVector by lazy {
        build("Compare") {
            stroke {
                roundRect(4f, 4.5f, 20f, 19.5f, 2.2f)
                moveTo(12f, 4.5f); lineTo(12f, 19.5f)
                moveTo(7.5f, 9.5f); lineTo(9f, 9.5f)
                moveTo(7.5f, 14.5f); lineTo(9f, 14.5f)
            }
        }
    }

    val ColorPalette: ImageVector by lazy {
        build("ColorPalette") {
            stroke {
                moveTo(12f, 3.6f); arcTo(8.4f, 8.4f, 0f, true, false, 18.8f, 16.8f)
                quadTo(19.8f, 15.4f, 18.2f, 14.4f); lineTo(16f, 13.6f)
                quadTo(14.5f, 13f, 15.8f, 11.4f); arcTo(8.4f, 8.4f, 0f, false, false, 12f, 3.6f)
                circle(8f, 10.5f, 0.9f)
                circle(11.5f, 7.6f, 0.9f)
                circle(15.4f, 9.4f, 0.9f)
            }
        }
    }

    val Tune: ImageVector by lazy {
        build("Tune") {
            stroke {
                moveTo(4f, 8f); lineTo(20f, 8f)
                moveTo(4f, 16f); lineTo(20f, 16f)
                circle(9.5f, 8f, 2.1f)
                circle(14.5f, 16f, 2.1f)
            }
        }
    }

    val Effects: ImageVector by lazy {
        build("Effects") {
            stroke {
                moveTo(4.8f, 19.2f); lineTo(17.6f, 6.4f)
                moveTo(14.2f, 3.8f); lineTo(15f, 5.4f); lineTo(16.6f, 6.2f); lineTo(15f, 7f); lineTo(14.2f, 8.6f)
                lineTo(13.4f, 7f); lineTo(11.8f, 6.2f); lineTo(13.4f, 5.4f); close()
                moveTo(18.6f, 12f); lineTo(19.2f, 13.2f); lineTo(20.4f, 13.8f); lineTo(19.2f, 14.4f); lineTo(18.6f, 15.6f)
                lineTo(18f, 14.4f); lineTo(16.8f, 13.8f); lineTo(18f, 13.2f); close()
            }
        }
    }

    val EffectsOff: ImageVector by lazy {
        build("EffectsOff") {
            stroke {
                moveTo(14.2f, 4.4f); lineTo(19.6f, 9.8f); lineTo(10.6f, 18.8f); lineTo(5.6f, 18.8f)
                lineTo(4.2f, 17.4f); lineTo(4.2f, 14.4f); close()
                moveTo(10.6f, 18.8f); lineTo(20f, 18.8f)
            }
        }
    }

    val Motion: ImageVector by lazy { AppIcons.Sparkle }
    val Speed: ImageVector by lazy { CameraIcons.Speed }

    val Text: ImageVector by lazy {
        build("Text") {
            stroke {
                moveTo(5.5f, 6.5f); lineTo(5.5f, 5f); lineTo(18.5f, 5f); lineTo(18.5f, 6.5f)
                moveTo(12f, 5f); lineTo(12f, 19f)
                moveTo(9f, 19f); lineTo(15f, 19f)
            }
        }
    }

    val TextStyle: ImageVector by lazy {
        build("TextStyle") {
            stroke {
                moveTo(4f, 18f); lineTo(8.5f, 6.5f); lineTo(13f, 18f)
                moveTo(5.4f, 14.5f); lineTo(11.6f, 14.5f)
                circle(17.5f, 15.5f, 2.5f)
                moveTo(20f, 12.8f); lineTo(20f, 18f)
            }
        }
    }

    val Subtitles: ImageVector by lazy {
        build("Subtitles") {
            stroke {
                roundRect(3.2f, 5.2f, 20.8f, 18.8f, 2.4f)
                moveTo(10.5f, 10f); arcTo(2.4f, 2.4f, 0f, true, false, 10.5f, 14f)
                moveTo(16.8f, 10f); arcTo(2.4f, 2.4f, 0f, true, false, 16.8f, 14f)
            }
        }
    }

    val CaptionTrack: ImageVector by lazy {
        build("CaptionTrack") {
            stroke {
                roundRect(3.2f, 5.2f, 20.8f, 18.8f, 2.4f)
                moveTo(6.8f, 11.2f); lineTo(12.2f, 11.2f)
                moveTo(14.8f, 11.2f); lineTo(17.2f, 11.2f)
                moveTo(6.8f, 14.8f); lineTo(9.8f, 14.8f)
                moveTo(12.2f, 14.8f); lineTo(17.2f, 14.8f)
            }
        }
    }

    val Translate: ImageVector by lazy {
        build("Translate") {
            stroke {
                moveTo(4f, 7f); lineTo(13f, 7f)
                moveTo(8.5f, 4.5f); lineTo(8.5f, 7f)
                moveTo(11.2f, 7f); quadTo(10f, 12.8f, 5f, 15.2f)
                moveTo(6.2f, 10.2f); quadTo(8.2f, 13f, 11.8f, 15.2f)
                moveTo(13.2f, 19.5f); lineTo(16.6f, 10.5f); lineTo(20f, 19.5f)
                moveTo(14.4f, 16.8f); lineTo(18.8f, 16.8f)
            }
        }
    }

    val Doodle: ImageVector by lazy {
        build("Doodle") {
            stroke(STROKE_BOLD) {
                moveTo(3.6f, 15.6f)
                curveTo(5.2f, 8.2f, 8.4f, 6.2f, 9.8f, 12.2f)
                curveTo(11.1f, 17.8f, 13.8f, 17.6f, 15.2f, 11.4f)
                curveTo(16.4f, 6.4f, 19.2f, 8.4f, 20.4f, 14.8f)
            }
        }
    }

    val AdjustContrast: ImageVector by lazy {
        build("AdjustContrast") {
            stroke { circle(12f, 12f, 8.2f) }
            fill {
                moveTo(12f, 3.8f)
                arcTo(8.2f, 8.2f, 0f, false, true, 12f, 20.2f)
                close()
            }
        }
    }

    val AdjustExposure: ImageVector by lazy {
        build("AdjustExposure") {
            stroke {
                roundRect(4f, 4f, 20f, 20f, 3f)
                moveTo(5.5f, 18.5f); lineTo(18.5f, 5.5f)
                moveTo(7.2f, 9f); lineTo(10.8f, 9f)
                moveTo(9f, 7.2f); lineTo(9f, 10.8f)
                moveTo(13.4f, 15.5f); lineTo(17f, 15.5f)
            }
        }
    }

    val AdjustTemperature: ImageVector by lazy {
        build("AdjustTemperature") {
            stroke {
                moveTo(10f, 5.5f); lineTo(10f, 13.4f)
                moveTo(14f, 5.5f); lineTo(14f, 13.4f)
                arcTo(2f, 2f, 0f, false, false, 10f, 5.5f)
                circle(12f, 16.4f, 3.2f)
                moveTo(12f, 10f); lineTo(12f, 16.4f)
            }
        }
    }

    val AdjustSaturation: ImageVector by lazy {
        build("AdjustSaturation") {
            stroke {
                moveTo(12f, 4f)
                curveTo(16.5f, 9.5f, 18.5f, 13f, 18.5f, 15.5f)
                arcTo(6.5f, 6.5f, 0f, false, true, 5.5f, 15.5f)
                curveTo(5.5f, 13f, 7.5f, 9.5f, 12f, 4f)
                close()
            }
        }
    }

    val AdjustSharpen: ImageVector by lazy {
        build("AdjustSharpen") {
            fill {
                moveTo(12f, 4.5f)
                lineTo(19.5f, 18.5f)
                lineTo(4.5f, 18.5f)
                close()
            }
        }
    }

    val AdjustGrain: ImageVector by lazy {
        build("AdjustGrain") {
            stroke { circle(12f, 12f, 8.2f) }
            fill {
                circle(9.2f, 9.5f, 1.0f)
                circle(12.2f, 8.2f, 1.0f)
                circle(15.0f, 10.0f, 1.0f)
                circle(10.0f, 13.2f, 1.0f)
                circle(13.5f, 13.0f, 1.0f)
                circle(11.6f, 16.0f, 1.0f)
                circle(14.8f, 15.6f, 1.0f)
            }
        }
    }

    val AdjustVignette: ImageVector by lazy {
        build("AdjustVignette") {
            stroke {
                roundRect(4f, 4f, 20f, 20f, 3.5f)
                circle(12f, 12f, 5.2f)
            }
        }
    }

    val SafeZone: ImageVector by lazy {
        build("SafeZone") {
            stroke {
                roundRect(4f, 3f, 20f, 21f, 2.5f)
                moveTo(7.5f, 6.5f); lineTo(16.5f, 6.5f)
                moveTo(7.5f, 16.5f); lineTo(16.5f, 16.5f)
                moveTo(16.5f, 10f); lineTo(16.5f, 14f)
            }
        }
    }

    val Cutout: ImageVector by lazy {
        build("Cutout") {
            stroke {
                circle(12f, 8.2f, 3.2f)
                moveTo(6.2f, 19.6f)
                curveTo(6.6f, 15.6f, 9f, 13.8f, 12f, 13.8f)
                curveTo(15f, 13.8f, 17.4f, 15.6f, 17.8f, 19.6f)
                moveTo(4f, 6.5f); lineTo(4f, 4f); lineTo(6.5f, 4f)
                moveTo(17.5f, 4f); lineTo(20f, 4f); lineTo(20f, 6.5f)
                moveTo(20f, 17.5f); lineTo(20f, 20f); lineTo(17.5f, 20f)
                moveTo(6.5f, 20f); lineTo(4f, 20f); lineTo(4f, 17.5f)
            }
        }
    }
}


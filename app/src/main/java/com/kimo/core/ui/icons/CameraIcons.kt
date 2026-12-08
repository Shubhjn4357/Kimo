package com.kimo.core.ui.icons

import androidx.compose.ui.graphics.vector.ImageVector
import com.kimo.core.ui.icons.KimoIconGeometry.STROKE_BOLD
import com.kimo.core.ui.icons.KimoIconGeometry.build
import com.kimo.core.ui.icons.KimoIconGeometry.circle
import com.kimo.core.ui.icons.KimoIconGeometry.fill
import com.kimo.core.ui.icons.KimoIconGeometry.roundRect
import com.kimo.core.ui.icons.KimoIconGeometry.stroke

/**
 * Internally authored custom SVG icons for the Native Camera & Capture Studio.
 */
object CameraIcons {
    val Camera: ImageVector by lazy {
        build("Camera") {
            stroke {
                moveTo(4f, 7.5f); lineTo(7.5f, 7.5f); lineTo(9.2f, 5f); lineTo(14.8f, 5f)
                lineTo(16.5f, 7.5f); lineTo(20f, 7.5f); quadTo(21f, 7.5f, 21f, 8.8f)
                lineTo(21f, 17.8f); quadTo(21f, 19f, 20f, 19f); lineTo(4f, 19f)
                quadTo(3f, 19f, 3f, 17.8f); lineTo(3f, 8.8f); quadTo(3f, 7.5f, 4f, 7.5f); close()
                circle(12f, 13f, 3.4f)
            }
        }
    }

    val CameraSlash: ImageVector by lazy {
        build("CameraSlash") {
            stroke {
                moveTo(3.5f, 3.5f); lineTo(20.5f, 20.5f)
                moveTo(6.8f, 7.5f); lineTo(4f, 7.5f); quadTo(3f, 7.5f, 3f, 8.8f)
                lineTo(3f, 17.8f); quadTo(3f, 19f, 4f, 19f); lineTo(17.5f, 19f)
                moveTo(11f, 5f); lineTo(14.8f, 5f); lineTo(16.5f, 7.5f); lineTo(20f, 7.5f)
                quadTo(21f, 7.5f, 21f, 8.8f); lineTo(21f, 16.5f)
            }
        }
    }

    val VideoCamera: ImageVector by lazy { MediaIcons.VideoCamera }

    /**
     * Clean directional camera-switch icon (silhouette + bidirectional swap arrows)
     * that communicates front/back switching clearly without awkward whole-icon inversion.
     */
    val FlipCamera: ImageVector by lazy {
        build("FlipCamera") {
            stroke {
                moveTo(19f, 10.2f); arcTo(7.3f, 7.3f, 0f, false, false, 6f, 7.6f)
                moveTo(19.4f, 5.8f); lineTo(19.2f, 10.4f); lineTo(14.8f, 10.2f)
                moveTo(5f, 13.8f); arcTo(7.3f, 7.3f, 0f, false, false, 18f, 16.4f)
                moveTo(4.6f, 18.2f); lineTo(4.8f, 13.6f); lineTo(9.2f, 13.8f)
                circle(12f, 12f, 2f)
            }
        }
    }

    val FlipCameraBold: ImageVector by lazy {
        build("FlipCameraBold") {
            stroke(STROKE_BOLD) {
                moveTo(19f, 10.2f); arcTo(7.3f, 7.3f, 0f, false, false, 6f, 7.6f)
                moveTo(19.4f, 5.8f); lineTo(19.2f, 10.4f); lineTo(14.8f, 10.2f)
                moveTo(5f, 13.8f); arcTo(7.3f, 7.3f, 0f, false, false, 18f, 16.4f)
                moveTo(4.6f, 18.2f); lineTo(4.8f, 13.6f); lineTo(9.2f, 13.8f)
                circle(12f, 12f, 2.2f)
            }
        }
    }

    val HorizonLock: ImageVector by lazy {
        build("HorizonLock") {
            stroke {
                circle(12f, 12f, 8.8f)
                moveTo(4.2f, 12f); lineTo(8.5f, 12f)
                moveTo(15.5f, 12f); lineTo(19.8f, 12f)
                moveTo(9.8f, 9.8f); lineTo(14.2f, 9.8f); lineTo(14.2f, 14.2f); lineTo(9.8f, 14.2f); close()
            }
        }
    }

    val Music: ImageVector by lazy { AudioIcons.MusicNotes }

    val GreenScreen: ImageVector by lazy {
        build("GreenScreen") {
            stroke {
                moveTo(4f, 7.5f); lineTo(4f, 5f); quadTo(4f, 4f, 5f, 4f); lineTo(7.5f, 4f)
                moveTo(16.5f, 4f); lineTo(19f, 4f); quadTo(20f, 4f, 20f, 5f); lineTo(20f, 7.5f)
                moveTo(20f, 16.5f); lineTo(20f, 19f); quadTo(20f, 20f, 19f, 20f); lineTo(16.5f, 20f)
                moveTo(7.5f, 20f); lineTo(5f, 20f); quadTo(4f, 20f, 4f, 19f); lineTo(4f, 16.5f)
                circle(12f, 9.6f, 2.5f)
                moveTo(7.8f, 17.5f); arcTo(4.2f, 3.6f, 0f, false, true, 16.2f, 17.5f)
            }
        }
    }

    val Timer: ImageVector by lazy {
        build("Timer") {
            stroke {
                circle(12f, 13.2f, 7.6f)
                moveTo(9.5f, 3.2f); lineTo(14.5f, 3.2f)
                moveTo(12f, 3.2f); lineTo(12f, 5.6f)
                moveTo(12f, 13.2f); lineTo(15.2f, 10f)
            }
        }
    }

    val TimerActive: ImageVector by lazy {
        build("TimerActive") {
            fill {
                circle(12f, 13.2f, 7.8f)
            }
            stroke(STROKE_BOLD) {
                moveTo(9.5f, 3.2f); lineTo(14.5f, 3.2f)
                moveTo(12f, 3.2f); lineTo(12f, 5.6f)
            }
        }
    }

    val Speed: ImageVector by lazy {
        build("Speed") {
            stroke {
                moveTo(4.8f, 16.8f); arcTo(8.4f, 8.4f, 0f, true, true, 19.2f, 16.8f)
                moveTo(12f, 14.2f); lineTo(16.4f, 9.4f)
                circle(12f, 14.2f, 1.4f)
            }
        }
    }

    val Teleprompter: ImageVector by lazy {
        build("Teleprompter") {
            stroke {
                roundRect(4.5f, 4f, 19.5f, 20f, 2.2f)
                moveTo(8f, 8.5f); lineTo(16f, 8.5f)
                moveTo(8f, 12f); lineTo(16f, 12f)
                moveTo(8f, 15.5f); lineTo(13.2f, 15.5f)
            }
        }
    }

    val Filters: ImageVector by lazy {
        build("Filters") {
            stroke {
                circle(12f, 12f, 8.6f)
                circle(12f, 12f, 3.2f)
                moveTo(12f, 3.4f); lineTo(14.8f, 10.6f)
                moveTo(20.6f, 12f); lineTo(13.4f, 14.8f)
                moveTo(12f, 20.6f); lineTo(9.2f, 13.4f)
                moveTo(3.4f, 12f); lineTo(10.6f, 9.2f)
            }
        }
    }

    val Retouch: ImageVector by lazy { EditorIcons.Effects }
    val Effects: ImageVector by lazy { AppIcons.Sparkle }
    val EffectsActive: ImageVector by lazy { AppIcons.SparkleFilled }

    val FlashOff: ImageVector by lazy {
        build("FlashOff") {
            stroke {
                moveTo(3.5f, 3.5f); lineTo(20.5f, 20.5f)
                moveTo(13.4f, 3.4f); lineTo(11f, 8.2f)
                moveTo(13f, 10.2f); lineTo(17.8f, 10.2f); lineTo(15.6f, 13.6f)
                moveTo(12.2f, 17.8f); lineTo(10.6f, 20.6f); lineTo(11.4f, 13.6f); lineTo(6.6f, 13.6f); lineTo(9.4f, 8.8f)
            }
        }
    }

    val FlashOn: ImageVector by lazy {
        build("FlashOn") {
            fill {
                moveTo(13.4f, 2.8f); lineTo(5.8f, 13.4f); lineTo(11.4f, 13.4f)
                lineTo(10.4f, 21.2f); lineTo(18.2f, 10.4f); lineTo(12.6f, 10.4f); close()
            }
        }
    }

    val FlashAuto: ImageVector by lazy {
        build("FlashAuto") {
            stroke {
                moveTo(13.2f, 3.2f); lineTo(6.4f, 13f); lineTo(11.6f, 13f)
                lineTo(10.6f, 20.8f); lineTo(17.6f, 10.8f); lineTo(12.4f, 10.8f); close()
            }
        }
    }

    val RecordActive: ImageVector by lazy {
        build("RecordActive") {
            fill { circle(12f, 12f, 8f) }
        }
    }

    val StopRecording: ImageVector by lazy {
        build("StopRecording") {
            fill { roundRect(6f, 6f, 18f, 18f, 2.2f) }
        }
    }

    val PauseRecording: ImageVector by lazy { EditorIcons.PauseOutline }
    val ResumeRecording: ImageVector by lazy { EditorIcons.PlayOutline }

    val QualitySettings: ImageVector by lazy { EditorIcons.Tune }

    val QualitySettingsBold: ImageVector by lazy {
        build("QualitySettingsBold") {
            stroke(STROKE_BOLD) {
                moveTo(4f, 8f); lineTo(20f, 8f)
                moveTo(4f, 16f); lineTo(20f, 16f)
                circle(9.5f, 8f, 2.2f)
                circle(14.5f, 16f, 2.2f)
            }
        }
    }

    val Sliders: ImageVector by lazy {
        build("Sliders") {
            stroke {
                moveTo(6.5f, 4f); lineTo(6.5f, 20f)
                moveTo(12f, 4f); lineTo(12f, 20f)
                moveTo(17.5f, 4f); lineTo(17.5f, 20f)
                circle(6.5f, 9.5f, 1.8f)
                circle(12f, 14.5f, 1.8f)
                circle(17.5f, 8.5f, 1.8f)
            }
        }
    }

    val Grid: ImageVector by lazy { AppIcons.Grid }

    val Level: ImageVector by lazy {
        build("Level") {
            stroke {
                moveTo(3.5f, 12f); lineTo(8.5f, 12f)
                moveTo(15.5f, 12f); lineTo(20.5f, 12f)
                circle(12f, 12f, 3.2f)
            }
        }
    }

    val Mirror: ImageVector by lazy { EditorIcons.Flip }
    val Storyboard: ImageVector by lazy { MediaIcons.FilmSlate }
    val IdeaNote: ImageVector by lazy { MediaIcons.Document }
    val FaceRetouch: ImageVector by lazy { MediaIcons.Sticker }

    val AlignLeft: ImageVector by lazy {
        build("AlignLeft") {
            stroke {
                moveTo(4f, 6.5f); lineTo(20f, 6.5f)
                moveTo(4f, 10.5f); lineTo(14.5f, 10.5f)
                moveTo(4f, 14.5f); lineTo(18.5f, 14.5f)
                moveTo(4f, 18.5f); lineTo(13f, 18.5f)
            }
        }
    }

    val AlignCenter: ImageVector by lazy {
        build("AlignCenter") {
            stroke {
                moveTo(4f, 6.5f); lineTo(20f, 6.5f)
                moveTo(7f, 10.5f); lineTo(17f, 10.5f)
                moveTo(5f, 14.5f); lineTo(19f, 14.5f)
                moveTo(7.5f, 18.5f); lineTo(16.5f, 18.5f)
            }
        }
    }

    val AlignRight: ImageVector by lazy {
        build("AlignRight") {
            stroke {
                moveTo(4f, 6.5f); lineTo(20f, 6.5f)
                moveTo(9.5f, 10.5f); lineTo(20f, 10.5f)
                moveTo(5.5f, 14.5f); lineTo(20f, 14.5f)
                moveTo(11f, 18.5f); lineTo(20f, 18.5f)
            }
        }
    }

    val Frames: ImageVector by lazy {
        build("Frames") {
            stroke {
                roundRect(3.5f, 4f, 20.5f, 20f, 2.2f)
                roundRect(6.5f, 7f, 17.5f, 15.5f, 1.2f)
                moveTo(8.5f, 18f); lineTo(15.5f, 18f)
            }
        }
    }

    val MultiPanel: ImageVector by lazy {
        build("MultiPanel") {
            stroke {
                roundRect(3.5f, 4f, 20.5f, 20f, 2.4f)
                moveTo(12f, 4f); lineTo(12f, 20f)
                moveTo(12f, 12f); lineTo(20.5f, 12f)
            }
        }
    }

    val LocationPin: ImageVector by lazy {
        build("LocationPin") {
            stroke {
                moveTo(12f, 20.5f)
                curveTo(12f, 20.5f, 18f, 14.8f, 18f, 10f)
                arcTo(6f, 6f, 0f, false, false, 6f, 10f)
                curveTo(6f, 14.8f, 12f, 20.5f, 12f, 20.5f)
                close()
                circle(12f, 10f, 2.1f)
            }
        }
    }

    val ClockStamp: ImageVector by lazy {
        build("ClockStamp") {
            stroke {
                circle(12f, 12f, 8.6f)
                moveTo(12f, 7.2f); lineTo(12f, 12f); lineTo(15.6f, 14.2f)
            }
        }
    }

    val FreezeSlot: ImageVector by lazy {
        build("FreezeSlot") {
            stroke {
                moveTo(12f, 3.5f); lineTo(12f, 20.5f)
                moveTo(4.6f, 7.8f); lineTo(19.4f, 16.2f)
                moveTo(19.4f, 7.8f); lineTo(4.6f, 16.2f)
            }
        }
    }
}

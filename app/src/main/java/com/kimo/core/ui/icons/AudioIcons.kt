package com.kimo.core.ui.icons

import androidx.compose.ui.graphics.vector.ImageVector
import com.kimo.core.ui.icons.KimoIconGeometry.STROKE_BOLD
import com.kimo.core.ui.icons.KimoIconGeometry.build
import com.kimo.core.ui.icons.KimoIconGeometry.circle
import com.kimo.core.ui.icons.KimoIconGeometry.fill
import com.kimo.core.ui.icons.KimoIconGeometry.roundRect
import com.kimo.core.ui.icons.KimoIconGeometry.stroke

/**
 * Internally authored custom SVG icons for Audio, Music, Voiceover & Denoising.
 */
object AudioIcons {
    val Waveform: ImageVector by lazy {
        build("Waveform") {
            stroke {
                moveTo(4f, 10f); lineTo(4f, 14f)
                moveTo(8f, 6.5f); lineTo(8f, 17.5f)
                moveTo(12f, 4f); lineTo(12f, 20f)
                moveTo(16f, 7.5f); lineTo(16f, 16.5f)
                moveTo(20f, 10f); lineTo(20f, 14f)
            }
        }
    }

    val MusicNote: ImageVector by lazy {
        build("MusicNote") {
            stroke {
                circle(8.2f, 16.8f, 2.8f)
                moveTo(11f, 16.8f); lineTo(11f, 5.2f); lineTo(18f, 6.8f); lineTo(18f, 10f); lineTo(11f, 8.4f)
            }
        }
    }

    val MusicNotes: ImageVector by lazy {
        build("MusicNotes") {
            stroke {
                circle(6.8f, 17f, 2.4f)
                circle(16.6f, 15.6f, 2.4f)
                moveTo(9.2f, 17f); lineTo(9.2f, 6.2f); lineTo(19f, 4.6f); lineTo(19f, 15.6f)
                moveTo(9.2f, 9.6f); lineTo(19f, 8f)
            }
        }
    }

    val AudioFile: ImageVector by lazy {
        build("AudioFile") {
            stroke {
                moveTo(6f, 3.6f); lineTo(14.4f, 3.6f); lineTo(18.6f, 7.8f); lineTo(18.6f, 19.6f)
                quadTo(18.6f, 20.6f, 17.6f, 20.6f); lineTo(6f, 20.6f)
                quadTo(5f, 20.6f, 5f, 19.6f); lineTo(5f, 4.6f); quadTo(5f, 3.6f, 6f, 3.6f); close()
                moveTo(14.4f, 3.6f); lineTo(14.4f, 7.8f); lineTo(18.6f, 7.8f)
                circle(10.2f, 16f, 1.8f)
                moveTo(12f, 16f); lineTo(12f, 10.6f); lineTo(15f, 11.4f)
            }
        }
    }

    val Microphone: ImageVector by lazy {
        build("Microphone") {
            stroke {
                roundRect(9.2f, 3.6f, 14.8f, 13.4f, 2.8f)
                moveTo(6.2f, 11.4f); arcTo(5.8f, 5.8f, 0f, false, false, 17.8f, 11.4f)
                moveTo(12f, 17.2f); lineTo(12f, 20.6f)
                moveTo(8.8f, 20.6f); lineTo(15.2f, 20.6f)
            }
        }
    }

    val MicrophoneActive: ImageVector by lazy {
        build("MicrophoneActive") {
            fill {
                roundRect(9.2f, 3.4f, 14.8f, 13.4f, 2.8f)
            }
            stroke(STROKE_BOLD) {
                moveTo(6.2f, 11.4f); arcTo(5.8f, 5.8f, 0f, false, false, 17.8f, 11.4f)
                moveTo(12f, 17.2f); lineTo(12f, 20.6f)
                moveTo(8.8f, 20.6f); lineTo(15.2f, 20.6f)
            }
        }
    }

    val Voiceover: ImageVector by lazy {
        build("Voiceover") {
            stroke {
                circle(12f, 12f, 2.1f)
                moveTo(8.2f, 8.2f); arcTo(5.4f, 5.4f, 0f, false, false, 8.2f, 15.8f)
                moveTo(15.8f, 8.2f); arcTo(5.4f, 5.4f, 0f, false, true, 15.8f, 15.8f)
                moveTo(5.4f, 5.4f); arcTo(9.4f, 9.4f, 0f, false, false, 5.4f, 18.6f)
                moveTo(18.6f, 5.4f); arcTo(9.4f, 9.4f, 0f, false, true, 18.6f, 18.6f)
            }
        }
    }

    val VolumeOn: ImageVector by lazy {
        build("VolumeOn") {
            stroke {
                moveTo(4.2f, 9.5f); lineTo(8.2f, 9.5f); lineTo(13f, 5.2f); lineTo(13f, 18.8f)
                lineTo(8.2f, 14.5f); lineTo(4.2f, 14.5f); close()
                moveTo(16.2f, 9.2f); arcTo(4.2f, 4.2f, 0f, false, true, 16.2f, 14.8f)
                moveTo(18.8f, 6.8f); arcTo(7.4f, 7.4f, 0f, false, true, 18.8f, 17.2f)
            }
        }
    }

    val VolumeOnActive: ImageVector by lazy {
        build("VolumeOnActive") {
            fill {
                moveTo(4f, 9.2f); lineTo(8.2f, 9.2f); lineTo(13.4f, 4.8f); lineTo(13.4f, 19.2f)
                lineTo(8.2f, 14.8f); lineTo(4f, 14.8f); close()
            }
            stroke(STROKE_BOLD) {
                moveTo(16.2f, 9.2f); arcTo(4.2f, 4.2f, 0f, false, true, 16.2f, 14.8f)
                moveTo(18.8f, 6.8f); arcTo(7.4f, 7.4f, 0f, false, true, 18.8f, 17.2f)
            }
        }
    }

    val VolumeMute: ImageVector by lazy {
        build("VolumeMute") {
            stroke {
                moveTo(4.2f, 9.5f); lineTo(8.2f, 9.5f); lineTo(13f, 5.2f); lineTo(13f, 18.8f)
                lineTo(8.2f, 14.5f); lineTo(4.2f, 14.5f); close()
                moveTo(16f, 9.5f); lineTo(20.2f, 14.5f)
                moveTo(20.2f, 9.5f); lineTo(16f, 14.5f)
            }
        }
    }

    val VolumeMuteActive: ImageVector by lazy {
        build("VolumeMuteActive") {
            fill {
                moveTo(4f, 9.2f); lineTo(8.2f, 9.2f); lineTo(13.4f, 4.8f); lineTo(13.4f, 19.2f)
                lineTo(8.2f, 14.8f); lineTo(4f, 14.8f); close()
            }
            stroke(STROKE_BOLD) {
                moveTo(16f, 9.5f); lineTo(20.2f, 14.5f)
                moveTo(20.2f, 9.5f); lineTo(16f, 14.5f)
            }
        }
    }
}

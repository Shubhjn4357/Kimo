package com.kimo.core.ui.icons

import androidx.compose.ui.graphics.vector.ImageVector
import com.kimo.core.ui.icons.KimoIconGeometry.build
import com.kimo.core.ui.icons.KimoIconGeometry.circle
import com.kimo.core.ui.icons.KimoIconGeometry.fill
import com.kimo.core.ui.icons.KimoIconGeometry.roundRect
import com.kimo.core.ui.icons.KimoIconGeometry.stroke

/**
 * Internally authored custom SVG icons for Media Assets, Import/Export & Storage.
 */
object MediaIcons {
    val Video: ImageVector by lazy {
        build("MediaVideo") {
            stroke {
                roundRect(3.6f, 5.5f, 20.4f, 18.5f, 2.4f)
                moveTo(10.2f, 9.4f); lineTo(15.6f, 12f); lineTo(10.2f, 14.6f); close()
            }
        }
    }

    val VideoCamera: ImageVector by lazy {
        build("MediaVideoCamera") {
            stroke {
                roundRect(3.2f, 6.2f, 15.8f, 17.8f, 2.4f)
                moveTo(15.8f, 10.2f); lineTo(20.8f, 7.4f); lineTo(20.8f, 16.6f); lineTo(15.8f, 13.8f); close()
            }
        }
    }

    val VideoFile: ImageVector by lazy {
        build("VideoFile") {
            stroke {
                moveTo(6f, 3.6f); lineTo(14.4f, 3.6f); lineTo(18.6f, 7.8f); lineTo(18.6f, 19.6f)
                quadTo(18.6f, 20.6f, 17.6f, 20.6f); lineTo(6f, 20.6f)
                quadTo(5f, 20.6f, 5f, 19.6f); lineTo(5f, 4.6f); quadTo(5f, 3.6f, 6f, 3.6f); close()
                moveTo(14.4f, 3.6f); lineTo(14.4f, 7.8f); lineTo(18.6f, 7.8f)
                moveTo(10f, 11.4f); lineTo(15f, 14.2f); lineTo(10f, 17f); close()
            }
        }
    }

    val FilmStrip: ImageVector by lazy {
        build("FilmStrip") {
            stroke {
                roundRect(3.5f, 4.5f, 20.5f, 19.5f, 2f)
                moveTo(7.5f, 4.5f); lineTo(7.5f, 19.5f)
                moveTo(16.5f, 4.5f); lineTo(16.5f, 19.5f)
                moveTo(3.5f, 9.5f); lineTo(7.5f, 9.5f)
                moveTo(3.5f, 14.5f); lineTo(7.5f, 14.5f)
                moveTo(16.5f, 9.5f); lineTo(20.5f, 9.5f)
                moveTo(16.5f, 14.5f); lineTo(20.5f, 14.5f)
                moveTo(7.5f, 12f); lineTo(16.5f, 12f)
            }
        }
    }

    val FilmSlate: ImageVector by lazy {
        build("FilmSlate") {
            stroke {
                roundRect(4f, 8.8f, 20f, 19.5f, 2f)
                moveTo(4f, 8.8f); lineTo(18.5f, 4.4f); lineTo(19.6f, 7.8f); lineTo(4f, 12.2f)
                moveTo(8.5f, 7.5f); lineTo(10.5f, 10.4f)
                moveTo(13.5f, 6f); lineTo(15.5f, 8.9f)
            }
        }
    }

    val Image: ImageVector by lazy {
        build("Image") {
            stroke {
                roundRect(3.8f, 4.5f, 20.2f, 19.5f, 2.2f)
                circle(8.6f, 9.2f, 1.6f)
                moveTo(4.2f, 17.6f); lineTo(9.8f, 12.6f); lineTo(13.5f, 15.8f)
                lineTo(16.4f, 13.2f); lineTo(19.8f, 17.6f)
            }
        }
    }

    val Gallery: ImageVector by lazy {
        build("Gallery") {
            stroke {
                roundRect(6.2f, 3.8f, 20.4f, 17.2f, 2f)
                circle(10.4f, 8f, 1.4f)
                moveTo(6.6f, 15.2f); lineTo(11.4f, 11.2f); lineTo(14.5f, 13.8f)
                lineTo(17f, 11.8f); lineTo(20f, 15.2f)
                moveTo(3.6f, 7.8f); lineTo(3.6f, 18.6f); quadTo(3.6f, 20f, 5f, 20f); lineTo(17.4f, 20f)
            }
        }
    }

    val Sticker: ImageVector by lazy {
        build("Sticker") {
            stroke {
                circle(12f, 12f, 8.8f)
                circle(9.2f, 10f, 0.9f)
                circle(14.8f, 10f, 0.9f)
                moveTo(8.5f, 14f); quadTo(12f, 17.2f, 15.5f, 14f)
            }
        }
    }

    val Folder: ImageVector by lazy {
        build("Folder") {
            stroke {
                moveTo(3.6f, 6.2f); quadTo(3.6f, 4.8f, 5f, 4.8f); lineTo(9.4f, 4.8f)
                lineTo(11.6f, 7.4f); lineTo(19f, 7.4f); quadTo(20.4f, 7.4f, 20.4f, 8.8f)
                lineTo(20.4f, 18f); quadTo(20.4f, 19.4f, 19f, 19.4f); lineTo(5f, 19.4f)
                quadTo(3.6f, 19.4f, 3.6f, 18f); close()
            }
        }
    }

    val FolderOpen: ImageVector by lazy {
        build("FolderOpen") {
            stroke {
                moveTo(3.6f, 18f); lineTo(3.6f, 6.2f); quadTo(3.6f, 4.8f, 5f, 4.8f)
                lineTo(9.4f, 4.8f); lineTo(11.4f, 7.2f); lineTo(18.6f, 7.2f)
                quadTo(19.8f, 7.2f, 19.8f, 8.4f); lineTo(19.8f, 10.4f)
                moveTo(3.6f, 18f); lineTo(5.8f, 10.6f); lineTo(21f, 10.6f); lineTo(18.8f, 18.6f); close()
            }
        }
    }

    val Document: ImageVector by lazy {
        build("Document") {
            stroke {
                moveTo(6f, 3.6f); lineTo(14.4f, 3.6f); lineTo(18.6f, 7.8f); lineTo(18.6f, 19.6f)
                quadTo(18.6f, 20.6f, 17.6f, 20.6f); lineTo(6f, 20.6f)
                quadTo(5f, 20.6f, 5f, 19.6f); lineTo(5f, 4.6f); quadTo(5f, 3.6f, 6f, 3.6f); close()
                moveTo(14.4f, 3.6f); lineTo(14.4f, 7.8f); lineTo(18.6f, 7.8f)
                moveTo(8.5f, 12f); lineTo(15.5f, 12f)
                moveTo(8.5f, 15.8f); lineTo(14f, 15.8f)
            }
        }
    }

    val Monitor: ImageVector by lazy {
        build("Monitor") {
            stroke {
                roundRect(3.2f, 4.5f, 20.8f, 16.5f, 2f)
                moveTo(8.5f, 19.8f); lineTo(15.5f, 19.8f)
                moveTo(12f, 16.5f); lineTo(12f, 19.8f)
            }
        }
    }

    val Download: ImageVector by lazy {
        build("Download") {
            stroke {
                moveTo(12f, 4.2f); lineTo(12f, 15f)
                moveTo(7.8f, 11.2f); lineTo(12f, 15.4f); lineTo(16.2f, 11.2f)
                moveTo(4.5f, 16.2f); lineTo(4.5f, 18.8f); quadTo(4.5f, 19.8f, 5.5f, 19.8f)
                lineTo(18.5f, 19.8f); quadTo(19.5f, 19.8f, 19.5f, 18.8f); lineTo(19.5f, 16.2f)
            }
        }
    }

    val Upload: ImageVector by lazy {
        build("Upload") {
            stroke {
                moveTo(12f, 15.4f); lineTo(12f, 4.6f)
                moveTo(7.8f, 8.8f); lineTo(12f, 4.6f); lineTo(16.2f, 8.8f)
                moveTo(4.5f, 16.2f); lineTo(4.5f, 18.8f); quadTo(4.5f, 19.8f, 5.5f, 19.8f)
                lineTo(18.5f, 19.8f); quadTo(19.5f, 19.8f, 19.5f, 18.8f); lineTo(19.5f, 16.2f)
            }
        }
    }

    val Share: ImageVector by lazy {
        build("Share") {
            stroke {
                circle(6f, 12f, 2.4f)
                circle(17.6f, 6.4f, 2.4f)
                circle(17.6f, 17.6f, 2.4f)
                moveTo(8.2f, 11f); lineTo(15.4f, 7.4f)
                moveTo(8.2f, 13f); lineTo(15.4f, 16.6f)
            }
        }
    }

    val CloudUpload: ImageVector by lazy {
        build("CloudUpload") {
            stroke {
                moveTo(7.4f, 18.4f); lineTo(16.8f, 18.4f)
                arcTo(3.8f, 3.8f, 0f, false, false, 18.2f, 11.1f)
                arcTo(5.6f, 5.6f, 0f, false, false, 7.6f, 9.8f)
                arcTo(4.2f, 4.2f, 0f, false, false, 7.4f, 18.4f)
                moveTo(12f, 16f); lineTo(12f, 10.2f)
                moveTo(9.4f, 12.6f); lineTo(12f, 10f); lineTo(14.6f, 12.6f)
            }
        }
    }

    val CloudDone: ImageVector by lazy {
        build("CloudDone") {
            stroke {
                moveTo(7.4f, 18.4f); lineTo(16.8f, 18.4f)
                arcTo(3.8f, 3.8f, 0f, false, false, 18.2f, 11.1f)
                arcTo(5.6f, 5.6f, 0f, false, false, 7.6f, 9.8f)
                arcTo(4.2f, 4.2f, 0f, false, false, 7.4f, 18.4f)
                moveTo(9.2f, 13.6f); lineTo(11.2f, 15.6f); lineTo(15.2f, 11.4f)
            }
        }
    }

    val Offline: ImageVector by lazy {
        build("Offline") {
            stroke {
                moveTo(3.8f, 3.8f); lineTo(20.2f, 20.2f)
                moveTo(6.8f, 10f); arcTo(4.2f, 4.2f, 0f, false, false, 7.4f, 18.4f); lineTo(15.8f, 18.4f)
                moveTo(18.6f, 17.6f); arcTo(3.8f, 3.8f, 0f, false, false, 18.2f, 11.1f)
                arcTo(5.6f, 5.6f, 0f, false, false, 9.2f, 8.2f)
            }
        }
    }

    val OfflineBolt: ImageVector by lazy {
        build("OfflineBolt") {
            fill {
                moveTo(13.6f, 2.8f); lineTo(5.4f, 13.4f); lineTo(11.6f, 13.4f)
                lineTo(10.2f, 21.2f); lineTo(18.6f, 10.6f); lineTo(12.4f, 10.6f); close()
            }
        }
    }
}

package com.kimo.core.ui.icons

import androidx.compose.ui.graphics.vector.ImageVector
import com.kimo.core.ui.icons.KimoIconGeometry.STROKE_BOLD
import com.kimo.core.ui.icons.KimoIconGeometry.build
import com.kimo.core.ui.icons.KimoIconGeometry.circle
import com.kimo.core.ui.icons.KimoIconGeometry.fill
import com.kimo.core.ui.icons.KimoIconGeometry.roundRect
import com.kimo.core.ui.icons.KimoIconGeometry.stroke

/**
 * Internally authored custom SVG icons for Bottom Navigation Dock & Rail.
 * Unselected = stroke geometry, Selected = filled silhouette geometry.
 */
object NavigationIcons {
    val Create: ImageVector by lazy {
        build("NavCreate") {
            stroke {
                roundRect(3.2f, 6.2f, 15.8f, 17.8f, 2.4f)
                moveTo(15.8f, 10.2f); lineTo(20.8f, 7.4f); lineTo(20.8f, 16.6f); lineTo(15.8f, 13.8f); close()
            }
        }
    }

    val CreateSelected: ImageVector by lazy {
        build("NavCreateSelected") {
            fill {
                roundRect(3.2f, 6.2f, 15.8f, 17.8f, 2.4f)
                moveTo(15.8f, 10.2f); lineTo(20.8f, 7.4f); lineTo(20.8f, 16.6f); lineTo(15.8f, 13.8f); close()
            }
        }
    }

    val Saved: ImageVector by lazy {
        build("NavSaved") {
            stroke {
                moveTo(6.2f, 4.2f); lineTo(17.8f, 4.2f); lineTo(17.8f, 20f)
                lineTo(12f, 15.8f); lineTo(6.2f, 20f); close()
            }
        }
    }

    val SavedSelected: ImageVector by lazy {
        build("NavSavedSelected") {
            fill {
                moveTo(6.2f, 4f); lineTo(17.8f, 4f); lineTo(17.8f, 20.2f)
                lineTo(12f, 15.8f); lineTo(6.2f, 20.2f); close()
            }
        }
    }

    val Templates: ImageVector by lazy {
        build("NavTemplates") {
            stroke {
                roundRect(4f, 8.8f, 20f, 19.5f, 2f)
                moveTo(4f, 8.8f); lineTo(18.5f, 4.4f); lineTo(19.6f, 7.8f); lineTo(4f, 12.2f)
                moveTo(8.5f, 7.5f); lineTo(10.5f, 10.4f)
                moveTo(13.5f, 6f); lineTo(15.5f, 8.9f)
            }
        }
    }

    val TemplatesSelected: ImageVector by lazy {
        build("NavTemplatesSelected") {
            fill {
                roundRect(4f, 9.6f, 20f, 19.6f, 2f)
                moveTo(4f, 8.4f); lineTo(18.6f, 4f); lineTo(19.6f, 7.2f); lineTo(5f, 11.6f); close()
            }
        }
    }

    val Insights: ImageVector by lazy {
        build("NavInsights") {
            stroke {
                moveTo(4f, 19.2f); lineTo(20f, 19.2f)
                roundRect(5.6f, 12.4f, 8.4f, 19.2f, 0.9f)
                roundRect(10.6f, 6.2f, 13.4f, 19.2f, 0.9f)
                roundRect(15.6f, 9.4f, 18.4f, 19.2f, 0.9f)
            }
        }
    }

    val InsightsSelected: ImageVector by lazy {
        build("NavInsightsSelected") {
            fill {
                roundRect(5.2f, 12f, 8.6f, 19.5f, 1.2f)
                roundRect(10.3f, 5.5f, 13.7f, 19.5f, 1.2f)
                roundRect(15.4f, 9f, 18.8f, 19.5f, 1.2f)
            }
            stroke(STROKE_BOLD) { moveTo(3.8f, 19.5f); lineTo(20.2f, 19.5f) }
        }
    }

    val NewProject: ImageVector by lazy { AppIcons.AddCircle }
    val NewProjectSelected: ImageVector by lazy {
        build("NavNewProjectSelected") {
            fill {
                circle(12f, 12f, 9f)
            }
            stroke(STROKE_BOLD) {
                moveTo(12f, 8.4f); lineTo(12f, 15.6f)
                moveTo(8.4f, 12f); lineTo(15.6f, 12f)
            }
        }
    }

    val Projects: ImageVector by lazy { MediaIcons.Folder }
    val ProjectsSelected: ImageVector by lazy {
        build("NavProjectsSelected") {
            fill {
                moveTo(3.6f, 6.2f); quadTo(3.6f, 4.8f, 5f, 4.8f); lineTo(9.4f, 4.8f)
                lineTo(11.6f, 7.4f); lineTo(19f, 7.4f); quadTo(20.4f, 7.4f, 20.4f, 8.8f)
                lineTo(20.4f, 18f); quadTo(20.4f, 19.4f, 19f, 19.4f); lineTo(5f, 19.4f)
                quadTo(3.6f, 19.4f, 3.6f, 18f); close()
            }
        }
    }

    val ClipStudio: ImageVector by lazy {
        build("NavClipStudio") {
            stroke {
                circle(6.8f, 7.2f, 2.6f)
                circle(6.8f, 16.8f, 2.6f)
                moveTo(9f, 9f); lineTo(19.5f, 17.8f)
                moveTo(9f, 15f); lineTo(19.5f, 6.2f)
            }
        }
    }

    val ClipStudioSelected: ImageVector by lazy {
        build("NavClipStudioSelected") {
            fill {
                circle(6.8f, 7.2f, 2.8f)
                circle(6.8f, 16.8f, 2.8f)
            }
            stroke(STROKE_BOLD) {
                moveTo(9f, 9f); lineTo(19.8f, 17.8f)
                moveTo(9f, 15f); lineTo(19.8f, 6.2f)
            }
        }
    }

    val AiModels: ImageVector by lazy {
        build("NavAiModels") {
            stroke {
                roundRect(6.5f, 6.5f, 17.5f, 17.5f, 2f)
                roundRect(9.8f, 9.8f, 14.2f, 14.2f, 0.8f)
                moveTo(9.5f, 3.5f); lineTo(9.5f, 6.5f)
                moveTo(14.5f, 3.5f); lineTo(14.5f, 6.5f)
                moveTo(9.5f, 17.5f); lineTo(9.5f, 20.5f)
                moveTo(14.5f, 17.5f); lineTo(14.5f, 20.5f)
                moveTo(3.5f, 9.5f); lineTo(6.5f, 9.5f)
                moveTo(3.5f, 14.5f); lineTo(6.5f, 14.5f)
                moveTo(17.5f, 9.5f); lineTo(20.5f, 9.5f)
                moveTo(17.5f, 14.5f); lineTo(20.5f, 14.5f)
            }
        }
    }

    val AiModelsSelected: ImageVector by lazy {
        build("NavAiModelsSelected") {
            fill {
                roundRect(6.5f, 6.5f, 17.5f, 17.5f, 2f)
            }
            stroke(STROKE_BOLD) {
                moveTo(9.5f, 3.5f); lineTo(9.5f, 6.5f)
                moveTo(14.5f, 3.5f); lineTo(14.5f, 6.5f)
                moveTo(9.5f, 17.5f); lineTo(9.5f, 20.5f)
                moveTo(14.5f, 17.5f); lineTo(14.5f, 20.5f)
                moveTo(3.5f, 9.5f); lineTo(6.5f, 9.5f)
                moveTo(3.5f, 14.5f); lineTo(6.5f, 14.5f)
                moveTo(17.5f, 9.5f); lineTo(20.5f, 9.5f)
                moveTo(17.5f, 14.5f); lineTo(20.5f, 14.5f)
            }
        }
    }

    val Settings: ImageVector by lazy { AppIcons.Settings }
    val SettingsSelected: ImageVector by lazy {
        build("NavSettingsSelected") {
            fill {
                moveTo(12f, 3.2f); lineTo(14.2f, 4.6f); lineTo(16.8f, 4.6f); lineTo(17.9f, 6.9f)
                lineTo(20f, 8.4f); lineTo(19.6f, 10.9f); lineTo(20.6f, 13.1f); lineTo(18.8f, 14.9f)
                lineTo(18.3f, 17.4f); lineTo(15.8f, 18.2f); lineTo(13.8f, 20f); lineTo(10.2f, 20f)
                lineTo(8.2f, 18.2f); lineTo(5.7f, 17.4f); lineTo(5.2f, 14.9f); lineTo(3.4f, 13.1f)
                lineTo(4.4f, 10.9f); lineTo(4f, 8.4f); lineTo(6.1f, 6.9f); lineTo(7.2f, 4.6f)
                lineTo(9.8f, 4.6f); close()
            }
        }
    }

    val Highlights: ImageVector by lazy { AppIcons.Sparkle }
    val HighlightsSelected: ImageVector by lazy { AppIcons.SparkleFilled }
}

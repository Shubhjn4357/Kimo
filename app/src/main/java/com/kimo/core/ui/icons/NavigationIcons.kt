package com.kimo.core.ui.icons

import androidx.compose.ui.graphics.vector.ImageVector
import com.adamglin.PhosphorIcons
import com.adamglin.phosphoricons.Fill
import com.adamglin.phosphoricons.Regular
import com.adamglin.phosphoricons.fill.BookmarkSimple
import com.adamglin.phosphoricons.fill.ChartBar
import com.adamglin.phosphoricons.fill.Cpu
import com.adamglin.phosphoricons.fill.FilmSlate
import com.adamglin.phosphoricons.fill.Folder
import com.adamglin.phosphoricons.fill.GearSix
import com.adamglin.phosphoricons.fill.PlusCircle
import com.adamglin.phosphoricons.fill.Scissors
import com.adamglin.phosphoricons.fill.Sparkle
import com.adamglin.phosphoricons.fill.VideoCamera
import com.adamglin.phosphoricons.regular.BookmarkSimple
import com.adamglin.phosphoricons.regular.ChartBar
import com.adamglin.phosphoricons.regular.Cpu
import com.adamglin.phosphoricons.regular.FilmSlate
import com.adamglin.phosphoricons.regular.Folder
import com.adamglin.phosphoricons.regular.GearSix
import com.adamglin.phosphoricons.regular.PlusCircle
import com.adamglin.phosphoricons.regular.Scissors
import com.adamglin.phosphoricons.regular.Sparkle
import com.adamglin.phosphoricons.regular.VideoCamera

/**
 * Centralized Phosphor Icons for Bottom Navigation Dock & Rail.
 * Unselected = Regular weight, Selected = Fill weight.
 */
object NavigationIcons {
    // 4 primary Creator Studio destinations (Create, Saved, Templates, Insights)
    val Create: ImageVector get() = PhosphorIcons.Regular.VideoCamera
    val CreateSelected: ImageVector get() = PhosphorIcons.Fill.VideoCamera

    val Saved: ImageVector get() = PhosphorIcons.Regular.BookmarkSimple
    val SavedSelected: ImageVector get() = PhosphorIcons.Fill.BookmarkSimple

    val Templates: ImageVector get() = PhosphorIcons.Regular.FilmSlate
    val TemplatesSelected: ImageVector get() = PhosphorIcons.Fill.FilmSlate

    val Insights: ImageVector get() = PhosphorIcons.Regular.ChartBar
    val InsightsSelected: ImageVector get() = PhosphorIcons.Fill.ChartBar

    // Secondary / Utility studio destinations
    val NewProject: ImageVector get() = PhosphorIcons.Regular.PlusCircle
    val NewProjectSelected: ImageVector get() = PhosphorIcons.Fill.PlusCircle

    val Projects: ImageVector get() = PhosphorIcons.Regular.Folder
    val ProjectsSelected: ImageVector get() = PhosphorIcons.Fill.Folder

    val ClipStudio: ImageVector get() = PhosphorIcons.Regular.Scissors
    val ClipStudioSelected: ImageVector get() = PhosphorIcons.Fill.Scissors

    val AiModels: ImageVector get() = PhosphorIcons.Regular.Cpu
    val AiModelsSelected: ImageVector get() = PhosphorIcons.Fill.Cpu

    val Settings: ImageVector get() = PhosphorIcons.Regular.GearSix
    val SettingsSelected: ImageVector get() = PhosphorIcons.Fill.GearSix

    val Highlights: ImageVector get() = PhosphorIcons.Regular.Sparkle
    val HighlightsSelected: ImageVector get() = PhosphorIcons.Fill.Sparkle
}

package com.kimo.core.ui.icons

import androidx.compose.ui.graphics.vector.ImageVector
import com.adamglin.PhosphorIcons
import com.adamglin.phosphoricons.Fill
import com.adamglin.phosphoricons.Regular
import com.adamglin.phosphoricons.fill.Lightning
import com.adamglin.phosphoricons.regular.CloudArrowUp
import com.adamglin.phosphoricons.regular.CloudCheck
import com.adamglin.phosphoricons.regular.CloudSlash
import com.adamglin.phosphoricons.regular.DownloadSimple
import com.adamglin.phosphoricons.regular.FileText
import com.adamglin.phosphoricons.regular.FileVideo
import com.adamglin.phosphoricons.regular.FilmSlate
import com.adamglin.phosphoricons.regular.FilmStrip
import com.adamglin.phosphoricons.regular.Folder
import com.adamglin.phosphoricons.regular.FolderOpen
import com.adamglin.phosphoricons.regular.Image
import com.adamglin.phosphoricons.regular.Images
import com.adamglin.phosphoricons.regular.Monitor
import com.adamglin.phosphoricons.regular.ShareNetwork
import com.adamglin.phosphoricons.regular.Smiley
import com.adamglin.phosphoricons.regular.UploadSimple
import com.adamglin.phosphoricons.regular.Video
import com.adamglin.phosphoricons.regular.VideoCamera

/**
 * Centralized Phosphor Icons for Media Assets, Import/Export & Storage.
 */
object MediaIcons {
    val Video: ImageVector get() = PhosphorIcons.Regular.Video
    val VideoCamera: ImageVector get() = PhosphorIcons.Regular.VideoCamera
    val VideoFile: ImageVector get() = PhosphorIcons.Regular.FileVideo
    val FilmStrip: ImageVector get() = PhosphorIcons.Regular.FilmStrip
    val FilmSlate: ImageVector get() = PhosphorIcons.Regular.FilmSlate
    val Image: ImageVector get() = PhosphorIcons.Regular.Image
    val Gallery: ImageVector get() = PhosphorIcons.Regular.Images
    val Sticker: ImageVector get() = PhosphorIcons.Regular.Smiley
    val Folder: ImageVector get() = PhosphorIcons.Regular.Folder
    val FolderOpen: ImageVector get() = PhosphorIcons.Regular.FolderOpen
    val Document: ImageVector get() = PhosphorIcons.Regular.FileText
    val Monitor: ImageVector get() = PhosphorIcons.Regular.Monitor

    val Download: ImageVector get() = PhosphorIcons.Regular.DownloadSimple
    val Upload: ImageVector get() = PhosphorIcons.Regular.UploadSimple
    val Share: ImageVector get() = PhosphorIcons.Regular.ShareNetwork
    val CloudUpload: ImageVector get() = PhosphorIcons.Regular.CloudArrowUp
    val CloudDone: ImageVector get() = PhosphorIcons.Regular.CloudCheck
    val Offline: ImageVector get() = PhosphorIcons.Regular.CloudSlash
    val OfflineBolt: ImageVector get() = PhosphorIcons.Fill.Lightning
}

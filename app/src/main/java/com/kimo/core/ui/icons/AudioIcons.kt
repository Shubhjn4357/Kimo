package com.kimo.core.ui.icons

import androidx.compose.ui.graphics.vector.ImageVector
import com.adamglin.PhosphorIcons
import com.adamglin.phosphoricons.Fill
import com.adamglin.phosphoricons.Regular
import com.adamglin.phosphoricons.fill.Microphone
import com.adamglin.phosphoricons.fill.SpeakerHigh
import com.adamglin.phosphoricons.fill.SpeakerSlash
import com.adamglin.phosphoricons.regular.Broadcast
import com.adamglin.phosphoricons.regular.FileAudio
import com.adamglin.phosphoricons.regular.Microphone
import com.adamglin.phosphoricons.regular.MusicNote
import com.adamglin.phosphoricons.regular.MusicNotes
import com.adamglin.phosphoricons.regular.SpeakerHigh
import com.adamglin.phosphoricons.regular.SpeakerSlash
import com.adamglin.phosphoricons.regular.Waveform

/**
 * Centralized Phosphor Icons for Audio, Music, Voiceover & Denoising.
 */
object AudioIcons {
    val Waveform: ImageVector get() = PhosphorIcons.Regular.Waveform
    val MusicNote: ImageVector get() = PhosphorIcons.Regular.MusicNote
    val MusicNotes: ImageVector get() = PhosphorIcons.Regular.MusicNotes
    val AudioFile: ImageVector get() = PhosphorIcons.Regular.FileAudio
    val Microphone: ImageVector get() = PhosphorIcons.Regular.Microphone
    val MicrophoneActive: ImageVector get() = PhosphorIcons.Fill.Microphone
    val Voiceover: ImageVector get() = PhosphorIcons.Regular.Broadcast
    val VolumeOn: ImageVector get() = PhosphorIcons.Regular.SpeakerHigh
    val VolumeOnActive: ImageVector get() = PhosphorIcons.Fill.SpeakerHigh
    val VolumeMute: ImageVector get() = PhosphorIcons.Regular.SpeakerSlash
    val VolumeMuteActive: ImageVector get() = PhosphorIcons.Fill.SpeakerSlash
}

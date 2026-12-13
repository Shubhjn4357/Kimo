package com.kimo.features.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kimo.BuildConfig
import com.kimo.R
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.MediaIcons
import com.kimo.design.components.LocalStudioBorderless
import com.kimo.design.components.StudioIconButton
import com.kimo.design.components.StudioSurfaceCard
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoSpacing

private data class HelpFaqItem(
    val id: String,
    val title: String,
    val summary: String,
    val body: String
)

private val HELP_FAQ_ITEMS = listOf(
    HelpFaqItem(
        id = "faster_editing",
        title = "Optimize for faster editing (540p proxies)",
        summary = "Smooth scrubbing while keeping original quality for export",
        body = "When enabled in Settings, Kimo Editor creates lightweight 540p editing proxies in your private cache for smooth timeline playback and live filters. When you export your final video, Kimo Editor automatically switches back to your original 1080p or 4K source files so full quality is always preserved."
    ),
    HelpFaqItem(
        id = "multi_source_import",
        title = "Importing from Google Photos, Drive, Downloads, SD & USB",
        summary = "Pick clips anywhere without broad storage permissions",
        body = "Open Upload Media or the Project Media drawer and choose Google Photos & Gallery for photos and videos, Drive, Files & Downloads to browse cloud documents and Downloads, or SD Card & USB Drives to grant access to an entire removable folder or OTG drive."
    ),
    HelpFaqItem(
        id = "timeline_gestures",
        title = "Timeline drag handle & dynamic ruler",
        summary = "Resize the timeline or inspect short clips accurately",
        body = "Drag the handle above the timeline up to expand tracks up to 70% of the screen height, or pull it down to focus full attention on the preview canvas. The timeline ruler automatically adapts to short clips under 6 seconds so playback stops cleanly at the actual clip end."
    ),
    HelpFaqItem(
        id = "camera_smoothness",
        title = "Smooth live camera filters & Portrait Studio",
        summary = "GPU shaders tuned for low-latency recording",
        body = "Switch Camera lenses, adjust speed curves per shooting mode, rotate the 3D Studio Lighting cube in Portrait mode, or use Action Mode presets for stabilized cinematic framing without heavy UI frame drops during recording."
    )
)

@Composable
fun HelpScreen(
    hapticsEnabled: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    SettingsSubPageScaffold(
        title = stringResource(R.string.help_title),
        subtitle = stringResource(R.string.help_subtitle),
        hapticsEnabled = hapticsEnabled,
        onBack = onBack,
        backTestTag = "help_back_button",
        screenTestTag = "help_screen",
        modifier = modifier
    ) {
        HELP_FAQ_ITEMS.forEachIndexed { idx, item ->
            var expanded by rememberSaveable(item.id) { mutableStateOf(idx == 0) }
            val view = LocalView.current
            Surface(
                onClick = {
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    expanded = !expanded
                },
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("help_faq_${item.id}")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = item.summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = if (expanded) AppIcons.ExpandLess else AppIcons.ExpandMore,
                            contentDescription = if (expanded) "Collapse" else "Expand",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    AnimatedVisibility(visible = expanded) {
                        Text(
                            text = item.body,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AboutScreen(
    hapticsEnabled: Boolean,
    onOpenTerms: () -> Unit,
    onOpenThirdPartyNotices: () -> Unit,
    onOpenPrivacyPolicy: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    SettingsSubPageScaffold(
        title = stringResource(R.string.about_title),
        subtitle = "Version ${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
        hapticsEnabled = hapticsEnabled,
        onBack = onBack,
        backTestTag = "about_back_button",
        screenTestTag = "about_screen",
        modifier = modifier
    ) {
        StudioSurfaceCard(
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Offline-first video editor and camera studio with GPU filters, Material 3 UI, and on-device speech and caption workflows.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        AboutNavigationRow(
            title = stringResource(R.string.legal_terms_title),
            subtitle = "Usage license, exports, and device responsibility",
            icon = MediaIcons.Document,
            hapticsEnabled = hapticsEnabled,
            onClick = onOpenTerms,
            testTag = "about_terms_row"
        )
        AboutNavigationRow(
            title = stringResource(R.string.legal_third_party_title),
            subtitle = "Open-source libraries and shader notices",
            icon = AppIcons.Info,
            hapticsEnabled = hapticsEnabled,
            onClick = onOpenThirdPartyNotices,
            testTag = "about_third_party_row"
        )
        AboutNavigationRow(
            title = stringResource(R.string.legal_privacy_title),
            subtitle = "On-device media, Photo Picker, and SAF folder access",
            icon = AppIcons.ShieldVerified,
            hapticsEnabled = hapticsEnabled,
            onClick = onOpenPrivacyPolicy,
            testTag = "about_privacy_row"
        )
    }
}

@Composable
fun TermsOfUseScreen(
    hapticsEnabled: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    LegalDocumentPage(
        title = stringResource(R.string.legal_terms_title),
        subtitle = "Effective for Kimo Editor v${BuildConfig.VERSION_NAME}",
        sections = listOf(
            "1. Creative Ownership" to "You retain full ownership and copyright of every video, photo, audio recording, project timeline, and exported file you create inside Kimo Editor.",
            "2. Local Processing & Device Resources" to "Video editing, proxy generation, camera rendering, noise cleanup, and optional AI packs run locally on your device. Large exports and high-frame-rate recordings depend on your hardware encoder and available storage.",
            "3. Third-Party Media & Sources" to "When importing clips from Google Photos, Google Drive, removable SD cards, USB drives, or external storage, you confirm you hold permission to edit and distribute that media.",
            "4. Permitted Use" to "Do not reverse-engineer, redistribute, or use the application in violation of applicable laws or platform policies."
        ),
        hapticsEnabled = hapticsEnabled,
        onBack = onBack,
        backTestTag = "terms_back_button",
        screenTestTag = "terms_screen",
        modifier = modifier
    )
}

@Composable
fun ThirdPartyNoticesScreen(
    hapticsEnabled: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    LegalDocumentPage(
        title = stringResource(R.string.legal_third_party_title),
        subtitle = "Open-source packages, shader & media attributions",
        sections = listOf(
            "AndroidX, Jetpack Compose & Material 3" to "Licensed under the Apache License, Version 2.0. Provides UI composition, lifecycle state, Credential Manager, and window size class support.",
            "AndroidX Media3 (ExoPlayer & Transformer)" to "Licensed under the Apache License, Version 2.0. Powers timeline playback, streaming previews, 540p editing proxies, and hardware MP4 rendering.",
            "AndroidX CameraX, Coil & Coil GIF" to "Licensed under the Apache License, Version 2.0. Powers camera lens control, image decoding, animated GIF/WebP sticker rendering, and async thumbnail loading.",
            "Kotlinx Serialization, OkHttp & Coroutines" to "Licensed under the Apache License, Version 2.0. Used for structured project storage, type-safe navigation, and open-source media lookups.",
            "DeepFilterNet Android" to "Dual-licensed under MIT / Apache License 2.0. Powers local studio voice denoising and de-reverb cleanup.",
            "Google Noto Animated Emoji" to "Licensed under Creative Commons Attribution 4.0 International (CC BY 4.0). Provides animated reaction stickers inside the studio sticker picker.",
            "Openverse, Wikimedia Commons & Internet Archive" to "Provides CC0 / Public Domain / open-licensed sound effects, background music, and stock B-roll video clips queried on demand inside the studio.",
            "Hardware GPU Camera Filters" to "Unified single-pass AGSL RuntimeShader color grading, portrait studio relighting, and vignette processing for low-latency live preview.",
            "Optional Offline AI Runtimes (ONNX Runtime / MediaPipe / ML Kit)" to "Used for on-device speech recognition, face tracking, and subject segmentation cutouts."
        ),
        hapticsEnabled = hapticsEnabled,
        onBack = onBack,
        backTestTag = "third_party_back_button",
        screenTestTag = "third_party_screen",
        modifier = modifier
    )
}

@Composable
fun PrivacyPolicyScreen(
    hapticsEnabled: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    LegalDocumentPage(
        title = stringResource(R.string.legal_privacy_title),
        subtitle = "Transparent permissions • Local-first editing with optional cloud sync & AI",
        sections = listOf(
            "1. Media Access Without Broad Storage Permissions" to "Kimo Editor uses Android's zero-permission Photo Picker for Google Photos & Gallery imports and Storage Access Framework (SAF) pickers for Google Drive, Downloads, SD cards, and USB drives. You stay in control of every file you grant.",
            "2. On-Device Project & Proxy Storage" to "Imported media copies, 540p editing proxies, thumbnails, voiceovers, and extracted audio files are stored inside your device's private app storage.",
            "3. Optional Google Sign-In & Kimo Cloud Sync" to "If you sign in with Google, your custom templates, brand kits, creator sticky notes, project summaries, and serialized project backups are synced to your private Firebase Firestore space. You can permanently delete all cloud data and remove your linked account anytime via Settings › Kimo Cloud Sync › Delete Cloud Account & Data.",
            "4. Optional Cloud AI (Firebase AI Logic / Gemini)" to "Standard timeline editing, cuts, filters, audio cleanup, and exports run locally on your phone. When you explicitly invoke AI features (AI Edit Director, Smart Clip highlights, Caption Polish, Script Generation, or AI Cover styling), the relevant prompt, transcript, or preview frame is processed via Firebase AI Logic with App Check protection.",
            "5. Camera, Microphone & Optional Location" to "Camera and Microphone permissions are requested only when recording video or studio voiceovers. Location permission is optional and accessed solely when you enable GPS or altitude overlay stamps inside Camera Settings.",
            "6. Open-Source Asset Browsers & Network Requests" to "Browsing Stock B-Roll, Animated Stickers, Sound FX, or Inspiration Templates uses network connectivity solely to query and cache the specific assets you select from Wikimedia Commons, Internet Archive, Openverse, and Noto Emoji."
        ),
        hapticsEnabled = hapticsEnabled,
        onBack = onBack,
        backTestTag = "privacy_back_button",
        screenTestTag = "privacy_screen",
        modifier = modifier
    )
}

@Composable
private fun LegalDocumentPage(
    title: String,
    subtitle: String,
    sections: List<Pair<String, String>>,
    hapticsEnabled: Boolean,
    onBack: () -> Unit,
    backTestTag: String,
    screenTestTag: String,
    modifier: Modifier = Modifier
) {
    SettingsSubPageScaffold(
        title = title,
        subtitle = subtitle,
        hapticsEnabled = hapticsEnabled,
        onBack = onBack,
        backTestTag = backTestTag,
        screenTestTag = screenTestTag,
        modifier = modifier
    ) {
        sections.forEach { (heading, body) ->
            StudioSurfaceCard(
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = heading,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun AboutNavigationRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    hapticsEnabled: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val view = LocalView.current
    Surface(
        onClick = {
            KimoHaptics.performSnapTick(view, hapticsEnabled)
            onClick()
        },
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 60.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = AppIcons.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun SettingsSubPageScaffold(
    title: String,
    subtitle: String,
    hapticsEnabled: Boolean,
    onBack: () -> Unit,
    backTestTag: String,
    screenTestTag: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(LocalStudioBorderless provides true) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = KimoSpacing.md, vertical = KimoSpacing.sm)
                .testTag(screenTestTag),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StudioIconButton(
                        icon = AppIcons.Back,
                        contentDescription = stringResource(R.string.cd_back),
                        onClick = onBack,
                        hapticsEnabled = hapticsEnabled,
                        testTag = backTestTag
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                content()
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

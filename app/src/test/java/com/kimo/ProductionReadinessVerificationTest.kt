package com.kimo

import android.content.ComponentName
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.kimo.core.assets.OpenSourceAnimatedStickerClient
import com.kimo.core.audio.VideoAudioExtractor
import com.kimo.core.cloud.CloudProjectBackup
import com.kimo.core.cloud.sanitizeFirestoreDocId
import com.kimo.core.export.ExportDiskSpaceChecker
import com.kimo.core.export.KimoExportForegroundService
import com.kimo.core.model.AspectRatioPreset
import com.kimo.core.model.EditorProject
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import com.kimo.core.model.TrackType
import com.kimo.core.rendering.AnimatedOverlayRenderer
import com.kimo.design.tokens.KimoTheme
import com.kimo.features.settings.PrivacyPolicyScreen
import com.kimo.features.settings.ThirdPartyNoticesScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ProductionReadinessVerificationTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `export disk space checker blocks insufficient space and allows ample space`() {
        val lowSpace = ExportDiskSpaceChecker.evaluate(
            availableBytes = 10L * 1024L * 1024L, // 10 MB free
            durationMs = 30_000L,
            videoBitrateBps = 20_000_000,
            autoSaveToGallery = true,
            clipCountMultiplier = 1
        )
        assertFalse(lowSpace.hasEnoughSpace)
        assertTrue(lowSpace.failureMessage().contains("Not enough storage"))

        val ampleSpace = ExportDiskSpaceChecker.evaluate(
            availableBytes = 2L * 1024L * 1024L * 1024L, // 2 GB free
            durationMs = 30_000L,
            videoBitrateBps = 20_000_000,
            autoSaveToGallery = true,
            clipCountMultiplier = 3
        )
        assertTrue(ampleSpace.hasEnoughSpace)
        assertTrue(ampleSpace.estimatedOutputBytes > 0L)
    }

    @Test
    fun `video audio extractor wav header and mime routing are valid`() {
        assertTrue(VideoAudioExtractor.isMp4MuxableAudioMime("audio/mp4a-latm"))
        assertTrue(VideoAudioExtractor.isMp4MuxableAudioMime("audio/mpeg"))
        assertFalse(VideoAudioExtractor.isMp4MuxableAudioMime("audio/opus"))
        assertFalse(VideoAudioExtractor.isMp4MuxableAudioMime("audio/vorbis"))
        assertFalse(VideoAudioExtractor.isMp4MuxableAudioMime("audio/flac"))

        val pcmSize = 48_000L * 2L * 2L // 1 second stereo 16-bit @ 48kHz
        val header = VideoAudioExtractor.buildWavHeader(
            pcmDataBytes = pcmSize,
            sampleRate = 48_000,
            channels = 2,
            bitsPerSample = 16
        )
        assertEquals(44, header.size)
        assertEquals("RIFF", String(header, 0, 4, Charsets.US_ASCII))
        assertEquals("WAVE", String(header, 8, 4, Charsets.US_ASCII))
        assertEquals("fmt ", String(header, 12, 4, Charsets.US_ASCII))
        assertEquals("data", String(header, 36, 4, Charsets.US_ASCII))

        val bb = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(36 + pcmSize.toInt(), bb.getInt(4))
        assertEquals(1.toShort(), bb.getShort(20)) // PCM format tag
        assertEquals(2.toShort(), bb.getShort(22)) // Channels
        assertEquals(48_000, bb.getInt(24)) // Sample rate
        assertEquals(pcmSize.toInt(), bb.getInt(40)) // Data chunk size
    }

    @Test
    fun `animated overlay renderer detects gif and animated webp headers`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val tempDir = File(context.cacheDir, "anim_test").apply { mkdirs() }

        val gifFile = File(tempDir, "sticker.gif").apply {
            writeBytes("GIF89a".toByteArray(Charsets.US_ASCII) + ByteArray(40))
        }
        val webpBytes = "RIFF".toByteArray(Charsets.US_ASCII) +
            ByteArray(4) +
            "WEBP".toByteArray(Charsets.US_ASCII) +
            "VP8X".toByteArray(Charsets.US_ASCII) +
            ByteArray(14) +
            "ANIM".toByteArray(Charsets.US_ASCII) +
            ByteArray(24)
        val webpNoExtFile = File(tempDir, "mystery_sticker").apply {
            writeBytes(webpBytes)
        }
        val pngFile = File(tempDir, "static.png").apply {
            writeBytes(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47) + ByteArray(40))
        }

        val gifAsset = MediaAsset(
            id = "a1",
            uri = gifFile.toURI().toString(),
            localPath = gifFile.absolutePath,
            mediaType = MediaType.IMAGE,
            displayName = "sticker.gif",
            durationUs = 3_000_000L,
            width = 512,
            height = 512
        )
        val webpAsset = MediaAsset(
            id = "a2",
            uri = webpNoExtFile.toURI().toString(),
            localPath = webpNoExtFile.absolutePath,
            mediaType = MediaType.IMAGE,
            displayName = "mystery_sticker",
            durationUs = 3_000_000L,
            width = 512,
            height = 512
        )
        val pngAsset = MediaAsset(
            id = "a3",
            uri = pngFile.toURI().toString(),
            localPath = pngFile.absolutePath,
            mediaType = MediaType.IMAGE,
            displayName = "static.png",
            durationUs = 3_000_000L,
            width = 512,
            height = 512
        )

        assertTrue(AnimatedOverlayRenderer.isAnimatedStickerAsset(gifAsset))
        assertTrue(AnimatedOverlayRenderer.isAnimatedStickerAsset(webpAsset))
        assertFalse(AnimatedOverlayRenderer.isAnimatedStickerAsset(pngAsset))
        tempDir.deleteRecursively()
    }

    @Test
    fun `curated open source animated stickers supply noto emoji gifs`() {
        val items = OpenSourceAnimatedStickerClient.curatedSeedAnimatedItems()
        assertTrue(items.size >= 20)
        val first = items.first()
        assertTrue(first.isAnimated)
        assertTrue(first.isOpenSource)
        assertEquals(TrackType.STICKER, first.trackType)
        assertTrue(first.remoteMediaUrl.orEmpty().startsWith("https://fonts.gstatic.com/"))
        assertTrue(first.remoteMediaUrl.orEmpty().endsWith(".gif"))
    }

    @Test
    fun `cloud project backup enforces size cap and matches firestore rule keys`() {
        val project = EditorProject(
            id = "proj test/1",
            name = "My Cloud Edit",
            aspectRatio = AspectRatioPreset.PORTRAIT_9_16,
            durationUs = 12_500_000L
        )
        val backup = CloudProjectBackup.fromProject(
            project = project,
            compactJson = """{"id":"proj_test_1","name":"My Cloud Edit"}""",
            ownerUid = "uid_abc"
        )
        assertNotNull(backup)
        val createKeys = backup!!.toCreateMap("uid_abc").keys
        assertEquals(
            setOf("userId", "name", "aspectRatio", "durationMs", "clipCount", "projectJson", "createdAt", "updatedAt"),
            createKeys
        )
        val updateKeys = backup.toUpdateMap().keys
        assertEquals(
            setOf("name", "aspectRatio", "durationMs", "clipCount", "projectJson", "updatedAt"),
            updateKeys
        )

        val oversized = CloudProjectBackup.fromProject(
            project = project,
            compactJson = "x".repeat(CloudProjectBackup.MAX_PROJECT_BACKUP_JSON_LEN + 1),
            ownerUid = "uid_abc"
        )
        assertNull(oversized)
        assertEquals("proj_test_1", sanitizeFirestoreDocId("proj test/1"))
    }

    @Test
    fun `manifest registers export foreground service and production package id`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("com.emptysol.kimo", context.packageName)

        val svcInfo = context.packageManager.getServiceInfo(
            ComponentName(context, KimoExportForegroundService::class.java),
            0
        )
        assertFalse(svcInfo.exported)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            assertTrue(svcInfo.foregroundServiceType != ServiceInfo.FOREGROUND_SERVICE_TYPE_NONE)
        }
    }

    @Test
    fun `privacy policy renders cloud deletion and ai disclosures`() {
        composeTestRule.setContent {
            KimoTheme {
                PrivacyPolicyScreen(hapticsEnabled = false, onBack = {})
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("3. Optional Google Sign-In & Kimo Cloud Sync")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("4. Optional Cloud AI (Firebase AI Logic / Gemini)")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun `third party notices render open source attributions`() {
        composeTestRule.setContent {
            KimoTheme {
                ThirdPartyNoticesScreen(hapticsEnabled = false, onBack = {})
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Google Noto Animated Emoji")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("Openverse, Wikimedia Commons & Internet Archive")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun `resolveDefaultWebClientId loads generated oauth web client id dynamically`() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val clientId = com.kimo.core.cloud.resolveDefaultWebClientId(context)
        assertTrue(
            "Expected Google Services generated default_web_client_id to resolve cleanly",
            clientId.endsWith(".apps.googleusercontent.com")
        )
    }
}

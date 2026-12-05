package com.kimo

import com.kimo.core.color.ColorGradingEngine
import com.kimo.core.export.BasicMediaExporter
import com.kimo.core.export.DeviceCodecProber
import com.kimo.core.export.DeviceCodecProfile
import com.kimo.core.export.ExportBitrateTier
import com.kimo.core.export.ExportRenderProfile
import com.kimo.core.export.ExportVideoCodec
import com.kimo.core.model.AspectRatioPreset
import com.kimo.core.model.DoodleAnimationType
import com.kimo.core.model.EditorProject
import com.kimo.core.model.ExportResolution
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import com.kimo.core.model.ProjectExportSettings
import com.kimo.core.motion.MotionTemplateCatalog
import com.kimo.core.storage.ProjectRepository
import com.kimo.core.subtitles.SubtitleTemplatePreset
import com.kimo.feature.camera.domain.model.CameraFilterCatalog
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Phase16ProjectManagementAndExportTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Test
    fun codecFallbackLadderDowngrades8k120HdrOnBasicDeviceWithClearNotices() {
        val basicDevice = DeviceCodecProber.defaultFallbackProfile()
        val requested = ExportRenderProfile(
            codec = ExportVideoCodec.HEVC,
            resolution = ExportResolution.UHD_8K,
            fps = 120,
            hdrEnabled = true,
            bitrateTier = ExportBitrateTier.MASTER
        )
        val (safe, notice) = DeviceCodecProber.resolveSafeProfile(requested, basicDevice)

        assertEquals(ExportVideoCodec.H264, safe.codec)
        assertEquals(ExportResolution.FHD_1080P, safe.resolution)
        assertEquals(30, safe.fps)
        assertFalse(safe.hdrEnabled)
        assertNotNull(notice)
        assertTrue(notice!!.contains("H.264"))
        assertTrue(notice.contains("HDR10"))
        assertTrue(notice.contains("1080p"))
        assertTrue(notice.contains("30fps"))
    }

    @Test
    fun codecFallbackLadderStepsDown8kTo4kWhen4kSupported() {
        val midHighDevice = DeviceCodecProfile(
            supportsH264 = true,
            supportsHevc = true,
            supportsAac = true,
            supports2kH264 = true,
            supports2kHevc = true,
            supports4kH264 = true,
            supports4kHevc = true,
            supports8kH264 = false,
            supports8kHevc = false,
            supports120fps = true,
            supportsHdr10Hevc = true,
            maxSupportedFps = 120,
            preferredVideoEncoderName = "OMX.test.hevc",
            summaryLabel = "HW H.264/HEVC HDR10 • Up to 4K 120fps"
        )
        val requested = ExportRenderProfile(
            codec = ExportVideoCodec.H264,
            resolution = ExportResolution.UHD_8K,
            fps = 120,
            hdrEnabled = true
        )
        val (safe, notice) = DeviceCodecProber.resolveSafeProfile(requested, midHighDevice)

        // HDR10 promotes codec to HEVC, 8K steps down to 4K, 120fps stays intact
        assertEquals(ExportVideoCodec.HEVC, safe.codec)
        assertEquals(ExportResolution.UHD_4K, safe.resolution)
        assertEquals(120, safe.fps)
        assertTrue(safe.hdrEnabled)
        assertNotNull(notice)
        assertTrue(notice!!.contains("HEVC"))
        assertTrue(notice.contains("4K"))
    }

    @Test
    fun codecProfilePreservesSupported8k120HdrWithoutNotices() {
        val flagshipDevice = DeviceCodecProfile(
            supportsH264 = true,
            supportsHevc = true,
            supportsAac = true,
            supports2kH264 = true,
            supports2kHevc = true,
            supports4kH264 = true,
            supports4kHevc = true,
            supports8kH264 = true,
            supports8kHevc = true,
            supports120fps = true,
            supportsHdr10Hevc = true,
            maxSupportedFps = 120,
            preferredVideoEncoderName = "c2.qti.hevc.encoder",
            summaryLabel = "HW H.264/HEVC HDR10 • Up to 8K 120fps"
        )
        val requested = ExportRenderProfile(
            codec = ExportVideoCodec.HEVC,
            resolution = ExportResolution.UHD_8K,
            fps = 120,
            hdrEnabled = true
        )
        val (safe, notice) = DeviceCodecProber.resolveSafeProfile(requested, flagshipDevice)

        assertEquals(requested, safe)
        assertNull(notice)
    }

    @Test
    fun bitrateAndEstimatedSizeScaleAcrossResolutionsFpsAndHdr() {
        val bps1080p30 = DeviceCodecProber.computeTargetBitrateBps(
            width = 1080,
            height = 1920,
            fps = 30,
            codec = ExportVideoCodec.H264,
            tier = ExportBitrateTier.HIGH
        )
        val bps2k60 = DeviceCodecProber.computeTargetBitrateBps(
            width = 1440,
            height = 2560,
            fps = 60,
            codec = ExportVideoCodec.H264,
            tier = ExportBitrateTier.HIGH
        )
        val bps4k60Sdr = DeviceCodecProber.computeTargetBitrateBps(
            width = 2160,
            height = 3840,
            fps = 60,
            codec = ExportVideoCodec.HEVC,
            tier = ExportBitrateTier.HIGH,
            hdrEnabled = false
        )
        val bps4k60Hdr = DeviceCodecProber.computeTargetBitrateBps(
            width = 2160,
            height = 3840,
            fps = 60,
            codec = ExportVideoCodec.HEVC,
            tier = ExportBitrateTier.HIGH,
            hdrEnabled = true
        )
        assertTrue(bps2k60 > bps1080p30)
        assertTrue(bps4k60Hdr > bps4k60Sdr)

        val size1080 = DeviceCodecProber.estimateOutputSizeBytes(
            durationUs = 10_000_000L,
            width = 1080,
            height = 1920,
            fps = 30,
            codec = ExportVideoCodec.H264,
            tier = ExportBitrateTier.HIGH
        )
        val size8k = DeviceCodecProber.estimateOutputSizeBytes(
            durationUs = 10_000_000L,
            width = 4320,
            height = 7680,
            fps = 60,
            codec = ExportVideoCodec.HEVC,
            tier = ExportBitrateTier.MASTER,
            hdrEnabled = true
        )
        assertTrue(size8k > size1080 * 3)
    }

    @Test
    fun resolveExportDimensionsProducesEvenSizesAndAppliesAspectOverride() {
        val project = EditorProject(
            id = "proj_dim_test",
            name = "Dim Test",
            aspectRatio = AspectRatioPreset.PORTRAIT_9_16,
            width = 1080,
            height = 1920
        )

        val (w2k, h2k) = BasicMediaExporter.resolveExportDimensions(project, ExportResolution.QHD_2K)
        assertEquals(1440, w2k)
        assertEquals(2560, h2k)
        assertEquals(0, w2k % 2)
        assertEquals(0, h2k % 2)

        val (w8k, h8k) = BasicMediaExporter.resolveExportDimensions(project, ExportResolution.UHD_8K)
        assertEquals(4320, w8k)
        assertEquals(7680, h8k)

        val (wLand, hLand) = BasicMediaExporter.resolveExportDimensions(
            project = project,
            overrideResolution = ExportResolution.UHD_4K,
            overrideAspectRatio = AspectRatioPreset.LANDSCAPE_16_9
        )
        assertEquals(3840, wLand)
        assertEquals(2160, hLand)
    }

    @Test
    fun editorProjectJsonRoundTripsFolderAndExportSettingsAndDefaultsLegacySchema() {
        val original = EditorProject(
            id = "proj_roundtrip",
            name = "Client Launch Reel",
            folderName = "Client Work",
            targetResolution = ExportResolution.QHD_2K,
            frameRateNumerator = 60,
            exportSettings = ProjectExportSettings(
                codecName = ExportVideoCodec.HEVC.name,
                resolution = ExportResolution.QHD_2K,
                fps = 60,
                bitrateTierName = ExportBitrateTier.MASTER.name,
                customVideoBitrateMbps = 32.5f,
                audioBitrateKbps = 320,
                hdrEnabled = true,
                burnInSubtitles = true,
                includeCleanedAudio = true,
                autoSaveToGallery = false
            )
        )

        val encoded = json.encodeToString(original)
        val decoded = json.decodeFromString<EditorProject>(encoded)
        assertEquals("Client Work", decoded.folderName)
        assertEquals(ExportResolution.QHD_2K, decoded.exportSettings.resolution)
        assertEquals(60, decoded.exportSettings.fps)
        assertEquals(32.5f, decoded.exportSettings.customVideoBitrateMbps)
        assertTrue(decoded.exportSettings.hdrEnabled)

        val restoredProfile = ExportRenderProfile.fromProject(decoded)
        assertEquals(ExportVideoCodec.HEVC, restoredProfile.codec)
        assertEquals(ExportResolution.QHD_2K, restoredProfile.resolution)
        assertEquals(60, restoredProfile.fps)
        assertEquals(ExportBitrateTier.MASTER, restoredProfile.bitrateTier)
        assertEquals(320, restoredProfile.audioBitrateKbps)
        assertTrue(restoredProfile.hdrEnabled)
        assertFalse(restoredProfile.autoSaveToGallery)
    }

    @Test
    fun mediaIntegrityAuditDetectsMissingExternalMediaWhileIgnoringInlineAssets() {
        val existingTempFile = File.createTempFile("kimo_phase16_ok", ".mp4").apply {
            writeBytes(byteArrayOf(1, 2, 3, 4))
            deleteOnExit()
        }
        val project = EditorProject(
            id = "proj_audit",
            name = "Integrity Test",
            assets = listOf(
                MediaAsset(
                    id = "asset_valid",
                    mediaType = MediaType.VIDEO,
                    uri = "content://media/valid",
                    localPath = existingTempFile.absolutePath,
                    displayName = "valid_clip.mp4"
                ),
                MediaAsset(
                    id = "asset_missing",
                    mediaType = MediaType.VIDEO,
                    uri = "content://media/missing",
                    localPath = "/nonexistent/kimo_missing_clip.mp4",
                    displayName = "missing_clip.mp4"
                ),
                MediaAsset(
                    id = "text_inline_1",
                    mediaType = MediaType.IMAGE,
                    uri = "kimo://text/1",
                    displayName = "Title"
                ),
                MediaAsset(
                    id = "doodle_inline_1",
                    mediaType = MediaType.IMAGE,
                    uri = "kimo://doodle/1",
                    displayName = "Doodle"
                )
            )
        )

        val audit = ProjectRepository.auditMediaIntegrity(project) { false }
        assertEquals(2, audit.totalMediaAssets)
        assertFalse(audit.isHealthy)
        assertEquals(setOf("asset_missing"), audit.missingAssetIds)
        assertEquals(listOf("missing_clip.mp4"), audit.missingAssetNames)
    }

    @Test
    fun metaEditsParityCatalogCountsMeetTargets() {
        assertTrue(
            "Expected >= 30 editor filters, got ${ColorGradingEngine.builtInPresets.size}",
            ColorGradingEngine.builtInPresets.size >= 30
        )
        assertTrue(
            "Expected >= 30 camera filters, got ${CameraFilterCatalog.presets.size}",
            CameraFilterCatalog.presets.size >= 30
        )
        assertTrue(
            "Expected >= 9 doodle animations, got ${DoodleAnimationType.entries.size}",
            DoodleAnimationType.entries.size >= 9
        )
        assertTrue(
            "Expected >= 28 caption styles, got ${SubtitleTemplatePreset.entries.size}",
            SubtitleTemplatePreset.entries.size >= 28
        )
        assertTrue(
            "Expected >= 200 executable motion templates, got ${MotionTemplateCatalog.allTemplates.size}",
            MotionTemplateCatalog.allTemplates.size >= 200
        )
    }
}

package com.kimo

import com.kimo.core.export.BasicMediaExporter
import com.kimo.core.export.DeviceCodecProber
import com.kimo.core.export.DeviceCodecProfile
import com.kimo.core.export.ExportBitrateTier
import com.kimo.core.export.ExportOutputVerifier
import com.kimo.core.export.ExportRenderProfile
import com.kimo.core.export.ExportVideoCodec
import com.kimo.core.model.EditorProject
import com.kimo.core.model.ExportResolution
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class M10ExportPipelineUnitTest {

    @Test
    fun deviceCodecProber_downgradesUnsupportedHevc4kAnd60fpsSafely() {
        val limitedCaps = DeviceCodecProfile(
            supportsH264 = true,
            supportsHevc = false,
            supportsAac = true,
            supports4kH264 = false,
            supports4kHevc = false,
            maxSupportedFps = 30,
            preferredVideoEncoderName = "c2.qti.avc.encoder",
            summaryLabel = "HW H.264 • Up to 1080p 30fps"
        )
        val requested = ExportRenderProfile(
            codec = ExportVideoCodec.HEVC,
            resolution = ExportResolution.UHD_4K,
            fps = 60,
            bitrateTier = ExportBitrateTier.MASTER
        )

        val (resolved, notice) = DeviceCodecProber.resolveSafeProfile(requested, limitedCaps)

        assertEquals(ExportVideoCodec.H264, resolved.codec)
        assertEquals(ExportResolution.FHD_1080P, resolved.resolution)
        assertEquals(30, resolved.fps)
        assertNotNull(notice)
        assertTrue(notice!!.contains("H.264"))
        assertTrue(notice.contains("1080p"))
    }

    @Test
    fun deviceCodecProber_preserves4kHevc60fpsWhenHardwareSupportsIt() {
        val flagshipCaps = DeviceCodecProfile(
            supportsH264 = true,
            supportsHevc = true,
            supportsAac = true,
            supports4kH264 = true,
            supports4kHevc = true,
            maxSupportedFps = 60,
            preferredVideoEncoderName = "c2.qti.hevc.encoder",
            summaryLabel = "HW H.264 & HEVC • Up to 4K 60fps"
        )
        val requested = ExportRenderProfile(
            codec = ExportVideoCodec.HEVC,
            resolution = ExportResolution.UHD_4K,
            fps = 60,
            bitrateTier = ExportBitrateTier.HIGH
        )

        val (resolved, notice) = DeviceCodecProber.resolveSafeProfile(requested, flagshipCaps)

        assertEquals(ExportVideoCodec.HEVC, resolved.codec)
        assertEquals(ExportResolution.UHD_4K, resolved.resolution)
        assertEquals(60, resolved.fps)
        assertNull(notice)
    }

    @Test
    fun deviceCodecProber_bitrateAndEstimatedSizeScaleWithCodecResolutionAndTier() {
        val h264Size = DeviceCodecProber.estimateOutputSizeBytes(
            durationUs = 10_000_000L,
            width = 1080,
            height = 1920,
            fps = 30,
            codec = ExportVideoCodec.H264,
            tier = ExportBitrateTier.HIGH
        )
        val hevcSize = DeviceCodecProber.estimateOutputSizeBytes(
            durationUs = 10_000_000L,
            width = 1080,
            height = 1920,
            fps = 30,
            codec = ExportVideoCodec.HEVC,
            tier = ExportBitrateTier.HIGH
        )
        val masterSize = DeviceCodecProber.estimateOutputSizeBytes(
            durationUs = 10_000_000L,
            width = 1080,
            height = 1920,
            fps = 30,
            codec = ExportVideoCodec.H264,
            tier = ExportBitrateTier.MASTER
        )

        assertTrue("HEVC should estimate smaller size than H.264", hevcSize < h264Size)
        assertTrue("Studio Master should estimate larger size than High", masterSize > h264Size)
        assertTrue("10s 1080p High should be in realistic MB range", h264Size in 5_000_000L..25_000_000L)
    }

    @Test
    fun exportOutputVerifier_validatesMuxedStreamsAndFlagsEmptyContainers() {
        val okReport = ExportOutputVerifier.buildReport(
            fileSizeBytes = 6_400_000L,
            durationMs = 10_050L,
            hasVideoTrack = true,
            hasAudioTrack = true,
            videoWidth = 1080,
            videoHeight = 1920,
            videoMime = "video/avc",
            audioMime = "audio/mp4a-latm",
            audioSampleRateHz = 48_000,
            audioChannelCount = 2,
            expectedDurationMs = 10_000L
        )
        assertTrue(okReport.isValid)
        assertNull(okReport.warningMessage)
        assertTrue(okReport.summaryLine.contains("1080×1920"))
        assertTrue(okReport.summaryLine.contains("H.264 + AAC"))
        assertTrue(okReport.summaryLine.contains("48kHz"))

        val corruptReport = ExportOutputVerifier.buildReport(
            fileSizeBytes = 0L,
            durationMs = 0L,
            hasVideoTrack = false,
            hasAudioTrack = false,
            videoWidth = 0,
            videoHeight = 0,
            videoMime = null,
            audioMime = null,
            audioSampleRateHz = 0,
            audioChannelCount = 0,
            expectedDurationMs = 10_000L
        )
        assertFalse(corruptReport.isValid)
        assertNotNull(corruptReport.warningMessage)
    }

    @Test
    fun basicMediaExporter_resolveExportDimensionsProducesEvenDimensionsForAllTiers() {
        val project = EditorProject(
            id = "p_dim",
            name = "Dim Test",
            width = 1080,
            height = 1920,
            targetResolution = ExportResolution.FHD_1080P
        )
        for (res in ExportResolution.entries) {
            val (w, h) = BasicMediaExporter.resolveExportDimensions(project, res)
            assertEquals("Width must be even for H.264/HEVC", 0, w % 2)
            assertEquals("Height must be even for H.264/HEVC", 0, h % 2)
            assertEquals(res.shortEdgePx, minOf(w, h))
        }
    }

    @Test
    fun deviceCodecProber_respectsCustomVideoBitrateMbpsAndAudioBps() {
        val bps20 = DeviceCodecProber.computeTargetBitrateBps(
            width = 1080,
            height = 1920,
            fps = 30,
            codec = ExportVideoCodec.H264,
            tier = ExportBitrateTier.STANDARD,
            customBitrateMbps = 20f
        )
        assertEquals(20_000_000, bps20)

        val lowSize = DeviceCodecProber.estimateOutputSizeBytes(
            durationUs = 10_000_000L,
            width = 1080,
            height = 1920,
            fps = 30,
            codec = ExportVideoCodec.H264,
            tier = ExportBitrateTier.STANDARD,
            audioBitrateBps = 128_000,
            customBitrateMbps = 4f
        )
        val highSize = DeviceCodecProber.estimateOutputSizeBytes(
            durationUs = 10_000_000L,
            width = 1080,
            height = 1920,
            fps = 30,
            codec = ExportVideoCodec.H264,
            tier = ExportBitrateTier.STANDARD,
            audioBitrateBps = 320_000,
            customBitrateMbps = 24f
        )
        assertTrue("Higher custom Mbps + audio bps must produce larger estimate", highSize > lowSize * 4)
    }
}

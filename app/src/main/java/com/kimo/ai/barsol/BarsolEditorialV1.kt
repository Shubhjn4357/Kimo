package com.kimo.ai.barsol

import com.kimo.ai.inspector.MediaManifest
import com.kimo.ai.inspector.SubjectSafeZone
import com.kimo.core.audio.AudioDuckingEnvelopeEngine
import com.kimo.core.audio.SoundLibraryCatalog
import com.kimo.core.audio.StudioSilenceTrimEngine
import com.kimo.core.model.ColorGradeSpec
import com.kimo.core.model.DepthTypographySpec
import com.kimo.core.model.EasingSpec
import com.kimo.core.model.EasingType
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.Keyframe
import com.kimo.core.model.KeyframeProperty
import com.kimo.core.model.TrackType
import com.kimo.core.rendering.BarsolCardDeckSpec
import com.kimo.core.rendering.BarsolCardItemSpec
import com.kimo.core.rendering.BarsolFontRole
import com.kimo.core.rendering.BarsolKineticTextCardSpec
import com.kimo.core.rendering.BarsolShaderCueSpec
import com.kimo.core.rendering.BarsolShaderType
import com.kimo.core.rendering.BarsolSilhouetteCardSpec
import com.kimo.core.rendering.BarsolSilhouetteTheme
import com.kimo.core.rendering.CurvedCaptionCueSpec
import com.kimo.core.rendering.CurvedCaptionPathMode
import com.kimo.core.timeline.TimelineEngine
import kotlinx.serialization.Serializable
import kotlin.math.abs

@Serializable
data class BarsolEditorialConfig(
    val trimDeadAir: Boolean = true,
    val deadAirMinSilenceMs: Long = 280L,
    val addBehindSubjectDepthWords: Boolean = true,
    val addCurvedCaptions: Boolean = true,
    val addProceduralCardDeck: Boolean = true,
    val addSilhouetteFlipCards: Boolean = true,
    val addShaderTransitions: Boolean = true,
    val addPunchInKeyframes: Boolean = true,
    val addBarsolSfxCues: Boolean = true,
    val applyEditorialColorGrade: Boolean = true,
    val applyMusicDucking: Boolean = true,
    val duckingDb: Float = -10f,
    val punchInMaxScale: Float = 1.24f,
    val intensityMultiplier: Float = 1.0f
)

/**
 * Declarative motion template preset modeling Barsol Media's editorial DNA:
 * - Strict 4-color palette: `#FFFFFF` white, `#C81912` crimson (`#5A0D0A` silhouette crimson),
 *   `#0A0A0A` obsidian, `#EDE8DF` warm cream.
 * - Strict 4-font roles (`BarsolFontRole`): `anton` (`CONDENSED_DISPLAY`), `caveat` (`BRUSH_SCRIPT`),
 *   `montserrat` (`GEOMETRIC_SANS`), `bangers` (`IMPACT_BOLD`).
 * - Tight 1.5–2.5s visual-state changes aligned to speech emphasis & beat peaks.
 */
object BarsolEditorialV1 {

    const val COLOR_WHITE: Long = 0xFFFFFFFFL
    const val COLOR_CRIMSON: Long = 0xFFC81912L
    const val COLOR_SILHOUETTE_CRIMSON: Long = 0xFF5A0D0AL
    const val COLOR_OBSIDIAN: Long = 0xFF0A0A0AL
    const val COLOR_CREAM: Long = 0xFFEDE8DFL

    private val BARSOL_POWER_WORDS = listOf(
        "STEAL", "COPY", "HOOK", "VIRAL", "THINK", "WRONG", "ACTUALLY", "SECRET", "WAIT", "STOP"
    )

    fun applyEditorialPass(
        project: EditorProject,
        manifest: MediaManifest? = null,
        config: BarsolEditorialConfig = BarsolEditorialConfig(),
        waveformsByKey: Map<String, List<Float>> = emptyMap(),
        includeSampledSfxTracks: Boolean = false
    ): EditorProject {
        var working = project

        // 1. Safe subject bounding box from MediaManifest or existing project metadata
        val safeZone = manifest?.subjectBounds ?: working.subjectSafeZone ?: SubjectSafeZone(
            left = 0.24f,
            top = 0.14f,
            right = 0.76f,
            bottom = 0.68f,
            confidence = 0.55f
        )

        // 2. Dead-air silence trims (> 280ms)
        if (config.trimDeadAir) {
            val manifestIntervals = manifest?.silenceIntervals?.mapNotNull { gap ->
                if (gap.durationMs >= config.deadAirMinSilenceMs) {
                    val padUs = 45_000L
                    val startUs = (gap.startMs * 1_000L + padUs).coerceAtLeast(0L)
                    val endUs = (gap.endMs * 1_000L - padUs).coerceAtLeast(startUs)
                    if (endUs - startUs >= 180_000L) {
                        com.kimo.core.audio.SilenceGapInterval(startUs = startUs, endUs = endUs)
                    } else null
                } else null
            }.orEmpty()

            val intervals = if (manifestIntervals.isNotEmpty()) {
                manifestIntervals
            } else {
                StudioSilenceTrimEngine.detectSilenceGaps(
                    project = working,
                    waveformsByKey = waveformsByKey,
                    minSilenceMs = config.deadAirMinSilenceMs.coerceAtLeast(220L)
                ).gaps
            }
            if (intervals.isNotEmpty()) {
                working = StudioSilenceTrimEngine.removeIntervalsRipple(working, intervals)
            }
        }

        val totalUs = TimelineEngine.computeProjectDurationUs(working)
            .coerceAtLeast(manifest?.durationMs?.times(1_000L) ?: 4_000_000L)

        // 3. Punch-in jump keyframes & high-contrast editorial color grade on primary VIDEO clips
        val beatPeaksUs = manifest?.beatPeaksMs
            ?.map { it * 1_000L }
            ?.filter { it in 250_000L..(totalUs - 300_000L) }
            .orEmpty()

        val gradedTracks = working.tracks.map { track ->
            if (track.type != TrackType.VIDEO) return@map track
            track.copy(
                clips = track.clips.mapIndexed { clipIdx, clip ->
                    var nextClip = clip
                    if (config.applyEditorialColorGrade) {
                        nextClip = nextClip.copy(
                            colorGrade = ColorGradeSpec(
                                enabled = true,
                                contrast = 0.24f * config.intensityMultiplier.coerceIn(0.6f, 1.3f),
                                saturation = -0.10f,
                                exposure = 0.04f,
                                temperature = -0.05f,
                                sharpness = 0.22f,
                                vignette = 0.18f
                            )
                        )
                    }
                    if (config.addPunchInKeyframes) {
                        nextClip = addPunchInKeyframes(
                            clip = nextClip,
                            beatPeaksUs = beatPeaksUs,
                            maxScale = config.punchInMaxScale,
                            clipIndex = clipIdx
                        )
                    }
                    nextClip
                }
            )
        }
        working = working.copy(tracks = gradedTracks)

        // 4. Giant behind-subject DepthTypography words (condensed anton in #FFFFFF / #C81912)
        val depthItems = if (config.addBehindSubjectDepthWords) {
            buildBehindSubjectDepthItems(working, manifest, safeZone, totalUs)
        } else {
            working.depthTypographyItems
        }

        // 5. Curved-path captions wrapping below shoulders or orbiting around safe focal zone
        val curvedCaptions = if (config.addCurvedCaptions) {
            buildCurvedCaptions(working, manifest, safeZone, totalUs)
        } else {
            working.barsolCurvedCaptions
        }

        // 6. Procedural 3D fanned card deck + crimson/cream silhouette flip cards + kinetic slam card
        val decks = if (config.addProceduralCardDeck) {
            buildProceduralDecks(safeZone, totalUs)
        } else {
            working.barsolCardDecks
        }
        val silhouetteCards = if (config.addSilhouetteFlipCards && totalUs >= 3_800_000L) {
            buildSilhouetteCards(totalUs)
        } else {
            working.barsolSilhouetteCards
        }
        val kineticCards = if (config.addSilhouetteFlipCards && totalUs >= 2_500_000L) {
            buildKineticCards(totalUs)
        } else {
            working.barsolKineticCards
        }

        // 7. Timed GLES 3.00 Shader Cues (whip pillar, red leak, iris slit, pixelate, ember burn)
        val shaderCues = if (config.addShaderTransitions) {
            buildTimedShaderCues(beatPeaksUs, totalUs, config.intensityMultiplier)
        } else {
            working.barsolShaderCues
        }

        working = working.copy(
            subjectSafeZone = safeZone,
            depthTypographyItems = depthItems,
            depthTypography = depthItems.firstOrNull() ?: working.depthTypography,
            barsolCurvedCaptions = curvedCaptions,
            barsolCardDecks = decks,
            barsolSilhouetteCards = silhouetteCards,
            barsolKineticCards = kineticCards,
            barsolShaderCues = shaderCues
        )

        // 8. Synced Barsol SFX cues (optional pre-rendered synth WAV cues on SFX track)
        if (config.addBarsolSfxCues && includeSampledSfxTracks && shaderCues.isNotEmpty()) {
            val catalog = SoundLibraryCatalog.builtInSounds
            shaderCues.take(4).forEachIndexed { idx, cue ->
                val soundId = when (cue.shaderType) {
                    BarsolShaderType.WHIP_PAN_PILLAR_WIPE -> "snd_barsol_whoosh_whip"
                    BarsolShaderType.ANAMORPHIC_RED_LIGHT_LEAK -> "snd_barsol_film_burn"
                    BarsolShaderType.IRIS_SLIT_SPLIT -> "snd_barsol_sub_slam"
                    BarsolShaderType.PIXELATE_REVEAL -> "snd_barsol_glitch_snap"
                    BarsolShaderType.EMBER_BURN_DISSOLVE -> "snd_barsol_fire_crackle"
                }
                val item = catalog.firstOrNull { it.id == soundId }
                if (item != null && idx < 3) {
                    working = SoundLibraryCatalog.attachSoundToProject(
                        project = working,
                        item = item,
                        startUs = cue.startUs
                    )
                }
            }
        }

        // 9. Speech-aware BGM ducking (-10dB during speech spans)
        if (config.applyMusicDucking) {
            val targetMusicTracks = working.tracks.filter { it.type == TrackType.MUSIC || it.type == TrackType.AUDIO }
            if (targetMusicTracks.isNotEmpty()) {
                val updatedMusicTracks = working.tracks.map { track ->
                    if (track.type != TrackType.MUSIC) return@map track
                    track.copy(
                        clips = track.clips.map { musicClip ->
                            val speechSpans = AudioDuckingEnvelopeEngine.detectSpeechIntervalsUs(
                                project = working,
                                targetClipId = musicClip.id,
                                waveformsByKey = waveformsByKey
                            )
                            val duckKfs = AudioDuckingEnvelopeEngine.generateDuckingVolumeKeyframes(
                                targetClip = musicClip,
                                speechIntervals = speechSpans,
                                duckDepthDb = config.duckingDb.coerceIn(-20f, -4f)
                            )
                            if (duckKfs.isEmpty()) musicClip else {
                                val nonVolKfs = musicClip.keyframes.filterNot { it.property == KeyframeProperty.VOLUME }
                                musicClip.copy(keyframes = nonVolKfs + duckKfs)
                            }
                        }
                    )
                }
                working = working.copy(tracks = updatedMusicTracks)
            }
        }

        return working.copy(durationUs = TimelineEngine.computeProjectDurationUs(working))
    }

    private fun addPunchInKeyframes(
        clip: EditorClip,
        beatPeaksUs: List<Long>,
        maxScale: Float,
        clipIndex: Int
    ): EditorClip {
        val clipDur = TimelineEngine.clipDurationUs(clip).coerceAtLeast(300_000L)
        if (clipDur < 900_000L) return clip
        val clipEndUs = clip.timelineStartUs + clipDur
        val localBeat = beatPeaksUs.firstOrNull { peak ->
            peak > clip.timelineStartUs + 350_000L && peak < clipEndUs - 250_000L
        }?.let { it - clip.timelineStartUs } ?: (clipDur / 2L)

        val punch1 = if (clipIndex % 2 == 0) 1.12f else maxScale.coerceIn(1.10f, 1.32f)
        val nonScaleKfs = clip.keyframes.filterNot {
            it.property == KeyframeProperty.SCALE_X || it.property == KeyframeProperty.SCALE_Y
        }
        val easing = EasingSpec(type = EasingType.EASE_OUT)
        val added = listOf(
            Keyframe("bar_sx_${clip.id}_0", 0L, KeyframeProperty.SCALE_X, 1.0f, easing),
            Keyframe("bar_sy_${clip.id}_0", 0L, KeyframeProperty.SCALE_Y, 1.0f, easing),
            Keyframe("bar_sx_${clip.id}_1", localBeat, KeyframeProperty.SCALE_X, punch1, easing),
            Keyframe("bar_sy_${clip.id}_1", localBeat, KeyframeProperty.SCALE_Y, punch1, easing)
        )
        return clip.copy(keyframes = nonScaleKfs + added)
    }

    private fun buildBehindSubjectDepthItems(
        project: EditorProject,
        manifest: MediaManifest?,
        safeZone: SubjectSafeZone,
        totalUs: Long
    ): List<DepthTypographySpec> {
        val wordsFromManifest = manifest?.wordTimestamps
            ?.filter { it.isEmphasized || it.word.uppercase() in BARSOL_POWER_WORDS }
            ?.take(4)
            .orEmpty()

        val verticalY = safeZone.recommendedBehindHeadlineY()
        if (wordsFromManifest.isNotEmpty()) {
            return wordsFromManifest.mapIndexed { idx, tok ->
                val startUs = (tok.startMs * 1_000L).coerceIn(0L, (totalUs - 900_000L).coerceAtLeast(0L))
                val endUs = (startUs + 1_450_000L).coerceAtMost(totalUs)
                val isCrimson = idx % 2 == 1
                DepthTypographySpec(
                    id = "barsol_depth_$idx",
                    enabled = true,
                    headline = tok.word.uppercase().take(12),
                    startUs = startUs,
                    endUs = endUs,
                    fontId = BarsolFontRole.CONDENSED_DISPLAY.fontId,
                    primaryColorHex = if (isCrimson) COLOR_CRIMSON else COLOR_WHITE,
                    accentColorHex = COLOR_OBSIDIAN,
                    verticalBias = verticalY,
                    horizontalBias = 0.50f,
                    scaleFactor = 1.24f,
                    cutoutOcclusionEnabled = true
                )
            }
        }

        val fallbackWords = project.subtitles.take(3).mapIndexed { idx, sub ->
            val picked = sub.originalText.split(Regex("\\s+")).maxByOrNull { it.length } ?: "STEAL"
            DepthTypographySpec(
                id = "barsol_depth_sub_$idx",
                enabled = true,
                headline = picked.uppercase().take(12),
                startUs = sub.startUs.coerceAtLeast(0L),
                endUs = (sub.endUs).coerceAtMost(totalUs).coerceAtLeast(sub.startUs + 900_000L),
                fontId = BarsolFontRole.CONDENSED_DISPLAY.fontId,
                primaryColorHex = if (idx % 2 == 1) COLOR_CRIMSON else COLOR_WHITE,
                accentColorHex = COLOR_OBSIDIAN,
                verticalBias = verticalY,
                horizontalBias = 0.50f,
                scaleFactor = 1.24f,
                cutoutOcclusionEnabled = true
            )
        }
        if (fallbackWords.isNotEmpty()) return fallbackWords

        val beatDur = minOf(totalUs, 1_500_000L)
        return listOf(
            DepthTypographySpec(
                id = "barsol_depth_hero",
                enabled = true,
                headline = "STEAL",
                startUs = 0L,
                endUs = beatDur,
                fontId = BarsolFontRole.CONDENSED_DISPLAY.fontId,
                primaryColorHex = COLOR_WHITE,
                accentColorHex = COLOR_CRIMSON,
                verticalBias = verticalY,
                horizontalBias = 0.50f,
                scaleFactor = 1.26f,
                cutoutOcclusionEnabled = true
            )
        )
    }

    private fun buildCurvedCaptions(
        project: EditorProject,
        manifest: MediaManifest?,
        safeZone: SubjectSafeZone,
        totalUs: Long
    ): List<CurvedCaptionCueSpec> {
        val tokens = manifest?.wordTimestamps.orEmpty()
        if (tokens.isNotEmpty()) {
            // Group tokens into 3–5 word editorial beats (1.5–2.2s chunks)
            val cues = mutableListOf<CurvedCaptionCueSpec>()
            var i = 0
            var cueIdx = 0
            while (i < tokens.size && cueIdx < 6) {
                val slice = tokens.subList(i, minOf(tokens.size, i + 4))
                val startUs = (slice.first().startMs * 1_000L).coerceAtLeast(0L)
                val endUs = maxOf(slice.last().endMs * 1_000L, startUs + 1_300_000L).coerceAtMost(totalUs)
                val emp = slice.firstOrNull { it.isEmphasized }?.word
                    ?: slice.maxByOrNull { it.word.length }?.word.orEmpty()
                val mode = if (cueIdx % 3 == 2) CurvedCaptionPathMode.ORBIT_ELLIPSE else CurvedCaptionPathMode.ARC_BELOW_SHOULDERS
                cues += CurvedCaptionCueSpec(
                    id = "barsol_curved_$cueIdx",
                    text = slice.joinToString(" ") { it.word },
                    emphasizedWord = emp,
                    startUs = startUs,
                    endUs = endUs,
                    pathMode = mode,
                    centerX = 0.50f,
                    centerY = if (mode == CurvedCaptionPathMode.ARC_BELOW_SHOULDERS) {
                        maxOf(0.76f, (safeZone.bottom + 0.12f)).coerceIn(0.68f, 0.86f)
                    } else 0.52f,
                    radiusNorm = if (mode == CurvedCaptionPathMode.ORBIT_ELLIPSE) 0.40f else 0.36f,
                    fontRole = BarsolFontRole.GEOMETRIC_SANS,
                    accentFontRole = BarsolFontRole.BRUSH_SCRIPT,
                    textColorHex = COLOR_WHITE,
                    accentColorHex = COLOR_CRIMSON
                )
                i += 4
                cueIdx++
            }
            if (cues.isNotEmpty()) return cues
        }

        val subs = project.subtitles.take(5)
        if (subs.isNotEmpty()) {
            return subs.mapIndexed { idx, sub ->
                val words = sub.originalText.split(Regex("\\s+")).filter { it.isNotBlank() }
                val emp = words.maxByOrNull { it.length }.orEmpty()
                CurvedCaptionCueSpec(
                    id = "barsol_curved_sub_$idx",
                    text = sub.originalText,
                    emphasizedWord = emp,
                    startUs = sub.startUs,
                    endUs = sub.endUs.coerceAtLeast(sub.startUs + 900_000L).coerceAtMost(totalUs),
                    pathMode = if (idx % 3 == 2) CurvedCaptionPathMode.ORBIT_ELLIPSE else CurvedCaptionPathMode.ARC_BELOW_SHOULDERS,
                    centerX = 0.50f,
                    centerY = maxOf(0.76f, (safeZone.bottom + 0.12f)).coerceIn(0.68f, 0.86f),
                    textColorHex = COLOR_WHITE,
                    accentColorHex = COLOR_CRIMSON
                )
            }
        }

        return listOf(
            CurvedCaptionCueSpec(
                id = "barsol_curved_default",
                text = "Steal our transitions",
                emphasizedWord = "transitions",
                startUs = 0L,
                endUs = minOf(totalUs, 2_200_000L),
                pathMode = CurvedCaptionPathMode.ARC_BELOW_SHOULDERS,
                centerX = 0.50f,
                centerY = maxOf(0.76f, (safeZone.bottom + 0.12f)).coerceIn(0.68f, 0.86f),
                textColorHex = COLOR_WHITE,
                accentColorHex = COLOR_CRIMSON
            )
        )
    }

    private fun buildProceduralDecks(safeZone: SubjectSafeZone, totalUs: Long): List<BarsolCardDeckSpec> {
        val anchorX = if (safeZone.left > 0.28f) 0.24f else 0.78f
        val startUs = minOf((totalUs * 0.28f).toLong(), (totalUs - 1_600_000L).coerceAtLeast(400_000L))
        val endUs = (startUs + 1_600_000L).coerceAtMost(totalUs)
        if (endUs <= startUs + 400_000L) return emptyList()
        return listOf(
            BarsolCardDeckSpec(
                id = "barsol_deck_main",
                cards = listOf(
                    BarsolCardItemSpec("HOOK", "1.4s", "PACING"),
                    BarsolCardItemSpec("RETENTION", "+88%", "SCORE"),
                    BarsolCardItemSpec("FOLLOWERS", "3.2x", "GROWTH")
                ),
                startUs = startUs,
                endUs = endUs,
                anchorX = anchorX,
                anchorY = 0.36f,
                fanSpreadDeg = 32f
            )
        )
    }

    private fun buildSilhouetteCards(totalUs: Long): List<BarsolSilhouetteCardSpec> {
        val firstStart = (totalUs * 0.52f).toLong()
        val midPoint = firstStart + 850_000L
        val secondEnd = (midPoint + 850_000L).coerceAtMost(totalUs)
        if (secondEnd <= midPoint + 300_000L) return emptyList()
        return listOf(
            BarsolSilhouetteCardSpec(
                id = "barsol_sil_crimson",
                kicker = "EVERY HOOK WE WRITE",
                headline = "DOES ONE",
                accentWord = "THING.",
                theme = BarsolSilhouetteTheme.CRIMSON_BG_BLACK_SUBJECT,
                startUs = firstStart,
                endUs = midPoint - 20_000L,
                useCutoutSilhouette = true
            ),
            BarsolSilhouetteCardSpec(
                id = "barsol_sil_cream",
                kicker = "STOP SCROLLING",
                headline = "THINK",
                accentWord = "TWICE.",
                theme = BarsolSilhouetteTheme.CREAM_BG_BLACK_SUBJECT,
                startUs = midPoint,
                endUs = secondEnd,
                useCutoutSilhouette = true
            )
        )
    }

    private fun buildKineticCards(totalUs: Long): List<BarsolKineticTextCardSpec> {
        val start = minOf(1_750_000L, (totalUs * 0.16f).toLong())
        val end = (start + 950_000L).coerceAtMost(totalUs)
        if (end <= start + 350_000L) return emptyList()
        return listOf(
            BarsolKineticTextCardSpec(
                id = "barsol_kin_wont_work",
                topWord = "IT",
                middleWord = "WON'T",
                bottomWord = "WORK.",
                startUs = start,
                endUs = end,
                backgroundColorHex = COLOR_OBSIDIAN,
                middleAccentColorHex = COLOR_CRIMSON,
                textColorHex = COLOR_WHITE
            )
        )
    }

    private fun buildTimedShaderCues(
        beatPeaksUs: List<Long>,
        totalUs: Long,
        intensityMul: Float
    ): List<BarsolShaderCueSpec> {
        val cues = mutableListOf<BarsolShaderCueSpec>()
        val mul = intensityMul.coerceIn(0.4f, 1.4f)

        val cut1 = beatPeaksUs.firstOrNull { it in 750_000L..(totalUs - 500_000L) }
            ?: minOf(1_250_000L, (totalUs * 0.18f).toLong())
        if (cut1 + 260_000L <= totalUs) {
            cues += BarsolShaderCueSpec(
                id = "barsol_sh_whip_1",
                shaderType = BarsolShaderType.WHIP_PAN_PILLAR_WIPE,
                startUs = cut1,
                endUs = cut1 + 260_000L,
                intensity = mul
            )
        }

        val cut2 = beatPeaksUs.firstOrNull { abs(it - (totalUs * 0.40f).toLong()) < 1_000_000L && it > cut1 + 600_000L }
            ?: (totalUs * 0.40f).toLong()
        if (cut2 + 320_000L <= totalUs && cut2 > cut1 + 450_000L) {
            cues += BarsolShaderCueSpec(
                id = "barsol_sh_leak_2",
                shaderType = BarsolShaderType.ANAMORPHIC_RED_LIGHT_LEAK,
                startUs = cut2,
                endUs = cut2 + 320_000L,
                intensity = mul
            )
        }

        val cut3 = (totalUs * 0.68f).toLong()
        if (cut3 + 380_000L <= totalUs && cut3 > cut2 + 500_000L) {
            cues += BarsolShaderCueSpec(
                id = "barsol_sh_ember_3",
                shaderType = BarsolShaderType.EMBER_BURN_DISSOLVE,
                startUs = cut3,
                endUs = cut3 + 380_000L,
                intensity = mul
            )
        }

        return cues
    }
}

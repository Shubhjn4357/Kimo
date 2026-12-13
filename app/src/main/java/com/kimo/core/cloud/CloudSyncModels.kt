package com.kimo.core.cloud

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import com.kimo.core.database.CreatorIdeaEntity
import com.kimo.core.model.AspectRatioPreset
import com.kimo.core.model.BrandKitSpec
import com.kimo.core.model.DepthRevealAnimation
import com.kimo.core.model.DepthTypographySpec
import com.kimo.core.model.EditorProject
import com.kimo.core.model.MotionTemplatePreset
import com.kimo.core.model.SubtitleStyleSpec
import com.kimo.core.storage.SavedCustomTemplate

@Keep
@IgnoreExtraProperties
data class CloudCustomTemplate(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val category: String = "Custom",
    val headline: String = "",
    val kicker: String = "",
    val fontId: String = "bebas_neue",
    val revealAnimation: String = DepthRevealAnimation.RISE_BEHIND.name,
    val gradientStyleId: String = "solid",
    val primaryColorHex: Long = 0xFFFFFFFFL,
    val accentColorHex: Long = 0xFF38BDF8L,
    val glowEnabled: Boolean = false,
    val subtitleTemplateId: String = "hormozi",
    val motionPresetId: String = "KEN_BURNS",
    val aspectRatio: String = AspectRatioPreset.PORTRAIT_9_16.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(ownerUid: String): Map<String, Any> = mapOf(
        "userId" to ownerUid,
        "name" to name.trim().ifBlank { "Custom Template" }.take(120),
        "category" to category.trim().ifBlank { "Custom" }.take(60),
        "headline" to headline.take(160),
        "kicker" to kicker.take(100),
        "fontId" to fontId.trim().ifBlank { "bebas_neue" }.take(60),
        "revealAnimation" to revealAnimation.trim().ifBlank { DepthRevealAnimation.RISE_BEHIND.name }.take(60),
        "gradientStyleId" to gradientStyleId.trim().ifBlank { "solid" }.take(60),
        "primaryColorHex" to primaryColorHex,
        "accentColorHex" to accentColorHex,
        "glowEnabled" to glowEnabled,
        "subtitleTemplateId" to subtitleTemplateId.take(60),
        "motionPresetId" to motionPresetId.take(60),
        "aspectRatio" to safeAspectEnumName(aspectRatio),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun toUpdateMap(): Map<String, Any> = mapOf(
        "name" to name.trim().ifBlank { "Custom Template" }.take(120),
        "category" to category.trim().ifBlank { "Custom" }.take(60),
        "headline" to headline.take(160),
        "kicker" to kicker.take(100),
        "fontId" to fontId.trim().ifBlank { "bebas_neue" }.take(60),
        "revealAnimation" to revealAnimation.trim().ifBlank { DepthRevealAnimation.RISE_BEHIND.name }.take(60),
        "gradientStyleId" to gradientStyleId.trim().ifBlank { "solid" }.take(60),
        "primaryColorHex" to primaryColorHex,
        "accentColorHex" to accentColorHex,
        "glowEnabled" to glowEnabled,
        "subtitleTemplateId" to subtitleTemplateId.take(60),
        "motionPresetId" to motionPresetId.take(60),
        "aspectRatio" to safeAspectEnumName(aspectRatio),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun toSavedCustomTemplate(): SavedCustomTemplate {
        val aspect = runCatching { AspectRatioPreset.valueOf(aspectRatio) }
            .getOrDefault(AspectRatioPreset.PORTRAIT_9_16)
        val reveal = runCatching { DepthRevealAnimation.valueOf(revealAnimation) }
            .getOrDefault(DepthRevealAnimation.RISE_BEHIND)
        val docId = id.ifBlank { "custom_synced_${name.hashCode().toUInt()}" }
        return SavedCustomTemplate(
            preset = MotionTemplatePreset(
                id = docId,
                name = name.ifBlank { "Synced Template" },
                category = category.ifBlank { "Custom" },
                description = "Synced from Kimo Cloud",
                defaultAspect = aspect,
                defaultDurationSec = 15,
                tags = listOf("Custom", "Cloud"),
                motionPresetId = motionPresetId.ifBlank { "KEN_BURNS" },
                subtitleTemplateId = subtitleTemplateId.ifBlank { "hormozi" },
                accentHex = accentColorHex,
                secondaryHex = primaryColorHex,
                headlineSample = headline.ifBlank { name.uppercase() },
                captionSample = kicker.ifBlank { "Synced creator look" }
            ),
            depthTypography = DepthTypographySpec(
                enabled = headline.isNotBlank(),
                headline = headline,
                kicker = kicker,
                fontId = fontId.ifBlank { "bebas_neue" },
                revealAnimation = reveal,
                gradientStyleId = gradientStyleId.ifBlank { "solid" },
                primaryColorHex = primaryColorHex,
                accentColorHex = accentColorHex,
                glowEnabled = glowEnabled
            ),
            subtitleStyle = SubtitleStyleSpec(templateId = subtitleTemplateId.ifBlank { "hormozi" }),
            createdAtMs = (updatedAt ?: createdAt)?.toDate()?.time ?: System.currentTimeMillis()
        )
    }

    companion object {
        fun fromLocal(local: SavedCustomTemplate, ownerUid: String): CloudCustomTemplate =
            CloudCustomTemplate(
                id = sanitizeFirestoreDocId(local.preset.id, fallbackPrefix = "tpl"),
                userId = ownerUid,
                name = local.preset.name.take(120),
                category = local.preset.category.take(60),
                headline = local.depthTypography.headline.ifBlank { local.preset.headlineSample }.take(160),
                kicker = local.depthTypography.kicker.take(100),
                fontId = local.depthTypography.fontId.take(60),
                revealAnimation = local.depthTypography.revealAnimation.name,
                gradientStyleId = local.depthTypography.gradientStyleId.take(60),
                primaryColorHex = local.depthTypography.primaryColorHex,
                accentColorHex = local.depthTypography.accentColorHex,
                glowEnabled = local.depthTypography.glowEnabled,
                subtitleTemplateId = (local.subtitleStyle?.templateId ?: local.preset.subtitleTemplateId).take(60),
                motionPresetId = local.preset.motionPresetId.take(60),
                aspectRatio = local.preset.defaultAspect.name
            )
    }
}

@Keep
@IgnoreExtraProperties
data class CloudBrandKit(
    @DocumentId val id: String = "",
    val userId: String = "",
    val brandName: String = "Kimo Creator",
    val tagline: String = "",
    val fontKey: String = "space_grotesk",
    val primaryColorHex: Long = 0xFFBCE3FAL,
    val accentColorHex: Long = 0xFFA8F0D8L,
    val watermarkPosition: String = "TOP_RIGHT",
    val watermarkOpacity: Double = 0.85,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(ownerUid: String): Map<String, Any> = mapOf(
        "userId" to ownerUid,
        "brandName" to brandName.trim().ifBlank { "Kimo Creator" }.take(120),
        "tagline" to tagline.take(200),
        "fontKey" to fontKey.trim().ifBlank { "space_grotesk" }.take(60),
        "primaryColorHex" to primaryColorHex,
        "accentColorHex" to accentColorHex,
        "watermarkPosition" to watermarkPosition.trim().ifBlank { "TOP_RIGHT" }.take(40),
        "watermarkOpacity" to watermarkOpacity.coerceIn(0.0, 1.0),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun toUpdateMap(): Map<String, Any> = mapOf(
        "brandName" to brandName.trim().ifBlank { "Kimo Creator" }.take(120),
        "tagline" to tagline.take(200),
        "fontKey" to fontKey.trim().ifBlank { "space_grotesk" }.take(60),
        "primaryColorHex" to primaryColorHex,
        "accentColorHex" to accentColorHex,
        "watermarkPosition" to watermarkPosition.trim().ifBlank { "TOP_RIGHT" }.take(40),
        "watermarkOpacity" to watermarkOpacity.coerceIn(0.0, 1.0),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun toLocal(existingLogoAssetId: String? = null): BrandKitSpec = BrandKitSpec(
        id = id.ifBlank { "default_brand" },
        brandName = brandName.ifBlank { "Kimo Creator" },
        primaryColorHex = primaryColorHex,
        secondaryColorHex = accentColorHex,
        fontKey = fontKey.ifBlank { "space_grotesk" },
        logoAssetId = existingLogoAssetId,
        watermarkOpacity = watermarkOpacity.toFloat().coerceIn(0f, 1f)
    )

    companion object {
        fun fromLocal(spec: BrandKitSpec, ownerUid: String): CloudBrandKit = CloudBrandKit(
            id = sanitizeFirestoreDocId(spec.id, fallbackPrefix = "brand"),
            userId = ownerUid,
            brandName = spec.brandName.take(120),
            tagline = "",
            fontKey = spec.fontKey.take(60),
            primaryColorHex = spec.primaryColorHex,
            accentColorHex = spec.secondaryColorHex,
            watermarkPosition = "TOP_RIGHT",
            watermarkOpacity = spec.watermarkOpacity.toDouble().coerceIn(0.0, 1.0)
        )
    }
}

@Keep
@IgnoreExtraProperties
data class CloudCreatorNote(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val body: String = "",
    val tag: String = "General",
    val pinned: Boolean = false,
    val colorHex: Long = 0xFFC5B9FFL,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(ownerUid: String): Map<String, Any> = mapOf(
        "userId" to ownerUid,
        "title" to title.take(200),
        "body" to body.take(10000),
        "tag" to tag.take(60),
        "pinned" to pinned,
        "colorHex" to colorHex,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun toUpdateMap(): Map<String, Any> = mapOf(
        "title" to title.take(200),
        "body" to body.take(10000),
        "tag" to tag.take(60),
        "pinned" to pinned,
        "colorHex" to colorHex,
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun toEntity(): CreatorIdeaEntity = CreatorIdeaEntity(
        id = id.ifBlank { "note_${System.currentTimeMillis()}" },
        title = title,
        body = body,
        kind = "IDEA",
        isFavorite = false,
        linkedAssetPath = null,
        stickyColorHex = colorHex,
        collectionName = tag.ifBlank { "General" },
        stickyOverlayNote = "",
        isPinned = pinned,
        updatedAtMs = (updatedAt ?: createdAt)?.toDate()?.time ?: System.currentTimeMillis()
    )

    companion object {
        fun fromEntity(entity: CreatorIdeaEntity, ownerUid: String): CloudCreatorNote = CloudCreatorNote(
            id = sanitizeFirestoreDocId(entity.id, fallbackPrefix = "note"),
            userId = ownerUid,
            title = entity.title.take(200),
            body = entity.body.take(10000),
            tag = entity.collectionName.ifBlank { "General" }.take(60),
            pinned = entity.isPinned,
            colorHex = entity.stickyColorHex
        )
    }
}

@Keep
@IgnoreExtraProperties
data class CloudProjectSummary(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "Untitled Edit",
    val aspectRatio: String = AspectRatioPreset.PORTRAIT_9_16.name,
    val durationMs: Long = 0L,
    val clipCount: Long = 0L,
    val subtitleCount: Long = 0L,
    val coverHeadline: String = "",
    val depthHeadline: String = "",
    val depthFontId: String = "bebas_neue",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(ownerUid: String): Map<String, Any> = mapOf(
        "userId" to ownerUid,
        "name" to name.trim().ifBlank { "Untitled Edit" }.take(160),
        "aspectRatio" to safeAspectEnumName(aspectRatio),
        "durationMs" to durationMs.coerceAtLeast(0L),
        "clipCount" to clipCount.coerceIn(0L, 1000L),
        "subtitleCount" to subtitleCount.coerceIn(0L, 5000L),
        "coverHeadline" to coverHeadline.take(160),
        "depthHeadline" to depthHeadline.take(160),
        "depthFontId" to depthFontId.take(60),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun toUpdateMap(): Map<String, Any> = mapOf(
        "name" to name.trim().ifBlank { "Untitled Edit" }.take(160),
        "aspectRatio" to safeAspectEnumName(aspectRatio),
        "durationMs" to durationMs.coerceAtLeast(0L),
        "clipCount" to clipCount.coerceIn(0L, 1000L),
        "subtitleCount" to subtitleCount.coerceIn(0L, 5000L),
        "coverHeadline" to coverHeadline.take(160),
        "depthHeadline" to depthHeadline.take(160),
        "depthFontId" to depthFontId.take(60),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    companion object {
        fun fromProject(project: EditorProject, ownerUid: String): CloudProjectSummary =
            CloudProjectSummary(
                id = sanitizeFirestoreDocId(project.id, fallbackPrefix = "proj"),
                userId = ownerUid,
                name = project.name.ifBlank { "Untitled Edit" }.take(160),
                aspectRatio = project.aspectRatio.name,
                durationMs = (project.durationUs / 1000L).coerceAtLeast(0L),
                clipCount = project.tracks.sumOf { it.clips.size }.toLong().coerceIn(0L, 1000L),
                subtitleCount = project.subtitles.size.toLong().coerceIn(0L, 5000L),
                coverHeadline = project.coverTitle.take(160),
                depthHeadline = project.depthTypography.headline.take(160),
                depthFontId = project.depthTypography.fontId.take(60)
            )
    }
}

@Keep
@IgnoreExtraProperties
data class CloudProjectBackup(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "Untitled Edit",
    val aspectRatio: String = AspectRatioPreset.PORTRAIT_9_16.name,
    val durationMs: Long = 0L,
    val clipCount: Long = 0L,
    val projectJson: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(ownerUid: String): Map<String, Any> = mapOf(
        "userId" to ownerUid,
        "name" to name.trim().ifBlank { "Untitled Edit" }.take(160),
        "aspectRatio" to safeAspectEnumName(aspectRatio),
        "durationMs" to durationMs.coerceAtLeast(0L),
        "clipCount" to clipCount.coerceIn(0L, 1000L),
        "projectJson" to projectJson,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun toUpdateMap(): Map<String, Any> = mapOf(
        "name" to name.trim().ifBlank { "Untitled Edit" }.take(160),
        "aspectRatio" to safeAspectEnumName(aspectRatio),
        "durationMs" to durationMs.coerceAtLeast(0L),
        "clipCount" to clipCount.coerceIn(0L, 1000L),
        "projectJson" to projectJson,
        "updatedAt" to FieldValue.serverTimestamp()
    )

    companion object {
        const val MAX_PROJECT_BACKUP_JSON_LEN = 750_000

        fun fromProject(
            project: EditorProject,
            compactJson: String,
            ownerUid: String
        ): CloudProjectBackup? {
            if (compactJson.length < 2 || compactJson.length > MAX_PROJECT_BACKUP_JSON_LEN) {
                return null
            }
            return CloudProjectBackup(
                id = sanitizeFirestoreDocId(project.id, fallbackPrefix = "proj"),
                userId = ownerUid,
                name = project.name.ifBlank { "Untitled Edit" }.take(160),
                aspectRatio = project.aspectRatio.name,
                durationMs = (project.durationUs / 1000L).coerceAtLeast(0L),
                clipCount = project.tracks.sumOf { it.clips.size }.toLong().coerceIn(0L, 1000L),
                projectJson = compactJson
            )
        }
    }
}

fun sanitizeFirestoreDocId(raw: String, fallbackPrefix: String = "doc"): String {
    val cleaned = raw.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(120)
    return if (cleaned.isNotBlank()) cleaned else "${fallbackPrefix}_${System.currentTimeMillis()}"
}

private fun safeAspectEnumName(raw: String): String = when (raw) {
    AspectRatioPreset.PORTRAIT_9_16.name,
    AspectRatioPreset.SOCIAL_4_5.name,
    AspectRatioPreset.SQUARE_1_1.name,
    AspectRatioPreset.LANDSCAPE_16_9.name -> raw
    else -> AspectRatioPreset.PORTRAIT_9_16.name
}

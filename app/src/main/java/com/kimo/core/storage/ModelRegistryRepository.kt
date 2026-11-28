package com.kimo.core.storage

import com.kimo.core.database.ModelRegistryDao
import com.kimo.core.database.ModelRegistryEntity
import com.kimo.core.model.AspectRatioPreset
import com.kimo.core.model.LocalModelSpec
import com.kimo.core.model.ModelCategory
import com.kimo.core.model.ModelInstallStatus
import com.kimo.core.model.MotionTemplatePreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

class ModelRegistryRepository(
    private val modelRegistryDao: ModelRegistryDao
) {
    val catalog: List<LocalModelSpec> = listOf(
        LocalModelSpec(
            id = "mirage_v1",
            name = "Mirage Vision & Segmentation",
            provider = "Cactus Compute",
            category = ModelCategory.VISION,
            version = "1.0",
            approxSizeMb = 21.6,
            downloadUrl = "https://huggingface.co/Cactus-Compute/mirage/resolve/main/mirage.cact",
            expectedSha256 = null, // Verified by pinned Hub revision & exact artifact check in M5
            languages = listOf("en", "multi"),
            licenseName = "Apache-2.0",
            description = "On-device subject detection, bounding boxes, OCR, and foreground/background masks for subject-aware motion.",
            isRecommendedStarter = true
        ),
        LocalModelSpec(
            id = "shruti_hi_en",
            name = "Shruti Hindi + English + Hinglish",
            provider = "Udgam Labs",
            category = ModelCategory.SPEECH_TO_TEXT,
            version = "1.0",
            approxSizeMb = 29.5,
            downloadUrl = "https://huggingface.co/udgamlabs/Shruti/resolve/main/shruti.cact",
            expectedSha256 = "b189e954aaed4a9fd41acbad3ac05e486381e96325b22a4c695b9ea5153d7065",
            languages = listOf("hi", "en", "hi-Latn"),
            licenseName = "Apache-2.0",
            description = "Offline speech-to-text tuned for Hindi, Indian English, and Hinglish subtitles.",
            isRecommendedStarter = true
        ),
        LocalModelSpec(
            id = "shruti_mr",
            name = "Shruti Marathi + English",
            provider = "Udgam Labs",
            category = ModelCategory.SPEECH_TO_TEXT,
            version = "1.0",
            approxSizeMb = 29.6,
            downloadUrl = "https://huggingface.co/udgamlabs/shruti-marathi/resolve/main/shruti-marathi.cact",
            expectedSha256 = "f51a92944cc25515e703518cfef5ec9c52bf0db4cf91741530ebdded1df5bb05",
            languages = listOf("mr", "en"),
            licenseName = "Apache-2.0",
            description = "On-demand Marathi & English offline ASR pack."
        ),
        LocalModelSpec(
            id = "shruti_ta",
            name = "Shruti Tamil + English",
            provider = "Udgam Labs",
            category = ModelCategory.SPEECH_TO_TEXT,
            version = "1.0",
            approxSizeMb = 29.6,
            downloadUrl = "https://huggingface.co/udgamlabs/shruti-tamil/resolve/main/shruti-tamil.cact",
            expectedSha256 = "8202f454350fb9ca2d2115ef5e81332c99de93b7c2f7c06fc9d2457995a4dec8",
            languages = listOf("ta", "en"),
            licenseName = "Apache-2.0",
            description = "On-demand Tamil & English offline ASR pack."
        ),
        LocalModelSpec(
            id = "shruti_bn",
            name = "Shruti Bengali + English",
            provider = "Udgam Labs",
            category = ModelCategory.SPEECH_TO_TEXT,
            version = "1.0",
            approxSizeMb = 29.6,
            downloadUrl = "https://huggingface.co/udgamlabs/shruti-bengali/resolve/main/shruti-bengali.cact",
            expectedSha256 = "0a423c25f534e2099b43bc4e826018978c44a9f523cea19125686883a2a7c572",
            languages = listOf("bn", "en"),
            licenseName = "Apache-2.0",
            description = "On-demand Bengali & English offline ASR pack."
        ),
        LocalModelSpec(
            id = "opus_mt_en_hi",
            name = "OPUS-MT English ↔ Hindi Pack",
            provider = "Helsinki-NLP / Local NMT",
            category = ModelCategory.TRANSLATION,
            version = "1.0-int8",
            approxSizeMb = 48.0,
            downloadUrl = "https://huggingface.co/Helsinki-NLP/opus-mt-en-hi",
            expectedSha256 = null,
            languages = listOf("en", "hi"),
            licenseName = "CC-BY-4.0 / MIT",
            description = "Compact offline bilingual subtitle translation pack preserving cue timings.",
            isRecommendedStarter = true
        ),
        LocalModelSpec(
            id = "android_offline_tts",
            name = "System Offline Voice Synthesis",
            provider = "Android TextToSpeech",
            category = ModelCategory.TEXT_TO_SPEECH,
            version = "System",
            approxSizeMb = 0.0,
            downloadUrl = "system://tts",
            expectedSha256 = null,
            languages = listOf("en", "hi"),
            licenseName = "Android Platform",
            description = "Uses installed offline system voices for private voiceover generation."
        )
    )

    val templatePresets: List<MotionTemplatePreset> = listOf(
        MotionTemplatePreset(
            id = "preset_brand_reveal",
            name = "Kimo Brand Reveal",
            category = "Brand",
            description = "Spring-eased logo push-in with clean lower-third title card and subtle bloom.",
            defaultAspect = AspectRatioPreset.PORTRAIT_9_16,
            defaultDurationSec = 8,
            tags = listOf("Spring", "Brand Kit", "Lower Third")
        ),
        MotionTemplatePreset(
            id = "preset_ken_burns_story",
            name = "Cinematic Ken Burns",
            category = "Cinematic",
            description = "Slow zoom-in and diagonal pan with warm film grain and soft vignette.",
            defaultAspect = AspectRatioPreset.LANDSCAPE_16_9,
            defaultDurationSec = 10,
            tags = listOf("Image-to-Motion", "Film Grain", "24fps")
        ),
        MotionTemplatePreset(
            id = "preset_product_hero",
            name = "Product Spotlight",
            category = "Product Ad",
            description = "Subject-isolated parallax motion with crisp highlight sweep and callout text.",
            defaultAspect = AspectRatioPreset.PORTRAIT_3_4,
            defaultDurationSec = 6,
            tags = listOf("Parallax", "Mirage Ready", "Ads")
        ),
        MotionTemplatePreset(
            id = "preset_bilingual_reel",
            name = "Hindi + English Creator Reel",
            category = "Social",
            description = "Auto Noise Clean speech preset with animated Devanagari + English subtitle styling.",
            defaultAspect = AspectRatioPreset.PORTRAIT_9_16,
            defaultDurationSec = 15,
            tags = listOf("Noise Clean", "Bilingual", "Shruti")
        ),
        MotionTemplatePreset(
            id = "preset_kinetic_type",
            name = "Kinetic Typography",
            category = "Typography",
            description = "Snappy bezier word reveals synced to beat markers on charcoal studio canvas.",
            defaultAspect = AspectRatioPreset.SQUARE_1_1,
            defaultDurationSec = 8,
            tags = listOf("Bezier", "Kinetic", "Beat Sync")
        ),
        MotionTemplatePreset(
            id = "preset_doc_interview",
            name = "Clean Field Interview",
            category = "Documentary",
            description = "Max crowd-voice suppression + studio vocal clarity EQ with editorial lower-thirds.",
            defaultAspect = AspectRatioPreset.LANDSCAPE_16_9,
            defaultDurationSec = 20,
            tags = listOf("Voice Isolation", "Editorial", "Clean Audio")
        )
    )

    fun observeInstalledStates(): Flow<List<ModelRegistryEntity>> = modelRegistryDao.observeAllModels()

    suspend fun ensureSeeded() {
        val existing = modelRegistryDao.observeAllModels().first()
        if (existing.isNotEmpty()) return
        val now = System.currentTimeMillis()
        val entities = catalog.map { spec ->
            ModelRegistryEntity(
                id = spec.id,
                name = spec.name,
                category = spec.category.name,
                version = spec.version,
                approxSizeMb = spec.approxSizeMb,
                installStatus = if (spec.category == ModelCategory.TEXT_TO_SPEECH) {
                    ModelInstallStatus.INSTALLED.name
                } else {
                    ModelInstallStatus.NOT_DOWNLOADED.name
                },
                localPath = null,
                verifiedSha256 = spec.expectedSha256,
                updatedAt = now
            )
        }
        modelRegistryDao.upsertAll(entities)
    }
}

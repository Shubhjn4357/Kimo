package com.kimo.core.storage

import com.kimo.core.database.ModelRegistryDao
import com.kimo.core.database.ModelRegistryEntity
import com.kimo.core.model.AspectRatioPreset
import com.kimo.core.model.LocalModelSpec
import com.kimo.core.model.ModelCategory
import com.kimo.core.model.ModelCompanionFile
import com.kimo.core.model.ModelInstallStatus
import com.kimo.core.model.MotionTemplatePreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

class ModelRegistryRepository(
    private val modelRegistryDao: ModelRegistryDao
) {
    val catalog: List<LocalModelSpec> = listOf(
        // --- Real Neural Offline Speech-to-Text (ONNX Runtime) ---
        LocalModelSpec(
            id = "oriserve_hinglish_swift_onnx",
            name = "Oriserve Hinglish Swift (ONNX INT8)",
            provider = "Oriserve / Whisper ONNX",
            category = ModelCategory.SPEECH_TO_TEXT,
            version = "int8-swift",
            approxSizeMb = 250.0,
            downloadUrl = "https://huggingface.co/Oriserve/Whisper-Hindi2Hinglish-Swift/resolve/main/onnx/encoder_model_quantized.onnx",
            expectedSha256 = null,
            languages = listOf("auto", "hi-Latn", "hi", "en"),
            licenseName = "Apache-2.0",
            description = "Fast INT8 Hinglish + Hindi + English ONNX speech model (~250 MB) tuned for Indian creator speech and Romanized Hinglish captions.",
            isRecommendedStarter = false,
            companionFiles = listOf(
                ModelCompanionFile(
                    fileName = "decoder_model_merged_quantized.onnx",
                    downloadUrl = "https://huggingface.co/Oriserve/Whisper-Hindi2Hinglish-Swift/resolve/main/onnx/decoder_model_merged_quantized.onnx",
                    approxSizeMb = 148.0
                ),
                ModelCompanionFile(
                    fileName = "tokens.txt",
                    downloadUrl = "https://huggingface.co/csukuangfj/sherpa-onnx-whisper-small/resolve/main/small-tokens.txt",
                    approxSizeMb = 0.8
                )
            )
        ),
        LocalModelSpec(
            id = "oriserve_hinglish_apex_onnx",
            name = "Oriserve Hinglish Apex (ONNX INT8)",
            provider = "Oriserve / Whisper ONNX",
            category = ModelCategory.SPEECH_TO_TEXT,
            version = "int8-apex",
            approxSizeMb = 750.0,
            downloadUrl = "https://huggingface.co/Oriserve/Whisper-Hindi2Hinglish-Apex/resolve/main/onnx/encoder_model_quantized.onnx",
            expectedSha256 = null,
            languages = listOf("auto", "hi-Latn", "hi", "en", "mr", "ta", "bn"),
            licenseName = "Apache-2.0",
            description = "High-accuracy INT8 Hinglish, Hindi & English ONNX model (~750 MB) for studio dialogue, noisy streets, and rapid code-switching.",
            isRecommendedStarter = false,
            companionFiles = listOf(
                ModelCompanionFile(
                    fileName = "decoder_model_merged_quantized.onnx",
                    downloadUrl = "https://huggingface.co/Oriserve/Whisper-Hindi2Hinglish-Apex/resolve/main/onnx/decoder_model_merged_quantized.onnx",
                    approxSizeMb = 440.0
                ),
                ModelCompanionFile(
                    fileName = "tokens.txt",
                    downloadUrl = "https://huggingface.co/csukuangfj/sherpa-onnx-whisper-small/resolve/main/small-tokens.txt",
                    approxSizeMb = 0.8
                )
            )
        ),
        LocalModelSpec(
            id = "whisper_tiny_multi_onnx",
            name = "Whisper Tiny Neural ASR (Hindi + English + 99 Langs)",
            provider = "OpenAI Whisper / k2-fsa ONNX",
            category = ModelCategory.SPEECH_TO_TEXT,
            version = "1.10-int8",
            approxSizeMb = 43.2,
            downloadUrl = "https://huggingface.co/csukuangfj/sherpa-onnx-whisper-tiny/resolve/main/tiny-encoder.int8.onnx",
            expectedSha256 = null,
            languages = listOf("auto", "en", "hi", "hi-Latn", "mr", "ta", "bn", "es", "fr"),
            licenseName = "MIT",
            description = "100% offline neural Whisper INT8 speech-to-text running natively on ONNX Runtime for automatic spoken subtitles.",
            isRecommendedStarter = false,
            companionFiles = listOf(
                ModelCompanionFile(
                    fileName = "tiny-decoder.int8.onnx",
                    downloadUrl = "https://huggingface.co/csukuangfj/sherpa-onnx-whisper-tiny/resolve/main/tiny-decoder.int8.onnx",
                    approxSizeMb = 29.8
                ),
                ModelCompanionFile(
                    fileName = "tiny-tokens.txt",
                    downloadUrl = "https://huggingface.co/csukuangfj/sherpa-onnx-whisper-tiny/resolve/main/tiny-tokens.txt",
                    approxSizeMb = 0.8
                )
            )
        ),
        LocalModelSpec(
            id = "whisper_tiny_en_onnx",
            name = "Whisper Tiny Neural ASR (Fast English)",
            provider = "OpenAI Whisper / k2-fsa ONNX",
            category = ModelCategory.SPEECH_TO_TEXT,
            version = "1.10-int8",
            approxSizeMb = 41.5,
            downloadUrl = "https://huggingface.co/csukuangfj/sherpa-onnx-whisper-tiny.en/resolve/main/tiny.en-encoder.int8.onnx",
            expectedSha256 = null,
            languages = listOf("en"),
            licenseName = "MIT",
            description = "Ultra-fast English-only Whisper INT8 neural ASR pack on native ONNX Runtime.",
            companionFiles = listOf(
                ModelCompanionFile(
                    fileName = "tiny.en-decoder.int8.onnx",
                    downloadUrl = "https://huggingface.co/csukuangfj/sherpa-onnx-whisper-tiny.en/resolve/main/tiny.en-decoder.int8.onnx",
                    approxSizeMb = 28.6
                ),
                ModelCompanionFile(
                    fileName = "tiny.en-tokens.txt",
                    downloadUrl = "https://huggingface.co/csukuangfj/sherpa-onnx-whisper-tiny.en/resolve/main/tiny.en-tokens.txt",
                    approxSizeMb = 0.8
                )
            )
        ),
        LocalModelSpec(
            id = "whisper_small_multi_onnx",
            name = "Whisper Small Neural ASR (Studio Multilingual)",
            provider = "OpenAI Whisper / k2-fsa ONNX",
            category = ModelCategory.SPEECH_TO_TEXT,
            version = "1.10-int8",
            approxSizeMb = 252.0,
            downloadUrl = "https://huggingface.co/csukuangfj/sherpa-onnx-whisper-small/resolve/main/small-encoder.int8.onnx",
            expectedSha256 = null,
            languages = listOf("auto", "en", "hi", "hi-Latn", "mr", "ta", "bn", "es", "fr"),
            licenseName = "MIT",
            description = "Higher-accuracy multilingual Whisper Small INT8 neural ASR pack for devices with 4 GB+ RAM.",
            companionFiles = listOf(
                ModelCompanionFile(
                    fileName = "small-decoder.int8.onnx",
                    downloadUrl = "https://huggingface.co/csukuangfj/sherpa-onnx-whisper-small/resolve/main/small-decoder.int8.onnx",
                    approxSizeMb = 158.0
                ),
                ModelCompanionFile(
                    fileName = "small-tokens.txt",
                    downloadUrl = "https://huggingface.co/csukuangfj/sherpa-onnx-whisper-small/resolve/main/small-tokens.txt",
                    approxSizeMb = 0.8
                )
            )
        ),
        // --- Real Neural Offline Vision (MediaPipe Tasks Vision) ---
        LocalModelSpec(
            id = "mediapipe_blaze_face_short",
            name = "BlazeFace Neural Face Detector",
            provider = "Google MediaPipe",
            category = ModelCategory.VISION,
            version = "1.0-fp16",
            approxSizeMb = 0.23,
            downloadUrl = "https://storage.googleapis.com/mediapipe-models/face_detector/blaze_face_short_range/float16/1/blaze_face_short_range.tflite",
            expectedSha256 = null,
            languages = listOf("multi"),
            licenseName = "Apache-2.0",
            description = "Real neural face bounding-box detector for accurate auto-reframe, active-speaker focus, and face tracking.",
            isRecommendedStarter = false
        ),
        LocalModelSpec(
            id = "mediapipe_selfie_segmenter",
            name = "MediaPipe Person Segmentation",
            provider = "Google MediaPipe",
            category = ModelCategory.VISION,
            version = "1.0-fp16",
            approxSizeMb = 0.25,
            downloadUrl = "https://storage.googleapis.com/mediapipe-models/image_segmenter/selfie_segmenter/float16/1/selfie_segmenter.tflite",
            expectedSha256 = null,
            languages = listOf("multi"),
            licenseName = "Apache-2.0",
            description = "Real neural foreground person segmentation mask for subject isolation and smart composition.",
            isRecommendedStarter = false
        ),
        LocalModelSpec(
            id = "mediapipe_efficientdet_lite0",
            name = "EfficientDet Neural Object & Person Detector",
            provider = "Google MediaPipe",
            category = ModelCategory.VISION,
            version = "1.0-int8",
            approxSizeMb = 4.4,
            downloadUrl = "https://storage.googleapis.com/mediapipe-models/object_detector/efficientdet_lite0/int8/1/efficientdet_lite0.tflite",
            expectedSha256 = null,
            languages = listOf("multi"),
            licenseName = "Apache-2.0",
            description = "Real neural multi-person & object detector for smart framing, multi-speaker tracking, and scene analysis."
        ),
        // --- Preserved Cactus / Regional / Translation / System TTS Packs ---
        LocalModelSpec(
            id = "mirage_v1",
            name = "Mirage Vision & Segmentation",
            provider = "Cactus Compute",
            category = ModelCategory.VISION,
            version = "1.0",
            approxSizeMb = 21.6,
            downloadUrl = "https://huggingface.co/Cactus-Compute/mirage/resolve/main/mirage.cact",
            expectedSha256 = null,
            languages = listOf("en", "multi"),
            licenseName = "Apache-2.0",
            description = "On-device subject detection, bounding boxes, OCR, and foreground/background masks for subject-aware motion."
        ),
        LocalModelSpec(
            id = "shruti_hi_en",
            name = "Indic Hindi + EN",
            provider = "Open Indic ASR",
            category = ModelCategory.SPEECH_TO_TEXT,
            version = "1.0",
            approxSizeMb = 29.5,
            downloadUrl = "https://huggingface.co/udgamlabs/Shruti/resolve/main/shruti.cact",
            expectedSha256 = "b189e954aaed4a9fd41acbad3ac05e486381e96325b22a4c695b9ea5153d7065",
            languages = listOf("hi", "en", "hi-Latn"),
            licenseName = "Apache-2.0",
            description = "Compact offline Hindi, English & Hinglish speech pack."
        ),
        LocalModelSpec(
            id = "shruti_mr",
            name = "Indic Marathi + EN",
            provider = "Open Indic ASR",
            category = ModelCategory.SPEECH_TO_TEXT,
            version = "1.0",
            approxSizeMb = 29.6,
            downloadUrl = "https://huggingface.co/udgamlabs/shruti-marathi/resolve/main/shruti-marathi.cact",
            expectedSha256 = "f51a92944cc25515e703518cfef5ec9c52bf0db4cf91741530ebdded1df5bb05",
            languages = listOf("mr", "en"),
            licenseName = "Apache-2.0",
            description = "Compact offline Marathi & English speech pack."
        ),
        LocalModelSpec(
            id = "shruti_ta",
            name = "Indic Tamil + EN",
            provider = "Open Indic ASR",
            category = ModelCategory.SPEECH_TO_TEXT,
            version = "1.0",
            approxSizeMb = 29.6,
            downloadUrl = "https://huggingface.co/udgamlabs/shruti-tamil/resolve/main/shruti-tamil.cact",
            expectedSha256 = "8202f454350fb9ca2d2115ef5e81332c99de93b7c2f7c06fc9d2457995a4dec8",
            languages = listOf("ta", "en"),
            licenseName = "Apache-2.0",
            description = "Compact offline Tamil & English speech pack."
        ),
        LocalModelSpec(
            id = "shruti_bn",
            name = "Indic Bengali + EN",
            provider = "Open Indic ASR",
            category = ModelCategory.SPEECH_TO_TEXT,
            version = "1.0",
            approxSizeMb = 29.6,
            downloadUrl = "https://huggingface.co/udgamlabs/shruti-bengali/resolve/main/shruti-bengali.cact",
            expectedSha256 = "0a423c25f534e2099b43bc4e826018978c44a9f523cea19125686883a2a7c572",
            languages = listOf("bn", "en"),
            licenseName = "Apache-2.0",
            description = "Compact offline Bengali & English speech pack."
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
            tags = listOf("Parallax", "MediaPipe Ready", "Ads")
        ),
        MotionTemplatePreset(
            id = "preset_bilingual_reel",
            name = "Hindi + English Creator Reel",
            category = "Social",
            description = "Auto Noise Clean speech preset with animated Devanagari + English subtitle styling.",
            defaultAspect = AspectRatioPreset.PORTRAIT_9_16,
            defaultDurationSec = 15,
            tags = listOf("Noise Clean", "Bilingual", "Whisper ONNX")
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
        val existingById = modelRegistryDao.observeAllModels().first().associateBy { it.id }
        val now = System.currentTimeMillis()
        val toUpsert = mutableListOf<ModelRegistryEntity>()
        catalog.forEach { spec ->
            val current = existingById[spec.id]
            if (current == null) {
                toUpsert.add(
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
                )
            } else if (current.name != spec.name || current.version != spec.version) {
                toUpsert.add(
                    current.copy(
                        name = spec.name,
                        version = spec.version,
                        approxSizeMb = spec.approxSizeMb,
                        updatedAt = now
                    )
                )
            }
        }
        if (toUpsert.isNotEmpty()) {
            modelRegistryDao.upsertAll(toUpsert)
        }
    }
}

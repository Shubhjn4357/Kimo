package com.kimo.data.modelcatalog

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.os.StatFs
import com.kimo.core.database.AiCacheDao
import com.kimo.core.database.AiCacheEntity
import com.kimo.core.database.ModelRegistryDao
import com.kimo.core.filesystem.AppPrivateStorageLayout
import com.kimo.core.model.ModelInstallStatus
import com.kimo.domain.model.DeviceCapabilityProfile
import com.kimo.domain.model.MarketplaceModelSpec
import com.kimo.domain.model.ModelBenchmarkProfile
import com.kimo.domain.model.ModelLifecycleState
import com.kimo.domain.model.ModelRecommendation
import com.kimo.domain.model.ModelRuntimeKind
import com.kimo.domain.model.ModelTask
import com.kimo.domain.repository.ModelMarketplaceRepository
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Centralized Phase 8 Model Marketplace Repository.
 * Declares full metadata, pinned revisions, licensing, ABI/RAM/storage constraints,
 * and stores measured on-device benchmarks without inventing artificial metrics.
 */
class ModelMarketplaceRepositoryImpl(
    private val context: Context,
    private val modelRegistryDao: ModelRegistryDao,
    private val aiCacheDao: AiCacheDao,
    private val storageLayout: AppPrivateStorageLayout
) : ModelMarketplaceRepository {

    private val json = Json { ignoreUnknownKeys = true }
    private val _lifecycleStates = MutableStateFlow<Map<String, ModelLifecycleState>>(emptyMap())
    override val lifecycleStates: StateFlow<Map<String, ModelLifecycleState>> = _lifecycleStates.asStateFlow()

    private val measuredBenchmarks = LinkedHashMap<String, ModelBenchmarkProfile>()

    override val catalog: List<MarketplaceModelSpec> = listOf(
        // --- ASR / Automatic Subtitles ---
        MarketplaceModelSpec(
            id = "oriserve_hinglish_swift_onnx",
            name = "Oriserve Hinglish Swift (ONNX INT8)",
            provider = "Oriserve / Whisper ONNX",
            version = "int8-swift",
            downloadUrl = "https://huggingface.co/Oriserve/Whisper-Hindi2Hinglish-Swift/resolve/main/onnx/encoder_model_quantized.onnx",
            pinnedRevision = "main@oriserve-swift-int8",
            expectedSha256 = null,
            sizeBytes = 262_144_000L,
            licenseName = "Apache-2.0",
            runtime = ModelRuntimeKind.ONNX_RUNTIME,
            supportedAbis = listOf("arm64-v8a", "x86_64"),
            supportedTasks = listOf(ModelTask.AUTO_SUBTITLES),
            supportedLanguages = listOf("auto", "hi-Latn", "hi", "en"),
            ramRequirementMb = 420,
            storageRequirementMb = 250,
            minAndroidSdk = 24,
            description = "Fast INT8 Hinglish + Hindi + English ONNX speech model (~250 MB) tuned for conversational creator dialogue."
        ),
        MarketplaceModelSpec(
            id = "oriserve_hinglish_apex_onnx",
            name = "Oriserve Hinglish Apex (ONNX INT8)",
            provider = "Oriserve / Whisper ONNX",
            version = "int8-apex",
            downloadUrl = "https://huggingface.co/Oriserve/Whisper-Hindi2Hinglish-Apex/resolve/main/onnx/encoder_model_quantized.onnx",
            pinnedRevision = "main@oriserve-apex-int8",
            expectedSha256 = null,
            sizeBytes = 786_432_000L,
            licenseName = "Apache-2.0",
            runtime = ModelRuntimeKind.ONNX_RUNTIME,
            supportedAbis = listOf("arm64-v8a"),
            supportedTasks = listOf(ModelTask.AUTO_SUBTITLES),
            supportedLanguages = listOf("auto", "hi-Latn", "hi", "en", "mr", "ta", "bn"),
            ramRequirementMb = 960,
            storageRequirementMb = 750,
            minAndroidSdk = 26,
            description = "High-accuracy INT8 Hinglish, Hindi & English ONNX model (~750 MB) for studio dialogue and noisy outdoor clips."
        ),
        MarketplaceModelSpec(
            id = "shruti_hi_en",
            name = "Indic Hindi + EN",
            provider = "Open Indic ASR",
            version = "1.0",
            downloadUrl = "https://huggingface.co/udgamlabs/Shruti/resolve/main/shruti.cact",
            pinnedRevision = "main@b189e954",
            expectedSha256 = "b189e954aaed4a9fd41acbad3ac05e486381e96325b22a4c695b9ea5153d7065",
            sizeBytes = 30_932_992L,
            licenseName = "Apache-2.0",
            runtime = ModelRuntimeKind.CACTUS_LOCAL,
            supportedAbis = listOf("arm64-v8a", "x86_64"),
            supportedTasks = listOf(ModelTask.AUTO_SUBTITLES),
            supportedLanguages = listOf("hi", "en", "hi-Latn"),
            ramRequirementMb = 220,
            storageRequirementMb = 35,
            minAndroidSdk = 24,
            description = "Compact offline Hindi, English & Hinglish speech pack."
        ),
        MarketplaceModelSpec(
            id = "whisper_tiny_multi_onnx",
            name = "Whisper Tiny Neural ASR (Hindi + English + 99 Langs)",
            provider = "k2-fsa / OpenAI Whisper MIT",
            version = "1.10-tiny-int8",
            downloadUrl = "https://huggingface.co/csukuangfj/sherpa-onnx-whisper-tiny/resolve/main/tiny-encoder.int8.onnx",
            pinnedRevision = "v1.10-tiny-multi",
            expectedSha256 = null,
            sizeBytes = 45_298_483L,
            licenseName = "MIT",
            runtime = ModelRuntimeKind.ONNX_RUNTIME,
            supportedAbis = listOf("arm64-v8a"),
            supportedTasks = listOf(ModelTask.AUTO_SUBTITLES),
            supportedLanguages = listOf("auto", "en", "hi", "hi-Latn", "mr", "ta", "bn", "es", "fr"),
            ramRequirementMb = 210,
            storageRequirementMb = 46,
            minAndroidSdk = 24,
            description = "100% offline multilingual Whisper INT8 neural ASR running natively on ONNX Runtime."
        ),
        MarketplaceModelSpec(
            id = "sherpa_whisper_tiny_en",
            name = "Sherpa Whisper Tiny (EN)",
            provider = "k2-fsa / OpenAI Whisper MIT",
            version = "1.10-tiny.en",
            downloadUrl = "https://huggingface.co/csukuangfj/sherpa-onnx-whisper-tiny.en/resolve/main/tiny.en-encoder.int8.onnx",
            pinnedRevision = "v1.10-tiny-en",
            expectedSha256 = null,
            sizeBytes = 42_991_616L,
            licenseName = "MIT",
            runtime = ModelRuntimeKind.SHERPA_ONNX,
            supportedAbis = listOf("arm64-v8a"),
            supportedTasks = listOf(ModelTask.AUTO_SUBTITLES),
            supportedLanguages = listOf("en"),
            ramRequirementMb = 180,
            storageRequirementMb = 48,
            minAndroidSdk = 24,
            description = "Fast int8 quantized Whisper Tiny ONNX pack for offline English subtitles."
        ),
        MarketplaceModelSpec(
            id = "sherpa_whisper_small_multi",
            name = "Sherpa Whisper Small (Multi)",
            provider = "k2-fsa / OpenAI Whisper MIT",
            version = "1.10-small-int8",
            downloadUrl = "https://huggingface.co/csukuangfj/sherpa-onnx-whisper-small/resolve/main/small-encoder.int8.onnx",
            pinnedRevision = "v1.10-small-int8",
            expectedSha256 = null,
            sizeBytes = 204_472_320L,
            licenseName = "MIT",
            runtime = ModelRuntimeKind.SHERPA_ONNX,
            supportedAbis = listOf("arm64-v8a"),
            supportedTasks = listOf(ModelTask.AUTO_SUBTITLES),
            supportedLanguages = listOf("multi", "en", "hi", "mr", "ta", "bn", "es", "fr"),
            ramRequirementMb = 620,
            storageRequirementMb = 220,
            minAndroidSdk = 26,
            description = "Higher-accuracy multilingual offline ASR model for devices with >= 3GB RAM."
        ),
        MarketplaceModelSpec(
            id = "shruti_mr",
            name = "Indic Marathi + EN",
            provider = "Open Indic ASR",
            version = "1.0",
            downloadUrl = "https://huggingface.co/udgamlabs/shruti-marathi/resolve/main/shruti-marathi.cact",
            pinnedRevision = "main@f51a9294",
            expectedSha256 = "f51a92944cc25515e703518cfef5ec9c52bf0db4cf91741530ebdded1df5bb05",
            sizeBytes = 31_037_850L,
            licenseName = "Apache-2.0",
            runtime = ModelRuntimeKind.CACTUS_LOCAL,
            supportedAbis = listOf("arm64-v8a"),
            supportedTasks = listOf(ModelTask.AUTO_SUBTITLES),
            supportedLanguages = listOf("mr", "en"),
            ramRequirementMb = 220,
            storageRequirementMb = 36,
            minAndroidSdk = 24,
            description = "Compact offline Marathi & English speech pack."
        ),
        MarketplaceModelSpec(
            id = "shruti_ta",
            name = "Indic Tamil + EN",
            provider = "Open Indic ASR",
            version = "1.0",
            downloadUrl = "https://huggingface.co/udgamlabs/shruti-tamil/resolve/main/shruti-tamil.cact",
            pinnedRevision = "main@8202f454",
            expectedSha256 = "8202f454350fb9ca2d2115ef5e81332c99de93b7c2f7c06fc9d2457995a4dec8",
            sizeBytes = 31_037_850L,
            licenseName = "Apache-2.0",
            runtime = ModelRuntimeKind.CACTUS_LOCAL,
            supportedAbis = listOf("arm64-v8a"),
            supportedTasks = listOf(ModelTask.AUTO_SUBTITLES),
            supportedLanguages = listOf("ta", "en"),
            ramRequirementMb = 220,
            storageRequirementMb = 36,
            minAndroidSdk = 24,
            description = "Compact offline Tamil & English speech pack."
        ),
        MarketplaceModelSpec(
            id = "shruti_bn",
            name = "Indic Bengali + EN",
            provider = "Open Indic ASR",
            version = "1.0",
            downloadUrl = "https://huggingface.co/udgamlabs/shruti-bengali/resolve/main/shruti-bengali.cact",
            pinnedRevision = "main@0a423c25",
            expectedSha256 = "0a423c25f534e2099b43bc4e826018978c44a9f523cea19125686883a2a7c572",
            sizeBytes = 31_037_850L,
            licenseName = "Apache-2.0",
            runtime = ModelRuntimeKind.CACTUS_LOCAL,
            supportedAbis = listOf("arm64-v8a"),
            supportedTasks = listOf(ModelTask.AUTO_SUBTITLES),
            supportedLanguages = listOf("bn", "en"),
            ramRequirementMb = 220,
            storageRequirementMb = 36,
            minAndroidSdk = 24,
            description = "Compact offline Bengali & English speech pack."
        ),

        // --- Vision / Subject Tracking / Background Removal ---
        MarketplaceModelSpec(
            id = "mediapipe_blaze_face_short",
            name = "BlazeFace Short-Range LiteRT",
            provider = "MediaPipe (Apache-2.0)",
            version = "1.0",
            downloadUrl = "https://storage.googleapis.com/mediapipe-models/face_detector/blaze_face_short_range/float16/1/blaze_face_short_range.tflite",
            pinnedRevision = "mp-v1",
            expectedSha256 = null,
            sizeBytes = 230_000L,
            licenseName = "Apache-2.0",
            runtime = ModelRuntimeKind.MEDIA_PIPE,
            supportedAbis = listOf("arm64-v8a", "armeabi-v7a"),
            supportedTasks = listOf(ModelTask.VISION_ANALYSIS, ModelTask.MULTI_PERSON_TRACKING),
            supportedLanguages = listOf("multi"),
            ramRequirementMb = 48,
            storageRequirementMb = 2,
            minAndroidSdk = 24,
            description = "Ultra-lightweight face bounding box detector for fast reframing."
        ),
        MarketplaceModelSpec(
            id = "mirage_v1",
            name = "Mirage Vision & Segmentation",
            provider = "Cactus Compute",
            version = "1.0",
            downloadUrl = "https://huggingface.co/Cactus-Compute/mirage/resolve/main/mirage.cact",
            pinnedRevision = "main@1.0",
            expectedSha256 = null,
            sizeBytes = 22_649_241L,
            licenseName = "Apache-2.0",
            runtime = ModelRuntimeKind.CACTUS_LOCAL,
            supportedAbis = listOf("arm64-v8a"),
            supportedTasks = listOf(
                ModelTask.VISION_ANALYSIS,
                ModelTask.MULTI_PERSON_TRACKING,
                ModelTask.BACKGROUND_REMOVAL
            ),
            supportedLanguages = listOf("multi"),
            ramRequirementMb = 260,
            storageRequirementMb = 28,
            minAndroidSdk = 24,
            description = "On-device subject detection, bounding boxes, and foreground masks."
        ),
        MarketplaceModelSpec(
            id = "mediapipe_selfie_segmenter",
            name = "MediaPipe Selfie Segmenter (Float16)",
            provider = "Google MediaPipe",
            version = "1.0",
            downloadUrl = "https://storage.googleapis.com/mediapipe-models/image_segmenter/selfie_segmenter/float16/1/selfie_segmenter.tflite",
            pinnedRevision = "mp-selfie-v1",
            expectedSha256 = null,
            sizeBytes = 250_000L,
            licenseName = "Apache-2.0",
            runtime = ModelRuntimeKind.LITERT,
            supportedAbis = listOf("arm64-v8a", "armeabi-v7a"),
            supportedTasks = listOf(ModelTask.BACKGROUND_REMOVAL),
            supportedLanguages = listOf("multi"),
            ramRequirementMb = 90,
            storageRequirementMb = 2,
            minAndroidSdk = 24,
            description = "Compact person foreground segmentation mask for background blur & cutout."
        ),
        MarketplaceModelSpec(
            id = "mediapipe_efficientdet_lite0",
            name = "EfficientDet Neural Object & Person Detector",
            provider = "Google MediaPipe (Apache-2.0)",
            version = "1.0-int8",
            downloadUrl = "https://storage.googleapis.com/mediapipe-models/object_detector/efficientdet_lite0/int8/1/efficientdet_lite0.tflite",
            pinnedRevision = "mp-effdet-v1",
            expectedSha256 = null,
            sizeBytes = 4_613_734L,
            licenseName = "Apache-2.0",
            runtime = ModelRuntimeKind.MEDIA_PIPE,
            supportedAbis = listOf("arm64-v8a", "armeabi-v7a"),
            supportedTasks = listOf(ModelTask.MULTI_PERSON_TRACKING, ModelTask.VISION_ANALYSIS),
            supportedLanguages = listOf("multi"),
            ramRequirementMb = 140,
            storageRequirementMb = 6,
            minAndroidSdk = 24,
            description = "Real neural multi-person & object detector running on MediaPipe Tasks Vision."
        ),
        MarketplaceModelSpec(
            id = "yolov8n_person_int8",
            name = "Multi-Person Detector INT8 (ONNX)",
            provider = "OpenWeights ONNX",
            version = "1.0-int8",
            downloadUrl = "https://huggingface.co/Xenova/yolos-tiny/resolve/main/onnx/model_quantized.onnx",
            pinnedRevision = "yolos-tiny-q8",
            expectedSha256 = null,
            sizeBytes = 7_500_000L,
            licenseName = "Apache-2.0",
            runtime = ModelRuntimeKind.ONNX_RUNTIME,
            supportedAbis = listOf("arm64-v8a"),
            supportedTasks = listOf(ModelTask.MULTI_PERSON_TRACKING, ModelTask.VISION_ANALYSIS),
            supportedLanguages = listOf("multi"),
            ramRequirementMb = 340,
            storageRequirementMb = 12,
            minAndroidSdk = 26,
            description = "High-precision multi-person & object bounding boxes for two-speaker reframing."
        ),

        // --- Translation ---
        MarketplaceModelSpec(
            id = "opus_mt_en_hi",
            name = "OPUS-MT English ↔ Hindi Pack",
            provider = "Helsinki-NLP",
            version = "1.0-int8",
            downloadUrl = "https://huggingface.co/Xenova/opus-mt-en-hi/resolve/main/onnx/encoder_model_quantized.onnx",
            pinnedRevision = "opus-en-hi-q8",
            expectedSha256 = null,
            sizeBytes = 50_331_648L,
            licenseName = "CC-BY-4.0 / MIT",
            runtime = ModelRuntimeKind.ONNX_RUNTIME,
            supportedAbis = listOf("arm64-v8a"),
            supportedTasks = listOf(ModelTask.TRANSLATION),
            supportedLanguages = listOf("en", "hi"),
            ramRequirementMb = 240,
            storageRequirementMb = 56,
            minAndroidSdk = 24,
            description = "Offline bilingual English↔Hindi subtitle translation preserving cue timings."
        ),

        // --- Voiceover TTS ---
        MarketplaceModelSpec(
            id = "android_offline_tts",
            name = "System Offline Voice Synthesis",
            provider = "Android Platform",
            version = "System",
            downloadUrl = "system://tts",
            pinnedRevision = "system",
            expectedSha256 = null,
            sizeBytes = 0L,
            licenseName = "Android Platform",
            runtime = ModelRuntimeKind.SYSTEM_ANDROID,
            supportedAbis = listOf("noarch"),
            supportedTasks = listOf(ModelTask.VOICEOVER_TTS),
            supportedLanguages = listOf("en", "hi"),
            ramRequirementMb = 40,
            storageRequirementMb = 0,
            minAndroidSdk = 24,
            description = "Built-in offline Android TextToSpeech synthesis for private narration."
        ),
        MarketplaceModelSpec(
            id = "piper_hi_rohan_onnx",
            name = "Piper Hindi Voice (Rohan Medium)",
            provider = "Rhasspy Piper (MIT)",
            version = "1.0",
            downloadUrl = "https://huggingface.co/rhasspy/piper-voices/resolve/main/hi/hi_IN/rohan/medium/hi_IN-rohan-medium.onnx",
            pinnedRevision = "piper-hi-rohan-v1",
            expectedSha256 = null,
            sizeBytes = 63_200_000L,
            licenseName = "MIT",
            runtime = ModelRuntimeKind.ONNX_RUNTIME,
            supportedAbis = listOf("arm64-v8a"),
            supportedTasks = listOf(ModelTask.VOICEOVER_TTS),
            supportedLanguages = listOf("hi"),
            ramRequirementMb = 180,
            storageRequirementMb = 70,
            minAndroidSdk = 24,
            description = "Neural Hindi offline voiceover synthesis with natural cadence."
        ),

        // --- Prompt-to-Edit Instruction Models ---
        MarketplaceModelSpec(
            id = "kimo_rule_planner_builtin",
            name = "Kimo Deterministic Edit Planner",
            provider = "Kimo Core",
            version = "1.0",
            downloadUrl = "builtin://rule-planner",
            pinnedRevision = "builtin-1.0",
            expectedSha256 = null,
            sizeBytes = 0L,
            licenseName = "Apache-2.0",
            runtime = ModelRuntimeKind.PURE_KOTLIN_FALLBACK,
            supportedAbis = listOf("noarch"),
            supportedTasks = listOf(ModelTask.PROMPT_TO_EDIT),
            supportedLanguages = listOf("multi", "en", "hi"),
            ramRequirementMb = 16,
            storageRequirementMb = 0,
            minAndroidSdk = 24,
            description = "Zero-download deterministic instruction parser producing validated EditPlan JSON."
        ),
        MarketplaceModelSpec(
            id = "qwen2_5_0_5b_instruct_q4",
            name = "Qwen 2.5 0.5B Instruct (ONNX INT4)",
            provider = "Qwen / ONNX Community",
            version = "2.5-0.5b-q4",
            downloadUrl = "https://huggingface.co/onnx-community/Qwen2.5-0.5B-Instruct/resolve/main/onnx/model_q4.onnx",
            pinnedRevision = "qwen2.5-0.5b-q4",
            expectedSha256 = null,
            sizeBytes = 398_000_000L,
            licenseName = "Apache-2.0",
            runtime = ModelRuntimeKind.ONNX_RUNTIME,
            supportedAbis = listOf("arm64-v8a"),
            supportedTasks = listOf(ModelTask.PROMPT_TO_EDIT),
            supportedLanguages = listOf("multi", "en", "hi"),
            ramRequirementMb = 1200,
            storageRequirementMb = 440,
            minAndroidSdk = 26,
            description = "Optional compact local instruction LLM for rich prompt-to-edit plan generation."
        ),

        // --- Depth Effects ---
        MarketplaceModelSpec(
            id = "depth_anything_v2_vits_int8",
            name = "Depth Anything V2 Small (INT8)",
            provider = "Depth-Anything / ONNX",
            version = "2.0-vits-q8",
            downloadUrl = "https://huggingface.co/onnx-community/depth-anything-v2-small/resolve/main/onnx/model_quantized.onnx",
            pinnedRevision = "da-v2-small-q8",
            expectedSha256 = null,
            sizeBytes = 26_200_000L,
            licenseName = "Apache-2.0",
            runtime = ModelRuntimeKind.ONNX_RUNTIME,
            supportedAbis = listOf("arm64-v8a"),
            supportedTasks = listOf(ModelTask.DEPTH_EFFECTS),
            supportedLanguages = listOf("multi"),
            ramRequirementMb = 280,
            storageRequirementMb = 32,
            minAndroidSdk = 26,
            description = "Monocular depth estimation for cinematic background bokeh and parallax layers."
        ),

        // --- Semantic Embeddings ---
        MarketplaceModelSpec(
            id = "tfidf_texttiling_builtin",
            name = "TF-IDF TextTiling Engine",
            provider = "Kimo Core",
            version = "1.0",
            downloadUrl = "builtin://texttiling",
            pinnedRevision = "builtin-1.0",
            expectedSha256 = null,
            sizeBytes = 0L,
            licenseName = "MIT",
            runtime = ModelRuntimeKind.PURE_KOTLIN_FALLBACK,
            supportedAbis = listOf("noarch"),
            supportedTasks = listOf(ModelTask.SENTENCE_EMBEDDING),
            supportedLanguages = listOf("multi", "en", "hi"),
            ramRequirementMb = 12,
            storageRequirementMb = 0,
            minAndroidSdk = 24,
            description = "Zero-download deterministic topic segmentation using TF-IDF block cosine depth."
        ),
        MarketplaceModelSpec(
            id = "all_minilm_l6_v2_int8",
            name = "all-MiniLM-L6-v2 (INT8 ONNX)",
            provider = "Sentence-Transformers",
            version = "2.0-q8",
            downloadUrl = "https://huggingface.co/Xenova/all-MiniLM-L6-v2/resolve/main/onnx/model_quantized.onnx",
            pinnedRevision = "minilm-l6-q8",
            expectedSha256 = null,
            sizeBytes = 23_800_000L,
            licenseName = "Apache-2.0",
            runtime = ModelRuntimeKind.ONNX_RUNTIME,
            supportedAbis = listOf("arm64-v8a"),
            supportedTasks = listOf(ModelTask.SENTENCE_EMBEDDING),
            supportedLanguages = listOf("en", "multi"),
            ramRequirementMb = 160,
            storageRequirementMb = 28,
            minAndroidSdk = 24,
            description = "Dense sentence embeddings for semantic topic boundary detection."
        )
    )

    suspend fun refreshLifecycleFromDiskAndDb() {
        val entities = modelRegistryDao.observeAllModels().first().associateBy { it.id }
        val next = LinkedHashMap<String, ModelLifecycleState>()
        catalog.forEach { spec ->
            // Load measured benchmark history if cached
            aiCacheDao.getByKey("bench_${spec.id}")?.let { cached ->
                runCatching {
                    measuredBenchmarks[spec.id] = json.decodeFromString<ModelBenchmarkProfile>(cached.payloadJson)
                }
            }
            val builtIn = spec.downloadUrl.startsWith("system://") || spec.downloadUrl.startsWith("builtin://")
            if (builtIn) {
                next[spec.id] = ModelLifecycleState.READY
            } else {
                val diskFile = File(storageLayout.modelPackDir(spec.id), resolveFileName(spec))
                val entity = entities[spec.id]
                next[spec.id] = when {
                    diskFile.exists() && diskFile.length() > 0L -> ModelLifecycleState.READY
                    entity?.installStatus == ModelInstallStatus.DOWNLOADING.name -> ModelLifecycleState.DOWNLOADING
                    entity?.installStatus == ModelInstallStatus.VERIFYING.name -> ModelLifecycleState.VERIFYING
                    entity?.installStatus == ModelInstallStatus.FAILED.name -> ModelLifecycleState.FAILED
                    else -> ModelLifecycleState.UNLOADED
                }
            }
        }
        _lifecycleStates.value = next
    }

    suspend fun recordMeasuredBenchmark(
        modelId: String,
        tokensOrFramesPerSec: Float?,
        latencyMsFor10sClip: Long,
        accuracyNote: String
    ) {
        val prev = measuredBenchmarks[modelId]
        val nextCount = (prev?.sampleCount ?: 0) + 1
        val mergedLatency = if (prev?.measuredLatencyMsFor10sClip != null) {
            ((prev.measuredLatencyMsFor10sClip * prev.sampleCount) + latencyMsFor10sClip) / nextCount
        } else {
            latencyMsFor10sClip
        }
        val profile = ModelBenchmarkProfile(
            measuredTokensOrFramesPerSec = tokensOrFramesPerSec ?: prev?.measuredTokensOrFramesPerSec,
            measuredLatencyMsFor10sClip = mergedLatency,
            accuracySummary = accuracyNote,
            sampleCount = nextCount
        )
        measuredBenchmarks[modelId] = profile
        aiCacheDao.upsert(
            AiCacheEntity(
                cacheKey = "bench_$modelId",
                assetId = "device_benchmark",
                modelId = modelId,
                modelVersion = catalog.firstOrNull { it.id == modelId }?.version ?: "1.0",
                payloadJson = json.encodeToString(profile),
                createdAt = System.currentTimeMillis()
            )
        )
    }

    fun probeDeviceCapabilityProfile(): DeviceCapabilityProfile {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)
        val totalRamMb = (memInfo.totalMem / (1024L * 1024L)).toInt().coerceAtLeast(1024)
        val availRamMb = (memInfo.availMem / (1024L * 1024L)).toInt().coerceAtLeast(256)

        val statFs = StatFs(context.filesDir.absolutePath)
        val availStorageMb = statFs.availableBytes / (1024L * 1024L)

        val thermal = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            (context.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.currentThermalStatus ?: 0
        } else {
            0
        }

        return DeviceCapabilityProfile(
            totalRamMb = totalRamMb,
            availableRamMb = availRamMb,
            availableStorageMb = availStorageMb,
            androidApiLevel = Build.VERSION.SDK_INT,
            supportedAbis = Build.SUPPORTED_ABIS.toList(),
            cpuCores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1),
            hasGpuDelegate = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O,
            thermalStatusCode = thermal
        )
    }

    override fun recommendModelsForTask(
        task: ModelTask,
        device: DeviceCapabilityProfile,
        languageCode: String?
    ): List<ModelRecommendation> {
        return ModelRecommendationEngine.recommendForTask(
            task = task,
            catalog = catalog,
            device = device,
            lifecycleStates = _lifecycleStates.value,
            measuredBenchmarks = measuredBenchmarks,
            languageCode = languageCode
        )
    }

    override suspend fun updateModelState(modelId: String, state: ModelLifecycleState) {
        _lifecycleStates.update { it + (modelId to state) }
    }

    fun findSpec(modelId: String): MarketplaceModelSpec? = catalog.firstOrNull { it.id == modelId }

    fun resolveFileName(spec: MarketplaceModelSpec): String {
        return spec.downloadUrl.substringAfterLast('/', "${spec.id}.bin")
            .substringBefore('?')
            .ifBlank { "${spec.id}.bin" }
    }
}

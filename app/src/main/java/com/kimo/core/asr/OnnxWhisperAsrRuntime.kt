package com.kimo.core.asr

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.util.Log
import com.kimo.core.model.SubtitleCue
import java.io.Closeable
import java.io.File
import java.nio.FloatBuffer
import java.nio.LongBuffer
import java.util.UUID
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

private const val WHISPER_TAG = "OnnxWhisperAsrRuntime"

data class WhisperModelFiles(
    val modelId: String,
    val displayName: String,
    val encoderFile: File,
    val decoderFile: File,
    val tokensFile: File
)

data class WhisperModelMetadata(
    val nTextLayer: Int,
    val nTextCtx: Int,
    val nTextState: Int,
    val sot: Int,
    val eot: Int,
    val transcribe: Int,
    val noTimestamps: Int,
    val isMultilingual: Boolean,
    val languageCodeToToken: Map<String, Int>,
    val tokenToLanguageCode: Map<Int, String>,
    val nMels: Int = WhisperAudioFrontend.N_MELS
)

data class WhisperTranscriptionOutput(
    val detectedLanguage: String,
    val cues: List<SubtitleCue>,
    val modelLabel: String,
    val speechSegmentsProcessed: Int
)

/**
 * 100% offline native ONNX Runtime Whisper ASR engine.
 * Executes real INT8/FP32 Whisper encoder + autoregressive KV-cache decoder sessions
 * directly on Android arm64-v8a CPU without any cloud dependency.
 */
class OnnxWhisperAsrRuntime : Closeable {

    private val lock = Any()
    private var loadedKey: String? = null
    private var ortEnv: OrtEnvironment? = null
    private var encoderSession: OrtSession? = null
    private var decoderSession: OrtSession? = null
    private var tokenDecoder: WhisperTokenDecoder? = null
    private var metadata: WhisperModelMetadata? = null

    suspend fun transcribePcm(
        modelFiles: WhisperModelFiles,
        pcm: DecodedAudioPcm,
        speechWindows: List<SpeechSegment>,
        language: AsrLanguage
    ): WhisperTranscriptionOutput = withContext(Dispatchers.Default) {
        ensureLoaded(modelFiles)
        val env = ortEnv ?: error("ONNX Runtime environment not initialized")
        val enc = encoderSession ?: error("Whisper encoder session not loaded")
        val dec = decoderSession ?: error("Whisper decoder session not loaded")
        val tok = tokenDecoder ?: error("Whisper token table not loaded")
        val meta = metadata ?: error("Whisper model metadata unavailable")

        val chunks = buildTranscriptionChunks(pcm, speechWindows)
        val cues = mutableListOf<SubtitleCue>()
        var resolvedLang = resolveRequestedLanguageCode(language, meta)

        for (chunk in chunks) {
            currentCoroutineContext().ensureActive()
            val startSample = ((chunk.startUs * WhisperAudioFrontend.SAMPLE_RATE) / 1_000_000L)
                .toInt()
                .coerceIn(0, pcm.samples.size)
            val endSample = ((chunk.endUs * WhisperAudioFrontend.SAMPLE_RATE) / 1_000_000L)
                .toInt()
                .coerceIn(startSample, pcm.samples.size)
            if (endSample - startSample < WhisperAudioFrontend.SAMPLE_RATE / 5) continue // < 200ms

            val slice = pcm.samples.copyOfRange(startSample, endSample)
            val (text, detectedCode) = decodeChunk(
                env = env,
                encoder = enc,
                decoder = dec,
                tokenizer = tok,
                meta = meta,
                pcmSlice = slice,
                requestedLanguage = resolvedLang
            )
            if (detectedCode != null && resolvedLang == null) {
                resolvedLang = detectedCode
            }
            val cleaned = cleanWhisperText(text)
            if (cleaned.isNotBlank()) {
                cues.addAll(
                    splitIntoReadableCues(
                        text = cleaned,
                        startUs = chunk.startUs,
                        endUs = chunk.endUs,
                        languageCode = resolvedLang ?: detectedCode ?: "en"
                    )
                )
            }
        }

        WhisperTranscriptionOutput(
            detectedLanguage = resolvedLang ?: if (meta.isMultilingual) "hi-en" else "en",
            cues = cues,
            modelLabel = "${modelFiles.displayName} (ONNX Runtime)",
            speechSegmentsProcessed = chunks.size
        )
    }

    private fun ensureLoaded(files: WhisperModelFiles) {
        val key = "${files.encoderFile.absolutePath}:${files.encoderFile.lastModified()}:${files.decoderFile.lastModified()}"
        synchronized(lock) {
            if (loadedKey == key && encoderSession != null && decoderSession != null) return
            releaseSessionsLocked()

            val env = OrtEnvironment.getEnvironment()
            val cpuCores = Runtime.getRuntime().availableProcessors().coerceIn(2, 8)
            val opts = OrtSession.SessionOptions().apply {
                setIntraOpNumThreads((cpuCores / 2).coerceIn(2, 4))
                setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
            }
            val enc = env.createSession(files.encoderFile.absolutePath, opts)
            val dec = env.createSession(files.decoderFile.absolutePath, opts)
            val tok = WhisperTokenDecoder.fromFile(files.tokensFile)
            val meta = parseModelMetadata(enc, tok, files.encoderFile.name, files.modelId)

            ortEnv = env
            encoderSession = enc
            decoderSession = dec
            tokenDecoder = tok
            metadata = meta
            loadedKey = key
            Log.i(WHISPER_TAG, "Loaded ONNX Whisper '${files.modelId}' (mels=${meta.nMels}, layers=${meta.nTextLayer}, state=${meta.nTextState}, multi=${meta.isMultilingual})")
        }
    }

    private fun decodeChunk(
        env: OrtEnvironment,
        encoder: OrtSession,
        decoder: OrtSession,
        tokenizer: WhisperTokenDecoder,
        meta: WhisperModelMetadata,
        pcmSlice: ShortArray,
        requestedLanguage: String?
    ): Pair<String, String?> {
        val mel = WhisperAudioFrontend.computeLogMelSpectrogram(pcmSlice, meta.nMels)
        val encInputName = encoder.inputNames.firstOrNull() ?: "mel"
        val melTensor = OnnxTensor.createTensor(
            env,
            FloatBuffer.wrap(mel),
            longArrayOf(1L, meta.nMels.toLong(), WhisperAudioFrontend.N_FRAMES.toLong())
        )

        var encoderResult: OrtSession.Result? = null
        try {
            encoderResult = encoder.run(mapOf(encInputName to melTensor))
            val decInputs = decoder.inputNames
            val usesSherpaKvCache = decInputs.contains("n_layer_cross_k") &&
                decInputs.contains("in_n_layer_self_k_cache")

            return if (usesSherpaKvCache) {
                runSherpaKvCacheDecoder(
                    env = env,
                    decoder = decoder,
                    tokenizer = tokenizer,
                    meta = meta,
                    encoderResult = encoderResult,
                    requestedLanguage = requestedLanguage
                )
            } else {
                runStandardDecoder(
                    env = env,
                    decoder = decoder,
                    tokenizer = tokenizer,
                    meta = meta,
                    encoderResult = encoderResult,
                    requestedLanguage = requestedLanguage
                )
            }
        } finally {
            runCatching { encoderResult?.close() }
            runCatching { melTensor.close() }
        }
    }

    /**
     * Runs k2-fsa/sherpa-onnx Whisper decoder with precomputed cross-attention K/V
     * (`n_layer_cross_k`, `n_layer_cross_v`) and rolling self-attention KV cache.
     */
    private fun runSherpaKvCacheDecoder(
        env: OrtEnvironment,
        decoder: OrtSession,
        tokenizer: WhisperTokenDecoder,
        meta: WhisperModelMetadata,
        encoderResult: OrtSession.Result,
        requestedLanguage: String?
    ): Pair<String, String?> {
        val crossK = encoderResult.get(0) as OnnxTensor
        val crossV = encoderResult.get(1) as OnnxTensor

        val cacheShape = longArrayOf(
            meta.nTextLayer.toLong(),
            1L,
            meta.nTextCtx.toLong(),
            meta.nTextState.toLong()
        )
        val cacheElements = meta.nTextLayer * meta.nTextCtx * meta.nTextState
        var selfKTensor = OnnxTensor.createTensor(env, FloatBuffer.wrap(FloatArray(cacheElements)), cacheShape)
        var selfVTensor = OnnxTensor.createTensor(env, FloatBuffer.wrap(FloatArray(cacheElements)), cacheShape)
        var ownsSelfCache = true

        val generated = mutableListOf<Int>()
        var detectedLanguage: String? = requestedLanguage

        try {
            var offset = 0L
            val initialPrompt = buildList {
                add(meta.sot)
                if (meta.isMultilingual) {
                    val langTok = requestedLanguage?.let { meta.languageCodeToToken[it] }
                    if (langTok != null) {
                        add(langTok)
                        add(meta.transcribe)
                        add(meta.noTimestamps)
                    }
                } else {
                    add(meta.noTimestamps)
                }
            }

            // If multilingual with AUTO language, run 1-token SOT step first to read language token logits
            val promptTokens = if (meta.isMultilingual && requestedLanguage == null && meta.languageCodeToToken.isNotEmpty()) {
                val sotStep = runSingleSherpaStep(
                    env = env,
                    decoder = decoder,
                    tokens = longArrayOf(meta.sot.toLong()),
                    selfK = selfKTensor,
                    selfV = selfVTensor,
                    crossK = crossK,
                    crossV = crossV,
                    offset = 0L
                )
                val logits = extractLastStepLogits(sotStep.logitsTensor)
                val bestLangToken = pickBestLanguageToken(logits, meta.languageCodeToToken.values)
                detectedLanguage = meta.tokenToLanguageCode[bestLangToken] ?: "en"
                if (ownsSelfCache) {
                    selfKTensor.close()
                    selfVTensor.close()
                }
                selfKTensor = sotStep.nextSelfK
                selfVTensor = sotStep.nextSelfV
                ownsSelfCache = false
                sotStep.closeLogitsOnly()
                offset = 1L
                longArrayOf(bestLangToken.toLong(), meta.transcribe.toLong(), meta.noTimestamps.toLong())
            } else {
                initialPrompt.map { it.toLong() }.toLongArray()
            }

            // Prefill prompt tokens
            val prefillStep = runSingleSherpaStep(
                env = env,
                decoder = decoder,
                tokens = promptTokens,
                selfK = selfKTensor,
                selfV = selfVTensor,
                crossK = crossK,
                crossV = crossV,
                offset = offset
            )
            var currentResult: OrtSession.Result? = prefillStep.result
            var nextToken = argMaxSuppressed(
                logits = extractLastStepLogits(prefillStep.logitsTensor),
                meta = meta,
                isFirstToken = true
            )
            if (ownsSelfCache) {
                selfKTensor.close()
                selfVTensor.close()
                ownsSelfCache = false
            }
            selfKTensor = prefillStep.nextSelfK
            selfVTensor = prefillStep.nextSelfV
            offset += promptTokens.size.toLong()

            val maxDecodeTokens = min(192, meta.nTextCtx - offset.toInt() - 2)
            var repeatStreak = 0
            var lastToken = -1

            for (step in 0 until maxDecodeTokens) {
                if (nextToken == meta.eot) break
                generated.add(nextToken)

                if (nextToken == lastToken) {
                    repeatStreak++
                    if (repeatStreak >= 5) break
                } else {
                    repeatStreak = 0
                    lastToken = nextToken
                }

                val stepOut = runSingleSherpaStep(
                    env = env,
                    decoder = decoder,
                    tokens = longArrayOf(nextToken.toLong()),
                    selfK = selfKTensor,
                    selfV = selfVTensor,
                    crossK = crossK,
                    crossV = crossV,
                    offset = offset
                )
                val previousResult = currentResult
                currentResult = stepOut.result
                nextToken = argMaxSuppressed(
                    logits = extractLastStepLogits(stepOut.logitsTensor),
                    meta = meta,
                    isFirstToken = false
                )
                selfKTensor = stepOut.nextSelfK
                selfVTensor = stepOut.nextSelfV
                offset += 1L
                runCatching { previousResult?.close() }
            }
            runCatching { currentResult?.close() }
        } finally {
            if (ownsSelfCache) {
                runCatching { selfKTensor.close() }
                runCatching { selfVTensor.close() }
            }
        }

        val text = tokenizer.decodeTokens(generated, specialTokenFloor = meta.eot)
        return text to detectedLanguage
    }

    private class SherpaDecoderStep(
        val result: OrtSession.Result,
        val logitsTensor: OnnxTensor,
        val nextSelfK: OnnxTensor,
        val nextSelfV: OnnxTensor
    ) {
        fun closeLogitsOnly() {
            // Result owns logitsTensor, nextSelfK, nextSelfV; kept open until next step supersedes cache.
        }
    }

    private fun runSingleSherpaStep(
        env: OrtEnvironment,
        decoder: OrtSession,
        tokens: LongArray,
        selfK: OnnxTensor,
        selfV: OnnxTensor,
        crossK: OnnxTensor,
        crossV: OnnxTensor,
        offset: Long
    ): SherpaDecoderStep {
        val tokensTensor = OnnxTensor.createTensor(
            env,
            LongBuffer.wrap(tokens),
            longArrayOf(1L, tokens.size.toLong())
        )
        val offsetTensor = OnnxTensor.createTensor(
            env,
            LongBuffer.wrap(longArrayOf(offset)),
            longArrayOf(1L)
        )
        return try {
            val inputs = mapOf(
                "tokens" to tokensTensor,
                "in_n_layer_self_k_cache" to selfK,
                "in_n_layer_self_v_cache" to selfV,
                "n_layer_cross_k" to crossK,
                "n_layer_cross_v" to crossV,
                "offset" to offsetTensor
            )
            val result = decoder.run(inputs)
            SherpaDecoderStep(
                result = result,
                logitsTensor = result.get(0) as OnnxTensor,
                nextSelfK = result.get(1) as OnnxTensor,
                nextSelfV = result.get(2) as OnnxTensor
            )
        } finally {
            runCatching { tokensTensor.close() }
            runCatching { offsetTensor.close() }
        }
    }

    /**
     * Supports HuggingFace/Optimum Whisper ONNX decoders:
     * - Merged KV-cache decoders (`input_ids`, `encoder_hidden_states`, `use_cache_branch`, `past_key_values.*`)
     *   such as Oriserve Hinglish Swift/Apex ONNX
     * - Stateless decoders (`input_ids`, `encoder_hidden_states`)
     */
    private fun runStandardDecoder(
        env: OrtEnvironment,
        decoder: OrtSession,
        tokenizer: WhisperTokenDecoder,
        meta: WhisperModelMetadata,
        encoderResult: OrtSession.Result,
        requestedLanguage: String?
    ): Pair<String, String?> {
        val hiddenStates = encoderResult.get(0) as OnnxTensor
        val inputNames = decoder.inputNames
        val tokenInputName = inputNames.firstOrNull { it.contains("token") || it.contains("input_id") } ?: "input_ids"
        val encStateName = inputNames.firstOrNull {
            it.contains("encoder_hidden", ignoreCase = true) ||
                (it != tokenInputName && !it.startsWith("past_key_values") && it != "use_cache_branch")
        } ?: "encoder_hidden_states"
        val hasUseCacheBranch = inputNames.contains("use_cache_branch")
        val pastInputNames = inputNames.filter { it.startsWith("past_key_values.") }.sorted()

        val seq = mutableListOf(meta.sot)
        if (meta.isMultilingual) {
            val langTok = requestedLanguage?.let { meta.languageCodeToToken[it] } ?: meta.languageCodeToToken["en"]
            if (langTok != null) seq.add(langTok)
            seq.add(meta.transcribe)
        }
        seq.add(meta.noTimestamps)
        val promptLen = seq.size

        // Fast merged KV-cache decoder path (HuggingFace Optimum `decoder_model_merged*.onnx`)
        if (pastInputNames.isNotEmpty()) {
            val outputNames = decoder.outputNames.toList()
            val presentOutputIndexByPastName = LinkedHashMap<String, Int>()
            outputNames.forEachIndexed { idx, outName ->
                if (outName.startsWith("present.")) {
                    val pastKey = outName.replaceFirst("present.", "past_key_values.")
                    presentOutputIndexByPastName[pastKey] = idx
                }
            }

            // Build zero-length dummy past tensors matching each input's static [1, numHeads, 0, headDim] shape
            val emptyPastTensors = LinkedHashMap<String, OnnxTensor>()
            val inputInfoMap = decoder.inputInfo
            try {
                for (pastName in pastInputNames) {
                    val tInfo = inputInfoMap[pastName]?.info as? ai.onnxruntime.TensorInfo
                    val rawShape = tInfo?.shape
                    val numHeads = rawShape?.getOrNull(1)?.takeIf { it > 0L } ?: 6L
                    val headDim = rawShape?.getOrNull(3)?.takeIf { it > 0L } ?: 64L
                    val shape = longArrayOf(1L, numHeads, 0L, headDim)
                    emptyPastTensors[pastName] = OnnxTensor.createTensor(env, FloatBuffer.allocate(0), shape)
                }

                var step0Result: OrtSession.Result? = null
                var prevStepResult: OrtSession.Result? = null
                val generated = mutableListOf<Int>()
                var repeatStreak = 0
                var lastToken = -1

                try {
                    val maxSteps = 140
                    for (step in 0 until maxSteps) {
                        val isPrefill = step == 0
                        val stepTokens = if (isPrefill || !hasUseCacheBranch) {
                            seq.map { it.toLong() }.toLongArray()
                        } else {
                            longArrayOf(seq.last().toLong())
                        }

                        val tokensTensor = OnnxTensor.createTensor(
                            env,
                            LongBuffer.wrap(stepTokens),
                            longArrayOf(1L, stepTokens.size.toLong())
                        )
                        val useCacheTensor = if (hasUseCacheBranch) {
                            OnnxTensor.createTensor(env, booleanArrayOf(!isPrefill))
                        } else null

                        val inputs = LinkedHashMap<String, OnnxTensor>()
                        inputs[tokenInputName] = tokensTensor
                        if (inputNames.contains(encStateName)) {
                            inputs[encStateName] = hiddenStates
                        }
                        if (useCacheTensor != null) {
                            inputs["use_cache_branch"] = useCacheTensor
                        }

                        for (pastName in pastInputNames) {
                            val isEncoderKv = pastName.contains(".encoder.")
                            val mappedIdx = presentOutputIndexByPastName[pastName]
                            val cachedTensor = when {
                                isPrefill || mappedIdx == null -> emptyPastTensors[pastName]
                                isEncoderKv -> step0Result?.get(mappedIdx) as? OnnxTensor ?: emptyPastTensors[pastName]
                                else -> prevStepResult?.get(mappedIdx) as? OnnxTensor ?: emptyPastTensors[pastName]
                            }
                            if (cachedTensor != null) {
                                inputs[pastName] = cachedTensor
                            }
                        }

                        var currentResult: OrtSession.Result? = null
                        try {
                            currentResult = decoder.run(inputs)
                            val logits = extractLastStepLogits(currentResult.get(0) as OnnxTensor)
                            val next = argMaxSuppressed(logits, meta, isFirstToken = isPrefill)
                            if (next == meta.eot) {
                                runCatching { currentResult.close() }
                                break
                            }
                            seq.add(next)
                            generated.add(next)

                            if (next == lastToken) {
                                repeatStreak++
                                if (repeatStreak >= 5) {
                                    runCatching { currentResult.close() }
                                    break
                                }
                            } else {
                                repeatStreak = 0
                                lastToken = next
                            }

                            if (isPrefill) {
                                step0Result = currentResult
                                prevStepResult = currentResult
                            } else {
                                val toClose = prevStepResult
                                prevStepResult = currentResult
                                if (toClose != null && toClose !== step0Result) {
                                    runCatching { toClose.close() }
                                }
                            }
                        } catch (e: Throwable) {
                            runCatching { currentResult?.close() }
                            throw e
                        } finally {
                            runCatching { tokensTensor.close() }
                            runCatching { useCacheTensor?.close() }
                        }
                    }
                } finally {
                    if (prevStepResult != null && prevStepResult !== step0Result) {
                        runCatching { prevStepResult.close() }
                    }
                    runCatching { step0Result?.close() }
                }

                return tokenizer.decodeTokens(generated, specialTokenFloor = meta.eot) to (requestedLanguage ?: "hi-en")
            } finally {
                emptyPastTensors.values.forEach { runCatching { it.close() } }
            }
        }

        // Stateless decoder path (`input_ids` + `encoder_hidden_states`)
        for (step in 0 until 128) {
            val tokensTensor = OnnxTensor.createTensor(
                env,
                LongBuffer.wrap(seq.map { it.toLong() }.toLongArray()),
                longArrayOf(1L, seq.size.toLong())
            )
            var res: OrtSession.Result? = null
            try {
                res = decoder.run(mapOf(tokenInputName to tokensTensor, encStateName to hiddenStates))
                val logits = extractLastStepLogits(res.get(0) as OnnxTensor)
                val next = argMaxSuppressed(logits, meta, isFirstToken = step == 0)
                if (next == meta.eot) break
                seq.add(next)
            } finally {
                runCatching { res?.close() }
                runCatching { tokensTensor.close() }
            }
        }
        val generated = seq.drop(promptLen)
        return tokenizer.decodeTokens(generated, specialTokenFloor = meta.eot) to requestedLanguage
    }

    private fun extractLastStepLogits(logitsTensor: OnnxTensor): FloatArray {
        val shape = logitsTensor.info.shape
        val vocabSize = shape.last().toInt()
        val seqLen = if (shape.size >= 2) shape[shape.size - 2].toInt() else 1
        val buffer = logitsTensor.floatBuffer
        val start = ((seqLen - 1) * vocabSize).coerceAtLeast(0)
        val out = FloatArray(vocabSize)
        buffer.position(start)
        buffer.get(out, 0, min(vocabSize, buffer.remaining()))
        return out
    }

    private fun pickBestLanguageToken(logits: FloatArray, langTokens: Collection<Int>): Int {
        var bestId = langTokens.firstOrNull() ?: 50259
        var bestScore = Float.NEGATIVE_INFINITY
        for (id in langTokens) {
            if (id in logits.indices && logits[id] > bestScore) {
                bestScore = logits[id]
                bestId = id
            }
        }
        return bestId
    }

    private fun argMaxSuppressed(
        logits: FloatArray,
        meta: WhisperModelMetadata,
        isFirstToken: Boolean
    ): Int {
        var bestId = meta.eot
        var bestScore = Float.NEGATIVE_INFINITY
        for (i in logits.indices) {
            // Suppress timestamp tokens & special prompt tokens other than EOT
            if (i > meta.eot) continue
            if (isFirstToken && i == meta.eot) continue
            val v = logits[i]
            if (v > bestScore) {
                bestScore = v
                bestId = i
            }
        }
        return bestId
    }

    private fun releaseSessionsLocked() {
        runCatching { encoderSession?.close() }
        runCatching { decoderSession?.close() }
        encoderSession = null
        decoderSession = null
        tokenDecoder = null
        metadata = null
        loadedKey = null
    }

    override fun close() {
        synchronized(lock) {
            releaseSessionsLocked()
        }
    }

    companion object {
        private const val MAX_WHISPER_CHUNK_US = 26_000_000L

        /**
         * Resolves a complete installed Whisper ONNX model pack (encoder + decoder + tokens/vocab)
         * from a directory under `filesDir/models/<modelId>/` (including nested `onnx/` folders).
         */
        fun resolveModelFiles(modelId: String, displayName: String, packDir: File): WhisperModelFiles? {
            if (!packDir.exists() || !packDir.isDirectory) return null
            val files = packDir.walkTopDown()
                .maxDepth(3)
                .filter { it.isFile && it.length() > 0L && !it.name.endsWith(".part") }
                .toList()
            if (files.isEmpty()) return null

            val onnxFiles = files.filter { it.name.endsWith(".onnx", ignoreCase = true) }
            val encoder = onnxFiles.firstOrNull { it.name.contains("encoder", ignoreCase = true) }
                ?: return null
            val decoder = onnxFiles.firstOrNull {
                it.name.contains("decoder", ignoreCase = true) && it.name.contains("merged", ignoreCase = true)
            } ?: onnxFiles.firstOrNull {
                it.name.contains("decoder_with_past", ignoreCase = true)
            } ?: onnxFiles.firstOrNull {
                it.name.contains("decoder", ignoreCase = true)
            } ?: return null

            val tokens = files.firstOrNull {
                it.name.contains("tokens", ignoreCase = true) && it.name.endsWith(".txt", ignoreCase = true)
            } ?: files.firstOrNull {
                it.name.equals("tokenizer.json", ignoreCase = true) ||
                    it.name.equals("vocab.json", ignoreCase = true) ||
                    (it.name.contains("vocab", ignoreCase = true) && it.name.endsWith(".json", ignoreCase = true))
            } ?: return null

            return WhisperModelFiles(
                modelId = modelId,
                displayName = displayName,
                encoderFile = encoder,
                decoderFile = decoder,
                tokensFile = tokens
            )
        }

        /**
         * Returns true if a directory contains at least one Whisper encoder `.onnx` file
         * but is missing companion decoder/tokenizer files (e.g. partial marketplace download).
         */
        fun hasPartialEncoderWithoutCompanions(packDir: File): Boolean {
            if (!packDir.exists() || !packDir.isDirectory) return false
            val files = packDir.walkTopDown()
                .maxDepth(3)
                .filter { it.isFile && it.length() > 0L && !it.name.endsWith(".part") }
                .toList()
            val hasEncoder = files.any {
                it.name.contains("encoder", ignoreCase = true) && it.name.endsWith(".onnx", ignoreCase = true)
            }
            return hasEncoder && resolveModelFiles("check", "check", packDir) == null
        }

        internal fun resolveExpectedMelBins(
            encoderShapeDim1: Long?,
            modelId: String,
            encoderFileName: String
        ): Int {
            if (encoderShapeDim1 != null && encoderShapeDim1 in 40L..256L) {
                return encoderShapeDim1.toInt()
            }
            val combined = "$modelId $encoderFileName".lowercase()
            return if (
                combined.contains("apex") ||
                combined.contains("large-v3") ||
                combined.contains("large_v3") ||
                combined.contains("turbo") ||
                combined.contains("v3")
            ) {
                WhisperAudioFrontend.N_MELS_V3
            } else {
                WhisperAudioFrontend.N_MELS
            }
        }

        internal fun parseModelMetadata(
            encoder: OrtSession,
            tokenizer: WhisperTokenDecoder,
            encoderFileName: String,
            modelId: String = ""
        ): WhisperModelMetadata {
            val map = runCatching { encoder.metadata.customMetadata }.getOrDefault(emptyMap())
            val firstInputInfo = runCatching {
                val encInputName = encoder.inputNames.firstOrNull()
                val nodeInfo = encInputName?.let { encoder.inputInfo[it] }
                (nodeInfo?.info as? ai.onnxruntime.TensorInfo)?.shape?.getOrNull(1)
            }.getOrNull()
            val nMels = map["n_mels"]?.toIntOrNull()
                ?: resolveExpectedMelBins(firstInputInfo, modelId, encoderFileName)

            val combinedName = "$modelId $encoderFileName".lowercase()
            val isApexOrLarge = combinedName.contains("apex") || combinedName.contains("large") || nMels == WhisperAudioFrontend.N_MELS_V3
            val isSmall = combinedName.contains("small") || combinedName.contains("swift")
            val isEnglishOnly = encoderFileName.contains(".en", ignoreCase = true) ||
                map["is_multilingual"]?.equals("0") == true ||
                map["is_multilingual"]?.equals("false", ignoreCase = true) == true

            val nTextLayer = map["n_text_layer"]?.toIntOrNull()
                ?: when {
                    isApexOrLarge -> 4 // Whisper Large-v3-Turbo / Apex distilled 4-layer decoder
                    isSmall -> 12
                    else -> 4
                }
            val nTextCtx = map["n_text_ctx"]?.toIntOrNull() ?: 448
            val nTextState = map["n_text_state"]?.toIntOrNull()
                ?: when {
                    isApexOrLarge -> 1280
                    isSmall -> 768
                    else -> 384
                }
            val eot = map["eot"]?.toIntOrNull()
                ?: tokenizer.findTokenId("<|endoftext|>")
                ?: if (isEnglishOnly) 50256 else 50257
            val sot = map["sot"]?.toIntOrNull()
                ?: tokenizer.findTokenId("<|startoftranscript|>")
                ?: if (isEnglishOnly) 50257 else 50258
            val transcribe = map["transcribe"]?.toIntOrNull()
                ?: tokenizer.findTokenId("<|transcribe|>")
                ?: 50359
            val noTimestamps = map["no_timestamps"]?.toIntOrNull()
                ?: tokenizer.findTokenId("<|notimestamps|>")
                ?: if (isEnglishOnly) 50362 else if (nMels == WhisperAudioFrontend.N_MELS_V3) 50364 else 50363

            val codeToTok = LinkedHashMap<String, Int>()
            val tokToCode = LinkedHashMap<Int, String>()
            val rawCodes = map["all_language_codes"]?.split(",")?.map { it.trim() }.orEmpty()
            val rawToks = map["all_language_tokens"]?.split(",")?.mapNotNull { it.trim().toIntOrNull() }.orEmpty()
            if (rawCodes.isNotEmpty() && rawCodes.size == rawToks.size) {
                for (i in rawCodes.indices) {
                    codeToTok[rawCodes[i]] = rawToks[i]
                    tokToCode[rawToks[i]] = rawCodes[i]
                }
            } else if (!isEnglishOnly) {
                // Standard OpenAI Whisper multilingual language tokens
                val defaults = mapOf(
                    "en" to 50259,
                    "es" to 50262,
                    "fr" to 50265,
                    "hi" to 50276,
                    "ta" to 50287,
                    "bn" to 50302,
                    "mr" to 50320
                )
                defaults.forEach { (code, id) ->
                    val resolved = tokenizer.findTokenId("<|$code|>") ?: id
                    codeToTok[code] = resolved
                    tokToCode[resolved] = code
                }
            }

            return WhisperModelMetadata(
                nTextLayer = nTextLayer,
                nTextCtx = nTextCtx,
                nTextState = nTextState,
                sot = sot,
                eot = eot,
                transcribe = transcribe,
                noTimestamps = noTimestamps,
                isMultilingual = !isEnglishOnly,
                languageCodeToToken = codeToTok,
                tokenToLanguageCode = tokToCode,
                nMels = nMels
            )
        }

        internal fun resolveRequestedLanguageCode(
            language: AsrLanguage,
            meta: WhisperModelMetadata
        ): String? {
            if (!meta.isMultilingual) return "en"
            return when (language) {
                AsrLanguage.AUTO -> null
                AsrLanguage.HINGLISH -> "hi"
                else -> language.code.takeIf { meta.languageCodeToToken.containsKey(it) }
            }
        }

        /**
         * Groups VAD speech segments into <= 26-second Whisper decoding windows with small padding,
         * or falls back to contiguous 25-second windows when audio has steady ambient level.
         */
        internal fun buildTranscriptionChunks(
            pcm: DecodedAudioPcm,
            speechWindows: List<SpeechSegment>
        ): List<SpeechSegment> {
            val totalUs = pcm.durationUs.coerceAtLeast(1_000_000L)
            if (speechWindows.isEmpty()) {
                val fixed = mutableListOf<SpeechSegment>()
                var cursor = 0L
                while (cursor < totalUs) {
                    val end = min(totalUs, cursor + 25_000_000L)
                    fixed.add(SpeechSegment(cursor, end, 0.25f, 0.7f))
                    cursor = end
                }
                return fixed
            }

            val merged = mutableListOf<SpeechSegment>()
            var curStart = (speechWindows.first().startUs - 150_000L).coerceAtLeast(0L)
            var curEnd = (speechWindows.first().endUs + 150_000L).coerceAtMost(totalUs)
            var curRms = speechWindows.first().peakRms
            var curConf = speechWindows.first().confidence

            for (i in 1 until speechWindows.size) {
                val nextStart = (speechWindows[i].startUs - 150_000L).coerceAtLeast(0L)
                val nextEnd = (speechWindows[i].endUs + 150_000L).coerceAtMost(totalUs)
                val gap = nextStart - curEnd
                val combinedDur = nextEnd - curStart
                if (gap <= 1_400_000L && combinedDur <= MAX_WHISPER_CHUNK_US) {
                    curEnd = maxOf(curEnd, nextEnd)
                    curRms = maxOf(curRms, speechWindows[i].peakRms)
                    curConf = maxOf(curConf, speechWindows[i].confidence)
                } else {
                    emitBoundedChunk(merged, curStart, curEnd, curRms, curConf)
                    curStart = nextStart
                    curEnd = nextEnd
                    curRms = speechWindows[i].peakRms
                    curConf = speechWindows[i].confidence
                }
            }
            emitBoundedChunk(merged, curStart, curEnd, curRms, curConf)
            return merged
        }

        private fun emitBoundedChunk(
            out: MutableList<SpeechSegment>,
            startUs: Long,
            endUs: Long,
            rms: Float,
            confidence: Float
        ) {
            var s = startUs
            while (s < endUs) {
                val e = min(endUs, s + MAX_WHISPER_CHUNK_US)
                if (e - s >= 250_000L) {
                    out.add(SpeechSegment(s, e, rms, confidence))
                }
                s = e
            }
        }

        internal fun cleanWhisperText(raw: String): String {
            val cleaned = raw
                .replace(Regex("\\[(BLANK_AUDIO|MUSIC|APPLAUSE|SILENCE|INAUDIBLE)]", RegexOption.IGNORE_CASE), "")
                .replace(Regex("\\((music|applause|laughter|silence)\\)", RegexOption.IGNORE_CASE), "")
                .replace(Regex("\\s+"), " ")
                .trim()
            if (cleaned.length <= 1) return ""
            return cleaned
        }

        internal fun splitIntoReadableCues(
            text: String,
            startUs: Long,
            endUs: Long,
            languageCode: String
        ): List<SubtitleCue> {
            val sentences = text
                .split(Regex("(?<=[.!?।])\\s+"))
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .ifEmpty { listOf(text) }

            // Further split very long sentences into <= 10-word caption lines for clean studio playback
            val segments = sentences.flatMap { sentence ->
                val words = sentence.split(Regex("\\s+")).filter { it.isNotBlank() }
                if (words.size <= 10) listOf(sentence)
                else words.chunked(9).map { it.joinToString(" ") }
            }

            val totalWeight = segments.sumOf { it.length.coerceAtLeast(1) }.toDouble()
            val totalDur = (endUs - startUs).coerceAtLeast(800_000L)
            var cursor = startUs

            return segments.mapIndexed { idx, line ->
                val sliceUs = if (idx == segments.lastIndex) {
                    (endUs - cursor).coerceAtLeast(600_000L)
                } else {
                    ((line.length.coerceAtLeast(1) / totalWeight) * totalDur).toLong().coerceAtLeast(600_000L)
                }
                val cueStart = cursor
                val cueEnd = min(endUs.coerceAtLeast(cueStart + 600_000L), cueStart + sliceUs)
                cursor = cueEnd
                SubtitleCue(
                    id = "whisp_${UUID.randomUUID().toString().take(8)}",
                    startUs = cueStart,
                    endUs = cueEnd,
                    originalText = line,
                    sourceLanguage = languageCode
                )
            }
        }
    }
}

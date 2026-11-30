package com.kimo.core.asr

import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.StandardCharsets

/**
 * Parses sherpa-onnx Whisper `tokens.txt` files (Base64-encoded UTF-8 byte tokens)
 * and decodes autoregressive token ID sequences back into clean Unicode text
 * (including Hindi Devanagari, Marathi, Tamil, Bengali, and Latin scripts).
 */
class WhisperTokenDecoder(
    private val idToBytes: Map<Int, ByteArray>,
    private val tokenTextToId: Map<String, Int>
) {
    val vocabSize: Int get() = idToBytes.size

    fun findTokenId(tokenText: String): Int? = tokenTextToId[tokenText]

    /**
     * Decodes a list of generated Whisper token IDs into UTF-8 text while skipping
     * special control tokens (`<|...|>` and timestamp tokens).
     */
    fun decodeTokens(
        tokenIds: List<Int>,
        specialTokenFloor: Int = DEFAULT_MULTILINGUAL_SOT
    ): String {
        val out = ByteArrayOutputStream()
        for (id in tokenIds) {
            if (id >= specialTokenFloor) continue
            val bytes = idToBytes[id] ?: continue
            // Skip any control token literals if embedded below floor
            if (bytes.size >= 4 &&
                bytes[0] == '<'.code.toByte() &&
                bytes[1] == '|'.code.toByte() &&
                bytes[bytes.size - 2] == '|'.code.toByte() &&
                bytes[bytes.size - 1] == '>'.code.toByte()
            ) {
                continue
            }
            out.write(bytes)
        }
        return String(out.toByteArray(), StandardCharsets.UTF_8)
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    companion object {
        const val DEFAULT_MULTILINGUAL_SOT = 50258
        const val DEFAULT_ENGLISH_SOT = 50257

        fun fromFile(tokensFile: File): WhisperTokenDecoder {
            return fromText(tokensFile.readText(StandardCharsets.UTF_8))
        }

        fun fromText(content: String): WhisperTokenDecoder {
            val idToBytes = HashMap<Int, ByteArray>(52_000)
            val textToId = HashMap<String, Int>(256)

            content.lineSequence().forEach { rawLine ->
                val line = rawLine.trimEnd('\r', '\n')
                if (line.isBlank()) return@forEach
                val lastSep = line.lastIndexOf(' ').takeIf { it > 0 }
                    ?: line.lastIndexOf('\t').takeIf { it > 0 }
                    ?: return@forEach
                val rawToken = line.substring(0, lastSep)
                val id = line.substring(lastSep + 1).trim().toIntOrNull() ?: return@forEach

                val decodedBytes = decodeSherpaTokenBytes(rawToken)
                idToBytes[id] = decodedBytes
                val asText = runCatching { String(decodedBytes, StandardCharsets.UTF_8) }.getOrNull()
                if (asText != null && asText.startsWith("<|") && asText.endsWith("|>")) {
                    textToId[asText] = id
                }
            }
            return WhisperTokenDecoder(idToBytes, textToId)
        }

        /**
         * sherpa-onnx Whisper `tokens.txt` stores Base64-encoded UTF-8 byte sequences for regular tokens
         * and sometimes plain `<|...|>` literals for special tokens.
         */
        internal fun decodeSherpaTokenBytes(rawToken: String): ByteArray {
            if (rawToken.startsWith("<|") && rawToken.endsWith("|>")) {
                return rawToken.toByteArray(StandardCharsets.UTF_8)
            }
            val decoded = decodeBase64Strict(rawToken)
            return decoded ?: rawToken.toByteArray(StandardCharsets.UTF_8)
        }

        /**
         * Pure-Kotlin Base64 decoder (works identically on JVM unit tests & Android API 24+ without android.util.Base64).
         */
        internal fun decodeBase64Strict(input: String): ByteArray? {
            if (input.isEmpty() || input.length % 4 != 0) return null
            var padCount = 0
            if (input.endsWith("==")) padCount = 2 else if (input.endsWith("=")) padCount = 1
            val outLen = (input.length / 4) * 3 - padCount
            if (outLen < 0) return null
            val out = ByteArray(outLen)
            var outIdx = 0
            var i = 0
            while (i < input.length) {
                val c0 = base64Val(input[i])
                val c1 = base64Val(input[i + 1])
                val c2 = if (input[i + 2] == '=') -2 else base64Val(input[i + 2])
                val c3 = if (input[i + 3] == '=') -2 else base64Val(input[i + 3])
                if (c0 < 0 || c1 < 0 || c2 == -1 || c3 == -1) return null
                if (outIdx < outLen) out[outIdx++] = ((c0 shl 2) or (c1 shr 4)).toByte()
                if (c2 >= 0 && outIdx < outLen) out[outIdx++] = (((c1 and 0x0F) shl 4) or (c2 shr 2)).toByte()
                if (c3 >= 0 && outIdx < outLen) out[outIdx++] = (((c2 and 0x03) shl 6) or c3).toByte()
                i += 4
            }
            return out
        }

        private fun base64Val(c: Char): Int = when (c) {
            in 'A'..'Z' -> c.code - 'A'.code
            in 'a'..'z' -> c.code - 'a'.code + 26
            in '0'..'9' -> c.code - '0'.code + 52
            '+' -> 62
            '/' -> 63
            else -> -1
        }
    }
}

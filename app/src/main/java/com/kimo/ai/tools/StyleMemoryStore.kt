package com.kimo.ai.tools

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class StyleMemory(
    val preferences: List<String> = emptyList(),
    val bannedChoices: List<String> = emptyList(),
    val lastUpdatedMs: Long = 0L
)

/**
 * Persistent creator preference store persisted at `context.filesDir/StyleMemory.json`.
 * Mirrors the video-editor-skills `CLAUDE.md` feedback loop on Android so every new
 * Gemini copilot and self-grader session honors creator tastes (e.g. "less red flash",
 * "keep captions high contrast cream").
 */
class StyleMemoryStore(
    private val context: Context
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    private val storageFile: File
        get() = File(context.filesDir, "StyleMemory.json")

    @Synchronized
    fun load(): StyleMemory {
        val file = storageFile
        if (!file.exists()) return StyleMemory()
        return runCatching {
            json.decodeFromString<StyleMemory>(file.readText())
        }.getOrDefault(StyleMemory())
    }

    @Synchronized
    fun recordPreference(preference: String, isAvoidance: Boolean = false): StyleMemory {
        val clean = preference.trim().take(160)
        if (clean.isBlank()) return load()
        val current = load()
        val nextPrefs = if (!isAvoidance) {
            (listOf(clean) + current.preferences.filterNot { it.equals(clean, ignoreCase = true) }).take(24)
        } else {
            current.preferences
        }
        val nextBanned = if (isAvoidance) {
            (listOf(clean) + current.bannedChoices.filterNot { it.equals(clean, ignoreCase = true) }).take(24)
        } else {
            current.bannedChoices
        }
        val updated = current.copy(
            preferences = nextPrefs,
            bannedChoices = nextBanned,
            lastUpdatedMs = System.currentTimeMillis()
        )
        runCatching {
            storageFile.writeText(json.encodeToString(updated))
        }
        return updated
    }

    /**
     * Extracts implicit creator taste corrections from natural chat instructions such as
     * "less red", "no flash", "don't cut pauses", or "always add curved captions".
     */
    @Synchronized
    fun captureFromUserPrompt(prompt: String): StyleMemory {
        val lower = prompt.lowercase()
        var current = load()
        val avoidSignals = listOf("less ", "no ", "don't ", "avoid ", "remove ", "stop using ", "never ")
        if (avoidSignals.any { it in lower } && prompt.length in 5..140) {
            current = recordPreference(prompt.trim(), isAvoidance = true)
        } else if (("always " in lower || "prefer " in lower || "more " in lower) && prompt.length in 6..140) {
            current = recordPreference(prompt.trim(), isAvoidance = false)
        }
        return current
    }

    @Synchronized
    fun clear(): StyleMemory {
        val empty = StyleMemory(lastUpdatedMs = System.currentTimeMillis())
        runCatching {
            if (storageFile.exists()) storageFile.delete()
        }
        return empty
    }

    fun buildPromptSection(): String {
        val mem = load()
        if (mem.preferences.isEmpty() && mem.bannedChoices.isEmpty()) {
            return "Creator Style Memory: No custom overrides saved yet."
        }
        return buildString {
            appendLine("Creator Style Memory (Honor strictly):")
            if (mem.preferences.isNotEmpty()) {
                appendLine("- Preferred choices: ${mem.preferences.joinToString(" | ")}")
            }
            if (mem.bannedChoices.isNotEmpty()) {
                appendLine("- Avoid / banned choices: ${mem.bannedChoices.joinToString(" | ")}")
            }
        }.trim()
    }
}

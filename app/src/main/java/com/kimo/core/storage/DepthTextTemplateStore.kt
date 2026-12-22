package com.kimo.core.storage

import android.content.Context
import android.util.Log
import com.kimo.core.depth.DepthTextTemplate
import com.kimo.core.depth.DepthTextTemplateEngine
import com.kimo.core.model.DepthTypographySpec
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private const val TAG = "DepthTextTemplateStore"

@Serializable
data class DepthTextTemplateLibraryState(
    val favoriteIds: List<String> = emptyList(),
    val recentIds: List<String> = emptyList(),
    val customTemplates: List<DepthTextTemplate> = emptyList()
)

/**
 * Lightweight app-private JSON store for Depth Text favorites, recents, and user-saved custom
 * typography templates. Mirrors [CustomTemplateRepository]'s atomic write pattern.
 */
class DepthTextTemplateStore(
    private val context: Context
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    private val storageFile: File
        get() = File(context.filesDir, "depth_text_templates.json")

    private val _state = MutableStateFlow(readFromDiskSync())
    val state: StateFlow<DepthTextTemplateLibraryState> = _state.asStateFlow()

    suspend fun toggleFavorite(templateId: String) = withContext(Dispatchers.IO) {
        val cur = _state.value
        val nextFavs = if (templateId in cur.favoriteIds) {
            cur.favoriteIds.filterNot { it == templateId }
        } else {
            (listOf(templateId) + cur.favoriteIds).distinct().take(32)
        }
        update(cur.copy(favoriteIds = nextFavs))
    }

    suspend fun markRecent(templateId: String) = withContext(Dispatchers.IO) {
        val cur = _state.value
        val nextRecent = (listOf(templateId) + cur.recentIds.filterNot { it == templateId }).take(12)
        if (nextRecent == cur.recentIds) return@withContext
        update(cur.copy(recentIds = nextRecent))
    }

    suspend fun saveCustomTemplate(name: String, spec: DepthTypographySpec): DepthTextTemplate =
        withContext(Dispatchers.IO) {
            val cur = _state.value
            val id = "custom_${UUID.randomUUID().toString().take(8)}"
            val created = DepthTextTemplateEngine.createCustomTemplate(
                id = id,
                name = name,
                spec = spec,
                number = 26 + cur.customTemplates.size
            )
            val nextCustom = (listOf(created) + cur.customTemplates).take(24)
            val nextRecent = (listOf(created.id) + cur.recentIds.filterNot { it == created.id }).take(12)
            update(cur.copy(customTemplates = nextCustom, recentIds = nextRecent))
            created
        }

    suspend fun deleteCustomTemplate(templateId: String) = withContext(Dispatchers.IO) {
        val cur = _state.value
        update(
            cur.copy(
                customTemplates = cur.customTemplates.filterNot { it.id == templateId },
                favoriteIds = cur.favoriteIds.filterNot { it == templateId },
                recentIds = cur.recentIds.filterNot { it == templateId }
            )
        )
    }

    private fun update(next: DepthTextTemplateLibraryState) {
        _state.value = next
        writeToDiskSync(next)
    }

    private fun readFromDiskSync(): DepthTextTemplateLibraryState {
        val file = storageFile
        if (!file.exists()) return DepthTextTemplateLibraryState()
        return runCatching {
            val raw = file.readText()
            if (raw.isBlank()) DepthTextTemplateLibraryState()
            else json.decodeFromString<DepthTextTemplateLibraryState>(raw)
        }.onFailure { err ->
            Log.w(TAG, "Failed reading depth text template store", err)
        }.getOrDefault(DepthTextTemplateLibraryState())
    }

    private fun writeToDiskSync(state: DepthTextTemplateLibraryState) {
        runCatching {
            val file = storageFile
            file.parentFile?.mkdirs()
            val temp = File(file.parentFile, "${file.name}.tmp")
            temp.writeText(json.encodeToString(state))
            if (!temp.renameTo(file)) {
                file.writeText(json.encodeToString(state))
                temp.delete()
            }
        }.onFailure { err ->
            Log.w(TAG, "Failed saving depth text template store", err)
        }
    }
}

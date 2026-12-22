package com.kimo.core.storage

import android.content.Context
import android.util.Log
import com.kimo.core.visualelements.VisualElement
import com.kimo.core.visualelements.VisualTemplate
import com.kimo.core.visualelements.VisualTemplateLibrary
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

private const val TAG = "VisualElementPresetStore"

@Serializable
data class VisualElementLibraryState(
    val favoriteIds: List<String> = emptyList(),
    val recentIds: List<String> = emptyList(),
    val customTemplates: List<VisualTemplate> = emptyList()
)

/**
 * Lightweight app-private JSON store for B-Roll & Props favorites, recents, and user-saved
 * custom component presets. Matches [DepthTextTemplateStore]'s atomic `.tmp` write pattern.
 */
class VisualElementPresetStore(
    private val context: Context
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    private val storageFile: File
        get() = File(context.filesDir, "visual_element_presets.json")

    private val _state = MutableStateFlow(readFromDiskSync())
    val state: StateFlow<VisualElementLibraryState> = _state.asStateFlow()

    suspend fun toggleFavorite(templateId: String) = withContext(Dispatchers.IO) {
        val cur = _state.value
        val nextFavs = if (templateId in cur.favoriteIds) {
            cur.favoriteIds.filterNot { it == templateId }
        } else {
            (listOf(templateId) + cur.favoriteIds).distinct().take(40)
        }
        update(cur.copy(favoriteIds = nextFavs))
    }

    suspend fun markRecent(templateId: String) = withContext(Dispatchers.IO) {
        val cur = _state.value
        val nextRecent = (listOf(templateId) + cur.recentIds.filterNot { it == templateId }).take(14)
        if (nextRecent == cur.recentIds) return@withContext
        update(cur.copy(recentIds = nextRecent))
    }

    suspend fun saveCustomPreset(name: String, element: VisualElement): VisualTemplate =
        withContext(Dispatchers.IO) {
            val cur = _state.value
            val id = "vcustom_${UUID.randomUUID().toString().take(8)}"
            val created = VisualTemplateLibrary.createCustomTemplate(
                id = id,
                name = name,
                element = element,
                number = 31 + cur.customTemplates.size
            )
            val nextCustom = (listOf(created) + cur.customTemplates).take(24)
            val nextRecent = (listOf(created.id) + cur.recentIds.filterNot { it == created.id }).take(14)
            update(cur.copy(customTemplates = nextCustom, recentIds = nextRecent))
            created
        }

    suspend fun deleteCustomPreset(templateId: String) = withContext(Dispatchers.IO) {
        val cur = _state.value
        update(
            cur.copy(
                customTemplates = cur.customTemplates.filterNot { it.id == templateId },
                favoriteIds = cur.favoriteIds.filterNot { it == templateId },
                recentIds = cur.recentIds.filterNot { it == templateId }
            )
        )
    }

    private fun update(next: VisualElementLibraryState) {
        _state.value = next
        writeToDiskSync(next)
    }

    private fun readFromDiskSync(): VisualElementLibraryState {
        val file = storageFile
        if (!file.exists()) return VisualElementLibraryState()
        return runCatching {
            val raw = file.readText()
            if (raw.isBlank()) VisualElementLibraryState()
            else json.decodeFromString<VisualElementLibraryState>(raw)
        }.onFailure { err ->
            Log.w(TAG, "Failed reading visual element presets", err)
        }.getOrDefault(VisualElementLibraryState())
    }

    private fun writeToDiskSync(state: VisualElementLibraryState) {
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
            Log.w(TAG, "Failed saving visual element presets", err)
        }
    }
}

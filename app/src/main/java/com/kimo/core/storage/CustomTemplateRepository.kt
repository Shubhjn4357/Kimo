package com.kimo.core.storage

import android.content.Context
import android.util.Log
import com.kimo.core.model.ColorGradeSpec
import com.kimo.core.model.DepthTypographySpec
import com.kimo.core.model.MotionTemplatePreset
import com.kimo.core.model.SubtitleStyleSpec
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private const val TAG = "CustomTemplateRepo"

@Serializable
data class SavedCustomTemplate(
    val preset: MotionTemplatePreset,
    val depthTypography: DepthTypographySpec = DepthTypographySpec(),
    val colorGrade: ColorGradeSpec? = null,
    val subtitleStyle: SubtitleStyleSpec? = null,
    val createdAtMs: Long = System.currentTimeMillis()
)

/**
 * Persists user-saved custom studio looks & behind-subject typography templates locally in
 * app-private JSON storage so they appear at the front of the 9:16 stacked Templates carousel.
 */
class CustomTemplateRepository(
    private val context: Context
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    private val storageFile: File
        get() = File(context.filesDir, "custom_templates.json")

    private val _customTemplates = MutableStateFlow<List<SavedCustomTemplate>>(readFromDiskSync())
    val customTemplates: StateFlow<List<SavedCustomTemplate>> = _customTemplates.asStateFlow()

    suspend fun saveTemplate(template: SavedCustomTemplate) = withContext(Dispatchers.IO) {
        val current = _customTemplates.value
        val updated = listOf(template) + current.filterNot { it.preset.id == template.preset.id }
        val bounded = updated.take(24)
        _customTemplates.value = bounded
        writeToDiskSync(bounded)
    }

    suspend fun deleteTemplate(presetId: String) = withContext(Dispatchers.IO) {
        val updated = _customTemplates.value.filterNot { it.preset.id == presetId }
        _customTemplates.value = updated
        writeToDiskSync(updated)
    }

    fun findByPresetId(presetId: String): SavedCustomTemplate? =
        _customTemplates.value.firstOrNull { it.preset.id == presetId }

    private fun readFromDiskSync(): List<SavedCustomTemplate> {
        val file = storageFile
        if (!file.exists()) return emptyList()
        return runCatching {
            val raw = file.readText()
            if (raw.isBlank()) emptyList() else json.decodeFromString<List<SavedCustomTemplate>>(raw)
        }.onFailure { err ->
            Log.w(TAG, "Failed reading custom templates JSON", err)
        }.getOrDefault(emptyList())
    }

    private fun writeToDiskSync(list: List<SavedCustomTemplate>) {
        runCatching {
            val file = storageFile
            file.parentFile?.mkdirs()
            val temp = File(file.parentFile, "${file.name}.tmp")
            temp.writeText(json.encodeToString(list))
            if (!temp.renameTo(file)) {
                file.writeText(json.encodeToString(list))
                temp.delete()
            }
        }.onFailure { err ->
            Log.w(TAG, "Failed saving custom templates JSON", err)
        }
    }
}

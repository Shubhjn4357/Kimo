package com.kimo.core.storage

import android.content.Context
import android.net.Uri
import com.kimo.core.model.BrandKitSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

data class BrandColorSwatch(
    val id: String,
    val label: String,
    val colorHex: Long
)

class BrandKitRepository(private val context: Context) {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val brandDir: File by lazy {
        File(context.filesDir, "brand_kit").apply { mkdirs() }
    }
    private val specFile: File by lazy {
        File(brandDir, "default_brand_kit.json")
    }

    private val _defaultBrandKit = MutableStateFlow(loadSync())
    val defaultBrandKit: StateFlow<BrandKitSpec> = _defaultBrandKit.asStateFlow()

    private fun loadSync(): BrandKitSpec {
        if (!specFile.exists()) return BrandKitSpec()
        return runCatching {
            json.decodeFromString<BrandKitSpec>(specFile.readText())
        }.getOrDefault(BrandKitSpec())
    }

    suspend fun saveDefaultBrandKit(spec: BrandKitSpec) = withContext(Dispatchers.IO) {
        val tmp = File(brandDir, "default_brand_kit.json.tmp")
        tmp.writeText(json.encodeToString(spec))
        if (!tmp.renameTo(specFile)) {
            tmp.copyTo(specFile, overwrite = true)
            tmp.delete()
        }
        _defaultBrandKit.value = spec
    }

    /**
     * Copies a user-picked brand logo image (via zero-permission Photo Picker) into app-private
     * brand_kit storage so it stays available offline across projects without storage permissions.
     */
    suspend fun importBrandLogo(uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val outFile = File(brandDir, "brand_logo_${System.currentTimeMillis()}.png")
            context.contentResolver.openInputStream(uri)?.use { input ->
                outFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            if (outFile.exists() && outFile.length() > 0L) outFile.absolutePath else null
        }.getOrNull()
    }

    companion object {
        val colorSwatches: List<BrandColorSwatch> = listOf(
            BrandColorSwatch("ice_cyan", "Ice Cyan", 0xFFBCE3FA),
            BrandColorSwatch("mint_glow", "Mint Glow", 0xFFA8F0D8),
            BrandColorSwatch("lavender", "Lavender", 0xFFB8B5FF),
            BrandColorSwatch("warm_amber", "Amber Gold", 0xFFFFCA6A),
            BrandColorSwatch("coral", "Studio Coral", 0xFFFF7A85),
            BrandColorSwatch("studio_white", "Pure White", 0xFFF4F7FB)
        )

        val fontOptions: List<Pair<String, String>> = listOf(
            "space_grotesk" to "Space Grotesk",
            "plus_jakarta" to "Plus Jakarta Sans",
            "inter" to "Inter",
            "poppins" to "Poppins",
            "montserrat" to "Montserrat",
            "playfair_display" to "Playfair Display",
            "bebas_neue" to "Bebas Neue",
            "syne" to "Syne",
            "caveat" to "Caveat",
            "jetbrains_mono" to "JetBrains Mono",
            "noto_devanagari" to "Devanagari Clean"
        )

        fun displayNameForFont(fontKey: String): String {
            return com.kimo.core.fonts.FontCatalogRepository.findEntry(fontKey)?.displayName
                ?: fontOptions.firstOrNull { it.first == fontKey }?.second
                ?: fontKey
        }
    }
}

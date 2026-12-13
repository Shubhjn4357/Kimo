package com.kimo.core.storage

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Color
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
import java.util.UUID
import kotlin.math.abs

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
    private val profilesFile: File by lazy {
        File(brandDir, "brand_profiles.json")
    }

    private val _defaultBrandKit = MutableStateFlow(loadSync())
    val defaultBrandKit: StateFlow<BrandKitSpec> = _defaultBrandKit.asStateFlow()

    private val _brandProfiles = MutableStateFlow(loadProfilesSync(_defaultBrandKit.value))
    val brandProfiles: StateFlow<List<BrandKitSpec>> = _brandProfiles.asStateFlow()

    private fun loadSync(): BrandKitSpec {
        if (!specFile.exists()) return BrandKitSpec()
        return runCatching {
            json.decodeFromString<BrandKitSpec>(specFile.readText())
        }.getOrDefault(BrandKitSpec())
    }

    private fun loadProfilesSync(defaultKit: BrandKitSpec): List<BrandKitSpec> {
        val loaded = if (profilesFile.exists()) {
            runCatching {
                json.decodeFromString<List<BrandKitSpec>>(profilesFile.readText())
            }.getOrDefault(emptyList())
        } else {
            emptyList()
        }
        return if (loaded.isEmpty()) {
            listOf(defaultKit)
        } else {
            loaded
        }
    }

    private fun persistProfilesSync(profiles: List<BrandKitSpec>) {
        val tmp = File(brandDir, "brand_profiles.json.tmp")
        tmp.writeText(json.encodeToString(profiles))
        if (!tmp.renameTo(profilesFile)) {
            tmp.copyTo(profilesFile, overwrite = true)
            tmp.delete()
        }
        _brandProfiles.value = profiles
    }

    suspend fun saveDefaultBrandKit(spec: BrandKitSpec) = withContext(Dispatchers.IO) {
        val tmp = File(brandDir, "default_brand_kit.json.tmp")
        tmp.writeText(json.encodeToString(spec))
        if (!tmp.renameTo(specFile)) {
            tmp.copyTo(specFile, overwrite = true)
            tmp.delete()
        }
        _defaultBrandKit.value = spec

        // Keep matching profile in sync inside multi-brand profiles list
        val current = _brandProfiles.value
        val updated = if (current.any { it.id == spec.id }) {
            current.map { if (it.id == spec.id) spec else it }
        } else {
            (listOf(spec) + current).take(12)
        }
        persistProfilesSync(updated)
    }

    suspend fun saveBrandProfile(spec: BrandKitSpec, createNew: Boolean = false): BrandKitSpec =
        withContext(Dispatchers.IO) {
            val normalized = if (createNew || spec.id.isBlank()) {
                spec.copy(id = "brand_${UUID.randomUUID().toString().take(8)}")
            } else {
                spec
            }
            val current = _brandProfiles.value
            val updated = if (current.any { it.id == normalized.id }) {
                current.map { if (it.id == normalized.id) normalized else it }
            } else {
                (current + normalized).take(12)
            }
            persistProfilesSync(updated)
            normalized
        }

    suspend fun deleteBrandProfile(profileId: String) = withContext(Dispatchers.IO) {
        val current = _brandProfiles.value
        if (current.size <= 1) return@withContext
        val updated = current.filterNot { it.id == profileId }
        if (updated.isNotEmpty()) {
            persistProfilesSync(updated)
        }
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

        /**
         * Offline dominant brand color extractor: samples a scaled-down logo image, buckets opaque
         * chromatic pixels by 12-hue slices, and returns a contrasting (primary, secondary) hex pair.
         */
        fun extractBrandColorsFromImage(filePath: String): Pair<Long, Long>? {
            val file = File(filePath)
            if (!file.exists() || file.length() <= 0L) return null
            val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
            val bmp = runCatching { BitmapFactory.decodeFile(file.absolutePath, opts) }.getOrNull()
                ?: return null
            return try {
                val buckets = HashMap<Int, MutableList<Int>>()
                val hsv = FloatArray(3)
                val stepX = (bmp.width / 28).coerceAtLeast(1)
                val stepY = (bmp.height / 28).coerceAtLeast(1)
                var y = 0
                while (y < bmp.height) {
                    var x = 0
                    while (x < bmp.width) {
                        val px = bmp.getPixel(x, y)
                        if (Color.alpha(px) >= 160) {
                            Color.colorToHSV(px, hsv)
                            val sat = hsv[1]
                            val value = hsv[2]
                            // Skip near-black and washed-out white background pixels
                            if (sat >= 0.18f && value in 0.16f..0.98f) {
                                val hueBucket = ((hsv[0] / 30f).toInt()).coerceIn(0, 11)
                                buckets.getOrPut(hueBucket) { mutableListOf() }.add(px)
                            }
                        }
                        x += stepX
                    }
                    y += stepY
                }
                if (buckets.isEmpty()) return null
                val sortedBuckets = buckets.entries.sortedByDescending { it.value.size }
                val primaryColor = averageOpaqueColor(sortedBuckets.first().value)
                val primaryHueBucket = sortedBuckets.first().key
                val secondaryEntry = sortedBuckets.drop(1).firstOrNull { entry ->
                    val hueDist = minOf(
                        abs(entry.key - primaryHueBucket),
                        12 - abs(entry.key - primaryHueBucket)
                    )
                    hueDist >= 2
                } ?: sortedBuckets.drop(1).firstOrNull()

                val secondaryColor = if (secondaryEntry != null) {
                    averageOpaqueColor(secondaryEntry.value)
                } else {
                    // Derive harmonious bright complementary accent when logo is monochrome
                    Color.colorToHSV(primaryColor, hsv)
                    hsv[0] = (hsv[0] + 45f) % 360f
                    hsv[1] = (hsv[1] * 0.85f).coerceIn(0.35f, 0.95f)
                    hsv[2] = (hsv[2] + 0.18f).coerceIn(0.65f, 0.98f)
                    Color.HSVToColor(0xFF, hsv)
                }

                val primaryHex = 0xFF000000L or (primaryColor.toLong() and 0x00FFFFFFL)
                val secondaryHex = 0xFF000000L or (secondaryColor.toLong() and 0x00FFFFFFL)
                primaryHex to secondaryHex
            } finally {
                if (!bmp.isRecycled) bmp.recycle()
            }
        }

        private fun averageOpaqueColor(pixels: List<Int>): Int {
            var r = 0L
            var g = 0L
            var b = 0L
            for (px in pixels) {
                r += Color.red(px)
                g += Color.green(px)
                b += Color.blue(px)
            }
            val n = pixels.size.coerceAtLeast(1)
            return Color.rgb((r / n).toInt(), (g / n).toInt(), (b / n).toInt())
        }
    }
}

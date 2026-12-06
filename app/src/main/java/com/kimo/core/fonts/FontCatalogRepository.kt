package com.kimo.core.fonts

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import androidx.annotation.FontRes
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.core.content.res.ResourcesCompat
import com.kimo.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

@Serializable
enum class FontCatalogCategory(val label: String) {
    ALL("All"),
    SANS("Sans"),
    SERIF("Serif"),
    DISPLAY("Display"),
    HANDWRITING("Script"),
    MONOSPACE("Mono"),
    DEVANAGARI("Devanagari"),
    CUSTOM("Imported")
}

@Serializable
data class FontCatalogEntry(
    val key: String,
    val displayName: String,
    val category: FontCatalogCategory,
    val weights: List<Int> = listOf(400, 600, 700),
    val widths: List<String> = listOf("Normal"),
    val hasItalic: Boolean = false,
    val variableAxes: List<String> = emptyList(),
    @FontRes val bundledResId: Int? = null,
    @FontRes val categoryFallbackResId: Int = R.font.plus_jakarta_sans,
    val googleFontFamilyName: String = displayName,
    val previewSample: String = "Creator Studio 2027",
    val isCustomImported: Boolean = false,
    val customFilePath: String? = null
) {
    val isBundled: Boolean get() = bundledResId != null
}

@Serializable
private data class FontPrefsSnapshot(
    val favoriteKeys: Set<String> = emptySet(),
    val customFonts: List<FontCatalogEntry> = emptyList()
)

/**
 * Searchable 216+ Google Fonts & custom `.ttf`/`.otf` catalog with category filtering, favorites,
 * category-matched offline fallback fonts, on-demand OkHttp `.ttf` caching to `filesDir/fonts/`,
 * and unified Compose + Android Canvas `Typeface` resolution (MP4 export parity).
 */
class FontCatalogRepository(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    private val fontsDir: File by lazy {
        File(context.filesDir, "fonts").apply { mkdirs() }
    }
    private val prefsFile: File by lazy {
        File(fontsDir, "font_prefs.json")
    }

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    private val _favoriteFontKeys = MutableStateFlow<Set<String>>(emptySet())
    val favoriteFontKeys: StateFlow<Set<String>> = _favoriteFontKeys.asStateFlow()

    private val _customFonts = MutableStateFlow<List<FontCatalogEntry>>(emptyList())
    val customFonts: StateFlow<List<FontCatalogEntry>> = _customFonts.asStateFlow()

    private val _downloadedFontKeys = MutableStateFlow<Set<String>>(emptySet())
    val downloadedFontKeys: StateFlow<Set<String>> = _downloadedFontKeys.asStateFlow()

    init {
        val loaded = loadPrefsSync()
        _favoriteFontKeys.value = loaded.favoriteKeys
        _customFonts.value = loaded.customFonts.filter { entry ->
            entry.customFilePath?.let { File(it).exists() } == true
        }
        refreshDownloadedKeysSync()
    }

    private fun loadPrefsSync(): FontPrefsSnapshot {
        if (!prefsFile.exists()) return FontPrefsSnapshot()
        return runCatching {
            json.decodeFromString<FontPrefsSnapshot>(prefsFile.readText())
        }.getOrDefault(FontPrefsSnapshot())
    }

    private fun savePrefsSync(snapshot: FontPrefsSnapshot) {
        val tmp = File(fontsDir, "font_prefs.json.tmp")
        tmp.writeText(json.encodeToString(snapshot))
        if (!tmp.renameTo(prefsFile)) {
            tmp.copyTo(prefsFile, overwrite = true)
            tmp.delete()
        }
    }

    private fun refreshDownloadedKeysSync() {
        val keys = fontsDir.listFiles()
            ?.filter { it.isFile && (it.extension.equals("ttf", true) || it.extension.equals("otf", true)) && it.length() > 1024L }
            ?.map { it.nameWithoutExtension }
            ?.toSet()
            .orEmpty()
        _downloadedFontKeys.value = keys
    }

    fun cachedFileForKey(fontKey: String): File? {
        val custom = _customFonts.value.firstOrNull { it.key == fontKey }?.customFilePath?.let(::File)
        if (custom != null && custom.exists() && custom.length() > 1024L) return custom
        val ttf = File(fontsDir, "${sanitizeFileKey(fontKey)}.ttf")
        if (ttf.exists() && ttf.length() > 1024L) return ttf
        val otf = File(fontsDir, "${sanitizeFileKey(fontKey)}.otf")
        if (otf.exists() && otf.length() > 1024L) return otf
        return null
    }

    suspend fun toggleFavorite(fontKey: String) = withContext(Dispatchers.IO) {
        val current = _favoriteFontKeys.value.toMutableSet()
        if (!current.add(fontKey)) {
            current.remove(fontKey)
        }
        _favoriteFontKeys.value = current
        savePrefsSync(FontPrefsSnapshot(favoriteKeys = current, customFonts = _customFonts.value))
    }

    suspend fun importCustomFont(uri: Uri, displayNameHint: String? = null): FontCatalogEntry? =
        withContext(Dispatchers.IO) {
            runCatching {
                val rawName = displayNameHint ?: queryDisplayName(uri) ?: "Custom Font"
                val baseName = rawName.substringBeforeLast('.').ifBlank { "Custom Font" }
                val ext = rawName.substringAfterLast('.', "ttf").lowercase().let {
                    if (it == "otf") "otf" else "ttf"
                }
                val safeKey = "custom_${sanitizeFileKey(baseName)}_${System.currentTimeMillis() % 100000}"
                val targetFile = File(fontsDir, "$safeKey.$ext")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    targetFile.outputStream().use { out ->
                        input.copyTo(out)
                    }
                }
                if (!targetFile.exists() || targetFile.length() < 1024L || !isValidFontBinary(targetFile)) {
                    targetFile.delete()
                    return@runCatching null
                }
                // Verify Android can actually parse the font binary
                val parsed = runCatching { Typeface.createFromFile(targetFile) }.getOrNull()
                if (parsed == null) {
                    targetFile.delete()
                    return@runCatching null
                }
                val entry = FontCatalogEntry(
                    key = safeKey,
                    displayName = baseName.replace('_', ' ').replace('-', ' ').trim(),
                    category = FontCatalogCategory.CUSTOM,
                    weights = listOf(400, 700),
                    hasItalic = false,
                    bundledResId = null,
                    categoryFallbackResId = R.font.plus_jakarta_sans,
                    googleFontFamilyName = baseName,
                    isCustomImported = true,
                    customFilePath = targetFile.absolutePath
                )
                val updated = listOf(entry) + _customFonts.value
                _customFonts.value = updated
                savePrefsSync(FontPrefsSnapshot(favoriteKeys = _favoriteFontKeys.value, customFonts = updated))
                invalidateKeyCache(safeKey)
                refreshDownloadedKeysSync()
                entry
            }.getOrNull()
        }

    suspend fun deleteCustomFont(fontKey: String) = withContext(Dispatchers.IO) {
        val removed = _customFonts.value.firstOrNull { it.key == fontKey } ?: return@withContext
        removed.customFilePath?.let { File(it).delete() }
        val updated = _customFonts.value.filterNot { it.key == fontKey }
        _customFonts.value = updated
        savePrefsSync(FontPrefsSnapshot(favoriteKeys = _favoriteFontKeys.value, customFonts = updated))
        invalidateKeyCache(fontKey)
        refreshDownloadedKeysSync()
    }

    /**
     * Downloads an unbundled Google Font `.ttf` on demand into `filesDir/fonts/<key>.ttf`.
     * Uses Google Fonts CSS2 API (with legacy Android UA to obtain raw `.ttf` font URL cleanly)
     * and validates the downloaded binary before swapping caches.
     */
    suspend fun ensureFontCached(fontKey: String): File? = withContext(Dispatchers.IO) {
        cachedFileForKey(fontKey)?.let { return@withContext it }
        val entry = findEntry(fontKey, _customFonts.value) ?: return@withContext null
        if (entry.bundledResId != null) return@withContext null

        val outFile = File(fontsDir, "${sanitizeFileKey(fontKey)}.ttf")
        val tmpFile = File(fontsDir, "${sanitizeFileKey(fontKey)}.ttf.tmp")
        val result = runCatching {
            val encodedFamily = URLEncoder.encode(entry.googleFontFamilyName, "UTF-8")
            val cssUrl = "https://fonts.googleapis.com/css2?family=$encodedFamily:wght@400;700&display=swap"
            val cssReq = Request.Builder()
                .url(cssUrl)
                // Google Fonts serves direct .ttf binary URLs when UA is an Android/Java client rather than woff2 browser UA
                .header("User-Agent", "Mozilla/5.0 (Linux; U; Android 11; en-US) AppleWebKit/534.30 (KHTML, like Gecko)")
                .build()
            val cssText = httpClient.newCall(cssReq).execute().use { resp ->
                if (!resp.isSuccessful) null else resp.body?.string()
            } ?: return@runCatching null

            val urlMatch = Regex("""url\((https://[^)]+\.(?:ttf|otf)[^)]*)\)""")
                .findAll(cssText)
                .map { it.groupValues[1] }
                .lastOrNull()
                ?: Regex("""url\((https://[^)]+)\)""")
                    .findAll(cssText)
                    .map { it.groupValues[1] }
                    .firstOrNull()
                ?: return@runCatching null

            val fontReq = Request.Builder().url(urlMatch).build()
            httpClient.newCall(fontReq).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                resp.body?.byteStream()?.use { input ->
                    tmpFile.outputStream().use { out ->
                        input.copyTo(out)
                    }
                }
            }
            if (!tmpFile.exists() || tmpFile.length() < 1024L || !isValidFontBinary(tmpFile)) {
                tmpFile.delete()
                return@runCatching null
            }
            if (runCatching { Typeface.createFromFile(tmpFile) }.getOrNull() == null) {
                tmpFile.delete()
                return@runCatching null
            }
            if (!tmpFile.renameTo(outFile)) {
                tmpFile.copyTo(outFile, overwrite = true)
                tmpFile.delete()
            }
            invalidateKeyCache(fontKey)
            refreshDownloadedKeysSync()
            outFile
        }.getOrNull()

        if (tmpFile.exists()) tmpFile.delete()
        result
    }

    fun allEntries(): List<FontCatalogEntry> = _customFonts.value + builtInEntries

    private fun queryDisplayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/')

    private fun isValidFontBinary(file: File): Boolean = runCatching {
        file.inputStream().use { ins ->
            val header = ByteArray(4)
            if (ins.read(header) < 4) return false
            val b0 = header[0].toInt() and 0xFF
            val b1 = header[1].toInt() and 0xFF
            val b2 = header[2].toInt() and 0xFF
            val b3 = header[3].toInt() and 0xFF
            // TTF: 0x00 01 00 00 | OTF: 'O','T','T','O' | TrueType collection 'ttcf'
            (b0 == 0x00 && b1 == 0x01 && b2 == 0x00 && b3 == 0x00) ||
                (b0 == 'O'.code && b1 == 'T'.code && b2 == 'T'.code && b3 == 'O'.code) ||
                (b0 == 't'.code && b1 == 't'.code && b2 == 'c'.code && b3 == 'f'.code)
        }
    }.getOrDefault(false)

    companion object {
        private val composeCache = ConcurrentHashMap<String, FontFamily>()
        private val typefaceCache = ConcurrentHashMap<String, Typeface>()

        private fun sanitizeFileKey(key: String): String =
            key.lowercase().replace(Regex("[^a-z0-9_]+"), "_").trim('_').ifBlank { "font" }

        fun invalidateKeyCache(fontKey: String) {
            composeCache.remove(fontKey)
            typefaceCache.remove(fontKey)
        }

        private fun diskFontFile(context: Context, fontKey: String): File? {
            val dir = File(context.filesDir, "fonts")
            if (!dir.exists()) return null
            val safe = sanitizeFileKey(fontKey)
            val ttf = File(dir, "$safe.ttf")
            if (ttf.exists() && ttf.length() > 1024L) return ttf
            val otf = File(dir, "$safe.otf")
            if (otf.exists() && otf.length() > 1024L) return otf
            if (fontKey.startsWith("custom_")) {
                dir.listFiles()?.firstOrNull {
                    it.isFile && it.nameWithoutExtension == safe && it.length() > 1024L
                }?.let { return it }
            }
            return null
        }

        fun findEntry(
            fontKey: String,
            customEntries: List<FontCatalogEntry> = emptyList()
        ): FontCatalogEntry? {
            return customEntries.firstOrNull { it.key == fontKey }
                ?: builtInEntries.firstOrNull { it.key == fontKey }
        }

        fun resolveFallbackResId(fontKey: String): Int {
            val entry = builtInEntries.firstOrNull { it.key == fontKey }
            return entry?.bundledResId ?: entry?.categoryFallbackResId ?: R.font.plus_jakarta_sans
        }

        fun resolveComposeFontFamily(context: Context?, fontKey: String): FontFamily {
            composeCache[fontKey]?.let { return it }
            if (context != null) {
                val diskFile = diskFontFile(context, fontKey)
                if (diskFile != null) {
                    val fileFamily = runCatching {
                        FontFamily(
                            Font(diskFile, FontWeight.Normal),
                            Font(diskFile, FontWeight.Medium),
                            Font(diskFile, FontWeight.SemiBold),
                            Font(diskFile, FontWeight.Bold)
                        )
                    }.getOrNull()
                    if (fileFamily != null) {
                        composeCache[fontKey] = fileFamily
                        return fileFamily
                    }
                }
            }
            val resId = resolveFallbackResId(fontKey)
            val family = FontFamily(
                Font(resId, FontWeight.Normal),
                Font(resId, FontWeight.Medium),
                Font(resId, FontWeight.SemiBold),
                Font(resId, FontWeight.Bold)
            )
            composeCache[fontKey] = family
            return family
        }

        fun resolveTypeface(context: Context, fontKey: String): Typeface {
            typefaceCache[fontKey]?.let { return it }
            val diskFile = diskFontFile(context, fontKey)
            if (diskFile != null) {
                val parsed = runCatching { Typeface.createFromFile(diskFile) }.getOrNull()
                if (parsed != null) {
                    typefaceCache[fontKey] = parsed
                    return parsed
                }
            }
            val resId = resolveFallbackResId(fontKey)
            val tf = runCatching { ResourcesCompat.getFont(context, resId) }.getOrNull() ?: Typeface.DEFAULT_BOLD
            typefaceCache[fontKey] = tf
            return tf
        }

        fun searchEntries(
            query: String,
            category: FontCatalogCategory,
            favoriteKeys: Set<String> = emptySet(),
            favoritesOnly: Boolean = false,
            customEntries: List<FontCatalogEntry> = emptyList()
        ): List<FontCatalogEntry> {
            val pool = customEntries + builtInEntries
            val trimmed = query.trim().lowercase()
            return pool.filter { entry ->
                val catOk = when (category) {
                    FontCatalogCategory.ALL -> true
                    FontCatalogCategory.CUSTOM -> entry.isCustomImported
                    else -> entry.category == category
                }
                val favOk = !favoritesOnly || entry.key in favoriteKeys
                val queryOk = trimmed.isEmpty() ||
                    entry.displayName.lowercase().contains(trimmed) ||
                    entry.category.label.lowercase().contains(trimmed) ||
                    entry.key.lowercase().contains(trimmed)
                catOk && favOk && queryOk
            }
        }

        private fun sans(
            key: String,
            name: String,
            @FontRes bundled: Int? = null,
            @FontRes fallback: Int = R.font.plus_jakarta_sans,
            weights: List<Int> = listOf(400, 500, 600, 700),
            hasItalic: Boolean = true,
            axes: List<String> = listOf("wght")
        ) = FontCatalogEntry(
            key = key,
            displayName = name,
            category = FontCatalogCategory.SANS,
            weights = weights,
            hasItalic = hasItalic,
            variableAxes = axes,
            bundledResId = bundled,
            categoryFallbackResId = fallback,
            googleFontFamilyName = name
        )

        private fun serif(
            key: String,
            name: String,
            @FontRes bundled: Int? = null,
            @FontRes fallback: Int = R.font.playfair_display,
            weights: List<Int> = listOf(400, 600, 700),
            hasItalic: Boolean = true,
            axes: List<String> = emptyList()
        ) = FontCatalogEntry(
            key = key,
            displayName = name,
            category = FontCatalogCategory.SERIF,
            weights = weights,
            hasItalic = hasItalic,
            variableAxes = axes,
            bundledResId = bundled,
            categoryFallbackResId = fallback,
            googleFontFamilyName = name
        )

        private fun display(
            key: String,
            name: String,
            @FontRes bundled: Int? = null,
            @FontRes fallback: Int = R.font.bebas_neue,
            weights: List<Int> = listOf(400, 700, 800),
            hasItalic: Boolean = false,
            axes: List<String> = emptyList()
        ) = FontCatalogEntry(
            key = key,
            displayName = name,
            category = FontCatalogCategory.DISPLAY,
            weights = weights,
            hasItalic = hasItalic,
            variableAxes = axes,
            bundledResId = bundled,
            categoryFallbackResId = fallback,
            googleFontFamilyName = name
        )

        private fun script(
            key: String,
            name: String,
            @FontRes bundled: Int? = null,
            @FontRes fallback: Int = R.font.caveat,
            weights: List<Int> = listOf(400, 600, 700),
            hasItalic: Boolean = false
        ) = FontCatalogEntry(
            key = key,
            displayName = name,
            category = FontCatalogCategory.HANDWRITING,
            weights = weights,
            hasItalic = hasItalic,
            bundledResId = bundled,
            categoryFallbackResId = fallback,
            googleFontFamilyName = name
        )

        private fun mono(
            key: String,
            name: String,
            @FontRes bundled: Int? = null,
            @FontRes fallback: Int = R.font.jetbrains_mono,
            weights: List<Int> = listOf(400, 500, 700),
            axes: List<String> = listOf("wght")
        ) = FontCatalogEntry(
            key = key,
            displayName = name,
            category = FontCatalogCategory.MONOSPACE,
            weights = weights,
            hasItalic = false,
            variableAxes = axes,
            bundledResId = bundled,
            categoryFallbackResId = fallback,
            googleFontFamilyName = name
        )

        private fun devanagari(
            key: String,
            name: String,
            @FontRes bundled: Int? = null,
            @FontRes fallback: Int = R.font.noto_sans_devanagari,
            preview: String = "क्रिएटर स्टूडियो • Studio"
        ) = FontCatalogEntry(
            key = key,
            displayName = name,
            category = FontCatalogCategory.DEVANAGARI,
            weights = listOf(400, 600, 700),
            hasItalic = false,
            bundledResId = bundled,
            categoryFallbackResId = fallback,
            googleFontFamilyName = name,
            previewSample = preview
        )

        /**
         * 216+ curated typography families across Sans, Serif, Display, Script/Handwriting,
         * Monospace, and Devanagari — with 24 static `.ttf` bundles in `res/font/` and category
         * fallbacks + on-demand Google Fonts downloading for the full catalog.
         */
        val builtInEntries: List<FontCatalogEntry> = listOf(
            // --- Featured Bundled Sans (8) ---
            sans("space_grotesk", "Space Grotesk", R.font.space_grotesk, R.font.space_grotesk, hasItalic = false),
            sans("plus_jakarta", "Plus Jakarta Sans", R.font.plus_jakarta_sans, R.font.plus_jakarta_sans),
            sans("inter", "Inter", R.font.inter, R.font.inter, weights = listOf(300, 400, 500, 600, 700, 800, 900)),
            sans("poppins", "Poppins", R.font.poppins, R.font.poppins, weights = listOf(300, 400, 500, 600, 700, 800)),
            sans("montserrat", "Montserrat", R.font.montserrat, R.font.montserrat, weights = listOf(300, 400, 500, 600, 700, 800, 900)),
            sans("dm_sans", "DM Sans", R.font.dm_sans, R.font.dm_sans),
            sans("outfit", "Outfit", R.font.outfit, R.font.outfit, weights = listOf(300, 400, 600, 700, 800), hasItalic = false),
            sans("bricolage_grotesque", "Bricolage Grotesque", R.font.bricolage_grotesque, R.font.bricolage_grotesque, hasItalic = false, axes = listOf("wght", "opsz")),

            // --- Featured Bundled Serif (4) ---
            serif("playfair_display", "Playfair Display", R.font.playfair_display, R.font.playfair_display, weights = listOf(400, 600, 700, 800), axes = listOf("wght")),
            serif("lora", "Lora", R.font.lora, R.font.lora, axes = listOf("wght")),
            serif("merriweather", "Merriweather", R.font.merriweather, R.font.merriweather),
            serif("instrument_serif", "Instrument Serif", R.font.instrument_serif, R.font.instrument_serif, weights = listOf(400)),

            // --- Featured Bundled Display (5) ---
            display("bebas_neue", "Bebas Neue", R.font.bebas_neue, R.font.bebas_neue, weights = listOf(400)),
            display("oswald", "Oswald", R.font.oswald, R.font.oswald, weights = listOf(400, 500, 700), axes = listOf("wght")),
            display("syne", "Syne", R.font.syne, R.font.syne, weights = listOf(500, 700, 800), axes = listOf("wght")),
            display("righteous", "Righteous", R.font.righteous, R.font.righteous, weights = listOf(400)),
            display("monoton", "Monoton", R.font.monoton, R.font.monoton, weights = listOf(400)),
            display("bangers", "Bangers", R.font.bangers, R.font.bangers, weights = listOf(400)),

            // --- Featured Bundled Handwriting (3) ---
            script("pacifico", "Pacifico", R.font.pacifico, R.font.pacifico),
            script("caveat", "Caveat", R.font.caveat, R.font.caveat),
            script("dancing_script", "Dancing Script", R.font.dancing_script, R.font.dancing_script),

            // --- Featured Bundled Monospace (2) ---
            mono("jetbrains_mono", "JetBrains Mono", R.font.jetbrains_mono, R.font.jetbrains_mono),
            mono("fira_code", "Fira Code", R.font.fira_code, R.font.fira_code),

            // --- Featured Bundled Devanagari (1) ---
            devanagari("noto_devanagari", "Noto Sans Devanagari", R.font.noto_sans_devanagari, R.font.noto_sans_devanagari),

            // --- Extended Sans Catalog (+68 -> 76 Sans) ---
            sans("roboto", "Roboto", fallback = R.font.inter),
            sans("open_sans", "Open Sans", fallback = R.font.plus_jakarta_sans),
            sans("lato", "Lato", fallback = R.font.dm_sans),
            sans("nunito", "Nunito", fallback = R.font.poppins),
            sans("nunito_sans", "Nunito Sans", fallback = R.font.plus_jakarta_sans),
            sans("raleway", "Raleway", fallback = R.font.outfit),
            sans("work_sans", "Work Sans", fallback = R.font.inter),
            sans("rubik", "Rubik", fallback = R.font.poppins),
            sans("manrope", "Manrope", fallback = R.font.plus_jakarta_sans),
            sans("urbanist", "Urbanist", fallback = R.font.outfit),
            sans("sora", "Sora", fallback = R.font.space_grotesk, hasItalic = false),
            sans("lexend", "Lexend", fallback = R.font.dm_sans, hasItalic = false),
            sans("karla", "Karla", fallback = R.font.inter),
            sans("barlow", "Barlow", fallback = R.font.dm_sans),
            sans("barlow_condensed", "Barlow Condensed", fallback = R.font.oswald),
            sans("quicksand", "Quicksand", fallback = R.font.poppins, hasItalic = false),
            sans("mulish", "Mulish", fallback = R.font.plus_jakarta_sans),
            sans("jost", "Jost", fallback = R.font.outfit),
            sans("figtree", "Figtree", fallback = R.font.inter),
            sans("albert_sans", "Albert Sans", fallback = R.font.dm_sans),
            sans("archivo", "Archivo", fallback = R.font.space_grotesk),
            sans("archivo_narrow", "Archivo Narrow", fallback = R.font.oswald),
            sans("heebo", "Heebo", fallback = R.font.inter, hasItalic = false),
            sans("cabin", "Cabin", fallback = R.font.plus_jakarta_sans),
            sans("titillium_web", "Titillium Web", fallback = R.font.space_grotesk),
            sans("josefin_sans", "Josefin Sans", fallback = R.font.outfit),
            sans("ubuntu", "Ubuntu", fallback = R.font.dm_sans),
            sans("pt_sans", "PT Sans", fallback = R.font.inter),
            sans("pt_sans_narrow", "PT Sans Narrow", fallback = R.font.oswald),
            sans("exo_2", "Exo 2", fallback = R.font.space_grotesk),
            sans("dosis", "Dosis", fallback = R.font.outfit, hasItalic = false),
            sans("oxygen", "Oxygen", fallback = R.font.inter, hasItalic = false),
            sans("arimo", "Arimo", fallback = R.font.inter),
            sans("hind_siliguri", "Hind Siliguri", fallback = R.font.plus_jakarta_sans),
            sans("varela_round", "Varela Round", fallback = R.font.poppins, hasItalic = false),
            sans("asap", "Asap", fallback = R.font.dm_sans),
            sans("signika", "Signika", fallback = R.font.poppins, hasItalic = false),
            sans("catamaran", "Catamaran", fallback = R.font.plus_jakarta_sans, hasItalic = false),
            sans("kanit", "Kanit", fallback = R.font.space_grotesk),
            sans("prompt", "Prompt", fallback = R.font.poppins),
            sans("firasans", "Fira Sans", fallback = R.font.inter),
            sans("fira_sans_condensed", "Fira Sans Condensed", fallback = R.font.oswald),
            sans("assistant", "Assistant", fallback = R.font.inter, hasItalic = false),
            sans("be_vietnam_pro", "Be Vietnam Pro", fallback = R.font.plus_jakarta_sans),
            sans("epilogue", "Epilogue", fallback = R.font.space_grotesk),
            sans("red_hat_display", "Red Hat Display", fallback = R.font.bricolage_grotesque),
            sans("red_hat_text", "Red Hat Text", fallback = R.font.dm_sans),
            sans("public_sans", "Public Sans", fallback = R.font.inter),
            sans("commissioner", "Commissioner", fallback = R.font.plus_jakarta_sans, hasItalic = false),
            sans("instrument_sans", "Instrument Sans", fallback = R.font.inter),
            sans("onest", "Onest", fallback = R.font.plus_jakarta_sans, hasItalic = false),
            sans("schibsted_grotesk", "Schibsted Grotesk", fallback = R.font.space_grotesk),
            sans("readex_pro", "Readex Pro", fallback = R.font.outfit, hasItalic = false),
            sans("sen", "Sen", fallback = R.font.outfit, hasItalic = false),
            sans("chivo", "Chivo", fallback = R.font.space_grotesk),
            sans("overpass", "Overpass", fallback = R.font.dm_sans),
            sans("noto_sans", "Noto Sans", fallback = R.font.inter),
            sans("ibm_plex_sans", "IBM Plex Sans", fallback = R.font.inter),
            sans("source_sans_3", "Source Sans 3", fallback = R.font.plus_jakarta_sans),
            sans("encode_sans", "Encode Sans", fallback = R.font.dm_sans, hasItalic = false),
            sans("encode_sans_condensed", "Encode Sans Condensed", fallback = R.font.oswald),
            sans("zen_kaku_gothic_new", "Zen Kaku Gothic New", fallback = R.font.inter, hasItalic = false),
            sans("kumbh_sans", "Kumbh Sans", fallback = R.font.outfit, hasItalic = false),
            sans("spartan", "League Spartan", fallback = R.font.montserrat, hasItalic = false),
            sans("hanken_grotesk", "Hanken Grotesk", fallback = R.font.space_grotesk),
            sans("switzer_grotesk", "Familjen Grotesk", fallback = R.font.space_grotesk),
            sans("tasa_orbiter", "Golos Text", fallback = R.font.inter, hasItalic = false),
            sans("darker_grotesque", "Darker Grotesque", fallback = R.font.bricolage_grotesque, hasItalic = false),

            // --- Extended Serif Catalog (+38 -> 42 Serif) ---
            serif("cormorant_garamond", "Cormorant Garamond", fallback = R.font.playfair_display),
            serif("libre_baskerville", "Libre Baskerville", fallback = R.font.merriweather),
            serif("crimson_pro", "Crimson Pro", fallback = R.font.lora),
            serif("eb_garamond", "EB Garamond", fallback = R.font.lora),
            serif("fraunces", "Fraunces", fallback = R.font.playfair_display, axes = listOf("wght", "SOFT", "WONK")),
            serif("bodoni_moda", "Bodoni Moda", fallback = R.font.instrument_serif),
            serif("dm_serif_display", "DM Serif Display", fallback = R.font.playfair_display),
            serif("dm_serif_text", "DM Serif Text", fallback = R.font.lora),
            serif("spectral", "Spectral", fallback = R.font.lora),
            serif("bitter", "Bitter", fallback = R.font.merriweather),
            serif("vollkorn", "Vollkorn", fallback = R.font.merriweather),
            serif("newsreader", "Newsreader", fallback = R.font.instrument_serif),
            serif("cinzel", "Cinzel", fallback = R.font.playfair_display, hasItalic = false),
            serif("cinzel_decorative", "Cinzel Decorative", fallback = R.font.playfair_display, hasItalic = false),
            serif("pt_serif", "PT Serif", fallback = R.font.merriweather),
            serif("source_serif_4", "Source Serif 4", fallback = R.font.lora),
            serif("ibm_plex_serif", "IBM Plex Serif", fallback = R.font.merriweather),
            serif("noto_serif", "Noto Serif", fallback = R.font.merriweather),
            serif("cardo", "Cardo", fallback = R.font.lora),
            serif("old_standard_tt", "Old Standard TT", fallback = R.font.instrument_serif),
            serif("zilla_slab", "Zilla Slab", fallback = R.font.merriweather),
            serif("rokkitt", "Rokkitt", fallback = R.font.merriweather, hasItalic = false),
            serif("arvo", "Arvo", fallback = R.font.merriweather),
            serif("josefin_slab", "Josefin Slab", fallback = R.font.lora),
            serif("bree_serif", "Bree Serif", fallback = R.font.merriweather, hasItalic = false),
            serif("domine", "Domine", fallback = R.font.lora, hasItalic = false),
            serif("alegreya", "Alegreya", fallback = R.font.lora),
            serif("amiri", "Amiri", fallback = R.font.lora),
            serif("gilda_display", "Gilda Display", fallback = R.font.instrument_serif, hasItalic = false),
            serif("marcellus", "Marcellus", fallback = R.font.instrument_serif, hasItalic = false),
            serif("prata", "Prata", fallback = R.font.playfair_display, hasItalic = false),
            serif("yeseva_one", "Yeseva One", fallback = R.font.playfair_display, hasItalic = false),
            serif("abril_fatface", "Abril Fatface", fallback = R.font.playfair_display, hasItalic = false),
            serif("castoro", "Castoro", fallback = R.font.lora),
            serif("piazzolla", "Piazzolla", fallback = R.font.instrument_serif),
            serif("young_serif", "Young Serif", fallback = R.font.playfair_display, hasItalic = false),
            serif("literata", "Literata", fallback = R.font.lora),
            serif("gelasio", "Gelasio", fallback = R.font.merriweather),

            // --- Extended Display & Kinetic Catalog (+46 -> 52 Display) ---
            display("anton", "Anton", fallback = R.font.bebas_neue),
            display("archivo_black", "Archivo Black", fallback = R.font.bebas_neue),
            display("alfa_slab_one", "Alfa Slab One", fallback = R.font.bangers),
            display("bungee", "Bungee", fallback = R.font.righteous),
            display("bungee_shade", "Bungee Shade", fallback = R.font.monoton),
            display("black_ops_one", "Black Ops One", fallback = R.font.righteous),
            display("chakra_petch", "Chakra Petch", fallback = R.font.space_grotesk, hasItalic = true),
            display("orbitron", "Orbitron", fallback = R.font.righteous, axes = listOf("wght")),
            display("audiowide", "Audiowide", fallback = R.font.righteous),
            display("press_start_2p", "Press Start 2P", fallback = R.font.jetbrains_mono),
            display("titan_one", "Titan One", fallback = R.font.bangers),
            display("lilita_one", "Lilita One", fallback = R.font.bangers),
            display("rubik_mono_one", "Rubik Mono One", fallback = R.font.righteous),
            display("passion_one", "Passion One", fallback = R.font.bebas_neue),
            display("fjalla_one", "Fjalla One", fallback = R.font.oswald),
            display("staatliches", "Staatliches", fallback = R.font.bebas_neue),
            display("russo_one", "Russo One", fallback = R.font.righteous),
            display("dela_gothic_one", "Dela Gothic One", fallback = R.font.syne),
            display("shrikhand", "Shrikhand", fallback = R.font.bangers, hasItalic = true),
            display("modak", "Modak", fallback = R.font.bangers),
            display("fredoka", "Fredoka", fallback = R.font.poppins, axes = listOf("wght", "wdth")),
            display("baloo_2", "Baloo 2", fallback = R.font.poppins),
            display("concert_one", "Concert One", fallback = R.font.bangers),
            display("fugaz_one", "Fugaz One", fallback = R.font.righteous, hasItalic = true),
            display("ultra", "Ultra", fallback = R.font.bangers),
            display("lobster", "Lobster", fallback = R.font.pacifico),
            display("lobster_two", "Lobster Two", fallback = R.font.pacifico, hasItalic = true),
            display("paytone_one", "Paytone One", fallback = R.font.syne),
            display("syncopate", "Syncopate", fallback = R.font.syne),
            display("unbounded", "Unbounded", fallback = R.font.syne, axes = listOf("wght")),
            display("silkscreen", "Silkscreen", fallback = R.font.jetbrains_mono),
            display("vt323", "VT323", fallback = R.font.fira_code),
            display("luckiest_guy", "Luckiest Guy", fallback = R.font.bangers),
            display("rammetto_one", "Rammetto One", fallback = R.font.bangers),
            display("ceviche_one", "Ceviche One", fallback = R.font.bangers),
            display("creepster", "Creepster", fallback = R.font.bangers),
            display("fascinate", "Fascinate", fallback = R.font.monoton),
            display("faster_one", "Faster One", fallback = R.font.monoton),
            display("megrim", "Megrim", fallback = R.font.monoton),
            display("major_mono_display", "Major Mono Display", fallback = R.font.monoton),
            display("poiret_one", "Poiret One", fallback = R.font.outfit),
            display("gruppo", "Gruppo", fallback = R.font.space_grotesk),
            display("michroma", "Michroma", fallback = R.font.space_grotesk),
            display("electrolize", "Electrolize", fallback = R.font.space_grotesk),
            display("antonio", "Antonio", fallback = R.font.oswald),
            display("big_shoulders_display", "Big Shoulders Display", fallback = R.font.bebas_neue, axes = listOf("wght")),

            // --- Extended Script & Handwriting Catalog (+27 -> 30 Script) ---
            script("great_vibes", "Great Vibes", fallback = R.font.dancing_script),
            script("sacramento", "Sacramento", fallback = R.font.dancing_script),
            script("satisfy", "Satisfy", fallback = R.font.pacifico),
            script("kalam", "Kalam", fallback = R.font.caveat),
            script("shadows_into_light", "Shadows Into Light", fallback = R.font.caveat),
            script("indie_flower", "Indie Flower", fallback = R.font.caveat),
            script("permanent_marker", "Permanent Marker", fallback = R.font.bangers),
            script("rock_salt", "Rock Salt", fallback = R.font.caveat),
            script("amatic_sc", "Amatic SC", fallback = R.font.oswald),
            script("patrick_hand", "Patrick Hand", fallback = R.font.caveat),
            script("kaushan_script", "Kaushan Script", fallback = R.font.pacifico),
            script("courgette", "Courgette", fallback = R.font.pacifico),
            script("yellowtail", "Yellowtail", fallback = R.font.pacifico),
            script("alex_brush", "Alex Brush", fallback = R.font.dancing_script),
            script("allura", "Allura", fallback = R.font.dancing_script),
            script("parisienne", "Parisienne", fallback = R.font.dancing_script),
            script("tangerine", "Tangerine", fallback = R.font.dancing_script),
            script("marck_script", "Marck Script", fallback = R.font.dancing_script),
            script("homemade_apple", "Homemade Apple", fallback = R.font.caveat),
            script("gloria_hallelujah", "Gloria Hallelujah", fallback = R.font.caveat),
            script("architects_daughter", "Architects Daughter", fallback = R.font.caveat),
            script("cookie", "Cookie", fallback = R.font.pacifico),
            script("damion", "Damion", fallback = R.font.pacifico),
            script("nothing_you_could_do", "Nothing You Could Do", fallback = R.font.caveat),
            script("reenie_beanie", "Reenie Beanie", fallback = R.font.caveat),
            script("mr_de_haviland", "Mr De Haviland", fallback = R.font.dancing_script),
            script("zed_hand", "Bad Script", fallback = R.font.caveat),

            // --- Extended Monospace Catalog (+14 -> 16 Mono) ---
            mono("source_code_pro", "Source Code Pro", fallback = R.font.jetbrains_mono),
            mono("ibm_plex_mono", "IBM Plex Mono", fallback = R.font.fira_code),
            mono("space_mono", "Space Mono", fallback = R.font.jetbrains_mono),
            mono("roboto_mono", "Roboto Mono", fallback = R.font.fira_code),
            mono("inconsolata", "Inconsolata", fallback = R.font.jetbrains_mono),
            mono("ubuntu_mono", "Ubuntu Mono", fallback = R.font.fira_code),
            mono("courier_prime", "Courier Prime", fallback = R.font.jetbrains_mono),
            mono("overpass_mono", "Overpass Mono", fallback = R.font.fira_code),
            mono("dm_mono", "DM Mono", fallback = R.font.jetbrains_mono),
            mono("anonymous_pro", "Anonymous Pro", fallback = R.font.fira_code),
            mono("pt_mono", "PT Mono", fallback = R.font.jetbrains_mono),
            mono("major_mono", "Cutive Mono", fallback = R.font.jetbrains_mono),
            mono("share_tech_mono", "Share Tech Mono", fallback = R.font.fira_code),
            mono("azeret_mono", "Azeret Mono", fallback = R.font.jetbrains_mono),

            // --- Extended Devanagari & Indic-Friendly Catalog (+9 -> 10 Devanagari) ---
            devanagari("hind", "Hind", fallback = R.font.noto_sans_devanagari),
            devanagari("mukta", "Mukta", fallback = R.font.noto_sans_devanagari),
            devanagari("teko", "Teko", fallback = R.font.noto_sans_devanagari),
            devanagari("rozha_one", "Rozha One", fallback = R.font.noto_sans_devanagari),
            devanagari("martel", "Martel", fallback = R.font.noto_sans_devanagari),
            devanagari("karma", "Karma", fallback = R.font.noto_sans_devanagari),
            devanagari("khand", "Khand", fallback = R.font.noto_sans_devanagari),
            devanagari("eczar", "Eczar", fallback = R.font.noto_sans_devanagari),
            devanagari("gotu", "Gotu", fallback = R.font.noto_sans_devanagari)
        )
    }
}

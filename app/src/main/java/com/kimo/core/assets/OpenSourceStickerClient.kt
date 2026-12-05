package com.kimo.core.assets

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.vector.PathParser
import com.kimo.core.model.TrackType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.File
import java.io.FileOutputStream
import java.io.StringReader
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class OpenSourceAssetPage(
    val items: List<StudioAssetItem>,
    val total: Int,
    val nextOffset: Int,
    val hasMore: Boolean,
    val fromFallback: Boolean = false
)

/**
 * Open-Source SVG Sticker & Vector Library Client powered by the zero-API-key Iconify public API
 * (OpenMoji, Noto Emoji, Fluent Emoji, Lucide, Tabler) with disk SVG/PNG cache,
 * pure-Kotlin SVG vector rasterizer (no extra Coil SVG dependency), and deterministic offline fallback.
 */
object OpenSourceStickerClient {

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .callTimeout(20, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .followRedirects(true)
            .build()
    }

    private const val DEFAULT_PREFIXES = "openmoji,noto,fluent-emoji-flat,lucide,tabler"

    internal val ICONIFY_HOSTS = listOf(
        "https://api.iconify.design",
        "https://api.simplesvg.com",
        "https://api.unisvg.com"
    )

    internal fun buildEffectiveSearchQuery(rawQuery: String): String {
        val trimmed = rawQuery.trim()
        if (trimmed.isBlank()) return "star"
        // Iconify search treats multiple space-separated tokens as strict AND; keep 1-2 clean keywords max
        val tokens = trimmed.split(Regex("\\s+")).filter { it.isNotBlank() }
        return if (tokens.size <= 2) tokens.joinToString(" ") else tokens.first()
    }

    internal fun buildSearchUrl(host: String, encodedQuery: String, limit: Int, offset: Int, includePrefixes: Boolean = true): String {
        // Iconify /search requires limit in [32, 999]; values below 32 return HTTP 400 Bad Request!
        val apiLimit = limit.coerceIn(32, 999)
        val prefixParam = if (includePrefixes) "&prefixes=$DEFAULT_PREFIXES" else ""
        return "$host/search?query=$encodedQuery$prefixParam&limit=$apiLimit&start=${offset.coerceAtLeast(0)}"
    }

    suspend fun searchRemoteAssets(
        context: Context,
        query: String,
        offset: Int = 0,
        limit: Int = 32
    ): OpenSourceAssetPage = withContext(Dispatchers.IO) {
        val effectiveQuery = buildEffectiveSearchQuery(query)
        val encodedQuery = URLEncoder.encode(effectiveQuery, "UTF-8")
        val apiLimit = limit.coerceIn(32, 999)

        val cacheDir = File(context.filesDir, "kimo_assets_cache/remote_search").apply { mkdirs() }
        val cacheKey = "${effectiveQuery.replace(Regex("[^A-Za-z0-9]"), "_")}_${offset}_$apiLimit.json"
        val cacheFile = File(cacheDir, cacheKey)

        var responseJson: String? = null
        var anyHostSucceeded = false

        // Pass 1: curated open-source icon sets; Pass 2: broad Iconify search if curated set had 0 matches
        for (usePrefixes in listOf(true, false)) {
            if (responseJson != null) break
            for (host in ICONIFY_HOSTS) {
                val url = buildSearchUrl(host, encodedQuery, apiLimit, offset, includePrefixes = usePrefixes)
                val fetched = runCatching {
                    val request = Request.Builder()
                        .url(url)
                        .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) KimoStudio/1.0")
                        .header("Accept", "application/json")
                        .build()
                    httpClient.newCall(request).execute().use { resp ->
                        if (!resp.isSuccessful) null
                        else resp.body?.string()?.takeIf { it.isNotBlank() }
                    }
                }.getOrNull()
                if (!fetched.isNullOrBlank()) {
                    anyHostSucceeded = true
                    val preview = parseIconifySearchResponse(fetched, offset, apiLimit)
                    if (preview.items.isNotEmpty() || offset > 0) {
                        runCatching { cacheFile.writeText(fetched) }
                        responseJson = fetched
                        break
                    }
                }
            }
        }
        if (responseJson == null) {
            responseJson = cacheFile.takeIf { it.exists() && it.length() > 10L }?.let {
                runCatching { it.readText() }.getOrNull()
            }
        }

        if (responseJson != null) {
            val parsed = parseIconifySearchResponse(responseJson, offset, apiLimit)
            if (parsed.items.isNotEmpty() || offset > 0) {
                return@withContext parsed.copy(fromFallback = false)
            }
        }

        // If online search succeeded but the specific query returned 0 icons, return clean empty/curated without falsely flagging offline error
        val fallbackAll = offlineFallbackItems(query)
        if (offset >= fallbackAll.size) {
            OpenSourceAssetPage(emptyList(), fallbackAll.size, offset, hasMore = false, fromFallback = !anyHostSucceeded)
        } else {
            val slice = fallbackAll.drop(offset).take(limit.coerceAtLeast(12))
            val next = offset + slice.size
            OpenSourceAssetPage(
                items = slice,
                total = fallbackAll.size,
                nextOffset = next,
                hasMore = next < fallbackAll.size,
                fromFallback = !anyHostSucceeded
            )
        }
    }

    fun parseIconifySearchResponse(
        jsonString: String,
        requestedOffset: Int,
        limit: Int
    ): OpenSourceAssetPage {
        return runCatching {
            val root = JSONObject(jsonString)
            val iconsArr = root.optJSONArray("icons")
            val total = root.optInt("total", iconsArr?.length() ?: 0)
            val out = mutableListOf<StudioAssetItem>()
            if (iconsArr != null) {
                for (i in 0 until iconsArr.length()) {
                    val token = iconsArr.optString(i).trim()
                    val sep = token.indexOf(':')
                    if (sep <= 0 || sep >= token.lastIndex) continue
                    val prefix = token.substring(0, sep)
                    val iconName = token.substring(sep + 1)
                    val title = iconName
                        .replace('-', ' ')
                        .replace('_', ' ')
                        .split(' ')
                        .filter { it.isNotBlank() }
                        .joinToString(" ") { w ->
                            w.replaceFirstChar { c -> c.uppercaseChar() }
                        }
                    val monochrome = prefix == "lucide" || prefix == "tabler"
                    out += StudioAssetItem(
                        id = "oss_${prefix}_$iconName",
                        title = title,
                        subtitle = attributionShort(prefix),
                        category = AssetCategory.OPEN_LIBRARY,
                        isOpenSource = true,
                        trackType = TrackType.STICKER,
                        widthPx = 512,
                        heightPx = 512,
                        defaultAccentHex = if (monochrome) 0xFFFFFFFFL else 0xFFFFB703L,
                        supportsTint = monochrome,
                        licenseAttribution = attributionFull(prefix),
                        remotePrefix = prefix,
                        remoteName = iconName
                    )
                }
            }
            val next = requestedOffset + out.size
            val hasMore = out.size >= limit && next < total.coerceAtLeast(next + 1)
            OpenSourceAssetPage(
                items = out,
                total = total.coerceAtLeast(out.size),
                nextOffset = next,
                hasMore = hasMore,
                fromFallback = false
            )
        }.getOrElse {
            OpenSourceAssetPage(emptyList(), 0, requestedOffset, hasMore = false, fromFallback = false)
        }
    }

    suspend fun fetchOrLoadSvgXml(
        context: Context,
        item: StudioAssetItem
    ): String? = withContext(Dispatchers.IO) {
        item.inlineSvgXml?.let { return@withContext it }
        val prefix = item.remotePrefix ?: return@withContext null
        val name = item.remoteName ?: return@withContext null

        val svgDir = File(context.filesDir, "kimo_assets_cache/remote_svg").apply { mkdirs() }
        val safeFile = File(svgDir, "${prefix}_${name.replace('/', '_')}.svg")
        if (safeFile.exists() && safeFile.length() > 32L) {
            return@withContext runCatching { safeFile.readText() }.getOrNull()
        }

        for (host in ICONIFY_HOSTS) {
            val url = "$host/$prefix/$name.svg"
            val downloaded = runCatching {
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", "KimoCreatorStudio/1.0 (Android; OpenSourceAssets)")
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) null
                    else resp.body?.string()?.takeIf { it.contains("<svg", ignoreCase = true) }?.also { svg ->
                        runCatching { safeFile.writeText(svg) }
                    }
                }
            }.getOrNull()
            if (downloaded != null) return@withContext downloaded
        }
        null
    }

    suspend fun materializeRemoteAssetPng(
        context: Context,
        item: StudioAssetItem,
        customization: AssetStyleCustomization = AssetStyleCustomization()
    ): File? = withContext(Dispatchers.IO) {
        val pngDir = File(context.filesDir, "kimo_assets_cache/remote_png").apply { mkdirs() }
        val tintTag = customization.tintColorHex?.let { Integer.toHexString(it.toInt()) } ?: "orig"
        val alphaKey = (customization.opacity.coerceIn(0.15f, 1f) * 100).toInt()
        val strokeKey = (customization.strokeWidthPx * 10).toInt()
        val safeId = item.id.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val outFile = File(pngDir, "${safeId}_${tintTag}_s${strokeKey}_a${alphaKey}.png")
        if (outFile.exists() && outFile.length() > 128L) return@withContext outFile

        val svgXml = fetchOrLoadSvgXml(context, item) ?: return@withContext null
        val tintInt = if (item.supportsTint) {
            (customization.tintColorHex ?: item.defaultAccentHex).toInt()
        } else {
            customization.tintColorHex?.toInt()
        }
        val bitmap = parseSvgXmlToBitmap(
            svgXml = svgXml,
            widthPx = item.widthPx,
            heightPx = item.heightPx,
            tintColorInt = tintInt,
            opacity = customization.opacity,
            strokeScale = (customization.strokeWidthPx / 14f).coerceIn(0.5f, 2.5f)
        ) ?: return@withContext null

        FileOutputStream(outFile).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        bitmap.recycle()
        outFile
    }

    /**
     * Pure-Kotlin SVG rasterizer handling viewBox scaling and common SVG primitives
     * (`path`, `circle`, `ellipse`, `rect`, `line`, `polygon`, `polyline`, and inherited `<g>` attributes).
     */
    fun parseSvgXmlToBitmap(
        svgXml: String,
        widthPx: Int = 512,
        heightPx: Int = 512,
        tintColorInt: Int? = null,
        opacity: Float = 1.0f,
        strokeScale: Float = 1.0f
    ): Bitmap? {
        if (svgXml.isBlank()) return null
        return runCatching {
            val factory = XmlPullParserFactory.newInstance()
            val parser = factory.newPullParser()
            parser.setInput(StringReader(svgXml))

            var vbMinX = 0f
            var vbMinY = 0f
            var vbW = 24f
            var vbH = 24f
            var parsedSvgRoot = false

            val commands = mutableListOf<(Canvas, Paint) -> Unit>()
            val groupFillStack = ArrayDeque<String?>().apply { addLast(null) }
            val groupStrokeStack = ArrayDeque<String?>().apply { addLast(null) }
            val groupStrokeWidthStack = ArrayDeque<Float?>().apply { addLast(null) }

            var eventType = parser.eventType
            while (eventType != XmlPullParser.END_DOCUMENT) {
                when (eventType) {
                    XmlPullParser.START_TAG -> {
                        val tag = parser.name?.lowercase().orEmpty()
                        if (tag == "svg" && !parsedSvgRoot) {
                            parsedSvgRoot = true
                            val viewBox = parser.getAttributeValue(null, "viewBox")
                            if (!viewBox.isNullOrBlank()) {
                                val parts = viewBox.trim().split(Regex("[\\s,]+")).mapNotNull { it.toFloatOrNull() }
                                if (parts.size == 4 && parts[2] > 0f && parts[3] > 0f) {
                                    vbMinX = parts[0]
                                    vbMinY = parts[1]
                                    vbW = parts[2]
                                    vbH = parts[3]
                                }
                            } else {
                                val wAttr = parser.getAttributeValue(null, "width")?.replace("px", "")?.toFloatOrNull()
                                val hAttr = parser.getAttributeValue(null, "height")?.replace("px", "")?.toFloatOrNull()
                                if (wAttr != null && wAttr > 0f && hAttr != null && hAttr > 0f) {
                                    vbW = wAttr
                                    vbH = hAttr
                                }
                            }
                            groupFillStack.addLast(parser.getAttributeValue(null, "fill"))
                            groupStrokeStack.addLast(parser.getAttributeValue(null, "stroke"))
                            groupStrokeWidthStack.addLast(parser.getAttributeValue(null, "stroke-width")?.toFloatOrNull())
                        } else if (tag == "g") {
                            groupFillStack.addLast(parser.getAttributeValue(null, "fill") ?: groupFillStack.lastOrNull())
                            groupStrokeStack.addLast(parser.getAttributeValue(null, "stroke") ?: groupStrokeStack.lastOrNull())
                            groupStrokeWidthStack.addLast(
                                parser.getAttributeValue(null, "stroke-width")?.toFloatOrNull()
                                    ?: groupStrokeWidthStack.lastOrNull()
                            )
                        } else {
                            val fillAttr = parser.getAttributeValue(null, "fill") ?: groupFillStack.lastOrNull()
                            val strokeAttr = parser.getAttributeValue(null, "stroke") ?: groupStrokeStack.lastOrNull()
                            val swAttr = (parser.getAttributeValue(null, "stroke-width")?.toFloatOrNull()
                                ?: groupStrokeWidthStack.lastOrNull() ?: 2f) * strokeScale
                            val lineCap = when (parser.getAttributeValue(null, "stroke-linecap")?.lowercase()) {
                                "round" -> Paint.Cap.ROUND
                                "square" -> Paint.Cap.SQUARE
                                else -> Paint.Cap.BUTT
                            }
                            val lineJoin = when (parser.getAttributeValue(null, "stroke-linejoin")?.lowercase()) {
                                "round" -> Paint.Join.ROUND
                                "bevel" -> Paint.Join.BEVEL
                                else -> Paint.Join.MITER
                            }
                            val elemOpacity = parser.getAttributeValue(null, "opacity")?.toFloatOrNull() ?: 1f

                            val androidPath: Path? = when (tag) {
                                "path" -> {
                                    val d = parser.getAttributeValue(null, "d")
                                    if (!d.isNullOrBlank()) {
                                        runCatching {
                                            PathParser().parsePathString(d).toPath().asAndroidPath()
                                        }.getOrNull()
                                    } else null
                                }
                                "circle" -> {
                                    val cx = parser.getAttributeValue(null, "cx")?.toFloatOrNull() ?: 0f
                                    val cy = parser.getAttributeValue(null, "cy")?.toFloatOrNull() ?: 0f
                                    val r = parser.getAttributeValue(null, "r")?.toFloatOrNull() ?: 0f
                                    if (r > 0f) Path().apply { addCircle(cx, cy, r, Path.Direction.CW) } else null
                                }
                                "ellipse" -> {
                                    val cx = parser.getAttributeValue(null, "cx")?.toFloatOrNull() ?: 0f
                                    val cy = parser.getAttributeValue(null, "cy")?.toFloatOrNull() ?: 0f
                                    val rx = parser.getAttributeValue(null, "rx")?.toFloatOrNull() ?: 0f
                                    val ry = parser.getAttributeValue(null, "ry")?.toFloatOrNull() ?: 0f
                                    if (rx > 0f && ry > 0f) {
                                        Path().apply { addOval(RectF(cx - rx, cy - ry, cx + rx, cy + ry), Path.Direction.CW) }
                                    } else null
                                }
                                "rect" -> {
                                    val x = parser.getAttributeValue(null, "x")?.toFloatOrNull() ?: 0f
                                    val y = parser.getAttributeValue(null, "y")?.toFloatOrNull() ?: 0f
                                    val rw = parser.getAttributeValue(null, "width")?.toFloatOrNull() ?: 0f
                                    val rh = parser.getAttributeValue(null, "height")?.toFloatOrNull() ?: 0f
                                    val rx = parser.getAttributeValue(null, "rx")?.toFloatOrNull() ?: 0f
                                    val ry = parser.getAttributeValue(null, "ry")?.toFloatOrNull() ?: rx
                                    if (rw > 0f && rh > 0f) {
                                        Path().apply { addRoundRect(RectF(x, y, x + rw, y + rh), rx, ry, Path.Direction.CW) }
                                    } else null
                                }
                                "line" -> {
                                    val x1 = parser.getAttributeValue(null, "x1")?.toFloatOrNull() ?: 0f
                                    val y1 = parser.getAttributeValue(null, "y1")?.toFloatOrNull() ?: 0f
                                    val x2 = parser.getAttributeValue(null, "x2")?.toFloatOrNull() ?: 0f
                                    val y2 = parser.getAttributeValue(null, "y2")?.toFloatOrNull() ?: 0f
                                    Path().apply { moveTo(x1, y1); lineTo(x2, y2) }
                                }
                                "polygon", "polyline" -> {
                                    val ptsRaw = parser.getAttributeValue(null, "points")
                                    val nums = ptsRaw?.trim()?.split(Regex("[\\s,]+"))?.mapNotNull { it.toFloatOrNull() }.orEmpty()
                                    if (nums.size >= 4) {
                                        Path().apply {
                                            moveTo(nums[0], nums[1])
                                            var i = 2
                                            while (i + 1 < nums.size) {
                                                lineTo(nums[i], nums[i + 1])
                                                i += 2
                                            }
                                            if (tag == "polygon") close()
                                        }
                                    } else null
                                }
                                else -> null
                            }

                            if (androidPath != null) {
                                val resolvedFill = resolveSvgColor(fillAttr, isStroke = false, defaultOn = strokeAttr == null, tintColorInt = tintColorInt)
                                val resolvedStroke = resolveSvgColor(strokeAttr, isStroke = true, defaultOn = false, tintColorInt = tintColorInt)
                                commands += { canvas, paint ->
                                    if (resolvedFill != null) {
                                        paint.style = Paint.Style.FILL
                                        paint.color = applyAlpha(resolvedFill, opacity * elemOpacity)
                                        canvas.drawPath(androidPath, paint)
                                    }
                                    if (resolvedStroke != null) {
                                        paint.style = Paint.Style.STROKE
                                        paint.strokeWidth = swAttr
                                        paint.strokeCap = lineCap
                                        paint.strokeJoin = lineJoin
                                        paint.color = applyAlpha(resolvedStroke, opacity * elemOpacity)
                                        canvas.drawPath(androidPath, paint)
                                    }
                                }
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        val tag = parser.name?.lowercase().orEmpty()
                        if ((tag == "g" || tag == "svg") && groupFillStack.size > 1) {
                            groupFillStack.removeLast()
                            groupStrokeStack.removeLast()
                            groupStrokeWidthStack.removeLast()
                        }
                    }
                }
                eventType = parser.next()
            }

            if (commands.isEmpty()) return@runCatching null
            val outW = widthPx.coerceAtLeast(64)
            val outH = heightPx.coerceAtLeast(64)
            val bitmap = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(Color.TRANSPARENT)
            val canvas = Canvas(bitmap)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            val pad = outW * 0.08f
            val scale = minOf((outW - pad * 2f) / vbW, (outH - pad * 2f) / vbH)
            val dx = (outW - vbW * scale) / 2f - vbMinX * scale
            val dy = (outH - vbH * scale) / 2f - vbMinY * scale
            canvas.save()
            canvas.translate(dx, dy)
            canvas.scale(scale, scale)
            commands.forEach { it(canvas, paint) }
            canvas.restore()
            bitmap
        }.getOrNull()
    }

    private fun resolveSvgColor(
        rawAttr: String?,
        isStroke: Boolean,
        defaultOn: Boolean,
        tintColorInt: Int?
    ): Int? {
        val raw = rawAttr?.trim()
        if (raw.equals("none", ignoreCase = true)) return null
        if (raw.isNullOrBlank()) {
            return if (defaultOn && !isStroke) (tintColorInt ?: Color.BLACK) else null
        }
        if (raw.equals("currentColor", ignoreCase = true)) {
            return tintColorInt ?: Color.WHITE
        }
        val parsed = runCatching {
            when {
                raw.startsWith("#") && raw.length == 4 -> {
                    val r = raw[1]; val g = raw[2]; val b = raw[3]
                    Color.parseColor("#$r$r$g$g$b$b")
                }
                else -> Color.parseColor(raw)
            }
        }.getOrNull() ?: return tintColorInt

        // If user chose an explicit tint on a black/monochrome SVG stroke/fill, honor tintColorInt
        return if (tintColorInt != null && (parsed == Color.BLACK || parsed == 0xFF1E1E1E.toInt())) {
            tintColorInt
        } else {
            parsed
        }
    }

    private fun applyAlpha(colorInt: Int, opacity: Float): Int {
        val baseA = Color.alpha(colorInt)
        val finalA = (baseA * opacity.coerceIn(0.05f, 1f)).toInt().coerceIn(0, 255)
        return Color.argb(finalA, Color.red(colorInt), Color.green(colorInt), Color.blue(colorInt))
    }

    private fun attributionShort(prefix: String): String = when (prefix) {
        "openmoji" -> "OpenMoji"
        "noto" -> "Noto Emoji"
        "fluent-emoji-flat" -> "Fluent Emoji"
        "lucide" -> "Lucide"
        "tabler" -> "Tabler Icons"
        else -> prefix.replaceFirstChar { it.uppercaseChar() }
    }

    private fun attributionFull(prefix: String): String = when (prefix) {
        "openmoji" -> "OpenMoji • CC BY-SA 4.0"
        "noto" -> "Noto Emoji • Apache 2.0"
        "fluent-emoji-flat" -> "Fluent Emoji • MIT"
        "lucide" -> "Lucide • ISC"
        "tabler" -> "Tabler Icons • MIT"
        else -> "Open Source • Iconify"
    }

    fun offlineFallbackItems(query: String): List<StudioAssetItem> {
        val q = query.trim().lowercase()
        val all = listOf(
            StudioAssetItem(
                id = "oss_lucide_sparkles",
                title = "Sparkles",
                subtitle = "Lucide (Offline)",
                category = AssetCategory.OPEN_LIBRARY,
                isOpenSource = true,
                defaultAccentHex = 0xFFFFB703L,
                supportsTint = true,
                licenseAttribution = "Lucide • ISC",
                inlineSvgXml = """<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M9.937 15.5A2 2 0 0 0 8.5 14.063l-6.135-1.582a.5.5 0 0 1 0-.962L8.5 9.936A2 2 0 0 0 9.937 8.5l1.582-6.135a.5.5 0 0 1 .963 0L14.063 8.5A2 2 0 0 0 15.5 9.937l6.135 1.581a.5.5 0 0 1 0 .964L15.5 14.063a2 2 0 0 0-1.437 1.437l-1.582 6.135a.5.5 0 0 1-.963 0z"/><path d="M20 3v4"/><path d="M22 5h-4"/><path d="M4 17v2"/><path d="M5 18H3"/></svg>"""
            ),
            StudioAssetItem(
                id = "oss_lucide_crown",
                title = "Crown",
                subtitle = "Lucide (Offline)",
                category = AssetCategory.OPEN_LIBRARY,
                isOpenSource = true,
                defaultAccentHex = 0xFFFFB703L,
                supportsTint = true,
                licenseAttribution = "Lucide • ISC",
                inlineSvgXml = """<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M11.562 3.266a.5.5 0 0 1 .876 0L15.39 8.87a1 1 0 0 0 1.516.294L21.183 5.5a.5.5 0 0 1 .798.519l-2.834 10.246a1 1 0 0 1-.956.734H5.81a1 1 0 0 1-.957-.734L2.02 6.02a.5.5 0 0 1 .798-.519l4.276 3.664a1 1 0 0 0 1.516-.294z"/><path d="M5 21h14"/></svg>"""
            ),
            StudioAssetItem(
                id = "oss_lucide_rocket",
                title = "Rocket",
                subtitle = "Lucide (Offline)",
                category = AssetCategory.OPEN_LIBRARY,
                isOpenSource = true,
                defaultAccentHex = 0xFF00B4D8L,
                supportsTint = true,
                licenseAttribution = "Lucide • ISC",
                inlineSvgXml = """<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M4.5 16.5c-1.5 1.26-2 5-2 5s3.74-.5 5-2c.71-.84.7-2.13-.09-2.91a2.18 2.18 0 0 0-2.91-.09z"/><path d="m12 15-3-3a22 22 0 0 1 2-3.95A12.88 12.88 0 0 1 22 2c0 2.72-.78 7.5-6 11a22.35 22.35 0 0 1-4 2z"/><path d="M9 12H4s.55-3.03 2-4c1.62-1.08 5 0 5 0"/><path d="M12 15v5s3.03-.55 4-2c1.08-1.62 0-5 0-5"/></svg>"""
            ),
            StudioAssetItem(
                id = "oss_lucide_camera",
                title = "Camera",
                subtitle = "Lucide (Offline)",
                category = AssetCategory.OPEN_LIBRARY,
                isOpenSource = true,
                defaultAccentHex = 0xFFFFFFFFL,
                supportsTint = true,
                licenseAttribution = "Lucide • ISC",
                inlineSvgXml = """<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M14.5 4h-5L7 7H4a2 2 0 0 0-2 2v9a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2V9a2 2 0 0 0-2-2h-3l-2.5-3z"/><circle cx="12" cy="13" r="3"/></svg>"""
            ),
            StudioAssetItem(
                id = "oss_lucide_music",
                title = "Music Note",
                subtitle = "Lucide (Offline)",
                category = AssetCategory.OPEN_LIBRARY,
                isOpenSource = true,
                defaultAccentHex = 0xFF8338ECL,
                supportsTint = true,
                licenseAttribution = "Lucide • ISC",
                inlineSvgXml = """<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M9 18V5l12-2v13"/><circle cx="6" cy="18" r="3"/><circle cx="18" cy="16" r="3"/></svg>"""
            ),
            StudioAssetItem(
                id = "oss_lucide_badge_check",
                title = "Award Badge",
                subtitle = "Lucide (Offline)",
                category = AssetCategory.OPEN_LIBRARY,
                isOpenSource = true,
                defaultAccentHex = 0xFF2EC4B6L,
                supportsTint = true,
                licenseAttribution = "Lucide • ISC",
                inlineSvgXml = """<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="8" r="6"/><path d="M15.477 12.89 17 22l-5-3-5 3 1.523-9.11"/></svg>"""
            )
        )
        return if (q.isEmpty()) all else all.filter {
            it.title.lowercase().contains(q) || it.subtitle.lowercase().contains(q)
        }.ifEmpty { all }
    }
}

package com.kimo.core.media

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.StatFs
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.util.Log
import android.util.LruCache
import androidx.exifinterface.media.ExifInterface
import com.kimo.core.rendering.HardwarePreviewBuffer
import com.kimo.core.model.AspectRatioPreset
import com.kimo.core.model.AudioEnhancementSpec
import com.kimo.core.model.CreationMode
import com.kimo.core.model.EasingSpec
import com.kimo.core.model.EasingType
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.EditorTrack
import com.kimo.core.model.EffectSpec
import com.kimo.core.model.Keyframe
import com.kimo.core.model.KeyframeProperty
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import com.kimo.core.model.NoiseCleanPreset
import com.kimo.core.model.TrackType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

class MediaImportEngine(private val context: Context) {

    private val thumbsDir: File by lazy {
        File(context.filesDir, "thumbs").apply { mkdirs() }
    }

    private val stagedThumbsDir: File by lazy {
        File(context.cacheDir, "staged_thumbs").apply { mkdirs() }
    }

    private val importedMediaDir: File by lazy {
        File(context.filesDir, "imported_media").apply { mkdirs() }
    }

    private val thumbnailStripMemoryCache = LruCache<String, List<String>>(SCRUB_WINDOW_LRU_LIMIT)
    // Shared global MediaMetadataRetriever lock so imports, thumbnails, and preview never starve hardware codecs
    private val retrieverLock: Any get() = HardwarePreviewBuffer.sharedRetrieverLock

    fun takePersistableReadPermission(uri: Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
    }

    fun getPersistedStorageFolders(): List<GrantedStorageFolder> {
        return runCatching {
            context.contentResolver.persistedUriPermissions
                .filter { it.isReadPermission && DocumentsContract.isTreeUri(it.uri) }
                .map { perm ->
                    GrantedStorageFolder(
                        treeUri = perm.uri.toString(),
                        displayName = resolveTreeDisplayName(perm.uri),
                        grantedAtMs = perm.persistedTime
                    )
                }
                .sortedByDescending { it.grantedAtMs }
        }.getOrDefault(emptyList())
    }

    suspend fun scanStorageFolder(
        treeUri: Uri,
        maxItems: Int = 250
    ): List<StagedMediaItem> = withContext(Dispatchers.IO) {
        val results = mutableListOf<StagedMediaItem>()
        val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
            ?: return@withContext emptyList()
        scanDocumentChildren(
            treeUri = treeUri,
            parentDocId = rootDocId,
            depth = 0,
            maxDepth = 2,
            maxItems = maxItems,
            out = results
        )
        results.sortedByDescending { it.dateModifiedMs }
    }

    private fun scanDocumentChildren(
        treeUri: Uri,
        parentDocId: String,
        depth: Int,
        maxDepth: Int,
        maxItems: Int,
        out: MutableList<StagedMediaItem>
    ) {
        if (out.size >= maxItems || depth > maxDepth) return
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )
        runCatching {
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                val modIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

                while (cursor.moveToNext() && out.size < maxItems) {
                    val docId = if (idIdx >= 0) cursor.getString(idIdx) else continue
                    val name = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty() else "Media"
                    val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx).orEmpty() else ""
                    val size = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) cursor.getLong(sizeIdx) else 0L
                    val modified = if (modIdx >= 0 && !cursor.isNull(modIdx)) cursor.getLong(modIdx) else 0L

                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        if (depth < maxDepth) {
                            scanDocumentChildren(treeUri, docId, depth + 1, maxDepth, maxItems, out)
                        }
                    } else {
                        val mediaType = classifyMediaType(mime, name)
                        if (mediaType != null) {
                            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                            out.add(
                                StagedMediaItem(
                                    id = "stg_${docUri.toString().hashCode().toUInt()}",
                                    uriString = docUri.toString(),
                                    displayName = name.ifBlank { "Clip" },
                                    mimeType = mime.ifBlank { fallbackMimeFor(mediaType) },
                                    mediaType = mediaType,
                                    sizeBytes = size,
                                    dateModifiedMs = modified
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    suspend fun inspectUriForStaging(uri: Uri): StagedMediaItem? = withContext(Dispatchers.IO) {
        runCatching {
            takePersistableReadPermission(uri)
            if (uri.scheme == "content" || uri.scheme == "file") {
                val readable = runCatching {
                    context.contentResolver.openInputStream(uri)?.use { true }
                        ?: context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { true }
                        ?: false
                }.getOrDefault(false)
                if (!readable) {
                    Log.w(TAG, "Cannot open stream or FD for URI: $uri")
                    return@runCatching null
                }
            }
            val mime = runCatching { context.contentResolver.getType(uri).orEmpty() }.getOrDefault("")
            val (name, size) = queryNameAndSize(uri)
            var mediaType = classifyMediaType(mime, name)

            var durationUs: Long? = null
            var width: Int? = null
            var height: Int? = null
            var rotation = 0
            var preGeneratedVideoThumb: String? = null

            // Fallback probe for extensionless Photo Picker / Google Drive / USB URIs whose MIME is null/generic
            if (mediaType == null) {
                val probedBounds = readImageBounds(uri)
                if (probedBounds.first != null && probedBounds.second != null) {
                    mediaType = MediaType.IMAGE
                    width = probedBounds.first
                    height = probedBounds.second
                    rotation = readExifRotation(uri)
                } else {
                    val outThumb = File(stagedThumbsDir, "stg_${uri.toString().hashCode().toUInt()}.jpg")
                    val probedMeta = readMediaMetadata(uri, captureThumbOutFile = outThumb)
                    if (probedMeta.durationUs != null) {
                        mediaType = if (probedMeta.width != null && probedMeta.width > 0) {
                            MediaType.VIDEO
                        } else {
                            MediaType.AUDIO
                        }
                        durationUs = probedMeta.durationUs
                        width = probedMeta.width
                        height = probedMeta.height
                        rotation = probedMeta.rotation
                        preGeneratedVideoThumb = probedMeta.savedThumbPath
                    }
                }
            } else {
                when (mediaType) {
                    MediaType.IMAGE -> {
                        val bounds = readImageBounds(uri)
                        width = bounds.first
                        height = bounds.second
                        rotation = readExifRotation(uri)
                    }
                    MediaType.VIDEO -> {
                        val outThumb = File(stagedThumbsDir, "stg_${uri.toString().hashCode().toUInt()}.jpg")
                        val meta = readMediaMetadata(uri, captureThumbOutFile = outThumb)
                        durationUs = meta.durationUs
                        width = meta.width
                        height = meta.height
                        rotation = meta.rotation
                        preGeneratedVideoThumb = meta.savedThumbPath
                    }
                    MediaType.AUDIO -> {
                        val meta = readMediaMetadata(uri, captureThumbOutFile = null)
                        durationUs = meta.durationUs
                        width = meta.width
                        height = meta.height
                        rotation = meta.rotation
                    }
                }
            }

            val resolvedType = mediaType ?: return@runCatching null
            val previewPath = preGeneratedVideoThumb ?: generateStagedPreviewThumbnail(uri, resolvedType)
            StagedMediaItem(
                id = "stg_${UUID.randomUUID().toString().take(8)}",
                uriString = uri.toString(),
                displayName = name,
                mimeType = mime.ifBlank { fallbackMimeFor(resolvedType) },
                mediaType = resolvedType,
                durationUs = durationUs,
                width = width,
                height = height,
                rotation = rotation,
                sizeBytes = size,
                dateModifiedMs = System.currentTimeMillis(),
                previewPath = previewPath
            )
        }.onFailure { err ->
            Log.e(TAG, "Failed to inspect picked URI: $uri", err)
        }.getOrNull()
    }

    private fun setRetrieverDataSourceSafely(
        retriever: MediaMetadataRetriever,
        uri: Uri,
        localFile: File? = null
    ): Boolean {
        if (localFile != null && localFile.exists() && localFile.length() > 0L) {
            return runCatching {
                retriever.setDataSource(localFile.absolutePath)
                true
            }.getOrDefault(false)
        }
        if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
            val file = File(uri.path!!)
            if (file.exists() && file.length() > 0L) {
                return runCatching {
                    retriever.setDataSource(file.absolutePath)
                    true
                }.getOrDefault(false)
            }
        }
        val directOk = runCatching {
            retriever.setDataSource(context, uri)
            true
        }.getOrDefault(false)
        if (directOk) return true

        return runCatching {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                retriever.setDataSource(pfd.fileDescriptor)
                true
            } ?: false
        }.getOrDefault(false)
    }

    private fun generateStagedPreviewThumbnail(uri: Uri, mediaType: MediaType): String? {
        if (mediaType == MediaType.AUDIO) return null
        val outFile = File(stagedThumbsDir, "stg_${uri.toString().hashCode().toUInt()}.jpg")
        if (outFile.exists() && outFile.length() > 0L) return outFile.absolutePath
        return when (mediaType) {
            MediaType.IMAGE -> if (saveScaledImageThumbnail(uri, outFile)) outFile.absolutePath else null
            MediaType.VIDEO -> {
                synchronized(retrieverLock) {
                    val retriever = MediaMetadataRetriever()
                    try {
                        if (!setRetrieverDataSourceSafely(retriever, uri)) return@synchronized null
                        val bmp = extractScaledVideoFrame(retriever, 250_000L)
                            ?: extractScaledVideoFrame(retriever, 0L)
                        if (bmp != null) {
                            val saved = runCatching {
                                FileOutputStream(outFile).use { fos ->
                                    bmp.compress(Bitmap.CompressFormat.JPEG, 78, fos)
                                }
                                outFile.exists() && outFile.length() > 0L
                            }.getOrDefault(false)
                            bmp.recycle()
                            if (saved) outFile.absolutePath else null
                        } else {
                            null
                        }
                    } catch (_: Throwable) {
                        null
                    } finally {
                        runCatching { retriever.release() }
                    }
                }
            }
            MediaType.AUDIO -> null
        }
    }

    suspend fun materializeAsset(staged: StagedMediaItem): MediaAsset = withContext(Dispatchers.IO) {
        val assetId = "ast_${UUID.randomUUID().toString().take(8)}"
        val uri = staged.uriString.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
            ?: return@withContext MediaAsset(
                id = assetId,
                uri = staged.uriString,
                displayName = staged.displayName,
                mediaType = staged.mediaType,
                durationUs = staged.durationUs,
                width = staged.width,
                height = staged.height,
                rotation = staged.rotation
            )
        var durationUs = staged.durationUs
        var width = staged.width
        var height = staged.height
        var rotation = staged.rotation
        var localPath: String? = null
        var resolvedUriString = staged.uriString

        runCatching {
            when (staged.mediaType) {
                MediaType.IMAGE -> {
                    // Copy & normalize every imported image locally (EXIF-rotated, <=2048px, even dimensions)
                    // so ephemeral Photo Picker grants & oversized 12-50MP photos never crash Media3 or OpenGL.
                    val normalized = copyAndNormalizeImageLocally(
                        uri = uri,
                        assetId = assetId,
                        mimeType = staged.mimeType
                    )
                    if (normalized != null) {
                        localPath = normalized.file.absolutePath
                        resolvedUriString = Uri.fromFile(normalized.file).toString()
                        width = normalized.width
                        height = normalized.height
                        rotation = 0
                    } else if (width == null || height == null) {
                        val bounds = readImageBounds(uri)
                        width = bounds.first
                        height = bounds.second
                        rotation = readExifRotation(uri)
                    }
                }
                MediaType.VIDEO, MediaType.AUDIO -> {
                    // Copy video/audio locally when <= 300MB so ephemeral Android Photo Picker URIs
                    // (content://media/picker/...) never lose read permission or throw SecurityException.
                    val copiedFile = copyStreamLocallyIfSafe(
                        uri = uri,
                        assetId = assetId,
                        displayName = staged.displayName,
                        mimeType = staged.mimeType,
                        mediaType = staged.mediaType,
                        knownSizeBytes = staged.sizeBytes
                    )
                    if (copiedFile != null) {
                        localPath = copiedFile.absolutePath
                        resolvedUriString = Uri.fromFile(copiedFile).toString()
                    }
                    val probeUri = copiedFile?.let { Uri.fromFile(it) } ?: uri
                    if (width == null || durationUs == null) {
                        val meta = readMediaMetadata(probeUri)
                        durationUs = meta.durationUs ?: durationUs
                        width = meta.width ?: width
                        height = meta.height ?: height
                        rotation = if (meta.rotation != 0) meta.rotation else rotation
                    }
                }
            }
        }.onFailure { err ->
            Log.w(TAG, "Non-fatal error materializing ${staged.displayName}", err)
        }

        MediaAsset(
            id = assetId,
            uri = resolvedUriString,
            localPath = localPath,
            displayName = staged.displayName,
            mediaType = staged.mediaType,
            durationUs = durationUs,
            width = width,
            height = height,
            rotation = rotation
        )
    }

    private fun hasEnoughStorageForCopy(expectedBytes: Long): Boolean {
        return runCatching {
            val needed = expectedBytes.coerceAtLeast(0L) + 64L * 1024L * 1024L
            val stats = StatFs(importedMediaDir.absolutePath)
            when {
                stats.totalBytes > 0L -> stats.availableBytes > needed
                importedMediaDir.totalSpace > 0L -> importedMediaDir.usableSpace > needed
                else -> true
            }
        }.getOrDefault(true)
    }

    private fun copyStreamLocallyIfSafe(
        uri: Uri,
        assetId: String,
        displayName: String,
        mimeType: String,
        mediaType: MediaType,
        knownSizeBytes: Long
    ): File? {
        if (knownSizeBytes > MAX_LOCAL_MEDIA_COPY_BYTES) return null
        if (!hasEnoughStorageForCopy(knownSizeBytes)) return null
        val ext = resolveExtension(displayName, mimeType, mediaType)
        val outFile = File(importedMediaDir, "$assetId.$ext")
        val tmpFile = File(importedMediaDir, "$assetId.$ext.tmp")
        return try {
            val copiedBytes = context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tmpFile).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        if (Thread.currentThread().isInterrupted) {
                            tmpFile.delete()
                            return null
                        }
                        val read = input.read(buffer)
                        if (read <= 0) break
                        total += read
                        if (total > MAX_LOCAL_MEDIA_COPY_BYTES) {
                            tmpFile.delete()
                            return null
                        }
                        output.write(buffer, 0, read)
                    }
                    output.flush()
                    total
                }
            } ?: return null

            if (copiedBytes <= 0L) {
                tmpFile.delete()
                return null
            }
            if (!tmpFile.renameTo(outFile)) {
                tmpFile.copyTo(outFile, overwrite = true)
                tmpFile.delete()
            }
            outFile.takeIf { it.exists() && it.length() > 0L }
        } catch (_: Throwable) {
            runCatching { tmpFile.delete() }
            null
        }
    }

    private fun resolveExtension(displayName: String, mimeType: String, mediaType: MediaType): String {
        val rawExt = displayName.substringAfterLast('.', "").lowercase()
        if (rawExt in setOf("mp4", "mov", "mkv", "webm", "3gp", "m4v", "mp3", "wav", "m4a", "aac", "ogg", "flac")) {
            return rawExt
        }
        val lowerMime = mimeType.lowercase()
        return when {
            lowerMime.contains("webm") -> "webm"
            lowerMime.contains("matroska") -> "mkv"
            lowerMime.contains("quicktime") -> "mov"
            lowerMime.contains("mpeg") -> "mp3"
            lowerMime.contains("wav") -> "wav"
            lowerMime.contains("ogg") -> "ogg"
            lowerMime.contains("flac") -> "flac"
            mediaType == MediaType.AUDIO -> "m4a"
            else -> "mp4"
        }
    }

    private data class NormalizedImageResult(
        val file: File,
        val width: Int,
        val height: Int
    )

    private fun copyAndNormalizeImageLocally(
        uri: Uri,
        assetId: String,
        mimeType: String
    ): NormalizedImageResult? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            val srcW = bounds.outWidth
            val srcH = bounds.outHeight
            if (srcW <= 0 || srcH <= 0) return@runCatching null

            val maxEdge = 1920
            var sampleSize = 1
            while ((srcW / sampleSize) > maxEdge || (srcH / sampleSize) > maxEdge) {
                sampleSize *= 2
            }

            val wantsAlpha = mimeType.contains("png", ignoreCase = true) ||
                mimeType.contains("webp", ignoreCase = true)
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = if (wantsAlpha) Bitmap.Config.ARGB_8888 else Bitmap.Config.RGB_565
            }
            var bmp = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return@runCatching null

            // Bake EXIF orientation directly into normalized pixels
            val exifDeg = readExifRotation(uri)
            if (exifDeg != 0) {
                val matrix = Matrix().apply { postRotate(exifDeg.toFloat()) }
                val rotated = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, matrix, true)
                if (rotated !== bmp) bmp.recycle()
                bmp = rotated
            }

            // Clamp max edge <= 2048px and guarantee even dimensions for hardware GL/MediaCodec surfaces
            val curMax = maxOf(bmp.width, bmp.height)
            val scale = if (curMax > maxEdge) maxEdge.toFloat() / curMax.toFloat() else 1f
            val targetW = (((bmp.width * scale).toInt().coerceAtLeast(2)) / 2) * 2
            val targetH = (((bmp.height * scale).toInt().coerceAtLeast(2)) / 2) * 2
            if (targetW != bmp.width || targetH != bmp.height) {
                val scaled = Bitmap.createScaledBitmap(bmp, targetW, targetH, true)
                if (scaled !== bmp) bmp.recycle()
                bmp = scaled
            }

            val preservePng = (mimeType.contains("png", ignoreCase = true) ||
                mimeType.contains("webp", ignoreCase = true)) && bmp.hasAlpha()
            val outFile = File(importedMediaDir, if (preservePng) "$assetId.png" else "$assetId.jpg")
            FileOutputStream(outFile).use { fos ->
                if (preservePng) {
                    bmp.compress(Bitmap.CompressFormat.PNG, 100, fos)
                } else {
                    bmp.compress(Bitmap.CompressFormat.JPEG, 92, fos)
                }
            }
            val finalW = bmp.width
            val finalH = bmp.height
            bmp.recycle()

            if (outFile.exists() && outFile.length() > 0L) {
                NormalizedImageResult(outFile, finalW, finalH)
            } else {
                null
            }
        }.onFailure { err ->
            Log.w(TAG, "Local image normalization fallback for $uri", err)
        }.getOrNull()
    }

    suspend fun generateThumbnailStrip(
        asset: MediaAsset,
        frameCount: Int = 5
    ): List<String> = withContext(Dispatchers.IO) {
        if (asset.mediaType == MediaType.AUDIO) return@withContext emptyList()
        val cacheKey = "${asset.id}_$frameCount"
        thumbnailStripMemoryCache.get(cacheKey)?.let { cachedPaths ->
            if (cachedPaths.isNotEmpty() && cachedPaths.all { File(it).exists() }) {
                return@withContext cachedPaths
            }
        }
        val proxyFile = asset.proxyPath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
        val localFile = proxyFile ?: asset.localPath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
        val uri = localFile?.let { Uri.fromFile(it) }
            ?: asset.uri.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
            ?: return@withContext emptyList()

        if (asset.mediaType == MediaType.IMAGE) {
            val outFile = File(thumbsDir, "${asset.id}_0.jpg")
            if (outFile.exists() && outFile.length() > 0L) {
                val res = listOf(outFile.absolutePath)
                thumbnailStripMemoryCache.put(cacheKey, res)
                return@withContext res
            }
            val saved = if (localFile != null) {
                saveScaledImageThumbnailFromFile(localFile, outFile)
            } else {
                saveScaledImageThumbnail(uri, outFile)
            }
            val res = if (saved) {
                listOf(outFile.absolutePath)
            } else if (localFile != null) {
                listOf(localFile.absolutePath)
            } else {
                emptyList()
            }
            if (res.isNotEmpty()) thumbnailStripMemoryCache.put(cacheKey, res)
            return@withContext res
        }

        val count = frameCount.coerceIn(1, 8)
        val cached = (0 until count).map { idx -> File(thumbsDir, "${asset.id}_$idx.jpg") }
        if (cached.all { it.exists() && it.length() > 0L }) {
            val res = cached.map { it.absolutePath }
            thumbnailStripMemoryCache.put(cacheKey, res)
            return@withContext res
        }

        val paths = mutableListOf<String>()
        synchronized(retrieverLock) {
            val retriever = MediaMetadataRetriever()
            try {
                if (!setRetrieverDataSourceSafely(retriever, uri, localFile)) {
                    return@synchronized
                }
                val durationUs = asset.durationUs
                    ?: retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                        ?.toLongOrNull()?.times(1000L)
                    ?: 1_000_000L
                val safeDuration = durationUs.coerceAtLeast(100_000L)

                for (i in 0 until count) {
                    val outFile = cached[i]
                    if (outFile.exists() && outFile.length() > 0L) {
                        paths.add(outFile.absolutePath)
                        continue
                    }
                    val sampleUs = ((i + 0.5) / count.toDouble() * safeDuration).toLong()
                    val bmp = extractScaledVideoFrame(retriever, sampleUs)
                    if (bmp != null) {
                        runCatching {
                            FileOutputStream(outFile).use { fos ->
                                bmp.compress(Bitmap.CompressFormat.JPEG, 78, fos)
                            }
                            paths.add(outFile.absolutePath)
                        }
                        bmp.recycle()
                    }
                }
            } catch (e: Throwable) {
                if (e is CancellationException) throw e
                // Gracefully return any thumbnails generated so far
            } finally {
                runCatching { retriever.release() }
            }
        }
        if (paths.isNotEmpty()) {
            thumbnailStripMemoryCache.put(cacheKey, paths)
        }
        paths
    }

    /**
     * Ranks visual project assets by timeline distance to [playheadUs] so clips visible near
     * the playhead decode proxy filmstrips immediately while distant off-screen clips stay deferred.
     */
    fun rankAssetsAroundPlayhead(
        project: EditorProject,
        playheadUs: Long,
        windowUs: Long = DEFAULT_SCRUB_WINDOW_US
    ): List<MediaAsset> {
        val visualAssets = project.assets.filter { it.mediaType != MediaType.AUDIO }
        if (visualAssets.isEmpty()) return emptyList()
        val distanceByAssetId = HashMap<String, Long>(visualAssets.size)
        for (track in project.tracks) {
            for (clip in track.clips) {
                val clipStart = clip.timelineStartUs
                val clipDur = ((clip.sourceEndUs - clip.sourceStartUs).coerceAtLeast(0L) / clip.speed.coerceAtLeast(0.05f)).toLong()
                val clipEnd = clipStart + clipDur
                val dist = when {
                    playheadUs in clipStart..clipEnd -> 0L
                    playheadUs < clipStart -> clipStart - playheadUs
                    else -> playheadUs - clipEnd
                }
                val prev = distanceByAssetId[clip.assetId]
                if (prev == null || dist < prev) {
                    distanceByAssetId[clip.assetId] = dist
                }
            }
        }
        return visualAssets.sortedWith(
            compareBy<MediaAsset>(
                { (distanceByAssetId[it.id] ?: Long.MAX_VALUE) > windowUs },
                { distanceByAssetId[it.id] ?: Long.MAX_VALUE },
                { it.id }
            )
        )
    }

    /**
     * Evicts thumbnail cache entries whose asset IDs are outside the active scrub window.
     */
    fun evictThumbnailStripsExcept(keepAssetIds: Set<String>) {
        val keys = thumbnailStripMemoryCache.snapshot().keys
        for (key in keys) {
            val assetId = key.substringBeforeLast('_')
            if (assetId !in keepAssetIds) {
                thumbnailStripMemoryCache.remove(key)
            }
        }
    }

    suspend fun checkMissingAssets(assets: List<MediaAsset>): Set<String> = withContext(Dispatchers.IO) {
        val missing = mutableSetOf<String>()
        for (asset in assets) {
            val localOk = asset.localPath?.let { File(it).exists() } == true
            if (localOk) continue
            val uriOk = asset.uri.takeIf { it.isNotBlank() }?.let { raw ->
                runCatching {
                    context.contentResolver.openAssetFileDescriptor(Uri.parse(raw), "r")?.use { true } ?: false
                }.getOrDefault(false)
            } ?: false
            if (!uriOk) {
                missing.add(asset.id)
            }
        }
        missing
    }

    private fun resolveTreeDisplayName(treeUri: Uri): String {
        val docId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
        return docId?.substringAfter(':')?.ifBlank { "Device Storage" } ?: "Storage Folder"
    }

    private fun queryNameAndSize(uri: Uri): Pair<String, Long> {
        var name = uri.lastPathSegment?.substringAfterLast('/') ?: "Media"
        var size = 0L
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) name = cursor.getString(nameIdx).orEmpty().ifBlank { name }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx)
                }
            }
        }
        return name to size
    }

    private fun readImageBounds(uri: Uri): Pair<Int?, Int?> {
        return runCatching {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
            }
            val w = opts.outWidth.takeIf { it > 0 }
            val h = opts.outHeight.takeIf { it > 0 }
            w to h
        }.getOrDefault(null to null)
    }

    private fun readExifRotation(uri: Uri): Int {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                when (ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270
                    else -> 0
                }
            } ?: 0
        }.getOrDefault(0)
    }

    private data class RetrieverMeta(
        val durationUs: Long?,
        val width: Int?,
        val height: Int?,
        val rotation: Int,
        val savedThumbPath: String? = null
    )

    private fun readMediaMetadata(
        uri: Uri,
        captureThumbOutFile: File? = null
    ): RetrieverMeta {
        return synchronized(retrieverLock) {
            val retriever = MediaMetadataRetriever()
            try {
                if (!setRetrieverDataSourceSafely(retriever, uri)) {
                    return@synchronized RetrieverMeta(null, null, null, 0)
                }
                val durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()
                val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()
                val rot = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                var savedPath: String? = null
                if (captureThumbOutFile != null && (w ?: 0) > 0) {
                    if (captureThumbOutFile.exists() && captureThumbOutFile.length() > 0L) {
                        savedPath = captureThumbOutFile.absolutePath
                    } else {
                        val bmp = extractScaledVideoFrame(retriever, 250_000L)
                            ?: extractScaledVideoFrame(retriever, 0L)
                        if (bmp != null) {
                            val ok = runCatching {
                                FileOutputStream(captureThumbOutFile).use { fos ->
                                    bmp.compress(Bitmap.CompressFormat.JPEG, 78, fos)
                                }
                                captureThumbOutFile.exists() && captureThumbOutFile.length() > 0L
                            }.getOrDefault(false)
                            bmp.recycle()
                            if (ok) savedPath = captureThumbOutFile.absolutePath
                        }
                    }
                }
                RetrieverMeta(
                    durationUs = durMs?.times(1000L),
                    width = w,
                    height = h,
                    rotation = rot,
                    savedThumbPath = savedPath
                )
            } catch (_: Throwable) {
                RetrieverMeta(null, null, null, 0)
            } finally {
                runCatching { retriever.release() }
            }
        }
    }

    private fun computePowerOfTwoSampleSize(width: Int, height: Int, targetMaxPx: Int): Int {
        var sample = 1
        while ((width / sample) > targetMaxPx * 2 || (height / sample) > targetMaxPx * 2) {
            sample *= 2
        }
        return sample.coerceAtLeast(1)
    }

    private fun saveScaledImageThumbnail(uri: Uri, outFile: File): Boolean {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching false
            val sampleSize = computePowerOfTwoSampleSize(bounds.outWidth, bounds.outHeight, 256)
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val bmp = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            } ?: return@runCatching false
            FileOutputStream(outFile).use { fos ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 80, fos)
            }
            bmp.recycle()
            outFile.exists() && outFile.length() > 0L
        }.getOrDefault(false)
    }

    private fun saveScaledImageThumbnailFromFile(sourceFile: File, outFile: File): Boolean {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(sourceFile.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching false
            val sampleSize = computePowerOfTwoSampleSize(bounds.outWidth, bounds.outHeight, 256)
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val bmp = BitmapFactory.decodeFile(sourceFile.absolutePath, decodeOpts) ?: return@runCatching false
            FileOutputStream(outFile).use { fos ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 80, fos)
            }
            bmp.recycle()
            outFile.exists() && outFile.length() > 0L
        }.getOrDefault(false)
    }

    private fun extractScaledVideoFrame(retriever: MediaMetadataRetriever, timeUs: Long): Bitmap? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            retriever.getScaledFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 240, 240)
        } else {
            val raw = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) ?: return null
            val scale = 240f / maxOf(raw.width, raw.height).coerceAtLeast(1)
            if (scale < 1f) {
                val scaled = Bitmap.createScaledBitmap(
                    raw,
                    (raw.width * scale).toInt().coerceAtLeast(1),
                    (raw.height * scale).toInt().coerceAtLeast(1),
                    true
                )
                if (scaled !== raw) raw.recycle()
                scaled
            } else {
                raw
            }
        }
    }

    companion object {
        private const val TAG = "KimoMediaImport"
        private const val MAX_LOCAL_MEDIA_COPY_BYTES = 1536L * 1024L * 1024L
        const val SCRUB_WINDOW_LRU_LIMIT = 16
        const val DEFAULT_SCRUB_WINDOW_US = 15_000_000L
        const val DEFAULT_IMAGE_AUTO_DURATION_US = 3_500_000L
        const val DEFAULT_IMAGE_MANUAL_DURATION_US = 4_000_000L
        const val DEFAULT_FALLBACK_VIDEO_DURATION_US = 5_000_000L

        fun classifyMediaType(mimeType: String, displayName: String): MediaType? {
            val lowerMime = mimeType.lowercase()
            if (lowerMime.startsWith("video/")) return MediaType.VIDEO
            if (lowerMime.startsWith("image/")) return MediaType.IMAGE
            if (lowerMime.startsWith("audio/")) return MediaType.AUDIO

            return when (displayName.substringAfterLast('.', "").lowercase()) {
                "mp4", "mov", "mkv", "webm", "3gp", "m4v" -> MediaType.VIDEO
                "jpg", "jpeg", "png", "webp", "heic", "heif", "bmp" -> MediaType.IMAGE
                "mp3", "wav", "m4a", "aac", "ogg", "flac" -> MediaType.AUDIO
                else -> null
            }
        }

        private fun fallbackMimeFor(mediaType: MediaType): String = when (mediaType) {
            MediaType.VIDEO -> "video/mp4"
            MediaType.IMAGE -> "image/jpeg"
            MediaType.AUDIO -> "audio/mp4"
        }

        /**
         * Resolves effective display (width, height) taking video/EXIF rotation (90°/270°) into account.
         */
        fun resolveDisplayDimensions(asset: MediaAsset): Pair<Int, Int>? {
            val rawW = asset.width?.takeIf { it > 0 } ?: return null
            val rawH = asset.height?.takeIf { it > 0 } ?: return null
            val normRot = ((asset.rotation % 360) + 360) % 360
            return if (normRot == 90 || normRot == 270) rawH to rawW else rawW to rawH
        }

        /**
         * Resolves the closest project AspectRatioPreset and clean even dimensions matching an imported visual asset.
         */
        fun resolveProjectFrameForAsset(asset: MediaAsset): Triple<AspectRatioPreset, Int, Int>? {
            val (w, h) = resolveDisplayDimensions(asset) ?: return null
            val ratio = w.toFloat() / h.toFloat().coerceAtLeast(1f)
            return when {
                ratio >= 1.25f -> {
                    // Landscape video/photo: preserve natural landscape aspect ratio cleanly
                    val preset = if (kotlin.math.abs(ratio - (16f / 9f)) <= 0.16f) {
                        AspectRatioPreset.LANDSCAPE_16_9
                    } else {
                        AspectRatioPreset.CUSTOM
                    }
                    val targetW = 1920
                    val targetH = ((targetW / ratio).toInt().coerceIn(720, 1920) / 2) * 2
                    Triple(preset, targetW, targetH)
                }
                ratio <= 0.72f -> {
                    Triple(AspectRatioPreset.PORTRAIT_9_16, AspectRatioPreset.PORTRAIT_9_16.width, AspectRatioPreset.PORTRAIT_9_16.height)
                }
                ratio in 0.73f..0.90f -> {
                    Triple(AspectRatioPreset.SOCIAL_4_5, AspectRatioPreset.SOCIAL_4_5.width, AspectRatioPreset.SOCIAL_4_5.height)
                }
                else -> {
                    Triple(AspectRatioPreset.SQUARE_1_1, AspectRatioPreset.SQUARE_1_1.width, AspectRatioPreset.SQUARE_1_1.height)
                }
            }
        }

        fun applyImportedAssetsToProject(
            project: EditorProject,
            newAssets: List<MediaAsset>,
            autoEditMode: Boolean,
            noiseCleanPreset: NoiseCleanPreset,
            targetTrackId: String? = null,
            stackAsNewLayer: Boolean = false,
            insertAtUs: Long? = null
        ): EditorProject {
            if (newAssets.isEmpty()) return project

            val hadExistingVisualClips = project.tracks.any { track ->
                (track.type == TrackType.VIDEO || track.type == TrackType.OVERLAY || track.type == TrackType.IMAGE) &&
                    track.clips.isNotEmpty()
            }

            val mergedAssets = (project.assets + newAssets).distinctBy { it.id }
            val visualAssets = newAssets.filter { it.mediaType == MediaType.VIDEO || it.mediaType == MediaType.IMAGE }
            val audioAssets = newAssets.filter { it.mediaType == MediaType.AUDIO }

            fun buildVisualClips(assetsToBuild: List<MediaAsset>, startCursorUs: Long): List<EditorClip> {
                var cursorUs = startCursorUs.coerceAtLeast(0L)
                return assetsToBuild.mapIndexed { index, asset ->
                    val clipDurationUs = when (asset.mediaType) {
                        MediaType.IMAGE -> {
                            if (autoEditMode) DEFAULT_IMAGE_AUTO_DURATION_US else DEFAULT_IMAGE_MANUAL_DURATION_US
                        }
                        MediaType.VIDEO -> {
                            (asset.durationUs ?: DEFAULT_FALLBACK_VIDEO_DURATION_US).coerceAtLeast(500_000L)
                        }
                        MediaType.AUDIO -> 0L
                    }
                    val autoKeyframes = if (autoEditMode && asset.mediaType == MediaType.IMAGE) {
                        val startScale = if (index % 2 == 0) 1.0f else 1.10f
                        val endScale = if (index % 2 == 0) 1.12f else 1.0f
                        listOf(
                            Keyframe(
                                id = "kf_${UUID.randomUUID().toString().take(6)}",
                                timeOffsetUs = 0L,
                                property = KeyframeProperty.SCALE,
                                value = startScale,
                                easing = EasingSpec(type = EasingType.EASE_IN_OUT)
                            ),
                            Keyframe(
                                id = "kf_${UUID.randomUUID().toString().take(6)}",
                                timeOffsetUs = clipDurationUs,
                                property = KeyframeProperty.SCALE,
                                value = endScale,
                                easing = EasingSpec(type = EasingType.EASE_IN_OUT)
                            )
                        )
                    } else {
                        emptyList()
                    }
                    val autoEffects = if (autoEditMode && asset.mediaType == MediaType.IMAGE) {
                        listOf(
                            EffectSpec(
                                id = "eff_${UUID.randomUUID().toString().take(6)}",
                                effectType = "ken_burns_auto",
                                intensity = 0.6f
                            )
                        )
                    } else {
                        emptyList()
                    }
                    val clip = EditorClip(
                        id = "clip_${UUID.randomUUID().toString().take(8)}",
                        assetId = asset.id,
                        label = asset.displayName,
                        timelineStartUs = cursorUs,
                        sourceStartUs = 0L,
                        sourceEndUs = clipDurationUs,
                        effects = autoEffects,
                        keyframes = autoKeyframes,
                        audioEnhancement = AudioEnhancementSpec(
                            noiseCleanEnabled = autoEditMode,
                            preset = noiseCleanPreset,
                            suppressionStrength = noiseCleanPreset.suppressionStrength,
                            voiceIsolationLevel = noiseCleanPreset.voiceIsolation
                        )
                    )
                    cursorUs += clipDurationUs
                    clip
                }
            }

            fun buildAudioClips(assetsToBuild: List<MediaAsset>, startCursorUs: Long): List<EditorClip> {
                var cursorUs = startCursorUs.coerceAtLeast(0L)
                return assetsToBuild.map { asset ->
                    val clipDurationUs = (asset.durationUs ?: DEFAULT_FALLBACK_VIDEO_DURATION_US)
                        .coerceAtLeast(500_000L)
                    val clip = EditorClip(
                        id = "clip_${UUID.randomUUID().toString().take(8)}",
                        assetId = asset.id,
                        label = asset.displayName,
                        timelineStartUs = cursorUs,
                        sourceStartUs = 0L,
                        sourceEndUs = clipDurationUs,
                        audioEnhancement = AudioEnhancementSpec(
                            noiseCleanEnabled = autoEditMode,
                            preset = noiseCleanPreset,
                            suppressionStrength = noiseCleanPreset.suppressionStrength,
                            voiceIsolationLevel = noiseCleanPreset.voiceIsolation
                        )
                    )
                    cursorUs += clipDurationUs
                    clip
                }
            }

            var updatedTracks = project.tracks

            if (stackAsNewLayer) {
                if (visualAssets.isNotEmpty()) {
                    val existingOverlays = updatedTracks.count { it.type == TrackType.OVERLAY && it.clips.isNotEmpty() }
                    val stackClips = buildVisualClips(visualAssets, insertAtUs ?: 0L).map { clip ->
                        clip.copy(transform = clip.transform.copy(scaleX = 0.68f, scaleY = 0.68f))
                    }
                    val emptyBuiltInOverlay = updatedTracks.firstOrNull {
                        it.id == "track_overlay" && it.clips.isEmpty() && !it.locked
                    }
                    updatedTracks = if (emptyBuiltInOverlay != null) {
                        val filled = emptyBuiltInOverlay.copy(name = "Overlay 1", clips = stackClips)
                        listOf(filled) + updatedTracks.filterNot { it.id == emptyBuiltInOverlay.id }
                    } else {
                        val newTrack = EditorTrack(
                            id = "track_overlay_${UUID.randomUUID().toString().take(6)}",
                            name = "Layer ${existingOverlays + 2}",
                            type = TrackType.OVERLAY,
                            clips = stackClips
                        )
                        listOf(newTrack) + updatedTracks
                    }
                }
                if (audioAssets.isNotEmpty()) {
                    val existingAudio = updatedTracks.count { it.type == TrackType.AUDIO && it.clips.isNotEmpty() }
                    val stackAudioClips = buildAudioClips(audioAssets, insertAtUs ?: 0L)
                    val emptyBuiltInAudio = updatedTracks.firstOrNull {
                        it.id == "track_audio" && it.clips.isEmpty() && !it.locked
                    }
                    updatedTracks = if (emptyBuiltInAudio != null) {
                        updatedTracks.map { t ->
                            if (t.id == emptyBuiltInAudio.id) t.copy(clips = stackAudioClips) else t
                        }
                    } else {
                        val newTrack = EditorTrack(
                            id = "track_audio_${UUID.randomUUID().toString().take(6)}",
                            name = "Audio ${existingAudio + 1}",
                            type = TrackType.AUDIO,
                            clips = stackAudioClips
                        )
                        updatedTracks + newTrack
                    }
                }
            } else {
                val explicitTrack = targetTrackId?.let { id -> updatedTracks.firstOrNull { it.id == id && !it.locked } }
                val explicitVisualTargetId = explicitTrack?.takeIf {
                    it.type == TrackType.VIDEO || it.type == TrackType.OVERLAY || it.type == TrackType.IMAGE
                }?.id
                val explicitAudioTargetId = explicitTrack?.takeIf {
                    it.type == TrackType.AUDIO || it.type == TrackType.VOICEOVER
                }?.id

                var visualPlaced = false
                var audioPlaced = false
                updatedTracks = updatedTracks.map { track ->
                    when {
                        visualAssets.isNotEmpty() && !visualPlaced &&
                            ((explicitVisualTargetId != null && track.id == explicitVisualTargetId) ||
                                (explicitVisualTargetId == null && track.type == TrackType.VIDEO)) -> {
                            visualPlaced = true
                            val cursorUs = track.clips.maxOfOrNull {
                                it.timelineStartUs + ((it.sourceEndUs - it.sourceStartUs) / it.speed).toLong()
                            } ?: 0L
                            track.copy(clips = (track.clips + buildVisualClips(visualAssets, cursorUs)).sortedBy { it.timelineStartUs })
                        }
                        audioAssets.isNotEmpty() && !audioPlaced &&
                            ((explicitAudioTargetId != null && track.id == explicitAudioTargetId) ||
                                (explicitAudioTargetId == null && track.type == TrackType.AUDIO)) -> {
                            audioPlaced = true
                            val cursorUs = track.clips.maxOfOrNull {
                                it.timelineStartUs + ((it.sourceEndUs - it.sourceStartUs) / it.speed).toLong()
                            } ?: 0L
                            track.copy(clips = (track.clips + buildAudioClips(audioAssets, cursorUs)).sortedBy { it.timelineStartUs })
                        }
                        else -> track
                    }
                }
            }

            val totalDurationUs = updatedTracks
                .flatMap { it.clips }
                .maxOfOrNull { it.timelineStartUs + ((it.sourceEndUs - it.sourceStartUs) / it.speed).toLong() }
                ?: project.durationUs

            val allVideoClips = updatedTracks.firstOrNull { it.type == TrackType.VIDEO }?.clips.orEmpty()
            val resolvedMode = when {
                autoEditMode && allVideoClips.size > 1 -> CreationMode.MULTI_CLIP
                autoEditMode && visualAssets.isNotEmpty() && visualAssets.all { it.mediaType == MediaType.IMAGE } ->
                    CreationMode.IMAGE_MOTION
                else -> project.creationMode
            }

            // When importing the first visual clip into an empty project, auto-match canvas aspect ratio
            // so landscape videos preserve their full natural frame instead of shrinking into portrait 9:16!
            val primaryVisual = visualAssets.firstOrNull()
            val autoFrame = if (!hadExistingVisualClips && !stackAsNewLayer && primaryVisual != null) {
                resolveProjectFrameForAsset(primaryVisual)
            } else {
                null
            }

            return project.copy(
                assets = mergedAssets,
                tracks = updatedTracks,
                creationMode = resolvedMode,
                durationUs = totalDurationUs,
                aspectRatio = autoFrame?.first ?: project.aspectRatio,
                width = autoFrame?.second ?: project.width,
                height = autoFrame?.third ?: project.height
            )
        }
    }
}

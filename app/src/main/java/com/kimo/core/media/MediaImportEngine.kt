package com.kimo.core.media

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.exifinterface.media.ExifInterface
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

class MediaImportEngine(private val context: Context) {

    private val thumbsDir: File by lazy {
        File(context.filesDir, "thumbs").apply { mkdirs() }
    }

    fun takePersistableReadPermission(uri: Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
    }

    fun getPersistedStorageFolders(): List<GrantedStorageFolder> {
        return context.contentResolver.persistedUriPermissions
            .filter { it.isReadPermission && DocumentsContract.isTreeUri(it.uri) }
            .map { perm ->
                GrantedStorageFolder(
                    treeUri = perm.uri.toString(),
                    displayName = resolveTreeDisplayName(perm.uri),
                    grantedAtMs = perm.persistedTime
                )
            }
            .sortedByDescending { it.grantedAtMs }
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
        takePersistableReadPermission(uri)
        val mime = context.contentResolver.getType(uri).orEmpty()
        val (name, size) = queryNameAndSize(uri)
        val mediaType = classifyMediaType(mime, name) ?: return@withContext null

        var durationUs: Long? = null
        var width: Int? = null
        var height: Int? = null
        var rotation = 0

        when (mediaType) {
            MediaType.IMAGE -> {
                val bounds = readImageBounds(uri)
                width = bounds.first
                height = bounds.second
                rotation = readExifRotation(uri)
            }
            MediaType.VIDEO, MediaType.AUDIO -> {
                val meta = readMediaMetadata(uri)
                durationUs = meta.durationUs
                width = meta.width
                height = meta.height
                rotation = meta.rotation
            }
        }

        StagedMediaItem(
            id = "stg_${UUID.randomUUID().toString().take(8)}",
            uriString = uri.toString(),
            displayName = name,
            mimeType = mime.ifBlank { fallbackMimeFor(mediaType) },
            mediaType = mediaType,
            durationUs = durationUs,
            width = width,
            height = height,
            rotation = rotation,
            sizeBytes = size,
            dateModifiedMs = System.currentTimeMillis()
        )
    }

    suspend fun materializeAsset(staged: StagedMediaItem): MediaAsset = withContext(Dispatchers.IO) {
        val uri = Uri.parse(staged.uriString)
        var durationUs = staged.durationUs
        var width = staged.width
        var height = staged.height
        var rotation = staged.rotation

        if (width == null || (staged.mediaType != MediaType.IMAGE && durationUs == null)) {
            when (staged.mediaType) {
                MediaType.IMAGE -> {
                    val bounds = readImageBounds(uri)
                    width = bounds.first
                    height = bounds.second
                    rotation = readExifRotation(uri)
                }
                MediaType.VIDEO, MediaType.AUDIO -> {
                    val meta = readMediaMetadata(uri)
                    durationUs = meta.durationUs
                    width = meta.width
                    height = meta.height
                    rotation = meta.rotation
                }
            }
        }

        MediaAsset(
            id = "ast_${UUID.randomUUID().toString().take(8)}",
            uri = staged.uriString,
            localPath = null,
            displayName = staged.displayName,
            mediaType = staged.mediaType,
            durationUs = durationUs,
            width = width,
            height = height,
            rotation = rotation
        )
    }

    suspend fun generateThumbnailStrip(
        asset: MediaAsset,
        frameCount: Int = 5
    ): List<String> = withContext(Dispatchers.IO) {
        if (asset.mediaType == MediaType.AUDIO) return@withContext emptyList()
        val uri = Uri.parse(asset.uri)

        if (asset.mediaType == MediaType.IMAGE) {
            val outFile = File(thumbsDir, "${asset.id}_0.jpg")
            if (outFile.exists() && outFile.length() > 0L) {
                return@withContext listOf(outFile.absolutePath)
            }
            val saved = saveScaledImageThumbnail(uri, outFile)
            return@withContext if (saved) listOf(outFile.absolutePath) else emptyList()
        }

        val count = frameCount.coerceIn(1, 8)
        val cached = (0 until count).map { idx -> File(thumbsDir, "${asset.id}_$idx.jpg") }
        if (cached.all { it.exists() && it.length() > 0L }) {
            return@withContext cached.map { it.absolutePath }
        }

        val paths = mutableListOf<String>()
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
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
        } catch (_: Throwable) {
            // Gracefully return any thumbnails generated so far
        } finally {
            runCatching { retriever.release() }
        }
        paths
    }

    suspend fun checkMissingAssets(assets: List<MediaAsset>): Set<String> = withContext(Dispatchers.IO) {
        val missing = mutableSetOf<String>()
        for (asset in assets) {
            val localOk = asset.localPath?.let { File(it).exists() } == true
            if (localOk) continue
            val uriOk = runCatching {
                context.contentResolver.openAssetFileDescriptor(Uri.parse(asset.uri), "r")?.use { true } ?: false
            }.getOrDefault(false)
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
        val rotation: Int
    )

    private fun readMediaMetadata(uri: Uri): RetrieverMeta {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
            val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()
            val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()
            val rot = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            RetrieverMeta(
                durationUs = durMs?.times(1000L),
                width = w,
                height = h,
                rotation = rot
            )
        } catch (_: Throwable) {
            RetrieverMeta(null, null, null, 0)
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun saveScaledImageThumbnail(uri: Uri, outFile: File): Boolean {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val maxDim = maxOf(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
            val sampleSize = (maxDim / 256).coerceAtLeast(1)
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val bmp = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            } ?: return@runCatching false
            FileOutputStream(outFile).use { fos ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 82, fos)
            }
            bmp.recycle()
            true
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
                        updatedTracks.map { t ->
                            if (t.id == emptyBuiltInOverlay.id) t.copy(name = "Overlay 1", clips = stackClips) else t
                        }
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

            return project.copy(
                assets = mergedAssets,
                tracks = updatedTracks,
                creationMode = resolvedMode,
                durationUs = totalDurationUs
            )
        }
    }
}

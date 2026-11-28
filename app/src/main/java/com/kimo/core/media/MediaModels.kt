package com.kimo.core.media

import com.kimo.core.model.MediaType

data class StagedMediaItem(
    val id: String,
    val uriString: String,
    val displayName: String,
    val mimeType: String,
    val mediaType: MediaType,
    val durationUs: Long? = null,
    val width: Int? = null,
    val height: Int? = null,
    val rotation: Int = 0,
    val sizeBytes: Long = 0L,
    val dateModifiedMs: Long = 0L,
    val previewPath: String? = null
)

data class GrantedStorageFolder(
    val treeUri: String,
    val displayName: String,
    val grantedAtMs: Long = System.currentTimeMillis()
)

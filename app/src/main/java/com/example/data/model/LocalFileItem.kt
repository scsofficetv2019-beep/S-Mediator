package com.example.data.model

data class LocalFileItem(
    val id: String,
    val name: String,
    val pathOrUri: String,
    val isDirectory: Boolean,
    val isSafDocument: Boolean,
    val sizeBytes: Long,
    val lastModified: Long,
    val mimeType: String,
    val mediaKind: MediaKind,
    val itemCount: Int = 0,
    val durationMs: Long = 0L,
    val folderName: String = "Internal",
    val folderPath: String = "",
    val storageSource: StorageTarget = StorageTarget.INTERNAL
)

package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class DownloadStatus {
    QUEUED,
    DOWNLOADING,
    MERGING,
    PAUSED,
    COMPLETED,
    FAILED
}

enum class MediaKind {
    VIDEO,
    AUDIO,
    IMAGE,
    DOCUMENT,
    APK,
    ARCHIVE,
    OTHER
}

enum class StorageTarget(val label: String) {
    INTERNAL("Internal Storage"),
    SD_CARD("External SD Card"),
    CUSTOM_SAF("Custom Folder")
}

@Entity(tableName = "download_tasks")
data class DownloadTask(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val sourceUrl: String,
    val videoStreamUrl: String,
    val audioStreamUrl: String? = null,
    val userAgent: String? = null,
    val qualityLabel: String,
    val mimeType: String,
    val mediaKind: MediaKind,
    val storageTarget: StorageTarget,
    val customTreeUri: String? = null,
    val outputFileName: String,
    val outputPathOrUri: String? = null,
    val thumbnailUrl: String? = null,
    val totalBytes: Long = -1L,
    val downloadedBytes: Long = 0L,
    val progress: Float = 0f,
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val errorMessage: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "playback_positions")
data class PlaybackPosition(
    @PrimaryKey val uriKey: String,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAt: Long = System.currentTimeMillis()
)

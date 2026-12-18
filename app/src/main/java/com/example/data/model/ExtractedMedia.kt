package com.example.data.model

data class StreamOption(
    val id: String,
    val label: String,
    val qualityRank: Int,
    val extension: String,
    val mimeType: String,
    val videoUrl: String,
    val audioUrl: String? = null,
    val userAgent: String? = null,
    val requiresMerge: Boolean = false,
    val estimatedSizeBytes: Long = -1L,
    val mediaKind: MediaKind = MediaKind.VIDEO
)

data class PlaylistEntry(
    val id: String,
    val index: Int,
    val title: String,
    val pageUrl: String,
    val directStreamUrl: String? = null,
    val thumbnailUrl: String? = null,
    val durationText: String? = null,
    val selected: Boolean = true
)

data class ExtractedMedia(
    val sourceUrl: String,
    val title: String,
    val siteName: String,
    val thumbnailUrl: String? = null,
    val durationSeconds: Long = 0L,
    val streams: List<StreamOption> = emptyList(),
    val playlistEntries: List<PlaylistEntry> = emptyList(),
    val isPlaylist: Boolean = playlistEntries.isNotEmpty()
)

data class BrowserDetectedMedia(
    val url: String,
    val title: String,
    val mimeType: String,
    val sizeBytes: Long = -1L,
    val mediaKind: MediaKind,
    val qualityHint: String = "",
    val userAgent: String? = null
)

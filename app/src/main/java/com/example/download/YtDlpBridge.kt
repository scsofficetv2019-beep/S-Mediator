package com.example.download

import android.content.Context
import com.example.data.model.ExtractedMedia
import com.example.data.model.MediaKind
import com.example.data.model.PlaylistEntry
import com.example.data.model.StreamOption
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.*
import org.json.JSONObject
import java.io.File

/** yt-dlp engine (same one SnapTube-style apps use). Self-updates so YouTube changes do not break downloads. */
object YtDlpBridge {
    private val lock = Any()
    @Volatile private var ready = false

    fun ensureInit(ctx: Context): Boolean = synchronized(lock) {
        if (ready) return true
        runCatching {
            YoutubeDL.getInstance().init(ctx.applicationContext)
            FFmpeg.getInstance().init(ctx.applicationContext)
            ready = true
        }
        ready
    }

    fun updateInBackground(ctx: Context) {
        CoroutineScope(Dispatchers.IO).launch {
            if (ensureInit(ctx)) runCatching {
                YoutubeDL.getInstance().updateYoutubeDL(ctx.applicationContext, YoutubeDL.UpdateChannel.STABLE)
            }
        }
    }

    fun analyze(ctx: Context, url: String): ExtractedMedia? = runCatching {
        if (!ensureInit(ctx)) return null
        val isList = url.contains("list=") && (url.contains("/playlist") || !url.contains("v="))
        val req = YoutubeDLRequest(url).apply {
            addOption("-J"); addOption("--no-warnings")
            if (isList) addOption("--flat-playlist") else addOption("--no-playlist")
        }
        val j = JSONObject(YoutubeDL.getInstance().execute(req).out)
        val title = j.optString("title", "Video")
        val thumb = j.optString("thumbnail").ifBlank { null }
        if (j.has("entries")) {
            val arr = j.getJSONArray("entries")
            val list = (0 until arr.length()).mapNotNull { i ->
                val e = arr.optJSONObject(i) ?: return@mapNotNull null
                val id = e.optString("id"); if (id.isBlank()) return@mapNotNull null
                val d = e.optLong("duration", 0)
                PlaylistEntry(id, i + 1, e.optString("title", "Video $id"),
                    e.optString("url").takeIf { it.startsWith("http") } ?: "https://www.youtube.com/watch?v=$id",
                    thumbnailUrl = "https://i.ytimg.com/vi/$id/mqdefault.jpg",
                    durationText = if (d > 0) "%d:%02d".format(d / 60, d % 60) else null)
            }
            return ExtractedMedia(url, title, "YouTube", thumb, playlistEntries = list)
        }
        val fm = j.optJSONArray("formats") ?: return null
        var bestAudio = 0L
        val heights = sortedMapOf<Int, Long>()
        for (i in 0 until fm.length()) {
            val f = fm.getJSONObject(i)
            val size = f.optLong("filesize", f.optLong("filesize_approx", -1L))
            val vc = f.optString("vcodec"); val ac = f.optString("acodec")
            val h = f.optInt("height", 0)
            if (vc != "none" && h > 0) heights[h] = maxOf(heights[h] ?: 0L, size)
            if (vc == "none" && ac != "none") bestAudio = maxOf(bestAudio, size)
        }
        val src = "ytdlp://$url"
        val out = mutableListOf<StreamOption>()
        heights.keys.sortedDescending().forEach { h ->
            val sz = (heights[h] ?: 0L).let { if (it > 0) it + maxOf(bestAudio, 0L) else -1L }
            out += StreamOption("yd_v$h", "${h}p MP4", h, "mp4", "video/mp4", src,
                userAgent = "fmt:bv*[height<=$h]+ba/b[height<=$h]", estimatedSizeBytes = sz)
        }
        out += StreamOption("yd_a_m4a", "Audio M4A (best)", 1, "m4a", "audio/mp4", src,
            userAgent = "fmt:ba/b", estimatedSizeBytes = bestAudio.takeIf { it > 0 } ?: -1L, mediaKind = MediaKind.AUDIO)
        ExtractedMedia(url, title, j.optString("extractor_key", "Web"), thumb, j.optLong("duration", 0), out)
    }.getOrNull()

    /** Runs the download into tempDir and returns the finished file. */
    suspend fun download(
        ctx: Context, pageUrl: String, fmt: String, tempDir: File, prefix: String, audio: Boolean,
        onProgress: (Float) -> Unit
    ): File = coroutineScope {
        check(ensureInit(ctx)) { "Downloader engine failed to start" }
        tempDir.listFiles { f -> f.name.startsWith(prefix) }?.forEach { it.delete() }
        val req = YoutubeDLRequest(pageUrl).apply {
            addOption("-f", fmt.removePrefix("fmt:"))
            addOption("-o", File(tempDir, "$prefix.%(ext)s").absolutePath)
            addOption("--no-playlist"); addOption("--no-part"); addOption("--retries", "10")
            addOption("--concurrent-fragments", "4")
            if (audio) { addOption("-x"); addOption("--audio-format", "m4a") }
            else addOption("--merge-output-format", "mp4")
        }
        val watcher = launch { try { awaitCancellation() } finally { YoutubeDL.getInstance().destroyProcessById(prefix) } }
        try {
            withContext(Dispatchers.IO) {
                YoutubeDL.getInstance().execute(req, prefix) { p, _, _ -> onProgress((p / 100f).coerceIn(0f, 1f)) }
            }
        } finally { watcher.cancel() }
        tempDir.listFiles { f -> f.name.startsWith(prefix) && !f.name.endsWith(".part") }?.maxByOrNull { it.length() }
            ?: error("Download finished but no file was produced")
    }
}

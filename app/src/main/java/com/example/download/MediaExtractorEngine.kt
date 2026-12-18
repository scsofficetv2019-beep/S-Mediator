package com.example.download

import android.webkit.CookieManager
import com.example.data.model.ExtractedMedia
import com.example.data.model.MediaKind
import com.example.data.model.PlaylistEntry
import com.example.data.model.StreamOption
import com.example.storage.StorageManagerHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.URLDecoder
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class MediaExtractorEngine(private val client: OkHttpClient, private val appContext: android.content.Context) {

    private val mobileUserAgent =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    private val desktopUserAgent =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    suspend fun analyzeUrl(rawUrl: String): Result<ExtractedMedia> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanUrl = extractFirstUrl(rawUrl)
                ?: throw IllegalArgumentException("Please enter a valid http/https URL")
            val host = runCatching { URI(cleanUrl).host.orEmpty().lowercase() }.getOrDefault("")

            // 1. YouTube videos, Shorts, and Playlists
            if (host.contains("youtube.com") || host.contains("youtu.be")) {
                YtDlpBridge.analyze(appContext, cleanUrl)?.let { return@runCatching it }
                val ytResult = tryExtractYouTube(cleanUrl)
                if (ytResult != null && (ytResult.streams.isNotEmpty() || ytResult.playlistEntries.isNotEmpty())) {
                    return@runCatching ytResult
                }
                throw IllegalStateException(
                    "Could not extract YouTube streams directly. Play the video inside the Browser to capture its live stream."
                )
            }

            // 2. Vimeo direct config extraction
            if (host.contains("vimeo.com")) {
                val vimeoResult = tryExtractVimeo(cleanUrl)
                if (vimeoResult != null && vimeoResult.streams.isNotEmpty()) {
                    return@runCatching vimeoResult
                }
            }

            // 3. Probe headers (HEAD) to detect direct media, photo, APK, or document files
            val headReq = buildRequest(cleanUrl, mobileUserAgent).head().build()
            var contentType = ""
            var contentLength = -1L
            var contentDisposition = ""
            var finalUrl = cleanUrl

            runCatching {
                client.newCall(headReq).execute().use { resp ->
                    finalUrl = resp.request.url.toString()
                    contentType = resp.header("Content-Type").orEmpty().lowercase()
                    contentLength = resp.header("Content-Length")?.toLongOrNull() ?: -1L
                    contentDisposition = resp.header("Content-Disposition").orEmpty()
                }
            }

            val lowerUrl = finalUrl.lowercase()
            if (lowerUrl.contains(".m3u8") || lowerUrl.contains(".m3u") ||
                contentType.contains("mpegurl")
            ) {
                return@runCatching parseM3uPlaylist(finalUrl)
            }

            if (isDirectBinaryOrMedia(lowerUrl, contentType, contentDisposition)) {
                val fileName = resolveFileName(finalUrl, contentDisposition, contentType)
                val mime = contentType.substringBefore(';').ifBlank {
                    StorageManagerHelper.guessMimeType(fileName)
                }
                val kind = StorageManagerHelper.classifyMediaKind(fileName, mime)
                val ext = fileName.substringAfterLast('.', "bin")
                return@runCatching ExtractedMedia(
                    sourceUrl = finalUrl,
                    title = fileName,
                    siteName = host.ifBlank { "Direct Link" },
                    streams = listOf(
                        StreamOption(
                            id = "direct_best",
                            label = if (kind == MediaKind.VIDEO || kind == MediaKind.AUDIO || kind == MediaKind.IMAGE) {
                                "Original Quality (${ext.uppercase()})"
                            } else {
                                "Download File (${ext.uppercase()})"
                            },
                            qualityRank = 1000,
                            extension = ext,
                            mimeType = mime,
                            videoUrl = finalUrl,
                            userAgent = mobileUserAgent,
                            estimatedSizeBytes = contentLength,
                            mediaKind = kind
                        )
                    )
                )
            }

            // 4. Fetch HTML page and extract embedded social/HTML5 video, audio, photos, and docs
            val getReq = buildRequest(finalUrl, desktopUserAgent)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "en-US,en;q=0.9")
                .build()

            val html = client.newCall(getReq).execute().use { resp ->
                finalUrl = resp.request.url.toString()
                val ct = resp.header("Content-Type").orEmpty().lowercase()
                if (!ct.contains("text/html") && !ct.contains("application/xhtml") && !ct.contains("text/plain")) {
                    val fileName = resolveFileName(finalUrl, resp.header("Content-Disposition").orEmpty(), ct)
                    val kind = StorageManagerHelper.classifyMediaKind(fileName, ct)
                    val ext = fileName.substringAfterLast('.', "bin")
                    return@runCatching ExtractedMedia(
                        sourceUrl = finalUrl,
                        title = fileName,
                        siteName = host.ifBlank { "Direct Download" },
                        streams = listOf(
                            StreamOption(
                                id = "direct_fallback",
                                label = "Download (${ext.uppercase()})",
                                qualityRank = 1000,
                                extension = ext,
                                mimeType = ct.substringBefore(';').ifBlank { "application/octet-stream" },
                                videoUrl = finalUrl,
                                userAgent = desktopUserAgent,
                                estimatedSizeBytes = resp.header("Content-Length")?.toLongOrNull() ?: -1L,
                                mediaKind = kind
                            )
                        )
                    )
                }
                resp.body?.string().orEmpty()
            }

            val extracted = extractFromHtml(finalUrl, html)
            if (extracted.streams.isEmpty() && extracted.playlistEntries.isEmpty()) {
                throw IllegalStateException(
                    "No downloadable video, audio, or photo found on this page. Play the media in the Browser first."
                )
            }
            extracted
        }
    }

    fun parseYoutubeJsonFromPage(pageUrl: String, jsonText: String): ExtractedMedia? {
        val videoId = extractYouTubeVideoId(pageUrl) ?: "yt_video"
        val root = runCatching { JSONObject(jsonText) }.getOrNull() ?: return null
        val parsed = parseYoutubePlayerJson(pageUrl, videoId, root, mobileUserAgent, null)
        val verified = verifyMediaStreams(parsed)
        if (verified != null && verified.streams.isNotEmpty()) return verified
        return tryExtractYouTube(pageUrl)
    }

    private val decipherCache = java.util.concurrent.ConcurrentHashMap<String, Pair<Int, List<CipherOp>>>()

    private sealed interface CipherOp {
        data object Reverse : CipherOp
        data class Splice(val count: Int) : CipherOp
        data class Swap(val index: Int) : CipherOp
    }

    private data class YtClientProfile(
        val clientName: String,
        val clientVersion: String,
        val userAgent: String,
        val clientId: String,
        val extraFields: Map<String, Any> = emptyMap(),
        val useEmbedContext: Boolean = false
    )

    private fun tryExtractYouTube(url: String): ExtractedMedia? {
        val listId = Regex("[?&]list=([A-Za-z0-9_-]+)").find(url)?.groupValues?.get(1)
        val videoId = extractYouTubeVideoId(url)

        if (listId != null && (url.contains("/playlist") || videoId == null)) {
            val playlist = fetchYouTubePlaylist(url, listId)
            if (playlist != null && playlist.playlistEntries.isNotEmpty()) return playlist
        }

        if (videoId != null) {
            NewPipeYoutube.extract(client, url)?.let { return it }
            val videoMedia = fetchYouTubeVideoStreams(url, videoId)
            if (listId != null) {
                val pl = fetchYouTubePlaylist("https://www.youtube.com/playlist?list=$listId", listId)
                if (pl != null && pl.playlistEntries.isNotEmpty()) {
                    return videoMedia?.copy(
                        playlistEntries = pl.playlistEntries,
                        isPlaylist = true
                    ) ?: pl
                }
            }
            if (videoMedia != null) return videoMedia
        }
        return null
    }

    private val probeExecutor = Executors.newFixedThreadPool(6)

    private fun fetchYouTubeVideoStreams(pageUrl: String, videoId: String): ExtractedMedia? {
        var apiKey = ""
        var visitorData = ""
        var jsUrl = ""
        var savedWatchHtml: String? = null
        var savedWatchUa = mobileUserAgent

        val cookieHeader = collectYoutubeCookies()

        // 1. Fast metadata fetch (API key + visitorData + fallback HTML) without downloading base.js upfront
        runCatching {
            val reqB = Request.Builder()
                .url("https://m.youtube.com/watch?v=$videoId&bpctr=9999999999&has_verified=1")
                .header("User-Agent", mobileUserAgent)
                .header("Accept-Language", "en-US,en;q=0.9")
            if (cookieHeader.isNotBlank()) reqB.header("Cookie", cookieHeader)
            client.newCall(reqB.build()).execute().use { resp ->
                val html = resp.body?.string()
                if (!html.isNullOrBlank()) {
                    savedWatchHtml = html
                    apiKey = Regex("\"INNERTUBE_API_KEY\":\"([^\"]+)\"").find(html)?.groupValues?.get(1).orEmpty()
                    visitorData = Regex("\"VISITOR_DATA\":\"([^\"]+)\"").find(html)?.groupValues?.get(1).orEmpty()
                    jsUrl = Regex("\"jsUrl\":\"(/s/player/[^\"]+base\\.js)\"").find(html)?.groupValues?.get(1).orEmpty()
                }
            }
        }

        // 2. Prioritize UNTHROTTLED mobile Innertube clients first (fast full-speed MP4/M4A + HLS, no n-throttling!)
        val unthrottledMobileProfiles = listOf(
            YtClientProfile(
                clientName = "ANDROID_VR",
                clientVersion = "1.65.10",
                clientId = "28",
                userAgent = "com.google.android.apps.youtube.vr.oculus/1.65.10 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
                extraFields = mapOf(
                    "deviceMake" to "Oculus",
                    "deviceModel" to "Quest 3",
                    "osName" to "Android",
                    "osVersion" to "12L",
                    "androidSdkVersion" to 32
                )
            ),
            YtClientProfile(
                clientName = "IOS",
                clientVersion = "21.26.4",
                clientId = "5",
                userAgent = "com.google.ios.youtube/21.26.4 (iPhone16,2; U; CPU iOS 18_3_0 like Mac OS X;)",
                extraFields = mapOf(
                    "deviceMake" to "Apple",
                    "deviceModel" to "iPhone16,2",
                    "osName" to "iPhone",
                    "osVersion" to "18.3.0.22D63"
                )
            ),
            YtClientProfile(
                clientName = "ANDROID",
                clientVersion = "21.26.364",
                clientId = "3",
                userAgent = "com.google.android.youtube/21.26.364 (Linux; U; Android 14) gzip",
                extraFields = mapOf("androidSdkVersion" to 34)
            )
        )

        for (profile in unthrottledMobileProfiles) {
            val media = queryYoutubeInnerPlayer(
                pageUrl = pageUrl,
                videoId = videoId,
                profile = profile,
                apiKey = apiKey,
                visitorData = visitorData,
                sts = null,
                cookieHeader = cookieHeader,
                cipherOps = null
            )
            val verified = verifyMediaStreams(media)
            if (verified != null && verified.streams.isNotEmpty()) {
                return verified
            }
        }

        // 3. Fallback: decipher base.js only if mobile clients failed, then try embedded/TV/web clients
        var cipherBundle: Pair<Int, List<CipherOp>>? = if (jsUrl.isNotBlank()) fetchCipherBundle(jsUrl) else null
        if (cipherBundle == null) {
            runCatching {
                val reqB = Request.Builder()
                    .url("https://www.youtube.com/watch?v=$videoId&bpctr=9999999999&has_verified=1")
                    .header("User-Agent", desktopUserAgent)
                    .header("Accept-Language", "en-US,en;q=0.9")
                if (cookieHeader.isNotBlank()) reqB.header("Cookie", cookieHeader)
                client.newCall(reqB.build()).execute().use { resp ->
                    val desktopHtml = resp.body?.string()
                    if (!desktopHtml.isNullOrBlank()) {
                        if (savedWatchHtml.isNullOrBlank()) {
                            savedWatchHtml = desktopHtml
                            savedWatchUa = desktopUserAgent
                        }
                        if (apiKey.isBlank()) {
                            apiKey = Regex("\"INNERTUBE_API_KEY\":\"([^\"]+)\"").find(desktopHtml)?.groupValues?.get(1).orEmpty()
                        }
                        if (visitorData.isBlank()) {
                            visitorData = Regex("\"VISITOR_DATA\":\"([^\"]+)\"").find(desktopHtml)?.groupValues?.get(1).orEmpty()
                        }
                        val dJs = Regex("\"jsUrl\":\"(/s/player/[^\"]+base\\.js)\"").find(desktopHtml)?.groupValues?.get(1).orEmpty()
                        if (dJs.isNotBlank()) cipherBundle = fetchCipherBundle(dJs)
                    }
                }
            }
        }

        val sts = cipherBundle?.first
        val fallbackProfiles = listOf(
            YtClientProfile(
                clientName = "TVHTML5_SIMPLY_EMBEDDED_PLAYER",
                clientVersion = "2.0",
                clientId = "85",
                userAgent = "Mozilla/5.0 (ChromiumStylePlatform) Cobalt/Version",
                useEmbedContext = true
            ),
            YtClientProfile(
                clientName = "TVHTML5",
                clientVersion = "7.20250312.19.00",
                clientId = "7",
                userAgent = "Mozilla/5.0 (SMART-TV; LINUX; Tizen 7.0) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 TV Safari/537.36"
            ),
            YtClientProfile(
                clientName = "WEB_EMBEDDED_PLAYER",
                clientVersion = "1.20250312.01.00",
                clientId = "56",
                userAgent = desktopUserAgent,
                useEmbedContext = true
            ),
            YtClientProfile(
                clientName = "MWEB",
                clientVersion = "2.20250312.01.00",
                clientId = "2",
                userAgent = mobileUserAgent
            )
        )

        for (profile in fallbackProfiles) {
            val media = queryYoutubeInnerPlayer(
                pageUrl = pageUrl,
                videoId = videoId,
                profile = profile,
                apiKey = apiKey,
                visitorData = visitorData,
                sts = sts,
                cookieHeader = cookieHeader,
                cipherOps = cipherBundle?.second
            )
            val verified = verifyMediaStreams(media)
            if (verified != null && verified.streams.isNotEmpty()) {
                return verified
            }
        }

        // 4. Fallback: parse ytInitialPlayerResponse from saved watch HTML
        savedWatchHtml?.let { html ->
            for (marker in listOf("ytInitialPlayerResponse = ", "ytInitialPlayerResponse=", "var ytInitialPlayerResponse = ")) {
                val idx = html.indexOf(marker)
                if (idx >= 0) {
                    val jsonStart = html.indexOf('{', idx + marker.length)
                    if (jsonStart in 0..(idx + marker.length + 12)) {
                        val slice = extractBalancedJson(html, jsonStart)
                        if (slice != null) {
                            val jsonObj = runCatching { JSONObject(slice) }.getOrNull()
                            if (jsonObj != null) {
                                val parsed = parseYoutubePlayerJson(pageUrl, videoId, jsonObj, savedWatchUa, cipherBundle?.second)
                                val verified = verifyMediaStreams(parsed)
                                if (verified != null && verified.streams.isNotEmpty()) {
                                    return verified
                                }
                            }
                        }
                    }
                }
            }
        }

        // 5. Resilient Piped, Invidious (including local proxy bypass), & Cobalt fallbacks
        return fetchFromPipedOrInvidious(pageUrl, videoId)
    }

    private fun verifyMediaStreams(media: ExtractedMedia?): ExtractedMedia? {
        if (media == null || media.streams.isEmpty()) return null

        val candidateStreams = media.streams.filter {
            !it.videoUrl.contains("sabr=1", true) && !it.videoUrl.contains("ump=1", true)
        }
        if (candidateStreams.isEmpty()) return null

        val audioCandidates = candidateStreams.filter { it.mediaKind == MediaKind.AUDIO }.take(3)
        // Pick distinct video resolutions across adaptive & muxed streams so 4K failure doesn't drop 1080p/720p!
        val adaptiveVideos = candidateStreams.filter { it.mediaKind == MediaKind.VIDEO && it.requiresMerge }.take(8)
        val muxedVideos = candidateStreams.filter { it.mediaKind == MediaKind.VIDEO && !it.requiresMerge }.take(5)
        val otherCandidates = candidateStreams.filter { it.mediaKind != MediaKind.VIDEO && it.mediaKind != MediaKind.AUDIO }.take(3)

        // Probe all unique candidate URLs concurrently in ~1-2s total
        val urlsToProbe = linkedMapOf<String, String?>()
        audioCandidates.forEach { urlsToProbe.putIfAbsent(it.videoUrl, it.userAgent) }
        adaptiveVideos.forEach {
            urlsToProbe.putIfAbsent(it.videoUrl, it.userAgent)
            if (!it.audioUrl.isNullOrBlank()) urlsToProbe.putIfAbsent(it.audioUrl, it.userAgent)
        }
        muxedVideos.forEach { urlsToProbe.putIfAbsent(it.videoUrl, it.userAgent) }
        otherCandidates.forEach { urlsToProbe.putIfAbsent(it.videoUrl, it.userAgent) }

        val probeResults = java.util.concurrent.ConcurrentHashMap<String, Boolean>()
        val tasks = urlsToProbe.entries.map { (u, ua) ->
            Callable<Unit> {
                probeResults[u] = probeStreamDownloadable(u, ua)
            }
        }
        runCatching { probeExecutor.invokeAll(tasks, 6, TimeUnit.SECONDS) }

        val workingStreams = mutableListOf<StreamOption>()
        val workingAudio = audioCandidates.filter { probeResults[it.videoUrl] == true }
        val workingMp4Audio = workingAudio.firstOrNull { it.extension.equals("m4a", true) || it.mimeType.contains("mp4", true) }?.videoUrl
        val workingWebmAudio = workingAudio.firstOrNull { it.extension.equals("webm", true) || it.mimeType.contains("webm", true) }?.videoUrl

        for (v in adaptiveVideos) {
            if (probeResults[v.videoUrl] != true) continue
            val isWebmVideo = v.extension.equals("webm", true) || v.mimeType.contains("webm", true)
            val matchedFallbackAudio = if (isWebmVideo) workingWebmAudio else workingMp4Audio
            val aUrl = v.audioUrl
            val isPairedAudioWebm = !aUrl.isNullOrBlank() && (
                aUrl.contains("mime=audio%2Fwebm", true) ||
                    aUrl.contains("mime=audio/webm", true) ||
                    aUrl == workingWebmAudio
                )
            val hasValidPairedAudio = !aUrl.isNullOrBlank() && probeResults[aUrl] == true && (
                if (isWebmVideo) isPairedAudioWebm || workingWebmAudio == null
                else !isPairedAudioWebm
                )
            when {
                hasValidPairedAudio -> workingStreams.add(v)
                matchedFallbackAudio != null -> workingStreams.add(v.copy(audioUrl = matchedFallbackAudio, requiresMerge = true))
            }
        }

        for (m in muxedVideos) {
            if (probeResults[m.videoUrl] == true) {
                workingStreams.add(m)
            }
        }

        workingStreams.addAll(workingAudio)

        otherCandidates.forEach { other ->
            if (probeResults[other.videoUrl] == true) {
                workingStreams.add(other)
            }
        }

        if (workingStreams.isEmpty()) return null
        return media.copy(streams = workingStreams.sortedByDescending { it.qualityRank })
    }

    private fun probeStreamDownloadable(url: String, userAgent: String?): Boolean {
        if (!url.startsWith("http")) return false
        if (url.contains("sabr=1", true) || url.contains("ump=1", true)) return false
        val ua = userAgent ?: desktopUserAgent
        val probeClient = client.newBuilder()
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(3, TimeUnit.SECONDS)
            .build()

        fun executeProbe(useYoutubeHeaders: Boolean): Boolean {
            val reqB = Request.Builder()
                .url(url)
                .header("User-Agent", if (useYoutubeHeaders) desktopUserAgent else ua)
                .header("Accept", "*/*")
            if (!url.contains(".m3u8", true) && !url.contains("manifest.googlevideo.com", true)) {
                reqB.header("Range", if (url.contains("googlevideo.com", true)) "bytes=1500000-1500511" else "bytes=0-511")
            }
            if (useYoutubeHeaders) {
                reqB.header("Origin", "https://www.youtube.com")
                reqB.header("Referer", "https://www.youtube.com/")
            }
            return runCatching {
                probeClient.newCall(reqB.build()).execute().use { resp ->
                    val ct = resp.header("Content-Type").orEmpty().lowercase()
                    if (resp.code == 416 && url.contains("googlevideo.com", true)) return@use true
                    if (!(resp.isSuccessful || resp.code == 206) || ct.contains("text/html")) {
                        return@use false
                    }
                    val firstByte = resp.body?.byteStream()?.use { it.read() } ?: -1
                    firstByte >= 0
                }
            }.getOrDefault(false)
        }

        if (executeProbe(useYoutubeHeaders = false)) return true
        if (url.contains("googlevideo.com", true)) {
            return executeProbe(useYoutubeHeaders = true)
        }
        return false
    }

    private fun collectYoutubeCookies(): String {
        val cm = runCatching { CookieManager.getInstance() }.getOrNull() ?: return ""
        val c1 = runCatching { cm.getCookie("https://www.youtube.com") }.getOrNull().orEmpty()
        val c2 = runCatching { cm.getCookie("https://m.youtube.com") }.getOrNull().orEmpty()
        return when {
            c2.isNotBlank() && c1.isNotBlank() -> "$c2; $c1"
            c2.isNotBlank() -> c2
            else -> c1
        }
    }

    private fun fetchCipherBundle(jsPath: String): Pair<Int, List<CipherOp>>? {
        decipherCache[jsPath]?.let { return it }
        val fullUrl = if (jsPath.startsWith("http")) jsPath else "https://www.youtube.com$jsPath"
        val js = runCatching {
            client.newCall(Request.Builder().url(fullUrl).header("User-Agent", desktopUserAgent).build())
                .execute().use { it.body?.string() }
        }.getOrNull() ?: return null

        val sts = Regex("signatureTimestamp\\s*:\\s*(\\d+)").find(js)?.groupValues?.get(1)?.toIntOrNull() ?: 20073
        val ops = parseCipherOpsFromBaseJs(js)
        val result = sts to ops
        if (ops.isNotEmpty()) decipherCache[jsPath] = result
        return result
    }

    private fun parseCipherOpsFromBaseJs(js: String): List<CipherOp> {
        val fnBody = Regex("=function\\(a\\)\\{a=a\\.split\\(\"\"\\);([\\s\\S]{10,400}?)return a\\.join\\(\"\"\\)\\}")
            .find(js)?.groupValues?.get(1) ?: return emptyList()

        val objMatch = Regex("([A-Za-z0-9_\$]{2,})\\.[A-Za-z0-9_\$]{2,}\\(a,\\d+\\)").find(fnBody)
            ?: return emptyList()
        val objName = Regex.escape(objMatch.groupValues[1])
        val objBody = Regex("var $objName=\\{([\\s\\S]{10,450}?)\\};").find(js)?.groupValues?.get(1)
            ?: return emptyList()

        val opTypes = mutableMapOf<String, String>()
        Regex("([A-Za-z0-9_\$]+):function\\([^)]*\\)\\{([^}]+)\\}").findAll(objBody).forEach { m ->
            val method = m.groupValues[1]
            val body = m.groupValues[2]
            opTypes[method] = when {
                body.contains("reverse") -> "reverse"
                body.contains("splice") -> "splice"
                else -> "swap"
            }
        }

        val ops = mutableListOf<CipherOp>()
        fnBody.split(';').forEach { stmt ->
            val m = Regex("$objName\\.([A-Za-z0-9_\$]+)\\(a,(\\d+)\\)").find(stmt)
            if (m != null) {
                val method = m.groupValues[1]
                val arg = m.groupValues[2].toIntOrNull() ?: 0
                when (opTypes[method]) {
                    "reverse" -> ops.add(CipherOp.Reverse)
                    "splice" -> ops.add(CipherOp.Splice(arg))
                    "swap" -> ops.add(CipherOp.Swap(arg))
                }
            }
        }
        return ops
    }

    private fun applyCipherOps(sig: String, ops: List<CipherOp>): String {
        val chars = sig.toMutableList()
        for (op in ops) {
            when (op) {
                CipherOp.Reverse -> chars.reverse()
                is CipherOp.Splice -> {
                    val count = op.count.coerceAtMost(chars.size)
                    repeat(count) { if (chars.isNotEmpty()) chars.removeAt(0) }
                }
                is CipherOp.Swap -> {
                    if (chars.isNotEmpty()) {
                        val idx = op.index % chars.size
                        val tmp = chars[0]
                        chars[0] = chars[idx]
                        chars[idx] = tmp
                    }
                }
            }
        }
        return chars.joinToString("")
    }

    private fun resolveFormatUrl(f: JSONObject, cipherOps: List<CipherOp>?): String {
        val direct = f.optString("url")
        if (direct.startsWith("http")) return direct
        val cipherStr = f.optString("signatureCipher").ifBlank { f.optString("cipher") }
        if (cipherStr.isBlank() || cipherOps.isNullOrEmpty()) return ""

        val params = cipherStr.split('&').mapNotNull { part ->
            val eq = part.indexOf('=')
            if (eq > 0) {
                val k = part.substring(0, eq)
                val v = runCatching { URLDecoder.decode(part.substring(eq + 1), "UTF-8") }.getOrDefault(part.substring(eq + 1))
                k to v
            } else null
        }.toMap()

        val rawUrl = params["url"] ?: return ""
        val s = params["s"] ?: return rawUrl
        val sp = params["sp"] ?: "signature"
        val decodedSig = applyCipherOps(s, cipherOps)
        val sep = if (rawUrl.contains('?')) '&' else '?'
        return "$rawUrl$sep$sp=${java.net.URLEncoder.encode(decodedSig, "UTF-8")}"
    }

    private fun queryYoutubeInnerPlayer(
        pageUrl: String,
        videoId: String,
        profile: YtClientProfile,
        apiKey: String,
        visitorData: String,
        sts: Int?,
        cookieHeader: String,
        cipherOps: List<CipherOp>?
    ): ExtractedMedia? {
        val clientObj = JSONObject().apply {
            put("clientName", profile.clientName)
            put("clientVersion", profile.clientVersion)
            put("hl", "en")
            put("gl", "US")
            if (visitorData.isNotBlank()) put("visitorData", visitorData)
            profile.extraFields.forEach { (k, v) -> put(k, v) }
        }
        val payload = JSONObject().apply {
            put("videoId", videoId)
            put("contentCheckOk", true)
            put("racyCheckOk", true)
            put("context", JSONObject().apply {
                put("client", clientObj)
                if (profile.useEmbedContext) {
                    put("thirdParty", JSONObject().apply {
                        put("embedUrl", "https://www.youtube.com/")
                    })
                }
            })
            if (sts != null) {
                put("playbackContext", JSONObject().apply {
                    put("contentPlaybackContext", JSONObject().apply {
                        put("signatureTimestamp", sts)
                        put("html5Preference", "HTML5_PREF_WANTS")
                    })
                })
            }
        }

        val endpoint = if (apiKey.isNotBlank()) {
            "https://www.youtube.com/youtubei/v1/player?key=$apiKey&prettyPrint=false"
        } else {
            "https://www.youtube.com/youtubei/v1/player?prettyPrint=false"
        }

        val reqBuilder = Request.Builder()
            .url(endpoint)
            .header("Content-Type", "application/json")
            .header("User-Agent", profile.userAgent)
            .header("X-YouTube-Client-Name", profile.clientId)
            .header("X-YouTube-Client-Version", profile.clientVersion)

        val isWebLikeClient = profile.clientName in setOf(
            "MWEB", "WEB_EMBEDDED_PLAYER", "TVHTML5", "TVHTML5_SIMPLY_EMBEDDED_PLAYER"
        )
        if (isWebLikeClient) {
            reqBuilder.header("Origin", "https://www.youtube.com")
        }
        if (visitorData.isNotBlank()) {
            reqBuilder.header("X-Goog-Visitor-Id", visitorData)
        }
        if (cookieHeader.isNotBlank() && profile.clientName in setOf("MWEB", "WEB_EMBEDDED_PLAYER", "TVHTML5_SIMPLY_EMBEDDED_PLAYER")) {
            reqBuilder.header("Cookie", cookieHeader)
        }

        val req = reqBuilder
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()

        val jsonText = runCatching {
            client.newCall(req).execute().use { it.body?.string() }
        }.getOrNull() ?: return null

        val root = runCatching { JSONObject(jsonText) }.getOrNull() ?: return null
        return parseYoutubePlayerJson(pageUrl, videoId, root, profile.userAgent, cipherOps)
    }

    private fun parseYoutubePlayerJson(
        pageUrl: String,
        videoId: String,
        root: JSONObject,
        clientUserAgent: String,
        cipherOps: List<CipherOp>?
    ): ExtractedMedia? {
        val details = root.optJSONObject("videoDetails")
        val title = details?.optString("title").orEmpty().ifBlank { "YouTube_$videoId" }
        val duration = details?.optString("lengthSeconds")?.toLongOrNull() ?: 0L
        val thumbs = details?.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
        val thumbUrl = if (thumbs != null && thumbs.length() > 0) {
            thumbs.optJSONObject(thumbs.length() - 1)?.optString("url")
        } else {
            "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
        }

        val streamingData = root.optJSONObject("streamingData") ?: return null
        val adaptiveFormats = streamingData.optJSONArray("adaptiveFormats") ?: JSONArray()
        val formats = streamingData.optJSONArray("formats") ?: JSONArray()
        val hlsManifestUrl = streamingData.optString("hlsManifestUrl")

        var bestMp4AudioUrl: String? = null
        var bestMp4AudioBr = -1L
        var bestMp4AudioSize = -1L
        var bestWebmAudioUrl: String? = null
        var bestWebmAudioBr = -1L
        var bestWebmAudioSize = -1L

        val audioOptions = mutableListOf<StreamOption>()
        for (i in 0 until adaptiveFormats.length()) {
            val f = adaptiveFormats.optJSONObject(i) ?: continue
            val u = resolveFormatUrl(f, cipherOps)
            if (u.isBlank()) continue
            val mime = f.optString("mimeType")
            val bitrate = f.optLong("bitrate", 0L)
            val size = f.optString("contentLength").toLongOrNull() ?: -1L
            if (mime.startsWith("audio/")) {
                val isM4a = mime.contains("mp4", true)
                val ext = if (isM4a) "m4a" else "webm"
                audioOptions.add(
                    StreamOption(
                        id = "yt_audio_${f.optInt("itag", i)}",
                        label = "Audio Only • ${bitrate / 1000} kbps (${ext.uppercase()})",
                        qualityRank = (bitrate / 1000).toInt() + if (isM4a) 10 else 0,
                        extension = ext,
                        mimeType = if (isM4a) "audio/mp4" else "audio/webm",
                        videoUrl = u,
                        userAgent = clientUserAgent,
                        estimatedSizeBytes = size,
                        mediaKind = MediaKind.AUDIO
                    )
                )
                if (isM4a && bitrate > bestMp4AudioBr) {
                    bestMp4AudioBr = bitrate
                    bestMp4AudioUrl = u
                    bestMp4AudioSize = size
                } else if (!isM4a && bitrate > bestWebmAudioBr) {
                    bestWebmAudioBr = bitrate
                    bestWebmAudioUrl = u
                    bestWebmAudioSize = size
                }
            }
        }

        val options = mutableListOf<StreamOption>()
        val seenHeights = HashSet<String>()
        for (i in 0 until adaptiveFormats.length()) {
            val f = adaptiveFormats.optJSONObject(i) ?: continue
            val u = resolveFormatUrl(f, cipherOps)
            if (u.isBlank()) continue
            val mime = f.optString("mimeType")
            if (!mime.startsWith("video/")) continue
            val height = f.optInt("height", 0)
            val fps = f.optInt("fps", 30)
            val qualityLabel = f.optString("qualityLabel").ifBlank { "${height}p" }
            val isMp4 = mime.contains("mp4", true)
            val isAvc1 = mime.contains("avc1", true)
            val isAv1 = mime.contains("av01", true)
            // Never let AV1 block H.264 (avc1) which merges reliably on all Android devices
            if (isAv1) continue
            val pairedAudioUrl = if (isMp4) bestMp4AudioUrl else bestWebmAudioUrl
            val pairedAudioSize = if (isMp4) bestMp4AudioSize else bestWebmAudioSize
            if (pairedAudioUrl == null) continue
            val codecTag = if (isAvc1) "avc1" else if (isMp4) "mp4" else "webm"
            val key = "${qualityLabel}_$codecTag"
            if (!seenHeights.add(key)) continue
            val vSize = f.optString("contentLength").toLongOrNull() ?: -1L
            val estTotal = if (vSize > 0 && pairedAudioSize > 0) vSize + pairedAudioSize else -1L
            val ext = if (isMp4) "mp4" else "webm"

            options.add(
                StreamOption(
                    id = "yt_merged_${f.optInt("itag", i)}",
                    label = "$qualityLabel${if (fps > 30) " ${fps}fps" else ""} HD • Merged (${ext.uppercase()})",
                    qualityRank = height * 10 + (if (isAvc1) 8 else if (isMp4) 4 else 0) + (if (fps > 30) 2 else 0),
                    extension = ext,
                    mimeType = if (isMp4) "video/mp4" else "video/webm",
                    videoUrl = u,
                    audioUrl = pairedAudioUrl,
                    userAgent = clientUserAgent,
                    requiresMerge = true,
                    estimatedSizeBytes = estTotal,
                    mediaKind = MediaKind.VIDEO
                )
            )
        }

        for (i in 0 until formats.length()) {
            val f = formats.optJSONObject(i) ?: continue
            val u = resolveFormatUrl(f, cipherOps)
            if (u.isBlank()) continue
            val height = f.optInt("height", 360)
            val qualityLabel = f.optString("qualityLabel").ifBlank { "${height}p" }
            options.add(
                StreamOption(
                    id = "yt_muxed_${f.optInt("itag", i)}",
                    label = "$qualityLabel • Direct MP4",
                    qualityRank = height * 10 - 1,
                    extension = "mp4",
                    mimeType = "video/mp4",
                    videoUrl = u,
                    userAgent = clientUserAgent,
                    requiresMerge = false,
                    estimatedSizeBytes = f.optString("contentLength").toLongOrNull() ?: -1L,
                    mediaKind = MediaKind.VIDEO
                )
            )
        }

        if (hlsManifestUrl.startsWith("http")) {
            options.add(
                StreamOption(
                    id = "yt_hls_master",
                    label = "Auto HD • HLS Stream (MP4)",
                    qualityRank = 1080,
                    extension = "mp4",
                    mimeType = "video/mp4",
                    videoUrl = hlsManifestUrl,
                    userAgent = clientUserAgent,
                    mediaKind = MediaKind.VIDEO
                )
            )
        }

        options.addAll(audioOptions.sortedByDescending { it.qualityRank }.take(2))
        val sorted = options.sortedByDescending { it.qualityRank }
        if (sorted.isEmpty()) return null

        return ExtractedMedia(
            sourceUrl = pageUrl,
            title = title,
            siteName = "YouTube",
            thumbnailUrl = thumbUrl,
            durationSeconds = duration,
            streams = sorted
        )
    }

    private fun fetchFromPipedOrInvidious(pageUrl: String, videoId: String): ExtractedMedia? {
        val fastClient = client.newBuilder()
            .connectTimeout(5, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(6, java.util.concurrent.TimeUnit.SECONDS)
            .build()

        // Try Piped API mirrors first
        val pipedHosts = listOf(
            "https://pipedapi.kavin.rocks",
            "https://pipedapi.adminforge.de",
            "https://pipedapi.ducks.party",
            "https://api.piped.private.coffee"
        )
        for (host in pipedHosts) {
            val json = runCatching {
                fastClient.newCall(
                    Request.Builder().url("$host/streams/$videoId")
                        .header("User-Agent", desktopUserAgent).build()
                ).execute().use { if (it.isSuccessful) it.body?.string() else null }
            }.getOrNull() ?: continue

            val root = runCatching { JSONObject(json) }.getOrNull() ?: continue
            val title = root.optString("title").ifBlank { "YouTube_$videoId" }
            val duration = root.optLong("duration", 0L)
            val thumb = root.optString("thumbnailUrl").ifBlank { "https://i.ytimg.com/vi/$videoId/hqdefault.jpg" }
            val audioStreams = root.optJSONArray("audioStreams") ?: JSONArray()
            val videoStreams = root.optJSONArray("videoStreams") ?: JSONArray()

            var bestMp4Audio: String? = null
            var bestMp4AudioSize = -1L
            var bestMp4Br = -1L
            var bestWebmAudio: String? = null
            var bestWebmAudioSize = -1L
            var bestWebmBr = -1L
            val options = mutableListOf<StreamOption>()
            for (i in 0 until audioStreams.length()) {
                val a = audioStreams.optJSONObject(i) ?: continue
                val u = a.optString("url")
                if (!u.startsWith("http")) continue
                val br = a.optLong("bitrate", 0L)
                val fmt = a.optString("mimeType", "audio/mp4")
                val isM4a = fmt.contains("mp4", true) || fmt.contains("m4a", true)
                val ext = if (isM4a) "m4a" else "webm"
                val sz = a.optLong("contentLength", -1L)
                options.add(
                    StreamOption(
                        id = "piped_a_$i",
                        label = "Audio • ${br / 1000} kbps (${ext.uppercase()})",
                        qualityRank = (br / 1000).toInt() + if (isM4a) 10 else 0,
                        extension = ext,
                        mimeType = if (isM4a) "audio/mp4" else "audio/webm",
                        videoUrl = u,
                        userAgent = desktopUserAgent,
                        estimatedSizeBytes = sz,
                        mediaKind = MediaKind.AUDIO
                    )
                )
                if (isM4a && br > bestMp4Br) {
                    bestMp4Br = br
                    bestMp4Audio = u
                    bestMp4AudioSize = sz
                } else if (!isM4a && br > bestWebmBr) {
                    bestWebmBr = br
                    bestWebmAudio = u
                    bestWebmAudioSize = sz
                }
            }

            val seenQ = HashSet<String>()
            for (i in 0 until videoStreams.length()) {
                val v = videoStreams.optJSONObject(i) ?: continue
                val u = v.optString("url")
                if (!u.startsWith("http")) continue
                val quality = v.optString("quality").ifBlank { "${v.optInt("height", 720)}p" }
                val h = Regex("(\\d+)").find(quality)?.groupValues?.get(1)?.toIntOrNull() ?: 720
                val videoOnly = v.optBoolean("videoOnly", true)
                val mime = v.optString("mimeType", "video/mp4")
                if (mime.contains("av01", true)) continue
                val isMp4 = mime.contains("mp4", true)
                val pairedAudio = if (videoOnly) (if (isMp4) bestMp4Audio else bestWebmAudio) else null
                val pairedAudioSize = if (videoOnly) (if (isMp4) bestMp4AudioSize else bestWebmAudioSize) else -1L
                if (videoOnly && pairedAudio == null) continue
                if (!seenQ.add("${quality}_${videoOnly}_$isMp4")) continue
                val vSz = v.optLong("contentLength", -1L)
                val est = if (videoOnly && vSz > 0 && pairedAudioSize > 0) vSz + pairedAudioSize else vSz
                options.add(
                    StreamOption(
                        id = "piped_v_$i",
                        label = "$quality ${if (videoOnly) "HD • Merged" else "• Direct"} (${if (isMp4) "MP4" else "WEBM"})",
                        qualityRank = h * 10 + (if (isMp4) 5 else 0),
                        extension = if (isMp4) "mp4" else "webm",
                        mimeType = if (isMp4) "video/mp4" else "video/webm",
                        videoUrl = u,
                        audioUrl = pairedAudio,
                        userAgent = desktopUserAgent,
                        requiresMerge = videoOnly && pairedAudio != null,
                        estimatedSizeBytes = est,
                        mediaKind = MediaKind.VIDEO
                    )
                )
            }

            if (options.isNotEmpty()) {
                val candidate = ExtractedMedia(
                    sourceUrl = pageUrl,
                    title = title,
                    siteName = "YouTube",
                    thumbnailUrl = thumb,
                    durationSeconds = duration,
                    streams = options.sortedByDescending { it.qualityRank }
                )
                val verified = verifyMediaStreams(candidate)
                if (verified != null) return verified
            }
        }

        // Try Invidious public API mirrors (trying normal & local=true proxy streams)
        val invidiousHosts = listOf(
            "https://inv.nadeko.net",
            "https://invidious.nerdvpn.de",
            "https://yt.artemislena.eu",
            "https://invidious.privacyredirect.com"
        )
        for (host in invidiousHosts) {
            for (localFlag in listOf("", "?local=true")) {
                val json = runCatching {
                    fastClient.newCall(
                        Request.Builder().url("$host/api/v1/videos/$videoId$localFlag")
                            .header("User-Agent", desktopUserAgent).build()
                    ).execute().use { if (it.isSuccessful) it.body?.string() else null }
                }.getOrNull() ?: continue

                val root = runCatching { JSONObject(json) }.getOrNull() ?: continue
                val title = root.optString("title").ifBlank { "YouTube_$videoId" }
                val duration = root.optLong("lengthSeconds", 0L)
                val thumb = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
                val options = mutableListOf<StreamOption>()

                val adaptive = root.optJSONArray("adaptiveFormats") ?: JSONArray()
                var bestMp4Audio: String? = null
                var bestMp4Br = -1L
                var bestWebmAudio: String? = null
                var bestWebmBr = -1L
                for (i in 0 until adaptive.length()) {
                    val f = adaptive.optJSONObject(i) ?: continue
                    val type = f.optString("type")
                    val rawU = f.optString("url")
                    if (rawU.isBlank()) continue
                    val u = if (rawU.startsWith("/")) "$host$rawU" else rawU
                    if (!u.startsWith("http")) continue
                    val br = f.optString("bitrate").toLongOrNull() ?: 0L
                    if (type.startsWith("audio/")) {
                        val isM4a = type.contains("mp4", true)
                        val ext = if (isM4a) "m4a" else "webm"
                        options.add(
                            StreamOption(
                                id = "inv_a_$i",
                                label = "Audio • ${br / 1000} kbps (${ext.uppercase()})",
                                qualityRank = (br / 1000).toInt() + if (isM4a) 10 else 0,
                                extension = ext,
                                mimeType = if (isM4a) "audio/mp4" else "audio/webm",
                                videoUrl = u,
                                userAgent = desktopUserAgent,
                                mediaKind = MediaKind.AUDIO
                            )
                        )
                        if (isM4a && br > bestMp4Br) {
                            bestMp4Br = br
                            bestMp4Audio = u
                        } else if (!isM4a && br > bestWebmBr) {
                            bestWebmBr = br
                            bestWebmAudio = u
                        }
                    }
                }
                for (i in 0 until adaptive.length()) {
                    val f = adaptive.optJSONObject(i) ?: continue
                    val type = f.optString("type")
                    val rawU = f.optString("url")
                    if (rawU.isBlank() || !type.startsWith("video/") || type.contains("av01", true)) continue
                    val u = if (rawU.startsWith("/")) "$host$rawU" else rawU
                    if (!u.startsWith("http")) continue
                    val q = f.optString("qualityLabel").ifBlank { "720p" }
                    val h = Regex("(\\d+)").find(q)?.groupValues?.get(1)?.toIntOrNull() ?: 720
                    val isMp4 = type.contains("mp4", true)
                    val pairedAudio = if (isMp4) bestMp4Audio else bestWebmAudio
                    if (pairedAudio == null) continue
                    options.add(
                        StreamOption(
                            id = "inv_v_$i",
                            label = "$q HD • Merged (${if (isMp4) "MP4" else "WEBM"})",
                            qualityRank = h * 10 + if (isMp4) 4 else 0,
                            extension = if (isMp4) "mp4" else "webm",
                            mimeType = if (isMp4) "video/mp4" else "video/webm",
                            videoUrl = u,
                            audioUrl = pairedAudio,
                            userAgent = desktopUserAgent,
                            requiresMerge = true,
                            mediaKind = MediaKind.VIDEO
                        )
                    )
                }
                val fmtStreams = root.optJSONArray("formatStreams") ?: JSONArray()
                for (i in 0 until fmtStreams.length()) {
                    val f = fmtStreams.optJSONObject(i) ?: continue
                    val rawU = f.optString("url")
                    if (rawU.isBlank()) continue
                    val u = if (rawU.startsWith("/")) "$host$rawU" else rawU
                    if (!u.startsWith("http")) continue
                    val q = f.optString("qualityLabel").ifBlank { "360p" }
                    val h = Regex("(\\d+)").find(q)?.groupValues?.get(1)?.toIntOrNull() ?: 360
                    options.add(
                        StreamOption(
                            id = "inv_m_$i",
                            label = "$q • Direct MP4",
                            qualityRank = h * 10 - 1,
                            extension = "mp4",
                            mimeType = "video/mp4",
                            videoUrl = u,
                            userAgent = desktopUserAgent,
                            mediaKind = MediaKind.VIDEO
                        )
                    )
                }

                if (options.isNotEmpty()) {
                    val verified = verifyMediaStreams(
                        ExtractedMedia(
                            sourceUrl = pageUrl,
                            title = title,
                            siteName = "YouTube",
                            thumbnailUrl = thumb,
                            durationSeconds = duration,
                            streams = options.sortedByDescending { it.qualityRank }
                        )
                    )
                    if (verified != null) return verified
                }
            }
        }

        // Direct Invidious local-proxy MP4 streams (works even when JSON API is disabled)
        for (host in invidiousHosts.take(2)) {
            for (itag in listOf(22, 18)) {
                val proxyUrl = "$host/latest_version?id=$videoId&itag=$itag&local=true"
                if (probeStreamDownloadable(proxyUrl, desktopUserAgent)) {
                    val label = if (itag == 22) "720p HD • Direct MP4" else "360p • Direct MP4"
                    val rank = if (itag == 22) 7200 else 3600
                    return ExtractedMedia(
                        sourceUrl = pageUrl,
                        title = "YouTube_$videoId",
                        siteName = "YouTube",
                        thumbnailUrl = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg",
                        streams = listOf(
                            StreamOption(
                                id = "inv_proxy_$itag",
                                label = label,
                                qualityRank = rank,
                                extension = "mp4",
                                mimeType = "video/mp4",
                                videoUrl = proxyUrl,
                                userAgent = desktopUserAgent,
                                mediaKind = MediaKind.VIDEO
                            )
                        )
                    )
                }
            }
        }

        // Last resort: Cobalt public API mirrors (video + audio)
        val cobaltApis = listOf(
            "https://cobalt-api.kwiatekmiki.com/",
            "https://cobalt.canine.tools/",
            "https://c.blahaj.land/",
            "https://api.cobalt.tools/"
        )
        for (cobaltApi in cobaltApis) {
            val cobaltVideoPayload = JSONObject().apply {
                put("url", pageUrl)
                put("videoQuality", "1080")
                put("filenameStyle", "basic")
            }.toString()
            val respJson = runCatching {
                fastClient.newCall(
                    Request.Builder()
                        .url(cobaltApi)
                        .header("Accept", "application/json")
                        .header("Content-Type", "application/json")
                        .header("User-Agent", desktopUserAgent)
                        .post(cobaltVideoPayload.toRequestBody("application/json".toMediaType()))
                        .build()
                ).execute().use { if (it.isSuccessful) it.body?.string() else null }
            }.getOrNull() ?: continue

            val obj = runCatching { JSONObject(respJson) }.getOrNull() ?: continue
            val directUrl = obj.optString("url")
            if (directUrl.startsWith("http") && probeStreamDownloadable(directUrl, desktopUserAgent)) {
                val streams = mutableListOf(
                    StreamOption(
                        id = "cobalt_hd",
                        label = "1080p HD • Direct MP4",
                        qualityRank = 10800,
                        extension = "mp4",
                        mimeType = "video/mp4",
                        videoUrl = directUrl,
                        userAgent = desktopUserAgent,
                        mediaKind = MediaKind.VIDEO
                    )
                )
                // Also try audio-only option from same mirror
                val cobaltAudioPayload = JSONObject().apply {
                    put("url", pageUrl)
                    put("downloadMode", "audio")
                    put("audioFormat", "m4a")
                    put("filenameStyle", "basic")
                }.toString()
                val audioUrl = runCatching {
                    fastClient.newCall(
                        Request.Builder()
                            .url(cobaltApi)
                            .header("Accept", "application/json")
                            .header("Content-Type", "application/json")
                            .header("User-Agent", desktopUserAgent)
                            .post(cobaltAudioPayload.toRequestBody("application/json".toMediaType()))
                            .build()
                    ).execute().use {
                        if (it.isSuccessful) JSONObject(it.body?.string().orEmpty()).optString("url") else ""
                    }
                }.getOrNull().orEmpty()
                if (audioUrl.startsWith("http") && probeStreamDownloadable(audioUrl, desktopUserAgent)) {
                    streams.add(
                        StreamOption(
                            id = "cobalt_audio",
                            label = "Best Audio Only (M4A)",
                            qualityRank = 320,
                            extension = "m4a",
                            mimeType = "audio/mp4",
                            videoUrl = audioUrl,
                            userAgent = desktopUserAgent,
                            mediaKind = MediaKind.AUDIO
                        )
                    )
                }
                return ExtractedMedia(
                    sourceUrl = pageUrl,
                    title = obj.optString("filename").substringBeforeLast('.').ifBlank { "YouTube_$videoId" },
                    siteName = "YouTube",
                    thumbnailUrl = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg",
                    streams = streams
                )
            }
        }
        return null
    }

    private fun fetchYouTubePlaylist(url: String, listId: String): ExtractedMedia? {
        val req = buildRequest("https://www.youtube.com/playlist?list=$listId", desktopUserAgent)
            .header("Accept-Language", "en-US,en;q=0.9")
            .build()

        val html = runCatching {
            client.newCall(req).execute().use { it.body?.string() }
        }.getOrNull() ?: return null

        val title = Regex("<meta\\s+property=\"og:title\"\\s+content=\"([^\"]+)\"")
            .find(html)?.groupValues?.get(1)?.decodeHtml() ?: "YouTube Playlist"

        val entries = mutableListOf<PlaylistEntry>()
        val seenIds = HashSet<String>()
        val rendererRegex = Regex(
            "\"(?:playlistVideoRenderer|playlistPanelVideoRenderer)\":\\{.*?\"videoId\":\"([A-Za-z0-9_-]{11})\".*?\"title\":\\{(?:\"simpleText\":\"((?:\\\\\"|[^\"])+)\"|\"runs\":\\[\\{\"text\":\"((?:\\\\\"|[^\"])+)\")",
            RegexOption.DOT_MATCHES_ALL
        )
        var idx = 1
        for (match in rendererRegex.findAll(html)) {
            val vid = match.groupValues[1]
            if (!seenIds.add(vid)) continue
            val rawTitle = match.groupValues[2].ifBlank { match.groupValues[3] }
            val vTitle = rawTitle.replace("\\\"", "\"").decodeHtml()
            entries.add(
                PlaylistEntry(
                    id = vid,
                    index = idx++,
                    title = vTitle,
                    pageUrl = "https://www.youtube.com/watch?v=$vid",
                    thumbnailUrl = "https://i.ytimg.com/vi/$vid/hqdefault.jpg",
                    selected = true
                )
            )
            if (entries.size >= 80) break
        }

        if (entries.isEmpty()) return null
        return ExtractedMedia(
            sourceUrl = url,
            title = title,
            siteName = "YouTube Playlist",
            thumbnailUrl = entries.firstOrNull()?.thumbnailUrl,
            playlistEntries = entries,
            isPlaylist = true
        )
    }

    private fun tryExtractVimeo(url: String): ExtractedMedia? {
        val vid = Regex("vimeo\\.com/(?:video/|channels/[^/]+/)?(\\d+)").find(url)?.groupValues?.get(1)
            ?: return null
        val cfgReq = buildRequest("https://player.vimeo.com/video/$vid/config", desktopUserAgent).build()
        val jsonText = runCatching {
            client.newCall(cfgReq).execute().use { it.body?.string() }
        }.getOrNull() ?: return null

        val root = runCatching { JSONObject(jsonText) }.getOrNull() ?: return null
        val title = root.optJSONObject("video")?.optString("title").orEmpty().ifBlank { "Vimeo_$vid" }
        val duration = root.optJSONObject("video")?.optLong("duration") ?: 0L
        val thumbs = root.optJSONObject("video")?.optJSONObject("thumbs")
        val thumbUrl = thumbs?.optString("base")
        val progressive = root.optJSONObject("request")?.optJSONObject("files")?.optJSONArray("progressive")
            ?: return null

        val streams = mutableListOf<StreamOption>()
        for (i in 0 until progressive.length()) {
            val f = progressive.optJSONObject(i) ?: continue
            val u = f.optString("url")
            if (u.isBlank()) continue
            val q = f.optString("quality").ifBlank { "${f.optInt("height", 720)}p" }
            val h = f.optInt("height", 720)
            streams.add(
                StreamOption(
                    id = "vimeo_$i",
                    label = "$q • MP4",
                    qualityRank = h * 10,
                    extension = "mp4",
                    mimeType = "video/mp4",
                    videoUrl = u,
                    userAgent = desktopUserAgent,
                    mediaKind = MediaKind.VIDEO
                )
            )
        }
        return if (streams.isNotEmpty()) {
            ExtractedMedia(
                sourceUrl = url,
                title = title,
                siteName = "Vimeo",
                thumbnailUrl = thumbUrl,
                durationSeconds = duration,
                streams = streams.sortedByDescending { it.qualityRank }
            )
        } else null
    }

    private fun parseM3uPlaylist(url: String): ExtractedMedia {
        val text = client.newCall(buildRequest(url, mobileUserAgent).build())
            .execute().use { it.body?.string().orEmpty() }

        val baseUri = URI(url)
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val streams = mutableListOf<StreamOption>()
        val entries = mutableListOf<PlaylistEntry>()

        for (i in lines.indices) {
            val line = lines[i]
            if (line.startsWith("#EXT-X-STREAM-INF")) {
                val nextUrl = lines.getOrNull(i + 1)?.takeIf { !it.startsWith("#") } ?: continue
                val absUrl = runCatching { baseUri.resolve(nextUrl).toString() }.getOrDefault(nextUrl)
                val res = Regex("RESOLUTION=(\\d+x\\d+)").find(line)?.groupValues?.get(1)
                val height = res?.substringAfter('x')?.toIntOrNull() ?: 720
                val bw = Regex("BANDWIDTH=(\\d+)").find(line)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
                streams.add(
                    StreamOption(
                        id = "hls_$i",
                        label = "${res ?: "${bw / 1000} kbps"} • HLS Stream",
                        qualityRank = height * 10 + (bw / 100_000).toInt(),
                        extension = "mp4",
                        mimeType = "video/mp4",
                        videoUrl = absUrl,
                        userAgent = mobileUserAgent,
                        mediaKind = MediaKind.VIDEO
                    )
                )
            } else if (line.startsWith("#EXTINF")) {
                val title = line.substringAfter(',', "Track ${entries.size + 1}").trim()
                val nextUrl = lines.getOrNull(i + 1)?.takeIf { !it.startsWith("#") } ?: continue
                val absUrl = runCatching { baseUri.resolve(nextUrl).toString() }.getOrDefault(nextUrl)
                if (!absUrl.endsWith(".ts", true)) {
                    entries.add(
                        PlaylistEntry(
                            id = "m3u_$i",
                            index = entries.size + 1,
                            title = title,
                            pageUrl = absUrl,
                            directStreamUrl = absUrl,
                            selected = true
                        )
                    )
                }
            }
        }

        if (streams.isEmpty() && entries.isEmpty()) {
            streams.add(
                StreamOption(
                    id = "hls_direct",
                    label = "HLS Video Stream (MP4)",
                    qualityRank = 720,
                    extension = "mp4",
                    mimeType = "video/mp4",
                    videoUrl = url,
                    userAgent = mobileUserAgent,
                    mediaKind = MediaKind.VIDEO
                )
            )
        }

        return ExtractedMedia(
            sourceUrl = url,
            title = resolveFileName(url, "", "video/mp4").substringBeforeLast('.'),
            siteName = baseUri.host ?: "Playlist",
            streams = streams.sortedByDescending { it.qualityRank },
            playlistEntries = entries,
            isPlaylist = entries.size > 1
        )
    }

    private fun extractFromHtml(pageUrl: String, html: String): ExtractedMedia {
        val baseUri = URI(pageUrl)
        val host = baseUri.host.orEmpty()

        val title = Regex("<meta\\s+(?:property|name)=\"og:title\"\\s+content=\"([^\"]+)\"", RegexOption.IGNORE_CASE)
            .find(html)?.groupValues?.get(1)?.decodeHtml()
            ?: Regex("<title>([^<]+)</title>", RegexOption.IGNORE_CASE)
                .find(html)?.groupValues?.get(1)?.decodeHtml()
            ?: "Downloaded_Media"

        val thumb = Regex("<meta\\s+(?:property|name)=\"og:image\"\\s+content=\"([^\"]+)\"", RegexOption.IGNORE_CASE)
            .find(html)?.groupValues?.get(1)?.decodeHtml()

        val foundUrls = linkedSetOf<String>()

        val metaPatterns = listOf(
            Regex("<meta\\s+(?:property|name)=\"(?:og:video(?::secure_url|:url)?|twitter:player:stream)\"\\s+content=\"([^\"]+)\"", RegexOption.IGNORE_CASE),
            Regex("<(?:video|audio|source)[^>]+src=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE),
            Regex("\"(?:playable_url_quality_hd|playable_url|browser_native_hd_url|browser_native_sd_url|contentUrl|video_url|hd_src|sd_src|playbackUrl|playAddr|downloadAddr|mp4Url|hlsUrl|url)\"\\s*:\\s*\"(https?:\\\\?/\\\\?/[^\"\\\\]+(?:\\.mp4|\\.m3u8|\\.webm|\\.mp3|\\.m4a|videoplayback|fbcdn|cdninstagram|tiktokcdn)[^\"]*)\"", RegexOption.IGNORE_CASE),
            Regex("(https?://[^\\s\"'<>\\\\]+\\.(?:mp4|webm|m3u8|mp3|m4a|pdf|apk|zip)(?:\\?[^\\s\"'<>\\\\]*)?)", RegexOption.IGNORE_CASE)
        )

        metaPatterns.forEach { regex ->
            regex.findAll(html).forEach { match ->
                val raw = match.groupValues[1]
                    .replace("\\u002F", "/")
                    .replace("\\/", "/")
                    .replace("\\u0026", "&")
                    .decodeHtml()
                val abs = runCatching { baseUri.resolve(raw).toString() }.getOrDefault(raw)
                if (abs.startsWith("http")) foundUrls.add(abs)
            }
        }

        // Also offer cover/og:image as downloadable photo if available
        if (!thumb.isNullOrBlank() && thumb.startsWith("http")) {
            foundUrls.add(thumb)
        }

        val streams = foundUrls.take(18).mapIndexed { idx, streamUrl ->
            val lower = streamUrl.lowercase().substringBefore('?')
            val isAudio = lower.endsWith(".mp3") || lower.endsWith(".m4a") || lower.endsWith(".aac") || lower.endsWith(".ogg")
            val isImage = lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png") || lower.endsWith(".webp") || streamUrl == thumb
            val isDoc = lower.endsWith(".pdf") || lower.endsWith(".apk") || lower.endsWith(".zip")
            val ext = when {
                lower.endsWith(".mp3") -> "mp3"
                lower.endsWith(".m4a") -> "m4a"
                lower.endsWith(".webm") -> "webm"
                lower.endsWith(".png") -> "png"
                lower.endsWith(".webp") -> "webp"
                isImage -> "jpg"
                lower.endsWith(".pdf") -> "pdf"
                lower.endsWith(".apk") -> "apk"
                lower.endsWith(".zip") -> "zip"
                else -> "mp4"
            }
            val kind = when {
                isAudio -> MediaKind.AUDIO
                isImage -> MediaKind.IMAGE
                lower.endsWith(".apk") -> MediaKind.APK
                lower.endsWith(".zip") -> MediaKind.ARCHIVE
                isDoc -> MediaKind.DOCUMENT
                else -> MediaKind.VIDEO
            }
            val qualityHint = when {
                isImage -> "Photo / Cover (${ext.uppercase()})" to 120
                isDoc -> "Document / File (${ext.uppercase()})" to 110
                lower.contains("2160") || lower.contains("4k") -> "2160p 4K" to 2160
                lower.contains("1080") || lower.contains("_hd") || lower.contains("hd_url") -> "1080p HD" to 1080
                lower.contains("720") -> "720p HD" to 720
                lower.contains("480") -> "480p" to 480
                lower.contains("360") -> "360p" to 360
                streamUrl.lowercase().contains(".m3u8") -> "HLS Adaptive" to 900
                isAudio -> "Audio (${ext.uppercase()})" to 320
                else -> "Video Stream #${idx + 1} (${ext.uppercase()})" to (600 - idx)
            }
            StreamOption(
                id = "html_$idx",
                label = qualityHint.first,
                qualityRank = qualityHint.second,
                extension = ext,
                mimeType = StorageManagerHelper.guessMimeType("file.$ext"),
                videoUrl = streamUrl,
                userAgent = desktopUserAgent,
                mediaKind = kind
            )
        }.sortedByDescending { it.qualityRank }

        return ExtractedMedia(
            sourceUrl = pageUrl,
            title = title,
            siteName = host.ifBlank { "Web" },
            thumbnailUrl = thumb,
            streams = streams,
            playlistEntries = emptyList(),
            isPlaylist = false
        )
    }

    private fun buildRequest(url: String, userAgent: String): Request.Builder {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
        val cookie = runCatching { CookieManager.getInstance().getCookie(url) }.getOrNull()
        if (!cookie.isNullOrBlank()) {
            builder.header("Cookie", cookie)
        }
        return builder
    }

    private fun extractBalancedJson(text: String, startIndex: Int): String? {
        if (startIndex >= text.length || text[startIndex] != '{') return null
        var depth = 0
        var inString = false
        var escaped = false
        for (i in startIndex until text.length) {
            val c = text[i]
            if (escaped) {
                escaped = false
                continue
            }
            if (c == '\\' && inString) {
                escaped = true
                continue
            }
            if (c == '"') {
                inString = !inString
                continue
            }
            if (!inString) {
                if (c == '{') depth++
                else if (c == '}') {
                    depth--
                    if (depth == 0) return text.substring(startIndex, i + 1)
                }
            }
        }
        return null
    }

    private fun extractFirstUrl(raw: String): String? {
        val trimmed = raw.trim()
        val match = Regex("https?://[^\\s]+", RegexOption.IGNORE_CASE).find(trimmed)
        if (match != null) return match.value
        if (trimmed.contains('.') && !trimmed.contains(' ')) return "https://$trimmed"
        return null
    }

    private fun extractYouTubeVideoId(url: String): String? {
        val patterns = listOf(
            Regex("(?:v=|/)([0-9A-Za-z_-]{11})(?:[?&/]|$)"),
            Regex("youtu\\.be/([0-9A-Za-z_-]{11})"),
            Regex("shorts/([0-9A-Za-z_-]{11})"),
            Regex("live/([0-9A-Za-z_-]{11})")
        )
        for (p in patterns) {
            val m = p.find(url)
            if (m != null) return m.groupValues[1]
        }
        return null
    }

    private fun isDirectBinaryOrMedia(lowerUrl: String, contentType: String, contentDisposition: String): Boolean {
        if (contentDisposition.contains("attachment", true)) return true
        if (contentType.startsWith("video/") || contentType.startsWith("audio/") || contentType.startsWith("image/")) return true
        if (contentType.contains("android.package-archive") ||
            contentType.contains("application/pdf") ||
            contentType.contains("application/zip") ||
            contentType.contains("application/octet-stream")
        ) return true

        val path = lowerUrl.substringBefore('?').substringBefore('#')
        val directExts = listOf(
            ".mp4", ".mkv", ".webm", ".avi", ".mov", ".flv", ".3gp",
            ".mp3", ".m4a", ".aac", ".ogg", ".flac", ".wav",
            ".jpg", ".jpeg", ".png", ".webp", ".gif",
            ".apk", ".pdf", ".zip", ".rar", ".7z", ".doc", ".docx", ".txt", ".iso"
        )
        return directExts.any { path.endsWith(it) }
    }

    private fun resolveFileName(url: String, contentDisposition: String, contentType: String): String {
        val cdMatch = Regex("filename\\*?=(?:UTF-8'')?\"?([^\";]+)\"?", RegexOption.IGNORE_CASE)
            .find(contentDisposition)
        if (cdMatch != null) {
            return runCatching { URLDecoder.decode(cdMatch.groupValues[1], "UTF-8") }.getOrDefault(cdMatch.groupValues[1])
        }
        val pathName = url.substringBefore('?').substringBefore('#').substringAfterLast('/')
        if (pathName.isNotBlank() && pathName.contains('.')) {
            return runCatching { URLDecoder.decode(pathName, "UTF-8") }.getOrDefault(pathName)
        }
        val ext = when {
            contentType.contains("mp4") -> "mp4"
            contentType.contains("webm") -> "webm"
            contentType.contains("mpeg") -> "mp3"
            contentType.contains("jpeg") -> "jpg"
            contentType.contains("png") -> "png"
            contentType.contains("package-archive") -> "apk"
            contentType.contains("pdf") -> "pdf"
            contentType.contains("zip") -> "zip"
            else -> "bin"
        }
        return "flux_${System.currentTimeMillis()}.$ext"
    }

    private fun String.decodeHtml(): String {
        return this
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
    }
}

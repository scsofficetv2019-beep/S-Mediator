package com.example.download

import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.webkit.CookieManager
import com.example.data.local.AppPreferences
import com.example.data.local.DownloadDao
import com.example.data.local.UserSettings
import com.example.data.local.DownloadSpeedLimit
import com.example.data.model.DownloadStatus
import com.example.data.model.DownloadTask
import com.example.data.model.MediaKind
import com.example.data.model.StorageTarget
import com.example.data.model.StreamOption
import com.example.storage.StorageManagerHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.net.URI
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicLong

data class DownloadCompletionEvent(
    val taskId: Long,
    val title: String,
    val qualityLabel: String,
    val outputPathOrUri: String?,
    val mediaKind: MediaKind,
    val success: Boolean,
    val message: String
)

class DownloadRepository(
    private val context: Context,
    private val dao: DownloadDao,
    private val storageHelper: StorageManagerHelper,
    private val okHttpClient: OkHttpClient,
    private val preferences: AppPreferences
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<Long, Job>()
    private val queueMutex = Mutex()
    @Volatile
    private var latestSettings = UserSettings()
    val extractor = MediaExtractorEngine(okHttpClient, context)

    private val _completionEvents = MutableSharedFlow<DownloadCompletionEvent>(extraBufferCapacity = 12)
    val completionEvents: SharedFlow<DownloadCompletionEvent> = _completionEvents.asSharedFlow()

    val allDownloads: Flow<List<DownloadTask>> = dao.observeAll()

    init {
        scope.launch {
            preferences.settingsFlow.collect { s ->
                latestSettings = s
                pumpQueue()
            }
        }
    }

    suspend fun enqueueDownload(
        title: String,
        sourceUrl: String,
        stream: StreamOption,
        storageTarget: StorageTarget,
        customTreeUri: String?,
        thumbnailUrl: String? = null
    ): Long {
        val cleanTitle = StorageManagerHelper.sanitizeFileName(title)
        val fileName = if (cleanTitle.endsWith(".${stream.extension}", true)) {
            cleanTitle
        } else {
            "$cleanTitle.${stream.extension}"
        }
        val task = DownloadTask(
            title = title,
            sourceUrl = sourceUrl,
            videoStreamUrl = stream.videoUrl,
            audioStreamUrl = stream.audioUrl,
            userAgent = stream.userAgent,
            qualityLabel = stream.label,
            mimeType = stream.mimeType,
            mediaKind = stream.mediaKind,
            storageTarget = storageTarget,
            customTreeUri = customTreeUri,
            outputFileName = fileName,
            thumbnailUrl = thumbnailUrl,
            totalBytes = stream.estimatedSizeBytes,
            status = DownloadStatus.QUEUED
        )
        val id = dao.insert(task)
        pumpQueue()
        return id
    }

    suspend fun enqueueGenericUrl(
        url: String,
        title: String,
        mimeType: String,
        mediaKind: MediaKind,
        storageTarget: StorageTarget,
        customTreeUri: String?,
        userAgent: String? = null
    ): Long {
        val ext = title.substringAfterLast('.', "").ifBlank {
            when (mediaKind) {
                MediaKind.VIDEO -> "mp4"
                MediaKind.AUDIO -> "m4a"
                MediaKind.IMAGE -> "jpg"
                MediaKind.APK -> "apk"
                MediaKind.DOCUMENT -> "pdf"
                MediaKind.ARCHIVE -> "zip"
                else -> "bin"
            }
        }
        val stream = StreamOption(
            id = "generic_${System.currentTimeMillis()}",
            label = ext.uppercase(),
            qualityRank = 100,
            extension = ext,
            mimeType = mimeType,
            videoUrl = url,
            userAgent = userAgent,
            mediaKind = mediaKind
        )
        return enqueueDownload(
            title = title,
            sourceUrl = url,
            stream = stream,
            storageTarget = storageTarget,
            customTreeUri = customTreeUri
        )
    }

    private fun maxConcurrentSlots(): Int {
        val cm = runCatching {
            context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        }.getOrNull()
        val caps = cm?.let { runCatching { it.getNetworkCapabilities(it.activeNetwork) }.getOrNull() }
        val isWifiOrUnmetered = caps == null ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        return if (isWifiOrUnmetered) {
            latestSettings.maxConcurrentWifi.coerceIn(1, 5)
        } else {
            latestSettings.maxConcurrentMobile.coerceIn(1, 4)
        }
    }

    fun pumpQueue() {
        scope.launch {
            queueMutex.withLock {
                // Prune finished jobs
                val finishedKeys = activeJobs.entries.filter { !it.value.isActive }.map { it.key }
                finishedKeys.forEach { activeJobs.remove(it) }

                val limit = maxConcurrentSlots()
                if (activeJobs.size >= limit) return@withLock

                val queued = dao.getByStatuses(listOf(DownloadStatus.QUEUED))
                    .sortedBy { it.createdAt }
                for (task in queued) {
                    if (activeJobs.size >= limit) break
                    if (activeJobs[task.id]?.isActive == true) continue
                    launchTaskNow(task.id)
                }
            }
        }
    }

    fun startTask(taskId: Long) {
        scope.launch {
            val task = dao.getById(taskId) ?: return@launch
            if (task.status == DownloadStatus.PAUSED || task.status == DownloadStatus.FAILED) {
                dao.update(task.copy(status = DownloadStatus.QUEUED, errorMessage = null))
            }
            pumpQueue()
        }
    }

    private fun launchTaskNow(taskId: Long) {
        if (activeJobs[taskId]?.isActive == true) return
        ensureServiceRunning()
        val job = scope.launch {
            executeDownload(taskId)
        }
        activeJobs[taskId] = job
    }

    fun pauseTask(taskId: Long) {
        activeJobs.remove(taskId)?.cancel()
        scope.launch {
            val task = dao.getById(taskId) ?: return@launch
            if (task.status == DownloadStatus.DOWNLOADING || task.status == DownloadStatus.QUEUED) {
                dao.update(task.copy(status = DownloadStatus.PAUSED))
            }
            pumpQueue()
        }
    }

    fun deleteTask(task: DownloadTask) {
        activeJobs.remove(task.id)?.cancel()
        scope.launch {
            cleanupTempFiles(task.id)
            dao.delete(task)
            pumpQueue()
        }
    }

    suspend fun clearCompleted() = dao.clearCompleted()

    private fun ensureServiceRunning() {
        val intent = Intent(context, DownloadService::class.java)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }

    private suspend fun executeDownload(taskId: Long) {
        val task = dao.getById(taskId) ?: return
        val tempDir = File(context.cacheDir, "dl_temp").apply { mkdirs() }
        val videoTemp = File(tempDir, "task_${taskId}_v.part")
        val audioTemp = File(tempDir, "task_${taskId}_a.part")
        val mergedTemp = File(tempDir, "task_${taskId}_merged.${task.outputFileName.substringAfterLast('.', "mp4")}")

        try {
            dao.updateProgress(
                id = taskId,
                status = DownloadStatus.DOWNLOADING,
                progress = task.progress,
                downloadedBytes = task.downloadedBytes,
                totalBytes = task.totalBytes
            )

            var currentVideoUrl = task.videoStreamUrl
            var currentAudioUrl = task.audioStreamUrl
            var currentUa = task.userAgent
            var currentQuality = task.qualityLabel

            suspend fun attemptDownload(vUrl: String, aUrl: String?, ua: String?): File {
                if (vUrl.startsWith("ytdlp://")) {
                    return YtDlpBridge.download(context, vUrl.removePrefix("ytdlp://"), ua.orEmpty(), tempDir,
                        "task_$taskId", task.mediaKind == MediaKind.AUDIO) { p ->
                        val total = task.totalBytes
                        kotlinx.coroutines.runBlocking {
                            dao.updateProgress(taskId, DownloadStatus.DOWNLOADING, p,
                                if (total > 0) (total * p).toLong() else 0L, total)
                        }
                    }
                }
                val hasAudioTrack = !aUrl.isNullOrBlank()
                val isHls = vUrl.contains(".m3u8", true)
                var latestVideoDone = 0L
                var latestVideoTotal = 0L
                if (isHls) {
                    downloadHlsToFile(vUrl, videoTemp, ua) { p, done, total ->
                        latestVideoDone = done
                        latestVideoTotal = if (total > 0L) total else done
                        dao.updateProgress(taskId, DownloadStatus.DOWNLOADING, p, done, total)
                    }
                } else {
                    downloadUrlToFile(
                        url = vUrl,
                        destFile = videoTemp,
                        referer = task.sourceUrl,
                        userAgent = ua,
                        mediaKind = task.mediaKind
                    ) { frac, done, total ->
                        latestVideoDone = done
                        latestVideoTotal = if (total > 0L) total else done
                        val scaled = if (hasAudioTrack) frac * 0.70f else frac
                        dao.updateProgress(taskId, DownloadStatus.DOWNLOADING, scaled, done, total)
                    }
                }

                return if (hasAudioTrack) {
                    downloadUrlToFile(
                        url = aUrl!!,
                        destFile = audioTemp,
                        referer = task.sourceUrl,
                        userAgent = ua,
                        mediaKind = MediaKind.AUDIO
                    ) { frac, aDone, aTotal ->
                        val combinedDone = latestVideoDone + aDone
                        val combinedTotal = if (latestVideoTotal > 0L && aTotal > 0L) {
                            latestVideoTotal + aTotal
                        } else {
                            -1L
                        }
                        dao.updateProgress(
                            taskId,
                            DownloadStatus.DOWNLOADING,
                            0.70f + frac * 0.20f,
                            combinedDone,
                            combinedTotal
                        )
                    }

                    dao.updateProgress(
                        taskId,
                        DownloadStatus.MERGING,
                        0.91f,
                        videoTemp.length() + audioTemp.length(),
                        videoTemp.length() + audioTemp.length()
                    )

                    val muxResult = StreamMuxer.mergeVideoAndAudio(videoTemp, audioTemp, mergedTemp) { muxFrac ->
                        dao.updateProgress(
                            taskId,
                            DownloadStatus.MERGING,
                            0.91f + muxFrac * 0.08f,
                            videoTemp.length() + audioTemp.length(),
                            videoTemp.length() + audioTemp.length()
                        )
                    }
                    if (muxResult.isSuccess) {
                        videoTemp.delete()
                        audioTemp.delete()
                        mergedTemp
                    } else {
                        audioTemp.delete()
                        videoTemp
                    }
                } else {
                    videoTemp
                }
            }

            val finalTempFile = try {
                attemptDownload(currentVideoUrl, currentAudioUrl, currentUa)
            } catch (firstErr: Exception) {
                val msg = firstErr.message.orEmpty()
                val shouldReExtract = (msg.contains("403") || msg.contains("404") ||
                    msg.contains("410") || msg.contains("HTML webpage") || msg.contains("Empty")) &&
                    task.sourceUrl.startsWith("http")
                if (!shouldReExtract) throw firstErr

                // Re-extract fresh verified streams and try candidates in descending quality order
                val refreshed = extractor.analyzeUrl(task.sourceUrl).getOrNull()
                val rankedCandidates = refreshed?.streams
                    ?.filter { it.mediaKind == task.mediaKind }
                    ?.ifEmpty { refreshed.streams }
                    .orEmpty()

                if (rankedCandidates.isEmpty()) throw firstErr

                var succeededFile: File? = null
                var lastErr: Exception = firstErr
                for (candidate in rankedCandidates) {
                    videoTemp.delete()
                    audioTemp.delete()
                    mergedTemp.delete()

                    currentVideoUrl = candidate.videoUrl
                    currentAudioUrl = candidate.audioUrl
                    currentUa = candidate.userAgent
                    currentQuality = candidate.label

                    dao.update(
                        task.copy(
                            videoStreamUrl = currentVideoUrl,
                            audioStreamUrl = currentAudioUrl,
                            userAgent = currentUa,
                            qualityLabel = currentQuality,
                            downloadedBytes = 0L,
                            progress = 0f,
                            errorMessage = null
                        )
                    )
                    try {
                        succeededFile = attemptDownload(currentVideoUrl, currentAudioUrl, currentUa)
                        break
                    } catch (e: Exception) {
                        lastErr = e
                    }
                }
                succeededFile ?: throw lastErr
            }

            if (!finalTempFile.exists() || finalTempFile.length() <= 0L) {
                throw IllegalStateException("Downloaded file is empty")
            }

            val finalOutput = storageHelper.saveTempFileToTarget(
                tempFile = finalTempFile,
                fileName = task.outputFileName,
                mimeType = task.mimeType,
                mediaKind = task.mediaKind,
                target = task.storageTarget,
                customTreeUri = task.customTreeUri
            )

            if (!finalOutput.startsWith("content://")) {
                MediaScannerConnection.scanFile(context, arrayOf(finalOutput), arrayOf(task.mimeType), null)
            }

            val savedBytes = if (finalOutput.startsWith("content://")) {
                task.totalBytes.coerceAtLeast(1L)
            } else {
                File(finalOutput).length()
            }

            dao.updateProgress(
                id = taskId,
                status = DownloadStatus.COMPLETED,
                progress = 1f,
                downloadedBytes = savedBytes,
                totalBytes = savedBytes,
                outputPath = finalOutput,
                error = null
            )

            _completionEvents.tryEmit(
                DownloadCompletionEvent(
                    taskId = taskId,
                    title = task.title,
                    qualityLabel = currentQuality,
                    outputPathOrUri = finalOutput,
                    mediaKind = task.mediaKind,
                    success = true,
                    message = "Downloaded ($currentQuality): ${task.title}"
                )
            )
        } catch (_: CancellationException) {
            // Preserved partial file for pause/resume
        } catch (e: Exception) {
            val errMsg = e.message ?: "Download failed"
            dao.updateProgress(
                id = taskId,
                status = DownloadStatus.FAILED,
                progress = task.progress,
                downloadedBytes = task.downloadedBytes,
                totalBytes = task.totalBytes,
                error = errMsg
            )
            _completionEvents.tryEmit(
                DownloadCompletionEvent(
                    taskId = taskId,
                    title = task.title,
                    qualityLabel = task.qualityLabel,
                    outputPathOrUri = null,
                    mediaKind = task.mediaKind,
                    success = false,
                    message = "Failed (${task.title}): $errMsg"
                )
            )
        } finally {
            activeJobs.remove(taskId)
            pumpQueue()
        }
    }

    private data class ParallelStartInfo(
        val startOffset: Long,
        val totalBytes: Long
    )

    private suspend fun downloadUrlToFile(
        url: String,
        destFile: File,
        referer: String,
        userAgent: String?,
        mediaKind: MediaKind,
        onProgress: suspend (Float, Long, Long) -> Unit
    ) {
        val existingBytes = if (destFile.exists()) destFile.length() else 0L
        val defaultUa = "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
        val ua = userAgent ?: defaultUa
        val isGoogleVideo = url.contains("googlevideo.com", ignoreCase = true)

        fun buildCall(withRefererAndCookie: Boolean, rangeHeader: String?): okhttp3.Call {
            val reqBuilder = Request.Builder()
                .url(url)
                .header("User-Agent", ua)
                .header("Accept", "*/*")
            if (withRefererAndCookie) {
                if (isGoogleVideo) {
                    reqBuilder.header("Origin", "https://www.youtube.com")
                    reqBuilder.header("Referer", "https://www.youtube.com/")
                } else if (referer.startsWith("http")) {
                    reqBuilder.header("Referer", referer)
                }
                val cookie = runCatching { CookieManager.getInstance().getCookie(url) }.getOrNull()
                if (!cookie.isNullOrBlank()) {
                    reqBuilder.header("Cookie", cookie)
                }
            }
            if (rangeHeader != null) {
                reqBuilder.header("Range", rangeHeader)
            }
            return okHttpClient.newCall(reqBuilder.build())
        }

        val canUseParallel = existingBytes == 0L && latestSettings.speedLimit == DownloadSpeedLimit.UNLIMITED
        val initialRange = when {
            existingBytes > 0L -> "bytes=$existingBytes-"
            canUseParallel -> "bytes=0-524287"
            else -> null
        }

        var useRefCookie = !isGoogleVideo
        var response = buildCall(useRefCookie, initialRange).execute()
        if (response.code == 403 && isGoogleVideo) {
            response.close()
            useRefCookie = true
            response = buildCall(true, initialRange).execute()
        }

        val parallelInfo: ParallelStartInfo? = response.use { resp ->
            if (!resp.isSuccessful && resp.code != 206) {
                if (resp.code == 416 && existingBytes > 0L) {
                    onProgress(1f, existingBytes, existingBytes)
                    return
                }
                throw IllegalStateException("HTTP ${resp.code}: ${resp.message}")
            }

            val respMime = resp.header("Content-Type").orEmpty().lowercase()
            if (respMime.contains("text/html") && (mediaKind == MediaKind.VIDEO || mediaKind == MediaKind.AUDIO)) {
                throw IllegalStateException("Link returned an HTML webpage instead of a media stream")
            }

            if (resp.code == 206 && canUseParallel) {
                val contentRange = resp.header("Content-Range").orEmpty()
                val crTotal = Regex("bytes\\s+0-\\d+/(\\d+)", RegexOption.IGNORE_CASE)
                    .find(contentRange)?.groupValues?.get(1)?.toLongOrNull() ?: -1L
                if (crTotal > 768L * 1024L) {
                    val bodyStream = resp.body?.byteStream() ?: throw IllegalStateException("Empty response body")
                    var firstRead = 0L
                    FileOutputStream(destFile, false).use { out ->
                        val buf = ByteArray(128 * 1024)
                        while (true) {
                            val r = bodyStream.read(buf)
                            if (r == -1) break
                            out.write(buf, 0, r)
                            firstRead += r
                        }
                    }
                    onProgress((firstRead.toFloat() / crTotal).coerceIn(0f, 1f), firstRead, crTotal)
                    return@use ParallelStartInfo(firstRead, crTotal)
                }
            }

            // Single-stream fallback (resume, speed-limited, small files, or servers ignoring Range)
            val isAppend = resp.code == 206 && existingBytes > 0L
            val contentLen = resp.body?.contentLength() ?: -1L
            val totalBytes = if (contentLen > 0) {
                if (isAppend) existingBytes + contentLen else contentLen
            } else -1L

            val bodyStream = resp.body?.byteStream() ?: throw IllegalStateException("Empty response body")
            var downloaded = if (isAppend) existingBytes else 0L
            var lastEmit = 0L
            var windowStartMs = System.currentTimeMillis()
            var windowBytes = 0L

            FileOutputStream(destFile, isAppend).use { out ->
                val buf = ByteArray(128 * 1024)
                while (true) {
                    val read = bodyStream.read(buf)
                    if (read == -1) break
                    out.write(buf, 0, read)
                    downloaded += read
                    windowBytes += read

                    val maxBps = latestSettings.speedLimit.bytesPerSecond
                    if (maxBps > 0L) {
                        val elapsedMs = (System.currentTimeMillis() - windowStartMs).coerceAtLeast(1L)
                        val expectedMs = (windowBytes * 1000L) / maxBps
                        if (expectedMs > elapsedMs) {
                            delay((expectedMs - elapsedMs).coerceAtMost(500L))
                        }
                        if (elapsedMs >= 1000L) {
                            windowStartMs = System.currentTimeMillis()
                            windowBytes = 0L
                        }
                    }

                    val now = System.currentTimeMillis()
                    if (now - lastEmit > 220L) {
                        lastEmit = now
                        val frac = if (totalBytes > 0) (downloaded.toFloat() / totalBytes).coerceIn(0f, 1f) else 0f
                        onProgress(frac, downloaded, totalBytes)
                    }
                }
            }
            onProgress(1f, downloaded, downloaded.coerceAtLeast(totalBytes))
            null
        }

        if (parallelInfo == null) return
        if (parallelInfo.startOffset >= parallelInfo.totalBytes) {
            onProgress(1f, parallelInfo.startOffset, parallelInfo.totalBytes)
            return
        }

        // Parallel 6-worker segmented download for maximum throughput
        val totalBytes = parallelInfo.totalBytes
        val remaining = totalBytes - parallelInfo.startOffset
        val workerCount = 6
        val chunkSize = (remaining / workerCount).coerceIn(512L * 1024L, 1_536L * 1024L)
        val queue = ConcurrentLinkedQueue<Pair<Long, Long>>()
        var pos = parallelInfo.startOffset
        while (pos < totalBytes) {
            val end = (pos + chunkSize - 1L).coerceAtMost(totalBytes - 1L)
            queue.add(pos to end)
            pos = end + 1L
        }

        val totalDownloaded = AtomicLong(parallelInfo.startOffset)
        try {
            RandomAccessFile(destFile, "rw").use { raf ->
                val channel = raf.channel
                coroutineScope {
                    val progressJob = launch {
                        while (isActive) {
                            delay(220L)
                            val d = totalDownloaded.get()
                            onProgress((d.toFloat() / totalBytes).coerceIn(0f, 1f), d, totalBytes)
                        }
                    }
                    val activeWorkers = workerCount.coerceAtMost(queue.size).coerceAtLeast(1)
                    val workers = (1..activeWorkers).map {
                        async(Dispatchers.IO) {
                            val buf = ByteArray(128 * 1024)
                            while (isActive) {
                                val chunk = queue.poll() ?: break
                                val (chunkStart, chunkEnd) = chunk
                                var attempt = 0
                                var chunkWritten = 0L
                                while (true) {
                                    try {
                                        val reqStart = chunkStart + chunkWritten
                                        if (reqStart > chunkEnd) break
                                        buildCall(useRefCookie, "bytes=$reqStart-$chunkEnd").execute().use { partResp ->
                                            if (partResp.code != 206 && !partResp.isSuccessful) {
                                                throw IllegalStateException("HTTP ${partResp.code}: ${partResp.message}")
                                            }
                                            val stream = partResp.body?.byteStream()
                                                ?: throw IllegalStateException("Empty chunk body")
                                            var writeOffset = reqStart
                                            while (isActive) {
                                                val r = stream.read(buf)
                                                if (r == -1) break
                                                val bb = ByteBuffer.wrap(buf, 0, r)
                                                while (bb.hasRemaining()) {
                                                    writeOffset += channel.write(bb, writeOffset)
                                                }
                                                chunkWritten += r
                                                totalDownloaded.addAndGet(r.toLong())
                                            }
                                        }
                                        if (chunkStart + chunkWritten <= chunkEnd) {
                                            throw java.io.IOException("Truncated range chunk")
                                        }
                                        break
                                    } catch (ce: CancellationException) {
                                        throw ce
                                    } catch (e: Exception) {
                                        val m = e.message.orEmpty()
                                        if (attempt >= 2 || m.contains("HTTP 403") || m.contains("HTTP 404") || m.contains("HTTP 410")) {
                                            throw e
                                        }
                                        attempt++
                                        delay(150L * attempt)
                                    }
                                }
                            }
                        }
                    }
                    workers.awaitAll()
                    progressJob.cancel()
                }
                channel.force(false)
            }
            onProgress(1f, totalDownloaded.get(), totalBytes)
        } catch (t: Throwable) {
            // Avoid leaving sparse/hole-filled partial files from out-of-order range writes
            destFile.delete()
            throw t
        }
    }

    private suspend fun downloadHlsToFile(
        m3u8Url: String,
        destFile: File,
        userAgent: String?,
        onProgress: suspend (Float, Long, Long) -> Unit
    ) {
        val ua = userAgent ?: "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
        val reqBuilder = Request.Builder().url(m3u8Url).header("User-Agent", ua)
        val cookie = runCatching { CookieManager.getInstance().getCookie(m3u8Url) }.getOrNull()
        if (!cookie.isNullOrBlank()) reqBuilder.header("Cookie", cookie)

        val playlistText = okHttpClient.newCall(reqBuilder.build()).execute().use { it.body?.string().orEmpty() }

        val baseUri = URI(m3u8Url)
        val lines = playlistText.lines().map { it.trim() }.filter { it.isNotEmpty() }

        val variantUrl = lines.zipWithNext()
            .filter { (a, b) -> a.startsWith("#EXT-X-STREAM-INF") && !b.startsWith("#") }
            .maxByOrNull { (a, _) ->
                Regex("BANDWIDTH=(\\d+)").find(a)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
            }?.second?.let { runCatching { baseUri.resolve(it).toString() }.getOrDefault(it) }

        val mediaText = if (variantUrl != null) {
            okHttpClient.newCall(Request.Builder().url(variantUrl).header("User-Agent", ua).build()).execute().use {
                it.body?.string().orEmpty()
            }
        } else playlistText

        val segBase = URI(variantUrl ?: m3u8Url)
        val segments = mediaText.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .map { runCatching { segBase.resolve(it).toString() }.getOrDefault(it) }

        if (segments.isEmpty()) throw IllegalStateException("No HLS segments found")

        var totalWritten = 0L
        var completedCount = 0
        FileOutputStream(destFile, false).use { out ->
            for (batch in segments.chunked(6)) {
                val batchData = coroutineScope {
                    batch.map { segUrl ->
                        async(Dispatchers.IO) {
                            var lastBytes: ByteArray? = null
                            repeat(2) { attempt ->
                                val bytes = runCatching {
                                    okHttpClient.newCall(
                                        Request.Builder().url(segUrl).header("User-Agent", ua).build()
                                    ).execute().use { resp ->
                                        if (resp.isSuccessful) resp.body?.bytes() else null
                                    }
                                }.getOrNull()
                                if (bytes != null) {
                                    lastBytes = bytes
                                    return@async bytes
                                }
                                if (attempt == 0) delay(120L)
                            }
                            lastBytes
                        }
                    }.awaitAll()
                }
                for (segBytes in batchData) {
                    if (segBytes != null) {
                        out.write(segBytes)
                        totalWritten += segBytes.size
                    }
                    completedCount++
                }
                val frac = completedCount.toFloat() / segments.size
                onProgress(frac.coerceIn(0f, 1f), totalWritten, (totalWritten / frac).toLong())
            }
        }
    }

    private fun cleanupTempFiles(taskId: Long) {
        val tempDir = File(context.cacheDir, "dl_temp")
        tempDir.listFiles()?.filter { it.name.startsWith("task_${taskId}_") }?.forEach { it.delete() }
    }
}

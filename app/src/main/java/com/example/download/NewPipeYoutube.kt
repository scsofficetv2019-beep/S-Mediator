package com.example.download

import com.example.data.model.ExtractedMedia
import com.example.data.model.MediaKind
import com.example.data.model.StreamOption
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.stream.StreamInfo

object NewPipeYoutube {
    private var ready = false

    private class Dl(val client: OkHttpClient) : Downloader() {
        override fun execute(request: Request): Response {
            val b = okhttp3.Request.Builder().url(request.url())
            var hasUa = false
            request.headers().forEach { (k, v) ->
                if (k.equals("User-Agent", true)) hasUa = true
                v.forEachIndexed { i, x -> if (i == 0) b.header(k, x) else b.addHeader(k, x) }
            }
            if (!hasUa) b.header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; rv:128.0) Gecko/20100101 Firefox/128.0")
            val data = request.dataToSend()
            val body = when {
                data != null -> data.toRequestBody(null)
                request.httpMethod() == "POST" -> ByteArray(0).toRequestBody(null)
                else -> null
            }
            b.method(request.httpMethod(), body)
            client.newCall(b.build()).execute().use { r ->
                if (r.code == 429) throw ReCaptchaException("rate limited", request.url())
                return Response(r.code, r.message, r.headers.toMultimap(), r.body?.string(), r.request.url.toString())
            }
        }
    }

    fun extract(client: OkHttpClient, url: String): ExtractedMedia? = runCatching {
        if (!ready) { NewPipe.init(Dl(client)); ready = true }
        val info = StreamInfo.getInfo(ServiceList.YouTube, url)
        val audios = info.audioStreams.filter { !it.content.isNullOrBlank() }
        val m4a = audios.filter { it.format?.suffix == "m4a" }.maxByOrNull { it.averageBitrate }
        val out = mutableListOf<StreamOption>()
        info.videoStreams.filter { !it.content.isNullOrBlank() }.forEach { v ->
            out += StreamOption("np_mux_${v.itag}", "${v.resolution} (with audio)", v.height, v.format?.suffix ?: "mp4",
                v.format?.mimeType ?: "video/mp4", v.content)
        }
        if (m4a != null) {
            info.videoOnlyStreams.filter { it.format?.suffix == "mp4" && !it.content.isNullOrBlank() }
                .groupBy { it.height }.forEach { (h, list) ->
                    val v = list.first()
                    out += StreamOption("np_hq_${v.itag}", "${v.resolution} HD (video+audio)", h + 1, "mp4", "video/mp4",
                        v.content, audioUrl = m4a.content, requiresMerge = true)
                }
        }
        audios.groupBy { it.format?.suffix }.forEach { (ext, list) ->
            val a = list.maxByOrNull { it.averageBitrate } ?: return@forEach
            out += StreamOption("np_audio_${a.itag}", "Audio ${ext?.uppercase()} ${a.averageBitrate}kbps", a.averageBitrate,
                ext ?: "m4a", a.format?.mimeType ?: "audio/mp4", a.content, mediaKind = MediaKind.AUDIO)
        }
        if (out.isEmpty()) null else ExtractedMedia(
            sourceUrl = url, title = info.name, siteName = "YouTube",
            thumbnailUrl = info.thumbnails.firstOrNull()?.url, durationSeconds = info.duration, streams = out
        )
    }.getOrNull()
}

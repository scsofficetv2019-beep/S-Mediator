package com.example.download

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer

object StreamMuxer {

    /**
     * Losslessly muxes a video-only file and an audio-only file into a single container
     * without re-encoding, preserving maximum original quality.
     */
    suspend fun mergeVideoAndAudio(
        videoFile: File,
        audioFile: File,
        outputFile: File,
        onProgress: suspend (Float) -> Unit = {}
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val videoExtractor = MediaExtractor()
            val audioExtractor = MediaExtractor()
            var muxer: MediaMuxer? = null

            try {
                videoExtractor.setDataSource(videoFile.absolutePath)
                audioExtractor.setDataSource(audioFile.absolutePath)

                var videoTrackIndex = -1
                var videoFormat: MediaFormat? = null
                var videoDurationUs = 0L
                for (i in 0 until videoExtractor.trackCount) {
                    val fmt = videoExtractor.getTrackFormat(i)
                    val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                    if (mime.startsWith("video/")) {
                        videoTrackIndex = i
                        videoFormat = fmt
                        if (fmt.containsKey(MediaFormat.KEY_DURATION)) {
                            videoDurationUs = fmt.getLong(MediaFormat.KEY_DURATION)
                        }
                        break
                    }
                }

                var audioTrackIndex = -1
                var audioFormat: MediaFormat? = null
                for (i in 0 until audioExtractor.trackCount) {
                    val fmt = audioExtractor.getTrackFormat(i)
                    val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                    if (mime.startsWith("audio/")) {
                        audioTrackIndex = i
                        audioFormat = fmt
                        break
                    }
                }

                require(videoTrackIndex >= 0 && videoFormat != null) { "No video track found" }
                require(audioTrackIndex >= 0 && audioFormat != null) { "No audio track found" }

                val videoMime = videoFormat.getString(MediaFormat.KEY_MIME).orEmpty()
                val audioMime = audioFormat.getString(MediaFormat.KEY_MIME).orEmpty()
                val outputFormat = if (videoMime.contains("vp9", true) || videoMime.contains("vp8", true) || audioMime.contains("opus", true) || audioMime.contains("vorbis", true)) {
                    MediaMuxer.OutputFormat.MUXER_OUTPUT_WEBM
                } else {
                    MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4
                }

                if (outputFile.exists()) outputFile.delete()
                muxer = MediaMuxer(outputFile.absolutePath, outputFormat)

                val outVideoTrack = muxer.addTrack(videoFormat)
                val outAudioTrack = muxer.addTrack(audioFormat)
                muxer.start()

                videoExtractor.selectTrack(videoTrackIndex)
                audioExtractor.selectTrack(audioTrackIndex)

                val bufferSize = 2 * 1024 * 1024
                val buffer = ByteBuffer.allocate(bufferSize)
                val bufferInfo = MediaCodec.BufferInfo()

                // Write video samples
                while (true) {
                    bufferInfo.offset = 0
                    val sampleSize = videoExtractor.readSampleData(buffer, 0)
                    if (sampleSize < 0) break
                    bufferInfo.size = sampleSize
                    bufferInfo.presentationTimeUs = videoExtractor.sampleTime
                    bufferInfo.flags = mapSampleFlags(videoExtractor.sampleFlags)
                    muxer.writeSampleData(outVideoTrack, buffer, bufferInfo)
                    if (videoDurationUs > 0) {
                        val frac = (bufferInfo.presentationTimeUs.toFloat() / videoDurationUs).coerceIn(0f, 1f)
                        onProgress(frac * 0.5f)
                    }
                    videoExtractor.advance()
                }

                // Write audio samples
                while (true) {
                    bufferInfo.offset = 0
                    val sampleSize = audioExtractor.readSampleData(buffer, 0)
                    if (sampleSize < 0) break
                    bufferInfo.size = sampleSize
                    bufferInfo.presentationTimeUs = audioExtractor.sampleTime
                    bufferInfo.flags = mapSampleFlags(audioExtractor.sampleFlags)
                    muxer.writeSampleData(outAudioTrack, buffer, bufferInfo)
                    if (videoDurationUs > 0) {
                        val frac = (bufferInfo.presentationTimeUs.toFloat() / videoDurationUs).coerceIn(0f, 1f)
                        onProgress(0.5f + frac * 0.5f)
                    }
                    audioExtractor.advance()
                }

                onProgress(1f)
                outputFile
            } finally {
                runCatching { muxer?.stop() }
                runCatching { muxer?.release() }
                runCatching { videoExtractor.release() }
                runCatching { audioExtractor.release() }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun mapSampleFlags(extractorFlags: Int): Int {
        var flags = 0
        if ((extractorFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
            flags = flags or MediaCodec.BUFFER_FLAG_KEY_FRAME
        }
        if ((extractorFlags and MediaExtractor.SAMPLE_FLAG_PARTIAL_FRAME) != 0) {
            flags = flags or MediaCodec.BUFFER_FLAG_PARTIAL_FRAME
        }
        return flags
    }
}

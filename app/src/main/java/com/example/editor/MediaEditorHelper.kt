package com.example.editor

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume

object MediaEditorHelper {

    suspend fun probeDurationMs(context: Context, uri: Uri): Long = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (_: Exception) {
            0L
        } finally {
            runCatching { retriever.release() }
        }
    }

    @OptIn(UnstableApi::class)
    suspend fun trimMedia(
        context: Context,
        inputUri: Uri,
        outputFile: File,
        startMs: Long,
        endMs: Long
    ): Result<File> = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { cont ->
            if (outputFile.exists()) outputFile.delete()
            val mediaItem = MediaItem.Builder()
                .setUri(inputUri)
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(startMs.coerceAtLeast(0L))
                        .setEndPositionMs(endMs.coerceAtLeast(startMs + 500L))
                        .build()
                )
                .build()
            val edited = EditedMediaItem.Builder(mediaItem).build()
            val transformer = Transformer.Builder(context)
                .setLooper(Looper.getMainLooper())
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        if (cont.isActive) cont.resume(Result.success(outputFile))
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException
                    ) {
                        if (cont.isActive) cont.resume(Result.failure(exportException))
                    }
                })
                .build()

            transformer.start(edited, outputFile.absolutePath)
            cont.invokeOnCancellation {
                Handler(Looper.getMainLooper()).post {
                    runCatching { transformer.cancel() }
                }
            }
        }
    }

    @OptIn(UnstableApi::class)
    suspend fun extractAudio(
        context: Context,
        inputUri: Uri,
        outputFile: File
    ): Result<File> = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { cont ->
            if (outputFile.exists()) outputFile.delete()
            val mediaItem = MediaItem.fromUri(inputUri)
            val edited = EditedMediaItem.Builder(mediaItem)
                .setRemoveVideo(true)
                .build()
            val transformer = Transformer.Builder(context)
                .setLooper(Looper.getMainLooper())
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        if (cont.isActive) cont.resume(Result.success(outputFile))
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException
                    ) {
                        if (cont.isActive) cont.resume(Result.failure(exportException))
                    }
                })
                .build()

            transformer.start(edited, outputFile.absolutePath)
            cont.invokeOnCancellation {
                Handler(Looper.getMainLooper()).post {
                    runCatching { transformer.cancel() }
                }
            }
        }
    }
}

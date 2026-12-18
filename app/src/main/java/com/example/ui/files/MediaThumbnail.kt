package com.example.ui.files

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.LocalFileItem
import com.example.data.model.MediaKind
import com.example.data.model.StorageTarget
import com.example.player.formatTimeMs
import com.example.storage.StorageManagerHelper
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.TealSuccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File

private object VideoThumbnailCache {
    private val maxKb = (Runtime.getRuntime().maxMemory() / 1024L / 10L).toInt().coerceIn(8 * 1024, 32 * 1024)
    private val cache = object : LruCache<String, Bitmap>(maxKb) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }

    fun get(key: String): Bitmap? = cache.get(key)
    fun put(key: String, bitmap: Bitmap) {
        cache.put(key, bitmap)
    }
}

private val thumbnailSemaphore = Semaphore(3)

@Composable
fun MediaThumbnailBox(
    item: LocalFileItem,
    storageHelper: StorageManagerHelper,
    watchedProgress: Float = 0f,
    showPlayBadge: Boolean = false,
    iconSize: Dp = 26.dp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val fallbackIcon = when {
        item.isDirectory -> Icons.Rounded.Folder
        item.mediaKind == MediaKind.VIDEO -> Icons.Rounded.VideoFile
        item.mediaKind == MediaKind.AUDIO -> Icons.Rounded.AudioFile
        item.mediaKind == MediaKind.IMAGE -> Icons.Rounded.Image
        item.mediaKind == MediaKind.APK -> Icons.Rounded.Android
        item.mediaKind == MediaKind.ARCHIVE -> Icons.Rounded.Archive
        item.mediaKind == MediaKind.DOCUMENT -> Icons.Rounded.Description
        else -> Icons.Rounded.InsertDriveFile
    }
    val fallbackTint = when {
        item.isDirectory -> AmberWarn
        item.mediaKind == MediaKind.VIDEO -> MaterialTheme.colorScheme.primary
        item.mediaKind == MediaKind.AUDIO -> TealSuccess
        item.mediaKind == MediaKind.IMAGE -> MaterialTheme.colorScheme.secondary
        item.mediaKind == MediaKind.APK -> Color(0xFF22C55E)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    var videoBitmap by remember(item.pathOrUri) {
        mutableStateOf(
            if (!item.isDirectory && (item.mediaKind == MediaKind.VIDEO || item.mediaKind == MediaKind.AUDIO)) {
                VideoThumbnailCache.get(item.pathOrUri)
            } else null
        )
    }

    LaunchedEffect(item.pathOrUri, item.mediaKind, item.isDirectory) {
        if (!item.isDirectory && (item.mediaKind == MediaKind.VIDEO || item.mediaKind == MediaKind.AUDIO) && videoBitmap == null) {
            val loaded = if (item.mediaKind == MediaKind.AUDIO) loadCoverArt(context, item.pathOrUri) else loadVideoFrame(context, item.pathOrUri)
            if (loaded != null) {
                VideoThumbnailCache.put(item.pathOrUri, loaded)
                videoBitmap = loaded
            }
        }
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center
    ) {
        when {
            !item.isDirectory && item.mediaKind == MediaKind.IMAGE -> {
                AsyncImage(
                    model = storageHelper.toPlayableUri(item.pathOrUri),
                    contentDescription = item.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            !item.isDirectory && videoBitmap != null -> {
                Image(
                    bitmap = videoBitmap!!.asImageBitmap(),
                    contentDescription = item.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            else -> {
                Icon(
                    imageVector = fallbackIcon,
                    contentDescription = null,
                    tint = fallbackTint,
                    modifier = Modifier.size(iconSize)
                )
            }
        }

        if (!item.isDirectory && (item.mediaKind == MediaKind.VIDEO || item.mediaKind == MediaKind.IMAGE)) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(28.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f))
                        )
                    )
            )
        }

        if (!item.isDirectory && item.storageSource == StorageTarget.SD_CARD) {
            Surface(
                color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.88f),
                shape = RoundedCornerShape(5.dp),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(4.dp)
            ) {
                Text(
                    text = "SD",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                )
            }
        }

        if (showPlayBadge && !item.isDirectory && (item.mediaKind == MediaKind.VIDEO || item.mediaKind == MediaKind.AUDIO)) {
            Surface(
                color = Color.Black.copy(alpha = 0.52f),
                shape = CircleShape,
                modifier = Modifier.size(34.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        if (!item.isDirectory && item.durationMs > 0L) {
            Surface(
                color = Color.Black.copy(alpha = 0.72f),
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp)
            ) {
                Text(
                    text = formatTimeMs(item.durationMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                )
            }
        }

        if (!item.isDirectory && watchedProgress > 0.02f) {
            LinearProgressIndicator(
                progress = { watchedProgress.coerceIn(0f, 1f) },
                color = MaterialTheme.colorScheme.primary,
                trackColor = Color.Black.copy(alpha = 0.45f),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(3.dp)
            )
        }
    }
}

private suspend fun loadCoverArt(context: Context, pathOrUri: String): Bitmap? =
    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val r = android.media.MediaMetadataRetriever()
        try {
            if (pathOrUri.startsWith("content:")) r.setDataSource(context, android.net.Uri.parse(pathOrUri))
            else r.setDataSource(pathOrUri.removePrefix("file://"))
            r.embeddedPicture?.let { bytes ->
                android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.let { scaleBitmapMaxWidth(it, 320) }
            }
        } catch (e: Exception) {
            null
        } finally {
            runCatching { r.release() }
        }
    }

private suspend fun loadVideoFrame(context: Context, pathOrUri: String): Bitmap? =
    thumbnailSemaphore.withPermit {
        withContext(Dispatchers.IO) {
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && pathOrUri.startsWith("content://")) {
                    runCatching {
                        context.contentResolver.loadThumbnail(Uri.parse(pathOrUri), Size(320, 180), null)
                    }.getOrNull()?.let { return@withContext it }
                }

                val retriever = MediaMetadataRetriever()
                try {
                    if (pathOrUri.startsWith("content://")) {
                        retriever.setDataSource(context, Uri.parse(pathOrUri))
                    } else {
                        val file = File(pathOrUri)
                        if (!file.exists() || !file.canRead()) return@withContext null
                        retriever.setDataSource(file.absolutePath)
                    }
                    val raw = retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        ?: retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        ?: return@withContext null
                    scaleBitmapMaxWidth(raw, 320)
                } finally {
                    runCatching { retriever.release() }
                }
            }.getOrNull()
        }
    }

private fun scaleBitmapMaxWidth(src: Bitmap, maxWidth: Int): Bitmap {
    if (src.width <= maxWidth) return src
    val ratio = maxWidth.toFloat() / src.width.toFloat()
    val targetH = (src.height * ratio).toInt().coerceAtLeast(1)
    val scaled = Bitmap.createScaledBitmap(src, maxWidth, targetH, true)
    if (scaled != src) src.recycle()
    return scaled
}

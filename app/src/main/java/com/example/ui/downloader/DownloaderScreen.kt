package com.example.ui.downloader

import android.content.ClipboardManager
import android.content.Context
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPasteGo
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.MergeType
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.UserSettings
import com.example.data.model.DownloadStatus
import com.example.data.model.DownloadTask
import com.example.data.model.ExtractedMedia
import com.example.data.model.MediaKind
import com.example.data.model.PlaylistEntry
import com.example.data.model.StorageTarget
import com.example.data.model.StreamOption
import com.example.storage.StorageVolumeInfo
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.CoralError
import com.example.ui.theme.TealSuccess
import com.example.ui.viewmodel.AnalysisUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloaderScreen(
    urlInput: String,
    analysisState: AnalysisUiState,
    downloads: List<DownloadTask>,
    settings: UserSettings,
    volumes: List<StorageVolumeInfo>,
    onUrlChange: (String) -> Unit,
    onAnalyzeUrl: (String) -> Unit,
    onDismissAnalysis: () -> Unit,
    onTogglePlaylistEntry: (String) -> Unit,
    onSelectAllPlaylist: (Boolean) -> Unit,
    onDownloadStream: (ExtractedMedia, StreamOption) -> Unit,
    onDownloadPlaylist: (ExtractedMedia, List<PlaylistEntry>) -> Unit,
    onSelectStorageTarget: (StorageTarget) -> Unit,
    onPickCustomFolder: () -> Unit,
    onPauseTask: (Long) -> Unit,
    onResumeTask: (Long) -> Unit,
    onDeleteTask: (DownloadTask) -> Unit,
    onClearCompleted: () -> Unit,
    onPlayCompletedTask: (DownloadTask) -> Unit,
    onOpenBrowser: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    BackHandler { onBack() }

    Column(
        modifier = modifier.fillMaxSize()
    ) {
        TopAppBar(
            title = { Text("Downloader & Queue") },
            navigationIcon = {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("downloader_back_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to Files")
                }
            },
            actions = {
                TextButton(
                    onClick = onOpenBrowser,
                    modifier = Modifier.testTag("downloader_open_browser_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Public,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Browse Sites", color = MaterialTheme.colorScheme.primary)
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp)
        ) {
        // Hero Header + URL Input Bar with One-Tap Paste
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.linearGradient(
                            listOf(
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            )
                        )
                    )
                    .padding(14.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Media & File Downloader",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = "Video, Audio, Playlists, APKs & Documents",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = onUrlChange,
                        placeholder = { Text("Paste link from YouTube, social, or web...") },
                        singleLine = true,
                        trailingIcon = {
                            if (urlInput.isNotEmpty()) {
                                IconButton(
                                    onClick = { onUrlChange("") },
                                    modifier = Modifier.testTag("clear_url_button")
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear URL")
                                }
                            }
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("url_input_field")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // One-Tap Paste & Download Analyzer
                        OutlinedButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                val clipText = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                                if (clipText.isNotBlank()) {
                                    onUrlChange(clipText)
                                    onAnalyzeUrl(clipText)
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("one_tap_paste_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentPasteGo,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Paste & Go", color = MaterialTheme.colorScheme.primary)
                        }

                        Button(
                            onClick = { onAnalyzeUrl(urlInput) },
                            enabled = urlInput.isNotBlank() && analysisState !is AnalysisUiState.Loading,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("analyze_download_button")
                        ) {
                            if (analysisState is AnalysisUiState.Loading) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Download,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(Modifier.width(6.dp))
                            Text("Fetch")
                        }
                    }

                    // Storage Destination Selector Row (Internal / SD Card / Custom Folder)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        volumes.forEach { vol ->
                            val selected = settings.storageTarget == vol.target
                            val icon = when (vol.target) {
                                StorageTarget.INTERNAL -> Icons.Rounded.Storage
                                StorageTarget.SD_CARD -> Icons.Rounded.SdStorage
                                StorageTarget.CUSTOM_SAF -> Icons.Rounded.FolderOpen
                            }
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    if (vol.target == StorageTarget.CUSTOM_SAF) {
                                        onPickCustomFolder()
                                    } else if (vol.isAvailable) {
                                        onSelectStorageTarget(vol.target)
                                    }
                                },
                                enabled = vol.isAvailable || vol.target == StorageTarget.CUSTOM_SAF,
                                leadingIcon = {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = {
                                    Text(
                                        text = if (vol.target == StorageTarget.CUSTOM_SAF && settings.customTreeLabel != null) {
                                            settings.customTreeLabel
                                        } else vol.title
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.primary,
                                    selectedLeadingIconColor = MaterialTheme.colorScheme.primary
                                ),
                                modifier = Modifier.testTag("storage_chip_${vol.target.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        }

        // Inline Error Banner if URL analysis fails
        AnimatedVisibility(visible = analysisState is AnalysisUiState.Error) {
            val err = (analysisState as? AnalysisUiState.Error)?.message.orEmpty()
            Surface(
                color = CoralError.copy(alpha = 0.16f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodyMedium,
                        color = CoralError,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismissAnalysis) {
                        Icon(Icons.Rounded.Close, contentDescription = "Dismiss error", tint = CoralError)
                    }
                }
            }
        }

        // Queue Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 16.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Downloads (${downloads.size})",
                style = MaterialTheme.typography.titleMedium
            )
            if (downloads.any { it.status == DownloadStatus.COMPLETED }) {
                TextButton(
                    onClick = onClearCompleted,
                    modifier = Modifier.testTag("clear_completed_button")
                ) {
                    Text("Clear Done", color = MaterialTheme.colorScheme.primary)
                }
            }
        }

        // Download Tasks List
        if (downloads.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.size(56.dp)
                    )
                    Text(
                        text = "No downloads yet",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Paste any video, playlist, music, or file link above, or share directly from YouTube & social apps.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(downloads, key = { it.id }) { task ->
                    DownloadTaskCard(
                        task = task,
                        onPause = { onPauseTask(task.id) },
                        onResume = { onResumeTask(task.id) },
                        onDelete = { onDeleteTask(task) },
                        onPlay = { onPlayCompletedTask(task) }
                    )
                }
            }
        }
        }
    }

    // Stream Quality & Playlist Selection Modal Bottom Sheet
    if (analysisState is AnalysisUiState.Ready) {
        ExtractionResultSheet(
            media = analysisState.media,
            onDismiss = onDismissAnalysis,
            onTogglePlaylistEntry = onTogglePlaylistEntry,
            onSelectAllPlaylist = onSelectAllPlaylist,
            onDownloadStream = { stream -> onDownloadStream(analysisState.media, stream) },
            onDownloadPlaylist = { selected -> onDownloadPlaylist(analysisState.media, selected) }
        )
    }
}

@Composable
private fun DownloadTaskCard(
    task: DownloadTask,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onDelete: () -> Unit,
    onPlay: () -> Unit
) {
    val context = LocalContext.current
    val kindIcon = when (task.mediaKind) {
        MediaKind.VIDEO -> Icons.Rounded.VideoFile
        MediaKind.AUDIO -> Icons.Rounded.AudioFile
        else -> Icons.Rounded.InsertDriveFile
    }
    val statusColor = when (task.status) {
        DownloadStatus.COMPLETED -> TealSuccess
        DownloadStatus.FAILED -> CoralError
        DownloadStatus.MERGING -> AmberWarn
        DownloadStatus.PAUSED -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.primary
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = task.status == DownloadStatus.COMPLETED) { onPlay() }
            .testTag("download_card_${task.id}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                    contentAlignment = Alignment.Center
                ) {
                    if (!task.thumbnailUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = task.thumbnailUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(kindIcon, contentDescription = null, tint = statusColor)
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val sizeText = if (task.totalBytes > 0) {
                        "${Formatter.formatShortFileSize(context, task.downloadedBytes)} / ${
                            Formatter.formatShortFileSize(context, task.totalBytes)
                        }"
                    } else if (task.downloadedBytes > 0) {
                        Formatter.formatShortFileSize(context, task.downloadedBytes)
                    } else {
                        task.qualityLabel
                    }
                    var lastB by remember { mutableStateOf(task.downloadedBytes to System.currentTimeMillis()) }
                    var speed by remember { mutableStateOf(0L) }
                    LaunchedEffect(task.downloadedBytes) {
                        val now = System.currentTimeMillis()
                        val dt = now - lastB.second
                        if (dt >= 800) {
                            speed = ((task.downloadedBytes - lastB.first) * 1000 / dt).coerceAtLeast(0)
                            lastB = task.downloadedBytes to now
                        }
                    }
                    val pct = if (task.totalBytes > 0) " • ${(task.progress.coerceIn(0f, 1f) * 100).toInt()}%" else ""
                    val spd = if (task.status == DownloadStatus.DOWNLOADING && speed > 0) " • ${Formatter.formatShortFileSize(context, speed)}/s" else ""
                    Text(
                        text = "${task.status.name} • ${task.qualityLabel}$pct • $sizeText$spd",
                        style = MaterialTheme.typography.bodyMedium,
                        color = statusColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                when (task.status) {
                    DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED -> {
                        IconButton(onClick = onPause) {
                            Icon(Icons.Rounded.Pause, contentDescription = "Pause download")
                        }
                    }

                    DownloadStatus.PAUSED, DownloadStatus.FAILED -> {
                        IconButton(onClick = onResume) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Retry or resume download", tint = MaterialTheme.colorScheme.primary)
                        }
                    }

                    DownloadStatus.COMPLETED -> {
                        IconButton(onClick = onPlay) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = "Open file", tint = TealSuccess)
                        }
                    }

                    DownloadStatus.MERGING -> {
                        Icon(
                            imageVector = Icons.Rounded.MergeType,
                            contentDescription = "Merging video and audio",
                            tint = AmberWarn,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove download")
                }
            }

            if (task.status == DownloadStatus.DOWNLOADING || task.status == DownloadStatus.MERGING) {
                LinearProgressIndicator(
                    progress = { task.progress.coerceIn(0f, 1f) },
                    color = statusColor,
                    trackColor = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp))
                )
            }

            if (task.status == DownloadStatus.FAILED && !task.errorMessage.isNullOrBlank()) {
                Text(
                    text = task.errorMessage,
                    style = MaterialTheme.typography.labelSmall,
                    color = CoralError,
                    maxLines = 2
                )
            }
        }
    }
}

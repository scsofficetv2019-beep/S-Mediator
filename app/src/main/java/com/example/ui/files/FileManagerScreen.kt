package com.example.ui.files

import android.content.Context
import android.content.Intent
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.FileViewMode
import com.example.data.local.StorageScopeFilter
import com.example.data.model.LocalFileItem
import com.example.data.model.MediaKind
import com.example.data.model.PlaybackPosition
import com.example.data.model.StorageTarget
import com.example.editor.MediaEditorHelper
import com.example.player.formatTimeMs
import com.example.storage.StorageManagerHelper
import com.example.storage.StorageVolumeInfo
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.CoralError
import com.example.ui.viewmodel.FileBrowserState
import java.text.DateFormat
import java.util.Date

enum class HomeCategory(val label: String) {
    ALL("All"),
    VIDEOS("Videos"),
    AUDIO("Audio"),
    PHOTOS("Photos"),
    DOCS_APKS("Docs/APKs"),
    FOLDERS("Folders")
}

private data class FolderBucket(
    val folderPath: String,
    val folderName: String,
    val items: List<LocalFileItem>
)

@Composable
fun FileManagerScreen(
    browserState: FileBrowserState,
    volumes: List<StorageVolumeInfo>,
    storageHelper: StorageManagerHelper,
    selectedCategory: HomeCategory,
    viewMode: FileViewMode,
    storageScopeFilter: StorageScopeFilter,
    gridColumns: Int,
    searchQuery: String,
    playbackPositions: Map<String, PlaybackPosition>,
    editorBusyMessage: String?,
    onSelectCategory: (HomeCategory) -> Unit,
    onChangeViewMode: (FileViewMode) -> Unit,
    onChangeStorageScope: (StorageScopeFilter) -> Unit,
    onChangeGridColumns: (Int) -> Unit,
    onOpenFolder: (String, Boolean) -> Unit,
    onOpenVolume: (StorageVolumeInfo) -> Unit,
    onNavigateUp: () -> Boolean,
    onRefresh: () -> Unit,
    onCreateFolder: (String) -> Unit,
    onRenameItem: (LocalFileItem, String) -> Unit,
    onDeleteItem: (LocalFileItem) -> Unit,
    onMoveItemToPath: (LocalFileItem, String, Boolean, String) -> Unit,
    onPlayMedia: (LocalFileItem, List<LocalFileItem>, String) -> Unit,
    onTrimMedia: (LocalFileItem, Long, Long) -> Unit,
    onExtractAudio: (LocalFileItem) -> Unit,
    onRequestMediaPermissions: () -> Unit,
    onRequestAllFilesAccess: () -> Unit,
    onClearStatus: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var groupByFolder by remember { mutableStateOf(false) }
    var selectedBucketPath by remember { mutableStateOf<String?>(null) }
    var renameTarget by remember { mutableStateOf<LocalFileItem?>(null) }
    var moveTarget by remember { mutableStateOf<LocalFileItem?>(null) }
    var deleteTarget by remember { mutableStateOf<LocalFileItem?>(null) }
    var trimTarget by remember { mutableStateOf<LocalFileItem?>(null) }
    var showNewFolderDialog by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(browserState.statusMessage) {
        browserState.statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            onClearStatus()
        }
    }

    LaunchedEffect(selectedCategory) {
        selectedBucketPath = null
    }

    BackHandler(
        enabled = (selectedCategory == HomeCategory.FOLDERS && browserState.breadcrumbs.size > 1) ||
            selectedBucketPath != null
    ) {
        if (selectedBucketPath != null) {
            selectedBucketPath = null
        } else {
            onNavigateUp()
        }
    }

    val filteredLibrary = remember(selectedCategory, storageScopeFilter, searchQuery, browserState.libraryItems) {
        val scoped = when (storageScopeFilter) {
            StorageScopeFilter.BOTH -> browserState.libraryItems
            StorageScopeFilter.INTERNAL -> browserState.libraryItems.filter { it.storageSource == StorageTarget.INTERNAL }
            StorageScopeFilter.SD_CARD -> browserState.libraryItems.filter { it.storageSource == StorageTarget.SD_CARD }
        }
        val base = when (selectedCategory) {
            HomeCategory.ALL -> scoped
            HomeCategory.VIDEOS -> scoped.filter { it.mediaKind == MediaKind.VIDEO }
            HomeCategory.AUDIO -> scoped.filter { it.mediaKind == MediaKind.AUDIO }
            HomeCategory.PHOTOS -> scoped.filter { it.mediaKind == MediaKind.IMAGE }
            HomeCategory.DOCS_APKS -> scoped.filter {
                it.mediaKind == MediaKind.DOCUMENT || it.mediaKind == MediaKind.APK ||
                    it.mediaKind == MediaKind.ARCHIVE || it.mediaKind == MediaKind.OTHER
            }
            HomeCategory.FOLDERS -> emptyList()
        }
        if (searchQuery.isBlank()) base
        else base.filter { it.name.contains(searchQuery.trim(), ignoreCase = true) }
    }

    val folderBuckets = remember(filteredLibrary) {
        filteredLibrary.groupBy { it.folderPath.ifBlank { it.folderName } }
            .map { (path, files) ->
                FolderBucket(
                    folderPath = path,
                    folderName = files.firstOrNull()?.folderName?.ifBlank { "Folder" } ?: "Folder",
                    items = files
                )
            }
            .sortedByDescending { it.items.maxOfOrNull { f -> f.lastModified } ?: 0L }
    }

    val displayedItems = remember(
        selectedCategory,
        groupByFolder,
        selectedBucketPath,
        folderBuckets,
        filteredLibrary,
        browserState.items,
        searchQuery
    ) {
        when {
            selectedCategory == HomeCategory.FOLDERS -> {
                if (searchQuery.isBlank()) browserState.items
                else browserState.items.filter { it.name.contains(searchQuery.trim(), ignoreCase = true) }
            }
            groupByFolder && selectedBucketPath != null -> {
                folderBuckets.firstOrNull { it.folderPath == selectedBucketPath }?.items.orEmpty()
            }
            else -> filteredLibrary
        }
    }

    fun watchedFraction(item: LocalFileItem): Float {
        if (item.isDirectory) return 0f
        val uriKey = storageHelper.toPlayableUri(item.pathOrUri).toString()
        val pos = playbackPositions[uriKey] ?: return 0f
        if (pos.durationMs <= 0L) return 0f
        return (pos.positionMs.toFloat() / pos.durationMs.toFloat()).coerceIn(0f, 1f)
    }

    fun handleItemClick(item: LocalFileItem) {
        when {
            item.isDirectory -> onOpenFolder(item.pathOrUri, item.isSafDocument)
            item.mediaKind == MediaKind.VIDEO || item.mediaKind == MediaKind.AUDIO -> {
                val displayedPlayable = displayedItems.filter {
                    !it.isDirectory && (it.mediaKind == MediaKind.VIDEO || it.mediaKind == MediaKind.AUDIO)
                }
                val folderPlaylist = if (selectedCategory == HomeCategory.FOLDERS || selectedBucketPath != null) {
                    displayedPlayable
                } else {
                    browserState.libraryItems.filter {
                        !it.isDirectory &&
                            (it.mediaKind == MediaKind.VIDEO || it.mediaKind == MediaKind.AUDIO) &&
                            item.folderPath.isNotBlank() &&
                            it.folderPath == item.folderPath
                    }.ifEmpty { displayedPlayable }
                }
                val folderTitle = item.folderName.ifBlank { selectedCategory.label }
                onPlayMedia(item, folderPlaylist, folderTitle)
            }
            else -> openExternalFile(context, storageHelper, item)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp)
        ) {
            // Compact Category Strip (All, Videos, Audio, Photos, Docs/APKs, Folders)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                HomeCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { onSelectCategory(cat) },
                        label = {
                            Text(
                                text = cat.label,
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier.testTag("category_${cat.name.lowercase()}")
                    )
                }
            }

            // Single-Line Compact Control Row: Storage/Volume Dropdown + View/Grid Dropdown + Quick Actions
            var storageMenuOpen by remember { mutableStateOf(false) }
            var viewMenuOpen by remember { mutableStateOf(false) }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (selectedCategory == HomeCategory.FOLDERS && browserState.breadcrumbs.size > 1) {
                    IconButton(
                        onClick = { onNavigateUp() },
                        modifier = Modifier.testTag("folder_up_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Up folder")
                    }
                } else if (selectedCategory != HomeCategory.FOLDERS && selectedBucketPath != null) {
                    IconButton(onClick = { selectedBucketPath = null }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to folders")
                    }
                }

                // Dropdown 1: Storage Filter / Active Volume Picker
                Box(modifier = Modifier.weight(1f)) {
                    val activeVol = volumes.firstOrNull { vol ->
                        val rootTarget = vol.browseRootPath.ifBlank { vol.pathOrUri }
                        browserState.breadcrumbs.firstOrNull()?.first == rootTarget
                    }
                    val leftLabel = when {
                        selectedCategory == HomeCategory.FOLDERS -> activeVol?.title ?: "Storage"
                        selectedBucketPath != null -> folderBuckets.firstOrNull { it.folderPath == selectedBucketPath }?.folderName ?: "Folder"
                        groupByFolder -> "${storageScopeFilter.label} • Folders (${folderBuckets.size})"
                        else -> "${storageScopeFilter.label} (${filteredLibrary.size})"
                    }
                    val leftIcon = when {
                        selectedCategory == HomeCategory.FOLDERS && activeVol?.target == StorageTarget.SD_CARD -> Icons.Rounded.SdStorage
                        selectedCategory != HomeCategory.FOLDERS && storageScopeFilter == StorageScopeFilter.SD_CARD -> Icons.Rounded.SdStorage
                        groupByFolder -> Icons.Rounded.Folder
                        else -> Icons.Rounded.Storage
                    }

                    CompactDropdownPill(
                        label = leftLabel,
                        leadingIcon = leftIcon,
                        onClick = { storageMenuOpen = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("storage_scope_dropdown")
                    )

                    DropdownMenu(
                        expanded = storageMenuOpen,
                        onDismissRequest = { storageMenuOpen = false }
                    ) {
                        if (selectedCategory == HomeCategory.FOLDERS) {
                            volumes.filter { it.isAvailable }.forEach { vol ->
                                val rootTarget = vol.browseRootPath.ifBlank { vol.pathOrUri }
                                val isCur = browserState.breadcrumbs.firstOrNull()?.first == rootTarget
                                DropdownMenuItem(
                                    text = { Text(vol.title) },
                                    leadingIcon = {
                                        Icon(
                                            when (vol.target) {
                                                StorageTarget.INTERNAL -> Icons.Rounded.Storage
                                                StorageTarget.SD_CARD -> Icons.Rounded.SdStorage
                                                StorageTarget.CUSTOM_SAF -> Icons.Rounded.FolderOpen
                                            },
                                            contentDescription = null
                                        )
                                    },
                                    trailingIcon = if (isCur) {
                                        { Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                                    } else null,
                                    onClick = {
                                        storageMenuOpen = false
                                        onOpenVolume(vol)
                                    }
                                )
                            }
                        } else {
                            StorageScopeFilter.entries.forEach { scope ->
                                val isSel = storageScopeFilter == scope
                                DropdownMenuItem(
                                    text = { Text(scope.label) },
                                    leadingIcon = {
                                        Icon(
                                            if (scope == StorageScopeFilter.SD_CARD) Icons.Rounded.SdStorage else Icons.Rounded.Storage,
                                            contentDescription = null
                                        )
                                    },
                                    trailingIcon = if (isSel) {
                                        { Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                                    } else null,
                                    onClick = {
                                        storageMenuOpen = false
                                        onChangeStorageScope(scope)
                                    }
                                )
                            }
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                            DropdownMenuItem(
                                text = { Text(if (groupByFolder) "Show Flat File List" else "Group by Folders") },
                                leadingIcon = { Icon(Icons.Rounded.Folder, contentDescription = null) },
                                trailingIcon = if (groupByFolder) {
                                    { Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                                } else null,
                                onClick = {
                                    storageMenuOpen = false
                                    groupByFolder = !groupByFolder
                                    selectedBucketPath = null
                                }
                            )
                        }
                    }
                }

                // Dropdown 2: List / Card / Grid (2x, 3x, 4x)
                Box {
                    val viewIcon = when (viewMode) {
                        FileViewMode.LIST -> Icons.AutoMirrored.Rounded.ViewList
                        FileViewMode.CARD -> Icons.Rounded.ViewAgenda
                        FileViewMode.GRID -> Icons.Rounded.GridView
                    }
                    val viewLabel = if (viewMode == FileViewMode.GRID) "Grid ${gridColumns}x" else viewMode.label

                    CompactDropdownPill(
                        label = viewLabel,
                        leadingIcon = viewIcon,
                        onClick = { viewMenuOpen = true },
                        highlighted = true,
                        modifier = Modifier.testTag("view_mode_dropdown")
                    )

                    DropdownMenu(
                        expanded = viewMenuOpen,
                        onDismissRequest = { viewMenuOpen = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("List View") },
                            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.ViewList, contentDescription = null) },
                            trailingIcon = if (viewMode == FileViewMode.LIST) {
                                { Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                            } else null,
                            onClick = {
                                viewMenuOpen = false
                                onChangeViewMode(FileViewMode.LIST)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Card View") },
                            leadingIcon = { Icon(Icons.Rounded.ViewAgenda, contentDescription = null) },
                            trailingIcon = if (viewMode == FileViewMode.CARD) {
                                { Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                            } else null,
                            onClick = {
                                viewMenuOpen = false
                                onChangeViewMode(FileViewMode.CARD)
                            }
                        )
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        listOf(2, 3, 4).forEach { cols ->
                            val isSel = viewMode == FileViewMode.GRID && gridColumns == cols
                            DropdownMenuItem(
                                text = { Text("Grid • $cols Columns") },
                                leadingIcon = { Icon(Icons.Rounded.GridView, contentDescription = null) },
                                trailingIcon = if (isSel) {
                                    { Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                                } else null,
                                onClick = {
                                    viewMenuOpen = false
                                    onChangeGridColumns(cols)
                                    onChangeViewMode(FileViewMode.GRID)
                                }
                            )
                        }
                    }
                }

                if (selectedCategory == HomeCategory.FOLDERS) {
                    IconButton(
                        onClick = { showNewFolderDialog = true },
                        modifier = Modifier.testTag("new_folder_button")
                    ) {
                        Icon(Icons.Rounded.CreateNewFolder, contentDescription = "New Folder")
                    }
                }

                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier.testTag("refresh_files_button")
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh")
                }
            }

            // Storage Permission Banner (compact)
            val hasMediaPerm = storageHelper.hasMediaReadPermission()
            val hasAllFiles = storageHelper.hasAllFilesAccess()
            if (!hasMediaPerm || !hasAllFiles) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Security, contentDescription = null, tint = AmberWarn, modifier = Modifier.size(20.dp))
                        Text(
                            text = if (!hasMediaPerm) "Allow media access to scan device & SD card" else "Optional: Grant All Files access for full SD/APK control",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = { if (!hasMediaPerm) onRequestMediaPermissions() else onRequestAllFilesAccess() },
                            modifier = Modifier.testTag("grant_storage_button")
                        ) {
                            Text("Allow", color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }

            // Editor busy banner
            AnimatedVisibility(visible = editorBusyMessage != null) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.primary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = editorBusyMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            // Main Content: Folder Buckets vs List / Card / Grid Views
            val showingBuckets = selectedCategory != HomeCategory.FOLDERS && groupByFolder && selectedBucketPath == null

            if (browserState.isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            } else if (showingBuckets) {
                if (folderBuckets.isEmpty()) {
                    EmptyFilesPlaceholder()
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(folderBuckets, key = { it.folderPath }, contentType = { "folder_bucket" }) { bucket ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedBucketPath = bucket.folderPath }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Folder,
                                        contentDescription = null,
                                        tint = AmberWarn,
                                        modifier = Modifier.size(34.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = bucket.folderName,
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${bucket.items.size} items • ${bucket.folderPath}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else if (displayedItems.isEmpty()) {
                EmptyFilesPlaceholder()
            } else {
                AnimatedContent(
                    targetState = Triple(viewMode, gridColumns, selectedCategory),
                    transitionSpec = {
                        (fadeIn(tween(220)) + scaleIn(initialScale = 0.98f, animationSpec = tween(220)))
                            .togetherWith(fadeOut(tween(140)))
                    },
                    label = "file_layout_anim",
                    modifier = Modifier.fillMaxSize()
                ) { (activeMode, activeCols, _) ->
                    when (activeMode) {
                        FileViewMode.GRID -> {
                            val cols = activeCols.coerceIn(2, 4)
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(cols),
                                contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(if (cols >= 3) 6.dp else 8.dp),
                                verticalArrangement = Arrangement.spacedBy(if (cols >= 3) 6.dp else 8.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(displayedItems, key = { it.id }, contentType = { if (it.isDirectory) "dir" else it.mediaKind }) { item ->
                                    Box(modifier = Modifier.animateItem()) {
                                        FileGridTile(
                                            item = item,
                                            storageHelper = storageHelper,
                                            watchedProgress = watchedFraction(item),
                                            dense = cols >= 3,
                                            onClick = { handleItemClick(item) },
                                            onShare = { shareFile(context, storageHelper, item) },
                                            onRename = { renameTarget = item },
                                            onMove = { moveTarget = item },
                                            onDelete = { deleteTarget = item },
                                            onTrim = { trimTarget = item },
                                            onExtractAudio = { onExtractAudio(item) }
                                        )
                                    }
                                }
                            }
                        }

                        FileViewMode.CARD -> {
                            LazyColumn(
                                contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(displayedItems, key = { it.id }, contentType = { if (it.isDirectory) "dir" else it.mediaKind }) { item ->
                                    Box(modifier = Modifier.animateItem()) {
                                        FileRichCard(
                                            item = item,
                                            storageHelper = storageHelper,
                                            watchedProgress = watchedFraction(item),
                                            onClick = { handleItemClick(item) },
                                            onShare = { shareFile(context, storageHelper, item) },
                                            onRename = { renameTarget = item },
                                            onMove = { moveTarget = item },
                                            onDelete = { deleteTarget = item },
                                            onTrim = { trimTarget = item },
                                            onExtractAudio = { onExtractAudio(item) }
                                        )
                                    }
                                }
                            }
                        }

                        FileViewMode.LIST -> {
                            LazyColumn(
                                contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(displayedItems, key = { it.id }, contentType = { if (it.isDirectory) "dir" else it.mediaKind }) { item ->
                                    Box(modifier = Modifier.animateItem()) {
                                        FileCompactRow(
                                            item = item,
                                            storageHelper = storageHelper,
                                            watchedProgress = watchedFraction(item),
                                            onClick = { handleItemClick(item) },
                                            onShare = { shareFile(context, storageHelper, item) },
                                            onRename = { renameTarget = item },
                                            onMove = { moveTarget = item },
                                            onDelete = { deleteTarget = item },
                                            onTrim = { trimTarget = item },
                                            onExtractAudio = { onExtractAudio(item) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }

    // Rename Dialog
    renameTarget?.let { item ->
        var newName by remember(item) { mutableStateOf(item.name) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (newName.isNotBlank()) onRenameItem(item, newName.trim())
                        renameTarget = null
                    }
                ) { Text("Rename", color = MaterialTheme.colorScheme.primary) }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            }
        )
    }

    // Move Dialog (Volumes + Current Browsed Folder)
    moveTarget?.let { item ->
        AlertDialog(
            onDismissRequest = { moveTarget = null },
            title = { Text("Move '${item.name}'") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    volumes.filter { it.isAvailable }.forEach { vol ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onMoveItemToPath(
                                        item,
                                        vol.pathOrUri,
                                        vol.target == StorageTarget.CUSTOM_SAF,
                                        vol.title
                                    )
                                    moveTarget = null
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.DriveFileMove, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Column {
                                    Text(vol.title, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = vol.pathOrUri,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                    if (browserState.currentPath.isNotBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onMoveItemToPath(
                                        item,
                                        browserState.currentPath,
                                        browserState.isSaf,
                                        "Current Folder"
                                    )
                                    moveTarget = null
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = AmberWarn)
                                Column {
                                    Text("Open Folder", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = browserState.currentPath,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { moveTarget = null }) { Text("Cancel") }
            }
        )
    }

    // Delete Dialog
    deleteTarget?.let { item ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete File?") },
            text = { Text("Permanently remove '${item.name}'?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteItem(item)
                        deleteTarget = null
                    }
                ) { Text("Delete", color = CoralError) }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Cancel") }
            }
        )
    }

    // New Folder Dialog
    if (showNewFolderDialog) {
        var folderName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewFolderDialog = false },
            title = { Text("New Folder") },
            text = {
                OutlinedTextField(
                    value = folderName,
                    onValueChange = { folderName = it },
                    placeholder = { Text("Folder name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (folderName.isNotBlank()) onCreateFolder(folderName.trim())
                        showNewFolderDialog = false
                    }
                ) { Text("Create", color = MaterialTheme.colorScheme.primary) }
            },
            dismissButton = {
                TextButton(onClick = { showNewFolderDialog = false }) { Text("Cancel") }
            }
        )
    }

    // Trim Dialog
    trimTarget?.let { item ->
        var totalDurationMs by remember(item) { mutableLongStateOf(item.durationMs) }
        var range by remember(item) { mutableStateOf(0f..1f) }
        LaunchedEffect(item) {
            if (totalDurationMs <= 0L) {
                totalDurationMs = MediaEditorHelper.probeDurationMs(context, storageHelper.toPlayableUri(item.pathOrUri))
            }
        }
        AlertDialog(
            onDismissRequest = { trimTarget = null },
            title = { Text("Trim Media Clip") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(item.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (totalDurationMs <= 0L) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp))
                            Text("Reading duration...")
                        }
                    } else {
                        val sMs = (range.start * totalDurationMs).toLong()
                        val eMs = (range.endInclusive * totalDurationMs).toLong()
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Start: ${formatTimeMs(sMs)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            Text("End: ${formatTimeMs(eMs)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        }
                        RangeSlider(
                            value = range,
                            onValueChange = { range = it },
                            colors = SliderDefaults.colors(
                                thumbColor = MaterialTheme.colorScheme.primary,
                                activeTrackColor = MaterialTheme.colorScheme.primary
                            )
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = totalDurationMs > 1000L,
                    onClick = {
                        onTrimMedia(item, (range.start * totalDurationMs).toLong(), (range.endInclusive * totalDurationMs).toLong())
                        trimTarget = null
                    }
                ) { Text("Export Trim") }
            },
            dismissButton = {
                TextButton(onClick = { trimTarget = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun EmptyFilesPlaceholder() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(
                imageVector = Icons.Rounded.FolderOpen,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.size(52.dp)
            )
            Text("No files found here", style = MaterialTheme.typography.titleMedium)
            Text(
                text = "Videos, audio, photos, and downloads from Internal & SD Card appear here.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun CompactDropdownPill(
    label: String,
    leadingIcon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    highlighted: Boolean = false,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (highlighted) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (highlighted) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = if (highlighted) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            Icon(
                imageVector = Icons.Rounded.ArrowDropDown,
                contentDescription = null,
                tint = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun FileCompactRow(
    item: LocalFileItem,
    storageHelper: StorageManagerHelper,
    watchedProgress: Float,
    onClick: () -> Unit,
    onShare: () -> Unit,
    onRename: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit,
    onTrim: () -> Unit,
    onExtractAudio: () -> Unit
) {
    val context = LocalContext.current
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .testTag("file_item_${item.name}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MediaThumbnailBox(
                item = item,
                storageHelper = storageHelper,
                watchedProgress = watchedProgress,
                iconSize = 24.dp,
                modifier = Modifier.size(width = 76.dp, height = 50.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = formatItemMeta(context, item),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            FileActionsMenuButton(
                item = item,
                onShare = onShare,
                onRename = onRename,
                onMove = onMove,
                onDelete = onDelete,
                onTrim = onTrim,
                onExtractAudio = onExtractAudio
            )
        }
    }
}

@Composable
private fun FileRichCard(
    item: LocalFileItem,
    storageHelper: StorageManagerHelper,
    watchedProgress: Float,
    onClick: () -> Unit,
    onShare: () -> Unit,
    onRename: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit,
    onTrim: () -> Unit,
    onExtractAudio: () -> Unit
) {
    val context = LocalContext.current
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .testTag("file_card_${item.name}")
    ) {
        Column {
            MediaThumbnailBox(
                item = item,
                storageHelper = storageHelper,
                watchedProgress = watchedProgress,
                showPlayBadge = true,
                iconSize = 44.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(172.dp)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = formatItemMeta(context, item),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                FileActionsMenuButton(
                    item = item,
                    onShare = onShare,
                    onRename = onRename,
                    onMove = onMove,
                    onDelete = onDelete,
                    onTrim = onTrim,
                    onExtractAudio = onExtractAudio
                )
            }
        }
    }
}

@Composable
private fun FileGridTile(
    item: LocalFileItem,
    storageHelper: StorageManagerHelper,
    watchedProgress: Float,
    dense: Boolean,
    onClick: () -> Unit,
    onShare: () -> Unit,
    onRename: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit,
    onTrim: () -> Unit,
    onExtractAudio: () -> Unit
) {
    val context = LocalContext.current
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .testTag("file_grid_${item.name}")
    ) {
        Column {
            MediaThumbnailBox(
                item = item,
                storageHelper = storageHelper,
                watchedProgress = watchedProgress,
                showPlayBadge = !dense,
                iconSize = if (dense) 28.dp else 36.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(if (dense) 4f / 3f else 16f / 10f)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = if (dense) 6.dp else 8.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.name,
                        style = if (dense) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val meta = buildString {
                        if (item.isDirectory) {
                            append("${item.itemCount} items")
                        } else {
                            append(Formatter.formatShortFileSize(context, item.sizeBytes))
                        }
                        if (item.storageSource == StorageTarget.SD_CARD) append(" • SD")
                    }
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                FileActionsMenuButton(
                    item = item,
                    onShare = onShare,
                    onRename = onRename,
                    onMove = onMove,
                    onDelete = onDelete,
                    onTrim = onTrim,
                    onExtractAudio = onExtractAudio
                )
            }
        }
    }
}

@Composable
private fun FileActionsMenuButton(
    item: LocalFileItem,
    onShare: () -> Unit,
    onRename: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit,
    onTrim: () -> Unit,
    onExtractAudio: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(
            onClick = { expanded = true },
            modifier = Modifier.testTag("file_menu_${item.name}")
        ) {
            Icon(Icons.Rounded.MoreVert, contentDescription = "Options")
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            if (!item.isDirectory) {
                DropdownMenuItem(
                    text = { Text("Share") },
                    leadingIcon = { Icon(Icons.Rounded.Share, contentDescription = null) },
                    onClick = { expanded = false; onShare() }
                )
                if (item.mediaKind == MediaKind.VIDEO || item.mediaKind == MediaKind.AUDIO) {
                    DropdownMenuItem(
                        text = { Text("Trim Clip") },
                        leadingIcon = { Icon(Icons.Rounded.ContentCut, contentDescription = null) },
                        onClick = { expanded = false; onTrim() }
                    )
                }
                if (item.mediaKind == MediaKind.VIDEO) {
                    DropdownMenuItem(
                        text = { Text("Extract Audio (M4A)") },
                        leadingIcon = { Icon(Icons.Rounded.MusicNote, contentDescription = null) },
                        onClick = { expanded = false; onExtractAudio() }
                    )
                }
                DropdownMenuItem(
                    text = { Text("Move to...") },
                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.DriveFileMove, contentDescription = null) },
                    onClick = { expanded = false; onMove() }
                )
            }
            DropdownMenuItem(
                text = { Text("Rename") },
                leadingIcon = { Icon(Icons.Rounded.DriveFileRenameOutline, contentDescription = null) },
                onClick = { expanded = false; onRename() }
            )
            DropdownMenuItem(
                text = { Text("Delete", color = CoralError) },
                leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = CoralError) },
                onClick = { expanded = false; onDelete() }
            )
        }
    }
}

private fun formatItemMeta(context: Context, item: LocalFileItem): String {
    if (item.isDirectory) return "${item.itemCount} items"
    val size = Formatter.formatShortFileSize(context, item.sizeBytes)
    val date = DateFormat.getDateInstance(DateFormat.SHORT).format(Date(item.lastModified))
    val folder = item.folderName.takeIf { it.isNotBlank() }?.let { " • $it" } ?: ""
    return "$size • $date$folder"
}

private fun shareFile(context: Context, storageHelper: StorageManagerHelper, item: LocalFileItem) {
    runCatching {
        val uri = storageHelper.getShareUri(item)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = item.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share ${item.name}"))
    }
}

private fun openExternalFile(context: Context, storageHelper: StorageManagerHelper, item: LocalFileItem) {
    runCatching {
        val uri = storageHelper.getShareUri(item)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, item.mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}

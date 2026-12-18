package com.example

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Bundle
import android.text.format.Formatter
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.FolderSpecial
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.ResumeBehavior
import com.example.data.local.ScreenFitMode
import com.example.data.model.DownloadStatus
import com.example.data.model.LocalFileItem
import com.example.data.model.MediaKind
import com.example.data.model.StorageTarget
import com.example.player.EqualizerSheet
import com.example.player.MiniPlayerBar
import com.example.player.VideoPlayerScreen
import com.example.player.playMediaUri
import com.example.player.rememberPlaybackController
import com.example.ui.browser.BrowserScreen
import com.example.ui.downloader.DownloaderScreen
import com.example.ui.files.FileManagerScreen
import com.example.ui.files.HomeCategory
import com.example.ui.settings.SettingsScreen
import com.example.ui.theme.AppThemeId
import com.example.ui.theme.FluxPlayTheme
import com.example.ui.viewmodel.MainViewModel
import com.example.ui.viewmodel.PendingDownloadRequest
import kotlinx.coroutines.launch

private enum class AppScreen {
    FILES_HOME,
    DOWNLOADER,
    BROWSER,
    SETTINGS
}

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()
    private var incomingSharedUrl by mutableStateOf<String?>(null)

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshVolumes()
        viewModel.refreshDeviceLibrary()
    }

    private val customFolderLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            viewModel.setCustomSafFolder(treeUri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleShareOrViewIntent(intent)

        val perms = viewModel.storageHelper.requiredRuntimePermissions()
        if (perms.isNotEmpty()) {
            permissionLauncher.launch(perms)
        }

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()

            LaunchedEffect(settings.themeId) {
                val style = if (settings.themeId.isDark) {
                    SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                } else {
                    SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }

            FluxPlayTheme(themeId = settings.themeId) {
                FluxPlayRoot(
                    viewModel = viewModel,
                    sharedUrl = incomingSharedUrl,
                    onConsumedSharedUrl = { incomingSharedUrl = null },
                    onPickCustomFolder = { customFolderLauncher.launch(null) },
                    onRequestMediaPermissions = {
                        val req = viewModel.storageHelper.requiredRuntimePermissions()
                        if (req.isNotEmpty()) permissionLauncher.launch(req)
                    },
                    onRequestAllFilesAccess = {
                        viewModel.storageHelper.createAllFilesAccessIntent()?.let { startActivity(it) }
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleShareOrViewIntent(intent)
    }

    private fun handleShareOrViewIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            Intent.ACTION_SEND -> {
                val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
                if (!sharedText.isNullOrBlank()) {
                    incomingSharedUrl = sharedText
                }
            }
            Intent.ACTION_VIEW -> {
                val uriStr = intent.dataString
                if (!uriStr.isNullOrBlank() && uriStr.startsWith("http")) {
                    incomingSharedUrl = uriStr
                }
            }
        }
    }
}

@Composable
private fun FluxPlayRoot(
    viewModel: MainViewModel,
    sharedUrl: String?,
    onConsumedSharedUrl: () -> Unit,
    onPickCustomFolder: () -> Unit,
    onRequestMediaPermissions: () -> Unit,
    onRequestAllFilesAccess: () -> Unit
) {
    var currentScreen by remember { mutableStateOf(AppScreen.FILES_HOME) }
    var selectedCategory by remember { mutableStateOf(HomeCategory.ALL) }
    var searchExpanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    var activePlayerTitle by remember { mutableStateOf<String?>(null) }
    var activePlayerUriKey by remember { mutableStateOf<String?>(null) }
    var activePlayerItemId by remember { mutableStateOf<String?>(null) }
    var activePlayerPlaylist by remember { mutableStateOf<List<LocalFileItem>>(emptyList()) }
    var activePlayerFolderLabel by remember { mutableStateOf("Playlist") }
    var activePlayerIsAudio by remember { mutableStateOf(false) }

    var showThemeDialog by remember { mutableStateOf(false) }
    var showEqDialog by remember { mutableStateOf(false) }

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val drawerScope = rememberCoroutineScope()
    val mainSnackbarHostState = remember { SnackbarHostState() }

    val urlInput by viewModel.urlInput.collectAsStateWithLifecycle()
    val analysisState by viewModel.analysisState.collectAsStateWithLifecycle()
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val volumes by viewModel.volumes.collectAsStateWithLifecycle()
    val fileBrowser by viewModel.fileBrowser.collectAsStateWithLifecycle()
    val playbackPositions by viewModel.playbackPositions.collectAsStateWithLifecycle()
    val editorBusy by viewModel.editorBusyMessage.collectAsStateWithLifecycle()
    val pendingDownloadPrompt by viewModel.pendingDownloadPrompt.collectAsStateWithLifecycle()

    val mediaController by rememberPlaybackController()
    val context = LocalContext.current

    val activeDownloadCount = remember(downloads) {
        downloads.count {
            it.status == DownloadStatus.DOWNLOADING ||
                it.status == DownloadStatus.MERGING ||
                it.status == DownloadStatus.QUEUED
        }
    }

    LaunchedEffect(sharedUrl) {
        if (!sharedUrl.isNullOrBlank()) {
            activePlayerTitle = null
            currentScreen = AppScreen.DOWNLOADER
            viewModel.analyzeUrl(sharedUrl)
            onConsumedSharedUrl()
        }
    }

    fun launchPlayer(
        uri: Uri,
        title: String,
        itemId: String? = uri.toString(),
        playlist: List<LocalFileItem> = emptyList(),
        folderLabel: String = "Playlist",
        isAudio: Boolean = false
    ) {
        val controller = mediaController ?: return
        controller.playMediaUri(context, uri, title)
        activePlayerUriKey = uri.toString()
        activePlayerTitle = title
        activePlayerItemId = itemId
        activePlayerPlaylist = playlist
        activePlayerFolderLabel = folderLabel
        activePlayerIsAudio = isAudio
    }

    LaunchedEffect(viewModel) {
        viewModel.downloadCompletionEvents.collect { event ->
            if (event.success) {
                val canPlay = event.outputPathOrUri != null &&
                    (event.mediaKind == MediaKind.VIDEO || event.mediaKind == MediaKind.AUDIO)
                val res = mainSnackbarHostState.showSnackbar(
                    message = "Download Complete (${event.qualityLabel}): ${event.title}",
                    actionLabel = if (canPlay) "Play" else "Queue",
                    duration = SnackbarDuration.Long
                )
                if (res == SnackbarResult.ActionPerformed) {
                    if (canPlay && event.outputPathOrUri != null) {
                        launchPlayer(
                            uri = viewModel.storageHelper.toPlayableUri(event.outputPathOrUri),
                            title = event.title,
                            playlist = emptyList(),
                            folderLabel = "Downloads",
                            isAudio = event.mediaKind == MediaKind.AUDIO
                        )
                    } else {
                        currentScreen = AppScreen.DOWNLOADER
                    }
                }
            } else {
                mainSnackbarHostState.showSnackbar(
                    message = event.message ?: "Download failed: ${event.title}",
                    duration = SnackbarDuration.Long
                )
            }
        }
    }

    if (activePlayerTitle != null) {
        val uriKey = activePlayerUriKey.orEmpty()
        val savedPos = playbackPositions[uriKey]?.positionMs ?: 0L
        VideoPlayerScreen(
            player = mediaController,
            title = activePlayerTitle.orEmpty(),
            initialFitMode = settings.defaultFitMode,
            resumeBehavior = settings.resumeBehavior,
            savedPositionMs = savedPos,
            playlistItems = activePlayerPlaylist,
            currentItemId = activePlayerItemId,
            folderLabel = activePlayerFolderLabel,
            storageHelper = viewModel.storageHelper,
            playbackPositions = playbackPositions,
            isAudioItem = activePlayerIsAudio,
            onSelectPlaylistItem = { nextItem ->
                launchPlayer(
                    uri = viewModel.storageHelper.toPlayableUri(nextItem.pathOrUri),
                    title = nextItem.name,
                    itemId = nextItem.id,
                    playlist = activePlayerPlaylist,
                    folderLabel = activePlayerFolderLabel,
                    isAudio = nextItem.mediaKind == MediaKind.AUDIO
                )
            },
            onSavePosition = { posMs, durMs ->
                viewModel.savePlaybackPosition(uriKey, posMs, durMs)
            },
            onClearPosition = {
                viewModel.clearPlaybackPosition(uriKey)
            },
            onFitModeChanged = viewModel::saveFitMode,
            onSaveEqSettings = viewModel::saveEqSettings,
            onEnterBackgroundPlay = {
                activePlayerTitle = null
            },
            onBack = {
                mediaController?.pause()
                activePlayerTitle = null
            }
        )
        return
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = currentScreen == AppScreen.FILES_HOME,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = MaterialTheme.colorScheme.surface,
                modifier = Modifier.width(304.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(30.dp)
                        )
                        Column {
                            Text("S Mediator", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Text(
                                text = "Media Player & Downloader",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                    Text(
                        text = "STORAGE EXPLORER",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )

                    volumes.forEach { vol ->
                        val icon = when (vol.target) {
                            StorageTarget.INTERNAL -> Icons.Rounded.Storage
                            StorageTarget.SD_CARD -> Icons.Rounded.SdStorage
                            StorageTarget.CUSTOM_SAF -> Icons.Rounded.FolderSpecial
                        }
                        val sub = when {
                            vol.target == StorageTarget.CUSTOM_SAF && !vol.isAvailable -> "Tap to pick folder"
                            vol.totalBytes > 0L -> "${Formatter.formatShortFileSize(context, vol.freeBytes)} free"
                            vol.isAvailable -> "Tap to browse"
                            else -> "Not inserted"
                        }
                        NavigationDrawerItem(
                            label = {
                                Column {
                                    Text(vol.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            },
                            icon = { Icon(icon, contentDescription = null) },
                            selected = false,
                            onClick = {
                                drawerScope.launch { drawerState.close() }
                                if (vol.target == StorageTarget.CUSTOM_SAF && !vol.isAvailable) {
                                    onPickCustomFolder()
                                } else if (vol.isAvailable) {
                                    viewModel.openStorageRoot(vol)
                                    selectedCategory = HomeCategory.FOLDERS
                                    currentScreen = AppScreen.FILES_HOME
                                }
                            },
                            modifier = Modifier.testTag("drawer_volume_${vol.target.name.lowercase()}")
                        )
                    }

                    NavigationDrawerItem(
                        label = { Text("S Mediator Downloads Folder") },
                        icon = { Icon(Icons.Rounded.FolderSpecial, contentDescription = null) },
                        selected = false,
                        onClick = {
                            drawerScope.launch { drawerState.close() }
                            viewModel.openFluxDownloadsFolder()
                            selectedCategory = HomeCategory.FOLDERS
                            currentScreen = AppScreen.FILES_HOME
                        },
                        modifier = Modifier.testTag("drawer_flux_downloads")
                    )

                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                    Text(
                        text = "DOWNLOADER & WEB",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )

                    NavigationDrawerItem(
                        label = { Text("Browse Social Media & Web") },
                        icon = { Icon(Icons.Rounded.Public, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                        selected = currentScreen == AppScreen.BROWSER,
                        onClick = {
                            drawerScope.launch { drawerState.close() }
                            currentScreen = AppScreen.BROWSER
                        },
                        modifier = Modifier.testTag("menu_open_browser")
                    )

                    NavigationDrawerItem(
                        label = { Text("Paste Link / URL Downloader") },
                        icon = { Icon(Icons.Rounded.Link, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                        selected = currentScreen == AppScreen.DOWNLOADER,
                        onClick = {
                            drawerScope.launch { drawerState.close() }
                            currentScreen = AppScreen.DOWNLOADER
                        },
                        modifier = Modifier.testTag("menu_open_downloader")
                    )

                    NavigationDrawerItem(
                        label = {
                            Text(
                                if (activeDownloadCount > 0) "Download Queue ($activeDownloadCount active)"
                                else "Download Queue (${downloads.size})"
                            )
                        },
                        icon = { Icon(Icons.Rounded.Download, contentDescription = null) },
                        selected = false,
                        onClick = {
                            drawerScope.launch { drawerState.close() }
                            currentScreen = AppScreen.DOWNLOADER
                        },
                        modifier = Modifier.testTag("menu_open_queue")
                    )

                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                    Text(
                        text = "SETTINGS & AUDIO",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )

                    NavigationDrawerItem(
                        label = {
                            Column {
                                Text("Settings")
                                Text(
                                    text = "${settings.speedLimit.label} • Wi-Fi ${settings.maxConcurrentWifi}x • ${settings.storageTarget.label}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        },
                        icon = { Icon(Icons.Rounded.Settings, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                        selected = currentScreen == AppScreen.SETTINGS,
                        onClick = {
                            drawerScope.launch { drawerState.close() }
                            currentScreen = AppScreen.SETTINGS
                        },
                        modifier = Modifier.testTag("drawer_settings_button")
                    )

                    NavigationDrawerItem(
                        label = {
                            Column {
                                Text("Theme")
                                Text(
                                    text = settings.themeId.displayName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        },
                        icon = { Icon(Icons.Rounded.Palette, contentDescription = null) },
                        selected = false,
                        onClick = {
                            drawerScope.launch { drawerState.close() }
                            showThemeDialog = true
                        },
                        modifier = Modifier.testTag("drawer_theme_button")
                    )

                    NavigationDrawerItem(
                        label = { Text("Equalizer & Sound Boost") },
                        icon = { Icon(Icons.Rounded.Equalizer, contentDescription = null) },
                        selected = false,
                        onClick = {
                            drawerScope.launch { drawerState.close() }
                            showEqDialog = true
                        },
                        modifier = Modifier.testTag("menu_equalizer")
                    )
                }
            }
        }
    ) {
        Scaffold(
            snackbarHost = { SnackbarHost(hostState = mainSnackbarHostState) },
            contentWindowInsets = WindowInsets.safeDrawing.only(
                WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal
            ),
            topBar = {
                if (currentScreen == AppScreen.FILES_HOME) {
                    CompactHomeHeader(
                        searchExpanded = searchExpanded,
                        searchQuery = searchQuery,
                        activeDownloadCount = activeDownloadCount,
                        onOpenDrawer = { drawerScope.launch { drawerState.open() } },
                        onToggleSearch = {
                            searchExpanded = !searchExpanded
                            if (!searchExpanded) searchQuery = ""
                        },
                        onSearchQueryChange = { searchQuery = it },
                        onOpenBrowser = { currentScreen = AppScreen.BROWSER },
                        onOpenDownloads = { currentScreen = AppScreen.DOWNLOADER }
                    )
                }
            },
            bottomBar = {
                MiniPlayerBar(
                    player = mediaController,
                    onOpenFullPlayer = { title ->
                        activePlayerUriKey = mediaController?.currentMediaItem?.localConfiguration?.uri?.toString()
                        activePlayerTitle = title
                    }
                )
            }
        ) { innerPadding ->
            Crossfade(
                targetState = currentScreen,
                label = "screen_crossfade",
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) { screen ->
                when (screen) {
                    AppScreen.FILES_HOME -> FileManagerScreen(
                        browserState = fileBrowser,
                        volumes = volumes,
                        storageHelper = viewModel.storageHelper,
                        selectedCategory = selectedCategory,
                        viewMode = settings.fileViewMode,
                        storageScopeFilter = settings.storageScopeFilter,
                        gridColumns = settings.gridColumns,
                        searchQuery = searchQuery,
                        playbackPositions = playbackPositions,
                        editorBusyMessage = editorBusy,
                        onSelectCategory = { selectedCategory = it },
                        onChangeViewMode = viewModel::setFileViewMode,
                        onChangeStorageScope = viewModel::setStorageScopeFilter,
                        onChangeGridColumns = viewModel::setGridColumns,
                        onOpenFolder = { path, isSaf -> viewModel.openFolder(path, isSaf) },
                        onOpenVolume = viewModel::openStorageRoot,
                        onNavigateUp = viewModel::navigateUpFolder,
                        onRefresh = viewModel::refreshCurrentFolder,
                        onCreateFolder = viewModel::createNewFolder,
                        onRenameItem = viewModel::renameFile,
                        onDeleteItem = viewModel::deleteFile,
                        onMoveItemToPath = viewModel::moveFileToPath,
                        onPlayMedia = { fileItem, playlist, folderLabel ->
                            launchPlayer(
                                uri = viewModel.storageHelper.toPlayableUri(fileItem.pathOrUri),
                                title = fileItem.name,
                                itemId = fileItem.id,
                                playlist = playlist,
                                folderLabel = folderLabel,
                                isAudio = fileItem.mediaKind == MediaKind.AUDIO
                            )
                        },
                        onTrimMedia = viewModel::trimMedia,
                        onExtractAudio = viewModel::extractAudioFromVideo,
                        onRequestMediaPermissions = onRequestMediaPermissions,
                        onRequestAllFilesAccess = onRequestAllFilesAccess,
                        onClearStatus = viewModel::clearFileStatus
                    )

                    AppScreen.DOWNLOADER -> Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .windowInsetsPadding(WindowInsets.statusBars)
                    ) {
                        DownloaderScreen(
                            urlInput = urlInput,
                            analysisState = analysisState,
                            downloads = downloads,
                            settings = settings,
                            volumes = volumes,
                            onUrlChange = viewModel::updateUrlInput,
                            onAnalyzeUrl = viewModel::analyzeUrl,
                            onDismissAnalysis = viewModel::dismissAnalysis,
                            onTogglePlaylistEntry = viewModel::togglePlaylistEntry,
                            onSelectAllPlaylist = viewModel::setAllPlaylistSelected,
                            onDownloadStream = viewModel::startSingleDownload,
                            onDownloadPlaylist = viewModel::startPlaylistDownload,
                            onSelectStorageTarget = viewModel::selectStorageTarget,
                            onPickCustomFolder = onPickCustomFolder,
                            onPauseTask = viewModel::pauseDownload,
                            onResumeTask = viewModel::resumeDownload,
                            onDeleteTask = viewModel::deleteDownload,
                            onClearCompleted = viewModel::clearCompletedDownloads,
                            onPlayCompletedTask = { task ->
                                val outPath = task.outputPathOrUri ?: return@DownloaderScreen
                                if (task.mediaKind == MediaKind.VIDEO || task.mediaKind == MediaKind.AUDIO) {
                                    launchPlayer(
                                        uri = viewModel.storageHelper.toPlayableUri(outPath),
                                        title = task.title,
                                        playlist = emptyList(),
                                        folderLabel = "Downloads",
                                        isAudio = task.mediaKind == MediaKind.AUDIO
                                    )
                                } else {
                                    currentScreen = AppScreen.FILES_HOME
                                }
                            },
                            onOpenBrowser = { currentScreen = AppScreen.BROWSER },
                            onBack = { currentScreen = AppScreen.FILES_HOME }
                        )
                    }

                    AppScreen.BROWSER -> Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .windowInsetsPadding(WindowInsets.statusBars)
                    ) {
                        BrowserScreen(
                            analysisState = analysisState,
                            onAnalyzeUrl = viewModel::analyzeUrl,
                            onAnalyzeYoutubeJson = viewModel::analyzeYoutubeJsonFromBrowser,
                            onCapturedStreamsReady = viewModel::presentCapturedMediaStreams,
                            onDismissAnalysis = viewModel::dismissAnalysis,
                            onTogglePlaylistEntry = viewModel::togglePlaylistEntry,
                            onSelectAllPlaylist = viewModel::setAllPlaylistSelected,
                            onDownloadStream = { media, stream ->
                                viewModel.startSingleDownload(media, stream)
                            },
                            onDownloadPlaylist = { media, selected ->
                                viewModel.startPlaylistDownload(media, selected)
                            },
                            onDownloadDetected = { item ->
                                viewModel.enqueueBrowserDownload(
                                    url = item.url,
                                    title = item.title,
                                    mimeType = item.mimeType,
                                    mediaKind = item.mediaKind,
                                    userAgent = item.userAgent
                                )
                            },
                            onStreamUrl = { streamUrl, streamTitle ->
                                launchPlayer(Uri.parse(streamUrl), streamTitle)
                            },
                            onOpenQueue = { currentScreen = AppScreen.DOWNLOADER },
                            onExitBrowser = { currentScreen = AppScreen.FILES_HOME },
                            activeDownloadCount = activeDownloadCount
                        )
                    }

                    AppScreen.SETTINGS -> Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .windowInsetsPadding(WindowInsets.statusBars)
                    ) {
                        SettingsScreen(
                            settings = settings,
                            volumes = volumes,
                            storageHelper = viewModel.storageHelper,
                            onSelectStorageTarget = viewModel::selectStorageTarget,
                            onPickCustomFolder = onPickCustomFolder,
                            onSetAskDownloadLocation = viewModel::setAskDownloadLocation,
                            onSetDownloadSpeedLimit = viewModel::setDownloadSpeedLimit,
                            onSetMaxConcurrentWifi = viewModel::setMaxConcurrentWifi,
                            onSetMaxConcurrentMobile = viewModel::setMaxConcurrentMobile,
                            onSetFileViewMode = viewModel::setFileViewMode,
                            onSetGridColumns = viewModel::setGridColumns,
                            onSetResumeBehavior = viewModel::setResumeBehavior,
                            onSetFitMode = viewModel::saveFitMode,
                            onSetThemeId = viewModel::setThemeId,
                            onOpenEqualizer = { showEqDialog = true },
                            onRequestMediaPermissions = onRequestMediaPermissions,
                            onRequestAllFilesAccess = onRequestAllFilesAccess,
                            onBack = { currentScreen = AppScreen.FILES_HOME }
                        )
                    }
                }
            }
        }
    }

    // Download Destination Prompt Dialog (when Ask every time is enabled in Settings)
    pendingDownloadPrompt?.let { req ->
        var rememberChoice by remember(req) { mutableStateOf(false) }
        val itemLabel = when (req) {
            is PendingDownloadRequest.SingleStream -> req.media.title
            is PendingDownloadRequest.Playlist -> "Playlist (${req.entries.size} videos)"
            is PendingDownloadRequest.Generic -> req.title
        }
        AlertDialog(
            onDismissRequest = viewModel::dismissPendingDownload,
            title = { Text("Choose Save Location") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = itemLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    volumes.forEach { vol ->
                        val icon = when (vol.target) {
                            StorageTarget.INTERNAL -> Icons.Rounded.Storage
                            StorageTarget.SD_CARD -> Icons.Rounded.SdStorage
                            StorageTarget.CUSTOM_SAF -> Icons.Rounded.FolderSpecial
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = vol.isAvailable || vol.target == StorageTarget.CUSTOM_SAF) {
                                    if (vol.target == StorageTarget.CUSTOM_SAF && !vol.isAvailable) {
                                        onPickCustomFolder()
                                    } else {
                                        viewModel.confirmPendingDownload(vol.target, rememberChoice)
                                    }
                                }
                                .testTag("prompt_dest_${vol.target.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(vol.title, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = if (vol.target == StorageTarget.CUSTOM_SAF && !vol.isAvailable) {
                                            "Tap to choose folder first"
                                        } else {
                                            vol.pathOrUri
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { rememberChoice = !rememberChoice }
                            .padding(vertical = 4.dp)
                    ) {
                        Checkbox(checked = rememberChoice, onCheckedChange = { rememberChoice = it })
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Remember choice & don't ask again",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = viewModel::dismissPendingDownload) { Text("Cancel") }
            }
        )
    }

    // 8-Theme Selector Dialog
    if (showThemeDialog) {
        AlertDialog(
            onDismissRequest = { showThemeDialog = false },
            title = { Text("Choose App Theme") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AppThemeId.entries.forEach { theme ->
                        val selected = settings.themeId == theme
                        Surface(
                            color = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.setThemeId(theme)
                                    showThemeDialog = false
                                }
                                .testTag("theme_option_${theme.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(theme.previewBg)
                                        .border(3.dp, theme.previewPrimary, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(theme.previewSecondary)
                                    )
                                }
                                Text(
                                    text = theme.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    modifier = Modifier.weight(1f)
                                )
                                if (selected) {
                                    Icon(
                                        Icons.Rounded.CheckCircle,
                                        contentDescription = "Selected",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showThemeDialog = false }) { Text("Close") }
            }
        )
    }

    if (showEqDialog) {
        EqualizerSheet(
            onDismiss = { showEqDialog = false },
            onSettingsChanged = viewModel::saveEqSettings
        )
    }
}

@Composable
private fun CompactHomeHeader(
    searchExpanded: Boolean,
    searchQuery: String,
    activeDownloadCount: Int,
    onOpenDrawer: () -> Unit,
    onToggleSearch: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onOpenBrowser: () -> Unit,
    onOpenDownloads: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.statusBars)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onOpenDrawer,
                modifier = Modifier.testTag("home_drawer_menu_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Menu,
                    contentDescription = "Open Menu"
                )
            }

            if (searchExpanded) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = { Text("Search files...") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 2.dp)
                )
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = "S Mediator",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            IconButton(
                onClick = onToggleSearch,
                modifier = Modifier.testTag("home_search_button")
            ) {
                Icon(
                    imageVector = if (searchExpanded) Icons.Rounded.Close else Icons.Rounded.Search,
                    contentDescription = if (searchExpanded) "Close Search" else "Search Files"
                )
            }

            IconButton(
                onClick = onOpenBrowser,
                modifier = Modifier.testTag("home_browser_shortcut")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Public,
                    contentDescription = "Social Media Downloader",
                    tint = MaterialTheme.colorScheme.primary
                )
            }

            IconButton(
                onClick = onOpenDownloads,
                modifier = Modifier.testTag("home_downloads_shortcut")
            ) {
                if (activeDownloadCount > 0) {
                    BadgedBox(
                        badge = {
                            Badge(containerColor = MaterialTheme.colorScheme.primary) {
                                Text("$activeDownloadCount")
                            }
                        }
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = "Downloads & Queue")
                    }
                } else {
                    Icon(Icons.Rounded.Download, contentDescription = "Downloads & Queue")
                }
            }
        }
    }
}

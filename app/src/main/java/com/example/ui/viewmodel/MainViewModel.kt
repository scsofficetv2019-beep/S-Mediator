package com.example.ui.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.FluxPlayApp
import com.example.data.local.DownloadSpeedLimit
import com.example.data.local.FileViewMode
import com.example.data.local.ResumeBehavior
import com.example.data.local.ScreenFitMode
import com.example.data.local.StorageScopeFilter
import com.example.data.local.UserSettings
import com.example.data.model.BrowserDetectedMedia
import com.example.data.model.DownloadTask
import com.example.data.model.ExtractedMedia
import com.example.data.model.LocalFileItem
import com.example.data.model.MediaKind
import com.example.data.model.PlaybackPosition
import com.example.data.model.PlaylistEntry
import com.example.data.model.StorageTarget
import com.example.data.model.StreamOption
import com.example.editor.MediaEditorHelper
import com.example.player.AudioEffectsManager
import com.example.storage.StorageManagerHelper
import com.example.storage.StorageVolumeInfo
import com.example.ui.theme.AppThemeId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

sealed interface AnalysisUiState {
    data object Idle : AnalysisUiState
    data class Loading(val url: String) : AnalysisUiState
    data class Ready(val media: ExtractedMedia) : AnalysisUiState
    data class Error(val message: String) : AnalysisUiState
}

sealed interface PendingDownloadRequest {
    data class SingleStream(val media: ExtractedMedia, val stream: StreamOption) : PendingDownloadRequest
    data class Playlist(val media: ExtractedMedia, val entries: List<PlaylistEntry>) : PendingDownloadRequest
    data class Generic(
        val url: String,
        val title: String,
        val mimeType: String,
        val mediaKind: MediaKind,
        val userAgent: String?
    ) : PendingDownloadRequest
}

data class FileBrowserState(
    val currentPath: String = "",
    val isSaf: Boolean = false,
    val breadcrumbs: List<Pair<String, Boolean>> = emptyList(),
    val items: List<LocalFileItem> = emptyList(),
    val libraryItems: List<LocalFileItem> = emptyList(),
    val isLoading: Boolean = false,
    val statusMessage: String? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as FluxPlayApp
    private val prefs = app.preferences
    private val playbackPositionDao = app.database.playbackPositionDao()
    val storageHelper: StorageManagerHelper = app.storageHelper
    private val downloadRepo = app.downloadRepository

    val settings: StateFlow<UserSettings> = prefs.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = UserSettings()
    )

    val downloads: StateFlow<List<DownloadTask>> = downloadRepo.allDownloads.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val downloadCompletionEvents = downloadRepo.completionEvents

    val playbackPositions: StateFlow<Map<String, PlaybackPosition>> = playbackPositionDao.observeAll()
        .map { list -> list.associateBy { it.uriKey } }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyMap()
        )

    private val _urlInput = MutableStateFlow("")
    val urlInput: StateFlow<String> = _urlInput.asStateFlow()

    private val _analysisState = MutableStateFlow<AnalysisUiState>(AnalysisUiState.Idle)
    val analysisState: StateFlow<AnalysisUiState> = _analysisState.asStateFlow()

    private val _volumes = MutableStateFlow<List<StorageVolumeInfo>>(emptyList())
    val volumes: StateFlow<List<StorageVolumeInfo>> = _volumes.asStateFlow()

    private val _fileBrowser = MutableStateFlow(FileBrowserState())
    val fileBrowser: StateFlow<FileBrowserState> = _fileBrowser.asStateFlow()

    private val _editorBusyMessage = MutableStateFlow<String?>(null)
    val editorBusyMessage: StateFlow<String?> = _editorBusyMessage.asStateFlow()

    private val _pendingDownloadPrompt = MutableStateFlow<PendingDownloadRequest?>(null)
    val pendingDownloadPrompt: StateFlow<PendingDownloadRequest?> = _pendingDownloadPrompt.asStateFlow()

    init {
        viewModelScope.launch {
            val s = prefs.settingsFlow.first()
            AudioEffectsManager.applySavedSettings(
                s.eqPresetIndex,
                s.eqBandLevelsCsv,
                s.soundBoostPercent
            )
            refreshVolumes()
            openDefaultFolder()
        }
        viewModelScope.launch {
            var prevCompletedCount = 0
            downloadRepo.allDownloads.collect { list ->
                val doneCount = list.count { it.status == com.example.data.model.DownloadStatus.COMPLETED }
                if (doneCount != prevCompletedCount) {
                    prevCompletedCount = doneCount
                    refreshCurrentFolder()
                }
            }
        }
    }

    fun updateUrlInput(value: String) {
        _urlInput.value = value
    }

    fun analyzeUrl(rawUrl: String) {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return
        _urlInput.value = trimmed
        _analysisState.value = AnalysisUiState.Loading(trimmed)
        viewModelScope.launch {
            val result = downloadRepo.extractor.analyzeUrl(trimmed)
            _analysisState.value = result.fold(
                onSuccess = { AnalysisUiState.Ready(it) },
                onFailure = { AnalysisUiState.Error(it.message ?: "Unable to extract media from URL") }
            )
        }
    }

    fun dismissAnalysis() {
        _analysisState.value = AnalysisUiState.Idle
    }

    fun analyzeYoutubeJsonFromBrowser(
        pageUrl: String,
        jsonText: String,
        fallbackToAnalyze: Boolean = true
    ) {
        viewModelScope.launch {
            val extracted = withContext(Dispatchers.IO) {
                downloadRepo.extractor.parseYoutubeJsonFromPage(pageUrl, jsonText)
            }
            if (extracted != null && extracted.streams.isNotEmpty()) {
                _analysisState.value = AnalysisUiState.Ready(extracted)
            } else if (fallbackToAnalyze) {
                analyzeUrl(pageUrl)
            } else {
                _analysisState.value = AnalysisUiState.Error(
                    "Could not extract streams directly. Play the video in the browser to capture live playback."
                )
            }
        }
    }

    fun presentCapturedMediaStreams(
        pageUrl: String,
        title: String,
        captured: List<BrowserDetectedMedia>
    ) {
        val video = captured.firstOrNull { it.mediaKind == MediaKind.VIDEO }
        val audio = captured.firstOrNull { it.mediaKind == MediaKind.AUDIO }
        val options = buildList {
            if (video != null && audio != null) {
                add(
                    StreamOption(
                        id = "wv_merged",
                        label = "HD Video + Audio Merged (MP4)",
                        qualityRank = 1080,
                        extension = "mp4",
                        mimeType = "video/mp4",
                        videoUrl = video.url,
                        audioUrl = audio.url,
                        userAgent = video.userAgent,
                        requiresMerge = true,
                        mediaKind = MediaKind.VIDEO
                    )
                )
            }
            captured.forEachIndexed { i, item ->
                val ext = if (item.mediaKind == MediaKind.AUDIO) "m4a" else "mp4"
                add(
                    StreamOption(
                        id = "wv_$i",
                        label = "${item.qualityHint.ifBlank { item.mediaKind.name }} (${ext.uppercase()})",
                        qualityRank = 720 - i,
                        extension = ext,
                        mimeType = item.mimeType,
                        videoUrl = item.url,
                        userAgent = item.userAgent,
                        mediaKind = item.mediaKind
                    )
                )
            }
        }
        if (options.isNotEmpty()) {
            _analysisState.value = AnalysisUiState.Ready(
                ExtractedMedia(
                    sourceUrl = pageUrl,
                    title = title.ifBlank { "YouTube Video" },
                    siteName = "Browser Capture",
                    streams = options
                )
            )
        }
    }

    fun togglePlaylistEntry(entryId: String) {
        val current = _analysisState.value as? AnalysisUiState.Ready ?: return
        val updated = current.media.playlistEntries.map {
            if (it.id == entryId) it.copy(selected = !it.selected) else it
        }
        _analysisState.value = AnalysisUiState.Ready(current.media.copy(playlistEntries = updated))
    }

    fun setAllPlaylistSelected(selected: Boolean) {
        val current = _analysisState.value as? AnalysisUiState.Ready ?: return
        val updated = current.media.playlistEntries.map { it.copy(selected = selected) }
        _analysisState.value = AnalysisUiState.Ready(current.media.copy(playlistEntries = updated))
    }

    fun startSingleDownload(media: ExtractedMedia, stream: StreamOption) {
        val currentSettings = settings.value
        if (currentSettings.askDownloadLocation) {
            _analysisState.value = AnalysisUiState.Idle
            _pendingDownloadPrompt.value = PendingDownloadRequest.SingleStream(media, stream)
            return
        }
        executeSingleDownload(media, stream, currentSettings.storageTarget, currentSettings.customTreeUri)
    }

    private fun executeSingleDownload(
        media: ExtractedMedia,
        stream: StreamOption,
        target: StorageTarget,
        customTreeUri: String?
    ) {
        viewModelScope.launch {
            downloadRepo.enqueueDownload(
                title = media.title,
                sourceUrl = media.sourceUrl,
                stream = stream,
                storageTarget = target,
                customTreeUri = customTreeUri,
                thumbnailUrl = media.thumbnailUrl
            )
            _analysisState.value = AnalysisUiState.Idle
        }
    }

    fun startPlaylistDownload(media: ExtractedMedia, selectedEntries: List<PlaylistEntry>) {
        val currentSettings = settings.value
        if (currentSettings.askDownloadLocation) {
            _analysisState.value = AnalysisUiState.Idle
            _pendingDownloadPrompt.value = PendingDownloadRequest.Playlist(media, selectedEntries)
            return
        }
        executePlaylistDownload(selectedEntries, currentSettings.storageTarget, currentSettings.customTreeUri)
    }

    private fun executePlaylistDownload(
        selectedEntries: List<PlaylistEntry>,
        target: StorageTarget,
        customTreeUri: String?
    ) {
        _analysisState.value = AnalysisUiState.Idle
        viewModelScope.launch {
            for (entry in selectedEntries) {
                if (!entry.directStreamUrl.isNullOrBlank()) {
                    downloadRepo.enqueueGenericUrl(
                        url = entry.directStreamUrl,
                        title = entry.title,
                        mimeType = "video/mp4",
                        mediaKind = MediaKind.VIDEO,
                        storageTarget = target,
                        customTreeUri = customTreeUri
                    )
                } else {
                    val extracted = downloadRepo.extractor.analyzeUrl(entry.pageUrl).getOrNull()
                    val bestStream = extracted?.streams?.firstOrNull { it.mediaKind == MediaKind.VIDEO }
                        ?: extracted?.streams?.firstOrNull()
                    if (extracted != null && bestStream != null) {
                        downloadRepo.enqueueDownload(
                            title = extracted.title,
                            sourceUrl = entry.pageUrl,
                            stream = bestStream,
                            storageTarget = target,
                            customTreeUri = customTreeUri,
                            thumbnailUrl = entry.thumbnailUrl
                        )
                    }
                }
            }
        }
    }

    fun enqueueBrowserDownload(
        url: String,
        title: String,
        mimeType: String,
        mediaKind: MediaKind,
        userAgent: String? = null
    ) {
        val s = settings.value
        if (s.askDownloadLocation) {
            _pendingDownloadPrompt.value = PendingDownloadRequest.Generic(url, title, mimeType, mediaKind, userAgent)
            return
        }
        executeGenericDownload(url, title, mimeType, mediaKind, userAgent, s.storageTarget, s.customTreeUri)
    }

    private fun executeGenericDownload(
        url: String,
        title: String,
        mimeType: String,
        mediaKind: MediaKind,
        userAgent: String?,
        target: StorageTarget,
        customTreeUri: String?
    ) {
        viewModelScope.launch {
            downloadRepo.enqueueGenericUrl(
                url = url,
                title = title,
                mimeType = mimeType,
                mediaKind = mediaKind,
                storageTarget = target,
                customTreeUri = customTreeUri,
                userAgent = userAgent
            )
        }
    }

    fun confirmPendingDownload(chosenTarget: StorageTarget, rememberAsDefault: Boolean) {
        val req = _pendingDownloadPrompt.value ?: return
        _pendingDownloadPrompt.value = null
        val customUri = settings.value.customTreeUri
        if (rememberAsDefault) {
            viewModelScope.launch {
                prefs.setStorageTarget(chosenTarget)
                prefs.setAskDownloadLocation(false)
                refreshVolumes()
            }
        }
        when (req) {
            is PendingDownloadRequest.SingleStream ->
                executeSingleDownload(req.media, req.stream, chosenTarget, customUri)
            is PendingDownloadRequest.Playlist ->
                executePlaylistDownload(req.entries, chosenTarget, customUri)
            is PendingDownloadRequest.Generic ->
                executeGenericDownload(req.url, req.title, req.mimeType, req.mediaKind, req.userAgent, chosenTarget, customUri)
        }
    }

    fun dismissPendingDownload() {
        _pendingDownloadPrompt.value = null
    }

    fun pauseDownload(taskId: Long) = downloadRepo.pauseTask(taskId)
    fun resumeDownload(taskId: Long) = downloadRepo.startTask(taskId)
    fun deleteDownload(task: DownloadTask) = downloadRepo.deleteTask(task)
    fun clearCompletedDownloads() {
        viewModelScope.launch { downloadRepo.clearCompleted() }
    }

    fun selectStorageTarget(target: StorageTarget) {
        viewModelScope.launch {
            prefs.setStorageTarget(target)
            refreshVolumes()
        }
    }

    fun setCustomSafFolder(treeUri: Uri) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching { getApplication<Application>().contentResolver.takePersistableUriPermission(treeUri, flags) }
        val doc = DocumentFile.fromTreeUri(getApplication(), treeUri)
        val label = doc?.name ?: "Custom Folder"
        viewModelScope.launch {
            prefs.setCustomFolder(treeUri.toString(), label)
            refreshVolumes()
        }
    }

    fun refreshVolumes() {
        val s = settings.value
        viewModelScope.launch {
            val vols = withContext(Dispatchers.IO) {
                storageHelper.getStorageVolumes(s.customTreeUri, s.customTreeLabel)
            }
            _volumes.value = vols
        }
    }

    fun saveFitMode(mode: ScreenFitMode) {
        viewModelScope.launch { prefs.setDefaultFitMode(mode) }
    }

    fun setThemeId(themeId: AppThemeId) {
        viewModelScope.launch { prefs.setThemeId(themeId) }
    }

    fun setFileViewMode(viewMode: FileViewMode) {
        viewModelScope.launch { prefs.setFileViewMode(viewMode) }
    }

    fun setResumeBehavior(behavior: ResumeBehavior) {
        viewModelScope.launch { prefs.setResumeBehavior(behavior) }
    }

    fun setAskDownloadLocation(ask: Boolean) {
        viewModelScope.launch { prefs.setAskDownloadLocation(ask) }
    }

    fun setDownloadSpeedLimit(limit: DownloadSpeedLimit) {
        viewModelScope.launch { prefs.setDownloadSpeedLimit(limit) }
    }

    fun setMaxConcurrentWifi(count: Int) {
        viewModelScope.launch { prefs.setMaxConcurrentWifi(count) }
    }

    fun setMaxConcurrentMobile(count: Int) {
        viewModelScope.launch { prefs.setMaxConcurrentMobile(count) }
    }

    fun setGridColumns(cols: Int) {
        viewModelScope.launch { prefs.setGridColumns(cols) }
    }

    fun setStorageScopeFilter(scope: StorageScopeFilter) {
        viewModelScope.launch { prefs.setStorageScopeFilter(scope) }
    }

    fun savePlaybackPosition(uriKey: String, positionMs: Long, durationMs: Long) {
        if (uriKey.isBlank() || durationMs <= 0L) return
        viewModelScope.launch {
            if (positionMs >= (durationMs - 4000L).coerceAtLeast(1000L)) {
                playbackPositionDao.deleteByUri(uriKey)
            } else if (positionMs > 2000L) {
                playbackPositionDao.upsert(
                    PlaybackPosition(
                        uriKey = uriKey,
                        positionMs = positionMs,
                        durationMs = durationMs
                    )
                )
            }
        }
    }

    fun clearPlaybackPosition(uriKey: String) {
        if (uriKey.isBlank()) return
        viewModelScope.launch { playbackPositionDao.deleteByUri(uriKey) }
    }

    fun saveEqSettings(presetIndex: Int, bands: List<Int>, boostPct: Int) {
        viewModelScope.launch {
            prefs.setEqSettings(presetIndex, bands)
            prefs.setSoundBoostPercent(boostPct)
        }
    }

    // --- File Manager Operations ---

    fun openDefaultFolder() {
        val rootPath = storageHelper.getInternalFluxDir().absolutePath
        openFolder(rootPath, isSaf = false, resetTrail = true)
        refreshDeviceLibrary()
    }

    fun openFluxDownloadsFolder() {
        val rootPath = storageHelper.getInternalFluxDir().absolutePath
        openFolder(rootPath, isSaf = false, resetTrail = true)
    }

    fun openStorageRoot(volume: StorageVolumeInfo) {
        if (!volume.isAvailable) return
        val isSaf = volume.target == StorageTarget.CUSTOM_SAF
        val browsePath = volume.browseRootPath.ifBlank { volume.pathOrUri }
        openFolder(browsePath, isSaf = isSaf, resetTrail = true)
    }

    fun openFolder(pathOrUri: String, isSaf: Boolean, resetTrail: Boolean = false) {
        viewModelScope.launch {
            _fileBrowser.update { it.copy(isLoading = true, statusMessage = null) }
            val items = storageHelper.listFilesInPath(pathOrUri, isSaf)
            _fileBrowser.update { state ->
                val trail = if (resetTrail) {
                    listOf(pathOrUri to isSaf)
                } else {
                    state.breadcrumbs + (pathOrUri to isSaf)
                }
                state.copy(
                    currentPath = pathOrUri,
                    isSaf = isSaf,
                    breadcrumbs = trail,
                    items = items,
                    isLoading = false
                )
            }
        }
    }

    fun navigateUpFolder(): Boolean {
        val trail = _fileBrowser.value.breadcrumbs
        if (trail.size <= 1) return false
        val parentTrail = trail.dropLast(1)
        val (parentPath, parentSaf) = parentTrail.last()
        viewModelScope.launch {
            _fileBrowser.update { it.copy(isLoading = true) }
            val items = storageHelper.listFilesInPath(parentPath, parentSaf)
            _fileBrowser.update {
                it.copy(
                    currentPath = parentPath,
                    isSaf = parentSaf,
                    breadcrumbs = parentTrail,
                    items = items,
                    isLoading = false
                )
            }
        }
        return true
    }

    fun refreshCurrentFolder() {
        val cur = _fileBrowser.value
        if (cur.currentPath.isNotBlank()) {
            viewModelScope.launch {
                val items = storageHelper.listFilesInPath(cur.currentPath, cur.isSaf)
                _fileBrowser.update { it.copy(items = items) }
            }
        }
        refreshDeviceLibrary()
    }

    fun refreshDeviceLibrary() {
        viewModelScope.launch {
            val lib = storageHelper.queryDeviceMediaLibrary()
            _fileBrowser.update { it.copy(libraryItems = lib) }
        }
    }

    fun createNewFolder(name: String) {
        val cur = _fileBrowser.value
        viewModelScope.launch {
            val ok = storageHelper.createFolder(cur.currentPath, cur.isSaf, name)
            _fileBrowser.update {
                it.copy(statusMessage = if (ok) "Folder created" else "Could not create folder")
            }
            refreshCurrentFolder()
        }
    }

    fun renameFile(item: LocalFileItem, newName: String) {
        viewModelScope.launch {
            val ok = storageHelper.renameItem(item, newName)
            _fileBrowser.update {
                it.copy(statusMessage = if (ok) "Renamed to $newName" else "Rename failed")
            }
            refreshCurrentFolder()
        }
    }

    fun deleteFile(item: LocalFileItem) {
        viewModelScope.launch {
            val ok = storageHelper.deleteItem(item)
            _fileBrowser.update {
                it.copy(statusMessage = if (ok) "Deleted ${item.name}" else "Delete failed")
            }
            refreshCurrentFolder()
        }
    }

    fun moveFileToVolume(item: LocalFileItem, destVolume: StorageVolumeInfo) {
        if (!destVolume.isAvailable) return
        val destPath = destVolume.pathOrUri
        moveFileToPath(item, destPath, destVolume.target == StorageTarget.CUSTOM_SAF, destVolume.title)
    }

    fun moveFileToPath(
        item: LocalFileItem,
        destDirPath: String,
        destIsSaf: Boolean,
        destLabel: String = "selected folder"
    ) {
        viewModelScope.launch {
            val ok = storageHelper.moveItemToDirectory(
                item = item,
                destDirPath = destDirPath,
                destIsSaf = destIsSaf
            )
            _fileBrowser.update {
                it.copy(statusMessage = if (ok) "Moved to $destLabel" else "Move failed")
            }
            refreshCurrentFolder()
        }
    }

    fun trimMedia(item: LocalFileItem, startMs: Long, endMs: Long) {
        val s = settings.value
        viewModelScope.launch {
            _editorBusyMessage.value = "Trimming ${item.name}..."
            val ext = item.name.substringAfterLast('.', "mp4")
            val base = item.name.substringBeforeLast('.')
            val outName = "${base}_trim.$ext"
            val tempOut = File(app.cacheDir, "edit_${System.currentTimeMillis()}.$ext")
            val res = MediaEditorHelper.trimMedia(
                context = app,
                inputUri = storageHelper.toPlayableUri(item.pathOrUri),
                outputFile = tempOut,
                startMs = startMs,
                endMs = endMs
            )
            res.fold(
                onSuccess = { file ->
                    storageHelper.saveTempFileToTarget(
                        tempFile = file,
                        fileName = outName,
                        mimeType = item.mimeType,
                        mediaKind = item.mediaKind,
                        target = s.storageTarget,
                        customTreeUri = s.customTreeUri
                    )
                    _fileBrowser.update { it.copy(statusMessage = "Saved trimmed clip: $outName") }
                    refreshCurrentFolder()
                },
                onFailure = { err ->
                    _fileBrowser.update { it.copy(statusMessage = "Trim error: ${err.message}") }
                }
            )
            _editorBusyMessage.value = null
        }
    }

    fun extractAudioFromVideo(item: LocalFileItem) {
        val s = settings.value
        viewModelScope.launch {
            _editorBusyMessage.value = "Extracting audio from ${item.name}..."
            val base = item.name.substringBeforeLast('.')
            val outName = "${base}_audio.m4a"
            val tempOut = File(app.cacheDir, "audio_${System.currentTimeMillis()}.m4a")
            val res = MediaEditorHelper.extractAudio(
                context = app,
                inputUri = storageHelper.toPlayableUri(item.pathOrUri),
                outputFile = tempOut
            )
            res.fold(
                onSuccess = { file ->
                    storageHelper.saveTempFileToTarget(
                        tempFile = file,
                        fileName = outName,
                        mimeType = "audio/mp4",
                        mediaKind = MediaKind.AUDIO,
                        target = s.storageTarget,
                        customTreeUri = s.customTreeUri
                    )
                    _fileBrowser.update { it.copy(statusMessage = "Extracted audio: $outName") }
                    refreshCurrentFolder()
                },
                onFailure = { err ->
                    _fileBrowser.update { it.copy(statusMessage = "Extract error: ${err.message}") }
                }
            )
            _editorBusyMessage.value = null
        }
    }

    fun clearFileStatus() {
        _fileBrowser.update { it.copy(statusMessage = null) }
    }
}

package com.example.storage

import android.Manifest
import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import android.webkit.MimeTypeMap
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import com.example.data.model.LocalFileItem
import com.example.data.model.MediaKind
import com.example.data.model.StorageTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

data class StorageVolumeInfo(
    val target: StorageTarget,
    val title: String,
    val pathOrUri: String,
    val browseRootPath: String,
    val freeBytes: Long,
    val totalBytes: Long,
    val isAvailable: Boolean
)

class StorageManagerHelper(private val context: Context) {

    fun requiredRuntimePermissions(): Array<String> {
        val perms = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.READ_MEDIA_VIDEO)
            perms.add(Manifest.permission.READ_MEDIA_AUDIO)
            perms.add(Manifest.permission.READ_MEDIA_IMAGES)
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        } else if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.Q) {
            perms.add(Manifest.permission.READ_EXTERNAL_STORAGE)
            perms.add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            perms.add(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        return perms.toTypedArray()
    }

    fun hasMediaReadPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_VIDEO) ==
                PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) ==
                PackageManager.PERMISSION_GRANTED
        }
    }

    fun hasAllFilesAccess(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            hasMediaReadPermission()
        }
    }

    fun createAllFilesAccessIntent(): Intent? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:${context.packageName}")
            )
        } else null
    }

    fun getInternalBrowseRoot(): File {
        val extRoot = Environment.getExternalStorageDirectory()
        if (extRoot.exists() && extRoot.canRead()) return extRoot
        return getInternalFluxDir()
    }

    fun getExternalSdBrowseRoot(): File? {
        val dirs = ContextCompat.getExternalFilesDirs(context, null)
        val removable = dirs.drop(1).firstOrNull { dir ->
            dir != null && runCatching { Environment.isExternalStorageRemovable(dir) }.getOrDefault(false)
        } ?: dirs.drop(1).firstOrNull() ?: return null

        // Resolve volume root (/storage/XXXX-XXXX) if readable, else app-scoped SD root
        val abs = removable.absolutePath
        val androidIdx = abs.indexOf("/Android/")
        if (androidIdx > 0) {
            val volRoot = File(abs.substring(0, androidIdx))
            if (volRoot.exists() && volRoot.canRead()) return volRoot
        }
        return removable
    }

    fun getInternalFluxDir(): File {
        val publicDownloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val candidate = File(publicDownloads, "FluxPlay")
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || hasAllFilesAccess()) {
            if (!candidate.exists()) candidate.mkdirs()
            if (candidate.exists() && candidate.canWrite()) return candidate
        }
        val appDir = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "FluxPlay")
        if (!appDir.exists()) appDir.mkdirs()
        return appDir
    }

    fun getExternalSdFluxDir(): File? {
        val dirs = ContextCompat.getExternalFilesDirs(context, Environment.DIRECTORY_DOWNLOADS)
        val removable = dirs.drop(1).firstOrNull { dir ->
            dir != null && runCatching { Environment.isExternalStorageRemovable(dir) }.getOrDefault(false)
        } ?: dirs.drop(1).firstOrNull() ?: return null

        val sdDir = File(removable, "FluxPlay")
        if (!sdDir.exists()) sdDir.mkdirs()
        return sdDir
    }

    fun getStorageVolumes(customTreeUri: String?, customLabel: String?): List<StorageVolumeInfo> {
        val internalFlux = getInternalFluxDir()
        val internalBrowse = getInternalBrowseRoot()
        val sdFlux = getExternalSdFluxDir()
        val sdBrowse = getExternalSdBrowseRoot()
        val volumes = mutableListOf(
            StorageVolumeInfo(
                target = StorageTarget.INTERNAL,
                title = "Internal Storage",
                pathOrUri = internalFlux.absolutePath,
                browseRootPath = internalBrowse.absolutePath,
                freeBytes = internalBrowse.usableSpace,
                totalBytes = internalBrowse.totalSpace,
                isAvailable = true
            ),
            StorageVolumeInfo(
                target = StorageTarget.SD_CARD,
                title = "External SD Card",
                pathOrUri = sdFlux?.absolutePath ?: "Not detected",
                browseRootPath = sdBrowse?.absolutePath ?: "",
                freeBytes = sdBrowse?.usableSpace ?: 0L,
                totalBytes = sdBrowse?.totalSpace ?: 0L,
                isAvailable = sdBrowse != null
            )
        )
        val customDoc = customTreeUri?.let {
            runCatching { DocumentFile.fromTreeUri(context, Uri.parse(it)) }.getOrNull()
        }
        volumes.add(
            StorageVolumeInfo(
                target = StorageTarget.CUSTOM_SAF,
                title = customLabel ?: "Custom Folder",
                pathOrUri = customTreeUri ?: "Tap to choose folder",
                browseRootPath = customTreeUri ?: "",
                freeBytes = 0L,
                totalBytes = 0L,
                isAvailable = customDoc?.canWrite() == true
            )
        )
        return volumes
    }

    suspend fun saveTempFileToTarget(
        tempFile: File,
        fileName: String,
        mimeType: String,
        mediaKind: MediaKind,
        target: StorageTarget,
        customTreeUri: String?
    ): String = withContext(Dispatchers.IO) {
        val safeName = sanitizeFileName(fileName)
        when (target) {
            StorageTarget.CUSTOM_SAF -> {
                val treeUri = customTreeUri?.let { Uri.parse(it) }
                    ?: throw IllegalStateException("Custom folder not selected")
                val treeDoc = DocumentFile.fromTreeUri(context, treeUri)
                    ?: throw IllegalStateException("Cannot access custom folder")
                val uniqueName = ensureUniqueDocName(treeDoc, safeName)
                val outDoc = treeDoc.createFile(mimeType, uniqueName)
                    ?: throw IllegalStateException("Failed to create file in custom folder")
                context.contentResolver.openOutputStream(outDoc.uri)?.use { out ->
                    FileInputStream(tempFile).use { input -> input.copyTo(out) }
                } ?: throw IllegalStateException("Cannot open custom output stream")
                tempFile.delete()
                outDoc.uri.toString()
            }

            StorageTarget.SD_CARD -> {
                val sdDir = getExternalSdFluxDir() ?: getInternalFluxDir()
                val dest = uniqueFile(sdDir, safeName)
                FileInputStream(tempFile).use { input ->
                    FileOutputStream(dest).use { out -> input.copyTo(out) }
                }
                tempFile.delete()
                dest.absolutePath
            }

            StorageTarget.INTERNAL -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !hasAllFilesAccess()) {
                    val collection = when (mediaKind) {
                        MediaKind.VIDEO -> MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                        MediaKind.AUDIO -> MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                        MediaKind.IMAGE -> MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                        else -> MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                    }
                    val relativePath = when (mediaKind) {
                        MediaKind.VIDEO -> "${Environment.DIRECTORY_MOVIES}/FluxPlay"
                        MediaKind.AUDIO -> "${Environment.DIRECTORY_MUSIC}/FluxPlay"
                        MediaKind.IMAGE -> "${Environment.DIRECTORY_PICTURES}/FluxPlay"
                        else -> "${Environment.DIRECTORY_DOWNLOADS}/FluxPlay"
                    }
                    val values = ContentValues().apply {
                        put(MediaStore.MediaColumns.DISPLAY_NAME, safeName)
                        put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                        put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                        put(MediaStore.MediaColumns.IS_PENDING, 1)
                    }
                    val resolver = context.contentResolver
                    val uri = resolver.insert(collection, values)
                    if (uri != null) {
                        resolver.openOutputStream(uri)?.use { out ->
                            FileInputStream(tempFile).use { input -> input.copyTo(out) }
                        }
                        values.clear()
                        values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                        resolver.update(uri, values, null, null)
                        tempFile.delete()
                        return@withContext uri.toString()
                    }
                }
                val dir = getInternalFluxDir()
                val dest = uniqueFile(dir, safeName)
                FileInputStream(tempFile).use { input ->
                    FileOutputStream(dest).use { out -> input.copyTo(out) }
                }
                tempFile.delete()
                dest.absolutePath
            }
        }
    }

    private fun resolveStorageSource(pathOrUri: String, isSaf: Boolean): StorageTarget {
        if (isSaf) return StorageTarget.CUSTOM_SAF
        val sdRoot = getExternalSdBrowseRoot()?.absolutePath
        if (!sdRoot.isNullOrBlank() && pathOrUri.startsWith(sdRoot)) {
            return StorageTarget.SD_CARD
        }
        val sdFlux = getExternalSdFluxDir()?.absolutePath
        if (!sdFlux.isNullOrBlank() && pathOrUri.startsWith(sdFlux)) {
            return StorageTarget.SD_CARD
        }
        return StorageTarget.INTERNAL
    }

    suspend fun listFilesInPath(pathOrUri: String, isSaf: Boolean): List<LocalFileItem> =
        withContext(Dispatchers.IO) {
            if (isSaf) {
                val doc = DocumentFile.fromTreeUri(context, Uri.parse(pathOrUri)) ?: return@withContext emptyList()
                val parentName = doc.name ?: "Folder"
                doc.listFiles().mapNotNull { child ->
                    val name = child.name ?: return@mapNotNull null
                    val mime = child.type ?: guessMimeType(name)
                    LocalFileItem(
                        id = child.uri.toString(),
                        name = name,
                        pathOrUri = child.uri.toString(),
                        isDirectory = child.isDirectory,
                        isSafDocument = true,
                        sizeBytes = if (child.isDirectory) 0L else child.length(),
                        lastModified = child.lastModified(),
                        mimeType = mime,
                        mediaKind = classifyMediaKind(name, mime),
                        itemCount = if (child.isDirectory) child.listFiles().size else 0,
                        folderName = parentName,
                        folderPath = pathOrUri,
                        storageSource = StorageTarget.CUSTOM_SAF
                    )
                }.sortedWith(compareByDescending<LocalFileItem> { it.isDirectory }.thenBy { it.name.lowercase() })
            } else {
                val dir = File(pathOrUri)
                if (!dir.exists() || !dir.isDirectory) return@withContext emptyList()
                val files = dir.listFiles()?.filter { !it.name.startsWith(".") } ?: return@withContext emptyList()
                val src = resolveStorageSource(dir.absolutePath, false)
                files.map { file ->
                    val mime = guessMimeType(file.name)
                    LocalFileItem(
                        id = file.absolutePath,
                        name = file.name,
                        pathOrUri = file.absolutePath,
                        isDirectory = file.isDirectory,
                        isSafDocument = false,
                        sizeBytes = if (file.isDirectory) 0L else file.length(),
                        lastModified = file.lastModified(),
                        mimeType = mime,
                        mediaKind = classifyMediaKind(file.name, mime),
                        itemCount = if (file.isDirectory) (file.listFiles()?.count { !it.name.startsWith(".") } ?: 0) else 0,
                        folderName = dir.name.ifBlank { "Storage" },
                        folderPath = dir.absolutePath,
                        storageSource = src
                    )
                }.sortedWith(compareByDescending<LocalFileItem> { it.isDirectory }.thenByDescending { it.lastModified })
            }
        }

    suspend fun queryDeviceMediaLibrary(): List<LocalFileItem> = withContext(Dispatchers.IO) {
        val results = mutableListOf<LocalFileItem>()
        val seenIds = HashSet<String>()
        val sdRootPath = getExternalSdBrowseRoot()?.absolutePath

        val hasPerms = hasMediaReadPermission()
        // 1. Scan FluxPlay & Downloads shallowly (avoid walking full SD tree when MediaStore already covers media)
        val scanDirs = buildList {
            add(getInternalFluxDir())
            getExternalSdFluxDir()?.let { add(it) }
            add(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS))
            if (!hasPerms) {
                getExternalSdBrowseRoot()?.let { sdRoot ->
                    if (sdRoot.exists() && sdRoot.canRead()) add(sdRoot)
                }
            }
        }
        scanDirs.forEach { dir ->
            if (dir.exists() && dir.canRead()) {
                dir.walkTopDown()
                    .onEnter { sub -> !sub.name.startsWith(".") && sub.name != "Android" }
                    .maxDepth(2)
                    .filter { it.isFile && !it.name.startsWith(".") }
                    .forEach { file ->
                        if (seenIds.add(file.absolutePath)) {
                            val mime = guessMimeType(file.name)
                            results.add(
                                LocalFileItem(
                                    id = file.absolutePath,
                                    name = file.name,
                                    pathOrUri = file.absolutePath,
                                    isDirectory = false,
                                    isSafDocument = false,
                                    sizeBytes = file.length(),
                                    lastModified = file.lastModified(),
                                    mimeType = mime,
                                    mediaKind = classifyMediaKind(file.name, mime),
                                    folderName = file.parentFile?.name ?: "Downloads",
                                    folderPath = file.parentFile?.absolutePath ?: "",
                                    storageSource = resolveStorageSource(file.absolutePath, false)
                                )
                            )
                        }
                    }
            }
        }

        // 2. Query MediaStore across ALL volumes (Internal Primary + Removable SD Card!)
        if (hasPerms) {
            queryMediaStore(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, MediaKind.VIDEO, hasDuration = true, sdRootPath, results, seenIds)
            queryMediaStore(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, MediaKind.AUDIO, hasDuration = true, sdRootPath, results, seenIds)
            queryMediaStore(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, MediaKind.IMAGE, hasDuration = false, sdRootPath, results, seenIds)
        }

        results.sortedByDescending { it.lastModified }
    }

    private fun queryMediaStore(
        contentUri: Uri,
        kind: MediaKind,
        hasDuration: Boolean,
        sdRootPath: String?,
        results: MutableList<LocalFileItem>,
        seenIds: HashSet<String>
    ) {
        val cols = mutableListOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DATE_MODIFIED,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.BUCKET_DISPLAY_NAME,
            MediaStore.MediaColumns.DATA
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            cols.add(MediaStore.MediaColumns.VOLUME_NAME)
        }
        if (hasDuration) cols.add(MediaStore.MediaColumns.DURATION)

        runCatching {
            context.contentResolver.query(
                contentUri,
                cols.toTypedArray(),
                null,
                null,
                "${MediaStore.MediaColumns.DATE_MODIFIED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE)
                val bucketCol = cursor.getColumnIndex(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
                val dataCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
                val volCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.MediaColumns.VOLUME_NAME)
                } else -1
                val durCol = if (hasDuration) cursor.getColumnIndex(MediaStore.MediaColumns.DURATION) else -1

                var count = 0
                while (cursor.moveToNext() && count < 600) {
                    val id = cursor.getLong(idCol)
                    val filePath = if (dataCol >= 0) cursor.getString(dataCol) else null
                    val uriStr = Uri.withAppendedPath(contentUri, id.toString()).toString()
                    val dedupeKey = filePath?.takeIf { File(it).exists() } ?: uriStr
                    if (seenIds.add(dedupeKey)) {
                        val name = cursor.getString(nameCol) ?: "media_$id"
                        val mime = cursor.getString(mimeCol) ?: guessMimeType(name)
                        val folder = (if (bucketCol >= 0) cursor.getString(bucketCol) else null)
                            ?: File(dedupeKey).parentFile?.name
                            ?: "Media"
                        val folderPath = filePath?.let { File(it).parent } ?: folder
                        val duration = if (durCol >= 0) cursor.getLong(durCol) else 0L
                        val canDirectFile = filePath != null && File(filePath).canRead()

                        val volName = if (volCol >= 0) cursor.getString(volCol).orEmpty() else ""
                        val isExternalSd = when {
                            !sdRootPath.isNullOrBlank() && filePath?.startsWith(sdRootPath) == true -> true
                            volName.isNotBlank() && volName != MediaStore.VOLUME_EXTERNAL_PRIMARY && volName != "internal" -> true
                            filePath != null && filePath.startsWith("/storage/") && !filePath.startsWith("/storage/emulated/") -> true
                            else -> false
                        }

                        results.add(
                            LocalFileItem(
                                id = dedupeKey,
                                name = name,
                                pathOrUri = if (canDirectFile) filePath!! else uriStr,
                                isDirectory = false,
                                isSafDocument = !canDirectFile,
                                sizeBytes = cursor.getLong(sizeCol),
                                lastModified = cursor.getLong(dateCol) * 1000L,
                                mimeType = mime,
                                mediaKind = kind,
                                durationMs = duration,
                                folderName = folder,
                                folderPath = folderPath,
                                storageSource = if (isExternalSd) StorageTarget.SD_CARD else StorageTarget.INTERNAL
                            )
                        )
                        count++
                    }
                }
            }
        }
    }

    suspend fun renameItem(item: LocalFileItem, newName: String): Boolean = withContext(Dispatchers.IO) {
        val safeName = sanitizeFileName(newName)
        if (item.pathOrUri.startsWith("content://")) {
            val uri = Uri.parse(item.pathOrUri)
            val doc = DocumentFile.fromSingleUri(context, uri)
            if (doc?.renameTo(safeName) == true) return@withContext true
            // Fallback for MediaStore content URIs
            runCatching {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, safeName)
                }
                context.contentResolver.update(uri, values, null, null) > 0
            }.getOrDefault(false)
        } else {
            val src = File(item.pathOrUri)
            val dst = File(src.parentFile, safeName)
            src.renameTo(dst)
        }
    }

    suspend fun deleteItem(item: LocalFileItem): Boolean = withContext(Dispatchers.IO) {
        if (item.pathOrUri.startsWith("content://")) {
            val uri = Uri.parse(item.pathOrUri)
            val doc = DocumentFile.fromSingleUri(context, uri)
            if (doc?.delete() == true) return@withContext true
            runCatching { context.contentResolver.delete(uri, null, null) > 0 }.getOrDefault(false)
        } else {
            val f = File(item.pathOrUri)
            if (f.isDirectory) f.deleteRecursively() else f.delete()
        }
    }

    suspend fun moveItemToDirectory(
        item: LocalFileItem,
        destDirPath: String,
        destIsSaf: Boolean
    ): Boolean = withContext(Dispatchers.IO) {
        if (item.isDirectory) return@withContext false
        val resolver: ContentResolver = context.contentResolver
        val bytesCopied = runCatching {
            val input = if (item.pathOrUri.startsWith("content://")) {
                resolver.openInputStream(Uri.parse(item.pathOrUri))
            } else {
                FileInputStream(File(item.pathOrUri))
            } ?: return@withContext false

            input.use { stream ->
                if (destIsSaf) {
                    val tree = DocumentFile.fromTreeUri(context, Uri.parse(destDirPath)) ?: return@withContext false
                    val newDoc = tree.createFile(item.mimeType, item.name) ?: return@withContext false
                    resolver.openOutputStream(newDoc.uri)?.use { out -> stream.copyTo(out) } ?: return@withContext false
                } else {
                    val destDir = File(destDirPath)
                    if (!destDir.exists()) destDir.mkdirs()
                    val destFile = uniqueFile(destDir, item.name)
                    FileOutputStream(destFile).use { out -> stream.copyTo(out) }
                }
            }
            true
        }.getOrDefault(false)

        if (bytesCopied) {
            deleteItem(item)
            true
        } else false
    }

    suspend fun createFolder(parentPath: String, isSaf: Boolean, folderName: String): Boolean =
        withContext(Dispatchers.IO) {
            val safe = sanitizeFileName(folderName)
            if (isSaf) {
                DocumentFile.fromTreeUri(context, Uri.parse(parentPath))?.createDirectory(safe) != null
            } else {
                File(parentPath, safe).mkdirs()
            }
        }

    fun getShareUri(item: LocalFileItem): Uri {
        return if (item.pathOrUri.startsWith("content://")) {
            Uri.parse(item.pathOrUri)
        } else {
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                File(item.pathOrUri)
            )
        }
    }

    fun toPlayableUri(pathOrUri: String): Uri {
        return if (pathOrUri.startsWith("content://") || pathOrUri.startsWith("http")) {
            Uri.parse(pathOrUri)
        } else {
            Uri.fromFile(File(pathOrUri))
        }
    }

    companion object {
        fun sanitizeFileName(raw: String): String {
            return raw.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().ifEmpty { "flux_file" }
        }

        fun uniqueFile(dir: File, fileName: String): File {
            if (!dir.exists()) dir.mkdirs()
            var candidate = File(dir, fileName)
            if (!candidate.exists()) return candidate
            val dot = fileName.lastIndexOf('.')
            val base = if (dot > 0) fileName.substring(0, dot) else fileName
            val ext = if (dot > 0) fileName.substring(dot) else ""
            var index = 1
            while (candidate.exists()) {
                candidate = File(dir, "${base}_$index$ext")
                index++
            }
            return candidate
        }

        private fun ensureUniqueDocName(tree: DocumentFile, fileName: String): String {
            if (tree.findFile(fileName) == null) return fileName
            val dot = fileName.lastIndexOf('.')
            val base = if (dot > 0) fileName.substring(0, dot) else fileName
            val ext = if (dot > 0) fileName.substring(dot) else ""
            var idx = 1
            var candidate = "${base}_$idx$ext"
            while (tree.findFile(candidate) != null) {
                idx++
                candidate = "${base}_$idx$ext"
            }
            return candidate
        }

        fun guessMimeType(fileName: String): String {
            val ext = fileName.substringAfterLast('.', "").lowercase()
            return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: when (ext) {
                "mkv" -> "video/x-matroska"
                "webm" -> "video/webm"
                "m3u8" -> "application/x-mpegURL"
                "mp4" -> "video/mp4"
                "m4a" -> "audio/mp4"
                "mp3" -> "audio/mpeg"
                "flac" -> "audio/flac"
                "jpg", "jpeg" -> "image/jpeg"
                "png" -> "image/png"
                "webp" -> "image/webp"
                "apk" -> "application/vnd.android.package-archive"
                "zip" -> "application/zip"
                "pdf" -> "application/pdf"
                else -> "application/octet-stream"
            }
        }

        fun classifyMediaKind(fileName: String, mimeType: String): MediaKind {
            val ext = fileName.substringAfterLast('.', "").lowercase()
            return when {
                mimeType.startsWith("video/") || ext in setOf("mp4", "mkv", "webm", "avi", "mov", "3gp", "ts", "flv") -> MediaKind.VIDEO
                mimeType.startsWith("audio/") || ext in setOf("mp3", "m4a", "aac", "ogg", "flac", "wav", "opus") -> MediaKind.AUDIO
                mimeType.startsWith("image/") || ext in setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic") -> MediaKind.IMAGE
                ext == "apk" || mimeType == "application/vnd.android.package-archive" -> MediaKind.APK
                ext in setOf("zip", "rar", "7z", "tar", "gz") -> MediaKind.ARCHIVE
                ext in setOf("pdf", "doc", "docx", "txt", "xls", "xlsx", "ppt", "pptx", "csv") || mimeType.startsWith("text/") -> MediaKind.DOCUMENT
                else -> MediaKind.OTHER
            }
        }
    }
}

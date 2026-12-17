package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.StorageTarget
import com.example.ui.theme.AppThemeId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "fluxplay_prefs")

enum class ScreenFitMode(val label: String) {
    FIT_WIDTH("Fit Width"),
    FIT_HEIGHT("Fit Height"),
    FILL_CROP("Fill / Crop")
}

enum class FileViewMode(val label: String) {
    LIST("List"),
    CARD("Card"),
    GRID("Grid")
}

enum class ResumeBehavior(val label: String) {
    ASK("Ask every time"),
    RESUME("Always resume"),
    START_OVER("Start from beginning")
}

enum class StorageScopeFilter(val label: String) {
    BOTH("All Storage"),
    INTERNAL("Internal"),
    SD_CARD("SD Card")
}

enum class DownloadSpeedLimit(val label: String, val bytesPerSecond: Long) {
    UNLIMITED("Unlimited", 0L),
    MBPS_5("5 MB/s", 5L * 1024L * 1024L),
    MBPS_2("2 MB/s", 2L * 1024L * 1024L),
    MBPS_1("1 MB/s", 1024L * 1024L),
    KBPS_512("512 KB/s", 512L * 1024L)
}

data class UserSettings(
    val storageTarget: StorageTarget = StorageTarget.INTERNAL,
    val customTreeUri: String? = null,
    val customTreeLabel: String? = null,
    val eqPresetIndex: Int = 0,
    val eqBandLevelsCsv: String = "",
    val soundBoostPercent: Int = 0,
    val defaultFitMode: ScreenFitMode = ScreenFitMode.FIT_WIDTH,
    val themeId: AppThemeId = AppThemeId.OBSIDIAN_GOLD,
    val fileViewMode: FileViewMode = FileViewMode.LIST,
    val resumeBehavior: ResumeBehavior = ResumeBehavior.ASK,
    val askDownloadLocation: Boolean = false,
    val speedLimit: DownloadSpeedLimit = DownloadSpeedLimit.UNLIMITED,
    val maxConcurrentWifi: Int = 3,
    val maxConcurrentMobile: Int = 1,
    val gridColumns: Int = 2,
    val storageScopeFilter: StorageScopeFilter = StorageScopeFilter.BOTH
)

class AppPreferences(private val context: Context) {

    private object Keys {
        val STORAGE_TARGET = stringPreferencesKey("storage_target")
        val CUSTOM_TREE_URI = stringPreferencesKey("custom_tree_uri")
        val CUSTOM_TREE_LABEL = stringPreferencesKey("custom_tree_label")
        val EQ_PRESET_INDEX = intPreferencesKey("eq_preset_index")
        val EQ_BAND_LEVELS = stringPreferencesKey("eq_band_levels")
        val SOUND_BOOST_PERCENT = intPreferencesKey("sound_boost_percent")
        val DEFAULT_FIT_MODE = stringPreferencesKey("default_fit_mode")
        val THEME_ID = stringPreferencesKey("theme_id")
        val FILE_VIEW_MODE = stringPreferencesKey("file_view_mode")
        val RESUME_BEHAVIOR = stringPreferencesKey("resume_behavior")
        val ASK_DOWNLOAD_LOCATION = booleanPreferencesKey("ask_download_location")
        val SPEED_LIMIT = stringPreferencesKey("download_speed_limit")
        val MAX_CONCURRENT_WIFI = intPreferencesKey("max_concurrent_wifi")
        val MAX_CONCURRENT_MOBILE = intPreferencesKey("max_concurrent_mobile")
        val GRID_COLUMNS = intPreferencesKey("grid_columns")
        val STORAGE_SCOPE_FILTER = stringPreferencesKey("storage_scope_filter")
    }

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        UserSettings(
            storageTarget = prefs[Keys.STORAGE_TARGET]?.let {
                runCatching { StorageTarget.valueOf(it) }.getOrNull()
            } ?: StorageTarget.INTERNAL,
            customTreeUri = prefs[Keys.CUSTOM_TREE_URI],
            customTreeLabel = prefs[Keys.CUSTOM_TREE_LABEL],
            eqPresetIndex = prefs[Keys.EQ_PRESET_INDEX] ?: 0,
            eqBandLevelsCsv = prefs[Keys.EQ_BAND_LEVELS] ?: "",
            soundBoostPercent = prefs[Keys.SOUND_BOOST_PERCENT] ?: 0,
            defaultFitMode = prefs[Keys.DEFAULT_FIT_MODE]?.let {
                runCatching { ScreenFitMode.valueOf(it) }.getOrNull()
            } ?: ScreenFitMode.FIT_WIDTH,
            themeId = prefs[Keys.THEME_ID]?.let {
                runCatching { AppThemeId.valueOf(it) }.getOrNull()
            } ?: AppThemeId.OBSIDIAN_GOLD,
            fileViewMode = prefs[Keys.FILE_VIEW_MODE]?.let {
                runCatching { FileViewMode.valueOf(it) }.getOrNull()
            } ?: FileViewMode.LIST,
            resumeBehavior = prefs[Keys.RESUME_BEHAVIOR]?.let {
                runCatching { ResumeBehavior.valueOf(it) }.getOrNull()
            } ?: ResumeBehavior.ASK,
            askDownloadLocation = prefs[Keys.ASK_DOWNLOAD_LOCATION] ?: false,
            speedLimit = prefs[Keys.SPEED_LIMIT]?.let {
                runCatching { DownloadSpeedLimit.valueOf(it) }.getOrNull()
            } ?: DownloadSpeedLimit.UNLIMITED,
            maxConcurrentWifi = (prefs[Keys.MAX_CONCURRENT_WIFI] ?: 3).coerceIn(1, 5),
            maxConcurrentMobile = (prefs[Keys.MAX_CONCURRENT_MOBILE] ?: 1).coerceIn(1, 4),
            gridColumns = (prefs[Keys.GRID_COLUMNS] ?: 2).coerceIn(2, 4),
            storageScopeFilter = prefs[Keys.STORAGE_SCOPE_FILTER]?.let {
                runCatching { StorageScopeFilter.valueOf(it) }.getOrNull()
            } ?: StorageScopeFilter.BOTH
        )
    }

    suspend fun setStorageTarget(target: StorageTarget) {
        context.dataStore.edit { it[Keys.STORAGE_TARGET] = target.name }
    }

    suspend fun setCustomFolder(uri: String, label: String) {
        context.dataStore.edit {
            it[Keys.CUSTOM_TREE_URI] = uri
            it[Keys.CUSTOM_TREE_LABEL] = label
            it[Keys.STORAGE_TARGET] = StorageTarget.CUSTOM_SAF.name
        }
    }

    suspend fun setEqSettings(presetIndex: Int, bandLevels: List<Int>) {
        context.dataStore.edit {
            it[Keys.EQ_PRESET_INDEX] = presetIndex
            it[Keys.EQ_BAND_LEVELS] = bandLevels.joinToString(",")
        }
    }

    suspend fun setSoundBoostPercent(percent: Int) {
        context.dataStore.edit { it[Keys.SOUND_BOOST_PERCENT] = percent.coerceIn(0, 100) }
    }

    suspend fun setDefaultFitMode(mode: ScreenFitMode) {
        context.dataStore.edit { it[Keys.DEFAULT_FIT_MODE] = mode.name }
    }

    suspend fun setThemeId(themeId: AppThemeId) {
        context.dataStore.edit { it[Keys.THEME_ID] = themeId.name }
    }

    suspend fun setFileViewMode(viewMode: FileViewMode) {
        context.dataStore.edit { it[Keys.FILE_VIEW_MODE] = viewMode.name }
    }

    suspend fun setResumeBehavior(behavior: ResumeBehavior) {
        context.dataStore.edit { it[Keys.RESUME_BEHAVIOR] = behavior.name }
    }

    suspend fun setAskDownloadLocation(ask: Boolean) {
        context.dataStore.edit { it[Keys.ASK_DOWNLOAD_LOCATION] = ask }
    }

    suspend fun setDownloadSpeedLimit(limit: DownloadSpeedLimit) {
        context.dataStore.edit { it[Keys.SPEED_LIMIT] = limit.name }
    }

    suspend fun setMaxConcurrentWifi(count: Int) {
        context.dataStore.edit { it[Keys.MAX_CONCURRENT_WIFI] = count.coerceIn(1, 5) }
    }

    suspend fun setMaxConcurrentMobile(count: Int) {
        context.dataStore.edit { it[Keys.MAX_CONCURRENT_MOBILE] = count.coerceIn(1, 4) }
    }

    suspend fun setGridColumns(cols: Int) {
        context.dataStore.edit { it[Keys.GRID_COLUMNS] = cols.coerceIn(2, 4) }
    }

    suspend fun setStorageScopeFilter(scope: StorageScopeFilter) {
        context.dataStore.edit { it[Keys.STORAGE_SCOPE_FILTER] = scope.name }
    }
}

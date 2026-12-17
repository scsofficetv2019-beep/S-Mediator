package com.example.ui.settings

import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.FolderSpecial
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.DownloadSpeedLimit
import com.example.data.local.FileViewMode
import com.example.data.local.ResumeBehavior
import com.example.data.local.ScreenFitMode
import com.example.data.local.UserSettings
import com.example.data.model.StorageTarget
import com.example.storage.StorageManagerHelper
import com.example.storage.StorageVolumeInfo
import com.example.ui.theme.AppThemeId
import com.example.ui.theme.TealSuccess

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: UserSettings,
    volumes: List<StorageVolumeInfo>,
    storageHelper: StorageManagerHelper,
    onSelectStorageTarget: (StorageTarget) -> Unit,
    onPickCustomFolder: () -> Unit,
    onSetAskDownloadLocation: (Boolean) -> Unit,
    onSetDownloadSpeedLimit: (DownloadSpeedLimit) -> Unit,
    onSetMaxConcurrentWifi: (Int) -> Unit,
    onSetMaxConcurrentMobile: (Int) -> Unit,
    onSetFileViewMode: (FileViewMode) -> Unit,
    onSetGridColumns: (Int) -> Unit,
    onSetResumeBehavior: (ResumeBehavior) -> Unit,
    onSetFitMode: (ScreenFitMode) -> Unit,
    onSetThemeId: (AppThemeId) -> Unit,
    onOpenEqualizer: () -> Unit,
    onRequestMediaPermissions: () -> Unit,
    onRequestAllFilesAccess: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    BackHandler { onBack() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings", fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("settings_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Download Engine & Destination
            SettingsSectionCard(
                title = "Download Settings",
                icon = Icons.Rounded.Download
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSetAskDownloadLocation(!settings.askDownloadLocation) }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Ask save folder every time",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = if (settings.askDownloadLocation) {
                                "Prompt Internal / SD / Custom folder before each download"
                            } else {
                                "Auto-save directly to default destination"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.askDownloadLocation,
                        onCheckedChange = onSetAskDownloadLocation,
                        modifier = Modifier.testTag("settings_ask_location_switch")
                    )
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                Text(
                    text = "Default Save Folder",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    volumes.forEach { vol ->
                        val selected = settings.storageTarget == vol.target
                        val volIcon = when (vol.target) {
                            StorageTarget.INTERNAL -> Icons.Rounded.Storage
                            StorageTarget.SD_CARD -> Icons.Rounded.SdStorage
                            StorageTarget.CUSTOM_SAF -> Icons.Rounded.FolderSpecial
                        }
                        Surface(
                            color = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = vol.isAvailable || vol.target == StorageTarget.CUSTOM_SAF) {
                                    if (vol.target == StorageTarget.CUSTOM_SAF) {
                                        onPickCustomFolder()
                                    } else {
                                        onSelectStorageTarget(vol.target)
                                    }
                                }
                                .testTag("settings_storage_${vol.target.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                RadioButton(selected = selected, onClick = null)
                                Icon(volIcon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(vol.title, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = if (vol.totalBytes > 0L) {
                                            "${Formatter.formatShortFileSize(context, vol.freeBytes)} free • ${vol.pathOrUri}"
                                        } else {
                                            vol.pathOrUri
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (vol.target == StorageTarget.CUSTOM_SAF) {
                                    OutlinedButton(onClick = onPickCustomFolder) {
                                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Pick")
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.Speed, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Text(
                        text = "Download Speed Limit",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DownloadSpeedLimit.entries.forEach { limit ->
                        FilterChip(
                            selected = settings.speedLimit == limit,
                            onClick = { onSetDownloadSpeedLimit(limit) },
                            label = { Text(limit.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            modifier = Modifier.testTag("speed_limit_${limit.name.lowercase()}")
                        )
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.Wifi, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Text(
                        text = "Simultaneous Downloads on Wi-Fi (${settings.maxConcurrentWifi})",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    (1..5).forEach { count ->
                        FilterChip(
                            selected = settings.maxConcurrentWifi == count,
                            onClick = { onSetMaxConcurrentWifi(count) },
                            label = { Text("$count") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            modifier = Modifier.testTag("wifi_concurrent_$count")
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.NetworkCheck, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Text(
                        text = "Simultaneous Downloads on Mobile Data (${settings.maxConcurrentMobile})",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    (1..4).forEach { count ->
                        FilterChip(
                            selected = settings.maxConcurrentMobile == count,
                            onClick = { onSetMaxConcurrentMobile(count) },
                            label = { Text("$count") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            modifier = Modifier.testTag("mobile_concurrent_$count")
                        )
                    }
                }
            }

            // 2. File Browser & Grid View
            SettingsSectionCard(
                title = "Files & Grid Layout",
                icon = Icons.Rounded.GridView
            ) {
                Text(
                    text = "Default View Layout",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FileViewMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.fileViewMode == mode,
                            onClick = { onSetFileViewMode(mode) },
                            label = { Text(mode.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            modifier = Modifier.testTag("settings_view_mode_${mode.name.lowercase()}")
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                Text(
                    text = "Grid Columns (Side-by-Side Thumbnails)",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(2, 3, 4).forEach { cols ->
                        FilterChip(
                            selected = settings.gridColumns == cols,
                            onClick = { onSetGridColumns(cols) },
                            label = { Text("$cols Columns") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            modifier = Modifier.testTag("settings_grid_cols_$cols")
                        )
                    }
                }
            }

            // 3. Playback & Audio Settings
            SettingsSectionCard(
                title = "Player & Audio",
                icon = Icons.Rounded.PlayCircle
            ) {
                Text(
                    text = "Video Resume Behavior",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(4.dp))
                ResumeBehavior.entries.forEach { mode ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onSetResumeBehavior(mode) }
                            .padding(vertical = 4.dp)
                    ) {
                        RadioButton(
                            selected = settings.resumeBehavior == mode,
                            onClick = { onSetResumeBehavior(mode) }
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(mode.label, style = MaterialTheme.typography.bodyMedium)
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                Text(
                    text = "Default Screen Fit",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ScreenFitMode.entries.forEach { fit ->
                        FilterChip(
                            selected = settings.defaultFitMode == fit,
                            onClick = { onSetFitMode(fit) },
                            leadingIcon = { Icon(Icons.Rounded.AspectRatio, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text(fit.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                OutlinedButton(
                    onClick = onOpenEqualizer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Equalizer, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Configure Equalizer & Sound Boost")
                }
            }

            // 4. App Theme
            SettingsSectionCard(
                title = "Appearance & Theme",
                icon = Icons.Rounded.Palette
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    AppThemeId.entries.forEach { theme ->
                        val selected = settings.themeId == theme
                        Surface(
                            color = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSetThemeId(theme) }
                                .testTag("settings_theme_${theme.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(theme.previewBg)
                                        .border(3.dp, theme.previewPrimary, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(9.dp)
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
            }

            // 5. Storage Permissions
            SettingsSectionCard(
                title = "Storage Access & Permissions",
                icon = Icons.Rounded.Security
            ) {
                val hasMedia = storageHelper.hasMediaReadPermission()
                val hasAllFiles = storageHelper.hasAllFilesAccess()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Media Library Access", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = if (hasMedia) "Granted (Videos, Audio & Photos)" else "Needed to scan device & SD media",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (hasMedia) TealSuccess else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (!hasMedia) {
                        Button(onClick = onRequestMediaPermissions) { Text("Allow") }
                    }
                }

                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Full Device & SD Card Control", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = if (hasAllFiles) "All Files Access granted" else "Allow managing APKs, ZIPs & SD folders",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (hasAllFiles) TealSuccess else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (!hasAllFiles) {
                        OutlinedButton(onClick = onRequestAllFilesAccess) { Text("Enable") }
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    icon: ImageVector,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 10.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
            content()
        }
    }
}

package com.traxxiontech.savebox.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.traxxiontech.savebox.i18n.AppLanguage
import com.traxxiontech.savebox.i18n.LocalAppStrings
import com.traxxiontech.savebox.model.AppThemeMode
import com.traxxiontech.savebox.model.AppThemePalette
import com.traxxiontech.savebox.model.BackgroundColorBlendMode
import com.traxxiontech.savebox.model.RepeatPlaybackMode
import com.traxxiontech.savebox.model.VisualizerStyle
import com.traxxiontech.savebox.ui.components.FormatUtils
import com.traxxiontech.savebox.ui.components.GlassCard
import com.traxxiontech.savebox.ui.components.LiquidGlassCard
import com.traxxiontech.savebox.ui.viewmodel.MainViewModel
import java.io.File

@Composable
private fun SettingsPageScaffold(
    title: String,
    icon: ImageVector,
    backTestTag: String,
    onBack: () -> Unit,
    content: LazyListScope.() -> Unit
) {
    val strings = LocalAppStrings.current
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag(backTestTag)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.backLabel)
                    }
                    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            content()
        }
    }
}

@Composable
private fun SettingsToggleItem(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
fun ThemeSettingsScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit
) {
    val strings = LocalAppStrings.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    SettingsPageScaffold(
        title = strings.appearanceSection,
        icon = Icons.Filled.Palette,
        backTestTag = "theme_settings_back_button",
        onBack = onBack
    ) {
        item {
            GlassCard(cornerRadius = 22.dp, contentPadding = 18.dp) {
                Text("Theme Mode", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AppThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.themeMode == mode,
                            onClick = { viewModel.setThemeMode(mode) },
                            label = { Text(mode.label) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
                Text("Liquid Glass Palette", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AppThemePalette.entries.forEach { palette ->
                        FilterChip(
                            selected = settings.themePalette == palette,
                            onClick = { viewModel.setThemePalette(palette) },
                            label = { Text(palette.label) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                SettingsToggleItem(
                    title = "Material You Dynamic Color",
                    subtitle = "Adapt palette from system wallpaper (Android 12+)",
                    checked = settings.dynamicColor,
                    onCheckedChange = { viewModel.setDynamicColor(it) }
                )
            }
        }
    }
}

@Composable
fun LanguageSettingsScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit
) {
    val strings = LocalAppStrings.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val activeLanguage = AppLanguage.fromStored(settings.language)

    SettingsPageScaffold(
        title = strings.languageSection,
        icon = Icons.Filled.Language,
        backTestTag = "language_settings_back_button",
        onBack = onBack
    ) {
        items(AppLanguage.entries, key = { it.name }) { lang ->
            val selected = activeLanguage == lang
            LiquidGlassCard(
                cornerRadius = 18.dp,
                contentPadding = 14.dp,
                onClick = { viewModel.setLanguage(lang.storedKey) }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(text = lang.flag, fontSize = 26.sp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = lang.nativeName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = lang.englishName,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (selected) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = "Selected",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun BackgroundSettingsScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit
) {
    val strings = LocalAppStrings.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val backgroundPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let { viewModel.setCustomBackgroundImage(it) }
    }
    val bgFile = settings.backgroundImagePath?.let { File(it) }?.takeIf { it.exists() }

    SettingsPageScaffold(
        title = strings.customBackgroundSection,
        icon = Icons.Filled.Wallpaper,
        backTestTag = "background_settings_back_button",
        onBack = onBack
    ) {
        item {
            GlassCard(cornerRadius = 22.dp, contentPadding = 18.dp) {
                Text(
                    text = "Use a photo as your SaveBox backdrop instead of the default aurora glass, then blend colors automatically or pick a manual palette.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(14.dp))

                if (bgFile != null) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp)
                    ) {
                        AsyncImage(
                            model = bgFile,
                            contentDescription = "Active Background Wallpaper",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            backgroundPhotoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_pick_background_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (bgFile != null) "Change Image" else "Choose Image")
                    }
                    if (bgFile != null) {
                        OutlinedButton(
                            onClick = { viewModel.removeCustomBackgroundImage() },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_remove_background_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(
                                Icons.Filled.Delete,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Remove", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }

                if (bgFile != null) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Text("Theme Color Matching", style = MaterialTheme.typography.labelLarge)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        BackgroundColorBlendMode.entries.forEach { blendMode ->
                            FilterChip(
                                selected = settings.backgroundColorBlendMode == blendMode,
                                onClick = { viewModel.setBackgroundColorBlendMode(blendMode) },
                                label = { Text(blendMode.label) }
                            )
                        }
                    }

                    if (settings.backgroundColorBlendMode == BackgroundColorBlendMode.AUTO_FROM_IMAGE &&
                        settings.extractedPrimaryArgb != null
                    ) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                "Extracted Palette:",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            listOfNotNull(
                                settings.extractedPrimaryArgb,
                                settings.extractedSecondaryArgb,
                                settings.extractedSurfaceArgb
                            ).forEach { argb ->
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(Color(argb.toInt()))
                                        .border(1.dp, Color.White.copy(alpha = 0.5f), CircleShape)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "Background Dimness: ${(settings.backgroundOverlayDim * 100).toInt()}%",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Slider(
                        value = settings.backgroundOverlayDim,
                        onValueChange = { viewModel.setBackgroundOverlayDim(it) },
                        valueRange = 0.10f..0.85f
                    )
                }
            }
        }
    }
}

@Composable
fun DownloadSettingsScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit
) {
    val strings = LocalAppStrings.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    SettingsPageScaffold(
        title = strings.downloadsSection,
        icon = Icons.Filled.Download,
        backTestTag = "download_settings_back_button",
        onBack = onBack
    ) {
        item {
            GlassCard(cornerRadius = 22.dp, contentPadding = 18.dp) {
                SettingsToggleItem(
                    title = "Download Notifications",
                    subtitle = "Show live progress, completion, and new version alerts",
                    checked = settings.notificationsEnabled,
                    onCheckedChange = { viewModel.setNotificationsEnabled(it) }
                )
                SettingsToggleItem(
                    title = "Clipboard Link Detection",
                    subtitle = "Prompt to analyze copied media URLs on Home",
                    checked = settings.autoClipboardDetect,
                    onCheckedChange = { viewModel.setAutoClipboardDetect(it) }
                )

                Spacer(modifier = Modifier.height(12.dp))
                Text("Default Quality", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("Best Available", "1080p", "720p", "Audio MP3").forEach { q ->
                        FilterChip(
                            selected = settings.defaultQuality == q,
                            onClick = { viewModel.setDefaultQuality(q) },
                            label = { Text(q) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    "Simultaneous Downloads: ${settings.simultaneousDownloads}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1, 2, 3, 4, 5).forEach { count ->
                        FilterChip(
                            selected = settings.simultaneousDownloads == count,
                            onClick = { viewModel.setSimultaneousDownloads(count) },
                            label = { Text("$count") }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun PlaybackSettingsScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit
) {
    val strings = LocalAppStrings.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    SettingsPageScaffold(
        title = strings.playbackSection,
        icon = Icons.Filled.PlayCircle,
        backTestTag = "playback_settings_back_button",
        onBack = onBack
    ) {
        item {
            GlassCard(cornerRadius = 22.dp, contentPadding = 18.dp) {
                SettingsToggleItem(
                    title = "Auto Resume Playback",
                    subtitle = "Remember last playback timestamp for audio & videos",
                    checked = settings.autoResumePlayback,
                    onCheckedChange = { viewModel.setAutoResumePlayback(it) }
                )
                SettingsToggleItem(
                    title = "Auto-Play Next Item",
                    subtitle = "Continue automatically to the next track or video",
                    checked = settings.autoPlayNext,
                    onCheckedChange = { viewModel.setAutoPlayNext(it) }
                )

                Spacer(modifier = Modifier.height(12.dp))
                Text("Default Repeat Mode", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RepeatPlaybackMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.defaultRepeatMode == mode,
                            onClick = { viewModel.setDefaultRepeatMode(mode) },
                            label = { Text(mode.label) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Text("Video Seek / Skip Step", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(5, 10, 15, 30).forEach { step ->
                        FilterChip(
                            selected = settings.defaultSeekStepSec == step,
                            onClick = { viewModel.setDefaultSeekStepSec(step) },
                            label = { Text("${step}s") }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.GraphicEq, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Visualizer Style", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VisualizerStyle.entries.forEach { vStyle ->
                        FilterChip(
                            selected = settings.visualizerStyle == vStyle,
                            onClick = { viewModel.setVisualizerStyle(vStyle) },
                            label = { Text(vStyle.label) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Text("Default Playback Speed", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { speed ->
                        FilterChip(
                            selected = settings.defaultPlaybackSpeed == speed,
                            onClick = { viewModel.setDefaultPlaybackSpeed(speed) },
                            label = { Text("${speed}x") }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun StorageBackupSettingsScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit
) {
    val strings = LocalAppStrings.current
    val storageBreakdown by viewModel.storageBreakdown.collectAsStateWithLifecycle()
    val cacheSizeBytes by viewModel.cacheSizeBytes.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.refreshStorageMetrics()
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        uri?.let { viewModel.exportBackup(it) }
    }

    val restoreBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { viewModel.restoreBackup(it) }
    }

    SettingsPageScaffold(
        title = strings.storageSection,
        icon = Icons.Filled.Storage,
        backTestTag = "storage_settings_back_button",
        onBack = onBack
    ) {
        item {
            GlassCard(cornerRadius = 22.dp, contentPadding = 18.dp) {
                Text("Saved Folders", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(10.dp))
                val activeFolders = storageBreakdown.filter { it.fileCount > 0 }
                if (activeFolders.isEmpty()) {
                    Text(
                        text = "No cached or downloaded media files stored yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    activeFolders.forEach { folder ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("${folder.folderName} (${folder.fileCount} files)", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = FormatUtils.formatBytes(folder.sizeBytes),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { viewModel.clearCache() },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Filled.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Clear (${FormatUtils.formatBytes(cacheSizeBytes)})")
                    }
                    OutlinedButton(
                        onClick = { viewModel.clearSearchHistory() },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Filled.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Clear History")
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { exportBackupLauncher.launch("savebox_backup.json") },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Filled.Backup, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Backup")
                    }
                    OutlinedButton(
                        onClick = { restoreBackupLauncher.launch(arrayOf("application/json")) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Restore")
                    }
                }
            }
        }
    }
}

@Composable
fun AboutDeveloperScreen(
    onBack: () -> Unit,
    onOpenInAppBrowser: (String) -> Unit
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current

    SettingsPageScaffold(
        title = strings.aboutDeveloper,
        icon = Icons.Filled.Info,
        backTestTag = "about_developer_back_button",
        onBack = onBack
    ) {
        item {
            GlassCard(cornerRadius = 24.dp, contentPadding = 20.dp) {
                Text("Vincent Ganiza • Traxxion Tech", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(6.dp))
                Text("Country: Zimbabwe 🇿🇼", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("© 2026 Traxxion Tech • Made in Zimbabwe 🇿🇼", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { onOpenInAppBrowser("https://traxxiontech.com") },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Filled.Public, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Website")
                    }
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:ceo@stinger.co.zw")))
                            }
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Filled.Email, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Email")
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                TextButton(
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:+263716857999")))
                        }
                    },
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Icon(Icons.Filled.Phone, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Support Contact: +263716857999")
                }
            }
        }
    }
}

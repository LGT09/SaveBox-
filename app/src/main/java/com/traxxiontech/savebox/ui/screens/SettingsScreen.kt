package com.traxxiontech.savebox.ui.screens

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.traxxiontech.savebox.i18n.AppLanguage
import com.traxxiontech.savebox.i18n.LocalAppStrings
import com.traxxiontech.savebox.ui.components.FormatUtils
import com.traxxiontech.savebox.ui.components.LiquidGlassCard
import com.traxxiontech.savebox.ui.viewmodel.MainViewModel

@Composable
fun SettingsScreen(
    viewModel: MainViewModel,
    onOpenThemeSettings: () -> Unit = {},
    onOpenLanguageSettings: () -> Unit = {},
    onOpenBackgroundSettings: () -> Unit = {},
    onOpenDownloadSettings: () -> Unit = {},
    onOpenPlaybackSettings: () -> Unit = {},
    onOpenStorageBackupSettings: () -> Unit = {},
    onOpenAboutDeveloper: () -> Unit = {},
    onOpenPrivacyPolicy: () -> Unit = {},
    onOpenUpdates: () -> Unit = {}
) {
    val strings = LocalAppStrings.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val storageBreakdown by viewModel.storageBreakdown.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.refreshStorageMetrics()
    }

    val activeLanguage = AppLanguage.fromStored(settings.language)
    val totalSavedBytes = storageBreakdown.sumOf { it.sizeBytes }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 130.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column(modifier = Modifier.padding(bottom = 4.dp)) {
                    Text(
                        text = strings.settingsTitle,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Select a section to customize your SaveBox experience",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                SettingsDirectoryCard(
                    title = strings.appearanceSection,
                    subtitle = "${settings.themeMode.label} • ${settings.themePalette.label}",
                    icon = Icons.Filled.Palette,
                    testTag = "settings_theme_nav",
                    onClick = onOpenThemeSettings
                )
            }

            item {
                SettingsDirectoryCard(
                    title = strings.languageSection,
                    subtitle = activeLanguage.displayWithFlag,
                    icon = Icons.Filled.Language,
                    testTag = "settings_language_nav",
                    onClick = onOpenLanguageSettings
                )
            }

            item {
                SettingsDirectoryCard(
                    title = strings.customBackgroundSection,
                    subtitle = if (settings.backgroundImagePath != null) "Custom wallpaper active" else "Default aurora glass",
                    icon = Icons.Filled.Wallpaper,
                    testTag = "settings_background_nav",
                    onClick = onOpenBackgroundSettings
                )
            }

            item {
                SettingsDirectoryCard(
                    title = strings.downloadsSection,
                    subtitle = "${settings.defaultQuality} • ${settings.simultaneousDownloads} concurrent slots",
                    icon = Icons.Filled.Download,
                    testTag = "settings_downloads_nav",
                    onClick = onOpenDownloadSettings
                )
            }

            item {
                SettingsDirectoryCard(
                    title = strings.playbackSection,
                    subtitle = "${settings.defaultRepeatMode.label} • ${settings.defaultPlaybackSpeed}x speed",
                    icon = Icons.Filled.PlayCircle,
                    testTag = "settings_playback_nav",
                    onClick = onOpenPlaybackSettings
                )
            }

            item {
                SettingsDirectoryCard(
                    title = strings.storageSection,
                    subtitle = "Saved: ${FormatUtils.formatBytes(totalSavedBytes)} • Backup & Cache",
                    icon = Icons.Filled.Storage,
                    testTag = "settings_storage_nav",
                    onClick = onOpenStorageBackupSettings
                )
            }

            item {
                SettingsDirectoryCard(
                    title = strings.privacySection,
                    subtitle = "HTTPS transfers, local storage & responsible use policy",
                    icon = Icons.Filled.PrivacyTip,
                    testTag = "settings_privacy_nav",
                    onClick = onOpenPrivacyPolicy
                )
            }

            item {
                SettingsDirectoryCard(
                    title = strings.updatesHubTitle,
                    subtitle = "App versions, developer notices & Traxxion Admin Console",
                    icon = Icons.Filled.NotificationsActive,
                    testTag = "settings_updates_button",
                    onClick = onOpenUpdates
                )
            }

            item {
                SettingsDirectoryCard(
                    title = strings.aboutDeveloper,
                    subtitle = "Vincent Ganiza • Traxxion Tech • Zimbabwe 🇿🇼",
                    icon = Icons.Filled.Info,
                    testTag = "settings_about_nav",
                    onClick = onOpenAboutDeveloper
                )
            }
        }
    }
}

@Composable
private fun SettingsDirectoryCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    testTag: String,
    onClick: () -> Unit
) {
    LiquidGlassCard(
        cornerRadius = 20.dp,
        contentPadding = 16.dp,
        onClick = onClick,
        modifier = Modifier.testTag(testTag)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = title,
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}

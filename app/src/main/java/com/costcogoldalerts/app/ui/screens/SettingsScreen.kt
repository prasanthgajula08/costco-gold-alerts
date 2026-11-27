package com.costcogoldalerts.app.ui.screens

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.costcogoldalerts.app.BuildConfig
import com.costcogoldalerts.app.model.AppSettings
import com.costcogoldalerts.app.model.ParserHealthSnapshot
import com.costcogoldalerts.app.model.ParserMode
import com.costcogoldalerts.app.model.ThemeMode
import com.costcogoldalerts.app.update.UpdateStatus
import java.text.DateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    parserHealth: ParserHealthSnapshot,
    isSyncingParserRules: Boolean,
    updateStatus: UpdateStatus,
    hasNotificationPermission: Boolean,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onSyncParserRules: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onSendTestNotification: () -> Unit,
    onCheckForUpdates: () -> Unit,
    onInstallUpdate: () -> Unit,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var repoText by remember(settings.updateRepoSlug) { mutableStateOf(settings.updateRepoSlug) }
    val timeFormatter = remember { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier.fillMaxSize()
    ) {
        // 1. Material You Appearance
        item(key = "appearance") {
            SettingsSectionCard(title = "Material You Appearance") {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    SettingsSwitchRow(
                        title = "Dynamic wallpaper colors",
                        subtitle = "Adapt app accents and surfaces to your Android Material You wallpaper palette",
                        checked = settings.useDynamicColor,
                        onCheckedChange = { enabled ->
                            onUpdateSettings { it.copy(useDynamicColor = enabled) }
                        }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Theme mode",
                        style = MaterialTheme.typography.titleSmall
                    )
                    val modes = listOf(
                        ThemeMode.SYSTEM to "System",
                        ThemeMode.LIGHT to "Light",
                        ThemeMode.DARK to "Dark"
                    )
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        modes.forEachIndexed { index, (mode, label) ->
                            SegmentedButton(
                                selected = settings.themeMode == mode,
                                onClick = { onUpdateSettings { it.copy(themeMode = mode) } },
                                shape = SegmentedButtonDefaults.itemShape(index = index, count = modes.size)
                            ) {
                                Text(label)
                            }
                        }
                    }
                }
            }
        }

        // 2. Background Restock Alerts
        item(key = "alerts") {
            SettingsSectionCard(title = "Background Restock Alerts") {
                if (!hasNotificationPermission) {
                    FilledTonalButton(
                        onClick = onRequestNotificationPermission,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            Icons.Outlined.NotificationsActive,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Grant notification permission")
                    }
                }

                SettingsSwitchRow(
                    title = "Enable background checks",
                    subtitle = "Periodically poll costcogoldinventory.com for your watched warehouses and online SKUs",
                    checked = settings.backgroundAlertsEnabled,
                    onCheckedChange = { enabled ->
                        onUpdateSettings { it.copy(backgroundAlertsEnabled = enabled) }
                    }
                )

                if (settings.backgroundAlertsEnabled) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Check interval",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(15, 30, 60).forEach { mins ->
                                FilterChip(
                                    selected = settings.pollIntervalMinutes == mins,
                                    onClick = { onUpdateSettings { it.copy(pollIntervalMinutes = mins) } },
                                    label = { Text("${mins}m") }
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                SettingsSwitchRow(
                    title = "Low-premium online deal alerts",
                    subtitle = "Notify when any in-stock Costco.com gold item is at or below ${
                        String.format(Locale.US, "%.1f%%", settings.maxOnlinePremiumPercent)
                    } over spot",
                    checked = settings.notifyOnLowPremiumOnline,
                    onCheckedChange = { enabled ->
                        onUpdateSettings { it.copy(notifyOnLowPremiumOnline = enabled) }
                    }
                )

                if (settings.notifyOnLowPremiumOnline) {
                    Slider(
                        value = settings.maxOnlinePremiumPercent.toFloat(),
                        onValueChange = { v ->
                            val rounded = (Math.round(v * 2f) / 2.0)
                            onUpdateSettings { it.copy(maxOnlinePremiumPercent = rounded) }
                        },
                        valueRange = 1.5f..6.0f,
                        steps = 8
                    )
                }

                OutlinedButton(
                    onClick = onSendTestNotification,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Send Test Notification")
                }
            }
        }

        // 3. Cashback Defaults
        item(key = "cashback") {
            SettingsSectionCard(title = "Rewards Net-Price Defaults") {
                SettingsSwitchRow(
                    title = "Costco Executive Membership (2%)",
                    subtitle = "Deduct 2% annual reward on net price estimates",
                    checked = settings.executiveRewardsEnabled,
                    onCheckedChange = { enabled ->
                        onUpdateSettings { it.copy(executiveRewardsEnabled = enabled) }
                    }
                )
                SettingsSwitchRow(
                    title = "Costco Anywhere Visa (2%)",
                    subtitle = "Deduct 2% credit card cashback on net price estimates",
                    checked = settings.visaCashbackEnabled,
                    onCheckedChange = { enabled ->
                        onUpdateSettings { it.copy(visaCashbackEnabled = enabled) }
                    }
                )
            }
        }

        // 4. App Updates (GitHub Releases)
        item(key = "updates") {
            SettingsSectionCard(title = "App Updates (GitHub Releases)") {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        Text(
                            text = "Installed version",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    Icon(
                        Icons.Outlined.SystemUpdate,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }

                SettingsSwitchRow(
                    title = "Auto-check for updates on open",
                    subtitle = "Automatically check GitHub Releases for newer APKs",
                    checked = settings.autoCheckUpdates,
                    onCheckedChange = { enabled ->
                        onUpdateSettings { it.copy(autoCheckUpdates = enabled) }
                    }
                )

                OutlinedTextField(
                    value = repoText,
                    onValueChange = {
                        repoText = it
                        onUpdateSettings { s -> s.copy(updateRepoSlug = it.trim()) }
                    },
                    label = { Text("GitHub repository (owner/repo)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                when (updateStatus) {
                    is UpdateStatus.Idle -> {
                        FilledTonalButton(
                            onClick = onCheckForUpdates,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Check for updates")
                        }
                    }

                    is UpdateStatus.Checking -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text("Checking GitHub Releases...")
                        }
                    }

                    is UpdateStatus.UpToDate -> {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "You are on the latest release (v${BuildConfig.VERSION_NAME}).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            OutlinedButton(
                                onClick = onCheckForUpdates,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Check again")
                            }
                        }
                    }

                    is UpdateStatus.Available -> {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Update available: ${updateStatus.info.tagName}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (updateStatus.info.releaseNotes.isNotBlank()) {
                                Text(
                                    text = updateStatus.info.releaseNotes,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Button(
                                onClick = onInstallUpdate,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    Icons.Outlined.Download,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Download & Install ${updateStatus.info.tagName}")
                            }
                        }
                    }

                    is UpdateStatus.Downloading -> {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Downloading ${updateStatus.info.tagName}... ${updateStatus.progressPercent}%",
                                style = MaterialTheme.typography.labelLarge
                            )
                            LinearProgressIndicator(
                                progress = { updateStatus.progressPercent / 100f },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    is UpdateStatus.Error -> {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = updateStatus.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                            OutlinedButton(
                                onClick = onCheckForUpdates,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Retry check")
                            }
                        }
                    }
                }
            }
        }

        // 5. Parser Health & OTA Rules
        item(key = "parser_health") {
            SettingsSectionCard(title = "Layout Adaptation & OTA Rules") {
                val (badgeLabel, badgeContainer, badgeContent) = when (parserHealth.mode) {
                    ParserMode.PRIMARY_OK -> Triple(
                        "Primary OK",
                        MaterialTheme.colorScheme.tertiaryContainer,
                        MaterialTheme.colorScheme.onTertiaryContainer
                    )
                    ParserMode.AUTO_ADAPTED -> Triple(
                        "Auto-Adapted (Heuristic)",
                        MaterialTheme.colorScheme.secondaryContainer,
                        MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    ParserMode.DEGRADED -> Triple(
                        "Layout Changed",
                        MaterialTheme.colorScheme.errorContainer,
                        MaterialTheme.colorScheme.onErrorContainer
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Parser status",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Schema v${parserHealth.configVersion} · ${parserHealth.configUpdatedAt}",
                            style = MaterialTheme.typography.titleSmall
                        )
                    }
                    Surface(
                        color = badgeContainer,
                        shape = CircleShape
                    ) {
                        Text(
                            text = badgeLabel,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = badgeContent,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                Text(
                    text = buildString {
                        if (parserHealth.lastSurface.isNotBlank()) append("${parserHealth.lastSurface}: ")
                        append(parserHealth.detail)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (parserHealth.lastOtaSyncMs > 0L) {
                    Text(
                        text = "Last OTA selector sync: ${timeFormatter.format(Date(parserHealth.lastOtaSyncMs))}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Text(
                    text = "If costcogoldinventory.com changes CSS classes, the app automatically switches to semantic URL/content parsing and pulls updated selector rules from GitHub without needing a new APK.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                FilledTonalButton(
                    onClick = onSyncParserRules,
                    enabled = !isSyncingParserRules,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (isSyncingParserRules) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(
                            Icons.Outlined.Sync,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(if (isSyncingParserRules) "Syncing rules..." else "Sync OTA Parser Rules")
                }
            }
        }

        // 6. Data Source & Attribution
        item(key = "about") {
            SettingsSectionCard(title = "Data Source & Methodology") {
                Text(
                    text = "Live inventory data is fetched from public boards at costcogoldinventory.com (Gold Alerts). " +
                        "Their backend runs automated scans — Costco.com every 30 seconds and US warehouses via multi-read confirmation scans (5 matching reads to confirm a restock) — rather than crowd-sourced user reports.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "This app is an independent reader and is not affiliated with Costco Wholesale or Gorilla Productions LLC. Always verify store stock and pricing with Costco before traveling.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(
                    onClick = { onOpenUrl("https://costcogoldinventory.com/about") },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Open costcogoldinventory.com/about")
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(16.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
            content()
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

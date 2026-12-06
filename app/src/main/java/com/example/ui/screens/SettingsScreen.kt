package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.capability.CompatibilityReport
import com.example.data.preferences.AppLanguage
import com.example.data.preferences.UserSettings
import com.example.recording.AudioQuality
import com.example.shizuku.ShizukuStatus
import com.example.ui.components.ShizukuTwoWayCard
import com.example.utils.DateUtils

@Composable
fun SettingsScreen(
    settings: UserSettings,
    report: CompatibilityReport?,
    shizukuStatus: ShizukuStatus,
    logs: List<String>,
    privilegedStubReason: String,
    onLinkFolder: () -> Unit,
    onUnlinkFolder: () -> Unit,
    onToggleAutoMonitor: (Boolean) -> Unit,
    onToggleAutoImport: (Boolean) -> Unit,
    onToggleExportMediaStore: (Boolean) -> Unit,
    onToggleMicFallback: (Boolean) -> Unit,
    onSelectAudioQuality: (AudioQuality) -> Unit,
    onSelectCleanupDays: (Int) -> Unit,
    onToggleAppLock: (Boolean) -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit,
    onRequestShizukuPermission: () -> Unit,
    onOpenShizuku: () -> Unit,
    onOpenPermissionsWizard: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onViewDisclosure: () -> Unit,
    onClearLogs: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isPersian = settings.appLanguage == AppLanguage.PERSIAN

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Column(
                modifier = Modifier.widthIn(max = 600.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.headlineMedium
                )

                // Auto Call Monitoring & Recording Controls
                SectionCard(title = stringResource(R.string.home_monitor_toggle)) {
                    ToggleRow(
                        label = stringResource(R.string.home_monitor_toggle),
                        checked = settings.autoMonitorEnabled,
                        onCheckedChange = onToggleAutoMonitor,
                        testTag = "settings_auto_monitor_switch"
                    )
                    OutlinedButton(
                        onClick = onOpenPermissionsWizard,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(painterResource(R.drawable.ic_shield), contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(stringResource(R.string.settings_permissions_wizard))
                    }
                }

                // Shizuku Dual-Side Engine
                ShizukuTwoWayCard(
                    status = shizukuStatus,
                    onRequestPermission = onRequestShizukuPermission,
                    onOpenShizuku = onOpenShizuku
                )

                // Samsung System Recorder Import
                SectionCard(title = stringResource(R.string.settings_section_import)) {
                    Text(
                        text = if (settings.linkedFolderUri != null) {
                            stringResource(
                                R.string.settings_folder_linked,
                                settings.linkedFolderDisplayName ?: settings.linkedFolderUri
                            )
                        } else {
                            stringResource(R.string.settings_folder_not_linked)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onLinkFolder,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_link_folder_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(painterResource(R.drawable.ic_folder_open), contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(stringResource(R.string.settings_link_folder), maxLines = 1)
                        }

                        if (settings.linkedFolderUri != null) {
                            OutlinedButton(
                                onClick = onUnlinkFolder,
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(painterResource(R.drawable.ic_link_off), contentDescription = "Unlink folder", modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    ToggleRow(
                        label = stringResource(R.string.settings_auto_import),
                        checked = settings.autoImportEnabled,
                        onCheckedChange = onToggleAutoImport,
                        testTag = "settings_auto_import_switch"
                    )

                    ToggleRow(
                        label = stringResource(R.string.settings_export_mediastore),
                        checked = settings.exportToMediaStore,
                        onCheckedChange = onToggleExportMediaStore,
                        testTag = "settings_export_mediastore_switch"
                    )
                }

                // Optional Microphone Fallback
                SectionCard(title = stringResource(R.string.settings_section_mic)) {
                    ToggleRow(
                        label = stringResource(R.string.settings_mic_fallback),
                        checked = settings.micFallbackEnabled,
                        onCheckedChange = onToggleMicFallback,
                        testTag = "settings_mic_fallback_switch"
                    )
                    Text(
                        text = stringResource(R.string.settings_mic_fallback_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Text(
                        text = stringResource(R.string.settings_audio_quality),
                        style = MaterialTheme.typography.labelMedium
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AudioQuality.entries.forEach { quality ->
                            FilterChip(
                                selected = settings.audioQuality == quality,
                                onClick = { onSelectAudioQuality(quality) },
                                label = {
                                    Text(if (isPersian) quality.labelFa else quality.labelEn)
                                }
                            )
                        }
                    }
                }

                // Privacy, Storage & Language
                SectionCard(title = stringResource(R.string.settings_section_privacy)) {
                    ToggleRow(
                        label = stringResource(R.string.settings_app_lock),
                        checked = settings.appLockEnabled,
                        onCheckedChange = onToggleAppLock,
                        testTag = "settings_app_lock_switch"
                    )

                    Text(
                        text = stringResource(R.string.settings_auto_cleanup),
                        style = MaterialTheme.typography.labelMedium
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(0, 7, 30, 90).forEach { days ->
                            FilterChip(
                                selected = settings.autoCleanupDays == days,
                                onClick = { onSelectCleanupDays(days) },
                                label = {
                                    Text(
                                        if (days == 0) stringResource(R.string.settings_cleanup_off)
                                        else stringResource(R.string.settings_cleanup_days, days)
                                    )
                                }
                            )
                        }
                    }

                    Text(
                        text = stringResource(R.string.settings_language),
                        style = MaterialTheme.typography.labelMedium
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            AppLanguage.SYSTEM to "System",
                            AppLanguage.PERSIAN to "فارسی",
                            AppLanguage.ENGLISH to "English"
                        ).forEach { (lang, label) ->
                            FilterChip(
                                selected = settings.appLanguage == lang,
                                onClick = { onSelectLanguage(lang) },
                                label = { Text(label) },
                                modifier = Modifier.testTag("lang_chip_${lang.name}")
                            )
                        }
                    }

                    HorizontalDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onOpenPermissionsWizard,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_open_perms_button")
                        ) {
                            Icon(painterResource(R.drawable.ic_shield), contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(stringResource(R.string.settings_permissions_wizard), maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onViewDisclosure,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(painterResource(R.drawable.ic_shield), contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(stringResource(R.string.settings_view_disclosure), maxLines = 1)
                        }
                    }

                    OutlinedButton(
                        onClick = onOpenBatterySettings,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(painterResource(R.drawable.ic_battery_alert), contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(stringResource(R.string.settings_battery_guidance))
                    }
                    Text(
                        text = stringResource(R.string.settings_battery_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Device Compatibility Report
                if (report != null) {
                    SectionCard(title = stringResource(R.string.settings_compatibility_title)) {
                        CompatRow("Device", "${report.deviceManufacturer} ${report.deviceModel}")
                        CompatRow("OS", report.androidVersionLabel)
                        CompatRow("READ_PHONE_STATE", report.permissions.readPhoneStateGranted.toString())
                        CompatRow("RECORD_AUDIO", report.permissions.recordAudioGranted.toString())
                        CompatRow("POST_NOTIFICATIONS", report.permissions.postNotificationsGranted.toString())
                        CompatRow("SAF Folder Linked", report.linkedSystemRecorderFolder.toString())
                        CompatRow("Battery Exempt", report.permissions.ignoringBatteryOptimizations.toString())
                        CompatRow("Direct 2-Way Capture", "false (blocked by OS)")
                        CompatRow("Shizuku 2-Way Bridge", shizukuStatus.name)
                        CompatRow("Privileged Provider", privilegedStubReason)
                        CompatRow("Free Storage", DateUtils.formatBytes(report.storageStats.freeBytes))
                        Text(
                            text = if (isPersian) report.summaryNoteFa else report.summaryNoteEn,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                // Local Diagnostic Logs
                SectionCard(title = stringResource(R.string.settings_logs_title)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = onClearLogs) {
                            Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(stringResource(R.string.settings_clear_logs))
                        }
                    }
                    if (logs.isEmpty()) {
                        Text(
                            text = "No diagnostic log entries yet.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        logs.takeLast(12).forEach { line ->
                            Text(
                                text = line,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun CompatRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 8.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall
        )
    }
}

package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import com.example.data.database.CallEntity
import com.example.ui.components.RecordingCard
import com.example.ui.components.ShizukuTwoWayCard
import com.example.ui.components.StatusIndicatorPill
import com.example.ui.theme.VaultAmber400
import com.example.ui.theme.VaultAmber950
import com.example.ui.viewmodel.HomeUiState
import com.example.utils.DateUtils

@Composable
fun HomeScreen(
    uiState: HomeUiState,
    onToggleAutoMonitor: (Boolean) -> Unit,
    onScanLinkedFolder: () -> Unit,
    onManualImport: () -> Unit,
    onLinkFolder: () -> Unit,
    onRequestShizukuPermission: () -> Unit,
    onOpenShizuku: () -> Unit,
    onOpenPermissionsWizard: () -> Unit,
    onOpenCallDetail: (Long) -> Unit,
    onDismissBanner: () -> Unit,
    modifier: Modifier = Modifier
) {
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
                AnimatedVisibility(visible = uiState.statusBannerMessage != null || uiState.lastImportSummary != null) {
                    val summary = uiState.lastImportSummary
                    val bannerText = uiState.statusBannerMessage ?: summary?.let {
                        it.errorMessage
                            ?: "Scanned ${it.scannedCount} file(s): imported ${it.importedCount}, skipped ${it.skippedDuplicateCount} duplicate(s)."
                    } ?: ""
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = bannerText,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = onDismissBanner) {
                                Text("OK")
                            }
                        }
                    }
                }

                // Hero Monitor Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StatusIndicatorPill(
                                isActive = uiState.isMonitorRunning || uiState.isMicRecordingActive,
                                activeLabel = if (uiState.isMicRecordingActive) {
                                    stringResource(R.string.home_mic_recording_live)
                                } else {
                                    stringResource(R.string.home_monitor_running)
                                },
                                inactiveLabel = stringResource(R.string.home_monitor_stopped),
                                isLiveRecording = uiState.isMicRecordingActive
                            )

                            Switch(
                                checked = uiState.settings.autoMonitorEnabled,
                                onCheckedChange = onToggleAutoMonitor,
                                modifier = Modifier.testTag("home_auto_monitor_switch")
                            )
                        }

                        Text(
                            text = stringResource(R.string.home_monitor_toggle),
                            style = MaterialTheme.typography.titleLarge
                        )

                        if (uiState.activeCallSession != null) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = VaultAmber950
                            ) {
                                Text(
                                    text = "Active call detected (${uiState.activeCallSession.direction.name})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = VaultAmber400,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    if (uiState.capabilityReport?.linkedSystemRecorderFolder == true) {
                                        onScanLinkedFolder()
                                    } else {
                                        onLinkFolder()
                                    }
                                },
                                enabled = !uiState.isImporting,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("home_scan_or_link_button"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                if (uiState.isImporting) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp
                                    )
                                } else if (uiState.capabilityReport?.linkedSystemRecorderFolder == true) {
                                    Icon(
                                        imageVector = Icons.Filled.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                } else {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_folder_open),
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.size(6.dp))
                                Text(
                                    text = if (uiState.capabilityReport?.linkedSystemRecorderFolder == true) {
                                        stringResource(R.string.home_scan_folder)
                                    } else {
                                        stringResource(R.string.settings_link_folder)
                                    },
                                    maxLines = 1
                                )
                            }

                            OutlinedButton(
                                onClick = onManualImport,
                                enabled = !uiState.isImporting,
                                modifier = Modifier.testTag("home_manual_import_button"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_audio_file),
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.size(6.dp))
                                Text(stringResource(R.string.home_manual_import))
                            }
                        }
                    }
                }

                // Shizuku Dual-Side Engine Status
                ShizukuTwoWayCard(
                    status = uiState.shizukuStatus,
                    onRequestPermission = onRequestShizukuPermission,
                    onOpenShizuku = onOpenShizuku
                )

                // Stats Grid
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StatTile(
                        label = stringResource(R.string.home_stat_calls),
                        value = uiState.totalCalls.toString(),
                        modifier = Modifier.weight(1f)
                    )
                    StatTile(
                        label = stringResource(R.string.home_stat_files),
                        value = uiState.recordedFileCount.toString(),
                        modifier = Modifier.weight(1f)
                    )
                    StatTile(
                        label = stringResource(R.string.home_stat_verified),
                        value = uiState.verifiedTwoWayCount.toString(),
                        modifier = Modifier.weight(1f)
                    )
                    StatTile(
                        label = stringResource(R.string.home_stat_free),
                        value = uiState.capabilityReport?.storageStats?.freeBytes?.let {
                            DateUtils.formatBytes(it)
                        } ?: "—",
                        modifier = Modifier.weight(1f)
                    )
                }

                // Capability & Honest Two-Way Card
                val report = uiState.capabilityReport
                if (report != null) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_shield),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = stringResource(R.string.home_capability_card_title),
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }

                            Text(
                                text = stringResource(R.string.home_direct_two_way_no),
                                style = MaterialTheme.typography.bodyMedium,
                                color = VaultAmber400
                            )
                            Text(
                                text = if (report.linkedSystemRecorderFolder) {
                                    stringResource(R.string.home_folder_linked_yes)
                                } else {
                                    stringResource(R.string.home_folder_linked_no)
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (report.linkedSystemRecorderFolder) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )

                            if (!report.permissions.coreMonitoringReady) {
                                OutlinedButton(
                                    onClick = onOpenPermissionsWizard,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("home_open_setup_wizard")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Build,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.size(8.dp))
                                    Text(stringResource(R.string.home_setup_wizard_cta))
                                }
                            }
                        }
                    }
                }

                Text(
                    text = stringResource(R.string.home_recent_calls),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }

        if (uiState.recentCalls.isEmpty()) {
            item {
                Card(
                    modifier = Modifier
                        .widthIn(max = 600.dp)
                        .fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(32.dp)
                        )
                        Text(
                            text = stringResource(R.string.home_empty_title),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = stringResource(R.string.home_empty_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(uiState.recentCalls, key = { it.id }) { call: CallEntity ->
                RecordingCard(
                    call = call,
                    onClick = { onOpenCallDetail(call.id) },
                    modifier = Modifier.widthIn(max = 600.dp)
                )
            }
        }
    }
}

@Composable
private fun StatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

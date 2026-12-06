package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.database.AudioSourceLabel
import com.example.data.database.CallEntity
import com.example.ui.components.AudioPlayer
import com.example.ui.components.SourceAndVerificationBadges
import com.example.ui.theme.VaultAmber400
import com.example.ui.theme.VaultAmber950
import com.example.ui.theme.VaultEmerald500
import com.example.utils.DateUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordingDetailScreen(
    call: CallEntity?,
    onBack: () -> Unit,
    onToggleTwoWayVerified: (Long, Boolean) -> Unit,
    onShare: (CallEntity) -> Unit,
    onDelete: (CallEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    var showDeleteConfirm by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.detail_title)) },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("detail_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                actions = {
                    if (call != null && call.filePath != null) {
                        IconButton(
                            onClick = { onShare(call) },
                            modifier = Modifier.testTag("detail_share_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Share,
                                contentDescription = stringResource(R.string.action_share)
                            )
                        }
                    }
                    if (call != null) {
                        IconButton(
                            onClick = { showDeleteConfirm = true },
                            modifier = Modifier.testTag("detail_delete_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Delete,
                                contentDescription = stringResource(R.string.action_delete),
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        if (call == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(stringResource(R.string.detail_no_audio))
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(
                    modifier = Modifier.widthIn(max = 600.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = call.contactName ?: call.phoneNumber ?: call.direction.name,
                        style = MaterialTheme.typography.headlineMedium
                    )

                    SourceAndVerificationBadges(
                        audioSource = call.audioSource,
                        recordingStatus = call.recordingStatus,
                        isTwoWayVerified = call.isTwoWayVerified
                    )

                    if (call.audioSource == AudioSourceLabel.MICROPHONE_ONLY) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = VaultAmber950
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Warning,
                                    contentDescription = null,
                                    tint = VaultAmber400
                                )
                                Text(
                                    text = stringResource(R.string.detail_mic_warning),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = VaultAmber400
                                )
                            }
                        }
                    } else if (call.audioSource == AudioSourceLabel.SHIZUKU_VOICE_CALL && !call.isTwoWayVerified) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                        ) {
                            Text(
                                text = stringResource(R.string.detail_shizuku_notice),
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    } else if (call.audioSource == AudioSourceLabel.SYSTEM_IMPORTED && !call.isTwoWayVerified) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                        ) {
                            Text(
                                text = stringResource(R.string.detail_imported_notice),
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }

                    if (call.filePath != null) {
                        AudioPlayer(filePath = call.filePath)

                        if (call.isTwoWayVerified) {
                            OutlinedButton(
                                onClick = { onToggleTwoWayVerified(call.id, false) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("detail_unverify_two_way"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(stringResource(R.string.detail_unverify_button))
                            }
                        } else {
                            Button(
                                onClick = { onToggleTwoWayVerified(call.id, true) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("detail_verify_two_way"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = VaultEmerald500
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.size(8.dp))
                                Text(stringResource(R.string.detail_verify_button))
                            }
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = stringResource(R.string.detail_no_audio),
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp)
                            )
                        }
                    }

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.detail_metadata_title),
                                style = MaterialTheme.typography.titleMedium
                            )
                            HorizontalDivider()
                            MetaRow(stringResource(R.string.meta_direction), call.direction.name)
                            MetaRow(stringResource(R.string.meta_started), DateUtils.formatDisplayDateTime(call.startTime))
                            call.endTime?.let {
                                MetaRow(stringResource(R.string.meta_ended), DateUtils.formatDisplayDateTime(it))
                            }
                            MetaRow(stringResource(R.string.meta_duration), DateUtils.formatDuration(call.durationSeconds))
                            MetaRow(stringResource(R.string.meta_source), call.audioSource.name)
                            MetaRow(stringResource(R.string.meta_status), call.recordingStatus.name)
                            MetaRow(stringResource(R.string.meta_format), call.audioFormat)
                            MetaRow(stringResource(R.string.meta_size), DateUtils.formatBytes(call.fileSize))
                            call.fileName?.let { MetaRow(stringResource(R.string.meta_filename), it) }
                            call.errorDetails?.let { MetaRow(stringResource(R.string.meta_notes), it) }
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm && call != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(stringResource(R.string.delete_confirm_title)) },
            text = { Text(stringResource(R.string.delete_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete(call)
                        onBack()
                    }
                ) {
                    Text(
                        text = stringResource(R.string.action_confirm),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun MetaRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall
        )
    }
}

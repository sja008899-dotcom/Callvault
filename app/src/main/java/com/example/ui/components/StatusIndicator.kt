package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.database.AudioSourceLabel
import com.example.data.database.RecordingStatus
import com.example.shizuku.ShizukuStatus
import com.example.ui.theme.VaultAmber400
import com.example.ui.theme.VaultAmber950
import com.example.ui.theme.VaultEmerald500
import com.example.ui.theme.VaultEmerald950
import com.example.ui.theme.VaultRed400
import com.example.ui.theme.VaultRed950

@Composable
fun StatusIndicatorPill(
    isActive: Boolean,
    activeLabel: String,
    inactiveLabel: String,
    isLiveRecording: Boolean = false,
    modifier: Modifier = Modifier
) {
    val dotColor by animateColorAsState(
        targetValue = when {
            isLiveRecording -> VaultRed400
            isActive -> VaultEmerald500
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        label = "statusDotColor"
    )
    val bgColor = when {
        isLiveRecording -> VaultRed950
        isActive -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
        else -> MaterialTheme.colorScheme.surfaceVariant
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = bgColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = if (isActive) activeLabel else inactiveLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
fun SourceAndVerificationBadges(
    audioSource: AudioSourceLabel,
    recordingStatus: RecordingStatus,
    isTwoWayVerified: Boolean,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        when (audioSource) {
            AudioSourceLabel.SHIZUKU_VOICE_CALL -> {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = VaultEmerald950
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_shield),
                            contentDescription = null,
                            tint = VaultEmerald500,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = stringResource(R.string.badge_shizuku_2way),
                            style = MaterialTheme.typography.labelSmall,
                            color = VaultEmerald500
                        )
                    }
                }
            }

            AudioSourceLabel.MICROPHONE_ONLY -> {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = VaultAmber950
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_mic),
                            contentDescription = null,
                            tint = VaultAmber400,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = stringResource(R.string.badge_mic_only),
                            style = MaterialTheme.typography.labelSmall,
                            color = VaultAmber400
                        )
                    }
                }
            }

            AudioSourceLabel.SYSTEM_IMPORTED -> {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_folder_open),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = stringResource(R.string.badge_system_imported),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            AudioSourceLabel.NONE -> Unit
        }

        if (isTwoWayVerified) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = VaultEmerald950
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = VaultEmerald500,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = stringResource(R.string.badge_two_way_verified),
                        style = MaterialTheme.typography.labelSmall,
                        color = VaultEmerald500
                    )
                }
            }
        } else if (recordingStatus == RecordingStatus.FAILED || recordingStatus == RecordingStatus.PARTIAL) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = VaultRed950
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Warning,
                        contentDescription = null,
                        tint = VaultRed400,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = stringResource(
                            if (recordingStatus == RecordingStatus.FAILED) R.string.status_failed
                            else R.string.status_partial
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = VaultRed400
                    )
                }
            }
        } else if (audioSource != AudioSourceLabel.NONE) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Warning,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = stringResource(R.string.badge_unverified),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun ShizukuTwoWayCard(
    status: ShizukuStatus,
    onRequestPermission: () -> Unit,
    onOpenShizuku: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isReady = status == ShizukuStatus.READY
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isReady) {
                VaultEmerald950.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (isReady) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                        contentDescription = null,
                        tint = if (isReady) VaultEmerald500 else VaultAmber400,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = stringResource(R.string.shizuku_card_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isReady) VaultEmerald950 else VaultAmber950
                ) {
                    Text(
                        text = stringResource(
                            when (status) {
                                ShizukuStatus.READY -> R.string.shizuku_status_ready
                                ShizukuStatus.PERMISSION_REQUIRED -> R.string.shizuku_status_perm_required
                                ShizukuStatus.NOT_RUNNING -> R.string.shizuku_status_not_running
                                ShizukuStatus.NOT_INSTALLED -> R.string.shizuku_status_not_installed
                            }
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isReady) VaultEmerald500 else VaultAmber400,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = stringResource(
                    when (status) {
                        ShizukuStatus.READY -> R.string.shizuku_desc_ready
                        ShizukuStatus.PERMISSION_REQUIRED -> R.string.shizuku_desc_perm_required
                        ShizukuStatus.NOT_RUNNING -> R.string.shizuku_desc_not_running
                        ShizukuStatus.NOT_INSTALLED -> R.string.shizuku_desc_not_installed
                    }
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            when (status) {
                ShizukuStatus.PERMISSION_REQUIRED -> {
                    Button(
                        onClick = onRequestPermission,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("shizuku_grant_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(stringResource(R.string.shizuku_btn_grant))
                    }
                }

                ShizukuStatus.NOT_RUNNING -> {
                    OutlinedButton(
                        onClick = onOpenShizuku,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("shizuku_open_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(stringResource(R.string.shizuku_btn_open))
                    }
                }

                ShizukuStatus.NOT_INSTALLED -> {
                    OutlinedButton(
                        onClick = onOpenShizuku,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("shizuku_install_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(stringResource(R.string.shizuku_btn_get))
                    }
                }

                ShizukuStatus.READY -> Unit
            }
        }
    }
}

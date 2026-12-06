package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.capability.CompatibilityReport
import com.example.shizuku.ShizukuStatus
import com.example.ui.components.ShizukuTwoWayCard
import com.example.ui.theme.VaultEmerald500

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PermissionsScreen(
    report: CompatibilityReport?,
    shizukuStatus: ShizukuStatus,
    onPermissionsUpdated: () -> Unit,
    onLinkFolder: () -> Unit,
    onRequestShizukuPermission: () -> Unit,
    onOpenShizuku: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onFinishSetup: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        onPermissionsUpdated()
    }

    val perms = report?.permissions

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.perms_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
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
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.perms_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                ShizukuTwoWayCard(
                    status = shizukuStatus,
                    onRequestPermission = onRequestShizukuPermission,
                    onOpenShizuku = onOpenShizuku
                )

                PermissionWizardCard(
                    stepNumber = "1",
                    stepTitle = "Phone State (READ_PHONE_STATE)",
                    badge = stringResource(R.string.perms_required),
                    description = "Detects IDLE / RINGING / OFFHOOK call transitions once in background without asking per call.",
                    granted = perms?.readPhoneStateGranted == true,
                    onAction = { permissionLauncher.launch(Manifest.permission.READ_PHONE_STATE) },
                    testTag = "perm_grant_phone_state"
                )

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    PermissionWizardCard(
                        stepNumber = "2",
                        stepTitle = "Notifications (POST_NOTIFICATIONS)",
                        badge = stringResource(R.string.perms_required),
                        description = "Shows transparent active monitoring status and post-call import alerts.",
                        granted = perms?.postNotificationsGranted == true,
                        onAction = { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                        testTag = "perm_grant_notifications"
                    )
                }

                PermissionWizardCard(
                    stepNumber = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) "3" else "2",
                    stepTitle = "Samsung / System Recordings Folder (SAF)",
                    badge = stringResource(R.string.perms_required),
                    description = "Persisted folder access (e.g. Internal storage/Recordings/Call) so CallVault auto-imports system two-way recordings after each call.",
                    extraHint = stringResource(R.string.perms_samsung_folder_hint),
                    granted = perms?.hasLinkedFolderPermission == true,
                    onAction = onLinkFolder,
                    testTag = "perm_link_folder"
                )

                PermissionWizardCard(
                    stepNumber = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) "4" else "3",
                    stepTitle = "Microphone (RECORD_AUDIO)",
                    badge = stringResource(R.string.perms_optional),
                    description = "Only needed if you turn on Microphone Fallback (records local mic only; off by default).",
                    granted = perms?.recordAudioGranted == true,
                    onAction = { permissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                    testTag = "perm_grant_mic"
                )

                PermissionWizardCard(
                    stepNumber = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) "5" else "4",
                    stepTitle = "Contacts Lookup (READ_CONTACTS)",
                    badge = stringResource(R.string.perms_optional),
                    description = "Resolves caller display names when imported system recording filenames contain a number.",
                    granted = perms?.readContactsGranted == true,
                    onAction = { permissionLauncher.launch(Manifest.permission.READ_CONTACTS) },
                    testTag = "perm_grant_contacts"
                )

                PermissionWizardCard(
                    stepNumber = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) "6" else "5",
                    stepTitle = "Battery Optimization (One UI)",
                    badge = stringResource(R.string.perms_optional),
                    description = "Set CallVault to Unrestricted battery usage so Samsung One UI does not kill TelephonyCallback monitoring.",
                    granted = perms?.ignoringBatteryOptimizations == true,
                    onAction = onOpenBatterySettings,
                    testTag = "perm_battery_settings"
                )

                Spacer(modifier = Modifier.height(6.dp))

                Button(
                    onClick = onFinishSetup,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("perms_finish_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(stringResource(R.string.perms_finish_btn))
                }
            }
        }
    }
}

@Composable
private fun PermissionWizardCard(
    stepNumber: String,
    stepTitle: String,
    badge: String,
    description: String,
    granted: Boolean,
    onAction: () -> Unit,
    testTag: String,
    extraHint: String? = null
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                ) {
                    Text(
                        text = stepNumber,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Text(
                    text = stepTitle,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (extraHint != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                ) {
                    Text(
                        text = extraHint,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (granted) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = VaultEmerald500
                        )
                        Text(
                            text = stringResource(R.string.perms_granted),
                            style = MaterialTheme.typography.labelMedium,
                            color = VaultEmerald500
                        )
                    }
                } else {
                    Text(
                        text = stringResource(R.string.perms_missing),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                OutlinedButton(
                    onClick = onAction,
                    modifier = Modifier.testTag(testTag)
                ) {
                    Text(stringResource(R.string.perms_grant_btn))
                }
            }
        }
    }
}

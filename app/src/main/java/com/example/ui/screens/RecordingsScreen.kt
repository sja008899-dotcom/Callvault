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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.database.CallDirection
import com.example.data.database.CallEntity
import com.example.ui.components.RecordingCard
import com.example.ui.viewmodel.DateRangeFilter
import com.example.ui.viewmodel.RecordingsFilter

@Composable
fun RecordingsScreen(
    recordings: List<CallEntity>,
    filter: RecordingsFilter,
    hasLinkedFolder: Boolean,
    onDirectionChange: (CallDirection?) -> Unit,
    onSearchChange: (String) -> Unit,
    onDateRangeChange: (DateRangeFilter) -> Unit,
    onScanLinkedFolder: () -> Unit,
    onManualImport: () -> Unit,
    onOpenDetail: (Long) -> Unit,
    onShareCall: (CallEntity) -> Unit,
    onDeleteCall: (CallEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    var pendingDeleteCall by remember { mutableStateOf<CallEntity?>(null) }

    val tabs = listOf(
        null to stringResource(R.string.tab_all),
        CallDirection.INCOMING to stringResource(R.string.tab_incoming),
        CallDirection.OUTGOING to stringResource(R.string.tab_outgoing),
        CallDirection.UNKNOWN to stringResource(R.string.tab_unknown)
    )
    val selectedTabIndex = tabs.indexOfFirst { it.first == filter.direction }.coerceAtLeast(0)

    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        TabRow(selectedTabIndex = selectedTabIndex) {
            tabs.forEachIndexed { idx, (dir, label) ->
                Tab(
                    selected = idx == selectedTabIndex,
                    onClick = { onDirectionChange(dir) },
                    text = { Text(label, maxLines = 1) },
                    modifier = Modifier.testTag("recordings_tab_${dir?.name ?: "ALL"}")
                )
            }
        }

        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = filter.query,
                onValueChange = onSearchChange,
                placeholder = { Text(stringResource(R.string.search_placeholder)) },
                leadingIcon = {
                    Icon(imageVector = Icons.Filled.Search, contentDescription = null)
                },
                trailingIcon = {
                    if (filter.query.isNotEmpty()) {
                        IconButton(onClick = { onSearchChange("") }) {
                            Icon(imageVector = Icons.Filled.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("recordings_search_input")
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DateRangeChip(
                    label = stringResource(R.string.filter_all_time),
                    selected = filter.dateRange == DateRangeFilter.ALL,
                    onClick = { onDateRangeChange(DateRangeFilter.ALL) }
                )
                DateRangeChip(
                    label = stringResource(R.string.filter_today),
                    selected = filter.dateRange == DateRangeFilter.TODAY,
                    onClick = { onDateRangeChange(DateRangeFilter.TODAY) }
                )
                DateRangeChip(
                    label = stringResource(R.string.filter_7_days),
                    selected = filter.dateRange == DateRangeFilter.LAST_7_DAYS,
                    onClick = { onDateRangeChange(DateRangeFilter.LAST_7_DAYS) }
                )
                DateRangeChip(
                    label = stringResource(R.string.filter_30_days),
                    selected = filter.dateRange == DateRangeFilter.LAST_30_DAYS,
                    onClick = { onDateRangeChange(DateRangeFilter.LAST_30_DAYS) }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (hasLinkedFolder) {
                    OutlinedButton(
                        onClick = onScanLinkedFolder,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(stringResource(R.string.home_scan_folder), maxLines = 1)
                    }
                }
                OutlinedButton(
                    onClick = onManualImport,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_audio_file),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(stringResource(R.string.home_manual_import), maxLines = 1)
                }
            }
        }

        if (recordings.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = stringResource(R.string.home_empty_title),
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = stringResource(R.string.home_empty_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                items(recordings, key = { it.id }) { call ->
                    RecordingCard(
                        call = call,
                        onClick = { onOpenDetail(call.id) },
                        onShare = { onShareCall(call) },
                        onDelete = { pendingDeleteCall = call },
                        modifier = Modifier.widthIn(max = 600.dp)
                    )
                }
            }
        }
    }

    pendingDeleteCall?.let { callToDelete ->
        AlertDialog(
            onDismissRequest = { pendingDeleteCall = null },
            title = { Text(stringResource(R.string.delete_confirm_title)) },
            text = { Text(stringResource(R.string.delete_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteCall(callToDelete)
                        pendingDeleteCall = null
                    },
                    modifier = Modifier.testTag("confirm_delete_button")
                ) {
                    Text(
                        text = stringResource(R.string.action_confirm),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteCall = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun DateRangeChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) }
    )
}

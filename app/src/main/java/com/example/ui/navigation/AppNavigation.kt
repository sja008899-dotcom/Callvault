package com.example.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.R
import com.example.ui.screens.ConsentScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.PermissionsScreen
import com.example.ui.screens.RecordingDetailScreen
import com.example.ui.screens.RecordingsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.viewmodel.CallVaultViewModel
import kotlinx.serialization.Serializable

@Serializable
data object HomeRoute

@Serializable
data object RecordingsRoute

@Serializable
data class RecordingDetailRoute(val callId: Long)

@Serializable
data object SettingsRoute

@Serializable
data object PermissionsRoute

@Composable
fun CallVaultAppNavigation(
    viewModel: CallVaultViewModel,
    isExpandedWidth: Boolean,
    onLaunchSafFolderPicker: () -> Unit,
    onLaunchManualImportPicker: () -> Unit
) {
    val homeState by viewModel.homeUiState.collectAsStateWithLifecycle()
    val recordings by viewModel.filteredRecordings.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val logs by viewModel.logs.collectAsStateWithLifecycle()
    val context = LocalContext.current

    if (!homeState.settings.consentAccepted) {
        ConsentScreen(onAccept = { viewModel.acceptConsent() })
        return
    }

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    val showTopLevelNav = currentDestination?.hasRoute<HomeRoute>() == true ||
        currentDestination?.hasRoute<RecordingsRoute>() == true ||
        currentDestination?.hasRoute<SettingsRoute>() == true

    val homeFilled = rememberVectorPainter(Icons.Filled.Home)
    val homeOutlined = rememberVectorPainter(Icons.Outlined.Home)
    val audioIcon = painterResource(R.drawable.ic_audio_file)
    val settingsFilled = rememberVectorPainter(Icons.Filled.Settings)
    val settingsOutlined = rememberVectorPainter(Icons.Outlined.Settings)

    val navItems: List<Triple<Any, String, Pair<Painter, Painter>>> = listOf(
        Triple(HomeRoute, stringResource(R.string.nav_home), homeFilled to homeOutlined),
        Triple(RecordingsRoute, stringResource(R.string.nav_recordings), audioIcon to audioIcon),
        Triple(SettingsRoute, stringResource(R.string.nav_settings), settingsFilled to settingsOutlined)
    )

    val navigateTopLevel: (Any) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        bottomBar = {
            if (showTopLevelNav && !isExpandedWidth) {
                NavigationBar {
                    navItems.forEach { (route, label, icons) ->
                        val selected = when (route) {
                            is HomeRoute -> currentDestination?.hasRoute<HomeRoute>() == true
                            is RecordingsRoute -> currentDestination?.hasRoute<RecordingsRoute>() == true
                            is SettingsRoute -> currentDestination?.hasRoute<SettingsRoute>() == true
                            else -> false
                        }
                        NavigationBarItem(
                            selected = selected,
                            onClick = { navigateTopLevel(route) },
                            icon = {
                                Icon(
                                    painter = if (selected) icons.first else icons.second,
                                    contentDescription = label
                                )
                            },
                            label = { Text(label) },
                            modifier = Modifier.testTag("nav_${label.lowercase()}")
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (showTopLevelNav && isExpandedWidth) {
                NavigationRail {
                    navItems.forEach { (route, label, icons) ->
                        val selected = when (route) {
                            is HomeRoute -> currentDestination?.hasRoute<HomeRoute>() == true
                            is RecordingsRoute -> currentDestination?.hasRoute<RecordingsRoute>() == true
                            is SettingsRoute -> currentDestination?.hasRoute<SettingsRoute>() == true
                            else -> false
                        }
                        NavigationRailItem(
                            selected = selected,
                            onClick = { navigateTopLevel(route) },
                            icon = {
                                Icon(
                                    painter = if (selected) icons.first else icons.second,
                                    contentDescription = label
                                )
                            },
                            label = { Text(label) }
                        )
                    }
                }
            }

            Box(modifier = Modifier.weight(1f)) {
                NavHost(
                    navController = navController,
                    startDestination = HomeRoute
                ) {
                    composable<HomeRoute> {
                        HomeScreen(
                            uiState = homeState,
                            onToggleAutoMonitor = { viewModel.setAutoMonitorEnabled(it) },
                            onScanLinkedFolder = { viewModel.scanLinkedFolderNow() },
                            onManualImport = onLaunchManualImportPicker,
                            onLinkFolder = onLaunchSafFolderPicker,
                            onRequestShizukuPermission = { viewModel.requestShizukuPermission() },
                            onOpenShizuku = { viewModel.openShizukuApp() },
                            onOpenPermissionsWizard = { navController.navigate(PermissionsRoute) },
                            onOpenCallDetail = { callId ->
                                navController.navigate(RecordingDetailRoute(callId))
                            },
                            onDismissBanner = { viewModel.dismissBanner() }
                        )
                    }

                    composable<RecordingsRoute> {
                        RecordingsScreen(
                            recordings = recordings,
                            filter = filter,
                            hasLinkedFolder = homeState.capabilityReport?.linkedSystemRecorderFolder == true,
                            onDirectionChange = { viewModel.updateDirectionFilter(it) },
                            onSearchChange = { viewModel.updateSearchQuery(it) },
                            onDateRangeChange = { viewModel.updateDateRange(it) },
                            onScanLinkedFolder = { viewModel.scanLinkedFolderNow() },
                            onManualImport = onLaunchManualImportPicker,
                            onOpenDetail = { callId ->
                                navController.navigate(RecordingDetailRoute(callId))
                            },
                            onShareCall = { call ->
                                viewModel.buildShareIntent(call)?.let { intent ->
                                    context.startActivity(
                                        android.content.Intent.createChooser(
                                            intent,
                                            context.getString(R.string.action_share)
                                        )
                                    )
                                }
                            },
                            onDeleteCall = { viewModel.deleteCall(it) }
                        )
                    }

                    composable<RecordingDetailRoute> { backStackEntry ->
                        val route: RecordingDetailRoute = backStackEntry.toRoute()
                        val call by viewModel.observeCallById(route.callId)
                            .collectAsStateWithLifecycle(initialValue = null)
                        RecordingDetailScreen(
                            call = call,
                            onBack = { navController.popBackStack() },
                            onToggleTwoWayVerified = { id, verified ->
                                viewModel.setTwoWayVerified(id, verified)
                            },
                            onShare = { entity ->
                                viewModel.buildShareIntent(entity)?.let { intent ->
                                    context.startActivity(
                                        android.content.Intent.createChooser(
                                            intent,
                                            context.getString(R.string.action_share)
                                        )
                                    )
                                }
                            },
                            onDelete = { viewModel.deleteCall(it) }
                        )
                    }

                    composable<SettingsRoute> {
                        SettingsScreen(
                            settings = homeState.settings,
                            report = homeState.capabilityReport,
                            shizukuStatus = homeState.shizukuStatus,
                            logs = logs,
                            privilegedStubReason = viewModel.privilegedUnavailableReason,
                            onLinkFolder = onLaunchSafFolderPicker,
                            onUnlinkFolder = { viewModel.unlinkSafFolder() },
                            onToggleAutoMonitor = { viewModel.setAutoMonitorEnabled(it) },
                            onToggleAutoImport = { viewModel.setAutoImportEnabled(it) },
                            onToggleExportMediaStore = { viewModel.setExportToMediaStore(it) },
                            onToggleMicFallback = { viewModel.setMicFallbackEnabled(it) },
                            onSelectAudioQuality = { viewModel.setAudioQuality(it) },
                            onSelectCleanupDays = { viewModel.setAutoCleanupDays(it) },
                            onToggleAppLock = { viewModel.setAppLockEnabled(it) },
                            onSelectLanguage = { viewModel.setAppLanguage(it) },
                            onRequestShizukuPermission = { viewModel.requestShizukuPermission() },
                            onOpenShizuku = { viewModel.openShizukuApp() },
                            onOpenPermissionsWizard = { navController.navigate(PermissionsRoute) },
                            onOpenBatterySettings = { viewModel.openBatterySettings() },
                            onViewDisclosure = { viewModel.resetConsentForReview() },
                            onClearLogs = { viewModel.clearLogs() }
                        )
                    }

                    composable<PermissionsRoute> {
                        PermissionsScreen(
                            report = homeState.capabilityReport,
                            shizukuStatus = homeState.shizukuStatus,
                            onPermissionsUpdated = { viewModel.refreshCapabilityReport() },
                            onLinkFolder = onLaunchSafFolderPicker,
                            onRequestShizukuPermission = { viewModel.requestShizukuPermission() },
                            onOpenShizuku = { viewModel.openShizukuApp() },
                            onOpenBatterySettings = { viewModel.openBatterySettings() },
                            onFinishSetup = {
                                viewModel.completeSetupWizard()
                                navController.popBackStack()
                            },
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }
}

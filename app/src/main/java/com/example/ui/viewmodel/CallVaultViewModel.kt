package com.example.ui.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.CallVaultApplication
import com.example.capability.CompatibilityReport
import com.example.data.database.CallDirection
import com.example.data.database.CallEntity
import com.example.data.preferences.AppLanguage
import com.example.data.preferences.UserSettings
import com.example.recording.AudioQuality
import com.example.recording.RecordingControllerState
import com.example.service.CallMonitorService
import com.example.service.RecordingService
import com.example.shizuku.ShizukuStatus
import com.example.storage.ImportSummary
import com.example.telephony.CallSession
import com.example.utils.Logger
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

enum class DateRangeFilter(val days: Int?) {
    ALL(null),
    TODAY(1),
    LAST_7_DAYS(7),
    LAST_30_DAYS(30)
}

data class HomeUiState(
    val settings: UserSettings = UserSettings(),
    val capabilityReport: CompatibilityReport? = null,
    val shizukuStatus: ShizukuStatus = ShizukuStatus.NOT_INSTALLED,
    val isMonitorRunning: Boolean = false,
    val isMicRecordingActive: Boolean = false,
    val activeCallSession: CallSession? = null,
    val recordingControllerState: RecordingControllerState = RecordingControllerState.STOPPED,
    val totalCalls: Int = 0,
    val recordedFileCount: Int = 0,
    val verifiedTwoWayCount: Int = 0,
    val totalLibraryBytes: Long = 0L,
    val recentCalls: List<CallEntity> = emptyList(),
    val lastImportSummary: ImportSummary? = null,
    val isImporting: Boolean = false,
    val statusBannerMessage: String? = null
)

data class RecordingsFilter(
    val direction: CallDirection? = null,
    val query: String = "",
    val dateRange: DateRangeFilter = DateRangeFilter.ALL
)

class CallVaultViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as CallVaultApplication
    private val container = app.container

    private val _filter = MutableStateFlow(RecordingsFilter())
    val filter: StateFlow<RecordingsFilter> = _filter.asStateFlow()

    private val _lastImportSummary = MutableStateFlow<ImportSummary?>(null)
    private val _isImporting = MutableStateFlow(false)
    private val _statusBanner = MutableStateFlow<String?>(null)
    private val _capabilityRefreshTick = MutableStateFlow(0)
    private val _logs = MutableStateFlow<List<String>>(emptyList())
    val logs: StateFlow<List<String>> = _logs.asStateFlow()

    val shizukuStatus: StateFlow<ShizukuStatus> = container.shizukuManager.status

    val settings: StateFlow<UserSettings> = container.settingsRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserSettings())

    val capabilityReport: StateFlow<CompatibilityReport?> = combine(
        settings,
        _capabilityRefreshTick
    ) { currentSettings, _ ->
        container.capabilityChecker.inspect(currentSettings)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val filteredRecordings: StateFlow<List<CallEntity>> = _filter.flatMapLatest { f ->
        val fromMillis = f.dateRange.days?.let { days ->
            System.currentTimeMillis() - (days.toLong() * 24L * 60L * 60L * 1000L)
        }
        container.callRepository.observeFilteredCalls(
            direction = f.direction,
            query = f.query.trim(),
            fromTime = fromMillis,
            toTime = null
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val statsFlow = combine(
        container.callRepository.observeTotalCallCount(),
        container.callRepository.observeRecordedFileCount(),
        container.callRepository.observeVerifiedTwoWayCount(),
        container.callRepository.observeTotalFileSizeBytes(),
        container.callRepository.observeRecentCalls(8)
    ) { total, files, verified, bytes, recent ->
        StatsTuple(total, files, verified, bytes, recent)
    }

    private val serviceStateFlow = combine(
        CallMonitorService.isMonitoring,
        RecordingService.isRecordingActive,
        container.callStateManager.activeSession,
        container.recordingController.state,
        shizukuStatus
    ) { monitoring, micActive, activeSession, ctrlState, shizuku ->
        ServiceTuple(monitoring, micActive, activeSession, ctrlState, shizuku)
    }

    val homeUiState: StateFlow<HomeUiState> = combine(
        settings,
        capabilityReport,
        statsFlow,
        serviceStateFlow,
        combine(_lastImportSummary, _isImporting, _statusBanner) { imp, busy, msg ->
            Triple(imp, busy, msg)
        }
    ) { currentSettings, report, stats, svc, extra ->
        HomeUiState(
            settings = currentSettings,
            capabilityReport = report,
            shizukuStatus = svc.shizukuStatus,
            isMonitorRunning = svc.monitoring,
            isMicRecordingActive = svc.micActive || svc.ctrlState == RecordingControllerState.RECORDING,
            activeCallSession = svc.activeSession,
            recordingControllerState = svc.ctrlState,
            totalCalls = stats.totalCalls,
            recordedFileCount = stats.recordedFiles,
            verifiedTwoWayCount = stats.verifiedTwoWay,
            totalLibraryBytes = stats.totalBytes,
            recentCalls = stats.recentCalls,
            lastImportSummary = extra.first,
            isImporting = extra.second,
            statusBannerMessage = extra.third
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HomeUiState())

    init {
        refreshCapabilityReport()
        refreshLogs()
        viewModelScope.launch {
            autoConfigureRecordingIfReady()
            val snap = container.settingsRepository.getSnapshot()
            if (snap.autoImportEnabled && container.nativeSystemProvider.isLinkedAndReady()) {
                scanLinkedFolderNow()
            }
            if (snap.autoCleanupDays > 0) {
                container.storageManager.runAutoCleanup(snap.autoCleanupDays, container.callRepository)
            }
        }
    }

    fun refreshCapabilityReport() {
        container.shizukuManager.refreshStatus()
        _capabilityRefreshTick.value++
        viewModelScope.launch {
            autoConfigureRecordingIfReady()
        }
    }

    private suspend fun autoConfigureRecordingIfReady() {
        val snap = container.settingsRepository.getSnapshot()
        if (!snap.consentAccepted) return

        val phoneGranted = container.permissionManager.isPhoneStateGranted()
        val micGranted = container.permissionManager.isRecordAudioGranted()

        if (phoneGranted && !snap.autoMonitorEnabled && !snap.autoMonitorUserDisabled) {
            container.settingsRepository.setAutoMonitorEnabled(true)
            val res = CallMonitorService.start(app)
            if (res.isSuccess) {
                Logger.i("CallVaultViewModel", "Auto-enabled call monitoring service")
            } else {
                Logger.w("CallVaultViewModel", "Auto-start CallMonitorService blocked", res.exceptionOrNull())
            }
        } else if (snap.autoMonitorEnabled && phoneGranted && !CallMonitorService.isMonitoring.value) {
            CallMonitorService.start(app)
        }

        if (micGranted && !snap.micFallbackEnabled && !snap.micFallbackUserDisabled) {
            container.settingsRepository.setMicFallbackEnabled(true)
            if (phoneGranted) {
                CallMonitorService.start(app)
            }
            Logger.i("CallVaultViewModel", "Auto-enabled MICROPHONE_ONLY automatic recording for calls")
        }
    }

    fun refreshLogs() {
        _logs.value = Logger.readRecentLogs()
    }

    fun clearLogs() {
        Logger.clearAllLogs()
        refreshLogs()
    }

    fun dismissBanner() {
        _statusBanner.value = null
        _lastImportSummary.value = null
    }

    fun reportUiError(message: String) {
        _statusBanner.value = message
        refreshLogs()
    }

    fun acceptConsent() {
        viewModelScope.launch {
            container.settingsRepository.setConsentAccepted(true)
            autoConfigureRecordingIfReady()
        }
    }

    fun resetConsentForReview() {
        viewModelScope.launch {
            container.settingsRepository.setConsentAccepted(false)
        }
    }

    fun completeSetupWizard() {
        viewModelScope.launch {
            container.settingsRepository.setSetupWizardCompleted(true)
            autoConfigureRecordingIfReady()
            _capabilityRefreshTick.value++
        }
    }

    fun setAutoMonitorEnabled(enabled: Boolean) {
        viewModelScope.launch {
            if (enabled && !container.permissionManager.isPhoneStateGranted()) {
                _statusBanner.value = "Grant READ_PHONE_STATE in Permissions first."
                return@launch
            }
            container.settingsRepository.setAutoMonitorUserDisabled(!enabled)
            container.settingsRepository.setAutoMonitorEnabled(enabled)
            if (enabled) {
                val res = CallMonitorService.start(app)
                if (res.isFailure) {
                    _statusBanner.value = res.exceptionOrNull()?.message ?: "Failed to start monitor service"
                }
            } else {
                CallMonitorService.stop(app)
            }
        }
    }

    fun setAutoImportEnabled(enabled: Boolean) {
        viewModelScope.launch {
            container.settingsRepository.setAutoImportEnabled(enabled)
        }
    }

    fun setMicFallbackEnabled(enabled: Boolean) {
        viewModelScope.launch {
            container.settingsRepository.setMicFallbackUserDisabled(!enabled)
            container.settingsRepository.setMicFallbackEnabled(enabled)
            _capabilityRefreshTick.value++
        }
    }

    fun setExportToMediaStore(enabled: Boolean) {
        viewModelScope.launch {
            container.settingsRepository.setExportToMediaStore(enabled)
        }
    }

    fun setAudioQuality(quality: AudioQuality) {
        viewModelScope.launch {
            container.settingsRepository.setAudioQuality(quality)
        }
    }

    fun setAutoCleanupDays(days: Int) {
        viewModelScope.launch {
            container.settingsRepository.setAutoCleanupDays(days)
            if (days > 0) {
                container.storageManager.runAutoCleanup(days, container.callRepository)
            }
            refreshCapabilityReport()
        }
    }

    fun setAppLockEnabled(enabled: Boolean) {
        viewModelScope.launch {
            container.settingsRepository.setAppLockEnabled(enabled)
        }
    }

    fun setAppLanguage(language: AppLanguage) {
        viewModelScope.launch {
            container.settingsRepository.setAppLanguage(language)
        }
    }

    fun linkSafFolder(uri: Uri, displayName: String?) {
        viewModelScope.launch {
            runCatching {
                app.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }.onFailure {
                Logger.w("CallVaultViewModel", "takePersistableUriPermission failed", it)
            }
            container.settingsRepository.setLinkedFolder(uri.toString(), displayName ?: uri.lastPathSegment)
            refreshCapabilityReport()
            scanLinkedFolderNow()
        }
    }

    fun unlinkSafFolder() {
        viewModelScope.launch {
            container.settingsRepository.setLinkedFolder(null, null)
            refreshCapabilityReport()
        }
    }

    fun scanLinkedFolderNow() {
        if (_isImporting.value) return
        viewModelScope.launch {
            _isImporting.value = true
            try {
                val summary = container.recordingImporter.scanLinkedFolder()
                _lastImportSummary.value = summary
                refreshCapabilityReport()
                refreshLogs()
            } finally {
                _isImporting.value = false
            }
        }
    }

    fun importManualFiles(uris: List<Uri>) {
        if (uris.isEmpty() || _isImporting.value) return
        viewModelScope.launch {
            _isImporting.value = true
            try {
                val summary = container.recordingImporter.importManualUris(uris)
                _lastImportSummary.value = summary
                refreshCapabilityReport()
                refreshLogs()
            } finally {
                _isImporting.value = false
            }
        }
    }

    fun updateDirectionFilter(direction: CallDirection?) {
        _filter.value = _filter.value.copy(direction = direction)
    }

    fun updateSearchQuery(query: String) {
        _filter.value = _filter.value.copy(query = query)
    }

    fun updateDateRange(range: DateRangeFilter) {
        _filter.value = _filter.value.copy(dateRange = range)
    }

    fun observeCallById(id: Long): Flow<CallEntity?> = container.callRepository.observeCallById(id)

    fun setTwoWayVerified(callId: Long, verified: Boolean) {
        viewModelScope.launch {
            container.callRepository.setTwoWayVerified(callId, verified)
            Logger.i("CallVaultViewModel", "User set twoWayVerified=$verified for callId=$callId")
            refreshLogs()
        }
    }

    fun deleteCall(call: CallEntity) {
        viewModelScope.launch {
            container.callRepository.deleteCallAndFile(call)
            refreshCapabilityReport()
        }
    }

    fun buildShareIntent(call: CallEntity): Intent? {
        val path = call.filePath ?: return null
        val file = File(path)
        if (!file.exists()) return null
        val uri = FileProvider.getUriForFile(
            app,
            "${app.packageName}.fileprovider",
            file
        )
        return Intent(Intent.ACTION_SEND).apply {
            type = "audio/*"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun openAppSettings() {
        runCatching {
            app.startActivity(container.permissionManager.buildAppSettingsIntent())
        }.onFailure {
            Logger.w("CallVaultViewModel", "Failed opening app settings", it)
            _statusBanner.value = "Unable to open App Settings (${it.javaClass.simpleName})."
        }
    }

    fun openBatterySettings() {
        runCatching {
            app.startActivity(container.permissionManager.buildBatteryOptimizationSettingsIntent())
        }.onFailure {
            Logger.w("CallVaultViewModel", "Failed opening battery settings, falling back to app settings", it)
            openAppSettings()
        }
    }

    fun requestShizukuPermission() {
        val ok = container.shizukuManager.requestPermission()
        if (!ok) {
            openShizukuApp()
        } else {
            _capabilityRefreshTick.value++
        }
    }

    fun openShizukuApp() {
        runCatching {
            app.startActivity(container.shizukuManager.buildOpenShizukuOrDownloadIntent())
        }.onFailure {
            Logger.w("CallVaultViewModel", "Failed launching Shizuku or browser", it)
            _statusBanner.value = "Unable to open Shizuku (${it.javaClass.simpleName})."
        }
    }

    val privilegedUnavailableReason: String
        get() = container.privilegedProvider.unavailableReason

    private data class StatsTuple(
        val totalCalls: Int,
        val recordedFiles: Int,
        val verifiedTwoWay: Int,
        val totalBytes: Long,
        val recentCalls: List<CallEntity>
    )

    private data class ServiceTuple(
        val monitoring: Boolean,
        val micActive: Boolean,
        val activeSession: CallSession?,
        val ctrlState: RecordingControllerState,
        val shizukuStatus: ShizukuStatus
    )
}

package com.example

import android.app.Application
import com.example.capability.DeviceCapabilityChecker
import com.example.data.database.CallDatabase
import com.example.data.preferences.SettingsRepository
import com.example.data.repository.CallRepository
import com.example.permissions.PermissionManager
import com.example.recording.MicrophoneFallbackProvider
import com.example.recording.NativeSystemRecordingProvider
import com.example.recording.PrivilegedCallRecordingProvider
import com.example.recording.RecordingController
import com.example.recording.RecordingPolicy
import com.example.recording.RecordingValidator
import com.example.service.NotificationChannels
import com.example.shizuku.ShizukuCallCaptureProvider
import com.example.shizuku.ShizukuManager
import com.example.storage.RecordingImporter
import com.example.storage.RecordingStorage
import com.example.storage.StorageManager
import com.example.telephony.CallStateManager
import com.example.utils.Logger

class AppContainer(application: Application) {
    val database: CallDatabase = CallDatabase.getInstance(application)
    val callRepository: CallRepository = CallRepository(database.callDao())
    val settingsRepository: SettingsRepository = SettingsRepository(application)
    val permissionManager: PermissionManager = PermissionManager(application)
    val recordingStorage: RecordingStorage = RecordingStorage(application)
    val storageManager: StorageManager = StorageManager(application, recordingStorage)
    val recordingImporter: RecordingImporter = RecordingImporter(
        context = application,
        callRepository = callRepository,
        settingsRepository = settingsRepository,
        recordingStorage = recordingStorage
    )
    val capabilityChecker: DeviceCapabilityChecker = DeviceCapabilityChecker(
        context = application,
        permissionManager = permissionManager,
        storageManager = storageManager
    )
    val callStateManager: CallStateManager = CallStateManager()
    val recordingPolicy: RecordingPolicy = RecordingPolicy()
    val recordingValidator: RecordingValidator = RecordingValidator()
    val shizukuManager: ShizukuManager = ShizukuManager(application)
    val shizukuProvider: ShizukuCallCaptureProvider = ShizukuCallCaptureProvider(shizukuManager)
    val micFallbackProvider: MicrophoneFallbackProvider = MicrophoneFallbackProvider(application)
    val privilegedProvider: PrivilegedCallRecordingProvider = PrivilegedCallRecordingProvider()
    val nativeSystemProvider: NativeSystemRecordingProvider = NativeSystemRecordingProvider(
        settingsRepository = settingsRepository,
        permissionManager = permissionManager,
        recordingImporter = recordingImporter
    )
    val recordingController: RecordingController = RecordingController(
        micProvider = micFallbackProvider,
        shizukuProvider = shizukuProvider,
        recordingStorage = recordingStorage,
        recordingValidator = recordingValidator,
        callRepository = callRepository
    )
}

class CallVaultApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        Logger.init(this)
        installCrashLogger()
        NotificationChannels.createAll(this)
        container = AppContainer(this)
        Logger.i("CallVaultApp", "Application initialized")
    }

    private fun installCrashLogger() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                Logger.e("UncaughtCrash", "Thread=${thread.name}", throwable)
            }
            previous?.uncaughtException(thread, throwable)
        }
    }
}

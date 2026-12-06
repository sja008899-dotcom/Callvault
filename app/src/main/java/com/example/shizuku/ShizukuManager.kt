package com.example.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.net.Uri
import android.os.IBinder
import com.example.BuildConfig
import com.example.utils.Logger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku

enum class ShizukuStatus {
    NOT_INSTALLED,
    NOT_RUNNING,
    PERMISSION_REQUIRED,
    READY
}

class ShizukuManager(private val context: Context) {

    private val _status = MutableStateFlow(inspectStatus())
    val status: StateFlow<ShizukuStatus> = _status.asStateFlow()

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        refreshStatus()
    }
    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        refreshStatus()
    }
    private val permissionListener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
        if (requestCode == SHIZUKU_PERMISSION_REQUEST_CODE) {
            Logger.i("ShizukuManager", "Shizuku permission result=$grantResult")
            refreshStatus()
        }
    }

    init {
        runCatching {
            Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
            Shizuku.addBinderDeadListener(binderDeadListener)
            Shizuku.addRequestPermissionResultListener(permissionListener)
        }
        refreshStatus()
    }

    fun refreshStatus(): ShizukuStatus {
        val current = inspectStatus()
        _status.value = current
        return current
    }

    fun isReady(): Boolean = refreshStatus() == ShizukuStatus.READY

    fun isShizukuInstalled(): Boolean {
        return runCatching {
            context.packageManager.getPackageInfo(ShizukuRecorderContract.SHIZUKU_PACKAGE_NAME, 0)
            true
        }.getOrDefault(false)
    }

    private fun inspectStatus(): ShizukuStatus {
        val binderAlive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        if (!binderAlive) {
            return if (isShizukuInstalled()) ShizukuStatus.NOT_RUNNING else ShizukuStatus.NOT_INSTALLED
        }
        val granted = runCatching {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
        return if (granted) ShizukuStatus.READY else ShizukuStatus.PERMISSION_REQUIRED
    }

    fun requestPermission(): Boolean {
        return runCatching {
            if (!Shizuku.pingBinder()) return false
            if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                refreshStatus()
                return true
            }
            if (!Shizuku.shouldShowRequestPermissionRationale() || true) {
                Shizuku.requestPermission(SHIZUKU_PERMISSION_REQUEST_CODE)
            }
            true
        }.onFailure {
            Logger.w("ShizukuManager", "Shizuku.requestPermission failed", it)
        }.getOrDefault(false)
    }

    fun buildOpenShizukuOrDownloadIntent(): Intent {
        val launchIntent = context.packageManager
            .getLaunchIntentForPackage(ShizukuRecorderContract.SHIZUKU_PACKAGE_NAME)
        if (launchIntent != null) {
            return launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    suspend fun bindRecorderService(timeoutMillis: Long = 3500L): Pair<IBinder, ServiceConnection>? {
        if (!isReady()) return null
        val deferred = CompletableDeferred<IBinder?>()
        val args = buildUserServiceArgs()
        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                if (service != null && service.pingBinder()) {
                    deferred.complete(service)
                } else {
                    deferred.complete(null)
                }
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                if (!deferred.isCompleted) {
                    deferred.complete(null)
                }
            }
        }

        val bound = runCatching {
            Shizuku.bindUserService(args, connection)
            true
        }.onFailure {
            Logger.e("ShizukuManager", "Shizuku.bindUserService failed", it)
        }.getOrDefault(false)

        if (!bound) return null

        val binder = withTimeoutOrNull(timeoutMillis) { deferred.await() }
        if (binder == null) {
            unbindRecorderService(connection)
            return null
        }
        return binder to connection
    }

    fun unbindRecorderService(connection: ServiceConnection) {
        runCatching {
            Shizuku.unbindUserService(buildUserServiceArgs(), connection, true)
        }
    }

    private fun buildUserServiceArgs(): Shizuku.UserServiceArgs {
        return Shizuku.UserServiceArgs(
            ComponentName(context.packageName, ShizukuRecorderUserService::class.java.name)
        )
            .daemon(false)
            .processNameSuffix("recorder")
            .tag("callvault_recorder")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)
    }

    companion object {
        const val SHIZUKU_PERMISSION_REQUEST_CODE = 4201
    }
}

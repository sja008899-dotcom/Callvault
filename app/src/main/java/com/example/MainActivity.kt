package com.example

import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.documentfile.provider.DocumentFile
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.preferences.AppLanguage
import com.example.ui.navigation.CallVaultAppNavigation
import com.example.ui.theme.CallVaultTheme
import com.example.ui.viewmodel.CallVaultViewModel
import com.example.utils.Logger
import java.util.Locale

class MainActivity : FragmentActivity() {

    private val viewModel: CallVaultViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            var unlocked by remember { mutableStateOf(false) }
            var pickerErrorMessage by remember { mutableStateOf<String?>(null) }

            val baseContext = LocalContext.current
            val localizedContext = remember(baseContext, settings.appLanguage) {
                createLocalizedContext(baseContext, settings.appLanguage)
            }
            val layoutDirection = remember(settings.appLanguage) {
                when (settings.appLanguage) {
                    AppLanguage.PERSIAN -> LayoutDirection.Rtl
                    AppLanguage.ENGLISH -> LayoutDirection.Ltr
                    AppLanguage.SYSTEM -> {
                        if (Locale.getDefault().language == "fa" || Locale.getDefault().language == "ar") {
                            LayoutDirection.Rtl
                        } else {
                            LayoutDirection.Ltr
                        }
                    }
                }
            }

            val folderPickerLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocumentTree()
            ) { uri ->
                if (uri != null) {
                    val name = runCatching {
                        DocumentFile.fromTreeUri(this@MainActivity, uri)?.name
                    }.onFailure {
                        Logger.w("MainActivity", "DocumentFile.fromTreeUri failed", it)
                    }.getOrNull() ?: uri.lastPathSegment
                    viewModel.linkSafFolder(uri, name)
                }
            }

            val manualImportLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenMultipleDocuments()
            ) { uris ->
                if (uris.isNotEmpty()) {
                    viewModel.importManualFiles(uris)
                }
            }

            LaunchedEffect(settings.appLockEnabled) {
                if (settings.appLockEnabled && !unlocked) {
                    promptBiometricUnlock { success ->
                        if (success) unlocked = true
                    }
                }
            }

            CompositionLocalProvider(
                LocalContext provides localizedContext,
                LocalLayoutDirection provides layoutDirection
            ) {
                CallVaultTheme {
                    if (settings.appLockEnabled && !unlocked) {
                        LockGateScreen(
                            onUnlockClick = {
                                promptBiometricUnlock { success ->
                                    if (success) unlocked = true
                                }
                            }
                        )
                    } else {
                        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                            val isExpanded = maxWidth >= 840.dp
                            CallVaultAppNavigation(
                                viewModel = viewModel,
                                isExpandedWidth = isExpanded,
                                onLaunchSafFolderPicker = {
                                    try {
                                        folderPickerLauncher.launch(null)
                                    } catch (t: Throwable) {
                                        Logger.e("MainActivity", "OpenDocumentTree launch failed", t)
                                        val msg = localizedContext.getString(
                                            R.string.saf_picker_unavailable,
                                            t.javaClass.simpleName
                                        )
                                        pickerErrorMessage = msg
                                        viewModel.reportUiError(msg)
                                    }
                                },
                                onLaunchManualImportPicker = {
                                    try {
                                        manualImportLauncher.launch(arrayOf("audio/*"))
                                    } catch (t: Throwable) {
                                        Logger.e("MainActivity", "OpenMultipleDocuments launch failed", t)
                                        val msg = localizedContext.getString(
                                            R.string.saf_picker_unavailable,
                                            t.javaClass.simpleName
                                        )
                                        pickerErrorMessage = msg
                                        viewModel.reportUiError(msg)
                                    }
                                }
                            )
                        }

                        pickerErrorMessage?.let { err ->
                            AlertDialog(
                                onDismissRequest = { pickerErrorMessage = null },
                                title = { Text(stringResource(R.string.settings_link_folder)) },
                                text = { Text(err) },
                                confirmButton = {
                                    TextButton(onClick = { pickerErrorMessage = null }) {
                                        Text("OK")
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshCapabilityReport()
    }

    private fun promptBiometricUnlock(onResult: (Boolean) -> Unit) {
        val authenticators = BiometricManager.Authenticators.BIOMETRIC_WEAK or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL
        val canAuth = BiometricManager.from(this).canAuthenticate(authenticators)
        if (canAuth != BiometricManager.BIOMETRIC_SUCCESS) {
            onResult(true)
            return
        }

        val executor = ContextCompat.getMainExecutor(this)
        val prompt = BiometricPrompt(
            this,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onResult(true)
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    onResult(false)
                }
            }
        )
        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(getString(R.string.lock_title))
            .setSubtitle(getString(R.string.lock_subtitle))
            .setAllowedAuthenticators(authenticators)
            .build()
        prompt.authenticate(promptInfo)
    }

    private fun createLocalizedContext(base: Context, language: AppLanguage): Context {
        val locale = when (language) {
            AppLanguage.PERSIAN -> Locale.forLanguageTag("fa")
            AppLanguage.ENGLISH -> Locale.ENGLISH
            AppLanguage.SYSTEM -> return base
        }
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        return base.createConfigurationContext(config)
    }
}

@Composable
private fun LockGateScreen(onUnlockClick: () -> Unit) {
    Scaffold { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Filled.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(56.dp)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.lock_title),
                style = MaterialTheme.typography.headlineMedium
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.lock_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(24.dp))
            Button(onClick = onUnlockClick) {
                Text(stringResource(R.string.lock_unlock_btn))
            }
        }
    }
}

package kittoku.osc.activity

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kittoku.osc.preference.OscPrefKey
import kittoku.osc.service.ACTION_VPN_CONNECT
import kittoku.osc.service.ACTION_VPN_DISCONNECT
import kittoku.osc.service.SstpVpnService
import kittoku.osc.ui.OscApp
import kittoku.osc.ui.state.ActivityLevel
import kittoku.osc.ui.state.AppThemeMode
import kittoku.osc.ui.state.OscViewModel
import kittoku.osc.ui.theme.OpenSstpTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val viewModel: OscViewModel by viewModels()
    private val snackbarHostState = SnackbarHostState()
    private val validationError = mutableStateOf<String?>(null)

    private val vpnPreparationLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            startVpnService(ACTION_VPN_CONNECT)
        }
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* gracefully ignored if denied */ }

    private val certDirLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val uri = if (result.resultCode == Activity.RESULT_OK) {
            result.data?.data?.also {
                runCatching {
                    contentResolver.takePersistableUriPermission(
                        it,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION,
                    )
                }
            }
        } else {
            null
        }
        if (result.resultCode == Activity.RESULT_OK) {
            viewModel.setUri(OscPrefKey.SSL_CERT_DIR, uri)
            showSnackbar(if (uri != null) "Certificate folder updated" else "Certificate folder cleared")
        }
    }

    private val logDirLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val uri = if (result.resultCode == Activity.RESULT_OK) {
            result.data?.data?.also {
                runCatching {
                    contentResolver.takePersistableUriPermission(
                        it,
                        Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                    )
                }
            }
        } else {
            null
        }
        if (result.resultCode == Activity.RESULT_OK) {
            viewModel.setUri(OscPrefKey.LOG_DIR, uri)
            showSnackbar(if (uri != null) "Log folder updated" else "Log folder cleared")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.autoFallbackEvents.collect { event ->
                    showSnackbar(
                        "Connection failed — trying ${event.server.flag} ${event.server.displayCountry} (${event.attempt}/${event.maxAttempts})"
                    )
                    delay(550L)
                    connectCurrentServer(armAutoFallback = false)
                }
            }
        }

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val darkTheme = when (uiState.themeMode) {
                AppThemeMode.SYSTEM -> systemDark
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK -> true
            }
            val view = LocalView.current
            SideEffect {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !darkTheme
                controller.isAppearanceLightNavigationBars = !darkTheme
            }

            OpenSstpTheme(darkTheme = darkTheme) {
                OscApp(
                    viewModel = viewModel,
                    isDarkTheme = darkTheme,
                    onToggleTheme = { viewModel.toggleDarkLightTheme(darkTheme) },
                    snackbarHostState = snackbarHostState,
                    validationError = validationError.value,
                    onDismissError = { validationError.value = null },
                    onToggleConnection = ::handleToggleConnection,
                    onTryNextServerAndConnect = ::handleTryNextServerAndConnect,
                    onPickCertDir = {
                        certDirLauncher.launch(
                            Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
                                flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
                            }
                        )
                    },
                    onPickLogDir = {
                        logDirLauncher.launch(
                            Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
                                flags = Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                            }
                        )
                    },
                    onNotify = ::showSnackbar,
                )
            }
        }
    }

    private fun handleToggleConnection() {
        val state = viewModel.uiState.value
        val shouldDisconnect = state.isConnectedFlag || state.isConnectorOn

        if (shouldDisconnect) {
            validationError.value = null
            viewModel.notifyUserDisconnected()
            startVpnService(ACTION_VPN_DISCONNECT)
            return
        }

        connectCurrentServer(armAutoFallback = true)
    }

    private fun handleTryNextServerAndConnect() {
        val wasActive = viewModel.uiState.value.isConnectedFlag || viewModel.uiState.value.isConnectorOn
        val next = viewModel.selectNextServer()
        if (next == null) {
            showSnackbar("No servers available yet")
            return
        }

        validationError.value = null
        showSnackbar("Trying ${next.flag} ${next.displayCountry}")

        if (wasActive) {
            viewModel.notifyUserDisconnected()
            lifecycleScope.launch {
                startVpnService(ACTION_VPN_DISCONNECT)
                delay(450L)
                connectCurrentServer(armAutoFallback = true)
            }
        } else {
            connectCurrentServer(armAutoFallback = true)
        }
    }

    private fun connectCurrentServer(armAutoFallback: Boolean = false) {
        val error = viewModel.validateSettings()
        if (error != null) {
            validationError.value = error
            viewModel.notifyUserDisconnected()
            viewModel.logActivity("Validation error", error, ActivityLevel.ERROR)
            return
        }

        validationError.value = null
        if (armAutoFallback) {
            viewModel.notifyUserConnectStarted()
        }
        val prepareIntent = VpnService.prepare(this)
        if (prepareIntent != null) {
            vpnPreparationLauncher.launch(prepareIntent)
        } else {
            startVpnService(ACTION_VPN_CONNECT)
        }
    }

    private fun startVpnService(action: String) {
        val intent = Intent(this, SstpVpnService::class.java).setAction(action)
        if (action == ACTION_VPN_CONNECT && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
    }

    private fun showSnackbar(message: String) {
        lifecycleScope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(
                message = message,
                duration = SnackbarDuration.Short,
            )
        }
    }
}

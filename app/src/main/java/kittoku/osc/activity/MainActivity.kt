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
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.lifecycleScope
import kittoku.osc.preference.OscPrefKey
import kittoku.osc.service.ACTION_VPN_CONNECT
import kittoku.osc.service.ACTION_VPN_DISCONNECT
import kittoku.osc.service.SstpVpnService
import kittoku.osc.ui.OscApp
import kittoku.osc.ui.state.ActivityLevel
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

        setContent {
            OpenSstpTheme {
                OscApp(
                    viewModel = viewModel,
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
            startVpnService(ACTION_VPN_DISCONNECT)
            return
        }

        connectCurrentServer()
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
            lifecycleScope.launch {
                startVpnService(ACTION_VPN_DISCONNECT)
                delay(450L)
                connectCurrentServer()
            }
        } else {
            connectCurrentServer()
        }
    }

    private fun connectCurrentServer() {
        val error = viewModel.validateSettings()
        if (error != null) {
            validationError.value = error
            viewModel.logActivity("Validation error", error, ActivityLevel.ERROR)
            return
        }

        validationError.value = null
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

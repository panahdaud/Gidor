package kittoku.osc.activity

import android.app.Activity
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kittoku.osc.R
import kittoku.osc.databinding.ActivityBlankBinding
import kittoku.osc.fragment.SaveCertFragment
import kittoku.osc.preference.OscPrefKey
import kittoku.osc.ui.screens.AppPickerScreen
import kittoku.osc.ui.screens.ProfilesScreen
import kittoku.osc.ui.state.OscViewModel
import kittoku.osc.ui.theme.OpenSstpTheme

internal const val BLANK_ACTIVITY_TYPE_PROFILES = 0
internal const val BLANK_ACTIVITY_TYPE_APPS = 1
internal const val BLANK_ACTIVITY_TYPE_SAVE_CERT = 2

internal const val EXTRA_KEY_TYPE = "TYPE"
internal const val EXTRA_KEY_CERT = "CERT"
internal const val EXTRA_KEY_FILENAME = "FILENAME"

class BlankActivity : AppCompatActivity() {
    private val viewModel: OscViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        when (intent.extras?.getInt(EXTRA_KEY_TYPE)) {
            BLANK_ACTIVITY_TYPE_PROFILES -> {
                setContent {
                    OpenSstpTheme {
                        val state by viewModel.uiState.collectAsStateWithLifecycle()
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.background)
                                .windowInsetsPadding(WindowInsets.safeDrawing),
                        ) {
                            ProfilesScreen(
                                state = state,
                                onSaveProfile = { viewModel.saveCurrentProfile(it) },
                                onLoadProfile = { profile ->
                                    if (viewModel.loadProfile(profile.key)) {
                                        setResult(Activity.RESULT_OK)
                                        finish()
                                    }
                                },
                                onDeleteProfile = { viewModel.deleteProfile(it.key) },
                                onImportJson = { finish() },
                                onExportJson = { finish() },
                                onResetDefaults = { viewModel.resetToDefaults() },
                            )
                        }
                    }
                }
            }

            BLANK_ACTIVITY_TYPE_APPS -> {
                setContent {
                    OpenSstpTheme {
                        val state by viewModel.uiState.collectAsStateWithLifecycle()
                        val apps by viewModel.installedApps.collectAsStateWithLifecycle()
                        val loading by viewModel.isLoadingApps.collectAsStateWithLifecycle()
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.background)
                                .windowInsetsPadding(WindowInsets.safeDrawing),
                        ) {
                            AppPickerScreen(
                                apps = apps,
                                isLoading = loading,
                                listType = state.routeAppListType,
                                showBackgroundApps = state.routeShowBackgroundApps,
                                selectedCount = state.routeSelectedApps.size,
                                onListTypeChange = { viewModel.setString(OscPrefKey.ROUTE_APP_LIST_TYPE, it) },
                                onShowBackgroundChange = { viewModel.setBoolean(OscPrefKey.ROUTE_DO_SHOW_BACKGROUND_APPS, it) },
                                onToggleApp = { viewModel.toggleAppSelection(it) },
                                onSelectAllVisible = { pkgs, sel -> viewModel.setAllVisibleAppsSelected(pkgs, sel) },
                                onLoadApps = { viewModel.loadInstalledApps(it) },
                                onBack = { finish() },
                            )
                        }
                    }
                }
            }

            BLANK_ACTIVITY_TYPE_SAVE_CERT -> {
                val binding = ActivityBlankBinding.inflate(layoutInflater)
                binding.root.fitsSystemWindows = true
                setContentView(binding.root)

                supportFragmentManager.beginTransaction()
                    .replace(R.id.blank, SaveCertFragment(intent))
                    .commit()
            }

            else -> finish()
        }
    }
}

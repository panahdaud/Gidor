package kittoku.osc.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kittoku.osc.data.APP_DISPLAY_VERSION
import kittoku.osc.data.VpnServer
import kittoku.osc.preference.OscPrefKey
import kittoku.osc.ui.components.TagChip
import kittoku.osc.ui.screens.AppPickerScreen
import kittoku.osc.ui.screens.HomeScreen
import kittoku.osc.ui.screens.MenuInfoScreen
import kittoku.osc.ui.screens.MenuPage
import kittoku.osc.ui.screens.ServersScreen
import kittoku.osc.ui.screens.SettingsScreen
import kittoku.osc.ui.screens.SubscriptionScreen
import kittoku.osc.ui.state.OscViewModel
import kotlinx.coroutines.launch

enum class OscTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
) {
    CONNECT("Connect", Icons.Rounded.Shield, Icons.Outlined.Shield, "nav_connect"),
    SERVERS("Servers", Icons.Rounded.Public, Icons.Outlined.Public, "nav_servers"),
    PRO("Pro", Icons.Rounded.WorkspacePremium, Icons.Outlined.WorkspacePremium, "nav_pro"),
    SETTINGS("Settings", Icons.Rounded.Tune, Icons.Outlined.Tune, "nav_settings"),
}

@Composable
fun OscApp(
    viewModel: OscViewModel,
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    snackbarHostState: SnackbarHostState,
    validationError: String?,
    onDismissError: () -> Unit,
    onToggleConnection: () -> Unit,
    onTryNextServerAndConnect: () -> Unit,
    onPickCertDir: () -> Unit,
    onPickLogDir: () -> Unit,
    onNotify: (String) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val installedApps by viewModel.installedApps.collectAsStateWithLifecycle()
    val isLoadingApps by viewModel.isLoadingApps.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(OscTab.CONNECT) }
    var showAppPicker by remember { mutableStateOf(false) }
    var activeMenuPage by remember { mutableStateOf<MenuPage?>(null) }

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    val handleResetDefaults: () -> Unit = {
        viewModel.resetToDefaults()
        onNotify("Defaults restored · JP/KR server selected")
    }

    val handleSelectServer: (VpnServer) -> Unit = { server ->
        viewModel.selectServer(server)
        onDismissError()
        onNotify("Selected ${server.flag} ${server.displayCountry}")
        currentTab = OscTab.CONNECT
    }

    val handleRandomJpKr: () -> Unit = {
        val chosen = viewModel.selectRandomJapanOrKoreaServer()
        if (chosen != null) {
            onDismissError()
            onNotify("Set ${chosen.flag} ${chosen.displayCountry}")
        } else {
            onNotify("Servers not loaded yet")
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = !showAppPicker && activeMenuPage == null,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = MaterialTheme.colorScheme.surface,
                drawerContentColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.width(304.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 14.dp),
                ) {
                    // Drawer header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        coil3.compose.AsyncImage(
                            model = kittoku.osc.R.drawable.ic_gidor_logo,
                            contentDescription = "Gidor logo",
                            placeholder = if (androidx.compose.ui.platform.LocalInspectionMode.current) {
                                androidx.compose.ui.res.painterResource(kittoku.osc.R.drawable.ic_gidor_logo)
                            } else null,
                            error = if (androidx.compose.ui.platform.LocalInspectionMode.current) {
                                androidx.compose.ui.res.painterResource(kittoku.osc.R.drawable.ic_gidor_logo)
                            } else null,
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp)),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Gidor",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "gidor.co",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        TagChip(text = "v$APP_DISPLAY_VERSION")
                    }

                    Spacer(Modifier.height(8.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(Modifier.height(8.dp))

                    // Highlighted Pro Subscription entry
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.secondaryContainer)
                            .clickable {
                                activeMenuPage = null
                                showAppPicker = false
                                currentTab = OscTab.PRO
                                scope.launch { drawerState.close() }
                            }
                            .padding(horizontal = 12.dp, vertical = 12.dp)
                            .testTag("drawer_item_pro_subscription"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WorkspacePremium,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.secondary,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Gidor Pro",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                            Text(
                                text = "Unlimited · 10 devices · From €0.99",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    val grouped = MenuPage.entries.groupBy { it.group }
                    grouped.forEach { (groupTitle, pages) ->
                        Text(
                            text = groupTitle.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                        pages.forEach { page ->
                            val isSelected = activeMenuPage == page
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (isSelected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface
                                    )
                                    .clickable {
                                        activeMenuPage = page
                                        showAppPicker = false
                                        scope.launch { drawerState.close() }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 12.dp)
                                    .testTag("drawer_item_${page.name.lowercase()}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    imageVector = page.icon,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                    tint = if (isSelected) {
                                        MaterialTheme.colorScheme.secondary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                                Text(
                                    text = page.title,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                }
            }
        },
    ) {
        val isOverlayOpen = showAppPicker || activeMenuPage != null

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
        ) {
            val useRail = maxWidth >= 600.dp

            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                bottomBar = {
                    if (!useRail && !isOverlayOpen) {
                        Column(
                            modifier = Modifier
                                .background(MaterialTheme.colorScheme.surface)
                                .windowInsetsPadding(WindowInsets.navigationBars),
                        ) {
                            HorizontalDivider(
                                thickness = 1.dp,
                                color = MaterialTheme.colorScheme.outlineVariant,
                            )
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surface,
                                tonalElevation = 0.dp,
                                windowInsets = WindowInsets(0, 0, 0, 0),
                            ) {
                                OscTab.entries.forEach { tab ->
                                    val selected = currentTab == tab
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { currentTab = tab },
                                        modifier = Modifier.testTag(tab.testTag),
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = tab.label,
                                                modifier = Modifier.size(22.dp),
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = tab.label,
                                                style = MaterialTheme.typography.labelMedium,
                                            )
                                        },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = MaterialTheme.colorScheme.secondary,
                                            selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                            indicatorColor = MaterialTheme.colorScheme.secondaryContainer,
                                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                },
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    if (useRail && !isOverlayOpen) {
                        NavigationRail(
                            modifier = Modifier.fillMaxHeight(),
                            containerColor = MaterialTheme.colorScheme.surface,
                        ) {
                            OscTab.entries.forEach { tab ->
                                val selected = currentTab == tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { currentTab = tab },
                                    modifier = Modifier.testTag(tab.testTag),
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label,
                                        )
                                    },
                                    label = { Text(tab.label) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.secondary,
                                        selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                        indicatorColor = MaterialTheme.colorScheme.secondaryContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    ),
                                )
                            }
                        }
                        VerticalDivider(
                            modifier = Modifier
                                .fillMaxHeight()
                                .width(1.dp),
                            color = MaterialTheme.colorScheme.outlineVariant,
                        )
                    }

                    Box(modifier = Modifier.weight(1f)) {
                        val screenKey = when {
                            activeMenuPage != null -> "MENU_${activeMenuPage!!.name}"
                            showAppPicker -> "APP_PICKER"
                            else -> currentTab.name
                        }
                        Crossfade(
                            targetState = screenKey,
                            animationSpec = tween(180),
                            label = "screenTransition",
                        ) { target ->
                            when {
                                target.startsWith("MENU_") && activeMenuPage != null -> MenuInfoScreen(
                                    page = activeMenuPage!!,
                                    updateStatus = state.updateCheckStatus,
                                    onCheckForUpdates = { viewModel.checkForUpdates() },
                                    onBack = { activeMenuPage = null },
                                )
                                target == "APP_PICKER" -> AppPickerScreen(
                                    apps = installedApps,
                                    isLoading = isLoadingApps,
                                    listType = state.routeAppListType,
                                    showBackgroundApps = state.routeShowBackgroundApps,
                                    selectedCount = state.routeSelectedApps.size,
                                    onListTypeChange = { viewModel.setString(OscPrefKey.ROUTE_APP_LIST_TYPE, it) },
                                    onShowBackgroundChange = { viewModel.setBoolean(OscPrefKey.ROUTE_DO_SHOW_BACKGROUND_APPS, it) },
                                    onToggleApp = { viewModel.toggleAppSelection(it) },
                                    onSelectAllVisible = { pkgs, sel -> viewModel.setAllVisibleAppsSelected(pkgs, sel) },
                                    onLoadApps = { viewModel.loadInstalledApps(it) },
                                    onBack = { showAppPicker = false },
                                )
                                target == OscTab.CONNECT.name -> HomeScreen(
                                    state = state,
                                    isDarkTheme = isDarkTheme,
                                    validationError = validationError,
                                    onDismissError = onDismissError,
                                    onOpenMenu = { scope.launch { drawerState.open() } },
                                    onToggleTheme = onToggleTheme,
                                    onToggleConnection = onToggleConnection,
                                    onTryNextServer = onTryNextServerAndConnect,
                                    onShuffleJpKr = handleRandomJpKr,
                                    onRefreshPublicIp = { viewModel.resolvePublicIp() },
                                    onRunSpeedTest = { viewModel.runSpeedTest() },
                                    onCancelSpeedTest = { viewModel.cancelSpeedTest() },
                                    onClearActivity = { viewModel.clearActivityLog() },
                                    onNavigateToServers = { currentTab = OscTab.SERVERS },
                                )
                                target == OscTab.SERVERS.name -> ServersScreen(
                                    state = state,
                                    onSelectServer = handleSelectServer,
                                    onRandomJpKr = handleRandomJpKr,
                                    onRefresh = { viewModel.refreshServers(applyDefaultIfEmpty = true) },
                                )
                                target == OscTab.PRO.name -> SubscriptionScreen()
                                target == OscTab.SETTINGS.name -> SettingsScreen(
                                    state = state,
                                    supportedSslProtocols = viewModel.supportedSslProtocols,
                                    supportedCipherSuites = viewModel.supportedCipherSuites,
                                    onSetThemeMode = { viewModel.setThemeMode(it) },
                                    onSetString = { k, v -> viewModel.setString(k, v) },
                                    onSetInt = { k, v -> viewModel.setInt(k, v) },
                                    onSetBoolean = { k, v -> viewModel.setBoolean(k, v) },
                                    onSetStringSet = { k, v -> viewModel.setStringSet(k, v) },
                                    onPickCertDir = onPickCertDir,
                                    onPickLogDir = onPickLogDir,
                                    onOpenAppPicker = { showAppPicker = true },
                                    onResetDefaults = handleResetDefaults,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

package kittoku.osc.ui.screens

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Http
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import kittoku.osc.BuildConfig
import kittoku.osc.MAX_MRU
import kittoku.osc.MAX_MTU
import kittoku.osc.MIN_MRU
import kittoku.osc.MIN_MTU
import kittoku.osc.preference.AUTH_PROTOCOL_EAP_MSCHAPv2
import kittoku.osc.preference.AUTH_PROTOCOL_MSCHAPv2
import kittoku.osc.preference.AUTH_PROTOCOl_PAP
import kittoku.osc.preference.LIST_TYPE_ALLOWED
import kittoku.osc.preference.LIST_TYPE_DISALLOWED
import kittoku.osc.preference.OscPrefKey
import kittoku.osc.ui.components.HairlineDivider
import kittoku.osc.ui.components.MinimalCard
import kittoku.osc.ui.components.MultiSelectDialog
import kittoku.osc.ui.components.SectionHeader
import kittoku.osc.ui.components.SettingActionRow
import kittoku.osc.ui.components.SettingSwitchRow
import kittoku.osc.ui.components.SingleSelectDialog
import kittoku.osc.ui.components.TextInputDialog
import kittoku.osc.ui.state.AppThemeMode
import kittoku.osc.ui.state.OscUiState

private enum class SettingsDialog {
    SSL_VERSION,
    SSL_SUITES,
    SSL_CUSTOM_SNI,
    PROXY_HOSTNAME,
    PROXY_PORT,
    PROXY_USERNAME,
    PROXY_PASSWORD,
    PPP_MRU,
    PPP_MTU,
    PPP_AUTH_PROTOCOLS,
    PPP_AUTH_TIMEOUT,
    PPP_STATIC_IPV4,
    DNS_CUSTOM_ADDRESS,
    ROUTE_CUSTOM_ROUTES,
    RECONNECT_COUNT,
    RECONNECT_INTERVAL,
    RESET_CONFIRM,
}

@Composable
internal fun SettingsScreen(
    state: OscUiState,
    supportedSslProtocols: List<String>,
    supportedCipherSuites: List<String>,
    onSetThemeMode: (AppThemeMode) -> Unit,
    onSetString: (OscPrefKey, String) -> Unit,
    onSetInt: (OscPrefKey, Int) -> Unit,
    onSetBoolean: (OscPrefKey, Boolean) -> Unit,
    onSetStringSet: (OscPrefKey, Set<String>) -> Unit,
    onPickCertDir: () -> Unit,
    onPickLogDir: () -> Unit,
    onOpenAppPicker: () -> Unit,
    onResetDefaults: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var activeDialog by remember { mutableStateOf<SettingsDialog?>(null) }

    val q = query.trim().lowercase()
    fun matches(vararg keywords: String): Boolean {
        if (q.isEmpty()) return true
        return keywords.any { it.lowercase().contains(q) }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Header
            item {
                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "Protocol, security, routing, and diagnostics",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Search bar
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_search_input"),
                    placeholder = { Text("Search settings…") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                    trailingIcon = if (query.isNotEmpty()) {
                        {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                            }
                        }
                    } else null,
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        focusedBorderColor = MaterialTheme.colorScheme.secondary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    ),
                )
            }

            // Appearance Section
            if (matches("theme", "appearance", "dark", "light", "system", "mode", "color")) {
                item {
                    SectionHeader("Appearance")
                    MinimalCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    imageVector = when (state.themeMode) {
                                        AppThemeMode.SYSTEM -> Icons.Rounded.Contrast
                                        AppThemeMode.LIGHT -> Icons.Rounded.LightMode
                                        AppThemeMode.DARK -> Icons.Rounded.DarkMode
                                    },
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(20.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Theme",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "${state.themeMode.label} appearance",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                AppThemeMode.entries.forEach { mode ->
                                    val selected = state.themeMode == mode
                                    FilterChip(
                                        selected = selected,
                                        onClick = { onSetThemeMode(mode) },
                                        label = { Text(mode.label) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = when (mode) {
                                                    AppThemeMode.SYSTEM -> Icons.Rounded.Contrast
                                                    AppThemeMode.LIGHT -> Icons.Rounded.LightMode
                                                    AppThemeMode.DARK -> Icons.Rounded.DarkMode
                                                },
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                            selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                            selectedLeadingIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("theme_chip_${mode.name.lowercase()}"),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // SSL / TLS Section
            if (matches("ssl", "tls", "verify", "cert", "cipher", "suite", "sni")) {
                item {
                    SectionHeader("SSL / TLS Layer")
                    MinimalCard {
                        SettingActionRow(
                            title = "SSL / TLS Version",
                            value = state.sslVersion,
                            icon = Icons.Rounded.Security,
                            monoValue = true,
                            onClick = { activeDialog = SettingsDialog.SSL_VERSION },
                        )
                        HairlineDivider()
                        SettingSwitchRow(
                            title = "Verify Hostname",
                            subtitle = "Validate server certificate CN/SAN",
                            checked = state.sslDoVerify,
                            icon = Icons.Rounded.VerifiedUser,
                            onCheckedChange = { onSetBoolean(OscPrefKey.SSL_DO_VERIFY, it) },
                        )
                        HairlineDivider()
                        SettingSwitchRow(
                            title = "Trusted Certificates",
                            subtitle = "Pin custom CA directory",
                            checked = state.sslDoSpecifyCert,
                            onCheckedChange = { onSetBoolean(OscPrefKey.SSL_DO_SPECIFY_CERT, it) },
                        )
                        AnimatedVisibility(
                            visible = state.sslDoSpecifyCert,
                            enter = fadeIn() + expandVertically(),
                            exit = fadeOut() + shrinkVertically(),
                        ) {
                            Column {
                                HairlineDivider()
                                SettingActionRow(
                                    title = "Certificate Directory",
                                    value = state.sslCertDir?.path ?: "No directory selected",
                                    icon = Icons.Rounded.FolderOpen,
                                    onClick = onPickCertDir,
                                )
                            }
                        }
                        HairlineDivider()
                        SettingSwitchRow(
                            title = "Custom Cipher Suites",
                            subtitle = "Allow only selected suites",
                            checked = state.sslDoSelectSuites,
                            onCheckedChange = { onSetBoolean(OscPrefKey.SSL_DO_SELECT_SUITES, it) },
                        )
                        AnimatedVisibility(
                            visible = state.sslDoSelectSuites,
                            enter = fadeIn() + expandVertically(),
                            exit = fadeOut() + shrinkVertically(),
                        ) {
                            Column {
                                HairlineDivider()
                                SettingActionRow(
                                    title = "Selected Cipher Suites",
                                    value = when (state.sslSuites.size) {
                                        0 -> "None selected"
                                        1 -> "1 suite selected"
                                        else -> "${state.sslSuites.size} suites selected"
                                    },
                                    onClick = { activeDialog = SettingsDialog.SSL_SUITES },
                                )
                            }
                        }
                        HairlineDivider()
                        SettingSwitchRow(
                            title = "Use Custom SNI",
                            subtitle = "Override TLS Server Name Indication",
                            checked = state.sslDoUseCustomSni,
                            onCheckedChange = { onSetBoolean(OscPrefKey.SSL_DO_USE_CUSTOM_SNI, it) },
                        )
                        AnimatedVisibility(
                            visible = state.sslDoUseCustomSni,
                            enter = fadeIn() + expandVertically(),
                            exit = fadeOut() + shrinkVertically(),
                        ) {
                            Column {
                                HairlineDivider()
                                SettingActionRow(
                                    title = "Custom SNI Hostname",
                                    value = state.sslCustomSni.ifEmpty { "Not set" },
                                    monoValue = state.sslCustomSni.isNotEmpty(),
                                    onClick = { activeDialog = SettingsDialog.SSL_CUSTOM_SNI },
                                )
                            }
                        }
                    }
                }
            }

            // HTTP Proxy
            if (matches("proxy", "http", "hostname", "port", "password", "username")) {
                item {
                    SectionHeader("HTTP Proxy")
                    MinimalCard {
                        SettingSwitchRow(
                            title = "Use HTTP Proxy",
                            subtitle = "Tunnel SSTP handshake via proxy",
                            checked = state.proxyEnabled,
                            icon = Icons.Rounded.Http,
                            onCheckedChange = { onSetBoolean(OscPrefKey.PROXY_DO_USE_PROXY, it) },
                        )
                        AnimatedVisibility(
                            visible = state.proxyEnabled,
                            enter = fadeIn() + expandVertically(),
                            exit = fadeOut() + shrinkVertically(),
                        ) {
                            Column {
                                HairlineDivider()
                                SettingActionRow(
                                    title = "Proxy Hostname",
                                    value = state.proxyHostname.ifEmpty { "Not set" },
                                    monoValue = state.proxyHostname.isNotEmpty(),
                                    onClick = { activeDialog = SettingsDialog.PROXY_HOSTNAME },
                                )
                                HairlineDivider()
                                SettingActionRow(
                                    title = "Proxy Port",
                                    value = state.proxyPort.toString(),
                                    monoValue = true,
                                    onClick = { activeDialog = SettingsDialog.PROXY_PORT },
                                )
                                HairlineDivider()
                                SettingActionRow(
                                    title = "Proxy Username",
                                    value = state.proxyUsername.ifEmpty { "Optional" },
                                    onClick = { activeDialog = SettingsDialog.PROXY_USERNAME },
                                )
                                HairlineDivider()
                                SettingActionRow(
                                    title = "Proxy Password",
                                    value = if (state.proxyPassword.isEmpty()) "Optional" else "••••••••",
                                    onClick = { activeDialog = SettingsDialog.PROXY_PASSWORD },
                                )
                            }
                        }
                    }
                }
            }

            // PPP & Network Layer
            if (matches("ppp", "mru", "mtu", "auth", "pap", "mschap", "eap", "timeout", "ipv4", "ipv6", "static")) {
                item {
                    SectionHeader("PPP & Network")
                    MinimalCard {
                        SettingActionRow(
                            title = "MRU",
                            value = "${state.pppMru} bytes",
                            icon = Icons.Rounded.Tune,
                            monoValue = true,
                            onClick = { activeDialog = SettingsDialog.PPP_MRU },
                        )
                        HairlineDivider()
                        SettingActionRow(
                            title = "MTU",
                            value = "${state.pppMtu} bytes",
                            monoValue = true,
                            onClick = { activeDialog = SettingsDialog.PPP_MTU },
                        )
                        HairlineDivider()
                        SettingActionRow(
                            title = "Auth Protocols",
                            value = if (state.pppAuthProtocols.isEmpty()) {
                                "None selected"
                            } else {
                                state.pppAuthProtocols.joinToString(" · ")
                            },
                            monoValue = true,
                            onClick = { activeDialog = SettingsDialog.PPP_AUTH_PROTOCOLS },
                        )
                        HairlineDivider()
                        SettingActionRow(
                            title = "Auth Timeout",
                            value = "${state.pppAuthTimeout} s",
                            monoValue = true,
                            onClick = { activeDialog = SettingsDialog.PPP_AUTH_TIMEOUT },
                        )
                        HairlineDivider()
                        SettingSwitchRow(
                            title = "Enable IPv4",
                            checked = state.pppIpv4Enabled,
                            icon = Icons.Rounded.Lan,
                            onCheckedChange = { onSetBoolean(OscPrefKey.PPP_IPv4_ENABLED, it) },
                        )
                        AnimatedVisibility(
                            visible = state.pppIpv4Enabled,
                            enter = fadeIn() + expandVertically(),
                            exit = fadeOut() + shrinkVertically(),
                        ) {
                            Column {
                                HairlineDivider()
                                SettingSwitchRow(
                                    title = "Request Static IPv4",
                                    checked = state.pppRequestStaticIpv4,
                                    onCheckedChange = { onSetBoolean(OscPrefKey.PPP_DO_REQUEST_STATIC_IPv4_ADDRESS, it) },
                                )
                                AnimatedVisibility(
                                    visible = state.pppRequestStaticIpv4,
                                    enter = fadeIn() + expandVertically(),
                                    exit = fadeOut() + shrinkVertically(),
                                ) {
                                    Column {
                                        HairlineDivider()
                                        SettingActionRow(
                                            title = "Static IPv4 Address",
                                            value = state.pppStaticIpv4.ifEmpty { "e.g. 192.168.0.1" },
                                            monoValue = state.pppStaticIpv4.isNotEmpty(),
                                            onClick = { activeDialog = SettingsDialog.PPP_STATIC_IPV4 },
                                        )
                                    }
                                }
                            }
                        }
                        HairlineDivider()
                        SettingSwitchRow(
                            title = "Enable IPv6",
                            checked = state.pppIpv6Enabled,
                            onCheckedChange = { onSetBoolean(OscPrefKey.PPP_IPv6_ENABLED, it) },
                        )
                    }
                }
            }

            // DNS
            if (matches("dns", "server", "address", "custom")) {
                item {
                    SectionHeader("DNS Server")
                    MinimalCard {
                        SettingSwitchRow(
                            title = "Request DNS Address",
                            subtitle = "Accept DNS pushed by server",
                            checked = state.dnsRequestAddress,
                            icon = Icons.Rounded.Dns,
                            onCheckedChange = { onSetBoolean(OscPrefKey.DNS_DO_REQUEST_ADDRESS, it) },
                        )
                        HairlineDivider()
                        SettingSwitchRow(
                            title = "Use Custom DNS",
                            subtitle = "Override with custom resolver",
                            checked = state.dnsUseCustomServer,
                            onCheckedChange = { onSetBoolean(OscPrefKey.DNS_DO_USE_CUSTOM_SERVER, it) },
                        )
                        AnimatedVisibility(
                            visible = state.dnsUseCustomServer,
                            enter = fadeIn() + expandVertically(),
                            exit = fadeOut() + shrinkVertically(),
                        ) {
                            Column {
                                HairlineDivider()
                                SettingActionRow(
                                    title = "Custom DNS Address",
                                    value = state.dnsCustomAddress.ifEmpty { "Not set" },
                                    monoValue = state.dnsCustomAddress.isNotEmpty(),
                                    onClick = { activeDialog = SettingsDialog.DNS_CUSTOM_ADDRESS },
                                )
                            }
                        }
                    }
                }
            }

            // Routing & Split Tunneling
            if (matches("route", "routing", "cidr", "default", "private", "app", "split", "tunnel", "allow", "disallow")) {
                item {
                    SectionHeader("Routing & Split Tunneling")
                    MinimalCard {
                        SettingSwitchRow(
                            title = "Add Default Route",
                            subtitle = "Route all traffic (0.0.0.0/0, ::/0)",
                            checked = state.routeDefault,
                            icon = Icons.Rounded.Route,
                            onCheckedChange = { onSetBoolean(OscPrefKey.ROUTE_DO_ADD_DEFAULT_ROUTE, it) },
                        )
                        HairlineDivider()
                        SettingSwitchRow(
                            title = "Route Private Addresses",
                            subtitle = "RFC 1918 & IPv6 unique-local ranges",
                            checked = state.routePrivate,
                            onCheckedChange = { onSetBoolean(OscPrefKey.ROUTE_DO_ROUTE_PRIVATE_ADDRESSES, it) },
                        )
                        HairlineDivider()
                        SettingSwitchRow(
                            title = "Add Custom Routes",
                            subtitle = "CIDR notation, one per line",
                            checked = state.routeCustomEnabled,
                            onCheckedChange = { onSetBoolean(OscPrefKey.ROUTE_DO_ADD_CUSTOM_ROUTES, it) },
                        )
                        AnimatedVisibility(
                            visible = state.routeCustomEnabled,
                            enter = fadeIn() + expandVertically(),
                            exit = fadeOut() + shrinkVertically(),
                        ) {
                            Column {
                                HairlineDivider()
                                val count = state.routeCustom.lines().count { it.isNotBlank() }
                                SettingActionRow(
                                    title = "Custom Routes",
                                    value = if (count == 0) "No routes entered" else "$count route(s) configured",
                                    monoValue = count > 0,
                                    onClick = { activeDialog = SettingsDialog.ROUTE_CUSTOM_ROUTES },
                                )
                            }
                        }
                        HairlineDivider()
                        SettingSwitchRow(
                            title = "App-Based Rule",
                            subtitle = "Per-app VPN split tunneling",
                            checked = state.routeAppRuleEnabled,
                            icon = Icons.Rounded.Apps,
                            onCheckedChange = { onSetBoolean(OscPrefKey.ROUTE_DO_ENABLE_APP_BASED_RULE, it) },
                        )
                        AnimatedVisibility(
                            visible = state.routeAppRuleEnabled,
                            enter = fadeIn() + expandVertically(),
                            exit = fadeOut() + shrinkVertically(),
                        ) {
                            Column {
                                HairlineDivider()
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "Mode",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f),
                                    )
                                    listOf(LIST_TYPE_ALLOWED to "Allowed", LIST_TYPE_DISALLOWED to "Disallowed").forEach { (value, label) ->
                                        FilterChip(
                                            selected = state.routeAppListType == value,
                                            onClick = { onSetString(OscPrefKey.ROUTE_APP_LIST_TYPE, value) },
                                            label = { Text(label) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                                selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                            ),
                                        )
                                    }
                                }
                                HairlineDivider()
                                val modeVerb = if (state.routeAppListType == LIST_TYPE_ALLOWED) "allowed" else "disallowed"
                                SettingActionRow(
                                    title = "Select Apps",
                                    value = "${state.routeSelectedApps.size} app(s) $modeVerb",
                                    onClick = onOpenAppPicker,
                                    modifier = Modifier.testTag("open_app_picker_row"),
                                )
                            }
                        }
                    }
                }
            }

            // Reconnection
            if (matches("reconnect", "retry", "interval", "auto")) {
                item {
                    SectionHeader("Reconnection")
                    MinimalCard {
                        SettingSwitchRow(
                            title = "Auto Reconnect",
                            subtitle = "Retry on unexpected disconnect",
                            checked = state.reconnectionEnabled,
                            icon = Icons.Rounded.Refresh,
                            onCheckedChange = { onSetBoolean(OscPrefKey.RECONNECTION_ENABLED, it) },
                        )
                        AnimatedVisibility(
                            visible = state.reconnectionEnabled,
                            enter = fadeIn() + expandVertically(),
                            exit = fadeOut() + shrinkVertically(),
                        ) {
                            Column {
                                HairlineDivider()
                                SettingActionRow(
                                    title = "Retry Count",
                                    value = "${state.reconnectionCount} attempts",
                                    monoValue = true,
                                    onClick = { activeDialog = SettingsDialog.RECONNECT_COUNT },
                                )
                                HairlineDivider()
                                SettingActionRow(
                                    title = "Retry Interval",
                                    value = "${state.reconnectionInterval} s",
                                    monoValue = true,
                                    onClick = { activeDialog = SettingsDialog.RECONNECT_INTERVAL },
                                )
                            }
                        }
                    }
                }
            }

            // Logging
            if (matches("log", "debug", "save", "directory")) {
                item {
                    SectionHeader("Diagnostics & Logs")
                    MinimalCard {
                        SettingSwitchRow(
                            title = "Save Connection Log",
                            subtitle = "Write session logs to a chosen folder",
                            checked = state.logSaveEnabled,
                            icon = Icons.Rounded.Description,
                            onCheckedChange = { onSetBoolean(OscPrefKey.LOG_DO_SAVE_LOG, it) },
                        )
                        AnimatedVisibility(
                            visible = state.logSaveEnabled,
                            enter = fadeIn() + expandVertically(),
                            exit = fadeOut() + shrinkVertically(),
                        ) {
                            Column {
                                HairlineDivider()
                                SettingActionRow(
                                    title = "Log Directory",
                                    value = state.logDir?.path ?: "No directory selected",
                                    icon = Icons.Rounded.FolderOpen,
                                    onClick = onPickLogDir,
                                )
                            }
                        }
                    }
                }
            }

            // Reset Settings
            if (matches("reset", "default", "restore", "reload")) {
                item {
                    SectionHeader("Reset")
                    MinimalCard {
                        SettingActionRow(
                            title = "Reset Settings",
                            value = "Restore defaults and pick a JP/KR server",
                            icon = Icons.Rounded.RestartAlt,
                            onClick = { activeDialog = SettingsDialog.RESET_CONFIRM },
                            modifier = Modifier.testTag("reset_settings_row"),
                        )
                    }
                }
            }

            // About
            if (matches("about", "github", "version", "project")) {
                item {
                    SectionHeader("About")
                    MinimalCard {
                        SettingActionRow(
                            title = "Project Repository",
                            value = "github.com/kittoku/Open-SSTP-Client",
                            icon = Icons.Rounded.OpenInNew,
                            monoValue = true,
                            onClick = {
                                val intent = Intent(Intent.ACTION_VIEW, "https://github.com/kittoku/Open-SSTP-Client".toUri())
                                runCatching { context.startActivity(intent) }
                            },
                        )
                        HairlineDivider()
                        SettingActionRow(
                            title = "Version",
                            value = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                            monoValue = true,
                            showChevron = false,
                            onClick = {},
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    // Dialogs
    when (activeDialog) {
        SettingsDialog.SSL_VERSION -> SingleSelectDialog(
            title = "SSL / TLS Version",
            options = supportedSslProtocols,
            selected = state.sslVersion,
            onDismiss = { activeDialog = null },
            onSelect = {
                onSetString(OscPrefKey.SSL_VERSION, it)
                activeDialog = null
            },
        )
        SettingsDialog.SSL_SUITES -> MultiSelectDialog(
            title = "Cipher Suites",
            options = supportedCipherSuites,
            selected = state.sslSuites,
            searchable = true,
            onDismiss = { activeDialog = null },
            onConfirm = {
                onSetStringSet(OscPrefKey.SSL_SUITES, it)
                activeDialog = null
            },
        )
        SettingsDialog.SSL_CUSTOM_SNI -> TextInputDialog(
            title = "Custom SNI Hostname",
            initialValue = state.sslCustomSni,
            placeholder = "sni.example.com",
            onDismiss = { activeDialog = null },
            onConfirm = {
                onSetString(OscPrefKey.SSL_CUSTOM_SNI, it.trim())
                activeDialog = null
            },
        )
        SettingsDialog.PROXY_HOSTNAME -> TextInputDialog(
            title = "Proxy Hostname",
            initialValue = state.proxyHostname,
            placeholder = "proxy.example.com",
            onDismiss = { activeDialog = null },
            onConfirm = {
                onSetString(OscPrefKey.PROXY_HOSTNAME, it.trim())
                activeDialog = null
            },
        )
        SettingsDialog.PROXY_PORT -> TextInputDialog(
            title = "Proxy Port",
            initialValue = state.proxyPort.toString(),
            placeholder = "8080",
            message = "Valid range: 0–65535",
            isNumeric = true,
            onDismiss = { activeDialog = null },
            onConfirm = {
                it.toIntOrNull()?.let { v -> onSetInt(OscPrefKey.PROXY_PORT, v) }
                activeDialog = null
            },
        )
        SettingsDialog.PROXY_USERNAME -> TextInputDialog(
            title = "Proxy Username",
            initialValue = state.proxyUsername,
            placeholder = "Optional",
            onDismiss = { activeDialog = null },
            onConfirm = {
                onSetString(OscPrefKey.PROXY_USERNAME, it)
                activeDialog = null
            },
        )
        SettingsDialog.PROXY_PASSWORD -> TextInputDialog(
            title = "Proxy Password",
            initialValue = state.proxyPassword,
            placeholder = "Optional",
            isPassword = true,
            onDismiss = { activeDialog = null },
            onConfirm = {
                onSetString(OscPrefKey.PROXY_PASSWORD, it)
                activeDialog = null
            },
        )
        SettingsDialog.PPP_MRU -> TextInputDialog(
            title = "MRU",
            initialValue = state.pppMru.toString(),
            message = "Valid range: $MIN_MRU–$MAX_MRU bytes",
            isNumeric = true,
            onDismiss = { activeDialog = null },
            onConfirm = {
                it.toIntOrNull()?.let { v -> onSetInt(OscPrefKey.PPP_MRU, v) }
                activeDialog = null
            },
        )
        SettingsDialog.PPP_MTU -> TextInputDialog(
            title = "MTU",
            initialValue = state.pppMtu.toString(),
            message = "Valid range: $MIN_MTU–$MAX_MTU bytes",
            isNumeric = true,
            onDismiss = { activeDialog = null },
            onConfirm = {
                it.toIntOrNull()?.let { v -> onSetInt(OscPrefKey.PPP_MTU, v) }
                activeDialog = null
            },
        )
        SettingsDialog.PPP_AUTH_PROTOCOLS -> MultiSelectDialog(
            title = "Auth Protocols",
            options = listOf(AUTH_PROTOCOl_PAP, AUTH_PROTOCOL_MSCHAPv2, AUTH_PROTOCOL_EAP_MSCHAPv2),
            selected = state.pppAuthProtocols,
            onDismiss = { activeDialog = null },
            onConfirm = {
                onSetStringSet(OscPrefKey.PPP_AUTH_PROTOCOLS, it)
                activeDialog = null
            },
        )
        SettingsDialog.PPP_AUTH_TIMEOUT -> TextInputDialog(
            title = "Auth Timeout (seconds)",
            initialValue = state.pppAuthTimeout.toString(),
            message = "Must be at least 1 second",
            isNumeric = true,
            onDismiss = { activeDialog = null },
            onConfirm = {
                it.toIntOrNull()?.let { v -> onSetInt(OscPrefKey.PPP_AUTH_TIMEOUT, v) }
                activeDialog = null
            },
        )
        SettingsDialog.PPP_STATIC_IPV4 -> TextInputDialog(
            title = "Static IPv4 Address",
            initialValue = state.pppStaticIpv4,
            placeholder = "192.168.0.1",
            onDismiss = { activeDialog = null },
            onConfirm = {
                onSetString(OscPrefKey.PPP_STATIC_IPv4_ADDRESS, it.trim())
                activeDialog = null
            },
        )
        SettingsDialog.DNS_CUSTOM_ADDRESS -> TextInputDialog(
            title = "Custom DNS Server",
            initialValue = state.dnsCustomAddress,
            placeholder = "1.1.1.1",
            message = "Packets to this DNS address are routed through the VPN tunnel.",
            onDismiss = { activeDialog = null },
            onConfirm = {
                onSetString(OscPrefKey.DNS_CUSTOM_ADDRESS, it.trim())
                activeDialog = null
            },
        )
        SettingsDialog.ROUTE_CUSTOM_ROUTES -> TextInputDialog(
            title = "Custom Routes",
            initialValue = state.routeCustom,
            placeholder = "192.168.1.0/24\n2001:db8::/32",
            message = "Enter one CIDR block per line.",
            singleLine = false,
            onDismiss = { activeDialog = null },
            onConfirm = {
                onSetString(OscPrefKey.ROUTE_CUSTOM_ROUTES, it.trim())
                activeDialog = null
            },
        )
        SettingsDialog.RECONNECT_COUNT -> TextInputDialog(
            title = "Retry Count",
            initialValue = state.reconnectionCount.toString(),
            message = "Must be a positive integer",
            isNumeric = true,
            onDismiss = { activeDialog = null },
            onConfirm = {
                it.toIntOrNull()?.let { v -> onSetInt(OscPrefKey.RECONNECTION_COUNT, v) }
                activeDialog = null
            },
        )
        SettingsDialog.RECONNECT_INTERVAL -> TextInputDialog(
            title = "Retry Interval (seconds)",
            initialValue = state.reconnectionInterval.toString(),
            isNumeric = true,
            onDismiss = { activeDialog = null },
            onConfirm = {
                it.toIntOrNull()?.let { v -> onSetInt(OscPrefKey.RECONNECTION_INTERVAL, v) }
                activeDialog = null
            },
        )
        SettingsDialog.RESET_CONFIRM -> AlertDialog(
            onDismissRequest = { activeDialog = null },
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(24.dp),
            title = { Text("Reset Settings?", style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    "Restore all active settings back to their default values and automatically select a random JP/KR server? Your theme choice stays unchanged.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        activeDialog = null
                        onResetDefaults()
                    },
                    modifier = Modifier.testTag("confirm_reset_settings_button"),
                ) {
                    Text("Reset", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { activeDialog = null }) {
                    Text("Cancel")
                }
            },
        )
        null -> Unit
    }
}

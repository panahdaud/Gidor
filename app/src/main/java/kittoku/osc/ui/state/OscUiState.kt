package kittoku.osc.ui.state

import android.graphics.drawable.Drawable
import android.net.Uri
import androidx.compose.runtime.Immutable
import kittoku.osc.DEFAULT_MRU
import kittoku.osc.DEFAULT_MTU
import kittoku.osc.data.SpeedTestResult
import kittoku.osc.data.UpdateCheckStatus
import kittoku.osc.data.VpnServer
import kittoku.osc.preference.AUTH_PROTOCOL_MSCHAPv2
import kittoku.osc.preference.AUTH_PROTOCOl_PAP
import kittoku.osc.preference.LIST_TYPE_ALLOWED

@Immutable
enum class AppThemeMode(val prefValue: String, val label: String) {
    SYSTEM("SYSTEM", "System"),
    LIGHT("LIGHT", "Light"),
    DARK("DARK", "Dark"),
    ;

    companion object {
        fun fromPref(value: String?): AppThemeMode =
            entries.firstOrNull { it.prefValue == value } ?: SYSTEM
    }
}

@Immutable
enum class ActivityLevel {
    INFO,
    SUCCESS,
    WARNING,
    ERROR,
}

@Immutable
data class ActivityEvent(
    val id: Long,
    val timestamp: String,
    val title: String,
    val detail: String = "",
    val level: ActivityLevel = ActivityLevel.INFO,
)

@Immutable
data class TrafficMetrics(
    val rxBytesPerSec: Long = 0L,
    val txBytesPerSec: Long = 0L,
    val sessionRxBytes: Long = 0L,
    val sessionTxBytes: Long = 0L,
    val rxHistory: List<Long> = emptyList(),
    val txHistory: List<Long> = emptyList(),
)

@Immutable
data class SessionTelemetry(
    val sslProtocol: String = "",
    val sslCipherSuite: String = "",
    val assignedIps: List<String> = emptyList(),
    val dnsServers: List<String> = emptyList(),
    val routes: List<String> = emptyList(),
    val appRuleType: String = "",
    val appRuleNames: List<String> = emptyList(),
) {
    val hasData: Boolean
        get() = sslProtocol.isNotEmpty() || assignedIps.isNotEmpty() || dnsServers.isNotEmpty() || routes.isNotEmpty()
}

@Immutable
data class ProfileSummary(
    val key: String,
    val name: String,
    val hostname: String,
    val username: String,
    val port: Int,
    val sslVersion: String,
    val useProxy: Boolean,
    val ipv4Enabled: Boolean,
    val ipv6Enabled: Boolean,
    val appRuleEnabled: Boolean,
    val autoReconnect: Boolean,
    val verifyHostname: Boolean,
)

@Immutable
data class InstalledAppItem(
    val packageName: String,
    val label: String,
    val icon: Drawable?,
    val isSelected: Boolean,
)

@Immutable
enum class ConnectionState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
}

@Immutable
data class OscUiState(
    // Live state
    val isConnectedFlag: Boolean = false,
    val isConnectorOn: Boolean = false,
    val rawStatus: String = "",
    val telemetry: SessionTelemetry = SessionTelemetry(),

    // Home credentials
    val hostname: String = "",
    val username: String = "",
    val password: String = "",

    // SSL
    val sslPort: Int = 443,
    val sslVersion: String = "DEFAULT",
    val sslDoVerify: Boolean = true,
    val sslDoSpecifyCert: Boolean = false,
    val sslCertDir: Uri? = null,
    val sslDoSelectSuites: Boolean = false,
    val sslSuites: Set<String> = emptySet(),
    val sslDoUseCustomSni: Boolean = false,
    val sslCustomSni: String = "",

    // Proxy
    val proxyEnabled: Boolean = false,
    val proxyHostname: String = "",
    val proxyPort: Int = 8080,
    val proxyUsername: String = "",
    val proxyPassword: String = "",

    // PPP
    val pppMru: Int = DEFAULT_MRU,
    val pppMtu: Int = DEFAULT_MTU,
    val pppAuthProtocols: Set<String> = setOf(AUTH_PROTOCOl_PAP, AUTH_PROTOCOL_MSCHAPv2),
    val pppAuthTimeout: Int = 3,
    val pppIpv4Enabled: Boolean = true,
    val pppRequestStaticIpv4: Boolean = false,
    val pppStaticIpv4: String = "",
    val pppIpv6Enabled: Boolean = false,

    // DNS
    val dnsRequestAddress: Boolean = true,
    val dnsUseCustomServer: Boolean = false,
    val dnsCustomAddress: String = "",

    // Routing
    val routeDefault: Boolean = true,
    val routePrivate: Boolean = false,
    val routeCustomEnabled: Boolean = false,
    val routeCustom: String = "",
    val routeAppRuleEnabled: Boolean = false,
    val routeAppListType: String = LIST_TYPE_ALLOWED,
    val routeShowBackgroundApps: Boolean = false,
    val routeSelectedApps: Set<String> = emptySet(),

    // Reconnection
    val reconnectionEnabled: Boolean = false,
    val reconnectionCount: Int = 3,
    val reconnectionInterval: Int = 10,

    // Log
    val logSaveEnabled: Boolean = false,
    val logDir: Uri? = null,

    // Saved profiles
    val profiles: List<ProfileSummary> = emptyList(),

    // Server directory
    val servers: List<VpnServer> = emptyList(),
    val isLoadingServers: Boolean = false,
    val serverError: String? = null,

    // Live public IP, traffic, speed test, activity & updates
    val publicVpnIp: String? = null,
    val isResolvingPublicIp: Boolean = false,
    val traffic: TrafficMetrics = TrafficMetrics(),
    val speedTest: SpeedTestResult = SpeedTestResult(),
    val activityLog: List<ActivityEvent> = emptyList(),
    val updateCheckStatus: UpdateCheckStatus = UpdateCheckStatus.Idle,
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
) {
    val connectionState: ConnectionState
        get() = when {
            isConnectedFlag && telemetry.hasData -> ConnectionState.CONNECTED
            isConnectedFlag || isConnectorOn -> ConnectionState.CONNECTING
            else -> ConnectionState.DISCONNECTED
        }

    val activeProfileName: String?
        get() = profiles.firstOrNull {
            it.hostname == hostname &&
                it.username == username &&
                it.port == sslPort &&
                hostname.isNotEmpty()
        }?.name

    val activeServer: VpnServer?
        get() = if (hostname.isBlank()) null else {
            servers.firstOrNull { it.hostname.equals(hostname, ignoreCase = true) && it.port == sslPort }
        }

    val displayPublicIp: String?
        get() = when {
            !publicVpnIp.isNullOrBlank() -> publicVpnIp
            activeServer?.ip?.isNotBlank() == true && connectionState != ConnectionState.DISCONNECTED -> activeServer?.ip
            else -> telemetry.assignedIps.firstOrNull { !kittoku.osc.data.NetworkTools.isPrivateOrInternalIp(it) }
        }
}

internal fun parseSessionTelemetry(raw: String): SessionTelemetry {
    if (raw.isBlank()) return SessionTelemetry()

    var section = ""
    var sslProtocol = ""
    var sslCipherSuite = ""
    val ips = mutableListOf<String>()
    val dns = mutableListOf<String>()
    val routes = mutableListOf<String>()
    var appRuleType = ""
    val appNames = mutableListOf<String>()

    raw.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.forEach { line ->
        when {
            line == "[SSL/TLS Parameters]" -> section = "SSL"
            line == "[Assigned IP Address]" -> section = "IP"
            line == "[DNS Server Address]" -> section = "DNS"
            line == "[Routing]" -> section = "ROUTE"
            line.startsWith("[") && line.endsWith("]") -> {
                section = "APPS"
                appRuleType = line.removeSurrounding("[", "]")
            }
            else -> when (section) {
                "SSL" -> {
                    when {
                        line.startsWith("PROTOCOL:") -> sslProtocol = line.removePrefix("PROTOCOL:").trim()
                        line.startsWith("SUITE:") -> sslCipherSuite = line.removePrefix("SUITE:").trim()
                    }
                }
                "IP" -> ips.add(line)
                "DNS" -> if (line != "Not specified") dns.add(line)
                "ROUTE" -> routes.add(line)
                "APPS" -> appNames.add(line)
            }
        }
    }

    return SessionTelemetry(
        sslProtocol = sslProtocol,
        sslCipherSuite = sslCipherSuite,
        assignedIps = ips,
        dnsServers = dns,
        routes = routes,
        appRuleType = appRuleType,
        appRuleNames = appNames,
    )
}

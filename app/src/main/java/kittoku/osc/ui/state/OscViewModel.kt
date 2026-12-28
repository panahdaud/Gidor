package kittoku.osc.ui.state

import android.app.Application
import android.content.SharedPreferences
import android.net.TrafficStats
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.preference.PreferenceManager
import kittoku.osc.data.APP_DISPLAY_VERSION
import kittoku.osc.data.DEFAULT_VPN_PASSWORD
import kittoku.osc.data.DEFAULT_VPN_USERNAME
import kittoku.osc.data.NetworkTools
import kittoku.osc.data.ServerFetchResult
import kittoku.osc.data.ServerRepository
import kittoku.osc.data.SpeedTestPhase
import kittoku.osc.data.SpeedTestResult
import kittoku.osc.data.UpdateCheckStatus
import kittoku.osc.data.VpnServer
import kittoku.osc.preference.DEFAULT_INT_MAP
import kittoku.osc.preference.OscPrefKey
import kittoku.osc.preference.PROFILE_KEY_HEADER
import kittoku.osc.preference.accessor.getBooleanPrefValue
import kittoku.osc.preference.accessor.getIntPrefValue
import kittoku.osc.preference.accessor.getSetPrefValue
import kittoku.osc.preference.accessor.getStringPrefValue
import kittoku.osc.preference.accessor.getURIPrefValue
import kittoku.osc.preference.accessor.setBooleanPrefValue
import kittoku.osc.preference.accessor.setIntPrefValue
import kittoku.osc.preference.accessor.setSetPrefValue
import kittoku.osc.preference.accessor.setStringPrefValue
import kittoku.osc.preference.accessor.setURIPrefValue
import kittoku.osc.preference.checkPreferences
import kittoku.osc.preference.deserializeProfile
import kittoku.osc.preference.getInstalledAppInfos
import kittoku.osc.preference.importProfile
import kittoku.osc.preference.serializeProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.net.ssl.SSLContext

private const val PREF_APP_THEME_MODE = "app_theme_mode"
private const val MAX_AUTO_FALLBACK_ATTEMPTS = 3

data class AutoFallbackEvent(
    val server: VpnServer,
    val attempt: Int,
    val maxAttempts: Int,
)

class OscViewModel(application: Application) : AndroidViewModel(application) {
    internal val prefs: SharedPreferences = PreferenceManager.getDefaultSharedPreferences(application)

    private var cachedServers: List<VpnServer> = emptyList()
    private var isLoadingServers: Boolean = false
    private var serverError: String? = null

    private var publicVpnIp: String? = null
    private var isResolvingPublicIp: Boolean = false
    private var trafficMetrics: TrafficMetrics = TrafficMetrics()
    private var speedTestResult: SpeedTestResult = SpeedTestResult()
    private var updateCheckStatus: UpdateCheckStatus = UpdateCheckStatus.Idle

    private var activityEvents: List<ActivityEvent> = emptyList()
    private var nextEventId = 1L
    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    private var lastObservedConnState: ConnectionState = ConnectionState.DISCONNECTED
    private var autoFallbackArmed: Boolean = false
    private var autoFallbackAttempts: Int = 0
    private var speedTestJob: Job? = null
    private var publicIpJob: Job? = null
    private var trafficJob: Job? = null

    private var baseRxBytes: Long = 0L
    private var baseTxBytes: Long = 0L

    private val _uiState = MutableStateFlow(readState())
    val uiState: StateFlow<OscUiState> = _uiState.asStateFlow()

    private val _autoFallbackEvents = MutableSharedFlow<AutoFallbackEvent>(extraBufferCapacity = 4)
    val autoFallbackEvents: SharedFlow<AutoFallbackEvent> = _autoFallbackEvents.asSharedFlow()

    private val _installedApps = MutableStateFlow<List<InstalledAppItem>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppItem>> = _installedApps.asStateFlow()

    private val _isLoadingApps = MutableStateFlow(false)
    val isLoadingApps: StateFlow<Boolean> = _isLoadingApps.asStateFlow()

    val supportedSslProtocols: List<String> by lazy {
        runCatching {
            listOf("DEFAULT") + SSLContext.getDefault().supportedSSLParameters.protocols.toList()
        }.getOrDefault(listOf("DEFAULT"))
    }

    val supportedCipherSuites: List<String> by lazy {
        runCatching {
            SSLContext.getDefault().supportedSSLParameters.cipherSuites.toList().sorted()
        }.getOrDefault(emptyList())
    }

    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        val updated = readState()
        handleConnectionStateTransition(updated)
        _uiState.value = updated
    }

    init {
        prefs.registerOnSharedPreferenceChangeListener(prefListener)
        logActivity("App ready", "Gidor v$APP_DISPLAY_VERSION", ActivityLevel.INFO)
        lastObservedConnState = _uiState.value.connectionState
        startTrafficMonitor()
        refreshServers(applyDefaultIfEmpty = true)
    }

    override fun onCleared() {
        prefs.unregisterOnSharedPreferenceChangeListener(prefListener)
        speedTestJob?.cancel()
        publicIpJob?.cancel()
        trafficJob?.cancel()
        super.onCleared()
    }

    private fun handleConnectionStateTransition(updated: OscUiState) {
        val current = updated.connectionState
        if (current == lastObservedConnState) return
        val previous = lastObservedConnState
        lastObservedConnState = current

        val serverLabel = updated.activeServer?.let { "${it.flag} ${it.displayCountry}" } ?: "VPN server"
        when (current) {
            ConnectionState.CONNECTING -> {
                publicVpnIp = null
                baseRxBytes = TrafficStats.getTotalRxBytes().coerceAtLeast(0L)
                baseTxBytes = TrafficStats.getTotalTxBytes().coerceAtLeast(0L)
                logActivity("Connecting", "Negotiating SSTP tunnel to $serverLabel", ActivityLevel.INFO)
            }
            ConnectionState.CONNECTED -> {
                autoFallbackArmed = false
                autoFallbackAttempts = 0
                logActivity("Connected", "Tunnel established with $serverLabel", ActivityLevel.SUCCESS)
                resolvePublicIp()
            }
            ConnectionState.DISCONNECTED -> {
                publicVpnIp = null
                isResolvingPublicIp = false
                publicIpJob?.cancel()
                if (previous == ConnectionState.CONNECTING && autoFallbackArmed) {
                    if (cachedServers.size > 1 && autoFallbackAttempts < MAX_AUTO_FALLBACK_ATTEMPTS) {
                        autoFallbackAttempts += 1
                        val attempt = autoFallbackAttempts
                        val next = selectNextServer(logTitle = "Auto-fallback ($attempt/$MAX_AUTO_FALLBACK_ATTEMPTS)")
                        if (next != null) {
                            _autoFallbackEvents.tryEmit(
                                AutoFallbackEvent(
                                    server = next,
                                    attempt = attempt,
                                    maxAttempts = MAX_AUTO_FALLBACK_ATTEMPTS,
                                )
                            )
                            return
                        }
                    } else {
                        autoFallbackArmed = false
                        autoFallbackAttempts = 0
                        logActivity("Auto-fallback stopped", "Max retry attempts reached", ActivityLevel.ERROR)
                        return
                    }
                }
                if (previous != ConnectionState.DISCONNECTED) {
                    logActivity("Disconnected", "VPN tunnel closed", ActivityLevel.WARNING)
                }
            }
        }
    }

    fun notifyUserConnectStarted() {
        autoFallbackArmed = true
        autoFallbackAttempts = 0
    }

    fun notifyUserDisconnected() {
        autoFallbackArmed = false
        autoFallbackAttempts = 0
    }

    fun setThemeMode(mode: AppThemeMode) {
        prefs.edit().putString(PREF_APP_THEME_MODE, mode.prefValue).apply()
        _uiState.value = readState()
    }

    fun toggleDarkLightTheme(currentlyDark: Boolean) {
        val next = if (currentlyDark) AppThemeMode.LIGHT else AppThemeMode.DARK
        setThemeMode(next)
    }

    private fun startTrafficMonitor() {
        trafficJob?.cancel()
        trafficJob = viewModelScope.launch(Dispatchers.IO) {
            var prevRx = TrafficStats.getTotalRxBytes()
            var prevTx = TrafficStats.getTotalTxBytes()
            if (prevRx < 0) prevRx = 0L
            if (prevTx < 0) prevTx = 0L
            baseRxBytes = prevRx
            baseTxBytes = prevTx

            while (isActive) {
                delay(1_000L)
                val currRx = TrafficStats.getTotalRxBytes().coerceAtLeast(0L)
                val currTx = TrafficStats.getTotalTxBytes().coerceAtLeast(0L)
                val rxRate = (currRx - prevRx).coerceAtLeast(0L)
                val txRate = (currTx - prevTx).coerceAtLeast(0L)
                prevRx = currRx
                prevTx = currTx

                val sessionRx = (currRx - baseRxBytes).coerceAtLeast(0L)
                val sessionTx = (currTx - baseTxBytes).coerceAtLeast(0L)
                val newRxHistory = (trafficMetrics.rxHistory + rxRate).takeLast(24)
                val newTxHistory = (trafficMetrics.txHistory + txRate).takeLast(24)

                trafficMetrics = TrafficMetrics(
                    rxBytesPerSec = rxRate,
                    txBytesPerSec = txRate,
                    sessionRxBytes = sessionRx,
                    sessionTxBytes = sessionTx,
                    rxHistory = newRxHistory,
                    txHistory = newTxHistory,
                )
                _uiState.value = readState()
            }
        }
    }

    fun resolvePublicIp() {
        publicIpJob?.cancel()
        publicIpJob = viewModelScope.launch {
            isResolvingPublicIp = true
            _uiState.value = readState()
            val resolved = NetworkTools.fetchPublicIp()
            isResolvingPublicIp = false
            if (resolved != null) {
                publicVpnIp = resolved
                logActivity("Public IP resolved", resolved, ActivityLevel.SUCCESS)
            } else {
                val fallback = _uiState.value.activeServer?.ip?.takeIf { it.isNotBlank() }
                if (fallback != null) {
                    publicVpnIp = fallback
                    logActivity("Server exit IP", fallback, ActivityLevel.INFO)
                }
            }
            _uiState.value = readState()
        }
    }

    fun runSpeedTest() {
        if (speedTestResult.phase == SpeedTestPhase.PING ||
            speedTestResult.phase == SpeedTestPhase.DOWNLOAD ||
            speedTestResult.phase == SpeedTestPhase.UPLOAD
        ) {
            return
        }
        speedTestJob?.cancel()
        logActivity("Speed test started", "Measuring ping, download & upload", ActivityLevel.INFO)
        speedTestJob = viewModelScope.launch {
            val finalResult = NetworkTools.runSpeedTest { progress ->
                speedTestResult = progress
                _uiState.value = readState()
            }
            if (finalResult.phase == SpeedTestPhase.DONE) {
                val ping = finalResult.pingMs?.let { "${it} ms" } ?: "—"
                val dl = finalResult.downloadMbps?.let { String.format(Locale.US, "%.1f Mbps", it) } ?: "—"
                val ul = finalResult.uploadMbps?.let { String.format(Locale.US, "%.1f Mbps", it) } ?: "—"
                logActivity("Speed test done", "↓ $dl · ↑ $ul · $ping", ActivityLevel.SUCCESS)
            } else if (finalResult.phase == SpeedTestPhase.ERROR) {
                logActivity("Speed test failed", finalResult.errorMessage ?: "Network error", ActivityLevel.ERROR)
            }
        }
    }

    fun cancelSpeedTest() {
        speedTestJob?.cancel()
        speedTestResult = SpeedTestResult()
        _uiState.value = readState()
        logActivity("Speed test canceled", "", ActivityLevel.WARNING)
    }

    fun checkForUpdates() {
        if (updateCheckStatus is UpdateCheckStatus.Checking) return
        viewModelScope.launch {
            updateCheckStatus = UpdateCheckStatus.Checking
            _uiState.value = readState()
            val status = NetworkTools.checkLatestVersion(APP_DISPLAY_VERSION)
            updateCheckStatus = status
            when (status) {
                is UpdateCheckStatus.UpToDate ->
                    logActivity("Update check", "Running latest v$APP_DISPLAY_VERSION", ActivityLevel.SUCCESS)
                is UpdateCheckStatus.UpdateAvailable ->
                    logActivity("Update available", "v${status.latestVersion} available on GitHub Releases", ActivityLevel.WARNING)
                is UpdateCheckStatus.Error ->
                    logActivity("Update check failed", status.message, ActivityLevel.ERROR)
                else -> Unit
            }
            _uiState.value = readState()
        }
    }

    fun logActivity(title: String, detail: String = "", level: ActivityLevel = ActivityLevel.INFO) {
        val stamp = timeFormat.format(Date())
        val event = ActivityEvent(
            id = nextEventId++,
            timestamp = stamp,
            title = title,
            detail = detail,
            level = level,
        )
        activityEvents = (listOf(event) + activityEvents).take(40)
        _uiState.value = readState()
    }

    fun clearActivityLog() {
        activityEvents = emptyList()
        logActivity("Activity cleared", "", ActivityLevel.INFO)
    }

    private fun readState(): OscUiState {
        val rawStatus = getStringPrefValue(OscPrefKey.HOME_STATUS, prefs)
        return OscUiState(
            isConnectedFlag = getBooleanPrefValue(OscPrefKey.ROOT_STATE, prefs),
            isConnectorOn = getBooleanPrefValue(OscPrefKey.HOME_CONNECTOR, prefs),
            rawStatus = rawStatus,
            telemetry = parseSessionTelemetry(rawStatus),

            hostname = getStringPrefValue(OscPrefKey.HOME_HOSTNAME, prefs),
            username = getStringPrefValue(OscPrefKey.HOME_USERNAME, prefs),
            password = getStringPrefValue(OscPrefKey.HOME_PASSWORD, prefs),

            sslPort = getIntPrefValue(OscPrefKey.SSL_PORT, prefs),
            sslVersion = getStringPrefValue(OscPrefKey.SSL_VERSION, prefs),
            sslDoVerify = getBooleanPrefValue(OscPrefKey.SSL_DO_VERIFY, prefs),
            sslDoSpecifyCert = getBooleanPrefValue(OscPrefKey.SSL_DO_SPECIFY_CERT, prefs),
            sslCertDir = getURIPrefValue(OscPrefKey.SSL_CERT_DIR, prefs),
            sslDoSelectSuites = getBooleanPrefValue(OscPrefKey.SSL_DO_SELECT_SUITES, prefs),
            sslSuites = getSetPrefValue(OscPrefKey.SSL_SUITES, prefs).toSet(),
            sslDoUseCustomSni = getBooleanPrefValue(OscPrefKey.SSL_DO_USE_CUSTOM_SNI, prefs),
            sslCustomSni = getStringPrefValue(OscPrefKey.SSL_CUSTOM_SNI, prefs),

            proxyEnabled = getBooleanPrefValue(OscPrefKey.PROXY_DO_USE_PROXY, prefs),
            proxyHostname = getStringPrefValue(OscPrefKey.PROXY_HOSTNAME, prefs),
            proxyPort = getIntPrefValue(OscPrefKey.PROXY_PORT, prefs),
            proxyUsername = getStringPrefValue(OscPrefKey.PROXY_USERNAME, prefs),
            proxyPassword = getStringPrefValue(OscPrefKey.PROXY_PASSWORD, prefs),

            pppMru = getIntPrefValue(OscPrefKey.PPP_MRU, prefs),
            pppMtu = getIntPrefValue(OscPrefKey.PPP_MTU, prefs),
            pppAuthProtocols = getSetPrefValue(OscPrefKey.PPP_AUTH_PROTOCOLS, prefs).toSet(),
            pppAuthTimeout = getIntPrefValue(OscPrefKey.PPP_AUTH_TIMEOUT, prefs),
            pppIpv4Enabled = getBooleanPrefValue(OscPrefKey.PPP_IPv4_ENABLED, prefs),
            pppRequestStaticIpv4 = getBooleanPrefValue(OscPrefKey.PPP_DO_REQUEST_STATIC_IPv4_ADDRESS, prefs),
            pppStaticIpv4 = getStringPrefValue(OscPrefKey.PPP_STATIC_IPv4_ADDRESS, prefs),
            pppIpv6Enabled = getBooleanPrefValue(OscPrefKey.PPP_IPv6_ENABLED, prefs),

            dnsRequestAddress = getBooleanPrefValue(OscPrefKey.DNS_DO_REQUEST_ADDRESS, prefs),
            dnsUseCustomServer = getBooleanPrefValue(OscPrefKey.DNS_DO_USE_CUSTOM_SERVER, prefs),
            dnsCustomAddress = getStringPrefValue(OscPrefKey.DNS_CUSTOM_ADDRESS, prefs),

            routeDefault = getBooleanPrefValue(OscPrefKey.ROUTE_DO_ADD_DEFAULT_ROUTE, prefs),
            routePrivate = getBooleanPrefValue(OscPrefKey.ROUTE_DO_ROUTE_PRIVATE_ADDRESSES, prefs),
            routeCustomEnabled = getBooleanPrefValue(OscPrefKey.ROUTE_DO_ADD_CUSTOM_ROUTES, prefs),
            routeCustom = getStringPrefValue(OscPrefKey.ROUTE_CUSTOM_ROUTES, prefs),
            routeAppRuleEnabled = getBooleanPrefValue(OscPrefKey.ROUTE_DO_ENABLE_APP_BASED_RULE, prefs),
            routeAppListType = getStringPrefValue(OscPrefKey.ROUTE_APP_LIST_TYPE, prefs),
            routeShowBackgroundApps = getBooleanPrefValue(OscPrefKey.ROUTE_DO_SHOW_BACKGROUND_APPS, prefs),
            routeSelectedApps = getSetPrefValue(OscPrefKey.ROUTE_SELECTED_APPS, prefs).toSet(),

            reconnectionEnabled = getBooleanPrefValue(OscPrefKey.RECONNECTION_ENABLED, prefs),
            reconnectionCount = getIntPrefValue(OscPrefKey.RECONNECTION_COUNT, prefs),
            reconnectionInterval = getIntPrefValue(OscPrefKey.RECONNECTION_INTERVAL, prefs),

            logSaveEnabled = getBooleanPrefValue(OscPrefKey.LOG_DO_SAVE_LOG, prefs),
            logDir = getURIPrefValue(OscPrefKey.LOG_DIR, prefs),

            profiles = readProfiles(),

            servers = cachedServers,
            isLoadingServers = isLoadingServers,
            serverError = serverError,

            publicVpnIp = publicVpnIp,
            isResolvingPublicIp = isResolvingPublicIp,
            traffic = trafficMetrics,
            speedTest = speedTestResult,
            activityLog = activityEvents,
            updateCheckStatus = updateCheckStatus,
            themeMode = AppThemeMode.fromPref(prefs.getString(PREF_APP_THEME_MODE, null)),
        )
    }

    private fun readProfiles(): List<ProfileSummary> {
        return prefs.all.entries
            .filter { it.key.startsWith(PROFILE_KEY_HEADER) }
            .mapNotNull { entry ->
                val raw = entry.value as? String ?: return@mapNotNull null
                val parsed = deserializeProfile(raw) ?: return@mapNotNull null
                ProfileSummary(
                    key = entry.key,
                    name = entry.key.substringAfter(PROFILE_KEY_HEADER),
                    hostname = parsed.stringSetting[OscPrefKey.HOME_HOSTNAME.name].orEmpty(),
                    username = parsed.stringSetting[OscPrefKey.HOME_USERNAME.name].orEmpty(),
                    port = parsed.intSetting[OscPrefKey.SSL_PORT.name] ?: DEFAULT_INT_MAP.getValue(OscPrefKey.SSL_PORT),
                    sslVersion = parsed.stringSetting[OscPrefKey.SSL_VERSION.name] ?: "DEFAULT",
                    useProxy = parsed.booleanSetting[OscPrefKey.PROXY_DO_USE_PROXY.name] ?: false,
                    ipv4Enabled = parsed.booleanSetting[OscPrefKey.PPP_IPv4_ENABLED.name] ?: true,
                    ipv6Enabled = parsed.booleanSetting[OscPrefKey.PPP_IPv6_ENABLED.name] ?: false,
                    appRuleEnabled = parsed.booleanSetting[OscPrefKey.ROUTE_DO_ENABLE_APP_BASED_RULE.name] ?: false,
                    autoReconnect = parsed.booleanSetting[OscPrefKey.RECONNECTION_ENABLED.name] ?: false,
                    verifyHostname = parsed.booleanSetting[OscPrefKey.SSL_DO_VERIFY.name] ?: true,
                )
            }
            .sortedBy { it.name.lowercase() }
    }

    fun refreshServers(applyDefaultIfEmpty: Boolean = false) {
        if (isLoadingServers) return
        viewModelScope.launch {
            isLoadingServers = true
            serverError = null
            _uiState.value = readState()

            when (val result = ServerRepository.fetchServers()) {
                is ServerFetchResult.Success -> {
                    cachedServers = result.servers
                    serverError = null
                    isLoadingServers = false
                    logActivity("Servers updated", "${cachedServers.size} SSTP nodes loaded", ActivityLevel.INFO)

                    val currentHost = getStringPrefValue(OscPrefKey.HOME_HOSTNAME, prefs)
                    if (applyDefaultIfEmpty && currentHost.isBlank()) {
                        val pool = cachedServers.filter { it.isJapanOrKorea }.ifEmpty { cachedServers }
                        pool.randomOrNull()?.let { picked ->
                            applyServerCredentials(picked)
                            logActivity(
                                "Default server ready",
                                "${picked.flag} ${picked.displayCountry}",
                                ActivityLevel.SUCCESS,
                            )
                        }
                    }
                    _uiState.value = readState()
                }
                is ServerFetchResult.Error -> {
                    serverError = result.message
                    isLoadingServers = false
                    logActivity("Server load failed", result.message, ActivityLevel.ERROR)
                    _uiState.value = readState()
                }
            }
        }
    }

    fun selectServer(server: VpnServer) {
        publicVpnIp = null
        applyServerCredentials(server)
        logActivity("Server selected", "${server.flag} ${server.displayCountry}", ActivityLevel.INFO)
        _uiState.value = readState()
    }

    fun selectRandomJapanOrKoreaServer(): VpnServer? {
        val currentId = "${_uiState.value.hostname}:${_uiState.value.sslPort}"
        val jpKrPool = cachedServers.filter { it.isJapanOrKorea }
        val pool = jpKrPool.ifEmpty { cachedServers }
        if (pool.isEmpty()) return null

        val candidates = pool.filter { it.id != currentId }.ifEmpty { pool }
        val chosen = candidates.random()
        publicVpnIp = null
        applyServerCredentials(chosen)
        logActivity("Random JP/KR picked", "${chosen.flag} ${chosen.displayCountry}", ActivityLevel.INFO)
        _uiState.value = readState()
        return chosen
    }

    /**
     * Cycles to the next available server in the directory (wrapping around).
     */
    fun selectNextServer(logTitle: String = "Trying next server"): VpnServer? {
        if (cachedServers.isEmpty()) return null
        val currentId = "${_uiState.value.hostname}:${_uiState.value.sslPort}"
        val currentIndex = cachedServers.indexOfFirst { it.id == currentId }
        val nextIndex = if (currentIndex == -1) 0 else (currentIndex + 1) % cachedServers.size
        val next = cachedServers[nextIndex]
        publicVpnIp = null
        applyServerCredentials(next)
        logActivity(logTitle, "${next.flag} ${next.displayCountry}", ActivityLevel.INFO)
        _uiState.value = readState()
        return next
    }

    private fun applyServerCredentials(server: VpnServer) {
        prefs.edit()
            .putString(OscPrefKey.HOME_HOSTNAME.name, server.hostname)
            .putString(OscPrefKey.SSL_PORT.name, server.port.toString())
            .putString(OscPrefKey.HOME_USERNAME.name, DEFAULT_VPN_USERNAME)
            .putString(OscPrefKey.HOME_PASSWORD.name, DEFAULT_VPN_PASSWORD)
            .apply()
    }

    fun validateSettings(): String? = checkPreferences(prefs)

    internal fun setString(key: OscPrefKey, value: String) {
        setStringPrefValue(value, key, prefs)
        _uiState.value = readState()
    }

    internal fun setInt(key: OscPrefKey, value: Int) {
        setIntPrefValue(value, key, prefs)
        _uiState.value = readState()
    }

    internal fun setBoolean(key: OscPrefKey, value: Boolean) {
        setBooleanPrefValue(value, key, prefs)
        _uiState.value = readState()
    }

    internal fun setStringSet(key: OscPrefKey, value: Set<String>) {
        setSetPrefValue(value.toSet(), key, prefs)
        _uiState.value = readState()
    }

    internal fun setUri(key: OscPrefKey, uri: Uri?) {
        setURIPrefValue(uri, key, prefs)
        _uiState.value = readState()
    }

    fun saveCurrentProfile(customName: String): String {
        val fallbackName = getStringPrefValue(OscPrefKey.HOME_HOSTNAME, prefs).ifBlank { "Untitled" }
        val finalName = customName.trim().ifEmpty { fallbackName }
        prefs.edit()
            .putString(PROFILE_KEY_HEADER + finalName, serializeProfile(prefs))
            .apply()
        logActivity("Profile saved", finalName, ActivityLevel.SUCCESS)
        _uiState.value = readState()
        return finalName
    }

    fun loadProfile(profileKey: String): Boolean {
        val raw = prefs.getString(profileKey, null) ?: return false
        val profile = deserializeProfile(raw) ?: return false
        importProfile(profile, prefs)
        logActivity("Profile loaded", profileKey.substringAfter(PROFILE_KEY_HEADER), ActivityLevel.INFO)
        _uiState.value = readState()
        return true
    }

    fun deleteProfile(profileKey: String) {
        prefs.edit().remove(profileKey).apply()
        logActivity("Profile deleted", profileKey.substringAfter(PROFILE_KEY_HEADER), ActivityLevel.WARNING)
        _uiState.value = readState()
    }

    fun importProfileJson(jsonText: String): Boolean {
        val profile = deserializeProfile(jsonText) ?: return false
        importProfile(profile, prefs)
        logActivity("Profile imported", "JSON configuration applied", ActivityLevel.SUCCESS)
        _uiState.value = readState()
        return true
    }

    fun exportProfileJson(): String = serializeProfile(prefs)

    fun resetToDefaults() {
        autoFallbackArmed = false
        autoFallbackAttempts = 0
        publicVpnIp = null
        importProfile(null, prefs)
        val pool = cachedServers.filter { it.isJapanOrKorea }.ifEmpty { cachedServers }
        val picked = pool.randomOrNull()
        if (picked != null) {
            applyServerCredentials(picked)
            logActivity("Settings reset", "Default server set to ${picked.flag} ${picked.displayCountry}", ActivityLevel.WARNING)
        } else {
            logActivity("Settings reset", "Defaults reloaded; fetching JP/KR server…", ActivityLevel.WARNING)
            refreshServers(applyDefaultIfEmpty = true)
        }
        _uiState.value = readState()
    }

    fun loadInstalledApps(showBackgroundApps: Boolean = _uiState.value.routeShowBackgroundApps) {
        viewModelScope.launch {
            _isLoadingApps.value = true
            val pm = getApplication<Application>().packageManager
            val selected = getSetPrefValue(OscPrefKey.ROUTE_SELECTED_APPS, prefs).toSet()
            val items = withContext(Dispatchers.IO) {
                getInstalledAppInfos(showBackgroundApps, pm)
                    .map { info ->
                        InstalledAppItem(
                            packageName = info.packageName,
                            label = runCatching { pm.getApplicationLabel(info).toString() }
                                .getOrDefault(info.packageName),
                            icon = runCatching { pm.getApplicationIcon(info) }.getOrNull(),
                            isSelected = selected.contains(info.packageName),
                        )
                    }
                    .sortedWith(compareByDescending<InstalledAppItem> { it.isSelected }.thenBy { it.label.lowercase() })
            }
            _installedApps.value = items
            _isLoadingApps.value = false
        }
    }

    fun toggleAppSelection(packageName: String) {
        val currentSelected = _uiState.value.routeSelectedApps.toMutableSet()
        if (!currentSelected.add(packageName)) {
            currentSelected.remove(packageName)
        }
        setSetPrefValue(currentSelected, OscPrefKey.ROUTE_SELECTED_APPS, prefs)
        _installedApps.value = _installedApps.value.map {
            if (it.packageName == packageName) it.copy(isSelected = currentSelected.contains(packageName)) else it
        }
        _uiState.value = readState()
    }

    fun setAllVisibleAppsSelected(visiblePackageNames: Set<String>, selected: Boolean) {
        val current = _uiState.value.routeSelectedApps.toMutableSet()
        if (selected) {
            current.addAll(visiblePackageNames)
        } else {
            current.removeAll(visiblePackageNames)
        }
        setSetPrefValue(current, OscPrefKey.ROUTE_SELECTED_APPS, prefs)
        _installedApps.value = _installedApps.value.map {
            if (it.packageName in visiblePackageNames) it.copy(isSelected = selected) else it
        }
        _uiState.value = readState()
    }
}

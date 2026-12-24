package kittoku.osc.data

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.URL

internal const val SERVERS_API_URL = "https://small-river-65e8.da7oud.workers.dev/"
internal const val DEFAULT_VPN_USERNAME = "vpn"
internal const val DEFAULT_VPN_PASSWORD = "vpn"

@Serializable
private data class ServerDirectoryResponse(
    val success: Boolean = false,
    val count: Int = 0,
    val servers: List<ServerDto> = emptyList(),
)

@Serializable
private data class ServerDto(
    val country: String = "",
    @SerialName("country_code")
    val countryCode: String = "",
    val flag: String = "",
    val hostname: String = "",
    val ip: String = "",
    @SerialName("softether_hostname")
    val softetherHostname: String? = null,
    val metrics: ServerMetricsDto = ServerMetricsDto(),
    val protocols: ServerProtocolsDto = ServerProtocolsDto(),
)

@Serializable
private data class ServerMetricsDto(
    val speed: String = "",
    @SerialName("ping_ms")
    val pingMs: Int? = null,
    val sessions: String = "",
    val uptime: String = "",
    val score: String = "",
)

@Serializable
private data class ServerProtocolsDto(
    val softether: Boolean = false,
    val sstp: Boolean = false,
)

@Immutable
data class VpnServer(
    val id: String,
    val country: String,
    val countryCode: String,
    val flag: String,
    val softetherHostname: String,
    val hostname: String,
    val port: Int,
    val ip: String,
    val speed: String,
    val speedMbps: Double,
    val pingMs: Int?,
    val sessions: Int,
    val uptime: String,
    val score: Int,
) {
    val isJapanOrKorea: Boolean
        get() {
            val code = countryCode.uppercase()
            val name = country.lowercase()
            return code == "JP" || code == "KR" || name.contains("japan") || name.contains("korea")
        }

    val displayCountry: String
        get() = when (countryCode.uppercase()) {
            "KR" -> "Korea"
            "HR" -> "Croatia"
            "RU" -> "Russia"
            "VN" -> "Vietnam"
            else -> country.ifBlank { countryCode.ifBlank { "Unknown" } }
        }
}

sealed interface ServerFetchResult {
    data class Success(val servers: List<VpnServer>) : ServerFetchResult
    data class Error(val message: String) : ServerFetchResult
}

internal object ServerRepository {
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    /**
     * Strictly parses "host:port" from softether_hostname.
     * Returns null if missing, blank, has no port separator, or port is not in 1..65535.
     */
    internal fun parseHostAndPort(softetherHostname: String?): Pair<String, Int>? {
        val raw = softetherHostname?.trim() ?: return null
        if (raw.isEmpty()) return null

        val colonIndex = raw.lastIndexOf(':')
        if (colonIndex <= 0 || colonIndex == raw.lastIndex) return null

        val host = raw.substring(0, colonIndex).trim()
        val portText = raw.substring(colonIndex + 1).trim()
        if (host.isEmpty() || portText.isEmpty()) return null

        val port = portText.toIntOrNull() ?: return null
        if (port !in 1..65535) return null

        return host to port
    }

    private fun parseSpeedMbps(raw: String): Double {
        return raw.substringBefore(" ").replace(",", "").toDoubleOrNull() ?: 0.0
    }

    suspend fun fetchServers(): ServerFetchResult = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            val url = URL(SERVERS_API_URL)
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 15_000
                setRequestProperty("Accept", "application/json")
            }

            val code = connection.responseCode
            if (code !in 200..299) {
                return@withContext ServerFetchResult.Error("Server list unavailable (HTTP $code)")
            }

            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val parsed = json.decodeFromString<ServerDirectoryResponse>(body)

            val validServers = parsed.servers
                .filter { it.protocols.sstp }
                .mapNotNull { dto ->
                    val hostPort = parseHostAndPort(dto.softetherHostname) ?: return@mapNotNull null
                    val (host, port) = hostPort
                    VpnServer(
                        id = "${host}:${port}",
                        country = dto.country,
                        countryCode = dto.countryCode.uppercase(),
                        flag = dto.flag,
                        softetherHostname = "$host:$port",
                        hostname = host,
                        port = port,
                        ip = dto.ip,
                        speed = dto.metrics.speed.ifBlank { "—" },
                        speedMbps = parseSpeedMbps(dto.metrics.speed),
                        pingMs = dto.metrics.pingMs,
                        sessions = dto.metrics.sessions.replace(",", "").toIntOrNull() ?: 0,
                        uptime = dto.metrics.uptime.ifBlank { "—" },
                        score = dto.metrics.score.replace(",", "").toIntOrNull() ?: 0,
                    )
                }
                .distinctBy { it.id }

            if (validServers.isEmpty()) {
                ServerFetchResult.Error("No SSTP servers with valid ports found")
            } else {
                ServerFetchResult.Success(validServers)
            }
        } catch (e: Exception) {
            ServerFetchResult.Error(e.localizedMessage ?: "Failed to load servers")
        } finally {
            connection?.disconnect()
        }
    }
}

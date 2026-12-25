package kittoku.osc.data

import androidx.compose.runtime.Immutable
import kittoku.osc.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.max

internal val APP_DISPLAY_VERSION: String = BuildConfig.VERSION_NAME
internal const val CONTACT_WEBSITE = "https://gidor.co"
internal const val CONTACT_EMAIL = "info@gidor.co"

enum class SpeedTestPhase {
    IDLE,
    PING,
    DOWNLOAD,
    UPLOAD,
    DONE,
    ERROR,
}

@Immutable
data class SpeedTestResult(
    val phase: SpeedTestPhase = SpeedTestPhase.IDLE,
    val progress: Float = 0f,
    val pingMs: Int? = null,
    val downloadMbps: Double? = null,
    val uploadMbps: Double? = null,
    val errorMessage: String? = null,
)

sealed interface UpdateCheckStatus {
    data object Idle : UpdateCheckStatus
    data object Checking : UpdateCheckStatus
    data class UpToDate(val currentVersion: String, val latestVersion: String) : UpdateCheckStatus
    data class UpdateAvailable(
        val currentVersion: String,
        val latestVersion: String,
        val url: String = CONTACT_WEBSITE,
    ) : UpdateCheckStatus
    data class Error(val message: String) : UpdateCheckStatus
}

internal object NetworkTools {

    fun isPrivateOrInternalIp(ip: String): Boolean {
        val clean = ip.substringBefore("/").trim()
        if (clean.isEmpty()) return true
        val parts = clean.split(".")
        if (parts.size == 4) {
            val a = parts[0].toIntOrNull() ?: return true
            val b = parts[1].toIntOrNull() ?: return true
            return a == 10 ||
                a == 127 ||
                (a == 172 && b in 16..31) ||
                (a == 192 && b == 168) ||
                (a == 169 && b == 254) ||
                a == 0
        }
        val lower = clean.lowercase()
        return lower.startsWith("fe80") || lower.startsWith("fc") || lower.startsWith("fd") || lower == "::1"
    }

    suspend fun fetchPublicIp(): String? = withContext(Dispatchers.IO) {
        val endpoints = listOf(
            "https://api.ipify.org",
            "https://ipv4.icanhazip.com",
            "https://ifconfig.me/ip",
        )
        for (endpoint in endpoints) {
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 6_000
                    readTimeout = 6_000
                    setRequestProperty("Accept", "text/plain")
                }
                if (conn.responseCode in 200..299) {
                    val ip = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }.trim()
                    if (ip.isNotEmpty() && !ip.contains("<") && !isPrivateOrInternalIp(ip)) {
                        return@withContext ip
                    }
                }
            } catch (_: Exception) {
                // try next endpoint
            } finally {
                conn?.disconnect()
            }
        }
        null
    }

    suspend fun runSpeedTest(
        onProgress: (SpeedTestResult) -> Unit,
    ): SpeedTestResult = withContext(Dispatchers.IO) {
        var pingMs: Int? = null
        var downloadMbps: Double? = null
        var uploadMbps: Double? = null

        try {
            // 1. Ping measurement (best of 2 HTTP round trips)
            onProgress(SpeedTestResult(phase = SpeedTestPhase.PING, progress = 0.08f))
            val samples = mutableListOf<Long>()
            repeat(2) {
                currentCoroutineContext().ensureActive()
                var conn: HttpURLConnection? = null
                try {
                    val start = System.nanoTime()
                    conn = (URL("https://speed.cloudflare.com/__down?bytes=0").openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = 6_000
                        readTimeout = 6_000
                    }
                    conn.responseCode
                    val elapsedMs = (System.nanoTime() - start) / 1_000_000L
                    if (elapsedMs > 0) samples.add(elapsedMs)
                } finally {
                    conn?.disconnect()
                }
            }
            pingMs = samples.minOrNull()?.toInt()
            onProgress(
                SpeedTestResult(
                    phase = SpeedTestPhase.DOWNLOAD,
                    progress = 0.25f,
                    pingMs = pingMs,
                )
            )

            // 2. Download test (up to 4 MB, max 8 seconds)
            val targetBytes = 4_000_000
            var totalRead = 0L
            val dlStart = System.nanoTime()
            var dlConn: HttpURLConnection? = null
            try {
                dlConn = (URL("https://speed.cloudflare.com/__down?bytes=$targetBytes").openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 8_000
                    readTimeout = 8_000
                }
                val buffer = ByteArray(16 * 1024)
                dlConn.inputStream.use { input ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read <= 0) break
                        totalRead += read
                        val elapsedSec = max((System.nanoTime() - dlStart) / 1_000_000_000.0, 0.05)
                        val liveMbps = (totalRead * 8.0) / elapsedSec / 1_000_000.0
                        val frac = (totalRead.toFloat() / targetBytes.toFloat()).coerceIn(0f, 1f)
                        onProgress(
                            SpeedTestResult(
                                phase = SpeedTestPhase.DOWNLOAD,
                                progress = 0.25f + frac * 0.4f,
                                pingMs = pingMs,
                                downloadMbps = liveMbps,
                            )
                        )
                        if (elapsedSec > 8.0) break
                    }
                }
                val dlElapsedSec = max((System.nanoTime() - dlStart) / 1_000_000_000.0, 0.05)
                downloadMbps = (totalRead * 8.0) / dlElapsedSec / 1_000_000.0
            } finally {
                dlConn?.disconnect()
            }

            // 3. Upload test (1 MB payload)
            onProgress(
                SpeedTestResult(
                    phase = SpeedTestPhase.UPLOAD,
                    progress = 0.68f,
                    pingMs = pingMs,
                    downloadMbps = downloadMbps,
                )
            )
            val uploadSize = 1_000_000
            val chunk = ByteArray(16 * 1024) { 0x5A }
            var totalWritten = 0L
            val ulStart = System.nanoTime()
            var ulConn: HttpURLConnection? = null
            try {
                ulConn = (URL("https://speed.cloudflare.com/__up").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    doOutput = true
                    setFixedLengthStreamingMode(uploadSize)
                    connectTimeout = 8_000
                    readTimeout = 8_000
                    setRequestProperty("Content-Type", "application/octet-stream")
                }
                val out: OutputStream = ulConn.outputStream
                out.use { stream ->
                    while (totalWritten < uploadSize) {
                        currentCoroutineContext().ensureActive()
                        val remaining = (uploadSize - totalWritten).toInt()
                        val toWrite = minOf(chunk.size, remaining)
                        stream.write(chunk, 0, toWrite)
                        totalWritten += toWrite
                        val elapsedSec = max((System.nanoTime() - ulStart) / 1_000_000_000.0, 0.05)
                        val liveMbps = (totalWritten * 8.0) / elapsedSec / 1_000_000.0
                        val frac = (totalWritten.toFloat() / uploadSize.toFloat()).coerceIn(0f, 1f)
                        onProgress(
                            SpeedTestResult(
                                phase = SpeedTestPhase.UPLOAD,
                                progress = 0.68f + frac * 0.28f,
                                pingMs = pingMs,
                                downloadMbps = downloadMbps,
                                uploadMbps = liveMbps,
                            )
                        )
                        if (elapsedSec > 8.0) break
                    }
                    stream.flush()
                }
                ulConn.responseCode
                val ulElapsedSec = max((System.nanoTime() - ulStart) / 1_000_000_000.0, 0.05)
                uploadMbps = (totalWritten * 8.0) / ulElapsedSec / 1_000_000.0
            } finally {
                ulConn?.disconnect()
            }

            val done = SpeedTestResult(
                phase = SpeedTestPhase.DONE,
                progress = 1f,
                pingMs = pingMs,
                downloadMbps = downloadMbps,
                uploadMbps = uploadMbps,
            )
            onProgress(done)
            done
        } catch (e: Exception) {
            val err = SpeedTestResult(
                phase = SpeedTestPhase.ERROR,
                progress = 0f,
                pingMs = pingMs,
                downloadMbps = downloadMbps,
                uploadMbps = uploadMbps,
                errorMessage = e.localizedMessage ?: "Speed test failed",
            )
            onProgress(err)
            err
        }
    }

    suspend fun checkLatestVersion(currentVersion: String = APP_DISPLAY_VERSION): UpdateCheckStatus =
        withContext(Dispatchers.IO) {
            val candidates = listOf(
                "$CONTACT_WEBSITE/version.json",
                "$CONTACT_WEBSITE/api/version",
                "$CONTACT_WEBSITE/latest-version.txt",
                "$CONTACT_WEBSITE/",
            )

            val versionRegex = Regex("""(?i)(?:version|latest_version|latest|release|v)["'\s:=]{0,6}(\d+\.\d+(?:\.\d+)?)""")

            var reachable = false
            for (urlStr in candidates) {
                var conn: HttpURLConnection? = null
                try {
                    conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = 8_000
                        readTimeout = 8_000
                        instanceFollowRedirects = true
                        setRequestProperty("Accept", "application/json, text/plain, text/html")
                    }
                    val code = conn.responseCode
                    if (code !in 200..299) continue
                    reachable = true

                    val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    val trimmed = body.trim()
                    val foundVersion = when {
                        Regex("""^\d+\.\d+(?:\.\d+)?$""").matches(trimmed) -> trimmed
                        else -> versionRegex.find(trimmed)?.groupValues?.getOrNull(1)
                    }

                    if (!foundVersion.isNullOrBlank()) {
                        return@withContext if (compareSemver(foundVersion, currentVersion) > 0) {
                            UpdateCheckStatus.UpdateAvailable(currentVersion, foundVersion, CONTACT_WEBSITE)
                        } else {
                            UpdateCheckStatus.UpToDate(currentVersion, foundVersion)
                        }
                    }
                } catch (_: Exception) {
                    // try next candidate
                } finally {
                    conn?.disconnect()
                }
            }

            if (reachable) {
                UpdateCheckStatus.UpToDate(currentVersion, currentVersion)
            } else {
                UpdateCheckStatus.Error("Unable to reach gidor.co. Check your connection and try again.")
            }
        }

    internal fun compareSemver(a: String, b: String): Int {
        val pa = a.split(".").mapNotNull { it.toIntOrNull() }
        val pb = b.split(".").mapNotNull { it.toIntOrNull() }
        val maxLen = maxOf(pa.size, pb.size)
        for (i in 0 until maxLen) {
            val va = pa.getOrElse(i) { 0 }
            val vb = pb.getOrElse(i) { 0 }
            if (va != vb) return va.compareTo(vb)
        }
        return 0
    }
}

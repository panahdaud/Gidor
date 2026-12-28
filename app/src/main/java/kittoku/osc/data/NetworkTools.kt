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
internal const val GITHUB_REPO = "panahdaud/Gidor"
internal const val GITHUB_RELEASES_PAGE = "https://github.com/panahdaud/Gidor/releases"
private const val GITHUB_RELEASES_API = "https://api.github.com/repos/panahdaud/Gidor/releases?per_page=10"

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

@Immutable
data class GithubReleaseInfo(
    val tagName: String,
    val version: String,
    val name: String,
    val changelog: String,
    val publishedAt: String,
    val htmlUrl: String,
    val apkDownloadUrl: String? = null,
)

sealed interface UpdateCheckStatus {
    data object Idle : UpdateCheckStatus
    data object Checking : UpdateCheckStatus
    data class UpToDate(
        val currentVersion: String,
        val latestVersion: String,
        val recentReleases: List<GithubReleaseInfo> = emptyList(),
    ) : UpdateCheckStatus
    data class UpdateAvailable(
        val currentVersion: String,
        val latestVersion: String,
        val url: String = GITHUB_RELEASES_PAGE,
        val latestRelease: GithubReleaseInfo? = null,
        val newerReleases: List<GithubReleaseInfo> = emptyList(),
        val recentReleases: List<GithubReleaseInfo> = emptyList(),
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
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(GITHUB_RELEASES_API).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 10_000
                    readTimeout = 10_000
                    instanceFollowRedirects = true
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("User-Agent", "Gidor-Android/$currentVersion")
                }
                val code = conn.responseCode
                if (code !in 200..299) {
                    val hint = if (code == 403 || code == 429) {
                        "GitHub API rate limit reached. Try again shortly or open Releases on GitHub."
                    } else {
                        "Unable to check GitHub Releases (HTTP $code)."
                    }
                    return@withContext UpdateCheckStatus.Error(hint)
                }

                val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val arr = org.json.JSONArray(body)
                val releases = buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        if (obj.optBoolean("draft", false)) continue
                        if (obj.optBoolean("prerelease", false)) continue
                        val tag = obj.optString("tag_name").trim()
                        val parsedVersion = extractSemver(tag).ifBlank {
                            extractSemver(obj.optString("name"))
                        }
                        if (parsedVersion.isBlank()) continue
                        val htmlUrl = obj.optString("html_url").trim()
                            .takeIf { it.startsWith("https://") } ?: GITHUB_RELEASES_PAGE
                        val assets = obj.optJSONArray("assets")
                        var apkUrl: String? = null
                        if (assets != null) {
                            // Prefer release APK over unsigned/debug
                            for (j in 0 until assets.length()) {
                                val asset = assets.optJSONObject(j) ?: continue
                                val assetName = asset.optString("name").lowercase()
                                val dlUrl = asset.optString("browser_download_url").trim()
                                if (assetName.endsWith(".apk") && dlUrl.startsWith("https://")) {
                                    if (assetName.contains("release") && !assetName.contains("unsigned")) {
                                        apkUrl = dlUrl
                                        break
                                    } else if (apkUrl == null && !assetName.contains("unsigned")) {
                                        apkUrl = dlUrl
                                    } else if (apkUrl == null) {
                                        apkUrl = dlUrl
                                    }
                                }
                            }
                        }
                        add(
                            GithubReleaseInfo(
                                tagName = tag.ifBlank { "v$parsedVersion" },
                                version = parsedVersion,
                                name = obj.optString("name").ifBlank { tag.ifBlank { "v$parsedVersion" } },
                                changelog = obj.optString("body").trim().ifBlank { "No changelog provided." },
                                publishedAt = obj.optString("published_at").take(10),
                                htmlUrl = htmlUrl,
                                apkDownloadUrl = apkUrl,
                            )
                        )
                    }
                }.sortedWith { a, b -> compareSemver(b.version, a.version) }

                if (releases.isEmpty()) {
                    return@withContext UpdateCheckStatus.UpToDate(currentVersion, currentVersion, emptyList())
                }

                val latest = releases.first()
                val newer = releases.filter { compareSemver(it.version, currentVersion) > 0 }
                if (newer.isNotEmpty()) {
                    UpdateCheckStatus.UpdateAvailable(
                        currentVersion = currentVersion,
                        latestVersion = latest.version,
                        url = latest.htmlUrl,
                        latestRelease = latest,
                        newerReleases = newer,
                        recentReleases = releases,
                    )
                } else {
                    UpdateCheckStatus.UpToDate(
                        currentVersion = currentVersion,
                        latestVersion = latest.version,
                        recentReleases = releases,
                    )
                }
            } catch (_: Exception) {
                UpdateCheckStatus.Error("Unable to reach GitHub Releases. Check your connection and try again.")
            } finally {
                conn?.disconnect()
            }
        }

    private fun extractSemver(raw: String): String {
        val match = Regex("""(\d+\.\d+(?:\.\d+)?)""").find(raw)
        return match?.groupValues?.getOrNull(1).orEmpty()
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

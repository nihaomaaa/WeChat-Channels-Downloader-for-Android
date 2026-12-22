package app.streamsave.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

data class UpdateRelease(
    val versionTag: String,
    val title: String,
    val changelog: String,
    val acceleratedDownloadUrl: String,
    val directDownloadUrl: String,
    val releasePageUrl: String,
    val sourceLabel: String,
)

sealed interface UpdateCheckResult {
    data class Available(val release: UpdateRelease) : UpdateCheckResult
    data class UpToDate(val currentVersion: String) : UpdateCheckResult
    data class Failed(val reason: String) : UpdateCheckResult
}

/**
 * China-mainland-friendly GitHub Release update checker:
 * 1. Tries verified China-accessible GitHub API mirrors (gh-proxy / hk.gh-proxy), jsDelivr CDN
 *    `update.json`, and direct GitHub API in resilient fallback order.
 * 2. When a newer version is found, probes live China download acceleration proxies so users in
 *    Mainland China get a fast, unblocked direct APK download link (with GitHub original link as backup).
 */
class UpdateChecker(baseClient: OkHttpClient) {
    private val client = baseClient.newBuilder()
        .connectTimeout(7, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .callTimeout(10, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    suspend fun check(currentVersion: String): UpdateCheckResult = withContext(Dispatchers.IO) {
        val rawRelease = fetchLatestRelease()
            ?: return@withContext UpdateCheckResult.Failed("暂时无法连接更新服务器，请检查网络后重试")

        if (compareVersions(rawRelease.versionTag, currentVersion) > 0) {
            val fastUrl = resolveBestChinaDownloadUrl(rawRelease.directDownloadUrl)
            UpdateCheckResult.Available(rawRelease.copy(acceleratedDownloadUrl = fastUrl))
        } else {
            UpdateCheckResult.UpToDate(currentVersion)
        }
    }

    private fun fetchLatestRelease(): UpdateRelease? {
        // 1. Try China-accelerated GitHub Releases API mirrors + direct GitHub API
        for ((label, url) in RELEASE_API_ENDPOINTS) {
            val json = fetchJson(url) ?: continue
            parseGitHubReleaseJson(json, label)?.let { return it }
        }
        // 2. Fallback: static update.json hosted via jsDelivr CDN (highly reliable in Mainland China)
        for ((label, url) in CDN_MANIFEST_ENDPOINTS) {
            val json = fetchJson(url) ?: continue
            parseManifestJson(json, label)?.let { return it }
        }
        return null
    }

    private fun fetchJson(url: String): JSONObject? {
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json, application/json")
            .header("User-Agent", "WeChat-Channels-Downloader-Android")
            .build()
        return try {
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return null
                val body = res.body?.string() ?: return null
                if (body.length > 512 * 1024) return null
                JSONObject(body)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun parseGitHubReleaseJson(json: JSONObject, sourceLabel: String): UpdateRelease? {
        val tag = json.optString("tag_name").trim()
        if (tag.isBlank()) return null
        val name = json.optString("name").ifBlank { tag }
        val body = json.optString("body").trim()
        val htmlUrl = json.optString("html_url").ifBlank { RELEASES_PAGE_URL }
        var apkUrl = ""
        val assets = json.optJSONArray("assets")
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val assetName = asset.optString("name")
                val dl = asset.optString("browser_download_url")
                if (assetName.endsWith(".apk", ignoreCase = true) && dl.startsWith("https://")) {
                    apkUrl = dl
                    break
                }
            }
        }
        val direct = apkUrl.ifBlank { htmlUrl }
        return UpdateRelease(
            versionTag = tag,
            title = name,
            changelog = body.take(1500),
            acceleratedDownloadUrl = wrapChinaProxy(CHINA_DOWNLOAD_PROXIES.first(), direct),
            directDownloadUrl = direct,
            releasePageUrl = htmlUrl,
            sourceLabel = sourceLabel,
        )
    }

    private fun parseManifestJson(json: JSONObject, sourceLabel: String): UpdateRelease? {
        val tag = json.optString("version").trim()
        if (tag.isBlank()) return null
        val title = json.optString("title").ifBlank { tag }
        val changelog = json.optString("changelog").trim()
        val direct = json.optString("downloadUrl").ifBlank { RELEASES_PAGE_URL }
        val accelerated = json.optString("chinaDownloadUrl").ifBlank {
            wrapChinaProxy(CHINA_DOWNLOAD_PROXIES.first(), direct)
        }
        val page = json.optString("releasePageUrl").ifBlank { RELEASES_PAGE_URL }
        return UpdateRelease(
            versionTag = tag,
            title = title,
            changelog = changelog.take(1500),
            acceleratedDownloadUrl = accelerated,
            directDownloadUrl = direct,
            releasePageUrl = page,
            sourceLabel = sourceLabel,
        )
    }

    private fun resolveBestChinaDownloadUrl(directUrl: String): String {
        if (!directUrl.startsWith("https://github.com/")) return directUrl
        val probeClient = client.newBuilder()
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(3, TimeUnit.SECONDS)
            .callTimeout(4, TimeUnit.SECONDS)
            .build()
        for (proxyPrefix in CHINA_DOWNLOAD_PROXIES) {
            val candidate = wrapChinaProxy(proxyPrefix, directUrl)
            val req = Request.Builder()
                .url(candidate)
                .head()
                .header("User-Agent", "WeChat-Channels-Downloader-Android")
                .build()
            val ok = try {
                probeClient.newCall(req).execute().use { it.isSuccessful }
            } catch (_: IOException) {
                false
            }
            if (ok) return candidate
        }
        return wrapChinaProxy(CHINA_DOWNLOAD_PROXIES.first(), directUrl)
    }

    companion object {
        const val REPO_PATH = "nihaomaaa/WeChat-Channels-Downloader-for-Android"
        const val RELEASES_PAGE_URL = "https://github.com/$REPO_PATH/releases/latest"
        private const val GITHUB_LATEST_API = "https://api.github.com/repos/$REPO_PATH/releases/latest"

        private val CHINA_DOWNLOAD_PROXIES = listOf(
            "https://gh-proxy.com/",
            "https://hk.gh-proxy.com/",
            "https://v6.gh-proxy.com/",
        )

        private val RELEASE_API_ENDPOINTS = listOf(
            "国内镜像 (gh-proxy)" to "https://gh-proxy.com/$GITHUB_LATEST_API",
            "香港镜像 (hk.gh-proxy)" to "https://hk.gh-proxy.com/$GITHUB_LATEST_API",
            "GitHub 官方接口" to GITHUB_LATEST_API,
        )

        private val CDN_MANIFEST_ENDPOINTS = listOf(
            "jsDelivr CDN" to "https://cdn.jsdelivr.net/gh/$REPO_PATH@main/update.json",
            "Fastly CDN" to "https://fastly.jsdelivr.net/gh/$REPO_PATH@main/update.json",
            "国内镜像清单" to "https://gh-proxy.com/https://raw.githubusercontent.com/$REPO_PATH/main/update.json",
        )

        fun wrapChinaProxy(proxyPrefix: String, githubUrl: String): String =
            if (githubUrl.startsWith("https://github.com/")) proxyPrefix + githubUrl else githubUrl

        /**
         * Compares version strings like `V2.1`, `v2.0`, `2.1.0` cleanly (case-insensitive).
         * Returns > 0 if [remote] is newer than [current], 0 if equal, < 0 if older.
         */
        fun compareVersions(remote: String, current: String): Int {
            val a = parseVersionParts(remote)
            val b = parseVersionParts(current)
            val maxLen = maxOf(a.size, b.size)
            for (i in 0 until maxLen) {
                val ai = a.getOrElse(i) { 0 }
                val bi = b.getOrElse(i) { 0 }
                if (ai != bi) return ai.compareTo(bi)
            }
            return 0
        }

        private fun parseVersionParts(raw: String): List<Int> {
            val cleaned = raw.trim().removePrefix("v").removePrefix("V")
            return Regex("\\d+").findAll(cleaned).mapNotNull { it.value.toIntOrNull() }.toList()
        }
    }
}

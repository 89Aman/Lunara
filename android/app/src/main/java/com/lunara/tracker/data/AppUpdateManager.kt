package com.lunara.tracker.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.lunara.tracker.BuildConfig
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

data class AppUpdateInfo(
    val versionName: String,
    val releaseNotes: String,
    val apkDownloadUrl: String,
    val htmlUrl: String,
    val apkSizeBytes: Long
)

enum class InstallLaunchResult {
    LAUNCHED_INSTALLER,
    NEEDS_INSTALL_PERMISSION,
    FAILED
}

object AppUpdateManager {
    private val json = Json { ignoreUnknownKeys = true }
    private val allowedDownloadHosts = setOf(
        "github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com",
        "github-releases.githubusercontent.com"
    )

    internal fun parseVersionParts(raw: String): List<Int>? {
        val cleaned = raw.trim().removePrefix("v").removePrefix("V").substringBefore("-").substringBefore("+")
        if (cleaned.isEmpty()) return null
        val parts = cleaned.split(".")
        val nums = parts.map { it.toIntOrNull() ?: return null }
        return if (nums.isEmpty()) null else nums
    }

    fun isNewerVersion(remoteVersion: String, currentVersion: String): Boolean {
        val remote = parseVersionParts(remoteVersion) ?: return false
        val current = parseVersionParts(currentVersion) ?: return false
        val maxLen = maxOf(remote.size, current.size)
        for (i in 0 until maxLen) {
            val r = remote.getOrElse(i) { 0 }
            val c = current.getOrElse(i) { 0 }
            if (r != c) return r > c
        }
        return false
    }

    fun isAllowedDownloadUrl(rawUrl: String): Boolean {
        val uri = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        val host = uri.host?.lowercase() ?: return false
        return host in allowedDownloadHosts
    }

    fun parseGitHubRelease(jsonBody: String, currentVersion: String): AppUpdateInfo? {
        val root = runCatching { json.parseToJsonElement(jsonBody).jsonObject }.getOrNull() ?: return null
        if (root["draft"]?.jsonPrimitive?.booleanOrNull == true) return null
        if (root["prerelease"]?.jsonPrimitive?.booleanOrNull == true) return null

        val tagName = root["tag_name"]?.jsonPrimitive?.content?.trim().orEmpty()
        if (!isNewerVersion(tagName, currentVersion)) return null

        val assets = root["assets"]?.jsonArray.orEmpty()
        val apkAssets = assets.mapNotNull { el ->
            val obj = el.jsonObject
            val name = obj["name"]?.jsonPrimitive?.content.orEmpty()
            val url = obj["browser_download_url"]?.jsonPrimitive?.content.orEmpty()
            val size = obj["size"]?.jsonPrimitive?.longOrNull ?: 0L
            if (name.endsWith(".apk", ignoreCase = true) && isAllowedDownloadUrl(url)) {
                Triple(name, url, size)
            } else {
                null
            }
        }
        val selected = apkAssets.firstOrNull { it.first.contains("release", ignoreCase = true) }
            ?: apkAssets.firstOrNull()
            ?: return null

        val notes = root["body"]?.jsonPrimitive?.content?.trim().orEmpty()
        val htmlUrl = root["html_url"]?.jsonPrimitive?.content?.trim().orEmpty()
        return AppUpdateInfo(
            versionName = tagName.removePrefix("v").removePrefix("V"),
            releaseNotes = notes,
            apkDownloadUrl = selected.second,
            htmlUrl = htmlUrl,
            apkSizeBytes = selected.third
        )
    }

    suspend fun checkForUpdate(
        repo: String = BuildConfig.UPDATE_REPO,
        currentVersion: String = BuildConfig.VERSION_NAME
    ): Result<AppUpdateInfo?> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanRepo = repo.trim().trim('/')
            require(cleanRepo.contains("/")) { "Update repository is not configured." }
            val endpoint = "https://api.github.com/repos/$cleanRepo/releases/latest"
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "Lunara-Android/$currentVersion")
            }
            try {
                val code = conn.responseCode
                if (code == 404) return@runCatching null
                if (code !in 200..299) {
                    throw IllegalStateException("Could not check for updates right now (HTTP $code).")
                }
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                parseGitHubRelease(body, currentVersion)
            } finally {
                conn.disconnect()
            }
        }
    }

    suspend fun downloadUpdateApk(
        context: Context,
        info: AppUpdateInfo,
        onProgress: (Float) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            require(isAllowedDownloadUrl(info.apkDownloadUrl)) { "Blocked untrusted update URL." }

            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            val tempFile = File(updatesDir, "lunara-update.apk.tmp")
            val targetFile = File(updatesDir, "lunara-update.apk")
            if (tempFile.exists()) tempFile.delete()

            var currentUrl = info.apkDownloadUrl
            var redirects = 0
            var conn: HttpURLConnection? = null
            try {
                while (true) {
                    require(isAllowedDownloadUrl(currentUrl)) { "Blocked redirect to untrusted host." }
                    val c = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        instanceFollowRedirects = false
                        connectTimeout = 15_000
                        readTimeout = 30_000
                        setRequestProperty("User-Agent", "Lunara-Android/${BuildConfig.VERSION_NAME}")
                    }
                    val status = c.responseCode
                    if (status in 301..308) {
                        val next = c.getHeaderField("Location")
                        c.disconnect()
                        require(!next.isNullOrBlank() && redirects < 5) { "Too many redirects while downloading update." }
                        currentUrl = next
                        redirects++
                        continue
                    }
                    conn = c
                    if (status !in 200..299) {
                        throw IllegalStateException("Download failed (HTTP $status).")
                    }
                    val totalBytes = c.contentLengthLong.takeIf { it > 0L } ?: info.apkSizeBytes
                    c.inputStream.use { input ->
                        tempFile.outputStream().use { output ->
                            val buffer = ByteArray(16 * 1024)
                            var downloaded = 0L
                            var lastReported = -1
                            while (true) {
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                downloaded += read
                                if (totalBytes > 0L) {
                                    val pct = ((downloaded * 100) / totalBytes).toInt().coerceIn(0, 100)
                                    if (pct != lastReported) {
                                        lastReported = pct
                                        onProgress(pct / 100f)
                                    }
                                }
                            }
                            output.flush()
                        }
                    }
                    break
                }
            } finally {
                conn?.disconnect()
            }

            if (targetFile.exists()) targetFile.delete()
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }
            onProgress(1f)
            targetFile
        }
    }

    fun installApk(context: Context, apkFile: File): InstallLaunchResult {
        if (!apkFile.exists()) return InstallLaunchResult.FAILED
        if (!context.packageManager.canRequestPackageInstalls()) {
            val settingsIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return runCatching {
                context.startActivity(settingsIntent)
                InstallLaunchResult.NEEDS_INSTALL_PERMISSION
            }.getOrDefault(InstallLaunchResult.FAILED)
        }

        val apkUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(installIntent)
            InstallLaunchResult.LAUNCHED_INSTALLER
        }.getOrDefault(InstallLaunchResult.FAILED)
    }
}

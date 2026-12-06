package com.pacesprint.run.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.pacesprint.run.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class ReleaseInfo(
    val versionName: String,
    val releaseNotes: String,
    val apkDownloadUrl: String,
    val htmlUrl: String
)

sealed class UpdateCheckResult {
    data class UpdateAvailable(val release: ReleaseInfo) : UpdateCheckResult()
    data class UpToDate(val currentVersion: String) : UpdateCheckResult()
    data class Error(val message: String) : UpdateCheckResult()
}

object AppUpdater {

    suspend fun checkLatestRelease(repoSlug: String): UpdateCheckResult = withContext(Dispatchers.IO) {
        val cleaned = repoSlug.trim().removePrefix("https://github.com/").trim('/')
        if (!cleaned.contains("/")) {
            return@withContext UpdateCheckResult.Error("仓库格式应为 用户名/仓库名（例如 maybejasi/pacesprint-android）")
        }

        return@withContext runCatching {
            val apiUrl = "https://api.github.com/repos/$cleaned/releases/latest"
            val conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "PaceSprintAndroid/${BuildConfig.VERSION_NAME}")
            }
            try {
                val code = conn.responseCode
                if (code == 404) {
                    return@runCatching UpdateCheckResult.UpToDate(BuildConfig.VERSION_NAME)
                }
                if (code !in 200..299) {
                    return@runCatching UpdateCheckResult.Error("检查更新失败（HTTP $code）")
                }
                val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val json = JSONObject(body)
                val remoteVersion = json.optString("tag_name", "").removePrefix("v").trim()
                val notes = json.optString("body", "").ifBlank { "包含体验优化与新功能更新。" }
                val htmlUrl = json.optString("html_url", "")
                val assets = json.optJSONArray("assets")

                var apkUrl = ""
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.getJSONObject(i)
                        val name = asset.optString("name", "")
                        if (name.endsWith(".apk", ignoreCase = true)) {
                            apkUrl = asset.optString("browser_download_url", "")
                            break
                        }
                    }
                }

                if (remoteVersion.isBlank() || apkUrl.isBlank()) {
                    return@runCatching UpdateCheckResult.UpToDate(BuildConfig.VERSION_NAME)
                }

                if (isNewerVersion(remoteVersion, BuildConfig.VERSION_NAME)) {
                    UpdateCheckResult.UpdateAvailable(
                        ReleaseInfo(
                            versionName = remoteVersion,
                            releaseNotes = notes,
                            apkDownloadUrl = apkUrl,
                            htmlUrl = htmlUrl
                        )
                    )
                } else {
                    UpdateCheckResult.UpToDate(BuildConfig.VERSION_NAME)
                }
            } finally {
                conn.disconnect()
            }
        }.getOrElse { ex ->
            UpdateCheckResult.Error("无法连接 GitHub 检查更新：${ex.localizedMessage ?: "请检查网络"}")
        }
    }

    suspend fun downloadApk(
        context: Context,
        apkUrl: String,
        onProgress: (Float) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            val outFile = File(updatesDir, "pacesprint-update.apk")
            if (outFile.exists()) outFile.delete()

            var currentUrl = apkUrl
            var conn: HttpURLConnection? = null
            repeat(5) {
                val c = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 15_000
                    readTimeout = 30_000
                    instanceFollowRedirects = false
                    setRequestProperty("User-Agent", "PaceSprintAndroid/${BuildConfig.VERSION_NAME}")
                }
                val code = c.responseCode
                if (code in 300..399) {
                    val loc = c.getHeaderField("Location") ?: throw IllegalStateException("下载重定向失败")
                    c.disconnect()
                    currentUrl = URL(URL(currentUrl), loc).toString()
                } else if (code in 200..299) {
                    conn = c
                    return@repeat
                } else {
                    c.disconnect()
                    throw IllegalStateException("APK 下载失败（HTTP $code）")
                }
            }

            val activeConn = conn ?: throw IllegalStateException("APK 下载重定向次数过多")
            try {
                val totalBytes = activeConn.contentLengthLong
                activeConn.inputStream.use { input ->
                    FileOutputStream(outFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        var downloaded = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (totalBytes > 0L) {
                                onProgress((downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f))
                            }
                        }
                    }
                }
                onProgress(1f)
            } finally {
                activeConn.disconnect()
            }
            outFile
        }
    }

    fun launchApkInstall(context: Context, apkFile: File): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            val settingsIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(settingsIntent)
            return false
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
        context.startActivity(installIntent)
        return true
    }

    private fun isNewerVersion(remote: String, local: String): Boolean {
        val rParts = remote.split(".").map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val lParts = local.split(".").map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val maxLen = maxOf(rParts.size, lParts.size)
        for (i in 0 until maxLen) {
            val rv = rParts.getOrElse(i) { 0 }
            val lv = lParts.getOrElse(i) { 0 }
            if (rv != lv) return rv > lv
        }
        return false
    }
}

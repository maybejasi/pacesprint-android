package com.pacesprint.run.data

import com.pacesprint.run.model.TrainingPlan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

sealed class CloudSyncResult {
    data class Success(val plan: TrainingPlan, val sourceFormat: String) : CloudSyncResult()
    data class Error(val message: String) : CloudSyncResult()
}

/**
 * 云端计划同步客户端：
 * - 自动将 Google Drive 分享链接转换为直链下载（无需登录谷歌账号）
 * - 同时支持 GitHub Raw、Gitee Raw 或任意 HTTPS 直链
 * - 拉取后复用 AiPlanParser，兼容标准 JSON 与 Markdown 表格
 */
object CloudSyncClient {

    fun normalizeDownloadUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) return ""

        // 匹配 https://drive.google.com/file/d/<FILE_ID>/view...
        val driveFileRegex = Regex("drive\\.google\\.com/file/d/([a-zA-Z0-9_-]+)")
        driveFileRegex.find(trimmed)?.groupValues?.getOrNull(1)?.let { fileId ->
            return "https://drive.google.com/uc?export=download&id=$fileId"
        }

        // 匹配 https://drive.google.com/open?id=<FILE_ID>
        val driveOpenRegex = Regex("drive\\.google\\.com/open\\?id=([a-zA-Z0-9_-]+)")
        driveOpenRegex.find(trimmed)?.groupValues?.getOrNull(1)?.let { fileId ->
            return "https://drive.google.com/uc?export=download&id=$fileId"
        }

        return trimmed
    }

    suspend fun fetchPlan(rawUrl: String): CloudSyncResult = withContext(Dispatchers.IO) {
        val targetUrl = normalizeDownloadUrl(rawUrl)
        if (targetUrl.isBlank()) {
            return@withContext CloudSyncResult.Error("请先填写云端同步链接")
        }

        return@withContext runCatching {
            val content = downloadTextFollowingRedirects(targetUrl)
            if (content.trimStart().startsWith("<!DOCTYPE html", ignoreCase = true) ||
                content.trimStart().startsWith("<html", ignoreCase = true)
            ) {
                return@runCatching CloudSyncResult.Error(
                    "链接返回了网页而非计划内容，请确认 Google Drive 文件已开启「知道链接的人可查看」权限。"
                )
            }
            when (val parsed = AiPlanParser.parse(content)) {
                is ParseResult.Success -> CloudSyncResult.Success(parsed.plan, parsed.sourceFormat)
                is ParseResult.Failure -> CloudSyncResult.Error(parsed.reason)
            }
        }.getOrElse { ex ->
            CloudSyncResult.Error("网络拉取失败：${ex.localizedMessage ?: "请检查网络或代理设置"}")
        }
    }

    private fun downloadTextFollowingRedirects(startUrl: String, maxRedirects: Int = 5): String {
        var currentUrl = startUrl
        repeat(maxRedirects) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 12_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "PaceSprintAndroid/1.0")
                setRequestProperty("Cache-Control", "no-cache")
            }
            try {
                val code = conn.responseCode
                if (code in 300..399) {
                    val location = conn.getHeaderField("Location")
                        ?: throw IllegalStateException("重定向缺少目标地址")
                    currentUrl = URL(URL(currentUrl), location).toString()
                } else if (code in 200..299) {
                    return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                } else {
                    throw IllegalStateException("HTTP 状态码 $code")
                }
            } finally {
                conn.disconnect()
            }
        }
        throw IllegalStateException("重定向次数过多")
    }
}

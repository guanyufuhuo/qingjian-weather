package com.qingjian.weather.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max

/** GitHub Releases API 返回的最新版本信息 */
data class GithubRelease(
    @SerializedName("tag_name") val tagName: String = "",
    @SerializedName("name") val name: String = "",
    @SerializedName("body") val body: String = "",
    @SerializedName("prerelease") val prerelease: Boolean = false,
    @SerializedName("assets") val assets: List<GithubAsset> = emptyList(),
)

data class GithubAsset(
    @SerializedName("name") val name: String = "",
    @SerializedName("size") val size: Long = 0,
    @SerializedName("browser_download_url") val browserDownloadUrl: String = "",
)

/** 可安装的新版本，downloadUrl 为空表示已安装的就是最新版本 */
data class UpdateInfo(
    val version: String,
    val assetName: String,
    val sizeBytes: Long,
    val downloadUrl: String,
    val notes: String,
)

/**
 * 从 GitHub 检查晴见天气最新版本、下载 APK 并发起系统安装。
 * 仅读取公开的 releases/latest 接口，不包含任何 Token 或隐私数据。
 */
object AppUpdater {
    private const val LATEST_RELEASE_URL =
        "https://api.github.com/repos/guanyufuhuo/qingjian-weather/releases/latest"
    private const val PROVIDER_SUFFIX = ".fileprovider"
    private val client = OkHttpClient()
    private val gson = Gson()

    fun currentVersion(context: Context): String = runCatching {
        @Suppress("DEPRECATION")
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.0.0"
    }.getOrDefault("1.0.0")

    /** 解析 v1.0.1 / 1.0 / 1.0.1-beta 等版本号中的数字段 */
    fun parseVersion(raw: String): List<Int> = raw.trim()
        .trimStart('v', 'V')
        .split('.', '-', '+', '_')
        .mapNotNull { it.takeWhile(Char::isDigit).toIntOrNull() }

    /** 比较语义化版本号：latest 严格大于 current 时返回 true */
    fun isNewer(latest: String, current: String): Boolean {
        val a = parseVersion(latest)
        val b = parseVersion(current)
        if (a.isEmpty() || b.isEmpty()) return false
        for (i in 0 until max(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    /** 解析 GitHub releases/latest JSON；返回 null 表示当前已是最新版本 */
    fun parseRelease(json: String, currentVersion: String): UpdateInfo? {
        val release = gson.fromJson(json, GithubRelease::class.java) ?: return null
        val version = release.tagName.ifBlank { release.name }
        if (version.isBlank() || !isNewer(version, currentVersion)) return null
        val asset = release.assets.firstOrNull {
            it.name.endsWith(".apk", ignoreCase = true) && it.browserDownloadUrl.isNotBlank()
        } ?: throw IllegalStateException("最新版本尚未附带 APK 安装包")
        return UpdateInfo(
            version = version.trimStart('v', 'V'),
            assetName = asset.name,
            sizeBytes = asset.size,
            downloadUrl = asset.browserDownloadUrl,
            notes = release.body.ifBlank { "修复与体验优化，建议更新。" },
        )
    }

    /** 请求 GitHub 最新正式版信息 */
    fun check(context: Context): UpdateInfo? {
        val request = Request.Builder()
            .url(LATEST_RELEASE_URL)
            .header("User-Agent", "QingJianWeather/${currentVersion(context)}")
            .header("Accept", "application/vnd.github+json")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("GitHub 检查更新失败（HTTP ${response.code}）")
            }
            val json = response.body?.string().orEmpty()
            return parseRelease(json, currentVersion(context))
        }
    }

    /** 下载 APK 到应用私有目录，返回本地文件；已完整下载过则直接复用 */
    fun download(context: Context, info: UpdateInfo, onProgress: (Int) -> Unit): File {
        val dir = File(context.getExternalFilesDir("updates"), "apk").apply { mkdirs() }
        val target = File(dir, "qingjian-weather-${sanitize(info.version)}.apk")
        if (target.exists() && target.length() > 1024 * 1024 &&
            (info.sizeBytes <= 0 || target.length() == info.sizeBytes)
        ) {
            onProgress(100)
            return target
        }
        val tmp = File(dir, "download.tmp")
        val request = Request.Builder()
            .url(info.downloadUrl)
            .header("User-Agent", "QingJianWeather/${currentVersion(context)}")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("下载安装包失败（HTTP ${response.code}）")
            }
            val body = response.body ?: throw IllegalStateException("下载内容为空")
            val total = body.contentLength()
            var read = 0L
            var lastPercent = -1
            FileOutputStream(tmp).use { out ->
                body.byteStream().use { input ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                        read += n
                        if (total > 0) {
                            val p = (read * 100 / total).toInt().coerceIn(0, 100)
                            if (p != lastPercent) {
                                lastPercent = p
                                onProgress(p)
                            }
                        }
                    }
                }
            }
        }
        if (tmp.length() < 1024 * 1024) throw IllegalStateException("安装包不完整，请重新下载")
        if (target.exists()) target.delete()
        if (!tmp.renameTo(target)) throw IllegalStateException("保存安装包失败")
        onProgress(100)
        return target
    }

    /** Android 8+ 安装未知来源应用需用户授权 */
    fun canInstall(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    fun installPermissionIntent(context: Context): Intent = Intent(
        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
        Uri.parse("package:${context.packageName}"),
    )

    fun openInstallPermissionSettings(context: Context) {
        context.startActivity(installPermissionIntent(context).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** 通过 FileProvider 调起系统安装器（最后一跳需用户确认，Android 不允许静默安装） */
    fun install(context: Context, apk: File) {
        val uri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}$PROVIDER_SUFFIX",
            apk,
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun formatSize(bytes: Long): String = when {
        bytes <= 0 -> "约 18 MB"
        bytes < 1024 * 1024 -> "${max(1, bytes / 1024)} KB"
        else -> String.format("%.1f MB", bytes / 1024.0 / 1024.0)
    }

    private fun sanitize(version: String): String =
        version.filter { it.isLetterOrDigit() || it == '.' || it == '-' }.ifBlank { "latest" }
}

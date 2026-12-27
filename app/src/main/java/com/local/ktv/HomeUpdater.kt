package com.local.ktv

import android.content.Context
import android.content.pm.PackageManager
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection

/** The home package never consumes upstream APKs or the upstream hot-update feed. */
internal object HomeUpdater {
    private const val REPO = "himushroom/maidong-ktv"
    private const val API = "https://api.github.com/repos/$REPO/releases/latest"
    private const val LIMIT = 128L * 1024 * 1024
    private val tagPattern = Regex("v?[0-9]{1,6}[.][0-9]{1,6}[.][0-9]{1,6}")
    data class Release(val version: String, val url: String, val size: Long, val digest: String?, val notes: String)
    data class Ready(val version: String, val apk: File, val notes: String)

    internal fun parse(json: String, current: String): Release? {
        val root = JSONObject(json)
        if (root.optBoolean("draft") || root.optBoolean("prerelease")) return null
        val tag = root.getString("tag_name")
        if (!tagPattern.matches(tag)) return null
        val version = tag.removePrefix("v")
        if (AppUpdateManager.compareVersions(version, current) <= 0) return null
        val assets = root.getJSONArray("assets")
        for (i in 0 until assets.length()) {
            val asset = assets.getJSONObject(i)
            val name = asset.optString("name")
            if (name != "maidong-ktv-home.apk" && name != "maidong-ktv-home-$version.apk") continue
            val url = "https://github.com/$REPO/releases/download/$tag/$name"
            require(asset.getString("browser_download_url") == url) { "更新来源与家庭版仓库不符" }
            val size = asset.getLong("size")
            require(size in 1_000_000L..LIMIT) { "安装包大小异常" }
            val hash = if (asset.isNull("digest")) null else asset.getString("digest").also {
                require(it.matches(Regex("sha256:[0-9a-f]{64}"))) { "安装包摘要格式错误" }
            }
            return Release(version, url, size, hash, root.optString("body").take(220).trim())
        }
        error("新版尚未附带家庭版电视安装包")
    }

    private fun <T> request(url: String, read: (Int, HttpsURLConnection) -> T): T {
        val connection = URL(url).openConnection() as HttpsURLConnection
        try {
            connection.connectTimeout = 10000
            connection.readTimeout = 30000
            connection.useCaches = false
            connection.setRequestProperty("User-Agent", "MaidongHome/" + BuildConfig.VERSION_NAME)
            connection.setRequestProperty("Accept", if (url == API) "application/vnd.github+json" else "application/octet-stream")
            val status = connection.responseCode
            require(connection.url.protocol == "https") { "更新连接必须使用 HTTPS" }
            if (status != 200 && !(status == 404 && url == API)) error("GitHub 更新请求失败（$status）")
            return read(status, connection)
        } finally {
            connection.disconnect()
        }
    }

    internal fun save(input: InputStream, file: File, release: Release) {
        val hash = MessageDigest.getInstance("SHA-256")
        file.outputStream().use { output ->
            val buffer = ByteArray(65536)
            var total = 0L
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                total += n
                require(total <= release.size) { "安装包超出预期大小" }
                output.write(buffer, 0, n)
                hash.update(buffer, 0, n)
            }
            require(total == release.size) { "安装包下载不完整" }
            if (release.digest != null) {
                val actual = hash.digest().joinToString("") { "%02x".format(it) }
                require("sha256:$actual" == release.digest) { "安装包摘要校验失败" }
            }
        }
    }

    @Suppress("DEPRECATION") // GET_SIGNATURES works on the older TV ROMs we support.
    internal fun verify(context: Context, file: File, expected: String? = null): String {
        val pm = context.packageManager
        val installed = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
        val apk = pm.getPackageArchiveInfo(file.absolutePath, PackageManager.GET_SIGNATURES)
            ?: error("无法验证安装包，请重新检查更新")
        require(apk.packageName == installed.packageName) { "安装包与家庭版不匹配" }
        val signatures = installed.signatures
        require(!signatures.isNullOrEmpty() && signatures.toSet() == apk.signatures?.toSet()) { "安装包签名与当前版本不同" }
        val version = checkNotNull(apk.versionName)
        require(apk.versionCode > installed.versionCode && (expected == null || expected == version) &&
            AppUpdateManager.compareVersions(version, BuildConfig.VERSION_NAME) > 0) { "安装包版本不匹配" }
        return version
    }

    /** Internal cache only. Serialize checks even across activity recreation. */
    @Synchronized fun prepare(context: Context): Ready? {
        val dir = File(context.cacheDir, "updates")
        check(dir.isDirectory || dir.mkdirs()) { "无法创建更新目录" }
        val target = File(dir, "home.apk")
        val cached = if (target.isFile) runCatching { verify(context, target) }.getOrNull() else null
        if (cached == null) target.delete()
        val release = try {
            request(API) { status, connection ->
                if (status == 404) null else connection.inputStream.bufferedReader().use {
                    parse(it.readText(), BuildConfig.VERSION_NAME)
                }
            }
        } catch (e: Exception) {
            if (cached != null) return Ready(cached, target, "")
            throw e
        } ?: return null
        if (cached != release.version) {
            val part = File(dir, "pending.apk")
            try {
                request(release.url) { _, connection ->
                    connection.inputStream.use { save(it, part, release) }
                }
                verify(context, part, release.version)
                check(part.renameTo(target)) { "无法保存更新，请检查电视存储空间" }
            } finally {
                part.delete()
            }
        }
        return Ready(release.version, target, release.notes)
    }
}

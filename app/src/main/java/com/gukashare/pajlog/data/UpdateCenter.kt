package com.gukashare.pajlog.data

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import com.gukashare.pajlog.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

data class UpdateInfo(
    val version: String,
    val tag: String,
    val notes: String,
    val apkUrl: String,
    val pageUrl: String,
    val sizeBytes: Long,
)

data class UpdateState(
    val checking: Boolean = false,
    val downloading: Boolean = false,
    val progress: Float = 0f,
    val info: UpdateInfo? = null,
    /** 已下载 APK 的绝对路径（cacheDir/updates/...） */
    val downloadedFile: String? = null,
    val error: String? = null,
    val message: String? = null,
    val dialogVisible: Boolean = false,
)

/**
 * 应用内更新：检查 GitHub latest release → 下载 APK（直连或 gh-proxy）→ FileProvider 交给系统安装器。
 *
 * 仅用户打开「启动时检查更新」或点击「检查更新」时访问 GitHub；不上传任何本机数据。
 * 下载的 APK 放在 cacheDir/updates/，属于缓存，可在设置里清理。
 */
object UpdateCenter {
    const val REPO = "GukashaRe/paj-match-report-Android"
    const val REPO_URL = "https://github.com/$REPO"
    const val RELEASES_URL = "$REPO_URL/releases"
    const val GH_PROXY_PREFIX = "https://gh-proxy.com/"
    private const val API_URL = "https://api.github.com/repos/$REPO/releases/latest"

    private lateinit var appContext: Context
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var startupChecked = false

    private val client: OkHttpClient = NetworkClient.client.newBuilder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .callTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    var state by mutableStateOf(UpdateState())
        private set

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    /** 启动时调用一次（每个进程）；受设置里的开关控制。 */
    fun checkOnStart() {
        if (startupChecked) return
        startupChecked = true
        if (!AppSettingsStore.state.autoCheckUpdates) return
        if (state.checking || state.downloading) return
        check(silent = true)
    }

    fun check(silent: Boolean) {
        if (!::appContext.isInitialized) return
        if (state.checking || state.downloading) return
        val proxy = AppSettingsStore.state.updateProxy
        state = state.copy(
            checking = true, error = null, message = null, progress = 0f,
            info = null, downloadedFile = null, dialogVisible = false,
        )
        scope.launch {
            try {
                val info = withContext(Dispatchers.IO) { fetchLatest(proxy) }
                val current = BuildConfig.VERSION_NAME
                if (VersionCompare.isNewer(info.version, current)) {
                    state = state.copy(checking = false, info = info, dialogVisible = true)
                } else if (!silent) {
                    state = state.copy(
                        checking = false, info = null,
                        message = "已是最新版本 v$current（最新发布 ${info.tag}）",
                        dialogVisible = true,
                    )
                } else {
                    state = state.copy(checking = false)
                }
            } catch (t: Throwable) {
                val msg = friendlyError(t)
                state = state.copy(
                    checking = false,
                    error = msg,
                    dialogVisible = !silent,
                )
            }
        }
    }

    fun downloadUpdate() {
        val info = state.info ?: return
        if (state.downloading || state.checking) return
        val proxy = AppSettingsStore.state.updateProxy
        state = state.copy(
            downloading = true, progress = 0f, error = null,
            message = null, dialogVisible = true,
        )
        scope.launch {
            try {
                val file = withContext(Dispatchers.IO) {
                    downloadApk(info, proxy) { p ->
                        // 回调在 IO 线程，回到 Main 才写 Compose state；按 1% 节流
                        scope.launch {
                            val rounded = (p * 100).toInt() / 100f
                            if (state.downloading && rounded != state.progress) {
                                state = state.copy(progress = rounded)
                            }
                        }
                    }
                }
                state = state.copy(
                    downloading = false, progress = 1f,
                    downloadedFile = file.absolutePath, error = null, dialogVisible = true,
                )
            } catch (t: Throwable) {
                state = state.copy(
                    downloading = false, progress = 0f,
                    error = "下载失败：${friendlyError(t)}",
                    dialogVisible = true,
                )
            }
        }
    }

    /** 调起系统安装器；若尚未授予「安装未知应用」权限则先跳转系统设置。 */
    fun installDownloaded(context: Context) {
        val file = state.downloadedFile?.let { File(it) } ?: return
        if (!file.exists()) {
            state = state.copy(error = "更新安装包不存在（可能已被清理），请重新下载", downloadedFile = null, dialogVisible = true)
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            Toast.makeText(context, "请允许本应用安装未知来源应用，然后返回再点「安装更新」", Toast.LENGTH_LONG).show()
            try {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            } catch (_: Throwable) {
                Toast.makeText(context, "无法打开安装权限设置，请到系统设置手动允许", Toast.LENGTH_LONG).show()
            }
            return
        }
        try {
            val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                clipData = ClipData.newUri(context.contentResolver, "pajlog_update", uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (t: Throwable) {
            state = state.copy(error = "无法打开系统安装器：${t.message ?: "未知错误"}", dialogVisible = true)
        }
    }

    fun openReleasePage(context: Context, url: String = state.info?.pageUrl ?: RELEASES_URL) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    fun showDialog() {
        if (state.info != null || state.error != null || state.downloadedFile != null || state.downloading || state.message != null) {
            state = state.copy(dialogVisible = true)
        }
    }

    fun dismissDialog() {
        state = state.copy(dialogVisible = false)
    }

    /** 清理缓存时调用：磁盘上的更新包一起被删了，清掉对应状态。 */
    fun onCacheCleared() {
        state = state.copy(
            downloadedFile = null, downloading = false, progress = 0f,
            error = null, message = null, dialogVisible = false,
        )
    }

    private fun proxyUrl(url: String, proxy: UpdateProxy): String =
        if (proxy == UpdateProxy.GH_PROXY) GH_PROXY_PREFIX + url else url

    private fun fetchLatest(proxy: UpdateProxy): UpdateInfo {
        val request = Request.Builder()
            .url(proxyUrl(API_URL, proxy))
            .header("User-Agent", "paj-log-android/${BuildConfig.VERSION_NAME}")
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .build()
        val text = client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("GitHub Releases 返回 HTTP ${response.code}")
            response.body?.string() ?: throw IOException("GitHub Releases 空响应")
        }
        val root = JSONObject(text)
        val tag = root.optString("tag_name", "").trim()
        if (tag.isEmpty()) throw IOException("Release 缺少 tag_name")
        val version = tag.removePrefix("v").removePrefix("V")
        var apkUrl = ""
        var size = 0L
        val assets = root.optJSONArray("assets")
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val a = assets.optJSONObject(i) ?: continue
                val name = a.optString("name", "")
                if (name.endsWith(".apk", ignoreCase = true)) {
                    apkUrl = a.optString("browser_download_url", "")
                    size = a.optLong("size", 0L)
                    break
                }
            }
        }
        if (apkUrl.isBlank()) {
            apkUrl = "https://github.com/$REPO/releases/download/$tag/paj-log-android-$version.apk"
        }
        val pageUrl = root.optString("html_url", "https://github.com/$REPO/releases/tag/$tag")
        return UpdateInfo(
            version = version,
            tag = tag,
            notes = root.optString("body", "").trim(),
            apkUrl = apkUrl,
            pageUrl = pageUrl,
            sizeBytes = size,
        )
    }

    private fun downloadApk(info: UpdateInfo, proxy: UpdateProxy, onProgress: (Float) -> Unit): File {
        val dir = File(appContext.cacheDir, "updates").apply { mkdirs() }
        val target = File(dir, "paj-log-android-${info.version}.apk")
        val tmp = File(dir, target.name + ".part")
        if (tmp.exists()) tmp.delete()

        val request = Request.Builder()
            .url(proxyUrl(info.apkUrl, proxy))
            .header("User-Agent", "paj-log-android/${BuildConfig.VERSION_NAME}")
            .build()
        var total = info.sizeBytes
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("下载返回 HTTP ${response.code}")
            val body = response.body ?: throw IOException("下载响应为空")
            val contentLength = body.contentLength()
            if (contentLength > 0) total = contentLength
            var downloaded = 0L
            body.byteStream().use { input ->
                FileOutputStream(tmp).use { out ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        downloaded += n
                        if (total > 0) {
                            val p = (downloaded.toDouble() / total.toDouble()).toFloat().coerceIn(0f, 1f)
                            onProgress(p)
                        }
                    }
                    out.flush()
                }
            }
            if (downloaded <= 0L) throw IOException("下载到 0 字节")
            if (total > 0 && downloaded != total) throw IOException("下载不完整：$downloaded / $total 字节")
        }

        // 如果同目录能取到 SHA256SUMS.txt，则顺手校验（校验文件取不到时不阻塞更新）。
        verifyChecksumIfAvailable(info, proxy, tmp, target.name)

        if (target.exists()) target.delete()
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
        return target
    }

    private fun verifyChecksumIfAvailable(info: UpdateInfo, proxy: UpdateProxy, file: File, fileName: String) {
        val sumsUrl = info.apkUrl.substringBeforeLast('/') + "/SHA256SUMS.txt"
        val text = try {
            val req = Request.Builder().url(proxyUrl(sumsUrl, proxy))
                .header("User-Agent", "paj-log-android/${BuildConfig.VERSION_NAME}").build()
            client.newCall(req).execute().use { r -> if (r.isSuccessful) r.body?.string() else null }
        } catch (_: Throwable) {
            null
        } ?: return
        val expected = text.lineSequence().mapNotNull { line ->
            val t = line.trim().split(Regex("\\s+"), limit = 2)
            if (t.size == 2 && t[1].removePrefix("*").equals(fileName, ignoreCase = true)) t[0].lowercase() else null
        }.firstOrNull() ?: return
        val actual = sha256(file)
        if (!actual.equals(expected, ignoreCase = true)) {
            file.delete()
            throw IOException("SHA-256 校验失败，已删除下载文件；请重试或切换下载通道")
        }
    }

    private fun sha256(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private fun friendlyError(t: Throwable): String {
        var e: Throwable? = t
        while (e != null) {
            when (e) {
                is UnknownHostException -> return "无法连接服务器（当前网络可能无法直连 GitHub，可在设置里切换 gh-proxy）"
                is SocketTimeoutException -> return "连接超时，请稍后重试或切换 gh-proxy"
            }
            e = e.cause
        }
        return t.message?.takeIf { it.isNotBlank() } ?: "网络错误，请稍后重试"
    }
}

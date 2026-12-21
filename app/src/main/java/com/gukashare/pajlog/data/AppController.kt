package com.gukashare.pajlog.data

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.gukashare.pajlog.IPajLogService
import com.gukashare.pajlog.parse.DayStat
import com.gukashare.pajlog.parse.LogScanner
import com.gukashare.pajlog.parse.Match
import com.gukashare.pajlog.parse.Summary
import com.gukashare.pajlog.parse.dailyStats
import com.gukashare.pajlog.parse.fmtBytes
import com.gukashare.pajlog.parse.mergeMatches
import com.gukashare.pajlog.parse.summarize
import com.gukashare.pajlog.shell.PajLogService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import java.io.ByteArrayOutputStream

enum class ShizukuState { NOT_RUNNING, NEED_PERMISSION, READY }

data class LogFileInfo(val name: String, val path: String, val size: Long, val mtime: Long, val dir: String)

data class ReportData(
    val matches: List<Match>,
    val summary: Summary,
    val days: List<DayStat>,
    val myGuid: String,
    val files: List<String>,
    val problems: List<String>,
)

/**
 * 应用状态控制器（只用 Compose 的 mutableStateOf，不引 ViewModel 依赖）。
 *
 * Shizuku 交互分两步：
 *   1. 权限：Shizuku.pingBinder() / checkSelfPermission() / requestPermission()
 *   2. 读取：通过 bindUserService 连接到运行在 shell 身份下的 PajLogService，
 *      只调用 listDir / readChunk 两个只读方法。
 */
class AppController(private val app: Application) {

    var shizukuState by mutableStateOf(ShizukuState.NOT_RUNNING)
        private set
    var shizukuInstalled by mutableStateOf(false)
        private set
    var serviceReady by mutableStateOf(false)
        private set
    var files by mutableStateOf<List<LogFileInfo>>(emptyList())
        private set
    var selected by mutableStateOf<Set<String>>(emptySet())
        private set
    var scanning by mutableStateOf(false)
        private set
    var parsing by mutableStateOf(false)
        private set
    var progress by mutableStateOf("")
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var report by mutableStateOf<ReportData?>(null)
        private set
    var currentDir by mutableStateOf("")
        private set
    /** 由 PackageManager 检测到的平安京安装（应用名 + 包名） */
    var gameApps by mutableStateOf<List<GameApp>>(emptyList())
        private set
    /** 多渠道共存时用户选中的渠道包名；null = 自动（所有已检测到的渠道） */
    var selectedChannel by mutableStateOf<String?>(null)
        private set

    private val main = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var service: IPajLogService? = null
    private var bound = false

    private val binderReceived = Shizuku.OnBinderReceivedListener { main.post { refreshStatus() } }
    private val binderDead = Shizuku.OnBinderDeadListener {
        main.post {
            service = null
            bound = false
            serviceReady = false
            shizukuState = ShizukuState.NOT_RUNNING
            files = emptyList()
        }
    }
    private val permissionResult =
        Shizuku.OnRequestPermissionResultListener { _, _ -> main.post { refreshStatus() } }

    private val serviceArgs = Shizuku.UserServiceArgs(
        ComponentName(app.packageName, PajLogService::class.java.name)
    ).daemon(false).processNameSuffix("log").debuggable(false).version(3)

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            service = IPajLogService.Stub.asInterface(binder)
            serviceReady = true
            error = null
            refreshFiles()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            service = null
            serviceReady = false
            bound = false
        }
    }

    fun attach() {
        shizukuInstalled = try {
            app.packageManager.getPackageInfo("moe.shizuku.privileged.api", 0)
            true
        } catch (_: Throwable) {
            false
        }
        gameApps = GameApps.detect(app)
        // 恢复用户上次选定（或默认自动）的渠道；如果该渠道已卸载则回到自动
        selectedChannel = GameApps.activePackage(app)?.takeIf { pkg ->
            gameApps.any { it.packageName == pkg }
        }
        try {
            Shizuku.addBinderReceivedListenerSticky(binderReceived)
            Shizuku.addBinderDeadListener(binderDead)
            Shizuku.addRequestPermissionResultListener(permissionResult)
        } catch (t: Throwable) {
            error = "Shizuku 初始化失败：${t.message}"
        }
        refreshStatus()
    }

    fun detach() {
        try {
            Shizuku.removeBinderReceivedListener(binderReceived)
            Shizuku.removeBinderDeadListener(binderDead)
            Shizuku.removeRequestPermissionResultListener(permissionResult)
        } catch (_: Throwable) {
        }
        try {
            if (bound || service != null) Shizuku.unbindUserService(serviceArgs, connection, true)
        } catch (_: Throwable) {
        }
        service = null
        serviceReady = false
        bound = false
    }

    /** 检查 Shizuku 是否在运行、是否已授权；已授权则绑定只读服务。 */
    fun refreshStatus() {
        val alive = try {
            Shizuku.pingBinder()
        } catch (_: Throwable) {
            false
        }
        if (!alive) {
            shizukuState = ShizukuState.NOT_RUNNING
            serviceReady = false
            return
        }
        val granted = try {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        } catch (_: Throwable) {
            false
        }
        if (!granted) {
            shizukuState = ShizukuState.NEED_PERMISSION
            return
        }
        shizukuState = ShizukuState.READY
        bindService()
    }

    fun requestPermission() {
        try {
            Shizuku.requestPermission(REQUEST_CODE)
        } catch (t: Throwable) {
            error = "请求 Shizuku 权限失败：${t.message}"
        }
    }

    private fun bindService() {
        if (service != null || bound) {
            if (service != null) refreshFiles()
            return
        }
        try {
            Shizuku.bindUserService(serviceArgs, connection)
            bound = true
        } catch (t: Throwable) {
            error = "绑定读取服务失败：${t.message}"
        }
    }

    fun openShizuku(): Boolean {
        val intent: Intent = app.packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")
            ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        app.startActivity(intent)
        return true
    }

    /**
     * 候选根目录：应用列表里探测到的平安京渠道（按应用名/包名）＋ 历史硬编码渠道兜底。
     * 真正含日志的子目录由 Shizuku 服务递归查找（findLogDirs），不再假设固定相对路径。
     */
    private suspend fun candidateDirs(svc: IPajLogService): List<String> {
        val out = ArrayList<String>()
        for (root in GameApps.roots(app, selectedChannel)) {
            val found = try {
                svc.findLogDirs(root)
            } catch (_: Throwable) {
                continue
            }
            for (d in found) if (!out.contains(d)) out.add(d)
        }
        return out
    }

    /** 列出日志文件；dir 为空时扫描全部候选目录。 */
    fun refreshFiles(dir: String? = null) {
        val svc = service ?: return
        scope.launch {
            scanning = true
            try {
                val dirs = if (!dir.isNullOrBlank()) listOf(dir.trim()) else withContext(Dispatchers.IO) { candidateDirs(svc) }
                val found = withContext(Dispatchers.IO) {
                    val list = ArrayList<LogFileInfo>()
                    for (d in dirs) {
                        val entries = try {
                            svc.listDir(d)
                        } catch (_: Throwable) {
                            continue
                        }
                        if (entries.isEmpty() || entries[0].startsWith("!ERR")) continue
                        for (e in entries) {
                            val p = e.split("|")
                            if (p.size < 4) continue
                            if (p[0] == "F" && p[1].startsWith("log", ignoreCase = true) &&
                                p[1].endsWith(".txt", ignoreCase = true)
                            ) {
                                list.add(
                                    LogFileInfo(
                                        name = p[1],
                                        path = "$d/${p[1]}",
                                        size = p[2].toLongOrNull() ?: 0L,
                                        mtime = p[3].toLongOrNull() ?: 0L,
                                        dir = d,
                                    )
                                )
                            }
                        }
                    }
                    list.sortedWith(compareBy<LogFileInfo> { it.name })
                }
                files = found
                selected = found.map { it.path }.toSet()
                currentDir = if (!dir.isNullOrBlank()) dir.trim() else found.firstOrNull()?.dir ?: ""
                error = if (found.isEmpty()) "没有找到日志文件（确认游戏日志目录，或填写自定义目录）" else null
            } catch (t: Throwable) {
                error = "列出日志失败：${t.message}"
            } finally {
                scanning = false
            }
        }
    }

    /**
     * 多渠道共存时选择要读取的渠道（包名）；null = 自动（所有已检测到的渠道）。
     * 选择会写入 SharedPreferences（悬浮窗也会跟随），并立即重新列出日志。
     */
    fun selectChannel(packageName: String?) {
        val chosen = packageName?.takeIf { pkg -> gameApps.any { it.packageName == pkg } }
        selectedChannel = chosen
        GameApps.setActivePackage(app, chosen)
        if (service != null) refreshFiles()
    }

    fun toggle(path: String) {
        selected = if (selected.contains(path)) selected - path else selected + path
    }

    fun selectAll() {
        selected = files.map { it.path }.toSet()
    }

    fun clearSelection() {
        selected = emptySet()
    }

    fun clearError() {
        error = null
    }

    fun closeReport() {
        report = null
    }

    /** 读取所选日志 → 解析 → 合并去重 → 生成报告。所有重活在线程池，UI 只更新进度。 */
    fun analyze() {
        val svc = service ?: run {
            error = "读取服务尚未连接，请稍候或点「刷新状态」"
            return
        }
        val chosen = files.filter { selected.contains(it.path) }
        if (chosen.isEmpty()) {
            error = "请先勾选至少一个日志文件"
            return
        }
        if (parsing) return
        parsing = true
        error = null
        progress = "准备读取…"
        scope.launch {
            try {
                val perFile = ArrayList<List<Match>>()
                val problems = ArrayList<String>()
                val names = ArrayList<String>()
                for (f in chosen) {
                    progress = "读取 ${f.name}（${fmtBytes(f.size)}）…"
                    val text = withContext(Dispatchers.IO) { readAll(svc, f.path) }
                    progress = "解析 ${f.name}（${f.size / 1024} KB）…"
                    val scan = withContext(Dispatchers.Default) { LogScanner.scanText(text, f.name) }
                    perFile.add(scan.matches)
                    scan.problems.forEach { problems.add("${f.name}: $it") }
                    if (scan.matches.isEmpty()) problems.add("${f.name} 里没有对局记录，已跳过")
                    names.add(f.name)
                }
                progress = "合并去重与统计…"
                val data = withContext(Dispatchers.Default) {
                    val merged = mergeMatches(perFile)
                    val myGuid = merged.firstOrNull()?.myGuid ?: ""
                    ReportData(
                        matches = merged,
                        summary = summarize(merged),
                        days = dailyStats(merged, myGuid),
                        myGuid = myGuid,
                        files = names,
                        problems = problems,
                    )
                }
                if (data.matches.isEmpty()) {
                    error = "所选日志里没有解析到对局"
                } else {
                    report = data
                }
            } catch (t: Throwable) {
                error = "读取或解析失败：${t.message ?: t.javaClass.simpleName}"
            } finally {
                parsing = false
                progress = ""
            }
        }
    }

    /** 分块通过 Binder 读取整个文件（单次 256KB，避开 Binder 1MB 事务上限）。 */
    private fun readAll(svc: IPajLogService, path: String): String {
        val out = ByteArrayOutputStream()
        var offset = 0L
        val chunk = 256 * 1024
        while (true) {
            val bytes = svc.readChunk(path, offset, chunk)
            if (bytes.isEmpty()) break
            out.write(bytes)
            offset += bytes.size
            if (bytes.size < chunk) break
        }
        var s = String(out.toByteArray(), Charsets.UTF_8)
        if (s.startsWith("\uFEFF")) s = s.substring(1)
        return s
    }

    companion object {
        const val REQUEST_CODE = 4101
    }
}

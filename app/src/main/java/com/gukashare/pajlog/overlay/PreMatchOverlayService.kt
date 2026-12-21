package com.gukashare.pajlog.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.gukashare.pajlog.IPajLogService
import com.gukashare.pajlog.MainActivity
import com.gukashare.pajlog.shell.PajLogService
import com.gukashare.pajlog.parse.LogScanner
import com.gukashare.pajlog.parse.PreMatchPlayer
import com.gukashare.pajlog.parse.PreMatchSnapshot
import com.gukashare.pajlog.parse.fmtNum
import com.gukashare.pajlog.parse.fmtSigned
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import java.io.ByteArrayOutputStream

/**
 * 赛前悬浮窗：唯一新增的模块。
 *
 * 用途：开悬浮窗时，每隔 [POLL_MS] 毫秒通过 Shizuku 只读检查一次最新 log.txt 的增量，
 * 一旦发现新的 `Recieve CombatGameStart`（进入加载阶段），就把双方 10 人的基础信息与
 * 简单汇总直接画在悬浮窗里。
 *
 * 约束：只读本机日志、不联网、不上传、不改包、不注入、不做公屏播报、不做自动 BP。
 * 不修改任何已有的解析/报告逻辑；复用 LogScanner.scanPreMatch（新增的读取函数）与 IPajLogService。
 */
class PreMatchOverlayService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var pollJob: Job? = null
    private var windowManager: WindowManager? = null
    private var rootView: View? = null

    private var titleView: TextView? = null
    private var contentView: TextView? = null
    private var bodyScroll: ScrollView? = null
    private var toggleButton: TextView? = null
    private var overlayParams: WindowManager.LayoutParams? = null
    private var collapsed = false

    private var service: IPajLogService? = null
    private var bound = false

    private var snapshot: PreMatchSnapshot? = null
    private var status = "正在连接 Shizuku 读取服务…"

    // log.txt 增量读取状态
    private var currentPath: String? = null
    private var offset = 0L
    private var pendingBytes = ByteArrayOutputStream()

    // 注意：Service 构造时 application 还是 null，这里必须 lazy（等 onCreate 之后再取包名）
    private val serviceArgs by lazy {
        Shizuku.UserServiceArgs(
            ComponentName(application.packageName, PajLogService::class.java.name)
        ).daemon(false).processNameSuffix("log").debuggable(false).version(2)
    }

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            service = IPajLogService.Stub.asInterface(binder)
            status = "已连接 Shizuku · 每 ${POLL_MS / 1000} 秒只读刷新 log.txt…"
            render()
            scope.launch { safeTick() }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            service = null
            bound = false
            status = "Shizuku 连接已断开，等待重连…"
            render()
        }
    }

    override fun onCreate() {
        super.onCreate()
        createChannel()
        startForeground(NOTIFICATION_ID, buildNotification())
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        attachOverlay()
        startPolling()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        ensureBinding()
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        pollJob?.cancel()
        scope.cancel()
        try {
            windowManager?.removeView(rootView)
        } catch (_: Throwable) {
        }
        rootView = null
        try {
            if (bound || service != null) Shizuku.unbindUserService(serviceArgs, connection, true)
        } catch (_: Throwable) {
        }
        service = null
        bound = false
        super.onDestroy()
    }

    // ───────────────────────── 轮询 ─────────────────────────

    private fun startPolling() {
        pollJob?.cancel()
        pollJob = scope.launch {
            while (isActive) {
                safeTick()
                delay(POLL_MS)
            }
        }
    }

    private fun ensureBinding() {
        if (service != null || bound) return
        try {
            if (!Shizuku.pingBinder()) {
                status = "Shizuku 未运行：请先启动 Shizuku，再重新打开悬浮窗"
                render()
                return
            }
            if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                status = "Shizuku 未授权：请回到应用点「授予 Shizuku 权限」"
                render()
                return
            }
            Shizuku.bindUserService(serviceArgs, connection)
            bound = true
            status = "正在连接 Shizuku 读取服务…"
            render()
        } catch (t: Throwable) {
            status = "绑定 Shizuku 失败：${t.message}"
            render()
        }
    }

    private suspend fun safeTick() {
        try {
            tick()
        } catch (t: Throwable) {
            status = "读取失败：${t.message ?: t.javaClass.simpleName}"
            render()
        }
    }

    private suspend fun tick() {
        val svc = service
        if (svc == null) {
            if (!bound) ensureBinding()
            return
        }
        val path = withContext(Dispatchers.IO) { findLatestLog(svc) }
        if (path == null) {
            if (snapshot == null) status = "未找到 log*.txt（确认游戏已安装并有对局日志）"
            render()
            return
        }
        val size = withContext(Dispatchers.IO) { svc.fileSize(path) }
        if (size < 0) {
            status = "无法读取日志大小（文件被移走？）"
            render()
            return
        }

        if (path != currentPath || size < offset) {
            // 切到新文件或日志被轮转/截断：从头重读，清掉旧缓冲
            currentPath = path
            offset = 0L
            pendingBytes = ByteArrayOutputStream()
            snapshot = null
        }

        if (size > offset) {
            var guard = 0
            withContext(Dispatchers.IO) {
                while (guard++ < 24) {
                    val bytes = svc.readChunk(path, offset, CHUNK)
                    if (bytes.isEmpty()) break
                    pendingBytes.write(bytes)
                    offset += bytes.size
                    if (bytes.size < CHUNK || offset >= size) break
                }
            }
            processPendingBytes()
        }

        status = if (snapshot == null) {
            "等待进入下一局（每 ${POLL_MS / 1000} 秒只读检查 log.txt）…"
        } else {
            "已更新 · 每 ${POLL_MS / 1000} 秒只读检查 log.txt（本机）"
        }
        render()
    }

    /** 按 0x0A（换行字节，不会出现在 UTF-8 多字节序列内部）切出完整行，再按 UTF-8 解码 */
    private fun processPendingBytes() {
        val arr = pendingBytes.toByteArray()
        var lastNl = -1
        for (i in arr.indices) if (arr[i] == '\n'.code.toByte()) lastNl = i
        if (lastNl >= 0) {
            val text = String(arr, 0, lastNl + 1, Charsets.UTF_8)
            var start = 0
            var idx = text.indexOf('\n', start)
            var latest: PreMatchSnapshot? = null
            while (idx >= 0) {
                val line = text.substring(start, idx).trimEnd('\r')
                if (line.contains("Recieve CombatGameStart")) {
                    LogScanner.scanPreMatch(line)?.let { latest = it }
                }
                start = idx + 1
                idx = text.indexOf('\n', start)
            }
            if (latest != null) snapshot = latest
            pendingBytes = ByteArrayOutputStream()
            if (lastNl + 1 < arr.size) pendingBytes.write(arr, lastNl + 1, arr.size - lastNl - 1)
        }
    }

    private fun findLatestLog(svc: IPajLogService): String? {
        var bestPath: String? = null
        var bestScore = -1
        var bestMtime = -1L
        for (dir in candidateDirs()) {
            val entries = try {
                svc.listDir(dir)
            } catch (_: Throwable) {
                continue
            }
            for (e in entries) {
                if (e.startsWith("!ERR")) continue
                val p = e.split("|")
                if (p.size < 4) continue
                if (p[0] != "F") continue
                val name = p[1]
                if (!name.startsWith("log", ignoreCase = true) || !name.endsWith(".txt", ignoreCase = true)) continue
                val mtime = p[3].toLongOrNull() ?: 0L
                val score = if (name == "log.txt") 1 else 0 // 当前文件是 log.txt；否则用最新修改的
                if (score > bestScore || (score == bestScore && mtime > bestMtime)) {
                    bestScore = score
                    bestMtime = mtime
                    bestPath = "$dir/$name"
                }
            }
        }
        return bestPath
    }

    private fun candidateDirs(): List<String> {
        val pkgs = listOf(
            "com.netease.moba.huawei", "com.netease.moba", "com.netease.moba.vivo",
            "com.netease.moba.oppo", "com.netease.moba.mi", "com.netease.moba.bilibili",
            "com.netease.moba.aligames",
        )
        return pkgs.map { "/storage/emulated/0/Android/data/$it/files/Netease/moba" }
    }

    // ───────────────────────── 悬浮窗 UI（纯 View，轻量） ─────────────────────────

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun attachOverlay() {
        if (rootView != null) return
        val wm = windowManager ?: return
        val screenW = resources.displayMetrics.widthPixels
        val screenH = resources.displayMetrics.heightPixels
        val panelW = minOf(screenW - dp(16), dp(384))
        val panelH = (screenH * 0.62f).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F214201C"))
                cornerRadius = dp(14).toFloat()
                setStroke(dp(1), Color.parseColor("#6688BBAA"))
            }
        }

        // 头部：标题 + 收起/展开 + 停止；按住标题可拖动
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(this).apply {
            text = "平安京 · 赛前阵容（本机只读）"
            setTextColor(Color.parseColor("#FFE9B85C"))
            textSize = 13f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(0, dp(2), 0, dp(2))
        }
        header.addView(title, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val toggle = TextView(this).apply {
            text = "收起"
            setTextColor(Color.parseColor("#FFA8D8CC"))
            textSize = 12f
            setPadding(dp(8), dp(4), dp(8), dp(4))
            setOnClickListener {
                collapsed = !collapsed
                bodyScroll?.visibility = if (collapsed) View.GONE else View.VISIBLE
                text = if (collapsed) "展开" else "收起"
                updateWindowHeight()
            }
        }
        header.addView(toggle)
        val stop = TextView(this).apply {
            text = "停止"
            setTextColor(Color.parseColor("#FFFF9C8F"))
            textSize = 12f
            setPadding(dp(8), dp(4), dp(2), dp(4))
            setOnClickListener { stopSelf() }
        }
        header.addView(stop)
        root.addView(header)

        val scroll = ScrollView(this).apply { isFillViewport = false }
        val content = TextView(this).apply {
            setTextColor(Color.parseColor("#FFE6F0EC"))
            textSize = 10.5f
            setLineSpacing(dp(1).toFloat(), 1.0f)
            setPadding(dp(2), dp(4), dp(2), dp(2))
        }
        scroll.addView(content, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        val params = WindowManager.LayoutParams(
            panelW,
            panelH,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(8)
            y = dp(90)
        }

        // 拖动（按住标题区）
        header.setOnTouchListener(object : View.OnTouchListener {
            private var downX = 0f
            private var downY = 0f
            private var startX = 0
            private var startY = 0

            override fun onTouch(v: View?, e: MotionEvent?): Boolean {
                if (e == null) return false
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        downX = e.rawX
                        downY = e.rawY
                        startX = params.x
                        startY = params.y
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        params.x = startX + (e.rawX - downX).toInt()
                        params.y = startY + (e.rawY - downY).toInt()
                        try {
                            wm.updateViewLayout(root, params)
                        } catch (_: Throwable) {
                        }
                        return true
                    }
                }
                return false
            }
        })

        try {
            wm.addView(root, params)
        } catch (t: Throwable) {
            status = "无法显示悬浮窗：${t.message}"
            stopSelf()
            return
        }

        rootView = root
        titleView = title
        contentView = content
        bodyScroll = scroll
        toggleButton = toggle
        overlayParams = params
        render()
    }

    private fun updateWindowHeight() {
        val params = overlayParams ?: return
        val wm = windowManager ?: return
        val root = rootView ?: return
        params.height = if (collapsed) ViewGroup.LayoutParams.WRAP_CONTENT else (resources.displayMetrics.heightPixels * 0.62f).toInt()
        try {
            wm.updateViewLayout(root, params)
        } catch (_: Throwable) {
        }
    }

    private fun render() {
        val tv = contentView ?: return
        tv.text = buildText()
    }

    private fun buildText(): String {
        val sb = StringBuilder()
        sb.append(status).append('\n')
        val s = snapshot
        if (s != null) {
            sb.append("对局 ").append(s.mapName).append(" · ").append(s.time.take(8)).append('\n')
            sb.append("我方均隐藏 ").append(fmtNum(s.allyAvgElo))
                .append("  /  敌方均隐藏 ").append(fmtNum(s.enemyAvgElo)).append('\n')
            sb.append("我方均匹配 ").append(fmtNum(s.allyAvgMatch))
                .append("  /  敌方均匹配 ").append(fmtNum(s.enemyAvgMatch)).append('\n')
            sb.append("我 vs 队均隐藏 ").append(s.deltaVsTeamMean?.let { fmtSigned(it) } ?: "—")
                .append("（队均 ").append(fmtNum(s.teamMeanElo)).append("）")
                .append(" · 全队最低：").append(when (s.isTeamLowest) { true -> "是"; false -> "否"; null -> "—" }).append('\n')
            appendTeam(sb, "我方", s.allies)
            appendTeam(sb, "敌方", s.enemies)
            sb.append("仅本机显示 · 只读本机日志 · 不联网不上传")
        }
        return sb.toString()
    }

    private fun appendTeam(sb: StringBuilder, title: String, players: List<PreMatchPlayer>) {
        sb.append("━━ ").append(title).append(" ").append(players.size).append(" 人 ━━\n")
        for (p in players) {
            val who = (if (p.isMe) "▶" else "") + p.name + if (p.isRobot) " · 人机" else " · 真人"
            sb.append(who)
                .append(" · 段").append(p.rankLevel?.toInt()?.toString() ?: "—")
                .append(" · 隐").append(fmtNum(p.modelRankElo))
                .append(" · 匹").append(fmtNum(p.matchScore))
                .append(" · 段位分").append(fmtNum(p.rankScore))
                .append(" · 修正").append(fmtNum(p.amendedScore))
                .append(" · ").append(p.teamLabel)
                .append(" · 实验").append(p.expTags)
                .append('\n')
            sb.append("    ").append(positionText(p)).append('\n')
        }
    }

    /** 位置/补位字段：日志里怎么存就怎么显示原始值（不解释位掩码含义） */
    private fun positionText(p: PreMatchPlayer): String {
        val parts = ArrayList<String>()
        p.tendency?.let { parts.add("倾向 ${it.toInt()}") }
        p.tendencyMain?.let { parts.add("主 ${it.toInt()}") }
        p.tendencyUsed?.let { parts.add("用 ${it.toInt()}") }
        parts.add(
            "推荐 " + if (p.recommendPositions.isEmpty()) "—" else p.recommendPositions.joinToString(",") { it.toInt().toString() }
        )
        p.isFillIn?.let { parts.add("补位 " + if (it) "是" else "否") } ?: parts.add("补位 —")
        return parts.joinToString(" / ")
    }

    // ───────────────────────── 前台通知 ─────────────────────────

    private fun createChannel() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "赛前悬浮窗", NotificationManager.IMPORTANCE_LOW)
        )
    }

    private fun buildNotification(): Notification {
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stop = PendingIntent.getService(
            this, 1,
            Intent(this, PreMatchOverlayService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentTitle("赛前阵容悬浮窗运行中")
            .setContentText("只读本机 log.txt · 每 3 秒刷新 · 不联网")
            .setContentIntent(open)
            .addAction(0, "停止", stop)
            .setOngoing(true)
            .build()
    }

    companion object {
        const val ACTION_STOP = "com.gukashare.pajlog.action.STOP_OVERLAY"
        const val CHANNEL_ID = "prematch_overlay"
        const val NOTIFICATION_ID = 4201
        const val POLL_MS = 3000L
        const val CHUNK = 256 * 1024
    }
}

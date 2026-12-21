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
import com.gukashare.pajlog.data.GameApps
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

    private var bodyScroll: ScrollView? = null
    private var bodyContainer: LinearLayout? = null
    private var toggleButton: TextView? = null
    private var overlayParams: WindowManager.LayoutParams? = null
    /** false = 默认的紧凑模式（只占一小块）；true = 详情模式（全字段表格） */
    private var detailMode = false

    // 圆球模式（默认形态）＋靠边隐藏
    private var ballView: OverlayBallView? = null
    private var ballParams: WindowManager.LayoutParams? = null
    private var minimized = true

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
        ).daemon(false).processNameSuffix("log").debuggable(false).version(3)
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
        attachBall()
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
            windowManager?.removeView(ballView)
        } catch (_: Throwable) {
        }
        ballView = null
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
        ballView?.showBadge = snapshot != null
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

    private var rootsCacheKey: String? = null
    private var rootsCache: List<String> = emptyList()

    /**
     * 每 3 秒轮询时查找当前日志：
     *   * 根目录来自 GameApps.roots；多渠道共存时跟随用户在首页选择的渠道（未选 = 自动全部）
     *   * 由 Shizuku 服务递归查找含 log*.txt 的目录（findLogDirs），适配不同渠道/机型可能的目录差异
     */
    private fun findLatestLog(svc: IPajLogService): String? {
        var bestPath: String? = null
        var bestScore = -1
        var bestMtime = -1L
        // 渠道选择变化时重建根目录缓存（首页切换渠道后，悬浮窗下一次 tick 即跟随）
        val activePref = GameApps.activePackage(this)
        val key = activePref ?: ""
        if (key != rootsCacheKey) {
            val installed = GameApps.detect(this)
            val active = activePref?.takeIf { pkg -> installed.any { it.packageName == pkg } }
            rootsCache = GameApps.roots(this, active)
            rootsCacheKey = key
        }
        val roots = rootsCache
        for (root in roots) {
            val dirs = try {
                svc.findLogDirs(root)
            } catch (_: Throwable) {
                continue
            }
            for (dir in dirs) {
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
        }
        return bestPath
    }

    // ───────────────────────── 悬浮窗 UI（纯 View，轻量） ─────────────────────────
    //
    // 默认 compact：小面板（约 5 行的高度），只放双方平均分 + 5v5 名单（昵称 + 隐藏分 + 组队/人机标记），
    // 点「详情 ▾」才切到 detail 模式：表格列出段位/段位分/匹配/隐藏/修正 + 组队/实验/位置/补位。
    // 这样平时不挡视野，需要细看时一键展开。

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun TextView.style(sizeSp: Float, colorHex: String, bold: Boolean = false) {
        textSize = sizeSp
        setTextColor(Color.parseColor(colorHex))
        if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
    }

    private fun attachOverlay() {
        if (rootView != null) return
        val wm = windowManager ?: return
        val screenW = resources.displayMetrics.widthPixels
        val panelW = minOf(screenW - dp(16), dp(384))

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(7), dp(10), dp(6))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F014201C"))
                cornerRadius = dp(14).toFloat()
                setStroke(dp(1), Color.parseColor("#4488BBAA"))
            }
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(this).apply {
            text = "平安京 · 赛前阵容"
            style(12.5f, "#FFE9B85C", bold = true)
        }
        header.addView(title, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val shrink = TextView(this).apply {
            text = "圆球"
            style(11.5f, "#FFA8D8CC")
            setPadding(dp(8), dp(4), dp(8), dp(4))
            setOnClickListener { minimizeToBall() }
        }
        header.addView(shrink)

        val toggle = TextView(this).apply {
            text = "详情 ▾"
            style(11.5f, "#FFA8D8CC")
            setPadding(dp(8), dp(4), dp(8), dp(4))
            setOnClickListener {
                detailMode = !detailMode
                text = if (detailMode) "收起 ▴" else "详情 ▾"
                render()
                applyModeHeight()
            }
        }
        header.addView(toggle)

        val stop = TextView(this).apply {
            text = "停止"
            style(11.5f, "#FFFF9C8F")
            setPadding(dp(8), dp(4), dp(2), dp(4))
            setOnClickListener { stopSelf() }
        }
        header.addView(stop)
        root.addView(header)

        val scroll = ScrollView(this).apply { isFillViewport = false }
        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(body, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        // 高度用 WRAP_CONTENT；详情模式再把窗口高度限制到屏幕的 62%
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        val params = WindowManager.LayoutParams(
            panelW,
            ViewGroup.LayoutParams.WRAP_CONTENT,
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
                    MotionEvent.ACTION_UP -> {
                        // 拖到屏幕左右边缘 → 收成圆球并靠边隐藏
                        val screenW = resources.displayMetrics.widthPixels
                        if (params.x <= dp(24)) {
                            minimizeToBall(-1)
                        } else if (params.x + params.width >= screenW - dp(24)) {
                            minimizeToBall(1)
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
        bodyScroll = scroll
        bodyContainer = body
        toggleButton = toggle
        overlayParams = params
        render()
    }

    /** compact 用 WRAP_CONTENT；detail 按内容实际高度收缩，超过屏幕 62% 才内部滚动 */
    private fun applyModeHeight() {
        val params = overlayParams ?: return
        val wm = windowManager ?: return
        val root = rootView ?: return
        val cap = (resources.displayMetrics.heightPixels * 0.62f).toInt()
        if (!detailMode) {
            params.height = ViewGroup.LayoutParams.WRAP_CONTENT
        } else {
            var wanted = cap
            try {
                val body = bodyContainer
                if (body != null) {
                    val width = (params.width - dp(20)).coerceAtLeast(dp(120))
                    body.measure(
                        View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.AT_MOST),
                        View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
                    )
                    wanted = minOf(cap, body.measuredHeight + dp(48))
                }
            } catch (_: Throwable) {
                wanted = cap
            }
            params.height = wanted
        }
        try {
            wm.updateViewLayout(root, params)
        } catch (_: Throwable) {
        }
    }

    // ───────────────────────── 圆球模式（默认）＋靠边隐藏 ─────────────────────────

    /** 悬浮球：应用图标裁圆的 54dp 圆球；可拖动；单击展开面板 */
    private fun attachBall(initialX: Int? = null, initialY: Int? = null, side: Int = 0) {
        if (ballView != null) return
        val wm = windowManager ?: return
        val dm = resources.displayMetrics
        val size = dp(54)
        val ball = OverlayBallView(this).apply { showBadge = snapshot != null }
        val params = WindowManager.LayoutParams(
            size, size,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = initialX ?: (dm.widthPixels - size - dp(8))
            y = initialY ?: dp(120)
        }

        val slop = android.view.ViewConfiguration.get(this).scaledTouchSlop
        ball.setOnTouchListener(object : View.OnTouchListener {
            private var downRawX = 0f
            private var downRawY = 0f
            private var startX = 0
            private var startY = 0
            private var moved = false

            override fun onTouch(v: View?, e: MotionEvent?): Boolean {
                if (e == null) return false
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        downRawX = e.rawX
                        downRawY = e.rawY
                        startX = params.x
                        startY = params.y
                        moved = false
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = e.rawX - downRawX
                        val dy = e.rawY - downRawY
                        if (!moved && (Math.abs(dx) > slop || Math.abs(dy) > slop)) moved = true
                        if (moved) {
                            params.x = startX + dx.toInt()
                            params.y = startY + dy.toInt()
                            try {
                                wm.updateViewLayout(ball, params)
                            } catch (_: Throwable) {
                            }
                        }
                        return true
                    }
                    MotionEvent.ACTION_UP -> {
                        if (!moved) {
                            // 单击圆球 → 展开紧凑面板
                            expandFromBall()
                            return true
                        }
                        val screenW = resources.displayMetrics.widthPixels
                        val screenH = resources.displayMetrics.heightPixels
                        val cx = params.x + size / 2
                        when {
                            params.x <= dp(24) || cx < dp(36) -> dockBall(-1, params.y + size / 2)
                            params.x + size >= screenW - dp(24) || cx > screenW - dp(36) ->
                                dockBall(1, params.y + size / 2)
                            else -> {
                                params.y = params.y.coerceIn(dp(30), screenH - size - dp(40))
                                try {
                                    wm.updateViewLayout(ball, params)
                                } catch (_: Throwable) {
                                }
                            }
                        }
                        return true
                    }
                }
                return false
            }
        })

        try {
            wm.addView(ball, params)
        } catch (t: Throwable) {
            status = "无法显示悬浮球：${t.message}"
            stopSelf()
            return
        }
        ballView = ball
        ballParams = params
        if (side != 0) dockBall(side, params.y + size / 2)
    }

    private fun removeBall() {
        val b = ballView ?: return
        try {
            windowManager?.removeView(b)
        } catch (_: Throwable) {
        }
        ballView = null
    }

    /** 靠边隐藏：把球大部分挪到屏幕外，只留 18dp 的弧边可点、可拖回来 */
    private fun dockBall(side: Int, centerY: Int) {
        val params = ballParams ?: return
        val ball = ballView ?: return
        val wm = windowManager ?: return
        val dm = resources.displayMetrics
        val size = params.width
        val sliver = dp(26)
        params.x = if (side < 0) -size + sliver else dm.widthPixels - sliver
        params.y = (centerY - size / 2).coerceIn(dp(40), dm.heightPixels - size - dp(50))
        ball.alpha = 0.88f
        try {
            wm.updateViewLayout(ball, params)
        } catch (_: Throwable) {
        }
    }

    /** 单击圆球：移除球，显示紧凑面板（放在球原来那一侧） */
    private fun expandFromBall() {
        val bp = ballParams
        val bx = bp?.x ?: 0
        val by = bp?.y ?: dp(90)
        val bw = bp?.width ?: dp(54)
        val dm = resources.displayMetrics
        removeBall()
        ballParams = null
        minimized = false
        detailMode = false
        attachOverlay()
        val pp = overlayParams ?: return
        val leftSide = bx + bw / 2 < dm.widthPixels / 2
        pp.x = if (leftSide) dp(8) else (dm.widthPixels - pp.width - dp(8)).coerceAtLeast(dp(8))
        pp.y = by.coerceIn(dp(60), (dm.heightPixels - dp(320)).coerceAtLeast(dp(60)))
        windowManager?.let { wm ->
            rootView?.let { r ->
                try {
                    wm.updateViewLayout(r, pp)
                } catch (_: Throwable) {
                }
            }
        }
        toggleButton?.text = "详情 ▾"
        render()
        applyModeHeight()
    }

    /** 面板 → 收起为圆球并靠边隐藏；side=0 时按面板所在的左右半边决定 */
    private fun minimizeToBall(side: Int = 0) {
        val pp = overlayParams
        val dm = resources.displayMetrics
        val screenW = dm.widthPixels
        val chosen = if (side != 0) side else if ((pp?.x ?: 0) + (pp?.width ?: 0) / 2 < screenW / 2) -1 else 1
        val anchorY = (pp?.y ?: dp(90)) + dp(28)
        val root = rootView
        if (root != null) {
            try {
                windowManager?.removeView(root)
            } catch (_: Throwable) {
            }
        }
        rootView = null
        bodyScroll = null
        bodyContainer = null
        toggleButton = null
        overlayParams = null
        detailMode = false
        minimized = true
        val size = dp(54)
        val startX = if (chosen < 0) dp(20) else screenW - size - dp(20)
        attachBall(initialX = startX, initialY = anchorY - size / 2, side = chosen)
    }

    private fun render() {
        val body = bodyContainer ?: return
        body.removeAllViews()
        toggleButton?.visibility = if (snapshot != null) View.VISIBLE else View.GONE
        val s = snapshot
        if (s == null) {
            addLine(body, status, 11f, "#FFE6F0EC")
            return
        }
        addLine(body, "已更新 " + s.time.take(8) + " · " + s.mapName, 9.5f, "#FF8FA69D")
        renderSummary(body, s)
        if (detailMode) renderDetail(body, s) else renderCompact(body, s)
        addLine(
            body,
            if (detailMode) "本机只读 · 不联网不上传" else "名字后为隐藏分 · 双=双排 · 机=人机 · 点「详情」看全部字段",
            8.5f, "#FF6F8A80",
        )
    }

    private fun addLine(parent: LinearLayout, text: String, sizeSp: Float, color: String, bold: Boolean = false) {
        val tv = TextView(this).apply {
            this.text = text
            style(sizeSp, color, bold)
            setPadding(0, dp(1), 0, dp(1))
            includeFontPadding = false
        }
        parent.addView(tv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
    }

    /** 两行汇总：我方/敌方平均隐藏分与平均匹配分；我 vs 队均差、是否全队最低 */
    private fun renderSummary(parent: LinearLayout, s: PreMatchSnapshot) {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val left = TextView(this).apply {
            text = "我方 隐均 ${fmtNum(s.allyAvgElo)} · 匹均 ${fmtNum(s.allyAvgMatch)}"
            style(11f, "#FF9FE0C8", bold = true)
            includeFontPadding = false
        }
        val right = TextView(this).apply {
            text = "敌方 隐均 ${fmtNum(s.enemyAvgElo)} · 匹均 ${fmtNum(s.enemyAvgMatch)}"
            style(11f, "#FFFFA99C", bold = true)
            gravity = Gravity.END
            includeFontPadding = false
        }
        row.addView(left, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(right, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        parent.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        val delta = s.deltaVsTeamMean
        addLine(
            parent,
            "我 ${fmtNum(s.myElo)} vs 队均 ${fmtNum(s.teamMeanElo)}  →  ${if (delta != null) fmtSigned(delta) else "—"}" +
                "  ·  全队最低 ${when (s.isTeamLowest) { true -> "是"; false -> "否"; null -> "—" }}",
            11f, "#FFF2E8D5", bold = true,
        )
    }

    // ── compact：左右两列 5v5（昵称 + 隐藏分 + 简短标记），高度最小 ──

    private fun renderCompact(parent: LinearLayout, s: PreMatchSnapshot) {
        val cols = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val leftCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, dp(7), 0)
        }
        val rightCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(7), 0, 0, 0)
        }
        val lh = TextView(this).apply { text = "我方 ${s.allies.size} 人"; style(10.5f, "#FF9FE0C8", bold = true) }
        val rh = TextView(this).apply { text = "敌方 ${s.enemies.size} 人"; style(10.5f, "#FFFFA99C", bold = true) }
        leftCol.addView(lh)
        rightCol.addView(rh)
        for (p in s.allies) compactPlayerRow(leftCol, p)
        for (p in s.enemies) compactPlayerRow(rightCol, p)
        cols.addView(leftCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        cols.addView(rightCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        parent.addView(cols, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
    }

    private fun compactPlayerRow(parent: LinearLayout, p: PreMatchPlayer) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val name = TextView(this).apply {
            text = (if (p.isMe) "▶" else "") + p.name + if (p.isRobot) "·机" else ""
            style(10.2f, if (p.isMe) "#FFE9B85C" else "#FFE6F0EC", bold = p.isMe)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(0, dp(1), dp(3), dp(1))
            includeFontPadding = false
        }
        val suffix = buildString {
            append(fmtNum(p.modelRankElo))
            if (p.teamLabel != "—") {
                append(' ')
                append(p.teamLabel.first()) // 双 / 三 / 四 / 五
            }
        }
        val right = TextView(this).apply {
            text = suffix
            style(10.2f, "#FFD8C891")
            maxLines = 1
            includeFontPadding = false
        }
        row.addView(name, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(right, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        parent.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
    }

    // ── detail：对齐表格（昵称 | 段 | 段位分 | 匹配 | 隐藏 | 修正），下附组队/实验/位置一行 ──

    private fun renderDetail(parent: LinearLayout, s: PreMatchSnapshot) {
        detailTeam(parent, "我方", s.allies, "#FF9FE0C8")
        detailTeam(parent, "敌方", s.enemies, "#FFFFA99C")
    }

    private fun detailTeam(parent: LinearLayout, title: String, players: List<PreMatchPlayer>, color: String) {
        addLine(parent, "━━ $title ${players.size} 人 ━━", 10.5f, color, bold = true)
        parent.addView(detailHeadRow())
        for (p in players) {
            parent.addView(detailPlayerRow(p))
            addLine(parent, detailTags(p), 8.8f, "#FF9DB3A9")
        }
    }

    private val COL_RANK = 22
    private val COL_RANK_SCORE = 40
    private val COL_MATCH = 34
    private val COL_ELO = 34
    private val COL_AMENDED = 38

    private fun detailHeadRow(): LinearLayout {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(headCell("昵称", 0, 1f, Gravity.START))
        row.addView(headCell("段", COL_RANK, 0f, Gravity.END))
        row.addView(headCell("段位分", COL_RANK_SCORE, 0f, Gravity.END))
        row.addView(headCell("匹配", COL_MATCH, 0f, Gravity.END))
        row.addView(headCell("隐藏", COL_ELO, 0f, Gravity.END))
        row.addView(headCell("修正", COL_AMENDED, 0f, Gravity.END))
        return row
    }

    private fun headCell(text: String, widthDp: Int, weight: Float, gravity: Int): TextView {
        val tv = TextView(this).apply {
            this.text = text
            style(8.5f, "#FF8FA69D")
            this.gravity = gravity
            maxLines = 1
            includeFontPadding = false
            setPadding(dp(1), 0, dp(1), 0)
        }
        val lp = if (weight > 0f) LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, weight)
        else LinearLayout.LayoutParams(dp(widthDp), LinearLayout.LayoutParams.WRAP_CONTENT)
        tv.layoutParams = lp
        return tv
    }

    private fun detailPlayerRow(p: PreMatchPlayer): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val name = TextView(this).apply {
            text = (if (p.isMe) "▶" else "") + p.name + if (p.isRobot) "·机" else ""
            style(10f, if (p.isMe) "#FFE9B85C" else "#FFE6F0EC", bold = p.isMe)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            includeFontPadding = false
            setPadding(dp(1), dp(1), dp(1), dp(1))
        }
        row.addView(name, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(cell(p.rankLevel?.toInt()?.toString() ?: "—", COL_RANK, "#FFDCE7E2"))
        row.addView(cell(fmtNum(p.rankScore), COL_RANK_SCORE, "#FFDCE7E2"))
        row.addView(cell(fmtNum(p.matchScore), COL_MATCH, "#FFDCE7E2"))
        row.addView(cell(fmtNum(p.modelRankElo), COL_ELO, "#FFE9B85C"))
        row.addView(cell(fmtNum(p.amendedScore), COL_AMENDED, "#FFDCE7E2"))
        return row
    }

    private fun cell(text: String, widthDp: Int, color: String): TextView {
        val tv = TextView(this).apply {
            this.text = text
            style(9.8f, color)
            gravity = Gravity.END
            maxLines = 1
            includeFontPadding = false
            setPadding(dp(1), 0, dp(1), 0)
        }
        tv.layoutParams = LinearLayout.LayoutParams(dp(widthDp), LinearLayout.LayoutParams.WRAP_CONTENT)
        return tv
    }

    /** 每人的第二行：类型 · 组队 · 实验 · 位置/补位（日志原始值） */
    private fun detailTags(p: PreMatchPlayer): String {
        val parts = ArrayList<String>()
        parts.add(if (p.isRobot) "人机" else "真人")
        parts.add(if (p.teamLabel == "—") "未组队" else p.teamLabel)
        parts.add("实验 " + p.expTags)
        p.tendency?.let { parts.add("倾向${it.toInt()}") }
        p.tendencyMain?.let { parts.add("主${it.toInt()}") }
        p.tendencyUsed?.let { parts.add("用${it.toInt()}") }
        parts.add("推荐" + (if (p.recommendPositions.isEmpty()) "—" else p.recommendPositions.joinToString(",") { it.toInt().toString() }))
        p.isFillIn?.let { parts.add("补位" + if (it) "是" else "否") }
        return "    " + parts.joinToString(" · ")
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

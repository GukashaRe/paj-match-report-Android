package com.gukashare.pajlog.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gukashare.pajlog.data.AppController
import com.gukashare.pajlog.data.GameApps
import com.gukashare.pajlog.data.LogFileInfo
import com.gukashare.pajlog.data.ReportData
import com.gukashare.pajlog.data.ShizukuState
import com.gukashare.pajlog.data.UpdateCenter
import com.gukashare.pajlog.overlay.PreMatchOverlayService
import com.gukashare.pajlog.parse.DayStat
import com.gukashare.pajlog.parse.HeroNames
import com.gukashare.pajlog.parse.Match
import com.gukashare.pajlog.parse.Player
import com.gukashare.pajlog.parse.Summary
import com.gukashare.pajlog.parse.eloPosition
import com.gukashare.pajlog.parse.fmtBytes
import com.gukashare.pajlog.parse.fmtDur
import com.gukashare.pajlog.parse.fmtNum
import com.gukashare.pajlog.parse.shortDate
import com.gukashare.pajlog.parse.teamElo
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ───────────────────────────── 根 ─────────────────────────────

@Composable
fun App(c: AppController) {
    var showHeroRank by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { UpdateCenter.checkOnStart() }
    Box(Modifier.fillMaxSize()) {
        when {
            showSettings -> SettingsScreen(onBack = { showSettings = false })
            showHeroRank -> HeroRankScreen(onBack = { showHeroRank = false })
            else -> {
                val rep = c.report
                if (rep != null) {
                    BackHandler { c.closeReport() }
                    ReportScreen(rep, onBack = { c.closeReport() })
                } else {
                    HomeScreen(
                        c,
                        onOpenHeroRank = { showHeroRank = true },
                        onOpenSettings = { showSettings = true },
                    )
                }
            }
        }
        UpdateDialog()
    }
}

// ───────────────────────────── 首页 ─────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(c: AppController, onOpenHeroRank: () -> Unit, onOpenSettings: () -> Unit) {
    var customDir by remember { mutableStateOf("") }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("平安京对局档案", fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Default.Settings, contentDescription = "设置")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        }
    ) { pad ->
        Column(
            modifier = Modifier
                .padding(pad)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ShizukuCard(c)
            c.error?.let { ErrorCard(it) { c.clearError() } }
            HeroRankEntryCard(onOpenHeroRank)
            OverlayCard(c)
            if (c.shizukuState == ShizukuState.READY) {
                FilesCard(c)
                CustomDirRow(customDir, { customDir = it }) {
                    if (customDir.isNotBlank()) c.refreshFiles(customDir)
                }
                Button(
                    onClick = { c.analyze() },
                    enabled = c.serviceReady && !c.parsing && c.selected.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) {
                    if (c.parsing) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.Analytics, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(if (c.parsing) "正在分析…" else "读取并分析（${c.selected.size} 个文件）", fontWeight = FontWeight.Bold)
                }
                if (c.parsing) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text(c.progress, fontSize = 12.sp, color = MaterialTheme.colorScheme.outline)
                }
            }
            PrivacyNote()
        }
    }
}

@Composable
private fun ShizukuCard(c: AppController) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("① Shizuku 只读读取", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
            when (c.shizukuState) {
                ShizukuState.NOT_RUNNING -> {
                    Text(
                        "未检测到运行中的 Shizuku。请先安装并启动 Shizuku（Android 11+ 可用无线调试启动），再回来点刷新。",
                        fontSize = 14.sp,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (c.shizukuInstalled) {
                            Button(onClick = { c.openShizuku() }) {
                                Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("打开 Shizuku")
                            }
                        } else {
                            Text("未安装 Shizuku 管理器", fontSize = 13.sp, color = MaterialTheme.colorScheme.error)
                        }
                        OutlinedButton(onClick = { c.refreshStatus() }) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("刷新状态")
                        }
                    }
                }

                ShizukuState.NEED_PERMISSION -> {
                    Text("Shizuku 正在运行，本应用还没有获得 API 权限。", fontSize = 14.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { c.requestPermission() }) {
                            Icon(Icons.Default.VerifiedUser, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("授予 Shizuku 权限")
                        }
                        OutlinedButton(onClick = { c.refreshStatus() }) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("刷新状态")
                        }
                    }
                }

                ShizukuState.READY -> {
                    Text("已授权 · " + if (c.serviceReady) "只读读取服务已连接" else "正在连接读取服务…", fontSize = 14.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { c.refreshStatus() }) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("刷新状态")
                        }
                        if (c.shizukuInstalled) {
                            TextButton(onClick = { c.openShizuku() }) {
                                Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("打开 Shizuku")
                            }
                        }
                    }
                }
            }
            Text(
                "只读取游戏写在 Android/data 下的日志文件（通过 shell 身份）。不注入、不修改游戏、不 root。",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.outline,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilesCard(c: AppController) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.FolderOpen, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("② 日志文件", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Spacer(Modifier.width(8.dp))
                if (c.scanning) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(Modifier.weight(1f))
                if (c.files.isNotEmpty()) {
                    TextButton(onClick = { c.selectAll() }) {
                        Icon(Icons.Default.CheckBox, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("全选")
                    }
                    TextButton(onClick = { c.clearSelection() }) {
                        Icon(Icons.Default.CheckBoxOutlineBlank, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("全不选")
                    }
                }
            }
            if (c.gameApps.isNotEmpty()) {
                if (c.gameApps.size == 1) {
                    Text(
                        "已检测到平安京安装：" + c.gameApps.joinToString("、") { "${it.label}（${it.packageName}）" },
                        fontSize = 10.5.sp,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else {
                    Text(
                        "已检测到 ${c.gameApps.size} 个平安京渠道共存，请选择要读取的渠道：",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        FilterChip(
                            selected = c.selectedChannel == null,
                            onClick = { c.selectChannel(null) },
                            label = { Text("自动（全部）", fontSize = 11.sp) },
                        )
                        c.gameApps.forEach { app ->
                            FilterChip(
                                selected = c.selectedChannel == app.packageName,
                                onClick = { c.selectChannel(app.packageName) },
                                label = { Text("${app.label} · ${channelShortName(app.packageName)}", fontSize = 11.sp) },
                            )
                        }
                    }
                    val selectedLabel = c.selectedChannel?.let { pkg ->
                        c.gameApps.firstOrNull { it.packageName == pkg }?.let { "${it.label}（${it.packageName}）" } ?: pkg
                    } ?: "自动（扫描全部已检测渠道；悬浮窗取最新日志）"
                    Text(
                        "所选渠道：$selectedLabel；悬浮窗同步跟随此选择，切换后会自动刷新日志。",
                        fontSize = 10.5.sp,
                        color = MaterialTheme.colorScheme.outline,
                    )
                }
            }
            if (c.currentDir.isNotEmpty()) {
                Text(c.currentDir, fontSize = 11.sp, color = MaterialTheme.colorScheme.outline, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (c.files.isEmpty()) {
                if (!c.scanning) Text("没有找到日志文件。可填写下面的自定义目录，或在 Shizuku 中确认已启动后再刷新。", fontSize = 13.sp)
            } else {
                // 自动模式且多渠道共存时，在每个日志下面标出所属渠道，避免同名 log.txt 混淆
                val showChannel = c.selectedChannel == null && c.gameApps.size > 1
                c.files.forEach { f ->
                    val pkg = GameApps.packageFromDir(f.dir)
                    val app = c.gameApps.firstOrNull { it.packageName == pkg }
                    val channel = if (showChannel) {
                        app?.let { "${it.label} · ${channelShortName(it.packageName)}" } ?: pkg
                    } else {
                        null
                    }
                    FileRow(f, c.selected.contains(f.path), channel) { c.toggle(f.path) }
                }
            }
        }
    }
}

private fun channelShortName(pkg: String): String = when (pkg) {
    "com.netease.moba" -> "官服"
    "com.netease.moba.huawei" -> "华为"
    "com.netease.moba.vivo" -> "vivo"
    "com.netease.moba.oppo" -> "OPPO"
    "com.netease.moba.mi" -> "小米"
    "com.netease.moba.bilibili" -> "B站"
    "com.netease.moba.aligames" -> "九游"
    else -> pkg.removePrefix("com.netease.moba.").ifEmpty { pkg }
}

@Composable
private fun FileRow(f: LogFileInfo, checked: Boolean, channel: String? = null, onToggle: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable { onToggle() }.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = { onToggle() })
        Icon(Icons.Default.Description, contentDescription = null, tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(f.name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text(
                "${fmtBytes(f.size)} · ${formatMtime(f.mtime)}" +
                    (if (!channel.isNullOrBlank()) " · $channel" else ""),
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.outline,
            )
        }
    }
}

private fun formatMtime(ms: Long): String =
    if (ms <= 0) "—" else SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(ms))

@Composable
private fun CustomDirRow(value: String, onChange: (String) -> Unit, onScan: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedTextField(
            value = value,
            onValueChange = onChange,
            label = { Text("自定义日志目录（可选）") },
            placeholder = { Text("/storage/emulated/0/Android/data/…/files/Netease/moba") },
            leadingIcon = { Icon(Icons.Default.FolderOpen, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onScan() }),
        )
        Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
            TextButton(onClick = onScan, enabled = value.isNotBlank()) {
                Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("扫描此目录")
            }
        }
    }
}

@Composable
private fun ErrorCard(text: String, onDismiss: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.padding(top = 2.dp).size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(text, color = MaterialTheme.colorScheme.onErrorContainer, fontSize = 13.sp)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("知道了")
                }
            }
        }
    }
}

/**
 * 唯一的赛前悬浮窗入口：仅申请悬浮窗权限并启动 PreMatchOverlayService。
 * 不改动已有的 Shizuku 读取/报告流程；悬浮窗自己独立绑定只读 UserService。
 */
@Composable
private fun OverlayCard(c: AppController) {
    val ctx = LocalContext.current
    var hasPermission by remember { mutableStateOf(Settings.canDrawOverlays(ctx)) }
    var launched by remember { mutableStateOf(false) }

    val startOverlay = {
        if (Settings.canDrawOverlays(ctx)) {
            hasPermission = true
            try {
                ctx.startForegroundService(Intent(ctx, PreMatchOverlayService::class.java))
                launched = true
            } catch (_: Throwable) {
            }
        }
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        hasPermission = Settings.canDrawOverlays(ctx)
        if (hasPermission && c.shizukuState == ShizukuState.READY) startOverlay()
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.PictureInPictureAlt, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("③ 赛前悬浮窗（BP/加载阶段）", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
            Text(
                "只读最新 log.txt，每 3 秒刷新一次；检测到新的对局开始（CombatGameStart）就在悬浮窗显示双方 10 人的基础信息与简单汇总。仅本机显示，不联网、不上传、不自动 BP。",
                fontSize = 12.sp,
            )
            if (c.shizukuState != ShizukuState.READY) {
                Text("请先完成上面的 Shizuku 授权。", fontSize = 12.sp, color = MaterialTheme.colorScheme.outline)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        if (hasPermission) {
                            startOverlay()
                        } else {
                            launcher.launch(
                                Intent(
                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:${ctx.packageName}"),
                                )
                            )
                        }
                    },
                    enabled = c.shizukuState == ShizukuState.READY,
                ) {
                    Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (hasPermission) "开启赛前悬浮窗" else "授予悬浮窗权限并开启")
                }
            }
            if (launched) {
                Text("悬浮窗已启动（可在通知栏或悬浮窗右上角「停止」）", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
private fun PrivacyNote() {
    Text(
        "隐私：日志与解析统计只在本机处理，不会上传。\n" +
            "网络用途：官方公开图片 CDN 与胜率榜 API；如开启更新检查，会访问 GitHub Releases（可切换 gh-proxy，也可在设置关闭）。\n" +
            "分享图在本机生成，只含敌我阵容（其他玩家昵称已部分脱敏）；由你通过系统分享面板发送给所选 App。\n" +
            "Shizuku 仅用于以 shell 身份读取日志文件的 Android/data 目录；本工具只用于赛后个人复盘，非官方工具。",
        fontSize = 11.sp,
        color = MaterialTheme.colorScheme.outline,
    )
}

// ───────────────────────────── 报告页 ─────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportScreen(report: ReportData, onBack: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("对局报告", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        }
    ) { pad ->
        LazyColumn(
            modifier = Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { SummaryCard(report.summary) }
            if (report.days.size > 1) {
                item { SectionTitle("每日汇总") }
                items(report.days, key = { "day-" + it.date }) { DayRow(it) }
            }
            item { SectionTitle("对局列表 · ${report.matches.size} 局") }
            items(report.matches, key = { it.seq }) { m -> MatchCard(m, report.myGuid) }
            if (report.problems.isNotEmpty()) {
                item { ProblemsCard(report.problems) }
            }
            item {
                Text(
                    "解析自：${report.files.joinToString("、")}",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.outline,
                )
            }
            item { PrivacyNote() }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.padding(top = 4.dp))
}

@Composable
private fun StatBlock(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = MaterialTheme.colorScheme.primary)
        Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.outline)
    }
}

@Composable
private fun SummaryCard(s: Summary) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth()) {
                StatBlock("局数", s.total.toString(), Modifier.weight(1f))
                StatBlock("战绩", "${s.wins} 胜 ${s.losses} 负", Modifier.weight(1.4f))
                StatBlock(
                    "胜率",
                    if (s.wins + s.losses > 0) "${Math.round(s.wins * 100.0 / (s.wins + s.losses))}%" else "—",
                    Modifier.weight(1f),
                )
            }
            HorizontalDivider()
            InfoLine("真人局 ${s.humanGames} · 人机局 ${s.aiGames}")
            InfoLine("KCP 卡顿 ${s.stuckCount} 次 / ${String.format("%.1f", s.stuckSeconds)} 秒" +
                if (s.worstSeq != null) " · 最差第 ${s.worstSeq} 局（${s.worstCount} 次）" else "")
            InfoLine("平均隐藏分 我方 ${fmtNum(s.avgAllyElo)} / 敌方 ${fmtNum(s.avgEnemyElo)}")
            InfoLine("平均匹配分 我方 ${fmtNum(s.avgAllyMatch)} / 敌方 ${fmtNum(s.avgEnemyMatch)}")
            s.avgDurationSecs?.let { InfoLine("平均对局时长 ${fmtDur(it)}") }
        }
    }
}

@Composable
private fun InfoLine(text: String) {
    Text(text, fontSize = 13.sp)
}

@Composable
private fun DayRow(d: DayStat) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(shortDate(d.date).ifEmpty { d.date }, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Text("${d.games} 局 · ${d.wins} 胜 ${d.losses} 负 · 真人/人机 ${d.humanGames}/${d.aiGames}", fontSize = 12.sp)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("${d.eloFirst?.let { Math.round(it).toString() } ?: "—"} → ${d.eloLast?.let { Math.round(it).toString() } ?: "—"}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text("平均卡顿 ${String.format("%.0f", d.avgStuck)} 次", fontSize = 11.sp, color = MaterialTheme.colorScheme.outline)
            }
        }
    }
}

@Composable
private fun ResultBadge(win: Boolean?) {
    val text = when (win) { true -> "胜"; false -> "负"; null -> "—" }
    val bg = when (win) { true -> Color(0xFF1F7A5C); false -> Color(0xFFB3453B); null -> Color(0xFF7A7A7A) }
    BoxedBadge(text, bg)
}

@Composable
private fun BoxedBadge(text: String, bg: Color) {
    Card(colors = CardDefaults.cardColors(containerColor = bg)) {
        Text(text, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MatchCard(m: Match, myGuid: String) {
    var expanded by remember(m.seq) { mutableStateOf(false) }
    var heroDialogId by remember(m.seq) { mutableStateOf<String?>(null) }
    val (allyElo, enemyElo) = remember(m.seq) { teamElo(m) }
    Card(modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded }) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("第 ${m.seq} 局", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Spacer(Modifier.width(8.dp))
                ResultBadge(m.win)
                Spacer(Modifier.weight(1f))
                Text(
                    (if (m.date.isNotEmpty()) shortDate(m.date) + " " else "") + m.time.take(8),
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.outline,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("时长 ${m.durationSecs?.let { fmtDur(it) } ?: "—"} · 英雄 ", fontSize = 13.sp)
                if (m.heroId != null) {
                    Text(
                        HeroNames.display(m.heroId) + " ›",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                        textDecoration = TextDecoration.Underline,
                        modifier = Modifier.clickable { heroDialogId = m.heroId },
                    )
                } else {
                    Text("—", fontSize = 13.sp)
                }
            }
            if (m.bans.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text("Ban", fontSize = 12.sp, color = MaterialTheme.colorScheme.outline)
                    m.bans.forEach { id ->
                        Text(
                            HeroNames.short(id),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.primary,
                            textDecoration = TextDecoration.Underline,
                            modifier = Modifier.clickable { heroDialogId = id },
                        )
                    }
                }
            }
            Text("隐藏分 ${fmtNum(m.me()?.elo())} · 我方均 ${fmtNum(allyElo)} · 敌方均 ${fmtNum(enemyElo)}", fontSize = 13.sp)
            Text(
                "KCP 卡顿 ${m.net.count} 次 / ${String.format("%.1f", m.net.totalMs / 1000.0)} s" +
                    (if (m.net.rttN > 0) " · RTT均值 ${String.format("%.0f", m.net.rttSum / m.net.rttN)} / 峰值 ${String.format("%.0f", m.net.rttMax)} ms" else "") +
                    (if (m.matchWaitSecs != null) " · 匹配 ${String.format("%.0f", m.matchWaitSecs)} s（取消 ${m.matchCancels}）" else ""),
                fontSize = 12.sp,
            )
            Text("信号 ${m.signals ?: "—"} · 打字 ${if (m.typeMsgs > 0) "${m.typeMsgs} 条/${m.typeChars} 字" else "—"} · 投降 ${m.surrenderRounds} 轮", fontSize = 12.sp, color = MaterialTheme.colorScheme.outline)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(if (expanded) "收起" else "展开详情", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.weight(1f))
                ShareMatchButton(m, myGuid)
            }

            if (expanded) {
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                Text("战斗服 ${m.battleIp}:${m.gatePort} · cid ${m.cid} · subid ${m.subid}", fontSize = 12.sp)
                Text("实例 ${m.serverName} · 地图 ${m.mapName} (match_id ${m.matchId})", fontSize = 12.sp)
                Text("加载 ${m.loadSecs?.let { String.format("%.1f", it) } ?: "—"} s · 热状态 ${m.thermalMax ?: "—"} 级" +
                    (if (m.closeReasons.isNotEmpty()) " · 异常断连 ${m.closeReasons.size} 次 · 正常 ${m.closeNormal} 次" else " · 断连正常 ${m.closeNormal} 次"), fontSize = 12.sp)
                m.fps?.let { f ->
                    Text("加载 FPS 平均 ${String.format("%.0f", f.avg)} / 中位 ${String.format("%.0f", f.med)} · jank ${String.format("%.1f", f.jank)}% · freeze ${String.format("%.1f", f.freeze)}% · 最差单帧 ${String.format("%.0f", f.longest)} ms", fontSize = 12.sp)
                }
                if (m.quickChat.isNotEmpty()) {
                    Text("快捷语 ${m.quickChat.joinToString(" ") { "${it.first}×${it.second}" }}", fontSize = 12.sp)
                }
                if (m.natMap.isNotEmpty()) {
                    Text("中继节点 ${m.natMap.joinToString(" · ") { "${it.first} ${it.second}" }}", fontSize = 12.sp)
                }
                val pos = eloPosition(m, myGuid)
                Text(
                    "定位：我 ${fmtNum(pos.mine)} / 队伍均 ${fmtNum(pos.teamMean)} / 敌方均 ${fmtNum(pos.enemyMean)} / 全桌均 ${fmtNum(pos.tableMean)} / 敌方最弱 ${fmtNum(pos.enemyMin)}" +
                        if (pos.notWeakerThanEnemyMin == true) " ✓" else "",
                    fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                )

                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                TeamBlock("我方", m.allies, myGuid)
                TeamBlock("敌方", m.enemies, myGuid)
            }
        }
    }
    heroDialogId?.let { id -> HeroDetailDialog(heroId = id, onDismiss = { heroDialogId = null }) }
}

@Composable
private fun TeamBlock(title: String, players: List<Player>, myGuid: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
        players.forEach { p ->
            val mine = p.guid == myGuid
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                PlayerAvatar(p.iconUrl, p.name, 38.dp)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        (if (mine) "▶ " else "") + p.name + if (p.isRobot) "（人机）" else "",
                        fontWeight = if (mine) FontWeight.Bold else FontWeight.Normal,
                        fontSize = 13.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "段位 ${p.rankLevel?.toInt() ?: "—"} · 段位分 ${fmtNum(p.rankScore)} · 匹配分 ${fmtNum(p.matchScore)} · 实验 ${p.expTags()}" +
                            (if (p.groupGuid.isNotEmpty() && p.rated()) " · 组队" else ""),
                        fontSize = 10.sp, color = MaterialTheme.colorScheme.outline,
                    )
                }
                Text("隐藏分 ${fmtNum(p.modelRankElo)}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun ProblemsCard(problems: List<String>) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("解析告警（${problems.size}）", fontWeight = FontWeight.Bold, fontSize = 13.sp)
            problems.take(12).forEach { Text("· $it", fontSize = 11.sp) }
        }
    }
}

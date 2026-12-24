package com.gukashare.pajlog.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gukashare.pajlog.BuildConfig
import com.gukashare.pajlog.data.AppSettingsStore
import com.gukashare.pajlog.data.CacheManager
import com.gukashare.pajlog.data.HeroDetailsRepository
import com.gukashare.pajlog.data.HeroRankRepository
import com.gukashare.pajlog.data.UpdateCenter
import com.gukashare.pajlog.data.UpdateProxy

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val settings = AppSettingsStore.state
    val update = UpdateCenter.state
    var cacheBytes by remember { mutableStateOf(CacheManager.cacheSizeBytes(context)) }
    var showThanks by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        cacheBytes = CacheManager.cacheSizeBytes(context)
        // 从系统「安装未知应用」设置返回后刷新可见状态；如已下载更新可继续点按钮安装。
        if (UpdateCenter.state.downloadedFile != null) UpdateCenter.showDialog()
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("设置", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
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
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SettingsSectionTitle(Icons.Default.SystemUpdate, "更新")
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.CloudDownload, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("启动时检查并下载更新", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text(
                                "启动时检查 GitHub Release；有新版本时提示下载并安装",
                                fontSize = 11.sp, color = MaterialTheme.colorScheme.outline,
                            )
                        }
                        Switch(
                            checked = settings.autoCheckUpdates,
                            onCheckedChange = { AppSettingsStore.setAutoCheckUpdates(it) },
                        )
                    }
                    HorizontalDivider()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Public, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("更新下载通道", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text(
                                "直连失败时可切换 gh-proxy（经 gh-proxy.com 中转 GitHub 下载）",
                                fontSize = 11.sp, color = MaterialTheme.colorScheme.outline,
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = settings.updateProxy == UpdateProxy.DIRECT,
                            onClick = { AppSettingsStore.setUpdateProxy(UpdateProxy.DIRECT) },
                            label = { Text("直连 GitHub", fontSize = 12.sp) },
                            leadingIcon = { Icon(Icons.Default.Public, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        )
                        FilterChip(
                            selected = settings.updateProxy == UpdateProxy.GH_PROXY,
                            onClick = { AppSettingsStore.setUpdateProxy(UpdateProxy.GH_PROXY) },
                            label = { Text("gh-proxy", fontSize = 12.sp) },
                            leadingIcon = { Icon(Icons.Default.Cloud, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { UpdateCenter.check(silent = false) },
                            enabled = !update.checking && !update.downloading,
                        ) {
                            if (update.checking) {
                                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                            Spacer(Modifier.width(6.dp))
                            Text(if (update.checking) "检查中…" else "检查更新")
                        }
                        if (update.downloadedFile != null) {
                            OutlinedButton(onClick = { UpdateCenter.installDownloaded(context) }) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("安装更新")
                            }
                        }
                    }
                    if (update.downloading) {
                        LinearProgressIndicator(
                            progress = { update.progress },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            "正在下载 v${update.info?.version ?: ""}… ${(update.progress * 100).toInt()}%",
                            fontSize = 11.sp, color = MaterialTheme.colorScheme.primary,
                        )
                        TextButton(onClick = { UpdateCenter.showDialog() }) {
                            Text("显示下载进度", fontSize = 12.sp)
                        }
                    }
                    if (update.downloadedFile != null && !update.downloading) {
                        Text(
                            "更新包已下载（v${update.info?.version ?: "?"}），点「安装更新」打开系统安装器。",
                            fontSize = 11.sp, color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    update.error?.let { err ->
                        Text("更新失败：$err", fontSize = 11.sp, color = MaterialTheme.colorScheme.error)
                    }
                    Text("当前版本 v${BuildConfig.VERSION_NAME}（${BuildConfig.VERSION_CODE}）", fontSize = 11.sp, color = MaterialTheme.colorScheme.outline)
                }
            }

            SettingsSectionTitle(Icons.Default.Palette, "主题色设置")
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(10.dp))
                        Text("主题色", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    }
                    ThemeSeedChips(
                        selectedKey = settings.themeKey,
                        onSelect = { AppSettingsStore.setThemeKey(it) },
                    )
                    HorizontalDivider()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Material3 主题（动态取色）", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text(
                                "Android 12+ 跟随壁纸/系统主题色；关闭时使用上面的主题色",
                                fontSize = 11.sp, color = MaterialTheme.colorScheme.outline,
                            )
                        }
                        Switch(
                            checked = settings.materialYou,
                            enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
                            onCheckedChange = { AppSettingsStore.setMaterialYou(it) },
                        )
                    }
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                        Text("当前系统低于 Android 12，无法使用 Material3 动态取色。", fontSize = 11.sp, color = MaterialTheme.colorScheme.outline)
                    }
                }
            }

            SettingsSectionTitle(Icons.Default.Storage, "缓存管理")
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Storage, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("缓存大小", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text("分享图、已下载的更新包等临时文件；清理时同时清空内存缓存", fontSize = 11.sp, color = MaterialTheme.colorScheme.outline)
                        }
                        Text(
                            CacheManager.formatSize(cacheBytes),
                            fontWeight = FontWeight.Bold, fontSize = 16.sp, color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            val ok = CacheManager.clearFileCache(context)
                            AvatarCache.clearMemory()
                            HeroDetailsRepository.clearCache()
                            HeroRankRepository.clearCache()
                            UpdateCenter.onCacheCleared()
                            cacheBytes = CacheManager.cacheSizeBytes(context)
                            Toast.makeText(
                                context,
                                if (ok) "缓存已清理" else "部分缓存文件未能删除，请稍后重试",
                                Toast.LENGTH_SHORT,
                            ).show()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Default.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("清理缓存")
                    }
                }
            }

            SettingsSectionTitle(Icons.Default.Code, "GitHub 页面")
            Card(Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse(UpdateCenter.REPO_URL))
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                        }
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Default.Code, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("GitHub 页面", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text("GukashaRe/paj-match-report-Android", fontSize = 11.sp, color = MaterialTheme.colorScheme.outline)
                    }
                    Icon(Icons.Default.OpenInNew, contentDescription = "在浏览器打开 GitHub 页面")
                }
            }

            SettingsSectionTitle(Icons.Default.Info, "关于")
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("平安京对局档案", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text("版本 v${BuildConfig.VERSION_NAME} · 非官方个人复盘工具", fontSize = 11.sp, color = MaterialTheme.colorScheme.outline)
                        }
                    }
                    HorizontalDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showThanks = true }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Default.Favorite, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("鸣谢名单", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text("开源库、数据来源与贡献者", fontSize = 11.sp, color = MaterialTheme.colorScheme.outline)
                        }
                        Icon(Icons.Default.ChevronRight, contentDescription = "查看鸣谢名单")
                    }
                    Text(
                        "本项目与网易/《决战！平安京》官方无关；数据和素材版权归原权利人所有。",
                        fontSize = 10.5.sp, color = MaterialTheme.colorScheme.outline,
                    )
                }
            }
            Spacer(Modifier.size(8.dp))
        }
    }

    if (showThanks) {
        ThanksDialog(onDismiss = { showThanks = false })
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ThemeSeedChips(selectedKey: String, onSelect: (String) -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        ThemeSeeds.forEach { seed ->
            FilterChip(
                selected = selectedKey == seed.key,
                onClick = { onSelect(seed.key) },
                label = { Text(seed.label, fontSize = 12.sp) },
                leadingIcon = {
                    Box(
                        Modifier
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(seed.swatch)
                    )
                },
            )
        }
    }
}

@Composable
private fun SettingsSectionTitle(icon: ImageVector, title: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(top = 6.dp, start = 4.dp),
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(title, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = MaterialTheme.colorScheme.primary)
    }
}

private data class Credit(val name: String, val detail: String)

private val CREDITS = listOf(
    Credit("Shizuku / RikkaApps", "通过用户主动授权的 Shizuku UserService 只读读取本机游戏日志（不注入、不修改游戏）"),
    Credit("Jetpack Compose · AndroidX · Material Design", "界面、Material3 主题与 Material Icons 图标库"),
    Credit("Kotlin · kotlinx.coroutines", "应用语言与异步任务"),
    Credit("OkHttp", "访问官方公开数据、图片 CDN 与 GitHub Releases"),
    Credit("《决战！平安京》官方公开数据", "式神 / 灵咒 / 阴阳术 / 皮肤图片与胜率榜；版权归网易所有，本项目为非官方工具"),
    Credit("gh-proxy.com", "可选的 GitHub 下载加速通道（仅在用户选择 gh-proxy 时使用）"),
    Credit("项目作者与贡献者", "GukashaRe，以及所有提交 Issue / PR、反馈问题与提供建议的玩家"),
)

@Composable
private fun ThanksDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Favorite, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text("鸣谢名单") },
        text = {
            Column(
                Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CREDITS.forEach { c ->
                    Column {
                        Text(c.name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text(c.detail, fontSize = 12.sp, color = MaterialTheme.colorScheme.outline)
                    }
                }
                Text(
                    "以上排名不分先后。再次感谢所有让这个项目变得更好的开源作者、数据提供方与玩家。",
                    fontSize = 11.sp, color = MaterialTheme.colorScheme.outline,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("关闭")
            }
        },
    )
}

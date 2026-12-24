package com.gukashare.pajlog.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gukashare.pajlog.BuildConfig
import com.gukashare.pajlog.data.CacheManager
import com.gukashare.pajlog.data.UpdateCenter

/** 全局更新弹窗：发现新版本 / 下载进度 / 下载完成安装 / 更新失败 / 已是最新。 */
@Composable
fun UpdateDialog() {
    val state = UpdateCenter.state
    if (!state.dialogVisible) return
    val context = LocalContext.current
    val info = state.info
    val downloaded = state.downloadedFile
    val dismiss = { UpdateCenter.dismissDialog() }

    when {
        state.downloading -> {
            AlertDialog(
                onDismissRequest = {},
                icon = { Icon(Icons.Default.CloudDownload, contentDescription = null) },
                title = { Text("正在下载更新", fontWeight = FontWeight.Bold) },
                text = {
                    Column {
                        Text(
                            "v${info?.version ?: ""} 正在下载… ${(state.progress * 100).toInt()}%",
                            fontSize = 13.sp,
                        )
                        Spacer(Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { state.progress },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "下载完成后会提示安装；可隐藏此窗口，下载会在后台继续。",
                            fontSize = 11.sp, color = MaterialTheme.colorScheme.outline,
                        )
                    }
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(onClick = dismiss) { Text("隐藏") }
                },
            )
        }

        downloaded != null -> {
            AlertDialog(
                onDismissRequest = dismiss,
                icon = { Icon(Icons.Default.SystemUpdate, contentDescription = null) },
                title = { Text("更新已下载", fontWeight = FontWeight.Bold) },
                text = {
                    Column {
                        Text("v${info?.version ?: ""} 已下载完成，点击下方按钮打开系统安装器。", fontSize = 13.sp)
                        if (state.error != null) {
                            Spacer(Modifier.height(8.dp))
                            Text(state.error, fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "首次安装可能需要允许「安装未知应用」；授权后返回再点一次安装。",
                            fontSize = 11.sp, color = MaterialTheme.colorScheme.outline,
                        )
                    }
                },
                confirmButton = {
                    Button(onClick = { UpdateCenter.installDownloaded(context) }) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("安装更新")
                    }
                },
                dismissButton = { TextButton(onClick = dismiss) { Text("稍后") } },
            )
        }

        state.error != null -> {
            AlertDialog(
                onDismissRequest = dismiss,
                icon = { Icon(Icons.Default.ErrorOutline, contentDescription = null) },
                title = { Text("更新失败", fontWeight = FontWeight.Bold) },
                text = {
                    Column {
                        Text(state.error, fontSize = 13.sp)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "检查网络后重试；直连失败时可在设置里切换下载通道为 gh-proxy。",
                            fontSize = 11.sp, color = MaterialTheme.colorScheme.outline,
                        )
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        if (info != null && state.downloadedFile == null) UpdateCenter.downloadUpdate()
                        else UpdateCenter.check(silent = false)
                    }) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("重试")
                    }
                },
                dismissButton = { TextButton(onClick = dismiss) { Text("关闭") } },
            )
        }

        info != null -> {
            AlertDialog(
                onDismissRequest = dismiss,
                icon = { Icon(Icons.Default.SystemUpdate, contentDescription = null) },
                title = { Text("发现新版本 ${info.tag}", fontWeight = FontWeight.Bold) },
                text = {
                    Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                        Text(
                            "当前版本 v${BuildConfig.VERSION_NAME} → 新版本 v${info.version}",
                            fontWeight = FontWeight.SemiBold, fontSize = 13.sp,
                        )
                        if (info.sizeBytes > 0) {
                            Text(
                                "安装包 ${CacheManager.formatSize(info.sizeBytes)} · 下载通道 ${com.gukashare.pajlog.data.AppSettingsStore.state.updateProxy.label}",
                                fontSize = 11.sp, color = MaterialTheme.colorScheme.outline,
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(info.notes.ifBlank { "（该版本没有填写更新说明）" }, fontSize = 12.sp)
                    }
                },
                confirmButton = {
                    Button(onClick = { UpdateCenter.downloadUpdate() }) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("下载更新")
                    }
                },
                dismissButton = { TextButton(onClick = dismiss) { Text("稍后") } },
            )
        }

        state.message != null -> {
            AlertDialog(
                onDismissRequest = dismiss,
                icon = { Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                title = { Text("检查更新", fontWeight = FontWeight.Bold) },
                text = { Text(state.message, fontSize = 13.sp) },
                confirmButton = { TextButton(onClick = dismiss) { Text("知道了") } },
                dismissButton = {
                    TextButton(onClick = { UpdateCenter.openReleasePage(context) }) { Text("GitHub 发布页") }
                },
            )
        }
    }
}

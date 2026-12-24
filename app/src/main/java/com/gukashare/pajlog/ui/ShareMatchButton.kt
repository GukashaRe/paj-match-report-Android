package com.gukashare.pajlog.ui

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.ui.Alignment
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gukashare.pajlog.parse.Match
import com.gukashare.pajlog.share.ShareImageExporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 对局卡片上的「分享图」按钮：
 * 在 IO 线程渲染脱敏 PNG（缓存到 cache/share/），然后用系统分享面板 ACTION_SEND 分享到社交 App。
 */
@Composable
fun ShareMatchButton(match: Match, myGuid: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember(match.seq) { mutableStateOf(false) }

    fun launchShare() {
        if (busy) return
        busy = true
        scope.launch {
            val outcome = withContext(Dispatchers.IO) {
                runCatching { ShareImageExporter.save(context, match, myGuid) }
            }
            busy = false
            outcome.onSuccess { file ->
                try {
                    val send = ShareImageExporter.buildSendIntent(context, file)
                    val chooser = Intent.createChooser(send, "分享对局图到…").apply {
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(chooser)
                } catch (t: Throwable) {
                    Toast.makeText(
                        context,
                        "无法打开分享面板：${t.message ?: "没有可用的分享应用"}",
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }.onFailure { t ->
                Toast.makeText(
                    context,
                    "生成分享图失败：${t.message ?: "未知错误"}",
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = !busy) { launchShare() }
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (busy) {
            CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
        } else {
            Icon(
                Icons.Default.Share,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(15.dp),
            )
        }
        Spacer(Modifier.width(4.dp))
        Text(
            if (busy) "生成中…" else "分享图",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

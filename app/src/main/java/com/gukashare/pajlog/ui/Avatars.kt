package com.gukashare.pajlog.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * 玩家头像加载（零依赖：HttpURLConnection + BitmapFactory）。
 *
 * 日志里 `players_info[guid].icon` 有两种值：
 *   * 字符串：玩家自定义头像的 URL（moba.fp.ps.netease.com 的 http 图片）
 *   * 数字：默认头像 id，没有 URL —— 这时用昵称首字占位
 *
 * 只有 http 图片加载会联网（manifest 已声明 INTERNET，并且 network_security_config
 * 只允许该域名的明文访问）；日志与解析结果永远不离开本机。
 */
object AvatarCache {
    private val cache = object : LruCache<String, Bitmap>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    /** 失败过的 URL（负数缓存），避免在列表滚动时反复请求 */
    private val failed = HashSet<String>()

    fun peek(url: String): Bitmap? = cache.get(url)
    fun hasFailed(url: String): Boolean = synchronized(failed) { failed.contains(url) }

    suspend fun load(url: String): Bitmap? = withContext(Dispatchers.IO) {
        cache.get(url)?.let { return@withContext it }
        if (hasFailed(url)) return@withContext null
        val bmp = try {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 10000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) paj-log")
                setRequestProperty("Accept", "image/*")
            }
            try {
                if (conn.responseCode in 200..299) {
                    conn.inputStream.use { BitmapFactory.decodeStream(it) }
                } else {
                    null
                }
            } finally {
                conn.disconnect()
            }
        } catch (_: Throwable) {
            null
        }
        if (bmp != null) cache.put(url, bmp) else synchronized(failed) { failed.add(url) }
        bmp
    }
}

/** 圆形头像：有 URL 且加载成功显示图片，否则（或加载中/失败）显示昵称首字。 */
@Composable
fun PlayerAvatar(url: String?, name: String, size: Dp = 38.dp) {
    var bitmap by remember(url) { mutableStateOf(url?.let { AvatarCache.peek(it) }) }

    LaunchedEffect(url) {
        if (url != null && bitmap == null && !AvatarCache.hasFailed(url)) {
            val loaded = AvatarCache.load(url)
            if (loaded != null) bitmap = loaded
        }
    }

    val bmp = bitmap
    Box(
        modifier = Modifier.size(size).clip(CircleShape).background(Color(0xFFDCE7E2)),
        contentAlignment = Alignment.Center,
    ) {
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "$name 的头像",
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(size),
            )
        } else {
            Text(
                name.take(1).ifEmpty { "?" },
                fontWeight = FontWeight.Bold,
                color = Color(0xFF35544B),
                fontSize = (size.value / 2.4f).sp,
            )
        }
    }
}

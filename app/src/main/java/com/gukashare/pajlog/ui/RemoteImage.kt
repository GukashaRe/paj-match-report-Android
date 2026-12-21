package com.gukashare.pajlog.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/**
 * 通用远程图片（式神大头照 / 技能图标 / 皮肤预览图）。
 *
 * 复用 AvatarCache 的 8MB LRU + 失败缓存，只在需要时联网（HTTPS CDN：yysmoba.fp.ps.netease.com）。
 * 没有 URL、加载中或失败时：显示 fallbackLabel 的首字（若提供），否则留空；
 * 调用方负责尺寸、圆角、背景色。
 */
@Composable
fun RemoteImage(
    url: String?,
    contentDescription: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Fit,
    fallbackLabel: String? = null,
    fallbackFontSize: TextUnit = 18.sp,
) {
    val key = url?.takeIf { it.isNotBlank() }
    var bitmap by remember(key) { mutableStateOf(key?.let { AvatarCache.peek(it) }) }
    LaunchedEffect(key) {
        if (key != null && bitmap == null && !AvatarCache.hasFailed(key)) {
            val loaded = AvatarCache.load(key)
            if (loaded != null) bitmap = loaded
        }
    }
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = contentDescription,
                contentScale = contentScale,
                modifier = Modifier.fillMaxSize(),
            )
        } else if (!fallbackLabel.isNullOrEmpty()) {
            Text(
                fallbackLabel.take(1),
                fontWeight = FontWeight.Bold,
                fontSize = fallbackFontSize,
                color = Color(0xFF35544B),
            )
        }
    }
}

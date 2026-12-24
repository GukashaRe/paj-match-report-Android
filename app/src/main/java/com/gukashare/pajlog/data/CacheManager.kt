package com.gukashare.pajlog.data

import android.content.Context
import java.util.Locale

/**
 * 应用缓存管理：cacheDir（分享图 PNG、更新 APK 临时包等）。
 *
 * 不触碰 filesDir / SharedPreferences / 游戏日志；图片和详情的内存 LRU 由对应 Repository.clearCache() 清。
 */
object CacheManager {
    fun cacheSizeBytes(context: Context): Long {
        val dir = context.applicationContext.cacheDir
        if (!dir.exists()) return 0L
        return try {
            dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        } catch (_: Throwable) {
            0L
        }
    }

    fun clearFileCache(context: Context): Boolean {
        val dir = context.applicationContext.cacheDir
        val children = dir.listFiles() ?: return true
        var ok = true
        children.forEach { child ->
            val deleted = try { child.deleteRecursively() } catch (_: Throwable) { false }
            if (!deleted) ok = false
        }
        return ok
    }

    fun formatSize(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024) return String.format(Locale.US, "%.2f MB", mb)
        return String.format(Locale.US, "%.2f GB", mb / 1024.0)
    }
}

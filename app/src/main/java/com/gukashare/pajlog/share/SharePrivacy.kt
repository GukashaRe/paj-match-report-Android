package com.gukashare.pajlog.share

/**
 * 分享图的昵称脱敏规则（纯 Kotlin，无 Android 依赖，便于单测）。
 *
 *   * 自己：完整显示（空白时显示“我”）
 *   * 其他玩家（包括人机）：空 → “匿名”；1 个字符 → “＊”；
 *     2 个及以上 → 只保留第 1 个字符，其余替换为“＊”（最多 3 个＊，更长加 …）
 *
 * 任何分享图渲染路径都必须调用这个函数，不要在其他地方直接拼接别人的原始昵称。
 */
object SharePrivacy {
    fun maskName(name: String, isMe: Boolean): String {
        val trimmed = name.trim()
        if (isMe) return trimmed.ifBlank { "我" }
        if (trimmed.isEmpty()) return "匿名"
        val cps = trimmed.codePoints().toArray()
        if (cps.size == 1) return "＊"
        val stars = "＊".repeat(minOf(cps.size - 1, 3)) + if (cps.size - 1 > 3) "…" else ""
        return String(cps, 0, 1) + stars
    }
}

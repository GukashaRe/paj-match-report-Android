package com.gukashare.pajlog.parse

/** 格式化与通用小工具（对应桌面版 util.rs）。 */

fun hmsToSecs(t: String): Double? {
    val p = t.split(":")
    if (p.size != 3) return null
    val h = p[0].toDoubleOrNull() ?: return null
    val m = p[1].toDoubleOrNull() ?: return null
    val s = p[2].toDoubleOrNull() ?: return null
    return h * 3600.0 + m * 60.0 + s
}

fun fmtDur(secs: Double): String {
    val total = Math.round(secs.coerceAtLeast(0.0))
    return "%02d:%02d".format(total / 60, total % 60)
}

/** 0 → "—"（与桌面版一致：0 分视为无数据） */
fun fmtNum(v: Double?): String {
    if (v == null || v == 0.0) return "—"
    return if (Math.abs(v - Math.round(v)) < 1e-9) Math.round(v).toString() else String.format("%.1f", v)
}

fun fmtSigned(v: Double): String =
    if (Math.abs(v - Math.round(v)) < 1e-9) String.format("%+d", Math.round(v)) else String.format("%+.1f", v)

fun fmtBytes(n: Long): String = when {
    n >= 1024 * 1024 -> String.format("%.1f MB", n / 1024.0 / 1024.0)
    n >= 1024 -> String.format("%.1f KB", n / 1024.0)
    else -> "$n B"
}

/** 2026-12-10 → 12-10 */
fun shortDate(d: String): String = if (d.length >= 10) d.substring(5) else d

fun mean(vals: List<Double>): Double? = if (vals.isEmpty()) null else vals.sum() / vals.size

/** 玩家列表的某个指标均值：排除人机、排除 0 分（同桌面版 util::collect） */
fun collectMean(players: List<Player>, f: (Player) -> Double?): Double? {
    val vals = players.asSequence().filter { it.rated() }.mapNotNull(f).filter { it != 0.0 }.toList()
    return mean(vals)
}

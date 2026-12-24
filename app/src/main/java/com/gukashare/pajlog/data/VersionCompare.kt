package com.gukashare.pajlog.data

/** 轻量语义版本比较（忽略前缀 v；按点分段取数字；缺失段按 0）。纯 Kotlin，便于单测。 */
object VersionCompare {
    fun compare(a: String, b: String): Int {
        val pa = parse(a)
        val pb = parse(b)
        for (i in 0 until maxOf(pa.size, pb.size)) {
            val x = pa.getOrElse(i) { 0 }
            val y = pb.getOrElse(i) { 0 }
            if (x != y) return x.compareTo(y)
        }
        return 0
    }

    fun isNewer(latest: String, current: String): Boolean = compare(latest, current) > 0

    private fun parse(v: String): List<Int> =
        v.trim().removePrefix("v").removePrefix("V")
            .substringBefore('-')
            .split('.')
            .map { part ->
                Regex("\\d+").find(part)?.value?.toIntOrNull() ?: 0
            }
}

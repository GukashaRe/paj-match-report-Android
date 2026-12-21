package com.gukashare.pajlog.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle

/**
 * 官方技能描述里的富文本标记（保留在 assets/hero_details.json 中，由这里渲染）：
 *
 *   #cRRGGBB[文字]      括号里的文字着色（式神名/术语等）
 *   #cRRGGBB文字#n      直到 #n 的文字着色（官方也会连续重复 #c 形成嵌套，用栈处理）
 *   #r                   换行
 *   #n                   结束当前颜色
 *
 * 官方色值面向游戏内深色背景；浅色主题下换成同色系较深的可读色，深色主题下换成较亮的对应色。
 * 例：法术伤害（#9e45fa）→ 紫色；物理伤害（#ff3636）→ 红色；回复（#228734）→ 绿色。
 * 其他少量非颜色标记（#G/#P/#W、#[文字]）会被安全忽略，不会显示成原文。
 */
fun heroMarkup(raw: String, dark: Boolean): AnnotatedString {
    val b = AnnotatedString.Builder()
    val stack = ArrayDeque<Color?>()
    var i = 0
    val n = raw.length

    fun emit(text: String) {
        if (text.isEmpty()) return
        val color = stack.lastOrNull()
        if (color != null) {
            b.pushStyle(SpanStyle(color = color))
            b.append(text)
            b.pop()
        } else {
            b.append(text)
        }
    }

    while (i < n) {
        if (raw[i] != '#') {
            emit(raw[i].toString())
            i++
            continue
        }
        if (raw.startsWith("#r", i)) {
            b.append('\n')
            i += 2
            continue
        }
        if (raw.startsWith("#n", i)) {
            if (stack.isNotEmpty()) stack.removeLast()
            i += 2
            continue
        }
        if (raw.startsWith("#c", i) && i + 8 <= n) {
            val hex = raw.substring(i + 2, i + 8)
            if (hex.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) {
                val color = heroPaletteColor(hex, dark)
                i += 8
                if (i < n && raw[i] == '[') {
                    val end = raw.indexOf(']', i + 1)
                    if (end > i) {
                        b.pushStyle(SpanStyle(color = color))
                        b.append(raw.substring(i + 1, end))
                        b.pop()
                        i = end + 1
                        // 括号式着色后官方常跟一个 #n，它是该括号片段的结束符，不应弹出外层颜色
                        if (raw.startsWith("#n", i)) i += 2
                        continue
                    }
                }
                stack.addLast(color)
                continue
            }
        }
        // 其他少量官方标记：#G/#P/#W/#Y/#R/#B（无颜色定义，压入当前颜色以匹配后续 #n）
        // 以及 #[文字]（保留文字，忽略样式）。
        if (i + 1 < n) {
            val nx = raw[i + 1]
            if (nx == '[') {
                val end = raw.indexOf(']', i + 2)
                if (end > i) {
                    emit(raw.substring(i + 2, end))
                    i = end + 1
                    if (raw.startsWith("#n", i)) i += 2
                    continue
                }
            } else if (nx in "GPWYRB") {
                stack.addLast(stack.lastOrNull())
                i += 2
                continue
            }
        }
        emit("#")
        i++
    }
    return b.toAnnotatedString()
}

// 官方 13 种颜色 → 浅色主题下较深的同色系
private val LIGHT_PALETTE: Map<String, Color> = mapOf(
    "ff3636" to Color(0xFFD92D20), // 物理伤害（红）
    "9e45fa" to Color(0xFF7C3AED), // 法术伤害（紫）
    "ff5579" to Color(0xFFC2185B), // 式神名 / 技能术语
    "228734" to Color(0xFF15803D), // 回复 / 生命值（绿）
    "ae7409" to Color(0xFFA16207), // 控制效果（金棕）
    "0066cc" to Color(0xFF1D4ED8), // 增益（蓝）
    "e8830e" to Color(0xFFC2410C),
    "e350b4" to Color(0xFFDB2777), // 真实伤害（粉）
    "ffe970" to Color(0xFFA16207),
    "b82a2f" to Color(0xFFB91C1C),
    "35c6e7" to Color(0xFF0E7490),
    "e7ad2f" to Color(0xFFB45309),
    "a61fe4" to Color(0xFF7E22CE),
)

// 官方 13 种颜色 → 深色主题下较亮的同色系
private val DARK_PALETTE: Map<String, Color> = mapOf(
    "ff3636" to Color(0xFFFF6B6B),
    "9e45fa" to Color(0xFFB794F4),
    "ff5579" to Color(0xFFFF7A9A),
    "228734" to Color(0xFF4ADE80),
    "ae7409" to Color(0xFFF6C453),
    "0066cc" to Color(0xFF60A5FA),
    "e8830e" to Color(0xFFFDBA74),
    "e350b4" to Color(0xFFF472B6),
    "ffe970" to Color(0xFFFDE047),
    "b82a2f" to Color(0xFFF87171),
    "35c6e7" to Color(0xFF67E8F9),
    "e7ad2f" to Color(0xFFFCD34D),
    "a61fe4" to Color(0xFFC084FC),
)

private fun heroPaletteColor(hex: String, dark: Boolean): Color {
    val key = hex.lowercase()
    return (if (dark) DARK_PALETTE else LIGHT_PALETTE)[key]
        ?: if (dark) Color(0xFFE6E1E5) else Color(0xFF3C3A3E)
}

package com.gukashare.pajlog.parse

/**
 * 日志里的值是 Python 字面量（形如 {'cid': 'cc1', 'faction_players': [[...]]}），不是 JSON：
 * 用单引号、True/False/None、允许整数键。这里的解析器只覆盖日志里实际出现的子集，
 * 行为与桌面版 paj-match-report 的 pyval.rs 对齐：
 *   - dict / list / 字符串 / 数字 / True,False,None（也接受 true,false,null,nil）
 *   - \n \t \r \uXXXX 转义
 *   - 解析失败抛 IllegalArgumentException，外层会忽略这条记录而不是崩溃
 */
sealed class PV {
    data class S(val value: String) : PV()
    data class N(val value: Double) : PV()
    data class B(val value: Boolean) : PV()
    object Nil : PV()
    data class Arr(val items: List<PV>) : PV()
    data class Obj(val entries: LinkedHashMap<String, PV>) : PV()
}

fun PV.asStr(): String? = (this as? PV.S)?.value
fun PV.asNum(): Double? = (this as? PV.N)?.value
fun PV.asBool(): Boolean? = (this as? PV.B)?.value
fun PV.asArr(): List<PV>? = (this as? PV.Arr)?.items

fun PV.get(key: String): PV? = (this as? PV.Obj)?.entries?.get(key)
fun PV.strOr(key: String, default: String): String = get(key)?.asStr() ?: default
fun PV.numOr(key: String): Double? = get(key)?.asNum()
fun PV.boolOr(key: String, default: Boolean): Boolean = get(key)?.asBool() ?: default

private fun PV.keyString(): String = when (this) {
    is PV.S -> value
    is PV.N -> if (value == Math.floor(value)) value.toLong().toString() else value.toString()
    is PV.B -> if (value) "true" else "false"
    PV.Nil -> "None"
    else -> ""
}

class PyParser(private val s: String) {
    private var i = 0

    fun parse(): PV {
        skipWs()
        if (i >= s.length) fail("意外的输入结束")
        return when (val c = s[i]) {
            '{' -> parseDict()
            '[' -> parseList()
            '\'', '"' -> PV.S(parseString())
            else -> if (c == '-' || c == '+' || c.isDigit()) parseNumber() else parseWord()
        }
    }

    private fun peek(): Char? = if (i < s.length) s[i] else null

    private fun skipWs() {
        while (i < s.length && (s[i] == ' ' || s[i] == '\t' || s[i] == '\r' || s[i] == '\n')) i++
    }

    private fun parseString(): String {
        val quote = peek() ?: fail("字符串缺少引号")
        i++
        val out = StringBuilder()
        while (true) {
            val c = peek() ?: fail("字符串未闭合")
            i++
            if (c == quote) return out.toString()
            if (c == '\\') {
                val e = peek() ?: fail("转义未闭合")
                i++
                when (e) {
                    'n' -> out.append('\n')
                    't' -> out.append('\t')
                    'r' -> out.append('\r')
                    'u' -> {
                        var code = 0
                        repeat(4) {
                            val h = peek() ?: fail("\\u 转义不完整")
                            i++
                            val d = h.digitToIntOrNull(16) ?: fail("\\u 转义非法")
                            code = code * 16 + d
                        }
                        out.append(code.toChar())
                    }
                    else -> out.append(e)
                }
            } else {
                out.append(c)
            }
        }
    }

    private fun parseNumber(): PV {
        val start = i
        if (peek() == '+' || peek() == '-') i++
        while (i < s.length) {
            val c = s[i]
            if (c.isDigit() || c == '.' || c == 'e' || c == 'E' || c == '+' || c == '-') i++ else break
        }
        val text = s.substring(start, i)
        val d = text.toDoubleOrNull() ?: fail("无法解析数字: $text")
        return PV.N(d)
    }

    private fun parseWord(): PV {
        val start = i
        while (i < s.length) {
            val c = s[i]
            if (c.isLetterOrDigit() || c == '_' || c == '-') i++ else break
        }
        return when (val w = s.substring(start, i)) {
            "True", "true" -> PV.B(true)
            "False", "false" -> PV.B(false)
            "None", "null", "nil" -> PV.Nil
            "" -> fail("出现空标识符")
            else -> PV.S(w)
        }
    }

    private fun parseList(): PV {
        i++ // [
        val items = ArrayList<PV>()
        while (true) {
            skipWs()
            when (val c = peek()) {
                null -> fail("列表未闭合")
                ']' -> { i++; return PV.Arr(items) }
                else -> {
                    items.add(parse())
                    skipWs()
                    if (peek() == ',') i++
                }
            }
        }
    }

    private fun parseDict(): PV {
        i++ // {
        val entries = LinkedHashMap<String, PV>()
        while (true) {
            skipWs()
            when (val c = peek()) {
                null -> fail("字典未闭合")
                '}' -> { i++; return PV.Obj(entries) }
                else -> {
                    val key = parse().keyString()
                    skipWs()
                    if (peek() != ':') fail("字典键 $key 后缺少冒号")
                    i++
                    entries[key] = parse()
                    skipWs()
                    if (peek() == ',') i++
                }
            }
        }
    }

    private fun fail(msg: String): Nothing = throw IllegalArgumentException(msg)
}

/** 便捷入口：解析日志里的一整段 Python 字面量；不合法返回 null。 */
fun parseLiteralOrNull(text: String): PV? = try {
    PyParser(text).parse()
} catch (_: RuntimeException) {
    null
}

package com.gukashare.pajlog.parse

/** 与桌面版 model.rs 对齐的数据模型（字段命名略有风格化，语义相同）。 */
data class Player(
    var guid: String = "",
    var name: String = "",
    var isRobot: Boolean = false,
    var rankLevel: Double? = null,
    var rankScore: Double? = null,
    var matchScore: Double? = null,
    var modelRankElo: Double? = null,
    var amendedScore: Double? = null,
    /** 头像 URL：players_info.icon 为字符串时才有；数字是默认头像 id */
    var iconUrl: String? = null,
    var groupGuid: String = "",
    // 实验分组
    var isSupai: Boolean? = null,
    var fixedAiFaction: Long? = null,
    var lose3Prob: Double = 0.0,
    var protoGroup: Long? = null,
    var huiliu: Boolean? = null,
    var isMe: Boolean = false,
) {
    /** 隐藏分；0 或空视为无数据 */
    fun elo(): Double? = modelRankElo?.takeIf { it > 0.0 }

    fun rated(): Boolean = !isRobot

    /** 实验组缩写：S=supai / L=连败补偿 / H=回流 / P<n>=proto 组 */
    fun expTags(): String {
        if (isRobot) return "—"
        val sb = StringBuilder()
        if (isSupai == true) sb.append('S')
        if (lose3Prob > 0.0) sb.append('L')
        if (huiliu == true) sb.append('H')
        protoGroup?.let { sb.append("P").append(it) }
        return if (sb.isEmpty()) "—" else sb.toString()
    }
}

data class NetStat(
    var count: Int = 0,
    var totalMs: Double = 0.0,
    var maxMs: Double = 0.0,
    var rttSum: Double = 0.0,
    var rttN: Int = 0,
    var rttMax: Double = 0.0,
)

data class FpsStat(
    val avg: Double = 0.0,
    val med: Double = 0.0,
    val longest: Double = 0.0,
    val jank: Double = 0.0,
    val freeze: Double = 0.0,
)

data class Conn(
    val time: String,
    val secs: Double,
    val date: String,
    val from: String,
    val to: String,
)

data class Match(
    var seq: Int = 0,
    var time: String = "",
    var secs: Double = 0.0,
    var endSecs: Double = Double.POSITIVE_INFINITY,

    // 服务器档案
    var cid: String = "?",
    var subid: String = "—",
    var serverName: String = "?",
    var battleIp: String = "?",
    var gateIp: String = "?",
    var gatePort: String = "—",
    var mapName: String = "?",
    var matchId: String = "—",
    var mapGuid: String = "",
    var source: String = "",
    var date: String = "",
    var natMap: List<Pair<String, String>> = emptyList(),

    // 局内身份
    var myGuid: String = "",
    var allies: List<Player> = emptyList(),
    var enemies: List<Player> = emptyList(),
    var allyFaction: Int = 1,
    var thisFaction: Long? = null,

    // 时间线
    var overTime: String? = null,
    var overTimeSecs: Double? = null,
    var durationSecs: Double? = null,
    var loadSecs: Double? = null,
    var win: Boolean? = null,
    var heroId: String? = null,
    var bans: MutableList<String> = mutableListOf(),

    // 网络
    var connects: List<Conn> = emptyList(),
    var reconnectTargets: List<Conn> = emptyList(),
    var closeReasons: MutableList<String> = mutableListOf(),
    var closeNormal: Int = 0,
    var net: NetStat = NetStat(),
    var useKcp: Boolean = false,
    var localIp: String = "",
    var network: String = "",

    // 体验 / 交流
    var fps: FpsStat? = null,
    var thermalMax: Long? = null,
    var signals: Long? = null,
    var quickChat: List<Pair<String, Long>> = emptyList(),
    var surrenderRounds: Int = 0,
    var surrenderMaxVotes: Long? = null,
    var typeMsgs: Int = 0,
    var typeChars: Int = 0,

    // 匹配阶段
    var matchWaitSecs: Double? = null,
    var matchCancels: Int = 0,
) {
    /** 敌方全部是人机（桌面版 is_ai_game 的口径） */
    fun isAiGame(): Boolean = enemies.isNotEmpty() && enemies.all { it.isRobot }

    fun me(): Player? = (allies + enemies).firstOrNull { it.guid == myGuid }
        ?: (allies + enemies).firstOrNull { it.isMe }
}

data class ScanResult(
    val matches: List<Match>,
    val conns: List<Conn>,
    val problems: List<String>,
)

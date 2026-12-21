package com.gukashare.pajlog.parse

/**
 * 赛前快照：从一条 `Recieve CombatGameStart` 日志行里解析出双方 10 人的基础信息。
 *
 * 只读本机日志、不做任何战术判断，只把日志里已有的字段（段位/分数/组队/实验组/位置倾向）
 * 和几个最简单的数字汇总理出来，供悬浮窗在本机显示。
 */
data class PreMatchPlayer(
    val guid: String,
    val name: String,
    val isRobot: Boolean,
    val isMe: Boolean,
    val ally: Boolean,
    val rankLevel: Double?,
    val rankScore: Double?,
    val matchScore: Double?,
    val modelRankElo: Double?,
    val amendedScore: Double?,
    val groupGuid: String,
    /** 双排 / 三排 / 四排 / 五排，未组队为 "—" */
    val teamLabel: String,
    /** 实验组缩写：S / L / H / P<n> */
    val expTags: String,
    // —— 位置 / 补位相关字段（日志有就显示原始值）——
    val tendency: Double?,
    val tendencyMain: Double?,
    val tendencyUsed: Double?,
    val recommendPositions: List<Double>,
    val isFillIn: Boolean?,
)

data class PreMatchSnapshot(
    /** 日志时间戳（HH:MM:SS.mmm） */
    val time: String,
    val mapName: String,
    val mapGuid: String,
    val myGuid: String,
    val allies: List<PreMatchPlayer>,
    val enemies: List<PreMatchPlayer>,
    val allyAvgElo: Double?,
    val enemyAvgElo: Double?,
    val allyAvgMatch: Double?,
    val enemyAvgMatch: Double?,
    val myElo: Double?,
    /** 我方除我之外的队友隐藏分均值 */
    val teamMeanElo: Double?,
    /** 我的隐藏分 − 队均隐藏分（不含我） */
    val deltaVsTeamMean: Double?,
    /** 我是否全队（含我）隐藏分最低；并列最低也算「是」 */
    val isTeamLowest: Boolean?,
)

fun groupLabelFor(count: Int): String = when (count) {
    2 -> "双排"
    3 -> "三排"
    4 -> "四排"
    5 -> "五排"
    else -> if (count >= 2) "${count}人组队" else "—"
}

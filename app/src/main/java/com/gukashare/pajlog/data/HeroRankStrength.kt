package com.gukashare.pajlog.data

/**
 * 分路加权强度（社区自定的参考指标，不是官方排名）。
 *
 * 思路：
 *   1. 对全部式神，把 胜率 / 出场率 / KDA / 场均击杀 分别换算成 0–100 的百分位；
 *   2. 按式神的主推荐分路取不同权重（分路特征）：
 *        - 上路：更看胜率与 KDA（对线/生存）
 *        - 打野：提高场均击杀的权重（节奏/击杀）
 *        - 中路：胜率、出场、KDA、击杀较均衡
 *        - 下路：更看胜率、出场率与 KDA（持续输出/生存）
 *        - 辅助：击杀权重为 0，更看胜率、出场率与 KDA
 *   3. 加权求和得到 0–100 的「分路加权」分数，分数越高越靠前。
 *
 * 注意：权重和归一化方法只是社区口径；官方只提供原始四项数据。
 */
data class LaneWeight(
    val key: String,
    val label: String,
    val win: Double,
    val pick: Double,
    val kda: Double,
    val kill: Double,
)

data class HeroStrengthScore(
    val score: Double,
    val winPct: Double,
    val pickPct: Double,
    val kdaPct: Double,
    val killPct: Double,
    val lane: String,
    val weight: LaneWeight,
)

object HeroRankStrength {
    val LANE_ORDER = listOf("上", "中", "野", "下", "辅")

    fun laneLabel(lane: String): String = when (lane.trim()) {
        "上" -> "上路"
        "中" -> "中路"
        "野" -> "打野"
        "下" -> "下路"
        "辅" -> "辅助"
        else -> "未知分路"
    }

    fun weightsFor(lane: String): LaneWeight = when (lane.trim()) {
        "上" -> LaneWeight("上", "上路", win = 0.45, pick = 0.15, kda = 0.25, kill = 0.15)
        "中" -> LaneWeight("中", "中路", win = 0.40, pick = 0.20, kda = 0.20, kill = 0.20)
        "野" -> LaneWeight("野", "打野", win = 0.35, pick = 0.15, kda = 0.20, kill = 0.30)
        "下" -> LaneWeight("下", "下路", win = 0.40, pick = 0.20, kda = 0.25, kill = 0.15)
        "辅" -> LaneWeight("辅", "辅助", win = 0.45, pick = 0.30, kda = 0.25, kill = 0.00)
        else -> LaneWeight("", "未知分路", win = 0.40, pick = 0.20, kda = 0.20, kill = 0.20)
    }

    /**
     * 名称模糊匹配：去空白、忽略大小写；支持连续子串、英雄 ID，以及 >=2 字的顺序子序列
     * （例如「白主」可以匹配「白藏主」）。
     */
    fun nameMatches(name: String, heroId: String, query: String): Boolean {
        val q = query.trim().lowercase().filterNot { it.isWhitespace() }
        if (q.isEmpty()) return true
        val n = name.trim().lowercase()
        if (n.contains(q) || heroId.lowercase().contains(q)) return true
        if (q.length < 2) return false
        var qi = 0
        for (ch in n) {
            if (qi < q.length && ch == q[qi]) qi++
        }
        return qi == q.length
    }

    /** 有并列时用平均名次；n<=1 时返回 100，避免只有一个英雄时被算成最弱。 */
    fun percentile(all: List<Double>, value: Double): Double {
        if (all.size <= 1) return 100.0
        var below = 0
        var equal = 0
        for (v in all) {
            if (v < value) below++
            else if (v == value) equal++
        }
        if (equal == 0) return 0.0
        val rank = below + (equal - 1) / 2.0
        return (rank / (all.size - 1) * 100.0).coerceIn(0.0, 100.0)
    }

    /** 计算全榜的分路加权参考分；laneOf 返回主推荐分路（上/中/野/下/辅），缺失走默认权重。 */
    fun compute(rows: List<HeroRankRow>, laneOf: (String) -> String): Map<String, HeroStrengthScore> {
        if (rows.isEmpty()) return emptyMap()
        val wins = rows.map { it.winRate }
        val picks = rows.map { it.battleRate }
        val kdas = rows.map { it.kda }
        val kills = rows.map { it.avgKills }
        return rows.associate { row ->
            val lane = laneOf(row.heroId).trim()
            val weight = weightsFor(lane)
            val wp = percentile(wins, row.winRate)
            val pp = percentile(picks, row.battleRate)
            val kp = percentile(kdas, row.kda)
            val gp = percentile(kills, row.avgKills)
            val score = wp * weight.win + pp * weight.pick + kp * weight.kda + gp * weight.kill
            row.heroId to HeroStrengthScore(score, wp, pp, kp, gp, lane, weight)
        }
    }
}

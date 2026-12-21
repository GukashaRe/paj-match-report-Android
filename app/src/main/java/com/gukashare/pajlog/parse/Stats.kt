package com.gukashare.pajlog.parse

/** 汇总统计：多文件合并去重、总体统计、每日汇总、个人定位。 */

/** 多文件合并：按 mapGuid 去重、按（日期, 时刻）排序、重编序号。 */
fun mergeMatches(files: List<List<Match>>): List<Match> {
    val seen = HashSet<String>()
    val out = ArrayList<Match>()
    for (file in files) {
        for (m in file) {
            val key = m.mapGuid.ifEmpty { "${m.cid}|${m.matchId}|${m.time}" }
            if (seen.add(key)) out.add(m)
        }
    }
    out.sortWith(compareBy<Match> { it.date }.thenBy { it.secs })
    out.forEachIndexed { i, m -> m.seq = i + 1 }
    return out
}

data class Summary(
    val total: Int,
    val wins: Int,
    val losses: Int,
    val humanGames: Int,
    val aiGames: Int,
    val stuckCount: Int,
    val stuckSeconds: Double,
    val worstSeq: Int?,
    val worstCount: Int,
    val worstSeconds: Double,
    val avgAllyElo: Double?,
    val avgEnemyElo: Double?,
    val avgAllyMatch: Double?,
    val avgEnemyMatch: Double?,
    val avgDurationSecs: Double?,
)

fun summarize(matches: List<Match>): Summary {
    val wins = matches.count { it.win == true }
    val losses = matches.count { it.win == false }
    val human = matches.count { !it.isAiGame() }
    val ai = matches.size - human
    val stuckCount = matches.sumOf { it.net.count }
    val stuckMs = matches.sumOf { it.net.totalMs }
    val worst = matches.filter { it.net.count > 0 }.maxByOrNull { it.net.count }
    val allyElo = mean(matches.mapNotNull { collectMean(it.allies) { p -> p.elo() } })
    val enemyElo = mean(matches.mapNotNull { collectMean(it.enemies) { p -> p.elo() } })
    val allyMatch = mean(matches.mapNotNull { collectMean(it.allies) { p -> p.matchScore } })
    val enemyMatch = mean(matches.mapNotNull { collectMean(it.enemies) { p -> p.matchScore } })
    val dur = mean(matches.mapNotNull { it.durationSecs })
    return Summary(
        total = matches.size,
        wins = wins,
        losses = losses,
        humanGames = human,
        aiGames = ai,
        stuckCount = stuckCount,
        stuckSeconds = stuckMs / 1000.0,
        worstSeq = worst?.seq,
        worstCount = worst?.net?.count ?: 0,
        worstSeconds = (worst?.net?.totalMs ?: 0.0) / 1000.0,
        avgAllyElo = allyElo,
        avgEnemyElo = enemyElo,
        avgAllyMatch = allyMatch,
        avgEnemyMatch = enemyMatch,
        avgDurationSecs = dur,
    )
}

data class DayStat(
    val date: String,
    val games: Int,
    val wins: Int,
    val losses: Int,
    val humanGames: Int,
    val aiGames: Int,
    val eloFirst: Double?,
    val eloLast: Double?,
    val avgStuck: Double,
)

fun meIn(m: Match, myGuid: String): Player? =
    (m.allies + m.enemies).firstOrNull { it.guid == myGuid } ?: m.me()

fun dailyStats(matches: List<Match>, myGuid: String): List<DayStat> {
    val groups = LinkedHashMap<String, MutableList<Match>>()
    for (m in matches) {
        val d = m.date.ifEmpty { "未知日期" }
        groups.getOrPut(d) { ArrayList() }.add(m)
    }
    return groups.entries.sortedBy { it.key }.map { (date, list) ->
        val wins = list.count { it.win == true }
        val losses = list.count { it.win == false }
        val human = list.count { !it.isAiGame() }
        val elos = list.mapNotNull { meIn(it, myGuid)?.elo() }.filter { it > 0.0 }
        DayStat(
            date = date,
            games = list.size,
            wins = wins,
            losses = losses,
            humanGames = human,
            aiGames = list.size - human,
            eloFirst = elos.firstOrNull(),
            eloLast = elos.lastOrNull(),
            avgStuck = list.sumOf { it.net.count }.toDouble() / list.size,
        )
    }
}

/** 个人定位：我在本局隐藏分中的大致位置（对应桌面版 position.rs）。 */
data class Position(
    val mine: Double?,
    val teamMean: Double?,
    val enemyMean: Double?,
    val tableMean: Double?,
    val enemyMin: Double?,
    val notWeakerThanEnemyMin: Boolean?,
)

fun eloPosition(m: Match, myGuid: String): Position {
    val me = meIn(m, myGuid)
    val mine = me?.elo()
    val teamMean = collectMean(m.allies.filter { it.guid != myGuid }) { it.elo() }
    val enemyMean = collectMean(m.enemies) { it.elo() }
    val tableMean = collectMean(m.allies + m.enemies) { it.elo() }
    val enemyMin = m.enemies.mapNotNull { it.elo() }.minOrNull()
    return Position(
        mine = mine,
        teamMean = teamMean,
        enemyMean = enemyMean,
        tableMean = tableMean,
        enemyMin = enemyMin,
        notWeakerThanEnemyMin = if (mine != null && enemyMin != null) mine >= enemyMin else null,
    )
}

/** 一局内我方/敌方（不含我）的隐藏分均值等，给对局卡片用。 */
fun teamElo(m: Match): Pair<Double?, Double?> =
    Pair(collectMean(m.allies) { it.elo() }, collectMean(m.enemies) { it.elo() })

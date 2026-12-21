package com.gukashare.pajlog.parse

/**
 * 日志扫描内核：把一份《决战！平安京》客户端日志文本切成对局，并把事件按时间窗口关联到各局。
 * 是桌面版 paj-match-report/src/logparse/scan.rs 的 Kotlin 移植（单文件版本）。
 *
 * 流程：逐行扫描 → 按关键字收集事件 → 以 CombatGameStart 切局 → 用 inWindow / inNet 归属。
 * 统计口径见各段注释；改事件识别逻辑前请对照桌面版和 docs/ARCHITECTURE.md。
 */
private data class Rec(val secs: Double, val time: String)
private data class RawCombat(val time: String, val secs: Double, val v: PV, val myGuid: String)
private data class Stuck(val rec: Rec, val ms: Double, val avg: Double, val max: Double)
private data class Monitor(val rec: Rec, val signals: Long?, val quickChat: List<Pair<String, Long>>)

private fun extractAfter(s: String, marker: String): String? {
    val i = s.indexOf(marker)
    return if (i < 0) null else s.substring(i + marker.length)
}

/** 取 key 之后的第一个数字 */
private fun numAfter(s: String, key: String): Double? {
    val i = s.indexOf(key)
    if (i < 0) return null
    val rest = s.substring(i + key.length).trimStart(' ', '=')
    var end = 0
    while (end < rest.length) {
        val c = rest[end]
        if (c.isDigit() || c == '.' || c == '-' || c == 'e' || c == 'E') end++ else break
    }
    return if (end == 0) null else rest.substring(0, end).toDoubleOrNull()
}

/** 取 key 之后到任一 stop 字符为止的文本 */
private fun wordAfter(s: String, key: String, stops: String): String? {
    val i = s.indexOf(key)
    if (i < 0) return null
    val rest = s.substring(i + key.length).trimStart(' ', '=')
    var end = 0
    while (end < rest.length && stops.indexOf(rest[end]) < 0) end++
    val w = rest.substring(0, end).trim()
    return w.ifEmpty { null }
}

private val DATE_RE = Regex("20[0-9]{2}-[0-9]{2}-[0-9]{2}")

/** 日志里第一个 YYYY-MM-DD（python 时间戳带完整日期）；找不到返回空串 */
fun detectDate(text: String): String = DATE_RE.find(text)?.value ?: ""

private fun parseCombat(line: String, time: String, secs: Double): RawCombat? {
    val body = extractAfter(line, "combat_info:") ?: return null
    val v = parseLiteralOrNull(body) ?: return null
    val marker = "CombatGameStart, player:"
    val mi = line.indexOf(marker)
    val myGuid = if (mi >= 0) line.substring(mi + marker.length).split(',').firstOrNull()?.trim() ?: "" else ""
    return RawCombat(time, secs, v, myGuid)
}

private fun buildPlayers(v: PV, myGuid: String): Pair<List<List<String>>, List<Player>> {
    val factions = ArrayList<List<String>>()
    v.get("faction_players")?.asArr()?.forEach { fac ->
        factions.add(fac.asArr()?.mapNotNull { it.asStr() } ?: emptyList())
    }
    val playersInfo = v.get("players_info")
    val players = ArrayList<Player>()
    for (fac in factions) {
        for (guid in fac) {
            val info = playersInfo?.get(guid)
            val fe = info?.get("fuli_exp_parm")
            val five = fe?.get("5v0")
            val fu = fe?.get("fuwen_fuli")
            players.add(
                Player(
                    guid = guid,
                    name = info?.strOr("name", guid) ?: guid,
                    isRobot = info?.boolOr("is_robot", false) ?: false,
                    rankLevel = info?.numOr("rank_level"),
                    rankScore = info?.numOr("rank_score"),
                    matchScore = info?.numOr("match_score"),
                    modelRankElo = info?.numOr("model_rank_elo"),
                    amendedScore = info?.numOr("amended_score"),
                    iconUrl = info?.get("icon")?.asStr()?.takeIf { it.startsWith("http") },
                    groupGuid = info?.strOr("group_guid", "") ?: "",
                    isSupai = five?.get("is_supai")?.asBool(),
                    fixedAiFaction = five?.get("fixed_ai_faction")?.asNum()?.toLong(),
                    lose3Prob = fu?.get("xingming_ai_3lose_prob")?.asNum() ?: 0.0,
                    protoGroup = fe?.get("fuli_proto_exp")?.get("group")?.asNum()?.toLong(),
                    huiliu = info?.get("is_in_huiliu_180")?.asBool(),
                    isMe = guid == myGuid,
                )
            )
        }
    }
    return Pair(factions, players)
}

object LogScanner {

    fun scanText(text: String, source: String): ScanResult {
        val date = detectDate(text)

        val combats = ArrayList<RawCombat>()
        val gameovers = ArrayList<Rec>()
        val results = ArrayList<Pair<Rec, Boolean>>()
        val picks = ArrayList<Pair<Rec, String>>()
        val caches = ArrayList<Pair<Rec, String>>()
        val bans = ArrayList<Pair<Rec, String>>()
        val conns = ArrayList<Conn>()
        val reconnectReqs = ArrayList<Conn>()
        val closes = ArrayList<Pair<Rec, String>>()
        val stuck = ArrayList<Stuck>()
        val fps = ArrayList<Pair<Rec, FpsStat>>()
        val thermals = ArrayList<Pair<Rec, Long>>()
        val loadStarts = ArrayList<Rec>()
        val loadFinishes = ArrayList<Rec>()
        val surrenderRounds = ArrayList<Rec>()
        val monitors = ArrayList<Monitor>()
        val thisFaction = ArrayList<Pair<Rec, Long>>()
        val matchStarts = ArrayList<Rec>()
        val matchSuccesses = ArrayList<Pair<Rec, String>>()
        val matchCancels = ArrayList<Rec>()
        val typeEvents = ArrayList<Pair<Rec, Int>>()
        val surrenderTotals = ArrayList<Pair<Rec, Long>>()
        val problems = ArrayList<String>()
        var useKcp = false
        var localIp = ""
        var network = ""

        for (line in text.lineSequence()) {
            if (!line.startsWith("[")) continue
            val end = line.indexOf(']')
            if (end < 12) continue
            val time = line.substring(1, end)
            val secs = hmsToSecs(time) ?: continue

            when {
                line.contains("Recieve CombatGameStart") -> {
                    val rc = parseCombat(line, time, secs)
                    if (rc != null) combats.add(rc) else problems.add("$time 的 CombatGameStart 记录解析失败")
                }

                line.contains("GameOverTask_ClearWork") -> gameovers.add(Rec(secs, time))
                line.contains("music state is [scoreboard_victory]") -> results.add(Rec(secs, time) to true)
                line.contains("music state is [scoreboard_defeat]") -> results.add(Rec(secs, time) to false)

                line.contains("Request SelectHero hero_id=") && line.contains("is_confirm=True") -> {
                    extractAfter(line, "Request SelectHero hero_id=")?.let { rest ->
                        val id = rest.takeWhile { it.isDigit() }
                        if (id.isNotEmpty()) picks.add(Rec(secs, time) to id)
                    }
                }

                line.contains("Request BanHero hero_id=") && line.contains("is_confirm=True") -> {
                    extractAfter(line, "Request BanHero hero_id=")?.let { rest ->
                        val id = rest.takeWhile { it.isDigit() }
                        if (id.isNotEmpty()) bans.add(Rec(secs, time) to id)
                    }
                }

                line.contains("write file failed,hero_id") -> {
                    val pos = line.indexOf("hero_id")
                    if (pos >= 0) {
                        val id = line.substring(pos + 7).trimStart(' ', '=').takeWhile { it.isDigit() }
                        if (id.isNotEmpty()) caches.add(Rec(secs, time) to id)
                    }
                }

                line.contains("async_connect to ") -> {
                    wordAfter(line, "async_connect to ", " \n")?.let {
                        conns.add(Conn(time, secs, date, "客户端", it))
                    }
                }

                line.contains("send reconnect_server request to (") -> {
                    extractAfter(line, "request to (")?.let { rest ->
                        val ip = rest.trimStart('(', '\'').substringBefore('\'')
                        val port = rest.split(',').getOrNull(1)?.trim()?.trimEnd(')') ?: ""
                        if (ip.isNotEmpty()) {
                            val to = "$ip:$port"
                            conns.add(Conn(time, secs, date, "重连请求", to))
                            reconnectReqs.add(Conn(time, secs, date, "重连", to))
                        }
                    }
                }

                line.contains("close_connection with reason: ") -> {
                    wordAfter(line, "close_connection with reason: ", " \n")?.let {
                        closes.add(Rec(secs, time) to it)
                    }
                }

                line.contains("stuck_data:") -> {
                    extractAfter(line, "stuck_data:")?.let { body ->
                        parseLiteralOrNull(body)?.let { v ->
                            stuck.add(
                                Stuck(
                                    Rec(secs, time),
                                    ms = v.numOr("stuck_time") ?: 0.0,
                                    avg = v.numOr("avg_rtt") ?: 0.0,
                                    max = v.numOr("max_rtt") ?: 0.0,
                                )
                            )
                        }
                    }
                }

                line.contains("PreloadFpsStat avg=") -> {
                    val stat = FpsStat(
                        avg = numAfter(line, "avg=") ?: 0.0,
                        med = numAfter(line, "med=") ?: 0.0,
                        longest = numAfter(line, "longest=") ?: 0.0,
                        jank = numAfter(line, "jank=") ?: 0.0,
                        freeze = numAfter(line, "freeze=") ?: 0.0,
                    )
                    fps.add(Rec(secs, time) to stat)
                }

                line.contains("OnThermalStateDidChange, new_thermal_state:") -> {
                    numAfter(line, "new_thermal_state:")?.let { thermals.add(Rec(secs, time) to it.toLong()) }
                }

                line.contains("NotifyStartLoading") -> {
                    loadStarts.add(Rec(secs, time))
                    numAfter(line, "this_faction:")?.let { thisFaction.add(Rec(secs, time) to it.toLong()) }
                }

                line.contains("_NotifyFinishLoad") -> loadFinishes.add(Rec(secs, time))
                line.contains("EventOnPlayerStartMatchStart") -> matchStarts.add(Rec(secs, time))

                line.contains("MatchSuccess") && line.contains("player_match_logic.py") -> {
                    val pos = line.indexOf("map_guid:")
                    if (pos >= 0) {
                        val guid = line.substring(pos + 9).takeWhile { it.isDigit() || it.lowercaseChar() in 'a'..'f' }
                        matchSuccesses.add(Rec(secs, time) to guid)
                    }
                }

                line.contains("CancelMatch") && line.contains("send request succ") -> {
                    matchCancels.add(Rec(secs, time))
                }

                line.contains("OnInputConfirmed input_length=") -> {
                    numAfter(line, "input_length=")?.let { n -> if (n > 0.0) typeEvents.add(Rec(secs, time) to n.toInt()) }
                }

                line.contains("NotifySomeoneSurrender") -> {
                    numAfter(line, "total=")?.let { surrenderTotals.add(Rec(secs, time) to it.toLong()) }
                }

                line.contains("InitSurrenderUI") -> surrenderRounds.add(Rec(secs, time))

                line.contains("ACTION_MONITOR_GAME_OVER") -> {
                    extractAfter(line, "ACTION_MONITOR_GAME_OVER===============")?.let { body ->
                        parseLiteralOrNull(body)?.let { v ->
                            val signals = v.get("BATTLE_SIGNAL")?.numOr("common_msg")?.toLong()
                            val qc = ArrayList<Pair<String, Long>>()
                            (v.get("QUICK_CHAT") as? PV.Obj)?.entries?.forEach { (k, vv) ->
                                vv.asNum()?.let { qc.add(k to it.toLong()) }
                            }
                            monitors.add(Monitor(Rec(secs, time), signals, qc))
                        }
                    }
                }
            }

            // 客户端设备信息（只取一次）
            if (localIp.isEmpty()) {
                wordAfter(line, "'ip': ('", "'")?.let { if (it.firstOrNull()?.isDigit() == true) localIp = it }
            }
            if (network.isEmpty()) {
                wordAfter(line, "'network': '", "'")?.let { network = it }
            }
            if (!useKcp && line.contains("'use_kcp': True")) useKcp = true
        }

        // ── 组装对局 ──
        combats.sortBy { it.secs }
        val matches = ArrayList<Match>()

        for ((i, rc) in combats.withIndex()) {
            val v = rc.v
            val (factions, players) = buildPlayers(v, rc.myGuid)
            if (factions.isEmpty()) {
                problems.add("${rc.time} 的 combat_info 缺少 faction_players")
                continue
            }
            val allyIdx = factions.indexOfFirst { it.any { g -> g == rc.myGuid } }.let { if (it < 0) 0 else it }
            var cursor = 0
            val buckets = ArrayList<List<Player>>()
            for (fac in factions) {
                val take = fac.size
                buckets.add(players.subList(cursor, cursor + take).toList())
                cursor += take
            }
            val allies = buckets.getOrNull(allyIdx) ?: emptyList()
            val enemies = buckets.filterIndexed { j, _ -> j != allyIdx }.flatten()
            val natMap = ArrayList<Pair<String, String>>()
            (v.get("nat_map") as? PV.Obj)?.entries?.forEach { (k, valV) ->
                valV.asStr()?.let { natMap.add(k to it) }
            }
            val endSecs = combats.getOrNull(i + 1)?.secs ?: Double.POSITIVE_INFINITY

            matches.add(
                Match(
                    seq = matches.size + 1,
                    time = rc.time,
                    secs = rc.secs,
                    endSecs = endSecs,
                    cid = v.strOr("cid", "?"),
                    subid = v.numOr("subid")?.toLong()?.toString() ?: "—",
                    serverName = v.strOr("server_name", "?"),
                    battleIp = v.strOr("mid", "?"),
                    gateIp = v.strOr("gate_ip", "?"),
                    gatePort = v.numOr("gate_port")?.toLong()?.toString() ?: "—",
                    mapName = v.strOr("map_name", "?"),
                    matchId = v.numOr("match_id")?.toLong()?.toString() ?: "—",
                    mapGuid = v.strOr("map_guid", ""),
                    source = source,
                    date = date,
                    natMap = natMap,
                    myGuid = rc.myGuid,
                    allies = allies,
                    enemies = enemies,
                    allyFaction = allyIdx + 1,
                    useKcp = useKcp,
                    localIp = localIp,
                    network = network,
                )
            )
        }

        // ── 关联每条事件到对局窗口 ──
        val usedCaches = HashSet<Long>()

        for (mi in matches.indices) {
            val m = matches[mi]
            val start = m.secs
            val end = m.endSecs
            fun inWindow(s: Double) = s > start && s < end

            // 本局结束时刻（必须先算出来，用于划网络窗口）
            val overSecs = gameovers.firstOrNull { inWindow(it.secs) }?.secs
            // 网络事件窗口：本局结束 +15s。stuck_data / close_connection 在结束后 ~10s 内上报，
            // 而「回大厅」的重连更晚，必须排除。
            val netEnd = if (overSecs != null) overSecs + 15.0 else end
            fun inNet(s: Double) = s > start - 2.0 && s < netEnd

            // 结束 / 胜负
            gameovers.firstOrNull { inWindow(it.secs) }?.let { go ->
                m.overTime = go.time
                m.overTimeSecs = go.secs
                m.durationSecs = go.secs - start
            }
            results.firstOrNull { inWindow(it.first.secs) }?.let { (r, w) ->
                m.win = w
                if (m.overTime == null) m.overTime = r.time
            }

            // 阵营号
            thisFaction.firstOrNull { inWindow(it.first.secs) }?.let { m.thisFaction = it.second }

            // 加载耗时
            loadStarts.firstOrNull { inWindow(it.secs) }?.let { ls ->
                loadFinishes.firstOrNull { it.secs >= ls.secs && it.secs < end }?.let { lf ->
                    m.loadSecs = lf.secs - ls.secs
                }
            }

            // 英雄：优先本局 WriteCache
            for ((r, id) in caches) {
                if (r.secs >= start && r.secs - start < 180.0 && usedCaches.add(r.secs.toBits())) {
                    m.heroId = id
                    break
                }
            }
            if (m.heroId == null) {
                val lower = if (mi == 0) Double.NEGATIVE_INFINITY else {
                    gameovers.firstOrNull { it.secs > matches[mi - 1].secs && it.secs < start }?.secs
                        ?: Double.NEGATIVE_INFINITY
                }
                val pick = picks.asReversed().firstOrNull { (r, _) ->
                    r.secs > lower && r.secs <= start && start - r.secs < 1800.0
                }
                if (pick != null) m.heroId = pick.second
            }

            // Ban 位
            val seenBan = HashSet<String>()
            for ((r, id) in bans) {
                if (r.secs >= start && r.secs < end && seenBan.add(id)) m.bans.add(id)
            }

            // 合法目标：战斗服自身 + 中继节点
            val validAddrs = ArrayList<String>()
            validAddrs.add("${m.battleIp}:${m.gatePort}")
            for ((_, addr) in m.natMap) {
                if (!addr.contains(':')) continue
                if (addr.count { it == ':' } != 1) continue // 跳过 IPv6
                validAddrs.add(addr)
            }

            // 建链：只保留目标属于本局的记录，且限开局后 5 分钟内
            m.connects = conns.filter {
                it.secs >= start - 2.0 && it.secs <= start + 300.0 && validAddrs.contains(it.to)
            }
            // 重连：目标必须是本局的战斗服或中继
            m.reconnectTargets = reconnectReqs.filter { inNet(it.secs) && validAddrs.contains(it.to) }

            // 断连：区分正常（DoDisconnect）与异常
            for ((r, reason) in closes) {
                if (inNet(r.secs)) {
                    if (reason == "DoDisconnect") m.closeNormal++ else m.closeReasons.add("$reason@${r.time}")
                }
            }

            // 网络卡顿
            for (sk in stuck) {
                if (inNet(sk.rec.secs)) {
                    m.net.count++
                    m.net.totalMs += sk.ms
                    m.net.maxMs = maxOf(m.net.maxMs, sk.ms)
                    m.net.rttSum += sk.avg
                    m.net.rttN++
                    m.net.rttMax = maxOf(m.net.rttMax, sk.max)
                }
            }

            // 帧率
            fps.firstOrNull { inWindow(it.first.secs) }?.let { m.fps = it.second }

            // 热状态峰值
            m.thermalMax = thermals.filter { inWindow(it.first.secs) }.map { it.second }.maxOrNull()

            // 信号 / 快捷语
            monitors.firstOrNull { inWindow(it.rec.secs) }?.let {
                m.signals = it.signals
                m.quickChat = it.quickChat
            }

            // 投降轮次 / 最高票数
            m.surrenderRounds = surrenderRounds.count { inWindow(it.secs) }
            m.surrenderMaxVotes = surrenderTotals.filter { inWindow(it.first.secs) }.map { it.second }.maxOrNull()

            // 打字发言（条数 / 总字数）
            for ((r, n) in typeEvents) {
                if (inWindow(r.secs)) {
                    m.typeMsgs++
                    m.typeChars += n
                }
            }

            // 匹配阶段：MatchSuccess(本局 map_guid) − 最近一次 StartMatch
            matchSuccesses.firstOrNull {
                it.second.isNotEmpty() && it.second == m.mapGuid && it.first.secs <= start
            }?.let { (succ, _) ->
                matchStarts.filter { it.secs <= succ.secs }.maxByOrNull { it.secs }?.let { ms ->
                    m.matchWaitSecs = succ.secs - ms.secs
                }
                val prevSucc = matchSuccesses.filter { it.first.secs < succ.secs }.map { it.first.secs }.maxOrNull()
                    ?: Double.NEGATIVE_INFINITY
                m.matchCancels = matchCancels.count { it.secs > prevSucc && it.secs <= succ.secs }
            }
        }

        return ScanResult(matches, conns, problems)
    }

    /**
     * 赛前快照：从一条 CombatGameStart 行解析当前对局双方 10 人的基础信息与简单汇总。
     * 供赛前悬浮窗使用；不改变 scanText 的任何既有逻辑。
     */
    fun scanPreMatch(line: String): PreMatchSnapshot? {
        if (!line.startsWith("[")) return null
        val end = line.indexOf(']')
        if (end < 12) return null
        val time = line.substring(1, end)
        val secs = hmsToSecs(time) ?: return null
        val rc = parseCombat(line, time, secs) ?: return null
        val (factions, players) = buildPlayers(rc.v, rc.myGuid)
        if (factions.isEmpty() || players.isEmpty()) return null

        val allyIdx = factions.indexOfFirst { it.any { g -> g == rc.myGuid } }.let { if (it < 0) 0 else it }
        var cursor = 0
        val buckets = ArrayList<List<Player>>()
        for (fac in factions) {
            val take = fac.size
            buckets.add(players.subList(cursor, cursor + take).toList())
            cursor += take
        }
        val alliesRaw = buckets.getOrNull(allyIdx) ?: emptyList()
        val enemiesRaw = buckets.filterIndexed { j, _ -> j != allyIdx }.flatten()
        val groupCounts = players.filter { !it.isRobot && it.groupGuid.isNotEmpty() }
            .groupingBy { it.groupGuid }.eachCount()
        val infoById = rc.v.get("players_info")

        fun toPre(p: Player, ally: Boolean): PreMatchPlayer {
            val info = infoById?.get(p.guid)
            val rec = info?.get("recommend_positions")?.asArr()?.mapNotNull { it.asNum() } ?: emptyList()
            val cnt = if (p.groupGuid.isEmpty() || p.isRobot) 0 else (groupCounts[p.groupGuid] ?: 0)
            return PreMatchPlayer(
                guid = p.guid, name = p.name, isRobot = p.isRobot, isMe = p.guid == rc.myGuid, ally = ally,
                rankLevel = p.rankLevel, rankScore = p.rankScore, matchScore = p.matchScore,
                modelRankElo = p.modelRankElo, amendedScore = p.amendedScore,
                groupGuid = p.groupGuid, teamLabel = if (cnt >= 2) groupLabelFor(cnt) else "—",
                expTags = p.expTags(),
                tendency = info?.numOr("tendency"),
                tendencyMain = info?.numOr("tendency_main"),
                tendencyUsed = info?.numOr("tendency_used"),
                recommendPositions = rec,
                isFillIn = info?.get("is_fill_in")?.asBool(),
            )
        }

        val allies = alliesRaw.map { toPre(it, true) }
        val enemies = enemiesRaw.map { toPre(it, false) }

        val myElo = alliesRaw.firstOrNull { it.guid == rc.myGuid }?.elo()
        val teamMeanElo = collectMean(alliesRaw.filter { it.guid != rc.myGuid }) { it.elo() }
        val teamElos = alliesRaw.mapNotNull { it.elo() }
        val isLowest = if (myElo != null && teamElos.isNotEmpty()) teamElos.minOrNull() == myElo else null
        val delta = if (myElo != null && teamMeanElo != null) myElo - teamMeanElo else null

        return PreMatchSnapshot(
            time = time,
            mapName = rc.v.strOr("map_name", "?"),
            mapGuid = rc.v.strOr("map_guid", ""),
            myGuid = rc.myGuid,
            allies = allies,
            enemies = enemies,
            allyAvgElo = collectMean(alliesRaw) { it.elo() },
            enemyAvgElo = collectMean(enemiesRaw) { it.elo() },
            allyAvgMatch = collectMean(alliesRaw) { it.matchScore },
            enemyAvgMatch = collectMean(enemiesRaw) { it.matchScore },
            myElo = myElo,
            teamMeanElo = teamMeanElo,
            deltaVsTeamMean = delta,
            isTeamLowest = isLowest,
        )
    }


}

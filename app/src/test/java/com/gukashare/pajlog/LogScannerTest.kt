package com.gukashare.pajlog

import com.gukashare.pajlog.parse.LogScanner
import com.gukashare.pajlog.parse.PV
import com.gukashare.pajlog.parse.PyParser
import com.gukashare.pajlog.parse.asArr
import com.gukashare.pajlog.parse.boolOr
import com.gukashare.pajlog.parse.get
import com.gukashare.pajlog.parse.numOr
import com.gukashare.pajlog.parse.strOr
import com.gukashare.pajlog.parse.dailyStats
import com.gukashare.pajlog.parse.mergeMatches
import com.gukashare.pajlog.parse.summarize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

class LogScannerTest {

    @Test
    fun pythonLiteralParserHandlesLogShapes() {
        val v = PyParser("{'cid': 'cc1', 'n': 123, 'f': 1.5, 'b': True, 'z': None, 'l': ['a', 'b'], 'e': '\\u4e2d'}").parse()
        assertEquals("cc1", v.strOr("cid", ""))
        assertEquals(123.0, v.numOr("n")!!, 0.0)
        assertEquals(1.5, v.numOr("f")!!, 0.0)
        assertEquals(true, v.boolOr("b", false))
        assertEquals(PV.Nil, v.get("z"))
        assertEquals(2, v.get("l")!!.asArr()!!.size)
        assertEquals("中", v.strOr("e", ""))
    }

    @Test
    fun realLogParityWithDesktopCli() {
        val candidates = listOfNotNull(
            System.getenv("PAJ_TEST_LOG"),
            "../../2026年12月5日00点19分.txt",
            "C:/Users/Hakuzosu/paj_log/2026年12月5日00点19分.txt",
        ).map { File(it) }
        val file = candidates.firstOrNull { it.exists() }
        assumeTrue("找不到 12-04 测试日志（可用 PAJ_TEST_LOG 指定），跳过真实日志对照", file != null)

        val scan = LogScanner.scanText(file!!.readText(Charsets.UTF_8), file.name)
        assertEquals("12-04 日志应解析出 4 局", 4, scan.matches.size)
        assertEquals("2026-12-04", scan.matches[0].date)

        val m1 = scan.matches[0]
        assertEquals("20:21:38.611", m1.time)
        assertEquals(true, m1.win)
        assertEquals("1022", m1.heroId)
        assertEquals(23, Math.round(m1.matchWaitSecs!!).toInt())
        assertEquals(2, m1.matchCancels)
        assertEquals("15:07", com.gukashare.pajlog.parse.fmtDur(m1.durationSecs!!))
        assertTrue("第 1 局应有双方玩家", m1.allies.isNotEmpty() && m1.enemies.isNotEmpty())
        assertTrue("有玩家的隐藏分", m1.allies.any { it.elo() != null })
        val avatarUrls = (m1.allies + m1.enemies).mapNotNull { it.iconUrl }
        assertEquals("第 1 局应有 3 个自定义头像 URL", 3, avatarUrls.size)
        assertTrue("头像 URL 应来自游戏官方 CDN", avatarUrls.all { it.startsWith("http://moba.fp.ps.netease.com/") })
        assertTrue("人机用数字 icon 时没有 URL", (m1.enemies.filter { it.iconUrl == null }).isNotEmpty())

        val m2 = scan.matches[1]
        assertEquals(false, m2.win)
        assertEquals("1135", m2.heroId)
        assertEquals(48, Math.round(m2.matchWaitSecs!!).toInt())
        assertEquals(3, m2.surrenderRounds)
        assertEquals(5L, m2.surrenderMaxVotes)
        assertEquals(9, m2.typeMsgs)
        assertEquals(90, m2.typeChars)

        val m3 = scan.matches[2]
        assertEquals(true, m3.win)
        assertEquals("1039", m3.heroId)
        assertEquals(19, Math.round(m3.matchWaitSecs!!).toInt())

        val m4 = scan.matches[3]
        assertEquals(true, m4.win)
        assertEquals("1076", m4.heroId)
        assertEquals(1, Math.round(m4.matchWaitSecs!!).toInt())

        val merged = mergeMatches(listOf(scan.matches))
        assertEquals(4, merged.size)
        assertEquals(listOf(1, 2, 3, 4), merged.map { it.seq })
        val summary = summarize(merged)
        assertEquals(4, summary.total)
        assertEquals(3, summary.wins)
        assertEquals(1, summary.losses)
        assertNotNull(summary.avgAllyElo)

        val days = dailyStats(merged, merged[0].myGuid)
        assertEquals(1, days.size)
        assertEquals(4, days[0].games)

        assertFalse("真实日志不应有大量解析告警", scan.problems.size > 4)
    }

    @Test
    fun preMatchSnapshotFromCombatLine() {
        val candidates = listOfNotNull(
            System.getenv("PAJ_TEST_LOG"),
            "../../2026年12月5日00点19分.txt",
            "C:/Users/Hakuzosu/paj_log/2026年12月5日00点19分.txt",
        ).map { File(it) }
        val file = candidates.firstOrNull { it.exists() }
        assumeTrue("找不到 12-04 测试日志，跳过", file != null)

        val lines = file!!.readText(Charsets.UTF_8).lineSequence()
            .filter { it.contains("Recieve CombatGameStart") }.toList()
        assertEquals(4, lines.size)

        // 第 1 局：敌方 5 人机（无隐藏分），我方均隐藏分 1170.8
        val s1 = LogScanner.scanPreMatch(lines[0])
        assertNotNull(s1)
        assertEquals(10, s1!!.allies.size + s1.enemies.size)
        assertEquals(5, s1.enemies.size)
        assertTrue(s1.enemies.all { it.isRobot })
        assertEquals(1170.8, s1.allyAvgElo!!, 0.05)
        assertNull("纯人机敌方的隐藏分均值为空", s1.enemyAvgElo)
        assertTrue(s1.allies.any { it.isMe })

        // 第 2 局：10 个真人；我方均隐藏分 1209、敌方均 1404.8，我 1156
        val s2 = LogScanner.scanPreMatch(lines[1])
        assertNotNull(s2)
        assertEquals(10, s2!!.allies.size + s2.enemies.size)
        assertTrue(s2.allies.none { it.isRobot } && s2.enemies.none { it.isRobot })
        assertEquals(1209.0, s2.allyAvgElo!!, 0.05)
        assertEquals(1404.8, s2.enemyAvgElo!!, 0.05)
        assertEquals(1156.0, s2.myElo!!, 0.0)
        assertTrue("敌方应有双排/车队标记", s2.enemies.any { it.teamLabel != "—" })
        assertTrue("应解析到位置倾向字段", (s2.allies + s2.enemies).any { it.tendency != null })
        assertNotNull("应给出我 vs 队均隐藏分差", s2.deltaVsTeamMean)
        assertNotNull("应给出是否全队最低分", s2.isTeamLowest)
    }



    @Test
    fun gameCandidateMatching() {
        assertTrue(com.gukashare.pajlog.data.GameApps.isGameCandidate("决战！平安京", "com.netease.moba.huawei"))
        assertTrue(com.gukashare.pajlog.data.GameApps.isGameCandidate("平安京", "com.example.anything"))
        assertTrue(com.gukashare.pajlog.data.GameApps.isGameCandidate("随便的名字", "com.netease.moba.vivo"))
        assertFalse(com.gukashare.pajlog.data.GameApps.isGameCandidate("微信", "com.tencent.mm"))
        assertFalse(com.gukashare.pajlog.data.GameApps.isGameCandidate("某游戏", "com.example.game"))
    }



    @Test
    fun heroIdToNameMapping() {
        val h = com.gukashare.pajlog.parse.HeroNames
        assertEquals("般若", h.name("1022"))
        assertEquals("须佐之男", h.name("1135"))
        assertEquals("鸩", h.name("1039"))
        assertEquals("白藏主", h.name("1076"))
        assertEquals("鬼女红叶", h.name("1014"))
        assertEquals("杀生丸", h.name("1072"))
        assertEquals("雪童子", h.name("1059"))
        assertEquals(142, h.size)
        assertEquals("白藏主（1076）", h.display("1076"))
        assertEquals("9999", h.display("9999"))
        assertEquals("—", h.display(null))
        assertEquals("姑获鸟", h.short("1001"))
    }


}

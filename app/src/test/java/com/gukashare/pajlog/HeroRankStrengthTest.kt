package com.gukashare.pajlog

import com.gukashare.pajlog.data.HeroRankRow
import com.gukashare.pajlog.data.HeroRankStrength
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HeroRankStrengthTest {
    @Test
    fun laneWeightsAreNormalizedAndLaneSpecific() {
        for (lane in HeroRankStrength.LANE_ORDER) {
            val w = HeroRankStrength.weightsFor(lane)
            assertEquals(1.0, w.win + w.pick + w.kda + w.kill, 1e-9)
        }
        // 辅助不吃击杀；打野的击杀权重最高；未知分路走默认值
        assertEquals(0.0, HeroRankStrength.weightsFor("辅").kill, 1e-9)
        assertTrue(HeroRankStrength.weightsFor("野").kill > HeroRankStrength.weightsFor("辅").kill)
        assertEquals("未知分路", HeroRankStrength.weightsFor("").label)
        assertEquals(1.0, HeroRankStrength.weightsFor("").let { it.win + it.pick + it.kda + it.kill }, 1e-9)
    }

    @Test
    fun weightedScoreUsesLaneWeightsAndPercentiles() {
        val rows = listOf(
            HeroRankRow("A", winRate = 0.55, battleRate = 0.20, kda = 4.0, avgKills = 5.0, heroType = "4"),
            HeroRankRow("B", winRate = 0.50, battleRate = 0.25, kda = 3.0, avgKills = 2.0, heroType = "6"),
            HeroRankRow("C", winRate = 0.45, battleRate = 0.10, kda = 2.0, avgKills = 4.0, heroType = "2"),
        )
        val lanes = mapOf("A" to "野", "B" to "辅", "C" to "中")
        val result = HeroRankStrength.compute(rows) { lanes.getValue(it) }
        // A 是打野：胜率最高 + 击杀最高 → 第一；B 是辅助：击杀权重为 0，不能靠击杀加分；
        // C 胜率/出场/KDA 都是最低，虽然有击杀百分位 50，但中路击杀权重只有 20%。
        assertEquals(100.0, result.getValue("A").winPct, 1e-9)
        assertEquals(100.0, result.getValue("A").killPct, 1e-9)
        assertEquals(0.0, result.getValue("B").killPct, 1e-9)
        assertEquals(0.0, result.getValue("B").weight.kill, 1e-9)
        assertEquals(0.0, result.getValue("C").winPct, 1e-9)
        assertEquals(50.0, result.getValue("C").killPct, 1e-9)
        assertTrue(result.getValue("A").score > result.getValue("B").score)
        assertTrue(result.getValue("B").score > result.getValue("C").score)
    }

    @Test
    fun nameFuzzySearchSupportsSubstringIdAndSubsequence() {
        assertTrue(HeroRankStrength.nameMatches("白藏主", "1076", ""))
        assertTrue(HeroRankStrength.nameMatches("白藏主", "1076", "白藏"))
        assertTrue(HeroRankStrength.nameMatches("白藏主", "1076", "白主"))
        assertTrue(HeroRankStrength.nameMatches("白藏主", "1076", "白 藏 主"))
        assertTrue(HeroRankStrength.nameMatches("白藏主", "1076", "1076"))
        assertTrue(HeroRankStrength.nameMatches("封魔 白藏主", "9999", "白主"))
        assertFalse(HeroRankStrength.nameMatches("白藏主", "1076", "狐"))
        assertFalse(HeroRankStrength.nameMatches("白藏主", "1076", "主白"))
    }
}

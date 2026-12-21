package com.gukashare.pajlog.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException

/** 官方式神榜单的一条记录（g78_op_stat_hero_rank_new_v2/free_convey）。 */
data class HeroRankRow(
    val heroId: String,
    val winRate: Double,
    val battleRate: Double,
    val kda: Double,
    val avgKills: Double,
    val heroType: String,
) {
    /** hero_type 是官方定位编号（1 侍 / 2 巫 / 3 射 / 4 忍 / 5 守 / 6 祝），可多选。 */
    val roleLabel: String
        get() = Regex("\\d+").findAll(heroType)
            .mapNotNull { it.value.toIntOrNull() }
            .mapNotNull { ROLE_LABELS[it] }
            .joinToString("/")
}

/** 某一天的官方式神榜单快照。 */
data class HeroRankSnapshot(val dateId: String, val rows: List<HeroRankRow>) {
    /** 20261220 → 2026-12-20 */
    val dateLabel: String
        get() = if (dateId.length == 8) {
            "${dateId.substring(0, 4)}-${dateId.substring(4, 6)}-${dateId.substring(6, 8)}"
        } else {
            dateId
        }

    fun row(heroId: String): HeroRankRow? = rows.firstOrNull { it.heroId == heroId }

    /** 按胜率从高到低的排名（从 1 开始）；榜上无此式神返回 null。 */
    fun winRank(heroId: String): Int? =
        rows.sortedByDescending { it.winRate }.indexOfFirst { it.heroId == heroId }
            .takeIf { it >= 0 }?.plus(1)
}

private val ROLE_LABELS: Map<Int, String> = mapOf(
    1 to "侍", 2 to "巫", 3 to "射", 4 to "忍", 5 to "守", 6 to "祝",
)

/**
 * 官方式神数据榜（胜率 / 出场率 / KDA / 场均击杀）。
 *
 * 接口：https://comp-sync.webapp.163.com/g78_op_stat_hero_rank_new_v2/free_convey
 *       ?hero_type=&limit=200&mode=-127  （callback 是可选 JSONP 参数，这里不带，直接拿 JSON）
 *
 * 只有打开榜单/式神详情时才联网 GET 官方公开数据，不上传任何本机信息；成功后按 App 进程缓存。
 */
object HeroRankRepository {
    const val URL =
        "https://comp-sync.webapp.163.com/g78_op_stat_hero_rank_new_v2/free_convey?hero_type=&limit=200&mode=-127"

    @Volatile
    private var cache: HeroRankSnapshot? = null

    fun cached(): HeroRankSnapshot? = cache

    fun clearCache() {
        cache = null
    }

    /** force=false 时优先返回进程内缓存；打开榜单页面时用 force=true 刷新。 */
    suspend fun fetch(force: Boolean = false): HeroRankSnapshot = withContext(Dispatchers.IO) {
        if (!force) cache?.let { return@withContext it }
        val request = Request.Builder()
            .url(URL)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android) paj-log")
            .header("Accept", "application/json")
            .build()
        val snapshot = NetworkClient.client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("官方榜单接口返回 HTTP ${response.code}")
            parse(response.body?.string().orEmpty())
        }
        cache = snapshot
        snapshot
    }

    private fun parse(text: String): HeroRankSnapshot {
        val root = JSONObject(text)
        if (!root.optBoolean("success", false)) throw IOException("官方榜单接口返回 success=false")
        val arr = root.optJSONArray("data") ?: throw IOException("官方榜单缺少 data")
        val rows = ArrayList<HeroRankRow>(arr.length())
        var dateId = ""
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val hid = o.optString("hero_id", "").trim()
            if (hid.isEmpty()) continue
            if (dateId.isEmpty()) dateId = o.optString("dateid", "")
            val win = o.optDouble("win_rate", Double.NaN)
            val battle = o.optDouble("battle_rate", Double.NaN)
            val kda = o.optDouble("kda", Double.NaN)
            val kills = o.optDouble("avg_kill_cnt", Double.NaN)
            if (win.isNaN() || battle.isNaN() || kda.isNaN() || kills.isNaN()) continue
            rows.add(HeroRankRow(hid, win, battle, kda, kills, o.optString("hero_type", "")))
        }
        if (rows.isEmpty()) throw IOException("官方榜单数据为空")
        return HeroRankSnapshot(dateId, rows.sortedByDescending { it.winRate })
    }
}

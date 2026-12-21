package com.gukashare.pajlog.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** 式神技能：由 `hero_details.json` 的 `skills` 解析而来。 */
data class HeroSkillDetail(
    val kind: String,
    val name: String,
    val description: String,
    val growth: List<Pair<String, String>>,
    /** 技能缩略图 URL（g78_pics.path_dict → CDN），空串表示没有 */
    val icon: String = "",
)

/** 式神图片 URL（均来自官方 g78_pics.path_dict）。 */
data class HeroImages(
    /** 式神卡片_新：竖版 256×512 大头照/立绘 */
    val card: String = "",
    /** 式神全身像_新：新版 512×512 全身像（无卡片图时的兜底） */
    val full: String = "",
    /** 式神圆头像_新 */
    val avatar: String = "",
)

/** 单款皮肤（皮肤名称 + 预览大图 + 列表缩略图 URL）。 */
data class HeroSkinDetail(
    val id: String = "",
    val name: String,
    val image: String = "",
    val thumb: String = "",
)

/** 灵咒详情（来自官方 g78_mantra/free_convey）：名称 / 冷却 / 解锁等级 / 技能描述 / 图标 / 预览图。 */
data class HeroMantraDetail(
    val id: String,
    val name: String,
    val cooldown: String = "",
    val unlockLevel: String = "",
    /** 官方原文，保留 #cRRGGBB 颜色标记，由 heroMarkup() 渲染 */
    val description: String = "",
    val icon: String = "",
    /** 灵咒预览图（游戏内演示截图，300×170；部分灵咒官方没有） */
    val preview: String = "",
)

/** 阴阳术详情（来自官方 g78_talent/free_convey）：名称 / 说明（保留颜色标记）/ 图标。 */
data class HeroTalentDetail(
    val id: String,
    val name: String,
    /** 官方原文，保留 #cRRGGBB 颜色标记，由 heroMarkup() 渲染 */
    val description: String = "",
    val icon: String = "",
)

/** 式神详情（离线内置自网易官方 free_convey + g78_pics + g78_mantra + g78_talent 数据，仅保留展示需要的字段）。 */
data class HeroDetail(
    val id: String,
    val name: String,
    val roles: List<String>,
    val lane: String,
    val tags: String,
    val scores: List<Pair<String, String>>,
    val cv: List<String>,
    val baseStats: List<Pair<String, String>>,
    val growthStats: List<Pair<String, String>>,
    val skills: List<HeroSkillDetail>,
    val addOrder: List<Int>,
    val firstFive: List<Int>,
    val addPriority: List<Int>,
    val spirits: List<Int>,
    val onmyoji: List<Int>,
    val equipment: List<Pair<String, List<String>>>,
    val bio: String,
    val guide: String,
    val skins: List<HeroSkinDetail>,
    val images: HeroImages = HeroImages(),
)

/**
 * 读取打包在 assets/hero_details.json 的式神详情。
 *
 * 数据由 scripts/update-heroes.py 从网易公开接口生成；GitHub Actions（hero-names.yml）每周校验/更新。
 * 第一次打开详情时解析整份 JSON（142 位式神，约 700KB）并缓存在内存，之后只是查表。
 * 仅本机离线读取，不联网。
 */
object HeroDetailsRepository {

    private val BASE_ORDER = listOf(
        "生命值", "生命恢复", "魔法上限", "魔法回复", "物理伤害", "护甲", "魔抗",
        "攻击速度", "攻速加成", "移动速度", "攻击后摇",
    )
    private val SCORE_ORDER = listOf("输出", "生存", "控制", "增益", "敏捷", "难度")
    private val GROWTH_ORDER = listOf("冷却", "消耗")

    private var cache: Map<String, HeroDetail>? = null
    private var mantraCache: Map<String, HeroMantraDetail>? = null
    private var talentCache: Map<String, HeroTalentDetail>? = null

    /** 加载某位式神详情；找不到或资源异常时返回 null（界面显示回退提示）。 */
    @Synchronized
    fun load(context: Context, id: String?): HeroDetail? {
        if (id.isNullOrBlank()) return null
        val map = cache ?: runCatching { parse(context.applicationContext) }.getOrElse { return null }
            .also { cache = it }
        return map[id.trim()]
    }

    /** 加载灵咒（如 10005 → 瞬步）；找不到或资源异常时返回 null。 */
    @Synchronized
    fun loadMantra(context: Context, id: String?): HeroMantraDetail? {
        if (id.isNullOrBlank()) return null
        val map = mantraCache ?: runCatching { parseMantras(context.applicationContext) }.getOrElse { return null }
            .also { mantraCache = it }
        return map[id.trim()]
    }

    /** 加载阴阳术（如 7 → 秘术·豹袭）；找不到或资源异常时返回 null。id=0 是空槽位，不传入。 */
    @Synchronized
    fun loadTalent(context: Context, id: String?): HeroTalentDetail? {
        if (id.isNullOrBlank() || id == "0") return null
        val map = talentCache ?: runCatching { parseTalents(context.applicationContext) }.getOrElse { return null }
            .also { talentCache = it }
        return map[id.trim()]
    }

    @Synchronized
    fun clearCache() {
        cache = null
        mantraCache = null
        talentCache = null
    }

    private fun parseTalents(context: Context): Map<String, HeroTalentDetail> {
        val text = context.assets.open("hero_details.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        val obj = JSONObject(text).optJSONObject("talents") ?: return emptyMap()
        val out = LinkedHashMap<String, HeroTalentDetail>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val t = obj.optJSONObject(k) ?: continue
            out[k] = HeroTalentDetail(
                id = k,
                name = t.optString("name", ""),
                description = t.optString("description", ""),
                icon = t.optString("icon", ""),
            )
        }
        return out
    }

    private fun parseMantras(context: Context): Map<String, HeroMantraDetail> {
        val text = context.assets.open("hero_details.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        val obj = JSONObject(text).optJSONObject("mantras") ?: return emptyMap()
        val out = LinkedHashMap<String, HeroMantraDetail>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val m = obj.optJSONObject(k) ?: continue
            out[k] = HeroMantraDetail(
                id = k,
                name = m.optString("name", ""),
                cooldown = pretty(m.opt("cooldown")),
                unlockLevel = pretty(m.opt("unlockLevel")),
                description = m.optString("description", ""),
                icon = m.optString("icon", ""),
                preview = m.optString("preview", ""),
            )
        }
        return out
    }

    private fun parse(context: Context): Map<String, HeroDetail> {
        val text = context.assets.open("hero_details.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        val heroes = JSONObject(text).optJSONObject("heroes") ?: return emptyMap()
        val out = LinkedHashMap<String, HeroDetail>()
        val keys = heroes.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val o = heroes.optJSONObject(k) ?: continue
            out[k] = parseHero(k, o)
        }
        return out
    }

    private fun parseHero(key: String, o: JSONObject): HeroDetail {
        val skills = ArrayList<HeroSkillDetail>()
        val skillArr = o.optJSONArray("skills")
        if (skillArr != null) {
            for (i in 0 until skillArr.length()) {
                val s = skillArr.optJSONObject(i) ?: continue
                val growth = statPairs(s.optJSONObject("growth"), GROWTH_ORDER)
                skills.add(
                    HeroSkillDetail(
                        kind = s.optString("kind", ""),
                        name = s.optString("name", ""),
                        description = s.optString("desc", ""),
                        growth = growth,
                        icon = s.optString("icon", ""),
                    )
                )
            }
        }
        val equipment = ArrayList<Pair<String, List<String>>>()
        val equip = o.optJSONObject("equip")
        if (equip != null) {
            val lists = LinkedHashMap<String, List<String>>()
            val descs = HashMap<String, String>()
            val keys = equip.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                when (val v = equip.opt(k)) {
                    is JSONArray -> lists[k] = stringList(v)
                    is String -> descs[k] = v
                    else -> {}
                }
            }
            for ((key, items) in lists) {
                if (items.isEmpty()) continue
                val desc = descs[key + "-说明"] ?: descs[key]
                val label = key.removePrefix("推荐装备-") + if (!desc.isNullOrBlank()) "（$desc）" else ""
                equipment.add(label to items)
            }
            equipment.sortWith(compareBy({ if (it.first.contains("默认方案")) 0 else 2 }, { it.first }))
        }
        val skins = ArrayList<HeroSkinDetail>()
        val skinArr = o.optJSONArray("skins")
        if (skinArr != null) {
            for (i in 0 until skinArr.length()) {
                val s = skinArr.optJSONObject(i) ?: continue
                skins.add(
                    HeroSkinDetail(
                        id = s.optString("id", ""),
                        name = s.optString("name", ""),
                        image = s.optString("image", ""),
                        thumb = s.optString("thumb", ""),
                    )
                )
            }
        }
        val imgObj = o.optJSONObject("images")
        val images = HeroImages(
            card = imgObj?.optString("card", "") ?: "",
            full = imgObj?.optString("full", "") ?: "",
            avatar = imgObj?.optString("avatar", "") ?: "",
        )
        return HeroDetail(
            id = key,
            name = o.optString("name", key),
            roles = stringList(o.optJSONArray("roles")),
            lane = o.optString("lane", ""),
            tags = o.optString("tags", ""),
            scores = statPairs(o.optJSONObject("score"), SCORE_ORDER),
            cv = stringList(o.optJSONArray("cv")),
            baseStats = statPairs(o.optJSONObject("base"), BASE_ORDER),
            growthStats = statPairs(o.optJSONObject("growth"), BASE_ORDER),
            skills = skills,
            addOrder = intList(o.optJSONArray("addOrder")),
            firstFive = intList(o.optJSONArray("firstFive")),
            addPriority = intList(o.optJSONArray("addPriority")),
            spirits = intList(o.optJSONArray("spirits")),
            onmyoji = intList(o.optJSONArray("onmyoji")),
            equipment = equipment,
            bio = o.optString("bio", ""),
            guide = o.optString("guide", ""),
            skins = skins,
            images = images,
        )
    }

    /** JSONObject → 有序 (名称, 值) 列表：优先按 preferred 排，其余按字母序。 */
    private fun statPairs(o: JSONObject?, preferred: List<String>): List<Pair<String, String>> {
        if (o == null) return emptyList()
        val out = ArrayList<Pair<String, String>>()
        val seen = HashSet<String>()
        for (k in preferred) {
            if (!o.has(k)) continue
            val v = pretty(o.opt(k))
            if (v.isNotBlank()) out.add(k to v)
            seen.add(k)
        }
        val rest = ArrayList<String>()
        val keys = o.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            if (k !in seen) rest.add(k)
        }
        rest.sort()
        for (k in rest) {
            val v = pretty(o.opt(k))
            if (v.isNotBlank()) out.add(k to v)
        }
        return out
    }

    private fun pretty(v: Any?): String {
        if (v == null || v === JSONObject.NULL) return ""
        return when (v) {
            is JSONArray -> {
                val parts = ArrayList<String>()
                for (i in 0 until v.length()) {
                    val s = pretty(v.opt(i))
                    if (s.isNotBlank()) parts.add(s)
                }
                parts.joinToString(" / ")
            }
            is Number -> {
                val d = v.toDouble()
                if (d.isFinite() && d == Math.floor(d)) d.toLong().toString() else v.toString()
            }
            else -> v.toString()
        }
    }

    private fun stringList(a: JSONArray?): List<String> {
        if (a == null) return emptyList()
        val out = ArrayList<String>()
        for (i in 0 until a.length()) {
            val v = a.opt(i)
            if (v == null || v === JSONObject.NULL) continue
            val s = v.toString().trim()
            if (s.isNotEmpty()) out.add(s)
        }
        return out
    }

    private fun intList(a: JSONArray?): List<Int> {
        if (a == null) return emptyList()
        val out = ArrayList<Int>()
        for (i in 0 until a.length()) {
            val v = a.opt(i)
            if (v == null || v === JSONObject.NULL) continue
            val n = v.toString().toIntOrNull() ?: continue
            out.add(n)
        }
        return out
    }
}

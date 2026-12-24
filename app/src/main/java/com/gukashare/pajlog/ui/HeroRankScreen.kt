package com.gukashare.pajlog.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Leaderboard
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gukashare.pajlog.data.HeroDetailsRepository
import com.gukashare.pajlog.data.HeroRankRepository
import com.gukashare.pajlog.data.HeroRankRow
import com.gukashare.pajlog.data.HeroRankStrength
import com.gukashare.pajlog.data.HeroStrengthScore
import com.gukashare.pajlog.parse.HeroNames
import kotlinx.coroutines.launch
import java.util.Locale

internal fun heroRankPct(v: Double): String = String.format(Locale.US, "%.2f%%", v * 100)
internal fun heroRankDecimal(v: Double): String = String.format(Locale.US, "%.2f", v)

private enum class RankSort(val label: String) {
    WIN("胜率"),
    PICK("出场率"),
    KDA("KDA"),
    KILL("场均击杀"),
    WEIGHTED("分路加权"),
}

private fun sortRankRows(
    rows: List<HeroRankRow>,
    mode: RankSort,
    weighted: Map<String, HeroStrengthScore>,
): List<HeroRankRow> = when (mode) {
    RankSort.WIN -> rows.sortedByDescending { it.winRate }
    RankSort.PICK -> rows.sortedByDescending { it.battleRate }
    RankSort.KDA -> rows.sortedByDescending { it.kda }
    RankSort.KILL -> rows.sortedByDescending { it.avgKills }
    RankSort.WEIGHTED -> rows.sortedWith(
        compareByDescending<HeroRankRow> { weighted[it.heroId]?.score ?: -1.0 }
            .thenByDescending { it.winRate }
            .thenByDescending { it.kda }
            .thenBy { it.heroId }
    )
}

/** 首页入口卡片。 */
@Composable
fun HeroRankEntryCard(onOpen: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Leaderboard, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text("式神胜率榜（官方数据）", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
            Text(
                "查看官方式神胜率、出场率、KDA、场均击杀；支持按式神名称模糊搜索、按分路筛选，以及按分路特征加权的参考排名。点式神看详情，不需要 Shizuku，联网加载官方公开数据。",
                fontSize = 13.sp,
            )
            Button(onClick = onOpen) {
                Icon(Icons.Default.Leaderboard, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("查看式神胜率榜")
            }
        }
    }
}

/**
 * 官方式神数据榜页面：
 *   * 打开时通过 OkHttp 实时 GET g78_op_stat_hero_rank_new_v2/free_convey（无 callback 直接返回 JSON）
 *   * 数据按 App 进程缓存；可手动刷新；失败显示错误与重试
 *   * 可按胜率 / 出场率 / KDA / 场均击杀排序；另提供社区口径的「分路加权」参考排名
 *   * 支持按式神名称模糊搜索、按主推荐分路（上/中/野/下/辅）筛选；点式神打开已有的离线式神详情
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HeroRankScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    var snapshot by remember { mutableStateOf(HeroRankRepository.cached()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var sortMode by remember { mutableStateOf(RankSort.WIN) }
    var selectedHero by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var laneFilter by remember { mutableStateOf<String?>(null) }
    var showWeightInfo by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun reload(force: Boolean) {
        if (loading) return
        loading = true
        error = null
        scope.launch {
            try {
                snapshot = HeroRankRepository.fetch(force)
            } catch (t: Throwable) {
                error = t.message ?: "加载失败"
            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(Unit) { reload(true) }

    val snap = snapshot
    val laneById = remember(snap) {
        snap?.rows?.associate { row ->
            row.heroId to (HeroDetailsRepository.load(context, row.heroId)?.lane ?: "")
        } ?: emptyMap()
    }
    val weighted = remember(snap, laneById) {
        snap?.let { s -> HeroRankStrength.compute(s.rows) { id -> laneById[id].orEmpty() } } ?: emptyMap()
    }
    val shownRows = remember(snap, sortMode, query, laneFilter, laneById, weighted) {
        if (snap == null) emptyList() else {
            val filtered = snap.rows.filter { row ->
                val laneOk = laneFilter == null || laneById[row.heroId].orEmpty() == laneFilter
                laneOk && HeroRankStrength.nameMatches(HeroNames.short(row.heroId), row.heroId, query)
            }
            sortRankRows(filtered, sortMode, weighted)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("式神胜率榜", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        }
    ) { pad ->
        LazyColumn(
            modifier = Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Leaderboard, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text("式神数据榜（官方）", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        }
                        val s = snapshot
                        if (s != null) {
                            val countLine = if (shownRows.size == s.rows.size) {
                                "数据日期 ${s.dateLabel} · ${s.rows.size} 位式神"
                            } else {
                                "数据日期 ${s.dateLabel} · 匹配 ${shownRows.size} / ${s.rows.size} 位式神"
                            }
                            Text(countLine, fontSize = 12.sp)
                        } else {
                            Text("正在加载官方数据…", fontSize = 12.sp, color = MaterialTheme.colorScheme.outline)
                        }
                        Text(
                            "胜率 / 出场率 / KDA / 场均击杀来自官方公开数据；点式神可查看详情。",
                            fontSize = 11.sp, color = MaterialTheme.colorScheme.outline,
                        )

                        // 名称模糊搜索
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            placeholder = { Text("按式神名称模糊搜索（如「白藏」「白主」）", fontSize = 12.sp) },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            trailingIcon = {
                                if (query.isNotEmpty()) {
                                    IconButton(onClick = { query = "" }) {
                                        Icon(Icons.Default.Close, contentDescription = "清空搜索")
                                    }
                                }
                            },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = {}),
                        )

                        // 分路筛选
                        Row(verticalAlignment = Alignment.Top) {
                            Icon(
                                Icons.Default.FilterList,
                                contentDescription = "按分路筛选",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(top = 6.dp, end = 6.dp).size(18.dp),
                            )
                            FlowRow(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                FilterChip(
                                    selected = laneFilter == null,
                                    onClick = { laneFilter = null },
                                    label = { Text("全部分路", fontSize = 11.sp) },
                                )
                                HeroRankStrength.LANE_ORDER.forEach { lane ->
                                    FilterChip(
                                        selected = laneFilter == lane,
                                        onClick = { laneFilter = lane },
                                        label = { Text(HeroRankStrength.laneLabel(lane), fontSize = 11.sp) },
                                    )
                                }
                            }
                        }

                        // 排序方式（含分路加权）
                        Row(verticalAlignment = Alignment.Top) {
                            Icon(
                                Icons.Default.Sort,
                                contentDescription = "排序方式",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(top = 6.dp, end = 6.dp).size(18.dp),
                            )
                            FlowRow(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                RankSort.entries.forEach { mode ->
                                    FilterChip(
                                        selected = sortMode == mode,
                                        onClick = { sortMode = mode },
                                        label = { Text(mode.label, fontSize = 11.sp) },
                                        leadingIcon = if (mode == RankSort.WEIGHTED) {
                                            {
                                                Icon(
                                                    Icons.Default.AutoAwesome,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(14.dp),
                                                )
                                            }
                                        } else null,
                                    )
                                }
                            }
                            IconButton(onClick = { reload(true) }, enabled = !loading) {
                                Icon(
                                    Icons.Default.Refresh,
                                    contentDescription = if (loading) "刷新中" else "刷新官方数据",
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (sortMode == RankSort.WEIGHTED) {
                                Text(
                                    "分路加权为社区参考指标（非官方），按主推荐分路对四项数据加权。",
                                    modifier = Modifier.weight(1f),
                                    fontSize = 10.5.sp, color = MaterialTheme.colorScheme.outline,
                                )
                            } else {
                                Spacer(Modifier.weight(1f))
                            }
                            TextButton(onClick = { showWeightInfo = true }) {
                                Icon(Icons.Default.Info, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("加权说明", fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
            if (loading) {
                item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
            }
            error?.let { msg ->
                item {
                    Card(Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "加载失败：$msg",
                                modifier = Modifier.weight(1f),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.error,
                            )
                            TextButton(onClick = { reload(true) }, enabled = !loading) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("重试")
                            }
                        }
                    }
                }
            }
            if (snap == null) {
                if (loading) {
                    item {
                        Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                }
            } else {
                if (shownRows.isEmpty()) {
                    item {
                        Card(Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    Icons.Default.SearchOff,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.outline,
                                    modifier = Modifier.size(36.dp),
                                )
                                Text("没有匹配的式神", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                Text("试试其他名称或分路；也可以清空筛选查看全部。", fontSize = 11.sp, color = MaterialTheme.colorScheme.outline)
                                TextButton(onClick = { query = ""; laneFilter = null }) {
                                    Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("清空搜索和分路筛选")
                                }
                            }
                        }
                    }
                } else {
                    itemsIndexed(shownRows, key = { _, row -> row.heroId }) { idx, row ->
                        RankRowCard(
                            rank = idx + 1,
                            row = row,
                            lane = laneById[row.heroId].orEmpty(),
                            strength = weighted[row.heroId],
                            sortMode = sortMode,
                        ) { selectedHero = row.heroId }
                    }
                }
                item {
                    Text(
                        "数据来源：网易官方 g78_op_stat_hero_rank_new_v2/free_convey · 每日更新；图片与详情文字来自本机离线资源。分路加权为社区参考，不代表官方排名或强度结论。",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.outline,
                    )
                }
            }
        }
    }

    selectedHero?.let { id -> HeroDetailDialog(heroId = id) { selectedHero = null } }
    if (showWeightInfo) {
        WeightInfoDialog(onDismiss = { showWeightInfo = false })
    }
}

@Composable
private fun WeightInfoDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text("分路加权说明") },
        text = {
            Column(
                Modifier.heightIn(max = 430.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    "「分路加权」是社区自定的参考排名，不是官方强度榜，也不是官方排名。",
                    fontWeight = FontWeight.SemiBold, fontSize = 12.sp,
                )
                Text(
                    "对官方四项数据分别换算成全榜百分位（0–100），再按式神的主推荐分路取不同权重：\n" +
                        "分数 = 胜率百分位×胜率权重 + 出场率百分位×出场率权重 + KDA百分位×KDA权重 + 场均击杀百分位×击杀权重。",
                    fontSize = 12.sp,
                )
                HeroRankStrength.LANE_ORDER.forEach { lane ->
                    val w = HeroRankStrength.weightsFor(lane)
                    Text(
                        "${w.label}：胜率 ${(w.win * 100).toInt()}% · 出场率 ${(w.pick * 100).toInt()}% · KDA ${(w.kda * 100).toInt()}% · 场均击杀 ${(w.kill * 100).toInt()}%",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Text(
                    "未知分路：胜率 40% · 出场率 20% · KDA 20% · 场均击杀 20%。\n\n" +
                        "权重理由：上路更看对线与生存（胜率/KDA）；打野提高击杀权重；中路较均衡；下路更看持续输出与生存；辅助的击杀权重为 0（不吃击杀）。\n\n" +
                        "百分位越高 = 在全部式神里该项越靠前。官方出场率本身受人气、版本和分路影响，加权结果只做横向参考；样本小或版本变动时会有波动，请结合官方原始数据判断。",
                    fontSize = 11.sp, color = MaterialTheme.colorScheme.outline,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("知道了")
            }
        },
    )
}

@Composable
private fun RankRowCard(
    rank: Int,
    row: HeroRankRow,
    lane: String,
    strength: HeroStrengthScore?,
    sortMode: RankSort,
    onClick: () -> Unit,
) {
    val name = HeroNames.short(row.heroId)
    Card(modifier = Modifier.fillMaxWidth().clickable { onClick() }) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                rank.toString(),
                modifier = Modifier.width(30.dp),
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = if (rank <= 3) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (rank <= 3) {
                        Icon(
                            Icons.Default.EmojiEvents,
                            contentDescription = "前 3 名",
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(name, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    val sub = listOfNotNull(
                        lane.takeIf { it.isNotBlank() }?.let { HeroRankStrength.laneLabel(it) },
                        row.roleLabel.takeIf { it.isNotBlank() },
                    ).joinToString(" · ")
                    if (sub.isNotBlank()) {
                        Spacer(Modifier.width(6.dp))
                        Text(sub, fontSize = 10.sp, color = MaterialTheme.colorScheme.outline)
                    }
                }
                if (sortMode == RankSort.WEIGHTED && strength != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            "分路加权 ${String.format(Locale.US, "%.1f", strength.score)}",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                Text("胜率 ${heroRankPct(row.winRate)} · 出场率 ${heroRankPct(row.battleRate)}", fontSize = 12.sp)
                Text(
                    "KDA ${heroRankDecimal(row.kda)} · 场均击杀 ${heroRankDecimal(row.avgKills)}",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.outline,
                )
            }
            Icon(Icons.Default.ChevronRight, contentDescription = "查看 $name 详情", tint = MaterialTheme.colorScheme.outline)
        }
    }
}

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gukashare.pajlog.data.HeroRankRepository
import com.gukashare.pajlog.data.HeroRankRow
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
}

private fun sortRankRows(rows: List<HeroRankRow>, mode: RankSort): List<HeroRankRow> = when (mode) {
    RankSort.WIN -> rows.sortedByDescending { it.winRate }
    RankSort.PICK -> rows.sortedByDescending { it.battleRate }
    RankSort.KDA -> rows.sortedByDescending { it.kda }
    RankSort.KILL -> rows.sortedByDescending { it.avgKills }
}

/** 首页入口卡片。 */
@Composable
fun HeroRankEntryCard(onOpen: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("式神胜率榜（官方数据）", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text(
                "查看官方式神胜率、出场率、KDA、场均击杀；可按胜率 / 出场率 / KDA / 场均击杀排序，点式神看详情。不需要 Shizuku，联网加载官方公开数据。",
                fontSize = 13.sp,
            )
            Button(onClick = onOpen) { Text("查看式神胜率榜") }
        }
    }
}

/**
 * 官方式神数据榜页面：
 *   * 打开时通过 OkHttp 实时 GET g78_op_stat_hero_rank_new_v2/free_convey（无 callback 直接返回 JSON）
 *   * 数据按 App 进程缓存；可手动刷新；失败显示错误与重试
 *   * 可按胜率 / 出场率 / KDA / 场均击杀排序；点式神打开已有的离线式神详情
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HeroRankScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    var snapshot by remember { mutableStateOf(HeroRankRepository.cached()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var sortMode by remember { mutableStateOf(RankSort.WIN) }
    var selectedHero by remember { mutableStateOf<String?>(null) }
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
    val sortedRows = remember(snap?.dateId, snap?.rows, sortMode) {
        snap?.let { sortRankRows(it.rows, sortMode) } ?: emptyList()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("式神胜率榜", fontWeight = FontWeight.Bold) },
                navigationIcon = { TextButton(onClick = onBack) { Text("‹ 返回") } },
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
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("式神数据榜（官方）", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        val snap = snapshot
                        if (snap != null) {
                            Text("数据日期 ${snap.dateLabel} · ${snap.rows.size} 位式神", fontSize = 12.sp)
                            Text(
                                "胜率 / 出场率 / KDA / 场均击杀来自官方公开数据；点式神名查看详情。",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.outline,
                            )
                        } else {
                            Text("正在加载官方数据…", fontSize = 12.sp, color = MaterialTheme.colorScheme.outline)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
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
                                    )
                                }
                            }
                            TextButton(onClick = { reload(true) }, enabled = !loading) {
                                Text(if (loading) "刷新中…" else "刷新")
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
                            TextButton(onClick = { reload(true) }, enabled = !loading) { Text("重试") }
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
                itemsIndexed(sortedRows, key = { _, row -> row.heroId }) { idx, row ->
                    RankRowCard(idx + 1, row) { selectedHero = row.heroId }
                }
                item {
                    Text(
                        "数据来源：网易官方 g78_op_stat_hero_rank_new_v2/free_convey · 每日更新；图片与详情文字来自本机离线资源。",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.outline,
                    )
                }
            }
        }
    }

    selectedHero?.let { id -> HeroDetailDialog(heroId = id) { selectedHero = null } }
}

@Composable
private fun RankRowCard(rank: Int, row: HeroRankRow, onClick: () -> Unit) {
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
                    Text(HeroNames.short(row.heroId), fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    if (row.roleLabel.isNotBlank()) {
                        Spacer(Modifier.width(6.dp))
                        Text(row.roleLabel, fontSize = 10.sp, color = MaterialTheme.colorScheme.outline)
                    }
                }
                Text("胜率 ${heroRankPct(row.winRate)} · 出场率 ${heroRankPct(row.battleRate)}", fontSize = 12.sp)
                Text(
                    "KDA ${heroRankDecimal(row.kda)} · 场均击杀 ${heroRankDecimal(row.avgKills)}",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.outline,
                )
            }
            Text("›", fontSize = 20.sp, color = MaterialTheme.colorScheme.outline)
        }
    }
}

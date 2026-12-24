package com.gukashare.pajlog.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.gukashare.pajlog.data.HeroDetail
import com.gukashare.pajlog.data.HeroDetailsRepository
import com.gukashare.pajlog.data.HeroMantraDetail
import com.gukashare.pajlog.data.HeroRankRepository
import com.gukashare.pajlog.data.HeroSkillDetail
import com.gukashare.pajlog.data.HeroSkinDetail
import com.gukashare.pajlog.data.HeroTalentDetail

/**
 * 点击对局卡片里的式神名 / Ban 名后弹窗展示的式神详情。
 * 数据完全来自离线内置的 assets/hero_details.json；找不到时给出回退提示。
 */
@Composable
fun HeroDetailDialog(heroId: String, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val detail = remember(heroId) { HeroDetailsRepository.load(ctx, heroId) }
    val mantras = remember(heroId) {
        detail?.spirits?.mapNotNull { HeroDetailsRepository.loadMantra(ctx, it.toString()) } ?: emptyList()
    }
    val talents = remember(heroId) {
        detail?.onmyoji?.filter { it != 0 }?.mapNotNull { HeroDetailsRepository.loadTalent(ctx, it.toString()) } ?: emptyList()
    }
    // 官方胜率榜数据（缓存内直接用；没有则后台拉一次，失败不影响离线详情）
    var rankSnapshot by remember(heroId) { mutableStateOf(HeroRankRepository.cached()) }
    var rankRow by remember(heroId) { mutableStateOf(rankSnapshot?.row(heroId)) }
    LaunchedEffect(heroId) {
        if (rankRow == null) {
            val loaded = runCatching { HeroRankRepository.fetch() }.getOrNull()
            if (loaded != null) {
                rankSnapshot = loaded
                rankRow = loaded.row(heroId)
            }
        }
    }
    val dark = isSystemInDarkTheme()
    val maxHeight = (LocalConfiguration.current.screenHeightDp * 0.87f).dp
    var previewSkin by remember { mutableStateOf<HeroSkinDetail?>(null) }
    var previewMantra by remember { mutableStateOf<HeroMantraDetail?>(null) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 18.dp)
                .heightIn(max = maxHeight),
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (detail == null) {
                    DialogHeader("式神详情", null, onDismiss)
                    Text("没有找到 ID 为 $heroId 的式神详情数据。", fontSize = 13.sp)
                } else {
                    Header(detail, onDismiss)
                    Row(verticalAlignment = Alignment.Top) {
                        val portraitUrl = detail.images.card.ifBlank {
                            detail.images.full.ifBlank { detail.images.avatar }
                        }
                        RemoteImage(
                            url = portraitUrl,
                            contentDescription = "${detail.name} 式神大头照",
                            fallbackLabel = detail.name,
                            fallbackFontSize = 30.sp,
                            modifier = Modifier
                                .width(108.dp)
                                .height(216.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            MetaLine(detail)
                            if (detail.scores.isNotEmpty()) {
                                Text(
                                    detail.scores.joinToString(" · ") { "${it.first} ${it.second}" },
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            if (detail.cv.isNotEmpty()) {
                                Text("CV：${detail.cv.joinToString(" / ")}", fontSize = 11.sp, color = MaterialTheme.colorScheme.outline)
                            }
                        }
                    }
                    val rr = rankRow
                    if (rr != null) {
                        val snapDate = rankSnapshot?.dateLabel.orEmpty()
                        val winRank = rankSnapshot?.winRank(heroId)
                        Text(
                            buildString {
                                append("官方数据")
                                if (snapDate.isNotBlank()) append(" $snapDate")
                                append("：胜率 ${heroRankPct(rr.winRate)} · 出场率 ${heroRankPct(rr.battleRate)} · KDA ${heroRankDecimal(rr.kda)} · 场均击杀 ${heroRankDecimal(rr.avgKills)}")
                                if (winRank != null) append(" · 胜率第 $winRank 位")
                            },
                            fontSize = 11.sp,
                            lineHeight = 16.sp,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }

                    if (detail.skills.isNotEmpty()) {
                        SectionDivider("技能")
                        detail.skills.forEach { SkillBlock(it, dark) }
                    }
                    if (detail.baseStats.isNotEmpty() || detail.growthStats.isNotEmpty()) {
                        SectionDivider("基础属性 / 成长")
                        if (detail.baseStats.isNotEmpty()) {
                            Text(
                                "基础  " + detail.baseStats.joinToString("  ") { "${it.first} ${it.second}" },
                                fontSize = 12.sp, lineHeight = 17.sp,
                            )
                        }
                        if (detail.growthStats.isNotEmpty()) {
                            Text(
                                "成长  " + detail.growthStats.joinToString("  ") { "${it.first} +${it.second}" },
                                fontSize = 12.sp, lineHeight = 17.sp,
                            )
                        }
                    }
                    val buildText = buildList {
                        if (detail.firstFive.isNotEmpty()) add("前五级 ${detail.firstFive.joinToString("-")}")
                        if (detail.addOrder.isNotEmpty()) add("顺序 ${detail.addOrder.joinToString("-")}")
                        if (detail.addPriority.isNotEmpty()) add("优先级 ${detail.addPriority.joinToString("-")}")
                    }.joinToString(" · ")
                    if (buildText.isNotEmpty()) {
                        SectionDivider("推荐加点（数字为技能位）")
                        Text(buildText, fontSize = 12.sp, lineHeight = 17.sp)
                    }
                    if (detail.spirits.isNotEmpty()) {
                        SectionDivider("推荐灵咒")
                        detail.spirits.forEach { id ->
                            val m = mantras.firstOrNull { it.id == id.toString() }
                            if (m != null) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                                        .clickable { previewMantra = m }
                                        .padding(8.dp),
                                    verticalAlignment = Alignment.Top,
                                ) {
                                    RemoteImage(
                                        url = m.icon,
                                        contentDescription = "${m.name} 灵咒图标",
                                        fallbackLabel = m.name,
                                        fallbackFontSize = 18.sp,
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(MaterialTheme.colorScheme.surface),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(m.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                            Spacer(Modifier.width(6.dp))
                                            val cooldownText = buildList {
                                                if (m.cooldown.isNotBlank()) add("冷却 ${m.cooldown}s")
                                                if (m.unlockLevel.isNotBlank()) add("解锁 Lv.${m.unlockLevel}")
                                            }.joinToString(" · ")
                                            Text(cooldownText, fontSize = 10.sp, color = MaterialTheme.colorScheme.outline)
                                            Spacer(Modifier.weight(1f))
                                            if (m.preview.isNotBlank()) {
                                                Text("预览 ›", fontSize = 10.sp, color = MaterialTheme.colorScheme.primary)
                                            }
                                        }
                                        // 灵咒描述同样是官方富文本：有颜色标记就染色
                                        Text(heroMarkup(m.description, dark), fontSize = 12.sp, lineHeight = 17.sp)
                                    }
                                }
                            } else {
                                Text("灵咒 ID $id（未收录）", fontSize = 12.sp, lineHeight = 17.sp)
                            }
                        }
                        if (mantras.any { it.preview.isNotBlank() }) {
                            Text("点灵咒卡片查看预览图（官方演示截图）", fontSize = 10.sp, color = MaterialTheme.colorScheme.outline)
                        }
                    }
                    if (detail.onmyoji.any { it != 0 }) {
                        SectionDivider("推荐阴阳术")
                        // 官方数据用 0 表示空槽位，不展示
                        detail.onmyoji.filter { it != 0 }.forEach { id ->
                            val t = talents.firstOrNull { it.id == id.toString() }
                            if (t != null) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                                        .padding(8.dp),
                                    verticalAlignment = Alignment.Top,
                                ) {
                                    RemoteImage(
                                        url = t.icon,
                                        contentDescription = "${t.name} 阴阳术图标",
                                        fallbackLabel = t.name,
                                        fallbackFontSize = 18.sp,
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(MaterialTheme.colorScheme.surface),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Text(t.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                        // 阴阳术说明同样按官方标记染色
                                        Text(heroMarkup(t.description, dark), fontSize = 12.sp, lineHeight = 17.sp)
                                    }
                                }
                            } else {
                                Text("阴阳术 ID $id（未收录）", fontSize = 12.sp, lineHeight = 17.sp)
                            }
                        }
                    }
                    if (detail.equipment.isNotEmpty()) {
                        SectionDivider("推荐装备")
                        detail.equipment.forEach { (label, items) ->
                            Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Text(items.joinToString("、"), fontSize = 12.sp, lineHeight = 17.sp)
                            Spacer(Modifier.height(2.dp))
                        }
                    }
                    if (detail.guide.isNotBlank()) {
                        SectionDivider("式神攻略")
                        Text(heroMarkup(detail.guide, dark), fontSize = 12.sp, lineHeight = 18.sp)
                    }
                    if (detail.bio.isNotBlank()) {
                        SectionDivider("式神传记")
                        Text(heroMarkup(detail.bio, dark), fontSize = 12.sp, lineHeight = 18.sp)
                    }
                    if (detail.skins.isNotEmpty()) {
                        SectionDivider("皮肤（${detail.skins.size}）")
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            detail.skins.forEach { skin ->
                                Column(
                                    modifier = Modifier.width(96.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    RemoteImage(
                                        url = skin.thumb.ifBlank { skin.image },
                                        contentDescription = "${detail.name} 皮肤 ${skin.name}",
                                        fallbackLabel = skin.name,
                                        modifier = Modifier
                                            .width(96.dp)
                                            .aspectRatio(1f)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant)
                                            .clickable { previewSkin = skin },
                                    )
                                    Text(
                                        skin.name,
                                        fontSize = 10.5.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                        }
                        Text("点缩略图看大图", fontSize = 10.sp, color = MaterialTheme.colorScheme.outline)
                    }
                    Text(
                        "数据来自网易式神数据接口（free_convey + g78_pics）；图片加载需联网，离线时显示占位。",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.outline,
                    )
                }
            }
        }
    }
    previewSkin?.let { skin -> SkinPreviewDialog(skin) { previewSkin = null } }
    previewMantra?.let { m -> MantraPreviewDialog(m, dark) { previewMantra = null } }
}

@Composable
private fun MantraPreviewDialog(mantra: HeroMantraDetail, dark: Boolean, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 20.dp),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    RemoteImage(
                        url = mantra.icon,
                        contentDescription = "${mantra.name} 灵咒图标",
                        fallbackLabel = mantra.name,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(mantra.name, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        val cooldownText = buildList {
                            if (mantra.cooldown.isNotBlank()) add("冷却 ${mantra.cooldown}s")
                            if (mantra.unlockLevel.isNotBlank()) add("解锁 Lv.${mantra.unlockLevel}")
                        }.joinToString(" · ")
                        if (cooldownText.isNotBlank()) {
                            Text(cooldownText, fontSize = 11.sp, color = MaterialTheme.colorScheme.outline)
                        }
                    }
                }
                Text(
                    heroMarkup(mantra.description, dark),
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (mantra.preview.isNotBlank()) {
                    RemoteImage(
                        url = mantra.preview,
                        contentDescription = "${mantra.name} 灵咒预览图",
                        fallbackLabel = mantra.name,
                        fallbackFontSize = 30.sp,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(300f / 170f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    )
                    Text("灵咒预览 · 官方游戏内演示", fontSize = 10.sp, color = MaterialTheme.colorScheme.outline)
                } else {
                    Text("官方暂未提供该灵咒的预览图", fontSize = 10.sp, color = MaterialTheme.colorScheme.outline)
                }
                TextButton(onClick = onDismiss) {
                Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("关闭")
            }
            }
        }
    }
}

@Composable
private fun SkinPreviewDialog(skin: HeroSkinDetail, onDismiss: () -> Unit) {
    val url = skin.image.ifBlank { skin.thumb }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 20.dp),
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("皮肤 · ${skin.name}", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                RemoteImage(
                    url = url,
                    contentDescription = "皮肤 ${skin.name} 预览大图",
                    fallbackLabel = skin.name,
                    fallbackFontSize = 40.sp,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                )
                TextButton(onClick = onDismiss) {
                Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("关闭")
            }
            }
        }
    }
}

@Composable
private fun DialogHeader(title: String, subtitle: String?, onDismiss: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.outline)
            }
        }
        TextButton(onClick = onDismiss) {
                Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("关闭")
            }
    }
}

@Composable
private fun Header(detail: HeroDetail, onDismiss: () -> Unit) {
    DialogHeader(detail.name, "式神 ID ${detail.id}", onDismiss)
}

@Composable
private fun MetaLine(detail: HeroDetail) {
    val parts = buildList {
        if (detail.roles.isNotEmpty()) add("定位 ${detail.roles.joinToString("/")}")
        if (detail.lane.isNotBlank()) add("推荐分路 ${detail.lane}")
        if (detail.tags.isNotBlank()) add("标签 ${detail.tags}")
    }
    if (parts.isNotEmpty()) {
        Text(parts.joinToString(" · "), fontSize = 12.sp, lineHeight = 17.sp)
    }
}

@Composable
private fun SectionDivider(title: String) {
    Spacer(Modifier.height(2.dp))
    HorizontalDivider()
    Text(title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
}

@Composable
private fun SkillBlock(skill: HeroSkillDetail, dark: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (skill.icon.isNotBlank()) {
                RemoteImage(
                    url = skill.icon,
                    contentDescription = "${skill.name} 技能图标",
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(6.dp)),
                )
                Spacer(Modifier.width(6.dp))
            }
            Text(
                "${skill.kind} · ${skill.name}",
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
        if (skill.description.isNotBlank()) {
            // 保留官方颜色标记：法术伤害紫、物理伤害红、回复绿、控制金等
            Text(heroMarkup(skill.description, dark), fontSize = 12.sp, lineHeight = 18.sp)
        }
        if (skill.growth.isNotEmpty()) {
            val growthText = buildAnnotatedString {
                skill.growth.forEachIndexed { idx, (label, value) ->
                    if (idx > 0) append("  ·  ")
                    append(label)
                    append(" ")
                    append(heroMarkup(value, dark))
                }
            }
            Text(
                growthText,
                fontSize = 10.5.sp,
                lineHeight = 15.sp,
                color = MaterialTheme.colorScheme.outline,
            )
        }
    }
}

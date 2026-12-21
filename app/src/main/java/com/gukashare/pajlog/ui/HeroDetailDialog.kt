package com.gukashare.pajlog.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.gukashare.pajlog.data.HeroDetail
import com.gukashare.pajlog.data.HeroDetailsRepository
import com.gukashare.pajlog.data.HeroSkillDetail

/**
 * 点击对局卡片里的式神名 / Ban 名后弹窗展示的式神详情。
 * 数据完全来自离线内置的 assets/hero_details.json；找不到时给出回退提示。
 */
@Composable
fun HeroDetailDialog(heroId: String, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val detail = remember(heroId) { HeroDetailsRepository.load(ctx, heroId) }
    val dark = isSystemInDarkTheme()
    val maxHeight = (LocalConfiguration.current.screenHeightDp * 0.87f).dp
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
                    if (detail.spirits.isNotEmpty() || detail.onmyoji.isNotEmpty()) {
                        SectionDivider("推荐灵咒 / 阴阳术（官方 ID）")
                        Text(
                            listOfNotNull(
                                detail.spirits.takeIf { it.isNotEmpty() }?.let { "灵咒 ${it.joinToString(" / ")}" },
                                detail.onmyoji.takeIf { it.isNotEmpty() }?.let { "阴阳术 ${it.joinToString(" / ")}" },
                            ).joinToString(" · "),
                            fontSize = 12.sp, lineHeight = 17.sp,
                        )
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
                        SectionDivider("皮肤")
                        Text(detail.skins.joinToString(" / "), fontSize = 12.sp, lineHeight = 17.sp)
                    }
                    Text(
                        "数据来自网易式神数据接口，离线内置；仅作展示。",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.outline,
                    )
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
        TextButton(onClick = onDismiss) { Text("关闭") }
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
        Text(
            "${skill.kind} · ${skill.name}",
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
        )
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

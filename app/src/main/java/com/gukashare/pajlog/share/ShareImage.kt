package com.gukashare.pajlog.share

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.FileProvider
import com.gukashare.pajlog.parse.HeroNames
import com.gukashare.pajlog.parse.Match
import com.gukashare.pajlog.parse.Player
import com.gukashare.pajlog.parse.fmtDur
import com.gukashare.pajlog.parse.fmtNum
import com.gukashare.pajlog.parse.shortDate
import com.gukashare.pajlog.parse.teamElo
import java.io.File
import java.io.FileOutputStream

/**
 * 对局分享图渲染（1080px 宽 PNG）。
 *
 * 隐私边界（务必保持）：
 *   * 只展示敌我双方阵容：玩家昵称（自己完整；其他玩家经 SharePrivacy.maskName 脱敏）、
 *     人机标记、隐藏分、双方隐藏分均值，以及比分结果/日期时间/时长/我的式神。
 *   * 不包含：服务器名、cid/subid、对局或地图 ID、battleIp/gateIp/gatePort、nat、
 *     KCP/RTT/FPS、聊天内容、ban 列表、账号/GUID 等任何服务器/网络/聊天数据。
 *   * 不加载其他玩家头像（避免把头像这类身份信息带进分享图）。
 */
object ShareImageRenderer {
    private const val WIDTH = 1080
    private const val PAD = 56f
    private const val ROW_H = 84f

    private val BG_TOP = Color.parseColor("#0F221C")
    private val BG_BOTTOM = Color.parseColor("#18382D")
    private val TEXT = Color.parseColor("#F4F1E8")
    private val MUTED = Color.parseColor("#9DB5AB")
    private val GOLD = Color.parseColor("#F2C66D")
    private val ALLY = Color.parseColor("#9FE0C8")
    private val ENEMY = Color.parseColor("#FFA99C")
    private val ROW_BG = Color.parseColor("#1A332B")
    private val DIVIDER = Color.parseColor("#365348")
    private val LOSE_BG = Color.parseColor("#314C42")

    fun render(m: Match, myGuid: String): Bitmap {
        val allyCount = m.allies.size
        val enemyCount = m.enemies.size
        val height = (
            TOP_GAP + BRAND_H + TITLE_H + META_H + HERO_H + DIVIDER_H +
                SECTION_HEAD_H + allyCount * ROW_H + SECTION_BOTTOM_GAP +
                SECTION_HEAD_H + enemyCount * ROW_H + SECTION_BOTTOM_GAP +
                FOOTER_GAP + FOOTER1_H + FOOTER2_H + BOTTOM_GAP
            ).toInt()
        val bitmap = Bitmap.createBitmap(WIDTH, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, 0f, height.toFloat(), BG_TOP, BG_BOTTOM, Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, WIDTH.toFloat(), height.toFloat(), bgPaint)
        val right = WIDTH - PAD

        var y = TOP_GAP
        canvas.drawText("平安京对局档案", PAD, y + 30f, textPaint(GOLD, 30f, true))
        val subPaint = textPaint(MUTED, 26f)
        val sub = "敌我阵容分享"
        canvas.drawText(sub, right - subPaint.measureText(sub), y + 30f, subPaint)
        y += BRAND_H

        // Title + 胜/负 badge
        canvas.drawText("对局战报", PAD, y + 68f, textPaint(TEXT, 76f, true))
        drawResultBadge(canvas, m.win, right, y + 4f)
        y += TITLE_H

        val metaParts = ArrayList<String>()
        if (m.date.isNotBlank()) metaParts.add(shortDate(m.date) + " " + m.time.take(8))
        else if (m.time.isNotBlank()) metaParts.add(m.time.take(8))
        m.durationSecs?.let { metaParts.add("时长 " + fmtDur(it)) }
        if (metaParts.isNotEmpty()) {
            canvas.drawText(metaParts.joinToString(" · "), PAD, y + 34f, textPaint(MUTED, 30f))
        }
        y += META_H

        val heroText = if (m.heroId != null) "我的式神  ${HeroNames.display(m.heroId)}" else "我的式神  —"
        canvas.drawText(heroText, PAD, y + 32f, textPaint(GOLD, 32f, true))
        y += HERO_H

        canvas.drawLine(PAD, y + 8f, right, y + 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = DIVIDER
            strokeWidth = 2f
        })
        y += DIVIDER_H

        val (allyAvg, enemyAvg) = teamElo(m)
        drawTeam(canvas, "我方", m.allies, allyAvg, ALLY, myGuid, y)
        y += SECTION_HEAD_H + allyCount * ROW_H + SECTION_BOTTOM_GAP
        drawTeam(canvas, "敌方", m.enemies, enemyAvg, ENEMY, myGuid, y)
        y += SECTION_HEAD_H + enemyCount * ROW_H + SECTION_BOTTOM_GAP
        y += FOOTER_GAP

        val f1 = "仅展示敌我阵容 · 其他玩家昵称已部分脱敏"
        val fp1 = textPaint(MUTED, 26f)
        canvas.drawText(f1, (WIDTH - fp1.measureText(f1)) / 2f, y + 30f, fp1)
        y += FOOTER1_H
        val f2 = "非官方复盘工具 · 数据来自本机日志 · 不含服务器/网络信息"
        val fp2 = textPaint(MUTED, 24f)
        canvas.drawText(f2, (WIDTH - fp2.measureText(f2)) / 2f, y + 26f, fp2)
        return bitmap
    }

    private fun drawTeam(
        canvas: Canvas,
        title: String,
        players: List<Player>,
        avg: Double?,
        accent: Int,
        myGuid: String,
        startY: Float,
    ) {
        var y = startY
        val titlePaint = textPaint(accent, 46f, true)
        canvas.drawText(title, PAD, y + 42f, titlePaint)
        val countPaint = textPaint(MUTED, 30f)
        canvas.drawText(" · ${players.size} 人", PAD + titlePaint.measureText(title) + 4f, y + 42f, countPaint)
        val avgText = "隐均 ${fmtNum(avg)}"
        val avgPaint = textPaint(MUTED, 30f)
        canvas.drawText(avgText, WIDTH - PAD - avgPaint.measureText(avgText), y + 42f, avgPaint)
        y += SECTION_HEAD_H

        val rowBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ROW_BG }
        val eloPaint = textPaint(TEXT, 30f, true)
        players.forEach { p ->
            val mine = p.guid == myGuid || p.isMe
            canvas.drawRoundRect(RectF(PAD, y, WIDTH - PAD, y + ROW_H - 12f), 16f, 16f, rowBg)

            val namePaint = textPaint(if (mine) GOLD else TEXT, 36f, mine)
            val suffix = when {
                mine -> "（我）"
                p.isRobot -> " · 人机"
                else -> ""
            }
            val raw = SharePrivacy.maskName(p.name, mine) + suffix
            val maxNameWidth = WIDTH - 2 * PAD - 190f
            canvas.drawText(fitText(raw, namePaint, maxNameWidth), PAD + 18f, y + 46f, namePaint)

            val eloText = "隐 ${fmtNum(p.elo())}"
            canvas.drawText(eloText, WIDTH - PAD - 18f - eloPaint.measureText(eloText), y + 46f, eloPaint)
            y += ROW_H
        }
    }

    private fun drawResultBadge(canvas: Canvas, win: Boolean?, right: Float, top: Float) {
        val label = when (win) {
            true -> "胜"
            false -> "负"
            null -> "—"
        }
        val w = 156f
        val h = 78f
        val left = right - w
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (win == true) GOLD else LOSE_BG
        }
        canvas.drawRoundRect(RectF(left, top, right, top + h), 20f, 20f, bg)
        val textColor = if (win == true) Color.parseColor("#173026") else TEXT
        val p = textPaint(textColor, 50f, true)
        val fm = p.fontMetrics
        val baseline = top + h / 2f - (fm.ascent + fm.descent) / 2f
        canvas.drawText(label, left + (w - p.measureText(label)) / 2f, baseline, p)
    }

    private fun textPaint(color: Int, size: Float, bold: Boolean = false): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            textSize = size
            typeface = if (bold) Typeface.create(Typeface.DEFAULT, Typeface.BOLD) else Typeface.DEFAULT
        }

    private fun fitText(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        var s = text
        while (s.length > 1 && paint.measureText(s + "…") > maxWidth) s = s.dropLast(1)
        return s + "…"
    }

    private const val TOP_GAP = 66f
    private const val BRAND_H = 66f
    private const val TITLE_H = 142f
    private const val META_H = 52f
    private const val HERO_H = 44f
    private const val DIVIDER_H = 42f
    private const val SECTION_HEAD_H = 60f
    private const val SECTION_BOTTOM_GAP = 20f
    private const val FOOTER_GAP = 30f
    private const val FOOTER1_H = 40f
    private const val FOOTER2_H = 34f
    private const val BOTTOM_GAP = 54f
}

/** 写入 cache/share/pajlog_share_*.png 并通过 FileProvider 共享给社交 App（系统分享面板）。 */
object ShareImageExporter {
    private const val AUTHORITY_SUFFIX = ".files"

    /** 渲染并写入 PNG；删除之前生成的分享图，避免缓存堆积。返回可用 FileProvider 分享的文件。 */
    fun save(context: Context, match: Match, myGuid: String): File {
        val bitmap = ShareImageRenderer.render(match, myGuid)
        try {
            val dir = File(context.cacheDir, "share").apply { mkdirs() }
            dir.listFiles()?.forEach { f ->
                if (f.isFile && f.name.startsWith("pajlog_share_")) f.delete()
            }
            val file = File(dir, "pajlog_share_${System.currentTimeMillis()}.png")
            FileOutputStream(file).use { out ->
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                    throw IllegalStateException("PNG 编码失败")
                }
            }
            return file
        } finally {
            bitmap.recycle()
        }
    }

    /** 构造 ACTION_SEND 图片 Intent（已带 ClipData + 读权限；由调用方包一层 createChooser）。 */
    fun buildSendIntent(context: Context, file: File): Intent {
        val uri = FileProvider.getUriForFile(context, context.packageName + AUTHORITY_SUFFIX, file)
        return Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, "平安京对局档案 · 敌我阵容分享（非官方；其他玩家昵称已部分脱敏）")
            clipData = ClipData.newUri(context.contentResolver, "pajlog_share", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
}

package com.gukashare.pajlog.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.drawable.Drawable
import android.view.View
import com.gukashare.pajlog.R

/**
 * 悬浮球：把应用图标裁成圆形（类似聊天头像那种浮动圆球）。
 *
 * * 有可用赛前数据时右上角显示一个小金点（提示有新对局）
 * * 拖动到屏幕左/右边缘时由服务把窗口大部分挪出屏外（靠边隐藏），只留一条弧形边
 */
class OverlayBallView(context: Context) : View(context) {

    private val density = resources.displayMetrics.density
    private val icon: Drawable? = context.getDrawable(R.drawable.ic_launcher)
    private val clipPath = Path()

    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.parseColor("#FFE9B85C")
        strokeWidth = 2.2f * density
    }
    private val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#CC14201C") }
    private val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FFFFD75E") }
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FF1F4E46") }

    /** 是否有新对局数据（有数据时右上角显示金点） */
    var showBadge: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val cx = w / 2f
        val cy = h / 2f
        val radius = minOf(w, h) / 2f - 2.5f * density

        clipPath.reset()
        clipPath.addCircle(cx, cy, radius, Path.Direction.CW)
        val save = canvas.save()
        canvas.clipPath(clipPath)
        canvas.drawColor(bgPaint.color)
        icon?.let {
            it.setBounds(0, 0, width, height)
            it.draw(canvas)
        }
        canvas.restoreToCount(save)

        // 圆边描一圈金色细环，让透明背景上也能看清边界
        canvas.drawCircle(cx, cy, radius, ringPaint)

        if (showBadge) {
            val bx = cx + radius * 0.62f
            val by = cy - radius * 0.62f
            canvas.drawCircle(bx, by, 5.2f * density, badgeBgPaint)
            canvas.drawCircle(bx, by, 3.8f * density, badgePaint)
        }
    }
}

package com.hari.t200buds.ui.glass

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.View
import com.hari.t200buds.ui.theme.GlassTheme

/**
 * Minimal architectural 7-day usage bar chart — flat crisp fills, zero gradient shaders.
 */
class UsageBarChartView(context: Context) : View(context) {
    private var data: List<Pair<String, Long>> = emptyList()
    private var accentColor = GlassTheme.ACCENT_PRIMARY
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bgBarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = GlassTheme.SURFACE_ELEVATED }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = GlassTheme.dp(context, 10.5f)
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
    private val rect = RectF()

    fun update(history: List<Pair<String, Long>>, accent: Int) {
        data = history
        accentColor = accent
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), GlassTheme.dpx(context, 86f))
    }

    override fun onDraw(canvas: Canvas) {
        if (data.isEmpty()) return
        val w = width.toFloat()
        val bottom = height - GlassTheme.dp(context, 22f)
        val top = GlassTheme.dp(context, 6f)
        val maxH = (bottom - top).coerceAtLeast(1f)
        val maxSec = (data.maxOfOrNull { it.second } ?: 0L).coerceAtLeast(60L)
        val slotW = w / data.size
        val barW = minOf(slotW * 0.36f, GlassTheme.dp(context, 14f))

        data.forEachIndexed { i, (label, sec) ->
            val cx = slotW * i + slotW / 2f
            val r = GlassTheme.dp(context, 4f)
            rect.set(cx - barW / 2f, top, cx + barW / 2f, bottom)
            canvas.drawRoundRect(rect, r, r, bgBarPaint)
            val bh = if (sec > 0) (maxH * (sec.toFloat() / maxSec)).coerceAtLeast(GlassTheme.dp(context, 4f)) else 0f
            if (bh > 0f) {
                barPaint.color = if (i == data.lastIndex) accentColor else GlassTheme.BORDER_STRONG
                rect.set(cx - barW / 2f, bottom - bh, cx + barW / 2f, bottom)
                canvas.drawRoundRect(rect, r, r, barPaint)
            }
            labelPaint.color = if (i == data.lastIndex) GlassTheme.TEXT_PRIMARY else GlassTheme.TEXT_TERTIARY
            canvas.drawText(label, cx, height - GlassTheme.dp(context, 5f), labelPaint)
        }
    }
}

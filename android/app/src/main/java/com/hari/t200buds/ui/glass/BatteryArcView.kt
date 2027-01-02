package com.hari.t200buds.ui.glass

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.view.View
import com.hari.t200buds.ui.theme.GlassTheme

/**
 * Precision minimal battery arc — thin flat stroke, zero shaders, tabular numerals.
 */
class BatteryArcView(context: Context, private val title: String) : View(context) {
    private var percent: Int? = null
    private var charging = false
    private var accentColor = GlassTheme.ACCENT_PRIMARY
    private val rect = RectF()
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = GlassTheme.dp(context, 4.2f)
        color = GlassTheme.BORDER
    }
    private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = GlassTheme.dp(context, 4.2f)
    }
    private val pctPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        textSize = GlassTheme.dp(context, 19f)
        color = GlassTheme.TEXT_PRIMARY
        fontFeatureSettings = "tnum"
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        textSize = GlassTheme.dp(context, 11.5f)
        color = GlassTheme.TEXT_SECONDARY
    }
    private val boltPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = GlassTheme.WARN
        style = Paint.Style.FILL
    }
    private val boltPath = Path()

    fun update(pct: Int?, isCharging: Boolean, accent: Int) {
        percent = pct
        charging = isCharging
        accentColor = accent
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(GlassTheme.dpx(context, 90f), GlassTheme.dpx(context, 102f))
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val ringSz = minOf(w, GlassTheme.dp(context, 78f))
        val pad = GlassTheme.dp(context, 9f)
        val cx = w / 2f
        val cy = ringSz / 2f + GlassTheme.dp(context, 4f)
        val r = ringSz / 2f - pad
        rect.set(cx - r, cy - r, cx + r, cy + r)

        canvas.drawArc(rect, 135f, 270f, false, trackPaint)

        val p = percent
        if (p != null && p > 0) {
            arcPaint.color = when {
                charging -> GlassTheme.WARN
                p <= 20 -> GlassTheme.DANGER
                p <= 35 -> GlassTheme.WARN
                else -> accentColor
            }
            val sweep = 270f * (p.coerceIn(0, 100) / 100f)
            canvas.drawArc(rect, 135f, sweep, false, arcPaint)
        }

        val text = if (p == null || (title == "Case" && p == 0)) "—" else "$p%"
        val fm = pctPaint.fontMetrics
        canvas.drawText(text, cx, cy - (fm.ascent + fm.descent) / 2f, pctPaint)

        if (charging) {
            val bx = cx
            val by = cy + GlassTheme.dp(context, 21f)
            val s = GlassTheme.dp(context, 4.2f)
            boltPath.reset()
            boltPath.moveTo(bx + s * 0.2f, by - s * 1.4f)
            boltPath.lineTo(bx - s * 0.9f, by + s * 0.1f)
            boltPath.lineTo(bx - s * 0.05f, by + s * 0.1f)
            boltPath.lineTo(bx - s * 0.3f, by + s * 1.4f)
            boltPath.lineTo(bx + s * 0.9f, by - s * 0.2f)
            boltPath.lineTo(bx + s * 0.05f, by - s * 0.2f)
            boltPath.close()
            canvas.drawPath(boltPath, boltPaint)
        }

        canvas.drawText(title, cx, height - GlassTheme.dp(context, 4f), labelPaint)
    }
}

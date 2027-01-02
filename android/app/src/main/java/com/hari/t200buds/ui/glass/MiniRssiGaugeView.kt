package com.hari.t200buds.ui.glass

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.View
import com.hari.t200buds.ui.theme.GlassTheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Clean minimal semicircle signal meter for L / R earbud RSSI (dBm).
 * Zero shaders, crisp single semantic stroke, tabular numerals.
 */
class MiniRssiGaugeView(context: Context, private val sideLabel: String) : View(context) {
    private var rssi: Int? = null
    private val arcRect = RectF()
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = GlassTheme.dp(context, 2.5f)
        color = GlassTheme.BORDER_STRONG
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = GlassTheme.dp(context, 2.5f)
    }
    private val needlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = GlassTheme.TEXT_PRIMARY
        strokeWidth = GlassTheme.dp(context, 1.4f)
        strokeCap = Paint.Cap.ROUND
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        textSize = GlassTheme.dp(context, 8.8f)
        fontFeatureSettings = "tnum"
    }

    fun update(dbm: Int?) {
        if (rssi != dbm) {
            rssi = dbm
            invalidate()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(GlassTheme.dpx(context, 46f), GlassTheme.dpx(context, 34f))
    }

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val r = GlassTheme.dp(context, 14.5f)
        val cy = GlassTheme.dp(context, 19f)
        arcRect.set(cx - r, cy - r, cx + r, cy + r)

        canvas.drawArc(arcRect, 180f, 180f, false, trackPaint)

        val v = rssi
        if (v != null) {
            val frac = ((v + 100f) / 70f).coerceIn(0f, 1f)
            fillPaint.color = when {
                v >= -62 -> GlassTheme.GOOD
                v >= -78 -> GlassTheme.WARN
                else -> GlassTheme.DANGER
            }
            canvas.drawArc(arcRect, 180f, 180f * frac, false, fillPaint)

            val angleRad = PI * (1.0 - frac)
            val nr = r - GlassTheme.dp(context, 2.2f)
            canvas.drawLine(
                cx, cy,
                cx + (nr * cos(angleRad)).toFloat(),
                cy - (nr * sin(angleRad)).toFloat(),
                needlePaint
            )
            dotPaint.color = GlassTheme.TEXT_PRIMARY
            canvas.drawCircle(cx, cy, GlassTheme.dp(context, 1.8f), dotPaint)
            textPaint.color = GlassTheme.TEXT_SECONDARY
            canvas.drawText("$sideLabel $v", cx, height - GlassTheme.dp(context, 2f), textPaint)
        } else {
            dotPaint.color = GlassTheme.TEXT_TERTIARY
            canvas.drawCircle(cx, cy, GlassTheme.dp(context, 1.6f), dotPaint)
            textPaint.color = GlassTheme.TEXT_TERTIARY
            canvas.drawText("$sideLabel —", cx, height - GlassTheme.dp(context, 2f), textPaint)
        }
    }
}

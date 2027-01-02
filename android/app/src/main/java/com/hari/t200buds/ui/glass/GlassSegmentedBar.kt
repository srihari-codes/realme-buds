package com.hari.t200buds.ui.glass

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import com.hari.t200buds.ui.theme.GlassTheme

/**
 * Minimal architectural segmented control — flat matte surface, crisp single hairline rim,
 * zero glow blur or nested double borders.
 */
class GlassSegmentedBar(
    context: Context,
    private val items: List<String>,
    private val compact: Boolean = false,
    private val showTrack: Boolean = true
) : View(context) {

    private var selectedIndex = 0
    private var indicatorPos = 0f
    private var accentColor = GlassTheme.ACCENT_PRIMARY
    private var anim: ValueAnimator? = null

    private val rect = RectF()
    private val pillRect = RectF()
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0C0E12") }
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = GlassTheme.dp(context, 1f)
        color = GlassTheme.BORDER
    }
    private val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pillRim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = GlassTheme.dp(context, 1f)
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        textSize = GlassTheme.dp(context, if (compact) 12.5f else 13f)
    }

    var onSelected: ((Int) -> Unit)? = null

    fun setAccent(color: Int) {
        accentColor = color
        invalidate()
    }

    fun setSelectedIndex(index: Int, animate: Boolean = true) {
        val clamped = index.coerceIn(0, (items.size - 1).coerceAtLeast(0))
        if (clamped == selectedIndex && !animate) return
        selectedIndex = clamped
        anim?.cancel()
        if (!animate) {
            indicatorPos = clamped.toFloat()
            invalidate()
            return
        }
        anim = ValueAnimator.ofFloat(indicatorPos, clamped.toFloat()).apply {
            duration = 190
            interpolator = DecelerateInterpolator(2.2f)
            addUpdateListener {
                indicatorPos = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = GlassTheme.dpx(context, if (!showTrack) 50f else if (compact) 38f else 44f)
        setMeasuredDimension(w, h)
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f || items.isEmpty()) return
        val r = GlassTheme.dp(context, if (!showTrack) 16f else 12f)
        val pad = GlassTheme.dp(context, 0.8f)
        rect.set(pad, pad, w - pad, h - pad)

        if (showTrack) {
            canvas.drawRoundRect(rect, r, r, trackPaint)
            canvas.drawRoundRect(rect, r, r, rimPaint)
        }

        val inset = GlassTheme.dp(context, 4f)
        val segW = (w - inset * 2f) / items.size
        val pl = inset + indicatorPos * segW
        pillRect.set(pl, inset, pl + segW, h - inset)
        val pr = GlassTheme.dp(context, if (!showTrack) 12f else 9f)

        val neutral = accentColor == GlassTheme.ACCENT_OFF
        pillPaint.color = if (!showTrack) {
            GlassTheme.SURFACE_ACTIVE
        } else if (neutral) {
            GlassTheme.SURFACE_ACTIVE
        } else {
            GlassTheme.withAlpha(accentColor, 0.18f)
        }
        canvas.drawRoundRect(pillRect, pr, pr, pillPaint)

        pillRim.color = if (!showTrack || neutral) GlassTheme.BORDER_STRONG else GlassTheme.withAlpha(accentColor, 0.55f)
        canvas.drawRoundRect(pillRect, pr, pr, pillRim)

        val fm = textPaint.fontMetrics
        val baseline = h / 2f - (fm.ascent + fm.descent) / 2f
        items.forEachIndexed { idx, label ->
            val cx = inset + segW * idx + segW / 2f
            val dist = kotlin.math.abs(indicatorPos - idx).coerceIn(0f, 1f)
            val activeCol = if (!showTrack || neutral) GlassTheme.TEXT_PRIMARY else GlassTheme.blend(GlassTheme.TEXT_PRIMARY, accentColor, 0.45f)
            textPaint.color = GlassTheme.blend(activeCol, GlassTheme.TEXT_TERTIARY, dist)
            canvas.drawText(label, cx, baseline, textPaint)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) return true
        if (event.actionMasked == MotionEvent.ACTION_UP) {
            val idx = ((event.x / width.toFloat()) * items.size).toInt().coerceIn(0, items.lastIndex)
            GlassTheme.tick(this)
            setSelectedIndex(idx, animate = true)
            onSelected?.invoke(idx)
            return true
        }
        return super.onTouchEvent(event)
    }
}

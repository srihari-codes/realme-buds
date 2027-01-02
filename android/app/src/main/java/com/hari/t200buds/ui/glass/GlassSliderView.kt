package com.hari.t200buds.ui.glass

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import com.hari.t200buds.ui.theme.GlassTheme
import kotlin.math.roundToInt

/**
 * Clean minimal center-zero studio fader for Dynamic Audio Low / Mid / High bands.
 */
class GlassSliderView(
    context: Context,
    private var minVal: Int = -5,
    private var maxVal: Int = 5
) : View(context) {
    private var value = 0
    private var accentColor = GlassTheme.ACCENT_PRIMARY
    private var dragging = false
    private val rect = RectF()
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = GlassTheme.BORDER_STRONG }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    var onChanged: ((Int, Boolean) -> Unit)? = null

    fun setRange(min: Int, max: Int) {
        minVal = min
        maxVal = max
        value = value.coerceIn(min, max)
        invalidate()
    }

    fun setValue(v: Int, accent: Int = accentColor) {
        if (dragging) return
        value = v.coerceIn(minVal, maxVal)
        accentColor = accent
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), GlassTheme.dpx(context, 32f))
    }

    override fun onDraw(canvas: Canvas) {
        val pad = GlassTheme.dp(context, 10f)
        val usable = (width - pad * 2f).coerceAtLeast(1f)
        val cy = height / 2f
        val th = GlassTheme.dp(context, 3.2f)

        rect.set(pad, cy - th / 2f, width - pad, cy + th / 2f)
        canvas.drawRoundRect(rect, th / 2f, th / 2f, trackPaint)

        val zeroFrac = (0 - minVal).toFloat() / (maxVal - minVal).coerceAtLeast(1)
        val valFrac = (value - minVal).toFloat() / (maxVal - minVal).coerceAtLeast(1)
        val zx = pad + usable * zeroFrac
        val vx = pad + usable * valFrac

        fillPaint.color = accentColor
        canvas.drawRoundRect(minOf(zx, vx), cy - th / 2f, maxOf(zx, vx), cy + th / 2f, th / 2f, th / 2f, fillPaint)

        val thumbR = GlassTheme.dp(context, if (dragging) 8f else 6.8f)
        thumbPaint.color = if (isEnabled) GlassTheme.TEXT_PRIMARY else GlassTheme.TEXT_TERTIARY
        canvas.drawCircle(vx, cy, thumbR, thumbPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!isEnabled) return false
        val pad = GlassTheme.dp(context, 10f)
        val usable = (width - pad * 2f).coerceAtLeast(1f)
        val frac = ((event.x - pad) / usable).coerceIn(0f, 1f)
        val next = (minVal + frac * (maxVal - minVal)).roundToInt().coerceIn(minVal, maxVal)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                dragging = true
                if (next != value) { value = next; GlassTheme.tick(this); invalidate(); onChanged?.invoke(value, false) }
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (next != value) { value = next; GlassTheme.tick(this); invalidate(); onChanged?.invoke(value, false) }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                dragging = false
                value = next
                parent?.requestDisallowInterceptTouchEvent(false)
                invalidate()
                onChanged?.invoke(value, true)
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}

package com.hari.t200buds.ui.glass

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import android.view.animation.DecelerateInterpolator
import com.hari.t200buds.ui.theme.GlassTheme

/**
 * Precision flat minimal toggle switch — crisp hairline track and solid thumb.
 */
class GlassSwitch(context: Context) : View(context) {
    private var checked = false
    private var progress = 0f
    private var accentColor = GlassTheme.ACCENT_PRIMARY
    private var anim: ValueAnimator? = null
    private val rect = RectF()
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = GlassTheme.dp(context, 1f)
    }
    private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    var onChanged: ((Boolean) -> Unit)? = null

    init {
        isClickable = true
        setOnClickListener {
            GlassTheme.tick(this)
            val next = !checked
            setChecked(next, animate = true)
            onChanged?.invoke(next)
        }
    }

    fun isChecked(): Boolean = checked

    fun setAccent(color: Int) {
        accentColor = color
        invalidate()
    }

    fun setChecked(value: Boolean, animate: Boolean = true) {
        if (checked == value && (!animate || progress == if (value) 1f else 0f)) return
        checked = value
        val target = if (value) 1f else 0f
        anim?.cancel()
        if (!animate) {
            progress = target
            invalidate()
            return
        }
        anim = ValueAnimator.ofFloat(progress, target).apply {
            duration = 160
            interpolator = DecelerateInterpolator(2.0f)
            addUpdateListener {
                progress = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(GlassTheme.dpx(context, 48f), GlassTheme.dpx(context, 28f))
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val r = h / 2f
        val pad = GlassTheme.dp(context, 0.8f)
        rect.set(pad, pad, w - pad, h - pad)

        trackPaint.color = GlassTheme.blend(GlassTheme.SURFACE_ELEVATED, accentColor, progress.coerceIn(0f, 1f))
        canvas.drawRoundRect(rect, r, r, trackPaint)

        rimPaint.color = GlassTheme.blend(GlassTheme.BORDER_STRONG, accentColor, progress.coerceIn(0f, 1f))
        canvas.drawRoundRect(rect, r, r, rimPaint)

        val thumbR = h * 0.36f
        val minX = h / 2f
        val maxX = w - h / 2f
        val cx = minX + (maxX - minX) * progress
        val cy = h / 2f

        val isLightAccent = (Color.red(accentColor) * 0.299 + Color.green(accentColor) * 0.587 + Color.blue(accentColor) * 0.114) > 150
        val onThumb = if (isLightAccent) GlassTheme.BG_DEEP else Color.WHITE
        thumbPaint.color = GlassTheme.blend(GlassTheme.TEXT_SECONDARY, onThumb, progress.coerceIn(0f, 1f))
        canvas.drawCircle(cx, cy, thumbR, thumbPaint)
    }
}

package com.hari.t200buds.ui.glass

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import com.hari.t200buds.ui.theme.GlassTheme

/**
 * Clean minimal 36dp rounded-square hairline power / cancel icon button.
 */
class PowerIconButton(context: Context) : View(context) {
    private var tintColor = GlassTheme.BORDER_STRONG
    private var iconColor = GlassTheme.TEXT_PRIMARY
    private var isCancel = false
    private val bgRect = RectF()
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = GlassTheme.dp(context, 1f)
    }
    private val glyphPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = GlassTheme.dp(context, 1.8f)
    }
    private val arcRect = RectF()

    init {
        isClickable = true
        isFocusable = true
    }

    fun update(bgTint: Int, glyphTint: Int, cancelMode: Boolean, desc: String) {
        tintColor = bgTint
        iconColor = glyphTint
        isCancel = cancelMode
        contentDescription = desc
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val sz = GlassTheme.dpx(context, 36f)
        setMeasuredDimension(sz, sz)
    }

    override fun onDraw(canvas: Canvas) {
        val pad = GlassTheme.dp(context, 0.8f)
        val r = GlassTheme.dp(context, 11f)
        bgRect.set(pad, pad, width - pad, height - pad)

        bgPaint.color = GlassTheme.SURFACE_ELEVATED
        canvas.drawRoundRect(bgRect, r, r, bgPaint)
        rimPaint.color = tintColor
        canvas.drawRoundRect(bgRect, r, r, rimPaint)

        val cx = width / 2f
        val cy = height / 2f
        glyphPaint.color = iconColor
        if (isCancel) {
            val d = GlassTheme.dp(context, 4.8f)
            canvas.drawLine(cx - d, cy - d, cx + d, cy + d, glyphPaint)
            canvas.drawLine(cx + d, cy - d, cx - d, cy + d, glyphPaint)
        } else {
            val gr = GlassTheme.dp(context, 6.2f)
            arcRect.set(cx - gr, cy - gr + GlassTheme.dp(context, 0.5f), cx + gr, cy + gr + GlassTheme.dp(context, 0.5f))
            canvas.drawArc(arcRect, -55f, 290f, false, glyphPaint)
            canvas.drawLine(cx, cy - gr - GlassTheme.dp(context, 1.5f), cx, cy - GlassTheme.dp(context, 0.5f), glyphPaint)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> animate().scaleX(0.92f).scaleY(0.92f).setDuration(70).start()
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> animate().scaleX(1f).scaleY(1f).setDuration(130).start()
        }
        return super.onTouchEvent(event)
    }
}

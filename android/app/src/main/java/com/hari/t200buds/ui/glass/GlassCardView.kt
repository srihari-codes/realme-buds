package com.hari.t200buds.ui.glass

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.MotionEvent
import android.widget.FrameLayout
import com.hari.t200buds.ui.theme.GlassTheme

/**
 * Lightweight architectural matte surface card with 1dp hairline border.
 * Uses a single native GradientDrawable — zero offscreen shader allocations!
 */
open class GlassCardView(
    context: Context,
    cornerDp: Float = 18f,
    @Suppress("UNUSED_PARAMETER") tintAlpha: Float = 1.0f,
    private val pressable: Boolean = false,
    private val baseAlpha: Int = 255
) : FrameLayout(context) {

    private val radiusPx = GlassTheme.dp(context, cornerDp.coerceAtMost(28f))
    private val cardBg = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = radiusPx
        setColor(
            Color.argb(
                baseAlpha.coerceIn(0, 255),
                Color.red(GlassTheme.SURFACE),
                Color.green(GlassTheme.SURFACE),
                Color.blue(GlassTheme.SURFACE)
            )
        )
        setStroke(GlassTheme.dpx(context, 1f).coerceAtLeast(1), GlassTheme.BORDER)
    }

    init {
        background = cardBg
        clipToPadding = false
    }

    fun setAccentGlow(color: Int, strength: Float = 0.25f) {
        if (strength > 0f && color != Color.TRANSPARENT) {
            cardBg.setColor(GlassTheme.blend(GlassTheme.SURFACE, color, (strength * 0.22f).coerceIn(0f, 0.08f)))
            cardBg.setStroke(
                GlassTheme.dpx(context, 1f).coerceAtLeast(1),
                GlassTheme.blend(GlassTheme.BORDER_STRONG, color, (strength * 1.4f).coerceIn(0f, 0.58f))
            )
        } else {
            cardBg.setColor(
                Color.argb(
                    baseAlpha.coerceIn(0, 255),
                    Color.red(GlassTheme.SURFACE),
                    Color.green(GlassTheme.SURFACE),
                    Color.blue(GlassTheme.SURFACE)
                )
            )
            cardBg.setStroke(GlassTheme.dpx(context, 1f).coerceAtLeast(1), GlassTheme.BORDER)
        }
        invalidate()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (pressable) {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> animate().scaleX(0.985f).scaleY(0.985f).setDuration(70).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                    animate().scaleX(1f).scaleY(1f).setDuration(130).start()
            }
        }
        return super.onTouchEvent(event)
    }
}

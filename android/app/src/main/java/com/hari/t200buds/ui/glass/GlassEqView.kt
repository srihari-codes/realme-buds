package com.hari.t200buds.ui.glass

import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import com.hari.t200buds.ui.theme.GlassTheme
import kotlin.math.roundToInt

/**
 * Clean pro-audio 6-band parametric equalizer plot (50Hz–16kHz).
 * Flat hairline grid, crisp vector curve, subtle tint fill, zero neon blur.
 */
class GlassEqView(context: Context) : View(context) {
    private var labels = listOf("50", "250", "1k", "4k", "8k", "16k")
    private var gains = mutableListOf(0, 0, 0, 0, 0, 0)
    private var minGain = -6
    private var maxGain = 6
    private var accentColor = GlassTheme.ACCENT_PRIMARY
    private var activeIndex = -1

    var onBandChanged: ((List<Int>, Boolean) -> Unit)? = null

    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = GlassTheme.BORDER
        strokeWidth = GlassTheme.dp(context, 0.9f)
    }
    private val zeroPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = GlassTheme.BORDER_STRONG
        strokeWidth = GlassTheme.dp(context, 1f)
        pathEffect = DashPathEffect(floatArrayOf(8f, 8f), 0f)
    }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = GlassTheme.dp(context, 2f)
        strokeCap = Paint.Cap.ROUND
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val nodePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val nodeRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = GlassTheme.dp(context, 1.8f)
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = GlassTheme.dp(context, 10.5f)
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        color = GlassTheme.TEXT_TERTIARY
        fontFeatureSettings = "tnum"
    }
    private val dbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = GlassTheme.dp(context, 10f)
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        color = GlassTheme.TEXT_SECONDARY
        fontFeatureSettings = "tnum"
    }
    private val curvePath = Path()
    private val fillPath = Path()

    fun setData(freqs: List<Int>, values: List<Int>, minDb: Int, maxDb: Int, accent: Int) {
        if (activeIndex >= 0) return
        labels = freqs.map { if (it >= 1000) "${it / 1000}k" else "$it" }
        gains = values.toMutableList()
        minGain = minDb
        maxGain = maxDb
        accentColor = accent
        invalidate()
    }

    fun setRange(minDb: Int, maxDb: Int) {
        minGain = minDb
        maxGain = maxDb
        gains = gains.map { it.coerceIn(minDb, maxDb) }.toMutableList()
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), GlassTheme.dpx(context, 198f))
    }

    private fun padLeft() = GlassTheme.dp(context, 22f)
    private fun padRight() = GlassTheme.dp(context, 22f)
    private fun padTop() = GlassTheme.dp(context, 26f)
    private fun padBottom() = GlassTheme.dp(context, 32f)

    private fun xOf(i: Int): Float {
        val usable = (width - padLeft() - padRight()).coerceAtLeast(1f)
        return if (gains.size <= 1) width / 2f else padLeft() + usable * i / (gains.size - 1)
    }

    private fun yOf(gain: Int): Float {
        val usable = (height - padTop() - padBottom()).coerceAtLeast(1f)
        val frac = (gain - minGain).toFloat() / (maxGain - minGain).coerceAtLeast(1)
        return padTop() + usable * (1f - frac.coerceIn(0f, 1f))
    }

    override fun onDraw(canvas: Canvas) {
        if (width <= 0 || height <= 0 || gains.isEmpty()) return
        val baseBottom = height - padBottom()
        val zeroY = yOf(0)

        for (i in gains.indices) {
            val x = xOf(i)
            canvas.drawLine(x, padTop(), x, baseBottom, gridPaint)
            canvas.drawText(labels.getOrElse(i) { "" }, x, height - GlassTheme.dp(context, 9f), textPaint)
        }
        canvas.drawLine(padLeft(), zeroY, width - padRight(), zeroY, zeroPaint)

        val pts = gains.mapIndexed { i, g -> xOf(i) to yOf(g) }
        curvePath.reset()
        curvePath.moveTo(pts[0].first, pts[0].second)
        for (i in 0 until pts.size - 1) {
            val (x0, y0) = pts[i]
            val (x1, y1) = pts[i + 1]
            val mx = (x0 + x1) / 2f
            curvePath.cubicTo(mx, y0, mx, y1, x1, y1)
        }

        fillPath.reset()
        fillPath.addPath(curvePath)
        fillPath.lineTo(pts.last().first, zeroY)
        fillPath.lineTo(pts.first().first, zeroY)
        fillPath.close()

        fillPaint.color = GlassTheme.withAlpha(accentColor, 0.11f)
        canvas.drawPath(fillPath, fillPaint)

        linePaint.color = accentColor
        canvas.drawPath(curvePath, linePaint)

        for (i in pts.indices) {
            val (x, y) = pts[i]
            val r = GlassTheme.dp(context, if (i == activeIndex) 7.5f else 5.5f)
            nodePaint.color = GlassTheme.SURFACE
            canvas.drawCircle(x, y, r, nodePaint)
            nodeRing.color = if (i == activeIndex) GlassTheme.TEXT_PRIMARY else accentColor
            canvas.drawCircle(x, y, r, nodeRing)

            val g = gains[i]
            dbPaint.color = if (i == activeIndex) GlassTheme.TEXT_PRIMARY else GlassTheme.TEXT_SECONDARY
            canvas.drawText(
                if (g > 0) "+$g" else "$g",
                x,
                (y - GlassTheme.dp(context, 12f)).coerceAtLeast(GlassTheme.dp(context, 11f)),
                dbPaint
            )
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (gains.isEmpty()) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                activeIndex = gains.indices.minByOrNull { kotlin.math.abs(xOf(it) - event.x) } ?: -1
                updateActiveY(event.y, final = false)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                updateActiveY(event.y, final = false)
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                updateActiveY(event.y, final = true)
                activeIndex = -1
                parent?.requestDisallowInterceptTouchEvent(false)
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun updateActiveY(y: Float, final: Boolean) {
        if (activeIndex !in gains.indices) return
        val usable = (height - padTop() - padBottom()).coerceAtLeast(1f)
        val frac = (1f - (y - padTop()) / usable).coerceIn(0f, 1f)
        val v = (minGain + frac * (maxGain - minGain)).roundToInt().coerceIn(minGain, maxGain)
        val changed = gains[activeIndex] != v
        if (changed) {
            gains[activeIndex] = v
            GlassTheme.tick(this)
            invalidate()
        }
        if (changed || final) onBandChanged?.invoke(gains.toList(), final)
    }
}

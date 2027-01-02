package com.hari.t200buds.ui.theme

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.util.TypedValue
import android.view.HapticFeedbackConstants
import android.view.View
import android.widget.TextView
import com.hari.t200buds.protocol.AncMode

/**
 * Minimal pro-audio obsidian studio palette.
 * Matte OLED near-black surfaces, 1dp hairline borders, tabular numerals, zero neon bloat.
 */
object GlassTheme {
    // True matte OLED studio surfaces
    val BG_DEEP = Color.parseColor("#08090B")
    val SURFACE = Color.parseColor("#111317")
    val SURFACE_ELEVATED = Color.parseColor("#171A20")
    val SURFACE_ACTIVE = Color.parseColor("#20242C")
    val BORDER = Color.parseColor("#22262E")
    val BORDER_STRONG = Color.parseColor("#323845")

    // Typography hierarchy
    val TEXT_PRIMARY = Color.parseColor("#F2F4F8")
    val TEXT_SECONDARY = Color.parseColor("#9BA2AF")
    val TEXT_TERTIARY = Color.parseColor("#636B78")

    // Restrained precision accents
    val ACCENT_PRIMARY = Color.parseColor("#E8EDF5")   // Titanium ice white
    val ACCENT_ANC = Color.parseColor("#60A5FA")       // Muted studio blue
    val ACCENT_ANC_2 = Color.parseColor("#3B82F6")
    val ACCENT_TRANS = Color.parseColor("#34D399")     // Crisp emerald
    val ACCENT_TRANS_2 = Color.parseColor("#10B981")
    val ACCENT_OFF = Color.parseColor("#E8EDF5")       // Neutral titanium when Off
    val ACCENT_OFF_2 = Color.parseColor("#9CA3AF")

    // Semantic status colors
    val GOOD = Color.parseColor("#22C55E")
    val WARN = Color.parseColor("#EAB308")
    val DANGER = Color.parseColor("#EF4444")

    fun accentFor(mode: AncMode): Int = when (mode) {
        AncMode.ANC -> ACCENT_ANC
        AncMode.TRANSPARENCY -> ACCENT_TRANS
        AncMode.OFF -> ACCENT_OFF
    }

    fun accent2For(mode: AncMode): Int = when (mode) {
        AncMode.ANC -> ACCENT_ANC_2
        AncMode.TRANSPARENCY -> ACCENT_TRANS_2
        AncMode.OFF -> ACCENT_OFF_2
    }

    fun withAlpha(color: Int, alpha01: Float): Int {
        val a = (alpha01.coerceIn(0f, 1f) * 255f).toInt()
        return Color.argb(a, Color.red(color), Color.green(color), Color.blue(color))
    }

    fun blend(c1: Int, c2: Int, t: Float): Int {
        val k = t.coerceIn(0f, 1f)
        val a = (Color.alpha(c1) + (Color.alpha(c2) - Color.alpha(c1)) * k).toInt()
        val r = (Color.red(c1) + (Color.red(c2) - Color.red(c1)) * k).toInt()
        val g = (Color.green(c1) + (Color.green(c2) - Color.green(c1)) * k).toInt()
        val b = (Color.blue(c1) + (Color.blue(c2) - Color.blue(c1)) * k).toInt()
        return Color.argb(a, r, g, b)
    }

    fun dp(ctx: Context, v: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, ctx.resources.displayMetrics)

    fun dpx(ctx: Context, v: Float): Int = dp(ctx, v).toInt()

    fun tick(view: View) {
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    fun makeText(
        ctx: Context,
        text: String,
        sizeSp: Float,
        color: Int = TEXT_PRIMARY,
        medium: Boolean = false,
        bold: Boolean = false,
        tabular: Boolean = false
    ): TextView = TextView(ctx).apply {
        this.text = text
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        setTextColor(color)
        includeFontPadding = false
        if (tabular) fontFeatureSettings = "tnum"
        typeface = when {
            bold -> Typeface.create("sans-serif", Typeface.BOLD)
            medium -> Typeface.create("sans-serif-medium", Typeface.NORMAL)
            else -> Typeface.create("sans-serif", Typeface.NORMAL)
        }
    }
}

package com.hari.t200buds.ui.screens

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.hari.t200buds.ui.glass.GlassCardView
import com.hari.t200buds.ui.glass.GlassSwitch
import com.hari.t200buds.ui.theme.GlassTheme

object UiHelpers {
    fun screenScroll(ctx: Context): Pair<ScrollView, LinearLayout> {
        val scroll = ScrollView(ctx).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            clipToPadding = false
        }
        val col = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            val h = GlassTheme.dpx(ctx, 18f)
            setPadding(h, GlassTheme.dpx(ctx, 12f), h, GlassTheme.dpx(ctx, 118f))
        }
        scroll.addView(col)
        return scroll to col
    }

    fun sectionLabel(ctx: Context, title: String, topMarginDp: Float = 18f): TextView =
        GlassTheme.makeText(ctx, title.uppercase(), 11.5f, GlassTheme.TEXT_TERTIARY, medium = true).apply {
            letterSpacing = 0.08f
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = GlassTheme.dpx(ctx, topMarginDp)
                bottomMargin = GlassTheme.dpx(ctx, 8f)
                leftMargin = GlassTheme.dpx(ctx, 6f)
            }
        }

    fun glassCard(
        ctx: Context,
        padHDp: Float = 16f,
        padVDp: Float = 14f,
        cornerDp: Float = 16f,
        marginBottomDp: Float = 10f,
        pressable: Boolean = false
    ): Pair<GlassCardView, LinearLayout> {
        val card = GlassCardView(ctx, cornerDp = cornerDp, pressable = pressable).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = GlassTheme.dpx(ctx, marginBottomDp)
            }
        }
        val inner = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                GlassTheme.dpx(ctx, padHDp), GlassTheme.dpx(ctx, padVDp),
                GlassTheme.dpx(ctx, padHDp), GlassTheme.dpx(ctx, padVDp)
            )
        }
        card.addView(inner)
        return card to inner
    }

    fun glassPillButton(
        ctx: Context,
        label: String,
        accent: Int = GlassTheme.ACCENT_ANC,
        filled: Boolean = false,
        onClick: () -> Unit
    ): TextView {
        val tv = GlassTheme.makeText(ctx, label, 13f, GlassTheme.TEXT_PRIMARY, medium = true).apply {
            gravity = Gravity.CENTER
            val h = GlassTheme.dpx(ctx, 14f)
            val v = GlassTheme.dpx(ctx, 9f)
            setPadding(h, v, h, v)
            background = pillDrawable(ctx, accent, filled)
            isClickable = true
            isFocusable = true
            setOnClickListener {
                GlassTheme.tick(it)
                onClick()
            }
        }
        return tv
    }

    fun pillDrawable(ctx: Context, accent: Int, filled: Boolean): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = GlassTheme.dp(ctx, 11f)
            val isNeutral = accent == GlassTheme.ACCENT_OFF
            setColor(
                when {
                    filled && isNeutral -> GlassTheme.SURFACE_ACTIVE
                    filled -> GlassTheme.withAlpha(accent, 0.16f)
                    else -> GlassTheme.SURFACE_ELEVATED
                }
            )
            setStroke(
                GlassTheme.dpx(ctx, 1f).coerceAtLeast(1),
                when {
                    filled && isNeutral -> GlassTheme.BORDER_STRONG
                    filled -> GlassTheme.withAlpha(accent, 0.56f)
                    else -> GlassTheme.BORDER
                }
            )
        }

    fun badge(ctx: Context, text: String, color: Int): TextView =
        GlassTheme.makeText(ctx, text, 10.5f, color, medium = true).apply {
            setPadding(GlassTheme.dpx(ctx, 8f), GlassTheme.dpx(ctx, 3f), GlassTheme.dpx(ctx, 8f), GlassTheme.dpx(ctx, 3f))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = GlassTheme.dp(ctx, 6f)
                setColor(GlassTheme.withAlpha(color, 0.12f))
                setStroke(GlassTheme.dpx(ctx, 0.8f).coerceAtLeast(1), GlassTheme.withAlpha(color, 0.36f))
            }
        }

    fun toggleRow(
        ctx: Context,
        title: String,
        subtitle: String = "",
        onToggle: (Boolean) -> Unit
    ): Pair<LinearLayout, GlassSwitch> {
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, GlassTheme.dpx(ctx, 10f), 0, GlassTheme.dpx(ctx, 10f))
        }
        val textCol = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                rightMargin = GlassTheme.dpx(ctx, 12f)
            }
        }
        textCol.addView(GlassTheme.makeText(ctx, title, 15f, GlassTheme.TEXT_PRIMARY, medium = true))
        if (subtitle.isNotBlank()) {
            textCol.addView(GlassTheme.makeText(ctx, subtitle, 12f, GlassTheme.TEXT_SECONDARY).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = GlassTheme.dpx(ctx, 3f) }
            })
        }
        val sw = GlassSwitch(ctx).apply { onChanged = onToggle }
        row.addView(textCol)
        row.addView(sw)
        row.setOnClickListener { sw.performClick() }
        return row to sw
    }

    fun divider(ctx: Context): View = View(ctx).apply {
        setBackgroundColor(GlassTheme.BORDER)
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, GlassTheme.dpx(ctx, 1f).coerceAtLeast(1)
        )
    }

    fun spacer(ctx: Context, dp: Float): View = View(ctx).apply {
        layoutParams = LinearLayout.LayoutParams(GlassTheme.dpx(ctx, dp), GlassTheme.dpx(ctx, dp))
    }
}

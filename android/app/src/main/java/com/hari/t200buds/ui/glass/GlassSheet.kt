package com.hari.t200buds.ui.glass

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.hari.t200buds.ui.screens.UiHelpers
import com.hari.t200buds.ui.theme.GlassTheme

/**
 * Silky-smooth dark liquid-glass bottom sheet replacing all dated Android AlertDialogs.
 * Supports option pickers, confirmations, and styled glass text input with 60/120fps slide-in.
 */
object GlassSheet {

    data class Option(
        val label: String,
        val subtitle: String? = null,
        val selected: Boolean = false,
        val sectionHeader: String? = null
    )

    private fun baseSheet(
        ctx: Context,
        title: String,
        subtitle: String? = null,
        buildBody: (LinearLayout, () -> Unit) -> Unit
    ) {
        val dialog = Dialog(ctx)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val window = dialog.window ?: return
        window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        window.setDimAmount(0.58f)
        window.setGravity(Gravity.BOTTOM)
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)

        val outer = FrameLayout(ctx).apply {
            setPadding(
                GlassTheme.dpx(ctx, 12f),
                GlassTheme.dpx(ctx, 12f),
                GlassTheme.dpx(ctx, 12f),
                GlassTheme.dpx(ctx, 18f)
            )
        }

        val card = GlassCardView(ctx, cornerDp = 20f, baseAlpha = 250)
        val content = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                GlassTheme.dpx(ctx, 20f),
                GlassTheme.dpx(ctx, 12f),
                GlassTheme.dpx(ctx, 20f),
                GlassTheme.dpx(ctx, 20f)
            )
        }

        // Sleek drag handle bar
        val handle = View(ctx).apply {
            background = GradientDrawable().apply {
                cornerRadius = GlassTheme.dp(ctx, 99f)
                setColor(Color.argb(90, 255, 255, 255))
            }
            layoutParams = LinearLayout.LayoutParams(
                GlassTheme.dpx(ctx, 38f), GlassTheme.dpx(ctx, 4f)
            ).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = GlassTheme.dpx(ctx, 16f)
            }
        }
        content.addView(handle)

        content.addView(GlassTheme.makeText(ctx, title, 18.5f, GlassTheme.TEXT_PRIMARY, bold = true))
        if (!subtitle.isNullOrBlank()) {
            content.addView(GlassTheme.makeText(ctx, subtitle, 12.5f, GlassTheme.TEXT_SECONDARY).apply {
                layoutParams = LinearLayout.LayoutParams(-1, -2).apply {
                    topMargin = GlassTheme.dpx(ctx, 4f)
                }
            })
        }
        content.addView(UiHelpers.spacer(ctx, 14f))

        var dismissing = false
        val dismissSmooth: () -> Unit = {
            if (!dismissing) {
                dismissing = true
                card.animate()
                    .translationY(GlassTheme.dp(ctx, 80f))
                    .alpha(0f)
                    .setDuration(150)
                    .withEndAction { runCatching { dialog.dismiss() } }
                    .start()
            }
        }

        buildBody(content, dismissSmooth)
        card.addView(content)
        outer.addView(card, FrameLayout.LayoutParams(-1, -2))

        // Tap outside card to dismiss smoothly
        outer.setOnClickListener { dismissSmooth() }
        card.setOnClickListener { /* swallow */ }

        dialog.setContentView(outer)
        window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)

        card.translationY = GlassTheme.dp(ctx, 120f)
        card.alpha = 0f
        dialog.show()
        card.animate()
            .translationY(0f)
            .alpha(1f)
            .setDuration(240)
            .setInterpolator(DecelerateInterpolator(2.1f))
            .start()
    }

    fun showOptions(
        ctx: Context,
        title: String,
        subtitle: String? = null,
        accent: Int = GlassTheme.ACCENT_ANC,
        options: List<Option>,
        onPick: (Int) -> Unit
    ) {
        baseSheet(ctx, title, subtitle) { body, dismiss ->
            val maxH = (ctx.resources.displayMetrics.heightPixels * 0.56f).toInt()
            val scroll = ScrollView(ctx).apply {
                isVerticalScrollBarEnabled = false
                layoutParams = LinearLayout.LayoutParams(-1, -2)
            }
            val list = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
            options.forEachIndexed { idx, opt ->
                if (!opt.sectionHeader.isNullOrBlank()) {
                    list.addView(
                        GlassTheme.makeText(ctx, opt.sectionHeader.uppercase(), 10.5f, GlassTheme.WARN, medium = true).apply {
                            letterSpacing = 0.08f
                            setPadding(GlassTheme.dpx(ctx, 6f), GlassTheme.dpx(ctx, 12f), 0, GlassTheme.dpx(ctx, 6f))
                        }
                    )
                }
                val row = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(
                        GlassTheme.dpx(ctx, 14f), GlassTheme.dpx(ctx, 13f),
                        GlassTheme.dpx(ctx, 14f), GlassTheme.dpx(ctx, 13f)
                    )
                    background = GradientDrawable().apply {
                        cornerRadius = GlassTheme.dp(ctx, 12f)
                        setColor(if (opt.selected) GlassTheme.SURFACE_ACTIVE else GlassTheme.SURFACE_ELEVATED)
                        setStroke(
                            GlassTheme.dpx(ctx, 1f).coerceAtLeast(1),
                            if (opt.selected) GlassTheme.withAlpha(accent, 0.62f) else GlassTheme.BORDER
                        )
                    }
                    layoutParams = LinearLayout.LayoutParams(-1, -2).apply {
                        bottomMargin = GlassTheme.dpx(ctx, 7f)
                    }
                    setOnClickListener {
                        GlassTheme.tick(it)
                        dismiss()
                        onPick(idx)
                    }
                }
                val textCol = LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
                }
                textCol.addView(
                    GlassTheme.makeText(
                        ctx, opt.label, 14.5f,
                        if (opt.selected) GlassTheme.TEXT_PRIMARY else GlassTheme.TEXT_PRIMARY,
                        medium = opt.selected
                    )
                )
                if (!opt.subtitle.isNullOrBlank()) {
                    textCol.addView(GlassTheme.makeText(ctx, opt.subtitle, 11.5f, GlassTheme.TEXT_TERTIARY).apply {
                        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = GlassTheme.dpx(ctx, 2f) }
                    })
                }
                row.addView(textCol)
                if (opt.selected) {
                    row.addView(GlassTheme.makeText(ctx, "●", 12f, accent, bold = true))
                }
                list.addView(row)
            }
            scroll.addView(list)
            scroll.post {
                if (scroll.height > maxH) {
                    scroll.layoutParams = LinearLayout.LayoutParams(-1, maxH)
                }
            }
            body.addView(scroll)
        }
    }

    fun showConfirm(
        ctx: Context,
        title: String,
        message: String,
        confirmLabel: String,
        cancelLabel: String? = "Cancel",
        accent: Int = GlassTheme.ACCENT_ANC,
        destructive: Boolean = false,
        onConfirm: () -> Unit = {}
    ) {
        val btnColor = if (destructive) GlassTheme.DANGER else accent
        baseSheet(ctx, title, message) { body, dismiss ->
            val btnRow = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(-1, -2).apply {
                    topMargin = GlassTheme.dpx(ctx, 4f)
                }
            }
            if (cancelLabel != null) {
                btnRow.addView(
                    UiHelpers.glassPillButton(ctx, cancelLabel) { dismiss() }.apply {
                        setPadding(0, GlassTheme.dpx(ctx, 12f), 0, GlassTheme.dpx(ctx, 12f))
                        layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply {
                            rightMargin = GlassTheme.dpx(ctx, 8f)
                        }
                    }
                )
            }
            btnRow.addView(
                UiHelpers.glassPillButton(ctx, confirmLabel, btnColor, filled = true) {
                    dismiss()
                    onConfirm()
                }.apply {
                    setPadding(0, GlassTheme.dpx(ctx, 12f), 0, GlassTheme.dpx(ctx, 12f))
                    layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
                }
            )
            body.addView(btnRow)
        }
    }

    fun showInput(
        ctx: Context,
        title: String,
        subtitle: String? = null,
        initial: String = "",
        hint: String = "",
        confirmLabel: String = "Create",
        accent: Int = GlassTheme.ACCENT_ANC,
        onSubmit: (String) -> Unit
    ) {
        baseSheet(ctx, title, subtitle) { body, dismiss ->
            val input = EditText(ctx).apply {
                setText(initial)
                this.hint = hint
                setSingleLine(true)
                setTextColor(GlassTheme.TEXT_PRIMARY)
                setHintTextColor(GlassTheme.TEXT_TERTIARY)
                textSize = 15f
                setPadding(
                    GlassTheme.dpx(ctx, 16f), GlassTheme.dpx(ctx, 13f),
                    GlassTheme.dpx(ctx, 16f), GlassTheme.dpx(ctx, 13f)
                )
                background = GradientDrawable().apply {
                    cornerRadius = GlassTheme.dp(ctx, 12f)
                    setColor(GlassTheme.SURFACE_ELEVATED)
                    setStroke(GlassTheme.dpx(ctx, 1f).coerceAtLeast(1), GlassTheme.BORDER_STRONG)
                }
                layoutParams = LinearLayout.LayoutParams(-1, -2).apply {
                    bottomMargin = GlassTheme.dpx(ctx, 16f)
                }
                setSelection(text.length)
            }
            body.addView(input)

            val btnRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
            btnRow.addView(
                UiHelpers.glassPillButton(ctx, "Cancel") { dismiss() }.apply {
                    setPadding(0, GlassTheme.dpx(ctx, 12f), 0, GlassTheme.dpx(ctx, 12f))
                    layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply {
                        rightMargin = GlassTheme.dpx(ctx, 8f)
                    }
                }
            )
            btnRow.addView(
                UiHelpers.glassPillButton(ctx, confirmLabel, accent, filled = true) {
                    val value = input.text.toString().trim()
                    dismiss()
                    onSubmit(value)
                }.apply {
                    setPadding(0, GlassTheme.dpx(ctx, 12f), 0, GlassTheme.dpx(ctx, 12f))
                    layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
                }
            )
            body.addView(btnRow)
        }
    }
}

package com.hari.t200buds.ui.screens

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.hari.t200buds.bluetooth.MacroRunner
import com.hari.t200buds.protocol.BudsState
import com.hari.t200buds.protocol.GestureActionOption
import com.hari.t200buds.protocol.GestureSlot
import com.hari.t200buds.ui.glass.GlassCardView
import com.hari.t200buds.ui.glass.GlassSegmentedBar
import com.hari.t200buds.ui.glass.GlassSheet
import com.hari.t200buds.ui.glass.GlassSwitch
import com.hari.t200buds.ui.theme.GlassTheme

class ControlsScreen(
    private val ctx: Context,
    private val macroRunner: MacroRunner,
    private val onSetGesture: (Int, Int, Int) -> Unit,
    private val onSetCycleMask: (Int) -> Unit
) {
    val root: View
    private var lastState = BudsState()
    private var selectedSide = 1 // 1 = Left, 2 = Right
    private val sideBar: GlassSegmentedBar
    private val slotValueTvs = LinkedHashMap<GestureSlot, TextView>()
    private val slotCards = LinkedHashMap<GestureSlot, GlassCardView>()
    private val cycleChips = LinkedHashMap<Int, TextView>()
    private val macroSwitch: GlassSwitch
    private val cfgBtn: TextView

    init {
        val (scroll, col) = UiHelpers.screenScroll(ctx)
        root = scroll

        col.addView(GlassTheme.makeText(ctx, "Button Controls", 23f, GlassTheme.TEXT_PRIMARY, bold = true).apply {
            setPadding(GlassTheme.dpx(ctx, 2f), GlassTheme.dpx(ctx, 10f), 0, GlassTheme.dpx(ctx, 14f))
        })

        sideBar = GlassSegmentedBar(ctx, listOf("Left Bud", "Right Bud")).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = GlassTheme.dpx(ctx, 14f) }
            onSelected = { idx ->
                selectedSide = if (idx == 0) 1 else 2
                render(lastState)
            }
        }
        col.addView(sideBar)

        // --- 3 Gesture Cards ---
        for (slot in GestureSlot.values()) {
            val (gc, gIn) = UiHelpers.glassCard(ctx, 16f, 15f, cornerDp = 16f, marginBottomDp = 10f, pressable = true)
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val leftCol = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            leftCol.addView(GlassTheme.makeText(ctx, slot.label, 16f, GlassTheme.TEXT_PRIMARY, medium = true))
            leftCol.addView(GlassTheme.makeText(ctx, slot.subtitle, 12f, GlassTheme.TEXT_TERTIARY).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = GlassTheme.dpx(ctx, 3f) }
            })
            val valueTv = GlassTheme.makeText(ctx, "—", 13f, GlassTheme.ACCENT_ANC, medium = true).apply {
                setPadding(GlassTheme.dpx(ctx, 10f), GlassTheme.dpx(ctx, 6f), GlassTheme.dpx(ctx, 10f), GlassTheme.dpx(ctx, 6f))
            }
            row.addView(leftCol)
            row.addView(valueTv)
            row.addView(GlassTheme.makeText(ctx, "  ›", 18f, GlassTheme.TEXT_TERTIARY))
            gIn.addView(row)
            gc.setOnClickListener {
                GlassTheme.tick(it)
                openActionPicker(slot)
            }
            slotCards[slot] = gc
            slotValueTvs[slot] = valueTv
            col.addView(gc)
        }

        // --- Touch & Hold Noise Cycle Modes (Shared across both buds) ---
        col.addView(UiHelpers.sectionLabel(ctx, "Noise Control Cycle (Touch & Hold)", topMarginDp = 12f))
        val (cc, cIn) = UiHelpers.glassCard(ctx, 16f, 15f)
        cIn.addView(GlassTheme.makeText(
            ctx,
            "Pick which modes Touch & Hold cycles through:",
            12f, GlassTheme.TEXT_SECONDARY
        ).apply { setPadding(0, 0, 0, GlassTheme.dpx(ctx, 10f)) })

        val primaryRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(0x08 to "ANC", 0x01 to "Off", 0x02 to "Transparency").forEachIndexed { idx, (bit, label) ->
            val chip = UiHelpers.glassPillButton(ctx, label) {
                toggleCycleBit(bit)
            }.apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx < 2) rightMargin = GlassTheme.dpx(ctx, 8f)
                }
            }
            cycleChips[bit] = chip
            primaryRow.addView(chip)
        }
        cIn.addView(primaryRow)
        col.addView(cc)

        // --- Minimal Clean Macros Card ---
        col.addView(UiHelpers.sectionLabel(ctx, "Macros", topMarginDp = 10f))
        val (mc, mIn) = UiHelpers.glassCard(ctx, 16f, 12f)
        val (mRow, msw) = UiHelpers.toggleRow(ctx, "Enable Macros") {
            macroRunner.setEnabled(it)
            render(lastState)
        }
        macroSwitch = msw
        mIn.addView(mRow)
        cfgBtn = UiHelpers.glassPillButton(ctx, "Configure Macros") {
            if (macroRunner.isEnabled()) openMacroDialog()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = GlassTheme.dpx(ctx, 8f) }
        }
        mIn.addView(cfgBtn)
        col.addView(mc)
    }

    private fun toggleCycleBit(bit: Int) {
        val next = lastState.ancCycleMask xor bit
        if (next == 0) return
        onSetCycleMask(next)
    }

    private fun openActionPicker(slot: GestureSlot) {
        val current = lastState.gestureCode(selectedSide, slot.actionByte)
        val options = GestureActionOption.values()
        var markedExtra = false
        val items = options.map { opt ->
            val header = if (opt.experimental && !markedExtra) {
                markedExtra = true
                "Extra Options"
            } else null
            GlassSheet.Option(
                label = opt.label,
                selected = current == opt.code,
                sectionHeader = header
            )
        }
        GlassSheet.showOptions(
            ctx = ctx,
            title = "${if (selectedSide == 1) "Left" else "Right"} · ${slot.label}",
            subtitle = "Choose what this gesture triggers",
            accent = GlassTheme.accentFor(lastState.ancMode),
            options = items
        ) { idx ->
            onSetGesture(selectedSide, slot.actionByte, options[idx].code)
        }
    }

    private fun openMacroDialog() {
        val accent = GlassTheme.accentFor(lastState.ancMode)
        val slots = GestureSlot.values()
        val sideName = if (selectedSide == 1) "Left" else "Right"
        GlassSheet.showOptions(
            ctx = ctx,
            title = "Configure Macros",
            subtitle = "$sideName bud gestures",
            accent = accent,
            options = slots.map {
                GlassSheet.Option(
                    label = it.label,
                    subtitle = macroRunner.getBinding(selectedSide, it.actionByte).label
                )
            }
        ) { which ->
            val slot = slots[which]
            val types = MacroRunner.MacroType.values()
            val cur = macroRunner.getBinding(selectedSide, slot.actionByte)
            GlassSheet.showOptions(
                ctx = ctx,
                title = "$sideName · ${slot.label}",
                subtitle = "Phone action",
                accent = accent,
                options = types.map { GlassSheet.Option(label = it.label, selected = it == cur) }
            ) { tIdx ->
                macroRunner.setBinding(selectedSide, slot.actionByte, types[tIdx])
                render(lastState)
            }
        }
    }

    fun render(s: BudsState) {
        lastState = s
        val accent = GlassTheme.accentFor(s.ancMode)
        sideBar.setAccent(accent)

        for (slot in GestureSlot.values()) {
            val code = s.gestureCode(selectedSide, slot.actionByte)
            val tv = slotValueTvs[slot] ?: continue
            tv.text = GestureActionOption.labelOf(code)
            tv.setTextColor(accent)
            tv.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = GlassTheme.dp(ctx, 8f)
                setColor(GlassTheme.SURFACE_ELEVATED)
                setStroke(GlassTheme.dpx(ctx, 0.8f).coerceAtLeast(1), GlassTheme.BORDER_STRONG)
            }
            slotCards[slot]?.setAccentGlow(accent, 0.10f)
        }

        for ((bit, chip) in cycleChips) {
            val on = (s.ancCycleMask and bit) != 0
            chip.background = UiHelpers.pillDrawable(ctx, accent, filled = on)
            chip.setTextColor(if (on) GlassTheme.TEXT_PRIMARY else GlassTheme.TEXT_TERTIARY)
        }

        val macrosOn = macroRunner.isEnabled()
        macroSwitch.setAccent(accent)
        macroSwitch.setChecked(macrosOn)
        cfgBtn.isEnabled = macrosOn
        cfgBtn.isClickable = macrosOn
        cfgBtn.alpha = if (macrosOn) 1f else 0.35f
        cfgBtn.background = UiHelpers.pillDrawable(ctx, accent, filled = macrosOn)
    }
}

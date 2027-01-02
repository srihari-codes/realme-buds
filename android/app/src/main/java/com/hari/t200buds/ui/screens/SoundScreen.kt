package com.hari.t200buds.ui.screens

import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.hari.t200buds.protocol.BudsState
import com.hari.t200buds.protocol.BuiltInEq
import com.hari.t200buds.protocol.CustomEqPreset
import com.hari.t200buds.protocol.T200Protocol
import com.hari.t200buds.ui.glass.GlassCardView
import com.hari.t200buds.ui.glass.GlassEqView
import com.hari.t200buds.ui.glass.GlassSheet
import com.hari.t200buds.ui.glass.GlassSliderView
import com.hari.t200buds.ui.glass.GlassSwitch
import com.hari.t200buds.ui.theme.GlassTheme

class SoundScreen(
    private val ctx: Context,
    private val onSelectBuiltInEq: (Int) -> Unit,
    private val onSaveCustomEq: (CustomEqPreset, Boolean) -> Unit,
    private val onDeleteCustomEq: (CustomEqPreset) -> Unit,
    private val onSwitchToggle: (Int, Boolean) -> Unit,
    private val onVolumeEnhToggle: (Boolean) -> Unit,
    private val onDynamicBandChange: (Int, Int) -> Unit
) {
    val root: View
    private var lastState = BudsState()
    private var wideRange = false

    private val presetCards = LinkedHashMap<BuiltInEq, GlassCardView>()
    private val customListRow: LinearLayout
    private val eqTitleTv: TextView
    private val eqView: GlassEqView
    private val newEqBtn: TextView
    private val delEqBtn: TextView
    private val rangeBtn: TextView

    private val dynSwitch: GlassSwitch
    private val slidersBox: LinearLayout
    private val sliderLow: GlassSliderView
    private val sliderMid: GlassSliderView
    private val sliderHigh: GlassSliderView
    private val valLow: TextView
    private val valMid: TextView
    private val valHigh: TextView

    init {
        val (scroll, col) = UiHelpers.screenScroll(ctx)
        root = scroll

        col.addView(GlassTheme.makeText(ctx, "Sound Studio", 23f, GlassTheme.TEXT_PRIMARY, bold = true).apply {
            setPadding(GlassTheme.dpx(ctx, 2f), GlassTheme.dpx(ctx, 10f), 0, GlassTheme.dpx(ctx, 12f))
        })

        // --- Built-in EQ Presets (2x2) ---
        col.addView(UiHelpers.sectionLabel(ctx, "EQ Mode", topMarginDp = 4f))
        val presets = BuiltInEq.values()
        for (rowIdx in 0..1) {
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = GlassTheme.dpx(ctx, 10f) }
            }
            for (colIdx in 0..1) {
                val preset = presets[rowIdx * 2 + colIdx]
                val (pc, pIn) = UiHelpers.glassCard(ctx, 14f, 12f, cornerDp = 14f, marginBottomDp = 0f, pressable = true)
                pIn.addView(GlassTheme.makeText(ctx, preset.label, 14.5f, GlassTheme.TEXT_PRIMARY, medium = true))
                pIn.addView(GlassTheme.makeText(ctx, preset.subtitle, 11.5f, GlassTheme.TEXT_TERTIARY).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = GlassTheme.dpx(ctx, 3f) }
                })
                pc.setOnClickListener {
                    GlassTheme.tick(it)
                    onSelectBuiltInEq(preset.id)
                }
                presetCards[preset] = pc
                row.addView(pc, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (colIdx == 0) rightMargin = GlassTheme.dpx(ctx, 5f) else leftMargin = GlassTheme.dpx(ctx, 5f)
                })
            }
            col.addView(row)
        }

        // --- Custom Equalizer (up to 3 hardware slots, 6 bands 50Hz..16kHz) ---
        col.addView(UiHelpers.sectionLabel(ctx, "Custom Equalizer (Max 3)", topMarginDp = 10f))
        val (eqCard, eqIn) = UiHelpers.glassCard(ctx, 14f, 14f)

        customListRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, GlassTheme.dpx(ctx, 10f))
        }
        eqIn.addView(customListRow)

        val eqHead = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(GlassTheme.dpx(ctx, 4f), 0, GlassTheme.dpx(ctx, 4f), GlassTheme.dpx(ctx, 4f))
        }
        eqTitleTv = GlassTheme.makeText(ctx, "Custom1 · 50Hz–16kHz", 14.5f, GlassTheme.TEXT_PRIMARY, medium = true).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        eqHead.addView(eqTitleTv)
        rangeBtn = UiHelpers.glassPillButton(ctx, "±6 dB") {
            wideRange = !wideRange
            val lim = if (wideRange) 10 else 6
            rangeBtn.text = "±$lim dB"
            eqView.setRange(-lim, lim)
            sliderLow.setRange(if (wideRange) -10 else -5, if (wideRange) 10 else 5)
            sliderMid.setRange(if (wideRange) -10 else -5, if (wideRange) 10 else 5)
            sliderHigh.setRange(if (wideRange) -10 else -5, if (wideRange) 10 else 5)
        }.apply {
            textSize = 11f
            setPadding(GlassTheme.dpx(ctx, 10f), GlassTheme.dpx(ctx, 4f), GlassTheme.dpx(ctx, 10f), GlassTheme.dpx(ctx, 4f))
        }
        eqHead.addView(rangeBtn)
        eqIn.addView(eqHead)

        eqView = GlassEqView(ctx).apply {
            onBandChanged = { gains, isFinal ->
                if (isFinal) {
                    val active = activeCustomPreset()
                    if (active != null) {
                        onSaveCustomEq(active.copy(gains = gains), false)
                    } else {
                        onSaveCustomEq(
                            CustomEqPreset(0, "Custom1", true, -6, 6, T200Protocol.DEFAULT_FREQS, gains),
                            true
                        )
                    }
                }
            }
        }
        eqIn.addView(eqView)

        val eqBtns = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, GlassTheme.dpx(ctx, 6f), 0, 0)
        }
        val resetBtn = UiHelpers.glassPillButton(ctx, "Reset") {
            val active = activeCustomPreset() ?: return@glassPillButton
            val zeros = List(active.freqs.size) { 0 }
            onSaveCustomEq(active.copy(gains = zeros), false)
        }
        newEqBtn = UiHelpers.glassPillButton(ctx, "+ New") { promptNewEq() }
        delEqBtn = UiHelpers.glassPillButton(ctx, "Delete") {
            val active = activeCustomPreset() ?: return@glassPillButton
            GlassSheet.showConfirm(
                ctx = ctx,
                title = "Delete ${active.name}?",
                message = "Removes this custom EQ preset from your earbuds.",
                confirmLabel = "Delete",
                destructive = true
            ) { onDeleteCustomEq(active) }
        }
        eqBtns.addView(resetBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            rightMargin = GlassTheme.dpx(ctx, 6f)
        })
        eqBtns.addView(newEqBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            rightMargin = GlassTheme.dpx(ctx, 6f)
        })
        eqBtns.addView(delEqBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        eqIn.addView(eqBtns)
        col.addView(eqCard)

        // --- Dynamic Audio (3-band Bass Engine) ---
        col.addView(UiHelpers.sectionLabel(ctx, "Dynamic Audio", topMarginDp = 10f))
        val (dc, dIn) = UiHelpers.glassCard(ctx, 16f, 12f)
        val (dynRow, dsw) = UiHelpers.toggleRow(ctx, "Dynamic Audio") {
            onSwitchToggle(T200Protocol.FEAT_DYNAMIC_AUDIO, it)
        }
        dynSwitch = dsw
        dIn.addView(dynRow)
        dIn.addView(UiHelpers.divider(ctx))

        slidersBox = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        val (lRow, lSld, lVal) = bandRow("Low") { v, f -> if (f) onDynamicBandChange(1, v) }
        val (mRow, mSld, mVal) = bandRow("Mid") { v, f -> if (f) onDynamicBandChange(2, v) }
        val (hRow, hSld, hVal) = bandRow("High") { v, f -> if (f) onDynamicBandChange(3, v) }
        sliderLow = lSld; sliderMid = mSld; sliderHigh = hSld
        valLow = lVal; valMid = mVal; valHigh = hVal
        slidersBox.addView(lRow); slidersBox.addView(mRow); slidersBox.addView(hRow)
        dIn.addView(slidersBox)
        col.addView(dc)
    }

    private fun bandRow(label: String, onChange: (Int, Boolean) -> Unit): Triple<LinearLayout, GlassSliderView, TextView> {
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, GlassTheme.dpx(ctx, 6f), 0, GlassTheme.dpx(ctx, 4f))
        }
        row.addView(GlassTheme.makeText(ctx, label, 13f, GlassTheme.TEXT_SECONDARY, medium = true).apply {
            layoutParams = LinearLayout.LayoutParams(GlassTheme.dpx(ctx, 42f), LinearLayout.LayoutParams.WRAP_CONTENT)
        })
        val valueTv = GlassTheme.makeText(ctx, "0", 12.5f, GlassTheme.TEXT_PRIMARY, medium = true).apply {
            gravity = Gravity.END
            layoutParams = LinearLayout.LayoutParams(GlassTheme.dpx(ctx, 30f), LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        val sld = GlassSliderView(ctx, -5, 5).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            onChanged = { v, fin ->
                valueTv.text = if (v > 0) "+$v" else "$v"
                onChange(v, fin)
            }
        }
        row.addView(sld)
        row.addView(valueTv)
        return Triple(row, sld, valueTv)
    }

    private fun activeCustomPreset(): CustomEqPreset? =
        lastState.customEqs.firstOrNull { it.id == lastState.eqCurrentId }
            ?: lastState.customEqs.firstOrNull { it.selected }
            ?: lastState.customEqs.firstOrNull()

    private fun promptNewEq() {
        val accent = GlassTheme.accentFor(lastState.ancMode)
        if (lastState.customEqs.size >= 3) {
            GlassSheet.showConfirm(
                ctx = ctx,
                title = "Preset limit reached",
                message = "Your earbuds support up to 3 custom EQ presets. Delete one first to add another.",
                confirmLabel = "Got it",
                cancelLabel = null,
                accent = accent
            )
            return
        }
        GlassSheet.showInput(
            ctx = ctx,
            title = "New Custom EQ",
            subtitle = "Give your equalizer preset a name",
            initial = "Custom${lastState.customEqs.size + 1}",
            hint = "Preset name",
            confirmLabel = "Create",
            accent = accent
        ) { raw ->
            val name = raw.ifEmpty { "Custom" }
            onSaveCustomEq(
                CustomEqPreset(0, name, true, -6, 6, T200Protocol.DEFAULT_FREQS, List(6) { 0 }),
                true
            )
        }
    }

    fun render(s: BudsState) {
        lastState = s
        val accent = GlassTheme.accentFor(s.ancMode)

        for ((preset, card) in presetCards) {
            val selected = s.eqCurrentId == preset.id
            card.setAccentGlow(if (selected) accent else 0, if (selected) 0.34f else 0f)
        }

        customListRow.removeAllViews()
        for (p in s.customEqs) {
            val isSel = s.eqCurrentId == p.id
            val chip = UiHelpers.glassPillButton(ctx, p.name, accent, filled = isSel) {
                onSelectBuiltInEq(p.id)
            }.apply {
                textSize = 12f
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { rightMargin = GlassTheme.dpx(ctx, 8f) }
            }
            customListRow.addView(chip)
        }
        if (s.customEqs.isEmpty()) {
            customListRow.addView(GlassTheme.makeText(ctx, "No custom presets yet — tap + New", 12f, GlassTheme.TEXT_TERTIARY))
        }

        val active = activeCustomPreset()
        eqTitleTv.text = if (active != null) "${active.name} · 50Hz–16kHz" else "Equalizer · 50Hz–16kHz"
        val lim = if (wideRange) 10 else 6
        eqView.setData(
            active?.freqs ?: T200Protocol.DEFAULT_FREQS,
            active?.gains ?: List(6) { 0 },
            -lim, lim, accent
        )
        newEqBtn.alpha = if (s.customEqs.size < 3) 1f else 0.45f
        delEqBtn.alpha = if (active != null) 1f else 0.45f

        dynSwitch.setAccent(accent)
        dynSwitch.setChecked(s.dynamicAudioOn, animate = true)
        val enabled = s.dynamicAudioOn
        sliderLow.isEnabled = enabled
        sliderMid.isEnabled = enabled
        sliderHigh.isEnabled = enabled
        slidersBox.alpha = if (enabled) 1f else 0.34f
        sliderLow.setValue(s.dynamicLow, accent); valLow.text = fmtDb(s.dynamicLow)
        sliderMid.setValue(s.dynamicMid, accent); valMid.text = fmtDb(s.dynamicMid)
        sliderHigh.setValue(s.dynamicHigh, accent); valHigh.text = fmtDb(s.dynamicHigh)
    }

    private fun fmtDb(v: Int): String = if (v > 0) "+$v" else "$v"
}

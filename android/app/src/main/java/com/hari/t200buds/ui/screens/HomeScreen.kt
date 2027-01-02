package com.hari.t200buds.ui.screens

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.hari.t200buds.bluetooth.UsageStore
import com.hari.t200buds.protocol.AncMode
import com.hari.t200buds.protocol.AncStrength
import com.hari.t200buds.protocol.BudsState
import com.hari.t200buds.protocol.ConnectionState
import com.hari.t200buds.protocol.T200Protocol
import com.hari.t200buds.ui.glass.BatteryArcView
import com.hari.t200buds.ui.glass.GlassCardView
import com.hari.t200buds.ui.glass.GlassSegmentedBar
import com.hari.t200buds.ui.glass.MiniRssiGaugeView
import com.hari.t200buds.ui.glass.PowerIconButton
import com.hari.t200buds.ui.theme.GlassTheme

class HomeScreen(
    private val ctx: Context,
    private val onConnectTap: () -> Unit,
    private val onRefreshTap: () -> Unit,
    private val onAncSelected: (Int) -> Unit,
    private val onSwitchToggle: (Int, Boolean) -> Unit,
    private val onVolumeEnhToggle: (Boolean) -> Unit,
    private val onOpenUsage: () -> Unit
) {
    val root: View
    private val statusDot: View
    private val statusTitle: TextView
    private val refreshBtn: TextView
    private val powerBtn: PowerIconButton
    private var spinAnim: android.animation.ObjectAnimator? = null
    private val rssiGaugeL: MiniRssiGaugeView
    private val rssiGaugeR: MiniRssiGaugeView
    private val batteryCard: GlassCardView
    private val batL: BatteryArcView
    private val batC: BatteryArcView
    private val batR: BatteryArcView
    private val ancCard: GlassCardView
    private val ancBar: GlassSegmentedBar
    private val strengthWrap: LinearLayout
    private val strengthBar: GlassSegmentedBar
    private val strengths = listOf(AncStrength.LIGHT, AncStrength.MEDIUM, AncStrength.DEEP, AncStrength.SMART)

    private val tileGame = QuickTile(ctx, "Game Mode", "Low latency")
    private val tileSpatial = QuickTile(ctx, "Spatial Audio", "3D stage")
    private val tileHiDef = QuickTile(ctx, "Hi-Def LDAC", "Re-links BT")
    private val tileVol = QuickTile(ctx, "Volume Boost", "Sound enhancer")
    private val tileVoices = QuickTile(ctx, "Enhance Voices", "Vocal clarity")
    private val tileDual = QuickTile(ctx, "Dual Connect", "Two devices")

    private val usageTotalTv: TextView
    private val usageTodayTv: TextView
    private val usageLeftTv: TextView
    private val usageRightTv: TextView
    private val usageAudioTv: TextView

    private var lastState = BudsState()

    init {
        val (scroll, col) = UiHelpers.screenScroll(ctx)
        root = scroll

        // --- Clean Header: "Realme Buds T200" + simple status dot/label ---
        val header = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(GlassTheme.dpx(ctx, 2f), GlassTheme.dpx(ctx, 8f), GlassTheme.dpx(ctx, 2f), GlassTheme.dpx(ctx, 14f))
        }
        val titleCol = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleCol.addView(GlassTheme.makeText(ctx, "Realme Buds T200", 22.5f, GlassTheme.TEXT_PRIMARY, bold = true))
        val subRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = GlassTheme.dpx(ctx, 5f) }
        }
        statusDot = View(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(GlassTheme.dpx(ctx, 8f), GlassTheme.dpx(ctx, 8f)).apply {
                rightMargin = GlassTheme.dpx(ctx, 7f)
            }
        }
        statusTitle = GlassTheme.makeText(ctx, "Disconnected", 12.5f, GlassTheme.TEXT_SECONDARY, medium = true)
        subRow.addView(statusDot)
        subRow.addView(statusTitle)
        titleCol.addView(subRow)
        header.addView(titleCol)

        refreshBtn = UiHelpers.glassPillButton(ctx, "↻") {
            startRefreshSpin()
            onRefreshTap()
        }.apply {
            textSize = 15f
            setPadding(0, 0, 0, 0)
            layoutParams = LinearLayout.LayoutParams(GlassTheme.dpx(ctx, 36f), GlassTheme.dpx(ctx, 36f))
        }
        header.addView(refreshBtn)
        header.addView(UiHelpers.spacer(ctx, 8f))
        powerBtn = PowerIconButton(ctx).apply {
            setOnClickListener {
                GlassTheme.tick(it)
                onConnectTap()
            }
        }
        header.addView(powerBtn)
        col.addView(header)

        // --- Battery Hero Glass Card (cute mini L/R RSSI speedometers, FW moved to Devices) ---
        val (bc, bInner) = UiHelpers.glassCard(ctx, padHDp = 16f, padVDp = 13f, marginBottomDp = 11f)
        batteryCard = bc
        val batTop = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        batTop.addView(GlassTheme.makeText(ctx, "Battery", 14f, GlassTheme.TEXT_SECONDARY, medium = true).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        rssiGaugeL = MiniRssiGaugeView(ctx, "L")
        rssiGaugeR = MiniRssiGaugeView(ctx, "R")
        batTop.addView(rssiGaugeL)
        batTop.addView(UiHelpers.spacer(ctx, 6f))
        batTop.addView(rssiGaugeR)
        bInner.addView(batTop)

        val arcs = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, GlassTheme.dpx(ctx, 6f), 0, GlassTheme.dpx(ctx, 2f))
        }
        batL = BatteryArcView(ctx, "Left")
        batC = BatteryArcView(ctx, "Case")
        batR = BatteryArcView(ctx, "Right")
        arcs.addView(batL, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        arcs.addView(batC, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        arcs.addView(batR, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        bInner.addView(arcs)
        col.addView(bc)

        // --- Noise Control Switcher + ANC-Only Segmented Strength Bar ---
        val (ac, aInner) = UiHelpers.glassCard(ctx, padHDp = 16f, padVDp = 13f, marginBottomDp = 11f)
        ancCard = ac
        aInner.addView(GlassTheme.makeText(ctx, "Noise Control", 15f, GlassTheme.TEXT_PRIMARY, medium = true).apply {
            setPadding(GlassTheme.dpx(ctx, 2f), 0, 0, GlassTheme.dpx(ctx, 11f))
        })

        ancBar = GlassSegmentedBar(ctx, listOf("ANC", "Off", "Transp")).apply {
            onSelected = { idx ->
                val mode = when (idx) {
                    0 -> AncMode.ANC.wireByte
                    1 -> AncMode.OFF.wireByte
                    else -> AncMode.TRANSPARENCY.wireByte
                }
                onAncSelected(mode)
            }
        }
        aInner.addView(ancBar)

        strengthWrap = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(0, GlassTheme.dpx(ctx, 12f), 0, GlassTheme.dpx(ctx, 2f))
        }
        strengthWrap.addView(GlassTheme.makeText(ctx, "ANC DEPTH", 10f, GlassTheme.TEXT_TERTIARY, medium = true).apply {
            letterSpacing = 0.08f
            setPadding(GlassTheme.dpx(ctx, 4f), 0, 0, GlassTheme.dpx(ctx, 6f))
        })
        strengthBar = GlassSegmentedBar(ctx, listOf("Light", "Med", "Deep", "Smart"), compact = true).apply {
            onSelected = { idx ->
                onAncSelected(strengths[idx].wireByte)
            }
        }
        strengthWrap.addView(strengthBar)
        aInner.addView(strengthWrap)
        col.addView(ac)

        // --- Quick Toggles 3x2 Symmetric Glass Grid ---
        col.addView(UiHelpers.sectionLabel(ctx, "Quick Toggles", topMarginDp = 4f))
        tileGame.card.setOnClickListener {
            GlassTheme.tick(it); onSwitchToggle(T200Protocol.FEAT_GAME_MODE, !lastState.gameModeOn)
        }
        tileSpatial.card.setOnClickListener {
            GlassTheme.tick(it); onSwitchToggle(T200Protocol.FEAT_SPATIAL, !lastState.spatialAudioOn)
        }
        tileHiDef.card.setOnClickListener {
            GlassTheme.tick(it); onSwitchToggle(T200Protocol.FEAT_HI_DEF, !lastState.hiDefOn)
        }
        tileVol.card.setOnClickListener {
            GlassTheme.tick(it); onVolumeEnhToggle(!lastState.volumeEnhancerOn)
        }
        tileVoices.card.setOnClickListener {
            GlassTheme.tick(it); onSwitchToggle(T200Protocol.FEAT_VOCAL_ENHANCE, !lastState.vocalEnhanceOn)
        }
        tileDual.card.setOnClickListener {
            GlassTheme.tick(it); onSwitchToggle(T200Protocol.FEAT_DUAL_CONN, !lastState.dualConnectionOn)
        }
        col.addView(tileRow(tileGame, tileSpatial))
        col.addView(tileRow(tileHiDef, tileVol))
        col.addView(tileRow(tileVoices, tileDual))

        // --- Broader Total Listening Time Card (tap anywhere to open Devices, no "View" text) ---
        val (uc, uInner) = UiHelpers.glassCard(ctx, padHDp = 16f, padVDp = 13f, marginBottomDp = 0f, pressable = true)
        uc.setOnClickListener {
            GlassTheme.tick(it)
            onOpenUsage()
        }
        uInner.addView(GlassTheme.makeText(ctx, "Total Listening Time", 12f, GlassTheme.TEXT_SECONDARY, medium = true))

        val heroStats = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, GlassTheme.dpx(ctx, 5f), 0, GlassTheme.dpx(ctx, 8f))
        }
        val totCol = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        }
        usageTotalTv = GlassTheme.makeText(ctx, "0m", 22f, GlassTheme.TEXT_PRIMARY, bold = true, tabular = true)
        totCol.addView(usageTotalTv)
        totCol.addView(GlassTheme.makeText(ctx, "Total", 10.5f, GlassTheme.TEXT_TERTIARY))

        val todayCol = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        }
        usageTodayTv = GlassTheme.makeText(ctx, "0m", 22f, GlassTheme.TEXT_PRIMARY, bold = true, tabular = true)
        todayCol.addView(usageTodayTv)
        todayCol.addView(GlassTheme.makeText(ctx, "Today", 10.5f, GlassTheme.TEXT_TERTIARY))

        val subDiv = View(ctx).apply {
            setBackgroundColor(Color.argb(36, 255, 255, 255))
            layoutParams = LinearLayout.LayoutParams(GlassTheme.dpx(ctx, 1f), GlassTheme.dpx(ctx, 30f)).apply {
                rightMargin = GlassTheme.dpx(ctx, 14f)
            }
        }
        heroStats.addView(totCol)
        heroStats.addView(subDiv)
        heroStats.addView(todayCol)
        uInner.addView(heroStats)

        val budRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        usageLeftTv = GlassTheme.makeText(ctx, "Left —", 11.5f, GlassTheme.TEXT_SECONDARY, medium = true).apply {
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        }
        usageRightTv = GlassTheme.makeText(ctx, "Right —", 11.5f, GlassTheme.TEXT_SECONDARY, medium = true).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        }
        usageAudioTv = GlassTheme.makeText(ctx, "Audio 0m", 11.5f, GlassTheme.TEXT_TERTIARY).apply {
            gravity = Gravity.END
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        }
        budRow.addView(usageLeftTv)
        budRow.addView(usageRightTv)
        budRow.addView(usageAudioTv)
        uInner.addView(budRow)
        col.addView(uc)

        scroll.post { scroll.scrollTo(0, 0) }
    }

    private fun tileRow(left: QuickTile, right: QuickTile): LinearLayout =
        LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = GlassTheme.dpx(ctx, 9f) }
            addView(left.card, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                rightMargin = GlassTheme.dpx(ctx, 4.5f)
            })
            addView(right.card, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                leftMargin = GlassTheme.dpx(ctx, 4.5f)
            })
        }

    fun render(s: BudsState) {
        lastState = s
        val accent = GlassTheme.accentFor(s.ancMode)
        val dotColor = when (s.connectionState) {
            ConnectionState.CONNECTED -> GlassTheme.GOOD
            ConnectionState.CONNECTING, ConnectionState.RECONNECTING -> GlassTheme.WARN
            ConnectionState.DISCONNECTED -> GlassTheme.TEXT_TERTIARY
        }
        statusDot.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(dotColor)
        }
        statusTitle.text = when (s.connectionState) {
            ConnectionState.CONNECTED -> "Connected"
            ConnectionState.CONNECTING -> "Connecting…"
            ConnectionState.RECONNECTING -> "Reconnecting…"
            ConnectionState.DISCONNECTED -> s.statusMessage?.takeIf { it.contains("timed out", true) || it.contains("Turn on", true) || it.contains("Pair", true) } ?: "Disconnected"
        }
        statusTitle.setTextColor(
            if (s.connectionState == ConnectionState.CONNECTED) GlassTheme.GOOD
            else if (s.connectionState == ConnectionState.CONNECTING || s.connectionState == ConnectionState.RECONNECTING) GlassTheme.WARN
            else GlassTheme.TEXT_SECONDARY
        )
        when (s.connectionState) {
            ConnectionState.CONNECTED -> powerBtn.update(GlassTheme.withAlpha(GlassTheme.DANGER, 0.65f), GlassTheme.DANGER, false, "Disconnect")
            ConnectionState.CONNECTING, ConnectionState.RECONNECTING -> powerBtn.update(GlassTheme.withAlpha(GlassTheme.WARN, 0.72f), GlassTheme.WARN, true, "Cancel")
            ConnectionState.DISCONNECTED -> powerBtn.update(GlassTheme.BORDER_STRONG, GlassTheme.TEXT_PRIMARY, false, "Connect")
        }

        batteryCard.setAccentGlow(accent, 0.14f)
        rssiGaugeL.update(s.rssiLeft)
        rssiGaugeR.update(s.rssiRight)
        batL.update(s.batteryLeft?.percent, s.batteryLeft?.charging == true, accent)
        batC.update(s.batteryCase?.percent, s.batteryCase?.charging == true, accent)
        batR.update(s.batteryRight?.percent, s.batteryRight?.charging == true, accent)

        ancCard.setAccentGlow(accent, 0.22f)
        ancBar.setAccent(accent)
        ancBar.setSelectedIndex(
            when (s.ancMode) {
                AncMode.ANC -> 0
                AncMode.OFF -> 1
                AncMode.TRANSPARENCY -> 2
            },
            animate = true
        )

        // Show sleek ANC Depth segmented bar ONLY when Noise Cancellation mode is active
        val showDepth = s.ancMode == AncMode.ANC
        if (showDepth && strengthWrap.visibility != View.VISIBLE) {
            strengthWrap.alpha = 0f
            strengthWrap.visibility = View.VISIBLE
            strengthWrap.animate().alpha(1f).setDuration(180).start()
        } else if (!showDepth && strengthWrap.visibility == View.VISIBLE) {
            strengthWrap.visibility = View.GONE
        }
        strengthBar.setAccent(accent)
        val stIdx = strengths.indexOfFirst { it.wireByte == s.ancRaw }.takeIf { it >= 0 } ?: 2
        strengthBar.setSelectedIndex(stIdx, animate = true)

        tileGame.update(s.gameModeOn, GlassTheme.ACCENT_PRIMARY)
        tileSpatial.update(s.spatialAudioOn, GlassTheme.ACCENT_PRIMARY)
        tileHiDef.update(s.hiDefOn, GlassTheme.WARN)
        tileVol.update(s.volumeEnhancerOn, GlassTheme.ACCENT_TRANS)
        tileVoices.update(s.vocalEnhanceOn, GlassTheme.ACCENT_PRIMARY)
        tileDual.update(s.dualConnectionOn, GlassTheme.ACCENT_ANC)

        usageTotalTv.text = UsageStore.formatDuration(s.localConnectedSec)
        usageTodayTv.text = UsageStore.formatDuration(s.todayConnectedSec)
        usageTodayTv.setTextColor(accent)
        usageLeftTv.text = if (s.hwUseLeft > 0) "Left ${UsageStore.formatDuration(s.hwUseLeft * 60)}" else "Left —"
        usageRightTv.text = if (s.hwUseRight > 0) "Right ${UsageStore.formatDuration(s.hwUseRight * 60)}" else "Right —"
        usageAudioTv.text = "Audio ${UsageStore.formatDuration(s.localAudioSec)}"

        if (s.isRefreshing) {
            startRefreshSpin()
        } else {
            stopRefreshSpin()
        }
    }

    private fun startRefreshSpin() {
        if (spinAnim?.isRunning == true) return
        spinAnim = android.animation.ObjectAnimator.ofFloat(refreshBtn, View.ROTATION, 0f, 360f).apply {
            duration = 650L
            repeatCount = android.animation.ObjectAnimator.INFINITE
            interpolator = android.view.animation.LinearInterpolator()
            start()
        }
        refreshBtn.alpha = 0.72f
    }

    private fun stopRefreshSpin() {
        spinAnim?.cancel()
        spinAnim = null
        refreshBtn.rotation = 0f
        refreshBtn.alpha = 1f
    }

    private class QuickTile(ctx: Context, title: String, sub: String) {
        val card = GlassCardView(ctx, cornerDp = 14f, pressable = true).apply {
            isClickable = true
            isFocusable = true
        }
        private val statePill = UiHelpers.badge(ctx, "OFF", GlassTheme.TEXT_TERTIARY)

        init {
            val col = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(
                    GlassTheme.dpx(ctx, 14f), GlassTheme.dpx(ctx, 11f),
                    GlassTheme.dpx(ctx, 14f), GlassTheme.dpx(ctx, 11f)
                )
            }
            val top = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            top.addView(GlassTheme.makeText(ctx, title, 13.5f, GlassTheme.TEXT_PRIMARY, medium = true).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            top.addView(statePill)
            col.addView(top)
            col.addView(GlassTheme.makeText(ctx, sub, 11f, GlassTheme.TEXT_TERTIARY).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = GlassTheme.dpx(ctx, 4f) }
            })
            card.addView(col)
        }

        fun update(on: Boolean, accent: Int) {
            card.setAccentGlow(if (on) accent else Color.TRANSPARENT, if (on) 0.24f else 0f)
            statePill.text = if (on) "ON" else "OFF"
            val col = if (on) accent else GlassTheme.TEXT_TERTIARY
            statePill.setTextColor(col)
            statePill.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = GlassTheme.dp(card.context, 6f)
                setColor(if (on) GlassTheme.withAlpha(col, 0.14f) else GlassTheme.SURFACE_ELEVATED)
                setStroke(
                    GlassTheme.dpx(card.context, 0.8f).coerceAtLeast(1),
                    if (on) GlassTheme.withAlpha(col, 0.42f) else GlassTheme.BORDER
                )
            }
        }
    }
}

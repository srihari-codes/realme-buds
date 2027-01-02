package com.hari.t200buds.ui.screens

import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.hari.t200buds.bluetooth.PhoneRinger
import com.hari.t200buds.bluetooth.UsageStore
import com.hari.t200buds.protocol.BudsState
import com.hari.t200buds.protocol.MultipointDevice
import com.hari.t200buds.protocol.T200Protocol
import com.hari.t200buds.ui.glass.GlassSheet
import com.hari.t200buds.ui.glass.GlassSwitch
import com.hari.t200buds.ui.glass.UsageBarChartView
import com.hari.t200buds.ui.theme.GlassTheme

class DevicesScreen(
    private val ctx: Context,
    private val onSwitchToggle: (Int, Boolean) -> Unit,
    private val onDeviceConnectToggle: (MultipointDevice, Boolean) -> Unit,
    private val onFindBuds: (Boolean) -> Unit,
    private val onResetUsage: () -> Unit,
    private val onPickBtDevice: () -> Unit
) {
    val root: View
    private val dualSw: GlassSwitch
    private val devicesBox: LinearLayout
    private val findPhoneSw: GlassSwitch
    private val testRingBtn: TextView
    private var budsRinging = false
    private val findBudsBtn: TextView

    private val totalConnTv: TextView
    private val totalAudioTv: TextView
    private val todayTv: TextView
    private val hwCounterTv: TextView
    private val chartView: UsageBarChartView
    private val diagTv: TextView
    private val fwBadge: TextView
    private val logToggleBtn: TextView
    private val logTv: TextView
    private var showLogs = false
    private var lastAccent = GlassTheme.ACCENT_ANC

    init {
        val (scroll, col) = UiHelpers.screenScroll(ctx)
        root = scroll

        val head = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(GlassTheme.dpx(ctx, 2f), GlassTheme.dpx(ctx, 10f), 0, GlassTheme.dpx(ctx, 12f))
        }
        head.addView(GlassTheme.makeText(ctx, "Devices & Stats", 23f, GlassTheme.TEXT_PRIMARY, bold = true).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        head.addView(UiHelpers.glassPillButton(ctx, "Pair / Pick") { onPickBtDevice() }.apply { textSize = 11.5f })
        col.addView(head)

        // --- Dual Connection Card ---
        col.addView(UiHelpers.sectionLabel(ctx, "Dual Connection", topMarginDp = 4f))
        val (dc, dIn) = UiHelpers.glassCard(ctx, 16f, 12f)
        val (dRow, dsw) = UiHelpers.toggleRow(ctx, "Dual Connection", "Connect two devices simultaneously") {
            onSwitchToggle(T200Protocol.FEAT_DUAL_CONN, it)
        }
        dualSw = dsw
        dIn.addView(dRow)
        dIn.addView(UiHelpers.divider(ctx))
        devicesBox = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, GlassTheme.dpx(ctx, 8f), 0, 0)
        }
        dIn.addView(devicesBox)
        col.addView(dc)

        // --- Find My Phone & Find My Buds ---
        col.addView(UiHelpers.sectionLabel(ctx, "Find My Devices", topMarginDp = 10f))
        val (fc, fIn) = UiHelpers.glassCard(ctx, 16f, 12f)
        val (fRow, fsw) = UiHelpers.toggleRow(ctx, "Find My Phone", "Press 4× on earbud to ring phone") {
            onSwitchToggle(T200Protocol.FEAT_FIND_PHONE, it)
        }
        findPhoneSw = fsw
        fIn.addView(fRow)

        val btnRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, GlassTheme.dpx(ctx, 6f), 0, GlassTheme.dpx(ctx, 2f))
        }
        testRingBtn = UiHelpers.glassPillButton(ctx, "Test Phone Ring") {
            if (PhoneRinger.isRinging()) {
                PhoneRinger.stop(ctx)
                testRingBtn.text = "Test Phone Ring"
            } else {
                PhoneRinger.ring(ctx)
                testRingBtn.text = "Stop Ring"
            }
        }
        findBudsBtn = UiHelpers.glassPillButton(ctx, "Ring Buds") {
            if (!budsRinging) {
                GlassSheet.showConfirm(
                    ctx = ctx,
                    title = "Remove earbuds first",
                    message = "Find My Buds plays a loud high-pitched beep from your earbuds.",
                    confirmLabel = "Play sound",
                    accent = GlassTheme.WARN
                ) {
                    budsRinging = true
                    findBudsBtn.text = "Stop Buds"
                    onFindBuds(true)
                }
            } else {
                budsRinging = false
                findBudsBtn.text = "Ring Buds"
                onFindBuds(false)
            }
        }
        btnRow.addView(testRingBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            rightMargin = GlassTheme.dpx(ctx, 8f)
        })
        btnRow.addView(findBudsBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        fIn.addView(btnRow)
        col.addView(fc)

        // --- Total Hours Used ---
        col.addView(UiHelpers.sectionLabel(ctx, "Total Usage Hours", topMarginDp = 10f))
        val (uc, uIn) = UiHelpers.glassCard(ctx, 16f, 16f)
        val statRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        val c1 = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, -2, 1f) }
        c1.addView(GlassTheme.makeText(ctx, "CONNECTED", 10.5f, GlassTheme.TEXT_TERTIARY, medium = true))
        totalConnTv = GlassTheme.makeText(ctx, "0m", 22f, GlassTheme.TEXT_PRIMARY, bold = true)
        c1.addView(totalConnTv)

        val c2 = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, -2, 1f) }
        c2.addView(GlassTheme.makeText(ctx, "ACTIVE AUDIO", 10.5f, GlassTheme.TEXT_TERTIARY, medium = true))
        totalAudioTv = GlassTheme.makeText(ctx, "0m", 22f, GlassTheme.ACCENT_ANC, bold = true)
        c2.addView(totalAudioTv)

        statRow.addView(c1); statRow.addView(c2)
        uIn.addView(statRow)

        todayTv = GlassTheme.makeText(ctx, "Today: 0m connected · 0m audio", 12f, GlassTheme.TEXT_SECONDARY).apply {
            setPadding(0, GlassTheme.dpx(ctx, 8f), 0, GlassTheme.dpx(ctx, 10f))
        }
        uIn.addView(todayTv)
        chartView = UsageBarChartView(ctx)
        uIn.addView(chartView)

        val hwRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, GlassTheme.dpx(ctx, 10f), 0, 0)
        }
        hwCounterTv = GlassTheme.makeText(ctx, "Earbuds counter: —", 11.5f, GlassTheme.TEXT_TERTIARY).apply {
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        }
        hwRow.addView(hwCounterTv)
        hwRow.addView(UiHelpers.glassPillButton(ctx, "Reset") {
            GlassSheet.showConfirm(
                ctx = ctx,
                title = "Reset local usage?",
                message = "Clears daily listening stats saved on this phone.",
                confirmLabel = "Reset",
                destructive = true
            ) { onResetUsage() }
        }.apply {
            textSize = 11f
            setPadding(GlassTheme.dpx(ctx, 10f), GlassTheme.dpx(ctx, 4f), GlassTheme.dpx(ctx, 10f), GlassTheme.dpx(ctx, 4f))
        })
        uIn.addView(hwRow)
        col.addView(uc)

        // --- Diagnostics & Live Log ---
        col.addView(UiHelpers.sectionLabel(ctx, "Hardware Info & Log", topMarginDp = 10f))
        val (lc, lIn) = UiHelpers.glassCard(ctx, 16f, 14f)
        val fwRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, GlassTheme.dpx(ctx, 8f))
        }
        fwRow.addView(GlassTheme.makeText(ctx, "Firmware Version", 13.5f, GlassTheme.TEXT_PRIMARY, medium = true).apply {
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        })
        fwBadge = UiHelpers.badge(ctx, "FW —", GlassTheme.ACCENT_ANC)
        fwRow.addView(fwBadge)
        lIn.addView(fwRow)
        lIn.addView(UiHelpers.divider(ctx))
        diagTv = GlassTheme.makeText(ctx, "—", 12f, GlassTheme.TEXT_SECONDARY).apply {
            setLineSpacing(GlassTheme.dp(ctx, 4f), 1f)
            setPadding(0, GlassTheme.dpx(ctx, 8f), 0, 0)
        }
        lIn.addView(diagTv)
        logToggleBtn = UiHelpers.glassPillButton(ctx, "Show Live Protocol Log") {
            showLogs = !showLogs
            logTv.visibility = if (showLogs) View.VISIBLE else View.GONE
            logToggleBtn.text = if (showLogs) "Hide Live Protocol Log" else "Show Live Protocol Log"
            logToggleBtn.background = UiHelpers.pillDrawable(ctx, lastAccent, filled = showLogs)
        }.apply {
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = GlassTheme.dpx(ctx, 10f) }
        }
        lIn.addView(logToggleBtn)
        logTv = GlassTheme.makeText(ctx, "No logs yet", 10.5f, GlassTheme.TEXT_TERTIARY).apply {
            visibility = View.GONE
            typeface = android.graphics.Typeface.MONOSPACE
            setPadding(0, GlassTheme.dpx(ctx, 10f), 0, 0)
        }
        lIn.addView(logTv)
        col.addView(lc)
    }

    fun render(s: BudsState) {
        val accent = GlassTheme.accentFor(s.ancMode)
        lastAccent = accent
        dualSw.setAccent(accent); dualSw.setChecked(s.dualConnectionOn)
        findPhoneSw.setAccent(accent); findPhoneSw.setChecked(s.findPhoneOn)
        testRingBtn.text = if (PhoneRinger.isRinging()) "Stop Ring" else "Test Phone Ring"

        devicesBox.removeAllViews()
        if (s.multipointDevices.isEmpty()) {
            devicesBox.addView(GlassTheme.makeText(ctx, "No linked devices reported yet", 12.5f, GlassTheme.TEXT_TERTIARY))
        } else {
            s.multipointDevices.forEachIndexed { idx, dev ->
                val row = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, GlassTheme.dpx(ctx, 8f), 0, GlassTheme.dpx(ctx, 8f))
                }
                val info = LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = GlassTheme.dpx(ctx, 8f) }
                }
                val nameLine = dev.name + if (dev.isThisDevice) "  ·  This phone" else ""
                info.addView(GlassTheme.makeText(ctx, nameLine, 14f, GlassTheme.TEXT_PRIMARY, medium = true))
                val stText = when (dev.state) {
                    2 -> "Connected"
                    1 -> "Standby"
                    else -> "Disconnected"
                }
                info.addView(GlassTheme.makeText(ctx, "${dev.mac} · $stText", 11.5f,
                    if (dev.isConnected) GlassTheme.GOOD else GlassTheme.TEXT_TERTIARY))
                row.addView(info)
                if (!dev.isThisDevice) {
                    val actLabel = if (dev.isConnected) "Disconnect" else "Connect"
                    row.addView(UiHelpers.glassPillButton(ctx, actLabel, accent, filled = !dev.isConnected) {
                        onDeviceConnectToggle(dev, !dev.isConnected)
                    }.apply {
                        textSize = 11.5f
                        setPadding(GlassTheme.dpx(ctx, 11f), GlassTheme.dpx(ctx, 6f), GlassTheme.dpx(ctx, 11f), GlassTheme.dpx(ctx, 6f))
                    })
                } else {
                    row.addView(UiHelpers.badge(ctx, "ACTIVE", GlassTheme.GOOD))
                }
                devicesBox.addView(row)
                if (idx < s.multipointDevices.lastIndex) devicesBox.addView(UiHelpers.divider(ctx))
            }
        }

        totalConnTv.text = UsageStore.formatDuration(s.localConnectedSec)
        totalAudioTv.text = UsageStore.formatDuration(s.localAudioSec)
        totalAudioTv.setTextColor(accent)
        todayTv.text = "Today: ${UsageStore.formatDuration(s.todayConnectedSec)} connected · ${UsageStore.formatDuration(s.todayAudioSec)} audio"
        chartView.update(s.dailyHistory, accent)
        hwCounterTv.text = "Buds total: L ${UsageStore.formatDuration(s.hwUseLeft * 60)} · R ${UsageStore.formatDuration(s.hwUseRight * 60)}"
        logToggleBtn.text = if (showLogs) "Hide Live Protocol Log" else "Show Live Protocol Log"
        logToggleBtn.background = UiHelpers.pillDrawable(ctx, accent, filled = showLogs)

        val histStr = if (s.linkedHistory.isNotEmpty()) {
            s.linkedHistory.joinToString(", ") { "${it.name} (${it.times}×)" }
        } else "—"
        fwBadge.text = "FW ${s.firmware}"
        diagTv.text = buildString {
            append("Model: ${s.deviceName}\n")
            append("MAC: ${s.deviceAddress}  ·  Region: ${s.region}\n")
            append("RSSI: L ${s.rssiLeft ?: "—"} dBm / R ${s.rssiRight ?: "—"} dBm\n")
            append("Link history: $histStr")
        }
        logTv.text = s.logs.takeLast(25).joinToString("\n").ifEmpty { "No logs yet" }
    }
}

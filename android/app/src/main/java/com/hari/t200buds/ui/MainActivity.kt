package com.hari.t200buds.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.view.Gravity
import android.view.View
import android.view.WindowInsetsController
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Toast
import com.hari.t200buds.bluetooth.BudsService
import com.hari.t200buds.bluetooth.MacroRunner
import com.hari.t200buds.protocol.BudsState
import com.hari.t200buds.protocol.ConnectionState
import com.hari.t200buds.ui.glass.AuroraBackgroundView
import com.hari.t200buds.ui.glass.GlassCardView
import com.hari.t200buds.ui.glass.GlassSegmentedBar
import com.hari.t200buds.ui.glass.GlassSheet
import com.hari.t200buds.ui.screens.ControlsScreen
import com.hari.t200buds.ui.screens.DevicesScreen
import com.hari.t200buds.ui.screens.HomeScreen
import com.hari.t200buds.ui.screens.SoundScreen
import com.hari.t200buds.ui.theme.GlassTheme

class MainActivity : Activity() {
    private var service: BudsService? = null
    private var bound = false
    private var activeTab = 0

    private lateinit var aurora: AuroraBackgroundView
    private lateinit var pageContainer: FrameLayout
    private lateinit var navBar: GlassSegmentedBar
    private lateinit var homeScreen: HomeScreen
    private lateinit var soundScreen: SoundScreen
    private lateinit var controlsScreen: ControlsScreen
    private lateinit var devicesScreen: DevicesScreen
    private lateinit var pages: List<View>
    private lateinit var macroRunner: MacroRunner

    private val stateListener: (BudsState) -> Unit = { s ->
        renderAll(s)
    }

    private val conn = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            val svc = (binder as BudsService.LocalBinder).service
            service = svc
            bound = true
            svc.addListener(stateListener)
            if (hasBtPermission() && svc.state.connectionState == ConnectionState.DISCONNECTED) {
                svc.connect()
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            service?.removeListener(stateListener)
            service = null
            bound = false
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        macroRunner = MacroRunner(this)

        val root = FrameLayout(this).apply {
            setBackgroundColor(GlassTheme.BG_DEEP)
        }
        aurora = AuroraBackgroundView(this)
        root.addView(aurora, FrameLayout.LayoutParams(-1, -1))

        pageContainer = FrameLayout(this)
        root.addView(pageContainer, FrameLayout.LayoutParams(-1, -1))

        homeScreen = HomeScreen(
            ctx = this,
            onConnectTap = { onConnectOrManage() },
            onRefreshTap = { service?.refreshAll() },
            onAncSelected = { mode -> service?.setAncMode(mode) },
            onSwitchToggle = { id, on -> service?.setFeatureSwitch(id, on) },
            onVolumeEnhToggle = { on -> service?.setVolumeEnhancer(on) },
            onOpenUsage = { switchTab(3) }
        )
        soundScreen = SoundScreen(
            ctx = this,
            onSelectBuiltInEq = { id -> service?.setBuiltInEq(id) },
            onSaveCustomEq = { p, isNew -> service?.saveCustomEq(p, isNew) },
            onDeleteCustomEq = { p -> service?.deleteCustomEq(p) },
            onSwitchToggle = { id, on -> service?.setFeatureSwitch(id, on) },
            onVolumeEnhToggle = { on -> service?.setVolumeEnhancer(on) },
            onDynamicBandChange = { band, v -> service?.setDynamicBand(band, v) }
        )
        controlsScreen = ControlsScreen(
            ctx = this,
            macroRunner = macroRunner,
            onSetGesture = { side, act, fn -> service?.setGesture(side, act, fn) },
            onSetCycleMask = { mask -> service?.setAncCycleMask(mask) }
        )
        devicesScreen = DevicesScreen(
            ctx = this,
            onSwitchToggle = { id, on -> service?.setFeatureSwitch(id, on) },
            onDeviceConnectToggle = { dev, c -> service?.setMultipointDeviceConnected(dev, c) },
            onFindBuds = { on -> service?.setFindBuds(on) },
            onResetUsage = { service?.resetLocalUsage() },
            onPickBtDevice = { showDevicePicker() }
        )

        pages = listOf(homeScreen.root, soundScreen.root, controlsScreen.root, devicesScreen.root)
        pages.forEachIndexed { idx, v ->
            v.visibility = if (idx == 0) View.VISIBLE else View.GONE
            pageContainer.addView(v, FrameLayout.LayoutParams(-1, -1))
        }

        // Soft bottom fade scrim so scrolled text melts cleanly behind the floating glass dock
        val scrim = View(this).apply {
            background = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.TRANSPARENT, Color.argb(215, 8, 9, 11), Color.argb(255, 8, 9, 11))
            )
            isClickable = false
            isFocusable = false
        }
        root.addView(scrim, FrameLayout.LayoutParams(-1, GlassTheme.dpx(this, 102f), Gravity.BOTTOM))

        // Single-border matte studio bottom navigation dock
        val navDockWrap = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).apply {
                setMargins(
                    GlassTheme.dpx(this@MainActivity, 16f), 0,
                    GlassTheme.dpx(this@MainActivity, 16f), GlassTheme.dpx(this@MainActivity, 16f)
                )
            }
        }
        val navGlass = GlassCardView(this, cornerDp = 16f, baseAlpha = 248)
        navBar = GlassSegmentedBar(this, listOf("Home", "Sound", "Controls", "Devices"), compact = true, showTrack = false).apply {
            onSelected = { idx -> switchTab(idx) }
        }
        navGlass.addView(navBar, FrameLayout.LayoutParams(-1, -2))
        navDockWrap.addView(navGlass, FrameLayout.LayoutParams(-1, -2))
        root.addView(navDockWrap)

        root.setOnApplyWindowInsetsListener { _, insets ->
            val top = insets.systemWindowInsetTop
            val bottom = insets.systemWindowInsetBottom
            pageContainer.setPadding(0, top, 0, bottom)
            (scrim.layoutParams as FrameLayout.LayoutParams).height =
                bottom + GlassTheme.dpx(this, 96f)
            scrim.requestLayout()
            (navDockWrap.layoutParams as FrameLayout.LayoutParams).bottomMargin =
                bottom + GlassTheme.dpx(this, 14f)
            navDockWrap.requestLayout()
            insets
        }

        setContentView(root)
        enableEdgeToEdge()
        ensurePermissionsAndStart()
    }

    override fun onStart() {
        super.onStart()
        val intent = Intent(this, BudsService::class.java)
        bindService(intent, conn, Context.BIND_AUTO_CREATE)
    }

    override fun onStop() {
        if (bound) {
            service?.removeListener(stateListener)
            unbindService(conn)
            bound = false
        }
        super.onStop()
    }

    private fun switchTab(idx: Int) {
        if (idx == activeTab) return
        val outView = pages[activeTab]
        val inView = pages[idx]
        activeTab = idx
        navBar.setSelectedIndex(idx, animate = true)
        inView.alpha = 0f
        inView.translationY = GlassTheme.dp(this, 14f)
        inView.visibility = View.VISIBLE
        inView.animate().alpha(1f).translationY(0f).setDuration(220).start()
        outView.animate().alpha(0f).setDuration(140).withEndAction {
            outView.visibility = View.GONE
            outView.alpha = 1f
        }.start()
    }

    private fun renderAll(s: BudsState) {
        val accent = GlassTheme.accentFor(s.ancMode)
        aurora.setAncMode(s.ancMode)
        navBar.setAccent(accent)
        homeScreen.render(s)
        soundScreen.render(s)
        controlsScreen.render(s)
        devicesScreen.render(s)
    }

    private fun onConnectOrManage() {
        val svc = service ?: return
        when (svc.state.connectionState) {
            ConnectionState.CONNECTED -> svc.disconnect()
            ConnectionState.CONNECTING, ConnectionState.RECONNECTING -> svc.disconnect()
            ConnectionState.DISCONNECTED -> {
                if (!hasBtPermission()) {
                    ensurePermissionsAndStart()
                } else if (svc.state.lastConnectFailed) {
                    showDevicePicker()
                } else {
                    svc.connect()
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun showDevicePicker() {
        val svc = service ?: return
        if (!hasBtPermission()) {
            ensurePermissionsAndStart()
            return
        }
        val devs = svc.listPairedDevices()
        if (devs.isEmpty()) {
            Toast.makeText(this, "No paired Bluetooth devices found", Toast.LENGTH_SHORT).show()
            return
        }
        GlassSheet.showOptions(
            ctx = this,
            title = "Select Earbuds",
            subtitle = "Choose a paired Bluetooth device",
            accent = GlassTheme.accentFor(svc.state.ancMode),
            options = devs.map { dev ->
                GlassSheet.Option(
                    label = dev.name ?: "Unknown device",
                    subtitle = dev.address,
                    selected = dev.address.equals(svc.state.deviceAddress, ignoreCase = true)
                )
            }
        ) { which ->
            svc.connect(devs[which].address)
        }
    }

    private fun hasBtPermission(): Boolean =
        if (Build.VERSION.SDK_INT >= 31) {
            checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else true

    private fun ensurePermissionsAndStart() {
        val need = ArrayList<String>()
        if (Build.VERSION.SDK_INT >= 31 && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            need.add(Manifest.permission.BLUETOOTH_CONNECT)
        }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            need.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (need.isNotEmpty()) {
            requestPermissions(need.toTypedArray(), 1001)
            return
        }
        startForegroundService(Intent(this, BudsService::class.java))
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 1001 && hasBtPermission()) {
            startForegroundService(Intent(this, BudsService::class.java))
            service?.connect()
        }
    }

    @Suppress("DEPRECATION")
    private fun enableEdgeToEdge() {
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false)
            window.decorView.post {
                runCatching {
                    window.insetsController?.setSystemBarsAppearance(
                        0,
                        WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                            WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
                    )
                }
            }
        } else {
            window.decorView.systemUiVisibility =
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                    View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        }
    }
}

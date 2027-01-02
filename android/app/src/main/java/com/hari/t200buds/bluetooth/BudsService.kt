package com.hari.t200buds.bluetooth

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.os.Binder
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import com.hari.t200buds.R
import com.hari.t200buds.protocol.AncMode
import com.hari.t200buds.protocol.BatteryCell
import com.hari.t200buds.protocol.BudsState
import com.hari.t200buds.protocol.ConnectionState
import com.hari.t200buds.protocol.CustomEqPreset
import com.hari.t200buds.protocol.GestureEntry
import com.hari.t200buds.protocol.MultipointDevice
import com.hari.t200buds.protocol.T200Protocol
import com.hari.t200buds.ui.MainActivity
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class BudsService : Service() {
    inner class LocalBinder : Binder() {
        val service: BudsService get() = this@BudsService
    }

    private val binder = LocalBinder()
    private val main = Handler(Looper.getMainLooper())
    private val ioExec = Executors.newSingleThreadExecutor()
    private val writeExec = Executors.newSingleThreadExecutor()
    private val deframer = T200Protocol.Deframer()
    private val seqCounter = AtomicInteger(0x10)
    private val pending = ConcurrentHashMap<Long, CompletableFuture<T200Protocol.Frame>>()
    private val listeners = CopyOnWriteArraySet<(BudsState) -> Unit>()

    private lateinit var usageStore: UsageStore
    lateinit var macroRunner: MacroRunner
        private set

    private var socket: BluetoothSocket? = null
    private var outStream: OutputStream? = null
    private var inStream: InputStream? = null
    private var readerThread: Thread? = null
    private var connectingSocket: BluetoothSocket? = null
    private var connectTimeoutRunnable: Runnable? = null
    private var reconnectRunnable: Runnable? = null
    private val connectAttempt = AtomicInteger(0)
    private var reconnectCount = 0
    @Volatile private var userDisconnected = false

    @Volatile
    var state = BudsState()
        private set

    private val pollRunnable = object : Runnable {
        override fun run() {
            if (state.connectionState == ConnectionState.CONNECTED) {
                val am = getSystemService(AudioManager::class.java)
                val playing = runCatching { am.isMusicActive }.getOrDefault(false)
                usageStore.addTick(15L, playing)
                syncUsageToState()
                refreshLight()
            }
            main.postDelayed(this, 15_000L)
        }
    }

    private val connPrefs by lazy { getSharedPreferences("t200_conn", Context.MODE_PRIVATE) }
    private var lastGoodAddress: String? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        usageStore = UsageStore(this)
        macroRunner = MacroRunner(this)
        lastGoodAddress = connPrefs.getString("last_good_mac", null)
        lastGoodAddress?.let { saved ->
            state = state.copy(deviceAddress = saved)
        }
        syncUsageToState()
        startForegroundSafe("Ready to connect")
        main.postDelayed(pollRunnable, 15_000L)
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_DISCONNECT -> disconnect()
            ACTION_CONNECT -> {
                val addr = intent.getStringExtra(EXTRA_ADDRESS)
                connect(addr)
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        main.removeCallbacks(pollRunnable)
        cancelPendingTimers()
        closeSocket()
        ioExec.shutdownNow()
        writeExec.shutdownNow()
        instance = null
        super.onDestroy()
    }

    private fun cancelPendingTimers() {
        connectTimeoutRunnable?.let { main.removeCallbacks(it) }
        connectTimeoutRunnable = null
        reconnectRunnable?.let { main.removeCallbacks(it) }
        reconnectRunnable = null
    }

    fun addListener(listener: (BudsState) -> Unit) {
        listeners.add(listener)
        listener(state)
    }

    fun removeListener(listener: (BudsState) -> Unit) {
        listeners.remove(listener)
    }

    private fun emit(transform: (BudsState) -> BudsState) {
        val next = transform(state)
        state = next
        main.post {
            for (l in listeners) l(next)
            updateNotification(next)
        }
    }

    private fun log(msg: String) {
        val ts = android.text.format.DateFormat.format("HH:mm:ss", System.currentTimeMillis())
        val line = "[$ts] $msg"
        emit { s -> s.copy(logs = (s.logs + line).takeLast(120)) }
    }

    private fun syncUsageToState() {
        emit {
            it.copy(
                localConnectedSec = usageStore.totalConnectedSec(),
                localAudioSec = usageStore.totalAudioSec(),
                todayConnectedSec = usageStore.todayConnectedSec(),
                todayAudioSec = usageStore.todayAudioSec(),
                dailyHistory = usageStore.last7Days()
            )
        }
    }

    fun resetLocalUsage() {
        usageStore.reset()
        syncUsageToState()
        log("Local usage history reset")
    }

    @SuppressLint("MissingPermission")
    fun listPairedDevices(): List<BluetoothDevice> = runCatching {
        val adapter = BluetoothAdapter.getDefaultAdapter() ?: return emptyList()
        adapter.bondedDevices.sortedByDescending {
            it.name?.contains("T200", ignoreCase = true) == true ||
                it.name?.contains("realme", ignoreCase = true) == true
        }
    }.getOrDefault(emptyList())

    @SuppressLint("MissingPermission")
    fun connect(address: String? = null) {
        userDisconnected = false
        cancelPendingTimers()
        val attemptId = connectAttempt.incrementAndGet()

        val adapter = BluetoothAdapter.getDefaultAdapter()
        if (adapter == null || !adapter.isEnabled) {
            emit { it.copy(connectionState = ConnectionState.DISCONNECTED, statusMessage = "Turn on Bluetooth first") }
            return
        }
        val bonded = runCatching { adapter.bondedDevices }.getOrDefault(emptySet())
        val target = when {
            !address.isNullOrBlank() -> bonded.firstOrNull { it.address.equals(address, ignoreCase = true) }
            !lastGoodAddress.isNullOrBlank() -> bonded.firstOrNull { it.address.equals(lastGoodAddress, ignoreCase = true) }
                ?: bonded.firstOrNull { it.name?.contains("T200", ignoreCase = true) == true }
                ?: bonded.firstOrNull { it.name?.contains("realme", ignoreCase = true) == true }
            else -> bonded.firstOrNull { it.name?.contains("T200", ignoreCase = true) == true }
                ?: bonded.firstOrNull { it.name?.contains("realme", ignoreCase = true) == true }
        }
        if (target == null) {
            emit {
                it.copy(
                    connectionState = ConnectionState.DISCONNECTED,
                    lastConnectFailed = true,
                    statusMessage = "Pair Realme Buds T200 in Bluetooth settings"
                )
            }
            return
        }

        closeSocket()
        emit {
            it.copy(
                connectionState = ConnectionState.CONNECTING,
                deviceName = "Realme Buds T200",
                deviceAddress = target.address,
                lastConnectFailed = false,
                statusMessage = "Connecting…"
            )
        }
        log("Connecting to ${target.name} (${target.address})...")

        // Hard 7-second timeout so Android 11 RFCOMM connect() can NEVER stay stuck forever!
        val timeout = Runnable {
            if (connectAttempt.get() == attemptId &&
                (state.connectionState == ConnectionState.CONNECTING || state.connectionState == ConnectionState.RECONNECTING)
            ) {
                connectAttempt.incrementAndGet()
                runCatching { connectingSocket?.close() }
                connectingSocket = null
                emit {
                    it.copy(
                        connectionState = ConnectionState.DISCONNECTED,
                        lastConnectFailed = true,
                        statusMessage = "Connection timed out"
                    )
                }
                log("Connect attempt timed out after 7s")
            }
        }
        connectTimeoutRunnable = timeout
        main.postDelayed(timeout, 7_000L)

        // Dedicated short-lived thread so a stalled socket never wedges ioExec
        Thread({
            runCatching { adapter.cancelDiscovery() }
            val candidates = listOf(
                { target.createRfcommSocketToServiceRecord(UUID.fromString(T200Protocol.VENDOR_UUID)) },
                { target.createRfcommSocketToServiceRecord(UUID.fromString(T200Protocol.SPP_UUID)) },
                { target.createInsecureRfcommSocketToServiceRecord(UUID.fromString(T200Protocol.VENDOR_UUID)) }
            )
            var connectedSock: BluetoothSocket? = null
            var lastErr: Exception? = null
            for ((idx, factory) in candidates.withIndex()) {
                if (connectAttempt.get() != attemptId || userDisconnected) return@Thread
                try {
                    val s = factory()
                    connectingSocket = s
                    s.connect()
                    if (connectAttempt.get() != attemptId || userDisconnected) {
                        runCatching { s.close() }
                        return@Thread
                    }
                    connectedSock = s
                    log("Connected via ${when (idx) { 0 -> "Vendor Ch6"; 1 -> "SPP Ch1"; else -> "Insecure Ch6" }}")
                    break
                } catch (e: Exception) {
                    lastErr = e
                    runCatching { connectingSocket?.close() }
                    connectingSocket = null
                    log("Try #${idx + 1} failed: ${e.message}")
                }
            }
            if (connectAttempt.get() != attemptId || userDisconnected) {
                runCatching { connectedSock?.close() }
                return@Thread
            }
            main.post {
                connectTimeoutRunnable?.let { main.removeCallbacks(it) }
                connectTimeoutRunnable = null
            }
            connectingSocket = null
            if (connectedSock == null) {
                emit {
                    it.copy(
                        connectionState = ConnectionState.DISCONNECTED,
                        lastConnectFailed = true,
                        statusMessage = "Could not connect"
                    )
                }
                return@Thread
            }

            reconnectCount = 0
            lastGoodAddress = target.address
            connPrefs.edit().putString("last_good_mac", target.address).apply()
            socket = connectedSock
            inStream = connectedSock.inputStream
            outStream = connectedSock.outputStream
            deframer.reset()
            emit {
                it.copy(
                    connectionState = ConnectionState.CONNECTED,
                    lastConnectFailed = false,
                    statusMessage = "Connected",
                    activeCodec = detectPhoneCodec()
                )
            }
            startReaderLoop(connectedSock)
            initializeDevice()
        }, "T200-Connect-$attemptId").apply { isDaemon = true; start() }
    }

    fun disconnect() {
        userDisconnected = true
        connectAttempt.incrementAndGet()
        reconnectCount = 0
        cancelPendingTimers()
        closeSocket()
        emit { it.copy(connectionState = ConnectionState.DISCONNECTED, statusMessage = "Disconnected") }
        log("Disconnected by user")
    }

    private fun closeSocket() {
        pending.values.forEach { it.cancel(true) }
        pending.clear()
        runCatching { connectingSocket?.close() }
        connectingSocket = null
        runCatching { inStream?.close() }
        runCatching { outStream?.close() }
        runCatching { socket?.close() }
        inStream = null
        outStream = null
        socket = null
        readerThread?.interrupt()
        readerThread = null
    }

    private fun startReaderLoop(sock: BluetoothSocket) {
        val t = Thread({
            val buf = ByteArray(1024)
            try {
                while (!Thread.currentThread().isInterrupted && sock.isConnected) {
                    val n = sock.inputStream.read(buf)
                    if (n < 0) break
                    if (n == 0) continue
                    val chunk = buf.copyOf(n)
                    val frames = deframer.feed(chunk)
                    for (f in frames) handleFrame(f)
                }
            } catch (e: IOException) {
                if (!userDisconnected) {
                    log("Link dropped: ${e.message}")
                    scheduleReconnect("Reconnecting...")
                }
            } finally {
                if (!userDisconnected && socket === sock) {
                    scheduleReconnect("Link closed, reconnecting...")
                }
            }
        }, "T200-Reader")
        t.isDaemon = true
        readerThread = t
        t.start()
    }

    private fun scheduleReconnect(reason: String) {
        if (userDisconnected) return
        closeSocket()
        if (reconnectCount >= 3) {
            reconnectCount = 0
            emit { it.copy(connectionState = ConnectionState.DISCONNECTED, statusMessage = "Disconnected") }
            log("Stopped auto-reconnect after 3 tries")
            return
        }
        reconnectCount++
        emit { it.copy(connectionState = ConnectionState.RECONNECTING, statusMessage = reason) }
        reconnectRunnable?.let { main.removeCallbacks(it) }
        val r = Runnable {
            if (!userDisconnected && state.connectionState == ConnectionState.RECONNECTING) {
                connect(state.deviceAddress)
            }
        }
        reconnectRunnable = r
        main.postDelayed(r, 3500L)
    }

    private fun handleFrame(f: T200Protocol.Frame) {
        // Buds-initiated requests
        if (f.flag == T200Protocol.FLAG_PUSH || (!f.isResponse && f.cmd >= 0x0500)) {
            when (f.cmd) {
                T200Protocol.CMD_TIME_REQ -> {
                    val reply = T200Protocol.encode(
                        0x8500, f.seq, T200Protocol.buildTimeReply(System.currentTimeMillis() / 1000L)
                    )
                    writeExec.execute { runCatching { outStream?.write(reply); outStream?.flush() } }
                    return
                }
                T200Protocol.CMD_FIND_PHONE_REQ -> {
                    val sub = if (f.payload.isNotEmpty()) f.payload[0].toInt() and 0xFF else -1
                    log("Find Phone request 0x0502 sub=0x%02X".format(sub))
                    when (sub) {
                        0x05 -> {
                            PhoneRinger.ring(this)
                            emit { it.copy(statusMessage = "Find My Phone ringing!") }
                        }
                        0x06 -> {
                            PhoneRinger.stop(this)
                            emit { it.copy(statusMessage = "Find My Phone stopped") }
                        }
                    }
                    return
                }
                T200Protocol.CMD_NOTIFY_PUSH -> {
                    handlePushPayload(f.payload)
                    return
                }
                T200Protocol.CMD_FEATURE_PUSH -> {
                    val map = T200Protocol.parseFeatures(f.payload, hasStatusByte = false)
                    applyFeatureMap(map)
                    return
                }
                T200Protocol.CMD_EQ_PUSH -> {
                    if (f.payload.isNotEmpty()) {
                        emit { it.copy(eqCurrentId = f.payload[0].toInt() and 0xFF) }
                    }
                    return
                }
                T200Protocol.CMD_CUSTOM_EQ_PUSH -> {
                    val list = T200Protocol.parseCustomEqs(f.payload, hasStatusByte = false)
                    if (list.isNotEmpty()) emit { it.copy(customEqs = list) }
                    return
                }
                T200Protocol.CMD_BASS_BAND_PUSH -> {
                    if (f.payload.size >= 4) {
                        val level = f.payload[2].toInt()
                        val band = f.payload[3].toInt() and 0xFF
                        emit {
                            when (band) {
                                1 -> it.copy(dynamicLow = level)
                                2 -> it.copy(dynamicMid = level)
                                3 -> it.copy(dynamicHigh = level)
                                else -> it
                            }
                        }
                    }
                    return
                }
            }
        }

        // Response matching by baseCmd + seq (fallback baseCmd only)
        if (f.isResponse) {
            val exactKey = ((f.baseCmd.toLong() shl 8) or f.seq.toLong())
            val exact = pending.remove(exactKey)
            if (exact != null) {
                exact.complete(f)
                return
            }
            val anyEntry = pending.entries.firstOrNull { (it.key ushr 8) == f.baseCmd.toLong() }
            if (anyEntry != null && pending.remove(anyEntry.key, anyEntry.value)) {
                anyEntry.value.complete(f)
            }
        }
    }

    private fun handlePushPayload(payload: ByteArray) {
        if (payload.isEmpty()) return
        when (payload[0].toInt() and 0xFF) {
            0x01 -> applyBattery(T200Protocol.parseBattery(payload, offset = 1))
            0x03 -> {
                val anc = T200Protocol.parseAnc(payload, hasStatusByte = false) ?: return
                if (anc.first == 1) emit { it.copy(ancRaw = anc.second) }
                else if (anc.first == 2) emit { it.copy(ancCycleMask = anc.second) }
            }
            0x05 -> if (payload.size >= 2) {
                emit { it.copy(gameModeOn = (payload[1].toInt() and 0xFF) == 1) }
            }
            0x06 -> {
                val devs = T200Protocol.parseMultipointDevices(payload, hasStatusByte = false)
                emit { it.copy(multipointDevices = devs) }
            }
            0xF1 -> {
                if (payload.size >= 5) {
                    val side = payload[1].toInt() and 0xFF
                    val btn = payload[2].toInt() and 0xFF
                    val act = payload[3].toInt() and 0xFF
                    val fn = payload[4].toInt() and 0xFF
                    val label = "F1 ${if (side == 1) "L" else "R"} btn=$btn act=$act fn=0x%02X".format(fn)
                    log(label)
                    val ran = macroRunner.handleF1(side, act)
                    emit { it.copy(lastF1Event = if (ran != null) "$label → $ran" else label) }
                }
            }
            0xF2 -> {
                val hist = T200Protocol.parseLinkedHistory(payload)
                if (hist.isNotEmpty()) emit { it.copy(linkedHistory = hist) }
            }
        }
    }

    private fun sendCmd(cmd: Int, payload: ByteArray = ByteArray(0), timeoutMs: Long = 3200L): T200Protocol.Frame? {
        val stream = outStream ?: return null
        val seq = seqCounter.getAndIncrement() and 0xFF
        val key = (cmd.toLong() shl 8) or seq.toLong()
        val future = CompletableFuture<T200Protocol.Frame>()
        pending[key] = future
        val bytes = T200Protocol.encode(cmd, seq, payload)
        return try {
            synchronized(stream) {
                stream.write(bytes)
                stream.flush()
            }
            future.get(timeoutMs, TimeUnit.MILLISECONDS)
        } catch (e: Exception) {
            pending.remove(key)
            null
        }
    }

    private fun initializeDevice() {
        writeExec.execute {
            sendCmd(T200Protocol.CMD_NOTIFY_SUB_MULTI, T200Protocol.buildSubscribeAll())
            refreshAllInternal()
        }
    }

    fun refreshAll() {
        emit { it.copy(isRefreshing = true) }
        val startedAt = System.currentTimeMillis()
        writeExec.execute {
            try {
                if (state.connectionState == ConnectionState.CONNECTED) {
                    refreshAllInternal()
                }
            } finally {
                val elapsed = System.currentTimeMillis() - startedAt
                val remain = (650L - elapsed).coerceAtLeast(0L)
                main.postDelayed({ emit { it.copy(isRefreshing = false) } }, remain)
            }
        }
    }

    private fun refreshLight() {
        if (state.connectionState != ConnectionState.CONNECTED) return
        writeExec.execute {
            sendCmd(T200Protocol.CMD_BATTERY)?.let { applyBattery(T200Protocol.parseBattery(it.payload)) }
            sendCmd(T200Protocol.CMD_ANC_GET, T200Protocol.buildAncQuery())?.let { f ->
                T200Protocol.parseAnc(f.payload)?.let { if (it.first == 1) emit { s -> s.copy(ancRaw = it.second) } }
            }
            sendCmd(T200Protocol.CMD_USE_TIME_GET)?.let { f ->
                T200Protocol.parseUseTime(f.payload)?.let { (l, r, c) ->
                    emit { s -> s.copy(hwUseLeft = l, hwUseRight = r, hwUseCase = c) }
                }
            }
            sendCmd(T200Protocol.CMD_DIAG_GET, byteArrayOf(12, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12))?.let { f ->
                val (l, r) = T200Protocol.parseRssi(f.payload)
                if (l != null || r != null) emit { s -> s.copy(rssiLeft = l, rssiRight = r) }
            }
        }
    }

    private fun refreshAllInternal() {
        sendCmd(T200Protocol.CMD_PRODUCT_ID)?.let { f ->
            emit { it.copy(productId = T200Protocol.parseProductId(f.payload)) }
        }
        sendCmd(T200Protocol.CMD_FIRMWARE)?.let { f ->
            emit { it.copy(firmware = T200Protocol.parseFirmware(f.payload)) }
        }
        sendCmd(T200Protocol.CMD_REGION_GET)?.let { f ->
            if (f.payload.size >= 2 && f.payload[0].toInt() == 0) {
                emit { it.copy(region = f.payload[1].toInt() and 0xFF) }
            }
        }
        sendCmd(T200Protocol.CMD_BATTERY)?.let { applyBattery(T200Protocol.parseBattery(it.payload)) }
        sendCmd(T200Protocol.CMD_ANC_GET, T200Protocol.buildAncQuery())?.let { f ->
            T200Protocol.parseAnc(f.payload)?.let { if (it.first == 1) emit { s -> s.copy(ancRaw = it.second) } }
        }
        sendCmd(T200Protocol.CMD_ANC_GET, T200Protocol.buildCycleQuery())?.let { f ->
            T200Protocol.parseAnc(f.payload)?.let { if (it.first == 2) emit { s -> s.copy(ancCycleMask = it.second) } }
        }
        sendCmd(T200Protocol.CMD_FEATURES_GET, T200Protocol.buildFeaturesQuery())?.let { f ->
            applyFeatureMap(T200Protocol.parseFeatures(f.payload))
        }
        sendCmd(T200Protocol.CMD_EQ_GET)?.let { f ->
            if (f.payload.size >= 2 && f.payload[0].toInt() == 0) {
                emit { it.copy(eqCurrentId = f.payload[1].toInt() and 0xFF) }
            }
        }
        sendCmd(T200Protocol.CMD_CUSTOM_EQ_GET)?.let { f ->
            val list = T200Protocol.parseCustomEqs(f.payload)
            emit { it.copy(customEqs = list) }
        }
        sendCmd(T200Protocol.CMD_BASS_BANDS_GET)?.let { f ->
            val m = T200Protocol.parseBassBands(f.payload)
            emit {
                it.copy(
                    dynamicLow = m[1] ?: it.dynamicLow,
                    dynamicMid = m[2] ?: it.dynamicMid,
                    dynamicHigh = m[3] ?: it.dynamicHigh
                )
            }
        }
        sendCmd(T200Protocol.CMD_VOL_ENH_GET)?.let { f ->
            if (f.payload.size >= 2 && f.payload[0].toInt() == 0) {
                emit { it.copy(volumeEnhancerOn = (f.payload[1].toInt() and 0xFF) == 1) }
            }
        }
        sendCmd(T200Protocol.CMD_DEVICES_GET)?.let { f ->
            emit { it.copy(multipointDevices = T200Protocol.parseMultipointDevices(f.payload)) }
        }
        sendCmd(T200Protocol.CMD_GESTURES_GET)?.let { f ->
            val rows = T200Protocol.parseGestures(f.payload)
            if (rows.isNotEmpty()) emit { it.copy(gestures = rows) }
        }
        sendCmd(T200Protocol.CMD_USE_TIME_GET)?.let { f ->
            T200Protocol.parseUseTime(f.payload)?.let { (l, r, c) ->
                emit { it.copy(hwUseLeft = l, hwUseRight = r, hwUseCase = c) }
            }
        }
        sendCmd(T200Protocol.CMD_DIAG_GET, byteArrayOf(12, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12))?.let { f ->
            val (l, r) = T200Protocol.parseRssi(f.payload)
            emit { it.copy(rssiLeft = l, rssiRight = r) }
        }
        emit { it.copy(activeCodec = detectPhoneCodec()) }
        log("Full state synced (fw ${state.firmware})")
    }

    private fun applyBattery(cells: List<BatteryCell>) {
        if (cells.isEmpty()) return
        emit { s ->
            var l = s.batteryLeft
            var r = s.batteryRight
            var c = s.batteryCase
            for (cell in cells) {
                when (cell.part) {
                    1 -> l = cell
                    2 -> r = cell
                    3 -> if (cell.percent > 0 || c == null) c = cell
                }
            }
            s.copy(batteryLeft = l, batteryRight = r, batteryCase = c)
        }
    }

    private fun applyFeatureMap(map: Map<Int, Boolean>) {
        if (map.isEmpty()) return
        emit { s ->
            s.copy(
                gameModeOn = map[T200Protocol.FEAT_GAME_MODE] ?: s.gameModeOn,
                vocalEnhanceOn = map[T200Protocol.FEAT_VOCAL_ENHANCE] ?: s.vocalEnhanceOn,
                dualConnectionOn = map[T200Protocol.FEAT_DUAL_CONN] ?: s.dualConnectionOn,
                hiDefOn = map[T200Protocol.FEAT_HI_DEF] ?: s.hiDefOn,
                spatialAudioOn = map[T200Protocol.FEAT_SPATIAL] ?: s.spatialAudioOn,
                dynamicAudioOn = map[T200Protocol.FEAT_DYNAMIC_AUDIO] ?: s.dynamicAudioOn,
                findPhoneOn = map[T200Protocol.FEAT_FIND_PHONE] ?: s.findPhoneOn
            )
        }
    }

    // --- Public controls ---
    fun setAncMode(modeByte: Int) {
        writeExec.execute {
            val ack = sendCmd(T200Protocol.CMD_ANC_SET, T200Protocol.buildAncMode(modeByte))
            val status = ack?.payload?.firstOrNull()?.toInt()?.and(0xFF) ?: -1
            if (status == 0) {
                emit { it.copy(ancRaw = modeByte, statusMessage = "Noise control updated") }
                sendCmd(T200Protocol.CMD_ANC_GET, T200Protocol.buildAncQuery())?.let { f ->
                    T200Protocol.parseAnc(f.payload)?.let { if (it.first == 1) emit { s -> s.copy(ancRaw = it.second) } }
                }
                log("ANC -> 0x%02X OK".format(modeByte))
            } else {
                val msg = if (status == 1) "Put both buds out of case to switch ANC" else "ANC switch failed ($status)"
                emit { it.copy(statusMessage = msg) }
                log(msg)
            }
        }
    }

    fun setAncCycleMask(mask: Int) {
        writeExec.execute {
            val ack = sendCmd(T200Protocol.CMD_ANC_SET, T200Protocol.buildAncCycle(mask))
            if (ack?.payload?.firstOrNull()?.toInt() == 0) {
                sendCmd(T200Protocol.CMD_ANC_GET, T200Protocol.buildCycleQuery())?.let { f ->
                    T200Protocol.parseAnc(f.payload)?.let {
                        if (it.first == 2) emit { s -> s.copy(ancCycleMask = it.second, statusMessage = "Hold cycle saved") }
                    }
                }
                log("Hold cycle mask -> 0x%02X OK".format(mask))
            } else {
                emit { it.copy(statusMessage = "Hold cycle update failed") }
            }
        }
    }

    fun setBuiltInEq(id: Int) {
        writeExec.execute {
            val ack = sendCmd(T200Protocol.CMD_EQ_SET, T200Protocol.buildEqPreset(id))
            if (ack?.payload?.firstOrNull()?.toInt() == 0) {
                sendCmd(T200Protocol.CMD_EQ_GET)?.let { f ->
                    if (f.payload.size >= 2 && f.payload[0].toInt() == 0) {
                        val cur = f.payload[1].toInt() and 0xFF
                        emit { s -> s.copy(eqCurrentId = cur, customEqs = s.customEqs.map { it.copy(selected = it.id == cur) }) }
                    }
                }
                log("EQ preset -> 0x%02X OK".format(id))
            }
        }
    }

    fun saveCustomEq(preset: CustomEqPreset, createNew: Boolean = false) {
        writeExec.execute {
            val action = if (createNew) 1 else 2
            val ack = sendCmd(T200Protocol.CMD_CUSTOM_EQ_SET, T200Protocol.buildCustomEqWrite(action, preset))
            val status = ack?.payload?.firstOrNull()?.toInt()?.and(0xFF) ?: -1
            if (status == 0) {
                val listFrame = sendCmd(T200Protocol.CMD_CUSTOM_EQ_GET)
                val list = listFrame?.let { T200Protocol.parseCustomEqs(it.payload) } ?: state.customEqs
                val curFrame = sendCmd(T200Protocol.CMD_EQ_GET)
                val cur = if (curFrame != null && curFrame.payload.size >= 2 && curFrame.payload[0].toInt() == 0) {
                    curFrame.payload[1].toInt() and 0xFF
                } else state.eqCurrentId
                emit { it.copy(customEqs = list, eqCurrentId = cur, statusMessage = "Custom EQ saved") }
                log("Custom EQ ${if (createNew) "created" else "saved"}: ${preset.name}")
            } else {
                emit { it.copy(statusMessage = "Custom EQ save rejected ($status)") }
            }
        }
    }

    fun deleteCustomEq(preset: CustomEqPreset) {
        writeExec.execute {
            val ack = sendCmd(T200Protocol.CMD_CUSTOM_EQ_SET, T200Protocol.buildCustomEqWrite(3, preset))
            if (ack?.payload?.firstOrNull()?.toInt() == 0) {
                val list = sendCmd(T200Protocol.CMD_CUSTOM_EQ_GET)?.let { T200Protocol.parseCustomEqs(it.payload) } ?: emptyList()
                val cur = sendCmd(T200Protocol.CMD_EQ_GET)?.let {
                    if (it.payload.size >= 2 && it.payload[0].toInt() == 0) it.payload[1].toInt() and 0xFF else 0
                } ?: 0
                emit { it.copy(customEqs = list, eqCurrentId = cur, statusMessage = "Deleted ${preset.name}") }
                log("Deleted custom EQ: ${preset.name}")
            }
        }
    }

    fun setDynamicBand(band: Int, level: Int) {
        writeExec.execute {
            val ack = sendCmd(T200Protocol.CMD_BASS_BAND_SET, T200Protocol.buildBassBand(band, level))
            if (ack?.payload?.firstOrNull()?.toInt() == 0) {
                emit {
                    when (band) {
                        1 -> it.copy(dynamicLow = level)
                        2 -> it.copy(dynamicMid = level)
                        3 -> it.copy(dynamicHigh = level)
                        else -> it
                    }
                }
                log("Dynamic band $band -> $level")
            }
        }
    }

    fun setVolumeEnhancer(on: Boolean) {
        writeExec.execute {
            val ack = sendCmd(T200Protocol.CMD_VOL_ENH_SET, T200Protocol.buildVolumeEnhancer(on))
            if (ack?.payload?.firstOrNull()?.toInt() == 0) {
                sendCmd(T200Protocol.CMD_VOL_ENH_GET)?.let { f ->
                    if (f.payload.size >= 2 && f.payload[0].toInt() == 0) {
                        emit { it.copy(volumeEnhancerOn = (f.payload[1].toInt() and 0xFF) == 1) }
                    }
                }
                log("Volume enhancer -> $on")
            }
        }
    }

    fun setFeatureSwitch(id: Int, on: Boolean) {
        writeExec.execute {
            val ack = sendCmd(T200Protocol.CMD_FEATURE_SET, T200Protocol.buildFeatureSet(id, on))
            val status = ack?.payload?.firstOrNull()?.toInt()?.and(0xFF) ?: -1
            if (id == T200Protocol.FEAT_HI_DEF && on) {
                // Verified T200 quirk: Hi-Def resets RFCOMM to renegotiate codec!
                emit { it.copy(hiDefOn = true, statusMessage = "Switching codec — reconnecting…") }
                log("Hi-Def ON sent (expecting RFCOMM reset)")
                return@execute
            }
            if (status == 0) {
                sendCmd(T200Protocol.CMD_FEATURES_GET, T200Protocol.buildFeaturesQuery(intArrayOf(id)))?.let { f ->
                    applyFeatureMap(T200Protocol.parseFeatures(f.payload))
                }
                log("Switch 0x%02X -> $on OK".format(id))
            } else {
                emit { it.copy(statusMessage = "Setting rejected ($status)") }
                log("Switch 0x%02X -> $on rejected ($status)".format(id))
            }
        }
    }

    fun setGesture(side: Int, action: Int, functionCode: Int) {
        writeExec.execute {
            // Note: ignore dirty trailing bytes in 0x8401 ACK; verify via 0x0108 readback!
            val ack = sendCmd(T200Protocol.CMD_GESTURES_SET, T200Protocol.buildGestureSet(side, action, functionCode))
            val ok = ack?.payload?.firstOrNull()?.toInt()?.and(0xFF) == 0
            val readback = sendCmd(T200Protocol.CMD_GESTURES_GET)?.let { T200Protocol.parseGestures(it.payload) }
            if (!readback.isNullOrEmpty()) {
                val matched = readback.any {
                    it.side == side && it.button == 1 && it.action == action && it.function == functionCode
                }
                emit {
                    it.copy(
                        gestures = readback,
                        statusMessage = if (ok && matched) "Gesture saved & verified" else "Check readback"
                    )
                }
                log("Gesture S$side A$action -> 0x%02X (${if (matched) "verified" else "mismatch"})".format(functionCode))
            }
        }
    }

    fun setMultipointDeviceConnected(device: MultipointDevice, connect: Boolean) {
        writeExec.execute {
            val ack = sendCmd(T200Protocol.CMD_DEVICE_ACTION, T200Protocol.buildDeviceAction(device.wireMac, connect))
            log("Device ${device.name} ${if (connect) "connect" else "disconnect"} ack=${ack?.payload?.firstOrNull()}")
            sendCmd(T200Protocol.CMD_DEVICES_GET)?.let { f ->
                emit { it.copy(multipointDevices = T200Protocol.parseMultipointDevices(f.payload)) }
            }
        }
    }

    fun setFindBuds(ring: Boolean) {
        writeExec.execute {
            val ack = sendCmd(T200Protocol.CMD_FIND_BUDS, T200Protocol.buildFindBuds(ring))
            val ok = ack?.payload?.firstOrNull()?.toInt() == 0
            emit {
                it.copy(
                    statusMessage = if (ok) {
                        if (ring) "Find My Buds ringing…" else "Find My Buds stopped"
                    } else "Find My Buds command failed"
                )
            }
            log("Find Buds -> $ring ok=$ok")
        }
    }

    private fun detectPhoneCodec(): String = runCatching {
        // Basic lightweight indicator without hidden API crashes
        val am = getSystemService(AudioManager::class.java)
        if (am.isBluetoothA2dpOn) "A2DP (AAC/SBC)" else "Idle"
    }.getOrDefault("—")

    // --- Foreground Notification ---
    private fun startForegroundSafe(text: String) {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Realme T200 Link", NotificationManager.IMPORTANCE_LOW).apply {
                setShowBadge(false)
            }
        )
        val n = buildNotification(text, "realme Buds T200")
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        } else {
            startForeground(NOTIF_ID, n)
        }
    }

    private fun updateNotification(s: BudsState) {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        val title = when (s.connectionState) {
            ConnectionState.CONNECTED -> {
                val l = s.batteryLeft?.percent?.let { "L $it%" } ?: "L —"
                val r = s.batteryRight?.percent?.let { "R $it%" } ?: "R —"
                "$l  ·  $r  ·  ${s.ancMode.shortLabel}"
            }
            ConnectionState.RECONNECTING -> "Reconnecting…"
            ConnectionState.CONNECTING -> "Connecting…"
            ConnectionState.DISCONNECTED -> "Disconnected"
        }
        nm.notify(NOTIF_ID, buildNotification(title, s.deviceName))
    }

    private fun buildNotification(text: String, title: String): Notification {
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val openApp = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), flags)
        val disc = PendingIntent.getBroadcast(
            this, 1, Intent(this, DisconnectReceiver::class.java).setAction(ACTION_DISCONNECT), flags
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_buds)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(openApp)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, "Disconnect", disc).build())
            .build()
    }

    class DisconnectReceiver : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == ACTION_DISCONNECT) {
                instance?.disconnect()
            }
        }
    }

    companion object {
        const val ACTION_CONNECT = "com.hari.t200buds.action.CONNECT"
        const val ACTION_DISCONNECT = "com.hari.t200buds.action.DISCONNECT"
        const val EXTRA_ADDRESS = "address"
        private const val CHANNEL_ID = "t200_service"
        private const val NOTIF_ID = 7200
        @Volatile var instance: BudsService? = null
    }
}

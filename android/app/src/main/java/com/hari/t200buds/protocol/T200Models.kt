package com.hari.t200buds.protocol

enum class ConnectionState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    RECONNECTING
}

enum class AncMode(val wireByte: Int, val label: String, val shortLabel: String) {
    ANC(0x08, "Noise Cancellation", "ANC"),
    OFF(0x01, "Off", "Off"),
    TRANSPARENCY(0x02, "Transparency", "Transp");

    companion object {
        fun fromWire(value: Int): AncMode = when (value) {
            0x02 -> TRANSPARENCY
            0x04, 0x08, 0x10, 0x20 -> ANC
            else -> OFF
        }
    }
}

enum class AncStrength(val wireByte: Int, val label: String) {
    LIGHT(0x04, "Light"),
    MEDIUM(0x10, "Medium"),
    DEEP(0x08, "Deep"),
    SMART(0x20, "Smart");

    companion object {
        fun fromWire(value: Int): AncStrength? = values().firstOrNull { it.wireByte == value }
    }
}

enum class BuiltInEq(val id: Int, val label: String, val subtitle: String) {
    SERENADE(0x02, "Serenade", "Crisp vocals"),
    ORIGINAL(0x00, "Original sound", "Balanced studio"),
    CLEAR_BASS(0x03, "Clear Bass", "Punchy clarity"),
    DEEP_BASS(0x01, "Deep Bass", "Sub-bass boost");

    companion object {
        fun fromId(id: Int): BuiltInEq? = values().firstOrNull { it.id == id }
    }
}

data class CustomEqPreset(
    val id: Int,
    val name: String,
    val selected: Boolean,
    val minGain: Int = -6,
    val maxGain: Int = 6,
    val freqs: List<Int> = listOf(50, 250, 1000, 4000, 8000, 16000),
    val gains: List<Int> = listOf(0, 0, 0, 0, 0, 0)
)

data class BatteryCell(
    val part: Int,
    val percent: Int,
    val charging: Boolean
) {
    val isUnknown: Boolean get() = part == 3 && percent == 0
}

data class MultipointDevice(
    val mac: String,
    val wireMac: ByteArray,
    val state: Int,
    val flags: Int,
    val name: String
) {
    val isThisDevice: Boolean get() = (flags and 0x01) != 0
    val isConnected: Boolean get() = state == 0x02
    val isStandby: Boolean get() = state == 0x01
}

data class LinkedHistoryEntry(
    val mac: String,
    val times: Int,
    val name: String
)

data class GestureEntry(
    val side: Int,    // 1 left, 2 right
    val button: Int,  // 1 primary touch area
    val action: Int,  // 2 double, 3 triple, 4 hold
    val function: Int
)

enum class GestureSlot(val actionByte: Int, val label: String, val subtitle: String) {
    DOUBLE_TAP(0x02, "Double-tap", "Quick two-tap action"),
    TRIPLE_TAP(0x03, "Triple-tap", "Quick three-tap action"),
    HOLD(0x04, "Touch & hold", "Press and hold action");
}

enum class GestureActionOption(
    val code: Int,
    val label: String,
    val shortLabel: String,
    val experimental: Boolean = false
) {
    PLAY_PAUSE(0x01, "Play / Pause", "Play/Pause"),
    PREV_TRACK(0x05, "Previous track", "Prev track"),
    NEXT_TRACK(0x06, "Next track", "Next track"),
    VOL_UP(0x0B, "Volume up", "Vol +"),
    VOL_DOWN(0x0C, "Volume down", "Vol −"),
    VOICE_ASSIST(0x04, "Voice Assistant", "Assistant"),
    GAME_MODE(0x11, "Game mode", "Game mode"),
    ANC_CYCLE(0x08, "Switch noise control", "Noise ctrl"),
    NONE(0x00, "None", "None"),
    SWITCH_DEVICE(0x0D, "Switch device", "Switch dev", experimental = true),
    VOICE_ASSIST_ALT(0x03, "Voice Assistant (Alt)", "Assist alt", experimental = true),
    ANSWER_END_CALL(0x1D, "Answer / End call", "Answer/End", experimental = true),
    DECLINE_CALL(0x1C, "Decline call", "Decline", experimental = true);

    companion object {
        fun fromCode(code: Int): GestureActionOption? = values().firstOrNull { it.code == code }
        fun labelOf(code: Int): String = fromCode(code)?.shortLabel ?: "Custom"
    }
}

data class BudsState(
    val connectionState: ConnectionState = ConnectionState.DISCONNECTED,
    val deviceName: String = "Realme Buds T200",
    val deviceAddress: String = "88:0E:85:8F:70:C9",
    val firmware: String = "—",
    val productId: String = "065452",
    val region: Int = 0,
    val batteryLeft: BatteryCell? = null,
    val batteryRight: BatteryCell? = null,
    val batteryCase: BatteryCell? = null,
    val ancRaw: Int = 0x01,
    val ancCycleMask: Int = 0x0B,
    val eqCurrentId: Int = 0x00,
    val customEqs: List<CustomEqPreset> = emptyList(),
    val dynamicAudioOn: Boolean = false,
    val dynamicLow: Int = 0,
    val dynamicMid: Int = 0,
    val dynamicHigh: Int = 0,
    val spatialAudioOn: Boolean = false,
    val volumeEnhancerOn: Boolean = false,
    val hiDefOn: Boolean = false,
    val gameModeOn: Boolean = false,
    val dualConnectionOn: Boolean = true,
    val findPhoneOn: Boolean = false,
    val vocalEnhanceOn: Boolean = false,
    val multipointDevices: List<MultipointDevice> = emptyList(),
    val linkedHistory: List<LinkedHistoryEntry> = emptyList(),
    val gestures: List<GestureEntry> = emptyList(),
    val hwUseLeft: Long = 0,
    val hwUseRight: Long = 0,
    val hwUseCase: Long = 0,
    val localConnectedSec: Long = 0,
    val localAudioSec: Long = 0,
    val todayAudioSec: Long = 0,
    val todayConnectedSec: Long = 0,
    val dailyHistory: List<Pair<String, Long>> = emptyList(),
    val rssiLeft: Int? = null,
    val rssiRight: Int? = null,
    val activeCodec: String = "—",
    val lastF1Event: String? = null,
    val statusMessage: String? = null,
    val isRefreshing: Boolean = false,
    val lastConnectFailed: Boolean = false,
    val logs: List<String> = emptyList()
) {
    val ancMode: AncMode get() = AncMode.fromWire(ancRaw)
    val ancStrength: AncStrength? get() = AncStrength.fromWire(ancRaw)

    fun gestureCode(side: Int, action: Int): Int =
        gestures.firstOrNull { it.side == side && it.button == 1 && it.action == action }?.function ?: 0x00
}

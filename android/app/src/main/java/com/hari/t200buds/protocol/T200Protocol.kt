package com.hari.t200buds.protocol

import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets

/**
 * Verified OPOv1 RFCOMM wire protocol for realme Buds T200 (productId 065452, fw 1.1.0.47).
 * Every command, payload layout, quirk, and safety block matches live captures in T200_MASTER_REPORT.md.
 */
object T200Protocol {
    const val VENDOR_UUID = "0000079a-d102-11e1-9b23-00025b00a5a5"
    const val SPP_UUID = "00001101-0000-1000-8000-00805f9b34fb"

    const val SOF: Int = 0xAA
    const val FLAG_CMD: Int = 0x00
    const val FLAG_PUSH: Int = 0x08
    const val RESPONSE_BIT: Int = 0x8000

    // Read commands (0x01xx)
    const val CMD_BITMAP = 0x0100
    const val CMD_PRODUCT_ID = 0x0103
    const val CMD_FIRMWARE = 0x0105
    const val CMD_BATTERY = 0x0106
    const val CMD_GESTURES_GET = 0x0108
    const val CMD_WEARING = 0x0109
    const val CMD_ANC_GET = 0x010C
    const val CMD_FEATURES_GET = 0x010D
    const val CMD_EQ_GET = 0x010F
    const val CMD_VOL_ENH_GET = 0x0110
    const val CMD_DEVICES_GET = 0x0112
    const val CMD_CODEC_GET = 0x0114
    const val CMD_REGION_GET = 0x0120
    const val CMD_CUSTOM_EQ_GET = 0x0122
    const val CMD_USE_TIME_GET = 0x0128
    const val CMD_DIAG_GET = 0x0129
    const val CMD_BASS_BANDS_GET = 0x012C

    // Subscriptions & pushes (0x02xx)
    const val CMD_NOTIFY_OFFERED = 0x0200
    const val CMD_NOTIFY_SUB_MULTI = 0x0205
    const val CMD_NOTIFY_PUSH = 0x0204

    // Write commands (0x04xx)
    const val CMD_FIND_BUDS = 0x0400
    const val CMD_GESTURES_SET = 0x0401
    const val CMD_FEATURE_SET = 0x0403
    const val CMD_ANC_SET = 0x0404
    const val CMD_EQ_SET = 0x0406
    const val CMD_VOL_ENH_SET = 0x0407
    const val CMD_DEVICE_ACTION = 0x040B
    const val CMD_CUSTOM_EQ_SET = 0x0418
    const val CMD_BASS_BAND_SET = 0x041B

    // Buds-initiated requests (0x05xx)
    const val CMD_TIME_REQ = 0x0500
    const val CMD_FIND_PHONE_REQ = 0x0502
    const val CMD_FEATURE_PUSH = 0x0503
    const val CMD_EQ_PUSH = 0x0504
    const val CMD_CUSTOM_EQ_PUSH = 0x0506
    const val CMD_BASS_BAND_PUSH = 0x0508

    // Verified T200 feature switch IDs (0x0403 / 0x010D)
    const val FEAT_GAME_MODE = 0x06
    const val FEAT_VOCAL_ENHANCE = 0x09
    const val FEAT_DUAL_CONN = 0x11
    const val FEAT_HI_DEF = 0x18
    const val FEAT_SPATIAL = 0x1B
    const val FEAT_DYNAMIC_AUDIO = 0x1D
    const val FEAT_FIND_PHONE = 0x26

    val T200_SWITCH_IDS = intArrayOf(
        FEAT_GAME_MODE,
        FEAT_VOCAL_ENHANCE,
        FEAT_DUAL_CONN,
        FEAT_HI_DEF,
        FEAT_SPATIAL,
        FEAT_DYNAMIC_AUDIO,
        FEAT_FIND_PHONE
    )

    val DEFAULT_FREQS = listOf(50, 250, 1000, 4000, 8000, 16000)

    data class Frame(
        val flag: Int,
        val cmd: Int,
        val seq: Int,
        val payload: ByteArray
    ) {
        val isPush: Boolean get() = flag == FLAG_PUSH
        val isResponse: Boolean get() = (cmd and RESPONSE_BIT) != 0
        val baseCmd: Int get() = cmd and 0x7FFF
    }

    /** Hard blocklist against OTA, debug memory, calibration overwrite, reboot, and unpair. */
    fun assertSafe(cmd: Int, payload: ByteArray) {
        require(cmd !in 0x0300..0x0308) { "Blocked unsafe OTA command 0x%04X".format(cmd) }
        require(cmd != 0x0F00) { "Blocked unsafe debug command 0x0F00" }
        require(cmd != 0x0402 && cmd != 0x0408 && cmd != 0x0409) { "Blocked unknown command 0x%04X".format(cmd) }
        require(cmd != 0x040E && cmd != 0x0411 && cmd != 0x0412 && cmd != 0x0415) {
            "Blocked calibration write 0x%04X".format(cmd)
        }
        if (cmd == CMD_FEATURE_SET && payload.isNotEmpty() && (payload[0].toInt() and 0xFF) == 0x17) {
            error("Blocked power-saving switch 0x17 (restarts buds)")
        }
        if (cmd == CMD_DEVICE_ACTION && payload.size >= 8 && (payload[7].toInt() and 0xFF) == 0x02) {
            error("Blocked destructive multipoint forget action")
        }
    }

    fun writeVarint(value: Int): ByteArray {
        require(value >= 0) { "Varint cannot be negative" }
        var v = value
        val out = ByteArrayOutputStream(2)
        while (true) {
            val b = v and 0x7F
            v = v ushr 7
            if (v != 0) {
                out.write(b or 0x80)
            } else {
                out.write(b)
                return out.toByteArray()
            }
        }
    }

    fun encode(cmd: Int, seq: Int, payload: ByteArray = ByteArray(0), flag: Int = FLAG_CMD): ByteArray {
        assertSafe(cmd, payload)
        val bodyLen = 7 + payload.size
        val varint = writeVarint(bodyLen)
        val out = ByteArray(1 + varint.size + bodyLen)
        var p = 0
        out[p++] = SOF.toByte()
        System.arraycopy(varint, 0, out, p, varint.size)
        p += varint.size
        out[p++] = (flag and 0xFF).toByte()
        out[p++] = 0x00
        out[p++] = (cmd and 0xFF).toByte()
        out[p++] = ((cmd ushr 8) and 0xFF).toByte()
        out[p++] = (seq and 0xFF).toByte()
        out[p++] = (payload.size and 0xFF).toByte()
        out[p++] = ((payload.size ushr 8) and 0xFF).toByte()
        if (payload.isNotEmpty()) {
            System.arraycopy(payload, 0, out, p, payload.size)
        }
        return out
    }

    // --- Command builders ---
    fun buildSubscribeAll(): ByteArray =
        byteArrayOf(9, 0x01, 0x02, 0x03, 0x04, 0x05, 0x06, 0x0D, 0xF1.toByte(), 0xF4.toByte())

    fun buildAncMode(modeByte: Int): ByteArray = byteArrayOf(0x01, 0x01, (modeByte and 0xFF).toByte())
    fun buildAncCycle(mask: Int): ByteArray = byteArrayOf(0x02, 0x01, (mask and 0xFF).toByte())
    fun buildAncQuery(): ByteArray = byteArrayOf(0x01, 0x01)
    fun buildCycleQuery(): ByteArray = byteArrayOf(0x02, 0x01)
    fun buildFeaturesQuery(ids: IntArray = T200_SWITCH_IDS): ByteArray {
        val b = ByteArray(1 + ids.size)
        b[0] = ids.size.toByte()
        for (i in ids.indices) b[i + 1] = (ids[i] and 0xFF).toByte()
        return b
    }

    fun buildFeatureSet(id: Int, on: Boolean): ByteArray =
        byteArrayOf((id and 0xFF).toByte(), if (on) 0x01 else 0x00)

    fun buildEqPreset(id: Int): ByteArray = byteArrayOf((id and 0xFF).toByte())
    fun buildVolumeEnhancer(on: Boolean): ByteArray = byteArrayOf(if (on) 0x01 else 0x00)
    fun buildFindBuds(on: Boolean): ByteArray = byteArrayOf(if (on) 0x01 else 0x00)
    fun buildBassBand(band: Int, level: Int): ByteArray =
        byteArrayOf(0xFB.toByte(), 0x05, level.toByte(), (band and 0xFF).toByte())

    fun buildGestureSet(side: Int, action: Int, function: Int): ByteArray =
        byteArrayOf(0x01, (side and 0xFF).toByte(), 0x01, (action and 0xFF).toByte(), (function and 0xFF).toByte())

    fun buildCustomEqWrite(action: Int, preset: CustomEqPreset): ByteArray {
        val nameBytes = preset.name.toByteArray(StandardCharsets.UTF_8).let {
            if (it.size > 20) it.copyOf(20) else it
        }
        val out = ByteArrayOutputStream(8 + nameBytes.size + preset.freqs.size * 3)
        out.write(action and 0xFF)
        out.write(preset.minGain.toByte().toInt() and 0xFF)
        out.write(preset.maxGain.toByte().toInt() and 0xFF)
        out.write((if (action == 1) 0 else preset.id) and 0xFF)
        out.write(nameBytes.size and 0xFF)
        out.write(nameBytes)
        val count = minOf(preset.freqs.size, preset.gains.size)
        out.write(count and 0xFF)
        for (i in 0 until count) {
            val f = preset.freqs[i]
            out.write(f and 0xFF)
            out.write((f ushr 8) and 0xFF)
            out.write(preset.gains[i].toByte().toInt() and 0xFF)
        }
        return out.toByteArray()
    }

    /** action: 0 = disconnect, 1 = connect (action 2 forget is blocked). */
    fun buildDeviceAction(wireMac: ByteArray, connect: Boolean): ByteArray {
        require(wireMac.size == 6) { "MAC must be 6 bytes" }
        val out = ByteArray(8)
        out[0] = 0x01
        System.arraycopy(wireMac, 0, out, 1, 6)
        out[7] = if (connect) 0x01 else 0x00
        return out
    }

    fun buildTimeReply(unixSeconds: Long): ByteArray = byteArrayOf(
        0x00,
        (unixSeconds and 0xFF).toByte(),
        ((unixSeconds ushr 8) and 0xFF).toByte(),
        ((unixSeconds ushr 16) and 0xFF).toByte(),
        ((unixSeconds ushr 24) and 0xFF).toByte()
    )

    // --- Stream deframer ---
    class Deframer {
        private var buf = ByteArray(0)

        fun reset() {
            buf = ByteArray(0)
        }

        fun feed(chunk: ByteArray): List<Frame> {
            val merged = ByteArray(buf.size + chunk.size)
            System.arraycopy(buf, 0, merged, 0, buf.size)
            System.arraycopy(chunk, 0, merged, buf.size, chunk.size)
            val frames = ArrayList<Frame>()
            var i = 0
            while (i < merged.size) {
                if ((merged[i].toInt() and 0xFF) != SOF) {
                    i++
                    continue
                }
                var length = 0
                var shift = 0
                var j = i + 1
                var complete = false
                var badVarint = false
                while (j < merged.size) {
                    val b = merged[j].toInt() and 0xFF
                    length = length or ((b and 0x7F) shl shift)
                    j++
                    if ((b and 0x80) == 0) {
                        complete = true
                        break
                    }
                    shift += 7
                    if (shift > 21) {
                        badVarint = true
                        break
                    }
                }
                if (badVarint) {
                    i++
                    continue
                }
                if (!complete) break
                val total = (j - i) + length
                if (length < 7) {
                    i++
                    continue
                }
                if (i + total > merged.size) break
                val flag = merged[j].toInt() and 0xFF
                val pad = merged[j + 1].toInt() and 0xFF
                val cmd = (merged[j + 2].toInt() and 0xFF) or ((merged[j + 3].toInt() and 0xFF) shl 8)
                val seq = merged[j + 4].toInt() and 0xFF
                val dlen = (merged[j + 5].toInt() and 0xFF) or ((merged[j + 6].toInt() and 0xFF) shl 8)
                val valid = pad == 0x00 && (flag == FLAG_CMD || flag == FLAG_PUSH) && length == 7 + dlen
                if (!valid) {
                    i++
                    continue
                }
                val payload = merged.copyOfRange(j + 7, j + 7 + dlen)
                frames.add(Frame(flag, cmd, seq, payload))
                i += total
            }
            buf = if (i < merged.size) merged.copyOfRange(i, merged.size) else ByteArray(0)
            return frames
        }
    }

    // --- Parsers ---
    fun parseBattery(data: ByteArray, offset: Int = 1): List<BatteryCell> {
        if (data.size <= offset) return emptyList()
        val count = data[offset].toInt() and 0xFF
        val out = ArrayList<BatteryCell>()
        var p = offset + 1
        repeat(count) {
            if (p + 2 > data.size) return out
            val part = data[p].toInt() and 0xFF
            val raw = data[p + 1].toInt() and 0xFF
            val pct = if ((raw and 0x7F) > 100) 0 else (raw and 0x7F)
            val charging = (raw and 0x80) != 0 && (raw and 0x7F) <= 100
            out.add(BatteryCell(part, pct, charging))
            p += 2
        }
        return out
    }

    fun parseFirmware(data: ByteArray): String {
        if (data.size < 3 || data[0].toInt() != 0) return "—"
        val raw = data.copyOfRange(2, data.size)
        val end = raw.indexOf(0).let { if (it >= 0) it else raw.size }
        val text = String(raw, 0, end, StandardCharsets.US_ASCII).trim()
        val parts = text.split(',').map { it.trim() }
        var i = 0
        while (i + 2 < parts.size) {
            if (parts[i + 1] == "2") return parts[i + 2]
            i += 3
        }
        return text.ifEmpty { "—" }
    }

    fun parseProductId(data: ByteArray): String {
        if (data.size < 4 || data[0].toInt() != 0) return "065452"
        val id = (data[1].toInt() and 0xFF) or
            ((data[2].toInt() and 0xFF) shl 8) or
            ((data[3].toInt() and 0xFF) shl 16)
        return "%06X".format(id)
    }

    fun parseAnc(data: ByteArray, hasStatusByte: Boolean = true): Pair<Int, Int>? {
        val start = if (hasStatusByte) {
            if (data.isEmpty() || data[0].toInt() != 0) return null
            1
        } else 0
        if (data.size - start < 3) return null
        val action = data[start].toInt() and 0xFF
        val value = data[start + 2].toInt() and 0xFF
        return action to value
    }

    fun parseFeatures(data: ByteArray, hasStatusByte: Boolean = true): Map<Int, Boolean> {
        val start = if (hasStatusByte) {
            if (data.isEmpty() || data[0].toInt() != 0) return emptyMap()
            1
        } else 0
        if (data.size <= start) return emptyMap()
        val count = data[start].toInt() and 0xFF
        val map = LinkedHashMap<Int, Boolean>()
        var p = start + 1
        repeat(count) {
            if (p + 2 > data.size) return map
            val id = data[p].toInt() and 0xFF
            val v = data[p + 1].toInt() and 0xFF
            map[id] = (v == 1)
            p += 2
        }
        return map
    }

    fun parseGestures(data: ByteArray): List<GestureEntry> {
        if (data.size < 2 || data[0].toInt() != 0) return emptyList()
        val count = data[1].toInt() and 0xFF
        val out = ArrayList<GestureEntry>()
        var p = 2
        repeat(count) {
            if (p + 4 > data.size) return out
            out.add(
                GestureEntry(
                    side = data[p].toInt() and 0xFF,
                    button = data[p + 1].toInt() and 0xFF,
                    action = data[p + 2].toInt() and 0xFF,
                    function = data[p + 3].toInt() and 0xFF
                )
            )
            p += 4
        }
        return out
    }

    fun parseCustomEqs(data: ByteArray, hasStatusByte: Boolean = true): List<CustomEqPreset> {
        val start = if (hasStatusByte) {
            if (data.isEmpty() || data[0].toInt() != 0) return emptyList()
            1
        } else 0
        if (data.size <= start) return emptyList()
        val count = data[start].toInt() and 0xFF
        val out = ArrayList<CustomEqPreset>()
        var p = start + 1
        repeat(count) {
            if (p + 5 > data.size) return out
            val sel = (data[p].toInt() and 0xFF) == 1
            val mn = data[p + 1].toInt() // signed byte
            val mx = data[p + 2].toInt()
            val id = data[p + 3].toInt() and 0xFF
            val nlen = data[p + 4].toInt() and 0xFF
            if (p + 5 + nlen >= data.size) return out
            val name = String(data, p + 5, nlen, StandardCharsets.UTF_8)
            val bc = data[p + 5 + nlen].toInt() and 0xFF
            val freqs = ArrayList<Int>(bc)
            val gains = ArrayList<Int>(bc)
            var bp = p + 6 + nlen
            repeat(bc) {
                if (bp + 3 > data.size) return out
                val freq = (data[bp].toInt() and 0xFF) or ((data[bp + 1].toInt() and 0xFF) shl 8)
                val gain = data[bp + 2].toInt() // signed byte
                freqs.add(freq)
                gains.add(gain)
                bp += 3
            }
            out.add(CustomEqPreset(id, name, sel, mn, mx, freqs, gains))
            p = bp
        }
        return out
    }

    fun parseBassBands(data: ByteArray): Map<Int, Int> {
        if (data.size < 2 || data[0].toInt() != 0) return emptyMap()
        val count = data[1].toInt() and 0xFF
        val out = LinkedHashMap<Int, Int>()
        var p = 2
        repeat(count) {
            if (p + 4 > data.size) return out
            val level = data[p + 2].toInt() // signed byte
            val band = data[p + 3].toInt() and 0xFF
            out[band] = level
            p += 4
        }
        return out
    }

    fun parseMultipointDevices(data: ByteArray, hasStatusByte: Boolean = true): List<MultipointDevice> {
        val start = if (hasStatusByte) {
            if (data.isEmpty() || data[0].toInt() != 0) return emptyList()
            1
        } else 0
        if (data.size <= start) return emptyList()
        val count = data[start].toInt() and 0xFF
        val out = ArrayList<MultipointDevice>()
        var p = start + 1
        repeat(count) {
            if (p + 10 > data.size) return out
            val wireMac = data.copyOfRange(p, p + 6)
            val mac = wireMac.reversedArray().joinToString(":") { "%02X".format(it.toInt() and 0xFF) }
            val state = data[p + 7].toInt() and 0xFF
            val flags = data[p + 8].toInt() and 0xFF
            val nlen = data[p + 9].toInt() and 0xFF
            val end = (p + 10 + nlen).coerceAtMost(data.size)
            val name = String(data, p + 10, end - (p + 10), StandardCharsets.UTF_8)
            out.add(MultipointDevice(mac, wireMac, state, flags, name))
            p = end
        }
        return out
    }

    fun parseLinkedHistory(data: ByteArray): List<LinkedHistoryEntry> {
        if (data.size < 2 || (data[0].toInt() and 0xFF) != 0xF2) return emptyList()
        val count = data[1].toInt() and 0xFF
        val out = ArrayList<LinkedHistoryEntry>()
        var p = 2
        repeat(count) {
            if (p + 9 > data.size) return out
            val mac = data.copyOfRange(p, p + 6).reversedArray()
                .joinToString(":") { "%02X".format(it.toInt() and 0xFF) }
            val times = (data[p + 6].toInt() and 0xFF) or ((data[p + 7].toInt() and 0xFF) shl 8)
            val nlen = data[p + 8].toInt() and 0xFF
            val end = (p + 9 + nlen).coerceAtMost(data.size)
            val name = String(data, p + 9, end - (p + 9), StandardCharsets.UTF_8)
            out.add(LinkedHistoryEntry(mac, times, name))
            p = end
        }
        return out
    }

    fun parseUseTime(data: ByteArray): Triple<Long, Long, Long>? {
        if (data.size < 2 || data[0].toInt() != 0) return null
        val count = data[1].toInt() and 0xFF
        var left = 0L
        var right = 0L
        var caseVal = 0L
        var p = 2
        repeat(count) {
            if (p + 5 > data.size) return Triple(left, right, caseVal)
            val part = data[p].toInt() and 0xFF
            val v = (data[p + 1].toLong() and 0xFF) or
                ((data[p + 2].toLong() and 0xFF) shl 8) or
                ((data[p + 3].toLong() and 0xFF) shl 16) or
                ((data[p + 4].toLong() and 0xFF) shl 24)
            when (part) {
                1 -> left = v
                2 -> right = v
                3 -> caseVal = v
            }
            p += 5
        }
        return Triple(left, right, caseVal)
    }

    /** Parses RSSI L/R from verified 0x8129 payload (`... 08 01 <L s8> 02 <R s8> ...`). */
    fun parseRssi(data: ByteArray): Pair<Int?, Int?> {
        if (data.size < 6 || data[0].toInt() != 0) return null to null
        var i = 2
        while (i + 4 < data.size) {
            val b0 = data[i].toInt() and 0xFF
            val b1 = data[i + 1].toInt() and 0xFF
            val b3 = data[i + 3].toInt() and 0xFF
            if (b0 == 0x08 && b1 == 0x01 && b3 == 0x02) {
                val l = data[i + 2].toInt()
                val r = data[i + 4].toInt()
                if (l in -120..0 && r in -120..0) return l to r
            }
            i++
        }
        return null to null
    }

    fun toHex(bytes: ByteArray): String =
        bytes.joinToString(" ") { "%02X".format(it.toInt() and 0xFF) }

    fun fromHex(hex: String): ByteArray {
        val clean = hex.replace(Regex("[\\s-]"), "")
        val out = ByteArray(clean.length / 2)
        for (i in out.indices) {
            out[i] = clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
        return out
    }
}

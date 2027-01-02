package com.hari.t200buds.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests driven directly by REAL wire captures from realme Buds T200 (88:0E:85:8F:70:C9).
 */
class T200ProtocolTest {

    @Test
    fun encodeAndDeframeRoundTrip() {
        val frameBytes = T200Protocol.encode(T200Protocol.CMD_ANC_SET, 0x05, T200Protocol.buildAncMode(0x08))
        assertEquals("AA 0A 00 00 04 04 05 03 00 01 01 08", T200Protocol.toHex(frameBytes))

        val deframer = T200Protocol.Deframer()
        val garbage = byteArrayOf(0x00, 0xFF.toByte(), 0x12)
        val merged = garbage + frameBytes
        assertTrue(deframer.feed(merged.copyOfRange(0, 7)).isEmpty())
        val frames = deframer.feed(merged.copyOfRange(7, merged.size))
        assertEquals(1, frames.size)
        assertEquals(T200Protocol.CMD_ANC_SET, frames[0].cmd)
        assertEquals(0x05, frames[0].seq)
        assertEquals("01 01 08", T200Protocol.toHex(frames[0].payload))
    }

    @Test
    fun parseRealBatteryAndFirmwareAndProductId() {
        val cells = T200Protocol.parseBattery(T200Protocol.fromHex("00 03 02 46 01 46 03 00"))
        assertEquals(3, cells.size)
        assertEquals(2, cells[0].part)
        assertEquals(70, cells[0].percent)
        assertEquals(1, cells[1].part)
        assertEquals(70, cells[1].percent)
        assertTrue(cells[2].isUnknown)

        val fw = T200Protocol.parseFirmware(
            T200Protocol.fromHex("00 02 31 2c 32 2c 31 2e 31 2e 30 2e 34 37 2c 32 2c 32 2c 31 2e 31 2e 30 2e 34 37")
        )
        assertEquals("1.1.0.47", fw)
        assertEquals("065452", T200Protocol.parseProductId(T200Protocol.fromHex("00 52 54 06 20 45 04")))
    }

    @Test
    fun parseRealCustomEq50HzAndBassBands() {
        val rawEq = T200Protocol.fromHex(
            "00 01 01 fa 06 04 07 43 75 73 74 6f 6d 31 06 32 00 00 fa 00 00 e8 03 00 a0 0f 00 40 1f 00 80 3e 00"
        )
        val eqs = T200Protocol.parseCustomEqs(rawEq)
        assertEquals(1, eqs.size)
        assertEquals("Custom1", eqs[0].name)
        assertEquals(4, eqs[0].id)
        assertEquals(listOf(50, 250, 1000, 4000, 8000, 16000), eqs[0].freqs)
        assertEquals(listOf(0, 0, 0, 0, 0, 0), eqs[0].gains)

        val bands = T200Protocol.parseBassBands(T200Protocol.fromHex("00 03 fb 05 02 01 fb 05 ff 02 fb 05 03 03"))
        assertEquals(mapOf(1 to 2, 2 to -1, 3 to 3), bands)
    }

    @Test
    fun parseRealMultipointUseTimeGesturesAndRssi() {
        val mp = T200Protocol.fromHex(
            "00 02 4c 49 6c 3a 05 74 0a 02 01 07 6b 75 62 75 6e 74 75 22 22 cf 63 40 83 09 02 00 06 70 72 65 66 69 78"
        )
        val devs = T200Protocol.parseMultipointDevices(mp)
        assertEquals(2, devs.size)
        assertEquals("kubuntu", devs[0].name)
        assertEquals("74:05:3A:6C:49:4C", devs[0].mac)
        assertTrue(devs[0].isThisDevice)
        assertEquals("prefix", devs[1].name)
        assertEquals("83:40:63:CF:22:22", devs[1].mac)

        val use = T200Protocol.parseUseTime(T200Protocol.fromHex("00 03 01 7d 00 00 00 02 7d 00 00 00 03 00 00 00 00"))
        assertNotNull(use)
        assertEquals(Triple(125L, 125L, 0L), use)

        val gestures = T200Protocol.parseGestures(
            T200Protocol.fromHex("00 06 01 01 02 01 01 01 03 05 01 01 04 08 02 01 02 01 02 01 03 06 02 01 04 08")
        )
        assertEquals(6, gestures.size)
        assertEquals(0x05, gestures[1].function)
        assertEquals(0x06, gestures[4].function)

        val rssi = T200Protocol.parseRssi(
            T200Protocol.fromHex("00 0c 00 00 00 00 05 00 00 00 00 06 00 00 00 00 00 08 01 bc 02 c3 09 0f 00 00 00 0a 00 00 00 00 00 00")
        )
        assertEquals(-68 to -61, rssi)
    }

    @Test(expected = IllegalArgumentException::class)
    fun blocksOtaCommand() {
        T200Protocol.encode(0x0301, 1)
    }

    @Test(expected = IllegalStateException::class)
    fun blocksForgetDeviceAction() {
        T200Protocol.encode(T200Protocol.CMD_DEVICE_ACTION, 1, byteArrayOf(1, 0, 0, 0, 0, 0, 0, 2))
    }

    @Test(expected = IllegalStateException::class)
    fun blocksPowerSavingSwitch() {
        T200Protocol.encode(T200Protocol.CMD_FEATURE_SET, 1, byteArrayOf(0x17, 1))
    }
}

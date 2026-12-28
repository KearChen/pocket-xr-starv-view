package com.hayeco.flipspaces.core.spatial

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

class StarVViewProtocolTest {
    @Test
    fun activationCommandsMatchVerifiedBytes() {
        val setImu = StarVViewProtocol.setImu(true)
        assertEquals(64, setImu.size)
        assertEquals(0x42, setImu[0].toInt() and 0xFF)
        assertEquals(0x00, setImu[1].toInt() and 0xFF)
        assertEquals(0x44, setImu[2].toInt() and 0xFF)
        assertEquals(0x3E, setImu[3].toInt() and 0xFF)
        assertEquals(0x03, setImu[4].toInt() and 0xFF)
        assertEquals(0x01, setImu[5].toInt() and 0xFF)
        assertEquals(0x01, setImu[6].toInt() and 0xFF)
        assertEquals(0xFF, setImu[63].toInt() and 0xFF)

        val openHid = StarVViewProtocol.openHidData(true)
        assertEquals(64, openHid.size)
        assertEquals(0x42, openHid[0].toInt() and 0xFF)
        assertEquals(0x00, openHid[1].toInt() and 0xFF)
        assertEquals(0x11, openHid[2].toInt() and 0xFF)
        assertEquals(0x06, openHid[3].toInt() and 0xFF)
        assertEquals(0x03, openHid[4].toInt() and 0xFF)
        assertEquals(0x07, openHid[5].toInt() and 0xFF)
        assertEquals(0x01, openHid[6].toInt() and 0xFF)
        assertEquals(0xFF, openHid[7].toInt() and 0xFF)
    }

    @Test
    fun displayCommandsMatchVerifiedHardwareBytes() {
        fun bytes(p: ByteArray, from: Int, count: Int) =
            p.copyOfRange(from, from + count).joinToString(" ") { "%02X".format(it.toInt() and 0xFF) }

        val getBrightness = StarVViewProtocol.getBrightness()
        assertEquals(64, getBrightness.size)
        assertEquals("42 00 09 06 02 01 00 FF", bytes(getBrightness, 0, 8))
        assertEquals(0, getBrightness[8].toInt())

        val setBrightness = StarVViewProtocol.setBrightness(5)
        assertEquals("42 00 0F 06 02 02 05 FF", bytes(setBrightness, 0, 8))
        assertEquals("42 00 0E 06 02 02 04 FF", bytes(StarVViewProtocol.setBrightness(4), 0, 8))
        assertEquals("42 00 0B 06 02 02 01 FF", bytes(StarVViewProtocol.setBrightness(0), 0, 8))
        assertEquals("42 00 14 06 02 02 0A FF", bytes(StarVViewProtocol.setBrightness(99), 0, 8))

        assertEquals("42 00 0B 06 02 03 00 FF", bytes(StarVViewProtocol.getColorMode(), 0, 8))
        assertEquals("42 00 0D 06 02 04 01 FF", bytes(StarVViewProtocol.setColorMode(1), 0, 8))
        assertEquals("42 00 0C 06 02 04 00 FF", bytes(StarVViewProtocol.setColorMode(0), 0, 8))

        assertEquals("42 00 0D 06 02 05 00 FF", bytes(StarVViewProtocol.get2D3D(), 0, 8))
        assertEquals("42 00 0F 06 02 06 01 FF", bytes(StarVViewProtocol.set2D3D(1), 0, 8))
        assertEquals("42 00 10 06 02 06 02 FF", bytes(StarVViewProtocol.set2D3D(2), 0, 8))
    }

    @Test
    fun imuFrequencyCommandsMatchFirmwareTiers() {
        fun bytes(p: ByteArray, from: Int, count: Int) =
            p.copyOfRange(from, from + count).joinToString(" ") { "%02X".format(it.toInt() and 0xFF) }

        assertEquals("42 00 15 06 03 05 07 FF", bytes(StarVViewProtocol.setImuFrequency(200f), 0, 8))
        assertEquals(0, StarVViewProtocol.setImuFrequency(200f)[8].toInt())
        assertEquals("42 00 16 06 03 05 08 FF", bytes(StarVViewProtocol.setImuFrequency(100f), 0, 8))
        assertEquals("42 00 17 06 03 05 09 FF", bytes(StarVViewProtocol.setImuFrequency(50f), 0, 8))
        assertEquals("42 00 18 06 03 05 0A FF", bytes(StarVViewProtocol.setImuFrequency(25f), 0, 8))
        assertEquals("42 00 19 06 03 05 0B FF", bytes(StarVViewProtocol.setImuFrequency(12.5f), 0, 8))
        assertEquals("42 00 0E 06 03 05 00 FF", bytes(StarVViewProtocol.setImuFrequency(500f), 0, 8))

        assertEquals(0, StarVViewProtocol.imuFrequencyCode(500f))
        assertEquals(7, StarVViewProtocol.imuFrequencyCode(499f))
        assertEquals(8, StarVViewProtocol.imuFrequencyCode(100f))
        assertEquals(9, StarVViewProtocol.imuFrequencyCode(99f))
        assertEquals(10, StarVViewProtocol.imuFrequencyCode(25f))
        assertEquals(11, StarVViewProtocol.imuFrequencyCode(24f))
        assertEquals(0, StarVViewProtocol.imuFrequencyCode(Float.NaN))
    }

    @Test
    fun parsesDisplayResponsesAndIgnoresAckAndDebugFrames() {
        fun frame(vararg b: Int) = ByteArray(64).also { p -> b.forEachIndexed { i, v -> p[i] = v.toByte() } }

        val brightness = frame(0x42, 0x00, 0x00, 0x07, 0x02, 0x01, 0x00, 0x05, 0xFF)
        assertEquals(5, StarVViewProtocol.parseBrightness(brightness, brightness.size))

        val color = frame(0x42, 0x00, 0x00, 0x07, 0x02, 0x03, 0x00, 0x02, 0xFF)
        assertEquals(2, StarVViewProtocol.parseColorMode(color, color.size))

        val state = frame(0x42, 0x00, 0x00, 0x07, 0x02, 0x05, 0x00, 0x01, 0xFF)
        assertEquals(1, StarVViewProtocol.parse2D3D(state, state.size))

        val ack = frame(0x42, 0x00, 0x75, 0x08, 0x29, 0x01, 0x00, 0x00, 0x01, 0xFF)
        assertNull(StarVViewProtocol.parseBrightness(ack, ack.size))
        assertNull(StarVViewProtocol.parseColorMode(ack, ack.size))
        assertNull(StarVViewProtocol.parse2D3D(ack, ack.size))

        val debug = frame(0x42, 0x00, 0x00, 0x30, 0x01, 0x07, 0x5B, 0x44, 0x69, 0x73, 0x70, 0xFF)
        assertNull(StarVViewProtocol.parseBrightness(debug, debug.size))
        assertNull(StarVViewProtocol.parse2D3D(debug, debug.size))

        // Out-of-range responses are rejected rather than shown as settings.
        val zero = frame(0x42, 0x00, 0x00, 0x07, 0x02, 0x01, 0x00, 0x00, 0xFF)
        assertNull(StarVViewProtocol.parseBrightness(zero, zero.size))
        val badMode = frame(0x42, 0x00, 0x00, 0x07, 0x02, 0x05, 0x00, 0x00, 0xFF)
        assertNull(StarVViewProtocol.parse2D3D(badMode, badMode.size))
    }

    @Test
    fun parsesRealCapturedStarVViewImuPacket() {
        val hex = "420D36270302000313EEA23ED3A61CC0CADD174151E702BC755A74BB67A18B3A516E01000F000000FF"
        val pkt = ByteArray(64)
        for (i in 0 until hex.length / 2) {
            pkt[i] = hex.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
        val sample = StarVViewProtocol.parse(pkt, pkt.size)
        assertNotNull(sample)
        sample!!
        assertEquals(0, sample.seq)
        assertEquals(93777L, sample.timestampUs)
        val gNorm = sqrt(sample.accel.x * sample.accel.x + sample.accel.y * sample.accel.y + sample.accel.z * sample.accel.z)
        assertTrue("Expected ~9.81 m/s2 gravity, got $gNorm", gNorm in 9.7f..9.9f)
        assertTrue(kotlin.math.abs(sample.gyro.x) < 0.05f)
    }
}

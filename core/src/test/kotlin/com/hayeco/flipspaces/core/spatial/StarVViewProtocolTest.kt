package com.hayeco.flipspaces.core.spatial

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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

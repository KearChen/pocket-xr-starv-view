package com.hayeco.flipspaces.core.spatial

/**
 * Meizu StarV View (USB 2A45:2050, internal model XGG010C) USB HID 3DoF IMU protocol.
 *
 * Verified live on StarV View hardware:
 * - Two vendor-defined 64-byte HID interfaces (UsagePage 0xFF00):
 *   - Control / ACK interface (interface 3): receives commands and returns 0x29 0x01 ACKs.
 *   - IMU stream interface (interface 4): streams 500 Hz 6-axis IMU reports after activation.
 * - Packet frame: 0x42 header, 2-byte big-endian 16-bit additive checksum over buf[3..3+crcLen-1],
 *   length byte, command group, sub-command, payload, 0xFF tail.
 * - Activation sequence:
 *   1. set_imu(1): 64-byte packet `42 00 44 3E 03 01 01 00 01 ... FF`
 *   2. open_hid_data(1): 8-byte packet `42 00 11 06 03 07 01 FF` (zero-padded to 64 bytes)
 * - IMU report on interface 4 (`buf[0] == 0x42`, `buf[4] == 0x03`, `buf[5] == 0x02`):
 *   - `buf[6]`: sequence counter (uint8)
 *   - `buf[7]`: sensor mask (`0x03` = accel + gyro)
 *   - `buf[8..19]`: accel x, y, z (float32 LE, m/s^2)
 *   - `buf[20..31]`: gyro x, y, z (float32 LE, rad/s)
 *   - `buf[32..35]`: hardware timestamp (uint32 LE, microseconds, ~2000 us / 500 Hz)
 */
object StarVViewProtocol {
    const val VENDOR = 0x2A45
    const val PRODUCT = 0x2050

    const val PACKET_BYTES = 64
    const val CTRL_INTERFACE = 3
    const val IMU_INTERFACE = 4

    const val HEADER = 0x42
    const val TAIL = 0xFF
    const val GROUP_IMU = 0x03
    const val GROUP_ACK = 0x29
    const val TYPE_IMU_DATA = 0x02

    fun isStarV(vendorId: Int, productId: Int = PRODUCT): Boolean =
        vendorId == VENDOR && productId == PRODUCT

    fun modelName(productId: Int): String = when (productId) {
        PRODUCT -> "StarV View"
        else -> "StarV glasses"
    }

    private fun checksum16(p: ByteArray, from: Int, length: Int): Int {
        var sum = 0
        for (i in from until from + length) sum = (sum + (p[i].toInt() and 0xFF)) and 0xFFFF
        return sum
    }

    /** 64-byte `sv_hid_set_imu(enable)` command. */
    fun setImu(enable: Boolean): ByteArray = ByteArray(PACKET_BYTES).also { p ->
        p[0] = HEADER.toByte()
        p[3] = 0x3E
        p[4] = GROUP_IMU.toByte()
        p[5] = 0x01
        p[6] = if (enable) 1 else 0
        p[7] = 0x00
        p[8] = 0x01
        p[63] = TAIL.toByte()
        val crc = checksum16(p, 3, 60)
        p[1] = (crc ushr 8).toByte()
        p[2] = crc.toByte()
    }

    /** 64-byte `sv_hid_open_hid_data(enable)` command. */
    fun openHidData(enable: Boolean): ByteArray = ByteArray(PACKET_BYTES).also { p ->
        p[0] = HEADER.toByte()
        p[3] = 0x06
        p[4] = GROUP_IMU.toByte()
        p[5] = 0x07
        p[6] = if (enable) 1 else 0
        p[7] = TAIL.toByte()
        val crc = checksum16(p, 3, 4)
        p[1] = (crc ushr 8).toByte()
        p[2] = crc.toByte()
    }

    /** One motion sample: accelerometer (m/s^2), gyro (rad/s), both in sensor axes, sequence byte and hardware timestamp (us). */
    data class Sample(val accel: Vec3, val gyro: Vec3, val seq: Int, val timestampUs: Long)

    /** Parses a 64-byte StarV View IMU report, or null when [p] is not a valid IMU packet. */
    fun parse(p: ByteArray, size: Int): Sample? {
        if (size < 36) return null
        if ((p[0].toInt() and 0xFF) != HEADER) return null
        if ((p[4].toInt() and 0xFF) != GROUP_IMU || (p[5].toInt() and 0xFF) != TYPE_IMU_DATA) return null
        val a = Vec3(f32le(p, 8), f32le(p, 12), f32le(p, 16))
        val g = Vec3(f32le(p, 20), f32le(p, 24), f32le(p, 28))
        if (!finite(a) || !finite(g)) return null
        return Sample(a, g, p[6].toInt() and 0xFF, u32le(p, 32))
    }

    fun isKnownHeader(p: ByteArray, size: Int): Boolean =
        size >= 6 && (p[0].toInt() and 0xFF) == HEADER

    private fun finite(v: Vec3) = v.x.isFinite() && v.y.isFinite() && v.z.isFinite()

    private fun f32le(p: ByteArray, i: Int): Float = java.lang.Float.intBitsToFloat(u32le(p, i).toInt())

    private fun u32le(p: ByteArray, i: Int): Long =
        ((p[i].toLong() and 0xFF) or
            ((p[i + 1].toLong() and 0xFF) shl 8) or
            ((p[i + 2].toLong() and 0xFF) shl 16) or
            ((p[i + 3].toLong() and 0xFF) shl 24))
}

/** Turns StarV View 500 Hz motion reports into [ImuReport]s using the glasses' hardware microsecond clock. */
class StarVViewFramer(axes: VitureAxes = VitureAxes()) {
    @Volatile var axes: VitureAxes = axes
    private var nImu = 0L
    private var nOther = 0L
    private var nBad = 0L
    private var nBytes = 0L
    private var lastHwUs: Long = -1L
    private var lastNs: Long = 0L
    // 500 Hz raw accelerometer white noise (~1.2% of g) exceeds HeadFusion's 1% staticAccel gate;
    // a 4 Hz EMA (alpha = 0.05 at 500 Hz) suppresses high-frequency sensor noise without affecting gravity tracking.
    private var smoothAccel: Vec3? = null

    val counts: FramerCounts
        get() = FramerCounts(reports = nImu + nOther, imu = nImu, unknownType = nOther, badLength = nBad, bytes = nBytes)

    fun append(packet: ByteArray, size: Int, hostNs: Long, out: ArrayList<ImuReport>): Boolean {
        nBytes += size
        val s = StarVViewProtocol.parse(packet, size)
        if (s == null) {
            if (StarVViewProtocol.isKnownHeader(packet, size)) nOther++ else nBad++
            return false
        }
        val tsNs = if (lastHwUs < 0L) {
            lastHwUs = s.timestampUs
            lastNs = hostNs
            hostNs
        } else {
            val deltaUs = (s.timestampUs - lastHwUs) and 0xFFFFFFFFL
            lastHwUs = s.timestampUs
            // Normal 500 Hz delta is ~2000 us; if gap > 200ms or 0, re-anchor to hostNs.
            if (deltaUs in 100L..200_000L) {
                lastNs += deltaUs * 1_000L
                // Gently prevent long-term drift between hardware clock and host monotonic clock.
                val errNs = hostNs - lastNs
                if (kotlin.math.abs(errNs) > 50_000_000L) {
                    lastNs = hostNs
                } else {
                    lastNs += errNs / 256L
                }
            } else {
                lastNs = hostNs
            }
            lastNs
        }
        val prevA = smoothAccel
        val filtA = if (prevA == null) s.accel else {
            val a = ACCEL_EMA_ALPHA
            Vec3(
                prevA.x + (s.accel.x - prevA.x) * a,
                prevA.y + (s.accel.y - prevA.y) * a,
                prevA.z + (s.accel.z - prevA.z) * a,
            )
        }
        smoothAccel = filtA
        val sw = axes
        out += ImuReport(
            deviceId = 0L,
            timestampNs = tsNs,
            type = ImuReportType.IMU,
            gyro = sw.apply(s.gyro),
            accel = sw.apply(filtA),
            mag = Vec3.ZERO,
            temperatureC = 0f,
        )
        nImu++
        return true
    }

    companion object {
        private const val ACCEL_EMA_ALPHA = 0.05f
    }
}

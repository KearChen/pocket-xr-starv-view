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
    const val GROUP_DISPLAY = 0x02
    const val GROUP_IMU = 0x03
    const val GROUP_ACK = 0x29
    const val TYPE_IMU_DATA = 0x02

    // Display commands in group 0x02; verified live on StarV View (XGG010C) on 2026-12-27.
    const val SUB_GET_BRIGHTNESS = 0x01
    const val SUB_SET_BRIGHTNESS = 0x02
    const val SUB_GET_COLOR_MODE = 0x03
    const val SUB_SET_COLOR_MODE = 0x04
    const val SUB_GET_2D3D = 0x05
    const val SUB_SET_2D3D = 0x06
    const val BRIGHTNESS_MIN = 1
    const val BRIGHTNESS_MAX = 10
    const val COLOR_MODE_MIN = 0
    const val COLOR_MODE_MAX = 2
    const val TWO_D = 1
    const val THREE_D = 2
    const val TWO_D3D_MIN = 1
    const val TWO_D3D_MAX = 3

    // IMU stream controls in group 0x03; mirrored from StarV's libsv_hid.so (sv_hid_set_imu_frequency).
    // Payload codes: 0 = 500 Hz, 7 = 200 Hz, 8 = 100 Hz, 9 = 50 Hz, 10 = 25 Hz, 11 = 12.5 Hz.
    const val SUB_SET_IMU_FREQUENCY = 0x05
    const val IMU_RATE_500_HZ = 0
    const val IMU_RATE_200_HZ = 7
    const val IMU_RATE_100_HZ = 8
    const val IMU_RATE_50_HZ = 9
    const val IMU_RATE_25_HZ = 10
    const val IMU_RATE_12_5_HZ = 11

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

    /**
     * Short command: header, 2-byte checksum over buf[3..6], length 6, group, sub-command,
     * one value byte, 0xFF tail, zero-padded to 64 bytes. Display commands verified live against XGG010C firmware.
     */
    private fun shortCommand(group: Int, sub: Int, value: Int = 0): ByteArray = ByteArray(PACKET_BYTES).also { p ->
        p[0] = HEADER.toByte()
        p[3] = 0x06
        p[4] = group.toByte()
        p[5] = sub.toByte()
        p[6] = value.toByte()
        p[7] = TAIL.toByte()
        val crc = checksum16(p, 3, 4)
        p[1] = (crc ushr 8).toByte()
        p[2] = crc.toByte()
    }

    private fun displayCommand(sub: Int, value: Int = 0): ByteArray =
        shortCommand(GROUP_DISPLAY, sub, value)

    /** Maps a requested rate to the firmware's discrete IMU rate code (highest tier at or below [hz]; 500 Hz otherwise). */
    fun imuFrequencyCode(hz: Float): Int = when {
        !hz.isFinite() || hz >= 500f -> IMU_RATE_500_HZ
        hz >= 200f -> IMU_RATE_200_HZ
        hz >= 100f -> IMU_RATE_100_HZ
        hz >= 50f -> IMU_RATE_50_HZ
        hz >= 25f -> IMU_RATE_25_HZ
        hz >= 12.5f -> IMU_RATE_12_5_HZ
        else -> IMU_RATE_500_HZ
    }

    /** 64-byte `sv_hid_set_imu_frequency(hz)` command; the glasses choose the next supported tier up. */
    fun setImuFrequency(hz: Float): ByteArray =
        shortCommand(GROUP_IMU, SUB_SET_IMU_FREQUENCY, imuFrequencyCode(hz))

    /** 64-byte `sv_hid_get_brightness_level()` command. Response byte[7] is the level 1..10. */
    fun getBrightness(): ByteArray = displayCommand(SUB_GET_BRIGHTNESS)

    /** 64-byte `sv_hid_set_brightness_level(level)` command; the glasses clamp 1..10. */
    fun setBrightness(level: Int): ByteArray =
        displayCommand(SUB_SET_BRIGHTNESS, level.coerceIn(BRIGHTNESS_MIN, BRIGHTNESS_MAX))

    /** 64-byte display style (colour mode) query; response byte[7] is the mode 0..3. */
    fun getColorMode(): ByteArray = displayCommand(SUB_GET_COLOR_MODE)

    /** 64-byte display style switch; 0..2 are the three advertised modes. */
    fun setColorMode(mode: Int): ByteArray =
        displayCommand(SUB_SET_COLOR_MODE, mode.coerceIn(COLOR_MODE_MIN, COLOR_MODE_MAX))

    /** 64-byte 2D/3D state query; response byte[7] is state 1..3 (1 = 2D, 2 = 3D). */
    fun get2D3D(): ByteArray = displayCommand(SUB_GET_2D3D)

    /** 64-byte 2D/3D state switch; firmware accepts 1..3. */
    fun set2D3D(state: Int): ByteArray =
        displayCommand(SUB_SET_2D3D, state.coerceIn(TWO_D3D_MIN, TWO_D3D_MAX))

    /** Parses a display response `42 xx xx 07 02 sub 00 value FF`; ignores request checksum (responses use another one). */
    private fun parseDisplayValue(p: ByteArray, size: Int, sub: Int): Int? {
        if (size < 8) return null
        fun u(i: Int) = p[i].toInt() and 0xFF
        if (u(0) != HEADER) return null
        if (u(4) != GROUP_DISPLAY || u(5) != sub || u(6) != 0) return null
        return u(7)
    }

    fun parseBrightness(p: ByteArray, size: Int): Int? =
        parseDisplayValue(p, size, SUB_GET_BRIGHTNESS)?.takeIf { it in BRIGHTNESS_MIN..BRIGHTNESS_MAX }

    fun parseColorMode(p: ByteArray, size: Int): Int? =
        parseDisplayValue(p, size, SUB_GET_COLOR_MODE)?.takeIf { it in COLOR_MODE_MIN..3 }

    fun parse2D3D(p: ByteArray, size: Int): Int? =
        parseDisplayValue(p, size, SUB_GET_2D3D)?.takeIf { it in TWO_D3D_MIN..TWO_D3D_MAX }

    /** Firmware 2D/3D state matching the Space's [view]: 3D side by side asks the glasses for 3D, flat 2D for 2D. */
    fun twoDThreeDFor(view: GlassesView): Int =
        if (view == GlassesView.SBS_3D) THREE_D else TWO_D

    /** Last display settings read from or written to the glasses. Null fields mean "not known yet". */
    data class DisplayState(
        val brightness: Int? = null,
        val colorMode: Int? = null,
        val twoDThreeD: Int? = null,
    ) {
        val complete: Boolean get() = brightness != null && colorMode != null && twoDThreeD != null

        fun mergedWith(other: DisplayState?): DisplayState = if (other == null) this else DisplayState(
            brightness = other.brightness ?: brightness,
            colorMode = other.colorMode ?: colorMode,
            twoDThreeD = other.twoDThreeD ?: twoDThreeD,
        )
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

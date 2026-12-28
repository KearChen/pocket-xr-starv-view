package com.hayeco.flipspaces.spatial

import android.content.Context
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.os.SystemClock
import com.hayeco.flipspaces.core.spatial.FramerCounts
import com.hayeco.flipspaces.core.spatial.ImuReport
import com.hayeco.flipspaces.core.spatial.StarVViewFramer
import com.hayeco.flipspaces.core.spatial.StarVViewProtocol
import com.hayeco.flipspaces.core.spatial.VitureAxes
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean

/**
 * StarV View (USB 2A45:2050, XGG010C) 3DoF IMU reader over Android's USB host API.
 *
 * Claims both vendor HID interfaces: interface 3 (control / ACK) and interface 4 (500 Hz IMU stream).
 * Sends `setImu(true)` + `openHidData(true)` to activate the 500 Hz float32 accel/gyro stream.
 */
class StarVViewLink private constructor(
    private val manager: UsbManager,
    private val device: UsbDevice,
    private val connection: UsbDeviceConnection,
    private val ctrl: UsbInterface,
    private val imu: UsbInterface,
    private val imuIn: UsbEndpoint,
    axes: VitureAxes,
    readTimeoutMs: Int,
) : VitureLink {
    private val framer = StarVViewFramer(axes)
    private val buf = ByteArray(maxOf(StarVViewProtocol.PACKET_BYTES, imuIn.maxPacketSize))
    private val ctrlBuf = ByteArray(StarVViewProtocol.PACKET_BYTES)
    private val ctrlIn: UsbEndpoint? = endpoint(ctrl, UsbConstants.USB_DIR_IN)
    private val ctrlOut: UsbEndpoint? = endpoint(ctrl, UsbConstants.USB_DIR_OUT)
    private val imuOut: UsbEndpoint? = endpoint(imu, UsbConstants.USB_DIR_OUT)
    private val timeoutMs = readTimeoutMs
    private val closed = AtomicBoolean(false)
    private val closeLock = Any()
    private val ctrlRunning = AtomicBoolean(true)
    private val writeLock = Any()
    private val stateLock = Any()
    @Volatile private var display = StarVViewProtocol.DisplayState()
    private var lastStartMs = 0L
    private var starts = 0
    private var dumped = 0
    private val ctrlThread: Thread

    init {
        // Poll the control IN endpoint continuously, like the kernel HID driver does. Android's synchronous
        // bulkTransfer only keeps one URB pending; the glasses queue several reports per command (debug text,
        // ACK, answer), so polling only inside read() loses them when the queue overruns.
        ctrlThread = Thread({
            ctrlIn?.let { ep ->
                while (ctrlRunning.get() && !closed.get()) {
                    val m = runCatching { connection.bulkTransfer(ep, ctrlBuf, ctrlBuf.size, 100) }.getOrDefault(-1)
                    if (m > 0) parseControl(ctrlBuf, m)
                }
            }
        }, "StarV-ctrl").apply {
            isDaemon = true
            start()
        }
    }

    override val label: String =
        "USB HID interfaces ${ctrl.id} and ${imu.id} of ${glassesName(device)} (StarV View 3DoF reader)"

    override var startLine: String = ""
        private set

    override var axes: VitureAxes
        get() = framer.axes
        set(value) {
            framer.axes = value
        }

    override val counts: FramerCounts get() = framer.counts
    override val noReportsHint: String = "StarV View sent no IMU reports after activation"
    override val clockLine: String get() = "start sent ${starts}x"

    private fun start() {
        val cmd1 = StarVViewProtocol.setImu(true)
        val cmd2 = StarVViewProtocol.openHidData(true)
        val ok1 = write(ctrl, ctrlOut, cmd1)
        SystemClock.sleep(30)
        val ok2 = write(ctrl, ctrlOut, cmd2)
        // Mirror the activation on the IMU interface as well if it has an OUT endpoint (safe no-op if ignored).
        if (!ok1 || !ok2) {
            write(imu, imuOut, cmd1)
            SystemClock.sleep(30)
            write(imu, imuOut, cmd2)
        }
        starts++
        lastStartMs = SystemClock.elapsedRealtime()
        // 200 Hz is plenty for 3DoF with the frame-time prediction, and cuts the 500 Hz USB wake-ups,
        // fusion and tremor work to 40 %. Set after openHidData so the firmware keeps it on this stream.
        val ok3 = write(ctrl, ctrlOut, StarVViewProtocol.setImuFrequency(IMU_RATE_HZ))
        startLine = "setImu=${ok1}, openHidData=${ok2}, imuRate=${IMU_RATE_HZ.toInt()}Hz=${ok3} on interface ${ctrl.id}"
        android.util.Log.i(TAG, "head tracking: StarV View $startLine")
        requestControlState()
    }

    /** Last display settings read from or written to the glasses. */
    fun displayState(): StarVViewProtocol.DisplayState = display

    /** Asks the glasses for brightness, colour mode and 2D/3D state. */
    fun requestControlState() {
        if (closed.get()) return
        val a = write(ctrl, ctrlOut, StarVViewProtocol.getBrightness())
        SystemClock.sleep(30)
        val b = write(ctrl, ctrlOut, StarVViewProtocol.getColorMode())
        SystemClock.sleep(30)
        val c = write(ctrl, ctrlOut, StarVViewProtocol.get2D3D())
        if (!a || !b || !c) {
            android.util.Log.w(TAG, "head tracking: StarV View display query write failed: $a $b $c")
        }
    }

    /** Writes brightness (1..10) and records it at once; the glasses log confirms the value. */
    fun setBrightness(level: Int): Boolean {
        if (closed.get()) return false
        val v = level.coerceIn(StarVViewProtocol.BRIGHTNESS_MIN, StarVViewProtocol.BRIGHTNESS_MAX)
        if (!write(ctrl, ctrlOut, StarVViewProtocol.setBrightness(v))) return false
        synchronized(stateLock) { display = display.copy(brightness = v) }
        write(ctrl, ctrlOut, StarVViewProtocol.getBrightness())
        return true
    }

    /** Writes colour mode (0..2) and records it at once. */
    fun setColorMode(mode: Int): Boolean {
        if (closed.get()) return false
        val v = mode.coerceIn(StarVViewProtocol.COLOR_MODE_MIN, StarVViewProtocol.COLOR_MODE_MAX)
        if (!write(ctrl, ctrlOut, StarVViewProtocol.setColorMode(v))) return false
        synchronized(stateLock) { display = display.copy(colorMode = v) }
        write(ctrl, ctrlOut, StarVViewProtocol.getColorMode())
        return true
    }

    /** Writes 2D/3D state (1..3; 1 = 2D, 2 = 3D) and records it at once. */
    fun set2D3D(state: Int): Boolean {
        if (closed.get()) return false
        val v = state.coerceIn(StarVViewProtocol.TWO_D3D_MIN, StarVViewProtocol.TWO_D3D_MAX)
        if (!write(ctrl, ctrlOut, StarVViewProtocol.set2D3D(v))) return false
        synchronized(stateLock) { display = display.copy(twoDThreeD = v) }
        write(ctrl, ctrlOut, StarVViewProtocol.get2D3D())
        return true
    }

    private fun parseControl(p: ByteArray, size: Int) {
        val brightness = StarVViewProtocol.parseBrightness(p, size)
        val colorMode = StarVViewProtocol.parseColorMode(p, size)
        val twoDThreeD = StarVViewProtocol.parse2D3D(p, size)
        if (brightness == null && colorMode == null && twoDThreeD == null) return
        synchronized(stateLock) {
            display = StarVViewProtocol.DisplayState(
                brightness = brightness ?: display.brightness,
                colorMode = colorMode ?: display.colorMode,
                twoDThreeD = twoDThreeD ?: display.twoDThreeD,
            )
        }
        val s = display
        android.util.Log.i(TAG, "head tracking: StarV View display state: brightness=${s.brightness} colorMode=${s.colorMode} 2D3D=${s.twoDThreeD}")
    }

    override fun read(out: ArrayList<ImuReport>): Int {
        out.clear()
        // Control responses and ACK/debug packets are drained by the dedicated ctrlReader thread.
        val n = connection.bulkTransfer(imuIn, buf, buf.size, timeoutMs)
        if (n < 0) {
            if (!(attached() && runCatching { manager.hasPermission(device) }.getOrDefault(false))) return -1
        } else if (n > 0) {
            if (dumped < DUMP_REPORTS) {
                dumped++
                val hex = buf.copyOf(minOf(n, 42)).joinToString(" ") { "%02x".format(it.toInt() and 0xFF) }
                val parsed = StarVViewProtocol.parse(buf, n)?.let { s ->
                    "; seq=${s.seq} accel=(%.3f,%.3f,%.3f) gyro=(%.4f,%.4f,%.4f) ts=%dus".format(
                        java.util.Locale.ROOT,
                        s.accel.x, s.accel.y, s.accel.z, s.gyro.x, s.gyro.y, s.gyro.z, s.timestampUs,
                    )
                } ?: "; non-IMU"
                android.util.Log.i(TAG, "head tracking: StarV report $dumped ($n bytes): $hex$parsed")
            }
            framer.append(buf, n, System.nanoTime(), out)
        }
        if (framer.counts.imu == 0L && SystemClock.elapsedRealtime() - lastStartMs > RESEND_MS) start()
        return maxOf(n, 0)
    }

    private fun write(intf: UsbInterface, out: UsbEndpoint?, packet: ByteArray): Boolean {
        synchronized(writeLock) {
            if (out != null && connection.bulkTransfer(out, packet, packet.size, COMMAND_TIMEOUT_MS) == packet.size) {
                return true
            }
            val n = connection.controlTransfer(0x21, 0x09, 0x0200, intf.id, packet, packet.size, COMMAND_TIMEOUT_MS)
            if (n != packet.size) {
                android.util.Log.w(TAG, "head tracking: StarV View write failed on interface ${intf.id}: ctrl n=$n")
            }
            return n == packet.size
        }
    }

    private fun attached(): Boolean =
        runCatching { manager.deviceList.values.any { it.deviceName == device.deviceName } }.getOrDefault(false)

    override fun close() {
        synchronized(closeLock) {
            if (!closed.compareAndSet(false, true)) return
            ctrlRunning.set(false)
            // Keep the reader's interrupt: when stop() interrupts a thread that is closing its link here, the
            // interrupt must still end its loop, not be swallowed by join() and let the old reader reconnect.
            try {
                ctrlThread.join(300)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
            }
            val wasCurrent = current === this
            if (wasCurrent) current = null
            // Only the link that still owns the glasses switches the stream off. A newer link has already sent
            // setImu(true); an old reader closing late must not send setImu(false) and kill the new stream.
            if (wasCurrent && attached()) {
                runCatching { write(ctrl, ctrlOut, StarVViewProtocol.openHidData(false)) }
                runCatching { write(ctrl, ctrlOut, StarVViewProtocol.setImu(false)) }
            }
            runCatching { connection.releaseInterface(ctrl) }
            runCatching { connection.releaseInterface(imu) }
            runCatching { connection.close() }
        }
    }

    companion object {
        private const val TAG = "HeadTracker"
        private const val COMMAND_TIMEOUT_MS = 300
        private const val RESEND_MS = 3_000L
        private const val DUMP_REPORTS = 5
        /** StarV View IMU rate requested from the firmware; 200 Hz is a supported tier (see StarVViewProtocol). */
        private const val IMU_RATE_HZ = 200f

        /** The open head-tracking link, so the Menu's display controls share its USB connection instead of fighting it. */
        @Volatile private var current: StarVViewLink? = null

        fun active(): StarVViewLink? = current?.takeIf { !it.closed.get() }

        fun find(context: Context): UsbDevice? = runCatching {
            VitureImuLink.manager(context).deviceList.values.firstOrNull {
                StarVViewProtocol.isStarV(it.vendorId, it.productId)
            }
        }.getOrNull()

        fun glassesName(device: UsbDevice): String =
            "%s (USB %04X:%04X)".format(
                java.util.Locale.ROOT,
                StarVViewProtocol.modelName(device.productId),
                device.vendorId,
                device.productId,
            )

        private fun endpoint(intf: UsbInterface, dir: Int): UsbEndpoint? =
            (0 until intf.endpointCount).map { intf.getEndpoint(it) }
                .firstOrNull { it.direction == dir && it.type == UsbConstants.USB_ENDPOINT_XFER_INT }

        fun open(context: Context, device: UsbDevice, axes: VitureAxes, readTimeoutMs: Int): StarVViewLink {
            val manager = VitureImuLink.manager(context)
            if (!manager.hasPermission(device)) throw IOException("no USB permission for ${glassesName(device)}")
            val hids = (0 until device.interfaceCount).map { device.getInterface(it) }
                .filter { it.interfaceClass == UsbConstants.USB_CLASS_HID }
            val ctrl = hids.firstOrNull { it.id == StarVViewProtocol.CTRL_INTERFACE }
                ?: hids.firstOrNull { endpoint(it, UsbConstants.USB_DIR_OUT) != null }
            val imu = hids.firstOrNull { it.id == StarVViewProtocol.IMU_INTERFACE && it !== ctrl }
                ?: hids.firstOrNull { it !== ctrl && endpoint(it, UsbConstants.USB_DIR_IN) != null }
            if (ctrl == null || imu == null) {
                throw IOException("StarV View needs two HID interfaces, found ${hids.size}")
            }
            val imuIn = endpoint(imu, UsbConstants.USB_DIR_IN)
                ?: throw IOException("StarV View HID interface ${imu.id} has no interrupt IN endpoint")
            val connection = manager.openDevice(device)
                ?: throw IOException("Android would not open ${glassesName(device)}")
            for (intf in listOf(ctrl, imu)) {
                if (!connection.claimInterface(intf, true)) {
                    runCatching { connection.releaseInterface(ctrl) }
                    connection.close()
                    throw IOException("could not claim StarV View HID interface ${intf.id}")
                }
            }
            val link = StarVViewLink(manager, device, connection, ctrl, imu, imuIn, axes, readTimeoutMs)
            current = link
            link.start()
            return link
        }
    }
}

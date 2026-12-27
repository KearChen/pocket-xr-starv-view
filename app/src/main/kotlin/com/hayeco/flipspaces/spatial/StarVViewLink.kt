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
    private var lastStartMs = 0L
    private var starts = 0
    private var dumped = 0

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
        startLine = "setImu=${ok1}, openHidData=${ok2} on interface ${ctrl.id}"
        android.util.Log.i(TAG, "head tracking: StarV View $startLine")
    }

    override fun read(out: ArrayList<ImuReport>): Int {
        out.clear()
        // Drain ACK packets from the control interface so they do not stall the pipe.
        ctrlIn?.let { connection.bulkTransfer(it, ctrlBuf, ctrlBuf.size, 1) }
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
        if (out != null && connection.bulkTransfer(out, packet, packet.size, COMMAND_TIMEOUT_MS) == packet.size) {
            return true
        }
        val n = connection.controlTransfer(0x21, 0x09, 0x0200, intf.id, packet, packet.size, COMMAND_TIMEOUT_MS)
        return n == packet.size
    }

    private fun attached(): Boolean =
        runCatching { manager.deviceList.values.any { it.deviceName == device.deviceName } }.getOrDefault(false)

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        if (attached()) {
            runCatching { write(ctrl, ctrlOut, StarVViewProtocol.openHidData(false)) }
            runCatching { write(ctrl, ctrlOut, StarVViewProtocol.setImu(false)) }
        }
        runCatching { connection.releaseInterface(ctrl) }
        runCatching { connection.releaseInterface(imu) }
        runCatching { connection.close() }
    }

    companion object {
        private const val TAG = "HeadTracker"
        private const val COMMAND_TIMEOUT_MS = 300
        private const val RESEND_MS = 3_000L
        private const val DUMP_REPORTS = 5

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
            link.start()
            return link
        }
    }
}

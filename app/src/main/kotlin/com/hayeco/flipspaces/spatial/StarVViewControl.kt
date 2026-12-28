package com.hayeco.flipspaces.spatial

import android.content.Context
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.os.SystemClock
import com.hayeco.flipspaces.core.spatial.StarVViewProtocol
import java.io.IOException

/**
 * Reads and writes StarV View display settings (brightness, colour mode, 2D/3D) over the glasses' HID control
 * interface 3. Commands verified live on XGG010C: reads answer `42 xx xx 07 02 sub 00 value FF`; the control
 * interface also carries ACK frames and firmware debug text, which [StarVViewProtocol.parseBrightness] and
 * friends ignore.
 *
 * While head tracking has [StarVViewLink] open, its USB connection is shared so controls work during a session
 * without fighting over interface 3. Otherwise (glasses plugged in, Space closed) a short-lived connection is
 * opened, the command sent and the answer read, then the interface released. Blocking: call off the main thread.
 */
object StarVViewControl {
    private const val TAG = "StarVViewControl"
    private const val TIMEOUT_MS = 450
    private const val SLICE_MS = 100
    private const val ACTIVE_STATE_WAIT_MS = 900L
    private const val AFTER_SET_MS = 40L

    fun find(context: Context): UsbDevice? = StarVViewLink.find(context)

    fun isPluggedIn(context: Context): Boolean = find(context) != null

    /** Reads brightness, colour mode and 2D/3D state from the plugged in glasses; unknown fields stay null. */
    fun readState(context: Context): StarVViewProtocol.DisplayState {
        activeLink()?.let { link ->
            if (!link.displayState().complete) {
                link.requestControlState()
                val deadline = SystemClock.elapsedRealtime() + ACTIVE_STATE_WAIT_MS
                while (SystemClock.elapsedRealtime() < deadline) {
                    if (link.displayState().complete) break
                    SystemClock.sleep(40)
                }
            }
            return link.displayState()
        }
        val device = find(context) ?: return StarVViewProtocol.DisplayState()
        return runCatching {
            withControl(context, device) { conn, ctrlId, outEp, inEp ->
                val brightness = query(conn, ctrlId, outEp, inEp, StarVViewProtocol.getBrightness()) { p, n ->
                    StarVViewProtocol.parseBrightness(p, n)
                }
                val colorMode = query(conn, ctrlId, outEp, inEp, StarVViewProtocol.getColorMode()) { p, n ->
                    StarVViewProtocol.parseColorMode(p, n)
                }
                val twoDThreeD = query(conn, ctrlId, outEp, inEp, StarVViewProtocol.get2D3D()) { p, n ->
                    StarVViewProtocol.parse2D3D(p, n)
                }
                StarVViewProtocol.DisplayState(brightness, colorMode, twoDThreeD)
            }
        }.getOrElse {
            android.util.Log.w(TAG, "StarV View display state read failed: ${it.message}")
            StarVViewProtocol.DisplayState()
        }
    }

    /** Sets brightness 1..10; returns the applied value, or null when it could not be sent. */
    fun setBrightness(context: Context, level: Int): Int? {
        val v = level.coerceIn(StarVViewProtocol.BRIGHTNESS_MIN, StarVViewProtocol.BRIGHTNESS_MAX)
        activeLink()?.let { link -> return if (link.setBrightness(v)) v else null }
        return writeTemp(context, StarVViewProtocol.setBrightness(v), StarVViewProtocol.getBrightness(), v) { p, n ->
            StarVViewProtocol.parseBrightness(p, n)
        }
    }

    /** Sets colour mode 0..2; returns the applied mode, or null when it could not be sent. */
    fun setColorMode(context: Context, mode: Int): Int? {
        val v = mode.coerceIn(StarVViewProtocol.COLOR_MODE_MIN, StarVViewProtocol.COLOR_MODE_MAX)
        activeLink()?.let { link -> return if (link.setColorMode(v)) v else null }
        return writeTemp(context, StarVViewProtocol.setColorMode(v), StarVViewProtocol.getColorMode(), v) { p, n ->
            StarVViewProtocol.parseColorMode(p, n)
        }
    }

    /** Sets 2D/3D state (1 = 2D, 2 = 3D, 3 = firmware's third state); returns the applied state or null. */
    fun set2D3D(context: Context, state: Int): Int? {
        val v = state.coerceIn(StarVViewProtocol.TWO_D3D_MIN, StarVViewProtocol.TWO_D3D_MAX)
        activeLink()?.let { link -> return if (link.set2D3D(v)) v else null }
        return writeTemp(context, StarVViewProtocol.set2D3D(v), StarVViewProtocol.get2D3D(), v) { p, n ->
            StarVViewProtocol.parse2D3D(p, n)
        }
    }

    private fun activeLink(): StarVViewLink? = StarVViewLink.active()

    private fun writeTemp(
        context: Context,
        setPacket: ByteArray,
        getPacket: ByteArray,
        expected: Int,
        parse: (ByteArray, Int) -> Int?,
    ): Int? {
        val device = find(context) ?: return null
        return runCatching {
            withControl(context, device) { conn, ctrlId, outEp, inEp ->
                if (!send(conn, ctrlId, outEp, setPacket)) return@withControl null
                SystemClock.sleep(AFTER_SET_MS)
                // Read back to confirm; a missed answer still counts as applied once the write was accepted.
                query(conn, ctrlId, outEp, inEp, getPacket, parse) ?: expected
            }
        }.getOrElse {
            android.util.Log.w(TAG, "StarV View display write failed: ${it.message}")
            null
        }
    }

    private fun <T> withControl(
        context: Context,
        device: UsbDevice,
        block: (UsbDeviceConnection, Int, UsbEndpoint?, UsbEndpoint) -> T,
    ): T {
        val manager = VitureImuLink.manager(context)
        if (!manager.hasPermission(device)) throw IOException("no USB permission for ${StarVViewLink.glassesName(device)}")
        val hids = (0 until device.interfaceCount).map { device.getInterface(it) }
            .filter { it.interfaceClass == UsbConstants.USB_CLASS_HID }
        val ctrl = hids.firstOrNull { it.id == StarVViewProtocol.CTRL_INTERFACE && endpoint(it, UsbConstants.USB_DIR_IN) != null }
            ?: hids.firstOrNull { endpoint(it, UsbConstants.USB_DIR_OUT) != null && endpoint(it, UsbConstants.USB_DIR_IN) != null }
            ?: throw IOException("no StarV View control HID interface on ${StarVViewLink.glassesName(device)}")
        val inEp = endpoint(ctrl, UsbConstants.USB_DIR_IN) ?: throw IOException("control interface ${ctrl.id} has no interrupt IN endpoint")
        val outEp = endpoint(ctrl, UsbConstants.USB_DIR_OUT)
        val connection = manager.openDevice(device) ?: throw IOException("Android would not open ${StarVViewLink.glassesName(device)}")
        try {
            if (!connection.claimInterface(ctrl, true)) throw IOException("could not claim StarV View HID interface ${ctrl.id}")
            try {
                return block(connection, ctrl.id, outEp, inEp)
            } finally {
                runCatching { connection.releaseInterface(ctrl) }
            }
        } finally {
            connection.close()
        }
    }

    private fun query(
        connection: UsbDeviceConnection,
        ctrlId: Int,
        outEp: UsbEndpoint?,
        inEp: UsbEndpoint,
        packet: ByteArray,
        parse: (ByteArray, Int) -> Int?,
    ): Int? {
        if (!send(connection, ctrlId, outEp, packet)) return null
        val buf = ByteArray(StarVViewProtocol.PACKET_BYTES)
        val deadline = SystemClock.elapsedRealtime() + TIMEOUT_MS
        while (true) {
            val left = (deadline - SystemClock.elapsedRealtime()).toInt()
            if (left <= 0) return null
            val n = connection.bulkTransfer(inEp, buf, buf.size, minOf(left, SLICE_MS))
            if (n > 0) parse(buf, n)?.let { return it }
        }
    }

    private fun send(connection: UsbDeviceConnection, ctrlId: Int, outEp: UsbEndpoint?, packet: ByteArray): Boolean {
        if (outEp != null && connection.bulkTransfer(outEp, packet, packet.size, TIMEOUT_MS) == packet.size) return true
        return connection.controlTransfer(0x21, 0x09, 0x0200, ctrlId, packet, packet.size, TIMEOUT_MS) == packet.size
    }

    private fun endpoint(intf: UsbInterface, direction: Int): UsbEndpoint? =
        (0 until intf.endpointCount).map { intf.getEndpoint(it) }
            .firstOrNull { it.direction == direction && it.type == UsbConstants.USB_ENDPOINT_XFER_INT }
}
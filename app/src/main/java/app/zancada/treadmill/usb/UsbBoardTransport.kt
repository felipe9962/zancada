package app.zancada.treadmill.usb

import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import app.zancada.treadmill.fitpro.BoardLink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.thread
import kotlin.concurrent.withLock

/** The bulk endpoints of the console's motor board ("iFIT-LargeX"), read on a thread of their own. */
class UsbBoardTransport(
    private val usb: UsbManager,
    private val log: (String) -> Unit,
) : BoardLink {
    private class Line(
        val connection: UsbDeviceConnection,
        val usbInterface: UsbInterface,
        val input: UsbEndpoint,
        val output: UsbEndpoint,
    )

    @Volatile private var line: Line? = null
    private var reader: Thread? = null
    private val writing = ReentrantLock()

    val isOpen: Boolean get() = line != null

    /** The board when it is plugged in. */
    fun find(): UsbDevice? = usb.deviceList.values.firstOrNull { it.vendorId == VENDOR_ID && it.productId == PRODUCT_ID }

    /** Claims [device] and hands every packet it sends to [onPacket], on the reader thread. */
    @Synchronized
    fun open(device: UsbDevice, onPacket: (ByteArray) -> Unit): Boolean {
        if (line != null) return true
        val usbInterface = (0 until device.interfaceCount).map(device::getInterface)
            .firstOrNull { it.interfaceClass == UsbConstants.USB_CLASS_VENDOR_SPEC }
            ?: return failed("no vendor interface")
        val endpoints = (0 until usbInterface.endpointCount).map(usbInterface::getEndpoint)
        val input = endpoints.firstOrNull { it.direction == UsbConstants.USB_DIR_IN } ?: return failed("no input endpoint")
        val output = endpoints.firstOrNull { it.direction == UsbConstants.USB_DIR_OUT } ?: return failed("no output endpoint")
        val connection = usb.openDevice(device) ?: return failed("cannot open the device")
        if (!connection.claimInterface(usbInterface, true)) {
            connection.close()
            return failed("cannot claim the interface")
        }
        val opened = Line(connection, usbInterface, input, output)
        line = opened
        reader = thread(name = "fitpro-reader", isDaemon = true) { read(opened, onPacket) }
        log("USB open")
        return true
    }

    @Synchronized
    fun close() {
        val closing = line ?: return
        line = null
        reader?.join(CLOSE_WAIT_MS)
        reader = null
        writing.withLock {
            closing.connection.releaseInterface(closing.usbInterface)
            closing.connection.close()
        }
        log("USB closed")
    }

    override suspend fun send(frame: ByteArray): Boolean = withContext(Dispatchers.IO) { writing.withLock { write(frame) } }

    /** Writes right away on the calling thread, for the crash handler; gives up rather than wait on another write. */
    fun sendNow(frame: ByteArray): Boolean {
        if (!writing.tryLock(EMERGENCY_LOCK_MS, TimeUnit.MILLISECONDS)) return false
        return try {
            write(frame)
        } finally {
            writing.unlock()
        }
    }

    private fun write(frame: ByteArray): Boolean {
        val current = line ?: return false
        return current.connection.bulkTransfer(current.output, frame, frame.size, WRITE_TIMEOUT_MS) == frame.size
    }

    private fun read(from: Line, onPacket: (ByteArray) -> Unit) = readPackets(
        isOpen = { line === from },
        read = { buffer -> from.connection.bulkTransfer(from.input, buffer, buffer.size, READ_TIMEOUT_MS) },
        onPacket = onPacket,
    )

    private fun failed(reason: String): Boolean {
        log("USB: $reason")
        return false
    }

    companion object {
        const val VENDOR_ID = 0x213C
        const val PRODUCT_ID = 3

        private const val READ_TIMEOUT_MS = 200
        private const val WRITE_TIMEOUT_MS = 1_000
        private const val CLOSE_WAIT_MS = 1_000L
        private const val EMERGENCY_LOCK_MS = 300L
    }
}

private const val PACKET_SIZE = 64
private const val FAILED_READ_REST_MS = 10L

/**
 * Reads packets while [isOpen], handing on each one that carries a frame. A dead connection fails
 * every read at once, so a failed read rests a moment before the next instead of spinning.
 */
internal fun readPackets(
    isOpen: () -> Boolean,
    read: (ByteArray) -> Int,
    onPacket: (ByteArray) -> Unit,
    rest: (Long) -> Unit = Thread::sleep,
) {
    val buffer = ByteArray(PACKET_SIZE)
    while (isOpen()) {
        val count = read(buffer)
        if (count < 0) rest(FAILED_READ_REST_MS)
        if (count > 1 && buffer[0].toInt() != 0) onPacket(buffer.copyOf(count))
    }
}

package app.zancada.treadmill.usb

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.util.Log
import app.zancada.treadmill.fitpro.BoardSession
import app.zancada.treadmill.fitpro.FitPro
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The console's motor board for the whole life of the process: finds it, asks once for the
 * permission to use it, claims it, and keeps one [BoardSession] across plugs and workouts.
 */
class ConsoleBoard(private val context: Context, private val scope: CoroutineScope) {
    private val usb = context.getSystemService(UsbManager::class.java)
    private val transport = UsbBoardTransport(usb) { Log.i(TAG, it) }
    val session = BoardSession(transport, scope) { Log.d(TAG, it) }
    private val connecting = Mutex()
    private var started = false

    /** True when the board is plugged in, whether or not it can be used yet. */
    val present: Boolean get() = transport.find() != null

    /** Listens for the board coming and going, and connects to it. Safe to call more than once. */
    @Synchronized
    fun start() {
        if (started) return
        started = true
        val filter = IntentFilter().apply {
            addAction(ACTION_PERMISSION)
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
        }
        context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        scope.launch { ensureOpen() }
    }

    /** Claims the board if needed and reads it. False when it cannot be used right now. */
    suspend fun ensureOpen(): Boolean = connecting.withLock {
        if (!transport.isOpen) {
            val device = transport.find()
            if (device == null) {
                session.disconnect("the board is not plugged in")
                return false
            }
            if (!usb.hasPermission(device)) {
                session.disconnect("no permission to use the board yet")
                requestPermission(device)
                return false
            }
            if (!withContext(Dispatchers.IO) { transport.open(device, session::receive) }) {
                session.disconnect("the board could not be claimed")
                return false
            }
        }
        session.ensureOpen()
    }

    private fun requestPermission(device: UsbDevice) {
        val intent = Intent(ACTION_PERMISSION).setPackage(context.packageName)
        // Mutable: the system adds the device and the answer to it.
        usb.requestPermission(device, PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_MUTABLE))
    }

    /** Pauses the belt right away, from any thread, without waiting for the session: for a crash. */
    fun pauseNow(): Boolean = transport.sendNow(FitPro.pause())

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (usbEventOf(intent)) {
                UsbEvent.CONNECT -> scope.launch { ensureOpen() }
                // The next workout asks again; asking now would bring the dialog straight back.
                UsbEvent.REFUSED -> Log.i(TAG, "permission to use the board refused")
                UsbEvent.UNPLUGGED -> {
                    session.disconnect("the board was unplugged")
                    // Closing waits for the reader, which is no work for the main thread. Under the
                    // lock, so a board plugged straight back in is opened only once this one is closed.
                    scope.launch(Dispatchers.IO) { connecting.withLock { transport.close() } }
                }
                null -> Unit
            }
        }
    }

    companion object {
        private const val TAG = "FitPro"
        internal const val ACTION_PERMISSION = "app.zancada.USB_PERMISSION"
    }
}

/** What a USB broadcast means for the board. */
internal enum class UsbEvent { CONNECT, REFUSED, UNPLUGGED }

/** Null for a broadcast about another device, or one that changes nothing for the board. */
internal fun usbEventOf(intent: Intent): UsbEvent? {
    val device = intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
    if (device != null && (device.vendorId != UsbBoardTransport.VENDOR_ID || device.productId != UsbBoardTransport.PRODUCT_ID)) return null
    return when (intent.action) {
        ConsoleBoard.ACTION_PERMISSION ->
            if (intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)) UsbEvent.CONNECT else UsbEvent.REFUSED
        UsbManager.ACTION_USB_DEVICE_ATTACHED -> UsbEvent.CONNECT
        UsbManager.ACTION_USB_DEVICE_DETACHED -> UsbEvent.UNPLUGGED
        else -> null
    }
}

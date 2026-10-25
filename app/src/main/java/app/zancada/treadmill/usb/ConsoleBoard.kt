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
        pauseOnCrash()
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

    /** The board keeps the belt going without the app, so a crash pauses it on the way out. */
    private fun pauseOnCrash() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { transport.sendNow(FitPro.pause()) }
            previous?.uncaughtException(thread, error)
        }
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val device = intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
            if (device != null && (device.vendorId != UsbBoardTransport.VENDOR_ID || device.productId != UsbBoardTransport.PRODUCT_ID)) return
            when (intent.action) {
                ACTION_PERMISSION, UsbManager.ACTION_USB_DEVICE_ATTACHED -> scope.launch { ensureOpen() }
                UsbManager.ACTION_USB_DEVICE_DETACHED -> {
                    transport.close()
                    session.disconnect("the board was unplugged")
                }
            }
        }
    }

    private companion object {
        const val TAG = "FitPro"
        const val ACTION_PERMISSION = "app.zancada.USB_PERMISSION"
    }
}

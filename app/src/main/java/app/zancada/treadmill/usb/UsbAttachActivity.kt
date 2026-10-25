package app.zancada.treadmill.usb

import android.app.Activity
import android.os.Bundle

/** Opened by the system when the board is plugged in (at every boot too): connects, then gets out of the way. */
class UsbAttachActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        TreadmillService.start(this)
        finish()
    }
}

package app.zancada.treadmill.usb

import android.app.Activity
import android.os.Bundle
import android.os.UserManager

/**
 * Opened by the system when the board is plugged in (at every boot too): connects, then gets out of
 * the way. At boot that happens before the user is unlocked, when the system has already granted the
 * permission and nothing else of Zancada can run yet; the home screen connects once it opens.
 */
class UsbAttachActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (getSystemService(UserManager::class.java).isUserUnlocked) TreadmillService.start(this)
        finish()
    }
}

package app.zancada.treadmill.usb

import android.content.Intent
import android.hardware.usb.UsbManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class UsbEventTest {
    @Test
    fun `a refused permission is not a reason to connect, so it is not asked for again`() {
        // Connecting without the permission asks for it, and the dialog came back after every Cancel.
        val refused = Intent(ConsoleBoard.ACTION_PERMISSION).putExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)

        assertEquals(UsbEvent.REFUSED, usbEventOf(refused))
    }

    @Test
    fun `a granted permission connects`() {
        val granted = Intent(ConsoleBoard.ACTION_PERMISSION).putExtra(UsbManager.EXTRA_PERMISSION_GRANTED, true)

        assertEquals(UsbEvent.CONNECT, usbEventOf(granted))
    }

    @Test
    fun `the board plugged in connects and unplugged lets it go`() {
        assertEquals(UsbEvent.CONNECT, usbEventOf(Intent(UsbManager.ACTION_USB_DEVICE_ATTACHED)))
        assertEquals(UsbEvent.UNPLUGGED, usbEventOf(Intent(UsbManager.ACTION_USB_DEVICE_DETACHED)))
    }

    @Test
    fun `any other broadcast changes nothing`() {
        assertNull(usbEventOf(Intent(Intent.ACTION_SCREEN_ON)))
    }
}

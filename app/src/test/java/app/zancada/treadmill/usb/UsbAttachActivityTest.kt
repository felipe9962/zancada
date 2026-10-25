package app.zancada.treadmill.usb

import android.app.Application
import android.content.ComponentName
import android.os.UserManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class UsbAttachActivityTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()

    @Test
    fun `the system can hand it the board before the user is unlocked`() {
        // The board shows up seconds before the unlock at every boot; an activity the system cannot
        // see then gets no permission, and Zancada has to ask with a dialog.
        // The int-flags overload: Robolectric does not answer the long one yet.
        @Suppress("DEPRECATION")
        val activity = app.packageManager.getActivityInfo(ComponentName(app, UsbAttachActivity::class.java), 0)

        assertTrue(activity.directBootAware)
    }

    @Test
    fun `before the unlock it only takes the permission and leaves`() {
        shadowOf(app.getSystemService(UserManager::class.java)).setUserUnlocked(false)

        val activity = Robolectric.buildActivity(UsbAttachActivity::class.java).create().get()

        assertTrue(activity.isFinishing)
        assertNull(shadowOf(app).nextStartedService)
    }

    @Test
    fun `once unlocked it connects to the board`() {
        val activity = Robolectric.buildActivity(UsbAttachActivity::class.java).create().get()

        assertTrue(activity.isFinishing)
        assertEquals(TreadmillService::class.java.name, shadowOf(app).nextStartedService.component?.className)
    }
}

package ro.smakeru.cgmglance.phone

import android.app.Application
import android.content.ComponentName
import android.content.pm.PackageManager
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import ro.smakeru.cgmglance.provider.linx.LinxNotificationListenerService
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class ListenerRepairTest {
    private val context = RuntimeEnvironment.getApplication()
    private val packages = context.packageManager
    private val component = ComponentName(context, LinxNotificationListenerService::class.java)
    private val now = 1_800_000_000_000L

    @Test
    fun `a forced rebind leaves the listener enabled`() {
        LinxNotificationListenerService.forceRebind(context)
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_ENABLED, packages.getComponentEnabledSetting(component))
    }

    @Test
    fun `a listener left switched off is switched back on`() {
        packages.setComponentEnabledSetting(
            component,
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.DONT_KILL_APP,
        )
        LinxNotificationListenerService.ensureEnabled(context)
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_ENABLED, packages.getComponentEnabledSetting(component))
    }

    @Test
    fun `an untouched listener keeps its manifest default`() {
        LinxNotificationListenerService.ensureEnabled(context)
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT, packages.getComponentEnabledSetting(component))
    }

    @Test
    fun `repair is due at first, then only after the interval`() {
        assertTrue(ListenerRepairPolicy.isDue(now, null))
        assertFalse(ListenerRepairPolicy.isDue(now, now - ListenerRepairPolicy.MIN_INTERVAL_MILLIS + 1))
        assertTrue(ListenerRepairPolicy.isDue(now, now - ListenerRepairPolicy.MIN_INTERVAL_MILLIS))
    }

    @Test
    fun `a last attempt from the future does not block repair`() {
        assertTrue(ListenerRepairPolicy.isDue(now, now + 60_000L))
    }
}

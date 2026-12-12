package ro.smakeru.cgmglance.provider.linx

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import ro.smakeru.cgmglance.phone.CgmGlanceApplication
import ro.smakeru.cgmglance.phone.SensorCapture
import ro.smakeru.cgmglance.provider.dexcom.DexcomNotificationParser
import ro.smakeru.cgmglance.provider.dexcom.DexcomNotificationReader
import ro.smakeru.cgmglance.provider.ottai.OttaiNotificationParser
import ro.smakeru.cgmglance.provider.ottai.OttaiNotificationReader

/**
 * One system permission for every sensor. Android's notification-access list uses the application
 * label, so two services in one APK can appear as indistinguishable "CGM Glance" switches.
 *
 * Keep the original LinX component name to preserve existing LinX grants on upgrade. This class
 * now belongs to the phone module, which can route to both providers without coupling them.
 * Only supported vendor packages reach a reader; unrelated notifications are not inspected.
 * Packages under [SensorCapture] are only recorded, and only while the user has capture on.
 */
class LinxNotificationListenerService : NotificationListenerService() {
    private val linx by lazy { LinxNotificationReader(applicationContext) }
    private val dexcom by lazy { DexcomNotificationReader(applicationContext) }
    private val ottai by lazy { OttaiNotificationReader(applicationContext) }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val pkg = sbn?.packageName ?: return
        // Recording does not replace reading: a supported vendor can still be captured to
        // diagnose a layout change after an update.
        if (pkg in SensorCapture.CAPTURED_PACKAGES) {
            (application as? CgmGlanceApplication)?.capture?.onNotification(sbn)
        }
        when (pkg) {
            in LinxNotificationParser.SUPPORTED_PACKAGES -> linx.onNotificationPosted(sbn)
            DexcomNotificationParser.SUPPORTED_PACKAGE -> dexcom.onNotificationPosted(sbn)
            OttaiNotificationParser.SUPPORTED_PACKAGE -> ottai.onNotificationPosted(sbn)
        }
    }

    override fun onListenerConnected() {
        connected = this
        replay()
    }

    override fun onListenerDisconnected() {
        connected = null
        Log.w(TAG, "listener disconnected, requesting rebind")
        requestRebind(ComponentName(this, LinxNotificationListenerService::class.java))
    }

    override fun onDestroy() {
        if (connected === this) connected = null
        super.onDestroy()
    }

    // Replay already visible readings after permission grants, upgrades and system rebinds.
    private fun replay() {
        runCatching { activeNotifications }.getOrNull()?.forEach { onNotificationPosted(it) }
    }

    companion object {
        private const val TAG = "CgmGlance/Notifications"

        @Volatile
        private var connected: LinxNotificationListenerService? = null

        /** Re-reads what is on screen now; a no-op while notification access is not granted. */
        fun replayActive() {
            connected?.replay()
        }

        /**
         * Makes the system bind this listener again while notification access stays granted.
         *
         * [requestRebind] alone only undoes an earlier unbind request; it does nothing for a
         * binding Android dropped or left dead. Switching the component off and on again is what
         * makes the system notice it, and the grant is kept because it belongs to the component
         * name, not to its enabled state.
         */
        fun forceRebind(context: Context) {
            val component = ComponentName(context, LinxNotificationListenerService::class.java)
            try {
                context.packageManager.setComponentEnabledSetting(
                    component,
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP,
                )
            } catch (e: RuntimeException) {
                Log.w(TAG, "could not switch the listener off: ${e.javaClass.simpleName}")
            } finally {
                // Never leave it off: a disabled listener reads nothing and survives restarts.
                ensureEnabled(context)
            }
            runCatching { requestRebind(component) }
        }

        /** Undoes a [forceRebind] that was cut short; called on every process start. */
        fun ensureEnabled(context: Context) {
            val component = ComponentName(context, LinxNotificationListenerService::class.java)
            runCatching {
                val packages = context.packageManager
                if (packages.getComponentEnabledSetting(component) ==
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                ) {
                    packages.setComponentEnabledSetting(
                        component,
                        PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                        PackageManager.DONT_KILL_APP,
                    )
                }
            }.onFailure { Log.w(TAG, "could not switch the listener on: ${it.javaClass.simpleName}") }
        }
    }
}

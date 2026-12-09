package ro.smakeru.cgmglance.provider.linx

import android.content.ComponentName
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
    }
}

package ro.smakeru.cgmglance.phone

import android.app.Notification
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Resources
import android.os.Build
import android.os.Bundle
import android.service.notification.StatusBarNotification
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.RemoteViews
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale

/**
 * Opt-in recorder for a CGM app this project cannot read yet, because nobody here owns the sensor.
 *
 * A tester who does own it switches this on, uses the vendor app as usual, and shares the file.
 * The file is the raw material for a parser: the notification exactly as Android hands it over,
 * and any glucose broadcast the vendor app sends that this app is allowed to receive.
 *
 * Boundaries, each deliberate:
 * - Only [CAPTURED_PACKAGES] are inspected. Every other notification is dropped before reading.
 * - Nothing is ever sent anywhere. The file leaves the phone only through the share sheet, by hand.
 * - Nothing captured is logged: the content is health data.
 * - Capturing never feeds the glucose pipeline. A capture is not a reading.
 */
class SensorCapture(
    private val context: Context,
    private val store: CaptureStore = CaptureStore(File(context.filesDir, "capture")),
) {
    @Volatile
    var enabled: Boolean = false
        private set

    private var receiver: BroadcastReceiver? = null

    /** Called once at start-up and whenever the user flips the switch. */
    @Synchronized
    fun setEnabled(value: Boolean) {
        enabled = value
        if (value) registerReceiver() else unregisterReceiver()
    }

    fun count(): Int = store.count()

    fun clear() = store.clear()

    /** Cheap rejection first: this is called for every notification on the device. */
    fun onNotification(sbn: StatusBarNotification?) {
        if (sbn == null || sbn.packageName !in CAPTURED_PACKAGES || !enabled) return
        val record =
            try {
                notificationRecord(sbn)
            } catch (error: RuntimeException) {
                // Malformed extras from another process must not take the listener down.
                Log.w(TAG, "notification capture failed: ${error.javaClass.simpleName}")
                return
            }
        store.append(record)
    }

    fun onBroadcast(intent: Intent) {
        if (!enabled) return
        val record =
            JSONObject()
                .put("kind", "broadcast")
                .put("capturedAt", System.currentTimeMillis())
                .put("action", intent.action)
                .put("package", intent.`package`)
                .put("extras", bundleToJson(intent.extras))
        store.append(record)
    }

    /** Text the tester shares: a header describing the phone, then one JSON object per line. */
    fun exportFile(): File {
        val target = File(context.cacheDir, "capture/cgm-glance-capture.txt")
        target.parentFile?.mkdirs()
        target.writeText(header().toString() + "\n" + store.readAll().joinToString("\n") + "\n")
        return target
    }

    private fun header(): JSONObject {
        val vendors = JSONObject()
        CAPTURED_PACKAGES.forEach { pkg ->
            vendors.put(pkg, installedVersion(pkg) ?: "not installed")
        }
        return JSONObject()
            .put("kind", "header")
            .put("app", "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            .put("android", Build.VERSION.SDK_INT)
            .put("device", "${Build.MANUFACTURER} ${Build.MODEL}")
            // The decimal separator a vendor app prints depends on it.
            .put("locale", Locale.getDefault().toLanguageTag())
            .put("exportedAt", System.currentTimeMillis())
            .put("vendors", vendors)
    }

    private fun installedVersion(pkg: String): String? =
        try {
            val info = context.packageManager.getPackageInfo(pkg, 0)
            @Suppress("DEPRECATION")
            val code = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()
            "${info.versionName} ($code)"
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }

    private fun notificationRecord(sbn: StatusBarNotification): JSONObject {
        val notification = sbn.notification
        val flags = notification.flags
        return JSONObject()
            .put("kind", "notification")
            .put("capturedAt", System.currentTimeMillis())
            .put("package", sbn.packageName)
            .put("postTime", sbn.postTime)
            .put("id", sbn.id)
            .put("tag", sbn.tag)
            .put("channelId", if (Build.VERSION.SDK_INT >= 26) notification.channelId else null)
            .put("category", notification.category)
            .put("when", notification.`when`)
            .put("group", notification.group)
            .put(
                "flags",
                JSONObject()
                    .put("ongoing", flags and Notification.FLAG_ONGOING_EVENT != 0)
                    .put("foregroundService", flags and Notification.FLAG_FOREGROUND_SERVICE != 0)
                    .put("groupSummary", flags and Notification.FLAG_GROUP_SUMMARY != 0)
                    .put("onlyAlertOnce", flags and Notification.FLAG_ONLY_ALERT_ONCE != 0)
                    .put("raw", flags),
            ).put("extras", bundleToJson(notification.extras))
            .put("contentView", remoteViewsToJson(notification.contentView, sbn.packageName))
            .put("bigContentView", remoteViewsToJson(notification.bigContentView, sbn.packageName))
            .put("headsUpContentView", remoteViewsToJson(notification.headsUpContentView, sbn.packageName))
    }

    /** The layout as a flat list of what a parser could read: ids, classes, visible text. */
    private fun remoteViewsToJson(
        views: RemoteViews?,
        vendorPackage: String,
    ): JSONObject? {
        if (views == null) return null
        val result = JSONObject().put("layoutId", views.layoutId)
        return try {
            val resources = context.packageManager.getResourcesForApplication(vendorPackage)
            result.put("layout", resourceName(resources, views.layoutId))
            val root = views.apply(context, FrameLayout(context))
            val items = JSONArray()
            collect(root, resources, items)
            result.put("views", items)
        } catch (error: Exception) {
            // Inflation can fail on vendor resources; record that it did, not why in detail.
            result.put("error", error.javaClass.simpleName)
        }
    }

    private fun collect(
        view: View,
        resources: Resources,
        into: JSONArray,
    ) {
        val text = (view as? TextView)?.text?.toString()
        val description = view.contentDescription?.toString()
        val id = if (view.id != View.NO_ID) resourceName(resources, view.id) else null
        if (id != null || !text.isNullOrBlank() || !description.isNullOrBlank()) {
            into.put(
                JSONObject()
                    .put("id", id)
                    .put("class", view.javaClass.simpleName)
                    .put("visible", view.visibility == View.VISIBLE)
                    .put("text", text)
                    .put("description", description),
            )
        }
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) collect(view.getChildAt(index), resources, into)
        }
    }

    private fun resourceName(
        resources: Resources,
        id: Int,
    ): String? =
        try {
            resources.getResourceEntryName(id)
        } catch (_: Resources.NotFoundException) {
            null
        }

    @Synchronized
    private fun registerReceiver() {
        if (receiver != null) return
        val created =
            object : BroadcastReceiver() {
                override fun onReceive(
                    context: Context,
                    intent: Intent,
                ) = onBroadcast(intent)
            }
        val filter = IntentFilter().apply { CAPTURED_ACTIONS.forEach(::addAction) }
        // Exported on purpose: the sender is another app. Only ever recorded, never trusted.
        if (Build.VERSION.SDK_INT >= 33) {
            context.registerReceiver(created, filter, Context.RECEIVER_EXPORTED)
        } else {
            context.registerReceiver(created, filter)
        }
        receiver = created
    }

    @Synchronized
    private fun unregisterReceiver() {
        receiver?.let { runCatching { context.unregisterReceiver(it) } }
        receiver = null
    }

    companion object {
        private const val TAG = "CgmGlance/Capture"

        const val OTTAI_PACKAGE = "com.ottai.seas"

        val CAPTURED_PACKAGES: Set<String> = setOf(OTTAI_PACKAGE)

        /**
         * What the Ottai app is known to send, from strings in its own build (1.53.2). It may
         * address them to AAPS and xDrip by package, in which case nothing arrives here; the
         * capture is how we find out.
         */
        val CAPTURED_ACTIONS: List<String> =
            listOf(
                "info.nightscout.androidaps.action.OTTAI_APP",
                "com.eveningoutpost.dexdrip.action.OTTAI_APP",
                "com.eveningoutpost.dexdrip.NS_EMULATOR",
                "cn.diyaps.sharing.OT_APP",
            )

        /** Long enough for a JSON history payload, short enough to keep the file shareable. */
        private const val MAX_VALUE_LENGTH = 16_000

        /** Every extra as text. Values that are not text are named by type, never serialised. */
        internal fun bundleToJson(bundle: Bundle?): JSONObject? {
            if (bundle == null) return null
            val result = JSONObject()
            val keys =
                try {
                    bundle.keySet().sorted()
                } catch (_: RuntimeException) {
                    return result.put("error", "unreadable bundle")
                }
            for (key in keys) {
                val value =
                    try {
                        @Suppress("DEPRECATION")
                        bundle.get(key)
                    } catch (error: RuntimeException) {
                        "<unreadable ${error.javaClass.simpleName}>"
                    }
                result.put(key, valueToJson(value))
            }
            return result
        }

        private fun valueToJson(value: Any?): Any =
            when (value) {
                null -> JSONObject.NULL
                is CharSequence -> value.toString().take(MAX_VALUE_LENGTH)
                is Boolean, is Int, is Long, is Double, is Float, is Short, is Byte -> value
                is Bundle -> bundleToJson(value) ?: JSONObject.NULL
                is Array<*> -> JSONArray(value.map { valueToJson(it) })
                is IntArray -> JSONArray(value.toList())
                is LongArray -> JSONArray(value.toList())
                is List<*> -> JSONArray(value.map { valueToJson(it) })
                else -> "<${value.javaClass.simpleName}>"
            }
    }
}

/**
 * The capture file: one JSON object per line, newest last, capped so it stays shareable.
 *
 * A record identical to the previous one from the same source, apart from its times, is skipped:
 * vendor apps repost an unchanged ongoing notification often, and duplicates only bury the
 * changes a parser needs to see.
 */
class CaptureStore(
    private val directory: File,
    private val maxRecords: Int = 200,
) {
    private val file get() = File(directory, "capture.jsonl")
    private val lastContent = mutableMapOf<String, String>()

    @Synchronized
    fun append(record: JSONObject) {
        val source = "${record.optString("kind")}:${record.optString("package")}:${record.optString("action")}"
        val content = contentOf(record)
        if (lastContent[source] == content) return
        lastContent[source] = content
        val lines = (readAll() + record.toString()).takeLast(maxRecords)
        directory.mkdirs()
        file.writeText(lines.joinToString("\n") + "\n")
        cachedCount = lines.size
    }

    @Synchronized
    fun readAll(): List<String> =
        if (file.exists()) file.readLines().filter { it.isNotBlank() } else emptyList()

    /** Polled by the settings screen on the main thread, so the file is read at most once. */
    @Synchronized
    fun count(): Int = cachedCount ?: readAll().size.also { cachedCount = it }

    @Synchronized
    fun clear() {
        lastContent.clear()
        file.delete()
        cachedCount = 0
    }

    private var cachedCount: Int? = null

    private fun contentOf(record: JSONObject): String {
        val copy = JSONObject(record.toString())
        TIME_FIELDS.forEach { copy.remove(it) }
        return copy.toString()
    }

    private companion object {
        val TIME_FIELDS = listOf("capturedAt", "postTime", "when")
    }
}

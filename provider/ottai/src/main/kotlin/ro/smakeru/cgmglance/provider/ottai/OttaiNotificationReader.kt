package ro.smakeru.cgmglance.provider.ottai

import android.app.Notification
import android.content.Context
import android.service.notification.StatusBarNotification
import android.util.Log

/**
 * Reads only Ottai's ongoing foreground notification, the one that carries the current value.
 *
 * Its alerts ("Signal Loss", highs, lows) are separate, non-ongoing notifications from another
 * channel. They are skipped without being reported as failures: a missing value there is normal,
 * and recording it would overwrite the diagnostic the status screen shows for real breakages.
 * No notification text, glucose values or unrelated package names are logged.
 */
class OttaiNotificationReader(
    context: Context,
) {
    private val parser = OttaiNotificationParser()
    private val extractor = RemoteViewsTextExtractor(context.applicationContext)

    fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn?.packageName != OttaiNotificationParser.SUPPORTED_PACKAGE) return
        val notification = sbn.notification ?: return
        if (notification.flags and Notification.FLAG_ONGOING_EVENT == 0) return
        if (notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        // Shown on the status screen when the notification is rejected; never logged.
        var seen = emptyList<String>()
        val result =
            try {
                val extras = notification.extras
                val title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()
                val text = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString()
                val views = notification.contentView?.let { extractor.extract(it, sbn.packageName) }.orEmpty()
                val bigViews = notification.bigContentView?.let { extractor.extract(it, sbn.packageName) }.orEmpty()
                seen = listOfNotNull(title, text) + (views + bigViews).map { "${it.id ?: "?"}: ${it.text}" }
                parser.parse(
                    title = title,
                    text = text,
                    contentViews = views,
                    bigContentViews = bigViews,
                    // System posting time; the parser may only move it earlier, never later.
                    postTimeMillis = sbn.postTime,
                )
            } catch (_: RuntimeException) {
                // Malformed extras from another process must not crash the listener.
                OttaiParseResult.Failure(OttaiParseFailure.NO_VALUE_FOUND)
            }
        when (result) {
            is OttaiParseResult.Success -> {
                OttaiProviderBus.sink?.onReading(result.reading, result.unit, result.usedFallback)
            }

            is OttaiParseResult.Failure -> {
                Log.w(TAG, "parse failed: ${result.reason}")
                OttaiProviderBus.sink?.onParseFailure(result.reason, seen)
            }
        }
    }

    private companion object {
        const val TAG = "CgmGlance/Ottai"
    }
}

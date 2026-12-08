package ro.smakeru.cgmglance.phone

import android.app.Application
import android.app.Notification
import android.content.Intent
import android.os.Process
import android.service.notification.StatusBarNotification
import org.json.JSONObject
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Invented values only: fixtures reproduce a format, never a real person's readings. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class SensorCaptureTest {
    private val context = RuntimeEnvironment.getApplication()
    private val directory = File(context.filesDir, "capture-test").apply { deleteRecursively() }
    private val capture = SensorCapture(context, CaptureStore(directory, maxRecords = 3))

    private fun notification(text: String) =
        Notification
            .Builder(context, "channel")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Glucose")
            .setContentText(text)
            .setOngoing(true)
            .build()

    private fun posted(
        pkg: String,
        text: String,
        postTime: Long = 1_800_000_000_000L,
    ) = StatusBarNotification(pkg, pkg, 1, null, 1000, 0, 0, notification(text), Process.myUserHandle(), postTime)

    @Test
    fun `nothing is recorded while capture is off`() {
        capture.onNotification(posted(SensorCapture.OTTAI_PACKAGE, "6.1 mmol/L"))
        assertEquals(0, capture.count())
    }

    @Test
    fun `other packages are never recorded`() {
        capture.setEnabled(true)
        capture.onNotification(posted("com.example.chat", "hello"))
        assertEquals(0, capture.count())
        capture.setEnabled(false)
    }

    @Test
    fun `ottai notification text and flags are recorded`() {
        capture.setEnabled(true)
        capture.onNotification(posted(SensorCapture.OTTAI_PACKAGE, "6.1 mmol/L"))
        capture.setEnabled(false)

        val record = JSONObject(CaptureStore(directory).readAll().single())
        assertEquals("notification", record.getString("kind"))
        assertEquals("6.1 mmol/L", record.getJSONObject("extras").getString(Notification.EXTRA_TEXT))
        assertTrue(record.getJSONObject("flags").getBoolean("ongoing"))
    }

    @Test
    fun `an unchanged repost is skipped but a new value is kept`() {
        capture.setEnabled(true)
        capture.onNotification(posted(SensorCapture.OTTAI_PACKAGE, "6.1 mmol/L", postTime = 1L))
        capture.onNotification(posted(SensorCapture.OTTAI_PACKAGE, "6.1 mmol/L", postTime = 2L))
        capture.onNotification(posted(SensorCapture.OTTAI_PACKAGE, "6.4 mmol/L", postTime = 3L))
        capture.setEnabled(false)
        assertEquals(2, capture.count())
    }

    @Test
    fun `the file keeps only the newest records`() {
        capture.setEnabled(true)
        (1..5).forEach { capture.onNotification(posted(SensorCapture.OTTAI_PACKAGE, "$it.0 mmol/L")) }
        capture.setEnabled(false)

        val texts =
            CaptureStore(directory).readAll().map {
                JSONObject(it).getJSONObject("extras").getString(Notification.EXTRA_TEXT)
            }
        assertEquals(listOf("3.0 mmol/L", "4.0 mmol/L", "5.0 mmol/L"), texts)
    }

    @Test
    fun `broadcast extras are recorded as text`() {
        capture.setEnabled(true)
        capture.onBroadcast(
            Intent(SensorCapture.CAPTURED_ACTIONS.first())
                .putExtra("collection", "entries")
                .putExtra("data", """[{"type":"sgv","sgv":110}]"""),
        )
        capture.setEnabled(false)

        val extras = JSONObject(CaptureStore(directory).readAll().single()).getJSONObject("extras")
        assertEquals("entries", extras.getString("collection"))
        assertEquals("""[{"type":"sgv","sgv":110}]""", extras.getString("data"))
    }

    @Test
    fun `the export starts with a header and clear empties it`() {
        capture.setEnabled(true)
        capture.onNotification(posted(SensorCapture.OTTAI_PACKAGE, "6.1 mmol/L"))
        capture.setEnabled(false)

        val lines = capture.exportFile().readLines().filter { it.isNotBlank() }
        assertEquals("header", JSONObject(lines.first()).getString("kind"))
        assertEquals(2, lines.size)

        capture.clear()
        assertEquals(0, capture.count())
    }
}

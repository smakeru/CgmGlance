package ro.smakeru.cgmglance.provider.ottai

import org.junit.jupiter.api.Test
import ro.smakeru.cgmglance.domain.glucose.GlucoseUnit
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Values and times are invented, never copied from real health data. The fixtures reproduce
 * only the format of Ottai 1.53.2's foreground notification: resource ids, unit label, the
 * "Update time" clock and the plain-text summary.
 */
class OttaiNotificationParserTest {
    private val parser = OttaiNotificationParser()
    private val zone: ZoneId = ZoneOffset.ofHours(8)

    private fun at(
        hour: Int,
        minute: Int,
        second: Int = 0,
    ) = LocalDateTime
        .of(2026, 12, 9, hour, minute, second)
        .atZone(zone)
        .toInstant()
        .toEpochMilli()

    private fun layout(
        value: String,
        unit: String = "mg/dL",
        time: String = "Update time: 9:05 pm",
    ) = listOf(
        OttaiTextView("time", time),
        OttaiTextView("glucose", value),
        OttaiTextView("glucoseUnit", unit),
    )

    private fun parse(
        text: String? = "123 mg/dL → · Update time: 9:05 pm",
        views: List<OttaiTextView> = layout("123"),
        posted: Long = at(21, 6, 2),
    ) = parser.parse(
        title = "Ottai",
        text = text,
        contentViews = views,
        bigContentViews = views,
        postTimeMillis = posted,
        zone = zone,
    )

    private fun failure(
        result: OttaiParseResult,
        reason: OttaiParseFailure,
    ) = assertEquals(reason, assertIs<OttaiParseResult.Failure>(result).reason)

    @Test
    fun `the captured layout parses, stamped with the displayed update time`() {
        val result = assertIs<OttaiParseResult.Success>(parse())
        assertEquals(123, result.reading.mgdl)
        assertEquals(GlucoseUnit.MG_DL, result.unit)
        assertEquals(false, result.usedFallback)
        assertEquals(at(21, 5), result.reading.timestampMillis)
    }

    @Test
    fun `a stale value reposted after signal loss keeps its old time`() {
        // The vendor reposts the last value, without an arrow, long after it was measured.
        val result =
            assertIs<OttaiParseResult.Success>(
                parse(
                    text = "123 mg/dL · Update time: 12:30 pm",
                    views = layout("123", time = "Update time: 12:30 pm"),
                    posted = at(13, 24, 28),
                ),
            )
        assertEquals(at(12, 30), result.reading.timestampMillis)
    }

    @Test
    fun `the displayed time never makes a reading fresher than its posting`() {
        val posted = at(21, 4, 30)
        val result = assertIs<OttaiParseResult.Success>(parse(posted = posted))
        // 9:05 shown at 9:04:30 is within tolerance of the clock; the posting time wins.
        assertEquals(posted, result.reading.timestampMillis)
    }

    @Test
    fun `a time ahead of the posting clock is read as the previous day`() {
        val result =
            assertIs<OttaiParseResult.Success>(
                parse(
                    text = "123 mg/dL → · Update time: 11:55 pm",
                    views = layout("123", time = "Update time: 11:55 pm"),
                    posted = at(0, 2),
                ),
            )
        assertEquals(at(23, 55) - 24 * 3_600_000L, result.reading.timestampMillis)
    }

    @Test
    fun `twelve and twenty four hour clocks are both understood`() {
        assertEquals(0, parser.clockTime("Update time: 12:05 am")?.hour)
        assertEquals(12, parser.clockTime("Update time: 12:05 pm")?.hour)
        assertEquals(13, parser.clockTime("Update time: 1:20 PM")?.hour)
        assertEquals(13, parser.clockTime("Aktualisiert: 13:20")?.hour)
        assertEquals(9, parser.clockTime("9:05 a.m.")?.hour)
        assertEquals(null, parser.clockTime("Update time: 25:61"))
        assertEquals(null, parser.clockTime("no clock here"))
    }

    @Test
    fun `without a readable clock the posting time is used and flagged`() {
        val posted = at(21, 6, 2)
        val result =
            assertIs<OttaiParseResult.Success>(
                parse(text = "123 mg/dL →", views = layout("123", time = "gerade eben"), posted = posted),
            )
        assertEquals(posted, result.reading.timestampMillis)
        assertTrue(result.usedFallback)
    }

    @Test
    fun `plain text alone still parses, flagged as fallback`() {
        val result = assertIs<OttaiParseResult.Success>(parse(views = emptyList()))
        assertEquals(123, result.reading.mgdl)
        assertTrue(result.usedFallback)
    }

    @Test
    fun `mmol per litre with either decimal separator`() {
        for (value in listOf("6.8", "6,8")) {
            val result =
                assertIs<OttaiParseResult.Success>(
                    parse(text = "$value mmol/L → · Update time: 9:05 pm", views = layout(value, "mmol/L")),
                )
            assertEquals(GlucoseUnit.MMOL_L, result.unit)
            assertEquals(123, result.reading.mgdl)
        }
    }

    @Test
    fun `layout and text must agree`() {
        failure(parse(text = "124 mg/dL → · Update time: 9:05 pm"), OttaiParseFailure.AMBIGUOUS_READING)
    }

    @Test
    fun `a placeholder instead of a number is no current reading`() {
        for (placeholder in listOf("--", "LO", "HI")) {
            failure(
                parse(text = "$placeholder mg/dL · Update time: 9:05 pm", views = layout(placeholder)),
                OttaiParseFailure.NO_CURRENT_READING,
            )
        }
    }

    @Test
    fun `a missing unit is refused, never inferred`() {
        failure(
            parse(text = "123 → · Update time: 9:05 pm", views = layout("123", unit = "")),
            OttaiParseFailure.UNIT_MISSING,
        )
    }

    @Test
    fun `implausible values are refused`() {
        failure(
            parse(text = "900 mg/dL ↑ · Update time: 9:05 pm", views = layout("900")),
            OttaiParseFailure.VALUE_IMPLAUSIBLE,
        )
        failure(
            parse(text = "123.5 mg/dL → · Update time: 9:05 pm", views = layout("123.5")),
            OttaiParseFailure.VALUE_IMPLAUSIBLE,
        )
    }

    @Test
    fun `the clock is never mistaken for the value`() {
        failure(
            parse(text = "Update time: 9:05 pm", views = listOf(OttaiTextView("time", "Update time: 9:05 pm"))),
            OttaiParseFailure.UNIT_MISSING,
        )
    }

    @Test
    fun `an invalid posting time is refused`() {
        failure(parse(posted = 0L), OttaiParseFailure.INVALID_TIMESTAMP)
    }
}

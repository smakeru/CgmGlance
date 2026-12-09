package ro.smakeru.cgmglance.provider.ottai

import ro.smakeru.cgmglance.domain.glucose.GlucoseConversion
import ro.smakeru.cgmglance.domain.glucose.GlucoseReading
import ro.smakeru.cgmglance.domain.glucose.GlucoseUnit
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

/** Plain text only; no Android types. */
data class OttaiTextView(
    val id: String?,
    val text: String,
)

enum class OttaiParseFailure {
    NO_VALUE_FOUND,
    UNIT_MISSING,
    VALUE_IMPLAUSIBLE,
    AMBIGUOUS_READING,
    NO_CURRENT_READING,
    INVALID_TIMESTAMP,
}

sealed interface OttaiParseResult {
    data class Success(
        val reading: GlucoseReading,
        val unit: GlucoseUnit,
        /**
         * True when the verified layout fields were missing and only the plain text was read, or
         * when no displayed update time was found and the reading carries the posting time.
         */
        val usedFallback: Boolean,
    ) : OttaiParseResult

    data class Failure(
        val reason: OttaiParseFailure,
    ) : OttaiParseResult
}

/**
 * Ottai 1.53.2 foreground notification, from a tester's capture (layout
 * `cgm_foreground_small_value`, channel `Noti_Channel_Foreground`):
 *
 * - views `glucose` ("110") and `glucoseUnit` ("mg/dL"), and `time` ("Update time: 10:15 am");
 * - plain text "110 mg/dL → · Update time: 10:15 am" in `EXTRA_TEXT`.
 *
 * Every representation present must agree on value and unit, or the reading is refused. The unit
 * is read, never inferred.
 *
 * **Timestamp.** The project rule is to stamp readings with the system posting time, never with
 * displayed text. Ottai breaks the assumption behind that rule: after a signal loss it reposts
 * its last value, with its old update time, as a brand-new notification. Stamped with the posting
 * time, a reading an hour old would be shown as current. So the displayed clock time is used, but
 * only ever to make a reading *older*: the timestamp is the earlier of the posting time and the
 * displayed update time. A misread clock therefore errs towards "stale", never towards "fresh".
 * When no clock time can be read the posting time is used and the result is flagged as fallback.
 */
class OttaiNotificationParser {
    fun parse(
        title: String? = null,
        text: String? = null,
        contentViews: List<OttaiTextView> = emptyList(),
        bigContentViews: List<OttaiTextView> = emptyList(),
        postTimeMillis: Long,
        zone: ZoneId = ZoneId.systemDefault(),
    ): OttaiParseResult {
        if (postTimeMillis <= 0L) return failure(OttaiParseFailure.INVALID_TIMESTAMP)
        val plain = text?.let(::normalise).orEmpty()

        val layouts = listOf(contentViews, bigContentViews).filter { it.isNotEmpty() }
        // A layout showing a placeholder instead of a number ("--", "LO", "HI") has no reading.
        if (layouts.any { views -> field(views, ID_VALUE)?.let { !numeric.matches(it) } == true }) {
            return failure(OttaiParseFailure.NO_CURRENT_READING)
        }
        val fromLayouts = layouts.mapNotNull(::layoutCandidate)
        val fromText = textCandidate(plain)
        val distinct = (fromLayouts + listOfNotNull(fromText)).distinct()
        if (distinct.size > 1) return failure(OttaiParseFailure.AMBIGUOUS_READING)
        val candidate =
            distinct.singleOrNull()
                ?: return failure(
                    if (unit.containsMatchIn(plain) || layouts.any { field(it, ID_UNIT) != null }) {
                        OttaiParseFailure.NO_VALUE_FOUND
                    } else {
                        OttaiParseFailure.UNIT_MISSING
                    },
                )

        val mgdl =
            when (candidate.unit) {
                GlucoseUnit.MG_DL -> candidate.value
                GlucoseUnit.MMOL_L -> candidate.value * GlucoseConversion.MG_DL_PER_MMOL_L
            }
        // Checked before rounding/conversion: rounding must not rescue an out-of-range input.
        if (!mgdl.isFinite() || mgdl < GlucoseReading.MIN_PLAUSIBLE_MGDL ||
            mgdl > GlucoseReading.MAX_PLAUSIBLE_MGDL ||
            (candidate.unit == GlucoseUnit.MG_DL && candidate.value % 1.0 != 0.0)
        ) {
            return failure(OttaiParseFailure.VALUE_IMPLAUSIBLE)
        }
        val canonical =
            when (candidate.unit) {
                GlucoseUnit.MG_DL -> candidate.value.toInt()
                GlucoseUnit.MMOL_L -> GlucoseConversion.mmolToMgdl(candidate.value)
            }

        val clockTexts = layouts.mapNotNull { field(it, ID_TIME) } + plain
        val displayed = clockTexts.firstNotNullOfOrNull(::clockTime)
        val timestamp =
            displayed
                ?.let { minOf(postTimeMillis, resolve(it, postTimeMillis, zone)) }
                ?: postTimeMillis

        val reading =
            GlucoseReading.create(canonical, timestamp)
                ?: return failure(OttaiParseFailure.VALUE_IMPLAUSIBLE)
        return OttaiParseResult.Success(
            reading = reading,
            unit = candidate.unit,
            usedFallback = fromLayouts.isEmpty() || displayed == null,
        )
    }

    private data class Candidate(
        val value: Double,
        val unit: GlucoseUnit,
    )

    private fun field(
        views: List<OttaiTextView>,
        id: String,
    ): String? =
        views
            .filter { it.id == id }
            .map { normalise(it.text) }
            .filter(String::isNotBlank)
            .distinct()
            .singleOrNull()

    private fun layoutCandidate(views: List<OttaiTextView>): Candidate? {
        val value = field(views, ID_VALUE) ?: return null
        val label = field(views, ID_UNIT) ?: return null
        if (!numeric.matches(value) || !unit.matches(label)) return null
        return candidate(value, label)
    }

    /** Only a reading at the very start of the text; never a number found elsewhere in prose. */
    private fun textCandidate(text: String): Candidate? =
        leadingReading.find(text)?.let { candidate(it.groupValues[1], it.groupValues[2]) }

    private fun candidate(
        number: String,
        label: String,
    ): Candidate? {
        val value = number.replace(',', '.').toDoubleOrNull() ?: return null
        val resolved =
            when (label.lowercase().filterNot(Char::isWhitespace)) {
                "mg/dl" -> GlucoseUnit.MG_DL
                "mmol/l" -> GlucoseUnit.MMOL_L
                else -> return null
            }
        return Candidate(value, resolved)
    }

    /** "10:15 am", "1:20 PM", "13:20". Null when absent or not a valid time of day. */
    internal fun clockTime(text: String): LocalTime? {
        val match = clock.find(text) ?: return null
        val hour = match.groupValues[1].toInt()
        val minute = match.groupValues[2].toInt()
        if (minute > 59) return null
        val meridiem = match.groupValues[3].lowercase()
        val hour24 =
            when (meridiem) {
                "" -> hour.takeIf { it in 0..23 }
                "a" -> hour.takeIf { it in 1..12 }?.rem(12)
                else -> hour.takeIf { it in 1..12 }?.let { it % 12 + 12 }
            } ?: return null
        return LocalTime.of(hour24, minute)
    }

    /**
     * The most recent moment, at or before posting, whose local clock reads [time]. A display
     * ahead of the posting time by more than the tolerance is taken to mean the previous day.
     */
    private fun resolve(
        time: LocalTime,
        postTimeMillis: Long,
        zone: ZoneId,
    ): Long {
        val posted = Instant.ofEpochMilli(postTimeMillis).atZone(zone)
        var candidate = posted.with(time).withSecond(0).withNano(0)
        if (candidate.toInstant().toEpochMilli() > postTimeMillis + CLOCK_TOLERANCE_MILLIS) {
            candidate = candidate.minusDays(1)
        }
        return candidate.toInstant().toEpochMilli()
    }

    private fun failure(reason: OttaiParseFailure) = OttaiParseResult.Failure(reason)

    companion object {
        /** Exact Ottai international package; the Chinese build is a different app. */
        const val SUPPORTED_PACKAGE = "com.ottai.seas"
        val SUPPORTED_PACKAGES: Set<String> = setOf(SUPPORTED_PACKAGE)

        private const val ID_VALUE = "glucose"
        private const val ID_UNIT = "glucoseUnit"
        private const val ID_TIME = "time"

        /** A displayed minute may run slightly ahead of the posting clock; never more. */
        private const val CLOCK_TOLERANCE_MILLIS = 2 * 60_000L

        private fun normalise(raw: String): String =
            raw
                .replace("⁠", "")
                .replace(' ', ' ')
                .replace(' ', ' ')
                .trim()

        private const val NUMBER = "[0-9]+(?:[.,][0-9]+)?"
        private const val UNIT = "(?:mg\\s*/\\s*dL|mmol\\s*/\\s*L)"
        private val numeric = Regex(NUMBER)
        private val unit = Regex(UNIT, RegexOption.IGNORE_CASE)
        private val leadingReading = Regex("^($NUMBER)\\s*($UNIT)", RegexOption.IGNORE_CASE)
        private val clock =
            Regex("\\b([0-9]{1,2}):([0-9]{2})(?:\\s*([ap])\\.?\\s*m\\b\\.?)?", RegexOption.IGNORE_CASE)
    }
}

package ro.smakeru.cgmglance.phone

import android.content.Context
import ro.smakeru.cgmglance.domain.glucose.DeltaCalculator
import ro.smakeru.cgmglance.domain.glucose.GlucoseUnit
import ro.smakeru.cgmglance.domain.glucose.RangeThresholds

/**
 * The user's target range and preferred unit.
 *
 * Unlike the freshness thresholds, these are genuinely theirs to set: a target range is a
 * personal clinical decision. Freshness is a protection mechanism and stays fixed.
 *
 * Anything unreadable falls back to the standard range rather than refusing to load. A malformed
 * preference should cost the user their customisation, not their glucose display.
 */
class PhonePreferencesStore(
    context: Context,
) {
    private val prefs =
        context.applicationContext.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)

    fun loadSource(): GlucoseSource = GlucoseSource.fromStored(prefs.getString(KEY_SOURCE, null))

    fun saveSource(source: GlucoseSource) {
        prefs.edit().putString(KEY_SOURCE, source.name).commit()
    }

    fun loadThresholds(): RangeThresholds {
        val defaults = RangeThresholds.default
        val high = prefs.getInt(KEY_HIGH, defaults.highMgdl)
        return RangeThresholds.create(
            urgentLowMgdl = prefs.getInt(KEY_URGENT_LOW, defaults.urgentLowMgdl),
            lowMgdl = prefs.getInt(KEY_LOW, defaults.lowMgdl),
            highMgdl = high,
            // Absent for anyone upgrading from 1.1; derived so their custom high is kept.
            veryHighMgdl = prefs.getInt(KEY_VERY_HIGH, RangeThresholds.defaultVeryHighFor(high)),
        ) ?: defaults
    }

    fun loadUnit(): GlucoseUnit =
        prefs.getString(KEY_UNIT, null)?.let { name ->
            GlucoseUnit.entries.firstOrNull { it.name == name }
        } ?: GlucoseUnit.MG_DL

    /**
     * Writes both together.
     *
     * `commit` rather than `apply`: this runs from a user action, not a hot path, and the value
     * is immediately handed to the watch. Losing the write while the watch already has the new
     * range would leave the two disagreeing until the next edit.
     */
    fun save(
        thresholds: RangeThresholds,
        unit: GlucoseUnit,
    ) {
        prefs
            .edit()
            .putInt(KEY_URGENT_LOW, thresholds.urgentLowMgdl)
            .putInt(KEY_LOW, thresholds.lowMgdl)
            .putInt(KEY_HIGH, thresholds.highMgdl)
            .putInt(KEY_VERY_HIGH, thresholds.veryHighMgdl)
            .putString(KEY_UNIT, unit.name)
            .commit()
    }

    /**
     * Whether to export, and how often.
     *
     * A stored interval outside the permitted bounds falls back to the whole default rather than
     * being clamped. The bounds can tighten in a later version, and quietly honouring a value
     * this build considers unsafe would be worse than returning to a cadence known to be sane.
     */
    fun loadHealthExportSettings(): HealthExportSettings {
        val defaults = HealthExportSettings.default
        return HealthExportSettings.create(
            enabled = prefs.getBoolean(KEY_HEALTH_ENABLED, defaults.enabled),
            intervalMinutes = prefs.getInt(KEY_HEALTH_INTERVAL, defaults.intervalMinutes),
        ) ?: defaults
    }

    /** `commit`, for the same reason [save] uses it: this runs from a user action, not a hot path. */
    fun saveHealthExportSettings(settings: HealthExportSettings) {
        prefs
            .edit()
            .putBoolean(KEY_HEALTH_ENABLED, settings.enabled)
            .putInt(KEY_HEALTH_INTERVAL, settings.intervalMinutes)
            .commit()
    }

    /**
     * Reading timestamp of the last value exported to Health Connect, or `null` if none.
     *
     * Persisted rather than held in memory so that a restart — which on this app can happen
     * whenever Android reclaims it — resumes the fifteen minute cadence instead of writing
     * again straight away.
     */
    fun loadLastHealthWriteMillis(): Long? = prefs.getLong(KEY_LAST_HEALTH_WRITE, 0L).takeIf { it > 0L }

    /**
     * `apply` rather than `commit`: this runs on the write path, and the cost of losing it in a
     * crash is one extra glucose record, not a wrong one.
     */
    fun saveLastHealthWriteMillis(millis: Long) {
        prefs.edit().putLong(KEY_LAST_HEALTH_WRITE, millis).apply()
    }

    fun loadDeltaIntervalMinutes(): Int {
        val stored = prefs.getInt(KEY_DELTA_INTERVAL_MINUTES, DeltaCalculator.DEFAULT_INTERVAL_MINUTES)
        return if (stored in DeltaCalculator.MIN_INTERVAL_MINUTES..DeltaCalculator.MAX_INTERVAL_MINUTES) {
            stored
        } else {
            DeltaCalculator.DEFAULT_INTERVAL_MINUTES
        }
    }

    fun saveDeltaIntervalMinutes(minutes: Int) {
        val valid = minutes.coerceIn(DeltaCalculator.MIN_INTERVAL_MINUTES, DeltaCalculator.MAX_INTERVAL_MINUTES)
        prefs.edit().putInt(KEY_DELTA_INTERVAL_MINUTES, valid).commit()
    }

    /** Off unless the user turns it on; see [SensorCapture]. */
    fun loadCaptureEnabled(): Boolean = prefs.getBoolean(KEY_CAPTURE_ENABLED, false)

    fun saveCaptureEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CAPTURE_ENABLED, enabled).commit()
    }

    /** Persisted so a restart cannot turn the repair into a loop; see [ListenerRepairPolicy]. */
    fun loadLastListenerRepairMillis(): Long? = prefs.getLong(KEY_LAST_LISTENER_REPAIR, 0L).takeIf { it > 0L }

    fun saveLastListenerRepairMillis(millis: Long) {
        prefs.edit().putLong(KEY_LAST_LISTENER_REPAIR, millis).apply()
    }

    private companion object {
        const val FILE_NAME = "cgm_glance_prefs"
        const val KEY_LAST_LISTENER_REPAIR = "lastListenerRepairMillis"
        const val KEY_CAPTURE_ENABLED = "sensorCaptureEnabled"
        const val KEY_DELTA_INTERVAL_MINUTES = "deltaIntervalMinutes"
        const val KEY_LAST_HEALTH_WRITE = "lastHealthWriteMillis"
        const val KEY_HEALTH_ENABLED = "healthExportEnabled"
        const val KEY_HEALTH_INTERVAL = "healthExportIntervalMinutes"
        const val KEY_URGENT_LOW = "urgentLowMgdl"
        const val KEY_LOW = "lowMgdl"
        const val KEY_HIGH = "highMgdl"
        const val KEY_VERY_HIGH = "veryHighMgdl"
        const val KEY_UNIT = "unit"
        const val KEY_SOURCE = "glucoseSource"
    }
}

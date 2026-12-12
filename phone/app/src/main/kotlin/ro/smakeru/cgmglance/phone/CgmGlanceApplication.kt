package ro.smakeru.cgmglance.phone

import android.app.Application
import android.content.Context
import android.util.Log
import ro.smakeru.cgmglance.domain.glucose.GlucoseReading
import ro.smakeru.cgmglance.domain.glucose.GlucoseUnit
import ro.smakeru.cgmglance.domain.glucose.RangeThresholds
import ro.smakeru.cgmglance.domain.time.Clock
import ro.smakeru.cgmglance.provider.dexcom.DexcomParseFailure
import ro.smakeru.cgmglance.provider.dexcom.DexcomProviderBus
import ro.smakeru.cgmglance.provider.dexcom.DexcomReadingSink
import ro.smakeru.cgmglance.provider.linx.LinxNotificationListenerService
import ro.smakeru.cgmglance.provider.linx.LinxParseFailure
import ro.smakeru.cgmglance.provider.linx.LinxProviderBus
import ro.smakeru.cgmglance.provider.linx.LinxReadingSink
import ro.smakeru.cgmglance.provider.ottai.OttaiParseFailure
import ro.smakeru.cgmglance.provider.ottai.OttaiProviderBus
import ro.smakeru.cgmglance.provider.ottai.OttaiReadingSink
import ro.smakeru.cgmglance.sync.PrefsPayload

/** Wires the small object graph, including both readers behind one Android-created listener. */
class CgmGlanceApplication : Application() {
    private val clock = Clock { System.currentTimeMillis() }
    private val ingestionLock = Any()

    private lateinit var sources: PhoneGlucoseSources
    private lateinit var sender: WatchSyncSender

    /** Read by the status screen and by the watchdog. Set up before anything can ask for it. */
    lateinit var statusSource: PhoneStatusSource
        private set

    lateinit var notifier: AppStateNotifier
        private set

    private lateinit var watchdog: SilenceWatchdog

    /** Opt-in recorder for sensors this app cannot read yet. Never feeds readings. */
    lateinit var capture: SensorCapture
        private set

    lateinit var preferences: PhonePreferencesStore
        private set

    /** Writes glucose out to Health Connect. Read by the status screen to report on itself. */
    lateinit var healthExporter: HealthConnectExporter
        private set

    override fun attachBaseContext(base: Context) {
        // Before anything asks for a string, so the first widget draw and the notification
        // channel are already in the chosen language. A no-op from Android 13.
        super.attachBaseContext(AppLanguageController.wrap(base))
    }

    override fun onCreate() {
        super.onCreate()

        preferences = PhonePreferencesStore(this)
        sources =
            PhoneGlucoseSources(
                repositories =
                    GlucoseSource.entries.associateWith { source ->
                        PhoneGlucoseRepository(
                            clock = clock,
                            thresholds = { preferences.loadThresholds() },
                            persistence = ReadingHistoryStore(this, clock, source = source),
                            deltaIntervalMinutes = { preferences.loadDeltaIntervalMinutes() },
                        )
                    },
                initialSource = preferences.loadSource(),
            )
        sender = WatchSyncSender(this)
        healthExporter =
            HealthConnectExporter(
                context = this,
                clock = clock,
                preferences = preferences,
                settings = { preferences.loadHealthExportSettings() },
            )
        statusSource = PhoneStatusSource(this, sources, clock, healthExporter)
        notifier = AppStateNotifier(this).apply { ensureChannel() }
        watchdog = SilenceWatchdog(this)
        capture = SensorCapture(this).apply { setEnabled(preferences.loadCaptureEnabled()) }

        // A reboot into a broken state must still report silence, unless there is no sensor.
        armWatchdogForSelection()
        // A repair interrupted between its two steps would leave the listener switched off.
        LinxNotificationListenerService.ensureEnabled(this)
        LinxProviderBus.sink = LinxSink()
        DexcomProviderBus.sink = DexcomSink()
        OttaiProviderBus.sink = OttaiSink()
        sendPreferencesToWatch()
    }

    /** Source and delta window are phone settings; delta travels transparently in the reading payload. */
    fun updatePreferences(
        thresholds: RangeThresholds,
        unit: GlucoseUnit,
        healthExport: HealthExportSettings,
        source: GlucoseSource,
        deltaIntervalMinutes: Int = preferences.loadDeltaIntervalMinutes(),
    ) = synchronized(ingestionLock) {
        preferences.save(thresholds, unit)
        preferences.saveHealthExportSettings(healthExport)
        preferences.saveSource(source)
        preferences.saveDeltaIntervalMinutes(deltaIntervalMinutes)
        sendPreferencesToWatch()

        sources.select(source)?.let { outcome ->
            // Changing selection is not a new reading and must not reset freshness or the
            // Health Connect cadence. A pending warning belongs to the previous selection.
            notifier.clear()
            armWatchdogForSelection()
            sendOutcome(outcome)
        }
        GlucoseWidgetProvider.refresh(this)
    }

    /**
     * Everything drawn outside an activity keeps its old wording until redrawn: the widgets, and
     * the notification channel name shown in system settings.
     */
    fun onLanguageChanged() {
        notifier.ensureChannel()
        GlucoseWidgetProvider.refresh(this)
    }

    /**
     * Applied on tap, outside Save, like the language. Turning it on also records what is already
     * on screen, so the tester need not wait for the vendor app's next update.
     */
    fun setCaptureEnabled(enabled: Boolean) {
        preferences.saveCaptureEnabled(enabled)
        capture.setEnabled(enabled)
        if (enabled) LinxNotificationListenerService.replayActive()
    }

    /** With no sensor chosen, silence is expected and must not raise a warning. */
    private fun armWatchdogForSelection() {
        if (sources.snapshot().source.isSensor) watchdog.arm() else watchdog.disarm()
    }

    /** Read-only view for home-screen widgets; inspecting Dexcom never selects it for the watch. */
    fun widgetSnapshot(source: GlucoseSource? = null): PhoneGlucoseSources.Snapshot = sources.snapshot(source)

    private fun sendPreferencesToWatch() {
        sender.sendPrefs(PrefsPayload(preferences.loadUnit(), preferences.loadThresholds()))
    }

    private fun acceptReading(
        source: GlucoseSource,
        reading: GlucoseReading,
        usedFallback: Boolean,
    ) = synchronized(ingestionLock) {
        val outcome = sources.record(source, reading, usedFallback)
        // Widgets can explicitly follow the other sensor even while LinX owns the watch feed.
        GlucoseWidgetProvider.refresh(this)
        if (outcome == null) return@synchronized
        // Background readings do not reach this path: they must neither export competing
        // values nor hide that the selected feed has stopped.
        notifier.clear()
        watchdog.arm()
        if (usedFallback) Log.w(TAG, "${source.label}: parsed via fallback; verify vendor layout")
        healthExporter.offer(reading)
        sendOutcome(outcome)
    }

    private fun sendOutcome(outcome: PhoneGlucoseRepository.Outcome) {
        val payload = outcome.payload ?: return
        sender.sendLatest(payload, outcome.urgent)
        statusSource.lastSentMillis = clock.nowMillis()
        Log.i(TAG, "sent reading, source=${sources.snapshot().source}, trend=${payload.trend}")
    }

    private inner class LinxSink : LinxReadingSink {
        override fun onReading(
            reading: GlucoseReading,
            unit: GlucoseUnit,
            usedFallback: Boolean,
        ) = acceptReading(GlucoseSource.LINX, reading, usedFallback)

        override fun onParseFailure(
            reason: LinxParseFailure,
            seen: List<String>,
        ) = sources.recordFailure(GlucoseSource.LINX, reason.name, seen)
    }

    private inner class DexcomSink : DexcomReadingSink {
        override fun onReading(
            reading: GlucoseReading,
            unit: GlucoseUnit,
            usedFallback: Boolean,
        ) = acceptReading(GlucoseSource.DEXCOM_ONE_PLUS, reading, usedFallback)

        override fun onParseFailure(
            reason: DexcomParseFailure,
            seen: List<String>,
        ) = sources.recordFailure(GlucoseSource.DEXCOM_ONE_PLUS, reason.name, seen)
    }

    private inner class OttaiSink : OttaiReadingSink {
        override fun onReading(
            reading: GlucoseReading,
            unit: GlucoseUnit,
            usedFallback: Boolean,
        ) = acceptReading(GlucoseSource.OTTAI, reading, usedFallback)

        override fun onParseFailure(
            reason: OttaiParseFailure,
            seen: List<String>,
        ) = sources.recordFailure(GlucoseSource.OTTAI, reason.name, seen)
    }

    private companion object {
        const val TAG = "CgmGlance/App"
    }
}

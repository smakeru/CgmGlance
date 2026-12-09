package ro.smakeru.cgmglance.provider.ottai

import ro.smakeru.cgmglance.domain.glucose.GlucoseReading
import ro.smakeru.cgmglance.domain.glucose.GlucoseUnit

/** App-owned seam; the provider neither chooses the active source nor writes to sync. */
interface OttaiReadingSink {
    fun onReading(
        reading: GlucoseReading,
        unit: GlucoseUnit,
        usedFallback: Boolean,
    )

    fun onParseFailure(reason: OttaiParseFailure) = Unit
}

/** Connects the platform-created service to phone wiring, independently of the other providers. */
object OttaiProviderBus {
    @Volatile
    var sink: OttaiReadingSink? = null
}

package ro.smakeru.cgmglance.phone

/** Phone-only choice. The watch continues to receive the existing source-independent payload. */
enum class GlucoseSource(
    val label: String,
) {
    LINX("LinX"),
    DEXCOM_ONE_PLUS("Dexcom ONE+"),
    OTTAI("Ottai"),

    /**
     * Deliberately no sensor, e.g. between sensors. Nothing is forwarded to the watch or Health
     * Connect and the silence watchdog stays quiet. Its user-facing name is a string resource;
     * [label] is only the fallback for logs.
     */
    NONE("Off"),
    ;

    val isSensor: Boolean get() = this != NONE

    companion object {
        /** The sensors a widget can follow explicitly. */
        val sensors: List<GlucoseSource> get() = entries.filter { it.isSensor }

        // Upgrades and unreadable preferences must never replace a working LinX feed with Dexcom.
        fun fromStored(value: String?): GlucoseSource = entries.firstOrNull { it.name == value } ?: LINX
    }
}

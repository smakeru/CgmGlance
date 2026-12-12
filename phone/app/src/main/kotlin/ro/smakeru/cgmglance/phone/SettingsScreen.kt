package ro.smakeru.cgmglance.phone

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import ro.smakeru.cgmglance.domain.glucose.GlucoseUnit
import ro.smakeru.cgmglance.domain.glucose.RangeThresholds

/**
 * Lets the user set their target range and unit.
 *
 * Values are entered and stored in mg/dL regardless of the display unit. Editing in mmol/L would
 * mean rounding a decimal into an integer scale on every keystroke, and a range that shifted by
 * a point each time it was opened would be worse than one that reads slightly foreign.
 */
@Composable
fun SettingsScreen(
    initialThresholds: RangeThresholds,
    initialUnit: GlucoseUnit,
    initialHealthExport: HealthExportSettings,
    initialSource: GlucoseSource,
    initialDeltaInterval: Int,
    currentLanguage: AppLanguage,
    onSelectLanguage: (AppLanguage) -> Unit,
    capture: CaptureControls,
    onSave: (RangeThresholds, GlucoseUnit, HealthExportSettings, GlucoseSource, Int) -> Unit,
    onBack: () -> Unit,
) {
    var urgentLow by remember { mutableStateOf(initialThresholds.urgentLowMgdl.toString()) }
    var low by remember { mutableStateOf(initialThresholds.lowMgdl.toString()) }
    var high by remember { mutableStateOf(initialThresholds.highMgdl.toString()) }
    var veryHigh by remember { mutableStateOf(initialThresholds.veryHighMgdl.toString()) }
    var unit by remember { mutableStateOf(initialUnit) }
    var source by remember { mutableStateOf(initialSource) }
    var deltaInterval by remember { mutableStateOf(initialDeltaInterval) }
    var healthEnabled by remember { mutableStateOf(initialHealthExport.enabled) }
    var healthInterval by remember { mutableStateOf(initialHealthExport.intervalMinutes.toString()) }

    // The domain refuses an inconsistent set outright rather than reordering it, so the button
    // is simply disabled until the four numbers make sense together.
    val parsed =
        RangeThresholds.create(
            urgentLowMgdl = urgentLow.toIntOrNull() ?: -1,
            lowMgdl = low.toIntOrNull() ?: -1,
            highMgdl = high.toIntOrNull() ?: -1,
            veryHighMgdl = veryHigh.toIntOrNull() ?: -1,
        )

    // Validated the same way, and for the same reason: Save stays disabled rather than quietly
    // storing an interval this build will not honour. Only checked while the export is on —
    // a stale number in a disabled field must not block saving the target range.
    val parsedHealth =
        HealthExportSettings.create(
            enabled = healthEnabled,
            intervalMinutes = healthInterval.toIntOrNull() ?: -1,
        )
    val healthValid = !healthEnabled || parsedHealth != null

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(20.dp)
                .verticalScroll(rememberScrollState()),
    ) {
        TextButton(
            onClick = onBack,
            modifier = Modifier.padding(bottom = 4.dp),
        ) {
            Text(
                text = stringResource(R.string.action_back_top),
                style = MaterialTheme.typography.titleMedium,
            )
        }
        Text(stringResource(R.string.settings_title), style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(4.dp))
        Text(stringResource(R.string.settings_subtitle), style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(20.dp))

        Text(stringResource(R.string.settings_source_title), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text(stringResource(R.string.settings_source_note), style = MaterialTheme.typography.bodySmall)
        GlucoseSource.entries.forEach { candidate ->
            FilterChip(
                selected = source == candidate,
                onClick = { source = candidate },
                label = { Text(sourceLabel(candidate)) },
            )
            Text(
                stringResource(
                    if (candidate.isSensor) R.string.settings_source_data_note else R.string.settings_source_none_note,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
        }
        if (source == GlucoseSource.DEXCOM_ONE_PLUS) {
            Text(stringResource(R.string.settings_dexcom_note), style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.height(24.dp))

        Text(stringResource(R.string.settings_range_title), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        NumberField(stringResource(R.string.field_urgent_low), urgentLow) { urgentLow = it }
        NumberField(stringResource(R.string.field_low), low) { low = it }
        NumberField(stringResource(R.string.field_high), high) { high = it }
        NumberField(stringResource(R.string.field_very_high), veryHigh) { veryHigh = it }

        Spacer(Modifier.height(4.dp))
        Text(stringResource(R.string.settings_units_note), style = MaterialTheme.typography.bodySmall)

        Spacer(Modifier.height(24.dp))
        Text(stringResource(R.string.settings_display_unit), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlucoseUnit.entries.forEach { candidate ->
                FilterChip(
                    selected = unit == candidate,
                    onClick = { unit = candidate },
                    label = { Text(candidate.label) },
                )
            }
        }

        Spacer(Modifier.height(24.dp))
        Text(stringResource(R.string.settings_delta_title), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text(stringResource(R.string.settings_delta_subtitle), style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(8.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            listOf(5, 10, 15, 20).forEach { minutes ->
                val labelRes =
                    when (minutes) {
                        5 -> R.string.settings_delta_5m
                        10 -> R.string.settings_delta_10m
                        15 -> R.string.settings_delta_15m
                        else -> R.string.settings_delta_20m
                    }
                FilterChip(
                    selected = deltaInterval == minutes,
                    onClick = { deltaInterval = minutes },
                    label = { Text(stringResource(labelRes)) },
                )
            }
        }

        Spacer(Modifier.height(28.dp))
        Text(stringResource(R.string.settings_health_title), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text(stringResource(R.string.settings_health_subtitle), style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(8.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = healthEnabled, onCheckedChange = { healthEnabled = it })
            Spacer(Modifier.width(4.dp))
            Text(stringResource(R.string.settings_health_enabled))
        }

        // Hidden rather than disabled when the export is off: a greyed field inviting a number
        // that will not be used is just a question the user has to work out the answer to.
        if (healthEnabled) {
            Spacer(Modifier.height(8.dp))
            NumberField(stringResource(R.string.settings_health_interval), healthInterval) {
                healthInterval = it
            }
            Text(
                stringResource(
                    R.string.settings_health_interval_note,
                    HealthExportSettings.MIN_INTERVAL_MINUTES,
                    HealthExportSettings.MAX_INTERVAL_MINUTES,
                ),
                style = MaterialTheme.typography.bodySmall,
            )
        }

        Spacer(Modifier.height(28.dp))
        if (!healthValid) {
            Text(
                stringResource(
                    R.string.settings_health_invalid,
                    HealthExportSettings.MIN_INTERVAL_MINUTES,
                    HealthExportSettings.MAX_INTERVAL_MINUTES,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
            Spacer(Modifier.height(12.dp))
        }
        if (parsed == null) {
            Text(
                stringResource(R.string.settings_invalid),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
            Spacer(Modifier.height(12.dp))
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(
                onClick = {
                    parsed?.let { thresholds ->
                        // With the export off the interval field is not shown, so whatever is
                        // in it may be stale. Fall back to the stored value rather than writing
                        // a number the user cannot currently see.
                        val health =
                            parsedHealth
                                ?: HealthExportSettings.create(
                                    enabled = healthEnabled,
                                    intervalMinutes = initialHealthExport.intervalMinutes,
                                )
                                ?: HealthExportSettings.default
                        onSave(thresholds, unit, health, source, deltaInterval)
                    }
                },
                enabled = parsed != null && healthValid,
            ) { Text(stringResource(R.string.action_save)) }

            TextButton(onClick = onBack) { Text(stringResource(R.string.action_back)) }
        }

        Spacer(Modifier.height(20.dp))
        TextButton(
            onClick = {
                val defaults = RangeThresholds.default
                urgentLow = defaults.urgentLowMgdl.toString()
                low = defaults.lowMgdl.toString()
                high = defaults.highMgdl.toString()
                veryHigh = defaults.veryHighMgdl.toString()
            },
        ) { Text(stringResource(R.string.action_reset)) }

        // Last on the screen, below Save, because it is not part of what Save stores: it is
        // applied on tap and the screen is rebuilt in the new language at once, which is the
        // only confirmation that means anything to someone who cannot read the current one.
        // Values typed above and not yet saved are discarded by that rebuild.
        Spacer(Modifier.height(28.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(Modifier.height(20.dp))
        Text(stringResource(R.string.settings_language_title), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text(stringResource(R.string.settings_language_subtitle), style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(12.dp))
        LanguagePicker(current = currentLanguage, onSelect = onSelectLanguage)
        Spacer(Modifier.height(12.dp))

        CaptureSection(capture, source)
    }
}

/** What the settings screen needs from [SensorCapture], as plain callbacks. */
class CaptureControls(
    val initiallyEnabled: Boolean,
    val count: () -> Int,
    val onToggle: (Boolean) -> Unit,
    val onShare: () -> Unit,
    val onClear: () -> Unit,
)

/**
 * Optional Ottai diagnostics, revealed on request. Existing captures remain accessible even
 * after switching sources. Opening this panel never starts recording; consent is separate.
 * Capture is applied immediately, independently of the source setting's Save button.
 */
@Composable
private fun CaptureSection(
    controls: CaptureControls,
    source: GlucoseSource,
) {
    var enabled by remember { mutableStateOf(controls.initiallyEnabled) }
    var count by remember { mutableIntStateOf(controls.count()) }
    var expanded by remember { mutableStateOf(controls.initiallyEnabled || controls.count() > 0) }

    // The vendor app posts on its own schedule; keep the number honest while the screen is open.
    LaunchedEffect(enabled) {
        while (true) {
            count = controls.count()
            delay(2_000)
        }
    }

    if (source != GlucoseSource.OTTAI && !enabled && count == 0) return

    Spacer(Modifier.height(16.dp))
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Spacer(Modifier.height(20.dp))
    if (!expanded) {
        TextButton(onClick = { expanded = true }) {
            Text(stringResource(R.string.action_capture_debug))
        }
        return
    }

    Text(stringResource(R.string.settings_capture_title), style = MaterialTheme.typography.titleMedium)
    Spacer(Modifier.height(4.dp))
    Text(stringResource(R.string.settings_capture_subtitle), style = MaterialTheme.typography.bodySmall)
    Spacer(Modifier.height(8.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(
            checked = enabled,
            onCheckedChange = {
                enabled = it
                controls.onToggle(it)
            },
        )
        Spacer(Modifier.width(4.dp))
        Text(stringResource(R.string.settings_capture_enabled))
    }
    Text(
        stringResource(R.string.settings_capture_count, count),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Button(onClick = controls.onShare, enabled = count > 0) {
            Text(stringResource(R.string.action_capture_share))
        }
        TextButton(
            onClick = {
                controls.onClear()
                count = controls.count()
            },
            enabled = count > 0,
        ) { Text(stringResource(R.string.action_capture_clear)) }
    }
}

/**
 * One card, one row per language, the current one marked.
 *
 * A list rather than chips: each row is a full-width touch target, and the two-letter badge
 * gives someone stranded in the wrong language something to recognise besides the name.
 */
@Composable
private fun LanguagePicker(
    current: AppLanguage,
    onSelect: (AppLanguage) -> Unit,
) {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        AppLanguage.entries.forEachIndexed { index, candidate ->
            val selected = candidate == current
            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .background(
                            if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                        ).selectable(
                            selected = selected,
                            onClick = { if (!selected) onSelect(candidate) },
                            role = Role.RadioButton,
                        ).padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(36.dp)
                            .background(
                                color =
                                    if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant
                                    },
                                shape = CircleShape,
                            ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        // The system row has no language of its own to abbreviate.
                        text = candidate.tag?.uppercase() ?: "A",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color =
                            if (selected) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                    )
                }
                Spacer(Modifier.width(16.dp))
                Text(
                    text = candidate.endonym ?: stringResource(R.string.settings_language_system),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    modifier = Modifier.weight(1f),
                )
                RadioButton(selected = selected, onClick = null)
            }
        }
    }
}

@Composable
private fun NumberField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        // Digits only: a stray character would silently turn the field into "invalid" with no
        // hint as to which one, on a keyboard that should not have offered it in the first place.
        onValueChange = { text -> onChange(text.filter { it.isDigit() }.take(3)) },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.width(200.dp).padding(vertical = 4.dp),
    )
}

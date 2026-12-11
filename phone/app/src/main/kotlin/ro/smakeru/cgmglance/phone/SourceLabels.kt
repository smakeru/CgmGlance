package ro.smakeru.cgmglance.phone

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource

/** Brand names stay as they are; only "no sensor" is translated. */
@Composable
internal fun sourceLabel(source: GlucoseSource): String =
    if (source.isSensor) source.label else stringResource(R.string.source_none)

/** Same as [sourceLabel] for views drawn outside Compose, such as widgets. */
internal fun GlucoseSource.displayLabel(context: Context): String =
    if (isSensor) label else context.getString(R.string.source_none)

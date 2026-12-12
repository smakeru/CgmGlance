package ro.smakeru.cgmglance.phone

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * The brand teal as the Material colour scheme, so every stock control — chips, buttons, radio
 * buttons, text fields — matches the hand-coloured cards instead of falling back to Material's
 * default purple.
 *
 * Light only, as before: the status colours on the main card are picked for a light background.
 */
@Composable
fun CgmGlanceTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = BRAND_COLORS, content = content)
}

private val TEAL = Color(0xFF0F5F52)
private val MINT = Color(0xFFE8F5F2)
private val MINT_STRONG = Color(0xFFD0E2DF)
private val INK = Color(0xFF142623)
private val INK_SECONDARY = Color(0xFF425955)
private val PAPER = Color(0xFFFBFDFC)

private val BRAND_COLORS =
    lightColorScheme(
        primary = TEAL,
        onPrimary = Color.White,
        primaryContainer = MINT_STRONG,
        onPrimaryContainer = INK,
        secondary = INK_SECONDARY,
        onSecondary = Color.White,
        secondaryContainer = MINT_STRONG,
        onSecondaryContainer = INK,
        tertiary = TEAL,
        onTertiary = Color.White,
        background = PAPER,
        onBackground = INK,
        surface = PAPER,
        onSurface = INK,
        surfaceVariant = MINT,
        onSurfaceVariant = INK_SECONDARY,
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = PAPER,
        surfaceContainer = MINT,
        surfaceContainerHigh = MINT,
        surfaceContainerHighest = MINT_STRONG,
        outline = Color(0xFF7A8F8B),
        outlineVariant = MINT_STRONG,
    )

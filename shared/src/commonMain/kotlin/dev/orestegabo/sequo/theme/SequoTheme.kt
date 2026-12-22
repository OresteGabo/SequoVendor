package dev.orestegabo.sequo.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import dev.orestegabo.sequo.design.SequoDarkColors
import dev.orestegabo.sequo.design.SequoLightColors
import dev.orestegabo.sequo.design.SequoThemeShapes
import dev.orestegabo.sequo.design.SequoTypography

// Matches the Sequo customer app light palette.
private val VendorLightColors = SequoLightColors.copy(
    primary = Color(0xFF214E3A),
    primaryContainer = Color(0xFFE5EEE7),
    onPrimaryContainer = Color(0xFF214E3A),
    surfaceTint = Color(0xFF214E3A),
    background = Color(0xFFF8F7F4),
    onBackground = Color(0xFF1A1C1A),
    surface = Color.White,
    onSurface = Color(0xFF1A1C1A),
    surfaceVariant = Color(0xFFEFECE6),
    onSurfaceVariant = Color(0xFF6B706C),
    outline = Color(0xFF807F78),
    outlineVariant = Color(0xFFE8E6E1),
    surfaceDim = Color(0xFFECE9E2),
    surfaceBright = Color.White,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF4F2ED),
    surfaceContainer = Color(0xFFEFECE6),
    surfaceContainerHigh = Color(0xFFECE9E2),
    surfaceContainerHighest = Color(0xFFE8E6E1),
)

@Composable
internal fun SequoTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    colorScheme: ColorScheme = if (darkTheme) SequoDarkColors else VendorLightColors,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = colorScheme,
        typography = SequoTypography,
        shapes = SequoThemeShapes,
        content = content,
    )
}

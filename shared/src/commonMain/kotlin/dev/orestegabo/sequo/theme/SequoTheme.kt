package dev.orestegabo.sequo.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import dev.orestegabo.sequo.design.SequoDarkColors
import dev.orestegabo.sequo.design.SequoLightColors
import dev.orestegabo.sequo.design.SequoThemeShapes
import dev.orestegabo.sequo.design.SequoTypography

@Composable
internal fun SequoTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    colorScheme: ColorScheme = if (darkTheme) SequoDarkColors else SequoLightColors,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = colorScheme,
        typography = SequoTypography,
        shapes = SequoThemeShapes,
        content = content,
    )
}

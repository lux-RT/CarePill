package com.carepill.family.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val CarePillLightColors = lightColorScheme(
    primary = PrimaryAction,
    onPrimary = Color.White,
    background = LightBackground,
    onBackground = PrimaryText,
    surface = LightBackground,
    onSurface = PrimaryText,
    tertiary = PositiveState,
    onTertiary = Color.White,
    error = Color(0xFF9B2C25),
    onError = Color.White,
)

@Composable
fun CarePillTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = CarePillLightColors,
        typography = CarePillTypography,
        content = content,
    )
}

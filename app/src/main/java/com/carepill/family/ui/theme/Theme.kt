package com.carepill.family.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val CarePillLightColors = lightColorScheme(
    primary = PrimaryAction,
    onPrimary = LightBackground,
    background = LightBackground,
    onBackground = PrimaryText,
    surface = LightBackground,
    onSurface = PrimaryText,
    tertiary = PositiveState,
)

@Composable
fun CarePillTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = CarePillLightColors,
        content = content,
    )
}

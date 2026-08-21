package com.carepill.family.ui

import androidx.compose.ui.unit.sp
import com.carepill.family.ui.theme.CarePillTypography
import com.carepill.family.ui.theme.LightBackground
import com.carepill.family.ui.theme.PositiveState
import com.carepill.family.ui.theme.PrimaryAction
import com.carepill.family.ui.theme.PrimaryText
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

class CarePillDesignTokensTest {
    @Test
    fun body_and_headings_meet_readability_sizes() {
        assertTrue(CarePillTypography.bodyLarge.fontSize >= 16.sp)
        assertTrue(CarePillTypography.titleLarge.fontSize >= 20.sp)
        assertTrue(CarePillTypography.headlineSmall.fontSize >= 20.sp)
        assertTrue(CarePillTypography.headlineSmall.fontSize <= 24.sp)
        assertTrue(CarePillTypography.displaySmall.fontSize >= 32.sp)
    }

    @Test
    fun warm_text_has_contrast_against_light_background() {
        fun linear(value: Float) = if (value <= 0.03928f) value / 12.92f else ((value + 0.055f) / 1.055f).toDouble().pow(2.4).toFloat()
        fun luminance(color: androidx.compose.ui.graphics.Color) =
            0.2126f * linear(color.red) +
                0.7152f * linear(color.green) +
                0.0722f * linear(color.blue)

        fun contrast(foreground: androidx.compose.ui.graphics.Color, background: androidx.compose.ui.graphics.Color): Float {
            val foregroundLuminance = luminance(foreground)
            val backgroundLuminance = luminance(background)
            return (maxOf(foregroundLuminance, backgroundLuminance) + 0.05f) /
                (minOf(foregroundLuminance, backgroundLuminance) + 0.05f)
        }

        assertTrue("primary text contrast was ${contrast(PrimaryText, LightBackground)}", contrast(PrimaryText, LightBackground) >= 4.5f)
        assertTrue("button label contrast was ${contrast(androidx.compose.ui.graphics.Color.White, PrimaryAction)}", contrast(androidx.compose.ui.graphics.Color.White, PrimaryAction) >= 4.5f)
        assertTrue("positive label contrast was ${contrast(androidx.compose.ui.graphics.Color.White, PositiveState)}", contrast(androidx.compose.ui.graphics.Color.White, PositiveState) >= 4.5f)
    }
}

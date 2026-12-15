package com.sugarcheck.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.sugarcheck.app.domain.model.GlucoseRangeZone

object ClinicalColors {
    val LowRed = Color(0xFFE53935)
    val InRangeGreen = Color(0xFF2E7D32)
    val InRangeGreenBright = Color(0xFF43A047)
    val ElevatedOrange = Color(0xFFFB8C00)
    val HighRed = Color(0xFFC62828)
    val LantusBlue = Color(0xFF1E88E5)
    val HumalogPurple = Color(0xFF8E24AA)

    fun forZone(zone: GlucoseRangeZone): Color = when (zone) {
        GlucoseRangeZone.LOW_RED -> LowRed
        GlucoseRangeZone.IN_RANGE_GREEN -> InRangeGreenBright
        GlucoseRangeZone.ELEVATED_ORANGE -> ElevatedOrange
        GlucoseRangeZone.HIGH_RED -> HighRed
    }
}

private val LightColors = lightColorScheme(
    primary = Color(0xFF0F766E),
    onPrimary = Color.White,
    secondary = Color(0xFF1E88E5),
    onSecondary = Color.White,
    background = Color(0xFFF6F8FA),
    surface = Color.White,
    surfaceVariant = Color(0xFFE9EFF4)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF2DD4BF),
    onPrimary = Color(0xFF042F2E),
    secondary = Color(0xFF64B5F6),
    onSecondary = Color(0xFF0A1929),
    background = Color(0xFF0F141A),
    surface = Color(0xFF171E26),
    surfaceVariant = Color(0xFF222C38)
)

@Composable
fun SugarCheckTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content
    )
}

package com.cuentascasa.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * "Sobres" (Envelopes) dark-only palette: warm charcoal background, cream text,
 * and muted pastel envelope colors (salmon, mustard, sage, lilac, sky).
 */
object AppColors {
    /** Primary accent (warm purple). */
    val Purple = Color(0xFFB79CED)

    /** Expense / negative accent (warm salmon). */
    val Salmon = Color(0xFFF4A28C)

    /** Mustard / amber accent for general envelope and warnings. */
    val Mustard = Color(0xFFE9C46A)

    /** Sage green for income and healthy balances. */
    val Sage = Color(0xFF8FBF9F)

    /** Soft lilac. */
    val Lilac = Color(0xFFB9A6E8)

    /** Soft sky blue. */
    val Sky = Color(0xFF8CC5E8)

    /** Dark ink drawn on top of pastel envelopes. */
    val EnvelopeInk = Color(0xFF241D16)

    /** Main dark charcoal background. */
    val Background = Color(0xFF1B1918)

    /** Card and navigation surface. */
    val Surface = Color(0xFF262322)

    /** Slightly lighter surface for chips and tracks. */
    val SurfaceHigh = Color(0xFF332F2D)

    /** Warm cream primary text. */
    val Cream = Color(0xFFF4EEE6)

    /** Muted warm gray secondary text. */
    val Muted = Color(0xFFB3A99E)

    /** Subtle divider line. */
    val Divider = Color(0xFF3A3532)
}

private val SobresShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(26.dp),
)

private val DarkScheme = darkColorScheme(
    primary = AppColors.Purple,
    onPrimary = AppColors.EnvelopeInk,
    secondary = AppColors.Sage,
    onSecondary = AppColors.EnvelopeInk,
    tertiary = AppColors.Mustard,
    onTertiary = AppColors.EnvelopeInk,
    background = AppColors.Background,
    onBackground = AppColors.Cream,
    surface = AppColors.Background,
    onSurface = AppColors.Cream,
    surfaceVariant = AppColors.SurfaceHigh,
    onSurfaceVariant = AppColors.Muted,
    surfaceContainer = AppColors.Surface,
    surfaceContainerHigh = AppColors.SurfaceHigh,
    surfaceContainerHighest = AppColors.SurfaceHigh,
    secondaryContainer = Color(0xFF33294A),
    onSecondaryContainer = AppColors.Purple,
    error = AppColors.Salmon,
    outline = Color(0xFF6D625A),
    outlineVariant = AppColors.Divider,
)

/** App-wide Material 3 theme. Intentionally dark-only with the warm "Sobres" palette. */
@Composable
fun CuentasCasaTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = DarkScheme, shapes = SobresShapes, content = content)
}

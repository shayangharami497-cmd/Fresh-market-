package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = HarborTeal,
    onPrimary = PureWhite,
    primaryContainer = HarborTealContainer,
    onPrimaryContainer = HarborTealOnContainer,
    secondary = SalmonCoral,
    onSecondary = PureWhite,
    secondaryContainer = SalmonCoralContainer,
    onSecondaryContainer = SalmonCoralOnContainer,
    tertiary = SeaSage,
    onTertiary = PureWhite,
    tertiaryContainer = SeaSageContainer,
    onTertiaryContainer = SeaSageOnContainer,
    background = SeaSaltCream,
    onBackground = InkCharcoal,
    surface = SeaSaltCream,
    onSurface = InkCharcoal,
    surfaceVariant = LinenContainer,
    onSurfaceVariant = InkMuted,
    surfaceContainerLowest = PureWhite,
    surfaceContainerLow = LinenContainerLow,
    surfaceContainer = LinenSurface,
    surfaceContainerHigh = LinenContainer,
    surfaceContainerHighest = LinenContainerHigh,
    outline = DriftwoodOutline,
    outlineVariant = DriftwoodVariant,
    error = MarketCrimson,
    onError = PureWhite,
    errorContainer = MarketCrimsonContainer,
    onErrorContainer = MarketOnCrimsonContainer,
)

private val DarkColorScheme = darkColorScheme(
    primary = DarkTealPrimary,
    onPrimary = DarkTealOnPrimary,
    primaryContainer = DarkTealContainer,
    onPrimaryContainer = DarkTealOnContainer,
    secondary = DarkCoralSecondary,
    onSecondary = DarkCoralOnSecondary,
    secondaryContainer = DarkCoralContainer,
    onSecondaryContainer = DarkCoralOnContainer,
    tertiary = DarkSageTertiary,
    onTertiary = DarkSageOnTertiary,
    tertiaryContainer = DarkSageContainer,
    onTertiaryContainer = DarkSageOnContainer,
    background = AbyssalBackground,
    onBackground = SeafoamText,
    surface = AbyssalBackground,
    onSurface = SeafoamText,
    surfaceVariant = AbyssalSurfaceHigh,
    onSurfaceVariant = SeafoamMuted,
    surfaceContainerLowest = AbyssalBackground,
    surfaceContainerLow = AbyssalSurfaceLow,
    surfaceContainer = AbyssalSurface,
    surfaceContainerHigh = AbyssalSurfaceHigh,
    surfaceContainerHighest = AbyssalOutlineVariant,
    outline = AbyssalOutline,
    outlineVariant = AbyssalOutlineVariant,
)

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun FishMarketTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    // Keep our intentional coastal market palette by default so brand identity stays cohesive
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}

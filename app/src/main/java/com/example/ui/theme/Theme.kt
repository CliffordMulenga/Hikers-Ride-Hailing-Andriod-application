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

private val LightColors = lightColorScheme(
    primary = EmeraldSavanna,
    onPrimary = EmeraldOnPrimary,
    primaryContainer = EmeraldContainer,
    onPrimaryContainer = EmeraldOnContainer,
    secondary = CopperHighway,
    onSecondary = CopperOnSecondary,
    secondaryContainer = CopperContainer,
    onSecondaryContainer = CopperOnContainer,
    tertiary = SavannaGold,
    tertiaryContainer = SavannaGoldContainer,
    onTertiaryContainer = SavannaGoldOnContainer,
    background = IvoryBackground,
    onBackground = CharcoalInk,
    surface = WarmSurface,
    onSurface = CharcoalInk,
    surfaceVariant = WarmSurfaceContainer,
    onSurfaceVariant = MutedStone,
    surfaceContainerLowest = EmeraldOnPrimary,
    surfaceContainerLow = WarmSurfaceLow,
    surfaceContainer = WarmSurfaceContainer,
    surfaceContainerHigh = WarmSurfaceHigh,
    outline = SubtleOutline,
    outlineVariant = HairlineOutline,
    error = ErrorCrimson,
    errorContainer = ErrorContainerLight
)

private val DarkColors = darkColorScheme(
    primary = EmeraldLight,
    onPrimary = EmeraldDarkOnPrimary,
    primaryContainer = EmeraldDarkContainer,
    onPrimaryContainer = EmeraldContainer,
    secondary = CopperLight,
    onSecondary = CopperDarkOnSecondary,
    secondaryContainer = CopperDarkContainer,
    onSecondaryContainer = CopperContainer,
    tertiary = GoldLight,
    tertiaryContainer = GoldDarkContainer,
    onTertiaryContainer = SavannaGoldContainer,
    background = SavannaNightBg,
    onBackground = SavannaNightInk,
    surface = SavannaNightSurface,
    onSurface = SavannaNightInk,
    surfaceVariant = SavannaNightContainer,
    onSurfaceVariant = SavannaNightMuted,
    surfaceContainerLow = SavannaNightSurface,
    surfaceContainer = SavannaNightContainer,
    surfaceContainerHigh = SavannaNightHigh,
    outline = SubtleOutline,
    outlineVariant = MutedStone
)

val HikersShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun HikersTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColors
        else -> LightColors
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = HikersTypography,
        shapes = HikersShapes,
        content = content
    )
}

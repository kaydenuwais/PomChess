package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

private val CrownDarkColorScheme = darkColorScheme(
    primary = ChampagneGold,
    onPrimary = OnGold,
    primaryContainer = DeepGoldContainer,
    onPrimaryContainer = ChampagneGold,
    secondary = SagePrimary,
    onSecondary = ObsidianBg,
    secondaryContainer = SageContainer,
    onSecondaryContainer = AlabasterText,
    tertiary = ChampagneGoldMuted,
    background = ObsidianBg,
    onBackground = AlabasterText,
    surface = SlateSurface,
    onSurface = AlabasterText,
    surfaceVariant = SlateSurfaceElevated,
    onSurfaceVariant = MutedSageText,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = SlateSurface,
    surfaceContainer = SlateSurfaceElevated,
    surfaceContainerHigh = SlateSurfaceHigh,
    outline = SlateBorder,
    outlineVariant = SlateBorder,
    error = CheckCrimson,
    errorContainer = CheckCrimsonContainer,
    onError = AlabasterText,
    onErrorContainer = AlabasterText
)

val CrownShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun CrownChessTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = CrownDarkColorScheme,
        typography = Typography,
        shapes = CrownShapes,
        content = content
    )
}

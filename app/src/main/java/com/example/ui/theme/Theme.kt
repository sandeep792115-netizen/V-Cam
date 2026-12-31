package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private fun buildVCamColorScheme(accent: Color) = darkColorScheme(
    primary = accent,
    onPrimary = PureBlack,
    primaryContainer = GraphiteElevated,
    onPrimaryContainer = accent,
    secondary = SoftWhite,
    onSecondary = PureBlack,
    secondaryContainer = Graphite,
    onSecondaryContainer = SoftWhite,
    tertiary = MutedGrey,
    background = PureBlack,
    onBackground = SoftWhite,
    surface = DeepCharcoal,
    onSurface = SoftWhite,
    surfaceVariant = Graphite,
    onSurfaceVariant = MutedGrey,
    surfaceContainerLowest = PureBlack,
    surfaceContainerLow = DeepCharcoal,
    surfaceContainer = Graphite,
    surfaceContainerHigh = GraphiteElevated,
    outline = HairlineDivider,
    outlineVariant = DimGrey,
    error = RecordRed,
    onError = SoftWhite
)

private val VCamShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(14.dp),
    extraLarge = RoundedCornerShape(20.dp)
)

@Composable
fun VCamTheme(
    accentColor: Color = ChampagneGold,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = buildVCamColorScheme(accentColor),
        typography = Typography,
        shapes = VCamShapes,
        content = content
    )
}

package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColors = lightColorScheme(
    primary = ForestTeal,
    onPrimary = Color.White,
    primaryContainer = ForestTealSoft,
    onPrimaryContainer = ForestTealDark,
    secondary = SaffronAmber,
    onSecondary = Color.White,
    secondaryContainer = SaffronSoft,
    onSecondaryContainer = Color(0xFF7D3F09),
    tertiary = LedgerBlue,
    onTertiary = Color.White,
    tertiaryContainer = LedgerBlueBg,
    onTertiaryContainer = LedgerBlue,
    background = PaperCanvas,
    onBackground = InkPrimary,
    surface = PureCard,
    onSurface = InkPrimary,
    surfaceVariant = WarmSurfaceVariant,
    onSurfaceVariant = InkSecondary,
    outline = HairlineBorder,
    outlineVariant = Color(0xFFEDE9E1),
    error = LedgerOut,
    onError = Color.White,
    errorContainer = LedgerOutBg,
    onErrorContainer = Color(0xFF832218)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF43B398),
    onPrimary = Color(0xFF062921),
    primaryContainer = Color(0xFF154539),
    onPrimaryContainer = Color(0xFFB3EBDC),
    secondary = SaffronAmberLight,
    onSecondary = Color(0xFF3E1F00),
    secondaryContainer = Color(0xFF532B09),
    onSecondaryContainer = Color(0xFFFFDCB9),
    tertiary = Color(0xFF7FB8E6),
    onTertiary = Color(0xFF0A2438),
    tertiaryContainer = LedgerBlueDarkBg,
    onTertiaryContainer = Color(0xFFCDE5FA),
    background = NightCanvas,
    onBackground = NightInkPrimary,
    surface = NightCard,
    onSurface = NightInkPrimary,
    surfaceVariant = NightSurfaceVariant,
    onSurfaceVariant = NightInkSecondary,
    outline = NightBorder,
    outlineVariant = Color(0xFF22302B),
    error = Color(0xFFFF897A),
    onError = Color(0xFF56120B),
    errorContainer = LedgerOutDarkBg,
    onErrorContainer = Color(0xFFFFDAD4)
)

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun BillSetuTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}

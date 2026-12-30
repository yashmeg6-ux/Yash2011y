package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val InstitutionalDarkColorScheme = darkColorScheme(
    primary = GoldPrimary,
    onPrimary = TextOnGold,
    primaryContainer = GoldContainer,
    onPrimaryContainer = GoldBright,
    secondary = BuyGreen,
    onSecondary = TextOnGold,
    secondaryContainer = BuyGreenContainer,
    onSecondaryContainer = BuyGreen,
    tertiary = WaitAmber,
    onTertiary = TextOnGold,
    tertiaryContainer = WaitAmberContainer,
    onTertiaryContainer = WaitAmber,
    error = SellRed,
    onError = TextPrimary,
    errorContainer = SellRedContainer,
    onErrorContainer = SellRed,
    background = ObsidianBlack,
    onBackground = TextPrimary,
    surface = MidnightNavy,
    onSurface = TextPrimary,
    surfaceVariant = CardSurface,
    onSurfaceVariant = TextSecondary,
    outline = CardBorder,
    outlineVariant = ChartGridLine
)

private val TerminalShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun TradingScannerTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = InstitutionalDarkColorScheme,
        typography = TerminalTypography,
        shapes = TerminalShapes,
        content = content
    )
}

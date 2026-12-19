package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

@Immutable
data class LedgerExtendedColors(
    val summaryStrip: Color,
    val summaryStripBorder: Color,
    val tableZebra: Color,
    val positiveAccent: Color,
    val taxColumnBg: Color,
    val taxColumnAltBg: Color,
    val taxHeaderBg: Color,
    val heroCardStart: Color,
    val heroCardEnd: Color,
    val heroOnCard: Color,
    val heroOnCardMuted: Color,
    val heroGoldAccent: Color,
)

private val LightExtendedColors = LedgerExtendedColors(
    summaryStrip = SummaryStripLight,
    summaryStripBorder = SummaryStripBorderLight,
    tableZebra = TableZebraLight,
    positiveAccent = PositiveEmerald,
    taxColumnBg = TaxColumnLight,
    taxColumnAltBg = TaxColumnAltLight,
    taxHeaderBg = TaxHeaderLight,
    heroCardStart = Color(0xFF163A2B),
    heroCardEnd = Color(0xFF23553F),
    heroOnCard = Color(0xFFFFFFFF),
    heroOnCardMuted = Color(0xFFCDE2D6),
    heroGoldAccent = Color(0xFFF2CC78),
)

private val DarkExtendedColors = LedgerExtendedColors(
    summaryStrip = SummaryStripDark,
    summaryStripBorder = SummaryStripBorderDark,
    tableZebra = TableZebraDark,
    positiveAccent = Color(0xFF74C69D),
    taxColumnBg = TaxColumnDark,
    taxColumnAltBg = TaxColumnAltDark,
    taxHeaderBg = TaxHeaderDark,
    heroCardStart = Color(0xFF163628),
    heroCardEnd = Color(0xFF214B38),
    heroOnCard = Color(0xFFF3F6F3),
    heroOnCardMuted = Color(0xFFBAD2C4),
    heroGoldAccent = Color(0xFFEFC96E),
)

val LocalLedgerColors = staticCompositionLocalOf { LightExtendedColors }

private val LightColorScheme = lightColorScheme(
    primary = TeaForestPrimary,
    onPrimary = TeaForestOnPrimary,
    primaryContainer = TeaForestContainer,
    onPrimaryContainer = TeaForestOnContainer,
    secondary = HarvestGoldSecondary,
    onSecondary = HarvestGoldOnSecondary,
    secondaryContainer = HarvestGoldContainer,
    onSecondaryContainer = HarvestGoldOnContainer,
    tertiary = LeafSageTertiary,
    onTertiary = LeafSageOnTertiary,
    tertiaryContainer = LeafSageContainer,
    onTertiaryContainer = LeafSageOnContainer,
    background = ParchmentBackground,
    onBackground = ParchmentOnBackground,
    surface = LedgerSurface,
    onSurface = LedgerOnSurface,
    surfaceVariant = LedgerSurfaceVariant,
    onSurfaceVariant = LedgerOnSurfaceVariant,
    outline = LedgerOutline,
    outlineVariant = LedgerOutlineVariant,
    error = ErrorCrimson,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight,
)

private val DarkColorScheme = darkColorScheme(
    primary = TeaSageDarkPrimary,
    onPrimary = TeaSageDarkOnPrimary,
    primaryContainer = TeaSageDarkContainer,
    onPrimaryContainer = TeaSageDarkOnContainer,
    secondary = BrassGoldDarkSecondary,
    onSecondary = BrassGoldDarkOnSecondary,
    secondaryContainer = BrassGoldDarkContainer,
    onSecondaryContainer = BrassGoldDarkOnContainer,
    tertiary = DarkTeaTertiary,
    onTertiary = DarkTeaOnTertiary,
    background = DarkCanvasBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
)

private val TeaGstShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp),
)

@Composable
fun TeaGstTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val extendedColors = if (darkTheme) DarkExtendedColors else LightExtendedColors
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !darkTheme
                    isAppearanceLightNavigationBars = !darkTheme
                }
            }
        }
    }

    CompositionLocalProvider(LocalLedgerColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = TeaGstShapes,
            content = content,
        )
    }
}

object TeaGstThemeDefaults {
    val ledgerColors: LedgerExtendedColors
        @Composable get() = LocalLedgerColors.current
}

package com.sift.recipes.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.sift.recipes.data.AppThemeMode

val LocalAppThemeMode = staticCompositionLocalOf { AppThemeMode.LIGHT }

private val LightColorScheme = lightColorScheme(
    primary = PaprikaPrimary,
    onPrimary = ParchmentSurface,
    primaryContainer = PaprikaContainer,
    onPrimaryContainer = OnPaprikaContainer,
    secondary = SageSecondary,
    onSecondary = ParchmentSurface,
    secondaryContainer = SageContainer,
    onSecondaryContainer = OnSageContainer,
    tertiary = OchreTertiary,
    onTertiary = ParchmentSurface,
    tertiaryContainer = OchreContainer,
    onTertiaryContainer = OnOchreContainer,
    background = LinenBackground,
    onBackground = EspressoInk,
    surface = LinenBackground,
    onSurface = EspressoInk,
    surfaceVariant = WarmSandSurface,
    onSurfaceVariant = UmberSecondary,
    surfaceContainerLowest = ParchmentSurface,
    surfaceContainerLow = LinenBackground,
    surfaceContainer = WarmSandSurface,
    surfaceContainerHigh = WarmStoneContainer,
    outline = UmberSecondary,
    outlineVariant = HairlineDivider,
    error = ErrorRust,
    errorContainer = ErrorContainerLight,
)

private val DarkColorScheme = darkColorScheme(
    primary = TerracottaDarkPrimary,
    onPrimary = OnTerracottaDark,
    primaryContainer = TerracottaDarkContainer,
    onPrimaryContainer = OnTerracottaDarkContainer,
    secondary = SageDarkSecondary,
    onSecondary = OnSageDark,
    secondaryContainer = SageDarkContainer,
    onSecondaryContainer = OnSageDarkContainer,
    tertiary = OchreDarkTertiary,
    onTertiary = OnOchreDark,
    tertiaryContainer = OchreDarkContainer,
    onTertiaryContainer = OnOchreDarkContainer,
    background = CastIronBackground,
    onBackground = CreamInk,
    surface = CastIronBackground,
    onSurface = CreamInk,
    surfaceVariant = DarkSurface,
    onSurfaceVariant = WarmTaupeSecondary,
    surfaceContainerLowest = DarkSurface,
    surfaceContainerLow = DarkSurface,
    surfaceContainer = DarkSurfaceElevated,
    surfaceContainerHigh = DarkSurfaceElevated,
    outline = WarmTaupeSecondary,
    outlineVariant = DarkDivider,
    error = ErrorDark,
    errorContainer = ErrorContainerDark,
)

private val EInkColorScheme = lightColorScheme(
    primary = EInkPureBlack,
    onPrimary = EInkPureWhite,
    primaryContainer = EInkLightFill,
    onPrimaryContainer = EInkPureBlack,
    secondary = EInkPureBlack,
    onSecondary = EInkPureWhite,
    secondaryContainer = EInkLightFill,
    onSecondaryContainer = EInkPureBlack,
    tertiary = EInkPureBlack,
    onTertiary = EInkPureWhite,
    tertiaryContainer = EInkLightFill,
    onTertiaryContainer = EInkPureBlack,
    background = EInkPureWhite,
    onBackground = EInkPureBlack,
    surface = EInkPureWhite,
    onSurface = EInkPureBlack,
    surfaceVariant = EInkLightFill,
    onSurfaceVariant = EInkNearBlack,
    surfaceContainerLowest = EInkPureWhite,
    surfaceContainerLow = EInkPureWhite,
    surfaceContainer = EInkLightFill,
    surfaceContainerHigh = EInkMidFill,
    outline = EInkPureBlack,
    outlineVariant = EInkBorderBlack,
    error = EInkPureBlack,
    errorContainer = EInkLightFill,
)

@Composable
fun SiftTheme(
    themeMode: AppThemeMode = AppThemeMode.LIGHT,
    content: @Composable () -> Unit,
) {
    val colorScheme = when (themeMode) {
        AppThemeMode.LIGHT -> LightColorScheme
        AppThemeMode.DARK -> DarkColorScheme
        AppThemeMode.EINK -> EInkColorScheme
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            val useDarkSystemIcons = themeMode != AppThemeMode.DARK
            controller.isAppearanceLightStatusBars = useDarkSystemIcons
            controller.isAppearanceLightNavigationBars = useDarkSystemIcons
        }
    }

    CompositionLocalProvider(LocalAppThemeMode provides themeMode) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = SiftTypography,
            content = content,
        )
    }
}

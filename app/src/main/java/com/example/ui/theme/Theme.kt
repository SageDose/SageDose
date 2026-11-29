package com.example.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.data.local.UserPreferences
import com.example.data.model.AppColorPalette
import com.example.data.model.HeadingStyle
import com.example.data.model.ThemeMode

private val SageLightColorScheme = lightColorScheme(
    primary = SagePrimary,
    onPrimary = SageOnPrimary,
    primaryContainer = SagePrimaryContainer,
    onPrimaryContainer = SageOnPrimaryContainer,
    secondary = EucalyptusSecondary,
    onSecondary = EucalyptusOnSecondary,
    secondaryContainer = EucalyptusSecondaryContainer,
    onSecondaryContainer = EucalyptusOnSecondaryContainer,
    tertiary = TerracottaTertiary,
    onTertiary = TerracottaOnTertiary,
    tertiaryContainer = TerracottaTertiaryContainer,
    onTertiaryContainer = TerracottaOnTertiaryContainer,
    background = AlabasterBackground,
    onBackground = PineInk,
    surface = LinenSurface,
    onSurface = PineInk,
    surfaceVariant = SoftLinenContainer,
    onSurfaceVariant = SageMutedInk,
    surfaceContainerLowest = SurfaceWhite,
    surfaceContainerLow = Color(0xFFFBF9F5),
    surfaceContainer = SoftLinenContainer,
    surfaceContainerHigh = WarmSandContainer,
    outline = SageOutline,
    outlineVariant = SageOutlineVariant,
    error = ErrorClay,
    onError = OnErrorClay,
    errorContainer = ErrorClayContainer,
    onErrorContainer = OnErrorClayContainer
)

private val SageDarkColorScheme = darkColorScheme(
    primary = DarkSagePrimary,
    onPrimary = DarkSageOnPrimary,
    primaryContainer = DarkSagePrimaryContainer,
    onPrimaryContainer = DarkSageOnPrimaryContainer,
    secondary = DarkLichenSecondary,
    onSecondary = DarkLichenOnSecondary,
    secondaryContainer = DarkLichenSecondaryContainer,
    onSecondaryContainer = DarkLichenOnSecondaryContainer,
    tertiary = DarkClayTertiary,
    onTertiary = DarkClayOnTertiary,
    tertiaryContainer = DarkClayTertiaryContainer,
    onTertiaryContainer = DarkClayOnClayContainer,
    background = DeepForestBackground,
    onBackground = SoftParchment,
    surface = DeepForestBackground,
    onSurface = SoftParchment,
    surfaceVariant = MossContainer,
    onSurfaceVariant = DarkMutedParchment,
    surfaceContainerLowest = Color(0xFF0E1210),
    surfaceContainerLow = MossContainerLow,
    surfaceContainer = MossContainer,
    surfaceContainerHigh = MossContainerHigh,
    outline = DarkSageOutline,
    outlineVariant = DarkSageOutlineVariant,
    error = DarkErrorClay,
    onError = DarkOnErrorClay,
    errorContainer = DarkErrorClayContainer,
    onErrorContainer = DarkOnErrorClayContainer
)

private val CoastalLightColorScheme = lightColorScheme(
    primary = CoastalPrimaryLight,
    onPrimary = SurfaceWhite,
    primaryContainer = CoastalPrimaryContainerLight,
    onPrimaryContainer = CoastalOnPrimaryContainerLight,
    secondary = CoastalSecondaryLight,
    onSecondary = SurfaceWhite,
    secondaryContainer = CoastalSecondaryContainerLight,
    onSecondaryContainer = CoastalOnSecondaryContainerLight,
    tertiary = CoastalTertiaryLight,
    onTertiary = SurfaceWhite,
    tertiaryContainer = CoastalTertiaryContainerLight,
    onTertiaryContainer = CoastalOnTertiaryContainerLight,
    background = CoastalBgLight,
    onBackground = CoastalInkLight,
    surface = CoastalBgLight,
    onSurface = CoastalInkLight,
    surfaceVariant = CoastalContainerLight,
    onSurfaceVariant = CoastalMutedLight,
    surfaceContainerLowest = SurfaceWhite,
    surfaceContainerLow = Color(0xFFF8FBFC),
    surfaceContainer = CoastalContainerLight,
    surfaceContainerHigh = CoastalContainerHighLight,
    outline = CoastalMutedLight,
    outlineVariant = CoastalOutlineVariantLight,
    error = ErrorClay,
    onError = OnErrorClay,
    errorContainer = ErrorClayContainer,
    onErrorContainer = OnErrorClayContainer
)

private val CoastalDarkColorScheme = darkColorScheme(
    primary = CoastalPrimaryDark,
    onPrimary = CoastalOnPrimaryDark,
    primaryContainer = CoastalPrimaryContainerDark,
    onPrimaryContainer = CoastalOnPrimaryContainerDark,
    secondary = CoastalSecondaryDark,
    onSecondary = CoastalOnSecondaryDark,
    secondaryContainer = CoastalSecondaryContainerDark,
    onSecondaryContainer = CoastalOnSecondaryContainerDark,
    tertiary = CoastalTertiaryDark,
    onTertiary = CoastalOnTertiaryDark,
    tertiaryContainer = CoastalTertiaryContainerDark,
    onTertiaryContainer = CoastalOnTertiaryContainerDark,
    background = CoastalBgDark,
    onBackground = CoastalInkDark,
    surface = CoastalBgDark,
    onSurface = CoastalInkDark,
    surfaceVariant = CoastalContainerDark,
    onSurfaceVariant = CoastalMutedDark,
    surfaceContainerLowest = Color(0xFF0B1012),
    surfaceContainerLow = CoastalContainerLowDark,
    surfaceContainer = CoastalContainerDark,
    surfaceContainerHigh = CoastalContainerHighDark,
    outline = CoastalMutedDark,
    outlineVariant = CoastalOutlineVariantDark,
    error = DarkErrorClay,
    onError = DarkOnErrorClay,
    errorContainer = DarkErrorClayContainer,
    onErrorContainer = DarkOnErrorClayContainer
)

private val LavenderLightColorScheme = lightColorScheme(
    primary = LavenderPrimaryLight,
    onPrimary = SurfaceWhite,
    primaryContainer = LavenderPrimaryContainerLight,
    onPrimaryContainer = LavenderOnPrimaryContainerLight,
    secondary = LavenderSecondaryLight,
    onSecondary = SurfaceWhite,
    secondaryContainer = LavenderSecondaryContainerLight,
    onSecondaryContainer = LavenderOnSecondaryContainerLight,
    tertiary = LavenderTertiaryLight,
    onTertiary = SurfaceWhite,
    tertiaryContainer = LavenderTertiaryContainerLight,
    onTertiaryContainer = LavenderOnTertiaryContainerLight,
    background = LavenderBgLight,
    onBackground = LavenderInkLight,
    surface = LavenderBgLight,
    onSurface = LavenderInkLight,
    surfaceVariant = LavenderContainerLight,
    onSurfaceVariant = LavenderMutedLight,
    surfaceContainerLowest = SurfaceWhite,
    surfaceContainerLow = Color(0xFFFAF8FC),
    surfaceContainer = LavenderContainerLight,
    surfaceContainerHigh = LavenderContainerHighLight,
    outline = LavenderMutedLight,
    outlineVariant = LavenderOutlineVariantLight,
    error = ErrorClay,
    onError = OnErrorClay,
    errorContainer = ErrorClayContainer,
    onErrorContainer = OnErrorClayContainer
)

private val LavenderDarkColorScheme = darkColorScheme(
    primary = LavenderPrimaryDark,
    onPrimary = LavenderOnPrimaryDark,
    primaryContainer = LavenderPrimaryContainerDark,
    onPrimaryContainer = LavenderOnPrimaryContainerDark,
    secondary = LavenderSecondaryDark,
    onSecondary = LavenderOnSecondaryDark,
    secondaryContainer = LavenderSecondaryContainerDark,
    onSecondaryContainer = LavenderOnSecondaryContainerDark,
    tertiary = LavenderTertiaryDark,
    onTertiary = LavenderOnTertiaryDark,
    tertiaryContainer = LavenderTertiaryContainerDark,
    onTertiaryContainer = LavenderOnTertiaryContainerDark,
    background = LavenderBgDark,
    onBackground = LavenderInkDark,
    surface = LavenderBgDark,
    onSurface = LavenderInkDark,
    surfaceVariant = LavenderContainerDark,
    onSurfaceVariant = LavenderMutedDark,
    surfaceContainerLowest = Color(0xFF0E0D12),
    surfaceContainerLow = LavenderContainerLowDark,
    surfaceContainer = LavenderContainerDark,
    surfaceContainerHigh = LavenderContainerHighDark,
    outline = LavenderMutedDark,
    outlineVariant = LavenderOutlineVariantDark,
    error = DarkErrorClay,
    onError = DarkOnErrorClay,
    errorContainer = DarkErrorClayContainer,
    onErrorContainer = DarkOnErrorClayContainer
)

private val TerraLightColorScheme = lightColorScheme(
    primary = TerraPrimaryLight,
    onPrimary = SurfaceWhite,
    primaryContainer = TerraPrimaryContainerLight,
    onPrimaryContainer = TerraOnPrimaryContainerLight,
    secondary = TerraSecondaryLight,
    onSecondary = SurfaceWhite,
    secondaryContainer = TerraSecondaryContainerLight,
    onSecondaryContainer = TerraOnSecondaryContainerLight,
    tertiary = TerraTertiaryLight,
    onTertiary = SurfaceWhite,
    tertiaryContainer = TerraTertiaryContainerLight,
    onTertiaryContainer = TerraOnTertiaryContainerLight,
    background = TerraBgLight,
    onBackground = TerraInkLight,
    surface = TerraBgLight,
    onSurface = TerraInkLight,
    surfaceVariant = TerraContainerLight,
    onSurfaceVariant = TerraMutedLight,
    surfaceContainerLowest = SurfaceWhite,
    surfaceContainerLow = Color(0xFFFDFBF8),
    surfaceContainer = TerraContainerLight,
    surfaceContainerHigh = TerraContainerHighLight,
    outline = TerraMutedLight,
    outlineVariant = TerraOutlineVariantLight,
    error = ErrorClay,
    onError = OnErrorClay,
    errorContainer = ErrorClayContainer,
    onErrorContainer = OnErrorClayContainer
)

private val TerraDarkColorScheme = darkColorScheme(
    primary = TerraPrimaryDark,
    onPrimary = TerraOnPrimaryDark,
    primaryContainer = TerraPrimaryContainerDark,
    onPrimaryContainer = TerraOnPrimaryContainerDark,
    secondary = TerraSecondaryDark,
    onSecondary = TerraOnSecondaryDark,
    secondaryContainer = TerraSecondaryContainerDark,
    onSecondaryContainer = TerraOnSecondaryContainerDark,
    tertiary = TerraTertiaryDark,
    onTertiary = TerraOnTertiaryDark,
    tertiaryContainer = TerraTertiaryContainerDark,
    onTertiaryContainer = TerraOnTertiaryContainerDark,
    background = TerraBgDark,
    onBackground = TerraInkDark,
    surface = TerraBgDark,
    onSurface = TerraInkDark,
    surfaceVariant = TerraContainerDark,
    onSurfaceVariant = TerraMutedDark,
    surfaceContainerLowest = Color(0xFF120E0C),
    surfaceContainerLow = TerraContainerLowDark,
    surfaceContainer = TerraContainerDark,
    surfaceContainerHigh = TerraContainerHighDark,
    outline = TerraMutedDark,
    outlineVariant = TerraOutlineVariantDark,
    error = DarkErrorClay,
    onError = DarkOnErrorClay,
    errorContainer = DarkErrorClayContainer,
    onErrorContainer = DarkOnErrorClayContainer
)

private val NordicLightColorScheme = lightColorScheme(
    primary = NordicPrimaryLight,
    onPrimary = SurfaceWhite,
    primaryContainer = NordicPrimaryContainerLight,
    onPrimaryContainer = NordicOnPrimaryContainerLight,
    secondary = NordicSecondaryLight,
    onSecondary = SurfaceWhite,
    secondaryContainer = NordicSecondaryContainerLight,
    onSecondaryContainer = NordicOnSecondaryContainerLight,
    tertiary = NordicTertiaryLight,
    onTertiary = SurfaceWhite,
    tertiaryContainer = NordicTertiaryContainerLight,
    onTertiaryContainer = NordicOnTertiaryContainerLight,
    background = NordicBgLight,
    onBackground = NordicInkLight,
    surface = NordicBgLight,
    onSurface = NordicInkLight,
    surfaceVariant = NordicContainerLight,
    onSurfaceVariant = NordicMutedLight,
    surfaceContainerLowest = SurfaceWhite,
    surfaceContainerLow = Color(0xFFF9FAFC),
    surfaceContainer = NordicContainerLight,
    surfaceContainerHigh = NordicContainerHighLight,
    outline = NordicMutedLight,
    outlineVariant = NordicOutlineVariantLight,
    error = ErrorClay,
    onError = OnErrorClay,
    errorContainer = ErrorClayContainer,
    onErrorContainer = OnErrorClayContainer
)

private val NordicDarkColorScheme = darkColorScheme(
    primary = NordicPrimaryDark,
    onPrimary = NordicOnPrimaryDark,
    primaryContainer = NordicPrimaryContainerDark,
    onPrimaryContainer = NordicOnPrimaryContainerDark,
    secondary = NordicSecondaryDark,
    onSecondary = NordicOnSecondaryDark,
    secondaryContainer = NordicSecondaryContainerDark,
    onSecondaryContainer = NordicOnSecondaryContainerDark,
    tertiary = NordicTertiaryDark,
    onTertiary = NordicOnTertiaryDark,
    tertiaryContainer = NordicTertiaryContainerDark,
    onTertiaryContainer = NordicOnTertiaryContainerDark,
    background = NordicBgDark,
    onBackground = NordicInkDark,
    surface = NordicBgDark,
    onSurface = NordicInkDark,
    surfaceVariant = NordicContainerDark,
    onSurfaceVariant = NordicMutedDark,
    surfaceContainerLowest = Color(0xFF0B0E12),
    surfaceContainerLow = NordicContainerLowDark,
    surfaceContainer = NordicContainerDark,
    surfaceContainerHigh = NordicContainerHighDark,
    outline = NordicMutedDark,
    outlineVariant = NordicOutlineVariantDark,
    error = DarkErrorClay,
    onError = DarkOnErrorClay,
    errorContainer = DarkErrorClayContainer,
    onErrorContainer = DarkOnErrorClayContainer
)

private val RoseLightColorScheme = lightColorScheme(
    primary = RosePrimaryLight,
    onPrimary = SurfaceWhite,
    primaryContainer = RosePrimaryContainerLight,
    onPrimaryContainer = RoseOnPrimaryContainerLight,
    secondary = RoseSecondaryLight,
    onSecondary = SurfaceWhite,
    secondaryContainer = RoseSecondaryContainerLight,
    onSecondaryContainer = RoseOnSecondaryContainerLight,
    tertiary = RoseTertiaryLight,
    onTertiary = SurfaceWhite,
    tertiaryContainer = RoseTertiaryContainerLight,
    onTertiaryContainer = RoseOnTertiaryContainerLight,
    background = RoseBgLight,
    onBackground = RoseInkLight,
    surface = RoseBgLight,
    onSurface = RoseInkLight,
    surfaceVariant = RoseContainerLight,
    onSurfaceVariant = RoseMutedLight,
    surfaceContainerLowest = SurfaceWhite,
    surfaceContainerLow = Color(0xFFFDF9FB),
    surfaceContainer = RoseContainerLight,
    surfaceContainerHigh = RoseContainerHighLight,
    outline = RoseMutedLight,
    outlineVariant = RoseOutlineVariantLight,
    error = ErrorClay,
    onError = OnErrorClay,
    errorContainer = ErrorClayContainer,
    onErrorContainer = OnErrorClayContainer
)

private val RoseDarkColorScheme = darkColorScheme(
    primary = RosePrimaryDark,
    onPrimary = RoseOnPrimaryDark,
    primaryContainer = RosePrimaryContainerDark,
    onPrimaryContainer = RoseOnPrimaryContainerDark,
    secondary = RoseSecondaryDark,
    onSecondary = RoseOnSecondaryDark,
    secondaryContainer = RoseSecondaryContainerDark,
    onSecondaryContainer = RoseOnSecondaryContainerDark,
    tertiary = RoseTertiaryDark,
    onTertiary = RoseOnTertiaryDark,
    tertiaryContainer = RoseTertiaryContainerDark,
    onTertiaryContainer = RoseOnTertiaryContainerDark,
    background = RoseBgDark,
    onBackground = RoseInkDark,
    surface = RoseBgDark,
    onSurface = RoseInkDark,
    surfaceVariant = RoseContainerDark,
    onSurfaceVariant = RoseMutedDark,
    surfaceContainerLowest = Color(0xFF100C0E),
    surfaceContainerLow = RoseContainerLowDark,
    surfaceContainer = RoseContainerDark,
    surfaceContainerHigh = RoseContainerHighDark,
    outline = RoseMutedDark,
    outlineVariant = RoseOutlineVariantDark,
    error = DarkErrorClay,
    onError = DarkOnErrorClay,
    errorContainer = DarkErrorClayContainer,
    onErrorContainer = DarkOnErrorClayContainer
)

private fun paletteColorScheme(
    palette: AppColorPalette,
    darkTheme: Boolean,
    customPrimaryArgb: Int,
    customSecondaryArgb: Int,
    customTertiaryArgb: Int
): ColorScheme = when (palette) {
    AppColorPalette.BOTANICAL_SAGE -> if (darkTheme) SageDarkColorScheme else SageLightColorScheme
    AppColorPalette.COASTAL_MIST -> if (darkTheme) CoastalDarkColorScheme else CoastalLightColorScheme
    AppColorPalette.LAVENDER_DUSK -> if (darkTheme) LavenderDarkColorScheme else LavenderLightColorScheme
    AppColorPalette.TERRACOTTA_SUN -> if (darkTheme) TerraDarkColorScheme else TerraLightColorScheme
    AppColorPalette.NORDIC_SLATE -> if (darkTheme) NordicDarkColorScheme else NordicLightColorScheme
    AppColorPalette.ROSE_QUARTZ -> if (darkTheme) RoseDarkColorScheme else RoseLightColorScheme
    AppColorPalette.CUSTOM -> CustomPaletteGenerator.buildCustomColorScheme(
        primaryArgb = customPrimaryArgb,
        secondaryArgb = customSecondaryArgb,
        tertiaryArgb = customTertiaryArgb,
        darkTheme = darkTheme
    )
}

private fun ColorScheme.withAmoledBlack(): ColorScheme = copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF0A0A0A),
    surfaceContainer = Color(0xFF121212),
    surfaceContainerHigh = Color(0xFF1B1B1B),
    surfaceVariant = Color(0xFF161616)
)

data class SageExtendedColors(
    val heatmapFull: Color,
    val heatmapPartial: Color,
    val heatmapMissed: Color,
    val heatmapEmpty: Color,
    val isDark: Boolean
)

val LocalSageColors = staticCompositionLocalOf {
    SageExtendedColors(
        heatmapFull = HeatmapFullLight,
        heatmapPartial = HeatmapPartialLight,
        heatmapMissed = HeatmapMissedLight,
        heatmapEmpty = HeatmapEmptyLight,
        isDark = false
    )
}

val SageDoseShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun SageDoseTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    colorPalette: AppColorPalette = AppColorPalette.BOTANICAL_SAGE,
    useDynamicColor: Boolean = false,
    amoledDark: Boolean = false,
    headingStyle: HeadingStyle = HeadingStyle.EDITORIAL,
    customPrimaryArgb: Int = UserPreferences.DEFAULT_CUSTOM_PRIMARY_ARGB,
    customSecondaryArgb: Int = UserPreferences.DEFAULT_CUSTOM_SECONDARY_ARGB,
    customTertiaryArgb: Int = UserPreferences.DEFAULT_CUSTOM_TERTIARY_ARGB,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val baseColorScheme = if (useDynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        paletteColorScheme(
            palette = colorPalette,
            darkTheme = darkTheme,
            customPrimaryArgb = customPrimaryArgb,
            customSecondaryArgb = customSecondaryArgb,
            customTertiaryArgb = customTertiaryArgb
        )
    }

    val colorScheme = if (darkTheme && amoledDark) {
        baseColorScheme.withAmoledBlack()
    } else {
        baseColorScheme
    }

    val extendedColors = if (!useDynamicColor && colorPalette == AppColorPalette.BOTANICAL_SAGE && !amoledDark) {
        if (darkTheme) {
            SageExtendedColors(
                heatmapFull = HeatmapFullDark,
                heatmapPartial = HeatmapPartialDark,
                heatmapMissed = HeatmapMissedDark,
                heatmapEmpty = HeatmapEmptyDark,
                isDark = true
            )
        } else {
            SageExtendedColors(
                heatmapFull = HeatmapFullLight,
                heatmapPartial = HeatmapPartialLight,
                heatmapMissed = HeatmapMissedLight,
                heatmapEmpty = HeatmapEmptyLight,
                isDark = false
            )
        }
    } else {
        // Harmonize 30-day heatmap with any selected palette or Material You dynamic scheme
        SageExtendedColors(
            heatmapFull = colorScheme.primary,
            heatmapPartial = if (darkTheme) {
                lerp(colorScheme.primaryContainer, colorScheme.primary, 0.42f)
            } else {
                lerp(colorScheme.primaryContainer, colorScheme.primary, 0.52f)
            },
            heatmapMissed = colorScheme.tertiary,
            heatmapEmpty = colorScheme.surfaceVariant,
            isDark = darkTheme
        )
    }

    val typography = remember(headingStyle) { sageDoseTypography(headingStyle) }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !darkTheme
                controller.isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    CompositionLocalProvider(LocalSageColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = SageDoseShapes,
            content = content
        )
    }
}

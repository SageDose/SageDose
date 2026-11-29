package com.example.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class HsvColor(
    val hue: Float,        // 0f..360f
    val saturation: Float, // 0f..1f
    val value: Float       // 0f..1f
)

object CustomPaletteGenerator {

    fun rgbToHsv(argb: Int): HsvColor {
        val r = ((argb ushr 16) and 0xFF) / 255f
        val g = ((argb ushr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f

        val maxC = max(r, max(g, b))
        val minC = min(r, min(g, b))
        val delta = maxC - minC

        val h = when {
            delta < 1e-5f -> 0f
            maxC == r -> 60f * (((g - b) / delta) % 6f)
            maxC == g -> 60f * (((b - r) / delta) + 2f)
            else -> 60f * (((r - g) / delta) + 4f)
        }.let { if (it < 0f) it + 360f else it }

        val s = if (maxC < 1e-5f) 0f else (delta / maxC)
        return HsvColor(
            hue = h.coerceIn(0f, 360f),
            saturation = s.coerceIn(0f, 1f),
            value = maxC.coerceIn(0f, 1f)
        )
    }

    fun hsvToArgb(hue: Float, saturation: Float, value: Float): Int {
        val h = ((hue % 360f) + 360f) % 360f
        val s = saturation.coerceIn(0f, 1f)
        val v = value.coerceIn(0f, 1f)

        val c = v * s
        val x = c * (1f - abs((h / 60f) % 2f - 1f))
        val m = v - c

        val (r1, g1, b1) = when {
            h < 60f -> Triple(c, x, 0f)
            h < 120f -> Triple(x, c, 0f)
            h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c)
            h < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }

        val r = ((r1 + m) * 255f).roundToInt().coerceIn(0, 255)
        val g = ((g1 + m) * 255f).roundToInt().coerceIn(0, 255)
        val b = ((b1 + m) * 255f).roundToInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    fun formatHexRgb(argb: Int): String {
        val rgb = argb and 0x00FFFFFF
        return "#%06X".format(rgb)
    }

    fun parseHexRgb(raw: String): Int? {
        val cleaned = raw.trim().removePrefix("#").uppercase()
        if (cleaned.length != 6) return null
        val rgb = cleaned.toIntOrNull(16) ?: return null
        return (0xFF shl 24) or rgb
    }

    /**
     * Generates a calm, harmonious Secondary and warm contrasting Tertiary
     * accent automatically from any Primary color pick.
     */
    fun harmonizeAccentsFromPrimary(primaryArgb: Int): Pair<Int, Int> {
        val hsv = rgbToHsv(primaryArgb)
        val secondaryHue = (hsv.hue + 34f) % 360f
        val secondarySat = (hsv.saturation * 0.68f).coerceIn(0.18f, 0.58f)
        val secondaryVal = hsv.value.coerceIn(0.42f, 0.64f)

        val tertiaryHue = (hsv.hue + 148f) % 360f
        val tertiarySat = (hsv.saturation * 0.88f).coerceIn(0.38f, 0.72f)
        val tertiaryVal = hsv.value.coerceIn(0.54f, 0.82f)

        return hsvToArgb(secondaryHue, secondarySat, secondaryVal) to
            hsvToArgb(tertiaryHue, tertiarySat, tertiaryVal)
    }

    fun customSwatchPreview(
        primaryArgb: Int,
        secondaryArgb: Int,
        tertiaryArgb: Int
    ): PaletteSwatchPreview {
        val pColor = Color(primaryArgb or 0xFF000000.toInt())
        val sColor = Color(secondaryArgb or 0xFF000000.toInt())
        val tColor = Color(tertiaryArgb or 0xFF000000.toInt())
        val surfaceLight = lerp(Color(0xFFF9F8F6), pColor, 0.05f)
        val surfaceDark = lerp(Color(0xFF121414), pColor, 0.08f)
        return PaletteSwatchPreview(
            primary = pColor,
            secondary = sColor,
            tertiary = tColor,
            surfaceLight = surfaceLight,
            surfaceDark = surfaceDark
        )
    }

    /**
     * Derives a complete, accessible Material 3 Light or Dark ColorScheme
     * from the user's chosen Primary, Secondary, and Tertiary colors.
     */
    fun buildCustomColorScheme(
        primaryArgb: Int,
        secondaryArgb: Int,
        tertiaryArgb: Int,
        darkTheme: Boolean
    ): ColorScheme {
        val pRaw = Color(primaryArgb or 0xFF000000.toInt())
        val sRaw = Color(secondaryArgb or 0xFF000000.toInt())
        val tRaw = Color(tertiaryArgb or 0xFF000000.toInt())

        return if (!darkTheme) {
            val primary = tuneLightAccent(pRaw)
            val secondary = tuneLightAccent(sRaw)
            val tertiary = tuneLightAccent(tRaw)

            val primaryContainer = softLightContainer(pRaw)
            val secondaryContainer = softLightContainer(sRaw)
            val tertiaryContainer = softLightContainer(tRaw)

            val bg = lerp(Color(0xFFF9F8F6), pRaw, 0.045f)
            val ink = lerp(Color(0xFF1A1E1D), pRaw, 0.09f)
            val mutedInk = lerp(Color(0xFF555E5B), pRaw, 0.14f)
            val containerLow = lerp(Color(0xFFFCFBFA), pRaw, 0.025f)
            val container = lerp(Color(0xFFF1EFEA), pRaw, 0.065f)
            val containerHigh = lerp(Color(0xFFE7E4DE), pRaw, 0.085f)
            val outlineVariant = lerp(Color(0xFFD6D3CC), pRaw, 0.12f)

            lightColorScheme(
                primary = primary,
                onPrimary = accessibleOnColor(primary),
                primaryContainer = primaryContainer,
                onPrimaryContainer = deepContainerInk(pRaw),
                secondary = secondary,
                onSecondary = accessibleOnColor(secondary),
                secondaryContainer = secondaryContainer,
                onSecondaryContainer = deepContainerInk(sRaw),
                tertiary = tertiary,
                onTertiary = accessibleOnColor(tertiary),
                tertiaryContainer = tertiaryContainer,
                onTertiaryContainer = deepContainerInk(tRaw),
                background = bg,
                onBackground = ink,
                surface = bg,
                onSurface = ink,
                surfaceVariant = container,
                onSurfaceVariant = mutedInk,
                surfaceContainerLowest = SurfaceWhite,
                surfaceContainerLow = containerLow,
                surfaceContainer = container,
                surfaceContainerHigh = containerHigh,
                outline = mutedInk,
                outlineVariant = outlineVariant,
                error = ErrorClay,
                onError = OnErrorClay,
                errorContainer = ErrorClayContainer,
                onErrorContainer = OnErrorClayContainer
            )
        } else {
            val primary = tuneDarkAccent(pRaw)
            val secondary = tuneDarkAccent(sRaw)
            val tertiary = tuneDarkAccent(tRaw)

            val primaryContainer = deepDarkContainer(pRaw)
            val secondaryContainer = deepDarkContainer(sRaw)
            val tertiaryContainer = deepDarkContainer(tRaw)

            val bg = lerp(Color(0xFF121414), pRaw, 0.065f)
            val ink = lerp(Color(0xFFECEFEA), pRaw, 0.05f)
            val mutedInk = lerp(Color(0xFFAEB5B2), pRaw, 0.10f)
            val containerLowest = lerp(Color(0xFF0C0E0E), pRaw, 0.04f)
            val containerLow = lerp(Color(0xFF181B1B), pRaw, 0.08f)
            val container = lerp(Color(0xFF202424), pRaw, 0.10f)
            val containerHigh = lerp(Color(0xFF292E2E), pRaw, 0.12f)
            val outlineVariant = lerp(Color(0xFF363D3C), pRaw, 0.15f)

            darkColorScheme(
                primary = primary,
                onPrimary = accessibleOnColor(primary),
                primaryContainer = primaryContainer,
                onPrimaryContainer = softLightContainer(pRaw),
                secondary = secondary,
                onSecondary = accessibleOnColor(secondary),
                secondaryContainer = secondaryContainer,
                onSecondaryContainer = softLightContainer(sRaw),
                tertiary = tertiary,
                onTertiary = accessibleOnColor(tertiary),
                tertiaryContainer = tertiaryContainer,
                onTertiaryContainer = softLightContainer(tRaw),
                background = bg,
                onBackground = ink,
                surface = bg,
                onSurface = ink,
                surfaceVariant = container,
                onSurfaceVariant = mutedInk,
                surfaceContainerLowest = containerLowest,
                surfaceContainerLow = containerLow,
                surfaceContainer = container,
                surfaceContainerHigh = containerHigh,
                outline = mutedInk,
                outlineVariant = outlineVariant,
                error = DarkErrorClay,
                onError = DarkOnErrorClay,
                errorContainer = DarkErrorClayContainer,
                onErrorContainer = DarkOnErrorClayContainer
            )
        }
    }

    /** Ensures accents remain crisp against light backgrounds (not washed-out pale white). */
    private fun tuneLightAccent(color: Color): Color {
        val hsv = rgbToHsv(color.toArgb())
        val adjustedValue = if (hsv.value > 0.78f && hsv.saturation < 0.45f) {
            0.55f
        } else {
            hsv.value.coerceIn(0.24f, 0.76f)
        }
        return Color(hsvToArgb(hsv.hue, hsv.saturation, adjustedValue))
    }

    /** Lifts dark/saturated seeds into luminous, comfortable dark-mode accents. */
    private fun tuneDarkAccent(color: Color): Color {
        val hsv = rgbToHsv(color.toArgb())
        val sat = (hsv.saturation * 0.78f).coerceIn(0.18f, 0.68f)
        val value = max(hsv.value, 0.78f).coerceAtMost(0.94f)
        return Color(hsvToArgb(hsv.hue, sat, value))
    }

    private fun softLightContainer(seed: Color): Color =
        lerp(Color(0xFFFFFFFF), seed, 0.22f)

    private fun deepContainerInk(seed: Color): Color {
        val hsv = rgbToHsv(seed.toArgb())
        return Color(hsvToArgb(hsv.hue, (hsv.saturation * 0.9f).coerceAtMost(0.85f), 0.22f))
    }

    private fun deepDarkContainer(seed: Color): Color {
        val hsv = rgbToHsv(seed.toArgb())
        return Color(hsvToArgb(hsv.hue, (hsv.saturation * 0.75f).coerceIn(0.20f, 0.68f), 0.34f))
    }

    private fun accessibleOnColor(background: Color): Color {
        return if (background.luminance() > 0.40f) {
            Color(0xFF141817)
        } else {
            Color(0xFFFFFFFF)
        }
    }
}

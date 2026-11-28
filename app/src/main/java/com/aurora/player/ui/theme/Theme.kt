package com.aurora.player.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.core.graphics.ColorUtils
import androidx.core.view.WindowCompat
import com.aurora.player.data.Settings

data class NamedPalette(val name: String, val seed: Color)

val Palettes = listOf(
    NamedPalette("نئون آبی", Color(0xFF536DFE)),
    NamedPalette("شفق", Color(0xFF7C4DFF)),
    NamedPalette("اقیانوس", Color(0xFF0288D1)),
    NamedPalette("غروب", Color(0xFFFF7043)),
    NamedPalette("جنگل", Color(0xFF2E7D32)),
    NamedPalette("رز", Color(0xFFE91E63)),
    NamedPalette("نئون", Color(0xFF00BFA5)),
    NamedPalette("طلایی", Color(0xFFFFA000)),
    NamedPalette("نیمه‌شب", Color(0xFF3949AB)),
    NamedPalette("یاسی", Color(0xFFAB47BC)),
    NamedPalette("قهوه", Color(0xFF8D6E63)),
    NamedPalette("یخی", Color(0xFF26C6DA)),
    NamedPalette("تک‌رنگ", Color(0xFF78909C)),
)

/** ساخت یک طرح رنگی کامل Material 3 از یک رنگ پایه. */
fun schemeFromSeed(seed: Color, dark: Boolean, amoled: Boolean): ColorScheme {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(seed.toArgb(), hsl)
    val h = hsl[0]
    val s = hsl[1].coerceAtLeast(0.15f)
    fun c(hue: Float, sat: Float, light: Float) =
        Color(ColorUtils.HSLToColor(floatArrayOf(((hue % 360f) + 360f) % 360f, sat.coerceIn(0f, 1f), light.coerceIn(0f, 1f))))

    return if (dark) {
        val bg = if (amoled) Color.Black else c(h, s * 0.18f, 0.07f)
        darkColorScheme(
            primary = c(h, s * 0.9f, 0.74f), onPrimary = c(h, s, 0.14f),
            primaryContainer = c(h, s * 0.6f, 0.28f), onPrimaryContainer = c(h, s, 0.92f),
            secondary = c(h + 25, s * 0.45f, 0.74f), onSecondary = c(h + 25, s * 0.5f, 0.15f),
            secondaryContainer = c(h + 25, s * 0.3f, 0.24f), onSecondaryContainer = c(h + 25, s * 0.4f, 0.92f),
            tertiary = c(h - 50, s * 0.55f, 0.74f), onTertiary = c(h - 50, s * 0.5f, 0.15f),
            tertiaryContainer = c(h - 50, s * 0.4f, 0.26f), onTertiaryContainer = c(h - 50, s * 0.4f, 0.92f),
            background = bg, onBackground = c(h, s * 0.1f, 0.93f),
            surface = bg, onSurface = c(h, s * 0.1f, 0.93f),
            surfaceVariant = if (amoled) c(h, s * 0.15f, 0.11f) else c(h, s * 0.16f, 0.18f),
            onSurfaceVariant = c(h, s * 0.12f, 0.76f),
            surfaceContainerLowest = if (amoled) Color.Black else c(h, s * 0.18f, 0.05f),
            surfaceContainerLow = if (amoled) c(h, s * 0.1f, 0.04f) else c(h, s * 0.17f, 0.09f),
            surfaceContainer = if (amoled) c(h, s * 0.12f, 0.06f) else c(h, s * 0.17f, 0.11f),
            surfaceContainerHigh = if (amoled) c(h, s * 0.14f, 0.09f) else c(h, s * 0.17f, 0.14f),
            surfaceContainerHighest = if (amoled) c(h, s * 0.15f, 0.12f) else c(h, s * 0.17f, 0.18f),
            outline = c(h, s * 0.1f, 0.5f), outlineVariant = c(h, s * 0.1f, 0.28f),
        )
    } else {
        val bg = c(h, s * 0.35f, 0.985f)
        lightColorScheme(
            primary = c(h, s * 0.85f, 0.42f), onPrimary = Color.White,
            primaryContainer = c(h, s * 0.9f, 0.9f), onPrimaryContainer = c(h, s, 0.14f),
            secondary = c(h + 25, s * 0.35f, 0.42f), onSecondary = Color.White,
            secondaryContainer = c(h + 25, s * 0.5f, 0.9f), onSecondaryContainer = c(h + 25, s * 0.5f, 0.14f),
            tertiary = c(h - 50, s * 0.5f, 0.42f), onTertiary = Color.White,
            tertiaryContainer = c(h - 50, s * 0.6f, 0.9f), onTertiaryContainer = c(h - 50, s * 0.5f, 0.14f),
            background = bg, onBackground = c(h, s * 0.15f, 0.1f),
            surface = bg, onSurface = c(h, s * 0.15f, 0.1f),
            surfaceVariant = c(h, s * 0.3f, 0.92f), onSurfaceVariant = c(h, s * 0.12f, 0.32f),
            surfaceContainerLowest = Color.White,
            surfaceContainerLow = c(h, s * 0.35f, 0.965f),
            surfaceContainer = c(h, s * 0.35f, 0.945f),
            surfaceContainerHigh = c(h, s * 0.35f, 0.925f),
            surfaceContainerHighest = c(h, s * 0.35f, 0.9f),
            outline = c(h, s * 0.1f, 0.5f), outlineVariant = c(h, s * 0.15f, 0.82f),
        )
    }
}

@Composable
private fun ColorScheme.animated(): ColorScheme {
    val spec = tween<Color>(600)
    val primary by animateColorAsState(this.primary, spec, label = "p")
    val primaryContainer by animateColorAsState(this.primaryContainer, spec, label = "pc")
    val onPrimaryContainer by animateColorAsState(this.onPrimaryContainer, spec, label = "opc")
    val secondaryContainer by animateColorAsState(this.secondaryContainer, spec, label = "sc")
    val background by animateColorAsState(this.background, spec, label = "bg")
    val surface by animateColorAsState(this.surface, spec, label = "s")
    val surfaceVariant by animateColorAsState(this.surfaceVariant, spec, label = "sv")
    val surfaceContainerHigh by animateColorAsState(this.surfaceContainerHigh, spec, label = "sch")
    val surfaceContainer by animateColorAsState(this.surfaceContainer, spec, label = "scn")
    return copy(
        primary = primary, primaryContainer = primaryContainer, onPrimaryContainer = onPrimaryContainer,
        secondaryContainer = secondaryContainer, background = background, surface = surface,
        surfaceVariant = surfaceVariant, surfaceContainerHigh = surfaceContainerHigh, surfaceContainer = surfaceContainer,
    )
}

private val AppTypography = Typography().let { t ->
    t.copy(
        headlineSmall = t.headlineSmall.copy(fontWeight = FontWeight.Bold),
        titleLarge = t.titleLarge.copy(fontWeight = FontWeight.Bold),
    )
}

@Composable
fun AuroraTheme(settings: Settings, artSeed: Color?, content: @Composable () -> Unit) {
    val systemDark = isSystemInDarkTheme()
    val dark = when (settings.themeMode) {
        1 -> false
        2, 3 -> true
        else -> systemDark
    }
    val amoled = settings.themeMode == 3
    val ctx = LocalContext.current

    val base: ColorScheme = when {
        settings.artColor && artSeed != null -> schemeFromSeed(artSeed, dark, amoled)
        settings.dynamicColor && Build.VERSION.SDK_INT >= 31 -> {
            val d = if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
            if (amoled) d.copy(background = Color.Black, surface = Color.Black) else d
        }
        else -> schemeFromSeed(Palettes[settings.palette.coerceIn(0, Palettes.lastIndex)].seed, dark, amoled)
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val ctl = WindowCompat.getInsetsController(window, view)
            ctl.isAppearanceLightStatusBars = !dark
            ctl.isAppearanceLightNavigationBars = !dark
        }
    }

    MaterialTheme(colorScheme = base.animated(), typography = AppTypography, content = content)
}

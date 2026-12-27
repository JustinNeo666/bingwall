package com.bingwall

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowInsetsControllerCompat
import com.materialkolor.dynamiccolor.ColorSpec
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.Colors
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeColorSpec
import top.yukonga.miuix.kmp.theme.ThemeController
import top.yukonga.miuix.kmp.theme.ThemePaletteStyle

/** Page backdrop used by Miuix glass components such as GlassDropdownPreference. */
val LocalMiuixPageBackdrop = compositionLocalOf<LayerBackdrop?> { null }

/** Lets the page-level back handlers yield to an open Miuix dropdown popup. */
val LocalMiuixDropdownExpandedChange = compositionLocalOf<(Boolean) -> Unit> { {} }

/**
 * Miuix theme adapter copied from KernelSU's current ThemeController setup.
 * The configuration names, defaults and colour-spec downgrade rules are kept
 * identical so BingWall's MIUIX interface matches KernelSU's Miuix look.
 */
@Composable
fun MiuixBingWallTheme(
    options: ThemeOptions,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val systemDarkTheme = isSystemInDarkTheme()
    val colorMode = ColorMode.fromValue(options.colorMode)
    val darkTheme = colorMode.isDark || (colorMode.isSystem && systemDarkTheme)
    val controller = rememberThemeController(options, colorMode, darkTheme, context)

    MiuixTheme(controller = controller) {
        LaunchedEffect(darkTheme) {
            val window = (context as? Activity)?.window ?: return@LaunchedEffect
            WindowInsetsControllerCompat(window, window.decorView).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
        val colors = MiuixTheme.colorScheme
        val pureBlack = options.miuixPureBlack && colorMode.isMonet && darkTheme
        MiuixTheme(colors = if (pureBlack) colors.withPureBlackBackground() else colors) {
            content()
        }
    }
}

@Composable
private fun rememberThemeController(
    options: ThemeOptions,
    colorMode: ColorMode,
    darkTheme: Boolean,
    context: android.content.Context,
): ThemeController {
    val paletteStyle = remember(options.paletteStyle) {
        try {
            PaletteStyle.valueOf(options.paletteStyle)
        } catch (_: Throwable) {
            PaletteStyle.TonalSpot
        }
    }
    val requestedSpec = remember(options.colorSpec) {
        try {
            ColorSpec.SpecVersion.valueOf(options.colorSpec)
        } catch (_: Throwable) {
            ColorSpec.SpecVersion.SPEC_2025
        }
    }
    val seed = when {
        options.keyColor != 0 -> Color(options.keyColor)
        colorMode.isMonet -> {
            if (darkTheme) dynamicDarkColorScheme(context).primary
            else dynamicLightColorScheme(context).primary
        }
        else -> null
    }
    val effectiveSpec = remember(requestedSpec, paletteStyle) {
        requestedSpec.effectiveFor(paletteStyle)
    }
    return remember(colorMode, seed, darkTheme, paletteStyle, effectiveSpec) {
        ThemeController(
            colorSchemeMode = when (colorMode) {
                ColorMode.SYSTEM -> ColorSchemeMode.System
                ColorMode.LIGHT -> ColorSchemeMode.Light
                ColorMode.DARK -> ColorSchemeMode.Dark
                ColorMode.MONET_SYSTEM -> ColorSchemeMode.MonetSystem
                ColorMode.MONET_LIGHT -> ColorSchemeMode.MonetLight
                ColorMode.MONET_DARK, ColorMode.DARK_AMOLED -> ColorSchemeMode.MonetDark
            },
            keyColor = seed,
            isDark = darkTheme,
            paletteStyle = ThemePaletteStyle.valueOf(paletteStyle.name),
            colorSpec = if (effectiveSpec == ColorSpec.SpecVersion.SPEC_2025) {
                ThemeColorSpec.Spec2025
            } else {
                ThemeColorSpec.Spec2021
            },
        )
    }
}

internal fun Colors.withPureBlackBackground(): Colors =
    copy(background = Color.Black, surface = Color.Black)

/** Miuix's glass effects only work when RuntimeShader is available (API 33+). */
@Composable
internal fun miuixBlurAvailable(): Boolean = isRuntimeShaderSupported()

@Composable
internal fun rememberMiuixBackdrop(enabled: Boolean): LayerBackdrop? {
    if (!enabled || !miuixBlurAvailable()) return null
    return rememberLayerBackdrop(backgroundColor = MiuixTheme.colorScheme.surface)
}

package com.bingwall

import android.content.Context
import com.materialkolor.dynamiccolor.ColorSpec

/**
 * MIUIX/MD3E appearance settings introduced in BingWall 2.3.0.
 *
 * Stored in the existing BingWall preferences so the default MIUIX style is
 * picked up on first install and on upgrade from 2.2.0 (which had no style
 * preference). An explicit MD3E choice is then preserved for later launches.
 */
object ThemeStore {
    private const val KEY_UI_STYLE = "ui_style"
    private const val KEY_THEME_MODE = "color_mode"
    private const val KEY_MIUIX_MONET = "miuix_monet"
    private const val KEY_MIUIX_PURE_BLACK = "miuix_pure_black"
    private const val KEY_MIUIX_KEY_COLOR = "key_color"
    private const val KEY_PALETTE_STYLE = "color_style"
    private const val KEY_COLOR_SPEC = "color_spec"
    private const val KEY_ENABLE_BLUR = "enable_blur"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(Config.PREFS_NAME, Context.MODE_PRIVATE)

    fun themeOptions(context: Context): ThemeOptions {
        val prefs = prefs(context)
        val style = UiStyle.fromValue(prefs.getString(KEY_UI_STYLE, UiStyle.MIUIX))
        val colorMode = ColorMode.fromValue(prefs.getInt(KEY_THEME_MODE, ColorMode.SYSTEM.value))
        val paletteStyle = try {
            PaletteStyle.valueOf(prefs.getString(KEY_PALETTE_STYLE, PaletteStyle.TonalSpot.name)!!)
        } catch (_: Throwable) {
            PaletteStyle.TonalSpot
        }
        val colorSpec = try {
            ColorSpec.SpecVersion.valueOf(
                prefs.getString(KEY_COLOR_SPEC, ColorSpec.SpecVersion.SPEC_2025.name)!!,
            )
        } catch (_: Throwable) {
            ColorSpec.SpecVersion.SPEC_2025
        }
        return ThemeOptions(
            uiStyle = style,
            colorMode = colorMode.value,
            miuixMonet = prefs.getBoolean(KEY_MIUIX_MONET, false),
            miuixPureBlack = prefs.getBoolean(KEY_MIUIX_PURE_BLACK, false),
            keyColor = prefs.getInt(KEY_MIUIX_KEY_COLOR, 0),
            paletteStyle = paletteStyle.name,
            colorSpec = colorSpec.name,
            enableBlur = prefs.getBoolean(KEY_ENABLE_BLUR, true),
        )
    }

    fun setUiStyle(context: Context, style: String) {
        prefs(context).edit().putString(KEY_UI_STYLE, UiStyle.fromValue(style)).apply()
    }

    fun setThemeMode(context: Context, mode: Int) {
        prefs(context).edit().putInt(KEY_THEME_MODE, ColorMode.fromValue(mode).value).apply()
    }

    fun setMiuixMonet(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_MIUIX_MONET, enabled).apply()
    }

    fun setMiuixPureBlack(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_MIUIX_PURE_BLACK, enabled).apply()
    }

    fun setKeyColor(context: Context, color: Int) {
        prefs(context).edit().putInt(KEY_MIUIX_KEY_COLOR, color).apply()
    }

    fun setPaletteStyle(context: Context, style: String) {
        val value = try {
            PaletteStyle.valueOf(style).name
        } catch (_: Throwable) {
            PaletteStyle.TonalSpot.name
        }
        prefs(context).edit().putString(KEY_PALETTE_STYLE, value).apply()
    }

    fun setColorSpec(context: Context, spec: String) {
        val value = try {
            ColorSpec.SpecVersion.valueOf(spec).name
        } catch (_: Throwable) {
            ColorSpec.SpecVersion.SPEC_2025.name
        }
        prefs(context).edit().putString(KEY_COLOR_SPEC, value).apply()
    }

    fun setEnableBlur(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_ENABLE_BLUR, enabled).apply()
    }
}

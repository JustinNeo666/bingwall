package com.bingwall

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.materialkolor.dynamiccolor.ColorSpec

/**
 * The two interfaces provided by BingWall 2.3.0.
 *
 * MD3E is the Material 3 Expressive interface inherited from BingWall 2.2.0.
 * MIUIX is powered by the same Miuix theme configuration used by KernelSU.
 */
object UiStyle {
    const val MD3E = "md3e"
    const val MIUIX = "miuix"

    val all = listOf(MD3E, MIUIX)

    fun fromValue(value: String?): String = if (value == MD3E) MD3E else MIUIX
}

data class ThemeOptions(
    val uiStyle: String = UiStyle.MIUIX,
    val colorMode: Int = ColorMode.SYSTEM.value,
    val miuixMonet: Boolean = false,
    val miuixPureBlack: Boolean = false,
    val keyColor: Int = 0,
    val paletteStyle: String = PaletteStyle.TonalSpot.name,
    val colorSpec: String = ColorSpec.SpecVersion.SPEC_2025.name,
    val enableBlur: Boolean = true,
)

/** Actions supplied to the Miuix appearance page; implemented by AppController. */
interface MiuixThemeActions {
    fun setColorMode(mode: Int)
    fun setMiuixMonet(enabled: Boolean)
    fun setMiuixPureBlack(enabled: Boolean)
    fun setKeyColor(color: Int)
    fun setPaletteStyle(style: String)
    fun setColorSpec(spec: String)
    fun setEnableBlur(enabled: Boolean)
}

/**
 * KernelSU's color-mode model, copied so the Miuix theme behaves the same way.
 */
enum class ColorMode(val value: Int) {
    SYSTEM(0),
    LIGHT(1),
    DARK(2),
    MONET_SYSTEM(3),
    MONET_LIGHT(4),
    MONET_DARK(5),
    DARK_AMOLED(6);

    companion object {
        fun fromValue(value: Int) = entries.find { it.value == value } ?: SYSTEM
    }

    val isSystem: Boolean get() = value == 0 || value == 3
    val isDark: Boolean get() = value == 2 || value == 5 || value == 6
    val isAmoled: Boolean get() = value == 6
    val isMonet: Boolean get() = value >= 3

    fun toNonMonetMode(): Int = when (this) {
        MONET_SYSTEM -> SYSTEM.value
        MONET_LIGHT -> LIGHT.value
        MONET_DARK, DARK_AMOLED -> DARK.value
        else -> value
    }

    fun toMonetMode(): Int = when (this) {
        SYSTEM -> MONET_SYSTEM.value
        LIGHT -> MONET_LIGHT.value
        DARK -> MONET_DARK.value
        else -> value
    }
}

enum class PaletteStyle {
    TonalSpot,
    Neutral,
    Vibrant,
    Expressive,
    Rainbow,
    FruitSalad,
    Monochrome,
    Fidelity,
    Content,
    Cmf,
}

val PaletteStyle.supportsSpec2025: Boolean
    get() = this == PaletteStyle.TonalSpot ||
        this == PaletteStyle.Neutral ||
        this == PaletteStyle.Vibrant ||
        this == PaletteStyle.Expressive

fun ColorSpec.SpecVersion.effectiveFor(style: PaletteStyle): ColorSpec.SpecVersion =
    when {
        style == PaletteStyle.Cmf -> ColorSpec.SpecVersion.SPEC_2026
        this == ColorSpec.SpecVersion.SPEC_2026 -> ColorSpec.SpecVersion.SPEC_2021
        this == ColorSpec.SpecVersion.SPEC_2025 && !style.supportsSpec2025 -> ColorSpec.SpecVersion.SPEC_2021
        else -> this
    }

/** KernelSU's selectable key colors, in the same order. */
val keyColorOptions = listOf(
    Color(0xFFF44336).toArgb(),
    Color(0xFFE91E63).toArgb(),
    Color(0xFF9C27B0).toArgb(),
    Color(0xFF673AB7).toArgb(),
    Color(0xFF3F51B5).toArgb(),
    Color(0xFF2196F3).toArgb(),
    Color(0xFF00BCD4).toArgb(),
    Color(0xFF009688).toArgb(),
    Color(0xFF4FAF50).toArgb(),
    Color(0xFFFFEB3B).toArgb(),
    Color(0xFFFFC107).toArgb(),
    Color(0xFFFF9800).toArgb(),
    Color(0xFF795548).toArgb(),
    Color(0xFF607D8F).toArgb(),
    Color(0xFFFF9CA8).toArgb(),
)

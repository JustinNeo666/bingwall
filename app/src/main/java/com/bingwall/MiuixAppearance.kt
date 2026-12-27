package com.bingwall

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.materialkolor.dynamiccolor.ColorSpec
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * Miuix theme page mirroring KernelSU's current ColorPaletteScreenMiuix:
 * follow-system, light/dark, Monet, key colour, palette style, colour spec,
 * pure black and blur.
 */
@Composable
internal fun MiuixAppearanceScreen(
    actions: MiuixThemeActions,
    theme: ThemeOptions,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val onDropdownExpandedChange = LocalMiuixDropdownExpandedChange.current
    val mode = ColorMode.fromValue(theme.colorMode)
    val systemDark = isSystemInDarkTheme()
    val isDark = mode.isDark || (mode.isSystem && systemDark)
    val paletteStyle = remember(theme.paletteStyle) {
        try {
            PaletteStyle.valueOf(theme.paletteStyle)
        } catch (_: Throwable) {
            PaletteStyle.TonalSpot
        }
    }
    val isCmf = paletteStyle == PaletteStyle.Cmf
    val specs = if (isCmf) {
        listOf(ColorSpec.SpecVersion.SPEC_2026)
    } else {
        ColorSpec.SpecVersion.entries.filter { it != ColorSpec.SpecVersion.SPEC_2026 }
    }
    val specItems = specs.map { it.name }
    val specIndex = specs.indexOfFirst { it.name == theme.colorSpec }.coerceAtLeast(0)
    val styles = PaletteStyle.entries
    val styleIndex = styles.indexOfFirst { it.name == theme.paletteStyle }.coerceAtLeast(0)
    val colorLabels = listOf(stringResource(R.string.appearance_key_color_default)) +
        listOf(
            R.string.color_red,
            R.string.color_pink,
            R.string.color_purple,
            R.string.color_deep_purple,
            R.string.color_indigo,
            R.string.color_blue,
            R.string.color_cyan,
            R.string.color_teal,
            R.string.color_green,
            R.string.color_yellow,
            R.string.color_amber,
            R.string.color_orange,
            R.string.color_brown,
            R.string.color_blue_grey,
            R.string.color_sakura,
        ).map { stringResource(it) }
    val colorValues = listOf(0) + keyColorOptions
    val colorIndex = colorValues.indexOf(theme.keyColor).takeIf { it >= 0 } ?: 0
    val lightMode = if (theme.miuixMonet) ColorMode.MONET_LIGHT else ColorMode.LIGHT
    val darkMode = if (theme.miuixMonet) ColorMode.MONET_DARK else ColorMode.DARK
    val blurAvailable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 8.dp,
            bottom = contentPadding.calculateBottomPadding() + 26.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            MiuixSection(title = stringResource(R.string.appearance_section_miuix)) {
                SwitchPreference(
                    title = stringResource(R.string.appearance_follow_system),
                    checked = mode.isSystem,
                    onCheckedChange = { followSystem ->
                        val next = if (followSystem) {
                            if (theme.miuixMonet) ColorMode.MONET_SYSTEM else ColorMode.SYSTEM
                        } else if (theme.miuixMonet) {
                            if (isDark) ColorMode.MONET_DARK else ColorMode.MONET_LIGHT
                        } else {
                            if (isDark) ColorMode.DARK else ColorMode.LIGHT
                        }
                        actions.setColorMode(next.value)
                    },
                )
                GlassDropdownPreference(
                    backdrop = LocalMiuixPageBackdrop.current,
                    onExpandedChange = onDropdownExpandedChange,
                    items = listOf(
                        stringResource(R.string.appearance_color_mode_light),
                        stringResource(R.string.appearance_color_mode_dark),
                    ),
                    selectedIndex = if (isDark) 1 else 0,
                    title = stringResource(R.string.appearance_color_mode),
                    enabled = !mode.isSystem,
                    onSelectedIndexChange = { index ->
                        actions.setColorMode(
                            if (index == 0) lightMode.value else darkMode.value,
                        )
                    },
                )
                SwitchPreference(
                    title = stringResource(R.string.appearance_monet),
                    checked = theme.miuixMonet,
                    onCheckedChange = { actions.setMiuixMonet(it) },
                )
                if (theme.miuixMonet) {
                    GlassDropdownPreference(
                        backdrop = LocalMiuixPageBackdrop.current,
                        onExpandedChange = onDropdownExpandedChange,
                        items = colorLabels,
                        selectedIndex = colorIndex,
                        title = stringResource(R.string.appearance_key_color),
                        onSelectedIndexChange = { index ->
                            colorValues.getOrNull(index)?.let { actions.setKeyColor(it) }
                        },
                    )
                    GlassDropdownPreference(
                        backdrop = LocalMiuixPageBackdrop.current,
                        onExpandedChange = onDropdownExpandedChange,
                        items = styles.map { it.name },
                        selectedIndex = styleIndex,
                        title = stringResource(R.string.appearance_color_style),
                        onSelectedIndexChange = { index ->
                            styles.getOrNull(index)?.let { actions.setPaletteStyle(it.name) }
                        },
                    )
                    GlassDropdownPreference(
                        backdrop = LocalMiuixPageBackdrop.current,
                        onExpandedChange = onDropdownExpandedChange,
                        items = specItems,
                        selectedIndex = specIndex,
                        title = stringResource(R.string.appearance_color_spec),
                        enabled = !isCmf,
                        onSelectedIndexChange = { index ->
                            specs.getOrNull(index)?.let { actions.setColorSpec(it.name) }
                        },
                    )
                    SwitchPreference(
                        title = stringResource(R.string.appearance_pure_black),
                        summary = stringResource(R.string.appearance_pure_black_summary),
                        checked = theme.miuixPureBlack,
                        onCheckedChange = { actions.setMiuixPureBlack(it) },
                    )
                }
                if (blurAvailable) {
                    SwitchPreference(
                        title = stringResource(R.string.appearance_enable_blur),
                        summary = stringResource(R.string.appearance_enable_blur_summary),
                        checked = theme.enableBlur,
                        onCheckedChange = { actions.setEnableBlur(it) },
                    )
                } else {
                    Text(
                        text = stringResource(R.string.appearance_blur_android13),
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                }
            }
        }
        item {
            Card(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                insideMargin = PaddingValues(16.dp),
            ) {
                Text(
                    text = stringResource(R.string.appearance_md3e_note),
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
    }
}


package com.bingwall

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModelProvider
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner

/**
 * BingWall 2.3.0 entry point.
 *
 * MIUIX is the default for both fresh installs and upgrades from 2.2.0. The
 * Material 3 Expressive UI remains available through the interface style
 * setting and shares the same navigation state.
 */
@Composable
fun BingWallApp() {
    val context = LocalContext.current
    val activity = context as ComponentActivity
    val viewModel = remember(activity) {
        ViewModelProvider(activity).get(AppViewModel::class.java)
    }
    val controller = viewModel.controller
    val ui by controller.ui.collectAsState()
    var destinationIndex by rememberSaveable { mutableIntStateOf(0) }
    var showAppearance by rememberSaveable { mutableStateOf(false) }

    if (ui.settings.theme.uiStyle == UiStyle.MIUIX) {
        CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides activity) {
            MiuixBingWallTheme(options = ui.settings.theme) {
                BingWallMiuixApp(
                    controller = controller,
                    ui = ui,
                    destinationIndex = destinationIndex,
                    onDestinationIndex = { destinationIndex = it },
                    showAppearance = showAppearance,
                    onShowAppearance = { showAppearance = it },
                )
            }
        }
    } else {
        LaunchedEffect(ui.settings.theme.uiStyle) {
            if (showAppearance) showAppearance = false
        }
        BingWallMaterialApp(
            controller = controller,
            ui = ui,
            destinationIndex = destinationIndex,
            onDestinationIndex = { destinationIndex = it },
        )
    }
}

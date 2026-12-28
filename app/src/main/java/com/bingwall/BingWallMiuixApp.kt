package com.bingwall

import android.content.BroadcastReceiver
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import androidx.activity.BackEventCompat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.NavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarItem
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.SnackbarHost
import top.yukonga.miuix.kmp.basic.SnackbarHostState
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.icon.symbol.HomeScreen
import top.yukonga.miuix.kmp.icon.symbol.Settings
import top.yukonga.miuix.kmp.icon.symbol.Wallpaper
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowDialog
import kotlin.math.roundToInt
import java.util.Locale

private enum class MiuixDestination(val labelRes: Int) {
    HOME(R.string.nav_home),
    MANUAL(R.string.nav_manual),
    SETTINGS(R.string.nav_settings),
}

@Composable
fun BingWallMiuixApp(
    controller: AppController,
    ui: AppUiState,
    destinationIndex: Int,
    onDestinationIndex: (Int) -> Unit,
    showAppearance: Boolean,
    onShowAppearance: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var showTargetDialog by remember { mutableStateOf(false) }
    var targetForApply by remember { mutableStateOf<Int?>(null) }
    var showIntervalDialog by remember { mutableStateOf(false) }
    var showQualityDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showExitManualConfirm by remember { mutableStateOf(false) }
    var dropdownExpandedCount by remember { mutableIntStateOf(0) }
    var pendingIntervalAfterTarget by remember { mutableStateOf(false) }
    var pendingRegion by remember { mutableStateOf<String?>(null) }

    var permissions by remember { mutableStateOf(BackgroundPermissionChecker.read(context)) }
    var showPermissionDialog by rememberSaveable { mutableStateOf(false) }
    var permissionPromptDismissed by remember {
        mutableStateOf(Config.get(context).permissionPromptDismissed())
    }

    fun refreshPermissions(showIfMissing: Boolean) {
        permissions = BackgroundPermissionChecker.read(context)
        if (showIfMissing && !permissions.allGranted && !permissionPromptDismissed) {
            showPermissionDialog = true
        }
    }

    fun neverAskPermissions() {
        Config.get(context).setPermissionPromptDismissed(true)
        permissionPromptDismissed = true
        showPermissionDialog = false
    }

    fun applyRegion(region: String) {
        if (Config.get(context).region() == region) {
            return
        }
        Config.get(context).setRegion(region)
        controller.onRegionChanged()
        (context as? androidx.activity.ComponentActivity)?.recreate()
    }

    LaunchedEffect(controller, permissionPromptDismissed) {
        if (!permissions.allGranted && !permissionPromptDismissed) showPermissionDialog = true
    }
    LaunchedEffect(permissions) {
        if (permissions.allGranted) showPermissionDialog = false
    }
    LaunchedEffect(ui.messageSeq) {
        ui.message?.let { snackbarHostState.showSnackbar(it) }
    }

    DisposableEffect(context) {
        val activity = context as? androidx.activity.ComponentActivity
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshPermissions(showIfMissing = true)
                controller.refreshHomeOnly()
            }
        }
        activity?.lifecycle?.addObserver(observer)
        onDispose { activity?.lifecycle?.removeObserver(observer) }
    }

    DisposableEffect(controller, context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(receiverContext: android.content.Context?, intent: Intent?) {
                if (intent?.action == DailyCacheJobService.ACTION_CACHE_UPDATED) {
                    controller.refreshAll()
                }
            }
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(DailyCacheJobService.ACTION_CACHE_UPDATED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        onDispose { context.unregisterReceiver(receiver) }
    }

    LaunchedEffect(showPermissionDialog, permissions, permissionPromptDismissed) {
        if (!showPermissionDialog && !permissionPromptDismissed && !permissions.allGranted) {
            delay(20_000)
            showPermissionDialog = true
        }
    }

    val destination = MiuixDestination.entries[
        destinationIndex.coerceIn(0, MiuixDestination.entries.lastIndex),
    ]
    val regionMandatory = ui.settings.region.isEmpty()
    val anyDialogOpen = showTargetDialog || showIntervalDialog || showQualityDialog ||
        showDeleteConfirm || showExitManualConfirm || showPermissionDialog ||
        regionMandatory || pendingIntervalAfterTarget
    val anyBackBlocked = anyDialogOpen || dropdownExpandedCount > 0

    var predictiveBackProgress by remember { mutableFloatStateOf(0f) }
    var predictiveBackEdge by remember { mutableIntStateOf(BackEventCompat.EDGE_LEFT) }
    var appearanceBackProgress by remember { mutableFloatStateOf(0f) }
    var appearanceBackEdge by remember { mutableIntStateOf(BackEventCompat.EDGE_LEFT) }
    val backAvailable = (showAppearance || destination != MiuixDestination.HOME) && !anyBackBlocked
    val predictiveBackEnabled = backAvailable && ui.settings.predictiveBack
    val plainBackEnabled = backAvailable && !ui.settings.predictiveBack
    PredictiveBackHandler(enabled = predictiveBackEnabled) { progress ->
        val closesAppearance = showAppearance
        try {
            progress.collect { event ->
                if (closesAppearance) {
                    appearanceBackProgress = event.progress
                    appearanceBackEdge = event.swipeEdge
                } else {
                    predictiveBackProgress = event.progress
                    predictiveBackEdge = event.swipeEdge
                }
            }
            if (closesAppearance) {
                onShowAppearance(false)
            } else {
                predictiveBackProgress = 0f
                onDestinationIndex(MiuixDestination.HOME.ordinal)
            }
        } catch (e: CancellationException) {
            if (closesAppearance) appearanceBackProgress = 0f else predictiveBackProgress = 0f
            throw e
        }
    }
    BackHandler(enabled = plainBackEnabled) {
        if (showAppearance) onShowAppearance(false) else onDestinationIndex(MiuixDestination.HOME.ordinal)
    }
    LaunchedEffect(showAppearance) {
        if (showAppearance) appearanceBackProgress = 0f
    }

    val pageBackdrop = rememberMiuixBackdrop(ui.settings.theme.enableBlur)
    val appearanceBackdrop = rememberMiuixBackdrop(ui.settings.theme.enableBlur)
    val onDropdownExpandedChange: (Boolean) -> Unit = { expanded ->
        dropdownExpandedCount = (dropdownExpandedCount + if (expanded) 1 else -1).coerceAtLeast(0)
    }

    Box(Modifier.fillMaxSize()) {
        // Keep the current page behind the appearance overlay so predictive
        // back can reveal it while the gesture is in progress.
        CompositionLocalProvider(
            LocalMiuixPageBackdrop provides pageBackdrop,
            LocalMiuixDropdownExpandedChange provides onDropdownExpandedChange,
        ) {
        Scaffold(
            topBar = {
                MiuixTopBar(
                    title = stringResource(destination.labelRes),
                    backdrop = pageBackdrop,
                )
            },
            bottomBar = {
                MiuixBottomBar(
                    backdrop = pageBackdrop,
                    selectedIndex = destination.ordinal,
                    onSelect = onDestinationIndex,
                )
            },
            snackbarHost = { if (!showAppearance) SnackbarHost(snackbarHostState) },
        ) { innerPadding ->
            Box(
                modifier = Modifier.fillMaxSize().then(
                    if (pageBackdrop != null) Modifier.layerBackdrop(pageBackdrop) else Modifier,
                ).graphicsLayer {
                    val direction = if (predictiveBackEdge == BackEventCompat.EDGE_RIGHT) -1f else 1f
                    translationX = predictiveBackProgress * size.width * 0.18f * direction
                    alpha = 1f - predictiveBackProgress * 0.12f
                    scaleX = 1f - predictiveBackProgress * 0.02f
                    scaleY = 1f - predictiveBackProgress * 0.02f
                },
            ) {
                when (destination) {
                    MiuixDestination.HOME -> MiuixHomeScreen(
                        ui = ui,
                        onUpdate = { controller.updateNow() },
                        onOpenManual = { onDestinationIndex(MiuixDestination.MANUAL.ordinal) },
                        onChangeQuality = { showQualityDialog = true },
                        contentPadding = innerPadding,
                    )

                    MiuixDestination.MANUAL -> MiuixManualScreen(
                        manual = ui.manual,
                        qualityMode = ui.home.qualityMode,
                        qualityOptions = controller.qualityOptions,
                        onQuality = { controller.setQuality(it) },
                        onToggle = { controller.toggleSelection(it) },
                        onSelectAll = {
                            if (ui.manual.selectedDates.isEmpty()) controller.selectAll()
                            else controller.clearSelection()
                        },
                        onCacheAll = { controller.cacheSelected() },
                        onApply = {
                            pendingIntervalAfterTarget = false
                            targetForApply = null
                            showTargetDialog = true
                        },
                        onDelete = { showDeleteConfirm = true },
                        contentPadding = innerPadding,
                    )

                    MiuixDestination.SETTINGS -> MiuixSettingsScreen(
                        targetOptions = controller.targetOptions,
                        onUiStyle = { controller.setUiStyle(it) },
                        onDailyTarget = { controller.setDailyTarget(it) },
                        onAutoCache = { controller.setAutoCache(it) },
                        onPredictiveBack = { controller.setPredictiveBack(it) },
                        settings = ui.settings,
                        manualMode = ui.home.manualMode,
                        permissions = permissions,
                        onRefreshPermissions = { refreshPermissions(showIfMissing = false) },
                        onOpenPermissionDialog = { showPermissionDialog = true },
                        onRegion = { region -> applyRegion(region) },
                        onOpenAppearance = {
                            appearanceBackProgress = 0f
                            onShowAppearance(true)
                        },
                        onExitManualMode = { showExitManualConfirm = true },
                        contentPadding = innerPadding,
                    )
                }
            }
        }
    }

        AnimatedVisibility(
            visible = showAppearance,
            modifier = Modifier.fillMaxSize(),
            enter = slideInHorizontally(initialOffsetX = { it / 4 }) + fadeIn(),
            exit = slideOutHorizontally(targetOffsetX = { it / 4 }) + fadeOut(),
        ) {
            Box(
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    val direction = if (appearanceBackEdge == BackEventCompat.EDGE_RIGHT) -1f else 1f
                    translationX = appearanceBackProgress * size.width * 0.18f * direction
                    scaleX = 1f - appearanceBackProgress * 0.02f
                    scaleY = 1f - appearanceBackProgress * 0.02f
                },
            ) {
                CompositionLocalProvider(
                    LocalMiuixPageBackdrop provides appearanceBackdrop,
                    LocalMiuixDropdownExpandedChange provides onDropdownExpandedChange,
                ) {
                    Scaffold(
                        topBar = {
                            MiuixTopBar(
                                title = stringResource(R.string.appearance_title),
                                backdrop = appearanceBackdrop,
                                navigationIcon = {
                                    IconButton(onClick = { onShowAppearance(false) }) {
                                        Icon(
                                            imageVector = MiuixIcons.Symbol.ChevronBackward.toImageVector(),
                                            contentDescription = stringResource(R.string.action_back),
                                            tint = MiuixTheme.colorScheme.onBackground,
                                        )
                                    }
                                },
                            )
                        },
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                    ) { innerPadding ->
                        Box(
                            modifier = Modifier.fillMaxSize().then(
                                if (appearanceBackdrop != null) {
                                    Modifier.layerBackdrop(appearanceBackdrop)
                                } else {
                                    Modifier
                                },
                            ),
                        ) {
                            MiuixAppearanceScreen(
                                actions = controller,
                                theme = ui.settings.theme,
                                contentPadding = innerPadding,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }
        }
    }

    MiuixRegionDialog(
        show = regionMandatory && pendingRegion == null,
        mandatory = true,
        onSelect = { region ->
            if (pendingRegion == null) pendingRegion = region
        },
        onDismiss = {},
        onDismissFinished = {
            pendingRegion?.let { region -> applyRegion(region) }
        },
    )

    MiuixTargetDialog(
        show = showTargetDialog,
        options = controller.targetOptions,
        initial = ui.home.dailyTargetValue,
        confirmLabel = stringResource(
            if (ui.manual.selectedDates.size <= 1) R.string.action_done else R.string.action_next,
        ),
        onDismiss = {
            showTargetDialog = false
            pendingIntervalAfterTarget = false
            targetForApply = null
        },
        onDismissFinished = {
            if (pendingIntervalAfterTarget) {
                pendingIntervalAfterTarget = false
                showIntervalDialog = true
            }
        },
        onConfirm = { option ->
            if (ui.manual.selectedDates.size <= 1) {
                pendingIntervalAfterTarget = false
                targetForApply = null
                showTargetDialog = false
                controller.applySelected(option.target, ui.settings.manualInterval)
            } else {
                targetForApply = option.target
                pendingIntervalAfterTarget = true
                showTargetDialog = false
            }
        },
    )

    MiuixIntervalDialog(
        show = showIntervalDialog,
        initialMinutes = ui.settings.manualInterval,
        onDismiss = {
            showIntervalDialog = false
            targetForApply = null
        },
        onConfirm = { minutes ->
            val target = targetForApply
            showIntervalDialog = false
            targetForApply = null
            if (target != null) controller.applySelected(target, minutes)
        },
    )

    MiuixQualityDialog(
        show = showQualityDialog,
        options = controller.qualityOptions,
        initial = ui.home.qualityMode,
        onDismiss = { showQualityDialog = false },
        onConfirm = { option ->
            showQualityDialog = false
            controller.setQuality(option.mode)
        },
    )

    MiuixPermissionDialog(
        show = showPermissionDialog && ui.settings.region.isNotEmpty(),
        autoStartState = permissions.autoStart.state,
        autoStartDetail = permissions.autoStart.detail,
        batteryUnlimited = permissions.batteryUnlimited,
        onOpenAutoStart = {
            if (BackgroundPermissionChecker.openAutoStartSettings(context)) {
                scope.launch {
                    snackbarHostState.showSnackbar(
                        L10n.get(context, R.string.toast_autostart_opened),
                    )
                }
            } else {
                scope.launch {
                    snackbarHostState.showSnackbar(
                        L10n.get(context, R.string.toast_autostart_entry_not_found),
                    )
                }
            }
        },
        onOpenBattery = {
            if (BackgroundPermissionChecker.openBatterySettings(context)) {
                scope.launch {
                    snackbarHostState.showSnackbar(
                        L10n.get(context, R.string.toast_battery_opened),
                    )
                }
            } else {
                scope.launch {
                    snackbarHostState.showSnackbar(
                        L10n.get(context, R.string.toast_battery_entry_not_found),
                    )
                }
            }
        },
        onDismiss = { showPermissionDialog = false },
        onNeverAsk = { neverAskPermissions() },
    )

    MiuixConfirmDialog(
        show = showDeleteConfirm,
        title = stringResource(R.string.action_delete_cache),
        message = stringResource(
            R.string.delete_cache_message,
            ui.manual.selectedDates.size,
        ),
        confirmLabel = stringResource(R.string.action_delete),
        onConfirm = {
            showDeleteConfirm = false
            controller.deleteSelected()
        },
        onDismiss = { showDeleteConfirm = false },
    )

    MiuixConfirmDialog(
        show = showExitManualConfirm,
        title = stringResource(R.string.action_restore_auto),
        message = stringResource(R.string.exit_manual_message),
        confirmLabel = stringResource(R.string.action_ok),
        onConfirm = {
            showExitManualConfirm = false
            controller.exitManualMode()
        },
        onDismiss = { showExitManualConfirm = false },
    )
}

@Composable
private fun MiuixTopBar(
    title: String,
    backdrop: LayerBackdrop?,
    navigationIcon: @Composable () -> Unit = {},
) {
    if (backdrop != null) {
        GlassTopAppBar(
            title = title,
            backdrop = backdrop,
            expandable = false,
            defaultWindowInsetsPadding = true,
            navigationIcon = navigationIcon,
        )
    } else {
        SmallTopAppBar(title = title, navigationIcon = navigationIcon)
    }
}

@Composable
private fun MiuixBottomBar(
    backdrop: LayerBackdrop?,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    if (backdrop != null) {
        val items = MiuixDestination.entries.map { item ->
            val label = stringResource(item.labelRes)
            GlassNavigationItem(
                icon = when (item) {
                    MiuixDestination.HOME -> MiuixIcons.Symbol.HomeScreen.toImageVector()
                    MiuixDestination.MANUAL -> MiuixIcons.Symbol.Wallpaper.toImageVector()
                    MiuixDestination.SETTINGS -> MiuixIcons.Symbol.Settings.toImageVector()
                },
                label = label,
                contentDescription = label,
            )
        }
        Box(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            GlassNavigationBar(
                items = items,
                selectedIndex = selectedIndex,
                onSelect = onSelect,
                backdrop = backdrop,
                modifier = Modifier.widthIn(max = 400.dp),
            )
        }
    } else {
        NavigationBar {
            MiuixDestination.entries.forEachIndexed { index, item ->
                NavigationBarItem(
                    selected = selectedIndex == index,
                    onClick = { onSelect(index) },
                    icon = when (item) {
                        MiuixDestination.HOME -> MiuixIcons.Symbol.HomeScreen.toImageVector()
                        MiuixDestination.MANUAL -> MiuixIcons.Symbol.Wallpaper.toImageVector()
                        MiuixDestination.SETTINGS -> MiuixIcons.Symbol.Settings.toImageVector()
                    },
                    label = stringResource(item.labelRes),
                )
            }
        }
    }
}

@Composable
internal fun MiuixSection(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column {
        SmallTitle(text = title)
        Card(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            insideMargin = PaddingValues(0.dp),
            content = content,
        )
    }
}

@Composable
private fun MiuixInfoRow(label: String, value: String, stacked: Boolean = false) {
    if (stacked) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Text(
                text = label,
                style = MiuixTheme.textStyles.body1,
                color = MiuixTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = value,
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceSecondary,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MiuixTheme.textStyles.body1,
                color = MiuixTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = value,
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceSecondary,
                textAlign = TextAlign.End,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun MiuixHomeScreen(
    ui: AppUiState,
    onUpdate: () -> Unit,
    onOpenManual: () -> Unit,
    onChangeQuality: () -> Unit,
    contentPadding: PaddingValues,
) {
    val home = ui.home
    val current = ui.manual.entries.firstOrNull {
        home.startdate.isNotBlank() && it.startdate == home.startdate
    }
    val heroEntry = current ?: if (home.startdate.isNotBlank()) {
        ManualEntry(home.startdate, "", "", home.title, home.copyright)
    } else {
        null
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 8.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                MiuixHeroCard(
                    entry = heroEntry,
                    title = home.title,
                    dateText = current?.dateText() ?: home.appliedDate,
                    lastResult = home.lastResult,
                    quality = home.qualityLabel,
                )
            }
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MiuixMetricCard(
                    label = stringResource(R.string.metric_next_update),
                    value = home.nextAlarmText,
                    modifier = Modifier.weight(1f),
                )
                MiuixMetricCard(
                    label = stringResource(R.string.metric_quality),
                    value = home.qualityLabel,
                    modifier = Modifier.weight(1f),
                )
                MiuixMetricCard(
                    label = stringResource(R.string.metric_auto_cache),
                    value = stringResource(if (home.autoCache) R.string.switch_on else R.string.switch_off),
                    modifier = Modifier.weight(1f),
                )
            }
        }
        item {
            Button(
                onClick = onUpdate,
                enabled = !ui.updating,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                colors = ButtonDefaults.buttonColorsPrimary(),
            ) {
                Text(
                    text = if (ui.updating) stringResource(R.string.action_updating)
                    else stringResource(R.string.action_update_now),
                    style = MiuixTheme.textStyles.button,
                )
            }
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TextButton(
                    text = stringResource(R.string.action_choose_wallpaper),
                    onClick = onOpenManual,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    text = stringResource(R.string.action_change_quality),
                    onClick = onChangeQuality,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        item {
            MiuixSection(title = stringResource(R.string.section_current_status)) {
                MiuixInfoRow(
                    stringResource(R.string.label_cached_wallpapers),
                    stringResource(R.string.cached_count_value, home.cachedCount),
                )
                MiuixInfoRow(
                    stringResource(R.string.label_latest_result),
                    home.lastResult,
                    stacked = true,
                )
                MiuixInfoRow(
                    stringResource(R.string.label_daily_target),
                    home.dailyTarget,
                )
                if (home.manualMode && home.manualCount > 0) {
                    MiuixInfoRow(
                        stringResource(R.string.label_manual_wallpapers),
                        pluralStringResource(
                            R.plurals.manual_rotation_count,
                            home.manualCount,
                            home.manualCount,
                        ),
                    )
                }
            }
        }
        item {
            MiuixSection(title = stringResource(R.string.section_auto_update)) {
                Text(
                    text = stringResource(R.string.home_auto_update_desc),
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                )
            }
        }
    }
}

@Composable
private fun MiuixMetricCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier,
        insideMargin = PaddingValues(12.dp),
    ) {
        Text(
            text = label,
            style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = value,
            style = MiuixTheme.textStyles.body1,
            color = MiuixTheme.colorScheme.onSurface,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun MiuixHeroCard(
    entry: ManualEntry?,
    title: String,
    dateText: String,
    lastResult: String,
    quality: String,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(220.dp)
            .clip(RoundedCornerShape(26.dp)),
    ) {
        MiuixWallpaperImage(
            entry = entry,
            hero = true,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Black.copy(alpha = 0.05f), Color.Black.copy(alpha = 0.72f)),
                    ),
                ),
        )
        Column(
            modifier = Modifier.fillMaxSize().padding(20.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Card(
                    colors = CardDefaults.defaultColors(color = Color.White.copy(alpha = 0.18f)),
                    insideMargin = PaddingValues(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = stringResource(R.string.hero_today_wallpaper),
                        style = MiuixTheme.textStyles.footnote2,
                        color = Color.White,
                    )
                }
                Text(
                    text = if (dateText.isBlank()) stringResource(R.string.hero_waiting) else dateText,
                    style = MiuixTheme.textStyles.footnote2,
                    color = Color.White.copy(alpha = 0.9f),
                )
            }
            Column {
                Text(
                    text = if (title.isBlank()) stringResource(R.string.app_title) else title,
                    style = MiuixTheme.textStyles.title2,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "$lastResult · $quality",
                    style = MiuixTheme.textStyles.footnote1,
                    color = Color.White.copy(alpha = 0.86f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
internal fun MiuixWallpaperImage(
    entry: ManualEntry?,
    modifier: Modifier = Modifier,
    hero: Boolean = false,
) {
    val context = LocalContext.current
    val bitmap by produceState<android.graphics.Bitmap?>(
        initialValue = null,
        entry?.startdate,
        hero,
    ) {
        value = if (entry == null || entry.startdate.isBlank()) {
            null
        } else if (hero) {
            WallpaperImageLoader.loadHero(context, entry.startdate)
                ?: WallpaperImageLoader.loadThumb(context, entry)
        } else {
            WallpaperImageLoader.loadThumb(context, entry)
        }
    }
    if (bitmap != null) {
        Image(
            bitmap = bitmap!!.asImageBitmap(),
            contentDescription = null,
            modifier = modifier,
            contentScale = ContentScale.Crop,
        )
    } else {
        Box(
            modifier = modifier.background(
                Brush.linearGradient(
                    listOf(Color(0xFF006B5F), Color(0xFF55B8AC), Color(0xFF062E2A)),
                ),
            ),
        )
    }
}

@Composable
private fun MiuixManualScreen(
    manual: ManualUi,
    qualityMode: String,
    qualityOptions: List<QualityOption>,
    onQuality: (String) -> Unit,
    onToggle: (String) -> Unit,
    onSelectAll: () -> Unit,
    onCacheAll: () -> Unit,
    onApply: () -> Unit,
    onDelete: () -> Unit,
    contentPadding: PaddingValues,
) {
    val onDropdownExpandedChange = LocalMiuixDropdownExpandedChange.current
    Column(Modifier.fillMaxSize()) {
        val bottomInset = contentPadding.calculateBottomPadding()
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = contentPadding.calculateTopPadding() + 8.dp,
                bottom = if (manual.selectedDates.isNotEmpty()) 16.dp else bottomInset + 16.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.page_manual_title),
                            style = MiuixTheme.textStyles.title3,
                            color = MiuixTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = when {
                                manual.loading -> stringResource(R.string.manual_fetching)
                                manual.error != null -> stringResource(
                                    R.string.manual_load_error,
                                    manual.error,
                                    manual.entries.size,
                                )
                                else -> stringResource(
                                    R.string.manual_total,
                                    manual.entries.size,
                                    manual.cachedCount,
                                )
                            },
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onBackgroundVariant,
                        )
                    }
                    TextButton(
                        text = when {
                            manual.selectedDates.isEmpty() -> stringResource(R.string.action_select_all)
                            manual.selectedDates.size == manual.entries.size && manual.entries.isNotEmpty() ->
                                stringResource(R.string.action_deselect_all)
                            else -> stringResource(R.string.action_clear_selection)
                        },
                        onClick = onSelectAll,
                    )
                }
            }
            item {
                val labels = qualityOptions.map { stringResource(it.labelRes) }
                Card(insideMargin = PaddingValues(0.dp)) {
                    GlassDropdownPreference(
                        backdrop = LocalMiuixPageBackdrop.current,
                        onExpandedChange = onDropdownExpandedChange,
                        items = labels,
                        selectedIndex = qualityOptions.indexOfFirst { it.mode == qualityMode }.coerceAtLeast(0),
                        title = stringResource(R.string.label_quality),
                        onSelectedIndexChange = { index ->
                            qualityOptions.getOrNull(index)?.let { onQuality(it.mode) }
                        },
                    )
                }
            }
            if (manual.entries.isEmpty()) {
                item {
                    Text(
                        text = if (manual.loading) stringResource(R.string.manual_loading_wait)
                        else stringResource(R.string.manual_no_records),
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(top = 24.dp),
                    )
                }
            }
            items(manual.entries, key = { it.startdate }) { entry ->
                MiuixWallpaperRow(
                    entry = entry,
                    selected = entry.startdate in manual.selectedDates,
                    onClick = { onToggle(entry.startdate) },
                )
            }
        }
        if (manual.selectedDates.isNotEmpty()) {
            Box(Modifier.padding(bottom = bottomInset)) {
                MiuixSelectedActionBar(
                    count = manual.selectedDates.size,
                    onCacheAll = onCacheAll,
                    onApply = onApply,
                    onDelete = onDelete,
                )
            }
        }
    }
}

@Composable
private fun MiuixWallpaperRow(
    entry: ManualEntry,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(12.dp),
        onClick = onClick,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MiuixWallpaperImage(
                entry = entry,
                modifier = Modifier.size(96.dp, 64.dp).clip(RoundedCornerShape(14.dp)),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = L10n.wallpaperTitle(LocalContext.current, entry),
                    style = MiuixTheme.textStyles.body1,
                    color = MiuixTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = "${entry.dateText()} · ${miuixCacheSizeText(entry.cacheBytes)}",
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                Spacer(Modifier.height(5.dp))
                Text(
                    text = stringResource(if (entry.cached) R.string.label_cached else R.string.label_not_cached),
                    style = MiuixTheme.textStyles.footnote2,
                    color = if (entry.cached) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
            Checkbox(
                state = ToggleableState(selected),
                onClick = onClick,
            )
        }
    }
}

@Composable
private fun MiuixSelectedActionBar(
    count: Int,
    onCacheAll: () -> Unit,
    onApply: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        insideMargin = PaddingValues(12.dp),
    ) {
        Text(
            text = stringResource(R.string.selected_count, count),
            style = MiuixTheme.textStyles.body1,
            color = MiuixTheme.colorScheme.onSurface,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(
                text = stringResource(R.string.action_delete_cache),
                onClick = onDelete,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                text = stringResource(R.string.action_cache_all),
                onClick = onCacheAll,
                modifier = Modifier.weight(1f),
            )
            Button(
                onClick = onApply,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColorsPrimary(),
            ) {
                Text(
                    text = stringResource(R.string.action_apply),
                    style = MiuixTheme.textStyles.button,
                )
            }
        }
    }
}

@Composable
private fun MiuixSettingsScreen(
    targetOptions: List<TargetOption>,
    onUiStyle: (String) -> Unit,
    onDailyTarget: (Int) -> Unit,
    onAutoCache: (Boolean) -> Unit,
    onPredictiveBack: (Boolean) -> Unit,
    settings: SettingsUi,
    manualMode: Boolean,
    permissions: BackgroundPermissions,
    onRefreshPermissions: () -> Unit,
    onOpenPermissionDialog: () -> Unit,
    onRegion: (String) -> Unit,
    onOpenAppearance: () -> Unit,
    onExitManualMode: () -> Unit,
    contentPadding: PaddingValues,
) {
    val onDropdownExpandedChange = LocalMiuixDropdownExpandedChange.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 8.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            MiuixSection(title = stringResource(R.string.settings_section_interface)) {
                GlassDropdownPreference(
                    backdrop = LocalMiuixPageBackdrop.current,
                    onExpandedChange = onDropdownExpandedChange,
                    items = listOf(
                        stringResource(R.string.style_md3e),
                        stringResource(R.string.style_miuix),
                    ),
                    selectedIndex = if (settings.theme.uiStyle == UiStyle.MIUIX) 1 else 0,
                    title = stringResource(R.string.settings_ui_style),
                    summary = stringResource(R.string.settings_ui_style_dropdown_summary),
                    onSelectedIndexChange = { index ->
                        onUiStyle(if (index == 1) UiStyle.MIUIX else UiStyle.MD3E)
                    },
                )
                if (settings.theme.uiStyle == UiStyle.MIUIX) {
                    ArrowPreference(
                        title = stringResource(R.string.settings_miuix_appearance),
                        summary = stringResource(R.string.settings_miuix_appearance_summary),
                        onClick = onOpenAppearance,
                    )
                }
            }
        }
        item {
            val labels = targetOptions.map { stringResource(it.labelRes) }
            val selectedIndex = targetOptions
                .indexOfFirst { it.target == settings.dailyTargetValue }
                .coerceAtLeast(0)
            Card(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                insideMargin = PaddingValues(0.dp),
            ) {
                GlassDropdownPreference(
                    backdrop = LocalMiuixPageBackdrop.current,
                    onExpandedChange = onDropdownExpandedChange,
                    items = labels,
                    selectedIndex = selectedIndex,
                    title = stringResource(R.string.settings_section_daily_target),
                    onSelectedIndexChange = { index ->
                        targetOptions.getOrNull(index)?.let {
                            onDailyTarget(it.target)
                        }
                    },
                )
            }
        }
        item {
            MiuixSection(title = stringResource(R.string.settings_section_auto_cache)) {
                SwitchPreference(
                    title = stringResource(R.string.settings_auto_cache_title),
                    summary = stringResource(R.string.settings_auto_cache_subtitle),
                    checked = settings.autoCache,
                    onCheckedChange = { onAutoCache(it) },
                )
            }
        }
        item {
            MiuixSection(title = stringResource(R.string.settings_section_back)) {
                SwitchPreference(
                    title = stringResource(R.string.settings_predictive_title),
                    summary = stringResource(R.string.settings_predictive_subtitle),
                    checked = settings.predictiveBack,
                    onCheckedChange = { onPredictiveBack(it) },
                )
            }
        }
        item {
            Card(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                insideMargin = PaddingValues(0.dp),
            ) {
                GlassDropdownPreference(
                    backdrop = LocalMiuixPageBackdrop.current,
                    onExpandedChange = onDropdownExpandedChange,
                    items = listOf(
                        stringResource(R.string.region_cn),
                        stringResource(R.string.region_gb),
                    ),
                    selectedIndex = if (settings.region == Config.REGION_GB) 1 else 0,
                    title = stringResource(R.string.settings_section_region),
                    onSelectedIndexChange = { index ->
                        onRegion(if (index == 1) Config.REGION_GB else Config.REGION_CN)
                    },
                )
            }
        }
        item {
            MiuixSection(title = stringResource(R.string.settings_section_mode)) {
                MiuixInfoRow(
                    stringResource(R.string.settings_current_mode),
                    stringResource(
                        if (manualMode) R.string.settings_mode_manual else R.string.settings_mode_daily,
                    ),
                )
                if (manualMode) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                    ) {
                        TextButton(
                            text = stringResource(R.string.action_restore_auto),
                            onClick = onExitManualMode,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
        item {
            MiuixSection(title = stringResource(R.string.settings_section_permissions)) {
                MiuixInfoRow(
                    stringResource(R.string.autostart),
                    stringResource(permissions.autoStart.state.labelRes),
                )
                Text(
                    text = permissions.autoStart.detail,
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
                MiuixInfoRow(
                    stringResource(R.string.battery_usage),
                    if (permissions.batteryUnlimited) stringResource(R.string.battery_unrestricted)
                    else stringResource(R.string.battery_not_set),
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    TextButton(
                        text = stringResource(R.string.action_recheck),
                        onClick = onRefreshPermissions,
                        modifier = Modifier.weight(1f),
                        insideMargin = PaddingValues(horizontal = 8.dp, vertical = 13.dp),
                    )
                    TextButton(
                        text = stringResource(R.string.action_open_system_settings),
                        onClick = onOpenPermissionDialog,
                        modifier = Modifier.weight(1f),
                        insideMargin = PaddingValues(horizontal = 8.dp, vertical = 13.dp),
                    )
                }
            }
        }
        item {
            MiuixSection(title = stringResource(R.string.settings_section_about)) {
                MiuixInfoRow(
                    stringResource(R.string.settings_about_app),
                    "bingwall",
                )
                MiuixInfoRow(
                    stringResource(R.string.settings_about_design),
                    "MIUIX · Miuix 0.9.5-rc06",
                )
                MiuixInfoRow(
                    stringResource(R.string.settings_about_version),
                    stringResource(R.string.settings_about_version_value),
                )
                Text(
                    text = stringResource(R.string.settings_about_footnote),
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }
        }
    }

}

@Composable
private fun MiuixRegionDialog(
    show: Boolean,
    mandatory: Boolean,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
    onDismissFinished: () -> Unit = {},
) {
    WindowDialog(
        show = show,
        title = stringResource(
            if (mandatory) R.string.region_prompt_title else R.string.settings_section_region,
        ),
        summary = stringResource(
            if (mandatory) R.string.region_prompt_message else R.string.region_picker_message,
        ),
        onDismissRequest = if (mandatory) null else onDismiss,
        onDismissFinished = onDismissFinished,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { onSelect(Config.REGION_CN) },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColorsPrimary(),
            ) {
                Text(stringResource(R.string.region_cn), style = MiuixTheme.textStyles.button)
            }
            TextButton(
                text = stringResource(R.string.region_gb),
                onClick = { onSelect(Config.REGION_GB) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun MiuixQualityDialog(
    show: Boolean,
    options: List<QualityOption>,
    initial: String,
    onDismiss: () -> Unit,
    onConfirm: (QualityOption) -> Unit,
) {
    var selected by remember { mutableStateOf(initial) }
    LaunchedEffect(show) { if (show) selected = initial }
    WindowDialog(
        show = show,
        title = stringResource(R.string.action_change_quality),
        onDismissRequest = onDismiss,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            options.forEach { option ->
                val checked = option.mode == selected
                TextButton(
                    text = stringResource(option.labelRes),
                    onClick = { selected = option.mode },
                    modifier = Modifier.fillMaxWidth(),
                    colors = if (checked) {
                        ButtonDefaults.textButtonColorsPrimary()
                    } else {
                        ButtonDefaults.textButtonColors()
                    },
                )
            }
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = {
                    options.firstOrNull { it.mode == selected }?.let(onConfirm)
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColorsPrimary(),
            ) {
                Text(stringResource(R.string.action_ok), style = MiuixTheme.textStyles.button)
            }
        }
    }
}

@Composable
private fun MiuixTargetDialog(
    show: Boolean,
    options: List<TargetOption>,
    initial: Int,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onDismissFinished: () -> Unit,
    onConfirm: (TargetOption) -> Unit,
) {
    var selected by remember { mutableIntStateOf(initial) }
    LaunchedEffect(show) { if (show) selected = initial }
    WindowDialog(
        show = show,
        title = stringResource(R.string.target_dialog_title),
        onDismissRequest = onDismiss,
        onDismissFinished = onDismissFinished,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            options.forEach { option ->
                TextButton(
                    text = stringResource(option.labelRes),
                    onClick = { selected = option.target },
                    modifier = Modifier.fillMaxWidth(),
                    colors = if (option.target == selected) {
                        ButtonDefaults.textButtonColorsPrimary()
                    } else {
                        ButtonDefaults.textButtonColors()
                    },
                )
            }
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = { options.firstOrNull { it.target == selected }?.let(onConfirm) },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColorsPrimary(),
            ) {
                Text(confirmLabel, style = MiuixTheme.textStyles.button)
            }
        }
    }
}

@Composable
private fun MiuixIntervalDialog(
    show: Boolean,
    initialMinutes: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    var minutes by remember { mutableIntStateOf(initialMinutes.coerceIn(1, 1440)) }
    LaunchedEffect(show) {
        if (show) minutes = initialMinutes.coerceIn(1, 1440)
    }
    WindowDialog(
        show = show,
        title = stringResource(R.string.interval_dialog_title),
        onDismissRequest = onDismiss,
    ) {
        Column {
            Text(
                text = stringResource(
                    R.string.interval_dialog_message,
                    L10n.minutesText(LocalContext.current, minutes),
                ),
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Spacer(Modifier.height(8.dp))
            Slider(
                value = minutes.toFloat(),
                onValueChange = { minutes = it.roundToInt().coerceIn(1, 1440) },
                valueRange = 1f..1440f,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.interval_min_label),
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                Text(
                    text = stringResource(R.string.interval_max_label),
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TextButton(
                    text = stringResource(R.string.action_cancel),
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                )
                Button(
                    onClick = { onConfirm(minutes) },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColorsPrimary(),
                ) {
                    Text(stringResource(R.string.action_apply), style = MiuixTheme.textStyles.button)
                }
            }
        }
    }
}

@Composable
private fun MiuixConfirmDialog(
    show: Boolean,
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    WindowDialog(
        show = show,
        title = title,
        summary = message,
        onDismissRequest = onDismiss,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TextButton(
                text = stringResource(R.string.action_cancel),
                onClick = onDismiss,
                modifier = Modifier.weight(1f),
            )
            Button(
                onClick = onConfirm,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColorsPrimary(),
            ) {
                Text(confirmLabel, style = MiuixTheme.textStyles.button)
            }
        }
    }
}

@Composable
private fun MiuixPermissionDialog(
    show: Boolean,
    autoStartState: AutoStartState,
    autoStartDetail: String,
    batteryUnlimited: Boolean,
    onOpenAutoStart: () -> Unit,
    onOpenBattery: () -> Unit,
    onDismiss: () -> Unit,
    onNeverAsk: () -> Unit,
) {
    val autoStartGranted = autoStartState == AutoStartState.ALLOWED ||
        autoStartState == AutoStartState.NOT_REQUIRED
    WindowDialog(
        show = show,
        title = stringResource(R.string.permission_title),
        summary = stringResource(R.string.permission_intro),
        onDismissRequest = onDismiss,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = stringResource(R.string.autostart),
                style = MiuixTheme.textStyles.body1,
                color = MiuixTheme.colorScheme.onSurface,
            )
            Text(
                text = if (autoStartState == AutoStartState.NOT_REQUIRED) {
                    stringResource(R.string.permission_autostart_desc_not_required)
                } else {
                    stringResource(R.string.permission_autostart_desc)
                },
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            if (!autoStartGranted) {
                Text(
                    text = stringResource(R.string.permission_detected, autoStartDetail),
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
            TextButton(
                text = when (autoStartState) {
                    AutoStartState.UNKNOWN -> stringResource(R.string.action_check)
                    AutoStartState.NOT_REQUIRED -> stringResource(R.string.action_required_not)
                    else -> if (autoStartGranted) stringResource(R.string.action_granted)
                    else stringResource(R.string.action_enable)
                },
                onClick = onOpenAutoStart,
                enabled = !autoStartGranted,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = stringResource(R.string.permission_battery_title),
                style = MiuixTheme.textStyles.body1,
                color = MiuixTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(R.string.permission_battery_desc),
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            TextButton(
                text = if (batteryUnlimited) stringResource(R.string.action_granted)
                else stringResource(R.string.action_open_settings),
                onClick = onOpenBattery,
                enabled = !batteryUnlimited,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TextButton(
                    text = stringResource(R.string.action_never_ask),
                    onClick = onNeverAsk,
                    modifier = Modifier.weight(1f),
                )
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColorsPrimary(),
                ) {
                    Text(
                        stringResource(
                            if (autoStartGranted && batteryUnlimited) R.string.action_done
                            else R.string.action_later,
                        ),
                        style = MiuixTheme.textStyles.button,
                    )
                }
            }
        }
    }
}

private fun miuixCacheSizeText(bytes: Long): String {
    if (bytes <= 0L) return "--"
    return when {
        bytes >= 1024L * 1024L -> String.format(Locale.US, "%.2f MB", bytes / 1024.0 / 1024.0)
        bytes >= 1024L -> String.format(Locale.US, "%.0f KB", bytes / 1024.0)
        else -> "$bytes B"
    }
}

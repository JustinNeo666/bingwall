@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)

package com.bingwall

import android.content.BroadcastReceiver
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import androidx.annotation.StringRes
import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class Destination(@StringRes val labelRes: Int, val icon: ImageVector) {
    HOME(R.string.nav_home, Icons.Filled.Home),
    MANUAL(R.string.nav_manual, Icons.AutoMirrored.Filled.List),
    SETTINGS(R.string.nav_settings, Icons.Filled.Settings),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BingWallMaterialApp(
    controller: AppController,
    ui: AppUiState,
    destinationIndex: Int,
    onDestinationIndex: (Int) -> Unit,
) {
    val context = LocalContext.current
    val activity = context as ComponentActivity
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val destination = Destination.entries[destinationIndex]

    var showTargetDialog by remember { mutableStateOf(false) }
    var targetForApply by remember { mutableStateOf<Int?>(null) }
    var showIntervalDialog by remember { mutableStateOf(false) }
    var showQualityDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showExitManualConfirm by remember { mutableStateOf(false) }
    var showRegionPicker by remember { mutableStateOf(false) }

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
        activity.recreate()
    }

    LaunchedEffect(controller, permissionPromptDismissed) {
        if (!permissions.allGranted && !permissionPromptDismissed) showPermissionDialog = true
    }

    DisposableEffect(activity) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshPermissions(showIfMissing = true)
                controller.refreshHomeOnly()
            }
        }
        activity.lifecycle.addObserver(observer)
        onDispose { activity.lifecycle.removeObserver(observer) }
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
    LaunchedEffect(permissions) {
        if (permissions.allGranted) showPermissionDialog = false
    }
    LaunchedEffect(ui.messageSeq) {
        ui.message?.let { snackbarHostState.showSnackbar(it) }
    }

    var predictiveBackProgress by remember { mutableFloatStateOf(0f) }
    var predictiveBackEdge by remember { mutableIntStateOf(BackEventCompat.EDGE_LEFT) }
    val anyDialogOpen = showTargetDialog || showIntervalDialog || showQualityDialog ||
        showDeleteConfirm || showExitManualConfirm || showPermissionDialog ||
        showRegionPicker || ui.settings.region.isEmpty()
    val predictiveBackActive = destination != Destination.HOME &&
        ui.settings.predictiveBack && !anyDialogOpen

    // Predictive back for the in-app tabs: the current page follows the
    // system back gesture and returns to Home when the gesture commits.
    PredictiveBackHandler(enabled = predictiveBackActive) { progress ->
        try {
            progress.collect { event ->
                predictiveBackProgress = event.progress
                predictiveBackEdge = event.swipeEdge
            }
            predictiveBackProgress = 0f
            onDestinationIndex(Destination.HOME.ordinal)
        } catch (e: CancellationException) {
            predictiveBackProgress = 0f
            throw e
        }
    }
    // Toggle off: keep normal back behavior (no predictive content motion).
    BackHandler(
        enabled = destination != Destination.HOME && !ui.settings.predictiveBack && !anyDialogOpen,
    ) {
        onDestinationIndex(Destination.HOME.ordinal)
    }

    BingWallMaterialTheme {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = maxWidth >= 600.dp
            Row(Modifier.fillMaxSize()) {
                if (wide) {
                    AppNavigationRail(
                        destination = destination,
                        onDestination = { onDestinationIndex(it.ordinal) },
                    )
                }
                Scaffold(
                    modifier = Modifier.weight(1f),
                    containerColor = MaterialTheme.colorScheme.background,
                    bottomBar = {
                        if (!wide) {
                            AppBottomBar(
                                destination = destination,
                                onDestination = { onDestinationIndex(it.ordinal) },
                            )
                        }
                    },
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                ) { padding ->
                    Box(
                        Modifier
                            .padding(padding)
                            .graphicsLayer {
                                val direction = if (predictiveBackEdge == BackEventCompat.EDGE_RIGHT) {
                                    -1f
                                } else {
                                    1f
                                }
                                translationX = predictiveBackProgress * size.width * 0.18f * direction
                                alpha = 1f - predictiveBackProgress * 0.12f
                                scaleX = 1f - predictiveBackProgress * 0.02f
                                scaleY = 1f - predictiveBackProgress * 0.02f
                            },
                    ) {
                        AnimatedContent(
                            targetState = destination,
                            transitionSpec = {
                                if (targetState.ordinal > initialState.ordinal) {
                                    (slideInHorizontally { it / 4 } + fadeIn()) togetherWith
                                        (slideOutHorizontally { -it / 4 } + fadeOut())
                                } else {
                                    (slideInHorizontally { -it / 4 } + fadeIn()) togetherWith
                                        (slideOutHorizontally { it / 4 } + fadeOut())
                                }
                            },
                            label = "bingwall-destination",
                        ) { dest ->
                            when (dest) {
                                Destination.HOME -> HomeScreen(
                                    ui = ui,
                                    onUpdate = { controller.updateNow() },
                                    onOpenManual = { onDestinationIndex(Destination.MANUAL.ordinal) },
                                    onChangeQuality = { showQualityDialog = true },
                                )

                                Destination.MANUAL -> ManualScreen(
                                    manual = ui.manual,
                                    qualityMode = ui.home.qualityMode,
                                    qualityOptions = controller.qualityOptions,
                                    onQuality = { mode -> controller.setQuality(mode) },
                                    onToggle = { date -> controller.toggleSelection(date) },
                                    onSelectAll = {
                                        if (ui.manual.selectedDates.isEmpty()) {
                                            controller.selectAll()
                                        } else {
                                            controller.clearSelection()
                                        }
                                    },
                                    onCacheAll = { controller.cacheSelected() },
                                    onApply = {
                                        if (ui.manual.selectedDates.isNotEmpty()) {
                                            showTargetDialog = true
                                        }
                                    },
                                    onDelete = { showDeleteConfirm = true },
                                )

                                Destination.SETTINGS -> SettingsScreen(
                                    controller = controller,
                                    settings = ui.settings,
                                    manualMode = ui.home.manualMode,
                                    permissions = permissions,
                                    onRefreshPermissions = { refreshPermissions(showIfMissing = false) },
                                    onOpenPermissionDialog = { showPermissionDialog = true },
                                    onDailyTarget = { controller.setDailyTarget(it) },
                                    onAutoCache = { controller.setAutoCache(it) },
                                    onPredictiveBack = { controller.setPredictiveBack(it) },
                                    onRegion = { showRegionPicker = true },
                                    onExitManualMode = { showExitManualConfirm = true },
                                )
                            }
                        }
                    }
                }
            }
        }

        if (showTargetDialog) {
            TargetDialog(
                options = controller.targetOptions,
                initial = ui.home.dailyTargetValue,
                confirmLabel = stringResource(
                    if (ui.manual.selectedDates.size <= 1) R.string.action_done else R.string.action_next,
                ),
                onDismiss = { showTargetDialog = false },
                onConfirm = { option ->
                    showTargetDialog = false
                    targetForApply = option.target
                    if (ui.manual.selectedDates.size <= 1) {
                        // A single wallpaper is a fixed selection: no rotation interval.
                        val target = targetForApply
                        targetForApply = null
                        if (target != null) {
                            controller.applySelected(target, ui.settings.manualInterval)
                        }
                    } else {
                        showIntervalDialog = true
                    }
                },
            )
        }

        if (showIntervalDialog) {
            IntervalDialog(
                initialMinutes = ui.settings.manualInterval,
                onDismiss = {
                    showIntervalDialog = false
                    targetForApply = null
                },
                onConfirm = { minutes ->
                    val target = targetForApply
                    showIntervalDialog = false
                    targetForApply = null
                    if (target != null) {
                        controller.applySelected(target, minutes)
                    }
                },
            )
        }

        if (showQualityDialog) {
            QualityDialog(
                options = controller.qualityOptions,
                initial = ui.home.qualityMode,
                onDismiss = { showQualityDialog = false },
                onConfirm = { option ->
                    showQualityDialog = false
                    controller.setQuality(option.mode)
                },
            )
        }

        if (showPermissionDialog && ui.settings.region.isNotEmpty()) {
            PermissionSetupDialog(
                autoStartState = permissions.autoStart.state,
                autoStartDetail = permissions.autoStart.detail,
                batteryUnlimited = permissions.batteryUnlimited,
                onOpenAutoStart = {
                    if (BackgroundPermissionChecker.openAutoStartSettings(context)) {
                        scope.launch { snackbarHostState.showSnackbar(L10n.get(context, R.string.toast_autostart_opened)) }
                    } else {
                        scope.launch { snackbarHostState.showSnackbar(L10n.get(context, R.string.toast_autostart_entry_not_found)) }
                    }
                },
                onOpenBattery = {
                    if (BackgroundPermissionChecker.openBatterySettings(context)) {
                        scope.launch { snackbarHostState.showSnackbar(L10n.get(context, R.string.toast_battery_opened)) }
                    } else {
                        scope.launch { snackbarHostState.showSnackbar(L10n.get(context, R.string.toast_battery_entry_not_found)) }
                    }
                },
                onDismiss = { showPermissionDialog = false },
                onNeverAsk = { neverAskPermissions() },
            )
        }

        if (showDeleteConfirm) {
            AlertDialog(
                onDismissRequest = { showDeleteConfirm = false },
                title = { Text(stringResource(R.string.action_delete_cache)) },
                text = {
                    Text(
                        stringResource(
                            R.string.delete_cache_message,
                            ui.manual.selectedDates.size,
                        ),
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        showDeleteConfirm = false
                        controller.deleteSelected()
                    }) { Text(stringResource(R.string.action_delete)) }
                },
                dismissButton = {
                    TextButton(onClick = { showDeleteConfirm = false }) { Text(stringResource(R.string.action_cancel)) }
                },
            )
        }

        if (showExitManualConfirm) {
            AlertDialog(
                onDismissRequest = { showExitManualConfirm = false },
                title = { Text(stringResource(R.string.action_restore_auto)) },
                text = {
                    Text(
                        stringResource(R.string.exit_manual_message),
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        showExitManualConfirm = false
                        controller.exitManualMode()
                    }) { Text(stringResource(R.string.action_ok)) }
                },
                dismissButton = {
                    TextButton(onClick = { showExitManualConfirm = false }) { Text(stringResource(R.string.action_cancel)) }
                },
            )
        }

        if (showRegionPicker && ui.settings.region.isNotEmpty()) {
            RegionChooserDialog(
                mandatory = false,
                onSelect = { region ->
                    showRegionPicker = false
                    applyRegion(region)
                },
                onDismiss = { showRegionPicker = false },
            )
        }

        if (ui.settings.region.isEmpty()) {
            RegionChooserDialog(
                mandatory = true,
                onSelect = { region -> applyRegion(region) },
                onDismiss = {},
            )
        }
    }
}

@Composable
private fun RegionChooserDialog(
    mandatory: Boolean,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = { if (!mandatory) onDismiss() },
        properties = if (mandatory) {
            DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)
        } else {
            DialogProperties()
        },
        title = {
            Text(
                stringResource(
                    if (mandatory) R.string.region_prompt_title else R.string.settings_section_region,
                ),
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    stringResource(
                        if (mandatory) R.string.region_prompt_message else R.string.region_picker_message,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    onClick = { onSelect(Config.REGION_CN) },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text(stringResource(R.string.region_cn))
                }
                OutlinedButton(
                    onClick = { onSelect(Config.REGION_GB) },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text(stringResource(R.string.region_gb))
                }
            }
        },
        confirmButton = {},
        dismissButton = if (mandatory) {
            null
        } else {
            {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        },
    )
}

@Composable
private fun AppNavigationRail(
    destination: Destination,
    onDestination: (Destination) -> Unit,
) {
    NavigationRail(
        containerColor = MaterialTheme.colorScheme.surface,
        header = {
            Column(
                modifier = Modifier.padding(top = 16.dp, bottom = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "b",
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Text(
                    "bingwall",
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        },
    ) {
        Destination.entries.forEach { item ->
            NavigationRailItem(
                selected = destination == item,
                onClick = { onDestination(item) },
                icon = { Icon(item.icon, contentDescription = null) },
                label = { Text(stringResource(item.labelRes)) },
            )
        }
    }
}

@Composable
private fun AppBottomBar(
    destination: Destination,
    onDestination: (Destination) -> Unit,
) {
    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
        Destination.entries.forEach { item ->
            NavigationBarItem(
                selected = destination == item,
                onClick = { onDestination(item) },
                icon = { Icon(item.icon, contentDescription = null) },
                label = { Text(stringResource(item.labelRes)) },
            )
        }
    }
}

@Composable
private fun HomeScreen(
    ui: AppUiState,
    onUpdate: () -> Unit,
    onOpenManual: () -> Unit,
    onChangeQuality: () -> Unit,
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
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Text(
                stringResource(R.string.nav_home),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
            )
        }
        item {
            HeroCard(
                entry = heroEntry,
                title = home.title,
                dateText = if (current != null) current.dateText() else home.appliedDate,
                lastResult = home.lastResult,
                quality = home.qualityLabel,
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricCard(stringResource(R.string.metric_next_update), home.nextAlarmText, Modifier.weight(1f))
                MetricCard(stringResource(R.string.metric_quality), home.qualityLabel, Modifier.weight(1f))
                MetricCard(stringResource(R.string.metric_auto_cache), if (home.autoCache) stringResource(R.string.switch_on) else stringResource(R.string.switch_off), Modifier.weight(1f))
            }
        }
        item {
            Button(
                onClick = onUpdate,
                enabled = !ui.updating,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                if (ui.updating) {
                    LoadingIndicator(
                        modifier = Modifier.size(22.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.action_updating))
                } else {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.action_update_now))
                }
            }
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onOpenManual,
                    modifier = Modifier.weight(1f).height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Text(stringResource(R.string.action_choose_wallpaper))
                }
                OutlinedButton(
                    onClick = onChangeQuality,
                    modifier = Modifier.weight(1f).height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Text(stringResource(R.string.action_change_quality))
                }
            }
        }
        item {
            SectionCard(title = stringResource(R.string.section_current_status)) {
                InfoLine(stringResource(R.string.label_cached_wallpapers), stringResource(R.string.cached_count_value, home.cachedCount))
                HorizontalDivider(Modifier.padding(vertical = 10.dp))
                InfoLine(
                    stringResource(R.string.label_latest_result),
                    home.lastResult,
                    stacked = true,
                )
                HorizontalDivider(Modifier.padding(vertical = 10.dp))
                InfoLine(stringResource(R.string.label_daily_target), home.dailyTarget)
                if (home.manualMode) {
                    HorizontalDivider(Modifier.padding(vertical = 10.dp))
                    InfoLine(stringResource(R.string.label_manual_wallpapers), pluralStringResource(R.plurals.manual_rotation_count, home.manualCount, home.manualCount))
                }
            }
        }
        item {
            SectionCard(title = stringResource(R.string.section_auto_update)) {
                Text(
                    stringResource(R.string.home_auto_update_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun HeroCard(
    entry: ManualEntry?,
    title: String,
    dateText: String,
    lastResult: String,
    quality: String,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(236.dp)
            .clip(RoundedCornerShape(28.dp)),
    ) {
        WallpaperImage(
            entry = entry,
            modifier = Modifier.fillMaxSize(),
            hero = true,
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Black.copy(alpha = 0.05f), Color.Black.copy(alpha = 0.68f)),
                    ),
                ),
        )
        Column(
            modifier = Modifier.fillMaxSize().padding(22.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    color = Color.White.copy(alpha = 0.18f),
                    shape = RoundedCornerShape(50),
                ) {
                    Text(
                        stringResource(R.string.hero_today_wallpaper),
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
                Text(
                    if (dateText.isBlank()) stringResource(R.string.hero_waiting) else dateText,
                    color = Color.White.copy(alpha = 0.88f),
                    style = MaterialTheme.typography.labelMedium,
                )
            }
            Column {
                Text(
                    if (title.isBlank()) stringResource(R.string.app_title) else title,
                    color = Color.White,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "$lastResult · $quality",
                    color = Color.White.copy(alpha = 0.82f),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun WallpaperImage(
    entry: ManualEntry?,
    modifier: Modifier = Modifier,
    hero: Boolean = false,
) {
    val context = LocalContext.current
    val bitmap by produceState<Bitmap?>(
        initialValue = null,
        entry?.startdate,
        entry?.cached,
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
        GradientArtwork(seed = entry?.startdate.orEmpty(), modifier = modifier)
    }
}

@Composable
private fun GradientArtwork(seed: String, modifier: Modifier = Modifier) {
    val palettes = listOf(
        listOf(Color(0xFF006B5F), Color(0xFF55B8AC), Color(0xFF062E2A)),
        listOf(Color(0xFF7A4D13), Color(0xFFD9A441), Color(0xFF33230D)),
        listOf(Color(0xFF1E4E6B), Color(0xFF79B8CF), Color(0xFF0B2230)),
        listOf(Color(0xFF2E4E3A), Color(0xFF89B38D), Color(0xFF122118)),
        listOf(Color(0xFF6B2440), Color(0xFFD56C71), Color(0xFF2B0D1A)),
    )
    val colors = palettes[abs(seed.hashCode()) % palettes.size]
    Box(modifier.background(Brush.linearGradient(colors))) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(
                color = Color.White.copy(alpha = 0.14f),
                radius = size.minDimension * 0.45f,
                center = Offset(size.width * 0.82f, size.height * 0.12f),
            )
            drawCircle(
                color = Color.Black.copy(alpha = 0.15f),
                radius = size.minDimension * 0.42f,
                center = Offset(size.width * 0.08f, size.height * 1.02f),
            )
        }
    }
}

@Composable
private fun MetricCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        ),
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 12.dp)) {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(Modifier.padding(18.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String, stacked: Boolean = false) {
    if (stacked) {
        Column(Modifier.fillMaxWidth()) {
            Text(
                label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                value,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    } else {
        Row(Modifier.fillMaxWidth()) {
            Text(
                label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(12.dp))
            Text(
                value,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.End,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun ManualScreen(
    manual: ManualUi,
    qualityMode: String,
    qualityOptions: List<QualityOption>,
    onQuality: (String) -> Unit,
    onToggle: (String) -> Unit,
    onSelectAll: () -> Unit,
    onCacheAll: () -> Unit,
    onApply: () -> Unit,
    onDelete: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(
                            stringResource(R.string.page_manual_title),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            when {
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
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TextButton(onClick = onSelectAll) {
                        Text(
                            when {
                                manual.selectedDates.isEmpty() -> stringResource(R.string.action_select_all)
                                manual.selectedDates.size == manual.entries.size && manual.entries.isNotEmpty() -> stringResource(R.string.action_deselect_all)
                                else -> stringResource(R.string.action_clear_selection)
                            },
                        )
                    }
                }
            }
            item {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    qualityOptions.forEach { option ->
                        FilterChip(
                            selected = qualityMode == option.mode,
                            onClick = { onQuality(option.mode) },
                            label = { Text(stringResource(option.labelRes)) },
                        )
                    }
                }
            }
            if (manual.entries.isEmpty()) {
                item {
                    Text(
                        if (manual.loading) stringResource(R.string.manual_loading_wait) else stringResource(R.string.manual_no_records),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 24.dp),
                    )
                }
            }
            items(manual.entries, key = { it.startdate }) { entry ->
                WallpaperRow(
                    entry = entry,
                    selected = entry.startdate in manual.selectedDates,
                    cached = entry.cached,
                    onClick = { onToggle(entry.startdate) },
                )
            }
        }
        AnimatedVisibility(visible = manual.selectedDates.isNotEmpty()) {
            SelectedActionBar(
                count = manual.selectedDates.size,
                onCacheAll = onCacheAll,
                onApply = onApply,
                onDelete = onDelete,
            )
        }
    }
}

@Composable
private fun WallpaperRow(
    entry: ManualEntry,
    selected: Boolean,
    cached: Boolean,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
            } else {
                MaterialTheme.colorScheme.surface
            },
        ),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WallpaperImage(
                entry = entry,
                modifier = Modifier.size(96.dp, 64.dp).clip(RoundedCornerShape(16.dp)),
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    L10n.wallpaperTitle(LocalContext.current, entry),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    "${entry.dateText()} · ${cacheSizeText(entry.cacheBytes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(7.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (cached) {
                        Icon(
                            Icons.Filled.Check,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            stringResource(R.string.label_cached),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 4.dp),
                        )
                    } else {
                        Text(
                            stringResource(R.string.label_not_cached),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Checkbox(
                checked = selected,
                onCheckedChange = { onClick() },
            )
        }
    }
}

@Composable
private fun SelectedActionBar(
    count: Int,
    onCacheAll: () -> Unit,
    onApply: () -> Unit,
    onDelete: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.selected_count, count),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                IconButton(onClick = onDelete) {
                    Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.action_delete_cache))
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onCacheAll,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text(stringResource(R.string.action_cache_all))
                }
                Button(
                    onClick = onApply,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text(stringResource(R.string.action_apply))
                }
            }
        }
    }
}

@Composable
private fun SettingsScreen(
    controller: AppController,
    settings: SettingsUi,
    manualMode: Boolean,
    permissions: BackgroundPermissions,
    onRefreshPermissions: () -> Unit,
    onOpenPermissionDialog: () -> Unit,
    onDailyTarget: (Int) -> Unit,
    onAutoCache: (Boolean) -> Unit,
    onPredictiveBack: (Boolean) -> Unit,
    onRegion: () -> Unit,
    onExitManualMode: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Text(
                stringResource(R.string.nav_settings),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
            )
        }
        item {
            SectionCard(title = stringResource(R.string.settings_section_interface)) {
                Text(
                    stringResource(R.string.settings_ui_style),
                    style = MaterialTheme.typography.bodyLarge,
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = settings.theme.uiStyle == UiStyle.MD3E,
                        onClick = { controller.setUiStyle(UiStyle.MD3E) },
                        label = { Text(stringResource(R.string.style_md3e)) },
                    )
                    FilterChip(
                        selected = settings.theme.uiStyle == UiStyle.MIUIX,
                        onClick = { controller.setUiStyle(UiStyle.MIUIX) },
                        label = { Text(stringResource(R.string.style_miuix)) },
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    stringResource(R.string.settings_ui_style_summary),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item {
            SectionCard(title = stringResource(R.string.settings_section_daily_target)) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    controller.targetOptions.forEach { option ->
                        FilterChip(
                            selected = settings.dailyTargetValue == option.target,
                            onClick = { onDailyTarget(option.target) },
                            label = { Text(stringResource(option.labelRes)) },
                        )
                    }
                }
            }
        }
        item {
            SectionCard(title = stringResource(R.string.settings_section_auto_cache)) {
                SettingSwitchRow(
                    title = stringResource(R.string.settings_auto_cache_title),
                    subtitle = stringResource(R.string.settings_auto_cache_subtitle),
                    checked = settings.autoCache,
                    onCheckedChange = onAutoCache,
                )
            }
        }
        item {
            SectionCard(title = stringResource(R.string.settings_section_back)) {
                SettingSwitchRow(
                    title = stringResource(R.string.settings_predictive_title),
                    subtitle = stringResource(R.string.settings_predictive_subtitle),
                    checked = settings.predictiveBack,
                    onCheckedChange = onPredictiveBack,
                )
            }
        }
        item {
            SectionCard(title = stringResource(R.string.settings_section_region)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(
                            if (settings.region == Config.REGION_GB) {
                                R.string.region_gb
                            } else {
                                R.string.region_cn
                            },
                        ),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onRegion) {
                        Text(stringResource(R.string.action_change_region))
                    }
                }
            }
        }
        item {
            SectionCard(title = stringResource(R.string.settings_section_mode)) {
                SettingInfoRow(stringResource(R.string.settings_current_mode), if (manualMode) stringResource(R.string.settings_mode_manual) else stringResource(R.string.settings_mode_daily))
                if (manualMode) {
                    Spacer(Modifier.height(8.dp))
                    TextButton(
                        onClick = onExitManualMode,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.action_restore_auto))
                    }
                }
            }
        }
        item {
            SectionCard(title = stringResource(R.string.settings_section_permissions)) {
                SettingInfoRow(stringResource(R.string.autostart), stringResource(permissions.autoStart.state.labelRes))
                Text(
                    permissions.autoStart.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
                HorizontalDivider(Modifier.padding(vertical = 10.dp))
                SettingInfoRow(
                    stringResource(R.string.battery_usage),
                    if (permissions.batteryUnlimited) {
                        stringResource(R.string.battery_unrestricted)
                    } else {
                        stringResource(R.string.battery_not_set)
                    },
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    TextButton(
                        onClick = onRefreshPermissions,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                    ) {
                        Text(stringResource(R.string.action_recheck))
                    }
                    TextButton(
                        onClick = onOpenPermissionDialog,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                    ) {
                        Text(stringResource(R.string.action_open_system_settings))
                    }
                }
            }
        }
        item {
            SectionCard(title = stringResource(R.string.settings_section_about)) {
                SettingInfoRow(stringResource(R.string.settings_about_app), "bingwall")
                HorizontalDivider(Modifier.padding(vertical = 10.dp))
                SettingInfoRow(stringResource(R.string.settings_about_design), "Material 3 · Expressive")
                HorizontalDivider(Modifier.padding(vertical = 10.dp))
                SettingInfoRow(stringResource(R.string.settings_about_version), stringResource(R.string.settings_about_version_value))
            }
        }
        item {
            Text(
                stringResource(R.string.settings_about_footnote),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 3.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SettingInfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun QualityDialog(
    options: List<QualityOption>,
    initial: String,
    onDismiss: () -> Unit,
    onConfirm: (QualityOption) -> Unit,
) {
    var choice by remember { mutableStateOf(options.firstOrNull { it.mode == initial } ?: options.first()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.action_change_quality)) },
        text = {
            Column {
                options.forEach { option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { choice = option }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = choice.mode == option.mode, onClick = { choice = option })
                        Text(stringResource(option.labelRes))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(choice) }) { Text(stringResource(R.string.action_ok)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun TargetDialog(
    options: List<TargetOption>,
    initial: Int,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (TargetOption) -> Unit,
) {
    var choice by remember { mutableStateOf(options.firstOrNull { it.target == initial } ?: options.last()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.target_dialog_title)) },
        text = {
            Column {
                options.forEach { option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { choice = option }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = choice.target == option.target, onClick = { choice = option })
                        Text(stringResource(option.labelRes))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(choice) }) { Text(confirmLabel) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun IntervalDialog(
    initialMinutes: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    var minutes by remember { mutableStateOf(initialMinutes.coerceIn(1, 1440)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.interval_dialog_title)) },
        text = {
            Column {
                Text(
                    stringResource(R.string.interval_dialog_message, L10n.minutesText(LocalContext.current, minutes)),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Slider(
                    value = minutes.toFloat(),
                    onValueChange = { minutes = it.roundToInt().coerceIn(1, 1440) },
                    valueRange = 1f..1440f,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(stringResource(R.string.interval_min_label), style = MaterialTheme.typography.labelSmall)
                    Text(stringResource(R.string.interval_max_label), style = MaterialTheme.typography.labelSmall)
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(minutes) }) { Text(stringResource(R.string.action_apply)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun PermissionSetupDialog(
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
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.permission_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(
                    stringResource(R.string.permission_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                PermissionActionRow(
                    title = stringResource(R.string.autostart),
                    description = if (autoStartState == AutoStartState.NOT_REQUIRED) {
                        stringResource(R.string.permission_autostart_desc_not_required)
                    } else {
                        stringResource(R.string.permission_autostart_desc)
                    },
                    detail = if (autoStartGranted) null else stringResource(R.string.permission_detected, autoStartDetail),
                    granted = autoStartGranted,
                    grantedLabel = if (autoStartState == AutoStartState.NOT_REQUIRED) stringResource(R.string.action_required_not) else stringResource(R.string.action_granted),
                    actionLabel = when (autoStartState) {
                        AutoStartState.UNKNOWN -> stringResource(R.string.action_check)
                        AutoStartState.NOT_REQUIRED -> stringResource(R.string.action_required_not)
                        else -> stringResource(R.string.action_enable)
                    },
                    onAction = onOpenAutoStart,
                )
                HorizontalDivider()
                PermissionActionRow(
                    title = stringResource(R.string.permission_battery_title),
                    description = stringResource(R.string.permission_battery_desc),
                    granted = batteryUnlimited,
                    grantedLabel = stringResource(R.string.action_granted),
                    actionLabel = stringResource(R.string.action_open_settings),
                    onAction = onOpenBattery,
                )
            }
        },
        confirmButton = {
            Row {
                TextButton(onClick = onNeverAsk) { Text(stringResource(R.string.action_never_ask)) }
                TextButton(onClick = onDismiss) {
                    Text(if (autoStartGranted && batteryUnlimited) stringResource(R.string.action_done) else stringResource(R.string.action_later))
                }
            }
        },
    )
}

@Composable
private fun PermissionActionRow(
    title: String,
    description: String,
    detail: String? = null,
    granted: Boolean,
    actionLabel: String,
    grantedLabel: String,
    onAction: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (granted) Icons.Filled.Check else Icons.Filled.Info,
            contentDescription = null,
            tint = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (detail != null) {
                Text(
                    detail,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        TextButton(onClick = onAction, enabled = !granted) {
            Text(if (granted) grantedLabel else actionLabel)
        }
    }
}

@Composable
private fun cacheSizeText(bytes: Long): String {
    if (bytes <= 0L) return stringResource(R.string.label_not_cached)
    return when {
        bytes >= 1024L * 1024L -> String.format(Locale.US, "%.2f MB", bytes / 1024.0 / 1024.0)
        bytes >= 1024L -> String.format(Locale.US, "%.0f KB", bytes / 1024.0)
        else -> "$bytes B"
    }
}

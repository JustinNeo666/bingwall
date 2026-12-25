@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)

package com.bingwall

import android.graphics.Bitmap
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
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class Destination(val label: String, val icon: ImageVector) {
    HOME("主页", Icons.Filled.Home),
    MANUAL("手动壁纸", Icons.AutoMirrored.Filled.List),
    SETTINGS("设置", Icons.Filled.Settings),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BingWallApp() {
    val context = LocalContext.current
    val activity = context as ComponentActivity
    val viewModel = remember(activity) {
        ViewModelProvider(activity).get(AppViewModel::class.java)
    }
    val controller = viewModel.controller
    val ui by controller.ui.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var destinationIndex by rememberSaveable { mutableStateOf(0) }
    val destination = Destination.entries[destinationIndex]

    var showTargetDialog by remember { mutableStateOf(false) }
    var targetForApply by remember { mutableStateOf<Int?>(null) }
    var showIntervalDialog by remember { mutableStateOf(false) }
    var showQualityDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showExitManualConfirm by remember { mutableStateOf(false) }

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
        showDeleteConfirm || showExitManualConfirm || showPermissionDialog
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
            destinationIndex = Destination.HOME.ordinal
        } catch (e: CancellationException) {
            predictiveBackProgress = 0f
            throw e
        }
    }
    // Toggle off: keep normal back behavior (no predictive content motion).
    BackHandler(
        enabled = destination != Destination.HOME && !ui.settings.predictiveBack && !anyDialogOpen,
    ) {
        destinationIndex = Destination.HOME.ordinal
    }

    BingWallDemoTheme {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = maxWidth >= 600.dp
            Row(Modifier.fillMaxSize()) {
                if (wide) {
                    AppNavigationRail(
                        destination = destination,
                        onDestination = { destinationIndex = it.ordinal },
                    )
                }
                Scaffold(
                    modifier = Modifier.weight(1f),
                    containerColor = MaterialTheme.colorScheme.background,
                    bottomBar = {
                        if (!wide) {
                            AppBottomBar(
                                destination = destination,
                                onDestination = { destinationIndex = it.ordinal },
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
                                    onOpenManual = { destinationIndex = Destination.MANUAL.ordinal },
                                    onChangeQuality = { showQualityDialog = true },
                                )

                                Destination.MANUAL -> ManualScreen(
                                    manual = ui.manual,
                                    qualityMode = ui.home.qualityMode,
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

        if (showPermissionDialog) {
            PermissionSetupDialog(
                autoStartState = permissions.autoStart.state,
                autoStartDetail = permissions.autoStart.detail,
                batteryUnlimited = permissions.batteryUnlimited,
                onOpenAutoStart = {
                    if (BackgroundPermissionChecker.openAutoStartSettings(context)) {
                        scope.launch { snackbarHostState.showSnackbar("已打开系统自启动设置") }
                    } else {
                        scope.launch { snackbarHostState.showSnackbar("没有找到自启动设置入口") }
                    }
                },
                onOpenBattery = {
                    if (BackgroundPermissionChecker.openBatterySettings(context)) {
                        scope.launch { snackbarHostState.showSnackbar("已打开电池优化设置") }
                    } else {
                        scope.launch { snackbarHostState.showSnackbar("没有找到电池优化设置入口") }
                    }
                },
                onDismiss = { showPermissionDialog = false },
                onNeverAsk = { neverAskPermissions() },
            )
        }

        if (showDeleteConfirm) {
            AlertDialog(
                onDismissRequest = { showDeleteConfirm = false },
                title = { Text("删除缓存") },
                text = {
                    Text(
                        "确定删除已选 ${ui.manual.selectedDates.size} 张壁纸的全部画质缓存？" +
                            "删除后会同时从主屏/锁屏手动选择中移除，且无法撤销。",
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        showDeleteConfirm = false
                        controller.deleteSelected()
                    }) { Text("删除") }
                },
                dismissButton = {
                    TextButton(onClick = { showDeleteConfirm = false }) { Text("取消") }
                },
            )
        }

        if (showExitManualConfirm) {
            AlertDialog(
                onDismissRequest = { showExitManualConfirm = false },
                title = { Text("恢复自动更新") },
                text = {
                    Text(
                        "这会关闭手动模式、清空当前手动选择，并立即把壁纸恢复为今天的必应图，" +
                            "之后恢复每日 0 点自动更新。确定继续？",
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        showExitManualConfirm = false
                        controller.exitManualMode()
                    }) { Text("确定") }
                },
                dismissButton = {
                    TextButton(onClick = { showExitManualConfirm = false }) { Text("取消") }
                },
            )
        }
    }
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
                label = { Text(item.label) },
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
                label = { Text(item.label) },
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
                "主页",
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
                MetricCard("下次更新", home.nextAlarmText, Modifier.weight(1f))
                MetricCard("画质", home.qualityLabel, Modifier.weight(1f))
                MetricCard("自动缓存", if (home.autoCache) "开启" else "关闭", Modifier.weight(1f))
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
                    Text("正在更新…")
                } else {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("立即更新壁纸")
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
                    Text("手动选择")
                }
                OutlinedButton(
                    onClick = onChangeQuality,
                    modifier = Modifier.weight(1f).height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Text("切换画质")
                }
            }
        }
        item {
            SectionCard(title = "当前状态") {
                InfoLine("已缓存壁纸", "${home.cachedCount} 张")
                HorizontalDivider(Modifier.padding(vertical = 10.dp))
                InfoLine("最近结果", home.lastResult)
                HorizontalDivider(Modifier.padding(vertical = 10.dp))
                InfoLine("每日应用位置", home.dailyTarget)
                if (home.manualMode) {
                    HorizontalDivider(Modifier.padding(vertical = 10.dp))
                    InfoLine("手动壁纸", "${home.manualCount} 张 · 随机轮换")
                }
            }
        }
        item {
            SectionCard(title = "自动更新") {
                Text(
                    "每天 0 点自动应用必应每日壁纸；手动选择后会按设定间隔随机切换。",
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
                        "今日壁纸",
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
                Text(
                    dateText.ifBlank { "等待更新" },
                    color = Color.White.copy(alpha = 0.88f),
                    style = MaterialTheme.typography.labelMedium,
                )
            }
            Column {
                Text(
                    title.ifBlank { "必应每日壁纸" },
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
private fun InfoLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ManualScreen(
    manual: ManualUi,
    qualityMode: String,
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
                            "手动选择",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            when {
                                manual.loading -> "正在获取必应历史…"
                                manual.error != null -> "获取失败：${manual.error}；已显示本地记录，共 ${manual.entries.size} 张"
                                else -> "共 ${manual.entries.size} 张（其中已缓存 ${manual.cachedCount} 张）"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TextButton(onClick = onSelectAll) {
                        Text(
                            when {
                                manual.selectedDates.isEmpty() -> "全选"
                                manual.selectedDates.size == manual.entries.size && manual.entries.isNotEmpty() -> "取消全选"
                                else -> "取消多选"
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
                    AppControllerQualityOptions.forEach { option ->
                        FilterChip(
                            selected = qualityMode == option.mode,
                            onClick = { onQuality(option.mode) },
                            label = { Text(option.label) },
                        )
                    }
                }
            }
            if (manual.entries.isEmpty()) {
                item {
                    Text(
                        if (manual.loading) "正在加载，请稍候…" else "没有可用的壁纸记录",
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
                    entry.safeTitle(),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    "${entry.dateText()} · ${formatBytes(entry.cacheBytes)}",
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
                            "已缓存",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 4.dp),
                        )
                    } else {
                        Text(
                            "未缓存",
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
                    "已选 $count 张",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                IconButton(onClick = onDelete) {
                    Icon(Icons.Filled.Delete, contentDescription = "删除缓存")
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
                    Text("缓存全部画质")
                }
                Button(
                    onClick = onApply,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text("应用")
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
    onExitManualMode: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Text(
                "设置",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
            )
        }
        item {
            SectionCard(title = "每日壁纸的应用") {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    controller.targetOptions.forEach { option ->
                        FilterChip(
                            selected = settings.dailyTargetValue == option.target,
                            onClick = { onDailyTarget(option.target) },
                            label = { Text(option.label) },
                        )
                    }
                }
            }
        }
        item {
            SectionCard(title = "自动缓存") {
                SettingSwitchRow(
                    title = "安装/升级与每日更新后自动缓存",
                    subtitle = "自动下载当前壁纸全部三画质并保存名称",
                    checked = settings.autoCache,
                    onCheckedChange = onAutoCache,
                )
            }
        }
        item {
            SectionCard(title = "返回动画") {
                SettingSwitchRow(
                    title = "预测式返回动画",
                    subtitle = "返回上一页时内容跟随手势；关闭后使用普通返回",
                    checked = settings.predictiveBack,
                    onCheckedChange = onPredictiveBack,
                )
            }
        }
        item {
            SectionCard(title = "壁纸模式") {
                SettingInfoRow("当前模式", if (manualMode) "手动选择 · 随机轮换" else "每日自动更新")
                if (manualMode) {
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = onExitManualMode) {
                        Text("恢复自动更新")
                    }
                }
            }
        }
        item {
            SectionCard(title = "后台权限") {
                SettingInfoRow("自启动", permissions.autoStart.state.label)
                Text(
                    permissions.autoStart.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
                HorizontalDivider(Modifier.padding(vertical = 10.dp))
                SettingInfoRow(
                    "电池使用",
                    if (permissions.batteryUnlimited) "无限制" else "未设置",
                )
                Spacer(Modifier.height(8.dp))
                Row {
                    TextButton(onClick = onRefreshPermissions) { Text("重新检测") }
                    TextButton(onClick = onOpenPermissionDialog) { Text("去系统设置") }
                }
            }
        }
        item {
            SectionCard(title = "关于") {
                SettingInfoRow("应用", "bingwall")
                HorizontalDivider(Modifier.padding(vertical = 10.dp))
                SettingInfoRow("设计语言", "Material 3 · Expressive")
                HorizontalDivider(Modifier.padding(vertical = 10.dp))
                SettingInfoRow("版本", "2.0.0")
            }
        }
        item {
            Text(
                "权限检测和系统设置跳转是真实行为；每日更新、手动应用和缓存均为真实功能。",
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
        title = { Text("切换画质") },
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
                        Text(option.label)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(choice) }) { Text("确定") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun TargetDialog(
    options: List<TargetOption>,
    initial: Int,
    onDismiss: () -> Unit,
    onConfirm: (TargetOption) -> Unit,
) {
    var choice by remember { mutableStateOf(options.firstOrNull { it.target == initial } ?: options.last()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("应用位置") },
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
                        Text(option.label)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(choice) }) { Text("下一步") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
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
        title = { Text("轮换间隔") },
        text = {
            Column {
                Text(
                    "应用后会每隔 ${minutesText(minutes)} 随机切换一张",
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
                    Text("1 分钟", style = MaterialTheme.typography.labelSmall)
                    Text("24 小时", style = MaterialTheme.typography.labelSmall)
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(minutes) }) { Text("应用") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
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
        title = { Text("允许 bingwall 后台运行") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(
                    "为了保证每日壁纸按时更新，需要开启以下权限。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                PermissionActionRow(
                    title = "自启动",
                    description = if (autoStartState == AutoStartState.NOT_REQUIRED) {
                        "未找到自启动设置入口，按类原生系统处理，只需要电池无限制"
                    } else {
                        "允许应用开机或后台自动启动"
                    },
                    detail = if (autoStartGranted) null else "检测：$autoStartDetail",
                    granted = autoStartGranted,
                    grantedLabel = if (autoStartState == AutoStartState.NOT_REQUIRED) "不需要" else "已允许",
                    actionLabel = when (autoStartState) {
                        AutoStartState.UNKNOWN -> "去检查"
                        AutoStartState.NOT_REQUIRED -> "不需要"
                        else -> "去开启"
                    },
                    onAction = onOpenAutoStart,
                )
                HorizontalDivider()
                PermissionActionRow(
                    title = "电池使用不受限制",
                    description = "避免系统在后台冻结壁纸更新",
                    granted = batteryUnlimited,
                    actionLabel = "去设置",
                    onAction = onOpenBattery,
                )
            }
        },
        confirmButton = {
            Row {
                TextButton(onClick = onNeverAsk) { Text("不再提示") }
                TextButton(onClick = onDismiss) {
                    Text(if (autoStartGranted && batteryUnlimited) "完成" else "稍后")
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
    grantedLabel: String = "已允许",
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

private val AppControllerQualityOptions: List<QualityOption>
    get() = listOf(
        QualityOption("填满屏幕", Config.MODE_SCREEN),
        QualityOption("横版原图", Config.MODE_ORIGINAL),
        QualityOption("竖版 1080", Config.MODE_PORTRAIT),
    )

private fun formatBytes(bytes: Long): String {
    return when {
        bytes <= 0L -> "未缓存"
        bytes >= 1024L * 1024L -> String.format(Locale.US, "%.2f MB", bytes / 1024.0 / 1024.0)
        bytes >= 1024L -> String.format(Locale.US, "%.0f KB", bytes / 1024.0)
        else -> "$bytes B"
    }
}

private fun minutesText(minutes: Int): String {
    val m = minutes.coerceIn(1, 1440)
    return when {
        m % 1440 == 0 -> "${m / 1440} 天"
        m % 60 == 0 -> "${m / 60} 小时"
        else -> "$m 分钟"
    }
}

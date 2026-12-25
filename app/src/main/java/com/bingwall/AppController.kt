package com.bingwall

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class QualityOption(val label: String, val mode: String)

data class TargetOption(val label: String, val target: Int)

data class HomeUi(
    val startdate: String = "",
    val title: String = "必应每日壁纸",
    val copyright: String = "",
    val appliedDate: String = "",
    val lastResult: String = "正在加载…",
    val nextAlarmText: String = "--:--",
    val qualityLabel: String = "填满屏幕",
    val qualityMode: String = Config.MODE_SCREEN,
    val autoCache: Boolean = true,
    val dailyTarget: String = "主屏幕+锁定屏幕",
    val dailyTargetValue: Int = Config.TARGET_BOTH,
    val cachedCount: Int = 0,
    val manualMode: Boolean = false,
    val manualCount: Int = 0,
    val todayUpdated: Boolean = false,
)

data class ManualUi(
    val entries: List<ManualEntry> = emptyList(),
    val selectedDates: Set<String> = emptySet(),
    val loading: Boolean = true,
    val historyLoaded: Boolean = false,
    val error: String? = null,
    val cachedCount: Int = 0,
)

data class SettingsUi(
    val autoCache: Boolean = true,
    val dailyTarget: String = "主屏幕+锁定屏幕",
    val dailyTargetValue: Int = Config.TARGET_BOTH,
    val manualInterval: Int = 60,
    val predictiveBack: Boolean = true,
)

data class AppUiState(
    val home: HomeUi = HomeUi(),
    val manual: ManualUi = ManualUi(),
    val settings: SettingsUi = SettingsUi(),
    val updating: Boolean = false,
    val busy: String? = null,
    val message: String? = null,
    val messageSeq: Long = 0L,
)

class AppController(context: Context) {

    private val app: Context = context.applicationContext
    private val job = SupervisorJob()
    private val scope = CoroutineScope(job + Dispatchers.IO)
    private val opMutex = Mutex()
    private val _ui = MutableStateFlow(AppUiState())
    val ui: StateFlow<AppUiState> = _ui.asStateFlow()

    private var remoteEntries: List<ManualEntry> = emptyList()
    private var historyLoaded = false
    private var lastRemoteError: String? = null
    private var historyLoading = false

    val qualityOptions = listOf(
        QualityOption("填满屏幕", Config.MODE_SCREEN),
        QualityOption("横版原图", Config.MODE_ORIGINAL),
        QualityOption("竖版 1080", Config.MODE_PORTRAIT),
    )
    val targetOptions = listOf(
        TargetOption("主屏幕", Config.TARGET_HOME),
        TargetOption("锁定屏幕", Config.TARGET_LOCK),
        TargetOption("主屏幕+锁定屏幕", Config.TARGET_BOTH),
    )

    init {
        scope.launch {
            Log.init(app)
            ManualStore.migrateLegacy(app)
            Alarms.scheduleAll(app)
            CatchUpJobService.schedule(app)
            AutoCacheJobService.scheduleIfNeeded(app)
            refreshHome()
            refreshSettings()
            maybeCatchUpOnStart()
            loadHistory()
        }
    }

    fun close() {
        job.cancel()
    }

    fun refreshAll() {
        scope.launch {
            refreshHome()
            refreshSettings()
        }
        loadHistory()
    }

    fun refreshHomeOnly() {
        scope.launch {
            refreshHome()
            refreshSettings()
        }
    }

    fun loadHistory() {
        if (historyLoading) return
        historyLoading = true
        _ui.update { it.copy(manual = it.manual.copy(loading = true, error = null)) }
        scope.launch {
            var remote: List<ManualEntry> = emptyList()
            var loaded = false
            var error: String? = null
            try {
                remote = Bing.fetchHistory(System.currentTimeMillis() + 45_000L).map {
                    ManualEntry(it.startdate, it.host, it.urlbase, it.title, it.copyright)
                }
                loaded = true
            } catch (t: Throwable) {
                error = t.message ?: "获取必应历史失败"
            }
            remoteEntries = remote
            historyLoaded = loaded
            lastRemoteError = error
            historyLoading = false
            refreshManualFromLocal()
            refreshHome()
        }
    }

    fun updateNow() {
        if (_ui.value.updating) return
        runExclusive("正在更新壁纸…") {
            _ui.update { it.copy(updating = true) }
            try {
                val cfg = Config.get(app)
                val message = if (cfg.manualMode()) {
                    manualApplyNow()
                } else {
                    Updater.run(app, "ui", true, 180_000L).message
                }
                refreshHome()
                refreshManualFromLocal()
                postMessage(message)
            } finally {
                _ui.update { it.copy(updating = false) }
            }
        }
    }

    fun setQuality(mode: String) {
        val cfg = Config.get(app)
        if (cfg.mode() == mode) {
            refreshHomeOnly()
            return
        }
        if (cfg.manualMode() && ManualStore.totalCount(app) > 0) {
            runExclusive("正在切换画质并重新应用…") {
                cfg.setMode(mode)
                val result = manualApplyNow()
                refreshHome()
                refreshManualFromLocal()
                postMessage("画质已切换为 ${Config.humanMode(mode)}；$result")
            }
        } else {
            cfg.setMode(mode)
            postMessage("画质已切换为：" + Config.humanMode(mode) + "（下次更新生效）")
            refreshHomeOnly()
        }
    }

    fun setDailyTarget(target: Int) {
        Config.get(app).setDailyTarget(target)
        postMessage("每日壁纸已设置为：" + Config.targetLabel(target) + "（下次更新生效）")
        refreshHomeOnly()
    }

    fun setAutoCache(enabled: Boolean) {
        Config.get(app).setAutoCacheEnabled(enabled)
        if (enabled) {
            AutoCacheJobService.scheduleIfNeeded(app)
            postMessage("已开启自动缓存：安装/升级与每日更新后缓存全部画质")
        } else {
            AutoCacheJobService.cancel(app)
            postMessage("已关闭自动缓存；手动缓存不受影响")
        }
        refreshHomeOnly()
        scope.launch { refreshManualFromLocal() }
    }

    fun setPredictiveBack(enabled: Boolean) {
        Config.get(app).setPredictiveBackEnabled(enabled)
        _ui.update { state ->
            state.copy(settings = state.settings.copy(predictiveBack = enabled))
        }
        postMessage(if (enabled) "已开启预测式返回动画" else "已关闭预测式返回动画")
    }

    fun setManualInterval(minutes: Int) {
        Config.get(app).setManualInterval(minutes)
        refreshSettingsAsync()
    }

    fun exitManualMode() {
        runExclusive("正在恢复自动更新…") {
            val cfg = Config.get(app)
            cfg.setManualMode(false)
            cfg.setManualPair(false)
            cfg.setManualLastAtFor(Config.TARGET_BOTH, 0L)
            cfg.setManualLastFor(Config.TARGET_BOTH, "")
            ManualStore.save(app, emptyList())
            ManualStore.saveLock(app, emptyList())
            val state = State.load(app.filesDir)
            state.manual = 0
            state.appliedDate = ""
            state.save(app.filesDir)
            Alarms.scheduleAll(app)
            CatchUpJobService.schedule(app)
            Updater.run(app, "manual-exit", true, 90_000L)
            refreshHome()
            refreshManualFromLocal()
            postMessage("已恢复每日自动更新，并应用了今天的必应壁纸")
        }
    }

    fun toggleSelection(startdate: String) {
        _ui.update { state ->
            val selected = if (startdate in state.manual.selectedDates) {
                state.manual.selectedDates - startdate
            } else {
                state.manual.selectedDates + startdate
            }
            state.copy(manual = state.manual.copy(selectedDates = selected))
        }
    }

    fun selectAll() {
        _ui.update { state ->
            val all = state.manual.entries.map { it.startdate }.toSet()
            state.copy(manual = state.manual.copy(selectedDates = all))
        }
    }

    fun clearSelection() {
        _ui.update { state -> state.copy(manual = state.manual.copy(selectedDates = emptySet())) }
    }

    fun cacheSelected() {
        val selected = selectedEntries()
        if (selected.isEmpty()) return
        runExclusive("正在缓存全部画质…") {
            val result = try {
                ManualWallpaper.tryCacheAllQualities(
                    app,
                    selected,
                    System.currentTimeMillis() + 10 * 60 * 1000L,
                )
            } catch (t: Throwable) {
                postMessage("缓存失败：" + (t.message ?: "未知错误"))
                null
            }
            if (result == null) {
                postMessage("已有缓存任务在运行，请稍后再试")
            } else {
                refreshManualFromLocal()
                refreshHome()
                postMessage("缓存完成：完整 ${result.complete} 张，部分 ${result.partial} 张，失败 ${result.failed} 张")
            }
        }
    }

    fun deleteSelected() {
        val selected = selectedEntries()
        val deletable = selected.filter { it.deletable && it.cached }
        if (deletable.isEmpty()) {
            postMessage("所选壁纸中没有可删除的旧缓存")
            return
        }
        runExclusive("正在删除缓存…") {
            val removed = try {
                ManualWallpaper.deleteCached(app, deletable)
            } catch (t: Throwable) {
                postMessage("删除失败：" + (t.message ?: "未知错误"))
                return@runExclusive
            }
            _ui.update { state ->
                state.copy(
                    manual = state.manual.copy(
                        selectedDates = state.manual.selectedDates -
                            deletable.map { it.startdate }.toSet(),
                    ),
                )
            }
            refreshManualFromLocal()
            refreshHome()
            Alarms.scheduleAll(app)
            postMessage("已删除 $removed 张旧壁纸缓存")
        }
    }

    fun applySelected(target: Int, intervalMinutes: Int) {
        val selected = selectedEntries()
        if (selected.isEmpty()) {
            postMessage("请先选择要应用的壁纸")
            return
        }
        runExclusive("正在应用壁纸…") {
            val first = selected.first()
            try {
                // Validate/apply before persisting manual mode. If this fails,
                // the app stays in automatic mode and keeps its daily alarm.
                ManualWallpaper.applyEntry(
                    app,
                    first,
                    System.currentTimeMillis() + 120_000L,
                    target,
                )
                Config.get(app).setManualInterval(intervalMinutes)
                ManualWallpaper.saveSelection(app, selected, target)
                refreshHome()
                refreshManualFromLocal()
                val message = if (selected.size >= 2) {
                    "已开启随机切换（" + Config.targetLabel(target) + "）：每 " +
                        minutesText(intervalMinutes) + "换一张"
                } else {
                    "已应用手动壁纸（" + Config.targetLabel(target) + "）：" + first.dateText()
                }
                postMessage(message)
            } catch (t: Throwable) {
                Log.e("AppController", "apply selected failed", t)
                refreshHome()
                postMessage("应用失败：" + (t.message ?: "未知错误") + "；已保持自动更新")
            }
        }
    }

    private fun maybeCatchUpOnStart() {
        if (Config.get(app).manualMode()) return
        val state = State.load(app.filesDir)
        if (Updater.today() == state.appliedDate) return
        runExclusive("正在补更今天的壁纸…") {
            try {
                Updater.run(app, "ui-start", false, 45_000L)
            } catch (t: Throwable) {
                Log.w("AppController", "startup catch-up failed: " + t.message)
            }
            refreshHome()
            refreshManualFromLocal()
        }
    }

    private fun manualApplyNow(): String {
        ManualStore.migrateLegacy(app)
        val cfg = Config.get(app)
        val home = ManualStore.load(app)
        val lock = ManualStore.loadLock(app)
        val deadline = System.currentTimeMillis() + 120_000L
        var any = false
        var success = 0
        var failed = 0
        var lastError: String? = null

        fun runOne(target: Int, list: List<ManualEntry>) {
            any = true
            try {
                if (list.size >= 2) {
                    ManualWallpaper.rotate(app, target)
                } else {
                    ManualWallpaper.applyEntry(app, list[0], deadline, target)
                }
                success++
            } catch (t: Throwable) {
                failed++
                lastError = t.message
            }
        }

        if (cfg.manualPair()) {
            if (home.isNotEmpty()) runOne(Config.TARGET_BOTH, home)
        } else {
            if (home.isNotEmpty()) runOne(Config.TARGET_HOME, home)
            if (lock.isNotEmpty()) runOne(Config.TARGET_LOCK, lock)
        }

        return when {
            !any -> "还没有选择壁纸，请先点「手动选择」"
            success == 0 -> "应用失败：" + (lastError ?: "未知错误")
            failed > 0 -> "部分应用失败：" + (lastError ?: "未知错误")
            else -> "已重新应用手动壁纸"
        }
    }

    private fun selectedEntries(): List<ManualEntry> {
        val selected = _ui.value.manual.selectedDates
        return _ui.value.manual.entries.filter { it.startdate in selected }
    }

    private fun runExclusive(label: String, block: suspend () -> Unit) {
        if (_ui.value.busy != null || _ui.value.updating) {
            postMessage("正在处理，请稍候…")
            return
        }
        if (!opMutex.tryLock()) {
            postMessage("正在处理，请稍候…")
            return
        }
        _ui.update { it.copy(busy = label) }
        scope.launch {
            try {
                block()
            } catch (t: Throwable) {
                Log.e("AppController", "operation failed: $label", t)
                postMessage("操作失败：" + (t.message ?: "未知错误"))
            } finally {
                _ui.update { it.copy(busy = null) }
                opMutex.unlock()
            }
        }
    }

    private fun refreshHome() {
        val cfg = Config.get(app)
        val state = State.load(app.filesDir)
        val sizes = ManualWallpaper.cacheSizes(app)
        var title = "必应每日壁纸"
        var copyright = state.copyright
        var startdate = state.startdate
        val current = _ui.value.manual.entries.firstOrNull {
            it.startdate == state.startdate && it.startdate.isNotEmpty()
        }
        if (current != null) {
            startdate = current.startdate
            title = current.safeTitle()
            if (current.copyright.isNotBlank()) copyright = current.copyright
        }
        val nextAt = cfg.nextAlarmMillis()
        val nextText = if (nextAt > 0L) {
            SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(nextAt))
        } else {
            "--:--"
        }
        _ui.update {
            it.copy(
                home = HomeUi(
                    startdate = startdate,
                    title = title,
                    copyright = copyright,
                    appliedDate = state.appliedDate,
                    lastResult = cfg.lastResult().ifBlank { state.lastResult }.ifBlank { "暂无更新记录" },
                    nextAlarmText = nextText,
                    qualityLabel = Config.humanMode(cfg.mode()),
                    qualityMode = cfg.mode(),
                    autoCache = cfg.autoCacheEnabled(),
                    dailyTarget = Config.targetLabel(cfg.dailyTarget()),
                    dailyTargetValue = cfg.dailyTarget(),
                    cachedCount = sizes.size,
                    manualMode = cfg.manualMode(),
                    manualCount = ManualStore.totalCount(app),
                    todayUpdated = Updater.today() == state.appliedDate,
                ),
            )
        }
    }

    private fun refreshSettings() {
        val cfg = Config.get(app)
        _ui.update {
            it.copy(
                settings = SettingsUi(
                    autoCache = cfg.autoCacheEnabled(),
                    dailyTarget = Config.targetLabel(cfg.dailyTarget()),
                    dailyTargetValue = cfg.dailyTarget(),
                    manualInterval = cfg.manualInterval(),
                    predictiveBack = cfg.predictiveBackEnabled(),
                ),
            )
        }
    }

    private fun refreshSettingsAsync() {
        scope.launch { refreshSettings() }
    }

    private fun refreshManualFromLocal() {
        val oldSelection = _ui.value.manual.selectedDates
        val sizes = ManualWallpaper.cacheSizes(app)
        val meta = ManualStore.loadMeta(app)
        val merged = ArrayList<ManualEntry>()
        val seen = HashSet<String>()
        for (entry in remoteEntries) {
            if (seen.add(entry.startdate)) merged.add(entry)
        }
        addSaved(merged, seen, ManualStore.load(app))
        addSaved(merged, seen, ManualStore.loadLock(app))
        val cachedDates = sizes.keys.sortedDescending()
        for (date in cachedDates) {
            if (seen.add(date)) {
                merged.add(meta[date] ?: ManualEntry(date, "", "", "已缓存壁纸", ""))
            }
        }
        val historyDates = remoteEntries.map { it.startdate }.toSet()
        var cachedCount = 0
        for (entry in merged) {
            val bytes = sizes[entry.startdate]
            entry.cached = bytes != null && bytes > 0L
            entry.cacheBytes = bytes ?: 0L
            if (entry.cached) {
                cachedCount++
                entry.deletable = ManualWallpaper.isOlderThan15Days(entry.startdate) &&
                    !(historyLoaded && entry.startdate in historyDates)
            } else {
                entry.deletable = false
            }
        }
        val validSelection = oldSelection.filter { date -> merged.any { it.startdate == date } }.toSet()
        _ui.update {
            it.copy(
                manual = ManualUi(
                    entries = merged,
                    selectedDates = validSelection,
                    loading = false,
                    historyLoaded = historyLoaded,
                    error = lastRemoteError,
                    cachedCount = cachedCount,
                ),
            )
        }
    }

    private fun addSaved(out: MutableList<ManualEntry>, seen: MutableSet<String>, saved: List<ManualEntry>) {
        for (entry in saved) {
            if (seen.add(entry.startdate)) out.add(entry)
        }
    }

    private fun postMessage(message: String) {
        _ui.update { it.copy(message = message, messageSeq = it.messageSeq + 1L) }
    }

    private fun minutesText(minutes: Int): String {
        val m = minutes.coerceIn(1, 1440)
        return when {
            m % 1440 == 0 -> "${m / 1440} 天"
            m % 60 == 0 -> "${m / 60} 小时"
            else -> "$m 分钟"
        }
    }
}

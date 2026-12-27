package com.bingwall

import android.content.Context
import androidx.annotation.StringRes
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

data class QualityOption(@StringRes val labelRes: Int, val mode: String)

data class TargetOption(@StringRes val labelRes: Int, val target: Int)

data class HomeUi(
    val startdate: String = "",
    val title: String = "",
    val copyright: String = "",
    val appliedDate: String = "",
    val lastResult: String = "",
    val nextAlarmText: String = "--:--",
    val qualityLabel: String = "",
    val qualityMode: String = Config.MODE_SCREEN,
    val autoCache: Boolean = true,
    val dailyTarget: String = "",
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
    val dailyTarget: String = "",
    val dailyTargetValue: Int = Config.TARGET_BOTH,
    val manualInterval: Int = 60,
    val predictiveBack: Boolean = true,
    val region: String = "",
    val theme: ThemeOptions = ThemeOptions(),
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

class AppController(context: Context) : MiuixThemeActions {

    private val app: Context = context.applicationContext
    private val job = SupervisorJob()
    private val scope = CoroutineScope(job + Dispatchers.IO)
    private val opMutex = Mutex()
    private val _ui = MutableStateFlow(initialUi())
    val ui: StateFlow<AppUiState> = _ui.asStateFlow()

    private var remoteEntries: List<ManualEntry> = emptyList()
    private var historyLoaded = false
    private var lastRemoteError: String? = null
    private var historyLoading = false
    private var historyGeneration = 0

    val qualityOptions = listOf(
        QualityOption(R.string.mode_screen_short, Config.MODE_SCREEN),
        QualityOption(R.string.mode_original_short, Config.MODE_ORIGINAL),
        QualityOption(R.string.mode_portrait_short, Config.MODE_PORTRAIT),
    )
    val targetOptions = listOf(
        TargetOption(R.string.target_home, Config.TARGET_HOME),
        TargetOption(R.string.target_lock, Config.TARGET_LOCK),
        TargetOption(R.string.target_both, Config.TARGET_BOTH),
    )

    private fun initialUi(): AppUiState {
        val target = Config.targetLabel(app, Config.TARGET_BOTH)
        return AppUiState(
            home = HomeUi(
                title = L10n.get(app, R.string.app_title),
                lastResult = L10n.get(app, R.string.state_loading),
                qualityLabel = Config.humanMode(app, Config.MODE_SCREEN),
                dailyTarget = target,
            ),
            settings = SettingsUi(
                dailyTarget = target,
                region = Config.get(app).region(),
                theme = ThemeStore.themeOptions(app),
            ),
        )
    }

    init {
        scope.launch {
            Log.init(app)
            ManualStore.migrateLegacy(app)
            Alarms.scheduleAll(app)
            CatchUpJobService.schedule(app)
            if (Config.get(app).hasRegion()) {
                AutoCacheJobService.scheduleIfNeeded(app)
            }
            DailyCacheJobService.scheduleDailyIfNeeded(app)
            refreshHome()
            refreshSettings()
            if (Config.get(app).hasRegion()) {
                maybeCatchUpOnStart()
                loadHistory()
            }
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

    fun loadHistory(force: Boolean = false) {
        if (historyLoading && !force) return
        val generation = ++historyGeneration
        historyLoading = true
        _ui.update { it.copy(manual = it.manual.copy(loading = true, error = null)) }
        scope.launch {
            var remote: List<ManualEntry> = emptyList()
            var loaded = false
            var error: String? = null
            try {
                val region = Config.get(app).regionOrChina()
                remote = Bing.fetchHistory(
                    Config.marketForRegion(region),
                    System.currentTimeMillis() + 45_000L,
                ).map {
                    ManualEntry.fromBing(it, region)
                }
                ManualWallpaper.refreshCachedTitles(app, region, remote)
                loaded = true
            } catch (t: Throwable) {
                error = t.message ?: L10n.get(app, R.string.msg_history_load_failed)
            }
            if (generation != historyGeneration) return@launch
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
        runExclusive(L10n.get(app, R.string.msg_updating_wallpaper)) {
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
            runExclusive(L10n.get(app, R.string.msg_changing_quality)) {
                cfg.setMode(mode)
                val result = manualApplyNow()
                refreshHome()
                refreshManualFromLocal()
                postMessage(
                    L10n.get(
                        app,
                        R.string.msg_quality_changed_result,
                        Config.humanMode(app, mode),
                        result,
                    ),
                )
            }
        } else {
            cfg.setMode(mode)
            postMessage(
                L10n.get(app, R.string.msg_quality_changed_pending, Config.humanMode(app, mode)),
            )
            refreshHomeOnly()
        }
    }

    fun setDailyTarget(target: Int) {
        Config.get(app).setDailyTarget(target)
        postMessage(
            L10n.get(app, R.string.msg_daily_target_set, Config.targetLabel(app, target)),
        )
        refreshHomeOnly()
    }

    fun setAutoCache(enabled: Boolean) {
        Config.get(app).setAutoCacheEnabled(enabled)
        if (enabled) {
            AutoCacheJobService.scheduleIfNeeded(app)
            DailyCacheJobService.onAutoCacheSettingChanged(app)
            postMessage(L10n.get(app, R.string.msg_auto_cache_enabled))
        } else {
            AutoCacheJobService.cancel(app)
            DailyCacheJobService.onAutoCacheSettingChanged(app)
            postMessage(L10n.get(app, R.string.msg_auto_cache_disabled))
        }
        refreshHomeOnly()
        scope.launch { refreshManualFromLocal() }
    }

    fun setPredictiveBack(enabled: Boolean) {
        Config.get(app).setPredictiveBackEnabled(enabled)
        _ui.update { state ->
            state.copy(settings = state.settings.copy(predictiveBack = enabled))
        }
        postMessage(
            L10n.get(
                app,
                if (enabled) R.string.msg_predictive_enabled else R.string.msg_predictive_disabled,
            ),
        )
    }

    fun setManualInterval(minutes: Int) {
        Config.get(app).setManualInterval(minutes)
        refreshSettingsAsync()
    }

    fun setUiStyle(style: String) {
        val value = UiStyle.fromValue(style)
        ThemeStore.setUiStyle(app, value)
        updateTheme { it.copy(uiStyle = value) }
    }

    override fun setColorMode(mode: Int) {
        val theme = _ui.value.settings.theme
        var next = ColorMode.fromValue(mode)
        if (!theme.miuixMonet && next.isMonet) {
            next = ColorMode.fromValue(next.toNonMonetMode())
        } else if (theme.miuixMonet && !next.isMonet) {
            next = ColorMode.fromValue(next.toMonetMode())
        }
        ThemeStore.setThemeMode(app, next.value)
        updateTheme { it.copy(colorMode = next.value) }
    }

    override fun setMiuixMonet(enabled: Boolean) {
        val theme = _ui.value.settings.theme
        val currentMode = ColorMode.fromValue(theme.colorMode)
        val nextMode = if (enabled) {
            if (currentMode.isMonet) currentMode else ColorMode.fromValue(currentMode.toMonetMode())
        } else {
            if (currentMode.isMonet) ColorMode.fromValue(currentMode.toNonMonetMode()) else currentMode
        }
        ThemeStore.setMiuixMonet(app, enabled)
        ThemeStore.setThemeMode(app, nextMode.value)
        updateTheme {
            it.copy(
                miuixMonet = enabled,
                colorMode = nextMode.value,
            )
        }
    }

    override fun setMiuixPureBlack(enabled: Boolean) {
        ThemeStore.setMiuixPureBlack(app, enabled)
        updateTheme { it.copy(miuixPureBlack = enabled) }
    }

    override fun setKeyColor(color: Int) {
        ThemeStore.setKeyColor(app, color)
        updateTheme { it.copy(keyColor = color) }
    }

    override fun setPaletteStyle(style: String) {
        ThemeStore.setPaletteStyle(app, style)
        updateTheme { it.copy(paletteStyle = style) }
    }

    override fun setColorSpec(spec: String) {
        ThemeStore.setColorSpec(app, spec)
        updateTheme { it.copy(colorSpec = spec) }
    }

    override fun setEnableBlur(enabled: Boolean) {
        ThemeStore.setEnableBlur(app, enabled)
        updateTheme { it.copy(enableBlur = enabled) }
    }

    private fun updateTheme(transform: (ThemeOptions) -> ThemeOptions) {
        _ui.update { state ->
            state.copy(
                settings = state.settings.copy(theme = transform(state.settings.theme)),
            )
        }
    }

    fun exitManualMode() {
        runExclusive(L10n.get(app, R.string.msg_restoring_auto)) {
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
            postMessage(L10n.get(app, R.string.msg_restored_auto))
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
        runExclusive(L10n.get(app, R.string.msg_caching_all)) {
            val result = try {
                ManualWallpaper.tryCacheAllQualities(
                    app,
                    selected,
                    System.currentTimeMillis() + 10 * 60 * 1000L,
                )
            } catch (t: Throwable) {
                postMessage(
                    L10n.get(
                        app,
                        R.string.msg_cache_failed,
                        t.message ?: L10n.get(app, R.string.error_unknown),
                    ),
                )
                null
            }
            if (result == null) {
                postMessage(L10n.get(app, R.string.msg_cache_busy))
            } else {
                refreshManualFromLocal()
                refreshHome()
                postMessage(
                    L10n.get(
                        app,
                        R.string.msg_cache_finished,
                        result.complete,
                        result.partial,
                        result.failed,
                    ),
                )
            }
        }
    }

    fun deleteSelected() {
        val selected = selectedEntries()
        val deletable = selected.filter { it.deletable && it.cached }
        if (deletable.isEmpty()) {
            postMessage(L10n.get(app, R.string.msg_no_deletable_cache))
            return
        }
        runExclusive(L10n.get(app, R.string.msg_deleting_cache)) {
            val removed = try {
                ManualWallpaper.deleteCached(app, deletable)
            } catch (t: Throwable) {
                postMessage(
                    L10n.get(
                        app,
                        R.string.msg_delete_failed,
                        t.message ?: L10n.get(app, R.string.error_unknown),
                    ),
                )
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
            postMessage(L10n.get(app, R.string.msg_deleted_cache, removed))
        }
    }

    fun applySelected(target: Int, intervalMinutes: Int) {
        val selected = selectedEntries()
        if (selected.isEmpty()) {
            postMessage(L10n.get(app, R.string.msg_select_wallpaper_first))
            return
        }
        runExclusive(L10n.get(app, R.string.msg_applying_wallpaper)) {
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
                    L10n.get(
                        app,
                        R.string.msg_random_rotation_enabled,
                        Config.targetLabel(app, target),
                        L10n.minutesText(app, intervalMinutes),
                    )
                } else {
                    L10n.get(
                        app,
                        R.string.msg_manual_applied,
                        Config.targetLabel(app, target),
                        first.dateText(),
                    )
                }
                postMessage(message)
            } catch (t: Throwable) {
                Log.e("AppController", "apply selected failed", t)
                refreshHome()
                postMessage(
                    L10n.get(
                        app,
                        R.string.msg_apply_failed_auto_kept,
                        t.message ?: L10n.get(app, R.string.error_unknown),
                    ),
                )
            }
        }
    }

    private fun maybeCatchUpOnStart() {
        if (Config.get(app).manualMode()) return
        val state = State.load(app.filesDir)
        if (Updater.today(app) == state.appliedDate
            && Config.get(app).regionOrChina() == state.region) return
        runExclusive(L10n.get(app, R.string.msg_catching_up)) {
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
            !any -> L10n.get(app, R.string.msg_no_manual_selection)
            success == 0 -> L10n.get(
                app,
                R.string.msg_apply_failed,
                lastError ?: L10n.get(app, R.string.error_unknown),
            )
            failed > 0 -> L10n.get(
                app,
                R.string.msg_partial_apply_failed,
                lastError ?: L10n.get(app, R.string.error_unknown),
            )
            else -> L10n.get(app, R.string.msg_manual_reapplied)
        }
    }

    private fun selectedEntries(): List<ManualEntry> {
        val selected = _ui.value.manual.selectedDates
        return _ui.value.manual.entries.filter { it.startdate in selected }
    }

    private fun runExclusive(label: String, block: suspend () -> Unit) {
        if (_ui.value.busy != null || _ui.value.updating) {
            postMessage(L10n.get(app, R.string.msg_processing))
            return
        }
        if (!opMutex.tryLock()) {
            postMessage(L10n.get(app, R.string.msg_processing))
            return
        }
        _ui.update { it.copy(busy = label) }
        scope.launch {
            try {
                block()
            } catch (t: Throwable) {
                Log.e("AppController", "operation failed: $label", t)
                postMessage(
                    L10n.get(
                        app,
                        R.string.msg_operation_failed,
                        t.message ?: L10n.get(app, R.string.error_unknown),
                    ),
                )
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
        var title = L10n.get(app, R.string.app_title)
        var copyright = state.copyright
        var startdate = state.startdate
        val current = _ui.value.manual.entries.firstOrNull {
            it.startdate == state.startdate && it.startdate.isNotEmpty()
        }
        if (current != null) {
            startdate = current.startdate
            title = L10n.wallpaperTitle(app, current)
            val localCopyright = current.copyrightFor(cfg.regionOrChina())
            if (localCopyright.isNotBlank()) copyright = localCopyright
        }
        val nextAt = cfg.nextAlarmMillis()
        val nextText = if (nextAt > 0L) {
            SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(nextAt))
        } else {
            "--:--"
        }
        val storedResult = cfg.lastResult().ifBlank { state.lastResult }
        val resultText = when {
            storedResult.isBlank() -> L10n.get(app, R.string.state_no_record)
            L10n.matchesLanguage(app, storedResult) -> storedResult
            else -> L10n.get(app, R.string.state_result_other_language)
        }
        _ui.update {
            it.copy(
                home = HomeUi(
                    startdate = startdate,
                    title = title,
                    copyright = copyright,
                    appliedDate = state.appliedDate,
                    lastResult = resultText,
                    nextAlarmText = nextText,
                    qualityLabel = Config.humanMode(app, cfg.mode()),
                    qualityMode = cfg.mode(),
                    autoCache = cfg.autoCacheEnabled(),
                    dailyTarget = Config.targetLabel(app, cfg.dailyTarget()),
                    dailyTargetValue = cfg.dailyTarget(),
                    cachedCount = sizes.size,
                    manualMode = cfg.manualMode(),
                    manualCount = ManualStore.totalCount(app),
                    todayUpdated = Updater.today(app) == state.appliedDate
                        && cfg.regionOrChina() == state.region,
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
                    dailyTarget = Config.targetLabel(app, cfg.dailyTarget()),
                    dailyTargetValue = cfg.dailyTarget(),
                    manualInterval = cfg.manualInterval(),
                    predictiveBack = cfg.predictiveBackEnabled(),
                    region = cfg.region(),
                    theme = ThemeStore.themeOptions(app),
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
                merged.add(meta[date] ?: ManualEntry(date, "", "", ManualEntry.PLACEHOLDER_TITLE, ""))
            }
        }
        // Remote entries only carry the current market's title. Fill the other
        // region's saved title/copyright (and any missing identity fields) from
        // the cache metadata so switching regions does not lose the old title.
        for (entry in merged) {
            val saved = meta[entry.startdate] ?: continue
            if (entry.title.isBlank()) entry.title = saved.title
            if (entry.titleEn.isBlank()) entry.titleEn = saved.titleEn
            if (entry.copyright.isBlank()) entry.copyright = saved.copyright
            if (entry.copyrightEn.isBlank()) entry.copyrightEn = saved.copyrightEn
            if (entry.marketDate.isBlank()) entry.marketDate = saved.marketDate
            if (entry.host.isBlank()) entry.host = saved.host
            if (entry.urlbase.isBlank()) entry.urlbase = saved.urlbase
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

    fun onRegionChanged() {
        val region = Config.get(app).region()
        _ui.update {
            it.copy(
                message = null,
                settings = it.settings.copy(region = region),
                manual = it.manual.copy(error = null),
            )
        }
        Alarms.scheduleAll(app)
        AutoCacheJobService.scheduleIfNeeded(app)
        DailyCacheJobService.onRegionChanged(app)
        refreshHomeOnly()
        val cfg = Config.get(app)
        if (cfg.manualMode()) {
            loadHistory(force = true)
        } else {
            updateNow()
            loadHistory(force = true)
        }
    }
}

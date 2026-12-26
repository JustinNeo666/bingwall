package com.bingwall

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Small app-level localization helper.
 *
 * The app supports English (British) and Simplified Chinese. The selected
 * country/region directly decides the locale; until the first region prompt is
 * answered, the legacy language preference (or the system language) is used
 * only to render that prompt.
 */
object L10n {

    private val localeCache = ConcurrentHashMap<String, Context>()

    @Volatile
    private var appContext: Context? = null

    @JvmStatic
    fun init(context: Context) {
        appContext = context.applicationContext
    }

    private fun baseContext(): Context {
        return appContext ?: error("L10n.init() has not been called")
    }

    fun systemLocale(): Locale {
        val locales = Resources.getSystem().configuration.locales
        return if (locales.size() > 0) locales[0] else Locale.getDefault()
    }

    fun effectiveLocale(context: Context): Locale {
        val config = Config.get(context)
        return when (config.region()) {
            Config.REGION_CN -> Locale.SIMPLIFIED_CHINESE
            Config.REGION_GB -> Locale.UK
            else -> when (config.language()) {
                Config.LANGUAGE_ZH -> Locale.SIMPLIFIED_CHINESE
                Config.LANGUAGE_EN -> Locale.UK
                else -> if (systemLocale().language == "zh") {
                    Locale.SIMPLIFIED_CHINESE
                } else {
                    Locale.UK
                }
            }
        }
    }

    /** Base-context wrapper for MainActivity. */
    fun wrap(context: Context): Context {
        val locale = effectiveLocale(context)
        val configuration = Configuration(context.resources.configuration)
        val current = configuration.locales[0]
        if (current.language == locale.language && current.country == locale.country) {
            return context
        }
        configuration.setLocale(locale)
        return context.createConfigurationContext(configuration)
    }

    private fun stringContext(context: Context): Context {
        val locale = effectiveLocale(context)
        val key = locale.toLanguageTag()
        val base = context.applicationContext ?: context
        return localeCache.getOrPut(key) {
            val configuration = Configuration(base.resources.configuration)
            configuration.setLocale(locale)
            base.createConfigurationContext(configuration)
        }
    }

    @JvmStatic
    fun get(context: Context, @StringRes id: Int, vararg args: Any): String {
        return stringContext(context).getString(id, *args)
    }

    @JvmStatic
    fun get(@StringRes id: Int, vararg args: Any): String {
        return stringContext(baseContext()).getString(id, *args)
    }

    @JvmStatic
    fun quantity(context: Context, @PluralsRes id: Int, quantity: Int, vararg args: Any): String {
        return stringContext(context).resources.getQuantityString(id, quantity, *args)
    }

    fun minutesText(context: Context, minutes: Int): String {
        val m = minutes.coerceIn(1, 1440)
        return when {
            m % 1440 == 0 -> quantity(context, R.plurals.duration_days, m / 1440, m / 1440)
            m % 60 == 0 -> quantity(context, R.plurals.duration_hours, m / 60, m / 60)
            else -> quantity(context, R.plurals.duration_minutes, m, m)
        }
    }

    /** True when a stored status line was written in the currently active language. */
    fun matchesLanguage(context: Context, text: String): Boolean {
        val expectsChinese = effectiveLocale(context).language == "zh"
        val hasHan = text.any { it.code in 0x4E00..0x9FFF }
        return expectsChinese == hasHan
    }

    fun wallpaperTitle(context: Context, entry: ManualEntry): String {
        val region = Config.get(context).region()
        val title = entry.titleFor(region)
        return when {
            title.isNullOrEmpty() -> get(context, R.string.cached_wallpaper_placeholder)
            title == ManualEntry.PLACEHOLDER_TITLE -> get(context, R.string.cached_wallpaper_placeholder)
            else -> title
        }
    }
}

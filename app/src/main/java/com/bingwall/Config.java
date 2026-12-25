package com.bingwall;

import android.content.Context;
import android.content.SharedPreferences;

/** User-tunable settings (stored in the app's private SharedPreferences). */
public final class Config {

    public static final String PREFS_NAME = "bingwall_config";

    public static final String MODE_SCREEN = "screen";          // crop to the phone screen (default)
    public static final String MODE_ORIGINAL = "original";      // untouched 3840x2160 UHD
    public static final String MODE_PORTRAIT = "portrait1080";  // Bing's own 1080x1920 portrait crop

    public static final String KEY_MODE = "mode";
    public static final String KEY_MKT = "mkt";
    public static final String KEY_NEXT_ALARM = "next_alarm";
    public static final String KEY_LAST_RESULT = "last_result";

    /** Wallpaper targets. The values intentionally match WallpaperManager FLAG_* bits. */
    public static final int TARGET_HOME = 1;
    public static final int TARGET_LOCK = 2;
    public static final int TARGET_BOTH = 3;

    private final SharedPreferences prefs;

    private Config(SharedPreferences prefs) {
        this.prefs = prefs;
    }

    public static Config get(Context context) {
        return new Config(context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE));
    }

    public static String targetLabel(Context context, int target) {
        if (target == TARGET_HOME) {
            return L10n.get(context, R.string.target_home);
        }
        if (target == TARGET_LOCK) {
            return L10n.get(context, R.string.target_lock);
        }
        return L10n.get(context, R.string.target_both);
    }

    public String mode() {
        String m = prefs.getString(KEY_MODE, MODE_SCREEN);
        if (!MODE_SCREEN.equals(m) && !MODE_ORIGINAL.equals(m) && !MODE_PORTRAIT.equals(m)) {
            return MODE_SCREEN;
        }
        return m;
    }

    public void setMode(String mode) {
        if (MODE_SCREEN.equals(mode) || MODE_ORIGINAL.equals(mode) || MODE_PORTRAIT.equals(mode)) {
            prefs.edit().putString(KEY_MODE, mode).apply();
        }
    }

    public String mkt() {
        String m = prefs.getString(KEY_MKT, "zh-CN");
        return (m == null || m.length() == 0) ? "zh-CN" : m;
    }

    public void setMkt(String mkt) {
        if (mkt != null && mkt.length() > 0) {
            prefs.edit().putString(KEY_MKT, mkt).apply();
        }
    }

    public long nextAlarmMillis() {
        return prefs.getLong(KEY_NEXT_ALARM, 0L);
    }

    public void setNextAlarmMillis(long at) {
        prefs.edit().putLong(KEY_NEXT_ALARM, at).apply();
    }

    public String lastResult() {
        return prefs.getString(KEY_LAST_RESULT, "");
    }

    public void setLastResult(String result) {
        prefs.edit().putString(KEY_LAST_RESULT, result == null ? "" : result).apply();
    }

    // ---------------------------------------------------------------- daily target

    public static final String KEY_DAILY_TARGET = "daily_target";

    /** Where the automatic daily wallpaper is applied; default keeps the old home+lock behavior. */
    public int dailyTarget() {
        int t = prefs.getInt(KEY_DAILY_TARGET, TARGET_BOTH);
        if (t != TARGET_HOME && t != TARGET_LOCK && t != TARGET_BOTH) {
            return TARGET_BOTH;
        }
        return t;
    }

    public void setDailyTarget(int target) {
        if (target == TARGET_HOME || target == TARGET_LOCK || target == TARGET_BOTH) {
            prefs.edit().putInt(KEY_DAILY_TARGET, target).apply();
        }
    }

    // ---------------------------------------------------------------- auto cache

    public static final String KEY_AUTO_CACHE = "auto_cache_enabled";
    public static final String KEY_AUTO_CACHE_VERSION = "auto_cache_version";
    public static final String KEY_PREDICTIVE_BACK = "predictive_back_enabled";
    public static final String KEY_PERMISSION_PROMPT_DISMISSED = "permission_prompt_dismissed";
    public static final String KEY_LANGUAGE = "app_language";
    public static final String LANGUAGE_SYSTEM = "system";
    public static final String LANGUAGE_ZH = "zh-CN";
    public static final String LANGUAGE_EN = "en-GB";

    /** Automatically pre-cache the current Bing history after an app upgrade. */
    public boolean autoCacheEnabled() {
        return prefs.getBoolean(KEY_AUTO_CACHE, true);
    }

    public void setAutoCacheEnabled(boolean on) {
        prefs.edit().putBoolean(KEY_AUTO_CACHE, on).apply();
    }

    /** Version code whose automatic cache pass was already attempted. */
    public int autoCacheVersion() {
        return prefs.getInt(KEY_AUTO_CACHE_VERSION, 0);
    }

    public void setAutoCacheVersion(int versionCode) {
        prefs.edit().putInt(KEY_AUTO_CACHE_VERSION, versionCode).apply();
    }

    /** Whether in-app predictive back (content follows the gesture) is enabled. */
    public boolean predictiveBackEnabled() {
        return prefs.getBoolean(KEY_PREDICTIVE_BACK, true);
    }

    public void setPredictiveBackEnabled(boolean on) {
        prefs.edit().putBoolean(KEY_PREDICTIVE_BACK, on).apply();
    }

    /** User chose "don't ask again" for the background-permission dialog. */
    public boolean permissionPromptDismissed() {
        return prefs.getBoolean(KEY_PERMISSION_PROMPT_DISMISSED, false);
    }

    public void setPermissionPromptDismissed(boolean dismissed) {
        prefs.edit().putBoolean(KEY_PERMISSION_PROMPT_DISMISSED, dismissed).apply();
    }

    /** In-app language preference: system, Simplified Chinese, or British English. */
    public String language() {
        String value = prefs.getString(KEY_LANGUAGE, LANGUAGE_SYSTEM);
        if (!LANGUAGE_SYSTEM.equals(value) && !LANGUAGE_ZH.equals(value) && !LANGUAGE_EN.equals(value)) {
            return LANGUAGE_SYSTEM;
        }
        return value;
    }

    public void setLanguage(String language) {
        String value = language == null ? LANGUAGE_SYSTEM : language;
        if (LANGUAGE_SYSTEM.equals(value) || LANGUAGE_ZH.equals(value) || LANGUAGE_EN.equals(value)) {
            prefs.edit().putString(KEY_LANGUAGE, value).apply();
        }
    }

    // ---------------------------------------------------------------- manual mode

    public static final String KEY_MANUAL = "manual_mode";
    public static final String KEY_MANUAL_INTERVAL = "manual_interval";
    /** Legacy shared-channels keys; after 1.2.4 they are the home-screen channel. */
    public static final String KEY_MANUAL_LAST = "manual_last";
    public static final String KEY_MANUAL_LAST_AT = "manual_last_at";
    public static final String KEY_MANUAL_LOCK_LAST = "manual_lock_last";
    public static final String KEY_MANUAL_LOCK_LAST_AT = "manual_lock_last_at";
    public static final String KEY_MANUAL_PAIR = "manual_pair";
    public static final String KEY_MANUAL_LOCK_MIGRATED = "manual_lock_migrated";

    public boolean manualMode() {
        return prefs.getBoolean(KEY_MANUAL, false);
    }

    public void setManualMode(boolean on) {
        prefs.edit().putBoolean(KEY_MANUAL, on).apply();
    }

    public int manualInterval() {
        int m = prefs.getInt(KEY_MANUAL_INTERVAL, 60);
        if (m < 1) {
            m = 1;
        }
        if (m > 1440) {
            m = 1440;
        }
        return m;
    }

    public void setManualInterval(int minutes) {
        int m = Math.max(1, Math.min(1440, minutes));
        prefs.edit().putInt(KEY_MANUAL_INTERVAL, m).apply();
    }

    /** Home-channel compatibility accessor. */
    public String manualLast() {
        return manualLastFor(TARGET_HOME);
    }

    /** Home-channel compatibility accessor. */
    public long manualLastAt() {
        return manualLastAtFor(TARGET_HOME);
    }

    /** Home-channel compatibility accessor. */
    public void setManualLastAt(long millis) {
        setManualLastAtFor(TARGET_HOME, millis);
    }

    /** Home-channel compatibility accessor. */
    public void setManualLast(String date) {
        setManualLastFor(TARGET_HOME, date);
    }

    public String manualLastFor(int target) {
        String key = target == TARGET_LOCK ? KEY_MANUAL_LOCK_LAST : KEY_MANUAL_LAST;
        return prefs.getString(key, "");
    }

    public void setManualLastFor(int target, String date) {
        String v = date == null ? "" : date;
        SharedPreferences.Editor e = prefs.edit();
        if (target == TARGET_LOCK) {
            e.putString(KEY_MANUAL_LOCK_LAST, v);
        } else if (target == TARGET_BOTH) {
            e.putString(KEY_MANUAL_LAST, v);
            e.putString(KEY_MANUAL_LOCK_LAST, v);
        } else {
            e.putString(KEY_MANUAL_LAST, v);
        }
        e.apply();
    }

    public long manualLastAtFor(int target) {
        String key = target == TARGET_LOCK ? KEY_MANUAL_LOCK_LAST_AT : KEY_MANUAL_LAST_AT;
        return prefs.getLong(key, 0L);
    }

    public void setManualLastAtFor(int target, long millis) {
        SharedPreferences.Editor e = prefs.edit();
        if (target == TARGET_LOCK) {
            e.putLong(KEY_MANUAL_LOCK_LAST_AT, millis);
        } else if (target == TARGET_BOTH) {
            e.putLong(KEY_MANUAL_LAST_AT, millis);
            e.putLong(KEY_MANUAL_LOCK_LAST_AT, millis);
        } else {
            e.putLong(KEY_MANUAL_LAST_AT, millis);
        }
        e.apply();
    }

    /** True while home and lock share one selected set and one synchronized rotation. */
    public boolean manualPair() {
        return prefs.getBoolean(KEY_MANUAL_PAIR, false);
    }

    public void setManualPair(boolean pair) {
        prefs.edit().putBoolean(KEY_MANUAL_PAIR, pair).apply();
    }

    public boolean manualLockMigrated() {
        return prefs.getBoolean(KEY_MANUAL_LOCK_MIGRATED, false);
    }

    public void setManualLockMigrated(boolean migrated) {
        prefs.edit().putBoolean(KEY_MANUAL_LOCK_MIGRATED, migrated).apply();
    }

    public static String humanMode(Context context, String mode) {
        if (MODE_ORIGINAL.equals(mode)) {
            return L10n.get(context, R.string.mode_original_detail);
        }
        if (MODE_PORTRAIT.equals(mode)) {
            return L10n.get(context, R.string.mode_portrait_detail);
        }
        return L10n.get(context, R.string.mode_screen_detail);
    }
}

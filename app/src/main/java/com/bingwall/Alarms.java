package com.bingwall;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import java.util.Calendar;
import java.util.TimeZone;

/**
 * Alarm plumbing.
 *
 * Overnight reliability is the core problem: a normal exact alarm
 * (setExactAndAllowWhileIdle) may be deferred while the phone sits in Doze on a
 * nightstand. So the daily refresh is armed with
 * {@link AlarmManager#setAlarmClock}: "alarm clock" alarms are the strongest
 * wake-up a non-system app can request and are allowed to fire in Doze instead
 * of being deferred. Two backup wake-ups (00:15 / 01:00) add extra safety.
 *
 * ALL alarms this app creates (daily refresh, night backups, retries,
 * catch-ups, timed test alarms) use setAlarmClock() - the highest alarm level
 * available to a normal app. setExactAndAllowWhileIdle() is kept only as a
 * last-resort fallback if the platform rejects setAlarmClock().
 *
 * Retries never give up: if a refresh fails, the next attempt is scheduled
 * again as another alarm-clock alarm. The back-off grows to 30 minutes but the
 * chain keeps running until the wallpaper is successfully applied.
 *
 * The app targets API 30, therefore no SCHEDULE_EXACT_ALARM permission is
 * needed on Android 12+ for exact/alarm-clock alarms.
 */
public final class Alarms {

    public static final int RC_DAILY = 1001;
    public static final int RC_RETRY = 1002;
    public static final int RC_CATCHUP = 1003;
    public static final int RC_TIMED = 1004;
    public static final int RC_BACKUP1 = 1006;
    public static final int RC_BACKUP2 = 1007;
    public static final int RC_MANUAL = 1008;
    public static final int RC_MANUAL_LOCK = 1009;

    /** Extra carried by the manual-rotation alarm: target channel (home/lock/both). */
    public static final String EXTRA_MANUAL_TARGET = "target";

    /** Alarm action used by the manual-mode wallpaper rotation. */
    public static final String ACTION_MANUAL_ROTATE = "com.bingwall.action.MANUAL_ROTATE";

    /** Seconds after midnight before the first attempt (Bing switches AT 00:00). */
    private static final int MIDNIGHT_DELAY_SECONDS = 3;

    /** Redundant wake-ups shortly after midnight (cancelled on success). */
    private static final int BACKUP1_DELAY_SECONDS = 15 * 60;
    private static final int BACKUP2_DELAY_SECONDS = 60 * 60;

    /**
     * Retry back-off in minutes. It grows to 30 minutes and STAYS there: the
     * chain is never stopped, it keeps trying until the image is applied.
     */
    private static final int[] RETRY_MINUTES =
            {1, 2, 3, 5, 8, 10, 10, 10, 10, 10, 10, 15, 15, 20, 20, 20, 30, 30, 30, 30};

    private static final int PI_FLAGS =
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;

    private Alarms() {
    }

    /** Next midnight in the selected market (+ a few seconds); always in the future. */
    public static long nextMidnightMillis(String region) {
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone(Config.timeZoneForRegion(region)));
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, MIDNIGHT_DELAY_SECONDS);
        c.set(Calendar.MILLISECOND, 0);
        long today = c.getTimeInMillis();
        if (today > System.currentTimeMillis()) {
            return today;
        }
        c.add(Calendar.DAY_OF_YEAR, 1);
        return c.getTimeInMillis();
    }

    /** (Re)schedule the daily 00:00:03 refresh as an alarm-clock alarm. */
    public static void scheduleDaily(Context context) {
        AlarmManager am = getAlarmManager(context);
        if (am == null) {
            return;
        }
        Intent intent = new Intent(context, AlarmReceiver.class).setAction(Updater.ACTION_ALARM);
        PendingIntent pi = PendingIntent.getBroadcast(context, RC_DAILY, intent, PI_FLAGS);
        long at = nextMidnightMillis(Config.get(context).regionOrChina());
        try {
            setAlarmClock(context, am, at, pi, "daily");
            Config.get(context).setNextAlarmMillis(at);
        } catch (Throwable t) {
            Log.e("Alarms", "scheduleDaily failed", t);
        }
    }

    /**
     * Two redundant wake-ups shortly after midnight, in case the primary
     * 00:00:03 alarm is missed/deferred. Cancelled as soon as a refresh
     * succeeds, so they cost nothing on a normal night.
     */
    public static void scheduleNightBackups(Context context) {
        AlarmManager am = getAlarmManager(context);
        if (am == null) {
            return;
        }
        long base = nextMidnightMillis(Config.get(context).regionOrChina());
        scheduleBackup(context, am, RC_BACKUP1, base + BACKUP1_DELAY_SECONDS * 1000L, "backup+15m");
        scheduleBackup(context, am, RC_BACKUP2, base + BACKUP2_DELAY_SECONDS * 1000L, "backup+1h");
    }

    private static void scheduleBackup(Context context, AlarmManager am, int rc, long at, String tag) {
        Intent intent = new Intent(context, AlarmReceiver.class)
                .setAction(Updater.ACTION_ALARM)
                .putExtra("backup", true);
        PendingIntent pi = PendingIntent.getBroadcast(context, rc, intent, PI_FLAGS);
        try {
            setAlarmClock(context, am, at, pi, tag);
        } catch (Throwable t) {
            Log.w("Alarms", tag + " scheduling failed: " + t);
        }
    }

    public static void cancelNightBackups(Context context) {
        cancel(context, RC_BACKUP1, Updater.ACTION_ALARM);
        cancel(context, RC_BACKUP2, Updater.ACTION_ALARM);
    }

    /**
     * Retry after a failed attempt. NEVER stops: the back-off grows to 30 min
     * and keeps rescheduling until the update succeeds. Night retries use
     * alarm-clock alarms so Doze cannot defer them.
     */
    public static void scheduleRetry(Context context, int retryCount) {
        AlarmManager am = getAlarmManager(context);
        if (am == null) {
            return;
        }
        int idx = Math.max(0, Math.min(retryCount - 1, RETRY_MINUTES.length - 1));
        long delayMs = RETRY_MINUTES[idx] * 60L * 1000L;
        Intent intent = new Intent(context, AlarmReceiver.class)
                .setAction(Updater.ACTION_RETRY)
                .putExtra("retry", retryCount);
        PendingIntent pi = PendingIntent.getBroadcast(context, RC_RETRY, intent, PI_FLAGS);
        long at = System.currentTimeMillis() + delayMs;
        try {
            // Highest level: an alarm-clock alarm, so Doze cannot defer it.
            setAlarmClock(context, am, at, pi, "retry#" + retryCount
                    + " (+" + (delayMs / 60000) + "m)");
        } catch (Throwable t) {
            Log.e("Alarms", "scheduleRetry failed", t);
        }
    }

    /** One-shot catch-up after boot / time change / manual request. */
    public static void scheduleCatchUp(Context context, long delayMs) {
        AlarmManager am = getAlarmManager(context);
        if (am == null) {
            return;
        }
        Intent intent = new Intent(context, AlarmReceiver.class)
                .setAction(Updater.ACTION_CATCHUP)
                .putExtra("force", false);
        PendingIntent pi = PendingIntent.getBroadcast(context, RC_CATCHUP, intent, PI_FLAGS);
        long at = System.currentTimeMillis() + Math.max(1000L, delayMs);
        try {
            setAlarmClock(context, am, at, pi, "catch-up");
        } catch (Throwable t) {
            Log.e("Alarms", "scheduleCatchUp failed", t);
        }
    }

    /** Test helper: force a wallpaper refresh after delayMs. */
    public static void scheduleTimedUpdate(Context context, long delayMs) {
        AlarmManager am = getAlarmManager(context);
        if (am == null) {
            return;
        }
        Intent intent = new Intent(context, AlarmReceiver.class)
                .setAction(Updater.ACTION_CATCHUP)
                .putExtra("force", true);
        PendingIntent pi = PendingIntent.getBroadcast(context, RC_TIMED, intent, PI_FLAGS);
        long at = System.currentTimeMillis() + Math.max(1000L, delayMs);
        try {
            setAlarmClock(context, am, at, pi, "timed-update");
        } catch (Throwable t) {
            Log.e("Alarms", "scheduleTimedUpdate failed", t);
        }
    }

    public static void cancelTimedUpdate(Context context) {
        cancel(context, RC_TIMED, Updater.ACTION_CATCHUP);
    }

    public static void cancelRetry(Context context) {
        cancel(context, RC_RETRY, Updater.ACTION_RETRY);
    }

    /**
     * (Re)arm whatever chain the current mode needs:
     *  - automatic mode: daily alarm + night backups;
     *  - manual mode: cancel auto alarms, arm the random-rotation alarm when
     *    several wallpapers are selected.
     */
    public static void scheduleAll(Context context) {
        Config cfg = Config.get(context);
        if (cfg.manualMode()) {
            cancel(context, RC_DAILY, Updater.ACTION_ALARM);
            cancelNightBackups(context);
            cancelRetry(context);
            cancel(context, RC_CATCHUP, Updater.ACTION_CATCHUP);
            scheduleManualRotation(context);
        } else {
            cancelManualRotation(context);
            scheduleDaily(context);
            scheduleNightBackups(context);
        }
    }

    /**
     * Highest-level alarms for the manual-mode random wallpaper rotation.
     *
     * Independent home/lock rotations use two distinct alarm-clock alarms
     * (RC_MANUAL and RC_MANUAL_LOCK) so one channel can never cancel or shift
     * the other. While both screens share one selection ("pair"), a single
     * synchronized alarm applies the same wallpaper to both.
     */
    public static void scheduleManualRotation(Context context) {
        ManualStore.migrateLegacy(context);
        Config cfg = Config.get(context);
        AlarmManager am = getAlarmManager(context);
        if (am == null) {
            return;
        }
        if (!cfg.manualMode()) {
            cancelManualRotation(context);
            cfg.setNextAlarmMillis(0);
            return;
        }
        long intervalMs = cfg.manualInterval() * 60_000L;
        long now = System.currentTimeMillis();
        long earliest = Long.MAX_VALUE;

        if (cfg.manualPair()) {
            cancel(context, RC_MANUAL_LOCK, ACTION_MANUAL_ROTATE);
            if (ManualStore.count(context) >= 2) {
                long at = scheduleManualTarget(context, am, Config.TARGET_BOTH,
                        RC_MANUAL, intervalMs, now);
                if (at > 0) {
                    earliest = at;
                }
            } else {
                cancel(context, RC_MANUAL, ACTION_MANUAL_ROTATE);
            }
        } else {
            if (ManualStore.count(context) >= 2) {
                long at = scheduleManualTarget(context, am, Config.TARGET_HOME,
                        RC_MANUAL, intervalMs, now);
                if (at > 0) {
                    earliest = at;
                }
            } else {
                cancel(context, RC_MANUAL, ACTION_MANUAL_ROTATE);
            }
            if (ManualStore.countLock(context) >= 2) {
                long at = scheduleManualTarget(context, am, Config.TARGET_LOCK,
                        RC_MANUAL_LOCK, intervalMs, now);
                if (at > 0 && at < earliest) {
                    earliest = at;
                }
            } else {
                cancel(context, RC_MANUAL_LOCK, ACTION_MANUAL_ROTATE);
            }
        }
        cfg.setNextAlarmMillis(earliest == Long.MAX_VALUE ? 0 : earliest);
    }

    /** Schedule one manual-rotation alarm and return its trigger time (0 on failure). */
    private static long scheduleManualTarget(Context context, AlarmManager am, int target,
                                             int requestCode, long intervalMs, long now) {
        Config cfg = Config.get(context);
        long last = cfg.manualLastAtFor(target);
        if (last <= 0) {
            last = now;
            cfg.setManualLastAtFor(target, last);
        }
        // Always derive the next slot from the last rotation, NOT from "now":
        // the JobScheduler / daemon call scheduleAll() periodically and would
        // otherwise push the rotation alarm further and further away.
        long at = last + intervalMs;
        if (at <= now + 30_000L) {
            at = now + 30_000L;
        }
        Intent intent = new Intent(context, AlarmReceiver.class)
                .setAction(ACTION_MANUAL_ROTATE)
                .putExtra(EXTRA_MANUAL_TARGET, target);
        PendingIntent pi = PendingIntent.getBroadcast(context, requestCode, intent, PI_FLAGS);
        String tag = target == Config.TARGET_LOCK ? "manual-rotate-lock" : "manual-rotate";
        try {
            setAlarmClock(context, am, at, pi, tag);
            return at;
        } catch (Throwable t) {
            Log.e("Alarms", tag + " scheduling failed", t);
            return 0;
        }
    }

    /**
     * A failed manual rotation should not wait a full interval (up to 24 h).
     * Keep the same request codes so normal scheduleAll/cancel still owns them,
     * but retry the failed channel after a short delay.
     */
    public static void scheduleManualRotationRetry(Context context, int target) {
        Config cfg = Config.get(context);
        if (!cfg.manualMode()) {
            return;
        }
        AlarmManager am = getAlarmManager(context);
        if (am == null) {
            return;
        }
        long at = System.currentTimeMillis() + 5 * 60_000L;
        int requestCode = target == Config.TARGET_LOCK ? RC_MANUAL_LOCK : RC_MANUAL;
        Intent intent = new Intent(context, AlarmReceiver.class)
                .setAction(ACTION_MANUAL_ROTATE)
                .putExtra(EXTRA_MANUAL_TARGET, target);
        PendingIntent pi = PendingIntent.getBroadcast(context, requestCode, intent, PI_FLAGS);
        try {
            setAlarmClock(context, am, at, pi,
                    target == Config.TARGET_LOCK ? "manual-retry-lock" : "manual-retry");
            cfg.setNextAlarmMillis(at);
            Log.w("Alarms", "manual rotation failed, retry in 5 min target="
                    + Config.targetLabel(context, target));
        } catch (Throwable t) {
            Log.e("Alarms", "manual retry scheduling failed", t);
        }
    }

    /** Cancel both manual rotation channels. */
    public static void cancelManualRotation(Context context) {
        cancel(context, RC_MANUAL, ACTION_MANUAL_ROTATE);
        cancel(context, RC_MANUAL_LOCK, ACTION_MANUAL_ROTATE);
    }

    /** Cancel only the alarm(s) belonging to one target channel. */
    public static void cancelManualRotationTarget(Context context, int target) {
        if (target == Config.TARGET_HOME || target == Config.TARGET_BOTH) {
            cancel(context, RC_MANUAL, ACTION_MANUAL_ROTATE);
        }
        if (target == Config.TARGET_LOCK || target == Config.TARGET_BOTH) {
            cancel(context, RC_MANUAL_LOCK, ACTION_MANUAL_ROTATE);
        }
    }

    private static AlarmManager getAlarmManager(Context context) {
        return (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
    }

    /**
     * Strongest available wake-up: setAlarmClock() alarms fire in Doze instead
     * of being deferred. Falls back to setExactAndAllowWhileIdle() when the
     * platform/OEM rejects it.
     */
    private static void setAlarmClock(Context context, AlarmManager am, long at,
                                      PendingIntent pi, String tag) {
        try {
            Intent show = new Intent(context, MainActivity.class);
            PendingIntent showPi = PendingIntent.getActivity(context, 950, show, PI_FLAGS);
            am.setAlarmClock(new AlarmManager.AlarmClockInfo(at, showPi), pi);
            Log.i("Alarms", tag + " alarm-clock scheduled at " + new java.util.Date(at));
            return;
        } catch (Throwable t) {
            Log.w("Alarms", tag + " setAlarmClock failed (" + t + "), falling back to exact");
        }
        setExact(am, at, pi);
    }

    private static void cancel(Context context, int requestCode, String action) {
        try {
            AlarmManager am = getAlarmManager(context);
            if (am == null) {
                return;
            }
            Intent intent = new Intent(context, AlarmReceiver.class).setAction(action);
            PendingIntent pi = PendingIntent.getBroadcast(context, requestCode, intent,
                    PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
            if (pi != null) {
                am.cancel(pi);
                pi.cancel();
            }
        } catch (Throwable ignored) {
        }
    }

    private static void setExact(AlarmManager am, long at, PendingIntent pi) {
        try {
            if (Build.VERSION.SDK_INT >= 23) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
            } else {
                am.setExact(AlarmManager.RTC_WAKEUP, at, pi);
            }
        } catch (SecurityException e) {
            // Extremely unlikely for targetSdk 30, but never let the alarm die.
            Log.w("Alarms", "exact alarm denied (" + e.getMessage() + "), falling back to inexact");
            if (Build.VERSION.SDK_INT >= 23) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
            } else {
                am.set(AlarmManager.RTC_WAKEUP, at, pi);
            }
        }
    }
}

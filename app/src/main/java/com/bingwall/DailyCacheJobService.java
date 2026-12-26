package com.bingwall;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Daily best-effort cache of today's Bing image for the selected market.
 *
 * While the app is in the foreground an attempt may be repeated until the
 * three qualities are complete. Once the app is in the background, only three
 * attempts per market day are allowed (five minutes apart). The job never
 * retries indefinitely in the background.
 */
public class DailyCacheJobService extends JobService {

    public static final String ACTION_CACHE_UPDATED = "com.bingwall.action.CACHE_UPDATED";
    private static final int JOB_ID_A = 2003;
    private static final int JOB_ID_B = 2004;
    private static final long RETRY_MS = 5 * 60 * 1000L;
    private static final long DEADLINE_MS = 6 * 60 * 1000L;
    private static final int MAX_BACKGROUND_ATTEMPTS = 3;
    private static final long FOREGROUND_CATCHUP_THRESHOLD_MS = 6 * 60 * 1000L;
    private static final AtomicBoolean RUNNING = new AtomicBoolean(false);
    private static volatile int runningJobId = JOB_ID_A;

    private static JobScheduler scheduler(Context context) {
        return (JobScheduler) context.getSystemService(Context.JOB_SCHEDULER_SERVICE);
    }

    private static String dayKey(String region) {
        return Config.todayForRegion(region) + "|" + region;
    }

    private static boolean isPending(JobScheduler js) {
        return js.getPendingJob(JOB_ID_A) != null || js.getPendingJob(JOB_ID_B) != null;
    }

    public static void scheduleDailyIfNeeded(Context context) {
        try {
            Config cfg = Config.get(context);
            if (!cfg.autoCacheEnabled() || !cfg.hasRegion()) {
                cancel(context);
                return;
            }
            JobScheduler js = scheduler(context);
            if (js == null || isPending(js) || RUNNING.get()) {
                return;
            }
            String region = cfg.regionOrChina();
            String key = dayKey(region);
            if (key.equals(cfg.dailyCacheDone())) {
                scheduleNextMidnight(context);
            } else {
                scheduleAt(context, 0L);
            }
        } catch (Throwable t) {
            Log.w("DailyCache", "scheduleIfNeeded failed: " + t);
        }
    }

    public static void onAppForeground(Context context) {
        try {
            Config cfg = Config.get(context);
            if (!cfg.autoCacheEnabled() || !cfg.hasRegion() || RUNNING.get()) {
                return;
            }
            String region = cfg.regionOrChina();
            if (dayKey(region).equals(cfg.dailyCacheDone())) {
                return;
            }
            JobScheduler js = scheduler(context);
            if (js == null) {
                return;
            }
            long now = System.currentTimeMillis();
            long next = cfg.dailyCacheNextAt();
            boolean pending = isPending(js);
            if (!pending || next > now + FOREGROUND_CATCHUP_THRESHOLD_MS) {
                scheduleAt(context, 0L);
            }
        } catch (Throwable t) {
            Log.w("DailyCache", "foreground catch-up failed: " + t);
        }
    }

    public static void onRegionChanged(Context context) {
        try {
            Config cfg = Config.get(context);
            cfg.resetDailyCacheState();
            if (cfg.autoCacheEnabled() && cfg.hasRegion()) {
                scheduleAt(context, 0L);
            } else {
                cancel(context);
            }
        } catch (Throwable t) {
            Log.w("DailyCache", "region change scheduling failed: " + t);
        }
    }

    public static void onAutoCacheSettingChanged(Context context) {
        try {
            Config cfg = Config.get(context);
            if (!cfg.autoCacheEnabled() || !cfg.hasRegion()) {
                cancel(context);
                return;
            }
            String region = cfg.regionOrChina();
            if (dayKey(region).equals(cfg.dailyCacheDone())) {
                scheduleNextMidnight(context);
            } else {
                scheduleAt(context, 0L);
            }
        } catch (Throwable t) {
            Log.w("DailyCache", "setting change failed: " + t);
        }
    }

    public static void scheduleNextMidnight(Context context) {
        try {
            Config cfg = Config.get(context);
            if (!cfg.autoCacheEnabled() || !cfg.hasRegion()) {
                cancel(context);
                return;
            }
            long next = Alarms.nextMidnightMillis(cfg.regionOrChina());
            scheduleAt(context, Math.max(0L, next - System.currentTimeMillis()));
        } catch (Throwable t) {
            Log.w("DailyCache", "next midnight scheduling failed: " + t);
        }
    }

    private static void scheduleAt(Context context, long delayMs) {
        Config cfg = Config.get(context);
        if (!cfg.autoCacheEnabled() || !cfg.hasRegion()) {
            cancel(context);
            return;
        }
        JobScheduler js = scheduler(context);
        if (js == null) {
            return;
        }
        long now = System.currentTimeMillis();
        long delay = Math.max(0L, delayMs);
        int jobId;
        if (RUNNING.get()) {
            // Never call schedule() with the ID of the running job: that would
            // stop the current attempt. Alternate the two fixed IDs instead.
            jobId = runningJobId == JOB_ID_A ? JOB_ID_B : JOB_ID_A;
        } else if (js.getPendingJob(JOB_ID_A) != null) {
            jobId = JOB_ID_A;
        } else if (js.getPendingJob(JOB_ID_B) != null) {
            jobId = JOB_ID_B;
        } else {
            jobId = JOB_ID_A;
        }
        JobInfo job = new JobInfo.Builder(jobId,
                new ComponentName(context, DailyCacheJobService.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPersisted(true)
                .setMinimumLatency(delay)
                .build();
        int result = js.schedule(job);
        cfg.setDailyCacheNextAt(now + delay);
        Log.i("DailyCache", "scheduled job=" + jobId + " in " + delay + "ms result=" + result);
    }

    public static void cancel(Context context) {
        try {
            JobScheduler js = scheduler(context);
            if (js != null) {
                js.cancel(JOB_ID_A);
                js.cancel(JOB_ID_B);
            }
            Config.get(context).setDailyCacheNextAt(0L);
        } catch (Throwable ignored) {
        }
    }

    @Override
    public boolean onStartJob(final JobParameters params) {
        final Context app = getApplicationContext() != null ? getApplicationContext() : this;
        Log.init(app);
        Config cfg = Config.get(app);
        if (!cfg.autoCacheEnabled() || !cfg.hasRegion()) {
            jobFinished(params, false);
            return false;
        }
        if (!RUNNING.compareAndSet(false, true)) {
            jobFinished(params, false);
            return false;
        }
        runningJobId = params.getJobId();
        final String region = cfg.regionOrChina();
        final String key = dayKey(region);
        if (key.equals(cfg.dailyCacheDone())) {
            scheduleNextMidnight(app);
            jobFinished(params, false);
            RUNNING.set(false);
            return false;
        }
        if (!key.equals(cfg.dailyCacheDay())) {
            cfg.setDailyCacheDay(key);
            cfg.setDailyCacheBackgroundAttempts(0);
        }
        if (!AppForeground.isAppInForeground()
                && cfg.dailyCacheBackgroundAttempts() >= MAX_BACKGROUND_ATTEMPTS) {
            scheduleNextMidnight(app);
            jobFinished(params, false);
            RUNNING.set(false);
            return false;
        }
        Log.i("DailyCache", "attempt start region=" + region + " day=" + key
                + " foreground=" + AppForeground.isAppInForeground());
        new Thread(new Runnable() {
            @Override
            public void run() {
                boolean success = false;
                try {
                    ManualWallpaper.CacheResult r = ManualWallpaper.cacheDailyForRegion(
                            app, region, System.currentTimeMillis() + DEADLINE_MS);
                    success = r != null
                            && r.requested > 0
                            && r.complete > 0
                            && r.partial == 0
                            && r.failed == 0;
                    Log.i("DailyCache", "attempt done complete=" + success + " result="
                            + (r == null ? "null" : ("requested=" + r.requested
                            + " complete=" + r.complete + " partial=" + r.partial
                            + " failed=" + r.failed)));
                } catch (Throwable t) {
                    Log.w("DailyCache", "attempt failed: " + t);
                } finally {
                    try {
                        Config latest = Config.get(app);
                        boolean sameRegion = region.equals(latest.regionOrChina());
                        if (success && sameRegion && latest.autoCacheEnabled()) {
                            latest.setDailyCacheDone(key);
                            notifyCacheUpdated(app);
                            scheduleNextMidnight(app);
                        } else if (sameRegion) {
                            handleFailure(app);
                        }
                    } catch (Throwable t) {
                        Log.w("DailyCache", "retry scheduling failed: " + t);
                    }
                    jobFinished(params, false);
                    RUNNING.set(false);
                }
            }
        }, "bingwall-daily-cache").start();
        return true;
    }

    private static void notifyCacheUpdated(Context context) {
        try {
            if (AppForeground.isAppInForeground()) {
                Intent intent = new Intent(ACTION_CACHE_UPDATED);
                intent.setPackage(context.getPackageName());
                context.sendBroadcast(intent);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void handleFailure(Context app) {
        Config cfg = Config.get(app);
        if (!cfg.autoCacheEnabled() || !cfg.hasRegion()) {
            return;
        }
        if (AppForeground.isAppInForeground()) {
            Log.i("DailyCache", "foreground retry scheduled");
            scheduleAt(app, RETRY_MS);
            return;
        }
        int attempts = cfg.dailyCacheBackgroundAttempts() + 1;
        cfg.setDailyCacheBackgroundAttempts(attempts);
        Log.i("DailyCache", "background attempt " + attempts + "/" + MAX_BACKGROUND_ATTEMPTS);
        if (attempts < MAX_BACKGROUND_ATTEMPTS) {
            scheduleAt(app, RETRY_MS);
        } else {
            scheduleNextMidnight(app);
        }
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        // Attempts are scheduled explicitly; don't let JobScheduler run a
        // duplicate chain after it stops this one.
        return false;
    }
}

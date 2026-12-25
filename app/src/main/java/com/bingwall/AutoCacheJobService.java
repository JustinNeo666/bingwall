package com.bingwall;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageInfo;

/**
 * One-shot, network-backed pre-cache pass after the app is installed/upgraded.
 *
 * It fills all three quality variants for Bing's currently downloadable history.
 * The pass is independent of daily/manual wallpaper mode; the user can turn the
 * automatic pass off in Settings. Manual caching never depends on this flag.
 */
public class AutoCacheJobService extends JobService {

    private static final int JOB_ID = 2002;
    private static final long DEADLINE_MS = 8 * 60 * 1000L;

    /** Schedule only when enabled, not yet attempted for this version, and not pending. */
    public static void scheduleIfNeeded(Context context) {
        try {
            Config cfg = Config.get(context);
            if (!cfg.autoCacheEnabled()) {
                return;
            }
            int version = currentVersionCode(context);
            if (version <= 0 || cfg.autoCacheVersion() >= version) {
                return;
            }
            JobScheduler js = (JobScheduler) context.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            if (js == null || js.getPendingJob(JOB_ID) != null) {
                return;
            }
            JobInfo job = new JobInfo.Builder(JOB_ID,
                    new ComponentName(context, AutoCacheJobService.class))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPersisted(true)
                    .setOverrideDeadline(15 * 60 * 1000L)
                    .build();
            int result = js.schedule(job);
            Log.i("AutoCacheJob", "scheduled for versionCode=" + version + " result=" + result);
        } catch (Throwable t) {
            Log.w("AutoCacheJob", "schedule failed: " + t);
        }
    }

    public static void cancel(Context context) {
        try {
            JobScheduler js = (JobScheduler) context.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            if (js != null) {
                js.cancel(JOB_ID);
            }
        } catch (Throwable ignored) {
        }
    }

    private static int currentVersionCode(Context context) {
        try {
            PackageInfo pi = context.getPackageManager()
                    .getPackageInfo(context.getPackageName(), 0);
            return pi.versionCode;
        } catch (Throwable t) {
            return 0;
        }
    }

    @Override
    public boolean onStartJob(final JobParameters params) {
        final Context app = getApplicationContext() != null ? getApplicationContext() : this;
        Log.init(app);
        if (!Config.get(app).autoCacheEnabled()) {
            Log.i("AutoCacheJob", "automatic cache disabled, skip");
            jobFinished(params, false);
            return false;
        }
        Log.i("AutoCacheJob", "job start");
        new Thread(new Runnable() {
            @Override
            public void run() {
                boolean retry = false;
                try {
                    ManualWallpaper.CacheResult r = ManualWallpaper
                            .cacheBingHistoryAllQualities(app,
                                    System.currentTimeMillis() + DEADLINE_MS);
                    Log.i("AutoCacheJob", "done requested=" + r.requested
                            + " complete=" + r.complete + " partial=" + r.partial
                            + " failed=" + r.failed + " skipped=" + r.skipped);
                    Config cfg = Config.get(app);
                    if (!cfg.autoCacheEnabled()) {
                        Log.i("AutoCacheJob", "disabled during run, not marked done");
                    } else if (r.anySuccess()) {
                        cfg.setAutoCacheVersion(currentVersionCode(app));
                    } else {
                        retry = true;
                    }
                } catch (Throwable t) {
                    Log.e("AutoCacheJob", "cache pass failed", t);
                    retry = true;
                } finally {
                    try {
                        jobFinished(params, retry);
                    } catch (Throwable ignored) {
                    }
                }
            }
        }, "bingwall-autocache").start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        // Retry only while the user still wants automatic caching.
        return Config.get(this).autoCacheEnabled();
    }
}

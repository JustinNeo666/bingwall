package com.bingwall;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;

/**
 * Root-free backup trigger (JobScheduler, no root required).
 *
 * The primary trigger is still the exact 00:00:03 alarm. On a non-rooted phone
 * there is no shell daemon to re-trigger a missed update, so this periodic job
 * (every ~30 min, persisted across reboots) checks whether today's wallpaper has
 * been applied and retries when needed. The job is also scheduled from
 * BootReceiver / MainActivity / Updater so it repairs itself.
 */
public class CatchUpJobService extends JobService {

    private static final int JOB_ID = 2001;
    private static final long PERIOD_MS = 30 * 60 * 1000L;
    private static final long FLEX_MS = 10 * 60 * 1000L;

    /** Idempotent: makes sure the periodic catch-up job exists. */
    public static void schedule(Context context) {
        try {
            JobScheduler js = (JobScheduler) context.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            if (js == null) {
                return;
            }
            if (js.getPendingJob(JOB_ID) != null) {
                return;
            }
            JobInfo job = new JobInfo.Builder(JOB_ID,
                    new ComponentName(context, CatchUpJobService.class))
                    .setPeriodic(PERIOD_MS, FLEX_MS)
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPersisted(true)
                    .build();
            int result = js.schedule(job);
            Log.i("CatchUpJob", "periodic job scheduled (result=" + result + ")");
        } catch (Throwable t) {
            Log.w("CatchUpJob", "schedule failed: " + t);
        }
    }

    @Override
    public boolean onStartJob(final JobParameters params) {
        final Context app = getApplicationContext() != null ? getApplicationContext() : this;
        Log.init(app);
        Log.i("CatchUpJob", "job start");
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    if (Config.get(app).manualMode()) {
                        Log.i("CatchUpJob", "manual mode: restore rotation alarm, skip auto update");
                        Alarms.scheduleAll(app);
                        return;
                    }
                    // Cheap check first: avoid waking the network on every job run
                    // when today's wallpaper is already in place.
                    State st = State.load(app.getFilesDir());
                    if (Updater.today(app).equals(st.appliedDate)
                            && Config.get(app).regionOrChina().equals(st.region)) {
                        Log.i("CatchUpJob", "today's wallpaper already applied, skip");
                        Alarms.scheduleAll(app);
                    } else {
                        Updater.run(app, "job", false, 45_000L);
                    }
                } catch (Throwable t) {
                    Log.e("CatchUpJob", "job update crashed", t);
                } finally {
                    try {
                        jobFinished(params, false);
                    } catch (Throwable ignored) {
                    }
                }
            }
        }, "bingwall-job").start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        // true = retry later (e.g. network went away mid-run)
        return true;
    }
}

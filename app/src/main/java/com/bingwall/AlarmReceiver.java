package com.bingwall;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.PowerManager;

/**
 * Receives the exact/alarm-clock alarms:
 *   - ALARM   : every day at 00:00:03 (primary trigger, wakes the device)
 *   - RETRY   : back-off retry after a failed attempt
 *   - CATCHUP : after boot / time change / manual request
 */
public class AlarmReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(final Context context, Intent intent) {
        final String action = intent != null ? intent.getAction() : null;
        final boolean force = intent != null && intent.getBooleanExtra("force", false);
        Log.init(context);

        boolean idle = false;
        boolean interactive = true;
        try {
            PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
            if (pm != null) {
                idle = Build.VERSION.SDK_INT >= 23 && pm.isDeviceIdleMode();
                interactive = pm.isInteractive();
            }
        } catch (Throwable ignored) {
        }
        Log.i("AlarmReceiver", "onReceive action=" + action + " force=" + force
                + " idle=" + idle + " interactive=" + interactive);

        if (Alarms.ACTION_MANUAL_ROTATE.equals(action)) {
            final Context app0 = context.getApplicationContext() != null
                    ? context.getApplicationContext() : context;
            final int target = intent != null
                    ? intent.getIntExtra(Alarms.EXTRA_MANUAL_TARGET, Config.TARGET_BOTH)
                    : Config.TARGET_BOTH;
            final PendingResult pendingRotate = goAsync();
            new Thread(new Runnable() {
                @Override
                public void run() {
                    PowerManager.WakeLock wakeLock = null;
                    try {
                        PowerManager pm = (PowerManager) app0.getSystemService(Context.POWER_SERVICE);
                        if (pm != null) {
                            wakeLock = pm.newWakeLock(
                                    PowerManager.PARTIAL_WAKE_LOCK, "BingWall:manualRotate");
                            wakeLock.setReferenceCounted(false);
                            wakeLock.acquire(120_000L);
                        }
                        ManualWallpaper.rotate(app0, target);
                    } catch (Throwable t) {
                        Log.e("AlarmReceiver", "manual rotate crashed", t);
                    } finally {
                        if (wakeLock != null && wakeLock.isHeld()) {
                            try {
                                wakeLock.release();
                            } catch (Throwable ignored) {
                            }
                        }
                        try {
                            pendingRotate.finish();
                        } catch (Throwable ignored) {
                        }
                    }
                }
            }, "bingwall-rotate").start();
            return;
        }

        final Context app = context.getApplicationContext() != null
                ? context.getApplicationContext() : context;
        final PendingResult pending = goAsync();
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    Updater.run(app, "alarm:" + action, force, 45_000L);
                } catch (Throwable t) {
                    Log.e("AlarmReceiver", "update crashed", t);
                } finally {
                    try {
                        pending.finish();
                    } catch (Throwable ignored) {
                    }
                }
            }
        }, "bingwall-alarm");
        t.start();
    }
}

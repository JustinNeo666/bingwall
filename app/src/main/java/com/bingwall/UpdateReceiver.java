package com.bingwall;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Alternative to the ContentProvider trigger, for ROMs where `content call`
 * fails but explicit broadcasts work:
 *
 *   am broadcast -a com.bingwall.action.UPDATE -n com.bingwall/.UpdateReceiver
 *   am broadcast -a com.bingwall.action.SCHEDULE -n com.bingwall/.UpdateReceiver
 *   am broadcast -a com.bingwall.action.CONFIG -n com.bingwall/.UpdateReceiver --es mode original
 */
public class UpdateReceiver extends BroadcastReceiver {

    public static final String ACTION_SCHEDULE = "com.bingwall.action.SCHEDULE";
    public static final String ACTION_CONFIG = "com.bingwall.action.CONFIG";

    @Override
    public void onReceive(final Context context, Intent intent) {
        final String action = intent != null ? intent.getAction() : null;
        Log.init(context);
        Log.i("UpdateReceiver", "onReceive action=" + action);
        if (ACTION_SCHEDULE.equals(action)) {
            // Restore the FULL alarm chain for the current mode + JobScheduler.
            Alarms.scheduleAll(context);
            CatchUpJobService.schedule(context);
            return;
        }
        if (ACTION_CONFIG.equals(action)) {
            Config cfg = Config.get(context);
            if (intent.hasExtra("mode")) {
                cfg.setMode(intent.getStringExtra("mode"));
            }
            if (intent.hasExtra("mkt")) {
                cfg.setMkt(intent.getStringExtra("mkt"));
            }
            Log.i("UpdateReceiver", "config mode=" + cfg.mode() + " mkt=" + cfg.mkt());
            return;
        }
        if (!Updater.ACTION_UPDATE.equals(action)) {
            Log.w("UpdateReceiver", "ignore unexpected action: " + action);
            return;
        }
        final Context app = context.getApplicationContext() != null
                ? context.getApplicationContext() : context;
        final PendingResult pending = goAsync();
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    Updater.run(app, "broadcast:" + action, false, 45_000L);
                } catch (Throwable t) {
                    Log.e("UpdateReceiver", "update crashed", t);
                } finally {
                    try {
                        pending.finish();
                    } catch (Throwable ignored) {
                    }
                }
            }
        }, "bingwall-broadcast");
        t.start();
    }
}

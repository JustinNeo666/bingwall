package com.bingwall;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Schedules the daily 00:00 alarm and the catch-up path.
 * Handles: BOOT_COMPLETED, MY_PACKAGE_REPLACED, QUICKBOOT_POWERON.
 */
public class BootReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent != null ? intent.getAction() : null;
        Log.init(context);
        Log.i("BootReceiver", "onReceive action=" + action);

        Alarms.scheduleAll(context);
        CatchUpJobService.schedule(context);
        if (Config.get(context).hasRegion()) {
            AutoCacheJobService.scheduleIfNeeded(context);
        }
        DailyCacheJobService.scheduleDailyIfNeeded(context);

        State st = State.load(context.getFilesDir());
        if (!Config.get(context).manualMode()
                && (!Updater.today(context).equals(st.appliedDate)
                || !Config.get(context).regionOrChina().equals(st.region))) {
            // Device was off / alarm lost: refresh shortly after boot. Going
            // through an exact alarm also puts us on the temporary allowlist.
            Log.i("BootReceiver", "not applied today yet (was " + st.appliedDate
                    + "), scheduling catch-up");
            Alarms.scheduleCatchUp(context, 20 * 1000L);
        }
    }
}

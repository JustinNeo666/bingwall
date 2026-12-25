package com.bingwall;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Wall clock / timezone changes invalidate the next-midnight computation, so
 * recompute and also catch up when the image for "today" is missing.
 */
public class TimeChangeReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent != null ? intent.getAction() : null;
        Log.init(context);
        Log.i("TimeChangeReceiver", "onReceive action=" + action);
        Alarms.scheduleAll(context);
        CatchUpJobService.schedule(context);
        State st = State.load(context.getFilesDir());
        if (!Config.get(context).manualMode() && !Updater.today().equals(st.appliedDate)) {
            Alarms.scheduleCatchUp(context, 30 * 1000L);
        }
    }
}

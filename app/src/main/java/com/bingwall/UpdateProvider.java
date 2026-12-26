package com.bingwall;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;

/**
 * Root-shell entry point that works even where `am start-service` / broadcasts
 * are blocked by OEM power managers (ColorOS, MIUI, HyperOS...):
 *
 *   content call --user 0 --uri content://com.bingwall.provider --method update
 *   content call --user 0 --uri content://com.bingwall.provider --method status
 *   content call --user 0 --uri content://com.bingwall.provider --method schedule
 *   content call --user 0 --uri content://com.bingwall.provider --method mode --arg original
 *   content call --user 0 --uri content://com.bingwall.provider --method mode --arg screen
 *   content call --user 0 --uri content://com.bingwall.provider --method mode --arg portrait1080
 *
 * The Magisk daemon uses "update" as a backup trigger; "status" lets it (and
 * the CLI) know whether today's wallpaper is already in place.
 */
public class UpdateProvider extends ContentProvider {

    public static final String AUTHORITY = "com.bingwall.provider";

    @Override
    public boolean onCreate() {
        Context context = getContext();
        if (context != null) {
            ManualStore.migrateLocalDates(context);
        }
        Log.init(context);
        return true;
    }

    @Override
    public Bundle call(String method, String arg, Bundle extras) {
        Bundle out = new Bundle();
        Context ctx = getContext();
        if (ctx == null) {
            out.putBoolean("ok", false);
            out.putString("error", "no context");
            return out;
        }
        Log.init(ctx);
        Log.i("UpdateProvider", "call method=" + method + " arg=" + arg);
        try {
            if ("update".equals(method) || "apply".equals(method)) {
                boolean force = "force".equals(arg) || (extras != null && extras.getBoolean("force", false));
                Updater.Outcome o = Updater.run(ctx, "provider", force, 240_000L);
                out.putBoolean("ok", o.ok);
                out.putInt("code", o.code);
                out.putString("message", o.message);
                State st = State.load(ctx.getFilesDir());
                out.putString("appliedDate", st.appliedDate);
                out.putString("sha256", st.sha256);
                out.putInt("width", st.width);
                out.putInt("height", st.height);
                out.putString("lastError", st.lastError);
            } else if ("status".equals(method)) {
                State st = State.load(ctx.getFilesDir());
                Config cfg = Config.get(ctx);
                out.putBoolean("ok", true);
                out.putString("appliedDate", st.appliedDate);
                out.putString("startdate", st.startdate);
                out.putString("sha256", st.sha256);
                out.putInt("width", st.width);
                out.putInt("height", st.height);
                out.putLong("bytes", st.bytes);
                out.putString("lastError", st.lastError);
                out.putString("lastResult", st.lastResult);
                out.putString("mode", cfg.mode());
                out.putLong("nextAlarm", cfg.nextAlarmMillis());
                out.putString("nextAlarmText", formatTime(cfg.nextAlarmMillis()));
                out.putString("appliedAtText", formatTime(st.appliedAt));
                out.putInt("retryCount", st.retryCount);
                out.putString("today", Updater.today(ctx));
                out.putString("version", versionName(ctx));
                out.putInt("manual", cfg.manualMode() ? 1 : 0);
                out.putInt("manualCount", ManualStore.count(ctx));
                out.putInt("manualTotalCount", ManualStore.totalCount(ctx));
                out.putInt("manualHomeCount", ManualStore.count(ctx));
                out.putInt("manualLockCount", ManualStore.countLock(ctx));
                out.putInt("manualPair", cfg.manualPair() ? 1 : 0);
                out.putInt("dailyTarget", cfg.dailyTarget());
                out.putString("dailyTargetLabel", Config.targetLabel(ctx, cfg.dailyTarget()));
                out.putInt("manualInterval", cfg.manualInterval());
            } else if ("schedule".equals(method)) {
                // Restore the FULL alarm chain for the current mode (auto:
                // daily + backups; manual: random rotation), plus JobScheduler.
                Alarms.scheduleAll(ctx);
                CatchUpJobService.schedule(ctx);
                out.putBoolean("ok", true);
                long nextAlarm = Config.get(ctx).nextAlarmMillis();
                out.putLong("nextAlarm", nextAlarm);
                out.putString("nextAlarmText", formatTime(nextAlarm));
                out.putString("message", "alarm chain scheduled");
            } else if ("mode".equals(method)) {
                String mode = arg;
                if (mode == null && extras != null) {
                    mode = extras.getString("mode");
                }
                Config cfg = Config.get(ctx);
                if (mode == null || mode.length() == 0) {
                    out.putBoolean("ok", false);
                    out.putString("error", "mode required: screen|original|portrait1080");
                } else {
                    cfg.setMode(mode);
                    out.putBoolean("ok", true);
                    out.putString("mode", cfg.mode());
                    out.putString("message", L10n.get(ctx, R.string.provider_mode_changed, cfg.mode()));
                }
            } else if ("tail".equals(method)) {
                int n = 40;
                if (extras != null) {
                    n = extras.getInt("n", 40);
                }
                out.putBoolean("ok", true);
                out.putString("logTail", LogTail.tail(ctx, n));
            } else {
                out.putBoolean("ok", false);
                out.putString("error", "unknown method: " + method);
            }
        } catch (Throwable t) {
            Log.e("UpdateProvider", "call " + method + " failed", t);
            out.putBoolean("ok", false);
            out.putString("error", t.getClass().getSimpleName() + ": " + t.getMessage());
        }
        return out;
    }

    private static String versionName(Context ctx) {
        try {
            return ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            return "?";
        }
    }

    private static String formatTime(long millis) {
        if (millis <= 0) {
            return "";
        }
        return new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US)
                .format(new java.util.Date(millis));
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs,
                        String sortOrder) {
        return null;
    }

    @Override
    public String getType(Uri uri) {
        return null;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        return 0;
    }
}

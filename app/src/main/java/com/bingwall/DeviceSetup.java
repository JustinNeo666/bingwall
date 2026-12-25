package com.bingwall;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;
import android.widget.Toast;

/**
 * Root-free setup helpers: the two things a non-rooted user MUST do are
 *  - allow the app to auto-start after boot (needed by most Chinese ROMs), and
 *  - set battery usage to "unrestricted" (no battery optimization / no Doze).
 *
 * Everything here is best effort: OEM settings screens differ, so we try a few
 * known intents and fall back to the app's details page.
 */
public final class DeviceSetup {

    private DeviceSetup() {
    }

    /** True if the app is exempt from battery optimization ("无限制"). */
    public static boolean batteryUnrestricted(Context context) {
        try {
            PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
            return pm != null && pm.isIgnoringBatteryOptimizations(context.getPackageName());
        } catch (Throwable t) {
            return false;
        }
    }

    /** Ask the system to show the "battery usage / unrestricted" dialog. */
    public static void requestBatteryUnrestricted(Activity activity) {
        if (batteryUnrestricted(activity)) {
            Toast.makeText(
                    activity,
                    L10n.get(activity, R.string.toast_battery_already_unrestricted),
                    Toast.LENGTH_SHORT
            ).show();
            return;
        }
        try {
            Intent i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:" + activity.getPackageName()));
            activity.startActivity(i);
            return;
        } catch (Throwable ignored) {
        }
        Toast.makeText(
                activity,
                L10n.get(activity, R.string.toast_battery_set_unrestricted),
                Toast.LENGTH_LONG
        ).show();
        openAppDetails(activity);
    }

    /** True for Xiaomi/Redmi/POCO (MIUI / HyperOS) where autostart matters most. */
    public static boolean isMiuiLike() {
        String m = Build.MANUFACTURER == null ? "" : Build.MANUFACTURER.toLowerCase();
        String b = Build.BRAND == null ? "" : Build.BRAND.toLowerCase();
        return m.contains("xiaomi") || b.contains("xiaomi")
                || m.contains("redmi") || b.contains("redmi")
                || m.contains("poco") || b.contains("poco");
    }

    /** Human readable OEM name for the guide text. */
    public static String oemName(Context context) {
        String m = Build.MANUFACTURER == null ? "" : Build.MANUFACTURER.trim();
        return m.length() == 0 ? L10n.get(context, R.string.device_this) : m;
    }

    /**
     * Try to open the OEM "autostart / startup manager" page; falls back to the
     * app details page (where most ROMs also expose autostart).
     */
    public static void openAutostartSettings(Activity activity) {
        String[][] candidates = {
                // MIUI / HyperOS
                {"com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"},
                // ColorOS / realme
                {"com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"},
                {"com.coloros.safecenter", "com.coloros.safecenter.startupapp.StartupAppListActivity"},
                {"com.oppo.safe", "com.oppo.safe.permission.startup.StartupAppListActivity"},
                // vivo
                {"com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"},
                {"com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager"},
                // Huawei / Honor
                {"com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"},
                {"com.huawei.systemmanager", "com.huawei.systemmanager.optimize.process.ProtectActivity"},
                // Meizu
                {"com.meizu.safe", "com.meizu.safe.permission.SmartBGActivity"},
        };
        for (String[] c : candidates) {
            try {
                Intent i = new Intent();
                i.setComponent(new ComponentName(c[0], c[1]));
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                activity.startActivity(i);
                return;
            } catch (Throwable ignored) {
                // component not available on this ROM -> next candidate
            }
        }
        Toast.makeText(
                activity,
                L10n.get(activity, R.string.toast_autostart_page_not_found),
                Toast.LENGTH_LONG
        ).show();
        openAppDetails(activity);
    }

    /** True when the system allows exact alarms (always true for targetSdk 30). */
    public static boolean exactAlarmAllowed(Context context) {
        try {
            if (Build.VERSION.SDK_INT >= 31) {
                android.app.AlarmManager am =
                        (android.app.AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
                return am == null || am.canScheduleExactAlarms();
            }
            return true;
        } catch (Throwable t) {
            return true;
        }
    }

    /** Open the system "alarms & reminders" page when exact alarms are denied. */
    public static void openExactAlarmSettings(Activity activity) {
        try {
            if (Build.VERSION.SDK_INT >= 31) {
                Intent i = new Intent("android.settings.REQUEST_SCHEDULE_EXACT_ALARM",
                        Uri.parse("package:" + activity.getPackageName()));
                activity.startActivity(i);
                return;
            }
        } catch (Throwable ignored) {
        }
        openAppDetails(activity);
    }

    /** Open this app's system details page (battery/autostart are usually reachable there). */
    public static void openAppDetails(Activity activity) {
        try {
            Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + activity.getPackageName()));
            activity.startActivity(i);
        } catch (Throwable ignored) {
            try {
                activity.startActivity(new Intent(Settings.ACTION_SETTINGS));
            } catch (Throwable ignored2) {
            }
        }
    }
}

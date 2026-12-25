package com.bingwall

import android.app.AppOpsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.annotation.StringRes

enum class AutoStartState(@StringRes val labelRes: Int) {
    ALLOWED(R.string.autostart_state_allowed),
    DENIED(R.string.autostart_state_denied),
    UNKNOWN(R.string.autostart_state_unknown),
    NOT_REQUIRED(R.string.autostart_state_not_required),
}

data class AutoStartResult(
    val state: AutoStartState,
    val detail: String,
)

data class BackgroundPermissions(
    val autoStart: AutoStartResult,
    val batteryUnlimited: Boolean,
) {
    val allGranted: Boolean
        get() = (autoStart.state == AutoStartState.ALLOWED ||
            autoStart.state == AutoStartState.NOT_REQUIRED) && batteryUnlimited
}

object BackgroundPermissionChecker {
    private const val TAG = "BingWallPermission"

    private val OEM_AUTOSTART_COMPONENTS = listOf(
        ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"),
        ComponentName("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"),
        ComponentName("com.coloros.safecenter", "com.coloros.safecenter.startupapp.StartupAppListActivity"),
        ComponentName("com.oppo.safe", "com.oppo.safe.permission.startup.StartupAppListActivity"),
        ComponentName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"),
        ComponentName("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager"),
        ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"),
        ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.optimize.process.ProtectActivity"),
        ComponentName("com.meizu.safe", "com.meizu.safe.permission.SmartBGActivity"),
    )

    fun read(context: Context): BackgroundPermissions {
        return BackgroundPermissions(
            autoStart = readAutoStart(context),
            batteryUnlimited = isBatteryUnlimited(context),
        )
    }

    fun isBatteryUnlimited(context: Context): Boolean {
        return try {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            pm?.isIgnoringBatteryOptimizations(context.packageName) == true
        } catch (_: Throwable) {
            false
        }
    }

    fun readAutoStart(context: Context): AutoStartResult {
        val manufacturer = Build.MANUFACTURER.orEmpty().lowercase()
        val brand = Build.BRAND.orEmpty().lowercase()
        val xiaomiLike = manufacturer.contains("xiaomi") ||
            brand.contains("xiaomi") ||
            brand.contains("redmi") ||
            brand.contains("poco")

        // No reachable vendor autostart page means there is nothing the user can
        // turn on. Treat it like a near-AOSP system: only battery matters.
        if (findVendorAutostartIntent(context) == null) {
            return AutoStartResult(
                AutoStartState.NOT_REQUIRED,
                L10n.get(context, R.string.autostart_detail_not_required),
            )
        }

        if (!xiaomiLike) {
            return AutoStartResult(
                AutoStartState.UNKNOWN,
                L10n.get(context, R.string.autostart_detail_oem_unknown),
            )
        }

        val ops = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
            ?: return AutoStartResult(
                AutoStartState.UNKNOWN,
                L10n.get(context, R.string.autostart_detail_no_appops),
            )

        val uid = context.applicationInfo.uid
        val pkg = context.packageName
        val details = mutableListOf<String>()
        val knownModes = mutableListOf<Int>()

        // HyperOS/MIUI vendor AppOps used for autostart.
        for (op in intArrayOf(10008, 10053)) {
            val mode = checkOpInt(ops, op, uid, pkg)
            details += "op$op=${modeLabel(mode)}"
            if (mode != null) knownModes += mode
        }

        // Some builds expose the vendor op by name instead of numeric id.
        for (name in listOf("android:auto_start", "AUTO_START", "auto_start")) {
            val mode = checkOpString(ops, name, uid, pkg)
            if (mode != null) {
                details += "$name=${modeLabel(mode)}"
                knownModes += mode
            }
        }

        val miuiResult = checkMiuiAutoStart(context)
        if (miuiResult != null) {
            details += "MIUI.isAutoStartAllowed=$miuiResult"
        }

        val detail = details.joinToString(", ").ifBlank {
            L10n.get(context, R.string.autostart_detail_no_hyperos)
        }

        if (miuiResult == true) {
            return AutoStartResult(AutoStartState.ALLOWED, detail)
        }
        if (miuiResult == false) {
            return AutoStartResult(AutoStartState.DENIED, detail)
        }
        if (knownModes.any { it == AppOpsManager.MODE_IGNORED || it == AppOpsManager.MODE_ERRORED }) {
            return AutoStartResult(AutoStartState.DENIED, detail)
        }
        if (knownModes.isNotEmpty() && knownModes.all { it == AppOpsManager.MODE_ALLOWED }) {
            return AutoStartResult(AutoStartState.ALLOWED, detail)
        }
        return AutoStartResult(AutoStartState.UNKNOWN, detail)
    }

    fun openAutoStartSettings(context: Context): Boolean {
        val entry = findVendorAutostartIntent(context)
        if (entry != null) {
            return try {
                context.startActivity(entry.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                true
            } catch (_: Throwable) {
                false
            }
        }
        // Fall back to the app details page, but report that no dedicated page was found.
        return try {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                    .setData(Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            false
        } catch (_: Throwable) {
            false
        }
    }

    /** First reachable vendor autostart page; null means this system has none. */
    private fun findVendorAutostartIntent(context: Context): Intent? {
        for (component in OEM_AUTOSTART_COMPONENTS) {
            val intent = Intent().setComponent(component)
            if (intent.resolveActivity(context.packageManager) != null) {
                return intent
            }
        }
        val generic = Intent("miui.intent.action.OP_AUTO_START")
            .addCategory(Intent.CATEGORY_DEFAULT)
        if (generic.resolveActivity(context.packageManager) != null) {
            return generic
        }
        return null
    }

    fun openBatterySettings(context: Context): Boolean {
        val direct = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
            .setData(Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(direct)
            true
        } catch (_: Throwable) {
            try {
                context.startActivity(
                    Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
                true
            } catch (_: Throwable) {
                false
            }
        }
    }

    private fun checkOpInt(ops: AppOpsManager, op: Int, uid: Int, pkg: String): Int? {
        return try {
            val method = AppOpsManager::class.java.getMethod(
                "checkOpNoThrow",
                Int::class.javaPrimitiveType,
                Int::class.javaPrimitiveType,
                String::class.java,
            )
            method.invoke(ops, op, uid, pkg) as? Int
        } catch (_: Throwable) {
            null
        }
    }

    private fun checkOpString(ops: AppOpsManager, op: String, uid: Int, pkg: String): Int? {
        return try {
            ops.checkOpNoThrow(op, uid, pkg)
        } catch (_: Throwable) {
            null
        }
    }

    private fun checkMiuiAutoStart(context: Context): Boolean? {
        return try {
            val clazz = Class.forName("miui.app.AppOpsUtils")
            val method = clazz.getMethod(
                "isAutoStartAllowed",
                Context::class.java,
                String::class.java,
            )
            method.invoke(null, context, context.packageName) as? Boolean
        } catch (_: Throwable) {
            null
        }
    }

    private fun modeLabel(mode: Int?): String {
        return when (mode) {
            null -> "unreadable"
            AppOpsManager.MODE_ALLOWED -> "allowed"
            AppOpsManager.MODE_IGNORED -> "ignored"
            AppOpsManager.MODE_ERRORED -> "errored"
            AppOpsManager.MODE_DEFAULT -> "default"
            AppOpsManager.MODE_FOREGROUND -> "foreground"
            else -> "mode=$mode"
        }
    }
}

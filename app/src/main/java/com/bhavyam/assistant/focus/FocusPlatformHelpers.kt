package com.bhavyam.assistant.focus

import android.app.AppOpsManager
import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.app.usage.UsageStatsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Process
import android.provider.Settings
import java.time.LocalDate
import java.time.ZoneId

/**
 * Optional Device Admin receiver for uninstall-prevention protection in Strict Focus Mode.
 * Requires explicit owner activation in Android Settings; never self-enables.
 */
class FocusDeviceAdminReceiver : DeviceAdminReceiver() {
    override fun onDisableRequested(context: Context, intent: Intent): CharSequence {
        return "Disabling BHAVYAM Focus Guard removes uninstall prevention during Strict Mode. Emergency calls remain available."
    }

    companion object {
        fun componentName(context: Context): ComponentName =
            ComponentName(context, FocusDeviceAdminReceiver::class.java)

        fun isEnabled(context: Context): Boolean {
            val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager ?: return false
            return runCatching { dpm.isAdminActive(componentName(context)) }.getOrDefault(false)
        }

        fun requestActivationIntent(context: Context): Intent =
            Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, componentName(context))
                putExtra(
                    DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                    "Optional: prevents accidental uninstall of BHAVYAM while Strict Focus Mode is active. Calls and emergency apps are always allowed."
                )
            }
    }
}

/**
 * Wraps Android UsageStatsManager to report real screen-time minutes when PACKAGE_USAGE_STATS is granted.
 */
object FocusScreenTimeHelper {

    fun hasUsageAccess(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        val mode = appOps.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun openUsageAccessSettingsIntent(): Intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)

    fun queryTodayAppMinutes(context: Context): Map<String, Int> {
        if (!hasUsageAccess(context)) return emptyMap()
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return emptyMap()
        val zone = ZoneId.systemDefault()
        val startMs = LocalDate.now(zone).atStartOfDay(zone).toInstant().toEpochMilli()
        val endMs = System.currentTimeMillis()
        val stats = runCatching {
            usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, startMs, endMs)
        }.getOrNull().orEmpty()
        return stats
            .groupBy { it.packageName }
            .mapValues { (_, list) -> (list.sumOf { it.totalTimeInForeground } / 60_000L).toInt() }
            .filterValues { it > 0 }
            .toList()
            .sortedByDescending { it.second }
            .take(15)
            .toMap()
    }
}

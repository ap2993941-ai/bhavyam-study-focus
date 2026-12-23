package com.shortsguard

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent

/** Optional Device Admin for accidental uninstall prevention only (NO force-lock, NO wipe-data). */
class FocusDeviceAdmin : DeviceAdminReceiver() {
    override fun onDisableRequested(context: Context, intent: Intent): CharSequence =
        "Disabling removes accidental uninstall protection during Strict Focus."

    companion object {
        fun isEnabled(c: Context): Boolean {
            val dpm = c.getSystemService(DevicePolicyManager::class.java) ?: return false
            return runCatching { dpm.isAdminActive(ComponentName(c, FocusDeviceAdmin::class.java)) }.getOrDefault(false)
        }

        fun requestIntent(c: Context): Intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
            .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, ComponentName(c, FocusDeviceAdmin::class.java))
            .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Optional: prevents accidental uninstall during Strict Mode. Never locks your screen or wipes data.")
    }
}

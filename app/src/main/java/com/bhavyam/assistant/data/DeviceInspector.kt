package com.bhavyam.assistant.data

import android.Manifest
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.os.StatFs
import android.provider.Settings
import android.view.Display
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.bhavyam.assistant.control.BhavyamAccessibilityService
import com.bhavyam.assistant.guardian.AdvancedProtectionHelper
import java.util.Locale

data class PermissionSnapshot(
    val micGranted: Boolean,
    val accessibilityEnabled: Boolean,
    val batteryUnrestricted: Boolean,
    val notificationsGranted: Boolean,
    val overlayGranted: Boolean,
    val advancedProtectionEnabled: Boolean,
    val advancedProtectionSupported: Boolean
) {
    val allCoreGranted: Boolean
        get() = micGranted && notificationsGranted && batteryUnrestricted && overlayGranted &&
            (accessibilityEnabled || advancedProtectionEnabled)
}

data class DeviceTelemetry(
    val manufacturer: String,
    val model: String,
    val androidRelease: String,
    val sdkInt: Int,
    val totalRamMb: Long,
    val availRamMb: Long,
    val freeStorageGb: Double,
    val totalStorageGb: Double,
    val batteryPercent: Int,
    val isCharging: Boolean,
    val batteryTempC: Float,
    val refreshRateHz: Float,
    val cpuCores: Int,
    val needsOemAutostartHint: Boolean
)

object DeviceInspector {

    fun snapshotPermissions(context: Context): PermissionSnapshot {
        val mic = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        val notif = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED &&
                NotificationManagerCompat.from(context).areNotificationsEnabled()
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }

        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val batteryOk = pm?.isIgnoringBatteryOptimizations(context.packageName) ?: false

        val overlayOk = Settings.canDrawOverlays(context)
        val a11yOk = isAccessibilityEnabled(context)
        val aapm = AdvancedProtectionHelper.check(context)

        return PermissionSnapshot(
            micGranted = mic,
            accessibilityEnabled = a11yOk,
            batteryUnrestricted = batteryOk,
            notificationsGranted = notif,
            overlayGranted = overlayOk,
            advancedProtectionEnabled = aapm.isEnabled,
            advancedProtectionSupported = aapm.isSupported
        )
    }

    fun isAccessibilityEnabled(context: Context): Boolean {
        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        val expected = "${context.packageName}/${BhavyamAccessibilityService::class.java.canonicalName}"
        val shortExpected = "${context.packageName}/.control.BhavyamAccessibilityService"
        return enabledServices.split(':').any {
            it.equals(expected, ignoreCase = true) || it.equals(shortExpected, ignoreCase = true)
        }
    }

    fun readTelemetry(context: Context): DeviceTelemetry {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)

        val stat = runCatching { StatFs(Environment.getDataDirectory().path) }.getOrNull()
        val freeGb = (stat?.availableBytes ?: 0L) / (1024.0 * 1024.0 * 1024.0)
        val totalGb = (stat?.totalBytes ?: 0L) / (1024.0 * 1024.0 * 1024.0)

        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else -1
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        val tempTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0

        val dm = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
        val display = dm?.getDisplay(Display.DEFAULT_DISPLAY)
        val refreshRate = display?.refreshRate ?: 60f

        val oem = Build.MANUFACTURER.lowercase(Locale.ROOT)
        val needsOemHint = listOf("xiaomi", "redmi", "poco", "oppo", "vivo", "realme", "oneplus", "iqoo")
            .any { oem.contains(it) }

        return DeviceTelemetry(
            manufacturer = Build.MANUFACTURER,
            model = Build.MODEL,
            androidRelease = Build.VERSION.RELEASE ?: "?",
            sdkInt = Build.VERSION.SDK_INT,
            totalRamMb = memInfo.totalMem / (1024L * 1024L),
            availRamMb = memInfo.availMem / (1024L * 1024L),
            freeStorageGb = freeGb,
            totalStorageGb = totalGb,
            batteryPercent = pct,
            isCharging = charging,
            batteryTempC = tempTenths / 10f,
            refreshRateHz = refreshRate,
            cpuCores = Runtime.getRuntime().availableProcessors(),
            needsOemAutostartHint = needsOemHint
        )
    }

    fun isReducedMotionSystem(context: Context): Boolean = runCatching {
        val scale = Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        )
        scale == 0f
    }.getOrDefault(false)
}

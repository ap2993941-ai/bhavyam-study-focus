package com.shortsguard

import android.Manifest
import android.app.Activity
import android.app.AppOpsManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView

enum class FocusPermission(val title: String, val reason: String, val optional: Boolean) {
    NOTIFICATIONS("Notifications", "Study session poora hone ki jankari ke liye.", true),
    USAGE_STATS("Usage Access", "Aaj ka app-wise screen time aur AI smart limits ke liye.", true),
    ACCESSIBILITY("Accessibility (zaroori)", "Blocking isi se hoti hai. App screen aur browser address bar padhta hai, sirf blocks lagane ke liye. Screen data phone se bahar nahi jata.", false),
    OVERLAY("Display Over Other Apps", "Block screen aur focus reminders ke liye.", true),
    BATTERY("Battery / Background", "Blocker ko background mein band hone se bachane ke liye.", true)
}

object FocusPermissionManager {
    fun isGranted(c: Context, p: FocusPermission): Boolean = when (p) {
        FocusPermission.ACCESSIBILITY -> Settings.Secure.getString(
            c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ).orEmpty().contains("${c.packageName}/")
        FocusPermission.NOTIFICATIONS -> c.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
        FocusPermission.USAGE_STATS -> {
            val ops = c.getSystemService(AppOpsManager::class.java)
            val op = AppOpsManager.OPSTR_GET_USAGE_STATS
            val mode = if (Build.VERSION.SDK_INT >= 29) ops.unsafeCheckOpNoThrow(op, android.os.Process.myUid(), c.packageName)
            else @Suppress("DEPRECATION") ops.checkOpNoThrow(op, android.os.Process.myUid(), c.packageName)
            mode == AppOpsManager.MODE_ALLOWED
        }
        FocusPermission.OVERLAY -> Settings.canDrawOverlays(c)
        FocusPermission.BATTERY -> c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName)
    }

    fun settingsIntent(c: Context, p: FocusPermission): Intent {
        val uri = Uri.parse("package:${c.packageName}")
        return when (p) {
            FocusPermission.ACCESSIBILITY -> Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            FocusPermission.NOTIFICATIONS -> Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, c.packageName)
            FocusPermission.USAGE_STATS -> Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
            FocusPermission.OVERLAY -> Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, uri)
            FocusPermission.BATTERY -> Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, uri)
        }
    }
}

class PermissionWizardActivity : Activity() {
    private val skipped = mutableSetOf<FocusPermission>()

    override fun onResume() {
        super.onResume()
        refresh()
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, results: IntArray) {
        if (results.firstOrNull() != 0) skipped.add(FocusPermission.NOTIFICATIONS)
        refresh()
    }

    private fun refresh() {
        val step = FocusPermission.entries.firstOrNull { it !in skipped && !FocusPermissionManager.isGranted(this, it) }
            ?: return finish()
        val gap = LinearLayout.LayoutParams(-1, -2).apply { topMargin = 20 }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(64, 96, 64, 64)
            background = Ui.back()
        }
        val n = step.ordinal + 1
        box.addView(TextView(this).apply {
            text = "Step $n of 5\n" + (1..5).joinToString(" — ") { if (it < n) "✓" else if (it == n) "●" else "○" }
            textSize = 18f; setTextColor(Ui.teal); gravity = Gravity.CENTER
        })
        box.addView(ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { max = 5; progress = n }, gap)
        box.addView(TextView(this).apply { text = step.title; textSize = 26f; setTextColor(Ui.ink); gravity = Gravity.CENTER; setPadding(0, 24, 0, 0) })
        box.addView(TextView(this).apply { text = step.reason; textSize = 16f; setTextColor(Ui.ink); setPadding(0, 24, 0, 32); gravity = Gravity.CENTER })

        if (step == FocusPermission.ACCESSIBILITY && Build.VERSION.SDK_INT >= 33) {
            box.addView(TextView(this).apply {
                text = "Android 13–16 Restricted Settings?\nTap App Info below → top-right 3 dots (⋮) → Allow restricted settings → phir Accessibility ON karo."
                textSize = 13f; setTextColor(Color.parseColor("#B45309"))
                setBackgroundColor(Color.parseColor("#FEF3C7")); setPadding(28, 22, 28, 22)
            }, gap)
        }

        box.addView(Button(this).apply {
            Ui.primary(this)
            text = "Allow & Continue"
            setOnClickListener { allow(step) }
        }, gap)
        box.addView(Button(this).apply {
            text = if (step.optional) "Skip" else "Baad mein"
            setOnClickListener { skipped.add(step); refresh() }
        }, gap)
        box.addView(Button(this).apply {
            text = "Open App Info"
            setOnClickListener { runCatching { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) } }
        }, gap)
        if (step == FocusPermission.BATTERY) box.addView(TextView(this).apply {
            text = "Samsung: Battery → Unrestricted.\nRedmi/Xiaomi/Realme/Vivo/Oppo: App Info me Autostart / Background run ON karo."
            textSize = 13f; setTextColor(Ui.ink); gravity = Gravity.CENTER; setPadding(0, 20, 0, 0)
        })
        setContentView(box)
    }

    private fun allow(step: FocusPermission) {
        if (step == FocusPermission.NOTIFICATIONS && Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
            return
        }
        runCatching { startActivity(FocusPermissionManager.settingsIntent(this, step)) }.onFailure {
            runCatching { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) }
        }
    }
}

package com.bhavyam.assistant.focus

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import com.bhavyam.assistant.R
import com.bhavyam.assistant.avie.BhavyamColors
import com.bhavyam.assistant.control.BhavyamAccessibilityService
import com.bhavyam.assistant.study.StudyCommandRouter

/**
 * Pure Study & Focus Settings Screen (v10.0):
 * - Android 13–16 Restricted Settings 3-dot guide + 1-tap Open App Info
 * - Permission status & fixers (Accessibility, Overlay, Usage Access, Battery, Device Admin)
 * - Well-being toggles (20-20-20 Eye-Care, Hydration, Stretch, Bedtime Wind-Down, Face-down opt-in)
 * - PDF Study Report Export, 528Hz Chime Test, Notification Test, Study Groups, Journal/Backup
 * - Honest Privacy Policy & No-VPN note
 * ZERO Jarvis, ZERO Persona, ZERO Cloud Connectors, ZERO Wake-word bloat!
 */
@Composable
fun PureSettingsScreen(
    onBack: () -> Unit,
    onOpenStudyGroups: () -> Unit,
    onOpenJournalBackup: () -> Unit,
    onOpenMyTree: () -> Unit,
    onOpenFocusSuite: () -> Unit
) {
    val context = LocalContext.current
    val store = remember { FocusPreferencesStore(context) }
    val version by FocusPreferencesStore.stateVersionFlow.collectAsState()
    var state by remember(version) { mutableStateOf(store.load()) }
    val sound = remember { FocusSoundEngine(context) }

    val accOn = BhavyamAccessibilityService.connectedFlow.collectAsState().value
    val overlayOn = Settings.canDrawOverlays(context)
    val usageOn = FocusScreenTimeHelper.hasUsageAccess(context)
    val adminOn = FocusDeviceAdminReceiver.isEnabled(context)
    val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
    val batteryFree = pm?.isIgnoringBatteryOptimizations(context.packageName) ?: false

    fun save(next: FocusConfigState) {
        state = next
        store.save(next)
        FocusWidgetProvider.updateAll(context)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BhavyamColors.Background)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = BhavyamColors.IceWhite) }
            Column {
                Text("Settings & Permissions", style = MaterialTheme.typography.headlineSmall, color = BhavyamColors.IceWhite)
                Text("BHAVYAM Study Focus v10.0 · 100% Free · Zero VPN", style = MaterialTheme.typography.bodySmall, color = BhavyamColors.Green)
            }
        }

        // Android 13–16 Restricted Settings Guide
        if (!accOn) {
            Card(colors = CardDefaults.cardColors(containerColor = BhavyamColors.RedSoft), border = BorderStroke(1.dp, BhavyamColors.OpticalRed), shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Accessibility blocked by Android 13+ Restricted Settings?", style = MaterialTheme.typography.titleMedium, color = BhavyamColors.OpticalRed, fontWeight = FontWeight.Bold)
                    Text("1. Tap Open App Info below\n2. Tap top-right 3 dots (⋮) → Allow restricted settings\n3. Come back → Enable Accessibility for BHAVYAM Study Focus", style = MaterialTheme.typography.bodySmall, color = BhavyamColors.IceWhite)
                    Button(onClick = {
                        runCatching {
                            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                    }, modifier = Modifier.fillMaxWidth()) { Text("Open App Info (Allow Restricted Settings)") }
                }
            }
        }

        // Permissions Health Check
        Card(colors = CardDefaults.cardColors(containerColor = BhavyamColors.Surface), border = BorderStroke(1.dp, BhavyamColors.Border), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("1-Tap Permission Setup", style = MaterialTheme.typography.titleMedium, color = BhavyamColors.IceWhite)
                SettingPermRow("Accessibility Blocker", accOn) { runCatching { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
                SettingPermRow("Display Over Other Apps", overlayOn) { runCatching { context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
                SettingPermRow("Usage Stats Access", usageOn) { runCatching { context.startActivity(FocusScreenTimeHelper.openUsageAccessSettingsIntent().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
                SettingPermRow("Battery Unrestricted", batteryFree) { runCatching { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
                SettingPermRow("Uninstall Protection (Optional)", adminOn) { runCatching { context.startActivity(FocusDeviceAdminReceiver.requestActivationIntent(context)) } }
            }
        }

        // Well-being & Reminders
        Card(colors = CardDefaults.cardColors(containerColor = BhavyamColors.Surface), border = BorderStroke(1.dp, BhavyamColors.Cyan.copy(alpha = 0.45f)), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Focus Well-Being & Reminders", style = MaterialTheme.typography.titleMedium, color = BhavyamColors.Cyan)
                SettingSwitch("20-20-20 Eye-Care reminder", state.eyeCare2020Enabled) { save(state.copy(eyeCare2020Enabled = it)) }
                SettingSwitch("Hydration reminder (every 45m)", state.hydrationReminderEnabled) { save(state.copy(hydrationReminderEnabled = it)) }
                SettingSwitch("Stretch & posture reminder (every 60m)", state.stretchReminderEnabled) { save(state.copy(stretchReminderEnabled = it)) }
                SettingSwitch("Bedtime Wind-Down mode (dim reminder)", state.bedtimeWindDownEnabled) { save(state.copy(bedtimeWindDownEnabled = it)) }
                SettingSwitch("Face-down deep work (opt-in)", state.faceDownDeepWorkOptIn) { save(state.copy(faceDownDeepWorkOptIn = it)) }
            }
        }

        // Quick Links (100% of ZIP & Focus extras preserved)
        Card(colors = CardDefaults.cardColors(containerColor = BhavyamColors.Surface), border = BorderStroke(1.dp, BhavyamColors.Border), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Study Tools, Forest & Reports", style = MaterialTheme.typography.titleMedium, color = BhavyamColors.IceWhite)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onOpenMyTree, modifier = Modifier.weight(1f)) { Text("My Tree Forest") }
                    OutlinedButton(onClick = onOpenFocusSuite, modifier = Modifier.weight(1f)) { Text("Themes & Rooms") }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onOpenStudyGroups, modifier = Modifier.weight(1f)) { Text("Firebase Groups") }
                    OutlinedButton(onClick = onOpenJournalBackup, modifier = Modifier.weight(1f)) { Text("Backup / CSV") }
                }
                Button(onClick = {
                    val pdf = StudyCommandRouter.exportProgressPdf(context, state)
                    if (pdf != null) {
                        Toast.makeText(context, "Saved PDF: ${pdf.absolutePath}", Toast.LENGTH_LONG).show()
                    } else {
                        Toast.makeText(context, "Could not export PDF.", Toast.LENGTH_SHORT).show()
                    }
                }, modifier = Modifier.fillMaxWidth()) { Text("Export PDF Study Progress Report (Local)") }
            }
        }

        // Self-Tests
        Card(colors = CardDefaults.cardColors(containerColor = BhavyamColors.Surface), border = BorderStroke(1.dp, BhavyamColors.Green.copy(alpha = 0.4f)), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Self-Tests", style = MaterialTheme.typography.titleMedium, color = BhavyamColors.Green)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        sound.playTestChime()
                        Toast.makeText(context, "Playing 528Hz chime!", Toast.LENGTH_SHORT).show()
                    }, modifier = Modifier.weight(1f)) { Text("Test Chime") }
                    OutlinedButton(onClick = {
                        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            nm.createNotificationChannel(NotificationChannel("bhavyam_test", "Study Test", NotificationManager.IMPORTANCE_DEFAULT))
                        }
                        val note = NotificationCompat.Builder(context, "bhavyam_test")
                            .setSmallIcon(R.drawable.ic_bhavyam_mono)
                            .setContentTitle("BHAVYAM Study Focus OK")
                            .setContentText("Local study notifications work cleanly!")
                            .setAutoCancel(true)
                            .build()
                        runCatching { nm.notify(7777, note) }
                    }, modifier = Modifier.weight(1f)) { Text("Test Alert") }
                }
            }
        }

        // Honest Privacy & No-VPN Disclosure
        Card(colors = CardDefaults.cardColors(containerColor = BhavyamColors.Surface), border = BorderStroke(1.dp, BhavyamColors.Border), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Honest Privacy & Blocking Note", style = MaterialTheme.typography.labelLarge, color = BhavyamColors.Amber)
                Text(
                    "• 100% offline-first, zero ads, zero PRO locks, zero VPN.\n" +
                        "• Without VPN/root, HTTPS website blocking uses visible Accessibility URL/text matching on supported browsers — not encrypted packet inspection.\n" +
                        "• Phone calls, emergency dialers, permission dialogs, and Android Settings ALWAYS remain accessible.\n" +
                        "• Optional Firebase Study Groups stay OFF until you add your own Web API Key & HTTPS DB URL (AES-256-GCM Keystore).",
                    style = MaterialTheme.typography.bodySmall,
                    color = BhavyamColors.Muted
                )
            }
        }
        Spacer(Modifier.height(14.dp))
    }
}

@Composable
private fun SettingPermRow(label: String, ok: Boolean, onFix: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
            Icon(if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.Warning, null, tint = if (ok) BhavyamColors.Green else BhavyamColors.Amber, modifier = Modifier.size(18.dp))
            Text(label, style = MaterialTheme.typography.bodyMedium, color = BhavyamColors.IceWhite)
        }
        if (!ok) OutlinedButton(onClick = onFix, modifier = Modifier.height(34.dp)) { Text("Enable", fontSize = 11.sp) }
        else Text("OK", color = BhavyamColors.Green, fontWeight = FontWeight.Bold, fontSize = 12.sp)
    }
}

@Composable
private fun SettingSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = BhavyamColors.IceWhite, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

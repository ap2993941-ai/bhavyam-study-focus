package com.bhavyam.assistant.focus

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.bhavyam.assistant.avie.BhavyamColors
import com.bhavyam.assistant.avie.OpticalCore
import com.bhavyam.assistant.ui.BhavyamViewModel

/**
 * Rega-style friendly 4-step Onboarding Flow (100% FREE, no login, no paywall):
 * 0. Welcome mascot: "Hi, I'm BHAVYAM. Main aapko focus aur study me help karunga!"
 * 1. "Which is your biggest distraction?" multi-select
 * 2. Permission cards with 1-tap Allow (+ Android 13–16 Restricted Settings helper)
 * 3. Final setup summary + Start button
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FriendlyOnboardingScreen(
    vm: BhavyamViewModel,
    onFinished: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val perms by vm.permissions.collectAsState()
    val store = remember { FocusPreferencesStore(context) }

    var step by remember { mutableIntStateOf(0) }
    val distractionOptions = listOf(
        "Shorts & reels",
        "YouTube videos",
        "Texting/Chatting",
        "Mobile games",
        "Notifications",
        "Websites"
    )
    var selected by remember { mutableStateOf(setOf("Shorts & reels")) }

    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        vm.refreshDeviceState()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) vm.refreshDeviceState()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val usageGranted = remember(perms) { FocusScreenTimeHelper.hasUsageAccess(context) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BhavyamColors.Background)
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Step progress
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Step ${step + 1} of 4",
                style = MaterialTheme.typography.labelMedium,
                color = BhavyamColors.Cyan
            )
            TextButton(onClick = {
                val cur = store.load()
                store.save(FocusBlockEngine.applyDistractionOnboardingDefaults(cur, selected))
                vm.completeSetup()
                onFinished()
            }) { Text("Skip", color = BhavyamColors.Muted) }
        }
        LinearProgressIndicator(
            progress = { (step + 1) / 4f },
            color = BhavyamColors.Cyan,
            trackColor = BhavyamColors.SurfaceElevated,
            modifier = Modifier.fillMaxWidth().height(6.dp)
        )

        when (step) {
            0 -> {
                Spacer(Modifier.height(14.dp))
                OpticalCore(
                    size = 148.dp,
                    isActive = true,
                    isAdvanced = false,
                    audioEnergy = 0.25f,
                    reducedMotion = false
                )
                Surface(
                    color = BhavyamColors.GreenSoft,
                    border = BorderStroke(1.dp, BhavyamColors.Green),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        "Personal / 10-Person Free Build · All Features Unlocked",
                        style = MaterialTheme.typography.labelSmall,
                        color = BhavyamColors.Green,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
                Text(
                    "Hi, I'm BHAVYAM.",
                    style = MaterialTheme.typography.headlineLarge,
                    color = BhavyamColors.IceWhite,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Text(
                    "Let's make your study focused and consistent.",
                    fontSize = 18.sp,
                    color = BhavyamColors.Cyan,
                    textAlign = TextAlign.Center
                )
                Text(
                    "Zero VPN. Zero paywall. Zero login. Calls, emergency dialer, and Android Settings stay ALWAYS accessible.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = BhavyamColors.Muted,
                    textAlign = TextAlign.Center
                )
            }

            1 -> {
                Spacer(Modifier.height(8.dp))
                OpticalCore(size = 84.dp, isActive = true, isAdvanced = false, audioEnergy = 0.15f, reducedMotion = false)
                Text(
                    "Which is your biggest distraction?",
                    style = MaterialTheme.typography.headlineMedium,
                    color = BhavyamColors.IceWhite,
                    textAlign = TextAlign.Center
                )
                Text(
                    "Select all that apply — I'll turn on the matching FREE blockers for you.",
                    style = MaterialTheme.typography.bodySmall,
                    color = BhavyamColors.Muted,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(4.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    distractionOptions.forEach { option ->
                        val picked = option in selected
                        Surface(
                            color = if (picked) BhavyamColors.CyanSoft else BhavyamColors.Surface,
                            border = BorderStroke(1.dp, if (picked) BhavyamColors.Cyan else BhavyamColors.Border),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.clickable {
                                selected = if (picked) selected - option else selected + option
                            }
                        ) {
                            Text(
                                text = "${if (picked) "✓ " else ""}$option",
                                style = MaterialTheme.typography.titleMedium,
                                color = if (picked) BhavyamColors.Cyan else BhavyamColors.IceWhite,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                            )
                        }
                    }
                }
            }

            2 -> {
                Text(
                    "Enable Helpful Permissions",
                    style = MaterialTheme.typography.headlineMedium,
                    color = BhavyamColors.IceWhite,
                    textAlign = TextAlign.Center
                )
                Text(
                    "Tap Allow on any card. On Android 13–16 sideloaded APKs, unlock Restricted Settings first for Accessibility.",
                    style = MaterialTheme.typography.bodySmall,
                    color = BhavyamColors.Muted,
                    textAlign = TextAlign.Center
                )
                if (!perms.accessibilityEnabled) {
                    Surface(
                        color = BhavyamColors.RedSoft,
                        border = BorderStroke(1.dp, BhavyamColors.OpticalRed),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Rounded.Warning, null, tint = BhavyamColors.OpticalRed, modifier = Modifier.size(18.dp))
                                Text("Android 13–16 Restricted Settings Tip", color = BhavyamColors.IceWhite, style = MaterialTheme.typography.labelMedium)
                            }
                            Text("App Info → ⋮ (top right) → Allow restricted settings → then Accessibility ON.", style = MaterialTheme.typography.bodySmall, color = BhavyamColors.IceWhite)
                            OutlinedButton(onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }
                            }) { Text("Open App Info", color = BhavyamColors.IceWhite) }
                        }
                    }
                }
                OnbPermRow("Display over other apps", "Shows focus shield overlay", perms.overlayGranted) {
                    runCatching {
                        context.startActivity(
                            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                }
                OnbPermRow("Accessibility", "Blocks apps, Shorts & sites (no VPN)", perms.accessibilityEnabled) {
                    runCatching {
                        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }
                OnbPermRow("Usage Stats", "Tracks daily limits & Analytics", usageGranted) {
                    runCatching { context.startActivity(FocusScreenTimeHelper.openUsageAccessSettingsIntent().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }
                OnbPermRow("Battery Unrestricted", "Keeps focus timer reliable", perms.batteryUnrestricted) {
                    runCatching { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }
                OnbPermRow("Microphone", "Offline Tap-to-Talk voice commands", perms.micGranted) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !perms.micGranted) {
                        micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                }
            }

            3 -> {
                OpticalCore(size = 104.dp, isActive = true, isAdvanced = false, audioEnergy = 0.2f, reducedMotion = false)
                Text(
                    "You're Ready to Focus!",
                    style = MaterialTheme.typography.headlineMedium,
                    color = BhavyamColors.Green,
                    textAlign = TextAlign.Center
                )
                Card(
                    colors = CardDefaults.cardColors(containerColor = BhavyamColors.Surface),
                    border = BorderStroke(1.dp, BhavyamColors.Green.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Selected distractions:", style = MaterialTheme.typography.labelMedium, color = BhavyamColors.Cyan)
                        Text(
                            if (selected.isEmpty()) "None picked (you can configure anytime in Blocks)"
                            else selected.joinToString(" · "),
                            style = MaterialTheme.typography.bodyMedium,
                            color = BhavyamColors.IceWhite
                        )
                        Text("Enabled FREE (No PRO, No Paywall):", style = MaterialTheme.typography.labelMedium, color = BhavyamColors.Green)
                        Text(
                            "• Per-app daily limits (Chrome 2h 20m, YouTube 1h 40m)\n" +
                                "• YouTube & Browser Study Modes\n" +
                                "• Shorts / Reels / Spotlight Blocker\n" +
                                "• Adult & distracting website blocker (Accessibility, no VPN)\n" +
                                "• Offline Tap-to-Talk + Local Room Analytics\n" +
                                "• Phone calls, Emergency & Settings ALWAYS allowed",
                            style = MaterialTheme.typography.bodySmall,
                            color = BhavyamColors.IceWhite
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (step > 0) {
                OutlinedButton(
                    onClick = { step -= 1 },
                    modifier = Modifier.weight(1f).height(52.dp),
                    shape = RoundedCornerShape(14.dp)
                ) { Text("Back") }
            }
            Button(
                onClick = {
                    if (step < 3) {
                        step += 1
                    } else {
                        val cur = store.load()
                        store.save(FocusBlockEngine.applyDistractionOnboardingDefaults(cur, selected))
                        vm.completeSetup()
                        onFinished()
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = BhavyamColors.Cyan, contentColor = BhavyamColors.Background),
                modifier = Modifier.weight(1f).height(52.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(if (step < 3) "Continue" else "Start", fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun OnbPermRow(title: String, subtitle: String, granted: Boolean, onAllow: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = BhavyamColors.Surface),
        border = BorderStroke(1.dp, if (granted) BhavyamColors.Green else BhavyamColors.Border),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = BhavyamColors.IceWhite)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = BhavyamColors.Muted)
            }
            if (granted) {
                Icon(Icons.Rounded.CheckCircle, null, tint = BhavyamColors.Green)
            } else {
                Button(
                    onClick = onAllow,
                    colors = ButtonDefaults.buttonColors(containerColor = BhavyamColors.Cyan, contentColor = BhavyamColors.Background)
                ) { Text("Allow") }
            }
        }
    }
}

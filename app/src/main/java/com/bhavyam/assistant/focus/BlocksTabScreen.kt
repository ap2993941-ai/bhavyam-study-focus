package com.bhavyam.assistant.focus

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bhavyam.assistant.avie.BhavyamColors

/**
 * Exact Regain/Stay Focused-style Blocks Tab (100% FREE, NO PRO badges, NO paywall, NO VPN):
 * - "Blocks" list with per-app daily limits (e.g. Chrome 2h 20m Limit, YouTube 1h 40m Limit) + Add button
 * - "Block Shorts": YouTube Shorts, IG Reels, FB Reels, Snapchat Spotlight
 * - "Other blocks": Block Websites (adult/distracting domains + custom)
 * - "Strict mode protections": Uninstall Prevention, Split Screen, Floating Window, Notifications, Home Bypass
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BlocksTabScreen(
    onOpenSelectApps: () -> Unit
) {
    val context = LocalContext.current
    val store = remember { FocusPreferencesStore(context) }
    val version by FocusPreferencesStore.stateVersionFlow.collectAsState()
    var state by remember(version) { mutableStateOf(store.load()) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showWebsiteDialog by remember { mutableStateOf(false) }
    var newDomain by remember { mutableStateOf("") }

    fun update(transform: (FocusConfigState) -> FocusConfigState) {
        val next = transform(state)
        state = next
        store.save(next)
        FocusWidgetProvider.updateAll(context)
    }

    val strictActive = FocusBlockEngine.isStrictSessionActive(state)
    val adminOn = remember(version) { FocusDeviceAdminReceiver.isEnabled(context) }
    val hasUsage = remember { FocusScreenTimeHelper.hasUsageAccess(context) }
    val usageToday = remember(hasUsage, version) {
        if (hasUsage) FocusScreenTimeHelper.queryTodayAppMinutes(context) else emptyMap()
    }

    if (showAddDialog) {
        val installedApps = remember {
            val pm = context.packageManager
            val q = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            runCatching { pm.queryIntentActivities(q, 0) }
                .getOrDefault(emptyList())
                .distinctBy { it.activityInfo.packageName }
                .filterNot { FocusBlockEngine.isProtectedPackage(it.activityInfo.packageName) }
                .map { ri -> ri.activityInfo.packageName to runCatching { ri.loadLabel(pm).toString() }.getOrDefault(ri.activityInfo.packageName) }
                .sortedBy { it.second.lowercase() }
        }
        var pickedPkg by remember { mutableStateOf(installedApps.firstOrNull()?.first.orEmpty()) }
        var pickedLabel by remember { mutableStateOf(installedApps.firstOrNull()?.second.orEmpty()) }
        var hoursText by remember { mutableStateOf("1") }
        var minsText by remember { mutableStateOf("0") }
        var searchApp by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            containerColor = BhavyamColors.SurfaceElevated,
            title = { Text("Add App Daily Limit", color = BhavyamColors.IceWhite) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = searchApp,
                        onValueChange = { searchApp = it },
                        label = { Text("Search app") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    val matches = installedApps.filter {
                        searchApp.isBlank() || it.second.lowercase().contains(searchApp.lowercase())
                    }.take(6)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        matches.forEach { (pkg, label) ->
                            FilterChip(
                                selected = pickedPkg == pkg,
                                onClick = { pickedPkg = pkg; pickedLabel = label },
                                label = { Text(label.take(14), fontSize = 11.sp) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = hoursText,
                            onValueChange = { hoursText = it.filter(Char::isDigit).take(2) },
                            label = { Text("Hours") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = minsText,
                            onValueChange = { minsText = it.filter(Char::isDigit).take(2) },
                            label = { Text("Minutes") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Text("0h 0m = always blocked. Limits reset automatically at midnight (00:00).", style = MaterialTheme.typography.bodySmall, color = BhavyamColors.Muted)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (pickedPkg.isNotBlank()) {
                            val totalMin = (hoursText.toIntOrNull() ?: 0) * 60 + (minsText.toIntOrNull() ?: 0)
                            update { s ->
                                val cur = s.appRules[pickedPkg]
                                val rule = (cur ?: FocusAppRule(pickedPkg, pickedLabel.ifBlank { pickedPkg })).copy(
                                    displayName = pickedLabel.ifBlank { pickedPkg },
                                    hardBlocked = totalMin == 0,
                                    dailyLimitMinutes = totalMin
                                )
                                s.copy(appRules = s.appRules + (pickedPkg to rule))
                            }
                            showAddDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BhavyamColors.Cyan, contentColor = BhavyamColors.Background)
                ) { Text("Save Limit") }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text("Cancel") } }
        )
    }

    if (showWebsiteDialog) {
        AlertDialog(
            onDismissRequest = { showWebsiteDialog = false },
            containerColor = BhavyamColors.SurfaceElevated,
            title = { Text("Block Websites & Keywords (No VPN)", color = BhavyamColors.IceWhite) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text("Adult / 18+ Filter", color = BhavyamColors.IceWhite, modifier = Modifier.weight(1f))
                        Switch(
                            checked = state.adultSiteBlockerEnabled,
                            enabled = !strictActive || !state.adultSiteBlockerEnabled,
                            onCheckedChange = { v -> update { it.copy(adultSiteBlockerEnabled = v) } }
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = newDomain,
                            onValueChange = { newDomain = it },
                            label = { Text("e.g. reddit.com") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(onClick = {
                            val d = FocusBlockEngine.extractHost(newDomain)
                            if (d.isNotBlank()) {
                                update { it.copy(customBlockedDomains = it.customBlockedDomains + d) }
                                newDomain = ""
                            }
                        }) { Text("Add") }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        state.customBlockedDomains.sorted().forEach { d ->
                            FilterChip(
                                selected = true,
                                enabled = !strictActive,
                                onClick = { update { it.copy(customBlockedDomains = it.customBlockedDomains - d) } },
                                label = { Text("$d ×", fontSize = 11.sp) }
                            )
                        }
                    }
                    Text(
                        "Honest note: Without VPN/root, HTTPS blocking works via visible Accessibility URL/title/text matching (Chrome, Samsung Internet, Brave, Edge, Firefox), not encrypted packet inspection.",
                        style = MaterialTheme.typography.bodySmall,
                        color = BhavyamColors.Amber
                    )
                }
            },
            confirmButton = { Button(onClick = { showWebsiteDialog = false }) { Text("Done") } }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BhavyamColors.Background)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text("Blocks", style = MaterialTheme.typography.headlineMedium, color = BhavyamColors.IceWhite)
                Text("100% Free & Unlocked · Personal / 10-Person Build · No VPN", style = MaterialTheme.typography.bodySmall, color = BhavyamColors.Green)
            }
            Button(
                onClick = { showAddDialog = true },
                colors = ButtonDefaults.buttonColors(containerColor = BhavyamColors.Cyan, contentColor = BhavyamColors.Background),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                Text("Add")
            }
        }

        // Select Apps to Block CTA
        OutlinedButton(
            onClick = onOpenSelectApps,
            border = BorderStroke(1.dp, BhavyamColors.Cyan.copy(alpha = 0.7f)),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Rounded.Apps, null, tint = BhavyamColors.Cyan, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(8.dp))
            Text("Select Apps to Block (YouTube & Browser Study Mode)", color = BhavyamColors.Cyan)
        }

        // Section 1: Per-App Daily Limits List
        Text("Daily Limits & Blocked Apps", style = MaterialTheme.typography.titleMedium, color = BhavyamColors.IceWhite)
        state.appRules.values.forEach { rule ->
            val used = usageToday[rule.packageName] ?: 0
            val exhausted = rule.dailyLimitMinutes > 0 && used >= rule.dailyLimitMinutes
            Card(
                colors = CardDefaults.cardColors(containerColor = BhavyamColors.Surface),
                border = BorderStroke(
                    1.dp,
                    if (rule.hardBlocked || exhausted) BhavyamColors.OpticalRed.copy(alpha = 0.7f) else BhavyamColors.Border
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(rule.displayName, style = MaterialTheme.typography.titleMedium, color = BhavyamColors.IceWhite)
                        Text(
                            when {
                                rule.hardBlocked -> "Blocked completely · ${rule.packageName}"
                                rule.dailyLimitMinutes > 0 && exhausted -> "${FocusBlockEngine.formatLimitMinutes(used)} used · Limit reached (resets 00:00)"
                                rule.dailyLimitMinutes > 0 -> "${FocusBlockEngine.formatLimitMinutes(rule.dailyLimitMinutes)} Limit · Used ${FocusBlockEngine.formatLimitMinutes(used)} today"
                                else -> "Allowed"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (rule.hardBlocked || exhausted) BhavyamColors.OpticalRed else BhavyamColors.Cyan
                        )
                    }
                    Switch(
                        checked = rule.hardBlocked,
                        enabled = !strictActive || !rule.hardBlocked,
                        onCheckedChange = { blocked ->
                            update { s -> s.copy(appRules = s.appRules + (rule.packageName to rule.copy(hardBlocked = blocked))) }
                        }
                    )
                    if (!strictActive) {
                        IconButton(onClick = { update { s -> s.copy(appRules = s.appRules - rule.packageName) } }) {
                            Icon(Icons.Rounded.Delete, "Remove", tint = BhavyamColors.Muted)
                        }
                    }
                }
            }
        }

        // Section 2: Block Shorts (FREE — zero PRO badge!)
        Text("Block Shorts", style = MaterialTheme.typography.titleMedium, color = BhavyamColors.IceWhite)
        Card(
            colors = CardDefaults.cardColors(containerColor = BhavyamColors.Surface),
            border = BorderStroke(1.dp, BhavyamColors.Border),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                BlockToggleLine("YouTube Shorts", state.blockShorts, !strictActive || !state.blockShorts) { v ->
                    update { it.copy(blockShorts = v) }
                }
                BlockToggleLine("Instagram Reels", state.blockReels, !strictActive || !state.blockReels) { v ->
                    update { it.copy(blockReels = v) }
                }
                BlockToggleLine("Facebook Reels", state.blockFacebookReels, !strictActive || !state.blockFacebookReels) { v ->
                    update { it.copy(blockFacebookReels = v) }
                }
                BlockToggleLine("Snapchat Spotlight", state.blockSpotlight, !strictActive || !state.blockSpotlight) { v ->
                    update { it.copy(blockSpotlight = v) }
                }
            }
        }

        // Section 3: Other blocks (FREE — zero PRO badge!)
        Text("Other blocks", style = MaterialTheme.typography.titleMedium, color = BhavyamColors.IceWhite)
        Card(
            colors = CardDefaults.cardColors(containerColor = BhavyamColors.Surface),
            border = BorderStroke(1.dp, BhavyamColors.Border),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clickable { showWebsiteDialog = true }
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Block Websites", style = MaterialTheme.typography.titleMedium, color = BhavyamColors.IceWhite)
                    Text(
                        "Adult/18+ filter: ${if (state.adultSiteBlockerEnabled) "ON" else "OFF"} · ${state.customBlockedDomains.size} custom domains/keywords · Tap to edit",
                        style = MaterialTheme.typography.bodySmall,
                        color = BhavyamColors.Cyan
                    )
                }
                Text("Edit", color = BhavyamColors.Cyan, fontWeight = FontWeight.SemiBold)
            }
        }

        // Section 4: Strict mode protections (ALL FREE — zero PRO badge!)
        Text("Strict mode protections", style = MaterialTheme.typography.titleMedium, color = BhavyamColors.IceWhite)
        Card(
            colors = CardDefaults.cardColors(containerColor = BhavyamColors.Surface),
            border = BorderStroke(1.dp, BhavyamColors.Amber.copy(alpha = 0.5f)),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Block BHAVYAM app uninstall", style = MaterialTheme.typography.bodyMedium, color = BhavyamColors.IceWhite)
                        Text(if (adminOn) "Device Admin ACTIVE" else "Tap to enable Device Admin", style = MaterialTheme.typography.bodySmall, color = if (adminOn) BhavyamColors.Green else BhavyamColors.Amber)
                    }
                    OutlinedButton(onClick = {
                        runCatching { context.startActivity(FocusDeviceAdminReceiver.requestActivationIntent(context)) }
                    }) { Text(if (adminOn) "Active" else "Enable") }
                }
                BlockToggleLine("Block split screen for blocked apps", state.blockSplitScreenInStrict, !strictActive) { v ->
                    update { it.copy(blockSplitScreenInStrict = v) }
                }
                BlockToggleLine("Block floating window for blocked apps", state.blockFloatingWindowInStrict, !strictActive) { v ->
                    update { it.copy(blockFloatingWindowInStrict = v) }
                }
                BlockToggleLine("Block notifications from blocked apps", state.blockNotificationsFromBlockedApps, !strictActive) { v ->
                    update { it.copy(blockNotificationsFromBlockedApps = v) }
                }
                BlockToggleLine("Block home screen bypass in Strict Focus", state.blockHomeBypassInStrict, !strictActive) { v ->
                    update { it.copy(blockHomeBypassInStrict = v) }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.Shield, null, tint = BhavyamColors.Green, modifier = Modifier.size(16.dp))
                    Text(
                        "Phone calls, emergency dialer, and Android Settings ALWAYS remain allowed.",
                        style = MaterialTheme.typography.bodySmall,
                        color = BhavyamColors.Green
                    )
                }
            }
        }

        // Section 5: Merged Bhavyam-v10 Controls (YouTube Gatekeeper, 8 Target Budgets, Block ALL, Schedule, Warning-Only)
        Text("YouTube Gatekeeper & Target Budgets", style = MaterialTheme.typography.titleMedium, color = BhavyamColors.IceWhite)
        Card(
            colors = CardDefaults.cardColors(containerColor = BhavyamColors.Surface),
            border = BorderStroke(1.dp, BhavyamColors.Cyan.copy(alpha = 0.45f)),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                BlockToggleLine("YouTube Gatekeeper (\"Aaj kitne min?\")", state.youtubeGateEnabled, !strictActive || !state.youtubeGateEnabled) { v ->
                    update { it.copy(youtubeGateEnabled = v) }
                }
                BlockToggleLine("Block ALL apps during Focus (keep Calls/Settings/Study Apps)", state.blockAllAppsInFocus, !strictActive || !state.blockAllAppsInFocus) { v ->
                    update { it.copy(blockAllAppsInFocus = v) }
                }
                BlockToggleLine("Warning-only mode (toast instead of hard block when unlocked)", state.warnOnlyWhenUnlocked, !strictActive) { v ->
                    update { it.copy(warnOnlyWhenUnlocked = v) }
                }
                Text("Daily Target Budgets (YT Video→Shorts linked!)", style = MaterialTheme.typography.labelMedium, color = BhavyamColors.Cyan)
                ShortFormTargets.all.forEach { spec ->
                    val enabled = state.targetEnabled[spec.id] == true
                    val usedSec = state.targetUsedSecToday[spec.id] ?: 0
                    val limitSec = ShortFormTargets.limitSeconds(state, spec.id)
                    val blocks = state.targetBlocksToday[spec.id] ?: 0
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f)) {
                            Text(spec.label, style = MaterialTheme.typography.bodySmall, color = BhavyamColors.IceWhite, fontWeight = FontWeight.SemiBold)
                            Text("${usedSec / 60}m / ${limitSec / 60}m · $blocks blocks today", fontSize = 11.sp, color = BhavyamColors.Muted)
                        }
                        if (enabled && !strictActive) {
                            TextButton(onClick = {
                                val nextLim = ((limitSec / 60) + 5).coerceAtMost(240) * 60
                                update { s -> s.copy(targetLimitSecToday = s.targetLimitSecToday + (spec.id to nextLim)) }
                            }) { Text("+5m", fontSize = 11.sp) }
                        }
                        Switch(
                            checked = enabled,
                            enabled = !strictActive || !enabled,
                            onCheckedChange = { on ->
                                update { s -> s.copy(targetEnabled = s.targetEnabled + (spec.id to on)) }
                            }
                        )
                    }
                }
            }
        }

        // Section 6: Daily Focus Schedule (from..to hour)
        Text("Daily Schedule Hours (0→0 = OFF)", style = MaterialTheme.typography.titleMedium, color = BhavyamColors.IceWhite)
        Card(
            colors = CardDefaults.cardColors(containerColor = BhavyamColors.Surface),
            border = BorderStroke(1.dp, BhavyamColors.Border),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (state.scheduleFromHour == state.scheduleToHour) "Daily schedule disabled"
                    else "Auto-block listed apps daily from ${state.scheduleFromHour}:00 to ${state.scheduleToHour}:00",
                    style = MaterialTheme.typography.bodySmall,
                    color = BhavyamColors.Cyan
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(enabled = !strictActive, onClick = { update { it.copy(scheduleFromHour = (it.scheduleFromHour + 1) % 24) } }, modifier = Modifier.weight(1f)) {
                        Text("From: ${state.scheduleFromHour}:00")
                    }
                    OutlinedButton(enabled = !strictActive, onClick = { update { it.copy(scheduleToHour = (it.scheduleToHour + 1) % 24) } }, modifier = Modifier.weight(1f)) {
                        Text("To: ${state.scheduleToHour}:00")
                    }
                }
                if (state.scheduleFromHour != state.scheduleToHour && !strictActive) {
                    TextButton(onClick = { update { it.copy(scheduleFromHour = 0, scheduleToHour = 0) } }) {
                        Text("Clear schedule", color = BhavyamColors.Muted)
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))
    }
}

@Composable
private fun BlockToggleLine(label: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = BhavyamColors.IceWhite, modifier = Modifier.weight(1f))
        Switch(checked = checked, enabled = enabled, onCheckedChange = onChange)
    }
}

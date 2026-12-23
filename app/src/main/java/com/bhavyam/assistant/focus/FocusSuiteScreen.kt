package com.bhavyam.assistant.focus

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.time.LocalDate

/**
 * Original Regain-style Focus Suite UI (all features free, zero copied assets).
 * Tabs: Timer | Blocks | Study | Plan | Rooms
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FocusSuiteScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val store = remember { FocusPreferencesStore(context) }
    var state by remember { mutableStateOf(store.load()) }
    val soundEngine = remember { FocusSoundEngine() }

    fun update(transform: (FocusConfigState) -> FocusConfigState) {
        val next = transform(state)
        state = next
        store.save(next)
        FocusWidgetProvider.updateAll(context)
    }

    DisposableEffect(Unit) {
        onDispose { soundEngine.stop() }
    }

    val accent = Color(state.theme.accentHex)
    val surface = Color(state.theme.surfaceHex)
    val bg = Color(state.theme.backgroundHex)
    var tab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Timer", "Blocks", "Study", "Plan", "Rooms")

    // Timer / Stopwatch / Pomodoro state
    var timerMode by remember { mutableStateOf(FocusTimerMode.POMODORO) }
    var running by remember { mutableStateOf(false) }
    var timerSeconds by remember { mutableIntStateOf(25 * 60) }
    var stopwatchSeconds by remember { mutableIntStateOf(0) }
    var pomodoro by remember { mutableStateOf(PomodoroSnapshot("Focus", false, 25 * 60, 0)) }
    val todayIso = LocalDate.now().toString()
    val streak = remember(state.dailyStats) { FocusBlockEngine.computeStreakDays(state.dailyStats) }

    LaunchedEffect(running, timerMode) {
        while (running) {
            delay(1000L)
            when (timerMode) {
                FocusTimerMode.STOPWATCH -> stopwatchSeconds += 1
                FocusTimerMode.TIMER -> {
                    if (timerSeconds > 0) timerSeconds -= 1 else running = false
                }
                FocusTimerMode.POMODORO -> {
                    if (pomodoro.secondsRemaining > 0) {
                        pomodoro = pomodoro.copy(secondsRemaining = pomodoro.secondsRemaining - 1)
                    } else {
                        if (!pomodoro.isBreak) {
                            // Log 25m focus session into today's stats
                            update { s ->
                                val existing = s.dailyStats.find { it.dateIso == todayIso }
                                val updatedStat = (existing ?: FocusDailyStat(todayIso, goalMinutes = s.dailyFocusGoalMinutes))
                                    .let { it.copy(focusMinutes = it.focusMinutes + 25) }
                                s.copy(dailyStats = s.dailyStats.filterNot { it.dateIso == todayIso } + updatedStat)
                            }
                        }
                        pomodoro = FocusBlockEngine.advancePomodoro(pomodoro)
                    }
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(bg)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = Color(0xFFF4F7FA))
            }
            Column(Modifier.weight(1f)) {
                Text("Focus Suite", style = MaterialTheme.typography.headlineMedium, color = Color(0xFFF4F7FA))
                Text(
                    "Streak: ${streak}d · Goal: ${state.dailyFocusGoalMinutes}m · Calls & Emergency ALWAYS allowed",
                    style = MaterialTheme.typography.bodySmall,
                    color = accent
                )
            }
        }
        TabRow(selectedTabIndex = tab, containerColor = surface, contentColor = accent) {
            tabs.forEachIndexed { idx, label ->
                Tab(selected = tab == idx, onClick = { tab = idx }, text = { Text(label, fontSize = 12.sp) })
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (tab) {
                // 0: Timer, Stopwatch, Pomodoro, Focus Music, Themes
                0 -> {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = surface),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FocusTimerMode.entries.forEach { m ->
                                    FilterChip(
                                        selected = timerMode == m,
                                        onClick = { running = false; timerMode = m },
                                        label = { Text(m.label) }
                                    )
                                }
                            }
                            if (timerMode == FocusTimerMode.POMODORO) {
                                Text(
                                    "${pomodoro.phaseLabel} · Completed: ${pomodoro.completedFocusSessions}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = accent
                                )
                            }
                            val displaySec = when (timerMode) {
                                FocusTimerMode.TIMER -> timerSeconds
                                FocusTimerMode.STOPWATCH -> stopwatchSeconds
                                FocusTimerMode.POMODORO -> pomodoro.secondsRemaining
                            }
                            Text(
                                FocusBlockEngine.formatDurationHms(displaySec),
                                fontSize = 48.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFFF4F7FA)
                            )
                            if (timerMode == FocusTimerMode.TIMER) {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf(15, 25, 45, 60, 90).forEach { mins ->
                                        FilterChip(
                                            selected = timerSeconds == mins * 60,
                                            onClick = { running = false; timerSeconds = mins * 60 },
                                            label = { Text("${mins}m") }
                                        )
                                    }
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = { running = !running },
                                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = bg)
                                ) { Text(if (running) "Pause" else "Start") }
                                OutlinedButton(onClick = {
                                    running = false
                                    when (timerMode) {
                                        FocusTimerMode.TIMER -> timerSeconds = 25 * 60
                                        FocusTimerMode.STOPWATCH -> stopwatchSeconds = 0
                                        FocusTimerMode.POMODORO -> pomodoro = PomodoroSnapshot("Focus", false, 25 * 60, 0)
                                    }
                                }) { Text("Reset") }
                            }
                        }
                    }

                    Card(
                        colors = CardDefaults.cardColors(containerColor = surface),
                        border = BorderStroke(1.dp, Color(0xFF283442)),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Focus Sound (100% Original Procedural Audio)", style = MaterialTheme.typography.titleMedium, color = Color(0xFFF4F7FA))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                FocusAudioPreset.entries.forEach { preset ->
                                    FilterChip(
                                        selected = state.audioPreset == preset,
                                        onClick = {
                                            update { it.copy(audioPreset = preset) }
                                            soundEngine.start(preset)
                                        },
                                        label = { Text(preset.label, fontSize = 11.sp) }
                                    )
                                }
                            }
                            Text(state.audioPreset.licenseNote, style = MaterialTheme.typography.bodySmall, color = Color(0xFF94A3B8))
                        }
                    }

                    Card(
                        colors = CardDefaults.cardColors(containerColor = surface),
                        border = BorderStroke(1.dp, Color(0xFF283442)),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Focus Themes", style = MaterialTheme.typography.titleMedium, color = Color(0xFFF4F7FA))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                FocusThemePreset.entries.forEach { t ->
                                    FilterChip(
                                        selected = state.theme == t,
                                        onClick = { update { it.copy(theme = t) } },
                                        label = { Text(t.label, fontSize = 11.sp) }
                                    )
                                }
                            }
                        }
                    }
                }

                // 1: App Blocker (package-name persistent), Presets, Short-form Blocker, Strict Mode, Protection, Emergency Unlock
                1 -> {
                    val adminOn = remember { FocusDeviceAdminReceiver.isEnabled(context) }
                    var showAppPicker by remember { mutableStateOf(false) }
                    var presetStatus by remember { mutableStateOf("") }

                    if (showAppPicker) {
                        val installedApps = remember {
                            val pm = context.packageManager
                            val q = android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_LAUNCHER)
                            runCatching { pm.queryIntentActivities(q, 0) }.getOrDefault(emptyList())
                                .map { ri -> ri.activityInfo.packageName to ri.loadLabel(pm).toString() }
                                .distinctBy { it.first }
                                .filterNot { FocusBlockEngine.isProtectedPackage(it.first) }
                                .sortedBy { it.second.lowercase() }
                                .take(60)
                        }
                        androidx.compose.material3.AlertDialog(
                            onDismissRequest = { showAppPicker = false },
                            containerColor = surface,
                            title = { Text("Select Apps to Block", color = Color(0xFFF4F7FA)) },
                            text = {
                                Column(
                                    modifier = Modifier
                                        .height(340.dp)
                                        .verticalScroll(rememberScrollState()),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    installedApps.forEach { (pkg, label) ->
                                        val isBlocked = state.appRules[pkg]?.hardBlocked == true
                                        FilterChip(
                                            selected = isBlocked,
                                            onClick = {
                                                update { s ->
                                                    val cur = s.appRules[pkg]
                                                    val next = (cur ?: FocusAppRule(pkg, label)).copy(hardBlocked = !isBlocked)
                                                    s.copy(appRules = s.appRules + (pkg to next))
                                                }
                                            },
                                            label = { Text("${if (isBlocked) "BLOCKED" else "Allow"} · $label", fontSize = 11.sp) },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            },
                            confirmButton = {
                                Button(onClick = { showAppPicker = false }) { Text("Done") }
                            }
                        )
                    }

                    // Quick One-Tap Presets (NO VPN — Accessibility + Full-Screen Overlay only)
                    Card(
                        colors = CardDefaults.cardColors(containerColor = surface),
                        border = BorderStroke(1.dp, accent),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Quick One-Tap Blocker Presets (NO VPN)", style = MaterialTheme.typography.titleMedium, color = accent)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Button(
                                    onClick = {
                                        update { FocusBlockEngine.enableStrictAppBlocker(it) }
                                        presetStatus = "Strict App Blocker ON (Accessibility + Overlay)"
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444), contentColor = Color.White)
                                ) { Text("Enable Strict App Blocker", fontSize = 11.sp) }
                                OutlinedButton(onClick = {
                                    update { FocusBlockEngine.applyAdultPreset(it) }
                                    presetStatus = "Adult Apps & Sites Preset enabled"
                                }) { Text("Block Adult Apps & Sites Preset", fontSize = 11.sp) }
                                OutlinedButton(onClick = {
                                    update { FocusBlockEngine.applySocialShortsPreset(it) }
                                    presetStatus = "Social/Shorts Preset enabled (Reels, Shorts, Spotlight, FB)"
                                }) { Text("Block Social/Shorts Preset", fontSize = 11.sp) }
                                OutlinedButton(onClick = {
                                    update { FocusBlockEngine.applyGamingPreset(it) }
                                    presetStatus = "Gaming Preset blocked (BGMI, Free Fire, CoC, Roblox)"
                                }) { Text("Block Gaming Preset", fontSize = 11.sp) }
                                OutlinedButton(onClick = { showAppPicker = true }) { Text("Select Apps to Block", fontSize = 11.sp) }
                                OutlinedButton(onClick = { tab = 2 }) { Text("Edit Website/Keyword Blocklist", fontSize = 11.sp) }
                            }
                            if (presetStatus.isNotBlank()) {
                                Text(presetStatus, style = MaterialTheme.typography.bodySmall, color = Color(0xFF4ADE80))
                            }
                            Text(
                                "Honest note: Without VPN/root, HTTPS browser blocking works via Accessibility URL/title/text detection and cannot decrypt encrypted traffic; still blocks matching apps, domains, and keywords on screen.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF94A3B8)
                            )
                        }
                    }

                    Card(
                        colors = CardDefaults.cardColors(containerColor = surface),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Strict Mode & Bypass Protection", style = MaterialTheme.typography.titleMedium, color = Color(0xFFF4F7FA))
                            ToggleRow("Global Strict Mode", state.strictModeGlobal) { v -> update { it.copy(strictModeGlobal = v) } }
                            ToggleRow("Block Floating Windows in Strict", state.blockFloatingWindowInStrict) { v -> update { it.copy(blockFloatingWindowInStrict = v) } }
                            ToggleRow("Block Split Screen in Strict", state.blockSplitScreenInStrict) { v -> update { it.copy(blockSplitScreenInStrict = v) } }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    if (adminOn) "Uninstall Prevention: ACTIVE" else "Uninstall Prevention: Off (Optional)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (adminOn) Color(0xFF4ADE80) else Color(0xFFF59E0B)
                                )
                                OutlinedButton(onClick = {
                                    runCatching { context.startActivity(FocusDeviceAdminReceiver.requestActivationIntent(context)) }
                                }) { Text(if (adminOn) "Manage" else "Enable Admin") }
                            }
                            Text(
                                "Note: All blocks are saved by package name so uninstalling & reinstalling a blocked app does NOT remove its block.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF94A3B8)
                            )
                        }
                    }

                    // Short-form feed blocker
                    Card(
                        colors = CardDefaults.cardColors(containerColor = surface),
                        border = BorderStroke(1.dp, Color(0xFF283442)),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Short-Form Feed Blocker", style = MaterialTheme.typography.titleMedium, color = Color(0xFFF4F7FA))
                            ToggleRow("Instagram Reels", state.blockReels) { v -> update { it.copy(blockReels = v) } }
                            ToggleRow("YouTube Shorts", state.blockShorts) { v -> update { it.copy(blockShorts = v) } }
                            ToggleRow("Snapchat Spotlight", state.blockSpotlight) { v -> update { it.copy(blockSpotlight = v) } }
                            ToggleRow("Facebook Reels", state.blockFacebookReels) { v -> update { it.copy(blockFacebookReels = v) } }
                            ToggleRow("Adult-Site Blocker", state.adultSiteBlockerEnabled) { v -> update { it.copy(adultSiteBlockerEnabled = v) } }
                        }
                    }

                    // Calls, emergency & Android Settings guarantee (Strict Mode has NO abort until 00:00:00)
                    val strictNow = FocusBlockEngine.isStrictSessionActive(state)
                    Card(
                        colors = CardDefaults.cardColors(containerColor = surface),
                        border = BorderStroke(1.dp, if (strictNow) Color(0xFFEF4444) else Color(0xFF4ADE80)),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Rounded.Shield, null, tint = Color(0xFF4ADE80))
                                Text("Calls, Emergency & Settings Always Allowed", style = MaterialTheme.typography.titleMedium, color = Color(0xFF4ADE80))
                            }
                            Text(
                                if (strictNow) {
                                    "Strict Focus is ACTIVE (${FocusBlockEngine.formatTimerFullHms(FocusBlockEngine.remainingSessionSeconds(state))} left). Cannot be paused, stopped, or aborted until 00:00:00. Phone calls, emergency dialer, and Android Settings stay accessible."
                                } else {
                                    "Phone calls, emergency dialer, and Android Settings are never blocked. In Strict Mode, running focus timers cannot be aborted until 00:00:00."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFF4F7FA)
                            )
                        }
                    }

                    // Add app rule by package name
                    var newPkg by remember { mutableStateOf("") }
                    var newName by remember { mutableStateOf("") }
                    var newLimit by remember { mutableStateOf("20") }
                    Text("App Block Rules (Keyed by Package Name)", style = MaterialTheme.typography.titleMedium, color = Color(0xFFF4F7FA))
                    state.appRules.values.forEach { rule ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = surface),
                            border = BorderStroke(1.dp, Color(0xFF283442)),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(rule.displayName, style = MaterialTheme.typography.titleMedium, color = Color(0xFFF4F7FA))
                                    Text("${rule.packageName} · Limit ${rule.dailyLimitMinutes}m", style = MaterialTheme.typography.bodySmall, color = Color(0xFF94A3B8))
                                    Text(FocusBlockEngine.friendlyNudge(rule.displayName, 2), style = MaterialTheme.typography.bodySmall, color = accent)
                                }
                                Switch(
                                    checked = rule.hardBlocked,
                                    onCheckedChange = { blocked ->
                                        update { s ->
                                            s.copy(appRules = s.appRules + (rule.packageName to rule.copy(hardBlocked = blocked)))
                                        }
                                    }
                                )
                                IconButton(onClick = {
                                    update { s -> s.copy(appRules = s.appRules - rule.packageName) }
                                }) { Icon(Icons.Rounded.Delete, "Remove", tint = Color(0xFF94A3B8)) }
                            }
                        }
                    }
                    OutlinedTextField(newPkg, { newPkg = it }, label = { Text("Package Name (e.g. com.zhiliaoapp.musically)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(newName, { newName = it }, label = { Text("Display Name") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(newLimit, { newLimit = it.filter(Char::isDigit) }, label = { Text("Daily Min") }, singleLine = true, modifier = Modifier.weight(0.6f))
                    }
                    Button(
                        onClick = {
                            val pkg = newPkg.trim().lowercase()
                            if (pkg.isNotBlank() && !FocusBlockEngine.isProtectedPackage(pkg)) {
                                update { s ->
                                    s.copy(
                                        appRules = s.appRules + (pkg to FocusAppRule(pkg, newName.trim().ifBlank { pkg }, hardBlocked = true, dailyLimitMinutes = newLimit.toIntOrNull() ?: 20))
                                    )
                                }
                                newPkg = ""; newName = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = bg)
                    ) { Text("Save Persistent Block Rule") }
                }

                // 2: YouTube Study Mode, Browser Study Mode, Custom Domain Blocker
                2 -> {
                    var ytChannel by remember { mutableStateOf("") }
                    var allowSite by remember { mutableStateOf("") }
                    var blockDomain by remember { mutableStateOf("") }

                    Card(colors = CardDefaults.cardColors(containerColor = surface), border = BorderStroke(1.dp, Color(0xFF283442)), shape = RoundedCornerShape(16.dp)) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ToggleRow("YouTube Study Mode (Allowed Channels Only)", state.youtubeStudyMode) { v -> update { it.copy(youtubeStudyMode = v) } }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                state.allowedYouTubeChannels.forEach { ch ->
                                    FilterChip(selected = true, onClick = { update { it.copy(allowedYouTubeChannels = it.allowedYouTubeChannels - ch) } }, label = { Text("$ch ×", fontSize = 11.sp) })
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedTextField(ytChannel, { ytChannel = it }, label = { Text("Add Allowed Channel") }, singleLine = true, modifier = Modifier.weight(1f))
                                Button(onClick = { if (ytChannel.isNotBlank()) { update { it.copy(allowedYouTubeChannels = it.allowedYouTubeChannels + ytChannel.trim()) }; ytChannel = "" } }) { Text("Add") }
                            }
                        }
                    }

                    Card(colors = CardDefaults.cardColors(containerColor = surface), border = BorderStroke(1.dp, Color(0xFF283442)), shape = RoundedCornerShape(16.dp)) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ToggleRow("Browser Study Mode (Allowed Sites Only)", state.browserStudyMode) { v -> update { it.copy(browserStudyMode = v) } }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                state.allowedBrowserSites.forEach { site ->
                                    FilterChip(selected = true, onClick = { update { it.copy(allowedBrowserSites = it.allowedBrowserSites - site) } }, label = { Text("$site ×", fontSize = 11.sp) })
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedTextField(allowSite, { allowSite = it }, label = { Text("Add Allowed Domain") }, singleLine = true, modifier = Modifier.weight(1f))
                                Button(onClick = { if (allowSite.isNotBlank()) { update { it.copy(allowedBrowserSites = it.allowedBrowserSites + FocusBlockEngine.extractHost(allowSite)) }; allowSite = "" } }) { Text("Add") }
                            }
                        }
                    }

                    Card(colors = CardDefaults.cardColors(containerColor = surface), border = BorderStroke(1.dp, Color(0xFF283442)), shape = RoundedCornerShape(16.dp)) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Custom Website Blocklist (+ Adult Blocker)", style = MaterialTheme.typography.titleMedium, color = Color(0xFFF4F7FA))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                state.customBlockedDomains.forEach { d ->
                                    FilterChip(selected = true, onClick = { update { it.copy(customBlockedDomains = it.customBlockedDomains - d) } }, label = { Text("$d ×", fontSize = 11.sp) })
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedTextField(blockDomain, { blockDomain = it }, label = { Text("Block Domain (e.g. reddit.com)") }, singleLine = true, modifier = Modifier.weight(1f))
                                Button(onClick = { if (blockDomain.isNotBlank()) { update { it.copy(customBlockedDomains = it.customBlockedDomains + FocusBlockEngine.extractHost(blockDomain)) }; blockDomain = "" } }) { Text("Block") }
                            }
                            Text(
                                "Without VPN/root, HTTPS browser blocking works via Accessibility URL/title/text detection and cannot decrypt encrypted traffic; still blocks matching apps, domains, and keywords on screen.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF94A3B8)
                            )
                        }
                    }
                }

                // 3: Screen Time Reports, Schedule Planner & Calendar
                3 -> {
                    val hasUsage = remember { FocusScreenTimeHelper.hasUsageAccess(context) }
                    val todayApps = remember(hasUsage) { if (hasUsage) FocusScreenTimeHelper.queryTodayAppMinutes(context) else emptyMap() }
                    Card(colors = CardDefaults.cardColors(containerColor = surface), border = BorderStroke(1.dp, Color(0xFF283442)), shape = RoundedCornerShape(16.dp)) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Screen Time Report", style = MaterialTheme.typography.titleMedium, color = Color(0xFFF4F7FA))
                            if (!hasUsage) {
                                Text("Usage Access not granted yet. Enable it to view real per-app minutes.", style = MaterialTheme.typography.bodySmall, color = Color(0xFFF59E0B))
                                OutlinedButton(onClick = { runCatching { context.startActivity(FocusScreenTimeHelper.openUsageAccessSettingsIntent()) } }) {
                                    Text("Grant Usage Access")
                                }
                            } else if (todayApps.isEmpty()) {
                                Text("No foreground usage recorded today yet.", style = MaterialTheme.typography.bodySmall, color = Color(0xFF94A3B8))
                            } else {
                                val maxMin = (todayApps.values.maxOrNull() ?: 1).coerceAtLeast(1)
                                todayApps.entries.take(8).forEach { (pkg, mins) ->
                                    Text("${pkg.substringAfterLast('.')} — ${mins}m", style = MaterialTheme.typography.bodySmall, color = Color(0xFFF4F7FA))
                                    LinearProgressIndicator(progress = { mins.toFloat() / maxMin }, color = accent, modifier = Modifier.fillMaxWidth())
                                }
                            }
                        }
                    }

                    var schedTitle by remember { mutableStateOf("") }
                    var schedStart by remember { mutableStateOf("09:00") }
                    var schedEnd by remember { mutableStateOf("12:00") }
                    var schedDate by remember { mutableStateOf("") }
                    Text("Schedule Planner & Calendar Blocks (${state.schedules.size})", style = MaterialTheme.typography.titleMedium, color = Color(0xFFF4F7FA))
                    state.schedules.forEach { s ->
                        Card(colors = CardDefaults.cardColors(containerColor = surface), border = BorderStroke(1.dp, Color(0xFF283442)), shape = RoundedCornerShape(12.dp)) {
                            Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(s.title, style = MaterialTheme.typography.titleMedium, color = Color(0xFFF4F7FA))
                                    Text("${s.startHhMm}–${s.endHhMm} · ${s.calendarDateIso ?: "Recurring Mon–Fri"}", style = MaterialTheme.typography.bodySmall, color = accent)
                                }
                                IconButton(onClick = { update { st -> st.copy(schedules = st.schedules.filterNot { it.id == s.id }) } }) {
                                    Icon(Icons.Rounded.Delete, "Delete", tint = Color(0xFF94A3B8))
                                }
                            }
                        }
                    }
                    OutlinedTextField(schedTitle, { schedTitle = it }, label = { Text("Block Title (e.g. Deep Study)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(schedStart, { schedStart = it }, label = { Text("Start HH:mm") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(schedEnd, { schedEnd = it }, label = { Text("End HH:mm") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    OutlinedTextField(schedDate, { schedDate = it }, label = { Text("Optional Calendar Date YYYY-MM-DD") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Button(
                        onClick = {
                            if (schedTitle.isNotBlank()) {
                                update { s ->
                                    s.copy(schedules = s.schedules + FocusScheduleBlock(title = schedTitle.trim(), startHhMm = schedStart.trim(), endHhMm = schedEnd.trim(), calendarDateIso = schedDate.trim().ifBlank { null }))
                                }
                                schedTitle = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = bg)
                    ) { Text("Add Focus Schedule") }
                }

                // 4: Focus Rooms & Leaderboard (offline-first, ready for free-tier cloud sync)
                4 -> {
                    var roomName by remember { mutableStateOf("JEE / Coding Squad") }
                    var memberName by remember { mutableStateOf("You") }
                    Card(colors = CardDefaults.cardColors(containerColor = surface), border = BorderStroke(1.dp, Color(0xFFF59E0B)), shape = RoundedCornerShape(14.dp)) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Focus Rooms & Leaderboard (Local Mode)", style = MaterialTheme.typography.titleMedium, color = Color(0xFFF4F7FA))
                            Text(
                                "Local room creation, shareable 6-char codes, and leaderboard sorting work offline now. Multi-user live sync requires connecting a free-tier backend (e.g., Firebase Firestore).",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFF59E0B)
                            )
                        }
                    }
                    OutlinedTextField(roomName, { roomName = it }, label = { Text("Room Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(memberName, { memberName = it }, label = { Text("Your Display Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Button(
                        onClick = {
                            val room = FocusBlockEngine.createFocusRoom(roomName, memberName, state.dailyFocusGoalMinutes)
                            update { it.copy(rooms = it.rooms + room) }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = bg)
                    ) { Text("Create Focus Room") }

                    state.rooms.forEach { r ->
                        Card(colors = CardDefaults.cardColors(containerColor = surface), border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)), shape = RoundedCornerShape(14.dp)) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("${r.name} · Code: ${r.roomCode}", style = MaterialTheme.typography.titleMedium, color = accent)
                                Text("Daily Goal: ${r.goalMinutesDaily}m · Sync: ${if (r.syncedWithCloud) "Cloud" else "Local Only"}", style = MaterialTheme.typography.bodySmall, color = Color(0xFF94A3B8))
                                FocusBlockEngine.sortedLeaderboard(r).forEachIndexed { idx, entry ->
                                    Text("#${idx + 1} ${entry.displayName} — ${entry.focusMinutesThisWeek}m (${entry.streakDays}d streak)", style = MaterialTheme.typography.bodySmall, color = Color(0xFFF4F7FA))
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = Color(0xFFF4F7FA), modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

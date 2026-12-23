package com.bhavyam.assistant.focus

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bhavyam.assistant.avie.BhavyamColors
import com.bhavyam.assistant.ui.BhavyamViewModel
import kotlinx.coroutines.delay

/**
 * Main Regain-Plus Focus Home Dashboard:
 * - Tree level banner (Seed / Sprout / Small Plant / Tree / Forest)
 * - Circular countdown ring with 15m/25m/45m/60m/90m/120m/Custom presets
 * - Subject tag & linked study task
 * - "X apps blocked - Tap to choose apps"
 * - Strict Mode toggle with mandatory confirmation dialog explaining exact rules
 * - Big START FOCUS button (or locked Strict countdown / Pause+Cancel when non-strict)
 * - Offline Tap-to-Talk voice bar (no API key required)
 */
@OptIn(ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun RegainFocusHomeScreen(
    vm: BhavyamViewModel,
    onOpenApps: () -> Unit,
    onOpenTree: () -> Unit,
    onOpenSetup: () -> Unit,
    onOpenFocusSuite: () -> Unit,
    onOpenStudyGroups: () -> Unit = {},
    onOpenJournalBackup: () -> Unit = {}
) {
    val context = LocalContext.current
    val store = remember { FocusPreferencesStore(context) }
    val soundEngine = remember { FocusSoundEngine(context) }
    val version by FocusPreferencesStore.stateVersionFlow.collectAsState()
    val perms by vm.permissions.collectAsState()
    val tasks by vm.tasks.collectAsState()
    val speechCapturing by vm.speechCapturing.collectAsState()
    val lastReply by vm.lastReply.collectAsState()

    var state by remember(version) { mutableStateOf(store.load()) }
    var selectedMinutes by remember { mutableIntStateOf(state.activeSessionDurationMinutes.coerceIn(1, 240)) }
    var strictDraft by remember { mutableStateOf(state.strictModeGlobal) }
    var selectedSubject by remember { mutableStateOf(state.activeSessionSubject.ifBlank { "General Study" }) }
    var selectedTaskId by remember { mutableStateOf(state.activeSessionTaskId) }
    var showStrictConfirm by remember { mutableStateOf(false) }
    var showCustomDialog by remember { mutableStateOf(false) }
    var showUltraSheet by remember { mutableStateOf(false) }
    var customMinInput by remember { mutableStateOf("50") }
    var remainingSec by remember { mutableIntStateOf(FocusBlockEngine.remainingSessionSeconds(state)) }
    var stopwatchRunning by remember { mutableStateOf(false) }
    var stopwatchSec by remember { mutableIntStateOf(0) }
    var activeSound by remember { mutableStateOf(FocusAudioPreset.SILENCE) }

    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose { soundEngine.stop() }
    }
    LaunchedEffect(stopwatchRunning) {
        while (stopwatchRunning) {
            delay(1000L)
            stopwatchSec++
        }
    }

    fun saveAndRefresh(next: FocusConfigState) {
        state = next
        store.save(next)
        FocusWidgetProvider.updateAll(context)
    }

    LaunchedEffect(version, state.activeSessionRunning, state.activeSessionEndsAtMs, state.activeSessionPausedRemainingSec) {
        while (true) {
            val cur = store.load()
            state = cur
            val rem = FocusBlockEngine.remainingSessionSeconds(cur)
            remainingSec = rem
            if (cur.activeSessionRunning && rem <= 0 && cur.activeSessionPausedRemainingSec == null) {
                val done = FocusBlockEngine.completeActiveSession(cur)
                saveAndRefresh(done)
                FocusSessionService.stopIfAllowed(context)
                vm.speak("Focus session complete. Your tree grew healthy!")
                break
            }
            if (!cur.activeSessionRunning) {
                remainingSec = selectedMinutes * 60
                break
            }
            delay(1000L)
        }
    }

    val strictActive = FocusBlockEngine.isStrictSessionActive(state)
    val totalFocusMin = state.dailyStats.sumOf { it.focusMinutes }
    val levelInfo = remember(totalFocusMin) { FocusBlockEngine.treeLevelForMinutes(totalFocusMin) }
    val streak = remember(state.dailyStats) { FocusBlockEngine.computeStreakDays(state.dailyStats) }
    val blockedCount = state.appRules.values.count { it.hardBlocked }
    val subjects = (listOf("General Study", "DSA", "Physics", "Math", "Coding", "Reading") + state.customSubjects).distinct()
    val presets = listOf(15, 25, 45, 60, 90, 120)
    val rewLevel = RewardsEngine.levelForMinutes(state.totalStudyMinutes)
    val examDaysLeft = if (state.examDayEpoch > 0L) {
        java.time.temporal.ChronoUnit.DAYS.between(java.time.LocalDate.now(), java.time.LocalDate.ofEpochDay(state.examDayEpoch))
    } else null

    if (showStrictConfirm) {
        AlertDialog(
            onDismissRequest = { showStrictConfirm = false },
            containerColor = BhavyamColors.SurfaceElevated,
            title = { Text("Enable Strict Mode?", color = BhavyamColors.OpticalRed) },
            text = {
                Text(
                    "Read these exact Strict Mode rules before starting:\n\n" +
                        "• Once started, the timer CANNOT be paused, stopped, or cancelled until it reaches 00:00:00.\n" +
                        "• Blocked apps immediately return Home with a full-screen Focus Overlay showing remaining time.\n" +
                        "• NO emergency abort, NO 120-char string, NO 90s cooldown, and NO Give up button during an active Strict session.\n" +
                        "• Phone calls, emergency dialer, and Android Settings ALWAYS remain allowed.\n" +
                        "• Your screen is never locked or force-shutdown.",
                    style = MaterialTheme.typography.bodySmall,
                    color = BhavyamColors.IceWhite
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        strictDraft = true
                        showStrictConfirm = false
                        saveAndRefresh(state.copy(strictModeGlobal = true))
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BhavyamColors.OpticalRed, contentColor = Color.White)
                ) { Text("I Understand · Turn ON") }
            },
            dismissButton = {
                TextButton(onClick = { showStrictConfirm = false }) {
                    Text("Keep OFF", color = BhavyamColors.IceWhite)
                }
            }
        )
    }

    if (showCustomDialog) {
        AlertDialog(
            onDismissRequest = { showCustomDialog = false },
            containerColor = BhavyamColors.SurfaceElevated,
            title = { Text("Custom Duration (minutes)", color = BhavyamColors.IceWhite) },
            text = {
                OutlinedTextField(
                    value = customMinInput,
                    onValueChange = { customMinInput = it.filter(Char::isDigit).take(3) },
                    label = { Text("1 to 240 minutes") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val m = (customMinInput.toIntOrNull() ?: 25).coerceIn(1, 240)
                        selectedMinutes = m
                        if (!state.activeSessionRunning) remainingSec = m * 60
                        showCustomDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BhavyamColors.Cyan, contentColor = BhavyamColors.Background)
                ) { Text("Set ${customMinInput.ifBlank { "25" }}m") }
            },
            dismissButton = {
                TextButton(onClick = { showCustomDialog = false }) { Text("Cancel", color = BhavyamColors.Muted) }
            }
        )
    }

    if (showUltraSheet) {
        val adminOn = remember(version) { FocusDeviceAdminReceiver.isEnabled(context) }
        androidx.compose.material3.ModalBottomSheet(
            onDismissRequest = { showUltraSheet = false },
            containerColor = BhavyamColors.SurfaceElevated
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Ultra Focus Settings", style = MaterialTheme.typography.headlineSmall, color = BhavyamColors.IceWhite, fontWeight = FontWeight.Bold)
                Text("100% Free & Unlocked · Personal / 10-Person Build · No VPN", style = MaterialTheme.typography.bodySmall, color = BhavyamColors.Green)

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Strict mode", style = MaterialTheme.typography.titleMedium, color = BhavyamColors.IceWhite)
                        Text("You cannot quit till timer ends (no cancel/abort)", style = MaterialTheme.typography.bodySmall, color = BhavyamColors.OpticalRed)
                    }
                    Switch(
                        checked = strictDraft || strictActive,
                        enabled = !strictActive,
                        onCheckedChange = { want ->
                            if (want) { showUltraSheet = false; showStrictConfirm = true }
                            else { strictDraft = false; saveAndRefresh(state.copy(strictModeGlobal = false)) }
                        }
                    )
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("YouTube Study Mode", style = MaterialTheme.typography.titleMedium, color = BhavyamColors.IceWhite)
                        Text("Block Shorts/Home/Recommendations; allow lectures & search", style = MaterialTheme.typography.bodySmall, color = BhavyamColors.Muted)
                    }
                    Switch(
                        checked = state.youtubeMode == SpecialAppMode.STUDY_MODE || state.youtubeStudyMode,
                        enabled = !strictActive,
                        onCheckedChange = { on ->
                            saveAndRefresh(state.copy(
                                youtubeStudyMode = on,
                                youtubeMode = if (on) SpecialAppMode.STUDY_MODE else SpecialAppMode.ALLOW_ALL
                            ))
                        }
                    )
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Uninstall Protection", style = MaterialTheme.typography.titleMedium, color = BhavyamColors.IceWhite)
                        Text(if (adminOn) "Device Admin ACTIVE" else "Optional Device Admin guard", style = MaterialTheme.typography.bodySmall, color = if (adminOn) BhavyamColors.Green else BhavyamColors.Amber)
                    }
                    OutlinedButton(onClick = {
                        runCatching { context.startActivity(FocusDeviceAdminReceiver.requestActivationIntent(context)) }
                    }) { Text(if (adminOn) "Active" else "Enable") }
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Block Notifications", style = MaterialTheme.typography.titleMedium, color = BhavyamColors.IceWhite)
                        Text("Silence notifications from blocked apps during focus", style = MaterialTheme.typography.bodySmall, color = BhavyamColors.Muted)
                    }
                    Switch(
                        checked = state.blockNotificationsFromBlockedApps,
                        enabled = !strictActive,
                        onCheckedChange = { on -> saveAndRefresh(state.copy(blockNotificationsFromBlockedApps = on)) }
                    )
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Block home screen", style = MaterialTheme.typography.titleMedium, color = BhavyamColors.IceWhite)
                        Text("Prevent launcher bypass in Strict Mode (Dialer & Settings stay allowed)", style = MaterialTheme.typography.bodySmall, color = BhavyamColors.Muted)
                    }
                    Switch(
                        checked = state.blockHomeBypassInStrict,
                        enabled = !strictActive,
                        onCheckedChange = { on -> saveAndRefresh(state.copy(blockHomeBypassInStrict = on)) }
                    )
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("20-20-20 Eye-Care Reminder", style = MaterialTheme.typography.titleMedium, color = BhavyamColors.IceWhite)
                        Text("Gentle break notification every 20 min during focus", style = MaterialTheme.typography.bodySmall, color = BhavyamColors.Muted)
                    }
                    Switch(
                        checked = state.eyeCare2020Enabled,
                        onCheckedChange = { on -> saveAndRefresh(state.copy(eyeCare2020Enabled = on)) }
                    )
                }

                Button(
                    onClick = { showUltraSheet = false },
                    colors = ButtonDefaults.buttonColors(containerColor = BhavyamColors.Cyan, contentColor = BhavyamColors.Background),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Done", fontWeight = FontWeight.Bold) }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BhavyamColors.Background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("BHAVYAM Study Focus", style = MaterialTheme.typography.headlineMedium, color = BhavyamColors.IceWhite)
                Text(
                    "Streak ${streak}d · 100% Free · Zero VPN · v10.0",
                    style = MaterialTheme.typography.bodySmall,
                    color = BhavyamColors.Cyan
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = { showUltraSheet = true }) {
                    Text("Ultra", color = BhavyamColors.Amber, fontSize = 12.sp)
                }
                OutlinedButton(onClick = onOpenFocusSuite) {
                    Text("Settings", color = BhavyamColors.IceWhite, fontSize = 12.sp)
                }
            }
        }

        // Restricted settings quick banner if Accessibility OFF
        if (!perms.accessibilityEnabled) {
            Surface(
                color = BhavyamColors.RedSoft,
                border = BorderStroke(1.dp, BhavyamColors.OpticalRed),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenSetup() }
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Warning, null, tint = BhavyamColors.OpticalRed, modifier = Modifier.size(18.dp))
                    Text(
                        "Accessibility OFF (Restricted Settings) · Tap to enable blocking",
                        style = MaterialTheme.typography.bodySmall,
                        color = BhavyamColors.IceWhite,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Tree Level Banner
        Card(
            colors = CardDefaults.cardColors(containerColor = BhavyamColors.Surface),
            border = BorderStroke(1.dp, BhavyamColors.Green.copy(alpha = 0.6f)),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onOpenTree() }
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        "Level ${levelInfo.level}: ${levelInfo.title}",
                        style = MaterialTheme.typography.titleMedium,
                        color = BhavyamColors.Green,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        if (levelInfo.level >= 5) "Max Level" else "${levelInfo.totalMinutes}/${levelInfo.nextLevelMinutes} min",
                        style = MaterialTheme.typography.bodySmall,
                        color = BhavyamColors.IceWhite
                    )
                }
                LinearProgressIndicator(
                    progress = { levelInfo.progress },
                    color = BhavyamColors.Green,
                    trackColor = BhavyamColors.SurfaceElevated,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                )
            }
        }

        // Big Circular Countdown Card
        Card(
            colors = CardDefaults.cardColors(containerColor = BhavyamColors.Surface),
            border = BorderStroke(1.dp, if (strictActive) BhavyamColors.OpticalRed else BhavyamColors.Cyan.copy(alpha = 0.45f)),
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val totalSec = ((if (state.activeSessionRunning) state.activeSessionDurationMinutes else selectedMinutes) * 60).coerceAtLeast(1)
                val displaySec = if (state.activeSessionRunning) remainingSec else selectedMinutes * 60
                val ringProgress = (displaySec.toFloat() / totalSec.toFloat()).coerceIn(0f, 1f)
                val ringColor = if (strictActive) BhavyamColors.OpticalRed else BhavyamColors.Cyan

                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(210.dp)) {
                    Canvas(modifier = Modifier.size(210.dp)) {
                        val stroke = 14.dp.toPx()
                        val arcSize = Size(size.width - stroke, size.height - stroke)
                        val topLeft = Offset(stroke / 2f, stroke / 2f)
                        drawArc(
                            color = Color(0xFF1F2937),
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = stroke, cap = StrokeCap.Round)
                        )
                        drawArc(
                            color = ringColor,
                            startAngle = -90f,
                            sweepAngle = 360f * ringProgress,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = stroke, cap = StrokeCap.Round)
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = FocusBlockEngine.formatTimerFullHms(displaySec),
                            fontSize = 36.sp,
                            fontWeight = FontWeight.Bold,
                            color = BhavyamColors.IceWhite
                        )
                        Text(
                            text = if (strictActive) "LOCKED · STRICT" else if (state.activeSessionPausedRemainingSec != null) "PAUSED" else selectedSubject,
                            style = MaterialTheme.typography.bodySmall,
                            color = ringColor
                        )
                    }
                }

                // Duration Presets (locked when Strict session is active)
                if (!state.activeSessionRunning) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        presets.forEach { m ->
                            FilterChip(
                                selected = selectedMinutes == m,
                                onClick = {
                                    selectedMinutes = m
                                    remainingSec = m * 60
                                },
                                label = { Text("${m}m", fontSize = 12.sp) }
                            )
                        }
                        FilterChip(
                            selected = selectedMinutes !in presets,
                            onClick = {
                                customMinInput = selectedMinutes.toString()
                                showCustomDialog = true
                            },
                            label = { Text("Custom", fontSize = 12.sp) }
                        )
                    }

                    // Subject tag selector
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        subjects.forEach { subj ->
                            FilterChip(
                                selected = selectedSubject == subj,
                                onClick = { selectedSubject = subj },
                                label = { Text(subj, fontSize = 11.sp) }
                            )
                        }
                    }

                    // Optional link to a study task
                    if (tasks.isNotEmpty()) {
                        val openTasks = tasks.filter { it.state != "SUCCEEDED" }.take(3)
                        if (openTasks.isNotEmpty()) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                openTasks.forEach { task ->
                                    FilterChip(
                                        selected = selectedTaskId == task.id.toString(),
                                        onClick = {
                                            selectedTaskId = if (selectedTaskId == task.id.toString()) null else task.id.toString()
                                        },
                                        label = { Text("Task: ${task.objective.take(16)}", fontSize = 10.sp) }
                                    )
                                }
                            }
                        }
                    }
                }

                // Strict Mode toggle (disabled while running strict session)
                Surface(
                    color = BhavyamColors.SurfaceElevated,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                if (strictDraft || strictActive) Icons.Rounded.Lock else Icons.Rounded.Shield,
                                null,
                                tint = if (strictDraft || strictActive) BhavyamColors.OpticalRed else BhavyamColors.Green
                            )
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text("Strict Mode", style = MaterialTheme.typography.titleMedium, color = BhavyamColors.IceWhite)
                                Text(
                                    if (strictActive) "Locked until 00:00:00 · Calls & Settings allowed"
                                    else if (strictDraft) "ON · No abort once started"
                                    else "OFF · Pause/cancel allowed (tree wilts)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (strictDraft || strictActive) BhavyamColors.Amber else BhavyamColors.Muted
                                )
                            }
                        }
                        Switch(
                            checked = strictDraft || strictActive,
                            enabled = !strictActive,
                            onCheckedChange = { wantOn ->
                                if (wantOn) {
                                    showStrictConfirm = true
                                } else {
                                    strictDraft = false
                                    saveAndRefresh(state.copy(strictModeGlobal = false))
                                }
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = BhavyamColors.OpticalRed
                            )
                        )
                    }
                }

                // "X apps blocked - Tap to choose apps"
                OutlinedButton(
                    onClick = onOpenApps,
                    border = BorderStroke(1.dp, BhavyamColors.Cyan.copy(alpha = 0.6f)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("$blockedCount apps blocked · Tap to choose apps", color = BhavyamColors.Cyan)
                }

                // Big Action Button(s)
                if (!state.activeSessionRunning) {
                    Button(
                        onClick = {
                            val next = FocusBlockEngine.startFocusSession(
                                state = state,
                                minutes = selectedMinutes,
                                strictMode = strictDraft,
                                subject = selectedSubject,
                                taskId = selectedTaskId
                            )
                            saveAndRefresh(next)
                            FocusSessionService.start(context)
                            vm.speak(
                                if (strictDraft) "Strict focus started for $selectedMinutes minutes. Calls and Settings stay allowed."
                                else "Focus started for $selectedMinutes minutes."
                            )
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (strictDraft) BhavyamColors.OpticalRed else BhavyamColors.Cyan,
                            contentColor = if (strictDraft) Color.White else BhavyamColors.Background
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                    ) {
                        Text(
                            if (strictDraft) "START STRICT FOCUS ($selectedMinutes MIN)" else "START FOCUS",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else if (strictActive) {
                    // Exact rule: NO pause, stop, cancel, abort, 120-char, 90s cooldown, or Give up button!
                    Surface(
                        color = BhavyamColors.RedSoft,
                        border = BorderStroke(1.dp, BhavyamColors.OpticalRed),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                "STRICT MODE ACTIVE — LOCKED UNTIL 00:00:00",
                                style = MaterialTheme.typography.labelMedium,
                                color = BhavyamColors.OpticalRed,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "Cannot be paused, stopped, or cancelled. Calls, emergency dialer, and Android Settings stay accessible.",
                                style = MaterialTheme.typography.bodySmall,
                                color = BhavyamColors.IceWhite
                            )
                        }
                    }
                } else {
                    // Non-strict session: user can pause/resume or cancel normally (tree wilts)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val isPaused = state.activeSessionPausedRemainingSec != null
                        Button(
                            onClick = {
                                val next = if (isPaused) FocusBlockEngine.resumeActiveSession(state)
                                else FocusBlockEngine.pauseActiveSession(state)
                                saveAndRefresh(next)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = BhavyamColors.Cyan, contentColor = BhavyamColors.Background),
                            modifier = Modifier.weight(1f)
                        ) { Text(if (isPaused) "Resume" else "Pause") }
                        OutlinedButton(
                            onClick = {
                                saveAndRefresh(FocusBlockEngine.cancelActiveSession(state))
                                FocusSessionService.stopIfAllowed(context)
                            },
                            border = BorderStroke(1.dp, BhavyamColors.Amber),
                            modifier = Modifier.weight(1f)
                        ) { Text("Cancel (Wilts)", color = BhavyamColors.Amber) }
                    }
                }
            }
        }

        // Offline Tap-to-Talk Quick Bar (No API Key Required)
        Card(
            colors = CardDefaults.cardColors(containerColor = BhavyamColors.Surface),
            border = BorderStroke(1.dp, BhavyamColors.Border),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { vm.toggleSpeechCapture() },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (speechCapturing) BhavyamColors.OpticalRed else BhavyamColors.Cyan,
                        contentColor = BhavyamColors.Background
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(if (speechCapturing) Icons.Rounded.MicOff else Icons.Rounded.Mic, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (speechCapturing) "Listening" else "Talk")
                }
                Column(Modifier.weight(1f)) {
                    Text("Offline Voice (No API Key)", style = MaterialTheme.typography.labelMedium, color = BhavyamColors.Green)
                    Text(
                        lastReply.take(80),
                        style = MaterialTheme.typography.bodySmall,
                        color = BhavyamColors.IceWhite,
                        maxLines = 2
                    )
                }
            }
        }

        // Merged v2.6.0 Quick Strip: Coins/Level, Exam Countdown, Study Groups & Journal/Backup
        Card(
            colors = CardDefaults.cardColors(containerColor = BhavyamColors.Surface),
            border = BorderStroke(1.dp, BhavyamColors.Amber.copy(alpha = 0.45f)),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Lv$rewLevel · ${state.coins} Coins", color = BhavyamColors.Amber, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Text(
                        when {
                            examDaysLeft == null -> "No exam date set"
                            examDaysLeft > 0 -> "Exam in ${examDaysLeft}d"
                            examDaysLeft == 0L -> "Exam TODAY!"
                            else -> "Exam passed"
                        },
                        color = BhavyamColors.Cyan,
                        fontSize = 12.sp
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onOpenStudyGroups, modifier = Modifier.weight(1f)) {
                        Text("Study Groups", fontSize = 12.sp)
                    }
                    OutlinedButton(onClick = onOpenJournalBackup, modifier = Modifier.weight(1f)) {
                        Text("Journal & Backup", fontSize = 12.sp)
                    }
                }
            }
        }

        // Merged v2.6.0 Deep Work Stopwatch (credits real minutes + coins!) & Pomodoro / Exam 3h
        Card(
            colors = CardDefaults.cardColors(containerColor = BhavyamColors.Surface),
            border = BorderStroke(1.dp, BhavyamColors.Green.copy(alpha = 0.4f)),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Deep Work Stopwatch", style = MaterialTheme.typography.titleMedium, color = BhavyamColors.IceWhite)
                    Text(FocusBlockEngine.formatTimerFullHms(stopwatchSec), fontWeight = FontWeight.Bold, color = BhavyamColors.Green)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { stopwatchRunning = !stopwatchRunning }, modifier = Modifier.weight(1f)) {
                        Text(if (stopwatchRunning) "Pause" else "Start")
                    }
                    OutlinedButton(enabled = stopwatchSec >= 60, onClick = {
                        val mins = stopwatchSec / 60
                        stopwatchRunning = false
                        stopwatchSec = 0
                        saveAndRefresh(RewardsEngine.creditStudyMinutes(state, mins, selectedSubject))
                        android.widget.Toast.makeText(context, "Saved +$mins min & +$mins coins!", android.widget.Toast.LENGTH_SHORT).show()
                    }, modifier = Modifier.weight(1f)) {
                        Text("Save (${stopwatchSec / 60}m)")
                    }
                }
                if (!state.activeSessionRunning) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = selectedMinutes == 25, onClick = { selectedMinutes = 25; remainingSec = 25 * 60 }, label = { Text("Pomodoro 25/5", fontSize = 11.sp) })
                        FilterChip(selected = selectedMinutes == 50, onClick = { selectedMinutes = 50; remainingSec = 50 * 60 }, label = { Text("Pomodoro 50/10", fontSize = 11.sp) })
                        FilterChip(selected = selectedMinutes == 180, onClick = { selectedMinutes = 180; remainingSec = 180 * 60 }, label = { Text("Exam 3h", fontSize = 11.sp) })
                    }
                }
            }
        }

        // Merged v2.6.0 Procedural Ambient Focus Sounds (AudioFocus call-pause!) + 528Hz Test Chime
        Card(
            colors = CardDefaults.cardColors(containerColor = BhavyamColors.Surface),
            border = BorderStroke(1.dp, BhavyamColors.Border),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Ambient Focus Sound (Auto-pauses on calls)", style = MaterialTheme.typography.labelLarge, color = BhavyamColors.IceWhite)
                    TextButton(onClick = { soundEngine.playTestChime() }) { Text("Test Chime", fontSize = 11.sp, color = BhavyamColors.Cyan) }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(
                        FocusAudioPreset.SILENCE to "Off",
                        FocusAudioPreset.RAIN_WASH to "Rain",
                        FocusAudioPreset.THUNDERSTORM to "Storm",
                        FocusAudioPreset.BROWN_NOISE to "Brown",
                        FocusAudioPreset.WHITE_NOISE to "White",
                        FocusAudioPreset.LOFI_HUM to "Lo-Fi",
                        FocusAudioPreset.BINAURAL_40HZ to "40Hz"
                    ).forEach { (preset, label) ->
                        FilterChip(
                            selected = activeSound == preset,
                            onClick = {
                                activeSound = preset
                                if (preset == FocusAudioPreset.SILENCE) soundEngine.stop()
                                else soundEngine.start(preset, state.soundVolume)
                            },
                            label = { Text(label, fontSize = 11.sp) }
                        )
                    }
                }
                androidx.compose.material3.Slider(
                    value = state.soundVolume,
                    onValueChange = { vol ->
                        soundEngine.setVolume(vol)
                        saveAndRefresh(state.copy(soundVolume = vol))
                    },
                    valueRange = 0.05f..0.95f
                )
            }
        }

        Spacer(Modifier.height(12.dp))
    }
}

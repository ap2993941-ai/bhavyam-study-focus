package com.bhavyam.assistant.focus

import android.app.DatePickerDialog
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Warning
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.bhavyam.assistant.R
import com.bhavyam.assistant.avie.BhavyamColors
import com.bhavyam.assistant.control.BhavyamAccessibilityService
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Merged v2.6.0 Compose UI Screens from Bhavyam-v10 (ShortsGuard v3.1.0):
 * 1. StudyConsistencyHeatmap28 — 28-day Canvas study consistency grid
 * 2. MergedRewardsSection — Single AGENTS.md Rewards System (Coins, Level, Challenges, 5 Badges, +5m Redeem, Custom Prizes, History)
 * 3. StudyGroupsScreen — Encrypted Firebase Study Groups + Test Connection + Create/Join/Leave + Live Leaderboard
 * 4. JournalAndExamScreen — Exam Countdown DatePicker, Study Journal, Custom Subjects, Study Apps Allowlist, Backup/Restore JSON & 30-day CSV Export
 * 5. DiagnosticsAndPrivacyScreen — Phone Self-Test, Permission Fixers, Test Chime, Test Notification, In-App Privacy Policy Viewer
 */

@Composable
fun StudyConsistencyHeatmap28(
    dailyStats: List<FocusDailyStat>,
    dailyGoalMinutes: Int,
    today: LocalDate = LocalDate.now()
) {
    val byDate = remember(dailyStats) { dailyStats.associateBy { it.dateIso } }
    val dates = remember(today) { (27 downTo 0).map { today.minusDays(it.toLong()) } }

    Card(
        colors = CardDefaults.cardColors(containerColor = BhavyamColors.Surface),
        border = BorderStroke(1.dp, BhavyamColors.Border),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("28-Day Study Consistency", style = MaterialTheme.typography.titleMedium, color = BhavyamColors.IceWhite)
                Text("Goal: ${dailyGoalMinutes}m/day", style = MaterialTheme.typography.bodySmall, color = BhavyamColors.Green)
            }
            Canvas(modifier = Modifier.fillMaxWidth().height(92.dp)) {
                val cols = 7
                val rows = 4
                val gap = 6.dp.toPx()
                val cellW = (size.width - gap * (cols - 1)) / cols
                val cellH = (size.height - gap * (rows - 1)) / rows
                dates.forEachIndexed { idx, d ->
                    val r = idx / cols
                    val c = idx % cols
                    val mins = byDate[d.toString()]?.focusMinutes ?: 0
                    val ratio = if (dailyGoalMinutes > 0) mins.toFloat() / dailyGoalMinutes.toFloat() else 0f
                    val color = when {
                        mins <= 0 -> Color(0xFF1A222D)
                        ratio < 0.35f -> Color(0xFF14532D)
                        ratio < 0.75f -> Color(0xFF15803D)
                        ratio < 1f -> Color(0xFF22C55E)
                        else -> Color(0xFF4ADE80)
                    }
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(c * (cellW + gap), r * (cellH + gap)),
                        size = Size(cellW, cellH),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("4 weeks ago", fontSize = 10.sp, color = BhavyamColors.Muted)
                Text("Dark = 0m · Bright Green = Goal Met", fontSize = 10.sp, color = BhavyamColors.Muted)
                Text("Today", fontSize = 10.sp, color = BhavyamColors.Cyan)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MergedRewardsSection(
    state: FocusConfigState,
    onSave: (FocusConfigState) -> Unit
) {
    val context = LocalContext.current
    val today = LocalDate.now()
    val todayIso = today.toString()
    val level = RewardsEngine.levelForMinutes(state.totalStudyMinutes)
    val levelProg = RewardsEngine.levelProgress(state.totalStudyMinutes)
    val todayMin = RewardsEngine.todayFocusMinutes(state, todayIso)
    val weekMin = RewardsEngine.weeklyFocusMinutes(state, today)
    val unlocked = remember(state.totalStudyMinutes) { RewardsEngine.unlockedBadges(state.totalStudyMinutes).map { it.key }.toSet() }
    var newPrize by remember { mutableStateOf("") }
    val strictOrFocus = state.activeSessionRunning || FocusBlockEngine.isStrictSessionActive(state)

    Card(
        colors = CardDefaults.cardColors(containerColor = BhavyamColors.Surface),
        border = BorderStroke(1.dp, BhavyamColors.Amber.copy(alpha = 0.6f)),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.EmojiEvents, null, tint = BhavyamColors.Amber)
                    Column {
                        Text("Rewards & Badges", style = MaterialTheme.typography.titleMedium, color = BhavyamColors.IceWhite, fontWeight = FontWeight.Bold)
                        Text("Level $level · ${state.totalStudyMinutes} total study min · Best streak ${state.bestStreak}d", style = MaterialTheme.typography.bodySmall, color = BhavyamColors.Muted)
                    }
                }
                Surface(color = BhavyamColors.AmberSoft, shape = RoundedCornerShape(12.dp)) {
                    Text("${state.coins} Coins", color = BhavyamColors.Amber, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp), fontSize = 13.sp)
                }
            }
            LinearProgressIndicator(progress = { levelProg }, color = BhavyamColors.Amber, trackColor = BhavyamColors.SurfaceElevated, modifier = Modifier.fillMaxWidth().height(7.dp))
            Text("1 coin/min + daily goal bonus (100 + streak×5)", fontSize = 11.sp, color = BhavyamColors.Cyan)

            // Daily & Weekly Challenges
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val dailyKey = "daily_ch:$todayIso"
                val dailyClaimed = dailyKey in state.claimedRewards
                Card(colors = CardDefaults.cardColors(containerColor = BhavyamColors.SurfaceElevated), shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f)) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Daily Challenge", fontSize = 11.sp, color = BhavyamColors.IceWhite, fontWeight = FontWeight.SemiBold)
                        Text("$todayMin / ${RewardsEngine.DAILY_CHALLENGE_MINUTES}m → +${RewardsEngine.DAILY_CHALLENGE_COINS}", fontSize = 10.sp, color = BhavyamColors.Amber)
                        Button(
                            enabled = !dailyClaimed && todayMin >= RewardsEngine.DAILY_CHALLENGE_MINUTES,
                            onClick = {
                                val (next, msg) = RewardsEngine.claimDailyChallenge(state, todayIso)
                                onSave(next)
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.fillMaxWidth().height(34.dp)
                        ) { Text(if (dailyClaimed) "Claimed" else "Claim", fontSize = 11.sp) }
                    }
                }
                val weekBucket = today.toEpochDay() / 7L
                val weekClaimed = "weekly_ch:$weekBucket" in state.claimedRewards
                Card(colors = CardDefaults.cardColors(containerColor = BhavyamColors.SurfaceElevated), shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f)) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Weekly Challenge", fontSize = 11.sp, color = BhavyamColors.IceWhite, fontWeight = FontWeight.SemiBold)
                        Text("$weekMin / ${RewardsEngine.WEEKLY_CHALLENGE_MINUTES}m → +${RewardsEngine.WEEKLY_CHALLENGE_COINS}", fontSize = 10.sp, color = BhavyamColors.Green)
                        Button(
                            enabled = !weekClaimed && weekMin >= RewardsEngine.WEEKLY_CHALLENGE_MINUTES,
                            onClick = {
                                val (next, msg) = RewardsEngine.claimWeeklyChallenge(state, today)
                                onSave(next)
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.fillMaxWidth().height(34.dp)
                        ) { Text(if (weekClaimed) "Claimed" else "Claim", fontSize = 11.sp) }
                    }
                }
            }

            // 5 Badges
            Text("Badges (5 Tiers)", style = MaterialTheme.typography.labelMedium, color = BhavyamColors.IceWhite)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                RewardsEngine.allBadges.forEach { badge ->
                    val earned = badge.key in unlocked
                    Surface(
                        color = if (earned) BhavyamColors.Green.copy(alpha = 0.2f) else BhavyamColors.SurfaceElevated,
                        border = BorderStroke(1.dp, if (earned) BhavyamColors.Green else BhavyamColors.Border),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            badge.display,
                            fontSize = 11.sp,
                            color = if (earned) BhavyamColors.Green else BhavyamColors.Muted,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // +5 min Shorts/Reels Redeem (200 coins, max 2/day, locked in Focus/Strict)
            val usedRedeem = if (state.redeemCountDateIso == todayIso) state.redeemCountToday else 0
            OutlinedButton(
                enabled = !strictOrFocus && state.coins >= RewardsEngine.SHORT_FORM_REDEEM_COST && usedRedeem < RewardsEngine.SHORT_FORM_REDEEM_MAX_PER_DAY,
                onClick = {
                    val (next, msg) = RewardsEngine.redeemShortFormBonus(state, ShortFormTargets.YT_SHORTS, todayIso)
                    onSave(next)
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    if (strictOrFocus) "Redeem +5m Shorts (Locked during Focus/Strict)"
                    else "Redeem +5m Shorts (${RewardsEngine.SHORT_FORM_REDEEM_COST} coins · $usedRedeem/2 used)",
                    fontSize = 12.sp
                )
            }

            // Custom Prizes (500 coins)
            Text("Custom Rewards (${RewardsEngine.CUSTOM_PRIZE_COST} coins)", style = MaterialTheme.typography.labelMedium, color = BhavyamColors.IceWhite)
            state.customPrizes.forEach { prize ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(prize, style = MaterialTheme.typography.bodySmall, color = BhavyamColors.IceWhite, modifier = Modifier.weight(1f))
                    Button(
                        enabled = state.coins >= RewardsEngine.CUSTOM_PRIZE_COST,
                        onClick = {
                            val (next, msg) = RewardsEngine.redeemCustomPrize(state, prize, todayIso)
                            onSave(next)
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.height(32.dp)
                    ) { Text("Redeem", fontSize = 11.sp) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = newPrize,
                    onValueChange = { newPrize = it },
                    placeholder = { Text("Add custom reward...") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(onClick = {
                    val clean = newPrize.trim().take(48)
                    if (clean.isNotEmpty()) {
                        onSave(state.copy(customPrizes = (state.customPrizes + clean).distinct().take(12)))
                        newPrize = ""
                    }
                }) { Text("Add") }
            }

            // Reward History
            if (state.rewardHistory.isNotEmpty()) {
                Text("Recent Reward History", style = MaterialTheme.typography.labelMedium, color = BhavyamColors.Muted)
                state.rewardHistory.take(6).forEach { line ->
                    Text("• $line", fontSize = 11.sp, color = BhavyamColors.IceWhite)
                }
            }
        }
    }
}

@Composable
fun StudyGroupsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { FocusPreferencesStore(context) }
    val version by FocusPreferencesStore.stateVersionFlow.collectAsState()
    val state by remember(version) { mutableStateOf(store.load()) }
    val client = remember { FirebaseStudyGroupClient(context) }
    var cfg by remember { mutableStateOf(client.loadConfig()) }
    var apiKeyText by remember { mutableStateOf(cfg.apiKey) }
    var dbUrlText by remember { mutableStateOf(cfg.dbUrl) }
    var nameText by remember { mutableStateOf(cfg.displayName) }
    var joinCode by remember { mutableStateOf(cfg.groupCode) }
    var statusMsg by remember { mutableStateOf("Optional Firebase Realtime Database (Zero SDK · Keystore AES-256-GCM)") }
    var members by remember { mutableStateOf<List<StudyGroupMember>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }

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
                Text("Study Groups", style = MaterialTheme.typography.headlineSmall, color = BhavyamColors.IceWhite)
                Text("Encrypted Firebase Sync · Invite Friends · LIVE Status", style = MaterialTheme.typography.bodySmall, color = BhavyamColors.Cyan)
            }
        }

        Surface(color = BhavyamColors.Surface, border = BorderStroke(1.dp, BhavyamColors.Border), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
            Text(statusMsg, style = MaterialTheme.typography.bodySmall, color = BhavyamColors.Amber, modifier = Modifier.padding(12.dp))
        }

        // Firebase Setup Card
        Card(colors = CardDefaults.cardColors(containerColor = BhavyamColors.Surface), border = BorderStroke(1.dp, BhavyamColors.Cyan.copy(alpha = 0.45f)), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("1. Firebase Setup (Optional)", style = MaterialTheme.typography.titleMedium, color = BhavyamColors.IceWhite)
                Text("Enable Anonymous Auth & paste database.rules.json in Firebase Console. Stored encrypted in Android Keystore.", style = MaterialTheme.typography.bodySmall, color = BhavyamColors.Muted)
                OutlinedTextField(value = nameText, onValueChange = { nameText = it.take(20) }, label = { Text("Your Display Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = apiKeyText, onValueChange = { apiKeyText = it }, label = { Text("Firebase Web API Key") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = dbUrlText, onValueChange = { dbUrlText = it }, label = { Text("HTTPS Realtime DB URL") }, placeholder = { Text("https://your-project-default-rtdb.firebaseio.com") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        val res = client.saveConfig(FirebaseGroupConfig(apiKeyText, dbUrlText, joinCode, nameText))
                        cfg = client.loadConfig()
                        statusMsg = res.message
                    }, modifier = Modifier.weight(1f)) { Text("Save Securely") }
                    OutlinedButton(enabled = !busy, onClick = {
                        busy = true
                        scope.launch {
                            client.saveConfig(FirebaseGroupConfig(apiKeyText, dbUrlText, joinCode, nameText))
                            val res = client.testConnection()
                            statusMsg = res.message
                            busy = false
                        }
                    }, modifier = Modifier.weight(1f)) { Text("Test Connection") }
                }
            }
        }

        // Create / Join Group Card
        Card(colors = CardDefaults.cardColors(containerColor = BhavyamColors.Surface), border = BorderStroke(1.dp, BhavyamColors.Green.copy(alpha = 0.45f)), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("2. Create or Join Group", style = MaterialTheme.typography.titleMedium, color = BhavyamColors.IceWhite)
                OutlinedTextField(
                    value = joinCode,
                    onValueChange = { joinCode = it.uppercase().filter { ch -> ch.isLetterOrDigit() }.take(8) },
                    label = { Text("8-Char Invite Code") },
                    singleLine = true,
                    trailingIcon = {
                        if (joinCode.length == 8) {
                            IconButton(onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("Group Code", joinCode))
                                Toast.makeText(context, "Copied $joinCode", Toast.LENGTH_SHORT).show()
                            }) { Icon(Icons.Rounded.ContentCopy, "Copy", tint = BhavyamColors.Cyan) }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        val code = FirebaseRulesHelper.generateGroupCode()
                        joinCode = code
                        client.saveConfig(FirebaseGroupConfig(apiKeyText, dbUrlText, code, nameText))
                        cfg = client.loadConfig()
                        statusMsg = "Created group code $code! Share with friends."
                    }, modifier = Modifier.weight(1f)) { Text("Create Group") }
                    Button(enabled = !busy, onClick = {
                        busy = true
                        scope.launch {
                            val saved = client.saveConfig(FirebaseGroupConfig(apiKeyText, dbUrlText, joinCode, nameText))
                            if (!saved.ok) {
                                statusMsg = saved.message
                            } else {
                                val res = client.syncAndFetchLeaderboard(state, force = true)
                                statusMsg = res.message
                                res.data?.let { members = it }
                            }
                            busy = false
                        }
                    }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Sync & Join")
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        client.leaveGroup()
                        joinCode = ""
                        members = emptyList()
                        statusMsg = "Left group."
                    }, modifier = Modifier.weight(1f)) { Text("Leave Group") }
                    OutlinedButton(onClick = {
                        client.disconnectAll()
                        apiKeyText = ""; dbUrlText = ""; joinCode = ""; members = emptyList()
                        statusMsg = "Disconnected & cleared encrypted credentials."
                    }, modifier = Modifier.weight(1f)) { Text("Disconnect", color = BhavyamColors.OpticalRed) }
                }
            }
        }

        // Leaderboard
        Card(colors = CardDefaults.cardColors(containerColor = BhavyamColors.Surface), border = BorderStroke(1.dp, BhavyamColors.Border), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Groups, null, tint = BhavyamColors.Cyan)
                    Text("Live Leaderboard (${members.size})", style = MaterialTheme.typography.titleMedium, color = BhavyamColors.IceWhite)
                }
                if (members.isEmpty()) {
                    Text("No synced members yet. Configure Firebase above and tap Sync & Join.", style = MaterialTheme.typography.bodySmall, color = BhavyamColors.Muted)
                } else {
                    val now = System.currentTimeMillis()
                    members.forEachIndexed { idx, m ->
                        val isLive = m.untilMs > now
                        Row(
                            Modifier.fillMaxWidth().background(BhavyamColors.SurfaceElevated, RoundedCornerShape(10.dp)).padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("#${idx + 1}", fontWeight = FontWeight.Bold, color = BhavyamColors.Amber)
                                Box(Modifier.size(8.dp).background(if (isLive) BhavyamColors.Green else BhavyamColors.Muted, CircleShape))
                                Column {
                                    Text("${m.name}${if (m.isSelf) " (You)" else ""}", color = BhavyamColors.IceWhite, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                    Text("Lv${m.level} · ${m.streak}d streak · ${m.subject}${if (isLive) " · LIVE" else ""}", color = if (isLive) BhavyamColors.Green else BhavyamColors.Muted, fontSize = 11.sp)
                                }
                            }
                            Text("${m.minutes}m", color = BhavyamColors.Cyan, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JournalAndExamScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val store = remember { FocusPreferencesStore(context) }
    val version by FocusPreferencesStore.stateVersionFlow.collectAsState()
    var state by remember(version) { mutableStateOf(store.load()) }
    var journalText by remember { mutableStateOf("") }
    var customSubjText by remember { mutableStateOf("") }
    var backupInput by remember { mutableStateOf("") }
    var appSearch by remember { mutableStateOf("") }

    fun save(next: FocusConfigState) {
        state = next
        store.save(next)
        FocusWidgetProvider.updateAll(context)
    }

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

    val today = LocalDate.now()
    val daysLeft = if (state.examDayEpoch > 0L) ChronoUnit.DAYS.between(today, LocalDate.ofEpochDay(state.examDayEpoch)) else null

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
                Text("Exam, Journal & Backup", style = MaterialTheme.typography.headlineSmall, color = BhavyamColors.IceWhite)
                Text("Study Apps Allowlist · Custom Subjects · JSON Backup · CSV Export", style = MaterialTheme.typography.bodySmall, color = BhavyamColors.Green)
            }
        }

        // Exam Countdown Card
        Card(colors = CardDefaults.cardColors(containerColor = BhavyamColors.Surface), border = BorderStroke(1.dp, BhavyamColors.Amber.copy(alpha = 0.5f)), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Exam Countdown", style = MaterialTheme.typography.titleMedium, color = BhavyamColors.IceWhite)
                Text(
                    when {
                        daysLeft == null -> "No exam date set yet."
                        daysLeft > 0 -> "$daysLeft days remaining until ${LocalDate.ofEpochDay(state.examDayEpoch)}"
                        daysLeft == 0L -> "Exam Day is TODAY! Best of luck!"
                        else -> "Exam date passed (${LocalDate.ofEpochDay(state.examDayEpoch)})"
                    },
                    style = MaterialTheme.typography.titleLarge,
                    color = BhavyamColors.Amber,
                    fontWeight = FontWeight.Bold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        val init = if (state.examDayEpoch > 0L) LocalDate.ofEpochDay(state.examDayEpoch) else today.plusDays(30)
                        DatePickerDialog(context, { _, y, m, d ->
                            save(state.copy(examDayEpoch = LocalDate.of(y, m + 1, d).toEpochDay()))
                        }, init.year, init.monthValue - 1, init.dayOfMonth).show()
                    }) { Text("Pick Exam Date") }
                    if (state.examDayEpoch > 0L) {
                        OutlinedButton(onClick = { save(state.copy(examDayEpoch = 0L)) }) { Text("Clear") }
                    }
                }
            }
        }

        // Study Journal ("Aaj kya padha?")
        Card(colors = CardDefaults.cardColors(containerColor = BhavyamColors.Surface), border = BorderStroke(1.dp, BhavyamColors.Cyan.copy(alpha = 0.45f)), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Study Journal (Aaj kya padha?)", style = MaterialTheme.typography.titleMedium, color = BhavyamColors.IceWhite)
                OutlinedTextField(
                    value = journalText,
                    onValueChange = { journalText = it },
                    placeholder = { Text("Aaj maine DSA Trees aur Physics Optics revise kiya...") },
                    modifier = Modifier.fillMaxWidth()
                )
                Button(onClick = {
                    val clean = journalText.trim()
                    if (clean.isNotEmpty()) {
                        save(state.copy(journalEntries = (listOf("$today · $clean") + state.journalEntries).take(60)))
                        journalText = ""
                        Toast.makeText(context, "Saved to journal!", Toast.LENGTH_SHORT).show()
                    }
                }) { Text("Save Journal Entry") }
                state.journalEntries.take(8).forEach { entry ->
                    Text("• $entry", style = MaterialTheme.typography.bodySmall, color = BhavyamColors.IceWhite)
                }
            }
        }

        // Custom Subjects
        Card(colors = CardDefaults.cardColors(containerColor = BhavyamColors.Surface), border = BorderStroke(1.dp, BhavyamColors.Border), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Custom Study Subjects", style = MaterialTheme.typography.titleMedium, color = BhavyamColors.IceWhite)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = customSubjText, onValueChange = { customSubjText = it.take(24) }, placeholder = { Text("e.g. Organic Chem") }, singleLine = true, modifier = Modifier.weight(1f))
                    Button(onClick = {
                        val s = customSubjText.trim()
                        if (s.isNotEmpty()) {
                            save(state.copy(customSubjects = state.customSubjects + s))
                            customSubjText = ""
                        }
                    }) { Text("Add") }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    state.customSubjects.sorted().forEach { s ->
                        FilterChip(selected = true, onClick = { save(state.copy(customSubjects = state.customSubjects - s)) }, label = { Text("$s ×") })
                    }
                }
            }
        }

        // Study Apps Allowlist ("Study apps chuno" — allowed even in Block ALL mode!)
        Card(colors = CardDefaults.cardColors(containerColor = BhavyamColors.Surface), border = BorderStroke(1.dp, BhavyamColors.Green.copy(alpha = 0.5f)), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Study apps chuno (Allowed even in Block ALL)", style = MaterialTheme.typography.titleMedium, color = BhavyamColors.Green)
                OutlinedTextField(value = appSearch, onValueChange = { appSearch = it }, label = { Text("Search apps") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                val filtered = installedApps.filter { appSearch.isBlank() || it.second.lowercase().contains(appSearch.lowercase()) }.take(12)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    filtered.forEach { (pkg, label) ->
                        val picked = pkg in state.studyApps
                        FilterChip(
                            selected = picked,
                            onClick = {
                                val next = if (picked) state.studyApps - pkg else state.studyApps + pkg
                                save(state.copy(studyApps = next))
                            },
                            label = { Text(label.take(16), fontSize = 11.sp) }
                        )
                    }
                }
            }
        }

        // Backup & Restore JSON + 30-Day CSV Export
        Card(colors = CardDefaults.cardColors(containerColor = BhavyamColors.Surface), border = BorderStroke(1.dp, BhavyamColors.Cyan.copy(alpha = 0.5f)), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Backup, Restore & 30-Day CSV Report", style = MaterialTheme.typography.titleMedium, color = BhavyamColors.IceWhite)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        val json = FocusBackupCodec.exportBackupJson(state)
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("BHAVYAM Backup JSON", json))
                        runCatching {
                            context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, json)
                                putExtra(Intent.EXTRA_SUBJECT, "BHAVYAM Backup JSON")
                            }, "Share Backup JSON"))
                        }
                        Toast.makeText(context, "Backup copied & ready to share!", Toast.LENGTH_SHORT).show()
                    }, modifier = Modifier.weight(1f)) { Text("Export JSON") }
                    OutlinedButton(onClick = {
                        val csv = FocusBackupCodec.exportCsvReport(state, 30, today)
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("BHAVYAM 30d CSV", csv))
                        runCatching {
                            context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                                type = "text/csv"
                                putExtra(Intent.EXTRA_TEXT, csv)
                                putExtra(Intent.EXTRA_SUBJECT, "BHAVYAM 30-Day Study Report.csv")
                            }, "Share 30-Day CSV"))
                        }
                        Toast.makeText(context, "30-day CSV copied & ready to share!", Toast.LENGTH_SHORT).show()
                    }, modifier = Modifier.weight(1f)) { Text("Export CSV") }
                }
                OutlinedTextField(
                    value = backupInput,
                    onValueChange = { backupInput = it },
                    placeholder = { Text("Paste backup JSON here to restore...") },
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(onClick = {
                    val (restored, msg) = FocusBackupCodec.importBackupJson(state, backupInput)
                    save(restored)
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                    if (msg.startsWith("Backup restored")) backupInput = ""
                }, modifier = Modifier.fillMaxWidth()) { Text("Restore Backup JSON") }
            }
        }
        Spacer(Modifier.height(14.dp))
    }
}

@Composable
fun DiagnosticsAndPrivacyScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val sound = remember { FocusSoundEngine(context) }
    val accOn = BhavyamAccessibilityService.connectedFlow.collectAsState().value
    val overlayOn = Settings.canDrawOverlays(context)
    val usageOn = FocusScreenTimeHelper.hasUsageAccess(context)
    val adminOn = FocusDeviceAdminReceiver.isEnabled(context)
    val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
    val batteryFree = pm?.isIgnoringBatteryOptimizations(context.packageName) ?: false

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
                Text("Diagnostics & Privacy Policy", style = MaterialTheme.typography.headlineSmall, color = BhavyamColors.IceWhite)
                Text("Self-Test Audio/Notification · Permission Status · Play Store Disclosure", style = MaterialTheme.typography.bodySmall, color = BhavyamColors.Cyan)
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = BhavyamColors.Surface), border = BorderStroke(1.dp, BhavyamColors.Border), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Phone Health Check", style = MaterialTheme.typography.titleMedium, color = BhavyamColors.IceWhite)
                DiagLine("Accessibility Blocker", accOn) { runCatching { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
                DiagLine("Display Over Other Apps", overlayOn) { runCatching { context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
                DiagLine("Usage Stats Access", usageOn) { runCatching { context.startActivity(FocusScreenTimeHelper.openUsageAccessSettingsIntent().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
                DiagLine("Battery Unrestricted", batteryFree) { runCatching { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
                DiagLine("Uninstall Protection (Optional)", adminOn) { runCatching { context.startActivity(FocusDeviceAdminReceiver.requestActivationIntent(context)) } }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = BhavyamColors.Surface), border = BorderStroke(1.dp, BhavyamColors.Green.copy(alpha = 0.5f)), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Hardware Self-Tests", style = MaterialTheme.typography.titleMedium, color = BhavyamColors.IceWhite)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        sound.playTestChime()
                        Toast.makeText(context, "Playing 528Hz chime!", Toast.LENGTH_SHORT).show()
                    }, modifier = Modifier.weight(1f)) { Text("Test Sound Chime") }
                    OutlinedButton(onClick = {
                        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            nm.createNotificationChannel(NotificationChannel("bhavyam_test", "Diagnostics Test", NotificationManager.IMPORTANCE_DEFAULT))
                        }
                        val note = NotificationCompat.Builder(context, "bhavyam_test")
                            .setSmallIcon(R.drawable.ic_bhavyam_mono)
                            .setContentTitle("BHAVYAM Self-Test OK")
                            .setContentText("Local notifications are working cleanly on this phone!")
                            .setAutoCancel(true)
                            .build()
                        runCatching { nm.notify(7777, note) }
                    }, modifier = Modifier.weight(1f)) { Text("Test Notification") }
                }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = BhavyamColors.Surface), border = BorderStroke(1.dp, BhavyamColors.Cyan.copy(alpha = 0.4f)), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Privacy Policy & Play Store Disclosure", style = MaterialTheme.typography.titleMedium, color = BhavyamColors.Cyan)
                Text(
                    "• 100% Local-First: No ads, no tracking SDKs, no subscriptions, no VPN.\n" +
                        "• AccessibilityService (isAccessibilityTool=\"false\"): Used strictly after your consent to detect blocked apps, Shorts/Reels, and browser URLs on-device.\n" +
                        "• NEVER reads passwords, OTPs, banking/UPI apps, or uploads screen content.\n" +
                        "• Phone calls, emergency dialers, permission dialogs, and Android Settings ALWAYS remain accessible.\n" +
                        "• Optional Firebase Study Groups: Disabled until you configure your own Web API Key & HTTPS DB URL (encrypted in Android Keystore AES-256-GCM).\n" +
                        "• Data Deletion: Clearing app storage or uninstalling deletes all local data immediately.",
                    style = MaterialTheme.typography.bodySmall,
                    color = BhavyamColors.IceWhite
                )
            }
        }
        Spacer(Modifier.height(14.dp))
    }
}

@Composable
private fun DiagLine(label: String, ok: Boolean, onFix: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
            Icon(if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.Warning, null, tint = if (ok) BhavyamColors.Green else BhavyamColors.Amber, modifier = Modifier.size(18.dp))
            Text(label, style = MaterialTheme.typography.bodyMedium, color = BhavyamColors.IceWhite)
        }
        if (!ok) OutlinedButton(onClick = onFix, modifier = Modifier.height(34.dp)) { Text("Fix", fontSize = 11.sp) }
        else Text("OK", color = BhavyamColors.Green, fontWeight = FontWeight.Bold, fontSize = 12.sp)
    }
}

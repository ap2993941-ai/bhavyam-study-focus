package com.bhavyam.assistant.focus

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bhavyam.assistant.BhavyamApp
import com.bhavyam.assistant.avie.BhavyamColors
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Full Analytics Dashboard (100% local Room + UsageStatsManager, zero cloud, zero PRO):
 * Top tabs: Screen Time | App Launches | Browsing Time | Screen Unlocks | Usage Timeline
 * - Total Screen Time card with 7-day bar chart
 * - Usage Overview list: per-app icon, name, usage time, progress bar, 3-dot menu
 */
@Composable
fun FocusStatsScreen(
    onOpenFocusSuite: () -> Unit
) {
    val context = LocalContext.current
    val app = context.applicationContext as? BhavyamApp
    val store = remember { FocusPreferencesStore(context) }
    val version by FocusPreferencesStore.stateVersionFlow.collectAsState()
    var state by remember(version) { mutableStateOf(store.load()) }

    val today = LocalDate.now()
    val todayIso = today.toString()
    val eventsFlow = remember(app, todayIso) {
        app?.database?.dao()?.observeUsageEventsForDate(todayIso)
    }
    val todayEvents by (eventsFlow?.collectAsState(initial = emptyList())
        ?: remember { mutableStateOf(emptyList()) })

    var tab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Screen Time", "App Launches", "Browsing Time", "Screen Unlocks", "Usage Timeline")

    val hasUsage = remember { FocusScreenTimeHelper.hasUsageAccess(context) }
    val usageMap = remember(hasUsage, version) {
        if (hasUsage) FocusScreenTimeHelper.queryTodayAppMinutes(context) else emptyMap()
    }
    val totalScreenMin = usageMap.values.sum()
    val browsingMin = usageMap.entries
        .filter { it.key in FocusBlockEngine.monitoredBrowserPackages }
        .sumOf { it.value }
    val launchEvents = remember(todayEvents) { todayEvents.filter { it.eventType == "APP_LAUNCH" } }
    val unlockEvents = remember(todayEvents) { todayEvents.filter { it.eventType == "SCREEN_UNLOCK" } }
    val browsingHits = remember(todayEvents) { todayEvents.filter { it.eventType == "BROWSING_HIT" } }
    val last7Dates = remember(today) { (6 downTo 0).map { today.minusDays(it.toLong()) } }
    val last7Focus = remember(state.dailyStats, last7Dates) {
        last7Dates.map { d -> d to (state.dailyStats.find { it.dateIso == d.toString() }?.focusMinutes ?: 0) }
    }
    val streak = remember(state.dailyStats) { FocusBlockEngine.computeStreakDays(state.dailyStats, today) }
    val rank = remember(state.xpPoints) { FocusPlusEngine.rankForXp(state.xpPoints) }
    val totalBlocked = state.dailyStats.sumOf { it.blockedAttempts }
    val strictActive = FocusBlockEngine.isStrictSessionActive(state)

    fun save(next: FocusConfigState) {
        state = next
        store.save(next)
        FocusWidgetProvider.updateAll(context)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BhavyamColors.Background)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val rewLevel = RewardsEngine.levelForMinutes(state.totalStudyMinutes)
            Column {
                Text("Analytics & Rewards", style = MaterialTheme.typography.headlineMedium, color = BhavyamColors.IceWhite)
                Text("Streak ${streak}d · Lv$rewLevel · ${state.coins} Coins · Local Room", style = MaterialTheme.typography.bodySmall, color = BhavyamColors.Cyan)
            }
            OutlinedButton(onClick = onOpenFocusSuite) { Text("Plan", fontSize = 11.sp) }
        }

        ScrollableTabRow(
            selectedTabIndex = tab,
            containerColor = BhavyamColors.Surface,
            contentColor = BhavyamColors.Cyan,
            edgePadding = 8.dp
        ) {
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
            if (!hasUsage && (tab == 0 || tab == 2)) {
                Card(colors = CardDefaults.cardColors(containerColor = BhavyamColors.AmberSoft), border = BorderStroke(1.dp, BhavyamColors.Amber), shape = RoundedCornerShape(14.dp)) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Usage Access needed for exact app minutes", style = MaterialTheme.typography.titleMedium, color = BhavyamColors.Amber)
                        OutlinedButton(onClick = { runCatching { context.startActivity(FocusScreenTimeHelper.openUsageAccessSettingsIntent().addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) } }) {
                            Text("Grant Usage Access")
                        }
                    }
                }
            }

            when (tab) {
                // 0: Screen Time + Bar Chart + Usage Overview w/ 3-dot menu
                0 -> {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        AnalyticsKpi("Total Screen Time", FocusBlockEngine.formatLimitMinutes(totalScreenMin), "Today (UsageStats)", BhavyamColors.Cyan, Modifier.weight(1f))
                        AnalyticsKpi("Focus / Blocked", "${state.dailyStats.find { it.dateIso == todayIso }?.focusMinutes ?: 0}m", "$totalBlocked blocked hits", BhavyamColors.Green, Modifier.weight(1f))
                    }

                    // 7-day Focus Bar Chart
                    Card(colors = CardDefaults.cardColors(containerColor = BhavyamColors.Surface), border = BorderStroke(1.dp, BhavyamColors.Border), shape = RoundedCornerShape(16.dp)) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Focus Time Trend (Last 7 Days)", style = MaterialTheme.typography.titleMedium, color = BhavyamColors.IceWhite)
                            val maxVal = (last7Focus.maxOfOrNull { it.second } ?: 1).coerceAtLeast(30)
                            Row(
                                modifier = Modifier.fillMaxWidth().height(106.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.Bottom
                            ) {
                                last7Focus.forEach { (d, mins) ->
                                    val r = (mins.toFloat() / maxVal.toFloat()).coerceIn(0.06f, 1f)
                                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                                        Text("$mins", fontSize = 9.sp, color = BhavyamColors.Muted)
                                        Box(
                                            modifier = Modifier
                                                .padding(vertical = 3.dp)
                                                .height((68 * r).dp)
                                                .background(if (mins > 0) BhavyamColors.Cyan else BhavyamColors.SurfaceElevated, RoundedCornerShape(6.dp))
                                                .padding(horizontal = 11.dp)
                                        )
                                        Text(d.dayOfWeek.name.take(2), fontSize = 10.sp, color = BhavyamColors.IceWhite)
                                    }
                                }
                            }
                        }
                    }

                    // Merged v2.6.0: 28-Day Study Consistency Heatmap & Single AGENTS.md Rewards System
                    StudyConsistencyHeatmap28(
                        dailyStats = state.dailyStats,
                        dailyGoalMinutes = state.dailyFocusGoalMinutes,
                        today = today
                    )
                    MergedRewardsSection(
                        state = state,
                        onSave = { next -> save(next) }
                    )

                    Text("Usage Overview", style = MaterialTheme.typography.titleMedium, color = BhavyamColors.IceWhite)
                    if (usageMap.isEmpty()) {
                        Text("No app usage data yet today.", style = MaterialTheme.typography.bodySmall, color = BhavyamColors.Muted)
                    } else {
                        val maxApp = (usageMap.values.maxOrNull() ?: 1).coerceAtLeast(1)
                        usageMap.entries.take(15).forEach { (pkg, mins) ->
                            UsageAppRow(
                                pkg = pkg,
                                mins = mins,
                                maxMins = maxApp,
                                isBlocked = state.appRules[pkg]?.hardBlocked == true,
                                strictActive = strictActive,
                                onBlock = { label ->
                                    save(state.copy(appRules = state.appRules + (pkg to (state.appRules[pkg] ?: FocusAppRule(pkg, label)).copy(hardBlocked = true))))
                                },
                                onSet30m = { label ->
                                    save(state.copy(appRules = state.appRules + (pkg to (state.appRules[pkg] ?: FocusAppRule(pkg, label)).copy(dailyLimitMinutes = 30, hardBlocked = false))))
                                },
                                onAllow = {
                                    save(state.copy(whitelistPackages = state.whitelistPackages + pkg))
                                },
                                onReset = {
                                    if (!strictActive) save(state.copy(appRules = state.appRules - pkg))
                                }
                            )
                        }
                    }
                }

                // 1: App Launches
                1 -> {
                    val grouped = remember(launchEvents) {
                        launchEvents.groupingBy { it.packageName }.eachCount().toList().sortedByDescending { it.second }
                    }
                    AnalyticsKpi("App Launches Today", "${launchEvents.size}", "Tracked locally in Room", BhavyamColors.Amber, Modifier.fillMaxWidth())
                    if (grouped.isEmpty()) {
                        Text("Enable Accessibility to record live app launches locally.", style = MaterialTheme.typography.bodySmall, color = BhavyamColors.Muted)
                    } else {
                        val maxL = (grouped.maxOfOrNull { it.second } ?: 1).coerceAtLeast(1)
                        grouped.take(15).forEach { (pkg, count) ->
                            Card(colors = CardDefaults.cardColors(containerColor = BhavyamColors.Surface), border = BorderStroke(1.dp, BhavyamColors.Border), shape = RoundedCornerShape(12.dp)) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(pkg.substringAfterLast('.'), style = MaterialTheme.typography.bodyMedium, color = BhavyamColors.IceWhite)
                                        Text("$count launches", style = MaterialTheme.typography.bodySmall, color = BhavyamColors.Amber)
                                    }
                                    LinearProgressIndicator(progress = { count.toFloat() / maxL }, color = BhavyamColors.Amber, modifier = Modifier.fillMaxWidth())
                                }
                            }
                        }
                    }
                }

                // 2: Browsing Time
                2 -> {
                    AnalyticsKpi("Browsing Time Today", FocusBlockEngine.formatLimitMinutes(browsingMin), "Chrome / Samsung Internet / Brave / Edge / Firefox", BhavyamColors.Cyan, Modifier.fillMaxWidth())
                    if (browsingHits.isNotEmpty()) {
                        Text("Detected Browser Activity (Local Room)", style = MaterialTheme.typography.titleMedium, color = BhavyamColors.IceWhite)
                        browsingHits.take(20).forEach { ev ->
                            Card(colors = CardDefaults.cardColors(containerColor = BhavyamColors.Surface), border = BorderStroke(1.dp, BhavyamColors.Border), shape = RoundedCornerShape(12.dp)) {
                                Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(ev.label.ifBlank { ev.packageName }, style = MaterialTheme.typography.bodySmall, color = BhavyamColors.IceWhite, modifier = Modifier.weight(1f))
                                    Text(formatClock(ev.timestampMillis), fontSize = 11.sp, color = BhavyamColors.Muted)
                                }
                            }
                        }
                    } else {
                        Text("No browser hits recorded yet today.", style = MaterialTheme.typography.bodySmall, color = BhavyamColors.Muted)
                    }
                }

                // 3: Screen Unlocks
                3 -> {
                    AnalyticsKpi("Screen Unlocks Today", "${unlockEvents.size}", "Tracked via Accessibility keyguard transitions", BhavyamColors.OpticalRed, Modifier.fillMaxWidth())
                    Text(
                        "Lower unlocks during study hours = deeper concentration. All unlock timestamps stay 100% local on your phone.",
                        style = MaterialTheme.typography.bodySmall,
                        color = BhavyamColors.Muted
                    )
                    unlockEvents.take(20).forEach { ev ->
                        Row(
                            Modifier.fillMaxWidth().background(BhavyamColors.Surface, RoundedCornerShape(10.dp)).padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Unlocked device", style = MaterialTheme.typography.bodySmall, color = BhavyamColors.IceWhite)
                            Text(formatClock(ev.timestampMillis), style = MaterialTheme.typography.bodySmall, color = BhavyamColors.Cyan)
                        }
                    }
                }

                // 4: Usage Timeline
                4 -> {
                    Text("Today's Usage Timeline (${todayEvents.size} events)", style = MaterialTheme.typography.titleMedium, color = BhavyamColors.IceWhite)
                    if (todayEvents.isEmpty()) {
                        Text("Events appear here automatically as you unlock, launch apps, browse, or trigger blockers.", style = MaterialTheme.typography.bodySmall, color = BhavyamColors.Muted)
                    } else {
                        todayEvents.take(40).forEach { ev ->
                            val c = when (ev.eventType) {
                                "BLOCK_HIT" -> BhavyamColors.OpticalRed
                                "SCREEN_UNLOCK" -> BhavyamColors.Amber
                                "BROWSING_HIT" -> BhavyamColors.Cyan
                                else -> BhavyamColors.Green
                            }
                            Row(
                                Modifier.fillMaxWidth().background(BhavyamColors.Surface, RoundedCornerShape(12.dp)).padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(formatClock(ev.timestampMillis), fontSize = 11.sp, color = BhavyamColors.Muted)
                                Column(Modifier.weight(1f)) {
                                    Text(ev.eventType.replace('_', ' '), fontSize = 11.sp, color = c, fontWeight = FontWeight.SemiBold)
                                    Text(ev.label.ifBlank { ev.packageName }, style = MaterialTheme.typography.bodySmall, color = BhavyamColors.IceWhite, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}

@Composable
private fun UsageAppRow(
    pkg: String,
    mins: Int,
    maxMins: Int,
    isBlocked: Boolean,
    strictActive: Boolean,
    onBlock: (String) -> Unit,
    onSet30m: (String) -> Unit,
    onAllow: () -> Unit,
    onReset: () -> Unit
) {
    val context = LocalContext.current
    val (label, icon) = remember(pkg) {
        val pm = context.packageManager
        val ai = runCatching { pm.getApplicationInfo(pkg, 0) }.getOrNull()
        val lbl = ai?.let { runCatching { pm.getApplicationLabel(it).toString() }.getOrNull() } ?: pkg.substringAfterLast('.')
        val bmp = ai?.let { runCatching { toIconBitmap(pm.getApplicationIcon(it)) }.getOrNull() }
        lbl to bmp
    }
    var menuOpen by remember { mutableStateOf(false) }

    Card(
        colors = CardDefaults.cardColors(containerColor = BhavyamColors.Surface),
        border = BorderStroke(1.dp, if (isBlocked) BhavyamColors.OpticalRed.copy(alpha = 0.5f) else BhavyamColors.Border),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (icon != null) Image(icon, label, modifier = Modifier.size(34.dp))
            else Icon(Icons.Rounded.Apps, null, tint = BhavyamColors.Cyan, modifier = Modifier.size(34.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(label, style = MaterialTheme.typography.bodyMedium, color = BhavyamColors.IceWhite, maxLines = 1)
                    Text(FocusBlockEngine.formatLimitMinutes(mins), style = MaterialTheme.typography.bodySmall, color = BhavyamColors.Cyan)
                }
                LinearProgressIndicator(
                    progress = { mins.toFloat() / maxMins.toFloat() },
                    color = if (isBlocked) BhavyamColors.OpticalRed else BhavyamColors.Cyan,
                    trackColor = BhavyamColors.SurfaceElevated,
                    modifier = Modifier.fillMaxWidth().height(6.dp)
                )
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Rounded.MoreVert, "Options", tint = BhavyamColors.IceWhite)
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(text = { Text("Block App") }, onClick = { onBlock(label); menuOpen = false })
                    DropdownMenuItem(text = { Text("Set 30m Daily Limit") }, onClick = { onSet30m(label); menuOpen = false })
                    DropdownMenuItem(text = { Text("Allow / Whitelist") }, onClick = { onAllow(); menuOpen = false })
                    if (!strictActive) {
                        DropdownMenuItem(text = { Text("Reset Limit") }, onClick = { onReset(); menuOpen = false })
                    }
                }
            }
        }
    }
}

@Composable
private fun AnalyticsKpi(title: String, value: String, subtitle: String, accent: Color, modifier: Modifier) {
    Card(
        colors = CardDefaults.cardColors(containerColor = BhavyamColors.Surface),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.6f)),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodySmall, color = BhavyamColors.Muted)
            Text(value, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = accent)
            Text(subtitle, fontSize = 11.sp, color = BhavyamColors.IceWhite)
        }
    }
}

private fun formatClock(ms: Long): String =
    Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalTime().format(DateTimeFormatter.ofPattern("HH:mm"))

private fun toIconBitmap(drawable: Drawable): ImageBitmap {
    if (drawable is BitmapDrawable && drawable.bitmap != null) return drawable.bitmap.asImageBitmap()
    val bmp = Bitmap.createBitmap(drawable.intrinsicWidth.coerceIn(48, 96), drawable.intrinsicHeight.coerceIn(48, 96), Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    drawable.setBounds(0, 0, c.width, c.height)
    drawable.draw(c)
    return bmp.asImageBitmap()
}

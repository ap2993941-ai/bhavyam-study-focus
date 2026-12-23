package com.bhavyam.assistant.focus

import android.content.Intent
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import com.bhavyam.assistant.avie.BhavyamColors

private data class InstalledAppItem(
    val packageName: String,
    val label: String,
    val category: AppCategory,
    val icon: ImageBitmap?
)

/**
 * Regain-Plus Apps to Block screen (NO VPN):
 * - Search bar
 * - Select Social / Adult/18+ Apps / All / Clear buttons
 * - Installed apps list with real app icons, category tags, Allowed/Blocked toggle (auto-saved)
 * - Website / Keyword Blocklist editor + Short-form feed toggles + honest HTTPS limitation note
 * - Whitelist tab (Phone, Settings always allowed + study/notes apps)
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppsBlockerScreen() {
    val context = LocalContext.current
    val store = remember { FocusPreferencesStore(context) }
    val version by FocusPreferencesStore.stateVersionFlow.collectAsState()
    var state by remember(version) { mutableStateOf(store.load()) }
    var tab by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var statusMsg by remember { mutableStateOf("") }

    fun update(transform: (FocusConfigState) -> FocusConfigState) {
        val next = transform(state)
        state = next
        store.save(next)
        FocusWidgetProvider.updateAll(context)
    }

    val installedApps = remember {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        runCatching { pm.queryIntentActivities(intent, 0) }
            .getOrDefault(emptyList())
            .distinctBy { it.activityInfo.packageName }
            .filterNot { FocusBlockEngine.isProtectedPackage(it.activityInfo.packageName) }
            .map { ri ->
                val pkg = ri.activityInfo.packageName
                val label = runCatching { ri.loadLabel(pm).toString() }.getOrDefault(pkg)
                val bmp = runCatching { drawableToBitmap(ri.loadIcon(pm)) }.getOrNull()
                InstalledAppItem(pkg, label, FocusBlockEngine.classifyAppCategory(pkg, label), bmp)
            }
            .sortedBy { it.label.lowercase() }
    }

    val strictActive = FocusBlockEngine.isStrictSessionActive(state)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BhavyamColors.Background)
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text("Apps & Sites Blocker", style = MaterialTheme.typography.headlineMedium, color = BhavyamColors.IceWhite)
            Text(
                "${state.appRules.values.count { it.hardBlocked }} blocked · Auto-saved by package name (NO VPN)",
                style = MaterialTheme.typography.bodySmall,
                color = BhavyamColors.Cyan
            )
        }

        TabRow(selectedTabIndex = tab, containerColor = BhavyamColors.Surface, contentColor = BhavyamColors.Cyan) {
            listOf("Apps", "Web & Feeds", "Whitelist").forEachIndexed { idx, label ->
                Tab(selected = tab == idx, onClick = { tab = idx }, text = { Text(label, fontSize = 12.sp) })
            }
        }

        when (tab) {
            0 -> {
                val filtered = remember(installedApps, query) {
                    val q = query.trim().lowercase()
                    if (q.isEmpty()) installedApps
                    else installedApps.filter { it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q) || it.category.label.lowercase().contains(q) }
                }

                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Search app name, package, or category") },
                        leadingIcon = { Icon(Icons.Rounded.Search, null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedButton(onClick = {
                            update { s ->
                                val rules = s.appRules.toMutableMap()
                                installedApps.filter { it.category == AppCategory.SOCIAL }.forEach { app ->
                                    rules[app.packageName] = (rules[app.packageName] ?: FocusAppRule(app.packageName, app.label)).copy(hardBlocked = true)
                                }
                                FocusBlockEngine.applySocialShortsPreset(s.copy(appRules = rules))
                            }
                            statusMsg = "Social apps & Shorts/Reels preset blocked."
                        }) { Text("Select Social", fontSize = 11.sp) }

                        OutlinedButton(onClick = {
                            update { s ->
                                FocusBlockEngine.applyAdultAppsPreset(s, installedApps.map { it.packageName to it.label })
                            }
                            statusMsg = "Adult/18+ apps & sites preset enabled."
                        }) { Text("Adult/18+ Apps", fontSize = 11.sp) }

                        OutlinedButton(onClick = {
                            update { s ->
                                val rules = s.appRules.toMutableMap()
                                installedApps.filterNot { it.packageName in s.whitelistPackages }.forEach { app ->
                                    rules[app.packageName] = (rules[app.packageName] ?: FocusAppRule(app.packageName, app.label)).copy(hardBlocked = true)
                                }
                                s.copy(appRules = rules)
                            }
                            statusMsg = "All non-whitelisted apps blocked."
                        }) { Text("All", fontSize = 11.sp) }

                        OutlinedButton(
                            enabled = !strictActive,
                            onClick = {
                                update { s ->
                                    val cleared = s.appRules.mapValues { (_, r) -> r.copy(hardBlocked = false) }
                                    s.copy(appRules = cleared)
                                }
                                statusMsg = "Cleared app blocks."
                            }
                        ) { Text("Clear", fontSize = 11.sp) }
                    }
                    if (statusMsg.isNotBlank()) {
                        Text(statusMsg, style = MaterialTheme.typography.bodySmall, color = BhavyamColors.Green)
                    }
                    if (strictActive) {
                        Text(
                            "Strict Mode active: existing blocks stay locked until 00:00:00 (you can still add more blocks).",
                            style = MaterialTheme.typography.bodySmall,
                            color = BhavyamColors.Amber
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filtered, key = { it.packageName }) { app ->
                        val isBlocked = state.appRules[app.packageName]?.hardBlocked == true
                        Card(
                            colors = CardDefaults.cardColors(containerColor = BhavyamColors.Surface),
                            border = BorderStroke(1.dp, if (isBlocked) BhavyamColors.OpticalRed.copy(alpha = 0.6f) else BhavyamColors.Border),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (app.icon != null) {
                                    Image(bitmap = app.icon, contentDescription = app.label, modifier = Modifier.size(38.dp))
                                } else {
                                    Box(modifier = Modifier.size(38.dp), contentAlignment = Alignment.Center) {
                                        Icon(Icons.Rounded.Apps, null, tint = BhavyamColors.Cyan)
                                    }
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(app.label, style = MaterialTheme.typography.titleMedium, color = BhavyamColors.IceWhite, maxLines = 1)
                                    Text(
                                        "${app.category.label} · ${app.packageName}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = BhavyamColors.Muted,
                                        maxLines = 1
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        if (isBlocked) "Blocked" else "Allowed",
                                        fontSize = 10.sp,
                                        color = if (isBlocked) BhavyamColors.OpticalRed else BhavyamColors.Green
                                    )
                                    Switch(
                                        checked = isBlocked,
                                        enabled = !strictActive || !isBlocked,
                                        onCheckedChange = { checked ->
                                            update { s ->
                                                val rule = (s.appRules[app.packageName] ?: FocusAppRule(app.packageName, app.label))
                                                    .copy(hardBlocked = checked)
                                                s.copy(appRules = s.appRules + (app.packageName to rule))
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(16.dp)) }
                }
            }

            1 -> {
                var newDomain by remember { mutableStateOf("") }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Card(colors = CardDefaults.cardColors(containerColor = BhavyamColors.Surface), border = BorderStroke(1.dp, BhavyamColors.Border), shape = RoundedCornerShape(16.dp)) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("In-App Short-Form & Adult Blocker (NO VPN)", style = MaterialTheme.typography.titleMedium, color = BhavyamColors.Cyan)
                            RowSwitch("Adult / 18+ Sites & Keywords", state.adultSiteBlockerEnabled, !strictActive || !state.adultSiteBlockerEnabled) { v ->
                                update { it.copy(adultSiteBlockerEnabled = v) }
                            }
                            RowSwitch("YouTube Shorts", state.blockShorts, !strictActive || !state.blockShorts) { v -> update { it.copy(blockShorts = v) } }
                            RowSwitch("Instagram Reels", state.blockReels, !strictActive || !state.blockReels) { v -> update { it.copy(blockReels = v) } }
                            RowSwitch("Facebook Reels", state.blockFacebookReels, !strictActive || !state.blockFacebookReels) { v -> update { it.copy(blockFacebookReels = v) } }
                            RowSwitch("Snapchat Spotlight", state.blockSpotlight, !strictActive || !state.blockSpotlight) { v -> update { it.copy(blockSpotlight = v) } }
                        }
                    }

                    Card(colors = CardDefaults.cardColors(containerColor = BhavyamColors.Surface), border = BorderStroke(1.dp, BhavyamColors.Border), shape = RoundedCornerShape(16.dp)) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Website / Keyword Blocklist", style = MaterialTheme.typography.titleMedium, color = BhavyamColors.IceWhite)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = newDomain,
                                    onValueChange = { newDomain = it },
                                    label = { Text("Domain or keyword (e.g. reddit.com)") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                Button(
                                    onClick = {
                                        val norm = FocusBlockEngine.extractHost(newDomain)
                                        if (norm.isNotBlank()) {
                                            update { it.copy(customBlockedDomains = it.customBlockedDomains + norm) }
                                            newDomain = ""
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = BhavyamColors.Cyan, contentColor = BhavyamColors.Background)
                                ) { Text("Add") }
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
                                "Honest limitation: Without VPN/root, HTTPS blocking works via visible Accessibility text/URL matching across Chrome, Samsung Internet, Brave, Edge, and Firefox — not encrypted packet inspection.",
                                style = MaterialTheme.typography.bodySmall,
                                color = BhavyamColors.Amber
                            )
                        }
                    }
                }
            }

            2 -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Card(colors = CardDefaults.cardColors(containerColor = BhavyamColors.Surface), border = BorderStroke(1.dp, BhavyamColors.Green), shape = RoundedCornerShape(16.dp)) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Rounded.Shield, null, tint = BhavyamColors.Green)
                                Text("Always Allowed (Cannot Be Blocked)", style = MaterialTheme.typography.titleMedium, color = BhavyamColors.Green)
                            }
                            Text("• Phone calls, dialers & incoming call screens\n• Emergency dialer (112 / SOS)\n• Android Settings & system permission dialogs\n• BHAVYAM itself", style = MaterialTheme.typography.bodySmall, color = BhavyamColors.IceWhite)
                        }
                    }
                    Text("Study / Notes Whitelist During Focus", style = MaterialTheme.typography.titleMedium, color = BhavyamColors.IceWhite)
                    installedApps.take(40).forEach { app ->
                        val allowed = app.packageName in state.whitelistPackages
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(BhavyamColors.Surface, RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(app.label, style = MaterialTheme.typography.bodyMedium, color = BhavyamColors.IceWhite, maxLines = 1)
                                Text(app.packageName, style = MaterialTheme.typography.bodySmall, color = BhavyamColors.Muted, maxLines = 1)
                            }
                            Switch(
                                checked = allowed,
                                onCheckedChange = { checked ->
                                    update { s ->
                                        val next = if (checked) s.whitelistPackages + app.packageName else s.whitelistPackages - app.packageName
                                        s.copy(whitelistPackages = next)
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RowSwitch(label: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = BhavyamColors.IceWhite, modifier = Modifier.weight(1f))
        Switch(checked = checked, enabled = enabled, onCheckedChange = onChange)
    }
}

private fun drawableToBitmap(drawable: Drawable): ImageBitmap {
    if (drawable is BitmapDrawable && drawable.bitmap != null) {
        return drawable.bitmap.asImageBitmap()
    }
    val w = drawable.intrinsicWidth.coerceIn(48, 96)
    val h = drawable.intrinsicHeight.coerceIn(48, 96)
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    drawable.setBounds(0, 0, canvas.width, canvas.height)
    drawable.draw(canvas)
    return bmp.asImageBitmap()
}

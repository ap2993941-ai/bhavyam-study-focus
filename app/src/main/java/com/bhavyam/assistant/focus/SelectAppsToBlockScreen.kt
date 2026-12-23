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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bhavyam.assistant.avie.BhavyamColors

private data class SelectableApp(
    val pkg: String,
    val label: String,
    val category: AppCategory,
    val icon: ImageBitmap?
)

/**
 * Select Apps to Block Screen (100% FREE, zero PRO badges):
 * - Search bar + Selected chips row
 * - Special Apps:
 *   * YouTube: Block completely / Allow completely / Study Mode
 *   * Browser apps: Block completely / Allow completely / Study Mode
 * - Distracting apps list with real icons & toggle switches
 * - Continue button
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SelectAppsToBlockScreen(
    onContinue: () -> Unit
) {
    val context = LocalContext.current
    val store = remember { FocusPreferencesStore(context) }
    val version by FocusPreferencesStore.stateVersionFlow.collectAsState()
    var state by remember(version) { mutableStateOf(store.load()) }
    var search by remember { mutableStateOf("") }

    fun update(transform: (FocusConfigState) -> FocusConfigState) {
        val next = transform(state)
        state = next
        store.save(next)
        FocusWidgetProvider.updateAll(context)
    }

    val strictActive = FocusBlockEngine.isStrictSessionActive(state)
    val installed = remember {
        val pm = context.packageManager
        val q = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        runCatching { pm.queryIntentActivities(q, 0) }
            .getOrDefault(emptyList())
            .distinctBy { it.activityInfo.packageName }
            .filterNot { FocusBlockEngine.isProtectedPackage(it.activityInfo.packageName) }
            .filterNot { it.activityInfo.packageName == "com.google.android.youtube" || it.activityInfo.packageName in FocusBlockEngine.monitoredBrowserPackages }
            .map { ri ->
                val pkg = ri.activityInfo.packageName
                val label = runCatching { ri.loadLabel(pm).toString() }.getOrDefault(pkg)
                val icon = runCatching { iconToBmp(ri.loadIcon(pm)) }.getOrNull()
                SelectableApp(pkg, label, FocusBlockEngine.classifyAppCategory(pkg, label), icon)
            }
            .sortedBy { it.label.lowercase() }
    }

    val selectedRules = state.appRules.values.filter { it.hardBlocked }
    val filtered = remember(installed, search) {
        val q = search.trim().lowercase()
        if (q.isEmpty()) installed
        else installed.filter { it.label.lowercase().contains(q) || it.pkg.lowercase().contains(q) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BhavyamColors.Background)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onContinue) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = BhavyamColors.IceWhite) }
            Column(Modifier.weight(1f)) {
                Text("Select Apps to Block", style = MaterialTheme.typography.titleLarge, color = BhavyamColors.IceWhite)
                Text("${selectedRules.size} blocked · All modes FREE", style = MaterialTheme.typography.bodySmall, color = BhavyamColors.Green)
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f).padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Search apps...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (selectedRules.isNotEmpty()) {
                item {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        selectedRules.forEach { rule ->
                            FilterChip(
                                selected = true,
                                enabled = !strictActive,
                                onClick = {
                                    update { s -> s.copy(appRules = s.appRules + (rule.packageName to rule.copy(hardBlocked = false))) }
                                },
                                label = { Text("${rule.displayName} ×", fontSize = 11.sp) }
                            )
                        }
                    }
                }
            }

            // Special Apps: YouTube & Browsers (100% FREE, NO PRO badge)
            item {
                Text("Special Apps (FREE Study Modes)", style = MaterialTheme.typography.titleMedium, color = BhavyamColors.Cyan)
                Spacer(Modifier.height(6.dp))
                SpecialModeCard(
                    title = "YouTube",
                    description = "Study Mode blocks Shorts/Home feed/Recommendations and allows lectures, search & whitelisted channels.",
                    current = state.youtubeMode,
                    enabled = !strictActive,
                    onPick = { mode ->
                        update { it.copy(youtubeMode = mode, youtubeStudyMode = mode == SpecialAppMode.STUDY_MODE) }
                    }
                )
                Spacer(Modifier.height(8.dp))
                SpecialModeCard(
                    title = "Browser Apps (Chrome, Samsung Internet, Brave, Edge, Firefox)",
                    description = "Study Mode allows only your study sites and blocks adult/distracting URLs via Accessibility (no VPN).",
                    current = state.browserMode,
                    enabled = !strictActive,
                    onPick = { mode ->
                        update { it.copy(browserMode = mode, browserStudyMode = mode == SpecialAppMode.STUDY_MODE) }
                    }
                )
            }

            item {
                Text("Distracting Apps", style = MaterialTheme.typography.titleMedium, color = BhavyamColors.IceWhite)
            }

            items(filtered, key = { it.pkg }) { app ->
                val blocked = state.appRules[app.pkg]?.hardBlocked == true
                Card(
                    colors = CardDefaults.cardColors(containerColor = BhavyamColors.Surface),
                    border = BorderStroke(1.dp, if (blocked) BhavyamColors.OpticalRed.copy(alpha = 0.6f) else BhavyamColors.Border),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (app.icon != null) {
                            Image(bitmap = app.icon, contentDescription = app.label, modifier = Modifier.size(36.dp))
                        } else {
                            Box(modifier = Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Apps, null, tint = BhavyamColors.Cyan)
                            }
                        }
                        Column(Modifier.weight(1f)) {
                            Text(app.label, style = MaterialTheme.typography.titleMedium, color = BhavyamColors.IceWhite, maxLines = 1)
                            Text("${app.category.label} · ${app.pkg}", style = MaterialTheme.typography.bodySmall, color = BhavyamColors.Muted, maxLines = 1)
                        }
                        Switch(
                            checked = blocked,
                            enabled = !strictActive || !blocked,
                            onCheckedChange = { checked ->
                                update { s ->
                                    val r = (s.appRules[app.pkg] ?: FocusAppRule(app.pkg, app.label)).copy(hardBlocked = checked)
                                    s.copy(appRules = s.appRules + (app.pkg to r))
                                }
                            }
                        )
                    }
                }
            }
            item { Spacer(Modifier.height(10.dp)) }
        }

        Box(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
            Button(
                onClick = onContinue,
                colors = ButtonDefaults.buttonColors(containerColor = BhavyamColors.Cyan, contentColor = BhavyamColors.Background),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) {
                Text("Continue", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SpecialModeCard(
    title: String,
    description: String,
    current: SpecialAppMode,
    enabled: Boolean,
    onPick: (SpecialAppMode) -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = BhavyamColors.Surface),
        border = BorderStroke(1.dp, if (current == SpecialAppMode.STUDY_MODE) BhavyamColors.Green else BhavyamColors.Border),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = BhavyamColors.IceWhite)
            Text(description, style = MaterialTheme.typography.bodySmall, color = BhavyamColors.Muted)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SpecialAppMode.entries.forEach { mode ->
                    FilterChip(
                        selected = current == mode,
                        enabled = enabled,
                        onClick = { onPick(mode) },
                        label = { Text(mode.label, fontSize = 11.sp) }
                    )
                }
            }
        }
    }
}

private fun iconToBmp(drawable: Drawable): ImageBitmap {
    if (drawable is BitmapDrawable && drawable.bitmap != null) return drawable.bitmap.asImageBitmap()
    val w = drawable.intrinsicWidth.coerceIn(48, 96)
    val h = drawable.intrinsicHeight.coerceIn(48, 96)
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    drawable.setBounds(0, 0, canvas.width, canvas.height)
    drawable.draw(canvas)
    return bmp.asImageBitmap()
}

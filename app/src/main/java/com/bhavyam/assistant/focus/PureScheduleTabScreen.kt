package com.bhavyam.assistant.focus

import android.app.DatePickerDialog
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bhavyam.assistant.avie.BhavyamColors
import com.bhavyam.assistant.ui.BhavyamViewModel
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Pure Study & Focus — Schedule Tab (v10.0):
 * - Exam Countdown DatePicker + Local Revision Planner
 * - Daily auto-block schedule hours (from..to)
 * - Routine Schedule Blocks (Morning Revision, Night Deep Work, etc.)
 * - Study Tasks linked to Focus sessions
 * - Quick access to Study Groups (Firebase Sync), Journal & Backup
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PureScheduleTabScreen(
    vm: BhavyamViewModel,
    onOpenSettings: () -> Unit,
    onOpenStudyGroups: () -> Unit,
    onOpenJournalBackup: () -> Unit
) {
    val context = LocalContext.current
    val store = remember { FocusPreferencesStore(context) }
    val version by FocusPreferencesStore.stateVersionFlow.collectAsState()
    val tasks by vm.tasks.collectAsState()
    var state by remember(version) { mutableStateOf(store.load()) }
    var newRoutineTitle by remember { mutableStateOf("") }
    var newRoutineStart by remember { mutableStateOf("06:00") }
    var newRoutineEnd by remember { mutableStateOf("08:30") }
    var newTaskText by remember { mutableStateOf("") }
    var dailyHours by remember { mutableIntStateOf(3) }
    var syllabusTopics by remember { mutableStateOf("Chapter 1, Chapter 2, Chapter 3, Revision, Mock Test") }
    var generatedPlan by remember { mutableStateOf<List<String>>(emptyList()) }

    fun save(next: FocusConfigState) {
        state = next
        store.save(next)
        FocusWidgetProvider.updateAll(context)
    }

    val strictActive = FocusBlockEngine.isStrictSessionActive(state)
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
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text("Schedule & Plan", style = MaterialTheme.typography.headlineMedium, color = BhavyamColors.IceWhite)
                Text("Routines · Revision Planner · Tasks · Study Groups", style = MaterialTheme.typography.bodySmall, color = BhavyamColors.Cyan)
            }
            IconButton(onClick = onOpenSettings) {
                Icon(Icons.Rounded.Settings, "Settings", tint = BhavyamColors.IceWhite)
            }
        }

        // Exam Countdown + Revision Planner
        Card(colors = CardDefaults.cardColors(containerColor = BhavyamColors.Surface), border = BorderStroke(1.dp, BhavyamColors.Amber.copy(alpha = 0.5f)), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Exam Countdown & Revision Planner", style = MaterialTheme.typography.titleMedium, color = BhavyamColors.IceWhite)
                Text(
                    when {
                        daysLeft == null -> "Pick an exam date for a realistic local revision plan."
                        daysLeft > 0 -> "$daysLeft days remaining until ${LocalDate.ofEpochDay(state.examDayEpoch)}"
                        daysLeft == 0L -> "Exam Day is TODAY!"
                        else -> "Exam date passed (${LocalDate.ofEpochDay(state.examDayEpoch)})"
                    },
                    color = BhavyamColors.Amber,
                    fontWeight = FontWeight.Bold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        val init = if (state.examDayEpoch > 0L) LocalDate.ofEpochDay(state.examDayEpoch) else today.plusDays(14)
                        DatePickerDialog(context, { _, y, m, d ->
                            save(state.copy(examDayEpoch = LocalDate.of(y, m + 1, d).toEpochDay()))
                        }, init.year, init.monthValue - 1, init.dayOfMonth).show()
                    }) { Text("Pick Exam Date") }
                    OutlinedButton(onClick = { dailyHours = if (dailyHours >= 8) 2 else dailyHours + 1 }) {
                        Text("${dailyHours}h / day")
                    }
                }
                OutlinedTextField(
                    value = syllabusTopics,
                    onValueChange = { syllabusTopics = it },
                    label = { Text("Topics / Chapters (comma separated)") },
                    modifier = Modifier.fillMaxWidth()
                )
                Button(onClick = {
                    val topics = syllabusTopics.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                    val usableDays = (daysLeft?.coerceIn(1L, 90L) ?: 7L).toInt()
                    if (topics.isNotEmpty()) {
                        generatedPlan = (0 until minOf(usableDays, 10)).map { dayIdx ->
                            val topic = topics[dayIdx % topics.size]
                            val d = today.plusDays(dayIdx.toLong())
                            "$d · ${dailyHours}h → $topic + 15m Active Recall"
                        }
                    }
                }, modifier = Modifier.fillMaxWidth()) { Text("Generate Offline Revision Plan") }
                generatedPlan.forEach { row ->
                    Text("• $row", fontSize = 12.sp, color = BhavyamColors.Green)
                }
            }
        }

        // Daily Focus Hour Window (from..to)
        Card(colors = CardDefaults.cardColors(containerColor = BhavyamColors.Surface), border = BorderStroke(1.dp, BhavyamColors.Cyan.copy(alpha = 0.4f)), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Daily Auto-Block Hours (0→0 = OFF)", style = MaterialTheme.typography.titleMedium, color = BhavyamColors.IceWhite)
                Text(
                    if (state.scheduleFromHour == state.scheduleToHour) "Disabled"
                    else "Auto-block listed apps daily from ${state.scheduleFromHour}:00 to ${state.scheduleToHour}:00",
                    color = BhavyamColors.Cyan,
                    fontSize = 12.sp
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(enabled = !strictActive, onClick = { save(state.copy(scheduleFromHour = (state.scheduleFromHour + 1) % 24)) }, modifier = Modifier.weight(1f)) {
                        Text("From ${state.scheduleFromHour}:00")
                    }
                    OutlinedButton(enabled = !strictActive, onClick = { save(state.copy(scheduleToHour = (state.scheduleToHour + 1) % 24)) }, modifier = Modifier.weight(1f)) {
                        Text("To ${state.scheduleToHour}:00")
                    }
                }
            }
        }

        // Routine Focus Blocks
        Card(colors = CardDefaults.cardColors(containerColor = BhavyamColors.Surface), border = BorderStroke(1.dp, BhavyamColors.Border), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Scheduled Study Routines", style = MaterialTheme.typography.titleMedium, color = BhavyamColors.IceWhite)
                OutlinedTextField(value = newRoutineTitle, onValueChange = { newRoutineTitle = it }, label = { Text("Routine (e.g. Morning Revision)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = newRoutineStart, onValueChange = { newRoutineStart = it }, label = { Text("Start HH:MM") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = newRoutineEnd, onValueChange = { newRoutineEnd = it }, label = { Text("End HH:MM") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Button(onClick = {
                    val t = newRoutineTitle.trim()
                    if (t.isNotEmpty()) {
                        val block = FocusScheduleBlock(title = t, startHhMm = newRoutineStart.trim(), endHhMm = newRoutineEnd.trim())
                        save(state.copy(schedules = state.schedules + block))
                        newRoutineTitle = ""
                        Toast.makeText(context, "Routine saved!", Toast.LENGTH_SHORT).show()
                    }
                }, modifier = Modifier.fillMaxWidth()) { Text("Add Routine") }
                state.schedules.forEach { s ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f)) {
                            Text(s.title, color = BhavyamColors.IceWhite, fontWeight = FontWeight.SemiBold)
                            Text("${s.startHhMm}–${s.endHhMm}", fontSize = 11.sp, color = BhavyamColors.Muted)
                        }
                        Switch(checked = s.enabled, enabled = !strictActive || !s.enabled, onCheckedChange = { on ->
                            save(state.copy(schedules = state.schedules.map { if (it.id == s.id) it.copy(enabled = on) else it }))
                        })
                        if (!strictActive) {
                            IconButton(onClick = { save(state.copy(schedules = state.schedules.filterNot { it.id == s.id })) }) {
                                Icon(Icons.Rounded.Delete, "Delete", tint = BhavyamColors.Muted)
                            }
                        }
                    }
                }
            }
        }

        // Study Tasks (linked to Focus Home)
        Card(colors = CardDefaults.cardColors(containerColor = BhavyamColors.Surface), border = BorderStroke(1.dp, BhavyamColors.Green.copy(alpha = 0.45f)), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Study Tasks (${tasks.size})", style = MaterialTheme.typography.titleMedium, color = BhavyamColors.Green)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = newTaskText, onValueChange = { newTaskText = it }, placeholder = { Text("Finish 20 DSA questions...") }, singleLine = true, modifier = Modifier.weight(1f))
                    Button(onClick = {
                        if (newTaskText.isNotBlank()) {
                            vm.addStudyTask(newTaskText)
                            newTaskText = ""
                        }
                    }) { Text("Add") }
                }
                tasks.take(6).forEach { t ->
                    Text("• ${t.objective} (${t.state})", fontSize = 12.sp, color = BhavyamColors.IceWhite)
                }
            }
        }

        // Quick Links to Preserved ZIP Features
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onOpenStudyGroups, modifier = Modifier.weight(1f)) {
                Icon(Icons.Rounded.Groups, null)
                Text(" Study Groups", fontSize = 12.sp)
            }
            OutlinedButton(onClick = onOpenJournalBackup, modifier = Modifier.weight(1f)) {
                Text("Journal & Backup", fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(14.dp))
    }
}

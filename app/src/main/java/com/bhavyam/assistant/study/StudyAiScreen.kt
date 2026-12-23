package com.bhavyam.assistant.study

import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Delete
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bhavyam.assistant.avie.BhavyamColors
import com.bhavyam.assistant.control.BhavyamAccessibilityService
import com.bhavyam.assistant.data.SecretStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Study & AI Hub:
 * Tabs: Tutor | Cards | Mock | Notes | Models
 * - Explain from screen or picked photo, step-by-step doubts, Hinglish switch
 * - SM-2 Flashcards, interactive Mock Test, structured Notes & Revision Plan
 * - Model adapters: Gemini (default), OpenAI, Claude, DeepSeek with Keystore keys
 *   and strict PaidCallGuard approval toggle.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudyAiScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val secretStore = remember { SecretStore(context) }
    val studyStore = remember { StudyStore(context) }
    val aiClient = remember { MultiProviderAiClient() }
    var state by remember { mutableStateOf(studyStore.load()) }

    fun update(transform: (StudyDataState) -> StudyDataState) {
        val next = transform(state)
        state = next
        studyStore.save(next)
    }

    fun keyFor(provider: AiProvider): String = when (provider) {
        AiProvider.GEMINI -> SecretStore.KEY_GEMINI_API
        AiProvider.OPENAI -> SecretStore.KEY_OPENAI_API
        AiProvider.CLAUDE -> SecretStore.KEY_CLAUDE_API
        AiProvider.DEEPSEEK -> SecretStore.KEY_DEEPSEEK_API
    }

    var tab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Tutor", "Cards", "Mock", "Notes", "Models")

    var selectedPhotoB64 by remember { mutableStateOf<String?>(null) }
    var selectedPhotoLabel by remember { mutableStateOf("") }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                if (bytes != null && bytes.size <= 4 * 1024 * 1024) {
                    selectedPhotoB64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                    selectedPhotoLabel = "Photo attached (${bytes.size / 1024} KB)"
                } else {
                    selectedPhotoLabel = "Photo too large (max 4 MB)"
                }
            }.onFailure { selectedPhotoLabel = "Could not load photo" }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BhavyamColors.Background)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = BhavyamColors.IceWhite)
            }
            Column(Modifier.weight(1f)) {
                Text("Study & AI", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "${state.selectedProvider.label} · ${state.language.label} · Paid guard: ${if (state.explicitPaidApprovalEnabled) "Approved" else "Blocked"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = BhavyamColors.Cyan
                )
            }
        }
        TabRow(selectedTabIndex = tab, containerColor = BhavyamColors.Surface, contentColor = BhavyamColors.Cyan) {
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
                // 0: Explain from screen/photo, Step-by-step doubts, Hinglish
                0 -> {
                    var mode by remember { mutableStateOf(StudyTaskMode.STEP_BY_STEP) }
                    var prompt by remember { mutableStateOf("") }
                    var answer by remember { mutableStateOf("") }
                    var loading by remember { mutableStateOf(false) }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StudyLanguage.entries.forEach { lang ->
                            FilterChip(
                                selected = state.language == lang,
                                onClick = { update { it.copy(language = lang) } },
                                label = { Text(lang.label) }
                            )
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        StudyTaskMode.entries.forEach { m ->
                            FilterChip(selected = mode == m, onClick = { mode = m }, label = { Text(m.label, fontSize = 11.sp) })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            val svc = BhavyamAccessibilityService.instance
                            if (svc != null) {
                                val snap = svc.captureSafeSnapshot()
                                val text = snap.nodes.mapNotNull { it.text.ifBlank { null } }.take(40).joinToString(" | ")
                                prompt = if (snap.blockedReason != null) "Screen blocked: ${snap.blockedReason}" else "Explain this screen:\n$text"
                            } else {
                                prompt = "Accessibility service not enabled — paste screen text or attach a photo."
                            }
                        }) { Text("Grab Screen") }
                        OutlinedButton(onClick = { photoPicker.launch("image/*") }) { Text("Pick Photo") }
                    }
                    if (selectedPhotoLabel.isNotBlank()) {
                        Text(selectedPhotoLabel, style = MaterialTheme.typography.bodySmall, color = BhavyamColors.Green)
                    }
                    OutlinedTextField(prompt, { prompt = it }, label = { Text("Ask your doubt or paste question") }, minLines = 3, modifier = Modifier.fillMaxWidth())
                    Button(
                        enabled = !loading && prompt.isNotBlank(),
                        onClick = {
                            loading = true
                            val provider = state.selectedProvider
                            val req = AiRequest(
                                provider = provider,
                                systemPrompt = StudyPromptBuilder.buildSystemPrompt(state.language, mode),
                                userPrompt = prompt,
                                imageBase64 = selectedPhotoB64,
                                apiKey = secretStore.getSecret(keyFor(provider)),
                                explicitPaidCallApproved = state.explicitPaidApprovalEnabled
                            )
                            scope.launch {
                                val res = withContext(Dispatchers.IO) { aiClient.generate(req) }
                                answer = when (res) {
                                    is AiResult.Success -> "[${res.provider.label} · ${res.model}]\n\n${res.text}"
                                    is AiResult.BlockedApprovalRequired -> "BLOCKED BY COST GUARD: ${res.message}"
                                    is AiResult.Error -> "ERROR: ${res.message}"
                                }
                                loading = false
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = BhavyamColors.Cyan, contentColor = BhavyamColors.Background)
                    ) { Text(if (loading) "Thinking..." else "Ask ${state.selectedProvider.label}") }

                    if (answer.isNotBlank()) {
                        Card(colors = CardDefaults.cardColors(containerColor = BhavyamColors.Surface), border = BorderStroke(1.dp, BhavyamColors.Border), shape = RoundedCornerShape(14.dp)) {
                            Text(answer, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(14.dp))
                        }
                    }
                }

                // 1: SM-2 Flashcards
                1 -> {
                    var subject by remember { mutableStateOf("") }
                    var q by remember { mutableStateOf("") }
                    var a by remember { mutableStateOf("") }
                    var revealedId by remember { mutableStateOf<String?>(null) }
                    val due = remember(state.flashcards) { Sm2Scheduler.dueCards(state.flashcards) }

                    Text("Due Today: ${due.size} / ${state.flashcards.size} cards", style = MaterialTheme.typography.titleMedium, color = BhavyamColors.Cyan)
                    due.forEach { card ->
                        Card(colors = CardDefaults.cardColors(containerColor = BhavyamColors.Surface), border = BorderStroke(1.dp, BhavyamColors.Border), shape = RoundedCornerShape(14.dp)) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("${card.subject} · Interval ${card.intervalDays}d", style = MaterialTheme.typography.bodySmall, color = BhavyamColors.Muted)
                                Text(card.question, style = MaterialTheme.typography.titleMedium)
                                if (revealedId == card.id) {
                                    Text(card.answer, style = MaterialTheme.typography.bodyMedium, color = BhavyamColors.Green)
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        listOf("Again" to 1, "Good" to 4, "Easy" to 5).forEach { (lbl, qScore) ->
                                            OutlinedButton(onClick = {
                                                val updated = Sm2Scheduler.review(card, qScore)
                                                update { s -> s.copy(flashcards = s.flashcards.map { if (it.id == card.id) updated else it }) }
                                                revealedId = null
                                            }) { Text(lbl) }
                                        }
                                    }
                                } else {
                                    Button(onClick = { revealedId = card.id }) { Text("Reveal Answer") }
                                }
                            }
                        }
                    }
                    Text("Add Flashcard", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(subject, { subject = it }, label = { Text("Subject") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(q, { q = it }, label = { Text("Question") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(a, { a = it }, label = { Text("Answer") }, modifier = Modifier.fillMaxWidth())
                    Button(onClick = {
                        if (q.isNotBlank() && a.isNotBlank()) {
                            update { it.copy(flashcards = it.flashcards + StudyFlashcard(subject = subject.ifBlank { "General" }, question = q.trim(), answer = a.trim())) }
                            subject = ""; q = ""; a = ""
                        }
                    }) { Text("Save Flashcard") }
                }

                // 2: Interactive Quiz & Mock Test
                2 -> {
                    val questions = StudyAnalytics.starterQuiz
                    val selected = remember { mutableStateMapOf<Int, Int>() }
                    var result by remember { mutableStateOf<MockTestResult?>(null) }

                    Text("Starter Self-Check Mock Test", style = MaterialTheme.typography.titleMedium)
                    questions.forEachIndexed { qi, q ->
                        Card(colors = CardDefaults.cardColors(containerColor = BhavyamColors.Surface), border = BorderStroke(1.dp, BhavyamColors.Border), shape = RoundedCornerShape(14.dp)) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Q${qi + 1}. ${q.question}", style = MaterialTheme.typography.bodyMedium)
                                q.options.forEachIndexed { oi, opt ->
                                    FilterChip(
                                        selected = selected[qi] == oi,
                                        onClick = { selected[qi] = oi },
                                        label = { Text(opt, fontSize = 12.sp) }
                                    )
                                }
                                if (result != null) {
                                    val isRight = selected[qi] == q.correctIndex
                                    Text(
                                        if (isRight) "Correct · ${q.explanation}" else "Answer: ${q.options[q.correctIndex]} · ${q.explanation}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isRight) BhavyamColors.Green else BhavyamColors.Amber
                                    )
                                }
                            }
                        }
                    }
                    Button(onClick = { result = StudyAnalytics.gradeMockTest(questions, selected) }) {
                        Text("Submit & Grade Mock Test")
                    }
                    result?.let { r ->
                        Text("Score: ${r.correctCount}/${r.totalQuestions} (${r.accuracyPercent}%)", style = MaterialTheme.typography.titleMedium, color = BhavyamColors.Cyan)
                    }
                }

                // 3: Notes & Revision Plan
                3 -> {
                    var noteTitle by remember { mutableStateOf("") }
                    var noteBody by remember { mutableStateOf("") }
                    var planTopics by remember { mutableStateOf("Arrays, Trees, Graphs, DP, OS Deadlocks, DBMS Normalization") }
                    var planDays by remember { mutableStateOf("4") }
                    val plan = remember(planTopics, planDays) {
                        StudyAnalytics.buildRevisionPlan(planTopics.split(","), planDays.toIntOrNull() ?: 4)
                    }

                    Card(colors = CardDefaults.cardColors(containerColor = BhavyamColors.Surface), border = BorderStroke(1.dp, BhavyamColors.Border), shape = RoundedCornerShape(14.dp)) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Revision Plan Generator", style = MaterialTheme.typography.titleMedium)
                            OutlinedTextField(planTopics, { planTopics = it }, label = { Text("Topics (comma separated)") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(planDays, { planDays = it.filter(Char::isDigit) }, label = { Text("Days Available") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            plan.forEach { b ->
                                Text("Day ${b.dayNumber} (${b.dateIso}): ${b.topics.joinToString(", ")}", style = MaterialTheme.typography.bodySmall, color = BhavyamColors.Cyan)
                            }
                        }
                    }

                    Text("Study Notes (${state.notes.size})", style = MaterialTheme.typography.titleMedium)
                    state.notes.forEach { n ->
                        Card(colors = CardDefaults.cardColors(containerColor = BhavyamColors.Surface), border = BorderStroke(1.dp, BhavyamColors.Border), shape = RoundedCornerShape(12.dp)) {
                            Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(Modifier.weight(1f)) {
                                    Text(n.title, style = MaterialTheme.typography.titleMedium)
                                    Text(n.body, style = MaterialTheme.typography.bodySmall)
                                }
                                IconButton(onClick = { update { s -> s.copy(notes = s.notes.filterNot { it.id == n.id }) } }) {
                                    Icon(Icons.Rounded.Delete, "Delete", tint = BhavyamColors.Muted)
                                }
                            }
                        }
                    }
                    OutlinedTextField(noteTitle, { noteTitle = it }, label = { Text("Note Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(noteBody, { noteBody = it }, label = { Text("Note Body") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                    Button(onClick = {
                        if (noteTitle.isNotBlank()) {
                            update { it.copy(notes = it.notes + StudyNote(title = noteTitle.trim(), subject = "Study", body = noteBody.trim())) }
                            noteTitle = ""; noteBody = ""
                        }
                    }) { Text("Save Note") }
                }

                // 4: Model Adapters & Paid-Call Approval Gate
                4 -> {
                    Card(colors = CardDefaults.cardColors(containerColor = BhavyamColors.Surface), border = BorderStroke(1.dp, BhavyamColors.Amber), shape = RoundedCornerShape(14.dp)) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Paid API Cost Guard", style = MaterialTheme.typography.titleMedium, color = BhavyamColors.Amber)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Approve paid calls (OpenAI / Claude / DeepSeek)", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                Switch(
                                    checked = state.explicitPaidApprovalEnabled,
                                    onCheckedChange = { v -> update { it.copy(explicitPaidApprovalEnabled = v) } }
                                )
                            }
                            Text("Default stays Gemini. Zero paid API calls run while this switch is OFF.", style = MaterialTheme.typography.bodySmall, color = BhavyamColors.Muted)
                        }
                    }

                    AiProvider.entries.forEach { provider ->
                        val slotKey = keyFor(provider)
                        var keyInput by remember(provider) { mutableStateOf("") }
                        val saved = remember(provider, keyInput) { secretStore.hasSecret(slotKey) }
                        Card(
                            colors = CardDefaults.cardColors(containerColor = BhavyamColors.Surface),
                            border = BorderStroke(1.dp, if (state.selectedProvider == provider) BhavyamColors.Cyan else BhavyamColors.Border),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(provider.label, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            "${provider.defaultModel} · ${if (provider.isPaidByDefault) "Paid" else "Free-tier eligible"} · Key: ${if (saved) "Saved" else "Missing"}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (saved) BhavyamColors.Green else BhavyamColors.Muted
                                        )
                                    }
                                    FilterChip(
                                        selected = state.selectedProvider == provider,
                                        onClick = { update { it.copy(selectedProvider = provider) } },
                                        label = { Text(if (state.selectedProvider == provider) "Active" else "Select") }
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    OutlinedTextField(
                                        value = keyInput,
                                        onValueChange = { keyInput = it },
                                        label = { Text("Paste API Key") },
                                        visualTransformation = PasswordVisualTransformation(),
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Button(onClick = {
                                        secretStore.putSecret(slotKey, keyInput)
                                        keyInput = ""
                                    }) { Text("Save") }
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

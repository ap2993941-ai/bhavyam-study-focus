package com.bhavyam.assistant.ui

import android.app.Application
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.bhavyam.assistant.BhavyamApp
import com.bhavyam.assistant.data.BhavyamConfig
import com.bhavyam.assistant.data.DeviceInspector
import com.bhavyam.assistant.data.PermissionSnapshot
import com.bhavyam.assistant.focus.FocusBlockEngine
import com.bhavyam.assistant.focus.FocusPreferencesStore
import com.bhavyam.assistant.focus.FocusSessionService
import com.bhavyam.assistant.focus.FocusWidgetProvider
import com.bhavyam.assistant.focus.RewardsEngine
import com.bhavyam.assistant.memory.TaskRecord
import com.bhavyam.assistant.memory.TaskState
import com.bhavyam.assistant.study.StudyCommandRouter
import com.bhavyam.assistant.study.StudyVoiceIntent
import com.bhavyam.assistant.voice.LocalSpeechInput
import com.bhavyam.assistant.voice.SimpleStudyTts
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * Pure Study & Focus ViewModel (v10.0):
 * ZERO Jarvis personas, ZERO wake words, ZERO Skydive, ZERO Whole-Phone Commander, ZERO mandatory API key.
 * Uses ONLY Android built-in SpeechRecognizer + TextToSpeech for optional offline study voice commands.
 */
class BhavyamViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as BhavyamApp
    private val dao = app.database.dao()
    val configStore = app.configStore
    val secretStore = app.secretStore
    private val focusStore = FocusPreferencesStore(application)
    private val tts = SimpleStudyTts(application)

    private val speechInput = LocalSpeechInput(
        context = application,
        onResult = { heard -> executeCommand(heard) },
        onError = { err -> _lastReply.value = err },
        onListeningChanged = { active -> _speechCapturing.value = active }
    )

    val config: StateFlow<BhavyamConfig> = configStore.configFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), BhavyamConfig())

    val tasks: StateFlow<List<TaskRecord>> = dao.observeTasks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _permissions = MutableStateFlow(DeviceInspector.snapshotPermissions(application))
    val permissions: StateFlow<PermissionSnapshot> = _permissions.asStateFlow()

    private val _speechCapturing = MutableStateFlow(false)
    val speechCapturing: StateFlow<Boolean> = _speechCapturing.asStateFlow()

    private val _lastReply = MutableStateFlow("Tap mic for study commands: \"Start focus 25 min\", \"Block shorts\", \"Status\".")
    val lastReply: StateFlow<String> = _lastReply.asStateFlow()

    private val _requestedTab = MutableStateFlow<String?>(null)
    val requestedTab: StateFlow<String?> = _requestedTab.asStateFlow()

    private val _pendingNavToast = MutableStateFlow<String?>(null)
    val pendingNavToast: StateFlow<String?> = _pendingNavToast.asStateFlow()

    fun refreshDeviceState() {
        _permissions.value = DeviceInspector.snapshotPermissions(app)
        FocusWidgetProvider.updateAll(app)
    }

    fun requestTab(route: String) {
        _requestedTab.value = route
    }

    fun consumeRequestedTab() {
        _requestedTab.value = null
    }

    fun clearToast() {
        _pendingNavToast.value = null
    }

    fun completeOnboarding() {
        viewModelScope.launch {
            configStore.update { it.copy(setupCompleted = true) }
        }
    }

    fun completeSetup() = completeOnboarding()

    fun speak(text: String) {
        _lastReply.value = text
        tts.speak(text)
    }

    fun toggleSpeechCapture() {
        if (_speechCapturing.value) {
            speechInput.stop()
        } else {
            speechInput.startOnce(languageTag = "en-IN", preferOffline = true)
        }
    }

    fun addStudyTask(objective: String) {
        val clean = objective.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            dao.insertTask(
                TaskRecord(
                    correlationId = java.util.UUID.randomUUID().toString().take(8),
                    triggerSource = "USER_STUDY",
                    objective = clean,
                    state = TaskState.QUEUED.name
                )
            )
            _pendingNavToast.value = "Study task added."
        }
    }

    fun handleSharedText(shared: String) {
        val trimmed = shared.trim().take(240)
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            val state = focusStore.load()
            val today = LocalDate.now().toString()
            focusStore.save(state.copy(journalEntries = (listOf("$today · $trimmed") + state.journalEntries).take(60)))
            _pendingNavToast.value = "Saved shared note to Study Journal!"
            _requestedTab.value = "study"
        }
    }

    fun executeCommand(raw: String) {
        val state = focusStore.load()
        when (val intent = StudyCommandRouter.parse(raw)) {
            is StudyVoiceIntent.StartFocus -> {
                val next = FocusBlockEngine.startFocusSession(state, intent.minutes, intent.strict)
                focusStore.save(next)
                FocusSessionService.start(app)
                FocusWidgetProvider.updateAll(app)
                speak("Focus started for ${intent.minutes} minutes${if (intent.strict) " (Strict Mode)" else ""}.")
                _requestedTab.value = "focus"
            }
            StudyVoiceIntent.EnableStrictMode -> {
                focusStore.save(state.copy(strictModeGlobal = true))
                speak("Strict Mode armed. Next focus session cannot be cancelled early.")
            }
            StudyVoiceIntent.BlockShorts -> {
                focusStore.save(state.copy(blockShorts = true, blockReels = true, blockFacebookReels = true, blockSpotlight = true))
                speak("Shorts, Reels, and Spotlight blocker enabled.")
            }
            StudyVoiceIntent.BlockAdultSites -> {
                focusStore.save(FocusBlockEngine.applyAdultPreset(state))
                speak("Adult site filter enabled locally.")
            }
            StudyVoiceIntent.OpenQuiz -> {
                _requestedTab.value = "study"
                speak("Opening Study & Quiz generator.")
            }
            StudyVoiceIntent.SummarizeNotes -> {
                _requestedTab.value = "study"
                speak("Opening Study Notes & Notebook Studio.")
            }
            StudyVoiceIntent.BuildRevisionPlan -> {
                _requestedTab.value = "schedule"
                speak("Opening Schedule & Revision Planner.")
            }
            StudyVoiceIntent.Status -> {
                val todayMin = RewardsEngine.todayFocusMinutes(state, LocalDate.now().toString())
                val streak = FocusBlockEngine.computeStreakDays(state.dailyStats)
                speak("Today ${todayMin}m focused, ${streak} day streak, ${state.coins} coins.")
            }
            StudyVoiceIntent.StopFocus -> {
                if (FocusBlockEngine.isStrictSessionActive(state)) {
                    speak("Strict Mode is active. Timer cannot be stopped until 00:00:00.")
                } else {
                    focusStore.save(FocusBlockEngine.cancelActiveSession(state))
                    FocusSessionService.stopIfAllowed(app)
                    speak("Focus stopped.")
                }
            }
            is StudyVoiceIntent.Unknown -> {
                _lastReply.value = "Try: \"Start focus 25 min\", \"Strict mode on\", \"Block shorts\", \"Block adult sites\", \"Quiz banao\", \"Status\"."
            }
        }
    }

    override fun onCleared() {
        speechInput.stop()
        tts.shutdown()
        super.onCleared()
    }
}

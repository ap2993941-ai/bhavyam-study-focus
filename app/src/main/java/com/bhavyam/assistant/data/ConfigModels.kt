package com.bhavyam.assistant.data

enum class AutonomyMode(val label: String, val summary: String) {
    OBSERVER("Observer", "Read permitted data, analyze & recommend only"),
    BALANCED("Balanced", "Run pre-approved routine low-impact actions"),
    AUTONOMOUS("Autonomous", "Execute explicitly authorized workflows within limits")
}

enum class DisciplineMode(val label: String, val summary: String) {
    DISABLED("Disabled", "No focus intervention"),
    GENTLE("Gentle", "Quiet reminders only"),
    CONTEXTUAL("Contextual", "Explain distraction & suggest next action"),
    AUTHORIZED_ENFORCEMENT("Authorized Enforcement", "Permitted reversible interventions (pause/minimize)")
}

enum class ResourceProfile(val label: String) {
    ECO("Eco"),
    BALANCED("Balanced"),
    PERFORMANCE("Performance"),
    GAMING("Gaming"),
    RECORDING("Recording"),
    HEAVY_AI("Heavy AI")
}

enum class ExecutionProfile(val label: String) {
    INTERACTIVE("Interactive"),
    OVERNIGHT("Overnight")
}

enum class PresenceMode(val label: String, val suppressSpeech: Boolean) {
    NORMAL("Normal", false),
    QUIET("Quiet", true),
    DND("Do Not Disturb", true),
    RECORDING("Recording", true),
    MEETING("Meeting", true),
    GAMING("Gaming", false),
    PRIVACY("Privacy", true)
}

enum class ListeningState(val notificationTitle: String) {
    OFF("Off"),
    LISTENING("Listening"),
    HEARING_YOU("Hearing you"),
    WORKING("Working"),
    PAUSED("Paused")
}

data class BhavyamConfig(
    val setupCompleted: Boolean = false,
    val listeningEnabled: Boolean = false,
    val accessibilityConsentGranted: Boolean = false,
    val ownerTimezone: String = "Asia/Kolkata",
    val workStart: String = "15:00",
    val personalTimeStart: String = "13:00",
    val personalTimeEnd: String = "15:00",
    val workPrepTime: String = "14:50",
    val focusReviewTime: String = "15:10",
    val uploadCadenceDays: Int = 3,
    val additionalSpendingLimitInr: Int = 0,
    val spentInrThisMonth: Double = 0.0,
    val autonomyMode: AutonomyMode = AutonomyMode.BALANCED,
    val disciplineMode: DisciplineMode = DisciplineMode.CONTEXTUAL,
    val resourceProfile: ResourceProfile = ResourceProfile.BALANCED,
    val executionProfile: ExecutionProfile = ExecutionProfile.INTERACTIVE,
    val presenceMode: PresenceMode = PresenceMode.NORMAL,
    val shutdownAfterOvernight: Boolean = false,
    val geminiLiveModelId: String = "gemini-4-live",
    val cloudSyncEndpoint: String = "",
    val preferredLanguage: String = "en-IN",
    val voiceRate: Float = 1.0f,
    val voicePitch: Float = 1.0f,
    val soundEffectsVolume: Float = 0.65f,
    val hapticsEnabled: Boolean = true,
    val reducedMotion: Boolean = false,
    val startupAudioEnabled: Boolean = true,
    val wakeSensitivity: Float = 0.55f,
    val customWakeModelPath: String = "",
    val screenObservationPaused: Boolean = false,
    val biometricLockEnabled: Boolean = false,
    val blockedPackagesCsv: String = ""
)

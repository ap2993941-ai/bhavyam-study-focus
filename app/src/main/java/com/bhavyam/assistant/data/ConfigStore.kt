package com.bhavyam.assistant.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.bhavyamDataStore by preferencesDataStore(name = "bhavyam_config")

class ConfigStore(private val context: Context) {

    private object Keys {
        val SETUP_COMPLETED = booleanPreferencesKey("setup_completed")
        val LISTENING_ENABLED = booleanPreferencesKey("listening_enabled")
        val ACCESSIBILITY_CONSENT = booleanPreferencesKey("accessibility_consent")
        val OWNER_TIMEZONE = stringPreferencesKey("owner_timezone")
        val WORK_START = stringPreferencesKey("work_start")
        val PERSONAL_START = stringPreferencesKey("personal_start")
        val PERSONAL_END = stringPreferencesKey("personal_end")
        val WORK_PREP = stringPreferencesKey("work_prep")
        val FOCUS_REVIEW = stringPreferencesKey("focus_review")
        val UPLOAD_CADENCE_DAYS = intPreferencesKey("upload_cadence_days")
        val SPENDING_LIMIT_INR = intPreferencesKey("spending_limit_inr")
        val SPENT_INR_MONTH = doublePreferencesKey("spent_inr_month")
        val AUTONOMY_MODE = stringPreferencesKey("autonomy_mode")
        val DISCIPLINE_MODE = stringPreferencesKey("discipline_mode")
        val RESOURCE_PROFILE = stringPreferencesKey("resource_profile")
        val EXECUTION_PROFILE = stringPreferencesKey("execution_profile")
        val PRESENCE_MODE = stringPreferencesKey("presence_mode")
        val SHUTDOWN_OVERNIGHT = booleanPreferencesKey("shutdown_overnight")
        val GEMINI_MODEL_ID = stringPreferencesKey("gemini_model_id")
        val CLOUD_ENDPOINT = stringPreferencesKey("cloud_endpoint")
        val PREFERRED_LANGUAGE = stringPreferencesKey("preferred_language")
        val VOICE_RATE = floatPreferencesKey("voice_rate")
        val VOICE_PITCH = floatPreferencesKey("voice_pitch")
        val SFX_VOLUME = floatPreferencesKey("sfx_volume")
        val HAPTICS = booleanPreferencesKey("haptics")
        val REDUCED_MOTION = booleanPreferencesKey("reduced_motion")
        val STARTUP_AUDIO = booleanPreferencesKey("startup_audio")
        val WAKE_SENSITIVITY = floatPreferencesKey("wake_sensitivity")
        val CUSTOM_WAKE_MODEL = stringPreferencesKey("custom_wake_model")
        val SCREEN_OBS_PAUSED = booleanPreferencesKey("screen_obs_paused")
        val BIOMETRIC_LOCK = booleanPreferencesKey("biometric_lock")
        val BLOCKED_PACKAGES = stringPreferencesKey("blocked_packages")
    }

    val configFlow: Flow<BhavyamConfig> = context.bhavyamDataStore.data.map { p ->
        BhavyamConfig(
            setupCompleted = p[Keys.SETUP_COMPLETED] ?: false,
            listeningEnabled = p[Keys.LISTENING_ENABLED] ?: false,
            accessibilityConsentGranted = p[Keys.ACCESSIBILITY_CONSENT] ?: false,
            ownerTimezone = p[Keys.OWNER_TIMEZONE] ?: "Asia/Kolkata",
            workStart = p[Keys.WORK_START] ?: "15:00",
            personalTimeStart = p[Keys.PERSONAL_START] ?: "13:00",
            personalTimeEnd = p[Keys.PERSONAL_END] ?: "15:00",
            workPrepTime = p[Keys.WORK_PREP] ?: "14:50",
            focusReviewTime = p[Keys.FOCUS_REVIEW] ?: "15:10",
            uploadCadenceDays = (p[Keys.UPLOAD_CADENCE_DAYS] ?: 3).coerceIn(1, 30),
            additionalSpendingLimitInr = (p[Keys.SPENDING_LIMIT_INR] ?: 0).coerceAtLeast(0),
            spentInrThisMonth = p[Keys.SPENT_INR_MONTH] ?: 0.0,
            autonomyMode = enumOrDefault(p[Keys.AUTONOMY_MODE], AutonomyMode.BALANCED),
            disciplineMode = enumOrDefault(p[Keys.DISCIPLINE_MODE], DisciplineMode.CONTEXTUAL),
            resourceProfile = enumOrDefault(p[Keys.RESOURCE_PROFILE], ResourceProfile.BALANCED),
            executionProfile = enumOrDefault(p[Keys.EXECUTION_PROFILE], ExecutionProfile.INTERACTIVE),
            presenceMode = enumOrDefault(p[Keys.PRESENCE_MODE], PresenceMode.NORMAL),
            shutdownAfterOvernight = p[Keys.SHUTDOWN_OVERNIGHT] ?: false,
            geminiLiveModelId = p[Keys.GEMINI_MODEL_ID] ?: "gemini-4-live",
            cloudSyncEndpoint = p[Keys.CLOUD_ENDPOINT] ?: "",
            preferredLanguage = p[Keys.PREFERRED_LANGUAGE] ?: "en-IN",
            voiceRate = (p[Keys.VOICE_RATE] ?: 1.0f).coerceIn(0.6f, 1.8f),
            voicePitch = (p[Keys.VOICE_PITCH] ?: 1.0f).coerceIn(0.6f, 1.6f),
            soundEffectsVolume = (p[Keys.SFX_VOLUME] ?: 0.65f).coerceIn(0f, 1f),
            hapticsEnabled = p[Keys.HAPTICS] ?: true,
            reducedMotion = p[Keys.REDUCED_MOTION] ?: false,
            startupAudioEnabled = p[Keys.STARTUP_AUDIO] ?: true,
            wakeSensitivity = (p[Keys.WAKE_SENSITIVITY] ?: 0.55f).coerceIn(0.1f, 0.95f),
            customWakeModelPath = p[Keys.CUSTOM_WAKE_MODEL] ?: "",
            screenObservationPaused = p[Keys.SCREEN_OBS_PAUSED] ?: false,
            biometricLockEnabled = p[Keys.BIOMETRIC_LOCK] ?: false,
            blockedPackagesCsv = p[Keys.BLOCKED_PACKAGES] ?: ""
        )
    }

    suspend fun current(): BhavyamConfig = configFlow.first()

    suspend fun update(transform: (BhavyamConfig) -> BhavyamConfig) {
        val next = transform(current())
        save(next)
    }

    suspend fun save(c: BhavyamConfig) {
        context.bhavyamDataStore.edit { p ->
            p[Keys.SETUP_COMPLETED] = c.setupCompleted
            p[Keys.LISTENING_ENABLED] = c.listeningEnabled
            p[Keys.ACCESSIBILITY_CONSENT] = c.accessibilityConsentGranted
            p[Keys.OWNER_TIMEZONE] = c.ownerTimezone
            p[Keys.WORK_START] = c.workStart
            p[Keys.PERSONAL_START] = c.personalTimeStart
            p[Keys.PERSONAL_END] = c.personalTimeEnd
            p[Keys.WORK_PREP] = c.workPrepTime
            p[Keys.FOCUS_REVIEW] = c.focusReviewTime
            p[Keys.UPLOAD_CADENCE_DAYS] = c.uploadCadenceDays.coerceIn(1, 30)
            p[Keys.SPENDING_LIMIT_INR] = c.additionalSpendingLimitInr.coerceAtLeast(0)
            p[Keys.SPENT_INR_MONTH] = c.spentInrThisMonth.coerceAtLeast(0.0)
            p[Keys.AUTONOMY_MODE] = c.autonomyMode.name
            p[Keys.DISCIPLINE_MODE] = c.disciplineMode.name
            p[Keys.RESOURCE_PROFILE] = c.resourceProfile.name
            p[Keys.EXECUTION_PROFILE] = c.executionProfile.name
            p[Keys.PRESENCE_MODE] = c.presenceMode.name
            p[Keys.SHUTDOWN_OVERNIGHT] = c.shutdownAfterOvernight
            p[Keys.GEMINI_MODEL_ID] = c.geminiLiveModelId.ifBlank { "gemini-4-live" }
            p[Keys.CLOUD_ENDPOINT] = c.cloudSyncEndpoint
            p[Keys.PREFERRED_LANGUAGE] = c.preferredLanguage
            p[Keys.VOICE_RATE] = c.voiceRate.coerceIn(0.6f, 1.8f)
            p[Keys.VOICE_PITCH] = c.voicePitch.coerceIn(0.6f, 1.6f)
            p[Keys.SFX_VOLUME] = c.soundEffectsVolume.coerceIn(0f, 1f)
            p[Keys.HAPTICS] = c.hapticsEnabled
            p[Keys.REDUCED_MOTION] = c.reducedMotion
            p[Keys.STARTUP_AUDIO] = c.startupAudioEnabled
            p[Keys.WAKE_SENSITIVITY] = c.wakeSensitivity.coerceIn(0.1f, 0.95f)
            p[Keys.CUSTOM_WAKE_MODEL] = c.customWakeModelPath
            p[Keys.SCREEN_OBS_PAUSED] = c.screenObservationPaused
            p[Keys.BIOMETRIC_LOCK] = c.biometricLockEnabled
            p[Keys.BLOCKED_PACKAGES] = c.blockedPackagesCsv
        }
    }

    suspend fun setListeningEnabled(enabled: Boolean) = update { it.copy(listeningEnabled = enabled) }
    suspend fun setAccessibilityConsent(granted: Boolean) = update { it.copy(accessibilityConsentGranted = granted) }
    suspend fun setSetupCompleted(done: Boolean) = update { it.copy(setupCompleted = done) }

    private inline fun <reified T : Enum<T>> enumOrDefault(raw: String?, fallback: T): T {
        if (raw.isNullOrBlank()) return fallback
        return runCatching { enumValueOf<T>(raw) }.getOrDefault(fallback)
    }
}

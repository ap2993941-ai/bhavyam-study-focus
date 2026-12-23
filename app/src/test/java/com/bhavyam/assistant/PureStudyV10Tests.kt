package com.bhavyam.assistant

import com.bhavyam.assistant.focus.FocusAudioPreset
import com.bhavyam.assistant.focus.FocusBlockEngine
import com.bhavyam.assistant.focus.FocusConfigState
import com.bhavyam.assistant.focus.FocusPreferencesStore
import com.bhavyam.assistant.focus.FocusVerdict
import com.bhavyam.assistant.study.StudyCommandRouter
import com.bhavyam.assistant.study.StudyVoiceIntent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PureStudyV10Tests {

    @Test
    fun studyCommandRouter_parsesAllPureStudyCommandsWithoutPersonas() {
        assertEquals(StudyVoiceIntent.StartFocus(45, false), StudyCommandRouter.parse("Start focus 45 min"))
        assertEquals(StudyVoiceIntent.StartFocus(25, true), StudyCommandRouter.parse("Start focus 25 min strict"))
        assertEquals(StudyVoiceIntent.EnableStrictMode, StudyCommandRouter.parse("Strict mode on"))
        assertEquals(StudyVoiceIntent.BlockShorts, StudyCommandRouter.parse("Block shorts"))
        assertEquals(StudyVoiceIntent.BlockAdultSites, StudyCommandRouter.parse("Block adult sites"))
        assertEquals(StudyVoiceIntent.OpenQuiz, StudyCommandRouter.parse("Quiz banao"))
        assertEquals(StudyVoiceIntent.SummarizeNotes, StudyCommandRouter.parse("Notes summarize karo"))
        assertEquals(StudyVoiceIntent.BuildRevisionPlan, StudyCommandRouter.parse("Revision plan banao"))
        assertEquals(StudyVoiceIntent.Status, StudyCommandRouter.parse("Status"))
        assertEquals(StudyVoiceIntent.StopFocus, StudyCommandRouter.parse("Stop focus"))
    }

    @Test
    fun strictModeAndSoundscapesAndWellBeingPersistCleanly() {
        val state = FocusConfigState(
            bedtimeWindDownEnabled = true,
            hydrationReminderEnabled = true,
            stretchReminderEnabled = true,
            faceDownDeepWorkOptIn = true,
            soundVolume = 0.72f,
            streakFreezeAvailable = 2
        )
        val restored = FocusPreferencesStore.fromJson(FocusPreferencesStore.toJson(state))
        assertTrue(restored.bedtimeWindDownEnabled)
        assertTrue(restored.hydrationReminderEnabled)
        assertTrue(restored.stretchReminderEnabled)
        assertTrue(restored.faceDownDeepWorkOptIn)
        assertEquals(0.72f, restored.soundVolume, 0.01f)
        assertEquals(2, restored.streakFreezeAvailable)

        // All v10.0 soundscapes present
        val names = FocusAudioPreset.entries.map { it.name }.toSet()
        assertTrue("RAIN_WASH" in names)
        assertTrue("THUNDERSTORM" in names)
        assertTrue("BROWN_NOISE" in names)
        assertTrue("WHITE_NOISE" in names)
        assertTrue("LOFI_HUM" in names)
        assertTrue("BINAURAL_40HZ" in names)
    }

    @Test
    fun protectedAppsNeverBlockedInStrictMode() {
        val now = 1_760_000_000_000L
        val strict = FocusBlockEngine.startFocusSession(
            FocusConfigState(blockAllAppsInFocus = true),
            minutes = 60,
            strictMode = true,
            nowMs = now
        )
        assertTrue(FocusBlockEngine.isStrictSessionActive(strict, now))
        assertFalse(FocusBlockEngine.canStopOrPauseSession(strict, now))
        assertEquals(FocusVerdict.ALLOW, FocusBlockEngine.evaluateAppAccess("com.android.dialer", 0, strict, now).verdict)
        assertEquals(FocusVerdict.ALLOW, FocusBlockEngine.evaluateAppAccess("com.samsung.android.dialer", 0, strict, now).verdict)
        assertEquals(FocusVerdict.ALLOW, FocusBlockEngine.evaluateAppAccess("com.android.settings", 0, strict, now).verdict)
        assertEquals(FocusVerdict.BLOCK_APP, FocusBlockEngine.evaluateAppAccess("com.instagram.android", 0, strict, now).verdict)
    }
}

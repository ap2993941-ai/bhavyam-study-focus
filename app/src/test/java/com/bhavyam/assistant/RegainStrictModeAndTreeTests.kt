package com.bhavyam.assistant

import com.bhavyam.assistant.study.StudyCommandRouter
import com.bhavyam.assistant.study.StudyVoiceIntent
import com.bhavyam.assistant.focus.AppCategory
import com.bhavyam.assistant.focus.FocusBlockEngine
import com.bhavyam.assistant.focus.FocusConfigState
import com.bhavyam.assistant.focus.FocusPreferencesStore
import com.bhavyam.assistant.focus.FocusVerdict
import com.bhavyam.assistant.focus.ForestTreeState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RegainStrictModeAndTreeTests {

    @Test
    fun strictSessionLocksUntilZeroAndAllowsCallsEmergencyAndSettings() {
        val t0 = 1_700_000_000_000L
        val started = FocusBlockEngine.startFocusSession(
            state = FocusConfigState(),
            minutes = 25,
            strictMode = true,
            subject = "Physics",
            nowMs = t0
        )
        assertTrue(FocusBlockEngine.isStrictSessionActive(started, t0 + 1000L))
        assertFalse(FocusBlockEngine.canStopOrPauseSession(started, t0 + 1000L))

        // Pause / Cancel / Emergency Unlock MUST all be blocked while Strict session is active
        val afterPause = FocusBlockEngine.pauseActiveSession(started, t0 + 5_000L)
        assertTrue(afterPause.activeSessionRunning)
        assertNull(afterPause.activeSessionPausedRemainingSec)

        val afterCancel = FocusBlockEngine.cancelActiveSession(started, t0 + 5_000L)
        assertTrue(afterCancel.activeSessionRunning)
        assertTrue(afterCancel.forestTrees.isEmpty())

        assertFalse(FocusBlockEngine.isEmergencyUnlockReady(started.copy(emergencyUnlockRequestedAtMs = t0 - 999_999L), t0 + 1000L))
        assertFalse(FocusBlockEngine.isEmergencyUnlockActive(started.copy(emergencyUnlockActiveUntilMs = t0 + 999_999L), t0 + 1000L))

        // Phone, dialers, emergency, Android Settings, permission dialogs & whitelist ALWAYS allowed
        assertEquals(FocusVerdict.ALLOW, FocusBlockEngine.evaluateAppAccess("com.android.dialer", 999, started, t0 + 1000L).verdict)
        assertEquals(FocusVerdict.ALLOW, FocusBlockEngine.evaluateAppAccess("com.samsung.android.dialer", 999, started, t0 + 1000L).verdict)
        assertEquals(FocusVerdict.ALLOW, FocusBlockEngine.evaluateAppAccess("com.android.incallui", 999, started, t0 + 1000L).verdict)
        assertEquals(FocusVerdict.ALLOW, FocusBlockEngine.evaluateAppAccess("com.android.emergency", 999, started, t0 + 1000L).verdict)
        assertEquals(FocusVerdict.ALLOW, FocusBlockEngine.evaluateAppAccess("com.android.settings", 999, started, t0 + 1000L).verdict)
        assertEquals(FocusVerdict.ALLOW, FocusBlockEngine.evaluateAppAccess("com.samsung.android.settings", 999, started, t0 + 1000L).verdict)
        assertEquals(FocusVerdict.ALLOW, FocusBlockEngine.evaluateAppAccess("com.google.android.permissioncontroller", 999, started, t0 + 1000L).verdict)
        assertEquals(FocusVerdict.ALLOW, FocusBlockEngine.evaluateAppAccess("com.google.android.keep", 999, started, t0 + 1000L).verdict)

        // Completion grows healthy tree, updates XP & subject minutes
        val done = FocusBlockEngine.completeActiveSession(started, "2026-12-23")
        assertFalse(done.activeSessionRunning)
        assertEquals(ForestTreeState.HEALTHY, done.forestTrees.last().state)
        assertEquals(75, done.xpPoints) // 25 * 2 * 1.5
        assertEquals(25, done.subjectMinutes["Physics"])
        assertFalse(done.lastTreeWilted)
    }

    @Test
    fun nonStrictSessionAllowsPauseCancelAndWiltsTreePlusPersistsAcrossJson() {
        val t0 = 1_700_000_000_000L
        val started = FocusBlockEngine.startFocusSession(
            state = FocusConfigState(),
            minutes = 30,
            strictMode = false,
            subject = "DSA",
            nowMs = t0
        )
        assertFalse(FocusBlockEngine.isStrictSessionActive(started, t0 + 1000L))
        assertTrue(FocusBlockEngine.canStopOrPauseSession(started, t0 + 1000L))

        val paused = FocusBlockEngine.pauseActiveSession(started, t0 + 10_000L)
        assertEquals(1790, paused.activeSessionPausedRemainingSec)

        val cancelled = FocusBlockEngine.cancelActiveSession(paused, t0 + 12_000L)
        assertFalse(cancelled.activeSessionRunning)
        assertTrue(cancelled.lastTreeWilted)
        assertEquals(ForestTreeState.WILTED, cancelled.forestTrees.last().state)

        // Round-trip persistence check
        val blockedLogged = FocusBlockEngine.recordBlockedAttempt(cancelled, "2026-12-23")
        val json = FocusPreferencesStore.toJson(blockedLogged)
        val restored = FocusPreferencesStore.fromJson(json)
        assertTrue(restored.lastTreeWilted)
        assertEquals(1, restored.forestTrees.size)
        assertEquals(1, restored.dailyStats.find { it.dateIso == "2026-12-23" }?.blockedAttempts)
    }

    @Test
    fun categoriesTreeLevelsTimerFormattingAndNewVoiceCommandsWork() {
        assertEquals(AppCategory.SOCIAL, FocusBlockEngine.classifyAppCategory("com.instagram.android", "Instagram"))
        assertEquals(AppCategory.VIDEO, FocusBlockEngine.classifyAppCategory("com.google.android.youtube", "YouTube"))
        assertEquals(AppCategory.GAMING, FocusBlockEngine.classifyAppCategory("com.pubg.imobile", "BGMI"))
        assertEquals(AppCategory.ADULT, FocusBlockEngine.classifyAppCategory("com.example.xxxviewer", "Adult 18+"))
        assertEquals(AppCategory.OTHER, FocusBlockEngine.classifyAppCategory("com.google.android.keep", "Keep Notes"))

        assertEquals(1, FocusBlockEngine.treeLevelForMinutes(15).level)
        assertEquals("Seed", FocusBlockEngine.treeLevelForMinutes(15).title)
        assertEquals(2, FocusBlockEngine.treeLevelForMinutes(90).level)
        assertEquals(3, FocusBlockEngine.treeLevelForMinutes(200).level)
        assertEquals("Small Plant", FocusBlockEngine.treeLevelForMinutes(200).title)
        assertEquals(4, FocusBlockEngine.treeLevelForMinutes(500).level)
        assertEquals(5, FocusBlockEngine.treeLevelForMinutes(950).level)

        assertEquals("00:25:00", FocusBlockEngine.formatTimerFullHms(25 * 60))
        assertEquals("01:30:05", FocusBlockEngine.formatTimerFullHms(5405))

        assertEquals(StudyVoiceIntent.EnableStrictMode, StudyCommandRouter.parse("strict mode on"))
        assertEquals(StudyVoiceIntent.StopFocus, StudyCommandRouter.parse("stop focus"))
        assertEquals(StudyVoiceIntent.StartFocus(25, false), StudyCommandRouter.parse("start focus 25 min"))
        assertEquals(StudyVoiceIntent.BlockShorts, StudyCommandRouter.parse("block shorts"))
        assertEquals(StudyVoiceIntent.BlockAdultSites, StudyCommandRouter.parse("block adult sites"))
        assertEquals(StudyVoiceIntent.Status, StudyCommandRouter.parse("status"))
    }
}

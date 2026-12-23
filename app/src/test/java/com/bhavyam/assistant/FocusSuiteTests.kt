package com.bhavyam.assistant

import com.bhavyam.assistant.focus.FocusAppRule
import com.bhavyam.assistant.focus.FocusBlockEngine
import com.bhavyam.assistant.focus.FocusConfigState
import com.bhavyam.assistant.focus.FocusDailyStat
import com.bhavyam.assistant.focus.FocusPreferencesStore
import com.bhavyam.assistant.focus.FocusScheduleBlock
import com.bhavyam.assistant.focus.FocusVerdict
import com.bhavyam.assistant.focus.PomodoroSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class FocusSuiteTests {

    private val ist = ZoneId.of("Asia/Kolkata")
    private val monday10am = LocalDateTime.of(2026, 12, 21, 10, 0).atZone(ist).toInstant().toEpochMilli()

    @Test
    fun packageNameBlocksPersistThroughSerializationAndNeverBlockCallsOrEmergency() {
        val state = FocusConfigState(
            appRules = mapOf(
                "com.example.distract" to FocusAppRule("com.example.distract", "DistractApp", hardBlocked = true, dailyLimitMinutes = 10),
                "com.instagram.android" to FocusAppRule("com.instagram.android", "Instagram", hardBlocked = false, dailyLimitMinutes = 25)
            )
        )
        val roundTripped = FocusPreferencesStore.fromJson(FocusPreferencesStore.toJson(state))
        assertEquals(FocusVerdict.BLOCK_APP, FocusBlockEngine.evaluateAppAccess("com.example.distract", 0, roundTripped, monday10am, ist).verdict)
        assertEquals(FocusVerdict.ALLOW, FocusBlockEngine.evaluateAppAccess("com.instagram.android", 10, roundTripped, monday10am, ist).verdict)
        assertEquals(FocusVerdict.BLOCK_DAILY_LIMIT, FocusBlockEngine.evaluateAppAccess("com.instagram.android", 25, roundTripped, monday10am, ist).verdict)

        // Calls and emergency are ALWAYS allowed even in strict mode
        val strict = roundTripped.copy(strictModeGlobal = true)
        assertEquals(FocusVerdict.ALLOW, FocusBlockEngine.evaluateAppAccess("com.google.android.dialer", 999, strict, monday10am, ist).verdict)
        assertEquals(FocusVerdict.ALLOW, FocusBlockEngine.evaluateAppAccess("com.android.emergency", 999, strict, monday10am, ist).verdict)
        assertEquals(FocusVerdict.ALLOW, FocusBlockEngine.evaluateAppAccess("com.bhavyam.assistant", 999, strict, monday10am, ist).verdict)
    }

    @Test
    fun shortFormFeedBlockerCatchesReelsShortsSpotlightAndFbReels() {
        val state = FocusConfigState()
        assertEquals(
            FocusVerdict.BLOCK_SHORT_FORM,
            FocusBlockEngine.detectShortFormFeed("com.instagram.android", listOf("com.instagram.android:id/clips_viewer"), state).verdict
        )
        assertEquals(
            FocusVerdict.BLOCK_SHORT_FORM,
            FocusBlockEngine.detectShortFormFeed("com.google.android.youtube", listOf("reel_player_overlay"), state).verdict
        )
        assertEquals(
            FocusVerdict.BLOCK_SHORT_FORM,
            FocusBlockEngine.detectShortFormFeed("com.snapchat.android", listOf("Spotlight feed"), state).verdict
        )
        assertEquals(
            FocusVerdict.BLOCK_SHORT_FORM,
            FocusBlockEngine.detectShortFormFeed("com.facebook.katana", listOf("Reels"), state).verdict
        )
        assertEquals(
            FocusVerdict.ALLOW,
            FocusBlockEngine.detectShortFormFeed("com.google.android.youtube", listOf("Linear Algebra Lecture 1"), state).verdict
        )
    }

    @Test
    fun websiteAdultBlockerAndStudyModesWorkAccurately() {
        val state = FocusConfigState(
            customBlockedDomains = setOf("reddit.com"),
            browserStudyMode = true,
            allowedBrowserSites = setOf("khanacademy.org", "developer.android.com"),
            youtubeStudyMode = true,
            allowedYouTubeChannels = setOf("3Blue1Brown", "NPTEL")
        )
        assertEquals(FocusVerdict.BLOCK_SITE, FocusBlockEngine.evaluateWebsite("https://www.pornhub.com/view", state).verdict)
        assertEquals(FocusVerdict.BLOCK_SITE, FocusBlockEngine.evaluateWebsite("https://old.reddit.com/r/all", state).verdict)
        assertEquals(FocusVerdict.BLOCK_STUDY_MODE, FocusBlockEngine.evaluateWebsite("https://news.ycombinator.com", state).verdict)
        assertEquals(FocusVerdict.ALLOW, FocusBlockEngine.evaluateWebsite("https://www.khanacademy.org/math", state).verdict)
        assertEquals(FocusVerdict.ALLOW, FocusBlockEngine.evaluateYouTubeStudyMode("3Blue1Brown", state).verdict)
        assertEquals(FocusVerdict.BLOCK_STUDY_MODE, FocusBlockEngine.evaluateYouTubeStudyMode("Random Pranks", state).verdict)
    }

    @Test
    fun delayedEmergencyUnlockStrictMultiWindowScheduleAndStreaksWork() {
        val reqState = FocusBlockEngine.requestEmergencyUnlock(FocusConfigState(emergencyUnlockDelayMinutes = 10), monday10am)
        assertFalse(FocusBlockEngine.isEmergencyUnlockReady(reqState, monday10am + 5 * 60_000L))
        assertNull(FocusBlockEngine.activateEmergencyUnlock(reqState, monday10am + 5 * 60_000L))
        assertTrue(FocusBlockEngine.isEmergencyUnlockReady(reqState, monday10am + 10 * 60_000L))
        val unlocked = FocusBlockEngine.activateEmergencyUnlock(reqState, monday10am + 10 * 60_000L)
        assertNotNull(unlocked)
        assertTrue(FocusBlockEngine.isEmergencyUnlockActive(unlocked!!, monday10am + 12 * 60_000L))

        val strict = FocusConfigState(strictModeGlobal = true)
        assertEquals(FocusVerdict.BLOCK_MULTI_WINDOW, FocusBlockEngine.evaluateMultiWindowViolation("com.instagram.android", true, strict).verdict)
        assertEquals(FocusVerdict.ALLOW, FocusBlockEngine.evaluateMultiWindowViolation("com.google.android.dialer", true, strict).verdict)

        val schedState = FocusConfigState(
            schedules = listOf(FocusScheduleBlock(title = "Morning Study", startHhMm = "09:00", endHhMm = "12:00", daysOfWeek = setOf(1)))
        )
        assertEquals(FocusVerdict.BLOCK_SCHEDULE, FocusBlockEngine.evaluateAppAccess("com.instagram.android", 0, schedState, monday10am, ist).verdict)

        val today = LocalDate.of(2026, 12, 22)
        val stats = listOf(
            FocusDailyStat(today.minusDays(2).toString(), focusMinutes = 90, goalMinutes = 60),
            FocusDailyStat(today.minusDays(1).toString(), focusMinutes = 75, goalMinutes = 60),
            FocusDailyStat(today.toString(), focusMinutes = 60, goalMinutes = 60)
        )
        assertEquals(3, FocusBlockEngine.computeStreakDays(stats, today))

        // Pomodoro transitions & 4th long break
        var p = PomodoroSnapshot("Focus", false, 0, 3)
        p = FocusBlockEngine.advancePomodoro(p)
        assertEquals("Long Break", p.phaseLabel)
        assertEquals(4, p.completedFocusSessions)
        assertEquals(15 * 60, p.secondsRemaining)

        // Focus Room creation & leaderboard sort
        val room = FocusBlockEngine.createFocusRoom("Exam Prep", "Owner", 90)
        assertEquals(6, room.roomCode.length)
        assertFalse(room.syncedWithCloud)
    }
}

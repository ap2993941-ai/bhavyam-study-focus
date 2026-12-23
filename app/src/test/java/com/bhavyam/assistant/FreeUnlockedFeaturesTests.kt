package com.bhavyam.assistant

import com.bhavyam.assistant.focus.FocusBlockEngine
import com.bhavyam.assistant.focus.FocusConfigState
import com.bhavyam.assistant.focus.FocusPreferencesStore
import com.bhavyam.assistant.focus.FocusVerdict
import com.bhavyam.assistant.focus.SpecialAppMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FreeUnlockedFeaturesTests {

    @Test
    fun specialAppsYouTubeAndBrowserStudyModesWorkWithoutPaywall() {
        val ytBlocked = FocusConfigState(youtubeMode = SpecialAppMode.BLOCK_ALL)
        assertEquals(FocusVerdict.BLOCK_APP, FocusBlockEngine.evaluateAppAccess("com.google.android.youtube", 0, ytBlocked).verdict)

        val ytStudy = FocusConfigState(youtubeMode = SpecialAppMode.STUDY_MODE, blockYoutubeHomeFeedInStudy = true)
        assertEquals(FocusVerdict.ALLOW, FocusBlockEngine.evaluateAppAccess("com.google.android.youtube", 0, ytStudy).verdict)
        assertEquals(
            FocusVerdict.BLOCK_SHORT_FORM,
            FocusBlockEngine.detectYouTubeStudyViolation(listOf("shorts_shelf", "Funny clip"), ytStudy).verdict
        )
        assertEquals(
            FocusVerdict.BLOCK_STUDY_MODE,
            FocusBlockEngine.detectYouTubeStudyViolation(listOf("rich_grid", "Home feed"), ytStudy).verdict
        )
        assertEquals(
            FocusVerdict.ALLOW,
            FocusBlockEngine.detectYouTubeStudyViolation(listOf("search_edit_text"), ytStudy).verdict
        )
        assertEquals(
            FocusVerdict.ALLOW,
            FocusBlockEngine.detectYouTubeStudyViolation(listOf("3Blue1Brown", "Linear Algebra lecture"), ytStudy).verdict
        )

        val brBlocked = FocusConfigState(browserMode = SpecialAppMode.BLOCK_ALL)
        assertEquals(FocusVerdict.BLOCK_APP, FocusBlockEngine.evaluateAppAccess("com.android.chrome", 0, brBlocked).verdict)

        val brStudy = FocusConfigState(browserMode = SpecialAppMode.STUDY_MODE)
        assertEquals(FocusVerdict.ALLOW, FocusBlockEngine.evaluateAppAccess("com.android.chrome", 0, brStudy).verdict)
        assertEquals(
            FocusVerdict.BLOCK_STUDY_MODE,
            FocusBlockEngine.evaluateBrowserContent("https://reddit.com/r/memes", emptyList(), brStudy).verdict
        )
        assertEquals(
            FocusVerdict.ALLOW,
            FocusBlockEngine.evaluateBrowserContent("https://khanacademy.org/math", emptyList(), brStudy).verdict
        )
    }

    @Test
    fun launcherBypassGuardNotificationBlockAndMidnightDailyLimitWorkSafely() {
        val t0 = 1_700_000_000_000L
        val strict = FocusBlockEngine.startFocusSession(
            FocusConfigState(blockHomeBypassInStrict = true, blockNotificationsFromBlockedApps = true),
            minutes = 30,
            strictMode = true,
            nowMs = t0
        ).let {
            it.copy(appRules = it.appRules + ("com.instagram.android" to it.appRules["com.instagram.android"]!!.copy(hardBlocked = true)))
        }

        // Home launcher bypass blocked during active Strict session
        assertTrue(FocusBlockEngine.shouldBlockLauncherInStrict("com.sec.android.app.launcher", strict, t0 + 1000L))
        assertTrue(FocusBlockEngine.shouldBlockLauncherInStrict("com.google.android.apps.nexuslauncher", strict, t0 + 1000L))
        // Calls, Emergency & Settings NEVER blocked!
        assertFalse(FocusBlockEngine.shouldBlockLauncherInStrict("com.samsung.android.dialer", strict, t0 + 1000L))
        assertFalse(FocusBlockEngine.shouldBlockLauncherInStrict("com.android.emergency", strict, t0 + 1000L))
        assertFalse(FocusBlockEngine.shouldBlockLauncherInStrict("com.android.settings", strict, t0 + 1000L))

        // Notifications suppressed from blocked apps during active focus only
        assertTrue(FocusBlockEngine.shouldBlockNotification("com.instagram.android", strict, t0 + 1000L))
        assertFalse(FocusBlockEngine.shouldBlockNotification("com.samsung.android.dialer", strict, t0 + 1000L))
        assertFalse(FocusBlockEngine.shouldBlockNotification("com.android.settings", strict, t0 + 1000L))
        assertFalse(FocusBlockEngine.shouldBlockNotification("com.instagram.android", strict.copy(activeSessionRunning = false), t0 + 1000L))

        // Starter Chrome 2h 20m & YouTube 1h 40m limits + midnight reset message
        val base = FocusConfigState()
        assertEquals("2h 20m", FocusBlockEngine.formatLimitMinutes(base.appRules["com.android.chrome"]!!.dailyLimitMinutes))
        assertEquals("1h 40m", FocusBlockEngine.formatLimitMinutes(base.appRules["com.google.android.youtube"]!!.dailyLimitMinutes))
        val hit = FocusBlockEngine.evaluateAppAccess("com.android.chrome", 140, base)
        assertEquals(FocusVerdict.BLOCK_DAILY_LIMIT, hit.verdict)
        assertTrue(hit.reason.contains("midnight", ignoreCase = true))
    }

    @Test
    fun onboardingDefaultsAndJsonRoundTripPreserveAllUnlockedFields() {
        val after = FocusBlockEngine.applyDistractionOnboardingDefaults(
            FocusConfigState(),
            setOf("Shorts & reels", "YouTube videos", "Mobile games", "Websites")
        )
        assertTrue(after.onboardingCompleted)
        assertEquals(SpecialAppMode.STUDY_MODE, after.youtubeMode)
        assertEquals(SpecialAppMode.STUDY_MODE, after.browserMode)
        assertTrue(after.blockShorts && after.blockReels)
        assertTrue(after.appRules["com.pubg.imobile"]?.hardBlocked == true)

        val restored = FocusPreferencesStore.fromJson(FocusPreferencesStore.toJson(after))
        assertTrue(restored.onboardingCompleted)
        assertEquals(after.selectedDistractions, restored.selectedDistractions)
        assertEquals(SpecialAppMode.STUDY_MODE, restored.youtubeMode)
        assertEquals(SpecialAppMode.STUDY_MODE, restored.browserMode)
        assertTrue(restored.blockNotificationsFromBlockedApps)
        assertTrue(restored.blockHomeBypassInStrict)
        assertTrue(restored.blockYoutubeHomeFeedInStudy)
    }
}

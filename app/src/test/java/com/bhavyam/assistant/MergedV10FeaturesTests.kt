package com.bhavyam.assistant

import com.bhavyam.assistant.focus.FirebaseRulesHelper
import com.bhavyam.assistant.focus.FocusAppRule
import com.bhavyam.assistant.focus.FocusBackupCodec
import com.bhavyam.assistant.focus.FocusBlockEngine
import com.bhavyam.assistant.focus.FocusConfigState
import com.bhavyam.assistant.focus.FocusPreferencesStore
import com.bhavyam.assistant.focus.FocusVerdict
import com.bhavyam.assistant.focus.RewardsEngine
import com.bhavyam.assistant.focus.ShortFormTargets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class MergedV10FeaturesTests {

    @Test
    fun rewardsEngine_creditsCoinsGoalBonusAndStreakOncePerDay() {
        val today = "2026-12-23"
        val base = FocusConfigState(dailyFocusGoalMinutes = 60)
        val after40 = RewardsEngine.creditStudyMinutes(base, 40, "DSA", today)
        assertEquals(40, after40.coins)
        assertEquals(40, after40.totalStudyMinutes)
        assertTrue(after40.claimedRewards.isEmpty())

        // Cross daily goal (40 + 30 = 70 >= 60): gets 30 + (100 + 1*5) = 135 more coins
        val after70 = RewardsEngine.creditStudyMinutes(after40, 30, "Physics", today)
        assertEquals(40 + 30 + 105, after70.coins)
        assertEquals(70, after70.totalStudyMinutes)
        assertEquals(1, after70.bestStreak)
        assertTrue("goal:$today" in after70.claimedRewards)

        // Additional session same day gets 1 coin/min only (no duplicate goal bonus)
        val after90 = RewardsEngine.creditStudyMinutes(after70, 20, "Math", today)
        assertEquals(after70.coins + 20, after90.coins)
    }

    @Test
    fun rewardsEngine_challengesBadgesLevelAndRedeemLimitsWork() {
        val today = LocalDate.of(2026, 12, 23)
        val todayIso = today.toString()
        var s = FocusConfigState(dailyFocusGoalMinutes = 60)
        s = RewardsEngine.creditStudyMinutes(s, 95, "DSA", todayIso)
        val (afterDaily, dailyMsg) = RewardsEngine.claimDailyChallenge(s, todayIso)
        assertTrue(dailyMsg.contains("+50"))
        assertEquals(s.coins + 50, afterDaily.coins)

        // Duplicate daily claim rejected
        val (dupDaily, _) = RewardsEngine.claimDailyChallenge(afterDaily, todayIso)
        assertEquals(afterDaily.coins, dupDaily.coins)

        // Weekly challenge (600m)
        s = RewardsEngine.creditStudyMinutes(afterDaily, 520, "Math", todayIso)
        assertEquals(3, RewardsEngine.levelForMinutes(s.totalStudyMinutes)) // 615 / 300 + 1 = 3
        val unlockedKeys = RewardsEngine.unlockedBadges(s.totalStudyMinutes).map { it.key }
        assertTrue("starter" in unlockedKeys)
        assertTrue("focused" in unlockedKeys)
        assertEquals("Starter (1h)", RewardsEngine.badgeLabel("🌱 Starter (1h)"))
        val (afterWeekly, weeklyMsg) = RewardsEngine.claimWeeklyChallenge(s, today)
        assertTrue(weeklyMsg.contains("+300"))

        // +5m Shorts redeem locked during active Focus session
        val activeFocus = FocusBlockEngine.startFocusSession(afterWeekly, 25, strictMode = false)
        val (blockedRedeem, blockedMsg) = RewardsEngine.redeemShortFormBonus(activeFocus, ShortFormTargets.YT_SHORTS, todayIso)
        assertEquals(activeFocus.coins, blockedRedeem.coins)
        assertTrue(blockedMsg.lowercase().contains("locked"))

        // Outside focus: max 2 redeems/day
        val (r1, _) = RewardsEngine.redeemShortFormBonus(afterWeekly, ShortFormTargets.YT_SHORTS, todayIso)
        val (r2, _) = RewardsEngine.redeemShortFormBonus(r1, ShortFormTargets.YT_SHORTS, todayIso)
        val (r3, r3Msg) = RewardsEngine.redeemShortFormBonus(r2, ShortFormTargets.YT_SHORTS, todayIso)
        assertEquals(afterWeekly.coins - 400, r2.coins)
        assertEquals(r2.coins, r3.coins)
        assertTrue(r3Msg.contains("max 2/day"))
        assertEquals(1200, ShortFormTargets.limitSeconds(r2, ShortFormTargets.YT_SHORTS))

        // Custom prize redeem (500 coins)
        val rich = r2.copy(coins = 600)
        val (afterPrize, prizeMsg) = RewardsEngine.redeemCustomPrize(rich, "Movie episode", todayIso)
        assertEquals(100, afterPrize.coins)
        assertTrue(prizeMsg.contains("Movie episode"))
    }

    @Test
    fun shortFormTargets_youtubeBudgetLinkingAndOneMinuteWarning() {
        val today = "2026-12-23"
        val base = FocusConfigState(
            targetEnabled = mapOf(ShortFormTargets.YT_VIDEOS to true, ShortFormTargets.YT_SHORTS to true),
            targetLimitSecToday = mapOf(ShortFormTargets.YT_VIDEOS to 120, ShortFormTargets.YT_SHORTS to 600),
            targetStatsDateIso = today
        )
        val (tick1, warn1) = ShortFormTargets.tickTargetUsage(base, ShortFormTargets.YT_VIDEOS, 65, today)
        assertTrue(warn1)
        assertFalse(ShortFormTargets.isYoutubeBudgetLinkedExhausted(tick1, ShortFormTargets.YT_SHORTS))

        val (tick2, _) = ShortFormTargets.tickTargetUsage(tick1, ShortFormTargets.YT_VIDEOS, 60, today)
        assertTrue(ShortFormTargets.isYoutubeBudgetLinkedExhausted(tick2, ShortFormTargets.YT_SHORTS))
    }

    @Test
    fun studyAppsAllowedInBlockAllAndGatekeeperDoesNotLoop() {
        val now = 1_760_000_000_000L
        val state = FocusConfigState(
            activeSessionRunning = true,
            blockAllAppsInFocus = true,
            studyApps = setOf("com.quizlet.quizletandroid"),
            youtubeGateEnabled = true,
            youtubeGateUntilMs = 0L
        )
        assertEquals(
            FocusVerdict.ALLOW,
            FocusBlockEngine.evaluateAppAccess("com.quizlet.quizletandroid", 0, state, now).verdict
        )
        assertEquals(
            FocusVerdict.ALLOW,
            FocusBlockEngine.evaluateAppAccess("com.samsung.android.dialer", 0, state, now).verdict
        )
        assertEquals(
            FocusVerdict.ALLOW,
            FocusBlockEngine.evaluateAppAccess("com.android.settings", 0, state, now).verdict
        )
        assertEquals(
            FocusVerdict.BLOCK_APP,
            FocusBlockEngine.evaluateAppAccess("com.instagram.android", 0, state, now).verdict
        )

        // YouTube Gatekeeper advances gateUntil so popup never loops
        assertTrue(FocusBlockEngine.shouldShowYouTubeGate(state, now))
        val granted = FocusBlockEngine.grantYouTubeGate(state, 20, now)
        assertFalse(FocusBlockEngine.shouldShowYouTubeGate(granted, now + 60_000L))
        assertTrue(FocusBlockEngine.shouldShowYouTubeGate(granted, now + 21 * 60_000L))
    }

    @Test
    fun firebaseRulesHelperAndBackupCsvRoundTrip() {
        assertTrue(FirebaseRulesHelper.isValidGroupCode(FirebaseRulesHelper.generateGroupCode()))
        assertFalse(FirebaseRulesHelper.isValidGroupCode("bad"))
        assertNotNull(FirebaseRulesHelper.normalizeFirebaseUrl("https://my-study-rtdb.firebaseio.com/"))
        assertNotNull(FirebaseRulesHelper.normalizeFirebaseUrl("https://my-study.asia-southeast1.firebasedatabase.app"))
        assertNull(FirebaseRulesHelper.normalizeFirebaseUrl("http://insecure.firebaseio.com"))
        assertNull(FirebaseRulesHelper.normalizeFirebaseUrl("https://evil.example.com"))

        val original = FocusConfigState(
            coins = 420,
            totalStudyMinutes = 310,
            bestStreak = 6,
            examDayEpoch = LocalDate.of(2027, 2, 1).toEpochDay(),
            journalEntries = listOf("2026-12-23 · Finished Optics"),
            customSubjects = setOf("Organic Chem"),
            studyApps = setOf("org.khanacademy.android"),
            youtubeGateEnabled = true,
            eyeCare2020Enabled = true,
            scheduleFromHour = 22,
            scheduleToHour = 6
        )
        val json = FocusBackupCodec.exportBackupJson(original)
        val restored = FocusPreferencesStore.fromJson(json)
        assertEquals(420, restored.coins)
        assertEquals(310, restored.totalStudyMinutes)
        assertEquals(6, restored.bestStreak)
        assertEquals(original.examDayEpoch, restored.examDayEpoch)
        assertTrue("Organic Chem" in restored.customSubjects)
        assertTrue("org.khanacademy.android" in restored.studyApps)
        assertTrue(restored.youtubeGateEnabled)
        assertTrue(restored.eyeCare2020Enabled)
        assertTrue(FocusBlockEngine.isHourInSchedule(23, restored.scheduleFromHour, restored.scheduleToHour))
        assertTrue(FocusBlockEngine.isHourInSchedule(3, restored.scheduleFromHour, restored.scheduleToHour))
        assertFalse(FocusBlockEngine.isHourInSchedule(14, restored.scheduleFromHour, restored.scheduleToHour))

        val csv = FocusBackupCodec.exportCsvReport(original, 7, LocalDate.of(2026, 12, 23))
        assertTrue(csv.startsWith("Date,FocusMinutes,GoalMinutes,BlockedAttempts,GoalMet"))
        assertEquals(8, csv.trim().lines().size) // header + 7 days
    }
}

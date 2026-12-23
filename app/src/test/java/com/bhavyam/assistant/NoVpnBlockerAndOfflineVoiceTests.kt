package com.bhavyam.assistant

import com.bhavyam.assistant.focus.FocusBlockEngine
import com.bhavyam.assistant.focus.FocusConfigState
import com.bhavyam.assistant.focus.FocusVerdict
import com.bhavyam.assistant.study.StudyCommandRouter
import com.bhavyam.assistant.study.StudyVoiceIntent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NoVpnBlockerAndOfflineVoiceTests {

    @Test
    fun browserContentScannerBlocksAdultDomainsKeywordsAndCustomSitesWithoutVpn() {
        val state = FocusBlockEngine.applyAdultPreset(
            FocusConfigState(customBlockedDomains = setOf("distract.example"))
        )
        assertEquals(
            FocusVerdict.BLOCK_SITE,
            FocusBlockEngine.evaluateBrowserContent("https://porntrex.com/video", emptyList(), state).verdict
        )
        assertEquals(
            FocusVerdict.BLOCK_SITE,
            FocusBlockEngine.evaluateBrowserContent("", listOf("Top 18+ clips"), state).verdict
        )
        assertEquals(
            FocusVerdict.BLOCK_SITE,
            FocusBlockEngine.evaluateBrowserContent("", listOf("Welcome to distract.example home"), state).verdict
        )
        assertEquals(
            FocusVerdict.ALLOW,
            FocusBlockEngine.evaluateBrowserContent("https://khanacademy.org/algebra", listOf("Algebra 1"), state).verdict
        )
        assertTrue("com.sec.android.app.sbrowser" in FocusBlockEngine.monitoredBrowserPackages)
        assertTrue("com.android.chrome" in FocusBlockEngine.monitoredBrowserPackages)
    }

    @Test
    fun oneTapPresetsApplyStrictSocialShortsGamingAndAdultRules() {
        val base = FocusConfigState()
        val strict = FocusBlockEngine.enableStrictAppBlocker(base)
        assertTrue(strict.strictModeGlobal)
        assertTrue(strict.adultSiteBlockerEnabled)
        assertTrue(strict.blockReels && strict.blockShorts && strict.blockSpotlight && strict.blockFacebookReels)

        val social = FocusBlockEngine.applySocialShortsPreset(base)
        assertTrue(social.appRules["com.instagram.android"]?.hardBlocked == true)
        assertTrue("reddit.com" in social.customBlockedDomains)

        val gaming = FocusBlockEngine.applyGamingPreset(base)
        assertTrue(gaming.appRules["com.pubg.imobile"]?.hardBlocked == true)
    }

    @Test
    fun offlineStudyVoiceRouterHandlesPureStudyCommands() {
        assertEquals(StudyVoiceIntent.StartFocus(25, false), StudyCommandRouter.parse("start focus 25 min"))
        assertEquals(StudyVoiceIntent.EnableStrictMode, StudyCommandRouter.parse("strict mode on"))
        assertEquals(StudyVoiceIntent.BlockShorts, StudyCommandRouter.parse("block shorts"))
        assertEquals(StudyVoiceIntent.BlockAdultSites, StudyCommandRouter.parse("block adult sites"))
        assertEquals(StudyVoiceIntent.OpenQuiz, StudyCommandRouter.parse("quiz banao"))
        assertEquals(StudyVoiceIntent.SummarizeNotes, StudyCommandRouter.parse("notes summarize karo"))
        assertEquals(StudyVoiceIntent.BuildRevisionPlan, StudyCommandRouter.parse("revision plan banao"))
        assertEquals(StudyVoiceIntent.Status, StudyCommandRouter.parse("status"))
        assertEquals(StudyVoiceIntent.StopFocus, StudyCommandRouter.parse("stop focus"))
    }
}

package com.bhavyam.assistant.focus

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale

/**
 * Pure JVM-testable Focus Suite enforcement engine:
 * - Emergency & call allowlist (NEVER blocked)
 * - Delayed emergency unlock cooldown
 * - Package-name-keyed app blocking & daily limits (survives uninstall/reinstall)
 * - Short-form video feed detection (Reels, Shorts, Spotlight, Facebook Reels)
 * - Website & adult-site domain blocker
 * - YouTube Study Mode (allowed channels) & Browser Study Mode (allowed sites)
 * - Floating window / split-screen bypass check in strict mode
 * - Pomodoro state machine
 * - Streak calculator, report aggregator, and friendly nudges
 * - Local Focus Room code & leaderboard builder (ready for free-tier backend sync)
 */
enum class FocusVerdict {
    ALLOW,
    BLOCK_APP,
    BLOCK_DAILY_LIMIT,
    BLOCK_SCHEDULE,
    BLOCK_SHORT_FORM,
    BLOCK_SITE,
    BLOCK_STUDY_MODE,
    BLOCK_MULTI_WINDOW
}

data class FocusDecision(
    val verdict: FocusVerdict,
    val reason: String,
    val allowEmergencyCall: Boolean = true
)

data class PomodoroSnapshot(
    val phaseLabel: String, // "Focus", "Short Break", "Long Break"
    val isBreak: Boolean,
    val secondsRemaining: Int,
    val completedFocusSessions: Int
)

object FocusBlockEngine {

    /** Calls, emergency dialers, SOS, telecom, Android Settings, permission dialogs, and BHAVYAM itself are ALWAYS allowed. */
    val protectedEmergencyPackages: Set<String> = setOf(
        "com.bhavyam.assistant",
        "com.android.dialer",
        "com.google.android.dialer",
        "com.samsung.android.dialer",
        "com.android.phone",
        "com.android.server.telecom",
        "com.android.emergency",
        "com.google.android.apps.safetyhub",
        "com.android.incallui",
        "com.samsung.android.incallui",
        "com.android.contacts",
        "com.google.android.contacts",
        // Exact user rule: Android Settings & system permission dialogs MUST remain accessible.
        "com.android.settings",
        "com.samsung.android.settings",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller"
    )

    /** Curated baseline adult-site & high-distraction domain tokens (lowercase, normalized). */
    val defaultAdultDomains: Set<String> = setOf(
        "pornhub.com", "xvideos.com", "xnxx.com", "xhamster.com", "redtube.com",
        "youporn.com", "spankbang.com", "onlyfans.com", "chaturbate.com", "stripchat.com",
        "brazzers.com", "eporner.com", "tube8.com", "rule34.xxx", "nhentai.net"
    )

    private val adultKeywordHints = listOf("porn", "xxx", "hentai", "nsfw", "camgirl", "escort")

    fun isProtectedPackage(packageName: String?): Boolean {
        val pkg = packageName?.lowercase(Locale.ROOT)?.trim().orEmpty()
        if (pkg.isEmpty()) return true
        return pkg in protectedEmergencyPackages ||
            pkg.contains("dialer") ||
            pkg.contains("emergency") ||
            pkg.contains("telecom") ||
            pkg.contains("incallui") ||
            pkg == "com.android.settings" ||
            pkg == "com.samsung.android.settings" ||
            pkg.contains("permissioncontroller") ||
            pkg.contains("packageinstaller")
    }

    /** Exact Strict Mode rule: true ONLY while Strict session is running and hasn't reached 00:00:00. */
    fun isStrictSessionActive(state: FocusConfigState, nowMs: Long = System.currentTimeMillis()): Boolean {
        if (!state.activeSessionRunning || !state.activeSessionStrict) return false
        val endsAt = state.activeSessionEndsAtMs ?: return false
        return nowMs < endsAt
    }

    fun canStopOrPauseSession(state: FocusConfigState, nowMs: Long = System.currentTimeMillis()): Boolean =
        !isStrictSessionActive(state, nowMs)

    fun remainingSessionSeconds(state: FocusConfigState, nowMs: Long = System.currentTimeMillis()): Int {
        if (!state.activeSessionRunning) return state.activeSessionDurationMinutes.coerceIn(1, 240) * 60
        state.activeSessionPausedRemainingSec?.let { return it.coerceAtLeast(0) }
        val endsAt = state.activeSessionEndsAtMs ?: return 0
        return ((endsAt - nowMs).coerceAtLeast(0L) / 1000L).toInt()
    }

    fun startFocusSession(
        state: FocusConfigState,
        minutes: Int,
        strictMode: Boolean,
        subject: String = state.activeSessionSubject,
        taskId: String? = null,
        nowMs: Long = System.currentTimeMillis()
    ): FocusConfigState {
        val safeMin = minutes.coerceIn(1, 240)
        return state.copy(
            activeSessionRunning = true,
            activeSessionStrict = strictMode,
            activeSessionDurationMinutes = safeMin,
            activeSessionEndsAtMs = nowMs + safeMin * 60_000L,
            activeSessionPausedRemainingSec = null,
            activeSessionSubject = subject.trim().ifBlank { "General Study" },
            activeSessionTaskId = taskId,
            strictModeGlobal = strictMode || state.strictModeGlobal
        )
    }

    /** Pauses only when Strict Mode is OFF. Returns unchanged state during active Strict session. */
    fun pauseActiveSession(state: FocusConfigState, nowMs: Long = System.currentTimeMillis()): FocusConfigState {
        if (!state.activeSessionRunning || !canStopOrPauseSession(state, nowMs)) return state
        val rem = remainingSessionSeconds(state, nowMs)
        return state.copy(activeSessionPausedRemainingSec = rem, activeSessionEndsAtMs = null)
    }

    fun resumeActiveSession(state: FocusConfigState, nowMs: Long = System.currentTimeMillis()): FocusConfigState {
        if (!state.activeSessionRunning) return state
        val rem = state.activeSessionPausedRemainingSec ?: return state
        return state.copy(
            activeSessionPausedRemainingSec = null,
            activeSessionEndsAtMs = nowMs + rem * 1000L
        )
    }

    /** Cancels only when Strict Mode is OFF; wilts the session tree. */
    fun cancelActiveSession(state: FocusConfigState, nowMs: Long = System.currentTimeMillis()): FocusConfigState {
        if (!state.activeSessionRunning || !canStopOrPauseSession(state, nowMs)) return state
        val updatedTrees = FocusPlusEngine.recordForestTree(
            existing = state.forestTrees,
            subject = state.activeSessionSubject,
            minutes = state.activeSessionDurationMinutes,
            completed = false
        )
        return state.copy(
            activeSessionRunning = false,
            activeSessionStrict = false,
            activeSessionEndsAtMs = null,
            activeSessionPausedRemainingSec = null,
            forestTrees = updatedTrees,
            lastTreeWilted = true
        )
    }

    /** Completes the active session at 00:00:00: grows a healthy tree, credits single AGENTS.md Rewards (coins/bonus/streak/history), updates subject stats. */
    fun completeActiveSession(
        state: FocusConfigState,
        todayIso: String = LocalDate.now().toString()
    ): FocusConfigState {
        val mins = state.activeSessionDurationMinutes.coerceAtLeast(1)
        val subj = state.activeSessionSubject.trim().ifBlank { "General Study" }
        val credited = RewardsEngine.creditStudyMinutes(
            state = state,
            minutes = mins,
            subject = subj,
            todayIso = todayIso
        )
        val newTrees = FocusPlusEngine.recordForestTree(state.forestTrees, subj, mins, completed = true)
        val gainedXp = FocusPlusEngine.calculateXpForSession(mins, state.activeSessionStrict, completed = true)
        return credited.copy(
            activeSessionRunning = false,
            activeSessionStrict = false,
            activeSessionEndsAtMs = null,
            activeSessionPausedRemainingSec = null,
            forestTrees = newTrees,
            xpPoints = state.xpPoints + gainedXp,
            lastTreeWilted = false
        )
    }

    fun recordBlockedAttempt(
        state: FocusConfigState,
        todayIso: String = LocalDate.now().toString()
    ): FocusConfigState {
        val existing = state.dailyStats.find { it.dateIso == todayIso }
            ?: FocusDailyStat(dateIso = todayIso, goalMinutes = state.dailyFocusGoalMinutes)
        val updated = existing.copy(blockedAttempts = existing.blockedAttempts + 1)
        return state.copy(dailyStats = state.dailyStats.filterNot { it.dateIso == todayIso } + updated)
    }

    /** Delayed emergency unlock lifecycle (disabled while an active Strict session is running). */
    fun requestEmergencyUnlock(state: FocusConfigState, nowMs: Long = System.currentTimeMillis()): FocusConfigState {
        if (isStrictSessionActive(state, nowMs)) return state
        return state.copy(emergencyUnlockRequestedAtMs = nowMs)
    }

    fun isEmergencyUnlockReady(state: FocusConfigState, nowMs: Long = System.currentTimeMillis()): Boolean {
        if (isStrictSessionActive(state, nowMs)) return false
        val reqAt = state.emergencyUnlockRequestedAtMs ?: return false
        val delayMs = state.emergencyUnlockDelayMinutes.coerceIn(1, 60) * 60_000L
        return nowMs >= reqAt + delayMs
    }

    fun emergencyUnlockRemainingSeconds(state: FocusConfigState, nowMs: Long = System.currentTimeMillis()): Int {
        if (isStrictSessionActive(state, nowMs)) return remainingSessionSeconds(state, nowMs)
        val reqAt = state.emergencyUnlockRequestedAtMs ?: return 0
        val delayMs = state.emergencyUnlockDelayMinutes.coerceIn(1, 60) * 60_000L
        return (((reqAt + delayMs) - nowMs).coerceAtLeast(0L) / 1000L).toInt()
    }

    fun activateEmergencyUnlock(
        state: FocusConfigState,
        nowMs: Long = System.currentTimeMillis(),
        grantMinutes: Int = 15
    ): FocusConfigState? {
        if (!isEmergencyUnlockReady(state, nowMs)) return null
        return state.copy(
            emergencyUnlockRequestedAtMs = null,
            emergencyUnlockActiveUntilMs = nowMs + grantMinutes.coerceIn(1, 30) * 60_000L
        )
    }

    fun isEmergencyUnlockActive(state: FocusConfigState, nowMs: Long = System.currentTimeMillis()): Boolean {
        // Never allow any emergency unlock bypass while a Strict focus timer is active!
        if (isStrictSessionActive(state, nowMs)) return false
        val until = state.emergencyUnlockActiveUntilMs ?: return false
        return nowMs < until
    }

    /**
     * Evaluates whether [packageName] may be opened right now.
     * Rules are looked up strictly by package name so uninstall+reinstall cannot bypass blocks.
     */
    fun evaluateAppAccess(
        packageName: String?,
        usedMinutesToday: Int,
        state: FocusConfigState,
        nowMs: Long = System.currentTimeMillis(),
        zone: ZoneId = ZoneId.systemDefault()
    ): FocusDecision {
        val pkg = packageName?.lowercase(Locale.ROOT)?.trim().orEmpty()
        if (isProtectedPackage(pkg)) {
            return FocusDecision(FocusVerdict.ALLOW, "Protected emergency/call/Settings app — always available.")
        }
        if (pkg in state.whitelistPackages.map { it.lowercase(Locale.ROOT) } ||
            pkg in state.studyApps.map { it.lowercase(Locale.ROOT) }
        ) {
            return FocusDecision(FocusVerdict.ALLOW, "Whitelisted study/utility app — allowed during focus.")
        }
        if (isEmergencyUnlockActive(state, nowMs)) {
            return FocusDecision(FocusVerdict.ALLOW, "Temporary emergency unlock is active.")
        }

        // Merged "Block ALL apps during focus" mode (keeps Calls, Emergency, Settings, Whitelist, & Study Apps allowed!)
        if (state.blockAllAppsInFocus && state.activeSessionRunning) {
            return FocusDecision(FocusVerdict.BLOCK_APP, "Focus mode: Block ALL apps is ON (Study Apps & Calls stay allowed).")
        }

        // Special Apps modes (FREE, no PRO): YouTube & Browsers
        if (pkg == "com.google.android.youtube" && state.youtubeMode == SpecialAppMode.BLOCK_ALL) {
            return FocusDecision(FocusVerdict.BLOCK_APP, "YouTube is completely blocked (Special App rule).")
        }
        if (pkg in monitoredBrowserPackages && state.browserMode == SpecialAppMode.BLOCK_ALL) {
            return FocusDecision(FocusVerdict.BLOCK_APP, "Browser apps are completely blocked (Special App rule).")
        }

        val rule = state.appRules[pkg]
        if (rule != null && rule.hardBlocked) {
            return FocusDecision(FocusVerdict.BLOCK_APP, "${rule.displayName} is blocked by Focus Suite (saved by package name).")
        }
        if (rule != null && rule.dailyLimitMinutes > 0 && usedMinutesToday >= rule.dailyLimitMinutes) {
            return FocusDecision(
                FocusVerdict.BLOCK_DAILY_LIMIT,
                "${rule.displayName} daily limit reached (${formatLimitMinutes(usedMinutesToday)} / ${formatLimitMinutes(rule.dailyLimitMinutes)}). Resets at midnight (00:00)."
            )
        }

        val dt = Instant.ofEpochMilli(nowMs).atZone(zone)
        val todayIso = dt.toLocalDate().toString()
        val dow = dt.dayOfWeek.value
        val curMins = dt.toLocalTime().let { it.hour * 60 + it.minute }

        // Merged daily schedule hour range (from..to)
        if (rule != null && isHourInSchedule(dt.hour, state.scheduleFromHour, state.scheduleToHour)) {
            return FocusDecision(
                FocusVerdict.BLOCK_SCHEDULE,
                "Blocked during your daily focus hours (${state.scheduleFromHour}:00–${state.scheduleToHour}:00)."
            )
        }

        val activeSchedule = state.schedules.firstOrNull { sched ->
            if (!sched.enabled) return@firstOrNull false
            val dayMatches = if (sched.calendarDateIso != null) sched.calendarDateIso == todayIso else dow in sched.daysOfWeek
            if (!dayMatches) return@firstOrNull false
            val start = parseMinutes(sched.startHhMm) ?: return@firstOrNull false
            val end = parseMinutes(sched.endHhMm) ?: return@firstOrNull false
            val inWindow = if (start <= end) curMins in start until end else (curMins >= start || curMins < end)
            inWindow && (sched.targetPackages.isEmpty() || pkg in sched.targetPackages.map { it.lowercase(Locale.ROOT) })
        }
        if (activeSchedule != null && rule != null) {
            return FocusDecision(FocusVerdict.BLOCK_SCHEDULE, "Blocked during scheduled focus block '${activeSchedule.title}'.")
        }

        return FocusDecision(FocusVerdict.ALLOW, "App allowed.")
    }

    /** Detects Instagram Reels, YouTube Shorts, Snapchat Spotlight, and Facebook Reels. */
    fun detectShortFormFeed(
        packageName: String?,
        viewIdsAndTexts: List<String>,
        state: FocusConfigState
    ): FocusDecision {
        val pkg = packageName?.lowercase(Locale.ROOT)?.trim().orEmpty()
        if (isProtectedPackage(pkg) || isEmergencyUnlockActive(state)) {
            return FocusDecision(FocusVerdict.ALLOW, "Allowed.")
        }
        val combined = viewIdsAndTexts.joinToString(" ").lowercase(Locale.ROOT)
        if (state.blockReels && pkg == "com.instagram.android" &&
            (combined.contains("clips_viewer") || combined.contains("reels_viewer") || combined.contains("reel") && combined.contains("audio"))
        ) {
            return FocusDecision(FocusVerdict.BLOCK_SHORT_FORM, "Instagram Reels blocked by Focus Suite.")
        }
        if (state.blockShorts && pkg == "com.google.android.youtube" &&
            (combined.contains("reel_player") || combined.contains("shorts_pivot") || combined.contains("#shorts") || combined.contains("remix this short"))
        ) {
            return FocusDecision(FocusVerdict.BLOCK_SHORT_FORM, "YouTube Shorts blocked by Focus Suite.")
        }
        if (state.blockSpotlight && pkg == "com.snapchat.android" &&
            (combined.contains("spotlight") || combined.contains("spotlight_feed"))
        ) {
            return FocusDecision(FocusVerdict.BLOCK_SHORT_FORM, "Snapchat Spotlight blocked by Focus Suite.")
        }
        if (state.blockFacebookReels && (pkg == "com.facebook.katana" || pkg == "com.facebook.lite") &&
            (combined.contains("reels") || combined.contains("fb_shorts"))
        ) {
            return FocusDecision(FocusVerdict.BLOCK_SHORT_FORM, "Facebook Reels blocked by Focus Suite.")
        }
        return FocusDecision(FocusVerdict.ALLOW, "No short-form feed detected.")
    }

    /** Normalizes a URL or raw host string into lowercase bare host without www. */
    fun extractHost(rawUrlOrText: String): String {
        val cleaned = rawUrlOrText.trim().lowercase(Locale.ROOT)
            .removePrefix("https://")
            .removePrefix("http://")
            .removePrefix("www.")
            .substringBefore('/')
            .substringBefore('?')
            .substringBefore('#')
            .substringBefore(':')
        return cleaned.trim()
    }

    private fun hostMatches(host: String, domain: String): Boolean {
        val d = extractHost(domain)
        return host.isNotEmpty() && d.isNotEmpty() && (host == d || host.endsWith(".$d"))
    }

    fun evaluateWebsite(urlOrHost: String, state: FocusConfigState): FocusDecision {
        if (isEmergencyUnlockActive(state)) return FocusDecision(FocusVerdict.ALLOW, "Emergency unlock active.")
        val host = extractHost(urlOrHost)
        if (host.isEmpty()) return FocusDecision(FocusVerdict.ALLOW, "No host detected.")

        if (state.adultSiteBlockerEnabled) {
            if (defaultAdultDomains.any { hostMatches(host, it) } || adultKeywordHints.any { host.contains(it) }) {
                return FocusDecision(FocusVerdict.BLOCK_SITE, "Adult site blocked: $host")
            }
        }
        if (state.customBlockedDomains.any { hostMatches(host, it) }) {
            return FocusDecision(FocusVerdict.BLOCK_SITE, "Blocked domain: $host")
        }
        if (state.browserStudyMode || state.browserMode == SpecialAppMode.STUDY_MODE) {
            val allowed = state.allowedBrowserSites.any { hostMatches(host, it) }
            if (!allowed) {
                return FocusDecision(FocusVerdict.BLOCK_STUDY_MODE, "Browser Study Mode: '$host' is not in your allowed study sites.")
            }
        }
        return FocusDecision(FocusVerdict.ALLOW, "Website allowed.")
    }

    val monitoredBrowserPackages: Set<String> = setOf(
        "com.android.chrome",
        "com.sec.android.app.sbrowser",
        "com.brave.browser",
        "com.microsoft.emmx",
        "org.mozilla.firefox"
    )

    val browserUrlViewIds: Set<String> = setOf(
        "url_bar", "location_bar", "location_bar_edit_text", "omnibox",
        "mozac_browser_toolbar_url_view", "address_bar", "search_box_text"
    )

    val presetSocialDomains: Set<String> = setOf(
        "instagram.com", "tiktok.com", "snapchat.com", "facebook.com",
        "x.com", "twitter.com", "reddit.com"
    )

    private val extraAdultDomains: Set<String> = setOf(
        "porntrex.com", "beeg.com", "tnaflix.com", "xmoviesforyou.com", "hqporner.com", "hentaihaven.xxx"
    )

    val socialPresetPackages: Map<String, String> = mapOf(
        "com.instagram.android" to "Instagram",
        "com.snapchat.android" to "Snapchat",
        "com.facebook.katana" to "Facebook",
        "com.twitter.android" to "X / Twitter",
        "com.reddit.frontpage" to "Reddit",
        "com.zhiliaoapp.musically" to "TikTok"
    )

    val gamingPresetPackages: Map<String, String> = mapOf(
        "com.pubg.imobile" to "BGMI",
        "com.dts.freefireth" to "Free Fire",
        "com.supercell.clashofclans" to "Clash of Clans",
        "com.roblox.client" to "Roblox"
    )

    /**
     * Scans browser URL bar, title, and visible page text via Accessibility (NO VPN).
     */
    fun evaluateBrowserContent(
        urlText: String,
        pageTitleAndTexts: List<String>,
        state: FocusConfigState
    ): FocusDecision {
        if (isEmergencyUnlockActive(state)) return FocusDecision(FocusVerdict.ALLOW, "Emergency unlock active.")
        if (urlText.isNotBlank()) {
            val urlCheck = evaluateWebsite(urlText, state)
            if (urlCheck.verdict != FocusVerdict.ALLOW) return urlCheck
        }
        val combined = (listOf(urlText) + pageTitleAndTexts).joinToString(" ").lowercase(Locale.ROOT)
        if (state.adultSiteBlockerEnabled) {
            val allAdultDomains = defaultAdultDomains + extraAdultDomains
            val domainHit = allAdultDomains.firstOrNull { combined.contains(it) }
            if (domainHit != null) {
                return FocusDecision(FocusVerdict.BLOCK_SITE, "Adult site blocked on screen: $domainHit")
            }
            val kwHit = adultKeywordHints.firstOrNull { Regex("\\b$it\\b|18\\+").containsMatchIn(combined) }
            if (kwHit != null) {
                return FocusDecision(FocusVerdict.BLOCK_SITE, "Adult content keyword detected on screen.")
            }
        }
        val customHit = state.customBlockedDomains.firstOrNull {
            val norm = extractHost(it)
            norm.isNotEmpty() && combined.contains(norm)
        }
        if (customHit != null) {
            return FocusDecision(FocusVerdict.BLOCK_SITE, "Blocked website/keyword matched: $customHit")
        }
        return FocusDecision(FocusVerdict.ALLOW, "Allowed.")
    }

    /** One-tap preset applicator for Focus Suite UI & offline voice commands. */
    fun applyAdultPreset(state: FocusConfigState): FocusConfigState = state.copy(
        adultSiteBlockerEnabled = true,
        customBlockedDomains = state.customBlockedDomains + extraAdultDomains
    )

    fun applySocialShortsPreset(state: FocusConfigState): FocusConfigState {
        val updatedRules = state.appRules.toMutableMap()
        socialPresetPackages.forEach { (pkg, name) ->
            val existing = updatedRules[pkg]
            updatedRules[pkg] = (existing ?: FocusAppRule(pkg, name)).copy(
                hardBlocked = true,
                blockShortForm = true
            )
        }
        return state.copy(
            blockReels = true,
            blockShorts = true,
            blockSpotlight = true,
            blockFacebookReels = true,
            customBlockedDomains = state.customBlockedDomains + presetSocialDomains,
            appRules = updatedRules
        )
    }

    fun applyGamingPreset(state: FocusConfigState): FocusConfigState {
        val updatedRules = state.appRules.toMutableMap()
        gamingPresetPackages.forEach { (pkg, name) ->
            val existing = updatedRules[pkg]
            updatedRules[pkg] = (existing ?: FocusAppRule(pkg, name)).copy(hardBlocked = true)
        }
        return state.copy(appRules = updatedRules)
    }

    fun enableStrictAppBlocker(state: FocusConfigState): FocusConfigState = state.copy(
        strictModeGlobal = true,
        adultSiteBlockerEnabled = true,
        blockReels = true,
        blockShorts = true,
        blockSpotlight = true,
        blockFacebookReels = true,
        blockFloatingWindowInStrict = true,
        blockSplitScreenInStrict = true
    )

    fun evaluateYouTubeStudyMode(channelName: String, state: FocusConfigState): FocusDecision {
        if (!state.youtubeStudyMode || isEmergencyUnlockActive(state)) {
            return FocusDecision(FocusVerdict.ALLOW, "YouTube Study Mode off.")
        }
        val norm = channelName.trim().lowercase(Locale.ROOT)
        if (norm.isEmpty()) {
            return FocusDecision(FocusVerdict.BLOCK_STUDY_MODE, "YouTube Study Mode: channel unknown — only allowed study channels permitted.")
        }
        val allowed = state.allowedYouTubeChannels.any { it.trim().lowercase(Locale.ROOT) == norm }
        return if (allowed) {
            FocusDecision(FocusVerdict.ALLOW, "Allowed study channel: $channelName")
        } else {
            FocusDecision(FocusVerdict.BLOCK_STUDY_MODE, "YouTube Study Mode blocked '$channelName'. Add it to Allowed Channels if it is study content.")
        }
    }

    fun evaluateMultiWindowViolation(
        packageName: String?,
        isSplitScreenOrFloating: Boolean,
        state: FocusConfigState
    ): FocusDecision {
        if (!isSplitScreenOrFloating || isProtectedPackage(packageName) || isEmergencyUnlockActive(state)) {
            return FocusDecision(FocusVerdict.ALLOW, "OK")
        }
        val pkg = packageName?.lowercase(Locale.ROOT)?.trim().orEmpty()
        val ruleStrict = state.strictModeGlobal || state.appRules[pkg]?.strictMode == true
        if (ruleStrict && (state.blockSplitScreenInStrict || state.blockFloatingWindowInStrict)) {
            return FocusDecision(FocusVerdict.BLOCK_MULTI_WINDOW, "Split-screen / floating window blocked in Strict Mode.")
        }
        return FocusDecision(FocusVerdict.ALLOW, "Multi-window allowed.")
    }

    /** Computes current consecutive streak of days meeting goalMinutes. */
    fun computeStreakDays(stats: List<FocusDailyStat>, today: LocalDate = LocalDate.now()): Int {
        val byDate = stats.associateBy { it.dateIso }
        var streak = 0
        var cursor = today
        while (true) {
            val rec = byDate[cursor.toString()]
            if (rec != null && rec.focusMinutes >= rec.goalMinutes) {
                streak++
                cursor = cursor.minusDays(1)
            } else if (cursor == today && rec == null) {
                // Allow streak from yesterday if today hasn't logged yet
                cursor = cursor.minusDays(1)
            } else {
                break
            }
        }
        return streak
    }

    fun friendlyNudge(appDisplayName: String, blockedAttemptsToday: Int, hinglish: Boolean = true): String {
        return when {
            blockedAttemptsToday >= 5 && hinglish -> "Bhai $blockedAttemptsToday baar $appDisplayName try kiya — thoda paani piyo aur 5 min deep work kar lo!"
            blockedAttemptsToday >= 5 -> "You checked $appDisplayName $blockedAttemptsToday times today. Take a breath and finish one small task first."
            hinglish -> "$appDisplayName abhi focus mode mein paused hai. Apna goal pehle complete karo!"
            else -> "$appDisplayName is paused for focus. Finish this session and earn your break."
        }
    }

    fun advancePomodoro(
        current: PomodoroSnapshot,
        workMinutes: Int = 25,
        shortBreakMinutes: Int = 5,
        longBreakMinutes: Int = 15
    ): PomodoroSnapshot {
        return if (!current.isBreak) {
            val done = current.completedFocusSessions + 1
            val isLong = done % 4 == 0
            PomodoroSnapshot(
                phaseLabel = if (isLong) "Long Break" else "Short Break",
                isBreak = true,
                secondsRemaining = (if (isLong) longBreakMinutes else shortBreakMinutes) * 60,
                completedFocusSessions = done
            )
        } else {
            PomodoroSnapshot(
                phaseLabel = "Focus",
                isBreak = false,
                secondsRemaining = workMinutes * 60,
                completedFocusSessions = current.completedFocusSessions
            )
        }
    }

    /** Creates an offline-first Focus Room with a shareable 6-character code. */
    fun createFocusRoom(name: String, ownerName: String, goalMinutesDaily: Int = 90): FocusRoom {
        val code = (name + System.nanoTime()).hashCode().let { h ->
            Integer.toString(kotlin.math.abs(h), 36).uppercase(Locale.ROOT).padEnd(6, 'X').take(6)
        }
        return FocusRoom(
            roomCode = code,
            name = name.trim().ifBlank { "Study Squad" },
            ownerName = ownerName.trim().ifBlank { "Owner" },
            goalMinutesDaily = goalMinutesDaily.coerceIn(15, 600),
            members = listOf(
                FocusLeaderboardEntry(
                    memberId = "self",
                    displayName = ownerName.trim().ifBlank { "You" },
                    focusMinutesThisWeek = 0,
                    streakDays = 0,
                    isSelf = true
                )
            ),
            syncedWithCloud = false
        )
    }

    fun sortedLeaderboard(room: FocusRoom): List<FocusLeaderboardEntry> =
        room.members.sortedWith(compareByDescending<FocusLeaderboardEntry> { it.focusMinutesThisWeek }.thenByDescending { it.streakDays })

    fun formatDurationHms(totalSeconds: Int): String {
        val s = totalSeconds.coerceAtLeast(0)
        val h = s / 3600
        val m = (s % 3600) / 60
        val sec = s % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%02d:%02d".format(m, sec)
    }

    fun formatTimerFullHms(totalSeconds: Int): String {
        val s = totalSeconds.coerceAtLeast(0)
        val h = s / 3600
        val m = (s % 3600) / 60
        val sec = s % 60
        return "%02d:%02d:%02d".format(h, m, sec)
    }

    val adultAppHints: Set<String> = setOf(
        "porn", "xxx", "adult", "18+", "hentai", "nsfw", "camgirl", "onlyfans", "chaturbate", "stripchat", "tinder", "bumble"
    )

    private val videoAppHints: Set<String> = setOf(
        "youtube", "netflix", "hotstar", "primevideo", "jiocinema", "mxplayer", "twitch", "vimeo", "sonyliv"
    )

    fun classifyAppCategory(packageName: String, displayName: String): AppCategory {
        val p = packageName.lowercase(Locale.ROOT)
        val l = displayName.lowercase(Locale.ROOT)
        val combined = "$p $l"
        return when {
            adultAppHints.any { combined.contains(it) } -> AppCategory.ADULT
            p in socialPresetPackages.keys || listOf("instagram", "snapchat", "facebook", "twitter", "reddit", "tiktok", "whatsapp", "telegram", "discord", "sharechat", "moj").any { combined.contains(it) } -> AppCategory.SOCIAL
            videoAppHints.any { combined.contains(it) } -> AppCategory.VIDEO
            p in gamingPresetPackages.keys || listOf("game", "pubg", "bgmi", "freefire", "roblox", "minecraft", "clash", "cod", "ludo").any { combined.contains(it) } -> AppCategory.GAMING
            else -> AppCategory.OTHER
        }
    }

    fun applyAdultAppsPreset(
        state: FocusConfigState,
        installedApps: List<Pair<String, String>> = emptyList()
    ): FocusConfigState {
        val updatedRules = state.appRules.toMutableMap()
        installedApps.forEach { (pkg, label) ->
            if (!isProtectedPackage(pkg) && classifyAppCategory(pkg, label) == AppCategory.ADULT) {
                val existing = updatedRules[pkg]
                updatedRules[pkg] = (existing ?: FocusAppRule(pkg, label)).copy(hardBlocked = true)
            }
        }
        return applyAdultPreset(state.copy(appRules = updatedRules))
    }

    fun treeLevelForMinutes(totalFocusMinutes: Int): TreeLevelInfo {
        val mins = totalFocusMinutes.coerceAtLeast(0)
        return when {
            mins < 60 -> TreeLevelInfo(1, "Seed", mins, 60, (mins / 60f).coerceIn(0f, 1f))
            mins < 180 -> TreeLevelInfo(2, "Sprout", mins, 180, ((mins - 60) / 120f).coerceIn(0f, 1f))
            mins < 420 -> TreeLevelInfo(3, "Small Plant", mins, 420, ((mins - 180) / 240f).coerceIn(0f, 1f))
            mins < 900 -> TreeLevelInfo(4, "Tree", mins, 900, ((mins - 420) / 480f).coerceIn(0f, 1f))
            else -> TreeLevelInfo(5, "Forest", mins, 900, 1f)
        }
    }

    /**
     * Strict YouTube Study Mode engine:
     * - Blocks Shorts shelf/tab/player, Home feed, and distracting Recommendations.
     * - Allows search, whitelisted educational channels, and study/lecture videos.
     */
    private val studyKeywords = listOf(
        "lecture", "tutorial", "course", "chapter", "ncert", "jee", "neet", "upsc",
        "math", "physics", "chemistry", "biology", "dsa", "coding", "programming",
        "algorithm", "notes", "revision", "explained", "exam", "class "
    )

    val launcherPackages: Set<String> = setOf(
        "com.sec.android.app.launcher",
        "com.google.android.apps.nexuslauncher",
        "com.miui.home",
        "com.android.launcher3",
        "com.android.launcher",
        "com.oppo.launcher",
        "com.vivo.launcher",
        "com.oneplus.launcher"
    )

    fun detectYouTubeStudyViolation(viewIdsAndTexts: List<String>, state: FocusConfigState): FocusDecision {
        val studyOn = state.youtubeStudyMode || state.youtubeMode == SpecialAppMode.STUDY_MODE
        if (!studyOn || isEmergencyUnlockActive(state)) {
            return FocusDecision(FocusVerdict.ALLOW, "YouTube Study Mode off.")
        }
        val combined = viewIdsAndTexts.joinToString(" ").lowercase(Locale.ROOT)
        // Always block Shorts inside YouTube Study Mode
        if (combined.contains("reel_player") || combined.contains("shorts_pivot") ||
            combined.contains("shorts_shelf") || combined.contains("#shorts") ||
            combined.contains("remix this short")
        ) {
            return FocusDecision(FocusVerdict.BLOCK_SHORT_FORM, "YouTube Study Mode blocked Shorts.")
        }
        // Always allow search input so student can look up lectures
        if (combined.contains("search_edit_text") || combined.contains("search_query")) {
            return FocusDecision(FocusVerdict.ALLOW, "Search allowed in YouTube Study Mode.")
        }
        // Allow whitelisted educational channels or clear study keywords
        val channelAllowed = state.allowedYouTubeChannels.any { combined.contains(it.trim().lowercase(Locale.ROOT)) }
        val studyHit = studyKeywords.any { combined.contains(it) }
        if (channelAllowed || studyHit) {
            return FocusDecision(FocusVerdict.ALLOW, "Allowed study video/channel.")
        }
        // Block Home feed / Trending / distracting recommendations when enabled
        if (state.blockYoutubeHomeFeedInStudy &&
            (combined.contains("rich_grid") || combined.contains("home feed") ||
                combined.contains("trending") || combined.contains("up next") ||
                combined.contains("recommended"))
        ) {
            return FocusDecision(
                FocusVerdict.BLOCK_STUDY_MODE,
                "YouTube Study Mode blocked Home/Recommendations. Use Search or an Allowed Channel."
            )
        }
        return FocusDecision(FocusVerdict.ALLOW, "OK")
    }

    /** Prevents Home/Launcher bypass during active Strict Focus (never blocks dialer, emergency, or Settings!). */
    fun shouldBlockLauncherInStrict(
        packageName: String?,
        state: FocusConfigState,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        val pkg = packageName?.lowercase(Locale.ROOT)?.trim().orEmpty()
        if (pkg.isEmpty() || isProtectedPackage(pkg)) return false
        if (!isStrictSessionActive(state, nowMs) || !state.blockHomeBypassInStrict) return false
        return pkg in launcherPackages || pkg.contains(".launcher")
    }

    /** Blocks notifications from blocked apps while a focus session is active (never blocks calls/emergency/Settings). */
    fun shouldBlockNotification(
        packageName: String?,
        state: FocusConfigState,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        val pkg = packageName?.lowercase(Locale.ROOT)?.trim().orEmpty()
        if (pkg.isEmpty() || isProtectedPackage(pkg)) return false
        if (!state.blockNotificationsFromBlockedApps || !state.activeSessionRunning) return false
        if (pkg == "com.google.android.youtube" && state.youtubeMode == SpecialAppMode.BLOCK_ALL) return true
        if (pkg in monitoredBrowserPackages && state.browserMode == SpecialAppMode.BLOCK_ALL) return true
        return state.appRules[pkg]?.hardBlocked == true
    }

    fun formatLimitMinutes(totalMinutes: Int): String {
        val m = totalMinutes.coerceAtLeast(0)
        val h = m / 60
        val rem = m % 60
        return when {
            h > 0 && rem > 0 -> "${h}h ${rem}m"
            h > 0 -> "${h}h"
            else -> "${rem}m"
        }
    }

    fun applyDistractionOnboardingDefaults(
        state: FocusConfigState,
        selected: Set<String>
    ): FocusConfigState {
        var next = state.copy(selectedDistractions = selected, onboardingCompleted = true)
        if ("Shorts & reels" in selected) {
            next = next.copy(blockReels = true, blockShorts = true, blockSpotlight = true, blockFacebookReels = true)
        }
        if ("YouTube videos" in selected) {
            next = next.copy(youtubeMode = SpecialAppMode.STUDY_MODE, youtubeStudyMode = true, blockYoutubeHomeFeedInStudy = true)
        }
        if ("Texting/Chatting" in selected) {
            next = applySocialShortsPreset(next)
        }
        if ("Mobile games" in selected) {
            next = applyGamingPreset(next)
        }
        if ("Notifications" in selected) {
            next = next.copy(blockNotificationsFromBlockedApps = true)
        }
        if ("Websites" in selected) {
            next = applyAdultPreset(next.copy(browserMode = SpecialAppMode.STUDY_MODE, browserStudyMode = true))
        }
        return next
    }

    fun isHourInSchedule(currentHour: Int, fromHour: Int, toHour: Int): Boolean {
        if (fromHour == toHour) return false
        val h = currentHour.coerceIn(0, 23)
        val f = fromHour.coerceIn(0, 23)
        val t = toHour.coerceIn(0, 23)
        return if (f < t) h in f until t else (h >= f || h < t)
    }

    /** True only when YouTube Gatekeeper is ON and current grant window has expired. */
    fun shouldShowYouTubeGate(state: FocusConfigState, nowMs: Long = System.currentTimeMillis()): Boolean =
        state.youtubeGateEnabled && nowMs >= state.youtubeGateUntilMs

    /** Grants YouTube access cleanly for [minutes], advancing gateUntil so popup never loops. */
    fun grantYouTubeGate(
        state: FocusConfigState,
        minutes: Int,
        nowMs: Long = System.currentTimeMillis()
    ): FocusConfigState = state.copy(
        youtubeGateUntilMs = nowMs + minutes.coerceIn(1, 720) * 60_000L
    )

    private fun parseMinutes(hhmm: String): Int? = runCatching {
        val t = LocalTime.parse(hhmm.trim())
        t.hour * 60 + t.minute
    }.getOrNull()
}

enum class AppCategory(val label: String) {
    SOCIAL("Social"),
    VIDEO("Video"),
    GAMING("Gaming"),
    ADULT("Adult"),
    OTHER("Other")
}

data class TreeLevelInfo(
    val level: Int,
    val title: String,
    val totalMinutes: Int,
    val nextLevelMinutes: Int,
    val progress: Float
)


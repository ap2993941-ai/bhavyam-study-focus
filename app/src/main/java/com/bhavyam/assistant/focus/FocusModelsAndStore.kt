package com.bhavyam.assistant.focus

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Original Regain-style Focus Suite models and persistent package-name-keyed store.
 *
 * Key design guarantees:
 * - Blocks are keyed strictly by Android package name so uninstalling and reinstalling
 *   an app NEVER clears its block or daily limit.
 * - Protected calling/emergency/telecom packages can NEVER be blocked.
 * - Zero copyrighted assets or copied code.
 */
enum class FocusThemePreset(
    val label: String,
    val accentHex: Long,
    val surfaceHex: Long,
    val backgroundHex: Long
) {
    MIDNIGHT_SLATE("Midnight Slate", 0xFF38BDF8, 0xFF141B23, 0xFF0E1319),
    OCEAN_FOCUS("Ocean Focus", 0xFF2DD4BF, 0xFF0F2229, 0xFF08161C),
    FOREST_CALM("Forest Calm", 0xFF4ADE80, 0xFF13221A, 0xFF0B150F),
    WARM_AMBER("Warm Amber", 0xFFF59E0B, 0xFF221B11, 0xFF151009),
    PURE_MONO("Pure Mono", 0xFFE2E8F0, 0xFF18181B, 0xFF09090B)
}

enum class FocusAudioPreset(val label: String, val licenseNote: String) {
    SILENCE("Silence", "No audio"),
    RAIN_WASH("Rain Wash", "Procedural synth (100% original)"),
    THUNDERSTORM("Thunderstorm", "Procedural synth (100% original)"),
    BROWN_NOISE("Brown Noise", "Procedural synth (100% original)"),
    WHITE_NOISE("White Noise", "Procedural synth (100% original)"),
    LOFI_HUM("Lo-Fi Focus", "Procedural synth (100% original)"),
    SOFT_WIND("Soft Wind", "Procedural synth (100% original)"),
    BINAURAL_40HZ("40Hz Gamma", "Procedural synth (use headphones)"),
    WARM_DRONE("Warm Drone", "Procedural synth (100% original)")
}

enum class FocusTimerMode(val label: String) {
    TIMER("Timer"),
    STOPWATCH("Stopwatch"),
    POMODORO("Pomodoro")
}

data class FocusAppRule(
    val packageName: String,
    val displayName: String,
    val hardBlocked: Boolean = true,
    val dailyLimitMinutes: Int = 30,
    val strictMode: Boolean = false,
    val blockShortForm: Boolean = true,
    val blockedSinceMs: Long = System.currentTimeMillis()
)

data class FocusScheduleBlock(
    val id: String = UUID.randomUUID().toString().take(8),
    val title: String,
    val startHhMm: String,
    val endHhMm: String,
    val daysOfWeek: Set<Int> = setOf(1, 2, 3, 4, 5), // ISO 1=Mon..7=Sun
    val targetPackages: Set<String> = emptySet(),
    val enabled: Boolean = true,
    val calendarDateIso: String? = null // optional single-day calendar event YYYY-MM-DD
)

data class FocusDailyStat(
    val dateIso: String,
    val focusMinutes: Int = 0,
    val blockedAttempts: Int = 0,
    val goalMinutes: Int = 60,
    val appMinutes: Map<String, Int> = emptyMap()
)

data class FocusLeaderboardEntry(
    val memberId: String,
    val displayName: String,
    val focusMinutesThisWeek: Int,
    val streakDays: Int,
    val isSelf: Boolean = false
)

data class FocusRoom(
    val roomCode: String,
    val name: String,
    val ownerName: String,
    val goalMinutesDaily: Int,
    val members: List<FocusLeaderboardEntry>,
    val syncedWithCloud: Boolean = false
)

data class FocusConfigState(
    val theme: FocusThemePreset = FocusThemePreset.MIDNIGHT_SLATE,
    val audioPreset: FocusAudioPreset = FocusAudioPreset.SILENCE,
    val strictModeGlobal: Boolean = false,
    val blockReels: Boolean = true,
    val blockShorts: Boolean = true,
    val blockSpotlight: Boolean = true,
    val blockFacebookReels: Boolean = true,
    val adultSiteBlockerEnabled: Boolean = true,
    val blockFloatingWindowInStrict: Boolean = true,
    val blockSplitScreenInStrict: Boolean = true,
    val youtubeStudyMode: Boolean = false,
    val allowedYouTubeChannels: Set<String> = setOf("3Blue1Brown", "Khan Academy", "NPTEL", "MIT OpenCourseWare"),
    val browserStudyMode: Boolean = false,
    val allowedBrowserSites: Set<String> = setOf("wikipedia.org", "developer.android.com", "arxiv.org", "khanacademy.org"),
    val customBlockedDomains: Set<String> = emptySet(),
    val dailyFocusGoalMinutes: Int = 90,
    val emergencyUnlockDelayMinutes: Int = 10,
    val emergencyUnlockRequestedAtMs: Long? = null,
    val emergencyUnlockActiveUntilMs: Long? = null,
    val appRules: Map<String, FocusAppRule> = defaultStarterRules(),
    val schedules: List<FocusScheduleBlock> = emptyList(),
    val dailyStats: List<FocusDailyStat> = emptyList(),
    val rooms: List<FocusRoom> = emptyList(),
    // Active Regain-Plus focus session (persisted so Strict Mode survives app restart)
    val activeSessionRunning: Boolean = false,
    val activeSessionStrict: Boolean = false,
    val activeSessionDurationMinutes: Int = 25,
    val activeSessionEndsAtMs: Long? = null,
    val activeSessionPausedRemainingSec: Int? = null,
    val activeSessionSubject: String = "General Study",
    val activeSessionTaskId: String? = null,
    val whitelistPackages: Set<String> = defaultWhitelistPackages(),
    val forestTrees: List<ForestTree> = emptyList(),
    val xpPoints: Int = 0,
    val subjectMinutes: Map<String, Int> = emptyMap(),
    val lastTreeWilted: Boolean = false,
    // v2.5.0 FREE & unlocked Regain/Stay Focused fields (zero paywall / zero PRO / zero license check)
    val onboardingCompleted: Boolean = false,
    val selectedDistractions: Set<String> = emptySet(),
    val youtubeMode: SpecialAppMode = SpecialAppMode.ALLOW_ALL,
    val browserMode: SpecialAppMode = SpecialAppMode.ALLOW_ALL,
    val blockNotificationsFromBlockedApps: Boolean = true,
    val blockHomeBypassInStrict: Boolean = true,
    val blockYoutubeHomeFeedInStudy: Boolean = true,
    // v2.6.0 merged Bhavyam-v10 (ShortsGuard v3.1.0) fields — single AGENTS.md Rewards system
    val coins: Int = 0,
    val totalStudyMinutes: Int = 0,
    val bestStreak: Int = 0,
    val claimedRewards: Set<String> = emptySet(),
    val customPrizes: List<String> = listOf("Watch 1 movie episode", "Favorite snack treat", "30 min gaming break"),
    val rewardHistory: List<String> = emptyList(),
    val redeemCountDateIso: String = "",
    val redeemCountToday: Int = 0,
    val examDayEpoch: Long = 0L,
    val journalEntries: List<String> = emptyList(),
    val customSubjects: Set<String> = emptySet(),
    val studyApps: Set<String> = emptySet(),
    val warnOnlyWhenUnlocked: Boolean = false,
    val eyeCare2020Enabled: Boolean = false,
    val youtubeGateEnabled: Boolean = false,
    val youtubeGateUntilMs: Long = 0L,
    val targetEnabled: Map<String, Boolean> = emptyMap(),
    val targetLimitSecToday: Map<String, Int> = emptyMap(),
    val targetUsedSecToday: Map<String, Int> = emptyMap(),
    val targetBlocksToday: Map<String, Int> = emptyMap(),
    val targetStatsDateIso: String = "",
    val scheduleFromHour: Int = 0,
    val scheduleToHour: Int = 0,
    val blockAllAppsInFocus: Boolean = false,
    // v10.0 Pure Study well-being & soundscape settings
    val bedtimeWindDownEnabled: Boolean = false,
    val hydrationReminderEnabled: Boolean = false,
    val stretchReminderEnabled: Boolean = false,
    val faceDownDeepWorkOptIn: Boolean = false,
    val soundVolume: Float = 0.45f,
    val streakFreezeAvailable: Int = 1
) {
    companion object {
        fun defaultWhitelistPackages(): Set<String> = setOf(
            "com.android.settings",
            "com.samsung.android.settings",
            "com.google.android.keep",
            "com.samsung.android.app.notes",
            "com.notion.id",
            "com.obsidian.md"
        )

        fun defaultStarterRules(): Map<String, FocusAppRule> = linkedMapOf(
            "com.android.chrome" to FocusAppRule(
                packageName = "com.android.chrome",
                displayName = "Chrome",
                hardBlocked = false,
                dailyLimitMinutes = 140, // 2h 20m default limit
                strictMode = false,
                blockShortForm = true
            ),
            "com.google.android.youtube" to FocusAppRule(
                packageName = "com.google.android.youtube",
                displayName = "YouTube",
                hardBlocked = false,
                dailyLimitMinutes = 100, // 1h 40m default limit
                strictMode = false,
                blockShortForm = true
            ),
            "com.instagram.android" to FocusAppRule(
                packageName = "com.instagram.android",
                displayName = "Instagram",
                hardBlocked = false,
                dailyLimitMinutes = 25,
                strictMode = false,
                blockShortForm = true
            ),
            "com.snapchat.android" to FocusAppRule(
                packageName = "com.snapchat.android",
                displayName = "Snapchat",
                hardBlocked = false,
                dailyLimitMinutes = 15,
                strictMode = false,
                blockShortForm = true
            ),
            "com.facebook.katana" to FocusAppRule(
                packageName = "com.facebook.katana",
                displayName = "Facebook",
                hardBlocked = false,
                dailyLimitMinutes = 20,
                strictMode = false,
                blockShortForm = true
            )
        )
    }
}

enum class SpecialAppMode(val label: String, val subtitle: String) {
    ALLOW_ALL("Allow completely", "Normal access (daily limit still applies)"),
    BLOCK_ALL("Block completely", "Always blocked during focus"),
    STUDY_MODE("Study Mode", "Allow only study/whitelisted content — FREE")
}

/**
 * Persists all focus rules keyed by package name in app-private storage (focus_suite.json).
 * Survives uninstall/reinstall of any blocked third-party app.
 */
class FocusPreferencesStore(context: Context) {

    private val file = File(context.filesDir, "focus_suite.json")

    fun load(): FocusConfigState {
        if (!file.isFile) return FocusConfigState()
        return runCatching { fromJson(file.readText(Charsets.UTF_8)) }
            .getOrDefault(FocusConfigState())
    }

    fun save(state: FocusConfigState) {
        runCatching {
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, "focus_suite.json.tmp")
            tmp.writeText(toJson(state), Charsets.UTF_8)
            tmp.renameTo(file)
            stateVersionFlow.value = System.nanoTime()
        }
    }

    companion object {
        val stateVersionFlow = kotlinx.coroutines.flow.MutableStateFlow(0L)

        fun toJson(state: FocusConfigState): String {
            val root = JSONObject()
            root.put("theme", state.theme.name)
            root.put("audioPreset", state.audioPreset.name)
            root.put("strictModeGlobal", state.strictModeGlobal)
            root.put("blockReels", state.blockReels)
            root.put("blockShorts", state.blockShorts)
            root.put("blockSpotlight", state.blockSpotlight)
            root.put("blockFacebookReels", state.blockFacebookReels)
            root.put("adultSiteBlockerEnabled", state.adultSiteBlockerEnabled)
            root.put("blockFloatingWindowInStrict", state.blockFloatingWindowInStrict)
            root.put("blockSplitScreenInStrict", state.blockSplitScreenInStrict)
            root.put("youtubeStudyMode", state.youtubeStudyMode)
            root.put("allowedYouTubeChannels", JSONArray(state.allowedYouTubeChannels.toList()))
            root.put("browserStudyMode", state.browserStudyMode)
            root.put("allowedBrowserSites", JSONArray(state.allowedBrowserSites.toList()))
            root.put("customBlockedDomains", JSONArray(state.customBlockedDomains.toList()))
            root.put("dailyFocusGoalMinutes", state.dailyFocusGoalMinutes)
            root.put("emergencyUnlockDelayMinutes", state.emergencyUnlockDelayMinutes)
            state.emergencyUnlockRequestedAtMs?.let { root.put("emergencyUnlockRequestedAtMs", it) }
            state.emergencyUnlockActiveUntilMs?.let { root.put("emergencyUnlockActiveUntilMs", it) }

            root.put("activeSessionRunning", state.activeSessionRunning)
            root.put("activeSessionStrict", state.activeSessionStrict)
            root.put("activeSessionDurationMinutes", state.activeSessionDurationMinutes)
            state.activeSessionEndsAtMs?.let { root.put("activeSessionEndsAtMs", it) }
            state.activeSessionPausedRemainingSec?.let { root.put("activeSessionPausedRemainingSec", it) }
            root.put("activeSessionSubject", state.activeSessionSubject)
            state.activeSessionTaskId?.let { root.put("activeSessionTaskId", it) }
            root.put("whitelistPackages", JSONArray(state.whitelistPackages.toList()))
            root.put("xpPoints", state.xpPoints)
            root.put("subjectMinutes", JSONObject(state.subjectMinutes))
            root.put("lastTreeWilted", state.lastTreeWilted)
            root.put("onboardingCompleted", state.onboardingCompleted)
            root.put("selectedDistractions", JSONArray(state.selectedDistractions.toList()))
            root.put("youtubeMode", state.youtubeMode.name)
            root.put("browserMode", state.browserMode.name)
            root.put("blockNotificationsFromBlockedApps", state.blockNotificationsFromBlockedApps)
            root.put("blockHomeBypassInStrict", state.blockHomeBypassInStrict)
            root.put("blockYoutubeHomeFeedInStudy", state.blockYoutubeHomeFeedInStudy)
            // v2.6.0 merged fields
            root.put("coins", state.coins)
            root.put("totalStudyMinutes", state.totalStudyMinutes)
            root.put("bestStreak", state.bestStreak)
            root.put("claimedRewards", JSONArray(state.claimedRewards.toList()))
            root.put("customPrizes", JSONArray(state.customPrizes))
            root.put("rewardHistory", JSONArray(state.rewardHistory))
            root.put("redeemCountDateIso", state.redeemCountDateIso)
            root.put("redeemCountToday", state.redeemCountToday)
            root.put("examDayEpoch", state.examDayEpoch)
            root.put("journalEntries", JSONArray(state.journalEntries))
            root.put("customSubjects", JSONArray(state.customSubjects.toList()))
            root.put("studyApps", JSONArray(state.studyApps.toList()))
            root.put("warnOnlyWhenUnlocked", state.warnOnlyWhenUnlocked)
            root.put("eyeCare2020Enabled", state.eyeCare2020Enabled)
            root.put("youtubeGateEnabled", state.youtubeGateEnabled)
            root.put("youtubeGateUntilMs", state.youtubeGateUntilMs)
            root.put("targetEnabled", JSONObject(state.targetEnabled))
            root.put("targetLimitSecToday", JSONObject(state.targetLimitSecToday))
            root.put("targetUsedSecToday", JSONObject(state.targetUsedSecToday))
            root.put("targetBlocksToday", JSONObject(state.targetBlocksToday))
            root.put("targetStatsDateIso", state.targetStatsDateIso)
            root.put("scheduleFromHour", state.scheduleFromHour)
            root.put("scheduleToHour", state.scheduleToHour)
            root.put("blockAllAppsInFocus", state.blockAllAppsInFocus)
            root.put("bedtimeWindDownEnabled", state.bedtimeWindDownEnabled)
            root.put("hydrationReminderEnabled", state.hydrationReminderEnabled)
            root.put("stretchReminderEnabled", state.stretchReminderEnabled)
            root.put("faceDownDeepWorkOptIn", state.faceDownDeepWorkOptIn)
            root.put("soundVolume", state.soundVolume.toDouble())
            root.put("streakFreezeAvailable", state.streakFreezeAvailable)
            val treesArr = JSONArray()
            state.forestTrees.forEach { t ->
                treesArr.put(
                    JSONObject().apply {
                        put("id", t.id)
                        put("subject", t.subject)
                        put("minutes", t.minutes)
                        put("state", t.state.name)
                    }
                )
            }
            root.put("forestTrees", treesArr)

            val rulesObj = JSONObject()
            state.appRules.values.forEach { rule ->
                rulesObj.put(
                    rule.packageName,
                    JSONObject().apply {
                        put("packageName", rule.packageName)
                        put("displayName", rule.displayName)
                        put("hardBlocked", rule.hardBlocked)
                        put("dailyLimitMinutes", rule.dailyLimitMinutes)
                        put("strictMode", rule.strictMode)
                        put("blockShortForm", rule.blockShortForm)
                        put("blockedSinceMs", rule.blockedSinceMs)
                    }
                )
            }
            root.put("appRules", rulesObj)

            val schedArr = JSONArray()
            state.schedules.forEach { s ->
                schedArr.put(
                    JSONObject().apply {
                        put("id", s.id)
                        put("title", s.title)
                        put("startHhMm", s.startHhMm)
                        put("endHhMm", s.endHhMm)
                        put("daysOfWeek", JSONArray(s.daysOfWeek.toList()))
                        put("targetPackages", JSONArray(s.targetPackages.toList()))
                        put("enabled", s.enabled)
                        s.calendarDateIso?.let { put("calendarDateIso", it) }
                    }
                )
            }
            root.put("schedules", schedArr)

            val statsArr = JSONArray()
            state.dailyStats.forEach { d ->
                statsArr.put(
                    JSONObject().apply {
                        put("dateIso", d.dateIso)
                        put("focusMinutes", d.focusMinutes)
                        put("blockedAttempts", d.blockedAttempts)
                        put("goalMinutes", d.goalMinutes)
                        put("appMinutes", JSONObject(d.appMinutes))
                    }
                )
            }
            root.put("dailyStats", statsArr)

            val roomArr = JSONArray()
            state.rooms.forEach { r ->
                val memArr = JSONArray()
                r.members.forEach { m ->
                    memArr.put(
                        JSONObject().apply {
                            put("memberId", m.memberId)
                            put("displayName", m.displayName)
                            put("focusMinutesThisWeek", m.focusMinutesThisWeek)
                            put("streakDays", m.streakDays)
                            put("isSelf", m.isSelf)
                        }
                    )
                }
                roomArr.put(
                    JSONObject().apply {
                        put("roomCode", r.roomCode)
                        put("name", r.name)
                        put("ownerName", r.ownerName)
                        put("goalMinutesDaily", r.goalMinutesDaily)
                        put("members", memArr)
                        put("syncedWithCloud", r.syncedWithCloud)
                    }
                )
            }
            root.put("rooms", roomArr)
            return root.toString()
        }

        fun fromJson(raw: String): FocusConfigState {
            val root = JSONObject(raw)
            fun strSet(key: String, fallback: Set<String> = emptySet()): Set<String> {
                val arr = root.optJSONArray(key) ?: return fallback
                return (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotBlank() }.toSet()
            }
            val rules = linkedMapOf<String, FocusAppRule>()
            val rulesObj = root.optJSONObject("appRules")
            if (rulesObj != null) {
                val keys = rulesObj.keys()
                while (keys.hasNext()) {
                    val pkg = keys.next()
                    val o = rulesObj.optJSONObject(pkg) ?: continue
                    rules[pkg] = FocusAppRule(
                        packageName = pkg,
                        displayName = o.optString("displayName", pkg),
                        hardBlocked = o.optBoolean("hardBlocked", true),
                        dailyLimitMinutes = o.optInt("dailyLimitMinutes", 30),
                        strictMode = o.optBoolean("strictMode", false),
                        blockShortForm = o.optBoolean("blockShortForm", true),
                        blockedSinceMs = o.optLong("blockedSinceMs", 0L)
                    )
                }
            }
            val schedules = mutableListOf<FocusScheduleBlock>()
            val schedArr = root.optJSONArray("schedules")
            if (schedArr != null) {
                for (i in 0 until schedArr.length()) {
                    val o = schedArr.optJSONObject(i) ?: continue
                    val daysArr = o.optJSONArray("daysOfWeek")
                    val days = if (daysArr != null) (0 until daysArr.length()).map { daysArr.optInt(it) }.toSet() else setOf(1, 2, 3, 4, 5)
                    val pkgArr = o.optJSONArray("targetPackages")
                    val pkgs = if (pkgArr != null) (0 until pkgArr.length()).map { pkgArr.optString(it) }.toSet() else emptySet()
                    schedules.add(
                        FocusScheduleBlock(
                            id = o.optString("id"),
                            title = o.optString("title"),
                            startHhMm = o.optString("startHhMm"),
                            endHhMm = o.optString("endHhMm"),
                            daysOfWeek = days,
                            targetPackages = pkgs,
                            enabled = o.optBoolean("enabled", true),
                            calendarDateIso = o.optString("calendarDateIso").ifBlank { null }
                        )
                    )
                }
            }
            val stats = mutableListOf<FocusDailyStat>()
            val statsArr = root.optJSONArray("dailyStats")
            if (statsArr != null) {
                for (i in 0 until statsArr.length()) {
                    val o = statsArr.optJSONObject(i) ?: continue
                    val appObj = o.optJSONObject("appMinutes")
                    val appMap = linkedMapOf<String, Int>()
                    if (appObj != null) {
                        val ks = appObj.keys()
                        while (ks.hasNext()) {
                            val k = ks.next()
                            appMap[k] = appObj.optInt(k, 0)
                        }
                    }
                    stats.add(
                        FocusDailyStat(
                            dateIso = o.optString("dateIso"),
                            focusMinutes = o.optInt("focusMinutes", 0),
                            blockedAttempts = o.optInt("blockedAttempts", 0),
                            goalMinutes = o.optInt("goalMinutes", 60),
                            appMinutes = appMap
                        )
                    )
                }
            }
            val rooms = mutableListOf<FocusRoom>()
            val roomArr = root.optJSONArray("rooms")
            if (roomArr != null) {
                for (i in 0 until roomArr.length()) {
                    val o = roomArr.optJSONObject(i) ?: continue
                    val memArr = o.optJSONArray("members")
                    val members = mutableListOf<FocusLeaderboardEntry>()
                    if (memArr != null) {
                        for (j in 0 until memArr.length()) {
                            val m = memArr.optJSONObject(j) ?: continue
                            members.add(
                                FocusLeaderboardEntry(
                                    memberId = m.optString("memberId"),
                                    displayName = m.optString("displayName"),
                                    focusMinutesThisWeek = m.optInt("focusMinutesThisWeek", 0),
                                    streakDays = m.optInt("streakDays", 0),
                                    isSelf = m.optBoolean("isSelf", false)
                                )
                            )
                        }
                    }
                    rooms.add(
                        FocusRoom(
                            roomCode = o.optString("roomCode"),
                            name = o.optString("name"),
                            ownerName = o.optString("ownerName"),
                            goalMinutesDaily = o.optInt("goalMinutesDaily", 90),
                            members = members,
                            syncedWithCloud = o.optBoolean("syncedWithCloud", false)
                        )
                    )
                }
            }

            val trees = mutableListOf<ForestTree>()
            val treesArr = root.optJSONArray("forestTrees")
            if (treesArr != null) {
                for (i in 0 until treesArr.length()) {
                    val t = treesArr.optJSONObject(i) ?: continue
                    trees.add(
                        ForestTree(
                            id = t.optString("id"),
                            subject = t.optString("subject", "Focus"),
                            minutes = t.optInt("minutes", 25),
                            state = runCatching { ForestTreeState.valueOf(t.optString("state")) }.getOrDefault(ForestTreeState.HEALTHY)
                        )
                    )
                }
            }
            val subjMap = linkedMapOf<String, Int>()
            val subjObj = root.optJSONObject("subjectMinutes")
            if (subjObj != null) {
                val ks = subjObj.keys()
                while (ks.hasNext()) {
                    val k = ks.next()
                    subjMap[k] = subjObj.optInt(k, 0)
                }
            }

            return FocusConfigState(
                theme = runCatching { FocusThemePreset.valueOf(root.optString("theme")) }.getOrDefault(FocusThemePreset.MIDNIGHT_SLATE),
                audioPreset = runCatching { FocusAudioPreset.valueOf(root.optString("audioPreset")) }.getOrDefault(FocusAudioPreset.SILENCE),
                strictModeGlobal = root.optBoolean("strictModeGlobal", false),
                blockReels = root.optBoolean("blockReels", true),
                blockShorts = root.optBoolean("blockShorts", true),
                blockSpotlight = root.optBoolean("blockSpotlight", true),
                blockFacebookReels = root.optBoolean("blockFacebookReels", true),
                adultSiteBlockerEnabled = root.optBoolean("adultSiteBlockerEnabled", true),
                blockFloatingWindowInStrict = root.optBoolean("blockFloatingWindowInStrict", true),
                blockSplitScreenInStrict = root.optBoolean("blockSplitScreenInStrict", true),
                youtubeStudyMode = root.optBoolean("youtubeStudyMode", false),
                allowedYouTubeChannels = strSet("allowedYouTubeChannels", FocusConfigState().allowedYouTubeChannels),
                browserStudyMode = root.optBoolean("browserStudyMode", false),
                allowedBrowserSites = strSet("allowedBrowserSites", FocusConfigState().allowedBrowserSites),
                customBlockedDomains = strSet("customBlockedDomains"),
                dailyFocusGoalMinutes = root.optInt("dailyFocusGoalMinutes", 90),
                emergencyUnlockDelayMinutes = root.optInt("emergencyUnlockDelayMinutes", 10),
                emergencyUnlockRequestedAtMs = if (root.has("emergencyUnlockRequestedAtMs")) root.optLong("emergencyUnlockRequestedAtMs") else null,
                emergencyUnlockActiveUntilMs = if (root.has("emergencyUnlockActiveUntilMs")) root.optLong("emergencyUnlockActiveUntilMs") else null,
                appRules = rules.ifEmpty { FocusConfigState.defaultStarterRules() },
                schedules = schedules,
                dailyStats = stats,
                rooms = rooms,
                activeSessionRunning = root.optBoolean("activeSessionRunning", false),
                activeSessionStrict = root.optBoolean("activeSessionStrict", false),
                activeSessionDurationMinutes = root.optInt("activeSessionDurationMinutes", 25),
                activeSessionEndsAtMs = if (root.has("activeSessionEndsAtMs")) root.optLong("activeSessionEndsAtMs") else null,
                activeSessionPausedRemainingSec = if (root.has("activeSessionPausedRemainingSec")) root.optInt("activeSessionPausedRemainingSec") else null,
                activeSessionSubject = root.optString("activeSessionSubject", "General Study"),
                activeSessionTaskId = root.optString("activeSessionTaskId").ifBlank { null },
                whitelistPackages = strSet("whitelistPackages", FocusConfigState.defaultWhitelistPackages()),
                forestTrees = trees,
                xpPoints = root.optInt("xpPoints", 0),
                subjectMinutes = subjMap,
                lastTreeWilted = root.optBoolean("lastTreeWilted", false),
                onboardingCompleted = root.optBoolean("onboardingCompleted", false),
                selectedDistractions = strSet("selectedDistractions"),
                youtubeMode = runCatching { SpecialAppMode.valueOf(root.optString("youtubeMode")) }.getOrDefault(SpecialAppMode.ALLOW_ALL),
                browserMode = runCatching { SpecialAppMode.valueOf(root.optString("browserMode")) }.getOrDefault(SpecialAppMode.ALLOW_ALL),
                blockNotificationsFromBlockedApps = root.optBoolean("blockNotificationsFromBlockedApps", true),
                blockHomeBypassInStrict = root.optBoolean("blockHomeBypassInStrict", true),
                blockYoutubeHomeFeedInStudy = root.optBoolean("blockYoutubeHomeFeedInStudy", true),
                coins = root.optInt("coins", 0),
                totalStudyMinutes = root.optInt("totalStudyMinutes", stats.sumOf { it.focusMinutes }),
                bestStreak = root.optInt("bestStreak", 0),
                claimedRewards = strSet("claimedRewards"),
                customPrizes = root.optJSONArray("customPrizes")?.let { arr ->
                    (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotBlank() }
                } ?: FocusConfigState().customPrizes,
                rewardHistory = root.optJSONArray("rewardHistory")?.let { arr ->
                    (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotBlank() }
                } ?: emptyList(),
                redeemCountDateIso = root.optString("redeemCountDateIso", ""),
                redeemCountToday = root.optInt("redeemCountToday", 0),
                examDayEpoch = root.optLong("examDayEpoch", 0L),
                journalEntries = root.optJSONArray("journalEntries")?.let { arr ->
                    (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotBlank() }
                } ?: emptyList(),
                customSubjects = strSet("customSubjects"),
                studyApps = strSet("studyApps"),
                warnOnlyWhenUnlocked = root.optBoolean("warnOnlyWhenUnlocked", false),
                eyeCare2020Enabled = root.optBoolean("eyeCare2020Enabled", false),
                youtubeGateEnabled = root.optBoolean("youtubeGateEnabled", false),
                youtubeGateUntilMs = root.optLong("youtubeGateUntilMs", 0L),
                targetEnabled = root.optJSONObject("targetEnabled")?.let { obj ->
                    buildMap { obj.keys().forEach { k -> put(k, obj.optBoolean(k, false)) } }
                } ?: emptyMap(),
                targetLimitSecToday = root.optJSONObject("targetLimitSecToday")?.let { obj ->
                    buildMap { obj.keys().forEach { k -> put(k, obj.optInt(k, 0)) } }
                } ?: emptyMap(),
                targetUsedSecToday = root.optJSONObject("targetUsedSecToday")?.let { obj ->
                    buildMap { obj.keys().forEach { k -> put(k, obj.optInt(k, 0)) } }
                } ?: emptyMap(),
                targetBlocksToday = root.optJSONObject("targetBlocksToday")?.let { obj ->
                    buildMap { obj.keys().forEach { k -> put(k, obj.optInt(k, 0)) } }
                } ?: emptyMap(),
                targetStatsDateIso = root.optString("targetStatsDateIso", ""),
                scheduleFromHour = root.optInt("scheduleFromHour", 0),
                scheduleToHour = root.optInt("scheduleToHour", 0),
                blockAllAppsInFocus = root.optBoolean("blockAllAppsInFocus", false),
                bedtimeWindDownEnabled = root.optBoolean("bedtimeWindDownEnabled", false),
                hydrationReminderEnabled = root.optBoolean("hydrationReminderEnabled", false),
                stretchReminderEnabled = root.optBoolean("stretchReminderEnabled", false),
                faceDownDeepWorkOptIn = root.optBoolean("faceDownDeepWorkOptIn", false),
                soundVolume = root.optDouble("soundVolume", 0.45).toFloat().coerceIn(0.05f, 0.95f),
                streakFreezeAvailable = root.optInt("streakFreezeAvailable", 1)
            )
        }
    }
}

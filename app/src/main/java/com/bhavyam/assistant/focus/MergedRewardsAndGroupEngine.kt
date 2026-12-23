package com.bhavyam.assistant.focus

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.KeyStore
import java.security.SecureRandom
import java.time.LocalDate
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Merged v2.6.0 engine containing ALL features from Bhavyam-v10 (ShortsGuard v3.1.0)
 * integrated directly into the main BHAVYAM/ITACHI Compose app (`com.bhavyam.assistant`):
 *
 * 1. Single AGENTS.md Rewards System (Coins, Daily/Weekly Challenges, 5 Badges, Levels,
 *    +5m Shorts/Reels Redeem, Custom Prizes, Reward History)
 * 2. 8 Short-Form Target Budgets with YouTube Video -> Shorts linking
 * 3. Android Keystore AES-256-GCM Secret Storage (zero plaintext Firebase tokens)
 * 4. Hardened HTTPS Firebase Study Groups REST client + Test Connection + Leaderboard
 * 5. Backup/Restore JSON + 30-Day CSV Study Report Export
 */

data class ShortFormTargetSpec(
    val id: String,
    val label: String,
    val packageName: String,
    val defaultLimitMinutes: Int,
    val keywords: List<String>
)

data class RewardBadge(
    val key: String,
    val display: String,
    val requiredMinutes: Int
) {
    /** Safe label extraction without fragile drop(3) emoji slicing. */
    fun cleanLabel(): String = display.substringAfter(' ').ifBlank { display }
}

data class StudyGroupMember(
    val uid: String,
    val name: String,
    val minutes: Int,
    val date: String,
    val untilMs: Long,
    val streak: Int,
    val subject: String,
    val level: Int,
    val isSelf: Boolean = false
)

data class FirebaseGroupConfig(
    val apiKey: String = "",
    val dbUrl: String = "",
    val groupCode: String = "",
    val displayName: String = "You"
)

data class FirebaseResult<T>(
    val ok: Boolean,
    val message: String,
    val data: T? = null
)

object ShortFormTargets {
    const val YT_VIDEOS = "yt_videos"
    const val YT_SHORTS = "yt_shorts"
    const val IG_REELS = "ig_reels"
    const val SNAP_SPOTLIGHT = "snap_spotlight"
    const val FB_REELS = "fb_reels"
    const val TIKTOK = "tiktok"
    const val MOJ = "moj"
    const val JOSH = "josh"

    val all: List<ShortFormTargetSpec> = listOf(
        ShortFormTargetSpec(YT_VIDEOS, "YouTube Videos", "com.google.android.youtube", 60, listOf("youtube")),
        ShortFormTargetSpec(YT_SHORTS, "YouTube Shorts", "com.google.android.youtube", 10, listOf("reel_player", "shorts_pivot", "shorts_shelf", "#shorts", "remix this short")),
        ShortFormTargetSpec(IG_REELS, "Instagram Reels", "com.instagram.android", 10, listOf("clips_viewer", "reels_viewer", "reel")),
        ShortFormTargetSpec(SNAP_SPOTLIGHT, "Snapchat Spotlight", "com.snapchat.android", 10, listOf("spotlight", "spotlight_feed")),
        ShortFormTargetSpec(FB_REELS, "Facebook Reels", "com.facebook.katana", 10, listOf("reels", "fb_shorts", "reel")),
        ShortFormTargetSpec(TIKTOK, "TikTok", "com.zhiliaoapp.musically", 10, listOf("tiktok", "for you")),
        ShortFormTargetSpec(MOJ, "Moj", "in.mohalla.video", 10, listOf("moj")),
        ShortFormTargetSpec(JOSH, "Josh", "com.eterno.shortvideos", 10, listOf("josh"))
    )

    fun byId(id: String): ShortFormTargetSpec? = all.firstOrNull { it.id == id }

    /** Ensures target stats reset cleanly when calendar date changes. */
    fun rollDateIfNeeded(state: FocusConfigState, todayIso: String): FocusConfigState {
        if (state.targetStatsDateIso == todayIso) return state
        return state.copy(
            targetStatsDateIso = todayIso,
            targetUsedSecToday = emptyMap(),
            targetBlocksToday = emptyMap()
        )
    }

    /** Effective daily limit in seconds for a target (defaults to spec limit). */
    fun limitSeconds(state: FocusConfigState, targetId: String): Int {
        state.targetLimitSecToday[targetId]?.let { return it.coerceAtLeast(0) }
        val spec = byId(targetId) ?: return 600
        return spec.defaultLimitMinutes * 60
    }

    /** True if YouTube video budget ran out — links Shorts so Shorts also closes! */
    fun isYoutubeBudgetLinkedExhausted(state: FocusConfigState, targetId: String): Boolean {
        if (targetId != YT_SHORTS) return false
        if (state.targetEnabled[YT_VIDEOS] != true) return false
        val ytLimit = limitSeconds(state, YT_VIDEOS)
        val ytUsed = state.targetUsedSecToday[YT_VIDEOS] ?: 0
        return ytLimit > 0 && ytUsed >= ytLimit
    }

    /** Records a block hit for a specific short-form target. */
    fun recordTargetBlock(state: FocusConfigState, targetId: String, todayIso: String): FocusConfigState {
        val rolled = rollDateIfNeeded(state, todayIso)
        val updated = rolled.targetBlocksToday.toMutableMap()
        updated[targetId] = (updated[targetId] ?: 0) + 1
        return rolled.copy(targetBlocksToday = updated)
    }

    /** Adds elapsed seconds safely and returns updated state + whether "1 minute left" warning should fire. */
    fun tickTargetUsage(
        state: FocusConfigState,
        targetId: String,
        deltaSeconds: Int,
        todayIso: String
    ): Pair<FocusConfigState, Boolean> {
        val rolled = rollDateIfNeeded(state, todayIso)
        val prev = rolled.targetUsedSecToday[targetId] ?: 0
        val next = (prev + deltaSeconds.coerceAtLeast(0)).coerceAtMost(86_400)
        val limit = limitSeconds(rolled, targetId)
        val warnOneMinLeft = limit > 60 && (limit - prev) > 60 && (limit - next) <= 60
        val map = rolled.targetUsedSecToday.toMutableMap().apply { put(targetId, next) }
        return rolled.copy(targetUsedSecToday = map) to warnOneMinLeft
    }
}

/**
 * Single authoritative Rewards System (per AGENTS.md from Bhavyam-v10):
 * - 1 coin per study minute
 * - Once-a-day goal bonus: 100 + minOf(streak, 30) * 5
 * - Daily Challenge (90m today) -> +50 coins
 * - Weekly Challenge (600m last 7 days) -> +300 coins
 * - 5 Badges: 1h Starter, 10h Focused, 50h Topper, 100h Master, 300h Legend
 * - Level = totalMinutes / 300 + 1
 * - Redeem +5m Shorts/Reels budget: 200 coins (max 2/day, locked during Focus/Strict!)
 * - Redeem Custom Prize: 500 coins
 */
object RewardsEngine {
    const val DAILY_CHALLENGE_MINUTES = 90
    const val DAILY_CHALLENGE_COINS = 50
    const val WEEKLY_CHALLENGE_MINUTES = 600
    const val WEEKLY_CHALLENGE_COINS = 300
    const val SHORT_FORM_REDEEM_COST = 200
    const val SHORT_FORM_REDEEM_BONUS_SEC = 300
    const val SHORT_FORM_REDEEM_MAX_PER_DAY = 2
    const val CUSTOM_PRIZE_COST = 500

    val allBadges: List<RewardBadge> = listOf(
        RewardBadge("starter", "🌱 Starter (1h)", 60),
        RewardBadge("focused", "🎯 Focused (10h)", 600),
        RewardBadge("topper", "🏆 Topper (50h)", 3000),
        RewardBadge("master", "👑 Master (100h)", 6000),
        RewardBadge("legend", "🔥 Legend (300h)", 18000)
    )

    fun levelForMinutes(totalMinutes: Int): Int = (totalMinutes.coerceAtLeast(0) / 300) + 1

    fun levelProgress(totalMinutes: Int): Float = ((totalMinutes.coerceAtLeast(0) % 300) / 300f).coerceIn(0f, 1f)

    fun unlockedBadges(totalMinutes: Int): List<RewardBadge> =
        allBadges.filter { totalMinutes >= it.requiredMinutes }

    fun badgeLabel(badgeDisplay: String): String =
        badgeDisplay.substringAfter(' ').ifBlank { badgeDisplay }

    fun todayFocusMinutes(state: FocusConfigState, todayIso: String): Int =
        state.dailyStats.find { it.dateIso == todayIso }?.focusMinutes ?: 0

    fun weeklyFocusMinutes(state: FocusConfigState, today: LocalDate = LocalDate.now()): Int {
        val window = (0L..6L).map { today.minusDays(it).toString() }.toSet()
        return state.dailyStats.filter { it.dateIso in window }.sumOf { it.focusMinutes }
    }

    /** Credits study minutes, 1 coin/min, once-a-day goal+streak bonus, bestStreak, and history. */
    fun creditStudyMinutes(
        state: FocusConfigState,
        minutes: Int,
        subject: String,
        todayIso: String = LocalDate.now().toString()
    ): FocusConfigState {
        val safeMin = minutes.coerceAtLeast(0)
        if (safeMin == 0) return state
        val subj = subject.trim().ifBlank { "General Study" }
        val existingStat = state.dailyStats.find { it.dateIso == todayIso }
            ?: FocusDailyStat(dateIso = todayIso, goalMinutes = state.dailyFocusGoalMinutes)
        val newTodayMin = existingStat.focusMinutes + safeMin
        val updatedStat = existingStat.copy(focusMinutes = newTodayMin)
        val newStats = state.dailyStats.filterNot { it.dateIso == todayIso } + updatedStat
        val newTotalMin = state.totalStudyMinutes + safeMin
        val newSubj = state.subjectMinutes.toMutableMap().apply {
            put(subj, (get(subj) ?: 0) + safeMin)
        }

        val todayDate = runCatching { LocalDate.parse(todayIso) }.getOrDefault(LocalDate.now())
        val streak = FocusBlockEngine.computeStreakDays(newStats, todayDate)
        val bestStreak = maxOf(state.bestStreak, streak)

        var coins = state.coins + safeMin
        val claimed = state.claimedRewards.toMutableSet()
        val history = state.rewardHistory.toMutableList()
        history.add(0, "$todayIso · +$safeMin coins ($safeMin min $subj)")

        val goalKey = "goal:$todayIso"
        if (newTodayMin >= state.dailyFocusGoalMinutes && goalKey !in claimed) {
            val bonus = 100 + minOf(streak, 30) * 5
            coins += bonus
            claimed.add(goalKey)
            history.add(0, "$todayIso · +$bonus coins (Daily goal + ${streak}d streak bonus!)")
        }

        return state.copy(
            coins = coins,
            totalStudyMinutes = newTotalMin,
            bestStreak = bestStreak,
            claimedRewards = claimed,
            rewardHistory = history.take(60),
            dailyStats = newStats,
            subjectMinutes = newSubj
        )
    }

    fun claimDailyChallenge(
        state: FocusConfigState,
        todayIso: String = LocalDate.now().toString()
    ): Pair<FocusConfigState, String> {
        val key = "daily_ch:$todayIso"
        if (key in state.claimedRewards) return state to "Already claimed today."
        val mins = todayFocusMinutes(state, todayIso)
        if (mins < DAILY_CHALLENGE_MINUTES) return state to "Need ${DAILY_CHALLENGE_MINUTES - mins} more min today."
        val history = listOf("$todayIso · +$DAILY_CHALLENGE_COINS coins (Daily Challenge 90m)") + state.rewardHistory
        return state.copy(
            coins = state.coins + DAILY_CHALLENGE_COINS,
            claimedRewards = state.claimedRewards + key,
            rewardHistory = history.take(60)
        ) to "Claimed +$DAILY_CHALLENGE_COINS coins!"
    }

    fun claimWeeklyChallenge(
        state: FocusConfigState,
        today: LocalDate = LocalDate.now()
    ): Pair<FocusConfigState, String> {
        val weekBucket = today.toEpochDay() / 7L
        val key = "weekly_ch:$weekBucket"
        if (key in state.claimedRewards) return state to "Weekly challenge already claimed."
        val mins = weeklyFocusMinutes(state, today)
        if (mins < WEEKLY_CHALLENGE_MINUTES) return state to "Need ${WEEKLY_CHALLENGE_MINUTES - mins} more min this week."
        val history = listOf("$today · +$WEEKLY_CHALLENGE_COINS coins (Weekly Challenge 600m)") + state.rewardHistory
        return state.copy(
            coins = state.coins + WEEKLY_CHALLENGE_COINS,
            claimedRewards = state.claimedRewards + key,
            rewardHistory = history.take(60)
        ) to "Claimed +$WEEKLY_CHALLENGE_COINS coins!"
    }

    /** Redeems +5m Shorts/Reels budget (200 coins, max 2/day, BLOCKED during active Focus/Strict). */
    fun redeemShortFormBonus(
        state: FocusConfigState,
        targetId: String = ShortFormTargets.YT_SHORTS,
        todayIso: String = LocalDate.now().toString()
    ): Pair<FocusConfigState, String> {
        if (state.activeSessionRunning || FocusBlockEngine.isStrictSessionActive(state)) {
            return state to "Locked during active Focus / Strict Mode."
        }
        val usedToday = if (state.redeemCountDateIso == todayIso) state.redeemCountToday else 0
        if (usedToday >= SHORT_FORM_REDEEM_MAX_PER_DAY) {
            return state to "Daily limit reached (max $SHORT_FORM_REDEEM_MAX_PER_DAY/day)."
        }
        if (state.coins < SHORT_FORM_REDEEM_COST) {
            return state to "Need ${SHORT_FORM_REDEEM_COST - state.coins} more coins."
        }
        val curLimit = ShortFormTargets.limitSeconds(state, targetId)
        val updatedLimits = state.targetLimitSecToday.toMutableMap().apply {
            put(targetId, curLimit + SHORT_FORM_REDEEM_BONUS_SEC)
        }
        val label = ShortFormTargets.byId(targetId)?.label ?: "Shorts/Reels"
        val history = listOf("$todayIso · -$SHORT_FORM_REDEEM_COST coins (+5m $label)") + state.rewardHistory
        return state.copy(
            coins = state.coins - SHORT_FORM_REDEEM_COST,
            redeemCountDateIso = todayIso,
            redeemCountToday = usedToday + 1,
            targetLimitSecToday = updatedLimits,
            rewardHistory = history.take(60)
        ) to "Added +5 min to $label!"
    }

    fun redeemCustomPrize(
        state: FocusConfigState,
        prizeTitle: String,
        todayIso: String = LocalDate.now().toString()
    ): Pair<FocusConfigState, String> {
        val clean = prizeTitle.trim().take(48)
        if (clean.isEmpty()) return state to "Enter a reward name."
        if (state.coins < CUSTOM_PRIZE_COST) {
            return state to "Need ${CUSTOM_PRIZE_COST - state.coins} more coins."
        }
        val history = listOf("$todayIso · -$CUSTOM_PRIZE_COST coins (Redeemed: $clean)") + state.rewardHistory
        return state.copy(
            coins = state.coins - CUSTOM_PRIZE_COST,
            rewardHistory = history.take(60)
        ) to "Redeemed '$clean'! Enjoy responsibly."
    }
}

/** Pure JVM-testable validators matching database.rules.json strictly. */
object FirebaseRulesHelper {
    private val groupRegex = Regex("^[A-Z0-9]{8}$")
    private val dateRegex = Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$")

    fun generateGroupCode(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val rng = SecureRandom()
        return buildString(8) { repeat(8) { append(chars[rng.nextInt(chars.length)]) } }
    }

    fun isValidGroupCode(code: String): Boolean = groupRegex.matches(code.trim().uppercase(Locale.ROOT))

    fun isValidIsoDate(date: String): Boolean = dateRegex.matches(date.trim())

    fun normalizeFirebaseUrl(rawUrl: String): String? {
        val trimmed = rawUrl.trim().trimEnd('/')
        if (!trimmed.startsWith("https://")) return null
        val host = trimmed.removePrefix("https://").substringBefore('/').lowercase(Locale.ROOT)
        if (host.endsWith(".firebaseio.com") || host.endsWith(".firebasedatabase.app")) {
            return "https://$host"
        }
        return null
    }

    fun sanitizeName(raw: String): String =
        raw.trim().replace(Regex("[\\r\\n\\t]"), " ").take(20).ifBlank { "Student" }
}

/**
 * Backup/Restore JSON codec + 30-day CSV study report exporter (100% local, zero cloud).
 */
object FocusBackupCodec {
    fun exportBackupJson(state: FocusConfigState): String = FocusPreferencesStore.toJson(state)

    fun importBackupJson(current: FocusConfigState, rawJson: String): Pair<FocusConfigState, String> {
        return runCatching {
            val parsed = FocusPreferencesStore.fromJson(rawJson.trim())
            // Keep active Strict Mode lock untampered during import!
            val safe = if (FocusBlockEngine.isStrictSessionActive(current)) {
                parsed.copy(
                    activeSessionRunning = current.activeSessionRunning,
                    activeSessionStrict = current.activeSessionStrict,
                    activeSessionEndsAtMs = current.activeSessionEndsAtMs,
                    activeSessionDurationMinutes = current.activeSessionDurationMinutes
                )
            } else parsed
            safe to "Backup restored (${safe.totalStudyMinutes} total study min, ${safe.coins} coins)."
        }.getOrElse { e ->
            current to "Invalid backup JSON: ${e.message?.take(60) ?: "parse error"}"
        }
    }

    fun exportCsvReport(state: FocusConfigState, days: Int = 30, today: LocalDate = LocalDate.now()): String {
        val byDate = state.dailyStats.associateBy { it.dateIso }
        return buildString {
            appendLine("Date,FocusMinutes,GoalMinutes,BlockedAttempts,GoalMet")
            for (offset in (days - 1) downTo 0) {
                val d = today.minusDays(offset.toLong()).toString()
                val rec = byDate[d]
                val mins = rec?.focusMinutes ?: 0
                val goal = rec?.goalMinutes ?: state.dailyFocusGoalMinutes
                val hits = rec?.blockedAttempts ?: 0
                appendLine("$d,$mins,$goal,$hits,${if (mins >= goal) "YES" else "NO"}")
            }
        }
    }
}

/**
 * Zero-dependency Android Keystore AES-256-GCM secret storage for Firebase API key,
 * HTTPS Realtime Database URL, and Anonymous Auth refresh token.
 */
object KeystoreSecretBox {
    private const val PREFS = "bhavyam_secure_box"
    private const val ALIAS = "bhavyam_firebase_aes_key"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        ks.getKey(ALIAS, null)?.let { return it as SecretKey }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    fun putSecret(context: Context, key: String, value: String) {
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (value.isEmpty()) {
            sp.edit().remove(key).apply()
            return
        }
        runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val iv = cipher.iv
            val enc = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(1 + iv.size + enc.size)
            combined[0] = iv.size.toByte()
            System.arraycopy(iv, 0, combined, 1, iv.size)
            System.arraycopy(enc, 0, combined, 1 + iv.size, enc.size)
            sp.edit().putString(key, Base64.encodeToString(combined, Base64.NO_WRAP)).apply()
        }
    }

    fun getSecret(context: Context, key: String): String {
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = sp.getString(key, null) ?: return ""
        return runCatching {
            val combined = Base64.decode(raw, Base64.NO_WRAP)
            val ivLen = combined[0].toInt() and 0xFF
            val iv = combined.copyOfRange(1, 1 + ivLen)
            val enc = combined.copyOfRange(1 + ivLen, combined.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(enc), Charsets.UTF_8)
        }.getOrDefault("")
    }

    fun clearAll(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
    }
}

/**
 * Hardened zero-SDK HTTPS Firebase Realtime Database Study Group client.
 * - Uses Anonymous Auth (`identitytoolkit.googleapis.com`) + encrypted refresh token
 * - Enforces HTTPS `.firebaseio.com` / `.firebasedatabase.app` URLs
 * - Matches `database.rules.json` schema strictly (`name`, `minutes`, `date`, `until`, `streak`, `subject`, `level`)
 */
class FirebaseStudyGroupClient(private val context: Context) {

    @Volatile
    private var lastSyncMs: Long = 0L

    fun loadConfig(): FirebaseGroupConfig = FirebaseGroupConfig(
        apiKey = KeystoreSecretBox.getSecret(context, "fb_api_key"),
        dbUrl = KeystoreSecretBox.getSecret(context, "fb_db_url"),
        groupCode = KeystoreSecretBox.getSecret(context, "fb_group_code"),
        displayName = KeystoreSecretBox.getSecret(context, "fb_display_name").ifBlank { "You" }
    )

    fun saveConfig(cfg: FirebaseGroupConfig): FirebaseResult<Unit> {
        val cleanUrl = if (cfg.dbUrl.isBlank()) "" else FirebaseRulesHelper.normalizeFirebaseUrl(cfg.dbUrl)
            ?: return FirebaseResult(false, "DB URL must be HTTPS ending in .firebaseio.com or .firebasedatabase.app")
        val cleanCode = cfg.groupCode.trim().uppercase(Locale.ROOT)
        if (cleanCode.isNotEmpty() && !FirebaseRulesHelper.isValidGroupCode(cleanCode)) {
            return FirebaseResult(false, "Group code must be exactly 8 characters (A-Z, 0-9).")
        }
        KeystoreSecretBox.putSecret(context, "fb_api_key", cfg.apiKey.trim())
        KeystoreSecretBox.putSecret(context, "fb_db_url", cleanUrl)
        KeystoreSecretBox.putSecret(context, "fb_group_code", cleanCode)
        KeystoreSecretBox.putSecret(context, "fb_display_name", FirebaseRulesHelper.sanitizeName(cfg.displayName))
        return FirebaseResult(true, "Saved securely in Android Keystore (AES-256-GCM).")
    }

    fun leaveGroup() {
        KeystoreSecretBox.putSecret(context, "fb_group_code", "")
    }

    fun disconnectAll() {
        KeystoreSecretBox.clearAll(context)
    }

    suspend fun testConnection(): FirebaseResult<String> = withContext(Dispatchers.IO) {
        val cfg = loadConfig()
        if (cfg.apiKey.isBlank() || cfg.dbUrl.isBlank()) {
            return@withContext FirebaseResult(false, "Paste Web API Key & HTTPS Database URL first.")
        }
        val auth = ensureAuth(cfg.apiKey)
            ?: return@withContext FirebaseResult(false, "Anonymous Auth failed. Enable Anonymous sign-in in Firebase Console & check Web API Key.")
        val (code, body) = httpRequest("GET", "${cfg.dbUrl}/.json?auth=${enc(auth.first)}&shallow=true")
        if (code in 200..299 || code == 401 || code == 403) {
            val detail = if (code in 200..299) "Connected & readable" else "Auth OK (rules protected HTTP $code — expected!)"
            FirebaseResult(true, "$detail · UID ${auth.second.take(6)}…")
        } else {
            FirebaseResult(false, "Database HTTP $code: ${body.take(80)}")
        }
    }

    suspend fun syncAndFetchLeaderboard(
        state: FocusConfigState,
        force: Boolean = false
    ): FirebaseResult<List<StudyGroupMember>> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (!force && now - lastSyncMs < 4_000L) {
            return@withContext FirebaseResult(false, "Please wait a moment before syncing again.")
        }
        val cfg = loadConfig()
        if (cfg.apiKey.isBlank() || cfg.dbUrl.isBlank()) {
            return@withContext FirebaseResult(false, "Firebase not configured yet.")
        }
        if (!FirebaseRulesHelper.isValidGroupCode(cfg.groupCode)) {
            return@withContext FirebaseResult(false, "Create or join an 8-character group first.")
        }
        val auth = ensureAuth(cfg.apiKey)
            ?: return@withContext FirebaseResult(false, "Firebase Anonymous Auth failed.")
        val (idToken, uid) = auth
        lastSyncMs = now

        val today = LocalDate.now()
        val todayIso = today.toString()
        val minutes = RewardsEngine.todayFocusMinutes(state, todayIso).coerceIn(0, 1440)
        val streak = FocusBlockEngine.computeStreakDays(state.dailyStats, today).coerceIn(0, 3650)
        val level = RewardsEngine.levelForMinutes(state.totalStudyMinutes).coerceIn(1, 1000)
        val until = if (state.activeSessionRunning) (state.activeSessionEndsAtMs ?: 0L) else 0L

        val payload = JSONObject().apply {
            put("name", FirebaseRulesHelper.sanitizeName(cfg.displayName))
            put("minutes", minutes)
            put("date", todayIso)
            put("until", until)
            put("streak", streak)
            put("subject", state.activeSessionSubject.take(32).ifBlank { "Study" })
            put("level", level)
        }

        val putPath = "${cfg.dbUrl}/groups/${cfg.groupCode}/$uid.json?auth=${enc(idToken)}"
        val (putCode, putBody) = httpRequest("PUT", putPath, payload.toString())
        if (putCode !in 200..299) {
            return@withContext FirebaseResult(false, "Sync failed (HTTP $putCode): ${putBody.take(90)}")
        }

        val getPath = "${cfg.dbUrl}/groups/${cfg.groupCode}.json?auth=${enc(idToken)}"
        val (getCode, getBody) = httpRequest("GET", getPath)
        if (getCode !in 200..299) {
            return@withContext FirebaseResult(false, "Read leaderboard failed (HTTP $getCode)")
        }

        val members = mutableListOf<StudyGroupMember>()
        runCatching {
            val root = JSONObject(getBody)
            val keys = root.keys()
            while (keys.hasNext()) {
                val memberUid = keys.next()
                val obj = root.optJSONObject(memberUid) ?: continue
                members.add(
                    StudyGroupMember(
                        uid = memberUid,
                        name = obj.optString("name", "Student"),
                        minutes = obj.optInt("minutes", 0),
                        date = obj.optString("date", ""),
                        untilMs = obj.optLong("until", 0L),
                        streak = obj.optInt("streak", 0),
                        subject = obj.optString("subject", "Study"),
                        level = obj.optInt("level", 1),
                        isSelf = memberUid == uid
                    )
                )
            }
        }
        val sorted = members.sortedWith(compareByDescending<StudyGroupMember> { it.minutes }.thenByDescending { it.streak })
        FirebaseResult(true, "Synced ${sorted.size} member(s) in ${cfg.groupCode}", sorted)
    }

    private fun ensureAuth(apiKey: String): Pair<String, String>? {
        val savedRefresh = KeystoreSecretBox.getSecret(context, "fb_refresh_token")
        if (savedRefresh.isNotBlank()) {
            val body = "grant_type=refresh_token&refresh_token=${enc(savedRefresh)}"
            val (code, resp) = httpRequest(
                "POST",
                "https://securetoken.googleapis.com/v1/token?key=${enc(apiKey)}",
                body,
                "application/x-www-form-urlencoded"
            )
            if (code in 200..299) {
                val obj = runCatching { JSONObject(resp) }.getOrNull()
                val idTok = obj?.optString("id_token").orEmpty()
                val uid = obj?.optString("user_id").orEmpty()
                val newRef = obj?.optString("refresh_token").orEmpty()
                if (idTok.isNotBlank() && uid.isNotBlank()) {
                    if (newRef.isNotBlank()) KeystoreSecretBox.putSecret(context, "fb_refresh_token", newRef)
                    return idTok to uid
                }
            }
        }
        val (code, resp) = httpRequest(
            "POST",
            "https://identitytoolkit.googleapis.com/v1/accounts:signUp?key=${enc(apiKey)}",
            """{"returnSecureToken":true}"""
        )
        if (code !in 200..299) return null
        val obj = runCatching { JSONObject(resp) }.getOrNull() ?: return null
        val idTok = obj.optString("idToken")
        val uid = obj.optString("localId")
        val refresh = obj.optString("refreshToken")
        if (idTok.isBlank() || uid.isBlank()) return null
        if (refresh.isNotBlank()) KeystoreSecretBox.putSecret(context, "fb_refresh_token", refresh)
        return idTok to uid
    }

    private fun enc(v: String): String = URLEncoder.encode(v, "UTF-8")

    private fun httpRequest(
        method: String,
        urlString: String,
        body: String? = null,
        contentType: String = "application/json"
    ): Pair<Int, String> = runCatching {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 8_000
            readTimeout = 8_000
            setRequestProperty("Accept", "application/json")
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", contentType)
                OutputStreamWriter(outputStream, Charsets.UTF_8).use { it.write(body) }
            }
        }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.let { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() } }.orEmpty()
        conn.disconnect()
        code to text
    }.getOrElse { e -> -1 to (e.message ?: "network error") }
}

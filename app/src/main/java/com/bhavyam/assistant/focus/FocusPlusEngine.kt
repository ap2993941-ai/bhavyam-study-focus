package com.bhavyam.assistant.focus

import java.security.SecureRandom
import kotlin.math.max

/**
 * §04 Regain-Plus Ultra-Strict Additions:
 * - Emergency Friction Exit (120-char random string challenge OR 90-sec cooldown)
 * - Mindful Friction (10-second breathing pause before opening distracting apps)
 * - Exam Simulation Mode (strict 3-hour zero-break timer) & Exam-Day Mode state
 * - Gamified Focus Forest (trees grow on completion, wilt on abort), XP, Ranks, Streak Freeze
 * - Error Notebook & weak-topic heatmap ranking
 */
enum class FocusRank(val label: String, val minXp: Int) {
    NOVICE("Novice", 0),
    DISCIPLE("Disciple", 200),
    TACTICIAN("Tactician", 600),
    SHADOW("Shadow", 1500),
    COMMANDER("Commander", 3000)
}

enum class ForestTreeState { GROWING, HEALTHY, WILTED }

data class ForestTree(
    val id: String,
    val subject: String,
    val minutes: Int,
    val state: ForestTreeState
)

data class ErrorNotebookEntry(
    val id: String,
    val topic: String,
    val question: String,
    val mistakeReason: String,
    val correction: String,
    val missedCount: Int = 1
)

object FocusPlusEngine {

    const val FRICTION_STRING_LENGTH = 120
    const val FRICTION_COOLDOWN_MS = 90_000L
    const val MINDFUL_BREATHING_SECONDS = 10
    const val EXAM_SIMULATION_MINUTES = 180

    private const val CHALLENGE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789"
    private val rng = SecureRandom()

    fun generateFrictionChallenge(length: Int = FRICTION_STRING_LENGTH): String {
        val len = length.coerceIn(16, 200)
        return buildString(len) {
            repeat(len) { append(CHALLENGE_CHARS[rng.nextInt(CHALLENGE_CHARS.length)]) }
        }
    }

    /** Emergency exit unlocks ONLY if exact 120-char string matches OR 90-sec cooldown elapsed. */
    fun verifyEmergencyExit(
        challenge: String,
        typed: String,
        requestedAtMs: Long?,
        nowMs: Long = System.currentTimeMillis()
    ): Pair<Boolean, String> {
        if (challenge.isNotEmpty() && typed == challenge) {
            return true to "Exact friction challenge matched."
        }
        if (requestedAtMs != null && nowMs - requestedAtMs >= FRICTION_COOLDOWN_MS) {
            return true to "90-second cooldown completed."
        }
        val waitSec = if (requestedAtMs != null) {
            max(0L, (FRICTION_COOLDOWN_MS - (nowMs - requestedAtMs)) / 1000L)
        } else 90L
        return false to "Emergency Friction active: type the exact challenge or wait ${waitSec}s."
    }

    fun calculateXpForSession(minutes: Int, strictMode: Boolean, completed: Boolean): Int {
        if (!completed || minutes <= 0) return 0
        val base = minutes * 2
        return if (strictMode) (base * 1.5).toInt() else base
    }

    fun rankForXp(xp: Int): FocusRank =
        FocusRank.entries.lastOrNull { xp >= it.minXp } ?: FocusRank.NOVICE

    fun recordForestTree(
        existing: List<ForestTree>,
        subject: String,
        minutes: Int,
        completed: Boolean
    ): List<ForestTree> = existing + ForestTree(
        id = "tree_${existing.size + 1}",
        subject = subject.ifBlank { "Focus" },
        minutes = minutes,
        state = if (completed) ForestTreeState.HEALTHY else ForestTreeState.WILTED
    )

    /** Aggregates Error Notebook entries into a weak-topic heatmap ordered weakest first. */
    fun weakTopicHeatmap(entries: List<ErrorNotebookEntry>): List<Pair<String, Int>> =
        entries.groupBy { it.topic.trim().ifBlank { "General" } }
            .mapValues { (_, list) -> list.sumOf { it.missedCount } }
            .toList()
            .sortedByDescending { it.second }
}
